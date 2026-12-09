import type {
  AppState,
  HoldItem,
  HydroRow,
  LegRates,
  LoadablePort,
  LoadableState,
  SignatureEntry,
  SurveyStageInput,
  VesselMarks,
} from "./types";

export const STORAGE_KEY = "draft_survey_trim_suite_v1";
export const FLEET_STORAGE_KEY = "draft_survey_vessel_fleet_v1";
export const SAVED_SURVEYS_KEY = "draft_survey_saved_records_v1";

export const LD_RATE_KEYS: (keyof LegRates)[] = [
  "outHsfo", "outVlsfo", "outMgo", "outFw", "madeOutFw",
  "ecaHsfo", "ecaVlsfo", "ecaMgo", "ecaFw", "madeEcaFw",
  "portHsfo", "portVlsfo", "portMgo", "portFw", "madePortFw",
];

export interface VesselPreset {
  name: string;
  imo: string;
  flag: string;
  pol: string;
  pod: string;
  cargoDesc: string;
  label: string;
  lbp: string;
  refDens: string;
  lightship: string;
  constant: string;
  keel: string;
  targetCargo: string;
  llSummer: string;
  llTropical: string;
  llWinter: string;
  fwa: string;
  maxFwCap: string;
  tableUnit: string;
  tableDimUnit: "m" | "cm";
  marks: VesselMarks;
  holds: HoldItem[];
  hydrostatics: HydroRow[];
  surveys: [SurveyStageInput, SurveyStageInput, SurveyStageInput];
  defaultSel2: number[];
  defaultSel3: number[];
}

