use crate::types::{
    AllSurveysResult, ComparePair, Language, SurveyPdfBannerItem, SurveyPdfLedgerItem,
    SurveyPdfObservedRow, SurveyPdfReport, SurveyPdfSignature, SurveyStageInput, SurveyStageResult,
    VesselParticulars,
};

fn fmt_opt(v: Option<f64>, dec: usize) -> String {
    match v {
        Some(x) if x.is_finite() => format!("{x:.dec$}"),
        _ => "-".to_string(),
    }
}

fn fmt_comma(v: f64, dec: usize) -> String {
    if !v.is_finite() {
        return "-".to_string();
    }
    let sign = if v < 0.0 { "-" } else { "" };
    let abs_str = format!("{:.dec$}", v.abs());
    let mut parts = abs_str.split('.');
    let int_part = parts.next().unwrap_or("0");
    let frac_part = parts.next();

    let mut rev_grouped = String::new();
    for (i, ch) in int_part.chars().rev().enumerate() {
        if i > 0 && i % 3 == 0 {
            rev_grouped.push(',');
        }
        rev_grouped.push(ch);
    }
    let grouped: String = rev_grouped.chars().rev().collect();
    match frac_part {
        Some(f) if dec > 0 => format!("{sign}{grouped}.{f}"),
        _ => format!("{sign}{grouped}"),
    }
}

fn fmt_signed(v: f64, dec: usize) -> String {
    if !v.is_finite() {
        return "-".to_string();
    }
    if v >= 0.0 {
        format!("+{:.dec$}", v)
    } else {
        format!("{:.dec$}", v)
    }
}

