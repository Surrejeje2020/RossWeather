package com.rossweather.ui.rivers

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rossweather.rivers.RiverLevel
import com.rossweather.rivers.RiverTrend
import com.rossweather.ui.common.CardShape
import com.rossweather.ui.common.YaruCard
import com.rossweather.ui.theme.AppIcons
import com.rossweather.ui.theme.UbuntuSans
import com.rossweather.ui.theme.Yaru
import kotlin.math.roundToInt

/** Colori delle soglie, come quelli delle allerte; "normale" verde. */
fun riverColor(level: RiverLevel): Color = when (level) {
    RiverLevel.NORMAL -> Color(0xFF3DAE6B)
    RiverLevel.PRE_ALERT -> Color(0xFFE0B000)
    RiverLevel.WARNING -> Color(0xFFF07800)
    RiverLevel.DANGER -> Color(0xFFD7263D)
}

private fun onRiver(level: RiverLevel): Color = if (level == RiverLevel.DANGER) Color.White else Color(0xFF1B1B1B)

private fun trendArrow(t: RiverTrend?): String = when (t) {
    RiverTrend.RISING -> "↑"
    RiverTrend.FALLING -> "↓"
    RiverTrend.STEADY -> "→"
    null -> ""
}

@Composable
fun StatusChip(level: RiverLevel?) {
    val shape = RoundedCornerShape(10.dp)
    if (level == null) {
        Text("No data", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
        return
    }
    Text(
        level.label,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = onRiver(level),
        maxLines = 1,
        modifier = Modifier.background(riverColor(level), shape).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** Scheda in Oggi: una riga per stazione, tocco per la schermata Rivers. */
@Composable
fun RiversCard(rows: List<RiverRowUi>, onOpen: () -> Unit) {
    YaruCard(Modifier.clip(CardShape).clickable(onClickLabel = "Open river levels", role = Role.Button, onClick = onOpen)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("River levels", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).semantics { heading() })
            Icon(AppIcons.Forward, null, tint = Yaru.AccentText, modifier = Modifier.size(18.dp))
        }
        rows.forEachIndexed { i, r ->
            if (i > 0) HorizontalDivider(color = Yaru.Border)
            RowLine(r)
        }
    }
}

@Composable
private fun RowLine(r: RiverRowUi) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 6.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(r.river, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(r.place, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (r.spark.isNotEmpty()) {
            Spark(r.spark, r.status ?: RiverLevel.NORMAL, Modifier.width(56.dp).height(26.dp))
            Spacer(Modifier.width(12.dp))
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("${trendArrow(r.trend)} ${r.level}".trim(), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
            StatusChip(r.status)
        }
    }
}

@Composable
private fun Spark(values: List<Float?>, level: RiverLevel, modifier: Modifier) {
    val color = if (level == RiverLevel.NORMAL) Yaru.AccentText else riverColor(level)
    val base = Yaru.Border
    Canvas(modifier) {
        drawLine(base, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
        val n = values.size
        if (n < 2) return@Canvas
        val path = Path()
        var started = false
        values.forEachIndexed { i, v ->
            if (v == null) { started = false; return@forEachIndexed }
            val x = size.width * i / (n - 1)
            val y = size.height - 2.dp.toPx() - (size.height - 4.dp.toPx()) * v
            if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun RiversScreen(state: RiversState, onBack: () -> Unit, onRefresh: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Yaru.Background)) {
        val border = Yaru.Border
        Row(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(Yaru.Surface)
                .drawBehind { drawLine(border, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(AppIcons.Back, "Back", tint = Yaru.Text, modifier = Modifier.size(22.dp)) }
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
                Text("River levels", style = MaterialTheme.typography.titleMedium)
                state.locationName?.let { Text(it, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            if (state.refreshing) {
                Box(Modifier.size(48.dp), Alignment.Center) { CircularProgressIndicator(color = Yaru.Accent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp)) }
            } else {
                IconButton(onClick = onRefresh) { Icon(AppIcons.Refresh, "Refresh", tint = Yaru.Text, modifier = Modifier.size(22.dp)) }
            }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.stations.isEmpty() && !state.loading) {
                Text("River levels are available for places in Piedmont, from Arpa Piemonte gauges.", style = MaterialTheme.typography.bodyMedium)
            }
            state.stations.forEach { StationCard(it) }
            Text(
                "Water level above the gauge zero, hourly, last 7 days. Thresholds set by Arpa Piemonte: pre-alert, warning (ordinary flood) and danger (major flood). Data are provisional and not validated.",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Text("Data: Arpa Piemonte", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StationCard(d: RiverDetailUi) {
    YaruCard {
        RowLine(d.row)
        Text(listOfNotNull(d.row.updated, d.row.trend?.label, d.margin).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
        d.chart?.let {
            Spacer(Modifier.height(10.dp))
            LevelChart(it, d.row)
        }
        if (d.thresholds.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                d.thresholds.forEach { (level, text) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).background(riverColor(level), CircleShape))
                        Spacer(Modifier.width(5.dp))
                        Text(text, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        } else {
            Text("Arpa Piemonte publishes no alert thresholds for this gauge.", style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Livello degli ultimi 7 giorni con le linee delle soglie. */
@Composable
private fun LevelChart(c: RiverChartUi, row: RiverRowUi) {
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontFamily = UbuntuSans, fontSize = 11.sp, color = Yaru.TextSecondary)
    val border = Yaru.Border
    val line = Yaru.AccentText
    val fill = Yaru.Accent
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(170.dp)
            .semantics { contentDescription = "${row.river}: level over the last 7 days, now ${row.level}" },
    ) {
        val n = c.values.size
        if (n < 2) return@Canvas
        val left = 34.dp.toPx()
        val top = 6.dp.toPx()
        val bottom = size.height - 20.dp.toPx()
        val hi = c.yTicks.last()
        fun x(i: Int) = left + (size.width - left) * i / (n - 1)
        fun y(v: Double) = (bottom - (bottom - top) * (v / hi)).toFloat()
        c.yTicks.forEach { t ->
            drawLine(border, Offset(left, y(t)), Offset(size.width, y(t)), 1f)
            val label = if (t % 1.0 == 0.0) "${t.roundToInt()} m" else "$t m"
            drawText(measurer, label, Offset(0f, y(t) - 7.dp.toPx()), labelStyle)
        }
        c.xLabels.forEach { (i, label) ->
            drawLine(border, Offset(x(i), top), Offset(x(i), bottom), 1f)
            val w = measurer.measure(label, labelStyle).size.width
            if (x(i) + w <= size.width) drawText(measurer, label, Offset(x(i) + 3.dp.toPx(), bottom + 5.dp.toPx()), labelStyle)
        }
        listOf(c.preAlert to RiverLevel.PRE_ALERT, c.warning to RiverLevel.WARNING, c.danger to RiverLevel.DANGER).forEach { (v, level) ->
            if (v != null) drawLine(riverColor(level), Offset(left, y(v)), Offset(size.width, y(v)), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
        }
        // Area sotto la linea e linea, a tratti dove mancano dati.
        var start = -1
        for (i in 0..n) {
            val present = i < n && c.values[i] != null
            if (present && start < 0) start = i
            if (!present && start >= 0) {
                val end = i - 1
                if (end > start) {
                    val p = Path().apply {
                        moveTo(x(start), y(c.values[start]!!.toDouble()))
                        for (k in start + 1..end) lineTo(x(k), y(c.values[k]!!.toDouble()))
                    }
                    val area = Path().apply {
                        addPath(p)
                        lineTo(x(end), bottom)
                        lineTo(x(start), bottom)
                        close()
                    }
                    drawPath(area, fill.copy(alpha = 0.18f))
                    drawPath(p, line, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                start = -1
            }
        }
    }
}
