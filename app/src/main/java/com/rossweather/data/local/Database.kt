package com.rossweather.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "locations")
data class LocationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val region: String?,
    val latitude: Double,
    val longitude: Double,
    /** Ordine nell'elenco delle località salvate. */
    val position: Int,
)

/**
 * Cache dell'ultima previsione per località, salvata come JSON del modello dati unico:
 * così la cache non dipende dal formato del fornitore.
 */
@Entity(tableName = "forecast_cache")
data class ForecastCacheEntity(
    @PrimaryKey val locationId: Long,
    val json: String,
    val fetchedAtMillis: Long,
)

@Dao
interface LocationDao {
    @Query("SELECT * FROM locations ORDER BY position, id")
    fun observeAll(): Flow<List<LocationEntity>>

    @Query("SELECT * FROM locations ORDER BY position, id")
    suspend fun getAll(): List<LocationEntity>

    @Query("SELECT * FROM locations WHERE id = :id")
    suspend fun get(id: Long): LocationEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(location: LocationEntity): Long

    @Query("SELECT COUNT(*) FROM locations")
    suspend fun count(): Int
}

@Dao
interface ForecastCacheDao {
    @Query("SELECT * FROM forecast_cache WHERE locationId = :locationId")
    fun observe(locationId: Long): Flow<ForecastCacheEntity?>

    @Query("SELECT * FROM forecast_cache WHERE locationId = :locationId")
    suspend fun get(locationId: Long): ForecastCacheEntity?

    @Upsert
    suspend fun upsert(entity: ForecastCacheEntity)
}

@Database(
    entities = [LocationEntity::class, ForecastCacheEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class WeatherDatabase : RoomDatabase() {
    abstract fun locationDao(): LocationDao
    abstract fun forecastCacheDao(): ForecastCacheDao
}
