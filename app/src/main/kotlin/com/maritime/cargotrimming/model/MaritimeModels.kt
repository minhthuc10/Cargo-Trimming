package com.maritime.cargotrimming.model

import com.google.gson.annotations.SerializedName

data class HoldSpec(
    val id: Int = 1,
    val name: String = "CH1",
    val lcg: Double = 0.0,
    @SerializedName("cap_m3") val capM3: Double = 12500.0
)

data class DraftMarksConfig(
    @SerializedName("aft_a") val aftA: Double? = -8.5,
    @SerializedName("mid_a") val midA: Double? = 0.0,
    @SerializedName("fwd_a") val fwdA: Double? = 3.2,
    @SerializedName("aft_b") val aftB: Double? = -10.5,
    @SerializedName("mid_b") val midB: Double? = 0.0,
    @SerializedName("fwd_b") val fwdB: Double? = 5.0,
    @SerializedName("lbm_a") val lbmA: Double? = null,
    @SerializedName("lbm_b") val lbmB: Double? = null
)

data class HydroRow(
    val draft: Double = 0.0,
    val disp: Double? = null,
    val tpc: Double = 0.0,
    val mtc: Double = 0.0,
    val lcf: Double = 0.0
)

data class VesselParticulars(
    val name: String = "MV Sakura Queen",
    val imo: String = "",
    val flag: String = "",
    val pol: String = "",
    val pod: String = "",
    @SerializedName("cargo_desc") val cargoDesc: String = "",
    val lbp: Double = 285.0,
    @SerializedName("ref_dens") val refDens: Double = 1.025,
    val lightship: Double = 24500.0,
    val constant: Double = 320.0,
    @SerializedName("keel_thickness") val keelThickness: Double = 0.0,
    @SerializedName("target_cargo") val targetCargo: Double? = 178000.0,
    @SerializedName("ll_summer") val llSummer: Double? = 18.20,
    @SerializedName("ll_tropical") val llTropical: Double? = 18.58,
    @SerializedName("ll_winter") val llWinter: Double? = 17.82,
    @SerializedName("fwa_mm") val fwaMm: Double? = 410.0,
    @SerializedName("max_fw_cap") val maxFwCap: Double? = 450.0,
    @SerializedName("table_unit_mt") val tableUnitMt: Double = 100.0,
    @SerializedName("lcf_keep_ap") val lcfKeepAp: Boolean = false,
    val marks: DraftMarksConfig = DraftMarksConfig(),
    val holds: List<HoldSpec> = emptyList(),
    val hydrostatics: List<HydroRow> = emptyList()
)

data class ManualHydroInput(
    @SerializedName("draft_lo") val draftLo: Double? = null,
    @SerializedName("draft_hi") val draftHi: Double? = null,
    @SerializedName("disp_lo") val dispLo: Double? = null,
    @SerializedName("disp_hi") val dispHi: Double? = null,
    @SerializedName("tpc_lo") val tpcLo: Double? = null,
    @SerializedName("tpc_hi") val tpcHi: Double? = null,
    @SerializedName("lcf_lo") val lcfLo: Double? = null,
    @SerializedName("lcf_hi") val lcfHi: Double? = null,
    @SerializedName("lcf_type") val lcfType: String = "lcf",
    @SerializedName("lca_confirmed") val lcaConfirmed: Boolean = false,
    @SerializedName("lca_dismissed") val lcaDismissed: Boolean = false,
    @SerializedName("mct_p_d_lo") val mctPDLo: Double? = null,
    @SerializedName("mct_p_v_lo") val mctPVLo: Double? = null,
    @SerializedName("mct_p_d_hi") val mctPDHi: Double? = null,
    @SerializedName("mct_p_v_hi") val mctPVHi: Double? = null,
    @SerializedName("mct_m_d_lo") val mctMDLo: Double? = null,
    @SerializedName("mct_m_v_lo") val mctMVLo: Double? = null,
    @SerializedName("mct_m_d_hi") val mctMDHi: Double? = null,
    @SerializedName("mct_m_v_hi") val mctMVHi: Double? = null,
    @SerializedName("legacy_disp") val legacyDisp: Double? = null,
    @SerializedName("legacy_tpc") val legacyTpc: Double? = null,
    @SerializedName("legacy_lcf") val legacyLcf: Double? = null,
    @SerializedName("legacy_mct_m") val legacyMctM: Double? = null,
    @SerializedName("legacy_mct_p") val legacyMctP: Double? = null
)

