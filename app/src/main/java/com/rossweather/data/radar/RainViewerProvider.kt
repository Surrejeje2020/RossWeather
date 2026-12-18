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

/**
 * RainViewer, fonte di riserva. Dal 01/01/2026: solo fotogrammi passati (2 ore, ogni 10 minuti),
 * zoom massimo 7, schema colori "Universal Blue", uso personale. Verificato il 18/12/2026.
 */
class RainViewerProvider(
    private val http: RadarHttp,
    private val json: Json,
) : RadarProvider {
    override val source = RadarSource.RAINVIEWER

    override suspend fun loadFrames(): RadarFrames {
        val body = json.parseToJsonElement(http.getText(MAPS_URL)) as JsonObject
        val host = body["host"]!!.jsonPrimitive.content
        val past = body["radar"]!!.jsonObject["past"]!!.jsonArray
        val frames = past.map {
            val o = it.jsonObject
            val path = o["path"]!!.jsonPrimitive.content
            // 256 px, colore 2 = Universal Blue, opzioni 1_1 = bordi smussati + neve.
            RadarFrame(o["time"]!!.jsonPrimitive.long * 1000, "$host$path/256/{z}/{x}/{y}/2/1_1.png")
        }
        check(frames.isNotEmpty()) { "RainViewer: nessun fotogramma" }
        return RadarFrames(source, frames)
    }

    companion object {
        const val MAPS_URL = "https://api.rainviewer.com/public/weather-maps.json"
        const val TILE_HOST = "tilecache.rainviewer.com"
    }
}
