import { Field, FieldLabel } from "@ui-sdk/react/field";
import { HugeiconsIcon } from "@hugeicons/react";
import {
  ArrowRight02Icon,
  Bookmark01Icon,
  Copy01Icon,
  FloppyDiskIcon,
  PrinterIcon,
} from "@hugeicons/core-free-icons";
import {
  GlassActionButton,
  GlassButton,
  GlassCard,
  GlassTabs,
} from "@/components/liquid-glass";
import { Checkbox } from "@/components/liquid-glass/controls/Checkbox";
import { GlassInput } from "@/components/liquid-glass/glass-input";
import { toast } from "@/components/liquid-glass/glass-toast";
import { LedgerRow, NumInput, Panel, SectionHeader, StatusBanner } from "@/components/FieldWidgets";
import { buildSurveyPdfPayload, buildSurveyPlainText } from "@/engine/draftSurvey";
import { fmt, fmtComma, fmtSigned } from "@/engine/format";
import { copyTextToClipboard, exportSurveyPdf, triggerPrint } from "@/engine/pdfAndBridge";
import type { ComparePair, ReportView as ReportViewMode } from "@/engine/types";
import { useApp } from "@/store/AppContext";

const REPORT_VIEW_OPTIONS = [
  { value: "0" as const, label: "Initial" },
  { value: "1" as const, label: "Interm." },
  { value: "2" as const, label: "Final" },
  { value: "compare" as const, label: "Compare" },
];

const COMPARE_PAIR_OPTIONS = [
  { value: "0-2" as const, label: "Initial → Final" },
  { value: "0-1" as const, label: "Initial → Interm." },
];

