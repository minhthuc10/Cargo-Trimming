package com.maritime.cargotrimming.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.maritime.cargotrimming.viewmodel.ActiveOverlay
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
    var manualStep by remember { mutableStateOf<Double?>(1.0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Sub-tab: Drafts | Deductibles + Quick Save/Archive
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            SegmentedBar(
                options = listOf("0" to strings.tabSurvey, "1" to strings.tabDeductibles),
                selectedKey = ui.surveySubTab.toString(),
                onSelect = { vm.selectSurveySubTab(it.toInt()) },
                modifier = Modifier.weight(1.3f)
            )
            OutlinedButton(onClick = { vm.setSaveSurveyDialogOpen(true) }) {
                Text(strings.saveSurvey, fontSize = 11.sp)
            }
            FilledTonalButton(onClick = { vm.setOverlay(ActiveOverlay.SAVED_SURVEYS) }) {
                Text("(${ui.savedSurveys.size})", fontSize = 11.sp)
            }
        }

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

        if (ui.surveySubTab == 1) {
            // ==================== DEDICATED DEDUCTIBLES VIEW ====================
            val d = sv.deductibles
            MaritimeCard(title = strings.deductiblesTitle) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumInputField("Ballast Water (BW)", d.bw, { v ->
                        vm.updateSurveyStage(stageIdx) { it.copy(deductibles = d.copy(bw = v ?: 0.0)) }
                    }, Modifier.weight(1f), 1)
                    NumInputField("Fresh Water (FW)", d.fw, { v ->
                        vm.updateSurveyStage(stageIdx) { it.copy(deductibles = d.copy(fw = v ?: 0.0)) }
                    }, Modifier.weight(1f), 1)
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumInputField("HSFO", d.hsfo, { v ->
                        vm.updateSurveyStage(stageIdx) { it.copy(deductibles = d.copy(hsfo = v ?: 0.0)) }
                    }, Modifier.weight(1f), 1)
                    NumInputField("VLSFO", d.vlsfo, { v ->
                        vm.updateSurveyStage(stageIdx) { it.copy(deductibles = d.copy(vlsfo = v ?: 0.0)) }
                    }, Modifier.weight(1f), 1)
                    NumInputField("LSMGO", d.lsmgo, { v ->
                        vm.updateSurveyStage(stageIdx) { it.copy(deductibles = d.copy(lsmgo = v ?: 0.0)) }
                    }, Modifier.weight(1f), 1)
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumInputField("Lube Oil (LO)", d.lo, { v ->
                        vm.updateSurveyStage(stageIdx) { it.copy(deductibles = d.copy(lo = v ?: 0.0)) }
                    }, Modifier.weight(1f), 1)
                    NumInputField("Other / Slops", d.other, { v ->
                        vm.updateSurveyStage(stageIdx) { it.copy(deductibles = d.copy(other = v ?: 0.0)) }
                    }, Modifier.weight(1f), 1)
                    NumInputField("Vessel Constant", ui.vessel.constant, { v ->
                        vm.updateVessel { it.copy(constant = v ?: 0.0) }
                    }, Modifier.weight(1f), 1)
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                KeyValueRow("Total Deductibles", "${fmtComma(res.deductiblesTotal, 2)} mt", highlight = true)
                if (res.valid) {
                    KeyValueRow(strings.correctedDisp, "${fmtComma(res.correctedDisp, 2)} mt")
                    KeyValueRow(strings.netDisp, "${fmtComma(res.netDisp, 2)} mt", highlight = true)
                    res.dwt?.let { KeyValueRow(strings.dwtLabel, "${fmtComma(it, 2)} mt") }
                    res.cargoOnBoard?.let { KeyValueRow(strings.cargoOnBoard, "${fmtComma(it, 2)} mt", highlight = true) }
                }
            }
            Spacer(Modifier.height(16.dp))
            return
        }

        // ==================== TAB 1: DRAFT SURVEY ====================
        MaritimeCard(title = strings.observedDrafts) {
            androidx.compose.material3.OutlinedTextField(
                value = sv.date,
                onValueChange = { d -> vm.updateSurveyStage(stageIdx) { it.copy(date = d) } },
                label = { Text("Survey Date (YYYY-MM-DD)", fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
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

        // Perpendicular Corrections Breakdown
        res.geom?.let { g ->
            MaritimeCard(title = "${strings.perpCorrections} (LBM ${fmt(g.lbm, 2)}m)") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text("Stn", fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.7f))
                    Text(strings.meanLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("ΔCorr", fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(strings.corrLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                }
                listOf(
                    Triple("FWD", g.fwdObs, g.fwdCorr to g.fwd),
                    Triple("MID", g.midObs, g.midCorr to g.mid),
                    Triple("AFT", g.aftObs, g.aftCorr to g.aft)
                ).forEach { (st, obs, pair) ->
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
                        Text(st, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.7f))
                        Text("${fmt(obs, 3)}m", fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Text("${fmtSigned(pair.first, 4)}m", fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Text("${fmt(pair.second, 3)}m", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    }
                    HorizontalDivider()
                }
                Spacer(Modifier.height(6.dp))
                KeyValueRow(strings.apparentTrim, "${fmtSigned(g.apparentTrim, 3)} m")
                KeyValueRow(strings.trueTrim, "${fmtSigned(g.trueTrim, 3)} m", highlight = true)
                KeyValueRow("Mean of Means (MoM)", "${fmt(g.meanOfMeans, 4)} m")
                KeyValueRow(strings.quarterMean, "${fmt(g.quarterMean, 4)} m", highlight = true)
                val defTag = if (g.hogSag > 0.001) "Sag" else if (g.hogSag < -0.001) "Hog" else "Even"
                KeyValueRow(strings.hogSag, "${fmtSigned(g.hogSag, 3)} m ($defTag)")
                KeyValueRow(strings.lookupDraft, "${fmt(g.lookupDraft, 4)} m")
            }
        }

        // Hydrostatics Mode (CSV vs 2-Block Manual + LCA Confirm) & Dock Density
        MaritimeCard(title = strings.hydrostaticsSource) {
            SegmentedBar(
                options = listOf("csv" to strings.hydroTableMode, "manual" to strings.hydroManualMode),
                selectedKey = sv.hydroMode,
                onSelect = { mode -> vm.updateSurveyStage(stageIdx) { it.copy(hydroMode = mode) } }
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumInputField(
                    label = strings.dockDensity,
                    value = sv.dockDens,
                    decimals = 4,
                    onValueChange = { d -> vm.updateSurveyStage(stageIdx) { it.copy(dockDens = d) } },
                    modifier = Modifier.weight(1f)
                )
                NumInputField(
                    label = "Constant (mt)",
                    value = ui.vessel.constant,
                    decimals = 1,
                    onValueChange = { c -> vm.updateVessel { it.copy(constant = c ?: 0.0) } },
                    modifier = Modifier.weight(1f)
                )
            }

            if (sv.hydroMode == "manual") {
                val mh = sv.manualHydro
                val lookupD = res.geom?.lookupDraft
                Spacer(Modifier.height(10.dp))
                // Auto-Fill Step Helper
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    NumInputField("Step (m)", manualStep, { manualStep = it }, Modifier.weight(1f), 2)
                    FilledTonalButton(
                        onClick = { vm.autoFillManualHydroBounds(stageIdx, manualStep ?: 1.0) },
                        modifier = Modifier.padding(top = 6.dp)
                    ) {
                        Text(strings.autoFillStep, fontSize = 11.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Block 1: Disp / TPC / LCF @ D = ${fmt(lookupD, 4)} m",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                SegmentedBar(
                    options = listOf("lcf" to "LCF (Midship)", "lca" to "LCA (from AP)"),
                    selectedKey = mh.lcfType,
                    onSelect = { t ->
                        vm.updateSurveyStage(stageIdx) {
                            it.copy(manualHydro = mh.copy(lcfType = t, lcaConfirmed = false, lcaDismissed = false))
                        }
                    },
                    modifier = Modifier.padding(vertical = 4.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumInputField("d₁ (m)", mh.draftLo, { v -> vm.updateSurveyStage(stageIdx) { it.copy(manualHydro = mh.copy(draftLo = v)) } }, Modifier.weight(1f), 3)
                    NumInputField("d₂ (m)", mh.draftHi, { v -> vm.updateSurveyStage(stageIdx) { it.copy(manualHydro = mh.copy(draftHi = v)) } }, Modifier.weight(1f), 3)
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumInputField("Disp₁ (mt)", mh.dispLo, { v -> vm.updateSurveyStage(stageIdx) { it.copy(manualHydro = mh.copy(dispLo = v)) } }, Modifier.weight(1f), 2)
                    NumInputField("Disp₂ (mt)", mh.dispHi, { v -> vm.updateSurveyStage(stageIdx) { it.copy(manualHydro = mh.copy(dispHi = v)) } }, Modifier.weight(1f), 2)
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumInputField("TPC₁", mh.tpcLo, { v -> vm.updateSurveyStage(stageIdx) { it.copy(manualHydro = mh.copy(tpcLo = v)) } }, Modifier.weight(1f), 2)
                    NumInputField("TPC₂", mh.tpcHi, { v -> vm.updateSurveyStage(stageIdx) { it.copy(manualHydro = mh.copy(tpcHi = v)) } }, Modifier.weight(1f), 2)
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumInputField(if (mh.lcfType == "lca") "LCA₁ (AP)" else "LCF₁", mh.lcfLo, { v ->
                        vm.updateSurveyStage(stageIdx) { it.copy(manualHydro = mh.copy(lcfLo = v)) }
                    }, Modifier.weight(1f), 3)
                    NumInputField(if (mh.lcfType == "lca") "LCA₂ (AP)" else "LCF₂", mh.lcfHi, { v ->
                        vm.updateSurveyStage(stageIdx) { it.copy(manualHydro = mh.copy(lcfHi = v)) }
                    }, Modifier.weight(1f), 3)
                }

                // LCA Confirmation Prompt or Confirmed Badge with Reset
                val looksLikeLca = ui.vessel.lbp > 0 && ((mh.lcfLo ?: 0.0) >= ui.vessel.lbp * 0.25 || (mh.lcfHi ?: 0.0) >= ui.vessel.lbp * 0.25)
                val needsConfirm = (mh.lcfType == "lca" && !mh.lcaConfirmed) || (mh.lcfType == "lcf" && looksLikeLca && !mh.lcaDismissed)
                if (needsConfirm && mh.lcfLo != null && mh.lcfHi != null) {
                    Spacer(Modifier.height(6.dp))
                    AlertBanner("LCA (from AP) detected. Confirm conversion to Midship LCF = LBP/2 − LCA:", isError = false)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                        Button(onClick = {
                            vm.updateSurveyStage(stageIdx) {
                                it.copy(manualHydro = mh.copy(lcfType = "lca", lcaConfirmed = true, lcaDismissed = false))
                            }
                        }, modifier = Modifier.weight(1f)) { Text("✓ Convert LCA→LCF", fontSize = 11.sp) }
                        OutlinedButton(onClick = {
                            vm.updateSurveyStage(stageIdx) {
                                it.copy(manualHydro = mh.copy(lcfType = "lcf", lcaConfirmed = false, lcaDismissed = true))
                            }
                        }, modifier = Modifier.weight(1f)) { Text("Keep as LCF", fontSize = 11.sp) }
                    }
                } else if (mh.lcaConfirmed || mh.lcaDismissed) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            if (mh.lcaConfirmed) "✓ Converting LCA (from AP) → Midship LCF" else "✓ Keeping raw LCF values",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                        OutlinedButton(onClick = {
                            vm.updateSurveyStage(stageIdx) {
                                it.copy(manualHydro = mh.copy(lcaConfirmed = false, lcaDismissed = false))
                            }
                        }) { Text("Change", fontSize = 10.sp) }
                    }
                }

                // Block 2: MTC +0.50m & MTC -0.50m (clean 2-column layout for phones)
                Spacer(Modifier.height(10.dp))
                Text(
                    "Block 2A: MTC @ D + 0.50m (${fmt(lookupD?.plus(0.5), 4)} m)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumInputField("d₁ (+0.5m)", mh.mctPDLo, { v -> vm.updateSurveyStage(stageIdx) { it.copy(manualHydro = mh.copy(mctPDLo = v)) } }, Modifier.weight(1f), 2)
                    NumInputField("MTC₁ (+0.5m)", mh.mctPVLo, { v -> vm.updateSurveyStage(stageIdx) { it.copy(manualHydro = mh.copy(mctPVLo = v)) } }, Modifier.weight(1f), 1)
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumInputField("d₂ (+0.5m)", mh.mctPDHi, { v -> vm.updateSurveyStage(stageIdx) { it.copy(manualHydro = mh.copy(mctPDHi = v)) } }, Modifier.weight(1f), 2)
                    NumInputField("MTC₂ (+0.5m)", mh.mctPVHi, { v -> vm.updateSurveyStage(stageIdx) { it.copy(manualHydro = mh.copy(mctPVHi = v)) } }, Modifier.weight(1f), 1)
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    "Block 2B: MTC @ D − 0.50m (${fmt(lookupD?.minus(0.5), 4)} m)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumInputField("d₁ (−0.5m)", mh.mctMDLo, { v -> vm.updateSurveyStage(stageIdx) { it.copy(manualHydro = mh.copy(mctMDLo = v)) } }, Modifier.weight(1f), 2)
                    NumInputField("MTC₁ (−0.5m)", mh.mctMVLo, { v -> vm.updateSurveyStage(stageIdx) { it.copy(manualHydro = mh.copy(mctMVLo = v)) } }, Modifier.weight(1f), 1)
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumInputField("d₂ (−0.5m)", mh.mctMDHi, { v -> vm.updateSurveyStage(stageIdx) { it.copy(manualHydro = mh.copy(mctMDHi = v)) } }, Modifier.weight(1f), 2)
                    NumInputField("MTC₂ (−0.5m)", mh.mctMVHi, { v -> vm.updateSurveyStage(stageIdx) { it.copy(manualHydro = mh.copy(mctMVHi = v)) } }, Modifier.weight(1f), 1)
                }
                res.hydro?.let { h ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Interpolated: Disp ${fmtComma(h.disp, 1)} | TPC ${fmt(h.tpc, 2)} | LCF ${fmtSigned(h.lcfSurvey, 2)}m | MTC+ ${fmt(h.mctP, 1)} / MTC− ${fmt(h.mctM, 1)} | dM/dZ ${fmt(h.dmz, 2)}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Live Draft Survey Result Card
        MaritimeCard(title = strings.liveSurveyResult) {
            SegmentedBar(
                options = listOf("0-2" to strings.compareInitFinal, "0-1" to strings.compareInitInter),
                selectedKey = ui.comparePair,
                onSelect = { vm.updateComparePair(it) }
            )
            Spacer(Modifier.height(8.dp))
            if (!res.valid) {
                AlertBanner(res.error ?: "Incomplete survey inputs", isError = true)
            } else {
                val h = res.hydro!!
                KeyValueRow("Table Disp (${h.note})", "${fmtComma(h.disp, 2)} mt")
                KeyValueRow("TPC / LCF / dM/dZ", "${fmt(h.tpc, 2)} / ${fmtSigned(h.lcfSurvey, 2)}m / ${fmt(h.dmz, 2)}")
                KeyValueRow(strings.firstTrimCorr, "${fmtSigned(res.firstTrimCorr, 2)} mt")
                KeyValueRow(strings.secondTrimCorr, "${fmtSigned(res.secondTrimCorr, 2)} mt")
                KeyValueRow(strings.densityCorr, "${fmtSigned(res.densityCorr, 2)} mt")
                KeyValueRow("Deductibles", "−${fmtComma(res.deductiblesTotal, 2)} mt")
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                KeyValueRow(strings.correctedDisp, "${fmtComma(res.correctedDisp, 2)} mt", highlight = true)
                KeyValueRow(strings.netDisp, "${fmtComma(res.netDisp, 2)} mt", highlight = true)
                res.dwt?.let { KeyValueRow(strings.dwtLabel, "${fmtComma(it, 2)} mt") }
                res.cargoOnBoard?.let { KeyValueRow(strings.cargoOnBoard, "${fmtComma(it, 2)} mt") }
                ui.surveyResult.loadedCargo?.let { cargo ->
                    val lbl = if (ui.surveyResult.isDischarging) strings.cargoDischarged else strings.cargoLoaded
                    KeyValueRow("$lbl (${ui.surveyResult.sourceLabel})", "${fmtComma(cargo, 2)} mt", highlight = true)
                }
                ui.surveyResult.remainingCargo?.let { rem ->
                    KeyValueRow(strings.remainingBl, "${fmtComma(rem, 1)} mt")
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { vm.sendCurrentSurveyToTrimming() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(strings.sendToTrimming)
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
