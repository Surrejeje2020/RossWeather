package com.rossweather.ui.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rossweather.ui.theme.Yaru
import com.rossweather.weather.RainUnit
import com.rossweather.weather.TemperatureUnit
import com.rossweather.weather.UnitPrefs
import com.rossweather.weather.WindUnit

/** Unità di misura: una riga di scelte per temperatura, vento e pioggia. */
@Composable
fun UnitsCard(units: UnitPrefs, onChange: (UnitPrefs) -> Unit) {
    UnitRow("Temperature", TemperatureUnit.entries, units.temperature, { it.label }) { onChange(units.copy(temperature = it)) }
    HorizontalDivider(color = Yaru.Border)
    UnitRow("Wind", WindUnit.entries, units.wind, { it.label }) { onChange(units.copy(wind = it)) }
    HorizontalDivider(color = Yaru.Border)
    UnitRow("Rain", RainUnit.entries, units.rain, { if (it == RainUnit.INCH) "inches" else it.label }) { onChange(units.copy(rain = it)) }
}

@Composable
private fun <T> UnitRow(title: String, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            modifier = Modifier.semantics { heading() },
        )
        Row(
            Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { o -> LevelChip(label(o), o == selected) { onSelect(o) } }
        }
    }
}
