package com.rossweather.ui.more

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rossweather.ui.common.YaruCard
import com.rossweather.ui.common.clockTime
import com.rossweather.ui.theme.Yaru
import com.rossweather.update.UpdateInfo
import com.rossweather.update.UpdateState
import com.rossweather.weather.UnitPrefs
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class MoreUi(
    val versionName: String,
    val versionCode: Int,
    val updatesEnabled: Boolean,
    val state: UpdateState,
    val available: UpdateInfo?,
    val lastCheck: Long?,
    val notifications: NotificationsUi,
    val units: UnitPrefs = UnitPrefs(),
    val clockAnimation: Boolean = true,
)

class MoreActions(
    val onCheck: () -> Unit,
    val onUpdate: (UpdateInfo) -> Unit,
    val onCancel: () -> Unit,
    val onGrantInstall: () -> Unit,
    val onConfirmInstall: () -> Unit,
    val notifications: NotificationActions,
    val onUnits: (UnitPrefs) -> Unit = {},
    val onClockAnimation: (Boolean) -> Unit = {},
)

@Composable
fun MoreScreen(ui: MoreUi, actions: MoreActions) {
    val border = Yaru.Border
    Column(Modifier.fillMaxSize().background(Yaru.Background)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(Yaru.Surface)
                .drawBehind { drawLine(border, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart,
        ) { Text("More", style = MaterialTheme.typography.titleLarge) }

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Section("Units")
            YaruCard(padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                UnitsCard(ui.units, actions.onUnits)
            }

            Section("Notifications")
            YaruCard(padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                NotificationsCard(ui.notifications, actions.notifications)
            }

            Section("Widgets")
            YaruCard(padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                Toggle(
                    "Animated clock widgets",
                    "Rain, snow, stars and clouds move while the clock widget is on screen. Turn off to save battery.",
                    ui.clockAnimation,
                    actions.onClockAnimation,
                )
                HorizontalDivider(color = Yaru.Border)
                Text(
                    "Widgets refresh every 30 minutes, and right away when the app downloads new data.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Yaru.TextSecondary,
                    modifier = Modifier.padding(vertical = 10.dp),
                )
            }

            Section("Updates")
            YaruCard { UpdateCard(ui, actions) }

            Section("Data sources")
            YaruCard(padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                Attribution("Forecasts and places", "Open-Meteo.com, CC BY 4.0 licence. Models ECMWF IFS, DWD ICON, NOAA GFS, Météo-France.")
                HorizontalDivider(color = Yaru.Border)
                Attribution("Air quality and pollen", "Open-Meteo.com, CC BY 4.0 licence, with Copernicus Atmosphere Monitoring Service (CAMS) data.")
                HorizontalDivider(color = Yaru.Border)
                Attribution("Climate history", "Open-Meteo.com, CC BY 4.0 licence, with ERA5 reanalysis from the Copernicus Climate Change Service (C3S).")
                HorizontalDivider(color = Yaru.Border)
                Attribution("Measurements and river levels", "Arpa Piemonte, weather and hydrometric network of Piedmont (real-time data, not validated).")
                HorizontalDivider(color = Yaru.Border)
                Attribution("Radar", "Radar-DPC – Italian Civil Protection Department, CC BY-SA 4.0 licence. Backup: RainViewer.")
                HorizontalDivider(color = Yaru.Border)
                Attribution("Alerts", "Italian Civil Protection Department, national criticality bulletin, CC BY 4.0 licence.")
                HorizontalDivider(color = Yaru.Border)
                Attribution("Map", "OpenFreeMap, © OpenMapTiles, data © OpenStreetMap contributors.")
                HorizontalDivider(color = Yaru.Border)
                Attribution(
                    "Clock widget photos",
                    "Pexels licence. Beach: Asad Photo Maldives. Milky Way: Mengliu Di. Lake with fog: pexels.com/photo/17170040. " +
                        "Rain: Marcus Lenk. Thunderstorm: Ahmet Yuksek. Snow: eberhard grossgasteiger.",
                )
                HorizontalDivider(color = Yaru.Border)
                Attribution("Font", "Ubuntu Sans, Ubuntu Font Licence 1.0.")
            }
        }
    }
}

