import { HugeiconsIcon } from "@hugeicons/react";
import { Copy01Icon, RefreshIcon } from "@hugeicons/core-free-icons";
import { GlassButton, GlassCard } from "@/components/liquid-glass";
import { toast } from "@/components/liquid-glass/glass-toast";
import { Panel, SectionHeader, StatusBanner } from "@/components/FieldWidgets";
import { fmt, fmtComma } from "@/engine/format";
import { buildLoadablePlainText } from "@/engine/loadable";
import { copyTextToClipboard } from "@/engine/pdfAndBridge";
import { useApp } from "@/store/AppContext";

export function LoadableRobView() {
  const { state, loadableCalc, updateState, autoFillMinStartRob } = useApp();

  const updateRobOverride = (portIdx: number, key: string, val: string) => {
    updateState((prev) => {
      const ports = prev.loadable.ports.map((p, i) => {
        if (i !== portIdx) return p;
        const nextOv = { ...(p.robOv || {}) };
        if (val.trim() === "") delete nextOv[key];
        else nextOv[key] = val;
        return { ...p, robOv: nextOv };
      });
      return { ...prev, loadable: { ...prev.loadable, ports } };
    });
  };

  const clearAllOverrides = () => {
    updateState((prev) => ({
      ...prev,
      loadable: {
        ...prev.loadable,
        ports: prev.loadable.ports.map((p) => ({ ...p, robOv: {} })),
      },
    }));
    toast.info("Cleared all manual ROB table overrides");
  };

  return (
    <div className="flex flex-col gap-3">
      <div className="maritime-hero-bg rounded-2xl p-4 text-white">
        <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
          <span className="text-sm font-bold">Port-by-Port ROB &amp; Draft Summary</span>
          <div className="flex flex-wrap items-center gap-2">
            <GlassButton
              size="md"
              material="clear"
              icon={<HugeiconsIcon icon={RefreshIcon} />}
              onClick={autoFillMinStartRob}
            >
              Auto-Fill Min ROB
            </GlassButton>
            <GlassButton
              size="md"
              material="tinted"
              className="bg-amber-500 text-slate-950"
              icon={<HugeiconsIcon icon={Copy01Icon} />}
              onClick={async () => {
                await copyTextToClipboard(buildLoadablePlainText(state, loadableCalc));
                toast.success("Copied ROB Summary");
              }}
            >
              Copy Report
            </GlassButton>
          </div>
        </div>

        <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
          <GlassCard material="clear" className="p-3.5">
            <div className="text-[11px] font-bold uppercase tracking-wider text-slate-600 dark:text-sky-100/80">
              Total Fuel Consumed
            </div>
            <div className="font-mono-num mt-1 text-xl font-extrabold text-slate-900 dark:text-white">
              {fmt(loadableCalc.totHsfo + loadableCalc.totVlsfo + loadableCalc.totMgo, 1)} mt
            </div>
            <div className="mt-0.5 text-xs text-slate-600 dark:text-sky-100/85">
              VLSFO {fmt(loadableCalc.totVlsfo, 1)} • MGO {fmt(loadableCalc.totMgo, 1)} mt
            </div>
          </GlassCard>

          <GlassCard material="clear" className="p-3.5">
            <div className="text-[11px] font-bold uppercase tracking-wider text-slate-600 dark:text-sky-100/80">
              Min Required Start ROB
            </div>
            <div className="font-mono-num mt-1 text-xl font-extrabold text-slate-900 dark:text-white">
              VLSFO {fmt(loadableCalc.reqStartRob.vlsfo, 0)} / MGO {fmt(loadableCalc.reqStartRob.mgo, 0)}
            </div>
            <div className="mt-0.5 text-xs text-slate-600 dark:text-sky-100/85">
              Includes {fmt(loadableCalc.reserveDays, 1)}d reserve • FW {fmt(loadableCalc.reqStartRob.fw, 0)} mt
            </div>
          </GlassCard>

          <GlassCard material="clear" className="p-3.5">
            <div className="text-[11px] font-bold uppercase tracking-wider text-amber-800 dark:text-amber-200">
              Active Table Overrides
            </div>
            <div className="font-mono-num mt-1 text-xl font-extrabold text-amber-700 dark:text-amber-300">
              {loadableCalc.robOvCount} cell(s)
            </div>
            <div className="mt-0.5 text-xs text-slate-600 dark:text-sky-100/85">Edit any cell below to override</div>
          </GlassCard>
        </div>
      </div>

      {loadableCalc.robOverrideWarnings.length > 0 && (
        <StatusBanner kind="warn">
          {loadableCalc.robOverrideWarnings.map((w, i) => (
            <div key={i}>• {w}</div>
          ))}
        </StatusBanner>
      )}

      <Panel>
        <SectionHeader
          kicker="ARRIVAL / DEPARTURE LEDGER"
          title="Voyage ROB Progression"
          subtitle="Override Draft, Displacement, or Cargo on any stage to back-calculate loadable tonnage"
          right={
            <GlassButton
              size="sm"
              material="tinted"
              className="bg-slate-200 text-slate-900 dark:bg-slate-800 dark:text-slate-100"
              disabled={loadableCalc.robOvCount === 0}
              onClick={clearAllOverrides}
            >
              Reset Edits
            </GlassButton>
          }
        />

        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead>
              <tr className="border-b border-[var(--border)] text-[10px] uppercase tracking-wider text-[var(--text-muted)]">
                <th className="py-2 pr-2">Port / Stage</th>
                <th className="py-2 px-2 text-right">VLSFO</th>
                <th className="py-2 px-2 text-right">MGO</th>
                <th className="py-2 px-2 text-right">FW</th>
                <th className="py-2 px-2 text-right">BW</th>
                <th className="py-2 px-2 text-right">Total ROB</th>
                <th className="py-2 px-2 text-right">Cargo (mt)</th>
                <th className="py-2 pl-2 text-right">Est. Draft (m)</th>
              </tr>
            </thead>
            <tbody className="font-mono-num">
              {loadableCalc.portResults.flatMap((pr) => {
                const stages: ("arr" | "dep")[] = pr.idx === 0 ? ["dep"] : ["arr", "dep"];
                return stages.map((st) => {
                  const rob = st === "dep" ? pr.depRob : pr.arrRob;
                  const cargo = st === "dep" ? pr.depCargo : pr.arrCargo;
                  const draft = st === "dep" ? pr.estDepDraft : pr.estArrDraft;
                  const ovDraft = pr.p.robOv?.[`${st}_draft`] ?? "";
                  const ovCargo = pr.p.robOv?.[`${st}_cargo`] ?? "";

                  return (
                    <tr key={`${pr.idx}_${st}`} className="border-b border-[var(--border)]/50 last:border-b-0">
                      <td className="py-2 pr-2 font-sans font-semibold">
                        <span>{pr.name}</span>{" "}
                        <span className="rounded bg-[var(--panel-2)] px-1.5 py-0.5 text-[10px] font-bold uppercase text-[var(--navy)]">
                          {st}
                        </span>
                      </td>
                      <td className="py-2 px-2 text-right">{fmt(rob.vlsfo, 1)}</td>
                      <td className="py-2 px-2 text-right">{fmt(rob.mgo, 1)}</td>
                      <td className="py-2 px-2 text-right">{fmt(rob.fw, 1)}</td>
                      <td className="py-2 px-2 text-right">{fmtComma(rob.bw, 0)}</td>
                      <td className="py-2 px-2 text-right font-bold">{fmtComma(rob.total, 1)}</td>
                      <td className="py-2 px-2 text-right">
                        <input
                          type="text"
                          inputMode="decimal"
                          value={ovCargo}
                          placeholder={fmtComma(cargo, 0)}
                          onChange={(e) => updateRobOverride(pr.idx, `${st}_cargo`, e.target.value)}
                          className="w-24 rounded-lg border border-[var(--border)] bg-[var(--bg)] px-2 py-1 text-right text-xs font-semibold text-[var(--text)]"
                          aria-label={`${pr.name} ${st} cargo override`}
                        />
                      </td>
                      <td className="py-2 pl-2 text-right">
                        <input
                          type="text"
                          inputMode="decimal"
                          value={ovDraft}
                          placeholder={Number.isFinite(draft) ? fmt(draft, 2) : "—"}
                          onChange={(e) => updateRobOverride(pr.idx, `${st}_draft`, e.target.value)}
                          className="w-20 rounded-lg border border-[var(--border)] bg-[var(--bg)] px-2 py-1 text-right text-xs font-bold text-[var(--navy)]"
                          aria-label={`${pr.name} ${st} draft override`}
                        />
                      </td>
                    </tr>
                  );
                });
              })}
            </tbody>
          </table>
        </div>
      </Panel>
    </div>
  );
}
