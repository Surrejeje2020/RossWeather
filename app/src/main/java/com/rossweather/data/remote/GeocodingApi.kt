package com.rossweather.data.remote

import com.rossweather.weather.PlaceResult
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import retrofit2.http.GET
import retrofit2.http.Query

/** Open-Meteo Geocoding: ricerca di località per nome (dati GeoNames). */
interface GeocodingApi {
    @GET("v1/search")
    suspend fun search(
        @Query("name") name: String,
        @Query("count") count: Int,
        @Query("countryCode") countryCode: String? = null,
        @Query("language") language: String = "en",
        @Query("format") format: String = "json",
    ): JsonObject

    companion object {
        const val BASE_URL = "https://geocoding-api.open-meteo.com/"
    }
}

object GeocodingParser {
    fun parse(body: JsonObject): List<PlaceResult> {
        val results = body["results"] as? JsonArray ?: return emptyList()
        return results.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            fun str(k: String) = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
            fun num(k: String) = (o[k] as? JsonPrimitive)?.doubleOrNull
            PlaceResult(
                id = (o["id"] as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null,
                name = str("name") ?: return@mapNotNull null,
                admin1 = str("admin1"),
                admin2 = str("admin2"),
                country = str("country"),
                countryCode = str("country_code"),
                latitude = num("latitude") ?: return@mapNotNull null,
                longitude = num("longitude") ?: return@mapNotNull null,
            )
        }
    }

    /** Prima i risultati italiani, poi gli altri, senza doppioni. */
    fun merge(italian: List<PlaceResult>, global: List<PlaceResult>): List<PlaceResult> =
        (italian + global.filter { it.countryCode != "IT" }).distinctBy { it.id }
}
