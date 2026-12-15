import SwiftUI

struct SurveyView: View {
    @EnvironmentObject var store: MaritimeStore
    @State private var manualStep: Double? = 1.0

    var body: some View {
        let s = store.strings
        let idx = store.activeSurveyStage
        let res = store.surveyResult.stageAt(idx)
        let stageName = idx == 0 ? s.stageInitial : (idx == 1 ? s.stageIntermediate : s.stageFinal)
        let marks = store.vessel.marks
        let hasFwdB = marks.fwdB != nil
        let hasMidB = marks.midB != nil
        let hasAftB = marks.aftB != nil
        let anySetB = hasFwdB || hasMidB || hasAftB

        let globalMarkBinding = Binding<String>(
            get: {
                let sv = store.surveys[idx]
                let usingB = (hasFwdB && sv.fwdMark == "B") || (hasMidB && sv.midMark == "B") || (hasAftB && sv.aftMark == "B")
                return usingB ? "B" : "A"
            },
            set: { sel in
                if sel == "A" {
                    store.surveys[idx].fwdMark = "A"
                    store.surveys[idx].midMark = "A"
                    store.surveys[idx].aftMark = "A"
                } else {
                    store.surveys[idx].fwdMark = hasFwdB ? "B" : "A"
                    store.surveys[idx].midMark = hasMidB ? "B" : "A"
                    store.surveys[idx].aftMark = hasAftB ? "B" : "A"
                }
                store.recomputeAll()
            }
        )

        ScrollView {
            VStack(spacing: 12) {
                // 1. Stage Selector: Initial / Intermediate / Final
                Picker("Stage", selection: $store.activeSurveyStage) {
                    Text(s.stageInitial).tag(0)
                    Text(s.stageIntermediate).tag(1)
                    Text(s.stageFinal).tag(2)
                }
                .pickerStyle(.segmented)

                // 2. Action Buttons: Save Survey | Saved (N)
                HStack(spacing: 10) {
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

                // 3. Dock Water Density & Survey Date Row Card
                MaritimeCard {
                    HStack(spacing: 10) {
                        Image(systemName: "water.waves")
                            .foregroundStyle(.orange)
                            .font(.subheadline.bold())
                        Text(s.dockDensity)
                            .font(.subheadline.weight(.medium))
                        Spacer(minLength: 8)
                        InlineOptDoubleBox(
                            value: $store.surveys[idx].dockDens,
                            placeholder: "1.025",
                            decimals: 4,
                            accentBorder: true
                        ) { store.recomputeAll() }
                        .frame(width: 110)
                    }
                    Divider()
                    HStack(spacing: 10) {
                        Image(systemName: "calendar")
                            .foregroundStyle(Color.accentColor)
                            .font(.subheadline)
                        Text("Survey Date")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                        Spacer(minLength: 8)
                        TextField("YYYY-MM-DD", text: $store.surveys[idx].date)
                            .textFieldStyle(.roundedBorder)
                            .font(.caption.monospacedDigit())
                            .multilineTextAlignment(.trailing)
                            .frame(width: 130)
                            .onChange(of: store.surveys[idx].date) { _ in store.recomputeAll() }
                    }
                }

                // 4. Global Mark Offset Bar (Set A / Set B)
                if anySetB {
                    let enabledNames = [
                        hasFwdB ? "FWD" : nil,
                        hasMidB ? "MID" : nil,
                        hasAftB ? "AFT" : nil
                    ].compactMap { $0 }
                    let missingNames = [
                        !hasFwdB ? "FWD" : nil,
                        !hasMidB ? "MID" : nil,
                        !hasAftB ? "AFT" : nil
                    ].compactMap { $0 }

                    VStack(alignment: .leading, spacing: 4) {
                        HStack(spacing: 10) {
                            Text("Mark offset:")
                                .font(.caption.weight(.medium))
                                .foregroundStyle(.secondary)
                            Picker("Mark Offset", selection: globalMarkBinding) {
                                Text("Set A").tag("A")
                                Text(enabledNames.count == 3 ? "Set B" : "Set B (\(enabledNames.joined(separator: ",")))").tag("B")
                            }
                            .pickerStyle(.segmented)
                        }
                        if !missingNames.isEmpty {
                            Text("Set B enabled for \(enabledNames.joined(separator: ", ")) only (\(missingNames.joined(separator: ", ")) not entered in Vessel Profile).")
                                .font(.caption2)
                                .foregroundStyle(.secondary)
                        }
                    }
                    .padding(.horizontal, 4)
                }

                // 5. Top-Down Ship Hull Draft Input Diagram (PORT — Ship Hull — STBD)
                ShipHullDraftInputView(
                    fp: $store.surveys[idx].fp,
                    fs: $store.surveys[idx].fs,
                    mp: $store.surveys[idx].mp,
                    ms: $store.surveys[idx].ms,
                    ap: $store.surveys[idx].ap,
                    aftStbd: $store.surveys[idx].aftStbd,
                    fwdMark: $store.surveys[idx].fwdMark,
                    midMark: $store.surveys[idx].midMark,
                    aftMark: $store.surveys[idx].aftMark,
                    hasFwdB: hasFwdB,
                    hasMidB: hasMidB,
                    hasAftB: hasAftB,
                    geom: res.geom,
                    portLabel: s.portLabel.uppercased(),
                    stbdLabel: s.stbdLabel.uppercased(),
                    onCommit: { store.recomputeAll() }
                )

                // 6. DRAFTS AT PERPENDICULARS (3-Column Summary Card)
                if let g = res.geom {
                    MaritimeCard(glass: true) {
                        HStack {
                            Label("DRAFTS AT PERPENDICULARS", systemImage: "ruler")
                                .font(.caption2.bold())
                                .foregroundStyle(Color.accentColor)
                            Spacer()
                            Text("LBM \(fmt(g.lbm, 2)) m")
                                .font(.caption2.monospacedDigit())
                                .foregroundStyle(.secondary)
                        }
                        HStack(spacing: 8) {
                            perpColumn(title: "Draft at FP", value: g.fwd, corr: g.fwdCorr)
                            Divider().frame(height: 44)
                            perpColumn(title: "Draft at MP", value: g.mid, corr: g.midCorr)
                            Divider().frame(height: 44)
                            perpColumn(title: "Draft at AP", value: g.aft, corr: g.aftCorr)
                        }
                    }
                }

                // 7. Hydrostatics Mode Strip (Table CSV | Manual)
                MaritimeCard {
                    HStack(spacing: 8) {
                        let tableLabel = store.surveys[idx].hydroMode == "csv"
                            ? "Table (\(store.vessel.hydrostatics.count) rows)\(res.geom.map { " @ \(fmt($0.lookupDraft, 3))m" } ?? "")"
                            : s.hydroManualMode
                        Text(tableLabel)
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                        Spacer(minLength: 4)
                        Picker("", selection: $store.surveys[idx].hydroMode) {
                            Text("Table CSV").tag("csv")
                            Text("Manual").tag("manual")
                        }
                        .pickerStyle(.segmented)
                        .frame(width: 170)
                        .onChange(of: store.surveys[idx].hydroMode) { _ in store.recomputeAll() }
                    }

                    if store.surveys[idx].hydroMode == "manual" {
                        manualHydroEditor(idx: idx, res: res, s: s)
                    }
                }

                // 8. DEDUCTIBLES (Merged Directly Into Survey — Clean Horizontal Rows)
                MaritimeCard(title: "\(s.deductiblesTitle) — \(stageName)") {
                    VStack(spacing: 0) {
                        deductRow(
                            title: "Ballast Water",
                            subtitle: "Total ballast onboard for selected survey",
                            accent: Color.accentColor,
                            value: $store.surveys[idx].deductibles.bw
                        )
                        Divider().padding(.vertical, 6)
                        deductRow(title: "Fresh Water", subtitle: nil, accent: .orange, value: $store.surveys[idx].deductibles.fw)
                        Divider().padding(.vertical, 6)
                        deductRow(title: "Heavy Fuel Oil (HSFO)", subtitle: nil, accent: .orange, value: $store.surveys[idx].deductibles.hsfo)
                        Divider().padding(.vertical, 6)
                        deductRow(title: "Very Low Sulfur Fuel Oil (VLSFO)", subtitle: nil, accent: .orange, value: $store.surveys[idx].deductibles.vlsfo)
                        Divider().padding(.vertical, 6)
                        deductRow(title: "Diesel Oil (LSMGO)", subtitle: nil, accent: .orange, value: $store.surveys[idx].deductibles.lsmgo)
                        Divider().padding(.vertical, 6)
                        deductRow(title: "Lubricating Oil", subtitle: nil, accent: .orange, value: $store.surveys[idx].deductibles.lo)
                        Divider().padding(.vertical, 6)
                        deductRow(
                            title: "Other Deductions",
                            subtitle: "Slops, bilge, stores, etc.",
                            accent: .orange,
                            value: $store.surveys[idx].deductibles.other
                        )
                    }

                    HStack {
                        Text("TOTAL DEDUCTIBLES")
                            .font(.caption.bold())
                            .foregroundStyle(.secondary)
                        Spacer()
                        Text("\(fmtComma(res.deductiblesTotal, 1)) mt")
                            .font(.title3.bold().monospacedDigit())
                            .foregroundStyle(.orange)
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 10)
                    .maritimeGlassSurface(cornerRadius: 14)
                    .padding(.top, 4)
                }

                // 9. DRAFT SURVEY RESULT — ACTIVE STAGE ONLY (Structured Ledger Matching Reference Layout)
                MaritimeCard(title: "\(s.liveSurveyResult) — \(stageName)", glass: true) {
                    if !res.valid {
                        AlertBannerView(text: res.error ?? "Incomplete survey inputs", isError: true)
                    } else if let g = res.geom, let h = res.hydro {
                        let defTag = g.hogSag > 0.001 ? "SAG" : (g.hogSag < -0.001 ? "HOG" : "EVEN")
                        KeyValRow(label: "Hull Deflection (\(defTag))", value: "\(fmt(abs(g.hogSag), 3)) m")

                        sectionBand("TRIM CORRECTIONS")
                        KeyValRow(label: "Mean of Means", value: "\(fmt(g.meanOfMeans, 4)) m")
                        KeyValRow(label: "Quarter Mean (MMM)", value: "\(fmt(g.quarterMean, 4)) m", highlight: true)
                        KeyValRow(label: "Actual Trim", value: "\(fmtSigned(g.trueTrim, 3)) m")
                        KeyValRow(label: "Displacement at Mean Draft", value: "\(fmtComma(h.disp, 1)) mt")
                        KeyValRow(label: "TPC at Mean Draft", value: "\(fmt(h.tpc, 2)) t/cm")
                        KeyValRow(label: "LCF (+Aft / −Fwd)", value: "\(fmtSigned(h.lcfSurvey, 2)) m")
                        KeyValRow(label: "MTC at Mean Draft", value: "\(fmtComma(h.mtcMean, 2)) t·m/cm")
                        KeyValRow(label: "Difference of MTC (±0.50m)", value: "\(fmt(h.dmz, 3)) t·m/cm")
                        KeyValRow(label: "1st Trim Correction", value: "\(fmtSigned(res.firstTrimCorr, 1)) mt")
                        KeyValRow(label: "2nd Trim Correction", value: "\(fmtSigned(res.secondTrimCorr, 1)) mt")
                        KeyValRow(label: "Displacement Corrected for Trim", value: "\(fmtComma(res.trimCorrDisp, 1)) mt")

                        sectionBand("DENSITY CORRECTION")
                        KeyValRow(
                            label: "Density Correction (\(fmt(res.dockDens, 4)) / \(fmt(res.refDens, 3)))",
                            value: "\(fmtSigned(res.densityCorr, 1)) mt"
                        )
                        highlightBandRow(
                            label: "Final Displacement",
                            value: "\(fmtComma(res.correctedDisp, 1)) mt",
                            tint: Color.accentColor
                        )

                        sectionBand("DEDUCTIBLES & DEADWEIGHT")
                        KeyValRow(label: "Lightship", value: "\(fmtComma(store.vessel.lightship, 1)) mt")
                        if let dwt = res.dwt {
                            KeyValRow(label: "Deadweight (DWT)", value: "\(fmtComma(dwt, 1)) mt")
                        }
                        KeyValRow(label: "Total Deductibles", value: "\(fmtComma(res.deductiblesTotal, 1)) mt")
                        highlightBandRow(
                            label: "Net Displacement",
                            value: "\(fmtComma(res.netDisp, 1)) mt",
                            tint: Color.accentColor
                        )

                        HStack(spacing: 8) {
                            Text("Constant")
                                .font(.footnote)
                                .foregroundStyle(.secondary)
                            Spacer()
                            InlineDoubleBox(
                                value: $store.vessel.constant,
                                placeholder: "0.0",
                                unit: "mt",
                                decimals: 1,
                                accentBorder: true
                            ) { store.recomputeAll() }
                            .frame(width: 118)
                        }

                        if let cob = res.cargoOnBoard {
                            highlightBandRow(
                                label: "Cargo on Board (Est.)",
                                value: "\(fmtComma(cob, 1)) mt",
                                tint: .orange
                            )
                        }

                        Button(s.sendToTrimming) {
                            store.sendCurrentSurveyToTrimming()
                        }
                        .maritimeGlassButton(prominent: true)
                        .frame(maxWidth: .infinity)
                        .padding(.top, 6)
                    }
                }
            }
            .padding(12)
        }
        .background(Color(.systemGroupedBackground))
    }

    @ViewBuilder
    private func perpColumn(title: String, value: Double, corr: Double) -> some View {
        VStack(spacing: 3) {
            Text(title)
                .font(.caption2)
                .foregroundStyle(.secondary)
            Text("\(fmt(value, 3)) m")
                .font(.subheadline.bold().monospacedDigit())
            Text("Δ \(fmtSigned(corr, 4))")
                .font(.caption2.monospacedDigit())
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity)
    }

    @ViewBuilder
    private func deductRow(title: String, subtitle: String?, accent: Color, value: Binding<Double>) -> some View {
        HStack(spacing: 10) {
            RoundedRectangle(cornerRadius: 2)
                .fill(accent)
                .frame(width: 3, height: subtitle == nil ? 26 : 36)
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.subheadline.weight(.semibold))
                if let subtitle {
                    Text(subtitle)
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
            }
            Spacer(minLength: 8)
            InlineDoubleBox(value: value, placeholder: "0.0", decimals: 1) { store.recomputeAll() }
                .frame(width: 96)
            Text("mt")
                .font(.caption.weight(.semibold))
                .foregroundStyle(.secondary)
                .frame(width: 22, alignment: .leading)
        }
    }

