import { calcQM, dirSign, fmt, fmtComma, fmtSigned, fmtTrim, num } from "./format";
import { buildTrimmingTable, lcfMidshipAftPos, lookupTrimTable, resolveHoldLcgMidship } from "./hydrostatics";
import type {
  AppState,
  FullHydroCache,
  HoldItem,
  SurveyAllCalc,
  TrimDir,
  TrimTableCache,
  TrimTableLookup,
} from "./types";

export interface PouringStage {
  step: number;
  label: string;
  holdIdx: number | null;
  holdName: string | null;
  weightMt: number;
  pouredMap: Record<number, number>;
  tableDA: number | null;
  tableDF: number | null;
  unitW?: number;
  stepDA: number;
  stepDM: number;
  stepDF: number;
  da: number;
  dm: number;
  df: number;
  qm: number;
  trim: number;
  flag: string;
  clamped: boolean;
}

export interface ThreeHoldDetail {
  name: string;
  w: number;
  pct: number;
  dA: number;
  dM: number;
  dF: number;
  dT: number;
}

export interface MaxDraftCalc {
  valid: boolean;
  error?: string;
  estW?: number;
  maxDm?: number;
  deltaDm?: number;
  trimEffectM?: number;
  sinkM?: number;
  initQm?: number;
  midQm?: number;
  targetQm?: number;
  targetDa?: number;
  targetDf?: number;
  def0?: number;
  tpc?: number;
  effTpc?: number;
  lcfMid?: number;
  mtc?: number;
  densInfo?: { dockDens: number; refDens: number; ratio: number; source: string };
  clamped?: boolean;
}

export interface TrimmingAllocationItem {
  holdIdx: number;
  name: string;
  lcg: string;
  weightMt: number;
  pct: number;
  dA: number;
  dM: number;
  dF: number;
  dT: number;
}

export interface TrimmingResult {
  valid: boolean;
  error?: string;
  mode: 2 | 3;
  validSel: number[];
  seq: number[];
  initQm: number;
  initTrimM: number;
  reqTrimM: number;
  lu: TrimTableLookup | null;
  maxCalc: MaxDraftCalc | null;
  densInfo: { dockDens: number; refDens: number; ratio: number; source: string };
  W: number;
  wMaxRefined: number;
  isCappedToBl: boolean;
  shortOfBlMt: number;
  solverConverged: boolean;
  constraintNote: string;
  weightsByIdx: Record<number, number>;
  allocations: TrimmingAllocationItem[];
  stages: PouringStage[];
  finalStage: PouringStage | null;
  warnings: string[];
  reportText: string;
}

export function syncSeqWithSel(sel: number[], seq: number[]): number[] {
  const valid = seq.filter((idx) => sel.includes(idx));
  for (const idx of sel) {
    if (!valid.includes(idx)) valid.push(idx);
  }
  return valid;
}

export function resolveRequiredTrim(valStr: string, dir: TrimDir): number {
  if (dir === "EVEN") return 0;
  const v = num(valStr);
  if (!Number.isFinite(v)) return NaN;
  return v < 0 ? v : v * dirSign(dir);
}

export function getTrimDockDensity(
  state: AppState,
  calc: SurveyAllCalc | null
): { dockDens: number; refDens: number; ratio: number; source: string } {
  const refDens = num(state.v_refDens) > 0 ? num(state.v_refDens) : 1.025;
  const tryOrder: number[] = [];
  if (calc && Number.isInteger(calc.activeStageForTrim)) tryOrder.push(calc.activeStageForTrim);
  [2, 1, 0].forEach((i) => {
    if (!tryOrder.includes(i)) tryOrder.push(i);
  });
  const stageNames = ["Initial", "Intermediate", "Final"];
  if (calc && Array.isArray(calc.stages)) {
    for (const idx of tryOrder) {
      const st = calc.stages[idx];
      if (st && st.valid && st.dockDens && st.dockDens > 0) {
        return { dockDens: st.dockDens, refDens, ratio: st.dockDens / refDens, source: `${stageNames[idx]} Survey` };
      }
    }
  }
  for (const idx of tryOrder) {
    const sv = state.surveys[idx];
    const d = sv ? num(sv.dens) : NaN;
    if (d > 0) {
      return { dockDens: d, refDens, ratio: d / refDens, source: `${stageNames[idx]} Survey` };
    }
  }
  return { dockDens: refDens, refDens, ratio: 1.0, source: "Table Default" };
}

