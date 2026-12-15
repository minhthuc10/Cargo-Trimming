import Foundation

enum AppLang: String, Codable, CaseIterable {
    case en
    case vi

    var badge: String { self == .en ? "EN" : "VI" }
    func toggled() -> AppLang { self == .en ? .vi : .en }
}

struct MaritimeStrings {
    let appTitle: String
    let tabSurvey: String
    let tabDeductibles: String
    let tabTrimming: String
    let tabLoadable: String
    let tabRob: String
    let tabTable: String
    let tabReport: String
    let stageInitial: String
    let stageIntermediate: String
    let stageFinal: String
    let observedDrafts: String
    let perpCorrections: String
    let portLabel: String
    let stbdLabel: String
    let meanLabel: String
    let corrLabel: String
    let hydrostaticsSource: String
    let hydroTableMode: String
    let hydroManualMode: String
    let autoFillStep: String
    let dockDensity: String
    let deductiblesTitle: String
    let liveSurveyResult: String
    let quarterMean: String
    let trueTrim: String
    let apparentTrim: String
    let hogSag: String
    let lookupDraft: String
    let firstTrimCorr: String
    let secondTrimCorr: String
    let densityCorr: String
    let correctedDisp: String
    let netDisp: String
    let dwtLabel: String
    let cargoOnBoard: String
    let cargoLoaded: String
    let cargoDischarged: String
    let remainingBl: String
    let sendToTrimming: String
    let trimMode2H: String
    let trimMode3H: String
    let cargoSourceAuto: String
    let cargoSourceManual: String
    let cargoSourceMaxDraft: String
    let initialDraftsTrim: String
    let syncFromSurvey: String
    let requiredTrim: String
    let byStern: String
    let byHead: String
    let evenKeel: String
    let maxMidDraft: String
    let loadToMaxDraft: String
    let limitToBl: String
    let selectHoldsHint: String
    let holdDistribution: String
    let pouringSequence: String
    let swapOrder: String
    let copyTrimReport: String
    let constraint3h: String
    let fixedHold: String
    let ratioHold: String
    let equalMid: String
    let loadableTitle: String
    let startRob: String
    let pullFromSurvey: String
    let autoFillMinRob: String
    let applyAsTargetBl: String
    let copyLoadableReport: String
    let resetRobEdits: String
    let voyagePorts: String
    let addPort: String
    let hideAll: String
    let showAll: String
    let cubicCapacity: String
    let allConstraints: String
    let maxLoadableCargo: String
    let governingLimit: String
    let reserveDays: String
    let stowageFactor: String
    let safetyMargin: String
    let trimmingTableTitle: String
    let liveQmLookup: String
    let draftCol: String
    let dispCol: String
    let reportTitle: String
    let compareInitFinal: String
    let compareInitInter: String
    let singleStage: String
    let remarksLabel: String
    let copyTextReport: String
    let exportPdfA4: String
    let printA4: String
    let editVessel: String
    let vesselManagement: String
    let newVessel: String
    let savedSurveys: String
    let saveSurvey: String
    let loadMeridianDemo: String
    let resetInputs: String
    let importCsv: String
    let pasteCsv: String
    let sampleCsv: String
    let copyCsv: String
    let exportJson: String
    let exportFleetJson: String
    let importJson: String
    let autoSpaceLcg: String
    let loadDefaultPreset: String
    let dayMode: String
    let nightBridge: String
    let saveClose: String
    let cancel: String
    let confirm: String
    let deleteLabel: String
    let holdCountLabel: String
    let vesselParticulars: String
    let draftMarkOffsets: String
    let markSetBAndLbm: String
    let holdParticulars: String
    let hydroTableRows: String
    let rustEngineBadge: String

