package com.maritime.cargotrimming.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maritime.cargotrimming.engine.LegacyJsonCodec
import com.maritime.cargotrimming.model.HoldSpec
import com.maritime.cargotrimming.ui.theme.MaritimeAmber
import com.maritime.cargotrimming.ui.theme.MaritimeGreen
import com.maritime.cargotrimming.ui.theme.MaritimeRed
import java.util.Locale

fun fmt(v: Double?, dec: Int = 2): String =
    if (v != null && v.isFinite()) String.format(Locale.US, "%.${dec}f", v) else "—"

fun fmtComma(v: Double?, dec: Int = 1): String =
    if (v != null && v.isFinite()) String.format(Locale.US, "%,.${dec}f", v) else "—"

fun fmtSigned(v: Double?, dec: Int = 2): String =
    if (v != null && v.isFinite()) String.format(Locale.US, "%+.${dec}f", v) else "—"

fun fmtTrim(trimM: Double?): String {
    if (trimM == null || !trimM.isFinite()) return "—"
    return when {
        kotlin.math.abs(trimM) < 0.005 -> "0.00m Even"
        trimM > 0 -> "+${fmt(trimM, 2)}m Stern"
        else -> "${fmt(trimM, 2)}m Head"
    }
}

@Composable
fun MaritimeCard(
    title: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (title != null || trailing != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (title != null) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    trailing?.invoke()
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
            content()
        }
    }
}

