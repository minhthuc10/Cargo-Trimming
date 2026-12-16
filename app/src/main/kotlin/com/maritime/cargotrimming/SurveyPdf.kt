package com.maritime.cargotrimming

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import org.json.JSONObject
import java.io.IOException
import java.io.OutputStream
import kotlin.math.max

/**
 * Renders the Draft Survey Report as a single-page A4 portrait PDF matching the
 * classic maritime two-column reference layout, supporting both Comparison
 * (Initial–Final / Initial–Intermediate) and Single-stage survey modes.
 */
internal object SurveyPdf {
    data class BannerItem(val label: String, val value: String)
    data class InfoItem(val label: String, val value: String)
    data class ObservedRow(
        val station: String,
        val initPort: String,
        val initStbd: String,
        val initMean: String,
        val initCorr: String,
        val endPort: String,
        val endStbd: String,
        val endMean: String,
        val endCorr: String
    )
    data class LedgerItem(
        val type: String, // "band" | "row"
        val label: String,
        val col1: String,
        val col2: String,
        val tone: String  // "none" | "subtle" | "strong"
    )
    data class MetaRow(val left: String, val right: String)
    data class SheetRow(
        val label: String,
        val col1: String,
        val col2: String,
        val highlight: Boolean = false,
        val span: Boolean = false,
        val boldVal: Boolean = false
    )
    data class Signature(val label: String, val name: String, val date: String)
    data class Report(
        val title: String,
        val isCompare: Boolean,
        val endColLabel: String,
        val banner: List<BannerItem>,
        val infoStrip: List<InfoItem>,
        val observedRows: List<ObservedRow>,
        val observedNote: String,
        val calcRows: List<LedgerItem>,
        val deductRows: List<LedgerItem>,
        val resultRows: List<LedgerItem>,
        val remark: String,
        val signatures: List<Signature>,
        val pageFooter: String,
        val subtitle: String = "",
        val endColHeader: String = "FINAL SURVEY",
        val metaRows: List<MetaRow> = emptyList(),
        val sheetRows: List<SheetRow> = emptyList()
    )

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val LEFT = 20
    private const val RIGHT = PAGE_WIDTH - LEFT
    private const val TOP = 16
    private const val BOTTOM = PAGE_HEIGHT - 18
    private const val CONTENT_WIDTH = RIGHT - LEFT

    // Crisp Maritime Steel-Navy Palette (matches reference image)
    private const val DARK_NAVY = 0xFF102033.toInt()
    private const val STEEL_BLUE = 0xFF285882.toInt()
    private const val HEADER_RULE = 0xFF16324A.toInt()
    private const val INK = 0xFF1D2939.toInt()
    private const val MUTED = 0xFF667587.toInt()
    private const val BANNER_LBL = 0xFF8EA7BE.toInt()
    private const val SUB_BAND_BG = 0xFFEBF1F6.toInt()
    private const val SUB_BAND_TEXT = 0xFF3E6385.toInt()
    private const val SUBTLE_BLUE_BG = 0xFFEAF2FA.toInt()
    private const val STRONG_BLUE_BG = 0xFFD9E8F6.toInt()
    private const val STRONG_BLUE_TEXT = 0xFF1B4F82.toInt()
    private const val TH_BG = 0xFFF2F5F8.toInt()
    private const val ZEBRA_BG = 0xFFFAFBFD.toInt()
    private const val BORDER = 0xFFCFD8E1.toInt()
    private const val RULE = 0xFFE3E9EF.toInt()

    private fun optStr(obj: JSONObject, key: String, fallback: String = ""): String {
        return if (obj.isNull(key)) fallback else obj.optString(key, fallback)
    }

