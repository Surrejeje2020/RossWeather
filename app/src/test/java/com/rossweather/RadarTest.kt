package com.rossweather

import com.rossweather.data.radar.DpcRadarProvider
import com.rossweather.data.radar.RadarHttp
import com.rossweather.data.radar.RainViewerProvider
import com.rossweather.weather.radar.FallbackRadarProvider
import com.rossweather.weather.radar.RadarPalette
import com.rossweather.weather.radar.RadarSource
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class RadarTest {
    private val json = Json { ignoreUnknownKeys = true }

    private class FakeHttp(
        val texts: Map<String, String> = emptyMap(),
        val rendered: (String) -> Boolean = { true },
        val fail: Boolean = false,
    ) : RadarHttp {
        val probed = mutableListOf<String>()
        override suspend fun getText(url: String): String {
            if (fail) throw IOException("offline")
            return texts.entries.first { url.startsWith(it.key) }.value
        }
        override suspend fun isRendered(url: String): Boolean {
            probed += url
            return rendered(url)
        }
    }

    // 2026-12-18T11:55:00Z
    private val latest = 1797594900000L
    private val dpcLatest = """{"total":1,"lastProducts":[{"productType":"SRI","time":$latest,"period":"PT5M"}]}"""

    @Test fun dpcSkipsFramesNotYetRendered() = runBlocking {
        // L'ultimo istante (11:55) non è ancora disegnato: si parte dalle 11:50.
        val http = FakeHttp(
            texts = mapOf("https://radar-api.protezionecivile.it" to dpcLatest),
            rendered = { !it.contains("time=2026-12-18T11:55:00.000Z") },
        )
        val r = DpcRadarProvider(http, json).loadFrames()
        assertEquals(RadarSource.DPC, r.source)
        assertEquals(13, r.frames.size)
        assertEquals(latest - 5 * 60_000, r.frames.last().timeMillis)
        assertEquals(r.frames.last().timeMillis - 120 * 60_000, r.frames.first().timeMillis)
        assertTrue(r.frames.last().tileUrl.contains("time=2026-12-18T11:50:00.000Z"))
        assertTrue(r.frames.last().tileUrl.contains("bbox={bbox-epsg-3857}"))
        assertEquals(2, http.probed.size)
    }

    @Test(expected = IllegalStateException::class)
    fun dpcFailsWhenNothingRendered(): Unit = runBlocking {
        val http = FakeHttp(texts = mapOf("https://radar-api.protezionecivile.it" to dpcLatest), rendered = { false })
        DpcRadarProvider(http, json).loadFrames()
    }

    private val rainViewerJson = """
        {"version":"2.0","generated":1797595222,"host":"https://tilecache.rainviewer.com",
         "radar":{"past":[{"time":1797588000,"path":"/v2/radar/5a924a1ce50c"},{"time":1797588600,"path":"/v2/radar/e8a41f94e007"}]},
         "satellite":{}}
    """

    @Test fun rainViewerParsesFrames() = runBlocking {
        val r = RainViewerProvider(FakeHttp(texts = mapOf(RainViewerProvider.MAPS_URL to rainViewerJson)), json).loadFrames()
        assertEquals(2, r.frames.size)
        assertEquals(1797588600000L, r.frames.last().timeMillis)
        assertEquals("https://tilecache.rainviewer.com/v2/radar/e8a41f94e007/256/{z}/{x}/{y}/2/1_1.png", r.frames.last().tileUrl)
    }

    @Test fun fallbackWhenPrimaryFails() = runBlocking {
        val dpc = DpcRadarProvider(FakeHttp(fail = true), json)
        val rv = RainViewerProvider(FakeHttp(texts = mapOf(RainViewerProvider.MAPS_URL to rainViewerJson)), json)
        assertEquals(RadarSource.RAINVIEWER, FallbackRadarProvider(dpc, rv).loadFrames().source)
    }

    private fun argb(a: Int, r: Int, g: Int, b: Int) = (a shl 24) or (r shl 16) or (g shl 8) or b
    private fun rgb(c: Int) = c and 0xFFFFFF

    @Test fun dpcPalette() {
        assertEquals(0, RadarPalette.recolorDpc(0))
        assertEquals(0, RadarPalette.recolorDpc(argb(51, 0, 0, 0))) // maschera di copertura
        assertEquals(rgb(RadarPalette.LIGHT), rgb(RadarPalette.recolorDpc(argb(80, 0, 253, 248))))
        assertEquals(rgb(RadarPalette.MODERATE), rgb(RadarPalette.recolorDpc(argb(179, 0, 250, 104))))
        assertEquals(rgb(RadarPalette.HEAVY), rgb(RadarPalette.recolorDpc(argb(200, 250, 200, 0))))
        // Più opaco il ciano sorgente, più opaco il risultato (fino a un tetto).
        assertTrue(RadarPalette.recolorDpc(argb(20, 0, 255, 246)) ushr 24 < RadarPalette.recolorDpc(argb(120, 0, 253, 248)) ushr 24)
    }

    @Test fun rainViewerPalette() {
        assertEquals(0, RadarPalette.recolorRainViewer(argb(0x49, 0x82, 0x7b, 0x69))) // 0 dBZ
        assertEquals(rgb(RadarPalette.LIGHT), rgb(RadarPalette.recolorRainViewer(argb(255, 0x00, 0xa3, 0xe0)))) // 20
        assertEquals(rgb(RadarPalette.MODERATE), rgb(RadarPalette.recolorRainViewer(argb(255, 0xff, 0xee, 0x00)))) // 35
        assertEquals(rgb(RadarPalette.HEAVY), rgb(RadarPalette.recolorRainViewer(argb(255, 0xc1, 0x00, 0x00)))) // 50
    }
}
