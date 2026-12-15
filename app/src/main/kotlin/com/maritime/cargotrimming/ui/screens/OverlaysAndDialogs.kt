package com.maritime.cargotrimming.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Anchor
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DirectionsBoat
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maritime.cargotrimming.i18n.MaritimeStrings
import com.maritime.cargotrimming.model.CsvMapperModalState
import com.maritime.cargotrimming.model.CsvMapping
import com.maritime.cargotrimming.ui.components.AlertBanner
import com.maritime.cargotrimming.ui.components.MaritimeCard
import com.maritime.cargotrimming.ui.components.NumInputField
import com.maritime.cargotrimming.ui.components.fmt
import com.maritime.cargotrimming.ui.components.fmtComma
import com.maritime.cargotrimming.ui.theme.MaritimeGreen
import com.maritime.cargotrimming.ui.theme.MaritimeRed
import com.maritime.cargotrimming.ui.theme.NavyDark
import com.maritime.cargotrimming.ui.theme.SkyTint
import com.maritime.cargotrimming.viewmodel.ActiveOverlay
import com.maritime.cargotrimming.viewmodel.AppUiState
import com.maritime.cargotrimming.viewmodel.MaritimeViewModel

@Composable
fun MaritimeDrawerContent(
    ui: AppUiState,
    strings: MaritimeStrings,
    vm: MaritimeViewModel,
    closeDrawer: () -> Unit
) {
    ModalDrawerSheet(modifier = Modifier.width(300.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(NavyDark)
                .padding(16.dp)
        ) {
            Text(strings.appTitle, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            Text(
                "${ui.vessel.name} • ${ui.vessel.holds.size}H • ${strings.rustEngineBadge} v${ui.engineVersion}",
                color = SkyTint,
                fontSize = 11.sp
            )
        }
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(8.dp)
        ) {
            NavigationDrawerItem(
                label = { Text(strings.tabSurvey) },
                selected = ui.overlay == ActiveOverlay.NONE && ui.activeTab == 0 && ui.surveySubTab == 0,
                onClick = { vm.selectSurveySubTab(0); closeDrawer() },
                icon = { Icon(Icons.Default.Anchor, null) }
            )
            NavigationDrawerItem(
                label = { Text(strings.tabDeductibles) },
                selected = ui.overlay == ActiveOverlay.NONE && ui.activeTab == 0 && ui.surveySubTab == 1,
                onClick = { vm.selectSurveySubTab(1); closeDrawer() },
                icon = { Icon(Icons.Default.WaterDrop, null) }
            )
            NavigationDrawerItem(
                label = { Text(strings.tabTrimming) },
                selected = ui.overlay == ActiveOverlay.NONE && ui.activeTab == 1,
                onClick = { vm.selectTab(1); closeDrawer() },
                icon = { Icon(Icons.Default.Balance, null) }
            )
            NavigationDrawerItem(
                label = { Text(strings.tabTable) },
                selected = ui.overlay == ActiveOverlay.NONE && ui.activeTab == 3,
                onClick = { vm.selectTab(3); closeDrawer() },
                icon = { Icon(Icons.Default.TableChart, null) }
            )
            NavigationDrawerItem(
                label = { Text(strings.tabLoadable) },
                selected = ui.overlay == ActiveOverlay.NONE && ui.activeTab == 2 && ui.loadableSubTab == 0,
                onClick = { vm.selectLoadableSubTab(0); closeDrawer() },
                icon = { Icon(Icons.Default.Assessment, null) }
            )
            NavigationDrawerItem(
                label = { Text(strings.tabRob) },
                selected = ui.overlay == ActiveOverlay.NONE && ui.activeTab == 2 && ui.loadableSubTab == 1,
                onClick = { vm.selectLoadableSubTab(1); closeDrawer() },
                icon = { Icon(Icons.Default.FolderOpen, null) }
            )
            NavigationDrawerItem(
                label = { Text(strings.tabReport) },
                selected = ui.overlay == ActiveOverlay.NONE && ui.activeTab == 4,
                onClick = { vm.selectTab(4); closeDrawer() },
                icon = { Icon(Icons.Default.Description, null) }
            )
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            NavigationDrawerItem(
                label = { Text("${strings.savedSurveys} (${ui.savedSurveys.size})") },
                selected = ui.overlay == ActiveOverlay.SAVED_SURVEYS,
                onClick = { vm.setOverlay(ActiveOverlay.SAVED_SURVEYS); closeDrawer() },
                icon = { Icon(Icons.Default.Bookmark, null) }
            )
            NavigationDrawerItem(
                label = { Text("${strings.vesselManagement} (${ui.fleet.size})") },
                selected = ui.overlay == ActiveOverlay.VESSEL_MANAGER,
                onClick = { vm.setOverlay(ActiveOverlay.VESSEL_MANAGER); closeDrawer() },
                icon = { Icon(Icons.Default.DirectionsBoat, null) }
            )
            NavigationDrawerItem(
                label = { Text(strings.editVessel) },
                selected = ui.overlay == ActiveOverlay.EDIT_VESSEL,
                onClick = { vm.setOverlay(ActiveOverlay.EDIT_VESSEL); closeDrawer() },
                icon = { Icon(Icons.Default.Tune, null) }
            )
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            NavigationDrawerItem(
                label = { Text(strings.loadMeridianDemo) },
                selected = false,
                onClick = { vm.loadMvMeridianDemo(); closeDrawer() },
                icon = { Icon(Icons.Default.Science, null) }
            )
            NavigationDrawerItem(
                label = { Text(strings.resetInputs, color = MaritimeRed) },
                selected = false,
                onClick = { vm.setResetConfirmDialogOpen(true); closeDrawer() },
                icon = { Icon(Icons.Default.RestartAlt, null, tint = MaritimeRed) }
            )
        }
    }
}

