package com.maritime.cargotrimming.engine

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import com.maritime.cargotrimming.ffi.analyzeHydroCsvJson
import com.maritime.cargotrimming.ffi.buildSurveyReportJson
import com.maritime.cargotrimming.ffi.buildTrimmingTableJson
import com.maritime.cargotrimming.ffi.computeAllSurveysJson
import com.maritime.cargotrimming.ffi.computeLoadableJson
import com.maritime.cargotrimming.ffi.formatSurveyReportText
import com.maritime.cargotrimming.ffi.generateHoldsJson
import com.maritime.cargotrimming.ffi.getMvMeridianDemoJson
import com.maritime.cargotrimming.ffi.getVesselPresetJson
import com.maritime.cargotrimming.ffi.lookupTrimTableAtDraftJson
import com.maritime.cargotrimming.ffi.maritimeEngineVersion
import com.maritime.cargotrimming.ffi.previewHydroCsvJson
import com.maritime.cargotrimming.ffi.renderSurveyPdfBytesFfi
import com.maritime.cargotrimming.ffi.solveCargoTrimmingJson
import com.maritime.cargotrimming.model.AllSurveysResult
import com.maritime.cargotrimming.model.CsvImportAnalysis
import com.maritime.cargotrimming.model.CsvMapping
import com.maritime.cargotrimming.model.CsvParsePreview
import com.maritime.cargotrimming.model.HoldSpec
import com.maritime.cargotrimming.model.LoadableRequest
import com.maritime.cargotrimming.model.LoadableResult
import com.maritime.cargotrimming.model.SurveyPdfReport
import com.maritime.cargotrimming.model.SurveyStageInput
import com.maritime.cargotrimming.model.TrimLookupResult
import com.maritime.cargotrimming.model.TrimmingRequest
import com.maritime.cargotrimming.model.TrimmingResult
import com.maritime.cargotrimming.model.TrimmingTable
import com.maritime.cargotrimming.model.VesselParticulars
import com.maritime.cargotrimming.model.VesselPresetBundle
import java.util.Locale

object MaritimeEngine {
    val gson: Gson = GsonBuilder()
        .serializeSpecialFloatingPointValues()
        .create()

    const val SAMPLE_1D_HYDRO_CSV: String =
        "Draft_m,Disp_mt,TPC,LCF_m,MTC\n" +
            "5.00,23800,51.20,-2.10,610.0\n" +
            "7.00,34360,54.20,-0.50,678.0\n" +
            "9.00,45430,56.40,0.90,736.0\n" +
            "11.00,56895,58.10,2.20,786.0\n" +
            "13.00,68670,59.60,3.40,834.0\n" +
            "13.50,71660,60.00,3.70,846.0"

    fun engineVersion(): String = maritimeEngineVersion()

    fun loadVesselPreset(holdCount: Int): VesselPresetBundle {
        val json = getVesselPresetJson(holdCount.coerceIn(2, 12).toUInt())
        return gson.fromJson(json, VesselPresetBundle::class.java)
    }

    fun loadMvMeridianDemo(): VesselPresetBundle {
        val json = getMvMeridianDemoJson()
        return gson.fromJson(json, VesselPresetBundle::class.java)
    }

    fun generateHolds(holdCount: Int, lbp: Double, defaultCapM3: Double): List<HoldSpec> {
        val json = generateHoldsJson(holdCount.coerceIn(2, 12).toUInt(), lbp, defaultCapM3)
        val type = object : TypeToken<List<HoldSpec>>() {}.type
        return gson.fromJson(json, type)
    }

    fun computeAllSurveys(
        vessel: VesselParticulars,
        surveys: List<SurveyStageInput>,
        comparePair: String
    ): AllSurveysResult {
        val payload = mapOf(
            "vessel" to vessel,
            "surveys" to listOf(
                surveys.getOrElse(0) { SurveyStageInput() },
                surveys.getOrElse(1) { SurveyStageInput() },
                surveys.getOrElse(2) { SurveyStageInput() }
            ),
            "compare_pair" to comparePair
        )
        val out = computeAllSurveysJson(gson.toJson(payload))
        return gson.fromJson(out, AllSurveysResult::class.java)
    }

    fun buildTrimmingTable(vessel: VesselParticulars): TrimmingTable? = try {
        val out = buildTrimmingTableJson(gson.toJson(vessel))
        gson.fromJson(out, TrimmingTable::class.java)
    } catch (_: Exception) {
        null
    }

    fun lookupTrimAtDraft(vessel: VesselParticulars, targetDraft: Double): TrimLookupResult? = try {
        val out = lookupTrimTableAtDraftJson(gson.toJson(vessel), targetDraft)
        gson.fromJson(out, TrimLookupResult::class.java)
    } catch (_: Exception) {
        null
    }

    fun solveTrimming(vessel: VesselParticulars, request: TrimmingRequest): TrimmingResult {
        val payload = mapOf("vessel" to vessel, "request" to request)
        val out = solveCargoTrimmingJson(gson.toJson(payload))
        return gson.fromJson(out, TrimmingResult::class.java)
    }

    fun computeLoadable(vessel: VesselParticulars, request: LoadableRequest): LoadableResult {
        val payload = mapOf("vessel" to vessel, "request" to request)
        val out = computeLoadableJson(gson.toJson(payload))
        return gson.fromJson(out, LoadableResult::class.java)
    }