#[allow(clippy::too_many_arguments)]
pub fn build_survey_pdf_report(
    vessel: &VesselParticulars,
    init_in: &SurveyStageInput,
    end_in: &SurveyStageInput,
    all: &AllSurveysResult,
    compare_pair: ComparePair,
    is_compare: bool,
    single_stage_idx: u32,
    remark: &str,
    lang: Language,
) -> SurveyPdfReport {
    let vi = lang == Language::Vi;
    let end_is_inter = compare_pair == ComparePair::InitialToIntermediate;
    let end_label = if end_is_inter {
        if vi { "Trung gian" } else { "Intermediate" }
    } else if vi {
        "Sau (Final)"
    } else {
        "Final"
    };

    let s0 = &all.initial;
    let s_end: &SurveyStageResult = if is_compare {
        if end_is_inter {
            &all.intermediate
        } else {
            &all.final_stage
        }
    } else {
        match single_stage_idx {
            0 => &all.initial,
            1 => &all.intermediate,
            _ => &all.final_stage,
        }
    };

    let stage_ref = if is_compare { s0 } else { s_end };
    let end_ref = s_end;

    let title = if vi {
        "BAO CAO GIAM DINH MON NUOC (DRAFT SURVEY)"
    } else {
        "DRAFT SURVEY REPORT"
    }
    .to_string();

    let port_val = if !vessel.pol.trim().is_empty() {
        vessel.pol.trim().to_string()
    } else if !vessel.pod.trim().is_empty() {
        vessel.pod.trim().to_string()
    } else {
        "-".to_string()
    };
    let date_val = if !end_ref.date.trim().is_empty() {
        end_ref.date.trim().to_string()
    } else if !stage_ref.date.trim().is_empty() {
        stage_ref.date.trim().to_string()
    } else {
        "-".to_string()
    };

    let banner = vec![
        SurveyPdfBannerItem {
            label: if vi { "TEN TAU" } else { "VESSEL" }.to_string(),
            value: if vessel.name.is_empty() {
                "-".to_string()
            } else {
                vessel.name.clone()
            },
        },
        SurveyPdfBannerItem {
            label: "IMO".to_string(),
            value: if vessel.imo.is_empty() {
                "-".to_string()
            } else {
                vessel.imo.clone()
            },
        },
        SurveyPdfBannerItem {
            label: if vi { "CANG" } else { "PORT" }.to_string(),
            value: port_val,
        },
        SurveyPdfBannerItem {
            label: if vi { "NGAY" } else { "DATE" }.to_string(),
            value: date_val,
        },
    ];

    let info_strip = vec![
        SurveyPdfBannerItem {
            label: if vi { "HANG HOA" } else { "CARGO" }.to_string(),
            value: if vessel.cargo_desc.is_empty() {
                "-".to_string()
            } else {
                vessel.cargo_desc.clone()
            },
        },
        SurveyPdfBannerItem {
            label: "LBP".to_string(),
            value: format!("{:.2} m", vessel.lbp),
        },
        SurveyPdfBannerItem {
            label: if vi { "TAU KHONG" } else { "LIGHTSHIP" }.to_string(),
            value: format!("{} mt", fmt_comma(vessel.lightship, 1)),
        },
        SurveyPdfBannerItem {
            label: if vi { "HANG SO" } else { "CONSTANT" }.to_string(),
            value: format!("{} mt", fmt_comma(vessel.constant, 1)),
        },
    ];

    let fmt_opt_signed = |v: Option<f64>, dec: usize| -> String {
        match v {
            Some(x) if x.is_finite() => fmt_signed(x, dec),
            _ => "-".to_string(),
        }
    };

    let obs_row = |station: &str,
                   i_p: Option<f64>,
                   i_s: Option<f64>,
                   i_m: Option<f64>,
                   i_dc: Option<f64>,
                   e_p: Option<f64>,
                   e_s: Option<f64>,
                   e_m: Option<f64>,
                   e_dc: Option<f64>| SurveyPdfObservedRow {
        station: station.to_string(),
        init_port: fmt_opt(i_p, 3),
        init_stbd: fmt_opt(i_s, 3),
        init_mean: fmt_opt(i_m, 3),
        init_corr: fmt_opt_signed(i_dc, 4),
        end_port: fmt_opt(e_p, 3),
        end_stbd: fmt_opt(e_s, 3),
        end_mean: fmt_opt(e_m, 3),
        end_corr: fmt_opt_signed(e_dc, 4),
    };

    let g0 = stage_ref.geom.as_ref();
    let ge = end_ref.geom.as_ref();

    let observed_rows = vec![
        obs_row(
            "FWD",
            init_in.fp,
            init_in.fs,
            g0.map(|g| g.fwd_obs),
            g0.map(|g| g.fwd_corr),
            end_in.fp,
            end_in.fs,
            ge.map(|g| g.fwd_obs),
            ge.map(|g| g.fwd_corr),
        ),
        obs_row(
            "MID",
            init_in.mp,
            init_in.ms,
            g0.map(|g| g.mid_obs),
            g0.map(|g| g.mid_corr),
            end_in.mp,
            end_in.ms,
            ge.map(|g| g.mid_obs),
            ge.map(|g| g.mid_corr),
        ),
        obs_row(
            "AFT",
            init_in.ap,
            init_in.as_,
            g0.map(|g| g.aft_obs),
            g0.map(|g| g.aft_corr),
            end_in.ap,
            end_in.as_,
            ge.map(|g| g.aft_obs),
            ge.map(|g| g.aft_corr),
        ),
    ];

    let row = |lbl: &str, c1: String, c2: String, tone: &str| SurveyPdfLedgerItem {
        item_type: "row".to_string(),
        label: lbl.to_string(),
        col1: c1,
        col2: c2,
        tone: tone.to_string(),
    };
    let band = |lbl: &str| SurveyPdfLedgerItem {
        item_type: "band".to_string(),
        label: lbl.to_string(),
        col1: String::new(),
        col2: String::new(),
        tone: "none".to_string(),
    };

    let val_or = |r: &SurveyStageResult, f: fn(&SurveyStageResult) -> String| -> String {
        if r.valid { f(r) } else { "-".to_string() }
    };

    let calc_rows = vec![
        band(if vi { "HINH HOC & MON NUOC HIEU CHINH" } else { "DRAFT GEOMETRY (CORRECTED)" }),
        row(
            if vi { "Mon mui hieu chinh (FWD)" } else { "Corrected FWD" },
            val_or(stage_ref, |r| format!("{:.3} m", r.geom.as_ref().unwrap().fwd)),
            val_or(end_ref, |r| format!("{:.3} m", r.geom.as_ref().unwrap().fwd)),
            "none",
        ),
        row(
            if vi { "Mon giua hieu chinh (MID)" } else { "Corrected MID" },
            val_or(stage_ref, |r| format!("{:.3} m", r.geom.as_ref().unwrap().mid)),
            val_or(end_ref, |r| format!("{:.3} m", r.geom.as_ref().unwrap().mid)),
            "none",
        ),
        row(
            if vi { "Mon lai hieu chinh (AFT)" } else { "Corrected AFT" },
            val_or(stage_ref, |r| format!("{:.3} m", r.geom.as_ref().unwrap().aft)),
            val_or(end_ref, |r| format!("{:.3} m", r.geom.as_ref().unwrap().aft)),
            "none",
        ),
        row(
            "Quarter Mean (QM)",
            val_or(stage_ref, |r| format!("{:.4} m", r.geom.as_ref().unwrap().quarter_mean)),
            val_or(end_ref, |r| format!("{:.4} m", r.geom.as_ref().unwrap().quarter_mean)),
            "subtle",
        ),
        row(
            if vi { "Do chui thuc (True Trim)" } else { "True Trim" },
            val_or(stage_ref, |r| format!("{} m", fmt_signed(r.geom.as_ref().unwrap().true_trim, 3))),
            val_or(end_ref, |r| format!("{} m", fmt_signed(r.geom.as_ref().unwrap().true_trim, 3))),
            "none",
        ),
        row(
            "Hog / Sag",
            val_or(stage_ref, |r| format!("{} m", fmt_signed(r.geom.as_ref().unwrap().hog_sag, 3))),
            val_or(end_ref, |r| format!("{} m", fmt_signed(r.geom.as_ref().unwrap().hog_sag, 3))),
            "none",
        ),
        band(if vi { "THUY TINH & HIEU CHINH" } else { "HYDROSTATICS & CORRECTIONS" }),
        row(
            "Table Disp (Even Keel)",
            val_or(stage_ref, |r| format!("{} mt", fmt_comma(r.hydro.as_ref().unwrap().disp, 2))),
            val_or(end_ref, |r| format!("{} mt", fmt_comma(r.hydro.as_ref().unwrap().disp, 2))),
            "none",
        ),
        row(
            "TPC (t/cm)",
            val_or(stage_ref, |r| {
                let h = r.hydro.as_ref().unwrap();
                format!("{:.2} t/cm", h.tpc)
            }),
            val_or(end_ref, |r| {
                let h = r.hydro.as_ref().unwrap();
                format!("{:.2} t/cm", h.tpc)
            }),
            "none",
        ),
        row(
            "LCF (m)",
            val_or(stage_ref, |r| {
                let h = r.hydro.as_ref().unwrap();
                format!("{} m", fmt_signed(h.lcf_survey, 2))
            }),
            val_or(end_ref, |r| {
                let h = r.hydro.as_ref().unwrap();
                format!("{} m", fmt_signed(h.lcf_survey, 2))
            }),
            "none",
        ),
        row(
            "MTC +0.5m (t·m/cm)",
            val_or(stage_ref, |r| fmt_comma(r.hydro.as_ref().unwrap().mct_p, 1)),
            val_or(end_ref, |r| fmt_comma(r.hydro.as_ref().unwrap().mct_p, 1)),
            "none",
        ),
        row(
            "MTC -0.5m (t·m/cm)",
            val_or(stage_ref, |r| fmt_comma(r.hydro.as_ref().unwrap().mct_m, 1)),
            val_or(end_ref, |r| fmt_comma(r.hydro.as_ref().unwrap().mct_m, 1)),
            "none",
        ),
        row(
            "Diff of MTC (±0.50m)",
            val_or(stage_ref, |r| format!("{:.2}", r.hydro.as_ref().unwrap().dmz)),
            val_or(end_ref, |r| format!("{:.2}", r.hydro.as_ref().unwrap().dmz)),
            "none",
        ),
        row(
            "1st Trim Corr (FTC)",
            val_or(stage_ref, |r| format!("{} mt", fmt_signed(r.first_trim_corr, 2))),
            val_or(end_ref, |r| format!("{} mt", fmt_signed(r.first_trim_corr, 2))),
            "none",
        ),
        row(
            "2nd Trim Corr (STC)",
            val_or(stage_ref, |r| format!("{} mt", fmt_signed(r.second_trim_corr, 2))),
            val_or(end_ref, |r| format!("{} mt", fmt_signed(r.second_trim_corr, 2))),
            "none",
        ),
        row(
            "Trim-Corr Disp",
            val_or(stage_ref, |r| format!("{} mt", fmt_comma(r.trim_corr_disp, 2))),
            val_or(end_ref, |r| format!("{} mt", fmt_comma(r.trim_corr_disp, 2))),
            "none",
        ),
        row(
            "Dock Density",
            val_or(stage_ref, |r| format!("{:.4}", r.dock_dens)),
            val_or(end_ref, |r| format!("{:.4}", r.dock_dens)),
            "none",
        ),
        row(
            "Density Correction",
            val_or(stage_ref, |r| format!("{} mt", fmt_signed(r.density_corr, 2))),
            val_or(end_ref, |r| format!("{} mt", fmt_signed(r.density_corr, 2))),
            "none",
        ),
        row(
            "Final Displacement",
            val_or(stage_ref, |r| format!("{} mt", fmt_comma(r.corrected_disp, 2))),
            val_or(end_ref, |r| format!("{} mt", fmt_comma(r.corrected_disp, 2))),
            "strong",
        ),
    ];

    let deduct_rows = vec![
        band(if vi { "KHAU TRU (DEDUCTIBLES)" } else { "DEDUCTIBLES (MT)" }),
        row(
            "Ballast Water (BW)",
            fmt_comma(stage_ref.deductibles.bw, 1),
            fmt_comma(end_ref.deductibles.bw, 1),
            "none",
        ),
        row(
            "Fresh Water (FW)",
            fmt_comma(stage_ref.deductibles.fw, 1),
            fmt_comma(end_ref.deductibles.fw, 1),
            "none",
        ),
        row(
            "HSFO",
            fmt_comma(stage_ref.deductibles.hsfo, 1),
            fmt_comma(end_ref.deductibles.hsfo, 1),
            "none",
        ),
        row(
            "VLSFO",
            fmt_comma(stage_ref.deductibles.vlsfo, 1),
            fmt_comma(end_ref.deductibles.vlsfo, 1),
            "none",
        ),
        row(
            "LSMGO",
            fmt_comma(stage_ref.deductibles.lsmgo, 1),
            fmt_comma(end_ref.deductibles.lsmgo, 1),
            "none",
        ),
        row(
            "Lube Oil (LO)",
            fmt_comma(stage_ref.deductibles.lo, 1),
            fmt_comma(end_ref.deductibles.lo, 1),
            "none",
        ),
        row(
            "Other / Slops",
            fmt_comma(stage_ref.deductibles.other, 1),
            fmt_comma(end_ref.deductibles.other, 1),
            "none",
        ),
        row(
            "Total Deductibles",
            format!("{} mt", fmt_comma(stage_ref.deductibles_total, 2)),
            format!("{} mt", fmt_comma(end_ref.deductibles_total, 2)),
            "subtle",
        ),
    ];

    let cargo_str = match all.loaded_cargo {
        Some(c) if c.is_finite() => format!("{} mt", fmt_comma(c, 2)),
        _ => "-".to_string(),
    };
    let rem_str = match all.remaining_cargo {
        Some(r) if r.is_finite() => format!("{} mt", fmt_comma(r, 2)),
        _ => "-".to_string(),
    };
    let ls_str = if vessel.lightship.is_finite() && vessel.lightship > 0.0 {
        format!("{} mt", fmt_comma(vessel.lightship, 2))
    } else {
        "-".to_string()
    };
    let const_str = if vessel.constant.is_finite() {
        format!("{} mt", fmt_comma(vessel.constant, 2))
    } else {
        "-".to_string()
    };
    let fmt_opt_mt = |v: Option<f64>| -> String {
        match v {
            Some(x) if x.is_finite() => format!("{} mt", fmt_comma(x, 2)),
            _ => "-".to_string(),
        }
    };

    let result_rows = vec![
        band(if vi { "KET QUA GIAM DINH" } else { "SURVEY SUMMARY" }),
        row(
            "Net Displacement",
            val_or(stage_ref, |r| format!("{} mt", fmt_comma(r.net_disp, 2))),
            val_or(end_ref, |r| format!("{} mt", fmt_comma(r.net_disp, 2))),
            "subtle",
        ),
        row(
            if vi { "Tau khong (Light Weight)" } else { "Light Weight (Lightship)" },
            ls_str.clone(),
            if is_compare { ls_str } else { String::new() },
            "none",
        ),
        row(
            if vi { "Trong tai (DW / DWT)" } else { "Deadweight (DW / DWT)" },
            if stage_ref.valid { fmt_opt_mt(stage_ref.dwt) } else { "-".to_string() },
            if end_ref.valid { fmt_opt_mt(end_ref.dwt) } else { "-".to_string() },
            "none",
        ),
        row(
            if vi { "Hang so (Constant)" } else { "Constant (Const)" },
            const_str.clone(),
            if is_compare { const_str } else { String::new() },
            "none",
        ),
        row(
            if vi { "Hang tren tau (Cargo on Board)" } else { "Cargo on Board" },
            if stage_ref.valid { fmt_opt_mt(stage_ref.cargo_on_board) } else { "-".to_string() },
            if end_ref.valid { fmt_opt_mt(end_ref.cargo_on_board) } else { "-".to_string() },
            "subtle",
        ),
        row(
            if all.is_discharging {
                if vi { "Hang da do (Discharged)" } else { "Cargo Discharged" }
            } else if vi {
                "Hang da xep (Loaded)"
            } else {
                "Cargo Loaded"
            },
            cargo_str,
            String::new(),
            "strong",
        ),
        row(
            if vi { "Con lai theo B/L" } else { "Remaining vs B/L" },
            rem_str,
            String::new(),
            "none",
        ),
    ];

    SurveyPdfReport {
        title,
        is_compare,
        end_col_label: end_label.to_string(),
        banner,
        info_strip,
        observed_rows,
        observed_note: format!(
            "Ref Density {:.3} | Keel {:.3} m | Source: {}",
            vessel.ref_dens, vessel.keel_thickness, all.source_label
        ),
        calc_rows,
        deduct_rows,
        result_rows,
        remark: remark.to_string(),
        signatures: vec![
            SurveyPdfSignature {
                label: if vi { "Thuyen truong / Dai pho" } else { "Master / Chief Officer" }
                    .to_string(),
                name: String::new(),
                date: end_ref.date.clone(),
            },
            SurveyPdfSignature {
                label: if vi { "Giam dinh vien" } else { "Marine Surveyor" }.to_string(),
                name: String::new(),
                date: end_ref.date.clone(),
            },
        ],
        page_footer: "Mariner's Draft & Trim v4.0 (Rust Native) • Page 1 of 1".to_string(),
    }
}

