import { fmt, fmtComma, fmtSigned, formatMarkOffsetNote, formatNiceDate, num, optNum } from "./format";
import { buildFullHydro, lcfMidshipAftPos, lookupHydroFull } from "./hydrostatics";
import type {
  AppState,
  FullHydroCache,
  MarkSet,
  PdfLedgerItem,
  PdfReportPayload,
  SurveyAllCalc,
  SurveyStageCalc,
  VesselMarks,
} from "./types";

export const MARK_STATIONS = [
  { id: "fwd" as const, label: "FWD", keyA: "fA" as const, keyB: "fB" as const },
  { id: "mid" as const, label: "MID", keyA: "mA" as const, keyB: "mB" as const },
  { id: "aft" as const, label: "AFT", keyA: "aA" as const, keyB: "aB" as const },
];

export type MarkStationId = "fwd" | "mid" | "aft";

export function markKeyFor(station: MarkStationId, set: MarkSet): keyof VesselMarks {
  const st = MARK_STATIONS.find((s) => s.id === station)!;
  return set === "B" ? st.keyB : st.keyA;
}

export function hasMarkOffset(marks: VesselMarks | undefined, station: MarkStationId, set: MarkSet): boolean {
  if (!marks) return false;
  const key = markKeyFor(station, set);
  return Number.isFinite(num(marks[key]));
}

