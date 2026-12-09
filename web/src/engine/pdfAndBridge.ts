import type { PdfLedgerItem, PdfReportPayload } from "./types";

declare global {
  interface Window {
    AndroidBridge?: {
      copyText?: (text: string) => void;
      setSystemTheme?: (isDark: boolean) => void;
      exportSurveyPdf?: (jsonReport: string, fileName: string) => void;
      exportJson?: (jsonContent: string, fileName: string) => void;
    };
    webkit?: {
      messageHandlers?: {
        iosBridge?: {
          postMessage: (payload: Record<string, unknown>) => void;
        };
      };
    };
  }
}

export function isAndroidApp(): boolean {
  return typeof window !== "undefined" && !!(window.AndroidBridge && typeof window.AndroidBridge.exportSurveyPdf === "function");
}

export function isIosApp(): boolean {
  return typeof window !== "undefined" && !!(window.webkit?.messageHandlers?.iosBridge);
}

export function isIosDevice(): boolean {
  if (typeof navigator === "undefined") return false;
  return (
    isIosApp() ||
    (!isAndroidApp() &&
      (/iPad|iPhone|iPod/.test(navigator.userAgent) || (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1)))
  );
}

export function postIosBridge(payload: Record<string, unknown>): boolean {
  try {
    if (window.webkit?.messageHandlers?.iosBridge) {
      window.webkit.messageHandlers.iosBridge.postMessage(payload);
      return true;
    }
  } catch {
    // ignore
  }
  return false;
}

export function syncSystemTheme(isDark: boolean): void {
  if (typeof document === "undefined") return;
  document.documentElement.classList.toggle("dark", isDark);
  document.documentElement.setAttribute("data-theme", isDark ? "dark" : "light");
  const metaTheme = document.getElementById("metaThemeColor");
  if (metaTheme) metaTheme.setAttribute("content", isDark ? "#0c1219" : "#f3f1ea");
  const metaApple = document.getElementById("metaAppleStatusBar");
  if (metaApple) metaApple.setAttribute("content", isDark ? "black-translucent" : "default");
  try {
    window.AndroidBridge?.setSystemTheme?.(isDark);
  } catch {
    // ignore
  }
  postIosBridge({ action: "setTheme", isDark });
}

export function triggerHaptic(): void {
  postIosBridge({ action: "haptic" });
}

export async function copyTextToClipboard(text: string): Promise<boolean> {
  try {
    if (window.AndroidBridge?.copyText) {
      window.AndroidBridge.copyText(text);
      return true;
    }
  } catch {
    // fallback
  }
  if (postIosBridge({ action: "copyText", text })) return true;
  try {
    if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(text);
      return true;
    }
  } catch {
    // fallback
  }
  try {
    const ta = document.createElement("textarea");
    ta.value = text;
    ta.style.position = "fixed";
    ta.style.opacity = "0";
    document.body.appendChild(ta);
    ta.select();
    document.execCommand("copy");
    document.body.removeChild(ta);
    return true;
  } catch {
    return false;
  }
}

function blobToBase64(blob: Blob): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onloadend = () => {
      const res = String(reader.result || "");
      const idx = res.indexOf(",");
      resolve(idx >= 0 ? res.slice(idx + 1) : res);
    };
    reader.onerror = reject;
    reader.readAsDataURL(blob);
  });
}

export async function shareOrDownloadBlob(blob: Blob, fileName: string, mimeType: string): Promise<boolean> {
  if (isIosApp()) {
    try {
      const base64 = await blobToBase64(blob);
      if (postIosBridge({ action: "shareFile", base64, fileName, mimeType })) return true;
    } catch {
      // fallback
    }
  }
  if (isIosDevice() && typeof File === "function" && navigator.share) {
    try {
      const file = new File([blob], fileName, { type: mimeType });
      if (!navigator.canShare || navigator.canShare({ files: [file] })) {
        await navigator.share({ files: [file], title: fileName });
        return true;
      }
    } catch (err) {
      if (err instanceof Error && err.name === "AbortError") return true;
    }
  }
  try {
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = fileName;
    a.rel = "noopener";
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    setTimeout(() => URL.revokeObjectURL(url), 15000);
    return true;
  } catch {
    return false;
  }
}

