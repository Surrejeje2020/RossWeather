package com.rossweather.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.rossweather.MainActivity
import com.rossweather.R
import com.rossweather.weather.WeatherIconKind

// Coppie giorno/notte: il widget segue il tema del telefono (stessi valori di res/values*/widget_colors.xml).
private val Primary = ColorProvider(day = Color(0xFF262626), night = Color(0xFFFFFFFF))
private val Secondary = ColorProvider(day = Color(0xFF666666), night = Color(0xFFB8B8B8))
private val Accent = ColorProvider(day = Color(0xFFE95420), night = Color(0xFFE95420))

private fun style(size: TextUnit, color: ColorProvider = Primary, bold: Boolean = false, medium: Boolean = false) =
    TextStyle(color = color, fontSize = size, fontWeight = if (bold) FontWeight.Bold else if (medium) FontWeight.Medium else FontWeight.Normal)

fun weatherIcon(kind: WeatherIconKind): Int = when (kind) {
    WeatherIconKind.CLEAR -> R.drawable.ic_w_clear
    WeatherIconKind.PARTLY_CLOUDY -> R.drawable.ic_w_partly_cloudy
    WeatherIconKind.CLOUDY -> R.drawable.ic_w_cloudy
    WeatherIconKind.FOG -> R.drawable.ic_w_fog
    WeatherIconKind.DRIZZLE -> R.drawable.ic_w_drizzle
    WeatherIconKind.RAIN -> R.drawable.ic_w_rain
    WeatherIconKind.SNOW -> R.drawable.ic_w_snow
    WeatherIconKind.THUNDER -> R.drawable.ic_w_thunder
}

/** Base comune: dati dalla cache (aggiornati se cambiano mentre il widget è attivo), tocco che apre l'app. */
abstract class RossWidget(private val open: String?) : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = WidgetSource.load(context)
        val flow = WidgetSource.observe(context)
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply { if (open != null) putExtra(MainActivity.EXTRA_OPEN, open) }
        provideContent {
            val data by flow.collectAsState(initial)
            Card(intent) { Content(data) }
        }
    }

    @Composable
    abstract fun ColumnScope.Content(data: WidgetData?)
}

@Composable
fun Card(intent: Intent?, content: @Composable ColumnScope.() -> Unit) {
    Column(
        GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(ImageProvider(R.drawable.widget_background))
            .cornerRadius(28.dp)
            .padding(16.dp)
            .let { if (intent != null) it.clickable(actionStartActivity(intent)) else it },
        content = content,
    )
}

@Composable
private fun ColumnScope.NoData() {
    Text("RossWeather", style = style(14.sp, Secondary))
    Spacer(GlanceModifier.defaultWeight())
    Text("Open the app to download the forecast", style = style(14.sp))
}

/** 2×2: temperatura, condizione, pioggia imminente. */
class CurrentWidget : RossWidget(open = null) {
    @Composable
    override fun ColumnScope.Content(data: WidgetData?) = CurrentContent(data)
}

@Composable
fun ColumnScope.CurrentContent(data: WidgetData?) {
    if (data == null) return NoData()
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            data.staleNote?.let { "${data.location} · ${it.removePrefix("Data from ")}" } ?: data.location,
            style = style(14.sp, Secondary),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        Image(ImageProvider(weatherIcon(data.icon)), data.condition, GlanceModifier.size(26.dp), colorFilter = ColorFilter.tint(Accent))
    }
    Spacer(GlanceModifier.defaultWeight())
    Text(data.temperature, style = style(48.sp, medium = true), maxLines = 1)
    Text(data.condition, style = style(14.sp), maxLines = 1)
    Spacer(GlanceModifier.defaultWeight())
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(
            ImageProvider(if (data.rainSoon) R.drawable.widget_dot_accent else R.drawable.widget_dot_dim),
            null,
            GlanceModifier.size(8.dp),
        )
        Spacer(GlanceModifier.width(6.dp))
        Text(data.rainLine, style = style(13.sp), maxLines = 1)
    }
}

/** 2×2: affidabilità di oggi tra i modelli; il tocco apre il confronto. */
class ReliabilityWidget : RossWidget(open = MainActivity.OPEN_MODELS) {
    @Composable
    override fun ColumnScope.Content(data: WidgetData?) = ReliabilityContent(data)
}

@Composable
fun ColumnScope.ReliabilityContent(data: WidgetData?) {
    if (data == null) return NoData()
    Text("Reliability today", style = style(14.sp, Secondary), maxLines = 1)
    Spacer(GlanceModifier.defaultWeight())
    Text(data.reliability ?: "—", style = style(32.sp, bold = true), maxLines = 1)
    Text(data.reliabilityText, style = style(13.sp, Secondary), maxLines = 2)
    Spacer(GlanceModifier.defaultWeight())
    Row(GlanceModifier.semantics { contentDescription = "${data.reliabilityDots} of 3" }) {
        repeat(3) { i ->
            if (i > 0) Spacer(GlanceModifier.width(5.dp))
            Image(
                ImageProvider(if (i < data.reliabilityDots) R.drawable.widget_dot_accent else R.drawable.widget_dot_dim),
                null,
                GlanceModifier.size(10.dp),
            )
        }
    }
}

/** 4×2: prossime ore con icona, temperatura e barra della probabilità di pioggia. */
class HoursWidget : RossWidget(open = null) {
    override val sizeMode = SizeMode.Exact

    @Composable
    override fun ColumnScope.Content(data: WidgetData?) = HoursContent(data)
}

@Composable
fun ColumnScope.HoursContent(data: WidgetData?) {
    if (data == null) return NoData()
    val size = LocalSize.current
    val count = ((size.width.value - 32f) / 46f).toInt().coerceIn(4, 12)
    val showIcons = size.height.value >= 150f
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "${data.location} · ${data.staleNote ?: "next hours"}",
            style = style(14.sp, Secondary),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        Text(data.maxMin, style = style(13.sp), maxLines = 1)
    }
    Spacer(GlanceModifier.defaultWeight())
    Row(GlanceModifier.fillMaxWidth()) {
        data.hours.take(count).forEach { h ->
            Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(h.label, style = style(12.sp, Secondary))
                if (showIcons) {
                    Spacer(GlanceModifier.height(4.dp))
                    val icon = h.icon
                    if (icon != null) {
                        Image(ImageProvider(weatherIcon(icon)), null, GlanceModifier.size(20.dp), colorFilter = ColorFilter.tint(Primary))
                    } else {
                        Spacer(GlanceModifier.size(20.dp))
                    }
                }
                Spacer(GlanceModifier.height(4.dp))
                Text(h.temperature, style = style(16.sp, medium = true))
                Spacer(GlanceModifier.height(6.dp))
                Box(
                    GlanceModifier
                        .width(6.dp)
                        .height(BAR_HEIGHT.dp)
                        .background(ImageProvider(R.drawable.widget_bar_track))
                        .semantics { contentDescription = "Rain ${(h.probability * 100).toInt()}%" },
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    if (h.probability > 0f) {
                        Box(
                            GlanceModifier
                                .width(6.dp)
                                .height((h.probability * BAR_HEIGHT).coerceAtLeast(3f).dp)
                                .background(ImageProvider(R.drawable.widget_bar_fill)),
                        ) {}
                    }
                }
            }
        }
    }
}

private const val BAR_HEIGHT = 32f
