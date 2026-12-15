package com.maritime.cargotrimming.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.maritime.cargotrimming.engine.MaritimeEngine
import com.maritime.cargotrimming.i18n.AppLang
import com.maritime.cargotrimming.model.AllSurveysResult
import com.maritime.cargotrimming.model.LoadablePortInput
import com.maritime.cargotrimming.model.LoadableRequest
import com.maritime.cargotrimming.model.LoadableResult
import com.maritime.cargotrimming.model.SurveyPdfReport
import com.maritime.cargotrimming.model.SurveyStageInput
import com.maritime.cargotrimming.model.TrimmingRequest
import com.maritime.cargotrimming.model.TrimmingResult
import com.maritime.cargotrimming.model.TrimmingTable
import com.maritime.cargotrimming.model.VesselParticulars
import com.maritime.cargotrimming.model.VesselPresetBundle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class PersistedAppState(
    val vessel: VesselParticulars = VesselParticulars(),
    val surveys: List<SurveyStageInput> = listOf(SurveyStageInput(), SurveyStageInput(), SurveyStageInput()),
    val comparePair: String = "0-2",
    val trimmingRequest: TrimmingRequest = TrimmingRequest(),
    val loadableRequest: LoadableRequest = LoadableRequest(),
    val reportIsCompare: Boolean = true,
    val reportSingleStageIdx: Int = 2,
    val reportRemark: String = "",
    val lang: AppLang = AppLang.EN,
    val isDark: Boolean = false
)

data class AppUiState(
    val activeTab: Int = 0,
    val activeSurveyStage: Int = 2,
    val vessel: VesselParticulars = VesselParticulars(),
    val surveys: List<SurveyStageInput> = listOf(SurveyStageInput(), SurveyStageInput(), SurveyStageInput()),
    val comparePair: String = "0-2",
    val surveyResult: AllSurveysResult = AllSurveysResult(),
    val trimmingRequest: TrimmingRequest = TrimmingRequest(),
    val trimmingResult: TrimmingResult = TrimmingResult(),
    val activePourStageIdx: Int = 0,
    val trimmingTable: TrimmingTable? = null,
    val loadableRequest: LoadableRequest = LoadableRequest(),
    val loadableResult: LoadableResult = LoadableResult(),
    val reportIsCompare: Boolean = true,
    val reportSingleStageIdx: Int = 2,
    val reportRemark: String = "",
    val reportModel: SurveyPdfReport = SurveyPdfReport(),
    val reportJson: String = "",
    val lang: AppLang = AppLang.EN,
    val isDark: Boolean = false,
    val editVesselOpen: Boolean = false,
    val engineVersion: String = "4.0.0",
    val statusBanner: String? = null
)

class MaritimeViewModel(application: Application) : AndroidViewModel(application) {
    private val stateFile = File(application.filesDir, "maritime_native_state_v4.json")
    private val _ui = MutableStateFlow(AppUiState())
    val ui: StateFlow<AppUiState> = _ui.asStateFlow()

    init {
        val loaded = loadPersistedOrDefault()
        recomputeAll(
            base = _ui.value.copy(
                vessel = loaded.vessel,
                surveys = loaded.surveys,
                comparePair = loaded.comparePair,
                trimmingRequest = loaded.trimmingRequest,
                loadableRequest = loaded.loadableRequest,
                reportIsCompare = loaded.reportIsCompare,
                reportSingleStageIdx = loaded.reportSingleStageIdx,
                reportRemark = loaded.reportRemark,
                lang = loaded.lang,
                isDark = loaded.isDark,
                engineVersion = runCatching { MaritimeEngine.engineVersion() }.getOrDefault("4.0.0")
            ),
            persist = false
        )
    }

    private fun loadPersistedOrDefault(): PersistedAppState {
        if (stateFile.exists()) {
            runCatching {
                val raw = stateFile.readText(Charsets.UTF_8)
                val parsed = MaritimeEngine.gson.fromJson(raw, PersistedAppState::class.java)
                if (parsed != null && parsed.vessel.holds.size >= 2 && parsed.surveys.size == 3) {
                    return parsed
                }
            }
        }
        return fromPreset(MaritimeEngine.loadVesselPreset(9), AppLang.EN, false)
    }

