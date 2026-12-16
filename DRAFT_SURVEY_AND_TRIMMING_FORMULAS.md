# Quy trình & Công thức tính Draft Survey và Cargo Trimming

Tài liệu này tổng hợp toàn bộ quy trình, quy ước dấu, hệ tọa độ và công thức tính toán hiện đang được triển khai trong ứng dụng (`web/src/app-template.html`, biên dịch và đồng bộ sang Android APK, iOS IPA, PWA và bản HTML độc lập) để đối chiếu và kiểm tra.

---

## 1. Quy ước dấu & Hệ tọa độ chuẩn

### 1.1. Trim (Độ chúi)
- **Chúi lái (By Stern):** dấu dương ($+$), $Trim = D_a - D_f > 0$.
- **Chúi mũi (By Head):** dấu âm ($-$), $Trim = D_a - D_f < 0$.
- **Cân bằng (Even Keel):** $Trim = 0$.
- Nếu người dùng nhập số âm vào ô Required Trim, ứng dụng luôn hiểu là chúi mũi ($-$) bất kể nút chọn Stern/Head.

### 1.2. Hệ tọa độ dọc tàu thống nhất cho LCF và LCG (Midship: $+ \text{Aft} / - \text{Fwd}$)
Ứng dụng quy đổi toàn bộ **LCF** và **LCG các hầm hàng** về gốc tại **Giữa tàu (Midship $\otimes$)**:
- **Về phía Lái (Aft):** dương ($+$).
- **Về phía Mũi (Fwd):** âm ($-$).

**Tự động quy đổi nếu dữ liệu nhập theo AP hoặc đảo dấu:**
- **LCF (`lcfMidshipAftPos`):**
  - Nếu $LBP > 0$ và $\text{LCF} \ge 0.25 \cdot LBP$ (nhận diện là đo từ AP, chiều dương về mũi):
    $$\text{LCF}_{\text{mid}} = \frac{LBP}{2} - \text{LCF}_{\text{AP}}$$
  - Ngược lại giữ nguyên $\text{LCF}_{\text{mid}} = \text{LCF}$.
- **LCG hầm hàng (`resolveHoldLcgMidship`):** hầm được đánh thứ tự từ Mũi (CH1) đến Lái (CHn), xét các hầm có giá trị hữu hạn:
  - Nếu mọi LCG hữu hạn $\ge 0$, $\text{LCG}_{\text{đầu}} > \text{LCG}_{\text{cuối}}$ và $\text{LCG}_{\text{đầu}} > 0.5 \cdot LBP$ (đo từ AP): $\text{LCG}_{\text{mid}, i} = \frac{LBP}{2} - \text{LCG}_i$.
  - Ngược lại nếu $\text{LCG}_{\text{đầu}} > \text{LCG}_{\text{cuối}}$ (Midship theo quy ước $+\text{Fwd}/-\text{Aft}$): $\text{LCG}_{\text{mid}, i} = -\text{LCG}_i$.
  - Ngược lại giữ nguyên $\text{LCG}_{\text{mid}, i} = \text{LCG}_i$.
- **Khoảng cách LCF tính từ AP** (dùng để chia tỷ lệ mớn Mũi/Lái):
  $$x_{\text{LCF,AP}} = \text{clamp}\!\left(\frac{LBP}{2} - \text{LCF}_{\text{mid}},\; 0.1 \cdot LBP,\; 0.9 \cdot LBP\right)$$

### 1.3. Hệ tọa độ vị trí thước mớn nước (Draft Mark Offsets)
Trục dọc đặt gốc tại **FP ($x = 0$)**, chiều dương hướng về **AP ($x = LBP$)**:
- $d_F$ (`fwdOffset`): khoảng cách thước mớn Mũi so với FP (dương nếu thước lùi về phía lái so với FP, ví dụ $+3.2\text{ m}$).
- $d_M$ (`midOffset`): khoảng cách thước mớn Giữa so với Midship (dương nếu lùi về lái, âm nếu tiến về mũi).
- $d_A$ (`aftOffset`): khoảng cách thước mớn Lái so với AP (âm nếu thước nằm phía trước AP, ví dụ $-8.5\text{ m}$).

Điều kiện hình học hợp lệ:
$$d_F < \left(\frac{LBP}{2} + d_M\right) < \left(LBP + d_A\right)$$

---

## 2. Quy trình & Công thức tính Draft Survey

Hàm thực thi: `computeSurveyStage(stageIdx)` và `recomputeAllSurveys()`. Áp dụng độc lập cho 3 giai đoạn: **Initial (0)**, **Intermediate (1)**, **Final (2)**.