export function simulatePouringSequence(
  fullHydro: FullHydroCache | null,
  trimTable: TrimTableCache | null,
  holds: HoldItem[],
  da0: number,
  dm0: number,
  df0: number,
  orderedSteps: { holdIdx: number; name: string; weightMt: number }[],
  densRatio = 1.0
): PouringStage[] {
  const effFactor = Number.isFinite(densRatio) && densRatio > 0 ? 1.0 / densRatio : 1.0;
  let curDa = da0;
  let curDm = dm0;
  let curDf = df0;
  const stages: PouringStage[] = [
    {
      step: 0,
      label: "Initial",
      holdIdx: null,
      holdName: null,
      weightMt: 0,
      pouredMap: {},
      tableDA: null,
      tableDF: null,
      stepDA: 0,
      stepDM: 0,
      stepDF: 0,
      da: curDa,
      dm: curDm,
      df: curDf,
      qm: calcQM(curDa, curDm, curDf),
      trim: curDa - curDf,
      flag: curDa - curDf < -0.005 ? "By Head" : "",
      clamped: false,
    },
  ];

  const pouredSoFar: Record<number, number> = {};
  orderedSteps.forEach((st, idx) => {
    const curQm = calcQM(curDa, curDm, curDf);
    let lu = lookupTrimTable(fullHydro, trimTable, holds, curQm);
    if (lu && lu.holds[st.holdIdx]) {
      const h0 = lu.holds[st.holdIdx];
      const estDM = ((st.weightMt / lu.unitW) * (h0.dA + h0.dF) * effFactor) / 2.0;
      lu = lookupTrimTable(fullHydro, trimTable, holds, curQm + estDM / 2.0) || lu;
    }
    const hCell = lu && lu.holds[st.holdIdx] ? lu.holds[st.holdIdx] : { dA: 0, dF: 0 };
    const unitW = lu ? lu.unitW : 100;
    const stepDA = (st.weightMt / unitW) * hCell.dA * effFactor;
    const stepDF = (st.weightMt / unitW) * hCell.dF * effFactor;
    const stepDM = (stepDA + stepDF) / 2.0;

    curDa += stepDA;
    curDm += stepDM;
    curDf += stepDF;
    pouredSoFar[st.holdIdx] = (pouredSoFar[st.holdIdx] || 0) + st.weightMt;
    const newTrim = curDa - curDf;

    let flag = "";
    if (newTrim < -0.005) flag = "⚠ Trims By Head at this step";
    else if (newTrim > 3.0) flag = "⚠ Excessive Stern Trim (> 3.0 m)";

    stages.push({
      step: idx + 1,
      label: `Step ${idx + 1}: ${st.name}`,
      holdIdx: st.holdIdx,
      holdName: st.name,
      weightMt: st.weightMt,
      pouredMap: { ...pouredSoFar },
      tableDA: hCell.dA,
      tableDF: hCell.dF,
      unitW,
      stepDA,
      stepDM,
      stepDF,
      da: curDa,
      dm: curDm,
      df: curDf,
      qm: calcQM(curDa, curDm, curDf),
      trim: newTrim,
      flag,
      clamped: !!(lu && lu.clamped),
    });
  });

  return stages;
}

