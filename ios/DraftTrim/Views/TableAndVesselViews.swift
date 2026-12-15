import SwiftUI
import UIKit
import UniformTypeIdentifiers

// MARK: - Even-Keel Trimming Table + Live QM Draft Lookup

struct TrimmingTableView: View {
    @EnvironmentObject var store: MaritimeStore

    var body: some View {
        let s = store.strings
        let tt = store.trimmingTable
        let isCm = store.tableDimUnit == "cm"
        let factor = isCm ? 100.0 : 1.0
        let dec = isCm ? 1 : 3
        let unitSuffix = isCm ? "cm" : "m"
        let surveyQm = store.surveyResult.stageAt(store.activeSurveyStage).geom?.quarterMean

        ScrollView {
            VStack(spacing: 12) {
                // Controls: Unit Weight, m/cm toggle, Edit Vessel link
                MaritimeCard(title: "\(s.trimmingTableTitle) (per \(fmt(store.vessel.tableUnitMt, 0)) MT)") {
                    HStack(spacing: 8) {
                        DoubleField(title: "Unit Weight (MT)", value: $store.vessel.tableUnitMt, decimals: 0) { store.recomputeAll() }
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Unit").font(.caption2).foregroundStyle(.secondary)
                            Picker("", selection: $store.tableDimUnit) {
                                Text("m").tag("m")
                                Text("cm").tag("cm")
                            }
                            .pickerStyle(.segmented)
                            .onChange(of: store.tableDimUnit) { _ in store.recomputeAll() }
                        }
                    }
                    HStack {
                        if let tt {
                            Text("LBP \(fmt(tt.lbp, 1))m • \(fmt(tt.minDraft, 2))–\(fmt(tt.maxDraft, 2))m • \(tt.rows.count) rows")
                                .font(.caption2)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                        Button("\(s.editVessel) →") { store.editVesselPresented = true }
                            .font(.caption2.bold())
                            .maritimeGlassButton()
                    }
                }

                // Live QM Draft Lookup (Liquid Glass card on iOS 26/27!)
                MaritimeCard(title: s.liveQmLookup, glass: true) {
                    HStack(spacing: 8) {
                        OptDoubleField(title: "Target Draft / QM (m)", value: $store.tableLookupDraft, decimals: 3) {
                            store.recomputeAll(persist: false)
                        }
                        if let qm = surveyQm, qm.isFinite {
                            Button("↓ QM \(fmt(qm, 2))") {
                                store.tableLookupDraft = qm
                                store.recomputeAll(persist: false)
                            }
                            .font(.caption2.bold())
                            .maritimeGlassButton()
                            .padding(.top, 14)
                        }
                        if store.tableLookupDraft != nil {
                            Button("✕") {
                                store.tableLookupDraft = nil
                                store.recomputeAll(persist: false)
                            }
                            .font(.caption2.bold())
                            .maritimeGlassButton()
                            .padding(.top, 14)
                        }
                    }

                    if let lr = store.tableLookupResult {
                        if lr.clamped {
                            AlertBannerView(text: "Draft clamped to hydrostatic table bounds", isError: false)
                        }
                        HStack {
                            lookupStat("Disp", lr.disp.map { fmtComma($0, 0) } ?? "—")
                            Spacer()
                            lookupStat("TPC", fmt(lr.tpc, 2))
                            Spacer()
                            lookupStat("MTC", fmt(lr.mtc, 1))
                            Spacer()
                            lookupStat("LCF", fmtSigned(lr.lcf, 2))
                        }
                        .padding(8)
                        .background(Color.accentColor.opacity(0.12), in: RoundedRectangle(cornerRadius: 10))

                        ScrollView(.horizontal, showsIndicators: true) {
                            VStack(alignment: .leading, spacing: 0) {
                                HStack(spacing: 8) {
                                    tCell("Hold", 52, true)
                                    tCell("ΔdA (\(unitSuffix))", 72, true)
                                    tCell("ΔdF (\(unitSuffix))", 72, true)
                                    tCell("ΔTrim (\(unitSuffix))", 82, true)
                                }
                                .padding(.vertical, 5)
                                .padding(.horizontal, 6)
                                .background(Color(.tertiarySystemGroupedBackground))

                                ForEach(Array(lr.holds.enumerated()), id: \.offset) { idx, hd in
                                    let hName = store.vessel.holds.indices.contains(idx) ? store.vessel.holds[idx].name : "CH\(idx + 1)"
                                    HStack(spacing: 8) {
                                        tCell(hName, 52, true)
                                        tCell(fmtSigned(hd.dA * factor, dec), 72)
                                        tCell(fmtSigned(hd.dF * factor, dec), 72)
                                        tCell(fmtSigned(hd.dTrim * factor, dec), 82, true)
                                    }
                                    .padding(.vertical, 4)
                                    .padding(.horizontal, 6)
                                    Divider()
                                }
                            }
                        }
                    } else {
                        Text("Enter any QM draft to interpolate TPC, MTC, LCF and per-\(fmt(store.vessel.tableUnitMt, 0))MT draft changes.")
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }
                }

                // Full Even-Keel Table
                MaritimeCard(title: "Trimming Table (\(unitSuffix) per \(fmt(tt?.unitW ?? store.vessel.tableUnitMt, 0)) MT)") {
                    if let tt, !tt.rows.isEmpty {
                        ScrollView(.horizontal, showsIndicators: true) {
                            VStack(alignment: .leading, spacing: 0) {
                                HStack(spacing: 8) {
                                    tCell(s.draftCol, 56, true)
                                    tCell(s.dispCol, 68, true)
                                    tCell("TPC", 50, true)
                                    tCell("MTC", 56, true)
                                    tCell("LCF", 52, true)
                                    ForEach(store.vessel.holds) { h in
                                        tCell("\(h.name) ΔA/ΔF", 104, true)
                                    }
                                }
                                .padding(.vertical, 7)
                                .padding(.horizontal, 6)
                                .background(Color.accentColor.opacity(0.14))

                                ForEach(Array(tt.rows.enumerated()), id: \.offset) { idx, row in
                                    HStack(spacing: 8) {
                                        tCell("\(fmt(row.draft, 2))m", 56, true)
                                        tCell(row.disp.map { fmtComma($0, 0) } ?? "—", 68)
                                        tCell(fmt(row.tpc, 1), 50)
                                        tCell(fmt(row.mtc, 0), 56)
                                        tCell(fmtSigned(row.lcf, 2), 52)
                                        ForEach(Array(row.holds.enumerated()), id: \.offset) { _, hd in
                                            tCell("\(fmtSigned(hd.dA * factor, dec)) / \(fmtSigned(hd.dF * factor, dec))", 104)
                                        }
                                    }
                                    .padding(.vertical, 5)
                                    .padding(.horizontal, 6)
                                    .background(idx % 2 == 1 ? Color(.tertiarySystemGroupedBackground) : Color.clear)
                                    Divider()
                                }
                            }
                        }
                    } else {
                        AlertBannerView(text: "No hydrostatic data available. Import CSV or edit vessel particulars.", isError: true)
                    }
                }
            }
            .padding(12)
        }
        .background(Color(.systemGroupedBackground))
    }

