package com.rossweather

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasText
import com.rossweather.data.remote.OpenMeteoParser
import com.rossweather.weather.WeatherModel
import com.rossweather.widget.Card
import com.rossweather.widget.CurrentContent
import com.rossweather.widget.HoursContent
import com.rossweather.widget.ReliabilityContent
import com.rossweather.widget.WidgetPresenter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Test
import java.time.LocalDateTime

/** Contenuto dei widget (albero Glance) con i dati reali di Torino. */
class WidgetContentTest {
    private fun load(n: String) = Json.parseToJsonElement(javaClass.classLoader!!.getResource(n)!!.readText()) as JsonObject
    private val data = WidgetPresenter.present(
        OpenMeteoParser.parse(load("torino_main.json"), load("torino_multi.json"), WeatherModel.entries, 0L).copy(fetchedAtMillis = 1L),
        "Torino",
        LocalDateTime.parse("2026-12-18T12:50"),
        2L,
    )

    @Test fun current() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(170.dp, 170.dp))
        provideComposable { Card(null) { CurrentContent(data) } }
        onNode(hasText("Torino")).assertExists()
        onNode(hasText(data.temperature)).assertExists()
        onNode(hasText(data.condition)).assertExists()
        onNode(hasText(data.rainLine)).assertExists()
    }

    @Test fun reliability() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(170.dp, 170.dp))
        provideComposable { Card(null) { ReliabilityContent(data) } }
        onNode(hasText("Affidabilità oggi")).assertExists()
        onNode(hasText("Alta")).assertExists()
        onNode(hasText("4 modelli su 4 concordi entro ±1,5°")).assertExists()
    }

    @Test fun hoursAdaptToWidth() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(356.dp, 180.dp))
        provideComposable { Card(null) { HoursContent(data) } }
        onNode(hasText("Torino · prossime ore")).assertExists()
        onNode(hasText(data.maxMin)).assertExists()
        // (356 - 32) / 46 = 7 ore: dalle 13 alle 19.
        onNode(hasText("13")).assertExists()
        onNode(hasText("19")).assertExists()
        onNode(hasText("20")).assertDoesNotExist()
    }

    @Test fun noData() = runGlanceAppWidgetUnitTest {
        provideComposable { Card(null) { CurrentContent(null) } }
        onNode(hasText("Apri l'app per scaricare le previsioni")).assertExists()
    }
}