    private fun fromPreset(
        bundle: VesselPresetBundle,
        lang: AppLang,
        isDark: Boolean
    ): PersistedAppState {
        val fin = bundle.surveys.getOrNull(2) ?: SurveyStageInput()
        val da = ((fin.ap ?: 17.5) + (fin.aftStbd ?: 17.5)) / 2.0
        val dm = ((fin.mp ?: 17.2) + (fin.ms ?: 17.2)) / 2.0
        val df = ((fin.fp ?: 16.8) + (fin.fs ?: 16.8)) / 2.0
        return PersistedAppState(
            vessel = bundle.vessel,
            surveys = bundle.surveys,
            comparePair = "0-2",
            trimmingRequest = TrimmingRequest(
                mode = 2,
                cargoSource = "auto",
                manualCargoMt = 4000.0,
                maxMidDraftM = bundle.vessel.llSummer ?: (dm + 0.6),
                initialAft = da,
                initialMid = dm,
                initialFwd = df,
                reqTrimValue = 0.40,
                reqTrimDir = "STERN",
                selectedHolds = bundle.defaultSel2,
                pouringSequence = bundle.defaultSel2,
                dockDens = fin.dockDens ?: bundle.vessel.refDens,
                dockDensSource = "Final Survey"
            ),
            loadableRequest = bundle.loadable,
            lang = lang,
            isDark = isDark
        )
    }

    private fun persistState(st: AppUiState) {
        runCatching {
            val snap = PersistedAppState(
                vessel = st.vessel,
                surveys = st.surveys,
                comparePair = st.comparePair,
                trimmingRequest = st.trimmingRequest,
                loadableRequest = st.loadableRequest,
                reportIsCompare = st.reportIsCompare,
                reportSingleStageIdx = st.reportSingleStageIdx,
                reportRemark = st.reportRemark,
                lang = st.lang,
                isDark = st.isDark
            )
            stateFile.writeText(MaritimeEngine.gson.toJson(snap), Charsets.UTF_8)
        }
    }

    private fun recomputeAll(base: AppUiState, persist: Boolean = true) {
        val surveyRes = runCatching {
            MaritimeEngine.computeAllSurveys(base.vessel, base.surveys, base.comparePair)
        }.getOrElse { AllSurveysResult() }

        val activeStage = surveyRes.stageAt(surveyRes.activeStageForTrim)
        val trimDens = if (activeStage.valid && activeStage.dockDens > 0.0) {
            activeStage.dockDens
        } else {
            base.vessel.refDens
        }
        val trimReq = base.trimmingRequest.copy(
            dockDens = trimDens,
            blRemainingMt = surveyRes.remainingCargo,
            isDischarging = surveyRes.isDischarging
        )
        val trimRes = runCatching {
            MaritimeEngine.solveTrimming(base.vessel, trimReq)
        }.getOrElse { TrimmingResult(valid = false, error = it.message) }

        val table = MaritimeEngine.buildTrimmingTable(base.vessel)
        val loadableRes = runCatching {
            MaritimeEngine.computeLoadable(base.vessel, base.loadableRequest)
        }.getOrElse { LoadableResult(valid = false, error = it.message) }

        val (reportModel, reportJson) = runCatching {
            MaritimeEngine.buildSurveyReport(
                vessel = base.vessel,
                surveys = base.surveys,
                comparePair = base.comparePair,
                isCompare = base.reportIsCompare,
                singleStageIdx = base.reportSingleStageIdx,
                remark = base.reportRemark,
                langCode = base.lang.code
            )
        }.getOrElse { SurveyPdfReport() to "{}" }

        val maxStage = (trimRes.pouringStages.size - 1).coerceAtLeast(0)
        val updated = base.copy(
            surveyResult = surveyRes,
            trimmingRequest = trimReq,
            trimmingResult = trimRes,
            activePourStageIdx = base.activePourStageIdx.coerceIn(0, maxStage),
            trimmingTable = table,
            loadableResult = loadableRes,
            reportModel = reportModel,
            reportJson = reportJson
        )
        _ui.value = updated
        if (persist) persistState(updated)
    }

    fun selectTab(tab: Int) {
        _ui.value = _ui.value.copy(activeTab = tab)
    }

    fun selectSurveyStage(stage: Int) {
        _ui.value = _ui.value.copy(activeSurveyStage = stage.coerceIn(0, 2))
    }

    fun toggleLanguage() {
        val next = _ui.value.lang.toggle()
        recomputeAll(_ui.value.copy(lang = next))
    }

    fun toggleTheme() {
        val next = !_ui.value.isDark
        val updated = _ui.value.copy(isDark = next)
        _ui.value = updated
        persistState(updated)
    }