data class Deductibles(
    val bw: Double = 0.0,
    val fw: Double = 0.0,
    val hsfo: Double = 0.0,
    val vlsfo: Double = 0.0,
    val lsmgo: Double = 0.0,
    val lo: Double = 0.0,
    val other: Double = 0.0
)

data class SurveyStageInput(
    val date: String = "",
    val ap: Double? = null,
    @SerializedName("as_") val aftStbd: Double? = null,
    val mp: Double? = null,
    val ms: Double? = null,
    val fp: Double? = null,
    val fs: Double? = null,
    @SerializedName("aft_mark") val aftMark: String = "A",
    @SerializedName("mid_mark") val midMark: String = "A",
    @SerializedName("fwd_mark") val fwdMark: String = "A",
    @SerializedName("hydro_mode") val hydroMode: String = "csv",
    @SerializedName("manual_hydro") val manualHydro: ManualHydroInput = ManualHydroInput(),
    @SerializedName("dock_dens") val dockDens: Double? = 1.025,
    val deductibles: Deductibles = Deductibles()
)

data class SurveyGeometry(
    val lbp: Double = 0.0,
    val lbm: Double = 0.0,
    @SerializedName("aft_obs") val aftObs: Double = 0.0,
    @SerializedName("mid_obs") val midObs: Double = 0.0,
    @SerializedName("fwd_obs") val fwdObs: Double = 0.0,
    @SerializedName("aft_corr") val aftCorr: Double = 0.0,
    @SerializedName("mid_corr") val midCorr: Double = 0.0,
    @SerializedName("fwd_corr") val fwdCorr: Double = 0.0,
    val aft: Double = 0.0,
    val mid: Double = 0.0,
    val fwd: Double = 0.0,
    @SerializedName("apparent_trim") val apparentTrim: Double = 0.0,
    @SerializedName("true_trim") val trueTrim: Double = 0.0,
    @SerializedName("mean_of_means") val meanOfMeans: Double = 0.0,
    @SerializedName("quarter_mean") val quarterMean: Double = 0.0,
    @SerializedName("hog_sag") val hogSag: Double = 0.0,
    @SerializedName("lookup_draft") val lookupDraft: Double = 0.0
)

data class SurveyHydroResult(
    val disp: Double = 0.0,
    val tpc: Double = 0.0,
    @SerializedName("lcf_raw") val lcfRaw: Double = 0.0,
    @SerializedName("lcf_survey") val lcfSurvey: Double = 0.0,
    @SerializedName("mct_m") val mctM: Double = 0.0,
    @SerializedName("mct_p") val mctP: Double = 0.0,
    @SerializedName("mtc_mean") val mtcMean: Double = 0.0,
    val dmz: Double = 0.0,
    val note: String = "",
    val clamped: Boolean = false
)

data class SurveyStageResult(
    val valid: Boolean = false,
    val error: String? = null,
    val date: String = "",
    val geom: SurveyGeometry? = null,
    val hydro: SurveyHydroResult? = null,
    @SerializedName("dock_dens") val dockDens: Double = 1.025,
    @SerializedName("ref_dens") val refDens: Double = 1.025,
    val deductibles: Deductibles = Deductibles(),
    @SerializedName("deductibles_total") val deductiblesTotal: Double = 0.0,
    @SerializedName("first_trim_corr") val firstTrimCorr: Double = 0.0,
    @SerializedName("second_trim_corr") val secondTrimCorr: Double = 0.0,
    @SerializedName("trim_corr_disp") val trimCorrDisp: Double = 0.0,
    @SerializedName("density_corr") val densityCorr: Double = 0.0,
    @SerializedName("corrected_disp") val correctedDisp: Double = 0.0,
    @SerializedName("net_disp") val netDisp: Double = 0.0,
    val dwt: Double? = null,
    @SerializedName("cargo_on_board") val cargoOnBoard: Double? = null
)

data class AllSurveysResult(
    val initial: SurveyStageResult = SurveyStageResult(),
    val intermediate: SurveyStageResult = SurveyStageResult(),
    @SerializedName("final_stage") val finalStage: SurveyStageResult = SurveyStageResult(),
    @SerializedName("loaded_cargo") val loadedCargo: Double? = null,
    @SerializedName("is_discharging") val isDischarging: Boolean = false,
    @SerializedName("source_label") val sourceLabel: String = "",
    @SerializedName("target_cargo") val targetCargo: Double? = null,
    @SerializedName("remaining_cargo") val remainingCargo: Double? = null,
    @SerializedName("active_stage_for_trim") val activeStageForTrim: Int = 2
) {
    fun stageAt(index: Int): SurveyStageResult = when (index) {
        0 -> initial
        1 -> intermediate
        else -> finalStage
    }
}

