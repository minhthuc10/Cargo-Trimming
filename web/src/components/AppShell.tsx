import { HugeiconsIcon } from "@hugeicons/react";
import {
  AnchorIcon,
  BoatIcon,
  Bookmark01Icon,
  Calculator01Icon,
  Edit02Icon,
  File02Icon,
  FuelStationIcon,
  GridTableIcon,
  Layers01Icon,
  Moon02Icon,
  MoreHorizontalIcon,
  RefreshIcon,
  SlidersHorizontalIcon,
  Sun01Icon,
  WeightScaleIcon,
} from "@hugeicons/core-free-icons";
import {
  GlassBadge,
  GlassButton,
  GlassButtonGroup,
  GlassButtonGroupItem,
  GlassButtonGroupSeparator,
  GlassTabs,
} from "@/components/liquid-glass";
import {
  GlassMenu,
  GlassMenuCheckboxItem,
  GlassMenuContent,
  GlassMenuGroup,
  GlassMenuItem,
  GlassMenuLabel,
  GlassMenuSeparator,
  GlassMenuTrigger,
} from "@/components/liquid-glass/glass-menu";
import {
  GlassPopover,
  GlassPopoverClose,
  GlassPopoverContent,
  GlassPopoverDescription,
  GlassPopoverTitle,
  GlassPopoverTrigger,
} from "@/components/liquid-glass/glass-popover";
import { GlassToaster } from "@/components/liquid-glass/glass-toast";
import { fmtComma } from "@/engine/format";
import { isIosDevice } from "@/engine/pdfAndBridge";
import type { AppTab } from "@/engine/types";
import { useApp } from "@/store/AppContext";
import { DeductiblesView } from "@/views/DeductiblesView";
import { LoadableRobView } from "@/views/LoadableRobView";
import { LoadableView } from "@/views/LoadableView";
import { ReportView } from "@/views/ReportView";
import { SurveyView } from "@/views/SurveyView";
import { TrimmingTableView } from "@/views/TrimmingTableView";
import { TrimmingView } from "@/views/TrimmingView";
import { VesselManagerView } from "@/views/VesselManagerView";
import { VesselProfileView } from "@/views/VesselProfileView";
import { AppDialogs } from "./Dialogs";

type ModuleGroup = "survey_mod" | "trim_mod" | "loadable_mod" | "vessel_mod";

const MODULE_OPTIONS: { value: ModuleGroup; label: string }[] = [
  { value: "survey_mod", label: "Survey" },
  { value: "trim_mod", label: "Trimming" },
  { value: "loadable_mod", label: "Loadable" },
  { value: "vessel_mod", label: "Vessel" },
];

function moduleOfTab(tab: AppTab): ModuleGroup {
  if (tab === "survey" || tab === "deductibles" || tab === "report") return "survey_mod";
  if (tab === "trim" || tab === "table") return "trim_mod";
  if (tab === "loadable" || tab === "loadable_rob") return "loadable_mod";
  return "vessel_mod";
}

function defaultTabForModule(mod: ModuleGroup): AppTab {
  if (mod === "survey_mod") return "survey";
  if (mod === "trim_mod") return "trim";
  if (mod === "loadable_mod") return "loadable";
  return "vessel";
}

const SUB_TABS: Record<ModuleGroup, { value: AppTab; label: string }[]> = {
  survey_mod: [
    { value: "survey", label: "Draft Survey" },
    { value: "deductibles", label: "Deductibles" },
    { value: "report", label: "Report & PDF" },
  ],
  trim_mod: [
    { value: "trim", label: "Cargo Trimming" },
    { value: "table", label: "Trimming Table" },
  ],
  loadable_mod: [
    { value: "loadable", label: "Voyage Loadable" },
    { value: "loadable_rob", label: "ROB Summary" },
  ],
  vessel_mod: [
    { value: "vessel", label: "Edit Vessel" },
    { value: "vessel_manager", label: "Fleet Manager" },
  ],
};

