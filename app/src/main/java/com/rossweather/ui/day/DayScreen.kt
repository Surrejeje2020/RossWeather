package com.rossweather.ui.day

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rossweather.ui.climate.ClimateDayCard
import com.rossweather.ui.common.CardShape
import com.rossweather.ui.common.YaruCard
import com.rossweather.ui.theme.AppIcons
import com.rossweather.ui.theme.Yaru

@Composable
fun DayScreen(
    state: DayState,
    onBack: () -> Unit,
    onShow: (String) -> Unit,
    onCompareModels: (String) -> Unit,
) {
    val ui = state.ui
    Column(Modifier.fillMaxSize().background(Yaru.Background)) {
        TopBar(ui, state.locationName, onBack, onShow)
        when {
            ui != null -> Content(ui, onCompareModels)
            !state.loading -> Text(
                "No data for this day.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(24.dp),
            )
        }
    }
}

@Composable
private fun TopBar(ui: DayDetailUi?, location: String?, onBack: () -> Unit, onShow: (String) -> Unit) {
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
            Text(ui?.title ?: "Day", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = listOfNotNull(ui?.subtitle, location).joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val prev = ui?.previous
        val next = ui?.next
        IconButton(onClick = { prev?.let(onShow) }, enabled = prev != null) {
            Icon(AppIcons.Back, "Previous day", tint = if (prev != null) Yaru.Text else Yaru.Border, modifier = Modifier.size(22.dp))
        }
        IconButton(onClick = { next?.let(onShow) }, enabled = next != null) {
            Icon(AppIcons.Forward, "Next day", tint = if (next != null) Yaru.Text else Yaru.Border, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun Content(ui: DayDetailUi, onCompareModels: (String) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Summary(ui)
        ReliabilityCard(ui.reliability) { onCompareModels(ui.date) }
        HoursCard(ui)
        DetailsCard(ui.details)
        ui.air?.let { com.rossweather.ui.air.AirDayCard(it) }
        ui.climate?.let { ClimateDayCard(it) }
        Text(
            if (ui.climate != null) "Weather data: Open-Meteo (CC BY 4.0) · Climate: ERA5 / Copernicus" else "Weather data: Open-Meteo (CC BY 4.0)",
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun Summary(ui: DayDetailUi) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // Massima grande, minima accanto più piccola (come la riga dei giorni in Oggi: min a sinistra, max in evidenza).
            Row(
                Modifier.clearAndSetSemantics { contentDescription = "High ${ui.high}, low ${ui.low}" },
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(ui.high, style = MaterialTheme.typography.displayMedium)
                Spacer(Modifier.width(10.dp))
                Text(ui.low, style = MaterialTheme.typography.headlineMedium, color = Yaru.TextSecondary, modifier = Modifier.padding(bottom = 6.dp))
            }
            Text(ui.condition, style = MaterialTheme.typography.titleLarge)
            Text(ui.rainLine, style = MaterialTheme.typography.bodyMedium, color = Yaru.TextSecondary)
        }
        ui.icon?.let { Icon(AppIcons.weather(it), null, tint = Yaru.AccentText, modifier = Modifier.size(80.dp)) }
    }
}

@Composable
private fun ReliabilityCard(r: DayReliabilityUi?, onCompare: () -> Unit) {
    YaruCard(Modifier.clip(CardShape).clickable(onClickLabel = "Compare models for this day", role = Role.Button, onClick = onCompare)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(r?.title ?: "Reliability not available", style = MaterialTheme.typography.titleMedium)
                Text(r?.text ?: "The model comparison does not cover this day.", style = MaterialTheme.typography.bodySmall)
            }
            if (r != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    repeat(3) { i -> Box(Modifier.size(10.dp).background(if (i < r.dots) Yaru.Accent else Yaru.Border, CircleShape)) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = Yaru.Border)
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Compare models",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                color = Yaru.AccentText,
                modifier = Modifier.weight(1f),
            )
            Icon(AppIcons.Forward, null, tint = Yaru.AccentText, modifier = Modifier.size(18.dp))
        }
    }
}

/** Ore del giorno: ora, icona, temperatura, probabilità (barra e %), quantità, vento. */
@Composable
private fun HoursCard(ui: DayDetailUi) {
    YaruCard(padding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
            Text("Hour by hour", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).semantics { heading() })
            Text("Rain", style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, modifier = Modifier.width(RAIN_WIDTH))
            Text("Wind", style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End, modifier = Modifier.width(WIND_WIDTH))
        }
        ui.hoursNote?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 8.dp)) }
        ui.hours.forEachIndexed { i, h ->
            if (i > 0) HorizontalDivider(color = Yaru.Border)
            HourRow(h)
        }
    }
}

private val RAIN_WIDTH = 104.dp
private val WIND_WIDTH = 64.dp

@Composable
private fun HourRow(h: DayHourUi) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            h.label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (h.label == "Now") FontWeight.Bold else FontWeight.Normal),
            modifier = Modifier.width(52.dp),
        )
        Box(Modifier.width(32.dp)) {
            h.icon?.let { Icon(AppIcons.weather(it), null, tint = Yaru.TextSecondary, modifier = Modifier.size(22.dp)) }
        }
        Text(h.temperature, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), modifier = Modifier.weight(1f))
        Row(Modifier.width(RAIN_WIDTH), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(6.dp).height(22.dp).background(Yaru.Border, RoundedCornerShape(3.dp)), contentAlignment = Alignment.BottomCenter) {
                if (h.probability > 0f) Box(Modifier.width(6.dp).fillMaxHeight(h.probability).background(Yaru.Accent, RoundedCornerShape(3.dp)))
            }
            Spacer(Modifier.width(6.dp))
            Column {
                Text(h.probabilityText, style = MaterialTheme.typography.bodySmall, color = Yaru.Text)
                if (h.rain.isNotEmpty()) Text(h.rain, style = MaterialTheme.typography.labelMedium)
            }
        }
        Text(
            h.wind,
            style = MaterialTheme.typography.bodySmall,
            color = Yaru.TextSecondary,
            textAlign = TextAlign.End,
            modifier = Modifier.width(WIND_WIDTH).alpha(if (h.wind == "—") 0.6f else 1f),
        )
    }
}

@Composable
private fun DetailsCard(details: List<Pair<String, String>>) {
    if (details.isEmpty()) return
    YaruCard {
        details.chunked(3).forEachIndexed { row, items ->
            if (row > 0) Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                items.forEach { (label, value) ->
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(label, style = MaterialTheme.typography.labelMedium)
                        Text(value, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                repeat(3 - items.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
