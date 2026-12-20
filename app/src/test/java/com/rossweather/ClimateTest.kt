package com.rossweather

import com.rossweather.data.ClimateRepository
import com.rossweather.data.remote.DailySeriesParser
import com.rossweather.data.remote.OpenMeteoParser
import com.rossweather.ui.climate.ClimatePresenter
import com.rossweather.weather.Climate
import com.rossweather.weather.ClimateData
import com.rossweather.weather.TemperatureUnit
import com.rossweather.weather.UnitPrefs
import com.rossweather.weather.Units
import com.rossweather.weather.WeatherModel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.zip.GZIPInputStream

class ClimateTest {
    private fun text(n: String) = javaClass.classLoader!!.getResourceAsStream(n)!!.let { if (n.endsWith(".gz")) GZIPInputStream(it) else it }.bufferedReader().readText()
    private fun obj(n: String) = Json.parseToJsonElement(text(n)) as JsonObject
    private val archive = DailySeriesParser.parse(obj("torino_archive_1991_2025.json.gz"), 0L)!!
    private val recent = DailySeriesParser.parse(obj("torino_recent.json"), 0L)!!
    private val climate = ClimateData(archive, recent)
    private val forecast = OpenMeteoParser.parse(obj("torino_main.json"), obj("torino_multi.json"), WeatherModel.entries, 0L)

    @After fun reset() = Units.set(UnitPrefs())

    @Test fun parsesArchive() {
        assertEquals(LocalDate.parse("1991-01-01"), archive.start)
        assertEquals(LocalDate.parse("2025-12-31"), archive.endDate)
        assertEquals(LocalDate.parse("2026-12-14"), recent.endDate) // il giorno senza massima viene tolto
    }

    @Test fun normalsLookRight() {
        val dec = Climate.normal(archive, LocalDate.parse("2026-12-20"))!!
        val jul = Climate.normal(archive, LocalDate.parse("2026-07-15"))!!
        println("Dec 20 $dec\nJul 15 $jul")
        assertEquals(7.3, dec.maxMean, 0.3)
        assertEquals(0.8, dec.minMean, 0.3)
        assertEquals(29.1, jul.maxMean, 0.3)
        assertTrue(dec.maxP10 < dec.maxMean && dec.maxMean < dec.maxP90)
        assertNotNull(Climate.normal(archive, LocalDate.parse("2028-02-29")))
        val r = Climate.records(archive, LocalDate.parse("2026-12-20"))!!
        println(r)
        assertEquals(1991, r.since)
        assertEquals(2025, r.until)
        assertTrue(r.highest > dec.maxP90 && r.lowest < dec.minMean)
    }

    @Test fun todayAndDay() {
        val line = ClimatePresenter.todayLine(forecast, climate, LocalDate.parse("2026-12-18"))!!
        println(line)
        assertTrue(line, line.endsWith("for 18 December") || line.contains("for 18 December ("))
        val d = ClimatePresenter.day(forecast, climate, LocalDate.parse("2026-12-20"))!!
        println(d)
        assertTrue(d.normal.startsWith("Normal for 20 December: 7°"))
        assertTrue(d.records!!.startsWith("Records since 1991: "))
        assertNull(ClimatePresenter.todayLine(forecast, null, LocalDate.parse("2026-12-18")))

        Units.set(UnitPrefs(temperature = TemperatureUnit.FAHRENHEIT))
        assertTrue(ClimatePresenter.day(forecast, climate, LocalDate.parse("2026-12-20"))!!.normal.startsWith("Normal for 20 December: 45°"))
    }

    @Test fun monthScreen() {
        val ui = ClimatePresenter.month(null, climate, LocalDate.parse("2026-12-15"))!!
        println(ui.title); println(ui.summary); println(ui.rain); println(ui.rank); println(ui.tableTitle)
        ui.years.forEach { println("  $it") }
        assertEquals("December 2026", ui.title)
        assertEquals(31, ui.days.size)
        assertEquals(14, ui.days.count { it.observed != null })
        assertTrue(ui.days.all { it.p10 != null && it.p90 != null })
        assertNotNull(ui.summary); assertNotNull(ui.rain); assertNotNull(ui.rank)
        assertEquals("1–14 December in past years", ui.tableTitle)
        assertEquals(11, ui.years.size)
        assertTrue(ui.years.first().current)
        assertTrue(ui.yTicks.first() <= ui.days.mapNotNull { it.p10 }.min())

        // Il primo del mese: niente riepilogo, solo normali.
        val first = ClimatePresenter.month(null, climate, LocalDate.parse("2026-12-01"))!!
        assertNull(first.summary); assertNull(first.rank)
    }

    @Test fun appendNextYear() {
        val a = DailySeriesParser.parse(obj("torino_archive_1991_2025.json.gz"), 0L)!!
        val tail = a.copy(startDate = "2026-01-01", tMax = listOf(1f, 2f), tMin = listOf(0f, 0f), rain = listOf(0f, 1f))
        val merged = ClimateRepository.append(a, tail)
        assertEquals(LocalDate.parse("2026-01-02"), merged.endDate)
        assertEquals(a, ClimateRepository.append(a, tail.copy(startDate = "2026-02-01")))
    }
}
