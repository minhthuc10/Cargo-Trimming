//! Pure-Rust offline A4 Portrait vector PDF generator matching the Mariner's Draft & Trim
//! Maritime Steel-Navy two-column reference layout. Zero platform/C dependencies.

use maritime_core::SurveyPdfReport;
use std::fmt::Write as FmtWrite;

const PAGE_W: f64 = 595.0;
const PAGE_H: f64 = 842.0;
const LEFT: f64 = 20.0;
const RIGHT: f64 = PAGE_W - LEFT;
const TOP: f64 = 16.0;
const BOTTOM: f64 = PAGE_H - 18.0;
const CONTENT_W: f64 = RIGHT - LEFT;

// Maritime Steel-Navy RGB palette (0..1)
const DARK_NAVY: (f64, f64, f64) = (0.063, 0.125, 0.200);
const STEEL_BLUE: (f64, f64, f64) = (0.157, 0.345, 0.510);
const INK: (f64, f64, f64) = (0.114, 0.161, 0.224);
const MUTED: (f64, f64, f64) = (0.400, 0.459, 0.529);
const BANNER_LBL: (f64, f64, f64) = (0.557, 0.655, 0.745);
const SUB_BAND_BG: (f64, f64, f64) = (0.922, 0.945, 0.965);
const SUB_BAND_TEXT: (f64, f64, f64) = (0.243, 0.388, 0.522);
const SUBTLE_BLUE_BG: (f64, f64, f64) = (0.918, 0.949, 0.980);
const STRONG_BLUE_BG: (f64, f64, f64) = (0.851, 0.910, 0.965);
const STRONG_BLUE_TEXT: (f64, f64, f64) = (0.106, 0.310, 0.510);
const TH_BG: (f64, f64, f64) = (0.949, 0.961, 0.973);
const ZEBRA_BG: (f64, f64, f64) = (0.980, 0.984, 0.992);
const BORDER: (f64, f64, f64) = (0.812, 0.847, 0.882);
const RULE: (f64, f64, f64) = (0.890, 0.914, 0.937);
const WHITE: (f64, f64, f64) = (1.0, 1.0, 1.0);

