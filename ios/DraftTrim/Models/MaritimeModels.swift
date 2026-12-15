import Foundation

struct HoldSpec: Codable, Identifiable, Equatable {
    var id: Int
    var name: String
    var lcg: Double
    var capM3: Double

    enum CodingKeys: String, CodingKey {
        case id, name, lcg
        case capM3 = "cap_m3"
    }
}

struct DraftMarksConfig: Codable, Equatable {
    var aftA: Double? = -8.5
    var midA: Double? = 0.0
    var fwdA: Double? = 3.2
    var aftB: Double? = -10.5
    var midB: Double? = 0.0
    var fwdB: Double? = 5.0
    var lbmA: Double? = nil
    var lbmB: Double? = nil

    enum CodingKeys: String, CodingKey {
        case aftA = "aft_a"
        case midA = "mid_a"
        case fwdA = "fwd_a"
        case aftB = "aft_b"
        case midB = "mid_b"
        case fwdB = "fwd_b"
        case lbmA = "lbm_a"
        case lbmB = "lbm_b"
    }
}

struct HydroRow: Codable, Equatable {
    var draft: Double
    var disp: Double?
    var tpc: Double
    var mtc: Double
    var lcf: Double
}

struct VesselParticulars: Codable, Equatable {
    var name: String = "MV Sakura Queen"
    var imo: String = ""
    var flag: String = ""
    var pol: String = ""
    var pod: String = ""
    var cargoDesc: String = ""
    var lbp: Double = 285.0
    var refDens: Double = 1.025
    var lightship: Double = 24500.0
    var constant: Double = 320.0
    var keelThickness: Double = 0.0
    var targetCargo: Double? = 178000.0
    var llSummer: Double? = 18.20
    var llTropical: Double? = 18.58
    var llWinter: Double? = 17.82
    var fwaMm: Double? = 410.0
    var maxFwCap: Double? = 450.0
    var tableUnitMt: Double = 100.0
    var lcfKeepAp: Bool = false
    var marks: DraftMarksConfig = DraftMarksConfig()
    var holds: [HoldSpec] = []
    var hydrostatics: [HydroRow] = []

    enum CodingKeys: String, CodingKey {
        case name, imo, flag, pol, pod, lbp, lightship, constant, marks, holds, hydrostatics
        case cargoDesc = "cargo_desc"
        case refDens = "ref_dens"
        case keelThickness = "keel_thickness"
        case targetCargo = "target_cargo"
        case llSummer = "ll_summer"
        case llTropical = "ll_tropical"
        case llWinter = "ll_winter"
        case fwaMm = "fwa_mm"
        case maxFwCap = "max_fw_cap"
        case tableUnitMt = "table_unit_mt"
        case lcfKeepAp = "lcf_keep_ap"
    }
}

struct ManualHydroInput: Codable, Equatable {
    var draftLo: Double? = nil
    var draftHi: Double? = nil
    var dispLo: Double? = nil
    var dispHi: Double? = nil
    var tpcLo: Double? = nil
    var tpcHi: Double? = nil
    var lcfLo: Double? = nil
    var lcfHi: Double? = nil
    var lcfType: String = "lcf"
    var lcaConfirmed: Bool = false
    var lcaDismissed: Bool = false
    var mctPDLo: Double? = nil
    var mctPVLo: Double? = nil
    var mctPDHi: Double? = nil
    var mctPVHi: Double? = nil
    var mctMDLo: Double? = nil
    var mctMVLo: Double? = nil
    var mctMDHi: Double? = nil
    var mctMVHi: Double? = nil
    var legacyDisp: Double? = nil
    var legacyTpc: Double? = nil
    var legacyLcf: Double? = nil
    var legacyMctM: Double? = nil
    var legacyMctP: Double? = nil

