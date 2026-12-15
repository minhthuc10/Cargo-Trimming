package com.maritime.cargotrimming.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.google.gson.reflect.TypeToken
import com.maritime.cargotrimming.engine.LegacyJsonCodec
import com.maritime.cargotrimming.engine.MaritimeEngine
import com.maritime.cargotrimming.engine.ParsedVesselState
import com.maritime.cargotrimming.i18n.AppLang
import com.maritime.cargotrimming.model.AllSurveysResult
import com.maritime.cargotrimming.model.CsvMapping
import com.maritime.cargotrimming.model.CsvMapperModalState
import com.maritime.cargotrimming.model.Deductibles
import com.maritime.cargotrimming.model.DraftMarksConfig
import com.maritime.cargotrimming.model.HydroRow
import com.maritime.cargotrimming.model.LegConsumptionRates
import com.maritime.cargotrimming.model.LoadablePortInput
import com.maritime.cargotrimming.model.LoadableRequest
import com.maritime.cargotrimming.model.LoadableResult
import com.maritime.cargotrimming.model.ReportSignatureSlot
import com.maritime.cargotrimming.model.SavedSurveyRecord
import com.maritime.cargotrimming.model.SurveyPdfReport
import com.maritime.cargotrimming.model.SurveyPdfSignature
import com.maritime.cargotrimming.model.SurveyStageInput
import com.maritime.cargotrimming.model.TrimLookupResult
import com.maritime.cargotrimming.model.TrimmingRequest
import com.maritime.cargotrimming.model.TrimmingResult
import com.maritime.cargotrimming.model.TrimmingTable
import com.maritime.cargotrimming.model.VesselParticulars
import com.maritime.cargotrimming.model.VesselPresetBundle
import com.maritime.cargotrimming.model.defaultReportSignatures
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.floor

data class PersistedAppState(
    val vessel: VesselParticulars = VesselParticulars(),
    val surveys: List<SurveyStageInput> = listOf(SurveyStageInput(), SurveyStageInput(), SurveyStageInput()),
    val comparePair: String = "0-2",
    val trimmingRequest: TrimmingRequest = TrimmingRequest(),
    val sel2: List<Int> = listOf(0, 1),
    val seq2: List<Int> = listOf(0, 1),
    val sel3: List<Int> = listOf(0, 1, 2),
    val seq3: List<Int> = listOf(0, 1, 2),
    val tableLookupDraft: Double? = null,
    val loadableRequest: LoadableRequest = LoadableRequest(),
    val reportIsCompare: Boolean = true,
    val reportSingleStageIdx: Int = 2,
    val reportRemark: String = "",
    val signatures: List<ReportSignatureSlot> = defaultReportSignatures(),
    val tableDimUnit: String = "m",
    val lang: AppLang = AppLang.EN,
    val isDark: Boolean = false
)

data class FleetVesselEntry(
    val id: String = UUID.randomUUID().toString(),
    val updatedAt: String = "",
    val state: PersistedAppState = PersistedAppState()
)

data class FleetStoragePayload(
    val activeId: String = "",
    val vessels: List<FleetVesselEntry> = emptyList()
)

enum class ActiveOverlay {
    NONE,
    EDIT_VESSEL,
    VESSEL_MANAGER,
    SAVED_SURVEYS
}

data class AppUiState(
    val activeTab: Int = 0, // 0=Survey, 1=Trim, 2=Loadable, 3=Table, 4=Report
    val surveySubTab: Int = 0, // 0=Drafts, 1=Deductibles
    val loadableSubTab: Int = 0, // 0=Voyage, 1=ROB Table
    val activeSurveyStage: Int = 2,
    val activeVesselId: String = "",
    val fleet: List<FleetVesselEntry> = emptyList(),
    val savedSurveys: List<SavedSurveyRecord> = emptyList(),
    val vessel: VesselParticulars = VesselParticulars(),
    val surveys: List<SurveyStageInput> = listOf(SurveyStageInput(), SurveyStageInput(), SurveyStageInput()),
    val comparePair: String = "0-2",
    val surveyResult: AllSurveysResult = AllSurveysResult(),
    val trimmingRequest: TrimmingRequest = TrimmingRequest(),
    val sel2: List<Int> = listOf(0, 1),
    val seq2: List<Int> = listOf(0, 1),
    val sel3: List<Int> = listOf(0, 1, 2),
    val seq3: List<Int> = listOf(0, 1, 2),
    val trimmingResult: TrimmingResult = TrimmingResult(),
    val activePourStageIdx: Int = 0,
    val trimmingTable: TrimmingTable? = null,
    val tableDimUnit: String = "m",
    val tableLookupDraft: Double? = null,
    val tableLookupResult: TrimLookupResult? = null,
    val loadableRequest: LoadableRequest = LoadableRequest(),
    val loadableResult: LoadableResult = LoadableResult(),
    val collapsedPortIndices: Set<Int> = emptySet(),
    val reportIsCompare: Boolean = true,
    val reportSingleStageIdx: Int = 2,
    val reportRemark: String = "",
    val signatures: List<ReportSignatureSlot> = defaultReportSignatures(),
    val reportModel: SurveyPdfReport = SurveyPdfReport(),
    val reportJson: String = "",
    val lang: AppLang = AppLang.EN,
    val isDark: Boolean = false,
    val overlay: ActiveOverlay = ActiveOverlay.NONE,
    val csvMapper: CsvMapperModalState? = null,
    val saveSurveyDialogOpen: Boolean = false,
    val resetConfirmDialogOpen: Boolean = false,
    val newVesselDialogOpen: Boolean = false,
    val pendingDeleteVesselId: String? = null,
    val engineVersion: String = "4.0.0",
    val statusBanner: String? = null
)

class MaritimeViewModel(application: Application) : AndroidViewModel(application) {
    private val fleetFile = File(application.filesDir, "maritime_fleet_v4.json")
    private val legacyStateFile = File(application.filesDir, "maritime_native_state_v4.json")
    private val archiveFile = File(application.filesDir, "maritime_saved_surveys_v4.json")

    private val _ui = MutableStateFlow(AppUiState())
    val ui: StateFlow<AppUiState> = _ui.asStateFlow()