    fun fromJson(json: String): Report {
        val obj = JSONObject(json)
        val title = optStr(obj, "title", "DRAFT SURVEY REPORT")
        val subtitle = optStr(obj, "subtitle", "")
        val isCompare = obj.optBoolean("isCompare", optStr(obj, "mode", "compare") == "compare")
        val endColLabel = optStr(obj, "endColLabel", "Final")
        val endColHeader = optStr(obj, "endColHeader", "${endColLabel.uppercase()} SURVEY")
        val observedNote = optStr(obj, "observedNote", "")
        val remark = optStr(obj, "remark", "")
        val pageFooter = optStr(obj, "pageFooter", "Page 1 of 1")

        val metaRows = mutableListOf<MetaRow>()
        obj.optJSONArray("metaRows")?.let { arr ->
            for (i in 0 until arr.length()) {
                val it = arr.getJSONObject(i)
                metaRows.add(MetaRow(optStr(it, "left"), optStr(it, "right")))
            }
        }

        val sheetRows = mutableListOf<SheetRow>()
        obj.optJSONArray("sheetRows")?.let { arr ->
            for (i in 0 until arr.length()) {
                val it = arr.getJSONObject(i)
                sheetRows.add(
                    SheetRow(
                        label = optStr(it, "label"),
                        col1 = optStr(it, "col1", "—"),
                        col2 = optStr(it, "col2", "—"),
                        highlight = it.optBoolean("highlight", false),
                        span = it.optBoolean("span", false),
                        boldVal = it.optBoolean("boldVal", false)
                    )
                )
            }
        }

        val banner = mutableListOf<BannerItem>()
        obj.optJSONArray("banner")?.let { arr ->
            for (i in 0 until arr.length()) {
                val it = arr.getJSONObject(i)
                banner.add(BannerItem(optStr(it, "label"), optStr(it, "value", "-")))
            }
        }

        val infoStrip = mutableListOf<InfoItem>()
        obj.optJSONArray("infoStrip")?.let { arr ->
            for (i in 0 until arr.length()) {
                val it = arr.getJSONObject(i)
                infoStrip.add(InfoItem(optStr(it, "label"), optStr(it, "value", "-")))
            }
        }

        val observedRows = mutableListOf<ObservedRow>()
        obj.optJSONArray("observedRows")?.let { arr ->
            for (i in 0 until arr.length()) {
                val it = arr.getJSONObject(i)
                observedRows.add(
                    ObservedRow(
                        station = optStr(it, "station"),
                        initPort = optStr(it, "initPort", "-"),
                        initStbd = optStr(it, "initStbd", "-"),
                        initMean = optStr(it, "initMean", "-"),
                        initCorr = optStr(it, "initCorr", "-"),
                        endPort = optStr(it, "endPort", "-"),
                        endStbd = optStr(it, "endStbd", "-"),
                        endMean = optStr(it, "endMean", "-"),
                        endCorr = optStr(it, "endCorr", "-")
                    )
                )
            }
        }

        fun parseLedger(key: String): List<LedgerItem> {
            val out = mutableListOf<LedgerItem>()
            obj.optJSONArray(key)?.let { arr ->
                for (i in 0 until arr.length()) {
                    val it = arr.getJSONObject(i)
                    out.add(
                        LedgerItem(
                            type = optStr(it, "type", "row"),
                            label = optStr(it, "label"),
                            col1 = optStr(it, "col1", ""),
                            col2 = optStr(it, "col2", ""),
                            tone = optStr(it, "tone", "none")
                        )
                    )
                }
            }
            return out
        }

        val signatures = mutableListOf<Signature>()
        obj.optJSONArray("signatures")?.let { arr ->
            for (i in 0 until arr.length()) {
                val it = arr.getJSONObject(i)
                signatures.add(
                    Signature(
                        label = optStr(it, "label"),
                        name = optStr(it, "name", ""),
                        date = optStr(it, "date", "")
                    )
                )
            }
        }

        return Report(
            title = title,
            isCompare = isCompare,
            endColLabel = endColLabel,
            banner = banner,
            infoStrip = infoStrip,
            observedRows = observedRows,
            observedNote = observedNote,
            calcRows = parseLedger("calcRows"),
            deductRows = parseLedger("deductRows"),
            resultRows = parseLedger("resultRows"),
            remark = remark,
            signatures = signatures,
            pageFooter = pageFooter,
            subtitle = subtitle,
            endColHeader = endColHeader,
            metaRows = metaRows,
            sheetRows = sheetRows
        )
    }

