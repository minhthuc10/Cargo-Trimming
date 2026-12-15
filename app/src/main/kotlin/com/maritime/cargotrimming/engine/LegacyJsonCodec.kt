package com.maritime.cargotrimming.engine

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.maritime.cargotrimming.model.Deductibles
import com.maritime.cargotrimming.model.DraftMarksConfig
import com.maritime.cargotrimming.model.HoldSpec
import com.maritime.cargotrimming.model.HydroRow
import com.maritime.cargotrimming.model.LegConsumptionRates
import com.maritime.cargotrimming.model.LoadablePortInput
import com.maritime.cargotrimming.model.LoadableRequest
import com.maritime.cargotrimming.model.ManualHydroInput
import com.maritime.cargotrimming.model.ReportSignatureSlot
import com.maritime.cargotrimming.model.SavedSurveyRecord
import com.maritime.cargotrimming.model.SurveyStageInput
import com.maritime.cargotrimming.model.TrimmingRequest
import com.maritime.cargotrimming.model.VesselParticulars
import com.maritime.cargotrimming.model.defaultReportSignatures
import java.util.Locale
import java.util.UUID

data class ParsedVesselState(
    val id: String? = null,
    val updatedAt: String = "",
    val vessel: VesselParticulars = VesselParticulars(),
    val surveys: List<SurveyStageInput> = listOf(SurveyStageInput(), SurveyStageInput(), SurveyStageInput()),
    val comparePair: String = "0-2",
    val trimmingRequest: TrimmingRequest = TrimmingRequest(),
    val sel2: List<Int> = listOf(0, 1),
    val seq2: List<Int> = listOf(0, 1),
    val sel3: List<Int> = listOf(0, 1, 2),
    val seq3: List<Int> = listOf(0, 1, 2),
    val tableLookupDraft: Double? = null,
    val tableDimUnit: String = "m",
    val loadableRequest: LoadableRequest = LoadableRequest(),
    val reportIsCompare: Boolean = true,
    val reportSingleStageIdx: Int = 2,
    val reportRemark: String = "",
    val signatures: List<ReportSignatureSlot> = defaultReportSignatures()
)

data class ImportedJsonResult(
    val isFleet: Boolean,
    val activeId: String? = null,
    val vessels: List<ParsedVesselState>,
    val savedSurveys: List<SavedSurveyRecord> = emptyList()
)

/**
 * Bidirectional JSON codec supporting:
 *  1) Legacy HTML/PWA single-vessel JSON (`format: "cargo-trimming-vessel"`, structured or flat)
 *  2) Legacy HTML/PWA multi-vessel fleet JSON (`format: "cargo-trimming-fleet"`, v1 & v2 + `savedSurveys`)
 *  3) Native Android/Rust v4 JSON (`FleetStoragePayload` / `PersistedAppState`)
 */
object LegacyJsonCodec {
    private val prettyGson = GsonBuilder()
        .setPrettyPrinting()
        .serializeSpecialFloatingPointValues()
        .create()

    private val THOUSANDS_ONLY_RE = Regex("^[+-]?\\d{1,3}(,\\d{3})+$")

    fun parseFlexDouble(el: JsonElement?): Double? {
        if (el == null || el.isJsonNull) return null
        if (el.isJsonPrimitive) {
            val prim = el.asJsonPrimitive
            if (prim.isNumber) {
                val d = prim.asDouble
                return if (d.isFinite()) d else null
            }
            if (prim.isString) {
                return parseFlexDoubleString(prim.asString)
            }
        }
        return null
    }

    fun parseFlexDoubleString(raw: String?): Double? {
        if (raw == null) return null
        var s = raw.trim().replace('−', '-').replace('–', '-')
        if (s.isEmpty() || s == "-" || s == "+" || s == "." || s == "-." || s == "+.") return null
        if (s.contains(',')) {
            if (s.contains('.')) {
                s = if (s.lastIndexOf(',') < s.lastIndexOf('.')) {
                    s.replace(",", "")
                } else {
                    s.replace(".", "").replace(',', '.')
                }
            } else if (THOUSANDS_ONLY_RE.matches(s)) {
                s = s.replace(",", "")
            } else if (s.count { it == ',' } == 1) {
                s = s.replace(',', '.')
            }
        }
        val d = s.toDoubleOrNull() ?: return null
        return if (d.isFinite()) d else null
    }

    private fun JsonObject.str(vararg keys: String, default: String = ""): String {
        for (k in keys) {
            val el = get(k)
            if (el != null && !el.isJsonNull && el.isJsonPrimitive) {
                val p = el.asJsonPrimitive
                return if (p.isString) p.asString else p.toString()
            }
        }
        return default
    }

    private fun JsonObject.dbl(vararg keys: String): Double? {
        for (k in keys) {
            if (has(k)) {
                val v = parseFlexDouble(get(k))
                if (v != null) return v
            }
        }
        return null
    }

    private fun JsonObject.bool(vararg keys: String, default: Boolean = false): Boolean {
        for (k in keys) {
            val el = get(k)
            if (el != null && !el.isJsonNull && el.isJsonPrimitive) {
                val p = el.asJsonPrimitive
                if (p.isBoolean) return p.asBoolean
                if (p.isNumber) return p.asDouble != 0.0
                if (p.isString) {
                    val s = p.asString.trim().lowercase(Locale.US)
                    if (s == "true" || s == "1" || s == "yes") return true
                    if (s == "false" || s == "0" || s == "no" || s.isEmpty()) return false
                }
            }
        }
        return default
    }

    private fun JsonObject.obj(vararg keys: String): JsonObject? {
        for (k in keys) {
            val el = get(k)
            if (el != null && el.isJsonObject) return el.asJsonObject
        }
        return null
    }

    private fun JsonObject.arr(vararg keys: String): JsonArray? {
        for (k in keys) {
            val el = get(k)
            if (el != null && el.isJsonArray) return el.asJsonArray
        }
        return null
    }