    enum CodingKeys: String, CodingKey {
        case draftLo = "draft_lo", draftHi = "draft_hi"
        case dispLo = "disp_lo", dispHi = "disp_hi"
        case tpcLo = "tpc_lo", tpcHi = "tpc_hi"
        case lcfLo = "lcf_lo", lcfHi = "lcf_hi"
        case lcfType = "lcf_type", lcaConfirmed = "lca_confirmed", lcaDismissed = "lca_dismissed"
        case mctPDLo = "mct_p_d_lo", mctPVLo = "mct_p_v_lo", mctPDHi = "mct_p_d_hi", mctPVHi = "mct_p_v_hi"
        case mctMDLo = "mct_m_d_lo", mctMVLo = "mct_m_v_lo", mctMDHi = "mct_m_d_hi", mctMVHi = "mct_m_v_hi"
        case legacyDisp = "legacy_disp", legacyTpc = "legacy_tpc", legacyLcf = "legacy_lcf"
        case legacyMctM = "legacy_mct_m", legacyMctP = "legacy_mct_p"
    }
}

struct Deductibles: Codable, Equatable {
    var bw: Double = 0
    var fw: Double = 0
    var hsfo: Double = 0
    var vlsfo: Double = 0
    var lsmgo: Double = 0
    var lo: Double = 0
    var other: Double = 0
}

struct SurveyStageInput: Codable, Equatable {
    var date: String = ""
    var ap: Double? = nil
    var aftStbd: Double? = nil
    var mp: Double? = nil
    var ms: Double? = nil
    var fp: Double? = nil
    var fs: Double? = nil
    var aftMark: String = "A"
    var midMark: String = "A"
    var fwdMark: String = "A"
    var hydroMode: String = "csv"
    var manualHydro: ManualHydroInput = ManualHydroInput()
    var dockDens: Double? = 1.025
    var deductibles: Deductibles = Deductibles()

    enum CodingKeys: String, CodingKey {
        case date, ap, mp, ms, fp, fs, deductibles
        case aftStbd = "as_"
        case aftMark = "aft_mark"
        case midMark = "mid_mark"
        case fwdMark = "fwd_mark"
        case hydroMode = "hydro_mode"
        case manualHydro = "manual_hydro"
        case dockDens = "dock_dens"
    }
}

struct SurveyGeometry: Codable, Equatable {
    var lbp: Double
    var lbm: Double
    var aftObs: Double
    var midObs: Double
    var fwdObs: Double
    var aftCorr: Double
    var midCorr: Double
    var fwdCorr: Double
    var aft: Double
    var mid: Double
    var fwd: Double
    var apparentTrim: Double
    var trueTrim: Double
    var meanOfMeans: Double
    var quarterMean: Double
    var hogSag: Double
    var lookupDraft: Double

    enum CodingKeys: String, CodingKey {
        case lbp, lbm, aft, mid, fwd
        case aftObs = "aft_obs", midObs = "mid_obs", fwdObs = "fwd_obs"
        case aftCorr = "aft_corr", midCorr = "mid_corr", fwdCorr = "fwd_corr"
        case apparentTrim = "apparent_trim", trueTrim = "true_trim"
        case meanOfMeans = "mean_of_means", quarterMean = "quarter_mean"
        case hogSag = "hog_sag", lookupDraft = "lookup_draft"
    }
}

struct SurveyHydroResult: Codable, Equatable {
    var disp: Double
    var tpc: Double
    var lcfRaw: Double
    var lcfSurvey: Double
    var mctM: Double
    var mctP: Double
    var mtcMean: Double
    var dmz: Double
    var note: String
    var clamped: Bool

    enum CodingKeys: String, CodingKey {
        case disp, tpc, dmz, note, clamped
        case lcfRaw = "lcf_raw", lcfSurvey = "lcf_survey"
        case mctM = "mct_m", mctP = "mct_p", mtcMean = "mtc_mean"
    }
}

struct SurveyStageResult: Codable, Equatable {
    var valid: Bool = false
    var error: String? = nil
    var date: String = ""
    var geom: SurveyGeometry? = nil
    var hydro: SurveyHydroResult? = nil
    var dockDens: Double = 1.025
    var refDens: Double = 1.025
    var deductibles: Deductibles = Deductibles()
    var deductiblesTotal: Double = 0
    var firstTrimCorr: Double = 0
    var secondTrimCorr: Double = 0
    var trimCorrDisp: Double = 0
    var densityCorr: Double = 0
    var correctedDisp: Double = 0
    var netDisp: Double = 0
    var dwt: Double? = nil
    var cargoOnBoard: Double? = nil

