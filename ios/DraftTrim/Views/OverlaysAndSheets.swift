import SwiftUI
import UniformTypeIdentifiers

// MARK: - Vessel Management Sheet (Fleet Switch, New, Export Single/Fleet, Import Legacy/Native JSON, Delete)

struct VesselManagementView: View {
    @EnvironmentObject var store: MaritimeStore
    @State private var importJsonPresented = false
    @State private var showNewVessel = false
    @State private var shareUrl: URL? = nil

    var body: some View {
        let s = store.strings
        NavigationStack {
            ScrollView {
                VStack(spacing: 12) {
                    HStack(spacing: 8) {
                        Button(s.newVessel) {
                            showNewVessel = true
                        }
                        .maritimeGlassButton(prominent: true)
                        .frame(maxWidth: .infinity)

                        Button(s.importJson) {
                            importJsonPresented = true
                        }
                        .maritimeGlassButton()
                        .frame(maxWidth: .infinity)
                    }

                    Button("\(s.exportFleetJson) (\(store.fleet.count) vessels • \(store.savedSurveys.count) surveys)") {
                        if let data = store.exportFleetJsonData() {
                            let svTag = store.savedSurveys.isEmpty ? "" : "-surveys-\(store.savedSurveys.count)"
                            if let url = TempFileWriter.writeTempFile(data: data, fileName: "vessel-fleet-\(store.fleet.count)\(svTag).json") {
                                shareUrl = url
                            }
                        }
                    }
                    .maritimeGlassButton()
                    .frame(maxWidth: .infinity)

                    ForEach(store.fleet) { entry in
                        let v = entry.state.vessel
                        let isActive = entry.id == store.activeVesselId
                        MaritimeCard(title: v.name, glass: isActive) {
                            HStack {
                                Text("IMO \(v.imo.isEmpty ? "—" : v.imo) • \(v.holds.count)H • LBP \(fmt(v.lbp, 1))m • LS \(fmtComma(v.lightship, 0)) mt")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                                Spacer()
                                if isActive {
                                    Text("ACTIVE")
                                        .font(.caption2.bold())
                                        .foregroundStyle(.green)
                                        .padding(.horizontal, 8)
                                        .padding(.vertical, 3)
                                        .background(Color.green.opacity(0.16), in: Capsule())
                                }
                            }
                            Text("\(v.hydrostatics.count) hydro rows • Updated \(entry.updatedAt)")
                                .font(.caption2)
                                .foregroundStyle(.secondary)

                            HStack(spacing: 8) {
                                if !isActive {
                                    Button("Select") { store.switchVessel(entry.id) }
                                        .maritimeGlassButton(prominent: true)
                                }
                                Button("Edit") {
                                    if !isActive { store.switchVessel(entry.id) }
                                    store.vesselManagerPresented = false
                                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
                                        store.editVesselPresented = true
                                    }
                                }
                                .maritimeGlassButton()

                                Button("Export") {
                                    if let data = store.exportVesselJsonData(vesselId: entry.id) {
                                        let safe = v.name.replacingOccurrences(of: #"[^A-Za-z0-9_-]"#, with: "-", options: .regularExpression)
                                        if let url = TempFileWriter.writeTempFile(data: data, fileName: "\(safe.isEmpty ? "vessel" : safe)-vessel.json") {
                                            shareUrl = url
                                        }
                                    }
                                }
                                .maritimeGlassButton()

                                if store.fleet.count > 1 {
                                    Spacer()
                                    Button(role: .destructive) {
                                        store.pendingDeleteVesselId = entry.id
                                    } label: {
                                        Image(systemName: "trash")
                                    }
                                    .maritimeGlassButton()
                                }
                            }
                        }
                    }
                }
                .padding(12)
            }
            .background(Color(.systemGroupedBackground))
            .navigationTitle(s.vesselManagement)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button(s.saveClose) { store.vesselManagerPresented = false }
                }
            }
            .fileImporter(isPresented: $importJsonPresented, allowedContentTypes: [.json, .plainText, .data]) { result in
                if case .success(let url) = result {
                    let ok = url.startAccessingSecurityScopedResource()
                    defer { if ok { url.stopAccessingSecurityScopedResource() } }
                    if let data = try? Data(contentsOf: url) {
                        _ = store.importVesselOrFleetJsonData(data)
                    }
                }
            }
            .sheet(isPresented: $showNewVessel) {
                NewVesselSheet(onDismiss: { showNewVessel = false })
                    .environmentObject(store)
            }
            .sheet(isPresented: Binding(get: { shareUrl != nil }, set: { if !$0 { shareUrl = nil } })) {
                if let url = shareUrl {
                    ShareSheet(items: [url])
                }
            }
            .alert(
                "Delete Vessel?",
                isPresented: Binding(
                    get: { store.pendingDeleteVesselId != nil },
                    set: { if !$0 { store.pendingDeleteVesselId = nil } }
                )
            ) {
                Button(s.deleteLabel, role: .destructive) { store.confirmDeleteVessel() }
                Button(s.cancel, role: .cancel) { store.pendingDeleteVesselId = nil }
            } message: {
                let targetName = store.fleet.first(where: { $0.id == store.pendingDeleteVesselId })?.state.vessel.name ?? "this vessel"
                Text("Delete \"\(targetName)\" from Vessel Management? This cannot be undone.")
            }
        }
    }
}

