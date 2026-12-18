package com.rossweather.data.local

import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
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
    /** "La mia posizione": al massimo una, coordinate aggiornate dal GPS. */
    @ColumnInfo(defaultValue = "0") val isDevice: Boolean = false,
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

    @Query("SELECT * FROM locations WHERE isDevice = 1 LIMIT 1")
    suspend fun getDevice(): LocationEntity?

    @Update
    suspend fun update(locations: List<LocationEntity>)

    @Query("DELETE FROM locations WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface ForecastCacheDao {
    @Query("SELECT * FROM forecast_cache WHERE locationId = :locationId")
    fun observe(locationId: Long): Flow<ForecastCacheEntity?>

    @Query("SELECT * FROM forecast_cache WHERE locationId = :locationId")
    suspend fun get(locationId: Long): ForecastCacheEntity?

    @Upsert
    suspend fun upsert(entity: ForecastCacheEntity)

    @Query("DELETE FROM forecast_cache WHERE locationId = :locationId")
    suspend fun delete(locationId: Long)
}

@Database(
    entities = [LocationEntity::class, ForecastCacheEntity::class],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class WeatherDatabase : RoomDatabase() {
    abstract fun locationDao(): LocationDao
    abstract fun forecastCacheDao(): ForecastCacheDao
}