pub fn format_survey_text_report(report: &SurveyPdfReport) -> String {
    let mut lines = Vec::new();
    lines.push(format!("=== {} ===", report.title));
    let b: Vec<String> = report
        .banner
        .iter()
        .map(|i| format!("{}: {}", i.label, i.value))
        .collect();
    lines.push(b.join(" | "));
    let inf: Vec<String> = report
        .info_strip
        .iter()
        .map(|i| format!("{}: {}", i.label, i.value))
        .collect();
    lines.push(inf.join(" | "));
    lines.push(String::new());
    lines.push("--- OBSERVED DRAFTS & PERP. CORRECTION ---".to_string());
    for r in &report.observed_rows {
        if report.is_compare {
            lines.push(format!(
                "{}: Init P {} / S {} / M {} (ΔCorr {}) | {} P {} / S {} / M {} (ΔCorr {})",
                r.station,
                r.init_port,
                r.init_stbd,
                r.init_mean,
                r.init_corr,
                report.end_col_label,
                r.end_port,
                r.end_stbd,
                r.end_mean,
                r.end_corr
            ));
        } else {
            lines.push(format!(
                "{}: P {} / S {} | Mean {} | ΔCorr {}",
                r.station, r.init_port, r.init_stbd, r.init_mean, r.init_corr
            ));
        }
    }
    for section in [&report.calc_rows, &report.deduct_rows, &report.result_rows] {
        for item in section {
            if item.item_type == "band" {
                lines.push(format!("\n--- {} ---", item.label));
            } else if item.col2.is_empty() {
                lines.push(format!("{:<26}: {}", item.label, item.col1));
            } else {
                lines.push(format!("{:<26}: {} | {}", item.label, item.col1, item.col2));
            }
        }
    }
    if !report.remark.trim().is_empty() {
        lines.push(format!("\nRemarks: {}", report.remark));
    }
    lines.join("\n")
}
