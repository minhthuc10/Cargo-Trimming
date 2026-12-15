import Foundation
import SwiftUI

struct PersistedAppState: Codable {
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
    var lang: AppLang = .en
    var isDark: Bool = false
}

struct FleetVesselEntry: Codable, Identifiable {
    var id: String
    var updatedAt: String
    var state: PersistedAppState
}

struct FleetStoragePayload: Codable {
    var activeId: String
    var vessels: [FleetVesselEntry]
}

@MainActor
final class MaritimeStore: ObservableObject {
    @Published var activeTab: Int = 0
    @Published var surveySubTab: Int = 0
    @Published var loadableSubTab: Int = 0
    @Published var activeSurveyStage: Int = 2

    @Published var activeVesselId: String = ""
    @Published var fleet: [FleetVesselEntry] = []
    @Published var savedSurveys: [SavedSurveyRecord] = []

    @Published var vessel: VesselParticulars = VesselParticulars()
    @Published var surveys: [SurveyStageInput] = [SurveyStageInput(), SurveyStageInput(), SurveyStageInput()]
    @Published var comparePair: String = "0-2"
    @Published var surveyResult: AllSurveysResult = AllSurveysResult()

    @Published var trimmingRequest: TrimmingRequest = TrimmingRequest()
    @Published var sel2: [Int] = [0, 1]
    @Published var seq2: [Int] = [0, 1]
    @Published var sel3: [Int] = [0, 1, 2]
    @Published var seq3: [Int] = [0, 1, 2]
    @Published var trimmingResult: TrimmingResult = TrimmingResult()
    @Published var activePourStageIdx: Int = 0

    @Published var trimmingTable: TrimmingTable? = nil
    @Published var tableDimUnit: String = "m"
    @Published var tableLookupDraft: Double? = nil
    @Published var tableLookupResult: TrimLookupResult? = nil

    @Published var loadableRequest: LoadableRequest = LoadableRequest()
    @Published var loadableResult: LoadableResult = LoadableResult()
    @Published var collapsedPortIndices: Set<Int> = []

    @Published var reportIsCompare: Bool = true
    @Published var reportSingleStageIdx: Int = 2
    @Published var reportRemark: String = ""
    @Published var signatures: [ReportSignatureSlot] = ReportSignatureSlot.defaults()
    @Published var reportModel: SurveyPdfReport = SurveyPdfReport()
    @Published var reportJson: String = "{}"

    @Published var lang: AppLang = .en
    @Published var isDark: Bool = false

    // Sheets & Modals
    @Published var editVesselPresented: Bool = false
    @Published var vesselManagerPresented: Bool = false
    @Published var savedSurveysPresented: Bool = false
    @Published var saveSurveySheetPresented: Bool = false
    @Published var newVesselSheetPresented: Bool = false
    @Published var resetConfirmPresented: Bool = false
    @Published var pendingDeleteVesselId: String? = nil
    @Published var csvMapper: CsvMapperState? = nil

    @Published var engineVersion: String = "4.0.0"
    @Published var toastMessage: String? = nil

    var strings: MaritimeStrings { MaritimeStrings.forLang(lang) }

    private var docsDir: URL {
        FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first!
    }
    private var fleetUrl: URL { docsDir.appendingPathComponent("maritime_fleet_v4.json") }
    private var legacyStateUrl: URL { docsDir.appendingPathComponent("maritime_native_state_v4.json") }
    private var archiveUrl: URL { docsDir.appendingPathComponent("maritime_saved_surveys_v4.json") }

    init() {
        engineVersion = MaritimeEngine.engineVersion()
        savedSurveys = loadSavedSurveys()
        let (aid, list) = loadFleetOrDefault()
        fleet = list
        let entry = list.first(where: { $0.id == aid }) ?? list[0]
        activeVesselId = entry.id
        applyPersisted(entry.state, persist: false)
    }

    private func nowIso() -> String {
        let df = DateFormatter()
        df.locale = Locale(identifier: "en_US_POSIX")
        df.dateFormat = "yyyy-MM-dd HH:mm"
        return df.string(from: Date())
    }

    private func todayDate() -> String {
        let df = DateFormatter()
        df.locale = Locale(identifier: "en_US_POSIX")
        df.dateFormat = "yyyy-MM-dd"
        return df.string(from: Date())
    }

    private func ensure3(_ list: [SurveyStageInput]) -> [SurveyStageInput] {
        (0..<3).map { i in i < list.count ? list[i] : SurveyStageInput() }
    }

    private func loadFleetOrDefault() -> (String, [FleetVesselEntry]) {
        if let data = try? Data(contentsOf: fleetUrl),
           let payload = try? JSONDecoder().decode(FleetStoragePayload.self, from: data),
           !payload.vessels.isEmpty {
            return (payload.activeId, payload.vessels)
        }
        if let data = try? Data(contentsOf: legacyStateUrl),
           let old = try? JSONDecoder().decode(PersistedAppState.self, from: data),
           old.vessel.holds.count >= 2 {
            let e = FleetVesselEntry(id: UUID().uuidString, updatedAt: nowIso(), state: old)
            return (e.id, [e])
        }
        if let bundle = try? MaritimeEngine.loadVesselPreset(holdCount: 9) {
            let st = fromPreset(bundle, lang: .en, isDark: false)
            let e = FleetVesselEntry(id: UUID().uuidString, updatedAt: nowIso(), state: st)
            return (e.id, [e])
        }
        let e = FleetVesselEntry(id: UUID().uuidString, updatedAt: nowIso(), state: PersistedAppState())
        return (e.id, [e])
    }

