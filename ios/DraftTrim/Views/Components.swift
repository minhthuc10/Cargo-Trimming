import SwiftUI
import UIKit

func fmt(_ v: Double?, _ dec: Int = 2) -> String {
    guard let v, v.isFinite else { return "—" }
    return String(format: "%.\(dec)f", v)
}

func fmtComma(_ v: Double?, _ dec: Int = 1) -> String {
    guard let v, v.isFinite else { return "—" }
    let nf = NumberFormatter()
    nf.numberStyle = .decimal
    nf.minimumFractionDigits = dec
    nf.maximumFractionDigits = dec
    nf.locale = Locale(identifier: "en_US")
    return nf.string(from: NSNumber(value: v)) ?? fmt(v, dec)
}

func fmtSigned(_ v: Double?, _ dec: Int = 2) -> String {
    guard let v, v.isFinite else { return "—" }
    return String(format: "%+.\(dec)f", v)
}

func fmtTrim(_ trim: Double?) -> String {
    guard let t = trim, t.isFinite else { return "—" }
    if abs(t) < 0.005 { return "0.00m Even" }
    return t > 0 ? "+\(fmt(t, 2))m Stern" : "\(fmt(t, 2))m Head"
}

// MARK: - Native iOS 26/27 Liquid Glass Helpers (with clean iOS 16-18 fallback)

extension View {
    @ViewBuilder
    func maritimeGlassSurface(cornerRadius: CGFloat = 20) -> some View {
        if #available(iOS 26.0, *) {
            self.glassEffect(.regular, in: RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
        } else {
            self
                .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
                .overlay(
                    RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                        .strokeBorder(Color.primary.opacity(0.08), lineWidth: 0.75)
                )
        }
    }

    @ViewBuilder
    func maritimeGlassPill(interactive: Bool = true) -> some View {
        if #available(iOS 26.0, *) {
            self.glassEffect(interactive ? .regular.interactive() : .regular, in: Capsule())
        } else {
            self
                .background(.ultraThinMaterial, in: Capsule())
                .overlay(Capsule().strokeBorder(Color.primary.opacity(0.1), lineWidth: 0.75))
        }
    }

    @ViewBuilder
    func maritimeGlassButton(prominent: Bool = false) -> some View {
        if #available(iOS 26.0, *) {
            if prominent {
                self.buttonStyle(.glassProminent)
            } else {
                self.buttonStyle(.glass)
            }
        } else {
            if prominent {
                self.buttonStyle(.borderedProminent)
            } else {
                self.buttonStyle(.bordered)
            }
        }
    }
}

// MARK: - Cards & Common UI

struct MaritimeCard<Content: View>: View {
    let title: String?
    let glass: Bool
    let content: Content

    init(title: String? = nil, glass: Bool = false, @ViewBuilder content: () -> Content) {
        self.title = title
        self.glass = glass
        self.content = content()
    }

    var body: some View {
        let inner = VStack(alignment: .leading, spacing: 10) {
            if let title {
                Text(title)
                    .font(.subheadline.bold())
                    .foregroundStyle(Color.accentColor)
            }
            content
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)

        if glass {
            inner.maritimeGlassSurface(cornerRadius: 20)
        } else {
            inner
                .background(Color(.secondarySystemGroupedBackground))
                .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                .shadow(color: Color.black.opacity(0.05), radius: 4, x: 0, y: 2)
        }
    }
}

// MARK: - Focus-Aware Numeric Input Field (Never clobbers decimals or negative signs mid-typing)

struct OptDoubleField: View {
    let title: String
    @Binding var value: Double?
    var decimals: Int = 4
    var onCommit: () -> Void

    @State private var text: String = ""
    @FocusState private var isFocused: Bool

