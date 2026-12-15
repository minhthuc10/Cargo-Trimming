import SwiftUI

struct SurveyView: View {
    @EnvironmentObject var store: MaritimeStore
    @State private var manualStep: Double? = 1.0

    var body: some View {
        let s = store.strings
        let idx = store.activeSurveyStage
        let res = store.surveyResult.stageAt(idx)

        ScrollView {
            VStack(spacing: 12) {
                // Sub-tab: Survey | Deductibles + Save / Saved Archive
                HStack(spacing: 8) {
                    Picker("", selection: $store.surveySubTab) {
                        Text(s.tabSurvey).tag(0)
                        Text(s.tabDeductibles).tag(1)
                    }
                    .pickerStyle(.segmented)

                    Button(s.saveSurvey) {
                        store.saveSurveySheetPresented = true
                    }
                    .font(.caption.bold())
                    .maritimeGlassButton()

                    Button("(\(store.savedSurveys.count))") {
                        store.savedSurveysPresented = true
                    }
                    .font(.caption.bold())
                    .maritimeGlassButton()
                }

                // Stage Selector: Initial / Interm. / Final
                Picker("Stage", selection: $store.activeSurveyStage) {
                    Text(s.stageInitial).tag(0)
                    Text(s.stageIntermediate).tag(1)
                    Text(s.stageFinal).tag(2)
                }
                .pickerStyle(.segmented)

                if store.surveySubTab == 1 {
                    // DEDICATED DEDUCTIBLES VIEW
                    MaritimeCard(title: s.deductiblesTitle) {
                        HStack(spacing: 8) {
                            DoubleField(title: "Ballast Water (BW)", value: $store.surveys[idx].deductibles.bw, decimals: 1) { store.recomputeAll() }
                            DoubleField(title: "Fresh Water (FW)", value: $store.surveys[idx].deductibles.fw, decimals: 1) { store.recomputeAll() }
                        }
                        HStack(spacing: 8) {
                            DoubleField(title: "HSFO", value: $store.surveys[idx].deductibles.hsfo, decimals: 1) { store.recomputeAll() }
                            DoubleField(title: "VLSFO", value: $store.surveys[idx].deductibles.vlsfo, decimals: 1) { store.recomputeAll() }
                            DoubleField(title: "LSMGO", value: $store.surveys[idx].deductibles.lsmgo, decimals: 1) { store.recomputeAll() }
                        }
                        HStack(spacing: 8) {
                            DoubleField(title: "Lube Oil (LO)", value: $store.surveys[idx].deductibles.lo, decimals: 1) { store.recomputeAll() }
                            DoubleField(title: "Other / Slops", value: $store.surveys[idx].deductibles.other, decimals: 1) { store.recomputeAll() }
                            DoubleField(title: "Constant", value: $store.vessel.constant, decimals: 1) { store.recomputeAll() }
                        }
                        Divider()
                        KeyValRow(label: "Total Deductibles", value: "\(fmtComma(res.deductiblesTotal, 2)) mt", highlight: true)
                        if res.valid {
                            KeyValRow(label: s.correctedDisp, value: "\(fmtComma(res.correctedDisp, 2)) mt")
                            KeyValRow(label: s.netDisp, value: "\(fmtComma(res.netDisp, 2)) mt", highlight: true)
                            if let dwt = res.dwt { KeyValRow(label: s.dwtLabel, value: "\(fmtComma(dwt, 2)) mt") }
                            if let cob = res.cargoOnBoard { KeyValRow(label: s.cargoOnBoard, value: "\(fmtComma(cob, 2)) mt", highlight: true) }
                        }
                    }
                } else {
                    // OBSERVED DRAFTS + DATE
                    MaritimeCard(title: s.observedDrafts) {
                        HStack {
                            Text("Date").font(.caption).foregroundStyle(.secondary)
                            TextField("YYYY-MM-DD", text: $store.surveys[idx].date)
                                .textFieldStyle(.roundedBorder)
                                .font(.footnote.monospacedDigit())
                                .onChange(of: store.surveys[idx].date) { _ in store.recomputeAll() }
                        }
                        DraftRow(
                            station: "FWD",
                            port: $store.surveys[idx].fp,
                            stbd: $store.surveys[idx].fs,
                            mark: $store.surveys[idx].fwdMark,
                            strings: s
                        ) { store.recomputeAll() }

                        DraftRow(
                            station: "MID",
                            port: $store.surveys[idx].mp,
                            stbd: $store.surveys[idx].ms,
                            mark: $store.surveys[idx].midMark,
                            strings: s
                        ) { store.recomputeAll() }

                        DraftRow(
                            station: "AFT",
                            port: $store.surveys[idx].ap,
                            stbd: $store.surveys[idx].aftStbd,
                            mark: $store.surveys[idx].aftMark,
                            strings: s
                        ) { store.recomputeAll() }
                    }

                    // PERPENDICULAR CORRECTIONS
                    if let g = res.geom {
                        MaritimeCard(title: "\(s.perpCorrections) (LBM \(fmt(g.lbm, 2))m)") {
                            HStack {
                                Text("Stn").font(.caption2.bold()).frame(width: 38, alignment: .leading)
                                Text(s.meanLabel).font(.caption2.bold()).frame(maxWidth: .infinity)
                                Text("ΔCorr").font(.caption2.bold()).frame(maxWidth: .infinity)
                                Text(s.corrLabel).font(.caption2.bold()).frame(maxWidth: .infinity, alignment: .trailing)
                            }
                            .padding(.vertical, 4)
                            .padding(.horizontal, 6)
                            .background(Color.accentColor.opacity(0.12), in: RoundedRectangle(cornerRadius: 8))

                            perpRow("FWD", g.fwdObs, g.fwdCorr, g.fwd)
                            perpRow("MID", g.midObs, g.midCorr, g.mid)
                            perpRow("AFT", g.aftObs, g.aftCorr, g.aft)
                            Divider()
                            KeyValRow(label: s.apparentTrim, value: "\(fmtSigned(g.apparentTrim, 3)) m")
                            KeyValRow(label: s.trueTrim, value: "\(fmtSigned(g.trueTrim, 3)) m", highlight: true)
                            KeyValRow(label: "Mean of Means (MoM)", value: "\(fmt(g.meanOfMeans, 4)) m")
                            KeyValRow(label: s.quarterMean, value: "\(fmt(g.quarterMean, 4)) m", highlight: true)
                            let defTag = g.hogSag > 0.001 ? "Sag" : (g.hogSag < -0.001 ? "Hog" : "Even")
                            KeyValRow(label: s.hogSag, value: "\(fmtSigned(g.hogSag, 3)) m (\(defTag))")
                            KeyValRow(label: s.lookupDraft, value: "\(fmt(g.lookupDraft, 4)) m")
                        }
                    }

                    // HYDROSTATICS SOURCE (CSV vs 2-BLOCK MANUAL + LCA CONFIRM)
                    MaritimeCard(title: s.hydrostaticsSource) {
                        Picker("", selection: $store.surveys[idx].hydroMode) {
                            Text(s.hydroTableMode).tag("csv")
                            Text(s.hydroManualMode).tag("manual")
                        }
                        .pickerStyle(.segmented)
                        .onChange(of: store.surveys[idx].hydroMode) { _ in store.recomputeAll() }

                        HStack(spacing: 8) {
                            OptDoubleField(title: s.dockDensity, value: $store.surveys[idx].dockDens, decimals: 4) { store.recomputeAll() }
                            DoubleField(title: "Constant (mt)", value: $store.vessel.constant, decimals: 1) { store.recomputeAll() }
                        }

                        if store.surveys[idx].hydroMode == "manual" {
                            let mh = store.surveys[idx].manualHydro
                            let lookupD = res.geom?.lookupDraft
                            Divider()
                            HStack(spacing: 8) {
                                OptDoubleField(title: "Step (m)", value: $manualStep, decimals: 2) {}
                                Button(s.autoFillStep) {
                                    store.autoFillManualHydroBounds(stageIdx: idx, stepM: manualStep ?? 1.0)
                                }
                                .font(.caption.bold())
                                .maritimeGlassButton()
                                .padding(.top, 14)
                            }

                            Text("Block 1: Disp / TPC / LCF @ D = \(fmt(lookupD, 4)) m")
                                .font(.caption.bold())
                                .foregroundStyle(Color.accentColor)

                            Picker("", selection: $store.surveys[idx].manualHydro.lcfType) {
                                Text("LCF (Midship)").tag("lcf")
                                Text("LCA (from AP)").tag("lca")
                            }
                            .pickerStyle(.segmented)
                            .onChange(of: store.surveys[idx].manualHydro.lcfType) { _ in
                                store.surveys[idx].manualHydro.lcaConfirmed = false
                                store.surveys[idx].manualHydro.lcaDismissed = false
                                store.recomputeAll()
                            }

                            HStack(spacing: 8) {
                                OptDoubleField(title: "d₁ (m)", value: $store.surveys[idx].manualHydro.draftLo, decimals: 3) { store.recomputeAll() }
                                OptDoubleField(title: "d₂ (m)", value: $store.surveys[idx].manualHydro.draftHi, decimals: 3) { store.recomputeAll() }
                            }
                            HStack(spacing: 8) {
                                OptDoubleField(title: "Disp₁ (mt)", value: $store.surveys[idx].manualHydro.dispLo, decimals: 2) { store.recomputeAll() }
                                OptDoubleField(title: "Disp₂ (mt)", value: $store.surveys[idx].manualHydro.dispHi, decimals: 2) { store.recomputeAll() }
                            }
                            HStack(spacing: 8) {
                                OptDoubleField(title: "TPC₁", value: $store.surveys[idx].manualHydro.tpcLo, decimals: 2) { store.recomputeAll() }
                                OptDoubleField(title: "TPC₂", value: $store.surveys[idx].manualHydro.tpcHi, decimals: 2) { store.recomputeAll() }
                            }
                            HStack(spacing: 8) {
                                OptDoubleField(title: mh.lcfType == "lca" ? "LCA₁ (AP)" : "LCF₁", value: $store.surveys[idx].manualHydro.lcfLo, decimals: 3) { store.recomputeAll() }
                                OptDoubleField(title: mh.lcfType == "lca" ? "LCA₂ (AP)" : "LCF₂", value: $store.surveys[idx].manualHydro.lcfHi, decimals: 3) { store.recomputeAll() }
                            }

                            let looksLikeLca = store.vessel.lbp > 0 && ((mh.lcfLo ?? 0) >= store.vessel.lbp * 0.25 || (mh.lcfHi ?? 0) >= store.vessel.lbp * 0.25)
                            let needsConfirm = (mh.lcfType == "lca" && !mh.lcaConfirmed) || (mh.lcfType == "lcf" && looksLikeLca && !mh.lcaDismissed)
                            if needsConfirm && mh.lcfLo != nil && mh.lcfHi != nil {
                                AlertBannerView(text: "LCA (from AP) detected. Confirm conversion to Midship LCF = LBP/2 − LCA:", isError: false)
                                HStack(spacing: 8) {
                                    Button("✓ Convert LCA→LCF") {
                                        store.surveys[idx].manualHydro.lcfType = "lca"
                                        store.surveys[idx].manualHydro.lcaConfirmed = true
                                        store.surveys[idx].manualHydro.lcaDismissed = false
                                        store.recomputeAll()
                                    }
                                    .font(.caption.bold())
                                    .maritimeGlassButton(prominent: true)

                                    Button("Keep as LCF") {
                                        store.surveys[idx].manualHydro.lcfType = "lcf"
                                        store.surveys[idx].manualHydro.lcaConfirmed = false
                                        store.surveys[idx].manualHydro.lcaDismissed = true
                                        store.recomputeAll()
                                    }
                                    .font(.caption.bold())
                                    .maritimeGlassButton()
                                }
                            } else if mh.lcaConfirmed || mh.lcaDismissed {
                                HStack {
                                    Text(mh.lcaConfirmed ? "✓ Converting LCA→LCF" : "✓ Keeping raw LCF")
                                        .font(.caption)
                                        .foregroundStyle(Color.accentColor)
                                    Spacer()
                                    Button("Change") {
                                        store.surveys[idx].manualHydro.lcaConfirmed = false
                                        store.surveys[idx].manualHydro.lcaDismissed = false
                                        store.recomputeAll()
                                    }
                                    .font(.caption2.bold())
                                    .maritimeGlassButton()
                                }
                            }

                            Text("Block 2A: MTC @ D + 0.50m (\(fmt(lookupD.map { $0 + 0.5 }, 4)) m)")
                                .font(.caption.bold())
                                .foregroundStyle(Color.accentColor)
                            HStack(spacing: 8) {
                                OptDoubleField(title: "d₁ (+0.5m)", value: $store.surveys[idx].manualHydro.mctPDLo, decimals: 2) { store.recomputeAll() }
                                OptDoubleField(title: "MTC₁ (+0.5m)", value: $store.surveys[idx].manualHydro.mctPVLo, decimals: 1) { store.recomputeAll() }
                            }
                            HStack(spacing: 8) {
                                OptDoubleField(title: "d₂ (+0.5m)", value: $store.surveys[idx].manualHydro.mctPDHi, decimals: 2) { store.recomputeAll() }
                                OptDoubleField(title: "MTC₂ (+0.5m)", value: $store.surveys[idx].manualHydro.mctPVHi, decimals: 1) { store.recomputeAll() }
                            }

                            Text("Block 2B: MTC @ D − 0.50m (\(fmt(lookupD.map { $0 - 0.5 }, 4)) m)")
                                .font(.caption.bold())
                                .foregroundStyle(Color.accentColor)
                            HStack(spacing: 8) {
                                OptDoubleField(title: "d₁ (−0.5m)", value: $store.surveys[idx].manualHydro.mctMDLo, decimals: 2) { store.recomputeAll() }
                                OptDoubleField(title: "MTC₁ (−0.5m)", value: $store.surveys[idx].manualHydro.mctMVLo, decimals: 1) { store.recomputeAll() }
                            }
                            HStack(spacing: 8) {
                                OptDoubleField(title: "d₂ (−0.5m)", value: $store.surveys[idx].manualHydro.mctMDHi, decimals: 2) { store.recomputeAll() }
                                OptDoubleField(title: "MTC₂ (−0.5m)", value: $store.surveys[idx].manualHydro.mctMVHi, decimals: 1) { store.recomputeAll() }
                            }

                            if let h = res.hydro {
                                Text("Interp: Disp \(fmtComma(h.disp, 1)) | TPC \(fmt(h.tpc, 2)) | LCF \(fmtSigned(h.lcfSurvey, 2))m | dM/dZ \(fmt(h.dmz, 2))")
                                    .font(.caption2.weight(.semibold))
                                    .foregroundStyle(Color.accentColor)
                            }
                        }
                    }

                    // LIVE RESULT HERO CARD (Liquid Glass on iOS 26/27!)
                    MaritimeCard(title: s.liveSurveyResult, glass: true) {
                        Picker("", selection: $store.comparePair) {
                            Text(s.compareInitFinal).tag("0-2")
                            Text(s.compareInitInter).tag("0-1")
                        }
                        .pickerStyle(.segmented)
                        .onChange(of: store.comparePair) { _ in store.recomputeAll() }

                        if !res.valid {
                            AlertBannerView(text: res.error ?? "Incomplete inputs", isError: true)
                        } else if let h = res.hydro {
                            KeyValRow(label: "Table Disp (\(h.note))", value: "\(fmtComma(h.disp, 2)) mt")
                            KeyValRow(label: "TPC / LCF / dM/dZ", value: "\(fmt(h.tpc, 2)) / \(fmtSigned(h.lcfSurvey, 2))m / \(fmt(h.dmz, 2))")
                            KeyValRow(label: s.firstTrimCorr, value: "\(fmtSigned(res.firstTrimCorr, 2)) mt")
                            KeyValRow(label: s.secondTrimCorr, value: "\(fmtSigned(res.secondTrimCorr, 2)) mt")
                            KeyValRow(label: s.densityCorr, value: "\(fmtSigned(res.densityCorr, 2)) mt")
                            KeyValRow(label: "Deductibles", value: "−\(fmtComma(res.deductiblesTotal, 2)) mt")
                            Divider()
                            KeyValRow(label: s.correctedDisp, value: "\(fmtComma(res.correctedDisp, 2)) mt", highlight: true)
                            KeyValRow(label: s.netDisp, value: "\(fmtComma(res.netDisp, 2)) mt", highlight: true)
                            if let dwt = res.dwt { KeyValRow(label: s.dwtLabel, value: "\(fmtComma(dwt, 2)) mt") }
                            if let cob = res.cargoOnBoard { KeyValRow(label: s.cargoOnBoard, value: "\(fmtComma(cob, 2)) mt") }
                            if let loaded = store.surveyResult.loadedCargo {
                                let lbl = store.surveyResult.isDischarging ? s.cargoDischarged : s.cargoLoaded
                                KeyValRow(label: "\(lbl) (\(store.surveyResult.sourceLabel))", value: "\(fmtComma(loaded, 2)) mt", highlight: true)
                            }
                            if let rem = store.surveyResult.remainingCargo {
                                KeyValRow(label: s.remainingBl, value: "\(fmtComma(rem, 1)) mt")
                            }
                            Button(s.sendToTrimming) {
                                store.sendCurrentSurveyToTrimming()
                            }
                            .maritimeGlassButton(prominent: true)
                            .frame(maxWidth: .infinity)
                            .padding(.top, 4)
                        }
                    }
                }
            }
            .padding(12)
        }
        .background(Color(.systemGroupedBackground))
    }

