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

val Italian: Locale = Locale.ITALIAN

/** Temperatura arrotondata: "6°", "-1°". "—" se assente. */
fun Double?.deg(): String = if (this == null || isNaN()) "—" else "${roundToInt()}°"

/** Numero con una cifra decimale e virgola italiana: "1,2". */
fun Double.oneDecimal(): String = String.format(Italian, "%.1f", this)

fun Double?.percent(): String = if (this == null) "—" else "${roundToInt()}%"

private val hhmm = DateTimeFormatter.ofPattern("HH:mm", Italian)

/** "2026-12-18T07:42" → "07:42" */
fun isoTime(iso: String?): String =
    iso?.let { runCatching { LocalDateTime.parse(it).format(hhmm) }.getOrNull() } ?: "—"

/** Ora locale del dispositivo per un istante epoch. */
fun clockTime(epochMillis: Long): String =
    Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(hhmm)

/** Giorno della settimana abbreviato e capitalizzato: "Sab". */
fun shortWeekday(date: LocalDate): String =
    date.dayOfWeek.getDisplayName(TextStyle.SHORT, Italian).replaceFirstChar { it.titlecase(Italian) }.trimEnd('.')

/** Ora corrente nel fuso della località (le date di Open-Meteo sono locali). */
fun nowAt(timezone: String, utcOffsetSeconds: Int): LocalDateTime =
    runCatching { LocalDateTime.now(ZoneId.of(timezone)) }
        .getOrElse { LocalDateTime.now(ZoneOffset.ofTotalSeconds(utcOffsetSeconds)) }
