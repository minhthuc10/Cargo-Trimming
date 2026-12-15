import SwiftUI

struct TrimmingView: View {
    @EnvironmentObject var store: MaritimeStore

    private var res: TrimmingResult { store.trimmingResult }

    private var weightsByHold: [Int: Double] {
        var map: [Int: Double] = [:]
        if store.activePourStageIdx < res.pouringStages.count && store.activePourStageIdx > 0 {
            for st in res.pouringStages.prefix(store.activePourStageIdx + 1) {
                if let h = st.holdIdx { map[h, default: 0] += st.weightMt }
            }
        } else {
            for a in res.allocations { map[a.holdIdx] = a.weightMt }
        }
        return map
    }

    var body: some View {
        let s = store.strings
        let stages = res.pouringStages
        let activeStage = stages.indices.contains(store.activePourStageIdx) ? stages[store.activePourStageIdx] : stages.last

        ScrollView {
            VStack(spacing: 12) {
                Picker("Mode", selection: Binding(
                    get: { store.trimmingRequest.mode },
                    set: { m in
                        let n = store.vessel.holds.count
                        let sel = (m == 3 && n >= 3) ? [0, (n - 1) / 2, n - 1] : [0, max(1, n - 1)]
                        store.trimmingRequest.mode = m
                        store.trimmingRequest.selectedHolds = sel
                        store.trimmingRequest.pouringSequence = sel
                        store.recomputeAll()
                    }
                )) {
                    Text(s.trimMode2H).tag(2)
                    Text(s.trimMode3H).tag(3)
                }
                .pickerStyle(.segmented)

                MaritimeCard(title: "\(store.vessel.name) (\(store.vessel.holds.count)H)") {
                    BulkCarrierProfileView(
                        holds: store.vessel.holds,
                        selected: Set(store.trimmingRequest.selectedHolds),
                        weightsByHold: weightsByHold,
                        trimM: activeStage?.trim ?? (store.trimmingRequest.initialAft - store.trimmingRequest.initialFwd)
                    )

                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 6) {
                            ForEach((0..<store.vessel.holds.count).reversed(), id: \.self) { idx in
                                let isSel = store.trimmingRequest.selectedHolds.contains(idx)
                                Button(store.vessel.holds[idx].name) {
                                    store.toggleHoldForTrim(idx)
                                }
                                .font(.caption.bold())
                                .padding(.horizontal, 12)
                                .padding(.vertical, 6)
                                .background(isSel ? Color.accentColor : Color(.tertiarySystemFill))
                                .foregroundColor(isSel ? .white : .primary)
                                .clipShape(RoundedRectangle(cornerRadius: 8))
                            }
                        }
                    }
                }

                MaritimeCard {
                    HStack {
                        Text("Cargo & Drafts").font(.subheadline.bold()).foregroundColor(.accentColor)
                        Spacer()
                        Button(s.syncFromSurvey) { store.syncTrimDraftsFromSurvey() }
                            .font(.caption.bold())
                    }

                    Picker("Source", selection: Binding(
                        get: { store.trimmingRequest.cargoSource },
                        set: { store.trimmingRequest.cargoSource = $0; store.recomputeAll() }
                    )) {
                        Text(s.sourceAuto).tag("auto")
                        Text(s.sourceManual).tag("manual")
                        Text(s.sourceMaxDraft).tag("maxdraft")
                    }
                    .pickerStyle(.segmented)

                    HStack(spacing: 8) {
                        DoubleField(title: "AFT (m)", value: $store.trimmingRequest.initialAft) { store.recomputeAll() }
                        DoubleField(title: "MID (m)", value: $store.trimmingRequest.initialMid) { store.recomputeAll() }
                        DoubleField(title: "FWD (m)", value: $store.trimmingRequest.initialFwd) { store.recomputeAll() }
                    }

                    HStack(spacing: 8) {
                        DoubleField(title: s.requiredTrim, value: $store.trimmingRequest.reqTrimValue) { store.recomputeAll() }
                        if store.trimmingRequest.cargoSource == "manual" {
                            OptDoubleField(title: "Cargo W (mt)", value: $store.trimmingRequest.manualCargoMt) { store.recomputeAll() }
                        } else if store.trimmingRequest.cargoSource == "maxdraft" {
                            OptDoubleField(title: "Max MID (m)", value: $store.trimmingRequest.maxMidDraftM) { store.recomputeAll() }
                        }
                    }

                    Picker("Trim Dir", selection: Binding(
                        get: { store.trimmingRequest.reqTrimDir },
                        set: { store.trimmingRequest.reqTrimDir = $0; store.recomputeAll() }
                    )) {
                        Text("Stern (+)").tag("STERN")
                        Text("Even").tag("EVEN")
                        Text("Head (−)").tag("HEAD")
                    }
                    .pickerStyle(.segmented)

                    if store.trimmingRequest.mode == 3 {
                        Picker("3H Constraint", selection: Binding(
                            get: { store.trimmingRequest.constraint3h },
                            set: { store.trimmingRequest.constraint3h = $0; store.recomputeAll() }
                        )) {
                            Text("Mid = W/3").tag("EQUAL_MID")
                            Text("Fixed").tag("FIXED")
                            Text("Ratio").tag("RATIO")
                        }
                        .pickerStyle(.segmented)

                        if store.trimmingRequest.constraint3h == "FIXED" {
                            DoubleField(title: "Fixed Tonnage (mt)", value: $store.trimmingRequest.fixedWeightMt) { store.recomputeAll() }
                        } else if store.trimmingRequest.constraint3h == "RATIO" {
                            HStack(spacing: 8) {
                                DoubleField(title: "Ratio A", value: $store.trimmingRequest.ratioA) { store.recomputeAll() }
                                DoubleField(title: "Ratio B", value: $store.trimmingRequest.ratioB) { store.recomputeAll() }
                            }
                        }
                    }
                }

                MaritimeCard(title: "\(s.holdDistribution) (W = \(fmtComma(res.totalCargoMt, 1)) mt)") {
                    if !res.valid {
                        AlertBox(message: res.error ?? "Invalid trimming inputs", isError: true)
                    } else {
                        ForEach(res.warnings, id: \.self) { w in
                            AlertBox(message: w, isError: false)
                        }
                        ForEach(res.allocations) { a in
                            HStack {
                                VStack(alignment: .leading) {
                                    Text(a.name).font(.subheadline.bold())
                                    Text("LCG \(fmtSigned(a.lcgMid, 2))m • ΔT \(fmtSigned(a.dTrim, 3))m")
                                        .font(.caption2).foregroundColor(.secondary)
                                }
                                Spacer()
                                VStack(alignment: .trailing) {
                                    Text("\(fmtComma(a.weightMt, 1)) mt")
                                        .font(.subheadline.bold().monospacedDigit())
                                        .foregroundColor(a.weightMt < -0.001 ? .red : .green)
                                    Text("\(fmt(a.sharePct, 1))%").font(.caption2).foregroundColor(.secondary)
                                }
                            }
                            .padding(8)
                            .background(Color(.tertiarySystemGroupedBackground))
                            .clipShape(RoundedRectangle(cornerRadius: 10))
                        }
                        if let fin = stages.last {
                            Divider()
                            KeyValRow(label: "Final AFT / MID / FWD", value: "\(fmt(fin.da, 2)) / \(fmt(fin.dm, 2)) / \(fmt(fin.df, 2)) m", highlight: true)
                            KeyValRow(label: "Final QM / Trim", value: "\(fmt(fin.qm, 2)) m • \(fmtTrim(fin.trim))", highlight: true)
                        }
                    }
                }

                if res.valid && !stages.isEmpty {
                    MaritimeCard {
                        HStack {
                            Text(s.pouringSequence).font(.subheadline.bold()).foregroundColor(.accentColor)
                            Spacer()
                            Button(s.swapOrder) { store.swapPouringSequence() }.font(.caption.bold())
                        }
                        ForEach(stages) { st in
                            Button {
                                store.activePourStageIdx = st.step
                            } label: {
                                VStack(alignment: .leading, spacing: 4) {
                                    HStack {
                                        Text(st.label).font(.caption.bold())
                                        Spacer()
                                        Text(st.step == 0 ? "Init" : "+\(fmtComma(st.weightMt, 1)) mt")
                                            .font(.caption.bold().monospacedDigit())
                                    }
                                    Text("AFT \(fmt(st.da, 2)) | MID \(fmt(st.dm, 2)) | FWD \(fmt(st.df, 2)) | \(fmtTrim(st.trim))")
                                        .font(.caption2.monospacedDigit())
                                        .foregroundColor(.secondary)
                                    if !st.flag.isEmpty {
                                        Text(st.flag).font(.caption2.bold()).foregroundColor(.red)
                                    }
                                }
                                .padding(10)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .background(Color(.tertiarySystemGroupedBackground))
                                .overlay(
                                    RoundedRectangle(cornerRadius: 10)
                                        .stroke(store.activePourStageIdx == st.step ? Color.accentColor : Color.clear, lineWidth: 2)
                                )
                                .clipShape(RoundedRectangle(cornerRadius: 10))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
            }
            .padding(12)
        }
        .background(Color(.systemGroupedBackground))
    }
}
