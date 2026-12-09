export type ThemeMode = "light" | "dark";

export type AppTab =
  | "survey"
  | "deductibles"
  | "trim"
  | "table"
  | "loadable"
  | "loadable_rob"
  | "report"
  | "vessel"
  | "vessel_manager";

export type MarkSet = "A" | "B";
export type HydroMode = "csv" | "manual";
export type TrimDir = "STERN" | "HEAD" | "EVEN";
export type CargoSource = "auto" | "manual" | "maxdraft";
export type H3Constraint = "FIXED" | "RATIO" | "EQUAL";
export type PortRole = "load" | "load_fixed" | "pass" | "disch";
export type DraftPreset = "SUMMER" | "TROPICAL" | "WINTER" | "CUSTOM";
export type DwaMode = "berth" | "seall";
export type SfMode = "common" | "perhold";
export type SfUnit = "m3mt" | "ft3lt" | "dens";
export type MarginMode = "mt" | "pct";
export type ReportView = "0" | "1" | "2" | "compare";
export type ComparePair = "0-2" | "0-1";

export interface VesselMarks {
  aA: string;
  mA: string;
  fA: string;
  aB: string;
  mB: string;
  fB: string;
  lbmA: string;
  lbmB: string;
}

export interface HoldItem {
  id: number;
  name: string;
  lcg: string;
  cap: string;
}

export interface HydroRow {
  draft: string;
  disp: string;
  tpc: string;
  mtc: string;
  lcf: string;
}

export interface SurveyStageInput {
  date: string;
  ap: string;
  as: string;
  mp: string;
  ms: string;
  fp: string;
  fs: string;
  ab: {
    aft: MarkSet;
    mid: MarkSet;
    fwd: MarkSet;
  };
  hydroMode: HydroMode;
  mDisp: string;
  mTpc: string;
  mLcf: string;
  mMctM: string;
  mMctP: string;
  dens: string;
  bw: string;
  fw: string;
  hsfo: string;
  vlsfo: string;
  lsmgo: string;
  lo: string;
  other: string;
}

export interface SignatureEntry {
  pos: string;
  label: string;
  name: string;
  enabled: boolean;
}

export interface LegRates {
  outHsfo: string;
  outVlsfo: string;
  outMgo: string;
  outFw: string;
  madeOutFw: string;
  ecaHsfo: string;
  ecaVlsfo: string;
  ecaMgo: string;
  ecaFw: string;
  madeEcaFw: string;
  portHsfo: string;
  portVlsfo: string;
  portMgo: string;
  portFw: string;
  madePortFw: string;
}

export interface LoadablePort {
  name: string;
  role: PortRole;
  fixedCargo: string;
  distOut: string;
  distEca: string;
  spdOut: string;
  spdIn: string;
  collapsed: boolean;
  ratesOpen: boolean;
  rates: LegRates;
  inportDays: string;
  bunkHsfo: string;
  bunkVlsfo: string;
  bunkMgo: string;
  supplyFw: string;
  arrBw: string;
  depBw: string;
  arrLo: string;
  depLo: string;
  arrOther: string;
  depOther: string;
  robOv: Record<string, string>;
  draftEnabled: boolean;
  draftPreset: DraftPreset;
  maxDraft: string;
  dens: string;
  dwaMode: DwaMode;
  sag: string;
}

export interface LoadableState {
  reserveDays: string;
  robHsfo: string;
  robVlsfo: string;
  robMgo: string;
  robFw: string;
  robBw: string;
  robLo: string;
  robOther: string;
  ports: LoadablePort[];
  cubicEnabled: boolean;
  sfMode: SfMode;
  sfUnit: SfUnit;
  commonSf: string;
  brokenStowPct: string;
  holdEnabled: boolean[];
  holdSf: string[];
  marginMode: MarginMode;
  marginVal: string;
}