    private func loadSavedSurveys() -> [SavedSurveyRecord] {
        guard let data = try? Data(contentsOf: archiveUrl),
              let list = try? JSONDecoder().decode([SavedSurveyRecord].self, from: data) else {
            return []
        }
        return list
    }

    private func persistSavedSurveys() {
        if let data = try? JSONEncoder().encode(savedSurveys) {
            try? data.write(to: archiveUrl, options: .atomic)
        }
    }

    private func fromPreset(_ bundle: VesselPresetBundle, lang: AppLang, isDark: Bool) -> PersistedAppState {
        let fin = bundle.surveys.count > 2 ? bundle.surveys[2] : SurveyStageInput()
        let da = ((fin.ap ?? 17.5) + (fin.aftStbd ?? 17.5)) / 2.0
        let dm = ((fin.mp ?? 17.2) + (fin.ms ?? 17.2)) / 2.0
        let df = ((fin.fp ?? 16.8) + (fin.fs ?? 16.8)) / 2.0
        return PersistedAppState(
            vessel: bundle.vessel,
            surveys: ensure3(bundle.surveys),
            comparePair: "0-2",
            trimmingRequest: TrimmingRequest(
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
            ),
            sel2: bundle.defaultSel2,
            seq2: bundle.defaultSel2,
            sel3: bundle.defaultSel3,
            seq3: bundle.defaultSel3,
            tableLookupDraft: nil,
            tableDimUnit: "m",
            loadableRequest: bundle.loadable,
            reportIsCompare: true,
            reportSingleStageIdx: 2,
            reportRemark: "",
            signatures: ReportSignatureSlot.defaults(),
            lang: lang,
            isDark: isDark
        )
    }

    private func snapshot() -> PersistedAppState {
        PersistedAppState(
            vessel: vessel,
            surveys: ensure3(surveys),
            comparePair: comparePair,
            trimmingRequest: trimmingRequest,
            sel2: sel2,
            seq2: seq2,
            sel3: sel3,
            seq3: seq3,
            tableLookupDraft: tableLookupDraft,
            tableDimUnit: tableDimUnit,
            loadableRequest: loadableRequest,
            reportIsCompare: reportIsCompare,
            reportSingleStageIdx: reportSingleStageIdx,
            reportRemark: reportRemark,
            signatures: signatures.isEmpty ? ReportSignatureSlot.defaults() : signatures,
            lang: lang,
            isDark: isDark
        )
    }

    private func persistFleet() {
        let snap = snapshot()
        if let idx = fleet.firstIndex(where: { $0.id == activeVesselId }) {
            fleet[idx].state = snap
            fleet[idx].updatedAt = nowIso()
        } else {
            let nid = activeVesselId.isEmpty ? UUID().uuidString : activeVesselId
            activeVesselId = nid
            fleet.insert(FleetVesselEntry(id: nid, updatedAt: nowIso(), state: snap), at: 0)
        }
        let payload = FleetStoragePayload(activeId: activeVesselId, vessels: fleet)
        if let data = try? JSONEncoder().encode(payload) {
            try? data.write(to: fleetUrl, options: .atomic)
        }
    }

    private func applyPersisted(_ st: PersistedAppState, persist: Bool) {
        let n = max(2, st.vessel.holds.count)
        let defSel2 = [0, n - 1]
        let defSel3 = n >= 3 ? [0, (n - 1) / 2, n - 1] : defSel2
        let s2 = st.sel2.filter { $0 >= 0 && $0 < n }
        let s3 = st.sel3.filter { $0 >= 0 && $0 < n }

        vessel = st.vessel
        surveys = ensure3(st.surveys)
        comparePair = st.comparePair
        trimmingRequest = st.trimmingRequest
        sel2 = s2.count == 2 ? s2 : defSel2
        seq2 = st.seq2.filter { sel2.contains($0) }.isEmpty ? sel2 : st.seq2.filter { sel2.contains($0) }
        sel3 = s3.count == (n >= 3 ? 3 : 2) ? s3 : defSel3
        seq3 = st.seq3.filter { sel3.contains($0) }.isEmpty ? sel3 : st.seq3.filter { sel3.contains($0) }
        tableLookupDraft = st.tableLookupDraft
        tableDimUnit = st.tableDimUnit == "cm" ? "cm" : "m"
        loadableRequest = st.loadableRequest
        reportIsCompare = st.reportIsCompare
        reportSingleStageIdx = st.reportSingleStageIdx
        reportRemark = st.reportRemark
        signatures = st.signatures.isEmpty ? ReportSignatureSlot.defaults() : st.signatures
        lang = st.lang
        isDark = st.isDark
        recomputeAll(persist: persist)
    }