export async function exportJsonFile(jsonContent: string, fileName: string): Promise<boolean> {
  if (window.AndroidBridge?.exportJson) {
    try {
      window.AndroidBridge.exportJson(jsonContent, fileName);
      return true;
    } catch {
      // fallback
    }
  }
  const blob = new Blob([jsonContent], { type: "application/json" });
  return shareOrDownloadBlob(blob, fileName, "application/json");
}

export function renderSurveyPdfCanvas(report: PdfReportPayload): HTMLCanvasElement {
  const PAGE_W = 595;
  const PAGE_H = 842;
  const SCALE = 2.5;
  const LEFT = 24;
  const RIGHT = PAGE_W - LEFT;
  const TOP = 22;
  const BOTTOM = PAGE_H - 24;
  const CONTENT_W = RIGHT - LEFT;

  const DARK_NAVY = "#102033";
  const STEEL_BLUE = "#285882";
  const HEADER_RULE = "#16324A";
  const INK = "#1D2939";
  const MUTED = "#667587";
  const BANNER_LBL = "#8EA7BE";
  const SUB_BAND_BG = "#EBF1F6";
  const SUB_BAND_TEXT = "#3E6385";
  const SUBTLE_BLUE_BG = "#EAF2FA";
  const STRONG_BLUE_BG = "#D9E8F6";
  const STRONG_BLUE_TEXT = "#1B4F82";
  const TH_BG = "#F2F5F8";
  const ZEBRA_BG = "#FAFBFD";
  const BORDER = "#CFD8E1";
  const RULE = "#E3E9EF";

  const canvas = document.createElement("canvas");
  canvas.width = Math.round(PAGE_W * SCALE);
  canvas.height = Math.round(PAGE_H * SCALE);
  const ctx = canvas.getContext("2d")!;
  ctx.scale(SCALE, SCALE);
  ctx.fillStyle = "#FFFFFF";
  ctx.fillRect(0, 0, PAGE_W, PAGE_H);

  const fontStr = (size: number, bold: boolean) =>
    `${bold ? "700 " : "400 "}${size}px -apple-system, BlinkMacSystemFont, "Helvetica Neue", Arial, sans-serif`;

  const roundRectPath = (x: number, y: number, w: number, h: number, r: number) => {
    const rr = Math.min(r, w / 2, h / 2);
    ctx.beginPath();
    ctx.moveTo(x + rr, y);
    ctx.arcTo(x + w, y, x + w, y + h, rr);
    ctx.arcTo(x + w, y + h, x, y + h, rr);
    ctx.arcTo(x, y + h, x, y, rr);
    ctx.arcTo(x, y, x + w, y, rr);
    ctx.closePath();
  };

  const drawBox = (x: number, y: number, w: number, h: number, r: number, fill: string | null, stroke: string | null, lineW = 0.75) => {
    roundRectPath(x, y, w, h, r);
    if (fill) { ctx.fillStyle = fill; ctx.fill(); }
    if (stroke) { ctx.strokeStyle = stroke; ctx.lineWidth = lineW; ctx.stroke(); }
  };

  const drawLine = (x1: number, y1: number, x2: number, y2: number, color: string, width = 0.6) => {
    ctx.beginPath();
    ctx.moveTo(x1, y1);
    ctx.lineTo(x2, y2);
    ctx.strokeStyle = color;
    ctx.lineWidth = width;
    ctx.stroke();
  };

  const wrapLines = (text: string, maxW: number, size: number, bold: boolean): string[] => {
    ctx.font = fontStr(size, bold);
    const rawParagraphs = String(text || "").split("\n");
    const lines: string[] = [];
    for (const para of rawParagraphs) {
      if (!para.trim()) { lines.push(""); continue; }
      const words = para.split(/\s+/);
      let cur = "";
      for (const word of words) {
        const test = cur ? `${cur} ${word}` : word;
        if (ctx.measureText(test).width <= maxW || !cur) cur = test;
        else { lines.push(cur); cur = word; }
      }
      if (cur) lines.push(cur);
    }
    return lines.length ? lines : [""];
  };

  const fitText = (text: string, maxW: number, size: number, bold: boolean): string => {
    const s = String(text ?? "");
    ctx.font = fontStr(size, bold);
    if (ctx.measureText(s).width <= maxW) return s;
    let out = s;
    while (out.length > 1 && ctx.measureText(out + "…").width > maxW) out = out.slice(0, -1);
    return out + "…";
  };

  const drawCellText = (
    text: string, x1: number, x2: number, y: number, h: number,
    size: number, color: string, bold: boolean, align: CanvasTextAlign = "left"
  ) => {
    const maxW = Math.max(4, x2 - x1);
    const fitted = fitText(text, maxW, size, bold);
    ctx.font = fontStr(size, bold);
    ctx.fillStyle = color;
    ctx.textBaseline = "middle";
    ctx.textAlign = align;
    const tx = align === "center" ? (x1 + x2) / 2 : align === "right" ? x2 : x1;
    ctx.fillText(fitted, tx, y + h / 2 + 0.3);
  };

  const drawObserved = (startY: number, dryRun: boolean) => {
    let y = startY;
    const barH = 19, thH = 17, rowH = 16;
    const rows = report.observedRows || [];
    const note = (report.observedNote || "").trim();
    const noteH = note ? 15 : 0;
    const totalH = barH + thH + rows.length * rowH + noteH;
    if (dryRun) return startY + totalH;

    ctx.fillStyle = STEEL_BLUE;
    ctx.fillRect(LEFT, y, CONTENT_W, barH);
    drawCellText("OBSERVED DRAFT READINGS", LEFT + 8, RIGHT - 8, y, barH, 7.6, "#FFFFFF", true, "left");
    y += barH;

    ctx.fillStyle = TH_BG;
    ctx.fillRect(LEFT, y, CONTENT_W, thH);

    if (!report.isCompare) {
      const c0 = LEFT, c1 = LEFT + 145, c2 = c1 + 134, c3 = c2 + 134, c4 = RIGHT;
      drawCellText("Station", c0, c1, y, thH, 7.2, INK, true, "center");
      drawCellText("Port", c1, c2, y, thH, 7.2, INK, true, "center");
      drawCellText("Starboard", c2, c3, y, thH, 7.2, INK, true, "center");
      drawCellText("Mean", c3, c4, y, thH, 7.2, INK, true, "center");
      y += thH;
      drawLine(LEFT, y, RIGHT, y, BORDER, 0.7);
      rows.forEach((r, idx) => {
        if (idx % 2 === 1) { ctx.fillStyle = ZEBRA_BG; ctx.fillRect(LEFT, y, CONTENT_W, rowH); }
        drawCellText(r.station, c0 + 6, c1 - 4, y, rowH, 7.5, MUTED, false, "left");
        drawCellText(r.initPort || "-", c1, c2, y, rowH, 7.5, INK, true, "center");
        drawCellText(r.initStbd || "-", c2, c3, y, rowH, 7.5, INK, true, "center");
        drawCellText(r.initMean || "-", c3, c4, y, rowH, 7.6, INK, true, "center");
        y += rowH;
        drawLine(LEFT, y, RIGHT, y, RULE, 0.5);
      });
      [c1, c2, c3].forEach((vx) => drawLine(vx, startY + barH, vx, y, RULE, 0.5));
    } else {
      const stW = 58;
      const numW = (CONTENT_W - stW) / 6;
      const xs = [LEFT, LEFT + stW];
      for (let i = 2; i <= 6; i++) xs.push(xs[i - 1] + numW);
      xs.push(RIGHT);
      const endLbl = report.endColLabel || "Final";
      const hdrs = ["Station", "Init Port", "Init Stbd", "Init Mean", `${endLbl} Port`, `${endLbl} Stbd`, `${endLbl} Mean`];
      for (let i = 0; i < 7; i++) {
        drawCellText(hdrs[i], xs[i] + 2, xs[i + 1] - 2, y, thH, i === 0 ? 7.2 : 6.7, i === 0 ? INK : SUB_BAND_TEXT, true, "center");
      }
      y += thH;
      drawLine(LEFT, y, RIGHT, y, BORDER, 0.7);
      rows.forEach((r, idx) => {
        if (idx % 2 === 1) { ctx.fillStyle = ZEBRA_BG; ctx.fillRect(LEFT, y, CONTENT_W, rowH); }
        const vals = [r.station, r.initPort, r.initStbd, r.initMean, r.endPort, r.endStbd, r.endMean];
        drawCellText(vals[0] || "", xs[0] + 6, xs[1] - 2, y, rowH, 7.4, MUTED, false, "left");
        for (let i = 1; i < 7; i++) {
          drawCellText(vals[i] || "-", xs[i] + 1, xs[i + 1] - 1, y, rowH, i === 3 || i === 6 ? 7.6 : 7.4, INK, true, "center");
        }
        y += rowH;
        drawLine(LEFT, y, RIGHT, y, RULE, 0.5);
      });
      for (let i = 1; i <= 6; i++) drawLine(xs[i], startY + barH, xs[i], y, i === 4 ? BORDER : RULE, i === 4 ? 0.9 : 0.5);
    }

    if (noteH > 0) {
      drawCellText(note, LEFT + 6, RIGHT - 6, y, noteH, 6.7, MUTED, false, "left");
      y += noteH;
    }
    ctx.strokeStyle = BORDER;
    ctx.lineWidth = 0.75;
    ctx.strokeRect(LEFT, startY, CONTENT_W, y - startY);
    return y;
  };

  const drawLedgerCard = (
    x: number, startY: number, width: number, title: string,
    items: PdfLedgerItem[], showSubHdr: boolean, dryRun: boolean
  ) => {
    let y = startY;
    const barH = 19, subHdrH = showSubHdr ? 15 : 0, bandH = 14, rowH = 16.5, strongH = 21;
    let totalH = barH + subHdrH;
    for (const it of items) totalH += it.type === "band" ? bandH : it.tone === "strong" ? strongH : rowH;
    if (dryRun) return startY + totalH;

    ctx.fillStyle = STEEL_BLUE;
    ctx.fillRect(x, y, width, barH);
    drawCellText(title, x + 7, x + width - 7, y, barH, 7.6, "#FFFFFF", true, "left");
    y += barH;

    const hasTwo = showSubHdr || items.some((it) => it.col2);
    const valColW = hasTwo ? 68 : 96;
    const c2L = x + width - valColW;
    const c1L = hasTwo ? c2L - valColW : c2L;

    if (showSubHdr) {
      ctx.fillStyle = TH_BG;
      ctx.fillRect(x, y, width, subHdrH);
      drawCellText("Item", x + 7, c1L - 2, y, subHdrH, 6.8, SUB_BAND_TEXT, true, "left");
      drawCellText("Initial", c1L, c2L - 4, y, subHdrH, 6.8, SUB_BAND_TEXT, true, "right");
      drawCellText(report.endColLabel || "Final", c2L, x + width - 6, y, subHdrH, 6.8, SUB_BAND_TEXT, true, "right");
      y += subHdrH;
      drawLine(x, y, x + width, y, BORDER, 0.7);
    }

    items.forEach((it, idx) => {
      if (it.type === "band") {
        ctx.fillStyle = SUB_BAND_BG;
        ctx.fillRect(x, y, width, bandH);
        drawCellText(it.label, x + 7, x + width - 7, y, bandH, 6.5, SUB_BAND_TEXT, true, "left");
        y += bandH;
        drawLine(x, y, x + width, y, RULE, 0.5);
      } else {
        const h = it.tone === "strong" ? strongH : rowH;
        ctx.fillStyle = it.tone === "strong" ? STRONG_BLUE_BG : it.tone === "subtle" ? SUBTLE_BLUE_BG : "#FFFFFF";
        ctx.fillRect(x, y, width, h);
        const lColor = it.tone === "strong" ? STRONG_BLUE_TEXT : it.tone === "subtle" ? INK : MUTED;
        const lBold = it.tone === "strong" || it.tone === "subtle";
        const lSize = it.tone === "strong" ? 8.0 : 7.4;
        const vColor = it.tone === "strong" ? STRONG_BLUE_TEXT : INK;
        const vSize = it.tone === "strong" ? 8.5 : 7.4;

        if (hasTwo && it.col2) {
          drawCellText(it.label, x + 7, c1L - 3, y, h, lSize, lColor, lBold, "left");
          drawCellText(it.col1, c1L, c2L - 4, y, h, vSize, vColor, true, "right");
          drawCellText(it.col2, c2L, x + width - 6, y, h, vSize, vColor, true, "right");
        } else if (hasTwo) {
          const splitX = x + width - 115;
          drawCellText(it.label, x + 7, splitX - 3, y, h, lSize, lColor, lBold, "left");
          drawCellText(it.col1, splitX, x + width - 6, y, h, vSize, vColor, true, "right");
        } else {
          drawCellText(it.label, x + 7, c1L - 3, y, h, lSize, lColor, lBold, "left");
          drawCellText(it.col1, c1L, x + width - 6, y, h, vSize, vColor, true, "right");
        }
        y += h;
        if (idx < items.length - 1) drawLine(x, y, x + width, y, RULE, 0.5);
      }
    });

    ctx.strokeStyle = BORDER;
    ctx.lineWidth = 0.75;
    ctx.strokeRect(x, startY, width, y - startY);
    return y;
  };

  const renderMain = (dryRun: boolean) => {
    let y = TOP;
    if (!dryRun) {
      ctx.font = fontStr(15, true);
      ctx.fillStyle = DARK_NAVY;
      ctx.textAlign = "center";
      ctx.textBaseline = "top";
      ctx.fillText(report.title || "DRAFT SURVEY REPORT", PAGE_W / 2, y);
    }
    y += 22;
    if (!dryRun) drawLine(LEFT, y, RIGHT, y, HEADER_RULE, 1.4);
    y += 10;

    const bannerH = 34;
    if (!dryRun && report.banner.length) {
      drawBox(LEFT, y, CONTENT_W, bannerH, 5, DARK_NAVY, null, 0);
      const colW = CONTENT_W / report.banner.length;
      report.banner.forEach((b, idx) => {
        const cx1 = LEFT + idx * colW + 3;
        const cx2 = LEFT + (idx + 1) * colW - 3;
        drawCellText(b.label || "", cx1, cx2, y + 4, 11, 6.1, BANNER_LBL, true, "center");
        drawCellText((b.value || "-").trim() || "-", cx1, cx2, y + 15, 14, 7.6, "#FFFFFF", true, "center");
      });
    }
    y += bannerH + 8;

    const infoH = 29;
    if (!dryRun && report.infoStrip.length) {
      const gap = 6;
      const boxW = (CONTENT_W - gap * (report.infoStrip.length - 1)) / report.infoStrip.length;
      report.infoStrip.forEach((it, idx) => {
        const x1 = LEFT + idx * (boxW + gap);
        drawBox(x1, y, boxW, infoH, 4, "#FFFFFF", BORDER, 0.7);
        drawCellText(it.label || "", x1 + 6, x1 + boxW - 6, y + 3, 10, 6.5, MUTED, false, "left");
        drawCellText((it.value || "-").trim() || "-", x1 + 6, x1 + boxW - 6, y + 13, 13, 7.9, INK, true, "left");
      });
    }
    y += infoH + 9;
    y = drawObserved(y, dryRun) + 9;

    const colGap = 10;
    const colW = (CONTENT_W - colGap) / 2;
    const leftEnd = drawLedgerCard(LEFT, y, colW, "CALCULATION", report.calcRows, !!report.isCompare, dryRun);
    let rightY = drawLedgerCard(LEFT + colW + colGap, y, colW, "DEADWEIGHT & DEDUCTIBLES", report.deductRows, !!report.isCompare, dryRun);
    rightY += 8;
    const rightEnd = drawLedgerCard(LEFT + colW + colGap, rightY, colW, "SURVEY REPORT RESULTS", report.resultRows, false, dryRun);
    y = Math.max(leftEnd, rightEnd) + 10;

    const remarkText = (report.remark || "").trim() || "-";
    const remLines = wrapLines(remarkText, CONTENT_W - 16, 7.7, false).slice(0, 6);
    const remBoxH = Math.max(48, 22 + remLines.length * 10.5 + 6);
    if (!dryRun) {
      drawBox(LEFT, y, CONTENT_W, remBoxH, 4, "#FFFFFF", BORDER, 0.75);
      drawCellText("Remarks", LEFT + 8, RIGHT - 8, y + 4, 11, 7.0, MUTED, false, "left");
      ctx.font = fontStr(7.7, false);
      ctx.fillStyle = INK;
      ctx.textAlign = "left";
      ctx.textBaseline = "top";
      remLines.forEach((ln, i) => ctx.fillText(ln, LEFT + 8, y + 17 + i * 10.5));
    }
    y += remBoxH;
    return y - TOP;
  };

  const sigs = report.signatures || [];
  const sigBoxH = sigs.length ? 70 : 0;
  const footerH = 14;
  const sigTopLimit = BOTTOM - footerH - sigBoxH - (sigBoxH ? 8 : 0);
  const availH = sigTopLimit - TOP;
  const measured = renderMain(true);
  const fitScale = measured > availH && measured > 0 ? availH / measured : 1;

  ctx.save();
  if (fitScale < 1) {
    ctx.translate(PAGE_W / 2, TOP);
    ctx.scale(fitScale, fitScale);
    ctx.translate(-PAGE_W / 2, -TOP);
  }
  renderMain(false);
  ctx.restore();

  if (sigs.length) {
    const topY = BOTTOM - footerH - sigBoxH;
    const gap = 8;
    const boxW = (CONTENT_W - gap * (sigs.length - 1)) / sigs.length;
    sigs.forEach((s, idx) => {
      const x1 = LEFT + idx * (boxW + gap);
      drawBox(x1, topY, boxW, sigBoxH, 4, "#FFFFFF", BORDER, 0.75);
      drawCellText(s.label || "Signature", x1 + 7, x1 + boxW - 7, topY + 5, 11, 7.3, MUTED, false, "left");
      if (s.name) drawCellText(s.name, x1 + 7, x1 + boxW - 7, topY + 16, 11, 7.4, INK, true, "left");
      const lineY = topY + sigBoxH - 21;
      drawLine(x1 + 7, lineY, x1 + boxW - 7, lineY, BORDER, 0.75);
      drawCellText("Signature", x1 + 7, x1 + boxW / 2, lineY + 4, 11, 6.7, MUTED, false, "left");
      if (s.date) drawCellText(s.date, x1 + boxW / 2, x1 + boxW - 7, lineY + 4, 11, 6.7, MUTED, false, "right");
    });
  }

  drawCellText(report.pageFooter || "Page 1 of 1", LEFT, RIGHT, BOTTOM - 11, 11, 7.0, MUTED, false, "right");
  return canvas;
}

