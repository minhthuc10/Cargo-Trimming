use crate::hydro::{lcf_midship_aft_pos, HydroTable};
use crate::types::{
    AllSurveysResult, ComparePair, HydroMode, LcfInputType, ManualHydroInput, MarkSet,
    SurveyGeometry, SurveyHydroResult, SurveyStageInput, SurveyStageResult, VesselParticulars,
};

fn err_stage(sv: &SurveyStageInput, geom: Option<SurveyGeometry>, msg: String) -> SurveyStageResult {
    SurveyStageResult {
        valid: false,
        error: Some(msg),
        date: sv.date.clone(),
        geom,
        hydro: None,
        dock_dens: sv.dock_dens.unwrap_or(0.0),
        ref_dens: 1.025,
        deductibles: sv.deductibles.clone(),
        deductibles_total: sv.deductibles.total(),
        first_trim_corr: 0.0,
        second_trim_corr: 0.0,
        trim_corr_disp: 0.0,
        density_corr: 0.0,
        corrected_disp: 0.0,
        net_disp: 0.0,
        dwt: None,
        cargo_on_board: None,
    }
}

fn interp_manual(target: f64, lo_d: Option<f64>, lo_v: Option<f64>, hi_d: Option<f64>, hi_v: Option<f64>) -> Result<f64, &'static str> {
    let (Some(ld), Some(lv), Some(hd), Some(hv)) = (lo_d, lo_v, hi_d, hi_v) else {
        return Err("missing");
    };
    if ![target, ld, lv, hd, hv].iter().all(|v| v.is_finite()) {
        return Err("missing");
    }
    if hd < ld {
        return Err("order");
    }
    if (hd - ld).abs() < 1e-9 {
        return if (target - ld).abs() < 1e-4 {
            Ok(lv)
        } else {
            Err("order")
        };
    }
    let f = (target - ld) / (hd - ld);
    Ok(lv + f * (hv - lv))
}

