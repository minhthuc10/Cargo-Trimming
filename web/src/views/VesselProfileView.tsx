import { useRef, useState } from "react";
import { Field, FieldLabel } from "@ui-sdk/react/field";
import { HugeiconsIcon } from "@hugeicons/react";
import {
  Add01Icon,
  Copy01Icon,
  Delete02Icon,
  Layers01Icon,
  Upload01Icon,
} from "@hugeicons/core-free-icons";
import {
  GlassButton,
  GlassButtonGroup,
  GlassButtonGroupItem,
  GlassTabs,
} from "@/components/liquid-glass";
import { GlassInput } from "@/components/liquid-glass/glass-input";
import { toast } from "@/components/liquid-glass/glass-toast";
import { BulkCarrierSvg } from "@/components/BulkCarrierSvg";
import { NumInput, Panel, SectionHeader } from "@/components/FieldWidgets";
import { SAMPLE_1D_CSV } from "@/engine/csvMapper";
import { copyTextToClipboard, isIosDevice } from "@/engine/pdfAndBridge";
import { VESSEL_PRESETS } from "@/engine/presets";
import type { HoldItem, HydroRow, VesselMarks } from "@/engine/types";
import { useApp } from "@/store/AppContext";

const HULL_OPTIONS = [
  { value: "7" as const, label: "7 Holds (Panamax)" },
  { value: "9" as const, label: "9 Holds (Capesize)" },
];

