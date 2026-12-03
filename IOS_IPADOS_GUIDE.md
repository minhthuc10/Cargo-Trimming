# Hướng dẫn sử dụng trên iOS / iPadOS (Liquid Glass UI — PWA & File `.ipa`)

Ứng dụng **Mariner's Draft & Trim** hiện hỗ trợ **2 hình thức đầy đủ cho iPhone & iPad**, cùng sử dụng chung giao diện **Liquid Glass (iOS 26 style)** hỗ trợ cả **Day Maritime Glass** và **Night Bridge Dark Glass**:

1. **Web App / Offline PWA** tại thư mục `docs/` (không cần cài đặt phức tạp, chia sẻ 1 đường link cho bất kỳ ai).
2. **Ứng dụng iOS / iPadOS native (`.ipa`)** tại thư mục `ios/` — tự động biên dịch bằng Xcode trên `macos-latest` qua **GitHub Actions**.

---

## 1. Giao diện Liquid Glass (iOS 26)

- **Floating Liquid Glass Dock:** thanh điều hướng dạng viên thuốc kính nổi phía dưới với thấu kính highlight cho tab đang chọn và vùng an toàn chuẩn cho Home Indicator.
- **Kính mờ quang học (`backdrop-filter: blur() saturate()`):** áp dụng đồng bộ trên Header, Cards, Segmented Controls, Drawer, Modal, Sticky Deductibles Bar và các ô nhập liệu.
- **Day & Night Bridge Mode:** nền khí quyển hàng hải ban ngày dịu mắt và nền xanh thẫm buồng lái ban đêm (giữ nguyên độ tương phản số liệu sắc nét).
- **Tối ưu iOS / iPadOS:** chống Safari tự động zoom (`16px` input), tự bật bàn phím số `decimal`, nút **`±`** trên thanh tiêu đề đảo dấu 1 chạm, bố cục rộng cho iPad (`≥ 820px`), xuất **PDF A4 offline** + **JSON** qua iOS Share Sheet và **AirPrint**.

---

## 2. Cách 1: Dùng ngay qua trình duyệt Safari / PWA Offline (Khuyên dùng cho mọi người)

- Mở đường dẫn trên **Safari** (iPhone hoặc iPad — **không cần tài khoản GitHub**):
  `https://minhthuc10.github.io/Cargo-Trimming/`
- Bấm **Share (`⎋`) → Add to Home Screen → Add**.
- Mở biểu tượng từ Màn hình chính để chạy toàn màn hình và dùng **100% offline ngoài biển**.

---

## 3. Cách 2: Tải & cài đặt file `.ipa` (Build tự động bằng GitHub Actions)

### Tự động build file `DraftTrim-iOS-unsigned.ipa`
Mỗi khi push thay đổi lên nhánh `main` (hoặc bấm **Run workflow** thủ công):
1. Vào tab **Actions** trên GitHub → chọn workflow **Build iOS IPA (Unsigned)**.
2. Mở lần chạy mới nhất (màu xanh ✓) → kéo xuống mục **Artifacts** → tải **`DraftTrim-iOS-unsigned-ipa`** (giải nén sẽ được file `DraftTrim-iOS-unsigned.ipa`).

### Tính năng Native có trong bản `.ipa` (`ios/DraftTrim/WebViewController.swift`)
- Chạy `WKWebView` toàn màn hình edge-to-edge cho cả iPhone & iPad (hỗ trợ Split View).
- Cầu nối native `iosBridge`:
  - Mở thẳng **iOS Share Sheet** (`UIActivityViewController`) cho file PDF A4 & JSON (tương thích cả iPad popover).
  - In trực tiếp qua **AirPrint** (`UIPrintInteractionController`).
  - Đồng bộ màu thanh trạng thái (`preferredStatusBarStyle`) theo *Night Bridge Mode*.
  - Phản hồi rung nhẹ (`UIImpactFeedbackGenerator`) khi chuyển tab & sao chép trực tiếp vào Clipboard hệ thống.

### Cách cài file `.ipa` unsigned lên iPhone / iPad
Vì iOS yêu cầu chữ ký ứng dụng trước khi cài `.ipa`, bạn có thể dùng một trong các công cụ sau:
- **Sideloadly** (Windows / macOS) hoặc **AltStore / SideStore**: ký bằng Apple ID miễn phí (cần làm mới mỗi 7 ngày).
- **TrollStore** (nếu máy hỗ trợ) hoặc chứng chỉ doanh nghiệp / chứng chỉ cá nhân (**ESign / Feather / Apple Developer \$99/năm**): cài vĩnh viễn không cần làm mới 7 ngày.

---

## 4. Đồng bộ mã nguồn khi chỉnh sửa sau này

Nguồn chuẩn duy nhất là `app/src/main/assets/index.html`. Mỗi khi chỉnh sửa xong, chạy:

```bash
python3 scripts/build_web_pwa.py
```

Lệnh này tự động cập nhật đồng thời:
- `docs/index.html` (Web PWA)
- `ios/DraftTrim/Web/index.html` (Native iOS `.ipa`)
- `cargo-trimming.html` & `draft-survey-cargo-trimming.html` (HTML độc lập)
