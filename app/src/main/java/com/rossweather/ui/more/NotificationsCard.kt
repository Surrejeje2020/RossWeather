package com.rossweather.ui.more

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rossweather.alerts.AlertLevel
import com.rossweather.data.local.NotificationSettings
import com.rossweather.rivers.RiverLevel
import com.rossweather.ui.theme.Yaru

data class NotificationsUi(
    val settings: NotificationSettings,
    /** Permesso concesso e notifiche attive nelle impostazioni di Android. */
    val allowed: Boolean,
    val locationName: String?,
    /** false: la località è fuori dall'Italia, niente allerte; null: non ancora noto. */
    val alertsCovered: Boolean?,
    /** true se ci sono stazioni idrometriche di Arpa Piemonte vicino alla località; null: non ancora noto. */
    val riversCovered: Boolean? = null,
)

class NotificationActions(
    val onChange: ((NotificationSettings) -> NotificationSettings) -> Unit,
    val onAllow: () -> Unit,
    val onPickTime: () -> Unit,
)

fun minutesText(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)

@Composable
fun NotificationsCard(ui: NotificationsUi, actions: NotificationActions) {
    val s = ui.settings
    val place = ui.locationName ?: "the selected place"
    if (!ui.allowed) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = actions.onAllow).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Notifications are off for RossWeather", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Text("Turn on", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = Yaru.AccentText)
        }
        HorizontalDivider(color = Yaru.Border)
    }
    Toggle("Rain on the way", "When rain is expected within the hour in $place. Quiet from 23:00 to 07:00.", s.rain) { on ->
        if (on && !ui.allowed) actions.onAllow()
        actions.onChange { it.copy(rain = on) }
    }
    HorizontalDivider(color = Yaru.Border)
    Toggle("Morning summary", "The day's forecast for $place, every morning.", s.summary) { on ->
        if (on && !ui.allowed) actions.onAllow()
        actions.onChange { it.copy(summary = on) }
    }
    if (s.summary) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Change time", onClick = actions.onPickTime).heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Time", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(minutesText(s.summaryMinutes), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = Yaru.AccentText)
        }
    }
    HorizontalDivider(color = Yaru.Border)
    val alertsText = if (ui.alertsCovered == false) {
        "Italian Civil Protection alerts. $place is outside Italy, so there are none there."
    } else {
        "Italian Civil Protection bulletin for the alert zone of $place, checked every 3 hours."
    }
    Toggle("Official alerts", alertsText, s.alerts) { on ->
        if (on && !ui.allowed) actions.onAllow()
        actions.onChange { it.copy(alerts = on) }
    }
    if (s.alerts) {
        Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LevelChip("Yellow and above", s.alertMinLevel == AlertLevel.YELLOW) { actions.onChange { it.copy(alertMinLevel = AlertLevel.YELLOW) } }
            LevelChip("Orange and above", s.alertMinLevel == AlertLevel.ORANGE) { actions.onChange { it.copy(alertMinLevel = AlertLevel.ORANGE) } }
        }
    }
    HorizontalDivider(color = Yaru.Border)
    val riversText = if (ui.riversCovered == false) {
        "Arpa Piemonte river gauges, for places in Piedmont. There are none near $place."
    } else {
        "Arpa Piemonte river gauges near $place, checked every hour."
    }
    Toggle("River levels", riversText, s.rivers) { on ->
        if (on && !ui.allowed) actions.onAllow()
        actions.onChange { it.copy(rivers = on) }
    }
    if (s.rivers) {
        Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LevelChip("Pre-alert", s.riverMinLevel == RiverLevel.PRE_ALERT) { actions.onChange { it.copy(riverMinLevel = RiverLevel.PRE_ALERT) } }
            LevelChip("Warning", s.riverMinLevel == RiverLevel.WARNING) { actions.onChange { it.copy(riverMinLevel = RiverLevel.WARNING) } }
            LevelChip("Danger", s.riverMinLevel == RiverLevel.DANGER) { actions.onChange { it.copy(riverMinLevel = RiverLevel.DANGER) } }
        }
    }
}

@Composable
internal fun Toggle(title: String, text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            Text(text, style = MaterialTheme.typography.bodySmall, color = Yaru.TextSecondary)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Yaru.OnAccent,
                checkedTrackColor = Yaru.AccentButton,
                checkedBorderColor = Yaru.AccentButton,
                uncheckedThumbColor = Yaru.TextSecondary,
                uncheckedTrackColor = Yaru.Surface,
                uncheckedBorderColor = Yaru.Border,
            ),
        )
    }
}

@Composable
internal fun LevelChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Text(
        label,
        style = MaterialTheme.typography.bodySmall.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
        color = if (selected) Yaru.OnAccent else Yaru.Text,
        modifier = Modifier
            .heightIn(min = 36.dp)
            .background(if (selected) Yaru.AccentButton else Yaru.Surface, shape)
            .border(1.dp, if (selected) Yaru.AccentButton else Yaru.Border, shape)
            .semantics { this.selected = selected }
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    )
}