    fun parseImportJson(rawText: String): ImportedJsonResult {
        val cleaned = rawText.removePrefix("\uFEFF").trim()
        require(cleaned.isNotEmpty()) { "Empty JSON file" }
        val rootEl = JsonParser.parseString(cleaned)
        require(rootEl != null && rootEl.isJsonObject) { "JSON root must be an object" }
        val root = rootEl.asJsonObject

        // Case 1: Multi-vessel Fleet JSON (legacy `cargo-trimming-fleet` OR native `FleetStoragePayload`)
        val vesselsArr = root.arr("vessels")
        if (vesselsArr != null && vesselsArr.size() > 0) {
            val parsedVessels = mutableListOf<ParsedVesselState>()
            for (entryEl in vesselsArr) {
                if (!entryEl.isJsonObject) continue
                val entry = entryEl.asJsonObject
                val id = entry.str("id").ifBlank { null }
                val updatedAt = entry.str("updatedAt")
                val payloadObj = entry.obj("data", "state") ?: entry
                val parsed = parseSingleVesselObject(payloadObj, id = id, updatedAt = updatedAt)
                if (parsed != null) parsedVessels.add(parsed)
            }
            require(parsedVessels.isNotEmpty()) { "No valid vessels found in fleet JSON" }
            val savedList = parseSavedSurveysArray(root.arr("savedSurveys", "saved_surveys"))
            return ImportedJsonResult(
                isFleet = true,
                activeId = root.str("activeId", "active_id").ifBlank { null },
                vessels = parsedVessels,
                savedSurveys = savedList
            )
        }

        // Case 2: Single vessel JSON (legacy structured, flat legacy, or native PersistedAppState)
        val single = parseSingleVesselObject(root, id = null, updatedAt = "")
            ?: throw IllegalArgumentException("Unrecognized vessel JSON structure")
        return ImportedJsonResult(
            isFleet = false,
            activeId = single.id,
            vessels = listOf(single),
            savedSurveys = parseSavedSurveysArray(root.arr("savedSurveys", "saved_surveys"))
        )
    }