/// Convert Unicode (including Vietnamese diacritics and symbols) to clean PDF-safe ASCII
/// for standard Helvetica / Helvetica-Bold fonts so every PDF viewer renders reliably.
fn to_pdf_ascii(s: &str) -> String {
    let mut out = String::with_capacity(s.len());
    for ch in s.chars() {
        match ch {
            'à' | 'á' | 'ả' | 'ã' | 'ạ' | 'ă' | 'ằ' | 'ắ' | 'ẳ' | 'ẵ' | 'ặ' | 'â' | 'ầ'
            | 'ấ' | 'ẩ' | 'ẫ' | 'ậ' => out.push('a'),
            'À' | 'Á' | 'Ả' | 'Ã' | 'Ạ' | 'Ă' | 'Ằ' | 'Ắ' | 'Ẳ' | 'Ẵ' | 'Ặ' | 'Â' | 'Ầ'
            | 'Ấ' | 'Ẩ' | 'Ẫ' | 'Ậ' => out.push('A'),
            'è' | 'é' | 'ẻ' | 'ẽ' | 'ẹ' | 'ê' | 'ề' | 'ế' | 'ể' | 'ễ' | 'ệ' => out.push('e'),
            'È' | 'É' | 'Ẻ' | 'Ẽ' | 'Ẹ' | 'Ê' | 'Ề' | 'Ế' | 'Ể' | 'Ễ' | 'Ệ' => out.push('E'),
            'ì' | 'í' | 'ỉ' | 'ĩ' | 'ị' => out.push('i'),
            'Ì' | 'Í' | 'Ỉ' | 'Ĩ' | 'Ị' => out.push('I'),
            'ò' | 'ó' | 'ỏ' | 'õ' | 'ọ' | 'ô' | 'ồ' | 'ố' | 'ổ' | 'ỗ' | 'ộ' | 'ơ' | 'ờ'
            | 'ớ' | 'ở' | 'ỡ' | 'ợ' => out.push('o'),
            'Ò' | 'Ó' | 'Ỏ' | 'Õ' | 'Ọ' | 'Ô' | 'Ồ' | 'Ố' | 'Ổ' | 'Ỗ' | 'Ộ' | 'Ơ' | 'Ờ'
            | 'Ớ' | 'Ở' | 'Ỡ' | 'Ợ' => out.push('O'),
            'ù' | 'ú' | 'ủ' | 'ũ' | 'ụ' | 'ư' | 'ừ' | 'ứ' | 'ử' | 'ữ' | 'ự' => out.push('u'),
            'Ù' | 'Ú' | 'Ủ' | 'Ũ' | 'Ụ' | 'Ư' | 'Ừ' | 'Ứ' | 'Ử' | 'Ữ' | 'Ự' => out.push('U'),
            'ỳ' | 'ý' | 'ỷ' | 'ỹ' | 'ỵ' => out.push('y'),
            'Ỳ' | 'Ý' | 'Ỷ' | 'Ỹ' | 'Ỵ' => out.push('Y'),
            'đ' => out.push('d'),
            'Đ' => out.push('D'),
            '–' | '—' | '−' => out.push('-'),
            '•' => out.push_str(" - "),
            '→' => out.push_str("->"),
            '±' => out.push_str("+/-"),
            '…' => out.push_str("..."),
            '³' => out.push('3'),
            '²' => out.push('2'),
            'ρ' => out.push_str("rho"),
            'Δ' => out.push('d'),
            c if c.is_ascii() && (' '..='~').contains(&c) => out.push(c),
            '\n' | '\r' | '\t' => out.push(' '),
            _ => {}
        }
    }
    out
}

fn pdf_escape(s: &str) -> String {
    let ascii = to_pdf_ascii(s);
    let mut out = String::with_capacity(ascii.len() + 8);
    for ch in ascii.chars() {
        match ch {
            '\\' => out.push_str("\\\\"),
            '(' => out.push_str("\\("),
            ')' => out.push_str("\\)"),
            _ => out.push(ch),
        }
    }
    out
}

fn approx_text_width(text: &str, size: f64, bold: bool) -> f64 {
    let ascii = to_pdf_ascii(text);
    let factor = if bold { 0.56 } else { 0.52 };
    let mut w = 0.0;
    for ch in ascii.chars() {
        let cw = match ch {
            'i' | 'l' | 'I' | '.' | ',' | ':' | ';' | '!' | '|' | '\'' => 0.28,
            ' ' | '-' | '(' | ')' | '/' => 0.32,
            'm' | 'w' | 'M' | 'W' => 0.80,
            'A'..='Z' => 0.64,
            '0'..='9' => 0.56,
            _ => factor,
        };
        w += cw * size;
    }
    w
}

fn fit_text(text: &str, max_w: f64, size: f64, bold: bool) -> String {
    let ascii = to_pdf_ascii(text);
    if approx_text_width(&ascii, size, bold) <= max_w {
        return ascii;
    }
    let mut out = ascii;
    while out.len() > 1 && approx_text_width(&format!("{out}..."), size, bold) > max_w {
        out.pop();
    }
    format!("{out}...")
}

#[derive(Clone, Copy)]
enum Align {
    Left,
    Center,
    Right,
}

struct Canvas {
    ops: String,
}

impl Canvas {
    fn new() -> Self {
        Self {
            ops: String::with_capacity(16_384),
        }
    }

    /// Convert top-down Y (0 at top of A4) to PDF bottom-up Y.
    #[inline]
    fn py(y: f64) -> f64 {
        PAGE_H - y
    }