// MARK: - Saved Surveys Archive Sheet

struct SavedSurveysView: View {
    @EnvironmentObject var store: MaritimeStore
    @State private var showSaveSurvey = false

    var body: some View {
        let s = store.strings
        NavigationStack {
            ScrollView {
                VStack(spacing: 12) {
                    Button("+ \(s.saveSurvey)") {
                        showSaveSurvey = true
                    }
                    .maritimeGlassButton(prominent: true)
                    .frame(maxWidth: .infinity)

                    if store.savedSurveys.isEmpty {
                        MaritimeCard {
                            Text("No saved draft surveys yet. Tap '\(s.saveSurvey)' to archive the current survey.")
                                .font(.footnote)
                                .foregroundStyle(.secondary)
                        }
                    } else {
                        ForEach(store.savedSurveys) { rec in
                            MaritimeCard(title: rec.name) {
                                HStack {
                                    Text("\(rec.vesselName) • \(rec.pol.isEmpty ? "—" : rec.pol) → \(rec.pod.isEmpty ? "—" : rec.pod)")
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                    Spacer()
                                    Text(rec.loadedCargoMt.map { "\(fmtComma($0, 2)) mt" } ?? "—")
                                        .font(.subheadline.bold().monospacedDigit())
                                        .foregroundStyle(Color.accentColor)
                                }
                                Text("Saved: \(rec.savedAt)")
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                                HStack(spacing: 8) {
                                    Button("Recall / Open") { store.recallSavedSurvey(id: rec.id) }
                                        .maritimeGlassButton(prominent: true)
                                    Spacer()
                                    Button(role: .destructive) { store.deleteSavedSurvey(id: rec.id) } label: {
                                        Image(systemName: "trash")
                                    }
                                    .maritimeGlassButton()
                                }
                            }
                        }
                    }
                }
                .padding(12)
            }
            .background(Color(.systemGroupedBackground))
            .navigationTitle(s.savedSurveys)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button(s.saveClose) { store.savedSurveysPresented = false }
                }
            }
            .sheet(isPresented: $showSaveSurvey) {
                SaveSurveySheet(onDismiss: { showSaveSurvey = false })
                    .environmentObject(store)
            }
        }
    }
}

// MARK: - Save Survey Sheet

struct SaveSurveySheet: View {
    @EnvironmentObject var store: MaritimeStore
    var onDismiss: (() -> Void)? = nil
    @State private var name: String = ""
    @State private var overwriteId: String? = nil