    func showToast(_ msg: String) {
        toastMessage = msg
        Task {
            try? await Task.sleep(nanoseconds: 2_600_000_000)
            if toastMessage == msg {
                toastMessage = nil
            }
        }
    }

    func recomputeAll(persist: Bool = true) {
        if let sRes = try? MaritimeEngine.computeAllSurveys(vessel: vessel, surveys: surveys, comparePair: comparePair) {
            surveyResult = sRes
        }
        let activeSt = surveyResult.stageAt(surveyResult.activeStageForTrim)
        trimmingRequest.dockDens = (activeSt.valid && activeSt.dockDens > 0) ? activeSt.dockDens : vessel.refDens
        trimmingRequest.dockDensSource = surveyResult.activeStageForTrim == 0 ? "Initial Survey" : (surveyResult.activeStageForTrim == 1 ? "Intermediate Survey" : "Final Survey")
        trimmingRequest.blRemainingMt = surveyResult.remainingCargo
        trimmingRequest.isDischarging = surveyResult.isDischarging

        if let tRes = try? MaritimeEngine.solveTrimming(vessel: vessel, request: trimmingRequest) {
            trimmingResult = tRes
            let maxIdx = max(0, tRes.pouringStages.count - 1)
            activePourStageIdx = min(activePourStageIdx, maxIdx)
        }
        trimmingTable = MaritimeEngine.buildTrimmingTable(vessel: vessel)
        if let d = tableLookupDraft, d.isFinite, d > 0 {
            tableLookupResult = MaritimeEngine.lookupTrimAtDraft(vessel: vessel, targetDraft: d)
        } else {
            tableLookupResult = nil
        }

        if let lRes = try? MaritimeEngine.computeLoadable(vessel: vessel, request: loadableRequest) {
            loadableResult = lRes
        }

        let endIdx = reportIsCompare ? (comparePair == "0-1" ? 1 : 2) : max(0, min(2, reportSingleStageIdx))
        let sigDate = endIdx < surveys.count ? surveys[endIdx].date : ""
        let enabledSigs = signatures.filter { $0.enabled }.map { slot in
            SurveyPdfSignature(label: slot.label.isEmpty ? slot.pos : slot.label, name: slot.name, date: sigDate)
        }
        if let (rpt, raw) = try? MaritimeEngine.buildSurveyReport(
            vessel: vessel,
            surveys: surveys,
            comparePair: comparePair,
            isCompare: reportIsCompare,
            singleStageIdx: reportSingleStageIdx,
            remark: reportRemark,
            langCode: lang.rawValue,
            signatures: enabledSigs
        ) {
            reportModel = rpt
            reportJson = raw
        }

        if persist {
            persistFleet()
        }
    }

    // ==================== THEME & LANGUAGE ====================
    func toggleLanguage() {
        lang = lang.toggled()
        recomputeAll()
    }

    func toggleTheme() {
        isDark.toggle()
        persistFleet()
    }

    // ==================== DRAFT SURVEY ====================
    func autoFillManualHydroBounds(stageIdx: Int, stepM: Double) {
        let step = (stepM.isFinite && stepM > 0) ? stepM : 1.0
        guard let geom = surveyResult.stageAt(stageIdx).geom, stageIdx < surveys.count else { return }
        let d = geom.lookupDraft
        let r4: (Double) -> Double = { ($0 * 10000).rounded() / 10000 }
        let d1 = r4(floor(d / step) * step)
        let d2 = r4(d1 + step)
        let dp1 = r4(floor((d + 0.5) / step) * step)
        let dp2 = r4(dp1 + step)
        let dm1 = r4(floor((d - 0.5) / step) * step)
        let dm2 = r4(dm1 + step)
        surveys[stageIdx].manualHydro.draftLo = d1
        surveys[stageIdx].manualHydro.draftHi = d2
        surveys[stageIdx].manualHydro.mctPDLo = dp1
        surveys[stageIdx].manualHydro.mctPDHi = dp2
        surveys[stageIdx].manualHydro.mctMDLo = dm1
        surveys[stageIdx].manualHydro.mctMDHi = dm2
        recomputeAll()
        showToast("Auto-filled bounds @ step \(step)m")
    }

    func sendCurrentSurveyToTrimming() {
        let stage = surveyResult.stageAt(activeSurveyStage).geom != nil
            ? surveyResult.stageAt(activeSurveyStage)
            : surveyResult.stageAt(surveyResult.activeStageForTrim)
        guard let g = stage.geom else {
            showToast("Complete observed drafts first")
            return
        }
        trimmingRequest.initialAft = g.aft
        trimmingRequest.initialMid = g.mid
        trimmingRequest.initialFwd = g.fwd
        activeTab = 1
        recomputeAll()
        showToast("Drafts sent to Cargo Trimming")
    }

    // ==================== CARGO TRIMMING ====================
    func setTrimMode(_ mode: Int) {
        let n = vessel.holds.count
        let targetMode = (mode == 3 && n >= 3) ? 3 : 2
        let targetSel: [Int]
        if targetMode == 3 {
            let valid = sel3.filter { $0 >= 0 && $0 < n }
            targetSel = valid.count == 3 ? valid : [0, (n - 1) / 2, n - 1]
        } else {
            let valid = sel2.filter { $0 >= 0 && $0 < n }
            targetSel = valid.count == 2 ? valid : [0, max(1, n - 1)]
        }
        let rawSeq = targetMode == 3 ? seq3 : seq2
        var targetSeq = rawSeq.filter { targetSel.contains($0) }
        for h in targetSel where !targetSeq.contains(h) { targetSeq.append(h) }
        trimmingRequest.mode = targetMode
        trimmingRequest.selectedHolds = targetSel
        trimmingRequest.pouringSequence = targetSeq
        recomputeAll()
    }

