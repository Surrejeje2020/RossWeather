package com.rossweather.ui.common

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import com.rossweather.weather.Units
import kotlin.math.roundToInt

/** Lingua dell'interfaccia: inglese (decimali con il punto, orario a 24 ore). */
val AppLocale: Locale = Locale.UK

/** Temperatura arrotondata nell'unità scelta: "6°", "-1°". "—" se assente. Il valore è sempre in °C. */
fun Double?.deg(): String = if (this == null || isNaN()) "—" else "${Units.temperature(this).roundToInt()}°"

/** Differenza di temperatura con un decimale: "1.5°" (in °F "2.7°"). */
fun Double.degDelta(): String = "${Units.temperatureDelta(this).oneDecimal()}°"

/** Vento nell'unità scelta: "12 km/h", "3 m/s". Il valore è sempre in km/h. */
fun Double?.windText(): String = if (this == null || isNaN()) "—" else "${Units.wind(this).roundToInt()} ${Units.current.wind.label}"

/** Pioggia nell'unità scelta: "1.2 mm", "0.05 in". Il valore è sempre in mm. */
fun Double?.rainText(): String = if (this == null || isNaN()) "—" else "${rainNumber(Units.rain(this))} ${Units.current.rain.label}"

/** Numero di pioggia già convertito, con i decimali dell'unità (1 per mm, 2 per pollici). */
fun rainNumber(converted: Double): String = String.format(AppLocale, "%.${Units.current.rain.decimals}f", converted)

/** Numero con una cifra decimale: "1.2". */
fun Double.oneDecimal(): String = String.format(AppLocale, "%.1f", this)

fun Double?.percent(): String = if (this == null) "—" else "${roundToInt()}%"

private val hhmm = DateTimeFormatter.ofPattern("HH:mm", AppLocale)

/** "2026-12-18T07:42" → "07:42" */
fun isoTime(iso: String?): String =
    iso?.let { runCatching { LocalDateTime.parse(it).format(hhmm) }.getOrNull() } ?: "—"

/** Ora locale del dispositivo per un istante epoch. */
fun clockTime(epochMillis: Long): String =
    Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(hhmm)

/** Giorno della settimana abbreviato: "Sat". */
fun shortWeekday(date: LocalDate): String =
    date.dayOfWeek.getDisplayName(TextStyle.SHORT, AppLocale).replaceFirstChar { it.titlecase(AppLocale) }.trimEnd('.')

/** Ora corrente nel fuso della località (le date di Open-Meteo sono locali). */
fun nowAt(timezone: String, utcOffsetSeconds: Int): LocalDateTime =
    runCatching { LocalDateTime.now(ZoneId.of(timezone)) }
        .getOrElse { LocalDateTime.now(ZoneOffset.ofTotalSeconds(utcOffsetSeconds)) }