    fn rect_fill(&mut self, x: f64, y: f64, w: f64, h: f64, c: (f64, f64, f64)) {
        let _ = writeln!(
            self.ops,
            "{:.3} {:.3} {:.3} rg {:.2} {:.2} {:.2} {:.2} re f",
            c.0,
            c.1,
            c.2,
            x,
            Self::py(y + h),
            w,
            h
        );
    }

    fn rect_stroke(&mut self, x: f64, y: f64, w: f64, h: f64, c: (f64, f64, f64), lw: f64) {
        let _ = writeln!(
            self.ops,
            "{:.3} {:.3} {:.3} RG {:.2} w {:.2} {:.2} {:.2} {:.2} re S",
            c.0,
            c.1,
            c.2,
            lw,
            x,
            Self::py(y + h),
            w,
            h
        );
    }

    fn line(&mut self, x1: f64, y1: f64, x2: f64, y2: f64, c: (f64, f64, f64), lw: f64) {
        let _ = writeln!(
            self.ops,
            "{:.3} {:.3} {:.3} RG {:.2} w {:.2} {:.2} m {:.2} {:.2} l S",
            c.0,
            c.1,
            c.2,
            lw,
            x1,
            Self::py(y1),
            x2,
            Self::py(y2)
        );
    }

    #[allow(clippy::too_many_arguments)]
    fn text(
        &mut self,
        s: &str,
        x1: f64,
        x2: f64,
        y_top: f64,
        h: f64,
        size: f64,
        c: (f64, f64, f64),
        bold: bool,
        align: Align,
    ) {
        let pad = 4.0;
        let max_w = (x2 - x1 - pad * 2.0).max(8.0);
        let fitted = fit_text(s, max_w, size, bold);
        let tw = approx_text_width(&fitted, size, bold);
        let tx = match align {
            Align::Left => x1 + pad,
            Align::Center => x1 + ((x2 - x1 - tw) / 2.0).max(pad),
            Align::Right => (x2 - pad - tw).max(x1 + pad),
        };
        let baseline_y = y_top + (h + size * 0.72) / 2.0;
        let font = if bold { "/F2" } else { "/F1" };
        let _ = writeln!(
            self.ops,
            "BT {} {:.2} Tf {:.3} {:.3} {:.3} rg {:.2} {:.2} Td ({}) Tj ET",
            font,
            size,
            c.0,
            c.1,
            c.2,
            tx,
            Self::py(baseline_y),
            pdf_escape(&fitted)
        );
    }

    fn build_pdf(self) -> Vec<u8> {
        let stream_bytes = self.ops.as_bytes();
        let mut pdf = Vec::<u8>::with_capacity(stream_bytes.len() + 2048);
        pdf.extend_from_slice(b"%PDF-1.4\n%\xE2\xE3\xCF\xD3\n");

        let mut offsets = [0usize; 7]; // 1..=6

        // Obj 1: Catalog
        offsets[1] = pdf.len();
        pdf.extend_from_slice(b"1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n");

        // Obj 2: Pages
        offsets[2] = pdf.len();
        pdf.extend_from_slice(b"2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n");

        // Obj 3: Page
        offsets[3] = pdf.len();
        let page_obj = format!(
            "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 {:.0} {:.0}] /Resources << /Font << /F1 4 0 R /F2 5 0 R >> >> /Contents 6 0 R >>\nendobj\n",
            PAGE_W, PAGE_H
        );
        pdf.extend_from_slice(page_obj.as_bytes());

        // Obj 4: Helvetica
        offsets[4] = pdf.len();
        pdf.extend_from_slice(
            b"4 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>\nendobj\n",
        );

        // Obj 5: Helvetica-Bold
        offsets[5] = pdf.len();
        pdf.extend_from_slice(
            b"5 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>\nendobj\n",
        );

        // Obj 6: Content stream
        offsets[6] = pdf.len();
        let header = format!("6 0 obj\n<< /Length {} >>\nstream\n", stream_bytes.len());
        pdf.extend_from_slice(header.as_bytes());
        pdf.extend_from_slice(stream_bytes);
        pdf.extend_from_slice(b"\nendstream\nendobj\n");

        let xref_offset = pdf.len();
        pdf.extend_from_slice(b"xref\n0 7\n0000000000 65535 f \n");
        for &off in offsets.iter().skip(1) {
            let line = format!("{off:010} 00000 n \n");
            pdf.extend_from_slice(line.as_bytes());
        }

        let trailer = format!(
            "trailer\n<< /Size 7 /Root 1 0 R >>\nstartxref\n{xref_offset}\n%%EOF\n"
        );
        pdf.extend_from_slice(trailer.as_bytes());
        pdf
    }
}