export function VesselProfileView() {
  const { state, updateState, switchHoldCount, openCsvImport, setTab } = useApp();
  const [pasteOpen, setPasteOpen] = useState(false);
  const [pasteText, setPasteText] = useState("");
  const [showSetB, setShowSetB] = useState(false);
  const fileRef = useRef<HTMLInputElement | null>(null);

  const updateMark = (k: keyof VesselMarks, val: string) => {
    updateState((prev) => ({ ...prev, marks: { ...prev.marks, [k]: val } }));
  };

  const updateHold = (idx: number, patch: Partial<HoldItem>) => {
    updateState((prev) => ({
      ...prev,
      holds: prev.holds.map((h, i) => (i === idx ? { ...h, ...patch } : h)),
    }));
  };

  const updateHydroRow = (idx: number, patch: Partial<HydroRow>) => {
    updateState((prev) => ({
      ...prev,
      hydrostatics: prev.hydrostatics.map((r, i) => (i === idx ? { ...r, ...patch } : r)),
    }));
  };

  const addHydroRow = () => {
    updateState((prev) => ({
      ...prev,
      hydrostatics: [...prev.hydrostatics, { draft: "", disp: "", tpc: "", mtc: "", lcf: "" }],
    }));
  };

  const removeHydroRow = (idx: number) => {
    updateState((prev) => ({
      ...prev,
      hydrostatics: prev.hydrostatics.filter((_, i) => i !== idx),
    }));
  };

  const copyHydroCsv = async () => {
    const csv = [
      "Draft_m,Disp_mt,TPC,MTC,LCF_m",
      ...state.hydrostatics.map((r) => `${r.draft},${r.disp},${r.tpc},${r.mtc},${r.lcf}`),
    ].join("\n");
    await copyTextToClipboard(csv);
    toast.success("Copied Hydrostatic Table as CSV");
  };

  const handleFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      openCsvImport(String(reader.result || ""), file.name);
      if (fileRef.current) fileRef.current.value = "";
    };
    reader.readAsText(file);
  };

  return (
    <div className="flex flex-col gap-3">
      {/* Vessel Identity & Hull Configuration */}
      <Panel>
        <SectionHeader
          kicker="VESSEL PROFILE"
          title="Particulars & Load Lines"
          subtitle="All changes save automatically to the active fleet vessel"
          right={
            <GlassButton
              size="md"
              material="tinted"
              className="bg-slate-800 text-white dark:bg-sky-700"
              icon={<HugeiconsIcon icon={Layers01Icon} />}
              onClick={() => setTab("vessel_manager")}
            >
              Fleet Manager
            </GlassButton>
          }
        />

        <div className="mb-3 grid grid-cols-1 gap-3 sm:grid-cols-3">
          <Field>
            <FieldLabel className="mb-1 block text-xs font-semibold text-[var(--text-muted)]">
              Vessel Name
            </FieldLabel>
            <GlassInput
              size="sm"
              material="tinted"
              value={state.v_name}
              onValueChange={(v) => updateState((prev) => ({ ...prev, v_name: v }))}
              placeholder="MV Sakura Queen"
            />
          </Field>
          <Field>
            <FieldLabel className="mb-1 block text-xs font-semibold text-[var(--text-muted)]">
              IMO Number
            </FieldLabel>
            <GlassInput
              size="sm"
              material="tinted"
              value={state.v_imo}
              onValueChange={(v) => updateState((prev) => ({ ...prev, v_imo: v }))}
              placeholder="9816542"
            />
          </Field>
          <Field>
            <FieldLabel className="mb-1 block text-xs font-semibold text-[var(--text-muted)]">
              Flag State
            </FieldLabel>
            <GlassInput
              size="sm"
              material="tinted"
              value={state.v_flag}
              onValueChange={(v) => updateState((prev) => ({ ...prev, v_flag: v }))}
              placeholder="Panama"
            />
          </Field>
        </div>

        <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
          <span className="text-xs font-bold uppercase tracking-wider text-[var(--text-muted)]">
            Hull Configuration
          </span>
          <GlassTabs
            aria-label="Vessel hold layout"
            size="md"
            options={HULL_OPTIONS}
            value={String(state.holdCount) as "7" | "9"}
            onValueChange={(v) => switchHoldCount(v === "7" ? 7 : 9)}
          />
        </div>

        <BulkCarrierSvg holds={state.holds} subtitle={`LBP ${state.s_lbp} m • Lightship ${state.v_lightship} mt`} />

        <div className="mt-3 grid grid-cols-2 gap-3 sm:grid-cols-4">
          <NumInput label="LBP" value={state.s_lbp} onChange={(v) => updateState((prev) => ({ ...prev, s_lbp: v }))} unit="m" />
          <NumInput label="Lightship" value={state.v_lightship} onChange={(v) => updateState((prev) => ({ ...prev, v_lightship: v }))} unit="mt" />
          <NumInput label="Table Density" value={state.v_refDens} onChange={(v) => updateState((prev) => ({ ...prev, v_refDens: v }))} unit="t/m³" />
          <NumInput label="Keel Thickness" value={state.v_keel} onChange={(v) => updateState((prev) => ({ ...prev, v_keel: v }))} unit="m" />
          <NumInput label="Summer LL" value={state.v_llSummer} onChange={(v) => updateState((prev) => ({ ...prev, v_llSummer: v }))} unit="m" />
          <NumInput label="Tropical LL" value={state.v_llTropical} onChange={(v) => updateState((prev) => ({ ...prev, v_llTropical: v }))} unit="m" />
          <NumInput label="Winter LL" value={state.v_llWinter} onChange={(v) => updateState((prev) => ({ ...prev, v_llWinter: v }))} unit="m" />
          <NumInput label="FWA" value={state.v_fwa} onChange={(v) => updateState((prev) => ({ ...prev, v_fwa: v }))} unit="mm" />
          <NumInput label="Max FW Tank Cap" value={state.v_maxFwCap} onChange={(v) => updateState((prev) => ({ ...prev, v_maxFwCap: v }))} unit="m³" />
          <NumInput label="Trim Table Unit" value={state.s_tableUnit} onChange={(v) => updateState((prev) => ({ ...prev, s_tableUnit: v }))} unit="mt" />
        </div>
      </Panel>

      {/* Draft Mark Offsets */}
      <Panel>
        <SectionHeader
          kicker="MARK DISTANCES FROM PERPENDICULARS"
          title="Draft Mark Offsets (Set A & Set B)"
          subtitle="Sign convention: + towards AFT, − towards FWD from each perpendicular"
          right={
            <GlassButton
              size="sm"
              material="tinted"
              className="bg-slate-200 text-slate-900 dark:bg-slate-800 dark:text-slate-100"
              onClick={() => setShowSetB((v) => !v)}
            >
              {showSetB ? "Hide Set B & LBM" : "Show Set B & LBM"}
            </GlassButton>
          }
        />

        <div className="grid grid-cols-3 gap-3">
          <NumInput label="FWD Set A" value={state.marks.fA} onChange={(v) => updateMark("fA", v)} unit="m" signed />
          <NumInput label="MID Set A" value={state.marks.mA} onChange={(v) => updateMark("mA", v)} unit="m" signed />
          <NumInput label="AFT Set A" value={state.marks.aA} onChange={(v) => updateMark("aA", v)} unit="m" signed />
        </div>

        {showSetB && (
          <div className="mt-3 grid grid-cols-2 gap-3 border-t border-[var(--border)] pt-3 sm:grid-cols-5">
            <NumInput label="FWD Set B" value={state.marks.fB} onChange={(v) => updateMark("fB", v)} unit="m" signed />
            <NumInput label="MID Set B" value={state.marks.mB} onChange={(v) => updateMark("mB", v)} unit="m" signed />
            <NumInput label="AFT Set B" value={state.marks.aB} onChange={(v) => updateMark("aB", v)} unit="m" signed />
            <NumInput label="LBM A (opt.)" value={state.marks.lbmA} onChange={(v) => updateMark("lbmA", v)} unit="m" placeholder="auto" />
            <NumInput label="LBM B (opt.)" value={state.marks.lbmB} onChange={(v) => updateMark("lbmB", v)} unit="m" placeholder="auto" />
          </div>
        )}
      </Panel>

      {/* Cargo Hold LCGs & Capacities */}
      <Panel>
        <SectionHeader
          kicker="HOLD GEOMETRY"
          title={`Cargo Holds (${state.holdCount} Holds)`}
          subtitle="LCG measured from Midship (+Aft / −Fwd); Capacities in m³ (Grain)"
          right={
            <GlassButton
              size="sm"
              material="tinted"
              className="bg-slate-200 text-slate-900 dark:bg-slate-800 dark:text-slate-100"
              onClick={() => {
                const preset = VESSEL_PRESETS[state.holdCount];
                updateState((prev) => ({ ...prev, holds: preset.holds.map((h) => ({ ...h })) }));
                toast.info(`Loaded default ${state.holdCount}-Hold particulars`);
              }}
            >
              Load Default
            </GlassButton>
          }
        />

        <div className="grid grid-cols-1 gap-2 sm:grid-cols-2 lg:grid-cols-3">
          {state.holds.map((h, idx) => (
            <div key={h.id} className="grid grid-cols-[64px_1fr_1fr] items-end gap-2 rounded-xl border border-[var(--border)] bg-[var(--bg)] p-2.5">
              <div className="pb-2 text-sm font-extrabold text-[var(--navy)]">{h.name}</div>
              <NumInput label="LCG" value={h.lcg} onChange={(v) => updateHold(idx, { lcg: v })} unit="m" signed />
              <NumInput label="Cap" value={h.cap} onChange={(v) => updateHold(idx, { cap: v })} unit="m³" />
            </div>
          ))}
        </div>
      </Panel>

      {/* Hydrostatic Table & CSV Import */}
      <Panel>
        <SectionHeader
          kicker="HYDROSTATIC TABLE"
          title={`Hydrostatics (${state.hydrostatics.length} rows)`}
          subtitle="Import CSV/TXT with automatic column mapping and LCF Midship (+Aft / −Fwd) conversion"
          right={
            <GlassButtonGroup
              aria-label="Hydrostatic CSV tools"
              size="sm"
              className="bg-slate-200 text-slate-900 dark:bg-slate-800 dark:text-slate-100"
            >
              <GlassButtonGroupItem aria-label="Import CSV file" onClick={() => fileRef.current?.click()}>
                <HugeiconsIcon icon={Upload01Icon} />
              </GlassButtonGroupItem>
              <GlassButtonGroupItem onClick={() => setPasteOpen((v) => !v)}>Paste CSV</GlassButtonGroupItem>
              <GlassButtonGroupItem aria-label="Copy hydrostatic CSV" onClick={copyHydroCsv}>
                <HugeiconsIcon icon={Copy01Icon} />
              </GlassButtonGroupItem>
              <GlassButtonGroupItem onClick={() => openCsvImport(SAMPLE_1D_CSV, "Sample 1D Hydrostatics")}>
                Sample
              </GlassButtonGroupItem>
            </GlassButtonGroup>
          }
        />

        <input
          ref={fileRef}
          type="file"
          accept={isIosDevice() ? undefined : ".csv,.txt,.tsv,text/csv,text/plain"}
          className="hidden"
          onChange={handleFileChange}
        />

        {pasteOpen && (
          <div className="mb-3 flex flex-col gap-2 rounded-xl border border-[var(--border)] bg-[var(--bg)] p-3">
            <textarea
              rows={5}
              value={pasteText}
              onChange={(e) => setPasteText(e.target.value)}
              placeholder="Paste CSV or tab-separated hydrostatic table here (Draft, Disp, TPC, MTC, LCF)..."
              className="font-mono-num rounded-xl border border-[var(--border)] bg-[var(--panel)] p-2.5 text-xs outline-none focus:border-[var(--navy)]"
            />
            <div className="flex justify-end gap-2">
              <GlassButton
                size="sm"
                material="tinted"
                className="bg-slate-200 text-slate-900 dark:bg-slate-800 dark:text-slate-100"
                onClick={() => setPasteOpen(false)}
              >
                Cancel
              </GlassButton>
              <GlassButton
                size="sm"
                material="tinted"
                className="bg-sky-600 text-white"
                onClick={() => {
                  openCsvImport(pasteText, "Pasted Table");
                  setPasteOpen(false);
                }}
              >
                Map Columns &amp; Import
              </GlassButton>
            </div>
          </div>
        )}

        <div className="max-h-80 overflow-auto rounded-xl border border-[var(--border)]">
          <table className="w-full text-left text-xs">
            <thead className="sticky top-0 bg-[var(--panel-2)] text-[10px] uppercase tracking-wider text-[var(--text-muted)]">
              <tr>
                <th className="p-2">Draft (m)</th>
                <th className="p-2">Disp (mt)</th>
                <th className="p-2">TPC</th>
                <th className="p-2">MTC</th>
                <th className="p-2">LCF (m)</th>
                <th className="p-2 text-right">Row</th>
              </tr>
            </thead>
            <tbody className="font-mono-num">
              {state.hydrostatics.map((r, idx) => (
                <tr key={idx} className="border-t border-[var(--border)]/50">
                  {(["draft", "disp", "tpc", "mtc", "lcf"] as const).map((field) => (
                    <td key={field} className="p-1.5">
                      <input
                        type="text"
                        inputMode={field === "lcf" ? "text" : "decimal"}
                        value={r[field]}
                        onChange={(e) => updateHydroRow(idx, { [field]: e.target.value })}
                        className="w-full min-w-[66px] rounded-lg border border-[var(--border)] bg-[var(--bg)] px-2 py-1 text-xs font-semibold"
                      />
                    </td>
                  ))}
                  <td className="p-1.5 text-right">
                    <button
                      type="button"
                      onClick={() => removeHydroRow(idx)}
                      className="rounded-lg p-1.5 text-red-600 hover:bg-red-500/10"
                      aria-label={`Delete hydrostatic row ${idx + 1}`}
                    >
                      <HugeiconsIcon icon={Delete02Icon} size={15} />
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>

        <div className="mt-3 flex justify-end">
          <GlassButton
            size="sm"
            material="tinted"
            className="bg-sky-600 text-white"
            icon={<HugeiconsIcon icon={Add01Icon} />}
            onClick={addHydroRow}
          >
            Add Row
          </GlassButton>
        </div>
      </Panel>
    </div>
  );
}
