import { HugeiconsIcon } from "@hugeicons/react";
import { ArrowDown01Icon, Copy01Icon } from "@hugeicons/core-free-icons";
import {
  GlassButton,
  GlassButtonGroup,
  GlassButtonGroupItem,
  GlassTabs,
} from "@/components/liquid-glass";
import { RangeSlider } from "@/components/liquid-glass/controls/RangeSlider";
import { toast } from "@/components/liquid-glass/glass-toast";
import { BulkCarrierSvg } from "@/components/BulkCarrierSvg";
import { LedgerRow, NumInput, Panel, SectionHeader, StatusBanner } from "@/components/FieldWidgets";
import { fmt, fmtComma, fmtSigned, fmtTrim, num } from "@/engine/format";
import { copyTextToClipboard } from "@/engine/pdfAndBridge";
import type { CargoSource, H3Constraint, TrimDir } from "@/engine/types";
import { useApp } from "@/store/AppContext";

const TRIM_MODE_OPTIONS = [
  { value: "2" as const, label: "2-Hold (LCG)" },
  { value: "3" as const, label: "3-Hold (Table)" },
];

const CARGO_SOURCE_OPTIONS = [
  { value: "auto" as const, label: "Auto (Survey)" },
  { value: "manual" as const, label: "Manual" },
  { value: "maxdraft" as const, label: "Max Draft" },
];

const H3_CONSTRAINT_OPTIONS = [
  { value: "EQUAL" as const, label: "Mid = W/3" },
  { value: "FIXED" as const, label: "Fixed Hold" },
  { value: "RATIO" as const, label: "Ratio Split" },
];

