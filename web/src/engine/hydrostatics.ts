import { num } from "./format";
import type {
  AppState,
  CleanHydroRow,
  FullHydroCache,
  HoldDelta,
  HoldItem,
  HydroLookupResult,
  TrimTableCache,
  TrimTableLookup,
} from "./types";

export function lerp(a: number, b: number, f: number): number {
  return a + (b - a) * f;
}

// Unified Midship coordinate system: Aft = +, Forward = -
// If an AP value (|lcf| >= 0.25*LBP) is encountered, converts automatically via LBP/2 - lcf.
export function lcfMidshipAftPos(lcf: number, lbp: number): number {
  if (!Number.isFinite(lcf)) return NaN;
  if (Math.abs(lcf) >= lbp * 0.25) return lbp / 2.0 - lcf;
  return lcf;
}

export function lcfFromAp(lcf: number, lbp: number): number {
  const mid = lcfMidshipAftPos(lcf, lbp);
  return Number.isFinite(mid) ? lbp / 2.0 - mid : NaN;
}

export function resolveHoldLcgMidship(holds: HoldItem[], lbp: number): number[] {
  const vals = holds.map((h) => num(h.lcg));
  const allPos = vals.every((v) => Number.isFinite(v) && v >= 0);
  if (allPos && vals[0] > vals[vals.length - 1]) {
    return vals.map((v) => lbp / 2.0 - v);
  }
  if (vals[0] > vals[vals.length - 1]) {
    return vals.map((v) => (Number.isFinite(v) ? -v : NaN));
  }
  return vals;
}

export function computeHoldDeltas(
  hydro: Pick<CleanHydroRow, "tpc" | "mtc" | "lcf">,
  lbp: number,
  unitW: number,
  holds: HoldItem[]
): HoldDelta[] {
  const sinkM = unitW / (hydro.tpc * 100.0);
  const lcfMid = lcfMidshipAftPos(hydro.lcf, lbp);
  const xLcfAp = Math.max(0.1 * lbp, Math.min(0.9 * lbp, lbp / 2.0 - lcfMid));
  const rA = xLcfAp / lbp;
  const rF = 1.0 - rA;
  const holdLcgsMid = resolveHoldLcgMidship(holds, lbp);

  return holds.map((_, idx) => {
    const lcgMid = holdLcgsMid[idx];
    if (!Number.isFinite(lcgMid)) return { dA: NaN, dF: NaN, dTrim: NaN };
    const armAft = lcgMid - lcfMid;
    const dTrimM = (unitW * armAft) / (hydro.mtc * 100.0);
    const dA = sinkM + dTrimM * rA;
    const dF = sinkM - dTrimM * rF;
    return { dA, dF, dTrim: dA - dF };
  });
}

export function buildFullHydro(state: Pick<AppState, "hydrostatics">): FullHydroCache | null {
  const cleanRows: CleanHydroRow[] = state.hydrostatics
    .map((r) => ({
      draft: num(r.draft),
      disp: num(r.disp),
      tpc: num(r.tpc),
      mtc: num(r.mtc),
      lcf: num(r.lcf),
    }))
    .filter((r) => Number.isFinite(r.draft) && r.tpc > 0 && r.mtc > 0 && Number.isFinite(r.lcf))
    .sort((a, b) => a.draft - b.draft);

  if (!cleanRows.length) return null;
  return {
    rows: cleanRows,
    minDraft: cleanRows[0].draft,
    maxDraft: cleanRows[cleanRows.length - 1].draft,
  };
}

export function lookupHydroFull(
  fullHydro: FullHydroCache | null,
  targetDraft: number
): HydroLookupResult | null {
  if (!fullHydro || !fullHydro.rows.length || !Number.isFinite(targetDraft)) return null;
  const rows = fullHydro.rows;
  const n = rows.length;
  if (n === 1 || targetDraft <= rows[0].draft) {
    return { ...rows[0], clamped: targetDraft < rows[0].draft };
  }
  if (targetDraft >= rows[n - 1].draft) {
    return { ...rows[n - 1], clamped: targetDraft > rows[n - 1].draft };
  }
  let lo = 0;
  let hi = n - 1;
  while (lo + 1 < hi) {
    const mid = (lo + hi) >> 1;
    if (rows[mid].draft <= targetDraft) lo = mid;
    else hi = mid;
  }
  const r0 = rows[lo];
  const r1 = rows[hi];
  const span = r1.draft - r0.draft;
  const f = span > 1e-9 ? (targetDraft - r0.draft) / span : 0;
  const disp = Number.isFinite(r0.disp) && Number.isFinite(r1.disp) ? lerp(r0.disp, r1.disp, f) : NaN;
  return {
    draft: targetDraft,
    disp,
    tpc: lerp(r0.tpc, r1.tpc, f),
    mtc: lerp(r0.mtc, r1.mtc, f),
    lcf: lerp(r0.lcf, r1.lcf, f),
    clamped: false,
  };
}

