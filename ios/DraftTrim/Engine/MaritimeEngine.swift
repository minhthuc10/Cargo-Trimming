import Foundation

enum MaritimeEngine {
    static let encoder: JSONEncoder = {
        let e = JSONEncoder()
        return e
    }()
    static let decoder = JSONDecoder()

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
        langCode: String
    ) throws -> (SurveyPdfReport, String) {
        struct Envelope: Encodable {
            let vessel: VesselParticulars
            let surveys: [SurveyStageInput]
            let compare_pair: String
            let is_compare: Bool
            let single_stage_idx: Int
            let remark: String
            let lang: String
        }
        let s = (0..<3).map { i in i < surveys.count ? surveys[i] : SurveyStageInput() }
        let data = try encoder.encode(Envelope(
            vessel: vessel,
            surveys: s,
            compare_pair: comparePair,
            is_compare: isCompare,
            single_stage_idx: singleStageIdx,
            remark: remark,
            lang: langCode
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
}
