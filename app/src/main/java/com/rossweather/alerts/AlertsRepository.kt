package com.rossweather.alerts

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** Dove salvare l'ultimo bollettino (DataStore nell'app, in memoria nei test). */
interface BulletinStore {
    val bulletinJson: Flow<String?>
    suspend fun setBulletinJson(json: String)
}

/**
 * Bollettino di criticità nazionale della Protezione Civile, dal repository pubblico su GitHub
 * (pcm-dpc/DPC-Bollettini-Criticita-Idrogeologica-Idraulica, CC BY 4.0). Esce ogni giorno entro le 16,
 * a volte con correzioni in serata.
 *
 * 1. API di GitHub: ultimo commit che tocca files/xml (senza token: 60 richieste l'ora, ne bastano poche al giorno).
 * 2. Se il commit è lo stesso dell'ultima volta, fine.
 * 3. Altrimenti si scarica lo zip del bollettino (circa 5 KB) e si legge il CAP.
 */
class AlertsRepository(
    private val http: OkHttpClient,
    private val json: Json,
    private val store: BulletinStore,
    private val zonesLoader: () -> AlertZones,
    private val apiBase: String = "https://api.github.com/repos/$REPO",
    private val rawBase: String = "https://raw.githubusercontent.com/$REPO",
) {
    val zones: AlertZones by lazy(zonesLoader)

    val bulletin: Flow<Bulletin?> = store.bulletinJson.map { text ->
        text?.let { runCatching { json.decodeFromString(Bulletin.serializer(), it) }.getOrNull() }
    }

    /** Scarica il bollettino se ne è uscito uno nuovo; restituisce l'ultimo disponibile. */
    suspend fun refresh(current: Bulletin?): Bulletin = withContext(Dispatchers.IO) {
        val commits = json.parseToJsonElement(get("$apiBase/commits?path=files/xml&per_page=1").decodeToString()).jsonArray
        val sha = commits.firstOrNull()?.jsonObject?.get("sha")?.jsonPrimitive?.content
            ?: throw IOException("No bulletin commit")
        if (current != null && current.sha == sha) return@withContext current
        val files = json.parseToJsonElement(get("$apiBase/commits/$sha").decodeToString())
            .jsonObject["files"]?.jsonArray.orEmpty()
            .mapNotNull { it.jsonObject["filename"]?.jsonPrimitive?.content }
        val zip = files.filter { ZIP.matches(it) }.maxOrNull() ?: throw IOException("No bulletin file in commit $sha")
        val bulletin = CapParser.fromZip(get("$rawBase/$sha/$zip"), sha)
        store.setBulletinJson(json.encodeToString(Bulletin.serializer(), bulletin))
        bulletin
    }

    fun alertsAt(bulletin: Bulletin, lat: Double, lon: Double): LocationAlerts? =
        zones.zoneAt(lat, lon)?.let { AlertMatcher.forZone(bulletin, it) }

    private fun get(url: String): ByteArray {
        val request = Request.Builder().url(url)
            .header("Accept", if (url.startsWith(apiBase)) "application/vnd.github+json" else "*/*")
            .build()
        http.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code} for $url")
            return r.body.bytes()
        }
    }

    companion object {
        const val REPO = "pcm-dpc/DPC-Bollettini-Criticita-Idrogeologica-Idraulica"
        private val ZIP = Regex("""files/xml/\d{8}_\d{4}\.zip""")
    }
}