@Composable
private fun UpdateCard(ui: MoreUi, actions: MoreActions) {
    Text("Installed version ${ui.versionName}", style = MaterialTheme.typography.titleMedium)
    if (!ui.updatesEnabled) {
        Text(
            "Test build: in-app updates only work in the signed version downloaded from GitHub Releases.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 4.dp),
        )
        return
    }
    Spacer(Modifier.height(8.dp))
    when (val s = ui.state) {
        UpdateState.Checking -> Busy("Checking…")
        is UpdateState.Downloading -> {
            Text("Downloading version ${s.info.versionName}", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            val total = s.total
            if (total != null && total > 0) {
                LinearProgressIndicator(
                    progress = { (s.done.toFloat() / total).coerceIn(0f, 1f) },
                    color = Yaru.Accent,
                    trackColor = Yaru.Border,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "${UpdateText.megabytes(s.done)} of ${UpdateText.megabytes(total)}",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(top = 4.dp),
                )
            } else {
                LinearProgressIndicator(color = Yaru.Accent, trackColor = Yaru.Border, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(8.dp))
            Button("Cancel", primary = false, onClick = actions.onCancel)
        }
        is UpdateState.Verifying -> Busy("Checking integrity and signature…")
        is UpdateState.Installing -> Busy("Installing version ${s.info.versionName}…")
        is UpdateState.NeedsPermission -> {
            Text(
                "One-time permission needed: on the screen that opens, turn on \u201cAllow from this source\u201d, then come back.",
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(10.dp))
            Button("Allow installation", onClick = actions.onGrantInstall)
        }
        is UpdateState.NeedsConfirmation -> {
            Text("Confirm the installation in the Android dialog.", style = MaterialTheme.typography.bodySmall)
            if (s.intent != null) {
                Spacer(Modifier.height(10.dp))
                Button("Confirm installation", onClick = actions.onConfirmInstall)
            }
        }
        is UpdateState.Failed -> {
            Text(UpdateText.error(s.error), style = MaterialTheme.typography.bodySmall, color = Yaru.AccentText)
            Spacer(Modifier.height(10.dp))
            val info = s.info ?: ui.available
            if (info != null) Button("Retry", onClick = { actions.onUpdate(info) }) else Button("Retry", onClick = actions.onCheck)
        }
        else -> {
            val info = (s as? UpdateState.Available)?.info ?: ui.available
            if (info != null) {
                Available(info, actions)
            } else {
                Text(
                    if (s == UpdateState.UpToDate) "You have the latest version." else lastCheckText(ui.lastCheck),
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(10.dp))
                Button("Check for updates", primary = false, onClick = actions.onCheck)
            }
        }
    }
}

@Composable
private fun Available(info: UpdateInfo, actions: MoreActions) {
    val size = info.size?.let { " · ${UpdateText.megabytes(it)}" }.orEmpty()
    Text("Version ${info.versionName} available$size", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = Yaru.AccentText)
    if (info.notes.isNotBlank()) {
        Text(info.notes.trim(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
    }
    Spacer(Modifier.height(10.dp))
    Button("Update", onClick = { actions.onUpdate(info) })
}

private fun lastCheckText(at: Long?): String {
    if (at == null) return "Not checked yet."
    val day = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = LocalDate.now()
    val dayText = when (day) {
        today -> "today"
        today.minusDays(1) -> "yesterday"
        else -> "on ${day.dayOfMonth}/${day.monthValue}"
    }
    return "Last checked $dayText at ${clockTime(at)}."
}

@Composable
private fun Busy(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 44.dp)) {
        CircularProgressIndicator(color = Yaru.Accent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        Spacer(Modifier.size(12.dp))
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Button(text: String, primary: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
        color = if (primary) Yaru.OnAccent else Yaru.Text,
        modifier = Modifier
            .heightIn(min = 44.dp)
            .background(if (primary) Yaru.AccentButton else Yaru.Surface, shape)
            .border(1.dp, if (primary) Yaru.AccentButton else Yaru.Border, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    )
}

@Composable
private fun Section(text: String) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun Attribution(title: String, text: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}