### Bước 2.1: Mớn nước trung bình đọc được (Observed Drafts), Tính mớn bên đối diện theo List & Apparent Trim
- **Tính mớn nước bên đối diện khi chỉ đọc được 1 mạn (`resolveStageDrafts`):**
  - Cho phép nhập **Breadth at Midship ($B_{\text{mid}}$)** (mặc định tại giữa tàu và làm giá trị dự phòng) cùng bảng **Breadth at FWD & AFT Marks theo mớn nước** (`Draft | B_FWD | B_AFT`, nội suy tuyến tính theo mớn thực, kẹp biên ngoài khoảng bảng).
  - Nhập độ nghiêng **List** theo góc $\theta$ (độ, chiều `Port` / `0°` / `Stbd`) **hoặc** độ chênh mớn giữa hai mạn Midship $\Delta M$ (cm):
    $$\tan(\theta) = \begin{cases} \tan\!\left(\dfrac{\theta^\circ \cdot \pi}{180}\right) & \text{(nhập theo độ)} \\[6pt] \dfrac{\Delta M / 100}{B_{\text{mid}}} & \text{(nhập theo chênh mớn Midship cm)} \end{cases}$$
  - Tại trạm $k \in \{\text{FWD}, \text{MID}, \text{AFT}\}$ với bề rộng $B_k$ tại thước mớn:
    $$\Delta D_k = B_k \cdot \tan(\theta)$$
    - Nghiêng **Port** ($D_P > D_S$): $D_S = D_P - \Delta D_k$, hoặc $D_P = D_S + \Delta D_k$.
    - Nghiêng **Stbd** ($D_S > D_P$): $D_S = D_P + \Delta D_k$, hoặc $D_P = D_S - \Delta D_k$.
  - Tại FWD & AFT, lặp 3 bước hội tụ giữa $D_{\text{mean}} = \frac{D_P + D_S}{2}$ và $B_k(D_{\text{mean}})$ để nội suy bề rộng chính xác theo mớn trung bình.

- Từ 6 số đọc mớn nước (đọc trực tiếp hoặc tính từ List; tất cả $> 0$):
$$D_{a,\text{obs}} = \frac{A_P + A_S}{2}, \qquad D_{m,\text{obs}} = \frac{M_P + M_S}{2}, \qquad D_{f,\text{obs}} = \frac{F_P + F_S}{2}$$
$$T_{\text{app}} = D_{a,\text{obs}} - D_{f,\text{obs}}$$

### Bước 2.2: Khoảng cách giữa hai thước mớn Mũi – Lái (LBM)
$$LBM_{\text{geom}} = (LBP + d_A) - d_F$$
- Nếu người dùng chọn cùng bộ thước (A hoặc B) cho cả Mũi và Lái và có nhập tay $LBM_{\text{entered}}$:
  - Kiểm tra $|LBM_{\text{entered}} - LBM_{\text{geom}}| \le 0.01\text{ m}$; nếu hợp lệ thì dùng $LBM = LBM_{\text{entered}}$, ngược lại báo lỗi.
- Nếu không nhập tay: dùng $LBM = LBM_{\text{geom}}$.

### Bước 2.3: Hiệu chỉnh mớn về các đường vuông góc (Stem/Stern/Mid Perpendiculars)
Độ dốc mặt nước:
$$s = \frac{T_{\text{app}}}{LBM}$$

Hiệu chỉnh và mớn nước thực tại các đường vuông góc (AP, MP, FP):
$$\Delta D_a = -s \cdot d_A, \qquad \Delta D_m = -s \cdot d_M, \qquad \Delta D_f = -s \cdot d_F$$
$$D_a = D_{a,\text{obs}} + \Delta D_a, \qquad D_m = D_{m,\text{obs}} + \Delta D_m, \qquad D_f = D_{f,\text{obs}} + \Delta D_f$$
$$T_{\text{true}} = D_a - D_f$$

### Bước 2.4: Mớn trung bình, Quarter Mean (QM), Độ võng (Hog/Sag) & Mớn tra bảng
$$D_{\text{end}} = \frac{D_f + D_a}{2}$$
$$D_{\text{MoM}} = \frac{D_{\text{end}} + D_m}{2}$$
$$QM = \frac{D_{\text{MoM}} + D_m}{2} = \frac{D_a + D_f + 6 D_m}{8}$$
$$\text{Deflection (Hog/Sag)} = D_m - D_{\text{end}}$$
- $\text{Deflection} > 0$: **Sag** (võng giữa).
- $\text{Deflection} < 0$: **Hog** (vồng giữa).

Hiệu chỉnh bề dày ky (Keel Thickness, $t_{\text{keel}} \ge 0$):
$$D_{\text{lookup}} = QM - t_{\text{keel}} \quad (> 0)$$

### Bước 2.5: Tra bảng Thủy tĩnh (Hydrostatic Interpolation)
- **Chế độ Table CSV (`hydroMode = "csv"`):** nội suy tuyến tính theo $D_{\text{lookup}}$ trong bảng thủy tĩnh Even-Keel đã sắp xếp tăng dần & khử trùng mớn (nếu vượt ngoài `[minDraft, maxDraft]` thì kẹp về biên — *clamped*):
  - Tại $D_{\text{lookup}}$: lấy $\Delta_{\text{mean}}$ (`disp`), $TPC$, $\text{LCF}_{\text{raw}}$, $MTC_{\text{mean}}$.
  - Tại $D_{\text{lookup}} - 0.5\text{ m}$ và $D_{\text{lookup}} + 0.5\text{ m}$: lấy $MTC_{-0.5}$ (`mctM`), $MTC_{+0.5}$ (`mctP`).
