package com.maritime.cargotrimming

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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

/** Writes the Draft Survey comparison as a single-page A4 portrait PDF matching the original SurveyPdf layout. */
internal object SurveyPdf {
    data class Detail(val label: String, val value: String)
    data class Row(val label: String, val initial: String, val finalValue: String, val emphasis: Boolean)
    data class Report(val title: String, val particulars: List<Detail>, val rows: List<Row>, val remark: String)

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val LEFT = 30
    private const val RIGHT = PAGE_WIDTH - LEFT
    private const val TOP = 24
    private const val BOTTOM = PAGE_HEIGHT - TOP
    private const val CONTENT_WIDTH = RIGHT - LEFT
    private const val AVAILABLE_HEIGHT = BOTTOM - TOP

    private const val DETAIL_LEFT_LABEL_END = LEFT + 82
    private const val DETAIL_LEFT_END = LEFT + 259
    private const val DETAIL_RIGHT_START = LEFT + 275
    private const val DETAIL_RIGHT_LABEL_END = DETAIL_RIGHT_START + 90
    private const val DETAIL_PADDING = 2

    private const val ITEM_END = LEFT + 315
    private const val INITIAL_END = ITEM_END + 110
    private const val SIDE_PADDING = 8
    private const val TABLE_HEADER_HEIGHT = 18

    private const val INK = 0xff102f35.toInt()
    private const val MUTED = 0xff456267.toInt()
    private const val TEAL = 0xff006a60.toInt()
    private const val PALE = 0xffeaf4ef.toInt()
    private const val STRIPE = 0xfff6f9f9.toInt()
    private const val RULE = 0xffd6e2e3.toInt()

