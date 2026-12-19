package com.rossweather.ui.models

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rossweather.ui.common.CardShape
import com.rossweather.ui.common.YaruCard
import com.rossweather.ui.common.AppLocale
import com.rossweather.ui.theme.Yaru
import com.rossweather.weather.WeatherModel
import kotlin.math.roundToInt

@Composable
fun ModelsScreen(
    state: ModelsState,
    onVariable: (Variable) -> Unit,
    onHorizon: (Horizon) -> Unit,
    onSelect: (Int?) -> Unit,
    onHighlight: (WeatherModel) -> Unit,
) {
    val border = Yaru.Border
    Column(Modifier.fillMaxSize().background(Yaru.Background)) {
        Column(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(Yaru.Surface)
                .drawBehind { drawLine(border, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text("Model comparison", style = MaterialTheme.typography.titleLarge)
            Text(state.ui?.subtitle ?: state.locationName, style = MaterialTheme.typography.labelMedium)
        }
        val ui = state.ui
        when {
            ui != null -> Content(ui, state, onVariable, onHorizon, onSelect, onHighlight)
            state.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(color = Yaru.Accent) }
            else -> Text(
                "The model comparison has not been downloaded yet: refresh from the Today screen.",
                style = MaterialTheme.typography.bodyMedium,
                color = Yaru.TextSecondary,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Composable
private fun Content(
    ui: ModelsUi,
    state: ModelsState,
    onVariable: (Variable) -> Unit,
    onHorizon: (Horizon) -> Unit,
    onSelect: (Int?) -> Unit,
    onHighlight: (WeatherModel) -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Variable.entries.forEach { v -> Chip(v.label, v == state.variable) { onVariable(v) } }
        }

        YaruCard(padding = PaddingValues(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(ui.chart.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Horizon.entries.forEach { h ->
                    Text(
                        h.label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (h == state.horizon) FontWeight.Bold else FontWeight.Normal),
                        color = if (h == state.horizon) Yaru.AccentText else Yaru.TextSecondary,
                        modifier = Modifier
                            .semantics { selected = h == state.horizon }
                            .clickable(role = Role.Tab) { onHorizon(h) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }
            Text(ui.chart.legend, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(8.dp))
            BandChart(ui.chart, state.selectedIndex, state.highlighted, onSelect)
            SelectedValues(ui.chart, state.selectedIndex, state.highlighted)
        }

        Row(
            Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .background(Yaru.Surface, CardShape)
                .border(1.dp, Yaru.Border, CardShape),
        ) {
            Box(
                Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(if (ui.divergence.diverges) Yaru.Accent else Yaru.Border, RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp)),
            )
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(ui.divergence.title, style = MaterialTheme.typography.titleMedium)
                Text(ui.divergence.text, style = MaterialTheme.typography.bodySmall)
            }
        }

        YaruCard(padding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(ui.tableTitle, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                Text("Max", style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End, modifier = Modifier.width(52.dp))
                Text("Rain", style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End, modifier = Modifier.width(72.dp))
            }
            ui.rows.forEach { r ->
                HorizontalDivider(color = Yaru.Border)
                val hl = r.model == state.highlighted
                Row(
                    Modifier
                        .fillMaxWidth()
                        .semantics { selected = hl }
                        .clickable { onHighlight(r.model) }
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (hl) {
                                Box(Modifier.size(8.dp).background(Yaru.Text, CircleShape))
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(r.model.label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                        }
                        Text(r.model.description, style = MaterialTheme.typography.labelMedium)
                    }
                    Text(r.max, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.End, modifier = Modifier.width(52.dp))
                    Text(r.rain, style = MaterialTheme.typography.bodyMedium, color = Yaru.AccentText, textAlign = TextAlign.End, modifier = Modifier.width(72.dp))
                }
            }
            HorizontalDivider(color = Yaru.Border)
            Text(
                "Tap a model to highlight it in the chart.",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
            )
        }
    }
}

/** Sotto il grafico: valori dei singoli modelli nell'istante toccato. */
@Composable
private fun SelectedValues(chart: ChartUi, selectedIndex: Int?, highlighted: WeatherModel?) {
    val p = selectedIndex?.let { chart.points.getOrNull(it) }
    Spacer(Modifier.height(8.dp))
    if (p == null) {
        Text("Tap or drag on the chart to see each model's value.", style = MaterialTheme.typography.labelMedium)
        return
    }
    fun fmt(v: Double?) = when {
        v == null -> "—"
        chart.decimals > 0 -> String.format(AppLocale, "%.${chart.decimals}f", v) + chart.unit
        else -> "${v.roundToInt()}${chart.unit}"
    }
    Text(
        "${p.label} · median ${fmt(p.median)}",
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = Yaru.AccentText,
    )
    Spacer(Modifier.height(4.dp))
    chart.models.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth()) {
            pair.forEach { m ->
                Row(Modifier.weight(1f).padding(vertical = 2.dp)) {
                    Text(
                        m.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (m == highlighted) Yaru.Text else Yaru.TextSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(fmt(p.values[m]), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(end = 12.dp))
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Text(
        label,
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
        color = if (selected) Yaru.OnAccent else Yaru.Text,
        modifier = Modifier
            .height(44.dp)
            .background(if (selected) Yaru.AccentButton else Yaru.Surface, shape)
            .border(1.dp, if (selected) Yaru.AccentButton else Yaru.Border, shape)
            .semantics { this.selected = selected }
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    )
}
