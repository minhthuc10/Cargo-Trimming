use crate::hydro::{
    lcf_midship_aft_pos, lookup_trim_table, resolve_hold_lcg_midship, HydroTable,
};
use crate::types::{calc_qm, PouringStageResult, PouringStepInput, VesselParticulars};

#[derive(Debug, Clone)]
pub struct EquilibriumState {
    pub da: f64,
    pub dm: f64,
    pub df: f64,
    pub qm: f64,
    pub trim: f64,
    pub clamped: bool,
}

/// Order-invariant 16-substep midpoint integrator from initial drafts (da0, dm0, df0)
/// to cumulative (total_w, total_moment_mid).
#[allow(clippy::too_many_arguments)]
pub fn eval_cumulative_draft_state(
    table: &HydroTable,
    lbp: f64,
    keel: f64,
    da0: f64,
    dm0: f64,
    df0: f64,
    total_w: f64,
    total_moment_mid: f64,
    dens_ratio: f64,
    sub_steps: usize,
) -> EquilibriumState {
    let ratio = if dens_ratio.is_finite() && dens_ratio > 0.0 {
        dens_ratio
    } else {
        1.0
    };
    let eff_lbp = if lbp.is_finite() && lbp > 0.0 {
        lbp
    } else {
        220.0
    };
    let eff_keel = if keel.is_finite() && keel > 0.0 {
        keel
    } else {
        0.0
    };

    let mut da = da0;
    let mut dm = dm0;
    let mut df = df0;
    let mut clamped = false;

    if (total_w.abs() < 1e-12 && total_moment_mid.abs() < 1e-12)
        || !total_w.is_finite()
        || !total_moment_mid.is_finite()
    {
        return EquilibriumState {
            da,
            dm,
            df,
            qm: calc_qm(da, dm, df),
            trim: da - df,
            clamped: false,
        };
    }

    let n = sub_steps.max(1);
    let dw = total_w / (n as f64);
    let d_m = total_moment_mid / (n as f64);

    for _ in 0..n {
        let qm_cur = calc_qm(da, dm, df);
        let d_lookup0 = (qm_cur - eff_keel).max(0.01);
        let Some(h0) = table.lookup(d_lookup0) else {
            break;
        };
        let lcf0 = lcf_midship_aft_pos(h0.lcf, eff_lbp);
        let x_ap0 = (eff_lbp / 2.0 - lcf0).clamp(0.1 * eff_lbp, 0.9 * eff_lbp);
        let r_a0 = x_ap0 / eff_lbp;
        let sink0 = dw / (h0.tpc * ratio * 100.0);
        let dt0 = (d_m - dw * lcf0) / (h0.mtc * ratio * 100.0);
        let est_dm = sink0 + dt0 * (r_a0 - 0.5);

        let d_lookup_mid = (qm_cur + est_dm / 2.0 - eff_keel).max(0.01);
        let h = table.lookup(d_lookup_mid).unwrap_or(h0.clone());
        if h0.clamped || h.clamped {
            clamped = true;
        }
        let lcf = lcf_midship_aft_pos(h.lcf, eff_lbp);
        let x_ap = (eff_lbp / 2.0 - lcf).clamp(0.1 * eff_lbp, 0.9 * eff_lbp);
        let r_a = x_ap / eff_lbp;
        let r_f = 1.0 - r_a;
        let sink = dw / (h.tpc * ratio * 100.0);
        let dt = (d_m - dw * lcf) / (h.mtc * ratio * 100.0);
        let step_da = sink + dt * r_a;
        let step_df = sink - dt * r_f;
        let step_dm = (step_da + step_df) / 2.0;
        da += step_da;
        dm += step_dm;
        df += step_df;
    }

    EquilibriumState {
        da,
        dm,
        df,
        qm: calc_qm(da, dm, df),
        trim: da - df,
        clamped,
    }
}

