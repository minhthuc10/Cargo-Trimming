# Hướng dẫn chạy & cài đặt trên trình duyệt iOS / iPadOS (iPhone & iPad)

Ứng dụng **Mariner's Draft & Trim** đã được tối ưu và đóng gói sẵn thành **Progressive Web App (PWA)** hoàn chỉnh tại thư mục `docs/`, hỗ trợ chạy trực tiếp trên **Safari (iOS / iPadOS)** và cài đặt ra Màn hình chính (**Add to Home Screen**) để hoạt động **100% offline ngoài biển** như một ứng dụng native.

---

## Những nâng cấp dành riêng cho iOS / iPadOS

1. **Cài đặt như ứng dụng thật (Offline PWA):**
   - Tích hợp `docs/manifest.webmanifest`, `docs/sw.js` (Service Worker cache toàn bộ tài nguyên), `apple-touch-icon.png` (180×180), `viewport-fit=cover` và thanh trạng thái đồng bộ với *Night Bridge Mode*.
   - Sau lần mở đầu tiên có mạng, toàn bộ ứng dụng chạy **100% không cần Internet**.
2. **Tối ưu nhập liệu & chống giật zoom Safari:**
   - Tự động áp dụng `font-size: 16px` cho mọi ô nhập trên iOS/iPadOS để Safari **không tự động zoom** mỗi khi chạm vào ô nhập số.
   - Tự động mở **bàn phím số (`decimal`)** cho các ô số dương (mớn nước, khấu trừ, nhiên liệu, tỷ trọng...) và bổ sung nút **`±` ngay trên thanh tiêu đề** để đảo dấu 1 chạm mà không làm ẩn bàn phím.
   - Hỗ trợ đầy đủ vùng an toàn (*Notch / Dynamic Island / Home Indicator*) và mở rộng bố cục cho màn hình rộng **iPadOS** (`≥ 820px`).
3. **Xuất báo cáo PDF A4 & Sao lưu JSON chuẩn iOS Share Sheet (100% Offline):**
   - Tích hợp bộ vẽ **PDF A4 thuần JavaScript** tái tạo đúng bố cục của `SurveyPdf.kt` (hỗ trợ đầy đủ tiếng Việt & ký hiệu hàng hải `±`, `Δ`, `m³`, không cần thư viện ngoài).
   - Khi bấm **Share / Save PDF** hoặc **Export JSON** trên iPhone/iPad: mở thẳng **iOS Share Sheet** để *Lưu vào Tệp (Save to Files)*, *AirDrop*, *Gửi Email / Zalo / WhatsApp*.
   - Có thêm nút **Print / AirPrint A4** cho phép in trực tiếp từ trình duyệt.
4. **Sửa lỗi chọn file trên ứng dụng Tệp (Apple Files):**
   - Gỡ bỏ bộ lọc MIME gây xám file trên iOS/iPadOS để luôn chọn được file bảng thủy tĩnh `.csv`/`.txt` và hồ sơ tàu `.json` từ *iCloud Drive* hoặc *Trên iPhone/iPad của tôi*.

---

## Cách sử dụng trên iPhone & iPad

### Cách 1: Cài đặt PWA Offline qua GitHub Pages (Khuyên dùng)

1. Push toàn bộ mã nguồn (bao gồm thư mục `docs/`) lên nhánh `main` của repository GitHub.
2. Vào **GitHub Repository → Settings → Pages**:
   - **Source:** chọn `Deploy from a branch`
   - **Branch:** chọn `main` và thư mục `/docs` → bấm **Save**.
3. Sau ~1 phút, mở đường dẫn trên **Safari** của iPhone / iPad:
   `https://<username>.github.io/Cargo-Trimming/`
4. Trên **Safari**, bấm nút **Chia sẻ (Share — ô vuông có mũi tên lên)** → chọn **Thêm vào MH chính (Add to Home Screen)** → **Thêm (Add)**.
5. Mở biểu tượng **Draft & Trim** từ màn hình chính: ứng dụng chạy toàn màn hình không thanh địa chỉ và dùng được **offline hoàn toàn**.

> **Lưu ý:** Trên iOS/iPadOS, nên dùng **Safari** để cài đặt ra Màn hình chính và đảm bảo dữ liệu `localStorage` được lưu bền vững. Nên định kỳ sao lưu đội tàu bằng **Vessel Management → Export All (.json)** vào *Tệp (Files)*.

### Cách 2: Chạy trong mạng LAN nội bộ trên tàu (không cần Internet)

Nếu muốn chia sẻ nhanh cho nhiều iPhone/iPad trên cùng Wi-Fi nội bộ của tàu từ máy tính buồng lái:

```bash
cd docs
python3 -m http.server 8080
```

Sau đó mở `http://<IP-máy-tính>:8080` trên Safari của iPhone/iPad. *(Lưu ý: Service Worker offline yêu cầu HTTPS hoặc `localhost`, nên để cài PWA offline vĩnh viễn hãy dùng Cách 1 qua HTTPS).*

### Cách 3: Dùng file HTML độc lập

File `cargo-trimming.html` (đồng bộ cùng mã nguồn) đã có sẵn đầy đủ tính năng iOS/iPadOS (chống zoom, bàn phím số, xuất PDF offline, Share Sheet) và có thể mở trực tiếp trên trình duyệt mà không cần file đi kèm.

---

## Đồng bộ mã nguồn khi chỉnh sửa sau này

Nguồn chuẩn duy nhất là `app/src/main/assets/index.html`. Mỗi khi chỉnh sửa xong, chỉ cần chạy:

```bash
python3 scripts/build_web_pwa.py
```

Lệnh này sẽ tự động cập nhật lại `docs/index.html` (bản PWA cho iOS/iPadOS) cùng `cargo-trimming.html` và `draft-survey-cargo-trimming.html`.
