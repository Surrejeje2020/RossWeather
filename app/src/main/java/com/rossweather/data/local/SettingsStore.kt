package com.rossweather.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

/** Località selezionata (interfaccia per poterla sostituire nei test). */
interface SelectionStore {
    val selectedLocationId: Flow<Long?>
    suspend fun setSelectedLocationId(id: Long)
}

/** Impostazioni semplici (DataStore). Per ora: la località selezionata. */
class SettingsStore(private val context: Context) : SelectionStore {
    private val selectedLocationKey = longPreferencesKey("selected_location_id")

    override val selectedLocationId: Flow<Long?> = context.dataStore.data.map { it[selectedLocationKey] }

    override suspend fun setSelectedLocationId(id: Long) {
        context.dataStore.edit { it[selectedLocationKey] = id }
    }
}
