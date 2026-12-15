pub mod csv_mapper;
pub mod hydro;
pub mod loadable;
pub mod pouring;
pub mod presets;
pub mod report;
pub mod survey;
pub mod trimming;
pub mod types;

pub use csv_mapper::*;
pub use hydro::*;
pub use loadable::*;
pub use pouring::*;
pub use presets::*;
pub use report::*;
pub use survey::*;
pub use trimming::*;
pub use types::*;

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn mv_meridian_demo_matches_expected_cargo_loaded() {
        let demo = mv_meridian_demo();
        let res = recompute_all_surveys(
            &demo.vessel,
            &demo.surveys[0],
            &demo.surveys[1],
            &demo.surveys[2],
            ComparePair::InitialToFinal,
        );
        assert!(res.initial.valid, "Initial error: {:?}", res.initial.error);
        assert!(
            res.intermediate.valid,
            "Intermediate error: {:?}",
            res.intermediate.error
        );
        assert!(
            res.final_stage.valid,
            "Final error: {:?}",
            res.final_stage.error
        );
        let loaded = res.loaded_cargo.expect("loaded cargo");
        // Matches JS toast: "Loaded MV Meridian Demo Survey (9,800.92 t)"
        assert!(
            (loaded - 9800.92).abs() < 0.05,
            "Expected ~9800.92 mt, got {loaded:.4}"
        );
    }

    #[test]
    fn cap_9_hold_draft_survey_and_2hold_trimming_converges() {
        let bundle = vessel_preset(9);
        let all = recompute_all_surveys(
            &bundle.vessel,
            &bundle.surveys[0],
            &bundle.surveys[1],
            &bundle.surveys[2],
            ComparePair::InitialToFinal,
        );
        assert!(all.initial.valid && all.final_stage.valid);
        assert!(all.loaded_cargo.unwrap() > 100_000.0);

        let req = TrimmingRequest {
            mode: 2,
            cargo_source: CargoSource::Manual,
            manual_cargo_mt: Some(5000.0),
            max_mid_draft_m: None,
            max_draft_cap_mode: MaxDraftCapMode::Max,
            initial_aft: 17.50,
            initial_mid: 17.20,
            initial_fwd: 16.80,
            req_trim_value: 0.40,
            req_trim_dir: TrimDirection::Stern,
            selected_holds: vec![0, 8],
            pouring_sequence: vec![0, 8],
            constraint_3h: ThreeHoldConstraint::EqualMid,
            fixed_slot: 1,
            fixed_weight_mt: 1000.0,
            ratio_slot_a: 0,
            ratio_slot_b: 2,
            ratio_a: 50.0,
            ratio_b: 50.0,
            dock_dens: Some(1.024),
            dock_dens_source: "Final Survey".into(),
            bl_remaining_mt: all.remaining_cargo,
            is_discharging: false,
        };
        let res = solve_cargo_trimming(&bundle.vessel, &req);
        assert!(res.valid, "Trim error: {:?}", res.error);
        let fin = res.pouring_stages.last().unwrap();
        assert!(
            (fin.trim - 0.40).abs() < 0.001,
            "Final trim should match 0.40m within 1mm, got {:.4}",
            fin.trim
        );

        // Order invariance check: reverse pouring sequence -> identical final state
        let mut req_rev = req.clone();
        req_rev.pouring_sequence = vec![8, 0];
        let res_rev = solve_cargo_trimming(&bundle.vessel, &req_rev);
        let fin_rev = res_rev.pouring_stages.last().unwrap();
        assert!((fin.da - fin_rev.da).abs() < 1e-9);
        assert!((fin.dm - fin_rev.dm).abs() < 1e-9);
        assert!((fin.df - fin_rev.df).abs() < 1e-9);
    }

    #[test]
    fn three_hold_max_draft_newton_solver_converges() {
        let bundle = vessel_preset(7);
        let req = TrimmingRequest {
            mode: 3,
            cargo_source: CargoSource::MaxDraft,
            manual_cargo_mt: None,
            max_mid_draft_m: Some(14.20),
            max_draft_cap_mode: MaxDraftCapMode::Max,
            initial_aft: 13.60,
            initial_mid: 13.30,
            initial_fwd: 12.90,
            req_trim_value: 0.30,
            req_trim_dir: TrimDirection::Stern,
            selected_holds: vec![0, 3, 6],
            pouring_sequence: vec![0, 3, 6],
            constraint_3h: ThreeHoldConstraint::EqualMid,
            fixed_slot: 1,
            fixed_weight_mt: 1000.0,
            ratio_slot_a: 0,
            ratio_slot_b: 2,
            ratio_a: 50.0,
            ratio_b: 50.0,
            dock_dens: Some(1.023),
            dock_dens_source: "Final Survey".into(),
            bl_remaining_mt: Some(15000.0),
            is_discharging: false,
        };
        let res = solve_cargo_trimming(&bundle.vessel, &req);
        assert!(res.valid, "3H MaxDraft error: {:?}", res.error);
        assert!(res.solver_converged);
        let fin = res.pouring_stages.last().unwrap();
        assert!((fin.dm - 14.20).abs() < 0.002, "dm={:.4}", fin.dm);
        assert!((fin.trim - 0.30).abs() < 0.002, "trim={:.4}", fin.trim);
    }

    #[test]
    fn voyage_loadable_multi_port_and_csv_mapper() {
        let bundle = vessel_preset(7);
        let ld = compute_loadable(&bundle.vessel, &bundle.loadable);
        assert!(ld.valid, "Loadable error: {:?}", ld.error);
        assert!(ld.w_loadable > 50_000.0);
        assert_eq!(ld.port_results.len(), 3);

        let csv = "Draft,Disp,TPC,LCF,MTC\n6.0,32500,59.8,112.4,790\n14.0,84260,68.2,105.9,1044\n";
        let prev = preview_hydro_csv(csv);
        assert!(prev.valid);
        let analysis =
            parse_and_analyze_hydro_csv(csv, prev.has_header, &prev.guessed_mapping, Some(220.0));
        assert_eq!(analysis.mode, CsvLcfMode::ApToMidship);
        assert_eq!(analysis.converted_rows.len(), 2);
        assert!((analysis.converted_rows[0].lcf - (-2.4)).abs() < 1e-6);
    }
}
