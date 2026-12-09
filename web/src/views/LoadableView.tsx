import { HugeiconsIcon } from "@hugeicons/react";
import { Add01Icon, ArrowDown01Icon, Copy01Icon, Delete02Icon, RefreshIcon } from "@hugeicons/core-free-icons";
import {
  GlassActionButton,
  GlassButton,
  GlassCard,
  GlassTabs,
} from "@/components/liquid-glass";
import { Checkbox } from "@/components/liquid-glass/controls/Checkbox";
import { Switch } from "@/components/liquid-glass/controls/Switch";
import { GlassSelect } from "@/components/liquid-glass/glass-select";
import { toast } from "@/components/liquid-glass/glass-toast";
import { NumInput, Panel, SectionHeader, StatusBanner } from "@/components/FieldWidgets";
import { fmt, fmtComma } from "@/engine/format";
import { buildLoadablePlainText } from "@/engine/loadable";
import { copyTextToClipboard } from "@/engine/pdfAndBridge";
import { makeBlankLoadablePort } from "@/engine/presets";
import type { DraftPreset, DwaMode, LegRates, LoadablePort, MarginMode, PortRole, SfMode, SfUnit } from "@/engine/types";
import { useApp } from "@/store/AppContext";

const ROLE_OPTIONS = [
  { value: "pass", label: "Pass / Current Port" },
  { value: "load", label: "Load (Max Loadable)" },
  { value: "load_fixed", label: "Load Fixed Cargo" },
  { value: "disch", label: "Discharge Port" },
];

const DRAFT_PRESET_OPTIONS = [
  { value: "CUSTOM", label: "Custom Max Draft" },
  { value: "SUMMER", label: "Summer Load Line" },
  { value: "TROPICAL", label: "Tropical Load Line" },
  { value: "WINTER", label: "Winter Load Line" },
];

const DWA_OPTIONS = [
  { value: "berth" as const, label: "Berth / Dock" },
  { value: "seall" as const, label: "Sea LL + DWA" },
];

const SF_MODE_OPTIONS = [
  { value: "common" as const, label: "Common SF" },
  { value: "perhold" as const, label: "Per-Hold SF" },
];

const SF_UNIT_OPTIONS = [
  { value: "m3mt" as const, label: "m³/mt" },
  { value: "ft3lt" as const, label: "ft³/lt" },
  { value: "dens" as const, label: "t/m³" },
];

const MARGIN_MODE_OPTIONS = [
  { value: "mt" as const, label: "mt" },
  { value: "pct" as const, label: "%" },
];

