import { fmt, fmtSigned, num } from "./format";
import type { HydroRow } from "./types";

export interface ParsedCsv {
  rows: string[][];
  maxCols: number;
  hasHeader: boolean;
  delimName: string;
}

export interface CsvColumnMapping {
  iDraft: number;
  iDisp: number;
  iTpc: number;
  iMtc: number;
  iLcf: number;
  iTrim: number;
}

export interface RawMappedHydroRow {
  draft: number;
  disp: number;
  tpc: number;
  mtc: number;
  lcf: number;
}

export interface CsvLcfAnalysis {
  mode: "none" | "ap_to_midship" | "already_midship" | "flipped_to_aft_pos";
  note: string;
  rows: HydroRow[];
}

export const SAMPLE_1D_CSV = `Draft_m,Disp_mt,TPC,MTC,LCF_m
5.00,51908.5,110.30,1885.09,-9.42
7.00,74194.27,112.41,1972.87,-9.03
9.00,96859.12,114.41,2071.21,-7.54
11.00,120049.36,117.69,2250.29,-4.12
13.00,143915.20,120.79,2430.15,-0.75
15.00,168281.91,122.77,2550.68,1.42
17.00,192964.00,123.92,2619.91,2.65
19.00,217804.86,124.43,2651.06,3.20`;

export function splitCsvRaw(rawText: string): ParsedCsv | { error: string } {
  const cleaned = String(rawText || "").replace(/^\uFEFF/, "");
  const lines = cleaned
    .split(/\r?\n/)
    .map((l) => l.trim())
    .filter(Boolean);
  if (!lines.length) return { error: "Empty file or text." };

  const sample = lines.slice(0, 5).join("\n");
  const delim = sample.includes("\t") ? "\t" : sample.includes(";") ? ";" : ",";
  const delimName = delim === "\t" ? "Tab" : delim === ";" ? "Semicolon" : "Comma";

  const splitLine = (line: string) => {
    if (delim !== ",") return line.split(delim).map((s) => s.trim().replace(/^"|"$/g, ""));
    const out: string[] = [];
    let cur = "";
    let inQ = false;
    for (let i = 0; i < line.length; i++) {
      const ch = line[i];
      if (ch === '"') {
        inQ = !inQ;
        continue;
      }
      if (ch === "," && !inQ) {
        out.push(cur.trim());
        cur = "";
      } else cur += ch;
    }
    out.push(cur.trim());
    return out;
  };

  const rows = lines.map(splitLine);
  const maxCols = Math.max(...rows.map((r) => r.length));
  if (maxCols < 4) return { error: "CSV must have at least 4 columns (Draft, TPC, MTC, LCF)." };
  const hasHeader = rows[0].some((c) => /[a-zA-Z]/.test(c));
  return { rows, maxCols, hasHeader, delimName };
}

export function guessCsvMapping(parsed: ParsedCsv, hasHeader: boolean): CsvColumnMapping {
  const maxCols = parsed.maxCols;
  const headers = hasHeader
    ? parsed.rows[0].map((c) => c.toLowerCase())
    : Array.from({ length: maxCols }, (_, i) => `col ${i + 1}`);

  const findCol = (pats: string[]) => headers.findIndex((c) => pats.some((p) => c.includes(p)));
  let iDraft = findCol(["draft", "draught", "mean", "d_m", "d(m)"]);
  let iDisp = findCol(["disp", "displacement", "delta", "displ"]);
  let iTpc = findCol(["tpc", "t.p.c", "t/cm"]);
  let iMtc = findCol(["mctc", "mtc", "m.t.c", "mt1", "moment"]);
  let iLcf = findCol(["lcf", "l.c.f", "xf", "flotation"]);
  const iTrim = findCol(["trim"]);

  if (iDraft < 0) iDraft = 0;
  if (iTpc < 0 || iMtc < 0 || iLcf < 0) {
    if (maxCols >= 5) {
      if (iDisp < 0) iDisp = 1;
      if (iTpc < 0) iTpc = 2;
      if (iLcf < 0) iLcf = 3;
      if (iMtc < 0) iMtc = 4;
    } else {
      iDisp = -1;
      if (iTpc < 0) iTpc = 1;
      if (iMtc < 0) iMtc = 2;
      if (iLcf < 0) iLcf = 3;
    }
  }
  return { iDraft, iDisp, iTpc, iMtc, iLcf, iTrim };
}

