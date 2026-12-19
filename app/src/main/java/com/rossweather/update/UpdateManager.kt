package com.rossweather.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.storage.StorageManager
import com.rossweather.BuildConfig
import com.rossweather.data.local.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val done: Long, val total: Long?) : UpdateState
    data class Verifying(val info: UpdateInfo) : UpdateState
    data class NeedsPermission(val info: UpdateInfo, val apk: File) : UpdateState
    data class Installing(val info: UpdateInfo) : UpdateState
    data class NeedsConfirmation(val info: UpdateInfo, val intent: Intent?) : UpdateState
    data class Failed(val error: UpdateError, val info: UpdateInfo?, val detail: String? = null) : UpdateState
}

/** Controllo, download, verifica e installazione degli aggiornamenti da GitHub Releases. */
class UpdateManager(
    context: Context,
    client: OkHttpClient,
    private val json: Json,
    private val settings: SettingsStore,
    val enabled: Boolean = BuildConfig.UPDATES_ENABLED,
    private val url: String = BuildConfig.UPDATE_URL,
    val installedCode: Int = BuildConfig.VERSION_CODE,
) {
    private val client = client.newBuilder().cache(null).build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val downloader = ApkDownloader(client, space = { dir, bytes -> hasSpace(context, dir, bytes) })
    private val installer = UpdateInstaller(context)
    private val dir = File(context.noBackupFilesDir, "updates")
    private var job: Job? = null
    private var current: UpdateInfo? = null

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    /** Versione più recente nota e installabile su questo telefono (resta salvata tra un avvio e l'altro). */
    val available: Flow<UpdateInfo?> = settings.updateLatestJson.map { text ->
        text?.let { runCatching { UpdateRules.parse(json, it) }.getOrNull() }
            ?.takeIf { UpdateRules.isNewer(it, installedCode) && UpdateRules.fitsDevice(it, Build.VERSION.SDK_INT) }
    }

    val lastCheck: Flow<Long?> = settings.updateLastCheck

    /** Scarica latest.json e lo salva. Restituisce la versione se è più recente di quella installata. */
    suspend fun check(): UpdateInfo? {
        val text = withContext(Dispatchers.IO) {
            val request = Request.Builder().url(url).cacheControl(CacheControl.FORCE_NETWORK).build()
            try {
                client.newCall(request).execute().use { r ->
                    if (r.code == 404) return@withContext null // nessuna release pubblicata
                    if (!r.isSuccessful) throw UpdateException(UpdateError.NETWORK, "HTTP ${r.code}")
                    r.body.string()
                }
            } catch (e: IOException) {
                throw UpdateException(UpdateError.NETWORK, e.message, e)
            }
        }
        val info = text?.let {
            try {
                UpdateRules.parse(json, it)
            } catch (e: IllegalArgumentException) {
                throw UpdateException(UpdateError.INVALID, e.message, e)
            } catch (e: SerializationException) {
                throw UpdateException(UpdateError.INVALID, e.message, e)
            }
        }
        settings.setUpdateCheck(System.currentTimeMillis(), text)
        return info?.takeIf { UpdateRules.isNewer(it, installedCode) && UpdateRules.fitsDevice(it, Build.VERSION.SDK_INT) }
    }

    private val busy get() = job?.isActive == true

    /** Pulsante "Controlla aggiornamenti". */
    fun checkNow() {
        if (!enabled || busy) return
        job = scope.launch {
            _state.value = UpdateState.Checking
            _state.value = try {
                check()?.let { UpdateState.Available(it) } ?: UpdateState.UpToDate
            } catch (e: UpdateException) {
                UpdateState.Failed(e.kind, null, e.message)
            }
        }
    }

    /** All'avvio: pulizia e controllo silenzioso se l'ultimo ha più di 6 ore. */
    fun onAppStart() {
        if (!enabled) return
        scope.launch {
            withContext(Dispatchers.IO) { cleanup() }
            val last = settings.updateLastCheck.first() ?: 0L
            if (System.currentTimeMillis() - last > STARTUP_INTERVAL_MS && !busy) runCatching { check() }
        }
    }

    /** Pulsante "Aggiorna": download, verifica, permesso, installazione. */
    fun start(requested: UpdateInfo) {
        if (!enabled || busy) return
        current = requested
        job = scope.launch {
            var info = requested
            try {
                _state.value = UpdateState.Downloading(info, 0, info.size)
                // latest.json riletto subito prima: se la release è stata ripubblicata (APK e hash nuovi),
                // con i dati vecchi la verifica fallirebbe a ogni tentativo. Senza rete si prova con quelli noti.
                info = runCatching { check() }.getOrNull()?.takeIf { it.versionCode >= requested.versionCode } ?: requested
                current = info
                val apk = downloader.download(info, dir) { done, total -> _state.value = UpdateState.Downloading(info, done, total) }
                _state.value = UpdateState.Verifying(info)
                withContext(Dispatchers.IO) { installer.verify(apk, info) }
                if (!installer.canInstall()) {
                    _state.value = UpdateState.NeedsPermission(info, apk)
                    return@launch
                }
                install(info, apk)
            } catch (e: CancellationException) {
                _state.value = UpdateState.Available(info)
                throw e
            } catch (e: UpdateException) {
                _state.value = UpdateState.Failed(e.kind, info, e.message)
            }
        }
    }

    fun cancel() {
        job?.cancel()
    }

    fun permissionIntent(): Intent = installer.permissionIntent()

    /** Al ritorno dalle impostazioni di sistema: se il permesso ora c'è, si prosegue. */
    fun onResume() {
        val s = _state.value
        if (s is UpdateState.NeedsPermission && installer.canInstall() && !busy) {
            job = scope.launch { install(s.info, s.apk) }
        }
    }

    private suspend fun install(info: UpdateInfo, apk: File) {
        _state.value = UpdateState.Installing(info)
        try {
            installer.install(apk, info.versionCode)
        } catch (e: UpdateException) {
            _state.value = UpdateState.Failed(e.kind, info, e.message)
        }
    }

    fun onInstallStatus(status: Int, message: String?, confirm: Intent?) {
        val info = current
        _state.value = when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> info?.let { UpdateState.NeedsConfirmation(it, confirm) } ?: _state.value
            // Con successo il processo viene sostituito: lo stato serve solo se il sistema non lo chiude subito.
            PackageInstaller.STATUS_SUCCESS -> UpdateState.Installing(info ?: return)
            PackageInstaller.STATUS_FAILURE_ABORTED -> UpdateState.Failed(UpdateError.CANCELLED, info, message)
            PackageInstaller.STATUS_FAILURE_STORAGE -> UpdateState.Failed(UpdateError.NO_SPACE, info, message)
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> UpdateState.Failed(UpdateError.UNSUPPORTED, info, message)
            else -> UpdateState.Failed(UpdateError.INSTALL, info, message)
        }
    }

    /** Toglie gli APK già installati (o vecchi) dalla cartella degli aggiornamenti. */
    private fun cleanup() {
        dir.listFiles()?.forEach { f ->
            val code = Regex("""RossWeather-(\d+)\.apk""").find(f.name)?.groupValues?.get(1)?.toIntOrNull()
            if (code == null || code <= installedCode) f.delete()
        }
    }

    companion object {
        /** Spazio allocabile, compresa la cache che il sistema può liberare; se l'allocazione riesce lo riserva. */
        @Suppress("UsableSpace") // usableSpace solo se StorageManager non risponde
        private fun hasSpace(context: Context, dir: File, bytes: Long): Boolean {
            if (bytes <= 0) return true
            val storage = context.getSystemService(StorageManager::class.java)
            return try {
                val uuid = storage.getUuidForPath(dir)
                if (storage.getAllocatableBytes(uuid) < bytes) return false
                storage.allocateBytes(uuid, bytes)
                true
            } catch (_: IOException) {
                dir.usableSpace >= bytes
            }
        }

        private const val STARTUP_INTERVAL_MS = 6L * 60 * 60 * 1000
    }
}