    var body: some View {
        let s = store.strings
        NavigationStack {
            Form {
                Section("Record Name") {
                    TextField("Survey Name", text: $name)
                }
                if !store.savedSurveys.isEmpty {
                    Section("Or Overwrite Existing") {
                        ForEach(store.savedSurveys.prefix(6)) { rec in
                            Button {
                                if overwriteId == rec.id {
                                    overwriteId = nil
                                } else {
                                    overwriteId = rec.id
                                    name = rec.name
                                }
                            } label: {
                                HStack {
                                    Image(systemName: overwriteId == rec.id ? "checkmark.circle.fill" : "circle")
                                        .foregroundStyle(Color.accentColor)
                                    Text(rec.name)
                                        .foregroundStyle(.primary)
                                }
                            }
                        }
                    }
                }
            }
            .navigationTitle(s.saveSurvey)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(s.cancel) {
                        store.saveSurveySheetPresented = false
                        onDismiss?()
                    }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(overwriteId != nil ? "Overwrite" : "Save") {
                        store.saveCurrentSurveyToArchive(name: name, overwriteId: overwriteId)
                        onDismiss?()
                    }
                }
            }
            .onAppear {
                let d = store.surveys.count > 2 ? store.surveys[2].date : ""
                name = "\(store.vessel.name) (\(d.isEmpty ? "Survey" : d))"
            }
        }
    }
}

// MARK: - New Blank Vessel Sheet

struct NewVesselSheet: View {
    @EnvironmentObject var store: MaritimeStore
    var onDismiss: (() -> Void)? = nil
    @State private var name: String = ""
    @State private var imo: String = ""
    @State private var flag: String = ""
    @State private var holdCount: Int = 5
    @State private var lbp: Double? = 190.0
    @State private var lightship: Double? = 10500.0
    @State private var maxFw: Double? = 300.0

    var body: some View {
        let s = store.strings
        NavigationStack {
            Form {
                Section(s.vesselParticulars) {
                    TextField("Vessel Name (e.g. MV Pacific Horizon)", text: $name)
                    TextField("IMO", text: $imo)
                    TextField("Flag", text: $flag)
                    Stepper("\(s.holdCountLabel): \(holdCount)", value: $holdCount, in: 2...12)
                }
                Section("Key Dimensions") {
                    OptDoubleField(title: "LBP (m)", value: $lbp, decimals: 2) {}
                    OptDoubleField(title: "Lightship (mt)", value: $lightship, decimals: 1) {}
                    OptDoubleField(title: "Max FW Tank (m³)", value: $maxFw, decimals: 0) {}
                }
                Section {
                    Button("Create & Edit Profile") {
                        onDismiss?()
                        store.createNewBlankVessel(
                            name: name, imo: imo, flag: flag, holdCount: holdCount,
                            lbp: lbp ?? 190, lightship: lightship ?? 10000, maxFwCap: maxFw, openEditor: true
                        )
                    }
                    .font(.headline)
                    Button("Create & Use Now") {
                        onDismiss?()
                        store.createNewBlankVessel(
                            name: name, imo: imo, flag: flag, holdCount: holdCount,
                            lbp: lbp ?? 190, lightship: lightship ?? 10000, maxFwCap: maxFw, openEditor: false
                        )
                    }
                }
            }
            .navigationTitle(s.newVessel)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(s.cancel) {
                        store.newVesselSheetPresented = false
                        onDismiss?()
                    }
                }
            }
        }
    }
}

// MARK: - Interactive Hydrostatic CSV Column Mapper Sheet

struct CsvMapperSheet: View {
    @EnvironmentObject var store: MaritimeStore
    let state: CsvMapperState