    fun fromJson(json: String): Report {
        val obj = JSONObject(json)
        val title = obj.optString("title", "Draft Survey Report")
        val remark = obj.optString("remark", "")
        val particulars = mutableListOf<Detail>()
        val pArr = obj.optJSONArray("particulars")
        if (pArr != null) {
            for (i in 0 until pArr.length()) {
                val p = pArr.getJSONObject(i)
                particulars.add(Detail(p.optString("label"), p.optString("value", "—")))
            }
        }
        val rows = mutableListOf<Row>()
        val rArr = obj.optJSONArray("rows")
        if (rArr != null) {
            for (i in 0 until rArr.length()) {
                val r = rArr.getJSONObject(i)
                rows.add(
                    Row(
                        label = r.optString("label"),
                        initial = r.optString("initial", "—"),
                        finalValue = r.optString("finalValue", "—"),
                        emphasis = r.optBoolean("emphasis", false)
                    )
                )
            }
        }
        return Report(title, particulars, rows, remark)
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

    private data class Cell(val layout: StaticLayout, val left: Int)

    private class Writer(private val canvas: Canvas, private val report: Report) {
        private val brush = Paint(Paint.ANTI_ALIAS_FLAG)
        private val titlePaint = textPaint(17f, INK, true)
        private val detailLabelPaint = textPaint(8.5f, MUTED, true)
        private val detailValuePaint = textPaint(8.5f, INK, false)
        private val bodyPaint = textPaint(8.5f, INK, false)
        private val emphasisPaint = textPaint(8.5f, INK, true)
        private val columnPaint = textPaint(8.5f, Color.WHITE, true)
        private val signaturePaint = textPaint(9f, INK, true)

        fun render() {
            val titleLayout = layout(report.title, titlePaint, CONTENT_WIDTH, false)
            val detailRows = buildDetailRows()
            val tableRows = buildTableRows()
            val remarkText = report.remark.trim()
            val remarkHeading = layout("Remark:", emphasisPaint, CONTENT_WIDTH, false)
            val remarkBody = if (remarkText.isEmpty()) null else layout(remarkText, bodyPaint, CONTENT_WIDTH, false)

            val signatureGap = 40
            val signatureWidth = (CONTENT_WIDTH - signatureGap) / 2
            val surveyorTitle = layout("Surveyor", signaturePaint, signatureWidth, Layout.Alignment.ALIGN_CENTER)
            val shipTitle = layout("Master / Chief Officer", signaturePaint, signatureWidth, Layout.Alignment.ALIGN_CENTER)
            val signatureTitleHeight = max(surveyorTitle.height, shipTitle.height)

            var rowPadding = 2
            var remarkGap = 10
            var signatureTopGap = 14
            var signSpace = 46
            var totalHeight = measureTotal(
                titleLayout, detailRows, tableRows, remarkHeading, remarkBody,
                signatureTitleHeight, rowPadding, remarkGap, signatureTopGap, signSpace
            )

            var scale = 1f
            if (totalHeight > AVAILABLE_HEIGHT) {
                rowPadding = 1
                remarkGap = 8
                signatureTopGap = 10
                signSpace = 36
                totalHeight = measureTotal(
                    titleLayout, detailRows, tableRows, remarkHeading, remarkBody,
                    signatureTitleHeight, rowPadding, remarkGap, signatureTopGap, signSpace
                )
                if (totalHeight > AVAILABLE_HEIGHT) {
                    scale = AVAILABLE_HEIGHT.toFloat() / totalHeight.toFloat()
                }
            }

            canvas.save()
            if (scale < 1f) {
                canvas.scale(scale, scale, PAGE_WIDTH / 2f, TOP.toFloat())
            }

            var y = TOP
            brush.color = TEAL
            canvas.drawRoundRect(LEFT.toFloat(), y.toFloat(), (LEFT + 24).toFloat(), y + 2.5f, 1.25f, 1.25f, brush)
            y += 7
            drawLayout(titleLayout, LEFT, y)
            y += titleLayout.height + 8

            for (cells in detailRows) {
                val height = rowHeight(cells, DETAIL_PADDING)
                for (cell in cells) drawLayout(cell.layout, cell.left, y + DETAIL_PADDING)
                y += height
                drawRule(y)
            }

            if (tableRows.isNotEmpty()) {
                y += 8
                drawTableHeader(y)
                y += TABLE_HEADER_HEIGHT
                for (index in tableRows.indices) {
                    val row = report.rows[index]
                    val cells = tableRows[index]
                    val height = rowHeight(cells, rowPadding)
                    val fill = if (row.emphasis) PALE else if (index % 2 == 0) Color.WHITE else STRIPE
                    brush.color = fill
                    canvas.drawRect(LEFT.toFloat(), y.toFloat(), RIGHT.toFloat(), (y + height).toFloat(), brush)
                    for (cell in cells) drawLayout(cell.layout, cell.left, y + rowPadding)
                    y += height
                    drawRule(y)
                }
            }

            y += remarkGap
            drawLayout(remarkHeading, LEFT, y)
            if (remarkBody == null) {
                y += remarkHeading.height + 18
                drawRule(y)
                y += 18
                drawRule(y)
            } else {
                y += remarkHeading.height + 4
                drawLayout(remarkBody, LEFT, y)
                y += remarkBody.height
            }

            y += signatureTopGap
            drawLayout(surveyorTitle, LEFT, y)
            drawLayout(shipTitle, RIGHT - signatureWidth, y)
            val lineY = (y + signatureTitleHeight + signSpace).toFloat()
            brush.color = MUTED
            brush.strokeWidth = 0.75f
            canvas.drawLine((LEFT + 18).toFloat(), lineY, (LEFT + signatureWidth - 18).toFloat(), lineY, brush)
            canvas.drawLine((RIGHT - signatureWidth + 18).toFloat(), lineY, (RIGHT - 18).toFloat(), lineY, brush)

            canvas.restore()
        }

        private fun buildDetailRows(): List<Array<Cell>> {
            val particulars = report.particulars
            val rows = mutableListOf<Array<Cell>>()
            var index = 0
            while (index < particulars.size) {
                val first = particulars[index]
                val second = if (index + 1 < particulars.size) particulars[index + 1] else null
                val cells = mutableListOf<Cell>()
                cells.add(plainCell(first.label, detailLabelPaint, LEFT, DETAIL_LEFT_LABEL_END))
                cells.add(plainCell(first.value, detailValuePaint, DETAIL_LEFT_LABEL_END, DETAIL_LEFT_END))
                if (second != null) {
                    cells.add(plainCell(second.label, detailLabelPaint, DETAIL_RIGHT_START, DETAIL_RIGHT_LABEL_END))
                    cells.add(plainCell(second.value, detailValuePaint, DETAIL_RIGHT_LABEL_END, RIGHT))
                }
                rows.add(cells.toTypedArray())
                index += 2
            }
            return rows
        }

        private fun buildTableRows(): List<Array<Cell>> {
            return report.rows.map { row ->
                val paint = if (row.emphasis) emphasisPaint else bodyPaint
                arrayOf(
                    tableCell(row.label, paint, LEFT, ITEM_END, false),
                    tableCell(row.initial, paint, ITEM_END, INITIAL_END, true),
                    tableCell(row.finalValue, paint, INITIAL_END, RIGHT, true)
                )
            }
        }

        private fun measureTotal(
            titleLayout: StaticLayout, detailRows: List<Array<Cell>>, tableRows: List<Array<Cell>>,
            remarkHeading: StaticLayout, remarkBody: StaticLayout?, signatureTitleHeight: Int,
            rowPadding: Int, remarkGap: Int, signatureTopGap: Int, signSpace: Int
        ): Int {
            var height = 7 + titleLayout.height + 8
            for (cells in detailRows) height += rowHeight(cells, DETAIL_PADDING)
            if (tableRows.isNotEmpty()) {
                height += 8 + TABLE_HEADER_HEIGHT
                for (cells in tableRows) height += rowHeight(cells, rowPadding)
            }
            height += remarkGap + remarkHeading.height + (if (remarkBody == null) 36 else 4 + remarkBody.height)
            height += signatureTopGap + signatureTitleHeight + signSpace + 2
            return height
        }

        private fun drawTableHeader(y: Int) {
            brush.color = INK
            canvas.drawRect(LEFT.toFloat(), y.toFloat(), RIGHT.toFloat(), (y + TABLE_HEADER_HEIGHT).toFloat(), brush)
            val headings = arrayOf(
                tableCell("Item", columnPaint, LEFT, ITEM_END, false),
                tableCell("Initial", columnPaint, ITEM_END, INITIAL_END, true),
                tableCell("Final", columnPaint, INITIAL_END, RIGHT, true)
            )
            for (heading in headings) {
                drawLayout(heading.layout, heading.left, y + (TABLE_HEADER_HEIGHT - heading.layout.height) / 2)
            }
        }

        private fun drawRule(atY: Int) {
            brush.color = RULE
            brush.strokeWidth = 0.5f
            canvas.drawLine(LEFT.toFloat(), atY.toFloat(), RIGHT.toFloat(), atY.toFloat(), brush)
        }

        private fun drawLayout(layout: StaticLayout, left: Int, top: Int) {
            canvas.save()
            canvas.translate(left.toFloat(), top.toFloat())
            layout.draw(canvas)
            canvas.restore()
        }
    }

    private fun plainCell(content: String, paint: TextPaint, left: Int, right: Int): Cell {
        return Cell(layout(content, paint, right - left - 4, false), left)
    }

    private fun tableCell(content: String, paint: TextPaint, left: Int, right: Int, alignRight: Boolean): Cell {
        return Cell(layout(content, paint, right - left - 2 * SIDE_PADDING, alignRight), left + SIDE_PADDING)
    }

    private fun rowHeight(cells: Array<Cell>, padding: Int): Int {
        var height = 0
        for (cell in cells) height = max(height, cell.layout.height)
        return height + 2 * padding
    }

    private fun layout(text: String, paint: TextPaint, width: Int, alignRight: Boolean): StaticLayout {
        return layout(text, paint, width, if (alignRight) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL)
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