export interface AppState {
  theme: ThemeMode;
  activeTab: AppTab;
  holdCount: 7 | 9;
  surveySub: "0" | "1" | "2";
  reportView: ReportView;
  comparePair: ComparePair;
  v_name: string;
  v_imo: string;
  v_flag: string;
  v_pol: string;
  v_pod: string;
  v_cargoDesc: string;
  s_lbp: string;
  v_refDens: string;
  v_lightship: string;
  v_constant: string;
  v_keel: string;
  v_targetCargo: string;
  v_llSummer: string;
  v_llTropical: string;
  v_llWinter: string;
  v_fwa: string;
  v_maxFwCap: string;
  s_tableUnit: string;
  s_tableDimUnit: "m" | "cm";
  lcfKeepAp: boolean;
  marks: VesselMarks;
  holds: HoldItem[];
  hydrostatics: HydroRow[];
  surveys: [SurveyStageInput, SurveyStageInput, SurveyStageInput];
  signatures: SignatureEntry[];
  sv_remark: string;
  trimMode: 2 | 3;
  lu_draft: string;
  cargoSource: CargoSource;
  tr_manualW: string;
  tr_maxDm: string;
  tr_maxCap: "max" | "bl";
  tr_da: string;
  tr_dm: string;
  tr_df: string;
  tr_reqTrim: string;
  tr_reqDir: TrimDir;
  sel2: number[];
  seq2: number[];
  stage2: number;
  sel3: number[];
  seq3: number[];
  stage3: number;
  h3_constraint: H3Constraint;
  h3_fixedSlot: number;
  h3_fixedW: string;
  h3_ratioPair: "0-1" | "1-2" | "0-2";
  h3_ratioA: string;
  h3_ratioB: string;
  loadable: LoadableState;
  activeSavedSurveyId: string | null;
}

export interface CleanHydroRow {
  draft: number;
  disp: number;
  tpc: number;
  mtc: number;
  lcf: number;
}

export interface HoldDelta {
  dA: number;
  dF: number;
  dTrim: number;
}

export interface TrimTableRow extends CleanHydroRow {
  holds: HoldDelta[];
}

export interface FullHydroCache {
  rows: CleanHydroRow[];
  minDraft: number;
  maxDraft: number;
}

export interface TrimTableCache {
  lbp: number;
  unitW: number;
  rows: TrimTableRow[];
  minDraft: number;
  maxDraft: number;
}

export interface HydroLookupResult extends CleanHydroRow {
  clamped: boolean;
}

export interface TrimTableLookup {
  qmDraft: number;
  unitW: number;
  disp: number;
  tpc: number;
  mtc: number;
  lcf: number;
  holds: HoldDelta[];
  clamped: boolean;
}

export interface SurveyGeometry {
  lbp: number;
  lbm: number;
  aftObs: number;
  midObs: number;
  fwdObs: number;
  aftCorr: number;
  midCorr: number;
  fwdCorr: number;
  aft: number;
  mid: number;
  fwd: number;
  apparentTrim: number;
  trueTrim: number;
  meanOfMeans: number;
  quarterMean: number;
  hogSag: number;
  lookupDraft: number;
}

export interface SurveyStageCalc {
  valid: boolean;
  error?: string;
  date?: string;
  geom?: SurveyGeometry;
  hydro?: {
    disp: number;
    tpc: number;
    lcfRaw: number;
    lcfSurvey: number;
    mctM: number;
    mctP: number;
    mtcMean: number;
    dmz: number;
    note: string;
  };
  dockDens?: number;
  refDens?: number;
  deductions?: {
    bw: number;
    fw: number;
    hsfo: number;
    vlsfo: number;
    lsmgo: number;
    lo: number;
    other: number;
    total: number;
  };
  firstTrimCorr?: number;
  secondTrimCorr?: number;
  trimCorrDisp?: number;
  densityCorr?: number;
  correctedDisp?: number;
  netDisp?: number;
  dwt?: number;
  cargoOnBoard?: number;
}