export function LoadableView() {
  const {
    state,
    loadableCalc,
    updateState,
    applyLoadableToTargetCargo,
    pullSurveyRobToLoadable,
    autoFillMinStartRob,
    setTab,
  } = useApp();

  const ld = state.loadable;

  const updateLd = (patch: Partial<typeof ld>) => {
    updateState((prev) => ({ ...prev, loadable: { ...prev.loadable, ...patch } }));
  };

  const updatePort = (idx: number, patch: Partial<LoadablePort>) => {
    updateState((prev) => {
      const ports = prev.loadable.ports.map((p, i) => (i === idx ? { ...p, ...patch } : p));
      return { ...prev, loadable: { ...prev.loadable, ports } };
    });
  };

  const updatePortRate = (idx: number, key: keyof LegRates, val: string) => {
    updateState((prev) => {
      const ports = prev.loadable.ports.map((p, i) =>
        i === idx ? { ...p, rates: { ...p.rates, [key]: val } } : p
      );
      return { ...prev, loadable: { ...prev.loadable, ports } };
    });
  };

  const applyDraftPreset = (idx: number, preset: DraftPreset) => {
    const map: Record<DraftPreset, string | null> = {
      SUMMER: state.v_llSummer,
      TROPICAL: state.v_llTropical,
      WINTER: state.v_llWinter,
      CUSTOM: null,
    };
    const presetDraft = map[preset];
    updatePort(idx, {
      draftPreset: preset,
      ...(presetDraft ? { maxDraft: presetDraft } : {}),
    });
  };

  const addPort = () => {
    const letter = String.fromCharCode(65 + ld.ports.length);
    updateLd({ ports: [...ld.ports, makeBlankLoadablePort(`Port ${letter}`, "disch")] });
  };

  const removePort = (idx: number) => {
    if (ld.ports.length <= 2) {
      toast.info("Keep at least 2 ports in the voyage");
      return;
    }
    updateLd({ ports: ld.ports.filter((_, i) => i !== idx) });
  };

  return (
    <div className="flex flex-col gap-3">
      {/* Hero Banner with Clear GlassCards */}
      <div className="maritime-hero-bg rounded-2xl p-4 text-white">
        <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <span className="text-sm font-bold">Voyage Loadable Cargo</span>
            {loadableCalc.valid && (
              <span className="rounded-full bg-emerald-400/20 px-2.5 py-0.5 text-[10px] font-bold uppercase tracking-wider text-emerald-200">
                Ready
              </span>
            )}
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <GlassButton
              size="md"
              material="clear"
              icon={<HugeiconsIcon icon={Copy01Icon} />}
              onClick={async () => {
                await copyTextToClipboard(buildLoadablePlainText(state, loadableCalc));
                toast.success("Copied Voyage Loadable report");
              }}
            >
              Copy Report
            </GlassButton>
            <GlassActionButton
              size="md"
              material="tinted"
              className="bg-amber-500 text-slate-950"
              pendingLabel="Applying"
              successLabel="Applied"
              resetAfter={1200}
              disabled={!loadableCalc.valid}
              onAction={applyLoadableToTargetCargo}
            >
              Apply Target
            </GlassActionButton>
          </div>
        </div>

        <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
          <GlassCard material="clear" className="p-3.5">
            <div className="text-[11px] font-bold uppercase tracking-wider text-amber-800 dark:text-amber-200">
              Max Loadable Cargo
            </div>
            <div className="font-mono-num mt-1 text-2xl font-extrabold text-amber-700 dark:text-amber-300">
              {loadableCalc.valid ? `${fmtComma(loadableCalc.totalVoyCargo, 1)} mt` : "—"}
            </div>
            <div className="mt-0.5 truncate text-xs text-slate-600 dark:text-sky-100/85">
              {loadableCalc.valid ? loadableCalc.governing?.label || "Solved" : loadableCalc.error}
            </div>
          </GlassCard>

          <GlassCard material="clear" className="p-3.5">
            <div className="text-[11px] font-bold uppercase tracking-wider text-slate-600 dark:text-sky-100/80">
              Voyage Duration &amp; Burn
            </div>
            <div className="font-mono-num mt-1 text-2xl font-extrabold text-slate-900 dark:text-white">
              {fmt(loadableCalc.totalDays, 1)} days
            </div>
            <div className="mt-0.5 text-xs text-slate-600 dark:text-sky-100/85">
              Sea {fmt(loadableCalc.seaDays, 1)}d • Port {fmt(loadableCalc.totInportDays, 1)}d • VLSFO {fmt(loadableCalc.totVlsfo, 0)}t
            </div>
          </GlassCard>

          <GlassCard material="clear" className="p-3.5">
            <div className="text-[11px] font-bold uppercase tracking-wider text-slate-600 dark:text-sky-100/80">
              Est. Sail / Arr Draft
            </div>
            <div className="font-mono-num mt-1 text-2xl font-extrabold text-slate-900 dark:text-white">
              {loadableCalc.valid
                ? `${fmt(loadableCalc.estDepDraft, 2)} / ${fmt(loadableCalc.estArrDraft, 2)} m`
                : "—"}
            </div>
            <div className="mt-0.5 text-xs text-slate-600 dark:text-sky-100/85">
              {Number.isFinite(loadableCalc.cubicFillPct)
                ? `Cubic Fill ${fmt(loadableCalc.cubicFillPct, 1)}%`
                : `Start ROB ${fmtComma(loadableCalc.startRob.total, 0)} mt`}
            </div>
          </GlassCard>
        </div>
      </div>

      {!loadableCalc.valid && (
        <StatusBanner kind="error">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <span>{loadableCalc.error}</span>
            {loadableCalc.missingFwCap && (
              <GlassButton size="sm" material="tinted" className="bg-sky-600 text-white" onClick={() => setTab("vessel")}>
                Open Edit Vessel
              </GlassButton>
            )}
          </div>
        </StatusBanner>
      )}

      {loadableCalc.robWarnings.length > 0 && (
        <StatusBanner kind="warn">
          {loadableCalc.robWarnings.map((w, i) => (
            <div key={i}>• {w}</div>
          ))}
        </StatusBanner>
      )}

      {/* Start ROB & Reserve Days */}
      <Panel>
        <SectionHeader
          kicker="DEPARTURE ROB (START PORT)"
          title="Initial ROB & Reserve"
          subtitle={`Total Start ROB: ${fmtComma(loadableCalc.startRob.total, 1)} mt • Max FW Tank: ${state.v_maxFwCap || "—"} m³`}
          right={
            <div className="flex flex-wrap items-center gap-2">
              <GlassButton
                size="sm"
                material="tinted"
                className="bg-slate-200 text-slate-900 dark:bg-slate-800 dark:text-slate-100"
                icon={<HugeiconsIcon icon={ArrowDown01Icon} />}
                onClick={pullSurveyRobToLoadable}
              >
                Pull Survey
              </GlassButton>
              <GlassButton
                size="sm"
                material="tinted"
                className="bg-sky-600 text-white"
                icon={<HugeiconsIcon icon={RefreshIcon} />}
                onClick={autoFillMinStartRob}
              >
                Auto-Fill ROB
              </GlassButton>
            </div>
          }
        />
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
          <NumInput label="HSFO" value={ld.robHsfo} onChange={(v) => updateLd({ robHsfo: v })} unit="mt" />
          <NumInput label="VLSFO" value={ld.robVlsfo} onChange={(v) => updateLd({ robVlsfo: v })} unit="mt" />
          <NumInput label="LSMGO" value={ld.robMgo} onChange={(v) => updateLd({ robMgo: v })} unit="mt" />
          <NumInput label="Fresh Water" value={ld.robFw} onChange={(v) => updateLd({ robFw: v })} unit="mt" />
          <NumInput label="Ballast Water" value={ld.robBw} onChange={(v) => updateLd({ robBw: v })} unit="mt" />
          <NumInput label="Lub Oil" value={ld.robLo} onChange={(v) => updateLd({ robLo: v })} unit="mt" />
          <NumInput label="Others" value={ld.robOther} onChange={(v) => updateLd({ robOther: v })} unit="mt" />
          <NumInput label="Reserve Days" value={ld.reserveDays} onChange={(v) => updateLd({ reserveDays: v })} unit="days" />
        </div>
      </Panel>

      {/* Multi-Port Voyage Legs */}
      <Panel>
        <SectionHeader
          kicker="VOYAGE ROTATION"
          title={`Ports & Legs (${ld.ports.length})`}
          subtitle="Configure distances, speeds, daily consumption, bunkering, and draft restrictions per port"
          right={
            <GlassButton
              size="md"
              material="tinted"
              className="bg-sky-600 text-white"
              icon={<HugeiconsIcon icon={Add01Icon} />}
              onClick={addPort}
            >
              Add Port
            </GlassButton>
          }
        />

        <div className="flex flex-col gap-3">
          {ld.ports.map((p, idx) => {
            const pr = loadableCalc.portResults[idx];
            return (
              <div
                key={idx}
                className="rounded-2xl border border-[var(--border)] bg-[var(--bg)]/70 p-3.5"
              >
                {/* Port Header Row (48px row since it holds GlassSelect!) */}
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex min-w-0 flex-1 flex-wrap items-center gap-2">
                    <span className="flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-[var(--navy)] text-xs font-extrabold text-white">
                      {String.fromCharCode(65 + idx)}
                    </span>
                    <input
                      type="text"
                      value={p.name}
                      onChange={(e) => updatePort(idx, { name: e.target.value })}
                      className="h-12 min-w-[160px] flex-1 rounded-xl border border-[var(--border)] bg-[var(--panel)] px-3 text-sm font-bold text-[var(--text)] outline-none focus:border-[var(--navy)]"
                      aria-label={`Port ${idx + 1} name`}
                    />
                    <GlassSelect
                      label="Port role"
                      options={ROLE_OPTIONS}
                      value={p.role}
                      onValueChange={(v) => v && updatePort(idx, { role: v as PortRole })}
                      className="w-52"
                    />
                  </div>

                  <div className="flex items-center gap-2">
                    <GlassButton
                      size="lg"
                      material="tinted"
                      className="bg-slate-200 text-slate-900 dark:bg-slate-800 dark:text-slate-100"
                      onClick={() => updatePort(idx, { collapsed: !p.collapsed })}
                    >
                      {p.collapsed ? "Expand" : "Collapse"}
                    </GlassButton>
                    {ld.ports.length > 2 && (
                      <GlassButton
                        size="lg"
                        material="tinted"
                        className="w-12 !px-0 bg-red-600/90 text-white"
                        aria-label={`Remove ${p.name}`}
                        icon={<HugeiconsIcon icon={Delete02Icon} />}
                        onClick={() => removePort(idx)}
                      />
                    )}
                  </div>
                </div>

                {pr && (
                  <div className="mt-2 flex flex-wrap gap-3 text-[11px] font-semibold text-[var(--text-muted)]">
                    <span>Arr ROB: <strong className="font-mono-num text-[var(--text)]">{fmtComma(pr.arrRob.total, 1)} mt</strong></span>
                    <span>Dep ROB: <strong className="font-mono-num text-[var(--text)]">{fmtComma(pr.depRob.total, 1)} mt</strong></span>
                    {Number.isFinite(pr.estDepDraft) && (
                      <span>Est. Dep Draft: <strong className="font-mono-num text-[var(--navy)]">{fmt(pr.estDepDraft, 2)} m</strong></span>
                    )}
                    {Number.isFinite(pr.wLimit) && (
                      <span>Draft Limit: <strong className="font-mono-num text-amber-600 dark:text-amber-300">{fmtComma(pr.wLimit, 1)} mt</strong></span>
                    )}
                  </div>
                )}

                {!p.collapsed && (
                  <div className="mt-3 flex flex-col gap-3 border-t border-[var(--border)] pt-3">
                    {(p.role === "load_fixed" || p.role === "disch") && (
                      <NumInput
                        label={p.role === "load_fixed" ? "Fixed Cargo Loaded" : "Partial Discharge (blank = full)"}
                        value={p.fixedCargo}
                        onChange={(v) => updatePort(idx, { fixedCargo: v })}
                        unit="mt"
                        className="max-w-xs"
                      />
                    )}

                    {idx > 0 && (
                      <>
                        <div className="grid grid-cols-2 gap-3 sm:grid-cols-5">
                          <NumInput label="Dist Out ECA" value={p.distOut} onChange={(v) => updatePort(idx, { distOut: v })} unit="nm" />
                          <NumInput label="Speed Out" value={p.spdOut} onChange={(v) => updatePort(idx, { spdOut: v })} unit="kn" />
                          <NumInput label="Dist In ECA" value={p.distEca} onChange={(v) => updatePort(idx, { distEca: v })} unit="nm" />
                          <NumInput label="Speed ECA" value={p.spdIn} onChange={(v) => updatePort(idx, { spdIn: v })} unit="kn" />
                          <NumInput label="In-Port Stay" value={p.inportDays} onChange={(v) => updatePort(idx, { inportDays: v })} unit="days" />
                        </div>

                        <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
                          <NumInput label="Out VLSFO/d" value={p.rates.outVlsfo} onChange={(v) => updatePortRate(idx, "outVlsfo", v)} unit="t/d" />
                          <NumInput label="Out MGO/d" value={p.rates.outMgo} onChange={(v) => updatePortRate(idx, "outMgo", v)} unit="t/d" />
                          <NumInput label="ECA MGO/d" value={p.rates.ecaMgo} onChange={(v) => updatePortRate(idx, "ecaMgo", v)} unit="t/d" />
                          <NumInput label="Port MGO/d" value={p.rates.portMgo} onChange={(v) => updatePortRate(idx, "portMgo", v)} unit="t/d" />
                          <NumInput label="Out FW Cons" value={p.rates.outFw} onChange={(v) => updatePortRate(idx, "outFw", v)} unit="t/d" />
                          <NumInput label="Out FW Made" value={p.rates.madeOutFw} onChange={(v) => updatePortRate(idx, "madeOutFw", v)} unit="t/d" />
                          <NumInput label="Bunker VLSFO" value={p.bunkVlsfo} onChange={(v) => updatePort(idx, { bunkVlsfo: v })} unit="mt" />
                          <NumInput label="Supply FW" value={p.supplyFw} onChange={(v) => updatePort(idx, { supplyFw: v })} unit="mt" />
                        </div>

                        <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
                          <NumInput label="Arr Ballast" value={p.arrBw} onChange={(v) => updatePort(idx, { arrBw: v })} unit="mt" placeholder="carry" />
                          <NumInput label="Dep Ballast" value={p.depBw} onChange={(v) => updatePort(idx, { depBw: v })} unit="mt" placeholder="carry" />
                          <NumInput label="Bunker HSFO" value={p.bunkHsfo} onChange={(v) => updatePort(idx, { bunkHsfo: v })} unit="mt" />
                          <NumInput label="Bunker MGO" value={p.bunkMgo} onChange={(v) => updatePort(idx, { bunkMgo: v })} unit="mt" />
                        </div>
                      </>
                    )}

                    {/* Port Draft Restriction Toggle */}
                    <div className="rounded-xl border border-[var(--border)] bg-[var(--panel)] p-3">
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <Switch
                          label="Enable Port Draft Restriction"
                          checked={p.draftEnabled}
                          theme={state.theme}
                          size="sm"
                          onChange={(checked) => updatePort(idx, { draftEnabled: checked })}
                        />
                        {p.draftEnabled && (
                          <GlassTabs
                            aria-label="Draft density allowance mode"
                            size="sm"
                            options={DWA_OPTIONS}
                            value={p.dwaMode}
                            onValueChange={(v: DwaMode) => updatePort(idx, { dwaMode: v })}
                          />
                        )}
                      </div>

                      {p.draftEnabled && (
                        <div className="mt-3 grid grid-cols-1 gap-3 sm:grid-cols-4 items-end">
                          <GlassSelect
                            label="Draft Preset"
                            options={DRAFT_PRESET_OPTIONS}
                            value={p.draftPreset}
                            onValueChange={(v) => v && applyDraftPreset(idx, v as DraftPreset)}
                            className="w-full"
                          />
                          <NumInput label="Max Draft" value={p.maxDraft} onChange={(v) => updatePort(idx, { maxDraft: v, draftPreset: "CUSTOM" })} unit="m" />
                          <NumInput label="Water Density" value={p.dens} onChange={(v) => updatePort(idx, { dens: v })} unit="t/m³" placeholder={state.v_refDens} />
                          <NumInput label="Sag Allowance" value={p.sag} onChange={(v) => updatePort(idx, { sag: v })} unit="m" signed placeholder="0.00" />
                        </div>
                      )}
                    </div>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      </Panel>

      {/* Cubic Capacity & Safety Margin + Constraints Summary */}
      <div className="grid grid-cols-1 gap-3 xl:grid-cols-[minmax(0,1.15fr)_minmax(0,0.85fr)]">
        <Panel>
          <SectionHeader
            kicker="CUBIC STOWAGE"
            title="Hold Cubic Capacity Check"
            right={
              <Switch
                label="Check Cubic"
                checked={ld.cubicEnabled}
                theme={state.theme}
                size="sm"
                onChange={(checked) => updateLd({ cubicEnabled: checked })}
              />
            }
          />

          {ld.cubicEnabled && (
            <div className="flex flex-col gap-3">
              <div className="flex flex-wrap items-center gap-2">
                <GlassTabs
                  aria-label="Stowage factor mode"
                  size="sm"
                  options={SF_MODE_OPTIONS}
                  value={ld.sfMode}
                  onValueChange={(v: SfMode) => updateLd({ sfMode: v })}
                />
                <GlassTabs
                  aria-label="Stowage factor unit"
                  size="sm"
                  options={SF_UNIT_OPTIONS}
                  value={ld.sfUnit}
                  onValueChange={(v: SfUnit) => updateLd({ sfUnit: v })}
                />
              </div>

              <div className="grid grid-cols-2 gap-3">
                {ld.sfMode === "common" && (
                  <NumInput
                    label={ld.sfUnit === "dens" ? "Cargo Density" : "Common Stowage Factor"}
                    value={ld.commonSf}
                    onChange={(v) => updateLd({ commonSf: v })}
                    unit={ld.sfUnit === "ft3lt" ? "ft³/lt" : ld.sfUnit === "dens" ? "t/m³" : "m³/mt"}
                  />
                )}
                <NumInput
                  label="Broken Stowage Loss"
                  value={ld.brokenStowPct}
                  onChange={(v) => updateLd({ brokenStowPct: v })}
                  unit="%"
                />
              </div>

              <div className="overflow-x-auto pr-2">
                <table className="w-full text-left text-xs">
                  <thead>
                    <tr className="border-b border-[var(--border)] text-[10px] uppercase tracking-wider text-[var(--text-muted)]">
                      <th className="py-2 pr-2">Hold</th>
                      <th className="py-2 px-2 text-right">Cap (m³)</th>
                      {ld.sfMode === "perhold" && <th className="py-2 px-2 text-right">SF</th>}
                      <th className="py-2 px-2 text-right">Max (mt)</th>
                      <th className="py-2 pl-2 pr-2 text-right">Share (mt)</th>
                    </tr>
                  </thead>
                  <tbody className="font-mono-num">
                    {loadableCalc.holdRows.map((hr) => (
                      <tr key={hr.idx} className="border-b border-[var(--border)]/50 last:border-b-0">
                        <td className="py-1.5 pr-2 font-sans">
                          <Checkbox
                            label={hr.name}
                            checked={hr.enabled}
                            theme={state.theme}
                            size="sm"
                            onChange={(checked) => {
                              const next = ld.holdEnabled.slice();
                              next[hr.idx] = checked;
                              updateLd({ holdEnabled: next });
                            }}
                          />
                        </td>
                        <td className="py-1.5 px-2 text-right">{fmtComma(hr.cap, 0)}</td>
                        {ld.sfMode === "perhold" && (
                          <td className="py-1.5 px-2 text-right">
                            <input
                              type="text"
                              inputMode="decimal"
                              value={ld.holdSf[hr.idx] || ""}
                              onChange={(e) => {
                                const next = ld.holdSf.slice();
                                next[hr.idx] = e.target.value;
                                updateLd({ holdSf: next });
                              }}
                              className="w-16 rounded-lg border border-[var(--border)] bg-[var(--bg)] px-2 py-1 text-right text-xs font-semibold"
                            />
                          </td>
                        )}
                        <td className="py-1.5 px-2 text-right">{fmtComma(hr.maxMt, 0)}</td>
                        <td className="py-1.5 pl-2 pr-2 text-right font-bold text-[var(--navy)]">{fmtComma(hr.shareMt, 0)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}
        </Panel>

        <Panel>
          <SectionHeader kicker="SAFETY MARGIN & LIMITS" title="Governing Constraints" />

          <div className="mb-3 flex flex-wrap items-end justify-between gap-2">
            <NumInput
              label="Safety Margin"
              value={ld.marginVal}
              onChange={(v) => updateLd({ marginVal: v })}
              unit={ld.marginMode}
              className="flex-1"
            />
            <GlassTabs
              aria-label="Safety margin unit"
              size="md"
              options={MARGIN_MODE_OPTIONS}
              value={ld.marginMode}
              onValueChange={(v: MarginMode) => updateLd({ marginMode: v })}
            />
          </div>

          {loadableCalc.valid && loadableCalc.constraints && (
            <div className="flex flex-col gap-2">
              {loadableCalc.constraints.map((c) => {
                const isGov = loadableCalc.governing?.id === c.id;
                return (
                  <div
                    key={c.id}
                    className={`rounded-xl border p-3 ${
                      isGov
                        ? "border-amber-500/50 bg-amber-500/12"
                        : "border-[var(--border)] bg-[var(--bg)]"
                    }`}
                  >
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-xs font-bold text-[var(--text)]">
                        {isGov ? "★ " : ""}
                        {c.label}
                      </span>
                      <span className="font-mono-num text-sm font-extrabold text-[var(--navy)]">
                        {fmtComma(c.w, 1)} mt
                      </span>
                    </div>
                    <div className="mt-0.5 text-[11px] text-[var(--text-muted)]">{c.detail}</div>
                  </div>
                );
              })}
            </div>
          )}
        </Panel>
      </div>
    </div>
  );
}
