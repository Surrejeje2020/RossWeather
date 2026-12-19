package com.rossweather

import com.rossweather.data.remote.OpenMeteoParser
import com.rossweather.ui.day.DayPresenter
import com.rossweather.weather.WeatherModel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class DayPresenterTest {
    private fun load(n: String) = Json.parseToJsonElement(javaClass.classLoader!!.getResource(n)!!.readText()) as JsonObject
    private val forecast = OpenMeteoParser.parse(load("torino_main.json"), load("torino_multi.json"), WeatherModel.entries, 0L)
    private val now = LocalDateTime.parse("2026-12-18T12:50")

    @Test fun todayStartsAtCurrentHour() {
        val ui = DayPresenter.present(forecast, "2026-12-18", now)!!
        println(ui)
        assertEquals("Today", ui.title)
        assertEquals("Friday 18 December", ui.subtitle)
        assertEquals("Now", ui.hours.first().label)
        assertEquals(12, ui.hours.size) // dalle 12 alle 23
        assertNull(ui.previous)
        assertEquals("2026-12-19", ui.next)
        assertNotNull(ui.reliability)
        assertTrue(ui.details.any { it.first == "Daylight" })
    }

    @Test fun laterDaysHaveAllHoursAndNavigation() {
        val tomorrow = DayPresenter.present(forecast, "2026-12-19", now)!!
        assertEquals("Tomorrow", tomorrow.title)
        assertEquals(24, tomorrow.hours.size)
        assertEquals("00:00", tomorrow.hours.first().label)
        assertEquals("2026-12-18", tomorrow.previous)

        val days = DayPresenter.days(forecast, now.toLocalDate())
        val last = DayPresenter.present(forecast, days.last(), now)!!
        assertNull(last.next)
        println("${last.title} ${last.subtitle} · ${last.reliability?.text} · ${last.rainLine}")
        assertEquals(24, last.hours.size)
    }

    @Test fun daylight() {
        assertEquals("8 h 49 min", DayPresenter.daylight("2026-12-18T08:05", "2026-12-18T16:54"))
        assertNull(DayPresenter.daylight(null, "2026-12-18T16:54"))
    }

    @Test fun unknownDay() = assertNull(DayPresenter.present(forecast, "2030-01-01", now))
}