    private func formatVal(_ v: Double?) -> String {
        guard let v, v.isFinite else { return "" }
        let s = String(format: "%.\(decimals)f", v)
        guard decimals > 0 else { return s }
        return s
            .replacingOccurrences(of: #"0+$"#, with: "", options: .regularExpression)
            .replacingOccurrences(of: #"\.$"#, with: "", options: .regularExpression)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(title)
                .font(.caption2)
                .foregroundStyle(.secondary)
                .lineLimit(1)
            TextField("—", text: $text)
                .keyboardType(.numbersAndPunctuation)
                .textFieldStyle(.roundedBorder)
                .font(.footnote.monospacedDigit())
                .focused($isFocused)
                .onAppear { text = formatVal(value) }
                .onChange(of: isFocused) { focused in
                    if !focused {
                        let formatted = formatVal(value)
                        if text != formatted { text = formatted }
                    }
                }
                .onChange(of: value) { newVal in
                    syncFromExternal(newVal)
                }
                .onChange(of: text) { newText in
                    let sanitized = newText.replacingOccurrences(of: "−", with: "-").replacingOccurrences(of: "–", with: "-")
                    let trimmed = sanitized.trimmingCharacters(in: .whitespacesAndNewlines)
                    if trimmed.isEmpty {
                        if value != nil { value = nil; onCommit() }
                    } else if let d = LegacyJsonCodec.parseFlexDoubleString(trimmed) {
                        if value == nil || abs((value ?? 0) - d) > 1e-9 {
                            value = d
                            onCommit()
                        }
                    }
                }
        }
    }

    private func syncFromExternal(_ ext: Double?) {
        if !isFocused {
            let formatted = formatVal(ext)
            if text != formatted { text = formatted }
            return
        }
        let curParsed = LegacyJsonCodec.parseFlexDoubleString(text)
        let extNil = ext == nil || !(ext?.isFinite ?? false)
        let curNil = curParsed == nil
        let differs: Bool
        if extNil && curNil {
            differs = false
        } else if extNil != curNil {
            let t = text.trimmingCharacters(in: .whitespacesAndNewlines)
            differs = !(t.isEmpty || t == "-" || t == "." || t == "-." || t == "+" || t == "+.")
        } else {
            differs = abs((curParsed ?? 0) - (ext ?? 0)) > 1e-6
        }
        if differs {
            text = formatVal(ext)
        }
    }
}

struct DoubleField: View {
    let title: String
    @Binding var value: Double
    var decimals: Int = 4
    var onCommit: () -> Void

    var body: some View {
        OptDoubleField(
            title: title,
            value: Binding<Double?>(
                get: { value },
                set: { if let v = $0 { value = v } }
            ),
            decimals: decimals,
            onCommit: onCommit
        )
    }
}

struct InlineOptDoubleBox: View {
    @Binding var value: Double?
    var placeholder: String = "0.0"
    var unit: String? = nil
    var decimals: Int = 3
    var accentBorder: Bool = false
    var onCommit: () -> Void

    @State private var text: String = ""
    @FocusState private var isFocused: Bool