    enum CodingKeys: String, CodingKey {
        case valid, error, date, geom, hydro, deductibles, dwt
        case dockDens = "dock_dens", refDens = "ref_dens"
        case deductiblesTotal = "deductibles_total"
        case firstTrimCorr = "first_trim_corr", secondTrimCorr = "second_trim_corr"
        case trimCorrDisp = "trim_corr_disp", densityCorr = "density_corr"
        case correctedDisp = "corrected_disp", netDisp = "net_disp"
        case cargoOnBoard = "cargo_on_board"
    }
}

struct AllSurveysResult: Codable, Equatable {
    var initial: SurveyStageResult = SurveyStageResult()
    var intermediate: SurveyStageResult = SurveyStageResult()
    var finalStage: SurveyStageResult = SurveyStageResult()
    var loadedCargo: Double? = nil
    var isDischarging: Bool = false
    var sourceLabel: String = ""
    var targetCargo: Double? = nil
    var remainingCargo: Double? = nil
    var activeStageForTrim: Int = 2

    enum CodingKeys: String, CodingKey {
        case initial, intermediate
        case finalStage = "final_stage"
        case loadedCargo = "loaded_cargo"
        case isDischarging = "is_discharging"
        case sourceLabel = "source_label"
        case targetCargo = "target_cargo"
        case remainingCargo = "remaining_cargo"
        case activeStageForTrim = "active_stage_for_trim"
    }

    func stageAt(_ idx: Int) -> SurveyStageResult {
        switch idx {
        case 0: return initial
        case 1: return intermediate
        default: return finalStage
        }
    }
}

struct HoldDelta: Codable, Equatable {
    var dA: Double
    var dF: Double
    var dTrim: Double
    enum CodingKeys: String, CodingKey {
        case dA = "d_a", dF = "d_f", dTrim = "d_trim"
    }
}

struct TrimmingTableRow: Codable, Equatable, Identifiable {
    var id: Double { draft }
    var draft: Double
    var disp: Double?
    var tpc: Double
    var mtc: Double
    var lcf: Double
    var holds: [HoldDelta]
}

struct TrimmingTable: Codable, Equatable {
    var lbp: Double
    var unitW: Double
    var minDraft: Double
    var maxDraft: Double
    var rows: [TrimmingTableRow]

    enum CodingKeys: String, CodingKey {
        case lbp, rows
        case unitW = "unit_w", minDraft = "min_draft", maxDraft = "max_draft"
    }
}

struct PouringStageResult: Codable, Equatable, Identifiable {
    var id: Int { step }
    var step: Int
    var label: String
    var holdIdx: Int?
    var holdName: String?
    var weightMt: Double
    var tableDa: Double?
    var tableDf: Double?
    var unitW: Double
    var stepDa: Double
    var stepDm: Double
    var stepDf: Double
    var da: Double
    var dm: Double
    var df: Double
    var qm: Double
    var trim: Double
    var flag: String
    var clamped: Bool

    enum CodingKeys: String, CodingKey {
        case step, label, da, dm, df, qm, trim, flag, clamped
        case holdIdx = "hold_idx", holdName = "hold_name", weightMt = "weight_mt"
        case tableDa = "table_da", tableDf = "table_df", unitW = "unit_w"
        case stepDa = "step_da", stepDm = "step_dm", stepDf = "step_df"
    }
}

struct TrimmingRequest: Codable, Equatable {
    var mode: Int = 2
    var cargoSource: String = "auto"
    var manualCargoMt: Double? = 4000
    var maxMidDraftM: Double? = 18.20
    var maxDraftCapMode: String = "max"
    var initialAft: Double = 17.50
    var initialMid: Double = 17.20
    var initialFwd: Double = 16.80
    var reqTrimValue: Double = 0.40
    var reqTrimDir: String = "STERN"
    var selectedHolds: [Int] = [0, 8]
    var pouringSequence: [Int] = [0, 8]
    var constraint3h: String = "EQUAL_MID"
    var fixedSlot: Int = 1
    var fixedWeightMt: Double = 1000
    var ratioSlotA: Int = 0
    var ratioSlotB: Int = 2
    var ratioA: Double = 50
    var ratioB: Double = 50
    var dockDens: Double? = 1.025
    var dockDensSource: String = "Final Survey"
    var blRemainingMt: Double? = nil
    var isDischarging: Bool = false

