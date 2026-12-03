#!/usr/bin/env python3
"""
Builds DraftSurvey_CargoTrimming.xlsm — a full Microsoft Excel Macro-Enabled Workbook
with embedded, MS-OVBA/MS-CFB spec-compliant xl/vbaProject.bin containing all 5
remarked maritime VBA calculation modules from excel/vba/*.bas.
"""
from __future__ import annotations

import math
import struct
import tempfile
from pathlib import Path
import xlsxwriter

ROOT = Path(__file__).resolve().parent.parent
VBA_DIR = ROOT / "excel" / "vba"
OUT_XLSM = ROOT / "DraftSurvey_CargoTrimming.xlsm"

MODULE_ORDER = [
    "modHydrostatics",
    "modDraftSurvey",
    "modCargoTrimming",
    "modLoadable",
    "modUtilities",
]

SHEET_NAMES = [
    ("Sheet1", "Vessel_Info"),
    ("Sheet2", "Draft_Survey"),
    ("Sheet3", "Trimming_Table"),
    ("Sheet4", "Cargo_Trimming"),
    ("Sheet5", "Voyage_Loadable"),
    ("Sheet6", "Survey_Report"),
]


# ==============================================================================
# PART 1: MS-OVBA COMPRESSION (Section 2.4.1.3) & PROTECTION OBFUSCATION (2.4.3)
# ==============================================================================
def ovba_compress(data: bytes) -> bytes:
    """Official MS-OVBA LZ77 compression (Section 2.4.1.3.6)."""
    out = bytearray([0x01])  # SignatureByte
    pos = 0
    n = len(data)
    while pos < n:
        chunk = data[pos : pos + 4096]
        chunk_len = len(chunk)
        comp = bytearray()
        c_pos = 0
        while c_pos < chunk_len:
            flag_pos = len(comp)
            comp.append(0)
            flag_byte = 0
            for bit in range(8):
                if c_pos >= chunk_len:
                    break
                # Compute bit_count & masks for current decompressed offset c_pos
                if c_pos > 1:
                    bit_count = max(4, (c_pos - 1).bit_length())
                else:
                    bit_count = 4
                length_mask = 0xFFFF >> bit_count
                max_len = min(length_mask + 3, chunk_len - c_pos)
                max_off = 1 << bit_count

                best_len = 0
                best_off = 0
                if c_pos > 0 and max_len >= 3:
                    win_start = max(0, c_pos - max_off)
                    # Search backwards for longest match >= 3 bytes
                    target3 = chunk[c_pos : c_pos + 3]
                    cand = chunk.rfind(target3, win_start, c_pos)
                    tries = 0
                    while cand != -1 and tries < 24:
                        ml = 3
                        while ml < max_len and chunk[cand + ml] == chunk[c_pos + ml]:
                            ml += 1
                        if ml > best_len:
                            best_len = ml
                            best_off = c_pos - cand
                            if best_len == max_len:
                                break
                        cand = chunk.rfind(target3, win_start, cand)
                        tries += 1

                if best_len >= 3:
                    flag_byte |= 1 << bit
                    token = ((best_off - 1) << (16 - bit_count)) | (best_len - 3)
                    comp.extend(struct.pack("<H", token))
                    c_pos += best_len
                else:
                    comp.append(chunk[c_pos])
                    c_pos += 1
            comp[flag_pos] = flag_byte

        if len(comp) < 4096:
            header = 0xB000 | (len(comp) - 1)
            out.extend(struct.pack("<H", header))
            out.extend(comp)
        else:
            # Raw uncompressed 4096-byte chunk (flag bit = 0)
            raw = chunk.ljust(4096, b"\x00")
            header = 0x3000 | (4096 - 1)
            out.extend(struct.pack("<H", header))
            out.extend(raw)
        pos += chunk_len
    return bytes(out)


def ovba_encrypt_hex(proj_id: str, plain: bytes, seed: int = 0x5A) -> str:
    """Official MS-OVBA Section 2.4.3.2 Data Encryption for CMG / DPB / GC."""
    proj_key = sum(proj_id.encode("ascii")) & 0xFF
    version_enc = seed ^ 2
    proj_key_enc = seed ^ proj_key
    ignored_len = (seed & 0x06) // 2

    out = bytearray([seed, version_enc, proj_key_enc])
    unenc1 = proj_key
    enc1 = proj_key_enc
    enc2 = version_enc

    payload = (b"\x00" * ignored_len) + struct.pack("<I", len(plain)) + plain
    for b in payload:
        b_enc = b ^ ((enc2 + unenc1) & 0xFF)
        out.append(b_enc)
        enc2 = enc1
        enc1 = b_enc
        unenc1 = b
    return out.hex().upper()


# ==============================================================================
# PART 2: MS-CFB v3 (OLE2 COMPOUND FILE) WRITER FOR xl/vbaProject.bin
# ==============================================================================
def _cfb_name_key(name: str) -> tuple[int, str]:
    """MS-CFB Section 2.6.4 directory entry comparison order."""
    return (len(name), name.upper())


