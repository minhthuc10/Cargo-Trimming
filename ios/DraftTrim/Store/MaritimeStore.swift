import Foundation
import SwiftUI

struct PersistedAppState: Codable {
    var vessel: VesselParticulars
    var surveys: [SurveyStageInput]
    var comparePair: String
    var trimmingRequest: TrimmingRequest
    var loadableRequest: LoadableRequest
    var reportIsCompare: Bool
    var reportSingleStageIdx: Int
    var reportRemark: String
    var lang: AppLang
    var isDark: Bool
}

@MainActor
final class MaritimeStore: ObservableObject {
    @Published var vessel: VesselParticulars = VesselParticulars()
    @Published var surveys: [SurveyStageInput] = [SurveyStageInput(), SurveyStageInput(), SurveyStageInput()]
    @Published var activeSurveyStage: Int = 2
    @Published var comparePair: String = "0-2"
    @Published var surveyResult: AllSurveysResult = AllSurveysResult()

    @Published var trimmingRequest: TrimmingRequest = TrimmingRequest()
    @Published var trimmingResult: TrimmingResult = TrimmingResult()
    @Published var activePourStageIdx: Int = 0
    @Published var trimmingTable: TrimmingTable? = nil

    @Published var loadableRequest: LoadableRequest = LoadableRequest()
    @Published var loadableResult: LoadableResult = LoadableResult()

    @Published var reportIsCompare: Bool = true
    @Published var reportSingleStageIdx: Int = 2
    @Published var reportRemark: String = ""
    @Published var reportModel: SurveyPdfReport = SurveyPdfReport()
    @Published var reportJson: String = "{}"

    @Published var lang: AppLang = .en
    @Published var isDark: Bool = false
    @Published var editVesselPresented: Bool = false
    @Published var engineVersion: String = "4.0.0"
    @Published var toastMessage: String? = nil

    var strings: MaritimeStrings { MaritimeStrings.forLang(lang) }

    private var stateUrl: URL {
        let dir = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first!
        return dir.appendingPathComponent("maritime_native_state_v4.json")
    }

    init() {
        engineVersion = MaritimeEngine.engineVersion()
        if let loaded = loadPersisted() {
            applyPersisted(loaded, persist: false)
        } else if let bundle = try? MaritimeEngine.loadVesselPreset(holdCount: 9) {
            applyPreset(bundle, persist: false)
        }
        recomputeAll(persist: false)
    }

    private func loadPersisted() -> PersistedAppState? {
        guard let data = try? Data(contentsOf: stateUrl),
              let state = try? JSONDecoder().decode(PersistedAppState.self, from: data),
              state.vessel.holds.count >= 2, state.surveys.count == 3 else {
            return nil
        }
        return state
    }

    private func applyPersisted(_ st: PersistedAppState, persist: Bool) {
        vessel = st.vessel
        surveys = st.surveys
        comparePair = st.comparePair
        trimmingRequest = st.trimmingRequest
        loadableRequest = st.loadableRequest
        reportIsCompare = st.reportIsCompare
        reportSingleStageIdx = st.reportSingleStageIdx
        reportRemark = st.reportRemark
        lang = st.lang
        isDark = st.isDark
        recomputeAll(persist: persist)
    }

    private func applyPreset(_ bundle: VesselPresetBundle, persist: Bool = true) {
        vessel = bundle.vessel
        surveys = bundle.surveys
        comparePair = "0-2"
        let fin = bundle.surveys.count > 2 ? bundle.surveys[2] : SurveyStageInput()
        let da = ((fin.ap ?? 17.5) + (fin.aftStbd ?? 17.5)) / 2.0
        let dm = ((fin.mp ?? 17.2) + (fin.ms ?? 17.2)) / 2.0
        let df = ((fin.fp ?? 16.8) + (fin.fs ?? 16.8)) / 2.0
        trimmingRequest = TrimmingRequest(
            mode: 2,
            cargoSource: "auto",
            manualCargoMt: 4000,
            maxMidDraftM: bundle.vessel.llSummer ?? (dm + 0.6),
            initialAft: da,
            initialMid: dm,
            initialFwd: df,
            reqTrimValue: 0.40,
            reqTrimDir: "STERN",
            selectedHolds: bundle.defaultSel2,
            pouringSequence: bundle.defaultSel2,
            dockDens: fin.dockDens ?? bundle.vessel.refDens,
            dockDensSource: "Final Survey"
        )
        loadableRequest = bundle.loadable
        recomputeAll(persist: persist)
    }

    func recomputeAll(persist: Bool = true) {
        if let sRes = try? MaritimeEngine.computeAllSurveys(vessel: vessel, surveys: surveys, comparePair: comparePair) {
            surveyResult = sRes
        }
        let activeSt = surveyResult.stageAt(surveyResult.activeStageForTrim)
        trimmingRequest.dockDens = (activeSt.valid && activeSt.dockDens > 0) ? activeSt.dockDens : vessel.refDens
        trimmingRequest.blRemainingMt = surveyResult.remainingCargo
        trimmingRequest.isDischarging = surveyResult.isDischarging

        if let tRes = try? MaritimeEngine.solveTrimming(vessel: vessel, request: trimmingRequest) {
            trimmingResult = tRes
            let maxIdx = max(0, tRes.pouringStages.count - 1)
            activePourStageIdx = min(activePourStageIdx, maxIdx)
        }
        trimmingTable = MaritimeEngine.buildTrimmingTable(vessel: vessel)

        if let lRes = try? MaritimeEngine.computeLoadable(vessel: vessel, request: loadableRequest) {
            loadableResult = lRes
        }

        if let (rpt, raw) = try? MaritimeEngine.buildSurveyReport(
            vessel: vessel,
            surveys: surveys,
            comparePair: comparePair,
            isCompare: reportIsCompare,
            singleStageIdx: reportSingleStageIdx,
            remark: reportRemark,
            langCode: lang.rawValue
        ) {
            reportModel = rpt
            reportJson = raw
        }

        if persist {
            savePersisted()
        }
    }

