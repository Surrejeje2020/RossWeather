package com.rossweather

import com.rossweather.alerts.AlertLevel
import com.rossweather.alerts.AlertMatcher
import com.rossweather.alerts.AlertZones
import com.rossweather.alerts.AlertsRepository
import com.rossweather.alerts.AlertsText
import com.rossweather.alerts.Bulletin
import com.rossweather.alerts.BulletinStore
import com.rossweather.alerts.CapParser
import com.rossweather.alerts.Hazard
import com.rossweather.alerts.ZoneAlert
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

class AlertsTest {
    private val zip = javaClass.classLoader!!.getResource("dpc_20250416_1524.zip")!!.readBytes()
    private val zones by lazy { AlertZones.parse(File("src/main/assets/alert_zones.json").readText()) }

    @Test fun zonesFromBundledAsset() {
        assertEquals(187, zones.zones.size)
        assertTrue(zones.zones.all { it.code != null })
        assertEquals("Piem-L", zones.zoneAt(45.07, 7.69)?.code) // Torino
        assertEquals("Piem-M", zones.zoneAt(44.70, 7.85)?.code) // Bra
        assertEquals("Lazi-D", zones.zoneAt(41.90, 12.50)?.code) // Roma
        assertEquals("Ligu-B", zones.zoneAt(44.41, 8.93)?.code) // Genova
        assertNull(zones.zoneAt(41.39, 2.17)) // Barcellona: fuori dall'Italia
        assertNull(zones.zoneAt(48.85, 2.35)) // Parigi
        // Sul mare, a meno di 3 km dalla costa semplificata: zona più vicina.
        assertNotNull(zones.zoneAt(44.395, 8.93))
    }

    @Test fun parsesRealCapBulletin() {
        val b = CapParser.fromZip(zip, "abc")
        assertEquals("DPC_BULLETIN_2025_04_16_106778", b.id)
        assertEquals("2025-04-16T15:20:00+02:00", b.sent)
        assertEquals(11, b.warnings.size)
        val red = b.warnings.single { it.level == AlertLevel.RED }
        assertEquals(Hazard.HYDROGEOLOGICAL, red.hazard)
        assertEquals("2025-04-17", red.date)
        assertTrue("Piem-B" in red.zoneCodes && "Piem-C" in red.zoneCodes)
        assertEquals(red.zoneCodes.size, red.zoneNames.size)
    }

    @Test fun alertsForTurinAndTexts() {
        val b = CapParser.fromZip(zip, "abc")
        val turin = AlertMatcher.forZone(b, zones.zoneAt(45.07, 7.69)!!)
        assertEquals("Pianura Torinese e Colline", turin.zoneName)
        assertEquals(
            listOf(ZoneAlert(Hazard.HYDRAULIC, AlertLevel.ORANGE), ZoneAlert(Hazard.HYDROGEOLOGICAL, AlertLevel.YELLOW)),
            turin.on("2025-04-16"),
        )
        val today = LocalDate.parse("2025-04-16")
        val n = AlertsText.notice(turin, "2025-04-17", today, AlertLevel.YELLOW)!!
        assertEquals("Orange alert tomorrow: river floods", n.title)
        assertEquals("Yellow: landslides and flash floods. Zone Pianura Torinese e Colline. Civil Protection bulletin.", n.text)
        // Con soglia arancione resta solo l'arancione; con soglia rossa niente.
        assertEquals("Zone Pianura Torinese e Colline. Civil Protection bulletin.", AlertsText.notice(turin, "2025-04-17", today, AlertLevel.ORANGE)!!.text)
        assertNull(AlertsText.notice(turin, "2025-04-17", today, AlertLevel.RED))
        assertEquals("Today · Orange · river floods", AlertsText.lines(turin, today).first().second)
        assertEquals("Orange alert today: river floods.", AlertsText.summaryLine(turin, today))

        // Valle Sesia (Piem-B): rosso domani.
        val sesia = AlertMatcher.forZone(b, zones.zones.single { it.code == "Piem-B" })
        assertEquals(AlertLevel.RED, sesia.on("2025-04-17").first().level)
        // Una zona senza allerte.
        val rome = AlertMatcher.forZone(b, zones.zoneAt(41.90, 12.50)!!)
        assertTrue(rome.on("2025-04-16").isEmpty())
    }

    @Test fun downloadsLatestBulletinOnlyWhenNew() = runBlocking {
        val server = MockWebServer().apply { start() }
        try {
            val sha = "1ebe5eeee9c9eb1d1b8215b5dde9183a2821282a"
            // Forma delle risposte dell'API di GitHub (commits e commit singolo), ridotta ai campi usati.
            server.enqueue(MockResponse.Builder().body("""[{"sha":"$sha","commit":{"message":"Published by DPC Github Pipeline"}}]""").build())
            server.enqueue(
                MockResponse.Builder().body(
                    """{"sha":"$sha","files":[{"filename":"files/20250416_1524.json"},{"filename":"files/xml/20250416_1524.zip"},
                    |{"filename":"files/pdf/20250416_1524.zip"},{"filename":"files/geojson/20250416_1524_today.json"}]}""".trimMargin(),
                ).build(),
            )
            server.enqueue(MockResponse.Builder().body(Buffer().write(zip)).build())
            val store = object : BulletinStore {
                override val bulletinJson = MutableStateFlow<String?>(null)
                override suspend fun setBulletinJson(json: String) { bulletinJson.value = json }
            }
            val json = Json { ignoreUnknownKeys = true }
            val repo = AlertsRepository(
                OkHttpClient(), json, store, { zones },
                apiBase = server.url("/api").toString().trimEnd('/'),
                rawBase = server.url("/raw").toString().trimEnd('/'),
            )
            val b = repo.refresh(null)
            assertEquals(11, b.warnings.size)
            assertEquals(sha, b.sha)
            assertEquals("/api/commits?path=files/xml&per_page=1", server.takeRequest().target)
            assertEquals("/api/commits/$sha", server.takeRequest().target)
            assertEquals("/raw/$sha/files/xml/20250416_1524.zip", server.takeRequest().target)
            assertEquals(b, json.decodeFromString(Bulletin.serializer(), store.bulletinJson.value!!))

            // Stesso commit: nessun nuovo download.
            server.enqueue(MockResponse.Builder().body("""[{"sha":"$sha"}]""").build())
            assertSame(b, repo.refresh(b))
            assertEquals(4, server.requestCount)
            assertEquals("Orange alert today: river floods.", AlertsText.summaryLine(repo.alertsAt(b, 45.07, 7.69), LocalDate.parse("2025-04-16")))
        } finally {
            server.close()
        }
    }
}
