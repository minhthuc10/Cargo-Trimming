#![allow(clippy::too_many_arguments)]

use crate::hydro::{
    lcf_midship_aft_pos, lookup_trim_table, resolve_hold_lcg_midship, HydroTable, TrimLookupResult,
};
use crate::pouring::{eval_cumulative_draft_state, simulate_pouring_sequence};
use crate::types::{
    calc_qm, CargoSource, HoldAllocationResult, MaxDraftCapMode, PouringStepInput,
    ThreeHoldConstraint, TrimDirection, TrimmingRequest, TrimmingResult, VesselParticulars,
};
use std::collections::HashMap;

pub fn resolve_required_trim(val: f64, dir: TrimDirection) -> f64 {
    if dir == TrimDirection::Even {
        return 0.0;
    }
    if !val.is_finite() {
        return f64::NAN;
    }
    if val < 0.0 {
        val
    } else {
        match dir {
            TrimDirection::Stern => val,
            TrimDirection::Head => -val,
            TrimDirection::Even => 0.0,
        }
    }
}

fn err_trim(req: &TrimmingRequest, ref_dens: f64, msg: String) -> TrimmingResult {
    TrimmingResult {
        valid: false,
        error: Some(msg),
        mode: req.mode,
        total_cargo_mt: 0.0,
        max_draft_refined_w: None,
        is_capped_to_bl: false,
        exceeds_bl_by_mt: None,
        short_of_bl_mt: None,
        solver_converged: false,
        init_qm: calc_qm(req.initial_aft, req.initial_mid, req.initial_fwd),
        mid_qm: 0.0,
        req_trim_m: 0.0,
        init_trim_m: req.initial_aft - req.initial_fwd,
        req_delta_trim_m: 0.0,
        mtc_eff: 0.0,
        tpc_eff: 0.0,
        lcf_mid: 0.0,
        req_lcg_mid: None,
        trim_moment_tm: None,
        constraint_note: String::new(),
        dock_dens: req.dock_dens.unwrap_or(ref_dens),
        ref_dens,
        dock_dens_source: req.dock_dens_source.clone(),
        allocations: Vec::new(),
        pouring_stages: Vec::new(),
        warnings: Vec::new(),
        info_notes: Vec::new(),
        any_clamped: false,
    }
}

struct MaxDraftEstimate {
    est_w: f64,
    max_dm: f64,
    delta_dm: f64,
    clamped: bool,
}

fn compute_max_cargo_by_mid_draft(
    vessel: &VesselParticulars,
    table: &HydroTable,
    da0: f64,
    dm0: f64,
    df0: f64,
    req_trim_m: f64,
    max_dm: f64,
    dens_ratio: f64,
) -> Result<MaxDraftEstimate, String> {
    if !(max_dm.is_finite() && max_dm > 0.0) {
        return Err("Enter a valid Max MID Draft (m).".to_string());
    }
    let delta_dm = max_dm - dm0;
    if delta_dm <= 1e-6 {
        return Err(format!(
            "Current MID draft ({dm0:.2} m) already meets or exceeds Max MID Draft ({max_dm:.2} m)."
        ));
    }
    let init_qm = calc_qm(da0, dm0, df0);
    let init_trim_m = da0 - df0;
    let delta_trim_m = req_trim_m - init_trim_m;
    let def0 = dm0 - (da0 + df0) / 2.0;
    let target_da = max_dm - def0 + req_trim_m / 2.0;
    let target_df = max_dm - def0 - req_trim_m / 2.0;
    let target_qm = calc_qm(target_da, max_dm, target_df);
    let lbp = if vessel.lbp > 0.0 { vessel.lbp } else { 220.0 };
    let keel = vessel.keel_thickness.max(0.0);

    let mid_qm = init_qm + delta_dm / 2.0;
    let Some(lu_mid) = lookup_trim_table(
        table,
        lbp,
        vessel.table_unit_mt,
        &vessel.holds,
        vessel.lcf_keep_ap,
        (mid_qm - keel).max(0.01),
    ) else {
        return Err("Import or enter valid Hydrostatic Data in Edit Vessel.".to_string());
    };

    let lcf_mid = lcf_midship_aft_pos(lu_mid.lcf, lbp);
    let x_lcf_ap = (lbp / 2.0 - lcf_mid).clamp(0.1 * lbp, 0.9 * lbp);
    let eff_lcf_mid = lbp / 2.0 - x_lcf_ap;
    let trim_effect_m = delta_trim_m * (eff_lcf_mid / lbp);
    let sink_m = delta_dm + trim_effect_m;
    if sink_m <= 1e-6 {
        return Err(
            "Required trim change alone exceeds Max MID Draft (available sinkage <= 0)."
                .to_string(),
        );
    }
    let eff_tpc = lu_mid.tpc * dens_ratio;
    let est_w = sink_m * 100.0 * eff_tpc;

    let lu_end = lookup_trim_table(
        table,
        lbp,
        vessel.table_unit_mt,
        &vessel.holds,
        vessel.lcf_keep_ap,
        (target_qm - keel).max(0.01),
    );
    let clamped = lu_mid.clamped || lu_end.map(|l| l.clamped).unwrap_or(false);
    Ok(MaxDraftEstimate {
        est_w,
        max_dm,
        delta_dm,
        clamped,
    })
}

