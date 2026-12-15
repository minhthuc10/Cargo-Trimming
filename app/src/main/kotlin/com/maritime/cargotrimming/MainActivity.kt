package com.maritime.cargotrimming

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DirectionsBoat
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maritime.cargotrimming.i18n.stringsFor
import com.maritime.cargotrimming.ui.screens.CsvMapperDialog
import com.maritime.cargotrimming.ui.screens.DeleteVesselConfirmDialog
import com.maritime.cargotrimming.ui.screens.EditVesselScreen
import com.maritime.cargotrimming.ui.screens.LoadableScreen
import com.maritime.cargotrimming.ui.screens.MaritimeDrawerContent
import com.maritime.cargotrimming.ui.screens.NewVesselDialog
import com.maritime.cargotrimming.ui.screens.ReportScreen
import com.maritime.cargotrimming.ui.screens.ResetConfirmDialog
import com.maritime.cargotrimming.ui.screens.SaveSurveyDialog
import com.maritime.cargotrimming.ui.screens.SavedSurveysScreen
import com.maritime.cargotrimming.ui.screens.SurveyScreen
import com.maritime.cargotrimming.ui.screens.TrimmingScreen
import com.maritime.cargotrimming.ui.screens.TrimmingTableScreen
import com.maritime.cargotrimming.ui.screens.VesselManagementScreen
import com.maritime.cargotrimming.ui.theme.MaritimeTheme
import com.maritime.cargotrimming.viewmodel.ActiveOverlay
import com.maritime.cargotrimming.viewmodel.MaritimeViewModel
import kotlinx.coroutines.launch
import java.io.FileOutputStream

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

private fun copyTextToClipboard(context: Context, label: String, text: String, toastMsg: String) {
    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cb?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
}

