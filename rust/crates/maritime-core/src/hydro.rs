use crate::types::{HoldDelta, HoldSpec, HydroRow, TrimmingTable, TrimmingTableRow};

#[inline]
pub fn lerp(a: f64, b: f64, f: f64) -> f64 {
    a + (b - a) * f
}

/// Unified Midship coordinate system: Aft = +, Forward = -.
/// If a positive AP value (lcf >= 0.25 * lbp) is encountered, converts automatically via LBP/2 - lcf.
pub fn lcf_midship_aft_pos(lcf: f64, lbp: f64) -> f64 {
    if !lcf.is_finite() {
        return f64::NAN;
    }
    if lbp.is_finite() && lbp > 0.0 && lcf >= lbp * 0.25 {
        (lbp / 2.0) - lcf
    } else {
        lcf
    }
}

/// Normalize Hold LCGs to Midship (+Aft / -Fwd).
pub fn resolve_hold_lcg_midship(holds: &[HoldSpec], lbp: f64, lcf_keep_ap: bool) -> Vec<f64> {
    let vals: Vec<f64> = holds.iter().map(|h| h.lcg).collect();
    let finite_vals: Vec<f64> = vals.iter().copied().filter(|v| v.is_finite()).collect();

    if finite_vals.len() >= 2 {
        let first_f = finite_vals[0];
        let last_f = finite_vals[finite_vals.len() - 1];
        if first_f > last_f {
            let all_pos = finite_vals.iter().all(|&v| v >= 0.0);
            if all_pos
                && lbp.is_finite()
                && lbp > 0.0
                && ((vals[0].is_finite() && vals[0] > lbp * 0.5) || lcf_keep_ap)
            {
                return vals
                    .into_iter()
                    .map(|v| if v.is_finite() { (lbp / 2.0) - v } else { f64::NAN })
                    .collect();
            }
            return vals
                .into_iter()
                .map(|v| if v.is_finite() { -v } else { f64::NAN })
                .collect();
        }
    } else if finite_vals.len() == 1 && lbp.is_finite() && lbp > 0.0 && finite_vals[0] > lbp * 0.5 {
        return vals
            .into_iter()
            .map(|v| if v.is_finite() { (lbp / 2.0) - v } else { f64::NAN })
            .collect();
    }
    vals
}

#[derive(Debug, Clone)]
pub struct HydroLookup {
    pub draft: f64,
    pub disp: Option<f64>,
    pub tpc: f64,
    pub mtc: f64,
    pub lcf: f64,
    pub clamped: bool,
}

#[derive(Debug, Clone)]
pub struct DraftByDispLookup {
    pub draft: f64,
    pub clamped: bool,
}

#[derive(Debug, Clone)]
pub struct HydroTable {
    pub rows: Vec<HydroRow>,
    pub min_draft: f64,
    pub max_draft: f64,
}

impl HydroTable {
    /// Clean, filter, sort ascending by draft, and deduplicate within 0.1 mm.
    pub fn from_rows(raw: &[HydroRow]) -> Option<Self> {
        let mut sorted: Vec<HydroRow> = raw
            .iter()
            .filter(|r| {
                r.draft.is_finite()
                    && r.tpc.is_finite()
                    && r.tpc > 0.0
                    && r.mtc.is_finite()
                    && r.mtc > 0.0
                    && r.lcf.is_finite()
            })
            .cloned()
            .collect();
        sorted.sort_by(|a, b| a.draft.total_cmp(&b.draft));

        let mut clean: Vec<HydroRow> = Vec::with_capacity(sorted.len());
        for r in sorted {
            if let Some(last) = clean.last_mut() {
                if (last.draft - r.draft).abs() < 1e-4 {
                    *last = r;
                    continue;
                }
            }
            clean.push(r);
        }

        if clean.is_empty() {
            return None;
        }
        let min_draft = clean.first().unwrap().draft;
        let max_draft = clean.last().unwrap().draft;
        Some(Self {
            rows: clean,
            min_draft,
            max_draft,
        })
    }

