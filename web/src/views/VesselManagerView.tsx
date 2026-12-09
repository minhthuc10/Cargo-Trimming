import { HugeiconsIcon } from "@hugeicons/react";
import {
  Add01Icon,
  Copy02Icon,
  Delete02Icon,
  Download01Icon,
  Edit02Icon,
  Upload01Icon,
} from "@hugeicons/core-free-icons";
import {
  GlassActionButton,
  GlassButton,
  GlassButtonGroup,
  GlassButtonGroupItem,
  GlassCard,
} from "@/components/liquid-glass";
import { Panel, SectionHeader } from "@/components/FieldWidgets";
import { useApp } from "@/store/AppContext";

export function VesselManagerView() {
  const {
    fleet,
    savedSurveys,
    switchVessel,
    duplicateVessel,
    setDeleteVesselId,
    setNewVesselOpen,
    exportVesselJson,
    exportAllFleetJson,
    setTab,
    vesselJsonInputRef,
  } = useApp();

  return (
    <div className="flex flex-col gap-3">
      {/* Fleet Hero Banner */}
      <div className="maritime-hero-bg rounded-2xl p-4 text-white">
        <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <span className="text-sm font-bold">Vessel Fleet &amp; Backups</span>
            <span className="rounded-full bg-sky-400/20 px-2.5 py-0.5 text-[10px] font-bold uppercase tracking-wider text-sky-200">
              Offline
            </span>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <GlassButton
              size="md"
              material="clear"
              icon={<HugeiconsIcon icon={Upload01Icon} />}
              onClick={() => vesselJsonInputRef.current?.click()}
            >
              Import .JSON
            </GlassButton>
            <GlassActionButton
              size="md"
              material="tinted"
              className="bg-amber-500 text-slate-950"
              pendingLabel="Exporting"
              successLabel="Exported"
              resetAfter={1400}
              onAction={exportAllFleetJson}
            >
              Export All
            </GlassActionButton>
          </div>
        </div>

        <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
          <GlassCard material="clear" className="p-3.5">
            <div className="text-[11px] font-bold uppercase tracking-wider text-slate-600 dark:text-sky-100/80">
              Vessels in Fleet
            </div>
            <div className="font-mono-num mt-1 text-2xl font-extrabold text-slate-900 dark:text-white">{fleet.vessels.length}</div>
            <div className="mt-0.5 text-xs text-slate-600 dark:text-sky-100/85">Stored locally offline</div>
          </GlassCard>

          <GlassCard material="clear" className="p-3.5">
            <div className="text-[11px] font-bold uppercase tracking-wider text-slate-600 dark:text-sky-100/80">
              Saved Draft Surveys
            </div>
            <div className="font-mono-num mt-1 text-2xl font-extrabold text-slate-900 dark:text-white">{savedSurveys.length}</div>
            <div className="mt-0.5 text-xs text-slate-600 dark:text-sky-100/85">Included in Export All backup</div>
          </GlassCard>

          <GlassCard material="clear" className="p-3.5">
            <div className="text-[11px] font-bold uppercase tracking-wider text-amber-800 dark:text-amber-200">
              Add New Vessel
            </div>
            <div className="mt-2">
              <GlassButton
                size="sm"
                material="tinted"
                className="bg-slate-200 text-slate-900 dark:bg-slate-800 dark:text-white"
                icon={<HugeiconsIcon icon={Add01Icon} />}
                onClick={() => setNewVesselOpen(true)}
              >
                Create Vessel
              </GlassButton>
            </div>
          </GlassCard>
        </div>
      </div>

      {/* Vessel List */}
      <Panel>
        <SectionHeader
          kicker="FLEET ROSTER"
          title="Saved Vessel Profiles"
          subtitle="Tap a vessel to activate it, edit particulars, duplicate, or export standalone JSON"
          right={
            <GlassButton
              size="md"
              material="tinted"
              className="bg-sky-600 text-white"
              icon={<HugeiconsIcon icon={Add01Icon} />}
              onClick={() => setNewVesselOpen(true)}
            >
              New Vessel
            </GlassButton>
          }
        />

        <div className="grid grid-cols-1 gap-3 md:grid-cols-2">
          {fleet.vessels.map((entry) => {
            const v = entry.data.vessel;
            const isActive = entry.id === fleet.activeId;
            return (
              <div
                key={entry.id}
                className={`flex flex-col justify-between gap-3 rounded-2xl border p-4 transition-colors ${
                  isActive
                    ? "border-sky-500 bg-sky-500/8"
                    : "border-[var(--border)] bg-[var(--bg)]"
                }`}
              >
                <div>
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <div className="truncate text-base font-extrabold text-[var(--text)]">
                        {v.v_name || "Unnamed Vessel"}
                      </div>
                      <div className="mt-0.5 text-xs text-[var(--text-muted)]">
                        IMO {v.v_imo || "—"} • {v.v_flag || "—"} • {v.holdCount}-Hold • LBP {v.s_lbp} m
                      </div>
                    </div>
                    {isActive && (
                      <span className="shrink-0 rounded-full bg-sky-600 px-2.5 py-0.5 text-[10px] font-bold uppercase text-white">
                        Active
                      </span>
                    )}
                  </div>
                  <div className="mt-2 flex flex-wrap gap-3 text-[11px] font-mono-num text-[var(--text-muted)]">
                    <span>LS {v.v_lightship} mt</span>
                    <span>Hydro {v.hydrostatics?.length || 0} rows</span>
                    <span>Target {v.v_targetCargo || "—"} mt</span>
                  </div>
                </div>

                <div className="flex flex-wrap items-center justify-between gap-2 border-t border-[var(--border)] pt-3">
                  <GlassButton
                    size="sm"
                    material="tinted"
                    className={
                      isActive
                        ? "bg-slate-800 text-white dark:bg-sky-700"
                        : "bg-sky-600 text-white"
                    }
                    icon={isActive ? <HugeiconsIcon icon={Edit02Icon} /> : undefined}
                    onClick={() => {
                      if (isActive) setTab("vessel");
                      else switchVessel(entry.id);
                    }}
                  >
                    {isActive ? "Edit Profile" : "Activate"}
                  </GlassButton>

                  <GlassButtonGroup
                    aria-label={`Actions for ${v.v_name}`}
                    size="sm"
                    className="bg-slate-200 text-slate-900 dark:bg-slate-800 dark:text-slate-100"
                  >
                    <GlassButtonGroupItem aria-label="Duplicate vessel" onClick={() => duplicateVessel(entry.id)}>
                      <HugeiconsIcon icon={Copy02Icon} />
                    </GlassButtonGroupItem>
                    <GlassButtonGroupItem aria-label="Export vessel JSON" onClick={() => exportVesselJson(entry.id)}>
                      <HugeiconsIcon icon={Download01Icon} />
                    </GlassButtonGroupItem>
                    <GlassButtonGroupItem
                      aria-label="Delete vessel"
                      disabled={fleet.vessels.length <= 1}
                      onClick={() => setDeleteVesselId(entry.id)}
                    >
                      <HugeiconsIcon icon={Delete02Icon} />
                    </GlassButtonGroupItem>
                  </GlassButtonGroup>
                </div>
              </div>
            );
          })}
        </div>
      </Panel>
    </div>
  );
}
