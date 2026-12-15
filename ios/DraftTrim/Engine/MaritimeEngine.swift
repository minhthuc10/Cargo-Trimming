import Foundation

enum MaritimeEngine {
    static let encoder = JSONEncoder()
    static let decoder = JSONDecoder()

    static let sample1DHydroCsv = """
Draft_m,Disp_mt,TPC,LCF_m,MTC
5.00,23800,51.20,-2.10,610.0
7.00,34360,54.20,-0.50,678.0
9.00,45430,56.40,0.90,736.0
11.00,56895,58.10,2.20,786.0
13.00,68670,59.60,3.40,834.0
13.50,71660,60.00,3.70,846.0
"""

    static func engineVersion() -> String {
        maritimeEngineVersion()
    }

    static func loadVesselPreset(holdCount: Int) throws -> VesselPresetBundle {
        let clamped = UInt32(max(2, min(12, holdCount)))
        let json = try getVesselPresetJson(holdCount: clamped)
        return try decoder.decode(VesselPresetBundle.self, from: Data(json.utf8))
    }

    static func loadMvMeridianDemo() throws -> VesselPresetBundle {
        let json = try getMvMeridianDemoJson()
        return try decoder.decode(VesselPresetBundle.self, from: Data(json.utf8))
    }

    static func generateHolds(holdCount: Int, lbp: Double, defaultCapM3: Double) -> [HoldSpec] {
        let clamped = UInt32(max(2, min(12, holdCount)))
        if let json = try? generateHoldsJson(holdCount: clamped, lbp: lbp, defaultCapM3: defaultCapM3),
           let holds = try? decoder.decode([HoldSpec].self, from: Data(json.utf8)) {
            return holds
        }
        return (0..<Int(clamped)).map { i in
            let frac = clamped > 1 ? -0.34 + 0.68 * (Double(i) / Double(clamped - 1)) : 0.0
            return HoldSpec(id: i + 1, name: "CH\(i + 1)", lcg: (frac * lbp * 100).rounded() / 100, capM3: defaultCapM3)
        }
    }

    static func computeAllSurveys(
        vessel: VesselParticulars,
        surveys: [SurveyStageInput],
        comparePair: String
    ) throws -> AllSurveysResult {
        struct Envelope: Encodable {
            let vessel: VesselParticulars
            let surveys: [SurveyStageInput]
            let compare_pair: String
        }
        let s = (0..<3).map { i in i < surveys.count ? surveys[i] : SurveyStageInput() }
        let inputData = try encoder.encode(Envelope(vessel: vessel, surveys: s, compare_pair: comparePair))
        let out = try computeAllSurveysJson(inputJson: String(decoding: inputData, as: UTF8.self))
        return try decoder.decode(AllSurveysResult.self, from: Data(out.utf8))
    }

    static func buildTrimmingTable(vessel: VesselParticulars) -> TrimmingTable? {
        guard let data = try? encoder.encode(vessel),
              let out = try? buildTrimmingTableJson(vesselJson: String(decoding: data, as: UTF8.self)) else {
            return nil
        }
        return try? decoder.decode(TrimmingTable.self, from: Data(out.utf8))
    }

    static func lookupTrimAtDraft(vessel: VesselParticulars, targetDraft: Double) -> TrimLookupResult? {
        guard targetDraft.isFinite, targetDraft > 0,
              let data = try? encoder.encode(vessel),
              let out = try? lookupTrimTableAtDraftJson(vesselJson: String(decoding: data, as: UTF8.self), targetDraft: targetDraft) else {
            return nil
        }
        return try? decoder.decode(TrimLookupResult.self, from: Data(out.utf8))
    }

    static func solveTrimming(vessel: VesselParticulars, request: TrimmingRequest) throws -> TrimmingResult {
        struct Envelope: Encodable {
            let vessel: VesselParticulars
            let request: TrimmingRequest
        }
        let data = try encoder.encode(Envelope(vessel: vessel, request: request))
        let out = try solveCargoTrimmingJson(inputJson: String(decoding: data, as: UTF8.self))
        return try decoder.decode(TrimmingResult.self, from: Data(out.utf8))
    }

    static func computeLoadable(vessel: VesselParticulars, request: LoadableRequest) throws -> LoadableResult {
        struct Envelope: Encodable {
            let vessel: VesselParticulars
            let request: LoadableRequest
        }
        let data = try encoder.encode(Envelope(vessel: vessel, request: request))
        let out = try computeLoadableJson(inputJson: String(decoding: data, as: UTF8.self))
        return try decoder.decode(LoadableResult.self, from: Data(out.utf8))
    }

    static func previewCsv(rawText: String) throws -> CsvParsePreview {
        let out = try previewHydroCsvJson(rawText: rawText)
        return try decoder.decode(CsvParsePreview.self, from: Data(out.utf8))
    }

