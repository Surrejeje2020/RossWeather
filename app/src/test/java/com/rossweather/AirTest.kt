package com.rossweather

import com.rossweather.data.remote.AirQualityParser
import com.rossweather.ui.air.AirPresenter
import com.rossweather.weather.AirHour
import com.rossweather.weather.AirQuality
import com.rossweather.weather.AqiLevel
import com.rossweather.weather.Pollen
import com.rossweather.weather.PollenLevel
import com.rossweather.weather.Pollutant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class AirTest {
    private fun load(n: String) = Json.parseToJsonElement(javaClass.classLoader!!.getResource(n)!!.readText()) as JsonObject
    private val fetched = 1_000_000L
    private val air = AirQualityParser.parse(load("torino_air.json"), fetched)
    private val now = LocalDateTime.parse("2026-12-20T09:30")

    @Test fun parsesRealResponse() {
        assertTrue(air.hourly.size in 100..120)
        val h9 = air.hourly.first { it.time == "2026-12-20T09:00" }
        assertEquals(44, h9.aqi)
        assertEquals(Pollutant.NO2, AirPresenter.mainPollutant(h9))
        assertTrue(h9.pollen.isNotEmpty()) // a dicembre tutti zero, ma presenti
        // Ultima ora con dati, niente code vuote.
        assertNotNull(air.hourly.last().aqi ?: air.hourly.last().pollen.values.firstOrNull())
    }

    @Test fun todayCard() {
        val ui = AirPresenter.present(air, now, fetched)!!
        println(ui)
        assertEquals(44, ui.index)
        assertEquals(AqiLevel.MODERATE, ui.level)
        assertEquals("Moderate air quality", ui.title)
        assertEquals("Main pollutant: nitrogen dioxide", ui.subtitle)
        assertEquals(24, ui.next24h.size)
        assertEquals(listOf("PM2.5", "PM10", "NO₂", "Ozone"), ui.pollutants.map { it.first })
        assertTrue(ui.pollen.isEmpty())
        assertEquals("No pollen in the air today", ui.pollenNote)
        assertEquals("Poor from around 20:00 (PM2.5)", ui.outlook)
    }

    @Test fun staleOrMissingDataHidden() {
        assertNull(AirPresenter.present(null, now, fetched))
        assertNull(AirPresenter.present(air, now, fetched + 7 * 3600_000L))
        assertNull(AirPresenter.present(air, LocalDateTime.parse("2027-01-10T10:00"), fetched))
    }

    @Test fun dayDetail() {
        val d = AirPresenter.day(air, "2026-12-21", fetched)!!
        println(d)
        assertTrue(d.text.startsWith("Worst around"))
        assertNull(AirPresenter.day(air, "2026-12-30", fetched))
    }

    @Test fun levelsAndPollen() {
        assertEquals(AqiLevel.GOOD, AqiLevel.of(20))
        assertEquals(AqiLevel.FAIR, AqiLevel.of(21))
        assertEquals(AqiLevel.EXTREMELY_POOR, AqiLevel.of(150))
        assertNull(Pollen.GRASS.level(0.4))
        assertEquals(PollenLevel.LOW, Pollen.GRASS.level(3.0))
        assertEquals(PollenLevel.HIGH, Pollen.GRASS.level(25.0))
        assertEquals(PollenLevel.MODERATE, Pollen.BIRCH.level(25.0))

        val spring = AirQuality(fetched, (0..23).map { h ->
            AirHour(String.format("2026-04-20T%02d:00", h), 30, pollen = mapOf(Pollen.BIRCH to 120.0, Pollen.GRASS to 2.0, Pollen.OLIVE to 0.2))
        })
        val ui = AirPresenter.present(spring, LocalDateTime.parse("2026-04-20T10:00"), fetched)!!
        assertEquals(listOf(Pollen.BIRCH, Pollen.GRASS), ui.pollen.map { it.pollen })
        assertEquals(PollenLevel.HIGH, ui.pollen.first().level)
        assertEquals("No worse for the rest of the day", ui.outlook)

        val outside = AirQuality(fetched, (0..23).map { h -> AirHour(String.format("2026-04-20T%02d:00", h), if (h < 18) 25 else 65, aqiPm25 = 65) })
        val o = AirPresenter.present(outside, LocalDateTime.parse("2026-04-20T10:00"), fetched)!!
        assertEquals("No pollen forecast for this place", o.pollenNote)
        assertEquals("Poor from around 18:00 (PM2.5)", o.outlook)
    }
}
