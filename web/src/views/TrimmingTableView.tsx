import { HugeiconsIcon } from "@hugeicons/react";
import { Edit02Icon } from "@hugeicons/core-free-icons";
import { GlassButton, GlassTabs } from "@/components/liquid-glass";
import { RangeSlider } from "@/components/liquid-glass/controls/RangeSlider";
import { NumInput, Panel, SectionHeader, StatusBanner } from "@/components/FieldWidgets";
import { fmt, fmtComma, fmtSigned, num } from "@/engine/format";
import { lookupTrimTable } from "@/engine/hydrostatics";
import { useApp } from "@/store/AppContext";

const DIM_OPTIONS = [
  { value: "m" as const, label: "Meters (m)" },
  { value: "cm" as const, label: "Centimeters (cm)" },
];

export function TrimmingTableView() {
  const { state, fullHydro, trimTable, updateState, setTab } = useApp();

  const dim = state.s_tableDimUnit;
  const scale = dim === "cm" ? 100 : 1;
  const dec = dim === "cm" ? 2 : 3;

  const luDraft = num(state.lu_draft);
  const lu = Number.isFinite(luDraft)
    ? lookupTrimTable(fullHydro, trimTable, state.holds, luDraft)
    : null;

  const minD = trimTable ? trimTable.minDraft : 5;
  const maxD = trimTable ? trimTable.maxDraft : 19;

  return (
    <div className="flex flex-col gap-3">
      {/* Interactive Draft Lookup */}
      <Panel>
        <SectionHeader
          kicker="INTERPOLATED HOLD LOOKUP"
          title="Even-Keel Trimming Lookup"
          subtitle={`Per ${state.s_tableUnit || "100"} MT loaded • LBP ${state.s_lbp} m`}
          right={
            <div className="flex flex-wrap items-center gap-2">
              <GlassTabs
                aria-label="Trimming table dimension unit"
                size="sm"
                options={DIM_OPTIONS}
                value={dim}
                onValueChange={(v) => updateState((prev) => ({ ...prev, s_tableDimUnit: v }))}
              />
              <GlassButton
                size="sm"
                material="tinted"
                className="bg-slate-800 text-white dark:bg-sky-700"
                icon={<HugeiconsIcon icon={Edit02Icon} />}
                onClick={() => setTab("vessel")}
              >
                Edit Vessel
              </GlassButton>
            </div>
          }
        />

        <div className="grid grid-cols-1 items-end gap-4 md:grid-cols-[180px_minmax(0,1fr)]">
          <NumInput
            label="Query Mean Draft"
            value={state.lu_draft}
            onChange={(v) => updateState((prev) => ({ ...prev, lu_draft: v }))}
            unit="m"
          />
          <RangeSlider
            label="Slide Mean Draft (m)"
            min={minD}
            max={maxD}
            step={0.1}
            value={Number.isFinite(luDraft) ? Math.max(minD, Math.min(maxD, luDraft)) : minD}
            theme={state.theme}
            showValue
            onChange={(v) => updateState((prev) => ({ ...prev, lu_draft: v.toFixed(2) }))}
          />
        </div>

        {lu ? (
          <>
            <div className="mt-3 grid grid-cols-2 gap-2 sm:grid-cols-4">
              <div className="rounded-xl bg-[var(--bg)] p-2.5">
                <div className="text-[10px] font-bold uppercase text-[var(--text-muted)]">Displacement</div>
                <div className="font-mono-num text-sm font-bold">{fmtComma(lu.disp, 1)} mt</div>
              </div>
              <div className="rounded-xl bg-[var(--bg)] p-2.5">
                <div className="text-[10px] font-bold uppercase text-[var(--text-muted)]">TPC</div>
                <div className="font-mono-num text-sm font-bold">{fmt(lu.tpc, 2)} t/cm</div>
              </div>
              <div className="rounded-xl bg-[var(--bg)] p-2.5">
                <div className="text-[10px] font-bold uppercase text-[var(--text-muted)]">MTC</div>
                <div className="font-mono-num text-sm font-bold">{fmt(lu.mtc, 1)} t-m/cm</div>
              </div>
              <div className="rounded-xl bg-[var(--bg)] p-2.5">
                <div className="text-[10px] font-bold uppercase text-[var(--text-muted)]">LCF (+Aft)</div>
                <div className="font-mono-num text-sm font-bold">{fmtSigned(lu.lcf, 2)} m</div>
              </div>
            </div>

            <div className="mt-3 overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead>
                  <tr className="border-b border-[var(--border)] text-[10px] uppercase tracking-wider text-[var(--text-muted)]">
                    <th className="py-2 pr-2">Hold</th>
                    <th className="py-2 px-2 text-right">LCG (m)</th>
                    <th className="py-2 px-2 text-right">ΔdA ({dim}/{lu.unitW}t)</th>
                    <th className="py-2 px-2 text-right">ΔdF ({dim}/{lu.unitW}t)</th>
                    <th className="py-2 pl-2 text-right">ΔTrim ({dim}/{lu.unitW}t)</th>
                  </tr>
                </thead>
                <tbody className="font-mono-num">
                  {state.holds.map((h, idx) => {
                    const hd = lu.holds[idx];
                    return (
                      <tr key={h.id} className="border-b border-[var(--border)]/50 last:border-b-0">
                        <td className="py-1.5 pr-2 font-sans font-bold text-[var(--navy)]">{h.name}</td>
                        <td className="py-1.5 px-2 text-right">{h.lcg}</td>
                        <td className="py-1.5 px-2 text-right">{fmtSigned(hd.dA * scale, dec)}</td>
                        <td className="py-1.5 px-2 text-right">{fmtSigned(hd.dF * scale, dec)}</td>
                        <td className="py-1.5 pl-2 text-right font-bold">{fmtSigned(hd.dTrim * scale, dec)}</td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </>
        ) : (
          <div className="mt-3">
            <StatusBanner kind="error">Import or enter valid hydrostatic data in Edit Vessel.</StatusBanner>
          </div>
        )}
      </Panel>

      {/* Full Generated Trimming Matrix */}
      <Panel>
        <SectionHeader
          kicker="REFERENCE MATRIX"
          title="Generated Even-Keel Trimming Table"
          subtitle={`ΔdA / ΔdF in ${dim} per ${trimTable?.unitW || 100} MT loaded at each hold`}
        />
        {!trimTable ? (
          <StatusBanner kind="error">No hydrostatic rows available.</StatusBanner>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-[11px]">
              <thead>
                <tr className="border-b border-[var(--border)] text-[10px] uppercase tracking-wider text-[var(--text-muted)]">
                  <th className="py-2 pr-2">Draft (m)</th>
                  <th className="py-2 px-2 text-right">TPC</th>
                  <th className="py-2 px-2 text-right">MTC</th>
                  <th className="py-2 px-2 text-right">LCF</th>
                  {state.holds.map((h) => (
                    <th key={h.id} className="py-2 px-2 text-right whitespace-nowrap">
                      {h.name} (A/F)
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody className="font-mono-num">
                {trimTable.rows.map((r) => (
                  <tr key={r.draft} className="border-b border-[var(--border)]/50 last:border-b-0">
                    <td className="py-1.5 pr-2 font-bold text-[var(--navy)]">{fmt(r.draft, 2)}</td>
                    <td className="py-1.5 px-2 text-right">{fmt(r.tpc, 1)}</td>
                    <td className="py-1.5 px-2 text-right">{fmt(r.mtc, 0)}</td>
                    <td className="py-1.5 px-2 text-right">{fmtSigned(r.lcf, 2)}</td>
                    {r.holds.map((hd, idx) => (
                      <td key={idx} className="py-1.5 px-2 text-right whitespace-nowrap">
                        {fmtSigned(hd.dA * scale, dec)} / {fmtSigned(hd.dF * scale, dec)}
                      </td>
                    ))}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Panel>
    </div>
  );
}
