package com.maritime.cargotrimming

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Anchor
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DirectionsBoat
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maritime.cargotrimming.i18n.stringsFor
import com.maritime.cargotrimming.ui.screens.EditVesselScreen
import com.maritime.cargotrimming.ui.screens.LoadableScreen
import com.maritime.cargotrimming.ui.screens.ReportScreen
import com.maritime.cargotrimming.ui.screens.SurveyScreen
import com.maritime.cargotrimming.ui.screens.TrimmingScreen
import com.maritime.cargotrimming.ui.screens.TrimmingTableScreen
import com.maritime.cargotrimming.ui.theme.MaritimeTheme
import com.maritime.cargotrimming.viewmodel.MaritimeViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: MaritimeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaritimeAppRoot(viewModel = viewModel)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaritimeAppRoot(viewModel: MaritimeViewModel) {
    val ui by viewModel.ui.collectAsState()
    val strings = stringsFor(ui.lang)
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(ui.statusBanner) {
        ui.statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    val pdfExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val bytes = viewModel.generatePdfBytes()
                context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    out.write(bytes)
                    out.flush()
                }
            }.onSuccess {
                Toast.makeText(context, "PDF report saved (Rust PDF)", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, "PDF export failed: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val jsonExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val json = viewModel.exportVesselJson()
                context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                    out.flush()
                }
            }.onSuccess {
                Toast.makeText(context, "Vessel JSON saved", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, "JSON export failed: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val jsonImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                val msg = viewModel.importVesselJson(text)
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, "Import failed: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val csvImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                val msg = viewModel.importHydroCsv(text)
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }.onFailure { err ->
                Toast.makeText(context, "CSV import failed: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    MaritimeTheme(darkTheme = ui.isDark) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    title = {
                        Column {
                            Text(
                                text = if (ui.editVesselOpen) strings.editVessel else ui.vessel.name,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${strings.rustEngineBadge} v${ui.engineVersion} • ${ui.vessel.holds.size}H",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    actions = {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            TextButton(onClick = { viewModel.toggleLanguage() }) {
                                Text(ui.lang.badge, fontWeight = FontWeight.ExtraBold)
                            }
                            IconButton(onClick = { viewModel.toggleTheme() }) {
                                Icon(
                                    imageVector = if (ui.isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
                                    contentDescription = if (ui.isDark) strings.dayMode else strings.nightBridge
                                )
                            }
                            IconButton(onClick = { viewModel.setEditVesselOpen(!ui.editVesselOpen) }) {
                                Icon(
                                    imageVector = if (ui.editVesselOpen) Icons.Default.DirectionsBoat else Icons.Default.Tune,
                                    contentDescription = strings.editVessel
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!ui.editVesselOpen) {
                    NavigationBar {
                        val tabs = listOf(
                            Triple(0, strings.tabSurvey, Icons.Default.Anchor),
                            Triple(1, strings.tabTrimming, Icons.Default.Balance),
                            Triple(2, strings.tabLoadable, Icons.Default.Assessment),
                            Triple(3, strings.tabTable, Icons.Default.TableChart),
                            Triple(4, strings.tabReport, Icons.Default.Description)
                        )
                        tabs.forEach { (idx, label, icon) ->
                            NavigationBarItem(
                                selected = ui.activeTab == idx,
                                onClick = { viewModel.selectTab(idx) },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label, fontSize = 10.sp, maxLines = 1) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (ui.editVesselOpen) {
                    EditVesselScreen(
                        ui = ui,
                        strings = strings,
                        vm = viewModel,
                        onImportCsvClick = { csvImportLauncher.launch(arrayOf("text/*", "application/csv", "*/*")) },
                        onExportJsonClick = {
                            val safe = ui.vessel.name.replace(Regex("[^A-Za-z0-9_-]"), "_")
                            jsonExportLauncher.launch("${safe.ifBlank { "vessel" }}-backup.json")
                        },
                        onImportJsonClick = { jsonImportLauncher.launch(arrayOf("application/json", "text/*", "*/*")) }
                    )
                } else {
                    when (ui.activeTab) {
                        0 -> SurveyScreen(ui = ui, strings = strings, vm = viewModel)
                        1 -> TrimmingScreen(ui = ui, strings = strings, vm = viewModel)
                        2 -> LoadableScreen(ui = ui, strings = strings, vm = viewModel)
                        3 -> TrimmingTableScreen(ui = ui, strings = strings)
                        else -> ReportScreen(
                            ui = ui,
                            strings = strings,
                            vm = viewModel,
                            onCopyText = { txt ->
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cb?.setPrimaryClip(ClipData.newPlainText("Draft Survey Report", txt))
                                Toast.makeText(context, "Report copied", Toast.LENGTH_SHORT).show()
                            },
                            onExportPdf = {
                                val safe = ui.vessel.name.replace(Regex("[^A-Za-z0-9_-]"), "_")
                                pdfExportLauncher.launch("${safe.ifBlank { "Draft-Survey" }}-Report.pdf")
                            }
                        )
                    }
                }
            }
        }
    }
}