export function computeSurveyStage(
  state: AppState,
  stageIdx: 0 | 1 | 2,
  fullHydroOpt?: FullHydroCache | null
): SurveyStageCalc {
  const sv = state.surveys[stageIdx];
  const lbp = num(state.s_lbp);
  if (!(lbp > 0)) return { valid: false, error: "Enter valid LBP > 0 in Edit Vessel." };

  const getOffset = (station: MarkStationId) => {
    const cur = sv.ab[station] === "B" ? "B" : "A";
    const hasA = hasMarkOffset(state.marks, station, "A");
    const hasB = hasMarkOffset(state.marks, station, "B");
    let eff: MarkSet = cur;
    if (cur === "B" && !hasB && hasA) eff = "A";
    else if (cur === "A" && !hasA && hasB) eff = "B";
    return num(state.marks[markKeyFor(station, eff)]);
  };

  const aftOffset = getOffset("aft");
  const midOffset = getOffset("mid");
  const fwdOffset = getOffset("fwd");
  const missingStations = MARK_STATIONS
    .filter((st) => !Number.isFinite(getOffset(st.id)))
    .map((st) => `${st.label} (${sv.ab[st.id] === "B" ? "B" : "A"})`);
  if (missingStations.length) {
    return { valid: false, error: `Enter valid mark offset for ${missingStations.join(", ")} in Edit Vessel.` };
  }

  const midMarkPos = lbp / 2.0 + midOffset;
  const aftMarkPos = lbp + aftOffset;
  if (!(fwdOffset < midMarkPos && midMarkPos < aftMarkPos)) {
    return { valid: false, error: "Mark offsets must be ordered Forward < Midships < Aft." };
  }

  const geomLbm = aftMarkPos - fwdOffset;
  let lbm = geomLbm;
  if (sv.ab.fwd === sv.ab.aft) {
    const lbmStr = sv.ab.fwd === "B" ? state.marks.lbmB : state.marks.lbmA;
    if (String(lbmStr || "").trim() !== "") {
      const enteredLbm = num(lbmStr);
      if (!(enteredLbm > 0)) return { valid: false, error: "LBM must be > 0." };
      if (Math.abs(enteredLbm - geomLbm) > 0.01 + 1e-9) {
        return {
          valid: false,
          error: `LBM (${fmt(enteredLbm, 3)}m) differs from geometric LBM (${fmt(geomLbm, 3)}m) by > 0.01m.`,
        };
      }
      lbm = enteredLbm;
    }
  }

  const ap = num(sv.ap);
  const as = num(sv.as);
  const mp = num(sv.mp);
  const ms = num(sv.ms);
  const fp = num(sv.fp);
  const fs = num(sv.fs);
  if (![ap, as, mp, ms, fp, fs].every((v) => Number.isFinite(v) && v > 0)) {
    return { valid: false, error: "Enter all 6 observed draughts (> 0 m)." };
  }

  const aftObs = (ap + as) / 2.0;
  const midObs = (mp + ms) / 2.0;
  const fwdObs = (fp + fs) / 2.0;
  const apparentTrim = aftObs - fwdObs;
  const slope = apparentTrim / lbm;

  const aftCorr = -slope * aftOffset;
  const midCorr = -slope * midOffset;
  const fwdCorr = -slope * fwdOffset;
  const aft = aftObs + aftCorr;
  const mid = midObs + midCorr;
  const fwd = fwdObs + fwdCorr;

  const trueTrim = aft - fwd;
  const endMean = (fwd + aft) / 2.0;
  const meanOfMeans = (endMean + mid) / 2.0;
  const quarterMean = (meanOfMeans + mid) / 2.0;
  const hogSag = mid - endMean;

  const keel = optNum(state.v_keel);
  if (!Number.isFinite(keel) || keel < 0) return { valid: false, error: "Keel thickness must be >= 0." };
  const lookupDraft = quarterMean - keel;
  if (lookupDraft <= 0) return { valid: false, error: "Keel thickness exceeds QM draught." };

  const geom = {
    lbp, lbm, aftObs, midObs, fwdObs, aftCorr, midCorr, fwdCorr,
    aft, mid, fwd, apparentTrim, trueTrim, meanOfMeans, quarterMean, hogSag, lookupDraft,
  };

  let disp: number;
  let tpc: number;
  let lcfRaw: number;
  let mctM: number;
  let mctP: number;
  let mtcMean = NaN;
  let hydroNote = "";

  if (sv.hydroMode === "manual") {
    disp = num(sv.mDisp);
    tpc = num(sv.mTpc);
    lcfRaw = num(sv.mLcf);
    mctM = num(sv.mMctM);
    mctP = num(sv.mMctP);
    if (!(disp > 0) || !(tpc > 0) || !Number.isFinite(lcfRaw) || !(mctM > 0) || !(mctP > 0)) {
      return { valid: false, geom, error: "Enter all manual Hydrostatic values (Disp, TPC, LCF, MCTC ±0.50m)." };
    }
    mtcMean = (mctM + mctP) / 2.0;
    hydroNote = "Manual Hydrostatics";
  } else {
    const fh = fullHydroOpt !== undefined ? fullHydroOpt : buildFullHydro(state);
    if (!fh || fh.rows.length < 2) {
      return { valid: false, geom, error: "Import/enter at least 2 hydrostatic rows in Edit Vessel." };
    }
    const c = lookupHydroFull(fh, lookupDraft);
    const lo = lookupHydroFull(fh, lookupDraft - 0.5);
    const hi = lookupHydroFull(fh, lookupDraft + 0.5);
    if (!c || !lo || !hi || !(c.disp > 0)) {
      return { valid: false, geom, error: "Hydrostatic table requires valid Displacement column (Disp > 0)." };
    }
    disp = c.disp;
    tpc = c.tpc;
    lcfRaw = c.lcf;
    mctM = lo.mtc;
    mctP = hi.mtc;
    mtcMean = c.mtc;
    const outOfRange = lookupDraft - 0.5 < fh.minDraft - 1e-4 || lookupDraft + 0.5 > fh.maxDraft + 1e-4;
    hydroNote = outOfRange
      ? `Table (${fmt(fh.minDraft, 2)}–${fmt(fh.maxDraft, 2)}m • clamped)`
      : `Table (${fh.rows.length} rows) @ ${fmt(lookupDraft, 3)}m`;
  }

  const lcfSurvey = lcfMidshipAftPos(lcfRaw, lbp);
  const refDens = num(state.v_refDens);
  const dockDens = num(sv.dens);
  if (!(refDens > 0)) return { valid: false, geom, error: "Table water density must be > 0." };
  if (!(dockDens > 0)) return { valid: false, geom, error: "Enter Dock Water Density > 0 (e.g. 1.025)." };

  const bw = optNum(sv.bw);
  const fw = optNum(sv.fw);
  const hsfo = optNum(sv.hsfo);
  const vlsfo = optNum(sv.vlsfo);
  const lsmgo = optNum(sv.lsmgo);
  const lo = optNum(sv.lo);
  const other = optNum(sv.other);
  if ([bw, fw, hsfo, vlsfo, lsmgo, lo, other].some((v) => !Number.isFinite(v) || v < 0)) {
    return { valid: false, geom, error: "Deductions must be >= 0." };
  }
  const deductibles = bw + fw + hsfo + vlsfo + lsmgo + lo + other;

  const firstTrimCorr = (100.0 * trueTrim * tpc * lcfSurvey) / lbp;
  const secondTrimCorr = (50.0 * trueTrim * trueTrim * (mctP - mctM)) / lbp;
  const trimCorrDisp = disp + firstTrimCorr + secondTrimCorr;
  const correctedDisp = trimCorrDisp * (dockDens / refDens);
  const densityCorr = correctedDisp - trimCorrDisp;
  const netDisp = correctedDisp - deductibles;

  const lightship = num(state.v_lightship);
  const constant = optNum(state.v_constant);
  const dwt = lightship > 0 ? correctedDisp - lightship : NaN;
  const cargoOnBoard = lightship > 0 && Number.isFinite(constant) ? dwt - deductibles - constant : NaN;

  return {
    valid: true,
    date: sv.date || "",
    geom,
    hydro: { disp, tpc, lcfRaw, lcfSurvey, mctM, mctP, mtcMean, dmz: mctP - mctM, note: hydroNote },
    dockDens,
    refDens,
    deductions: { bw, fw, hsfo, vlsfo, lsmgo, lo, other, total: deductibles },
    firstTrimCorr,
    secondTrimCorr,
    trimCorrDisp,
    densityCorr,
    correctedDisp,
    netDisp,
    dwt,
    cargoOnBoard,
  };
}

