import SwiftUI
import UIKit

struct TrimmingView: View {
    @EnvironmentObject var store: MaritimeStore

    var body: some View {
        let s = store.strings
        let req = store.trimmingRequest
        let res = store.trimmingResult
        let stages = res.pouringStages
        let activeStage: PouringStageResult? = stages.indices.contains(store.activePourStageIdx) ? stages[store.activePourStageIdx] : stages.last
        let dimScale = store.tableDimUnit == "cm" ? 100.0 : 1.0
        let dimDec = store.tableDimUnit == "cm" ? 2 : 3
        let dimLbl = store.tableDimUnit

        var weightsByHold: [Int: Double] = [:]
        if let st = activeStage, st.step > 0 {
            for item in stages.prefix(st.step + 1) {
                if let h = item.holdIdx {
                    weightsByHold[h, default: 0] += item.weightMt
                }
            }
        } else if activeStage == nil {
            for a in res.allocations { weightsByHold[a.holdIdx] = a.weightMt }
        }

        let validSel = req.selectedHolds.filter { store.vessel.holds.indices.contains($0) }.sorted()
        let slotNames: [String] = (0..<3).map { slot in
            slot < validSel.count ? store.vessel.holds[validSel[slot]].name : "H\(slot + 1)"
        }

        return ScrollView {
            VStack(spacing: 12) {
                // 2-Hold / 3-Hold Mode Toggle (preserves sel2/sel3)
                if store.vessel.holds.count >= 3 {
                    Picker("Mode", selection: Binding(
                        get: { store.trimmingRequest.mode },
                        set: { store.setTrimMode($0) }
                    )) {
                        Text(s.trimMode2H).tag(2)
                        Text(s.trimMode3H).tag(3)
                    }
                    .pickerStyle(.segmented)
                }

                // Hull Profile + Stage Preview Bar + Hold Picker
                MaritimeCard(title: "\(store.vessel.name) (\(store.vessel.holds.count) Holds)") {
                    BulkCarrierProfileView(
                        holds: store.vessel.holds,
                        selectedIndices: Set(req.selectedHolds),
                        weightsByHold: weightsByHold,
                        trimM: activeStage?.trim ?? (req.initialAft - req.initialFwd)
                    )

                    if !stages.isEmpty {
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 6) {
                                ForEach(Array(stages.enumerated()), id: \.offset) { idx, st in
                                    let lbl = idx == 0 ? "Initial" : (idx == stages.count - 1 ? "S\(idx) Final" : "S\(idx): \(st.holdName ?? "")")
                                    let sel = idx == store.activePourStageIdx
                                    Button(lbl) { store.activePourStageIdx = idx }
                                        .font(.caption2.bold())
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 5)
                                        .background(sel ? Color.accentColor : Color(.tertiarySystemFill), in: Capsule())
                                        .foregroundStyle(sel ? Color.white : Color.primary)
                                }
                            }
                        }
                    }

                    Text("\(s.selectHoldsHint) (\(validSel.count)/\(req.mode))")
                        .font(.caption2)
                        .foregroundStyle(.secondary)

                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 6) {
                            ForEach((0..<store.vessel.holds.count).reversed(), id: \.self) { idx in
                                let h = store.vessel.holds[idx]
                                let selected = req.selectedHolds.contains(idx)
                                Button(h.name) { store.toggleHoldForTrim(idx) }
                                    .font(.caption.bold())
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 7)
                                    .background(selected ? Color.accentColor : Color(.tertiarySystemFill), in: Capsule())
                                    .foregroundStyle(selected ? Color.white : Color.primary)
                            }
                        }
                    }
                }

                // Cargo Source, Drafts, Required Trim & Full 3H Constraints
                MaritimeCard(title: s.initialDraftsTrim) {
                    HStack {
                        Picker("", selection: $store.trimmingRequest.cargoSource) {
                            Text(s.cargoSourceAuto).tag("auto")
                            Text(s.cargoSourceManual).tag("manual")
                            Text(s.cargoSourceMaxDraft).tag("maxdraft")
                        }
                        .pickerStyle(.segmented)
                        .onChange(of: store.trimmingRequest.cargoSource) { _ in store.recomputeAll() }
                    }

                    if req.cargoSource == "auto" {
                        HStack(spacing: 8) {
                            OptDoubleField(title: "Target B/L (mt)", value: $store.vessel.targetCargo, decimals: 1) { store.recomputeAll() }
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Remaining W").font(.caption2).foregroundStyle(.secondary)
                                Text(store.surveyResult.remainingCargo.map { "\(fmtComma($0, 1)) mt" } ?? "Complete Survey")
                                    .font(.subheadline.bold().monospacedDigit())
                                    .foregroundStyle(Color.accentColor)
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                        }
                    } else if req.cargoSource == "manual" {
                        OptDoubleField(title: "Cargo W (mt)", value: $store.trimmingRequest.manualCargoMt, decimals: 1) { store.recomputeAll() }
                    } else {
                        HStack(spacing: 8) {
                            OptDoubleField(title: s.maxMidDraft, value: $store.trimmingRequest.maxMidDraftM, decimals: 2) { store.recomputeAll() }
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Max Cargo (Newton)").font(.caption2).foregroundStyle(.secondary)
                                Text(res.maxDraftRefinedW.map { "\(fmtComma($0, 1)) mt" } ?? "—")
                                    .font(.subheadline.bold().monospacedDigit())
                                    .foregroundStyle(Color.accentColor)
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                        }
                        if let over = res.exceedsBlByMt {
                            AlertBannerView(text: "Max cargo by Loadline exceeds B/L remaining by +\(fmtComma(over, 1)) mt:", isError: false)
                            Picker("", selection: $store.trimmingRequest.maxDraftCapMode) {
                                Text(s.loadToMaxDraft).tag("max")
                                Text(s.limitToBl).tag("bl")
                            }
                            .pickerStyle(.segmented)
                            .onChange(of: store.trimmingRequest.maxDraftCapMode) { _ in store.recomputeAll() }
                        }
                    }

                    HStack(spacing: 8) {
                        DoubleField(title: "AFT (m)", value: $store.trimmingRequest.initialAft, decimals: 3) { store.recomputeAll() }
                        DoubleField(title: "MID (m)", value: $store.trimmingRequest.initialMid, decimals: 3) { store.recomputeAll() }
                        DoubleField(title: "FWD (m)", value: $store.trimmingRequest.initialFwd, decimals: 3) { store.recomputeAll() }
                    }
                    let qmLive = (req.initialAft + req.initialFwd + 6 * req.initialMid) / 8.0
                    HStack {
                        Text("QM \(fmt(qmLive, 3))m • \(fmtTrim(req.initialAft - req.initialFwd))")
                            .font(.caption2)
                            .foregroundStyle(Color.accentColor)
                        Spacer()
                        Button(s.syncFromSurvey) { store.syncTrimDraftsFromSurvey() }
                            .font(.caption2.bold())
                            .maritimeGlassButton()
                    }

                    DoubleField(title: s.requiredTrim, value: $store.trimmingRequest.reqTrimValue, decimals: 2) { store.recomputeAll() }
                    Picker("", selection: $store.trimmingRequest.reqTrimDir) {
                        Text(s.byStern).tag("STERN")
                        Text(s.evenKeel).tag("EVEN")
                        Text(s.byHead).tag("HEAD")
                    }
                    .pickerStyle(.segmented)
                    .onChange(of: store.trimmingRequest.reqTrimDir) { _ in store.recomputeAll() }

                    if req.mode == 3 {
                        Divider()
                        Text(s.constraint3h).font(.caption.bold()).foregroundStyle(Color.accentColor)
                        Picker("", selection: $store.trimmingRequest.constraint3h) {
                            Text(s.equalMid).tag("EQUAL_MID")
                            Text(s.fixedHold).tag("FIXED")
                            Text(s.ratioHold).tag("RATIO")
                        }
                        .pickerStyle(.segmented)
                        .onChange(of: store.trimmingRequest.constraint3h) { _ in store.recomputeAll() }

                        if req.constraint3h == "FIXED" {
                            Picker("", selection: $store.trimmingRequest.fixedSlot) {
                                Text(slotNames[0]).tag(0)
                                Text(slotNames[1]).tag(1)
                                Text(slotNames[2]).tag(2)
                            }
                            .pickerStyle(.segmented)
                            .onChange(of: store.trimmingRequest.fixedSlot) { _ in store.recomputeAll() }

                            DoubleField(
                                title: "Fixed Tonnage for \(slotNames[max(0, min(2, req.fixedSlot))]) (mt)",
                                value: $store.trimmingRequest.fixedWeightMt,
                                decimals: 1
                            ) { store.recomputeAll() }
                        } else if req.constraint3h == "RATIO" {
                            let pairBinding = Binding<String>(
                                get: { "\(store.trimmingRequest.ratioSlotA)-\(store.trimmingRequest.ratioSlotB)" },
                                set: { pair in
                                    let parts = pair.split(separator: "-").compactMap { Int($0) }
                                    if parts.count == 2 {
                                        store.trimmingRequest.ratioSlotA = parts[0]
                                        store.trimmingRequest.ratioSlotB = parts[1]
                                        store.recomputeAll()
                                    }
                                }
                            )
                            Picker("", selection: pairBinding) {
                                Text("\(slotNames[0]):\(slotNames[1])").tag("0-1")
                                Text("\(slotNames[1]):\(slotNames[2])").tag("1-2")
                                Text("\(slotNames[0]):\(slotNames[2])").tag("0-2")
                            }
                            .pickerStyle(.segmented)

                            HStack(spacing: 8) {
                                DoubleField(title: "Ratio \(slotNames[max(0, min(2, req.ratioSlotA))]) (%)", value: $store.trimmingRequest.ratioA, decimals: 1) { store.recomputeAll() }
                                DoubleField(title: "Ratio \(slotNames[max(0, min(2, req.ratioSlotB))]) (%)", value: $store.trimmingRequest.ratioB, decimals: 1) { store.recomputeAll() }
                            }
                        }
                    }
                }

                // Hold Distribution Hero Card (Liquid Glass on iOS 26/27!)
                MaritimeCard(title: "\(s.holdDistribution) (W = \(fmtComma(res.totalCargoMt, 1)) mt)", glass: true) {
                    if !res.valid {
                        AlertBannerView(text: res.error ?? "Invalid trimming parameters", isError: true)
                    } else {
                        ForEach(res.warnings, id: \.self) { w in
                            AlertBannerView(text: w, isError: false)
                        }
                        ForEach(res.allocations) { a in
                            VStack(alignment: .leading, spacing: 4) {
                                HStack {
                                    Text("\(a.name) (LCG \(fmtSigned(a.lcgMid, 2))m)").font(.footnote.bold())
                                    Spacer()
                                    Text("\(fmtComma(a.weightMt, 1)) mt (\(fmt(a.sharePct, 1))%)")
                                        .font(.subheadline.bold().monospacedDigit())
                                        .foregroundStyle(a.weightMt < -0.001 ? .red : .green)
                                }
                                ProgressView(value: min(1.0, max(0.0, a.sharePct / 100.0)))
                                Text("ΔdA \(fmtSigned(a.dA, 3)) | ΔdM \(fmtSigned(a.dM, 3)) | ΔdF \(fmtSigned(a.dF, 3)) | ΔT \(fmtSigned(a.dTrim, 3))m")
                                    .font(.caption2.monospacedDigit())
                                    .foregroundStyle(.secondary)
                            }
                            .padding(8)
                            .background(Color(.tertiarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 10))
                        }
                        Divider()
                        KeyValRow(label: "QM₀ → Mid-QM", value: "\(fmt(res.initQm, 3))m → \(fmt(res.midQm, 3))m")
                        KeyValRow(label: "MTC / TPC / LCF", value: "\(fmt(res.mtcEff, 1)) / \(fmt(res.tpcEff, 2)) / \(fmtSigned(res.lcfMid, 2))m")
                        KeyValRow(label: "ΔTrim Required", value: "\(fmtSigned(res.reqDeltaTrimM, 3)) m")
                        if let rlcg = res.reqLcgMid {
                            KeyValRow(label: "Required Cargo LCG", value: "\(fmtSigned(rlcg, 3)) m")
                        }
                        if let fin = stages.last {
                            Divider()
                            KeyValRow(label: "Final AFT / MID / FWD", value: "\(fmt(fin.da, 2)) / \(fmt(fin.dm, 2)) / \(fmt(fin.df, 2)) m", highlight: true)
                            KeyValRow(label: "Final QM / Trim", value: "\(fmt(fin.qm, 2)) m • \(fmtTrim(fin.trim))", highlight: true)
                        }
                        Button(s.copyTrimReport) {
                            UIPasteboard.general.string = store.generateTrimmingTextReport()
                            store.showToast("Trimming report copied")
                        }
                        .maritimeGlassButton()
                        .frame(maxWidth: .infinity)
                    }
                }

                // Pouring Sequence with ◀/▶ Reorder & Presets
                if res.valid && !stages.isEmpty {
                    MaritimeCard(title: s.pouringSequence) {
                        HStack(spacing: 6) {
                            if req.mode == 2 {
                                Button(s.swapOrder) { store.applyPouringPreset("swap2") }
                                    .font(.caption.bold())
                                    .maritimeGlassButton()
                            } else {
                                Button("F→A") { store.applyPouringPreset("fwd3") }.font(.caption.bold()).maritimeGlassButton().frame(maxWidth: .infinity)
                                Button("A→F") { store.applyPouringPreset("aft3") }.font(.caption.bold()).maritimeGlassButton().frame(maxWidth: .infinity)
                                Button("Mid 1st") { store.applyPouringPreset("mid3") }.font(.caption.bold()).maritimeGlassButton().frame(maxWidth: .infinity)
                            }
                        }

                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 6) {
                                ForEach(Array(req.pouringSequence.enumerated()), id: \.offset) { pos, hIdx in
                                    let hName = store.vessel.holds.indices.contains(hIdx) ? store.vessel.holds[hIdx].name : "H\(hIdx + 1)"
                                    HStack(spacing: 4) {
                                        Text("\(pos + 1). \(hName)").font(.caption2.bold())
                                        Button("◀") { store.movePouringHold(pos: pos, dir: -1) }
                                            .disabled(pos == 0)
                                        Button("▶") { store.movePouringHold(pos: pos, dir: 1) }
                                            .disabled(pos == req.pouringSequence.count - 1)
                                    }
                                    .font(.caption2)
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 5)
                                    .maritimeGlassPill(interactive: true)
                                }
                            }
                        }

                        ForEach(Array(stages.enumerated()), id: \.offset) { idx, st in
                            let sel = idx == store.activePourStageIdx
                            VStack(alignment: .leading, spacing: 4) {
                                HStack {
                                    Text(st.label).font(.footnote.bold())
                                    Spacer()
                                    Text(st.step == 0 ? "Init" : "+\(fmtComma(st.weightMt, 1)) mt")
                                        .font(.footnote.bold().monospacedDigit())
                                        .foregroundStyle(Color.accentColor)
                                }
                                if st.step > 0, let tDa = st.tableDa, let tDf = st.tableDf {
                                    Text("Table: ΔA \(fmtSigned(tDa * dimScale, dimDec)) / ΔF \(fmtSigned(tDf * dimScale, dimDec)) \(dimLbl)/\(fmt(st.unitW, 0))t • Step ΔA \(fmtSigned(st.stepDa, 3)) | ΔM \(fmtSigned(st.stepDm, 3)) | ΔF \(fmtSigned(st.stepDf, 3))m")
                                        .font(.caption2.monospacedDigit())
                                        .foregroundStyle(.secondary)
                                }
                                Text("AFT \(fmt(st.da, 2)) | MID \(fmt(st.dm, 2)) | FWD \(fmt(st.df, 2)) | QM \(fmt(st.qm, 2)) | \(fmtTrim(st.trim))")
                                    .font(.caption.monospacedDigit())
                                if !st.flag.isEmpty {
                                    Text("⚠ \(st.flag)").font(.caption2.bold()).foregroundStyle(.red)
                                }
                            }
                            .padding(10)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(Color(.tertiarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 12))
                            .overlay(
                                RoundedRectangle(cornerRadius: 12)
                                    .stroke(sel ? Color.accentColor : Color.clear, lineWidth: 2)
                            )
                            .onTapGesture { store.activePourStageIdx = idx }
                        }
                    }
                }
            }
            .padding(12)
        }
        .background(Color(.systemGroupedBackground))
    }
}