export function computeMaxCargoByMidDraft(
  state: AppState,
  fullHydro: FullHydroCache | null,
  trimTable: TrimTableCache | null,
  da0: number,
  dm0: number,
  df0: number,
  reqTrimM: number,
  maxDm: number,
  densInfo: { dockDens: number; refDens: number; ratio: number; source: string }
): MaxDraftCalc {
  if (!(maxDm > 0)) return { valid: false, error: "Enter a valid Max MID Draft (m)." };
  const deltaDm = maxDm - dm0;
  if (deltaDm <= 1e-6) {
    return {
      valid: false,
      error: `Current MID draft (${fmt(dm0, 2)} m) already meets or exceeds Max MID Draft (${fmt(maxDm, 2)} m).`,
    };
  }
  const initQm = calcQM(da0, dm0, df0);
  const initTrimM = da0 - df0;
  const deltaTrimM = reqTrimM - initTrimM;
  const def0 = dm0 - (da0 + df0) / 2.0;
  const targetDa = maxDm - def0 + reqTrimM / 2.0;
  const targetDf = maxDm - def0 - reqTrimM / 2.0;
  const targetQm = calcQM(targetDa, maxDm, targetDf);
  const lbp = num(state.s_lbp) > 0 ? num(state.s_lbp) : 220.0;

  let midQm = (initQm + targetQm) / 2.0;
  let luMid = lookupTrimTable(fullHydro, trimTable, state.holds, midQm);
  if (!luMid) return { valid: false, error: "Import or enter valid Hydrostatic Data in Edit Vessel." };

  let estW = 0;
  let sinkM = 0;
  let trimEffectM = 0;
  let effTpc = 0;
  let lcfMid = 0;
  for (let k = 0; k < 3; k++) {
    luMid = lookupTrimTable(fullHydro, trimTable, state.holds, midQm) || luMid;
    lcfMid = lcfMidshipAftPos(luMid.lcf, lbp);
    const xLcfAp = Math.max(0.1 * lbp, Math.min(0.9 * lbp, lbp / 2.0 - lcfMid));
    const effLcfMid = lbp / 2.0 - xLcfAp;
    trimEffectM = deltaTrimM * (effLcfMid / lbp);
    sinkM = deltaDm + trimEffectM;
    if (sinkM <= 1e-6) {
      return { valid: false, error: "Required trim change alone exceeds Max MID Draft (available sinkage ≤ 0)." };
    }
    effTpc = luMid.tpc * densInfo.ratio;
    estW = sinkM * 100.0 * effTpc;
    midQm = initQm + deltaDm / 2.0;
  }

  const luEnd = lookupTrimTable(fullHydro, trimTable, state.holds, targetQm);
  const clamped = !!(luMid.clamped || (luEnd && luEnd.clamped));
  return {
    valid: true,
    estW,
    maxDm,
    deltaDm,
    trimEffectM,
    sinkM,
    initQm,
    midQm,
    targetQm,
    targetDa,
    targetDf,
    def0,
    tpc: luMid.tpc,
    effTpc,
    lcfMid,
    mtc: luMid.mtc,
    densInfo,
    clamped,
  };
}

