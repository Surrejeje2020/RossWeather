package com.rossweather

import com.rossweather.data.remote.OpenMeteoParser
import com.rossweather.notify.MorningSummary
import com.rossweather.notify.NotificationScheduler
import com.rossweather.notify.RainCheck
import com.rossweather.weather.MinutelyPoint
import com.rossweather.weather.WeatherModel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime

class NotificationsTest {
    private fun load(n: String) = Json.parseToJsonElement(javaClass.classLoader!!.getResource(n)!!.readText()) as JsonObject
    private val forecast = OpenMeteoParser.parse(load("torino_main.json"), load("torino_multi.json"), WeatherModel.entries, 0L)
    private val now = LocalDateTime.parse("2026-12-18T12:50")

    private fun slots(vararg mm: Double) =
        mm.mapIndexed { i, v -> MinutelyPoint(now.withMinute(45).plusMinutes(15L * i).toString(), v) }

    @Test fun rainOnset() {
        // Asciutto ora, pioggia dal terzo quarto d'ora (tra 30 minuti).
        val n = RainCheck.check(forecast.copy(minutely15 = slots(0.0, 0.0, 0.3, 0.5, 0.4, 0.2, 0.0, 0.0)), now, "Turin")!!
        assertEquals("Light rain in about 30 min", n.title)
        assertEquals("Turin · 1.4 mm in the following hour", n.text)
        // Forte: 3 mm in 15 minuti = 12 mm/h.
        assertEquals("Heavy rain in about 15 min", RainCheck.check(forecast.copy(minutely15 = slots(0.0, 3.0)), now, "T")!!.title)
        // Piove già, oppure arriva oltre un'ora, oppure niente: nessuna notifica.
        assertNull(RainCheck.check(forecast.copy(minutely15 = slots(0.2, 0.3)), now, "T"))
        assertNull(RainCheck.check(forecast.copy(minutely15 = slots(0.0, 0.0, 0.0, 0.0, 0.0, 0.6)), now, "T"))
        assertNull(RainCheck.check(forecast, now, "T")) // dati reali: zeri
    }

    @Test fun rainNotificationRules() {
        val n = RainCheck.check(forecast.copy(minutely15 = slots(0.0, 0.4)), now, "T")
        val t = 1_000_000_000_000L
        val day = LocalTime.of(14, 0)
        assertTrue(RainCheck.shouldNotify(n, null, t, 10 * 60_000, day))
        assertFalse(RainCheck.shouldNotify(n, t - 2 * 3_600_000, t, 0, day)) // meno di 3 ore dall'ultima
        assertTrue(RainCheck.shouldNotify(n, t - 3 * 3_600_000, t, 0, day))
        assertFalse(RainCheck.shouldNotify(n, null, t, 60 * 60_000, day)) // dati vecchi
        assertFalse(RainCheck.shouldNotify(n, null, t, 0, LocalTime.of(23, 30))) // notte
        assertFalse(RainCheck.shouldNotify(n, null, t, 0, LocalTime.of(6, 59)))
        assertTrue(RainCheck.shouldNotify(n, null, t, 0, LocalTime.of(7, 0)))
        assertFalse(RainCheck.shouldNotify(null, null, t, 0, day))
    }

    @Test fun morningSummaryFromRealData() {
        val s = MorningSummary.build(forecast, LocalDateTime.parse("2026-12-18T07:30"), "Turin", null)!!
        println(s)
        assertEquals("Turin today: 5° to 7°", s.title)
        assertTrue(s.text, s.text.contains("Rain likely"))
        assertTrue(s.text, s.text.contains("Reliability: "))
        val withAlert = MorningSummary.build(forecast, LocalDateTime.parse("2026-12-18T07:30"), "Turin", "Yellow alert today: thunderstorms.")!!
        assertTrue(withAlert.text.startsWith("Yellow alert today: thunderstorms. "))
        assertNull(MorningSummary.build(forecast, LocalDateTime.parse("2027-02-01T07:30"), "Turin", null)) // giorno fuori dai dati
    }

    @Test fun summaryDelay() {
        assertEquals(Duration.ofMinutes(30), NotificationScheduler.delayUntil(LocalDateTime.parse("2026-12-19T07:00"), 450))
        assertEquals(Duration.ofHours(24).minusMinutes(30), NotificationScheduler.delayUntil(LocalDateTime.parse("2026-12-19T08:00"), 450))
        assertEquals(Duration.ofHours(24), NotificationScheduler.delayUntil(LocalDateTime.parse("2026-12-19T07:30"), 450))
    }
}