export const VESSEL_PRESETS: Record<7 | 9, VesselPreset> = {
  7: {
    name: "MV Panamax Star",
    imo: "9742108",
    flag: "Panama",
    pol: "Port Hedland",
    pod: "Qingdao",
    cargoDesc: "Iron Ore Fines",
    label: "Panamax 7-Hold Bulk Carrier",
    lbp: "220.0",
    refDens: "1.025",
    lightship: "12800",
    constant: "180",
    keel: "0.000",
    targetCargo: "72000",
    llSummer: "14.45",
    llTropical: "14.75",
    llWinter: "14.15",
    fwa: "318",
    maxFwCap: "350",
    tableUnit: "100",
    tableDimUnit: "m",
    marks: { aA: "-5.0", mA: "0.0", fA: "2.5", aB: "-7.0", mB: "0.0", fB: "4.0", lbmA: "", lbmB: "" },
    holds: [
      { id: 1, name: "CH1", lcg: "-76.0", cap: "11200" },
      { id: 2, name: "CH2", lcg: "-50.5", cap: "13400" },
      { id: 3, name: "CH3", lcg: "-25.0", cap: "13400" },
      { id: 4, name: "CH4", lcg: "0.5", cap: "13400" },
      { id: 5, name: "CH5", lcg: "26.0", cap: "13400" },
      { id: 6, name: "CH6", lcg: "51.5", cap: "13400" },
      { id: 7, name: "CH7", lcg: "76.0", cap: "11800" },
    ],
    hydrostatics: [
      { draft: "6.00", disp: "32500", tpc: "59.80", mtc: "790.0", lcf: "-2.40" },
      { draft: "7.00", disp: "38560", tpc: "61.40", mtc: "832.0", lcf: "-1.50" },
      { draft: "8.00", disp: "44770", tpc: "62.80", mtc: "870.0", lcf: "-0.60" },
      { draft: "9.00", disp: "51110", tpc: "64.00", mtc: "905.0", lcf: "0.30" },
      { draft: "10.00", disp: "57565", tpc: "65.10", mtc: "938.0", lcf: "1.10" },
      { draft: "11.00", disp: "64120", tpc: "66.00", mtc: "966.0", lcf: "1.90" },
      { draft: "12.00", disp: "70760", tpc: "66.80", mtc: "992.0", lcf: "2.60" },
      { draft: "13.00", disp: "77475", tpc: "67.50", mtc: "1018.0", lcf: "3.40" },
      { draft: "14.00", disp: "84260", tpc: "68.20", mtc: "1044.0", lcf: "4.10" },
      { draft: "15.00", disp: "91115", tpc: "68.90", mtc: "1070.0", lcf: "4.80" },
    ],
    surveys: [
      {
        date: "2026-11-24",
        ap: "7.45", as: "7.49", mp: "6.84", ms: "6.88", fp: "6.22", fs: "6.26",
        ab: { aft: "A", mid: "A", fwd: "A" },
        hydroMode: "csv", mDisp: "", mTpc: "", mLcf: "", mMctM: "", mMctP: "",
        dens: "1.022", bw: "22500", fw: "180", hsfo: "650", vlsfo: "0", lsmgo: "120", lo: "25", other: "40",
      },
      {
        date: "2026-11-25",
        ap: "12.95", as: "12.99", mp: "12.65", ms: "12.69", fp: "12.28", fs: "12.32",
        ab: { aft: "A", mid: "A", fwd: "A" },
        hydroMode: "csv", mDisp: "", mTpc: "", mLcf: "", mMctM: "", mMctP: "",
        dens: "1.023", bw: "240", fw: "170", hsfo: "640", vlsfo: "0", lsmgo: "119", lo: "25", other: "40",
      },
      {
        date: "2026-11-26",
        ap: "13.68", as: "13.72", mp: "13.42", ms: "13.46", fp: "13.08", fs: "13.12",
        ab: { aft: "A", mid: "A", fwd: "A" },
        hydroMode: "csv", mDisp: "", mTpc: "", mLcf: "", mMctM: "", mMctP: "",
        dens: "1.023", bw: "120", fw: "160", hsfo: "635", vlsfo: "0", lsmgo: "118", lo: "25", other: "40",
      },
    ],
    defaultSel2: [0, 6],
    defaultSel3: [0, 3, 6],
  },
  9: {
    name: "MV Sakura Queen",
    imo: "9816542",
    flag: "Panama",
    pol: "Port Hedland",
    pod: "Qingdao",
    cargoDesc: "Iron Ore Fines",
    label: "Capesize 9-Hold Bulk Carrier",
    lbp: "285.0",
    refDens: "1.025",
    lightship: "24500",
    constant: "320",
    keel: "0.000",
    targetCargo: "178000",
    llSummer: "18.20",
    llTropical: "18.58",
    llWinter: "17.82",
    fwa: "410",
    maxFwCap: "450",
    tableUnit: "100",
    tableDimUnit: "m",
    marks: { aA: "-8.5", mA: "0.0", fA: "3.2", aB: "-10.5", mB: "0.0", fB: "5.0", lbmA: "", lbmB: "" },
    holds: [
      { id: 1, name: "CH1", lcg: "-103.5", cap: "19500" },
      { id: 2, name: "CH2", lcg: "-77.5", cap: "22500" },
      { id: 3, name: "CH3", lcg: "-51.5", cap: "22500" },
      { id: 4, name: "CH4", lcg: "-25.5", cap: "22500" },
      { id: 5, name: "CH5", lcg: "0.5", cap: "22500" },
      { id: 6, name: "CH6", lcg: "26.5", cap: "22500" },
      { id: 7, name: "CH7", lcg: "52.5", cap: "22500" },
      { id: 8, name: "CH8", lcg: "78.5", cap: "22500" },
      { id: 9, name: "CH9", lcg: "104.5", cap: "21000" },
    ],
    hydrostatics: [
      { draft: "5.00", disp: "51908.5", tpc: "110.30", mtc: "1885.09", lcf: "-9.42" },
      { draft: "6.00", disp: "63000.54", tpc: "111.46", mtc: "1930.88", lcf: "-9.32" },
      { draft: "7.00", disp: "74194.27", tpc: "112.41", mtc: "1972.87", lcf: "-9.03" },
      { draft: "8.00", disp: "85478.01", tpc: "113.29", mtc: "2014.54", lcf: "-8.51" },
      { draft: "9.00", disp: "96859.12", tpc: "114.41", mtc: "2071.21", lcf: "-7.54" },
      { draft: "10.00", disp: "108371.27", tpc: "115.91", mtc: "2152.95", lcf: "-5.99" },
      { draft: "11.00", disp: "120049.36", tpc: "117.69", mtc: "2250.29", lcf: "-4.12" },
      { draft: "12.00", disp: "131905.03", tpc: "119.41", mtc: "2348.24", lcf: "-2.27" },
      { draft: "13.00", disp: "143915.20", tpc: "120.79", mtc: "2430.15", lcf: "-0.75" },
      { draft: "14.00", disp: "156049.17", tpc: "121.89", mtc: "2495.89", lcf: "0.44" },
      { draft: "15.00", disp: "168281.91", tpc: "122.77", mtc: "2550.68", lcf: "1.42" },
      { draft: "16.00", disp: "180594.56", tpc: "123.45", mtc: "2591.91", lcf: "2.15" },
      { draft: "17.00", disp: "192964.00", tpc: "123.92", mtc: "2619.91", lcf: "2.65" },
      { draft: "18.00", disp: "205371.72", tpc: "124.23", mtc: "2637.39", lcf: "2.96" },
      { draft: "19.00", disp: "217804.86", tpc: "124.43", mtc: "2651.06", lcf: "3.20" },
      { draft: "19.30", disp: "221537.91", tpc: "124.45", mtc: "2654.77", lcf: "3.26" },
    ],
    surveys: [
      {
        date: "2026-11-24",
        ap: "8.80", as: "8.84", mp: "7.95", ms: "7.99", fp: "7.10", fs: "7.14",
        ab: { aft: "A", mid: "A", fwd: "A" },
        hydroMode: "csv", mDisp: "", mTpc: "", mLcf: "", mMctM: "", mMctP: "",
        dens: "1.024", bw: "58000", fw: "240", hsfo: "1250", vlsfo: "0", lsmgo: "190", lo: "45", other: "60",
      },
      {
        date: "2026-11-25",
        ap: "17.20", as: "17.24", mp: "16.85", ms: "16.89", fp: "16.42", fs: "16.46",
        ab: { aft: "A", mid: "A", fwd: "A" },
        hydroMode: "csv", mDisp: "", mTpc: "", mLcf: "", mMctM: "", mMctP: "",
        dens: "1.024", bw: "450", fw: "225", hsfo: "1235", vlsfo: "0", lsmgo: "188", lo: "45", other: "60",
      },
      {
        date: "2026-11-26",
        ap: "17.75", as: "17.79", mp: "17.42", ms: "17.46", fp: "17.00", fs: "17.04",
        ab: { aft: "A", mid: "A", fwd: "A" },
        hydroMode: "csv", mDisp: "", mTpc: "", mLcf: "", mMctM: "", mMctP: "",
        dens: "1.024", bw: "350", fw: "210", hsfo: "1220", vlsfo: "0", lsmgo: "185", lo: "45", other: "60",
      },
    ],
    defaultSel2: [0, 8],
    defaultSel3: [0, 4, 8],
  },
};