    private fun parseSingleVesselObject(
        root: JsonObject,
        id: String?,
        updatedAt: String
    ): ParsedVesselState? {
        val vSrc = root.obj("vessel") ?: root
        val hasSignal = listOf(
            "v_name", "name", "s_lbp", "lbp", "holds", "hydrostatics", "marks",
            "v_lightship", "lightship", "holdCount"
        ).any { vSrc.has(it) }
        if (!hasSignal) return null

        val holdsArr = vSrc.arr("holds")
        val rawHoldCount = vSrc.dbl("holdCount")?.toInt()
            ?: holdsArr?.size()
            ?: 5
        val holdCount = rawHoldCount.coerceIn(2, 12)

        val lbp = vSrc.dbl("s_lbp", "lbp")?.takeIf { it > 0.0 } ?: 190.0
        val refDens = vSrc.dbl("v_refDens", "ref_dens", "refDens")?.takeIf { it > 0.0 } ?: 1.025
        val lightship = vSrc.dbl("v_lightship", "lightship") ?: 10000.0
        val constant = vSrc.dbl("v_constant", "constant") ?: 0.0
        val keel = vSrc.dbl("v_keel", "keel_thickness", "keelThickness") ?: 0.0
        val tableUnit = vSrc.dbl("s_tableUnit", "table_unit_mt", "tableUnitMt")?.takeIf { it > 0.0 } ?: 100.0
        val tableDimUnit = if (vSrc.str("s_tableDimUnit", "tableDimUnit") == "cm" || root.str("tableDimUnit") == "cm") "cm" else "m"

        val marksObj = vSrc.obj("marks")
        val marks = if (marksObj != null) {
            DraftMarksConfig(
                aftA = marksObj.dbl("aA", "aft_a", "aftA"),
                midA = marksObj.dbl("mA", "mid_a", "midA"),
                fwdA = marksObj.dbl("fA", "fwd_a", "fwdA"),
                aftB = marksObj.dbl("aB", "aft_b", "aftB"),
                midB = marksObj.dbl("mB", "mid_b", "midB"),
                fwdB = marksObj.dbl("fB", "fwd_b", "fwdB"),
                lbmA = marksObj.dbl("lbmA", "lbm_a"),
                lbmB = marksObj.dbl("lbmB", "lbm_b")
            )
        } else {
            DraftMarksConfig(aftA = 0.0, midA = 0.0, fwdA = 0.0, aftB = null, midB = null, fwdB = null)
        }

        val holds = parseHolds(holdsArr, holdCount, lbp)
        val hydrostatics = parseHydrostatics(vSrc.arr("hydrostatics"))

        val vessel = VesselParticulars(
            name = vSrc.str("v_name", "name", default = "Imported Vessel").ifBlank { "Imported Vessel" },
            imo = vSrc.str("v_imo", "imo"),
            flag = vSrc.str("v_flag", "flag"),
            pol = vSrc.str("v_pol", "pol"),
            pod = vSrc.str("v_pod", "pod"),
            cargoDesc = vSrc.str("v_cargoDesc", "cargo_desc", "cargoDesc"),
            lbp = lbp,
            refDens = refDens,
            lightship = lightship,
            constant = constant,
            keelThickness = keel,
            targetCargo = vSrc.dbl("v_targetCargo", "target_cargo", "targetCargo"),
            llSummer = vSrc.dbl("v_llSummer", "ll_summer", "llSummer"),
            llTropical = vSrc.dbl("v_llTropical", "ll_tropical", "llTropical"),
            llWinter = vSrc.dbl("v_llWinter", "ll_winter", "llWinter"),
            fwaMm = vSrc.dbl("v_fwa", "fwa_mm", "fwaMm"),
            maxFwCap = vSrc.dbl("v_maxFwCap", "max_fw_cap", "maxFwCap"),
            tableUnitMt = tableUnit,
            lcfKeepAp = vSrc.bool("lcfKeepAp", "lcf_keep_ap", default = false),
            marks = marks,
            holds = holds,
            hydrostatics = hydrostatics
        )

        val surveysArr = root.arr("surveys") ?: vSrc.arr("surveys")
        val surveys = parseSurveysArray(surveysArr, refDens)

        val repSrc = root.obj("report") ?: root
        val comparePair = when (repSrc.str("comparePair", "compare_pair", default = "0-2")) {
            "0-1" -> "0-1"
            else -> "0-2"
        }
        val reportViewRaw = repSrc.str("reportView")
        val reportIsCompare = if (reportViewRaw.isNotEmpty()) {
            reportViewRaw == "compare"
        } else {
            root.bool("reportIsCompare", default = true)
        }
        val reportSingleIdx = when (reportViewRaw) {
            "0" -> 0
            "1" -> 1
            "2" -> 2
            else -> root.dbl("reportSingleStageIdx")?.toInt()?.coerceIn(0, 2) ?: 2
        }
        val reportRemark = repSrc.str("sv_remark", "reportRemark", "remark")
        val signatures = parseSignatures(repSrc.arr("signatures") ?: root.arr("signatures"))

        val trSrc = root.obj("trimming", "trimmingRequest") ?: root
        val n = holds.size
        val defSel2 = listOf(0, (n - 1).coerceAtLeast(1))
        val defSel3 = if (n >= 3) listOf(0, (n - 1) / 2, n - 1) else defSel2

        val sel2 = cleanHoldIdxList(trSrc.arr("sel2"), 2, n, defSel2)
        val seq2 = syncSeq(sel2, parseIntList(trSrc.arr("seq2")))
        val sel3 = cleanHoldIdxList(trSrc.arr("sel3"), if (n >= 3) 3 else 2, n, defSel3)
        val seq3 = syncSeq(sel3, parseIntList(trSrc.arr("seq3")))

        val rawMode = trSrc.dbl("trimMode", "mode")?.toInt() ?: 2
        val mode = if (rawMode == 3 && n >= 3) 3 else 2

        val nativeSel = parseIntList(trSrc.arr("selected_holds", "selectedHolds")).filter { it in 0 until n }.distinct()
        val nativeSeq = parseIntList(trSrc.arr("pouring_sequence", "pouringSequence")).filter { it in 0 until n }.distinct()
        val activeSel = if (nativeSel.size == mode) nativeSel else if (mode == 3) sel3 else sel2
        val activeSeq = if (nativeSel.size == mode) syncSeq(activeSel, nativeSeq) else if (mode == 3) seq3 else seq2

        val cargoSrc = when (trSrc.str("cargoSource", "cargo_source", default = "auto").lowercase(Locale.US)) {
            "manual" -> "manual"
            "maxdraft" -> "maxdraft"
            else -> "auto"
        }
        val maxCap = when (trSrc.str("tr_maxCap", "max_draft_cap_mode", "maxDraftCapMode", default = "max").lowercase(Locale.US)) {
            "bl" -> "bl"
            else -> "max"
        }
        val reqDir = when (trSrc.str("tr_reqDir", "req_trim_dir", "reqTrimDir", default = "STERN").uppercase(Locale.US)) {
            "HEAD" -> "HEAD"
            "EVEN" -> "EVEN"
            else -> "STERN"
        }
        val c3h = when (trSrc.str("h3_constraint", "constraint_3h", "constraint3h", default = "FIXED").uppercase(Locale.US)) {
            "RATIO" -> "RATIO"
            "EQUAL_MID" -> "EQUAL_MID"
            else -> "FIXED"
        }
        val ratioPair = trSrc.str("h3_ratioPair", default = "0-1").split("-").mapNotNull { it.toIntOrNull() }
        val rSlotA = trSrc.dbl("ratio_slot_a", "ratioSlotA")?.toInt() ?: ratioPair.getOrElse(0) { 0 }
        val rSlotB = trSrc.dbl("ratio_slot_b", "ratioSlotB")?.toInt() ?: ratioPair.getOrElse(1) { 1 }

        val finSv = surveys[2]
        val fallbackAft = ((finSv.ap ?: 0.0) + (finSv.aftStbd ?: 0.0)) / 2.0
        val fallbackMid = ((finSv.mp ?: 0.0) + (finSv.ms ?: 0.0)) / 2.0
        val fallbackFwd = ((finSv.fp ?: 0.0) + (finSv.fs ?: 0.0)) / 2.0

        val trimmingRequest = TrimmingRequest(
            mode = mode,
            cargoSource = cargoSrc,
            manualCargoMt = trSrc.dbl("tr_manualW", "manual_cargo_mt", "manualCargoMt"),
            maxMidDraftM = trSrc.dbl("tr_maxDm", "max_mid_draft_m", "maxMidDraftM") ?: vessel.llSummer,
            maxDraftCapMode = maxCap,
            initialAft = trSrc.dbl("tr_da", "initial_aft", "initialAft") ?: fallbackAft,
            initialMid = trSrc.dbl("tr_dm", "initial_mid", "initialMid") ?: fallbackMid,
            initialFwd = trSrc.dbl("tr_df", "initial_fwd", "initialFwd") ?: fallbackFwd,
            reqTrimValue = trSrc.dbl("tr_reqTrim", "req_trim_value", "reqTrimValue") ?: 0.0,
            reqTrimDir = reqDir,
            selectedHolds = activeSel,
            pouringSequence = activeSeq,
            constraint3h = c3h,
            fixedSlot = (trSrc.dbl("h3_fixedSlot", "fixed_slot", "fixedSlot")?.toInt() ?: 1).coerceIn(0, 2),
            fixedWeightMt = trSrc.dbl("h3_fixedW", "fixed_weight_mt", "fixedWeightMt") ?: 0.0,
            ratioSlotA = rSlotA.coerceIn(0, 2),
            ratioSlotB = rSlotB.coerceIn(0, 2),
            ratioA = trSrc.dbl("h3_ratioA", "ratio_a", "ratioA") ?: 40.0,
            ratioB = trSrc.dbl("h3_ratioB", "ratio_b", "ratioB") ?: 60.0,
            dockDens = finSv.dockDens ?: refDens,
            dockDensSource = "Final Survey"
        )

        val luDraft = trSrc.dbl("lu_draft", "tableLookupDraft")
        val ldObj = root.obj("loadable", "loadableRequest")
        val loadableRequest = parseLoadable(ldObj, n, vessel)

        return ParsedVesselState(
            id = id,
            updatedAt = updatedAt,
            vessel = vessel,
            surveys = surveys,
            comparePair = comparePair,
            trimmingRequest = trimmingRequest,
            sel2 = if (mode == 2) activeSel else sel2,
            seq2 = if (mode == 2) activeSeq else seq2,
            sel3 = if (mode == 3) activeSel else sel3,
            seq3 = if (mode == 3) activeSeq else seq3,
            tableLookupDraft = luDraft,
            tableDimUnit = tableDimUnit,
            loadableRequest = loadableRequest,
            reportIsCompare = reportIsCompare,
            reportSingleStageIdx = reportSingleIdx,
            reportRemark = reportRemark,
            signatures = signatures
        )
    }

