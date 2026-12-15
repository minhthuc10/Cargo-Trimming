import SwiftUI
import UniformTypeIdentifiers

struct TrimmingTableView: View {
    @EnvironmentObject var store: MaritimeStore

    var body: some View {
        let s = store.strings
        ScrollView {
            VStack(spacing: 12) {
                MaritimeCard(title: "\(s.trimmingTable) (per \(fmt(store.trimmingTable?.unitW ?? 100, 0)) MT)") {
                    if let tt = store.trimmingTable, !tt.rows.isEmpty {
                        Text("\(store.vessel.name) • LBP \(fmt(tt.lbp, 1)) m • \(fmt(tt.minDraft, 2))–\(fmt(tt.maxDraft, 2)) m")
                            .font(.caption)
                            .foregroundColor(.secondary)

                        ScrollView(.horizontal) {
                            VStack(alignment: .leading, spacing: 0) {
                                HStack(spacing: 8) {
                                    Text("Draft").bold().frame(width: 56, alignment: .leading)
                                    Text("TPC").bold().frame(width: 48, alignment: .trailing)
                                    Text("MTC").bold().frame(width: 56, alignment: .trailing)
                                    Text("LCF").bold().frame(width: 52, alignment: .trailing)
                                    ForEach(store.vessel.holds) { h in
                                        Text("\(h.name) ΔA/ΔF").bold().frame(width: 96, alignment: .trailing)
                                    }
                                }
                                .font(.caption2)
                                .padding(6)
                                .background(Color.accentColor.opacity(0.15))

                                ForEach(tt.rows) { row in
                                    HStack(spacing: 8) {
                                        Text("\(fmt(row.draft, 2))m").bold().frame(width: 56, alignment: .leading)
                                        Text(fmt(row.tpc, 1)).frame(width: 48, alignment: .trailing)
                                        Text(fmt(row.mtc, 0)).frame(width: 56, alignment: .trailing)
                                        Text(fmtSigned(row.lcf, 2)).frame(width: 52, alignment: .trailing)
                                        ForEach(row.holds.indices, id: \.self) { hi in
                                            let hd = row.holds[hi]
                                            Text("\(fmtSigned(hd.dA, 3))/\(fmtSigned(hd.dF, 3))")
                                                .frame(width: 96, alignment: .trailing)
                                        }
                                    }
                                    .font(.caption2.monospacedDigit())
                                    .padding(6)
                                    Divider()
                                }
                            }
                        }
                    } else {
                        AlertBox(message: "No hydrostatic data available. Import CSV or edit vessel particulars.", isError: true)
                    }
                }
            }
            .padding(12)
        }
        .background(Color(.systemGroupedBackground))
    }
}

struct EditVesselView: View {
    @EnvironmentObject var store: MaritimeStore
    @Environment(\.dismiss) private var dismiss
    @State private var showCsvImporter = false
    @State private var showJsonImporter = false
    @State private var shareItem: ShareFileItem? = nil