    var body: some View {
        let s = store.strings
        let map = state.mapping
        let headers = state.preview.headers
        let colIndices = Array(0..<max(headers.count, state.preview.colCount))

        NavigationStack {
            Form {
                if state.awaitingLcfConfirm {
                    let mode = state.analysis.mode
                    Section("Confirm LCF Coordinate System") {
                        AlertBannerView(text: state.analysis.note, isError: false)
                        Text("Valid rows detected: \(state.analysis.rawRows.count)")
                            .font(.footnote)
                    }
                    Section {
                        if mode != "ApNeedsLbp" {
                            Button(mode == "ApToMidship" ? "Convert to Midship (+Aft / −Fwd)" : "Flip Sign to +Aft / −Fwd") {
                                store.finalizeCsvImport(keepOriginal: false)
                            }
                            .font(.headline)
                        }
                        Button(mode == "FlippedToAftPos" ? "Keep Original Signs" : "Keep as AP (+Fwd from AP)") {
                            store.finalizeCsvImport(keepOriginal: true)
                        }
                        Button("Back to Column Mapper") {
                            store.updateCsvMapperConfig(hasHeader: state.hasHeader, mapping: map)
                        }
                    }
                } else {
                    Section("\(state.sourceLabel) • \(state.preview.lineCount) lines • \(state.preview.colCount) cols (\(state.preview.delimName))") {
                        Toggle("First row is header", isOn: Binding(
                            get: { state.hasHeader },
                            set: { store.updateCsvMapperConfig(hasHeader: $0, mapping: map) }
                        ))
                        colPicker("Draft (m)", selection: map.draftCol, indices: colIndices, headers: headers, allowNone: false) { c in
                            var m = map; m.draftCol = c; store.updateCsvMapperConfig(hasHeader: state.hasHeader, mapping: m)
                        }
                        colPicker("Displacement (mt)", selection: map.dispCol, indices: colIndices, headers: headers, allowNone: true) { c in
                            var m = map; m.dispCol = c; store.updateCsvMapperConfig(hasHeader: state.hasHeader, mapping: m)
                        }
                        colPicker("TPC (t/cm)", selection: map.tpcCol, indices: colIndices, headers: headers, allowNone: false) { c in
                            var m = map; m.tpcCol = c; store.updateCsvMapperConfig(hasHeader: state.hasHeader, mapping: m)
                        }
                        colPicker("MTC (t·m/cm)", selection: map.mtcCol, indices: colIndices, headers: headers, allowNone: false) { c in
                            var m = map; m.mtcCol = c; store.updateCsvMapperConfig(hasHeader: state.hasHeader, mapping: m)
                        }
                        colPicker("LCF (m)", selection: map.lcfCol, indices: colIndices, headers: headers, allowNone: false) { c in
                            var m = map; m.lcfCol = c; store.updateCsvMapperConfig(hasHeader: state.hasHeader, mapping: m)
                        }
                    }

                    Section("LCF & Row Detection") {
                        AlertBannerView(text: state.analysis.note, isError: state.analysis.rawRows.count < 2)
                        ScrollView(.horizontal, showsIndicators: true) {
                            VStack(alignment: .leading, spacing: 3) {
                                ForEach(Array(state.preview.previewRows.prefix(4).enumerated()), id: \.offset) { _, row in
                                    Text(row.joined(separator: " | "))
                                        .font(.caption2.monospacedDigit())
                                        .foregroundStyle(.secondary)
                                }
                            }
                        }
                    }
                }
            }
            .navigationTitle("CSV Column Mapper")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(s.cancel) { store.csvMapper = nil }
                }
                if !state.awaitingLcfConfirm {
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Import (\(state.analysis.rawRows.count))") {
                            store.proceedCsvMapperImport()
                        }
                        .disabled(state.analysis.rawRows.count < 2)
                    }
                }
            }
        }
    }

    @ViewBuilder
    private func colPicker(_ label: String, selection: Int, indices: [Int], headers: [String], allowNone: Bool, onChange: @escaping (Int) -> Void) -> some View {
        Picker(label, selection: Binding(get: { selection }, set: { onChange($0) })) {
            if allowNone {
                Text("(None)").tag(-1)
            }
            ForEach(indices, id: \.self) { i in
                let h = i < headers.count ? headers[i] : "Col \(i + 1)"
                Text("#\(i + 1) \(h)").tag(i)
            }
        }
    }
}