struct ThreeHoldAlloc {
    weights: [f64; 3],
    constraint_note: String,
}

fn allocate_three_holds(
    vessel: &VesselParticulars,
    req: &TrimmingRequest,
    w_tot: f64,
    valid_sel: &[usize],
    solve_lu: &TrimLookupResult,
    req_delta_trim_m: f64,
    dens_ratio: f64,
) -> Result<ThreeHoldAlloc, String> {
    let eff_factor = if dens_ratio.is_finite() && dens_ratio > 0.0 {
        1.0 / dens_ratio
    } else {
        1.0
    };
    let unit_w = solve_lu.unit_w;
    let mut a_per_mt = [0.0; 3];
    let mut f_per_mt = [0.0; 3];
    let mut t_per_mt = [0.0; 3];
    for s in 0..3 {
        let idx = valid_sel[s];
        let hc = solve_lu
            .holds
            .get(idx)
            .ok_or_else(|| "Selected hold index out of bounds.".to_string())?;
        let a = (hc.d_a / unit_w) * eff_factor;
        let f = (hc.d_f / unit_w) * eff_factor;
        if !a.is_finite() || !f.is_finite() {
            return Err(
                "Invalid or missing Hold LCG in Edit Vessel for one or more selected holds."
                    .to_string(),
            );
        }
        a_per_mt[s] = a;
        f_per_mt[s] = f;
        t_per_mt[s] = a - f;
    }

    let mut weights = [0.0; 3];
    let name_of = |s: usize| vessel.holds[valid_sel[s]].name.as_str();

    let note = match req.constraint_3h {
        ThreeHoldConstraint::Fixed => {
            let f_slot = (req.fixed_slot as usize).min(2);
            let w_fixed = req.fixed_weight_mt;
            if !w_fixed.is_finite() {
                return Err("Enter a valid Fixed Tonnage.".to_string());
            }
            let others: Vec<usize> = (0..3).filter(|&s| s != f_slot).collect();
            let (s_a, s_b) = (others[0], others[1]);
            let denom = t_per_mt[s_a] - t_per_mt[s_b];
            if !denom.is_finite() || denom.abs() < 1e-10 {
                return Err(format!(
                    "Identical dTrim for {} & {}.",
                    name_of(s_a),
                    name_of(s_b)
                ));
            }
            let rem_w = w_tot - w_fixed;
            let rem_trim = req_delta_trim_m - w_fixed * t_per_mt[f_slot];
            let w_a = (rem_trim - rem_w * t_per_mt[s_b]) / denom;
            weights[f_slot] = w_fixed;
            weights[s_a] = w_a;
            weights[s_b] = rem_w - w_a;
            format!("Fixed {} = {:.1} MT", name_of(f_slot), w_fixed)
        }
        ThreeHoldConstraint::Ratio => {
            let p_a = (req.ratio_slot_a as usize).min(2);
            let p_b = (req.ratio_slot_b as usize).min(2);
            if p_a == p_b {
                return Err("Select two distinct holds for Ratio constraint.".to_string());
            }
            let r_a = req.ratio_a;
            let r_b = req.ratio_b;
            if !r_a.is_finite() || !r_b.is_finite() || r_a + r_b <= 0.0 || r_a < 0.0 || r_b < 0.0 {
                return Err("Enter valid positive ratio values.".to_string());
            }
            let s_c = (0..3).find(|&s| s != p_a && s != p_b).unwrap();
            let alpha = r_a / (r_a + r_b);
            let t_ab = alpha * t_per_mt[p_a] + (1.0 - alpha) * t_per_mt[p_b];
            let denom = t_ab - t_per_mt[s_c];
            if !denom.is_finite() || denom.abs() < 1e-10 {
                return Err("Combined ratio dTrim matches remaining hold.".to_string());
            }
            let w_ab = (req_delta_trim_m - w_tot * t_per_mt[s_c]) / denom;
            weights[p_a] = alpha * w_ab;
            weights[p_b] = (1.0 - alpha) * w_ab;
            weights[s_c] = w_tot - w_ab;
            format!(
                "Ratio {}:{} = {:.0}:{:.0}",
                name_of(p_a),
                name_of(p_b),
                r_a,
                r_b
            )
        }
        ThreeHoldConstraint::EqualMid => {
            let w_mid = w_tot / 3.0;
            let denom = t_per_mt[0] - t_per_mt[2];
            if !denom.is_finite() || denom.abs() < 1e-10 {
                return Err(format!(
                    "Identical dTrim for {} & {}.",
                    name_of(0),
                    name_of(2)
                ));
            }
            let rem_w = w_tot - w_mid;
            let rem_trim = req_delta_trim_m - w_mid * t_per_mt[1];
            weights[1] = w_mid;
            weights[0] = (rem_trim - rem_w * t_per_mt[2]) / denom;
            weights[2] = rem_w - weights[0];
            format!("Mid {} = W/3 ({:.1} MT)", name_of(1), w_mid)
        }
    };

    Ok(ThreeHoldAlloc {
        weights,
        constraint_note: note,
    })
}