    func syncTrimDraftsFromSurvey() {
        let st = surveyResult.stageAt(surveyResult.activeStageForTrim)
        guard let g = st.geom else { return }
        trimmingRequest.initialAft = g.aft
        trimmingRequest.initialMid = g.mid
        trimmingRequest.initialFwd = g.fwd
        recomputeAll()
        showToast("Pulled drafts from Survey")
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
        if trimmingRequest.mode == 3 { sel3 = sel; seq3 = seq } else { sel2 = sel; seq2 = seq }
        recomputeAll()
    }

    func movePouringHold(pos: Int, dir: Int) {
        var seq = trimmingRequest.pouringSequence
        let target = pos + dir
        guard seq.indices.contains(pos), seq.indices.contains(target) else { return }
        seq.swapAt(pos, target)
        trimmingRequest.pouringSequence = seq
        if trimmingRequest.mode == 3 { seq3 = seq } else { seq2 = seq }
        recomputeAll()
    }

    func applyPouringPreset(_ preset: String) {
        let sorted = trimmingRequest.selectedHolds.sorted()
        let next: [Int]
        switch preset {
        case "swap2": next = trimmingRequest.pouringSequence.reversed()
        case "fwd3": next = sorted
        case "aft3": next = sorted.reversed()
        case "mid3": next = sorted.count == 3 ? [sorted[1], sorted[0], sorted[2]] : sorted
        default: next = trimmingRequest.pouringSequence
        }
        trimmingRequest.pouringSequence = next
        if trimmingRequest.mode == 3 { seq3 = next } else { seq2 = next }
        recomputeAll()
    }

    func generateTrimmingTextReport() -> String {
        MaritimeEngine.formatTrimmingReportText(vesselName: vessel.name, req: trimmingRequest, res: trimmingResult)
    }

    // ==================== LOADABLE & ROB TABLE ====================
    func pullRobFromSurvey() {
        let d = surveys[activeSurveyStage].deductibles
        loadableRequest.robHsfo = d.hsfo
        loadableRequest.robVlsfo = d.vlsfo
        loadableRequest.robMgo = d.lsmgo
        loadableRequest.robFw = d.fw
        loadableRequest.robBw = d.bw
        loadableRequest.robLo = d.lo
        loadableRequest.robOther = d.other
        recomputeAll()
        showToast("Pulled ROB from Survey")
    }

    func autoFillMinRob() {
        let r = loadableResult.reqStartRob
        loadableRequest.robHsfo = ceil(r.hsfo * 10) / 10
        loadableRequest.robVlsfo = ceil(r.vlsfo * 10) / 10
        loadableRequest.robMgo = ceil(r.mgo * 10) / 10
        loadableRequest.robFw = ceil(r.fw * 10) / 10
        recomputeAll()
        showToast("Auto-filled minimum Start ROB")
    }

    func applyLoadableAsTargetCargo() {
        let w = loadableResult.wLoadable
        guard w.isFinite, w > 0 else { return }
        let rounded = (w * 10).rounded() / 10
        vessel.targetCargo = rounded
        recomputeAll()
        showToast("Applied \(fmtComma(rounded, 1)) MT as Target B/L")
    }

