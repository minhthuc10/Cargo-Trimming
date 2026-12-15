import SwiftUI
import UIKit

struct ReportView: View {
    @EnvironmentObject var store: MaritimeStore
    @State private var shareItem: ShareFileItem? = nil

    private var modeSelection: String {
        if store.reportIsCompare && store.comparePair == "0-2" { return "cmp_fin" }
        if store.reportIsCompare && store.comparePair == "0-1" { return "cmp_int" }
        return "single"
    }

    var body: some View {
        let s = store.strings
        let rpt = store.reportModel

        ScrollView {
            VStack(spacing: 12) {
                Picker("Report Mode", selection: Binding(
                    get: { modeSelection },
                    set: { k in
                        switch k {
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
                )) {
                    Text("Init → Final").tag("cmp_fin")
                    Text("Init → Inter").tag("cmp_int")
                    Text("Single").tag("single")
                }
                .pickerStyle(.segmented)

                HStack(spacing: 10) {
                    Button {
                        UIPasteboard.general.string = store.plainTextReport()
                        store.toastMessage = "Report copied"
                    } label: {
                        Label(s.copyText, systemImage: "doc.on.doc")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.bordered)

                    Button {
                        if let pdfData = store.pdfReportData() {
                            let safe = store.vessel.name.replacingOccurrences(of: " ", with: "_")
                            shareItem = writeTempShareFile(data: pdfData, fileName: "\(safe)-DraftSurvey.pdf")
                        }
                    } label: {
                        Label(s.sharePdf, systemImage: "square.and.arrow.up")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.borderedProminent)
                }

                // Navy Header Banner
                VStack(alignment: .leading, spacing: 8) {
                    Text(rpt.title)
                        .font(.headline.bold())
                        .foregroundColor(.white)
                    HStack {
                        ForEach(rpt.banner.indices, id: \.self) { i in
                            VStack(alignment: .leading, spacing: 2) {
                                Text(rpt.banner[i].label).font(.caption2).foregroundColor(.white.opacity(0.75))
                                Text(rpt.banner[i].value).font(.caption.bold()).foregroundColor(.white)
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                        }
                    }
                }
                .padding(14)
                .background(Color(red: 0.063, green: 0.125, blue: 0.200))
                .clipShape(RoundedRectangle(cornerRadius: 14))

                MaritimeCard(title: s.observedDrafts) {
                    ForEach(rpt.observedRows.indices, id: \.self) { i in
                        let r = rpt.observedRows[i]
                        HStack {
                            Text(r.station).font(.caption.bold()).frame(width: 44, alignment: .leading)
                            Text("Init: \(r.initCorr)m").font(.caption.monospacedDigit())
                            Spacer()
                            if rpt.isCompare {
                                Text("\(rpt.endColLabel): \(r.endCorr)m").font(.caption.bold().monospacedDigit())
                            }
                        }
                        Divider()
                    }
                    if !rpt.observedNote.isEmpty {
                        Text(rpt.observedNote).font(.caption2).foregroundColor(.secondary)
                    }
                }

                ledgerSection(title: s.surveyResult, items: rpt.calcRows, isCompare: rpt.isCompare)
                ledgerSection(title: s.deductibles, items: rpt.deductRows, isCompare: rpt.isCompare)
                ledgerSection(title: s.reportTitle, items: rpt.resultRows, isCompare: rpt.isCompare)

                MaritimeCard(title: "Remarks") {
                    TextField("Survey remarks...", text: Binding(
                        get: { store.reportRemark },
                        set: { store.reportRemark = $0; store.recomputeAll() }
                    ))
                    .textFieldStyle(.roundedBorder)
                }
            }
            .padding(12)
        }
        .background(Color(.systemGroupedBackground))
        .sheet(item: $shareItem) { item in
            ActivityShareSheet(activityItems: [item.url])
        }
    }

    @ViewBuilder
    private func ledgerSection(title: String, items: [SurveyPdfLedgerItem], isCompare: Bool) -> some View {
        MaritimeCard(title: title) {
            ForEach(items.indices, id: \.self) { i in
                let item = items[i]
                if item.itemType == "band" {
                    Text(item.label)
                        .font(.caption2.bold())
                        .foregroundColor(.accentColor)
                        .padding(.top, 4)
                } else {
                    let strong = item.tone == "strong"
                    HStack {
                        Text(item.label)
                            .font(.caption)
                            .fontWeight(strong ? .bold : .regular)
                        Spacer()
                        Text(item.col1)
                            .font(.caption.monospacedDigit())
                            .fontWeight(strong ? .bold : .semibold)
                        if isCompare && !item.col2.isEmpty {
                            Text(item.col2)
                                .font(.caption.monospacedDigit())
                                .fontWeight(strong ? .bold : .semibold)
                                .frame(minWidth: 74, alignment: .trailing)
                        }
                    }
                    .padding(.vertical, 3)
                    .padding(.horizontal, 6)
                    .background(strong ? Color.accentColor.opacity(0.14) : Color.clear)
                    .clipShape(RoundedRectangle(cornerRadius: 6))
                }
            }
        }
    }
}
