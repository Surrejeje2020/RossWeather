package com.rossweather.weather

import kotlinx.serialization.Serializable

/**
 * Qualità dell'aria e pollini (Open-Meteo Air Quality, dati CAMS di Copernicus).
 * Orari locali come nel resto del modello; concentrazioni in µg/m³, pollini in granuli/m³.
 */
@Serializable
data class AirQuality(
    val fetchedAtMillis: Long,
    val hourly: List<AirHour>,
)

@Serializable
data class AirHour(
    val time: String,
    /** Indice europeo (EAQI) complessivo: il peggiore dei sotto-indici. */
    val aqi: Int?,
    val aqiPm25: Int? = null,
    val aqiPm10: Int? = null,
    val aqiNo2: Int? = null,
    val aqiO3: Int? = null,
    val pm25: Double? = null,
    val pm10: Double? = null,
    val no2: Double? = null,
    val o3: Double? = null,
    /** Pollini per tipo; vuoto fuori dall'Europa o oltre l'orizzonte della previsione dei pollini. */
    val pollen: Map<Pollen, Double> = emptyMap(),
)

/**
 * Livelli dell'indice europeo della qualità dell'aria (Agenzia europea dell'ambiente), come li usa Open-Meteo:
 * 0-20 buona, 20-40 discreta, 40-60 moderata, 60-80 scadente, 80-100 molto scadente, oltre 100 pessima.
 */
enum class AqiLevel(val label: String, val upTo: Int) {
    GOOD("Good", 20),
    FAIR("Fair", 40),
    MODERATE("Moderate", 60),
    POOR("Poor", 80),
    VERY_POOR("Very poor", 100),
    EXTREMELY_POOR("Extremely poor", Int.MAX_VALUE),
    ;

    companion object {
        fun of(aqi: Int): AqiLevel = entries.first { aqi <= it.upTo }
    }
}

enum class Pollutant(val label: String, val short: String) {
    PM25("fine particles", "PM2.5"),
    PM10("particles", "PM10"),
    NO2("nitrogen dioxide", "NO₂"),
    O3("ozone", "Ozone"),
}

enum class PollenLevel(val label: String) { LOW("Low"), MODERATE("Moderate"), HIGH("High") }

/**
 * Tipi di polline di Open-Meteo, con le soglie (granuli/m³) della scala del National Allergy Bureau:
 * alberi 1-14 basso, 15-89 moderato, da 90 alto; graminacee 1-4, 5-19, da 20; erbe 1-9, 10-49, da 50.
 * Sotto 1 granulo/m³ il polline non si mostra.
 */
@Serializable
enum class Pollen(val apiId: String, val label: String, val moderateFrom: Double, val highFrom: Double) {
    GRASS("grass_pollen", "Grass", 5.0, 20.0),
    BIRCH("birch_pollen", "Birch", 15.0, 90.0),
    ALDER("alder_pollen", "Alder", 15.0, 90.0),
    OLIVE("olive_pollen", "Olive", 15.0, 90.0),
    MUGWORT("mugwort_pollen", "Mugwort", 10.0, 50.0),
    RAGWEED("ragweed_pollen", "Ragweed", 10.0, 50.0),
    ;

    fun level(grains: Double): PollenLevel? = when {
        grains < 1.0 -> null
        grains < moderateFrom -> PollenLevel.LOW
        grains < highFrom -> PollenLevel.MODERATE
        else -> PollenLevel.HIGH
    }
}
