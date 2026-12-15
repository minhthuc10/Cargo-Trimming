package com.maritime.cargotrimming.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maritime.cargotrimming.i18n.MaritimeStrings
import com.maritime.cargotrimming.model.SurveyPdfLedgerItem
import com.maritime.cargotrimming.ui.components.MaritimeCard
import com.maritime.cargotrimming.ui.components.NumInputField
import com.maritime.cargotrimming.ui.components.SegmentedBar
import com.maritime.cargotrimming.ui.components.fmt
import com.maritime.cargotrimming.ui.components.fmtComma
import com.maritime.cargotrimming.ui.theme.MaritimeAmber
import com.maritime.cargotrimming.ui.theme.NavyDark
import com.maritime.cargotrimming.ui.theme.SkyTint
import com.maritime.cargotrimming.viewmodel.ActiveOverlay
import com.maritime.cargotrimming.viewmodel.AppUiState
import com.maritime.cargotrimming.viewmodel.MaritimeViewModel

@Composable
fun ReportScreen(
    ui: AppUiState,
    strings: MaritimeStrings,
    vm: MaritimeViewModel,
    onCopyText: (String) -> Unit,
    onExportPdf: () -> Unit,
    onPrintPdf: () -> Unit
) {
    val rpt = ui.reportModel
    val v = ui.vessel
    val endStageIdx = if (ui.comparePair == "0-1") 1 else 2
    val endStage = ui.surveyResult.stageAt(endStageIdx)
    val initStage = ui.surveyResult.initial
    val endLabelShort = if (ui.comparePair == "0-1") strings.stageIntermediate else strings.stageFinal
    val isVi = ui.lang.code == "vi"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Report Header Form (Single Port Name + Date + Cargo + Target + Signatures + Remarks)
        MaritimeCard(title = if (isVi) "Thông tin Báo cáo Giám định" else "Draft Survey Report Details") {
            OutlinedTextField(
                value = v.pol,
                onValueChange = { s -> vm.updateVessel { it.copy(pol = s) } },
                label = { Text(if (isVi) "Tên cảng (Port)" else "Port Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = ui.surveys[endStageIdx].date,
                onValueChange = { s -> vm.updateSurveyStage(endStageIdx) { it.copy(date = s) } },
                label = { Text(if (isVi) "Ngày giám định ($endLabelShort)" else "Report Date ($endLabelShort Survey)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = v.cargoDesc,
                    onValueChange = { s -> vm.updateVessel { it.copy(cargoDesc = s) } },
                    label = { Text(if (isVi) "Tên hàng" else "Cargo") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                NumInputField(
                    label = if (isVi) "Hàng mục tiêu (MT)" else "Target Cargo (MT)",
                    value = v.targetCargo,
                    onValueChange = { x -> vm.updateVessel { it.copy(targetCargo = x) } },
                    modifier = Modifier.weight(1f),
                    decimals = 1
                )
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("SIGNATURES", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ui.signatures.forEachIndexed { idx, sig ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = sig.enabled,
                        onCheckedChange = { chk -> vm.updateSignatureSlot(idx) { it.copy(enabled = chk) } }
                    )
                    OutlinedTextField(
                        value = sig.label,
                        onValueChange = { s -> vm.updateSignatureSlot(idx) { it.copy(label = s) } },
                        label = { Text(sig.pos, fontSize = 10.sp) },
                        singleLine = true,
                        enabled = sig.enabled,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sig.name,
                        onValueChange = { s -> vm.updateSignatureSlot(idx) { it.copy(name = s) } },
                        label = { Text("Name", fontSize = 10.sp) },
                        singleLine = true,
                        enabled = sig.enabled,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            OutlinedTextField(
                value = ui.reportRemark,
                onValueChange = { vm.updateReportSettings(remark = it) },
                label = { Text(strings.remarksLabel) },
                placeholder = { Text("Enter remarks for this survey...") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // 2. SURVEY SUMMARY — ONLY Initial→Final or Initial→Interm.
        MaritimeCard(title = "SURVEY SUMMARY") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Compare / PDF:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SegmentedBar(
                    options = listOf(
                        "0-2" to strings.compareInitFinal,
                        "0-1" to strings.compareInitInter
                    ),
                    selectedKey = ui.comparePair,
                    onSelect = { pair ->
                        vm.updateComparePair(pair)
                        vm.updateReportSettings(isCompare = true)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))

            // Hero Card 1: Cargo Loaded / Discharged
            val cargoTitle = if (ui.surveyResult.isDischarging) strings.cargoDischarged.uppercase() else strings.cargoLoaded.uppercase()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Text(cargoTitle, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text(
                    ui.surveyResult.loadedCargo?.let { "${fmtComma(it, 2)} mt" } ?: "—",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "$endLabelShort Net − ${strings.stageInitial} Net" +
                        if (initStage.valid && endStage.valid) " (${fmtComma(endStage.netDisp, 1)} − ${fmtComma(initStage.netDisp, 1)})" else "",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Hero Card 2: Remaining to Load
            ui.surveyResult.remainingCargo?.let { rem ->
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaritimeAmber.copy(alpha = 0.12f))
                        .border(1.dp, MaritimeAmber.copy(alpha = 0.32f), RoundedCornerShape(14.dp))
                        .padding(12.dp)
                ) {
                    Text(strings.remainingBl.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaritimeAmber)
                    Text("${fmtComma(rem, 1)} mt", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = MaritimeAmber)
                    val tgt = v.targetCargo
                    val loaded = ui.surveyResult.loadedCargo
                    if (tgt != null && loaded != null) {
                        Text(
                            "Target ${fmtComma(tgt, 0)} − Loaded ${fmtComma(loaded, 1)}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 3. Report Header Banner (Navy)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(NavyDark)
                .padding(14.dp)
        ) {
            Text(
                text = rpt.title,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 16.sp
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                rpt.banner.forEach { b ->
                    Column(modifier = Modifier.weight(1f)) {
                        Text(b.label, color = SkyTint, fontSize = 10.sp)
                        Text(b.value, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 4. Observed Drafts & Perpendicular Correction Table (Port / Stbd / Mean / ΔCorr)
        MaritimeCard(title = strings.observedDrafts) {
            Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                Row(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(vertical = 6.dp, horizontal = 6.dp)
                ) {
                    RptCell("Stn", 44, true)
                    RptCell("Init ${strings.portLabel}", 64, true)
                    RptCell("Init ${strings.stbdLabel}", 64, true)
                    RptCell("Init ${strings.meanLabel}", 64, true)
                    RptCell("Init ΔCorr", 72, true)
                    RptCell("${rpt.endColLabel} P", 64, true)
                    RptCell("${rpt.endColLabel} S", 64, true)
                    RptCell("${rpt.endColLabel} M", 64, true)
                    RptCell("${rpt.endColLabel} ΔCorr", 72, true)
                }
                rpt.observedRows.forEachIndexed { idx, r ->
                    Row(
                        modifier = Modifier
                            .background(
                                if (idx % 2 == 1) MaterialTheme.colorScheme.surfaceVariant
                                else MaterialTheme.colorScheme.surface
                            )
                            .padding(vertical = 5.dp, horizontal = 6.dp)
                    ) {
                        RptCell(r.station, 44, true)
                        RptCell(r.initPort, 64)
                        RptCell(r.initStbd, 64)
                        RptCell(r.initMean, 64)
                        RptCell(r.initCorr, 72, true)
                        RptCell(r.endPort, 64)
                        RptCell(r.endStbd, 64)
                        RptCell(r.endMean, 64)
                        RptCell(r.endCorr, 72, true)
                    }
                    HorizontalDivider()
                }
            }
            if (rpt.observedNote.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(rpt.observedNote, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // 5. Full 2-Column Comparison Ledgers (Calculations, Deductibles, Summary)
        LedgerCard(title = strings.liveSurveyResult, items = rpt.calcRows, endColLabel = rpt.endColLabel)
        LedgerCard(title = strings.deductiblesTitle, items = rpt.deductRows, endColLabel = rpt.endColLabel)
        LedgerCard(title = strings.reportTitle, items = rpt.resultRows, endColLabel = rpt.endColLabel)

        // 6. Bridge to Cargo Trimming Card
        MaritimeCard(
            title = "BRIDGE TO CARGO TRIMMING",
            trailing = {
                ui.surveyResult.remainingCargo?.let { rem ->
                    Text("${fmtComma(rem, 1)} mt rem.", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaritimeAmber)
                }
            }
        ) {
            endStage.geom?.let { g ->
                Text(
                    "$endLabelShort drafts (A ${fmt(g.aft, 4)} / M ${fmt(g.mid, 4)} / F ${fmt(g.fwd, 4)} m)",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
            }
            Button(
                onClick = { vm.sendCurrentSurveyToTrimming() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Send Drafts & Remaining Cargo to Trimming →", fontSize = 12.sp)
            }
        }

        // 7. Bottom Save, Copy, Save PDF, Print A4 Actions
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = { vm.setSaveSurveyDialogOpen(true) }, modifier = Modifier.weight(1f)) {
                Text(strings.saveSurvey, fontSize = 12.sp)
            }
            FilledTonalButton(onClick = { vm.setOverlay(ActiveOverlay.SAVED_SURVEYS) }, modifier = Modifier.weight(1f)) {
                Text("${strings.savedSurveys} (${ui.savedSurveys.size})", fontSize = 12.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { onCopyText(vm.generatePlainTextReport()) }, modifier = Modifier.weight(1f)) {
                Text(strings.copyTextReport, fontSize = 12.sp)
            }
            Button(onClick = onExportPdf, modifier = Modifier.weight(1f)) {
                Text(strings.exportPdfA4, fontSize = 12.sp)
            }
        }
        FilledTonalButton(onClick = onPrintPdf, modifier = Modifier.fillMaxWidth()) {
            Text(strings.printA4, fontSize = 12.sp)
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun RptCell(text: String, widthDp: Int, bold: Boolean = false) {
    Text(
        text = text,
        fontSize = 11.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier.width(widthDp.dp)
    )
}

@Composable
private fun LedgerCard(title: String, items: List<SurveyPdfLedgerItem>, endColLabel: String) {
    MaritimeCard(title = title) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("ITEM", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1.3f))
            Text("INITIAL", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(0.9f))
            Text(endColLabel.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(0.9f))
        }
        HorizontalDivider()
        items.forEach { item ->
            if (item.itemType == "band") {
                Text(
                    text = item.label,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                )
            } else {
                val strong = item.tone == "strong"
                val subtle = item.tone == "subtle"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            when {
                                strong -> MaterialTheme.colorScheme.primaryContainer
                                subtle -> MaterialTheme.colorScheme.primary.copy(alpha = 0.07f)
                                else -> Color.Transparent
                            }
                        )
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        item.label,
                        fontSize = 12.sp,
                        fontWeight = if (strong || subtle) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.weight(1.3f)
                    )
                    Text(
                        item.col1,
                        fontSize = 12.sp,
                        fontWeight = if (strong) FontWeight.ExtraBold else FontWeight.SemiBold,
                        modifier = Modifier.weight(0.9f)
                    )
                    if (item.col2.isNotEmpty()) {
                        Text(
                            item.col2,
                            fontSize = 12.sp,
                            fontWeight = if (strong) FontWeight.ExtraBold else FontWeight.SemiBold,
                            modifier = Modifier.weight(0.9f)
                        )
                    }
                }
            }
        }
    }
}