    fun setEditVesselOpen(open: Boolean) {
        _ui.value = _ui.value.copy(editVesselOpen = open)
    }

    fun clearStatusBanner() {
        _ui.value = _ui.value.copy(statusBanner = null)
    }

    fun updateSurveyStage(index: Int, transform: (SurveyStageInput) -> SurveyStageInput) {
        val list = _ui.value.surveys.toMutableList()
        if (index in list.indices) {
            list[index] = transform(list[index])
            recomputeAll(_ui.value.copy(surveys = list))
        }
    }

    fun updateComparePair(pair: String) {
        recomputeAll(_ui.value.copy(comparePair = pair))
    }

    fun updateTrimming(transform: (TrimmingRequest) -> TrimmingRequest) {
        val next = transform(_ui.value.trimmingRequest)
        recomputeAll(_ui.value.copy(trimmingRequest = next))
    }

    fun setActivePourStage(idx: Int) {
        _ui.value = _ui.value.copy(activePourStageIdx = idx)
    }

    fun syncTrimDraftsFromSurvey() {
        val st = _ui.value
        val active = st.surveyResult.stageAt(st.surveyResult.activeStageForTrim)
        val g = active.geom ?: return
        updateTrimming {
            it.copy(
                initialAft = g.aft,
                initialMid = g.mid,
                initialFwd = g.fwd
            )
        }
    }

    fun toggleHoldSelectionForTrim(holdIdx: Int) {
        val req = _ui.value.trimmingRequest
        val mode = req.mode
        val cur = req.selectedHolds.toMutableList()
        if (cur.contains(holdIdx)) {
            cur.remove(holdIdx)
        } else if (cur.size < mode) {
            cur.add(holdIdx)
        }
        cur.sort()
        val seq = req.pouringSequence.filter { cur.contains(it) }.toMutableList()
        cur.forEach { if (!seq.contains(it)) seq.add(it) }
        updateTrimming { it.copy(selectedHolds = cur, pouringSequence = seq) }
    }

    fun swapPouringSequence() {
        val seq = _ui.value.trimmingRequest.pouringSequence.reversed()
        updateTrimming { it.copy(pouringSequence = seq) }
    }

    fun updateLoadable(transform: (LoadableRequest) -> LoadableRequest) {
        recomputeAll(_ui.value.copy(loadableRequest = transform(_ui.value.loadableRequest)))
    }

    fun autoFillMinStartRob() {
        val reqRob = _ui.value.loadableResult.reqStartRob
        updateLoadable {
            it.copy(
                robHsfo = kotlin.math.ceil(reqRob.hsfo * 10.0) / 10.0,
                robVlsfo = kotlin.math.ceil(reqRob.vlsfo * 10.0) / 10.0,
                robMgo = kotlin.math.ceil(reqRob.mgo * 10.0) / 10.0,
                robFw = kotlin.math.ceil(reqRob.fw * 10.0) / 10.0
            )
        }
    }

    fun addLoadablePort() {
        val cur = _ui.value.loadableRequest.ports
        val letter = ('A' + (cur.size % 26))
        val newPort = LoadablePortInput(
            name = "Port $letter",
            role = "pass",
            distOut = 500.0,
            spdOut = 12.5,
            spdIn = 11.5,
            inportDays = 2.0,
            draftEnabled = false,
            maxDraft = _ui.value.vessel.llSummer,
            dens = _ui.value.vessel.refDens
        )
        updateLoadable { it.copy(ports = cur + newPort) }
    }

    fun removeLoadablePort(index: Int) {
        val cur = _ui.value.loadableRequest.ports
        if (cur.size <= 2 || index !in cur.indices) return
        updateLoadable { it.copy(ports = cur.filterIndexed { i, _ -> i != index }) }
    }

    fun updateReportSettings(isCompare: Boolean? = null, singleIdx: Int? = null, remark: String? = null) {
        recomputeAll(
            _ui.value.copy(
                reportIsCompare = isCompare ?: _ui.value.reportIsCompare,
                reportSingleStageIdx = singleIdx ?: _ui.value.reportSingleStageIdx,
                reportRemark = remark ?: _ui.value.reportRemark
            )
        )
    }