    init {
        val (activeId, fleetList) = loadFleetOrDefault()
        val activeEntry = fleetList.find { it.id == activeId } ?: fleetList.first()
        val saved = loadSavedSurveys()
        val s = activeEntry.state
        val n = s.vessel.holds.size.coerceAtLeast(2)
        val defSel2 = listOf(0, n - 1)
        val defSel3 = if (n >= 3) listOf(0, (n - 1) / 2, n - 1) else defSel2
        val safeSel2 = s.sel2.filter { it in 0 until n }.distinct().takeIf { it.size == 2 } ?: defSel2
        val safeSel3 = s.sel3.filter { it in 0 until n }.distinct().takeIf { it.size == (if (n >= 3) 3 else 2) } ?: defSel3
        recomputeAll(
            base = _ui.value.copy(
                activeVesselId = activeEntry.id,
                fleet = fleetList,
                savedSurveys = saved,
                vessel = s.vessel,
                surveys = ensure3Surveys(s.surveys),
                comparePair = s.comparePair,
                trimmingRequest = s.trimmingRequest,
                sel2 = safeSel2,
                seq2 = s.seq2.filter { safeSel2.contains(it) }.ifEmpty { safeSel2 },
                sel3 = safeSel3,
                seq3 = s.seq3.filter { safeSel3.contains(it) }.ifEmpty { safeSel3 },
                tableLookupDraft = s.tableLookupDraft,
                loadableRequest = s.loadableRequest,
                reportIsCompare = s.reportIsCompare,
                reportSingleStageIdx = s.reportSingleStageIdx,
                reportRemark = s.reportRemark,
                signatures = s.signatures.ifEmpty { defaultReportSignatures() },
                tableDimUnit = s.tableDimUnit,
                lang = s.lang,
                isDark = s.isDark,
                engineVersion = runCatching { MaritimeEngine.engineVersion() }.getOrDefault("4.0.0")
            ),
            persist = false
        )
    }

    private fun nowIso(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())

    private fun todayDate(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun ensure3Surveys(list: List<SurveyStageInput>): List<SurveyStageInput> =
        listOf(
            list.getOrElse(0) { SurveyStageInput() },
            list.getOrElse(1) { SurveyStageInput() },
            list.getOrElse(2) { SurveyStageInput() }
        )

    private fun loadFleetOrDefault(): Pair<String, List<FleetVesselEntry>> {
        if (fleetFile.exists()) {
            runCatching {
                val parsed = MaritimeEngine.gson.fromJson(
                    fleetFile.readText(Charsets.UTF_8),
                    FleetStoragePayload::class.java
                )
                if (parsed != null && parsed.vessels.isNotEmpty()) {
                    return parsed.activeId to parsed.vessels
                }
            }
        }
        if (legacyStateFile.exists()) {
            runCatching {
                val old = MaritimeEngine.gson.fromJson(
                    legacyStateFile.readText(Charsets.UTF_8),
                    PersistedAppState::class.java
                )
                if (old != null && old.vessel.holds.size >= 2) {
                    val entry = FleetVesselEntry(updatedAt = nowIso(), state = old)
                    return entry.id to listOf(entry)
                }
            }
        }
        val def = fromPreset(MaritimeEngine.loadVesselPreset(9), AppLang.EN, false)
        val entry = FleetVesselEntry(updatedAt = nowIso(), state = def)
        return entry.id to listOf(entry)
    }

    private fun loadSavedSurveys(): List<SavedSurveyRecord> {
        if (!archiveFile.exists()) return emptyList()
        return runCatching {
            val type = object : TypeToken<List<SavedSurveyRecord>>() {}.type
            MaritimeEngine.gson.fromJson<List<SavedSurveyRecord>>(
                archiveFile.readText(Charsets.UTF_8),
                type
            ) ?: emptyList()
        }.getOrDefault(emptyList())
    }

    private fun persistSavedSurveys(list: List<SavedSurveyRecord>) {
        runCatching {
            archiveFile.writeText(MaritimeEngine.gson.toJson(list), Charsets.UTF_8)
        }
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
            surveys = ensure3Surveys(bundle.surveys),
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
            sel2 = bundle.defaultSel2,
            seq2 = bundle.defaultSel2,
            sel3 = bundle.defaultSel3,
            seq3 = bundle.defaultSel3,
            loadableRequest = bundle.loadable,
            signatures = defaultReportSignatures(),
            lang = lang,
            isDark = isDark
        )
    }

    private fun snapshotOf(st: AppUiState): PersistedAppState = PersistedAppState(
        vessel = st.vessel,
        surveys = ensure3Surveys(st.surveys),
        comparePair = st.comparePair,
        trimmingRequest = st.trimmingRequest,
        sel2 = st.sel2,
        seq2 = st.seq2,
        sel3 = st.sel3,
        seq3 = st.seq3,
        tableLookupDraft = st.tableLookupDraft,
        loadableRequest = st.loadableRequest,
        reportIsCompare = st.reportIsCompare,
        reportSingleStageIdx = st.reportSingleStageIdx,
        reportRemark = st.reportRemark,
        signatures = st.signatures.ifEmpty { defaultReportSignatures() },
        tableDimUnit = st.tableDimUnit,
        lang = st.lang,
        isDark = st.isDark
    )