    enum CodingKeys: String, CodingKey {
        case mode
        case cargoSource = "cargo_source", manualCargoMt = "manual_cargo_mt"
        case maxMidDraftM = "max_mid_draft_m", maxDraftCapMode = "max_draft_cap_mode"
        case initialAft = "initial_aft", initialMid = "initial_mid", initialFwd = "initial_fwd"
        case reqTrimValue = "req_trim_value", reqTrimDir = "req_trim_dir"
        case selectedHolds = "selected_holds", pouringSequence = "pouring_sequence"
        case constraint3h = "constraint_3h", fixedSlot = "fixed_slot", fixedWeightMt = "fixed_weight_mt"
        case ratioSlotA = "ratio_slot_a", ratioSlotB = "ratio_slot_b"
        case ratioA = "ratio_a", ratioB = "ratio_b"
        case dockDens = "dock_dens", dockDensSource = "dock_dens_source"
        case blRemainingMt = "bl_remaining_mt", isDischarging = "is_discharging"
    }
}

struct HoldAllocationResult: Codable, Equatable, Identifiable {
    var id: Int { holdIdx }
    var holdIdx: Int
    var name: String
    var lcgMid: Double
    var weightMt: Double
    var sharePct: Double
    var dA: Double
    var dM: Double
    var dF: Double
    var dTrim: Double

    enum CodingKeys: String, CodingKey {
        case name
        case holdIdx = "hold_idx", lcgMid = "lcg_mid"
        case weightMt = "weight_mt", sharePct = "share_pct"
        case dA = "d_a", dM = "d_m", dF = "d_f", dTrim = "d_trim"
    }
}

struct TrimmingResult: Codable, Equatable {
    var valid: Bool = false
    var error: String? = nil
    var mode: Int = 2
    var totalCargoMt: Double = 0
    var maxDraftRefinedW: Double? = nil
    var isCappedToBl: Bool = false
    var exceedsBlByMt: Double? = nil
    var shortOfBlMt: Double? = nil
    var solverConverged: Bool = false
    var initQm: Double = 0
    var midQm: Double = 0
    var reqTrimM: Double = 0
    var initTrimM: Double = 0
    var reqDeltaTrimM: Double = 0
    var mtcEff: Double = 0
    var tpcEff: Double = 0
    var lcfMid: Double = 0
    var reqLcgMid: Double? = nil
    var trimMomentTm: Double? = nil
    var constraintNote: String = ""
    var dockDens: Double = 1.025
    var refDens: Double = 1.025
    var dockDensSource: String = ""
    var allocations: [HoldAllocationResult] = []
    var pouringStages: [PouringStageResult] = []
    var warnings: [String] = []
    var infoNotes: [String] = []
    var anyClamped: Bool = false

    enum CodingKeys: String, CodingKey {
        case valid, error, mode, allocations, warnings
        case totalCargoMt = "total_cargo_mt", maxDraftRefinedW = "max_draft_refined_w"
        case isCappedToBl = "is_capped_to_bl", exceedsBlByMt = "exceeds_bl_by_mt"
        case shortOfBlMt = "short_of_bl_mt", solverConverged = "solver_converged"
        case initQm = "init_qm", midQm = "mid_qm", reqTrimM = "req_trim_m"
        case initTrimM = "init_trim_m", reqDeltaTrimM = "req_delta_trim_m"
        case mtcEff = "mtc_eff", tpcEff = "tpc_eff", lcfMid = "lcf_mid"
        case reqLcgMid = "req_lcg_mid", trimMomentTm = "trim_moment_tm"
        case constraintNote = "constraint_note", dockDens = "dock_dens"
        case refDens = "ref_dens", dockDensSource = "dock_dens_source"
        case pouringStages = "pouring_stages", infoNotes = "info_notes"
        case anyClamped = "any_clamped"
    }
}