export interface SurveyAllCalc {
  s0: SurveyStageCalc;
  s1: SurveyStageCalc;
  s2: SurveyStageCalc;
  stages: [SurveyStageCalc, SurveyStageCalc, SurveyStageCalc];
  loadedCargo: number;
  sourceLabel: string;
  targetCargo: number;
  remainingCargo: number;
  activeStageForTrim: number;
}

export interface SavedSurveyRecord {
  id: string;
  title: string;
  savedAt: string;
  vesselName: string;
  imo: string;
  pol: string;
  pod: string;
  cargoDesc: string;
  surveyDate: string;
  cargoLoaded: number | null;
  stagesDone: string[];
  snapshot: {
    v_pol: string;
    v_pod: string;
    v_cargoDesc: string;
    v_targetCargo: string;
    v_constant: string;
    sv_remark: string;
    comparePair: ComparePair;
    reportView: ReportView;
    surveySub: "0" | "1" | "2";
    signatures: SignatureEntry[];
    surveys: [SurveyStageInput, SurveyStageInput, SurveyStageInput];
  };
}

export interface VesselJsonPayload {
  format: "cargo-trimming-vessel";
  version: number;
  exportedAt: string;
  vessel: {
    v_name: string;
    v_imo: string;
    v_flag: string;
    v_pol: string;
    v_pod: string;
    v_cargoDesc: string;
    holdCount: 7 | 9;
    s_lbp: string;
    v_refDens: string;
    v_lightship: string;
    v_constant: string;
    v_keel: string;
    v_targetCargo: string;
    v_llSummer: string;
    v_llTropical: string;
    v_llWinter: string;
    v_fwa: string;
    v_maxFwCap: string;
    s_tableUnit: string;
    s_tableDimUnit: "m" | "cm";
    lcfKeepAp: boolean;
    marks: VesselMarks;
    holds: HoldItem[];
    hydrostatics: HydroRow[];
  };
  surveys: [SurveyStageInput, SurveyStageInput, SurveyStageInput];
  report: {
    reportView: ReportView;
    comparePair: ComparePair;
    signatures: SignatureEntry[];
    sv_remark: string;
  };
  trimming: {
    trimMode: 2 | 3;
    lu_draft: string;
    cargoSource: CargoSource;
    tr_manualW: string;
    tr_maxDm: string;
    tr_maxCap: "max" | "bl";
    tr_da: string;
    tr_dm: string;
    tr_df: string;
    tr_reqTrim: string;
    tr_reqDir: TrimDir;
    sel2: number[];
    seq2: number[];
    stage2: number;
    sel3: number[];
    seq3: number[];
    stage3: number;
    h3_constraint: H3Constraint;
    h3_fixedSlot: number;
    h3_fixedW: string;
    h3_ratioPair: "0-1" | "1-2" | "0-2";
    h3_ratioA: string;
    h3_ratioB: string;
  };
  loadable: LoadableState;
}

export interface FleetEntry {
  id: string;
  updatedAt: string;
  data: VesselJsonPayload;
}

export interface FleetStore {
  activeId: string;
  vessels: FleetEntry[];
}

export interface PdfLedgerItem {
  type: "band" | "row";
  label: string;
  col1: string;
  col2: string;
  tone: "none" | "subtle" | "strong";
}

export interface PdfReportPayload {
  title: string;
  isCompare: boolean;
  endColLabel: string;
  banner: { label: string; value: string }[];
  infoStrip: { label: string; value: string }[];
  observedRows: {
    station: string;
    initPort: string;
    initStbd: string;
    initMean: string;
    endPort: string;
    endStbd: string;
    endMean: string;
  }[];
  observedNote: string;
  calcRows: PdfLedgerItem[];
  deductRows: PdfLedgerItem[];
  resultRows: PdfLedgerItem[];
  remark: string;
  signatures: { label: string; name: string; date: string }[];
  pageFooter: string;
}