fn refine_two_hold_trim(
    table: &HydroTable,
    lbp: f64,
    keel: f64,
    da0: f64,
    dm0: f64,
    df0: f64,
    w_tot: f64,
    req_trim_m: f64,
    lcg1: f64,
    lcg2: f64,
    init_w1: f64,
    dens_ratio: f64,
) -> (bool, f64, f64) {
    let mut w1 = init_w1;
    let eval_err = |cand_w1: f64| -> f64 {
        let cand_w2 = w_tot - cand_w1;
        let fin = eval_cumulative_draft_state(
            table,
            lbp,
            keel,
            da0,
            dm0,
            df0,
            w_tot,
            cand_w1 * lcg1 + cand_w2 * lcg2,
            dens_ratio,
            16,
        );
        fin.trim - req_trim_m
    };

    let mut converged = false;
    for _ in 0..8 {
        let f0 = eval_err(w1);
        if !f0.is_finite() {
            break;
        }
        if f0.abs() < 1e-4 {
            converged = true;
            break;
        }
        let eps = 1.0_f64.max(w_tot.abs() * 1e-4);
        let f1 = eval_err(w1 + eps);
        let df = (f1 - f0) / eps;
        if !df.is_finite() || df.abs() < 1e-12 {
            break;
        }
        let step = -f0 / df;
        let mut moved = false;
        for alpha in [1.0, 0.5, 0.25, 0.1] {
            let nw = w1 + alpha * step;
            let fn_val = eval_err(nw);
            if fn_val.is_finite() && fn_val.abs() < f0.abs() {
                w1 = nw;
                moved = true;
                break;
            }
        }
        if !moved {
            break;
        }
    }
    let f_end = eval_err(w1);
    if !converged && f_end.is_finite() && f_end.abs() < 0.002 {
        converged = true;
    }
    if converged && w1.is_finite() {
        (true, w1, w_tot - w1)
    } else {
        (false, init_w1, w_tot - init_w1)
    }
}

fn refine_three_hold_trim(
    vessel: &VesselParticulars,
    table: &HydroTable,
    req: &TrimmingRequest,
    da0: f64,
    dm0: f64,
    df0: f64,
    w_tot: f64,
    req_trim_m: f64,
    valid_sel: &[usize],
    solve_lu: &TrimLookupResult,
    init_delta_trim_m: f64,
    dens_ratio: f64,
) -> Result<(bool, ThreeHoldAlloc), String> {
    let lbp = if vessel.lbp > 0.0 { vessel.lbp } else { 220.0 };
    let keel = vessel.keel_thickness.max(0.0);
    let hold_lcgs_mid = resolve_hold_lcg_midship(&vessel.holds, lbp, vessel.lcf_keep_ap);
    let mut dt = init_delta_trim_m;

    let eval_state = |dt_cand: f64| -> Option<(f64, ThreeHoldAlloc)> {
        let alloc =
            allocate_three_holds(vessel, req, w_tot, valid_sel, solve_lu, dt_cand, dens_ratio)
                .ok()?;
        let total_m: f64 = (0..3)
            .map(|s| alloc.weights[s] * hold_lcgs_mid[valid_sel[s]])
            .sum();
        let fin = eval_cumulative_draft_state(
            table, lbp, keel, da0, dm0, df0, w_tot, total_m, dens_ratio, 16,
        );
        Some((fin.trim - req_trim_m, alloc))
    };

    let mut converged = false;
    for _ in 0..8 {
        let Some((f0, _)) = eval_state(dt) else {
            break;
        };
        if !f0.is_finite() {
            break;
        }
        if f0.abs() < 1e-4 {
            converged = true;
            break;
        }
        let eps = 0.005;
        let Some((f1, _)) = eval_state(dt + eps) else {
            break;
        };
        let df = (f1 - f0) / eps;
        if !df.is_finite() || df.abs() < 1e-12 {
            break;
        }
        let step = -f0 / df;
        let mut moved = false;
        for alpha in [1.0, 0.5, 0.25, 0.1] {
            let ndt = dt + alpha * step;
            if let Some((fn_val, _)) = eval_state(ndt) {
                if fn_val.is_finite() && fn_val.abs() < f0.abs() {
                    dt = ndt;
                    moved = true;
                    break;
                }
            }
        }
        if !moved {
            break;
        }
    }

    if let Some((f_end, alloc)) = eval_state(dt) {
        if !converged && f_end.is_finite() && f_end.abs() < 0.002 {
            converged = true;
        }
        if converged {
            return Ok((true, alloc));
        }
    }
    let fb = allocate_three_holds(
        vessel,
        req,
        w_tot,
        valid_sel,
        solve_lu,
        init_delta_trim_m,
        dens_ratio,
    )?;
    Ok((false, fb))
}

