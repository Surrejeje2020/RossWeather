package com.rossweather.ui.common

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** Lingua dell'interfaccia: inglese (decimali con il punto, orario a 24 ore). */
val AppLocale: Locale = Locale.UK

/** Temperatura arrotondata: "6°", "-1°". "—" se assente. */
fun Double?.deg(): String = if (this == null || isNaN()) "—" else "${roundToInt()}°"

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