    private func formatVal(_ v: Double?) -> String {
        guard let v, v.isFinite else { return "" }
        let s = String(format: "%.\(decimals)f", v)
        guard decimals > 0 else { return s }
        return s
            .replacingOccurrences(of: #"0+$"#, with: "", options: .regularExpression)
            .replacingOccurrences(of: #"\.$"#, with: "", options: .regularExpression)
    }

    var body: some View {
        HStack(spacing: 4) {
            TextField(placeholder, text: $text)
                .keyboardType(.numbersAndPunctuation)
                .multilineTextAlignment(.trailing)
                .font(.subheadline.weight(.semibold).monospacedDigit())
                .focused($isFocused)
                .onAppear { text = formatVal(value) }
                .onChange(of: isFocused) { focused in
                    if !focused {
                        let formatted = formatVal(value)
                        if text != formatted { text = formatted }
                    }
                }
                .onChange(of: value) { newVal in
                    syncFromExternal(newVal)
                }
                .onChange(of: text) { newText in
                    let sanitized = newText.replacingOccurrences(of: "−", with: "-").replacingOccurrences(of: "–", with: "-")
                    let trimmed = sanitized.trimmingCharacters(in: .whitespacesAndNewlines)
                    if trimmed.isEmpty {
                        if value != nil { value = nil; onCommit() }
                    } else if let d = LegacyJsonCodec.parseFlexDoubleString(trimmed) {
                        if value == nil || abs((value ?? 0) - d) > 1e-9 {
                            value = d
                            onCommit()
                        }
                    }
                }
            if let unit {
                Text(unit)
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(accentBorder ? Color.orange : Color.secondary)
            }
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 8)
        .background(Color(.tertiarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .stroke(
                    isFocused ? Color.accentColor : (accentBorder ? Color.orange.opacity(0.65) : Color.primary.opacity(0.12)),
                    lineWidth: isFocused ? 1.5 : 1.0
                )
        )
    }

    private func syncFromExternal(_ ext: Double?) {
        if !isFocused {
            let formatted = formatVal(ext)
            if text != formatted { text = formatted }
            return
        }
        let curParsed = LegacyJsonCodec.parseFlexDoubleString(text)
        let extNil = ext == nil || !(ext?.isFinite ?? false)
        let curNil = curParsed == nil
        let differs: Bool
        if extNil && curNil {
            differs = false
        } else if extNil != curNil {
            let t = text.trimmingCharacters(in: .whitespacesAndNewlines)
            differs = !(t.isEmpty || t == "-" || t == "." || t == "-." || t == "+" || t == "+.")
        } else {
            differs = abs((curParsed ?? 0) - (ext ?? 0)) > 1e-6
        }
        if differs {
            text = formatVal(ext)
        }
    }
}

struct InlineDoubleBox: View {
    @Binding var value: Double
    var placeholder: String = "0.0"
    var unit: String? = nil
    var decimals: Int = 1
    var accentBorder: Bool = false
    var onCommit: () -> Void

    var body: some View {
        InlineOptDoubleBox(
            value: Binding<Double?>(
                get: { value },
                set: { value = $0 ?? 0.0 }
            ),
            placeholder: placeholder,
            unit: unit,
            decimals: decimals,
            accentBorder: accentBorder,
            onCommit: onCommit
        )
    }
}

struct KeyValRow: View {
    let label: String
    let value: String
    var highlight: Bool = false

    var body: some View {
        HStack {
            Text(label)
                .font(highlight ? .subheadline.bold() : .footnote)
                .foregroundStyle(highlight ? Color.accentColor : Color.secondary)
            Spacer(minLength: 8)
            Text(value)
                .font(highlight ? .subheadline.bold().monospacedDigit() : .footnote.weight(.semibold).monospacedDigit())
                .foregroundStyle(highlight ? Color.accentColor : Color.primary)
                .multilineTextAlignment(.trailing)
        }
    }
}

struct AlertBannerView: View {
    let text: String
    var isError: Bool = false

    var body: some View {
        let color: Color = isError ? .red : .orange
        Text(text)
            .font(.caption.weight(.semibold))
            .foregroundStyle(color)
            .padding(10)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(color.opacity(0.14))
            .overlay(
                RoundedRectangle(cornerRadius: 10, style: .continuous)
                    .stroke(color.opacity(0.4), lineWidth: 1)
            )
            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
    }
}

// MARK: - Bulk Carrier Profile Diagram (with AFT/FWD & Hold Numbers)

struct BulkCarrierProfileView: View {
    let holds: [HoldSpec]
    let selectedIndices: Set<Int>
    let weightsByHold: [Int: Double]
    let trimM: Double

    var body: some View {
        Canvas { ctx, size in
            let w = size.width
            let h = size.height
            let waterY = h * 0.68
            let maxW = max(weightsByHold.values.max() ?? 1.0, 1.0)

            // Waterline
            ctx.fill(Path(CGRect(x: 0, y: waterY, width: w, height: h - waterY)), with: .color(Color.blue.opacity(0.18)))
            var wl = Path()
            wl.move(to: CGPoint(x: 0, y: waterY))
            wl.addLine(to: CGPoint(x: w, y: waterY))
            ctx.stroke(wl, with: .color(.blue), lineWidth: 1.5)

            // AFT / FWD labels
            ctx.draw(Text("AFT").font(.caption2.bold()).foregroundColor(.secondary), at: CGPoint(x: 20, y: 12))
            ctx.draw(Text("FWD").font(.caption2.bold()).foregroundColor(.secondary), at: CGPoint(x: w - 20, y: 12))

            let tiltDeg = max(-4.5, min(4.5, -trimM * 1.4))
            ctx.translateBy(x: w / 2, y: waterY)
            ctx.rotate(by: .degrees(tiltDeg))
            ctx.translateBy(x: -w / 2, y: -waterY)

            let hullLeft = w * 0.06
            let hullRight = w * 0.94
            let hullTop = h * 0.34
            let hullBottom = h * 0.80

            // Accommodation block (Aft = Left)
            let acc = CGRect(x: hullLeft + 6, y: hullTop - 22, width: w * 0.10, height: 22)
            ctx.fill(Path(acc), with: .color(Color.accentColor.opacity(0.85)))

            // Hull silhouette
            var hull = Path()
            hull.move(to: CGPoint(x: hullLeft, y: hullTop))
            hull.addLine(to: CGPoint(x: hullRight - 14, y: hullTop))
            hull.addLine(to: CGPoint(x: hullRight, y: hullTop + 14))
            hull.addLine(to: CGPoint(x: hullRight - 16, y: hullBottom))
            hull.addLine(to: CGPoint(x: hullLeft + 8, y: hullBottom))
            hull.closeSubpath()
            ctx.fill(hull, with: .color(Color.accentColor.opacity(0.14)))
            ctx.stroke(hull, with: .color(.accentColor), lineWidth: 2)

            let n = max(2, holds.count)
            let cargoLeft = hullLeft + w * 0.13
            let cargoRight = hullRight - w * 0.09
            let gap: CGFloat = 3.5
            let slotW = ((cargoRight - cargoLeft) - gap * CGFloat(n - 1)) / CGFloat(n)
            let holdTop = hullTop + 5
            let holdH = (hullBottom - hullTop) - 10

            for pos in 0..<n {
                let holdIdx = n - 1 - pos
                let x = cargoLeft + CGFloat(pos) * (slotW + gap)
                let rect = CGRect(x: x, y: holdTop, width: slotW, height: holdH)
                let isSel = selectedIndices.contains(holdIdx)
                let wt = weightsByHold[holdIdx] ?? 0.0
                let frac = wt > 0 ? min(1.0, max(0.12, wt / maxW)) : 0.0

                ctx.fill(Path(rect), with: .color(isSel ? Color.green.opacity(0.18) : Color.gray.opacity(0.22)))
                if frac > 0 {
                    let fh = holdH * frac
                    let fillRect = CGRect(x: x + 1, y: holdTop + holdH - fh, width: max(2, slotW - 2), height: fh)
                    ctx.fill(Path(fillRect), with: .color(wt < 0 ? .red : .green))
                }
                ctx.stroke(Path(rect), with: .color(isSel ? .green : Color.accentColor.opacity(0.5)), lineWidth: isSel ? 2 : 1)
                ctx.draw(
                    Text("\(holdIdx + 1)").font(.system(size: min(12, max(8, slotW * 0.42)), weight: .bold)),
                    at: CGPoint(x: x + slotW / 2, y: holdTop + holdH / 2)
                )
            }
        }
        .frame(height: 118)
        .background(Color(.tertiarySystemGroupedBackground))
        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
    }
}

// MARK: - AirPrint & Activity Share Helpers

enum AirPrintHelper {
    static func printPdf(data: Data, jobName: String) {
        let controller = UIPrintInteractionController.shared
        let info = UIPrintInfo(dictionary: nil)
        info.outputType = .general
        info.jobName = jobName
        info.orientation = .portrait
        controller.printInfo = info
        controller.printingItem = data
        controller.present(animated: true, completionHandler: nil)
    }
}

struct ShareSheet: UIViewControllerRepresentable {
    let items: [Any]
    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }
    func updateUIViewController(_ uiViewController: UIActivityViewController, context: Context) {}
}

enum TempFileWriter {
    static func writeTempFile(data: Data, fileName: String) -> URL? {
        let url = FileManager.default.temporaryDirectory.appendingPathComponent(fileName)
        do {
            try data.write(to: url, options: .atomic)
            return url
        } catch {
            return nil
        }
    }
}
