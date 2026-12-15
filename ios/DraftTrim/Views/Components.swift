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

struct MaritimeCard<Content: View>: View {
    let title: String?
    let content: Content

    init(title: String? = nil, @ViewBuilder content: () -> Content) {
        self.title = title
        self.content = content()
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            if let title {
                Text(title)
                    .font(.subheadline.bold())
                    .foregroundColor(.accentColor)
            }
            content
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color(.secondarySystemGroupedBackground))
        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
        .shadow(color: Color.black.opacity(0.05), radius: 4, x: 0, y: 2)
    }
}

struct OptDoubleField: View {
    let title: String
    @Binding var value: Double?
    var onCommit: () -> Void

    @State private var text: String = ""

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(title)
                .font(.caption2)
                .foregroundColor(.secondary)
                .lineLimit(1)
            TextField("—", text: $text)
                .keyboardType(.numbersAndPunctuation)
                .textFieldStyle(.roundedBorder)
                .font(.footnote.monospacedDigit())
                .onAppear { syncFromBinding() }
                .onChange(of: value) { _ in syncFromBinding() }
                .onChange(of: text) { newText in
                    let trimmed = newText.trimmingCharacters(in: .whitespaces).replacingOccurrences(of: ",", with: ".")
                    if trimmed.isEmpty {
                        if value != nil { value = nil; onCommit() }
                    } else if let d = Double(trimmed), d.isFinite {
                        if value != d { value = d; onCommit() }
                    }
                }
        }
    }

    private func syncFromBinding() {
        let formatted: String
        if let v = value, v.isFinite {
            formatted = String(format: "%.4f", v)
                .replacingOccurrences(of: #"0+$"#, with: "", options: .regularExpression)
                .replacingOccurrences(of: #"\.$"#, with: "", options: .regularExpression)
        } else {
            formatted = ""
        }
        if Double(text.replacingOccurrences(of: ",", with: ".")) != value {
            text = formatted
        }
    }
}

struct DoubleField: View {
    let title: String
    @Binding var value: Double
    var onCommit: () -> Void

    var body: some View {
        OptDoubleField(
            title: title,
            value: Binding<Double?>(
                get: { value },
                set: { value = $0 ?? 0 }
            ),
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
                .foregroundColor(highlight ? .accentColor : .secondary)
            Spacer()
            Text(value)
                .font(highlight ? .subheadline.bold().monospacedDigit() : .footnote.weight(.semibold).monospacedDigit())
                .foregroundColor(highlight ? .accentColor : .primary)
        }
    }
}

struct AlertBox: View {
    let message: String
    var isError: Bool = false

    var body: some View {
        Text(message)
            .font(.caption.weight(.semibold))
            .foregroundColor(isError ? .red : .orange)
            .padding(10)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background((isError ? Color.red : Color.orange).opacity(0.14))
            .clipShape(RoundedRectangle(cornerRadius: 10))
    }
}

struct BulkCarrierProfileView: View {
    let holds: [HoldSpec]
    let selected: Set<Int>
    let weightsByHold: [Int: Double]
    let trimM: Double

    var body: some View {
        Canvas { ctx, size in
            let w = size.width
            let h = size.height
            let waterY = h * 0.68

            ctx.fill(
                Path(CGRect(x: 0, y: waterY, width: w, height: h - waterY)),
                with: .color(Color.blue.opacity(0.18))
            )
            var wl = Path()
            wl.move(to: CGPoint(x: 0, y: waterY))
            wl.addLine(to: CGPoint(x: w, y: waterY))
            ctx.stroke(wl, with: .color(.blue), lineWidth: 1.5)

            let tiltDeg = max(-4.5, min(4.5, -trimM * 1.4))
            var rotated = ctx
            rotated.translateBy(x: w / 2, y: waterY)
            rotated.rotate(by: .degrees(tiltDeg))
            rotated.translateBy(x: -w / 2, y: -waterY)

            let hullLeft = w * 0.08
            let hullRight = w * 0.92
            let hullTop = h * 0.34
            let hullBottom = h * 0.78

            rotated.fill(
                Path(CGRect(x: hullLeft + 8, y: hullTop - 22, width: w * 0.11, height: 22)),
                with: .color(Color.accentColor.opacity(0.85))
            )

            var hull = Path()
            hull.move(to: CGPoint(x: hullLeft, y: hullTop))
            hull.addLine(to: CGPoint(x: hullRight - 14, y: hullTop))
            hull.addLine(to: CGPoint(x: hullRight, y: hullTop + 14))
            hull.addLine(to: CGPoint(x: hullRight - 18, y: hullBottom))
            hull.addLine(to: CGPoint(x: hullLeft + 10, y: hullBottom))
            hull.closeSubpath()

            rotated.fill(hull, with: .color(Color.accentColor.opacity(0.15)))
            rotated.stroke(hull, with: .color(Color.accentColor), lineWidth: 2)

            let n = max(2, holds.count)
            let cargoLeft = hullLeft + w * 0.14
            let cargoRight = hullRight - w * 0.10
            let gap: CGFloat = 4
            let slotW = ((cargoRight - cargoLeft) - gap * CGFloat(n - 1)) / CGFloat(n)
            let holdTop = hullTop + 6
            let holdH = (hullBottom - hullTop) - 12
            let maxW = max(1.0, weightsByHold.values.max() ?? 1.0)

            for pos in 0..<n {
                let idx = n - 1 - pos
                let x = cargoLeft + CGFloat(pos) * (slotW + gap)
                let rect = CGRect(x: x, y: holdTop, width: slotW, height: holdH)
                let isSel = selected.contains(idx)
                let wt = weightsByHold[idx] ?? 0.0
                rotated.fill(Path(rect), with: .color(isSel ? Color.green.opacity(0.18) : Color.gray.opacity(0.25)))
                if wt != 0 {
                    let frac = CGFloat(min(1.0, max(0.12, abs(wt) / maxW)))
                    let fh = holdH * frac
                    let fillRect = CGRect(x: x + 1, y: holdTop + holdH - fh, width: max(2, slotW - 2), height: fh)
                    rotated.fill(Path(fillRect), with: .color(wt < 0 ? .red : .green))
                }
                rotated.stroke(Path(rect), with: .color(isSel ? .green : Color.accentColor.opacity(0.6)), lineWidth: isSel ? 2 : 1)
            }
        }
        .frame(height: 112)
        .background(Color(.tertiarySystemGroupedBackground))
        .clipShape(RoundedRectangle(cornerRadius: 12))
    }
}

struct ShareFileItem: Identifiable {
    let id = UUID()
    let url: URL
}

struct ActivityShareSheet: UIViewControllerRepresentable {
    let activityItems: [Any]

    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: activityItems, applicationActivities: nil)
    }

    func updateUIViewController(_ uiViewController: UIActivityViewController, context: Context) {}
}

func writeTempShareFile(data: Data, fileName: String) -> ShareFileItem? {
    let dir = FileManager.default.temporaryDirectory.appendingPathComponent("DraftTrimExports", isDirectory: true)
    try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
    let url = dir.appendingPathComponent(fileName)
    do {
        try data.write(to: url, options: .atomic)
        return ShareFileItem(url: url)
    } catch {
        return nil
    }
}