    @ViewBuilder
    private func perpRow(_ stn: String, _ obs: Double, _ corr: Double, _ res: Double) -> some View {
        HStack {
            Text(stn).font(.caption.bold()).frame(width: 38, alignment: .leading)
            Text("\(fmt(obs, 3))m").font(.caption.monospacedDigit()).frame(maxWidth: .infinity)
            Text("\(fmtSigned(corr, 4))m").font(.caption.monospacedDigit()).frame(maxWidth: .infinity)
            Text("\(fmt(res, 3))m").font(.caption.bold().monospacedDigit()).foregroundStyle(Color.accentColor).frame(maxWidth: .infinity, alignment: .trailing)
        }
        .padding(.horizontal, 6)
    }
}

private struct DraftRow: View {
    let station: String
    @Binding var port: Double?
    @Binding var stbd: Double?
    @Binding var mark: String
    let strings: MaritimeStrings
    var onCommit: () -> Void

    var body: some View {
        HStack(spacing: 8) {
            OptDoubleField(title: "\(station) \(strings.portLabel)", value: $port, decimals: 3, onCommit: onCommit)
            OptDoubleField(title: "\(station) \(strings.stbdLabel)", value: $stbd, decimals: 3, onCommit: onCommit)
            VStack(alignment: .leading, spacing: 2) {
                Text("Set").font(.caption2).foregroundStyle(.secondary)
                Picker("", selection: $mark) {
                    Text("A").tag("A")
                    Text("B").tag("B")
                }
                .pickerStyle(.segmented)
                .frame(width: 68)
                .onChange(of: mark) { _ in onCommit() }
            }
        }
    }
}
