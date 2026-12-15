package com.maritime.cargotrimming.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
    vm: MaritimeViewModel,
    onCopyReport: (String) -> Unit
) {
    val req = ui.trimmingRequest
    val res = ui.trimmingResult
    val stages = res.pouringStages
    val activeStage = stages.getOrNull(ui.activePourStageIdx) ?: stages.lastOrNull()
    val dimScale = if (ui.tableDimUnit == "cm") 100.0 else 1.0
    val dimDec = if (ui.tableDimUnit == "cm") 2 else 3
    val dimLbl = ui.tableDimUnit

    val weightsByHold = buildMap {
        if (activeStage != null && activeStage.step > 0) {
            stages.take(activeStage.step + 1).forEach { st ->
                st.holdIdx?.let { h -> put(h, (get(h) ?: 0.0) + st.weightMt) }
            }
        } else if (activeStage == null) {
            res.allocations.forEach { put(it.holdIdx, it.weightMt) }
        }
    }

    val validSel = req.selectedHolds.filter { it in ui.vessel.holds.indices }.sorted()
    val slotNames = List(3) { s -> validSel.getOrNull(s)?.let { ui.vessel.holds[it].name } ?: "H${s + 1}" }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 2-Hold / 3-Hold Mode Toggle
        SegmentedBar(
            options = if (ui.vessel.holds.size >= 3) {
                listOf("2" to strings.trimMode2H, "3" to strings.trimMode3H)
            } else {
                listOf("2" to strings.trimMode2H)
            },
            selectedKey = req.mode.toString(),
            onSelect = { m -> vm.setTrimMode(m.toInt()) }
        )

        // Bulk Carrier Side Profile + Stage Preview Bar + Hold Picker
        MaritimeCard(
            title = "${ui.vessel.name} (${ui.vessel.holds.size} Holds)",
            trailing = {
                Text(
                    activeStage?.let { "${it.label}: ${fmtTrim(it.trim)}" } ?: fmtTrim(req.initialAft - req.initialFwd),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        ) {
            BulkCarrierProfileCanvas(
                holds = ui.vessel.holds,
                selectedIndices = req.selectedHolds.toSet(),
                weightsByHold = weightsByHold,
                trimM = activeStage?.trim ?: (req.initialAft - req.initialFwd)
            )
            if (stages.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    stages.forEachIndexed { idx, st ->
                        val lbl = if (idx == 0) "Initial" else if (idx == stages.lastIndex) "S$idx Final" else "S$idx: ${st.holdName ?: ""}"
                        val sel = idx == ui.activePourStageIdx
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { vm.setActivePourStage(idx) }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                lbl,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "${strings.selectHoldsHint} (${validSel.size}/${req.mode})",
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
                            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { vm.toggleHoldSelectionForTrim(idx) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = h.name,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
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
            Spacer(Modifier.height(8.dp))

            when (req.cargoSource) {
                "auto" -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumInputField(
                            label = "Target Cargo B/L (mt)",
                            value = ui.vessel.targetCargo,
                            onValueChange = { v -> vm.updateVessel { it.copy(targetCargo = v) } },
                            modifier = Modifier.weight(1f),
                            decimals = 1
                        )
                        Column(modifier = Modifier.weight(1f).padding(top = 8.dp)) {
                            Text("Remaining W", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                ui.surveyResult.remainingCargo?.let { "${fmtComma(it, 1)} mt" } ?: "Complete Survey",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                "manual" -> {
                    NumInputField("Cargo to Load W (mt)", req.manualCargoMt, { v ->
                        vm.updateTrimming { it.copy(manualCargoMt = v) }
                    }, Modifier.fillMaxWidth(), 1)
                }
                else -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumInputField(strings.maxMidDraft, req.maxMidDraftM, { v ->
                            vm.updateTrimming { it.copy(maxMidDraftM = v) }
                        }, Modifier.weight(1f), 2)
                        Column(modifier = Modifier.weight(1f).padding(top = 8.dp)) {
                            Text("Max Cargo (Newton)", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                res.maxDraftRefinedW?.let { "${fmtComma(it, 1)} mt" } ?: "—",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    res.exceedsBlByMt?.let { over ->
                        Spacer(Modifier.height(6.dp))
                        AlertBanner(
                            "Max cargo by Loadline exceeds B/L remaining by +${fmtComma(over, 1)} mt. Choose target tonnage:",
                            isError = false
                        )
                        Spacer(Modifier.height(4.dp))
                        SegmentedBar(
                            options = listOf("max" to strings.loadToMaxDraft, "bl" to strings.limitToBl),
                            selectedKey = req.maxDraftCapMode,
                            onSelect = { m -> vm.updateTrimming { it.copy(maxDraftCapMode = m) } }
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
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
            val initQmLive = (req.initialAft + req.initialFwd + 6.0 * req.initialMid) / 8.0
            val initTrimLive = req.initialAft - req.initialFwd
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Init QM ${fmt(initQmLive, 3)}m • Trim ${fmtTrim(initTrimLive)} • ρ ${fmt(req.dockDens ?: ui.vessel.refDens, 4)} (${req.dockDensSource})",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(8.dp))
            NumInputField(strings.requiredTrim, req.reqTrimValue, { v ->
                if (v != null) vm.updateTrimming { it.copy(reqTrimValue = v) }
            }, Modifier.fillMaxWidth(), 2)
            Spacer(Modifier.height(8.dp))
            SegmentedBar(
                options = listOf("STERN" to strings.byStern, "EVEN" to strings.evenKeel, "HEAD" to strings.byHead),
                selectedKey = req.reqTrimDir,
                onSelect = { d -> vm.updateTrimming { it.copy(reqTrimDir = d) } }
            )

            // Full 3-Hold Constraint Controls
            if (req.mode == 3) {
                Spacer(Modifier.height(10.dp))
                Text(strings.constraint3h, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(4.dp))
                SegmentedBar(
                    options = listOf("EQUAL_MID" to strings.equalMid, "FIXED" to strings.fixedHold, "RATIO" to strings.ratioHold),
                    selectedKey = req.constraint3h,
                    onSelect = { c -> vm.updateTrimming { it.copy(constraint3h = c) } }
                )
                if (req.constraint3h == "FIXED") {
                    Spacer(Modifier.height(6.dp))
                    SegmentedBar(
                        options = listOf("0" to slotNames[0], "1" to slotNames[1], "2" to slotNames[2]),
                        selectedKey = req.fixedSlot.toString(),
                        onSelect = { s -> vm.updateTrimming { it.copy(fixedSlot = s.toInt()) } }
                    )
                    Spacer(Modifier.height(6.dp))
                    NumInputField("Fixed Tonnage for ${slotNames[req.fixedSlot.coerceIn(0, 2)]} (mt)", req.fixedWeightMt, { v ->
                        if (v != null) vm.updateTrimming { it.copy(fixedWeightMt = v) }
                    }, Modifier.fillMaxWidth(), 1)
                } else if (req.constraint3h == "RATIO") {
                    Spacer(Modifier.height(6.dp))
                    val curPair = "${req.ratioSlotA}-${req.ratioSlotB}"
                    SegmentedBar(
                        options = listOf(
                            "0-1" to "${slotNames[0]}:${slotNames[1]}",
                            "1-2" to "${slotNames[1]}:${slotNames[2]}",
                            "0-2" to "${slotNames[0]}:${slotNames[2]}"
                        ),
                        selectedKey = curPair,
                        onSelect = { pair ->
                            val parts = pair.split("-").map { it.toInt() }
                            vm.updateTrimming { it.copy(ratioSlotA = parts[0], ratioSlotB = parts[1]) }
                        }
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumInputField("Ratio ${slotNames[req.ratioSlotA.coerceIn(0, 2)]} (%)", req.ratioA, { v ->
                            if (v != null) vm.updateTrimming { it.copy(ratioA = v) }
                        }, Modifier.weight(1f), 1)
                        NumInputField("Ratio ${slotNames[req.ratioSlotB.coerceIn(0, 2)]} (%)", req.ratioB, { v ->
                            if (v != null) vm.updateTrimming { it.copy(ratioB = v) }
                        }, Modifier.weight(1f), 1)
                    }
                }
            }
        }

        // Trimming Solver Output & Step Formulas
        MaritimeCard(
            title = "${strings.holdDistribution} (W = ${fmtComma(res.totalCargoMt, 1)} mt)",
            trailing = {
                if (res.valid) {
                    FilledTonalButton(onClick = { onCopyReport(vm.generateTrimmingTextReport()) }) {
                        Text(strings.copyTrimReport, fontSize = 11.sp)
                    }
                }
            }
        ) {
            if (!res.valid) {
                AlertBanner(res.error ?: "Invalid trimming parameters", isError = true)
            } else {
                res.warnings.forEach { w ->
                    AlertBanner(w, isError = false)
                    Spacer(Modifier.height(6.dp))
                }
                res.allocations.forEach { a ->
                    val neg = a.weightMt < -0.001
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (neg) MaritimeRed.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant)
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${a.name} (LCG ${fmtSigned(a.lcgMid, 2)}m)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                "${fmtComma(a.weightMt, 1)} mt (${fmt(a.sharePct, 1)}%)",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                color = if (neg) MaritimeRed else MaritimeGreen
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { (a.sharePct / 100.0).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "ΔdA ${fmtSigned(a.dA, 3)}m | ΔdM ${fmtSigned(a.dM, 3)}m | ΔdF ${fmtSigned(a.dF, 3)}m | ΔT ${fmtSigned(a.dTrim, 3)}m",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                KeyValueRow("QM₀ → Mid-QM", "${fmt(res.initQm, 3)}m → ${fmt(res.midQm, 3)}m")
                KeyValueRow("MTC / TPC / LCF (ρ ${fmt(res.dockDens, 4)})", "${fmt(res.mtcEff, 1)} / ${fmt(res.tpcEff, 2)} / ${fmtSigned(res.lcfMid, 2)}m")
                KeyValueRow("ΔTrim Required", "${fmtSigned(res.reqDeltaTrimM, 3)} m (${fmtTrim(res.initTrimM)} → ${fmtTrim(res.reqTrimM)})")
                res.reqLcgMid?.let { rlcg ->
                    KeyValueRow("Required Cargo LCG", "${fmtSigned(rlcg, 3)} m (M ${fmtComma(res.trimMomentTm, 0)} t·m)")
                }
                if (res.constraintNote.isNotEmpty()) {
                    KeyValueRow("Constraint", res.constraintNote)
                }
                stages.lastOrNull()?.let { fin ->
                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    KeyValueRow("Final AFT / MID / FWD", "${fmt(fin.da, 2)} / ${fmt(fin.dm, 2)} / ${fmt(fin.df, 2)} m", true)
                    KeyValueRow("Final QM / Trim", "${fmt(fin.qm, 2)} m • ${fmtTrim(fin.trim)}", true)
                }
                res.infoNotes.forEach { note ->
                    Spacer(Modifier.height(4.dp))
                    Text("ℹ $note", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Pouring Sequence Simulator with ◀/▶ Reorder & Presets
        if (res.valid && stages.isNotEmpty()) {
            MaritimeCard(title = strings.pouringSequence) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    if (req.mode == 2) {
                        FilledTonalButton(onClick = { vm.applyPouringPreset("swap2") }) {
                            Text(strings.swapOrder, fontSize = 11.sp)
                        }
                    } else {
                        OutlinedButton(onClick = { vm.applyPouringPreset("fwd3") }, modifier = Modifier.weight(1f)) { Text("F→A", fontSize = 11.sp) }
                        OutlinedButton(onClick = { vm.applyPouringPreset("aft3") }, modifier = Modifier.weight(1f)) { Text("A→F", fontSize = 11.sp) }
                        OutlinedButton(onClick = { vm.applyPouringPreset("mid3") }, modifier = Modifier.weight(1f)) { Text("Mid 1st", fontSize = 11.sp) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                // Reorder pills
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    req.pouringSequence.forEachIndexed { pos, hIdx ->
                        val hName = ui.vessel.holds.getOrNull(hIdx)?.name ?: "H${hIdx + 1}"
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("${pos + 1}. $hName", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text(
                                " ◀ ",
                                fontSize = 12.sp,
                                color = if (pos > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.clickable(enabled = pos > 0) { vm.movePouringHold(pos, -1) }
                            )
                            Text(
                                " ▶ ",
                                fontSize = 12.sp,
                                color = if (pos < req.pouringSequence.lastIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.clickable(enabled = pos < req.pouringSequence.lastIndex) { vm.movePouringHold(pos, 1) }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))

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
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(st.label, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                if (st.step == 0) "Init" else "+${fmtComma(st.weightMt, 1)} mt",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 13.sp
                            )
                        }
                        if (st.step > 0 && st.tableDa != null && st.tableDf != null) {
                            Text(
                                "Table: ΔA ${fmtSigned(st.tableDa * dimScale, dimDec)} / ΔF ${fmtSigned(st.tableDf * dimScale, dimDec)} $dimLbl/${fmt(st.unitW, 0)}t • Step ΔA ${fmtSigned(st.stepDa, 3)} | ΔM ${fmtSigned(st.stepDm, 3)} | ΔF ${fmtSigned(st.stepDf, 3)}m",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            "AFT ${fmt(st.da, 2)} | MID ${fmt(st.dm, 2)} | FWD ${fmt(st.df, 2)} | QM ${fmt(st.qm, 2)} | ${fmtTrim(st.trim)}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (st.flag.isNotEmpty()) {
                            Text("⚠ ${st.flag}", fontSize = 11.sp, color = MaritimeRed, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
