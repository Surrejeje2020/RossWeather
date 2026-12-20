package com.rossweather.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.IntrinsicSize
import com.rossweather.alerts.AlertLevel
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rossweather.ui.common.YaruCard
import com.rossweather.ui.common.clockTime
import com.rossweather.ui.theme.AppIcons
import com.rossweather.ui.theme.Yaru
import com.rossweather.weather.ReliabilityLevel
import com.rossweather.rivers.RiverLevel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    state: TodayState,
    onSelect: (Long) -> Unit,
    onRefresh: () -> Unit,
    onManageLocations: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenDay: (String) -> Unit,
    onOpenClimate: () -> Unit = {},
    onRetryClimate: () -> Unit = {},
    onOpenRivers: () -> Unit = {},
) {
    Column(Modifier.fillMaxSize().background(Yaru.Background)) {
        TopBar(state, onSelect, onRefresh, onManageLocations)
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            val ui = state.ui
            when {
                ui != null -> TodayContent(ui, state, onOpenModels, onOpenDay, onOpenClimate, onRetryClimate, onOpenRivers)
                state.loading || state.refreshing -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                    CircularProgressIndicator(color = Yaru.Accent)
                }
                else -> EmptyState(state.error, onRefresh)
            }
        }
    }
}

@Composable
private fun TopBar(state: TodayState, onSelect: (Long) -> Unit, onRefresh: () -> Unit, onManageLocations: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(Yaru.Surface)
            .bottomBorder(Yaru.Border)
            .padding(start = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box {
            TextButton(onClick = { open = true }) {
                Icon(AppIcons.Pin, null, tint = Yaru.AccentText, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(state.selected?.name ?: "…", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.width(8.dp))
                Icon(AppIcons.ChevronDown, null, tint = Yaru.TextSecondary, modifier = Modifier.size(16.dp))
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = Yaru.Surface) {
                state.locations.forEach { loc ->
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(
                                if (loc.isDevice) AppIcons.Locate else AppIcons.Pin,
                                null,
                                tint = if (loc.id == state.selected?.id) Yaru.AccentText else Yaru.TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        text = {
                            Text(
                                loc.name,
                                color = if (loc.id == state.selected?.id) Yaru.AccentText else Yaru.Text,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                        onClick = { open = false; onSelect(loc.id) },
                    )
                }
                androidx.compose.material3.HorizontalDivider(color = Yaru.Border)
                DropdownMenuItem(
                    leadingIcon = { Icon(AppIcons.Plus, null, tint = Yaru.AccentText, modifier = Modifier.size(18.dp)) },
                    text = { Text("Manage locations", style = MaterialTheme.typography.bodyMedium) },
                    onClick = { open = false; onManageLocations() },
                )
            }
        }
        IconButton(onClick = onRefresh, enabled = !state.refreshing) {
            Icon(AppIcons.Refresh, "Refresh", tint = Yaru.Text, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun TodayContent(ui: TodayUi, state: TodayState, onOpenModels: () -> Unit, onOpenDay: (String) -> Unit, onOpenClimate: () -> Unit, onRetryClimate: () -> Unit, onOpenRivers: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Hero(ui, state.observed?.heroLine)
        UpdatedLine(state)
        state.alerts?.let { AlertCard(it) }
        state.observed?.let { com.rossweather.ui.observations.ObservationsCard(it) }
        // Un fiume oltre una soglia sale in cima; altrimenti la scheda sta più in basso.
        val riverAlarm = state.rivers.any { (it.status ?: RiverLevel.NORMAL) > RiverLevel.NORMAL }
        if (riverAlarm) com.rossweather.ui.rivers.RiversCard(state.rivers, onOpenRivers)
        ReliabilityCard(ui.reliability, onOpenModels)
        RainCard(ui.rain)
        HoursCard(ui.hours)
        DaysCard(ui.days, onOpenDay)
        when {
            ui.climateCard != null -> com.rossweather.ui.climate.ClimateLinkCard(ui.climateCard, onOpenClimate)
            state.climateDownloading -> com.rossweather.ui.climate.ClimateMissingCard(downloading = true, onRetry = onRetryClimate)
            else -> com.rossweather.ui.climate.ClimateMissingCard(downloading = false, onRetry = onRetryClimate)
        }
        if (!riverAlarm && state.rivers.isNotEmpty()) com.rossweather.ui.rivers.RiversCard(state.rivers, onOpenRivers)
        DetailsCard(ui.details)
        ui.air?.let { com.rossweather.ui.air.AirCard(it) }
        Text(
            listOfNotNull(
                "Weather data: Open-Meteo (CC BY 4.0)",
                "Air quality: CAMS / Copernicus".takeIf { ui.air != null },
                "Climate: ERA5 / Copernicus".takeIf { ui.climateCard != null },
                "Stations and rivers: Arpa Piemonte".takeIf { state.rivers.isNotEmpty() || state.observed != null },
            ).joinToString(" · "),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }
}

/** Colori delle allerte, leggibili su fondo chiaro e scuro. */
private fun alertColor(level: AlertLevel): Color = when (level) {
    AlertLevel.YELLOW -> Color(0xFFE0B000)
    AlertLevel.ORANGE -> Color(0xFFF07800)
    AlertLevel.RED -> Color(0xFFD7263D)
}

/** Allerte ufficiali per la località: una riga per giorno e rischio, barra del colore più grave. */
@Composable
private fun AlertCard(alerts: TodayAlerts) {
    val top = alertColor(alerts.lines.maxOf { it.first })
    YaruCard(Modifier.semantics(mergeDescendants = true) {}) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(top, RoundedCornerShape(2.dp)))
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Weather alert", style = MaterialTheme.typography.titleMedium)
                alerts.lines.forEach { (level, line) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).background(alertColor(level), CircleShape))
                        Spacer(Modifier.width(8.dp))
                        Text(line, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Text(
                    "Civil Protection bulletin · zone ${alerts.zone}",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun Hero(ui: TodayUi, measured: String?) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
            Text(ui.temperature, style = MaterialTheme.typography.displayLarge)
            Text(ui.condition, style = MaterialTheme.typography.titleLarge)
            Text(ui.feelsLine, style = MaterialTheme.typography.bodyMedium, color = Yaru.TextSecondary)
            ui.climateLine?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Yaru.TextSecondary) }
            measured?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Yaru.AccentText) }
        }
        Icon(AppIcons.weather(ui.conditionIcon), ui.condition, tint = Yaru.AccentText, modifier = Modifier.size(88.dp))
    }
}

/** Orario dei dati mostrati; se l'aggiornamento è fallito lo dice, ma i dati restano. */
@Composable
private fun UpdatedLine(state: TodayState) {
    val at = state.fetchedAtMillis?.let { "Updated at ${clockTime(it)}" } ?: return
    val text = if (state.error != null) "${state.error} · data from ${clockTime(state.fetchedAtMillis)}" else at
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = if (state.error != null) Yaru.AccentText else Yaru.TextSecondary,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun ReliabilityCard(r: ReliabilityUi, onClick: () -> Unit) {
    // Tocco: apre il confronto tra modelli.
    YaruCard(Modifier.clip(com.rossweather.ui.common.CardShape).clickable(onClickLabel = "Open model comparison", onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(r.title, style = MaterialTheme.typography.titleMedium)
                Text(r.subtitle, style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(3) { i ->
                    Box(Modifier.size(10.dp).background(if (i < r.dots) Yaru.Accent else Yaru.Border, CircleShape))
                }
            }
        }
    }
}

@Composable
private fun RainCard(rain: RainUi) {
    YaruCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Text(rain.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f, fill = false))
            if (rain.amount.isNotEmpty()) Text(rain.amount, style = MaterialTheme.typography.bodySmall)
        }
        if (rain.bars.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().height(36.dp).semantics { contentDescription = rain.title },
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                rain.bars.forEach { v ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height((36 * v).coerceAtLeast(3f).dp)
                            .alpha(if (v == 0f) 0.35f else 1f)
                            .background(Yaru.Accent, RoundedCornerShape(3.dp)),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                rain.labels.forEach { Text(it, style = MaterialTheme.typography.labelMedium) }
            }
        }
    }
}

