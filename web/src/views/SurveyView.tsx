import { HugeiconsIcon } from "@hugeicons/react";
import { ArrowRight02Icon, Bookmark01Icon, FloppyDiskIcon } from "@hugeicons/core-free-icons";
import {
  GlassActionButton,
  GlassBadge,
  GlassButton,
  GlassButtonGroup,
  GlassButtonGroupItem,
  GlassCard,
  GlassTabs,
} from "@/components/liquid-glass";
import { LedgerRow, NumInput, Panel, SectionHeader, StatusBanner } from "@/components/FieldWidgets";
import { MARK_STATIONS, hasMarkOffset, type MarkStationId } from "@/engine/draftSurvey";
import { fmt, fmtComma, fmtSigned, fmtTrim, num } from "@/engine/format";
import type { HydroMode, MarkSet, SurveyStageInput } from "@/engine/types";
import { useApp } from "@/store/AppContext";

const STAGE_OPTIONS = [
  { value: "0" as const, label: "Initial" },
  { value: "1" as const, label: "Intermediate" },
  { value: "2" as const, label: "Final" },
];

const HYDRO_MODE_OPTIONS = [
  { value: "csv" as const, label: "Table CSV" },
  { value: "manual" as const, label: "Manual" },
];

export function SurveyView() {
  const {
    state,
    surveyCalc,
    savedSurveys,
    updateState,
    sendDraftsToTrimming,
    openSaveSurveyDialog,
    setSavedSurveysOpen,
  } = useApp();

  const stageIdx = Number(state.surveySub) as 0 | 1 | 2;
  const sv = state.surveys[stageIdx];
  const stCalc = surveyCalc.stages[stageIdx];

  const updateStage = (patch: Partial<SurveyStageInput>) => {
    updateState((prev) => {
      const next = [...prev.surveys] as typeof prev.surveys;
      next[stageIdx] = { ...next[stageIdx], ...patch };
      return { ...prev, surveys: next };
    });
  };

  const setStationMark = (station: MarkStationId, setVal: MarkSet) => {
    if (!hasMarkOffset(state.marks, station, setVal)) return;
    updateStage({ ab: { ...sv.ab, [station]: setVal } });
  };

  const setAllMarks = (setVal: MarkSet) => {
    updateStage({
      ab: {
        fwd: hasMarkOffset(state.marks, "fwd", setVal) ? setVal : sv.ab.fwd,
        mid: hasMarkOffset(state.marks, "mid", setVal) ? setVal : sv.ab.mid,
        aft: hasMarkOffset(state.marks, "aft", setVal) ? setVal : sv.ab.aft,
      },
    });
  };

  const meanPair = (a: string, b: string) => {
    const na = num(a);
    const nb = num(b);
    return Number.isFinite(na) && Number.isFinite(nb) ? fmt((na + nb) / 2, 3) : "—";
  };

  const hogTag =
    stCalc.valid && stCalc.geom
      ? Math.abs(stCalc.geom.hogSag) < 0.0005
        ? "EVEN"
        : stCalc.geom.hogSag > 0
          ? "SAG"
          : "HOG"
      : null;

  const hasAnyB = MARK_STATIONS.some((s) => hasMarkOffset(state.marks, s.id, "B"));

  return (
    <div className="flex flex-col gap-3">
      {/* Maritime Hero Banner with Floating Clear GlassCard KPIs */}
      <div className="maritime-hero-bg relative overflow-hidden rounded-2xl p-4 text-white">
        <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
          <GlassTabs
            aria-label="Draft survey stage"
            size="md"
            options={STAGE_OPTIONS}
            value={state.surveySub}
            onValueChange={(v) => updateState((prev) => ({ ...prev, surveySub: v }))}
          />
          <div className="flex items-center gap-2">
            <GlassButton
              size="md"
              material="clear"
              icon={<HugeiconsIcon icon={Bookmark01Icon} />}
              onClick={() => setSavedSurveysOpen(true)}
            >
              Saved ({savedSurveys.length})
            </GlassButton>
            <GlassActionButton
              size="md"
              material="tinted"
              className="bg-amber-500 text-slate-950"
              pendingLabel="Opening"
              successLabel="Ready"
              resetAfter={900}
              onAction={async () => {
                openSaveSurveyDialog(state.activeSavedSurveyId);
              }}
            >
              Save Survey
            </GlassActionButton>
          </div>
        </div>

        <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
          <GlassCard material="clear" className="p-3.5">
            <div className="flex items-center justify-between gap-2">
              <span className="text-[11px] font-bold tracking-wider uppercase text-slate-600 dark:text-sky-100/80">
                Quarter Mean (MMM)
              </span>
              {hogTag && <GlassBadge>{hogTag}</GlassBadge>}
            </div>
            <div className="font-mono-num mt-1 text-2xl font-extrabold text-slate-900 dark:text-white">
              {stCalc.valid && stCalc.geom ? `${fmt(stCalc.geom.quarterMean, 3)} m` : "—"}
            </div>
            <div className="mt-0.5 text-xs text-slate-600 dark:text-sky-100/80">
              {stCalc.valid && stCalc.geom ? fmtTrim(stCalc.geom.trueTrim) : "Enter 6 drafts"}
            </div>
          </GlassCard>

          <GlassCard material="clear" className="p-3.5">
            <span className="text-[11px] font-bold tracking-wider uppercase text-slate-600 dark:text-sky-100/80">
              Net Displacement
            </span>
            <div className="font-mono-num mt-1 text-2xl font-extrabold text-slate-900 dark:text-white">
              {stCalc.valid ? `${fmtComma(stCalc.netDisp, 1)} mt` : "—"}
            </div>
            <div className="mt-0.5 text-xs text-slate-600 dark:text-sky-100/80">
              {stCalc.valid ? `Corr. Disp ${fmtComma(stCalc.correctedDisp, 1)} mt` : "Awaiting valid calculation"}
            </div>
          </GlassCard>

          <GlassCard material="clear" className="p-3.5">
            <span className="text-[11px] font-bold tracking-wider uppercase text-amber-800 dark:text-amber-200">
              Cargo Remaining
            </span>
            <div className="font-mono-num mt-1 text-2xl font-extrabold text-amber-700 dark:text-amber-300">
              {Number.isFinite(surveyCalc.remainingCargo)
                ? `${fmtComma(surveyCalc.remainingCargo, 1)} mt`
                : "—"}
            </div>
            <div className="mt-0.5 truncate text-xs text-slate-600 dark:text-sky-100/80">
              {Number.isFinite(surveyCalc.loadedCargo)
                ? `Loaded ${fmtComma(surveyCalc.loadedCargo, 1)} mt`
                : "Set Target B/L & Initial/Final"}
            </div>
          </GlassCard>
        </div>
      </div>

      {/* Main 2-column workspace */}
      <div className="grid grid-cols-1 gap-3 xl:grid-cols-[minmax(0,1.08fr)_minmax(0,0.92fr)]">
        {/* Left: Observed Draft Readings + Hydrostatic Source */}
        <div className="flex flex-col gap-3">
          <Panel>
            <SectionHeader
              kicker="OBSERVED DRAUGHTS"
              title="Draft Mark Readings"
              subtitle={`LBP ${state.s_lbp} m • Tap A/B per station for mark offsets`}
              right={
                <GlassButtonGroup
                  aria-label="Apply draft mark set to all stations"
                  size="sm"
                  className="bg-slate-200 text-slate-900 dark:bg-slate-800 dark:text-slate-100"
                >
                  <GlassButtonGroupItem onClick={() => setAllMarks("A")}>Set A</GlassButtonGroupItem>
                  <GlassButtonGroupItem disabled={!hasAnyB} onClick={() => setAllMarks("B")}>
                    Set B
                  </GlassButtonGroupItem>
                </GlassButtonGroup>
              }
            />

            <div className="mb-3 grid grid-cols-1 gap-3 sm:grid-cols-2">
              <NumInput
                label="Dock Water Density"
                value={sv.dens}
                onChange={(v) => updateStage({ dens: v })}
                unit="t/m³"
                placeholder="1.025"
              />
              <NumInput
                label="Vessel Constant"
                value={state.v_constant}
                onChange={(v) => updateState((prev) => ({ ...prev, v_constant: v }))}
                unit="mt"
                signed
                placeholder="0.0"
              />
            </div>

            {/* Draft Readings Table Grid */}
            <div>
              <div className="grid grid-cols-[54px_minmax(0,1fr)_minmax(0,1fr)_68px_72px] items-center gap-2 pb-1.5 text-[11px] font-bold uppercase tracking-wider text-[var(--text-muted)]">
                <span>Station</span>
                <span>Port (m)</span>
                <span>Stbd (m)</span>
                <span className="text-right">Mean</span>
                <span className="text-center">Mark</span>
              </div>

              {(
                [
                  { id: "fwd" as const, label: "FWD", pKey: "fp" as const, sKey: "fs" as const },
                  { id: "mid" as const, label: "MID", pKey: "mp" as const, sKey: "ms" as const },
                  { id: "aft" as const, label: "AFT", pKey: "ap" as const, sKey: "as" as const },
                ] as const
              ).map((row) => {
                const canA = hasMarkOffset(state.marks, row.id, "A");
                const canB = hasMarkOffset(state.marks, row.id, "B");
                return (
                  <div
                    key={row.id}
                    className="grid grid-cols-[54px_minmax(0,1fr)_minmax(0,1fr)_68px_72px] items-center gap-2 border-t border-[var(--border)]/60 py-2"
                  >
                    <div>
                      <div className="text-xs font-bold text-[var(--text)]">{row.label}</div>
                      <div className="font-mono-num text-[10px] text-[var(--text-muted)]">
                        {sv.ab[row.id] === "B" ? state.marks[row.id === "fwd" ? "fB" : row.id === "mid" ? "mB" : "aB"] || "—" : state.marks[row.id === "fwd" ? "fA" : row.id === "mid" ? "mA" : "aA"] || "—"}m
                      </div>
                    </div>
                    <NumInput
                      value={sv[row.pKey]}
                      onChange={(v) => updateStage({ [row.pKey]: v })}
                      placeholder="0.00"
                    />
                    <NumInput
                      value={sv[row.sKey]}
                      onChange={(v) => updateStage({ [row.sKey]: v })}
                      placeholder="0.00"
                    />
                    <div className="font-mono-num text-right text-sm font-bold text-[var(--navy)]">
                      {meanPair(sv[row.pKey], sv[row.sKey])}
                    </div>
                    <div className="flex justify-center">
                      <GlassButtonGroup
                        aria-label={`${row.label} mark offset set`}
                        size="sm"
                        className="bg-slate-200 text-slate-900 dark:bg-slate-800 dark:text-slate-100"
                      >
                        <GlassButtonGroupItem
                          disabled={!canA}
                          aria-pressed={sv.ab[row.id] === "A"}
                          className={sv.ab[row.id] === "A" ? "font-bold text-sky-600 dark:text-sky-300" : ""}
                          onClick={() => setStationMark(row.id, "A")}
                        >
                          A
                        </GlassButtonGroupItem>
                        <GlassButtonGroupItem
                          disabled={!canB}
                          aria-pressed={sv.ab[row.id] === "B"}
                          className={sv.ab[row.id] === "B" ? "font-bold text-amber-600 dark:text-amber-300" : ""}
                          onClick={() => setStationMark(row.id, "B")}
                        >
                          B
                        </GlassButtonGroupItem>
                      </GlassButtonGroup>
                    </div>
                  </div>
                );
              })}
            </div>
          </Panel>

          {/* Hydrostatic Source Panel */}
          <Panel>
            <SectionHeader
              kicker="HYDROSTATIC SOURCE"
              title="Hydrostatic Values"
              subtitle={stCalc.valid && stCalc.hydro ? stCalc.hydro.note : "Choose Vessel CSV Table or Manual entry"}
              right={
                <GlassTabs
                  aria-label="Hydrostatic input mode"
                  size="sm"
                  options={HYDRO_MODE_OPTIONS}
                  value={sv.hydroMode}
                  onValueChange={(v: HydroMode) => updateStage({ hydroMode: v })}
                />
              }
            />

            {sv.hydroMode === "manual" ? (
              <div className="grid grid-cols-2 gap-3 sm:grid-cols-3">
                <NumInput label="Displacement" value={sv.mDisp} onChange={(v) => updateStage({ mDisp: v })} unit="mt" />
                <NumInput label="TPC" value={sv.mTpc} onChange={(v) => updateStage({ mTpc: v })} unit="t/cm" />
                <NumInput label="LCF (⊗ +Aft)" value={sv.mLcf} onChange={(v) => updateStage({ mLcf: v })} unit="m" signed />
                <NumInput label="MTC −0.50m" value={sv.mMctM} onChange={(v) => updateStage({ mMctM: v })} unit="t-m" />
                <NumInput label="MTC +0.50m" value={sv.mMctP} onChange={(v) => updateStage({ mMctP: v })} unit="t-m" />
              </div>
            ) : (
              <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
                <div className="rounded-xl bg-[var(--bg)] p-2.5">
                  <div className="text-[10px] font-bold uppercase text-[var(--text-muted)]">Disp</div>
                  <div className="font-mono-num text-sm font-bold">{stCalc.valid ? fmtComma(stCalc.hydro?.disp, 1) : "—"}</div>
                </div>
                <div className="rounded-xl bg-[var(--bg)] p-2.5">
                  <div className="text-[10px] font-bold uppercase text-[var(--text-muted)]">TPC</div>
                  <div className="font-mono-num text-sm font-bold">{stCalc.valid ? fmt(stCalc.hydro?.tpc, 2) : "—"}</div>
                </div>
                <div className="rounded-xl bg-[var(--bg)] p-2.5">
                  <div className="text-[10px] font-bold uppercase text-[var(--text-muted)]">LCF (+Aft)</div>
                  <div className="font-mono-num text-sm font-bold">{stCalc.valid ? fmtSigned(stCalc.hydro?.lcfSurvey, 2) : "—"}</div>
                </div>
                <div className="rounded-xl bg-[var(--bg)] p-2.5">
                  <div className="text-[10px] font-bold uppercase text-[var(--text-muted)]">ΔMTC ±0.5</div>
                  <div className="font-mono-num text-sm font-bold">{stCalc.valid ? fmt(stCalc.hydro?.dmz, 1) : "—"}</div>
                </div>
              </div>
            )}
          </Panel>
        </div>

        {/* Right: Live Calculation Ledger */}
        <Panel className="flex flex-col justify-between gap-3">
          <div>
            <SectionHeader
              kicker="SURVEY LEDGER"
              title={`${STAGE_OPTIONS[stageIdx].label} Calculation`}
              subtitle={stCalc.valid && stCalc.geom ? `LBM ${fmt(stCalc.geom.lbm, 2)} m • Lookup ${fmt(stCalc.geom.lookupDraft, 3)} m` : undefined}
            />

            {!stCalc.valid ? (
              <StatusBanner kind="error">{stCalc.error || "Complete survey inputs to calculate."}</StatusBanner>
            ) : (
              <div className="flex flex-col">
                <LedgerRow label="Draft at FP (corr.)" value={`${fmt(stCalc.geom?.fwd, 3)} m`} sub={`Corr ${fmtSigned(stCalc.geom?.fwdCorr, 3)} m`} />
                <LedgerRow label="Draft at MP (corr.)" value={`${fmt(stCalc.geom?.mid, 3)} m`} sub={`Corr ${fmtSigned(stCalc.geom?.midCorr, 3)} m`} />
                <LedgerRow label="Draft at AP (corr.)" value={`${fmt(stCalc.geom?.aft, 3)} m`} sub={`Corr ${fmtSigned(stCalc.geom?.aftCorr, 3)} m`} />
                <LedgerRow label="True Trim (A − F)" value={`${fmtSigned(stCalc.geom?.trueTrim, 3)} m`} />
                <LedgerRow label="Mean of Means / QM" value={`${fmt(stCalc.geom?.meanOfMeans, 3)} / ${fmt(stCalc.geom?.quarterMean, 3)} m`} />
                <LedgerRow label="1st Trim Correction" value={`${fmtSigned(stCalc.firstTrimCorr, 1)} mt`} />
                <LedgerRow label="2nd Trim Correction" value={`${fmtSigned(stCalc.secondTrimCorr, 1)} mt`} />
                <LedgerRow label="Trim-Corrected Disp." value={`${fmtComma(stCalc.trimCorrDisp, 1)} mt`} />
                <LedgerRow label="Density Correction" value={`${fmtSigned(stCalc.densityCorr, 1)} mt`} sub={`ρ ${fmt(stCalc.dockDens, 4)} / ${fmt(stCalc.refDens, 3)}`} />
                <LedgerRow label="Final Displacement" value={`${fmtComma(stCalc.correctedDisp, 1)} mt`} tone="navy" />
                <LedgerRow label="Total Deductibles" value={`− ${fmtComma(stCalc.deductions?.total, 1)} mt`} />
                <LedgerRow label="Final Net Displacement" value={`${fmtComma(stCalc.netDisp, 1)} mt`} tone="amber" />
                <LedgerRow label="Deadweight (DWT)" value={`${fmtComma(stCalc.dwt, 1)} mt`} />
                <LedgerRow label="Est. Cargo on Board" value={`${fmtComma(stCalc.cargoOnBoard, 1)} mt`} tone="green" />
              </div>
            )}
          </div>

          <div className="flex flex-wrap items-center justify-end gap-2 border-t border-[var(--border)] pt-3">
            <GlassButton
              size="md"
              material="tinted"
              className="bg-slate-800 text-white dark:bg-sky-700"
              icon={<HugeiconsIcon icon={FloppyDiskIcon} />}
              onClick={() => openSaveSurveyDialog(state.activeSavedSurveyId)}
            >
              Archive Snapshot
            </GlassButton>
            <GlassButton
              size="md"
              material="tinted"
              className="bg-sky-600 text-white"
              icon={<HugeiconsIcon icon={ArrowRight02Icon} />}
              iconPosition="end"
              disabled={!stCalc.valid}
              onClick={() => sendDraftsToTrimming(stageIdx)}
            >
              Send Drafts to Trimming
            </GlassButton>
          </div>
        </Panel>
      </div>
    </div>
  );
}