export function recomputeAllSurveys(
  state: AppState,
  fullHydroOpt?: FullHydroCache | null
): SurveyAllCalc {
  const fh = fullHydroOpt !== undefined ? fullHydroOpt : buildFullHydro(state);
  const s0 = computeSurveyStage(state, 0, fh);
  const s1 = computeSurveyStage(state, 1, fh);
  const s2 = computeSurveyStage(state, 2, fh);
  const stages: [SurveyStageCalc, SurveyStageCalc, SurveyStageCalc] = [s0, s1, s2];

  const pairEndIdx: 1 | 2 = state.comparePair === "0-1" ? 1 : 2;
  const endStage = stages[pairEndIdx];
  const endName = pairEndIdx === 1 ? "Intermediate" : "Final";

  let loadedCargo = NaN;
  let sourceLabel = "";
  let activeStageForTrim: number = pairEndIdx;

  if (s0.valid && endStage.valid && s0.netDisp !== undefined && endStage.netDisp !== undefined) {
    loadedCargo = endStage.netDisp - s0.netDisp;
    sourceLabel = `${endName} − Initial Net Disp`;
    activeStageForTrim = pairEndIdx;
  } else if (s0.valid && s2.valid && s0.netDisp !== undefined && s2.netDisp !== undefined) {
    loadedCargo = s2.netDisp - s0.netDisp;
    sourceLabel = "Final − Initial Net Disp";
    activeStageForTrim = 2;
  } else if (s0.valid && s1.valid && s0.netDisp !== undefined && s1.netDisp !== undefined) {
    loadedCargo = s1.netDisp - s0.netDisp;
    sourceLabel = "Intermediate − Initial Net Disp";
    activeStageForTrim = 1;
  } else if (s2.valid && Number.isFinite(s2.cargoOnBoard)) {
    loadedCargo = s2.cargoOnBoard!;
    sourceLabel = "Final Cargo on Board";
    activeStageForTrim = 2;
  } else if (s1.valid && Number.isFinite(s1.cargoOnBoard)) {
    loadedCargo = s1.cargoOnBoard!;
    sourceLabel = "Intermediate Cargo on Board";
    activeStageForTrim = 1;
  } else if (s0.valid && Number.isFinite(s0.cargoOnBoard)) {
    loadedCargo = s0.cargoOnBoard!;
    sourceLabel = "Initial Cargo on Board";
    activeStageForTrim = 0;
  }

  const targetCargo = num(state.v_targetCargo);
  const remainingCargo =
    Number.isFinite(targetCargo) && Number.isFinite(loadedCargo) ? targetCargo - loadedCargo : NaN;

  return { s0, s1, s2, stages, loadedCargo, sourceLabel, targetCargo, remainingCargo, activeStageForTrim };
}

