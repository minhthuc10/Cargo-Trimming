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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maritime.cargotrimming.i18n.MaritimeStrings
import com.maritime.cargotrimming.ui.components.AlertBanner
import com.maritime.cargotrimming.ui.components.MaritimeCard
import com.maritime.cargotrimming.ui.components.NumInputField
import com.maritime.cargotrimming.ui.components.fmt
import com.maritime.cargotrimming.ui.components.fmtComma
import com.maritime.cargotrimming.ui.components.fmtSigned
import com.maritime.cargotrimming.viewmodel.AppUiState
import com.maritime.cargotrimming.viewmodel.MaritimeViewModel

@Composable
fun TrimmingTableScreen(
    ui: AppUiState,
    strings: MaritimeStrings
) {
    val tt = ui.trimmingTable

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MaritimeCard(title = "${strings.trimmingTableTitle} (per ${fmt(tt?.unitW ?: 100.0, 0)} MT)") {
            if (tt == null || tt.rows.isEmpty()) {
                AlertBanner("No hydrostatic data available. Import CSV or edit vessel particulars.", isError = true)
            } else {
                Text(
                    text = "${ui.vessel.name} • LBP ${fmt(tt.lbp, 1)} m • ${fmt(tt.minDraft, 2)}–${fmt(tt.maxDraft, 2)} m",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    Row(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(vertical = 8.dp, horizontal = 6.dp)
                    ) {
                        TableCell(strings.draftCol, 64, true)
                        TableCell("TPC", 58, true)
                        TableCell("MTC", 66, true)
                        TableCell("LCF", 60, true)
                        ui.vessel.holds.forEach { h ->
                            TableCell("${h.name} ΔA/ΔF", 98, true)
                        }
                    }
                    tt.rows.forEachIndexed { idx, row ->
                        Row(
                            modifier = Modifier
                                .background(
                                    if (idx % 2 == 1) MaterialTheme.colorScheme.surfaceVariant
                                    else MaterialTheme.colorScheme.surface
                                )
                                .padding(vertical = 6.dp, horizontal = 6.dp)
                        ) {
                            TableCell("${fmt(row.draft, 2)}m", 64, true)
                            TableCell(fmt(row.tpc, 1), 58)
                            TableCell(fmt(row.mtc, 0), 66)
                            TableCell(fmtSigned(row.lcf, 2), 60)
                            row.holds.forEach { hd ->
                                TableCell("${fmtSigned(hd.dA, 3)} / ${fmtSigned(hd.dF, 3)}", 98)
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun TableCell(text: String, widthDp: Int, bold: Boolean = false) {
    Text(
        text = text,
        fontSize = 11.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier.width(widthDp.dp)
    )
}

@Composable
fun EditVesselScreen(
    ui: AppUiState,
    strings: MaritimeStrings,
    vm: MaritimeViewModel,
    onImportCsvClick: () -> Unit,
    onExportJsonClick: () -> Unit,
    onImportJsonClick: () -> Unit
) {
    val v = ui.vessel

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Quick Presets & Demo
        MaritimeCard(title = strings.vesselFleet) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { vm.loadPreset(5) }, modifier = Modifier.weight(1f)) {
                    Text("5H Supramax", fontSize = 11.sp)
                }
                FilledTonalButton(onClick = { vm.loadPreset(7) }, modifier = Modifier.weight(1f)) {
                    Text("7H Panamax", fontSize = 11.sp)
                }
                FilledTonalButton(onClick = { vm.loadPreset(9) }, modifier = Modifier.weight(1f)) {
                    Text("9H Capesize", fontSize = 11.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.loadMvMeridianDemo(); vm.setEditVesselOpen(false) }, modifier = Modifier.weight(1f)) {
                    Text(strings.loadMeridianDemo, fontSize = 11.sp)
                }
                OutlinedButton(onClick = onImportCsvClick, modifier = Modifier.weight(1f)) {
                    Text(strings.importCsv, fontSize = 11.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onExportJsonClick, modifier = Modifier.weight(1f)) {
                    Text(strings.exportJson, fontSize = 11.sp)
                }
                OutlinedButton(onClick = onImportJsonClick, modifier = Modifier.weight(1f)) {
                    Text(strings.importJson, fontSize = 11.sp)
                }
            }
        }

        // Vessel Particulars
        MaritimeCard(title = strings.vesselParticulars) {
            OutlinedTextField(
                value = v.name,
                onValueChange = { s -> vm.updateVessel { it.copy(name = s) } },
                label = { Text("Vessel Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = v.imo,
                    onValueChange = { s -> vm.updateVessel { it.copy(imo = s) } },
                    label = { Text("IMO") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = v.pol,
                    onValueChange = { s -> vm.updateVessel { it.copy(pol = s) } },
                    label = { Text("POL") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = v.pod,
                    onValueChange = { s -> vm.updateVessel { it.copy(pod = s) } },
                    label = { Text("POD") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumInputField("LBP (m)", v.lbp, { x -> if (x != null) vm.updateVessel { it.copy(lbp = x) } }, Modifier.weight(1f), 2)
                NumInputField("Lightship", v.lightship, { x -> if (x != null) vm.updateVessel { it.copy(lightship = x) } }, Modifier.weight(1f), 1)
                NumInputField("Constant", v.constant, { x -> if (x != null) vm.updateVessel { it.copy(constant = x) } }, Modifier.weight(1f), 1)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumInputField("Target B/L (mt)", v.targetCargo, { x -> vm.updateVessel { it.copy(targetCargo = x) } }, Modifier.weight(1f), 1)
                NumInputField("Keel (m)", v.keelThickness, { x -> vm.updateVessel { it.copy(keelThickness = x ?: 0.0) } }, Modifier.weight(1f), 3)
                NumInputField("Max FW (m³)", v.maxFwCap, { x -> vm.updateVessel { it.copy(maxFwCap = x) } }, Modifier.weight(1f), 0)
            }
        }

        // Draft Mark Offsets
        MaritimeCard(title = strings.draftMarkOffsets) {
            val m = v.marks
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumInputField("FWD A", m.fwdA, { x -> vm.updateVessel { it.copy(marks = m.copy(fwdA = x)) } }, Modifier.weight(1f), 2)
                NumInputField("MID A", m.midA, { x -> vm.updateVessel { it.copy(marks = m.copy(midA = x)) } }, Modifier.weight(1f), 2)
                NumInputField("AFT A", m.aftA, { x -> vm.updateVessel { it.copy(marks = m.copy(aftA = x)) } }, Modifier.weight(1f), 2)
            }
        }

        // Hold Particulars
        MaritimeCard(
            title = "${strings.holdParticulars} (${v.holds.size})",
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { if (v.holds.size > 2) vm.loadPreset(v.holds.size - 1) },
                        enabled = v.holds.size > 2
                    ) { Text("−") }
                    OutlinedButton(
                        onClick = { if (v.holds.size < 12) vm.loadPreset(v.holds.size + 1) },
                        enabled = v.holds.size < 12
                    ) { Text("+") }
                }
            }
        ) {
            v.holds.forEachIndexed { idx, h ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(h.name, fontWeight = FontWeight.Bold, modifier = Modifier.width(44.dp))
                    NumInputField("LCG (m)", h.lcg, { x ->
                        if (x != null) {
                            val list = v.holds.toMutableList()
                            list[idx] = h.copy(lcg = x)
                            vm.updateVessel { it.copy(holds = list) }
                        }
                    }, Modifier.weight(1f), 2)
                    NumInputField("Cap (m³)", h.capM3, { x ->
                        if (x != null) {
                            val list = v.holds.toMutableList()
                            list[idx] = h.copy(capM3 = x)
                            vm.updateVessel { it.copy(holds = list) }
                        }
                    }, Modifier.weight(1f), 0)
                }
            }
        }

        // Hydrostatic Summary
        MaritimeCard(title = "${strings.hydroTableRows} (${v.hydrostatics.size} rows)") {
            v.hydrostatics.take(8).forEach { r ->
                Text(
                    "D ${fmt(r.draft, 2)}m • Disp ${fmtComma(r.disp, 0)} • TPC ${fmt(r.tpc, 2)} • MTC ${fmt(r.mtc, 1)} • LCF ${fmtSigned(r.lcf, 2)}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (v.hydrostatics.size > 8) {
                Text("… +${v.hydrostatics.size - 8} more rows", fontSize = 11.sp)
            }
        }

        Button(
            onClick = { vm.setEditVesselOpen(false) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(strings.saveClose)
        }
        Spacer(Modifier.height(16.dp))
    }
}
