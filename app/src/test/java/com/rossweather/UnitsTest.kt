package com.rossweather

import com.rossweather.data.remote.OpenMeteoParser
import com.rossweather.ui.common.deg
import com.rossweather.ui.common.degDelta
import com.rossweather.ui.common.rainText
import com.rossweather.ui.common.windText
import com.rossweather.ui.models.Horizon
import com.rossweather.ui.models.ModelsPresenter
import com.rossweather.ui.models.Variable
import com.rossweather.ui.today.TodayPresenter
import com.rossweather.weather.RainUnit
import com.rossweather.weather.TemperatureUnit
import com.rossweather.weather.UnitPrefs
import com.rossweather.weather.Units
import com.rossweather.weather.WeatherModel
import com.rossweather.weather.WindUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class UnitsTest {
    private fun load(n: String) = Json.parseToJsonElement(javaClass.classLoader!!.getResource(n)!!.readText()) as JsonObject
    private val forecast = OpenMeteoParser.parse(load("torino_main.json"), load("torino_multi.json"), WeatherModel.entries, 0L)
    private val now = LocalDateTime.parse("2026-12-18T12:50")

    @After fun reset() = Units.set(UnitPrefs())

    @Test fun metricByDefault() {
        assertEquals("°C · km/h · mm", Units.current.summary)
        assertEquals("6°", 6.4.deg())
        assertEquals("12 km/h", 12.2.windText())
        assertEquals("1.2 mm", 1.24.rainText())
        assertEquals("1.5°", 1.5.degDelta())
    }

    @Test fun imperialConversions() {
        Units.set(UnitPrefs(TemperatureUnit.FAHRENHEIT, WindUnit.MPH, RainUnit.INCH))
        assertEquals("°F · mph · in", Units.current.summary)
        assertEquals("32°", 0.0.deg())
        assertEquals("-4°", (-20.0).deg())
        assertEquals("2.7°", 1.5.degDelta())
        assertEquals("10 mph", 16.1.windText())
        assertEquals("0.10 in", 2.54.rainText())
        Units.set(UnitPrefs(wind = WindUnit.MS))
        assertEquals("10 m/s", 36.0.windText())
        Units.set(UnitPrefs(wind = WindUnit.KNOTS))
        assertEquals("10 kn", 18.52.windText())
    }

    @Test fun todayFollowsUnits() {
        val metric = TodayPresenter.present(forecast, now)
        Units.set(UnitPrefs(TemperatureUnit.FAHRENHEIT, WindUnit.MPH, RainUnit.INCH))
        val imperial = TodayPresenter.present(forecast, now)
        val c = forecast.current.temperature
        assertEquals("${Math.round(c * 9 / 5 + 32)}°", imperial.temperature)
        assertTrue(imperial.details.first().value, imperial.details.first().value.contains("mph"))
        assertTrue(metric.details.first().value.contains("km/h"))
        if (imperial.reliability.subtitle.contains("±")) assertTrue(imperial.reliability.subtitle.endsWith("±2.7°"))
    }

    @Test fun modelsChartInOtherUnits() {
        val c = ModelsPresenter.present(forecast, "Torino", Variable.TEMPERATURE, Horizon.HOURS_48, now, null)!!.chart
        Units.set(UnitPrefs(TemperatureUnit.FAHRENHEIT, WindUnit.MPH, RainUnit.INCH))
        val f = ModelsPresenter.present(forecast, "Torino", Variable.TEMPERATURE, Horizon.HOURS_48, now, null)!!.chart
        assertEquals(c.points.first().median!! * 9 / 5 + 32, f.points.first().median!!, 1e-9)
        assertTrue(f.yTicks.first() <= f.points.mapNotNull { it.min }.min())

        for (h in Horizon.entries) {
            val rain = ModelsPresenter.present(forecast, "Torino", Variable.RAIN, h, now, null)!!
            assertEquals(" in", rain.chart.unit)
            assertEquals(2, rain.chart.decimals)
            // Tacche tonde anche con valori piccoli in pollici: multipli esatti del passo.
            val step = rain.chart.yTicks[1] - rain.chart.yTicks[0]
            assertTrue(rain.chart.yTicks.toString(), rain.chart.yTicks.all { Math.abs(it / step - Math.round(it / step)) < 1e-6 })
            assertTrue(rain.chart.yTicks.last() >= rain.chart.points.mapNotNull { it.max ?: it.median }.maxOrNull() ?: 0.0)
            println("[$h] ticks=${rain.chart.yTicks} · ${rain.divergence.text} · ${rain.rows.first().rain}")
            assertTrue(rain.rows.all { it.rain == "—" || it.rain.endsWith(" in") })
        }
        val wind = ModelsPresenter.present(forecast, "Torino", Variable.WIND, Horizon.DAYS_14, now, null)!!
        assertEquals(" mph", wind.chart.unit)
    }
}