    func addPort() {
        let letter = String(UnicodeScalar(65 + (loadableRequest.ports.count % 26))!)
        let prevRates = loadableRequest.ports.last?.rates ?? LegConsumptionRates()
        let p = LoadablePortInput(
            name: "Port \(letter)",
            role: "pass",
            distOut: 500,
            spdOut: 12.5,
            spdIn: 11.5,
            rates: prevRates,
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

    func movePort(at index: Int, dir: Int) {
        let target = index + dir
        guard loadableRequest.ports.indices.contains(index), loadableRequest.ports.indices.contains(target) else { return }
        loadableRequest.ports.swapAt(index, target)
        recomputeAll()
    }

    func resetPortBlank(at index: Int) {
        guard loadableRequest.ports.indices.contains(index) else { return }
        let letter = String(UnicodeScalar(65 + (index % 26))!)
        loadableRequest.ports[index] = LoadablePortInput(name: "Port \(letter)", role: loadableRequest.ports[index].role)
        recomputeAll()
    }

    func togglePortCollapsed(_ idx: Int) {
        if collapsedPortIndices.contains(idx) { collapsedPortIndices.remove(idx) } else { collapsedPortIndices.insert(idx) }
    }

    func toggleAllPortsCollapsed() {
        let n = loadableRequest.ports.count
        if n > 0 && collapsedPortIndices.count >= n {
            collapsedPortIndices.removeAll()
        } else {
            collapsedPortIndices = Set(0..<n)
        }
    }

    func setRobOverride(portIdx: Int, key: String, value: Double?) {
        guard loadableRequest.ports.indices.contains(portIdx) else { return }
        var map = loadableRequest.ports[portIdx].robOverrides
        if let v = value, v.isFinite {
            let parts = key.split(separator: "_", maxSplits: 1)
            if parts.count == 2 {
                let st = String(parts[0])
                switch parts[1] {
                case "disp": map.removeValue(forKey: "\(st)_draft"); map.removeValue(forKey: "\(st)_cargo")
                case "draft": map.removeValue(forKey: "\(st)_disp"); map.removeValue(forKey: "\(st)_cargo")
                case "cargo": map.removeValue(forKey: "\(st)_disp"); map.removeValue(forKey: "\(st)_draft")
                default: break
                }
            }
            map[key] = v
        } else {
            map.removeValue(forKey: key)
        }
        loadableRequest.ports[portIdx].robOverrides = map
        recomputeAll()
    }

    func clearAllRobOverrides() {
        for i in loadableRequest.ports.indices {
            loadableRequest.ports[i].robOverrides = [:]
        }
        recomputeAll()
        showToast("Cleared all inline ROB edits")
    }

    func generateLoadableTextReport() -> String {
        MaritimeEngine.formatLoadableReportText(vesselName: vessel.name, res: loadableResult)
    }

    // ==================== SAVED SURVEYS & RESET ====================
    func saveCurrentSurveyToArchive(name: String, overwriteId: String? = nil) {
        let cleanName = name.trimmingCharacters(in: .whitespacesAndNewlines)
        let finalName = cleanName.isEmpty ? "\(vessel.name) (\(todayDate()))" : cleanName
        let rec = SavedSurveyRecord(
            id: overwriteId ?? UUID().uuidString,
            name: finalName,
            savedAt: nowIso(),
            vesselName: vessel.name,
            imo: vessel.imo,
            pol: vessel.pol,
            pod: vessel.pod,
            cargoDesc: vessel.cargoDesc,
            targetCargo: vessel.targetCargo,
            loadedCargoMt: surveyResult.loadedCargo,
            comparePair: comparePair,
            reportRemark: reportRemark,
            surveys: ensure3(surveys)
        )
        if let oid = overwriteId, let idx = savedSurveys.firstIndex(where: { $0.id == oid }) {
            savedSurveys[idx] = rec
        } else {
            savedSurveys.insert(rec, at: 0)
        }
        persistSavedSurveys()
        saveSurveySheetPresented = false
        showToast("Saved survey \"\(finalName)\"")
    }

    func recallSavedSurvey(id: String) {
        guard let rec = savedSurveys.first(where: { $0.id == id }) else { return }
        if !rec.pol.isEmpty { vessel.pol = rec.pol }
        if !rec.pod.isEmpty { vessel.pod = rec.pod }
        if !rec.cargoDesc.isEmpty { vessel.cargoDesc = rec.cargoDesc }
        if let tc = rec.targetCargo { vessel.targetCargo = tc }
        surveys = ensure3(rec.surveys)
        comparePair = rec.comparePair
        reportRemark = rec.reportRemark
        savedSurveysPresented = false
        activeTab = 4
        recomputeAll()
        showToast("Loaded \"\(rec.name)\"")
    }

    func deleteSavedSurvey(id: String) {
        savedSurveys.removeAll { $0.id == id }
        persistSavedSurveys()
        showToast("Deleted saved survey")
    }

    func resetInputsKeepVessel() {
        let blank = SurveyStageInput(date: todayDate(), dockDens: vessel.refDens)
        let n = vessel.holds.count
        let s2 = [0, max(1, n - 1)]
        let s3 = n >= 3 ? [0, (n - 1) / 2, n - 1] : s2
        surveys = [blank, blank, blank]
        trimmingRequest = TrimmingRequest(
            mode: 2, cargoSource: "manual", manualCargoMt: nil,
            initialAft: 0, initialMid: 0, initialFwd: 0,
            selectedHolds: s2, pouringSequence: s2, dockDens: vessel.refDens
        )
        sel2 = s2; seq2 = s2; sel3 = s3; seq3 = s3
        loadableRequest = LoadableRequest(
            ports: [
                LoadablePortInput(name: "Port A (Current)", role: "pass", dens: vessel.refDens),
                LoadablePortInput(name: "Port B (POL)", role: "load", dens: vessel.refDens),
                LoadablePortInput(name: "Port C (POD)", role: "disch", dens: vessel.refDens)
            ],
            holdSf: Array(repeating: 1.25, count: n),
            holdEnabled: Array(repeating: true, count: n)
        )
        reportRemark = ""
        recomputeAll()
        showToast("Inputs cleared (vessel profile preserved)")
    }

    // ==================== VESSEL, HOLDS & HYDROSTATICS ====================
    func resizeVesselHolds(_ newCount: Int) {
        let n = max(2, min(12, newCount))
        let avgCap = vessel.holds.first(where: { $0.capM3 > 0 })?.capM3 ?? 12500.0
        let gen = MaritimeEngine.generateHolds(holdCount: n, lbp: vessel.lbp, defaultCapM3: avgCap)
        vessel.holds = gen.enumerated().map { idx, g in
            if idx < vessel.holds.count {
                var old = vessel.holds[idx]
                old.id = idx + 1
                if old.name.isEmpty { old.name = "CH\(idx + 1)" }
                return old
            }
            return g
        }
        syncHoldArrays()
        recomputeAll()
    }

    private func syncHoldArrays() {
        let n = vessel.holds.count
        let s2 = sel2.filter { $0 < n }
        sel2 = s2.count == 2 ? s2 : [0, max(1, n - 1)]
        seq2 = seq2.filter { sel2.contains($0) }.isEmpty ? sel2 : seq2.filter { sel2.contains($0) }
        let s3 = sel3.filter { $0 < n }
        sel3 = s3.count == (n >= 3 ? 3 : 2) ? s3 : (n >= 3 ? [0, (n - 1) / 2, n - 1] : sel2)
        seq3 = seq3.filter { sel3.contains($0) }.isEmpty ? sel3 : seq3.filter { sel3.contains($0) }
        if trimmingRequest.mode == 3 && n < 3 { trimmingRequest.mode = 2 }
        trimmingRequest.selectedHolds = trimmingRequest.mode == 3 ? sel3 : sel2
        trimmingRequest.pouringSequence = trimmingRequest.mode == 3 ? seq3 : seq2
        loadableRequest.holdEnabled = (0..<n).map { i in i < loadableRequest.holdEnabled.count ? loadableRequest.holdEnabled[i] : true }
        loadableRequest.holdSf = (0..<n).map { i in i < loadableRequest.holdSf.count ? loadableRequest.holdSf[i] : loadableRequest.commonSf }
    }

    func autoSpaceHoldLcgs() {
        let gen = MaritimeEngine.generateHolds(holdCount: vessel.holds.count, lbp: vessel.lbp, defaultCapM3: vessel.holds.first?.capM3 ?? 12500)
        for i in vessel.holds.indices where i < gen.count {
            vessel.holds[i].lcg = gen[i].lcg
        }
        recomputeAll()
        showToast("Auto-spaced \(vessel.holds.count) hold LCGs")
    }

    func addHydroRow(_ row: HydroRow) {
        vessel.hydrostatics.append(row)
        vessel.hydrostatics.sort { $0.draft < $1.draft }
        recomputeAll()
    }

    func updateHydroRow(at idx: Int, row: HydroRow) {
        guard vessel.hydrostatics.indices.contains(idx) else { return }
        vessel.hydrostatics[idx] = row
        vessel.hydrostatics.sort { $0.draft < $1.draft }
        recomputeAll()
    }

    func deleteHydroRow(at idx: Int) {
        guard vessel.hydrostatics.indices.contains(idx) else { return }
        vessel.hydrostatics.remove(at: idx)
        recomputeAll()
    }

    func exportHydroCsvText() -> String {
        var lines = ["Draft_m,Disp_mt,TPC,LCF_m,MTC"]
        for r in vessel.hydrostatics {
            let dispStr = r.disp.map { String($0) } ?? ""
            lines.append("\(r.draft),\(dispStr),\(r.tpc),\(r.lcf),\(r.mtc)")
        }
        return lines.joined(separator: "\n")
    }

    // ==================== INTERACTIVE CSV MAPPER ====================
    func openCsvMapper(rawText: String, sourceLabel: String = "CSV") {
        guard let prev = try? MaritimeEngine.previewCsv(rawText: rawText), prev.valid else {
            showToast("Invalid CSV file or format")
            return
        }
        guard let analysis = try? MaritimeEngine.analyzeCsv(
            rawText: rawText, hasHeader: prev.hasHeader, mapping: prev.guessedMapping, vesselLbp: vessel.lbp
        ) else {
            showToast("Failed to analyze CSV")
            return
        }
        csvMapper = CsvMapperState(
            rawText: rawText,
            sourceLabel: sourceLabel,
            preview: prev,
            hasHeader: prev.hasHeader,
            mapping: prev.guessedMapping,
            analysis: analysis,
            awaitingLcfConfirm: false
        )
    }

    func updateCsvMapperConfig(hasHeader: Bool, mapping: CsvMapping) {
        guard var cur = csvMapper else { return }
        if let analysis = try? MaritimeEngine.analyzeCsv(
            rawText: cur.rawText, hasHeader: hasHeader, mapping: mapping, vesselLbp: vessel.lbp
        ) {
            cur.hasHeader = hasHeader
            cur.mapping = mapping
            cur.analysis = analysis
            cur.awaitingLcfConfirm = false
            csvMapper = cur
        }
    }

    func proceedCsvMapperImport() {
        guard var cur = csvMapper else { return }
        guard cur.analysis.rawRows.count >= 2 else {
            showToast("Need at least 2 valid hydrostatic rows")
            return
        }
        let m = cur.analysis.mode
        if m == "ApToMidship" || m == "ApNeedsLbp" || m == "FlippedToAftPos" {
            cur.awaitingLcfConfirm = true
            csvMapper = cur
        } else {
            finalizeCsvImport(keepOriginal: false)
        }
    }

    func finalizeCsvImport(keepOriginal: Bool) {
        guard let cur = csvMapper else { return }
        let m = cur.analysis.mode
        let keepAp = keepOriginal && (m == "ApToMidship" || m == "ApNeedsLbp")
        let rows = (keepOriginal || m == "ApNeedsLbp")
            ? cur.analysis.rawRows
            : (cur.analysis.convertedRows.isEmpty ? cur.analysis.rawRows : cur.analysis.convertedRows)
        vessel.hydrostatics = rows
        vessel.lcfKeepAp = keepAp || m == "ApNeedsLbp"
        csvMapper = nil
        recomputeAll()
        showToast("Imported \(rows.count) hydrostatic rows (\(m))")
    }

    // ==================== FLEET MANAGEMENT & LEGACY JSON ====================
    func switchVessel(_ id: String) {
        persistFleet()
        guard let target = fleet.first(where: { $0.id == id }) else { return }
        activeVesselId = target.id
        vesselManagerPresented = false
        applyPersisted(target.state, persist: true)
        showToast("Switched to \(target.state.vessel.name)")
    }

    func createNewBlankVessel(name: String, imo: String, flag: String, holdCount: Int, lbp: Double, lightship: Double, maxFwCap: Double?, openEditor: Bool) {
        persistFleet()
        let n = max(2, min(12, holdCount))
        let safeLbp = lbp > 0 ? lbp : 190.0
        let safeLs = lightship > 0 ? lightship : 10000.0
        let holds = MaritimeEngine.generateHolds(holdCount: n, lbp: safeLbp, defaultCapM3: 12500)
        let v = VesselParticulars(
            name: name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "MV New Vessel" : name.trimmingCharacters(in: .whitespacesAndNewlines),
            imo: imo.trimmingCharacters(in: .whitespacesAndNewlines),
            flag: flag.trimmingCharacters(in: .whitespacesAndNewlines),
            lbp: safeLbp,
            refDens: 1.025,
            lightship: safeLs,
            constant: 0,
            keelThickness: 0,
            targetCargo: nil,
            maxFwCap: maxFwCap,
            marks: DraftMarksConfig(aftA: 0, midA: 0, fwdA: 0, aftB: nil, midB: nil, fwdB: nil),
            holds: holds,
            hydrostatics: []
        )
        let blankSv = SurveyStageInput(date: todayDate(), dockDens: 1.025)
        let s2 = [0, max(1, n - 1)]
        let s3 = n >= 3 ? [0, (n - 1) / 2, n - 1] : s2
        let st = PersistedAppState(
            vessel: v,
            surveys: [blankSv, blankSv, blankSv],
            trimmingRequest: TrimmingRequest(mode: 2, cargoSource: "manual", manualCargoMt: nil, initialAft: 0, initialMid: 0, initialFwd: 0, selectedHolds: s2, pouringSequence: s2, dockDens: 1.025),
            sel2: s2, seq2: s2, sel3: s3, seq3: s3,
            loadableRequest: LoadableRequest(
                ports: [
                    LoadablePortInput(name: "Port A (Current)", role: "pass"),
                    LoadablePortInput(name: "Port B (POL)", role: "load"),
                    LoadablePortInput(name: "Port C (POD)", role: "disch")
                ],
                holdSf: Array(repeating: 1.25, count: n),
                holdEnabled: Array(repeating: true, count: n)
            ),
            signatures: ReportSignatureSlot.defaults(),
            lang: lang,
            isDark: isDark
        )
        let entry = FleetVesselEntry(id: UUID().uuidString, updatedAt: nowIso(), state: st)
        fleet.insert(entry, at: 0)
        activeVesselId = entry.id
        let wasInManager = vesselManagerPresented
        newVesselSheetPresented = false
        vesselManagerPresented = false
        applyPersisted(st, persist: true)
        if openEditor {
            if wasInManager {
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) { [weak self] in
                    self?.editVesselPresented = true
                }
            } else {
                editVesselPresented = true
            }
        }
        showToast("Created \(v.name) (\(n)H)")
    }

    func confirmDeleteVessel() {
        guard let id = pendingDeleteVesselId else { return }
        pendingDeleteVesselId = nil
        guard fleet.count > 1 else {
            showToast("Cannot delete the last vessel in fleet")
            return
        }
        fleet.removeAll { $0.id == id }
        if id == activeVesselId, let next = fleet.first {
            activeVesselId = next.id
            applyPersisted(next.state, persist: true)
            showToast("Deleted vessel; switched to \(next.state.vessel.name)")
        } else {
            persistFleet()
            showToast("Vessel deleted")
        }
    }

    func loadPreset(holdCount: Int) {
        if let bundle = try? MaritimeEngine.loadVesselPreset(holdCount: holdCount) {
            let st = fromPreset(bundle, lang: lang, isDark: isDark)
            applyPersisted(st, persist: true)
            showToast("Loaded \(bundle.vessel.name)")
        }
    }

    func loadMeridianDemo() {
        persistFleet()
        guard let bundle = try? MaritimeEngine.loadMvMeridianDemo() else { return }
        var st = fromPreset(bundle, lang: lang, isDark: isDark)
        st.reportIsCompare = true
        st.comparePair = "0-2"
        if let idx = fleet.firstIndex(where: { $0.state.vessel.name == "MV Meridian" }) {
            fleet[idx].state = st
            fleet[idx].updatedAt = nowIso()
            activeVesselId = fleet[idx].id
        } else {
            let entry = FleetVesselEntry(id: UUID().uuidString, updatedAt: nowIso(), state: st)
            fleet.insert(entry, at: 0)
            activeVesselId = entry.id
        }
        activeTab = 4
        editVesselPresented = false
        vesselManagerPresented = false
        applyPersisted(st, persist: true)
        showToast("Loaded MV Meridian Demo (9,800.92 mt)")
    }

    private func toParsed(_ id: String, _ updatedAt: String, _ s: PersistedAppState) -> ParsedVesselState {
        ParsedVesselState(
            id: id, updatedAt: updatedAt, vessel: s.vessel, surveys: ensure3(s.surveys),
            comparePair: s.comparePair, trimmingRequest: s.trimmingRequest,
            sel2: s.sel2, seq2: s.seq2, sel3: s.sel3, seq3: s.seq3,
            tableLookupDraft: s.tableLookupDraft, tableDimUnit: s.tableDimUnit,
            loadableRequest: s.loadableRequest, reportIsCompare: s.reportIsCompare,
            reportSingleStageIdx: s.reportSingleStageIdx, reportRemark: s.reportRemark,
            signatures: s.signatures.isEmpty ? ReportSignatureSlot.defaults() : s.signatures
        )
    }

    private func fromParsed(_ p: ParsedVesselState) -> PersistedAppState {
        PersistedAppState(
            vessel: p.vessel, surveys: ensure3(p.surveys), comparePair: p.comparePair,
            trimmingRequest: p.trimmingRequest, sel2: p.sel2, seq2: p.seq2, sel3: p.sel3, seq3: p.seq3,
            tableLookupDraft: p.tableLookupDraft, tableDimUnit: p.tableDimUnit,
            loadableRequest: p.loadableRequest, reportIsCompare: p.reportIsCompare,
            reportSingleStageIdx: p.reportSingleStageIdx, reportRemark: p.reportRemark,
            signatures: p.signatures.isEmpty ? ReportSignatureSlot.defaults() : p.signatures,
            lang: lang, isDark: isDark
        )
    }

    func exportVesselJsonData(vesselId: String? = nil) -> Data? {
        persistFleet()
        let entry = vesselId.flatMap { id in fleet.first(where: { $0.id == id }) }
            ?? fleet.first(where: { $0.id == activeVesselId })
        let parsed = entry.map { toParsed($0.id, $0.updatedAt, $0.state) }
            ?? toParsed(activeVesselId, nowIso(), snapshot())
        return LegacyJsonCodec.exportVesselJsonData(parsed, exportedAtIso: nowIso())
    }

    func exportFleetJsonData() -> Data? {
        persistFleet()
        let parsedList = fleet.map { toParsed($0.id, $0.updatedAt, $0.state) }
        return LegacyJsonCodec.exportFleetJsonData(
            activeId: activeVesselId,
            vessels: parsedList,
            savedSurveys: savedSurveys,
            exportedAtIso: nowIso()
        )
    }

    func importVesselOrFleetJsonData(_ data: Data) -> String {
        do {
            let imported = try LegacyJsonCodec.parseImportData(data)
            persistFleet()

            var svAdded = 0
            if !imported.savedSurveys.isEmpty {
                for rec in imported.savedSurveys {
                    if let idx = savedSurveys.firstIndex(where: { $0.id == rec.id }) {
                        savedSurveys[idx] = rec
                    } else {
                        savedSurveys.insert(rec, at: 0)
                    }
                    svAdded += 1
                }
                persistSavedSurveys()
            }

            let newEntries: [(String?, FleetVesselEntry)] = imported.vessels.map { parsed in
                let entry = FleetVesselEntry(
                    id: UUID().uuidString,
                    updatedAt: parsed.updatedAt.isEmpty ? nowIso() : parsed.updatedAt,
                    state: fromParsed(parsed)
                )
                return (parsed.id, entry)
            }
            let matched = imported.activeId.flatMap { aid in newEntries.first(where: { $0.0 == aid }) } ?? newEntries[0]
            fleet.insert(contentsOf: newEntries.map { $0.1 }, at: 0)
            activeVesselId = matched.1.id
            vesselManagerPresented = false
            editVesselPresented = false
            applyPersisted(matched.1.state, persist: true)

            let svMsg = svAdded > 0 ? " & \(svAdded) saved survey(s)" : ""
            let msg = imported.isFleet
                ? "Imported \(newEntries.count) vessel(s)\(svMsg)"
                : "Imported \(matched.1.state.vessel.name) (\(matched.1.state.vessel.holds.count)H, \(matched.1.state.vessel.hydrostatics.count) hydro rows)\(svMsg)"
            showToast(msg)
            return msg
        } catch {
            let msg = "Import failed: \(error.localizedDescription)"
            showToast(msg)
            return msg
        }
    }

    func plainTextReport() -> String {
        MaritimeEngine.formatTextReport(reportJson: reportJson)
    }

    func pdfReportData() -> Data? {
        try? MaritimeEngine.renderPdfData(reportJson: reportJson)
    }
}
