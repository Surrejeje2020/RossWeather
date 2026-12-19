package com.rossweather.weather

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Unità di misura scelte dall'utente. Dati, cache e calcoli restano sempre in °C, km/h e mm
 * (come li dà Open-Meteo): si converte solo quando un valore viene mostrato.
 */
enum class TemperatureUnit(val label: String) { CELSIUS("°C"), FAHRENHEIT("°F") }

enum class WindUnit(val label: String, val perKmh: Double) {
    KMH("km/h", 1.0),
    MS("m/s", 1 / 3.6),
    MPH("mph", 0.621371),
    KNOTS("kn", 0.539957),
}

enum class RainUnit(val label: String, val perMm: Double, val decimals: Int) {
    MM("mm", 1.0, 1),
    INCH("in", 1 / 25.4, 2),
}

data class UnitPrefs(
    val temperature: TemperatureUnit = TemperatureUnit.CELSIUS,
    val wind: WindUnit = WindUnit.KMH,
    val rain: RainUnit = RainUnit.MM,
) {
    /** "°C · km/h · mm", come nel mockup delle impostazioni. */
    val summary: String get() = "${temperature.label} · ${wind.label} · ${rain.label}"
}

/**
 * Unità correnti per tutta l'app (schermate, widget, notifiche). Le imposta [com.rossweather.data.local.SettingsStore];
 * finché non sono lette valgono quelle metriche, che sono anche quelle dei test.
 */
object Units {
    private val state = MutableStateFlow(UnitPrefs())
    val flow: StateFlow<UnitPrefs> = state
    val current: UnitPrefs get() = state.value

    fun set(prefs: UnitPrefs) { state.value = prefs }

    fun temperature(celsius: Double): Double =
        if (current.temperature == TemperatureUnit.FAHRENHEIT) celsius * 9 / 5 + 32 else celsius

    /** Differenza di temperatura (tolleranze, scarti tra modelli): senza lo spostamento di 32°. */
    fun temperatureDelta(celsius: Double): Double =
        if (current.temperature == TemperatureUnit.FAHRENHEIT) celsius * 9 / 5 else celsius

    fun wind(kmh: Double): Double = kmh * current.wind.perKmh

    fun rain(mm: Double): Double = mm * current.rain.perMm
}
