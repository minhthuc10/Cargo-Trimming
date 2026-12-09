import { fmt, fmtComma, fmtSigned, num, optNum } from "./format";
import { buildFullHydro, lookupDraftByDisp, lookupHydroFull } from "./hydrostatics";
import { makeDefaultLegRates, makeDefaultLoadablePorts } from "./presets";
import type { AppState, FullHydroCache, LoadablePort, SfUnit } from "./types";

export const FT3_LT_TO_M3_MT = 0.027869625;

export function convertSfToM3Mt(val: number, unit: SfUnit): number {
  if (!(val > 0)) return NaN;
  if (unit === "ft3lt") return val * FT3_LT_TO_M3_MT;
  if (unit === "dens") return 1.0 / val;
  return val;
}

export function convertM3MtToUnit(m3: number, unit: SfUnit): number {
  if (!(m3 > 0)) return NaN;
  if (unit === "ft3lt") return m3 / FT3_LT_TO_M3_MT;
  if (unit === "dens") return 1.0 / m3;
  return m3;
}

export interface RobSnapshot {
  hsfo: number;
  vlsfo: number;
  mgo: number;
  fw: number;
  bw: number;
  lo: number;
  other: number;
  total: number;
}

export interface PortResult {
  idx: number;
  p: LoadablePort;
  name: string;
  isStart?: boolean;
  distOut: number;
  distEca: number;
  legSpdOut: number;
  legSpdIn: number;
  dOut: number;
  dEca: number;
  pDays: number;
  legHsfo: number;
  legVlsfo: number;
  legMgo: number;
  legFwCons: number;
  legFwMade: number;
  legFwNet: number;
  legFwCapped: boolean;
  pHsfo: number;
  pVlsfo: number;
  pMgo: number;
  pFwCons: number;
  pFwMade: number;
  pFwNet: number;
  portFwCapped: boolean;
  bunkHsfo: number;
  bunkVlsfo: number;
  bunkMgo: number;
  supplyFw: number;
  arrRob: RobSnapshot;
  depRob: RobSnapshot;
  arrConst: number;
  depConst: number;
  arrLs: number;
  depLs: number;
  arrDens: number;
  depDens: number;
  arrDisp: number;
  depDisp: number;
  arrCoeff: number;
  arrOffset: number;
  depCoeff: number;
  depOffset: number;
  arrCargo: number;
  depCargo: number;
  estArrDraft: number;
  estDepDraft: number;
  dwaM: number;
  fwaM: number;
  dispMax: number;
  wLimit: number;
}

export interface LoadableConstraint {
  id: string;
  label: string;
  w: number;
  detail: string;
  clamped: boolean;
  isRobOverride?: boolean;
}

export interface LoadableHoldRow {
  idx: number;
  name: string;
  enabled: boolean;
  cap: number;
  rawSf: number;
  sfM3: number;
  maxMt: number;
  shareMt: number;
}

export interface LoadableResult {
  valid: boolean;
  error?: string;
  missingFwCap?: boolean;
  lightship: number;
  constant: number;
  keel: number;
  refDens: number;
  maxFwCap: number;
  hasFwCap: boolean;
  fwCappedCount: number;
  robOvCount: number;
  totDistOut: number;
  totDistEca: number;
  totDaysOut: number;
  totDaysEca: number;
  seaDays: number;
  totInportDays: number;
  totalDays: number;
  reserveDays: number;
  totHsfo: number;
  totVlsfo: number;
  totMgo: number;
  totFwCons: number;
  totFwMade: number;
  totFwNet: number;
  startRob: RobSnapshot;
  reqStartRob: { hsfo: number; vlsfo: number; mgo: number; fw: number };
  robWarnings: string[];
  robOverrideWarnings: string[];
  portResults: PortResult[];
  holdRows: LoadableHoldRow[];
  totalCapM3: number;
  wCubic: number;
  bsPct: number;
  constraints?: LoadableConstraint[];
  governing?: LoadableConstraint;
  marginRaw?: number;
  marginMt?: number;
  wLoadable?: number;
  totalFixedLoaded?: number;
  totalVoyCargo?: number;
  cubicFillPct?: number;
  anyClamped?: boolean;
  estDepDraft?: number;
  estArrDraft?: number;
}

