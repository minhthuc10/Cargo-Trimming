use serde::{Deserialize, Serialize};
use std::collections::HashMap;

pub const MIN_HOLDS: usize = 2;
pub const MAX_HOLDS: usize = 12;
pub const FT3_LT_TO_M3_MT: f64 = 0.0278696;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "lowercase")]
pub enum Language {
    #[default]
    En,
    Vi,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
pub enum MarkSet {
    #[default]
    A,
    B,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "lowercase")]
pub enum HydroMode {
    #[default]
    Csv,
    Manual,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "lowercase")]
pub enum LcfInputType {
    #[default]
    Lcf,
    Lca,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "UPPERCASE")]
pub enum TrimDirection {
    #[default]
    Stern,
    Head,
    Even,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "lowercase")]
pub enum CargoSource {
    #[default]
    Auto,
    Manual,
    MaxDraft,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "lowercase")]
pub enum MaxDraftCapMode {
    #[default]
    Max,
    Bl,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "UPPERCASE")]
pub enum ThreeHoldConstraint {
    Fixed,
    Ratio,
    #[default]
    #[serde(rename = "EQUAL_MID")]
    EqualMid,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "snake_case")]
pub enum PortRole {
    #[default]
    Pass,
    Load,
    LoadFixed,
    Disch,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "lowercase")]
pub enum DwaMode {
    #[default]
    Berth,
    #[serde(rename = "seall")]
    SeaLl,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "lowercase")]
pub enum SfMode {
    #[default]
    Common,
    PerHold,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "lowercase")]
pub enum SfUnit {
    #[default]
    M3Mt,
    Ft3Lt,
    Dens,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "lowercase")]
pub enum MarginMode {
    #[default]
    Mt,
    Pct,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "lowercase")]