struct LegConsumptionRates: Codable, Equatable {
    var outHsfo: Double = 0
    var outVlsfo: Double = 0
    var outMgo: Double = 0
    var outFw: Double = 0
    var madeOutFw: Double = 0
    var ecaHsfo: Double = 0
    var ecaVlsfo: Double = 0
    var ecaMgo: Double = 0
    var ecaFw: Double = 0
    var madeEcaFw: Double = 0
    var portHsfo: Double = 0
    var portVlsfo: Double = 0
    var portMgo: Double = 0
    var portFw: Double = 0
    var madePortFw: Double = 0

    enum CodingKeys: String, CodingKey {
        case outHsfo = "out_hsfo", outVlsfo = "out_vlsfo", outMgo = "out_mgo"
        case outFw = "out_fw", madeOutFw = "made_out_fw"
        case ecaHsfo = "eca_hsfo", ecaVlsfo = "eca_vlsfo", ecaMgo = "eca_mgo"
        case ecaFw = "eca_fw", madeEcaFw = "made_eca_fw"
        case portHsfo = "port_hsfo", portVlsfo = "port_vlsfo", portMgo = "port_mgo"
        case portFw = "port_fw", madePortFw = "made_port_fw"
    }
}

struct LoadablePortInput: Codable, Equatable {
    var name: String = ""
    var role: String = "pass"
    var fixedCargo: Double = 0
    var distOut: Double = 0
    var distEca: Double = 0
    var spdOut: Double = 12.5
    var spdIn: Double = 11.5
    var rates: LegConsumptionRates = LegConsumptionRates()
    var inportDays: Double = 0
    var bunkHsfo: Double = 0
    var bunkVlsfo: Double = 0
    var bunkMgo: Double = 0
    var supplyFw: Double = 0
    var arrBw: Double? = nil
    var depBw: Double? = nil
    var arrLo: Double? = nil
    var depLo: Double? = nil
    var arrOther: Double? = nil
    var depOther: Double? = nil
    var robOverrides: [String: Double] = [:]
    var draftEnabled: Bool = false
    var maxDraft: Double? = nil
    var dens: Double? = 1.025
    var dwaMode: String = "berth"
    var sag: Double = 0

    enum CodingKeys: String, CodingKey {
        case name, role, rates, dens, sag
        case fixedCargo = "fixed_cargo", distOut = "dist_out", distEca = "dist_eca"
        case spdOut = "spd_out", spdIn = "spd_in", inportDays = "inport_days"
        case bunkHsfo = "bunk_hsfo", bunkVlsfo = "bunk_vlsfo", bunkMgo = "bunk_mgo"
        case supplyFw = "supply_fw", arrBw = "arr_bw", depBw = "dep_bw"
        case arrLo = "arr_lo", depLo = "dep_lo", arrOther = "arr_other", depOther = "dep_other"
        case robOverrides = "rob_overrides", draftEnabled = "draft_enabled"
        case maxDraft = "max_draft", dwaMode = "dwa_mode"
    }
}

struct LoadableRequest: Codable, Equatable {
    var reserveDays: Double = 5
    var robHsfo: Double = 650
    var robVlsfo: Double = 0
    var robMgo: Double = 120
    var robFw: Double = 180
    var robBw: Double = 200
    var robLo: Double = 30
    var robOther: Double = 40
    var ports: [LoadablePortInput] = []
    var cubicEnabled: Bool = true
    var sfMode: String = "common"
    var sfUnit: String = "m3mt"
    var commonSf: Double = 1.25
    var holdSf: [Double] = []
    var holdEnabled: [Bool] = []
    var brokenStowPct: Double = 0
    var marginMode: String = "mt"
    var marginVal: Double = 0

