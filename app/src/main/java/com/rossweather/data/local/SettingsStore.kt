package com.rossweather.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

/** Località selezionata (interfaccia per poterla sostituire nei test). */
interface SelectionStore {
    val selectedLocationId: Flow<Long?>
    suspend fun setSelectedLocationId(id: Long)
}

/** Impostazioni semplici (DataStore): località selezionata e stato del controllo aggiornamenti. */
class SettingsStore(private val context: Context) : SelectionStore {
    private val selectedLocationKey = longPreferencesKey("selected_location_id")

    override val selectedLocationId: Flow<Long?> = context.dataStore.data.map { it[selectedLocationKey] }

    override suspend fun setSelectedLocationId(id: Long) {
        context.dataStore.edit { it[selectedLocationKey] = id }
    }

    private val updateCheckKey = longPreferencesKey("update_last_check")
    private val updateLatestKey = stringPreferencesKey("update_latest_json")
    private val updateNotifiedKey = intPreferencesKey("update_notified_version")

    val updateLastCheck: Flow<Long?> = context.dataStore.data.map { it[updateCheckKey] }
    val updateLatestJson: Flow<String?> = context.dataStore.data.map { it[updateLatestKey] }
    val updateNotified: Flow<Int?> = context.dataStore.data.map { it[updateNotifiedKey] }

    /** latestJson null: nessuna release pubblicata. */
    suspend fun setUpdateCheck(at: Long, latestJson: String?) {
        context.dataStore.edit {
            it[updateCheckKey] = at
            if (latestJson == null) it.remove(updateLatestKey) else it[updateLatestKey] = latestJson
        }
    }

    suspend fun setUpdateNotified(versionCode: Int) {
        context.dataStore.edit { it[updateNotifiedKey] = versionCode }
    }
}
