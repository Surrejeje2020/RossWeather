package com.rossweather

import com.rossweather.data.remote.OpenMeteoParser
import com.rossweather.ui.models.ChartPoint
import com.rossweather.ui.models.Horizon
import com.rossweather.ui.models.ModelsPresenter
import com.rossweather.ui.models.Variable
import com.rossweather.weather.WeatherModel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class ModelsPresenterTest {
    private fun load(n: String) = Json.parseToJsonElement(javaClass.classLoader!!.getResource(n)!!.readText()) as JsonObject
    private val forecast = OpenMeteoParser.parse(load("torino_main.json"), load("torino_multi.json"), WeatherModel.entries, 0L)
    private val now = LocalDateTime.parse("2026-12-18T12:50")
    private val today = now.toLocalDate()

    @Test fun realDataAllCombinations() {
        for (v in Variable.entries) for (h in Horizon.entries) {
            val ui = ModelsPresenter.present(forecast, "Torino", v, h, now, null)
            assertNotNull(ui)
            ui!!
            println("[$v/$h] ${ui.chart.title} | ticks=${ui.chart.yTicks} | x=${ui.chart.xLabels.map { it.second }}")
            println("   ${ui.divergence.title}: ${ui.divergence.text}")
            assertEquals(if (h == Horizon.HOURS_48) 48 else 14, ui.chart.points.size)
            assertTrue(ui.chart.points.all { p -> p.min == null || (p.min!! <= p.median!! && p.median!! <= p.max!!) })
        }
        val t = ModelsPresenter.present(forecast, "Torino", Variable.TEMPERATURE, Horizon.HOURS_48, now, null)!!
        assertEquals("Torino · prossime 48 ore", t.subtitle)
        assertEquals("Modello · oggi", t.tableTitle)
        assertEquals(4, t.rows.size)
        assertEquals("Ora", t.chart.points.first().label)
    }

    @Test fun dailyBandNarrowsWhenModelsEnd() {
        val pts = ModelsPresenter.dailyPoints(forecast.models, Variable.TEMPERATURE, today)
        // Météo-France finisce dopo ~4 giorni, ICON dopo ~7: alla fine restano ECMWF e GFS.
        assertEquals(4, pts.first().values.values.count { it != null })
        assertEquals(2, pts.last().values.values.count { it != null })
    }

    private fun pts(vararg rows: List<Double?>): List<ChartPoint> = rows.mapIndexed { i, r ->
        val values = WeatherModel.entries.zip(r).toMap()
        val present = r.filterNotNull()
        ChartPoint(
            "2026-12-18T%02d:00".format(12 + i), "", values,
            present.sorted().let { (it[(it.size - 1) / 2] + it[it.size / 2]) / 2 },
            present.min(), present.max(),
        )
    }

    @Test fun findsOutlierAndTime() {
        val p = pts(
            listOf(5.0, 5.5, 5.2, 5.1), // 12:00 concordi
            listOf(5.0, 5.5, 5.2, 5.1),
            listOf(6.0, 6.2, 2.0, 6.1), // 14:00 GFS sotto di ~4°
            listOf(6.5, 6.4, 2.5, 6.6),
            listOf(7.0, 7.2, 3.0, 7.1),
        )
        val d = ModelsPresenter.divergence(p, Variable.TEMPERATURE, Horizon.HOURS_48, today)
        assertTrue(d.diverges)
        assertEquals("Da questo pomeriggio GFS prevede circa 4° in meno rispetto agli altri tre. Fino ad allora sono concordi.", d.text)
    }

    @Test fun agreementMessage() {
        val p = pts(listOf(5.0, 5.5, 5.2, 5.1), listOf(6.0, 6.5, 6.2, 6.1), listOf(7.0, 7.5, 7.2, 7.1))
        val d = ModelsPresenter.divergence(p, Variable.TEMPERATURE, Horizon.HOURS_48, today)
        assertFalse(d.diverges)
        assertEquals("Differenze entro 1° nelle prossime 48 ore.", d.text)
    }

    @Test fun rainOutlier() {
        val p = pts(listOf(0.0, 1.5, 0.0, 0.1), listOf(0.2, 2.0, 0.1, 0.1), listOf(0.1, 1.0, 0.0, 0.0))
        val d = ModelsPresenter.divergence(p, Variable.RAIN, Horizon.HOURS_48, today)
        assertTrue(d.diverges)
        assertEquals("ICON prevede 4,5 mm nelle prossime 48 ore, gli altri tra 0,1 e 0,3 mm.", d.text)
    }

    @Test fun whenPhrases() {
        assertEquals("Da stasera", ModelsPresenter.whenPhrase("2026-12-18T20:00", Horizon.HOURS_48, today))
        assertEquals("Da domani mattina", ModelsPresenter.whenPhrase("2026-12-19T08:00", Horizon.HOURS_48, today))
        assertEquals("Da domenica sera", ModelsPresenter.whenPhrase("2026-12-20T19:00", Horizon.HOURS_48, today))
        assertEquals("Da stanotte", ModelsPresenter.whenPhrase("2026-12-19T02:00", Horizon.HOURS_48, today))
        assertEquals("Da domani notte", ModelsPresenter.whenPhrase("2026-12-20T03:00", Horizon.HOURS_48, today))
        assertEquals("Da domenica notte", ModelsPresenter.whenPhrase("2026-12-21T01:00", Horizon.HOURS_48, today))
        assertEquals("Da martedì 22", ModelsPresenter.whenPhrase("2026-12-22", Horizon.DAYS_14, today))
    }

    @Test fun ticksAreRound() {
        val p = pts(listOf(1.3, 2.0, 3.0, 4.0), listOf(8.7, 9.0, 9.5, 10.2))
        val t = ModelsPresenter.ticks(p, Variable.TEMPERATURE)
        assertEquals(listOf(0.0, 5.0, 10.0, 15.0), t)
        assertEquals(LocalDate.parse("2026-12-18"), today)
    }
}