fn evaluate_manual_hydro(
    mh: &ManualHydroInput,
    lookup_draft: f64,
    lbp: f64,
) -> Result<SurveyHydroResult, String> {
    let target_p = lookup_draft + 0.5;
    let target_m = lookup_draft - 0.5;

    let has_b1 = [
        mh.draft_lo,
        mh.draft_hi,
        mh.disp_lo,
        mh.disp_hi,
        mh.tpc_lo,
        mh.tpc_hi,
        mh.lcf_lo,
        mh.lcf_hi,
    ]
    .iter()
    .any(|v| v.is_some());

    let has_b2 = [
        mh.mct_p_d_lo,
        mh.mct_p_v_lo,
        mh.mct_p_d_hi,
        mh.mct_p_v_hi,
        mh.mct_m_d_lo,
        mh.mct_m_v_lo,
        mh.mct_m_d_hi,
        mh.mct_m_v_hi,
    ]
    .iter()
    .any(|v| v.is_some());

    let looks_like_lca = lbp.is_finite()
        && lbp > 0.0
        && (mh.lcf_lo.map(|v| v >= lbp * 0.25).unwrap_or(false)
            || mh.lcf_hi.map(|v| v >= lbp * 0.25).unwrap_or(false));
    let needs_lca_confirm = has_b1
        && ((mh.lcf_type == LcfInputType::Lca && !mh.lca_confirmed)
            || (mh.lcf_type == LcfInputType::Lcf && looks_like_lca && !mh.lca_dismissed));

    let b1_order_err = match (mh.draft_lo, mh.draft_hi) {
        (Some(d1), Some(d2)) => {
            d2 < d1 || ((d2 - d1).abs() < 1e-9 && (lookup_draft - d1).abs() >= 1e-4)
        }
        _ => false,
    };
    if b1_order_err {
        return Err(
            "Upper draft d2 must be greater than lower draft d1 (Disp / TPC / LCF).".to_string(),
        );
    }
    if needs_lca_confirm && mh.lcf_lo.is_some() && mh.lcf_hi.is_some() {
        return Err(
            "Please confirm LCA -> LCF conversion (or Keep as LCF) in Manual Hydrostatics."
                .to_string(),
        );
    }

    let (disp, tpc, lcf_raw, lcf_survey, used_legacy_b1) = if has_b1 {
        let disp = interp_manual(lookup_draft, mh.draft_lo, mh.disp_lo, mh.draft_hi, mh.disp_hi)
            .unwrap_or(f64::NAN);
        let tpc = interp_manual(lookup_draft, mh.draft_lo, mh.tpc_lo, mh.draft_hi, mh.tpc_hi)
            .unwrap_or(f64::NAN);
        let (lcf_lo_eff, lcf_hi_eff) = if mh.lcf_type == LcfInputType::Lca && mh.lca_confirmed {
            (
                mh.lcf_lo.map(|v| lbp / 2.0 - v),
                mh.lcf_hi.map(|v| lbp / 2.0 - v),
            )
        } else {
            (mh.lcf_lo, mh.lcf_hi)
        };
        let lcf = interp_manual(lookup_draft, mh.draft_lo, lcf_lo_eff, mh.draft_hi, lcf_hi_eff)
            .unwrap_or(f64::NAN);
        (disp, tpc, lcf, lcf, false)
    } else if let (Some(ld), Some(lt), Some(ll)) = (mh.legacy_disp, mh.legacy_tpc, mh.legacy_lcf) {
        if ld > 0.0 && lt > 0.0 && ll.is_finite() {
            (ld, lt, ll, lcf_midship_aft_pos(ll, lbp), true)
        } else {
            (f64::NAN, f64::NAN, f64::NAN, f64::NAN, false)
        }
    } else {
        (f64::NAN, f64::NAN, f64::NAN, f64::NAN, false)
    };

    if !disp.is_finite() || disp <= 0.0 || !tpc.is_finite() || tpc <= 0.0 || !lcf_survey.is_finite() {
        return Err(
            "Enter both lower & upper bounds (Draft, Disp, TPC, LCF/LCA) to interpolate."
                .to_string(),
        );
    }

    let (mct_p, mct_m, used_legacy_b2) = if has_b2 {
        let p_ord_err = match (mh.mct_p_d_lo, mh.mct_p_d_hi) {
            (Some(lo), Some(hi)) => {
                hi < lo || ((hi - lo).abs() < 1e-9 && (target_p - lo).abs() >= 1e-4)
            }
            _ => false,
        };
        let m_ord_err = match (mh.mct_m_d_lo, mh.mct_m_d_hi) {
            (Some(lo), Some(hi)) => {
                hi < lo || ((hi - lo).abs() < 1e-9 && (target_m - lo).abs() >= 1e-4)
            }
            _ => false,
        };
        if p_ord_err || m_ord_err {
            return Err(
                "Upper draft d2 must be greater than lower draft d1 (MTC +/-0.50m).".to_string(),
            );
        }
        let mp = interp_manual(
            target_p,
            mh.mct_p_d_lo,
            mh.mct_p_v_lo,
            mh.mct_p_d_hi,
            mh.mct_p_v_hi,
        )
        .unwrap_or(f64::NAN);
        let mm = interp_manual(
            target_m,
            mh.mct_m_d_lo,
            mh.mct_m_v_lo,
            mh.mct_m_d_hi,
            mh.mct_m_v_hi,
        )
        .unwrap_or(f64::NAN);
        (mp, mm, false)
    } else if let (Some(lp), Some(lm)) = (mh.legacy_mct_p, mh.legacy_mct_m) {
        if lp > 0.0 && lm > 0.0 {
            (lp, lm, true)
        } else {
            (f64::NAN, f64::NAN, false)
        }
    } else {
        (f64::NAN, f64::NAN, false)
    };

    if !mct_p.is_finite() || mct_p <= 0.0 || !mct_m.is_finite() || mct_m <= 0.0 {
        return Err(
            "Enter both lower & upper bounds for MTC +0.50m and MTC -0.50m.".to_string(),
        );
    }

    let dmz = mct_p - mct_m;
    let mtc_mean = (mct_m + mct_p) / 2.0;
    let lca_tag = if has_b1 && mh.lcf_type == LcfInputType::Lca && mh.lca_confirmed {
        " • LCA->LCF"
    } else {
        ""
    };
    let note = if used_legacy_b1 && used_legacy_b2 {
        format!("Manual (Legacy direct) @ {lookup_draft:.4}m")
    } else {
        format!("Manual Interp{lca_tag} @ {lookup_draft:.4}m")
    };

    Ok(SurveyHydroResult {
        disp,
        tpc,
        lcf_raw,
        lcf_survey,
        mct_m,
        mct_p,
        mtc_mean,
        dmz,
        note,
        clamped: false,
    })
}