    private fun persistFleet(st: AppUiState): List<FleetVesselEntry> {
        val snap = snapshotOf(st)
        val updatedFleet = if (st.fleet.any { it.id == st.activeVesselId }) {
            st.fleet.map { entry ->
                if (entry.id == st.activeVesselId) entry.copy(updatedAt = nowIso(), state = snap)
                else entry
            }
        } else {
            listOf(FleetVesselEntry(id = st.activeVesselId.ifBlank { UUID.randomUUID().toString() }, updatedAt = nowIso(), state = snap)) + st.fleet
        }
        runCatching {
            val payload = FleetStoragePayload(activeId = st.activeVesselId, vessels = updatedFleet)
            fleetFile.writeText(MaritimeEngine.gson.toJson(payload), Charsets.UTF_8)
        }
        return updatedFleet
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
        val stageLabel = when (surveyRes.activeStageForTrim) {
            0 -> "Initial Survey"
            1 -> "Intermediate Survey"
            else -> "Final Survey"
        }
        val trimReq = base.trimmingRequest.copy(
            dockDens = trimDens,
            dockDensSource = stageLabel,
            blRemainingMt = surveyRes.remainingCargo,
            isDischarging = surveyRes.isDischarging
        )
        val trimRes = runCatching {
            MaritimeEngine.solveTrimming(base.vessel, trimReq)
        }.getOrElse { TrimmingResult(valid = false, error = it.message) }

        val table = MaritimeEngine.buildTrimmingTable(base.vessel)
        val lookupRes = base.tableLookupDraft?.let { d ->
            if (d.isFinite() && d > 0.0) MaritimeEngine.lookupTrimAtDraft(base.vessel, d) else null
        }

        val loadableRes = runCatching {
            MaritimeEngine.computeLoadable(base.vessel, base.loadableRequest)
        }.getOrElse { LoadableResult(valid = false, error = it.message) }

        val endDateIdx = if (base.reportIsCompare) {
            if (base.comparePair == "0-1") 1 else 2
        } else {
            base.reportSingleStageIdx.coerceIn(0, 2)
        }
        val sigDate = base.surveys.getOrNull(endDateIdx)?.date ?: ""
        val enabledSigs = base.signatures.filter { it.enabled }.map { slot ->
            SurveyPdfSignature(label = slot.label.ifBlank { slot.pos }, name = slot.name, date = sigDate)
        }

        val (reportModel, reportJson) = runCatching {
            MaritimeEngine.buildSurveyReport(
                vessel = base.vessel,
                surveys = base.surveys,
                comparePair = base.comparePair,
                isCompare = base.reportIsCompare,
                singleStageIdx = base.reportSingleStageIdx,
                remark = base.reportRemark,
                langCode = base.lang.code,
                signatures = enabledSigs
            )
        }.getOrElse { SurveyPdfReport() to "{}" }

        val maxStage = (trimRes.pouringStages.size - 1).coerceAtLeast(0)
        var updated = base.copy(
            surveyResult = surveyRes,
            trimmingRequest = trimReq,
            trimmingResult = trimRes,
            activePourStageIdx = base.activePourStageIdx.coerceIn(0, maxStage),
            trimmingTable = table,
            tableLookupResult = lookupRes,
            loadableResult = loadableRes,
            reportModel = reportModel,
            reportJson = reportJson
        )
        if (persist) {
            val syncedFleet = persistFleet(updated)
            updated = updated.copy(fleet = syncedFleet)
        }
        _ui.value = updated
    }

    // ==================== NAVIGATION & UI ====================
    fun selectTab(tab: Int) {
        _ui.value = _ui.value.copy(activeTab = tab, overlay = ActiveOverlay.NONE)
    }

    fun selectSurveySubTab(sub: Int) {
        _ui.value = _ui.value.copy(activeTab = 0, surveySubTab = sub.coerceIn(0, 1), overlay = ActiveOverlay.NONE)
    }

    fun selectLoadableSubTab(sub: Int) {
        _ui.value = _ui.value.copy(activeTab = 2, loadableSubTab = sub.coerceIn(0, 1), overlay = ActiveOverlay.NONE)
    }

    fun selectSurveyStage(stage: Int) {
        _ui.value = _ui.value.copy(activeSurveyStage = stage.coerceIn(0, 2))
    }

    fun setOverlay(overlay: ActiveOverlay) {
        _ui.value = _ui.value.copy(overlay = overlay)
    }

    fun toggleLanguage() {
        val next = _ui.value.lang.toggle()
        recomputeAll(_ui.value.copy(lang = next))
    }

    fun toggleTheme() {
        val next = !_ui.value.isDark
        val updated = _ui.value.copy(isDark = next)
        val synced = persistFleet(updated)
        _ui.value = updated.copy(fleet = synced)
    }

    fun showBanner(msg: String) {
        _ui.value = _ui.value.copy(statusBanner = msg)
    }

    fun clearStatusBanner() {
        _ui.value = _ui.value.copy(statusBanner = null)
    }

    fun setSaveSurveyDialogOpen(open: Boolean) {
        _ui.value = _ui.value.copy(saveSurveyDialogOpen = open)
    }

    fun setResetConfirmDialogOpen(open: Boolean) {
        _ui.value = _ui.value.copy(resetConfirmDialogOpen = open)
    }

    fun setNewVesselDialogOpen(open: Boolean) {
        _ui.value = _ui.value.copy(newVesselDialogOpen = open)
    }

    // ==================== DRAFT SURVEY & MANUAL HYDRO ====================
    fun updateSurveyStage(index: Int, transform: (SurveyStageInput) -> SurveyStageInput) {
        val list = _ui.value.surveys.toMutableList()
        if (index in list.indices) {
            list[index] = transform(list[index])
            recomputeAll(_ui.value.copy(surveys = list))
        }
    }

    fun autoFillManualHydroBounds(stageIdx: Int, stepM: Double) {
        val step = if (stepM.isFinite() && stepM > 0.0) stepM else 1.0
        val geom = _ui.value.surveyResult.stageAt(stageIdx).geom ?: return
        val d = geom.lookupDraft
        val round4 = { v: Double -> kotlin.math.round(v * 10000.0) / 10000.0 }
        val d1 = round4(floor(d / step) * step)
        val d2 = round4(d1 + step)
        val dp1 = round4(floor((d + 0.5) / step) * step)
        val dp2 = round4(dp1 + step)
        val dm1 = round4(floor((d - 0.5) / step) * step)
        val dm2 = round4(dm1 + step)
        updateSurveyStage(stageIdx) { sv ->
            sv.copy(
                manualHydro = sv.manualHydro.copy(
                    draftLo = d1,
                    draftHi = d2,
                    mctPDLo = dp1,
                    mctPDHi = dp2,
                    mctMDLo = dm1,
                    mctMDHi = dm2
                )
            )
        }
        showBanner("Auto-filled bounds @ step ${step}m")
    }

    fun sendCurrentSurveyToTrimming() {
        val st = _ui.value
        val active = st.surveyResult.stageAt(st.activeSurveyStage).takeIf { it.geom != null }
            ?: st.surveyResult.stageAt(st.surveyResult.activeStageForTrim)
        val g = active.geom ?: run {
            showBanner("Complete observed drafts first")
            return
        }
        recomputeAll(
            st.copy(
                activeTab = 1,
                trimmingRequest = st.trimmingRequest.copy(
                    initialAft = g.aft,
                    initialMid = g.mid,
                    initialFwd = g.fwd
                ),
                statusBanner = "Drafts sent to Cargo Trimming"
            )
        )
    }

    fun updateComparePair(pair: String) {
        recomputeAll(_ui.value.copy(comparePair = pair))
    }

    // ==================== CARGO TRIMMING ====================
    fun updateTrimming(transform: (TrimmingRequest) -> TrimmingRequest) {
        val nextReq = transform(_ui.value.trimmingRequest)
        val st = _ui.value
        val nextUi = if (nextReq.mode == 3) {
            st.copy(trimmingRequest = nextReq, sel3 = nextReq.selectedHolds, seq3 = nextReq.pouringSequence)
        } else {
            st.copy(trimmingRequest = nextReq, sel2 = nextReq.selectedHolds, seq2 = nextReq.pouringSequence)
        }
        recomputeAll(nextUi)
    }