    @Throws(IOException::class)
    fun write(report: Report, output: OutputStream) {
        val document = PdfDocument()
        try {
            val page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create())
            try {
                Writer(page.canvas, report).render()
            } finally {
                document.finishPage(page)
            }
            document.writeTo(output)
        } finally {
            document.close()
        }
    }

    private class Writer(private val canvas: Canvas, private val report: Report) {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        private val mainTitlePaint = textPaint(16.5f, DARK_NAVY, true).apply { letterSpacing = 0.12f }
        private val bannerLblPaint = textPaint(6.8f, BANNER_LBL, true)
        private val bannerValPaint = textPaint(8.5f, Color.WHITE, true)
        private val infoLblPaint = textPaint(7.2f, MUTED, false)
        private val infoValPaint = textPaint(8.8f, INK, true)
        private val secBarPaint = textPaint(8.5f, Color.WHITE, true).apply { letterSpacing = 0.04f }
        private val thPaint = textPaint(8.3f, INK, true)
        private val thCorSinglePaint = textPaint(8.3f, STRONG_BLUE_TEXT, true)
        private val thSmallPaint = textPaint(7.5f, SUB_BAND_TEXT, true)
        private val thCorPaint = textPaint(7.5f, STRONG_BLUE_TEXT, true)
        private val subBandPaint = textPaint(7.3f, SUB_BAND_TEXT, true)
        private val cellLblPaint = textPaint(8.3f, MUTED, false)
        private val cellValPaint = textPaint(8.3f, INK, true)
        private val cellCorValPaint = textPaint(8.6f, STRONG_BLUE_TEXT, true)
        private val cellObsSinglePaint = textPaint(8.6f, INK, true)
        private val cellObsValPaint = textPaint(8.2f, INK, true)
        private val cellObsCorPaint = textPaint(8.3f, STRONG_BLUE_TEXT, true)
        private val cellSubtleLblPaint = textPaint(8.3f, INK, true)
        private val cellSubtleValPaint = textPaint(8.4f, INK, true)
        private val cellStrongLblPaint = textPaint(8.8f, STRONG_BLUE_TEXT, true)
        private val cellStrongValPaint = textPaint(9.3f, STRONG_BLUE_TEXT, true)
        private val notePaint = textPaint(7.4f, MUTED, false)
        private val remarkLblPaint = textPaint(7.6f, MUTED, false)
        private val remarkValPaint = textPaint(8.4f, INK, false)
        private val sigLblPaint = textPaint(8.0f, MUTED, false)
        private val sigNamePaint = textPaint(8.2f, INK, true)
        private val sigFootPaint = textPaint(7.4f, MUTED, false)
        private val pageFootPaint = textPaint(7.6f, MUTED, false)

        fun render() {
            val sigBoxH = if (report.signatures.isNotEmpty()) 66 else 0
            val footerH = 13
            val sigTopLimit = BOTTOM - footerH - sigBoxH - (if (sigBoxH > 0) 7 else 0)
            val availableMainH = sigTopLimit - TOP

            // Measure main content height before drawing so we can gently scale if needed
            val measured = renderOrMeasure(dryRun = true)
            var scale = 1f
            if (measured > availableMainH && measured > 0) {
                scale = availableMainH.toFloat() / measured.toFloat()
            }

            canvas.save()
            if (scale < 1f) {
                canvas.scale(scale, scale, PAGE_WIDTH / 2f, TOP.toFloat())
            }
            renderOrMeasure(dryRun = false)
            canvas.restore()

            // Signatures anchored cleanly near bottom of page (just like reference image)
            if (report.signatures.isNotEmpty()) {
                drawSignatures(BOTTOM - footerH - sigBoxH, sigBoxH)
            }

            // Page 1 of 1 footer
            val footLayout = layout(report.pageFooter, pageFootPaint, CONTENT_WIDTH, Layout.Alignment.ALIGN_OPPOSITE, maxLines = 1, ellipsize = true)
            drawLayout(footLayout, LEFT, BOTTOM - footLayout.height)
        }

        private fun renderOrMeasure(dryRun: Boolean): Int {
            var y = TOP

            if (report.sheetRows.isNotEmpty()) {
                val subTitlePaint = textPaint(8.2f, MUTED, true)
                val metaPaint = textPaint(8.1f, INK, false)
                val shHdrPaint = textPaint(8.2f, DARK_NAVY, true)
                val shLblPaint = textPaint(8.0f, 0xFF344456.toInt(), false)
                val shValPaint = textPaint(8.0f, INK, false)
                val shValBoldPaint = textPaint(8.0f, INK, true)
                val shHlPaint = textPaint(8.6f, STRONG_BLUE_TEXT, true)
                val shSpanPaint = textPaint(8.9f, STRONG_BLUE_TEXT, true)
                val shRemPaint = textPaint(7.9f, INK, false)
                val hdrFill = 0xFFE6ECF3.toInt()
                val hlFill = 0xFFDCE9F9.toInt()
                val strongBorder = 0xFF94A8BE.toInt()

                val titleLayout = layout(report.title, mainTitlePaint, CONTENT_WIDTH, Layout.Alignment.ALIGN_CENTER)
                if (!dryRun) drawLayout(titleLayout, LEFT, y)
                y += titleLayout.height + 2
                if (report.subtitle.isNotBlank()) {
                    val subL = layout(report.subtitle, subTitlePaint, CONTENT_WIDTH, Layout.Alignment.ALIGN_CENTER)
                    if (!dryRun) drawLayout(subL, LEFT, y)
                    y += subL.height + 4
                } else {
                    y += 3
                }
                if (!dryRun) drawHLine(LEFT, RIGHT, y, HEADER_RULE, 1.3f)
                y += 5

                // 5-row Metadata Grid
                val metaH = 14
                val halfW = CONTENT_WIDTH / 2
                report.metaRows.forEach { mr ->
                    if (!dryRun) {
                        fillPaint.color = ZEBRA_BG
                        canvas.drawRect(LEFT.toFloat(), y.toFloat(), RIGHT.toFloat(), (y + metaH).toFloat(), fillPaint)
                        drawCellText(mr.left, metaPaint, LEFT + 6, LEFT + halfW - 6, y, metaH, Layout.Alignment.ALIGN_NORMAL)
                        drawCellText(mr.right, metaPaint, LEFT + halfW + 6, RIGHT - 6, y, metaH, Layout.Alignment.ALIGN_NORMAL)
                        strokePaint.color = BORDER
                        strokePaint.strokeWidth = 0.6f
                        canvas.drawRect(LEFT.toFloat(), y.toFloat(), (LEFT + halfW).toFloat(), (y + metaH).toFloat(), strokePaint)
                        canvas.drawRect((LEFT + halfW).toFloat(), y.toFloat(), RIGHT.toFloat(), (y + metaH).toFloat(), strokePaint)
                    }
                    y += metaH
                }
                y += 5

                // 3-Column Table
                val descW = (CONTENT_WIDTH * 0.50f).toInt()
                val colW = (CONTENT_WIDTH - descW) / 2
                val x1 = LEFT + descW
                val x2 = x1 + colW
                val hdrH = 16
                val rowH = 14
                val hlH = 16

                if (!dryRun) {
                    fillPaint.color = hdrFill
                    canvas.drawRect(LEFT.toFloat(), y.toFloat(), RIGHT.toFloat(), (y + hdrH).toFloat(), fillPaint)
                    drawCellText("DESCRIPTION", shHdrPaint, LEFT + 6, x1 - 4, y, hdrH, Layout.Alignment.ALIGN_NORMAL)
                    drawCellText("INITIAL SURVEY", shHdrPaint, x1 + 4, x2 - 6, y, hdrH, Layout.Alignment.ALIGN_OPPOSITE)
                    drawCellText(report.endColHeader.uppercase(), shHdrPaint, x2 + 4, RIGHT - 6, y, hdrH, Layout.Alignment.ALIGN_OPPOSITE)
                    strokePaint.color = strongBorder
                    strokePaint.strokeWidth = 0.75f
                    canvas.drawRect(LEFT.toFloat(), y.toFloat(), RIGHT.toFloat(), (y + hdrH).toFloat(), strokePaint)
                    drawVLine(x1, y, y + hdrH, strongBorder, 0.7f)
                    drawVLine(x2, y, y + hdrH, strongBorder, 0.7f)
                }
                y += hdrH
                val tblTop = y

                report.sheetRows.forEachIndexed { idx, sr ->
                    val h = if (sr.highlight) hlH else rowH
                    if (!dryRun) {
                        fillPaint.color = if (sr.highlight) hlFill else if (idx % 2 == 1) ZEBRA_BG else Color.WHITE
                        canvas.drawRect(LEFT.toFloat(), y.toFloat(), RIGHT.toFloat(), (y + h).toFloat(), fillPaint)
                        drawCellText(sr.label, if (sr.highlight) shHlPaint else shLblPaint, LEFT + 6, x1 - 4, y, h, Layout.Alignment.ALIGN_NORMAL)
                        if (sr.span) {
                            drawCellText(sr.col1, shSpanPaint, x1 + 4, RIGHT - 6, y, h, Layout.Alignment.ALIGN_CENTER)
                        } else {
                            val vp = if (sr.highlight) shHlPaint else if (sr.boldVal) shValBoldPaint else shValPaint
                            drawCellText(sr.col1, vp, x1 + 4, x2 - 6, y, h, Layout.Alignment.ALIGN_OPPOSITE)
                            drawCellText(sr.col2, vp, x2 + 4, RIGHT - 6, y, h, Layout.Alignment.ALIGN_OPPOSITE)
                        }
                        if (sr.highlight) drawHLine(LEFT, RIGHT, y, strongBorder, 0.7f)
                        drawHLine(LEFT, RIGHT, y + h, if (sr.highlight) strongBorder else RULE, if (sr.highlight) 0.75f else 0.5f)
                        drawVLine(x1, y, y + h, if (sr.highlight) strongBorder else BORDER, 0.6f)
                        if (!sr.span) drawVLine(x2, y, y + h, if (sr.highlight) strongBorder else BORDER, 0.6f)
                    }
                    y += h
                }
                if (!dryRun) {
                    strokePaint.color = strongBorder
                    strokePaint.strokeWidth = 0.75f
                    canvas.drawRect(LEFT.toFloat(), tblTop.toFloat(), RIGHT.toFloat(), y.toFloat(), strokePaint)
                }
                y += 5

                val remText = "Remarks: ${report.remark.trim().ifBlank { "-" }}"
                val remL = layout(remText, shRemPaint, CONTENT_WIDTH - 14, Layout.Alignment.ALIGN_NORMAL, maxLines = 4, ellipsize = true)
                val remBoxH = max(24, remL.height + 10)
                if (!dryRun) {
                    drawBox(LEFT.toFloat(), y.toFloat(), RIGHT.toFloat(), (y + remBoxH).toFloat(), 3f, Color.WHITE, BORDER, 0.7f)
                    drawLayout(remL, LEFT + 7, y + 5)
                }
                y += remBoxH
                return y - TOP
            }

            // 1. Centered Main Title + Dark Horizontal Rule
            val titleLayout = layout(report.title, mainTitlePaint, CONTENT_WIDTH, Layout.Alignment.ALIGN_CENTER)
            if (!dryRun) drawLayout(titleLayout, LEFT, y)
            y += titleLayout.height + 6
            if (!dryRun) {
                strokePaint.color = HEADER_RULE
                strokePaint.strokeWidth = 1.4f
                canvas.drawLine(LEFT.toFloat(), y.toFloat(), RIGHT.toFloat(), y.toFloat(), strokePaint)
            }
            y += 7

            // 2. Dark Navy Banner Bar (up to 6 fields with proportional widths so Date/Port never clip)
            val bannerItems = report.banner.take(6)
            if (bannerItems.isNotEmpty()) {
                val bannerH = 35
                if (!dryRun) {
                    fillPaint.color = DARK_NAVY
                    canvas.drawRoundRect(RectF(LEFT.toFloat(), y.toFloat(), RIGHT.toFloat(), (y + bannerH).toFloat()), 5f, 5f, fillPaint)
                    val n = bannerItems.size
                    val weights = if (n == 6) floatArrayOf(1.12f, 0.78f, 0.72f, 1.24f, 1.32f, 0.82f) else FloatArray(n) { 1f }
                    val sumW = weights.sum()
                    var bx = LEFT.toFloat()
                    bannerItems.forEachIndexed { idx, item ->
                        val colW = (CONTENT_WIDTH * weights[idx]) / sumW
                        val cx = bx.toInt()
                        val cw = colW.toInt() - 6
                        val ll = layout(item.label, bannerLblPaint, max(1, cw), Layout.Alignment.ALIGN_CENTER, maxLines = 1, ellipsize = true)
                        val vl = layout(item.value.ifBlank { "-" }, bannerValPaint, max(1, cw), Layout.Alignment.ALIGN_CENTER, maxLines = 1, ellipsize = true)
                        val innerTop = y + (bannerH - (ll.height + vl.height + 2)) / 2
                        drawLayout(ll, cx + 3, innerTop)
                        drawLayout(vl, cx + 3, innerTop + ll.height + 2)
                        bx += colW
                    }
                }
                y += bannerH + 6
            }

            // 3. Info Strip (up to 6 rounded bordered white cards)
            val infoItems = report.infoStrip.take(6)
            if (infoItems.isNotEmpty()) {
                val infoH = 30
                if (!dryRun) {
                    val n = infoItems.size
                    val gap = 6
                    val boxW = (CONTENT_WIDTH - gap * (n - 1)).toFloat() / n
                    infoItems.forEachIndexed { idx, item ->
                        val x1 = LEFT + idx * (boxW + gap)
                        val x2 = x1 + boxW
                        drawBox(x1, y.toFloat(), x2, (y + infoH).toFloat(), 4f, Color.WHITE, BORDER, 0.7f)
                        val ll = layout(item.label, infoLblPaint, max(1, (boxW - 12).toInt()), Layout.Alignment.ALIGN_NORMAL, maxLines = 1, ellipsize = true)
                        val vl = layout(item.value.ifBlank { "-" }, infoValPaint, max(1, (boxW - 12).toInt()), Layout.Alignment.ALIGN_NORMAL, maxLines = 1, ellipsize = true)
                        drawLayout(ll, (x1 + 6).toInt(), y + 4)
                        drawLayout(vl, (x1 + 6).toInt(), y + 5 + ll.height)
                    }
                }
                y += infoH + 7
            }

            // 4. OBSERVED DRAFT READINGS (Full Width Table)
            y = drawObservedSection(y, dryRun)
            y += 7

            // 5. Two-Column Side-by-Side Body (CALCULATION | DEADWEIGHT & DEDUCTIBLES + SURVEY REPORT RESULTS)
            val colGap = 9
            val colW = (CONTENT_WIDTH - colGap) / 2
            val leftEndY = drawLedgerCard(
                x = LEFT,
                startY = y,
                width = colW,
                headerTitle = "CALCULATION",
                items = report.calcRows,
                showSubHeader = report.isCompare,
                dryRun = dryRun
            )

            var rightY = drawLedgerCard(
                x = LEFT + colW + colGap,
                startY = y,
                width = colW,
                headerTitle = "DEADWEIGHT & DEDUCTIBLES",
                items = report.deductRows,
                showSubHeader = report.isCompare,
                dryRun = dryRun
            )
            rightY += 7
            val rightEndY = drawLedgerCard(
                x = LEFT + colW + colGap,
                startY = rightY,
                width = colW,
                headerTitle = "SURVEY REPORT RESULTS",
                items = report.resultRows,
                showSubHeader = false,
                dryRun = dryRun
            )

            y = max(leftEndY, rightEndY) + 8

            // 6. Remarks Box (capped at 8 lines with ellipsis so single-page layout stays readable)
            val remarkText = report.remark.trim().ifBlank { "-" }
            val remLbl = layout("Remarks", remarkLblPaint, CONTENT_WIDTH - 16, Layout.Alignment.ALIGN_NORMAL, maxLines = 1, ellipsize = true)
            val remVal = layout(remarkText, remarkValPaint, CONTENT_WIDTH - 16, Layout.Alignment.ALIGN_NORMAL, maxLines = 8, ellipsize = true)
            val remBoxH = max(44, remLbl.height + remVal.height + 14)
            if (!dryRun) {
                drawBox(LEFT.toFloat(), y.toFloat(), RIGHT.toFloat(), (y + remBoxH).toFloat(), 4f, Color.WHITE, BORDER, 0.75f)
                drawLayout(remLbl, LEFT + 8, y + 6)
                drawLayout(remVal, LEFT + 8, y + 8 + remLbl.height)
            }
            y += remBoxH

            return y - TOP
        }

        private fun drawObservedSection(startY: Int, dryRun: Boolean): Int {
            var y = startY
            val barH = 19
            val grpH = if (report.isCompare) 14 else 0
            val thH = if (report.isCompare) 16 else 18
            val rowH = 18
            val noteH = if (report.observedNote.isNotBlank()) 15 else 0

            val totalH = barH + grpH + thH + report.observedRows.size * rowH + noteH
            if (dryRun) return startY + totalH

            // Blue header bar
            fillPaint.color = STEEL_BLUE
            canvas.drawRect(LEFT.toFloat(), y.toFloat(), RIGHT.toFloat(), (y + barH).toFloat(), fillPaint)
            val barTitle = layout("OBSERVED DRAFT READINGS", secBarPaint, CONTENT_WIDTH - 16, Layout.Alignment.ALIGN_NORMAL)
            drawLayout(barTitle, LEFT + 8, y + (barH - barTitle.height) / 2)
            y += barH

            val endShort = report.endColLabel
            if (!report.isCompare) {
                fillPaint.color = TH_BG
                canvas.drawRect(LEFT.toFloat(), y.toFloat(), RIGHT.toFloat(), (y + thH).toFloat(), fillPaint)

                val c0 = LEFT
                val c1 = LEFT + 107
                val c2 = c1 + 112
                val c3 = c2 + 112
                val c4 = c3 + 112
                val c5 = RIGHT
                drawCellText("Station", thPaint, c0, c1, y, thH, Layout.Alignment.ALIGN_CENTER)
                drawCellText("Port", thPaint, c1, c2, y, thH, Layout.Alignment.ALIGN_CENTER)
                drawCellText("Starboard", thPaint, c2, c3, y, thH, Layout.Alignment.ALIGN_CENTER)
                drawCellText("Mean", thPaint, c3, c4, y, thH, Layout.Alignment.ALIGN_CENTER)
                drawCellText("Correction", thCorSinglePaint, c4, c5, y, thH, Layout.Alignment.ALIGN_CENTER)
                y += thH
                drawHLine(LEFT, RIGHT, y, BORDER, 0.7f)

                report.observedRows.forEachIndexed { idx, r ->
                    if (idx % 2 == 1) {
                        fillPaint.color = ZEBRA_BG
                        canvas.drawRect(LEFT.toFloat(), y.toFloat(), RIGHT.toFloat(), (y + rowH).toFloat(), fillPaint)
                    }
                    drawCellText(r.station, cellLblPaint, c0 + 6, c1, y, rowH, Layout.Alignment.ALIGN_NORMAL)
                    drawCellText(r.initPort, cellObsSinglePaint, c1, c2, y, rowH, Layout.Alignment.ALIGN_CENTER)
                    drawCellText(r.initStbd, cellObsSinglePaint, c2, c3, y, rowH, Layout.Alignment.ALIGN_CENTER)
                    drawCellText(r.initMean, cellObsSinglePaint, c3, c4, y, rowH, Layout.Alignment.ALIGN_CENTER)
                    drawCellText(r.initCorr, cellCorValPaint, c4, c5, y, rowH, Layout.Alignment.ALIGN_CENTER)
                    y += rowH
                    drawHLine(LEFT, RIGHT, y, RULE, 0.5f)
                }

                // Vertical dividers inside observed table
                drawVLine(c1, startY + barH, y, RULE, 0.5f)
                drawVLine(c2, startY + barH, y, RULE, 0.5f)
                drawVLine(c3, startY + barH, y, RULE, 0.5f)
                drawVLine(c4, startY + barH, y, RULE, 0.5f)
            } else {
                // Compare mode: 2-row grouped header — Station | INITIAL (Port, Stbd, Mean, Correction) | END (Port, Stbd, Mean, Correction)
                val stW = 51
                val numW = (CONTENT_WIDTH - stW) / 8
                val xs = IntArray(10)
                xs[0] = LEFT
                xs[1] = LEFT + stW
                for (i in 2..8) xs[i] = xs[i - 1] + numW
                xs[9] = RIGHT

                // Group header row + Station spanning both header rows
                fillPaint.color = TH_BG
                canvas.drawRect(xs[0].toFloat(), y.toFloat(), xs[1].toFloat(), (y + grpH + thH).toFloat(), fillPaint)
                fillPaint.color = SUB_BAND_BG
                canvas.drawRect(xs[1].toFloat(), y.toFloat(), RIGHT.toFloat(), (y + grpH).toFloat(), fillPaint)
                drawCellText("Station", thPaint, xs[0], xs[1], y, grpH + thH, Layout.Alignment.ALIGN_CENTER)
                drawCellText("INITIAL", subBandPaint, xs[1], xs[5], y, grpH, Layout.Alignment.ALIGN_CENTER)
                drawCellText(endShort.uppercase(), subBandPaint, xs[5], xs[9], y, grpH, Layout.Alignment.ALIGN_CENTER)
                y += grpH
                drawHLine(xs[1], RIGHT, y, BORDER, 0.6f)

                // Sub-column header row
                fillPaint.color = TH_BG
                canvas.drawRect(xs[1].toFloat(), y.toFloat(), RIGHT.toFloat(), (y + thH).toFloat(), fillPaint)
                val subHeaders = arrayOf("Port", "Stbd", "Mean", "Correction", "Port", "Stbd", "Mean", "Correction")
                for (i in 0..7) {
                    val isCor = (i == 3 || i == 7)
                    drawCellText(subHeaders[i], if (isCor) thCorPaint else thSmallPaint, xs[i + 1], xs[i + 2], y, thH, Layout.Alignment.ALIGN_CENTER)
                }
                y += thH
                drawHLine(LEFT, RIGHT, y, BORDER, 0.7f)

                report.observedRows.forEachIndexed { idx, r ->
                    if (idx % 2 == 1) {
                        fillPaint.color = ZEBRA_BG
                        canvas.drawRect(LEFT.toFloat(), y.toFloat(), RIGHT.toFloat(), (y + rowH).toFloat(), fillPaint)
                    }
                    val vals = arrayOf(r.station, r.initPort, r.initStbd, r.initMean, r.initCorr, r.endPort, r.endStbd, r.endMean, r.endCorr)
                    drawCellText(vals[0], cellLblPaint, xs[0] + 6, xs[1], y, rowH, Layout.Alignment.ALIGN_NORMAL)
                    for (i in 1..8) {
                        val isCor = (i == 4 || i == 8)
                        val isMean = (i == 3 || i == 7)
                        val p = when {
                            isCor -> cellObsCorPaint
                            isMean -> cellValPaint
                            else -> cellObsValPaint
                        }
                        drawCellText(vals[i], p, xs[i], xs[i + 1], y, rowH, Layout.Alignment.ALIGN_CENTER)
                    }
                    y += rowH
                    drawHLine(LEFT, RIGHT, y, RULE, 0.5f)
                }

                drawVLine(xs[1], startY + barH, y, BORDER, 0.8f)
                drawVLine(xs[5], startY + barH, y, BORDER, 0.9f)
                for (i in intArrayOf(2, 3, 4, 6, 7, 8)) {
                    drawVLine(xs[i], startY + barH + grpH, y, RULE, 0.5f)
                }
            }

            if (noteH > 0) {
                val nl = layout(report.observedNote, notePaint, CONTENT_WIDTH - 12, Layout.Alignment.ALIGN_NORMAL, maxLines = 1, ellipsize = true)
                drawLayout(nl, LEFT + 6, y + (noteH - nl.height) / 2)
                y += noteH
            }

            // Outer border of observed card
            strokePaint.color = BORDER
            strokePaint.strokeWidth = 0.75f
            canvas.drawRect(LEFT.toFloat(), startY.toFloat(), RIGHT.toFloat(), y.toFloat(), strokePaint)
            return y
        }

        private fun drawLedgerCard(
            x: Int,
            startY: Int,
            width: Int,
            headerTitle: String,
            items: List<LedgerItem>,
            showSubHeader: Boolean,
            dryRun: Boolean
        ): Int {
            var y = startY
            val barH = 19
            val subHdrH = if (showSubHeader) 16 else 0
            val bandH = 15
            val rowH = 17f
            val strongRowH = 21f

            // Measure height
            var totalH = barH + subHdrH
            items.forEach { item ->
                totalH += when {
                    item.type == "band" -> bandH
                    item.tone == "strong" -> strongRowH.toInt()
                    else -> rowH.toInt()
                }
            }
            if (dryRun) return startY + totalH

            // Header bar
            fillPaint.color = STEEL_BLUE
            canvas.drawRect(x.toFloat(), y.toFloat(), (x + width).toFloat(), (y + barH).toFloat(), fillPaint)
            val titleLayout = layout(headerTitle, secBarPaint, width - 14, Layout.Alignment.ALIGN_NORMAL)
            drawLayout(titleLayout, x + 7, y + (barH - titleLayout.height) / 2)
            y += barH

            val hasTwoValCols = showSubHeader || items.any { it.col2.isNotEmpty() }
            val valColW = if (hasTwoValCols) 76 else 104
            val cVal2Left = x + width - valColW
            val cVal1Left = if (hasTwoValCols) cVal2Left - valColW else cVal2Left

            if (showSubHeader) {
                fillPaint.color = TH_BG
                canvas.drawRect(x.toFloat(), y.toFloat(), (x + width).toFloat(), (y + subHdrH).toFloat(), fillPaint)
                drawCellText("Item", thSmallPaint, x + 7, cVal1Left, y, subHdrH, Layout.Alignment.ALIGN_NORMAL)
                drawCellText("Initial", thSmallPaint, cVal1Left, cVal2Left - 4, y, subHdrH, Layout.Alignment.ALIGN_OPPOSITE)
                drawCellText(report.endColLabel, thSmallPaint, cVal2Left, x + width - 6, y, subHdrH, Layout.Alignment.ALIGN_OPPOSITE)
                y += subHdrH
                drawHLine(x, x + width, y, BORDER, 0.7f)
            }

            items.forEachIndexed { idx, item ->
                if (item.type == "band") {
                    fillPaint.color = SUB_BAND_BG
                    canvas.drawRect(x.toFloat(), y.toFloat(), (x + width).toFloat(), (y + bandH).toFloat(), fillPaint)
                    drawCellText(item.label, subBandPaint, x + 7, x + width - 7, y, bandH, Layout.Alignment.ALIGN_NORMAL)
                    y += bandH
                    drawHLine(x, x + width, y, RULE, 0.5f)
                } else {
                    val h = if (item.tone == "strong") strongRowH.toInt() else rowH.toInt()
                    val bg = when (item.tone) {
                        "strong" -> STRONG_BLUE_BG
                        "subtle" -> SUBTLE_BLUE_BG
                        else -> Color.WHITE
                    }
                    fillPaint.color = bg
                    canvas.drawRect(x.toFloat(), y.toFloat(), (x + width).toFloat(), (y + h).toFloat(), fillPaint)

                    val lp = when (item.tone) {
                        "strong" -> cellStrongLblPaint
                        "subtle" -> cellSubtleLblPaint
                        else -> cellLblPaint
                    }
                    val vp = when (item.tone) {
                        "strong" -> cellStrongValPaint
                        "subtle" -> cellSubtleValPaint
                        else -> cellValPaint
                    }

                    if (hasTwoValCols && item.col2.isNotEmpty()) {
                        drawCellText(item.label, lp, x + 7, cVal1Left - 2, y, h, Layout.Alignment.ALIGN_NORMAL)
                        drawCellText(item.col1, vp, cVal1Left, cVal2Left - 4, y, h, Layout.Alignment.ALIGN_OPPOSITE)
                        drawCellText(item.col2, vp, cVal2Left, x + width - 6, y, h, Layout.Alignment.ALIGN_OPPOSITE)
                    } else if (hasTwoValCols && item.col2.isEmpty()) {
                        // Single spanning value aligned right (e.g. Cargo Loaded in results card)
                        val splitX = x + width - 118
                        drawCellText(item.label, lp, x + 7, splitX - 2, y, h, Layout.Alignment.ALIGN_NORMAL)
                        drawCellText(item.col1, vp, splitX, x + width - 6, y, h, Layout.Alignment.ALIGN_OPPOSITE)
                    } else {
                        drawCellText(item.label, lp, x + 7, cVal1Left - 2, y, h, Layout.Alignment.ALIGN_NORMAL)
                        drawCellText(item.col1, vp, cVal1Left, x + width - 6, y, h, Layout.Alignment.ALIGN_OPPOSITE)
                    }
                    y += h
                    if (idx < items.size - 1) {
                        drawHLine(x, x + width, y, RULE, 0.5f)
                    }
                }
            }

            // Outer frame
            strokePaint.color = BORDER
            strokePaint.strokeWidth = 0.75f
            canvas.drawRect(x.toFloat(), startY.toFloat(), (x + width).toFloat(), y.toFloat(), strokePaint)
            return y
        }

        private fun drawSignatures(topY: Int, boxH: Int) {
            val sigItems = report.signatures.take(4)
            val n = sigItems.size
            if (n == 0) return
            val gap = 8
            val boxW = (CONTENT_WIDTH - gap * (n - 1)).toFloat() / n
            sigItems.forEachIndexed { idx, sig ->
                val x1 = LEFT + idx * (boxW + gap)
                val x2 = x1 + boxW
                drawBox(x1, topY.toFloat(), x2, (topY + boxH).toFloat(), 4f, Color.WHITE, BORDER, 0.75f)
                val innerW = max(1, (boxW - 14).toInt())
                val lbl = layout(sig.label.ifBlank { "Signature" }, sigLblPaint, innerW, Layout.Alignment.ALIGN_NORMAL, maxLines = 1, ellipsize = true)
                drawLayout(lbl, (x1 + 7).toInt(), topY + 6)
                if (sig.name.isNotBlank()) {
                    val nm = layout(sig.name, sigNamePaint, innerW, Layout.Alignment.ALIGN_NORMAL, maxLines = 1, ellipsize = true)
                    drawLayout(nm, (x1 + 7).toInt(), topY + 8 + lbl.height)
                }
                val lineY = (topY + boxH - 22).toFloat()
                strokePaint.color = BORDER
                strokePaint.strokeWidth = 0.75f
                canvas.drawLine(x1 + 7, lineY, x2 - 7, lineY, strokePaint)

                val halfW = max(1, innerW / 2)
                val rightW = max(1, innerW - halfW)
                val sl = layout("Signature", sigFootPaint, halfW, Layout.Alignment.ALIGN_NORMAL, maxLines = 1, ellipsize = true)
                drawLayout(sl, (x1 + 7).toInt(), (lineY + 5).toInt())
                if (sig.date.isNotBlank()) {
                    val dl = layout(sig.date, sigFootPaint, rightW, Layout.Alignment.ALIGN_OPPOSITE, maxLines = 1, ellipsize = true)
                    drawLayout(dl, (x1 + 7).toInt() + halfW, (lineY + 5).toInt())
                }
            }
        }

        private fun drawCellText(
            text: String,
            paint: TextPaint,
            left: Int,
            right: Int,
            top: Int,
            height: Int,
            align: Layout.Alignment
        ) {
            val w = max(1, right - left)
            val l = layout(text, paint, w, align, maxLines = 1, ellipsize = true)
            drawLayout(l, left, top + (height - l.height) / 2)
        }

        private fun drawBox(x1: Float, y1: Float, x2: Float, y2: Float, radius: Float, fillColor: Int, strokeColor: Int, strokeW: Float) {
            val rect = RectF(x1, y1, x2, y2)
            fillPaint.color = fillColor
            canvas.drawRoundRect(rect, radius, radius, fillPaint)
            strokePaint.color = strokeColor
            strokePaint.strokeWidth = strokeW
            canvas.drawRoundRect(rect, radius, radius, strokePaint)
        }

        private fun drawHLine(x1: Int, x2: Int, y: Int, color: Int, width: Float) {
            strokePaint.color = color
            strokePaint.strokeWidth = width
            canvas.drawLine(x1.toFloat(), y.toFloat(), x2.toFloat(), y.toFloat(), strokePaint)
        }

        private fun drawVLine(x: Int, y1: Int, y2: Int, color: Int, width: Float) {
            strokePaint.color = color
            strokePaint.strokeWidth = width
            canvas.drawLine(x.toFloat(), y1.toFloat(), x.toFloat(), y2.toFloat(), strokePaint)
        }

        private fun drawLayout(layout: StaticLayout, left: Int, top: Int) {
            canvas.save()
            canvas.translate(left.toFloat(), top.toFloat())
            layout.draw(canvas)
            canvas.restore()
        }
    }

    private fun layout(
        text: String,
        paint: TextPaint,
        width: Int,
        alignment: Layout.Alignment,
        maxLines: Int = Int.MAX_VALUE,
        ellipsize: Boolean = false
    ): StaticLayout {
        val builder = StaticLayout.Builder.obtain(text, 0, text.length, paint, max(1, width))
            .setAlignment(alignment)
            .setTextDirection(TextDirectionHeuristics.LTR)
            .setIncludePad(false)
        if (maxLines < Int.MAX_VALUE) {
            builder.setMaxLines(max(1, maxLines))
        }
        if (ellipsize) {
            builder.setEllipsize(TextUtils.TruncateAt.END)
            builder.setEllipsizedWidth(max(1, width))
        }
        return builder.build()
    }

    private fun textPaint(size: Float, color: Int, strong: Boolean): TextPaint {
        return TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = Typeface.create("sans-serif", if (strong) Typeface.BOLD else Typeface.NORMAL)
            textSize = size
            this.color = color
        }
    }
}
