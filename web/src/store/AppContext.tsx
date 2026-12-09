import React, { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from "react";
import { toast } from "@/components/liquid-glass/glass-toast";
import {
  analyzeAndConvertCsvLcf,
  extractMappedCsvRows,
  guessCsvMapping,
  splitCsvRaw,
  type CsvColumnMapping,
  type CsvLcfAnalysis,
  type ParsedCsv,
  type RawMappedHydroRow,
} from "@/engine/csvMapper";
import { recomputeAllSurveys } from "@/engine/draftSurvey";
import { fmtComma, num } from "@/engine/format";
import { buildTrimmingTable, resolveHoldLcgMidship } from "@/engine/hydrostatics";
import { computeLoadable, type LoadableResult } from "@/engine/loadable";
import { exportJsonFile, isAndroidApp, syncSystemTheme, triggerHaptic } from "@/engine/pdfAndBridge";
import { VESSEL_PRESETS, makeDefaultLoadable, makeDefaultState, makeMeridianDemoState } from "@/engine/presets";
import {
  buildVesselJsonPayload,
  genId,
  loadAppState,
  loadFleet,
  loadSavedSurveys,
  persistSavedSurveys,
  saveAppState,
  saveFleet,
  stateFromVesselPayload,
} from "@/engine/storage";
import { computeTrimming, type TrimmingResult } from "@/engine/trimming";
import type {
  AppState,
  AppTab,
  FleetStore,
  FullHydroCache,
  SavedSurveyRecord,
  SurveyAllCalc,
  TrimTableCache,
  VesselJsonPayload,
} from "@/engine/types";

export interface PendingCsvState {
  parsed: ParsedCsv;
  sourceLabel: string;
  hasHeader: boolean;
  map: CsvColumnMapping;
}

export interface PendingLcfConfirm {
  rawRows: RawMappedHydroRow[];
  analysis: CsvLcfAnalysis;
}

export interface CreateVesselOptions {
  name: string;
  imo: string;
  flag: string;
  holdCount: 7 | 9;
  lbp: string;
  lightship: string;
  maxFwCap: string;
  template: "blank" | "sample";
  openEditor: boolean;
}

interface AppContextValue {
  state: AppState;
  fleet: FleetStore;
  savedSurveys: SavedSurveyRecord[];
  fullHydro: FullHydroCache | null;
  trimTable: TrimTableCache | null;
  surveyCalc: SurveyAllCalc;
  trimCalc: TrimmingResult;
  loadableCalc: LoadableResult;
  updateState: (updater: (prev: AppState) => AppState) => void;
  setTab: (tab: AppTab) => void;
  toggleTheme: () => void;
  switchHoldCount: (hc: 7 | 9) => void;
  sendDraftsToTrimming: (stageIdx?: number) => void;
  applyLoadableToTargetCargo: () => Promise<void>;
  pullSurveyRobToLoadable: () => void;
  autoFillMinStartRob: () => void;
  loadMeridianDemo: () => void;
  saveCurrentSurvey: (title: string, overwriteId?: string | null) => Promise<void>;
  loadSavedSurvey: (id: string) => void;
  deleteSavedSurvey: (id: string) => void;
  createNewVessel: (opts: CreateVesselOptions) => void;
  switchVessel: (id: string) => void;
  duplicateVessel: (id: string) => void;
  deleteVessel: (id: string) => void;
  exportVesselJson: (id?: string) => Promise<void>;
  exportAllFleetJson: () => Promise<void>;
  importJsonText: (rawText: string) => void;
  resetAllToDefaults: () => Promise<void>;
  openCsvImport: (rawText: string, sourceLabel?: string) => void;
  finalizeCsvImport: (rawRows: RawMappedHydroRow[], analysis: CsvLcfAnalysis, keepAp: boolean) => void;
  // Dialog visibility state
  saveSurveyOpen: boolean;
  setSaveSurveyOpen: (open: boolean) => void;
  saveSurveyTargetId: string | null;
  openSaveSurveyDialog: (targetId?: string | null) => void;
  savedSurveysOpen: boolean;
  setSavedSurveysOpen: (open: boolean) => void;
  pendingCsv: PendingCsvState | null;
  setPendingCsv: React.Dispatch<React.SetStateAction<PendingCsvState | null>>;
  pendingLcfConfirm: PendingLcfConfirm | null;
  setPendingLcfConfirm: (val: PendingLcfConfirm | null) => void;
  newVesselOpen: boolean;
  setNewVesselOpen: (open: boolean) => void;
  deleteVesselId: string | null;
  setDeleteVesselId: (id: string | null) => void;
  resetDialogOpen: boolean;
  setResetDialogOpen: (open: boolean) => void;
  iosInstallOpen: boolean;
  setIosInstallOpen: (open: boolean) => void;
  vesselJsonInputRef: React.RefObject<HTMLInputElement | null>;
}

const AppContext = createContext<AppContextValue | null>(null);

export function AppProvider({ children }: { children: React.ReactNode }) {
  const [state, setState] = useState<AppState>(() => loadAppState());
  const [fleet, setFleet] = useState<FleetStore>(() => loadFleet(loadAppState()));
  const [savedSurveys, setSavedSurveys] = useState<SavedSurveyRecord[]>(() => loadSavedSurveys());

  // Dialog states
  const [saveSurveyOpen, setSaveSurveyOpen] = useState(false);
  const [saveSurveyTargetId, setSaveSurveyTargetId] = useState<string | null>(null);
  const [savedSurveysOpen, setSavedSurveysOpen] = useState(false);
  const [pendingCsv, setPendingCsv] = useState<PendingCsvState | null>(null);
  const [pendingLcfConfirm, setPendingLcfConfirm] = useState<PendingLcfConfirm | null>(null);
  const [newVesselOpen, setNewVesselOpen] = useState(false);
  const [deleteVesselId, setDeleteVesselId] = useState<string | null>(null);
  const [resetDialogOpen, setResetDialogOpen] = useState(false);
  const [iosInstallOpen, setIosInstallOpen] = useState(false);
  const vesselJsonInputRef = useRef<HTMLInputElement | null>(null);

  useEffect(() => {
    if (isAndroidApp()) document.body.classList.add("is-android-app");
  }, []);

  useEffect(() => {
    syncSystemTheme(state.theme === "dark");
  }, [state.theme]);

  useEffect(() => {
    saveAppState(state);
    setFleet((prev) => {
      const idx = prev.vessels.findIndex((v) => v.id === prev.activeId);
      if (idx < 0) return prev;
      const updated = prev.vessels.slice();
      updated[idx] = { ...updated[idx], updatedAt: new Date().toISOString(), data: buildVesselJsonPayload(state) };
      const next = { ...prev, vessels: updated };
      saveFleet(next);
      return next;
    });
  }, [state]);

  const { fullHydro, trimTable } = useMemo(() => buildTrimmingTable(state), [
    state.s_lbp,
    state.s_tableUnit,
    state.hydrostatics,
    state.holds,
  ]);

  const surveyCalc = useMemo(() => recomputeAllSurveys(state, fullHydro), [state, fullHydro]);
  const trimCalc = useMemo(() => computeTrimming(state, surveyCalc, { fullHydro, trimTable }), [
    state,
    surveyCalc,
    fullHydro,
    trimTable,
  ]);
  const loadableCalc = useMemo(() => computeLoadable(state, fullHydro), [state, fullHydro]);

  const updateState = useCallback((updater: (prev: AppState) => AppState) => {
    setState((prev) => updater(prev));
  }, []);

  const setTab = useCallback((tab: AppTab) => {
    triggerHaptic();
    setState((prev) => ({ ...prev, activeTab: tab }));
  }, []);

  const toggleTheme = useCallback(() => {
    triggerHaptic();
    setState((prev) => ({ ...prev, theme: prev.theme === "dark" ? "light" : "dark" }));
  }, []);

  const switchHoldCount = useCallback((hc: 7 | 9) => {
    setState((prev) => {
      if (prev.holdCount === hc) return prev;
      const preset = VESSEL_PRESETS[hc];
      const nextHolds = preset.holds.map((h) => ({ ...h }));
      const nextLoadable = {
        ...prev.loadable,
        holdEnabled: nextHolds.map((_, i) => prev.loadable.holdEnabled[i] ?? true),
        holdSf: nextHolds.map((_, i) => prev.loadable.holdSf[i] ?? prev.loadable.commonSf),
      };
      return {
        ...prev,
        holdCount: hc,
        holds: nextHolds,
        sel2: [...preset.defaultSel2],
        seq2: [...preset.defaultSel2],
        sel3: [...preset.defaultSel3],
        seq3: [...preset.defaultSel3],
        loadable: nextLoadable,
      };
    });
    toast.info(`Switched hull layout to ${hc} Holds`);
  }, []);

  const sendDraftsToTrimming = useCallback(
    (stageIdx?: number) => {
      const idx = stageIdx ?? surveyCalc.activeStageForTrim;
      const st = surveyCalc.stages[idx];
      if (!st || !st.valid || !st.geom) {
        toast.error("Complete valid observed draughts first");
        return;
      }
      setState((prev) => ({
        ...prev,
        tr_da: st.geom!.aft.toFixed(2),
        tr_dm: st.geom!.mid.toFixed(2),
        tr_df: st.geom!.fwd.toFixed(2),
        activeTab: "trim",
      }));
      toast.success(`Sent ${["Initial", "Intermediate", "Final"][idx]} perpendicular drafts to Cargo Trimming`);
    },
    [surveyCalc]
  );

  const applyLoadableToTargetCargo = useCallback(async () => {
    if (!loadableCalc.valid || !Number.isFinite(loadableCalc.totalVoyCargo)) {
      toast.error("Complete valid Voyage Loadable calculation first");
      return;
    }
    const val = Math.round(loadableCalc.totalVoyCargo!);
    setState((prev) => ({ ...prev, v_targetCargo: String(val) }));
    toast.success(`Target Cargo (B/L) updated to ${fmtComma(val, 0)} mt`);
  }, [loadableCalc]);

  const pullSurveyRobToLoadable = useCallback(() => {
    const idx = Number(state.surveySub) as 0 | 1 | 2;
    const sv = state.surveys[idx];
    setState((prev) => ({
      ...prev,
      loadable: {
        ...prev.loadable,
        robHsfo: sv.hsfo || "0",
        robVlsfo: sv.vlsfo || "0",
        robMgo: sv.lsmgo || "0",
        robFw: sv.fw || "0",
        robBw: sv.bw || "0",
        robLo: sv.lo || "0",
        robOther: sv.other || "0",
      },
    }));
    toast.success(`Pulled ROB from ${["Initial", "Intermediate", "Final"][idx]} Survey`);
  }, [state.surveySub, state.surveys]);

  const autoFillMinStartRob = useCallback(() => {
    const req = loadableCalc.reqStartRob;
    setState((prev) => ({
      ...prev,
      loadable: {
        ...prev.loadable,
        robHsfo: Math.ceil(req.hsfo).toString(),
        robVlsfo: Math.ceil(req.vlsfo).toString(),
        robMgo: Math.ceil(req.mgo).toString(),
        robFw: Math.ceil(req.fw).toString(),
      },
    }));
    toast.success("Auto-filled minimum Start ROB (with reserve)");
  }, [loadableCalc.reqStartRob]);

  const loadMeridianDemo = useCallback(() => {
    const demo = makeMeridianDemoState(state.holdCount, state.theme);
    setFleet((prev) => {
      const existing = prev.vessels.find((v) => v.data?.vessel?.v_name === "MV Meridian");
      const snap = buildVesselJsonPayload(demo);
      let next: FleetStore;
      if (existing) {
        next = {
          activeId: existing.id,
          vessels: prev.vessels.map((v) =>
            v.id === existing.id ? { ...v, updatedAt: new Date().toISOString(), data: snap } : v
          ),
        };
      } else {
        const newId = genId("v");
        next = { activeId: newId, vessels: [{ id: newId, updatedAt: new Date().toISOString(), data: snap }, ...prev.vessels] };
      }
      saveFleet(next);
      return next;
    });
    setState(demo);
    toast.success("Loaded MV Meridian Demo Survey (9,793.899 t)");
  }, [state.holdCount, state.theme]);

  const openSaveSurveyDialog = useCallback((targetId: string | null = null) => {
    setSaveSurveyTargetId(targetId);
    setSaveSurveyOpen(true);
  }, []);

  const saveCurrentSurvey = useCallback(
    async (rawTitle: string, overwriteId?: string | null) => {
      const title = rawTitle.trim() || `${state.v_name || "Draft Survey"} • ${new Date().toISOString().slice(0, 10)}`;
      const stagesDone = ["Initial", "Intermediate", "Final"].filter((_, i) => surveyCalc.stages[i]?.valid);
      const stDate = state.surveys[2]?.date || state.surveys[1]?.date || state.surveys[0]?.date || new Date().toISOString().slice(0, 10);
      const existingIdx = overwriteId ? savedSurveys.findIndex((r) => r.id === overwriteId) : -1;
      const recId = existingIdx >= 0 ? savedSurveys[existingIdx].id : genId("sv");

      const rec: SavedSurveyRecord = {
        id: recId,
        title,
        savedAt: new Date().toISOString(),
        vesselName: state.v_name || "",
        imo: state.v_imo || "",
        pol: state.v_pol || "",
        pod: state.v_pod || "",
        cargoDesc: state.v_cargoDesc || "",
        surveyDate: stDate,
        cargoLoaded: Number.isFinite(surveyCalc.loadedCargo) ? surveyCalc.loadedCargo : null,
        stagesDone,
        snapshot: {
          v_pol: state.v_pol,
          v_pod: state.v_pod,
          v_cargoDesc: state.v_cargoDesc,
          v_targetCargo: state.v_targetCargo,
          v_constant: state.v_constant,
          sv_remark: state.sv_remark,
          comparePair: state.comparePair,
          reportView: state.reportView,
          surveySub: state.surveySub,
          signatures: state.signatures.map((s) => ({ ...s })),
          surveys: state.surveys.map((sv) => ({ ...sv, ab: { ...sv.ab } })) as AppState["surveys"],
        },
      };

      const nextList = savedSurveys.filter((r) => r.id !== recId);
      nextList.unshift(rec);
      setSavedSurveys(nextList);
      persistSavedSurveys(nextList);
      setState((prev) => ({ ...prev, activeSavedSurveyId: rec.id }));
      toast.success(existingIdx >= 0 ? `Overwritten "${title}"` : `Saved "${title}"`);
    },
    [savedSurveys, state, surveyCalc]
  );

  const loadSavedSurvey = useCallback(
    (id: string) => {
      const rec = savedSurveys.find((r) => r.id === id);
      if (!rec || !rec.snapshot) return;
      const snap = rec.snapshot;
      setState((prev) => {
        const base = makeDefaultState(prev.holdCount);
        return {
          ...prev,
          v_pol: snap.v_pol ?? prev.v_pol,
          v_pod: snap.v_pod ?? prev.v_pod,
          v_cargoDesc: snap.v_cargoDesc ?? prev.v_cargoDesc,
          v_targetCargo: snap.v_targetCargo ?? prev.v_targetCargo,
          v_constant: snap.v_constant ?? prev.v_constant,
          sv_remark: snap.sv_remark ?? prev.sv_remark,
          comparePair: snap.comparePair ?? prev.comparePair,
          reportView: snap.reportView ?? prev.reportView,
          surveySub: snap.surveySub ?? prev.surveySub,
          signatures: Array.isArray(snap.signatures) && snap.signatures.length === 3 ? snap.signatures.map((s) => ({ ...s })) : prev.signatures,
          surveys:
            Array.isArray(snap.surveys) && snap.surveys.length === 3
              ? ([0, 1, 2].map((i) => ({
                  ...base.surveys[i],
                  ...snap.surveys[i],
                  ab: { ...base.surveys[i].ab, ...(snap.surveys[i]?.ab || {}) },
                })) as AppState["surveys"])
              : prev.surveys,
          activeSavedSurveyId: rec.id,
          activeTab: prev.activeTab === "report" ? "report" : "survey",
        };
      });
      setSavedSurveysOpen(false);
      toast.success(`Loaded "${rec.title}"`);
    },
    [savedSurveys]
  );

  const deleteSavedSurvey = useCallback((id: string) => {
    setSavedSurveys((prev) => {
      const next = prev.filter((r) => r.id !== id);
      persistSavedSurveys(next);
      return next;
    });
    setState((prev) => (prev.activeSavedSurveyId === id ? { ...prev, activeSavedSurveyId: null } : prev));
    toast.info("Deleted saved draft survey");
  }, []);

  const createNewVessel = useCallback((opts: CreateVesselOptions) => {
    const base = makeDefaultState(opts.holdCount);
    const blankSurveys = base.surveys.map((sv) => ({
      ...sv,
      ap: "", as: "", mp: "", ms: "", fp: "", fs: "",
      bw: "", fw: "", hsfo: "", vlsfo: "", lsmgo: "", lo: "", other: "",
    })) as AppState["surveys"];

    const nextState: AppState = {
      ...base,
      theme: state.theme,
      activeTab: opts.openEditor ? "vessel" : "survey",
      v_name: opts.name.trim() || `MV New Vessel`,
      v_imo: opts.imo.trim(),
      v_flag: opts.flag.trim() || "Panama",
      s_lbp: opts.lbp.trim() || base.s_lbp,
      v_lightship: opts.lightship.trim() || base.v_lightship,
      v_maxFwCap: opts.maxFwCap.trim() || base.v_maxFwCap,
      surveys: opts.template === "blank" ? blankSurveys : base.surveys,
      loadable: makeDefaultLoadable(opts.holdCount),
    };

    const newId = genId("v");
    const snap = buildVesselJsonPayload(nextState);
    setFleet((prev) => {
      const next = { activeId: newId, vessels: [{ id: newId, updatedAt: new Date().toISOString(), data: snap }, ...prev.vessels] };
      saveFleet(next);
      return next;
    });
    setState(nextState);
    setNewVesselOpen(false);
    toast.success(`Created "${nextState.v_name}"`);
  }, [state.theme]);

  const switchVessel = useCallback(
    (id: string) => {
      const target = fleet.vessels.find((v) => v.id === id);
      if (!target) return;
      const nextState = stateFromVesselPayload(target.data, state.theme);
      setFleet((prev) => {
        const next = { ...prev, activeId: id };
        saveFleet(next);
        return next;
      });
      setState(nextState);
      toast.success(`Switched to ${nextState.v_name}`);
    },
    [fleet.vessels, state.theme]
  );

  const duplicateVessel = useCallback(
    (id: string) => {
      const src = fleet.vessels.find((v) => v.id === id);
      if (!src) return;
      const cloned: VesselJsonPayload = JSON.parse(JSON.stringify(src.data));
      cloned.vessel.v_name = `${cloned.vessel.v_name || "Vessel"} (Copy)`;
      const newId = genId("v");
      setFleet((prev) => {
        const next = { ...prev, vessels: [{ id: newId, updatedAt: new Date().toISOString(), data: cloned }, ...prev.vessels] };
        saveFleet(next);
        return next;
      });
      toast.success(`Duplicated "${cloned.vessel.v_name}"`);
    },
    [fleet.vessels]
  );

  const deleteVessel = useCallback(
    (id: string) => {
      if (fleet.vessels.length <= 1) {
        toast.error("Cannot delete the last remaining vessel");
        return;
      }
      const remaining = fleet.vessels.filter((v) => v.id !== id);
      let nextActiveId = fleet.activeId;
      if (fleet.activeId === id) {
        nextActiveId = remaining[0].id;
        setState(stateFromVesselPayload(remaining[0].data, state.theme));
      }
      const next = { activeId: nextActiveId, vessels: remaining };
      setFleet(next);
      saveFleet(next);
      setDeleteVesselId(null);
      toast.info("Vessel deleted");
    },
    [fleet, state.theme]
  );

  const exportVesselJson = useCallback(
    async (id?: string) => {
      const entry = id ? fleet.vessels.find((v) => v.id === id) : null;
      const payload = entry ? entry.data : buildVesselJsonPayload(state);
      const safeName = (payload.vessel.v_name || "vessel").replace(/[^a-zA-Z0-9_-]+/g, "_");
      await exportJsonFile(JSON.stringify(payload, null, 2), `${safeName}.json`);
      toast.success(`Exported ${safeName}.json`);
    },
    [fleet.vessels, state]
  );

  const exportAllFleetJson = useCallback(async () => {
    const bundle = {
      format: "cargo-trimming-fleet",
      version: 2,
      exportedAt: new Date().toISOString(),
      activeId: fleet.activeId,
      vessels: fleet.vessels,
      savedSurveys,
    };
    const dateTag = new Date().toISOString().slice(0, 10);
    await exportJsonFile(JSON.stringify(bundle, null, 2), `DraftTrim_Fleet_Backup_${dateTag}.json`);
    toast.success(`Exported ${fleet.vessels.length} vessel(s) & ${savedSurveys.length} saved survey(s)`);
  }, [fleet, savedSurveys]);

  const importJsonText = useCallback(
    (rawText: string) => {
      try {
        const data = JSON.parse(rawText);
        if (data?.format === "cargo-trimming-fleet" && Array.isArray(data.vessels) && data.vessels.length) {
          const importedVessels = data.vessels.map((v: { id?: string; updatedAt?: string; data: VesselJsonPayload }) => ({
            id: v.id || genId("v"),
            updatedAt: v.updatedAt || new Date().toISOString(),
            data: v.data,
          }));
          const activeId = importedVessels.some((v: { id: string }) => v.id === data.activeId)
            ? data.activeId
            : importedVessels[0].id;
          const nextFleet: FleetStore = { activeId, vessels: importedVessels };
          setFleet(nextFleet);
          saveFleet(nextFleet);
          const activeEntry = importedVessels.find((v: { id: string }) => v.id === activeId)!;
          setState(stateFromVesselPayload(activeEntry.data, state.theme));
          if (Array.isArray(data.savedSurveys)) {
            setSavedSurveys(data.savedSurveys);
            persistSavedSurveys(data.savedSurveys);
          }
          toast.success(`Restored ${importedVessels.length} vessel(s) from Fleet Backup`);
        } else if (data?.format === "cargo-trimming-vessel" && data.vessel) {
          const newId = genId("v");
          const nextState = stateFromVesselPayload(data as VesselJsonPayload, state.theme);
          setFleet((prev) => {
            const next = { activeId: newId, vessels: [{ id: newId, updatedAt: new Date().toISOString(), data }, ...prev.vessels] };
            saveFleet(next);
            return next;
          });
          setState(nextState);
          toast.success(`Imported vessel "${nextState.v_name}"`);
        } else {
          toast.error("Unrecognized JSON backup format");
        }
      } catch {
        toast.error("Invalid JSON file");
      }
    },
    [state.theme]
  );

  const resetAllToDefaults = useCallback(async () => {
    const fresh = makeDefaultState(9);
    const id = genId("v");
    const nextFleet: FleetStore = {
      activeId: id,
      vessels: [{ id, updatedAt: new Date().toISOString(), data: buildVesselJsonPayload(fresh) }],
    };
    setFleet(nextFleet);
    saveFleet(nextFleet);
    setState({ ...fresh, theme: state.theme });
    setResetDialogOpen(false);
    toast.success("Reset workspace to default Capesize 9-Hold preset");
  }, [state.theme]);

  const openCsvImport = useCallback((rawText: string, sourceLabel = "CSV") => {
    const parsed = splitCsvRaw(rawText);
    if ("error" in parsed) {
      toast.error(parsed.error);
      return;
    }
    const map = guessCsvMapping(parsed, parsed.hasHeader);
    setPendingCsv({ parsed, sourceLabel, hasHeader: parsed.hasHeader, map });
  }, []);

  const finalizeCsvImport = useCallback(
    (rawRows: RawMappedHydroRow[], analysis: CsvLcfAnalysis, keepAp: boolean) => {
      setState((prev) => {
        const lbp = num(prev.s_lbp) > 0 ? num(prev.s_lbp) : 220.0;
        let finalRows = analysis.rows;
        let nextHolds = prev.holds;
        if (keepAp) {
          finalRows = rawRows.map((r) => ({
            draft: r.draft.toFixed(2),
            disp: Number.isFinite(r.disp) ? String(r.disp) : "",
            tpc: String(r.tpc),
            mtc: String(r.mtc),
            lcf: r.lcf.toFixed(2),
          }));
        } else {
          const holdLcgsMid = resolveHoldLcgMidship(prev.holds, lbp);
          const hRaw = prev.holds.map((h) => num(h.lcg));
          if (hRaw.every((v) => Number.isFinite(v) && v >= 0) && hRaw[0] > hRaw[hRaw.length - 1]) {
            nextHolds = prev.holds.map((h, i) =>
              Number.isFinite(holdLcgsMid[i]) ? { ...h, lcg: holdLcgsMid[i].toFixed(2) } : h
            );
          }
        }
        return {
          ...prev,
          lcfKeepAp: keepAp,
          hydrostatics: finalRows,
          holds: nextHolds,
        };
      });
      setPendingLcfConfirm(null);
      setPendingCsv(null);
      toast.success(`Imported ${rawRows.length} hydrostatic rows`);
    },
    []
  );

  // Trigger commit from CSV Mapper -> either opens LCF confirm or finalizes directly
  const value = useMemo<AppContextValue>(
    () => ({
      state,
      fleet,
      savedSurveys,
      fullHydro,
      trimTable,
      surveyCalc,
      trimCalc,
      loadableCalc,
      updateState,
      setTab,
      toggleTheme,
      switchHoldCount,
      sendDraftsToTrimming,
      applyLoadableToTargetCargo,
      pullSurveyRobToLoadable,
      autoFillMinStartRob,
      loadMeridianDemo,
      saveCurrentSurvey,
      loadSavedSurvey,
      deleteSavedSurvey,
      createNewVessel,
      switchVessel,
      duplicateVessel,
      deleteVessel,
      exportVesselJson,
      exportAllFleetJson,
      importJsonText,
      resetAllToDefaults,
      openCsvImport,
      finalizeCsvImport,
      saveSurveyOpen,
      setSaveSurveyOpen,
      saveSurveyTargetId,
      openSaveSurveyDialog,
      savedSurveysOpen,
      setSavedSurveysOpen,
      pendingCsv,
      setPendingCsv,
      pendingLcfConfirm,
      setPendingLcfConfirm,
      newVesselOpen,
      setNewVesselOpen,
      deleteVesselId,
      setDeleteVesselId,
      resetDialogOpen,
      setResetDialogOpen,
      iosInstallOpen,
      setIosInstallOpen,
      vesselJsonInputRef,
    }),
    [
      state,
      fleet,
      savedSurveys,
      fullHydro,
      trimTable,
      surveyCalc,
      trimCalc,
      loadableCalc,
      updateState,
      setTab,
      toggleTheme,
      switchHoldCount,
      sendDraftsToTrimming,
      applyLoadableToTargetCargo,
      pullSurveyRobToLoadable,
      autoFillMinStartRob,
      loadMeridianDemo,
      saveCurrentSurvey,
      loadSavedSurvey,
      deleteSavedSurvey,
      createNewVessel,
      switchVessel,
      duplicateVessel,
      deleteVessel,
      exportVesselJson,
      exportAllFleetJson,
      importJsonText,
      resetAllToDefaults,
      openCsvImport,
      finalizeCsvImport,
      saveSurveyOpen,
      saveSurveyTargetId,
      openSaveSurveyDialog,
      savedSurveysOpen,
      pendingCsv,
      pendingLcfConfirm,
      newVesselOpen,
      deleteVesselId,
      resetDialogOpen,
      iosInstallOpen,
    ]
  );

  // Keep helper unused-warning clean while exporting for CSV dialog
  void extractMappedCsvRows;
  void analyzeAndConvertCsvLcf;

  return <AppContext.Provider value={value}>{children}</AppContext.Provider>;
}

export function useApp(): AppContextValue {
  const ctx = useContext(AppContext);
  if (!ctx) throw new Error("useApp must be used inside AppProvider");
  return ctx;
}