@Composable
fun VesselManagementScreen(
    ui: AppUiState,
    strings: MaritimeStrings,
    vm: MaritimeViewModel,
    onImportJson: () -> Unit,
    onExportFleetJson: () -> Unit,
    onExportVesselJson: (String, String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = { vm.setNewVesselDialogOpen(true) }, modifier = Modifier.weight(1f)) {
                Text(strings.newVessel, fontSize = 12.sp)
            }
            OutlinedButton(onClick = onImportJson, modifier = Modifier.weight(1f)) {
                Text(strings.importJson, fontSize = 12.sp)
            }
        }
        OutlinedButton(onClick = onExportFleetJson, modifier = Modifier.fillMaxWidth()) {
            Text("${strings.exportFleetJson} (${ui.fleet.size} vessels + ${ui.savedSurveys.size} surveys)")
        }

        ui.fleet.forEach { entry ->
            val v = entry.state.vessel
            val isActive = entry.id == ui.activeVesselId
            MaritimeCard(
                title = v.name,
                trailing = {
                    if (isActive) {
                        Text(
                            "ACTIVE",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaritimeGreen,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaritimeGreen.copy(alpha = 0.14f))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            ) {
                Text(
                    "IMO ${v.imo.ifBlank { "—" }} • ${v.holds.size} Holds • LBP ${fmt(v.lbp, 1)}m • LS ${fmtComma(v.lightship, 0)} mt • ${v.hydrostatics.size} hydro rows",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (entry.updatedAt.isNotEmpty()) {
                    Text("Updated: ${entry.updatedAt}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    if (!isActive) {
                        FilledTonalButton(onClick = { vm.switchVessel(entry.id) }, modifier = Modifier.weight(1f)) {
                            Text("Select", fontSize = 11.sp)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            if (!isActive) vm.switchVessel(entry.id)
                            vm.setOverlay(ActiveOverlay.EDIT_VESSEL)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Edit", fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { onExportVesselJson(entry.id, v.name) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Export", fontSize = 11.sp)
                    }
                    if (ui.fleet.size > 1) {
                        OutlinedButton(onClick = { vm.requestDeleteVessel(entry.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = strings.deleteLabel, tint = MaritimeRed)
                        }
                    }
                }
            }
        }

        Button(onClick = { vm.setOverlay(ActiveOverlay.NONE) }, modifier = Modifier.fillMaxWidth()) {
            Text(strings.saveClose)
        }
    }
}

@Composable
fun DeleteVesselConfirmDialog(
    ui: AppUiState,
    strings: MaritimeStrings,
    vm: MaritimeViewModel
) {
    val targetId = ui.pendingDeleteVesselId ?: return
    val targetName = ui.fleet.find { it.id == targetId }?.state?.vessel?.name ?: "this vessel"
    AlertDialog(
        onDismissRequest = { vm.cancelDeleteVessel() },
        title = { Text("${strings.deleteLabel} $targetName?", fontWeight = FontWeight.Bold) },
        text = { Text("Delete \"$targetName\" from Vessel Management? This cannot be undone.") },
        confirmButton = {
            Button(onClick = { vm.confirmDeleteVessel() }) {
                Text(strings.deleteLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = { vm.cancelDeleteVessel() }) { Text(strings.cancel) }
        }
    )
}

@Composable
fun SavedSurveysScreen(
    ui: AppUiState,
    strings: MaritimeStrings,
    vm: MaritimeViewModel
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Button(onClick = { vm.setSaveSurveyDialogOpen(true) }, modifier = Modifier.fillMaxWidth()) {
            Text("+ ${strings.saveSurvey}")
        }

        if (ui.savedSurveys.isEmpty()) {
            MaritimeCard {
                Text(
                    "No saved draft surveys yet. Tap '${strings.saveSurvey}' to archive the current survey.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            ui.savedSurveys.forEach { rec ->
                MaritimeCard(
                    title = rec.name,
                    trailing = {
                        Text(
                            rec.loadedCargoMt?.let { "${fmtComma(it, 2)} mt" } ?: "—",
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 14.sp
                        )
                    }
                ) {
                    Text(
                        "${rec.vesselName} • ${rec.pol.ifBlank { "—" }} → ${rec.pod.ifBlank { "—" }} • ${rec.savedAt}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { vm.recallSavedSurvey(rec.id) }, modifier = Modifier.weight(1f)) {
                            Text("Recall / Open", fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = { vm.deleteSavedSurvey(rec.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = strings.deleteLabel, tint = MaritimeRed)
                        }
                    }
                }
            }
        }

        Button(onClick = { vm.setOverlay(ActiveOverlay.NONE) }, modifier = Modifier.fillMaxWidth()) {
            Text(strings.saveClose)
        }
    }
}

@Composable
fun SaveSurveyDialog(
    ui: AppUiState,
    strings: MaritimeStrings,
    vm: MaritimeViewModel
) {
    if (!ui.saveSurveyDialogOpen) return
    var name by remember(ui.vessel.name) { mutableStateOf("${ui.vessel.name} (${ui.surveys[2].date.ifBlank { "Survey" }})") }
    var overwriteId by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { vm.setSaveSurveyDialogOpen(false) },
        title = { Text(strings.saveSurvey, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Record Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (ui.savedSurveys.isNotEmpty()) {
                    Text("Or overwrite existing:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ui.savedSurveys.take(4).forEach { rec ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    overwriteId = if (overwriteId == rec.id) null else rec.id
                                    if (overwriteId != null) name = rec.name
                                }
                        ) {
                            Checkbox(checked = overwriteId == rec.id, onCheckedChange = {
                                overwriteId = if (it) rec.id else null
                                if (it) name = rec.name
                            })
                            Text(rec.name, fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { vm.saveCurrentSurveyToArchive(name, overwriteId) }) {
                Text(if (overwriteId != null) "Overwrite" else "Save New")
            }
        },
        dismissButton = {
            TextButton(onClick = { vm.setSaveSurveyDialogOpen(false) }) { Text(strings.cancel) }
        }
    )
}

@Composable
fun NewVesselDialog(
    ui: AppUiState,
    strings: MaritimeStrings,
    vm: MaritimeViewModel
) {
    if (!ui.newVesselDialogOpen) return
    var name by remember { mutableStateOf("") }
    var imo by remember { mutableStateOf("") }
    var flag by remember { mutableStateOf("") }
    var holdCount by remember { mutableIntStateOf(5) }
    var lbp by remember { mutableStateOf<Double?>(190.0) }
    var lightship by remember { mutableStateOf<Double?>(10500.0) }
    var maxFw by remember { mutableStateOf<Double?>(300.0) }

    AlertDialog(
        onDismissRequest = { vm.setNewVesselDialogOpen(false) },
        title = { Text(strings.newVessel, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(name, { name = it }, label = { Text("Vessel Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(imo, { imo = it }, label = { Text("IMO") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(flag, { flag = it }, label = { Text("Flag") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("${strings.holdCountLabel}: $holdCount", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { if (holdCount > 2) holdCount-- }, enabled = holdCount > 2) { Text("−") }
                        OutlinedButton(onClick = { if (holdCount < 12) holdCount++ }, enabled = holdCount < 12) { Text("+") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NumInputField("LBP (m)", lbp, { lbp = it }, Modifier.weight(1f), 1)
                    NumInputField("Lightship", lightship, { lightship = it }, Modifier.weight(1f), 0)
                }
                NumInputField("Max FW Tank (m³)", maxFw, { maxFw = it }, Modifier.fillMaxWidth(), 0)
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = {
                    vm.createNewBlankVessel(name, imo, flag, holdCount, lbp ?: 190.0, lightship ?: 10000.0, maxFw, openEditor = false)
                }) { Text("Create") }
                Button(onClick = {
                    vm.createNewBlankVessel(name, imo, flag, holdCount, lbp ?: 190.0, lightship ?: 10000.0, maxFw, openEditor = true)
                }) { Text("Create & Edit") }
            }
        },
        dismissButton = {
            TextButton(onClick = { vm.setNewVesselDialogOpen(false) }) { Text(strings.cancel) }
        }
    )
}

@Composable
fun ResetConfirmDialog(
    ui: AppUiState,
    strings: MaritimeStrings,
    vm: MaritimeViewModel
) {
    if (!ui.resetConfirmDialogOpen) return
    AlertDialog(
        onDismissRequest = { vm.setResetConfirmDialogOpen(false) },
        title = { Text(strings.resetInputs, fontWeight = FontWeight.Bold) },
        text = { Text("Clear all Draft Survey readings, Deductibles, Trimming, and Loadable voyage inputs while keeping ${ui.vessel.name}'s particulars & hydrostatics?") },
        confirmButton = {
            Button(onClick = { vm.resetInputsKeepVessel() }) { Text(strings.confirm) }
        },
        dismissButton = {
            TextButton(onClick = { vm.setResetConfirmDialogOpen(false) }) { Text(strings.cancel) }
        }
    )
}

@Composable
fun CsvMapperDialog(
    state: CsvMapperModalState,
    strings: MaritimeStrings,
    vm: MaritimeViewModel
) {
    val map = state.mapping
    val colLabels = state.preview.headers.mapIndexed { i, h -> "#${i + 1} $h" }

    if (state.awaitingLcfConfirm) {
        val mode = state.analysis.mode
        val title = when (mode) {
            "ApNeedsLbp" -> "Vessel LBP Required for Midship LCF"
            "ApToMidship" -> "Confirm LCF Coordinate System (AP → Midship)"
            else -> "Confirm Midship LCF Sign"
        }
        val primaryLabel = when (mode) {
            "ApNeedsLbp" -> "LBP Missing (Disabled)"
            "ApToMidship" -> "Convert to Midship (+Aft / −Fwd)"
            else -> "Flip Sign to +Aft / −Fwd"
        }
        val secondaryLabel = when (mode) {
            "ApNeedsLbp", "ApToMidship" -> "Keep as AP (+Fwd from AP)"
            else -> "Keep Original Signs"
        }
        AlertDialog(
            onDismissRequest = { vm.updateCsvMapperConfig(state.hasHeader, map) },
            title = { Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AlertBanner(state.analysis.note, isError = false)
                    Text("Rows detected: ${state.analysis.rawRows.size}", fontSize = 12.sp)
                }
            },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { vm.finalizeCsvImport(keepOriginal = false) },
                        enabled = mode != "ApNeedsLbp",
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(primaryLabel, fontSize = 12.sp) }
                    OutlinedButton(
                        onClick = { vm.finalizeCsvImport(keepOriginal = true) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(secondaryLabel, fontSize = 12.sp) }
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.updateCsvMapperConfig(state.hasHeader, map) }) {
                    Text("Back to Mapper")
                }
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = { vm.closeCsvMapper() },
        title = { Text("Hydrostatic CSV Column Mapper", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "${state.sourceLabel}: ${state.preview.lineCount} lines • ${state.preview.colCount} cols (${state.preview.delimName})",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = state.hasHeader,
                        onCheckedChange = { vm.updateCsvMapperConfig(it, map) }
                    )
                    Text("First row is header", fontSize = 12.sp)
                }

                CsvColDropdown("Draft (m)", map.draftCol, colLabels, allowNone = false) { c ->
                    vm.updateCsvMapperConfig(state.hasHeader, map.copy(draftCol = c))
                }
                CsvColDropdown("Displacement (mt)", map.dispCol, colLabels, allowNone = true) { c ->
                    vm.updateCsvMapperConfig(state.hasHeader, map.copy(dispCol = c))
                }
                CsvColDropdown("TPC (t/cm)", map.tpcCol, colLabels, allowNone = false) { c ->
                    vm.updateCsvMapperConfig(state.hasHeader, map.copy(tpcCol = c))
                }
                CsvColDropdown("MTC (t·m/cm)", map.mtcCol, colLabels, allowNone = false) { c ->
                    vm.updateCsvMapperConfig(state.hasHeader, map.copy(mtcCol = c))
                }
                CsvColDropdown("LCF (m)", map.lcfCol, colLabels, allowNone = false) { c ->
                    vm.updateCsvMapperConfig(state.hasHeader, map.copy(lcfCol = c))
                }

                AlertBanner(state.analysis.note, isError = state.analysis.rawRows.size < 2)

                // Preview table
                Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    state.preview.previewRows.take(3).forEach { r ->
                        Text(r.joinToString(" | "), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { vm.proceedCsvMapperImport() },
                enabled = state.analysis.rawRows.size >= 2
            ) { Text("Import (${state.analysis.rawRows.size} rows)") }
        },
        dismissButton = {
            TextButton(onClick = { vm.closeCsvMapper() }) { Text(strings.cancel) }
        }
    )
}

@Composable
private fun CsvColDropdown(
    label: String,
    selected: Int,
    options: List<String>,
    allowNone: Boolean,
    onSelect: (Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val currentText = if (selected < 0) "(None)" else options.getOrElse(selected) { "Col ${selected + 1}" }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Box {
            OutlinedButton(onClick = { expanded = true }) {
                Text(currentText, fontSize = 11.sp)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                if (allowNone) {
                    DropdownMenuItem(text = { Text("(None)") }, onClick = { expanded = false; onSelect(-1) })
                }
                options.forEachIndexed { idx, txt ->
                    DropdownMenuItem(text = { Text(txt) }, onClick = { expanded = false; onSelect(idx) })
                }
            }
        }
    }
}