export function TrimmingView() {
  const { state, surveyCalc, trimCalc, updateState, switchHoldCount } = useApp();

  const mode = state.trimMode;
  const n = state.holdCount;
  const selKey = mode === 2 ? "sel2" : "sel3";
  const seqKey = mode === 2 ? "seq2" : "seq3";
  const stageKey = mode === 2 ? "stage2" : "stage3";

  const activeSel = trimCalc.validSel;
  const activeStageIdx = Math.min(state[stageKey], Math.max(0, trimCalc.stages.length - 1));
  const currentStage = trimCalc.stages[activeStageIdx] || null;

  const isLocked = activeSel.length >= mode;

  const toggleHold = (idx: number) => {
    updateState((prev) => {
      const cur = prev[selKey].filter((i) => i >= 0 && i < prev.holdCount);
      if (cur.includes(idx)) {
        const nextSel = cur.filter((i) => i !== idx);
        return { ...prev, [selKey]: nextSel, [seqKey]: prev[seqKey].filter((i) => i !== idx) };
      }
      if (cur.length >= mode) {
        toast.info(`Deselect one of the ${mode} selected holds first`);
        return prev;
      }
      const nextSel = [...cur, idx].sort((a, b) => a - b);
      const nextSeq = [...prev[seqKey].filter((i) => nextSel.includes(i)), idx];
      return { ...prev, [selKey]: nextSel, [seqKey]: nextSeq };
    });
  };

  const pullFromSurvey = () => {
    const idx = surveyCalc.activeStageForTrim;
    const st = surveyCalc.stages[idx];
    if (!st.valid || !st.geom) {
      toast.error("Complete valid Draft Survey readings first");
      return;
    }
    updateState((prev) => ({
      ...prev,
      tr_da: st.geom!.aft.toFixed(2),
      tr_dm: st.geom!.mid.toFixed(2),
      tr_df: st.geom!.fwd.toFixed(2),
    }));
    toast.success(`Pulled ${["Initial", "Intermediate", "Final"][idx]} drafts from Survey`);
  };

  const moveSeqStep = (pos: number, delta: -1 | 1) => {
    const target = pos + delta;
    if (target < 0 || target >= trimCalc.seq.length) return;
    const nextSeq = trimCalc.seq.slice();
    const tmp = nextSeq[pos];
    nextSeq[pos] = nextSeq[target];
    nextSeq[target] = tmp;
    updateState((prev) => ({ ...prev, [seqKey]: nextSeq }));
  };

  const trimSliderVal =
    state.tr_reqDir === "EVEN"
      ? 0
      : Math.max(-2, Math.min(3, Number.isFinite(trimCalc.reqTrimM) ? trimCalc.reqTrimM : 0));

  const slotNames = [0, 1, 2].map((s) => (s < activeSel.length ? state.holds[activeSel[s]].name : `H${s + 1}`));

  return (
    <div className="flex flex-col gap-3">
      {/* Top Control Row */}
      <div className="maritime-hero-bg flex flex-wrap items-center justify-between gap-2 rounded-2xl p-4 text-white">
        <div className="flex flex-wrap items-center gap-2">
          <GlassTabs
            aria-label="Trimming solver mode"
            size="md"
            className="text-white"
            options={TRIM_MODE_OPTIONS}
            value={String(mode) as "2" | "3"}
            onValueChange={(v) => updateState((prev) => ({ ...prev, trimMode: v === "3" ? 3 : 2 }))}
          />
          <GlassButtonGroup aria-label="Hull hold count" size="md" material="clear">
            <GlassButtonGroupItem
              className={n === 7 ? "font-bold text-amber-300" : "text-white/85"}
              onClick={() => switchHoldCount(7)}
            >
              7 Holds
            </GlassButtonGroupItem>
            <GlassButtonGroupItem
              className={n === 9 ? "font-bold text-amber-300" : "text-white/85"}
              onClick={() => switchHoldCount(9)}
            >
              9 Holds
            </GlassButtonGroupItem>
          </GlassButtonGroup>
        </div>

        <div className="flex items-center gap-2">
          <GlassButton
            size="md"
            material="clear"
            icon={<HugeiconsIcon icon={ArrowDown01Icon} />}
            onClick={pullFromSurvey}
          >
            Pull Survey
          </GlassButton>
          <GlassButton
            size="md"
            material="tinted"
            className="bg-amber-500 text-slate-950"
            icon={<HugeiconsIcon icon={Copy01Icon} />}
            disabled={!trimCalc.valid}
            onClick={async () => {
              await copyTextToClipboard(trimCalc.reportText);
              toast.success("Copied Trimming Plan to clipboard");
            }}
          >
            Copy Plan
          </GlassButton>
        </div>
      </div>

      {/* Interactive Bulk Carrier Profile + Hold Selector */}
      <Panel>
        <SectionHeader
          kicker={mode === 2 ? "2-HOLD TRIMMING (LCG + TABLE)" : "3-HOLD TRIMMING (EVEN-KEEL TABLE)"}
          title={`Select ${mode} Holds to Trim`}
          subtitle={
            isLocked
              ? `${activeSel.length} / ${mode} selected — locked (tap an active hold to deselect)`
              : `${activeSel.length} / ${mode} selected — tap holds on the profile or buttons below`
          }
          right={
            trimCalc.valid ? (
              <span className="rounded-full bg-emerald-500/15 px-2.5 py-1 text-[11px] font-bold uppercase tracking-wider text-emerald-700 dark:text-emerald-300">
                Solved
              </span>
            ) : undefined
          }
        />

        <BulkCarrierSvg
          holds={state.holds}
          selectedIndices={activeSel}
          pouredMap={currentStage ? currentStage.pouredMap : trimCalc.weightsByIdx}
          trimM={currentStage ? currentStage.trim : trimCalc.initTrimM}
          onToggleHold={toggleHold}
          subtitle={
            currentStage
              ? `${currentStage.label} • Trim ${fmtTrim(currentStage.trim)}`
              : `Initial Trim: ${fmtTrim(trimCalc.initTrimM)}`
          }
        />

        {/* Hold Picker Chips (Aft → Fwd matching hull visual) */}
        <div className="mt-3 flex flex-wrap items-center gap-2">
          {Array.from({ length: n }, (_, pos) => {
            const idx = n - 1 - pos;
            const hold = state.holds[idx];
            const isSel = activeSel.includes(idx);
            return (
              <GlassButton
                key={hold.id}
                size="sm"
                material="tinted"
                disabled={!isSel && isLocked}
                className={
                  isSel
                    ? "bg-amber-500 text-slate-950 font-bold"
                    : "bg-slate-200 text-slate-800 dark:bg-slate-800 dark:text-slate-100"
                }
                onClick={() => toggleHold(idx)}
              >
                {hold.name}
              </GlassButton>
            );
          })}
        </div>

        {/* Pouring Stage Preview Switcher */}
        {trimCalc.valid && trimCalc.stages.length > 1 && (
          <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-[var(--border)] pt-3">
            <span className="text-xs font-bold uppercase tracking-wider text-[var(--text-muted)]">
              Hull Stage Preview
            </span>
            <GlassTabs
              aria-label="Pouring sequence stage preview"
              size="sm"
              options={trimCalc.stages.map((s, i) => ({
                value: String(i),
                label: i === 0 ? "Initial" : `S${i}: ${s.holdName}`,
              }))}
              value={String(activeStageIdx)}
              onValueChange={(v) => updateState((prev) => ({ ...prev, [stageKey]: Number(v) }))}
            />
          </div>
        )}
      </Panel>

      {/* Inputs + Results Grid */}
      <div className="grid grid-cols-1 gap-3 xl:grid-cols-[minmax(0,1fr)_minmax(0,1fr)]">
        {/* Left: Initial Drafts, Target Trim, Cargo Source, 3-Hold Constraint */}
        <div className="flex flex-col gap-3">
          <Panel>
            <SectionHeader
              kicker="INITIAL CONDITION"
              title="Current Drafts & Target Trim"
              subtitle={
                trimCalc.lu
                  ? `MTC ${fmt(trimCalc.lu.mtc, 0)} • LCF ${fmtSigned(trimCalc.lu.lcf, 2)} m • TPC ${fmt(trimCalc.lu.tpc, 1)}`
                  : "No hydrostatic data"
              }
            />

            <div className="grid grid-cols-3 gap-3">
              <NumInput
                label="AFT Draft"
                value={state.tr_da}
                onChange={(v) => updateState((prev) => ({ ...prev, tr_da: v }))}
                unit="m"
              />
              <NumInput
                label="MID Draft"
                value={state.tr_dm}
                onChange={(v) => updateState((prev) => ({ ...prev, tr_dm: v }))}
                unit="m"
              />
              <NumInput
                label="FWD Draft"
                value={state.tr_df}
                onChange={(v) => updateState((prev) => ({ ...prev, tr_df: v }))}
                unit="m"
              />
            </div>

            <div className="mt-4 flex flex-col gap-3 border-t border-[var(--border)] pt-3">
              <div className="flex flex-wrap items-end justify-between gap-2">
                <NumInput
                  label="Required Final Trim"
                  value={state.tr_reqDir === "EVEN" ? "0.00" : state.tr_reqTrim}
                  disabled={state.tr_reqDir === "EVEN"}
                  signed
                  onChange={(v) => updateState((prev) => ({ ...prev, tr_reqTrim: v }))}
                  unit="m"
                  className="w-40"
                />
                <GlassButtonGroup
                  aria-label="Required trim direction"
                  size="md"
                  className="bg-slate-200 text-slate-900 dark:bg-slate-800 dark:text-slate-100"
                >
                  {(["STERN", "EVEN", "HEAD"] as TrimDir[]).map((d) => (
                    <GlassButtonGroupItem
                      key={d}
                      className={state.tr_reqDir === d ? "font-bold text-sky-600 dark:text-sky-300" : ""}
                      onClick={() =>
                        updateState((prev) => ({
                          ...prev,
                          tr_reqDir: d,
                          tr_reqTrim: d === "EVEN" ? "0.00" : prev.tr_reqTrim === "0.00" ? "0.50" : prev.tr_reqTrim,
                        }))
                      }
                    >
                      {d === "STERN" ? "Stern" : d === "EVEN" ? "Even" : "Head"}
                    </GlassButtonGroupItem>
                  ))}
                </GlassButtonGroup>
              </div>

              <RangeSlider
                label="Quick Trim Target (m, +Stern / −Head)"
                min={-1.5}
                max={2.5}
                step={0.05}
                value={Number(trimSliderVal.toFixed(2))}
                theme={state.theme}
                showValue
                onChange={(val) => {
                  const dir: TrimDir = Math.abs(val) < 0.01 ? "EVEN" : val > 0 ? "STERN" : "HEAD";
                  updateState((prev) => ({
                    ...prev,
                    tr_reqDir: dir,
                    tr_reqTrim: Math.abs(val).toFixed(2),
                  }));
                }}
              />
            </div>
          </Panel>

          {/* Cargo Source Panel */}
          <Panel>
            <SectionHeader
              kicker="CARGO TO LOAD (W)"
              title="Cargo Weight Source"
              right={
                <GlassTabs
                  aria-label="Cargo tonnage source"
                  size="sm"
                  options={CARGO_SOURCE_OPTIONS}
                  value={state.cargoSource}
                  onValueChange={(v: CargoSource) => updateState((prev) => ({ ...prev, cargoSource: v }))}
                />
              }
            />

            {state.cargoSource === "auto" && (
              <div className="flex flex-col gap-2">
                <div className="grid grid-cols-2 gap-3">
                  <NumInput
                    label="Target Cargo (B/L)"
                    value={state.v_targetCargo}
                    onChange={(v) => updateState((prev) => ({ ...prev, v_targetCargo: v }))}
                    unit="mt"
                  />
                  <NumInput
                    label="Remaining to Load"
                    value={Number.isFinite(surveyCalc.remainingCargo) ? fmtComma(surveyCalc.remainingCargo, 1) : "—"}
                    readOnly
                    unit="mt"
                  />
                </div>
                <p className="text-xs text-[var(--text-muted)]">
                  {Number.isFinite(surveyCalc.remainingCargo)
                    ? `Target ${fmtComma(surveyCalc.targetCargo, 1)} − Loaded ${fmtComma(surveyCalc.loadedCargo, 1)} (${surveyCalc.sourceLabel})`
                    : "Complete Draft Survey or switch to Manual / Max Draft."}
                </p>
              </div>
            )}

            {state.cargoSource === "manual" && (
              <NumInput
                label="Manual Cargo Weight to Load"
                value={state.tr_manualW}
                onChange={(v) => updateState((prev) => ({ ...prev, tr_manualW: v }))}
                unit="mt"
              />
            )}

            {state.cargoSource === "maxdraft" && (
              <div className="flex flex-col gap-3">
                <div className="grid grid-cols-2 gap-3">
                  <NumInput
                    label="Max MID Draft Limit"
                    value={state.tr_maxDm}
                    onChange={(v) => updateState((prev) => ({ ...prev, tr_maxDm: v }))}
                    unit="m"
                  />
                  <NumInput
                    label="Solved Max Cargo"
                    value={Number.isFinite(trimCalc.wMaxRefined) ? fmtComma(trimCalc.wMaxRefined, 1) : "—"}
                    readOnly
                    unit="mt"
                  />
                </div>
                <GlassButtonGroup aria-label="Max draft cap behavior" size="sm">
                  <GlassButtonGroupItem
                    className={state.tr_maxCap === "max" ? "font-bold text-sky-600 dark:text-sky-300" : ""}
                    onClick={() => updateState((prev) => ({ ...prev, tr_maxCap: "max" }))}
                  >
                    Load to Max Draft
                  </GlassButtonGroupItem>
                  <GlassButtonGroupItem
                    className={state.tr_maxCap === "bl" ? "font-bold text-sky-600 dark:text-sky-300" : ""}
                    onClick={() => updateState((prev) => ({ ...prev, tr_maxCap: "bl" }))}
                  >
                    Limit to B/L Remaining
                  </GlassButtonGroupItem>
                </GlassButtonGroup>
              </div>
            )}

            {mode === 3 && (
              <div className="mt-4 flex flex-col gap-3 border-t border-[var(--border)] pt-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <span className="text-xs font-bold uppercase tracking-wider text-[var(--text-muted)]">
                    3-Hold Constraint
                  </span>
                  <GlassTabs
                    aria-label="3-hold constraint mode"
                    size="sm"
                    options={H3_CONSTRAINT_OPTIONS}
                    value={state.h3_constraint}
                    onValueChange={(v: H3Constraint) => updateState((prev) => ({ ...prev, h3_constraint: v }))}
                  />
                </div>

                {state.h3_constraint === "FIXED" && (
                  <div className="flex flex-wrap items-end gap-3">
                    <GlassButtonGroup aria-label="Fixed hold slot" size="md">
                      {[0, 1, 2].map((s) => (
                        <GlassButtonGroupItem
                          key={s}
                          className={state.h3_fixedSlot === s ? "font-bold text-amber-600 dark:text-amber-300" : ""}
                          onClick={() => updateState((prev) => ({ ...prev, h3_fixedSlot: s }))}
                        >
                          {slotNames[s]}
                        </GlassButtonGroupItem>
                      ))}
                    </GlassButtonGroup>
                    <NumInput
                      label={`Fixed Tonnage (${slotNames[state.h3_fixedSlot]})`}
                      value={state.h3_fixedW}
                      onChange={(v) => updateState((prev) => ({ ...prev, h3_fixedW: v }))}
                      unit="mt"
                      className="flex-1"
                    />
                  </div>
                )}

                {state.h3_constraint === "RATIO" && (
                  <div className="flex flex-col gap-2">
                    <GlassButtonGroup aria-label="Ratio hold pair" size="sm">
                      {(
                        [
                          { val: "0-1" as const, lbl: `${slotNames[0]} : ${slotNames[1]}` },
                          { val: "1-2" as const, lbl: `${slotNames[1]} : ${slotNames[2]}` },
                          { val: "0-2" as const, lbl: `${slotNames[0]} : ${slotNames[2]}` },
                        ] as const
                      ).map((opt) => (
                        <GlassButtonGroupItem
                          key={opt.val}
                          className={state.h3_ratioPair === opt.val ? "font-bold text-sky-600 dark:text-sky-300" : ""}
                          onClick={() => updateState((prev) => ({ ...prev, h3_ratioPair: opt.val }))}
                        >
                          {opt.lbl}
                        </GlassButtonGroupItem>
                      ))}
                    </GlassButtonGroup>
                    <div className="grid grid-cols-2 gap-3">
                      <NumInput
                        label="Ratio A"
                        value={state.h3_ratioA}
                        onChange={(v) => updateState((prev) => ({ ...prev, h3_ratioA: v }))}
                        unit="%"
                      />
                      <NumInput
                        label="Ratio B"
                        value={state.h3_ratioB}
                        onChange={(v) => updateState((prev) => ({ ...prev, h3_ratioB: v }))}
                        unit="%"
                      />
                    </div>
                  </div>
                )}
              </div>
            )}
          </Panel>
        </div>

        {/* Right: Trimming Solution & Pouring Sequence */}
        <div className="flex flex-col gap-3">
          <Panel>
            <SectionHeader
              kicker="ALLOCATION SOLUTION"
              title={trimCalc.valid ? `Load ${fmtComma(trimCalc.W, 1)} mt` : "Trimming Result"}
              subtitle={trimCalc.constraintNote || undefined}
            />

            {!trimCalc.valid ? (
              <StatusBanner kind="error">{trimCalc.error}</StatusBanner>
            ) : (
              <div className="flex flex-col gap-3">
                {trimCalc.warnings.map((w, i) => (
                  <StatusBanner key={i} kind="warn">
                    {w}
                  </StatusBanner>
                ))}

                <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
                  {trimCalc.allocations.map((a) => (
                    <div
                      key={a.holdIdx}
                      className="rounded-xl border border-[var(--border)] bg-[var(--bg)] p-3"
                    >
                      <div className="flex items-center justify-between">
                        <span className="text-sm font-extrabold text-[var(--navy)]">{a.name}</span>
                        <span className="font-mono-num text-xs font-bold text-[var(--text-muted)]">
                          {fmt(a.pct, 1)}% • LCG {a.lcg}m
                        </span>
                      </div>
                      <div className="font-mono-num mt-1 text-xl font-extrabold text-[var(--text)]">
                        {fmtComma(a.weightMt, 1)} mt
                      </div>
                      <div className="font-mono-num mt-1 text-[11px] text-[var(--text-muted)]">
                        ΔA {fmtSigned(a.dA, 2)}m • ΔF {fmtSigned(a.dF, 2)}m • ΔT {fmtSigned(a.dT, 2)}m
                      </div>
                    </div>
                  ))}
                </div>

                {trimCalc.finalStage && (
                  <div className="rounded-xl border border-sky-500/25 bg-sky-500/8 p-3">
                    <div className="text-[11px] font-bold uppercase tracking-wider text-[var(--navy)]">
                      Predicted Final Drafts
                    </div>
                    <LedgerRow label="Final AFT / MID / FWD" value={`${fmt(trimCalc.finalStage.da, 2)} / ${fmt(trimCalc.finalStage.dm, 2)} / ${fmt(trimCalc.finalStage.df, 2)} m`} />
                    <LedgerRow label="Final Quarter Mean" value={`${fmt(trimCalc.finalStage.qm, 3)} m`} />
                    <LedgerRow label="Final Trim" value={fmtTrim(trimCalc.finalStage.trim)} tone="amber" />
                  </div>
                )}
              </div>
            )}
          </Panel>

          {/* Pouring Sequence Table */}
          {trimCalc.valid && (
            <Panel>
              <SectionHeader
                kicker="POURING SEQUENCE"
                title="Step-by-Step Draft Progression"
                subtitle="Reorder pouring sequence to avoid intermediate trimming by head"
              />

              <div className="mb-3 flex flex-wrap items-center gap-2">
                {trimCalc.seq.map((hIdx, pos) => (
                  <div
                    key={hIdx}
                    className="flex items-center gap-1.5 rounded-xl border border-[var(--border)] bg-[var(--bg)] px-2.5 py-1.5 text-xs font-bold"
                  >
                    <span className="text-[var(--navy)]">#{pos + 1}</span>
                    <span>{state.holds[hIdx].name}</span>
                    <GlassButtonGroup aria-label={`Reorder ${state.holds[hIdx].name}`} size="sm">
                      <GlassButtonGroupItem disabled={pos === 0} onClick={() => moveSeqStep(pos, -1)}>
                        ←
                      </GlassButtonGroupItem>
                      <GlassButtonGroupItem disabled={pos === trimCalc.seq.length - 1} onClick={() => moveSeqStep(pos, 1)}>
                        →
                      </GlassButtonGroupItem>
                    </GlassButtonGroup>
                  </div>
                ))}
              </div>

              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead>
                    <tr className="border-b border-[var(--border)] text-[10px] uppercase tracking-wider text-[var(--text-muted)]">
                      <th className="py-2 pr-2">Stage</th>
                      <th className="py-2 px-2 text-right">Load (mt)</th>
                      <th className="py-2 px-2 text-right">AFT</th>
                      <th className="py-2 px-2 text-right">MID</th>
                      <th className="py-2 px-2 text-right">FWD</th>
                      <th className="py-2 pl-2 text-right">Trim</th>
                    </tr>
                  </thead>
                  <tbody className="font-mono-num">
                    {trimCalc.stages.map((st) => (
                      <tr key={st.step} className="border-b border-[var(--border)]/50 last:border-b-0">
                        <td className="py-2 pr-2 font-sans font-semibold">
                          <div>{st.label}</div>
                          {st.flag && <div className="text-[10px] text-amber-600 dark:text-amber-300">{st.flag}</div>}
                        </td>
                        <td className="py-2 px-2 text-right">{st.weightMt ? fmtComma(st.weightMt, 0) : "—"}</td>
                        <td className="py-2 px-2 text-right">{fmt(st.da, 2)}</td>
                        <td className="py-2 px-2 text-right">{fmt(st.dm, 2)}</td>
                        <td className="py-2 px-2 text-right">{fmt(st.df, 2)}</td>
                        <td className="py-2 pl-2 text-right font-bold">{fmtSigned(st.trim, 2)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </Panel>
          )}
        </div>
      </div>
    </div>
  );
}
