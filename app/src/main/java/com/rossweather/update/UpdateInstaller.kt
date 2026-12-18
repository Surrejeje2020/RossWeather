package com.rossweather.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.Signature
import androidx.core.net.toUri
import android.os.Build
import android.provider.Settings
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Installazione con PackageInstaller (sessione) e controlli prima di installare. */
class UpdateInstaller(private val context: Context) {
    private val pm = context.packageManager

    /** "Installa app sconosciute" concesso a questa app. */
    fun canInstall(): Boolean = pm.canRequestPackageInstalls()

    fun permissionIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())

    /**
     * Stesso pacchetto, versione più alta e stessa chiave di firma dell'app installata.
     * Android lo controllerebbe comunque, ma così l'errore è chiaro e arriva prima.
     */
    fun verify(apk: File, info: UpdateInfo) {
        val archive = packageInfo { flags -> archiveInfo(apk.path, flags) }
            ?: throw UpdateException(UpdateError.INVALID, "APK non leggibile")
        if (archive.packageName != context.packageName) throw UpdateException(UpdateError.INVALID, "pacchetto ${archive.packageName}")
        val code = PackageInfoCompat.getLongVersionCode(archive)
        if (code != info.versionCode.toLong()) throw UpdateException(UpdateError.INVALID, "versionCode $code")
        val installed = packageInfo { flags -> installedInfo(flags) }
        val a = certs(archive)
        val b = certs(installed)
        if (a.isEmpty() || b.isEmpty() || a.intersect(b).isEmpty()) throw UpdateException(UpdateError.SIGNATURE)
    }

    suspend fun install(apk: File, versionCode: Int) = withContext(Dispatchers.IO) {
        val installer = pm.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            setInstallReason(PackageManager.INSTALL_REASON_USER)
            // Senza conferma solo se questa app risulta già l'installer di riferimento (dal secondo aggiornamento).
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = try {
            installer.createSession(params)
        } catch (e: IOException) {
            throw UpdateException(UpdateError.NO_SPACE, e.message, e)
        }
        try {
            installer.openSession(id).use { session ->
                session.openWrite("base.apk", 0, apk.length()).use { out ->
                    apk.inputStream().use { it.copyTo(out, 64 * 1024) }
                    session.fsync(out)
                }
                val intent = Intent(context, InstallReceiver::class.java)
                    .setAction(InstallReceiver.ACTION)
                    .putExtra(InstallReceiver.EXTRA_VERSION_CODE, versionCode)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val pending = PendingIntent.getBroadcast(context, id, intent, flags)
                session.commit(pending.intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw if (e is UpdateException) e else UpdateException(UpdateError.INSTALL, e.message, e)
        }
    }

    private fun packageInfo(get: (Int) -> PackageInfo?): PackageInfo? {
        @Suppress("DEPRECATION")
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        return get(flags)
    }

    private fun archiveInfo(path: String, flags: Int): PackageInfo? =
        if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(path, flags)
        }

    private fun installedInfo(flags: Int): PackageInfo? = runCatching {
        if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, flags)
        }
    }.getOrNull()

    private fun certs(info: PackageInfo?): Set<String> {
        if (info == null) return emptySet()
        val signatures: Array<Signature>? = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.let { if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory }
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        }
        val sha = MessageDigest.getInstance("SHA-256")
        return signatures.orEmpty().map { s -> sha.digest(s.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
    }
}
