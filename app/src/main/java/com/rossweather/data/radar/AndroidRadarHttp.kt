package com.rossweather.data.radar

import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

class AndroidRadarHttp(private val client: OkHttpClient) : RadarHttp {

    override suspend fun getText(url: String): String = withContext(Dispatchers.IO) {
        client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code} for $url")
            r.body.string()
        }
    }

    override suspend fun isRendered(url: String): Boolean = withContext(Dispatchers.IO) {
        val bytes = client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code} for $url")
            r.body.bytes()
        }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext false
        try {
            val px = IntArray(bmp.width * bmp.height)
            bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            px.any { (it ushr 24) != 0 }
        } finally {
            bmp.recycle()
        }
    }
}