pub fn simulate_pouring_sequence(
    vessel: &VesselParticulars,
    table: &HydroTable,
    da0: f64,
    dm0: f64,
    df0: f64,
    ordered_steps: &[PouringStepInput],
    dens_ratio: f64,
) -> Vec<PouringStageResult> {
    let lbp = if vessel.lbp.is_finite() && vessel.lbp > 0.0 {
        vessel.lbp
    } else {
        220.0
    };
    let keel = vessel.keel_thickness.max(0.0);
    let hold_lcgs_mid = resolve_hold_lcg_midship(&vessel.holds, lbp, vessel.lcf_keep_ap);

    let mut prev_da = da0;
    let mut prev_dm = dm0;
    let mut prev_df = df0;
    let mut cum_w = 0.0;
    let mut cum_m = 0.0;

    let mut stages = Vec::with_capacity(ordered_steps.len() + 1);
    stages.push(PouringStageResult {
        step: 0,
        label: "Initial".to_string(),
        hold_idx: None,
        hold_name: None,
        weight_mt: 0.0,
        table_da: None,
        table_df: None,
        unit_w: vessel.table_unit_mt,
        step_da: 0.0,
        step_dm: 0.0,
        step_df: 0.0,
        da: prev_da,
        dm: prev_dm,
        df: prev_df,
        qm: calc_qm(prev_da, prev_dm, prev_df),
        trim: prev_da - prev_df,
        flag: if (prev_da - prev_df) < -0.005 {
            "By Head".to_string()
        } else {
            String::new()
        },
        clamped: false,
    });

    for (idx, st) in ordered_steps.iter().enumerate() {
        let h_idx = st.hold_idx as usize;
        let w = if st.weight_mt.is_finite() {
            st.weight_mt
        } else {
            0.0
        };
        if let Some(&lcg_mid) = hold_lcgs_mid.get(h_idx) {
            if lcg_mid.is_finite() {
                cum_w += w;
                cum_m += w * lcg_mid;
            }
        }
        let prev_qm = calc_qm(prev_da, prev_dm, prev_df);
        let eq = eval_cumulative_draft_state(
            table, lbp, keel, da0, dm0, df0, cum_w, cum_m, dens_ratio, 16,
        );
        let step_da = eq.da - prev_da;
        let step_dm = eq.dm - prev_dm;
        let step_df = eq.df - prev_df;

        let lu_mid = lookup_trim_table(
            table,
            lbp,
            vessel.table_unit_mt,
            &vessel.holds,
            vessel.lcf_keep_ap,
            ((prev_qm + eq.qm) / 2.0 - keel).max(0.01),
        );
        let (table_da, table_df, unit_w, lu_clamped) = match lu_mid {
            Some(ref lu) => {
                let hc = lu.holds.get(h_idx);
                (
                    hc.map(|h| h.d_a),
                    hc.map(|h| h.d_f),
                    lu.unit_w,
                    lu.clamped,
                )
            }
            None => (None, None, vessel.table_unit_mt, false),
        };

        prev_da = eq.da;
        prev_dm = eq.dm;
        prev_df = eq.df;

        let flag = if eq.trim < -0.005 {
            "Trims By Head at this step".to_string()
        } else if eq.trim > 3.0 {
            "Excessive Stern Trim (> 3.0 m)".to_string()
        } else {
            String::new()
        };

        stages.push(PouringStageResult {
            step: (idx + 1) as u32,
            label: format!("Step {}: {}", idx + 1, st.name),
            hold_idx: Some(st.hold_idx),
            hold_name: Some(st.name.clone()),
            weight_mt: w,
            table_da,
            table_df,
            unit_w,
            step_da,
            step_dm,
            step_df,
            da: eq.da,
            dm: eq.dm,
            df: eq.df,
            qm: eq.qm,
            trim: eq.trim,
            flag,
            clamped: eq.clamped || lu_clamped,
        });
    }

    stages
}