- **Chế độ Manual (`hydroMode = "manual"`):** nhập theo 2 khối cận dưới / cận trên riêng biệt và nội suy tuyến tính:
  - **Khối 1 (`Disp`, `TPC`, `LCF / LCA` tại $D_{\text{lookup}}$):** nhập $(d_1, \Delta_1, TPC_1, \text{LCF}_1)$ và $(d_2, \Delta_2, TPC_2, \text{LCF}_2)$ với $f = \frac{D_{\text{lookup}} - d_1}{d_2 - d_1}$:
    $$\Delta = \Delta_1 + f(\Delta_2 - \Delta_1), \quad TPC = TPC_1 + f(TPC_2 - TPC_1)$$
    Nếu đầu vào là **LCA** (đo từ AP, $+\text{Fwd}$) và người dùng xác nhận chuyển đổi: $\text{LCF}_i = \frac{LBP}{2} - \text{LCA}_i$, sau đó nội suy tuyến tính theo $f$.
  - **Khối 2 (ô riêng — nội suy $MTC_{+0.5}$ và $MTC_{-0.5}$):** nhập cận $(d_{+,1}, MTC_{+,1}), (d_{+,2}, MTC_{+,2})$ nội suy tại $D_{\text{lookup}} + 0.5\text{ m}$ và cận $(d_{-,1}, MTC_{-,1}), (d_{-,2}, MTC_{-,2})$ nội suy tại $D_{\text{lookup}} - 0.5\text{ m}$; $MTC_{\text{mean}} = \frac{MTC_{-0.5} + MTC_{+0.5}}{2}$.
  - *(Tương thích ngược với các bản backup cũ chỉ lưu trực tiếp 5 giá trị đơn lẻ.)*
- Quy đổi LCF về hệ Midship ($+\text{Aft}/-\text{Fwd}$): ở chế độ CSV dùng $\text{LCF}_{\text{survey}} = \text{lcfMidshipAftPos}(\text{LCF}_{\text{raw}}, LBP)$ (yêu cầu xác nhận người dùng khi phát hiện AP hoặc Midship giảm dần); ở chế độ Manual dùng trực tiếp giá trị đã xác nhận.
- Độ biến thiên MTC trên 1 m mớn nước (tự hiệu chỉnh theo bước mớn thực `hi.draft - lo.draft` hoặc độ dốc đoạn biên nếu sát biên bảng):
  $$\frac{dM}{dZ} = \frac{MTC_{\text{hi}} - MTC_{\text{lo}}}{d_{\text{hi}} - d_{\text{lo}}} \quad (\text{bằng } MTC_{+0.5} - MTC_{-0.5} \text{ trong miền bảng})$$

### Bước 2.6: Hiệu chỉnh Trim (1st & 2nd Trim Corrections — Nemoto)
- **Hiệu chỉnh Trim bậc 1 (1st Trim Correction — mt):**
  $$\text{FTC} = \frac{100 \cdot T_{\text{true}} \cdot TPC \cdot \text{LCF}_{\text{survey}}}{LBP}$$
- **Hiệu chỉnh Trim bậc 2 (2nd Trim Correction — mt):**
  $$\text{STC} = \frac{50 \cdot T_{\text{true}}^2 \cdot (dM/dZ)}{LBP}$$
- **Lượng giãn nước sau hiệu chỉnh Trim:**
  $$\Delta_{\text{trim}} = \Delta_{\text{mean}} + \text{FTC} + \text{STC}$$

### Bước 2.7: Hiệu chỉnh Tỷ trọng nước (Density Correction)
Với $\rho_{\text{dock}}$ là tỷ trọng nước tại cầu cảng và $\rho_{\text{table}}$ là tỷ trọng chuẩn của bảng thủy tĩnh (thường $1.025\text{ t/m}^3$):
$$\Delta_{\text{corr}} = \Delta_{\text{trim}} \cdot \frac{\rho_{\text{dock}}}{\rho_{\text{table}}}$$
$$\text{Density Corr} = \Delta_{\text{corr}} - \Delta_{\text{trim}}$$

### Bước 2.8: Các khoản khấu trừ (Deductibles), Net Displacement, DWT & Cargo
$$\text{Deductibles} = \text{BW} + \text{FW} + \text{HSFO} + \text{VLSFO} + \text{LSMGO} + \text{LO} + \text{Other}$$
$$\Delta_{\text{net}} = \Delta_{\text{corr}} - \text{Deductibles}$$
$$\text{DWT} = \Delta_{\text{corr}} - \text{Lightship} \quad (\text{khi Lightship} > 0)$$
$$\text{Cargo on Board (ước tính 1 kỳ)} = \text{DWT} - \text{Deductibles} - \text{Constant}$$