    @ViewBuilder
    private func sectionBand(_ title: String) -> some View {
        Text(title)
            .font(.caption2.bold())
            .foregroundStyle(.secondary)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 8)
            .padding(.vertical, 5)
            .background(Color(.tertiarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 6, style: .continuous))
            .padding(.top, 4)
    }

    @ViewBuilder
    private func highlightBandRow(label: String, value: String, tint: Color) -> some View {
        HStack {
            Text(label)
                .font(.subheadline.bold())
                .foregroundStyle(tint)
            Spacer(minLength: 8)
            Text(value)
                .font(.subheadline.bold().monospacedDigit())
                .foregroundStyle(tint)
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 8)
        .background(tint.opacity(0.14), in: RoundedRectangle(cornerRadius: 10, style: .continuous))
    }

    @ViewBuilder
    private func manualHydroEditor(idx: Int, res: SurveyStageResult, s: MaritimeStrings) -> some View {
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
    }
}

// MARK: - Top-Down Ship Hull Draft Input Diagram

private struct TopDownShipHullShape: Shape {
    func path(in rect: CGRect) -> Path {
        var p = Path()
        let w = rect.width
        let h = rect.height
        let midX = rect.midX
        let bowY = rect.minY + 4
        let shoulderY = rect.minY + h * 0.22
        let sternCurveY = rect.maxY - h * 0.14
        let sternY = rect.maxY - 4
        let leftX = rect.minX + 6
        let rightX = rect.maxX - 6

        p.move(to: CGPoint(x: midX, y: bowY))
        p.addQuadCurve(to: CGPoint(x: rightX, y: shoulderY), control: CGPoint(x: rightX, y: bowY + h * 0.08))
        p.addLine(to: CGPoint(x: rightX, y: sternCurveY))
        p.addQuadCurve(to: CGPoint(x: rightX - w * 0.18, y: sternY), control: CGPoint(x: rightX, y: sternY))
        p.addLine(to: CGPoint(x: leftX + w * 0.18, y: sternY))
        p.addQuadCurve(to: CGPoint(x: leftX, y: sternCurveY), control: CGPoint(x: leftX, y: sternY))
        p.addLine(to: CGPoint(x: leftX, y: shoulderY))
        p.addQuadCurve(to: CGPoint(x: midX, y: bowY), control: CGPoint(x: leftX, y: bowY + h * 0.08))
        p.closeSubpath()
        return p
    }
}