function allocateThreeHolds(
  state: AppState,
  W: number,
  validSel: number[],
  selHolds: HoldItem[],
  solveLu: TrimTableLookup,
  reqDeltaTrimM: number,
  densRatio = 1.0
):
  | { error: string }
  | { weights: number[]; weightsByIdx: Record<number, number>; details: ThreeHoldDetail[]; constraintNote: string } {
  const effFactor = Number.isFinite(densRatio) && densRatio > 0 ? 1.0 / densRatio : 1.0;
  const unitW = solveLu.unitW;
  const aPerMt = validSel.map((idx) => (solveLu.holds[idx].dA / unitW) * effFactor);
  const fPerMt = validSel.map((idx) => (solveLu.holds[idx].dF / unitW) * effFactor);
  const tPerMt = [0, 1, 2].map((s) => aPerMt[s] - fPerMt[s]);

  const weights = [0, 0, 0];
  let constraintNote = "";
  if (state.h3_constraint === "FIXED") {
    const fSlot = Number(state.h3_fixedSlot);
    const wFixed = num(state.h3_fixedW);
    if (!Number.isFinite(wFixed)) return { error: "Enter a valid Fixed Tonnage." };
    const others = [0, 1, 2].filter((s) => s !== fSlot);
    const sA = others[0];
    const sB = others[1];
    const denom = tPerMt[sA] - tPerMt[sB];
    if (Math.abs(denom) < 1e-10) return { error: `Identical ΔTrim for ${selHolds[sA].name} & ${selHolds[sB].name}.` };
    const remW = W - wFixed;
    const remTrim = reqDeltaTrimM - wFixed * tPerMt[fSlot];
    const wA = (remTrim - remW * tPerMt[sB]) / denom;
    weights[fSlot] = wFixed;
    weights[sA] = wA;
    weights[sB] = remW - wA;
    constraintNote = `Fixed ${selHolds[fSlot].name} = ${fmt(wFixed, 1)} MT`;
  } else if (state.h3_constraint === "RATIO") {
    const [pA, pB] = state.h3_ratioPair.split("-").map(Number);
    const rA = num(state.h3_ratioA);
    const rB = num(state.h3_ratioB);
    if (!Number.isFinite(rA) || !Number.isFinite(rB) || rA + rB <= 0 || rA < 0 || rB < 0) {
      return { error: "Enter valid positive ratio values." };
    }
    const sC = [0, 1, 2].find((s) => s !== pA && s !== pB)!;
    const alpha = rA / (rA + rB);
    const tAB = alpha * tPerMt[pA] + (1 - alpha) * tPerMt[pB];
    const denom = tAB - tPerMt[sC];
    if (Math.abs(denom) < 1e-10) return { error: "Combined ratio ΔTrim matches remaining hold." };
    const wAB = (reqDeltaTrimM - W * tPerMt[sC]) / denom;
    weights[pA] = alpha * wAB;
    weights[pB] = (1 - alpha) * wAB;
    weights[sC] = W - wAB;
    constraintNote = `Ratio ${selHolds[pA].name}:${selHolds[pB].name} = ${fmt(rA, 0)}:${fmt(rB, 0)}`;
  } else {
    const wMid = W / 3.0;
    const denom = tPerMt[0] - tPerMt[2];
    if (Math.abs(denom) < 1e-10) return { error: `Identical ΔTrim for ${selHolds[0].name} & ${selHolds[2].name}.` };
    const remW = W - wMid;
    const remTrim = reqDeltaTrimM - wMid * tPerMt[1];
    weights[1] = wMid;
    weights[0] = (remTrim - remW * tPerMt[2]) / denom;
    weights[2] = remW - weights[0];
    constraintNote = `Mid ${selHolds[1].name} = W/3 (${fmt(wMid, 1)} MT)`;
  }

  const weightsByIdx: Record<number, number> = {};
  const details: ThreeHoldDetail[] = [0, 1, 2].map((s) => {
    const w = weights[s];
    weightsByIdx[validSel[s]] = w;
    const dA = w * aPerMt[s];
    const dF = w * fPerMt[s];
    return { name: selHolds[s].name, w, pct: (w / W) * 100, dA, dM: (dA + dF) / 2, dF, dT: dA - dF };
  });
  return { weights, weightsByIdx, details, constraintNote };
}

function solveTwoHoldMaxDraft(
  fullHydro: FullHydroCache | null,
  trimTable: TrimTableCache | null,
  holds: HoldItem[],
  da0: number,
  dm0: number,
  df0: number,
  maxDm: number,
  reqTrimM: number,
  seq: number[],
  initWByIdx: Record<number, number>,
  densRatio: number
) {
  const hA = seq[0];
  const hB = seq[1];
  let wA = initWByIdx[hA];
  let wB = initWByIdx[hB];
  const evalPair = (a: number, b: number) => {
    const st = simulatePouringSequence(
      fullHydro,
      trimTable,
      holds,
      da0,
      dm0,
      df0,
      [
        { holdIdx: hA, name: "", weightMt: a },
        { holdIdx: hB, name: "", weightMt: b },
      ],
      densRatio
    );
    const fin = st[st.length - 1];
    return { f1: fin.dm - maxDm, f2: fin.trim - reqTrimM, fin };
  };

  let converged = false;
  for (let iter = 0; iter < 10; iter++) {
    const r0 = evalPair(wA, wB);
    if (Math.abs(r0.f1) < 5e-4 && Math.abs(r0.f2) < 5e-4) {
      converged = true;
      break;
    }
    const err0 = Math.hypot(r0.f1, r0.f2);
    const eps = Math.max(1.0, (Math.abs(wA) + Math.abs(wB)) * 1e-4);
    const ra = evalPair(wA + eps, wB);
    const rb = evalPair(wA, wB + eps);
    const j11 = (ra.f1 - r0.f1) / eps;
    const j12 = (rb.f1 - r0.f1) / eps;
    const j21 = (ra.f2 - r0.f2) / eps;
    const j22 = (rb.f2 - r0.f2) / eps;
    const det = j11 * j22 - j12 * j21;
    if (!Number.isFinite(det) || Math.abs(det) < 1e-18) break;
    const dwA = -(j22 * r0.f1 - j12 * r0.f2) / det;
    const dwB = -(-j21 * r0.f1 + j11 * r0.f2) / det;
    let moved = false;
    for (const alpha of [1.0, 0.5, 0.25, 0.1]) {
      const na = wA + alpha * dwA;
      const nb = wB + alpha * dwB;
      const rn = evalPair(na, nb);
      if (Math.hypot(rn.f1, rn.f2) < err0) {
        wA = na;
        wB = nb;
        moved = true;
        break;
      }
    }
    if (!moved) break;
  }

  const rf = evalPair(wA, wB);
  if (!converged && Number.isFinite(wA) && Number.isFinite(wB) && wA + wB > 0 && Math.abs(rf.f1) < 0.005 && Math.abs(rf.f2) < 0.005) {
    converged = true;
  }
  if (converged && Number.isFinite(wA) && Number.isFinite(wB) && wA + wB > 0) {
    return { converged: true, wByIdx: { [hA]: wA, [hB]: wB } as Record<number, number>, W: wA + wB };
  }
  return { converged: false, wByIdx: initWByIdx, W: initWByIdx[hA] + initWByIdx[hB] };
}