    private fun parseHolds(arr: JsonArray?, holdCount: Int, lbp: Double): List<HoldSpec> {
        if (arr == null || arr.size() < 2) {
            return List(holdCount) { i ->
                val frac = if (holdCount > 1) -0.34 + 0.68 * (i.toDouble() / (holdCount - 1)) else 0.0
                HoldSpec(id = i + 1, name = "CH${i + 1}", lcg = kotlin.math.round(frac * lbp * 100.0) / 100.0, capM3 = 12500.0)
            }
        }
        val out = mutableListOf<HoldSpec>()
        for (i in 0 until arr.size().coerceAtMost(12)) {
            val el = arr[i]
            if (!el.isJsonObject) continue
            val o = el.asJsonObject
            val id = o.dbl("id")?.toInt() ?: (i + 1)
            val name = o.str("name", default = "CH${i + 1}").ifBlank { "CH${i + 1}" }
            val lcg = o.dbl("lcg") ?: 0.0
            val cap = o.dbl("cap", "cap_m3", "capM3") ?: 0.0
            out.add(HoldSpec(id = id, name = name, lcg = lcg, capM3 = cap))
        }
        return if (out.size >= 2) out else parseHolds(null, holdCount, lbp)
    }

    private fun parseHydrostatics(arr: JsonArray?): List<HydroRow> {
        if (arr == null) return emptyList()
        val out = mutableListOf<HydroRow>()
        for (el in arr) {
            if (!el.isJsonObject) continue
            val o = el.asJsonObject
            val draft = o.dbl("draft") ?: continue
            val disp = o.dbl("disp")
            val tpc = o.dbl("tpc") ?: 0.0
            val mtc = o.dbl("mtc") ?: 0.0
            val lcf = o.dbl("lcf") ?: 0.0
            out.add(HydroRow(draft = draft, disp = disp, tpc = tpc, mtc = mtc, lcf = lcf))
        }
        return out.sortedBy { it.draft }
    }

    private fun parseSurveysArray(arr: JsonArray?, defaultDens: Double): List<SurveyStageInput> {
        val blank = { SurveyStageInput(dockDens = defaultDens) }
        if (arr == null || arr.size() == 0) return listOf(blank(), blank(), blank())
        return when (arr.size()) {
            2 -> listOf(
                parseSurveyStage(arr[0], defaultDens),
                blank(),
                parseSurveyStage(arr[1], defaultDens)
            )
            else -> listOf(
                parseSurveyStage(arr[0], defaultDens),
                if (arr.size() > 1) parseSurveyStage(arr[1], defaultDens) else blank(),
                if (arr.size() > 2) parseSurveyStage(arr[2], defaultDens) else blank()
            )
        }
    }

    private fun parseSurveyStage(el: JsonElement?, defaultDens: Double): SurveyStageInput {
        if (el == null || !el.isJsonObject) return SurveyStageInput(dockDens = defaultDens)
        val o = el.asJsonObject
        val ab = o.obj("ab")
        val aftMark = (ab?.str("aft") ?: o.str("aft_mark", "aftMark", default = "A")).let { if (it == "B") "B" else "A" }
        val midMark = (ab?.str("mid") ?: o.str("mid_mark", "midMark", default = "A")).let { if (it == "B") "B" else "A" }
        val fwdMark = (ab?.str("fwd") ?: o.str("fwd_mark", "fwdMark", default = "A")).let { if (it == "B") "B" else "A" }
        val hydroMode = if (o.str("hydroMode", "hydro_mode") == "manual") "manual" else "csv"

        val mhObj = o.obj("manual_hydro", "manualHydro") ?: o
        val manualHydro = ManualHydroInput(
            draftLo = mhObj.dbl("mDraftLo", "draft_lo", "draftLo"),
            draftHi = mhObj.dbl("mDraftHi", "draft_hi", "draftHi"),
            dispLo = mhObj.dbl("mDispLo", "disp_lo", "dispLo"),
            dispHi = mhObj.dbl("mDispHi", "disp_hi", "dispHi"),
            tpcLo = mhObj.dbl("mTpcLo", "tpc_lo", "tpcLo"),
            tpcHi = mhObj.dbl("mTpcHi", "tpc_hi", "tpcHi"),
            lcfLo = mhObj.dbl("mLcfLo", "lcf_lo", "lcfLo"),
            lcfHi = mhObj.dbl("mLcfHi", "lcf_hi", "lcfHi"),
            lcfType = if (mhObj.str("mLcfType", "lcf_type", "lcfType") == "lca") "lca" else "lcf",
            lcaConfirmed = mhObj.bool("mLcaConfirmed", "lca_confirmed", "lcaConfirmed"),
            lcaDismissed = mhObj.bool("mLcaDismissed", "lca_dismissed", "lcaDismissed"),
            mctPDLo = mhObj.dbl("mMctP_dLo", "mct_p_d_lo", "mctPDLo"),
            mctPVLo = mhObj.dbl("mMctP_vLo", "mct_p_v_lo", "mctPVLo"),
            mctPDHi = mhObj.dbl("mMctP_dHi", "mct_p_d_hi", "mctPDHi"),
            mctPVHi = mhObj.dbl("mMctP_vHi", "mct_p_v_hi", "mctPVHi"),
            mctMDLo = mhObj.dbl("mMctM_dLo", "mct_m_d_lo", "mctMDLo"),
            mctMVLo = mhObj.dbl("mMctM_vLo", "mct_m_v_lo", "mctMVLo"),
            mctMDHi = mhObj.dbl("mMctM_dHi", "mct_m_d_hi", "mctMDHi"),
            mctMVHi = mhObj.dbl("mMctM_vHi", "mct_m_v_hi", "mctMVHi"),
            legacyDisp = mhObj.dbl("mDisp", "legacy_disp", "legacyDisp"),
            legacyTpc = mhObj.dbl("mTpc", "legacy_tpc", "legacyTpc"),
            legacyLcf = mhObj.dbl("mLcf", "legacy_lcf", "legacyLcf"),
            legacyMctM = mhObj.dbl("mMctM", "legacy_mct_m", "legacyMctM"),
            legacyMctP = mhObj.dbl("mMctP", "legacy_mct_p", "legacyMctP")
        )

        val dedObj = o.obj("deductibles") ?: o
        val deductibles = Deductibles(
            bw = dedObj.dbl("bw") ?: 0.0,
            fw = dedObj.dbl("fw") ?: 0.0,
            hsfo = dedObj.dbl("hsfo") ?: 0.0,
            vlsfo = dedObj.dbl("vlsfo") ?: 0.0,
            lsmgo = dedObj.dbl("lsmgo") ?: 0.0,
            lo = dedObj.dbl("lo") ?: 0.0,
            other = dedObj.dbl("other") ?: 0.0
        )

        return SurveyStageInput(
            date = o.str("date"),
            ap = o.dbl("ap"),
            aftStbd = o.dbl("as", "as_", "aftStbd"),
            mp = o.dbl("mp"),
            ms = o.dbl("ms"),
            fp = o.dbl("fp"),
            fs = o.dbl("fs"),
            aftMark = aftMark,
            midMark = midMark,
            fwdMark = fwdMark,
            hydroMode = hydroMode,
            manualHydro = manualHydro,
            dockDens = o.dbl("dens", "dock_dens", "dockDens") ?: defaultDens,
            deductibles = deductibles
        )
    }

