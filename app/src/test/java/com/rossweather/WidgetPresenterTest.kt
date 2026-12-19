package com.rossweather

import com.rossweather.data.remote.OpenMeteoParser
import com.rossweather.weather.MinutelyPoint
import com.rossweather.weather.WeatherModel
import com.rossweather.widget.WidgetPresenter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class WidgetPresenterTest {
    private fun load(n: String) = Json.parseToJsonElement(javaClass.classLoader!!.getResource(n)!!.readText()) as JsonObject
    private val base = OpenMeteoParser.parse(load("torino_main.json"), load("torino_multi.json"), WeatherModel.entries, 0L)
    private val now = LocalDateTime.parse("2026-12-18T12:50")
    private val fetched = 1_000_000_000_000L
    private val forecast = base.copy(fetchedAtMillis = fetched)

    @Test fun realData() {
        val w = WidgetPresenter.present(forecast, "Torino", now, fetched + 10 * 60_000)
        println(w)
        assertEquals("Torino", w.location)
        assertTrue(w.temperature.endsWith("°"))
        assertEquals("13", w.hours.first().label) // dall'ora successiva
        assertEquals(12, w.hours.size)
        assertNotNull(w.reliability)
        assertTrue(w.maxMin.startsWith("Max "))
        assertNull(w.staleNote)
    }

    @Test fun rainFromQuarterHours() {
        val slots = (0 until 8).map { i -> MinutelyPoint(now.withMinute(45).plusMinutes(15L * i).toString(), if (i >= 3) 0.4 else 0.0) }
        val w = WidgetPresenter.present(forecast.copy(minutely15 = slots), "T", now, fetched)
        assertEquals("Pioggia tra 45 min", w.rainLine)
        assertTrue(w.rainSoon)
        val drySlots = slots.map { it.copy(precipitationMm = 0.0) }
        // Dati reali: codice "pioggia debole", probabilità fino al 93%, ma 0,0 mm nei quarti d'ora.
        val possible = WidgetPresenter.present(forecast.copy(minutely15 = drySlots), "T", now, fetched)
        assertEquals("Pioggia possibile (93%)", possible.rainLine)
        assertTrue(possible.rainSoon)
        val dryHours = forecast.hourly.map { it.copy(precipitationProbability = 10.0) }
        val dry = WidgetPresenter.present(forecast.copy(minutely15 = drySlots, hourly = dryHours), "T", now, fetched)
        assertEquals("Niente pioggia in 2 h", dry.rainLine)
        assertFalse(dry.rainSoon)
    }

    @Test fun staleCacheUsesHourlyForecast() {
        // Cache di 5 ore fa: niente quarti d'ora utili, temperatura dall'ora corrente della previsione oraria.
        val later = now.plusHours(5)
        val w = WidgetPresenter.present(forecast, "T", later, fetched + 5 * 3_600_000L)
        val expected = forecast.hourly.first { it.time == later.withMinute(0).toString().substring(0, 16) }
        assertEquals("${Math.round(expected.temperature!!)}°", w.temperature)
        assertNotNull(w.staleNote)
        assertTrue(w.rainLine, w.rainLine.startsWith("Niente pioggia in 6 h") || w.rainLine.startsWith("Pioggia"))
    }
}