    fun updateVessel(transform: (VesselParticulars) -> VesselParticulars) {
        val nextVessel = transform(_ui.value.vessel)
        val n = nextVessel.holds.size
        val sel2 = _ui.value.trimmingRequest.selectedHolds.filter { it < n }.ifEmpty {
            listOf(0, (n - 1).coerceAtLeast(1))
        }
        val ld = _ui.value.loadableRequest
        val holdEnabled = List(n) { ld.holdEnabled.getOrElse(it) { true } }
        val holdSf = List(n) { ld.holdSf.getOrElse(it) { ld.commonSf } }
        recomputeAll(
            _ui.value.copy(
                vessel = nextVessel,
                trimmingRequest = _ui.value.trimmingRequest.copy(
                    selectedHolds = sel2,
                    pouringSequence = sel2
                ),
                loadableRequest = ld.copy(holdEnabled = holdEnabled, holdSf = holdSf)
            )
        )
    }

    fun loadPreset(holdCount: Int) {
        val bundle = MaritimeEngine.loadVesselPreset(holdCount)
        val persisted = fromPreset(bundle, _ui.value.lang, _ui.value.isDark)
        recomputeAll(
            _ui.value.copy(
                vessel = persisted.vessel,
                surveys = persisted.surveys,
                comparePair = persisted.comparePair,
                trimmingRequest = persisted.trimmingRequest,
                loadableRequest = persisted.loadableRequest,
                statusBanner = "Loaded ${bundle.vessel.name} (${holdCount}-Hold)"
            )
        )
    }

    fun loadMvMeridianDemo() {
        val bundle = MaritimeEngine.loadMvMeridianDemo()
        val persisted = fromPreset(bundle, _ui.value.lang, _ui.value.isDark)
        recomputeAll(
            _ui.value.copy(
                activeTab = 4,
                vessel = persisted.vessel,
                surveys = persisted.surveys,
                comparePair = "0-2",
                reportIsCompare = true,
                trimmingRequest = persisted.trimmingRequest,
                loadableRequest = persisted.loadableRequest,
                statusBanner = "Loaded MV Meridian Demo (9,800.92 mt)"
            )
        )
    }

    fun importHydroCsv(rawCsv: String): String {
        val preview = MaritimeEngine.previewCsv(rawCsv)
        if (!preview.valid) return preview.error ?: "Invalid CSV"
        val analysis = MaritimeEngine.analyzeCsv(
            rawText = rawCsv,
            hasHeader = preview.hasHeader,
            mapping = preview.guessedMapping,
            vesselLbp = _ui.value.vessel.lbp
        )
        val rows = analysis.convertedRows.ifEmpty { analysis.rawRows }
        if (rows.size < 2) return "Need at least 2 valid hydrostatic rows."
        updateVessel { it.copy(hydrostatics = rows) }
        _ui.value = _ui.value.copy(statusBanner = "Imported ${rows.size} rows • ${analysis.note}")
        return "Imported ${rows.size} hydrostatic rows."
    }

    fun exportVesselJson(): String {
        val st = _ui.value
        val snap = PersistedAppState(
            vessel = st.vessel,
            surveys = st.surveys,
            comparePair = st.comparePair,
            trimmingRequest = st.trimmingRequest,
            loadableRequest = st.loadableRequest,
            reportIsCompare = st.reportIsCompare,
            reportSingleStageIdx = st.reportSingleStageIdx,
            reportRemark = st.reportRemark,
            lang = st.lang,
            isDark = st.isDark
        )
        return MaritimeEngine.gson.toJson(snap)
    }

    fun importVesselJson(rawJson: String): String {
        return runCatching {
            val parsed = MaritimeEngine.gson.fromJson(rawJson, PersistedAppState::class.java)
            require(parsed != null && parsed.vessel.holds.size >= 2) { "Invalid vessel JSON" }
            recomputeAll(
                _ui.value.copy(
                    vessel = parsed.vessel,
                    surveys = if (parsed.surveys.size == 3) parsed.surveys else _ui.value.surveys,
                    comparePair = parsed.comparePair,
                    trimmingRequest = parsed.trimmingRequest,
                    loadableRequest = parsed.loadableRequest,
                    reportRemark = parsed.reportRemark,
                    statusBanner = "Imported ${parsed.vessel.name}"
                )
            )
            "Imported ${parsed.vessel.name}"
        }.getOrElse { "Import failed: ${it.message}" }
    }

    fun generatePlainTextReport(): String =
        runCatching { MaritimeEngine.formatReportText(_ui.value.reportJson) }.getOrDefault("")

    fun generatePdfBytes(): ByteArray =
        MaritimeEngine.renderSurveyPdfBytes(_ui.value.reportJson)
}
