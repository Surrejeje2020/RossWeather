package com.rossweather.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

/** Impostazioni semplici (DataStore). Per ora: la località selezionata. */
class SettingsStore(private val context: Context) {
    private val selectedLocationKey = longPreferencesKey("selected_location_id")

    val selectedLocationId: Flow<Long?> = context.dataStore.data.map { it[selectedLocationKey] }

    suspend fun setSelectedLocationId(id: Long) {
        context.dataStore.edit { it[selectedLocationKey] = id }
    }
}
