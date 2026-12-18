package com.rossweather.data.radar

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.rossweather.weather.radar.RadarPalette
import com.rossweather.weather.radar.RadarSource
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.ByteArrayOutputStream

/**
 * Interceptor del client HTTP di MapLibre: ricolora i tile radar nella palette dell'app
 * prima che arrivino alla mappa (e alla sua cache). Le altre richieste passano intatte.
 */
class RadarRecolorInterceptor : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)
        val url = request.url
        val source = when {
            url.host == RainViewerProvider.TILE_HOST && url.encodedPath.endsWith(".png") -> RadarSource.RAINVIEWER
            url.toString().startsWith(DpcRadarProvider.WMS) && url.queryParameter("request") == "GetMap" -> RadarSource.DPC
            else -> null
        }
        if (source == null || !response.isSuccessful) return response

        val bytes = response.body.bytes()
        val recolored = runCatching { recolor(bytes, source) }.getOrNull() ?: bytes
        return response.newBuilder()
            .body(recolored.toResponseBody("image/png".toMediaType()))
            .removeHeader("Content-Length")
            .build()
    }

    private fun recolor(bytes: ByteArray, source: RadarSource): ByteArray? {
        val opts = BitmapFactory.Options().apply {
            inMutable = true
            inPremultiplied = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        try {
            val px = IntArray(bmp.width * bmp.height)
            bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            RadarPalette.recolor(source, px)
            bmp.setPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            val out = ByteArrayOutputStream(bytes.size)
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            return out.toByteArray()
        } finally {
            bmp.recycle()
        }
    }
}
