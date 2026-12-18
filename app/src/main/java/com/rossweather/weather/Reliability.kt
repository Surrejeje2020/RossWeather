package com.rossweather.weather

import kotlin.math.abs

enum class ReliabilityLevel(val label: String) { HIGH("Alta"), MEDIUM("Media"), LOW("Bassa") }

data class DayReliability(
    val date: String,
    val level: ReliabilityLevel,
    /** Dispersione (°C): media tra l'intervallo delle massime e quello delle minime dei modelli. */
    val spread: Double,
    /** Quanti modelli hanno dati per quel giorno. */
    val modelCount: Int,
    /** Quanti modelli stanno entro [Reliability.AGREEMENT_TOLERANCE] dalla mediana della massima. */
    val agreeingCount: Int,
)

/**
 * Affidabilità derivata dalla dispersione tra modelli: più i modelli sono vicini,
 * più la previsione è considerata affidabile.
 *
 * Si usa la media tra intervallo delle massime e intervallo delle minime: le minime da sole
 * sono molto disperse d'inverno in pianura (inversioni), e un solo modello fuori linea
 * renderebbe "bassa" quasi ogni giornata. Con due soli modelli il confronto è debole,
 * quindi il livello non supera "media". Le soglie sono empiriche: da tarare con l'uso.
 */
object Reliability {
    const val AGREEMENT_TOLERANCE = 1.5
    private const val HIGH_MAX_SPREAD = 2.5
    private const val MEDIUM_MAX_SPREAD = 4.5

    fun forDays(models: List<ModelForecast>, dates: List<String>): List<DayReliability?> =
        dates.map { forDay(models, it) }

    fun forDay(models: List<ModelForecast>, date: String): DayReliability? {
        val maxes = mutableListOf<Double>()
        val mins = mutableListOf<Double>()
        for (m in models) {
            val i = m.dailyDate.indexOf(date)
            if (i < 0) continue
            val tMax = m.dailyTemperatureMax.getOrNull(i)
            val tMin = m.dailyTemperatureMin.getOrNull(i)
            if (tMax != null && tMin != null) {
                maxes += tMax
                mins += tMin
            }
        }
        // Con meno di due modelli non c'è confronto possibile.
        if (maxes.size < 2) return null
        val spread = ((maxes.max() - maxes.min()) + (mins.max() - mins.min())) / 2.0
        val med = median(maxes)
        val agreeing = maxes.count { abs(it - med) <= AGREEMENT_TOLERANCE }
        val level = when {
            spread <= HIGH_MAX_SPREAD && maxes.size >= 3 -> ReliabilityLevel.HIGH
            spread <= MEDIUM_MAX_SPREAD -> ReliabilityLevel.MEDIUM
            else -> ReliabilityLevel.LOW
        }
        return DayReliability(date, level, spread, maxes.size, agreeing)
    }

    fun median(values: List<Double>): Double {
        require(values.isNotEmpty())
        val s = values.sorted()
        val n = s.size
        return if (n % 2 == 1) s[n / 2] else (s[n / 2 - 1] + s[n / 2]) / 2.0
    }
}
