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
        val endPort: String,
        val endStbd: String,
        val endMean: String
    )
    data class LedgerItem(
        val type: String, // "band" | "row"
        val label: String,
        val col1: String,
        val col2: String,
        val tone: String  // "none" | "subtle" | "strong"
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
        val pageFooter: String
    )

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val LEFT = 24
    private const val RIGHT = PAGE_WIDTH - LEFT
    private const val TOP = 22
    private const val BOTTOM = PAGE_HEIGHT - 24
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

    fun fromJson(json: String): Report {
        val obj = JSONObject(json)
        val title = obj.optString("title", "DRAFT SURVEY REPORT")
        val isCompare = obj.optBoolean("isCompare", obj.optString("mode", "compare") == "compare")
        val endColLabel = obj.optString("endColLabel", "Final")
        val observedNote = obj.optString("observedNote", "")
        val remark = obj.optString("remark", "")
        val pageFooter = obj.optString("pageFooter", "Page 1 of 1")

        val banner = mutableListOf<BannerItem>()
        obj.optJSONArray("banner")?.let { arr ->
            for (i in 0 until arr.length()) {
                val it = arr.getJSONObject(i)
                banner.add(BannerItem(it.optString("label"), it.optString("value", "-")))
            }
        }

        val infoStrip = mutableListOf<InfoItem>()
        obj.optJSONArray("infoStrip")?.let { arr ->
            for (i in 0 until arr.length()) {
                val it = arr.getJSONObject(i)
                infoStrip.add(InfoItem(it.optString("label"), it.optString("value", "-")))
            }
        }

        val observedRows = mutableListOf<ObservedRow>()
        obj.optJSONArray("observedRows")?.let { arr ->
            for (i in 0 until arr.length()) {
                val it = arr.getJSONObject(i)
                observedRows.add(
                    ObservedRow(
                        station = it.optString("station"),
                        initPort = it.optString("initPort", "-"),
                        initStbd = it.optString("initStbd", "-"),
                        initMean = it.optString("initMean", "-"),
                        endPort = it.optString("endPort", "-"),
                        endStbd = it.optString("endStbd", "-"),
                        endMean = it.optString("endMean", "-")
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
                            type = it.optString("type", "row"),
                            label = it.optString("label"),
                            col1 = it.optString("col1", ""),
                            col2 = it.optString("col2", ""),
                            tone = it.optString("tone", "none")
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
                        label = it.optString("label"),
                        name = it.optString("name", ""),
                        date = it.optString("date", "")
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
            pageFooter = pageFooter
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

        private val mainTitlePaint = textPaint(15f, DARK_NAVY, true).apply { letterSpacing = 0.12f }
        private val bannerLblPaint = textPaint(6.2f, BANNER_LBL, true)
        private val bannerValPaint = textPaint(7.8f, Color.WHITE, true)
        private val infoLblPaint = textPaint(6.6f, MUTED, false)
        private val infoValPaint = textPaint(8.0f, INK, true)
        private val secBarPaint = textPaint(7.6f, Color.WHITE, true).apply { letterSpacing = 0.04f }
        private val thPaint = textPaint(7.2f, INK, true)
        private val thSmallPaint = textPaint(6.8f, SUB_BAND_TEXT, true)
        private val subBandPaint = textPaint(6.5f, SUB_BAND_TEXT, true)
        private val cellLblPaint = textPaint(7.5f, MUTED, false)
        private val cellValPaint = textPaint(7.5f, INK, true)
        private val cellSubtleLblPaint = textPaint(7.5f, INK, true)
        private val cellSubtleValPaint = textPaint(7.6f, INK, true)
        private val cellStrongLblPaint = textPaint(8.0f, STRONG_BLUE_TEXT, true)
        private val cellStrongValPaint = textPaint(8.6f, STRONG_BLUE_TEXT, true)
        private val notePaint = textPaint(6.8f, MUTED, false)
        private val remarkLblPaint = textPaint(7.0f, MUTED, false)
        private val remarkValPaint = textPaint(7.8f, INK, false)
        private val sigLblPaint = textPaint(7.4f, MUTED, false)
        private val sigNamePaint = textPaint(7.4f, INK, true)
        private val sigFootPaint = textPaint(6.8f, MUTED, false)
        private val pageFootPaint = textPaint(7.0f, MUTED, false)

        fun render() {
            val sigBoxH = if (report.signatures.isNotEmpty()) 72 else 0
            val footerH = 14
            val sigTopLimit = BOTTOM - footerH - sigBoxH - (if (sigBoxH > 0) 8 else 0)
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
            val footLayout = layout(report.pageFooter, pageFootPaint, CONTENT_WIDTH, Layout.Alignment.ALIGN_OPPOSITE)
            drawLayout(footLayout, LEFT, BOTTOM - footLayout.height)
        }

        private fun renderOrMeasure(dryRun: Boolean): Int {
            var y = TOP

            // 1. Centered Main Title + Dark Horizontal Rule
            val titleLayout = layout(report.title, mainTitlePaint, CONTENT_WIDTH, Layout.Alignment.ALIGN_CENTER)
            if (!dryRun) drawLayout(titleLayout, LEFT, y)
            y += titleLayout.height + 10
            if (!dryRun) {
                strokePaint.color = HEADER_RULE
                strokePaint.strokeWidth = 1.4f
                canvas.drawLine(LEFT.toFloat(), y.toFloat(), RIGHT.toFloat(), y.toFloat(), strokePaint)
            }
            y += 10

            // 2. Dark Navy Banner Bar (6 fields)
            val bannerH = 34
            if (!dryRun && report.banner.isNotEmpty()) {
                fillPaint.color = DARK_NAVY
                canvas.drawRoundRect(RectF(LEFT.toFloat(), y.toFloat(), RIGHT.toFloat(), (y + bannerH).toFloat()), 5f, 5f, fillPaint)
                val n = report.banner.size
                val colW = CONTENT_WIDTH.toFloat() / n
                report.banner.forEachIndexed { idx, item ->
                    val cx = (LEFT + idx * colW).toInt()
                    val cw = colW.toInt() - 6
                    val ll = layout(item.label, bannerLblPaint, max(1, cw), Layout.Alignment.ALIGN_CENTER)
                    val vl = layout(item.value.ifBlank { "-" }, bannerValPaint, max(1, cw), Layout.Alignment.ALIGN_CENTER)
                    val innerTop = y + (bannerH - (ll.height + vl.height + 2)) / 2
                    drawLayout(ll, cx + 3, innerTop)
                    drawLayout(vl, cx + 3, innerTop + ll.height + 2)
                }
            }
            y += bannerH + 8

            // 3. Info Strip (3-4 rounded bordered white cards)
            val infoH = 29
            if (!dryRun && report.infoStrip.isNotEmpty()) {
                val n = report.infoStrip.size
                val gap = 6
                val boxW = (CONTENT_WIDTH - gap * (n - 1)).toFloat() / n
                report.infoStrip.forEachIndexed { idx, item ->
                    val x1 = LEFT + idx * (boxW + gap)
                    val x2 = x1 + boxW
                    drawBox(x1, y.toFloat(), x2, (y + infoH).toFloat(), 4f, Color.WHITE, BORDER, 0.7f)
                    val ll = layout(item.label, infoLblPaint, max(1, (boxW - 12).toInt()), Layout.Alignment.ALIGN_NORMAL)
                    val vl = layout(item.value.ifBlank { "-" }, infoValPaint, max(1, (boxW - 12).toInt()), Layout.Alignment.ALIGN_NORMAL)
                    drawLayout(ll, (x1 + 6).toInt(), y + 4)
                    drawLayout(vl, (x1 + 6).toInt(), y + 5 + ll.height)
                }
            }
            y += infoH + 9

            // 4. OBSERVED DRAFT READINGS (Full Width Table)
            y = drawObservedSection(y, dryRun)
            y += 9

            // 5. Two-Column Side-by-Side Body (CALCULATION | DEADWEIGHT & DEDUCTIBLES + SURVEY REPORT RESULTS)
            val colGap = 10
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
            rightY += 8
            val rightEndY = drawLedgerCard(
                x = LEFT + colW + colGap,
                startY = rightY,
                width = colW,
                headerTitle = "SURVEY REPORT RESULTS",
                items = report.resultRows,
                showSubHeader = false,
                dryRun = dryRun
            )

            y = max(leftEndY, rightEndY) + 10

            // 6. Remarks Box
            val remarkText = report.remark.trim().ifBlank { "-" }
            val remLbl = layout("Remarks", remarkLblPaint, CONTENT_WIDTH - 16, Layout.Alignment.ALIGN_NORMAL)
            val remVal = layout(remarkText, remarkValPaint, CONTENT_WIDTH - 16, Layout.Alignment.ALIGN_NORMAL)
            val remBoxH = max(50, remLbl.height + remVal.height + 16)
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
            val thH = 17
            val rowH = 16
            val noteH = if (report.observedNote.isNotBlank()) 15 else 0

            val totalH = barH + thH + report.observedRows.size * rowH + noteH
            if (dryRun) return startY + totalH

            // Blue header bar
            fillPaint.color = STEEL_BLUE
            canvas.drawRect(LEFT.toFloat(), y.toFloat(), RIGHT.toFloat(), (y + barH).toFloat(), fillPaint)
            val barTitle = layout("OBSERVED DRAFT READINGS", secBarPaint, CONTENT_WIDTH - 16, Layout.Alignment.ALIGN_NORMAL)
            drawLayout(barTitle, LEFT + 8, y + (barH - barTitle.height) / 2)
            y += barH

            // Table Column Header
            fillPaint.color = TH_BG
            canvas.drawRect(LEFT.toFloat(), y.toFloat(), RIGHT.toFloat(), (y + thH).toFloat(), fillPaint)

            val endShort = report.endColLabel
            if (!report.isCompare) {
                val c0 = LEFT
                val c1 = LEFT + 145
                val c2 = c1 + 134
                val c3 = c2 + 134
                val c4 = RIGHT
                drawCellText("Station", thPaint, c0, c1, y, thH, Layout.Alignment.ALIGN_CENTER)
                drawCellText("Port", thPaint, c1, c2, y, thH, Layout.Alignment.ALIGN_CENTER)
                drawCellText("Starboard", thPaint, c2, c3, y, thH, Layout.Alignment.ALIGN_CENTER)
                drawCellText("Mean", thPaint, c3, c4, y, thH, Layout.Alignment.ALIGN_CENTER)
                y += thH
                drawHLine(LEFT, RIGHT, y, BORDER, 0.7f)

                report.observedRows.forEachIndexed { idx, r ->
                    if (idx % 2 == 1) {
                        fillPaint.color = ZEBRA_BG
                        canvas.drawRect(LEFT.toFloat(), y.toFloat(), RIGHT.toFloat(), (y + rowH).toFloat(), fillPaint)
                    }
                    drawCellText(r.station, cellLblPaint, c0 + 6, c1, y, rowH, Layout.Alignment.ALIGN_NORMAL)
                    drawCellText(r.initPort, cellValPaint, c1, c2, y, rowH, Layout.Alignment.ALIGN_CENTER)
                    drawCellText(r.initStbd, cellValPaint, c2, c3, y, rowH, Layout.Alignment.ALIGN_CENTER)
                    drawCellText(r.initMean, cellValPaint, c3, c4, y, rowH, Layout.Alignment.ALIGN_CENTER)
                    y += rowH
                    drawHLine(LEFT, RIGHT, y, RULE, 0.5f)
                }

                // Vertical dividers inside observed table
                drawVLine(c1, startY + barH, y, RULE, 0.5f)
                drawVLine(c2, startY + barH, y, RULE, 0.5f)
                drawVLine(c3, startY + barH, y, RULE, 0.5f)
            } else {
                // Compare mode: Station | Init Port | Init Stbd | Init Mean | End Port | End Stbd | End Mean
                val stW = 55
                val numW = (CONTENT_WIDTH - stW) / 6
                val xs = IntArray(8)
                xs[0] = LEFT
                xs[1] = LEFT + stW
                for (i in 2..6) xs[i] = xs[i - 1] + numW
                xs[7] = RIGHT

                val headers = arrayOf(
                    "Station",
                    "Init Port", "Init Stbd", "Init Mean",
                    "$endShort Port", "$endShort Stbd", "$endShort Mean"
                )
                for (i in 0..6) {
                    drawCellText(headers[i], if (i == 0) thPaint else thSmallPaint, xs[i], xs[i + 1], y, thH, Layout.Alignment.ALIGN_CENTER)
                }
                y += thH
                drawHLine(LEFT, RIGHT, y, BORDER, 0.7f)

                report.observedRows.forEachIndexed { idx, r ->
                    if (idx % 2 == 1) {
                        fillPaint.color = ZEBRA_BG
                        canvas.drawRect(LEFT.toFloat(), y.toFloat(), RIGHT.toFloat(), (y + rowH).toFloat(), fillPaint)
                    }
                    val vals = arrayOf(r.station, r.initPort, r.initStbd, r.initMean, r.endPort, r.endStbd, r.endMean)
                    drawCellText(vals[0], cellLblPaint, xs[0] + 6, xs[1], y, rowH, Layout.Alignment.ALIGN_NORMAL)
                    for (i in 1..6) {
                        val isMean = (i == 3 || i == 6)
                        drawCellText(vals[i], if (isMean) cellSubtleValPaint else cellValPaint, xs[i], xs[i + 1], y, rowH, Layout.Alignment.ALIGN_CENTER)
                    }
                    y += rowH
                    drawHLine(LEFT, RIGHT, y, RULE, 0.5f)
                }

                for (i in 1..6) {
                    val isGroupSplit = (i == 4)
                    drawVLine(xs[i], startY + barH, y, if (isGroupSplit) BORDER else RULE, if (isGroupSplit) 0.9f else 0.5f)
                }
            }

            if (noteH > 0) {
                val nl = layout(report.observedNote, notePaint, CONTENT_WIDTH - 12, Layout.Alignment.ALIGN_NORMAL)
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
            val subHdrH = if (showSubHeader) 15 else 0
            val bandH = 14
            val rowH = 16.5f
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
            val valColW = if (hasTwoValCols) 68 else 96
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
                        val splitX = x + width - 115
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
            val n = report.signatures.size
            if (n == 0) return
            val gap = 8
            val boxW = (CONTENT_WIDTH - gap * (n - 1)).toFloat() / n
            report.signatures.forEachIndexed { idx, sig ->
                val x1 = LEFT + idx * (boxW + gap)
                val x2 = x1 + boxW
                drawBox(x1, topY.toFloat(), x2, (topY + boxH).toFloat(), 4f, Color.WHITE, BORDER, 0.75f)
                val lbl = layout(sig.label.ifBlank { "Signature" }, sigLblPaint, max(1, (boxW - 14).toInt()), Layout.Alignment.ALIGN_NORMAL)
                drawLayout(lbl, (x1 + 7).toInt(), topY + 6)
                if (sig.name.isNotBlank()) {
                    val nm = layout(sig.name, sigNamePaint, max(1, (boxW - 14).toInt()), Layout.Alignment.ALIGN_NORMAL)
                    drawLayout(nm, (x1 + 7).toInt(), topY + 8 + lbl.height)
                }
                val lineY = (topY + boxH - 22).toFloat()
                strokePaint.color = BORDER
                strokePaint.strokeWidth = 0.75f
                canvas.drawLine(x1 + 7, lineY, x2 - 7, lineY, strokePaint)

                val halfW = max(1, ((boxW - 14) / 2).toInt())
                val sl = layout("Signature", sigFootPaint, halfW, Layout.Alignment.ALIGN_NORMAL)
                drawLayout(sl, (x1 + 7).toInt(), (lineY + 5).toInt())
                if (sig.date.isNotBlank()) {
                    val dl = layout(sig.date, sigFootPaint, max(1, (boxW - 14).toInt()), Layout.Alignment.ALIGN_OPPOSITE)
                    drawLayout(dl, (x1 + 7).toInt(), (lineY + 5).toInt())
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
            val l = layout(text, paint, w, align)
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

    private fun layout(text: String, paint: TextPaint, width: Int, alignment: Layout.Alignment): StaticLayout {
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, max(1, width))
            .setAlignment(alignment)
            .setTextDirection(TextDirectionHeuristics.LTR)
            .setIncludePad(false)
            .build()
    }

    private fun textPaint(size: Float, color: Int, strong: Boolean): TextPaint {
        return TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = Typeface.create("sans-serif", if (strong) Typeface.BOLD else Typeface.NORMAL)
            textSize = size
            this.color = color
        }
    }
}
