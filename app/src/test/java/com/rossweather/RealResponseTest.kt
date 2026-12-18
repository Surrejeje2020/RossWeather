package com.rossweather

import com.rossweather.data.remote.OpenMeteoParser
import com.rossweather.ui.today.TodayPresenter
import com.rossweather.weather.Forecast
import com.rossweather.weather.WeatherModel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** Risposte reali di Open-Meteo per Torino (18/12/2026), salvate come fixture. */
class RealResponseTest {
    private fun load(name: String) =
        Json.parseToJsonElement(javaClass.classLoader!!.getResource(name)!!.readText()) as JsonObject

    private val forecast = OpenMeteoParser.parse(load("torino_main.json"), load("torino_multi.json"), WeatherModel.entries, 0L)

    @Test fun allFourModelsPresent() {
        assertEquals(WeatherModel.entries.toList(), forecast.models.map { it.model })
        assertEquals(14, forecast.daily.size)
        assertEquals(336, forecast.hourly.size)
    }

    @Test fun presentsWithoutCrashing() {
        val ui = TodayPresenter.present(forecast, LocalDateTime.parse("2026-12-18T12:50"))
        assertEquals(48, ui.hours.size)
        assertEquals(14, ui.days.size)
        assertEquals(8, ui.rain.bars.size)
        // Oltre l'orizzonte di Météo-France e ICON restano almeno due modelli (ECMWF, GFS).
        assertTrue(ui.days.all { it.reliability != null })
    }

    @Test fun cacheRoundTrip() {
        val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
        val text = json.encodeToString(Forecast.serializer(), forecast)
        assertEquals(forecast, json.decodeFromString(Forecast.serializer(), text))
    }
}
