import SwiftUI
import UIKit

struct ReportView: View {
    @EnvironmentObject var store: MaritimeStore
    @State private var showVoyageEditor = false
    @State private var sharePdfUrl: URL? = nil

    private var modeBinding: Binding<String> {
        Binding(
            get: {
                if store.reportIsCompare && store.comparePair == "0-2" { return "cmp_fin" }
                if store.reportIsCompare && store.comparePair == "0-1" { return "cmp_int" }
                return "single"
            },
            set: { key in
                switch key {
                case "cmp_fin":
                    store.comparePair = "0-2"
                    store.reportIsCompare = true
                case "cmp_int":
                    store.comparePair = "0-1"
                    store.reportIsCompare = true
                default:
                    store.reportIsCompare = false
                    store.reportSingleStageIdx = store.activeSurveyStage
                }
                store.recomputeAll()
            }
        )
    }

    var body: some View {
        let s = store.strings
        let rpt = store.reportModel
        let dateStageIdx = store.reportIsCompare ? (store.comparePair == "0-1" ? 1 : 2) : max(0, min(2, store.reportSingleStageIdx))

        ScrollView {
            VStack(spacing: 12) {
                Picker("Report Mode", selection: modeBinding) {
                    Text(s.compareInitFinal).tag("cmp_fin")
                    Text(s.compareInitInter).tag("cmp_int")
                    Text(s.singleStage).tag("single")
                }
                .pickerStyle(.segmented)

                if !store.reportIsCompare {
                    Picker("Stage", selection: $store.reportSingleStageIdx) {
                        Text(s.stageInitial).tag(0)
                        Text(s.stageIntermediate).tag(1)
                        Text(s.stageFinal).tag(2)
                    }
                    .pickerStyle(.segmented)
                    .onChange(of: store.reportSingleStageIdx) { _ in store.recomputeAll() }
                }

                // Export, Print A4 (AirPrint), and Copy Actions (Liquid Glass buttons!)
                HStack(spacing: 8) {
                    Button(s.copyTextReport) {
                        UIPasteboard.general.string = store.plainTextReport()
                        store.showToast("Report copied")
                    }
                    .font(.caption.bold())
                    .maritimeGlassButton()
                    .frame(maxWidth: .infinity)

                    Button(s.printA4) {
                        if let data = store.pdfReportData() {
                            let safe = store.vessel.name.replacingOccurrences(of: #"[^A-Za-z0-9_-]"#, with: "_", options: .regularExpression)
                            AirPrintHelper.printPdf(data: data, jobName: "\(safe.isEmpty ? "Draft-Survey" : safe)-Report")
                        }
                    }
                    .font(.caption.bold())
                    .maritimeGlassButton()
                    .frame(maxWidth: .infinity)

                    Button(s.exportPdfA4) {
                        if let data = store.pdfReportData() {
                            let safe = store.vessel.name.replacingOccurrences(of: #"[^A-Za-z0-9_-]"#, with: "_", options: .regularExpression)
                            if let url = TempFileWriter.writeTempFile(data: data, fileName: "\(safe.isEmpty ? "Draft-Survey" : safe)-Report.pdf") {
                                sharePdfUrl = url
                            }
                        }
                    }
                    .font(.caption.bold())
                    .maritimeGlassButton(prominent: true)
                    .frame(maxWidth: .infinity)
                }

                // Save Survey Archive Row
                HStack(spacing: 8) {
                    Button("💾 \(s.saveSurvey)") { store.saveSurveySheetPresented = true }
                        .font(.caption.bold())
                        .maritimeGlassButton()
                        .frame(maxWidth: .infinity)

                    Button("\(s.savedSurveys) (\(store.savedSurveys.count))") { store.savedSurveysPresented = true }
                        .font(.caption.bold())
                        .maritimeGlassButton()
                        .frame(maxWidth: .infinity)
                }

                // Inline Editable Survey Details (Single Port Name)
                MaritimeCard(title: store.lang == .vi ? "Thông tin Giám định" : "Survey Details") {
                    let portDisplay = store.vessel.pol.isEmpty ? (store.lang == .vi ? "Tên cảng —" : "Port —") : store.vessel.pol
                    DisclosureGroup(
                        "\(portDisplay) • \(store.vessel.cargoDesc.isEmpty ? "Bulk Cargo" : store.vessel.cargoDesc)",
                        isExpanded: $showVoyageEditor
                    ) {
                        VStack(spacing: 6) {
                            TextField(store.lang == .vi ? "Tên cảng (Port)" : "Port Name", text: $store.vessel.pol)
                                .textFieldStyle(.roundedBorder)
                                .onChange(of: store.vessel.pol) { _ in store.recomputeAll() }
                            HStack(spacing: 8) {
                                TextField("Date (YYYY-MM-DD)", text: $store.surveys[dateStageIdx].date)
                                    .textFieldStyle(.roundedBorder)
                                    .onChange(of: store.surveys[dateStageIdx].date) { _ in store.recomputeAll() }
                                OptDoubleField(title: "Target B/L", value: $store.vessel.targetCargo, decimals: 1) { store.recomputeAll() }
                            }
                            TextField("Cargo Description", text: $store.vessel.cargoDesc)
                                .textFieldStyle(.roundedBorder)
                                .onChange(of: store.vessel.cargoDesc) { _ in store.recomputeAll() }
                        }
                        .padding(.top, 4)
                    }
                    .font(.caption)
                }

                // Report Banner (Maritime Navy + Liquid Glass feel)
                VStack(alignment: .leading, spacing: 8) {
                    Text(rpt.title)
                        .font(.headline.bold())
                        .foregroundStyle(.white)
                    HStack(spacing: 10) {
                        ForEach(Array(rpt.banner.enumerated()), id: \.offset) { _, b in
                            VStack(alignment: .leading, spacing: 2) {
                                Text(b.label).font(.caption2).foregroundStyle(Color.cyan.opacity(0.9))
                                Text(b.value).font(.caption.bold()).foregroundStyle(.white).lineLimit(1)
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                        }
                    }
                }
                .padding(14)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(
                    LinearGradient(
                        colors: [Color(red: 0.05, green: 0.17, blue: 0.30), Color(red: 0.09, green: 0.27, blue: 0.45)],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    ),
                    in: RoundedRectangle(cornerRadius: 18, style: .continuous)
                )

                // Full 4-Column Observed Drafts & Perpendicular Correction Table (Port / Stbd / Mean / ΔCorr)
                MaritimeCard(title: s.observedDrafts) {
                    ScrollView(.horizontal, showsIndicators: true) {
                        VStack(alignment: .leading, spacing: 0) {
                            HStack(spacing: 8) {
                                rCell("Stn", 40, true)
                                let pfx = rpt.isCompare ? "Init " : ""
                                rCell("\(pfx)\(s.portLabel)", 60, true)
                                rCell("\(pfx)\(s.stbdLabel)", 60, true)
                                rCell("\(pfx)\(s.meanLabel)", 60, true)
                                rCell("\(pfx)ΔCorr", 68, true)
                                if rpt.isCompare {
                                    rCell("\(rpt.endColLabel) P", 60, true)
                                    rCell("\(rpt.endColLabel) S", 60, true)
                                    rCell("\(rpt.endColLabel) M", 60, true)
                                    rCell("\(rpt.endColLabel) ΔCorr", 68, true)
                                }
                            }
                            .padding(.vertical, 6)
                            .padding(.horizontal, 6)
                            .background(Color.accentColor.opacity(0.14))

                            ForEach(Array(rpt.observedRows.enumerated()), id: \.offset) { idx, r in
                                HStack(spacing: 8) {
                                    rCell(r.station, 40, true)
                                    rCell(r.initPort, 60)
                                    rCell(r.initStbd, 60)
                                    rCell(r.initMean, 60)
                                    rCell(r.initCorr, 68, true)
                                    if rpt.isCompare {
                                        rCell(r.endPort, 60)
                                        rCell(r.endStbd, 60)
                                        rCell(r.endMean, 60)
                                        rCell(r.endCorr, 68, true)
                                    }
                                }
                                .padding(.vertical, 5)
                                .padding(.horizontal, 6)
                                .background(idx % 2 == 1 ? Color(.tertiarySystemGroupedBackground) : Color.clear)
                                Divider()
                            }
                        }
                    }
                    if !rpt.observedNote.isEmpty {
                        Text(rpt.observedNote).font(.caption2).foregroundStyle(.secondary)
                    }
                }

                // Ledgers
                LedgerSectionCard(title: s.liveSurveyResult, items: rpt.calcRows, isCompare: rpt.isCompare, endColLabel: rpt.endColLabel)
                LedgerSectionCard(title: s.deductiblesTitle, items: rpt.deductRows, isCompare: rpt.isCompare, endColLabel: rpt.endColLabel)
                LedgerSectionCard(title: s.reportTitle, items: rpt.resultRows, isCompare: rpt.isCompare, endColLabel: rpt.endColLabel, glass: true)

                // Editable 3-Slot Signatures (Fed into Rust A4 PDF!)
                MaritimeCard(title: "Signatures (A4 PDF)") {
                    ForEach(store.signatures.indices, id: \.self) { idx in
                        HStack(spacing: 6) {
                            Toggle("", isOn: $store.signatures[idx].enabled)
                                .labelsHidden()
                                .onChange(of: store.signatures[idx].enabled) { _ in store.recomputeAll() }
                            TextField(store.signatures[idx].pos, text: $store.signatures[idx].label)
                                .textFieldStyle(.roundedBorder)
                                .font(.caption)
                                .disabled(!store.signatures[idx].enabled)
                                .onChange(of: store.signatures[idx].label) { _ in store.recomputeAll() }
                            TextField("Name", text: $store.signatures[idx].name)
                                .textFieldStyle(.roundedBorder)
                                .font(.caption)
                                .disabled(!store.signatures[idx].enabled)
                                .onChange(of: store.signatures[idx].name) { _ in store.recomputeAll() }
                        }
                    }
                }

                // Remarks
                MaritimeCard(title: s.remarksLabel) {
                    TextField("Enter remarks for PDF report...", text: $store.reportRemark, axis: .vertical)
                        .lineLimit(2...5)
                        .textFieldStyle(.roundedBorder)
                        .onChange(of: store.reportRemark) { _ in store.recomputeAll() }
                }
            }
            .padding(12)
        }
        .background(Color(.systemGroupedBackground))
        .sheet(isPresented: Binding(get: { sharePdfUrl != nil }, set: { if !$0 { sharePdfUrl = nil } })) {
            if let url = sharePdfUrl { ShareSheet(items: [url]) }
        }
    }

    private func rCell(_ text: String, _ width: CGFloat, _ bold: Bool = false) -> some View {
        Text(text)
            .font(.caption2.monospacedDigit())
            .fontWeight(bold ? .bold : .regular)
            .frame(width: width, alignment: .leading)
    }
}

private struct LedgerSectionCard: View {
    let title: String
    let items: [SurveyPdfLedgerItem]
    let isCompare: Bool
    let endColLabel: String
    var glass: Bool = false

    var body: some View {
        MaritimeCard(title: title, glass: glass) {
            if isCompare {
                HStack(spacing: 6) {
                    Text("Item")
                        .font(.caption2.bold())
                        .foregroundStyle(.secondary)
                        .frame(maxWidth: .infinity, alignment: .leading)
                    Text("Initial")
                        .font(.caption2.bold())
                        .foregroundStyle(Color.accentColor)
                        .frame(width: 88, alignment: .trailing)
                    Text(endColLabel)
                        .font(.caption2.bold())
                        .foregroundStyle(Color.accentColor)
                        .frame(width: 88, alignment: .trailing)
                }
                .padding(.bottom, 2)
                Divider()
            }
            ForEach(Array(items.enumerated()), id: \.offset) { _, item in
                if item.itemType == "band" {
                    Text(item.label)
                        .font(.caption.bold())
                        .foregroundStyle(Color.accentColor)
                        .padding(.top, 4)
                } else {
                    let strong = item.tone == "strong"
                    HStack(spacing: 6) {
                        Text(item.label)
                            .font(.caption)
                            .fontWeight(strong ? .bold : .regular)
                            .frame(maxWidth: .infinity, alignment: .leading)
                        Text(item.col1)
                            .font(.caption.monospacedDigit())
                            .fontWeight(strong ? .bold : .semibold)
                            .lineLimit(1)
                            .minimumScaleFactor(0.8)
                            .frame(width: isCompare && !item.col2.isEmpty ? 88 : 112, alignment: .trailing)
                        if isCompare && !item.col2.isEmpty {
                            Text(item.col2)
                                .font(.caption.monospacedDigit())
                                .fontWeight(strong ? .bold : .semibold)
                                .lineLimit(1)
                                .minimumScaleFactor(0.8)
                                .frame(width: 88, alignment: .trailing)
                        }
                    }
                    .padding(.vertical, 3)
                    .padding(.horizontal, strong ? 6 : 0)
                    .background(strong ? Color.accentColor.opacity(0.14) : Color.clear, in: RoundedRectangle(cornerRadius: 6))
                }
            }
        }
    }
}
