package com.maritime.cargotrimming.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    val modeKey = when {
        ui.reportIsCompare && ui.comparePair == "0-2" -> "cmp_fin"
        ui.reportIsCompare && ui.comparePair == "0-1" -> "cmp_int"
        else -> "single"
    }
    var showVoyageEditor by remember { mutableStateOf(false) }
    val activeDateStageIdx = if (ui.reportIsCompare) {
        if (ui.comparePair == "0-1") 1 else 2
    } else {
        ui.reportSingleStageIdx.coerceIn(0, 2)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SegmentedBar(
            options = listOf(
                "cmp_fin" to strings.compareInitFinal,
                "cmp_int" to strings.compareInitInter,
                "single" to strings.singleStage
            ),
            selectedKey = modeKey,
            onSelect = { k ->
                when (k) {
                    "cmp_fin" -> {
                        vm.updateComparePair("0-2")
                        vm.updateReportSettings(isCompare = true)
                    }
                    "cmp_int" -> {
                        vm.updateComparePair("0-1")
                        vm.updateReportSettings(isCompare = true)
                    }
                    else -> vm.updateReportSettings(isCompare = false, singleIdx = ui.activeSurveyStage)
                }
            }
        )

        if (!ui.reportIsCompare) {
            SegmentedBar(
                options = listOf(
                    "0" to strings.stageInitial,
                    "1" to strings.stageIntermediate,
                    "2" to strings.stageFinal
                ),
                selectedKey = ui.reportSingleStageIdx.toString(),
                onSelect = { k -> vm.updateReportSettings(isCompare = false, singleIdx = k.toIntOrNull() ?: 2) }
            )
        }

        // Export & Print Actions (Rust PDF + A4 Print + Plain Text)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(
                onClick = { onCopyText(vm.generatePlainTextReport()) },
                modifier = Modifier.weight(1f)
            ) {
                Text(strings.copyTextReport, fontSize = 11.sp)
            }
            FilledTonalButton(
                onClick = onPrintPdf,
                modifier = Modifier.weight(0.95f)
            ) {
                Text(strings.printA4, fontSize = 11.sp)
            }
            Button(
                onClick = onExportPdf,
                modifier = Modifier.weight(1.1f)
            ) {
                Text(strings.exportPdfA4, fontSize = 11.sp)
            }
        }

        // Save Survey Archive Actions
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { vm.setSaveSurveyDialogOpen(true) },
                modifier = Modifier.weight(1f)
            ) {
                Text("💾 ${strings.saveSurvey}", fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = { vm.setOverlay(ActiveOverlay.SAVED_SURVEYS) },
                modifier = Modifier.weight(1f)
            ) {
                Text("${strings.savedSurveys} (${ui.savedSurveys.size})", fontSize = 12.sp)
            }
        }

        // Inline Editable Survey Details (Single Port Name)
        MaritimeCard(
            title = if (ui.lang.code == "vi") "Thông tin Giám định" else "Survey Details",
            trailing = {
                TextButton(onClick = { showVoyageEditor = !showVoyageEditor }) {
                    Text(if (showVoyageEditor) "▾ Hide" else "▸ Edit", fontSize = 11.sp)
                }
            }
        ) {
            val portText = v.pol.ifBlank { if (ui.lang.code == "vi") "Tên cảng —" else "Port —" }
            Text(
                "$portText • ${v.cargoDesc.ifBlank { "Bulk Cargo" }} • Date: ${ui.surveys[activeDateStageIdx].date.ifBlank { "—" }}",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (showVoyageEditor) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = v.pol,
                    onValueChange = { s -> vm.updateVessel { it.copy(pol = s) } },
                    label = { Text(if (ui.lang.code == "vi") "Tên cảng (Port)" else "Port Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ui.surveys[activeDateStageIdx].date,
                        onValueChange = { s -> vm.updateSurveyStage(activeDateStageIdx) { it.copy(date = s) } },
                        label = { Text("Survey Date") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    NumInputField(
                        label = "Target B/L (mt)",
                        value = v.targetCargo,
                        onValueChange = { x -> vm.updateVessel { it.copy(targetCargo = x) } },
                        modifier = Modifier.weight(1f),
                        decimals = 1
                    )
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = v.cargoDesc,
                    onValueChange = { s -> vm.updateVessel { it.copy(cargoDesc = s) } },
                    label = { Text("Cargo Description") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Report Header Banner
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

        // Observed Drafts & Perpendicular Correction Table (Full Port / Stbd / Mean / ΔCorr)
        MaritimeCard(title = strings.observedDrafts) {
            Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                Row(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(vertical = 6.dp, horizontal = 6.dp)
                ) {
                    RptCell("Stn", 44, true)
                    val col1Prefix = if (rpt.isCompare) "Init " else ""
                    RptCell("${col1Prefix}${strings.portLabel}", 64, true)
                    RptCell("${col1Prefix}${strings.stbdLabel}", 64, true)
                    RptCell("${col1Prefix}${strings.meanLabel}", 64, true)
                    RptCell("${col1Prefix}ΔCorr", 72, true)
                    if (rpt.isCompare) {
                        RptCell("${rpt.endColLabel} P", 64, true)
                        RptCell("${rpt.endColLabel} S", 64, true)
                        RptCell("${rpt.endColLabel} M", 64, true)
                        RptCell("${rpt.endColLabel} ΔCorr", 72, true)
                    }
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
                        if (rpt.isCompare) {
                            RptCell(r.endPort, 64)
                            RptCell(r.endStbd, 64)
                            RptCell(r.endMean, 64)
                            RptCell(r.endCorr, 72, true)
                        }
                    }
                    HorizontalDivider()
                }
            }
            if (rpt.observedNote.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(rpt.observedNote, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // Ledger Cards (Calculations, Deductibles, Summary)
        LedgerCard(title = strings.liveSurveyResult, items = rpt.calcRows, isCompare = rpt.isCompare, endColLabel = rpt.endColLabel)
        LedgerCard(title = strings.deductiblesTitle, items = rpt.deductRows, isCompare = rpt.isCompare, endColLabel = rpt.endColLabel)
        LedgerCard(title = strings.reportTitle, items = rpt.resultRows, isCompare = rpt.isCompare, endColLabel = rpt.endColLabel)

        // Editable Report Signatures (rendered in A4 PDF & Plain-Text Report)
        MaritimeCard(title = "Signatures (A4 PDF)") {
            ui.signatures.forEachIndexed { idx, sig ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    androidx.compose.material3.Checkbox(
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
        }

        // Remarks
        MaritimeCard(title = strings.remarksLabel) {
            OutlinedTextField(
                value = ui.reportRemark,
                onValueChange = { vm.updateReportSettings(remark = it) },
                placeholder = { Text("Enter remarks for PDF report...") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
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
private fun LedgerCard(title: String, items: List<SurveyPdfLedgerItem>, isCompare: Boolean, endColLabel: String) {
    MaritimeCard(title = title) {
        if (isCompare) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Item", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1.3f))
                Text("Initial", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(0.9f))
                Text(endColLabel, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(0.9f))
            }
            HorizontalDivider()
        }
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (strong) MaterialTheme.colorScheme.primaryContainer
                            else Color.Transparent
                        )
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        item.label,
                        fontSize = 12.sp,
                        fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.weight(1.3f)
                    )
                    Text(
                        item.col1,
                        fontSize = 12.sp,
                        fontWeight = if (strong) FontWeight.ExtraBold else FontWeight.SemiBold,
                        modifier = Modifier.weight(0.9f)
                    )
                    if (isCompare && item.col2.isNotEmpty()) {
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