    fun setTrimMode(mode: Int) {
        val st = _ui.value
        val n = st.vessel.holds.size
        val targetMode = if (mode == 3 && n >= 3) 3 else 2
        val targetSel = if (targetMode == 3) {
            st.sel3.filter { it in 0 until n }.distinct().takeIf { it.size == 3 } ?: listOf(0, (n - 1) / 2, n - 1)
        } else {
            st.sel2.filter { it in 0 until n }.distinct().takeIf { it.size == 2 } ?: listOf(0, (n - 1).coerceAtLeast(1))
        }
        val rawSeq = if (targetMode == 3) st.seq3 else st.seq2
        val targetSeq = rawSeq.filter { targetSel.contains(it) }.toMutableList().also { list ->
            targetSel.forEach { if (!list.contains(it)) list.add(it) }
        }
        recomputeAll(
            st.copy(
                trimmingRequest = st.trimmingRequest.copy(
                    mode = targetMode,
                    selectedHolds = targetSel,
                    pouringSequence = targetSeq
                )
            )
        )
    }

    fun setActivePourStage(idx: Int) {
        _ui.value = _ui.value.copy(activePourStageIdx = idx)
    }

    fun syncTrimDraftsFromSurvey() {
        val st = _ui.value
        val active = st.surveyResult.stageAt(st.surveyResult.activeStageForTrim)
        val g = active.geom ?: return
        updateTrimming {
            it.copy(initialAft = g.aft, initialMid = g.mid, initialFwd = g.fwd)
        }
        showBanner("Pulled drafts from Survey")
    }

    fun toggleHoldSelectionForTrim(holdIdx: Int) {
        val req = _ui.value.trimmingRequest
        val cur = req.selectedHolds.toMutableList()
        if (cur.contains(holdIdx)) cur.remove(holdIdx)
        else if (cur.size < req.mode) cur.add(holdIdx)
        cur.sort()
        val seq = req.pouringSequence.filter { cur.contains(it) }.toMutableList()
        cur.forEach { if (!seq.contains(it)) seq.add(it) }
        updateTrimming { it.copy(selectedHolds = cur, pouringSequence = seq) }
    }

    fun movePouringHold(pos: Int, dir: Int) {
        val seq = _ui.value.trimmingRequest.pouringSequence.toMutableList()
        val target = pos + dir
        if (pos !in seq.indices || target !in seq.indices) return
        val tmp = seq[pos]
        seq[pos] = seq[target]
        seq[target] = tmp
        updateTrimming { it.copy(pouringSequence = seq) }
    }

    fun applyPouringPreset(preset: String) {
        val req = _ui.value.trimmingRequest
        val sorted = req.selectedHolds.sorted()
        val next = when (preset) {
            "swap2" -> req.pouringSequence.reversed()
            "fwd3" -> sorted
            "aft3" -> sorted.reversed()
            "mid3" -> if (sorted.size == 3) listOf(sorted[1], sorted[0], sorted[2]) else sorted
            else -> req.pouringSequence
        }
        updateTrimming { it.copy(pouringSequence = next) }
    }

    fun generateTrimmingTextReport(): String =
        MaritimeEngine.formatTrimmingReportText(_ui.value.vessel.name, _ui.value.trimmingRequest, _ui.value.trimmingResult)

    // ==================== EVEN-KEEL TRIMMING TABLE ====================
    fun setTableDimUnit(unit: String) {
        recomputeAll(_ui.value.copy(tableDimUnit = if (unit == "cm") "cm" else "m"))
    }

    fun setTableLookupDraft(draft: Double?) {
        recomputeAll(_ui.value.copy(tableLookupDraft = draft), persist = false)
    }

    // ==================== VOYAGE LOADABLE & ROB TABLE ====================
    fun updateLoadable(transform: (LoadableRequest) -> LoadableRequest) {
        recomputeAll(_ui.value.copy(loadableRequest = transform(_ui.value.loadableRequest)))
    }

    fun pullRobFromSurvey() {
        val st = _ui.value
        val sv = st.surveys[st.activeSurveyStage]
        val d = sv.deductibles
        updateLoadable {
            it.copy(
                robHsfo = d.hsfo,
                robVlsfo = d.vlsfo,
                robMgo = d.lsmgo,
                robFw = d.fw,
                robBw = d.bw,
                robLo = d.lo,
                robOther = d.other
            )
        }
        showBanner("Pulled ROB from Survey")
    }

    fun autoFillMinStartRob() {
        val reqRob = _ui.value.loadableResult.reqStartRob
        updateLoadable {
            it.copy(
                robHsfo = ceil(reqRob.hsfo * 10.0) / 10.0,
                robVlsfo = ceil(reqRob.vlsfo * 10.0) / 10.0,
                robMgo = ceil(reqRob.mgo * 10.0) / 10.0,
                robFw = ceil(reqRob.fw * 10.0) / 10.0
            )
        }
        showBanner("Auto-filled minimum Start ROB")
    }

    fun applyLoadableAsTargetCargo() {
        val w = _ui.value.loadableResult.wLoadable
        if (!w.isFinite() || w <= 0.0) return
        val rounded = kotlin.math.round(w * 10.0) / 10.0
        updateVessel { it.copy(targetCargo = rounded) }
        showBanner("Applied ${String.format(Locale.US, "%,.1f", rounded)} MT as Target B/L")
    }

