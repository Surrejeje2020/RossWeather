package com.rossweather.ui.radar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rossweather.ui.common.CardShape
import com.rossweather.ui.common.YaruCard
import com.rossweather.ui.common.clockTime
import com.rossweather.ui.theme.AppIcons
import com.rossweather.ui.theme.Yaru
import com.rossweather.weather.radar.RadarPalette
import com.rossweather.weather.radar.RadarSource
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

@Composable
fun RadarScreen(
    state: RadarState,
    onTogglePlay: () -> Unit,
    onSeek: (Int) -> Unit,
    onReload: () -> Unit,
    onVisible: () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Yaru.Background)) {
        RadarTopBar(state, onReload)
        Box(Modifier.fillMaxSize()) {
            RadarMap(state, onVisible, Modifier.fillMaxSize())
            if (state.error != null) {
                ErrorBanner(state.error, onReload, Modifier.align(Alignment.TopCenter).padding(16.dp))
            }
            Controls(state, onTogglePlay, onSeek, Modifier.align(Alignment.BottomCenter).padding(16.dp))
        }
    }
}

@Composable
private fun RadarTopBar(state: RadarState, onReload: () -> Unit) {
    val border = Yaru.Border
    val src = state.frames?.source
    val subtitle = when {
        state.loading && state.frames == null -> "Loading…"
        src == null -> "No radar data"
        else -> buildString {
            state.frames.frames.lastOrNull()?.let { append("Updated at ${clockTime(it.timeMillis)} · ") }
            append("every ${src.updateMinutes} min · ${src.label}")
            if (src == RadarSource.RAINVIEWER) append(" (backup)")
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(Yaru.Surface)
            .drawBehind { drawLine(border, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Radar", style = MaterialTheme.typography.titleLarge)
            Text(subtitle, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
        if (state.loading) {
            CircularProgressIndicator(color = Yaru.Accent, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(11.dp))
        } else {
            IconButton(onClick = onReload) {
                Icon(AppIcons.Refresh, "Refresh radar", tint = Yaru.Text, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun RadarMap(state: RadarState, onVisible: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val bottomInset = with(LocalDensity.current) { 150.dp.roundToPx() }
    val margin = with(LocalDensity.current) { 16.dp.roundToPx() }
    val controller = remember { RadarMapController() }
    val mapView = remember {
        MapView(context).apply {
            onCreate(null)
            getMapAsync { map ->
                // Logo e attribuzioni (OpenStreetMap, OpenFreeMap, fonte radar) sopra la scheda dei comandi.
                map.uiSettings.setLogoMargins(margin, 0, 0, bottomInset)
                map.uiSettings.setAttributionMargins(margin * 6, 0, 0, bottomInset)
                map.uiSettings.isRotateGesturesEnabled = false
                map.uiSettings.isTiltGesturesEnabled = false
                map.setStyle(Style.Builder().fromUri(RadarMapController.STYLE_URL)) { style -> controller.attach(map, style) }
            }
        }
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> { mapView.onResume(); onVisible() }
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
            mapView.onDestroy()
        }
    }
    AndroidView(
        factory = { mapView },
        modifier = modifier,
        update = {
            controller.setFrames(state.frames, state.index)
            controller.setLocation(state.location)
        },
    )
}

@Composable
private fun Controls(state: RadarState, onTogglePlay: () -> Unit, onSeek: (Int) -> Unit, modifier: Modifier) {
    val frames = state.frames?.frames.orEmpty()
    YaruCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onTogglePlay,
                enabled = frames.size > 1,
                modifier = Modifier.size(44.dp).background(Yaru.AccentButton, CircleShape),
            ) {
                Icon(
                    if (state.playing) AppIcons.Pause else AppIcons.Play,
                    if (state.playing) "Pause animation" else "Play animation",
                    tint = Yaru.OnAccent,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Slider(
                    value = state.index.toFloat(),
                    onValueChange = { onSeek(Math.round(it)) },
                    valueRange = 0f..(frames.size - 1).coerceAtLeast(1).toFloat(),
                    steps = (frames.size - 2).coerceAtLeast(0),
                    enabled = frames.size > 1,
                    colors = SliderDefaults.colors(
                        thumbColor = if (Yaru.isDark) Color.White else Yaru.Accent,
                        activeTrackColor = Yaru.Accent,
                        inactiveTrackColor = Yaru.Border,
                        activeTickColor = Color.Transparent,
                        inactiveTickColor = Color.Transparent,
                    ),
                    modifier = Modifier.height(28.dp),
                )
                TimeLabels(state)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            LegendItem(RadarPalette.LIGHT, "Light")
            LegendItem(RadarPalette.MODERATE, "Moderate")
            LegendItem(RadarPalette.HEAVY, "Heavy")
            Text(state.rainEta ?: "", style = MaterialTheme.typography.labelSmall, color = Yaru.Text)
        }
    }
}

@Composable
private fun TimeLabels(state: RadarState) {
    val frames = state.frames?.frames.orEmpty()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        if (frames.isEmpty()) {
            Text("—", style = MaterialTheme.typography.labelMedium)
            return@Row
        }
        val spanMin = (frames.last().timeMillis - frames.first().timeMillis) / 60_000
        Text("-${formatSpan(spanMin)}", style = MaterialTheme.typography.labelMedium)
        Text("-${formatSpan(spanMin / 2)}", style = MaterialTheme.typography.labelMedium)
        val current = frames[state.index.coerceIn(frames.indices)]
        val label = if (state.index == frames.lastIndex) "Latest ${clockTime(current.timeMillis)}" else clockTime(current.timeMillis)
        Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Yaru.AccentText)
    }
}

private fun formatSpan(minutes: Long): String =
    if (minutes % 60 == 0L) "${minutes / 60} h" else if (minutes > 60) "${minutes / 60} h ${minutes % 60}" else "$minutes min"

@Composable
private fun LegendItem(argb: Int, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).background(Color(argb), CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun ErrorBanner(message: String, onRetry: () -> Unit, modifier: Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .background(Yaru.Surface, CardShape)
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
            Text(message, style = MaterialTheme.typography.titleMedium)
            Text("Neither the Civil Protection radar nor RainViewer is responding.", style = MaterialTheme.typography.bodySmall)
        }
        TextButton(onClick = onRetry) { Text("Retry", color = Yaru.AccentText) }
    }
}
