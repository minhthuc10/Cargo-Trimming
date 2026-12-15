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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maritime.cargotrimming.i18n.MaritimeStrings
import com.maritime.cargotrimming.model.SurveyPdfLedgerItem
import com.maritime.cargotrimming.ui.components.MaritimeCard
import com.maritime.cargotrimming.ui.components.SegmentedBar
import com.maritime.cargotrimming.ui.theme.NavyDark
import com.maritime.cargotrimming.ui.theme.SkyTint
import com.maritime.cargotrimming.viewmodel.AppUiState
import com.maritime.cargotrimming.viewmodel.MaritimeViewModel

@Composable
fun ReportScreen(
    ui: AppUiState,
    strings: MaritimeStrings,
    vm: MaritimeViewModel,
    onCopyText: (String) -> Unit,
    onExportPdf: () -> Unit
) {
    val rpt = ui.reportModel
    val modeKey = when {
        ui.reportIsCompare && ui.comparePair == "0-2" -> "cmp_fin"
        ui.reportIsCompare && ui.comparePair == "0-1" -> "cmp_int"
        else -> "single"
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

        // Export Actions (Rust PDF + Plain Text)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(
                onClick = { onCopyText(vm.generatePlainTextReport()) },
                modifier = Modifier.weight(1f)
            ) {
                Text(strings.copyTextReport)
            }
            Button(
                onClick = onExportPdf,
                modifier = Modifier.weight(1f)
            ) {
                Text(strings.exportPdfA4)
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
                color = androidx.compose.ui.graphics.Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 16.sp
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                rpt.banner.forEach { b ->
                    Column(modifier = Modifier.weight(1f)) {
                        Text(b.label, color = SkyTint, fontSize = 10.sp)
                        Text(b.value, color = androidx.compose.ui.graphics.Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Observed Drafts Table
        MaritimeCard(title = strings.observedDrafts) {
            rpt.observedRows.forEach { r ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(r.station, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(0.6f))
                    Text("Init: ${r.initCorr}m", fontSize = 12.sp, modifier = Modifier.weight(1f))
                    if (rpt.isCompare) {
                        Text("${rpt.endColLabel}: ${r.endCorr}m", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    }
                }
                HorizontalDivider()
            }
            if (rpt.observedNote.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(rpt.observedNote, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // Ledger Cards (Calculations, Deductibles, Summary)
        LedgerCard(title = strings.liveSurveyResult, items = rpt.calcRows, isCompare = rpt.isCompare)
        LedgerCard(title = strings.deductiblesTitle, items = rpt.deductRows, isCompare = rpt.isCompare)
        LedgerCard(title = strings.reportTitle, items = rpt.resultRows, isCompare = rpt.isCompare)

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
private fun LedgerCard(title: String, items: List<SurveyPdfLedgerItem>, isCompare: Boolean) {
    MaritimeCard(title = title) {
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
                            else androidx.compose.ui.graphics.Color.Transparent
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
