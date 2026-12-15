import SwiftUI
import UIKit

struct ReportView: View {
    @EnvironmentObject var store: MaritimeStore
    @State private var sharePdfUrl: URL? = nil

    var body: some View {
        let s = store.strings
        let rpt = store.reportModel
        let endStageIdx = store.comparePair == "0-1" ? 1 : 2
        let endStage = store.surveyResult.stageAt(endStageIdx)
        let initStage = store.surveyResult.initial
        let endLabelShort = store.comparePair == "0-1" ? s.stageIntermediate : s.stageFinal

        ScrollView {
            VStack(spacing: 12) {
                // 1. Report Header Form (Single Port Name + Date + Cargo + Target + Signatures + Remarks)
                MaritimeCard(title: store.lang == .vi ? "Thông tin Báo cáo Giám định" : "Draft Survey Report Details") {
                    // Single Port Name (no separate POL/POD)
                    VStack(alignment: .leading, spacing: 3) {
                        Text(store.lang == .vi ? "TÊN CẢNG" : "PORT")
                            .font(.caption2.bold())
                            .foregroundStyle(.secondary)
                        TextField(store.lang == .vi ? "VD: Cẩm Phả / Qingdao" : "e.g. Qingdao", text: $store.vessel.pol)
                            .textFieldStyle(.roundedBorder)
                            .onChange(of: store.vessel.pol) { _ in store.recomputeAll() }
                    }

                    // Report Date
                    VStack(alignment: .leading, spacing: 3) {
                        Text(store.lang == .vi ? "NGÀY GIÁM ĐỊNH (\(endLabelShort.uppercased()))" : "REPORT DATE (\(endLabelShort.uppercased()) SURVEY)")
                            .font(.caption2.bold())
                            .foregroundStyle(.secondary)
                        TextField("YYYY-MM-DD", text: $store.surveys[endStageIdx].date)
                            .textFieldStyle(.roundedBorder)
                            .font(.footnote.monospacedDigit())
                            .onChange(of: store.surveys[endStageIdx].date) { _ in store.recomputeAll() }
                    }

                    // Cargo + Target Cargo (MT)
                    HStack(spacing: 8) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(store.lang == .vi ? "TÊN HÀNG" : "CARGO")
                                .font(.caption2)
                                .foregroundStyle(.secondary)
                            TextField("e.g. Iron Ore Fines", text: $store.vessel.cargoDesc)
                                .textFieldStyle(.roundedBorder)
                                .font(.footnote)
                                .onChange(of: store.vessel.cargoDesc) { _ in store.recomputeAll() }
                        }
                        OptDoubleField(title: store.lang == .vi ? "HÀNG MỤC TIÊU (MT)" : "TARGET CARGO (MT)", value: $store.vessel.targetCargo, decimals: 1) {
                            store.recomputeAll()
                        }
                    }

                    Divider().padding(.vertical, 2)

                    // Editable 3-Slot Signatures
                    VStack(alignment: .leading, spacing: 6) {
                        Text("SIGNATURES")
                            .font(.caption2.bold())
                            .foregroundStyle(.secondary)
                        ForEach(store.signatures.indices, id: \.self) { idx in
                            HStack(spacing: 6) {
                                Toggle("", isOn: $store.signatures[idx].enabled)
                                    .labelsHidden()
                                    .onChange(of: store.signatures[idx].enabled) { _ in store.recomputeAll() }
                                Text(store.signatures[idx].pos)
                                    .font(.caption2.bold())
                                    .foregroundStyle(.secondary)
                                    .frame(width: 44, alignment: .leading)
                                TextField("Label", text: $store.signatures[idx].label)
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

                    Divider().padding(.vertical, 2)

                    // Remarks
                    VStack(alignment: .leading, spacing: 3) {
                        Text("REMARKS")
                            .font(.caption2.bold())
                            .foregroundStyle(.secondary)
                        TextField("Enter remarks for this survey...", text: $store.reportRemark, axis: .vertical)
                            .lineLimit(2...4)
                            .textFieldStyle(.roundedBorder)
                            .onChange(of: store.reportRemark) { _ in store.recomputeAll() }
                    }
                }

                // 2. SURVEY SUMMARY — ONLY Initial→Final or Initial→Interm.
                MaritimeCard(title: "SURVEY SUMMARY", glass: true) {
                    HStack(spacing: 8) {
                        Text("Compare / PDF:")
                            .font(.caption.weight(.medium))
                            .foregroundStyle(.secondary)
                        Picker("Compare Pair", selection: $store.comparePair) {
                            Text(s.compareInitFinal).tag("0-2")
                            Text(s.compareInitInter).tag("0-1")
                        }
                        .pickerStyle(.segmented)
                        .onChange(of: store.comparePair) { _ in
                            store.reportIsCompare = true
                            store.recomputeAll()
                        }
                    }

                    // Hero Card 1: Cargo Loaded / Discharged
                    let cargoTitle = store.surveyResult.isDischarging ? s.cargoDischarged.uppercased() : s.cargoLoaded.uppercased()
                    VStack(alignment: .leading, spacing: 4) {
                        Text(cargoTitle)
                            .font(.caption2.bold())
                            .foregroundStyle(Color.accentColor)
                        Text(store.surveyResult.loadedCargo.map { "\(fmtComma($0, 2)) mt" } ?? "—")
                            .font(.title2.bold().monospacedDigit())
                            .foregroundStyle(Color.accentColor)
                        Text("\(endLabelShort) Net − \(s.stageInitial) Net\(initStage.valid && endStage.valid ? " (\(fmtComma(endStage.netDisp, 1)) − \(fmtComma(initStage.netDisp, 1)))" : "")")
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }
                    .padding(12)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(Color.accentColor.opacity(0.12), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                    .overlay(
                        RoundedRectangle(cornerRadius: 14, style: .continuous)
                            .stroke(Color.accentColor.opacity(0.28), lineWidth: 1)
                    )

                    // Hero Card 2: Remaining to Load (when Target Cargo is configured)
                    if let rem = store.surveyResult.remainingCargo {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(s.remainingBl.uppercased())
                                .font(.caption2.bold())
                                .foregroundStyle(.orange)
                            Text("\(fmtComma(rem, 1)) mt")
                                .font(.title2.bold().monospacedDigit())
                                .foregroundStyle(.orange)
                            if let tgt = store.vessel.targetCargo, let loaded = store.surveyResult.loadedCargo {
                                Text("Target \(fmtComma(tgt, 0)) − Loaded \(fmtComma(loaded, 1))")
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                            }
                        }
                        .padding(12)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(Color.orange.opacity(0.12), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                        .overlay(
                            RoundedRectangle(cornerRadius: 14, style: .continuous)
                                .stroke(Color.orange.opacity(0.32), lineWidth: 1)
                        )
                    }
                }

                // 3. Report Banner Preview (Navy)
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

                // 4. Observed Drafts & Perpendicular Correction Table (Port / Stbd / Mean / ΔCorr)
                MaritimeCard(title: s.observedDrafts) {
                    ScrollView(.horizontal, showsIndicators: true) {
                        VStack(alignment: .leading, spacing: 0) {
                            HStack(spacing: 8) {
                                rCell("Stn", 40, true)
                                rCell("Init \(s.portLabel)", 60, true)
                                rCell("Init \(s.stbdLabel)", 60, true)
                                rCell("Init \(s.meanLabel)", 60, true)
                                rCell("Init ΔCorr", 68, true)
                                rCell("\(rpt.endColLabel) P", 60, true)
                                rCell("\(rpt.endColLabel) S", 60, true)
                                rCell("\(rpt.endColLabel) M", 60, true)
                                rCell("\(rpt.endColLabel) ΔCorr", 68, true)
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
                                    rCell(r.endPort, 60)
                                    rCell(r.endStbd, 60)
                                    rCell(r.endMean, 60)
                                    rCell(r.endCorr, 68, true)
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

                // 5. Full 2-Column Comparison Ledgers (Geometry/Hydro/Corrections, Deductibles, Summary)
                LedgerSectionCard(title: s.liveSurveyResult, items: rpt.calcRows, endColLabel: rpt.endColLabel)
                LedgerSectionCard(title: s.deductiblesTitle, items: rpt.deductRows, endColLabel: rpt.endColLabel)
                LedgerSectionCard(title: s.reportTitle, items: rpt.resultRows, endColLabel: rpt.endColLabel, glass: true)

                // 6. Bridge to Cargo Trimming Card
                MaritimeCard(glass: true) {
                    HStack {
                        Text("BRIDGE TO CARGO TRIMMING")
                            .font(.caption2.bold())
                            .foregroundStyle(Color.accentColor)
                        Spacer()
                        if let rem = store.surveyResult.remainingCargo {
                            Text("\(fmtComma(rem, 1)) mt rem.")
                                .font(.caption2.bold().monospacedDigit())
                                .foregroundStyle(.orange)
                        }
                    }
                    if let g = endStage.geom {
                        Text("\(endLabelShort) drafts (A \(fmt(g.aft, 4)) / M \(fmt(g.mid, 4)) / F \(fmt(g.fwd, 4)) m)")
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }
                    Button {
                        store.sendCurrentSurveyToTrimming()
                    } label: {
                        Text("Send Drafts & Remaining Cargo to Trimming →")
                            .font(.caption.bold())
                            .frame(maxWidth: .infinity)
                    }
                    .maritimeGlassButton(prominent: true)
                }

                // 7. Bottom Save, Copy, Save PDF, Print / AirPrint A4 Actions
                VStack(spacing: 8) {
                    HStack(spacing: 8) {
                        Button {
                            store.saveSurveySheetPresented = true
                        } label: {
                            Label(s.saveSurvey, systemImage: "square.and.arrow.down")
                                .font(.caption.bold())
                                .frame(maxWidth: .infinity)
                        }
                        .maritimeGlassButton(prominent: true)

                        Button {
                            store.savedSurveysPresented = true
                        } label: {
                            Label("\(s.savedSurveys) (\(store.savedSurveys.count))", systemImage: "folder")
                                .font(.caption.bold())
                                .frame(maxWidth: .infinity)
                        }
                        .maritimeGlassButton()
                    }

                    HStack(spacing: 8) {
                        Button {
                            UIPasteboard.general.string = store.plainTextReport()
                            store.showToast("Report copied")
                        } label: {
                            Label(s.copyTextReport, systemImage: "doc.on.doc")
                                .font(.caption.bold())
                                .frame(maxWidth: .infinity)
                        }
                        .maritimeGlassButton()

                        Button {
                            if let data = store.pdfReportData() {
                                let safe = store.vessel.name.replacingOccurrences(of: #"[^A-Za-z0-9_-]"#, with: "_", options: .regularExpression)
                                if let url = TempFileWriter.writeTempFile(data: data, fileName: "\(safe.isEmpty ? "Draft-Survey" : safe)-Report.pdf") {
                                    sharePdfUrl = url
                                }
                            }
                        } label: {
                            Label(s.exportPdfA4, systemImage: "arrow.down.doc")
                                .font(.caption.bold())
                                .frame(maxWidth: .infinity)
                        }
                        .maritimeGlassButton(prominent: true)
                    }

                    Button {
                        if let data = store.pdfReportData() {
                            let safe = store.vessel.name.replacingOccurrences(of: #"[^A-Za-z0-9_-]"#, with: "_", options: .regularExpression)
                            AirPrintHelper.printPdf(data: data, jobName: "\(safe.isEmpty ? "Draft-Survey" : safe)-Report")
                        }
                    } label: {
                        Label("Print / AirPrint A4", systemImage: "printer")
                            .font(.caption.bold())
                            .frame(maxWidth: .infinity)
                    }
                    .maritimeGlassButton()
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
    let endColLabel: String
    var glass: Bool = false

    var body: some View {
        MaritimeCard(title: title, glass: glass) {
            HStack(spacing: 6) {
                Text("ITEM")
                    .font(.caption2.bold())
                    .foregroundStyle(.secondary)
                    .frame(maxWidth: .infinity, alignment: .leading)
                Text("INITIAL")
                    .font(.caption2.bold())
                    .foregroundStyle(Color.accentColor)
                    .frame(width: 88, alignment: .trailing)
                Text(endColLabel.uppercased())
                    .font(.caption2.bold())
                    .foregroundStyle(Color.accentColor)
                    .frame(width: 88, alignment: .trailing)
            }
            .padding(.bottom, 2)
            Divider()

            ForEach(Array(items.enumerated()), id: \.offset) { _, item in
                if item.itemType == "band" {
                    Text(item.label)
                        .font(.caption.bold())
                        .foregroundStyle(Color.accentColor)
                        .padding(.top, 4)
                } else {
                    let strong = item.tone == "strong"
                    let subtle = item.tone == "subtle"
                    HStack(spacing: 6) {
                        Text(item.label)
                            .font(.caption)
                            .fontWeight(strong || subtle ? .bold : .regular)
                            .frame(maxWidth: .infinity, alignment: .leading)
                        Text(item.col1)
                            .font(.caption.monospacedDigit())
                            .fontWeight(strong ? .bold : .semibold)
                            .lineLimit(1)
                            .minimumScaleFactor(0.8)
                            .frame(width: !item.col2.isEmpty ? 88 : 112, alignment: .trailing)
                        if !item.col2.isEmpty {
                            Text(item.col2)
                                .font(.caption.monospacedDigit())
                                .fontWeight(strong ? .bold : .semibold)
                                .lineLimit(1)
                                .minimumScaleFactor(0.8)
                                .frame(width: 88, alignment: .trailing)
                        }
                    }
                    .padding(.vertical, 4)
                    .padding(.horizontal, (strong || subtle) ? 6 : 0)
                    .background(
                        strong ? Color.accentColor.opacity(0.16) : (subtle ? Color.accentColor.opacity(0.07) : Color.clear),
                        in: RoundedRectangle(cornerRadius: 6)
                    )
                }
            }
        }
    }
}