    var body: some View {
        let s = store.strings
        NavigationView {
            ScrollView {
                VStack(spacing: 12) {
                    MaritimeCard(title: s.vesselPresets) {
                        HStack(spacing: 8) {
                            Button("5H") { store.loadPreset(holdCount: 5) }.buttonStyle(.bordered)
                            Button("7H") { store.loadPreset(holdCount: 7) }.buttonStyle(.bordered)
                            Button("9H") { store.loadPreset(holdCount: 9) }.buttonStyle(.bordered)
                            Button(s.loadDemo) {
                                store.loadMeridianDemo()
                                dismiss()
                            }
                            .buttonStyle(.borderedProminent)
                            .font(.caption.bold())
                        }
                        HStack(spacing: 8) {
                            Button(s.importCsv) { showCsvImporter = true }.buttonStyle(.bordered)
                            Button(s.exportJson) {
                                if let data = store.exportVesselJsonData() {
                                    let safe = store.vessel.name.replacingOccurrences(of: " ", with: "_")
                                    shareItem = writeTempShareFile(data: data, fileName: "\(safe)-backup.json")
                                }
                            }.buttonStyle(.bordered)
                            Button(s.importJson) { showJsonImporter = true }.buttonStyle(.bordered)
                        }
                        .font(.caption)
                    }

                    MaritimeCard(title: "Particulars") {
                        TextField("Vessel Name", text: Binding(
                            get: { store.vessel.name },
                            set: { store.vessel.name = $0; store.recomputeAll() }
                        ))
                        .textFieldStyle(.roundedBorder)

                        HStack(spacing: 8) {
                            TextField("IMO", text: Binding(
                                get: { store.vessel.imo },
                                set: { store.vessel.imo = $0; store.recomputeAll() }
                            )).textFieldStyle(.roundedBorder)
                            TextField("POL", text: Binding(
                                get: { store.vessel.pol },
                                set: { store.vessel.pol = $0; store.recomputeAll() }
                            )).textFieldStyle(.roundedBorder)
                            TextField("POD", text: Binding(
                                get: { store.vessel.pod },
                                set: { store.vessel.pod = $0; store.recomputeAll() }
                            )).textFieldStyle(.roundedBorder)
                        }
                        .font(.footnote)

                        HStack(spacing: 8) {
                            DoubleField(title: "LBP (m)", value: $store.vessel.lbp) { store.recomputeAll() }
                            DoubleField(title: "Lightship", value: $store.vessel.lightship) { store.recomputeAll() }
                            DoubleField(title: "Constant", value: $store.vessel.constant) { store.recomputeAll() }
                        }
                        HStack(spacing: 8) {
                            OptDoubleField(title: "Target B/L", value: $store.vessel.targetCargo) { store.recomputeAll() }
                            DoubleField(title: "Keel (m)", value: $store.vessel.keelThickness) { store.recomputeAll() }
                            OptDoubleField(title: "Max FW", value: $store.vessel.maxFwCap) { store.recomputeAll() }
                        }
                    }

                    MaritimeCard(title: "Draft Marks (Set A)") {
                        HStack(spacing: 8) {
                            OptDoubleField(title: "FWD A", value: $store.vessel.marks.fwdA) { store.recomputeAll() }
                            OptDoubleField(title: "MID A", value: $store.vessel.marks.midA) { store.recomputeAll() }
                            OptDoubleField(title: "AFT A", value: $store.vessel.marks.aftA) { store.recomputeAll() }
                        }
                    }

                    MaritimeCard {
                        HStack {
                            Text("Holds (\(store.vessel.holds.count))").font(.subheadline.bold()).foregroundColor(.accentColor)
                            Spacer()
                            Stepper("", value: Binding(
                                get: { store.vessel.holds.count },
                                set: { store.loadPreset(holdCount: $0) }
                            ), in: 2...12)
                            .labelsHidden()
                        }
                        ForEach(store.vessel.holds.indices, id: \.self) { idx in
                            HStack(spacing: 8) {
                                Text(store.vessel.holds[idx].name).font(.caption.bold()).frame(width: 40, alignment: .leading)
                                DoubleField(title: "LCG (m)", value: $store.vessel.holds[idx].lcg) { store.recomputeAll() }
                                DoubleField(title: "Cap (m³)", value: $store.vessel.holds[idx].capM3) { store.recomputeAll() }
                            }
                        }
                    }
                }
                .padding(12)
            }
            .background(Color(.systemGroupedBackground))
            .navigationTitle(s.editVessel)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button(s.done) { dismiss() }
                }
            }
            .fileImporter(isPresented: $showCsvImporter, allowedContentTypes: [.commaSeparatedText, .plainText, .data]) { result in
                if case .success(let url) = result {
                    let accessed = url.startAccessingSecurityScopedResource()
                    defer { if accessed { url.stopAccessingSecurityScopedResource() } }
                    if let text = try? String(contentsOf: url, encoding: .utf8) {
                        _ = store.importCsvText(text)
                    }
                }
            }
            .fileImporter(isPresented: $showJsonImporter, allowedContentTypes: [.json, .plainText, .data]) { result in
                if case .success(let url) = result {
                    let accessed = url.startAccessingSecurityScopedResource()
                    defer { if accessed { url.stopAccessingSecurityScopedResource() } }
                    if let data = try? Data(contentsOf: url) {
                        _ = store.importVesselJsonData(data)
                    }
                }
            }
            .sheet(item: $shareItem) { item in
                ActivityShareSheet(activityItems: [item.url])
            }
        }
    }
}
