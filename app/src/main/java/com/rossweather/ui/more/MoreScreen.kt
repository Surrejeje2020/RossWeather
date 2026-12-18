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
    /** false: non serve chiedere (Android < 13 o già concesso). */
    val canAskNotifications: Boolean,
)

class MoreActions(
    val onCheck: () -> Unit,
    val onUpdate: (UpdateInfo) -> Unit,
    val onCancel: () -> Unit,
    val onGrantInstall: () -> Unit,
    val onConfirmInstall: () -> Unit,
    val onAskNotifications: () -> Unit,
)

@Composable
fun MoreScreen(ui: MoreUi, actions: MoreActions) {
    Column(Modifier.fillMaxSize().background(Yaru.Background)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(Yaru.Surface)
                .drawBehind { drawLine(Yaru.Border, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart,
        ) { Text("Altro", style = MaterialTheme.typography.titleLarge) }

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Section("Aggiornamenti")
            YaruCard { UpdateCard(ui, actions) }

            Section("Fonti dei dati")
            YaruCard(padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                Attribution("Previsioni e località", "Open-Meteo.com, licenza CC BY 4.0. Modelli ECMWF IFS, DWD ICON, NOAA GFS, Météo-France.")
                HorizontalDivider(color = Yaru.Border)
                Attribution("Radar", "Radar-DPC – Dipartimento della Protezione Civile, licenza CC BY-SA 4.0. Riserva: RainViewer.")
                HorizontalDivider(color = Yaru.Border)
                Attribution("Mappa", "OpenFreeMap, © OpenMapTiles, dati © collaboratori di OpenStreetMap.")
                HorizontalDivider(color = Yaru.Border)
                Attribution("Carattere", "Ubuntu Sans, Ubuntu Font Licence 1.0.")
            }
        }
    }
}

@Composable
private fun UpdateCard(ui: MoreUi, actions: MoreActions) {
    Text("Versione installata ${ui.versionName}", style = MaterialTheme.typography.titleMedium)
    if (!ui.updatesEnabled) {
        Text(
            "Versione di prova: gli aggiornamenti dall'app funzionano solo nella versione firmata, scaricata da GitHub Releases.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 4.dp),
        )
        return
    }
    Spacer(Modifier.height(8.dp))
    when (val s = ui.state) {
        UpdateState.Checking -> Busy("Controllo in corso…")
        is UpdateState.Downloading -> {
            Text("Download della versione ${s.info.versionName}", style = MaterialTheme.typography.bodyMedium)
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
                    "${UpdateText.megabytes(s.done)} di ${UpdateText.megabytes(total)}",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(top = 4.dp),
                )
            } else {
                LinearProgressIndicator(color = Yaru.Accent, trackColor = Yaru.Border, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(8.dp))
            Button("Annulla", primary = false, onClick = actions.onCancel)
        }
        is UpdateState.Verifying -> Busy("Verifica dell'integrità e della firma…")
        is UpdateState.Installing -> Busy("Installazione della versione ${s.info.versionName}…")
        is UpdateState.NeedsPermission -> {
            Text(
                "Serve un permesso, da dare una volta sola: nella schermata che si apre attiva «Consenti da questa origine», poi torna indietro.",
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(10.dp))
            Button("Consenti l'installazione", onClick = actions.onGrantInstall)
        }
        is UpdateState.NeedsConfirmation -> {
            Text("Conferma l'installazione nella finestra di Android.", style = MaterialTheme.typography.bodySmall)
            if (s.intent != null) {
                Spacer(Modifier.height(10.dp))
                Button("Conferma installazione", onClick = actions.onConfirmInstall)
            }
        }
        is UpdateState.Failed -> {
            Text(UpdateText.error(s.error), style = MaterialTheme.typography.bodySmall, color = Yaru.AccentText)
            Spacer(Modifier.height(10.dp))
            val info = s.info ?: ui.available
            if (info != null) Button("Riprova", onClick = { actions.onUpdate(info) }) else Button("Riprova", onClick = actions.onCheck)
        }
        else -> {
            val info = (s as? UpdateState.Available)?.info ?: ui.available
            if (info != null) {
                Available(info, actions)
            } else {
                Text(
                    if (s == UpdateState.UpToDate) "È la versione più recente." else lastCheckText(ui.lastCheck),
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(10.dp))
                Button("Controlla aggiornamenti", primary = false, onClick = actions.onCheck)
            }
        }
    }
    if (ui.canAskNotifications) {
        HorizontalDivider(color = Yaru.Border, modifier = Modifier.padding(top = 12.dp))
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = actions.onAskNotifications).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Avvisami con una notifica quando esce una nuova versione", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Text("Attiva", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = Yaru.AccentText)
        }
    }
}

@Composable
private fun Available(info: UpdateInfo, actions: MoreActions) {
    val size = info.size?.let { " · ${UpdateText.megabytes(it)}" }.orEmpty()
    Text("Disponibile la versione ${info.versionName}$size", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = Yaru.AccentText)
    if (info.notes.isNotBlank()) {
        Text(info.notes.trim(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
    }
    Spacer(Modifier.height(10.dp))
    Button("Aggiorna", onClick = { actions.onUpdate(info) })
}

private fun lastCheckText(at: Long?): String {
    if (at == null) return "Nessun controllo ancora."
    val day = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = LocalDate.now()
    val dayText = when (day) {
        today -> "oggi"
        today.minusDays(1) -> "ieri"
        else -> "il ${day.dayOfMonth}/${day.monthValue}"
    }
    return "Ultimo controllo $dayText alle ${clockTime(at)}."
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
        color = Yaru.Text,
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
