package com.maritime.cargotrimming.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maritime.cargotrimming.i18n.MaritimeStrings
import com.maritime.cargotrimming.model.SurveyGeometry
import com.maritime.cargotrimming.ui.components.AlertBanner
import com.maritime.cargotrimming.ui.components.KeyValueRow
import com.maritime.cargotrimming.ui.components.MaritimeCard
import com.maritime.cargotrimming.ui.components.NumInputField
import com.maritime.cargotrimming.ui.components.SegmentedBar
import com.maritime.cargotrimming.ui.components.fmt
import com.maritime.cargotrimming.ui.components.fmtComma
import com.maritime.cargotrimming.ui.components.fmtSigned
import com.maritime.cargotrimming.ui.theme.MaritimeAmber
import com.maritime.cargotrimming.viewmodel.ActiveOverlay
import com.maritime.cargotrimming.viewmodel.AppUiState
import com.maritime.cargotrimming.viewmodel.MaritimeViewModel
import kotlin.math.abs

@Composable
fun SurveyScreen(
    ui: AppUiState,
    strings: MaritimeStrings,
    vm: MaritimeViewModel
) {
    val stageIdx = ui.activeSurveyStage
    val sv = ui.surveys[stageIdx]
    val res = ui.surveyResult.stageAt(stageIdx)
    val stageName = when (stageIdx) {
        0 -> strings.stageInitial
        1 -> strings.stageIntermediate
        else -> strings.stageFinal
    }
    var manualStep by remember { mutableStateOf<Double?>(1.0) }

    val marks = ui.vessel.marks
    val hasFwdB = marks.fwdB != null
    val hasMidB = marks.midB != null
    val hasAftB = marks.aftB != null
    val anySetB = hasFwdB || hasMidB || hasAftB
    val usingSetB = (hasFwdB && sv.fwdMark == "B") || (hasMidB && sv.midMark == "B") || (hasAftB && sv.aftMark == "B")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Stage selector: Initial / Intermediate / Final
        SegmentedBar(
            options = listOf(
                "0" to strings.stageInitial,
                "1" to strings.stageIntermediate,
                "2" to strings.stageFinal
            ),
            selectedKey = stageIdx.toString(),
            onSelect = { vm.selectSurveyStage(it.toInt()) }
        )

        // 2. Quick Save / Saved Surveys Archive
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = { vm.setSaveSurveyDialogOpen(true) }, modifier = Modifier.weight(1f)) {
                Text(strings.saveSurvey, fontSize = 12.sp)
            }
            FilledTonalButton(onClick = { vm.setOverlay(ActiveOverlay.SAVED_SURVEYS) }, modifier = Modifier.weight(1f)) {
                Text("${strings.savedSurveys} (${ui.savedSurveys.size})", fontSize = 12.sp)
            }
        }

        // 3. Dock Water Density & Survey Date Row Card
        MaritimeCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NumInputField(
                    label = strings.dockDensity,
                    value = sv.dockDens,
                    decimals = 4,
                    onValueChange = { d -> vm.updateSurveyStage(stageIdx) { it.copy(dockDens = d) } },
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = sv.date,
                    onValueChange = { d -> vm.updateSurveyStage(stageIdx) { it.copy(date = d) } },
                    label = { Text("Survey Date", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 4. Global Mark Offset Selector (Set A / Set B)
        if (anySetB) {
            val enabledNames = listOfNotNull(
                if (hasFwdB) "FWD" else null,
                if (hasMidB) "MID" else null,
                if (hasAftB) "AFT" else null
            )
            val missingNames = listOfNotNull(
                if (!hasFwdB) "FWD" else null,
                if (!hasMidB) "MID" else null,
                if (!hasAftB) "AFT" else null
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Mark offset:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    SegmentedBar(
                        options = listOf(
                            "A" to "Set A",
                            "B" to if (enabledNames.size == 3) "Set B" else "Set B (${enabledNames.joinToString(",")})"
                        ),
                        selectedKey = if (usingSetB) "B" else "A",
                        onSelect = { sel ->
                            vm.updateSurveyStage(stageIdx) {
                                if (sel == "A") {
                                    it.copy(fwdMark = "A", midMark = "A", aftMark = "A")
                                } else {
                                    it.copy(
                                        fwdMark = if (hasFwdB) "B" else "A",
                                        midMark = if (hasMidB) "B" else "A",
                                        aftMark = if (hasAftB) "B" else "A"
                                    )
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (missingNames.isNotEmpty()) {
                    Text(
                        "Set B enabled for ${enabledNames.joinToString(", ")} only (${missingNames.joinToString(", ")} not entered in Vessel Profile).",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 5. Top-Down Ship Hull Draft Input Diagram (PORT — Ship Hull — STBD)
        ShipHullDraftInputCard(
            fp = sv.fp, fs = sv.fs,
            mp = sv.mp, ms = sv.ms,
            ap = sv.ap, aftStbd = sv.aftStbd,
            fwdMark = sv.fwdMark, midMark = sv.midMark, aftMark = sv.aftMark,
            hasFwdB = hasFwdB, hasMidB = hasMidB, hasAftB = hasAftB,
            geom = res.geom,
            strings = strings,
            onFp = { v -> vm.updateSurveyStage(stageIdx) { it.copy(fp = v) } },
            onFs = { v -> vm.updateSurveyStage(stageIdx) { it.copy(fs = v) } },
            onMp = { v -> vm.updateSurveyStage(stageIdx) { it.copy(mp = v) } },
            onMs = { v -> vm.updateSurveyStage(stageIdx) { it.copy(ms = v) } },
            onAp = { v -> vm.updateSurveyStage(stageIdx) { it.copy(ap = v) } },
            onAs = { v -> vm.updateSurveyStage(stageIdx) { it.copy(aftStbd = v) } },
            onFwdMark = { m -> vm.updateSurveyStage(stageIdx) { it.copy(fwdMark = m) } },
            onMidMark = { m -> vm.updateSurveyStage(stageIdx) { it.copy(midMark = m) } },
            onAftMark = { m -> vm.updateSurveyStage(stageIdx) { it.copy(aftMark = m) } }
        )

        // 6. DRAFTS AT PERPENDICULARS (3-Column Summary Card)
        res.geom?.let { g ->
            MaritimeCard(
                title = "DRAFTS AT PERPENDICULARS",
                trailing = {
                    Text("LBM ${fmt(g.lbm, 2)} m", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    PerpColumn("Draft at FP", g.fwd, g.fwdCorr, Modifier.weight(1f))
                    PerpColumn("Draft at MP", g.mid, g.midCorr, Modifier.weight(1f))
                    PerpColumn("Draft at AP", g.aft, g.aftCorr, Modifier.weight(1f))
                }
            }
        }

        // 7. Hydrostatics Source Bar (Table CSV | Manual)
        MaritimeCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val tblLbl = if (sv.hydroMode == "csv") {
                    "Table (${ui.vessel.hydrostatics.size} rows)" + (res.geom?.let { " @ ${fmt(it.lookupDraft, 3)}m" } ?: "")
                } else {
                    strings.hydroManualMode
                }
                Text(
                    tblLbl,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                SegmentedBar(
                    options = listOf("csv" to "Table CSV", "manual" to "Manual"),
                    selectedKey = sv.hydroMode,
                    onSelect = { mode -> vm.updateSurveyStage(stageIdx) { it.copy(hydroMode = mode) } },
                    modifier = Modifier.width(168.dp)
                )
            }

            if (sv.hydroMode == "manual") {
                val mh = sv.manualHydro
                val lookupD = res.geom?.lookupDraft
                Spacer(Modifier.height(10.dp))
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
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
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
            }
        }

        // 8. DEDUCTIBLES (Merged Directly Into Survey — Clean Horizontal Rows)
        val d = sv.deductibles
        MaritimeCard(title = "${strings.deductiblesTitle} — $stageName") {
            DeductHorizontalRow("Ballast Water", "Total ballast onboard for selected survey", MaterialTheme.colorScheme.primary, d.bw) { v ->
                vm.updateSurveyStage(stageIdx) { it.copy(deductibles = d.copy(bw = v ?: 0.0)) }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            DeductHorizontalRow("Fresh Water", null, MaritimeAmber, d.fw) { v ->
                vm.updateSurveyStage(stageIdx) { it.copy(deductibles = d.copy(fw = v ?: 0.0)) }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            DeductHorizontalRow("Heavy Fuel Oil (HSFO)", null, MaritimeAmber, d.hsfo) { v ->
                vm.updateSurveyStage(stageIdx) { it.copy(deductibles = d.copy(hsfo = v ?: 0.0)) }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            DeductHorizontalRow("Very Low Sulfur Fuel Oil (VLSFO)", null, MaritimeAmber, d.vlsfo) { v ->
                vm.updateSurveyStage(stageIdx) { it.copy(deductibles = d.copy(vlsfo = v ?: 0.0)) }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            DeductHorizontalRow("Diesel Oil (LSMGO)", null, MaritimeAmber, d.lsmgo) { v ->
                vm.updateSurveyStage(stageIdx) { it.copy(deductibles = d.copy(lsmgo = v ?: 0.0)) }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            DeductHorizontalRow("Lubricating Oil", null, MaritimeAmber, d.lo) { v ->
                vm.updateSurveyStage(stageIdx) { it.copy(deductibles = d.copy(lo = v ?: 0.0)) }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            DeductHorizontalRow("Other Deductions", "Slops, bilge, stores, etc.", MaritimeAmber, d.other) { v ->
                vm.updateSurveyStage(stageIdx) { it.copy(deductibles = d.copy(other = v ?: 0.0)) }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("TOTAL DEDUCTIBLES", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${fmtComma(res.deductiblesTotal, 1)} mt", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = MaritimeAmber)
            }
        }

        // 9. LIVE DRAFT SURVEY RESULT — ACTIVE STAGE ONLY (Structured Ledger)
        MaritimeCard(title = "${strings.liveSurveyResult} — $stageName") {
            if (!res.valid) {
                AlertBanner(res.error ?: "Incomplete survey inputs", isError = true)
            } else {
                val g = res.geom!!
                val h = res.hydro!!
                val defTag = if (g.hogSag > 0.001) "SAG" else if (g.hogSag < -0.001) "HOG" else "EVEN"
                KeyValueRow("Hull Deflection ($defTag)", "${fmt(abs(g.hogSag), 3)} m")

                SectionBand("TRIM CORRECTIONS")
                KeyValueRow("Mean of Means", "${fmt(g.meanOfMeans, 4)} m")
                KeyValueRow("Quarter Mean (MMM)", "${fmt(g.quarterMean, 4)} m", highlight = true)
                KeyValueRow("Actual Trim", "${fmtSigned(g.trueTrim, 3)} m")
                KeyValueRow("Displacement at Mean Draft", "${fmtComma(h.disp, 1)} mt")
                KeyValueRow("TPC at Mean Draft", "${fmt(h.tpc, 2)} t/cm")
                KeyValueRow("LCF (+Aft / −Fwd)", "${fmtSigned(h.lcfSurvey, 2)} m")
                KeyValueRow("MTC at Mean Draft", "${fmtComma(h.mtcMean, 2)} t·m/cm")
                KeyValueRow("Difference of MTC (±0.50m)", "${fmt(h.dmz, 3)} t·m/cm")
                KeyValueRow("1st Trim Correction", "${fmtSigned(res.firstTrimCorr, 1)} mt")
                KeyValueRow("2nd Trim Correction", "${fmtSigned(res.secondTrimCorr, 1)} mt")
                KeyValueRow("Displacement Corrected for Trim", "${fmtComma(res.trimCorrDisp, 1)} mt")

                SectionBand("DENSITY CORRECTION")
                KeyValueRow("Density Correction (${fmt(res.dockDens, 4)} / ${fmt(res.refDens, 3)})", "${fmtSigned(res.densityCorr, 1)} mt")
                HighlightBandRow("Final Displacement", "${fmtComma(res.correctedDisp, 1)} mt", MaterialTheme.colorScheme.primary)

                SectionBand("DEDUCTIBLES & DEADWEIGHT")
                KeyValueRow("Lightship", "${fmtComma(ui.vessel.lightship, 1)} mt")
                res.dwt?.let { KeyValueRow("Deadweight (DWT)", "${fmtComma(it, 1)} mt") }
                KeyValueRow("Total Deductibles", "${fmtComma(res.deductiblesTotal, 1)} mt")
                HighlightBandRow("Net Displacement", "${fmtComma(res.netDisp, 1)} mt", MaterialTheme.colorScheme.primary)

                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Constant (mt)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    NumInputField(
                        label = "Constant",
                        value = ui.vessel.constant,
                        onValueChange = { c -> vm.updateVessel { it.copy(constant = c ?: 0.0) } },
                        modifier = Modifier.width(124.dp),
                        decimals = 1
                    )
                }

                res.cargoOnBoard?.let {
                    HighlightBandRow("Cargo on Board (Est.)", "${fmtComma(it, 1)} mt", MaritimeAmber)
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
private fun PerpColumn(title: String, value: Double, corr: Double, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("${fmt(value, 3)} m", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
        Text("Δ ${fmtSigned(corr, 4)}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DeductHorizontalRow(
    title: String,
    subtitle: String?,
    accent: Color,
    value: Double,
    onChange: (Double?) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(if (subtitle == null) 28.dp else 38.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accent)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) {
                Text(subtitle, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        NumInputField(
            label = "mt",
            value = value,
            onValueChange = onChange,
            modifier = Modifier.width(104.dp),
            decimals = 1
        )
    }
}

@Composable
private fun SectionBand(title: String) {
    Spacer(Modifier.height(4.dp))
    Text(
        title,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
    Spacer(Modifier.height(2.dp))
}

@Composable
private fun HighlightBandRow(label: String, value: String, tint: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = tint)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = tint)
    }
}

@Composable
private fun ShipHullDraftInputCard(
    fp: Double?, fs: Double?,
    mp: Double?, ms: Double?,
    ap: Double?, aftStbd: Double?,
    fwdMark: String, midMark: String, aftMark: String,
    hasFwdB: Boolean, hasMidB: Boolean, hasAftB: Boolean,
    geom: SurveyGeometry?,
    strings: MaritimeStrings,
    onFp: (Double?) -> Unit, onFs: (Double?) -> Unit,
    onMp: (Double?) -> Unit, onMs: (Double?) -> Unit,
    onAp: (Double?) -> Unit, onAs: (Double?) -> Unit,
    onFwdMark: (String) -> Unit, onMidMark: (String) -> Unit, onAftMark: (String) -> Unit
) {
    fun obsMean(p: Double?, s: Double?): Double? = when {
        p != null && s != null -> (p + s) / 2.0
        p != null -> p
        s != null -> s
        else -> null
    }
    val hullStroke = MaterialTheme.colorScheme.primary

    MaritimeCard {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                "◀ ${strings.portLabel.uppercase()}",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(106.dp))
            Text(
                "${strings.stbdLabel.uppercase()} ▶",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(4.dp))
        Box(modifier = Modifier.fillMaxWidth()) {
            // Top-down ship hull outline centered behind the 3 rows
            Canvas(
                modifier = Modifier
                    .width(116.dp)
                    .height(234.dp)
                    .align(Alignment.Center)
            ) {
                val w = size.width
                val h = size.height
                val midX = w / 2f
                val leftX = 6f
                val rightX = w - 6f
                val bowY = 4f
                val shoulderY = h * 0.20f
                val sternCurveY = h * 0.86f
                val sternY = h - 4f

                val path = Path().apply {
                    moveTo(midX, bowY)
                    cubicTo(rightX - 4f, bowY + h * 0.04f, rightX, bowY + h * 0.12f, rightX, shoulderY)
                    lineTo(rightX, sternCurveY)
                    cubicTo(rightX, sternY - 2f, rightX - w * 0.08f, sternY, rightX - w * 0.18f, sternY)
                    lineTo(leftX + w * 0.18f, sternY)
                    cubicTo(leftX + w * 0.08f, sternY, leftX, sternY - 2f, leftX, sternCurveY)
                    lineTo(leftX, shoulderY)
                    cubicTo(leftX, bowY + h * 0.12f, leftX + 4f, bowY + h * 0.04f, midX, bowY)
                    close()
                }
                drawPath(path, color = hullStroke.copy(alpha = 0.08f))
                drawPath(path, color = hullStroke.copy(alpha = 0.7f), style = Stroke(width = 3.5f))
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HullStationRow("FWD", fp, fs, fwdMark, hasFwdB, geom?.fwdObs ?: obsMean(fp, fs), onFp, onFs, onFwdMark)
                HullStationRow("MID", mp, ms, midMark, hasMidB, geom?.midObs ?: obsMean(mp, ms), onMp, onMs, onMidMark)
                HullStationRow("AFT", ap, aftStbd, aftMark, hasAftB, geom?.aftObs ?: obsMean(ap, aftStbd), onAp, onAs, onAftMark)
            }
        }
    }
}

@Composable
private fun HullStationRow(
    label: String,
    portVal: Double?,
    stbdVal: Double?,
    mark: String,
    hasB: Boolean,
    meanVal: Double?,
    onPort: (Double?) -> Unit,
    onStbd: (Double?) -> Unit,
    onMark: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        NumInputField("m", portVal, onPort, Modifier.weight(1f), 3)
        Box(Modifier.size(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        Column(
            modifier = Modifier.width(88.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(meanVal?.let { "${fmt(it, 3)} m" } ?: "—", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                MarkMiniPill("A", active = mark != "B", enabled = true) { onMark("A") }
                MarkMiniPill("B", active = mark == "B", enabled = hasB) { if (hasB) onMark("B") }
            }
        }
        Box(Modifier.size(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        NumInputField("m", stbdVal, onStbd, Modifier.weight(1f), 3)
    }
}

@Composable
private fun MarkMiniPill(title: String, active: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(
                if (active) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(
            title,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) Color.White
            else if (enabled) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        )
    }
}
