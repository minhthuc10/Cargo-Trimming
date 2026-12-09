import {
  FLEET_STORAGE_KEY,
  SAVED_SURVEYS_KEY,
  STORAGE_KEY,
  makeDefaultState,
  normalizeLoadable,
} from "./presets";
import type {
  AppState,
  FleetStore,
  SavedSurveyRecord,
  VesselJsonPayload,
} from "./types";

export function genId(prefix: string): string {
  return `${prefix}_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 7)}`;
}

export function buildVesselJsonPayload(src: AppState): VesselJsonPayload {
  return {
    format: "cargo-trimming-vessel",
    version: 1,
    exportedAt: new Date().toISOString(),
    vessel: {
      v_name: src.v_name,
      v_imo: src.v_imo || "",
      v_flag: src.v_flag,
      v_pol: src.v_pol,
      v_pod: src.v_pod,
      v_cargoDesc: src.v_cargoDesc,
      holdCount: src.holdCount,
      s_lbp: src.s_lbp,
      v_refDens: src.v_refDens,
      v_lightship: src.v_lightship,
      v_constant: src.v_constant,
      v_keel: src.v_keel,
      v_targetCargo: src.v_targetCargo,
      v_llSummer: src.v_llSummer || "",
      v_llTropical: src.v_llTropical || "",
      v_llWinter: src.v_llWinter || "",
      v_fwa: src.v_fwa || "",
      v_maxFwCap: src.v_maxFwCap || "",
      s_tableUnit: src.s_tableUnit,
      s_tableDimUnit: src.s_tableDimUnit,
      lcfKeepAp: !!src.lcfKeepAp,
      marks: { ...src.marks },
      holds: src.holds.map((h) => ({ id: h.id, name: String(h.name || ""), lcg: String(h.lcg ?? ""), cap: String(h.cap ?? "") })),
      hydrostatics: src.hydrostatics.map((r) => ({
        draft: String(r.draft ?? ""),
        disp: String(r.disp ?? ""),
        tpc: String(r.tpc ?? ""),
        mtc: String(r.mtc ?? ""),
        lcf: String(r.lcf ?? ""),
      })),
    },
    surveys: src.surveys.map((sv) => ({ ...sv, ab: { ...sv.ab } })) as AppState["surveys"],
    report: {
      reportView: src.reportView,
      comparePair: src.comparePair,
      signatures: src.signatures.map((s) => ({ ...s })),
      sv_remark: src.sv_remark || "",
    },
    trimming: {
      trimMode: src.trimMode,
      lu_draft: src.lu_draft,
      cargoSource: src.cargoSource,
      tr_manualW: src.tr_manualW,
      tr_maxDm: src.tr_maxDm,
      tr_maxCap: src.tr_maxCap,
      tr_da: src.tr_da,
      tr_dm: src.tr_dm,
      tr_df: src.tr_df,
      tr_reqTrim: src.tr_reqTrim,
      tr_reqDir: src.tr_reqDir,
      sel2: [...src.sel2],
      seq2: [...src.seq2],
      stage2: src.stage2,
      sel3: [...src.sel3],
      seq3: [...src.seq3],
      stage3: src.stage3,
      h3_constraint: src.h3_constraint,
      h3_fixedSlot: src.h3_fixedSlot,
      h3_fixedW: src.h3_fixedW,
      h3_ratioPair: src.h3_ratioPair,
      h3_ratioA: src.h3_ratioA,
      h3_ratioB: src.h3_ratioB,
    },
    loadable: normalizeLoadable(src.loadable, src.holdCount),
  };
}