export function buildTrimmingTable(
  state: Pick<AppState, "s_lbp" | "s_tableUnit" | "hydrostatics" | "holds">
): { fullHydro: FullHydroCache | null; trimTable: TrimTableCache | null } {
  const lbp = num(state.s_lbp) > 0 ? num(state.s_lbp) : 220.0;
  const unitW = num(state.s_tableUnit) > 0 ? num(state.s_tableUnit) : 100.0;
  const fullHydro = buildFullHydro(state);
  if (!fullHydro) return { fullHydro: null, trimTable: null };

  const minD = fullHydro.minDraft;
  const maxD = fullHydro.maxDraft;
  const stepDrafts: number[] = [];
  const addDraft = (d: number) => {
    if (!stepDrafts.some((x) => Math.abs(x - d) < 1e-4)) stepDrafts.push(d);
  };

  addDraft(minD);
  const firstWhole = Math.ceil(minD - 1e-6);
  const lastWhole = Math.floor(maxD + 1e-6);
  for (let d = firstWhole; d <= lastWhole; d += 1) {
    if (d >= minD - 1e-6 && d <= maxD + 1e-6) addDraft(d);
  }
  addDraft(maxD);
  stepDrafts.sort((a, b) => a - b);

  const rows = stepDrafts.map((d) => {
    const hydro = lookupHydroFull(fullHydro, d)!;
    return {
      draft: d,
      disp: hydro.disp,
      tpc: hydro.tpc,
      mtc: hydro.mtc,
      lcf: hydro.lcf,
      holds: computeHoldDeltas(hydro, lbp, unitW, state.holds),
    };
  });

  return {
    fullHydro,
    trimTable: { lbp, unitW, rows, minDraft: rows[0].draft, maxDraft: rows[rows.length - 1].draft },
  };
}

export function lookupTrimTable(
  fullHydro: FullHydroCache | null,
  trimTable: TrimTableCache | null,
  holds: HoldItem[],
  targetDraft: number
): TrimTableLookup | null {
  if (!trimTable || !trimTable.rows.length || !Number.isFinite(targetDraft)) return null;
  const rows = trimTable.rows;
  let i0 = 0;
  let i1 = 0;
  let f = 0;
  let clamped = false;
  if (rows.length === 1 || targetDraft <= rows[0].draft) {
    i0 = 0;
    i1 = 0;
    f = 0;
    clamped = targetDraft < rows[0].draft;
  } else if (targetDraft >= rows[rows.length - 1].draft) {
    i0 = rows.length - 1;
    i1 = i0;
    f = 0;
    clamped = targetDraft > rows[i0].draft;
  } else {
    for (let i = 0; i < rows.length - 1; i++) {
      if (targetDraft >= rows[i].draft && targetDraft <= rows[i + 1].draft) {
        i0 = i;
        i1 = i + 1;
        const span = rows[i1].draft - rows[i0].draft;
        f = span > 1e-9 ? (targetDraft - rows[i0].draft) / span : 0;
        break;
      }
    }
  }

  const hydro = lookupHydroFull(fullHydro, targetDraft);
  const r0 = rows[i0];
  const r1 = rows[i1];
  const disp = hydro
    ? hydro.disp
    : Number.isFinite(r0.disp) && Number.isFinite(r1.disp)
      ? lerp(r0.disp, r1.disp, f)
      : NaN;
  const holdDeltas = holds.map((_, idx) => {
    const h0 = r0.holds[idx] || { dA: 0, dF: 0, dTrim: 0 };
    const h1 = r1.holds[idx] || { dA: 0, dF: 0, dTrim: 0 };
    const dA = lerp(h0.dA, h1.dA, f);
    const dF = lerp(h0.dF, h1.dF, f);
    return { dA, dF, dTrim: dA - dF };
  });

  return {
    qmDraft: targetDraft,
    unitW: trimTable.unitW,
    disp,
    tpc: hydro ? hydro.tpc : lerp(r0.tpc, r1.tpc, f),
    mtc: hydro ? hydro.mtc : lerp(r0.mtc, r1.mtc, f),
    lcf: hydro ? hydro.lcf : lerp(r0.lcf, r1.lcf, f),
    holds: holdDeltas,
    clamped: clamped || !!(hydro && hydro.clamped),
  };
}

export function lookupDraftByDisp(
  fullHydro: FullHydroCache | null,
  targetDispTable: number
): { draft: number; clamped: boolean } | null {
  if (!fullHydro || !fullHydro.rows.length || !Number.isFinite(targetDispTable)) return null;
  const rows = fullHydro.rows.filter((r) => Number.isFinite(r.disp) && r.disp > 0);
  if (!rows.length) return null;
  if (rows.length === 1 || targetDispTable <= rows[0].disp) {
    return { draft: rows[0].draft, clamped: targetDispTable < rows[0].disp };
  }
  const last = rows[rows.length - 1];
  if (targetDispTable >= last.disp) {
    return { draft: last.draft, clamped: targetDispTable > last.disp };
  }
  let lo = 0;
  let hi = rows.length - 1;
  while (lo + 1 < hi) {
    const mid = (lo + hi) >> 1;
    if (rows[mid].disp <= targetDispTable) lo = mid;
    else hi = mid;
  }
  const r0 = rows[lo];
  const r1 = rows[hi];
  const span = r1.disp - r0.disp;
  const f = span > 1e-9 ? (targetDispTable - r0.disp) / span : 0;
  return { draft: lerp(r0.draft, r1.draft, f), clamped: false };
}
