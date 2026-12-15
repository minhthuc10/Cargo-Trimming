use crate::types::{
    clamp_hold_count, Deductibles, DraftMarksConfig, DwaMode, HoldSpec, HydroMode, HydroRow,
    LcfInputType, LegConsumptionRates, LoadablePortInput, LoadableRequest, ManualHydroInput,
    MarginMode, MarkSet, PortRole, SfMode, SfUnit, SurveyStageInput, VesselParticulars,
};
use serde::{Deserialize, Serialize};
use std::collections::HashMap;

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct VesselPresetBundle {
    pub vessel: VesselParticulars,
    pub surveys: [SurveyStageInput; 3],
    pub default_sel2: Vec<u32>,
    pub default_sel3: Vec<u32>,
    pub loadable: LoadableRequest,
}

pub fn build_generated_holds(hold_count: usize, lbp: f64, default_cap: f64) -> Vec<HoldSpec> {
    let n = clamp_hold_count(hold_count);
    let eff_lbp = if lbp.is_finite() && lbp > 30.0 {
        lbp
    } else {
        220.0
    };
    let span = eff_lbp * 0.68;
    let step = if n > 1 { span / ((n - 1) as f64) } else { 0.0 };
    let start_lcg = -span / 2.0;
    (0..n)
        .map(|i| {
            let lcg_val = if n == 1 {
                0.0
            } else {
                ((start_lcg + (i as f64) * step) * 10.0).round() / 10.0
            };
            HoldSpec {
                id: (i + 1) as u32,
                name: format!("CH{}", i + 1),
                lcg: lcg_val,
                cap_m3: default_cap,
            }
        })
        .collect()
}

pub fn default_loadable_request(hold_count: usize) -> LoadableRequest {
    let n = clamp_hold_count(hold_count);
    let default_rates = LegConsumptionRates {
        out_hsfo: 24.0,
        out_vlsfo: 0.0,
        out_mgo: 0.5,
        out_fw: 10.0,
        made_out_fw: 12.0,
        eca_hsfo: 0.0,
        eca_vlsfo: 0.0,
        eca_mgo: 22.0,
        eca_fw: 10.0,
        made_eca_fw: 12.0,
        port_hsfo: 2.5,
        port_vlsfo: 0.0,
        port_mgo: 1.5,
        port_fw: 10.0,
        made_port_fw: 0.0,
    };

    LoadableRequest {
        reserve_days: 5.0,
        rob_hsfo: 650.0,
        rob_vlsfo: 0.0,
        rob_mgo: 120.0,
        rob_fw: 180.0,
        rob_bw: 200.0,
        rob_lo: 30.0,
        rob_other: 40.0,
        ports: vec![
            LoadablePortInput {
                name: "Port A (Current)".to_string(),
                role: PortRole::Pass,
                ..Default::default()
            },
            LoadablePortInput {
                name: "Port B (POL)".to_string(),
                role: PortRole::Load,
                dist_out: 450.0,
                dist_eca: 50.0,
                spd_out: 13.0,
                spd_in: 12.0,
                rates: default_rates.clone(),
                inport_days: 3.0,
                draft_enabled: true,
                max_draft: Some(14.45),
                dens: Some(1.023),
                dwa_mode: DwaMode::SeaLl,
                sag: 0.0,
                ..Default::default()
            },
            LoadablePortInput {
                name: "Port C (POD)".to_string(),
                role: PortRole::Disch,
                dist_out: 2800.0,
                dist_eca: 120.0,
                spd_out: 12.5,
                spd_in: 11.5,
                rates: default_rates,
                inport_days: 4.0,
                draft_enabled: true,
                max_draft: Some(14.20),
                dens: Some(1.018),
                dwa_mode: DwaMode::Berth,
                sag: 0.0,
                ..Default::default()
            },
        ],
        cubic_enabled: true,
        sf_mode: SfMode::Common,
        sf_unit: SfUnit::M3Mt,
        common_sf: 1.25,
        hold_sf: vec![1.25; n],
        hold_enabled: vec![true; n],
        broken_stow_pct: 0.0,
        margin_mode: MarginMode::Mt,
        margin_val: 0.0,
    }
}