export function makeDefaultLegRates(): LegRates {
  return {
    outHsfo: "", outVlsfo: "", outMgo: "", outFw: "", madeOutFw: "",
    ecaHsfo: "", ecaVlsfo: "", ecaMgo: "", ecaFw: "", madeEcaFw: "",
    portHsfo: "", portVlsfo: "", portMgo: "", portFw: "", madePortFw: "",
  };
}

export function cloneLegRates(src?: Partial<LegRates> | null): LegRates {
  const out = makeDefaultLegRates();
  if (!src || typeof src !== "object") return out;
  for (const rk of LD_RATE_KEYS) {
    if (src[rk] !== undefined && src[rk] !== null) out[rk] = String(src[rk]);
  }
  return out;
}

export function makeBlankLoadablePort(name: string, role: LoadablePort["role"] = "pass"): LoadablePort {
  return {
    name,
    role,
    fixedCargo: "",
    distOut: "",
    distEca: "",
    spdOut: "",
    spdIn: "",
    collapsed: false,
    ratesOpen: true,
    rates: makeDefaultLegRates(),
    inportDays: "",
    bunkHsfo: "",
    bunkVlsfo: "",
    bunkMgo: "",
    supplyFw: "",
    arrBw: "",
    depBw: "",
    arrLo: "",
    depLo: "",
    arrOther: "",
    depOther: "",
    robOv: {},
    draftEnabled: false,
    draftPreset: "CUSTOM",
    maxDraft: "",
    dens: "",
    dwaMode: "berth",
    sag: "",
  };
}

export function makeDefaultLoadablePorts(): LoadablePort[] {
  return [
    makeBlankLoadablePort("Port A (Current)", "pass"),
    makeBlankLoadablePort("Port B (POL)", "load"),
    makeBlankLoadablePort("Port C (POD)", "disch"),
  ];
}

export function makeDefaultLoadable(holdCount: 7 | 9 = 9): LoadableState {
  const p = VESSEL_PRESETS[holdCount];
  return {
    reserveDays: "3.0",
    robHsfo: "0",
    robVlsfo: holdCount === 9 ? "1100" : "620",
    robMgo: holdCount === 9 ? "180" : "130",
    robFw: holdCount === 9 ? "220" : "180",
    robBw: holdCount === 9 ? "58000" : "22500",
    robLo: holdCount === 9 ? "45" : "25",
    robOther: holdCount === 9 ? "60" : "40",
    ports: makeDefaultLoadablePorts(),
    cubicEnabled: true,
    sfMode: "common",
    sfUnit: "m3mt",
    commonSf: "1.25",
    brokenStowPct: "0",
    holdEnabled: p.holds.map(() => true),
    holdSf: p.holds.map(() => "1.25"),
    marginMode: "mt",
    marginVal: "0",
  };
}

