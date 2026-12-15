import SwiftUI
import UIKit

struct LoadableView: View {
    @EnvironmentObject var store: MaritimeStore

    var body: some View {
        let s = store.strings
        let res = store.loadableResult

        ScrollView {
            VStack(spacing: 12) {
                Picker("", selection: $store.loadableSubTab) {
                    Text(s.tabLoadable).tag(0)
                    Text(s.tabRob).tag(1)
                }
                .pickerStyle(.segmented)

                if store.loadableSubTab == 1 {
                    RobSummarySection()
                } else {
                    // Hero Max Loadable Result (Liquid Glass on iOS 26/27!)
                    MaritimeCard(title: s.maxLoadableCargo, glass: true) {
                        if !res.valid {
                            AlertBannerView(text: res.error ?? "Invalid loadable inputs", isError: true)
                        } else {
                            HStack(alignment: .firstTextBaseline) {
                                Text("\(fmtComma(res.wLoadable, 1)) MT")
                                    .font(.title.bold().monospacedDigit())
                                    .foregroundStyle(.green)
                                Spacer()
                                Button(s.copyLoadableReport) {
                                    UIPasteboard.general.string = store.generateLoadableTextReport()
                                    store.showToast("Loadable report copied")
                                }
                                .font(.caption2.bold())
                                .maritimeGlassButton()
                            }
                            if let gov = res.governing {
                                Text("\(s.governingLimit): \(gov.label)")
                                    .font(.caption.bold())
                                    .foregroundStyle(Color.accentColor)
                                Text(gov.detail).font(.caption2).foregroundStyle(.secondary)
                            }
                            Divider()
                            KeyValRow(label: "Sea + Port = Total", value: "\(fmt(res.seaDays, 2))d + \(fmt(res.inportDays, 1))d = \(fmt(res.totalDays, 2))d")
                            KeyValRow(label: "Fuel (HS/VL/MGO)", value: "\(fmt(res.totHsfo, 1)) / \(fmt(res.totVlsfo, 1)) / \(fmt(res.totMgo, 1)) mt")
                            KeyValRow(label: "FW Cons − Made = Net", value: "\(fmt(res.totFwCons, 1)) − \(fmt(res.totFwMade, 1)) = \(fmtSigned(res.totFwNet, 1)) mt")
                            KeyValRow(label: "Est. Dep / Arr Draft", value: "\(fmt(res.estDepDraft, 2)) m / \(fmt(res.estArrDraft, 2)) m")
                            if let fill = res.cubicFillPct {
                                KeyValRow(label: "Cubic Fill (\(fmtComma(res.wCubic, 0)) mt)", value: "\(fmt(fill, 1))%")
                            }
                            if res.marginMt > 0 {
                                KeyValRow(label: "Safety Margin", value: "−\(fmtComma(res.marginMt, 1)) mt")
                            }
                            ForEach(res.robWarnings, id: \.self) { AlertBannerView(text: $0, isError: false) }
                            ForEach(res.robOverrideWarnings, id: \.self) { AlertBannerView(text: $0, isError: false) }

                            Button(s.applyAsTargetBl) { store.applyLoadableAsTargetCargo() }
                                .maritimeGlassButton(prominent: true)
                                .frame(maxWidth: .infinity)
                        }
                    }

                    // All Constraints Comparison
                    if res.valid && !res.constraints.isEmpty {
                        MaritimeCard(title: s.allConstraints) {
                            ForEach(res.constraints) { c in
                                let isGov = res.governing?.id == c.id
                                VStack(alignment: .leading, spacing: 2) {
                                    HStack {
                                        Text((isGov ? "★ " : "") + c.label)
                                            .font(.caption.weight(isGov ? .bold : .semibold))
                                            .foregroundStyle(isGov ? Color.accentColor : Color.primary)
                                        Spacer()
                                        Text("\(fmtComma(c.maxCargoMt, 1)) mt")
                                            .font(.caption.bold().monospacedDigit())
                                    }
                                    Text(c.detail).font(.caption2).foregroundStyle(.secondary)
                                }
                                .padding(8)
                                .background(isGov ? Color.accentColor.opacity(0.14) : Color(.tertiarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 10))
                            }
                        }
                    }

                    // Starting ROB
                    MaritimeCard(title: s.startRob) {
                        HStack(spacing: 8) {
                            Button(s.pullFromSurvey) { store.pullRobFromSurvey() }.font(.caption.bold()).maritimeGlassButton().frame(maxWidth: .infinity)
                            Button(s.autoFillMinRob) { store.autoFillMinRob() }.font(.caption.bold()).maritimeGlassButton(prominent: true).frame(maxWidth: .infinity)
                        }
                        HStack(spacing: 6) {
                            DoubleField(title: "HSFO", value: $store.loadableRequest.robHsfo, decimals: 1) { store.recomputeAll() }
                            DoubleField(title: "VLSFO", value: $store.loadableRequest.robVlsfo, decimals: 1) { store.recomputeAll() }
                            DoubleField(title: "LSMGO", value: $store.loadableRequest.robMgo, decimals: 1) { store.recomputeAll() }
                        }
                        HStack(spacing: 6) {
                            DoubleField(title: "FW", value: $store.loadableRequest.robFw, decimals: 1) { store.recomputeAll() }
                            DoubleField(title: "BW", value: $store.loadableRequest.robBw, decimals: 0) { store.recomputeAll() }
                            DoubleField(title: "LO", value: $store.loadableRequest.robLo, decimals: 1) { store.recomputeAll() }
                        }
                        HStack(spacing: 8) {
                            DoubleField(title: "Other", value: $store.loadableRequest.robOther, decimals: 1) { store.recomputeAll() }
                            DoubleField(title: s.reserveDays, value: $store.loadableRequest.reserveDays, decimals: 1) { store.recomputeAll() }
                        }
                        Text("Min Start ROB: HSFO \(fmt(res.reqStartRob.hsfo, 1)) | VLSFO \(fmt(res.reqStartRob.vlsfo, 1)) | MGO \(fmt(res.reqStartRob.mgo, 1)) | FW \(fmt(res.reqStartRob.fw, 1)) mt")
                            .font(.caption2)
                            .foregroundStyle(Color.accentColor)
                    }

                    // Multi-Port Itinerary
                    let allCollapsed = !store.loadableRequest.ports.isEmpty && store.collapsedPortIndices.count >= store.loadableRequest.ports.count
                    MaritimeCard(title: s.voyagePorts) {
                        HStack(spacing: 8) {
                            Button(allCollapsed ? s.showAll : s.hideAll) { store.toggleAllPortsCollapsed() }
                                .font(.caption.bold())
                                .maritimeGlassButton()
                                .frame(maxWidth: .infinity)
                            Button(s.addPort) { store.addPort() }
                                .font(.caption.bold())
                                .maritimeGlassButton(prominent: true)
                                .frame(maxWidth: .infinity)
                        }

                        ForEach(store.loadableRequest.ports.indices, id: \.self) { idx in
                            PortEditorCard(idx: idx)
                        }
                    }

                    // Cubic Capacity & Safety Margin
                    MaritimeCard(title: s.cubicCapacity) {
                        Toggle("Enable Cubic Capacity Limit", isOn: $store.loadableRequest.cubicEnabled)
                            .onChange(of: store.loadableRequest.cubicEnabled) { _ in store.recomputeAll() }

                        if store.loadableRequest.cubicEnabled {
                            Picker("", selection: $store.loadableRequest.sfMode) {
                                Text("Common SF").tag("common")
                                Text("Per-Hold SF").tag("perhold")
                            }
                            .pickerStyle(.segmented)
                            .onChange(of: store.loadableRequest.sfMode) { _ in store.recomputeAll() }

                            Picker("", selection: $store.loadableRequest.sfUnit) {
                                Text("m³/mt").tag("m3mt")
                                Text("ft³/LT").tag("ft3lt")
                                Text("t/m³").tag("dens")
                            }
                            .pickerStyle(.segmented)
                            .onChange(of: store.loadableRequest.sfUnit) { _ in store.recomputeAll() }

                            HStack(spacing: 8) {
                                if store.loadableRequest.sfMode == "common" {
                                    DoubleField(title: s.stowageFactor, value: $store.loadableRequest.commonSf, decimals: 3) { store.recomputeAll() }
                                }
                                DoubleField(title: "Broken Stow %", value: $store.loadableRequest.brokenStowPct, decimals: 1) { store.recomputeAll() }
                            }

                            ForEach(Array(res.holdRows.enumerated()), id: \.offset) { hIdx, hr in
                                HStack(spacing: 6) {
                                    Toggle("", isOn: Binding(
                                        get: { hIdx < store.loadableRequest.holdEnabled.count ? store.loadableRequest.holdEnabled[hIdx] : true },
                                        set: { val in
                                            while store.loadableRequest.holdEnabled.count <= hIdx { store.loadableRequest.holdEnabled.append(true) }
                                            store.loadableRequest.holdEnabled[hIdx] = val
                                            store.recomputeAll()
                                        }
                                    ))
                                    .labelsHidden()
                                    Text(hr.name).font(.caption.bold()).frame(width: 36, alignment: .leading)
                                    if store.loadableRequest.sfMode == "perhold" {
                                        DoubleField(
                                            title: "SF",
                                            value: Binding(
                                                get: { hIdx < store.loadableRequest.holdSf.count ? store.loadableRequest.holdSf[hIdx] : store.loadableRequest.commonSf },
                                                set: { v in
                                                    while store.loadableRequest.holdSf.count <= hIdx { store.loadableRequest.holdSf.append(store.loadableRequest.commonSf) }
                                                    store.loadableRequest.holdSf[hIdx] = v
                                                }
                                            ),
                                            decimals: 3
                                        ) { store.recomputeAll() }
                                    } else {
                                        Text("\(fmtComma(hr.capM3, 0)) m³").font(.caption2).foregroundStyle(.secondary)
                                    }
                                    Spacer()
                                    Text("Share \(fmtComma(hr.shareMt, 0))t")
                                        .font(.caption2.bold().monospacedDigit())
                                        .foregroundStyle(Color.accentColor)
                                }
                            }
                            Divider()
                        }

                        HStack(spacing: 8) {
                            Picker("", selection: $store.loadableRequest.marginMode) {
                                Text("MT").tag("mt")
                                Text("%").tag("pct")
                            }
                            .pickerStyle(.segmented)
                            .frame(width: 110)
                            .onChange(of: store.loadableRequest.marginMode) { _ in store.recomputeAll() }

                            DoubleField(title: "\(s.safetyMargin) (\(store.loadableRequest.marginMode))", value: $store.loadableRequest.marginVal, decimals: 1) { store.recomputeAll() }
                        }
                    }
                }
            }
            .padding(12)
        }
        .background(Color(.systemGroupedBackground))
    }
}