export function stateFromVesselPayload(payload: VesselJsonPayload, theme: AppState["theme"]): AppState {
  const hc: 7 | 9 = payload.vessel?.holdCount === 7 ? 7 : 9;
  const base = makeDefaultState(hc);
  const v = payload.vessel || ({} as VesselJsonPayload["vessel"]);
  const rep = payload.report || ({} as VesselJsonPayload["report"]);
  const tr = payload.trimming || ({} as VesselJsonPayload["trimming"]);

  return {
    ...base,
    theme,
    holdCount: hc,
    v_name: v.v_name ?? base.v_name,
    v_imo: v.v_imo ?? base.v_imo,
    v_flag: v.v_flag ?? base.v_flag,
    v_pol: v.v_pol ?? base.v_pol,
    v_pod: v.v_pod ?? base.v_pod,
    v_cargoDesc: v.v_cargoDesc ?? base.v_cargoDesc,
    s_lbp: v.s_lbp ?? base.s_lbp,
    v_refDens: v.v_refDens ?? base.v_refDens,
    v_lightship: v.v_lightship ?? base.v_lightship,
    v_constant: v.v_constant ?? base.v_constant,
    v_keel: v.v_keel ?? base.v_keel,
    v_targetCargo: v.v_targetCargo ?? base.v_targetCargo,
    v_llSummer: v.v_llSummer ?? base.v_llSummer,
    v_llTropical: v.v_llTropical ?? base.v_llTropical,
    v_llWinter: v.v_llWinter ?? base.v_llWinter,
    v_fwa: v.v_fwa ?? base.v_fwa,
    v_maxFwCap: v.v_maxFwCap ?? base.v_maxFwCap,
    s_tableUnit: v.s_tableUnit ?? base.s_tableUnit,
    s_tableDimUnit: v.s_tableDimUnit === "cm" ? "cm" : "m",
    lcfKeepAp: !!v.lcfKeepAp,
    marks: { ...base.marks, ...(v.marks || {}) },
    holds: Array.isArray(v.holds) && v.holds.length === hc ? v.holds.map((h, i) => ({ ...base.holds[i], ...h })) : base.holds,
    hydrostatics: Array.isArray(v.hydrostatics) && v.hydrostatics.length ? v.hydrostatics.map((r) => ({ ...r })) : base.hydrostatics,
    surveys:
      Array.isArray(payload.surveys) && payload.surveys.length === 3
        ? ([0, 1, 2].map((i) => ({
            ...base.surveys[i],
            ...payload.surveys[i],
            ab: { ...base.surveys[i].ab, ...(payload.surveys[i]?.ab || {}) },
          })) as AppState["surveys"])
        : base.surveys,
    reportView: rep.reportView ?? base.reportView,
    comparePair: rep.comparePair ?? base.comparePair,
    signatures: Array.isArray(rep.signatures) && rep.signatures.length === 3 ? rep.signatures.map((s) => ({ ...s })) : base.signatures,
    sv_remark: rep.sv_remark ?? "",
    trimMode: tr.trimMode === 3 ? 3 : 2,
    lu_draft: tr.lu_draft ?? base.lu_draft,
    cargoSource: tr.cargoSource ?? base.cargoSource,
    tr_manualW: tr.tr_manualW ?? base.tr_manualW,
    tr_maxDm: tr.tr_maxDm ?? base.tr_maxDm,
    tr_maxCap: tr.tr_maxCap ?? base.tr_maxCap,
    tr_da: tr.tr_da ?? base.tr_da,
    tr_dm: tr.tr_dm ?? base.tr_dm,
    tr_df: tr.tr_df ?? base.tr_df,
    tr_reqTrim: tr.tr_reqTrim ?? base.tr_reqTrim,
    tr_reqDir: tr.tr_reqDir ?? base.tr_reqDir,
    sel2: Array.isArray(tr.sel2) ? [...tr.sel2] : base.sel2,
    seq2: Array.isArray(tr.seq2) ? [...tr.seq2] : base.seq2,
    stage2: tr.stage2 ?? base.stage2,
    sel3: Array.isArray(tr.sel3) ? [...tr.sel3] : base.sel3,
    seq3: Array.isArray(tr.seq3) ? [...tr.seq3] : base.seq3,
    stage3: tr.stage3 ?? base.stage3,
    h3_constraint: tr.h3_constraint ?? base.h3_constraint,
    h3_fixedSlot: tr.h3_fixedSlot ?? base.h3_fixedSlot,
    h3_fixedW: tr.h3_fixedW ?? base.h3_fixedW,
    h3_ratioPair: tr.h3_ratioPair ?? base.h3_ratioPair,
    h3_ratioA: tr.h3_ratioA ?? base.h3_ratioA,
    h3_ratioB: tr.h3_ratioB ?? base.h3_ratioB,
    loadable: normalizeLoadable(payload.loadable, hc),
  };
}

export function loadAppState(): AppState {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (raw) {
      const parsed = JSON.parse(raw) as Partial<AppState>;
      const hc: 7 | 9 = parsed.holdCount === 7 ? 7 : 9;
      const base = makeDefaultState(hc);
      return {
        ...base,
        ...parsed,
        holdCount: hc,
        marks: { ...base.marks, ...(parsed.marks || {}) },
        holds: Array.isArray(parsed.holds) && parsed.holds.length === hc ? parsed.holds : base.holds,
        hydrostatics: Array.isArray(parsed.hydrostatics) && parsed.hydrostatics.length ? parsed.hydrostatics : base.hydrostatics,
        surveys:
          Array.isArray(parsed.surveys) && parsed.surveys.length === 3
            ? ([0, 1, 2].map((i) => ({
                ...base.surveys[i],
                ...parsed.surveys![i],
                ab: { ...base.surveys[i].ab, ...(parsed.surveys![i]?.ab || {}) },
              })) as AppState["surveys"])
            : base.surveys,
        signatures: Array.isArray(parsed.signatures) && parsed.signatures.length === 3 ? parsed.signatures : base.signatures,
        loadable: normalizeLoadable(parsed.loadable, hc),
      };
    }
  } catch {
    // fallback to defaults
  }
  return makeDefaultState(9);
}

export function saveAppState(state: AppState): void {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
  } catch {
    // ignore quota errors
  }
}

export function loadFleet(initialState: AppState): FleetStore {
  try {
    const raw = localStorage.getItem(FLEET_STORAGE_KEY);
    if (raw) {
      const parsed = JSON.parse(raw) as FleetStore;
      if (parsed && Array.isArray(parsed.vessels) && parsed.vessels.length) {
        return parsed;
      }
    }
  } catch {
    // fallback
  }
  const id = genId("v");
  return {
    activeId: id,
    vessels: [{ id, updatedAt: new Date().toISOString(), data: buildVesselJsonPayload(initialState) }],
  };
}

export function saveFleet(fleet: FleetStore): void {
  try {
    localStorage.setItem(FLEET_STORAGE_KEY, JSON.stringify(fleet));
  } catch {
    // ignore
  }
}

export function loadSavedSurveys(): SavedSurveyRecord[] {
  try {
    const raw = localStorage.getItem(SAVED_SURVEYS_KEY);
    if (raw) {
      const arr = JSON.parse(raw);
      if (Array.isArray(arr)) return arr;
    }
  } catch {
    // ignore
  }
  return [];
}

export function persistSavedSurveys(list: SavedSurveyRecord[]): void {
  try {
    localStorage.setItem(SAVED_SURVEYS_KEY, JSON.stringify(list));
  } catch {
    // ignore
  }
}