data class HoldDelta(
    @SerializedName("d_a") val dA: Double = 0.0,
    @SerializedName("d_f") val dF: Double = 0.0,
    @SerializedName("d_trim") val dTrim: Double = 0.0
)

data class TrimmingTableRow(
    val draft: Double = 0.0,
    val disp: Double? = null,
    val tpc: Double = 0.0,
    val mtc: Double = 0.0,
    val lcf: Double = 0.0,
    val holds: List<HoldDelta> = emptyList()
)

data class TrimmingTable(
    val lbp: Double = 0.0,
    @SerializedName("unit_w") val unitW: Double = 100.0,
    @SerializedName("min_draft") val minDraft: Double = 0.0,
    @SerializedName("max_draft") val maxDraft: Double = 0.0,
    val rows: List<TrimmingTableRow> = emptyList()
)

data class PouringStageResult(
    val step: Int = 0,
    val label: String = "",
    @SerializedName("hold_idx") val holdIdx: Int? = null,
    @SerializedName("hold_name") val holdName: String? = null,
    @SerializedName("weight_mt") val weightMt: Double = 0.0,
    @SerializedName("table_da") val tableDa: Double? = null,
    @SerializedName("table_df") val tableDf: Double? = null,
    @SerializedName("unit_w") val unitW: Double = 100.0,
    @SerializedName("step_da") val stepDa: Double = 0.0,
    @SerializedName("step_dm") val stepDm: Double = 0.0,
    @SerializedName("step_df") val stepDf: Double = 0.0,
    val da: Double = 0.0,
    val dm: Double = 0.0,
    val df: Double = 0.0,
    val qm: Double = 0.0,
    val trim: Double = 0.0,
    val flag: String = "",
    val clamped: Boolean = false
)

data class TrimmingRequest(
    val mode: Int = 2,
    @SerializedName("cargo_source") val cargoSource: String = "auto",
    @SerializedName("manual_cargo_mt") val manualCargoMt: Double? = 3000.0,
    @SerializedName("max_mid_draft_m") val maxMidDraftM: Double? = 18.20,
    @SerializedName("max_draft_cap_mode") val maxDraftCapMode: String = "max",
    @SerializedName("initial_aft") val initialAft: Double = 17.50,
    @SerializedName("initial_mid") val initialMid: Double = 17.20,
    @SerializedName("initial_fwd") val initialFwd: Double = 16.80,
    @SerializedName("req_trim_value") val reqTrimValue: Double = 0.40,
    @SerializedName("req_trim_dir") val reqTrimDir: String = "STERN",
    @SerializedName("selected_holds") val selectedHolds: List<Int> = listOf(0, 8),
    @SerializedName("pouring_sequence") val pouringSequence: List<Int> = listOf(0, 8),
    @SerializedName("constraint_3h") val constraint3h: String = "EQUAL_MID",
    @SerializedName("fixed_slot") val fixedSlot: Int = 1,
    @SerializedName("fixed_weight_mt") val fixedWeightMt: Double = 1000.0,
    @SerializedName("ratio_slot_a") val ratioSlotA: Int = 0,
    @SerializedName("ratio_slot_b") val ratioSlotB: Int = 2,
    @SerializedName("ratio_a") val ratioA: Double = 50.0,
    @SerializedName("ratio_b") val ratioB: Double = 50.0,
    @SerializedName("dock_dens") val dockDens: Double? = 1.025,
    @SerializedName("dock_dens_source") val dockDensSource: String = "Survey",
    @SerializedName("bl_remaining_mt") val blRemainingMt: Double? = null,
    @SerializedName("is_discharging") val isDischarging: Boolean = false
)

data class HoldAllocationResult(
    @SerializedName("hold_idx") val holdIdx: Int = 0,
    val name: String = "",
    @SerializedName("lcg_mid") val lcgMid: Double = 0.0,
    @SerializedName("weight_mt") val weightMt: Double = 0.0,
    @SerializedName("share_pct") val sharePct: Double = 0.0,
    @SerializedName("d_a") val dA: Double = 0.0,
    @SerializedName("d_m") val dM: Double = 0.0,
    @SerializedName("d_f") val dF: Double = 0.0,
    @SerializedName("d_trim") val dTrim: Double = 0.0
)