export function computeLoadable(state: AppState, fullHydroOpt?: FullHydroCache | null): LoadableResult {
  const ld = state.loadable;
  const n = state.holdCount;
  const fh = fullHydroOpt !== undefined ? fullHydroOpt : buildFullHydro(state);

  const lightship = num(state.v_lightship);
  const constant = optNum(state.v_constant);
  const keel = optNum(state.v_keel);
  const refDens = num(state.v_refDens) > 0 ? num(state.v_refDens) : 1.025;
  const maxFwCap = num(state.v_maxFwCap);
  const hasFwCap = Number.isFinite(maxFwCap) && maxFwCap > 0;
  const reserveDays = Math.max(0, optNum(ld.reserveDays));

  const startRob: RobSnapshot = {
    hsfo: Math.max(0, optNum(ld.robHsfo)),
    vlsfo: Math.max(0, optNum(ld.robVlsfo)),
    mgo: Math.max(0, optNum(ld.robMgo)),
    fw: Math.max(0, optNum(ld.robFw)),
    bw: Math.max(0, optNum(ld.robBw)),
    lo: Math.max(0, optNum(ld.robLo)),
    other: Math.max(0, optNum(ld.robOther)),
    total: 0,
  };
  const startFwRaw = startRob.fw;
  let startFwCapped = false;
  if (hasFwCap && startRob.fw > maxFwCap) {
    startRob.fw = maxFwCap;
    startFwCapped = true;
  }
  startRob.total = startRob.hsfo + startRob.vlsfo + startRob.mgo + startRob.fw + startRob.bw + startRob.lo + startRob.other;

  const ports = Array.isArray(ld.ports) && ld.ports.length ? ld.ports : makeDefaultLoadablePorts();
  const cur = { ...startRob };
  const cumDelta = { hsfo: 0, vlsfo: 0, mgo: 0, fw: 0 };
  const minDelta = { hsfo: 0, vlsfo: 0, mgo: 0, fw: 0 };
  const trackMin = () => {
    (["hsfo", "vlsfo", "mgo", "fw"] as const).forEach((k) => {
      if (cumDelta[k] < minDelta[k]) minDelta[k] = cumDelta[k];
    });
  };

  let totDistOut = 0;
  let totDistEca = 0;
  let totDaysOut = 0;
  let totDaysEca = 0;
  let totInportDays = 0;
  let totHsfo = 0;
  let totVlsfo = 0;
  let totMgo = 0;
  let totFwCons = 0;
  let totFwMade = 0;
  let solvedCoeff = 0;
  let cargoOffset = 0;
  let totalFixedLoaded = 0;
  let lastLegRates = makeDefaultLegRates();
  let fwCappedCount = startFwCapped ? 1 : 0;
  let curConst = constant;
  let curLs = Number.isFinite(lightship) ? lightship : 0;
  let robOvCount = 0;
  const robWarnings: string[] = [];
  if (startFwCapped) {
    robWarnings.push(`Start Port: FW ROB (${fmt(startFwRaw, 1)} mt) exceeds Max FW Tank (${fmt(maxFwCap, 1)} m³) — capped to ${fmt(maxFwCap, 1)} mt`);
  }

  const portResults: PortResult[] = [];
  const getOv = (p: LoadablePort, key: string) =>
    p && p.robOv && String(p.robOv[key] ?? "").trim() !== "" ? String(p.robOv[key]).trim() : "";

  ports.forEach((p, idx) => {
    const pName = (p.name || `Port ${String.fromCharCode(65 + idx)}`).trim();
    if (p.robOv && typeof p.robOv === "object") {
      Object.keys(p.robOv).forEach((k) => {
        if (String(p.robOv[k] ?? "").trim() !== "") robOvCount++;
      });
    }
    const basePortDens = num(p.dens) > 0 ? num(p.dens) : refDens;

    if (idx === 0) {
      const ovConst = getOv(p, "dep_const");
      if (ovConst !== "" && Number.isFinite(num(ovConst))) curConst = num(ovConst);
      const ovLs = getOv(p, "dep_ls");
      if (ovLs !== "" && num(ovLs) > 0) curLs = num(ovLs);
      const ovDens = getOv(p, "dep_dens");
      const depDens = ovDens !== "" && num(ovDens) > 0 ? num(ovDens) : basePortDens;

      const depRob: RobSnapshot = {
        hsfo: cur.hsfo, vlsfo: cur.vlsfo, mgo: cur.mgo, fw: cur.fw,
        bw: cur.bw, lo: cur.lo, other: cur.other,
        total: cur.hsfo + cur.vlsfo + cur.mgo + cur.fw + cur.bw + cur.lo + cur.other,
      };
      const fixedCargo = Math.max(0, optNum(p.fixedCargo));
      if (p.role === "load") solvedCoeff = 1;
      else if (p.role === "load_fixed") {
        cargoOffset += fixedCargo;
        totalFixedLoaded += fixedCargo;
      }
      portResults.push({
        idx, p, name: pName, isStart: true,
        distOut: 0, distEca: 0, legSpdOut: num(p.spdOut), legSpdIn: num(p.spdIn),
        dOut: 0, dEca: 0, pDays: 0,
        legHsfo: 0, legVlsfo: 0, legMgo: 0, legFwCons: 0, legFwMade: 0, legFwNet: 0, legFwCapped: false,
        pHsfo: 0, pVlsfo: 0, pMgo: 0, pFwCons: 0, pFwMade: 0, pFwNet: 0, portFwCapped: startFwCapped,
        bunkHsfo: 0, bunkVlsfo: 0, bunkMgo: 0, supplyFw: 0,
        arrRob: depRob, depRob,
        arrConst: curConst, depConst: curConst,
        arrLs: curLs, depLs: curLs,
        arrDens: depDens, depDens,
        arrDisp: NaN, depDisp: NaN,
        arrCoeff: 0, arrOffset: 0, depCoeff: solvedCoeff, depOffset: cargoOffset,
        arrCargo: 0, depCargo: 0, estArrDraft: NaN, estDepDraft: NaN,
        dwaM: 0, fwaM: 0, dispMax: NaN, wLimit: NaN,
      });
      return;
    }

    const distOut = Math.max(0, optNum(p.distOut));
    const distEca = Math.max(0, optNum(p.distEca));
    const legSpdOut = num(p.spdOut);
    const legSpdIn = num(p.spdIn);
    const dOut = distOut > 0 && legSpdOut > 0 ? distOut / (24.0 * legSpdOut) : 0;
    const dEca = distEca > 0 && legSpdIn > 0 ? distEca / (24.0 * legSpdIn) : 0;

    const pr = p.rates || makeDefaultLegRates();
    if (distOut > 0 || distEca > 0 || idx === 1) lastLegRates = pr;
    const prOutHsfo = Math.max(0, optNum(pr.outHsfo));
    const prOutVlsfo = Math.max(0, optNum(pr.outVlsfo));
    const prOutMgo = Math.max(0, optNum(pr.outMgo));
    const prOutFw = Math.max(0, optNum(pr.outFw));
    const pmOutFw = Math.max(0, optNum(pr.madeOutFw));
    const prEcaHsfo = Math.max(0, optNum(pr.ecaHsfo));
    const prEcaVlsfo = Math.max(0, optNum(pr.ecaVlsfo));
    const prEcaMgo = Math.max(0, optNum(pr.ecaMgo));
    const prEcaFw = Math.max(0, optNum(pr.ecaFw));
    const pmEcaFw = Math.max(0, optNum(pr.madeEcaFw));
    const prPortHsfo = Math.max(0, optNum(pr.portHsfo));
    const prPortVlsfo = Math.max(0, optNum(pr.portVlsfo));
    const prPortMgo = Math.max(0, optNum(pr.portMgo));
    const prPortFw = Math.max(0, optNum(pr.portFw));
    const pmPortFw = Math.max(0, optNum(pr.madePortFw));

    const legHsfo = dOut * prOutHsfo + dEca * prEcaHsfo;
    const legVlsfo = dOut * prOutVlsfo + dEca * prEcaVlsfo;
    const legMgo = dOut * prOutMgo + dEca * prEcaMgo;
    const legFwCons = dOut * prOutFw + dEca * prEcaFw;
    const fwBeforeLeg = cur.fw;
    let legFwCapped = false;
    let fwLegTmp = cur.fw - dOut * prOutFw + dOut * pmOutFw;
    if (hasFwCap && fwLegTmp > maxFwCap + 1e-9) { fwLegTmp = maxFwCap; legFwCapped = true; }
    fwLegTmp = fwLegTmp - dEca * prEcaFw + dEca * pmEcaFw;
    if (hasFwCap && fwLegTmp > maxFwCap + 1e-9) { fwLegTmp = maxFwCap; legFwCapped = true; }
    const legFwMade = Math.max(0, fwLegTmp - fwBeforeLeg + legFwCons);
    const legFwNet = legFwCons - legFwMade;
    if (legFwCapped) fwCappedCount++;

    cur.hsfo -= legHsfo;
    cur.vlsfo -= legVlsfo;
    cur.mgo -= legMgo;
    cur.fw = fwLegTmp;
    cumDelta.hsfo -= legHsfo;
    cumDelta.vlsfo -= legVlsfo;
    cumDelta.mgo -= legMgo;
    cumDelta.fw -= legFwNet;
    trackMin();

    const ovArrHsfo = getOv(p, "arr_hsfo");
    if (ovArrHsfo !== "" && Number.isFinite(num(ovArrHsfo)) && num(ovArrHsfo) >= 0) cur.hsfo = num(ovArrHsfo);
    const ovArrVlsfo = getOv(p, "arr_vlsfo");
    if (ovArrVlsfo !== "" && Number.isFinite(num(ovArrVlsfo)) && num(ovArrVlsfo) >= 0) cur.vlsfo = num(ovArrVlsfo);
    const ovArrMgo = getOv(p, "arr_mgo");
    if (ovArrMgo !== "" && Number.isFinite(num(ovArrMgo)) && num(ovArrMgo) >= 0) cur.mgo = num(ovArrMgo);
    const ovArrFw = getOv(p, "arr_fw");
    if (ovArrFw !== "" && Number.isFinite(num(ovArrFw)) && num(ovArrFw) >= 0) {
      let fv = num(ovArrFw);
      if (hasFwCap && fv > maxFwCap + 1e-9) { fv = maxFwCap; legFwCapped = true; fwCappedCount++; }
      cur.fw = fv;
    }

    if (String(p.arrBw || "").trim() !== "" && num(p.arrBw) >= 0) cur.bw = num(p.arrBw);
    if (String(p.arrLo || "").trim() !== "" && num(p.arrLo) >= 0) cur.lo = num(p.arrLo);
    if (String(p.arrOther || "").trim() !== "" && num(p.arrOther) >= 0) cur.other = num(p.arrOther);

    const ovArrConst = getOv(p, "arr_const");
    if (ovArrConst !== "" && Number.isFinite(num(ovArrConst))) curConst = num(ovArrConst);
    const ovArrLs = getOv(p, "arr_ls");
    if (ovArrLs !== "" && num(ovArrLs) > 0) curLs = num(ovArrLs);
    const arrConst = curConst;
    const arrLs = curLs;
    const ovArrDens = getOv(p, "arr_dens");
    const arrDens = ovArrDens !== "" && num(ovArrDens) > 0 ? num(ovArrDens) : basePortDens;

    const arrRob: RobSnapshot = {
      hsfo: cur.hsfo, vlsfo: cur.vlsfo, mgo: cur.mgo, fw: cur.fw,
      bw: cur.bw, lo: cur.lo, other: cur.other,
      total: cur.hsfo + cur.vlsfo + cur.mgo + cur.fw + cur.bw + cur.lo + cur.other,
    };
    if (arrRob.hsfo < -0.05) robWarnings.push(`${pName} (Arr): HSFO deficit (${fmt(arrRob.hsfo, 1)} mt)`);
    if (arrRob.vlsfo < -0.05) robWarnings.push(`${pName} (Arr): VLSFO deficit (${fmt(arrRob.vlsfo, 1)} mt)`);
    if (arrRob.mgo < -0.05) robWarnings.push(`${pName} (Arr): LSMGO deficit (${fmt(arrRob.mgo, 1)} mt)`);
    if (arrRob.fw < -0.05) robWarnings.push(`${pName} (Arr): FW deficit (${fmt(arrRob.fw, 1)} mt)`);

    const arrCoeff = solvedCoeff;
    const arrOffset = cargoOffset;

    const pDays = Math.max(0, optNum(p.inportDays));
    const pHsfo = pDays * prPortHsfo;
    const pVlsfo = pDays * prPortVlsfo;
    const pMgo = pDays * prPortMgo;
    const pFwCons = pDays * prPortFw;
    const pFwMadeRaw = pDays * pmPortFw;
    const bunkHsfo = Math.max(0, optNum(p.bunkHsfo));
    const bunkVlsfo = Math.max(0, optNum(p.bunkVlsfo));
    const bunkMgo = Math.max(0, optNum(p.bunkMgo));
    const supplyFw = Math.max(0, optNum(p.supplyFw));

    const fwBeforePort = cur.fw;
    let portFwCapped = false;
    let fwMid = fwBeforePort - pFwCons + pFwMadeRaw;
    if (hasFwCap && fwMid > maxFwCap + 1e-9) { fwMid = maxFwCap; portFwCapped = true; }
    const pFwMade = Math.max(0, fwMid - fwBeforePort + pFwCons);
    const pFwNet = pFwCons - pFwMade;
    let fwEnd = fwMid + supplyFw;
    if (hasFwCap && fwEnd > maxFwCap + 1e-9) { fwEnd = maxFwCap; portFwCapped = true; }
    if (portFwCapped) fwCappedCount++;

    cur.hsfo = cur.hsfo - pHsfo + bunkHsfo;
    cur.vlsfo = cur.vlsfo - pVlsfo + bunkVlsfo;
    cur.mgo = cur.mgo - pMgo + bunkMgo;
    cur.fw = fwEnd;
    cumDelta.hsfo = cumDelta.hsfo - pHsfo + bunkHsfo;
    cumDelta.vlsfo = cumDelta.vlsfo - pVlsfo + bunkVlsfo;
    cumDelta.mgo = cumDelta.mgo - pMgo + bunkMgo;
    cumDelta.fw = cumDelta.fw - pFwNet + supplyFw;
    trackMin();

    const ovDepHsfo = getOv(p, "dep_hsfo");
    if (ovDepHsfo !== "" && Number.isFinite(num(ovDepHsfo)) && num(ovDepHsfo) >= 0) cur.hsfo = num(ovDepHsfo);
    const ovDepVlsfo = getOv(p, "dep_vlsfo");
    if (ovDepVlsfo !== "" && Number.isFinite(num(ovDepVlsfo)) && num(ovDepVlsfo) >= 0) cur.vlsfo = num(ovDepVlsfo);
    const ovDepMgo = getOv(p, "dep_mgo");
    if (ovDepMgo !== "" && Number.isFinite(num(ovDepMgo)) && num(ovDepMgo) >= 0) cur.mgo = num(ovDepMgo);
    const ovDepFw = getOv(p, "dep_fw");
    if (ovDepFw !== "" && Number.isFinite(num(ovDepFw)) && num(ovDepFw) >= 0) {
      let fv = num(ovDepFw);
      if (hasFwCap && fv > maxFwCap + 1e-9) { fv = maxFwCap; portFwCapped = true; fwCappedCount++; }
      cur.fw = fv;
    }

    if (String(p.depBw || "").trim() !== "" && num(p.depBw) >= 0) cur.bw = num(p.depBw);
    if (String(p.depLo || "").trim() !== "" && num(p.depLo) >= 0) cur.lo = num(p.depLo);
    if (String(p.depOther || "").trim() !== "" && num(p.depOther) >= 0) cur.other = num(p.depOther);

    const ovDepConst = getOv(p, "dep_const");
    if (ovDepConst !== "" && Number.isFinite(num(ovDepConst))) curConst = num(ovDepConst);
    const ovDepLs = getOv(p, "dep_ls");
    if (ovDepLs !== "" && num(ovDepLs) > 0) curLs = num(ovDepLs);
    const depConst = curConst;
    const depLs = curLs;
    const ovDepDens = getOv(p, "dep_dens");
    const depDens = ovDepDens !== "" && num(ovDepDens) > 0 ? num(ovDepDens) : arrDens;

    const depRob: RobSnapshot = {
      hsfo: cur.hsfo, vlsfo: cur.vlsfo, mgo: cur.mgo, fw: cur.fw,
      bw: cur.bw, lo: cur.lo, other: cur.other,
      total: cur.hsfo + cur.vlsfo + cur.mgo + cur.fw + cur.bw + cur.lo + cur.other,
    };
    if (depRob.hsfo < -0.05) robWarnings.push(`${pName} (Dep): HSFO deficit (${fmt(depRob.hsfo, 1)} mt)`);
    if (depRob.vlsfo < -0.05) robWarnings.push(`${pName} (Dep): VLSFO deficit (${fmt(depRob.vlsfo, 1)} mt)`);
    if (depRob.mgo < -0.05) robWarnings.push(`${pName} (Dep): LSMGO deficit (${fmt(depRob.mgo, 1)} mt)`);
    if (depRob.fw < -0.05) robWarnings.push(`${pName} (Dep): FW deficit (${fmt(depRob.fw, 1)} mt)`);

    const fixedCargo = Math.max(0, optNum(p.fixedCargo));
    if (p.role === "load") solvedCoeff = 1;
    else if (p.role === "load_fixed") {
      cargoOffset += fixedCargo;
      totalFixedLoaded += fixedCargo;
    } else if (p.role === "disch") {
      if (fixedCargo > 0) cargoOffset -= fixedCargo;
      else {
        solvedCoeff = 0;
        cargoOffset = 0;
      }
    }
    const depCoeff = solvedCoeff;
    const depOffset = cargoOffset;

    totDistOut += distOut;
    totDistEca += distEca;
    totDaysOut += dOut;
    totDaysEca += dEca;
    totInportDays += pDays;
    totHsfo += legHsfo + pHsfo;
    totVlsfo += legVlsfo + pVlsfo;
    totMgo += legMgo + pMgo;
    totFwCons += legFwCons + pFwCons;
    totFwMade += legFwMade + pFwMade;

    portResults.push({
      idx, p, name: pName,
      distOut, distEca, legSpdOut, legSpdIn,
      dOut, dEca, pDays,
      legHsfo, legVlsfo, legMgo, legFwCons, legFwMade, legFwNet, legFwCapped,
      pHsfo, pVlsfo, pMgo, pFwCons, pFwMade, pFwNet, portFwCapped,
      bunkHsfo, bunkVlsfo, bunkMgo, supplyFw,
      arrRob, depRob,
      arrConst, depConst, arrLs, depLs, arrDens, depDens,
      arrDisp: NaN, depDisp: NaN,
      arrCoeff, arrOffset, depCoeff, depOffset,
      arrCargo: 0, depCargo: 0, estArrDraft: NaN, estDepDraft: NaN,
      dwaM: 0, fwaM: 0, dispMax: NaN, wLimit: NaN,
    });
  });

  const seaDays = totDaysOut + totDaysEca;
  const totalDays = seaDays + totInportDays;
  const totFwNet = totFwCons - totFwMade;
  const useEcaRes = totDistOut <= 0 && totDistEca > 0;
  const rResHsfo = Math.max(0, optNum(useEcaRes ? lastLegRates.ecaHsfo : lastLegRates.outHsfo));
  const rResVlsfo = Math.max(0, optNum(useEcaRes ? lastLegRates.ecaVlsfo : lastLegRates.outVlsfo));
  const rResMgo = Math.max(0, optNum(useEcaRes ? lastLegRates.ecaMgo : lastLegRates.outMgo));
  const rResFw = Math.max(0, optNum(useEcaRes ? lastLegRates.ecaFw : lastLegRates.outFw));
  const mResFw = Math.max(0, optNum(useEcaRes ? lastLegRates.madeEcaFw : lastLegRates.madeOutFw));
  const fwReserve = reserveDays * Math.max(0, rResFw - mResFw);

  const simMinFw = (sFw: number) => {
    let fw = hasFwCap ? Math.min(sFw, maxFwCap) : sFw;
    let minFw = fw;
    for (let i = 1; i < ports.length; i++) {
      const p = ports[i];
      const dO = Math.max(0, optNum(p.distOut));
      const dE = Math.max(0, optNum(p.distEca));
      const sO = num(p.spdOut);
      const sI = num(p.spdIn);
      const dayO = dO > 0 && sO > 0 ? dO / (24.0 * sO) : 0;
      const dayE = dE > 0 && sI > 0 ? dE / (24.0 * sI) : 0;
      const pr = p.rates || makeDefaultLegRates();
      fw = fw - dayO * Math.max(0, optNum(pr.outFw)) + dayO * Math.max(0, optNum(pr.madeOutFw));
      if (hasFwCap && fw > maxFwCap) fw = maxFwCap;
      fw = fw - dayE * Math.max(0, optNum(pr.ecaFw)) + dayE * Math.max(0, optNum(pr.madeEcaFw));
      if (hasFwCap && fw > maxFwCap) fw = maxFwCap;
      if (fw < minFw) minFw = fw;
      const pD = Math.max(0, optNum(p.inportDays));
      fw = fw - pD * Math.max(0, optNum(pr.portFw)) + pD * Math.max(0, optNum(pr.madePortFw));
      if (hasFwCap && fw > maxFwCap) fw = maxFwCap;
      fw = fw + Math.max(0, optNum(p.supplyFw));
      if (hasFwCap && fw > maxFwCap) fw = maxFwCap;
      if (fw < minFw) minFw = fw;
    }
    return minFw;
  };

  let reqFw = Math.max(0, -minDelta.fw) + fwReserve;
  if (hasFwCap) {
    if (simMinFw(0) >= fwReserve) reqFw = 0;
    else if (simMinFw(maxFwCap) < fwReserve) reqFw = maxFwCap;
    else {
      let lo = 0;
      let hi = maxFwCap;
      for (let it = 0; it < 28; it++) {
        const mid = 0.5 * (lo + hi);
        if (simMinFw(mid) >= fwReserve) hi = mid;
        else lo = mid;
      }
      reqFw = hi;
    }
  }

  const reqStartRob = {
    hsfo: Math.max(0, -minDelta.hsfo) + reserveDays * rResHsfo,
    vlsfo: Math.max(0, -minDelta.vlsfo) + reserveDays * rResVlsfo,
    mgo: Math.max(0, -minDelta.mgo) + reserveDays * rResMgo,
    fw: reqFw,
  };

  const bsPct = Math.max(0, Math.min(50, optNum(ld.brokenStowPct)));
  const bsFactor = 1.0 - bsPct / 100.0;
  let totalCapM3 = 0;
  let wCubic = 0;
  let enabledHoldCount = 0;
  const holdRows: LoadableHoldRow[] = state.holds.map((h, idx) => {
    const enabled = !!ld.holdEnabled[idx];
    const cap = num(h.cap);
    const rawSf = ld.sfMode === "common" ? num(ld.commonSf) : num(ld.holdSf[idx]);
    const sfM3 = convertSfToM3Mt(rawSf, ld.sfUnit);
    const maxMt = enabled && cap > 0 && sfM3 > 0 ? (cap * bsFactor) / sfM3 : 0;
    if (enabled) {
      enabledHoldCount++;
      if (cap > 0) totalCapM3 += cap;
      wCubic += maxMt;
    }
    return { idx, name: h.name, enabled, cap, rawSf, sfM3, maxMt, shareMt: 0 };
  });

  const baseInfo: Omit<LoadableResult, "valid"> = {
    lightship, constant, keel, refDens, maxFwCap, hasFwCap, fwCappedCount, robOvCount,
    totDistOut, totDistEca, totDaysOut, totDaysEca, seaDays, totInportDays, totalDays, reserveDays,
    totHsfo, totVlsfo, totMgo, totFwCons, totFwMade, totFwNet,
    startRob, reqStartRob, robWarnings, robOverrideWarnings: [], portResults, holdRows, totalCapM3, wCubic, bsPct,
  };

  if (!hasFwCap) {
    return { ...baseInfo, valid: false, missingFwCap: true, error: "Enter Max FW Tank Capacity (> 0 m³ / mt) in Edit Vessel before calculating Loadable." };
  }
  if (!fh || fh.rows.length < 2 || !fh.rows.some((r) => Number.isFinite(r.disp) && r.disp > 0)) {
    return { ...baseInfo, valid: false, error: "Import or enter valid Hydrostatic Table with Displacement in Edit Vessel." };
  }
  if (!(lightship > 0)) {
    return { ...baseInfo, valid: false, error: "Enter valid Lightship Displacement (> 0 mt) in Edit Vessel." };
  }
  if (!ports.some((p) => p.role === "load")) {
    return { ...baseInfo, valid: false, error: "Set at least one port role to 'Load (Max)' to solve loadable cargo." };
  }

  const constraints: LoadableConstraint[] = [];
  for (const pr of portResults) {
    const p = pr.p;
    if (!p.draftEnabled) continue;
    const maxD = num(p.maxDraft);
    const sag = optNum(p.sag);
    if (!(maxD > 0)) return { ...baseInfo, valid: false, error: `Enter a valid Max Draft (> 0 m) for ${pr.name}.` };
    const effD = maxD - keel - sag;
    if (effD <= 0) return { ...baseInfo, valid: false, error: `Effective draft (Draft − Keel − Sag) must be > 0 for ${pr.name}.` };

    let checkCoeff: number;
    let checkOffset: number;
    let robUsed: number;
    let stageTag: "Arr" | "Dep";
    if (p.role === "load" || p.role === "load_fixed") {
      checkCoeff = pr.depCoeff; checkOffset = pr.depOffset; robUsed = pr.depRob.total; stageTag = "Dep";
    } else if (p.role === "disch") {
      checkCoeff = pr.arrCoeff; checkOffset = pr.arrOffset; robUsed = pr.arrRob.total; stageTag = "Arr";
    } else {
      checkCoeff = pr.arrCoeff; checkOffset = pr.arrOffset;
      if (pr.depRob.total >= pr.arrRob.total) { robUsed = pr.depRob.total; stageTag = "Dep"; }
      else { robUsed = pr.arrRob.total; stageTag = "Arr"; }
    }

    const dens = stageTag === "Dep" ? pr.depDens : pr.arrDens;
    const stageLs = stageTag === "Dep" ? pr.depLs : pr.arrLs;
    const stageConst = stageTag === "Dep" ? pr.depConst : pr.arrConst;

    const h = lookupHydroFull(fh, effD)!;
    const vesselFwaM = num(state.v_fwa) > 0 ? num(state.v_fwa) / 1000.0 : NaN;
    let dispMax: number;
    let dwaM = 0;
    let fwaM = 0;
    if (p.dwaMode === "seall") {
      dispMax = h.disp;
      fwaM = Number.isFinite(vesselFwaM) ? vesselFwaM : h.tpc > 0 ? dispMax / (4000.0 * h.tpc) : 0;
      if (fwaM > 0 && dens < refDens && refDens > 1.0) {
        dwaM = fwaM * ((refDens - dens) / (refDens - 1.0));
      }
    } else {
      dispMax = h.disp * (dens / refDens);
    }
    pr.dispMax = dispMax;
    pr.dwaM = dwaM;
    pr.fwaM = fwaM;

    if (checkCoeff === 1) {
      const wLim = dispMax - stageLs - stageConst - robUsed - checkOffset;
      pr.wLimit = wLim;
      const modeTag = p.dwaMode === "seall" ? `Sea LL ${fmt(maxD, 2)}m` : `${stageTag} ${fmt(maxD, 2)}m`;
      const det =
        p.dwaMode === "seall"
          ? `Disp ${fmtComma(dispMax, 1)} mt @ ${fmt(refDens, 3)} • DWA +${fmt(dwaM * 1000, 0)}mm → Max Sail ${fmt(maxD + dwaM, 2)}m • ${stageTag} ROB ${fmtComma(robUsed, 1)} mt`
          : `Disp ${fmtComma(dispMax, 1)} mt @ ρ ${fmt(dens, 4)} • ${stageTag} ROB ${fmtComma(robUsed, 1)} mt${checkOffset !== 0 ? ` • Cargo offset ${fmtSigned(checkOffset, 0)} mt` : ""}`;
      constraints.push({ id: `port_${pr.idx}`, label: `${pr.name} (${modeTag})`, w: wLim, detail: det, clamped: !!h.clamped });
    }
  }

  if (ld.cubicEnabled) {
    if (enabledHoldCount === 0) return { ...baseInfo, valid: false, error: "Enable at least 1 cargo hold in Cubic Capacity (or disable Cubic check)." };
    if (!(wCubic > 0)) return { ...baseInfo, valid: false, error: "Enter valid Hold Capacity (m³) in Edit Vessel and Stowage Factor (> 0) for enabled holds." };
    const avgSf = totalCapM3 > 0 ? (totalCapM3 * bsFactor) / wCubic : NaN;
    const wCubicForSolved = wCubic - totalFixedLoaded;
    constraints.push({
      id: "cubic",
      label: `Hold Cubic Capacity (${enabledHoldCount}/${n} holds)`,
      w: wCubicForSolved,
      detail: `Total ${fmtComma(totalCapM3, 0)} m³ • Eff. SF ${fmt(avgSf, 3)} m³/mt${bsPct > 0 ? ` • Loss ${fmt(bsPct, 1)}%` : ""}${totalFixedLoaded > 0 ? ` • Less fixed ${fmtComma(totalFixedLoaded, 0)} mt` : ""}`,
      clamped: false,
    });
  }

  const robTargetOverrides: LoadableConstraint[] = [];
  for (const pr of portResults) {
    const p = pr.p;
    const sag = optNum(p.sag);
    const stages: ("arr" | "dep")[] = pr.idx === 0 ? ["dep"] : ["arr", "dep"];
    for (const st of stages) {
      const coeff = st === "dep" ? pr.depCoeff : pr.arrCoeff;
      if (coeff !== 1) continue;
      const offset = st === "dep" ? pr.depOffset : pr.arrOffset;
      const robTot = st === "dep" ? pr.depRob.total : pr.arrRob.total;
      const stLs = st === "dep" ? pr.depLs : pr.arrLs;
      const stConst = st === "dep" ? pr.depConst : pr.arrConst;
      const stDens = st === "dep" ? pr.depDens : pr.arrDens;
      const stLbl = st === "dep" ? "Dep" : "Arr";

      const ovDispStr = getOv(p, `${st}_disp`);
      const ovDraftStr = getOv(p, `${st}_draft`);
      const ovCargoStr = getOv(p, `${st}_cargo`);
      if (ovDispStr !== "" && num(ovDispStr) > 0) {
        const dispVal = num(ovDispStr);
        robTargetOverrides.push({
          id: `robov_disp_${pr.idx}_${st}`,
          label: `${pr.name} ${stLbl} Disp Edit (${fmtComma(dispVal, 1)} mt)`,
          w: dispVal - stLs - stConst - robTot - offset,
          detail: `Back-calc from Disp ${fmtComma(dispVal, 1)} − LS ${fmtComma(stLs, 0)} − Const ${fmtComma(stConst, 0)} − ROB ${fmtComma(robTot, 1)} mt`,
          clamped: false,
          isRobOverride: true,
        });
      } else if (ovDraftStr !== "" && num(ovDraftStr) > 0) {
        const draftVal = num(ovDraftStr);
        const effD = draftVal - keel - sag;
        if (effD > 0) {
          const h = lookupHydroFull(fh, effD)!;
          const dispFromD = h.disp * (stDens / refDens);
          robTargetOverrides.push({
            id: `robov_draft_${pr.idx}_${st}`,
            label: `${pr.name} ${stLbl} Draft Edit (${fmt(draftVal, 2)} m)`,
            w: dispFromD - stLs - stConst - robTot - offset,
            detail: `Back-calc from Draft ${fmt(draftVal, 2)}m @ ρ ${fmt(stDens, 4)} → Disp ${fmtComma(dispFromD, 1)} − LS ${fmtComma(stLs, 0)} − Const ${fmtComma(stConst, 0)} − ROB ${fmtComma(robTot, 1)} mt`,
            clamped: !!h.clamped,
            isRobOverride: true,
          });
        }
      } else if (ovCargoStr !== "" && Number.isFinite(num(ovCargoStr)) && num(ovCargoStr) >= 0) {
        const cargoVal = num(ovCargoStr);
        robTargetOverrides.push({
          id: `robov_cargo_${pr.idx}_${st}`,
          label: `${pr.name} ${stLbl} Cargo Edit (${fmtComma(cargoVal, 1)} mt)`,
          w: cargoVal - offset,
          detail: `Direct Cargo ROB edit in ROB table (${fmtComma(cargoVal, 1)} mt)`,
          clamped: false,
          isRobOverride: true,
        });
      }
    }
  }

  if (!constraints.length && !robTargetOverrides.length) {
    return { ...baseInfo, valid: false, error: "Enable at least one Port Draft Limit or Hold Cubic Capacity." };
  }

  let governing: LoadableConstraint;
  const robOverrideWarnings: string[] = [];
  if (robTargetOverrides.length > 0) {
    governing = robTargetOverrides[0];
    robTargetOverrides.forEach((c) => { if (c.w < governing.w) governing = c; });
    constraints.unshift(...robTargetOverrides);
  } else {
    governing = constraints[0];
    constraints.forEach((c) => { if (c.w < governing.w) governing = c; });
  }

  const marginRaw = Math.max(0, optNum(ld.marginVal));
  const marginMt = ld.marginMode === "pct" ? (Math.max(0, governing.w) * marginRaw) / 100.0 : marginRaw;
  const wLoadable = Math.max(0, governing.w - marginMt);
  const totalVoyCargo = wLoadable + totalFixedLoaded;

  if (robTargetOverrides.length > 0) {
    constraints.forEach((c) => {
      if (!c.isRobOverride && wLoadable > c.w + 0.5) {
        robOverrideWarnings.push(`Back-calculated Loadable (${fmtComma(wLoadable, 1)} mt) exceeds ${c.label} (${fmtComma(c.w, 1)} mt).`);
      }
    });
  }

  const cubicFillPct = ld.cubicEnabled && wCubic > 0 ? (totalVoyCargo / wCubic) * 100.0 : NaN;
  if (wCubic > 0) {
    const ratio = Math.min(1.0, totalVoyCargo / wCubic);
    holdRows.forEach((hr) => { hr.shareMt = hr.enabled ? hr.maxMt * ratio : 0; });
  }

  let anyClamped = constraints.some((c) => c.clamped);
  portResults.forEach((pr) => {
    const p = pr.p;
    const sag = optNum(p.sag);
    pr.arrCargo = Math.max(0, pr.arrCoeff * wLoadable + pr.arrOffset);
    pr.depCargo = Math.max(0, pr.depCoeff * wLoadable + pr.depOffset);

    let arrDisp = pr.arrLs + pr.arrConst + pr.arrRob.total + pr.arrCargo;
    if (pr.arrCoeff === 0 && pr.idx > 0) {
      const ovADisp = getOv(p, "arr_disp");
      const ovADraft = getOv(p, "arr_draft");
      if (ovADisp !== "" && num(ovADisp) > 0) arrDisp = num(ovADisp);
      else if (ovADraft !== "" && num(ovADraft) > 0 && num(ovADraft) - keel - sag > 0) {
        arrDisp = lookupHydroFull(fh, num(ovADraft) - keel - sag)!.disp * (pr.arrDens / refDens);
      }
    }

    let depDisp = pr.depLs + pr.depConst + pr.depRob.total + pr.depCargo;
    if (pr.depCoeff === 0) {
      const ovDDisp = getOv(p, "dep_disp");
      const ovDDraft = getOv(p, "dep_draft");
      if (ovDDisp !== "" && num(ovDDisp) > 0) depDisp = num(ovDDisp);
      else if (ovDDraft !== "" && num(ovDDraft) > 0 && num(ovDDraft) - keel - sag > 0) {
        depDisp = lookupHydroFull(fh, num(ovDDraft) - keel - sag)!.disp * (pr.depDens / refDens);
      }
    }

    pr.arrDisp = arrDisp;
    pr.depDisp = depDisp;
    const aLu = lookupDraftByDisp(fh, arrDisp * (refDens / pr.arrDens));
    const dLu = lookupDraftByDisp(fh, depDisp * (refDens / pr.depDens));
    pr.estArrDraft = aLu ? aLu.draft + keel : NaN;
    pr.estDepDraft = dLu ? dLu.draft + keel : NaN;
    if ((aLu && aLu.clamped) || (dLu && dLu.clamped)) anyClamped = true;
  });

  const firstLoadPort = portResults.find((pr) => pr.p.role === "load") || portResults[0];
  const lastDischPort = portResults.slice().reverse().find((pr) => pr.p.role === "disch") || portResults[portResults.length - 1];

  return {
    ...baseInfo,
    valid: true,
    robOverrideWarnings,
    constraints,
    governing,
    marginRaw,
    marginMt,
    wLoadable,
    totalFixedLoaded,
    totalVoyCargo,
    cubicFillPct,
    anyClamped,
    estDepDraft: firstLoadPort ? firstLoadPort.estDepDraft : NaN,
    estArrDraft: lastDischPort ? lastDischPort.estArrDraft : NaN,
  };
}