    pub fn lookup(&self, target_draft: f64) -> Option<HydroLookup> {
        if self.rows.is_empty() || !target_draft.is_finite() {
            return None;
        }
        let n = self.rows.len();
        if n == 1 || target_draft <= self.rows[0].draft {
            let r = &self.rows[0];
            return Some(HydroLookup {
                draft: r.draft,
                disp: r.disp,
                tpc: r.tpc,
                mtc: r.mtc,
                lcf: r.lcf,
                clamped: target_draft < r.draft,
            });
        }
        if target_draft >= self.rows[n - 1].draft {
            let r = &self.rows[n - 1];
            return Some(HydroLookup {
                draft: r.draft,
                disp: r.disp,
                tpc: r.tpc,
                mtc: r.mtc,
                lcf: r.lcf,
                clamped: target_draft > r.draft,
            });
        }

        let mut lo = 0usize;
        let mut hi = n - 1;
        while lo + 1 < hi {
            let mid = (lo + hi) >> 1;
            if self.rows[mid].draft <= target_draft {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        let r0 = &self.rows[lo];
        let r1 = &self.rows[hi];
        let span = r1.draft - r0.draft;
        let f = if span > 1e-9 {
            (target_draft - r0.draft) / span
        } else {
            0.0
        };
        let disp = match (r0.disp, r1.disp) {
            (Some(d0), Some(d1)) if d0.is_finite() && d1.is_finite() => Some(lerp(d0, d1, f)),
            _ => None,
        };
        Some(HydroLookup {
            draft: target_draft,
            disp,
            tpc: lerp(r0.tpc, r1.tpc, f),
            mtc: lerp(r0.mtc, r1.mtc, f),
            lcf: lerp(r0.lcf, r1.lcf, f),
            clamped: false,
        })
    }

    pub fn lookup_draft_by_disp(&self, target_disp_table: f64) -> Option<DraftByDispLookup> {
        if !target_disp_table.is_finite() {
            return None;
        }
        let rows: Vec<(f64, f64)> = self
            .rows
            .iter()
            .filter_map(|r| {
                r.disp
                    .filter(|d| d.is_finite() && *d > 0.0)
                    .map(|d| (r.draft, d))
            })
            .collect();
        if rows.is_empty() {
            return None;
        }
        if rows.len() == 1 || target_disp_table <= rows[0].1 {
            return Some(DraftByDispLookup {
                draft: rows[0].0,
                clamped: target_disp_table < rows[0].1,
            });
        }
        let last = *rows.last().unwrap();
        if target_disp_table >= last.1 {
            return Some(DraftByDispLookup {
                draft: last.0,
                clamped: target_disp_table > last.1,
            });
        }
        let mut lo = 0usize;
        let mut hi = rows.len() - 1;
        while lo + 1 < hi {
            let mid = (lo + hi) >> 1;
            if rows[mid].1 <= target_disp_table {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        let (d0, v0) = rows[lo];
        let (d1, v1) = rows[hi];
        let span = v1 - v0;
        let f = if span > 1e-9 {
            (target_disp_table - v0) / span
        } else {
            0.0
        };
        Some(DraftByDispLookup {
            draft: lerp(d0, d1, f),
            clamped: false,
        })
    }
}

pub fn compute_hold_deltas(
    hydro: &HydroLookup,
    lbp: f64,
    unit_w: f64,
    holds: &[HoldSpec],
    lcf_keep_ap: bool,
) -> Vec<HoldDelta> {
    let sink_m = unit_w / (hydro.tpc * 100.0);
    let lcf_mid = lcf_midship_aft_pos(hydro.lcf, lbp);
    let x_lcf_ap = (lbp / 2.0 - lcf_mid).clamp(0.1 * lbp, 0.9 * lbp);
    let r_a = x_lcf_ap / lbp;
    let r_f = 1.0 - r_a;
    let hold_lcgs_mid = resolve_hold_lcg_midship(holds, lbp, lcf_keep_ap);

    hold_lcgs_mid
        .into_iter()
        .map(|lcg_mid| {
            if !lcg_mid.is_finite() {
                return HoldDelta {
                    d_a: f64::NAN,
                    d_f: f64::NAN,
                    d_trim: f64::NAN,
                };
            }
            let arm_aft = lcg_mid - lcf_mid;
            let d_trim_m = (unit_w * arm_aft) / (hydro.mtc * 100.0);
            let d_a = sink_m + d_trim_m * r_a;
            let d_f = sink_m - d_trim_m * r_f;
            HoldDelta {
                d_a,
                d_f,
                d_trim: d_a - d_f,
            }
        })
        .collect()
}

#[derive(Debug, Clone, serde::Serialize)]
pub struct TrimLookupResult {
    pub qm_draft: f64,
    pub unit_w: f64,
    pub disp: Option<f64>,
    pub tpc: f64,
    pub mtc: f64,
    pub lcf: f64,
    pub holds: Vec<HoldDelta>,
    pub clamped: bool,
}

pub fn build_trimming_table(
    hydro_rows: &[HydroRow],
    lbp: f64,
    unit_w: f64,
    holds: &[HoldSpec],
    lcf_keep_ap: bool,
) -> Option<TrimmingTable> {
    if !(lbp.is_finite() && lbp > 0.0) {
        return None;
    }
    let unit = if unit_w.is_finite() && unit_w > 0.0 {
        unit_w
    } else {
        100.0
    };
    let table = HydroTable::from_rows(hydro_rows)?;
    let min_d = table.min_draft;
    let max_d = table.max_draft;

    let mut step_drafts: Vec<f64> = Vec::new();
    let mut add_draft = |d: f64| {
        if !step_drafts.iter().any(|&x| (x - d).abs() < 1e-4) {
            step_drafts.push(d);
        }
    };
    add_draft(min_d);
    let first_whole = (min_d - 1e-6).ceil() as i32;
    let last_whole = (max_d + 1e-6).floor() as i32;
    for d_i in first_whole..=last_whole {
        let d = d_i as f64;
        if d >= min_d - 1e-6 && d <= max_d + 1e-6 {
            add_draft(d);
        }
    }
    add_draft(max_d);
    step_drafts.sort_by(|a, b| a.total_cmp(b));

    let rows: Vec<TrimmingTableRow> = step_drafts
        .into_iter()
        .filter_map(|d| {
            let h = table.lookup(d)?;
            let hd = compute_hold_deltas(&h, lbp, unit, holds, lcf_keep_ap);
            Some(TrimmingTableRow {
                draft: d,
                disp: h.disp,
                tpc: h.tpc,
                mtc: h.mtc,
                lcf: h.lcf,
                holds: hd,
            })
        })
        .collect();

    if rows.is_empty() {
        return None;
    }
    Some(TrimmingTable {
        lbp,
        unit_w: unit,
        min_draft: rows.first().unwrap().draft,
        max_draft: rows.last().unwrap().draft,
        rows,
    })
}

pub fn lookup_trim_table(
    table: &HydroTable,
    lbp: f64,
    unit_w: f64,
    holds: &[HoldSpec],
    lcf_keep_ap: bool,
    target_draft: f64,
) -> Option<TrimLookupResult> {
    if !(lbp.is_finite() && lbp > 0.0) || !target_draft.is_finite() {
        return None;
    }
    let unit = if unit_w.is_finite() && unit_w > 0.0 {
        unit_w
    } else {
        100.0
    };
    let h = table.lookup(target_draft)?;
    let hd = compute_hold_deltas(&h, lbp, unit, holds, lcf_keep_ap);
    Some(TrimLookupResult {
        qm_draft: target_draft,
        unit_w: unit,
        disp: h.disp,
        tpc: h.tpc,
        mtc: h.mtc,
        lcf: h.lcf,
        holds: hd,
        clamped: h.clamped,
    })
}