### Bước 2.9: Lượng hàng đã xếp / dỡ & Hàng còn lại sang Trimming
- So sánh hai kỳ (`Initial → Final` hoặc `Initial → Intermediate` theo cặp đang chọn):
  $$\text{Cargo Change} = \Delta_{\text{net, end}} - \Delta_{\text{net, initial}}$$
  *(Dương = xếp hàng, âm = dỡ hàng. Nếu chỉ có 1 kỳ hợp lệ thì fallback sang `Cargo on Board` của kỳ mới nhất).*
- **Hàng còn lại (Auto Remaining Cargo cho Trimming):**
  $$W_{\text{rem}} = W_{\text{target (B/L)}} - |\text{Cargo Change}|$$

---

## 3. Dựng bảng Even-Keel Trimming Table

Hàm thực thi: `buildTrimmingTable()`, `computeHoldDeltas()`, `lookupTrimTable()`.

Từ bảng thủy tĩnh, ứng dụng dựng bảng Trimming Table tại các mức mớn nguyên mét (cộng thêm `minDraft` và `maxDraft`) cho mỗi đơn vị khối lượng `unitW` (mặc định $100\text{ mt}$):

1. **Độ chìm trung bình (Sinkage — m):**
   $$\text{Sink} = \frac{\text{unitW}}{TPC \cdot 100}$$
2. **Tỷ lệ phân bổ $\Delta Trim$ về Mũi và Lái:**
   $$x_{\text{LCF,AP}} = \text{clamp}\!\left(\frac{LBP}{2} - \text{LCF}_{\text{mid}},\; 0.1 \cdot LBP,\; 0.9 \cdot LBP\right)$$
   $$r_A = \frac{x_{\text{LCF,AP}}}{LBP}, \qquad r_F = 1 - r_A$$
3. **Với mỗi hầm hàng $i$ có tọa độ $\text{LCG}_{\text{mid}, i}$:**
   - Cánh tay đòn về phía lái so với LCF:
     $$arm_i = \text{LCG}_{\text{mid}, i} - \text{LCF}_{\text{mid}}$$
   - Thay đổi Trim (m / `unitW`):
     $$\delta T_i = \frac{\text{unitW} \cdot arm_i}{MTC \cdot 100}$$
   - Thay đổi mớn Lái và mớn Mũi (m / `unitW`):
     $$\delta d_{A, i} = \text{Sink} + \delta T_i \cdot r_A$$
     $$\delta d_{F, i} = \text{Sink} - \delta T_i \cdot r_F$$
     $$\delta d_{\text{Trim}, i} = \delta d_{A, i} - \delta d_{F, i} = \delta T_i$$

Khi tra bảng tại một mớn `targetDraft` bất kỳ (`lookupTrimTable`), ứng dụng tra trực tiếp từ bảng thủy tĩnh đầy đủ (`lookupHydroFull`) và tính ngay `computeHoldDeltas()` để bảo toàn 100% độ mịn của bảng thủy tĩnh gốc (không làm thô theo lưới 1 m).

---

## 4. Mô phỏng Trình tự rót hàng (Pouring Sequence Simulator — Cân bằng bất biến theo thứ tự)

Hàm thực thi: `evalCumulativeDraftState(...)` và `simulatePouringSequence(da0, dm0, df0, orderedSteps, densRatio)`.

Hệ số tỷ trọng nước cầu cảng áp dụng **nhất quán** cho cả 3 chế độ (`Auto`, `Manual`, `Max Draft`):
$$\text{densRatio} = \frac{\rho_{\text{dock}}}{\rho_{\text{table}}}$$

Tại mỗi bước rót $m$ trong trình tự rót, tổng khối lượng và mô-men dọc tích lũy kể từ trạng thái ban đầu $(D_{a,0}, D_{m,0}, D_{f,0})$ là:
$$W_m = \sum_{j=1}^{m} w_j, \qquad M_m = \sum_{j=1}^{m} w_j \cdot \text{LCG}_{\text{mid}, j}$$

Hàm `evalCumulativeDraftState` tích phân điểm giữa $N = 16$ bước con theo đường thẳng từ $0 \to (W_m, M_m)$ (có trừ bề dày ky $t_{\text{keel}}$ khi tra bảng thủy tĩnh và hiệu chỉnh theo $\text{densRatio}$):
- Mỗi bước con $(\Delta W = W_m/N,\; \Delta M = M_m/N)$ cập nhật $\text{Sink} = \frac{\Delta W}{100 \cdot TPC \cdot \text{densRatio}}$, $\delta T = \frac{\Delta M - \Delta W \cdot \text{LCF}_{\text{mid}}}{100 \cdot MTC \cdot \text{densRatio}}$, $\Delta D_a = \text{Sink} + \delta T \cdot r_A$, $\Delta D_f = \text{Sink} - \delta T \cdot r_F$, $\Delta D_m = \frac{\Delta D_a + \Delta D_f}{2}$.
- Trạng thái từng bước trung gian phản ánh đúng mớn/trim thực tế khi rót từng hầm (kèm cảnh báo $Trim < -0.005\text{ m}$ hoặc $Trim > 3.0\text{ m}$), đồng thời **trạng thái cuối cùng và $W_{\max}$ hoàn toàn bất biến theo thứ tự rót** (tuân thủ nguyên lý Archimedes) và bảo toàn độ võng ban đầu $\text{Def}_0$.