    private fun parseSignatures(arr: JsonArray?): List<ReportSignatureSlot> {
        val base = defaultReportSignatures()
        if (arr == null || arr.size() == 0) return base
        return base.mapIndexed { idx, fb ->
            val el = if (idx < arr.size()) arr[idx] else null
            if (el != null && el.isJsonObject) {
                val o = el.asJsonObject
                ReportSignatureSlot(
                    pos = o.str("pos", default = fb.pos).ifBlank { fb.pos },
                    enabled = o.bool("enabled", default = fb.enabled),
                    label = o.str("label", default = fb.label),
                    name = o.str("name", default = "")
                )
            } else {
                fb
            }
        }
    }

    private fun parseLoadable(o: JsonObject?, holdCount: Int, vessel: VesselParticulars): LoadableRequest {
        if (o == null) {
            return LoadableRequest(
                ports = listOf(
                    LoadablePortInput(name = "Port A (Current)", role = "pass", dens = vessel.refDens),
                    LoadablePortInput(name = "Port B (POL)", role = "load", draftEnabled = true, maxDraft = vessel.llSummer, dens = vessel.refDens, dwaMode = "seall"),
                    LoadablePortInput(name = "Port C (POD)", role = "disch", draftEnabled = false, maxDraft = vessel.llSummer, dens = vessel.refDens)
                ),
                holdEnabled = List(holdCount) { true },
                holdSf = List(holdCount) { 1.25 }
            )
        }
        val commonSf = o.dbl("commonSf", "common_sf")?.takeIf { it > 0.0 } ?: 1.25
        val portsArr = o.arr("ports")
        val ports = if (portsArr != null && portsArr.size() >= 2) {
            portsArr.mapIndexedNotNull { idx, el ->
                if (!el.isJsonObject) return@mapIndexedNotNull null
                parseLoadablePort(el.asJsonObject, idx, vessel)
            }
        } else {
            listOf(
                LoadablePortInput(name = "Port A (Current)", role = "pass", dens = vessel.refDens),
                LoadablePortInput(name = "Port B (POL)", role = "load", draftEnabled = true, maxDraft = vessel.llSummer, dens = vessel.refDens, dwaMode = "seall"),
                LoadablePortInput(name = "Port C (POD)", role = "disch", draftEnabled = false, maxDraft = vessel.llSummer, dens = vessel.refDens)
            )
        }

        val hEnArr = o.arr("holdEnabled", "hold_enabled")
        val holdEnabled = List(holdCount) { i ->
            val el = if (hEnArr != null && i < hEnArr.size()) hEnArr[i] else null
            if (el != null && el.isJsonPrimitive && el.asJsonPrimitive.isBoolean) el.asBoolean else true
        }
        val hSfArr = o.arr("holdSf", "hold_sf")
        val holdSf = List(holdCount) { i ->
            val el = if (hSfArr != null && i < hSfArr.size()) hSfArr[i] else null
            parseFlexDouble(el)?.takeIf { it > 0.0 } ?: commonSf
        }

        val sfMode = if (o.str("sfMode", "sf_mode") == "perhold") "perhold" else "common"
        val sfUnit = when (o.str("sfUnit", "sf_unit")) {
            "ft3lt" -> "ft3lt"
            "dens" -> "dens"
            else -> "m3mt"
        }
        val marginMode = if (o.str("marginMode", "margin_mode") == "pct") "pct" else "mt"

        return LoadableRequest(
            reserveDays = o.dbl("reserveDays", "reserve_days") ?: 0.0,
            robHsfo = o.dbl("robHsfo", "rob_hsfo") ?: 0.0,
            robVlsfo = o.dbl("robVlsfo", "rob_vlsfo") ?: 0.0,
            robMgo = o.dbl("robMgo", "rob_mgo") ?: 0.0,
            robFw = o.dbl("robFw", "rob_fw") ?: 0.0,
            robBw = o.dbl("robBw", "rob_bw") ?: 0.0,
            robLo = o.dbl("robLo", "rob_lo") ?: 0.0,
            robOther = o.dbl("robOther", "rob_other") ?: 0.0,
            ports = ports,
            cubicEnabled = o.bool("cubicEnabled", "cubic_enabled", default = true),
            sfMode = sfMode,
            sfUnit = sfUnit,
            commonSf = commonSf,
            holdSf = holdSf,
            holdEnabled = holdEnabled,
            brokenStowPct = o.dbl("brokenStowPct", "broken_stow_pct") ?: 0.0,
            marginMode = marginMode,
            marginVal = o.dbl("marginVal", "margin_val") ?: 0.0
        )
    }