fn hr(draft: f64, disp: f64, tpc: f64, mtc: f64, lcf: f64) -> HydroRow {
    HydroRow {
        draft,
        disp: Some(disp),
        tpc,
        mtc,
        lcf,
    }
}

pub fn vessel_preset(hold_count: usize) -> VesselPresetBundle {
    let n = clamp_hold_count(hold_count);
    let base_key = if n <= 5 {
        5
    } else if n <= 7 {
        7
    } else {
        9
    };

    let (mut vessel, surveys) = match base_key {
        5 => (
            VesselParticulars {
                name: "MV Supramax Spirit".to_string(),
                imo: "9684312".to_string(),
                flag: "Panama".to_string(),
                pol: "Port Hedland".to_string(),
                pod: "Qingdao".to_string(),
                cargo_desc: "Steam Coal".to_string(),
                lbp: 185.0,
                ref_dens: 1.025,
                lightship: 10400.0,
                constant: 150.0,
                keel_thickness: 0.0,
                target_cargo: Some(54000.0),
                ll_summer: Some(12.85),
                ll_tropical: Some(13.12),
                ll_winter: Some(12.58),
                fwa_mm: Some(285.0),
                max_fw_cap: Some(300.0),
                table_unit_mt: 100.0,
                lcf_keep_ap: false,
                marks: DraftMarksConfig {
                    aft_a: Some(-4.2),
                    mid_a: Some(0.0),
                    fwd_a: Some(2.1),
                    aft_b: Some(-6.0),
                    mid_b: Some(0.0),
                    fwd_b: Some(3.4),
                    lbm_a: None,
                    lbm_b: None,
                },
                holds: vec![
                    HoldSpec { id: 1, name: "CH1".into(), lcg: -62.0, cap_m3: 12800.0 },
                    HoldSpec { id: 2, name: "CH2".into(), lcg: -31.0, cap_m3: 15200.0 },
                    HoldSpec { id: 3, name: "CH3".into(), lcg: 0.0, cap_m3: 15200.0 },
                    HoldSpec { id: 4, name: "CH4".into(), lcg: 31.0, cap_m3: 15200.0 },
                    HoldSpec { id: 5, name: "CH5".into(), lcg: 62.0, cap_m3: 13400.0 },
                ],
                hydrostatics: vec![
                    hr(5.0, 23800.0, 51.2, 610.0, -2.1),
                    hr(6.0, 29010.0, 52.8, 645.0, -1.3),
                    hr(7.0, 34360.0, 54.2, 678.0, -0.5),
                    hr(8.0, 39840.0, 55.4, 708.0, 0.2),
                    hr(9.0, 45430.0, 56.4, 736.0, 0.9),
                    hr(10.0, 51120.0, 57.3, 762.0, 1.6),
                    hr(11.0, 56895.0, 58.1, 786.0, 2.2),
                    hr(12.0, 62745.0, 58.9, 810.0, 2.8),
                    hr(13.0, 68670.0, 59.6, 834.0, 3.4),
                    hr(13.5, 71660.0, 60.0, 846.0, 3.7),
                ],
            },
            [
                SurveyStageInput {
                    date: "2026-11-24".into(),
                    ap: Some(6.45), as_: Some(6.49), mp: Some(5.90), ms: Some(5.94), fp: Some(5.34), fs: Some(5.38),
                    dock_dens: Some(1.022),
                    deductibles: Deductibles { bw: 17200.0, fw: 150.0, hsfo: 520.0, vlsfo: 0.0, lsmgo: 95.0, lo: 20.0, other: 35.0 },
                    ..Default::default()
                },
                SurveyStageInput {
                    date: "2026-11-25".into(),
                    ap: Some(11.55), as_: Some(11.59), mp: Some(11.24), ms: Some(11.28), fp: Some(10.88), fs: Some(10.92),
                    dock_dens: Some(1.023),
                    deductibles: Deductibles { bw: 180.0, fw: 145.0, hsfo: 512.0, vlsfo: 0.0, lsmgo: 94.0, lo: 20.0, other: 35.0 },
                    ..Default::default()
                },
                SurveyStageInput {
                    date: "2026-11-26".into(),
                    ap: Some(12.42), as_: Some(12.46), mp: Some(12.14), ms: Some(12.18), fp: Some(11.80), fs: Some(11.84),
                    dock_dens: Some(1.023),
                    deductibles: Deductibles { bw: 100.0, fw: 140.0, hsfo: 508.0, vlsfo: 0.0, lsmgo: 93.0, lo: 20.0, other: 35.0 },
                    ..Default::default()
                },
            ],
        ),
        7 => (
            VesselParticulars {
                name: "MV Panamax Star".to_string(),
                imo: "9742108".to_string(),
                flag: "Panama".to_string(),
                pol: "Port Hedland".to_string(),
                pod: "Qingdao".to_string(),
                cargo_desc: "Iron Ore Fines".to_string(),
                lbp: 220.0,
                ref_dens: 1.025,
                lightship: 12800.0,
                constant: 180.0,
                keel_thickness: 0.0,
                target_cargo: Some(72000.0),
                ll_summer: Some(14.45),
                ll_tropical: Some(14.75),
                ll_winter: Some(14.15),
                fwa_mm: Some(318.0),
                max_fw_cap: Some(350.0),
                table_unit_mt: 100.0,
                lcf_keep_ap: false,
                marks: DraftMarksConfig {
                    aft_a: Some(-5.0),
                    mid_a: Some(0.0),
                    fwd_a: Some(2.5),
                    aft_b: Some(-7.0),
                    mid_b: Some(0.0),
                    fwd_b: Some(4.0),
                    lbm_a: None,
                    lbm_b: None,
                },
                holds: vec![
                    HoldSpec { id: 1, name: "CH1".into(), lcg: -76.0, cap_m3: 11200.0 },
                    HoldSpec { id: 2, name: "CH2".into(), lcg: -50.5, cap_m3: 13400.0 },
                    HoldSpec { id: 3, name: "CH3".into(), lcg: -25.0, cap_m3: 13400.0 },
                    HoldSpec { id: 4, name: "CH4".into(), lcg: 0.5, cap_m3: 13400.0 },
                    HoldSpec { id: 5, name: "CH5".into(), lcg: 26.0, cap_m3: 13400.0 },
                    HoldSpec { id: 6, name: "CH6".into(), lcg: 51.5, cap_m3: 13400.0 },
                    HoldSpec { id: 7, name: "CH7".into(), lcg: 76.0, cap_m3: 11800.0 },
                ],
                hydrostatics: vec![
                    hr(6.0, 32500.0, 59.8, 790.0, -2.4),
                    hr(7.0, 38560.0, 61.4, 832.0, -1.5),
                    hr(8.0, 44770.0, 62.8, 870.0, -0.6),
                    hr(9.0, 51110.0, 64.0, 905.0, 0.3),
                    hr(10.0, 57565.0, 65.1, 938.0, 1.1),
                    hr(11.0, 64120.0, 66.0, 966.0, 1.9),
                    hr(12.0, 70760.0, 66.8, 992.0, 2.6),
                    hr(13.0, 77475.0, 67.5, 1018.0, 3.4),
                    hr(14.0, 84260.0, 68.2, 1044.0, 4.1),
                    hr(15.0, 91115.0, 68.9, 1070.0, 4.8),
                ],
            },
            [
                SurveyStageInput {
                    date: "2026-11-24".into(),
                    ap: Some(7.45), as_: Some(7.49), mp: Some(6.84), ms: Some(6.88), fp: Some(6.22), fs: Some(6.26),
                    dock_dens: Some(1.022),
                    deductibles: Deductibles { bw: 22500.0, fw: 180.0, hsfo: 650.0, vlsfo: 0.0, lsmgo: 120.0, lo: 25.0, other: 40.0 },
                    ..Default::default()
                },
                SurveyStageInput {
                    date: "2026-11-25".into(),
                    ap: Some(12.95), as_: Some(12.99), mp: Some(12.65), ms: Some(12.69), fp: Some(12.28), fs: Some(12.32),
                    dock_dens: Some(1.023),
                    deductibles: Deductibles { bw: 240.0, fw: 170.0, hsfo: 640.0, vlsfo: 0.0, lsmgo: 119.0, lo: 25.0, other: 40.0 },
                    ..Default::default()
                },
                SurveyStageInput {
                    date: "2026-11-26".into(),
                    ap: Some(13.68), as_: Some(13.72), mp: Some(13.42), ms: Some(13.46), fp: Some(13.08), fs: Some(13.12),
                    dock_dens: Some(1.023),
                    deductibles: Deductibles { bw: 120.0, fw: 160.0, hsfo: 635.0, vlsfo: 0.0, lsmgo: 118.0, lo: 25.0, other: 40.0 },
                    ..Default::default()
                },
            ],
        ),
        _ => (
            VesselParticulars {
                name: "MV Sakura Queen".to_string(),
                imo: "9816542".to_string(),
                flag: "Panama".to_string(),
                pol: "Port Hedland".to_string(),
                pod: "Qingdao".to_string(),
                cargo_desc: "Iron Ore Fines".to_string(),
                lbp: 285.0,
                ref_dens: 1.025,
                lightship: 24500.0,
                constant: 320.0,
                keel_thickness: 0.0,
                target_cargo: Some(178000.0),
                ll_summer: Some(18.20),
                ll_tropical: Some(18.58),
                ll_winter: Some(17.82),
                fwa_mm: Some(410.0),
                max_fw_cap: Some(450.0),
                table_unit_mt: 100.0,
                lcf_keep_ap: false,
                marks: DraftMarksConfig::default(),
                holds: vec![
                    HoldSpec { id: 1, name: "CH1".into(), lcg: -103.5, cap_m3: 19500.0 },
                    HoldSpec { id: 2, name: "CH2".into(), lcg: -77.5, cap_m3: 22500.0 },
                    HoldSpec { id: 3, name: "CH3".into(), lcg: -51.5, cap_m3: 22500.0 },
                    HoldSpec { id: 4, name: "CH4".into(), lcg: -25.5, cap_m3: 22500.0 },
                    HoldSpec { id: 5, name: "CH5".into(), lcg: 0.5, cap_m3: 22500.0 },
                    HoldSpec { id: 6, name: "CH6".into(), lcg: 26.5, cap_m3: 22500.0 },
                    HoldSpec { id: 7, name: "CH7".into(), lcg: 52.5, cap_m3: 22500.0 },
                    HoldSpec { id: 8, name: "CH8".into(), lcg: 78.5, cap_m3: 22500.0 },
                    HoldSpec { id: 9, name: "CH9".into(), lcg: 104.5, cap_m3: 21000.0 },
                ],
                hydrostatics: vec![
                    hr(5.0, 51908.5, 110.30, 1885.09, -9.42),
                    hr(6.0, 63000.54, 111.46, 1930.88, -9.32),
                    hr(7.0, 74194.27, 112.41, 1972.87, -9.03),
                    hr(8.0, 85478.01, 113.29, 2014.54, -8.51),
                    hr(9.0, 96859.12, 114.41, 2071.21, -7.54),
                    hr(10.0, 108371.27, 115.91, 2152.95, -5.99),
                    hr(11.0, 120049.36, 117.69, 2250.29, -4.12),
                    hr(12.0, 131905.03, 119.41, 2348.24, -2.27),
                    hr(13.0, 143915.20, 120.79, 2430.15, -0.75),
                    hr(14.0, 156049.17, 121.89, 2495.89, 0.44),
                    hr(15.0, 168281.91, 122.77, 2550.68, 1.42),
                    hr(16.0, 180594.56, 123.45, 2591.91, 2.15),
                    hr(17.0, 192964.00, 123.92, 2619.91, 2.65),
                    hr(18.0, 205371.72, 124.23, 2637.39, 2.96),
                    hr(19.0, 217804.86, 124.43, 2651.06, 3.20),
                    hr(19.3, 221537.91, 124.45, 2654.77, 3.26),
                ],
            },
            [
                SurveyStageInput {
                    date: "2026-11-24".into(),
                    ap: Some(8.80), as_: Some(8.84), mp: Some(7.95), ms: Some(7.99), fp: Some(7.10), fs: Some(7.14),
                    dock_dens: Some(1.024),
                    deductibles: Deductibles { bw: 58000.0, fw: 240.0, hsfo: 1250.0, vlsfo: 0.0, lsmgo: 190.0, lo: 45.0, other: 60.0 },
                    ..Default::default()
                },
                SurveyStageInput {
                    date: "2026-11-25".into(),
                    ap: Some(17.20), as_: Some(17.24), mp: Some(16.85), ms: Some(16.89), fp: Some(16.42), fs: Some(16.46),
                    dock_dens: Some(1.024),
                    deductibles: Deductibles { bw: 450.0, fw: 225.0, hsfo: 1235.0, vlsfo: 0.0, lsmgo: 188.0, lo: 45.0, other: 60.0 },
                    ..Default::default()
                },
                SurveyStageInput {
                    date: "2026-11-26".into(),
                    ap: Some(17.75), as_: Some(17.79), mp: Some(17.42), ms: Some(17.46), fp: Some(17.00), fs: Some(17.04),
                    dock_dens: Some(1.024),
                    deductibles: Deductibles { bw: 350.0, fw: 210.0, hsfo: 1220.0, vlsfo: 0.0, lsmgo: 185.0, lo: 45.0, other: 60.0 },
                    ..Default::default()
                },
            ],
        ),
    };

    if n != base_key {
        vessel.name = format!("{n}-Hold Bulk Carrier");
        let default_cap = vessel.holds.first().map(|h| h.cap_m3).unwrap_or(12500.0);
        vessel.holds = build_generated_holds(n, vessel.lbp, default_cap);
    }

    let default_sel2 = vec![0, (n - 1) as u32];
    let default_sel3 = if n >= 3 {
        vec![0, ((n - 1) / 2) as u32, (n - 1) as u32]
    } else {
        vec![0, (n - 1) as u32]
    };

    let mut loadable = default_loadable_request(n);
    if let Some(ll) = vessel.ll_summer {
        if let Some(p1) = loadable.ports.get_mut(1) {
            p1.max_draft = Some(ll);
        }
        if let Some(p2) = loadable.ports.get_mut(2) {
            p2.max_draft = Some((ll - 0.25).max(5.0));
        }
    }

    VesselPresetBundle {
        vessel,
        surveys,
        default_sel2,
        default_sel3,
        loadable,
    }
}

