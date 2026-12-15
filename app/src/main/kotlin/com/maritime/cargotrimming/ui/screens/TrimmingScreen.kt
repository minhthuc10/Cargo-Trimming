package com.maritime.cargotrimming.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maritime.cargotrimming.i18n.MaritimeStrings
import com.maritime.cargotrimming.ui.components.AlertBanner
import com.maritime.cargotrimming.ui.components.BulkCarrierProfileCanvas
import com.maritime.cargotrimming.ui.components.KeyValueRow
import com.maritime.cargotrimming.ui.components.MaritimeCard
import com.maritime.cargotrimming.ui.components.NumInputField
import com.maritime.cargotrimming.ui.components.SegmentedBar
import com.maritime.cargotrimming.ui.components.fmt
import com.maritime.cargotrimming.ui.components.fmtComma
import com.maritime.cargotrimming.ui.components.fmtSigned
import com.maritime.cargotrimming.ui.components.fmtTrim
import com.maritime.cargotrimming.ui.theme.MaritimeGreen
import com.maritime.cargotrimming.ui.theme.MaritimeRed
import com.maritime.cargotrimming.viewmodel.AppUiState
import com.maritime.cargotrimming.viewmodel.MaritimeViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrimmingScreen(
    ui: AppUiState,
    strings: MaritimeStrings,
    vm: MaritimeViewModel
) {
    val req = ui.trimmingRequest
    val res = ui.trimmingResult
    val stages = res.pouringStages
    val activeStage = stages.getOrNull(ui.activePourStageIdx) ?: stages.lastOrNull()
    val weightsByHold = buildMap {
        if (activeStage != null && activeStage.step > 0) {
            stages.take(activeStage.step + 1).forEach { st ->
                st.holdIdx?.let { h -> put(h, (get(h) ?: 0.0) + st.weightMt) }
            }
        } else {
            res.allocations.forEach { put(it.holdIdx, it.weightMt) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 2-Hold / 3-Hold Mode Toggle
        SegmentedBar(
            options = listOf(
                "2" to strings.trimMode2H,
                "3" to strings.trimMode3H
            ),
            selectedKey = req.mode.toString(),
            onSelect = { m ->
                val modeInt = m.toInt()
                val n = ui.vessel.holds.size
                val defSel = if (modeInt == 3 && n >= 3) listOf(0, (n - 1) / 2, n - 1) else listOf(0, n - 1)
                vm.updateTrimming { it.copy(mode = modeInt, selectedHolds = defSel, pouringSequence = defSel) }
            }
        )

        // Bulk Carrier Side Profile + Hold Picker
        MaritimeCard(title = "${ui.vessel.name} (${ui.vessel.holds.size} Holds)") {
            BulkCarrierProfileCanvas(
                holds = ui.vessel.holds,
                selectedIndices = req.selectedHolds.toSet(),
                weightsByHold = weightsByHold,
                trimM = activeStage?.trim ?: (req.initialAft - req.initialFwd)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "${strings.selectHoldsHint} (${req.selectedHolds.size}/${req.mode})",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (pos in 0 until ui.vessel.holds.size) {
                    val idx = ui.vessel.holds.size - 1 - pos
                    val h = ui.vessel.holds[idx]
                    val selected = req.selectedHolds.contains(idx)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .clickable { vm.toggleHoldSelectionForTrim(idx) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = h.name,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Cargo Source & Draft Inputs
        MaritimeCard(
            title = strings.initialDraftsTrim,
            trailing = {
                FilledTonalButton(onClick = { vm.syncTrimDraftsFromSurvey() }) {
                    Text(strings.syncFromSurvey, fontSize = 11.sp)
                }
            }
        ) {
            SegmentedBar(
                options = listOf(
                    "auto" to strings.cargoSourceAuto,
                    "manual" to strings.cargoSourceManual,
                    "maxdraft" to strings.cargoSourceMaxDraft
                ),
                selectedKey = req.cargoSource,
                onSelect = { src -> vm.updateTrimming { it.copy(cargoSource = src) } }
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumInputField("AFT (m)", req.initialAft, { v ->
                    if (v != null) vm.updateTrimming { it.copy(initialAft = v) }
                }, Modifier.weight(1f), 3)
                NumInputField("MID (m)", req.initialMid, { v ->
                    if (v != null) vm.updateTrimming { it.copy(initialMid = v) }
                }, Modifier.weight(1f), 3)
                NumInputField("FWD (m)", req.initialFwd, { v ->
                    if (v != null) vm.updateTrimming { it.copy(initialFwd = v) }
                }, Modifier.weight(1f), 3)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumInputField(strings.requiredTrim, req.reqTrimValue, { v ->
                    if (v != null) vm.updateTrimming { it.copy(reqTrimValue = v) }
                }, Modifier.weight(1f), 2)
                if (req.cargoSource == "manual") {
                    NumInputField("Cargo W (mt)", req.manualCargoMt, { v ->
                        vm.updateTrimming { it.copy(manualCargoMt = v) }
                    }, Modifier.weight(1f), 1)
                } else if (req.cargoSource == "maxdraft") {
                    NumInputField(strings.maxMidDraft, req.maxMidDraftM, { v ->
                        vm.updateTrimming { it.copy(maxMidDraftM = v) }
                    }, Modifier.weight(1f), 2)
                }
            }
            Spacer(Modifier.height(8.dp))
            SegmentedBar(
                options = listOf(
                    "STERN" to strings.byStern,
                    "EVEN" to strings.evenKeel,
                    "HEAD" to strings.byHead
                ),
                selectedKey = req.reqTrimDir,
                onSelect = { d -> vm.updateTrimming { it.copy(reqTrimDir = d) } }
            )

            if (req.mode == 3) {
                Spacer(Modifier.height(10.dp))
                Text(strings.constraint3h, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                SegmentedBar(
                    options = listOf(
                        "EQUAL_MID" to strings.equalMid,
                        "FIXED" to strings.fixedHold,
                        "RATIO" to strings.ratioHold
                    ),
                    selectedKey = req.constraint3h,
                    onSelect = { c -> vm.updateTrimming { it.copy(constraint3h = c) } }
                )
                if (req.constraint3h == "FIXED") {
                    Spacer(Modifier.height(6.dp))
                    NumInputField("Fixed Tonnage (mt)", req.fixedWeightMt, { v ->
                        if (v != null) vm.updateTrimming { it.copy(fixedWeightMt = v) }
                    }, Modifier.fillMaxWidth(), 1)
                } else if (req.constraint3h == "RATIO") {
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumInputField("Ratio A (%)", req.ratioA, { v ->
                            if (v != null) vm.updateTrimming { it.copy(ratioA = v) }
                        }, Modifier.weight(1f), 1)
                        NumInputField("Ratio B (%)", req.ratioB, { v ->
                            if (v != null) vm.updateTrimming { it.copy(ratioB = v) }
                        }, Modifier.weight(1f), 1)
                    }
                }
            }
        }

        // Trimming Solver Output
        MaritimeCard(title = "${strings.holdDistribution} (W = ${fmtComma(res.totalCargoMt, 1)} mt)") {
            if (!res.valid) {
                AlertBanner(res.error ?: "Invalid trimming parameters", isError = true)
            } else {
                res.warnings.forEach { w ->
                    AlertBanner(w, isError = false)
                    Spacer(Modifier.height(6.dp))
                }
                res.allocations.forEach { a ->
                    val neg = a.weightMt < -0.001
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (neg) MaritimeRed.copy(alpha = 0.12f)
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(a.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(
                                "LCG ${fmtSigned(a.lcgMid, 2)}m • ΔT ${fmtSigned(a.dTrim, 3)}m",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "${fmtComma(a.weightMt, 1)} mt",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                color = if (neg) MaritimeRed else MaritimeGreen
                            )
                            Text("${fmt(a.sharePct, 1)}%", fontSize = 11.sp)
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                val fin = stages.lastOrNull()
                if (fin != null) {
                    KeyValueRow("Final AFT / MID / FWD", "${fmt(fin.da, 2)} / ${fmt(fin.dm, 2)} / ${fmt(fin.df, 2)} m", true)
                    KeyValueRow("Final QM / Trim", "${fmt(fin.qm, 2)} m • ${fmtTrim(fin.trim)}", true)
                }
            }
        }

        // Pouring Sequence Simulator
        if (res.valid && stages.isNotEmpty()) {
            MaritimeCard(
                title = strings.pouringSequence,
                trailing = {
                    FilledTonalButton(onClick = { vm.swapPouringSequence() }) {
                        Text(strings.swapOrder, fontSize = 11.sp)
                    }
                }
            ) {
                stages.forEachIndexed { idx, st ->
                    val isSelected = idx == ui.activePourStageIdx
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { vm.setActivePourStage(idx) }
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(st.label, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                if (st.step == 0) "Init" else "+${fmtComma(st.weightMt, 1)} mt",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 13.sp
                            )
                        }
                        Text(
                            "AFT ${fmt(st.da, 2)} | MID ${fmt(st.dm, 2)} | FWD ${fmt(st.df, 2)} | QM ${fmt(st.qm, 2)} | ${fmtTrim(st.trim)}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (st.flag.isNotEmpty()) {
                            Text(st.flag, fontSize = 11.sp, color = MaritimeRed, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
