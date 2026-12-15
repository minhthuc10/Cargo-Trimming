import SwiftUI

struct LoadableView: View {
    @EnvironmentObject var store: MaritimeStore

    private var res: LoadableResult { store.loadableResult }

    var body: some View {
        let s = store.strings
        ScrollView {
            VStack(spacing: 12) {
                MaritimeCard(title: s.maxLoadable) {
                    if !res.valid {
                        AlertBox(message: res.error ?? "Invalid Loadable inputs", isError: true)
                    } else {
                        Text("\(fmtComma(res.wLoadable, 1)) MT")
                            .font(.title.bold().monospacedDigit())
                            .foregroundColor(.green)
                        if let gov = res.governing {
                            Text(gov.label).font(.caption.bold()).foregroundColor(.accentColor)
                            Text(gov.detail).font(.caption2).foregroundColor(.secondary)
                        }
                        KeyValRow(label: "Sea + Port = Total", value: "\(fmt(res.seaDays, 1))d + \(fmt(res.inportDays, 1))d = \(fmt(res.totalDays, 1))d")
                        KeyValRow(label: "Est. Dep / Arr Draft", value: "\(fmt(res.estDepDraft, 2)) / \(fmt(res.estArrDraft, 2)) m")
                        if let fill = res.cubicFillPct {
                            KeyValRow(label: "Cubic Fill", value: "\(fmt(fill, 1))%")
                        }
                        ForEach(res.robWarnings, id: \.self) { w in
                            AlertBox(message: w, isError: false)
                        }
                    }
                }

                MaritimeCard {
                    HStack {
                        Text(s.startRob).font(.subheadline.bold()).foregroundColor(.accentColor)
                        Spacer()
                        Button(s.autoFillRob) { store.autoFillMinRob() }.font(.caption.bold())
                    }
                    HStack(spacing: 8) {
                        DoubleField(title: "HSFO", value: $store.loadableRequest.robHsfo) { store.recomputeAll() }
                        DoubleField(title: "VLSFO", value: $store.loadableRequest.robVlsfo) { store.recomputeAll() }
                        DoubleField(title: "LSMGO", value: $store.loadableRequest.robMgo) { store.recomputeAll() }
                    }
                    HStack(spacing: 8) {
                        DoubleField(title: "FW", value: $store.loadableRequest.robFw) { store.recomputeAll() }
                        DoubleField(title: "BW", value: $store.loadableRequest.robBw) { store.recomputeAll() }
                        DoubleField(title: "Reserve d", value: $store.loadableRequest.reserveDays) { store.recomputeAll() }
                    }
                }

                MaritimeCard {
                    Toggle(s.cubicCapacity, isOn: Binding(
                        get: { store.loadableRequest.cubicEnabled },
                        set: { store.loadableRequest.cubicEnabled = $0; store.recomputeAll() }
                    ))
                    .font(.subheadline.bold())

                    HStack(spacing: 8) {
                        DoubleField(title: "SF (m³/mt)", value: $store.loadableRequest.commonSf) { store.recomputeAll() }
                        DoubleField(title: "BS %", value: $store.loadableRequest.brokenStowPct) { store.recomputeAll() }
                        DoubleField(title: "Margin mt", value: $store.loadableRequest.marginVal) { store.recomputeAll() }
                    }
                }

                MaritimeCard {
                    HStack {
                        Text(s.voyagePorts).font(.subheadline.bold()).foregroundColor(.accentColor)
                        Spacer()
                        Button(s.addPort) { store.addPort() }.font(.caption.bold())
                    }
                    ForEach(store.loadableRequest.ports.indices, id: \.self) { idx in
                        portCard(idx: idx)
                    }
                }
            }
            .padding(12)
        }
        .background(Color(.systemGroupedBackground))
    }

    @ViewBuilder
    private func portCard(idx: Int) -> some View {
        let pr = idx < res.portResults.count ? res.portResults[idx] : nil
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                TextField("Port Name", text: Binding(
                    get: { store.loadableRequest.ports[idx].name },
                    set: { store.loadableRequest.ports[idx].name = $0; store.recomputeAll() }
                ))
                .textFieldStyle(.roundedBorder)
                .font(.footnote.bold())

                if store.loadableRequest.ports.count > 2 {
                    Button(role: .destructive) {
                        store.removePort(at: idx)
                    } label: {
                        Image(systemName: "trash")
                    }
                }
            }

            Picker("Role", selection: Binding(
                get: { store.loadableRequest.ports[idx].role },
                set: { store.loadableRequest.ports[idx].role = $0; store.recomputeAll() }
            )) {
                Text("Load").tag("load")
                Text("Fixed").tag("load_fixed")
                Text("Pass").tag("pass")
                if idx > 0 { Text("Disch").tag("disch") }
            }
            .pickerStyle(.segmented)

            if idx > 0 {
                HStack(spacing: 8) {
                    DoubleField(title: "Dist Out", value: $store.loadableRequest.ports[idx].distOut) { store.recomputeAll() }
                    DoubleField(title: "Dist ECA", value: $store.loadableRequest.ports[idx].distEca) { store.recomputeAll() }
                    DoubleField(title: "Port Days", value: $store.loadableRequest.ports[idx].inportDays) { store.recomputeAll() }
                }
            }

            Toggle("Draft Limit", isOn: Binding(
                get: { store.loadableRequest.ports[idx].draftEnabled },
                set: { store.loadableRequest.ports[idx].draftEnabled = $0; store.recomputeAll() }
            ))
            .font(.caption.bold())

            if store.loadableRequest.ports[idx].draftEnabled {
                HStack(spacing: 8) {
                    OptDoubleField(title: "Max Draft (m)", value: $store.loadableRequest.ports[idx].maxDraft) { store.recomputeAll() }
                    OptDoubleField(title: "Density", value: $store.loadableRequest.ports[idx].dens) { store.recomputeAll() }
                }
                Picker("DWA", selection: Binding(
                    get: { store.loadableRequest.ports[idx].dwaMode },
                    set: { store.loadableRequest.ports[idx].dwaMode = $0; store.recomputeAll() }
                )) {
                    Text("Strict Berth").tag("berth")
                    Text("Sea LL + DWA").tag("seall")
                }
                .pickerStyle(.segmented)
            }

            if let pr {
                Text("ROB Arr \(fmtComma(pr.arrRob.total, 0)) / Dep \(fmtComma(pr.depRob.total, 0)) mt • Draft \(fmt(pr.estArrDraft, 2)) → \(fmt(pr.estDepDraft, 2)) m")
                    .font(.caption2)
                    .foregroundColor(.secondary)
            }
        }
        .padding(10)
        .background(Color(.tertiarySystemGroupedBackground))
        .clipShape(RoundedRectangle(cornerRadius: 12))
    }
}