export function canvasToA4PdfBlob(canvas: HTMLCanvasElement): Blob {
  const dataUrl = canvas.toDataURL("image/jpeg", 0.93);
  const b64 = dataUrl.split(",")[1];
  const binStr = atob(b64);
  const imgBytes = new Uint8Array(binStr.length);
  for (let i = 0; i < binStr.length; i++) imgBytes[i] = binStr.charCodeAt(i);

  const enc = new TextEncoder();
  const parts: BlobPart[] = [];
  const offsets: number[] = [0];
  let byteLen = 0;
  const pushStr = (s: string) => { const b = enc.encode(s); parts.push(b); byteLen += b.length; };
  const pushBytes = (b: Uint8Array<ArrayBuffer>) => { parts.push(b); byteLen += b.length; };
  const startObj = (objNum: number) => { offsets[objNum] = byteLen; pushStr(`${objNum} 0 obj\n`); };

  pushStr("%PDF-1.4\n");
  pushBytes(new Uint8Array([0x25, 0xe2, 0xe3, 0xcf, 0xd3, 0x0a]));
  startObj(1);
  pushStr("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n");
  startObj(2);
  pushStr("<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n");
  startObj(3);
  pushStr("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /XObject << /Im0 4 0 R >> >> /Contents 5 0 R >>\nendobj\n");
  startObj(4);
  pushStr(`<< /Type /XObject /Subtype /Image /Width ${canvas.width} /Height ${canvas.height} /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${imgBytes.length} >>\nstream\n`);
  pushBytes(imgBytes);
  pushStr("\nendstream\nendobj\n");
  const contentStream = "q 595 0 0 842 0 0 cm /Im0 Do Q\n";
  startObj(5);
  pushStr(`<< /Length ${contentStream.length} >>\nstream\n${contentStream}endstream\nendobj\n`);

  const xrefOffset = byteLen;
  pushStr("xref\n0 6\n0000000000 65535 f \n");
  for (let i = 1; i <= 5; i++) pushStr(String(offsets[i]).padStart(10, "0") + " 00000 n \n");
  pushStr(`trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n${xrefOffset}\n%%EOF\n`);
  return new Blob(parts, { type: "application/pdf" });
}

export async function exportSurveyPdf(report: PdfReportPayload, fileName: string): Promise<boolean> {
  if (isAndroidApp() && window.AndroidBridge?.exportSurveyPdf) {
    try {
      window.AndroidBridge.exportSurveyPdf(JSON.stringify(report), fileName);
      return true;
    } catch {
      // fallback
    }
  }
  try {
    const canvas = renderSurveyPdfCanvas(report);
    const blob = canvasToA4PdfBlob(canvas);
    const ok = await shareOrDownloadBlob(blob, fileName, "application/pdf");
    if (!ok) window.print();
    return ok;
  } catch {
    window.print();
    return false;
  }
}

export function triggerPrint(): void {
  if (postIosBridge({ action: "print" })) return;
  window.print();
}