    private func lookupStat(_ label: String, _ value: String) -> some View {
        VStack(spacing: 2) {
            Text(label).font(.caption2).foregroundStyle(.secondary)
            Text(value).font(.caption.bold().monospacedDigit()).foregroundStyle(Color.accentColor)
        }
    }

    private func tCell(_ text: String, _ width: CGFloat, _ bold: Bool = false) -> some View {
        Text(text)
            .font(.caption2.monospacedDigit())
            .fontWeight(bold ? .bold : .regular)
            .frame(width: width, alignment: .leading)
    }
}

// MARK: - Edit Vessel Profile + Full Hydrostatic Table CRUD & CSV Paste/Import

struct EditVesselView: View {
    @EnvironmentObject var store: MaritimeStore
    @State private var csvImporterPresented = false
    @State private var jsonImporterPresented = false
    @State private var shareUrl: URL? = nil
    @State private var showSetB = false
    @State private var showPasteCsv = false
    @State private var pasteCsvText = ""
    @State private var showAddRow = false
    @State private var hydroFilter = ""
    @State private var newDraft: Double? = nil
    @State private var newDisp: Double? = nil
    @State private var newTpc: Double? = nil
    @State private var newMtc: Double? = nil
    @State private var newLcf: Double? = 0
    @State private var editingRowIdx: Int? = nil
    @State private var showNewVessel = false