def build_cfbf(entries_tree: dict) -> bytes:
    """
    Build a valid MS-CFB v3 (512-byte sectors, 64-byte mini-sectors) binary
    from a nested dict: { name: bytes (stream) | dict (storage) }.
    """
    SECTOR_SIZE = 512
    MINI_SECTOR_SIZE = 64
    MINI_CUTOFF = 4096
    NOSTREAM = 0xFFFFFFFF
    ENDOFCHAIN = 0xFFFFFFFE
    FREESECT = 0xFFFFFFFF
    FATSECT = 0xFFFFFFFD

    # Flatten directory entries with Red-Black Tree links per storage
    dir_entries: list[dict] = []

    def add_node(name: str, obj_type: int, data: bytes = b"") -> int:
        idx = len(dir_entries)
        dir_entries.append({
            "name": name,
            "type": obj_type,  # 5=Root, 1=Storage, 2=Stream
            "color": 1,        # 1=Black, 0=Red
            "left": NOSTREAM,
            "right": NOSTREAM,
            "child": NOSTREAM,
            "start_sec": ENDOFCHAIN,
            "size": len(data),
            "data": data,
        })
        return idx

    def build_rbt(indices: list[int], is_red: bool = False) -> int:
        if not indices:
            return NOSTREAM
        mid = len(indices) // 2
        node_idx = indices[mid]
        dir_entries[node_idx]["color"] = 0 if is_red else 1
        # Root of subtree is black; children alternate cleanly so RB black-height holds
        dir_entries[node_idx]["left"] = build_rbt(indices[:mid], is_red=False)
        dir_entries[node_idx]["right"] = build_rbt(indices[mid + 1 :], is_red=False)
        return node_idx

    def populate_storage(tree_dict: dict) -> int:
        child_ids = []
        for k in sorted(tree_dict.keys(), key=_cfb_name_key):
            val = tree_dict[k]
            if isinstance(val, dict):
                cid = add_node(k, 1)
                dir_entries[cid]["child"] = populate_storage(val)
                child_ids.append(cid)
            else:
                cid = add_node(k, 2, val)
                child_ids.append(cid)
        return build_rbt(child_ids, is_red=False)

    root_idx = add_node("Root Entry", 5)
    dir_entries[root_idx]["child"] = populate_storage(entries_tree)

    # Allocate sectors: regular sectors (>= MINI_CUTOFF) vs MiniStream (< MINI_CUTOFF)
    sectors: list[bytes] = []
    fat: list[int] = []
    mini_stream = bytearray()
    mini_fat: list[int] = []

    def alloc_regular_chain(raw: bytes) -> int:
        if not raw:
            return ENDOFCHAIN
        first_sec = len(sectors)
        n_sec = (len(raw) + SECTOR_SIZE - 1) // SECTOR_SIZE
        padded = raw.ljust(n_sec * SECTOR_SIZE, b"\x00")
        for i in range(n_sec):
            sec_id = len(sectors)
            sectors.append(padded[i * SECTOR_SIZE : (i + 1) * SECTOR_SIZE])
            fat.append(sec_id + 1 if i + 1 < n_sec else ENDOFCHAIN)
        return first_sec

    def alloc_mini_chain(raw: bytes) -> int:
        if not raw:
            return ENDOFCHAIN
        first_mini = len(mini_fat)
        n_mini = (len(raw) + MINI_SECTOR_SIZE - 1) // MINI_SECTOR_SIZE
        padded = raw.ljust(n_mini * MINI_SECTOR_SIZE, b"\x00")
        mini_stream.extend(padded)
        for i in range(n_mini):
            m_id = len(mini_fat)
            mini_fat.append(m_id + 1 if i + 1 < n_mini else ENDOFCHAIN)
        return first_mini

    for entry in dir_entries[1:]:
        if entry["type"] == 2:
            raw = entry["data"]
            if len(raw) == 0:
                entry["start_sec"] = ENDOFCHAIN
            elif len(raw) < MINI_CUTOFF:
                entry["start_sec"] = alloc_mini_chain(raw)
            else:
                entry["start_sec"] = alloc_regular_chain(raw)

    # Store MiniStream inside Root Entry's regular sector chain
    if len(mini_stream) > 0:
        dir_entries[root_idx]["start_sec"] = alloc_regular_chain(bytes(mini_stream))
        dir_entries[root_idx]["size"] = len(mini_stream)
    else:
        dir_entries[root_idx]["start_sec"] = ENDOFCHAIN
        dir_entries[root_idx]["size"] = 0

    # Store MiniFAT sectors
    if len(mini_fat) > 0:
        entries_per_sec = SECTOR_SIZE // 4
        n_mfat = (len(mini_fat) + entries_per_sec - 1) // entries_per_sec
        mfat_padded = mini_fat + [FREESECT] * (n_mfat * entries_per_sec - len(mini_fat))
        mfat_bytes = struct.pack(f"<{len(mfat_padded)}I", *mfat_padded)
        first_minifat_sec = alloc_regular_chain(mfat_bytes)
        num_minifat_secs = n_mfat
    else:
        first_minifat_sec = ENDOFCHAIN
        num_minifat_secs = 0

    # Serialize Directory Sectors (4 entries of 128 bytes per 512-byte sector)
    dir_raw = bytearray()
    for e in dir_entries:
        u16 = (e["name"] + "\x00").encode("utf-16le")
        assert len(u16) <= 64, f"Entry name too long: {e['name']}"
        name_field = u16.ljust(64, b"\x00")
        entry_bytes = name_field + struct.pack(
            "<HBBIII16sIQQIQ",
            len(u16),
            e["type"],
            e["color"],
            e["left"],
            e["right"],
            e["child"],
            b"\x00" * 16,  # CLSID
            0,             # State bits
            0,             # Creation time
            0,             # Modified time
            e["start_sec"],
            e["size"],
        )
        assert len(entry_bytes) == 128, f"Dir entry size mismatch: {len(entry_bytes)}"
        dir_raw.extend(entry_bytes)
    # Pad directory to multiple of 512 bytes
    rem = len(dir_raw) % SECTOR_SIZE
    if rem:
        dir_raw.extend(b"\x00" * (SECTOR_SIZE - rem))
    first_dir_sec = alloc_regular_chain(bytes(dir_raw))

    # Allocate FAT sectors themselves
    entries_per_fat = SECTOR_SIZE // 4
    num_fat_secs = 1
    while True:
        total_needed = len(fat) + num_fat_secs
        calc = (total_needed + entries_per_fat - 1) // entries_per_fat
        if calc <= num_fat_secs:
            break
        num_fat_secs = calc
    assert num_fat_secs <= 109, "DIFAT overflow (>109 FAT sectors)"

    fat_sec_ids = []
    for _ in range(num_fat_secs):
        sid = len(sectors)
        fat_sec_ids.append(sid)
        fat.append(FATSECT)
        sectors.append(b"")  # placeholder

    fat_padded = fat + [FREESECT] * (num_fat_secs * entries_per_fat - len(fat))
    for i, sid in enumerate(fat_sec_ids):
        chunk = fat_padded[i * entries_per_fat : (i + 1) * entries_per_fat]
        sectors[sid] = struct.pack(f"<{entries_per_fat}I", *chunk)

    # Build 512-byte CFBF Header
    difat = fat_sec_ids + [FREESECT] * (109 - len(fat_sec_ids))
    header = (
        b"\xD0\xCF\x11\xE0\xA1\xB1\x1A\xE1"
        + (b"\x00" * 16)
        + struct.pack(
            "<HHHHHH",
            0x003E,  # MinorVersion
            0x0003,  # MajorVersion
            0xFFFE,  # ByteOrder
            9,       # SectorShift
            6,       # MiniSectorShift
            0,       # Reserved (2 bytes)
        )
        + (b"\x00" * 4)  # Reserved (4 bytes) -> total 6 reserved bytes
        + struct.pack(
            "<IIIIIIIIII",
            0,                  # Number of Directory Sectors (must be 0 for v3)
            num_fat_secs,       # Number of FAT Sectors
            first_dir_sec,      # First Directory Sector Location
            0,                  # Transaction Signature Number
            MINI_CUTOFF,        # Mini Stream Cutoff Size
            first_minifat_sec,  # First Mini FAT Sector Location
            num_minifat_secs,   # Number of Mini FAT Sectors
            ENDOFCHAIN,         # First DIFAT Sector Location
            0,                  # Number of DIFAT Sectors
            difat[0],           # DIFAT[0]
        )
        + struct.pack("<108I", *difat[1:])
    )
    assert len(header) == 512, f"Header size mismatch: {len(header)}"
    return header + b"".join(sectors)


