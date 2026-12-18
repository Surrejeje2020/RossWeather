package com.rossweather

import com.rossweather.data.remote.OpenMeteoParser
import com.rossweather.ui.today.TodayPresenter
import com.rossweather.weather.Reliability
import com.rossweather.weather.ReliabilityLevel
import com.rossweather.weather.WeatherModel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class OpenMeteoParserTest {

    private val main = Json.parseToJsonElement(
        """
        {"latitude":45.07,"longitude":7.69,"timezone":"Europe/Rome","utc_offset_seconds":3600,
         "current":{"time":"2026-12-18T11:00","temperature_2m":6.2,"apparent_temperature":3.9,
           "relative_humidity_2m":91,"is_day":1,"precipitation":0.0,"weather_code":45,
           "pressure_msl":1021.4,"wind_speed_10m":7.6,"wind_direction_10m":200,"wind_gusts_10m":14.0},
         "hourly":{"time":["2026-12-18T10:00","2026-12-18T11:00","2026-12-18T12:00"],
           "temperature_2m":[5.0,6.2,7.1],"precipitation_probability":[0,10,55],
           "precipitation":[0,0,0.4],"weather_code":[45,45,61],"is_day":[1,1,1],
           "wind_speed_10m":[5,7.6,8],"uv_index":[0.5,1.0,null]},
         "daily":{"time":["2026-12-18","2026-12-19"],"weather_code":[45,3],
           "temperature_2m_max":[9.0,8.0],"temperature_2m_min":[1.0,3.0],
           "precipitation_sum":[1.2,0],"precipitation_probability_max":[55,10],
           "sunrise":["2026-12-18T08:05","2026-12-19T08:06"],"sunset":["2026-12-18T16:42","2026-12-19T16:43"],
           "uv_index_max":[1.2,1.0]},
         "minutely_15":{"time":["2026-12-18T11:00","2026-12-18T11:15","2026-12-18T11:30","2026-12-18T11:45",
           "2026-12-18T12:00","2026-12-18T12:15","2026-12-18T12:30","2026-12-18T12:45"],
           "precipitation":[0,0,0.3,0.5,0.2,0,0,0]}}
        """,
    ) as JsonObject

    private val multi = Json.parseToJsonElement(
        """
        {"hourly":{"time":["2026-12-18T10:00","2026-12-18T11:00"],
           "temperature_2m_ecmwf_ifs":[5.0,6.0],"temperature_2m_icon_seamless":[5.5,6.5],
           "temperature_2m_gfs_seamless":[4.0,5.0],"temperature_2m_meteofrance_seamless":[null,null],
           "precipitation_ecmwf_ifs":[0,0]},
         "daily":{"time":["2026-12-18","2026-12-19"],
           "temperature_2m_max_ecmwf_ifs":[9.0,8.0],"temperature_2m_min_ecmwf_ifs":[1.0,3.0],
           "temperature_2m_max_icon_seamless":[9.5,10.0],"temperature_2m_min_icon_seamless":[1.5,3.0],
           "temperature_2m_max_gfs_seamless":[8.5,2.0],"temperature_2m_min_gfs_seamless":[0.5,0.0],
           "temperature_2m_max_meteofrance_seamless":[null,null],"temperature_2m_min_meteofrance_seamless":[null,null]}}
        """,
    ) as JsonObject

    private val forecast = OpenMeteoParser.parse(main, multi, WeatherModel.entries, 0L)

    @Test fun parsesCurrentAndSeries() {
        assertEquals(6.2, forecast.current.temperature, 0.0)
        assertEquals(45, forecast.current.weatherCode)
        assertEquals(3, forecast.hourly.size)
        assertNull(forecast.hourly[2].uvIndex)
        assertEquals(2, forecast.daily.size)
        assertEquals(8, forecast.minutely15.size)
    }

    @Test fun dropsModelsWithoutData() {
        assertEquals(listOf(WeatherModel.ECMWF, WeatherModel.ICON, WeatherModel.GFS), forecast.models.map { it.model })
    }

    @Test fun reliabilityFromSpread() {
        val today = Reliability.forDay(forecast.models, "2026-12-18")!!
        assertEquals(ReliabilityLevel.HIGH, today.level)
        assertEquals(3, today.modelCount)
        assertEquals(3, today.agreeingCount)
        val tomorrow = Reliability.forDay(forecast.models, "2026-12-19")!!
        assertEquals(ReliabilityLevel.LOW, tomorrow.level) // massime 2..10, minime 0..3: media 5,5 gradi
    }

    @Test fun presenterBuildsTodayScreen() {
        val ui = TodayPresenter.present(forecast, LocalDateTime.parse("2026-12-18T11:05"))
        assertEquals("6°", ui.temperature)
        assertEquals("Nebbia", ui.condition)
        assertEquals("Percepita 4° · Max 9° · Min 1°", ui.feelsLine)
        assertEquals("Affidabilità alta", ui.reliability.title)
        assertEquals("3 modelli su 3 concordi entro ±1,5°", ui.reliability.subtitle)
        assertEquals("Pioggia debole tra 30 min", ui.rain.title)
        assertEquals("0,8 mm in 1 h", ui.rain.amount)
        assertEquals("Ora", ui.hours.first().label)
        assertEquals(2, ui.hours.size) // dalle 11 in poi
        assertEquals(listOf("Oggi", "Sab"), ui.days.map { it.label })
        assertEquals(ReliabilityLevel.LOW, ui.days[1].reliability)
        assertTrue(ui.details.any { it.label == "Alba" && it.value == "08:05" })
    }

    @Test fun twoModelsNeverHigh() {
        val two = forecast.models.filter { it.model != WeatherModel.GFS }
        assertEquals(ReliabilityLevel.MEDIUM, Reliability.forDay(two, "2026-12-18")!!.level)
    }

    @Test fun compass() {
        assertEquals("N", TodayPresenter.compass(359.0))
        assertEquals("SO", TodayPresenter.compass(225.0))
        assertEquals("S", TodayPresenter.compass(200.0))
    }
}