@Composable
private fun HoursCard(hours: List<HourUi>) {
    if (hours.isEmpty()) return
    YaruCard(padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 12.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // Sei ore visibili alla volta, come nel mockup; le altre 42 scorrono.
            val itemWidth = maxWidth / 6
            LazyRow(Modifier.fillMaxWidth()) {
                items(hours) { h -> HourItem(h, Modifier.width(itemWidth)) }
            }
        }
    }
}

@Composable
private fun HourItem(h: HourUi, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(h.label, style = MaterialTheme.typography.labelMedium)
        if (h.icon != null) {
            Icon(AppIcons.weather(h.icon), null, tint = Yaru.TextSecondary, modifier = Modifier.size(20.dp))
        }
        Text(h.temperature, style = MaterialTheme.typography.bodyLarge)
        Box(
            Modifier.width(6.dp).height(28.dp).background(Yaru.Border, RoundedCornerShape(3.dp)),
            contentAlignment = Alignment.BottomCenter,
        ) {
            if (h.probability > 0f) {
                Box(Modifier.width(6.dp).fillMaxHeight(h.probability).background(Yaru.Accent, RoundedCornerShape(3.dp)))
            }
        }
        Text(h.probabilityText, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun DaysCard(days: List<DayUi>, onOpenDay: (String) -> Unit) {
    if (days.isEmpty()) return
    YaruCard(padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
        // Intestazione: il titolo "Affidabilità" sta sopra la colonna delle etichette Alta/Media/Bassa.
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
            Text("Next ${days.size} days", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text("Reliability", style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
        }
        Text(
            "Reliability: how closely the weather models agree on the day's temperatures. Tap a day for its hour-by-hour forecast.",
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
        )
        days.forEach { d -> DayRow(d) { onOpenDay(d.date) } }
    }
}

@Composable
private fun DayRow(d: DayUi, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Open details for ${d.label} ${d.dayOfMonth}", onClick = onClick)
            .heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.width(56.dp), verticalAlignment = Alignment.Bottom) {
            Text(d.label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            if (d.label != "Today") {
                Spacer(Modifier.width(4.dp))
                Text(d.dayOfMonth, style = MaterialTheme.typography.labelMedium)
            }
        }
        Text(d.min, style = MaterialTheme.typography.bodyMedium, color = Yaru.TextSecondary, textAlign = TextAlign.End, modifier = Modifier.width(30.dp))
        BoxWithConstraints(Modifier.weight(1f).height(6.dp).background(Yaru.Border, RoundedCornerShape(3.dp))) {
            Box(
                Modifier
                    .padding(start = maxWidth * d.barStart)
                    .width(maxWidth * d.barWidth)
                    .fillMaxHeight()
                    .background(Yaru.Accent, RoundedCornerShape(3.dp)),
            )
        }
        Text(d.max, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), modifier = Modifier.width(30.dp))
        ReliabilityPill(d.reliability, Modifier.width(52.dp))
    }
}

@Composable
private fun ReliabilityPill(level: ReliabilityLevel?, modifier: Modifier) {
    if (level == null) {
        Spacer(modifier)
        return
    }
    // Stili del mockup: Alta grigia, Media bordata arancio, Bassa piena arancio scuro.
    val (bg, border) = when (level) {
        ReliabilityLevel.HIGH -> Yaru.Border to Yaru.Border
        ReliabilityLevel.MEDIUM -> Yaru.Surface to Yaru.Accent
        ReliabilityLevel.LOW -> Yaru.AccentButton to Yaru.AccentButton
    }
    val shape = RoundedCornerShape(10.dp)
    Text(
        level.label,
        fontSize = 12.sp,
        color = if (level == ReliabilityLevel.LOW) Yaru.OnAccent else Yaru.Text,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.labelSmall,
        modifier = modifier.background(bg, shape).border(1.dp, border, shape).padding(vertical = 2.dp),
    )
}

@Composable
private fun DetailsCard(details: List<DetailUi>) {
    YaruCard {
        details.chunked(3).forEachIndexed { row, items ->
            if (row > 0) Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                items.forEach { d ->
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(detailIcon(d.kind), null, tint = Yaru.AccentText, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(d.label, style = MaterialTheme.typography.labelMedium)
                        }
                        Text(d.value, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

private fun detailIcon(kind: DetailKind) = when (kind) {
    DetailKind.WIND -> AppIcons.Wind
    DetailKind.UV -> AppIcons.Uv
    DetailKind.HUMIDITY -> AppIcons.Drop
    DetailKind.PRESSURE -> AppIcons.Gauge
    DetailKind.SUNRISE -> AppIcons.Sunrise
    DetailKind.SUNSET -> AppIcons.Sunset
}

@Composable
private fun EmptyState(error: String?, onRefresh: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(error ?: "No data", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text("No saved data for this location yet.", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onRefresh) { Text("Retry", color = Yaru.AccentText) }
    }
}

private fun Modifier.bottomBorder(color: Color) = drawBehind {
    drawLine(color, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1.dp.toPx())
}