data class TrimmingResult(
    val valid: Boolean = false,
    val error: String? = null,
    val mode: Int = 2,
    @SerializedName("total_cargo_mt") val totalCargoMt: Double = 0.0,
    @SerializedName("max_draft_refined_w") val maxDraftRefinedW: Double? = null,
    @SerializedName("is_capped_to_bl") val isCappedToBl: Boolean = false,
    @SerializedName("exceeds_bl_by_mt") val exceedsBlByMt: Double? = null,
    @SerializedName("short_of_bl_mt") val shortOfBlMt: Double? = null,
    @SerializedName("solver_converged") val solverConverged: Boolean = false,
    @SerializedName("init_qm") val initQm: Double = 0.0,
    @SerializedName("mid_qm") val midQm: Double = 0.0,
    @SerializedName("req_trim_m") val reqTrimM: Double = 0.0,
    @SerializedName("init_trim_m") val initTrimM: Double = 0.0,
    @SerializedName("req_delta_trim_m") val reqDeltaTrimM: Double = 0.0,
    @SerializedName("mtc_eff") val mtcEff: Double = 0.0,
    @SerializedName("tpc_eff") val tpcEff: Double = 0.0,
    @SerializedName("lcf_mid") val lcfMid: Double = 0.0,
    @SerializedName("req_lcg_mid") val reqLcgMid: Double? = null,
    @SerializedName("trim_moment_tm") val trimMomentTm: Double? = null,
    @SerializedName("constraint_note") val constraintNote: String = "",
    @SerializedName("dock_dens") val dockDens: Double = 1.025,
    @SerializedName("ref_dens") val refDens: Double = 1.025,
    @SerializedName("dock_dens_source") val dockDensSource: String = "",
    val allocations: List<HoldAllocationResult> = emptyList(),
    @SerializedName("pouring_stages") val pouringStages: List<PouringStageResult> = emptyList(),
    val warnings: List<String> = emptyList(),
    @SerializedName("info_notes") val infoNotes: List<String> = emptyList(),
    @SerializedName("any_clamped") val anyClamped: Boolean = false
)

data class LegConsumptionRates(
    @SerializedName("out_hsfo") val outHsfo: Double = 0.0,
    @SerializedName("out_vlsfo") val outVlsfo: Double = 0.0,
    @SerializedName("out_mgo") val outMgo: Double = 0.0,
    @SerializedName("out_fw") val outFw: Double = 0.0,
    @SerializedName("made_out_fw") val madeOutFw: Double = 0.0,
    @SerializedName("eca_hsfo") val ecaHsfo: Double = 0.0,
    @SerializedName("eca_vlsfo") val ecaVlsfo: Double = 0.0,
    @SerializedName("eca_mgo") val ecaMgo: Double = 0.0,
    @SerializedName("eca_fw") val ecaFw: Double = 0.0,
    @SerializedName("made_eca_fw") val madeEcaFw: Double = 0.0,
    @SerializedName("port_hsfo") val portHsfo: Double = 0.0,
    @SerializedName("port_vlsfo") val portVlsfo: Double = 0.0,
    @SerializedName("port_mgo") val portMgo: Double = 0.0,
    @SerializedName("port_fw") val portFw: Double = 0.0,
    @SerializedName("made_port_fw") val madePortFw: Double = 0.0
)