export function ReportView() {
  const {
    state,
    surveyCalc,
    savedSurveys,
    updateState,
    sendDraftsToTrimming,
    openSaveSurveyDialog,
    setSavedSurveysOpen,
  } = useApp();

  const rv = state.reportView;
  const activeDateIdx = (rv === "0" ? 0 : rv === "1" ? 1 : 2) as 0 | 1 | 2;
  const pairEndIdx = (state.comparePair === "0-1" ? 1 : 2) as 1 | 2;
  const endStage = surveyCalc.stages[pairEndIdx];
  const endName = pairEndIdx === 1 ? "Intermediate" : "Final";
  const cargoDiff =
    surveyCalc.s0.valid && endStage.valid && surveyCalc.s0.netDisp !== undefined && endStage.netDisp !== undefined
      ? endStage.netDisp - surveyCalc.s0.netDisp
      : NaN;

  const pdfPayload = buildSurveyPdfPayload(state, surveyCalc);

  const handleExportPdf = async () => {
    const safeVessel = (state.v_name || "DraftSurvey").replace(/[^a-zA-Z0-9_-]+/g, "_");
    const tag = rv === "compare" ? `Initial_to_${endName}` : ["Initial", "Intermediate", "Final"][activeDateIdx];
    const fileName = `${safeVessel}_DraftSurvey_${tag}.pdf`;
    await exportSurveyPdf(pdfPayload, fileName);
    toast.success(`Exported ${fileName}`);
  };

  return (
    <div className="flex flex-col gap-3">
      {/* Hero Report Bar */}
      <div className="maritime-hero-bg rounded-2xl p-4 text-white">
        <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
          <GlassTabs
            aria-label="Draft survey report view"
            size="md"
            options={REPORT_VIEW_OPTIONS}
            value={rv}
            onValueChange={(v: ReportViewMode) => updateState((prev) => ({ ...prev, reportView: v }))}
          />
          <div className="flex flex-wrap items-center gap-2">
            <GlassButton
              size="md"
              material="clear"
              icon={<HugeiconsIcon icon={Copy01Icon} />}
              onClick={async () => {
                await copyTextToClipboard(buildSurveyPlainText(state, surveyCalc));
                toast.success("Copied report text to clipboard");
              }}
            >
              Copy
            </GlassButton>
            <GlassButton
              size="md"
              material="clear"
              icon={<HugeiconsIcon icon={PrinterIcon} />}
              onClick={() => triggerPrint()}
            >
              Print A4
            </GlassButton>
            <GlassActionButton
              size="md"
              material="tinted"
              className="bg-amber-500 text-slate-950"
              pendingLabel="Generating PDF"
              successLabel="PDF Saved"
              resetAfter={1800}
              onAction={handleExportPdf}
            >
              Export A4 PDF
            </GlassActionButton>
          </div>
        </div>

        <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
          <GlassCard material="clear" className="p-3.5">
            <div className="text-[11px] font-bold uppercase tracking-wider text-amber-800 dark:text-amber-200">
              {Number.isFinite(cargoDiff) ? (cargoDiff >= 0 ? "Cargo Loaded" : "Cargo Discharged") : "Cargo Change"}
            </div>
            <div className="font-mono-num mt-1 text-2xl font-extrabold text-amber-700 dark:text-amber-300">
              {Number.isFinite(cargoDiff) ? `${fmtComma(Math.abs(cargoDiff), 2)} mt` : "—"}
            </div>
            <div className="mt-0.5 text-xs text-slate-600 dark:text-sky-100/85">
              {endName} Net − Initial Net
            </div>
          </GlassCard>

          <GlassCard material="clear" className="p-3.5">
            <div className="text-[11px] font-bold uppercase tracking-wider text-slate-600 dark:text-sky-100/80">
              Remaining to Load
            </div>
            <div className="font-mono-num mt-1 text-2xl font-extrabold text-slate-900 dark:text-white">
              {Number.isFinite(surveyCalc.remainingCargo) ? `${fmtComma(surveyCalc.remainingCargo, 1)} mt` : "—"}
            </div>
            <div className="mt-0.5 text-xs text-slate-600 dark:text-sky-100/85">
              Target {fmtComma(surveyCalc.targetCargo, 0)} mt
            </div>
          </GlassCard>

          <GlassCard material="clear" className="p-3.5">
            <div className="text-[11px] font-bold uppercase tracking-wider text-slate-600 dark:text-sky-100/80">
              Saved Archive
            </div>
            <div className="mt-2 flex items-center gap-2">
              <GlassButton
                size="sm"
                material="tinted"
                className="bg-slate-200 text-slate-900 dark:bg-slate-800 dark:text-white"
                icon={<HugeiconsIcon icon={FloppyDiskIcon} />}
                onClick={() => openSaveSurveyDialog(state.activeSavedSurveyId)}
              >
                Save
              </GlassButton>
              <GlassButton
                size="sm"
                material="tinted"
                className="bg-slate-200 text-slate-900 dark:bg-slate-800 dark:text-white"
                icon={<HugeiconsIcon icon={Bookmark01Icon} />}
                onClick={() => setSavedSurveysOpen(true)}
              >
                Recall ({savedSurveys.length})
              </GlassButton>
            </div>
          </GlassCard>
        </div>
      </div>

      <div className="grid grid-cols-1 gap-3 xl:grid-cols-[minmax(0,0.9fr)_minmax(0,1.1fr)]">
        {/* Left: Voyage Details, Signatories & Remarks */}
        <div className="flex flex-col gap-3 min-w-0">
          <Panel>
            <SectionHeader kicker="VOYAGE PARTICULARS" title="Report Metadata" />
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
              <Field>
                <FieldLabel className="mb-1 block text-xs font-semibold text-[var(--text-muted)]">
                  Port of Loading (POL)
                </FieldLabel>
                <GlassInput
                  size="sm"
                  material="tinted"
                  value={state.v_pol}
                  onValueChange={(v) => updateState((prev) => ({ ...prev, v_pol: v }))}
                  placeholder="Port Hedland"
                />
              </Field>
              <Field>
                <FieldLabel className="mb-1 block text-xs font-semibold text-[var(--text-muted)]">
                  Port of Discharge (POD)
                </FieldLabel>
                <GlassInput
                  size="sm"
                  material="tinted"
                  value={state.v_pod}
                  onValueChange={(v) => updateState((prev) => ({ ...prev, v_pod: v }))}
                  placeholder="Qingdao"
                />
              </Field>
              <Field>
                <FieldLabel className="mb-1 block text-xs font-semibold text-[var(--text-muted)]">
                  Cargo Description
                </FieldLabel>
                <GlassInput
                  size="sm"
                  material="tinted"
                  value={state.v_cargoDesc}
                  onValueChange={(v) => updateState((prev) => ({ ...prev, v_cargoDesc: v }))}
                  placeholder="Iron Ore Fines"
                />
              </Field>
              <NumInput
                label="Target / B/L Cargo"
                value={state.v_targetCargo}
                onChange={(v) => updateState((prev) => ({ ...prev, v_targetCargo: v }))}
                unit="mt"
              />
              <label className="flex flex-col gap-1 sm:col-span-2">
                <span className="text-[11px] font-semibold text-[var(--text-muted)]">
                  Report Date ({["Initial", "Intermediate", "Final"][activeDateIdx]} Survey)
                </span>
                <input
                  type="date"
                  value={state.surveys[activeDateIdx].date}
                  onChange={(e) =>
                    updateState((prev) => {
                      const next = [...prev.surveys] as typeof prev.surveys;
                      next[activeDateIdx] = { ...next[activeDateIdx], date: e.target.value };
                      return { ...prev, surveys: next };
                    })
                  }
                  className="h-10 rounded-xl border border-[var(--border)] bg-[var(--bg)] px-3 text-sm font-semibold text-[var(--text)]"
                />
              </label>
            </div>
          </Panel>

          <Panel>
            <SectionHeader kicker="SIGNATORIES & REMARKS" title="Certificate Footer" />
            <div className="flex flex-col gap-2.5">
              {state.signatures.map((sig, idx) => (
                <div
                  key={sig.pos}
                  className="grid grid-cols-1 items-center gap-2 rounded-xl border border-[var(--border)] bg-[var(--bg)] p-2.5 sm:grid-cols-[100px_minmax(0,1fr)_minmax(0,1fr)]"
                >
                  <Checkbox
                    label={sig.pos}
                    checked={sig.enabled}
                    theme={state.theme}
                    size="sm"
                    onChange={(checked) =>
                      updateState((prev) => ({
                        ...prev,
                        signatures: prev.signatures.map((s, i) => (i === idx ? { ...s, enabled: checked } : s)),
                      }))
                    }
                  />
                  <input
                    type="text"
                    disabled={!sig.enabled}
                    value={sig.label}
                    onChange={(e) =>
                      updateState((prev) => ({
                        ...prev,
                        signatures: prev.signatures.map((s, i) => (i === idx ? { ...s, label: e.target.value } : s)),
                      }))
                    }
                    placeholder="Title"
                    className="h-9 w-full min-w-0 rounded-lg border border-[var(--border)] bg-[var(--panel)] px-2.5 text-xs font-semibold disabled:opacity-50"
                  />
                  <input
                    type="text"
                    disabled={!sig.enabled}
                    value={sig.name}
                    onChange={(e) =>
                      updateState((prev) => ({
                        ...prev,
                        signatures: prev.signatures.map((s, i) => (i === idx ? { ...s, name: e.target.value } : s)),
                      }))
                    }
                    placeholder="Name"
                    className="h-9 w-full min-w-0 rounded-lg border border-[var(--border)] bg-[var(--panel)] px-2.5 text-xs font-semibold disabled:opacity-50"
                  />
                </div>
              ))}

              <label className="mt-1 flex flex-col gap-1">
                <div className="flex justify-between text-[11px] font-semibold text-[var(--text-muted)]">
                  <span>Remarks</span>
                  <span>{state.sv_remark.length}/300</span>
                </div>
                <textarea
                  maxLength={300}
                  rows={3}
                  value={state.sv_remark}
                  onChange={(e) => updateState((prev) => ({ ...prev, sv_remark: e.target.value }))}
                  placeholder="Optional survey remarks, sea state, swell, ballast condition..."
                  className="rounded-xl border border-[var(--border)] bg-[var(--bg)] p-2.5 text-xs text-[var(--text)] outline-none focus:border-[var(--navy)]"
                />
              </label>
            </div>
          </Panel>
        </div>

        {/* Right: Report Ledger / Comparison Table */}
        <Panel className="flex flex-col justify-between gap-3">
          <div>
            <SectionHeader
              kicker="SURVEY CERTIFICATE PREVIEW"
              title={rv === "compare" ? `Comparison: Initial vs ${endName}` : `${["Initial", "Intermediate", "Final"][activeDateIdx]} Summary`}
              right={
                rv === "compare" ? (
                  <GlassTabs
                    aria-label="Comparison pair"
                    size="sm"
                    options={COMPARE_PAIR_OPTIONS}
                    value={state.comparePair}
                    onValueChange={(v: ComparePair) => updateState((prev) => ({ ...prev, comparePair: v }))}
                  />
                ) : undefined
              }
            />

            {rv === "compare" ? (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead>
                    <tr className="border-b border-[var(--border)] text-[10px] uppercase tracking-wider text-[var(--text-muted)]">
                      <th className="py-2 pr-2">Item</th>
                      <th className="py-2 px-2 text-right">Initial</th>
                      <th className="py-2 pl-2 text-right">{endName}</th>
                    </tr>
                  </thead>
                  <tbody className="font-mono-num">
                    {pdfPayload.calcRows
                      .filter((r) => r.type === "row")
                      .map((r, i) => (
                        <tr
                          key={i}
                          className={`border-b border-[var(--border)]/50 ${
                            r.tone === "strong" ? "bg-sky-500/12 font-bold" : ""
                          }`}
                        >
                          <td className="py-1.5 pr-2 font-sans text-[var(--text-muted)]">{r.label}</td>
                          <td className="py-1.5 px-2 text-right">{r.col1}</td>
                          <td className="py-1.5 pl-2 text-right font-semibold">{r.col2}</td>
                        </tr>
                      ))}
                    <tr className="bg-amber-500/15 font-bold">
                      <td className="py-2 pr-2 font-sans">Net Displacement (mt)</td>
                      <td className="py-2 px-2 text-right">
                        {surveyCalc.s0.valid ? fmtComma(surveyCalc.s0.netDisp, 1) : "—"}
                      </td>
                      <td className="py-2 pl-2 text-right">
                        {endStage.valid ? fmtComma(endStage.netDisp, 1) : "—"}
                      </td>
                    </tr>
                  </tbody>
                </table>
              </div>
            ) : (() => {
                const st = surveyCalc.stages[activeDateIdx];
                if (!st.valid || !st.geom) {
                  return <StatusBanner kind="error">{st.error || "Complete survey readings first."}</StatusBanner>;
                }
                return (
                  <div className="flex flex-col">
                    <LedgerRow label="Draft at FP / MP / AP" value={`${fmt(st.geom.fwd, 3)} / ${fmt(st.geom.mid, 3)} / ${fmt(st.geom.aft, 3)} m`} />
                    <LedgerRow label="Quarter Mean (MMM)" value={`${fmt(st.geom.quarterMean, 3)} m`} />
                    <LedgerRow label="Actual Trim" value={`${fmtSigned(st.geom.trueTrim, 3)} m`} />
                    <LedgerRow label="Displacement at Mean Draft" value={`${fmtComma(st.hydro?.disp, 1)} mt`} />
                    <LedgerRow label="1st / 2nd Trim Correction" value={`${fmtSigned(st.firstTrimCorr, 1)} / ${fmtSigned(st.secondTrimCorr, 1)} mt`} />
                    <LedgerRow label="Density Correction" value={`${fmtSigned(st.densityCorr, 1)} mt`} />
                    <LedgerRow label="Final Displacement" value={`${fmtComma(st.correctedDisp, 1)} mt`} tone="navy" />
                    <LedgerRow label="Total Deductibles" value={`${fmtComma(st.deductions?.total, 1)} mt`} />
                    <LedgerRow label="Final Net Displacement" value={`${fmtComma(st.netDisp, 1)} mt`} tone="amber" />
                  </div>
                );
              })()}
          </div>

          <div className="flex flex-wrap items-center justify-between gap-2 border-t border-[var(--border)] pt-3">
            <span className="text-xs text-[var(--text-muted)]">
              Bridge active survey drafts directly into Cargo Trimming
            </span>
            <GlassButton
              size="md"
              material="tinted"
              className="bg-sky-600 text-white"
              icon={<HugeiconsIcon icon={ArrowRight02Icon} />}
              iconPosition="end"
              onClick={() => sendDraftsToTrimming()}
            >
              Send to Trimming
            </GlassButton>
          </div>
        </Panel>
      </div>
    </div>
  );
}