pub fn render_survey_pdf_bytes(report: &SurveyPdfReport) -> Vec<u8> {
    let mut c = Canvas::new();

    // Background white
    c.rect_fill(0.0, 0.0, PAGE_W, PAGE_H, WHITE);

    let mut y = TOP;

    // 1. Navy Header Banner
    let banner_h = 56.0;
    c.rect_fill(LEFT, y, CONTENT_W, banner_h, DARK_NAVY);
    c.text(
        &report.title,
        LEFT + 6.0,
        RIGHT - 6.0,
        y + 4.0,
        20.0,
        13.0,
        WHITE,
        true,
        Align::Left,
    );
    c.line(LEFT + 10.0, y + 26.0, RIGHT - 10.0, y + 26.0, STEEL_BLUE, 0.8);

    if !report.banner.is_empty() {
        let col_w = (CONTENT_W - 12.0) / (report.banner.len() as f64);
        for (i, item) in report.banner.iter().enumerate() {
            let x1 = LEFT + 6.0 + (i as f64) * col_w;
            let x2 = x1 + col_w;
            c.text(&item.label, x1, x2, y + 27.0, 11.0, 6.5, BANNER_LBL, true, Align::Left);
            c.text(&item.value, x1, x2, y + 37.0, 14.0, 8.5, WHITE, true, Align::Left);
        }
    }
    y += banner_h + 6.0;

    // 2. Info Strip
    if !report.info_strip.is_empty() {
        let strip_h = 26.0;
        c.rect_fill(LEFT, y, CONTENT_W, strip_h, TH_BG);
        c.rect_stroke(LEFT, y, CONTENT_W, strip_h, BORDER, 0.6);
        let col_w = CONTENT_W / (report.info_strip.len() as f64);
        for (i, item) in report.info_strip.iter().enumerate() {
            let x1 = LEFT + (i as f64) * col_w;
            let x2 = x1 + col_w;
            if i > 0 {
                c.line(x1, y + 3.0, x1, y + strip_h - 3.0, RULE, 0.5);
            }
            c.text(&item.label, x1, x2, y + 2.0, 10.0, 6.2, MUTED, true, Align::Left);
            c.text(&item.value, x1, x2, y + 11.0, 13.0, 8.0, INK, true, Align::Left);
        }
        y += strip_h + 8.0;
    }

    // 3. Observed Drafts & Perpendicular Correction Table
    let sec_h = 16.0;
    c.rect_fill(LEFT, y, CONTENT_W, sec_h, STEEL_BLUE);
    c.text(
        "OBSERVED DRAFTS & PERPENDICULAR CORRECTION (m)",
        LEFT + 4.0,
        RIGHT - 4.0,
        y,
        sec_h,
        8.0,
        WHITE,
        true,
        Align::Left,
    );
    y += sec_h;

    let th_h = 16.0;
    c.rect_fill(LEFT, y, CONTENT_W, th_h, TH_BG);
    c.rect_stroke(LEFT, y, CONTENT_W, th_h, BORDER, 0.5);

    if report.is_compare {
        let cols = [55.0, 62.0, 62.0, 62.0, 64.0, 62.0, 62.0, 62.0, 64.0];
        let headers = [
            "STATION",
            "INIT PORT",
            "INIT STBD",
            "INIT MEAN",
            "INIT dCORR",
            "END PORT",
            "END STBD",
            "END MEAN",
            "END dCORR",
        ];
        let mut x = LEFT;
        for (idx, (&w, hdr)) in cols.iter().zip(headers.iter()).enumerate() {
            let label = if idx >= 5 {
                hdr.replace("END", &report.end_col_label.to_uppercase())
            } else {
                hdr.to_string()
            };
            c.text(&label, x, x + w, y, th_h, 6.5, SUB_BAND_TEXT, true, Align::Center);
            x += w;
        }
        y += th_h;

        let rh = 16.0;
        for (ri, r) in report.observed_rows.iter().enumerate() {
            if ri % 2 == 1 {
                c.rect_fill(LEFT, y, CONTENT_W, rh, ZEBRA_BG);
            }
            c.rect_stroke(LEFT, y, CONTENT_W, rh, RULE, 0.4);
            let vals = [
                &r.station,
                &r.init_port,
                &r.init_stbd,
                &r.init_mean,
                &r.init_corr,
                &r.end_port,
                &r.end_stbd,
                &r.end_mean,
                &r.end_corr,
            ];
            let mut x = LEFT;
            for (ci, (&w, v)) in cols.iter().zip(vals.iter()).enumerate() {
                let bold = ci == 0 || ci == 4 || ci == 8;
                let color = if ci == 4 || ci == 8 { STRONG_BLUE_TEXT } else { INK };
                c.text(v, x, x + w, y, rh, 7.6, color, bold, Align::Center);
                x += w;
            }
            y += rh;
        }
    } else {
        let cols = [95.0, 115.0, 115.0, 115.0, 115.0];
        let headers = ["STATION", "PORT (m)", "STBD (m)", "MEAN (m)", "CORR d (m)"];
        let mut x = LEFT;
        for (&w, hdr) in cols.iter().zip(headers.iter()) {
            c.text(hdr, x, x + w, y, th_h, 7.0, SUB_BAND_TEXT, true, Align::Center);
            x += w;
        }
        y += th_h;
        let rh = 16.0;
        for (ri, r) in report.observed_rows.iter().enumerate() {
            if ri % 2 == 1 {
                c.rect_fill(LEFT, y, CONTENT_W, rh, ZEBRA_BG);
            }
            c.rect_stroke(LEFT, y, CONTENT_W, rh, RULE, 0.4);
            let vals = [&r.station, &r.init_port, &r.init_stbd, &r.init_mean, &r.init_corr];
            let mut x = LEFT;
            for (ci, (&w, v)) in cols.iter().zip(vals.iter()).enumerate() {
                let bold = ci == 0 || ci == 4;
                let color = if ci == 4 { STRONG_BLUE_TEXT } else { INK };
                c.text(v, x, x + w, y, rh, 8.0, color, bold, Align::Center);
                x += w;
            }
            y += rh;
        }
    }

    if !report.observed_note.trim().is_empty() {
        c.text(
            &report.observed_note,
            LEFT,
            RIGHT,
            y + 2.0,
            12.0,
            6.8,
            MUTED,
            false,
            Align::Left,
        );
        y += 16.0;
    } else {
        y += 8.0;
    }

    // 4. Two-Column Ledger: Left = Calculations, Right = Deductibles + Results
    let gap = 10.0;
    let col_w = (CONTENT_W - gap) / 2.0;
    let left_x = LEFT;
    let right_x = LEFT + col_w + gap;

    let end_hdr = report.end_col_label.as_str();
    let draw_ledger = |canvas: &mut Canvas,
                       items: &[maritime_core::SurveyPdfLedgerItem],
                       x0: f64,
                       mut cy: f64,
                       w: f64,
                       is_cmp: bool|
     -> f64 {
        let row_h = 15.5;
        let lbl_w = if is_cmp { w * 0.46 } else { w * 0.58 };
        let val_w = if is_cmp { (w - lbl_w) / 2.0 } else { w - lbl_w };

        if is_cmp {
            canvas.rect_fill(x0, cy, w, 13.5, TH_BG);
            canvas.rect_stroke(x0, cy, w, 13.5, BORDER, 0.4);
            canvas.text("ITEM", x0 + 2.0, x0 + lbl_w, cy, 13.5, 6.4, MUTED, true, Align::Left);
            canvas.text("INITIAL", x0 + lbl_w, x0 + lbl_w + val_w, cy, 13.5, 6.4, SUB_BAND_TEXT, true, Align::Right);
            canvas.text(&end_hdr.to_uppercase(), x0 + lbl_w + val_w, x0 + w - 2.0, cy, 13.5, 6.4, SUB_BAND_TEXT, true, Align::Right);
            cy += 13.5;
        }

        for item in items {
            if item.item_type == "band" {
                canvas.rect_fill(x0, cy, w, 14.5, SUB_BAND_BG);
                canvas.rect_stroke(x0, cy, w, 14.5, BORDER, 0.5);
                canvas.text(
                    &item.label,
                    x0 + 2.0,
                    x0 + w - 2.0,
                    cy,
                    14.5,
                    7.0,
                    SUB_BAND_TEXT,
                    true,
                    Align::Left,
                );
                cy += 14.5;
            } else {
                let (bg, txt_c, bold) = match item.tone.as_str() {
                    "strong" => (Some(STRONG_BLUE_BG), STRONG_BLUE_TEXT, true),
                    "subtle" => (Some(SUBTLE_BLUE_BG), INK, true),
                    _ => (None, INK, false),
                };
                if let Some(b) = bg {
                    canvas.rect_fill(x0, cy, w, row_h, b);
                }
                canvas.rect_stroke(x0, cy, w, row_h, RULE, 0.4);
                canvas.text(
                    &item.label,
                    x0 + 2.0,
                    x0 + lbl_w,
                    cy,
                    row_h,
                    7.2,
                    txt_c,
                    bold,
                    Align::Left,
                );
                if is_cmp && !item.col2.is_empty() {
                    canvas.text(
                        &item.col1,
                        x0 + lbl_w,
                        x0 + lbl_w + val_w,
                        cy,
                        row_h,
                        7.2,
                        txt_c,
                        bold,
                        Align::Right,
                    );
                    canvas.text(
                        &item.col2,
                        x0 + lbl_w + val_w,
                        x0 + w - 2.0,
                        cy,
                        row_h,
                        7.2,
                        txt_c,
                        bold,
                        Align::Right,
                    );
                } else {
                    canvas.text(
                        &item.col1,
                        x0 + lbl_w,
                        x0 + w - 2.0,
                        cy,
                        row_h,
                        if item.tone == "strong" { 8.2 } else { 7.4 },
                        txt_c,
                        bold,
                        Align::Right,
                    );
                }
                cy += row_h;
            }
        }
        cy
    };

    let y_left_end = draw_ledger(&mut c, &report.calc_rows, left_x, y, col_w, report.is_compare);
    let y_right_mid = draw_ledger(
        &mut c,
        &report.deduct_rows,
        right_x,
        y,
        col_w,
        report.is_compare,
    );
    let y_right_end = draw_ledger(
        &mut c,
        &report.result_rows,
        right_x,
        y_right_mid + 6.0,
        col_w,
        report.is_compare,
    );

    y = y_left_end.max(y_right_end) + 10.0;

    // 5. Remarks Box
    let rem_h = 52.0;
    if y + rem_h + 90.0 < BOTTOM {
        c.rect_fill(LEFT, y, CONTENT_W, 14.0, SUB_BAND_BG);
        c.rect_stroke(LEFT, y, CONTENT_W, rem_h, BORDER, 0.5);
        c.text(
            "REMARKS",
            LEFT + 4.0,
            RIGHT - 4.0,
            y,
            14.0,
            7.0,
            SUB_BAND_TEXT,
            true,
            Align::Left,
        );
        let rem_text = if report.remark.trim().is_empty() {
            "All tanks sounded and verified. Draft survey performed in accordance with standard maritime practice."
        } else {
            report.remark.as_str()
        };
        c.text(
            rem_text,
            LEFT + 4.0,
            RIGHT - 4.0,
            y + 16.0,
            16.0,
            7.5,
            INK,
            false,
            Align::Left,
        );
        y += rem_h + 12.0;
    }

    // 6. Signature Blocks (anchored above footer)
    let sig_h = 64.0;
    let sig_y = (BOTTOM - 16.0 - sig_h).max(y);
    if !report.signatures.is_empty() {
        let count = report.signatures.len() as f64;
        let box_w = (CONTENT_W - gap * (count - 1.0)) / count;
        for (i, sig) in report.signatures.iter().enumerate() {
            let bx = LEFT + (i as f64) * (box_w + gap);
            c.rect_stroke(bx, sig_y, box_w, sig_h, BORDER, 0.6);
            c.text(
                &sig.label,
                bx + 4.0,
                bx + box_w - 4.0,
                sig_y + 4.0,
                14.0,
                7.6,
                SUB_BAND_TEXT,
                true,
                Align::Left,
            );
            c.line(
                bx + 10.0,
                sig_y + sig_h - 18.0,
                bx + box_w - 10.0,
                sig_y + sig_h - 18.0,
                BORDER,
                0.6,
            );
            let sub = if sig.date.is_empty() {
                sig.name.clone()
            } else if sig.name.is_empty() {
                format!("Date: {}", sig.date)
            } else {
                format!("{}  |  {}", sig.name, sig.date)
            };
            c.text(
                &sub,
                bx + 4.0,
                bx + box_w - 4.0,
                sig_y + sig_h - 16.0,
                14.0,
                7.0,
                MUTED,
                false,
                Align::Left,
            );
        }
    }

    // 7. Page Footer
    c.line(LEFT, BOTTOM - 10.0, RIGHT, BOTTOM - 10.0, RULE, 0.5);
    c.text(
        &report.page_footer,
        LEFT,
        RIGHT,
        BOTTOM - 9.0,
        12.0,
        6.8,
        MUTED,
        false,
        Align::Right,
    );

    c.build_pdf()
}