data class LoadablePortInput(
    val name: String = "",
    val role: String = "pass",
    @SerializedName("fixed_cargo") val fixedCargo: Double = 0.0,
    @SerializedName("dist_out") val distOut: Double = 0.0,
    @SerializedName("dist_eca") val distEca: Double = 0.0,
    @SerializedName("spd_out") val spdOut: Double = 12.5,
    @SerializedName("spd_in") val spdIn: Double = 11.5,
    val rates: LegConsumptionRates = LegConsumptionRates(),
    @SerializedName("inport_days") val inportDays: Double = 0.0,
    @SerializedName("bunk_hsfo") val bunkHsfo: Double = 0.0,
    @SerializedName("bunk_vlsfo") val bunkVlsfo: Double = 0.0,
    @SerializedName("bunk_mgo") val bunkMgo: Double = 0.0,
    @SerializedName("supply_fw") val supplyFw: Double = 0.0,
    @SerializedName("arr_bw") val arrBw: Double? = null,
    @SerializedName("dep_bw") val depBw: Double? = null,
    @SerializedName("arr_lo") val arrLo: Double? = null,
    @SerializedName("dep_lo") val depLo: Double? = null,
    @SerializedName("arr_other") val arrOther: Double? = null,
    @SerializedName("dep_other") val depOther: Double? = null,
    @SerializedName("rob_overrides") val robOverrides: Map<String, Double> = emptyMap(),
    @SerializedName("draft_enabled") val draftEnabled: Boolean = false,
    @SerializedName("max_draft") val maxDraft: Double? = null,
    val dens: Double? = 1.025,
    @SerializedName("dwa_mode") val dwaMode: String = "berth",
    val sag: Double = 0.0
)

data class LoadableRequest(
    @SerializedName("reserve_days") val reserveDays: Double = 5.0,
    @SerializedName("rob_hsfo") val robHsfo: Double = 650.0,
    @SerializedName("rob_vlsfo") val robVlsfo: Double = 0.0,
    @SerializedName("rob_mgo") val robMgo: Double = 120.0,
    @SerializedName("rob_fw") val robFw: Double = 180.0,
    @SerializedName("rob_bw") val robBw: Double = 200.0,
    @SerializedName("rob_lo") val robLo: Double = 30.0,
    @SerializedName("rob_other") val robOther: Double = 40.0,
    val ports: List<LoadablePortInput> = emptyList(),
    @SerializedName("cubic_enabled") val cubicEnabled: Boolean = true,
    @SerializedName("sf_mode") val sfMode: String = "common",
    @SerializedName("sf_unit") val sfUnit: String = "m3mt",
    @SerializedName("common_sf") val commonSf: Double = 1.25,
    @SerializedName("hold_sf") val holdSf: List<Double> = emptyList(),
    @SerializedName("hold_enabled") val holdEnabled: List<Boolean> = emptyList(),
    @SerializedName("broken_stow_pct") val brokenStowPct: Double = 0.0,
    @SerializedName("margin_mode") val marginMode: String = "mt",
    @SerializedName("margin_val") val marginVal: Double = 0.0
)

data class RobSnapshot(
    val hsfo: Double = 0.0,
    val vlsfo: Double = 0.0,
    val mgo: Double = 0.0,
    val fw: Double = 0.0,
    val bw: Double = 0.0,
    val lo: Double = 0.0,
    val other: Double = 0.0,
    val total: Double = 0.0
)

data class ReqStartRob(
    val hsfo: Double = 0.0,
    val vlsfo: Double = 0.0,
    val mgo: Double = 0.0,
    val fw: Double = 0.0
)

data class LoadableConstraint(
    val id: String = "",
    val label: String = "",
    @SerializedName("max_cargo_mt") val maxCargoMt: Double = 0.0,
    val detail: String = "",
    val clamped: Boolean = false,
    @SerializedName("is_rob_override") val isRobOverride: Boolean = false
)

data class LoadableHoldRow(
    val idx: Int = 0,
    val name: String = "",
    val enabled: Boolean = true,
    @SerializedName("cap_m3") val capM3: Double = 0.0,
    @SerializedName("raw_sf") val rawSf: Double = 0.0,
    @SerializedName("sf_m3_mt") val sfM3Mt: Double? = null,
    @SerializedName("max_mt") val maxMt: Double = 0.0,
    @SerializedName("share_mt") val shareMt: Double = 0.0
)

data class LoadablePortResult(
    val idx: Int = 0,
    val name: String = "",
    val role: String = "pass",
    @SerializedName("is_start") val isStart: Boolean = false,
    @SerializedName("d_out") val dOut: Double = 0.0,
    @SerializedName("d_eca") val dEca: Double = 0.0,
    @SerializedName("p_days") val pDays: Double = 0.0,
    @SerializedName("arr_rob") val arrRob: RobSnapshot = RobSnapshot(),
    @SerializedName("dep_rob") val depRob: RobSnapshot = RobSnapshot(),
    @SerializedName("arr_dens") val arrDens: Double = 1.025,
    @SerializedName("dep_dens") val depDens: Double = 1.025,
    @SerializedName("arr_disp") val arrDisp: Double = 0.0,
    @SerializedName("dep_disp") val depDisp: Double = 0.0,
    @SerializedName("arr_cargo") val arrCargo: Double = 0.0,
    @SerializedName("dep_cargo") val depCargo: Double = 0.0,
    @SerializedName("est_arr_draft") val estArrDraft: Double? = null,
    @SerializedName("est_dep_draft") val estDepDraft: Double? = null,
    @SerializedName("dwa_m") val dwaM: Double = 0.0,
    @SerializedName("fwa_m") val fwaM: Double = 0.0,
    @SerializedName("disp_max") val dispMax: Double? = null,
    @SerializedName("w_limit") val wLimit: Double? = null
)

