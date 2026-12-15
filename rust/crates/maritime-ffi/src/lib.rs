use maritime_core::{
    build_generated_holds, build_survey_pdf_report, build_trimming_table, compute_loadable,
    format_survey_text_report, lookup_trim_table, mv_meridian_demo, parse_and_analyze_hydro_csv,
    preview_hydro_csv, recompute_all_surveys, solve_cargo_trimming, vessel_preset,
    AllSurveysResult, ComparePair, CsvMapping, HydroTable, Language, LoadableRequest,
    SurveyPdfReport, SurveyPdfSignature, SurveyStageInput, TrimmingRequest, VesselParticulars,
};
use maritime_pdf::render_survey_pdf_bytes;
use serde::{Deserialize, Serialize};

uniffi::setup_scaffolding!();

#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum MaritimeFfiError {
    #[error("Invalid JSON input: {reason}")]
    InvalidInput { reason: String },
    #[error("Calculation error: {reason}")]
    Calculation { reason: String },
    #[error("Serialization error: {reason}")]
    Serialization { reason: String },
}

fn parse_json<T: for<'de> Deserialize<'de>>(s: &str) -> Result<T, MaritimeFfiError> {
    serde_json::from_str(s).map_err(|e| MaritimeFfiError::InvalidInput {
        reason: e.to_string(),
    })
}

fn to_json<T: Serialize>(v: &T) -> Result<String, MaritimeFfiError> {
    serde_json::to_string(v).map_err(|e| MaritimeFfiError::Serialization {
        reason: e.to_string(),
    })
}

fn parse_lang(lang_code: &str) -> Language {
    if lang_code.eq_ignore_ascii_case("vi") {
        Language::Vi
    } else {
        Language::En
    }
}

fn parse_compare_pair(code: &str) -> ComparePair {
    if code == "0-1" || code.eq_ignore_ascii_case("intermediate") {
        ComparePair::InitialToIntermediate
    } else {
        ComparePair::InitialToFinal
    }
}

#[derive(Deserialize)]
struct AllSurveysEnvelope {
    vessel: VesselParticulars,
    surveys: [SurveyStageInput; 3],
    compare_pair: String,
}

#[derive(Deserialize)]
struct TrimmingEnvelope {
    vessel: VesselParticulars,
    request: TrimmingRequest,
}

#[derive(Deserialize)]
struct LoadableEnvelope {
    vessel: VesselParticulars,
    request: LoadableRequest,
}

#[derive(Deserialize)]
struct ReportEnvelope {
    vessel: VesselParticulars,
    surveys: [SurveyStageInput; 3],
    compare_pair: String,
    is_compare: bool,
    single_stage_idx: u32,
    remark: String,
    lang: String,
    #[serde(default)]
    signatures: Option<Vec<SurveyPdfSignature>>,
}

#[derive(Deserialize)]
struct CsvAnalyzeEnvelope {
    raw_text: String,
    has_header: bool,
    mapping: CsvMapping,
    vessel_lbp: Option<f64>,
}

/// Returns the Rust engine version string.
#[uniffi::export]
pub fn maritime_engine_version() -> String {
    env!("CARGO_PKG_VERSION").to_string()
}

/// Returns a complete default vessel preset bundle (2..=12 holds) as JSON.
#[uniffi::export]
pub fn get_vessel_preset_json(hold_count: u32) -> Result<String, MaritimeFfiError> {
    let bundle = vessel_preset(hold_count as usize);
    to_json(&bundle)
}

/// Returns the built-in MV Meridian demo survey bundle (9,800.92 t) as JSON.
#[uniffi::export]
pub fn get_mv_meridian_demo_json() -> Result<String, MaritimeFfiError> {
    let bundle = mv_meridian_demo();
    to_json(&bundle)
}

/// Computes Initial, Intermediate, and Final Draft Surveys + Cargo Loaded & Remaining B/L.
#[uniffi::export]
pub fn compute_all_surveys_json(input_json: String) -> Result<String, MaritimeFfiError> {
    let env: AllSurveysEnvelope = parse_json(&input_json)?;
    let pair = parse_compare_pair(&env.compare_pair);
    let res: AllSurveysResult = recompute_all_surveys(
        &env.vessel,
        &env.surveys[0],
        &env.surveys[1],
        &env.surveys[2],
        pair,
    );
    to_json(&res)
}

/// Builds the full Even-Keel Trimming Table for the given VesselParticulars JSON.
#[uniffi::export]
pub fn build_trimming_table_json(vessel_json: String) -> Result<String, MaritimeFfiError> {
    let vessel: VesselParticulars = parse_json(&vessel_json)?;
    let table = build_trimming_table(
        &vessel.hydrostatics,
        vessel.lbp,
        vessel.table_unit_mt,
        &vessel.holds,
        vessel.lcf_keep_ap,
    )
    .ok_or_else(|| MaritimeFfiError::Calculation {
        reason: "Insufficient hydrostatic data or invalid LBP to build Trimming Table.".to_string(),
    })?;
    to_json(&table)
}