/// Built-in MV Meridian Demo Survey (expected Cargo Loaded ~ 9,800.92 t via 2-block manual interpolation).
pub fn mv_meridian_demo() -> VesselPresetBundle {
    let mut bundle = vessel_preset(5);
    bundle.vessel.name = "MV Meridian".to_string();
    bundle.vessel.imo = "9412805".to_string();
    bundle.vessel.flag = "Liberia".to_string();
    bundle.vessel.pol = "Port Hedland".to_string();
    bundle.vessel.pod = "Qingdao".to_string();
    bundle.vessel.cargo_desc = "Iron Ore Fines".to_string();
    bundle.vessel.lbp = 150.0;
    bundle.vessel.ref_dens = 1.025;
    bundle.vessel.lightship = 10000.0;
    bundle.vessel.constant = 85.0;
    bundle.vessel.keel_thickness = 0.0;
    bundle.vessel.target_cargo = Some(12500.0);
    bundle.vessel.marks = DraftMarksConfig {
        aft_a: Some(-4.0),
        mid_a: Some(0.0),
        fwd_a: Some(2.0),
        aft_b: Some(-6.0),
        mid_b: Some(-0.5),
        fwd_b: Some(3.0),
        lbm_a: Some(144.0),
        lbm_b: Some(141.0),
    };
    bundle.vessel.holds = build_generated_holds(5, 150.0, 6000.0);

    bundle.surveys = [
        SurveyStageInput {
            date: "2026-11-16".into(),
            fp: Some(4.90), fs: Some(4.96), mp: Some(5.17), ms: Some(5.23), ap: Some(5.46), as_: Some(5.52),
            aft_mark: MarkSet::A, mid_mark: MarkSet::A, fwd_mark: MarkSet::A,
            hydro_mode: HydroMode::Manual,
            manual_hydro: ManualHydroInput {
                draft_lo: Some(5.00), draft_hi: Some(6.00),
                disp_lo: Some(14242.0), disp_hi: Some(17082.0),
                tpc_lo: Some(28.00), tpc_hi: Some(30.00),
                lcf_lo: Some(1.50), lcf_hi: Some(0.50),
                lcf_type: LcfInputType::Lcf,
                lca_confirmed: false,
                lca_dismissed: false,
                mct_p_d_lo: Some(5.00), mct_p_v_lo: Some(184.7),
                mct_p_d_hi: Some(6.00), mct_p_v_hi: Some(200.7),
                mct_m_d_lo: Some(4.00), mct_m_v_lo: Some(168.7),
                mct_m_d_hi: Some(5.00), mct_m_v_hi: Some(184.7),
                legacy_disp: Some(14820.0), legacy_tpc: Some(28.4), legacy_lcf: Some(1.3),
                legacy_mct_m: Some(180.0), legacy_mct_p: Some(196.0),
            },
            dock_dens: Some(1.018),
            deductibles: Deductibles { bw: 1250.0, fw: 80.0, hsfo: 180.0, vlsfo: 0.0, lsmgo: 35.0, lo: 5.0, other: 30.0 },
        },
        SurveyStageInput {
            date: "2026-11-18".into(),
            fp: Some(6.40), fs: Some(6.44), mp: Some(6.66), ms: Some(6.70), ap: Some(6.92), as_: Some(6.96),
            aft_mark: MarkSet::A, mid_mark: MarkSet::A, fwd_mark: MarkSet::A,
            hydro_mode: HydroMode::Manual,
            manual_hydro: ManualHydroInput {
                draft_lo: Some(6.00), draft_hi: Some(7.00),
                disp_lo: Some(17287.0), disp_hi: Some(20467.0),
                tpc_lo: Some(30.40), tpc_hi: Some(32.45),
                lcf_lo: Some(0.40), lcf_hi: Some(-0.65),
                lcf_type: LcfInputType::Lcf,
                lca_confirmed: false,
                lca_dismissed: false,
                mct_p_d_lo: Some(7.00), mct_p_v_lo: Some(228.4),
                mct_p_d_hi: Some(8.00), mct_p_v_hi: Some(248.4),
                mct_m_d_lo: Some(6.00), mct_m_v_lo: Some(208.4),
                mct_m_d_hi: Some(7.00), mct_m_v_hi: Some(228.4),
                legacy_disp: Some(19450.0), legacy_tpc: Some(31.8), legacy_lcf: Some(-0.3),
                legacy_mct_m: Some(212.0), legacy_mct_p: Some(232.0),
            },
            dock_dens: Some(1.020),
            deductibles: Deductibles { bw: 750.0, fw: 74.0, hsfo: 170.0, vlsfo: 0.0, lsmgo: 33.0, lo: 5.0, other: 30.0 },
        },
        SurveyStageInput {
            date: "2026-11-20".into(),
            fp: Some(7.72), fs: Some(7.76), mp: Some(7.96), ms: Some(8.00), ap: Some(8.24), as_: Some(8.28),
            aft_mark: MarkSet::A, mid_mark: MarkSet::A, fwd_mark: MarkSet::A,
            hydro_mode: HydroMode::Manual,
            manual_hydro: ManualHydroInput {
                draft_lo: Some(7.00), draft_hi: Some(8.00),
                disp_lo: Some(20336.0), disp_hi: Some(23816.0),
                tpc_lo: Some(32.80), tpc_hi: Some(34.83),
                lcf_lo: Some(-0.60), lcf_hi: Some(-1.62),
                lcf_type: LcfInputType::Lcf,
                lca_confirmed: false,
                lca_dismissed: false,
                mct_p_d_lo: Some(8.00), mct_p_v_lo: Some(252.4),
                mct_p_d_hi: Some(9.00), mct_p_v_hi: Some(276.4),
                mct_m_d_lo: Some(7.00), mct_m_v_lo: Some(228.4),
                mct_m_d_hi: Some(8.00), mct_m_v_hi: Some(252.4),
                legacy_disp: Some(23760.0), legacy_tpc: Some(34.8), legacy_lcf: Some(-1.6),
                legacy_mct_m: Some(240.0), legacy_mct_p: Some(264.0),
            },
            dock_dens: Some(1.022),
            deductibles: Deductibles { bw: 430.0, fw: 68.0, hsfo: 160.0, vlsfo: 0.0, lsmgo: 32.0, lo: 4.0, other: 30.0 },
        },
    ];
    let _ = HashMap::<String, f64>::new();
    bundle
}
