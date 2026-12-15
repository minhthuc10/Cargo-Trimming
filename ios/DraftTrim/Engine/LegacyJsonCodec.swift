import Foundation

struct ParsedVesselState {
    var id: String? = nil
    var updatedAt: String = ""
    var vessel: VesselParticulars = VesselParticulars()
    var surveys: [SurveyStageInput] = [SurveyStageInput(), SurveyStageInput(), SurveyStageInput()]
    var comparePair: String = "0-2"
    var trimmingRequest: TrimmingRequest = TrimmingRequest()
    var sel2: [Int] = [0, 1]
    var seq2: [Int] = [0, 1]
    var sel3: [Int] = [0, 1, 2]
    var seq3: [Int] = [0, 1, 2]
    var tableLookupDraft: Double? = nil
    var tableDimUnit: String = "m"
    var loadableRequest: LoadableRequest = LoadableRequest()
    var reportIsCompare: Bool = true
    var reportSingleStageIdx: Int = 2
    var reportRemark: String = ""
    var signatures: [ReportSignatureSlot] = ReportSignatureSlot.defaults()
}

struct ImportedJsonResult {
    var isFleet: Bool
    var activeId: String?
    var vessels: [ParsedVesselState]
    var savedSurveys: [SavedSurveyRecord]
}

enum LegacyJsonCodecError: LocalizedError {
    case empty
    case invalidRoot
    case unrecognized

    var errorDescription: String? {
        switch self {
        case .empty: return "Empty JSON file"
        case .invalidRoot: return "JSON root must be an object"
        case .unrecognized: return "Unrecognized vessel JSON structure"
        }
    }
}

