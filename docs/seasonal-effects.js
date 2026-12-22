(function () {
  "use strict";

  const CONTAINER_ID = "seasonalEffectsContainer";
  const TOGGLE_BTN_ID = "btnSeasonalToggle";
  const STORAGE_KEY = "draftTrim.seasonalEffectsEnabled";
  const CHECK_INTERVAL_MS = 60 * 1000; // Kiểm tra lại lịch mỗi 60 giây

  /**
   * ==========================================================================
   * CẤU HÌNH LỊCH SỰ KIỆN THEO MÙA / NGÀY LỄ (SEASONAL_EVENTS)
   * ==========================================================================
   * Thứ tự trong mảng cũng là thứ tự ưu tiên khi có nhiều sự kiện trùng ngày.
   *
   * Hai kiểu định nghĩa khoảng ngày:
   *   1. Lặp lại hằng năm (Dương lịch):
   *        start: "MM-DD", end: "MM-DD"
   *      (Hỗ trợ vắt qua giao thừa, ví dụ "12-31" -> "01-02".)
   *   2. Ngày cụ thể theo từng năm (dùng cho Âm lịch như Tết Nguyên Đán):
   *        ranges: [{ start: "YYYY-MM-DD", end: "YYYY-MM-DD" }, ...]
   */
  const SEASONAL_EVENTS = [
    {
      id: "tet",
      name: "Tết Nguyên Đán (28 tháng Chạp – mùng 5 Tết)",
      // GHI CHÚ CẬP NHẬT HẰNG NĂM (Âm lịch -> Dương lịch):
      // Cập nhật hoặc thêm mốc mới vào mảng `ranges` bên dưới cho các năm tiếp theo.
      // - Tết 2027 (Đinh Mùi): 28 tháng Chạp = 04/02/2027, mùng 5 Tết = 11/02/2027
      // - Tết 2028 (Mậu Thân): có thể thêm { start: "2028-01-24", end: "2028-01-31" }
      ranges: [
        { start: "2027-02-04", end: "2027-02-11" }
      ]
    },
    {
      id: "valentine",
      name: "Lễ Tình nhân (14/02)",
      start: "02-14",
      end: "02-14"
    },
    {
      id: "womens-day",
      name: "Quốc tế Phụ nữ (08/03)",
      start: "03-08",
      end: "03-08"
    },
    {
      id: "halloween",
      name: "Halloween (25/10 – 31/10)",
      start: "10-25",
      end: "10-31"
    },
    {
      id: "christmas",
      name: "Giáng sinh (15/12 – 28/12)",
      start: "12-15",
      end: "12-28"
    },
    {
      id: "new-year",
      name: "Tết Dương lịch (31/12 – 02/01)",
      start: "12-31",
      end: "01-02"
    }
    /*
     * TÙY CHỌN MÙA THU (tháng 9 – tháng 10, tự động nhường cho Halloween 25/10–31/10)
     * Mặc định tắt để giao diện tối giản. Bỏ comment khối bên dưới nếu muốn bật tự động:
     *
     * ,{
     *   id: "autumn",
     *   name: "Mùa thu (01/09 – 31/10)",
     *   start: "09-01",
     *   end: "10-31"
     * }
     */
  ];

  // Alias tiện dụng cho URL (?season=...) và console previewSeason(...)
  const SEASON_ALIASES = {
    christmas: "christmas",
    xmas: "christmas",
    noel: "christmas",
    "new-year": "new-year",
    newyear: "new-year",
    new_year: "new-year",
    tet: "tet",
    "lunar-new-year": "tet",
    valentine: "valentine",
    valentines: "valentine",
    "womens-day": "womens-day",
    womensday: "womens-day",
    womens_day: "womens-day",
    "8-3": "womens-day",
    "08-03": "womens-day",
    halloween: "halloween",
    autumn: "autumn",
    fall: "autumn"
  };

  /**
   * Cấu hình tạo hạt cho từng chủ đề (giới hạn 25–40 phần tử để mượt & tiết kiệm pin).
   */
  const EFFECT_PRESETS = {
    christmas: {
      countMobile: 28,
      countDesktop: 36,
      createParticle(el) {
        const glyphs = ["❄", "❅", "❆", "•"];
        const weights = [0.32, 0.28, 0.22, 0.18];
        const glyph = pickWeighted(glyphs, weights);
        el.className = "seasonal-particle seasonal-particle--christmas";
        el.textContent = glyph;
        const size = glyph === "•" ? rand(9, 14) : rand(11, 20);
        setMotionVars(el, {
          size: size.toFixed(1) + "px",
          duration: rand(9.5, 17).toFixed(2) + "s",
          sway: signedRand(10, 28).toFixed(1) + "px",
          opacity: rand(0.62, 0.94).toFixed(2),
          scale: rand(0.85, 1.15).toFixed(2),
          rotSpan: glyph === "•" ? 0 : rand(140, 320)
        });
      }
    },

    "new-year": {
      countMobile: 28,
      countDesktop: 38,
      createParticle(el) {
        const colors = ["#F5B700", "#FF5A5F", "#00B4D8", "#2EC4B6", "#9B5DE5", "#F15BB5", "#FF9F1C"];
        const color = pick(colors);
        const isTinsel = Math.random() < 0.34;
        el.className =
          "seasonal-particle seasonal-particle--new-year " +
          (isTinsel ? "seasonal-particle--tinsel" : "seasonal-particle--confetti");
        el.style.setProperty("--color", color);
        if (isTinsel) {
          el.textContent = pick(["✦", "✧", "◆"]);
          setMotionVars(el, {
            size: rand(11, 16).toFixed(1) + "px",
            duration: rand(7.5, 13.5).toFixed(2) + "s",
            sway: signedRand(14, 34).toFixed(1) + "px",
            opacity: rand(0.75, 0.96).toFixed(2),
            scale: rand(0.85, 1.2).toFixed(2),
            rotSpan: rand(260, 520)
          });
        } else {
          el.style.setProperty("--w", rand(5.5, 9).toFixed(1) + "px");
          el.style.setProperty("--h", rand(9.5, 15).toFixed(1) + "px");
          setMotionVars(el, {
            duration: rand(7, 13).toFixed(2) + "s",
            sway: signedRand(16, 36).toFixed(1) + "px",
            opacity: rand(0.76, 0.96).toFixed(2),
            scale: rand(0.85, 1.15).toFixed(2),
            rotSpan: rand(320, 620)
          });
        }
      }
    },

    tet: {
      countMobile: 28,
      countDesktop: 36,
      createParticle(el) {
        const roll = Math.random();
        if (roll < 0.44) {
          // Cánh hoa mai vàng
          el.className = "seasonal-particle seasonal-particle--tet seasonal-particle--mai-petal";
          el.style.setProperty("--w", rand(10, 14.5).toFixed(1) + "px");
          el.style.setProperty("--h", rand(12.5, 18).toFixed(1) + "px");
        } else if (roll < 0.86) {
          // Cánh hoa đào hồng
          el.className = "seasonal-particle seasonal-particle--tet seasonal-particle--dao-petal";
          el.style.setProperty("--w", rand(9.5, 14).toFixed(1) + "px");
          el.style.setProperty("--h", rand(12, 17).toFixed(1) + "px");
        } else {
          // Bông hoa nhỏ điểm xuyết
          el.className = "seasonal-particle seasonal-particle--tet seasonal-particle--tet-blossom";
          el.textContent = pick(["✿", "❀"]);
          el.style.setProperty("--color", Math.random() < 0.5 ? "#F59F00" : "#F06292");
          el.style.setProperty("--size", rand(12, 16).toFixed(1) + "px");
        }
        setMotionVars(el, {
          duration: rand(8.5, 15.5).toFixed(2) + "s",
          sway: signedRand(18, 40).toFixed(1) + "px",
          opacity: rand(0.75, 0.95).toFixed(2),
          scale: rand(0.85, 1.18).toFixed(2),
          rotSpan: rand(280, 560)
        });
      }
    },

    valentine: {
      countMobile: 26,
      countDesktop: 34,
      createParticle(el) {
        const colors = ["#F43F5E", "#FB7185", "#EC4899", "#E11D48", "#FDA4AF"];
        el.className = "seasonal-particle seasonal-particle--valentine";
        el.textContent = pick(["♥", "❤", "♡"]);
        el.style.setProperty("--color", pick(colors));
        setMotionVars(el, {
          size: rand(11, 18).toFixed(1) + "px",
          duration: rand(9.5, 16.5).toFixed(2) + "s",
          sway: signedRand(12, 28).toFixed(1) + "px",
          opacity: rand(0.58, 0.88).toFixed(2),
          scale: rand(0.82, 1.18).toFixed(2),
          rotSpan: 0,
          gentleTilt: true
        });
      }
    },

    "womens-day": {
      countMobile: 26,
      countDesktop: 34,
      createParticle(el) {
        const tones = [
          { light: "#FECDD3", main: "#E11D48", deep: "#9F1239" },
          { light: "#FFE4E6", main: "#F43F5E", deep: "#BE123C" },
          { light: "#FBCFE8", main: "#EC4899", deep: "#9D174D" },
          { light: "#FDA4AF", main: "#FB7185", deep: "#BE123C" }
        ];
        const tone = pick(tones);
        el.className = "seasonal-particle seasonal-particle--womens-day seasonal-particle--rose-petal";
        el.style.setProperty("--color-light", tone.light);
        el.style.setProperty("--color", tone.main);
        el.style.setProperty("--color-deep", tone.deep);
        el.style.setProperty("--w", rand(10, 15).toFixed(1) + "px");
        el.style.setProperty("--h", rand(13, 19).toFixed(1) + "px");
        setMotionVars(el, {
          duration: rand(9, 16.5).toFixed(2) + "s",
          sway: signedRand(18, 38).toFixed(1) + "px",
          opacity: rand(0.72, 0.92).toFixed(2),
          scale: rand(0.85, 1.15).toFixed(2),
          rotSpan: rand(220, 480)
        });
      }
    },

    halloween: {
      countMobile: 26,
      countDesktop: 34,
      createParticle(el) {
        const glyphs = ["🍁", "🍂", "🎃", "🦇"];
        const weights = [0.36, 0.30, 0.17, 0.17];
        const glyph = pickWeighted(glyphs, weights);
        el.className = "seasonal-particle seasonal-particle--halloween";
        el.textContent = glyph;
        setMotionVars(el, {
          size: rand(14, 20).toFixed(1) + "px",
          duration: rand(9.5, 16.5).toFixed(2) + "s",
          sway: signedRand(16, 36).toFixed(1) + "px",
          opacity: rand(0.68, 0.9).toFixed(2),
          scale: rand(0.85, 1.15).toFixed(2),
          rotSpan: glyph === "🦇" || glyph === "🎃" ? rand(-35, 35) : rand(180, 380)
        });
      }
    },

    autumn: {
      countMobile: 26,
      countDesktop: 34,
      createParticle(el) {
        el.className = "seasonal-particle seasonal-particle--autumn";
        el.textContent = pick(["🍁", "🍂"]);
        setMotionVars(el, {
          size: rand(14, 20).toFixed(1) + "px",
          duration: rand(10, 17.5).toFixed(2) + "s",
          sway: signedRand(18, 40).toFixed(1) + "px",
          opacity: rand(0.7, 0.9).toFixed(2),
          scale: rand(0.85, 1.18).toFixed(2),
          rotSpan: rand(220, 460)
        });
      }
    }
  };

  /* ---------- Utilities ---------- */

  function rand(min, max) {
    return min + Math.random() * (max - min);
  }

  function signedRand(min, max) {
    return (Math.random() < 0.5 ? -1 : 1) * rand(min, max);
  }

  function pick(list) {
    return list[Math.floor(Math.random() * list.length)];
  }

  function pickWeighted(items, weights) {
    let r = Math.random();
    for (let i = 0; i < items.length; i++) {
      r -= weights[i];
      if (r <= 0) return items[i];
    }
    return items[items.length - 1];
  }

  function setMotionVars(el, opts) {
    const durationNum = parseFloat(opts.duration) || 12;
    // Negative delay phân bổ đều các hạt khắp màn hình ngay khi khởi tạo
    const delay = (-Math.random() * durationNum).toFixed(2) + "s";
    if (opts.size) el.style.setProperty("--size", opts.size);
    el.style.setProperty("--duration", opts.duration);
    el.style.setProperty("--delay", delay);
    el.style.setProperty("--sway", opts.sway);
    el.style.setProperty("--opacity", String(opts.opacity));
    el.style.setProperty("--scale", opts.scale);

    if (opts.gentleTilt) {
      const tilt = rand(6, 15);
      el.style.setProperty("--rot-start", (-tilt).toFixed(1) + "deg");
      el.style.setProperty("--rot-q1", tilt.toFixed(1) + "deg");
      el.style.setProperty("--rot-q2", (-tilt * 0.85).toFixed(1) + "deg");
      el.style.setProperty("--rot-q3", (tilt * 0.7).toFixed(1) + "deg");
      el.style.setProperty("--rot-end", (-tilt * 0.5).toFixed(1) + "deg");
    } else {
      const startDeg = rand(-40, 40);
      const dir = Math.random() < 0.5 ? 1 : -1;
      const span = (opts.rotSpan || 0) * dir;
      el.style.setProperty("--rot-start", startDeg.toFixed(1) + "deg");
      el.style.setProperty("--rot-q1", (startDeg + span * 0.25).toFixed(1) + "deg");
      el.style.setProperty("--rot-q2", (startDeg + span * 0.52).toFixed(1) + "deg");
      el.style.setProperty("--rot-q3", (startDeg + span * 0.78).toFixed(1) + "deg");
      el.style.setProperty("--rot-end", (startDeg + span).toFixed(1) + "deg");
    }
  }

  /* ---------- Persistence (SEASONAL_ENABLED + localStorage) ---------- */

  function readStoredEnabled() {
    try {
      const raw = window.localStorage.getItem(STORAGE_KEY);
      if (raw === null) return true;
      return raw !== "false" && raw !== "0";
    } catch (_) {
      return true;
    }
  }

  function writeStoredEnabled(enabled) {
    try {
      window.localStorage.setItem(STORAGE_KEY, enabled ? "true" : "false");
    } catch (_) {
      // Bỏ qua khi storage bị hạn chế (private mode / WebView sandbox)
    }
  }

  let seasonalEnabled = readStoredEnabled();

  /* ---------- Date Matching ---------- */

  function parseMonthDay(mmdd) {
    const parts = String(mmdd || "").split("-");
    if (parts.length !== 2) return null;
    const m = Number(parts[0]);
    const d = Number(parts[1]);
    if (!Number.isFinite(m) || !Number.isFinite(d)) return null;
    return m * 100 + d;
  }

  function parseFullDate(yyyymmdd) {
    const parts = String(yyyymmdd || "").split("-");
    if (parts.length !== 3) return null;
    const y = Number(parts[0]);
    const m = Number(parts[1]);
    const d = Number(parts[2]);
    if (!Number.isFinite(y) || !Number.isFinite(m) || !Number.isFinite(d)) return null;
    return y * 10000 + m * 100 + d;
  }

  function isEventActiveOn(eventConfig, date) {
    if (!eventConfig || eventConfig.enabled === false) return false;

    const year = date.getFullYear();
    const month = date.getMonth() + 1;
    const day = date.getDate();

    // 1. Khớp theo mốc ngày cụ thể từng năm (ví dụ Tết Nguyên Đán)
    if (Array.isArray(eventConfig.ranges) && eventConfig.ranges.length > 0) {
      const todayKey = year * 10000 + month * 100 + day;
      return eventConfig.ranges.some((range) => {
        const startKey = parseFullDate(range.start);
        const endKey = parseFullDate(range.end);
        return startKey !== null && endKey !== null && todayKey >= startKey && todayKey <= endKey;
      });
    }

    // 2. Khớp theo lịch hằng năm (hỗ trợ khoảng ngày vắt qua năm mới)
    const startMd = parseMonthDay(eventConfig.start);
    const endMd = parseMonthDay(eventConfig.end);
    if (startMd === null || endMd === null) return false;

    const todayMd = month * 100 + day;
    if (startMd <= endMd) {
      return todayMd >= startMd && todayMd <= endMd;
    }
    return todayMd >= startMd || todayMd <= endMd;
  }

  function resolveScheduledSeason(date) {
    const now = date || new Date();
    for (let i = 0; i < SEASONAL_EVENTS.length; i++) {
      if (isEventActiveOn(SEASONAL_EVENTS[i], now)) {
        return SEASONAL_EVENTS[i].id;
      }
    }
    return null;
  }

  function normalizeSeasonId(raw) {
    if (!raw) return null;
    const key = String(raw).trim().toLowerCase();
    return SEASON_ALIASES[key] || (EFFECT_PRESETS[key] ? key : null);
  }

  /* ---------- Runtime State & DOM Rendering ---------- */

  const reducedMotionQuery =
    typeof window.matchMedia === "function"
      ? window.matchMedia("(prefers-reduced-motion: reduce)")
      : null;

  const SEASON_UI_META = {
    christmas: { icon: "❄", label: "Giáng sinh" },
    "new-year": { icon: "✦", label: "Tết Dương lịch" },
    tet: { icon: "✿", label: "Tết Nguyên Đán" },
    valentine: { icon: "♥", label: "Lễ Tình nhân" },
    "womens-day": { icon: "✿", label: "Quốc tế Phụ nữ" },
    halloween: { icon: "🍁", label: "Halloween" },
    autumn: { icon: "🍂", label: "Mùa thu" }
  };

  let activeSeasonId = null;
  let manualOverride = null; // null = theo lịch | "__stopped__" = đã tắt thủ công | <seasonId> = đang preview
  let previewPaused = false;
  let scheduleTimerId = null;
  let keydownBound = false;

  function isReducedMotion() {
    return Boolean(reducedMotionQuery && reducedMotionQuery.matches);
  }

  function getContainer() {
    return document.getElementById(CONTAINER_ID);
  }

  function removeContainer() {
    const existing = getContainer();
    if (existing && existing.parentNode) {
      existing.parentNode.removeChild(existing);
    }
    activeSeasonId = null;
  }

  function getAvailableSeason(date) {
    if (isReducedMotion()) return null;
    if (manualOverride && manualOverride !== "__stopped__") {
      return manualOverride;
    }
    return resolveScheduledSeason(date || new Date());
  }

  function removeToggleButton() {
    const existing = document.getElementById(TOGGLE_BTN_ID);
    if (existing && existing.parentNode) {
      existing.parentNode.removeChild(existing);
    }
  }

  function ensureToggleButton() {
    let btn = document.getElementById(TOGGLE_BTN_ID);
    if (btn) return btn;
    if (!document.body) return null;

    btn = document.createElement("button");
    btn.type = "button";
    btn.id = TOGGLE_BTN_ID;
    btn.className = "seasonal-toggle-btn";

    const iconSpan = document.createElement("span");
    iconSpan.className = "seasonal-toggle-btn__icon";
    iconSpan.setAttribute("aria-hidden", "true");
    btn.appendChild(iconSpan);

    // Đường gạch chéo hiển thị rõ khi người dùng tạm tắt hiệu ứng
    const slashSvg =
      '<svg class="seasonal-toggle-btn__slash" viewBox="0 0 40 40" fill="none" aria-hidden="true">' +
      '<line x1="11" y1="29" x2="29" y2="11" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"/>' +
      "</svg>";
    btn.insertAdjacentHTML("beforeend", slashSvg);

    btn.addEventListener("click", () => {
      toggleSeasonal();
    });

    const headerActions =
      typeof document.querySelector === "function"
        ? document.querySelector("#mainHeaderBar .hdr-actions")
        : null;
    if (headerActions) {
      const editBtn = document.getElementById("btnQuickEditVessel");
      if (editBtn && editBtn.parentNode === headerActions && typeof headerActions.insertBefore === "function") {
        headerActions.insertBefore(btn, editBtn);
      } else {
        headerActions.appendChild(btn);
      }
    } else {
      btn.classList.add("is-floating");
      document.body.appendChild(btn);
    }
    return btn;
  }

  function syncToggleButton() {
    const seasonForBtn = getAvailableSeason(new Date());
    if (!seasonForBtn) {
      removeToggleButton();
      return;
    }
    const btn = ensureToggleButton();
    if (!btn) return;

    const isOn = activeSeasonId !== null;
    const meta = SEASON_UI_META[seasonForBtn] || { icon: "✦", label: "theo mùa" };
    const actionText = (isOn ? "Tắt" : "Bật") + " hiệu ứng " + meta.label + " (Alt+S)";

    btn.dataset.season = seasonForBtn;
    btn.classList.toggle("is-on", isOn);
    btn.classList.toggle("is-off", !isOn);
    btn.setAttribute("aria-pressed", isOn ? "true" : "false");
    btn.setAttribute("aria-label", actionText);
    btn.setAttribute("title", actionText);

    const iconEl =
      typeof btn.querySelector === "function"
        ? btn.querySelector(".seasonal-toggle-btn__icon")
        : btn.firstChild;
    if (iconEl) iconEl.textContent = meta.icon;
  }

  function getParticleCount(preset) {
    const isTouchOrCompact =
      window.innerWidth <= 1024 ||
      (typeof window.matchMedia === "function" && window.matchMedia("(pointer: coarse)").matches);
    const count = isTouchOrCompact ? preset.countMobile : preset.countDesktop;
    return Math.max(25, Math.min(40, count || 28));
  }

  function renderSeason(seasonId) {
    if (!seasonId || !EFFECT_PRESETS[seasonId]) {
      removeContainer();
      syncToggleButton();
      return false;
    }
    if (isReducedMotion()) {
      removeContainer();
      syncToggleButton();
      return false;
    }
    if (!document.body) {
      document.addEventListener("DOMContentLoaded", () => renderSeason(seasonId), { once: true });
      return true;
    }
    if (activeSeasonId === seasonId && getContainer()) {
      syncToggleButton();
      return true;
    }

    removeContainer();

    const preset = EFFECT_PRESETS[seasonId];
    const container = document.createElement("div");
    container.id = CONTAINER_ID;
    container.className = "seasonal-effects-container";
    container.dataset.season = seasonId;
    container.setAttribute("aria-hidden", "true");
    container.setAttribute("data-glass-skip", "");
    if (document.hidden) {
      container.classList.add("is-paused");
    }

    const total = getParticleCount(preset);
    const slotWidth = 96 / total;
    const frag = document.createDocumentFragment();

    for (let i = 0; i < total; i++) {
      const el = document.createElement("span");
      preset.createParticle(el, i, total);
      // Phân bổ ngang theo từng ô + jitter để hạt rải đều, không dồn cụm
      const leftPct = Math.max(0.5, Math.min(98.5, 2 + i * slotWidth + Math.random() * slotWidth));
      el.style.left = leftPct.toFixed(2) + "%";
      frag.appendChild(el);
    }

    container.appendChild(frag);
    document.body.appendChild(container);
    activeSeasonId = seasonId;
    syncToggleButton();
    return true;
  }

  function checkSchedule(force) {
    if (manualOverride === "__stopped__") {
      if (activeSeasonId !== null) removeContainer();
      syncToggleButton();
      return null;
    }

    if (manualOverride !== null) {
      if (previewPaused || isReducedMotion()) {
        removeContainer();
        syncToggleButton();
        return null;
      }
      if (force) removeContainer();
      renderSeason(manualOverride);
      return activeSeasonId;
    }

    if (!seasonalEnabled || isReducedMotion()) {
      removeContainer();
      syncToggleButton();
      return null;
    }

    const nextSeason = resolveScheduledSeason(new Date());
    if (!nextSeason) {
      removeContainer();
      syncToggleButton();
      return null;
    }

    if (force || nextSeason !== activeSeasonId || !getContainer()) {
      if (force) removeContainer();
      renderSeason(nextSeason);
    } else {
      syncToggleButton();
    }
    return activeSeasonId;
  }

  /* ---------- Public API & Preview / Debug Helpers ---------- */

  function setSeasonalEnabled(enabled) {
    seasonalEnabled = Boolean(enabled);
    writeStoredEnabled(seasonalEnabled);
    previewPaused = false;
    if (!seasonalEnabled) {
      manualOverride = null;
      removeContainer();
      syncToggleButton();
    } else {
      if (manualOverride === "__stopped__") {
        manualOverride = null;
      }
      checkSchedule(false);
    }
    return seasonalEnabled;
  }

  function isSeasonalEnabled() {
    return seasonalEnabled;
  }

  function toggleSeasonal() {
    const available = getAvailableSeason(new Date());
    if (!available) return false;

    const scheduledToday = resolveScheduledSeason(new Date());
    if (manualOverride && manualOverride !== "__stopped__" && scheduledToday !== manualOverride) {
      previewPaused = !previewPaused;
      if (previewPaused) {
        removeContainer();
        syncToggleButton();
      } else {
        renderSeason(manualOverride);
      }
      return activeSeasonId !== null;
    }

    if (activeSeasonId !== null) {
      setSeasonalEnabled(false);
    } else {
      manualOverride = null;
      setSeasonalEnabled(true);
    }
    return activeSeasonId !== null;
  }

  function previewSeason(seasonName) {
    const raw = String(seasonName || "").trim().toLowerCase();
    if (raw === "auto" || raw === "reset") {
      return resetSeason();
    }
    if (raw === "off" || raw === "none" || raw === "stop") {
      stopSeason();
      return null;
    }
    const id = normalizeSeasonId(raw);
    if (!id) {
      console.warn(
        "[SeasonalEffects] Không tìm thấy hiệu ứng \"" +
          seasonName +
          "\". Các lựa chọn hợp lệ: " +
          Object.keys(EFFECT_PRESETS).join(", ")
      );
      return null;
    }
    manualOverride = id;
    previewPaused = false;
    if (isReducedMotion()) {
      removeContainer();
      syncToggleButton();
      console.info(
        "[SeasonalEffects] Thiết bị đang bật prefers-reduced-motion: reduce nên hiệu ứng \"" +
          id +
          "\" đang tự động ẩn."
      );
      return null;
    }
    renderSeason(id);
    return id;
  }

  function stopSeason() {
    manualOverride = "__stopped__";
    previewPaused = false;
    removeContainer();
    syncToggleButton();
  }

  function resetSeason() {
    manualOverride = null;
    previewPaused = false;
    return checkSchedule(false);
  }

  function getUrlPreviewParam() {
    try {
      const params = new URLSearchParams(window.location.search);
      return params.get("season");
    } catch (_) {
      return null;
    }
  }

  function isEditableTarget(target) {
    if (!target || !target.tagName) return false;
    const tag = String(target.tagName).toUpperCase();
    return tag === "INPUT" || tag === "TEXTAREA" || tag === "SELECT" || Boolean(target.isContentEditable);
  }

  function init() {
    const urlSeason = getUrlPreviewParam();
    if (urlSeason) {
      previewSeason(urlSeason);
    } else {
      checkSchedule(false);
    }

    if (scheduleTimerId !== null) {
      clearInterval(scheduleTimerId);
    }
    scheduleTimerId = window.setInterval(() => {
      checkSchedule(false);
    }, CHECK_INTERVAL_MS);

    document.addEventListener("visibilitychange", () => {
      const container = getContainer();
      if (document.hidden) {
        if (container) container.classList.add("is-paused");
      } else {
        if (container) container.classList.remove("is-paused");
        checkSchedule(false);
      }
    });

    if (!keydownBound) {
      keydownBound = true;
      document.addEventListener("keydown", (e) => {
        if (!e || !e.altKey || e.ctrlKey || e.metaKey || e.shiftKey) return;
        const isS = e.code === "KeyS" || String(e.key || "").toLowerCase() === "s";
        if (!isS || isEditableTarget(e.target)) return;
        if (!getAvailableSeason(new Date())) return;
        e.preventDefault();
        toggleSeasonal();
      });
    }

    if (reducedMotionQuery) {
      const handleMotionChange = () => checkSchedule(false);
      if (typeof reducedMotionQuery.addEventListener === "function") {
        reducedMotionQuery.addEventListener("change", handleMotionChange);
      } else if (typeof reducedMotionQuery.addListener === "function") {
        reducedMotionQuery.addListener(handleMotionChange);
      }
    }
  }

  // Cho phép đọc/ghi trực tiếp biến toàn cục `window.SEASONAL_ENABLED` (tự đồng bộ localStorage)
  try {
    Object.defineProperty(window, "SEASONAL_ENABLED", {
      configurable: true,
      enumerable: true,
      get: () => seasonalEnabled,
      set: (val) => {
        setSeasonalEnabled(Boolean(val));
      }
    });
  } catch (_) {
    window.SEASONAL_ENABLED = seasonalEnabled;
  }

  window.SEASONAL_EVENTS = SEASONAL_EVENTS;
  window.setSeasonalEnabled = setSeasonalEnabled;
  window.isSeasonalEnabled = isSeasonalEnabled;
  window.toggleSeason = toggleSeasonal;
  window.previewSeason = previewSeason;
  window.stopSeason = stopSeason;
  window.resetSeason = resetSeason;
  window.SeasonalEffects = {
    STORAGE_KEY,
    TOGGLE_BTN_ID,
    events: SEASONAL_EVENTS,
    presets: Object.keys(EFFECT_PRESETS),
    isEnabled: isSeasonalEnabled,
    setEnabled: setSeasonalEnabled,
    toggle: toggleSeasonal,
    preview: previewSeason,
    stop: stopSeason,
    reset: resetSeason,
    refresh: () => checkSchedule(true),
    getActiveSeason: () => activeSeasonId,
    getAvailableSeason,
    resolveScheduledSeason
  };

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", init, { once: true });
  } else {
    init();
  }
})();
