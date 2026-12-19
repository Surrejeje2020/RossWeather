package com.rossweather.notify

import com.rossweather.ui.common.oneDecimal
import com.rossweather.ui.today.TodayPresenter
import com.rossweather.weather.Forecast
import com.rossweather.weather.RainIntensity
import java.time.LocalDateTime
import java.time.LocalTime

data class RainNotice(val title: String, val text: String, val minutes: Int)

/**
 * "Pioggia in arrivo": adesso asciutto, pioggia in uno dei prossimi quattro quarti d'ora (dati a 15 minuti).
 * Il controllo gira ogni mezz'ora, quindi un'ora di anticipo basta a non perdere l'inizio.
 */
object RainCheck {
    /** Una notifica ogni 3 ore al massimo, anche se smette e riprende. */
    const val MIN_GAP_MS = 3 * 60 * 60 * 1000L
    /** Dati più vecchi di così non bastano per dire "tra 15 minuti". */
    const val MAX_DATA_AGE_MS = 45 * 60 * 1000L
    private val QUIET_FROM: LocalTime = LocalTime.of(23, 0)
    private val QUIET_UNTIL: LocalTime = LocalTime.of(7, 0)

    fun check(f: Forecast, now: LocalDateTime, locationName: String): RainNotice? {
        val values = TodayPresenter.next2h(f, now)
        if (values.isEmpty() || values[0] >= TodayPresenter.RAIN_THRESHOLD_MM_15) return null
        val first = values.indexOfFirst { it >= TodayPresenter.RAIN_THRESHOLD_MM_15 }
        if (first !in 1..4) return null
        val next = values.drop(first).take(4)
        val kind = RainIntensity.label(next.max() * 4).replaceFirstChar { it.uppercase() }
        val minutes = first * 15
        val amount = next.sum()
        val text = if (amount >= 0.1) "$locationName · ${amount.oneDecimal()} mm in the following hour" else locationName
        return RainNotice("$kind rain in about $minutes min", text, minutes)
    }

    /** Di notte (ora del telefono) niente notifiche di pioggia. */
    fun quiet(time: LocalTime): Boolean = !time.isBefore(QUIET_FROM) || time.isBefore(QUIET_UNTIL)

    fun shouldNotify(notice: RainNotice?, lastNotifiedAt: Long?, nowMillis: Long, dataAgeMs: Long, phoneTime: LocalTime): Boolean =
        notice != null && dataAgeMs <= MAX_DATA_AGE_MS && !quiet(phoneTime) &&
            (lastNotifiedAt == null || nowMillis - lastNotifiedAt >= MIN_GAP_MS)
}
