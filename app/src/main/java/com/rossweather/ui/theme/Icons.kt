package com.rossweather.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import com.rossweather.weather.WeatherIconKind

/**
 * Icone lineari semplici (stile GNOME), dai tracciati SVG del mockup, viewBox 24×24.
 * Il colore si applica con il tint di Icon().
 */
object AppIcons {
    private fun circle(cx: Float, cy: Float, r: Float) =
        "M${cx - r},${cy}a$r,$r 0 1,0 ${2 * r},0a$r,$r 0 1,0 ${-2 * r},0"

    private fun line(name: String, strokeWidth: Float, vararg paths: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            for (p in paths) {
                addPath(
                    pathData = addPathNodes(p),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = strokeWidth,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    private const val CLOUD = "M7 18a4 4 0 0 1-.5-7.97A5.5 5.5 0 0 1 17 8.5a4.5 4.5 0 0 1 .5 9.5H7z"
    private const val CLOUD_HIGH = "M7 15a4 4 0 0 1-.5-7.97A5.5 5.5 0 0 1 17 6.5a4.5 4.5 0 0 1 .5 8.5H7z"

    val Pin = line("pin", 2f, "M12 21s7-6.2 7-11.5A7 7 0 0 0 5 9.5C5 14.8 12 21 12 21z", circle(12f, 9.5f, 2.5f))
    val ChevronDown = line("chevron", 2f, "M6 9l6 6 6-6")
    val Refresh = line("refresh", 2f, "M20 11a8 8 0 1 0-2.3 5.7M20 4v7h-7")

    val Back = line("back", 2f, "M15 18l-6-6 6-6")
    val Forward = line("forward", 2f, "M9 18l6-6-6-6")
    val Up = line("up", 2f, "M6 15l6-6 6 6")
    val Down = line("down", 2f, "M6 9l6 6 6-6")
    val Trash = line("trash", 2f, "M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3")
    val Search = line("search", 2f, circle(11f, 11f, 7f), "M20 20l-4-4")
    val Locate = line("locate", 2f, circle(12f, 12f, 7f), circle(12f, 12f, 2.5f), "M12 2v3M12 19v3M2 12h3M19 12h3")
    val Plus = line("plus", 2f, "M12 5v14M5 12h14")
    val Close = line("close", 2f, "M6 6l12 12M18 6L6 18")

    val Play = line("play", 2f, "M8 5.5v13l10-6.5z")
    val Pause = line("pause", 2f, "M8 5v14M16 5v14")

    val NavToday = line("today", 2f, CLOUD)
    val NavModels = line("models", 2f, "M4 19V5M4 19h16M8 15l4-5 3 3 5-7")
    val NavRadar = line("radar", 2f, circle(12f, 12f, 9f), circle(12f, 12f, 4.5f), "M12 12l6-4")
    val NavMore = line("more", 2f, "M4 7h10M18 7h2M4 17h2M10 17h10", circle(16f, 7f, 2f), circle(8f, 17f, 2f))

    val Wind = line("wind", 2f, "M3 8h11a3 3 0 1 0-3-3M3 12h16a3 3 0 1 1-3 3M3 16h8")
    val Sunrise = line("sunrise", 2f, "M4 18h16M7 14a5 5 0 0 1 10 0M12 4v4M9.5 6.5L12 4l2.5 2.5M5 21h14")
    val Sunset = line("sunset", 2f, "M4 18h16M7 14a5 5 0 0 1 10 0M12 4v4M9.5 5.5L12 8l2.5-2.5M5 21h14")
    val Drop = line("drop", 2f, "M12 3s6 6.5 6 11a6 6 0 0 1-12 0c0-4.5 6-11 6-11z")
    val Gauge = line("gauge", 2f, circle(12f, 13f, 8f), "M12 13l4-4")
    val Uv = line("uv", 2f, circle(12f, 12f, 4f), "M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4")

    private val sunRays = "M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"

    private val Clear = line("clear", 1.4f, circle(12f, 12f, 4.5f), sunRays)
    private val PartlyCloudy = line(
        "partly", 1.4f,
        "M8 2.5v1.5M3.2 4.2l1 1M1.5 9H3M12.8 4.2l-1 1",
        "M5.3 11.5A3.5 3.5 0 0 1 11.6 7",
        "M9 20a3.5 3.5 0 0 1-.4-6.97A4.8 4.8 0 0 1 17.8 12a4 4 0 0 1 .5 8H9z",
    )
    private val Cloudy = line("cloudy", 1.4f, CLOUD)
    private val Fog = line("fog", 1.4f, CLOUD_HIGH, "M5 18h9M9 21h9")
    private val Drizzle = line("drizzle", 1.4f, CLOUD_HIGH, "M8 18v1M12 19v1M16 18v1M10 21v.5M14 21v.5")
    private val Rain = line("rain", 1.4f, CLOUD_HIGH, "M8 18l-1 3M12 18l-1 3M16 18l-1 3")
    private val Snow = line("snow", 1.4f, CLOUD_HIGH, "M8 18.5h.01M12 18.5h.01M16 18.5h.01M10 21h.01M14 21h.01")
    private val Thunder = line("thunder", 1.4f, CLOUD_HIGH, "M12.5 16l-2 3h3l-2 3")

    fun weather(kind: WeatherIconKind): ImageVector = when (kind) {
        WeatherIconKind.CLEAR -> Clear
        WeatherIconKind.PARTLY_CLOUDY -> PartlyCloudy
        WeatherIconKind.CLOUDY -> Cloudy
        WeatherIconKind.FOG -> Fog
        WeatherIconKind.DRIZZLE -> Drizzle
        WeatherIconKind.RAIN -> Rain
        WeatherIconKind.SNOW -> Snow
        WeatherIconKind.THUNDER -> Thunder
    }
}
