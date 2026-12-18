package com.rossweather.data

/** Posizione del dispositivo (implementazione Android in AndroidDeviceLocator). */
interface DeviceLocator {
    fun hasPermission(): Boolean

    /** Coordinate attuali, o null se non disponibili (permesso negato, localizzazione spenta, tempo scaduto). */
    suspend fun currentPosition(): Pair<Double, Double>?

    /** Nome del luogo per le coordinate, o null. */
    suspend fun placeName(latitude: Double, longitude: Double): String?
}