data class LoadableResult(
    val valid: Boolean = false,
    val error: String? = null,
    @SerializedName("missing_fw_cap") val missingFwCap: Boolean = false,
    @SerializedName("sea_days") val seaDays: Double = 0.0,
    @SerializedName("inport_days") val inportDays: Double = 0.0,
    @SerializedName("total_days") val totalDays: Double = 0.0,
    @SerializedName("tot_dist_out") val totDistOut: Double = 0.0,
    @SerializedName("tot_dist_eca") val totDistEca: Double = 0.0,
    @SerializedName("tot_hsfo") val totHsfo: Double = 0.0,
    @SerializedName("tot_vlsfo") val totVlsfo: Double = 0.0,
    @SerializedName("tot_mgo") val totMgo: Double = 0.0,
    @SerializedName("tot_fw_cons") val totFwCons: Double = 0.0,
    @SerializedName("tot_fw_made") val totFwMade: Double = 0.0,
    @SerializedName("tot_fw_net") val totFwNet: Double = 0.0,
    @SerializedName("start_rob") val startRob: RobSnapshot = RobSnapshot(),
    @SerializedName("req_start_rob") val reqStartRob: ReqStartRob = ReqStartRob(),
    @SerializedName("rob_warnings") val robWarnings: List<String> = emptyList(),
    @SerializedName("rob_override_warnings") val robOverrideWarnings: List<String> = emptyList(),
    @SerializedName("port_results") val portResults: List<LoadablePortResult> = emptyList(),
    @SerializedName("hold_rows") val holdRows: List<LoadableHoldRow> = emptyList(),
    @SerializedName("total_cap_m3") val totalCapM3: Double = 0.0,
    @SerializedName("w_cubic") val wCubic: Double = 0.0,
    val constraints: List<LoadableConstraint> = emptyList(),
    val governing: LoadableConstraint? = null,
    @SerializedName("margin_mt") val marginMt: Double = 0.0,
    @SerializedName("w_loadable") val wLoadable: Double = 0.0,
    @SerializedName("total_fixed_loaded") val totalFixedLoaded: Double = 0.0,
    @SerializedName("total_voy_cargo") val totalVoyCargo: Double = 0.0,
    @SerializedName("cubic_fill_pct") val cubicFillPct: Double? = null,
    @SerializedName("any_clamped") val anyClamped: Boolean = false,
    @SerializedName("est_dep_draft") val estDepDraft: Double? = null,
    @SerializedName("est_arr_draft") val estArrDraft: Double? = null
)

data class VesselPresetBundle(
    val vessel: VesselParticulars = VesselParticulars(),
    val surveys: List<SurveyStageInput> = listOf(SurveyStageInput(), SurveyStageInput(), SurveyStageInput()),
    @SerializedName("default_sel2") val defaultSel2: List<Int> = listOf(0, 8),
    @SerializedName("default_sel3") val defaultSel3: List<Int> = listOf(0, 4, 8),
    val loadable: LoadableRequest = LoadableRequest()
)

data class CsvMapping(
    @SerializedName("draft_col") val draftCol: Int = 0,
    @SerializedName("disp_col") val dispCol: Int = 1,
    @SerializedName("tpc_col") val tpcCol: Int = 2,
    @SerializedName("mtc_col") val mtcCol: Int = 4,
    @SerializedName("lcf_col") val lcfCol: Int = 3
)

data class CsvParsePreview(
    val valid: Boolean = false,
    val error: String? = null,
    @SerializedName("delim_name") val delimName: String = "",
    @SerializedName("has_header") val hasHeader: Boolean = true,
    @SerializedName("line_count") val lineCount: Int = 0,
    @SerializedName("col_count") val colCount: Int = 0,
    val headers: List<String> = emptyList(),
    @SerializedName("preview_rows") val previewRows: List<List<String>> = emptyList(),
    @SerializedName("guessed_mapping") val guessedMapping: CsvMapping = CsvMapping()
)