    fun previewCsv(rawText: String): CsvParsePreview {
        val out = previewHydroCsvJson(rawText)
        return gson.fromJson(out, CsvParsePreview::class.java)
    }

    fun analyzeCsv(
        rawText: String,
        hasHeader: Boolean,
        mapping: CsvMapping,
        vesselLbp: Double?
    ): CsvImportAnalysis {
        val payload = mapOf(
            "raw_text" to rawText,
            "has_header" to hasHeader,
            "mapping" to mapping,
            "vessel_lbp" to vesselLbp
        )
        val out = analyzeHydroCsvJson(gson.toJson(payload))
        return gson.fromJson(out, CsvImportAnalysis::class.java)
    }

    fun buildSurveyReport(
        vessel: VesselParticulars,
        surveys: List<SurveyStageInput>,
        comparePair: String,
        isCompare: Boolean,
        singleStageIdx: Int,
        remark: String,
        langCode: String,
        signatures: List<com.maritime.cargotrimming.model.SurveyPdfSignature>? = null
    ): Pair<SurveyPdfReport, String> {
        val payload = buildMap<String, Any?> {
            put("vessel", vessel)
            put(
                "surveys",
                listOf(
                    surveys.getOrElse(0) { SurveyStageInput() },
                    surveys.getOrElse(1) { SurveyStageInput() },
                    surveys.getOrElse(2) { SurveyStageInput() }
                )
            )
            put("compare_pair", comparePair)
            put("is_compare", isCompare)
            put("single_stage_idx", singleStageIdx)
            put("remark", remark)
            put("lang", langCode)
            if (signatures != null) put("signatures", signatures)
        }
        val reportJson = buildSurveyReportJson(gson.toJson(payload))
        val report = gson.fromJson(reportJson, SurveyPdfReport::class.java)
        return report to reportJson
    }

    fun formatReportText(reportJson: String): String = formatSurveyReportText(reportJson)

    fun renderSurveyPdfBytes(reportJson: String): ByteArray = renderSurveyPdfBytesFfi(reportJson)

    fun formatTrimmingReportText(vesselName: String, req: TrimmingRequest, res: TrimmingResult): String {
        val sb = StringBuilder()
        sb.appendLine("=== ${res.mode}-HOLD CARGO TRIMMING ($vesselName) ===")
        sb.appendLine(
            String.format(
                Locale.US,
                "Cargo W: %.1f MT (%s) | Mid-QM %.3fm | MTC %.1f | TPC %.2f | LCF %+.2fm",
                res.totalCargoMt,
                req.cargoSource.uppercase(Locale.US),
                res.midQm,
                res.mtcEff,
                res.tpcEff,
                res.lcfMid
            )
        )
        if (res.constraintNote.isNotEmpty()) sb.appendLine("Constraint: ${res.constraintNote}")
        res.reqLcgMid?.let { sb.appendLine(String.format(Locale.US, "Required Cargo LCG: %+.3f m", it)) }
        sb.appendLine(
            "Allocation: " + res.allocations.joinToString(" | ") {
                String.format(Locale.US, "%s = %.1f MT (%.1f%%)", it.name, it.weightMt, it.sharePct)
            }
        )
        sb.appendLine("--- POURING SEQUENCE ---")
        res.pouringStages.forEach { st ->
            val hdr = if (st.step == 0) "Init" else String.format(Locale.US, "Step %d (+%.1ft %s)", st.step, st.weightMt, st.holdName ?: "")
            sb.appendLine(
                String.format(
                    Locale.US,
                    "%s: AFT %.2f | MID %.2f | FWD %.2f | QM %.2f | Trim %+.2fm",
                    hdr, st.da, st.dm, st.df, st.qm, st.trim
                )
            )
        }
        return sb.toString().trim()
    }

    fun formatLoadableReportText(vesselName: String, res: LoadableResult): String {
        val sb = StringBuilder()
        sb.appendLine("=== VOYAGE LOADABLE QUANTITY ($vesselName) ===")
        sb.appendLine(String.format(Locale.US, "Max Loadable Cargo: %,.1f MT", res.wLoadable))
        res.governing?.let { sb.appendLine("Governing Limit: ${it.label} (${it.detail})") }
        sb.appendLine(
            String.format(
                Locale.US,
                "Voyage Duration: Sea %.2fd + Port %.1fd = %.2fd | Dist %.0f + %.0f ECA NM",
                res.seaDays, res.inportDays, res.totalDays, res.totDistOut, res.totDistEca
            )
        )
        sb.appendLine(
            String.format(
                Locale.US,
                "Fuel Cons: HSFO %.1f | VLSFO %.1f | LSMGO %.1f mt | FW Net %+.1f mt",
                res.totHsfo, res.totVlsfo, res.totMgo, res.totFwNet
            )
        )
        sb.appendLine("--- PORT ITINERARY & ROB ---")
        res.portResults.forEach { pr ->
            sb.appendLine(
                String.format(
                    Locale.US,
                    "%s (%s): Arr ROB %.1f (D %.2fm) -> Dep ROB %.1f (D %.2fm) | Cargo %.1f mt",
                    pr.name,
                    pr.role.uppercase(Locale.US),
                    pr.arrRob.total,
                    pr.estArrDraft ?: 0.0,
                    pr.depRob.total,
                    pr.estDepDraft ?: 0.0,
                    pr.depCargo
                )
            )
        }
        return sb.toString().trim()
    }
}