fn solve_two_hold_max_draft(
    table: &HydroTable,
    lbp: f64,
    keel: f64,
    da0: f64,
    dm0: f64,
    df0: f64,
    max_dm: f64,
    req_trim_m: f64,
    lcg_a: f64,
    lcg_b: f64,
    init_wa: f64,
    init_wb: f64,
    dens_ratio: f64,
) -> (bool, f64, f64) {
    let mut wa = init_wa;
    let mut wb = init_wb;

    let eval_pair = |a: f64, b: f64| -> (f64, f64) {
        let fin = eval_cumulative_draft_state(
            table,
            lbp,
            keel,
            da0,
            dm0,
            df0,
            a + b,
            a * lcg_a + b * lcg_b,
            dens_ratio,
            16,
        );
        (fin.dm - max_dm, fin.trim - req_trim_m)
    };

    let mut converged = false;
    for _ in 0..10 {
        let (f1, f2) = eval_pair(wa, wb);
        if f1.abs() < 5e-4 && f2.abs() < 5e-4 {
            converged = true;
            break;
        }
        let err0 = f1.hypot(f2);
        let eps = 1.0_f64.max((wa.abs() + wb.abs()) * 1e-4);
        let (ra1, ra2) = eval_pair(wa + eps, wb);
        let (rb1, rb2) = eval_pair(wa, wb + eps);
        let j11 = (ra1 - f1) / eps;
        let j12 = (rb1 - f1) / eps;
        let j21 = (ra2 - f2) / eps;
        let j22 = (rb2 - f2) / eps;
        let det = j11 * j22 - j12 * j21;
        if !det.is_finite() || det.abs() < 1e-18 {
            break;
        }
        let dwa = -(j22 * f1 - j12 * f2) / det;
        let dwb = -(-j21 * f1 + j11 * f2) / det;
        let mut moved = false;
        for alpha in [1.0, 0.5, 0.25, 0.1] {
            let na = wa + alpha * dwa;
            let nb = wb + alpha * dwb;
            if !(na + nb).is_finite() || (na + nb) <= 0.0 {
                continue;
            }
            let (rn1, rn2) = eval_pair(na, nb);
            if rn1.hypot(rn2) < err0 {
                wa = na;
                wb = nb;
                moved = true;
                break;
            }
        }
        if !moved {
            break;
        }
    }

    let (rf1, rf2) = eval_pair(wa, wb);
    if !converged && wa.is_finite() && wb.is_finite() && (wa + wb) > 0.0 && rf1.abs() < 0.005 && rf2.abs() < 0.005 {
        converged = true;
    }
    if converged && wa.is_finite() && wb.is_finite() && (wa + wb) > 0.0 {
        (true, wa, wb)
    } else {
        (false, init_wa, init_wb)
    }
}

fn solve_three_hold_max_draft(
    vessel: &VesselParticulars,
    table: &HydroTable,
    req: &TrimmingRequest,
    da0: f64,
    dm0: f64,
    df0: f64,
    max_dm: f64,
    req_trim_m: f64,
    valid_sel: &[usize],
    solve_lu: &TrimLookupResult,
    init_w: f64,
    init_dt: f64,
    dens_ratio: f64,
) -> Result<(bool, f64, ThreeHoldAlloc), String> {
    let lbp = if vessel.lbp > 0.0 { vessel.lbp } else { 220.0 };
    let keel = vessel.keel_thickness.max(0.0);
    let hold_lcgs_mid = resolve_hold_lcg_midship(&vessel.holds, lbp, vessel.lcf_keep_ap);
    let mut w = init_w;
    let mut dt = init_dt;

    let eval_pair = |w_cand: f64, dt_cand: f64| -> Option<(f64, f64, ThreeHoldAlloc)> {
        let alloc =
            allocate_three_holds(vessel, req, w_cand, valid_sel, solve_lu, dt_cand, dens_ratio)
                .ok()?;
        let total_m: f64 = (0..3)
            .map(|s| alloc.weights[s] * hold_lcgs_mid[valid_sel[s]])
            .sum();
        let fin = eval_cumulative_draft_state(
            table, lbp, keel, da0, dm0, df0, w_cand, total_m, dens_ratio, 16,
        );
        Some((fin.dm - max_dm, fin.trim - req_trim_m, alloc))
    };

    let mut converged = false;
    for _ in 0..10 {
        let Some((f1, f2, _)) = eval_pair(w, dt) else {
            break;
        };
        if f1.abs() < 5e-4 && f2.abs() < 5e-4 {
            converged = true;
            break;
        }
        let err0 = f1.hypot(f2);
        let eps_w = 1.0_f64.max(w.abs() * 1e-4);
        let eps_t = 0.005;
        let Some((rw1, rw2, _)) = eval_pair(w + eps_w, dt) else {
            break;
        };
        let Some((rt1, rt2, _)) = eval_pair(w, dt + eps_t) else {
            break;
        };
        let j11 = (rw1 - f1) / eps_w;
        let j12 = (rt1 - f1) / eps_t;
        let j21 = (rw2 - f2) / eps_w;
        let j22 = (rt2 - f2) / eps_t;
        let det = j11 * j22 - j12 * j21;
        if !det.is_finite() || det.abs() < 1e-18 {
            break;
        }
        let dw = -(j22 * f1 - j12 * f2) / det;
        let ddt = -(-j21 * f1 + j11 * f2) / det;
        let mut moved = false;
        for alpha in [1.0, 0.5, 0.25, 0.1] {
            let nw = w + alpha * dw;
            let ndt = dt + alpha * ddt;
            if !nw.is_finite() || nw <= 0.0 {
                continue;
            }
            if let Some((rn1, rn2, _)) = eval_pair(nw, ndt) {
                if rn1.hypot(rn2) < err0 {
                    w = nw;
                    dt = ndt;
                    moved = true;
                    break;
                }
            }
        }
        if !moved {
            break;
        }
    }

    if let Some((rf1, rf2, alloc)) = eval_pair(w, dt) {
        if !converged && w.is_finite() && w > 0.0 && rf1.abs() < 0.005 && rf2.abs() < 0.005 {
            converged = true;
        }
        if converged && w.is_finite() && w > 0.0 {
            return Ok((true, w, alloc));
        }
    }
    let fb = allocate_three_holds(
        vessel, req, init_w, valid_sel, solve_lu, init_dt, dens_ratio,
    )?;
    Ok((false, init_w, fb))
}