private struct PortEditorCard: View {
    @EnvironmentObject var store: MaritimeStore
    let idx: Int
    @State private var ratesOpen = false

    var body: some View {
        let p = store.loadableRequest.ports[idx]
        let pr = idx < store.loadableResult.portResults.count ? store.loadableResult.portResults[idx] : nil
        let collapsed = store.collapsedPortIndices.contains(idx)

        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 6) {
                TextField("Port Name", text: $store.loadableRequest.ports[idx].name)
                    .textFieldStyle(.roundedBorder)
                    .font(.footnote.bold())
                    .onChange(of: store.loadableRequest.ports[idx].name) { _ in store.recomputeAll() }

                Button(collapsed ? "▸" : "▾") { store.togglePortCollapsed(idx) }.maritimeGlassButton()
                if idx > 0 { Button("▲") { store.movePort(at: idx, dir: -1) }.maritimeGlassButton() }
                if idx < store.loadableRequest.ports.count - 1 { Button("▼") { store.movePort(at: idx, dir: 1) }.maritimeGlassButton() }
                if store.loadableRequest.ports.count > 2 {
                    Button(role: .destructive) { store.removePort(at: idx) } label: { Image(systemName: "xmark") }.maritimeGlassButton()
                }
            }

            if collapsed {
                Text("\(p.role.uppercased()) • Draft \(p.draftEnabled ? "\(fmt(p.maxDraft, 2))m" : "Off") • ROB Arr \(fmtComma(pr?.arrRob.total, 0)) / Dep \(fmtComma(pr?.depRob.total, 0)) mt")
                    .font(.caption2.weight(.semibold))
                    .foregroundStyle(Color.accentColor)
            } else {
                Picker("Role", selection: $store.loadableRequest.ports[idx].role) {
                    if idx == 0 {
                        Text("Start").tag("pass")
                        Text("Load").tag("load")
                        Text("Fixed").tag("load_fixed")
                    } else {
                        Text("Load").tag("load")
                        Text("Fixed").tag("load_fixed")
                        Text("Pass").tag("pass")
                        Text("Disch").tag("disch")
                    }
                }
                .pickerStyle(.segmented)
                .onChange(of: store.loadableRequest.ports[idx].role) { _ in store.recomputeAll() }

                if p.role == "load_fixed" || p.role == "disch" {
                    DoubleField(
                        title: p.role == "disch" ? "Disch Tonnage (0 = All)" : "Fixed Load (mt)",
                        value: $store.loadableRequest.ports[idx].fixedCargo,
                        decimals: 1
                    ) { store.recomputeAll() }
                }

                if idx > 0 {
                    HStack(spacing: 8) {
                        DoubleField(title: "Dist Out (NM)", value: $store.loadableRequest.ports[idx].distOut, decimals: 0) { store.recomputeAll() }
                        DoubleField(title: "Speed Out (kn)", value: $store.loadableRequest.ports[idx].spdOut, decimals: 1) { store.recomputeAll() }
                    }
                    HStack(spacing: 8) {
                        DoubleField(title: "Dist ECA (NM)", value: $store.loadableRequest.ports[idx].distEca, decimals: 0) { store.recomputeAll() }
                        DoubleField(title: "Speed ECA (kn)", value: $store.loadableRequest.ports[idx].spdIn, decimals: 1) { store.recomputeAll() }
                    }
                    HStack(spacing: 6) {
                        DoubleField(title: "Port Days", value: $store.loadableRequest.ports[idx].inportDays, decimals: 1) { store.recomputeAll() }
                        DoubleField(title: "Bunk HSFO", value: $store.loadableRequest.ports[idx].bunkHsfo, decimals: 0) { store.recomputeAll() }
                        DoubleField(title: "Bunk VLSFO", value: $store.loadableRequest.ports[idx].bunkVlsfo, decimals: 0) { store.recomputeAll() }
                    }
                    HStack(spacing: 8) {
                        DoubleField(title: "Bunk MGO", value: $store.loadableRequest.ports[idx].bunkMgo, decimals: 0) { store.recomputeAll() }
                        DoubleField(title: "Supply FW", value: $store.loadableRequest.ports[idx].supplyFw, decimals: 0) { store.recomputeAll() }
                    }

                    DisclosureGroup("Fuel/FW Rates (15) & BW/LO/Other", isExpanded: $ratesOpen) {
                        VStack(alignment: .leading, spacing: 6) {
                            Text("Outside ECA (mt/d)").font(.caption2.bold()).foregroundStyle(Color.accentColor)
                            HStack(spacing: 6) {
                                DoubleField(title: "HSFO", value: $store.loadableRequest.ports[idx].rates.outHsfo, decimals: 1) { store.recomputeAll() }
                                DoubleField(title: "VLSFO", value: $store.loadableRequest.ports[idx].rates.outVlsfo, decimals: 1) { store.recomputeAll() }
                                DoubleField(title: "MGO", value: $store.loadableRequest.ports[idx].rates.outMgo, decimals: 1) { store.recomputeAll() }
                            }
                            HStack(spacing: 8) {
                                DoubleField(title: "FW Cons/d", value: $store.loadableRequest.ports[idx].rates.outFw, decimals: 1) { store.recomputeAll() }
                                DoubleField(title: "FW Made/d", value: $store.loadableRequest.ports[idx].rates.madeOutFw, decimals: 1) { store.recomputeAll() }
                            }
                            Text("Inside ECA (mt/d)").font(.caption2.bold()).foregroundStyle(Color.accentColor)
                            HStack(spacing: 6) {
                                DoubleField(title: "HSFO", value: $store.loadableRequest.ports[idx].rates.ecaHsfo, decimals: 1) { store.recomputeAll() }
                                DoubleField(title: "VLSFO", value: $store.loadableRequest.ports[idx].rates.ecaVlsfo, decimals: 1) { store.recomputeAll() }
                                DoubleField(title: "MGO", value: $store.loadableRequest.ports[idx].rates.ecaMgo, decimals: 1) { store.recomputeAll() }
                            }
                            HStack(spacing: 8) {
                                DoubleField(title: "FW Cons/d", value: $store.loadableRequest.ports[idx].rates.ecaFw, decimals: 1) { store.recomputeAll() }
                                DoubleField(title: "FW Made/d", value: $store.loadableRequest.ports[idx].rates.madeEcaFw, decimals: 1) { store.recomputeAll() }
                            }
                            Text("In-Port (mt/d)").font(.caption2.bold()).foregroundStyle(Color.accentColor)
                            HStack(spacing: 6) {
                                DoubleField(title: "HSFO", value: $store.loadableRequest.ports[idx].rates.portHsfo, decimals: 1) { store.recomputeAll() }
                                DoubleField(title: "VLSFO", value: $store.loadableRequest.ports[idx].rates.portVlsfo, decimals: 1) { store.recomputeAll() }
                                DoubleField(title: "MGO", value: $store.loadableRequest.ports[idx].rates.portMgo, decimals: 1) { store.recomputeAll() }
                            }
                            HStack(spacing: 8) {
                                DoubleField(title: "FW Cons/d", value: $store.loadableRequest.ports[idx].rates.portFw, decimals: 1) { store.recomputeAll() }
                                DoubleField(title: "FW Made/d", value: $store.loadableRequest.ports[idx].rates.madePortFw, decimals: 1) { store.recomputeAll() }
                            }
                            Text("Port Ballast / LO / Other (MT)").font(.caption2.bold()).foregroundStyle(Color.accentColor)
                            HStack(spacing: 8) {
                                OptDoubleField(title: "Arr BW", value: $store.loadableRequest.ports[idx].arrBw, decimals: 0) { store.recomputeAll() }
                                OptDoubleField(title: "Dep BW", value: $store.loadableRequest.ports[idx].depBw, decimals: 0) { store.recomputeAll() }
                            }
                            HStack(spacing: 8) {
                                OptDoubleField(title: "Arr LO", value: $store.loadableRequest.ports[idx].arrLo, decimals: 1) { store.recomputeAll() }
                                OptDoubleField(title: "Dep LO", value: $store.loadableRequest.ports[idx].depLo, decimals: 1) { store.recomputeAll() }
                            }
                            HStack(spacing: 8) {
                                OptDoubleField(title: "Arr Other", value: $store.loadableRequest.ports[idx].arrOther, decimals: 1) { store.recomputeAll() }
                                OptDoubleField(title: "Dep Other", value: $store.loadableRequest.ports[idx].depOther, decimals: 1) { store.recomputeAll() }
                            }
                            Button("↺ Reset Port to Blank") { store.resetPortBlank(at: idx) }
                                .font(.caption2.bold())
                                .maritimeGlassButton()
                        }
                        .padding(.top, 4)
                    }
                    .font(.caption.bold())
                }

                Toggle("Draft / Loadline Limit", isOn: $store.loadableRequest.ports[idx].draftEnabled)
                    .font(.caption.weight(.semibold))
                    .onChange(of: store.loadableRequest.ports[idx].draftEnabled) { _ in store.recomputeAll() }

                if p.draftEnabled {
                    HStack(spacing: 6) {
                        if let ll = store.vessel.llSummer {
                            Button("Sum \(fmt(ll, 2))") {
                                store.loadableRequest.ports[idx].maxDraft = ll
                                store.loadableRequest.ports[idx].dwaMode = "seall"
                                store.recomputeAll()
                            }.font(.caption2.bold()).maritimeGlassButton()
                        }
                        if let ll = store.vessel.llTropical {
                            Button("Trop \(fmt(ll, 2))") {
                                store.loadableRequest.ports[idx].maxDraft = ll
                                store.loadableRequest.ports[idx].dwaMode = "seall"
                                store.recomputeAll()
                            }.font(.caption2.bold()).maritimeGlassButton()
                        }
                        if let ll = store.vessel.llWinter {
                            Button("Win \(fmt(ll, 2))") {
                                store.loadableRequest.ports[idx].maxDraft = ll
                                store.loadableRequest.ports[idx].dwaMode = "seall"
                                store.recomputeAll()
                            }.font(.caption2.bold()).maritimeGlassButton()
                        }
                    }
                    HStack(spacing: 6) {
                        OptDoubleField(title: "Max D (m)", value: $store.loadableRequest.ports[idx].maxDraft, decimals: 2) { store.recomputeAll() }
                        OptDoubleField(title: "Density", value: $store.loadableRequest.ports[idx].dens, decimals: 4) { store.recomputeAll() }
                        DoubleField(title: "Sag (m)", value: $store.loadableRequest.ports[idx].sag, decimals: 3) { store.recomputeAll() }
                    }
                    Picker("", selection: $store.loadableRequest.ports[idx].dwaMode) {
                        Text("Strict Berth").tag("berth")
                        Text("Sea Loadline + DWA").tag("seall")
                    }
                    .pickerStyle(.segmented)
                    .onChange(of: store.loadableRequest.ports[idx].dwaMode) { _ in store.recomputeAll() }
                }

                if let pr {
                    Text("ROB Arr \(fmtComma(pr.arrRob.total, 0)) / Dep \(fmtComma(pr.depRob.total, 0)) mt • Draft \(fmt(pr.estArrDraft, 2)) → \(fmt(pr.estDepDraft, 2)) m\(pr.dwaM > 0.001 ? " • DWA +\(fmt(pr.dwaM * 1000, 0))mm" : "")")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
            }
        }
        .padding(10)
        .background(Color(.tertiarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 12))
    }
}

