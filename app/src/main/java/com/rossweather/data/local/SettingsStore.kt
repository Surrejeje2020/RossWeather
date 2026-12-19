package com.rossweather.data.local

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.rossweather.alerts.AlertLevel
import com.rossweather.alerts.BulletinStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

/** Località selezionata (interfaccia per poterla sostituire nei test). */
interface SelectionStore {
    val selectedLocationId: Flow<Long?>
    suspend fun setSelectedLocationId(id: Long)
}

/** Impostazioni semplici (DataStore): località selezionata e stato del controllo aggiornamenti. */
/** Scelte dell'utente sulle notifiche. */
data class NotificationSettings(
    val rain: Boolean = true,
    val summary: Boolean = false,
    /** Minuti dalla mezzanotte: 450 = 07:30. */
    val summaryMinutes: Int = 450,
    val alerts: Boolean = true,
    val alertMinLevel: AlertLevel = AlertLevel.YELLOW,
)

class SettingsStore(private val context: Context) : SelectionStore, BulletinStore {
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

    // Notifiche: impostazioni
    private val rainKey = booleanPreferencesKey("notify_rain")
    private val summaryKey = booleanPreferencesKey("notify_summary")
    private val summaryMinutesKey = intPreferencesKey("notify_summary_minutes")
    private val alertsKey = booleanPreferencesKey("notify_alerts")
    private val alertMinKey = stringPreferencesKey("notify_alert_min")

    val notifications: Flow<NotificationSettings> = context.dataStore.data.map(::readNotifications)

    suspend fun updateNotifications(change: (NotificationSettings) -> NotificationSettings) {
        context.dataStore.edit {
            val new = change(readNotifications(it))
            it[rainKey] = new.rain
            it[summaryKey] = new.summary
            it[summaryMinutesKey] = new.summaryMinutes
            it[alertsKey] = new.alerts
            it[alertMinKey] = new.alertMinLevel.name
        }
    }

    private fun readNotifications(p: Preferences): NotificationSettings {
        val d = NotificationSettings()
        return NotificationSettings(
            rain = p[rainKey] ?: d.rain,
            summary = p[summaryKey] ?: d.summary,
            summaryMinutes = p[summaryMinutesKey] ?: d.summaryMinutes,
            alerts = p[alertsKey] ?: d.alerts,
            alertMinLevel = p[alertMinKey]?.let { v -> AlertLevel.entries.firstOrNull { it.name == v } } ?: d.alertMinLevel,
        )
    }

    // Notifiche: stato (per non ripetere la stessa notifica)
    private val rainNotifiedKey = longPreferencesKey("rain_notified_at")
    private val summarySentKey = stringPreferencesKey("summary_sent_date")
    private val alertsNotifiedKey = stringSetPreferencesKey("alerts_notified")
    private val bulletinKey = stringPreferencesKey("alerts_bulletin")

    val rainNotifiedAt: Flow<Long?> = context.dataStore.data.map { it[rainNotifiedKey] }
    suspend fun setRainNotifiedAt(at: Long) { context.dataStore.edit { it[rainNotifiedKey] = at } }

    val summarySentDate: Flow<String?> = context.dataStore.data.map { it[summarySentKey] }
    suspend fun setSummarySentDate(date: String) { context.dataStore.edit { it[summarySentKey] = date } }

    val alertsNotified: Flow<Set<String>> = context.dataStore.data.map { it[alertsNotifiedKey].orEmpty() }
    suspend fun setAlertsNotified(keys: Set<String>) { context.dataStore.edit { it[alertsNotifiedKey] = keys } }

    private val permissionAskedKey = booleanPreferencesKey("notify_permission_asked")
    val notificationPermissionAsked: Flow<Boolean> = context.dataStore.data.map { it[permissionAskedKey] ?: false }
    suspend fun setNotificationPermissionAsked() { context.dataStore.edit { it[permissionAskedKey] = true } }

    override val bulletinJson: Flow<String?> = context.dataStore.data.map { it[bulletinKey] }
    override suspend fun setBulletinJson(json: String) { context.dataStore.edit { it[bulletinKey] = json } }
}
