import SwiftUI

struct SurveyView: View {
    @EnvironmentObject var store: MaritimeStore

    private var stageIdx: Int { store.activeSurveyStage }
    private var res: SurveyStageResult { store.surveyResult.stageAt(stageIdx) }

    var body: some View {
        let s = store.strings
        ScrollView {
            VStack(spacing: 12) {
                Picker("Stage", selection: $store.activeSurveyStage) {
                    Text(s.stageInitial).tag(0)
                    Text(s.stageIntermediate).tag(1)
                    Text(s.stageFinal).tag(2)
                }
                .pickerStyle(.segmented)

                MaritimeCard(title: s.observedDrafts) {
                    stationRow("FWD", port: $store.surveys[stageIdx].fp, stbd: $store.surveys[stageIdx].fs, mark: $store.surveys[stageIdx].fwdMark)
                    stationRow("MID", port: $store.surveys[stageIdx].mp, stbd: $store.surveys[stageIdx].ms, mark: $store.surveys[stageIdx].midMark)
                    stationRow("AFT", port: $store.surveys[stageIdx].ap, stbd: $store.surveys[stageIdx].aftStbd, mark: $store.surveys[stageIdx].aftMark)
                }

                MaritimeCard(title: s.hydrostatics) {
                    Picker("Hydro Mode", selection: Binding(
                        get: { store.surveys[stageIdx].hydroMode },
                        set: { store.surveys[stageIdx].hydroMode = $0; store.recomputeAll() }
                    )) {
                        Text("Table (CSV)").tag("csv")
                        Text("Manual").tag("manual")
                    }
                    .pickerStyle(.segmented)

                    OptDoubleField(title: s.dockDensity, value: $store.surveys[stageIdx].dockDens) {
                        store.recomputeAll()
                    }

                    if store.surveys[stageIdx].hydroMode == "manual" {
                        HStack(spacing: 8) {
                            OptDoubleField(title: "d₁ (m)", value: $store.surveys[stageIdx].manualHydro.draftLo) { store.recomputeAll() }
                            OptDoubleField(title: "d₂ (m)", value: $store.surveys[stageIdx].manualHydro.draftHi) { store.recomputeAll() }
                        }
                        HStack(spacing: 8) {
                            OptDoubleField(title: "Disp₁", value: $store.surveys[stageIdx].manualHydro.dispLo) { store.recomputeAll() }
                            OptDoubleField(title: "Disp₂", value: $store.surveys[stageIdx].manualHydro.dispHi) { store.recomputeAll() }
                        }
                        HStack(spacing: 8) {
                            OptDoubleField(title: "TPC₁", value: $store.surveys[stageIdx].manualHydro.tpcLo) { store.recomputeAll() }
                            OptDoubleField(title: "TPC₂", value: $store.surveys[stageIdx].manualHydro.tpcHi) { store.recomputeAll() }
                        }
                        HStack(spacing: 8) {
                            OptDoubleField(title: "LCF₁", value: $store.surveys[stageIdx].manualHydro.lcfLo) { store.recomputeAll() }
                            OptDoubleField(title: "LCF₂", value: $store.surveys[stageIdx].manualHydro.lcfHi) { store.recomputeAll() }
                        }
                    }
                }

                MaritimeCard(title: s.deductibles) {
                    HStack(spacing: 8) {
                        DoubleField(title: "BW", value: $store.surveys[stageIdx].deductibles.bw) { store.recomputeAll() }
                        DoubleField(title: "FW", value: $store.surveys[stageIdx].deductibles.fw) { store.recomputeAll() }
                        DoubleField(title: "HSFO", value: $store.surveys[stageIdx].deductibles.hsfo) { store.recomputeAll() }
                    }
                    HStack(spacing: 8) {
                        DoubleField(title: "VLSFO", value: $store.surveys[stageIdx].deductibles.vlsfo) { store.recomputeAll() }
                        DoubleField(title: "LSMGO", value: $store.surveys[stageIdx].deductibles.lsmgo) { store.recomputeAll() }
                        DoubleField(title: "LO", value: $store.surveys[stageIdx].deductibles.lo) { store.recomputeAll() }
                        DoubleField(title: "Other", value: $store.surveys[stageIdx].deductibles.other) { store.recomputeAll() }
                    }
                }

                MaritimeCard(title: s.surveyResult) {
                    if !res.valid {
                        AlertBox(message: res.error ?? "Incomplete survey inputs", isError: true)
                    } else if let g = res.geom, let h = res.hydro {
                        KeyValRow(label: "Quarter Mean (QM)", value: "\(fmt(g.quarterMean, 4)) m")
                        KeyValRow(label: "True Trim", value: "\(fmtSigned(g.trueTrim, 3)) m")
                        KeyValRow(label: "Hog / Sag", value: "\(fmtSigned(g.hogSag, 3)) m")
                        KeyValRow(label: "Disp (\(h.note))", value: "\(fmtComma(h.disp, 2)) mt")
                        KeyValRow(label: "1st Trim (FTC)", value: "\(fmtSigned(res.firstTrimCorr, 2)) mt")
                        KeyValRow(label: "2nd Trim (STC)", value: "\(fmtSigned(res.secondTrimCorr, 2)) mt")
                        KeyValRow(label: "Density Corr", value: "\(fmtSigned(res.densityCorr, 2)) mt")
                        Divider()
                        KeyValRow(label: "Corrected Disp", value: "\(fmtComma(res.correctedDisp, 2)) mt", highlight: true)
                        KeyValRow(label: "Net Disp", value: "\(fmtComma(res.netDisp, 2)) mt", highlight: true)
                        if let cargo = store.surveyResult.loadedCargo {
                            let lbl = store.surveyResult.isDischarging ? s.cargoDischarged : s.cargoLoaded
                            KeyValRow(label: lbl, value: "\(fmtComma(cargo, 2)) mt", highlight: true)
                        }
                        if let rem = store.surveyResult.remainingCargo {
                            KeyValRow(label: s.remainingBl, value: "\(fmtComma(rem, 1)) mt")
                        }
                    }
                }
            }
            .padding(12)
        }
        .background(Color(.systemGroupedBackground))
    }

    @ViewBuilder
    private func stationRow(_ station: String, port: Binding<Double?>, stbd: Binding<Double?>, mark: Binding<String>) -> some View {
        HStack(spacing: 8) {
            OptDoubleField(title: "\(station) Port", value: port) { store.recomputeAll() }
            OptDoubleField(title: "\(station) Stbd", value: stbd) { store.recomputeAll() }
            Picker("", selection: Binding(
                get: { mark.wrappedValue },
                set: { mark.wrappedValue = $0; store.recomputeAll() }
            )) {
                Text("A").tag("A")
                Text("B").tag("B")
            }
            .pickerStyle(.segmented)
            .frame(width: 78)
            .padding(.top, 14)
        }
    }
}