/// Live QM Draft lookup returning full-resolution hydrostatics + per-hold ΔdA/ΔdF/ΔTrim.
#[uniffi::export]
pub fn lookup_trim_table_at_draft_json(
    vessel_json: String,
    target_draft: f64,
) -> Result<String, MaritimeFfiError> {
    let vessel: VesselParticulars = parse_json(&vessel_json)?;
    let table = HydroTable::from_rows(&vessel.hydrostatics).ok_or_else(|| {
        MaritimeFfiError::Calculation {
            reason: "No valid hydrostatic rows available.".to_string(),
        }
    })?;
    let res = lookup_trim_table(
        &table,
        vessel.lbp,
        vessel.table_unit_mt,
        &vessel.holds,
        vessel.lcf_keep_ap,
        target_draft,
    )
    .ok_or_else(|| MaritimeFfiError::Calculation {
        reason: "Unable to interpolate trimming table at requested draft.".to_string(),
    })?;
    to_json(&res)
}

/// Generates evenly spaced holds (2..=12) across -34%..+34% LBP for Auto-Space LCG or new vessels.
#[uniffi::export]
pub fn generate_holds_json(
    hold_count: u32,
    lbp: f64,
    default_cap_m3: f64,
) -> Result<String, MaritimeFfiError> {
    let holds = build_generated_holds(hold_count as usize, lbp, default_cap_m3);
    to_json(&holds)
}

/// Solves 2-Hold or 3-Hold Cargo Trimming (Auto / Manual / Max Draft) + 16-step pouring simulation.
#[uniffi::export]
pub fn solve_cargo_trimming_json(input_json: String) -> Result<String, MaritimeFfiError> {
    let env: TrimmingEnvelope = parse_json(&input_json)?;
    let res = solve_cargo_trimming(&env.vessel, &env.request);
    to_json(&res)
}

/// Solves Voyage Loadable Quantity & Multi-Port ROB / DWA / Cubic Capacity.
#[uniffi::export]
pub fn compute_loadable_json(input_json: String) -> Result<String, MaritimeFfiError> {
    let env: LoadableEnvelope = parse_json(&input_json)?;
    let res = compute_loadable(&env.vessel, &env.request);
    to_json(&res)
}

/// Previews raw CSV/TXT hydrostatic data and guesses column mapping.
#[uniffi::export]
pub fn preview_hydro_csv_json(raw_text: String) -> Result<String, MaritimeFfiError> {
    let prev = preview_hydro_csv(&raw_text);
    to_json(&prev)
}

/// Extracts mapped hydrostatic rows and analyzes LCF datum (AP vs Midship).
#[uniffi::export]
pub fn analyze_hydro_csv_json(input_json: String) -> Result<String, MaritimeFfiError> {
    let env: CsvAnalyzeEnvelope = parse_json(&input_json)?;
    let analysis = parse_and_analyze_hydro_csv(
        &env.raw_text,
        env.has_header,
        &env.mapping,
        env.vessel_lbp,
    );
    to_json(&analysis)
}

/// Builds a structured SurveyPdfReport JSON from vessel + 3 survey stages.
#[uniffi::export]
pub fn build_survey_report_json(input_json: String) -> Result<String, MaritimeFfiError> {
    let env: ReportEnvelope = parse_json(&input_json)?;
    let pair = parse_compare_pair(&env.compare_pair);
    let all = recompute_all_surveys(
        &env.vessel,
        &env.surveys[0],
        &env.surveys[1],
        &env.surveys[2],
        pair,
    );
    let end_idx = if env.is_compare {
        if pair == ComparePair::InitialToIntermediate {
            1
        } else {
            2
        }
    } else {
        (env.single_stage_idx as usize).min(2)
    };
    let init_idx = if env.is_compare { 0 } else { end_idx };
    let mut rpt = build_survey_pdf_report(
        &env.vessel,
        &env.surveys[init_idx],
        &env.surveys[end_idx],
        &all,
        pair,
        env.is_compare,
        env.single_stage_idx,
        &env.remark,
        parse_lang(&env.lang),
    );
    if let Some(sigs) = env.signatures {
        rpt.signatures = sigs;
    }
    to_json(&rpt)
}

/// Formats a SurveyPdfReport JSON into clean plain-text report for copy/share.
#[uniffi::export]
pub fn format_survey_report_text(report_json: String) -> Result<String, MaritimeFfiError> {
    let report: SurveyPdfReport = parse_json(&report_json)?;
    Ok(format_survey_text_report(&report))
}

/// Renders a SurveyPdfReport JSON directly into A4 Portrait PDF bytes (%PDF-1.4).
#[uniffi::export]
pub fn render_survey_pdf_bytes_ffi(report_json: String) -> Result<Vec<u8>, MaritimeFfiError> {
    let report: SurveyPdfReport = parse_json(&report_json)?;
    Ok(render_survey_pdf_bytes(&report))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn ffi_end_to_end_demo_and_pdf() {
        let demo_json = get_mv_meridian_demo_json().unwrap();
        let demo: maritime_core::VesselPresetBundle = serde_json::from_str(&demo_json).unwrap();
        let req = serde_json::json!({
            "vessel": demo.vessel,
            "surveys": demo.surveys,
            "compare_pair": "0-2",
            "is_compare": true,
            "single_stage_idx": 2,
            "remark": "Verified in Rust UniFFI",
            "lang": "vi"
        });
        let rpt_json = build_survey_report_json(req.to_string()).unwrap();
        let txt = format_survey_report_text(rpt_json.clone()).unwrap();
        assert!(txt.contains("MV Meridian"));
        let pdf = render_survey_pdf_bytes_ffi(rpt_json).unwrap();
        assert!(pdf.starts_with(b"%PDF-1.4"));
    }
}