enum LegacyJsonCodec {
    static func parseFlexDoubleString(_ raw: String?) -> Double? {
        guard let raw else { return nil }
        var s = raw.trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: "−", with: "-")
            .replacingOccurrences(of: "–", with: "-")
        if s.isEmpty || s == "-" || s == "+" || s == "." || s == "-." || s == "+." { return nil }
        if s.contains(",") {
            if s.contains(".") {
                if let lastComma = s.lastIndex(of: ","), let lastDot = s.lastIndex(of: ".") {
                    if lastComma < lastDot {
                        s = s.replacingOccurrences(of: ",", with: "")
                    } else {
                        s = s.replacingOccurrences(of: ".", with: "").replacingOccurrences(of: ",", with: ".")
                    }
                }
            } else if s.range(of: #"^[+-]?\d{1,3}(,\d{3})+$"#, options: .regularExpression) != nil {
                s = s.replacingOccurrences(of: ",", with: "")
            } else if s.filter({ $0 == "," }).count == 1 {
                s = s.replacingOccurrences(of: ",", with: ".")
            }
        }
        guard let d = Double(s), d.isFinite else { return nil }
        return d
    }

    static func parseFlexDouble(_ any: Any?) -> Double? {
        guard let any else { return nil }
        if any is NSNull { return nil }
        if let n = any as? NSNumber {
            // Avoid treating Bool as Number
            if CFGetTypeID(n) == CFBooleanGetTypeID() { return nil }
            let d = n.doubleValue
            return d.isFinite ? d : nil
        }
        if let s = any as? String {
            return parseFlexDoubleString(s)
        }
        return nil
    }

    private static func str(_ dict: [String: Any], _ keys: [String], default def: String = "") -> String {
        for k in keys {
            if let v = dict[k], !(v is NSNull) {
                if let s = v as? String { return s }
                if let n = v as? NSNumber, CFGetTypeID(n) != CFBooleanGetTypeID() { return n.stringValue }
            }
        }
        return def
    }

    private static func dbl(_ dict: [String: Any], _ keys: [String]) -> Double? {
        for k in keys {
            if let v = dict[k], let d = parseFlexDouble(v) { return d }
        }
        return nil
    }

    private static func boolVal(_ dict: [String: Any], _ keys: [String], default def: Bool = false) -> Bool {
        for k in keys {
            guard let v = dict[k], !(v is NSNull) else { continue }
            if let b = v as? Bool { return b }
            if let n = v as? NSNumber {
                if CFGetTypeID(n) == CFBooleanGetTypeID() { return n.boolValue }
                return n.doubleValue != 0
            }
            if let s = v as? String {
                let low = s.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
                if low == "true" || low == "1" || low == "yes" { return true }
                if low == "false" || low == "0" || low == "no" || low.isEmpty { return false }
            }
        }
        return def
    }

    private static func obj(_ dict: [String: Any], _ keys: [String]) -> [String: Any]? {
        for k in keys {
            if let o = dict[k] as? [String: Any] { return o }
        }
        return nil
    }

    private static func arr(_ dict: [String: Any], _ keys: [String]) -> [Any]? {
        for k in keys {
            if let a = dict[k] as? [Any] { return a }
        }
        return nil
    }

    static func parseImportData(_ data: Data) throws -> ImportedJsonResult {
        var text = String(decoding: data, as: UTF8.self)
        if text.hasPrefix("\u{FEFF}") { text.removeFirst() }
        text = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else { throw LegacyJsonCodecError.empty }
        guard let cleanedData = text.data(using: .utf8),
              let raw = try JSONSerialization.jsonObject(with: cleanedData, options: []) as? [String: Any] else {
            throw LegacyJsonCodecError.invalidRoot
        }

        // Case 1: Multi-vessel Fleet JSON (legacy `cargo-trimming-fleet` or native `FleetStoragePayload`)
        if let vesselsArr = arr(raw, ["vessels"]), !vesselsArr.isEmpty {
            var parsed: [ParsedVesselState] = []
            for item in vesselsArr {
                guard let entry = item as? [String: Any] else { continue }
                let id = str(entry, ["id"]).isEmpty ? nil : str(entry, ["id"])
                let updatedAt = str(entry, ["updatedAt"])
                let payload = obj(entry, ["data", "state"]) ?? entry
                if let st = parseSingleVessel(payload, id: id, updatedAt: updatedAt) {
                    parsed.append(st)
                }
            }
            guard !parsed.isEmpty else { throw LegacyJsonCodecError.unrecognized }
            let saved = parseSavedSurveys(arr(raw, ["savedSurveys", "saved_surveys"]))
            let aid = str(raw, ["activeId", "active_id"])
            return ImportedJsonResult(isFleet: true, activeId: aid.isEmpty ? nil : aid, vessels: parsed, savedSurveys: saved)
        }

        // Case 2: Single vessel JSON (structured legacy, flat legacy, or native PersistedAppState)
        guard let single = parseSingleVessel(raw, id: nil, updatedAt: "") else {
            throw LegacyJsonCodecError.unrecognized
        }
        let saved = parseSavedSurveys(arr(raw, ["savedSurveys", "saved_surveys"]))
        return ImportedJsonResult(isFleet: false, activeId: single.id, vessels: [single], savedSurveys: saved)
    }

    private static func parseSingleVessel(_ root: [String: Any], id: String?, updatedAt: String) -> ParsedVesselState? {
        let vSrc = obj(root, ["vessel"]) ?? root
        let signals = ["v_name", "name", "s_lbp", "lbp", "holds", "hydrostatics", "marks", "v_lightship", "lightship", "holdCount"]
        guard signals.contains(where: { vSrc[$0] != nil }) else { return nil }

        let holdsArr = arr(vSrc, ["holds"])
        let rawHc = Int(dbl(vSrc, ["holdCount"]) ?? Double(holdsArr?.count ?? 5))
        let holdCount = max(2, min(12, rawHc))

        let lbp = (dbl(vSrc, ["s_lbp", "lbp"]).flatMap { $0 > 0 ? $0 : nil }) ?? 190.0
        let refDens = (dbl(vSrc, ["v_refDens", "ref_dens", "refDens"]).flatMap { $0 > 0 ? $0 : nil }) ?? 1.025
        let lightship = dbl(vSrc, ["v_lightship", "lightship"]) ?? 10000.0
        let constant = dbl(vSrc, ["v_constant", "constant"]) ?? 0.0
        let keel = dbl(vSrc, ["v_keel", "keel_thickness", "keelThickness"]) ?? 0.0
        let tableUnit = (dbl(vSrc, ["s_tableUnit", "table_unit_mt", "tableUnitMt"]).flatMap { $0 > 0 ? $0 : nil }) ?? 100.0
        let dimUnit = (str(vSrc, ["s_tableDimUnit", "tableDimUnit"]) == "cm" || str(root, ["tableDimUnit"]) == "cm") ? "cm" : "m"

        let marks: DraftMarksConfig
        if let m = obj(vSrc, ["marks"]) {
            marks = DraftMarksConfig(
                aftA: dbl(m, ["aA", "aft_a", "aftA"]),
                midA: dbl(m, ["mA", "mid_a", "midA"]),
                fwdA: dbl(m, ["fA", "fwd_a", "fwdA"]),
                aftB: dbl(m, ["aB", "aft_b", "aftB"]),
                midB: dbl(m, ["mB", "mid_b", "midB"]),
                fwdB: dbl(m, ["fB", "fwd_b", "fwdB"]),
                lbmA: dbl(m, ["lbmA", "lbm_a"]),
                lbmB: dbl(m, ["lbmB", "lbm_b"])
            )
        } else {
            marks = DraftMarksConfig(aftA: 0, midA: 0, fwdA: 0, aftB: nil, midB: nil, fwdB: nil)
        }

        let holds = parseHolds(holdsArr, holdCount: holdCount, lbp: lbp)
        let hydrostatics = parseHydrostatics(arr(vSrc, ["hydrostatics"]))
        let vName = str(vSrc, ["v_name", "name"], default: "Imported Vessel").trimmingCharacters(in: .whitespacesAndNewlines)

        let vessel = VesselParticulars(
            name: vName.isEmpty ? "Imported Vessel" : vName,
            imo: str(vSrc, ["v_imo", "imo"]),
            flag: str(vSrc, ["v_flag", "flag"]),
            pol: str(vSrc, ["v_pol", "pol"]),
            pod: str(vSrc, ["v_pod", "pod"]),
            cargoDesc: str(vSrc, ["v_cargoDesc", "cargo_desc", "cargoDesc"]),
            lbp: lbp,
            refDens: refDens,
            lightship: lightship,
            constant: constant,
            keelThickness: keel,
            targetCargo: dbl(vSrc, ["v_targetCargo", "target_cargo", "targetCargo"]),
            llSummer: dbl(vSrc, ["v_llSummer", "ll_summer", "llSummer"]),
            llTropical: dbl(vSrc, ["v_llTropical", "ll_tropical", "llTropical"]),
            llWinter: dbl(vSrc, ["v_llWinter", "ll_winter", "llWinter"]),
            fwaMm: dbl(vSrc, ["v_fwa", "fwa_mm", "fwaMm"]),
            maxFwCap: dbl(vSrc, ["v_maxFwCap", "max_fw_cap", "maxFwCap"]),
            tableUnitMt: tableUnit,
            lcfKeepAp: boolVal(vSrc, ["lcfKeepAp", "lcf_keep_ap"], default: false),
            marks: marks,
            holds: holds,
            hydrostatics: hydrostatics
        )

        let surveys = parseSurveys(arr(root, ["surveys"]) ?? arr(vSrc, ["surveys"]), defaultDens: refDens)

        let repSrc = obj(root, ["report"]) ?? root
        let comparePair = str(repSrc, ["comparePair", "compare_pair"], default: "0-2") == "0-1" ? "0-1" : "0-2"
        let reportView = str(repSrc, ["reportView"])
        let reportIsCompare = reportView.isEmpty ? boolVal(root, ["reportIsCompare"], default: true) : (reportView == "compare")
        let reportSingleIdx: Int
        switch reportView {
        case "0": reportSingleIdx = 0
        case "1": reportSingleIdx = 1
        case "2": reportSingleIdx = 2
        default: reportSingleIdx = max(0, min(2, Int(dbl(root, ["reportSingleStageIdx"]) ?? 2)))
        }
        let reportRemark = str(repSrc, ["sv_remark", "reportRemark", "remark"])
        let signatures = parseSignatures(arr(repSrc, ["signatures"]) ?? arr(root, ["signatures"]))

        let trSrc = obj(root, ["trimming", "trimmingRequest"]) ?? root
        let n = holds.count
        let defSel2 = [0, max(1, n - 1)]
        let defSel3 = n >= 3 ? [0, (n - 1) / 2, n - 1] : defSel2

        let sel2 = cleanHoldIdxList(arr(trSrc, ["sel2"]), limit: 2, holdCount: n, fallback: defSel2)
        let seq2 = syncSeq(sel2, parseIntList(arr(trSrc, ["seq2"])))
        let sel3 = cleanHoldIdxList(arr(trSrc, ["sel3"]), limit: n >= 3 ? 3 : 2, holdCount: n, fallback: defSel3)
        let seq3 = syncSeq(sel3, parseIntList(arr(trSrc, ["seq3"])))

        let rawMode = Int(dbl(trSrc, ["trimMode", "mode"]) ?? 2)
        let mode = (rawMode == 3 && n >= 3) ? 3 : 2

        let nativeSel = uniqueInts(parseIntList(arr(trSrc, ["selected_holds", "selectedHolds"])).filter { $0 >= 0 && $0 < n })
        let nativeSeq = uniqueInts(parseIntList(arr(trSrc, ["pouring_sequence", "pouringSequence"])).filter { $0 >= 0 && $0 < n })
        let activeSel = nativeSel.count == mode ? nativeSel : (mode == 3 ? sel3 : sel2)
        let activeSeq = nativeSel.count == mode ? syncSeq(activeSel, nativeSeq) : (mode == 3 ? seq3 : seq2)

        let cargoSrcRaw = str(trSrc, ["cargoSource", "cargo_source"], default: "auto").lowercased()
        let cargoSrc = ["manual", "maxdraft"].contains(cargoSrcRaw) ? cargoSrcRaw : "auto"
        let maxCap = str(trSrc, ["tr_maxCap", "max_draft_cap_mode", "maxDraftCapMode"], default: "max").lowercased() == "bl" ? "bl" : "max"
        let reqDirRaw = str(trSrc, ["tr_reqDir", "req_trim_dir", "reqTrimDir"], default: "STERN").uppercased()
        let reqDir = ["HEAD", "EVEN"].contains(reqDirRaw) ? reqDirRaw : "STERN"
        let c3hRaw = str(trSrc, ["h3_constraint", "constraint_3h", "constraint3h"], default: "FIXED").uppercased()
        let c3h = ["RATIO", "EQUAL_MID"].contains(c3hRaw) ? c3hRaw : "FIXED"
        let rPair = str(trSrc, ["h3_ratioPair"], default: "0-1").split(separator: "-").compactMap { Int($0) }
        let rSlotA = max(0, min(2, Int(dbl(trSrc, ["ratio_slot_a", "ratioSlotA"]) ?? Double(rPair.first ?? 0))))
        let rSlotB = max(0, min(2, Int(dbl(trSrc, ["ratio_slot_b", "ratioSlotB"]) ?? Double(rPair.count > 1 ? rPair[1] : 1))))

        let finSv = surveys[2]
        let fbAft = ((finSv.ap ?? 0) + (finSv.aftStbd ?? 0)) / 2.0
        let fbMid = ((finSv.mp ?? 0) + (finSv.ms ?? 0)) / 2.0
        let fbFwd = ((finSv.fp ?? 0) + (finSv.fs ?? 0)) / 2.0

        let trimReq = TrimmingRequest(
            mode: mode,
            cargoSource: cargoSrc,
            manualCargoMt: dbl(trSrc, ["tr_manualW", "manual_cargo_mt", "manualCargoMt"]),
            maxMidDraftM: dbl(trSrc, ["tr_maxDm", "max_mid_draft_m", "maxMidDraftM"]) ?? vessel.llSummer,
            maxDraftCapMode: maxCap,
            initialAft: dbl(trSrc, ["tr_da", "initial_aft", "initialAft"]) ?? fbAft,
            initialMid: dbl(trSrc, ["tr_dm", "initial_mid", "initialMid"]) ?? fbMid,
            initialFwd: dbl(trSrc, ["tr_df", "initial_fwd", "initialFwd"]) ?? fbFwd,
            reqTrimValue: dbl(trSrc, ["tr_reqTrim", "req_trim_value", "reqTrimValue"]) ?? 0,
            reqTrimDir: reqDir,
            selectedHolds: activeSel,
            pouringSequence: activeSeq,
            constraint3h: c3h,
            fixedSlot: max(0, min(2, Int(dbl(trSrc, ["h3_fixedSlot", "fixed_slot", "fixedSlot"]) ?? 1))),
            fixedWeightMt: dbl(trSrc, ["h3_fixedW", "fixed_weight_mt", "fixedWeightMt"]) ?? 0,
            ratioSlotA: rSlotA,
            ratioSlotB: rSlotB,
            ratioA: dbl(trSrc, ["h3_ratioA", "ratio_a", "ratioA"]) ?? 40,
            ratioB: dbl(trSrc, ["h3_ratioB", "ratio_b", "ratioB"]) ?? 60,
            dockDens: finSv.dockDens ?? refDens,
            dockDensSource: "Final Survey"
        )

        let luDraft = dbl(trSrc, ["lu_draft", "tableLookupDraft"])
        let loadableReq = parseLoadable(obj(root, ["loadable", "loadableRequest"]), holdCount: n, vessel: vessel)

        return ParsedVesselState(
            id: id,
            updatedAt: updatedAt,
            vessel: vessel,
            surveys: surveys,
            comparePair: comparePair,
            trimmingRequest: trimReq,
            sel2: mode == 2 ? activeSel : sel2,
            seq2: mode == 2 ? activeSeq : seq2,
            sel3: mode == 3 ? activeSel : sel3,
            seq3: mode == 3 ? activeSeq : seq3,
            tableLookupDraft: luDraft,
            tableDimUnit: dimUnit,
            loadableRequest: loadableReq,
            reportIsCompare: reportIsCompare,
            reportSingleStageIdx: reportSingleIdx,
            reportRemark: reportRemark,
            signatures: signatures
        )
    }

    private static func parseHolds(_ raw: [Any]?, holdCount: Int, lbp: Double) -> [HoldSpec] {
        guard let raw, raw.count >= 2 else {
            return MaritimeEngine.generateHolds(holdCount: holdCount, lbp: lbp, defaultCapM3: 12500)
        }
        var out: [HoldSpec] = []
        for (i, el) in raw.prefix(12).enumerated() {
            guard let o = el as? [String: Any] else { continue }
            let id = Int(dbl(o, ["id"]) ?? Double(i + 1))
            let nm = str(o, ["name"], default: "CH\(i + 1)")
            let lcg = dbl(o, ["lcg"]) ?? 0
            let cap = dbl(o, ["cap", "cap_m3", "capM3"]) ?? 0
            out.append(HoldSpec(id: id, name: nm.isEmpty ? "CH\(i + 1)" : nm, lcg: lcg, capM3: cap))
        }
        return out.count >= 2 ? out : MaritimeEngine.generateHolds(holdCount: holdCount, lbp: lbp, defaultCapM3: 12500)
    }

    private static func parseHydrostatics(_ raw: [Any]?) -> [HydroRow] {
        guard let raw else { return [] }
        var out: [HydroRow] = []
        for el in raw {
            guard let o = el as? [String: Any], let d = dbl(o, ["draft"]) else { continue }
            out.append(HydroRow(
                draft: d,
                disp: dbl(o, ["disp"]),
                tpc: dbl(o, ["tpc"]) ?? 0,
                mtc: dbl(o, ["mtc"]) ?? 0,
                lcf: dbl(o, ["lcf"]) ?? 0
            ))
        }
        return out.sorted { $0.draft < $1.draft }
    }

    private static func parseSurveys(_ raw: [Any]?, defaultDens: Double) -> [SurveyStageInput] {
        let blank = { SurveyStageInput(dockDens: defaultDens) }
        guard let raw, !raw.isEmpty else { return [blank(), blank(), blank()] }
        if raw.count == 2 {
            return [parseSurveyStage(raw[0], defaultDens: defaultDens), blank(), parseSurveyStage(raw[1], defaultDens: defaultDens)]
        }
        return [
            parseSurveyStage(raw[0], defaultDens: defaultDens),
            raw.count > 1 ? parseSurveyStage(raw[1], defaultDens: defaultDens) : blank(),
            raw.count > 2 ? parseSurveyStage(raw[2], defaultDens: defaultDens) : blank()
        ]
    }

    private static func parseSurveyStage(_ el: Any?, defaultDens: Double) -> SurveyStageInput {
        guard let o = el as? [String: Any] else { return SurveyStageInput(dockDens: defaultDens) }
        let ab = obj(o, ["ab"])
        let aftMark = (ab.map { str($0, ["aft"]) } ?? str(o, ["aft_mark", "aftMark"], default: "A")) == "B" ? "B" : "A"
        let midMark = (ab.map { str($0, ["mid"]) } ?? str(o, ["mid_mark", "midMark"], default: "A")) == "B" ? "B" : "A"
        let fwdMark = (ab.map { str($0, ["fwd"]) } ?? str(o, ["fwd_mark", "fwdMark"], default: "A")) == "B" ? "B" : "A"
        let hydroMode = str(o, ["hydroMode", "hydro_mode"]) == "manual" ? "manual" : "csv"

        let mh = obj(o, ["manual_hydro", "manualHydro"]) ?? o
        let manualHydro = ManualHydroInput(
            draftLo: dbl(mh, ["mDraftLo", "draft_lo", "draftLo"]),
            draftHi: dbl(mh, ["mDraftHi", "draft_hi", "draftHi"]),
            dispLo: dbl(mh, ["mDispLo", "disp_lo", "dispLo"]),
            dispHi: dbl(mh, ["mDispHi", "disp_hi", "dispHi"]),
            tpcLo: dbl(mh, ["mTpcLo", "tpc_lo", "tpcLo"]),
            tpcHi: dbl(mh, ["mTpcHi", "tpc_hi", "tpcHi"]),
            lcfLo: dbl(mh, ["mLcfLo", "lcf_lo", "lcfLo"]),
            lcfHi: dbl(mh, ["mLcfHi", "lcf_hi", "lcfHi"]),
            lcfType: str(mh, ["mLcfType", "lcf_type", "lcfType"]) == "lca" ? "lca" : "lcf",
            lcaConfirmed: boolVal(mh, ["mLcaConfirmed", "lca_confirmed", "lcaConfirmed"]),
            lcaDismissed: boolVal(mh, ["mLcaDismissed", "lca_dismissed", "lcaDismissed"]),
            mctPDLo: dbl(mh, ["mMctP_dLo", "mct_p_d_lo", "mctPDLo"]),
            mctPVLo: dbl(mh, ["mMctP_vLo", "mct_p_v_lo", "mctPVLo"]),
            mctPDHi: dbl(mh, ["mMctP_dHi", "mct_p_d_hi", "mctPDHi"]),
            mctPVHi: dbl(mh, ["mMctP_vHi", "mct_p_v_hi", "mctPVHi"]),
            mctMDLo: dbl(mh, ["mMctM_dLo", "mct_m_d_lo", "mctMDLo"]),
            mctMVLo: dbl(mh, ["mMctM_vLo", "mct_m_v_lo", "mctMVLo"]),
            mctMDHi: dbl(mh, ["mMctM_dHi", "mct_m_d_hi", "mctMDHi"]),
            mctMVHi: dbl(mh, ["mMctM_vHi", "mct_m_v_hi", "mctMVHi"]),
            legacyDisp: dbl(mh, ["mDisp", "legacy_disp", "legacyDisp"]),
            legacyTpc: dbl(mh, ["mTpc", "legacy_tpc", "legacyTpc"]),
            legacyLcf: dbl(mh, ["mLcf", "legacy_lcf", "legacyLcf"]),
            legacyMctM: dbl(mh, ["mMctM", "legacy_mct_m", "legacyMctM"]),
            legacyMctP: dbl(mh, ["mMctP", "legacy_mct_p", "legacyMctP"])
        )

        let ded = obj(o, ["deductibles"]) ?? o
        let deductibles = Deductibles(
            bw: dbl(ded, ["bw"]) ?? 0,
            fw: dbl(ded, ["fw"]) ?? 0,
            hsfo: dbl(ded, ["hsfo"]) ?? 0,
            vlsfo: dbl(ded, ["vlsfo"]) ?? 0,
            lsmgo: dbl(ded, ["lsmgo"]) ?? 0,
            lo: dbl(ded, ["lo"]) ?? 0,
            other: dbl(ded, ["other"]) ?? 0
        )

        return SurveyStageInput(
            date: str(o, ["date"]),
            ap: dbl(o, ["ap"]),
            aftStbd: dbl(o, ["as", "as_", "aftStbd"]),
            mp: dbl(o, ["mp"]),
            ms: dbl(o, ["ms"]),
            fp: dbl(o, ["fp"]),
            fs: dbl(o, ["fs"]),
            aftMark: aftMark,
            midMark: midMark,
            fwdMark: fwdMark,
            hydroMode: hydroMode,
            manualHydro: manualHydro,
            dockDens: dbl(o, ["dens", "dock_dens", "dockDens"]) ?? defaultDens,
            deductibles: deductibles
        )
    }

    private static func parseSignatures(_ raw: [Any]?) -> [ReportSignatureSlot] {
        let base = ReportSignatureSlot.defaults()
        guard let raw, !raw.isEmpty else { return base }
        return base.enumerated().map { idx, fb in
            guard idx < raw.count, let o = raw[idx] as? [String: Any] else { return fb }
            let pos = str(o, ["pos"], default: fb.pos)
            return ReportSignatureSlot(
                pos: pos.isEmpty ? fb.pos : pos,
                enabled: boolVal(o, ["enabled"], default: fb.enabled),
                label: str(o, ["label"], default: fb.label),
                name: str(o, ["name"])
            )
        }
    }

    private static func parseLoadable(_ o: [String: Any]?, holdCount: Int, vessel: VesselParticulars) -> LoadableRequest {
        let defaultPorts = [
            LoadablePortInput(name: "Port A (Current)", role: "pass", dens: vessel.refDens),
            LoadablePortInput(name: "Port B (POL)", role: "load", draftEnabled: true, maxDraft: vessel.llSummer, dens: vessel.refDens, dwaMode: "seall"),
            LoadablePortInput(name: "Port C (POD)", role: "disch", draftEnabled: false, maxDraft: vessel.llSummer, dens: vessel.refDens)
        ]
        guard let o else {
            return LoadableRequest(ports: defaultPorts, holdSf: Array(repeating: 1.25, count: holdCount), holdEnabled: Array(repeating: true, count: holdCount))
        }
        let commonSf = (dbl(o, ["commonSf", "common_sf"]).flatMap { $0 > 0 ? $0 : nil }) ?? 1.25
        var ports = defaultPorts
        if let pArr = arr(o, ["ports"]), pArr.count >= 2 {
            let parsed = pArr.enumerated().compactMap { idx, el -> LoadablePortInput? in
                guard let po = el as? [String: Any] else { return nil }
                return parseLoadablePort(po, idx: idx, vessel: vessel)
            }
            if parsed.count >= 2 { ports = parsed }
        }
        let hEnRaw = arr(o, ["holdEnabled", "hold_enabled"])
        let holdEnabled = (0..<holdCount).map { i -> Bool in
            if let a = hEnRaw, i < a.count, let b = a[i] as? Bool { return b }
            return true
        }
        let hSfRaw = arr(o, ["holdSf", "hold_sf"])
        let holdSf = (0..<holdCount).map { i -> Double in
            if let a = hSfRaw, i < a.count, let v = parseFlexDouble(a[i]), v > 0 { return v }
            return commonSf
        }
        let sfMode = str(o, ["sfMode", "sf_mode"]) == "perhold" ? "perhold" : "common"
        let sfUnitRaw = str(o, ["sfUnit", "sf_unit"])
        let sfUnit = ["ft3lt", "dens"].contains(sfUnitRaw) ? sfUnitRaw : "m3mt"
        let marginMode = str(o, ["marginMode", "margin_mode"]) == "pct" ? "pct" : "mt"

        return LoadableRequest(
            reserveDays: dbl(o, ["reserveDays", "reserve_days"]) ?? 0,
            robHsfo: dbl(o, ["robHsfo", "rob_hsfo"]) ?? 0,
            robVlsfo: dbl(o, ["robVlsfo", "rob_vlsfo"]) ?? 0,
            robMgo: dbl(o, ["robMgo", "rob_mgo"]) ?? 0,
            robFw: dbl(o, ["robFw", "rob_fw"]) ?? 0,
            robBw: dbl(o, ["robBw", "rob_bw"]) ?? 0,
            robLo: dbl(o, ["robLo", "rob_lo"]) ?? 0,
            robOther: dbl(o, ["robOther", "rob_other"]) ?? 0,
            ports: ports,
            cubicEnabled: boolVal(o, ["cubicEnabled", "cubic_enabled"], default: true),
            sfMode: sfMode,
            sfUnit: sfUnit,
            commonSf: commonSf,
            holdSf: holdSf,
            holdEnabled: holdEnabled,
            brokenStowPct: dbl(o, ["brokenStowPct", "broken_stow_pct"]) ?? 0,
            marginMode: marginMode,
            marginVal: dbl(o, ["marginVal", "margin_val"]) ?? 0
        )
    }

    private static func parseLoadablePort(_ p: [String: Any], idx: Int, vessel: VesselParticulars) -> LoadablePortInput {
        let letter = String(UnicodeScalar(65 + (idx % 26))!)
        let roleRaw = str(p, ["role"], default: "pass")
        let role = ["load", "load_fixed", "pass", "disch"].contains(roleRaw) ? roleRaw : "pass"
        let rates: LegConsumptionRates
        if let r = obj(p, ["rates"]) {
            rates = LegConsumptionRates(
                outHsfo: dbl(r, ["outHsfo", "out_hsfo"]) ?? 0,
                outVlsfo: dbl(r, ["outVlsfo", "out_vlsfo"]) ?? 0,
                outMgo: dbl(r, ["outMgo", "out_mgo"]) ?? 0,
                outFw: dbl(r, ["outFw", "out_fw"]) ?? 0,
                madeOutFw: dbl(r, ["madeOutFw", "made_out_fw"]) ?? 0,
                ecaHsfo: dbl(r, ["ecaHsfo", "eca_hsfo"]) ?? 0,
                ecaVlsfo: dbl(r, ["ecaVlsfo", "eca_vlsfo"]) ?? 0,
                ecaMgo: dbl(r, ["ecaMgo", "eca_mgo"]) ?? 0,
                ecaFw: dbl(r, ["ecaFw", "eca_fw"]) ?? 0,
                madeEcaFw: dbl(r, ["madeEcaFw", "made_eca_fw"]) ?? 0,
                portHsfo: dbl(r, ["portHsfo", "port_hsfo"]) ?? 0,
                portVlsfo: dbl(r, ["portVlsfo", "port_vlsfo"]) ?? 0,
                portMgo: dbl(r, ["portMgo", "port_mgo"]) ?? 0,
                portFw: dbl(r, ["portFw", "port_fw"]) ?? 0,
                madePortFw: dbl(r, ["madePortFw", "made_port_fw"]) ?? 0
            )
        } else {
            rates = LegConsumptionRates()
        }

        var ovMap: [String: Double] = [:]
        if let ov = obj(p, ["robOv", "rob_overrides", "robOverrides"]) {
            for (k, v) in ov {
                if let d = parseFlexDouble(v) { ovMap[k] = d }
            }
        }
        let nm = str(p, ["name"], default: "Port \(letter)")
        return LoadablePortInput(
            name: nm.isEmpty ? "Port \(letter)" : nm,
            role: role,
            fixedCargo: dbl(p, ["fixedCargo", "fixed_cargo"]) ?? 0,
            distOut: dbl(p, ["distOut", "dist_out"]) ?? 0,
            distEca: dbl(p, ["distEca", "dist_eca"]) ?? 0,
            spdOut: dbl(p, ["spdOut", "spd_out"]) ?? 12.5,
            spdIn: dbl(p, ["spdIn", "spd_in"]) ?? 11.5,
            rates: rates,
            inportDays: dbl(p, ["inportDays", "inport_days"]) ?? 0,
            bunkHsfo: dbl(p, ["bunkHsfo", "bunk_hsfo"]) ?? 0,
            bunkVlsfo: dbl(p, ["bunkVlsfo", "bunk_vlsfo"]) ?? 0,
            bunkMgo: dbl(p, ["bunkMgo", "bunk_mgo"]) ?? 0,
            supplyFw: dbl(p, ["supplyFw", "supply_fw"]) ?? 0,
            arrBw: dbl(p, ["arrBw", "arr_bw"]),
            depBw: dbl(p, ["depBw", "dep_bw"]),
            arrLo: dbl(p, ["arrLo", "arr_lo"]),
            depLo: dbl(p, ["depLo", "dep_lo"]),
            arrOther: dbl(p, ["arrOther", "arr_other"]),
            depOther: dbl(p, ["depOther", "dep_other"]),
            robOverrides: ovMap,
            draftEnabled: boolVal(p, ["draftEnabled", "draft_enabled"]),
            maxDraft: dbl(p, ["maxDraft", "max_draft"]),
            dens: dbl(p, ["dens"]) ?? vessel.refDens,
            dwaMode: str(p, ["dwaMode", "dwa_mode"]) == "seall" ? "seall" : "berth",
            sag: dbl(p, ["sag"]) ?? 0
        )
    }

    private static func parseSavedSurveys(_ raw: [Any]?) -> [SavedSurveyRecord] {
        guard let raw else { return [] }
        var out: [SavedSurveyRecord] = []
        for el in raw {
            guard let o = el as? [String: Any] else { continue }
            let snap = obj(o, ["snapshot"])
            guard let svArr = (snap.flatMap { arr($0, ["surveys"]) }) ?? arr(o, ["surveys"]) else { continue }
            let surveys = parseSurveys(svArr, defaultDens: 1.025)
            let id = str(o, ["id"]).isEmpty ? UUID().uuidString : str(o, ["id"])
            let title = str(o, ["title", "name"], default: "Saved Survey")
            let pol = (snap.map { str($0, ["v_pol"]) } ?? "").isEmpty ? str(o, ["pol"]) : str(snap!, ["v_pol"])
            let pod = (snap.map { str($0, ["v_pod"]) } ?? "").isEmpty ? str(o, ["pod"]) : str(snap!, ["v_pod"])
            let cargoDesc = (snap.map { str($0, ["v_cargoDesc"]) } ?? "").isEmpty ? str(o, ["cargoDesc", "cargo_desc"]) : str(snap!, ["v_cargoDesc"])
            let targetCargo = (snap.flatMap { dbl($0, ["v_targetCargo"]) }) ?? dbl(o, ["targetCargo", "target_cargo"])
            let loaded = dbl(o, ["cargoLoaded", "loadedCargoMt", "loaded_cargo_mt"])
            let pair = ((snap.map { str($0, ["comparePair"]) }) ?? str(o, ["comparePair"], default: "0-2")) == "0-1" ? "0-1" : "0-2"
            let remark = (snap.map { str($0, ["sv_remark"]) }) ?? str(o, ["reportRemark", "sv_remark"])
            out.append(SavedSurveyRecord(
                id: id,
                name: title,
                savedAt: str(o, ["savedAt", "saved_at"]),
                vesselName: str(o, ["vesselName", "vessel_name"]),
                imo: str(o, ["imo"]),
                pol: pol,
                pod: pod,
                cargoDesc: cargoDesc,
                targetCargo: targetCargo,
                loadedCargoMt: loaded,
                comparePair: pair,
                reportRemark: remark,
                surveys: surveys
            ))
        }
        return out
    }

    private static func parseIntList(_ raw: [Any]?) -> [Int] {
        guard let raw else { return [] }
        return raw.compactMap { parseFlexDouble($0).map { Int($0) } }
    }

    private static func uniqueInts(_ arr: [Int]) -> [Int] {
        var seen = Set<Int>()
        return arr.filter { seen.insert($0).inserted }
    }

    private static func cleanHoldIdxList(_ raw: [Any]?, limit: Int, holdCount: Int, fallback: [Int]) -> [Int] {
        let uniq = uniqueInts(parseIntList(raw).filter { $0 >= 0 && $0 < holdCount })
        return uniq.count == limit ? uniq : fallback
    }

    private static func syncSeq(_ sel: [Int], _ rawSeq: [Int]) -> [Int] {
        var out = uniqueInts(rawSeq.filter { sel.contains($0) })
        for h in sel where !out.contains(h) { out.append(h) }
        return out
    }

    // ==================== COMPATIBLE LEGACY EXPORT ====================
    private static func numStr(_ v: Double?) -> String {
        guard let v, v.isFinite else { return "" }
        if v == floor(v) && abs(v) < 1e12 { return String(Int64(v)) }
        return String(v)
    }

    static func buildVesselDict(_ state: ParsedVesselState, exportedAtIso: String) -> [String: Any] {
        let v = state.vessel
        let tr = state.trimmingRequest
        let ld = state.loadableRequest
        let reportView = state.reportIsCompare ? "compare" : String(state.reportSingleStageIdx)

        let vesselDict: [String: Any] = [
            "v_name": v.name,
            "v_imo": v.imo,
            "v_flag": v.flag,
            "v_pol": v.pol,
            "v_pod": v.pod,
            "v_cargoDesc": v.cargoDesc,
            "holdCount": v.holds.count,
            "s_lbp": numStr(v.lbp),
            "v_refDens": numStr(v.refDens),
            "v_lightship": numStr(v.lightship),
            "v_constant": numStr(v.constant),
            "v_keel": numStr(v.keelThickness),
            "v_targetCargo": numStr(v.targetCargo),
            "v_llSummer": numStr(v.llSummer),
            "v_llTropical": numStr(v.llTropical),
            "v_llWinter": numStr(v.llWinter),
            "v_fwa": numStr(v.fwaMm),
            "v_maxFwCap": numStr(v.maxFwCap),
            "s_tableUnit": numStr(v.tableUnitMt),
            "s_tableDimUnit": state.tableDimUnit,
            "lcfKeepAp": v.lcfKeepAp,
            "marks": [
                "aA": numStr(v.marks.aftA), "mA": numStr(v.marks.midA), "fA": numStr(v.marks.fwdA),
                "aB": numStr(v.marks.aftB), "mB": numStr(v.marks.midB), "fB": numStr(v.marks.fwdB),
                "lbmA": numStr(v.marks.lbmA), "lbmB": numStr(v.marks.lbmB)
            ],
            "holds": v.holds.map { ["id": $0.id, "name": $0.name, "lcg": numStr($0.lcg), "cap": numStr($0.capM3)] as [String: Any] },
            "hydrostatics": v.hydrostatics.map { [
                "draft": numStr($0.draft), "disp": numStr($0.disp),
                "tpc": numStr($0.tpc), "mtc": numStr($0.mtc), "lcf": numStr($0.lcf)
            ] }
        ]

        let surveysArr: [[String: Any]] = state.surveys.map { sv in
            let mh = sv.manualHydro
            return [
                "date": sv.date,
                "ap": numStr(sv.ap), "as": numStr(sv.aftStbd),
                "mp": numStr(sv.mp), "ms": numStr(sv.ms),
                "fp": numStr(sv.fp), "fs": numStr(sv.fs),
                "ab": ["aft": sv.aftMark, "mid": sv.midMark, "fwd": sv.fwdMark],
                "hydroMode": sv.hydroMode,
                "mDraftLo": numStr(mh.draftLo), "mDraftHi": numStr(mh.draftHi),
                "mDispLo": numStr(mh.dispLo), "mDispHi": numStr(mh.dispHi),
                "mTpcLo": numStr(mh.tpcLo), "mTpcHi": numStr(mh.tpcHi),
                "mLcfLo": numStr(mh.lcfLo), "mLcfHi": numStr(mh.lcfHi),
                "mLcfType": mh.lcfType,
                "mLcaConfirmed": mh.lcaConfirmed ? "1" : "",
                "mLcaDismissed": mh.lcaDismissed ? "1" : "",
                "mMctP_dLo": numStr(mh.mctPDLo), "mMctP_vLo": numStr(mh.mctPVLo),
                "mMctP_dHi": numStr(mh.mctPDHi), "mMctP_vHi": numStr(mh.mctPVHi),
                "mMctM_dLo": numStr(mh.mctMDLo), "mMctM_vLo": numStr(mh.mctMVLo),
                "mMctM_dHi": numStr(mh.mctMDHi), "mMctM_vHi": numStr(mh.mctMVHi),
                "dens": numStr(sv.dockDens),
                "bw": numStr(sv.deductibles.bw), "fw": numStr(sv.deductibles.fw),
                "hsfo": numStr(sv.deductibles.hsfo), "vlsfo": numStr(sv.deductibles.vlsfo),
                "lsmgo": numStr(sv.deductibles.lsmgo), "lo": numStr(sv.deductibles.lo),
                "other": numStr(sv.deductibles.other)
            ]
        }

        let reportDict: [String: Any] = [
            "reportView": reportView,
            "comparePair": state.comparePair,
            "signatures": state.signatures.map { ["pos": $0.pos, "enabled": $0.enabled, "label": $0.label, "name": $0.name] as [String: Any] },
            "sv_remark": state.reportRemark
        ]

        let trimDict: [String: Any] = [
            "trimMode": tr.mode,
            "lu_draft": numStr(state.tableLookupDraft),
            "cargoSource": tr.cargoSource,
            "tr_manualW": numStr(tr.manualCargoMt),
            "tr_maxDm": numStr(tr.maxMidDraftM),
            "tr_maxCap": tr.maxDraftCapMode == "bl" ? "bl" : "maxdraft",
            "tr_da": numStr(tr.initialAft), "tr_dm": numStr(tr.initialMid), "tr_df": numStr(tr.initialFwd),
            "tr_reqTrim": numStr(tr.reqTrimValue), "tr_reqDir": tr.reqTrimDir,
            "sel2": state.sel2, "seq2": state.seq2,
            "sel3": state.sel3, "seq3": state.seq3,
            "h3_constraint": tr.constraint3h, "h3_fixedSlot": tr.fixedSlot, "h3_fixedW": numStr(tr.fixedWeightMt),
            "h3_ratioPair": "\(tr.ratioSlotA)-\(tr.ratioSlotB)", "h3_ratioA": numStr(tr.ratioA), "h3_ratioB": numStr(tr.ratioB)
        ]

        let portsArr: [[String: Any]] = ld.ports.map { p in
            let r = p.rates
            return [
                "name": p.name, "role": p.role, "fixedCargo": numStr(p.fixedCargo),
                "distOut": numStr(p.distOut), "distEca": numStr(p.distEca),
                "spdOut": numStr(p.spdOut), "spdIn": numStr(p.spdIn),
                "inportDays": numStr(p.inportDays),
                "bunkHsfo": numStr(p.bunkHsfo), "bunkVlsfo": numStr(p.bunkVlsfo),
                "bunkMgo": numStr(p.bunkMgo), "supplyFw": numStr(p.supplyFw),
                "arrBw": numStr(p.arrBw), "depBw": numStr(p.depBw),
                "arrLo": numStr(p.arrLo), "depLo": numStr(p.depLo),
                "arrOther": numStr(p.arrOther), "depOther": numStr(p.depOther),
                "draftEnabled": p.draftEnabled, "maxDraft": numStr(p.maxDraft),
                "dens": numStr(p.dens), "dwaMode": p.dwaMode, "sag": numStr(p.sag),
                "robOv": p.robOverrides.mapValues { numStr($0) },
                "rates": [
                    "outHsfo": numStr(r.outHsfo), "outVlsfo": numStr(r.outVlsfo), "outMgo": numStr(r.outMgo), "outFw": numStr(r.outFw), "madeOutFw": numStr(r.madeOutFw),
                    "ecaHsfo": numStr(r.ecaHsfo), "ecaVlsfo": numStr(r.ecaVlsfo), "ecaMgo": numStr(r.ecaMgo), "ecaFw": numStr(r.ecaFw), "madeEcaFw": numStr(r.madeEcaFw),
                    "portHsfo": numStr(r.portHsfo), "portVlsfo": numStr(r.portVlsfo), "portMgo": numStr(r.portMgo), "portFw": numStr(r.portFw), "madePortFw": numStr(r.madePortFw)
                ]
            ]
        }

        let loadableDict: [String: Any] = [
            "reserveDays": numStr(ld.reserveDays),
            "robHsfo": numStr(ld.robHsfo), "robVlsfo": numStr(ld.robVlsfo), "robMgo": numStr(ld.robMgo),
            "robFw": numStr(ld.robFw), "robBw": numStr(ld.robBw), "robLo": numStr(ld.robLo), "robOther": numStr(ld.robOther),
            "cubicEnabled": ld.cubicEnabled, "sfMode": ld.sfMode, "sfUnit": ld.sfUnit,
            "commonSf": numStr(ld.commonSf), "brokenStowPct": numStr(ld.brokenStowPct),
            "holdEnabled": ld.holdEnabled, "holdSf": ld.holdSf.map { numStr($0) },
            "marginMode": ld.marginMode, "marginVal": numStr(ld.marginVal),
            "ports": portsArr
        ]

        return [
            "format": "cargo-trimming-vessel",
            "version": 1,
            "exportedAt": exportedAtIso,
            "vessel": vesselDict,
            "surveys": surveysArr,
            "report": reportDict,
            "trimming": trimDict,
            "loadable": loadableDict
        ]
    }

    static func exportVesselJsonData(_ state: ParsedVesselState, exportedAtIso: String) -> Data? {
        let dict = buildVesselDict(state, exportedAtIso: exportedAtIso)
        return try? JSONSerialization.data(withJSONObject: dict, options: [.prettyPrinted, .sortedKeys])
    }

    static func exportFleetJsonData(activeId: String, vessels: [ParsedVesselState], savedSurveys: [SavedSurveyRecord], exportedAtIso: String) -> Data? {
        let vesselsArr: [[String: Any]] = vessels.map { st in
            [
                "id": st.id ?? UUID().uuidString,
                "updatedAt": st.updatedAt.isEmpty ? exportedAtIso : st.updatedAt,
                "data": buildVesselDict(st, exportedAtIso: exportedAtIso)
            ]
        }
        let savedArr: [[String: Any]] = savedSurveys.map { rec in
            var dict: [String: Any] = [
                "id": rec.id, "title": rec.name, "savedAt": rec.savedAt,
                "vesselName": rec.vesselName, "imo": rec.imo,
                "pol": rec.pol, "pod": rec.pod, "cargoDesc": rec.cargoDesc,
                "surveyDate": rec.surveys.count > 2 ? rec.surveys[2].date : "",
                "snapshot": [
                    "v_pol": rec.pol, "v_pod": rec.pod, "v_cargoDesc": rec.cargoDesc,
                    "v_targetCargo": numStr(rec.targetCargo), "sv_remark": rec.reportRemark,
                    "comparePair": rec.comparePair, "reportView": "compare",
                    "surveys": rec.surveys.map { sv in
                        [
                            "date": sv.date, "ap": numStr(sv.ap), "as": numStr(sv.aftStbd),
                            "mp": numStr(sv.mp), "ms": numStr(sv.ms), "fp": numStr(sv.fp), "fs": numStr(sv.fs),
                            "ab": ["aft": sv.aftMark, "mid": sv.midMark, "fwd": sv.fwdMark],
                            "hydroMode": sv.hydroMode, "dens": numStr(sv.dockDens),
                            "bw": numStr(sv.deductibles.bw), "fw": numStr(sv.deductibles.fw),
                            "hsfo": numStr(sv.deductibles.hsfo), "vlsfo": numStr(sv.deductibles.vlsfo),
                            "lsmgo": numStr(sv.deductibles.lsmgo), "lo": numStr(sv.deductibles.lo),
                            "other": numStr(sv.deductibles.other)
                        ] as [String: Any]
                    }
                ] as [String: Any]
            ]
            if let loaded = rec.loadedCargoMt, loaded.isFinite { dict["cargoLoaded"] = loaded }
            return dict
        }
        let payload: [String: Any] = [
            "format": "cargo-trimming-fleet",
            "version": 2,
            "exportedAt": exportedAtIso,
            "activeId": activeId,
            "vessels": vesselsArr,
            "savedSurveys": savedArr
        ]
        return try? JSONSerialization.data(withJSONObject: payload, options: [.prettyPrinted, .sortedKeys])
    }
}