    private fun parseLoadablePort(p: JsonObject, idx: Int, vessel: VesselParticulars): LoadablePortInput {
        val letter = ('A' + (idx % 26))
        val role = when (p.str("role", default = "pass")) {
            "load", "load_fixed", "pass", "disch" -> p.str("role")
            else -> "pass"
        }
        val rObj = p.obj("rates")
        val rates = if (rObj != null) {
            LegConsumptionRates(
                outHsfo = rObj.dbl("outHsfo", "out_hsfo") ?: 0.0,
                outVlsfo = rObj.dbl("outVlsfo", "out_vlsfo") ?: 0.0,
                outMgo = rObj.dbl("outMgo", "out_mgo") ?: 0.0,
                outFw = rObj.dbl("outFw", "out_fw") ?: 0.0,
                madeOutFw = rObj.dbl("madeOutFw", "made_out_fw") ?: 0.0,
                ecaHsfo = rObj.dbl("ecaHsfo", "eca_hsfo") ?: 0.0,
                ecaVlsfo = rObj.dbl("ecaVlsfo", "eca_vlsfo") ?: 0.0,
                ecaMgo = rObj.dbl("ecaMgo", "eca_mgo") ?: 0.0,
                ecaFw = rObj.dbl("ecaFw", "eca_fw") ?: 0.0,
                madeEcaFw = rObj.dbl("madeEcaFw", "made_eca_fw") ?: 0.0,
                portHsfo = rObj.dbl("portHsfo", "port_hsfo") ?: 0.0,
                portVlsfo = rObj.dbl("portVlsfo", "port_vlsfo") ?: 0.0,
                portMgo = rObj.dbl("portMgo", "port_mgo") ?: 0.0,
                portFw = rObj.dbl("portFw", "port_fw") ?: 0.0,
                madePortFw = rObj.dbl("madePortFw", "made_port_fw") ?: 0.0
            )
        } else {
            LegConsumptionRates()
        }

        val ovMap = mutableMapOf<String, Double>()
        val ovObj = p.obj("robOv", "rob_overrides", "robOverrides")
        ovObj?.entrySet()?.forEach { (k, v) ->
            parseFlexDouble(v)?.let { ovMap[k] = it }
        }

        val dwaMode = if (p.str("dwaMode", "dwa_mode") == "seall") "seall" else "berth"

        return LoadablePortInput(
            name = p.str("name", default = "Port $letter").ifBlank { "Port $letter" },
            role = role,
            fixedCargo = p.dbl("fixedCargo", "fixed_cargo") ?: 0.0,
            distOut = p.dbl("distOut", "dist_out") ?: 0.0,
            distEca = p.dbl("distEca", "dist_eca") ?: 0.0,
            spdOut = p.dbl("spdOut", "spd_out") ?: 12.5,
            spdIn = p.dbl("spdIn", "spd_in") ?: 11.5,
            rates = rates,
            inportDays = p.dbl("inportDays", "inport_days") ?: 0.0,
            bunkHsfo = p.dbl("bunkHsfo", "bunk_hsfo") ?: 0.0,
            bunkVlsfo = p.dbl("bunkVlsfo", "bunk_vlsfo") ?: 0.0,
            bunkMgo = p.dbl("bunkMgo", "bunk_mgo") ?: 0.0,
            supplyFw = p.dbl("supplyFw", "supply_fw") ?: 0.0,
            arrBw = p.dbl("arrBw", "arr_bw"),
            depBw = p.dbl("depBw", "dep_bw"),
            arrLo = p.dbl("arrLo", "arr_lo"),
            depLo = p.dbl("depLo", "dep_lo"),
            arrOther = p.dbl("arrOther", "arr_other"),
            depOther = p.dbl("depOther", "dep_other"),
            robOverrides = ovMap,
            draftEnabled = p.bool("draftEnabled", "draft_enabled", default = false),
            maxDraft = p.dbl("maxDraft", "max_draft"),
            dens = p.dbl("dens") ?: vessel.refDens,
            dwaMode = dwaMode,
            sag = p.dbl("sag") ?: 0.0
        )
    }

    private fun parseSavedSurveysArray(arr: JsonArray?): List<SavedSurveyRecord> {
        if (arr == null) return emptyList()
        val out = mutableListOf<SavedSurveyRecord>()
        for (el in arr) {
            if (!el.isJsonObject) continue
            val o = el.asJsonObject
            val snap = o.obj("snapshot")
            val svArr = snap?.arr("surveys") ?: o.arr("surveys") ?: continue
            val surveys = parseSurveysArray(svArr, 1.025)
            val id = o.str("id").ifBlank { UUID.randomUUID().toString() }
            val title = o.str("title", "name", default = "Saved Survey")
            val vesselName = o.str("vesselName", "vessel_name")
            val imo = o.str("imo")
            val pol = snap?.str("v_pol")?.ifBlank { null } ?: o.str("pol")
            val pod = snap?.str("v_pod")?.ifBlank { null } ?: o.str("pod")
            val cargoDesc = snap?.str("v_cargoDesc")?.ifBlank { null } ?: o.str("cargoDesc", "cargo_desc")
            val targetCargo = snap?.dbl("v_targetCargo") ?: o.dbl("targetCargo", "target_cargo")
            val loadedCargo = o.dbl("cargoLoaded", "loadedCargoMt", "loaded_cargo_mt")
            val comparePair = (snap?.str("comparePair") ?: o.str("comparePair", default = "0-2")).let { if (it == "0-1") "0-1" else "0-2" }
            val remark = snap?.str("sv_remark") ?: o.str("reportRemark", "sv_remark")
            val savedAt = o.str("savedAt", "saved_at")
            out.add(
                SavedSurveyRecord(
                    id = id,
                    name = title,
                    savedAt = savedAt,
                    vesselName = vesselName,
                    imo = imo,
                    pol = pol,
                    pod = pod,
                    cargoDesc = cargoDesc,
                    targetCargo = targetCargo,
                    loadedCargoMt = loadedCargo,
                    comparePair = comparePair,
                    reportRemark = remark,
                    surveys = surveys
                )
            )
        }
        return out
    }

    private fun parseIntList(arr: JsonArray?): List<Int> {
        if (arr == null) return emptyList()
        return arr.mapNotNull { parseFlexDouble(it)?.toInt() }
    }

    private fun cleanHoldIdxList(arr: JsonArray?, limit: Int, holdCount: Int, fallback: List<Int>): List<Int> {
        val uniq = parseIntList(arr).filter { it in 0 until holdCount }.distinct()
        return if (uniq.size == limit) uniq else fallback
    }

    private fun syncSeq(sel: List<Int>, rawSeq: List<Int>): List<Int> {
        val out = rawSeq.filter { sel.contains(it) }.distinct().toMutableList()
        sel.forEach { if (!out.contains(it)) out.add(it) }
        return out
    }

    // ==================== COMPATIBLE LEGACY EXPORT (WORKS IN BOTH ANDROID & WEB/PWA) ====================
    private fun numStr(v: Double?): String {
        if (v == null || !v.isFinite()) return ""
        return if (v == kotlin.math.floor(v) && kotlin.math.abs(v) < 1e12) {
            v.toLong().toString()
        } else {
            v.toString()
        }
    }