export function AppShell() {
  const {
    state,
    fleet,
    savedSurveys,
    surveyCalc,
    loadableCalc,
    setTab,
    toggleTheme,
    switchVessel,
    loadMeridianDemo,
    setSavedSurveysOpen,
    setResetDialogOpen,
    setIosInstallOpen,
    importJsonText,
    vesselJsonInputRef,
  } = useApp();

  const activeModule = moduleOfTab(state.activeTab);
  const subTabs = SUB_TABS[activeModule];

  const handleVesselJsonUpload = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      importJsonText(String(reader.result || ""));
      if (vesselJsonInputRef.current) vesselJsonInputRef.current.value = "";
    };
    reader.readAsText(file);
  };

  const renderActiveView = () => {
    switch (state.activeTab) {
      case "survey":
        return <SurveyView />;
      case "deductibles":
        return <DeductiblesView />;
      case "report":
        return <ReportView />;
      case "trim":
        return <TrimmingView />;
      case "table":
        return <TrimmingTableView />;
      case "loadable":
        return <LoadableView />;
      case "loadable_rob":
        return <LoadableRobView />;
      case "vessel":
        return <VesselProfileView />;
      case "vessel_manager":
        return <VesselManagerView />;
    }
  };

  return (
    <div
      className="grid h-dvh grid-rows-[auto_minmax(0,1fr)] overflow-hidden"
      style={{ paddingTop: "var(--safe-top)", paddingBottom: "var(--safe-bottom)" }}
    >
      {/* Top Glass Toolbar (40px md control row on rich maritime gradient backdrop) */}
      <header className="maritime-topbar-bg flex flex-wrap items-center justify-between gap-2 border-b border-[var(--border)] px-3 py-2 sm:px-4">
        {/* Left: Vessel Quick Switcher Popover + Badge */}
        <div className="flex min-w-0 items-center gap-2">
          <GlassPopover>
            <GlassPopoverTrigger>
              <GlassButton
                size="md"
                material="clear"
                icon={<HugeiconsIcon icon={BoatIcon} />}
                className="max-w-[230px] truncate"
              >
                {state.v_name || "Vessel"}
              </GlassButton>
            </GlassPopoverTrigger>
            <GlassPopoverContent over="edge" align="start" className="w-72 p-3">
              <GlassPopoverTitle className="text-sm font-bold">{state.v_name}</GlassPopoverTitle>
              <GlassPopoverDescription className="text-xs text-[var(--text-muted)]">
                {state.holdCount}-Hold • LBP {state.s_lbp} m • IMO {state.v_imo || "—"}
              </GlassPopoverDescription>
              <div className="mt-2.5 flex max-h-48 flex-col gap-1.5 overflow-y-auto">
                {fleet.vessels.map((entry) => {
                  const isAct = entry.id === fleet.activeId;
                  return (
                    <button
                      key={entry.id}
                      type="button"
                      onClick={() => switchVessel(entry.id)}
                      className={`flex items-center justify-between rounded-xl px-2.5 py-2 text-left text-xs font-semibold transition-colors ${
                        isAct
                          ? "bg-sky-600 text-white"
                          : "bg-black/5 hover:bg-black/10 dark:bg-white/8 dark:hover:bg-white/15"
                      }`}
                    >
                      <span className="truncate">{entry.data.vessel.v_name}</span>
                      <span className="ml-2 shrink-0 opacity-75">{entry.data.vessel.holdCount}H</span>
                    </button>
                  );
                })}
              </div>
              <div className="mt-3 flex items-center justify-between gap-2">
                <GlassPopoverClose onClick={() => setTab("vessel_manager")}>
                  Fleet ({fleet.vessels.length})
                </GlassPopoverClose>
                <GlassPopoverClose variant="solid" onClick={() => setTab("vessel")}>
                  Edit Vessel
                </GlassPopoverClose>
              </div>
            </GlassPopoverContent>
          </GlassPopover>
          <span className="hidden sm:inline-flex">
            <GlassBadge>{`${state.holdCount}H`}</GlassBadge>
          </span>
        </div>

        {/* Center: Primary Module GlassTabs (md = 40px) */}
        <GlassTabs
          aria-label="Primary application module"
          size="md"
          options={MODULE_OPTIONS}
          value={activeModule}
          onValueChange={(m) => setTab(defaultTabForModule(m))}
        />

        {/* Right: Quick Action GlassButtonGroup + Overflow GlassMenu (md = 40px) */}
        <div className="flex items-center gap-2">
          <GlassButtonGroup aria-label="Workspace quick actions" size="md" material="clear">
            <GlassButtonGroupItem aria-label="Edit Vessel Profile" onClick={() => setTab("vessel")}>
              <HugeiconsIcon icon={Edit02Icon} />
            </GlassButtonGroupItem>
            <GlassButtonGroupItem aria-label="Saved Draft Surveys" onClick={() => setSavedSurveysOpen(true)}>
              <HugeiconsIcon icon={Bookmark01Icon} />
            </GlassButtonGroupItem>
            <GlassButtonGroupSeparator />
            <GlassButtonGroupItem
              aria-label={state.theme === "dark" ? "Switch to Day Parchment" : "Switch to Night Bridge Mode"}
              onClick={toggleTheme}
            >
              <HugeiconsIcon icon={state.theme === "dark" ? Sun01Icon : Moon02Icon} />
            </GlassButtonGroupItem>
          </GlassButtonGroup>

          <GlassMenu>
            <GlassMenuTrigger asChild>
              <GlassButton
                size="md"
                material="clear"
                className="w-10 !px-0"
                aria-label="More workspace options"
                icon={<HugeiconsIcon icon={MoreHorizontalIcon} />}
              />
            </GlassMenuTrigger>
            <GlassMenuContent side="bottom" align="end">
              <GlassMenuGroup>
                <GlassMenuLabel>Mariner&apos;s Draft &amp; Trim</GlassMenuLabel>
                <GlassMenuItem onSelect={() => setTab("vessel_manager")}>
                  Vessel Management ({fleet.vessels.length})
                </GlassMenuItem>
                <GlassMenuItem onSelect={() => setTab("vessel")}>
                  Edit Vessel Profile
                </GlassMenuItem>
                <GlassMenuItem onSelect={() => setSavedSurveysOpen(true)}>
                  Saved Draft Surveys ({savedSurveys.length})
                </GlassMenuItem>
                <GlassMenuItem onSelect={loadMeridianDemo}>
                  Load Demo Survey (MV Meridian)
                </GlassMenuItem>
              </GlassMenuGroup>
              <GlassMenuSeparator />
              <GlassMenuCheckboxItem
                value="night-bridge"
                checked={state.theme === "dark"}
                onCheckedChange={() => toggleTheme()}
              >
                Night Bridge Mode
              </GlassMenuCheckboxItem>
              <GlassMenuItem onSelect={() => setIosInstallOpen(true)}>
                Install Offline on iPhone / iPad
              </GlassMenuItem>
              <GlassMenuSeparator />
              <GlassMenuItem destructive onSelect={() => setResetDialogOpen(true)}>
                Reset All to Defaults…
              </GlassMenuItem>
            </GlassMenuContent>
          </GlassMenu>
        </div>
      </header>

      {/* Main Content Area: Plain Sidebar + Scrollable Workspace */}
      <div className="grid min-h-0 grid-cols-1 gap-3 p-3 lg:grid-cols-[248px_minmax(0,1fr)]">
        {/* Desktop Left Sidebar (Plain Panel, min-h-0 overflow-y-auto) */}
        <aside className="hidden min-h-0 flex-col justify-between overflow-y-auto rounded-2xl border border-[var(--border)] bg-[var(--panel)] p-3 lg:flex">
          <nav aria-label="Workspace sections" className="flex flex-col gap-4">
            <div>
              <div className="mb-1.5 px-2 text-[10px] font-bold uppercase tracking-wider text-[var(--text-muted)]">
                Draft Survey
              </div>
              <div className="flex flex-col gap-1">
                <SidebarNavButton active={state.activeTab === "survey"} icon={AnchorIcon} label="Draft Survey" onClick={() => setTab("survey")} />
                <SidebarNavButton active={state.activeTab === "deductibles"} icon={Calculator01Icon} label="Deductibles" onClick={() => setTab("deductibles")} />
                <SidebarNavButton active={state.activeTab === "report"} icon={File02Icon} label="Report & PDF" onClick={() => setTab("report")} />
              </div>
            </div>

            <div>
              <div className="mb-1.5 px-2 text-[10px] font-bold uppercase tracking-wider text-[var(--text-muted)]">
                Trimming
              </div>
              <div className="flex flex-col gap-1">
                <SidebarNavButton active={state.activeTab === "trim"} icon={SlidersHorizontalIcon} label="Cargo Trimming" onClick={() => setTab("trim")} />
                <SidebarNavButton active={state.activeTab === "table"} icon={GridTableIcon} label="Trimming Table" onClick={() => setTab("table")} />
              </div>
            </div>

            <div>
              <div className="mb-1.5 px-2 text-[10px] font-bold uppercase tracking-wider text-[var(--text-muted)]">
                Voyage Loadable
              </div>
              <div className="flex flex-col gap-1">
                <SidebarNavButton active={state.activeTab === "loadable"} icon={WeightScaleIcon} label="Voyage Loadable" onClick={() => setTab("loadable")} />
                <SidebarNavButton active={state.activeTab === "loadable_rob"} icon={FuelStationIcon} label="ROB Summary" onClick={() => setTab("loadable_rob")} />
              </div>
            </div>

            <div>
              <div className="mb-1.5 px-2 text-[10px] font-bold uppercase tracking-wider text-[var(--text-muted)]">
                Vessel &amp; Fleet
              </div>
              <div className="flex flex-col gap-1">
                <SidebarNavButton active={state.activeTab === "vessel"} icon={BoatIcon} label="Edit Vessel Profile" onClick={() => setTab("vessel")} />
                <SidebarNavButton active={state.activeTab === "vessel_manager"} icon={Layers01Icon} label={`Fleet (${fleet.vessels.length})`} onClick={() => setTab("vessel_manager")} />
              </div>
            </div>
          </nav>

          {/* Compact Live Vessel Telemetry Footer */}
          <div className="mt-4 flex flex-col gap-2 border-t border-[var(--border)] pt-3 text-xs">
            <div className="flex items-center justify-between">
              <span className="text-[var(--text-muted)]">Loaded Cargo</span>
              <span className="font-mono-num font-bold text-[var(--navy)]">
                {Number.isFinite(surveyCalc.loadedCargo) ? `${fmtComma(surveyCalc.loadedCargo, 0)} mt` : "—"}
              </span>
            </div>
            <div className="flex items-center justify-between">
              <span className="text-[var(--text-muted)]">Max Loadable</span>
              <span className="font-mono-num font-bold text-amber-600 dark:text-amber-300">
                {loadableCalc.valid ? `${fmtComma(loadableCalc.totalVoyCargo, 0)} mt` : "—"}
              </span>
            </div>
            <div className="mt-1 flex items-center justify-between text-[10px] text-[var(--text-muted)]">
              <span>2/OFF DANG MINH THUC</span>
              <button
                type="button"
                onClick={loadMeridianDemo}
                className="inline-flex items-center gap-1 font-bold text-[var(--navy)] hover:underline"
              >
                <HugeiconsIcon icon={RefreshIcon} size={12} />
                Demo
              </button>
            </div>
            <div id="pwaOfflineBadge" className="text-[10px] text-emerald-600 dark:text-emerald-400 font-semibold" />
          </div>
        </aside>

        {/* Main Scrollable Column */}
        <main className="flex min-h-0 flex-col gap-3 overflow-y-auto pr-0.5">
          {/* Sub-navigation bar for mobile/tablet or quick sub-view switching */}
          {subTabs.length > 1 && (
            <div className="flex items-center justify-between gap-2 lg:hidden">
              <GlassTabs
                aria-label="Sub-section navigation"
                size="sm"
                options={subTabs}
                value={state.activeTab}
                onValueChange={(t) => setTab(t)}
              />
            </div>
          )}

          {renderActiveView()}
        </main>
      </div>

      {/* Hidden JSON File Input for Fleet / Vessel Import */}
      <input
        ref={vesselJsonInputRef}
        type="file"
        accept={isIosDevice() ? undefined : ".json,application/json,text/plain"}
        className="hidden"
        onChange={handleVesselJsonUpload}
      />

      {/* Printable A4 container */}
      <div id="printArea" />

      {/* Root Liquid Glass Dialogs & Toaster */}
      <AppDialogs />
      <GlassToaster side="top" align="end" />
    </div>
  );
}

function SidebarNavButton({
  active,
  icon,
  label,
  onClick,
}: {
  active: boolean;
  icon: Parameters<typeof HugeiconsIcon>[0]["icon"];
  label: string;
  onClick: () => void;
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      className={`flex items-center gap-2.5 rounded-xl px-2.5 py-2 text-left text-xs font-semibold transition-colors ${
        active
          ? "bg-[var(--navy)] text-white shadow-xs"
          : "text-[var(--text)] hover:bg-[var(--panel-2)]"
      }`}
    >
      <HugeiconsIcon icon={icon} size={16} />
      <span className="truncate">{label}</span>
    </button>
  );
}
