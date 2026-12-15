use crate::hydro::HydroTable;
use crate::types::{
    DwaMode, LegConsumptionRates, LoadableConstraint, LoadableHoldRow, LoadablePortInput,
    LoadablePortResult, LoadableRequest, LoadableResult, MarginMode, PortRole, ReqStartRob,
    RobSnapshot, SfMode, SfUnit, VesselParticulars, FT3_LT_TO_M3_MT,
};

pub fn convert_sf_to_m3_mt(val: f64, unit: SfUnit) -> Option<f64> {
    if !(val.is_finite() && val > 0.0) {
        return None;
    }
    Some(match unit {
        SfUnit::Ft3Lt => val * FT3_LT_TO_M3_MT,
        SfUnit::Dens => 1.0 / val,
        SfUnit::M3Mt => val,
    })
}

fn get_ov(p: &LoadablePortInput, key: &str) -> Option<f64> {
    p.rob_overrides.get(key).copied().filter(|v| v.is_finite())
}

fn pos(v: f64) -> f64 {
    if v.is_finite() && v > 0.0 {
        v
    } else {
        0.0
    }
}

pub fn compute_loadable(vessel: &VesselParticulars, req: &LoadableRequest) -> LoadableResult {
    let lightship = vessel.lightship;
    let constant = if vessel.constant.is_finite() {
        vessel.constant
    } else {
        0.0
    };
    let keel = pos(vessel.keel_thickness);
    let ref_dens = if vessel.ref_dens.is_finite() && vessel.ref_dens > 0.0 {
        vessel.ref_dens
    } else {
        1.025
    };
    let max_fw_cap = vessel.max_fw_cap.filter(|v| v.is_finite() && *v > 0.0);
    let has_fw_cap = max_fw_cap.is_some();
    let reserve_days = pos(req.reserve_days);

    let mut start_rob = RobSnapshot {
        hsfo: pos(req.rob_hsfo),
        vlsfo: pos(req.rob_vlsfo),
        mgo: pos(req.rob_mgo),
        fw: pos(req.rob_fw),
        bw: pos(req.rob_bw),
        lo: pos(req.rob_lo),
        other: pos(req.rob_other),
        total: 0.0,
    };
    let start_fw_raw = start_rob.fw;
    let mut start_fw_capped = false;
    if let Some(cap) = max_fw_cap {
        if start_rob.fw > cap {
            start_rob.fw = cap;
            start_fw_capped = true;
        }
    }
    start_rob.total = start_rob.hsfo
        + start_rob.vlsfo
        + start_rob.mgo
        + start_rob.fw
        + start_rob.bw
        + start_rob.lo
        + start_rob.other;

    let ports = &req.ports;

    // 1. Multi-Port ROB & Leg Consumption Simulation
    let mut cur = start_rob.clone();
    let mut cum_delta = [0.0_f64; 4]; // hsfo, vlsfo, mgo, fw
    let mut min_delta = [0.0_f64; 4];
    let mut rob_locked = [false; 4];
    let track_min = |cum: &[f64; 4], min_d: &mut [f64; 4], locked: &[bool; 4]| {
        for i in 0..4 {
            if !locked[i] && cum[i] < min_d[i] {
                min_d[i] = cum[i];
            }
        }
    };

    let mut tot_dist_out = 0.0;
    let mut tot_dist_eca = 0.0;
    let mut tot_days_out = 0.0;
    let mut tot_days_eca = 0.0;
    let mut tot_inport_days = 0.0;
    let mut tot_hsfo = 0.0;
    let mut tot_vlsfo = 0.0;
    let mut tot_mgo = 0.0;
    let mut tot_fw_cons = 0.0;
    let mut tot_fw_made = 0.0;

    let mut solved_coeff: u8 = 0;
    let mut cargo_offset: f64 = 0.0;
    let mut max_fixed_with_solved: f64 = 0.0;

    let mut last_leg_rates = LegConsumptionRates::default();
    let mut last_leg_dist_out = 0.0;
    let mut last_leg_dist_eca = 0.0;

    let mut cur_const = constant;
    let mut cur_ls = if lightship.is_finite() { lightship } else { 0.0 };
    let mut rob_warnings = Vec::new();
    if start_fw_capped {
        if let Some(cap) = max_fw_cap {
            rob_warnings.push(format!(
                "Start Port: FW ROB ({start_fw_raw:.1} mt) exceeds Max FW Tank ({cap:.1} m3) - capped to {cap:.1} mt"
            ));
        }
    }

    struct PortMeta {
        res: LoadablePortResult,
        arr_const: f64,
        dep_const: f64,
        arr_ls: f64,
        dep_ls: f64,
        arr_coeff: u8,
        arr_offset: f64,
        dep_coeff: u8,
        dep_offset: f64,
    }

    let mut metas: Vec<PortMeta> = Vec::with_capacity(ports.len());

    for (idx, p) in ports.iter().enumerate() {
        let p_name = if p.name.trim().is_empty() {
            format!("Port {}", (b'A' + (idx % 26) as u8) as char)
        } else {
            p.name.trim().to_string()
        };
        let base_port_dens = if p.draft_enabled {
            p.dens.filter(|v| v.is_finite() && *v > 0.0).unwrap_or(ref_dens)
        } else {
            ref_dens
        };

        if idx == 0 {
            if let Some(v) = get_ov(p, "dep_const") {
                cur_const = v;
            }
            if let Some(v) = get_ov(p, "dep_ls").filter(|v| *v > 0.0) {
                cur_ls = v;
            }
            let dep_dens = get_ov(p, "dep_dens")
                .filter(|v| *v > 0.0)
                .unwrap_or(base_port_dens);
            let mut dep_rob = cur.clone();
            dep_rob.total = dep_rob.hsfo
                + dep_rob.vlsfo
                + dep_rob.mgo
                + dep_rob.fw
                + dep_rob.bw
                + dep_rob.lo
                + dep_rob.other;

            let fixed_cargo = pos(p.fixed_cargo);
            match p.role {
                PortRole::Load => solved_coeff = 1,
                PortRole::LoadFixed => cargo_offset += fixed_cargo,
                _ => {}
            }
            if solved_coeff == 1 {
                max_fixed_with_solved = max_fixed_with_solved.max(cargo_offset.max(0.0));
            }
            metas.push(PortMeta {
                res: LoadablePortResult {
                    idx: idx as u32,
                    name: p_name,
                    role: p.role,
                    is_start: true,
                    d_out: 0.0,
                    d_eca: 0.0,
                    p_days: 0.0,
                    leg_hsfo: 0.0,
                    leg_vlsfo: 0.0,
                    leg_mgo: 0.0,
                    leg_fw_cons: 0.0,
                    leg_fw_made: 0.0,
                    arr_rob: dep_rob.clone(),
                    dep_rob,
                    arr_dens: dep_dens,
                    dep_dens,
                    arr_disp: 0.0,
                    dep_disp: 0.0,
                    arr_cargo: 0.0,
                    dep_cargo: 0.0,
                    est_arr_draft: None,
                    est_dep_draft: None,
                    dwa_m: 0.0,
                    fwa_m: 0.0,
                    disp_max: None,
                    w_limit: None,
                },
                arr_const: cur_const,
                dep_const: cur_const,
                arr_ls: cur_ls,
                dep_ls: cur_ls,
                arr_coeff: 0,
                arr_offset: 0.0,
                dep_coeff: solved_coeff,
                dep_offset: cargo_offset,
            });
            continue;
        }

        let dist_out = pos(p.dist_out);
        let dist_eca = pos(p.dist_eca);
        let d_out = if dist_out > 0.0 && p.spd_out > 0.0 {
            dist_out / (24.0 * p.spd_out)
        } else {
            0.0
        };
        let d_eca = if dist_eca > 0.0 && p.spd_in > 0.0 {
            dist_eca / (24.0 * p.spd_in)
        } else {
            0.0
        };

        let pr = &p.rates;
        if dist_out > 0.0 || dist_eca > 0.0 || idx == 1 {
            last_leg_rates = pr.clone();
            last_leg_dist_out = dist_out;
            last_leg_dist_eca = dist_eca;
        }

        let leg_hsfo = d_out * pos(pr.out_hsfo) + d_eca * pos(pr.eca_hsfo);
        let leg_vlsfo = d_out * pos(pr.out_vlsfo) + d_eca * pos(pr.eca_vlsfo);
        let leg_mgo = d_out * pos(pr.out_mgo) + d_eca * pos(pr.eca_mgo);
        let leg_fw_cons = d_out * pos(pr.out_fw) + d_eca * pos(pr.eca_fw);

        let fw_before_leg = cur.fw;
        let mut fw_leg_tmp = cur.fw - d_out * pos(pr.out_fw) + d_out * pos(pr.made_out_fw);
        if let Some(cap) = max_fw_cap {
            if fw_leg_tmp > cap + 1e-9 {
                fw_leg_tmp = cap;
            }
        }
        fw_leg_tmp = fw_leg_tmp - d_eca * pos(pr.eca_fw) + d_eca * pos(pr.made_eca_fw);
        if let Some(cap) = max_fw_cap {
            if fw_leg_tmp > cap + 1e-9 {
                fw_leg_tmp = cap;
            }
        }
        let leg_fw_made = ((fw_leg_tmp - fw_before_leg) + leg_fw_cons).max(0.0);
        let leg_fw_net = leg_fw_cons - leg_fw_made;

        cur.hsfo -= leg_hsfo;
        cur.vlsfo -= leg_vlsfo;
        cur.mgo -= leg_mgo;
        cur.fw = fw_leg_tmp;

        cum_delta[0] -= leg_hsfo;
        cum_delta[1] -= leg_vlsfo;
        cum_delta[2] -= leg_mgo;
        cum_delta[3] -= leg_fw_net;
        track_min(&cum_delta, &mut min_delta, &rob_locked);

        if let Some(v) = get_ov(p, "arr_hsfo").filter(|v| *v >= 0.0) {
            cur.hsfo = v;
            rob_locked[0] = true;
        }
        if let Some(v) = get_ov(p, "arr_vlsfo").filter(|v| *v >= 0.0) {
            cur.vlsfo = v;
            rob_locked[1] = true;
        }
        if let Some(v) = get_ov(p, "arr_mgo").filter(|v| *v >= 0.0) {
            cur.mgo = v;
            rob_locked[2] = true;
        }
        if let Some(mut v) = get_ov(p, "arr_fw").filter(|v| *v >= 0.0) {
            if let Some(cap) = max_fw_cap {
                if v > cap + 1e-9 {
                    v = cap;
                }
            }
            cur.fw = v;
            rob_locked[3] = true;
        }
        if let Some(v) = p.arr_bw.filter(|v| v.is_finite() && *v >= 0.0) {
            cur.bw = v;
        }
        if let Some(v) = p.arr_lo.filter(|v| v.is_finite() && *v >= 0.0) {
            cur.lo = v;
        }
        if let Some(v) = p.arr_other.filter(|v| v.is_finite() && *v >= 0.0) {
            cur.other = v;
        }

        if let Some(v) = get_ov(p, "arr_const") {
            cur_const = v;
        }
        if let Some(v) = get_ov(p, "arr_ls").filter(|v| *v > 0.0) {
            cur_ls = v;
        }
        let arr_const = cur_const;
        let arr_ls = cur_ls;
        let arr_dens = get_ov(p, "arr_dens")
            .filter(|v| *v > 0.0)
            .unwrap_or(base_port_dens);

        let mut arr_rob = cur.clone();
        arr_rob.total = arr_rob.hsfo
            + arr_rob.vlsfo
            + arr_rob.mgo
            + arr_rob.fw
            + arr_rob.bw
            + arr_rob.lo
            + arr_rob.other;

        if arr_rob.hsfo < -0.05 {
            rob_warnings.push(format!("{p_name} (Arr): HSFO deficit ({:.1} mt)", arr_rob.hsfo));
        }
        if arr_rob.vlsfo < -0.05 {
            rob_warnings.push(format!(
                "{p_name} (Arr): VLSFO deficit ({:.1} mt)",
                arr_rob.vlsfo
            ));
        }
        if arr_rob.mgo < -0.05 {
            rob_warnings.push(format!("{p_name} (Arr): LSMGO deficit ({:.1} mt)", arr_rob.mgo));
        }
        if arr_rob.fw < -0.05 {
            rob_warnings.push(format!("{p_name} (Arr): FW deficit ({:.1} mt)", arr_rob.fw));
        }

        let arr_coeff = solved_coeff;
        let arr_offset = cargo_offset;

        // Inport stay & supplies
        let p_days = pos(p.inport_days);
        let p_hsfo = p_days * pos(pr.port_hsfo);
        let p_vlsfo = p_days * pos(pr.port_vlsfo);
        let p_mgo = p_days * pos(pr.port_mgo);
        let p_fw_cons = p_days * pos(pr.port_fw);
        let p_fw_made_raw = p_days * pos(pr.made_port_fw);

        let bunk_hsfo = pos(p.bunk_hsfo);
        let bunk_vlsfo = pos(p.bunk_vlsfo);
        let bunk_mgo = pos(p.bunk_mgo);
        let supply_fw = pos(p.supply_fw);

        let fw_before_port = cur.fw;
        let mut fw_mid = fw_before_port - p_fw_cons + p_fw_made_raw;
        if let Some(cap) = max_fw_cap {
            if fw_mid > cap + 1e-9 {
                fw_mid = cap;
            }
        }
        let p_fw_made = ((fw_mid - fw_before_port) + p_fw_cons).max(0.0);
        let p_fw_net = p_fw_cons - p_fw_made;
        let mut fw_end = fw_mid + supply_fw;
        if let Some(cap) = max_fw_cap {
            if fw_end > cap + 1e-9 {
                fw_end = cap;
            }
        }

        cur.hsfo = cur.hsfo - p_hsfo + bunk_hsfo;
        cur.vlsfo = cur.vlsfo - p_vlsfo + bunk_vlsfo;
        cur.mgo = cur.mgo - p_mgo + bunk_mgo;
        cur.fw = fw_end;

        cum_delta[0] = cum_delta[0] - p_hsfo + bunk_hsfo;
        cum_delta[1] = cum_delta[1] - p_vlsfo + bunk_vlsfo;
        cum_delta[2] = cum_delta[2] - p_mgo + bunk_mgo;
        cum_delta[3] = cum_delta[3] - p_fw_net + supply_fw;
        track_min(&cum_delta, &mut min_delta, &rob_locked);

        if let Some(v) = get_ov(p, "dep_hsfo").filter(|v| *v >= 0.0) {
            cur.hsfo = v;
            rob_locked[0] = true;
        }
        if let Some(v) = get_ov(p, "dep_vlsfo").filter(|v| *v >= 0.0) {
            cur.vlsfo = v;
            rob_locked[1] = true;
        }
        if let Some(v) = get_ov(p, "dep_mgo").filter(|v| *v >= 0.0) {
            cur.mgo = v;
            rob_locked[2] = true;
        }
        if let Some(mut v) = get_ov(p, "dep_fw").filter(|v| *v >= 0.0) {
            if let Some(cap) = max_fw_cap {
                if v > cap + 1e-9 {
                    v = cap;
                }
            }
            cur.fw = v;
            rob_locked[3] = true;
        }
        if let Some(v) = p.dep_bw.filter(|v| v.is_finite() && *v >= 0.0) {
            cur.bw = v;
        }
        if let Some(v) = p.dep_lo.filter(|v| v.is_finite() && *v >= 0.0) {
            cur.lo = v;
        }
        if let Some(v) = p.dep_other.filter(|v| v.is_finite() && *v >= 0.0) {
            cur.other = v;
        }

        if let Some(v) = get_ov(p, "dep_const") {
            cur_const = v;
        }
        if let Some(v) = get_ov(p, "dep_ls").filter(|v| *v > 0.0) {
            cur_ls = v;
        }
        let dep_const = cur_const;
        let dep_ls = cur_ls;
        let dep_dens = get_ov(p, "dep_dens")
            .filter(|v| *v > 0.0)
            .unwrap_or(arr_dens);

        let mut dep_rob = cur.clone();
        dep_rob.total = dep_rob.hsfo
            + dep_rob.vlsfo
            + dep_rob.mgo
            + dep_rob.fw
            + dep_rob.bw
            + dep_rob.lo
            + dep_rob.other;

        if dep_rob.hsfo < -0.05 {
            rob_warnings.push(format!("{p_name} (Dep): HSFO deficit ({:.1} mt)", dep_rob.hsfo));
        }
        if dep_rob.vlsfo < -0.05 {
            rob_warnings.push(format!(
                "{p_name} (Dep): VLSFO deficit ({:.1} mt)",
                dep_rob.vlsfo
            ));
        }
        if dep_rob.mgo < -0.05 {
            rob_warnings.push(format!("{p_name} (Dep): LSMGO deficit ({:.1} mt)", dep_rob.mgo));
        }
        if dep_rob.fw < -0.05 {
            rob_warnings.push(format!("{p_name} (Dep): FW deficit ({:.1} mt)", dep_rob.fw));
        }

        let fixed_cargo = pos(p.fixed_cargo);
        match p.role {
            PortRole::Load => solved_coeff = 1,
            PortRole::LoadFixed => cargo_offset += fixed_cargo,
            PortRole::Disch => {
                if fixed_cargo > 0.0 {
                    cargo_offset = if solved_coeff == 1 {
                        cargo_offset - fixed_cargo
                    } else {
                        (cargo_offset - fixed_cargo).max(0.0)
                    };
                } else {
                    solved_coeff = 0;
                    cargo_offset = 0.0;
                }
            }
            PortRole::Pass => {}
        }
        if solved_coeff == 1 {
            max_fixed_with_solved = max_fixed_with_solved.max(cargo_offset.max(0.0));
        }
        let dep_coeff = solved_coeff;
        let dep_offset = cargo_offset;

        tot_dist_out += dist_out;
        tot_dist_eca += dist_eca;
        tot_days_out += d_out;
        tot_days_eca += d_eca;
        tot_inport_days += p_days;
        tot_hsfo += leg_hsfo + p_hsfo;
        tot_vlsfo += leg_vlsfo + p_vlsfo;
        tot_mgo += leg_mgo + p_mgo;
        tot_fw_cons += leg_fw_cons + p_fw_cons;
        tot_fw_made += leg_fw_made + p_fw_made;

        metas.push(PortMeta {
            res: LoadablePortResult {
                idx: idx as u32,
                name: p_name,
                role: p.role,
                is_start: false,
                d_out,
                d_eca,
                p_days,
                leg_hsfo,
                leg_vlsfo,
                leg_mgo,
                leg_fw_cons,
                leg_fw_made,
                arr_rob,
                dep_rob,
                arr_dens,
                dep_dens,
                arr_disp: 0.0,
                dep_disp: 0.0,
                arr_cargo: 0.0,
                dep_cargo: 0.0,
                est_arr_draft: None,
                est_dep_draft: None,
                dwa_m: 0.0,
                fwa_m: 0.0,
                disp_max: None,
                w_limit: None,
            },
            arr_const,
            dep_const,
            arr_ls,
            dep_ls,
            arr_coeff,
            arr_offset,
            dep_coeff,
            dep_offset,
        });
    }

    let sea_days = tot_days_out + tot_days_eca;
    let total_days = sea_days + tot_inport_days;
    let tot_fw_net = tot_fw_cons - tot_fw_made;

    let use_eca_res =
        (last_leg_dist_out <= 0.0 && last_leg_dist_eca > 0.0) || (tot_dist_out <= 0.0 && tot_dist_eca > 0.0);
    let r_res_hsfo = pos(if use_eca_res {
        last_leg_rates.eca_hsfo
    } else {
        last_leg_rates.out_hsfo
    });
    let r_res_vlsfo = pos(if use_eca_res {
        last_leg_rates.eca_vlsfo
    } else {
        last_leg_rates.out_vlsfo
    });
    let r_res_mgo = pos(if use_eca_res {
        last_leg_rates.eca_mgo
    } else {
        last_leg_rates.out_mgo
    });
    let r_res_fw = pos(if use_eca_res {
        last_leg_rates.eca_fw
    } else {
        last_leg_rates.out_fw
    });
    let m_res_fw = pos(if use_eca_res {
        last_leg_rates.made_eca_fw
    } else {
        last_leg_rates.made_out_fw
    });
    let fw_reserve = reserve_days * (r_res_fw - m_res_fw).max(0.0);

    // Exact minimum Start FW respecting Max FW Tank Capacity
    let sim_min_fw = |s_fw: f64| -> f64 {
        let mut fw = match max_fw_cap {
            Some(cap) => s_fw.min(cap),
            None => s_fw,
        };
        let mut min_fw = fw;
        for p in ports.iter().skip(1) {
            let d_o = pos(p.dist_out);
            let d_e = pos(p.dist_eca);
            let day_o = if d_o > 0.0 && p.spd_out > 0.0 {
                d_o / (24.0 * p.spd_out)
            } else {
                0.0
            };
            let day_e = if d_e > 0.0 && p.spd_in > 0.0 {
                d_e / (24.0 * p.spd_in)
            } else {
                0.0
            };
            fw = fw - day_o * pos(p.rates.out_fw) + day_o * pos(p.rates.made_out_fw);
            if let Some(cap) = max_fw_cap {
                fw = fw.min(cap);
            }
            fw = fw - day_e * pos(p.rates.eca_fw) + day_e * pos(p.rates.made_eca_fw);
            if let Some(cap) = max_fw_cap {
                fw = fw.min(cap);
            }
            min_fw = min_fw.min(fw);
            if get_ov(p, "arr_fw").filter(|v| *v >= 0.0).is_some() {
                break;
            }
            let p_d = pos(p.inport_days);
            fw = fw - p_d * pos(p.rates.port_fw) + p_d * pos(p.rates.made_port_fw);
            if let Some(cap) = max_fw_cap {
                fw = fw.min(cap);
            }
            fw += pos(p.supply_fw);
            if let Some(cap) = max_fw_cap {
                fw = fw.min(cap);
            }
            min_fw = min_fw.min(fw);
            if get_ov(p, "dep_fw").filter(|v| *v >= 0.0).is_some() {
                break;
            }
        }
        min_fw
    };

    let req_fw = if let Some(cap) = max_fw_cap {
        if sim_min_fw(0.0) >= fw_reserve {
            0.0
        } else if sim_min_fw(cap) < fw_reserve {
            cap
        } else {
            let mut lo = 0.0;
            let mut hi = cap;
            for _ in 0..28 {
                let mid = 0.5 * (lo + hi);
                if sim_min_fw(mid) >= fw_reserve {
                    hi = mid;
                } else {
                    lo = mid;
                }
            }
            hi
        }
    } else {
        (-min_delta[3]).max(0.0) + fw_reserve
    };

    let req_start_rob = ReqStartRob {
        hsfo: (-min_delta[0]).max(0.0) + reserve_days * r_res_hsfo,
        vlsfo: (-min_delta[1]).max(0.0) + reserve_days * r_res_vlsfo,
        mgo: (-min_delta[2]).max(0.0) + reserve_days * r_res_mgo,
        fw: req_fw,
    };

    // Cubic capacity per hold
    let bs_pct = req.broken_stow_pct.clamp(0.0, 50.0);
    let bs_factor = 1.0 - bs_pct / 100.0;
    let mut total_cap_m3 = 0.0;
    let mut w_cubic = 0.0;
    let mut enabled_hold_count = 0usize;

    let mut hold_rows: Vec<LoadableHoldRow> = vessel
        .holds
        .iter()
        .enumerate()
        .map(|(idx, h)| {
            let enabled = req.hold_enabled.get(idx).copied().unwrap_or(true);
            let raw_sf = match req.sf_mode {
                SfMode::Common => req.common_sf,
                SfMode::PerHold => req.hold_sf.get(idx).copied().unwrap_or(req.common_sf),
            };
            let sf_m3 = convert_sf_to_m3_mt(raw_sf, req.sf_unit);
            let max_mt = match sf_m3 {
                Some(sf) if enabled && h.cap_m3 > 0.0 => (h.cap_m3 * bs_factor) / sf,
                _ => 0.0,
            };
            if enabled {
                enabled_hold_count += 1;
                if h.cap_m3 > 0.0 {
                    total_cap_m3 += h.cap_m3;
                }
                w_cubic += max_mt;
            }
            LoadableHoldRow {
                idx: idx as u32,
                name: h.name.clone(),
                enabled,
                cap_m3: h.cap_m3,
                raw_sf,
                sf_m3_mt: sf_m3,
                max_mt,
                share_mt: 0.0,
            }
        })
        .collect();

    let make_err = |msg: String, missing_fw: bool, metas_in: Vec<PortMeta>| LoadableResult {
        valid: false,
        error: Some(msg),
        missing_fw_cap: missing_fw,
        sea_days,
        inport_days: tot_inport_days,
        total_days,
        tot_dist_out,
        tot_dist_eca,
        tot_hsfo,
        tot_vlsfo,
        tot_mgo,
        tot_fw_cons,
        tot_fw_made,
        tot_fw_net,
        start_rob: start_rob.clone(),
        req_start_rob: req_start_rob.clone(),
        rob_warnings: rob_warnings.clone(),
        rob_override_warnings: Vec::new(),
        port_results: metas_in.into_iter().map(|m| m.res).collect(),
        hold_rows: hold_rows.clone(),
        total_cap_m3,
        w_cubic,
        constraints: Vec::new(),
        governing: None,
        margin_mt: 0.0,
        w_loadable: 0.0,
        total_fixed_loaded: max_fixed_with_solved,
        total_voy_cargo: 0.0,
        cubic_fill_pct: None,
        any_clamped: false,
        est_dep_draft: None,
        est_arr_draft: None,
    };

    if !has_fw_cap {
        return make_err(
            "Enter Max FW Tank Capacity (> 0 m3 / mt) in Edit Vessel before calculating Loadable."
                .to_string(),
            true,
            metas,
        );
    }
    let Some(fh) = HydroTable::from_rows(&vessel.hydrostatics) else {
        return make_err(
            "Import or enter valid Hydrostatic Table with Displacement in Edit Vessel.".to_string(),
            false,
            metas,
        );
    };
    if fh.rows.len() < 2 || !fh.rows.iter().any(|r| r.disp.map(|d| d > 0.0).unwrap_or(false)) {
        return make_err(
            "Import or enter valid Hydrostatic Table with Displacement in Edit Vessel.".to_string(),
            false,
            metas,
        );
    }
    if !(lightship.is_finite() && lightship > 0.0) {
        return make_err(
            "Enter valid Lightship Displacement (> 0 mt) in Edit Vessel.".to_string(),
            false,
            metas,
        );
    }
    if !ports.iter().any(|p| p.role == PortRole::Load) {
        return make_err(
            "Set at least one port role to 'Load (Max)' to solve loadable cargo.".to_string(),
            false,
            metas,
        );
    }

    // 2. Evaluate Draft / Loadline Constraints
    let mut constraints: Vec<LoadableConstraint> = Vec::new();
    let vessel_fwa_m = vessel
        .fwa_mm
        .filter(|v| v.is_finite() && *v > 0.0)
        .map(|v| v / 1000.0);

    for (idx, meta) in metas.iter_mut().enumerate() {
        let p = &ports[idx];
        if !p.draft_enabled {
            continue;
        }
        let max_d = p.max_draft.unwrap_or(0.0);
        let sag = if p.sag.is_finite() { p.sag } else { 0.0 };
        if !(max_d.is_finite() && max_d > 0.0) {
            return make_err(
                format!("Enter a valid Max Draft (> 0 m) for {}.", meta.res.name),
                false,
                metas,
            );
        }
        let eff_d = max_d - keel - sag;
        if !eff_d.is_finite() || eff_d <= 0.0 {
            return make_err(
                format!(
                    "Effective draft (Draft - Keel - Sag) must be > 0 for {}.",
                    meta.res.name
                ),
                false,
                metas,
            );
        }

        let (check_coeff, check_offset, rob_used, is_dep) = match p.role {
            PortRole::Load | PortRole::LoadFixed => {
                (meta.dep_coeff, meta.dep_offset, meta.res.dep_rob.total, true)
            }
            PortRole::Disch => (meta.arr_coeff, meta.arr_offset, meta.res.arr_rob.total, false),
            PortRole::Pass => {
                if meta.res.dep_rob.total >= meta.res.arr_rob.total {
                    (meta.arr_coeff, meta.arr_offset, meta.res.dep_rob.total, true)
                } else {
                    (meta.arr_coeff, meta.arr_offset, meta.res.arr_rob.total, false)
                }
            }
        };

        let stage_tag = if is_dep { "Dep" } else { "Arr" };
        let dens = if is_dep {
            meta.res.dep_dens
        } else {
            meta.res.arr_dens
        };
        let stage_ls = if is_dep { meta.dep_ls } else { meta.arr_ls };
        let stage_const = if is_dep {
            meta.dep_const
        } else {
            meta.arr_const
        };

        let Some(h) = fh.lookup(eff_d) else {
            return make_err(
                format!(
                    "Hydrostatic lookup failed at {eff_d:.2} m for {}.",
                    meta.res.name
                ),
                false,
                metas,
            );
        };
        let Some(h_disp) = h.disp.filter(|d| d.is_finite() && *d > 0.0) else {
            return make_err(
                format!(
                    "Hydrostatic table lacks valid Displacement (> 0) at {eff_d:.2} m for {}.",
                    meta.res.name
                ),
                false,
                metas,
            );
        };

        let (disp_max, dwa_m, fwa_m) = if p.dwa_mode == DwaMode::SeaLl {
            let fwa = vessel_fwa_m.unwrap_or_else(|| {
                if h.tpc > 0.0 {
                    h_disp / (4000.0 * h.tpc)
                } else {
                    0.0
                }
            });
            let dwa = if fwa > 0.0 && dens < ref_dens && ref_dens > 1.0 {
                fwa * ((ref_dens - dens) / (ref_dens - 1.0))
            } else {
                0.0
            };
            (h_disp, dwa, fwa)
        } else {
            (h_disp * (dens / ref_dens), 0.0, 0.0)
        };

        meta.res.disp_max = Some(disp_max);
        meta.res.dwa_m = dwa_m;
        meta.res.fwa_m = fwa_m;

        if check_coeff == 1 {
            let w_lim = (disp_max - stage_ls - stage_const - rob_used) - check_offset;
            meta.res.w_limit = Some(w_lim);
            let mode_tag = if p.dwa_mode == DwaMode::SeaLl {
                format!("Sea LL {max_d:.2}m")
            } else {
                format!("{stage_tag} {max_d:.2}m")
            };
            let detail = if p.dwa_mode == DwaMode::SeaLl {
                format!(
                    "Disp {disp_max:.1} mt @ {ref_dens:.3} • DWA +{:.0}mm -> Max Sail {:.2}m • {stage_tag} ROB {rob_used:.1} mt",
                    dwa_m * 1000.0,
                    max_d + dwa_m
                )
            } else {
                format!(
                    "Disp {disp_max:.1} mt @ {dens:.4} • {stage_tag} ROB {rob_used:.1} mt"
                )
            };
            constraints.push(LoadableConstraint {
                id: format!("port_{idx}"),
                label: format!("{} ({mode_tag})", meta.res.name),
                max_cargo_mt: w_lim,
                detail,
                clamped: h.clamped,
                is_rob_override: false,
            });
        }
    }

    let total_fixed_loaded = max_fixed_with_solved;
    if req.cubic_enabled {
        if enabled_hold_count == 0 {
            return make_err(
                "Enable at least 1 cargo hold in Cubic Capacity (or disable Cubic check)."
                    .to_string(),
                false,
                metas,
            );
        }
        if !w_cubic.is_finite() || w_cubic <= 0.0 {
            return make_err(
                "Enter valid Hold Capacity (m3) in Edit Vessel and Stowage Factor (> 0) for enabled holds."
                    .to_string(),
                false,
                metas,
            );
        }
        let avg_sf = if total_cap_m3 > 0.0 {
            (total_cap_m3 * bs_factor) / w_cubic
        } else {
            0.0
        };
        let w_cubic_for_solved = w_cubic - total_fixed_loaded;
        constraints.push(LoadableConstraint {
            id: "cubic".to_string(),
            label: format!(
                "Hold Cubic Capacity ({enabled_hold_count}/{} holds)",
                vessel.holds.len()
            ),
            max_cargo_mt: w_cubic_for_solved,
            detail: format!("Total {total_cap_m3:.0} m3 • Eff. SF {avg_sf:.3} m3/mt"),
            clamped: false,
            is_rob_override: false,
        });
    }

    // 2b. ROB Table Reverse-Calculation Overrides
    let mut rob_target_overrides = Vec::new();
    for (idx, meta) in metas.iter().enumerate() {
        let p = &ports[idx];
        let sag = if p.draft_enabled && p.sag.is_finite() {
            p.sag
        } else {
            0.0
        };
        let stages: &[&str] = if idx == 0 { &["dep"] } else { &["arr", "dep"] };
        for &st in stages {
            let is_dep = st == "dep";
            let coeff = if is_dep {
                meta.dep_coeff
            } else {
                meta.arr_coeff
            };
            if coeff != 1 {
                continue;
            }
            let offset = if is_dep {
                meta.dep_offset
            } else {
                meta.arr_offset
            };
            let rob_tot = if is_dep {
                meta.res.dep_rob.total
            } else {
                meta.res.arr_rob.total
            };
            let st_ls = if is_dep { meta.dep_ls } else { meta.arr_ls };
            let st_const = if is_dep {
                meta.dep_const
            } else {
                meta.arr_const
            };
            let st_dens = if is_dep {
                meta.res.dep_dens
            } else {
                meta.res.arr_dens
            };
            let st_lbl = if is_dep { "Dep" } else { "Arr" };

            if let Some(disp_val) = get_ov(p, &format!("{st}_disp")).filter(|v| *v > 0.0) {
                let w_back = (disp_val - st_ls - st_const - rob_tot) - offset;
                rob_target_overrides.push(LoadableConstraint {
                    id: format!("robov_disp_{idx}_{st}"),
                    label: format!("{} {st_lbl} Disp Edit ({disp_val:.1} mt)", meta.res.name),
                    max_cargo_mt: w_back,
                    detail: format!("Back-calc from Disp {disp_val:.1} mt"),
                    clamped: false,
                    is_rob_override: true,
                });
            } else if let Some(draft_val) = get_ov(p, &format!("{st}_draft")).filter(|v| *v > 0.0) {
                let eff_d = draft_val - keel - sag;
                if eff_d > 0.0 {
                    if let Some(h) = fh.lookup(eff_d) {
                        if let Some(hd) = h.disp.filter(|d| *d > 0.0) {
                            let disp_from_d = hd * (st_dens / ref_dens);
                            let w_back = (disp_from_d - st_ls - st_const - rob_tot) - offset;
                            rob_target_overrides.push(LoadableConstraint {
                                id: format!("robov_draft_{idx}_{st}"),
                                label: format!(
                                    "{} {st_lbl} Draft Edit ({draft_val:.2} m)",
                                    meta.res.name
                                ),
                                max_cargo_mt: w_back,
                                detail: format!("Back-calc from Draft {draft_val:.2}m -> Disp {disp_from_d:.1} mt"),
                                clamped: h.clamped,
                                is_rob_override: true,
                            });
                        }
                    }
                }
            } else if let Some(cargo_val) = get_ov(p, &format!("{st}_cargo")).filter(|v| *v >= 0.0) {
                let w_back = cargo_val - offset;
                rob_target_overrides.push(LoadableConstraint {
                    id: format!("robov_cargo_{idx}_{st}"),
                    label: format!("{} {st_lbl} Cargo Edit ({cargo_val:.1} mt)", meta.res.name),
                    max_cargo_mt: w_back,
                    detail: format!("Direct Cargo edit ({cargo_val:.1} mt)"),
                    clamped: false,
                    is_rob_override: true,
                });
            }
        }
    }

    if constraints.is_empty() && rob_target_overrides.is_empty() {
        return make_err(
            "Enable at least one Port Draft Limit or Hold Cubic Capacity.".to_string(),
            false,
            metas,
        );
    }

    // 3. Governing constraint & Safety Margin
    let governing = if !rob_target_overrides.is_empty() {
        let g = rob_target_overrides
            .iter()
            .min_by(|a, b| a.max_cargo_mt.total_cmp(&b.max_cargo_mt))
            .unwrap()
            .clone();
        let mut all = rob_target_overrides.clone();
        all.extend(constraints);
        constraints = all;
        g
    } else {
        constraints
            .iter()
            .min_by(|a, b| a.max_cargo_mt.total_cmp(&b.max_cargo_mt))
            .unwrap()
            .clone()
    };

    let margin_raw = pos(req.margin_val);
    let margin_mt = match req.margin_mode {
        MarginMode::Pct => governing.max_cargo_mt.max(0.0) * margin_raw / 100.0,
        MarginMode::Mt => margin_raw,
    };
    let w_loadable = (governing.max_cargo_mt - margin_mt).max(0.0);
    let total_voy_cargo = w_loadable + total_fixed_loaded;

    let mut rob_override_warnings = Vec::new();
    if !rob_target_overrides.is_empty() {
        for c in &constraints {
            if !c.is_rob_override && w_loadable > c.max_cargo_mt + 0.5 {
                rob_override_warnings.push(format!(
                    "Back-calculated Loadable ({w_loadable:.1} mt) exceeds {} ({:.1} mt).",
                    c.label, c.max_cargo_mt
                ));
            }
        }
    }

    // 4. Per-Hold Proportional Share
    let cubic_fill_pct = if req.cubic_enabled && w_cubic > 0.0 {
        Some((total_voy_cargo / w_cubic) * 100.0)
    } else {
        None
    };
    if w_cubic > 0.0 {
        let ratio = (total_voy_cargo / w_cubic).min(1.0);
        for hr in &mut hold_rows {
            hr.share_mt = if hr.enabled { hr.max_mt * ratio } else { 0.0 };
        }
    }

    // 5. Estimated Arrival / Departure Drafts at Every Port
    let mut any_clamped = constraints.iter().any(|c| c.clamped);
    for (idx, meta) in metas.iter_mut().enumerate() {
        let p = &ports[idx];
        let sag = if p.draft_enabled && p.sag.is_finite() {
            p.sag
        } else {
            0.0
        };
        meta.res.arr_cargo = ((meta.arr_coeff as f64) * w_loadable + meta.arr_offset).max(0.0);
        meta.res.dep_cargo = ((meta.dep_coeff as f64) * w_loadable + meta.dep_offset).max(0.0);

        let mut arr_disp =
            meta.arr_ls + meta.arr_const + meta.res.arr_rob.total + meta.res.arr_cargo;
        if meta.arr_coeff == 0 && idx > 0 {
            if let Some(d) = get_ov(p, "arr_disp").filter(|v| *v > 0.0) {
                arr_disp = d;
            } else if let Some(dr) = get_ov(p, "arr_draft").filter(|v| *v > 0.0) {
                let eff = dr - keel - sag;
                if eff > 0.0 {
                    if let Some(h) = fh.lookup(eff) {
                        if let Some(hd) = h.disp.filter(|v| *v > 0.0) {
                            arr_disp = hd * (meta.res.arr_dens / ref_dens);
                        }
                    }
                }
            }
        }

        let mut dep_disp =
            meta.dep_ls + meta.dep_const + meta.res.dep_rob.total + meta.res.dep_cargo;
        if meta.dep_coeff == 0 {
            if let Some(d) = get_ov(p, "dep_disp").filter(|v| *v > 0.0) {
                dep_disp = d;
            } else if let Some(dr) = get_ov(p, "dep_draft").filter(|v| *v > 0.0) {
                let eff = dr - keel - sag;
                if eff > 0.0 {
                    if let Some(h) = fh.lookup(eff) {
                        if let Some(hd) = h.disp.filter(|v| *v > 0.0) {
                            dep_disp = hd * (meta.res.dep_dens / ref_dens);
                        }
                    }
                }
            }
        }

        meta.res.arr_disp = arr_disp;
        meta.res.dep_disp = dep_disp;
        let a_lu = fh.lookup_draft_by_disp(arr_disp * (ref_dens / meta.res.arr_dens));
        let d_lu = fh.lookup_draft_by_disp(dep_disp * (ref_dens / meta.res.dep_dens));
        meta.res.est_arr_draft = a_lu.as_ref().map(|x| x.draft + keel + sag);
        meta.res.est_dep_draft = d_lu.as_ref().map(|x| x.draft + keel + sag);
        if a_lu.map(|x| x.clamped).unwrap_or(false) || d_lu.map(|x| x.clamped).unwrap_or(false) {
            any_clamped = true;
        }
    }

    let port_results: Vec<LoadablePortResult> = metas.into_iter().map(|m| m.res).collect();
    let est_dep_draft = port_results
        .iter()
        .find(|pr| pr.role == PortRole::Load)
        .or_else(|| port_results.first())
        .and_then(|pr| pr.est_dep_draft);
    let est_arr_draft = port_results
        .iter()
        .rev()
        .find(|pr| pr.role == PortRole::Disch)
        .or_else(|| port_results.last())
        .and_then(|pr| pr.est_arr_draft);

    LoadableResult {
        valid: true,
        error: None,
        missing_fw_cap: false,
        sea_days,
        inport_days: tot_inport_days,
        total_days,
        tot_dist_out,
        tot_dist_eca,
        tot_hsfo,
        tot_vlsfo,
        tot_mgo,
        tot_fw_cons,
        tot_fw_made,
        tot_fw_net,
        start_rob,
        req_start_rob,
        rob_warnings,
        rob_override_warnings,
        port_results,
        hold_rows,
        total_cap_m3,
        w_cubic,
        constraints,
        governing: Some(governing),
        margin_mt,
        w_loadable,
        total_fixed_loaded,
        total_voy_cargo,
        cubic_fill_pct,
        any_clamped,
        est_dep_draft,
        est_arr_draft,
    }
}