export function extractMappedCsvRows(
  parsed: ParsedCsv,
  hasHeader: boolean,
  map: CsvColumnMapping
): RawMappedHydroRow[] {
  const startIdx = hasHeader ? 1 : 0;
  const raw: RawMappedHydroRow[] = [];
  for (let i = startIdx; i < parsed.rows.length; i++) {
    const cols = parsed.rows[i];
    const d = num(cols[map.iDraft]);
    const disp = map.iDisp >= 0 ? num(cols[map.iDisp]) : NaN;
    const tpc = num(cols[map.iTpc]);
    const mtc = num(cols[map.iMtc]);
    const lcf = num(cols[map.iLcf]);
    const tr = map.iTrim >= 0 ? num(cols[map.iTrim]) : 0;

    if (map.iTrim >= 0 && Number.isFinite(tr) && Math.abs(tr) > 1e-3) continue;
    if (Number.isFinite(d) && Number.isFinite(tpc) && tpc > 0 && Number.isFinite(mtc) && mtc > 0 && Number.isFinite(lcf)) {
      raw.push({ draft: d, disp: Number.isFinite(disp) ? disp : NaN, tpc, mtc, lcf });
    }
  }
  raw.sort((a, b) => a.draft - b.draft);
  return raw;
}

export function analyzeAndConvertCsvLcf(rawRows: RawMappedHydroRow[], lbpRaw: string): CsvLcfAnalysis {
  const lbp = num(lbpRaw) > 0 ? num(lbpRaw) : 220.0;
  if (!rawRows.length) return { mode: "none", note: "No valid numeric rows found with current column mapping.", rows: [] };

  const lcfs = rawRows.map((r) => r.lcf);
  const minLcf = Math.min(...lcfs);
  const maxLcf = Math.max(...lcfs);
  const allPositive = minLcf >= 0;
  const isApDatum = allPositive && maxLcf >= lbp * 0.25;

  if (isApDatum) {
    const conv = (v: number) => lbp / 2.0 - v;
    const firstOrig = rawRows[0].lcf;
    const lastOrig = rawRows[rawRows.length - 1].lcf;
    const firstMid = conv(firstOrig);
    const lastMid = conv(lastOrig);
    return {
      mode: "ap_to_midship",
      note: `All positive LCF detected (${fmt(firstOrig, 2)} → ${fmt(lastOrig, 2)} m from AP) → Can convert to Midship (+Aft/−Fwd): ${fmtSigned(firstMid, 2)} → ${fmtSigned(lastMid, 2)} m (LBP ${fmt(lbp, 1)} m).`,
      rows: rawRows.map((r) => ({
        draft: r.draft.toFixed(2),
        disp: Number.isFinite(r.disp) ? String(r.disp) : "",
        tpc: String(r.tpc),
        mtc: String(r.mtc),
        lcf: conv(r.lcf).toFixed(2),
      })),
    };
  }

  const alreadyAftPos = rawRows.length < 2 || rawRows[rawRows.length - 1].lcf >= rawRows[0].lcf;
  const firstOrig = rawRows[0].lcf;
  const lastOrig = rawRows[rawRows.length - 1].lcf;
  if (alreadyAftPos) {
    return {
      mode: "already_midship",
      note: `Midship (+Aft / −Fwd) LCF detected (${fmtSigned(firstOrig, 2)} → ${fmtSigned(lastOrig, 2)} m). Ready to import ${rawRows.length} rows.`,
      rows: rawRows.map((r) => ({
        draft: r.draft.toFixed(2),
        disp: Number.isFinite(r.disp) ? String(r.disp) : "",
        tpc: String(r.tpc),
        mtc: String(r.mtc),
        lcf: r.lcf.toFixed(2),
      })),
    };
  }

  return {
    mode: "flipped_to_aft_pos",
    note: `Midship (+Fwd / −Aft) detected (${fmtSigned(firstOrig, 2)} → ${fmtSigned(lastOrig, 2)} m) → Flipping sign to +Aft / −Fwd (${fmtSigned(-firstOrig, 2)} → ${fmtSigned(-lastOrig, 2)} m).`,
    rows: rawRows.map((r) => ({
      draft: r.draft.toFixed(2),
      disp: Number.isFinite(r.disp) ? String(r.disp) : "",
      tpc: String(r.tpc),
      mtc: String(r.mtc),
      lcf: (-r.lcf).toFixed(2),
    })),
  };
}