function solveThreeHoldMaxDraft(
  state: AppState,
  fullHydro: FullHydroCache | null,
  trimTable: TrimTableCache | null,
  da0: number,
  dm0: number,
  df0: number,
  maxDm: number,
  reqTrimM: number,
  validSel: number[],
  selHolds: HoldItem[],
  seq: number[],
  solveLu: TrimTableLookup,
  initW: number,
  initDeltaTrimM: number,
  densRatio: number
) {
  let w = initW;
  let dt = initDeltaTrimM;
  const evalPair = (wCand: number, dtCand: number) => {
    const alloc = allocateThreeHolds(state, wCand, validSel, selHolds, solveLu, dtCand, densRatio);
    if ("error" in alloc) return null;
    const steps = seq.map((hIdx) => ({ holdIdx: hIdx, name: "", weightMt: alloc.weightsByIdx[hIdx] }));
    const st = simulatePouringSequence(fullHydro, trimTable, state.holds, da0, dm0, df0, steps, densRatio);
    const fin = st[st.length - 1];
    return { f1: fin.dm - maxDm, f2: fin.trim - reqTrimM, fin, alloc };
  };

  let converged = false;
  for (let iter = 0; iter < 10; iter++) {
    const r0 = evalPair(w, dt);
    if (!r0) break;
    if (Math.abs(r0.f1) < 5e-4 && Math.abs(r0.f2) < 5e-4) {
      converged = true;
      break;
    }
    const err0 = Math.hypot(r0.f1, r0.f2);
    const epsW = Math.max(1.0, Math.abs(w) * 1e-4);
    const epsT = 0.005;
    const rw = evalPair(w + epsW, dt);
    const rt = evalPair(w, dt + epsT);
    if (!rw || !rt) break;
    const j11 = (rw.f1 - r0.f1) / epsW;
    const j12 = (rt.f1 - r0.f1) / epsT;
    const j21 = (rw.f2 - r0.f2) / epsW;
    const j22 = (rt.f2 - r0.f2) / epsT;
    const det = j11 * j22 - j12 * j21;
    if (!Number.isFinite(det) || Math.abs(det) < 1e-18) break;
    const dw = -(j22 * r0.f1 - j12 * r0.f2) / det;
    const ddt = -(-j21 * r0.f1 + j11 * r0.f2) / det;
    let moved = false;
    for (const alpha of [1.0, 0.5, 0.25, 0.1]) {
      const nw = w + alpha * dw;
      const ndt = dt + alpha * ddt;
      if (!(nw > 0)) continue;
      const rn = evalPair(nw, ndt);
      if (rn && Math.hypot(rn.f1, rn.f2) < err0) {
        w = nw;
        dt = ndt;
        moved = true;
        break;
      }
    }
    if (!moved) break;
  }

  const rf = evalPair(w, dt);
  if (!converged && rf && Number.isFinite(w) && w > 0 && Math.abs(rf.f1) < 0.005 && Math.abs(rf.f2) < 0.005) {
    converged = true;
  }
  if (converged && rf && Number.isFinite(w) && w > 0) {
    return { converged: true, W: w, alloc: rf.alloc };
  }
  const fb = allocateThreeHolds(state, initW, validSel, selHolds, solveLu, initDeltaTrimM, densRatio);
  return { converged: false, W: initW, alloc: fb };
}

