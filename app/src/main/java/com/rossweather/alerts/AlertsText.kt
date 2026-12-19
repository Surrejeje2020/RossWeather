package com.rossweather.alerts

import java.time.LocalDate

data class AlertNotice(val title: String, val text: String, val level: AlertLevel)

/** Testi delle allerte: notifica, card nella schermata Oggi, riepilogo mattutino. */
object AlertsText {
    fun dayWord(date: String, today: LocalDate): String = when (date) {
        today.toString() -> "today"
        today.plusDays(1).toString() -> "tomorrow"
        else -> runCatching { LocalDate.parse(date) }.getOrNull()?.let {
            it.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, com.rossweather.ui.common.AppLocale)
        } ?: date
    }

    /** "Orange alert tomorrow: thunderstorms" e sotto gli altri rischi, la zona e la fonte. */
    fun notice(alerts: LocationAlerts, date: String, today: LocalDate, minLevel: AlertLevel): AlertNotice? {
        val list = alerts.on(date).filter { it.level >= minLevel }
        if (list.isEmpty()) return null
        val top = list.first().level
        val main = list.filter { it.level == top }.joinToString(", ") { it.hazard.label }
        val others = list.filter { it.level != top }.joinToString(". ") { "${it.level.label}: ${it.hazard.label}" }
        val text = buildString {
            if (others.isNotEmpty()) append(others).append(". ")
            append("Zone ${alerts.zoneName}. Civil Protection bulletin.")
        }
        return AlertNotice("${top.label} alert ${dayWord(date, today)}: $main", text, top)
    }

    /** Righe brevi per la card: "Today · Orange · thunderstorms". Solo oggi e i giorni dopo. */
    fun lines(alerts: LocationAlerts, today: LocalDate): List<Pair<AlertLevel, String>> =
        alerts.byDate.keys.filter { it >= today.toString() }.sorted().flatMap { date ->
            alerts.on(date).map { a ->
                a.level to "${dayWord(date, today).replaceFirstChar { it.uppercase() }} · ${a.level.label} · ${a.hazard.label}"
            }
        }

    /** Per il riepilogo mattutino: "Yellow alert today: thunderstorms." oppure null. */
    fun summaryLine(alerts: LocationAlerts?, today: LocalDate): String? =
        alerts?.let { notice(it, today.toString(), today, AlertLevel.YELLOW) }?.let { "${it.title}." }
}
