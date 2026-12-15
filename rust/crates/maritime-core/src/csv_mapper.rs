use crate::types::HydroRow;
use serde::{Deserialize, Serialize};
use std::collections::{BTreeMap, HashSet};

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub enum CsvLcfMode {
    None,
    ApNeedsLbp,
    ApToMidship,
    AlreadyMidship,
    FlippedToAftPos,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct CsvMapping {
    pub draft_col: i32,
    pub disp_col: i32, // -1 if none
    pub tpc_col: i32,
    pub mtc_col: i32,
    pub lcf_col: i32,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct CsvParsePreview {
    pub valid: bool,
    pub error: Option<String>,
    pub delim_name: String,
    pub has_header: bool,
    pub line_count: u32,
    pub col_count: u32,
    pub headers: Vec<String>,
    pub preview_rows: Vec<Vec<String>>,
    pub guessed_mapping: CsvMapping,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct CsvImportAnalysis {
    pub mode: CsvLcfMode,
    pub note: String,
    pub duplicate_count: u32,
    pub raw_rows: Vec<HydroRow>,
    pub converted_rows: Vec<HydroRow>,
}

fn parse_num(s: &str) -> Option<f64> {
    let trimmed = s.trim();
    if trimmed.is_empty() {
        return None;
    }
    let normalized = trimmed.replace(',', "");
    normalized.parse::<f64>().ok().filter(|v| v.is_finite())
}

type SplitCsvResult = (Vec<Vec<String>>, usize, bool, String);

fn split_csv_lines(raw_text: &str) -> Result<SplitCsvResult, String> {
    let cleaned = raw_text.trim_start_matches('\u{feff}');
    let lines: Vec<&str> = cleaned
        .lines()
        .map(|l| l.trim())
        .filter(|l| !l.is_empty())
        .collect();
    if lines.is_empty() {
        return Err("Empty file or text.".to_string());
    }

    let sample = lines
        .iter()
        .take(5)
        .copied()
        .collect::<Vec<_>>()
        .join("\n");
    let (delim, delim_name) = if sample.contains('\t') {
        ('\t', "Tab")
    } else if sample.contains(';') {
        (';', "Semicolon")
    } else {
        (',', "Comma")
    };

    let split_line = |line: &str| -> Vec<String> {
        if delim != ',' {
            return line
                .split(delim)
                .map(|s| s.trim().trim_matches('"').to_string())
                .collect();
        }
        let mut out = Vec::new();
        let mut cur = String::new();
        let mut in_q = false;
        for ch in line.chars() {
            if ch == '"' {
                in_q = !in_q;
                continue;
            }
            if ch == ',' && !in_q {
                out.push(cur.trim().to_string());
                cur.clear();
            } else {
                cur.push(ch);
            }
        }
        out.push(cur.trim().to_string());
        out
    };

    let rows: Vec<Vec<String>> = lines.into_iter().map(split_line).collect();
    let max_cols = rows.iter().map(|r| r.len()).max().unwrap_or(0);
    if max_cols < 4 {
        return Err("CSV must have at least 4 columns (Draft, TPC, MTC, LCF).".to_string());
    }

    let has_header = rows[0]
        .iter()
        .any(|c| c.chars().any(|ch| ch.is_ascii_alphabetic()));
    Ok((rows, max_cols, has_header, delim_name.to_string()))
}

fn guess_mapping(rows: &[Vec<String>], max_cols: usize, has_header: bool) -> CsvMapping {
    let headers: Vec<String> = if has_header {
        rows[0].iter().map(|c| c.to_lowercase()).collect()
    } else {
        (0..max_cols).map(|i| format!("col {}", i + 1)).collect()
    };

    let find_col = |pats: &[&str]| -> i32 {
        headers
            .iter()
            .position(|c| pats.iter().any(|p| c.contains(p)))
            .map(|i| i as i32)
            .unwrap_or(-1)
    };

    let mut i_draft = find_col(&["draft", "draught", "mean", "d_m", "d(m)"]);
    let mut i_disp = find_col(&["disp", "displacement", "delta", "displ"]);
    let mut i_tpc = find_col(&["tpc", "t.p.c", "t/cm"]);
    let mut i_mtc = find_col(&["mctc", "mct", "mtc", "m.t.c", "mt1", "moment"]);
    let mut i_lcf = find_col(&["lcf", "l.c.f", "xf", "flotation"]);

    let mut used: HashSet<i32> = [i_draft, i_disp, i_tpc, i_mtc, i_lcf]
        .into_iter()
        .filter(|&i| i >= 0)
        .collect();

    let mut pick_fallback = |preferred: i32| -> i32 {
        if preferred >= 0 && (preferred as usize) < max_cols && !used.contains(&preferred) {
            used.insert(preferred);
            return preferred;
        }
        for c in 0..(max_cols as i32) {
            if !used.contains(&c) {
                used.insert(c);
                return c;
            }
        }
        preferred.clamp(0, (max_cols as i32) - 1)
    };

    if i_draft < 0 {
        i_draft = pick_fallback(0);
    }
    if i_tpc < 0 || i_mtc < 0 || i_lcf < 0 {
        if max_cols >= 5 {
            if i_disp < 0 && !has_header {
                i_disp = pick_fallback(1);
            }
            if i_tpc < 0 {
                i_tpc = pick_fallback(2);
            }
            if i_lcf < 0 {
                i_lcf = pick_fallback(3);
            }
            if i_mtc < 0 {
                i_mtc = pick_fallback(4);
            }
        } else {
            i_disp = -1;
            if i_tpc < 0 {
                i_tpc = pick_fallback(1);
            }
            if i_mtc < 0 {
                i_mtc = pick_fallback(2);
            }
            if i_lcf < 0 {
                i_lcf = pick_fallback(3);
            }
        }
    }

    CsvMapping {
        draft_col: i_draft,
        disp_col: i_disp,
        tpc_col: i_tpc,
        mtc_col: i_mtc,
        lcf_col: i_lcf,
    }
}

pub fn preview_hydro_csv(raw_text: &str) -> CsvParsePreview {
    match split_csv_lines(raw_text) {
        Err(err) => CsvParsePreview {
            valid: false,
            error: Some(err),
            delim_name: String::new(),
            has_header: false,
            line_count: 0,
            col_count: 0,
            headers: Vec::new(),
            preview_rows: Vec::new(),
            guessed_mapping: CsvMapping {
                draft_col: 0,
                disp_col: -1,
                tpc_col: 1,
                mtc_col: 2,
                lcf_col: 3,
            },
        },
        Ok((rows, max_cols, has_header, delim_name)) => {
            let guessed = guess_mapping(&rows, max_cols, has_header);
            let headers = if has_header {
                (0..max_cols)
                    .map(|idx| {
                        rows[0]
                            .get(idx)
                            .cloned()
                            .filter(|s| !s.is_empty())
                            .unwrap_or_else(|| format!("Col {}", idx + 1))
                    })
                    .collect()
            } else {
                (0..max_cols).map(|idx| format!("Col {}", idx + 1)).collect()
            };
            let data_start = if has_header { 1 } else { 0 };
            let preview_rows = rows
                .iter()
                .skip(data_start)
                .take(4)
                .cloned()
                .collect();
            CsvParsePreview {
                valid: true,
                error: None,
                delim_name,
                has_header,
                line_count: rows.len() as u32,
                col_count: max_cols as u32,
                headers,
                preview_rows,
                guessed_mapping: guessed,
            }
        }
    }
}

pub fn parse_and_analyze_hydro_csv(
    raw_text: &str,
    has_header: bool,
    mapping: &CsvMapping,
    vessel_lbp: Option<f64>,
) -> CsvImportAnalysis {
    let Ok((rows, _, _, _)) = split_csv_lines(raw_text) else {
        return CsvImportAnalysis {
            mode: CsvLcfMode::None,
            note: "No valid numeric rows found with current column mapping.".to_string(),
            duplicate_count: 0,
            raw_rows: Vec::new(),
            converted_rows: Vec::new(),
        };
    };

    let start_idx = if has_header { 1 } else { 0 };
    let mut buckets: BTreeMap<i64, Vec<HydroRow>> = BTreeMap::new();

    for cols in rows.iter().skip(start_idx) {
        let get_col = |c: i32| -> Option<&str> {
            if c < 0 {
                None
            } else {
                cols.get(c as usize).map(|s| s.as_str())
            }
        };
        let Some(d) = get_col(mapping.draft_col).and_then(parse_num) else {
            continue;
        };
        let disp = get_col(mapping.disp_col).and_then(parse_num);
        let Some(tpc) = get_col(mapping.tpc_col).and_then(parse_num).filter(|&v| v > 0.0) else {
            continue;
        };
        let Some(mtc) = get_col(mapping.mtc_col).and_then(parse_num).filter(|&v| v > 0.0) else {
            continue;
        };
        let Some(lcf) = get_col(mapping.lcf_col).and_then(parse_num) else {
            continue;
        };
        let key = (d * 10000.0).round() as i64;
        buckets.entry(key).or_default().push(HydroRow {
            draft: d,
            disp,
            tpc,
            mtc,
            lcf,
        });
    }

    let mut dup_count = 0u32;
    let mut raw_rows = Vec::with_capacity(buckets.len());
    for (_, grp) in buckets {
        if grp.len() > 1 {
            dup_count += (grp.len() - 1) as u32;
        }
        if let Some(last) = grp.into_iter().last() {
            raw_rows.push(last);
        }
    }
    raw_rows.sort_by(|a, b| a.draft.total_cmp(&b.draft));

    if raw_rows.is_empty() {
        return CsvImportAnalysis {
            mode: CsvLcfMode::None,
            note: "No valid numeric rows found with current column mapping.".to_string(),
            duplicate_count: dup_count,
            raw_rows: Vec::new(),
            converted_rows: Vec::new(),
        };
    }

    let has_valid_lbp = vessel_lbp.map(|v| v.is_finite() && v > 0.0).unwrap_or(false);
    let lbp = vessel_lbp.filter(|v| v.is_finite() && *v > 0.0).unwrap_or(220.0);
    let extra_note = if dup_count > 0 {
        format!(" ({dup_count} duplicate draft row(s) collapsed)")
    } else {
        String::new()
    };

    let min_lcf = raw_rows
        .iter()
        .map(|r| r.lcf)
        .fold(f64::INFINITY, f64::min);
    let max_lcf = raw_rows
        .iter()
        .map(|r| r.lcf)
        .fold(f64::NEG_INFINITY, f64::max);
    let all_pos = min_lcf >= 0.0;
    let is_ap_datum = if has_valid_lbp {
        all_pos && max_lcf >= lbp * 0.25
    } else {
        all_pos && max_lcf > 20.0
    };

    let first_orig = raw_rows.first().unwrap().lcf;
    let last_orig = raw_rows.last().unwrap().lcf;

    if is_ap_datum && !has_valid_lbp {
        return CsvImportAnalysis {
            mode: CsvLcfMode::ApNeedsLbp,
            note: format!(
                "Positive AP-like LCF detected ({first_orig:.2} -> {last_orig:.2} m), but Vessel LBP is missing.{extra_note}"
            ),
            duplicate_count: dup_count,
            converted_rows: raw_rows.clone(),
            raw_rows,
        };
    }

    if is_ap_datum {
        let converted_rows: Vec<HydroRow> = raw_rows
            .iter()
            .map(|r| HydroRow {
                lcf: (lbp / 2.0) - r.lcf,
                ..r.clone()
            })
            .collect();
        let first_mid = (lbp / 2.0) - first_orig;
        let last_mid = (lbp / 2.0) - last_orig;
        return CsvImportAnalysis {
            mode: CsvLcfMode::ApToMidship,
            note: format!(
                "AP LCF detected ({first_orig:.2} -> {last_orig:.2} m) -> Midship (+Aft/-Fwd): {first_mid:+.2} -> {last_mid:+.2} m (LBP {lbp:.1} m).{extra_note}"
            ),
            duplicate_count: dup_count,
            raw_rows,
            converted_rows,
        };
    }

    let already_aft_pos = raw_rows.len() < 2 || last_orig >= first_orig;
    if already_aft_pos {
        return CsvImportAnalysis {
            mode: CsvLcfMode::AlreadyMidship,
            note: format!(
                "Midship (+Aft/-Fwd) LCF detected ({first_orig:+.2} -> {last_orig:+.2} m), {} rows.{extra_note}",
                raw_rows.len()
            ),
            duplicate_count: dup_count,
            converted_rows: raw_rows.clone(),
            raw_rows,
        };
    }

    let converted_rows: Vec<HydroRow> = raw_rows
        .iter()
        .map(|r| HydroRow {
            lcf: -r.lcf,
            ..r.clone()
        })
        .collect();
    CsvImportAnalysis {
        mode: CsvLcfMode::FlippedToAftPos,
        note: format!(
            "Decreasing Midship LCF ({first_orig:+.2} -> {last_orig:+.2} m): confirm sign before import.{extra_note}"
        ),
        duplicate_count: dup_count,
        raw_rows,
        converted_rows,
    }
}
