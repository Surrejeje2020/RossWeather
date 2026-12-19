package com.rossweather.ui.models

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rossweather.ui.theme.UbuntuSans
import com.rossweather.ui.theme.Yaru
import com.rossweather.weather.WeatherModel
import kotlin.math.roundToInt

/**
 * Grafico con fascia min-max tra modelli e linea della mediana, come nel mockup.
 * Tocco o trascinamento selezionano un istante (linea tratteggiata e linee dei singoli modelli).
 */
@Composable
fun BandChart(
    chart: ChartUi,
    selectedIndex: Int?,
    highlighted: WeatherModel?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val n = chart.points.size
    val labelStyle = TextStyle(fontFamily = UbuntuSans, fontSize = 11.sp, color = Yaru.TextSecondary)
    val axisWidth = 30.dp
    val border = Yaru.Border
    val accent = Yaru.Accent
    val accentText = Yaru.AccentText
    val textColor = Yaru.Text
    val textSecondary = Yaru.TextSecondary
    fun indexAt(x: Float, width: Float, left: Float): Int =
        (((x - left) / (width - left)) * (n - 1)).roundToInt().coerceIn(0, n - 1)

    Canvas(
        modifier
            .fillMaxWidth()
            .height(180.dp)
            .semantics { contentDescription = "${chart.title}: chart with the median and the band between models" }
            .pointerInput(chart) {
                val left = axisWidth.toPx()
                detectTapGestures { pos ->
                    val i = indexAt(pos.x, size.width.toFloat(), left)
                    onSelect(if (i == selectedIndex) null else i)
                }
            }
            .pointerInput(chart) {
                val left = axisWidth.toPx()
                detectHorizontalDragGestures { change, _ -> onSelect(indexAt(change.position.x, size.width.toFloat(), left)) }
            },
    ) {
        if (n < 2) return@Canvas
        val left = axisWidth.toPx()
        val top = 6.dp.toPx()
        val bottom = size.height - 20.dp.toPx()
        val lo = chart.yTicks.first()
        val hi = chart.yTicks.last()
        fun x(i: Int) = left + (size.width - left) * i / (n - 1)
        fun y(v: Double) = (bottom - (bottom - top) * ((v - lo) / (hi - lo))).toFloat()

        // Griglia e asse y.
        chart.yTicks.forEach { t ->
            drawLine(border, Offset(left, y(t)), Offset(size.width, y(t)), 1f)
            val txt = if (t % 1.0 == 0.0) t.roundToInt().toString() else t.toString().replace('.', ',')
            drawLabel(measurer, txt + if (chart.unit == "°") "°" else "", labelStyle, Offset(0f, y(t) - 7.dp.toPx()))
        }
        // Asse x.
        chart.xLabels.forEach { (i, label) ->
            val w = measurer.measure(label, labelStyle).size.width
            val px = (x(i) - if (i == 0) 0f else w / 2f).coerceIn(left, size.width - w)
            drawLabel(measurer, label, labelStyle, Offset(px, bottom + 5.dp.toPx()))
        }

        // Fascia min-max, a tratti dove ci sono almeno due modelli.
        segments(chart.points.map { it.min != null }).forEach { (a, b) ->
            val band = Path().apply {
                moveTo(x(a), y(chart.points[a].max!!))
                for (i in a + 1..b) lineTo(x(i), y(chart.points[i].max!!))
                for (i in b downTo a) lineTo(x(i), y(chart.points[i].min!!))
                close()
            }
            drawPath(band, accent.copy(alpha = 0.28f))
        }

        // Linee dei singoli modelli: con un istante selezionato (tenui) o con un modello evidenziato.
        chart.models.forEach { m ->
            val isHighlighted = m == highlighted
            if (selectedIndex == null && !isHighlighted) return@forEach
            val color = if (isHighlighted) textColor else textSecondary.copy(alpha = 0.45f)
            drawSeries(chart.points.map { it.values[m] }, ::x, ::y, color, if (isHighlighted) 2.dp.toPx() else 1.dp.toPx())
        }

        // Mediana.
        drawSeries(chart.points.map { it.median }, ::x, ::y, accentText, 2.5.dp.toPx())

        // Istante selezionato.
        selectedIndex?.takeIf { it in 0 until n }?.let { i ->
            drawLine(
                textSecondary, Offset(x(i), top), Offset(x(i), bottom), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
            )
            chart.points[i].median?.let { drawCircle(accentText, 4.dp.toPx(), Offset(x(i), y(it))) }
        }
    }
}

private fun DrawScope.drawLabel(measurer: TextMeasurer, text: String, style: TextStyle, at: Offset) {
    drawText(measurer, text, at, style)
}

private fun DrawScope.drawSeries(
    values: List<Double?>,
    x: (Int) -> Float,
    y: (Double) -> Float,
    color: androidx.compose.ui.graphics.Color,
    width: Float,
) {
    segments(values.map { it != null }).forEach { (a, b) ->
        val path = Path().apply {
            moveTo(x(a), y(values[a]!!))
            for (i in a + 1..b) lineTo(x(i), y(values[i]!!))
        }
        drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Tratti consecutivi di valori presenti: [(inizio, fine)], ciascuno di almeno due punti. */
private fun segments(present: List<Boolean>): List<Pair<Int, Int>> {
    val out = mutableListOf<Pair<Int, Int>>()
    var start = -1
    for (i in present.indices) {
        if (present[i] && start < 0) start = i
        if ((!present[i] || i == present.lastIndex) && start >= 0) {
            val end = if (present[i]) i else i - 1
            if (end > start) out += start to end
            start = -1
        }
    }
    return out
}
