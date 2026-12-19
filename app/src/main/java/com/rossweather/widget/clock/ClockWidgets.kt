package com.rossweather.widget.clock

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.widget.RemoteViews
import com.rossweather.MainActivity
import com.rossweather.R
import com.rossweather.RossWeatherApp
import com.rossweather.ui.common.nowAt
import com.rossweather.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class ClockStyle(val layout: Int, val provider: Class<out ClockWidgetProvider>) {
    CLASSIC(R.layout.clock_classic, ClassicClockWidget::class.java),
    ANALOG(R.layout.clock_analog, AnalogClockWidget::class.java),
    PANEL(R.layout.clock_panel, PanelClockWidget::class.java),
}

/**
 * Widget orologio (RemoteViews classiche: Glance non ha TextClock né AnalogClock).
 * L'ora la tiene il sistema (TextClock, AnalogClock): l'app aggiorna solo foto e meteo, dalla cache,
 * insieme agli altri widget (WidgetRefreshWorker ogni 30 minuti e quando arrivano dati nuovi).
 */
object ClockWidgets {
    /** Lato del widget di riferimento del brief, in dp. */
    private const val DESIGN = 280f

    fun ids(context: Context, style: ClockStyle): IntArray =
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, style.provider))

    fun hasAny(context: Context): Boolean = ClockStyle.entries.any { ids(context, it).isNotEmpty() }

    suspend fun updateAll(context: Context) {
        val data = load(context)
        val animate = animate(context)
        val manager = AppWidgetManager.getInstance(context)
        for (style in ClockStyle.entries) for (id in ids(context, style)) {
            manager.updateAppWidget(id, views(context, style, data, manager.getAppWidgetOptions(id), animate))
        }
    }

    suspend fun update(context: Context, style: ClockStyle, ids: IntArray) {
        val data = load(context)
        val animate = animate(context)
        val manager = AppWidgetManager.getInstance(context)
        for (id in ids) manager.updateAppWidget(id, views(context, style, data, manager.getAppWidgetOptions(id), animate))
    }

    private suspend fun animate(context: Context): Boolean =
        (context.applicationContext as RossWeatherApp).container.settings.clockAnimation.first()

    private suspend fun load(context: Context): ClockData {
        val c = (context.applicationContext as RossWeatherApp).container
        c.settings.loadUnits()
        val loc = c.locations.selected.first() ?: return ClockPresenter.empty(null)
        val f = c.weather.observe(loc.id).first() ?: return ClockPresenter.empty(loc.name)
        return runCatching { ClockPresenter.present(f, loc.name, nowAt(f.timezone, f.utcOffsetSeconds), System.currentTimeMillis()) }
            .getOrElse { ClockPresenter.empty(loc.name) }
    }

    /** Fattore di scala: lato corto del widget rispetto ai 280 dp del brief (in verticale: larghezza minima, altezza massima). */
    fun scale(options: Bundle?): Float {
        val w = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) ?: 0
        val h = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) ?: 0
        val side = listOf(w, h).filter { it > 0 }.minOrNull() ?: 180
        return (side / DESIGN).coerceIn(0.45f, 1.3f)
    }

    fun views(context: Context, style: ClockStyle, d: ClockData, options: Bundle?, animate: Boolean = true): RemoteViews {
        val s = scale(options)
        val v = RemoteViews(context.packageName, style.layout)
        val px = { dp: Float -> (dp * s * context.resources.displayMetrics.density).roundToInt() }
        // Testi grandi in proporzione; quelli piccoli non scendono sotto una misura leggibile.
        val text = { id: Int, design: Float, min: Float -> v.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, maxOf(design * s, min)) }

        v.setImageViewResource(R.id.clock_photo, photo(d.background))
        v.setFloat(R.id.clock_dim, "setAlpha", if (style == ClockStyle.ANALOG) d.background.dimAnalog else d.background.dimDigital)
        effect(v, d.background, animate)
        v.setImageViewResource(R.id.clock_icon, icon(d.background))
        v.setViewVisibility(R.id.clock_icon, if (d.temperature == null) android.view.View.GONE else android.view.View.VISIBLE)
        v.setTextViewText(R.id.clock_temp, d.temperature ?: "")
        openApp(context)?.let { v.setOnClickPendingIntent(R.id.clock_root, it) }
        v.setContentDescription(R.id.clock_root, listOfNotNull(d.location, d.temperature, d.condition).joinToString(", "))

        when (style) {
            ClockStyle.CLASSIC -> {
                v.setTextViewText(R.id.clock_city, d.location ?: "")
                // Sotto ~240dp le etichette min/max non ci stanno: forma compatta come nel pannello.
                v.setTextViewText(R.id.clock_condition, if (s < 0.85f) conditionLine(d, " · ", " / ") else conditionLine(d, " · min ", " · max "))
                v.setViewPadding(R.id.clock_content, px(20f), px(20f), px(20f), px(18f))
                text(R.id.clock_city, 13f, 11f)
                text(R.id.clock_time, 78f, 30f)
                text(R.id.clock_date, 15f, 11f)
                text(R.id.clock_temp, 30f, 16f)
                text(R.id.clock_condition, 13f, 11f)
                iconSize(v, 34f * s)
            }
            ClockStyle.PANEL -> {
                v.setTextViewText(R.id.clock_city, d.location ?: "")
                v.setTextViewText(R.id.clock_condition, conditionLine(d, " · ", " / "))
                v.setTextViewText(R.id.clock_forecast, d.forecast ?: "")
                v.setViewVisibility(R.id.clock_forecast, if (d.forecast == null) android.view.View.GONE else android.view.View.VISIBLE)
                v.setViewVisibility(R.id.clock_divider, if (d.forecast == null) android.view.View.GONE else android.view.View.VISIBLE)
                v.setViewPadding(R.id.clock_content, px(20f), px(18f), px(20f), 0)
                v.setViewPadding(R.id.clock_panel, px(12f), px(10f), px(12f), px(10f))
                text(R.id.clock_city, 13f, 11f)
                text(R.id.clock_time, 66f, 28f)
                text(R.id.clock_date, 13f, 11f)
                text(R.id.clock_temp, 30f, 16f)
                text(R.id.clock_condition, 13f, 10f)
                text(R.id.clock_forecast, 12f, 10f)
                iconSize(v, 26f * s)
                if (Build.VERSION.SDK_INT >= 31) {
                    val m = 12f * s
                    v.setViewLayoutMargin(R.id.clock_panel, RemoteViews.MARGIN_LEFT, m, TypedValue.COMPLEX_UNIT_DIP)
                    v.setViewLayoutMargin(R.id.clock_panel, RemoteViews.MARGIN_RIGHT, m, TypedValue.COMPLEX_UNIT_DIP)
                    v.setViewLayoutMargin(R.id.clock_panel, RemoteViews.MARGIN_BOTTOM, m, TypedValue.COMPLEX_UNIT_DIP)
                }
            }
            ClockStyle.ANALOG -> {
                // Icona e temperatura con il centro a y≈174 su 280, cioè 34 sotto il centro del quadrante.
                v.setViewPadding(R.id.clock_below, 0, px(68f), 0, 0)
                text(R.id.clock_temp, 13f, 9f)
                iconSize(v, 14f * s)
            }
        }
        return v
    }

    /** "Clear · min 3° · max 11°" (classico) o "Clear · 3° / 11°" (pannello); con dati vecchi, l'ora del download. */
    fun conditionLine(d: ClockData, sep: String, sep2: String): String {
        if (d.temperature == null) return d.condition
        val base = "${d.condition}$sep${d.low}$sep2${d.high}"
        return if (d.staleSince != null) "$base · ${d.staleSince}" else base
    }

    private fun iconSize(v: RemoteViews, dp: Float) {
        if (Build.VERSION.SDK_INT >= 31) {
            v.setViewLayoutWidth(R.id.clock_icon, dp, TypedValue.COMPLEX_UNIT_DIP)
            v.setViewLayoutHeight(R.id.clock_icon, dp, TypedValue.COMPLEX_UNIT_DIP)
        }
    }

    fun photo(b: ClockBackground): Int = when (b) {
        ClockBackground.CLEAR_DAY -> R.drawable.bg_clear_day
        ClockBackground.CLEAR_NIGHT -> R.drawable.bg_clear_night
        ClockBackground.CLOUDY -> R.drawable.bg_cloudy
        ClockBackground.RAIN -> R.drawable.bg_rain
        ClockBackground.THUNDERSTORM -> R.drawable.bg_thunderstorm
        ClockBackground.SNOW -> R.drawable.bg_snow
    }

    private val FX_VIEWS = intArrayOf(R.id.clock_fx_0, R.id.clock_fx_1, R.id.clock_fx_2, R.id.clock_fx_3, R.id.clock_fx_4, R.id.clock_fx_5)

    /** I 6 fotogrammi dell'effetto (generati da scripts/clock_widget_drawables.py). */
    fun effectFrames(b: ClockBackground): IntArray = when (b) {
        ClockBackground.CLEAR_DAY -> intArrayOf(R.drawable.fx_sun_0, R.drawable.fx_sun_1, R.drawable.fx_sun_2, R.drawable.fx_sun_3, R.drawable.fx_sun_4, R.drawable.fx_sun_5)
        ClockBackground.CLEAR_NIGHT -> intArrayOf(R.drawable.fx_stars_0, R.drawable.fx_stars_1, R.drawable.fx_stars_2, R.drawable.fx_stars_3, R.drawable.fx_stars_4, R.drawable.fx_stars_5)
        ClockBackground.CLOUDY -> intArrayOf(R.drawable.fx_clouds_0, R.drawable.fx_clouds_1, R.drawable.fx_clouds_2, R.drawable.fx_clouds_3, R.drawable.fx_clouds_4, R.drawable.fx_clouds_5)
        ClockBackground.RAIN -> intArrayOf(R.drawable.fx_rain_0, R.drawable.fx_rain_1, R.drawable.fx_rain_2, R.drawable.fx_rain_3, R.drawable.fx_rain_4, R.drawable.fx_rain_5)
        ClockBackground.THUNDERSTORM -> intArrayOf(R.drawable.fx_storm_0, R.drawable.fx_storm_1, R.drawable.fx_storm_2, R.drawable.fx_storm_3, R.drawable.fx_storm_4, R.drawable.fx_storm_5)
        ClockBackground.SNOW -> intArrayOf(R.drawable.fx_snow_0, R.drawable.fx_snow_1, R.drawable.fx_snow_2, R.drawable.fx_snow_3, R.drawable.fx_snow_4, R.drawable.fx_snow_5)
    }

    /** Millisecondi per fotogramma: pioggia veloce, neve lenta, stelle e nuvole lentissime. */
    fun frameInterval(b: ClockBackground): Int = when (b) {
        ClockBackground.RAIN, ClockBackground.THUNDERSTORM -> 160
        ClockBackground.SNOW -> 350
        ClockBackground.CLEAR_DAY -> 500
        ClockBackground.CLEAR_NIGHT -> 700
        ClockBackground.CLOUDY -> 900
    }

    /**
     * Effetto a fotogrammi in un ViewFlipper: il launcher lo fa girare da solo, e solo mentre il widget è a schermo.
     * Senza animazione tutti i fotogrammi sono il primo e il giro è di un'ora: l'effetto resta fermo.
     */
    private fun effect(v: RemoteViews, b: ClockBackground, animate: Boolean) {
        val frames = effectFrames(b)
        FX_VIEWS.forEachIndexed { i, id -> v.setImageViewResource(id, if (animate) frames[i] else frames[0]) }
        v.setInt(R.id.clock_fx, "setFlipInterval", if (animate) frameInterval(b) else 3_600_000)
        v.setDisplayedChild(R.id.clock_fx, 0)
    }

    fun icon(b: ClockBackground): Int = when (b) {
        ClockBackground.CLEAR_DAY -> R.drawable.ic_clock_sun
        ClockBackground.CLEAR_NIGHT -> R.drawable.ic_clock_moon
        ClockBackground.CLOUDY -> R.drawable.ic_clock_cloud
        ClockBackground.RAIN -> R.drawable.ic_clock_rain
        ClockBackground.THUNDERSTORM -> R.drawable.ic_clock_thunder
        ClockBackground.SNOW -> R.drawable.ic_clock_snow
    }

    private fun openApp(context: Context): PendingIntent? {
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, 3000, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}

/** Base dei tre provider: aggiornamento in background (goAsync) dalla cache; nessuna rete qui. */
abstract class ClockWidgetProvider(private val style: ClockStyle) : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context, ids)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        refresh(context, intArrayOf(id)) // ridimensionato: si riscala

    override fun onEnabled(context: Context) = WidgetUpdater.schedule(context)

    private fun refresh(context: Context, ids: IntArray) {
        val pending = goAsync()
        scope.launch {
            try {
                ClockWidgets.update(context, style, ids)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}

class ClassicClockWidget : ClockWidgetProvider(ClockStyle.CLASSIC)
class AnalogClockWidget : ClockWidgetProvider(ClockStyle.ANALOG)
class PanelClockWidget : ClockWidgetProvider(ClockStyle.PANEL)