private struct RobSummarySection: View {
    @EnvironmentObject var store: MaritimeStore

    var body: some View {
        let s = store.strings
        let res = store.loadableResult
        let ovCount = store.loadableRequest.ports.reduce(0) { $0 + $1.robOverrides.count }

        VStack(spacing: 12) {
            HStack(spacing: 6) {
                Button(s.autoFillMinRob) { store.autoFillMinRob() }.font(.caption2.bold()).maritimeGlassButton(prominent: true).frame(maxWidth: .infinity)
                Button("\(s.resetRobEdits) (\(ovCount))") { store.clearAllRobOverrides() }.font(.caption2.bold()).maritimeGlassButton().disabled(ovCount == 0).frame(maxWidth: .infinity)
                Button(s.copyLoadableReport) {
                    UIPasteboard.general.string = store.generateLoadableTextReport()
                    store.showToast("Loadable report copied")
                }.font(.caption2.bold()).maritimeGlassButton().frame(maxWidth: .infinity)
            }

            MaritimeCard(title: "\(s.tabRob) (Arrival & Departure)") {
                ScrollView(.horizontal, showsIndicators: true) {
                    VStack(alignment: .leading, spacing: 0) {
                        HStack(spacing: 8) {
                            robCell("Port / Stage", 108, true)
                            robCell("HSFO", 50, true)
                            robCell("VLSFO", 52, true)
                            robCell("MGO", 48, true)
                            robCell("FW", 46, true)
                            robCell("BW", 54, true)
                            robCell("LO", 44, true)
                            robCell("Other", 48, true)
                            robCell("Total", 64, true)
                            robCell("Dens", 52, true)
                            robCell("Cargo", 68, true)
                            robCell("Disp", 70, true)
                            robCell("Draft", 52, true)
                        }
                        .padding(.vertical, 6)
                        .padding(.horizontal, 6)
                        .background(Color.accentColor.opacity(0.14))

                        ForEach(res.portResults) { pr in
                            if !pr.isStart {
                                robRow("\(pr.name) Arr", pr.arrRob, pr.arrDens, pr.arrCargo, pr.arrDisp, pr.estArrDraft, shaded: false)
                                Divider()
                            }
                            robRow("\(pr.name) Dep", pr.depRob, pr.depDens, pr.depCargo, pr.depDisp, pr.estDepDraft, shaded: true)
                            Divider()
                        }
                    }
                }
            }

            MaritimeCard(title: "Inline ROB / Draft / Disp / Cargo Overrides") {
                ForEach(store.loadableRequest.ports.indices, id: \.self) { idx in
                    PortOverrideEditor(idx: idx)
                }
            }
        }
    }