    static func analyzeCsv(rawText: String, hasHeader: Bool, mapping: CsvMapping, vesselLbp: Double?) throws -> CsvImportAnalysis {
        struct Envelope: Encodable {
            let raw_text: String
            let has_header: Bool
            let mapping: CsvMapping
            let vessel_lbp: Double?
        }
        let data = try encoder.encode(Envelope(raw_text: rawText, has_header: hasHeader, mapping: mapping, vessel_lbp: vesselLbp))
        let out = try analyzeHydroCsvJson(inputJson: String(decoding: data, as: UTF8.self))
        return try decoder.decode(CsvImportAnalysis.self, from: Data(out.utf8))
    }

    static func buildSurveyReport(
        vessel: VesselParticulars,
        surveys: [SurveyStageInput],
        comparePair: String,
        isCompare: Bool,
        singleStageIdx: Int,
        remark: String,
        langCode: String,
        signatures: [SurveyPdfSignature]? = nil
    ) throws -> (SurveyPdfReport, String) {
        struct Envelope: Encodable {
            let vessel: VesselParticulars
            let surveys: [SurveyStageInput]
            let compare_pair: String
            let is_compare: Bool
            let single_stage_idx: Int
            let remark: String
            let lang: String
            let signatures: [SurveyPdfSignature]?
        }
        let s = (0..<3).map { i in i < surveys.count ? surveys[i] : SurveyStageInput() }
        let data = try encoder.encode(Envelope(
            vessel: vessel,
            surveys: s,
            compare_pair: comparePair,
            is_compare: isCompare,
            single_stage_idx: singleStageIdx,
            remark: remark,
            lang: langCode,
            signatures: signatures
        ))
        let reportJson = try buildSurveyReportJson(inputJson: String(decoding: data, as: UTF8.self))
        let model = try decoder.decode(SurveyPdfReport.self, from: Data(reportJson.utf8))
        return (model, reportJson)
    }

    static func formatTextReport(reportJson: String) -> String {
        (try? formatSurveyReportText(reportJson: reportJson)) ?? ""
    }

    static func renderPdfData(reportJson: String) throws -> Data {
        try renderSurveyPdfBytesFfi(reportJson: reportJson)
    }

    static func formatTrimmingReportText(vesselName: String, req: TrimmingRequest, res: TrimmingResult) -> String {
        var lines: [String] = []
        lines.append("=== \(res.mode)-HOLD CARGO TRIMMING (\(vesselName)) ===")
        lines.append(String(format: "Cargo W: %.1f MT (%@) | Mid-QM %.3fm | MTC %.1f | TPC %.2f | LCF %+.2fm",
                            res.totalCargoMt, req.cargoSource.uppercased(), res.midQm, res.mtcEff, res.tpcEff, res.lcfMid))
        if !res.constraintNote.isEmpty { lines.append("Constraint: \(res.constraintNote)") }
        if let rlcg = res.reqLcgMid { lines.append(String(format: "Required Cargo LCG: %+.3f m", rlcg)) }
        let allocStr = res.allocations.map { String(format: "%@ = %.1f MT (%.1f%%)", $0.name, $0.weightMt, $0.sharePct) }.joined(separator: " | ")
        lines.append("Allocation: \(allocStr)")
        lines.append("--- POURING SEQUENCE ---")
        for st in res.pouringStages {
            let hdr = st.step == 0 ? "Init" : String(format: "Step %d (+%.1ft %@)", st.step, st.weightMt, st.holdName ?? "")
            lines.append(String(format: "%@: AFT %.2f | MID %.2f | FWD %.2f | QM %.2f | Trim %+.2fm",
                                hdr, st.da, st.dm, st.df, st.qm, st.trim))
        }
        return lines.joined(separator: "\n")
    }

    static func formatLoadableReportText(vesselName: String, res: LoadableResult) -> String {
        var lines: [String] = []
        lines.append("=== VOYAGE LOADABLE QUANTITY (\(vesselName)) ===")
        lines.append(String(format: "Max Loadable Cargo: %.1f MT", res.wLoadable))
        if let gov = res.governing { lines.append("Governing Limit: \(gov.label) (\(gov.detail))") }
        lines.append(String(format: "Voyage Duration: Sea %.2fd + Port %.1fd = %.2fd | Dist %.0f + %.0f ECA NM",
                            res.seaDays, res.inportDays, res.totalDays, res.totDistOut, res.totDistEca))
        lines.append(String(format: "Fuel Cons: HSFO %.1f | VLSFO %.1f | LSMGO %.1f mt | FW Net %+.1f mt",
                            res.totHsfo, res.totVlsfo, res.totMgo, res.totFwNet))
        lines.append("--- PORT ITINERARY & ROB ---")
        for pr in res.portResults {
            lines.append(String(format: "%@ (%@): Arr ROB %.1f (D %.2fm) -> Dep ROB %.1f (D %.2fm) | Cargo %.1f mt",
                                pr.name, pr.role.uppercased(), pr.arrRob.total, pr.estArrDraft ?? 0, pr.depRob.total, pr.estDepDraft ?? 0, pr.depCargo))
        }
        return lines.joined(separator: "\n")
    }
}