    var body: some View {
        let s = store.strings
        NavigationStack {
            ScrollView {
                VStack(spacing: 12) {
                    // Fleet & Presets
                    MaritimeCard(title: s.vesselManagement) {
                        HStack(spacing: 8) {
                            Button("\(s.vesselManagement) (\(store.fleet.count)) →") {
                                store.editVesselPresented = false
                                DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
                                    store.vesselManagerPresented = true
                                }
                            }
                            .font(.caption.bold())
                            .maritimeGlassButton(prominent: true)
                            .frame(maxWidth: .infinity)

                            Button(s.newVessel) {
                                showNewVessel = true
                            }
                            .font(.caption.bold())
                            .maritimeGlassButton()
                            .frame(maxWidth: .infinity)
                        }
                        HStack(spacing: 6) {
                            Button("5H Supra") { store.loadPreset(holdCount: 5) }.font(.caption2.bold()).maritimeGlassButton().frame(maxWidth: .infinity)
                            Button("7H Pana") { store.loadPreset(holdCount: 7) }.font(.caption2.bold()).maritimeGlassButton().frame(maxWidth: .infinity)
                            Button("9H Cape") { store.loadPreset(holdCount: 9) }.font(.caption2.bold()).maritimeGlassButton().frame(maxWidth: .infinity)
                        }
                        HStack(spacing: 8) {
                            Button(s.loadMeridianDemo) { store.loadMeridianDemo() }.font(.caption.bold()).maritimeGlassButton().frame(maxWidth: .infinity)
                            Button(s.importJson) { jsonImporterPresented = true }.font(.caption.bold()).maritimeGlassButton().frame(maxWidth: .infinity)
                        }
                        Button(s.exportJson) {
                            if let data = store.exportVesselJsonData() {
                                let safe = store.vessel.name.replacingOccurrences(of: #"[^A-Za-z0-9_-]"#, with: "-", options: .regularExpression)
                                if let url = TempFileWriter.writeTempFile(data: data, fileName: "\(safe.isEmpty ? "vessel" : safe)-vessel.json") {
                                    shareUrl = url
                                }
                            }
                        }
                        .font(.caption.bold())
                        .maritimeGlassButton()
                        .frame(maxWidth: .infinity)
                    }

                    // Vessel Particulars
                    MaritimeCard(title: s.vesselParticulars) {
                        TextField("Vessel Name", text: $store.vessel.name)
                            .textFieldStyle(.roundedBorder)
                            .onChange(of: store.vessel.name) { _ in store.recomputeAll() }
                        HStack(spacing: 8) {
                            TextField("IMO", text: $store.vessel.imo)
                                .textFieldStyle(.roundedBorder)
                                .onChange(of: store.vessel.imo) { _ in store.recomputeAll() }
                            TextField("Flag", text: $store.vessel.flag)
                                .textFieldStyle(.roundedBorder)
                                .onChange(of: store.vessel.flag) { _ in store.recomputeAll() }
                        }
                        HStack(spacing: 8) {
                            TextField("POL", text: $store.vessel.pol)
                                .textFieldStyle(.roundedBorder)
                                .onChange(of: store.vessel.pol) { _ in store.recomputeAll() }
                            TextField("POD", text: $store.vessel.pod)
                                .textFieldStyle(.roundedBorder)
                                .onChange(of: store.vessel.pod) { _ in store.recomputeAll() }
                        }
                        TextField("Cargo Description", text: $store.vessel.cargoDesc)
                            .textFieldStyle(.roundedBorder)
                            .onChange(of: store.vessel.cargoDesc) { _ in store.recomputeAll() }

                        HStack(spacing: 8) {
                            DoubleField(title: "LBP (m)", value: $store.vessel.lbp, decimals: 2) { store.recomputeAll() }
                            DoubleField(title: "Lightship", value: $store.vessel.lightship, decimals: 1) { store.recomputeAll() }
                            DoubleField(title: "Constant", value: $store.vessel.constant, decimals: 1) { store.recomputeAll() }
                        }
                        HStack(spacing: 8) {
                            DoubleField(title: "Ref Dens", value: $store.vessel.refDens, decimals: 4) { store.recomputeAll() }
                            DoubleField(title: "Keel (m)", value: $store.vessel.keelThickness, decimals: 3) { store.recomputeAll() }
                            OptDoubleField(title: "Target B/L", value: $store.vessel.targetCargo, decimals: 1) { store.recomputeAll() }
                        }
                        HStack(spacing: 8) {
                            OptDoubleField(title: "Max FW (m³)", value: $store.vessel.maxFwCap, decimals: 0) { store.recomputeAll() }
                            OptDoubleField(title: "FWA (mm)", value: $store.vessel.fwaMm, decimals: 0) { store.recomputeAll() }
                            DoubleField(title: "Tbl Unit MT", value: $store.vessel.tableUnitMt, decimals: 0) { store.recomputeAll() }
                        }
                        Text("Loadline Marks (m)").font(.caption2.bold()).foregroundStyle(.secondary)
                        HStack(spacing: 8) {
                            OptDoubleField(title: "Summer", value: $store.vessel.llSummer, decimals: 3) { store.recomputeAll() }
                            OptDoubleField(title: "Tropical", value: $store.vessel.llTropical, decimals: 3) { store.recomputeAll() }
                            OptDoubleField(title: "Winter", value: $store.vessel.llWinter, decimals: 3) { store.recomputeAll() }
                        }
                    }

                    // Draft Mark Offsets (Set A + Collapsible Set B & LBM)
                    MaritimeCard(title: s.draftMarkOffsets) {
                        HStack(spacing: 8) {
                            OptDoubleField(title: "FWD A", value: $store.vessel.marks.fwdA, decimals: 2) { store.recomputeAll() }
                            OptDoubleField(title: "MID A", value: $store.vessel.marks.midA, decimals: 2) { store.recomputeAll() }
                            OptDoubleField(title: "AFT A", value: $store.vessel.marks.aftA, decimals: 2) { store.recomputeAll() }
                        }
                        DisclosureGroup(s.markSetBAndLbm, isExpanded: $showSetB) {
                            VStack(spacing: 6) {
                                HStack(spacing: 8) {
                                    OptDoubleField(title: "FWD B", value: $store.vessel.marks.fwdB, decimals: 2) { store.recomputeAll() }
                                    OptDoubleField(title: "MID B", value: $store.vessel.marks.midB, decimals: 2) { store.recomputeAll() }
                                    OptDoubleField(title: "AFT B", value: $store.vessel.marks.aftB, decimals: 2) { store.recomputeAll() }
                                }
                                HStack(spacing: 8) {
                                    OptDoubleField(title: "LBM A Override", value: $store.vessel.marks.lbmA, decimals: 2) { store.recomputeAll() }
                                    OptDoubleField(title: "LBM B Override", value: $store.vessel.marks.lbmB, decimals: 2) { store.recomputeAll() }
                                }
                            }
                            .padding(.top, 4)
                        }
                        .font(.caption.bold())
                    }

                    // Cargo Holds (Stepper preserves LCG/Cap + Auto-Space LCG)
                    MaritimeCard(title: "\(s.holdParticulars) (\(store.vessel.holds.count))") {
                        Stepper(
                            "\(s.holdCountLabel): \(store.vessel.holds.count)",
                            value: Binding(
                                get: { store.vessel.holds.count },
                                set: { store.resizeVesselHolds($0) }
                            ),
                            in: 2...12
                        )
                        .font(.caption.bold())

                        HStack(spacing: 8) {
                            Button(s.autoSpaceLcg) { store.autoSpaceHoldLcgs() }.font(.caption.bold()).maritimeGlassButton(prominent: true).frame(maxWidth: .infinity)
                            Button("\(s.loadDefaultPreset) (\(store.vessel.holds.count)H)") { store.loadPreset(holdCount: store.vessel.holds.count) }
                                .font(.caption.bold())
                                .maritimeGlassButton()
                                .frame(maxWidth: .infinity)
                        }

                        ForEach(store.vessel.holds.indices, id: \.self) { idx in
                            HStack(spacing: 8) {
                                Text(store.vessel.holds[idx].name).font(.caption.bold()).frame(width: 38, alignment: .leading)
                                DoubleField(title: "LCG (m)", value: $store.vessel.holds[idx].lcg, decimals: 2) { store.recomputeAll() }
                                DoubleField(title: "Cap (m³)", value: $store.vessel.holds[idx].capM3, decimals: 0) { store.recomputeAll() }
                            }
                        }
                    }

                    // Hydrostatic Table Manager
                    MaritimeCard(title: "\(s.hydroTableRows) (\(store.vessel.hydrostatics.count))") {
                        Picker("LCF Datum", selection: $store.vessel.lcfKeepAp) {
                            Text("Midship (+Aft/−Fwd)").tag(false)
                            Text("From AP (+Fwd)").tag(true)
                        }
                        .pickerStyle(.segmented)
                        .onChange(of: store.vessel.lcfKeepAp) { _ in store.recomputeAll() }

                        HStack(spacing: 6) {
                            Button(s.importCsv) { csvImporterPresented = true }.font(.caption2.bold()).maritimeGlassButton(prominent: true).frame(maxWidth: .infinity)
                            Button(s.pasteCsv) { showPasteCsv.toggle() }.font(.caption2.bold()).maritimeGlassButton().frame(maxWidth: .infinity)
                            Button(s.copyCsv) {
                                UIPasteboard.general.string = store.exportHydroCsvText()
                                store.showToast("Hydrostatic CSV copied")
                            }.font(.caption2.bold()).maritimeGlassButton().frame(maxWidth: .infinity)
                        }

                        if showPasteCsv {
                            TextEditor(text: $pasteCsvText)
                                .font(.caption2.monospaced())
                                .frame(height: 110)
                                .overlay(RoundedRectangle(cornerRadius: 8).stroke(Color.secondary.opacity(0.3)))
                            HStack(spacing: 8) {
                                Button(s.sampleCsv) { pasteCsvText = MaritimeEngine.sample1DHydroCsv }
                                    .font(.caption.bold()).maritimeGlassButton().frame(maxWidth: .infinity)
                                Button("Map Columns & Import") {
                                    if !pasteCsvText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                                        store.openCsvMapper(rawText: pasteCsvText, sourceLabel: "Pasted CSV")
                                        showPasteCsv = false
                                    }
                                }
                                .font(.caption.bold())
                                .maritimeGlassButton(prominent: true)
                                .frame(maxWidth: .infinity)
                            }
                        }

                        DisclosureGroup("+ Add Hydrostatic Row", isExpanded: $showAddRow) {
                            VStack(spacing: 6) {
                                HStack(spacing: 8) {
                                    OptDoubleField(title: "Draft (m)", value: $newDraft, decimals: 2) {}
                                    OptDoubleField(title: "Disp (mt)", value: $newDisp, decimals: 1) {}
                                }
                                HStack(spacing: 8) {
                                    OptDoubleField(title: "TPC", value: $newTpc, decimals: 2) {}
                                    OptDoubleField(title: "MTC", value: $newMtc, decimals: 1) {}
                                    OptDoubleField(title: "LCF (m)", value: $newLcf, decimals: 2) {}
                                }
                                Button("Add Row") {
                                    if let d = newDraft, let t = newTpc, let m = newMtc {
                                        store.addHydroRow(HydroRow(draft: d, disp: newDisp, tpc: t, mtc: m, lcf: newLcf ?? 0))
                                        newDraft = nil; newDisp = nil; newTpc = nil; newMtc = nil; newLcf = 0
                                        showAddRow = false
                                    }
                                }
                                .maritimeGlassButton(prominent: true)
                                .disabled(newDraft == nil || newTpc == nil || newMtc == nil)
                            }
                            .padding(.top, 4)
                        }
                        .font(.caption.bold())

                        if !store.vessel.hydrostatics.isEmpty {
                            TextField("Filter by draft (e.g. 12)", text: $hydroFilter)
                                .textFieldStyle(.roundedBorder)
                                .font(.caption)

                            let filtered = store.vessel.hydrostatics.enumerated().filter { _, r in
                                hydroFilter.trimmingCharacters(in: .whitespaces).isEmpty ||
                                fmt(r.draft, 2).contains(hydroFilter.trimmingCharacters(in: .whitespaces))
                            }
                            ForEach(Array(filtered.prefix(30)), id: \.offset) { origIdx, r in
                                HStack(spacing: 6) {
                                    Text("D \(fmt(r.draft, 2)) • Disp \(r.disp.map { fmtComma($0, 0) } ?? "—") • TPC \(fmt(r.tpc, 1)) • MTC \(fmt(r.mtc, 0)) • LCF \(fmtSigned(r.lcf, 2))")
                                        .font(.caption2.monospacedDigit())
                                        .frame(maxWidth: .infinity, alignment: .leading)
                                    Button("Edit") { editingRowIdx = origIdx }
                                        .font(.caption2.bold())
                                    Button(role: .destructive) { store.deleteHydroRow(at: origIdx) } label: {
                                        Image(systemName: "xmark.circle.fill").font(.caption)
                                    }
                                }
                                Divider()
                            }
                            if filtered.count > 30 {
                                Text("Showing 30 of \(filtered.count) rows — filter by draft above.")
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                            }
                        } else {
                            AlertBannerView(text: "No hydrostatic rows yet. Import CSV, Paste CSV, or add rows manually.", isError: false)
                        }
                    }
                }
                .padding(12)
            }
            .background(Color(.systemGroupedBackground))
            .navigationTitle(s.editVessel)
            .navigationBarTitleDisplayMode(.inline)
            .scrollDismissesKeyboard(.interactively)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button(s.saveClose) { store.editVesselPresented = false }
                }
            }
            .fileImporter(isPresented: $csvImporterPresented, allowedContentTypes: [.commaSeparatedText, .plainText, .data]) { result in
                if case .success(let url) = result {
                    let ok = url.startAccessingSecurityScopedResource()
                    defer { if ok { url.stopAccessingSecurityScopedResource() } }
                    if let text = try? String(contentsOf: url, encoding: .utf8) {
                        store.openCsvMapper(rawText: text, sourceLabel: url.lastPathComponent)
                    }
                }
            }
            .fileImporter(isPresented: $jsonImporterPresented, allowedContentTypes: [.json, .plainText, .data]) { result in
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
            .sheet(item: $store.csvMapper) { mapperState in
                CsvMapperSheet(state: mapperState)
                    .environmentObject(store)
            }
            .sheet(isPresented: Binding(get: { shareUrl != nil }, set: { if !$0 { shareUrl = nil } })) {
                if let url = shareUrl { ShareSheet(items: [url]) }
            }
            .sheet(isPresented: Binding(get: { editingRowIdx != nil }, set: { if !$0 { editingRowIdx = nil } })) {
                if let idx = editingRowIdx, store.vessel.hydrostatics.indices.contains(idx) {
                    EditHydroRowSheet(initial: store.vessel.hydrostatics[idx]) { updated in
                        store.updateHydroRow(at: idx, row: updated)
                        editingRowIdx = nil
                    } onCancel: {
                        editingRowIdx = nil
                    }
                }
            }
        }
    }
}