    @ViewBuilder
    private func robRow(_ title: String, _ rob: RobSnapshot, _ dens: Double, _ cargo: Double, _ disp: Double, _ draft: Double?, shaded: Bool) -> some View {
        HStack(spacing: 8) {
            robCell(title, 108, true)
            robCell(fmt(rob.hsfo, 1), 50)
            robCell(fmt(rob.vlsfo, 1), 52)
            robCell(fmt(rob.mgo, 1), 48)
            robCell(fmt(rob.fw, 1), 46)
            robCell(fmt(rob.bw, 0), 54)
            robCell(fmt(rob.lo, 1), 44)
            robCell(fmt(rob.other, 1), 48)
            robCell(fmtComma(rob.total, 1), 64, true)
            robCell(fmt(dens, 4), 52)
            robCell(fmtComma(cargo, 0), 68)
            robCell(fmtComma(disp, 0), 70)
            robCell("\(fmt(draft, 2))m", 52, true)
        }
        .padding(.vertical, 5)
        .padding(.horizontal, 6)
        .background(shaded ? Color(.tertiarySystemGroupedBackground) : Color.clear)
    }

    private func robCell(_ text: String, _ width: CGFloat, _ bold: Bool = false) -> some View {
        Text(text)
            .font(.caption2.monospacedDigit())
            .fontWeight(bold ? .bold : .regular)
            .frame(width: width, alignment: .leading)
    }
}