---

## 5. Quy trình & Công thức tính Cargo Trimming

### 5.1. Ba nguồn xác định tổng hàng $W$
1. **Auto (Survey):** $W = W_{\text{rem}} = W_{\text{target}} - |\text{Cargo Change}|$ (từ Draft Survey).
2. **Manual:** $W$ do người dùng nhập tay.
3. **Max Draft (Loadline):** tính $W_{\max}$ từ $D_{m,\max}$ (chi tiết ở Mục 5.4).

### 5.2. Chế độ 2 Hầm (`mode === 2` — Phương pháp LCG + Tinh chỉnh phi tuyến)
Đầu vào: $(D_{a,0}, D_{m,0}, D_{f,0})$, $Trim_{\text{req}}$, tổng hàng $W > 0$, 2 hầm chọn có tọa độ $\text{LCG}_1 \ne \text{LCG}_2$ (hệ Midship, $+\text{Aft}/-\text{Fwd}$).

1. **Mớn & Trim ban đầu:**
   $$QM_0 = \frac{D_{a,0} + D_{f,0} + 6 D_{m,0}}{8}, \qquad Trim_0 = D_{a,0} - D_{f,0}$$
   $$\Delta Trim = Trim_{\text{req}} - Trim_0, \qquad \Delta Trim_{\text{cm}} = 100 \cdot \Delta Trim$$
2. **Tra thủy tĩnh tại Mid-QM (có trừ $t_{\text{keel}}$ và áp dụng $\text{densRatio} = \rho_{\text{dock}}/\rho_{\text{table}}$):**
   - Ở `Auto`/`Manual` (và `Max Draft` khi giới hạn theo B/L): $\widehat{\text{Sink}} = \frac{W}{TPC_0 \cdot \text{densRatio} \cdot 100}$, $QM_{\text{mid}} = QM_0 + \frac{\widehat{\text{Sink}}}{2}$.
   - Ở `Max Draft`: $QM_{\text{mid}} = QM_0 + \frac{D_{m,\max} - D_{m,0}}{2}$.
   - Lấy $MTC = MTC_{\text{table}} \cdot \text{densRatio}$, $TPC = TPC_{\text{table}} \cdot \text{densRatio}$, $\text{LCF} = \text{lcfMidshipAftPos}(\text{LCF}_{\text{table}}, LBP)$.
3. **Mômen chúi cần tạo & LCG yêu cầu của lô hàng:**
   $$M_{\text{trim}} = \Delta Trim_{\text{cm}} \cdot MTC, \qquad arm_{\text{req}} = \frac{M_{\text{trim}}}{W}, \qquad \text{LCG}_{\text{req}} = \text{LCF} + arm_{\text{req}}$$
4. **Giải hệ 2 phương trình sơ bộ và tinh chỉnh 1D (`refineTwoHoldTrim`) trên cân bằng phi tuyến:**
   $$W_1 = W \cdot \frac{\text{LCG}_{\text{req}} - \text{LCG}_2}{\text{LCG}_1 - \text{LCG}_2}, \qquad W_2 = W - W_1$$
   - Ở chế độ `Auto`/`Manual` và `Max Draft (B/L Cap)`, chạy Newton 1D giữ nguyên tổng $W$ để sai số $|Trim_{\text{final}} - Trim_{\text{req}}| < 0.1\text{ mm}$.
   - Nếu $W_1 < 0$ hoặc $W_2 < 0$: cảnh báo *Out of range* ($\text{LCG}_{\text{req}}$ nằm ngoài khoảng giữa 2 hầm).
5. **Chạy `simulatePouringSequence`** theo thứ tự rót người dùng chọn để ra mớn sau từng bước và mớn cuối cùng.

---

### 5.3. Chế độ 3 Hầm (`mode === 3` — Phương pháp Trimming Table)
Đầu vào: $(D_{a,0}, D_{m,0}, D_{f,0})$, $Trim_{\text{req}}$, tổng hàng $W > 0$, 3 hầm chọn (chỉ số slot $0, 1, 2$ theo thứ tự từ Mũi đến Lái).

Tại `solveLu` (tra tại $QM_{\text{mid}}$), tính độ biến đổi mớn trên mỗi **1 mt** cho từng hầm $s \in \{0, 1, 2\}$ (với $k_{\text{eff}} = 1 / \text{densRatio}$):
$$a_s = \frac{\delta d_{A,s}}{\text{unitW}} \cdot k_{\text{eff}}, \qquad f_s = \frac{\delta d_{F,s}}{\text{unitW}} \cdot k_{\text{eff}}, \qquad t_s = a_s - f_s$$

Hệ phương trình chung cho 3 hầm:
$$\begin{cases} W_0 + W_1 + W_2 = W \\ W_0 t_0 + W_1 t_1 + W_2 t_2 = \Delta Trim \end{cases}$$

