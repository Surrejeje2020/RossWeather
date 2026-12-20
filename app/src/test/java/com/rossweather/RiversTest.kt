package com.rossweather

import com.rossweather.rivers.RiverLevel
import com.rossweather.rivers.RiverReading
import com.rossweather.rivers.RiverTrend
import com.rossweather.rivers.Rivers
import com.rossweather.ui.rivers.RiversPresenter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant

class RiversTest {
    private val json = Json { ignoreUnknownKeys = true }
    private fun text(n: String) = javaClass.classLoader!!.getResourceAsStream(n)!!.bufferedReader().readText()
    private val murazzi = Rivers.parse(json.parseToJsonElement(text("arpa_torino_murazzi.json")) as JsonObject, 0L)!!
    private val stations = Rivers.parseStations(File("src/main/assets/river_stations.json").readText(), json)
    private val now = Instant.parse("2026-12-20T09:50:00Z").toEpochMilli()

    @Test fun parsesStation() {
        assertEquals("001272703", murazzi.stationId)
        assertEquals(2.9, murazzi.preAlert!!, 1e-9)
        assertEquals(3.7, murazzi.warning!!, 1e-9)
        assertEquals(5.0, murazzi.danger!!, 1e-9)
        assertEquals(154, murazzi.times.size)
        assertEquals("2026-12-20T09:00", murazzi.times.last())
        assertEquals(0.34f, murazzi.values.last()!!, 1e-6f)
        assertEquals(Instant.parse("2026-12-20T09:00:00Z"), murazzi.instant(murazzi.times.lastIndex))
    }

    @Test fun stationsNearTorino() {
        assertEquals(115, stations.size)
        val near = Rivers.near(stations, 45.0703, 7.6869)
        println(near.map { "${it.first.river} ${it.first.place} ${"%.1f".format(it.second)}" })
        assertEquals("001272703", near.first().first.id)
        assertTrue(near.size <= Rivers.MAX)
        assertTrue(Rivers.near(stations, 41.9, 12.5).isEmpty()) // Roma
        assertTrue(Rivers.inPiedmont("Piem-L"))
        assertTrue(!Rivers.inPiedmont("Lomb-A") && !Rivers.inPiedmont(null))
    }

    @Test fun levelsAndTrend() {
        assertEquals(RiverLevel.NORMAL, Rivers.level(0.34, murazzi))
        assertEquals(RiverLevel.PRE_ALERT, Rivers.level(2.9, murazzi))
        assertEquals(RiverLevel.WARNING, Rivers.level(4.0, murazzi))
        assertEquals(RiverLevel.DANGER, Rivers.level(5.2, murazzi))
        // Il segnale oscilla di ±10 cm ma la media è piatta.
        assertEquals(RiverTrend.STEADY, Rivers.trend(murazzi))
        assertEquals(RiverTrend.RISING, Rivers.trend(flood(murazzi, rise = 0.25)))
        assertTrue(!Rivers.isStale(murazzi, now))
        assertTrue(Rivers.isStale(murazzi, now + 7 * 3600_000L))
    }

    @Test fun rowAndDetail() {
        val s = stations.first { it.id == murazzi.stationId }
        val row = RiversPresenter.row(s, 1.4, murazzi, now)
        println(row)
        assertEquals("Po", row.river)
        assertEquals("Torino Murazzi · 1 km", row.place)
        assertEquals("0.34 m", row.level)
        assertEquals(RiverLevel.NORMAL, row.status)
        assertEquals("Updated 10:00", row.updated) // 09:00 UTC = 10:00 in Italia
        assertEquals(RiverTrend.STEADY, row.trend)
        assertEquals(24, row.spark.size)
        val d = RiversPresenter.detail(s, 1.4, murazzi, now)
        println(d.thresholds); println(d.margin); println(d.chart!!.yTicks); println(d.chart!!.xLabels)
        assertEquals("2.56 m below the pre-alert level", d.margin)
        assertEquals(listOf(0.0, 1.0, 2.0, 3.0, 4.0, 5.0), d.chart!!.yTicks)
        assertEquals(23 to "Tue 15", d.chart!!.xLabels.first()) // 00:00 del 15 in Italia = 23:00 UTC del 14

        val stale = RiversPresenter.row(s, 1.4, murazzi, now + 3 * 86_400_000L)
        assertEquals("—", stale.level); assertNull(stale.status)
        assertEquals("No data since 20 December", stale.updated)
    }

    @Test fun notices() {
        val s = stations.filter { it.id == murazzi.stationId }
        assertTrue(RiversPresenter.notices(s, mapOf(murazzi.stationId to murazzi), RiverLevel.WARNING, now).isEmpty())
        val high = flood(murazzi, rise = 3.6)
        val n = RiversPresenter.notices(s, mapOf(high.stationId to high), RiverLevel.WARNING, now).single()
        println(n)
        assertEquals(RiverLevel.WARNING, n.level)
        assertEquals("2026-12-20|001272703|WARNING", n.key)
        assertTrue(n.title, n.title.startsWith("Po at Torino Murazzi: warning level"))
        assertTrue(n.text, n.text.contains("and rising") && n.text.contains("Danger level is 5.0 m"))
        // Con soglia minima "pericolo" non si notifica la guardia.
        assertTrue(RiversPresenter.notices(s, mapOf(high.stationId to high), RiverLevel.DANGER, now).isEmpty())
    }

    /** Ultime 6 ore alzate di [rise] metri: una piena che sale. */
    private fun flood(r: RiverReading, rise: Double): RiverReading {
        val n = r.values.size
        return r.copy(values = r.values.mapIndexed { i, v -> if (i >= n - 6 && v != null) (v + rise).toFloat() else v })
    }
}