data class CsvImportAnalysis(
    val mode: String = "None",
    val note: String = "",
    @SerializedName("duplicate_count") val duplicateCount: Int = 0,
    @SerializedName("raw_rows") val rawRows: List<HydroRow> = emptyList(),
    @SerializedName("converted_rows") val convertedRows: List<HydroRow> = emptyList()
)

data class SurveyPdfBannerItem(val label: String = "", val value: String = "")

data class SurveyPdfObservedRow(
    val station: String = "",
    @SerializedName("init_port") val initPort: String = "-",
    @SerializedName("init_stbd") val initStbd: String = "-",
    @SerializedName("init_mean") val initMean: String = "-",
    @SerializedName("init_corr") val initCorr: String = "-",
    @SerializedName("end_port") val endPort: String = "-",
    @SerializedName("end_stbd") val endStbd: String = "-",
    @SerializedName("end_mean") val endMean: String = "-",
    @SerializedName("end_corr") val endCorr: String = "-"
)

data class SurveyPdfLedgerItem(
    @SerializedName("item_type") val itemType: String = "row",
    val label: String = "",
    val col1: String = "",
    val col2: String = "",
    val tone: String = "none"
)

data class SurveyPdfSignature(
    val label: String = "",
    val name: String = "",
    val date: String = ""
)

data class SurveyPdfReport(
    val title: String = "DRAFT SURVEY REPORT",
    @SerializedName("is_compare") val isCompare: Boolean = true,
    @SerializedName("end_col_label") val endColLabel: String = "Final",
    val banner: List<SurveyPdfBannerItem> = emptyList(),
    @SerializedName("info_strip") val infoStrip: List<SurveyPdfBannerItem> = emptyList(),
    @SerializedName("observed_rows") val observedRows: List<SurveyPdfObservedRow> = emptyList(),
    @SerializedName("observed_note") val observedNote: String = "",
    @SerializedName("calc_rows") val calcRows: List<SurveyPdfLedgerItem> = emptyList(),
    @SerializedName("deduct_rows") val deductRows: List<SurveyPdfLedgerItem> = emptyList(),
    @SerializedName("result_rows") val resultRows: List<SurveyPdfLedgerItem> = emptyList(),
    val remark: String = "",
    val signatures: List<SurveyPdfSignature> = emptyList(),
    @SerializedName("page_footer") val pageFooter: String = ""
)

data class TrimLookupResult(
    @SerializedName("qm_draft") val qmDraft: Double = 0.0,
    @SerializedName("unit_w") val unitW: Double = 100.0,
    val disp: Double? = null,
    val tpc: Double = 0.0,
    val mtc: Double = 0.0,
    val lcf: Double = 0.0,
    val holds: List<HoldDelta> = emptyList(),
    val clamped: Boolean = false
)

data class SavedSurveyRecord(
    val id: String = "",
    val name: String = "",
    val savedAt: String = "",
    val vesselName: String = "",
    val imo: String = "",
    val pol: String = "",
    val pod: String = "",
    val cargoDesc: String = "",
    val targetCargo: Double? = null,
    val loadedCargoMt: Double? = null,
    val comparePair: String = "0-2",
    val reportRemark: String = "",
    val surveys: List<SurveyStageInput> = listOf(SurveyStageInput(), SurveyStageInput(), SurveyStageInput())
)

data class CsvMapperModalState(
    val rawText: String = "",
    val sourceLabel: String = "CSV",
    val preview: CsvParsePreview = CsvParsePreview(),
    val hasHeader: Boolean = true,
    val mapping: CsvMapping = CsvMapping(),
    val analysis: CsvImportAnalysis = CsvImportAnalysis(),
    val awaitingLcfConfirm: Boolean = false
)

data class ReportSignatureSlot(
    val pos: String = "Left",
    val enabled: Boolean = true,
    val label: String = "Chief Officer",
    val name: String = ""
)

fun defaultReportSignatures(): List<ReportSignatureSlot> = listOf(
    ReportSignatureSlot(pos = "Left", enabled = true, label = "Chief Officer", name = ""),
    ReportSignatureSlot(pos = "Centre", enabled = true, label = "Master", name = ""),
    ReportSignatureSlot(pos = "Right", enabled = true, label = "Draft Surveyor", name = "")
)


