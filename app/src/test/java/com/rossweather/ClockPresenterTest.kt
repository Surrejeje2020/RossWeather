package com.rossweather

import com.rossweather.data.remote.OpenMeteoParser
import com.rossweather.weather.WeatherModel
import com.rossweather.widget.clock.ClockBackground
import com.rossweather.widget.clock.ClockPresenter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class ClockPresenterTest {
    private fun load(n: String) = Json.parseToJsonElement(javaClass.classLoader!!.getResource(n)!!.readText()) as JsonObject
    private val fetched = 1_766_058_300_000L
    private val f = OpenMeteoParser.parse(load("torino_main.json"), load("torino_multi.json"), WeatherModel.entries, fetched)

    @Test fun backgroundForEveryWmoCode() {
        val expected = mapOf(
            ClockBackground.CLEAR_DAY to listOf(0, 1),
            ClockBackground.CLOUDY to listOf(2, 3, 45, 48),
            ClockBackground.RAIN to listOf(51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82),
            ClockBackground.SNOW to listOf(71, 73, 75, 77, 85, 86),
            ClockBackground.THUNDERSTORM to listOf(95, 96, 99),
        )
        for ((bg, codes) in expected) for (c in codes) assertEquals("code $c", bg, ClockPresenter.background(c, night = false))
        assertEquals(ClockBackground.CLEAR_NIGHT, ClockPresenter.background(0, night = true))
        assertEquals(ClockBackground.RAIN, ClockPresenter.background(61, night = true)) // giorno/notte solo per il sereno
        assertEquals(ClockBackground.CLOUDY, ClockPresenter.background(0, night = null)) // alba e tramonto mancanti
        assertEquals(ClockBackground.CLOUDY, ClockPresenter.background(42, night = false)) // codice sconosciuto
    }

    @Test fun dayAndNightFromSunriseSunset() {
        // Torino 18/12: alba 08:02, tramonto 16:48.
        assertEquals(true, ClockPresenter.isNight(f, LocalDateTime.parse("2026-12-18T07:59")))
        assertEquals(false, ClockPresenter.isNight(f, LocalDateTime.parse("2026-12-18T08:02")))
        assertEquals(true, ClockPresenter.isNight(f, LocalDateTime.parse("2026-12-18T16:48")))
        assertNull(ClockPresenter.isNight(f, LocalDateTime.parse("2027-03-01T12:00")))
    }

    @Test fun presentsRealData() {
        val d = ClockPresenter.present(f, "Turin", LocalDateTime.parse("2026-12-18T12:50"), fetched + 10 * 60_000)
        assertEquals(ClockBackground.RAIN, d.background) // codice 61
        assertEquals("7°", d.temperature)
        assertEquals("Light rain", d.condition)
        assertEquals("5°", d.low)
        assertEquals("7°", d.high)
        assertEquals("15h 7° · 18h 6° · 21h 6°", d.forecast)
        assertNull(d.staleSince)
        // Dati di 3 ore prima: si dice, e temperatura e condizione vengono dalla previsione dell'ora.
        val old = ClockPresenter.present(f, "Turin", LocalDateTime.parse("2026-12-18T15:50"), fetched + 3 * 3_600_000)
        assertEquals(f.hourly.first { it.time == "2026-12-18T15:00" }.temperature?.let { "${Math.round(it)}°" }, old.temperature)
        assertEquals(true, old.staleSince != null)
    }

    @Test fun forecastSlots() {
        assertEquals("00h", ClockPresenter.forecast(f, LocalDateTime.parse("2026-12-18T22:48"))!!.take(3))
        assertEquals("12h", ClockPresenter.forecast(f, LocalDateTime.parse("2026-12-19T10:48"))!!.take(3))
        assertEquals("03h", ClockPresenter.forecast(f, LocalDateTime.parse("2026-12-19T00:00"))!!.take(3))
        assertNull(ClockPresenter.forecast(f, LocalDateTime.parse("2027-01-30T10:00"))) // oltre i dati
        assertNull(ClockPresenter.empty("Turin").temperature)
        assertEquals(ClockBackground.CLOUDY, ClockPresenter.empty(null).background)
    }
}
