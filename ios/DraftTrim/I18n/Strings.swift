import Foundation

enum AppLang: String, Codable {
    case en
    case vi

    var badge: String { self == .en ? "EN" : "VI" }
    func toggled() -> AppLang { self == .en ? .vi : .en }
}

struct MaritimeStrings {
    let tabSurvey: String
    let tabTrimming: String
    let tabLoadable: String
    let tabTable: String
    let tabReport: String
    let stageInitial: String
    let stageIntermediate: String
    let stageFinal: String
    let observedDrafts: String
    let hydrostatics: String
    let dockDensity: String
    let deductibles: String
    let surveyResult: String
    let cargoLoaded: String
    let cargoDischarged: String
    let remainingBl: String
    let trimMode2H: String
    let trimMode3H: String
    let sourceAuto: String
    let sourceManual: String
    let sourceMaxDraft: String
    let syncFromSurvey: String
    let requiredTrim: String
    let holdDistribution: String
    let pouringSequence: String
    let swapOrder: String
    let maxLoadable: String
    let startRob: String
    let autoFillRob: String
    let voyagePorts: String
    let addPort: String
    let cubicCapacity: String
    let trimmingTable: String
    let reportTitle: String
    let copyText: String
    let sharePdf: String
    let editVessel: String
    let vesselPresets: String
    let loadDemo: String
    let importCsv: String
    let exportJson: String
    let importJson: String
    let done: String

    static func forLang(_ lang: AppLang) -> MaritimeStrings {
        switch lang {
        case .en:
            return MaritimeStrings(
                tabSurvey: "Survey",
                tabTrimming: "Trimming",
                tabLoadable: "Loadable",
                tabTable: "Table",
                tabReport: "Report",
                stageInitial: "Initial",
                stageIntermediate: "Interm.",
                stageFinal: "Final",
                observedDrafts: "Observed Drafts (m)",
                hydrostatics: "Hydrostatics & Density",
                dockDensity: "Dock Density (t/m³)",
                deductibles: "Deductibles (MT)",
                surveyResult: "Draft Survey Result",
                cargoLoaded: "Cargo Loaded",
                cargoDischarged: "Cargo Discharged",
                remainingBl: "Remaining vs B/L",
                trimMode2H: "2-Hold (LCG)",
                trimMode3H: "3-Hold (Table)",
                sourceAuto: "Auto (B/L)",
                sourceManual: "Manual",
                sourceMaxDraft: "Max Draft",
                syncFromSurvey: "Sync Survey",
                requiredTrim: "Required Trim (m)",
                holdDistribution: "Hold Distribution",
                pouringSequence: "Pouring Sequence",
                swapOrder: "Swap",
                maxLoadable: "Max Loadable Cargo",
                startRob: "Starting ROB (MT)",
                autoFillRob: "Auto Min ROB",
                voyagePorts: "Multi-Port Itinerary",
                addPort: "+ Port",
                cubicCapacity: "Hold Cubic Capacity",
                trimmingTable: "Even-Keel Trimming Table",
                reportTitle: "Draft Survey Report",
                copyText: "Copy Text",
                sharePdf: "Share A4 PDF",
                editVessel: "Edit Vessel",
                vesselPresets: "Vessel Presets",
                loadDemo: "MV Meridian Demo",
                importCsv: "Import CSV",
                exportJson: "Export JSON",
                importJson: "Import JSON",
                done: "Done"
            )
        case .vi:
            return MaritimeStrings(
                tabSurvey: "Giám định",
                tabTrimming: "Chỉnh Trim",
                tabLoadable: "Sản lượng",
                tabTable: "Bảng Trim",
                tabReport: "Báo cáo",
                stageInitial: "Ban đầu",
                stageIntermediate: "Trung gian",
                stageFinal: "Sau cùng",
                observedDrafts: "Mớn nước đọc được (m)",
                hydrostatics: "Thủy tĩnh & Tỷ trọng",
                dockDensity: "Tỷ trọng cầu cảng",
                deductibles: "Khấu trừ (MT)",
                surveyResult: "Kết quả Draft Survey",
                cargoLoaded: "Hàng đã xếp",
                cargoDischarged: "Hàng đã dỡ",
                remainingBl: "Còn lại theo B/L",
                trimMode2H: "2 Hầm (LCG)",
                trimMode3H: "3 Hầm (Bảng)",
                sourceAuto: "Tự động (B/L)",
                sourceManual: "Nhập tay",
                sourceMaxDraft: "Max Mớn giữa",
                syncFromSurvey: "Lấy từ Giám định",
                requiredTrim: "Độ chúi yêu cầu (m)",
                holdDistribution: "Phân bổ hàng các hầm",
                pouringSequence: "Trình tự rót hàng",
                swapOrder: "Đổi thứ tự",
                maxLoadable: "Sản lượng xếp tối đa",
                startRob: "ROB khởi hành (MT)",
                autoFillRob: "Điền ROB tối thiểu",
                voyagePorts: "Hành trình đa cảng",
                addPort: "+ Cảng",
                cubicCapacity: "Thể tích hầm hàng",
                trimmingTable: "Bảng Even-Keel Trimming",
                reportTitle: "Báo cáo Draft Survey",
                copyText: "Chép văn bản",
                sharePdf: "Xuất / Chia sẻ PDF A4",
                editVessel: "Thông số tàu",
                vesselPresets: "Mẫu tàu có sẵn",
                loadDemo: "Mẫu MV Meridian",
                importCsv: "Nhập CSV",
                exportJson: "Xuất JSON",
                importJson: "Nhập JSON",
                done: "Xong"
            )
        }
    }
}