pub enum ComparePair {
    #[default]
    InitialToFinal,
    InitialToIntermediate,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct HoldSpec {
    pub id: u32,
    pub name: String,
    pub lcg: f64,
    pub cap_m3: f64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct DraftMarksConfig {
    pub aft_a: Option<f64>,
    pub mid_a: Option<f64>,
    pub fwd_a: Option<f64>,
    pub aft_b: Option<f64>,
    pub mid_b: Option<f64>,
    pub fwd_b: Option<f64>,
    pub lbm_a: Option<f64>,
    pub lbm_b: Option<f64>,
}

impl Default for DraftMarksConfig {
    fn default() -> Self {
        Self {
            aft_a: Some(-8.5),
            mid_a: Some(0.0),
            fwd_a: Some(3.2),
            aft_b: Some(-10.5),
            mid_b: Some(0.0),
            fwd_b: Some(5.0),
            lbm_a: None,
            lbm_b: None,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct HydroRow {
    pub draft: f64,
    pub disp: Option<f64>,
    pub tpc: f64,
    pub mtc: f64,
    pub lcf: f64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct VesselParticulars {
    pub name: String,
    pub imo: String,
    pub flag: String,
    pub pol: String,
    pub pod: String,
    pub cargo_desc: String,
    pub lbp: f64,
    pub ref_dens: f64,
    pub lightship: f64,
    pub constant: f64,
    pub keel_thickness: f64,
    pub target_cargo: Option<f64>,
    pub ll_summer: Option<f64>,
    pub ll_tropical: Option<f64>,
    pub ll_winter: Option<f64>,
    pub fwa_mm: Option<f64>,
    pub max_fw_cap: Option<f64>,
    pub table_unit_mt: f64,
    pub lcf_keep_ap: bool,
    pub marks: DraftMarksConfig,
    pub holds: Vec<HoldSpec>,
    pub hydrostatics: Vec<HydroRow>,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, Default)]
pub struct ManualHydroInput {
    pub draft_lo: Option<f64>,
    pub draft_hi: Option<f64>,
    pub disp_lo: Option<f64>,
    pub disp_hi: Option<f64>,
    pub tpc_lo: Option<f64>,
    pub tpc_hi: Option<f64>,
    pub lcf_lo: Option<f64>,
    pub lcf_hi: Option<f64>,
    pub lcf_type: LcfInputType,
    pub lca_confirmed: bool,
    pub lca_dismissed: bool,
    pub mct_p_d_lo: Option<f64>,
    pub mct_p_v_lo: Option<f64>,
    pub mct_p_d_hi: Option<f64>,
    pub mct_p_v_hi: Option<f64>,
    pub mct_m_d_lo: Option<f64>,
    pub mct_m_v_lo: Option<f64>,
    pub mct_m_d_hi: Option<f64>,
    pub mct_m_v_hi: Option<f64>,
    // Legacy direct fields
    pub legacy_disp: Option<f64>,
    pub legacy_tpc: Option<f64>,
    pub legacy_lcf: Option<f64>,
    pub legacy_mct_m: Option<f64>,
    pub legacy_mct_p: Option<f64>,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, Default)]
pub struct Deductibles {
    pub bw: f64,
    pub fw: f64,
    pub hsfo: f64,
    pub vlsfo: f64,
    pub lsmgo: f64,
    pub lo: f64,
    pub other: f64,
}

impl Deductibles {
    pub fn total(&self) -> f64 {
        self.bw + self.fw + self.hsfo + self.vlsfo + self.lsmgo + self.lo + self.other
    }
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct SurveyStageInput {
    pub date: String,
    pub ap: Option<f64>,
    pub as_: Option<f64>,
    pub mp: Option<f64>,
    pub ms: Option<f64>,
    pub fp: Option<f64>,
    pub fs: Option<f64>,
    pub aft_mark: MarkSet,
    pub mid_mark: MarkSet,
    pub fwd_mark: MarkSet,
    pub hydro_mode: HydroMode,
    pub manual_hydro: ManualHydroInput,
    pub dock_dens: Option<f64>,
    pub deductibles: Deductibles,
}

impl Default for SurveyStageInput {
    fn default() -> Self {
        Self {
            date: String::new(),
            ap: None,
            as_: None,
            mp: None,
            ms: None,
            fp: None,
            fs: None,
            aft_mark: MarkSet::A,
            mid_mark: MarkSet::A,
            fwd_mark: MarkSet::A,
            hydro_mode: HydroMode::Csv,
            manual_hydro: ManualHydroInput::default(),
            dock_dens: Some(1.025),
            deductibles: Deductibles::default(),
        }
    }
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct SurveyGeometry {
    pub lbp: f64,
    pub lbm: f64,
    pub aft_obs: f64,
    pub mid_obs: f64,
    pub fwd_obs: f64,
    pub aft_corr: f64,
    pub mid_corr: f64,
    pub fwd_corr: f64,
    pub aft: f64,
    pub mid: f64,
    pub fwd: f64,
    pub apparent_trim: f64,
    pub true_trim: f64,
    pub mean_of_means: f64,
    pub quarter_mean: f64,
    pub hog_sag: f64,
    pub lookup_draft: f64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct SurveyHydroResult {
    pub disp: f64,
    pub tpc: f64,
    pub lcf_raw: f64,
    pub lcf_survey: f64,
    pub mct_m: f64,
    pub mct_p: f64,
    pub mtc_mean: f64,
    pub dmz: f64,
    pub note: String,
    pub clamped: bool,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct SurveyStageResult {
    pub valid: bool,
    pub error: Option<String>,
    pub date: String,
    pub geom: Option<SurveyGeometry>,
    pub hydro: Option<SurveyHydroResult>,
    pub dock_dens: f64,
    pub ref_dens: f64,
    pub deductibles: Deductibles,
    pub deductibles_total: f64,
    pub first_trim_corr: f64,
    pub second_trim_corr: f64,
    pub trim_corr_disp: f64,
    pub density_corr: f64,
    pub corrected_disp: f64,
    pub net_disp: f64,
    pub dwt: Option<f64>,
    pub cargo_on_board: Option<f64>,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct AllSurveysResult {
    pub initial: SurveyStageResult,
    pub intermediate: SurveyStageResult,
    pub final_stage: SurveyStageResult,
    pub loaded_cargo: Option<f64>,
    pub is_discharging: bool,
    pub source_label: String,
    pub target_cargo: Option<f64>,
    pub remaining_cargo: Option<f64>,
    pub active_stage_for_trim: u32,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct HoldDelta {
    pub d_a: f64,
    pub d_f: f64,
    pub d_trim: f64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct TrimmingTableRow {
    pub draft: f64,
    pub disp: Option<f64>,
    pub tpc: f64,
    pub mtc: f64,
    pub lcf: f64,
    pub holds: Vec<HoldDelta>,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct TrimmingTable {
    pub lbp: f64,
    pub unit_w: f64,
    pub min_draft: f64,
    pub max_draft: f64,
    pub rows: Vec<TrimmingTableRow>,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct PouringStepInput {
    pub hold_idx: u32,
    pub name: String,
    pub weight_mt: f64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct PouringStageResult {
    pub step: u32,
    pub label: String,
    pub hold_idx: Option<u32>,
    pub hold_name: Option<String>,
    pub weight_mt: f64,
    pub table_da: Option<f64>,
    pub table_df: Option<f64>,
    pub unit_w: f64,
    pub step_da: f64,
    pub step_dm: f64,
    pub step_df: f64,
    pub da: f64,
    pub dm: f64,
    pub df: f64,
    pub qm: f64,
    pub trim: f64,
    pub flag: String,
    pub clamped: bool,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct TrimmingRequest {
    pub mode: u32, // 2 or 3
    pub cargo_source: CargoSource,
    pub manual_cargo_mt: Option<f64>,
    pub max_mid_draft_m: Option<f64>,
    pub max_draft_cap_mode: MaxDraftCapMode,
    pub initial_aft: f64,
    pub initial_mid: f64,
    pub initial_fwd: f64,
    pub req_trim_value: f64,
    pub req_trim_dir: TrimDirection,
    pub selected_holds: Vec<u32>,
    pub pouring_sequence: Vec<u32>,
    pub constraint_3h: ThreeHoldConstraint,
    pub fixed_slot: u32,
    pub fixed_weight_mt: f64,
    pub ratio_slot_a: u32,
    pub ratio_slot_b: u32,
    pub ratio_a: f64,
    pub ratio_b: f64,
    pub dock_dens: Option<f64>,
    pub dock_dens_source: String,
    pub bl_remaining_mt: Option<f64>,
    pub is_discharging: bool,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct HoldAllocationResult {
    pub hold_idx: u32,
    pub name: String,
    pub lcg_mid: f64,
    pub weight_mt: f64,
    pub share_pct: f64,
    pub d_a: f64,
    pub d_m: f64,
    pub d_f: f64,
    pub d_trim: f64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct TrimmingResult {
    pub valid: bool,
    pub error: Option<String>,
    pub mode: u32,
    pub total_cargo_mt: f64,
    pub max_draft_refined_w: Option<f64>,
    pub is_capped_to_bl: bool,
    pub exceeds_bl_by_mt: Option<f64>,
    pub short_of_bl_mt: Option<f64>,
    pub solver_converged: bool,
    pub init_qm: f64,
    pub mid_qm: f64,
    pub req_trim_m: f64,
    pub init_trim_m: f64,
    pub req_delta_trim_m: f64,
    pub mtc_eff: f64,
    pub tpc_eff: f64,
    pub lcf_mid: f64,
    pub req_lcg_mid: Option<f64>,
    pub trim_moment_tm: Option<f64>,
    pub constraint_note: String,
    pub dock_dens: f64,
    pub ref_dens: f64,
    pub dock_dens_source: String,
    pub allocations: Vec<HoldAllocationResult>,
    pub pouring_stages: Vec<PouringStageResult>,
    pub warnings: Vec<String>,
    pub info_notes: Vec<String>,
    pub any_clamped: bool,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, Default)]
pub struct LegConsumptionRates {
    pub out_hsfo: f64,
    pub out_vlsfo: f64,
    pub out_mgo: f64,
    pub out_fw: f64,
    pub made_out_fw: f64,
    pub eca_hsfo: f64,
    pub eca_vlsfo: f64,
    pub eca_mgo: f64,
    pub eca_fw: f64,
    pub made_eca_fw: f64,
    pub port_hsfo: f64,
    pub port_vlsfo: f64,
    pub port_mgo: f64,
    pub port_fw: f64,
    pub made_port_fw: f64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, Default)]
pub struct LoadablePortInput {
    pub name: String,
    pub role: PortRole,
    pub fixed_cargo: f64,
    pub dist_out: f64,
    pub dist_eca: f64,
    pub spd_out: f64,
    pub spd_in: f64,
    pub rates: LegConsumptionRates,
    pub inport_days: f64,
    pub bunk_hsfo: f64,
    pub bunk_vlsfo: f64,
    pub bunk_mgo: f64,
    pub supply_fw: f64,
    pub arr_bw: Option<f64>,
    pub dep_bw: Option<f64>,
    pub arr_lo: Option<f64>,
    pub dep_lo: Option<f64>,
    pub arr_other: Option<f64>,
    pub dep_other: Option<f64>,
    pub rob_overrides: HashMap<String, f64>,
    pub draft_enabled: bool,
    pub max_draft: Option<f64>,
    pub dens: Option<f64>,
    pub dwa_mode: DwaMode,
    pub sag: f64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct LoadableRequest {
    pub reserve_days: f64,
    pub rob_hsfo: f64,
    pub rob_vlsfo: f64,
    pub rob_mgo: f64,
    pub rob_fw: f64,
    pub rob_bw: f64,
    pub rob_lo: f64,
    pub rob_other: f64,
    pub ports: Vec<LoadablePortInput>,
    pub cubic_enabled: bool,
    pub sf_mode: SfMode,
    pub sf_unit: SfUnit,
    pub common_sf: f64,
    pub hold_sf: Vec<f64>,
    pub hold_enabled: Vec<bool>,
    pub broken_stow_pct: f64,
    pub margin_mode: MarginMode,
    pub margin_val: f64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, Default)]
pub struct RobSnapshot {
    pub hsfo: f64,
    pub vlsfo: f64,
    pub mgo: f64,
    pub fw: f64,
    pub bw: f64,
    pub lo: f64,
    pub other: f64,
    pub total: f64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ReqStartRob {
    pub hsfo: f64,
    pub vlsfo: f64,
    pub mgo: f64,
    pub fw: f64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct LoadableConstraint {
    pub id: String,
    pub label: String,
    pub max_cargo_mt: f64,
    pub detail: String,
    pub clamped: bool,
    pub is_rob_override: bool,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct LoadableHoldRow {
    pub idx: u32,
    pub name: String,
    pub enabled: bool,
    pub cap_m3: f64,
    pub raw_sf: f64,
    pub sf_m3_mt: Option<f64>,
    pub max_mt: f64,
    pub share_mt: f64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct LoadablePortResult {
    pub idx: u32,
    pub name: String,
    pub role: PortRole,
    pub is_start: bool,
    pub d_out: f64,
    pub d_eca: f64,
    pub p_days: f64,
    pub leg_hsfo: f64,
    pub leg_vlsfo: f64,
    pub leg_mgo: f64,
    pub leg_fw_cons: f64,
    pub leg_fw_made: f64,
    pub arr_rob: RobSnapshot,
    pub dep_rob: RobSnapshot,
    pub arr_dens: f64,
    pub dep_dens: f64,
    pub arr_disp: f64,
    pub dep_disp: f64,
    pub arr_cargo: f64,
    pub dep_cargo: f64,
    pub est_arr_draft: Option<f64>,
    pub est_dep_draft: Option<f64>,
    pub dwa_m: f64,
    pub fwa_m: f64,
    pub disp_max: Option<f64>,
    pub w_limit: Option<f64>,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct LoadableResult {
    pub valid: bool,
    pub error: Option<String>,
    pub missing_fw_cap: bool,
    pub sea_days: f64,
    pub inport_days: f64,
    pub total_days: f64,
    pub tot_dist_out: f64,
    pub tot_dist_eca: f64,
    pub tot_hsfo: f64,
    pub tot_vlsfo: f64,
    pub tot_mgo: f64,
    pub tot_fw_cons: f64,
    pub tot_fw_made: f64,
    pub tot_fw_net: f64,
    pub start_rob: RobSnapshot,
    pub req_start_rob: ReqStartRob,
    pub rob_warnings: Vec<String>,
    pub rob_override_warnings: Vec<String>,
    pub port_results: Vec<LoadablePortResult>,
    pub hold_rows: Vec<LoadableHoldRow>,
    pub total_cap_m3: f64,
    pub w_cubic: f64,
    pub constraints: Vec<LoadableConstraint>,
    pub governing: Option<LoadableConstraint>,
    pub margin_mt: f64,
    pub w_loadable: f64,
    pub total_fixed_loaded: f64,
    pub total_voy_cargo: f64,
    pub cubic_fill_pct: Option<f64>,
    pub any_clamped: bool,
    pub est_dep_draft: Option<f64>,
    pub est_arr_draft: Option<f64>,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct SurveyPdfBannerItem {
    pub label: String,
    pub value: String,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct SurveyPdfObservedRow {
    pub station: String,
    pub init_port: String,
    pub init_stbd: String,
    pub init_mean: String,
    pub init_corr: String,
    pub end_port: String,
    pub end_stbd: String,
    pub end_mean: String,
    pub end_corr: String,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct SurveyPdfLedgerItem {
    pub item_type: String, // "band" | "row"
    pub label: String,
    pub col1: String,
    pub col2: String,
    pub tone: String, // "none" | "subtle" | "strong"
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct SurveyPdfSignature {
    pub label: String,
    pub name: String,
    pub date: String,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct SurveyPdfReport {
    pub title: String,
    pub is_compare: bool,
    pub end_col_label: String,
    pub banner: Vec<SurveyPdfBannerItem>,
    pub info_strip: Vec<SurveyPdfBannerItem>,
    pub observed_rows: Vec<SurveyPdfObservedRow>,
    pub observed_note: String,
    pub calc_rows: Vec<SurveyPdfLedgerItem>,
    pub deduct_rows: Vec<SurveyPdfLedgerItem>,
    pub result_rows: Vec<SurveyPdfLedgerItem>,
    pub remark: String,
    pub signatures: Vec<SurveyPdfSignature>,
    pub page_footer: String,
}

pub fn clamp_hold_count(n: usize) -> usize {
    n.clamp(MIN_HOLDS, MAX_HOLDS)
}

pub fn calc_qm(da: f64, dm: f64, df: f64) -> f64 {
    let end_mean = (df + da) / 2.0;
    let mom = (end_mean + dm) / 2.0;
    (mom + dm) / 2.0
}