pub fn solve_cargo_trimming(
    vessel: &VesselParticulars,
    req: &TrimmingRequest,
) -> TrimmingResult {
    let ref_dens = if vessel.ref_dens > 0.0 {
        vessel.ref_dens
    } else {
        1.025
    };
    let dock_dens = req
        .dock_dens
        .filter(|v| v.is_finite() && *v > 0.0)
        .unwrap_or(ref_dens);
    let dens_ratio = dock_dens / ref_dens;

    if !(vessel.lbp.is_finite() && vessel.lbp > 0.0) {
        return err_trim(
            req,
            ref_dens,
            "Enter valid Vessel LBP (> 0 m) in Edit Vessel.".to_string(),
        );
    }
    let mode = if vessel.holds.len() < 3 { 2 } else if req.mode == 3 { 3 } else { 2 };
    let n = vessel.holds.len();

    let mut valid_sel: Vec<usize> = req
        .selected_holds
        .iter()
        .map(|&i| i as usize)
        .filter(|&i| i < n)
        .collect();
    valid_sel.sort_unstable();
    valid_sel.dedup();
    if valid_sel.len() != mode as usize {
        return err_trim(
            req,
            ref_dens,
            format!(
                "Select exactly {mode} holds ({}/{mode} selected).",
                valid_sel.len()
            ),
        );
    }

    let (da0, dm0, df0) = (req.initial_aft, req.initial_mid, req.initial_fwd);
    if ![da0, dm0, df0].iter().all(|v| v.is_finite() && *v > 0.0) {
        return err_trim(
            req,
            ref_dens,
            "Enter Initial AFT, MID, and FWD drafts (> 0 m).".to_string(),
        );
    }

    let Some(table) = HydroTable::from_rows(&vessel.hydrostatics) else {
        return err_trim(
            req,
            ref_dens,
            "Import or enter valid Hydrostatic Data in Edit Vessel.".to_string(),
        );
    };

    let req_trim_m = resolve_required_trim(req.req_trim_value, req.req_trim_dir);
    if !req_trim_m.is_finite() {
        return err_trim(req, ref_dens, "Enter a valid Required Trim.".to_string());
    }

    if req.cargo_source == CargoSource::Auto && req.is_discharging {
        return err_trim(
            req,
            ref_dens,
            "Survey indicates Discharging (Net Disp decreased). Switch to Manual or Max Draft."
                .to_string(),
        );
    }

    let keel = vessel.keel_thickness.max(0.0);
    let init_qm = calc_qm(da0, dm0, df0);
    let init_trim_m = da0 - df0;
    let Some(lu) = lookup_trim_table(
        &table,
        vessel.lbp,
        vessel.table_unit_mt,
        &vessel.holds,
        vessel.lcf_keep_ap,
        (init_qm - keel).max(0.01),
    ) else {
        return err_trim(
            req,
            ref_dens,
            "Import or enter valid Hydrostatic Data in Edit Vessel.".to_string(),
        );
    };

    let is_max_draft = req.cargo_source == CargoSource::MaxDraft;
    let max_calc = if is_max_draft {
        match compute_max_cargo_by_mid_draft(
            vessel,
            &table,
            da0,
            dm0,
            df0,
            req_trim_m,
            req.max_mid_draft_m.unwrap_or(0.0),
            dens_ratio,
        ) {
            Ok(mc) => Some(mc),
            Err(e) => return err_trim(req, ref_dens, e),
        }
    } else {
        None
    };

    let mut w_tot = match req.cargo_source {
        CargoSource::Auto => req.bl_remaining_mt.unwrap_or(f64::NAN),
        CargoSource::Manual => req.manual_cargo_mt.unwrap_or(f64::NAN),
        CargoSource::MaxDraft => max_calc.as_ref().unwrap().est_w,
    };

    if !(w_tot.is_finite() && w_tot > 0.0) {
        let msg = if req.cargo_source == CargoSource::Auto {
            "Auto Remaining Cargo W <= 0 (check Target Cargo & Survey, or switch to Manual)."
        } else {
            "Cargo to load W must be > 0 MT."
        };
        return err_trim(req, ref_dens, msg.to_string());
    }

    let mut est_sink_m = if let Some(ref mc) = max_calc {
        mc.delta_dm
    } else {
        w_tot / (lu.tpc * dens_ratio * 100.0)
    };
    let mut mid_qm = init_qm + est_sink_m / 2.0;
    let mut solve_lu = lookup_trim_table(
        &table,
        vessel.lbp,
        vessel.table_unit_mt,
        &vessel.holds,
        vessel.lcf_keep_ap,
        (mid_qm - keel).max(0.01),
    )
    .unwrap_or_else(|| lu.clone());
    let req_delta_trim_m = req_trim_m - init_trim_m;
    let req_delta_trim_cm = req_delta_trim_m * 100.0;

    // Normalize pouring sequence against valid_sel
    let mut seq: Vec<usize> = req
        .pouring_sequence
        .iter()
        .map(|&i| i as usize)
        .filter(|i| valid_sel.contains(i))
        .collect();
    for &idx in &valid_sel {
        if !seq.contains(&idx) {
            seq.push(idx);
        }
    }

    let hold_lcgs_mid = resolve_hold_lcg_midship(&vessel.holds, vessel.lbp, vessel.lcf_keep_ap);
    let mut weights_by_idx: HashMap<usize, f64> = HashMap::new();
    let mut allocations = Vec::new();
    let mut warnings = Vec::new();
    let mut info_notes = Vec::new();
    let mut is_capped_to_bl = false;
    let mut max_draft_refined_w = max_calc.as_ref().map(|m| m.est_w);
    let mut exceeds_bl_by_mt = None;
    let mut short_of_bl_mt = None;
    let mut solver_converged = true;
    let mut req_lcg_mid = None;
    let mut trim_moment_tm = None;
    let mut constraint_note = String::new();

    let mut mtc_eff = solve_lu.mtc * dens_ratio;
    let mut tpc_eff = solve_lu.tpc * dens_ratio;
    let mut lcf_mid = lcf_midship_aft_pos(solve_lu.lcf, vessel.lbp);

    if mode == 2 {
        let (idx1, idx2) = (valid_sel[0], valid_sel[1]);
        let (lcg1, lcg2) = (hold_lcgs_mid[idx1], hold_lcgs_mid[idx2]);
        if !lcg1.is_finite() || !lcg2.is_finite() {
            return err_trim(req, ref_dens, "Invalid Hold LCG in Edit Vessel.".to_string());
        }
        if (lcg1 - lcg2).abs() < 1e-6 {
            return err_trim(
                req,
                ref_dens,
                "Selected holds cannot have identical LCG.".to_string(),
            );
        }

        let solve2_linear = |w_val: f64, mtc_v: f64, lcf_v: f64| -> (f64, f64, f64, f64) {
            let tm = req_delta_trim_cm * mtc_v;
            let arm = tm / w_val;
            let rlcg = lcf_v + arm;
            let w1 = w_val * (rlcg - lcg2) / (lcg1 - lcg2);
            (w1, w_val - w1, rlcg, tm)
        };

        let (mut w1, mut w2, mut rlcg, mut tm) = solve2_linear(w_tot, mtc_eff, lcf_mid);

        if let Some(ref mc) = max_calc {
            let (conv, r_w1, r_w2) = solve_two_hold_max_draft(
                &table,
                vessel.lbp,
                keel,
                da0,
                dm0,
                df0,
                mc.max_dm,
                req_trim_m,
                lcg1,
                lcg2,
                w1,
                w2,
                dens_ratio,
            );
            let w_ref = r_w1 + r_w2;
            max_draft_refined_w = Some(w_ref);
            solver_converged = conv;

            let bl_rem = req.bl_remaining_mt.filter(|v| v.is_finite() && *v > 0.0);
            if let Some(bl) = bl_rem {
                if w_ref > bl + 0.5 {
                    exceeds_bl_by_mt = Some(w_ref - bl);
                    if req.max_draft_cap_mode == MaxDraftCapMode::Bl {
                        is_capped_to_bl = true;
                        w_tot = bl;
                        est_sink_m = w_tot / (lu.tpc * dens_ratio * 100.0);
                        mid_qm = init_qm + est_sink_m / 2.0;
                        solve_lu = lookup_trim_table(
                            &table,
                            vessel.lbp,
                            vessel.table_unit_mt,
                            &vessel.holds,
                            vessel.lcf_keep_ap,
                            (mid_qm - keel).max(0.01),
                        )
                        .unwrap_or_else(|| lu.clone());
                        mtc_eff = solve_lu.mtc * dens_ratio;
                        tpc_eff = solve_lu.tpc * dens_ratio;
                        lcf_mid = lcf_midship_aft_pos(solve_lu.lcf, vessel.lbp);
                        let (lin_w1, _, _, _) = solve2_linear(w_tot, mtc_eff, lcf_mid);
                        let (_, rw1, rw2) = refine_two_hold_trim(
                            &table, vessel.lbp, keel, da0, dm0, df0, w_tot, req_trim_m, lcg1, lcg2,
                            lin_w1, dens_ratio,
                        );
                        w1 = rw1;
                        w2 = rw2;
                        rlcg = (w1 * lcg1 + w2 * lcg2) / w_tot;
                        tm = (rlcg - lcf_mid) * w_tot;
                    } else {
                        w_tot = w_ref;
                        w1 = r_w1;
                        w2 = r_w2;
                        rlcg = (w1 * lcg1 + w2 * lcg2) / w_tot;
                        tm = (rlcg - lcf_mid) * w_tot;
                    }
                } else {
                    if w_ref < bl - 0.5 {
                        short_of_bl_mt = Some(bl - w_ref);
                    }
                    w_tot = w_ref;
                    w1 = r_w1;
                    w2 = r_w2;
                    rlcg = (w1 * lcg1 + w2 * lcg2) / w_tot;
                    tm = (rlcg - lcf_mid) * w_tot;
                }
            } else {
                w_tot = w_ref;
                w1 = r_w1;
                w2 = r_w2;
                rlcg = (w1 * lcg1 + w2 * lcg2) / w_tot;
                tm = (rlcg - lcf_mid) * w_tot;
            }
        } else {
            let (conv, rw1, rw2) = refine_two_hold_trim(
                &table, vessel.lbp, keel, da0, dm0, df0, w_tot, req_trim_m, lcg1, lcg2, w1,
                dens_ratio,
            );
            if conv {
                w1 = rw1;
                w2 = rw2;
                rlcg = (w1 * lcg1 + w2 * lcg2) / w_tot;
                tm = (rlcg - lcf_mid) * w_tot;
            }
        }

        req_lcg_mid = Some(rlcg);
        trim_moment_tm = Some(tm);
        weights_by_idx.insert(idx1, w1);
        weights_by_idx.insert(idx2, w2);

        if w1 < -0.001 || w2 < -0.001 {
            warnings.push(format!(
                "Out of range: Req. LCG ({rlcg:.2}m) lies outside {} & {} (negative cargo).",
                vessel.holds[idx1].name, vessel.holds[idx2].name
            ));
        }

        let eff_f = 1.0 / dens_ratio;
        for (idx, w_h, lcg_h) in [(idx1, w1, lcg1), (idx2, w2, lcg2)] {
            let hc = &solve_lu.holds[idx];
            let d_a = (w_h / solve_lu.unit_w) * hc.d_a * eff_f;
            let d_f = (w_h / solve_lu.unit_w) * hc.d_f * eff_f;
            allocations.push(HoldAllocationResult {
                hold_idx: idx as u32,
                name: vessel.holds[idx].name.clone(),
                lcg_mid: lcg_h,
                weight_mt: w_h,
                share_pct: (w_h / w_tot) * 100.0,
                d_a,
                d_m: (d_a + d_f) / 2.0,
                d_f,
                d_trim: d_a - d_f,
            });
        }
    } else {
        let mut alloc3 = match allocate_three_holds(
            vessel,
            req,
            w_tot,
            &valid_sel,
            &solve_lu,
            req_delta_trim_m,
            dens_ratio,
        ) {
            Ok(a) => a,
            Err(e) => return err_trim(req, ref_dens, e),
        };

        if let Some(ref mc) = max_calc {
            let (conv, w_ref, ref_alloc) = match solve_three_hold_max_draft(
                vessel,
                &table,
                req,
                da0,
                dm0,
                df0,
                mc.max_dm,
                req_trim_m,
                &valid_sel,
                &solve_lu,
                w_tot,
                req_delta_trim_m,
                dens_ratio,
            ) {
                Ok(v) => v,
                Err(e) => return err_trim(req, ref_dens, e),
            };
            max_draft_refined_w = Some(w_ref);
            solver_converged = conv;

            let bl_rem = req.bl_remaining_mt.filter(|v| v.is_finite() && *v > 0.0);
            if let Some(bl) = bl_rem {
                if w_ref > bl + 0.5 {
                    exceeds_bl_by_mt = Some(w_ref - bl);
                    if req.max_draft_cap_mode == MaxDraftCapMode::Bl {
                        is_capped_to_bl = true;
                        w_tot = bl;
                        est_sink_m = w_tot / (lu.tpc * dens_ratio * 100.0);
                        mid_qm = init_qm + est_sink_m / 2.0;
                        solve_lu = lookup_trim_table(
                            &table,
                            vessel.lbp,
                            vessel.table_unit_mt,
                            &vessel.holds,
                            vessel.lcf_keep_ap,
                            (mid_qm - keel).max(0.01),
                        )
                        .unwrap_or_else(|| lu.clone());
                        mtc_eff = solve_lu.mtc * dens_ratio;
                        tpc_eff = solve_lu.tpc * dens_ratio;
                        lcf_mid = lcf_midship_aft_pos(solve_lu.lcf, vessel.lbp);
                        match refine_three_hold_trim(
                            vessel,
                            &table,
                            req,
                            da0,
                            dm0,
                            df0,
                            w_tot,
                            req_trim_m,
                            &valid_sel,
                            &solve_lu,
                            req_delta_trim_m,
                            dens_ratio,
                        ) {
                            Ok((_, a)) => alloc3 = a,
                            Err(e) => return err_trim(req, ref_dens, e),
                        }
                    } else {
                        w_tot = w_ref;
                        alloc3 = ref_alloc;
                    }
                } else {
                    if w_ref < bl - 0.5 {
                        short_of_bl_mt = Some(bl - w_ref);
                    }
                    w_tot = w_ref;
                    alloc3 = ref_alloc;
                }
            } else {
                w_tot = w_ref;
                alloc3 = ref_alloc;
            }
        } else if let Ok((_, a)) = refine_three_hold_trim(
            vessel,
            &table,
            req,
            da0,
            dm0,
            df0,
            w_tot,
            req_trim_m,
            &valid_sel,
            &solve_lu,
            req_delta_trim_m,
            dens_ratio,
        ) {
            alloc3 = a;
        }

        // Refresh mid-QM details
        let total_m: f64 = (0..3)
            .map(|s| alloc3.weights[s] * hold_lcgs_mid[valid_sel[s]])
            .sum();
        let eq = eval_cumulative_draft_state(
            &table, vessel.lbp, keel, da0, dm0, df0, w_tot, total_m, dens_ratio, 16,
        );
        mid_qm = (init_qm + eq.qm) / 2.0;
        let lu_eff = lookup_trim_table(
            &table,
            vessel.lbp,
            vessel.table_unit_mt,
            &vessel.holds,
            vessel.lcf_keep_ap,
            (mid_qm - keel).max(0.01),
        )
        .unwrap_or_else(|| solve_lu.clone());
        constraint_note = alloc3.constraint_note;

        let eff_f = 1.0 / dens_ratio;
        let mut neg_names = Vec::new();
        for s in 0..3 {
            let idx = valid_sel[s];
            let w_h = alloc3.weights[s];
            weights_by_idx.insert(idx, w_h);
            let hc = &lu_eff.holds[idx];
            let d_a = (w_h / lu_eff.unit_w) * hc.d_a * eff_f;
            let d_f = (w_h / lu_eff.unit_w) * hc.d_f * eff_f;
            if w_h < -0.001 {
                neg_names.push(format!("{} ({w_h:.1} MT)", vessel.holds[idx].name));
            }
            allocations.push(HoldAllocationResult {
                hold_idx: idx as u32,
                name: vessel.holds[idx].name.clone(),
                lcg_mid: hold_lcgs_mid[idx],
                weight_mt: w_h,
                share_pct: (w_h / w_tot) * 100.0,
                d_a,
                d_m: (d_a + d_f) / 2.0,
                d_f,
                d_trim: d_a - d_f,
            });
        }
        if !neg_names.is_empty() {
            warnings.push(format!(
                "Negative cargo in {}. Adjust constraint or holds.",
                neg_names.join(", ")
            ));
        }
    }

    if let Some(short) = short_of_bl_mt {
        if let (Some(w_ref), Some(bl)) = (max_draft_refined_w, req.bl_remaining_mt) {
            warnings.push(format!(
                "Loadline limit reached: Max loadable ({w_ref:.1} mt) is {short:.1} mt short of B/L remaining ({bl:.1} mt)."
            ));
        }
    }
    if is_max_draft && !is_capped_to_bl && !solver_converged {
        warnings.push(
            "Pouring-table refinement did not fully converge; using formula estimate.".to_string(),
        );
    }

    let ordered_steps: Vec<PouringStepInput> = seq
        .iter()
        .map(|&h_idx| PouringStepInput {
            hold_idx: h_idx as u32,
            name: vessel.holds[h_idx].name.clone(),
            weight_mt: *weights_by_idx.get(&h_idx).unwrap_or(&0.0),
        })
        .collect();
    let pouring_stages =
        simulate_pouring_sequence(vessel, &table, da0, dm0, df0, &ordered_steps, dens_ratio);

    let any_clamped = max_calc.as_ref().map(|m| m.clamped).unwrap_or(false)
        || pouring_stages.iter().any(|st| st.clamped);
    if any_clamped {
        warnings.push(
            "Draft exceeds hydrostatic table bounds (values clamped to table min/max).".to_string(),
        );
    }

    if let (Some(ref mc), Some(final_st)) = (&max_calc, pouring_stages.last()) {
        let deepest = final_st.da.max(final_st.df);
        if deepest > mc.max_dm + 0.005 {
            let end_name = if final_st.da >= final_st.df {
                "AFT"
            } else {
                "FWD"
            };
            info_notes.push(format!(
                "Deepest end draft ({end_name} {deepest:.2} m) exceeds Max MID ({:.2} m) due to trim ({:+.2} m).",
                mc.max_dm, final_st.trim
            ));
        }
    }

    TrimmingResult {
        valid: true,
        error: None,
        mode,
        total_cargo_mt: w_tot,
        max_draft_refined_w,
        is_capped_to_bl,
        exceeds_bl_by_mt,
        short_of_bl_mt,
        solver_converged,
        init_qm,
        mid_qm,
        req_trim_m,
        init_trim_m,
        req_delta_trim_m,
        mtc_eff,
        tpc_eff,
        lcf_mid,
        req_lcg_mid,
        trim_moment_tm,
        constraint_note,
        dock_dens,
        ref_dens,
        dock_dens_source: req.dock_dens_source.clone(),
        allocations,
        pouring_stages,
        warnings,
        info_notes,
        any_clamped,
    }
}