private struct ShipHullDraftInputView: View {
    @Binding var fp: Double?
    @Binding var fs: Double?
    @Binding var mp: Double?
    @Binding var ms: Double?
    @Binding var ap: Double?
    @Binding var aftStbd: Double?
    @Binding var fwdMark: String
    @Binding var midMark: String
    @Binding var aftMark: String
    let hasFwdB: Bool
    let hasMidB: Bool
    let hasAftB: Bool
    let geom: SurveyGeometry?
    let portLabel: String
    let stbdLabel: String
    var onCommit: () -> Void

    private func obsMean(_ p: Double?, _ s: Double?) -> Double? {
        switch (p, s) {
        case let (a?, b?): return (a + b) / 2.0
        case let (a?, nil): return a
        case let (nil, b?): return b
        default: return nil
        }
    }

    var body: some View {
        MaritimeCard {
            // Column Headers: ◀ PORT | STBD ▶
            HStack {
                Text("◀ \(portLabel)")
                    .font(.caption2.bold())
                    .foregroundStyle(Color.accentColor)
                    .frame(maxWidth: .infinity)
                Spacer().frame(width: 112)
                Text("\(stbdLabel) ▶")
                    .font(.caption2.bold())
                    .foregroundStyle(Color.accentColor)
                    .frame(maxWidth: .infinity)
            }

            // Ship Hull Diagram with 3 Station Rows (FWD / MID / AFT)
            ZStack {
                // Center top-down hull silhouette
                TopDownShipHullShape()
                    .fill(Color.accentColor.opacity(0.08))
                    .overlay(
                        TopDownShipHullShape()
                            .stroke(Color.accentColor.opacity(0.7), lineWidth: 1.6)
                    )
                    .frame(width: 126)
                    .padding(.vertical, 2)

                VStack(spacing: 16) {
                    stationRow(
                        label: "FWD",
                        port: $fp,
                        stbd: $fs,
                        mark: $fwdMark,
                        hasB: hasFwdB,
                        mean: geom?.fwdObs ?? obsMean(fp, fs)
                    )
                    stationRow(
                        label: "MID",
                        port: $mp,
                        stbd: $ms,
                        mark: $midMark,
                        hasB: hasMidB,
                        mean: geom?.midObs ?? obsMean(mp, ms)
                    )
                    stationRow(
                        label: "AFT",
                        port: $ap,
                        stbd: $aftStbd,
                        mark: $aftMark,
                        hasB: hasAftB,
                        mean: geom?.aftObs ?? obsMean(ap, aftStbd)
                    )
                }
                .padding(.top, 28)
                .padding(.bottom, 16)
            }
        }
    }

