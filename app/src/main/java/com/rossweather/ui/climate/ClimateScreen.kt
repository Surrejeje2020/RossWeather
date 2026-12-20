package com.rossweather.ui.climate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rossweather.ui.common.CardShape
import com.rossweather.ui.common.YaruCard
import com.rossweather.ui.theme.AppIcons
import com.rossweather.ui.theme.UbuntuSans
import com.rossweather.ui.theme.Yaru
import kotlin.math.roundToInt

@Composable
fun ClimateScreen(state: ClimateState, onBack: () -> Unit) {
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
                Text("Climate", style = MaterialTheme.typography.titleMedium)
                state.locationName?.let { Text(it, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
        val ui = state.ui
        when {
            ui != null -> Content(ui)
            state.downloading || state.loading -> Column(
                Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                CircularProgressIndicator(color = Yaru.Accent)
                if (state.downloading) Text("Downloading weather history since 1991…", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            }
            else -> Text(
                "Weather history is not available yet. It is downloaded the first time with a connection.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(24.dp),
            )
        }
    }
}

@Composable
private fun Content(ui: ClimateUi) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        YaruCard {
            Text(ui.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Text("Daily highs against the 1991–2020 normal", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            MonthChart(ui)
            Spacer(Modifier.height(8.dp))
            Legend()
        }
        if (ui.summary != null || ui.rain != null || ui.rank != null) {
            YaruCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ui.summary?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
                    ui.rank?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    ui.rain?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Yaru.TextSecondary) }
                }
            }
        }
        if (ui.years.isNotEmpty()) YearsCard(ui)
        Text(ui.note, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 4.dp))
        Text(
            "Climate data: Copernicus Climate Change Service (ERA5) via Open-Meteo (CC BY 4.0)",
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun Legend() {
    val accent = Yaru.Accent
    val accentText = Yaru.AccentText
    val secondary = Yaru.TextSecondary
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        LegendItem("This year") { drawLine(accentText, Offset(0f, center.y), Offset(size.width, center.y), 2.5.dp.toPx(), StrokeCap.Round) }
        LegendItem("Forecast") {
            drawLine(accentText, Offset(0f, center.y), Offset(size.width, center.y), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f)))
        }
        LegendItem("Normal") {
            drawLine(secondary, Offset(0f, center.y), Offset(size.width, center.y), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 4f)))
        }
        LegendItem("Usual range") { drawRect(accent.copy(alpha = 0.22f)) }
    }
}

@Composable
private fun LegendItem(label: String, swatch: DrawScope.() -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.width(16.dp).height(10.dp), onDraw = swatch)
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

/** Fascia 10°-90° percentile, normale tratteggiata, massime osservate (linea piena) e previste (tratteggio). */
@Composable
private fun MonthChart(ui: ClimateUi) {
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontFamily = UbuntuSans, fontSize = 11.sp, color = Yaru.TextSecondary)
    val border = Yaru.Border
    val accent = Yaru.Accent
    val accentText = Yaru.AccentText
    val secondary = Yaru.TextSecondary
    val axisWidth = 30.dp
    val days = ui.days
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(190.dp)
            .semantics { contentDescription = listOfNotNull("${ui.title}: daily highs against the normal", ui.summary).joinToString(". ") },
    ) {
        val n = days.size
        if (n < 2 || ui.yTicks.size < 2) return@Canvas
        val left = axisWidth.toPx()
        val top = 6.dp.toPx()
        val bottom = size.height - 20.dp.toPx()
        val lo = ui.yTicks.first()
        val hi = ui.yTicks.last()
        fun x(i: Int) = left + (size.width - left) * i / (n - 1)
        fun y(v: Double) = (bottom - (bottom - top) * ((v - lo) / (hi - lo))).toFloat()

        ui.yTicks.forEach { t ->
            drawLine(border, Offset(left, y(t)), Offset(size.width, y(t)), 1f)
            drawText(measurer, "${t.roundToInt()}°", Offset(0f, y(t) - 7.dp.toPx()), labelStyle)
        }
        listOf(1, 8, 15, 22, n).distinct().forEach { d ->
            val label = d.toString()
            val w = measurer.measure(label, labelStyle).size.width
            val px = (x(d - 1) - w / 2f).coerceIn(left, size.width - w)
            drawText(measurer, label, Offset(px, bottom + 5.dp.toPx()), labelStyle)
        }

        runs(days.map { it.p10 != null && it.p90 != null }).forEach { (a, b) ->
            val band = Path().apply {
                moveTo(x(a), y(days[a].p90!!))
                for (i in a + 1..b) lineTo(x(i), y(days[i].p90!!))
                for (i in b downTo a) lineTo(x(i), y(days[i].p10!!))
                close()
            }
            drawPath(band, accent.copy(alpha = 0.22f))
        }
        series(days.map { it.normal }, ::x, ::y, secondary, 1.5.dp.toPx(), PathEffect.dashPathEffect(floatArrayOf(4f, 6f)))
        // La previsione parte dall'ultimo giorno osservato, così le due linee si toccano.
        val lastObserved = days.indexOfLast { it.observed != null }
        val forecast = days.mapIndexed { i, d -> d.forecast ?: if (i == lastObserved && days.getOrNull(i + 1)?.forecast != null) d.observed else null }
        series(forecast, ::x, ::y, accentText, 2.dp.toPx(), PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
        series(days.map { it.observed }, ::x, ::y, accentText, 2.5.dp.toPx(), null)
        if (lastObserved >= 0 && (lastObserved == 0 || days[lastObserved - 1].observed == null)) {
            drawCircle(accentText, 3.dp.toPx(), Offset(x(lastObserved), y(days[lastObserved].observed!!)))
        }
    }
}

