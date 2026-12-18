package com.rossweather.weather.radar

/** Un fotogramma radar: istante UTC e modello di URL dei tile per MapLibre. */
data class RadarFrame(
    val timeMillis: Long,
    /** Con segnaposto `{z}/{x}/{y}` oppure `{bbox-epsg-3857}`, come li interpreta MapLibre. */
    val tileUrl: String,
)

data class RadarFrames(
    val source: RadarSource,
    /** Dal più vecchio al più recente. */
    val frames: List<RadarFrame>,
)

/** Caratteristiche fisse di una fonte radar. */
enum class RadarSource(
    val label: String,
    val attribution: String,
    /** Zoom massimo servito: oltre, MapLibre ingrandisce i tile di questo livello. */
    val maxZoom: Int,
    /** Ogni quanto la fonte produce un nuovo campione. */
    val updateMinutes: Int,
) {
    DPC("Protezione Civile", "Radar-DPC – Dipartimento della Protezione Civile (CC BY-SA)", 10, 5),
    RAINVIEWER("RainViewer", "RainViewer (uso personale)", 7, 10),
}

/**
 * Fonte radar sostituibile. La fonte è la parte più instabile dell'app: tutto il resto
 * (schermata, animazione, colori) conosce solo questa interfaccia.
 */
interface RadarProvider {
    val source: RadarSource

    /** Ultime ~2 ore di fotogrammi. Lancia un'eccezione se la fonte non risponde o non ha dati. */
    suspend fun loadFrames(): RadarFrames
}

/** Usa [primary]; se fallisce, [fallback]. */
class FallbackRadarProvider(
    private val primary: RadarProvider,
    private val fallback: RadarProvider,
) : RadarProvider {
    override val source get() = primary.source

    override suspend fun loadFrames(): RadarFrames =
        try {
            primary.loadFrames()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            fallback.loadFrames()
        }
}