private struct EditHydroRowSheet: View {
    let initial: HydroRow
    let onSave: (HydroRow) -> Void
    let onCancel: () -> Void

    @State private var draft: Double?
    @State private var disp: Double?
    @State private var tpc: Double?
    @State private var mtc: Double?
    @State private var lcf: Double?

    init(initial: HydroRow, onSave: @escaping (HydroRow) -> Void, onCancel: @escaping () -> Void) {
        self.initial = initial
        self.onSave = onSave
        self.onCancel = onCancel
        _draft = State(initialValue: initial.draft)
        _disp = State(initialValue: initial.disp)
        _tpc = State(initialValue: initial.tpc)
        _mtc = State(initialValue: initial.mtc)
        _lcf = State(initialValue: initial.lcf)
    }

    var body: some View {
        NavigationStack {
            Form {
                OptDoubleField(title: "Draft (m)", value: $draft, decimals: 2) {}
                OptDoubleField(title: "Displacement (mt)", value: $disp, decimals: 1) {}
                OptDoubleField(title: "TPC (t/cm)", value: $tpc, decimals: 2) {}
                OptDoubleField(title: "MTC (t·m/cm)", value: $mtc, decimals: 1) {}
                OptDoubleField(title: "LCF (m)", value: $lcf, decimals: 2) {}
            }
            .navigationTitle("Edit Hydrostatic Row")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel", action: onCancel) }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        guard let d = draft, let t = tpc, let m = mtc else { return }
                        onSave(HydroRow(draft: d, disp: disp, tpc: t, mtc: m, lcf: lcf ?? 0))
                    }
                    .disabled(draft == nil || tpc == nil || mtc == nil)
                }
            }
        }
    }
}
