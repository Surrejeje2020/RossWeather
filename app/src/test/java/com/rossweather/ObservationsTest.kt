package com.rossweather

import com.rossweather.observations.ObsKey
import com.rossweather.observations.ObsParam
import com.rossweather.observations.ObsSeries
import com.rossweather.observations.Observations
import com.rossweather.ui.observations.ObservationsPresenter
import com.rossweather.weather.TemperatureUnit
import com.rossweather.weather.UnitPrefs
import com.rossweather.weather.Units
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant

class ObservationsTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val stations = Observations.parseStations(File("src/main/assets/weather_stations.json").readText(), json)
    private val now = Instant.parse("2026-12-20T20:50:00Z").toEpochMilli()

    private fun load(file: String, path: String): ObsSeries {
        val text = javaClass.classLoader!!.getResourceAsStream("arpa_obs/$file")!!.bufferedReader().readText()
        return Observations.parse(json.parseToJsonElement(text) as JsonObject, path, 0L)!!
    }

    private val giardini = "001272907"
    private val consolata = "001272906"
    private val series = mapOf(
        ObsKey(giardini, ObsParam.TEMPERATURE).id to load("giardini_terma.json", "terma"),
        ObsKey(giardini, ObsParam.HUMIDITY).id to load("giardini_igro.json", "igro"),
        ObsKey(giardini, ObsParam.RAIN).id to load("giardini_pluv_hh.json", "pluv_hh"),
        ObsKey(consolata, ObsParam.WIND).id to load("consolata_velv.json", "velv"),
        ObsKey(consolata, ObsParam.GUST).id to load("consolata_velr.json", "velr"),
        ObsKey(consolata, ObsParam.DIRECTION).id to load("consolata_dirv.json", "dirv"),
    )

    @After fun reset() = Units.set(UnitPrefs())

    @Test fun pickInTorino() {
        assertEquals(301, stations.size)
        val p = Observations.pick(stations, 45.0703, 7.6869, 239.0)
        assertEquals(giardini, p.temperature!!.id)
        assertEquals(giardini, p.humidity!!.id)
        assertEquals(giardini, p.rain!!.id)
        assertEquals(consolata, p.wind!!.id) // Giardini Reali non ha l'anemometro
        assertEquals(listOf("terma/$giardini", "igro/$giardini", "pluv_hh/$giardini", "velv/$consolata", "velr/$consolata", "dirv/$consolata"), p.keys.map { it.id })
    }

    @Test fun altitudeMatters() {
        // Sestriere (2035 m): niente stazioni di fondovalle, anche se vicine.
        val p = Observations.pick(stations, 44.958, 6.879, 2035.0)
        listOfNotNull(p.temperature, p.rain, p.wind).forEach { assertTrue(it.name, kotlin.math.abs(it.alt!! - 2035.0) <= Observations.MAX_ALT_DIFF_M) }
        assertTrue(Observations.pick(stations, 41.9, 12.5, 20.0).isEmpty) // Roma
    }

    @Test fun parsesAndSums() {
        val t = series["terma/$giardini"]!!
        assertEquals("2026-12-20T20:00", t.times.last())
        val rain = series["pluv_hh/$giardini"]!!
        val week = Observations.rainSum(rain, rain.instant(0).minusSeconds(3600), rain.instant(rain.times.lastIndex))
        println("rain week $week")
        assertTrue(week!! > 15.0)
        assertEquals("N", Observations.compass(350.0))
        assertEquals("NE", Observations.compass(66.0))
        assertEquals("SW", Observations.compass(225.0))
    }

    @Test fun presentsCard() {
        val pick = Observations.pick(stations, 45.0703, 7.6869, 239.0)
        val ui = ObservationsPresenter.present(pick, series, now)!!
        println(ui)
        assertEquals("Measured now: 7.6° at Torino Giardini Reali", ui.heroLine)
        assertEquals("Measured at Torino Giardini Reali", ui.title)
        assertEquals("Updated 21:00", ui.updated) // 20:00 UTC
        assertEquals("Wind from Torino Via della Consolata", ui.note)
        val labels = ui.details.map { it.first }
        assertEquals(listOf("Temperature", "Today low / high", "Humidity", "Rain last hour", "Rain today", "Rain last 24 h", "Wind", "Gusts"), labels)

        Units.set(UnitPrefs(temperature = TemperatureUnit.FAHRENHEIT))
        assertTrue(ObservationsPresenter.present(pick, series, now)!!.heroLine!!.contains("45.7°"))
    }

    @Test fun staleDataIsHidden() {
        val pick = Observations.pick(stations, 45.0703, 7.6869, 239.0)
        assertNull(ObservationsPresenter.present(pick, series, now + 4 * 3600_000L))
        assertNull(ObservationsPresenter.present(null, series, now))
        assertNotNull(ObservationsPresenter.present(pick, series, now + 2 * 3600_000L))
    }
}