    fun buildLegacyVesselPayloadMap(state: ParsedVesselState, exportedAtIso: String): Map<String, Any?> {
        val v = state.vessel
        val tr = state.trimmingRequest
        val ld = state.loadableRequest
        val reportView = if (state.reportIsCompare) "compare" else state.reportSingleStageIdx.toString()
        return linkedMapOf(
            "format" to "cargo-trimming-vessel",
            "version" to 1,
            "exportedAt" to exportedAtIso,
            "vessel" to linkedMapOf(
                "v_name" to v.name,
                "v_imo" to v.imo,
                "v_flag" to v.flag,
                "v_pol" to v.pol,
                "v_pod" to v.pod,
                "v_cargoDesc" to v.cargoDesc,
                "holdCount" to v.holds.size,
                "s_lbp" to numStr(v.lbp),
                "v_refDens" to numStr(v.refDens),
                "v_lightship" to numStr(v.lightship),
                "v_constant" to numStr(v.constant),
                "v_keel" to numStr(v.keelThickness),
                "v_targetCargo" to numStr(v.targetCargo),
                "v_llSummer" to numStr(v.llSummer),
                "v_llTropical" to numStr(v.llTropical),
                "v_llWinter" to numStr(v.llWinter),
                "v_fwa" to numStr(v.fwaMm),
                "v_maxFwCap" to numStr(v.maxFwCap),
                "s_tableUnit" to numStr(v.tableUnitMt),
                "s_tableDimUnit" to state.tableDimUnit,
                "lcfKeepAp" to v.lcfKeepAp,
                "marks" to linkedMapOf(
                    "aA" to numStr(v.marks.aftA),
                    "mA" to numStr(v.marks.midA),
                    "fA" to numStr(v.marks.fwdA),
                    "aB" to numStr(v.marks.aftB),
                    "mB" to numStr(v.marks.midB),
                    "fB" to numStr(v.marks.fwdB),
                    "lbmA" to numStr(v.marks.lbmA),
                    "lbmB" to numStr(v.marks.lbmB)
                ),
                "holds" to v.holds.map { h ->
                    linkedMapOf("id" to h.id, "name" to h.name, "lcg" to numStr(h.lcg), "cap" to numStr(h.capM3))
                },
                "hydrostatics" to v.hydrostatics.map { r ->
                    linkedMapOf(
                        "draft" to numStr(r.draft),
                        "disp" to numStr(r.disp),
                        "tpc" to numStr(r.tpc),
                        "mtc" to numStr(r.mtc),
                        "lcf" to numStr(r.lcf)
                    )
                }
            ),
            "surveys" to state.surveys.map { sv ->
                val mh = sv.manualHydro
                linkedMapOf(
                    "date" to sv.date,
                    "ap" to numStr(sv.ap),
                    "as" to numStr(sv.aftStbd),
                    "mp" to numStr(sv.mp),
                    "ms" to numStr(sv.ms),
                    "fp" to numStr(sv.fp),
                    "fs" to numStr(sv.fs),
                    "ab" to linkedMapOf("aft" to sv.aftMark, "mid" to sv.midMark, "fwd" to sv.fwdMark),
                    "hydroMode" to sv.hydroMode,
                    "mDraftLo" to numStr(mh.draftLo),
                    "mDraftHi" to numStr(mh.draftHi),
                    "mDispLo" to numStr(mh.dispLo),
                    "mDispHi" to numStr(mh.dispHi),
                    "mTpcLo" to numStr(mh.tpcLo),
                    "mTpcHi" to numStr(mh.tpcHi),
                    "mLcfLo" to numStr(mh.lcfLo),
                    "mLcfHi" to numStr(mh.lcfHi),
                    "mLcfType" to mh.lcfType,
                    "mLcaConfirmed" to if (mh.lcaConfirmed) "1" else "",
                    "mLcaDismissed" to if (mh.lcaDismissed) "1" else "",
                    "mMctP_dLo" to numStr(mh.mctPDLo),
                    "mMctP_vLo" to numStr(mh.mctPVLo),
                    "mMctP_dHi" to numStr(mh.mctPDHi),
                    "mMctP_vHi" to numStr(mh.mctPVHi),
                    "mMctM_dLo" to numStr(mh.mctMDLo),
                    "mMctM_vLo" to numStr(mh.mctMVLo),
                    "mMctM_dHi" to numStr(mh.mctMDHi),
                    "mMctM_vHi" to numStr(mh.mctMVHi),
                    "mDisp" to numStr(mh.legacyDisp),
                    "mTpc" to numStr(mh.legacyTpc),
                    "mLcf" to numStr(mh.legacyLcf),
                    "mMctM" to numStr(mh.legacyMctM),
                    "mMctP" to numStr(mh.legacyMctP),
                    "dens" to numStr(sv.dockDens),
                    "bw" to numStr(sv.deductibles.bw),
                    "fw" to numStr(sv.deductibles.fw),
                    "hsfo" to numStr(sv.deductibles.hsfo),
                    "vlsfo" to numStr(sv.deductibles.vlsfo),
                    "lsmgo" to numStr(sv.deductibles.lsmgo),
                    "lo" to numStr(sv.deductibles.lo),
                    "other" to numStr(sv.deductibles.other)
                )
            },
            "report" to linkedMapOf(
                "reportView" to reportView,
                "comparePair" to state.comparePair,
                "signatures" to state.signatures.map { s ->
                    linkedMapOf("pos" to s.pos, "enabled" to s.enabled, "label" to s.label, "name" to s.name)
                },
                "sv_remark" to state.reportRemark
            ),
            "trimming" to linkedMapOf(
                "trimMode" to tr.mode,
                "lu_draft" to numStr(state.tableLookupDraft),
                "cargoSource" to tr.cargoSource,
                "tr_manualW" to numStr(tr.manualCargoMt),
                "tr_maxDm" to numStr(tr.maxMidDraftM),
                "tr_maxCap" to if (tr.maxDraftCapMode == "bl") "bl" else "maxdraft",
                "tr_da" to numStr(tr.initialAft),
                "tr_dm" to numStr(tr.initialMid),
                "tr_df" to numStr(tr.initialFwd),
                "tr_reqTrim" to numStr(tr.reqTrimValue),
                "tr_reqDir" to tr.reqTrimDir,
                "sel2" to state.sel2,
                "seq2" to state.seq2,
                "sel3" to state.sel3,
                "seq3" to state.seq3,
                "h3_constraint" to tr.constraint3h,
                "h3_fixedSlot" to tr.fixedSlot,
                "h3_fixedW" to numStr(tr.fixedWeightMt),
                "h3_ratioPair" to "${tr.ratioSlotA}-${tr.ratioSlotB}",
                "h3_ratioA" to numStr(tr.ratioA),
                "h3_ratioB" to numStr(tr.ratioB)
            ),
            "loadable" to linkedMapOf(
                "reserveDays" to numStr(ld.reserveDays),
                "robHsfo" to numStr(ld.robHsfo),
                "robVlsfo" to numStr(ld.robVlsfo),
                "robMgo" to numStr(ld.robMgo),
                "robFw" to numStr(ld.robFw),
                "robBw" to numStr(ld.robBw),
                "robLo" to numStr(ld.robLo),
                "robOther" to numStr(ld.robOther),
                "cubicEnabled" to ld.cubicEnabled,
                "sfMode" to ld.sfMode,
                "sfUnit" to ld.sfUnit,
                "commonSf" to numStr(ld.commonSf),
                "brokenStowPct" to numStr(ld.brokenStowPct),
                "holdEnabled" to ld.holdEnabled,
                "holdSf" to ld.holdSf.map { numStr(it) },
                "marginMode" to ld.marginMode,
                "marginVal" to numStr(ld.marginVal),
                "ports" to ld.ports.map { p ->
                    val r = p.rates
                    linkedMapOf(
                        "name" to p.name,
                        "role" to p.role,
                        "fixedCargo" to numStr(p.fixedCargo),
                        "distOut" to numStr(p.distOut),
                        "distEca" to numStr(p.distEca),
                        "spdOut" to numStr(p.spdOut),
                        "spdIn" to numStr(p.spdIn),
                        "inportDays" to numStr(p.inportDays),
                        "bunkHsfo" to numStr(p.bunkHsfo),
                        "bunkVlsfo" to numStr(p.bunkVlsfo),
                        "bunkMgo" to numStr(p.bunkMgo),
                        "supplyFw" to numStr(p.supplyFw),
                        "arrBw" to numStr(p.arrBw),
                        "depBw" to numStr(p.depBw),
                        "arrLo" to numStr(p.arrLo),
                        "depLo" to numStr(p.depLo),
                        "arrOther" to numStr(p.arrOther),
                        "depOther" to numStr(p.depOther),
                        "draftEnabled" to p.draftEnabled,
                        "maxDraft" to numStr(p.maxDraft),
                        "dens" to numStr(p.dens),
                        "dwaMode" to p.dwaMode,
                        "sag" to numStr(p.sag),
                        "robOv" to p.robOverrides.mapValues { (_, dv) -> numStr(dv) },
                        "rates" to linkedMapOf(
                            "outHsfo" to numStr(r.outHsfo),
                            "outVlsfo" to numStr(r.outVlsfo),
                            "outMgo" to numStr(r.outMgo),
                            "outFw" to numStr(r.outFw),
                            "madeOutFw" to numStr(r.madeOutFw),
                            "ecaHsfo" to numStr(r.ecaHsfo),
                            "ecaVlsfo" to numStr(r.ecaVlsfo),
                            "ecaMgo" to numStr(r.ecaMgo),
                            "ecaFw" to numStr(r.ecaFw),
                            "madeEcaFw" to numStr(r.madeEcaFw),
                            "portHsfo" to numStr(r.portHsfo),
                            "portVlsfo" to numStr(r.portVlsfo),
                            "portMgo" to numStr(r.portMgo),
                            "portFw" to numStr(r.portFw),
                            "madePortFw" to numStr(r.madePortFw)
                        )
                    )
                }
            )
        )
    }

