package com.rossweather.alerts

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.math.cos
import kotlin.math.sqrt

/** Poligono: anello esterno ed eventuali buchi, coordinate [lon, lat, lon, lat, …]. */
class ZonePolygon(val outer: DoubleArray, val holes: List<DoubleArray>)

class AlertZone(val code: String?, val name: String, val polygons: List<ZonePolygon>)

/**
 * Zone di allerta della Protezione Civile (asset generato da scripts/alert_zones.py, semplificato a ~400 m).
 * Fuori dall'Italia non c'è nessuna zona: niente allerte.
 */
class AlertZones(val zones: List<AlertZone>) {

    /** Zona che contiene il punto; vicino alla costa, la più vicina entro [NEAR_KM] (il contorno è semplificato). */
    fun zoneAt(lat: Double, lon: Double): AlertZone? {
        zones.firstOrNull { z -> z.polygons.any { it.contains(lon, lat) } }?.let { return it }
        val kx = cos(Math.toRadians(lat)) * 111.32
        val ky = 110.57
        var best: AlertZone? = null
        var bestKm = NEAR_KM
        for (z in zones) for (p in z.polygons) {
            val d = distanceKm(p.outer, lon, lat, kx, ky)
            if (d < bestKm) { bestKm = d; best = z }
        }
        return best
    }

    companion object {
        const val NEAR_KM = 3.0

        fun parse(text: String): AlertZones {
            val root = Json.parseToJsonElement(text).jsonObject
            val zones = root["zones"]!!.jsonArray.map { el ->
                val o = el as JsonObject
                AlertZone(
                    code = o["code"]?.jsonPrimitive?.contentOrNull,
                    name = o["name"]!!.jsonPrimitive.content,
                    polygons = o["polygons"]!!.jsonArray.map { poly ->
                        val rings = poly.jsonArray.map { ring -> (ring as JsonArray).map { it.jsonPrimitive.double }.toDoubleArray() }
                        ZonePolygon(rings.first(), rings.drop(1))
                    },
                )
            }
            return AlertZones(zones)
        }

        private fun ZonePolygon.contains(x: Double, y: Double): Boolean =
            inside(outer, x, y) && holes.none { inside(it, x, y) }

        /** Ray casting: numero di lati attraversati da una semiretta verso est. */
        private fun inside(r: DoubleArray, x: Double, y: Double): Boolean {
            var c = false
            val n = r.size / 2
            var j = n - 1
            for (i in 0 until n) {
                val xi = r[2 * i]; val yi = r[2 * i + 1]
                val xj = r[2 * j]; val yj = r[2 * j + 1]
                if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) c = !c
                j = i
            }
            return c
        }

        private fun distanceKm(r: DoubleArray, x: Double, y: Double, kx: Double, ky: Double): Double {
            var best = Double.MAX_VALUE
            val n = r.size / 2
            for (i in 0 until n) {
                val j = (i + 1) % n
                val ax = (r[2 * i] - x) * kx; val ay = (r[2 * i + 1] - y) * ky
                val bx = (r[2 * j] - x) * kx; val by = (r[2 * j + 1] - y) * ky
                val dx = bx - ax; val dy = by - ay
                val len2 = dx * dx + dy * dy
                val t = if (len2 == 0.0) 0.0 else (-(ax * dx + ay * dy) / len2).coerceIn(0.0, 1.0)
                val px = ax + t * dx; val py = ay + t * dy
                best = minOf(best, sqrt(px * px + py * py))
            }
            return best
        }
    }
}