    enum CodingKeys: String, CodingKey {
        case ports
        case reserveDays = "reserve_days", robHsfo = "rob_hsfo", robVlsfo = "rob_vlsfo"
        case robMgo = "rob_mgo", robFw = "rob_fw", robBw = "rob_bw", robLo = "rob_lo", robOther = "rob_other"
        case cubicEnabled = "cubic_enabled", sfMode = "sf_mode", sfUnit = "sf_unit"
        case commonSf = "common_sf", holdSf = "hold_sf", holdEnabled = "hold_enabled"
        case brokenStowPct = "broken_stow_pct", marginMode = "margin_mode", marginVal = "margin_val"
    }
}

struct RobSnapshot: Codable, Equatable {
    var hsfo: Double = 0
    var vlsfo: Double = 0
    var mgo: Double = 0
    var fw: Double = 0
    var bw: Double = 0
    var lo: Double = 0
    var other: Double = 0
    var total: Double = 0
}

struct ReqStartRob: Codable, Equatable {
    var hsfo: Double = 0
    var vlsfo: Double = 0
    var mgo: Double = 0
    var fw: Double = 0
}

struct LoadableConstraint: Codable, Equatable, Identifiable {
    var id: String
    var label: String
    var maxCargoMt: Double
    var detail: String
    var clamped: Bool
    var isRobOverride: Bool

    enum CodingKeys: String, CodingKey {
        case id, label, detail, clamped
        case maxCargoMt = "max_cargo_mt", isRobOverride = "is_rob_override"
    }
}

struct LoadableHoldRow: Codable, Equatable, Identifiable {
    var id: Int { idx }
    var idx: Int
    var name: String
    var enabled: Bool = true
    var capM3: Double = 0
    var rawSf: Double = 0
    var sfM3Mt: Double? = nil
    var maxMt: Double = 0
    var shareMt: Double = 0

    enum CodingKeys: String, CodingKey {
        case idx, name, enabled
        case capM3 = "cap_m3", rawSf = "raw_sf", sfM3Mt = "sf_m3_mt"
        case maxMt = "max_mt", shareMt = "share_mt"
    }
}

struct LoadablePortResult: Codable, Equatable, Identifiable {
    var id: Int { idx }
    var idx: Int
    var name: String
    var role: String
    var isStart: Bool
    var dOut: Double = 0
    var dEca: Double = 0
    var pDays: Double = 0
    var legHsfo: Double = 0
    var legVlsfo: Double = 0
    var legMgo: Double = 0
    var legFwCons: Double = 0
    var legFwMade: Double = 0
    var arrRob: RobSnapshot
    var depRob: RobSnapshot
    var arrDens: Double = 1.025
    var depDens: Double = 1.025
    var arrDisp: Double = 0
    var depDisp: Double = 0
    var arrCargo: Double = 0
    var depCargo: Double = 0
    var estArrDraft: Double?
    var estDepDraft: Double?
    var dwaM: Double = 0
    var fwaM: Double = 0
    var dispMax: Double? = nil
    var wLimit: Double? = nil

    enum CodingKeys: String, CodingKey {
        case idx, name, role
        case isStart = "is_start", dOut = "d_out", dEca = "d_eca", pDays = "p_days"
        case legHsfo = "leg_hsfo", legVlsfo = "leg_vlsfo", legMgo = "leg_mgo"
        case legFwCons = "leg_fw_cons", legFwMade = "leg_fw_made"
        case arrRob = "arr_rob", depRob = "dep_rob"
        case arrDens = "arr_dens", depDens = "dep_dens"
        case arrDisp = "arr_disp", depDisp = "dep_disp"
        case arrCargo = "arr_cargo", depCargo = "dep_cargo"
        case estArrDraft = "est_arr_draft", estDepDraft = "est_dep_draft"
        case dwaM = "dwa_m", fwaM = "fwa_m", dispMax = "disp_max", wLimit = "w_limit"
    }
}