    fun exportVesselJson(state: ParsedVesselState, exportedAtIso: String): String =
        prettyGson.toJson(buildLegacyVesselPayloadMap(state, exportedAtIso))

    fun exportFleetJson(
        activeId: String,
        vessels: List<ParsedVesselState>,
        savedSurveys: List<SavedSurveyRecord>,
        exportedAtIso: String
    ): String {
        val payload = linkedMapOf(
            "format" to "cargo-trimming-fleet",
            "version" to 2,
            "exportedAt" to exportedAtIso,
            "activeId" to activeId,
            "vessels" to vessels.map { st ->
                linkedMapOf(
                    "id" to (st.id ?: UUID.randomUUID().toString()),
                    "updatedAt" to st.updatedAt.ifBlank { exportedAtIso },
                    "data" to buildLegacyVesselPayloadMap(st, exportedAtIso)
                )
            },
            "savedSurveys" to savedSurveys.map { rec ->
                linkedMapOf(
                    "id" to rec.id,
                    "title" to rec.name,
                    "savedAt" to rec.savedAt,
                    "vesselName" to rec.vesselName,
                    "imo" to rec.imo,
                    "pol" to rec.pol,
                    "pod" to rec.pod,
                    "cargoDesc" to rec.cargoDesc,
                    "surveyDate" to (rec.surveys.getOrNull(2)?.date ?: ""),
                    "cargoLoaded" to rec.loadedCargoMt,
                    "snapshot" to linkedMapOf(
                        "v_pol" to rec.pol,
                        "v_pod" to rec.pod,
                        "v_cargoDesc" to rec.cargoDesc,
                        "v_targetCargo" to numStr(rec.targetCargo),
                        "sv_remark" to rec.reportRemark,
                        "comparePair" to rec.comparePair,
                        "reportView" to "compare",
                        "surveys" to rec.surveys.map { sv ->
                            linkedMapOf(
                                "date" to sv.date,
                                "ap" to numStr(sv.ap),
                                "as" to numStr(sv.aftStbd),
                                "mp" to numStr(sv.mp),
                                "ms" to numStr(sv.ms),
                                "fp" to numStr(sv.fp),
                                "fs" to numStr(sv.fs),
                                "ab" to linkedMapOf("aft" to sv.aftMark, "mid" to sv.midMark, "fwd" to sv.fwdMark),
                                "hydroMode" to sv.hydroMode,
                                "dens" to numStr(sv.dockDens),
                                "bw" to numStr(sv.deductibles.bw),
                                "fw" to numStr(sv.deductibles.fw),
                                "hsfo" to numStr(sv.deductibles.hsfo),
                                "vlsfo" to numStr(sv.deductibles.vlsfo),
                                "lsmgo" to numStr(sv.deductibles.lsmgo),
                                "lo" to numStr(sv.deductibles.lo),
                                "other" to numStr(sv.deductibles.other)
                            )
                        }
                    )
                )
            }
        )
        return prettyGson.toJson(payload)
    }
}