    fun addLoadablePort() {
        val cur = _ui.value.loadableRequest.ports
        val letter = ('A' + (cur.size % 26))
        val prevRates = cur.lastOrNull()?.rates ?: LegConsumptionRates()
        val newPort = LoadablePortInput(
            name = "Port $letter",
            role = "pass",
            distOut = 500.0,
            spdOut = 12.5,
            spdIn = 11.5,
            rates = prevRates,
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

    fun moveLoadablePort(index: Int, dir: Int) {
        val cur = _ui.value.loadableRequest.ports.toMutableList()
        val target = index + dir
        if (index !in cur.indices || target !in cur.indices) return
        val tmp = cur[index]
        cur[index] = cur[target]
        cur[target] = tmp
        updateLoadable { it.copy(ports = cur) }
    }

    fun resetLoadablePortBlank(index: Int) {
        val cur = _ui.value.loadableRequest.ports.toMutableList()
        if (index !in cur.indices) return
        val letter = ('A' + (index % 26))
        cur[index] = LoadablePortInput(name = "Port $letter", role = cur[index].role)
        updateLoadable { it.copy(ports = cur) }
    }

    fun togglePortCollapsed(index: Int) {
        val set = _ui.value.collapsedPortIndices.toMutableSet()
        if (!set.add(index)) set.remove(index)
        _ui.value = _ui.value.copy(collapsedPortIndices = set)
    }

    fun toggleAllPortsCollapsed() {
        val n = _ui.value.loadableRequest.ports.size
        val allCollapsed = n > 0 && _ui.value.collapsedPortIndices.size >= n
        _ui.value = _ui.value.copy(
            collapsedPortIndices = if (allCollapsed) emptySet() else (0 until n).toSet()
        )
    }

    fun setRobOverride(portIdx: Int, key: String, value: Double?) {
        val cur = _ui.value.loadableRequest.ports.toMutableList()
        if (portIdx !in cur.indices) return
        val map = cur[portIdx].robOverrides.toMutableMap()
        if (value == null || !value.isFinite()) {
            map.remove(key)
        } else {
            val parts = key.split("_", limit = 2)
            if (parts.size == 2) {
                val st = parts[0]
                when (parts[1]) {
                    "disp" -> { map.remove("${st}_draft"); map.remove("${st}_cargo") }
                    "draft" -> { map.remove("${st}_disp"); map.remove("${st}_cargo") }
                    "cargo" -> { map.remove("${st}_disp"); map.remove("${st}_draft") }
                }
            }
            map[key] = value
        }
        cur[portIdx] = cur[portIdx].copy(robOverrides = map)
        updateLoadable { it.copy(ports = cur) }
    }

    fun clearAllRobOverrides() {
        val cur = _ui.value.loadableRequest.ports.map { it.copy(robOverrides = emptyMap()) }
        updateLoadable { it.copy(ports = cur) }
        showBanner("Cleared all inline ROB edits")
    }

    fun generateLoadableTextReport(): String =
        MaritimeEngine.formatLoadableReportText(_ui.value.vessel.name, _ui.value.loadableResult)

    // ==================== REPORT & ARCHIVE ====================
    fun updateReportSettings(isCompare: Boolean? = null, singleIdx: Int? = null, remark: String? = null) {
        recomputeAll(
            _ui.value.copy(
                reportIsCompare = isCompare ?: _ui.value.reportIsCompare,
                reportSingleStageIdx = singleIdx ?: _ui.value.reportSingleStageIdx,
                reportRemark = remark ?: _ui.value.reportRemark
            )
        )
    }

    fun updateSignatureSlot(index: Int, transform: (ReportSignatureSlot) -> ReportSignatureSlot) {
        val list = _ui.value.signatures.ifEmpty { defaultReportSignatures() }.toMutableList()
        if (index !in list.indices) return
        list[index] = transform(list[index])
        recomputeAll(_ui.value.copy(signatures = list))
    }

    fun saveCurrentSurveyToArchive(name: String, overwriteId: String? = null) {
        val st = _ui.value
        val cleanName = name.trim().ifEmpty { "${st.vessel.name} (${todayDate()})" }
        val rec = SavedSurveyRecord(
            id = overwriteId ?: UUID.randomUUID().toString(),
            name = cleanName,
            savedAt = nowIso(),
            vesselName = st.vessel.name,
            imo = st.vessel.imo,
            pol = st.vessel.pol,
            pod = st.vessel.pod,
            cargoDesc = st.vessel.cargoDesc,
            targetCargo = st.vessel.targetCargo,
            loadedCargoMt = st.surveyResult.loadedCargo,
            comparePair = st.comparePair,
            reportRemark = st.reportRemark,
            surveys = ensure3Surveys(st.surveys)
        )
        val next = if (overwriteId != null) {
            st.savedSurveys.map { if (it.id == overwriteId) rec else it }
        } else {
            listOf(rec) + st.savedSurveys
        }
        persistSavedSurveys(next)
        _ui.value = st.copy(
            savedSurveys = next,
            saveSurveyDialogOpen = false,
            statusBanner = "Saved survey \"$cleanName\""
        )
    }

    fun recallSavedSurvey(id: String) {
        val st = _ui.value
        val rec = st.savedSurveys.find { it.id == id } ?: return
        recomputeAll(
            st.copy(
                vessel = st.vessel.copy(
                    pol = rec.pol.ifEmpty { st.vessel.pol },
                    pod = rec.pod.ifEmpty { st.vessel.pod },
                    cargoDesc = rec.cargoDesc.ifEmpty { st.vessel.cargoDesc },
                    targetCargo = rec.targetCargo ?: st.vessel.targetCargo
                ),
                surveys = ensure3Surveys(rec.surveys),
                comparePair = rec.comparePair,
                reportRemark = rec.reportRemark,
                overlay = ActiveOverlay.NONE,
                activeTab = 4,
                statusBanner = "Loaded saved survey \"${rec.name}\""
            )
        )
    }

    fun deleteSavedSurvey(id: String) {
        val next = _ui.value.savedSurveys.filterNot { it.id == id }
        persistSavedSurveys(next)
        _ui.value = _ui.value.copy(savedSurveys = next, statusBanner = "Deleted saved survey")
    }

    fun resetInputsKeepVessel() {
        val st = _ui.value
        val blankSurvey = SurveyStageInput(date = todayDate(), dockDens = st.vessel.refDens)
        val n = st.vessel.holds.size
        val sel2 = listOf(0, (n - 1).coerceAtLeast(1))
        val blankLoadable = LoadableRequest(
            ports = listOf(
                LoadablePortInput(name = "Port A (Current)", role = "pass"),
                LoadablePortInput(name = "Port B (POL)", role = "load"),
                LoadablePortInput(name = "Port C (POD)", role = "disch")
            ),
            holdEnabled = List(n) { true },
            holdSf = List(n) { 1.25 }
        )
        recomputeAll(
            st.copy(
                surveys = listOf(blankSurvey, blankSurvey, blankSurvey),
                trimmingRequest = TrimmingRequest(
                    mode = 2,
                    cargoSource = "manual",
                    manualCargoMt = null,
                    initialAft = 0.0,
                    initialMid = 0.0,
                    initialFwd = 0.0,
                    selectedHolds = sel2,
                    pouringSequence = sel2,
                    dockDens = st.vessel.refDens
                ),
                loadableRequest = blankLoadable,
                reportRemark = "",
                resetConfirmDialogOpen = false,
                statusBanner = "Inputs cleared (vessel profile preserved)"
            )
        )
    }

    // ==================== VESSEL, FLEET & HYDROSTATICS ====================
    fun updateVessel(transform: (VesselParticulars) -> VesselParticulars) {
        val nextVessel = transform(_ui.value.vessel)
        val n = nextVessel.holds.size
        val sel = _ui.value.trimmingRequest.selectedHolds.filter { it < n }.ifEmpty {
            listOf(0, (n - 1).coerceAtLeast(1))
        }
        val seq = _ui.value.trimmingRequest.pouringSequence.filter { sel.contains(it) }.ifEmpty { sel }
        val ld = _ui.value.loadableRequest
        val holdEnabled = List(n) { ld.holdEnabled.getOrElse(it) { true } }
        val holdSf = List(n) { ld.holdSf.getOrElse(it) { ld.commonSf } }
        recomputeAll(
            _ui.value.copy(
                vessel = nextVessel,
                trimmingRequest = _ui.value.trimmingRequest.copy(
                    selectedHolds = sel,
                    pouringSequence = seq
                ),
                loadableRequest = ld.copy(holdEnabled = holdEnabled, holdSf = holdSf)
            )
        )
    }

    fun resizeVesselHolds(newCount: Int) {
        val n = newCount.coerceIn(2, 12)
        val v = _ui.value.vessel
        val avgCap = v.holds.firstOrNull { it.capM3 > 0.0 }?.capM3 ?: 12500.0
        val generated = MaritimeEngine.generateHolds(n, v.lbp, avgCap)
        val merged = generated.mapIndexed { idx, gen ->
            val old = v.holds.getOrNull(idx)
            if (old != null) old.copy(id = idx + 1, name = old.name.ifBlank { "CH${idx + 1}" }) else gen
        }
        updateVessel { it.copy(holds = merged) }
    }

    fun autoSpaceHoldLcgs() {
        val v = _ui.value.vessel
        val generated = MaritimeEngine.generateHolds(v.holds.size, v.lbp, v.holds.firstOrNull()?.capM3 ?: 12500.0)
        val merged = v.holds.mapIndexed { idx, old ->
            old.copy(lcg = generated.getOrNull(idx)?.lcg ?: old.lcg)
        }
        updateVessel { it.copy(holds = merged) }
        showBanner("Auto-spaced ${merged.size} hold LCGs across LBP ${v.lbp}m")
    }

    fun addHydroRow(row: HydroRow) {
        val next = (_ui.value.vessel.hydrostatics + row).sortedBy { it.draft }
        updateVessel { it.copy(hydrostatics = next) }
    }

    fun updateHydroRow(index: Int, row: HydroRow) {
        val list = _ui.value.vessel.hydrostatics.toMutableList()
        if (index !in list.indices) return
        list[index] = row
        updateVessel { it.copy(hydrostatics = list.sortedBy { it.draft }) }
    }

    fun deleteHydroRow(index: Int) {
        val list = _ui.value.vessel.hydrostatics.filterIndexed { i, _ -> i != index }
        updateVessel { it.copy(hydrostatics = list) }
    }

    fun exportHydroCsvText(): String {
        val sb = StringBuilder("Draft_m,Disp_mt,TPC,LCF_m,MTC\n")
        _ui.value.vessel.hydrostatics.forEach { r ->
            sb.appendLine("${r.draft},${r.disp ?: ""},${r.tpc},${r.lcf},${r.mtc}")
        }
        return sb.toString().trim()
    }

    // ==================== INTERACTIVE CSV COLUMN MAPPER ====================
    fun openCsvMapper(rawText: String, sourceLabel: String = "CSV") {
        val preview = MaritimeEngine.previewCsv(rawText)
        if (!preview.valid) {
            showBanner(preview.error ?: "Invalid CSV")
            return
        }
        val analysis = MaritimeEngine.analyzeCsv(
            rawText = rawText,
            hasHeader = preview.hasHeader,
            mapping = preview.guessedMapping,
            vesselLbp = _ui.value.vessel.lbp
        )
        _ui.value = _ui.value.copy(
            csvMapper = CsvMapperModalState(
                rawText = rawText,
                sourceLabel = sourceLabel,
                preview = preview,
                hasHeader = preview.hasHeader,
                mapping = preview.guessedMapping,
                analysis = analysis,
                awaitingLcfConfirm = false
            )
        )
    }

    fun updateCsvMapperConfig(hasHeader: Boolean, mapping: CsvMapping) {
        val cur = _ui.value.csvMapper ?: return
        val analysis = MaritimeEngine.analyzeCsv(
            rawText = cur.rawText,
            hasHeader = hasHeader,
            mapping = mapping,
            vesselLbp = _ui.value.vessel.lbp
        )
        _ui.value = _ui.value.copy(
            csvMapper = cur.copy(
                hasHeader = hasHeader,
                mapping = mapping,
                analysis = analysis,
                awaitingLcfConfirm = false
            )
        )
    }

    fun closeCsvMapper() {
        _ui.value = _ui.value.copy(csvMapper = null)
    }

    fun proceedCsvMapperImport() {
        val cur = _ui.value.csvMapper ?: return
        if (cur.analysis.rawRows.size < 2) {
            showBanner("Need at least 2 valid hydrostatic rows")
            return
        }
        val mode = cur.analysis.mode
        if (mode == "ApToMidship" || mode == "ApNeedsLbp" || mode == "FlippedToAftPos") {
            _ui.value = _ui.value.copy(csvMapper = cur.copy(awaitingLcfConfirm = true))
        } else {
            finalizeCsvImport(keepOriginal = false)
        }
    }

    fun finalizeCsvImport(keepOriginal: Boolean) {
        val cur = _ui.value.csvMapper ?: return
        val mode = cur.analysis.mode
        val keepAp = keepOriginal && (mode == "ApToMidship" || mode == "ApNeedsLbp")
        val rows = if (keepOriginal || mode == "ApNeedsLbp") {
            cur.analysis.rawRows
        } else {
            cur.analysis.convertedRows.ifEmpty { cur.analysis.rawRows }
        }
        val nextVessel = _ui.value.vessel.copy(
            hydrostatics = rows,
            lcfKeepAp = keepAp || mode == "ApNeedsLbp"
        )
        recomputeAll(
            _ui.value.copy(
                vessel = nextVessel,
                csvMapper = null,
                statusBanner = "Imported ${rows.size} hydrostatic rows (${cur.analysis.mode})"
            )
        )
    }

    // ==================== FLEET MANAGEMENT ====================
    private fun toParsedState(id: String, updatedAt: String, s: PersistedAppState): ParsedVesselState =
        ParsedVesselState(
            id = id,
            updatedAt = updatedAt,
            vessel = s.vessel,
            surveys = ensure3Surveys(s.surveys),
            comparePair = s.comparePair,
            trimmingRequest = s.trimmingRequest,
            sel2 = s.sel2,
            seq2 = s.seq2,
            sel3 = s.sel3,
            seq3 = s.seq3,
            tableLookupDraft = s.tableLookupDraft,
            tableDimUnit = s.tableDimUnit,
            loadableRequest = s.loadableRequest,
            reportIsCompare = s.reportIsCompare,
            reportSingleStageIdx = s.reportSingleStageIdx,
            reportRemark = s.reportRemark,
            signatures = s.signatures.ifEmpty { defaultReportSignatures() }
        )

    private fun fromParsedState(p: ParsedVesselState, lang: AppLang, isDark: Boolean): PersistedAppState =
        PersistedAppState(
            vessel = p.vessel,
            surveys = ensure3Surveys(p.surveys),
            comparePair = p.comparePair,
            trimmingRequest = p.trimmingRequest,
            sel2 = p.sel2,
            seq2 = p.seq2,
            sel3 = p.sel3,
            seq3 = p.seq3,
            tableLookupDraft = p.tableLookupDraft,
            loadableRequest = p.loadableRequest,
            reportIsCompare = p.reportIsCompare,
            reportSingleStageIdx = p.reportSingleStageIdx,
            reportRemark = p.reportRemark,
            signatures = p.signatures.ifEmpty { defaultReportSignatures() },
            tableDimUnit = p.tableDimUnit,
            lang = lang,
            isDark = isDark
        )

    private fun applyPersistedStateToUi(
        st: AppUiState,
        activeId: String,
        fleetList: List<FleetVesselEntry>,
        s: PersistedAppState,
        overlay: ActiveOverlay = ActiveOverlay.NONE,
        banner: String? = null
    ): AppUiState {
        val n = s.vessel.holds.size.coerceAtLeast(2)
        val defSel2 = listOf(0, n - 1)
        val defSel3 = if (n >= 3) listOf(0, (n - 1) / 2, n - 1) else defSel2
        val safeSel2 = s.sel2.filter { it in 0 until n }.distinct().takeIf { it.size == 2 } ?: defSel2
        val safeSel3 = s.sel3.filter { it in 0 until n }.distinct().takeIf { it.size == (if (n >= 3) 3 else 2) } ?: defSel3
        return st.copy(
            activeVesselId = activeId,
            fleet = fleetList,
            vessel = s.vessel,
            surveys = ensure3Surveys(s.surveys),
            comparePair = s.comparePair,
            trimmingRequest = s.trimmingRequest,
            sel2 = safeSel2,
            seq2 = s.seq2.filter { safeSel2.contains(it) }.ifEmpty { safeSel2 },
            sel3 = safeSel3,
            seq3 = s.seq3.filter { safeSel3.contains(it) }.ifEmpty { safeSel3 },
            tableLookupDraft = s.tableLookupDraft,
            loadableRequest = s.loadableRequest,
            reportIsCompare = s.reportIsCompare,
            reportSingleStageIdx = s.reportSingleStageIdx,
            reportRemark = s.reportRemark,
            signatures = s.signatures.ifEmpty { defaultReportSignatures() },
            tableDimUnit = s.tableDimUnit,
            overlay = overlay,
            pendingDeleteVesselId = null,
            statusBanner = banner
        )
    }

    fun switchVessel(vesselId: String) {
        val st = _ui.value
        val syncedFleet = persistFleet(st)
        val target = syncedFleet.find { it.id == vesselId } ?: return
        recomputeAll(
            applyPersistedStateToUi(
                st = st,
                activeId = target.id,
                fleetList = syncedFleet,
                s = target.state,
                overlay = ActiveOverlay.NONE,
                banner = "Switched to ${target.state.vessel.name}"
            )
        )
    }

    fun createNewBlankVessel(
        name: String,
        imo: String,
        flag: String,
        holdCount: Int,
        lbp: Double,
        lightship: Double,
        maxFwCap: Double?,
        openEditor: Boolean
    ) {
        val st = _ui.value
        val syncedFleet = persistFleet(st)
        val n = holdCount.coerceIn(2, 12)
        val holds = MaritimeEngine.generateHolds(n, lbp, 12500.0)
        val vessel = VesselParticulars(
            name = name.trim().ifEmpty { "MV New Vessel" },
            imo = imo.trim(),
            flag = flag.trim(),
            lbp = if (lbp > 0) lbp else 190.0,
            refDens = 1.025,
            lightship = if (lightship > 0) lightship else 10000.0,
            constant = 0.0,
            keelThickness = 0.0,
            targetCargo = null,
            maxFwCap = maxFwCap,
            marks = DraftMarksConfig(aftA = 0.0, midA = 0.0, fwdA = 0.0, aftB = null, midB = null, fwdB = null),
            holds = holds,
            hydrostatics = emptyList()
        )
        val blankSurvey = SurveyStageInput(date = todayDate(), dockDens = 1.025)
        val sel2 = listOf(0, (n - 1).coerceAtLeast(1))
        val sel3 = if (n >= 3) listOf(0, (n - 1) / 2, n - 1) else sel2
        val newState = PersistedAppState(
            vessel = vessel,
            surveys = listOf(blankSurvey, blankSurvey, blankSurvey),
            trimmingRequest = TrimmingRequest(
                mode = 2,
                cargoSource = "manual",
                manualCargoMt = null,
                initialAft = 0.0,
                initialMid = 0.0,
                initialFwd = 0.0,
                selectedHolds = sel2,
                pouringSequence = sel2,
                dockDens = 1.025
            ),
            sel2 = sel2,
            seq2 = sel2,
            sel3 = sel3,
            seq3 = sel3,
            loadableRequest = LoadableRequest(
                ports = listOf(
                    LoadablePortInput(name = "Port A (Current)", role = "pass"),
                    LoadablePortInput(name = "Port B (POL)", role = "load"),
                    LoadablePortInput(name = "Port C (POD)", role = "disch")
                ),
                holdEnabled = List(n) { true },
                holdSf = List(n) { 1.25 }
            ),
            signatures = defaultReportSignatures(),
            lang = st.lang,
            isDark = st.isDark
        )
        val entry = FleetVesselEntry(updatedAt = nowIso(), state = newState)
        recomputeAll(
            applyPersistedStateToUi(
                st = st.copy(newVesselDialogOpen = false),
                activeId = entry.id,
                fleetList = listOf(entry) + syncedFleet,
                s = newState,
                overlay = if (openEditor) ActiveOverlay.EDIT_VESSEL else ActiveOverlay.NONE,
                banner = "Created ${vessel.name} (${n}H)"
            )
        )
    }

    fun requestDeleteVessel(vesselId: String) {
        val st = _ui.value
        if (st.fleet.size <= 1) {
            showBanner("Cannot delete the last vessel in fleet")
            return
        }
        _ui.value = st.copy(pendingDeleteVesselId = vesselId)
    }

    fun cancelDeleteVessel() {
        _ui.value = _ui.value.copy(pendingDeleteVesselId = null)
    }

    fun confirmDeleteVessel() {
        val id = _ui.value.pendingDeleteVesselId ?: return
        deleteVessel(id)
    }

    fun deleteVessel(vesselId: String) {
        val st = _ui.value
        if (st.fleet.size <= 1) {
            showBanner("Cannot delete the last vessel in fleet")
            return
        }
        val remaining = st.fleet.filterNot { it.id == vesselId }
        if (vesselId == st.activeVesselId) {
            val next = remaining.first()
            recomputeAll(
                applyPersistedStateToUi(
                    st = st,
                    activeId = next.id,
                    fleetList = remaining,
                    s = next.state,
                    overlay = ActiveOverlay.VESSEL_MANAGER,
                    banner = "Deleted vessel; switched to ${next.state.vessel.name}"
                )
            )
        } else {
            val updated = st.copy(fleet = remaining, pendingDeleteVesselId = null, statusBanner = "Vessel deleted")
            persistFleet(updated)
            _ui.value = updated
        }
    }

    fun loadPreset(holdCount: Int) {
        val bundle = MaritimeEngine.loadVesselPreset(holdCount)
        val persisted = fromPreset(bundle, _ui.value.lang, _ui.value.isDark)
        recomputeAll(
            applyPersistedStateToUi(
                st = _ui.value,
                activeId = _ui.value.activeVesselId,
                fleetList = _ui.value.fleet,
                s = persisted,
                overlay = _ui.value.overlay,
                banner = "Loaded ${bundle.vessel.name} (${holdCount}-Hold)"
            )
        )
    }

    fun loadMvMeridianDemo() {
        val st = _ui.value
        val syncedFleet = persistFleet(st)
        val bundle = MaritimeEngine.loadMvMeridianDemo()
        val persisted = fromPreset(bundle, st.lang, st.isDark)
        val existing = syncedFleet.find { it.state.vessel.name == "MV Meridian" }
        val targetId = existing?.id ?: UUID.randomUUID().toString()
        val entry = FleetVesselEntry(id = targetId, updatedAt = nowIso(), state = persisted)
        val nextFleet = if (existing != null) {
            syncedFleet.map { if (it.id == targetId) entry else it }
        } else {
            listOf(entry) + syncedFleet
        }
        recomputeAll(
            applyPersistedStateToUi(
                st = st.copy(activeTab = 4),
                activeId = targetId,
                fleetList = nextFleet,
                s = persisted.copy(comparePair = "0-2", reportIsCompare = true),
                overlay = ActiveOverlay.NONE,
                banner = "Loaded MV Meridian Demo (9,800.92 mt)"
            )
        )
    }

    fun exportVesselJson(vesselId: String? = null): String {
        val st = _ui.value
        val synced = persistFleet(st)
        val entry = if (vesselId != null) {
            synced.find { it.id == vesselId }
        } else {
            synced.find { it.id == st.activeVesselId }
        }
        val parsed = if (entry != null) {
            toParsedState(entry.id, entry.updatedAt, entry.state)
        } else {
            toParsedState(st.activeVesselId, nowIso(), snapshotOf(st))
        }
        return LegacyJsonCodec.exportVesselJson(parsed, nowIso())
    }

    fun exportFleetJson(): String {
        val st = _ui.value
        val synced = persistFleet(st)
        val parsedList = synced.map { e -> toParsedState(e.id, e.updatedAt, e.state) }
        return LegacyJsonCodec.exportFleetJson(
            activeId = st.activeVesselId,
            vessels = parsedList,
            savedSurveys = st.savedSurveys,
            exportedAtIso = nowIso()
        )
    }

    fun importVesselOrFleetJson(rawJson: String): String {
        val st = _ui.value
        return runCatching {
            val imported = LegacyJsonCodec.parseImportJson(rawJson)
            val synced = persistFleet(st)

            // Merge any saved surveys included in Fleet v2 JSON
            var mergedSurveys = st.savedSurveys
            var svAdded = 0
            if (imported.savedSurveys.isNotEmpty()) {
                val byId = mergedSurveys.associateBy { it.id }.toMutableMap()
                val newOnes = mutableListOf<SavedSurveyRecord>()
                imported.savedSurveys.forEach { rec ->
                    if (byId.containsKey(rec.id)) {
                        byId[rec.id] = rec
                    } else {
                        newOnes.add(rec)
                    }
                    svAdded++
                }
                mergedSurveys = newOnes + mergedSurveys.map { byId[it.id] ?: it }
                persistSavedSurveys(mergedSurveys)
            }

            val newEntries = imported.vessels.map { parsed ->
                val persisted = fromParsedState(parsed, st.lang, st.isDark)
                val newId = UUID.randomUUID().toString()
                Triple(parsed.id, newId, FleetVesselEntry(id = newId, updatedAt = parsed.updatedAt.ifBlank { nowIso() }, state = persisted))
            }
            val matched = imported.activeId?.let { aid -> newEntries.find { it.first == aid } } ?: newEntries.first()
            val nextFleet = newEntries.map { it.third } + synced
            val activeEntry = matched.third
            val svMsg = if (svAdded > 0) " & $svAdded saved survey(s)" else ""
            val msg = if (imported.isFleet) {
                "Imported ${newEntries.size} vessel(s)$svMsg"
            } else {
                val v = activeEntry.state.vessel
                "Imported ${v.name} (${v.holds.size}H, ${v.hydrostatics.size} hydro rows)$svMsg"
            }
            recomputeAll(
                applyPersistedStateToUi(
                    st = st.copy(savedSurveys = mergedSurveys),
                    activeId = activeEntry.id,
                    fleetList = nextFleet,
                    s = activeEntry.state,
                    overlay = ActiveOverlay.NONE,
                    banner = msg
                )
            )
            msg
        }.getOrElse { err ->
            val msg = "Import failed: ${err.message ?: "Invalid JSON"}"
            showBanner(msg)
            msg
        }
    }

    fun generatePlainTextReport(): String =
        runCatching { MaritimeEngine.formatReportText(_ui.value.reportJson) }.getOrDefault("")

    fun generatePdfBytes(): ByteArray =
        MaritimeEngine.renderSurveyPdfBytes(_ui.value.reportJson)
}
