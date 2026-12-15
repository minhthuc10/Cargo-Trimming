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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maritime.cargotrimming.engine.MaritimeEngine
import com.maritime.cargotrimming.i18n.MaritimeStrings
import com.maritime.cargotrimming.model.HydroRow
import com.maritime.cargotrimming.ui.components.AlertBanner
import com.maritime.cargotrimming.ui.components.MaritimeCard
import com.maritime.cargotrimming.ui.components.NumInputField
import com.maritime.cargotrimming.ui.components.SegmentedBar
import com.maritime.cargotrimming.ui.components.fmt
import com.maritime.cargotrimming.ui.components.fmtComma
import com.maritime.cargotrimming.ui.components.fmtSigned
import com.maritime.cargotrimming.ui.theme.MaritimeRed
import com.maritime.cargotrimming.viewmodel.ActiveOverlay
import com.maritime.cargotrimming.viewmodel.AppUiState
import com.maritime.cargotrimming.viewmodel.MaritimeViewModel

@Composable
fun TrimmingTableScreen(
    ui: AppUiState,
    strings: MaritimeStrings,
    vm: MaritimeViewModel
) {
    val tt = ui.trimmingTable
    val isCm = ui.tableDimUnit == "cm"
    val factor = if (isCm) 100.0 else 1.0
    val dec = if (isCm) 1 else 3
    val unitSuffix = if (isCm) "cm" else "m"
    val surveyQm = ui.surveyResult.stageAt(ui.activeSurveyStage).geom?.quarterMean

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Controls: Unit toggle (m/cm), Unit weight (MT), Edit Vessel shortcut
        MaritimeCard(
            title = "${strings.trimmingTableTitle} (per ${fmt(ui.vessel.tableUnitMt, 0)} MT)",
            trailing = {
                TextButton(onClick = { vm.setOverlay(ActiveOverlay.EDIT_VESSEL) }) {
                    Text("${strings.editVessel} →", fontSize = 11.sp)
                }
            }
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                NumInputField(
                    label = "Unit Weight (MT)",
                    value = ui.vessel.tableUnitMt,
                    onValueChange = { x -> if (x != null && x > 0.0) vm.updateVessel { it.copy(tableUnitMt = x) } },
                    modifier = Modifier.weight(1f),
                    decimals = 0
                )
                SegmentedBar(
                    options = listOf("m" to "Meters (m)", "cm" to "cm"),
                    selectedKey = ui.tableDimUnit,
                    onSelect = { vm.setTableDimUnit(it) },
                    modifier = Modifier.weight(1.2f)
                )
            }
            if (tt != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "${ui.vessel.name} • LBP ${fmt(tt.lbp, 1)} m • Range ${fmt(tt.minDraft, 2)}–${fmt(tt.maxDraft, 2)} m • ${tt.rows.size} rows",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Live QM Draft Lookup
        MaritimeCard(
            title = strings.liveQmLookup,
            trailing = {
                if (surveyQm != null && surveyQm.isFinite()) {
                    TextButton(onClick = { vm.setTableLookupDraft(surveyQm) }) {
                        Text("↓ QM ${fmt(surveyQm, 2)}m", fontSize = 11.sp)
                    }
                }
            }
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                NumInputField(
                    label = "Target Draft / QM (m)",
                    value = ui.tableLookupDraft,
                    onValueChange = { vm.setTableLookupDraft(it) },
                    modifier = Modifier.weight(1f),
                    decimals = 3
                )
                if (ui.tableLookupDraft != null) {
                    OutlinedButton(onClick = { vm.setTableLookupDraft(null) }) {
                        Text("Clear", fontSize = 11.sp)
                    }
                }
            }
            val lr = ui.tableLookupResult
            if (lr != null) {
                Spacer(Modifier.height(8.dp))
                if (lr.clamped) {
                    AlertBanner("Draft clamped to hydrostatic table bounds", isError = false)
                    Spacer(Modifier.height(6.dp))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    LookupStat("Disp", lr.disp?.let { fmtComma(it, 0) } ?: "—")
                    LookupStat("TPC", fmt(lr.tpc, 2))
                    LookupStat("MTC", fmt(lr.mtc, 1))
                    LookupStat("LCF", fmtSigned(lr.lcf, 2))
                }
                Spacer(Modifier.height(8.dp))
                Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    Row(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(vertical = 6.dp, horizontal = 6.dp)
                    ) {
                        TableCell("Hold", 56, true)
                        TableCell("ΔdA ($unitSuffix)", 76, true)
                        TableCell("ΔdF ($unitSuffix)", 76, true)
                        TableCell("ΔTrim ($unitSuffix)", 86, true)
                    }
                    lr.holds.forEachIndexed { idx, hd ->
                        val hName = ui.vessel.holds.getOrNull(idx)?.name ?: "CH${idx + 1}"
                        Row(modifier = Modifier.padding(vertical = 4.dp, horizontal = 6.dp)) {
                            TableCell(hName, 56, true)
                            TableCell(fmtSigned(hd.dA * factor, dec), 76)
                            TableCell(fmtSigned(hd.dF * factor, dec), 76)
                            TableCell(fmtSigned(hd.dTrim * factor, dec), 86, true)
                        }
                        HorizontalDivider()
                    }
                }
            } else {
                Spacer(Modifier.height(4.dp))
                Text(
                    "Enter any QM draft to interpolate TPC, MTC, LCF and per-${fmt(ui.vessel.tableUnitMt, 0)}MT draft changes.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Full Even-Keel Table
        MaritimeCard(title = "Trimming Table ($unitSuffix per ${fmt(tt?.unitW ?: ui.vessel.tableUnitMt, 0)} MT)") {
            if (tt == null || tt.rows.isEmpty()) {
                AlertBanner("No hydrostatic data available. Import CSV or edit vessel particulars.", isError = true)
            } else {
                Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    Row(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(vertical = 8.dp, horizontal = 6.dp)
                    ) {
                        TableCell(strings.draftCol, 60, true)
                        TableCell(strings.dispCol, 70, true)
                        TableCell("TPC", 52, true)
                        TableCell("MTC", 60, true)
                        TableCell("LCF", 56, true)
                        ui.vessel.holds.forEach { h ->
                            TableCell("${h.name} ΔA/ΔF", 104, true)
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
                            TableCell("${fmt(row.draft, 2)}m", 60, true)
                            TableCell(row.disp?.let { fmtComma(it, 0) } ?: "—", 70)
                            TableCell(fmt(row.tpc, 1), 52)
                            TableCell(fmt(row.mtc, 0), 60)
                            TableCell(fmtSigned(row.lcf, 2), 56)
                            row.holds.forEach { hd ->
                                TableCell("${fmtSigned(hd.dA * factor, dec)} / ${fmtSigned(hd.dF * factor, dec)}", 104)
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
private fun LookupStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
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
    onCopyCsvClick: (String) -> Unit,
    onExportJsonClick: () -> Unit,
    onImportJsonClick: () -> Unit
) {
    val v = ui.vessel
    var showMarksSetB by remember { mutableStateOf(false) }
    var showPasteCsv by remember { mutableStateOf(false) }
    var pasteCsvText by remember { mutableStateOf("") }
    var showAddHydroRow by remember { mutableStateOf(false) }
    var hydroFilter by remember { mutableStateOf("") }
    var newDraft by remember { mutableStateOf<Double?>(null) }
    var newDisp by remember { mutableStateOf<Double?>(null) }
    var newTpc by remember { mutableStateOf<Double?>(null) }
    var newMtc by remember { mutableStateOf<Double?>(null) }
    var newLcf by remember { mutableStateOf<Double?>(0.0) }
    var editingRowIndex by remember { mutableStateOf<Int?>(null) }

    editingRowIndex?.let { idx ->
        val row = v.hydrostatics.getOrNull(idx)
        if (row != null) {
            EditHydroRowDialog(
                initial = row,
                strings = strings,
                onDismiss = { editingRowIndex = null },
                onSave = { updated ->
                    vm.updateHydroRow(idx, updated)
                    editingRowIndex = null
                }
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Fleet & Presets
        MaritimeCard(
            title = strings.vesselManagement,
            trailing = {
                TextButton(onClick = { vm.setOverlay(ActiveOverlay.VESSEL_MANAGER) }) {
                    Text("${strings.vesselManagement} (${ui.fleet.size}) →", fontSize = 11.sp)
                }
            }
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { vm.loadPreset(5) }, modifier = Modifier.weight(1f)) {
                    Text("5H Supra", fontSize = 11.sp)
                }
                FilledTonalButton(onClick = { vm.loadPreset(7) }, modifier = Modifier.weight(1f)) {
                    Text("7H Pana", fontSize = 11.sp)
                }
                FilledTonalButton(onClick = { vm.loadPreset(9) }, modifier = Modifier.weight(1f)) {
                    Text("9H Cape", fontSize = 11.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.loadMvMeridianDemo() }, modifier = Modifier.weight(1f)) {
                    Text(strings.loadMeridianDemo, fontSize = 11.sp)
                }
                OutlinedButton(onClick = { vm.setNewVesselDialogOpen(true) }, modifier = Modifier.weight(1f)) {
                    Text(strings.newVessel, fontSize = 11.sp)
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
                    value = v.flag,
                    onValueChange = { s -> vm.updateVessel { it.copy(flag = s) } },
                    label = { Text("Flag") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            OutlinedTextField(
                value = v.cargoDesc,
                onValueChange = { s -> vm.updateVessel { it.copy(cargoDesc = s) } },
                label = { Text("Cargo Description") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumInputField("LBP (m)", v.lbp, { x -> if (x != null && x > 0) vm.updateVessel { it.copy(lbp = x) } }, Modifier.weight(1f), 2)
                NumInputField("Lightship", v.lightship, { x -> if (x != null) vm.updateVessel { it.copy(lightship = x) } }, Modifier.weight(1f), 1)
                NumInputField("Constant", v.constant, { x -> if (x != null) vm.updateVessel { it.copy(constant = x) } }, Modifier.weight(1f), 1)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumInputField("Ref Dens", v.refDens, { x -> if (x != null && x > 0) vm.updateVessel { it.copy(refDens = x) } }, Modifier.weight(1f), 4)
                NumInputField("Keel (m)", v.keelThickness, { x -> vm.updateVessel { it.copy(keelThickness = x ?: 0.0) } }, Modifier.weight(1f), 3)
                NumInputField("Target B/L", v.targetCargo, { x -> vm.updateVessel { it.copy(targetCargo = x) } }, Modifier.weight(1f), 1)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumInputField("Max FW (m³)", v.maxFwCap, { x -> vm.updateVessel { it.copy(maxFwCap = x) } }, Modifier.weight(1f), 0)
                NumInputField("FWA (mm)", v.fwaMm, { x -> vm.updateVessel { it.copy(fwaMm = x) } }, Modifier.weight(1f), 0)
                NumInputField("Tbl Unit MT", v.tableUnitMt, { x -> if (x != null && x > 0) vm.updateVessel { it.copy(tableUnitMt = x) } }, Modifier.weight(1f), 0)
            }
            Spacer(Modifier.height(6.dp))
            Text("Loadline Marks (m)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumInputField("Summer", v.llSummer, { x -> vm.updateVessel { it.copy(llSummer = x) } }, Modifier.weight(1f), 3)
                NumInputField("Tropical", v.llTropical, { x -> vm.updateVessel { it.copy(llTropical = x) } }, Modifier.weight(1f), 3)
                NumInputField("Winter", v.llWinter, { x -> vm.updateVessel { it.copy(llWinter = x) } }, Modifier.weight(1f), 3)
            }
        }

        // Draft Mark Offsets (Set A + collapsible Set B & LBM Overrides)
        MaritimeCard(
            title = strings.draftMarkOffsets,
            trailing = {
                TextButton(onClick = { showMarksSetB = !showMarksSetB }) {
                    Text(if (showMarksSetB) "▾ Set B / LBM" else "▸ Set B / LBM", fontSize = 11.sp)
                }
            }
        ) {
            val m = v.marks
            Text("Set A: + = toward midship, − = away from perpendicular (m)", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumInputField("FWD A", m.fwdA, { x -> vm.updateVessel { it.copy(marks = m.copy(fwdA = x)) } }, Modifier.weight(1f), 2)
                NumInputField("MID A", m.midA, { x -> vm.updateVessel { it.copy(marks = m.copy(midA = x)) } }, Modifier.weight(1f), 2)
                NumInputField("AFT A", m.aftA, { x -> vm.updateVessel { it.copy(marks = m.copy(aftA = x)) } }, Modifier.weight(1f), 2)
            }
            if (showMarksSetB) {
                Spacer(Modifier.height(8.dp))
                Text(strings.markSetBAndLbm, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumInputField("FWD B", m.fwdB, { x -> vm.updateVessel { it.copy(marks = m.copy(fwdB = x)) } }, Modifier.weight(1f), 2)
                    NumInputField("MID B", m.midB, { x -> vm.updateVessel { it.copy(marks = m.copy(midB = x)) } }, Modifier.weight(1f), 2)
                    NumInputField("AFT B", m.aftB, { x -> vm.updateVessel { it.copy(marks = m.copy(aftB = x)) } }, Modifier.weight(1f), 2)
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumInputField("LBM A Override (m)", m.lbmA, { x -> vm.updateVessel { it.copy(marks = m.copy(lbmA = x)) } }, Modifier.weight(1f), 2)
                    NumInputField("LBM B Override (m)", m.lbmB, { x -> vm.updateVessel { it.copy(marks = m.copy(lbmB = x)) } }, Modifier.weight(1f), 2)
                }
            }
        }

        // Hold Particulars
        MaritimeCard(
            title = "${strings.holdParticulars} (${v.holds.size})",
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { if (v.holds.size > 2) vm.resizeVesselHolds(v.holds.size - 1) },
                        enabled = v.holds.size > 2
                    ) { Text("−") }
                    OutlinedButton(
                        onClick = { if (v.holds.size < 12) vm.resizeVesselHolds(v.holds.size + 1) },
                        enabled = v.holds.size < 12
                    ) { Text("+") }
                }
            }
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilledTonalButton(onClick = { vm.autoSpaceHoldLcgs() }, modifier = Modifier.weight(1f)) {
                    Text(strings.autoSpaceLcg, fontSize = 11.sp)
                }
                OutlinedButton(onClick = { vm.loadPreset(v.holds.size) }, modifier = Modifier.weight(1f)) {
                    Text("${strings.loadDefaultPreset} (${v.holds.size}H)", fontSize = 11.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            v.holds.forEachIndexed { idx, h ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(h.name, fontWeight = FontWeight.Bold, modifier = Modifier.width(42.dp))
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

        // Hydrostatic Table Manager + CSV Import/Paste/Copy + Row CRUD
        MaritimeCard(
            title = "${strings.hydroTableRows} (${v.hydrostatics.size})",
            trailing = {
                TextButton(onClick = { showAddHydroRow = !showAddHydroRow }) {
                    Text(if (showAddHydroRow) "✕ Close" else "+ Add Row", fontSize = 11.sp)
                }
            }
        ) {
            SegmentedBar(
                options = listOf("mid" to "LCF: Midship (+Aft/−Fwd)", "ap" to "LCF: From AP (+Fwd)"),
                selectedKey = if (v.lcfKeepAp) "ap" else "mid",
                onSelect = { k -> vm.updateVessel { it.copy(lcfKeepAp = k == "ap") } }
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                FilledTonalButton(onClick = onImportCsvClick, modifier = Modifier.weight(1f)) {
                    Text(strings.importCsv, fontSize = 11.sp)
                }
                OutlinedButton(onClick = { showPasteCsv = !showPasteCsv }, modifier = Modifier.weight(1f)) {
                    Text(strings.pasteCsv, fontSize = 11.sp)
                }
                OutlinedButton(onClick = { onCopyCsvClick(vm.exportHydroCsvText()) }, modifier = Modifier.weight(0.9f)) {
                    Text(strings.copyCsv, fontSize = 11.sp)
                }
            }

            if (showPasteCsv) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = pasteCsvText,
                    onValueChange = { pasteCsvText = it },
                    label = { Text("Paste CSV / TSV hydrostatic rows") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { pasteCsvText = MaritimeEngine.SAMPLE_1D_HYDRO_CSV },
                        modifier = Modifier.weight(1f)
                    ) { Text(strings.sampleCsv, fontSize = 11.sp) }
                    Button(
                        onClick = {
                            if (pasteCsvText.isNotBlank()) {
                                vm.openCsvMapper(pasteCsvText, "Pasted CSV")
                                showPasteCsv = false
                            }
                        },
                        enabled = pasteCsvText.isNotBlank(),
                        modifier = Modifier.weight(1.3f)
                    ) { Text("Map Columns & Import", fontSize = 11.sp) }
                }
            }

            if (showAddHydroRow) {
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Add Hydrostatic Row", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NumInputField("Draft (m)", newDraft, { newDraft = it }, Modifier.weight(1f), 2)
                        NumInputField("Disp (mt)", newDisp, { newDisp = it }, Modifier.weight(1f), 1)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NumInputField("TPC", newTpc, { newTpc = it }, Modifier.weight(1f), 2)
                        NumInputField("MTC", newMtc, { newMtc = it }, Modifier.weight(1f), 1)
                        NumInputField("LCF (m)", newLcf, { newLcf = it }, Modifier.weight(1f), 2)
                    }
                    Button(
                        onClick = {
                            val d = newDraft
                            val tpc = newTpc
                            val mtc = newMtc
                            if (d != null && tpc != null && mtc != null) {
                                vm.addHydroRow(HydroRow(draft = d, disp = newDisp, tpc = tpc, mtc = mtc, lcf = newLcf ?: 0.0))
                                newDraft = null
                                newDisp = null
                                newTpc = null
                                newMtc = null
                                newLcf = 0.0
                                showAddHydroRow = false
                            }
                        },
                        enabled = newDraft != null && newTpc != null && newMtc != null,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Add Row") }
                }
            }

            if (v.hydrostatics.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = hydroFilter,
                    onValueChange = { hydroFilter = it },
                    label = { Text("Filter by draft (e.g. 12)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                val filtered = v.hydrostatics.mapIndexed { idx, r -> idx to r }.filter { (_, r) ->
                    hydroFilter.isBlank() || fmt(r.draft, 2).contains(hydroFilter.trim(), ignoreCase = true)
                }
                val shown = filtered.take(30)
                shown.forEach { (origIdx, r) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "D ${fmt(r.draft, 2)} • Disp ${r.disp?.let { fmtComma(it, 0) } ?: "—"} • TPC ${fmt(r.tpc, 1)} • MTC ${fmt(r.mtc, 0)} • LCF ${fmtSigned(r.lcf, 2)}",
                            fontSize = 11.sp,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { editingRowIndex = origIdx }) {
                            Text("Edit", fontSize = 11.sp)
                        }
                        TextButton(onClick = { vm.deleteHydroRow(origIdx) }) {
                            Text("✕", fontSize = 12.sp, color = MaritimeRed)
                        }
                    }
                    HorizontalDivider()
                }
                if (filtered.size > shown.size) {
                    Text(
                        "Showing ${shown.size} of ${filtered.size} rows — type a draft above to filter.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Spacer(Modifier.height(6.dp))
                AlertBanner("No hydrostatic rows yet. Import CSV, Paste CSV, or add rows manually.", isError = false)
            }
        }

        Button(
            onClick = { vm.setOverlay(ActiveOverlay.NONE) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(strings.saveClose)
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun EditHydroRowDialog(
    initial: HydroRow,
    strings: MaritimeStrings,
    onDismiss: () -> Unit,
    onSave: (HydroRow) -> Unit
) {
    var draft by remember(initial) { mutableStateOf<Double?>(initial.draft) }
    var disp by remember(initial) { mutableStateOf<Double?>(initial.disp) }
    var tpc by remember(initial) { mutableStateOf<Double?>(initial.tpc) }
    var mtc by remember(initial) { mutableStateOf<Double?>(initial.mtc) }
    var lcf by remember(initial) { mutableStateOf<Double?>(initial.lcf) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Hydrostatic Row", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NumInputField("Draft (m)", draft, { draft = it }, Modifier.weight(1f), 2)
                    NumInputField("Disp (mt)", disp, { disp = it }, Modifier.weight(1f), 1)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NumInputField("TPC", tpc, { tpc = it }, Modifier.weight(1f), 2)
                    NumInputField("MTC", mtc, { mtc = it }, Modifier.weight(1f), 1)
                }
                NumInputField("LCF (m)", lcf, { lcf = it }, Modifier.fillMaxWidth(), 2)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val d = draft ?: return@Button
                    val t = tpc ?: return@Button
                    val m = mtc ?: return@Button
                    onSave(HydroRow(draft = d, disp = disp, tpc = t, mtc = m, lcf = lcf ?: 0.0))
                },
                enabled = draft != null && tpc != null && mtc != null
            ) { Text(strings.confirm) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}
