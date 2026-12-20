package com.rossweather

import android.content.Context
import androidx.room.Room
import com.rossweather.alerts.AlertZones
import com.rossweather.alerts.AlertsRepository
import com.rossweather.observations.ObservationsRepository
import com.rossweather.rivers.RiversRepository
import com.rossweather.data.AndroidDeviceLocator
import com.rossweather.data.DeviceLocator
import com.rossweather.data.LocationRepository
import com.rossweather.data.WeatherRepository
import com.rossweather.data.local.SettingsStore
import com.rossweather.data.local.WeatherDatabase
import com.rossweather.data.radar.AndroidRadarHttp
import com.rossweather.data.radar.DpcRadarProvider
import com.rossweather.data.radar.RadarRecolorInterceptor
import com.rossweather.data.radar.RainViewerProvider
import com.rossweather.update.UpdateManager
import com.rossweather.weather.radar.FallbackRadarProvider
import com.rossweather.weather.radar.RadarProvider
import com.rossweather.data.ClimateRepository
import com.rossweather.data.remote.AirQualityApi
import com.rossweather.data.remote.ArchiveApi
import com.rossweather.data.remote.GeocodingApi
import com.rossweather.data.remote.OpenMeteoApi
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.File
import java.util.concurrent.TimeUnit

/** Dipendenze dell'app, create a mano (nessun framework di DI per ora). */
class AppContainer(context: Context) {
    val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    val okHttp: OkHttpClient = OkHttpClient.Builder()
        .cache(Cache(File(context.cacheDir, "http"), 10L * 1024 * 1024))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val openMeteo: OpenMeteoApi = Retrofit.Builder()
        .baseUrl(OpenMeteoApi.BASE_URL)
        .client(okHttp)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(OpenMeteoApi::class.java)

    private val geocoding: GeocodingApi = Retrofit.Builder()
        .baseUrl(GeocodingApi.BASE_URL)
        .client(okHttp)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(GeocodingApi::class.java)

    private val airQuality: AirQualityApi = Retrofit.Builder()
        .baseUrl(AirQualityApi.BASE_URL)
        .client(okHttp)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(AirQualityApi::class.java)

    private val archive: ArchiveApi = Retrofit.Builder()
        .baseUrl(ArchiveApi.BASE_URL)
        .client(okHttp.newBuilder().readTimeout(60, TimeUnit.SECONDS).build()) // la prima risposta è lunga
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(ArchiveApi::class.java)

    private val db = Room.databaseBuilder(context, WeatherDatabase::class.java, "weather.db").build()

    val settings = SettingsStore(context)
    val locations = LocationRepository(db.locationDao(), db.forecastCacheDao(), settings, geocoding)
    val deviceLocator: DeviceLocator = AndroidDeviceLocator(context)
    val weather = WeatherRepository(openMeteo, db.forecastCacheDao(), json, airQuality)

    /** Storico climatico (ERA5): normali, record, confronto del mese. */
    val climate = ClimateRepository(archive, openMeteo, File(context.filesDir, "climate"), json)

    private val radarHttp = AndroidRadarHttp(okHttp)

    /** Radar: Protezione Civile, con RainViewer di riserva se la prima non risponde. */
    val radar: RadarProvider = FallbackRadarProvider(
        primary = DpcRadarProvider(radarHttp, json),
        fallback = RainViewerProvider(radarHttp, json),
    )

    /** Giorno da mostrare in Modelli quando lo si apre da Oggi ("2026-12-26"). */
    val modelsFocus = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /** Allerte della Protezione Civile: bollettino CAP quotidiano e zone incluse nell'app. */
    val alerts = AlertsRepository(okHttp, json, settings, zonesLoader = {
        AlertZones.parse(context.assets.open("alert_zones.json").bufferedReader().use { it.readText() })
    })

    /** Livelli dei fiumi di Arpa Piemonte, solo per le località in Piemonte. */
    val rivers = RiversRepository(
        okHttp,
        json,
        File(context.filesDir, "rivers"),
        stationsLoader = { context.assets.open("river_stations.json").bufferedReader().use { it.readText() } },
        zoneAt = { lat, lon -> alerts.zones.zoneAt(lat, lon)?.code },
    )

    /** Misure delle stazioni meteo di Arpa Piemonte, solo per le località in Piemonte. */
    val observations = ObservationsRepository(
        okHttp,
        json,
        File(context.filesDir, "observations"),
        stationsLoader = { context.assets.open("weather_stations.json").bufferedReader().use { it.readText() } },
        zoneAt = { lat, lon -> alerts.zones.zoneAt(lat, lon)?.code },
    )

    /** Aggiornamenti dall'app (GitHub Releases). */
    val updates = UpdateManager(context, okHttp, json, settings)

    /** Client HTTP della mappa: stessa base, più la ricolorazione dei tile radar. */
    val mapOkHttp: OkHttpClient = okHttp.newBuilder()
        .addInterceptor(RadarRecolorInterceptor())
        .build()
}