    static func forLang(_ lang: AppLang) -> MaritimeStrings {
        switch lang {
        case .en:
            return MaritimeStrings(
                appTitle: "Mariner's Draft & Trim",
                tabSurvey: "Survey",
                tabDeductibles: "Deduct",
                tabTrimming: "Trim",
                tabLoadable: "Loadable",
                tabRob: "ROB Table",
                tabTable: "Table",
                tabReport: "Report",
                stageInitial: "Initial",
                stageIntermediate: "Interm.",
                stageFinal: "Final",
                observedDrafts: "Observed Drafts (m)",
                perpCorrections: "Perpendicular Corrections",
                portLabel: "Port",
                stbdLabel: "Stbd",
                meanLabel: "Mean",
                corrLabel: "Corr",
                hydrostaticsSource: "Hydrostatics",
                hydroTableMode: "Table (CSV)",
                hydroManualMode: "Manual (2-Block)",
                autoFillStep: "Auto-Fill Step",
                dockDensity: "Dock Density (t/m³)",
                deductiblesTitle: "Deductibles & Constant (MT)",
                liveSurveyResult: "Draft Survey Result",
                quarterMean: "Quarter Mean (QM)",
                trueTrim: "True Trim",
                apparentTrim: "Apparent Trim",
                hogSag: "Hog / Sag",
                lookupDraft: "Lookup Draft (QM − Keel)",
                firstTrimCorr: "1st Trim (FTC)",
                secondTrimCorr: "2nd Trim (STC)",
                densityCorr: "Density Corr",
                correctedDisp: "Corrected Disp",
                netDisp: "Net Disp",
                dwtLabel: "Deadweight (DWT)",
                cargoOnBoard: "Cargo on Board (Est.)",
                cargoLoaded: "Cargo Loaded",
                cargoDischarged: "Cargo Discharged",
                remainingBl: "Remaining vs B/L",
                sendToTrimming: "Send Current Drafts to Trimming →",
                trimMode2H: "2-Hold (LCG)",
                trimMode3H: "3-Hold (Table)",
                cargoSourceAuto: "Auto (B/L)",
                cargoSourceManual: "Manual",
                cargoSourceMaxDraft: "Max Draft",
                initialDraftsTrim: "Initial Drafts before Trimming (m)",
                syncFromSurvey: "↓ Pull Survey",
                requiredTrim: "Required Trim (m)",
                byStern: "By Stern (+)",
                byHead: "By Head (−)",
                evenKeel: "Even Keel",
                maxMidDraft: "Max MID Draft (m)",
                loadToMaxDraft: "Load to Max Draft",
                limitToBl: "Limit to B/L",
                selectHoldsHint: "Tap holds to select for trimming",
                holdDistribution: "Hold Distribution",
                pouringSequence: "Pouring Sequence & Step Drafts",
                swapOrder: "⇄ Swap",
                copyTrimReport: "Copy Report",
                constraint3h: "3-Hold Constraint",
                fixedHold: "Fixed Hold",
                ratioHold: "Ratio",
                equalMid: "Mid = W/3",
                loadableTitle: "Voyage Loadable Quantity",
                startRob: "Starting ROB (MT)",
                pullFromSurvey: "↓ Survey",
                autoFillMinRob: "⚡ Min ROB",
                applyAsTargetBl: "Apply as Target B/L",
                copyLoadableReport: "Copy Report",
                resetRobEdits: "Reset Edits",
                voyagePorts: "Multi-Port Itinerary",
                addPort: "+ Add Port",
                hideAll: "Hide All",
                showAll: "Show All",
                cubicCapacity: "Hold Cubic Capacity",
                allConstraints: "Draft & Cubic Constraints",
                maxLoadableCargo: "Max Loadable Cargo",
                governingLimit: "Governing Constraint",
                reserveDays: "Reserve Days",
                stowageFactor: "Stowage Factor",
                safetyMargin: "Safety Margin",
                trimmingTableTitle: "Even-Keel Trimming Table",
                liveQmLookup: "Live QM Draft Lookup",
                draftCol: "Draft",
                dispCol: "Disp",
                reportTitle: "Draft Survey Report",
                compareInitFinal: "Initial → Final",
                compareInitInter: "Initial → Interm.",
                singleStage: "Single Stage",
                remarksLabel: "Survey Remarks",
                copyTextReport: "Copy Text",
                exportPdfA4: "Share / Save PDF",
                printA4: "Print A4",
                editVessel: "Edit Vessel Profile",
                vesselManagement: "Vessel Management",
                newVessel: "+ New Vessel",
                savedSurveys: "Saved Surveys",
                saveSurvey: "Save Survey",
                loadMeridianDemo: "Load MV Meridian Demo",
                resetInputs: "Reset Inputs (Keep Vessel)",
                importCsv: "Import CSV",
                pasteCsv: "Paste CSV",
                sampleCsv: "Sample CSV",
                copyCsv: "Copy CSV",
                exportJson: "Export Vessel JSON",
                exportFleetJson: "Export Fleet JSON",
                importJson: "Import JSON",
                autoSpaceLcg: "Auto-Space LCG",
                loadDefaultPreset: "Load Default",
                dayMode: "Day Maritime",
                nightBridge: "Night Bridge",
                saveClose: "Done",
                cancel: "Cancel",
                confirm: "Confirm",
                deleteLabel: "Delete",
                holdCountLabel: "Number of Holds (2–12)",
                vesselParticulars: "Vessel Particulars",
                draftMarkOffsets: "Draft Mark Offsets (Set A)",
                markSetBAndLbm: "Set B Marks & LBM Overrides",
                holdParticulars: "Cargo Hold LCG & Capacity",
                hydroTableRows: "Hydrostatic Table",
                rustEngineBadge: "Rust Core"
            )
        case .vi:
            return MaritimeStrings(
                appTitle: "Giám Định Mớn & Chỉnh Trim",
                tabSurvey: "Giám định",
                tabDeductibles: "Khấu trừ",
                tabTrimming: "Chỉnh Trim",
                tabLoadable: "Sản lượng",
                tabRob: "Bảng ROB",
                tabTable: "Bảng Trim",
                tabReport: "Báo cáo",
                stageInitial: "Ban đầu",
                stageIntermediate: "Trung gian",
                stageFinal: "Sau cùng",
                observedDrafts: "Mớn nước đọc được (m)",
                perpCorrections: "Hiệu chỉnh đường vuông góc",
                portLabel: "Trái (P)",
                stbdLabel: "Phải (S)",
                meanLabel: "TB",
                corrLabel: "Hiệu chỉnh",
                hydrostaticsSource: "Nguồn thủy tĩnh",
                hydroTableMode: "Bảng (CSV)",
                hydroManualMode: "Nhập tay (2 Khối)",
                autoFillStep: "Tự điền bước",
                dockDensity: "Tỷ trọng cầu cảng (t/m³)",
                deductiblesTitle: "Khấu trừ & Hằng số (MT)",
                liveSurveyResult: "Kết quả Draft Survey",
                quarterMean: "Mớn Quarter Mean (QM)",
                trueTrim: "Độ chúi thực (True Trim)",
                apparentTrim: "Độ chúi biểu kiến",
                hogSag: "Vồng / Võng (Hog/Sag)",
                lookupDraft: "Mớn tra bảng (QM − Ky)",
                firstTrimCorr: "Hiệu chỉnh Trim 1 (FTC)",
                secondTrimCorr: "Hiệu chỉnh Trim 2 (STC)",
                densityCorr: "Hiệu chỉnh tỷ trọng",
                correctedDisp: "Giãn nước hiệu chỉnh",
                netDisp: "Giãn nước ròng (Net)",
                dwtLabel: "Trọng tải (DWT)",
                cargoOnBoard: "Hàng trên tàu (Ước tính)",
                cargoLoaded: "Lượng hàng đã xếp",
                cargoDischarged: "Lượng hàng đã dỡ",
                remainingBl: "Hàng còn lại theo B/L",
                sendToTrimming: "Chuyển mớn sang Chỉnh Trim →",
                trimMode2H: "2 Hầm (LCG)",
                trimMode3H: "3 Hầm (Bảng)",
                cargoSourceAuto: "Tự động (B/L)",
                cargoSourceManual: "Nhập tay",
                cargoSourceMaxDraft: "Max Mớn giữa",
                initialDraftsTrim: "Mớn nước trước khi rót (m)",
                syncFromSurvey: "↓ Lấy từ Giám định",
                requiredTrim: "Độ chúi yêu cầu (m)",
                byStern: "Chúi lái (+)",
                byHead: "Chúi mũi (−)",
                evenKeel: "Cân bằng",
                maxMidDraft: "Mớn giữa tối đa (m)",
                loadToMaxDraft: "Xếp tới Max Draft",
                limitToBl: "Giới hạn theo B/L",
                selectHoldsHint: "Chạm chọn hầm để chỉnh trim",
                holdDistribution: "Phân bổ hàng các hầm",
                pouringSequence: "Trình tự rót hàng & Mớn từng bước",
                swapOrder: "⇄ Đổi thứ tự",
                copyTrimReport: "Chép báo cáo",
                constraint3h: "Ràng buộc 3 hầm",
                fixedHold: "Cố định 1 hầm",
                ratioHold: "Theo tỷ lệ",
                equalMid: "Hầm giữa = W/3",
                loadableTitle: "Tính sản lượng xếp tối đa",
                startRob: "ROB khởi hành (MT)",
                pullFromSurvey: "↓ Từ Giám định",
                autoFillMinRob: "⚡ ROB tối thiểu",
                applyAsTargetBl: "Áp dụng làm B/L mục tiêu",
                copyLoadableReport: "Chép báo cáo",
                resetRobEdits: "Xóa ô sửa đè",
                voyagePorts: "Hành trình đa cảng",
                addPort: "+ Thêm cảng",
                hideAll: "Thu gọn",
                showAll: "Mở tất cả",
                cubicCapacity: "Giới hạn thể tích hầm",
                allConstraints: "So sánh các giới hạn",
                maxLoadableCargo: "Sản lượng xếp tối đa",
                governingLimit: "Giới hạn khống chế",
                reserveDays: "Ngày dự phòng",
                stowageFactor: "Hệ số chất xếp",
                safetyMargin: "Dự phòng an toàn",
                trimmingTableTitle: "Bảng Even-Keel Trimming",
                liveQmLookup: "Tra cứu nhanh theo mớn QM",
                draftCol: "Mớn",
                dispCol: "Giãn nước",
                reportTitle: "Báo cáo Draft Survey",
                compareInitFinal: "Ban đầu → Sau cùng",
                compareInitInter: "Ban đầu → Trung gian",
                singleStage: "Một kỳ",
                remarksLabel: "Ghi chú báo cáo",
                copyTextReport: "Chép văn bản",
                exportPdfA4: "Lưu / Chia sẻ PDF",
                printA4: "In A4",
                editVessel: "Hồ sơ thông số tàu",
                vesselManagement: "Quản lý đội tàu",
                newVessel: "+ Tạo tàu mới",
                savedSurveys: "Hồ sơ đã lưu",
                saveSurvey: "Lưu hồ sơ",
                loadMeridianDemo: "Nạp mẫu MV Meridian",
                resetInputs: "Đặt lại số liệu (Giữ tàu)",
                importCsv: "Nhập CSV",
                pasteCsv: "Dán CSV",
                sampleCsv: "CSV mẫu",
                copyCsv: "Chép CSV",
                exportJson: "Xuất JSON tàu",
                exportFleetJson: "Xuất cả đội tàu",
                importJson: "Nhập JSON",
                autoSpaceLcg: "Chia đều LCG",
                loadDefaultPreset: "Nạp mặc định",
                dayMode: "Chế độ Ngày",
                nightBridge: "Buồng lái Đêm",
                saveClose: "Xong",
                cancel: "Hủy",
                confirm: "Xác nhận",
                deleteLabel: "Xóa",
                holdCountLabel: "Số hầm hàng (2–12)",
                vesselParticulars: "Thông số kỹ thuật tàu",
                draftMarkOffsets: "Vị trí thước mớn (Bộ A)",
                markSetBAndLbm: "Bộ thước B & Ghi đè LBM",
                holdParticulars: "LCG & Dung tích các hầm",
                hydroTableRows: "Bảng thủy tĩnh",
                rustEngineBadge: "Lõi Rust"
            )
        }
    }
}