    private func savePersisted() {
        let snap = PersistedAppState(
            vessel: vessel,
            surveys: surveys,
            comparePair: comparePair,
            trimmingRequest: trimmingRequest,
            loadableRequest: loadableRequest,
            reportIsCompare: reportIsCompare,
            reportSingleStageIdx: reportSingleStageIdx,
            reportRemark: reportRemark,
            lang: lang,
            isDark: isDark
        )
        if let data = try? JSONEncoder().encode(snap) {
            try? data.write(to: stateUrl, options: .atomic)
        }
    }

    func toggleLanguage() {
        lang = lang.toggled()
        recomputeAll()
    }

    func toggleTheme() {
        isDark.toggle()
        savePersisted()
    }

    func loadPreset(holdCount: Int) {
        if let bundle = try? MaritimeEngine.loadVesselPreset(holdCount: holdCount) {
            applyPreset(bundle)
            toastMessage = "Loaded \(bundle.vessel.name)"
        }
    }

    func loadMeridianDemo() {
        if let bundle = try? MaritimeEngine.loadMvMeridianDemo() {
            applyPreset(bundle)
            reportIsCompare = true
            comparePair = "0-2"
            recomputeAll()
            toastMessage = "Loaded MV Meridian Demo (9,800.92 mt)"
        }
    }

    func syncTrimDraftsFromSurvey() {
        let st = surveyResult.stageAt(surveyResult.activeStageForTrim)
        guard let g = st.geom else { return }
        trimmingRequest.initialAft = g.aft
        trimmingRequest.initialMid = g.mid
        trimmingRequest.initialFwd = g.fwd
        recomputeAll()
    }

    func toggleHoldForTrim(_ idx: Int) {
        var sel = trimmingRequest.selectedHolds
        if let pos = sel.firstIndex(of: idx) {
            sel.remove(at: pos)
        } else if sel.count < trimmingRequest.mode {
            sel.append(idx)
        }
        sel.sort()
        var seq = trimmingRequest.pouringSequence.filter { sel.contains($0) }
        for h in sel where !seq.contains(h) { seq.append(h) }
        trimmingRequest.selectedHolds = sel
        trimmingRequest.pouringSequence = seq
        recomputeAll()
    }

    func swapPouringSequence() {
        trimmingRequest.pouringSequence.reverse()
        recomputeAll()
    }

    func autoFillMinRob() {
        let r = loadableResult.reqStartRob
        loadableRequest.robHsfo = ceil(r.hsfo * 10) / 10
        loadableRequest.robVlsfo = ceil(r.vlsfo * 10) / 10
        loadableRequest.robMgo = ceil(r.mgo * 10) / 10
        loadableRequest.robFw = ceil(r.fw * 10) / 10
        recomputeAll()
    }

    func addPort() {
        let letter = String(UnicodeScalar(65 + (loadableRequest.ports.count % 26))!)
        let p = LoadablePortInput(
            name: "Port \(letter)",
            role: "pass",
            distOut: 500,
            spdOut: 12.5,
            spdIn: 11.5,
            inportDays: 2,
            draftEnabled: false,
            maxDraft: vessel.llSummer,
            dens: vessel.refDens
        )
        loadableRequest.ports.append(p)
        recomputeAll()
    }

    func removePort(at index: Int) {
        guard loadableRequest.ports.count > 2, loadableRequest.ports.indices.contains(index) else { return }
        loadableRequest.ports.remove(at: index)
        recomputeAll()
    }

    func importCsvText(_ raw: String) -> String {
        guard let prev = try? MaritimeEngine.previewCsv(rawText: raw), prev.valid else {
            return "Invalid CSV file"
        }
        guard let analysis = try? MaritimeEngine.analyzeCsv(
            rawText: raw,
            hasHeader: prev.hasHeader,
            mapping: prev.guessedMapping,
            vesselLbp: vessel.lbp
        ) else {
            return "Failed to analyze CSV"
        }
        let rows = analysis.convertedRows.isEmpty ? analysis.rawRows : analysis.convertedRows
        guard rows.count >= 2 else { return "Need at least 2 valid hydrostatic rows" }
        vessel.hydrostatics = rows
        recomputeAll()
        toastMessage = "Imported \(rows.count) rows"
        return "Imported \(rows.count) rows"
    }

    func exportVesselJsonData() -> Data? {
        let snap = PersistedAppState(
            vessel: vessel,
            surveys: surveys,
            comparePair: comparePair,
            trimmingRequest: trimmingRequest,
            loadableRequest: loadableRequest,
            reportIsCompare: reportIsCompare,
            reportSingleStageIdx: reportSingleStageIdx,
            reportRemark: reportRemark,
            lang: lang,
            isDark: isDark
        )
        return try? JSONEncoder().encode(snap)
    }

    func importVesselJsonData(_ data: Data) -> String {
        guard let parsed = try? JSONDecoder().decode(PersistedAppState.self, from: data),
              parsed.vessel.holds.count >= 2 else {
            return "Invalid vessel JSON"
        }
        applyPersisted(parsed, persist: true)
        toastMessage = "Imported \(parsed.vessel.name)"
        return "Imported \(parsed.vessel.name)"
    }

    func plainTextReport() -> String {
        MaritimeEngine.formatTextReport(reportJson: reportJson)
    }

    func pdfReportData() -> Data? {
        try? MaritimeEngine.renderPdfData(reportJson: reportJson)
    }
}