private struct PortOverrideEditor: View {
    @EnvironmentObject var store: MaritimeStore
    let idx: Int
    @State private var expanded = false

    private func ovBinding(_ key: String) -> Binding<Double?> {
        Binding<Double?>(
            get: { store.loadableRequest.ports[idx].robOverrides[key] },
            set: { store.setRobOverride(portIdx: idx, key: key, value: $0) }
        )
    }

    var body: some View {
        let p = store.loadableRequest.ports[idx]
        DisclosureGroup("\(p.name) (\(p.role.uppercased()))\(p.robOverrides.isEmpty ? "" : " • \(p.robOverrides.count) edit(s)")", isExpanded: $expanded) {
            VStack(alignment: .leading, spacing: 6) {
                if idx > 0 {
                    Text("Arrival").font(.caption2.bold()).foregroundStyle(Color.accentColor)
                    HStack(spacing: 6) {
                        OptDoubleField(title: "Arr HSFO", value: ovBinding("arr_hsfo"), decimals: 1) {}
                        OptDoubleField(title: "Arr VLSFO", value: ovBinding("arr_vlsfo"), decimals: 1) {}
                    }
                    HStack(spacing: 6) {
                        OptDoubleField(title: "Arr MGO", value: ovBinding("arr_mgo"), decimals: 1) {}
                        OptDoubleField(title: "Arr FW", value: ovBinding("arr_fw"), decimals: 1) {}
                    }
                    HStack(spacing: 6) {
                        OptDoubleField(title: "Arr Const", value: ovBinding("arr_const"), decimals: 1) {}
                        OptDoubleField(title: "Arr LS", value: ovBinding("arr_ls"), decimals: 1) {}
                        OptDoubleField(title: "Arr Dens", value: ovBinding("arr_dens"), decimals: 4) {}
                    }
                    HStack(spacing: 6) {
                        OptDoubleField(title: "Arr Cargo", value: ovBinding("arr_cargo"), decimals: 1) {}
                        OptDoubleField(title: "Arr Disp", value: ovBinding("arr_disp"), decimals: 1) {}
                        OptDoubleField(title: "Arr Draft", value: ovBinding("arr_draft"), decimals: 2) {}
                    }
                    Divider()
                }
                Text("Departure").font(.caption2.bold()).foregroundStyle(Color.accentColor)
                HStack(spacing: 6) {
                    OptDoubleField(title: "Dep HSFO", value: ovBinding("dep_hsfo"), decimals: 1) {}
                    OptDoubleField(title: "Dep VLSFO", value: ovBinding("dep_vlsfo"), decimals: 1) {}
                }
                HStack(spacing: 6) {
                    OptDoubleField(title: "Dep MGO", value: ovBinding("dep_mgo"), decimals: 1) {}
                    OptDoubleField(title: "Dep FW", value: ovBinding("dep_fw"), decimals: 1) {}
                }
                HStack(spacing: 6) {
                    OptDoubleField(title: "Dep Const", value: ovBinding("dep_const"), decimals: 1) {}
                    OptDoubleField(title: "Dep LS", value: ovBinding("dep_ls"), decimals: 1) {}
                    OptDoubleField(title: "Dep Dens", value: ovBinding("dep_dens"), decimals: 4) {}
                }
                HStack(spacing: 6) {
                    OptDoubleField(title: "Dep Cargo", value: ovBinding("dep_cargo"), decimals: 1) {}
                    OptDoubleField(title: "Dep Disp", value: ovBinding("dep_disp"), decimals: 1) {}
                    OptDoubleField(title: "Dep Draft", value: ovBinding("dep_draft"), decimals: 2) {}
                }
            }
            .padding(.top, 4)
        }
        .font(.caption.bold())
    }
}