export function normalizeLoadablePort(pSrc: Partial<LoadablePort> | undefined, fallback: LoadablePort): LoadablePort {
  const out: LoadablePort = { ...fallback, rates: cloneLegRates(fallback.rates), robOv: {} };
  if (!pSrc || typeof pSrc !== "object") return out;
  const strKeys = [
    "name", "role", "fixedCargo", "distOut", "distEca", "spdOut", "spdIn", "inportDays",
    "bunkHsfo", "bunkVlsfo", "bunkMgo", "supplyFw",
    "arrBw", "depBw", "arrLo", "depLo", "arrOther", "depOther",
    "draftPreset", "maxDraft", "dens", "dwaMode", "sag",
  ] as const;
  for (const k of strKeys) {
    if (pSrc[k] !== undefined && pSrc[k] !== null) {
      (out as unknown as Record<string, string>)[k] = String(pSrc[k]);
    }
  }
  if (pSrc.draftEnabled !== undefined) out.draftEnabled = !!pSrc.draftEnabled;
  if (pSrc.collapsed !== undefined) out.collapsed = !!pSrc.collapsed;
  if (pSrc.ratesOpen !== undefined) out.ratesOpen = !!pSrc.ratesOpen;
  if (pSrc.robOv && typeof pSrc.robOv === "object") {
    for (const k of Object.keys(pSrc.robOv)) {
      const v = pSrc.robOv[k];
      if (v !== undefined && v !== null && String(v).trim() !== "") out.robOv[k] = String(v);
    }
  }
  out.rates = pSrc.rates && typeof pSrc.rates === "object" ? cloneLegRates(pSrc.rates) : makeDefaultLegRates();
  if (!["load", "load_fixed", "pass", "disch"].includes(out.role)) out.role = "pass";
  if (!["SUMMER", "TROPICAL", "WINTER", "CUSTOM"].includes(out.draftPreset)) out.draftPreset = "CUSTOM";
  if (!["berth", "seall"].includes(out.dwaMode)) out.dwaMode = "berth";
  return out;
}

export function normalizeLoadable(src: Partial<LoadableState> | undefined, holdCount: 7 | 9): LoadableState {
  const base = makeDefaultLoadable(holdCount);
  if (!src || typeof src !== "object") return base;
  const out: LoadableState = { ...base };
  const strKeys = [
    "reserveDays", "robHsfo", "robVlsfo", "robMgo", "robFw", "robBw", "robLo", "robOther",
    "sfMode", "sfUnit", "commonSf", "brokenStowPct", "marginMode", "marginVal",
  ] as const;
  for (const k of strKeys) {
    if (src[k] !== undefined && src[k] !== null) {
      (out as unknown as Record<string, string>)[k] = String(src[k]);
    }
  }
  if (src.cubicEnabled !== undefined) out.cubicEnabled = !!src.cubicEnabled;
  if (!["common", "perhold"].includes(out.sfMode)) out.sfMode = "common";
  if (!["m3mt", "ft3lt", "dens"].includes(out.sfUnit)) out.sfUnit = "m3mt";
  if (!["mt", "pct"].includes(out.marginMode)) out.marginMode = "mt";

  if (Array.isArray(src.ports) && src.ports.length >= 2) {
    out.ports = src.ports.map((p, idx) =>
      normalizeLoadablePort(p, makeBlankLoadablePort(`Port ${String.fromCharCode(65 + idx)}`, "pass"))
    );
  }
  out.holdEnabled = Array.from({ length: holdCount }, (_, i) =>
    Array.isArray(src.holdEnabled) && src.holdEnabled[i] !== undefined ? !!src.holdEnabled[i] : true
  );
  out.holdSf = Array.from({ length: holdCount }, (_, i) =>
    Array.isArray(src.holdSf) && src.holdSf[i] !== undefined ? String(src.holdSf[i]) : out.commonSf
  );
  return out;
}

export function makeDefaultSignatures(): SignatureEntry[] {
  return [
    { pos: "Left", label: "Chief Officer", name: "", enabled: true },
    { pos: "Center", label: "Master", name: "", enabled: true },
    { pos: "Right", label: "Surveyor", name: "", enabled: true },
  ];
}

