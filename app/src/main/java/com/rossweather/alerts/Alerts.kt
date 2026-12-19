package com.rossweather.alerts

import kotlinx.serialization.Serializable
import java.text.Normalizer

/** Rischi del Bollettino di criticità della Protezione Civile, con un nome comprensibile. */
enum class Hazard(val label: String) {
    HYDROGEOLOGICAL("landslides and flash floods"),
    HYDRAULIC("river floods"),
    THUNDERSTORMS("thunderstorms"),
}

/** In ordine crescente: l'ordinale serve per i confronti. */
enum class AlertLevel(val label: String) {
    YELLOW("Yellow"),
    ORANGE("Orange"),
    RED("Red"),
}

/** Un'allerta del bollettino: un rischio, un livello, un giorno, le zone coinvolte. */
@Serializable
data class Warning(
    val hazard: Hazard,
    val level: AlertLevel,
    /** Giorno di validità, "2026-12-18". */
    val date: String,
    val zoneCodes: List<String>,
    val zoneNames: List<String>,
)

@Serializable
data class Bulletin(
    val id: String,
    /** "2026-12-18T14:47:00+01:00" */
    val sent: String,
    /** Commit del repository da cui viene: se non cambia, non si riscarica nulla. */
    val sha: String?,
    val warnings: List<Warning>,
)

data class ZoneAlert(val hazard: Hazard, val level: AlertLevel)

/** Allerte di una località: zona e, per ogni giorno, i rischi dal più grave. */
data class LocationAlerts(
    val zoneCode: String?,
    val zoneName: String,
    val byDate: Map<String, List<ZoneAlert>>,
) {
    fun on(date: String): List<ZoneAlert> = byDate[date].orEmpty()
}

object AlertMatcher {
    /** Solo lettere e cifre: nella mappa a volte "?" al posto dell'apostrofo, spazi diversi. */
    fun key(name: String): String =
        Normalizer.normalize(name.lowercase(), Normalizer.Form.NFKD).filter { it.code < 128 && it.isLetterOrDigit() }

    fun forZone(bulletin: Bulletin, zone: AlertZone): LocationAlerts {
        val zoneKey = key(zone.name)
        val byDate = bulletin.warnings
            .filter { w -> (zone.code != null && zone.code in w.zoneCodes) || w.zoneNames.any { key(it) == zoneKey } }
            .groupBy { it.date }
            .mapValues { (_, ws) ->
                ws.groupBy { it.hazard }
                    .map { (h, list) -> ZoneAlert(h, list.maxOf { it.level }) }
                    .sortedWith(compareByDescending<ZoneAlert> { it.level }.thenBy { it.hazard })
            }
        return LocationAlerts(zone.code, zone.name, byDate)
    }
}
