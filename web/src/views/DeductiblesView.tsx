import { GlassCard, GlassTabs } from "@/components/liquid-glass";
import { LedgerRow, NumInput, Panel, SectionHeader } from "@/components/FieldWidgets";
import { fmtComma, optNum } from "@/engine/format";
import type { SurveyStageInput } from "@/engine/types";
import { useApp } from "@/store/AppContext";

const STAGE_OPTIONS = [
  { value: "0" as const, label: "Initial" },
  { value: "1" as const, label: "Intermediate" },
  { value: "2" as const, label: "Final" },
];

export function DeductiblesView() {
  const { state, surveyCalc, updateState } = useApp();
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

  const totalDeduct =
    optNum(sv.bw) +
    optNum(sv.fw) +
    optNum(sv.hsfo) +
    optNum(sv.vlsfo) +
    optNum(sv.lsmgo) +
    optNum(sv.lo) +
    optNum(sv.other);

  return (
    <div className="flex flex-col gap-3">
      {/* Header Banner */}
      <div className="maritime-hero-bg rounded-2xl p-4 text-white">
        <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
          <GlassTabs
            aria-label="Deductibles survey stage"
            size="md"
            options={STAGE_OPTIONS}
            value={state.surveySub}
            onValueChange={(v) => updateState((prev) => ({ ...prev, surveySub: v }))}
          />
          <span className="text-xs font-semibold text-sky-100/85">
            Stage {STAGE_OPTIONS[stageIdx].label} • Vessel Constant {state.v_constant || "0"} mt
          </span>
        </div>

        <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
          <GlassCard material="clear" className="p-3.5">
            <div className="text-[11px] font-bold uppercase tracking-wider text-slate-600 dark:text-sky-100/80">
              Total Deductibles
            </div>
            <div className="font-mono-num mt-1 text-2xl font-extrabold text-slate-900 dark:text-white">
              {fmtComma(totalDeduct, 1)} mt
            </div>
            <div className="mt-0.5 text-xs text-slate-600 dark:text-sky-100/80">Ballast + FW + Bunkers + Stores</div>
          </GlassCard>

          <GlassCard material="clear" className="p-3.5">
            <div className="text-[11px] font-bold uppercase tracking-wider text-slate-600 dark:text-sky-100/80">
              Net Displacement
            </div>
            <div className="font-mono-num mt-1 text-2xl font-extrabold text-slate-900 dark:text-white">
              {stCalc.valid ? `${fmtComma(stCalc.netDisp, 1)} mt` : "—"}
            </div>
            <div className="mt-0.5 text-xs text-slate-600 dark:text-sky-100/80">Corrected Disp − Deductibles</div>
          </GlassCard>

          <GlassCard material="clear" className="p-3.5">
            <div className="text-[11px] font-bold uppercase tracking-wider text-amber-800 dark:text-amber-200">
              Cargo on Board (Est.)
            </div>
            <div className="font-mono-num mt-1 text-2xl font-extrabold text-amber-700 dark:text-amber-300">
              {stCalc.valid ? `${fmtComma(stCalc.cargoOnBoard, 1)} mt` : "—"}
            </div>
            <div className="mt-0.5 text-xs text-slate-600 dark:text-sky-100/80">DWT − Deductibles − Constant</div>
          </GlassCard>
        </div>
      </div>

      {/* Deductibles Form & Breakdown */}
      <div className="grid grid-cols-1 gap-3 lg:grid-cols-[minmax(0,1.2fr)_minmax(0,0.8fr)]">
        <Panel>
          <SectionHeader
            kicker="TANK & BUNKER ROB"
            title={`${STAGE_OPTIONS[stageIdx].label} Deductibles`}
            subtitle="All weights in metric tonnes (mt)"
          />
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <NumInput label="Ballast Water (BW)" value={sv.bw} onChange={(v) => updateStage({ bw: v })} unit="mt" />
            <NumInput label="Fresh Water (FW)" value={sv.fw} onChange={(v) => updateStage({ fw: v })} unit="mt" />
            <NumInput label="Heavy Fuel Oil (HSFO)" value={sv.hsfo} onChange={(v) => updateStage({ hsfo: v })} unit="mt" />
            <NumInput label="Very Low Sulphur FO (VLSFO)" value={sv.vlsfo} onChange={(v) => updateStage({ vlsfo: v })} unit="mt" />
            <NumInput label="Marine Gas Oil (LSMGO)" value={sv.lsmgo} onChange={(v) => updateStage({ lsmgo: v })} unit="mt" />
            <NumInput label="Lubricating Oil (LO)" value={sv.lo} onChange={(v) => updateStage({ lo: v })} unit="mt" />
            <NumInput label="Other / Unpumpable / Stores" value={sv.other} onChange={(v) => updateStage({ other: v })} unit="mt" />
            <NumInput
              label="Vessel Constant (Shared)"
              value={state.v_constant}
              onChange={(v) => updateState((prev) => ({ ...prev, v_constant: v }))}
              unit="mt"
              signed
            />
          </div>
        </Panel>

        <Panel>
          <SectionHeader kicker="SUMMARY" title="Deduction Breakdown" />
          <div className="flex flex-col">
            <LedgerRow label="Ballast Water" value={`${fmtComma(optNum(sv.bw), 1)} mt`} />
            <LedgerRow label="Fresh Water" value={`${fmtComma(optNum(sv.fw), 1)} mt`} />
            <LedgerRow label="HSFO + VLSFO" value={`${fmtComma(optNum(sv.hsfo) + optNum(sv.vlsfo), 1)} mt`} />
            <LedgerRow label="LSMGO" value={`${fmtComma(optNum(sv.lsmgo), 1)} mt`} />
            <LedgerRow label="Lub Oil & Others" value={`${fmtComma(optNum(sv.lo) + optNum(sv.other), 1)} mt`} />
            <LedgerRow label="Total Deductibles" value={`${fmtComma(totalDeduct, 1)} mt`} tone="amber" />
            <LedgerRow label="Vessel Constant" value={`${fmtComma(optNum(state.v_constant), 1)} mt`} />
          </div>
        </Panel>
      </div>
    </div>
  );
}