export function buildSurveyPdfPayload(state: AppState, calc: SurveyAllCalc): PdfReportPayload {
  const rv = state.reportView;
  const isCompare = rv === "compare";
  const pairEndIdx: 1 | 2 = state.comparePair === "0-1" ? 1 : 2;
  const s0 = calc.s0;
  const sEnd = calc.stages[pairEndIdx];
  const stageIdx = (isCompare ? pairEndIdx : Number(rv)) as 0 | 1 | 2;
  const stageNames = ["Initial", "Intermediate", "Final"];
  const activeStageName = stageNames[stageIdx] || "Final";
  const endShortLabel = pairEndIdx === 1 ? "Interm." : "Final";
  const endFullName = pairEndIdx === 1 ? "Intermediate" : "Final";

  const cargoDiff =
    s0.valid && sEnd.valid && s0.netDisp !== undefined && sEnd.netDisp !== undefined
      ? sEnd.netDisp - s0.netDisp
      : NaN;

  const vesselName = (state.v_name || "").trim() || `${state.holdCount}-Hold Vessel`;
  const imoStr = (state.v_imo || "").trim() || "-";
  const flagStr = (state.v_flag || "").trim() || "-";
  const polStr = (state.v_pol || "").trim();
  const podStr = (state.v_pod || "").trim();
  const portStr = polStr && podStr ? `${polStr} / ${podStr}` : polStr || podStr || "-";
  const cargoDesc = (state.v_cargoDesc || "").trim() || "-";
  const lbpVal = num(state.s_lbp);
  const lbpStr = Number.isFinite(lbpVal) && lbpVal > 0 ? `${fmt(lbpVal, 2)} m` : "-";

  const dInitStr = formatNiceDate(state.surveys[0]?.date);
  const dEndStr = formatNiceDate(state.surveys[pairEndIdx]?.date);
  const activeDateStr = formatNiceDate(state.surveys[stageIdx]?.date);
  const bannerDate = isCompare
    ? dInitStr !== "-" && dEndStr !== "-" && dInitStr !== dEndStr
      ? `${dInitStr} – ${dEndStr}`
      : dEndStr !== "-"
        ? dEndStr
        : dInitStr
    : activeDateStr;
  const typeLabel = isCompare ? `Initial – ${endShortLabel}` : activeStageName;

  const banner = [
    { label: "VESSEL", value: vesselName.toUpperCase() },
    { label: "IMO", value: imoStr },
    { label: "FLAG", value: flagStr },
    { label: "PORT", value: portStr },
    { label: "DATE", value: bannerDate },
    { label: "TYPE", value: typeLabel },
  ];

  const coSig = state.signatures?.[0];
  const chiefOffName = coSig?.name?.trim() ? coSig.name.trim() : "-";
  const densText = isCompare
    ? `${s0.valid ? fmt(s0.dockDens, 3) : "-"} / ${sEnd.valid ? fmt(sEnd.dockDens, 3) : "-"} t/m³`
    : calc.stages[stageIdx]?.valid
      ? `${fmt(calc.stages[stageIdx].dockDens, 3)} t/m³`
      : `${state.surveys[stageIdx]?.dens || "-"} t/m³`;

  const infoStrip = [
    { label: "Chief Officer", value: chiefOffName },
    { label: "Cargo", value: cargoDesc },
    { label: "Dock Water Density", value: densText },
    { label: "LBP", value: lbpStr },
  ];

  const obsFmt = (v: string) => {
    const n = num(v);
    return Number.isFinite(n) ? n.toFixed(3) : "-";
  };
  const obsMean = (p: string, s: string) => {
    const a = num(p);
    const b = num(s);
    return Number.isFinite(a) && Number.isFinite(b) ? ((a + b) / 2.0).toFixed(3) : "-";
  };
  const svA = isCompare ? state.surveys[0] : state.surveys[stageIdx];
  const svB = state.surveys[pairEndIdx];

  const observedRows = [
    {
      station: "FWD",
      initPort: obsFmt(svA.fp), initStbd: obsFmt(svA.fs), initMean: obsMean(svA.fp, svA.fs),
      endPort: obsFmt(svB.fp), endStbd: obsFmt(svB.fs), endMean: obsMean(svB.fp, svB.fs),
    },
    {
      station: "MID",
      initPort: obsFmt(svA.mp), initStbd: obsFmt(svA.ms), initMean: obsMean(svA.mp, svA.ms),
      endPort: obsFmt(svB.mp), endStbd: obsFmt(svB.ms), endMean: obsMean(svB.mp, svB.ms),
    },
    {
      station: "AFT",
      initPort: obsFmt(svA.ap), initStbd: obsFmt(svA.as), initMean: obsMean(svA.ap, svA.as),
      endPort: obsFmt(svB.ap), endStbd: obsFmt(svB.as), endMean: obsMean(svB.ap, svB.as),
    },
  ];

  const observedNote = isCompare
    ? `Draft mark offsets — ${formatMarkOffsetNote(svA, "Initial")}  •  ${formatMarkOffsetNote(svB, endFullName)}`
    : formatMarkOffsetNote(svA, "");

  const fmtDeflShort = (st: SurveyStageCalc) => {
    if (!st.valid || !st.geom) return "-";
    const hs = st.geom.hogSag;
    const tag = Math.abs(hs) < 0.0005 ? "EVEN" : hs > 0 ? "SAG" : "HOG";
    return `${fmt(Math.abs(hs), 3)} (${tag})`;
  };

  const lsNum = num(state.v_lightship);
  const constNum = optNum(state.v_constant);
  const calcRows: PdfLedgerItem[] = [];
  const deductRows: PdfLedgerItem[] = [];
  const resultRows: PdfLedgerItem[] = [];

  if (isCompare) {
    const v0 = (fn: (s: SurveyStageCalc) => string) => (s0.valid ? fn(s0) : "-");
    const v1 = (fn: (s: SurveyStageCalc) => string) => (sEnd.valid ? fn(sEnd) : "-");
    const cBand = (label: string) => calcRows.push({ type: "band", label, col1: "", col2: "", tone: "none" });
    const cRow = (label: string, fn: (s: SurveyStageCalc) => string, tone: PdfLedgerItem["tone"] = "none") =>
      calcRows.push({ type: "row", label, col1: v0(fn), col2: v1(fn), tone });

    cBand("DRAFTS AT PERPENDICULARS");
    cRow("Draft at FP (m)", (s) => fmt(s.geom?.fwd, 3));
    cRow("Draft at MP (m)", (s) => fmt(s.geom?.mid, 3));
    cRow("Draft at AP (m)", (s) => fmt(s.geom?.aft, 3));
    cRow("Hull Deflection", (s) => fmtDeflShort(s));
    cBand("TRIM CORRECTIONS");
    cRow("Mean of Means (m)", (s) => fmt(s.geom?.meanOfMeans, 4));
    cRow("Quarter Mean (m)", (s) => fmt(s.geom?.quarterMean, 4));
    cRow("Actual Trim (m)", (s) => fmtSigned(s.geom?.trueTrim, 3));
    cRow("Displacement (mt)", (s) => fmtComma(s.hydro?.disp, 1));
    cRow("MTC at Mean Draft", (s) => fmtComma(s.hydro?.mtcMean, 1));
    cRow("Diff of MTC (±0.5)", (s) => fmt(s.hydro?.dmz, 1));
    cRow("1st Trim Corr (mt)", (s) => fmtSigned(s.firstTrimCorr, 1));
    cRow("2nd Trim Corr (mt)", (s) => fmtSigned(s.secondTrimCorr, 1));
    cRow("Disp. Corrected (Trim)", (s) => fmtComma(s.trimCorrDisp, 1), "subtle");
    cBand("DENSITY CORRECTION");
    cRow("Density Corr (mt)", (s) => fmtSigned(s.densityCorr, 1));
    cRow("Final Displacement", (s) => fmtComma(s.correctedDisp, 1), "strong");

    const dRow = (label: string, c1: string, c2: string, tone: PdfLedgerItem["tone"] = "none") =>
      deductRows.push({ type: "row", label, col1: c1, col2: c2, tone });
    const lsNumStr = Number.isFinite(lsNum) ? fmtComma(lsNum, 1) : "-";
    const constNumStr = Number.isFinite(constNum) ? fmtComma(constNum, 1) : "-";
    dRow("Lightship (mt)", lsNumStr, lsNumStr);
    dRow("Deadweight (mt)", v0((s) => fmtComma(s.dwt, 1)), v1((s) => fmtComma(s.dwt, 1)));
    dRow("Ballast Water (mt)", v0((s) => fmtComma(s.deductions?.bw, 1)), v1((s) => fmtComma(s.deductions?.bw, 1)));
    dRow("Fresh Water (mt)", v0((s) => fmtComma(s.deductions?.fw, 1)), v1((s) => fmtComma(s.deductions?.fw, 1)));
    dRow("Heavy Fuel Oil (HSFO, mt)", v0((s) => fmtComma(s.deductions?.hsfo, 1)), v1((s) => fmtComma(s.deductions?.hsfo, 1)));
    dRow("VLSFO (mt)", v0((s) => fmtComma(s.deductions?.vlsfo, 1)), v1((s) => fmtComma(s.deductions?.vlsfo, 1)));
    dRow("Diesel Oil (LSMGO, mt)", v0((s) => fmtComma(s.deductions?.lsmgo, 1)), v1((s) => fmtComma(s.deductions?.lsmgo, 1)));
    dRow("Lubricating Oil (mt)", v0((s) => fmtComma(s.deductions?.lo, 1)), v1((s) => fmtComma(s.deductions?.lo, 1)));
    dRow("Other Deductions", v0((s) => fmtComma(s.deductions?.other, 1)), v1((s) => fmtComma(s.deductions?.other, 1)));
    dRow("Constant (mt)", constNumStr, constNumStr);
    dRow("TOTAL DEDUCTIBLES", v0((s) => fmtComma(s.deductions?.total, 1)), v1((s) => fmtComma(s.deductions?.total, 1)), "subtle");

    const cargoLabel = Number.isFinite(cargoDiff)
      ? cargoDiff >= 0 ? "CARGO LOADED" : "CARGO DISCHARGED"
      : "CARGO CHANGE";
    resultRows.push({ type: "row", label: "Initial Net Displacement", col1: v0((s) => `${fmtComma(s.netDisp, 1)} mt`), col2: "", tone: "none" });
    resultRows.push({ type: "row", label: `${endFullName} Net Displacement`, col1: v1((s) => `${fmtComma(s.netDisp, 1)} mt`), col2: "", tone: "none" });
    resultRows.push({
      type: "row",
      label: cargoLabel,
      col1: Number.isFinite(cargoDiff) ? `${fmtComma(Math.abs(cargoDiff), 2)} mt` : "-",
      col2: "",
      tone: "strong",
    });
    if (Number.isFinite(calc.targetCargo) && calc.targetCargo > 0) {
      resultRows.push({ type: "row", label: "Target / B/L Cargo", col1: `${fmtComma(calc.targetCargo, 0)} mt`, col2: "", tone: "none" });
      resultRows.push({
        type: "row",
        label: "Remaining to Load",
        col1: Number.isFinite(calc.remainingCargo) ? `${fmtComma(calc.remainingCargo, 1)} mt` : "-",
        col2: "",
        tone: "subtle",
      });
    }
  } else {
    const st = calc.stages[stageIdx];
    const vs = (fn: (s: SurveyStageCalc) => string) => (st.valid ? fn(st) : "-");
    const hogTag = st.valid && st.geom ? (Math.abs(st.geom.hogSag) < 0.0005 ? "EVEN" : st.geom.hogSag > 0 ? "SAG" : "HOG") : "-";
    const cBand = (label: string) => calcRows.push({ type: "band", label, col1: "", col2: "", tone: "none" });
    const cRow = (label: string, val: string, tone: PdfLedgerItem["tone"] = "none") =>
      calcRows.push({ type: "row", label, col1: val, col2: "", tone });

    cBand("DRAFTS AT PERPENDICULARS");
    cRow("Draft at FP", vs((s) => `${fmt(s.geom?.fwd, 3)} m`));
    cRow("Draft at MP", vs((s) => `${fmt(s.geom?.mid, 3)} m`));
    cRow("Draft at AP", vs((s) => `${fmt(s.geom?.aft, 3)} m`));
    cRow(`Hull Deflection (${hogTag})`, vs((s) => `${fmt(Math.abs(s.geom!.hogSag), 3)} m`));
    cBand("TRIM CORRECTIONS");
    cRow("Mean of Means", vs((s) => `${fmt(s.geom?.meanOfMeans, 4)} m`));
    cRow("Quarter Mean (MMM)", vs((s) => `${fmt(s.geom?.quarterMean, 4)} m`));
    cRow("Actual Trim", vs((s) => `${fmtSigned(s.geom?.trueTrim, 3)} m`));
    cRow("Displacement at Mean Draft", vs((s) => `${fmtComma(s.hydro?.disp, 1)} mt`));
    cRow("MTC at Mean Draft", vs((s) => `${fmtComma(s.hydro?.mtcMean, 1)} t-m/cm`));
    cRow("Diff of MTC (±0.50m)", vs((s) => `${fmt(s.hydro?.dmz, 1)} t-m/cm`));
    cRow("1st Trim Correction", vs((s) => `${fmtSigned(s.firstTrimCorr, 1)} mt`));
    cRow("2nd Trim Correction", vs((s) => `${fmtSigned(s.secondTrimCorr, 1)} mt`));
    cRow("Disp. Corrected for Trim", vs((s) => `${fmtComma(s.trimCorrDisp, 1)} mt`), "subtle");
    cBand("DENSITY CORRECTION");
    cRow("Density Correction", vs((s) => `${fmtSigned(s.densityCorr, 1)} mt`));
    cRow("Final Displacement", vs((s) => `${fmtComma(s.correctedDisp, 1)} mt`), "strong");

    const dRow = (label: string, val: string, tone: PdfLedgerItem["tone"] = "none") =>
      deductRows.push({ type: "row", label, col1: val, col2: "", tone });
    dRow("Lightship", Number.isFinite(lsNum) ? `${fmtComma(lsNum, 1)} mt` : "-");
    dRow("Deadweight", vs((s) => `${fmtComma(s.dwt, 1)} mt`));
    dRow("Ballast Water", vs((s) => `${fmtComma(s.deductions?.bw, 1)} mt`));
    dRow("Fresh Water", vs((s) => `${fmtComma(s.deductions?.fw, 1)} mt`));
    dRow("HSFO", vs((s) => `${fmtComma(s.deductions?.hsfo, 1)} mt`));
    dRow("VLSFO", vs((s) => `${fmtComma(s.deductions?.vlsfo, 1)} mt`));
    dRow("LSMGO", vs((s) => `${fmtComma(s.deductions?.lsmgo, 1)} mt`));
    dRow("Lubricating Oil", vs((s) => `${fmtComma(s.deductions?.lo, 1)} mt`));
    dRow("Other Deductions", vs((s) => `${fmtComma(s.deductions?.other, 1)} mt`));
    dRow("Constant", Number.isFinite(constNum) ? `${fmtComma(constNum, 1)} mt` : "-");
    dRow("TOTAL DEDUCTIBLES", vs((s) => `${fmtComma(s.deductions?.total, 1)} mt`), "subtle");

    resultRows.push({ type: "row", label: "Final Displacement", col1: vs((s) => `${fmtComma(s.correctedDisp, 1)} mt`), col2: "", tone: "none" });
    resultRows.push({ type: "row", label: "Total Deductibles", col1: vs((s) => `${fmtComma(s.deductions?.total, 1)} mt`), col2: "", tone: "none" });
    resultRows.push({ type: "row", label: "FINAL NET DISPLACEMENT", col1: vs((s) => `${fmtComma(s.netDisp, 1)} mt`), col2: "", tone: "strong" });
    if (st.valid && Number.isFinite(st.cargoOnBoard)) {
      resultRows.push({ type: "row", label: "Est. Cargo On Board", col1: `${fmtComma(st.cargoOnBoard, 1)} mt`, col2: "", tone: "subtle" });
    }
  }

  const enabledSigs = (state.signatures || [])
    .filter((s) => s.enabled)
    .map((s) => ({ label: s.label || "Signature", name: s.name || "", date: activeDateStr }));

  return {
    title: isCompare ? `DRAFT SURVEY REPORT — INITIAL VS ${endFullName.toUpperCase()}` : `DRAFT SURVEY REPORT — ${activeStageName.toUpperCase()}`,
    isCompare,
    endColLabel: endShortLabel,
    banner,
    infoStrip,
    observedRows,
    observedNote,
    calcRows,
    deductRows,
    resultRows,
    remark: state.sv_remark || "",
    signatures: enabledSigs,
    pageFooter: `Generated by Mariner's Draft & Trim • ${vesselName}`,
  };
}