    @ViewBuilder
    private func stationRow(
        label: String,
        port: Binding<Double?>,
        stbd: Binding<Double?>,
        mark: Binding<String>,
        hasB: Bool,
        mean: Double?
    ) -> some View {
        HStack(spacing: 4) {
            InlineOptDoubleBox(value: port, placeholder: "0.00", unit: "m", decimals: 3, accentBorder: true, onCommit: onCommit)
                .frame(maxWidth: .infinity)

            connectorLine()

            VStack(spacing: 3) {
                Text(label)
                    .font(.caption2.bold())
                    .foregroundStyle(Color.accentColor)
                Text(mean.map { "\(fmt($0, 3)) m" } ?? "—")
                    .font(.caption.bold().monospacedDigit())
                    .lineLimit(1)
                HStack(spacing: 3) {
                    markPill("A", active: mark.wrappedValue != "B", enabled: true) {
                        mark.wrappedValue = "A"
                        onCommit()
                    }
                    markPill("B", active: mark.wrappedValue == "B", enabled: hasB) {
                        if hasB {
                            mark.wrappedValue = "B"
                            onCommit()
                        }
                    }
                }
            }
            .frame(width: 96)

            connectorLine()

            InlineOptDoubleBox(value: stbd, placeholder: "0.00", unit: "m", decimals: 3, accentBorder: true, onCommit: onCommit)
                .frame(maxWidth: .infinity)
        }
    }

    @ViewBuilder
    private func connectorLine() -> some View {
        HStack(spacing: 0) {
            Rectangle()
                .fill(Color.orange.opacity(0.6))
                .frame(width: 10, height: 1.5)
            Circle()
                .fill(Color.accentColor)
                .frame(width: 6, height: 6)
        }
    }

    @ViewBuilder
    private func markPill(_ title: String, active: Bool, enabled: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(.caption2.bold())
                .padding(.horizontal, 7)
                .padding(.vertical, 2)
                .background(
                    active ? Color.accentColor : Color(.tertiarySystemGroupedBackground),
                    in: RoundedRectangle(cornerRadius: 5, style: .continuous)
                )
                .foregroundStyle(active ? Color.white : (enabled ? Color.primary : Color.secondary.opacity(0.45)))
        }
        .buttonStyle(.plain)
        .disabled(!enabled)
    }
}