private fun DrawScope.series(values: List<Double?>, x: (Int) -> Float, y: (Double) -> Float, color: Color, width: Float, effect: PathEffect?) {
    runs(values.map { it != null }).forEach { (a, b) ->
        val path = Path().apply {
            moveTo(x(a), y(values[a]!!))
            for (i in a + 1..b) lineTo(x(i), y(values[i]!!))
        }
        drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = effect))
    }
}

/** Tratti consecutivi di valori presenti, di almeno due punti. */
private fun runs(present: List<Boolean>): List<Pair<Int, Int>> {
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

@Composable
private fun YearsCard(ui: ClimateUi) {
    YaruCard {
        Text(ui.tableTitle.orEmpty(), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
            Text("Year", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            Text("Avg high", style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End, modifier = Modifier.width(72.dp))
            Text("Rain", style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End, modifier = Modifier.width(84.dp))
        }
        ui.years.forEachIndexed { i, r ->
            if (i > 0) HorizontalDivider(color = Yaru.Border)
            val style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (r.current) FontWeight.Bold else FontWeight.Normal)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 38.dp).semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(r.year, style = style, color = if (r.current) Yaru.AccentText else Yaru.Text, modifier = Modifier.weight(1f))
                Text(r.meanMax, style = style, textAlign = TextAlign.End, modifier = Modifier.width(72.dp))
                Text(r.rain, style = style, color = Yaru.TextSecondary, textAlign = TextAlign.End, modifier = Modifier.width(84.dp))
            }
        }
    }
}

/** Scheda in Oggi che porta alla schermata Climate. */
@Composable
fun ClimateLinkCard(text: String, onOpen: () -> Unit) {
    YaruCard(Modifier.clip(CardShape).clickable(onClickLabel = "Open climate", role = Role.Button, onClick = onOpen)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Climate", style = MaterialTheme.typography.titleMedium)
                Text(text, style = MaterialTheme.typography.bodySmall)
            }
            Icon(AppIcons.Forward, null, tint = Yaru.AccentText, modifier = Modifier.size(18.dp))
        }
    }
}

/** Scheda in Oggi quando lo storico non c'è: attesa durante il download, altrimenti tocco per riprovare. */
@Composable
fun ClimateMissingCard(downloading: Boolean, onRetry: () -> Unit) {
    val modifier = if (downloading) Modifier else Modifier.clip(CardShape).clickable(onClickLabel = "Download weather history", role = Role.Button, onClick = onRetry)
    YaruCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Climate", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (downloading) "Downloading weather history since 1991…" else "Weather history not downloaded yet. Tap to try again.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (downloading) {
                CircularProgressIndicator(color = Yaru.Accent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            } else {
                Icon(AppIcons.Refresh, null, tint = Yaru.AccentText, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** Scheda del dettaglio giorno: normale, scarto e record. */
@Composable
fun ClimateDayCard(c: DayClimateUi) {
    YaruCard {
        Text("Climate", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(4.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(c.normal, style = MaterialTheme.typography.bodyMedium)
            c.anomaly?.let { Text("Forecast high: $it", style = MaterialTheme.typography.bodyMedium) }
            c.records?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

