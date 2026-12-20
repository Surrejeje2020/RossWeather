package com.rossweather.ui.air

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rossweather.ui.common.YaruCard
import com.rossweather.ui.theme.Yaru
import com.rossweather.weather.AqiLevel
import com.rossweather.weather.PollenLevel

/** Colori ufficiali della scala EAQI (Agenzia europea dell'ambiente). */
fun aqiColor(level: AqiLevel): Color = when (level) {
    AqiLevel.GOOD -> Color(0xFF50F0E6)
    AqiLevel.FAIR -> Color(0xFF50CCAA)
    AqiLevel.MODERATE -> Color(0xFFF0E641)
    AqiLevel.POOR -> Color(0xFFFF5050)
    AqiLevel.VERY_POOR -> Color(0xFF960032)
    AqiLevel.EXTREMELY_POOR -> Color(0xFF7D2181)
}

/** Testo leggibile sopra il colore del livello. */
private fun onAqi(level: AqiLevel): Color = if (level <= AqiLevel.POOR) Color(0xFF1B1B1B) else Color.White

private fun pollenColor(level: PollenLevel): Color = when (level) {
    PollenLevel.LOW -> Color(0xFF50CCAA)
    PollenLevel.MODERATE -> Color(0xFFF0E641)
    PollenLevel.HIGH -> Color(0xFFFF5050)
}

@Composable
fun AqiBadge(index: Int, level: AqiLevel, size: Int = 44) {
    Box(
        Modifier.size(size.dp).background(aqiColor(level), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            index.toString(),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = onAqi(level),
        )
    }
}

@Composable
fun AirCard(ui: AirUi) {
    YaruCard {
        Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
            AqiBadge(ui.index, ui.level)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(ui.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                Text(ui.subtitle, style = MaterialTheme.typography.bodySmall)
                ui.outlook?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Yaru.TextSecondary) }
            }
        }
        if (ui.next24h.size >= 2) {
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().height(10.dp).clearAndSetSemantics { contentDescription = "Air quality for the next 24 hours" },
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ui.next24h.forEach { v ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(10.dp)
                            .alpha(if (v == null) 0.3f else 1f)
                            .background(v?.let { aqiColor(AqiLevel.of(it)) } ?: Yaru.Border, RoundedCornerShape(2.dp)),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("Now", "+12 h", "+24 h").forEach { Text(it, style = MaterialTheme.typography.labelMedium) }
            }
        }
        if (ui.pollutants.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                ui.pollutants.forEach { (label, value) ->
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(label, style = MaterialTheme.typography.labelMedium)
                        Text(value, style = MaterialTheme.typography.bodySmall, color = Yaru.Text)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = Yaru.Border)
        Spacer(Modifier.height(10.dp))
        Text("Pollen", style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(4.dp))
        PollenList(ui.pollen, ui.pollenNote)
    }
}

@Composable
fun PollenList(pollen: List<PollenUi>, emptyNote: String) {
    if (pollen.isEmpty()) {
        Text(emptyNote, style = MaterialTheme.typography.bodySmall)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        pollen.forEach { p ->
            Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(pollenColor(p.level), CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(p.pollen.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(p.level.label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            }
        }
    }
}

/** Sezione del dettaglio giorno. */
@Composable
fun AirDayCard(ui: AirDayUi) {
    YaruCard {
        Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
            AqiBadge(ui.index, ui.level, size = 40)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("${ui.level.label} air quality", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                Text(ui.text, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (ui.pollen.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = Yaru.Border)
            Spacer(Modifier.height(10.dp))
            Text("Pollen", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            PollenList(ui.pollen, "")
        }
    }
}