fn resolve_mark_offset(
    vessel: &VesselParticulars,
    station: &str,
    requested: MarkSet,
) -> (Option<f64>, MarkSet) {
    let (a, b) = match station {
        "aft" => (vessel.marks.aft_a, vessel.marks.aft_b),
        "mid" => (vessel.marks.mid_a, vessel.marks.mid_b),
        _ => (vessel.marks.fwd_a, vessel.marks.fwd_b),
    };
    match requested {
        MarkSet::B => {
            if b.map(|v| v.is_finite()).unwrap_or(false) {
                (b, MarkSet::B)
            } else if a.map(|v| v.is_finite()).unwrap_or(false) {
                (a, MarkSet::A)
            } else {
                (None, MarkSet::B)
            }
        }
        MarkSet::A => {
            if a.map(|v| v.is_finite()).unwrap_or(false) {
                (a, MarkSet::A)
            } else if b.map(|v| v.is_finite()).unwrap_or(false) {
                (b, MarkSet::B)
            } else {
                (None, MarkSet::A)
            }
        }
    }
}

pub fn compute_survey_stage(
    vessel: &VesselParticulars,
    sv: &SurveyStageInput,
) -> SurveyStageResult {
    let lbp = vessel.lbp;
    if !(lbp.is_finite() && lbp > 0.0) {
        return err_stage(sv, None, "Enter valid LBP > 0 in Edit Vessel.".to_string());
    }

    let (aft_opt, aft_set) = resolve_mark_offset(vessel, "aft", sv.aft_mark);
    let (mid_opt, mid_set) = resolve_mark_offset(vessel, "mid", sv.mid_mark);
    let (fwd_opt, fwd_set) = resolve_mark_offset(vessel, "fwd", sv.fwd_mark);

    let mut missing = Vec::new();
    if fwd_opt.is_none() {
        missing.push(format!("FWD ({:?})", fwd_set));
    }
    if mid_opt.is_none() {
        missing.push(format!("MID ({:?})", mid_set));
    }
    if aft_opt.is_none() {
        missing.push(format!("AFT ({:?})", aft_set));
    }
    if !missing.is_empty() {
        return err_stage(
            sv,
            None,
            format!(
                "Enter valid mark offset for {} in Edit Vessel.",
                missing.join(", ")
            ),
        );
    }

    let aft_offset = aft_opt.unwrap();
    let mid_offset = mid_opt.unwrap();
    let fwd_offset = fwd_opt.unwrap();

    let mid_mark_pos = lbp / 2.0 + mid_offset;
    let aft_mark_pos = lbp + aft_offset;
    if !(fwd_offset < mid_mark_pos && mid_mark_pos < aft_mark_pos) {
        return err_stage(
            sv,
            None,
            "Mark offsets must be ordered Forward < Midships < Aft.".to_string(),
        );
    }

    let geom_lbm = aft_mark_pos - fwd_offset;
    let mut lbm = geom_lbm;
    if fwd_set == aft_set {
        let entered = if fwd_set == MarkSet::B {
            vessel.marks.lbm_b
        } else {
            vessel.marks.lbm_a
        };
        if let Some(entered_lbm) = entered {
            if !(entered_lbm.is_finite() && entered_lbm > 0.0) {
                return err_stage(sv, None, "LBM must be > 0.".to_string());
            }
            if (entered_lbm - geom_lbm).abs() > 0.01 + 1e-9 {
                return err_stage(
                    sv,
                    None,
                    format!(
                        "LBM ({entered_lbm:.3}m) differs from geometric LBM ({geom_lbm:.3}m) by > 0.01m."
                    ),
                );
            }
            lbm = entered_lbm;
        }
    }

    let (Some(ap), Some(as_), Some(mp), Some(ms), Some(fp), Some(fs)) =
        (sv.ap, sv.as_, sv.mp, sv.ms, sv.fp, sv.fs)
    else {
        return err_stage(sv, None, "Enter all 6 observed draughts (> 0 m).".to_string());
    };
    if ![ap, as_, mp, ms, fp, fs]
        .iter()
        .all(|v| v.is_finite() && *v > 0.0)
    {
        return err_stage(sv, None, "Enter all 6 observed draughts (> 0 m).".to_string());
    }

    let aft_obs = (ap + as_) / 2.0;
    let mid_obs = (mp + ms) / 2.0;
    let fwd_obs = (fp + fs) / 2.0;
    let apparent_trim = aft_obs - fwd_obs;
    let slope = apparent_trim / lbm;

    let aft_corr = -slope * aft_offset;
    let mid_corr = -slope * mid_offset;
    let fwd_corr = -slope * fwd_offset;
    let aft = aft_obs + aft_corr;
    let mid = mid_obs + mid_corr;
    let fwd = fwd_obs + fwd_corr;

    let true_trim = aft - fwd;
    let end_mean = (fwd + aft) / 2.0;
    let mean_of_means = (end_mean + mid) / 2.0;
    let quarter_mean = (mean_of_means + mid) / 2.0;
    let hog_sag = mid - end_mean;

    let keel = vessel.keel_thickness;
    if !keel.is_finite() || keel < 0.0 {
        return err_stage(sv, None, "Keel thickness must be >= 0.".to_string());
    }
    let lookup_draft = quarter_mean - keel;
    if lookup_draft <= 0.0 {
        return err_stage(sv, None, "Keel thickness exceeds QM draught.".to_string());
    }

    let geom = SurveyGeometry {
        lbp,
        lbm,
        aft_obs,
        mid_obs,
        fwd_obs,
        aft_corr,
        mid_corr,
        fwd_corr,
        aft,
        mid,
        fwd,
        apparent_trim,
        true_trim,
        mean_of_means,
        quarter_mean,
        hog_sag,
        lookup_draft,
    };

    let hydro = match sv.hydro_mode {
        HydroMode::Manual => match evaluate_manual_hydro(&sv.manual_hydro, lookup_draft, lbp) {
            Ok(h) => h,
            Err(e) => return err_stage(sv, Some(geom), e),
        },
        HydroMode::Csv => {
            let Some(fh) = HydroTable::from_rows(&vessel.hydrostatics) else {
                return err_stage(
                    sv,
                    Some(geom),
                    "Import/enter at least 2 hydrostatic rows in Edit Vessel.".to_string(),
                );
            };
            if fh.rows.len() < 2 {
                return err_stage(
                    sv,
                    Some(geom),
                    "Import/enter at least 2 hydrostatic rows in Edit Vessel.".to_string(),
                );
            }
            let c = fh.lookup(lookup_draft).unwrap();
            let lo = fh.lookup(lookup_draft - 0.5).unwrap();
            let hi = fh.lookup(lookup_draft + 0.5).unwrap();
            let Some(disp) = c.disp.filter(|d| d.is_finite() && *d > 0.0) else {
                return err_stage(
                    sv,
                    Some(geom),
                    "Hydrostatic table requires valid Displacement column (Disp > 0).".to_string(),
                );
            };
            let lcf_survey = lcf_midship_aft_pos(c.lcf, lbp);
            let mtc_span = hi.draft - lo.draft;
            let dmz = if mtc_span > 1e-6 {
                (hi.mtc - lo.mtc) / mtc_span
            } else {
                let (ra, rb) = if lookup_draft <= fh.min_draft {
                    (&fh.rows[0], &fh.rows[1])
                } else {
                    (&fh.rows[fh.rows.len() - 2], &fh.rows[fh.rows.len() - 1])
                };
                let seg_span = rb.draft - ra.draft;
                if seg_span > 1e-6 {
                    (rb.mtc - ra.mtc) / seg_span
                } else {
                    0.0
                }
            };
            let out_of_range =
                (lookup_draft - 0.5 < fh.min_draft - 1e-4) || (lookup_draft + 0.5 > fh.max_draft + 1e-4);
            let note = if out_of_range {
                format!("Table ({:.2}-{:.2}m • clamped)", fh.min_draft, fh.max_draft)
            } else {
                format!("Table ({} rows) @ {:.3}m", fh.rows.len(), lookup_draft)
            };
            SurveyHydroResult {
                disp,
                tpc: c.tpc,
                lcf_raw: c.lcf,
                lcf_survey,
                mct_m: lo.mtc,
                mct_p: hi.mtc,
                mtc_mean: c.mtc,
                dmz,
                note,
                clamped: out_of_range,
            }
        }
    };

    let ref_dens = vessel.ref_dens;
    let dock_dens = sv.dock_dens.unwrap_or(0.0);
    if !(ref_dens.is_finite() && ref_dens > 0.0) {
        return err_stage(sv, Some(geom), "Table water density must be > 0.".to_string());
    }
    if !(dock_dens.is_finite() && dock_dens > 0.0) {
        return err_stage(
            sv,
            Some(geom),
            "Enter Dock Water Density > 0 (e.g. 1.025).".to_string(),
        );
    }

    let d = &sv.deductibles;
    if [d.bw, d.fw, d.hsfo, d.vlsfo, d.lsmgo, d.lo, d.other]
        .iter()
        .any(|v| !v.is_finite() || *v < 0.0)
    {
        return err_stage(sv, Some(geom), "Deductions must be >= 0.".to_string());
    }
    let deductibles_total = d.total();

    let first_trim_corr = (100.0 * true_trim * hydro.tpc * hydro.lcf_survey) / lbp;
    let second_trim_corr = (50.0 * true_trim * true_trim * hydro.dmz) / lbp;
    let trim_corr_disp = hydro.disp + first_trim_corr + second_trim_corr;
    let corrected_disp = trim_corr_disp * (dock_dens / ref_dens);
    let density_corr = corrected_disp - trim_corr_disp;
    let net_disp = corrected_disp - deductibles_total;

    let dwt = if vessel.lightship.is_finite() && vessel.lightship > 0.0 {
        Some(corrected_disp - vessel.lightship)
    } else {
        None
    };
    let cargo_on_board = match dwt {
        Some(dwt_val) if vessel.constant.is_finite() => {
            Some(dwt_val - deductibles_total - vessel.constant)
        }
        _ => None,
    };

    SurveyStageResult {
        valid: true,
        error: None,
        date: sv.date.clone(),
        geom: Some(geom),
        hydro: Some(hydro),
        dock_dens,
        ref_dens,
        deductibles: sv.deductibles.clone(),
        deductibles_total,
        first_trim_corr,
        second_trim_corr,
        trim_corr_disp,
        density_corr,
        corrected_disp,
        net_disp,
        dwt,
        cargo_on_board,
    }
}