Cần thêm 1 ràng buộc thứ 3 do người dùng chọn:

#### Ràng buộc 1 — `FIXED` (Cố định khối lượng 1 hầm $f$, giải 2 hầm còn lại $A, B$)
- $W_f = W_{\text{fixed}}$
- $W_{\text{rem}} = W - W_f$, $\quad \Delta T_{\text{rem}} = \Delta Trim - W_f \cdot t_f$
- Nếu $|t_A - t_B| \ge 10^{-10}$:
  $$W_A = \frac{\Delta T_{\text{rem}} - W_{\text{rem}} \cdot t_B}{t_A - t_B}, \qquad W_B = W_{\text{rem}} - W_A$$

#### Ràng buộc 2 — `RATIO` (Tỷ lệ $r_A : r_B$ giữa 2 hầm $A, B$, giải cùng hầm thứ 3 là $C$)
- Với $r_A \ge 0,\; r_B \ge 0,\; r_A + r_B > 0$:
  $$\alpha = \frac{r_A}{r_A + r_B}, \qquad t_{AB} = \alpha \cdot t_A + (1 - \alpha) \cdot t_B$$
- Nếu $|t_{AB} - t_C| \ge 10^{-10}$:
  $$W_{AB} = \frac{\Delta Trim - W \cdot t_C}{t_{AB} - t_C}$$
  $$W_A = \alpha \cdot W_{AB}, \qquad W_B = (1 - \alpha) \cdot W_{AB}, \qquad W_C = W - W_{AB}$$

#### Ràng buộc 3 — `EQUAL_MID` (Hầm giữa nhận $W/3$, giải hầm đầu $0$ và hầm cuối $2$)
- $W_1 = \frac{W}{3}$
- $W_{\text{rem}} = W - W_1$, $\quad \Delta T_{\text{rem}} = \Delta Trim - W_1 \cdot t_1$
- Nếu $|t_0 - t_2| \ge 10^{-10}$:
  $$W_0 = \frac{\Delta T_{\text{rem}} - W_{\text{rem}} \cdot t_2}{t_0 - t_2}, \qquad W_2 = W_{\text{rem}} - W_0$$

Sau khi giải $(W_0, W_1, W_2)$ sơ bộ (có kiểm tra hữu hạn toàn bộ $a_s, f_s, t_s$ và mẫu số $|denom| \ge 10^{-10}$), ở chế độ `Auto`/`Manual` và `Max Draft (B/L Cap)`, ứng dụng chạy tinh chỉnh Newton 1D (`refineThreeHoldTrim`) trên cân bằng phi tuyến giữ nguyên tổng $W$ và ràng buộc 3 hầm đã chọn để sai số $|Trim_{\text{final}} - Trim_{\text{req}}| < 0.1\text{ mm}$. Nếu Draft Survey đang ở chiều xả hàng (`isDischarging = true`), chế độ `Auto` sẽ chặn và yêu cầu chuyển sang `Manual` hoặc `Max Draft`.

---

### 5.4. Chế độ Max Draft theo Max mớn giữa — Loadline (`cargoSource === "maxdraft"`)

Áp dụng cho **cả 2 hầm và 3 hầm**, mục tiêu tìm lượng hàng lớn nhất $W_{\max}$ sao cho sau khi rót xong thì **$D_{m,\text{final}} = D_{m,\max}$** (mớn tại midship không vượt quá Loadline) và **$Trim_{\text{final}} = Trim_{\text{req}}$**.

#### Bước A: Lấy tỷ trọng nước cầu cảng (`getTrimDockDensity`)
Ưu tiên lấy $\rho_{\text{dock}}$ từ kỳ Draft Survey đang dùng cho Trimming (rồi lần lượt Final → Intermediate → Initial); nếu chưa nhập thì fallback về $\rho_{\text{table}}$.
$$\text{densRatio} = \frac{\rho_{\text{dock}}}{\rho_{\text{table}}}$$

#### Bước B: Ước tính $W_{\max}$ sơ bộ (`computeMaxCargoByMidDraft`)
1. **Kiểm tra điều kiện biên:**
   $$\Delta D_m = D_{m,\max} - D_{m,0}$$
   Nếu $\Delta D_m \le 0$: dừng và báo lỗi *"Current MID draft already meets or exceeds Max MID Draft"*.
2. **Bảo toàn độ võng (Hog/Sag) & Mớn đích:**
   $$\text{Def}_0 = D_{m,0} - \frac{D_{a,0} + D_{f,0}}{2}$$
   $$D_a^* = D_{m,\max} - \text{Def}_0 + \frac{Trim_{\text{req}}}{2}, \qquad D_f^* = D_{m,\max} - \text{Def}_0 - \frac{Trim_{\text{req}}}{2}$$
   $$QM_{\text{target}} = \frac{D_a^* + D_f^* + 6 D_{m,\max}}{8} = QM_0 + \Delta D_m, \qquad QM_{\text{mid}} = QM_0 + \frac{\Delta D_m}{2}$$
