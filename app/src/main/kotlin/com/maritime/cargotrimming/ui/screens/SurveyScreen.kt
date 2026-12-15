package com.maritime.cargotrimming.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maritime.cargotrimming.i18n.MaritimeStrings
import com.maritime.cargotrimming.ui.components.AlertBanner
import com.maritime.cargotrimming.ui.components.KeyValueRow
import com.maritime.cargotrimming.ui.components.MaritimeCard
import com.maritime.cargotrimming.ui.components.NumInputField
import com.maritime.cargotrimming.ui.components.SegmentedBar
import com.maritime.cargotrimming.ui.components.fmt
import com.maritime.cargotrimming.ui.components.fmtComma
import com.maritime.cargotrimming.ui.components.fmtSigned
import com.maritime.cargotrimming.viewmodel.AppUiState
import com.maritime.cargotrimming.viewmodel.MaritimeViewModel

@Composable
fun SurveyScreen(
    ui: AppUiState,
    strings: MaritimeStrings,
    vm: MaritimeViewModel
) {
    val stageIdx = ui.activeSurveyStage
    val sv = ui.surveys[stageIdx]
    val res = ui.surveyResult.stageAt(stageIdx)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Stage selector: Initial / Intermediate / Final
        SegmentedBar(
            options = listOf(
                "0" to strings.stageInitial,
                "1" to strings.stageIntermediate,
                "2" to strings.stageFinal
            ),
            selectedKey = stageIdx.toString(),
            onSelect = { vm.selectSurveyStage(it.toInt()) }
        )

        // Observed Drafts Card
        MaritimeCard(title = strings.observedDrafts) {
            DraftStationRow(
                station = "FWD",
                portVal = sv.fp,
                stbdVal = sv.fs,
                markSet = sv.fwdMark,
                strings = strings,
                onPort = { v -> vm.updateSurveyStage(stageIdx) { it.copy(fp = v) } },
                onStbd = { v -> vm.updateSurveyStage(stageIdx) { it.copy(fs = v) } },
                onMark = { m -> vm.updateSurveyStage(stageIdx) { it.copy(fwdMark = m) } }
            )
            Spacer(Modifier.height(6.dp))
            DraftStationRow(
                station = "MID",
                portVal = sv.mp,
                stbdVal = sv.ms,
                markSet = sv.midMark,
                strings = strings,
                onPort = { v -> vm.updateSurveyStage(stageIdx) { it.copy(mp = v) } },
                onStbd = { v -> vm.updateSurveyStage(stageIdx) { it.copy(ms = v) } },
                onMark = { m -> vm.updateSurveyStage(stageIdx) { it.copy(midMark = m) } }
            )
            Spacer(Modifier.height(6.dp))
            DraftStationRow(
                station = "AFT",
                portVal = sv.ap,
                stbdVal = sv.aftStbd,
                markSet = sv.aftMark,
                strings = strings,
                onPort = { v -> vm.updateSurveyStage(stageIdx) { it.copy(ap = v) } },
                onStbd = { v -> vm.updateSurveyStage(stageIdx) { it.copy(aftStbd = v) } },
                onMark = { m -> vm.updateSurveyStage(stageIdx) { it.copy(aftMark = m) } }
            )
        }

        // Hydrostatics Mode & Dock Density
        MaritimeCard(title = strings.hydrostaticsSource) {
            SegmentedBar(
                options = listOf(
                    "csv" to strings.hydroTableMode,
                    "manual" to strings.hydroManualMode
                ),
                selectedKey = sv.hydroMode,
                onSelect = { mode -> vm.updateSurveyStage(stageIdx) { it.copy(hydroMode = mode) } }
            )
            Spacer(Modifier.height(10.dp))
            NumInputField(
                label = strings.dockDensity,
                value = sv.dockDens,
                decimals = 4,
                onValueChange = { d -> vm.updateSurveyStage(stageIdx) { it.copy(dockDens = d) } },
                modifier = Modifier.fillMaxWidth()
            )

            if (sv.hydroMode == "manual") {
                Spacer(Modifier.height(10.dp))
                val mh = sv.manualHydro
                Text(
                    "Block 1: Draft / Disp / TPC / LCF",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumInputField("d₁ (m)", mh.draftLo, { v ->
                        vm.updateSurveyStage(stageIdx) { it.copy(manualHydro = mh.copy(draftLo = v)) }
                    }, Modifier.weight(1f), 3)
                    NumInputField("d₂ (m)", mh.draftHi, { v ->
                        vm.updateSurveyStage(stageIdx) { it.copy(manualHydro = mh.copy(draftHi = v)) }
                    }, Modifier.weight(1f), 3)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumInputField("Disp₁", mh.dispLo, { v ->
                        vm.updateSurveyStage(stageIdx) { it.copy(manualHydro = mh.copy(dispLo = v)) }
                    }, Modifier.weight(1f), 2)
                    NumInputField("Disp₂", mh.dispHi, { v ->
                        vm.updateSurveyStage(stageIdx) { it.copy(manualHydro = mh.copy(dispHi = v)) }
                    }, Modifier.weight(1f), 2)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumInputField("TPC₁", mh.tpcLo, { v ->
                        vm.updateSurveyStage(stageIdx) { it.copy(manualHydro = mh.copy(tpcLo = v)) }
                    }, Modifier.weight(1f), 2)
                    NumInputField("TPC₂", mh.tpcHi, { v ->
                        vm.updateSurveyStage(stageIdx) { it.copy(manualHydro = mh.copy(tpcHi = v)) }
                    }, Modifier.weight(1f), 2)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumInputField("LCF₁", mh.lcfLo, { v ->
                        vm.updateSurveyStage(stageIdx) { it.copy(manualHydro = mh.copy(lcfLo = v)) }
                    }, Modifier.weight(1f), 3)
                    NumInputField("LCF₂", mh.lcfHi, { v ->
                        vm.updateSurveyStage(stageIdx) { it.copy(manualHydro = mh.copy(lcfHi = v)) }
                    }, Modifier.weight(1f), 3)
                }
            }
        }

        // Deductibles Card
        MaritimeCard(title = strings.deductiblesTitle) {
            val d = sv.deductibles
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumInputField("BW", d.bw, { v ->
                    vm.updateSurveyStage(stageIdx) { it.copy(deductibles = d.copy(bw = v ?: 0.0)) }
                }, Modifier.weight(1f), 1)
                NumInputField("FW", d.fw, { v ->
                    vm.updateSurveyStage(stageIdx) { it.copy(deductibles = d.copy(fw = v ?: 0.0)) }
                }, Modifier.weight(1f), 1)
                NumInputField("HSFO", d.hsfo, { v ->
                    vm.updateSurveyStage(stageIdx) { it.copy(deductibles = d.copy(hsfo = v ?: 0.0)) }
                }, Modifier.weight(1f), 1)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumInputField("VLSFO", d.vlsfo, { v ->
                    vm.updateSurveyStage(stageIdx) { it.copy(deductibles = d.copy(vlsfo = v ?: 0.0)) }
                }, Modifier.weight(1f), 1)
                NumInputField("LSMGO", d.lsmgo, { v ->
                    vm.updateSurveyStage(stageIdx) { it.copy(deductibles = d.copy(lsmgo = v ?: 0.0)) }
                }, Modifier.weight(1f), 1)
                NumInputField("LO/Oth", d.lo + d.other, { v ->
                    vm.updateSurveyStage(stageIdx) { it.copy(deductibles = d.copy(lo = v ?: 0.0, other = 0.0)) }
                }, Modifier.weight(1f), 1)
            }
        }

        // Live Rust Survey Result Card
        MaritimeCard(title = strings.liveSurveyResult) {
            if (!res.valid) {
                AlertBanner(res.error ?: "Incomplete survey inputs", isError = true)
            } else {
                val g = res.geom!!
                val h = res.hydro!!
                KeyValueRow(strings.quarterMean, "${fmt(g.quarterMean, 4)} m")
                KeyValueRow(strings.trueTrim, "${fmtSigned(g.trueTrim, 3)} m")
                KeyValueRow(strings.hogSag, "${fmtSigned(g.hogSag, 3)} m")
                KeyValueRow("Disp (Table) • ${h.note}", "${fmtComma(h.disp, 2)} mt")
                KeyValueRow(strings.firstTrimCorr, "${fmtSigned(res.firstTrimCorr, 2)} mt")
                KeyValueRow(strings.secondTrimCorr, "${fmtSigned(res.secondTrimCorr, 2)} mt")
                KeyValueRow(strings.densityCorr, "${fmtSigned(res.densityCorr, 2)} mt")
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                KeyValueRow(strings.correctedDisp, "${fmtComma(res.correctedDisp, 2)} mt", highlight = true)
                KeyValueRow(strings.netDisp, "${fmtComma(res.netDisp, 2)} mt", highlight = true)
                ui.surveyResult.loadedCargo?.let { cargo ->
                    val lbl = if (ui.surveyResult.isDischarging) strings.cargoDischarged else strings.cargoLoaded
                    KeyValueRow("$lbl (${ui.surveyResult.sourceLabel})", "${fmtComma(cargo, 2)} mt", highlight = true)
                }
                ui.surveyResult.remainingCargo?.let { rem ->
                    KeyValueRow(strings.remainingBl, "${fmtComma(rem, 1)} mt")
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun DraftStationRow(
    station: String,
    portVal: Double?,
    stbdVal: Double?,
    markSet: String,
    strings: MaritimeStrings,
    onPort: (Double?) -> Unit,
    onStbd: (Double?) -> Unit,
    onMark: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        NumInputField("$station ${strings.portLabel}", portVal, onPort, Modifier.weight(1f), 3)
        NumInputField("$station ${strings.stbdLabel}", stbdVal, onStbd, Modifier.weight(1f), 3)
        SegmentedBar(
            options = listOf("A" to "A", "B" to "B"),
            selectedKey = markSet,
            onSelect = onMark,
            modifier = Modifier
                .weight(0.65f)
                .padding(top = 8.dp)
        )
    }
}