pub fn recompute_all_surveys(
    vessel: &VesselParticulars,
    initial_in: &SurveyStageInput,
    intermediate_in: &SurveyStageInput,
    final_in: &SurveyStageInput,
    compare_pair: ComparePair,
) -> AllSurveysResult {
    let s0 = compute_survey_stage(vessel, initial_in);
    let s1 = compute_survey_stage(vessel, intermediate_in);
    let s2 = compute_survey_stage(vessel, final_in);

    let pair_end_idx = match compare_pair {
        ComparePair::InitialToIntermediate => 1u32,
        ComparePair::InitialToFinal => 2u32,
    };
    let end_stage = if pair_end_idx == 1 { &s1 } else { &s2 };
    let end_name = if pair_end_idx == 1 {
        "Intermediate"
    } else {
        "Final"
    };

    let mut loaded_cargo: Option<f64> = None;
    let mut source_label = String::new();
    let mut active_stage_for_trim = pair_end_idx;
    let mut from_compare = false;

    if s0.valid && end_stage.valid {
        loaded_cargo = Some(end_stage.net_disp - s0.net_disp);
        source_label = format!("{end_name} - Initial Net Disp");
        active_stage_for_trim = pair_end_idx;
        from_compare = true;
    } else if s0.valid && s2.valid {
        loaded_cargo = Some(s2.net_disp - s0.net_disp);
        source_label = "Final - Initial Net Disp".to_string();
        active_stage_for_trim = 2;
        from_compare = true;
    } else if s0.valid && s1.valid {
        loaded_cargo = Some(s1.net_disp - s0.net_disp);
        source_label = "Intermediate - Initial Net Disp".to_string();
        active_stage_for_trim = 1;
        from_compare = true;
    } else if let Some(cob) = s2.cargo_on_board.filter(|_| s2.valid) {
        loaded_cargo = Some(cob.max(0.0));
        source_label = "Final Cargo on Board".to_string();
        active_stage_for_trim = 2;
    } else if let Some(cob) = s1.cargo_on_board.filter(|_| s1.valid) {
        loaded_cargo = Some(cob.max(0.0));
        source_label = "Intermediate Cargo on Board".to_string();
        active_stage_for_trim = 1;
    } else if let Some(cob) = s0.cargo_on_board.filter(|_| s0.valid) {
        loaded_cargo = Some(cob.max(0.0));
        source_label = "Initial Cargo on Board".to_string();
        active_stage_for_trim = 0;
    } else if s2.valid {
        active_stage_for_trim = 2;
    } else if s1.valid {
        active_stage_for_trim = 1;
    } else if s0.valid {
        active_stage_for_trim = 0;
    }

    let is_discharging = from_compare && loaded_cargo.map(|v| v < 0.0).unwrap_or(false);
    let remaining_cargo = match (vessel.target_cargo, loaded_cargo) {
        (Some(t), Some(l)) if t.is_finite() && l.is_finite() => Some(t - l.abs()),
        _ => None,
    };

    AllSurveysResult {
        initial: s0,
        intermediate: s1,
        final_stage: s2,
        loaded_cargo,
        is_discharging,
        source_label,
        target_cargo: vessel.target_cargo,
        remaining_cargo,
        active_stage_for_trim,
    }
}