def build_vba_project_bin(std_modules: list[tuple[str, str]], sheet_codenames: list[str]) -> bytes:
    """Build MS-OVBA vbaProject.bin embedding ThisWorkbook, Sheet1..N, and standard modules."""
    proj_id = "{A3F5B9E1-7C42-4D88-9F1A-2B6E8C14D5A0}"
    all_mods: list[tuple[str, bool, str]] = []  # (name, is_procedural, source)

    # Document module: ThisWorkbook
    wb_src = (
        'Attribute VB_Name = "ThisWorkbook"\r\n'
        'Attribute VB_Base = "0{00020819-0000-0000-C000-000000000046}"\r\n'
        'Attribute VB_GlobalNameSpace = False\r\n'
        'Attribute VB_Creatable = False\r\n'
        'Attribute VB_PredeclaredId = True\r\n'
        'Attribute VB_Exposed = True\r\n'
        'Attribute VB_TemplateDerived = False\r\n'
        'Attribute VB_Customizable = True\r\n'
        'Option Explicit\r\n'
    )
    all_mods.append(("ThisWorkbook", False, wb_src))

    # Document modules: Sheet1 .. SheetN
    for sc in sheet_codenames:
        sh_src = (
            f'Attribute VB_Name = "{sc}"\r\n'
            'Attribute VB_Base = "0{00020820-0000-0000-C000-000000000046}"\r\n'
            'Attribute VB_GlobalNameSpace = False\r\n'
            'Attribute VB_Creatable = False\r\n'
            'Attribute VB_PredeclaredId = True\r\n'
            'Attribute VB_Exposed = True\r\n'
            'Attribute VB_TemplateDerived = False\r\n'
            'Attribute VB_Customizable = True\r\n'
            'Option Explicit\r\n'
        )
        all_mods.append((sc, False, sh_src))

    # Standard procedural modules (.bas)
    for m_name, m_src in std_modules:
        norm_src = m_src.replace("\r\n", "\n").replace("\r", "\n").replace("\n", "\r\n")
        if not norm_src.startswith("Attribute VB_Name"):
            norm_src = f'Attribute VB_Name = "{m_name}"\r\n' + norm_src
        all_mods.append((m_name, True, norm_src))

    # 1. Build `dir` stream (MS-OVBA 2.3.4.2)
    dir_buf = bytearray()
    dir_buf.extend(struct.pack("<HII", 0x0001, 4, 1))       # PROJECTSYSKIND (Win32)
    dir_buf.extend(struct.pack("<HII", 0x0002, 4, 0x0409))  # PROJECTLCID (en-US)
    dir_buf.extend(struct.pack("<HII", 0x0014, 4, 0x0409))  # PROJECTLCIDINVOKE
    dir_buf.extend(struct.pack("<HIH", 0x0003, 2, 1252))    # PROJECTCODEPAGE (CP1252)

    pname = b"VBAProject"
    dir_buf.extend(struct.pack("<HI", 0x0004, len(pname)) + pname)  # PROJECTNAME
    dir_buf.extend(struct.pack("<HIHI", 0x0005, 0, 0x0040, 0))      # PROJECTDOCSTRING
    dir_buf.extend(struct.pack("<HIHI", 0x0006, 0, 0x003D, 0))      # PROJECTHELPFILEPATH
    dir_buf.extend(struct.pack("<HII", 0x0007, 4, 0))               # PROJECTHELPCONTEXT
    dir_buf.extend(struct.pack("<HII", 0x0008, 4, 0))               # PROJECTLIBFLAGS
    dir_buf.extend(struct.pack("<HIIH", 0x0009, 4, 1, 0))           # PROJECTVERSION (Reserved=4, Maj=1, Min=0)
    dir_buf.extend(struct.pack("<HIHI", 0x000C, 0, 0x003C, 0))      # PROJECTCONSTANTS

    # Reference: stdole (OLE Automation)
    ref_name = b"stdole"
    ref_name_u16 = "stdole".encode("utf-16le")
    dir_buf.extend(struct.pack("<HI", 0x0016, len(ref_name)) + ref_name)
    dir_buf.extend(struct.pack("<HI", 0x003E, len(ref_name_u16)) + ref_name_u16)
    libid = rb"*\G{00020430-0000-0000-C000-000000000046}#2.0#0#C:\Windows\System32\stdole2.tlb#OLE Automation"
    ref_reg_size = 4 + len(libid) + 4 + 2
    dir_buf.extend(struct.pack("<HII", 0x000D, ref_reg_size, len(libid)) + libid + struct.pack("<IH", 0, 0))

    # PROJECTMODULES + PROJECTCOOKIE
    dir_buf.extend(struct.pack("<HIH", 0x000F, 2, len(all_mods)))
    dir_buf.extend(struct.pack("<HIH", 0x0013, 2, 0xFFFF))

    for m_name, is_proc, _ in all_mods:
        mbcs = m_name.encode("cp1252")
        u16 = m_name.encode("utf-16le")
        dir_buf.extend(struct.pack("<HI", 0x0019, len(mbcs)) + mbcs)             # MODULENAME
        dir_buf.extend(struct.pack("<HI", 0x0047, len(u16)) + u16)               # MODULENAMEUNICODE
        dir_buf.extend(struct.pack("<HI", 0x001A, len(mbcs)) + mbcs)             # MODULESTREAMNAME
        dir_buf.extend(struct.pack("<HI", 0x0032, len(u16)) + u16)               # MODULESTREAMNAMEUNICODE
        dir_buf.extend(struct.pack("<HIHI", 0x001C, 0, 0x0048, 0))               # MODULEDOCSTRING
        dir_buf.extend(struct.pack("<HII", 0x0031, 4, 0))                        # MODULEOFFSET = 0
        dir_buf.extend(struct.pack("<HII", 0x001E, 4, 0))                        # MODULEHELPCONTEXT
        dir_buf.extend(struct.pack("<HIH", 0x002C, 2, 0xFFFF))                   # MODULECOOKIE
        dir_buf.extend(struct.pack("<HI", 0x0021 if is_proc else 0x0022, 0))     # MODULETYPE
        dir_buf.extend(struct.pack("<HI", 0x002B, 0))                            # MODULETERMINATOR

    dir_buf.extend(struct.pack("<HI", 0x0010, 0))  # PROJECTTERMINATOR

    # 2. Build `_VBA_PROJECT` stream (version=0xFFFF -> Excel compiles fresh from source)
    vba_project_stream = b"\xCC\x61\xFF\xFF\x00\x00\x00"

    # 3. Build `PROJECT` text stream with valid MS-OVBA encrypted CMG/DPB/GC
    cmg_hex = ovba_encrypt_hex(proj_id, b"\x00\x00\x00\x00", seed=0x5A)
    dpb_hex = ovba_encrypt_hex(proj_id, b"\x00", seed=0x6A)
    gc_hex = ovba_encrypt_hex(proj_id, b"\xFF", seed=0x7A)

    proj_lines = [f'ID="{proj_id}"']
    for m_name, is_proc, _ in all_mods:
        if is_proc:
            proj_lines.append(f"Module={m_name}")
        else:
            proj_lines.append(f"Document={m_name}/&H00000000")
    proj_lines += [
        'Name="VBAProject"',
        'HelpContextID="0"',
        'VersionCompatible32="393222000"',
        f'CMG="{cmg_hex}"',
        f'DPB="{dpb_hex}"',
        f'GC="{gc_hex}"',
        "",
        "[Host Extender Info]",
        "&H00000001={3832D640-CF90-11CF-8E43-00A0C911005A};VBE;&H00000000",
        "",
        "[Workspace]",
    ]
    for m_name, _, _ in all_mods:
        proj_lines.append(f"{m_name}=0, 0, 0, 0, C")
    project_stream = ("\r\n".join(proj_lines) + "\r\n").encode("cp1252")

    # 4. Build `PROJECTwm` stream
    wm_buf = bytearray()
    for m_name, _, _ in all_mods:
        wm_buf.extend(m_name.encode("cp1252") + b"\x00")
        wm_buf.extend(m_name.encode("utf-16le") + b"\x00\x00")
    wm_buf.extend(b"\x00\x00")

    # 5. Assemble VBA storage & compress each module stream
    vba_storage: dict[str, bytes] = {
        "_VBA_PROJECT": vba_project_stream,
        "dir": ovba_compress(bytes(dir_buf)),
    }
    for m_name, _, src in all_mods:
        vba_storage[m_name] = ovba_compress(src.encode("cp1252", errors="replace"))

    root_tree = {
        "PROJECT": project_stream,
        "PROJECTwm": bytes(wm_buf),
        "VBA": vba_storage,
    }
    return build_cfbf(root_tree)


# ==============================================================================
# PART 3: PRE-COMPUTE INITIAL CAPESIZE 9-HOLD VALUES (matches VBA exactly)
# ==============================================================================
CAPESIZE_HYDRO = [
    (8.0, 84500.0, 112.0, 1880.0, -3.6),
    (10.0, 107200.0, 115.2, 2040.0, -2.1),
    (12.0, 130600.0, 118.4, 2190.0, -0.5),
    (14.0, 154600.0, 121.1, 2340.0, 1.1),
    (16.0, 179100.0, 123.5, 2490.0, 2.6),
    (17.0, 191520.0, 124.6, 2565.0, 3.4),
    (18.0, 204040.0, 125.7, 2640.0, 4.1),
    (19.0, 216660.0, 126.8, 2715.0, 4.8),
]
CAPESIZE_HOLDS = [
    ("CH1", -102.0, 18500.0),
    ("CH2", -76.5, 22400.0),
    ("CH3", -51.0, 22400.0),
    ("CH4", -25.5, 22400.0),
    ("CH5", 0.0, 22400.0),
    ("CH6", 25.5, 22400.0),
    ("CH7", 51.0, 22400.0),
    ("CH8", 76.5, 22400.0),
    ("CH9", 102.0, 19600.0),
]


def _lookup_hydro(d: float):
    rows = CAPESIZE_HYDRO
    if d <= rows[0][0]:
        return rows[0][1:]
    if d >= rows[-1][0]:
        return rows[-1][1:]
    for i in range(len(rows) - 1):
        if rows[i][0] <= d <= rows[i + 1][0]:
            f = (d - rows[i][0]) / (rows[i + 1][0] - rows[i][0])
            return tuple(rows[i][k] + (rows[i + 1][k] - rows[i][k]) * f for k in range(1, 5))
    return rows[-1][1:]


