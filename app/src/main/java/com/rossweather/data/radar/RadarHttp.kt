package com.rossweather.data.radar

/** Le poche operazioni di rete che servono ai provider radar (sostituibili nei test). */
interface RadarHttp {
    suspend fun getText(url: String): String

    /** true se l'immagine all'URL ha almeno un pixel non trasparente. */
    suspend fun isRendered(url: String): Boolean
}
