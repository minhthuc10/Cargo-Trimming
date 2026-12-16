package com.maritime.cargotrimming

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private lateinit var rootView: FrameLayout
    private lateinit var webView: WebView
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var pendingPdfFileName: String? = null
    private var pendingJsonFileName: String? = null
    private var pendingXlsxFileName: String? = null
    private var isExportPickerOpen: Boolean = false
    private var backInvokedCallback: OnBackInvokedCallback? = null
    private val ioExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        cleanupStalePendingFiles()
        pendingPdfFileName = savedInstanceState?.getString(STATE_PENDING_PDF_FILE)
        pendingJsonFileName = savedInstanceState?.getString(STATE_PENDING_JSON_FILE)
        pendingXlsxFileName = savedInstanceState?.getString(STATE_PENDING_XLSX_FILE)
        isExportPickerOpen = savedInstanceState?.getBoolean(STATE_EXPORT_PICKER_OPEN, false) ?: false

        rootView = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#EEF3F8"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val root = rootView

        webView = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.parseColor("#EEF3F8"))
            overScrollMode = View.OVER_SCROLL_NEVER

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = true
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = false
                builtInZoomControls = false
                displayZoomControls = false
                setSupportZoom(false)
                cacheMode = WebSettings.LOAD_NO_CACHE
            }

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val url = request?.url?.toString() ?: return true
                    val allowed = url == APP_ENTRY_URL ||
                        url.startsWith("$APP_ENTRY_URL#") ||
                        url.startsWith("$APP_ENTRY_URL?")
                    return !allowed
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    webView: WebView?,
                    callback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    filePathCallback?.onReceiveValue(null)
                    filePathCallback = callback
                    return try {
                        val acceptTypes = fileChooserParams?.acceptTypes?.filterNotNull().orEmpty()
                        val isJsonPicker = acceptTypes.any { it.contains("json", ignoreCase = true) }
                        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "*/*"
                            putExtra(
                                Intent.EXTRA_MIME_TYPES,
                                if (isJsonPicker) {
                                    arrayOf(
                                        "application/json",
                                        "text/json",
                                        "text/plain",
                                        "application/octet-stream",
                                        "*/*"
                                    )
                                } else {
                                    arrayOf(
                                        "text/csv",
                                        "text/plain",
                                        "text/tab-separated-values",
                                        "text/comma-separated-values",
                                        "application/csv",
                                        "application/json",
                                        "*/*"
                                    )
                                }
                            )
                        }
                        val chooserTitle = if (isJsonPicker) "Import Vessel JSON" else "Import Hydrostatic CSV / TXT"
                        @Suppress("DEPRECATION")
                        startActivityForResult(
                            Intent.createChooser(intent, chooserTitle),
                            FILE_CHOOSER_REQUEST_CODE
                        )
                        true
                    } catch (_: Exception) {
                        // Per WebChromeClient contract, returning false tells WebView to cancel the chooser itself.
                        filePathCallback = null
                        false
                    }
                }
            }

            addJavascriptInterface(AndroidBridge(), "AndroidBridge")
        }

        root.addView(webView)
        setContentView(root)

        root.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val sysBars = insets.getInsets(
                    WindowInsets.Type.systemBars() or
                        WindowInsets.Type.displayCutout() or
                        WindowInsets.Type.ime()
                )
                view.setPadding(sysBars.left, sysBars.top, sysBars.right, sysBars.bottom)
                WindowInsets.CONSUMED
            } else {
                @Suppress("DEPRECATION")
                view.setPadding(
                    insets.systemWindowInsetLeft,
                    insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight,
                    insets.systemWindowInsetBottom
                )
                @Suppress("DEPRECATION")
                insets.consumeSystemWindowInsets()
            }
        }
        root.requestApplyInsets()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val cb = OnBackInvokedCallback { handleBackNavigation() }
            backInvokedCallback = cb
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                cb
            )
        }

        val restored = if (savedInstanceState != null) webView.restoreState(savedInstanceState) else null
        if (restored == null) {
            webView.loadUrl(APP_ENTRY_URL)
        }
    }

    private fun handleBackNavigation() {
        if (!::webView.isInitialized) {
            finish()
            return
        }
        webView.evaluateJavascript(
            "(function(){try{return Boolean(window.__handleNativeBack&&window.__handleNativeBack());}catch(e){return false;}})()"
        ) { result ->
            if (isDestroyed || isFinishing) return@evaluateJavascript
            if (result == "true") return@evaluateJavascript
            if (webView.canGoBack()) {
                webView.goBack()
            } else {
                finish()
            }
        }
    }

    private fun writePendingTempFile(payload: String): String {
        val fileName = "$PENDING_FILE_PREFIX${UUID.randomUUID()}.tmp"
        val file = File(cacheDir, fileName)
        file.writeText(payload, Charsets.UTF_8)
        return fileName
    }

    private fun resolvePendingTempFile(fileName: String?): File? {
        if (fileName.isNullOrBlank()) return null
        val safeBase = File(fileName).name
        if (!safeBase.startsWith(PENDING_FILE_PREFIX)) return null
        return File(cacheDir, safeBase)
    }

    private fun deletePendingTempFile(fileName: String?) {
        resolvePendingTempFile(fileName)?.let { file ->
            try {
                if (file.exists()) file.delete()
            } catch (_: Exception) {}
        }
    }

    private fun cleanupStalePendingFiles() {
        val cutoff = System.currentTimeMillis() - STALE_TEMP_AGE_MS
        cacheDir.listFiles { _, name -> name.startsWith(PENDING_FILE_PREFIX) }?.forEach { file ->
            try {
                if (file.lastModified() < cutoff) file.delete()
            } catch (_: Exception) {}
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == FILE_CHOOSER_REQUEST_CODE) {
            val result = if (resultCode == RESULT_OK && data?.data != null) {
                arrayOf(data.data!!)
            } else {
                null
            }
            filePathCallback?.onReceiveValue(result)
            filePathCallback = null
        } else if (requestCode == PDF_EXPORT_REQUEST_CODE) {
            isExportPickerOpen = false
            val tempFile = resolvePendingTempFile(pendingPdfFileName)
            pendingPdfFileName = null
            val uri = data?.data
            if (resultCode == RESULT_OK && uri != null && tempFile != null) {
                val appCtx = applicationContext
                val resolver = appCtx.contentResolver
                val mainHandler = Handler(Looper.getMainLooper())
                ioExecutor.execute {
                    try {
                        val pdfJson = tempFile.readText(Charsets.UTF_8)
                        val report = SurveyPdf.fromJson(pdfJson)
                        val out = openTruncatingOutputStream(resolver, uri)
                        out.use { SurveyPdf.write(report, it) }
                        mainHandler.post {
                            Toast.makeText(appCtx, "PDF report saved", Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: Exception) {
                        val msg = e.message ?: "Unknown error"
                        mainHandler.post {
                            Toast.makeText(appCtx, "PDF export failed: $msg", Toast.LENGTH_LONG).show()
                        }
                    } finally {
                        try {
                            if (tempFile.exists()) tempFile.delete()
                        } catch (_: Exception) {}
                    }
                }
            } else if (tempFile != null) {
                try {
                    if (tempFile.exists()) tempFile.delete()
                } catch (_: Exception) {}
            }
        } else if (requestCode == JSON_EXPORT_REQUEST_CODE) {
            isExportPickerOpen = false
            val tempFile = resolvePendingTempFile(pendingJsonFileName)
            pendingJsonFileName = null
            val uri = data?.data
            if (resultCode == RESULT_OK && uri != null && tempFile != null) {
                val appCtx = applicationContext
                val resolver = appCtx.contentResolver
                val mainHandler = Handler(Looper.getMainLooper())
                ioExecutor.execute {
                    try {
                        val out = openTruncatingOutputStream(resolver, uri)
                        out.use { dst ->
                            tempFile.inputStream().use { src -> src.copyTo(dst) }
                            dst.flush()
                        }
                        mainHandler.post {
                            Toast.makeText(appCtx, "Vessel JSON saved", Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: Exception) {
                        val msg = e.message ?: "Unknown error"
                        mainHandler.post {
                            Toast.makeText(appCtx, "JSON export failed: $msg", Toast.LENGTH_LONG).show()
                        }
                    } finally {
                        try {
                            if (tempFile.exists()) tempFile.delete()
                        } catch (_: Exception) {}
                    }
                }
            } else if (tempFile != null) {
                try {
                    if (tempFile.exists()) tempFile.delete()
                } catch (_: Exception) {}
            }
        } else if (requestCode == XLSX_EXPORT_REQUEST_CODE) {
            isExportPickerOpen = false
            val tempFile = resolvePendingTempFile(pendingXlsxFileName)
            pendingXlsxFileName = null
            val uri = data?.data
            if (resultCode == RESULT_OK && uri != null && tempFile != null) {
                val appCtx = applicationContext
                val resolver = appCtx.contentResolver
                val mainHandler = Handler(Looper.getMainLooper())
                ioExecutor.execute {
                    try {
                        val b64 = tempFile.readText(Charsets.UTF_8)
                        val bytes = Base64.decode(b64, Base64.DEFAULT)
                        val out = openTruncatingOutputStream(resolver, uri)
                        out.use { dst ->
                            dst.write(bytes)
                            dst.flush()
                        }
                        mainHandler.post {
                            Toast.makeText(appCtx, "Excel report saved", Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: Exception) {
                        val msg = e.message ?: "Unknown error"
                        mainHandler.post {
                            Toast.makeText(appCtx, "Excel export failed: $msg", Toast.LENGTH_LONG).show()
                        }
                    } finally {
                        try {
                            if (tempFile.exists()) tempFile.delete()
                        } catch (_: Exception) {}
                    }
                }
            } else if (tempFile != null) {
                try {
                    if (tempFile.exists()) tempFile.delete()
                } catch (_: Exception) {}
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::webView.isInitialized) {
            webView.saveState(outState)
        }
        // Only store tiny temp filenames (not multi-hundred-KB JSON payloads) to prevent TransactionTooLargeException
        pendingPdfFileName?.let { outState.putString(STATE_PENDING_PDF_FILE, it) }
        pendingJsonFileName?.let { outState.putString(STATE_PENDING_JSON_FILE, it) }
        pendingXlsxFileName?.let { outState.putString(STATE_PENDING_XLSX_FILE, it) }
        outState.putBoolean(STATE_EXPORT_PICKER_OPEN, isExportPickerOpen)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        handleBackNavigation()
    }

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backInvokedCallback?.let {
                onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it)
            }
            backInvokedCallback = null
        }
        ioExecutor.shutdown()
        filePathCallback?.onReceiveValue(null)
        filePathCallback = null
        if (isFinishing) {
            deletePendingTempFile(pendingPdfFileName)
            deletePendingTempFile(pendingJsonFileName)
            deletePendingTempFile(pendingXlsxFileName)
        }
        pendingPdfFileName = null
        pendingJsonFileName = null
        pendingXlsxFileName = null
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.removeJavascriptInterface("AndroidBridge")
            if (::rootView.isInitialized) {
                rootView.removeView(webView)
            }
            webView.destroy()
        }
        super.onDestroy()
    }

    private inner class AndroidBridge {
        @JavascriptInterface
        fun copyText(text: String) {
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("Draft Survey & Trimming Report", text))
            }
        }

        @JavascriptInterface
        fun setSystemTheme(isDark: Boolean) {
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                val bg = Color.parseColor(if (isDark) "#0B121B" else "#EEF3F8")
                if (::rootView.isInitialized) rootView.setBackgroundColor(bg)
                if (::webView.isInitialized) webView.setBackgroundColor(bg)
                @Suppress("DEPRECATION")
                window.statusBarColor = bg
                // API 24-26 cannot invert white nav icons, so keep a dark nav bar background there
                val navBg = if (isDark) {
                    bg
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    bg
                } else {
                    Color.parseColor("#102033")
                }
                @Suppress("DEPRECATION")
                window.navigationBarColor = navBg
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val appearance = if (isDark) 0 else (
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                        WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                    )
                    window.insetsController?.setSystemBarsAppearance(
                        appearance,
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                        WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                    )
                } else {
                    @Suppress("DEPRECATION")
                    var flags = if (isDark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                    if (!isDark && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        @Suppress("DEPRECATION")
                        flags = flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                    }
                    @Suppress("DEPRECATION")
                    window.decorView.systemUiVisibility = flags
                }
            }
        }

        @JavascriptInterface
        fun exportSurveyPdf(reportJson: String, fileName: String) {
            runOnUiThread {
                if (isDestroyed || isFinishing || isExportPickerOpen) return@runOnUiThread
                var tempName: String? = null
                try {
                    // Validate JSON up front before launching the system Save picker
                    SurveyPdf.fromJson(reportJson)
                    tempName = writePendingTempFile(reportJson)
                    deletePendingTempFile(pendingPdfFileName)
                    pendingPdfFileName = tempName
                    val safeName = fileName.ifBlank { "Draft-Survey-Report.pdf" }
                    val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "application/pdf"
                        putExtra(
                            Intent.EXTRA_TITLE,
                            if (safeName.endsWith(".pdf", ignoreCase = true)) safeName else "$safeName.pdf"
                        )
                    }
                    isExportPickerOpen = true
                    @Suppress("DEPRECATION")
                    startActivityForResult(intent, PDF_EXPORT_REQUEST_CODE)
                } catch (e: Exception) {
                    isExportPickerOpen = false
                    deletePendingTempFile(tempName)
                    pendingPdfFileName = null
                    Toast.makeText(this@MainActivity, "Cannot export PDF: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }

        @JavascriptInterface
        fun exportJsonFile(jsonContent: String, fileName: String) {
            runOnUiThread {
                if (isDestroyed || isFinishing || isExportPickerOpen) return@runOnUiThread
                var tempName: String? = null
                try {
                    tempName = writePendingTempFile(jsonContent)
                    deletePendingTempFile(pendingJsonFileName)
                    pendingJsonFileName = tempName
                    val safeName = fileName.ifBlank { "vessel-profile.json" }
                    val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "application/json"
                        putExtra(
                            Intent.EXTRA_TITLE,
                            if (safeName.endsWith(".json", ignoreCase = true)) safeName else "$safeName.json"
                        )
                    }
                    isExportPickerOpen = true
                    @Suppress("DEPRECATION")
                    startActivityForResult(intent, JSON_EXPORT_REQUEST_CODE)
                } catch (e: Exception) {
                    isExportPickerOpen = false
                    deletePendingTempFile(tempName)
                    pendingJsonFileName = null
                    Toast.makeText(this@MainActivity, "Cannot export JSON: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
        @JavascriptInterface
        fun exportXlsxFile(base64Content: String, fileName: String) {
            runOnUiThread {
                if (isDestroyed || isFinishing || isExportPickerOpen) return@runOnUiThread
                var tempName: String? = null
                try {
                    tempName = writePendingTempFile(base64Content)
                    deletePendingTempFile(pendingXlsxFileName)
                    pendingXlsxFileName = tempName
                    val safeName = fileName.ifBlank { "Draft-Survey-Report.xlsx" }
                    val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                        putExtra(
                            Intent.EXTRA_TITLE,
                            if (safeName.endsWith(".xlsx", ignoreCase = true)) safeName else "$safeName.xlsx"
                        )
                    }
                    isExportPickerOpen = true
                    @Suppress("DEPRECATION")
                    startActivityForResult(intent, XLSX_EXPORT_REQUEST_CODE)
                } catch (e: Exception) {
                    isExportPickerOpen = false
                    deletePendingTempFile(tempName)
                    pendingXlsxFileName = null
                    Toast.makeText(this@MainActivity, "Cannot export Excel: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    companion object {
        private const val APP_ENTRY_URL = "file:///android_asset/index.html"
        private const val FILE_CHOOSER_REQUEST_CODE = 1001
        private const val PDF_EXPORT_REQUEST_CODE = 1002
        private const val JSON_EXPORT_REQUEST_CODE = 1003
        private const val XLSX_EXPORT_REQUEST_CODE = 1004
        private const val STATE_PENDING_PDF_FILE = "pending_pdf_file"
        private const val STATE_PENDING_JSON_FILE = "pending_json_file"
        private const val STATE_PENDING_XLSX_FILE = "pending_xlsx_file"
        private const val STATE_EXPORT_PICKER_OPEN = "export_picker_open"
        private const val PENDING_FILE_PREFIX = "pending_export_"
        private const val STALE_TEMP_AGE_MS = 60L * 60L * 1000L

        @Throws(IOException::class)
        private fun openTruncatingOutputStream(resolver: ContentResolver, uri: Uri): OutputStream {
            val stream = try {
                resolver.openOutputStream(uri, "wt")
            } catch (_: IllegalArgumentException) {
                resolver.openOutputStream(uri, "w")
            } catch (_: UnsupportedOperationException) {
                resolver.openOutputStream(uri, "w")
            }
            return stream ?: throw IOException("Unable to open output stream")
        }
    }
}