# ==============================================================================
# PART 4: BUILD THE .XLSM WORKBOOK WITH XLSXWRITER
# ==============================================================================
def build_workbook(vba_bin_path: Path, out_xlsm: Path) -> None:
    wb = xlsxwriter.Workbook(str(out_xlsm))
    wb.set_vba_name("ThisWorkbook")
    wb.add_vba_project(str(vba_bin_path))

    # Color Palette (Maritime Steel-Navy + Parchment)
    NAVY = "#102033"
    STEEL = "#285882"
    SUB_BAND = "#EBF1F6"
    INPUT_BG = "#FFF9E6"
    CALC_BG = "#EEF5FB"
    STRONG_BG = "#D9E8F6"
    BORDER = "#B8C7D4"

    # Shared Formats
    f_title = wb.add_format({"bold": True, "font_size": 15, "font_color": "#FFFFFF", "bg_color": NAVY, "valign": "vcenter", "indent": 1})
    f_sub = wb.add_format({"italic": True, "font_size": 9.5, "font_color": "#CBD8E6", "bg_color": NAVY, "valign": "vcenter", "indent": 1})
    f_sec = wb.add_format({"bold": True, "font_size": 10.5, "font_color": "#FFFFFF", "bg_color": STEEL, "valign": "vcenter", "indent": 1})
    f_band = wb.add_format({"bold": True, "font_size": 9.5, "font_color": "#285882", "bg_color": SUB_BAND, "border": 1, "border_color": BORDER})
    f_th = wb.add_format({"bold": True, "font_size": 9.5, "font_color": NAVY, "bg_color": "#E5EDF4", "align": "center", "valign": "vcenter", "border": 1, "border_color": BORDER, "text_wrap": True})
    f_lbl = wb.add_format({"font_size": 10, "font_color": "#1D2939", "bg_color": "#FFFFFF", "border": 1, "border_color": BORDER, "valign": "vcenter"})
    f_lbl_b = wb.add_format({"bold": True, "font_size": 10, "font_color": NAVY, "bg_color": STRONG_BG, "border": 1, "border_color": BORDER, "valign": "vcenter"})
    f_in = wb.add_format({"font_size": 10, "font_color": "#5E4200", "bold": True, "bg_color": INPUT_BG, "border": 1, "border_color": "#D2A93E", "align": "right", "valign": "vcenter"})
    f_in_txt = wb.add_format({"font_size": 10, "font_color": "#5E4200", "bold": True, "bg_color": INPUT_BG, "border": 1, "border_color": "#D2A93E", "align": "left", "valign": "vcenter"})
    f_in_c = wb.add_format({"font_size": 10, "font_color": "#5E4200", "bold": True, "bg_color": INPUT_BG, "border": 1, "border_color": "#D2A93E", "align": "center", "valign": "vcenter"})
    f_in_d3 = wb.add_format({"font_size": 10, "font_color": "#5E4200", "bold": True, "bg_color": INPUT_BG, "border": 1, "border_color": "#D2A93E", "align": "right", "num_format": "0.000"})
    f_in_d4 = wb.add_format({"font_size": 10, "font_color": "#5E4200", "bold": True, "bg_color": INPUT_BG, "border": 1, "border_color": "#D2A93E", "align": "right", "num_format": "0.0000"})
    f_in_mt = wb.add_format({"font_size": 10, "font_color": "#5E4200", "bold": True, "bg_color": INPUT_BG, "border": 1, "border_color": "#D2A93E", "align": "right", "num_format": "#,##0.0"})
    f_out = wb.add_format({"font_size": 10, "font_color": "#1D2939", "bg_color": CALC_BG, "border": 1, "border_color": BORDER, "align": "right", "num_format": "0.000"})
    f_out4 = wb.add_format({"font_size": 10, "font_color": "#1D2939", "bg_color": CALC_BG, "border": 1, "border_color": BORDER, "align": "right", "num_format": "0.0000"})
    f_out_mt = wb.add_format({"font_size": 10, "font_color": "#1D2939", "bg_color": CALC_BG, "border": 1, "border_color": BORDER, "align": "right", "num_format": "#,##0.0"})
    f_out_pct = wb.add_format({"font_size": 10, "font_color": "#1D2939", "bg_color": CALC_BG, "border": 1, "border_color": BORDER, "align": "right", "num_format": "0.0%"})
    f_out_txt = wb.add_format({"font_size": 9.5, "font_color": "#165A7D", "bold": True, "bg_color": CALC_BG, "border": 1, "border_color": BORDER, "align": "left", "valign": "vcenter"})
    f_strong_mt = wb.add_format({"bold": True, "font_size": 11, "font_color": "#154C79", "bg_color": STRONG_BG, "border": 1, "border_color": STEEL, "align": "right", "num_format": "#,##0.0"})
    f_strong_d3 = wb.add_format({"bold": True, "font_size": 10.5, "font_color": "#154C79", "bg_color": STRONG_BG, "border": 1, "border_color": STEEL, "align": "right", "num_format": "0.000"})
    f_note = wb.add_format({"italic": True, "font_size": 9, "font_color": "#556474"})

    # ==========================================================================
    # SHEET 1: Vessel_Info
    # ==========================================================================
    wsV = wb.add_worksheet("Vessel_Info")
    wsV.set_vba_name("Sheet1")
    wsV.set_column("A:A", 14)
    wsV.set_column("B:B", 28)
    wsV.set_column("C:C", 18)
    wsV.set_column("D:D", 14)
    wsV.set_column("E:E", 26)
    wsV.set_column("F:F", 14)
    wsV.set_column("G:G", 15)
    wsV.set_column("H:H", 16)

    wsV.merge_range("A1:H1", "MARINER'S DRAFT & TRIM — VESSEL PARTICULARS & HYDROSTATIC TABLE", f_title)
    wsV.set_row(0, 28)
    wsV.merge_range("A2:H2", "Yellow cells = Editable Inputs | Blue cells = VBA Calculated | Press Alt+F11 to inspect all remarked VBA formulas", f_sub)
    wsV.set_row(1, 18)
    wsV.set_row(2, 26)

    wsV.insert_button("A3", {"macro": "RecalculateAll", "caption": "Recalculate ALL", "width": 135, "height": 26})
    wsV.insert_button("C3", {"macro": "LoadCapesize9Preset", "caption": "Preset: Capesize 9H", "width": 140, "height": 26})
    wsV.insert_button("E3", {"macro": "LoadPanamax7Preset", "caption": "Preset: Panamax 7H", "width": 140, "height": 26})

    wsV.merge_range("A4:C4", "A. VESSEL PARTICULARS", f_sec)
    particulars = [
        ("Vessel Name", "MV Sakura Queen", f_in_txt),
        ("IMO Number", "9816542", f_in_txt),
        ("Flag", "Panama", f_in_txt),
        ("Port of Loading (POL)", "Port Hedland", f_in_txt),
        ("Port of Discharge (POD)", "Qingdao", f_in_txt),
        ("Cargo Description", "Iron Ore Fines", f_in_txt),
        ("Hold Count (7 or 9)", 9, f_in_c),
        ("LBP (m)", 285.0, f_in),
        ("Hydrostatic Table Ref Density", 1.025, f_in_d4),
        ("Lightship Displacement (mt)", 24500.0, f_in_mt),
        ("Constant (mt)", 320.0, f_in_mt),
        ("Keel Thickness (m)", 0.0, f_in_d3),
        ("Target Cargo B/L (mt)", 178000.0, f_in_mt),
        ("Summer Loadline (m)", 18.20, f_in),
        ("Tropical Loadline (m)", 18.58, f_in),
        ("Winter Loadline (m)", 17.82, f_in),
        ("FWA (mm)", 402.0, f_in),
        ("Max FW Tank Capacity (m3 / mt)", 450.0, f_in_mt),
        ("Trimming Table Unit Weight (mt)", 100.0, f_in),
    ]
    for idx, (lbl, val, fmt) in enumerate(particulars, start=5):
        wsV.merge_range(idx - 1, 0, idx - 1, 1, lbl, f_lbl)
        wsV.write(idx - 1, 2, val, fmt)
    wsV.data_validation("C11", {"validate": "list", "source": [7, 9]})

    wsV.merge_range("E4:H4", "B. DRAFT MARK OFFSETS (FP=0, +Aft)", f_sec)
    wsV.write("E5", "Station Offset", f_th)
    wsV.write("F5", "Set A (m)", f_th)
    wsV.write("G5", "Set B (m)", f_th)
    wsV.write("H5", "Notes", f_th)
    offsets = [
        ("Aft Offset dA from AP", -8.5, -10.0, "Negative = Fwd of AP"),
        ("Mid Offset dM from Midship", 0.0, 0.0, "+Aft / -Fwd"),
        ("Fwd Offset dF from FP", 3.2, 5.0, "Positive = Aft of FP"),
        ("Manual LBM Override (opt.)", "", "", "Leave blank = geom"),
    ]
    for idx, (lbl, a, b, note) in enumerate(offsets, start=6):
        wsV.write(idx - 1, 4, lbl, f_lbl)
        wsV.write(idx - 1, 5, a, f_in)
        wsV.write(idx - 1, 6, b, f_in)
        wsV.write(idx - 1, 7, note, f_note)

    wsV.merge_range("E12:H12", "C. CARGO HOLDS (LCG Midship +Aft / -Fwd)", f_sec)
    wsV.write_row("E13", ["Hold", "LCG Input (m)", "Capacity (m3)", "Resolved LCG_mid"], f_th)
    for idx, (hname, lcg, cap) in enumerate(CAPESIZE_HOLDS, start=14):
        wsV.write(idx - 1, 4, hname, f_in_c)
        wsV.write(idx - 1, 5, lcg, f_in)
        wsV.write(idx - 1, 6, cap, f_in_mt)
        wsV.write(idx - 1, 7, lcg, f_out)

    wsV.merge_range("A25:E25", "D. HYDROSTATIC TABLE (1D EVEN KEEL — Up to 120 rows, auto-sorted by Draft)", f_sec)
    wsV.write_row("A26", ["Draft (m)", "Disp (mt)", "TPC (t/cm)", "MTC (t.m/cm)", "LCF (m)"], f_th)
    for idx, row_vals in enumerate(CAPESIZE_HYDRO, start=27):
        wsV.write(idx - 1, 0, row_vals[0], f_in)
        wsV.write(idx - 1, 1, row_vals[1], f_in_mt)
        wsV.write(idx - 1, 2, row_vals[2], f_in)
        wsV.write(idx - 1, 3, row_vals[3], f_in)
        wsV.write(idx - 1, 4, row_vals[4], f_in)

    # ==========================================================================
    # SHEET 2: Draft_Survey
    # ==========================================================================
    wsS = wb.add_worksheet("Draft_Survey")
    wsS.set_vba_name("Sheet2")
    wsS.set_column("A:A", 4)
    wsS.set_column("B:B", 34)
    wsS.set_column("C:E", 17)
    wsS.set_column("F:F", 34)

    wsS.merge_range("A1:F1", "DRAFT SURVEY ENGINE (INITIAL / INTERMEDIATE / FINAL)", f_title)
    wsS.set_row(0, 28)
    wsS.merge_range("A2:F2", "Nemoto 1st & 2nd Trim Corrections + Density Correction + VLSFO Deductibles (modDraftSurvey)", f_sub)
    wsS.set_row(1, 18)
    wsS.set_row(2, 26)

    wsS.insert_button("B3", {"macro": "RunAllDraftSurveys", "caption": "Run Draft Survey", "width": 140, "height": 26})
    wsS.insert_button("D3", {"macro": "PushFinalToTrimming", "caption": "Push Final -> Trim", "width": 135, "height": 26})
    wsS.insert_button("F3", {"macro": "PushIntermToTrimming", "caption": "Push Interm -> Trim", "width": 140, "height": 26})

    wsS.write_row("B4", ["Survey Parameter / Item", "Initial (0)", "Intermediate (1)", "Final (2)", "Formula / Notes"], f_th)
    survey_inputs = [
        (5, "Survey Date", "2026-11-24", "2026-11-25", "2026-11-26", f_in_c, "YYYY-MM-DD"),
        (6, "Aft Port Draft (m)", 9.45, 16.92, 17.75, f_in_d3, "Observed A_P"),
        (7, "Aft Starboard Draft (m)", 9.49, 16.96, 17.79, f_in_d3, "Observed A_S"),
        (8, "Mid Port Draft (m)", 8.62, 16.58, 17.42, f_in_d3, "Observed M_P"),
        (9, "Mid Starboard Draft (m)", 8.66, 16.62, 17.46, f_in_d3, "Observed M_S"),
        (10, "Fwd Port Draft (m)", 7.82, 16.18, 17.00, f_in_d3, "Observed F_P"),
        (11, "Fwd Starboard Draft (m)", 7.86, 16.22, 17.04, f_in_d3, "Observed F_S"),
        (12, "Aft Mark Set (A / B)", "A", "A", "A", f_in_c, "Uses Vessel_Info Set A or B"),
        (13, "Mid Mark Set (A / B)", "A", "A", "A", f_in_c, "Uses Vessel_Info Set A or B"),
        (14, "Fwd Mark Set (A / B)", "A", "A", "A", f_in_c, "Uses Vessel_Info Set A or B"),
        (15, "Dock Water Density (t/m3)", 1.022, 1.023, 1.023, f_in_d4, "rho_dock"),
        (16, "Hydrostatic Mode (CSV / MANUAL)", "CSV", "CSV", "CSV", f_in_c, "CSV = Vessel_Info table"),
        (17, "Manual Disp (mt)", "", "", "", f_in_mt, "Only when MANUAL"),
        (18, "Manual TPC (t/cm)", "", "", "", f_in, "Only when MANUAL"),
        (19, "Manual LCF (m)", "", "", "", f_in, "Only when MANUAL"),
        (20, "Manual MTC @ d-0.5m", "", "", "", f_in, "Only when MANUAL"),
        (21, "Manual MTC @ d+0.5m", "", "", "", f_in, "Only when MANUAL"),
    ]
    for r, lbl, v0, v1, v2, fmt, note in survey_inputs:
        wsS.write(r - 1, 1, lbl, f_lbl)
        wsS.write(r - 1, 2, v0, fmt)
        wsS.write(r - 1, 3, v1, fmt)
        wsS.write(r - 1, 4, v2, fmt)
        wsS.write(r - 1, 5, note, f_note)

    wsS.data_validation("C12:E14", {"validate": "list", "source": ["A", "B"]})
    wsS.data_validation("C16:E16", {"validate": "list", "source": ["CSV", "MANUAL"]})

    wsS.merge_range("B22:F22", "DEDUCTIBLES ON BOARD (mt)", f_band)
    deducts = [
        (23, "Ballast Water (BW)", 54000.0, 420.0, 250.0),
        (24, "Fresh Water (FW)", 280.0, 265.0, 255.0),
        (25, "Heavy Fuel Oil (HSFO)", 1450.0, 1440.0, 1435.0),
        (26, "Very Low Sulfur FO (VLSFO)", 0.0, 0.0, 0.0),
        (27, "Marine Gas Oil (LSMGO)", 180.0, 178.0, 176.0),
        (28, "Lubricating Oil (LO)", 42.0, 42.0, 42.0),
        (29, "Other Deductibles", 75.0, 75.0, 75.0),
    ]
    for r, lbl, v0, v1, v2 in deducts:
        wsS.write(r - 1, 1, lbl, f_lbl)
        wsS.write(r - 1, 2, v0, f_in_mt)
        wsS.write(r - 1, 3, v1, f_in_mt)
        wsS.write(r - 1, 4, v2, f_in_mt)
        wsS.write(r - 1, 5, "mt", f_note)

    wsS.merge_range("B31:F31", "VBA CALCULATED DRAFT SURVEY RESULTS (Click 'Run Draft Survey')", f_sec)
    calc_rows = [
        (32, "Observed Aft Mean Da_obs (m)", f_out, "(A_P + A_S) / 2"),
        (33, "Observed Mid Mean Dm_obs (m)", f_out, "(M_P + M_S) / 2"),
        (34, "Observed Fwd Mean Df_obs (m)", f_out, "(F_P + F_S) / 2"),
        (35, "Apparent Trim T_app (m)", f_out, "Da_obs - Df_obs"),
        (36, "LBM (m)", f_out, "(LBP + dA) - dF"),
        (37, "Aft Perp Correction dDa (m)", f_out4, "-(T_app / LBM) * dA"),
        (38, "Mid Perp Correction dDm (m)", f_out4, "-(T_app / LBM) * dM"),
        (39, "Fwd Perp Correction dDf (m)", f_out4, "-(T_app / LBM) * dF"),
        (40, "True Aft Draft Da at AP (m)", f_strong_d3, "Da_obs + dDa"),
        (41, "True Mid Draft Dm at MP (m)", f_strong_d3, "Dm_obs + dDm"),
        (42, "True Fwd Draft Df at FP (m)", f_strong_d3, "Df_obs + dDf"),
        (43, "True Trim T_true (m)", f_out, "Da - Df (+Stern / -Head)"),
        (44, "End Mean D_end (m)", f_out4, "(Df + Da) / 2"),
        (45, "Mean of Means D_MoM (m)", f_out4, "(D_end + Dm) / 2"),
        (46, "Quarter Mean QM (m)", f_strong_d3, "(Da + Df + 6*Dm) / 8"),
        (47, "Hull Deflection Hog(-)/Sag(+) (m)", f_out, "Dm - D_end"),
        (48, "Hydrostatic Lookup Draft (m)", f_out4, "QM - t_keel"),
        (49, "Hydrostatic Mean Disp (mt)", f_out_mt, "Linear interp @ D_lookup"),
        (50, "TPC (t/cm)", f_out, "Linear interp @ D_lookup"),
        (51, "LCF Midship +Aft/-Fwd (m)", f_out, "Auto AP -> Midship"),
        (52, "MTC Mean (t.m/cm)", f_out, "Linear interp @ D_lookup"),
        (53, "dM/dZ = MTC(+0.5) - MTC(-0.5)", f_out, "Rate of change per 1m"),
        (54, "1st Trim Correction FTC (mt)", f_out_mt, "100 * T_true * TPC * LCF_mid / LBP"),
        (55, "2nd Trim Correction STC (mt)", f_out_mt, "50 * T_true^2 * dM/dZ / LBP"),
        (56, "Trim-Corrected Disp (mt)", f_out_mt, "Disp_mean + FTC + STC"),
        (57, "Density Correction (mt)", f_out_mt, "Disp_corr - Disp_trim"),
        (58, "Corrected Displacement (mt)", f_strong_mt, "Disp_trim * (rho_dock / rho_table)"),
        (59, "Total Deductibles (mt)", f_out_mt, "BW+FW+HSFO+VLSFO+LSMGO+LO+Other"),
        (60, "NET DISPLACEMENT (mt)", f_strong_mt, "Disp_corr - Total Deductibles"),
        (61, "Deadweight DWT (mt)", f_out_mt, "Disp_corr - Lightship"),
        (62, "Cargo on Board Est. (mt)", f_out_mt, "DWT - Deductibles - Constant"),
        (63, "Stage Status", f_out_txt, "Validation check"),
    ]
    for r, lbl, fmt, note in calc_rows:
        wsS.write(r - 1, 1, lbl, f_lbl_b if fmt in (f_strong_mt, f_strong_d3) else f_lbl)
        for c in (2, 3, 4):
            wsS.write(r - 1, c, "", fmt)
        wsS.write(r - 1, 5, note, f_note)

    wsS.merge_range("B65:F65", "CARGO COMPARISON & REMAINING FOR TRIMMING", f_sec)
    wsS.write("B66", "Compare Pair (0-2 = Init->Final, 0-1 = Init->Interm)", f_lbl)
    wsS.write("C66", "0-2", f_in_c)
    wsS.data_validation("C66", {"validate": "list", "source": ["0-2", "0-1"]})
    wsS.write("B67", "CARGO LOADED / DISCHARGED (mt)", f_lbl_b)
    wsS.write("C67", "", f_strong_mt)
    wsS.write("D67", "NetDisp(end) - NetDisp(initial)", f_note)
    wsS.write("B68", "Target Cargo B/L (mt)", f_lbl)
    wsS.write("C68", 178000.0, f_out_mt)
    wsS.write("B69", "REMAINING CARGO FOR TRIMMING (mt)", f_lbl_b)
    wsS.write("C69", "", f_strong_mt)
    wsS.write("D69", "Target Cargo - Cargo Loaded", f_note)
    wsS.write("B70", "Comparison Status", f_lbl)
    wsS.merge_range("C70:F70", "Click 'Run Draft Survey' or 'Recalculate ALL' to compute via VBA.", f_out_txt)

    # ==========================================================================
    # SHEET 3: Trimming_Table
    # ==========================================================================
    wsT = wb.add_worksheet("Trimming_Table")
    wsT.set_vba_name("Sheet3")
    wsT.set_column("A:F", 11)
    wsT.set_column("G:O", 9.5)

    wsT.merge_range("A1:O1", "EVEN-KEEL TRIMMING TABLE (PER UNIT WEIGHT)", f_title)
    wsT.set_row(0, 28)
    wsT.merge_range("A2:O2", "Sink = unitW/(TPC*100) | dTrim = unitW*(LCG-LCF)/(MTC*100) | dA = Sink + dTrim*rA | dF = Sink - dTrim*rF (modHydrostatics)", f_sub)
    wsT.set_row(1, 18)
    wsT.set_row(2, 26)
    wsT.insert_button("A3", {"macro": "BuildTrimmingTable", "caption": "Build Trimming Table", "width": 150, "height": 26})

    wsT.merge_range("B4:O4", "Click 'Build Trimming Table' to generate from Vessel_Info.", f_out_txt)
    wsT.write("B5", "Live Query Draft (m):", f_lbl_b)
    wsT.write("C5", 17.42, f_in)
    wsT.write("D5", "Disp:", f_th); wsT.write("E5", "", f_out_mt)
    wsT.write("F5", "TPC:", f_th); wsT.write("G5", "", f_out)
    wsT.write("H5", "MTC:", f_th); wsT.write("I5", "", f_out)
    wsT.write("J5", "LCF:", f_th); wsT.write("K5", "", f_out)
    wsT.write("L5", "Sink:", f_th); wsT.write("M5", "", f_out4)

    wsT.write("F6", "Live Hold", f_th)
    wsT.write("F7", "dA (m/unit)", f_lbl_b)
    wsT.write("F8", "dF (m/unit)", f_lbl_b)
    for h in range(9):
        wsT.write(5, 6 + h, f"CH{h+1}", f_th)
        wsT.write(6, 6 + h, "", f_out4)
        wsT.write(7, 6 + h, "", f_out4)

    for tbl_row, title in [(9, "TABLE 1: DELTA AFT DRAFT dA (m per unitW)"), (37, "TABLE 2: DELTA FWD DRAFT dF (m per unitW)"), (65, "TABLE 3: DELTA TRIM dTrim = dA - dF (m per unitW)")]:
        wsT.merge_range(tbl_row - 1, 0, tbl_row - 1, 14, title, f_sec)
        wsT.write_row(tbl_row, 0, ["Draft (m)", "Disp (mt)", "TPC", "MTC", "LCF_mid", "Sink (m)"] + [f"CH{h+1}" for h in range(9)], f_th)

    # ==========================================================================
    # SHEET 4: Cargo_Trimming
    # ==========================================================================
    wsC = wb.add_worksheet("Cargo_Trimming")
    wsC.set_vba_name("Sheet4")
    wsC.set_column("A:A", 14)
    wsC.set_column("B:B", 26)
    wsC.set_column("C:C", 16)
    wsC.set_column("D:D", 14)
    wsC.set_column("E:E", 24)
    wsC.set_column("F:I", 14)

    wsC.merge_range("A1:I1", "CARGO TRIMMING & POURING SEQUENCE SIMULATOR", f_title)
    wsC.set_row(0, 28)
    wsC.merge_range("A2:I2", "2-Hold (LCG) | 3-Hold (Trimming Table: FIXED/RATIO/EQUAL_MID) | Max MID Draft (Newton 2x2) — modCargoTrimming", f_sub)
    wsC.set_row(1, 18)
    wsC.set_row(2, 26)
    wsC.insert_button("A3", {"macro": "RunCargoTrimming", "caption": "Run Cargo Trimming", "width": 150, "height": 26})

    wsC.merge_range("A4:C4", "A. TRIMMING INPUTS", f_sec)
    c_inputs = [
        (5, "Trimming Mode (2 or 3 Holds)", 2, f_in_c),
        (6, "Cargo Source (AUTO / MANUAL / MAXDRAFT)", "AUTO", f_in_c),
        (7, "Manual Cargo Weight W (mt)", 6500.0, f_in_mt),
        (8, "Max MID Draft Dm_max (m, Loadline)", 18.20, f_in_d3),
        (9, "Max Draft Cap (MAXDRAFT / BL)", "MAXDRAFT", f_in_c),
        (10, "Initial AFT Draft Da0 (m)", 17.77, f_in_d3),
        (11, "Initial MID Draft Dm0 (m)", 17.44, f_in_d3),
        (12, "Initial FWD Draft Df0 (m)", 17.02, f_in_d3),
        (13, "Required Trim Magnitude (m)", 1.00, f_in_d3),
        (14, "Required Trim Dir (STERN / HEAD / EVEN)", "STERN", f_in_c),
    ]
    for r, lbl, val, fmt in c_inputs:
        wsC.merge_range(r - 1, 0, r - 1, 1, lbl, f_lbl)
        wsC.write(r - 1, 2, val, fmt)
    wsC.data_validation("C5", {"validate": "list", "source": [2, 3]})
    wsC.data_validation("C6", {"validate": "list", "source": ["AUTO", "MANUAL", "MAXDRAFT"]})
    wsC.data_validation("C9", {"validate": "list", "source": ["MAXDRAFT", "BL"]})
    wsC.data_validation("C14", {"validate": "list", "source": ["STERN", "HEAD", "EVEN"]})

    wsC.merge_range("E4:I4", "B. HOLD SELECTION, POURING ORDER & 3-HOLD CONSTRAINTS", f_sec)
    wsC.write_row("E5", ["Setting", "Slot 1 / Param", "Slot 2 / Param", "Slot 3 / Param", "Notes"], f_th)
    wsC.write("E6", "2-Hold Pour Sequence (Hold #)", f_lbl); wsC.write("F6", 1, f_in_c); wsC.write("G6", 9, f_in_c); wsC.write("H6", "", f_lbl); wsC.write("I6", "1..HoldCount", f_note)
    wsC.write("E7", "3-Hold Pour Sequence (Hold #)", f_lbl); wsC.write("F7", 1, f_in_c); wsC.write("G7", 5, f_in_c); wsC.write("H7", 9, f_in_c); wsC.write("I7", "Poured 1->2->3", f_note)
    wsC.write("E8", "3-Hold Constraint / FixSlot / FixW", f_lbl); wsC.write("F8", "FIXED", f_in_c); wsC.write("G8", 2, f_in_c); wsC.write("H8", 2000.0, f_in_mt); wsC.write("I8", "FIXED/RATIO/EQUAL_MID", f_note)
    wsC.write("E9", "Ratio Pair / Ratio A / Ratio B", f_lbl); wsC.write("F9", "1-2", f_in_c); wsC.write("G9", 40.0, f_in); wsC.write("H9", 60.0, f_in); wsC.write("I9", "Used if RATIO", f_note)
    wsC.data_validation("F8", {"validate": "list", "source": ["FIXED", "RATIO", "EQUAL_MID"]})
    wsC.data_validation("F9", {"validate": "list", "source": ["1-2", "1-3", "2-3"]})

    wsC.merge_range("A23:I23", "C. TRIMMING KPI SUMMARY (VBA Calculated)", f_sec)
    kpi_l = [
        (24, "Solved Total Cargo W (mt)", f_strong_mt),
        (25, "Initial Quarter Mean QM0 (m)", f_out4),
        (26, "Initial Trim (m)", f_out),
        (27, "Required Trim (m)", f_out),
        (28, "Delta Trim Needed (m)", f_out),
        (29, "Mid-Step QM_mid (m)", f_out4),
        (30, "Effective Density Ratio", f_out4),
        (31, "Required Cargo LCG_req (m, 2-Hold)", f_out),
    ]
    kpi_r = [
        (24, "Effective TPC (t/cm)", f_out),
        (25, "Effective MTC (t.m/cm)", f_out),
        (26, "LCF Midship (m)", f_out),
        (27, "Final AFT Draft Da (m)", f_strong_d3),
        (28, "Final MID Draft Dm (m)", f_strong_d3),
        (29, "Final FWD Draft Df (m)", f_strong_d3),
        (30, "Final Trim (m)", f_strong_d3),
        (31, "Final Deflection Hog/Sag (m)", f_out),
    ]
    for r, lbl, fmt in kpi_l:
        wsC.merge_range(r - 1, 0, r - 1, 1, lbl, f_lbl_b if fmt == f_strong_mt else f_lbl)
        wsC.write(r - 1, 2, "", fmt)
    for r, lbl, fmt in kpi_r:
        wsC.write(r - 1, 4, lbl, f_lbl_b if fmt == f_strong_d3 else f_lbl)
        wsC.write(r - 1, 5, "", fmt)

    wsC.merge_range("A34:I34", "D. HOLD ALLOCATION RESULTS", f_sec)
    wsC.write_row("A35", ["Hold", "LCG_mid (m)", "Weight (mt)", "Share (%)", "dDa (m)", "dDf (m)", "dDm (m)", "dTrim (m)", ""], f_th)
    for r in range(36, 39):
        wsC.write(r - 1, 0, "", f_out_txt)
        wsC.write(r - 1, 1, "", f_out)
        wsC.write(r - 1, 2, "", f_strong_mt)
        wsC.write(r - 1, 3, "", f_out_pct)
        for c in range(4, 8):
            wsC.write(r - 1, c, "", f_out4)

    wsC.merge_range("A40:I40", "E. POURING SEQUENCE SIMULATION (Hog/Sag Conserved)", f_sec)
    wsC.write_row("A41", ["Step", "Hold", "Pour (mt)", "QM_step (m)", "Aft Da (m)", "Mid Dm (m)", "Fwd Df (m)", "Trim (m)", "Status / Flag"], f_th)
    for r in range(42, 46):
        wsC.write(r - 1, 0, "", f_lbl)
        wsC.write(r - 1, 1, "", f_out_txt)
        wsC.write(r - 1, 2, "", f_out_mt)
        for c in range(3, 8):
            wsC.write(r - 1, c, "", f_out)
        wsC.write(r - 1, 8, "", f_out_txt)

    wsC.write("A47", "Status:", f_lbl_b)
    wsC.merge_range("B47:I47", "Click 'Run Cargo Trimming' to compute via VBA.", f_out_txt)

    # ==========================================================================
    # SHEET 5: Voyage_Loadable
    # ==========================================================================
    wsL = wb.add_worksheet("Voyage_Loadable")
    wsL.set_vba_name("Sheet5")
    wsL.set_column("A:A", 18)
    wsL.set_column("B:B", 13)
    wsL.set_column("C:O", 11.5)
    wsL.set_column("P:AH", 9.5)

    wsL.merge_range("A1:O1", "MULTI-PORT VOYAGE LOADABLE & ROB SIMULATOR", f_title)
    wsL.set_row(0, 28)
    wsL.merge_range("A2:O2", "ECA / Non-ECA / Port Consumption (HSFO/VLSFO/LSMGO/FW + FW Cap) + FWA/DWA + Hold Cubic SF (modLoadable)", f_sub)
    wsL.set_row(1, 18)
    wsL.set_row(2, 26)
    wsL.insert_button("A3", {"macro": "RunVoyageLoadable", "caption": "Run Voyage Loadable", "width": 160, "height": 26})

    wsL.merge_range("A4:C4", "A. STARTING ROB (START PORT)", f_sec)
    start_robs = [
        (5, "HSFO (mt)", 1450.0), (6, "VLSFO (mt)", 0.0), (7, "LSMGO (mt)", 180.0),
        (8, "Fresh Water FW (mt)", 280.0), (9, "Ballast / Unpumpable (mt)", 250.0),
        (10, "Lube Oil LO (mt)", 42.0), (11, "Stores / Other (mt)", 75.0), (12, "Reserve Days (days)", 3.0),
    ]
    for r, lbl, val in start_robs:
        wsL.merge_range(r - 1, 0, r - 1, 1, lbl, f_lbl)
        wsL.write(r - 1, 2, val, f_in_mt)

    wsL.merge_range("E4:G4", "B. MARGIN & HOLD CUBIC OPTIONS", f_sec)
    ld_opts = [
        (5, "Safety Margin Mode (MT / PCT)", "MT", f_in_c),
        (6, "Safety Margin Value", 200.0, f_in),
        (7, "Cubic Capacity Check (YES / NO)", "YES", f_in_c),
        (8, "SF Mode (COMMON / PER_HOLD)", "COMMON", f_in_c),
        (9, "SF Unit (M3MT / FT3LT / DENS)", "M3MT", f_in_c),
        (10, "Common Stowage Factor", 0.55, f_in),
        (11, "Broken Stowage Loss (%)", 0.0, f_in),
    ]
    for r, lbl, val, fmt in ld_opts:
        wsL.write(r - 1, 4, lbl, f_lbl)
        wsL.write(r - 1, 5, val, fmt)
    wsL.data_validation("F5", {"validate": "list", "source": ["MT", "PCT"]})
    wsL.data_validation("F7", {"validate": "list", "source": ["YES", "NO"]})
    wsL.data_validation("F8", {"validate": "list", "source": ["COMMON", "PER_HOLD"]})
    wsL.data_validation("F9", {"validate": "list", "source": ["M3MT", "FT3LT", "DENS"]})

    wsL.merge_range("A19:AH19", "C. MULTI-PORT ITINERARY (Rows 21..28 — Add/Edit up to 8 ports)", f_sec)
    port_hdrs = [
        "Port Name", "Role", "Fixed Cargo", "Draft Chk", "Max Draft", "DWA Mode", "Density", "Sag (m)",
        "Dist Out", "Spd Out", "Dist ECA", "Spd ECA", "Port Days",
        "Out HSFO", "Out VLSFO", "Out MGO", "Out FW", "Made OutFW",
        "ECA HSFO", "ECA VLSFO", "ECA MGO", "ECA FW", "Made ECAFW",
        "Port HSFO", "Port VLSFO", "Port MGO", "Port FW", "Made PrtFW",
        "Bnk HSFO", "Bnk VLSFO", "Bnk MGO", "Sup FW", "Arr BW", "Dep BW"
    ]
    wsL.write_row("A20", port_hdrs, f_th)
    sample_ports = [
        ["Port Hedland", "LOAD", 0, "YES", 18.20, "SEALL", 1.023, 0.05, 0, 12.5, 0, 12.0, 2.5, 42, 0, 1.5, 18, 20, 0, 0, 42, 18, 20, 3.5, 0, 2.5, 14, 0, 0, 0, 0, 0, "", 250],
        ["Singapore", "PASS", 0, "NO", 0, "PORT", 1.024, 0, 1650, 12.5, 0, 12.0, 0.5, 42, 0, 1.5, 18, 20, 0, 0, 42, 18, 20, 3.5, 0, 2.5, 14, 0, 400, 0, 50, 80, "", ""],
        ["Qingdao", "DISCH", 0, "YES", 18.00, "PORT", 1.022, 0.05, 2450, 12.5, 120, 12.0, 3.0, 42, 0, 1.5, 18, 20, 0, 0, 42, 18, 20, 3.5, 0, 2.5, 14, 0, 0, 0, 0, 0, "", ""],
    ]
    for idx, prow in enumerate(sample_ports, start=21):
        for c, val in enumerate(prow):
            fmt = f_in_txt if c in (0,) else (f_in_c if c in (1, 3, 5) else f_in)
            wsL.write(idx - 1, c, val, fmt)
    wsL.data_validation("B21:B28", {"validate": "list", "source": ["START", "LOAD", "LOAD_FIXED", "PASS", "DISCH"]})
    wsL.data_validation("D21:D28", {"validate": "list", "source": ["YES", "NO"]})
    wsL.data_validation("F21:F28", {"validate": "list", "source": ["PORT", "SEALL"]})

    wsL.merge_range("A31:F31", "D. HOLD CUBIC CAPACITY CHECK", f_sec)
    wsL.write_row("A32", ["Hold", "Enabled", "Cap (m3)", "SF", "Max Cubic (mt)", "Share (mt)"], f_th)
    for idx, (hname, _, cap) in enumerate(CAPESIZE_HOLDS, start=33):
        wsL.write(idx - 1, 0, hname, f_lbl)
        wsL.write(idx - 1, 1, "YES", f_in_c)
        wsL.write(idx - 1, 2, cap, f_out_mt)
        wsL.write(idx - 1, 3, 0.55, f_in)
        wsL.write(idx - 1, 4, "", f_out_mt)
        wsL.write(idx - 1, 5, "", f_out_mt)
    wsL.data_validation("B33:B41", {"validate": "list", "source": ["YES", "NO"]})

    wsL.merge_range("A43:G43", "E. GOVERNING LOADABLE RESULT & MIN REQUIRED START ROB", f_sec)
    ld_res_l = [
        (44, "MAX LOADABLE CARGO (mt)", f_strong_mt),
        (45, "Total Voyage Cargo (mt)", f_out_mt),
        (46, "Governing Constraint", f_out_txt),
        (47, "Safety Margin Applied (mt)", f_out_mt),
        (48, "Hold Cubic Fill (%)", f_out_pct),
        (49, "Total Cubic Capacity (mt)", f_out_mt),
    ]
    ld_res_r = [
        (44, "Min Start HSFO (mt)", f_out_mt),
        (45, "Min Start VLSFO (mt)", f_out_mt),
        (46, "Min Start LSMGO (mt)", f_out_mt),
        (47, "Min Start FW (mt, capped)", f_out_mt),
        (48, "Max FW Tank Cap (m3/mt)", f_out_mt),
        (49, "Reserve Days", f_out),
    ]
    for r, lbl, fmt in ld_res_l:
        wsL.merge_range(r - 1, 0, r - 1, 1, lbl, f_lbl_b if fmt == f_strong_mt else f_lbl)
        wsL.write(r - 1, 2, "", fmt)
    for r, lbl, fmt in ld_res_r:
        wsL.write(r - 1, 4, lbl, f_lbl)
        wsL.write(r - 1, 5, "", fmt)

    wsL.merge_range("A53:O53", "F. PORT-BY-PORT ROB, DISPLACEMENT & ESTIMATED DRAFT SUMMARY", f_sec)
    wsL.write_row("A54", ["Port", "Stage", "HSFO", "VLSFO", "LSMGO", "FW", "BW", "LO", "Other", "Tot ROB", "Cargo", "Disp (mt)", "Est Draft", "Max Draft", "W_limit (mt)"], f_th)
    wsL.write("A72", "Status:", f_lbl_b)
    wsL.merge_range("B72:O72", "Click 'Run Voyage Loadable' to compute via VBA.", f_out_txt)

    # ==========================================================================
    # SHEET 6: Survey_Report (1-Page A4 Print-Ready)
    # ==========================================================================
    wsR = wb.add_worksheet("Survey_Report")
    wsR.set_vba_name("Sheet6")
    wsR.set_paper(9)  # A4
    wsR.set_portrait()
    wsR.fit_to_pages(1, 1)
    wsR.set_margins(0.35, 0.35, 0.35, 0.35)
    wsR.set_column("A:A", 23)
    wsR.set_column("B:C", 13)
    wsR.set_column("D:D", 3)
    wsR.set_column("E:E", 23)
    wsR.set_column("F:G", 13)

    wsR.merge_range("A1:G1", "DRAFT SURVEY REPORT", f_title)
    wsR.set_row(0, 28)
    wsR.set_row(1, 26)
    wsR.insert_button("A2", {"macro": "RunAllDraftSurveys", "caption": "Refresh Report", "width": 125, "height": 24})
    wsR.insert_button("E2", {"macro": "ExportSurveyReportPDF", "caption": "Export A4 PDF", "width": 130, "height": 24})

    wsR.write_row("A3", ["VESSEL", "IMO", "FLAG", "POL", "POD", "CARGO", ""], f_th)
    for c in range(6):
        wsR.write(3, c, "", f_out_txt)
    wsR.write("A5", "SURVEY TYPE", f_th); wsR.merge_range("A6:B6", "", f_out_txt)
    wsR.write("C5", "DATE", f_th); wsR.merge_range("C6:D6", "", f_out_txt)
    wsR.write("E5", "LBP (m)", f_th); wsR.write("E6", "", f_out)
    wsR.merge_range("F5:G5", "DENSITY (Init / End)", f_th); wsR.merge_range("F6:G6", "", f_out_txt)

    wsR.merge_range("A8:G8", "OBSERVED DRAFT READINGS", f_sec)
    wsR.write_row("A9", ["Station", "Init Port", "Init Stbd", "Init Mean", "Final Port", "Final Stbd", "Final Mean"], f_th)
    for idx, st in enumerate(["Forward", "Midship", "Aft"], start=10):
        wsR.write(idx - 1, 0, st, f_lbl)
        for c in range(1, 7):
            wsR.write(idx - 1, c, "", f_out)

    wsR.merge_range("A14:C14", "CALCULATION", f_sec)
    wsR.merge_range("E14:G14", "DEADWEIGHT & DEDUCTIBLES", f_sec)
    wsR.write_row("A15", ["Item", "Initial", "Final"], f_th)
    wsR.write_row("E15", ["Item", "Initial", "Final"], f_th)

    rep_left = [
        ("Draft at FP (m)", f_out), ("Draft at MP (m)", f_out), ("Draft at AP (m)", f_out),
        ("Hull Deflection (m)", f_out), ("Mean of Means (m)", f_out4), ("Quarter Mean QM (m)", f_out4),
        ("Actual Trim (m)", f_out), ("Hydrostatic Disp (mt)", f_out_mt), ("TPC (t/cm)", f_out),
        ("LCF Midship (m)", f_out), ("MTC Mean (t.m/cm)", f_out), ("1st Trim Corr FTC (mt)", f_out_mt),
        ("2nd Trim Corr STC (mt)", f_out_mt), ("Trim-Corr Disp (mt)", f_out_mt),
        ("Density Corr (mt)", f_out_mt), ("FINAL DISPLACEMENT (mt)", f_strong_mt),
    ]
    for i, (lbl, fmt) in enumerate(rep_left, start=16):
        wsR.write(i - 1, 0, lbl, f_lbl_b if fmt == f_strong_mt else f_lbl)
        wsR.write(i - 1, 1, "", fmt)
        wsR.write(i - 1, 2, "", fmt)

    rep_right = [
        (16, "Lightship (mt)", f_out_mt), (17, "Deadweight DWT (mt)", f_out_mt),
        (18, "Ballast Water (mt)", f_out_mt), (19, "Fresh Water (mt)", f_out_mt),
        (20, "HSFO (mt)", f_out_mt), (21, "VLSFO (mt)", f_out_mt),
        (22, "LSMGO (mt)", f_out_mt), (23, "Lube Oil (mt)", f_out_mt),
        (24, "Other Deductibles (mt)", f_out_mt), (25, "Constant (mt)", f_out_mt),
        (26, "TOTAL DEDUCTIBLES (mt)", f_strong_mt),
    ]
    for r, lbl, fmt in rep_right:
        wsR.write(r - 1, 4, lbl, f_lbl_b if fmt == f_strong_mt else f_lbl)
        wsR.write(r - 1, 5, "", fmt)
        wsR.write(r - 1, 6, "", fmt)

    wsR.merge_range("E27:G27", "SURVEY REPORT RESULTS", f_sec)
    wsR.write("E28", "Net Displacement (mt)", f_lbl); wsR.write("F28", "", f_out_mt); wsR.write("G28", "", f_out_mt)
    wsR.merge_range("E29:F29", "CARGO LOADED / DISCH (mt)", f_lbl_b); wsR.write("G29", "", f_strong_mt)
    wsR.merge_range("E30:F30", "Target Cargo B/L (mt)", f_lbl); wsR.write("G30", "", f_out_mt)
    wsR.merge_range("E31:F31", "Remaining Cargo (mt)", f_lbl_b); wsR.write("G31", "", f_strong_mt)

    wsR.merge_range("A33:G33", "REMARKS", f_band)
    wsR.merge_range("A34:G35", "", f_in_txt)
    wsR.write_row("A37", ["Chief Officer", "", "Master", "", "Draft Surveyor", "", ""], f_th)
    wsR.merge_range("A38:B39", "Signature & Date:", f_lbl)
    wsR.merge_range("C38:D39", "Signature & Date:", f_lbl)
    wsR.merge_range("E38:G39", "Signature & Date:", f_lbl)
    wsR.print_area("A1:G39")

    wb.close()


def main() -> None:
    std_modules: list[tuple[str, str]] = []
    for mod in MODULE_ORDER:
        p = VBA_DIR / f"{mod}.bas"
        assert p.exists(), f"Missing VBA module: {p}"
        std_modules.append((mod, p.read_text(encoding="utf-8")))

    vba_bytes = build_vba_project_bin(std_modules, [c for c, _ in SHEET_NAMES])
    with tempfile.NamedTemporaryFile(suffix=".bin", delete=False) as tf:
        tf.write(vba_bytes)
        vba_path = Path(tf.name)
    try:
        build_workbook(vba_path, OUT_XLSM)
    finally:
        vba_path.unlink(missing_ok=True)
    print(f"Built {OUT_XLSM.relative_to(ROOT)} ({OUT_XLSM.stat().st_size:,} bytes, vbaProject.bin={len(vba_bytes):,} bytes)")


if __name__ == "__main__":
    main()
