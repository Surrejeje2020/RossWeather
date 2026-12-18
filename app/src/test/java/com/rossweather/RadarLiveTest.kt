package com.rossweather

import com.rossweather.data.radar.DpcRadarProvider
import com.rossweather.data.radar.RadarHttp
import com.rossweather.data.radar.RainViewerProvider
import com.rossweather.weather.radar.RadarPalette
import com.rossweather.weather.radar.RadarSource
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.File
import java.net.URI
import javax.imageio.ImageIO
import kotlin.math.asinh
import kotlin.math.floor
import kotlin.math.tan

/**
 * Prova dal vivo contro le API vere: disattivata di default.
 * Avvio: RADAR_LIVE=1 ./gradlew :app:testDebugUnitTest --tests '*RadarLiveTest*'
 * Scrive in app/build/radar-live/ i tile di Torino originali e ricolorati.
 */
class RadarLiveTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val out = File("build/radar-live").apply { mkdirs() }

    private object JvmHttp : RadarHttp {
        override suspend fun getText(url: String) = URI(url).toURL().readText()
        override suspend fun isRendered(url: String): Boolean {
            val img = ImageIO.read(URI(url).toURL()) ?: return false
            for (y in 0 until img.height) for (x in 0 until img.width) if ((img.getRGB(x, y) ushr 24) != 0) return true
            return false
        }
    }

    private fun live() = assumeTrue(System.getenv("RADAR_LIVE") == "1")

    /** Tile z/x/y che contiene Torino e il suo bbox in EPSG:3857. */
    private fun torino(z: Int): Triple<Int, Int, String> {
        val lat = 45.0703; val lon = 7.6869; val n = 1 shl z
        val x = floor((lon + 180) / 360 * n).toInt()
        val y = floor((1 - asinh(tan(Math.toRadians(lat))) / Math.PI) / 2 * n).toInt()
        val r = 20037508.342789244; val s = 2 * r / n
        return Triple(x, y, "${-r + x * s},${r - (y + 1) * s},${-r + (x + 1) * s},${r - y * s}")
    }

    private fun saveBoth(name: String, url: String, source: RadarSource) {
        val img = ImageIO.read(URI(url).toURL())
        ImageIO.write(img, "png", File(out, "$name-orig.png"))
        val argb = BufferedImage(img.width, img.height, BufferedImage.TYPE_INT_ARGB)
        val px = img.getRGB(0, 0, img.width, img.height, null, 0, img.width)
        RadarPalette.recolor(source, px)
        argb.setRGB(0, 0, img.width, img.height, px, 0, img.width)
        ImageIO.write(argb, "png", File(out, "$name-app.png"))
        println("$name: ${File(out, "$name-app.png").absolutePath}")
    }

    @Test fun dpc() = runBlocking {
        live()
        val r = DpcRadarProvider(JvmHttp, json).loadFrames()
        println("DPC: ${r.frames.size} fotogrammi, ${DpcRadarProvider.formatTime(r.frames.first().timeMillis)} → ${DpcRadarProvider.formatTime(r.frames.last().timeMillis)}")
        for (z in listOf(6, 8)) {
            val (_, _, bbox) = torino(z)
            r.frames.forEachIndexed { i, f ->
                if (i % 6 == 0 || i == r.frames.lastIndex) saveBoth("dpc-z$z-f$i", f.tileUrl.replace("{bbox-epsg-3857}", bbox), RadarSource.DPC)
            }
        }
    }

    @Test fun rainViewer() = runBlocking {
        live()
        val r = RainViewerProvider(JvmHttp, json).loadFrames()
        println("RainViewer: ${r.frames.size} fotogrammi")
        val (x, y, _) = torino(6)
        saveBoth("rv-z6", r.frames.last().tileUrl.replace("{z}", "6").replace("{x}", "$x").replace("{y}", "$y"), RadarSource.RAINVIEWER)
    }
}