export function buildSurveyPlainText(state: AppState, calc: SurveyAllCalc): string {
  const payload = buildSurveyPdfPayload(state, calc);
  const lines: string[] = [
    payload.title,
    "=".repeat(52),
    payload.banner.map((b) => `${b.label}: ${b.value}`).join(" | "),
    payload.infoStrip.map((i) => `${i.label}: ${i.value}`).join(" | "),
    "",
    "OBSERVED DRAFTS:",
    ...payload.observedRows.map((r) =>
      payload.isCompare
        ? `  ${r.station}: Init P ${r.initPort} / S ${r.initStbd} (M ${r.initMean}) | ${payload.endColLabel} P ${r.endPort} / S ${r.endStbd} (M ${r.endMean})`
        : `  ${r.station}: Port ${r.initPort} / Stbd ${r.initStbd} / Mean ${r.initMean}`
    ),
    "",
    "CALCULATION:",
    ...payload.calcRows.map((it) =>
      it.type === "band"
        ? `--- ${it.label} ---`
        : payload.isCompare
          ? `  ${it.label}: Init ${it.col1} | ${payload.endColLabel} ${it.col2}`
          : `  ${it.label}: ${it.col1}`
    ),
    "",
    "RESULTS:",
    ...payload.resultRows.map((it) => `  ${it.label}: ${it.col1}`),
  ];
  if (payload.remark.trim()) {
    lines.push("", `REMARKS: ${payload.remark.trim()}`);
  }
  return lines.join("\n");
}