3. **Bù ảnh hưởng của Trim lên mớn giữa (do tàu chúi quanh LCF):**
   Vì $\Delta D_m = \frac{\Delta D_a + \Delta D_f}{2} = \text{Sink} - \Delta Trim \cdot \frac{\text{LCF}_{\text{eff}}}{LBP}$ (với $\text{LCF}_{\text{eff}} = \frac{LBP}{2} - x_{\text{LCF,AP}}$), nên độ chìm thuần còn được phép là:
   $$\text{TrimEffect} = \Delta Trim \cdot \frac{\text{LCF}_{\text{eff}}}{LBP}$$
   $$\text{Sink} = \Delta D_m + \text{TrimEffect}$$
   *(Nếu $\text{Sink} \le 0$: báo lỗi vì chỉ riêng thay đổi trim đã đẩy mớn giữa vượt $D_{m,\max}$.)*
4. **Lượng hàng tối đa ước tính (có hiệu chỉnh tỷ trọng nước):**
   $$TPC_{\text{eff}} = TPC_{\text{table}}(QM_{\text{mid}}) \cdot \frac{\rho_{\text{dock}}}{\rho_{\text{table}}}$$
   $$\widehat{W}_{\max} = \text{Sink} \cdot 100 \cdot TPC_{\text{eff}}$$

#### Bước C: Tinh chỉnh chính xác bằng Newton 2×2 trên trình mô phỏng rót hàng
Để triệt tiêu sai lệch giữa công thức tuyến tính tại $QM_{\text{mid}}$ và mô phỏng rót từng hầm theo Trimming Table (`simulatePouringSequence`), ứng dụng giải hệ phi tuyến 2 phương trình:
$$F(\mathbf{x}) = \begin{bmatrix} D_{m,\text{final}}(\mathbf{x}) - D_{m,\max} \\ Trim_{\text{final}}(\mathbf{x}) - Trim_{\text{req}} \end{bmatrix} = \mathbf{0}$$

- **Với 2 hầm (`solveTwoHoldMaxDraft`):** ẩn số $\mathbf{x} = (W_A, W_B)$ theo đúng thứ tự rót đang chọn; tổng hàng tinh chỉnh $W_{\max} = W_A + W_B$.
- **Với 3 hầm (`solveThreeHoldMaxDraft`):** ẩn số $\mathbf{x} = (W,\; \Delta Trim_{\text{in}})$, trong đó mỗi lần đánh giá gọi lại `allocateThreeHolds(W, ..., ΔTrim_in, densRatio)` để **giữ đúng 100% ràng buộc 3 hầm** (`FIXED` / `RATIO` / `EQUAL_MID`), sau đó chạy `simulatePouringSequence`.
- **Thuật toán:**
  - Tính ma trận Jacobian $2\times 2$ bằng sai phân hữu hạn.
  - Bước Newton $\Delta \mathbf{x} = -J^{-1} F(\mathbf{x})$ kết hợp giảm bước (backtracking $\alpha \in \{1.0,\; 0.5,\; 0.25,\; 0.1\}$) để đảm bảo sai số $\|F\|_2$ giảm đơn điệu.
  - Điều kiện dừng: $|f_1| < 0.0005\text{ m}$ và $|f_2| < 0.0005\text{ m}$ (sai số $< 0.5\text{ mm}$), tối đa 10 vòng lặp.
  - Nếu không hội tụ trong ngưỡng $5\text{ mm}$: fallback về nghiệm công thức ở Bước B và hiển thị cảnh báo.

#### Bước D: So sánh với lượng hàng còn lại theo B/L ($W_{\text{rem}}$) & Cảnh báo
- **Nếu $W_{\max} > W_{\text{rem}} + 0.5\text{ mt}$** (vẫn còn dư mớn so với B/L):
  - Hiển thị cảnh báo phần vượt $+(W_{\max} - W_{\text{rem}})$ và cho người dùng chọn 1 trong 2 phương án:
    1. **Load to Max Draft:** dùng $W = W_{\max}$ (đạt đúng $D_{m,\text{final}} = D_{m,\max}$ và $Trim_{\text{final}} = Trim_{\text{req}}$).
    2. **Limit to B/L Remaining:** giới hạn $W = W_{\text{rem}}$ và tính lại phân bổ 2/3 hầm (vẫn áp dụng tỷ trọng nước $\rho_{\text{dock}}/\rho_{\text{table}}$).
- **Nếu $W_{\max} < W_{\text{rem}} - 0.5\text{ mt}$** (chạm Loadline trước khi đủ B/L):
  - Bắt buộc dừng tại $W_{\max}$ và hiển thị cảnh báo thiếu hàng so với B/L: $W_{\text{rem}} - W_{\max}\text{ mt}$.
- **Các cảnh báo/ghi chú bổ sung:**
  - Vượt khoảng mớn nước của bảng thủy tĩnh (*clamped*) — hiển thị cho cả 3 chế độ `Auto`, `Manual` và `Max Draft`.
  - Ghi chú thông tin khi mớn đầu hoặc mớn lái sâu hơn $D_{m,\max}$ do tàu có trim ($\max(D_a, D_f) > D_{m,\max}$).