export function computeTrimming(
  state: AppState,
  surveyCalc: SurveyAllCalc,
  hydroOpt?: { fullHydro: FullHydroCache | null; trimTable: TrimTableCache | null }
): TrimmingResult {
  const { fullHydro, trimTable } = hydroOpt || buildTrimmingTable(state);
  const mode = state.trimMode;
  const n = state.holdCount;
  const rawSel = mode === 2 ? state.sel2 : state.sel3;
  const rawSeq = mode === 2 ? state.seq2 : state.seq3;
  const validSel = rawSel.filter((i) => i >= 0 && i < n).sort((a, b) => a - b);
  const seq = syncSeqWithSel(validSel, rawSeq);

  const da0 = num(state.tr_da);
  const dm0 = num(state.tr_dm);
  const df0 = num(state.tr_df);
  const reqTrimM = resolveRequiredTrim(state.tr_reqTrim, state.tr_reqDir);
  const initQm = calcQM(da0, dm0, df0);
  const initTrimM = Number.isFinite(da0) && Number.isFinite(df0) ? da0 - df0 : NaN;
  const lu = Number.isFinite(initQm) ? lookupTrimTable(fullHydro, trimTable, state.holds, initQm) : null;
  const isMaxDraft = state.cargoSource === "maxdraft";
  const densInfo = getTrimDockDensity(state, surveyCalc);
  const maxDmVal = num(state.tr_maxDm);

  const maxCalc =
    isMaxDraft && Number.isFinite(da0) && Number.isFinite(dm0) && Number.isFinite(df0) && Number.isFinite(reqTrimM) && lu
      ? computeMaxCargoByMidDraft(state, fullHydro, trimTable, da0, dm0, df0, reqTrimM, maxDmVal, densInfo)
      : null;

  const fail = (error: string): TrimmingResult => ({
    valid: false,
    error,
    mode,
    validSel,
    seq,
    initQm,
    initTrimM,
    reqTrimM,
    lu,
    maxCalc,
    densInfo,
    W: NaN,
    wMaxRefined: NaN,
    isCappedToBl: false,
    shortOfBlMt: 0,
    solverConverged: false,
    constraintNote: "",
    weightsByIdx: {},
    allocations: [],
    stages: [],
    finalStage: null,
    warnings: [],
    reportText: "",
  });

  if (validSel.length !== mode) return fail(`Select exactly ${mode} holds (${validSel.length}/${mode} selected).`);
  if (!Number.isFinite(da0) || !Number.isFinite(dm0) || !Number.isFinite(df0)) {
    return fail("Enter Initial AFT, MID, and FWD drafts.");
  }
  if (!lu) return fail("Import or enter valid Hydrostatic Data in Edit Vessel.");
  if (!Number.isFinite(reqTrimM)) return fail("Enter a valid Required Trim.");
  if (isMaxDraft && (!maxCalc || !maxCalc.valid)) {
    return fail(maxCalc?.error || "Enter a valid Max MID Draft (m).");
  }

  let W =
    state.cargoSource === "auto"
      ? surveyCalc.remainingCargo
      : isMaxDraft
        ? maxCalc!.estW!
        : num(state.tr_manualW);

  if (!(W > 0)) {
    return fail(
      state.cargoSource === "auto"
        ? "Auto Remaining Cargo W <= 0 (check Target Cargo & Survey, or switch to Manual)."
        : "Cargo to load W must be > 0 MT."
    );
  }

  const densRatio = isMaxDraft ? densInfo.ratio : 1.0;
  const estSinkM = isMaxDraft ? maxCalc!.deltaDm! : W / (lu.tpc * 100.0);
  const midQm = initQm + estSinkM / 2.0;
  const solveLu = lookupTrimTable(fullHydro, trimTable, state.holds, midQm) || lu;
  const reqDeltaTrimM = reqTrimM - initTrimM;
  const reqDeltaTrimCm = reqDeltaTrimM * 100.0;

  let weightsByIdx: Record<number, number> = {};
  let allocations: TrimmingAllocationItem[] = [];
  let constraintNote = "";
  let isCappedToBl = false;
  let wMaxRefined = isMaxDraft ? maxCalc!.estW! : NaN;
  let solverConverged = true;
  let shortOfBlMt = 0;
  const warnings: string[] = [];

  if (mode === 2) {
    const idx1 = validSel[0];
    const idx2 = validSel[1];
    const h1 = state.holds[idx1];
    const h2 = state.holds[idx2];
    const lbpNow = num(state.s_lbp) > 0 ? num(state.s_lbp) : 220.0;
    const holdLcgsMid = resolveHoldLcgMidship(state.holds, lbpNow);
    const lcg1 = holdLcgsMid[idx1];
    const lcg2 = holdLcgsMid[idx2];
    if (!Number.isFinite(lcg1) || !Number.isFinite(lcg2)) return fail("Invalid Hold LCG in Edit Vessel.");
    if (Math.abs(lcg1 - lcg2) < 1e-6) return fail("Selected holds cannot have identical LCG.");

    const mtc = solveLu.mtc * densRatio;
    const lcf = lcfMidshipAftPos(solveLu.lcf, lbpNow);
    const solve2Linear = (wTot: number) => {
      const trimMomentTm = reqDeltaTrimCm * mtc;
      const reqArmAft = trimMomentTm / wTot;
      const reqLcg = lcf + reqArmAft;
      const w1 = (wTot * (reqLcg - lcg2)) / (lcg1 - lcg2);
      const w2 = wTot - w1;
      return { w1, w2 };
    };

    let sol2 = solve2Linear(W);
    if (isMaxDraft) {
      const refined = solveTwoHoldMaxDraft(
        fullHydro,
        trimTable,
        state.holds,
        da0,
        dm0,
        df0,
        maxCalc!.maxDm!,
        reqTrimM,
        seq,
        { [idx1]: sol2.w1, [idx2]: sol2.w2 },
        densRatio
      );
      wMaxRefined = refined.W;
      solverConverged = refined.converged;

      const hasBlRem = Number.isFinite(surveyCalc.remainingCargo) && surveyCalc.remainingCargo > 0;
      if (hasBlRem && wMaxRefined > surveyCalc.remainingCargo + 0.5) {
        if (state.tr_maxCap === "bl") {
          isCappedToBl = true;
          W = surveyCalc.remainingCargo;
          sol2 = solve2Linear(W);
          weightsByIdx = { [idx1]: sol2.w1, [idx2]: sol2.w2 };
        } else {
          W = wMaxRefined;
          weightsByIdx = refined.wByIdx;
        }
      } else {
        if (hasBlRem && wMaxRefined < surveyCalc.remainingCargo - 0.5) {
          shortOfBlMt = surveyCalc.remainingCargo - wMaxRefined;
        }
        W = wMaxRefined;
        weightsByIdx = refined.wByIdx;
      }
    } else {
      weightsByIdx = { [idx1]: sol2.w1, [idx2]: sol2.w2 };
    }

    const effFactor = densRatio > 0 ? 1.0 / densRatio : 1.0;
    allocations = [idx1, idx2].map((idx) => {
      const h = state.holds[idx];
      const w = weightsByIdx[idx];
      const hc = solveLu.holds[idx];
      const dA = (w / solveLu.unitW) * hc.dA * effFactor;
      const dF = (w / solveLu.unitW) * hc.dF * effFactor;
      return {
        holdIdx: idx,
        name: h.name,
        lcg: h.lcg,
        weightMt: w,
        pct: (w / W) * 100,
        dA,
        dM: (dA + dF) / 2,
        dF,
        dT: dA - dF,
      };
    });

    if (weightsByIdx[idx1] < -0.5 || weightsByIdx[idx2] < -0.5) {
      warnings.push(`Infeasible 2-Hold split (${h1.name}: ${fmtComma(weightsByIdx[idx1], 1)} mt, ${h2.name}: ${fmtComma(weightsByIdx[idx2], 1)} mt) — select holds straddling required LCG or adjust target trim.`);
    }
  } else {
    const selHolds = validSel.map((i) => state.holds[i]);
    let alloc = allocateThreeHolds(state, W, validSel, selHolds, solveLu, reqDeltaTrimM, densRatio);
    if ("error" in alloc) return fail(alloc.error);

    if (isMaxDraft) {
      const refined = solveThreeHoldMaxDraft(
        state,
        fullHydro,
        trimTable,
        da0,
        dm0,
        df0,
        maxCalc!.maxDm!,
        reqTrimM,
        validSel,
        selHolds,
        seq,
        solveLu,
        W,
        reqDeltaTrimM,
        densRatio
      );
      wMaxRefined = refined.W;
      solverConverged = refined.converged;
      const hasBlRem = Number.isFinite(surveyCalc.remainingCargo) && surveyCalc.remainingCargo > 0;
      if (hasBlRem && wMaxRefined > surveyCalc.remainingCargo + 0.5 && state.tr_maxCap === "bl") {
        isCappedToBl = true;
        W = surveyCalc.remainingCargo;
        alloc = allocateThreeHolds(state, W, validSel, selHolds, solveLu, reqDeltaTrimM, densRatio);
        if ("error" in alloc) return fail(alloc.error);
      } else {
        if (hasBlRem && wMaxRefined < surveyCalc.remainingCargo - 0.5) {
          shortOfBlMt = surveyCalc.remainingCargo - wMaxRefined;
        }
        W = wMaxRefined;
        if ("error" in refined.alloc) return fail(refined.alloc.error);
        alloc = refined.alloc;
      }
    }

    weightsByIdx = alloc.weightsByIdx;
    constraintNote = alloc.constraintNote;
    allocations = validSel.map((idx, s) => ({
      holdIdx: idx,
      name: state.holds[idx].name,
      lcg: state.holds[idx].lcg,
      weightMt: alloc.details[s].w,
      pct: alloc.details[s].pct,
      dA: alloc.details[s].dA,
      dM: alloc.details[s].dM,
      dF: alloc.details[s].dF,
      dT: alloc.details[s].dT,
    }));

    if (allocations.some((a) => a.weightMt < -0.5)) {
      warnings.push("Negative tonnage in 3-Hold allocation — adjust constraint or choose different holds.");
    }
  }

  const orderedSteps = seq.map((idx) => ({
    holdIdx: idx,
    name: state.holds[idx].name,
    weightMt: weightsByIdx[idx] ?? 0,
  }));
  const stages = simulatePouringSequence(fullHydro, trimTable, state.holds, da0, dm0, df0, orderedSteps, densRatio);
  const finalStage = stages[stages.length - 1] || null;

  if (solveLu.clamped) {
    warnings.push("Hydrostatic lookup clamped to table boundary.");
  }

  const reportLines = [
    `${state.v_name || "Vessel"} — ${mode}-HOLD CARGO TRIMMING PLAN`,
    "=".repeat(48),
    `Initial Drafts: A ${fmt(da0, 2)} m | M ${fmt(dm0, 2)} m | F ${fmt(df0, 2)} m (Trim ${fmtTrim(initTrimM)})`,
    `Target Trim: ${fmtTrim(reqTrimM)} | Cargo to Load: ${fmtComma(W, 1)} mt`,
    ...(constraintNote ? [`Constraint: ${constraintNote}`] : []),
    "",
    "ALLOCATION:",
    ...allocations.map((a) => `  ${a.name} (LCG ${a.lcg}m): ${fmtComma(a.weightMt, 1)} mt (${fmt(a.pct, 1)}%)`),
    "",
    "POURING SEQUENCE:",
    ...stages.map((s) =>
      `  ${s.label}: A ${fmt(s.da, 2)} | M ${fmt(s.dm, 2)} | F ${fmt(s.df, 2)} | Trim ${fmtSigned(s.trim, 2)}m${s.flag ? ` [${s.flag}]` : ""}`
    ),
  ];

  return {
    valid: true,
    mode,
    validSel,
    seq,
    initQm,
    initTrimM,
    reqTrimM,
    lu,
    maxCalc,
    densInfo,
    W,
    wMaxRefined,
    isCappedToBl,
    shortOfBlMt,
    solverConverged,
    constraintNote,
    weightsByIdx,
    allocations,
    stages,
    finalStage,
    warnings,
    reportText: reportLines.join("\n"),
  };
}
