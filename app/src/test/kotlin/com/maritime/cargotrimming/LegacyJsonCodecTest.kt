package com.maritime.cargotrimming

import com.maritime.cargotrimming.engine.LegacyJsonCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyJsonCodecTest {

    @Test
    fun importsLegacySingleVesselJsonAndRoundTrips() {
        val legacyJson = """
        {
          "format": "cargo-trimming-vessel",
          "version": 1,
          "exportedAt": "2026-06-01T10:00:00.000Z",
          "vessel": {
            "v_name": "MV Pacific Horizon",
            "v_imo": "9816542",
            "v_flag": "Panama",
            "v_pol": "Port Hedland",
            "v_pod": "Qingdao",
            "v_cargoDesc": "Iron Ore Fines",
            "holdCount": 5,
            "s_lbp": "190.50",
            "v_refDens": "1.025",
            "v_lightship": "10,850.5",
            "v_constant": "240",
            "v_keel": "0.022",
            "v_targetCargo": "55,000",
            "v_llSummer": "12.85",
            "v_llTropical": "13.12",
            "v_llWinter": "12.58",
            "v_fwa": "285",
            "v_maxFwCap": "350",
            "s_tableUnit": "100",
            "s_tableDimUnit": "cm",
            "lcfKeepAp": false,
            "marks": { "aA": "−6.5", "mA": "0", "fA": "2.4", "aB": "-8.0", "mB": "", "fB": "4.0", "lbmA": "181.6", "lbmB": "" },
            "holds": [
              { "id": 1, "name": "CH1", "lcg": "-60.5", "cap": "13500" },
              { "id": 2, "name": "CH2", "lcg": "-30.0", "cap": "15200" },
              { "id": 3, "name": "CH3", "lcg": "0.0", "cap": "15200" },
              { "id": 4, "name": "CH4", "lcg": "30.0", "cap": "15200" },
              { "id": 5, "name": "CH5", "lcg": "58.2", "cap": "13900" }
            ],
            "hydrostatics": [
              { "draft": "6.00", "disp": "29,100", "tpc": "52.5", "mtc": "640", "lcf": "-1.20" },
              { "draft": "12.00", "disp": "62,800", "tpc": "58.9", "mtc": "810", "lcf": "2.40" }
            ]
          },
          "surveys": [
            { "date": "2026-06-01", "ap": "6.80", "as": "6.82", "mp": "6.40", "ms": "6.42", "fp": "5.90", "fs": "5.92",
              "ab": { "aft": "A", "mid": "A", "fwd": "B" }, "hydroMode": "csv", "dens": "1.024",
              "bw": "15000", "fw": "180", "hsfo": "0", "vlsfo": "520", "lsmgo": "95", "lo": "22", "other": "10" },
            { "date": "", "ap": "", "as": "", "mp": "", "ms": "", "fp": "", "fs": "", "ab": { "aft": "A", "mid": "A", "fwd": "A" }, "hydroMode": "csv", "dens": "1.024" },
            { "date": "2026-06-03", "ap": "12.60", "as": "12.62", "mp": "12.40", "ms": "12.42", "fp": "12.10", "fs": "12.12",
              "ab": { "aft": "A", "mid": "A", "fwd": "A" }, "hydroMode": "manual",
              "mDraftLo": "12.00", "mDraftHi": "13.00", "mDispLo": "62800", "mDispHi": "68700",
              "mTpcLo": "58.9", "mTpcHi": "59.6", "mLcfLo": "2.40", "mLcfHi": "3.10",
              "mLcfType": "lcf", "mLcaConfirmed": "", "mMctP_dLo": "12.0", "mMctP_vLo": "810", "mMctP_dHi": "13.0", "mMctP_vHi": "834",
              "mMctM_dLo": "11.0", "mMctM_vLo": "786", "mMctM_dHi": "12.0", "mMctM_vHi": "810",
              "dens": "1.0235", "bw": "400", "fw": "220", "vlsfo": "490", "lsmgo": "88", "lo": "22", "other": "10" }
          ],
          "report": {
            "reportView": "compare",
            "comparePair": "0-2",
            "sv_remark": "Calm sea, swell 0.2m",
            "signatures": [
              { "pos": "Left", "enabled": true, "label": "Chief Officer", "name": "C/O Minh" },
              { "pos": "Centre", "enabled": true, "label": "Master", "name": "Capt. An" },
              { "pos": "Right", "enabled": false, "label": "Draft Surveyor", "name": "" }
            ]
          },
          "trimming": {
            "trimMode": 3,
            "lu_draft": "12.35",
            "cargoSource": "maxdraft",
            "tr_maxDm": "12.85",
            "tr_maxCap": "bl",
            "tr_da": "12.60", "tr_dm": "12.40", "tr_df": "12.10",
            "tr_reqTrim": "0.50", "tr_reqDir": "STERN",
            "sel2": [0, 4], "seq2": [4, 0],
            "sel3": [0, 2, 4], "seq3": [2, 0, 4],
            "h3_constraint": "RATIO", "h3_ratioPair": "0-2", "h3_ratioA": "45", "h3_ratioB": "55"
          },
          "loadable": {
            "reserveDays": "3.0", "robVlsfo": "520", "robMgo": "95", "robFw": "180", "robBw": "15000",
            "cubicEnabled": true, "sfMode": "common", "sfUnit": "m3mt", "commonSf": "0.72", "marginMode": "mt", "marginVal": "250",
            "ports": [
              { "name": "Port Hedland", "role": "load", "draftEnabled": true, "maxDraft": "12.85", "dens": "1.025", "dwaMode": "seall", "robOv": { "dep_fw": "250" } },
              { "name": "Qingdao", "role": "disch", "distOut": "3200", "spdOut": "13.0", "bunkVlsfo": "150", "draftEnabled": true, "maxDraft": "12.50", "dens": "1.020", "dwaMode": "berth" }
            ]
          }
        }
        """.trimIndent()

        val imported = LegacyJsonCodec.parseImportJson("\uFEFF$legacyJson")
        assertFalse(imported.isFleet)
        assertEquals(1, imported.vessels.size)
        val st = imported.vessels.first()
        assertEquals("MV Pacific Horizon", st.vessel.name)
        assertEquals("9816542", st.vessel.imo)
        assertEquals(10850.5, st.vessel.lightship, 0.01)
        assertEquals(55000.0, st.vessel.targetCargo!!, 0.01)
        assertEquals(-6.5, st.vessel.marks.aftA!!, 0.01)
        assertEquals(181.6, st.vessel.marks.lbmA!!, 0.01)
        assertEquals(5, st.vessel.holds.size)
        assertEquals(2, st.vessel.hydrostatics.size)
        assertEquals("B", st.surveys[0].fwdMark)
        assertEquals(6.82, st.surveys[0].aftStbd!!, 0.001)
        assertEquals("manual", st.surveys[2].hydroMode)
        assertEquals(62800.0, st.surveys[2].manualHydro.dispLo!!, 0.01)
        assertEquals("C/O Minh", st.signatures[0].name)
        assertFalse(st.signatures[2].enabled)
        assertEquals(3, st.trimmingRequest.mode)
        assertEquals("bl", st.trimmingRequest.maxDraftCapMode)
        assertEquals(listOf(2, 0, 4), st.seq3)
        assertEquals(12.35, st.tableLookupDraft!!, 0.001)
        assertEquals("cm", st.tableDimUnit)
        assertEquals(250.0, st.loadableRequest.ports[0].robOverrides["dep_fw"]!!, 0.01)
        assertEquals(150.0, st.loadableRequest.ports[1].bunkVlsfo, 0.01)

        // Round-trip export -> re-import
        val exported = LegacyJsonCodec.exportVesselJson(st, "2026-06-05T00:00:00Z")
        val reimported = LegacyJsonCodec.parseImportJson(exported)
        assertEquals("MV Pacific Horizon", reimported.vessels.first().vessel.name)
        assertEquals(10850.5, reimported.vessels.first().vessel.lightship, 0.01)
        assertEquals(listOf(2, 0, 4), reimported.vessels.first().seq3)
    }

    @Test
    fun importsLegacyFleetV2WithSavedSurveys() {
        val fleetJson = """
        {
          "format": "cargo-trimming-fleet",
          "version": 2,
          "activeId": "v_2",
          "vessels": [
            {
              "id": "v_1",
              "updatedAt": "2026-05-01T00:00:00Z",
              "data": {
                "format": "cargo-trimming-vessel",
                "vessel": { "v_name": "MV Alpha", "holdCount": 5, "s_lbp": "185", "v_lightship": "10000" }
              }
            },
            {
              "id": "v_2",
              "updatedAt": "2026-05-02T00:00:00Z",
              "data": {
                "format": "cargo-trimming-vessel",
                "vessel": { "v_name": "MV Beta", "holdCount": 7, "s_lbp": "225", "v_lightship": "13500" }
              }
            }
          ],
          "savedSurveys": [
            {
              "id": "sv_1",
              "title": "MV Beta • Coal Load",
              "savedAt": "2026-05-02T12:00:00Z",
              "vesselName": "MV Beta",
              "pol": "Newcastle",
              "pod": "Yokohama",
              "cargoLoaded": 72450.5,
              "snapshot": {
                "v_pol": "Newcastle",
                "v_pod": "Yokohama",
                "sv_remark": "Good weather",
                "comparePair": "0-2",
                "surveys": [
                  { "date": "2026-05-01", "ap": "7.10", "as": "7.12", "mp": "6.80", "ms": "6.82", "fp": "6.50", "fs": "6.52", "dens": "1.025" },
                  { "date": "" },
                  { "date": "2026-05-02", "ap": "14.10", "as": "14.12", "mp": "14.00", "ms": "14.02", "fp": "13.90", "fs": "13.92", "dens": "1.025" }
                ]
              }
            }
          ]
        }
        """.trimIndent()

        val res = LegacyJsonCodec.parseImportJson(fleetJson)
        assertTrue(res.isFleet)
        assertEquals("v_2", res.activeId)
        assertEquals(2, res.vessels.size)
        assertEquals("MV Alpha", res.vessels[0].vessel.name)
        assertEquals("MV Beta", res.vessels[1].vessel.name)
        assertEquals(7, res.vessels[1].vessel.holds.size)
        assertEquals(1, res.savedSurveys.size)
        assertEquals("MV Beta • Coal Load", res.savedSurveys[0].name)
        assertNotNull(res.savedSurveys[0].surveys[2].aftStbd)
        assertEquals(14.12, res.savedSurveys[0].surveys[2].aftStbd!!, 0.001)
    }
}