private fun printPdfBytes(context: Context, jobName: String, pdfBytes: ByteArray) {
    val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: run {
        Toast.makeText(context, "Print service unavailable", Toast.LENGTH_SHORT).show()
        return
    }
    val adapter = object : PrintDocumentAdapter() {
        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                return
            }
            val info = PrintDocumentInfo.Builder("$jobName.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                .build()
            callback.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onWriteCancelled()
                return
            }
            try {
                FileOutputStream(destination.fileDescriptor).use { out ->
                    out.write(pdfBytes)
                    out.flush()
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed(e.message)
            }
        }
    }
    val attrs = PrintAttributes.Builder()
        .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
        .build()
    printManager.print(jobName, adapter, attrs)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaritimeAppRoot(viewModel: MaritimeViewModel) {
    val ui by viewModel.ui.collectAsState()
    val strings = stringsFor(ui.lang)
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    LaunchedEffect(ui.statusBanner) {
        ui.statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    BackHandler(enabled = ui.csvMapper != null || drawerState.isOpen || ui.overlay != ActiveOverlay.NONE) {
        when {
            ui.csvMapper != null -> viewModel.closeCsvMapper()
            drawerState.isOpen -> scope.launch { drawerState.close() }
            ui.overlay != ActiveOverlay.NONE -> viewModel.setOverlay(ActiveOverlay.NONE)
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

    var pendingExportVesselId by remember { mutableStateOf<String?>(null) }

    val vesselJsonExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val targetId = pendingExportVesselId
        pendingExportVesselId = null
        if (uri != null) {
            runCatching {
                val json = viewModel.exportVesselJson(targetId)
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

    val fleetJsonExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val json = viewModel.exportFleetJson()
                context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                    out.flush()
                }
            }.onSuccess {
                Toast.makeText(context, "Fleet JSON saved", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, "Fleet export failed: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val jsonImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                val msg = viewModel.importVesselOrFleetJson(text)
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
                viewModel.openCsvMapper(text, "Imported CSV")
            }.onFailure { err ->
                Toast.makeText(context, "CSV read failed: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val topTitle = when (ui.overlay) {
        ActiveOverlay.EDIT_VESSEL -> strings.editVessel
        ActiveOverlay.VESSEL_MANAGER -> strings.vesselManagement
        ActiveOverlay.SAVED_SURVEYS -> strings.savedSurveys
        ActiveOverlay.NONE -> ui.vessel.name
    }

    MaritimeTheme(darkTheme = ui.isDark) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                MaritimeDrawerContent(
                    ui = ui,
                    strings = strings,
                    vm = viewModel,
                    closeDrawer = { scope.launch { drawerState.close() } }
                )
            }
        ) {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            titleContentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        navigationIcon = {
                            if (ui.overlay != ActiveOverlay.NONE) {
                                IconButton(onClick = { viewModel.setOverlay(ActiveOverlay.NONE) }) {
                                    Icon(Icons.Default.Close, contentDescription = strings.saveClose)
                                }
                            } else {
                                IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                    Icon(Icons.Default.Menu, contentDescription = "Menu")
                                }
                            }
                        },
                        title = {
                            Column {
                                Text(
                                    text = topTitle,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${strings.rustEngineBadge} v${ui.engineVersion} • ${ui.vessel.holds.size}H • ${ui.fleet.size} Fleet",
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
                                IconButton(onClick = {
                                    val next = if (ui.overlay == ActiveOverlay.EDIT_VESSEL) ActiveOverlay.NONE else ActiveOverlay.EDIT_VESSEL
                                    viewModel.setOverlay(next)
                                }) {
                                    Icon(
                                        imageVector = if (ui.overlay == ActiveOverlay.EDIT_VESSEL) Icons.Default.DirectionsBoat else Icons.Default.Tune,
                                        contentDescription = strings.editVessel
                                    )
                                }
                            }
                        }
                    )
                },
                bottomBar = {
                    if (ui.overlay == ActiveOverlay.NONE) {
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
                    when (ui.overlay) {
                        ActiveOverlay.EDIT_VESSEL -> EditVesselScreen(
                            ui = ui,
                            strings = strings,
                            vm = viewModel,
                            onImportCsvClick = { csvImportLauncher.launch(arrayOf("*/*")) },
                            onCopyCsvClick = { csv -> copyTextToClipboard(context, "Hydrostatic CSV", csv, "CSV copied") },
                            onExportJsonClick = {
                                pendingExportVesselId = ui.activeVesselId
                                val safe = ui.vessel.name.replace(Regex("[^A-Za-z0-9_-]"), "-")
                                vesselJsonExportLauncher.launch("${safe.ifBlank { "vessel" }}-vessel.json")
                            },
                            onImportJsonClick = { jsonImportLauncher.launch(arrayOf("*/*")) }
                        )

                        ActiveOverlay.VESSEL_MANAGER -> VesselManagementScreen(
                            ui = ui,
                            strings = strings,
                            vm = viewModel,
                            onImportJson = { jsonImportLauncher.launch(arrayOf("*/*")) },
                            onExportFleetJson = {
                                val svTag = if (ui.savedSurveys.isNotEmpty()) "-surveys-${ui.savedSurveys.size}" else ""
                                fleetJsonExportLauncher.launch("vessel-fleet-${ui.fleet.size}$svTag.json")
                            },
                            onExportVesselJson = { vesselId, vesselName ->
                                pendingExportVesselId = vesselId
                                val safe = vesselName.replace(Regex("[^A-Za-z0-9_-]"), "-")
                                vesselJsonExportLauncher.launch("${safe.ifBlank { "vessel" }}-vessel.json")
                            }
                        )

                        ActiveOverlay.SAVED_SURVEYS -> SavedSurveysScreen(
                            ui = ui,
                            strings = strings,
                            vm = viewModel
                        )

                        ActiveOverlay.NONE -> when (ui.activeTab) {
                            0 -> SurveyScreen(ui = ui, strings = strings, vm = viewModel)
                            1 -> TrimmingScreen(
                                ui = ui,
                                strings = strings,
                                vm = viewModel,
                                onCopyReport = { txt -> copyTextToClipboard(context, "Trimming Plan", txt, "Trimming report copied") }
                            )
                            2 -> LoadableScreen(
                                ui = ui,
                                strings = strings,
                                vm = viewModel,
                                onCopyReport = { txt -> copyTextToClipboard(context, "Loadable Report", txt, "Loadable report copied") }
                            )
                            3 -> TrimmingTableScreen(ui = ui, strings = strings, vm = viewModel)
                            else -> ReportScreen(
                                ui = ui,
                                strings = strings,
                                vm = viewModel,
                                onCopyText = { txt -> copyTextToClipboard(context, "Draft Survey Report", txt, "Report copied") },
                                onExportPdf = {
                                    val safe = ui.vessel.name.replace(Regex("[^A-Za-z0-9_-]"), "_")
                                    pdfExportLauncher.launch("${safe.ifBlank { "Draft-Survey" }}-Report.pdf")
                                },
                                onPrintPdf = {
                                    runCatching {
                                        val bytes = viewModel.generatePdfBytes()
                                        val safe = ui.vessel.name.replace(Regex("[^A-Za-z0-9_-]"), "_")
                                        printPdfBytes(context, "${safe.ifBlank { "Draft-Survey" }}-Report", bytes)
                                    }.onFailure { err ->
                                        Toast.makeText(context, "Print failed: ${err.message}", Toast.LENGTH_LONG).show()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        // Global Modals & Interactive CSV Mapper
        SaveSurveyDialog(ui = ui, strings = strings, vm = viewModel)
        NewVesselDialog(ui = ui, strings = strings, vm = viewModel)
        ResetConfirmDialog(ui = ui, strings = strings, vm = viewModel)
        DeleteVesselConfirmDialog(ui = ui, strings = strings, vm = viewModel)
        ui.csvMapper?.let { state ->
            CsvMapperDialog(state = state, strings = strings, vm = viewModel)
        }
    }
}