pub fn render_survey_pdf_from_json(json: &str) -> Result<Vec<u8>, String> {
    let report: SurveyPdfReport =
        serde_json::from_str(json).map_err(|e| format!("Invalid SurveyPdfReport JSON: {e}"))?;
    Ok(render_survey_pdf_bytes(&report))
}

#[cfg(test)]
mod tests {
    use super::*;
    use maritime_core::{
        build_survey_pdf_report, mv_meridian_demo, recompute_all_surveys, ComparePair, Language,
    };

    #[test]
    fn generates_valid_a4_pdf_for_mv_meridian_en_and_vi() {
        let demo = mv_meridian_demo();
        let all = recompute_all_surveys(
            &demo.vessel,
            &demo.surveys[0],
            &demo.surveys[1],
            &demo.surveys[2],
            ComparePair::InitialToFinal,
        );
        for lang in [Language::En, Language::Vi] {
            let rpt = build_survey_pdf_report(
                &demo.vessel,
                &demo.surveys[0],
                &demo.surveys[2],
                &all,
                ComparePair::InitialToFinal,
                true,
                2,
                "Ghi chú tiếng Việt kiểm tra UTF-8",
                lang,
            );
            let bytes = render_survey_pdf_bytes(&rpt);
            assert!(bytes.starts_with(b"%PDF-1.4"));
            assert!(bytes.ends_with(b"%%EOF\n"));
            assert!(bytes.len() > 2000);
        }
    }
}