---

## 6. Quy trình & Công thức tính Voyage Loadable Quantity

Hàm thực thi: `computeLoadable()`.

1. **Chuỗi ROB đa cảng (Arrival & Departure):**
   - Mỗi chặng $k \ge 1$ tính thời gian chạy biển ngoài ECA ($d_{\text{out}} = \frac{\text{Dist}_{\text{out}}}{24 \cdot v_{\text{out}}}$), trong ECA ($d_{\text{eca}} = \frac{\text{Dist}_{\text{eca}}}{24 \cdot v_{\text{eca}}}$) và ngày cảng ($d_{\text{port}}$).
   - Tiêu thụ từng loại nhiên liệu (HSFO, VLSFO, LSMGO) và nước ngọt (FW, có trừ lượng FW sinh ra trên biển và kẹp trần theo `v_maxFwCap` nếu khai báo) được cộng/trừ tuần tự theo từng cảng; hỗ trợ ghi đè ROB trực tiếp từng ô (`ovArr` / `ovDep`) mà không làm sai lệch tính toán Min Start ROB (`robLocked`).
   - Dự phòng nhiên liệu tối thiểu (Reserve) tính theo ngày chạy biển quy định (`reserveDays`), riêng chặng thuần ECA không yêu cầu dự phòng HSFO/VLSFO không sử dụng.
2. **Theo dõi hàng hóa đa cảng (POL, Load Fixed, Pass/Zone, Multi-POD Disch):**
   - Biểu diễn hàng trên tàu tại mỗi cảng dưới dạng tuyến tính $W_{\text{onboard}} = c \cdot W_{\text{loadable}} + W_{\text{offset}}$, trong đó $c \in \{0, 1\}$.
   - Tại cảng xả hàng (`disch`): xả toàn bộ ($c \leftarrow 0, W_{\text{offset}} \leftarrow 0$) nếu để trống lượng xả cố định, hoặc trừ lượng xả từng phần $W_{\text{offset}} \leftarrow W_{\text{offset}} - W_{\text{fixed}}$ khi $c = 1$ (cho phép Multi-POD chính xác).
3. **Giới hạn mớn nước & Tỷ trọng / Sag / DWA (chỉ áp dụng khi bật `Draft / Loadline Limit`):**
   - **Strict Berth Draft:** $D_{\text{eff}} = D_{\max} - \text{Sag} - t_{\text{keel}}$, $\Delta_{\text{allow}} = \Delta_{\text{table}}(D_{\text{eff}}) \cdot \frac{\rho_{\text{port}}}{\rho_{\text{table}}}$.
   - **Sea Loadline + DWA:** tính $FWA = \frac{\Delta(D_{\max} - t_{\text{keel}})}{40 \cdot TPC}$ (hoặc dùng `v_fwa` khai báo), $DWA = FWA \cdot \frac{\rho_{\text{table}} - \rho_{\text{port}}}{\rho_{\text{table}} - 1.000}$, mớn được phép rời cảng $D_{\text{sail}} = D_{\max} + DWA$.
   - Với mỗi cảng có $c = 1$: $W_{\lim} = \Delta_{\text{allow}} - \text{Lightship} - \text{Constant} - \text{ROB}_{\text{check}} - W_{\text{offset}}$.
4. **Giới hạn thể tích hầm hàng (Cubic / Stowage Factor):**
   - $W_{\text{cubic, hold}} = \frac{V_{\text{hold}} \cdot (1 - \text{BrokenStow}\%)}{SF_{\text{m}^3/\text{mt}}}$ (quy đổi $1\text{ ft}^3/\text{LT} = 0.0278696\text{ m}^3/\text{mt}$), trừ đi lượng hàng cố định chở đồng thời `maxFixedWithSolved`.
5. **Sản lượng xếp tối đa (`wLoadable`):** lấy giá trị nhỏ nhất trong mọi ràng buộc mớn nước và thể tích (sau khi trừ Safety Margin nếu có).

---

## 7. Ghi chú đối chiếu mã nguồn
- Nguồn chuẩn duy nhất của toàn bộ công thức trên nằm tại [`web/src/app-template.html`](web/src/app-template.html), được biên dịch cùng giao diện Liquid Glass (`web/src/`) qua [`scripts/build_liquid_glass.py`](scripts/build_liquid_glass.py) và đồng bộ sang [`app/src/main/assets/index.html`](app/src/main/assets/index.html), [`docs/index.html`](docs/index.html), [`ios/DraftTrim/Web/index.html`](ios/DraftTrim/Web/index.html) và [`draft-survey-cargo-trimming.html`](draft-survey-cargo-trimming.html):
  - Quy đổi tọa độ & Trimming Table
  - Draft Survey Engine
  - Pouring Sequence Simulator
  - Cargo Trimming (2-Hold, 3-Hold, Max Draft Solver)
  - Voyage Loadable Quantity & Multi-Port ROB