export function makeDefaultState(holdCount: 7 | 9 = 9): AppState {
  const p = VESSEL_PRESETS[holdCount];
  return {
    theme: "light",
    activeTab: "survey",
    holdCount,
    surveySub: "0",
    reportView: "compare",
    comparePair: "0-2",
    v_name: p.name,
    v_imo: p.imo,
    v_flag: p.flag,
    v_pol: p.pol,
    v_pod: p.pod,
    v_cargoDesc: p.cargoDesc,
    s_lbp: p.lbp,
    v_refDens: p.refDens,
    v_lightship: p.lightship,
    v_constant: p.constant,
    v_keel: p.keel,
    v_targetCargo: p.targetCargo,
    v_llSummer: p.llSummer,
    v_llTropical: p.llTropical,
    v_llWinter: p.llWinter,
    v_fwa: p.fwa,
    v_maxFwCap: p.maxFwCap,
    s_tableUnit: p.tableUnit,
    s_tableDimUnit: p.tableDimUnit,
    lcfKeepAp: false,
    marks: { ...p.marks },
    holds: p.holds.map((h) => ({ ...h })),
    hydrostatics: p.hydrostatics.map((r) => ({ ...r })),
    surveys: p.surveys.map((sv) => ({ ...sv, ab: { ...sv.ab } })) as AppState["surveys"],
    signatures: makeDefaultSignatures(),
    sv_remark: "",
    trimMode: 2,
    lu_draft: holdCount === 9 ? "16.80" : "12.50",
    cargoSource: "auto",
    tr_manualW: holdCount === 9 ? "5000" : "2500",
    tr_maxDm: p.llSummer,
    tr_maxCap: "max",
    tr_da: holdCount === 9 ? "17.20" : "12.95",
    tr_dm: holdCount === 9 ? "16.85" : "12.65",
    tr_df: holdCount === 9 ? "16.42" : "12.28",
    tr_reqTrim: "0.00",
    tr_reqDir: "EVEN",
    sel2: [...p.defaultSel2],
    seq2: [...p.defaultSel2],
    stage2: 2,
    sel3: [...p.defaultSel3],
    seq3: [...p.defaultSel3],
    stage3: 3,
    h3_constraint: "EQUAL",
    h3_fixedSlot: 1,
    h3_fixedW: "1000",
    h3_ratioPair: "0-1",
    h3_ratioA: "50",
    h3_ratioB: "50",
    loadable: makeDefaultLoadable(holdCount),
    activeSavedSurveyId: null,
  };
}

export function makeMeridianDemoState(currentHoldCount: 7 | 9, theme: AppState["theme"]): AppState {
  const base = makeDefaultState(currentHoldCount);
  return {
    ...base,
    theme,
    activeTab: "report",
    reportView: "compare",
    comparePair: "0-2",
    v_name: "MV Meridian",
    v_imo: "9412805",
    v_flag: "Liberia",
    v_pol: "Port Hedland",
    v_pod: "Qingdao",
    v_cargoDesc: "Iron Ore Fines",
    s_lbp: "150",
    v_refDens: "1.025",
    v_lightship: "10000",
    v_constant: "85",
    v_keel: "0",
    v_targetCargo: "12500",
    marks: { aA: "-4", mA: "0", fA: "2", aB: "-6", mB: "-0.5", fB: "3", lbmA: "144", lbmB: "141" },
    surveys: [
      {
        date: "2026-11-16",
        fp: "4.90", fs: "4.96", mp: "5.17", ms: "5.23", ap: "5.46", as: "5.52",
        ab: { aft: "A", mid: "A", fwd: "A" },
        hydroMode: "manual", mDisp: "14820", mTpc: "28.4", mLcf: "1.3", mMctM: "180", mMctP: "196",
        dens: "1.018", bw: "1250", fw: "80", hsfo: "180", vlsfo: "0", lsmgo: "35", lo: "5", other: "30",
      },
      {
        date: "2026-11-18",
        fp: "6.40", fs: "6.44", mp: "6.66", ms: "6.70", ap: "6.92", as: "6.96",
        ab: { aft: "A", mid: "A", fwd: "A" },
        hydroMode: "manual", mDisp: "19450", mTpc: "31.8", mLcf: "-0.3", mMctM: "212", mMctP: "232",
        dens: "1.020", bw: "750", fw: "74", hsfo: "170", vlsfo: "0", lsmgo: "33", lo: "5", other: "30",
      },
      {
        date: "2026-11-20",
        fp: "7.72", fs: "7.76", mp: "7.96", ms: "8.00", ap: "8.24", as: "8.28",
        ab: { aft: "A", mid: "A", fwd: "A" },
        hydroMode: "manual", mDisp: "23760", mTpc: "34.8", mLcf: "-1.6", mMctM: "240", mMctP: "264",
        dens: "1.022", bw: "430", fw: "68", hsfo: "160", vlsfo: "0", lsmgo: "32", lo: "4", other: "30",
      },
    ],
  };
}