struct LoadableResult: Codable, Equatable {
    var valid: Bool = false
    var error: String? = nil
    var missingFwCap: Bool = false
    var seaDays: Double = 0
    var inportDays: Double = 0
    var totalDays: Double = 0
    var totDistOut: Double = 0
    var totDistEca: Double = 0
    var totHsfo: Double = 0
    var totVlsfo: Double = 0
    var totMgo: Double = 0
    var totFwCons: Double = 0
    var totFwMade: Double = 0
    var totFwNet: Double = 0
    var startRob: RobSnapshot = RobSnapshot()
    var reqStartRob: ReqStartRob = ReqStartRob()
    var robWarnings: [String] = []
    var robOverrideWarnings: [String] = []
    var portResults: [LoadablePortResult] = []
    var holdRows: [LoadableHoldRow] = []
    var totalCapM3: Double = 0
    var wCubic: Double = 0
    var constraints: [LoadableConstraint] = []
    var governing: LoadableConstraint? = nil
    var marginMt: Double = 0
    var wLoadable: Double = 0
    var totalFixedLoaded: Double = 0
    var totalVoyCargo: Double = 0
    var cubicFillPct: Double? = nil
    var anyClamped: Bool = false
    var estDepDraft: Double? = nil
    var estArrDraft: Double? = nil

    enum CodingKeys: String, CodingKey {
        case valid, error, constraints, governing
        case missingFwCap = "missing_fw_cap"
        case seaDays = "sea_days", inportDays = "inport_days", totalDays = "total_days"
        case totDistOut = "tot_dist_out", totDistEca = "tot_dist_eca"
        case totHsfo = "tot_hsfo", totVlsfo = "tot_vlsfo", totMgo = "tot_mgo"
        case totFwCons = "tot_fw_cons", totFwMade = "tot_fw_made", totFwNet = "tot_fw_net"
        case startRob = "start_rob", reqStartRob = "req_start_rob"
        case robWarnings = "rob_warnings", robOverrideWarnings = "rob_override_warnings"
        case portResults = "port_results", holdRows = "hold_rows", totalCapM3 = "total_cap_m3"
        case wCubic = "w_cubic", marginMt = "margin_mt", wLoadable = "w_loadable"
        case totalFixedLoaded = "total_fixed_loaded", totalVoyCargo = "total_voy_cargo"
        case cubicFillPct = "cubic_fill_pct", anyClamped = "any_clamped"
        case estDepDraft = "est_dep_draft", estArrDraft = "est_arr_draft"
    }
}

struct VesselPresetBundle: Codable, Equatable {
    var vessel: VesselParticulars
    var surveys: [SurveyStageInput]
    var defaultSel2: [Int]
    var defaultSel3: [Int]
    var loadable: LoadableRequest

    enum CodingKeys: String, CodingKey {
        case vessel, surveys, loadable
        case defaultSel2 = "default_sel2", defaultSel3 = "default_sel3"
    }
}

struct CsvMapping: Codable, Equatable {
    var draftCol: Int
    var dispCol: Int
    var tpcCol: Int
    var mtcCol: Int
    var lcfCol: Int
    enum CodingKeys: String, CodingKey {
        case draftCol = "draft_col", dispCol = "disp_col", tpcCol = "tpc_col"
        case mtcCol = "mtc_col", lcfCol = "lcf_col"
    }
}

struct CsvParsePreview: Codable, Equatable {
    var valid: Bool = false
    var error: String? = nil
    var delimName: String = ""
    var hasHeader: Bool = true
    var lineCount: Int = 0
    var colCount: Int = 0
    var headers: [String] = []
    var previewRows: [[String]] = []
    var guessedMapping: CsvMapping = CsvMapping(draftCol: 0, dispCol: 1, tpcCol: 2, mtcCol: 4, lcfCol: 3)

    enum CodingKeys: String, CodingKey {
        case valid, error, headers
        case delimName = "delim_name"
        case hasHeader = "has_header"
        case lineCount = "line_count"
        case colCount = "col_count"
        case previewRows = "preview_rows"
        case guessedMapping = "guessed_mapping"
    }
}

struct CsvImportAnalysis: Codable, Equatable {
    var mode: String = "None"
    var note: String = ""
    var duplicateCount: Int = 0
    var rawRows: [HydroRow] = []
    var convertedRows: [HydroRow] = []

