package com.rossweather.data.radar

import com.rossweather.weather.radar.RadarFrame
import com.rossweather.weather.radar.RadarFrames
import com.rossweather.weather.radar.RadarProvider
import com.rossweather.weather.radar.RadarSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Radar-DPC (Protezione Civile): mosaico radar nazionale, prodotto SRI (intensità di pioggia al
 * suolo), campione ogni 5 minuti, licenza CC BY-SA. Verificato il 18/12/2026, vedi docs/radar-fonti.md.
 *
 * L'ultimo istante annunciato dall'API può non essere ancora disegnato dal server delle mappe
 * (il tile arriva completamente trasparente): si parte da lì e si torna indietro finché
 * [isRendered] trova un'immagine.
 */
class DpcRadarProvider(
    private val http: RadarHttp,
    private val json: Json,
    private val frameCount: Int = 13,
    private val stepMinutes: Int = 10,
) : RadarProvider {
    override val source = RadarSource.DPC

    override suspend fun loadFrames(): RadarFrames {
        val latest = latestProductTime()
        val step5 = 5 * 60_000L
        val rendered = (0 until MAX_LAG_STEPS)
            .map { latest - it * step5 }
            .firstOrNull { http.isRendered(probeUrl(it)) }
            ?: error("Radar-DPC: nessun fotogramma disegnato negli ultimi ${MAX_LAG_STEPS * 5} minuti")
        val step = stepMinutes * 60_000L
        val frames = (frameCount - 1 downTo 0).map { i ->
            val t = rendered - i * step
            RadarFrame(t, tileUrl(t))
        }
        return RadarFrames(source, frames)
    }

    private suspend fun latestProductTime(): Long {
        val body = json.parseToJsonElement(http.getText("$API/findLastProductByType?type=$PRODUCT")) as JsonObject
        return body["lastProducts"]!!.jsonArray.first().jsonObject["time"]!!.jsonPrimitive.long
    }

    companion object {
        private const val API = "https://radar-api.protezionecivile.it"
        const val WMS = "https://radar-geowebcache.protezionecivile.it/service/wms"
        private const val PRODUCT = "SRI"
        private const val LAYER = "radar:sri"
        private const val MAX_LAG_STEPS = 7

        /**
         * Tile z4 (x=8, y=5) in EPSG:3857, Nord e Centro Italia, per controllare se un istante è già
         * disegnato. Il server (GeoWebCache) accetta solo riquadri allineati alla griglia dei tile e 256 px.
         */
        private const val PROBE_BBOX = "0.0,5009377.085697312,2504688.542848654,7514065.628545966"

        private val timeFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

        fun formatTime(millis: Long): String = timeFormat.format(Instant.ofEpochMilli(millis))

        private fun getMap(millis: Long, size: Int, bbox: String) =
            "$WMS?service=WMS&request=GetMap&layers=$LAYER&styles=&format=image/png&transparent=true" +
                "&version=1.1.1&tiled=true&time=${formatTime(millis)}&width=$size&height=$size&srs=EPSG:3857&bbox=$bbox"

        fun tileUrl(millis: Long) = getMap(millis, 256, "{bbox-epsg-3857}")

        fun probeUrl(millis: Long) = getMap(millis, 256, PROBE_BBOX)
    }
}
