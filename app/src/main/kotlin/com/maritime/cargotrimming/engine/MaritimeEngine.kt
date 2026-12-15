package com.maritime.cargotrimming.engine

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.maritime.cargotrimming.ffi.analyzeHydroCsvJson
import com.maritime.cargotrimming.ffi.buildSurveyReportJson
import com.maritime.cargotrimming.ffi.buildTrimmingTableJson
import com.maritime.cargotrimming.ffi.computeAllSurveysJson
import com.maritime.cargotrimming.ffi.computeLoadableJson
import com.maritime.cargotrimming.ffi.formatSurveyReportText
import com.maritime.cargotrimming.ffi.getMvMeridianDemoJson
import com.maritime.cargotrimming.ffi.getVesselPresetJson
import com.maritime.cargotrimming.ffi.maritimeEngineVersion
import com.maritime.cargotrimming.ffi.previewHydroCsvJson
import com.maritime.cargotrimming.ffi.renderSurveyPdfBytesFfi
import com.maritime.cargotrimming.ffi.solveCargoTrimmingJson
import com.maritime.cargotrimming.model.AllSurveysResult
import com.maritime.cargotrimming.model.CsvImportAnalysis
import com.maritime.cargotrimming.model.CsvMapping
import com.maritime.cargotrimming.model.CsvParsePreview
import com.maritime.cargotrimming.model.LoadableRequest
import com.maritime.cargotrimming.model.LoadableResult
import com.maritime.cargotrimming.model.SurveyPdfReport
import com.maritime.cargotrimming.model.SurveyStageInput
import com.maritime.cargotrimming.model.TrimmingRequest
import com.maritime.cargotrimming.model.TrimmingResult
import com.maritime.cargotrimming.model.TrimmingTable
import com.maritime.cargotrimming.model.VesselParticulars
import com.maritime.cargotrimming.model.VesselPresetBundle

object MaritimeEngine {
    val gson: Gson = GsonBuilder()
        .serializeSpecialFloatingPointValues()
        .create()

    fun engineVersion(): String = maritimeEngineVersion()

    fun loadVesselPreset(holdCount: Int): VesselPresetBundle {
        val json = getVesselPresetJson(holdCount.coerceIn(2, 12).toUInt())
        return gson.fromJson(json, VesselPresetBundle::class.java)
    }

    fun loadMvMeridianDemo(): VesselPresetBundle {
        val json = getMvMeridianDemoJson()
        return gson.fromJson(json, VesselPresetBundle::class.java)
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
        langCode: String
    ): Pair<SurveyPdfReport, String> {
        val payload = mapOf(
            "vessel" to vessel,
            "surveys" to listOf(
                surveys.getOrElse(0) { SurveyStageInput() },
                surveys.getOrElse(1) { SurveyStageInput() },
                surveys.getOrElse(2) { SurveyStageInput() }
            ),
            "compare_pair" to comparePair,
            "is_compare" to isCompare,
            "single_stage_idx" to singleStageIdx,
            "remark" to remark,
            "lang" to langCode
        )
        val reportJson = buildSurveyReportJson(gson.toJson(payload))
        val report = gson.fromJson(reportJson, SurveyPdfReport::class.java)
        return report to reportJson
    }

    fun formatReportText(reportJson: String): String = formatSurveyReportText(reportJson)

    fun renderSurveyPdfBytes(reportJson: String): ByteArray = renderSurveyPdfBytesFfi(reportJson)
}