@Composable
fun SegmentedBar(
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { (key, label) ->
            val selected = key == selectedKey
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .clickable { onSelect(key) }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun NumInputField(
    label: String,
    value: Double?,
    onValueChange: (Double?) -> Unit,
    modifier: Modifier = Modifier,
    decimals: Int = 2
) {
    fun formatNum(v: Double?): String {
        if (v == null || !v.isFinite()) return ""
        val s = String.format(Locale.US, "%.${decimals}f", v)
        return if (decimals > 0) s.trimEnd('0').trimEnd('.') else s
    }

    var text by remember { mutableStateOf(formatNum(value)) }
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(value, isFocused) {
        if (!isFocused) {
            val formatted = formatNum(value)
            if (text != formatted) text = formatted
        } else {
            val curParsed = LegacyJsonCodec.parseFlexDoubleString(text)
            val extNull = value == null || !value.isFinite()
            val curNull = curParsed == null
            val differs = when {
                extNull && curNull -> false
                extNull != curNull -> {
                    val trimmed = text.trim()
                    !(trimmed.isEmpty() || trimmed == "-" || trimmed == "." || trimmed == "-." || trimmed == "+" || trimmed == "+.")
                }
                else -> kotlin.math.abs(curParsed!! - value!!) > 1e-6
            }
            if (differs) {
                text = formatNum(value)
            }
        }
    }

    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            val sanitized = raw.replace('−', '-').replace('–', '-')
            text = sanitized
            val trimmed = sanitized.trim()
            if (trimmed.isEmpty()) {
                onValueChange(null)
            } else {
                val parsed = LegacyJsonCodec.parseFlexDoubleString(trimmed)
                if (parsed != null && parsed.isFinite()) {
                    onValueChange(parsed)
                }
            }
        },
        label = { Text(label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier.onFocusChanged { focusState ->
            isFocused = focusState.isFocused
        }
    )
}

@Composable
fun KeyValueRow(
    label: String,
    value: String,
    highlight: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal
        )
        Text(
            text = value,
            fontSize = if (highlight) 15.sp else 13.sp,
            fontWeight = if (highlight) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun AlertBanner(text: String, isError: Boolean = false) {
    val bg = if (isError) MaritimeRed.copy(alpha = 0.14f) else MaritimeAmber.copy(alpha = 0.16f)
    val fg = if (isError) MaritimeRed else MaritimeAmber
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
            .padding(10.dp)
    ) {
        Text(text = text, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun BulkCarrierProfileCanvas(
    holds: List<HoldSpec>,
    selectedIndices: Set<Int>,
    weightsByHold: Map<Int, Double>,
    trimM: Double,
    modifier: Modifier = Modifier
) {
    val hullColor = MaterialTheme.colorScheme.primary
    val textColor = MaterialTheme.colorScheme.onSurface
    val waterColor = Color(0xFF2B82C9).copy(alpha = 0.24f)
    val selectedColor = MaritimeGreen
    val normalHoldColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val maxWeight = (weightsByHold.values.maxOrNull() ?: 1.0).coerceAtLeast(1.0)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        val w = size.width
        val h = size.height
        val waterY = h * 0.68f

        // Waterline
        drawRect(color = waterColor, topLeft = Offset(0f, waterY), size = Size(w, h - waterY))
        drawLine(
            color = Color(0xFF1E88E5),
            start = Offset(0f, waterY),
            end = Offset(w, waterY),
            strokeWidth = 2f
        )

        val endPaint = android.graphics.Paint().apply {
            color = textColor.toArgb()
            textSize = 24f
            isFakeBoldText = true
            isAntiAlias = true
            textAlign = android.graphics.Paint.Align.LEFT
        }
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawText("AFT", 14f, 28f, endPaint)
            endPaint.textAlign = android.graphics.Paint.Align.RIGHT
            canvas.nativeCanvas.drawText("FWD", w - 14f, 28f, endPaint)
        }

        val tiltDeg = (-trimM * 1.4).coerceIn(-4.5, 4.5).toFloat()
        rotate(degrees = tiltDeg, pivot = Offset(w / 2f, waterY)) {
            val hullLeft = w * 0.08f
            val hullRight = w * 0.92f
            val hullTop = h * 0.34f
            val hullBottom = h * 0.80f

            // Accommodation block (Aft = Left)
            drawRect(
                color = hullColor.copy(alpha = 0.85f),
                topLeft = Offset(hullLeft + 8f, hullTop - 24f),
                size = Size(w * 0.11f, 24f)
            )

            // Hull outline (Aft on Left, Fwd Bow on Right)
            val hullPath = Path().apply {
                moveTo(hullLeft, hullTop)
                lineTo(hullRight - 14f, hullTop)
                lineTo(hullRight, hullTop + 14f)
                lineTo(hullRight - 18f, hullBottom)
                lineTo(hullLeft + 10f, hullBottom)
                close()
            }
            drawPath(path = hullPath, color = hullColor.copy(alpha = 0.16f))
            drawPath(path = hullPath, color = hullColor, style = Stroke(width = 2.5f))

            // Holds rendered Aft (CHn) on Left -> Fwd (CH1) on Right
            val n = holds.size.coerceAtLeast(2)
            val cargoLeft = hullLeft + w * 0.14f
            val cargoRight = hullRight - w * 0.10f
            val gap = 4f
            val slotW = ((cargoRight - cargoLeft) - gap * (n - 1)) / n
            val holdTop = hullTop + 6f
            val holdH = (hullBottom - hullTop) - 12f
            val lblPaint = android.graphics.Paint().apply {
                color = textColor.toArgb()
                textSize = (slotW * 0.38f).coerceIn(18f, 28f)
                isFakeBoldText = true
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
            }

            for (pos in 0 until n) {
                val holdIdx = n - 1 - pos
                val x = cargoLeft + pos * (slotW + gap)
                val isSel = selectedIndices.contains(holdIdx)
                val wt = weightsByHold[holdIdx] ?: 0.0
                val fillFrac = if (wt > 0.0) (wt / maxWeight).toFloat().coerceIn(0.12f, 1f) else 0f

                drawRect(
                    color = if (isSel) selectedColor.copy(alpha = 0.18f) else normalHoldColor,
                    topLeft = Offset(x, holdTop),
                    size = Size(slotW, holdH)
                )
                if (fillFrac > 0f) {
                    val fh = holdH * fillFrac
                    drawRect(
                        color = if (wt < 0.0) MaritimeRed else selectedColor,
                        topLeft = Offset(x + 1.5f, holdTop + holdH - fh),
                        size = Size((slotW - 3f).coerceAtLeast(2f), fh)
                    )
                }
                drawRect(
                    color = if (isSel) selectedColor else hullColor.copy(alpha = 0.6f),
                    topLeft = Offset(x, holdTop),
                    size = Size(slotW, holdH),
                    style = Stroke(width = if (isSel) 2.2f else 1f)
                )
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawText(
                        "${holdIdx + 1}",
                        x + slotW / 2f,
                        holdTop + holdH * 0.62f,
                        lblPaint
                    )
                }
            }
        }
    }
}
