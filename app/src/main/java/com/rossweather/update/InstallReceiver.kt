package com.rossweather.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat
import com.rossweather.RossWeatherApp

/** Esito della sessione di installazione, inviato dal sistema. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION && confirm != null) {
            // L'app è in primo piano (l'utente ha appena toccato "Aggiorna"): apre subito la conferma di sistema.
            // Se il sistema non lo permette, resta il pulsante "Conferma installazione".
            runCatching { context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        (context.applicationContext as RossWeatherApp).container.updates.onInstallStatus(status, message, confirm)
    }

    companion object {
        const val ACTION = "com.rossweather.update.INSTALL_STATUS"
        const val EXTRA_VERSION_CODE = "versionCode"
    }
}