export function buildLoadablePlainText(state: AppState, res: LoadableResult): string {
  const lines = [
    `${state.v_name || "Vessel"} — VOYAGE LOADABLE CALCULATION`,
    "=".repeat(52),
    res.valid
      ? `Max Loadable Cargo: ${fmtComma(res.wLoadable, 1)} mt (Governing: ${res.governing?.label || "—"})`
      : `Status: ${res.error || "Incomplete"}`,
    `Voyage Distance: Out ${fmtComma(res.totDistOut, 0)} nm + ECA ${fmtComma(res.totDistEca, 0)} nm | Sea ${fmt(res.seaDays, 1)} d + Port ${fmt(res.totInportDays, 1)} d`,
    `Consumption: HSFO ${fmt(res.totHsfo, 1)} | VLSFO ${fmt(res.totVlsfo, 1)} | MGO ${fmt(res.totMgo, 1)} | FW Net ${fmt(res.totFwNet, 1)} mt`,
    "",
    "PORTS:",
    ...res.portResults.map(
      (pr) =>
        `  ${pr.name} [${pr.p.role}]: Arr ROB ${fmtComma(pr.arrRob.total, 1)} mt (Draft ${fmt(pr.estArrDraft, 2)}m) → Dep ROB ${fmtComma(pr.depRob.total, 1)} mt (Draft ${fmt(pr.estDepDraft, 2)}m)`
    ),
  ];
  if (res.constraints && res.constraints.length) {
    lines.push("", "CONSTRAINTS:", ...res.constraints.map((c) => `  • ${c.label}: ${fmtComma(c.w, 1)} mt (${c.detail})`));
  }
  return lines.join("\n");
}