    enum CodingKeys: String, CodingKey {
        case mode, note
        case duplicateCount = "duplicate_count"
        case rawRows = "raw_rows", convertedRows = "converted_rows"
    }
}

struct SurveyPdfBannerItem: Codable, Equatable {
    var label: String
    var value: String
}

struct SurveyPdfObservedRow: Codable, Equatable {
    var station: String
    var initPort: String
    var initStbd: String
    var initMean: String
    var initCorr: String
    var endPort: String
    var endStbd: String
    var endMean: String
    var endCorr: String

    enum CodingKeys: String, CodingKey {
        case station
        case initPort = "init_port", initStbd = "init_stbd", initMean = "init_mean", initCorr = "init_corr"
        case endPort = "end_port", endStbd = "end_stbd", endMean = "end_mean", endCorr = "end_corr"
    }
}

struct SurveyPdfLedgerItem: Codable, Equatable {
    var itemType: String
    var label: String
    var col1: String
    var col2: String
    var tone: String

    enum CodingKeys: String, CodingKey {
        case label, col1, col2, tone
        case itemType = "item_type"
    }
}

struct SurveyPdfSignature: Codable, Equatable {
    var label: String
    var name: String
    var date: String
}

struct SurveyPdfReport: Codable, Equatable {
    var title: String = "DRAFT SURVEY REPORT"
    var isCompare: Bool = true
    var endColLabel: String = "Final"
    var banner: [SurveyPdfBannerItem] = []
    var infoStrip: [SurveyPdfBannerItem] = []
    var observedRows: [SurveyPdfObservedRow] = []
    var observedNote: String = ""
    var calcRows: [SurveyPdfLedgerItem] = []
    var deductRows: [SurveyPdfLedgerItem] = []
    var resultRows: [SurveyPdfLedgerItem] = []
    var remark: String = ""
    var signatures: [SurveyPdfSignature] = []
    var pageFooter: String = ""

    enum CodingKeys: String, CodingKey {
        case title, banner, remark, signatures
        case isCompare = "is_compare", endColLabel = "end_col_label"
        case infoStrip = "info_strip", observedRows = "observed_rows"
        case observedNote = "observed_note", calcRows = "calc_rows"
        case deductRows = "deduct_rows", resultRows = "result_rows"
        case pageFooter = "page_footer"
    }
}

struct TrimLookupResult: Codable, Equatable {
    var qmDraft: Double = 0
    var unitW: Double = 100
    var disp: Double? = nil
    var tpc: Double = 0
    var mtc: Double = 0
    var lcf: Double = 0
    var holds: [HoldDelta] = []
    var clamped: Bool = false

    enum CodingKeys: String, CodingKey {
        case disp, tpc, mtc, lcf, holds, clamped
        case qmDraft = "qm_draft"
        case unitW = "unit_w"
    }
}

struct ReportSignatureSlot: Codable, Equatable, Identifiable {
    var id: String { pos }
    var pos: String
    var enabled: Bool
    var label: String
    var name: String

    static func defaults() -> [ReportSignatureSlot] {
        [
            ReportSignatureSlot(pos: "Left", enabled: true, label: "Chief Officer", name: ""),
            ReportSignatureSlot(pos: "Centre", enabled: true, label: "Master", name: ""),
            ReportSignatureSlot(pos: "Right", enabled: true, label: "Draft Surveyor", name: "")
        ]
    }
}

struct SavedSurveyRecord: Codable, Equatable, Identifiable {
    var id: String
    var name: String
    var savedAt: String
    var vesselName: String
    var imo: String
    var pol: String
    var pod: String
    var cargoDesc: String
    var targetCargo: Double?
    var loadedCargoMt: Double?
    var comparePair: String
    var reportRemark: String
    var surveys: [SurveyStageInput]
}

struct CsvMapperState: Identifiable, Equatable {
    var id: String = UUID().uuidString
    var rawText: String
    var sourceLabel: String
    var preview: CsvParsePreview
    var hasHeader: Bool
    var mapping: CsvMapping
    var analysis: CsvImportAnalysis
    var awaitingLcfConfirm: Bool = false
}
