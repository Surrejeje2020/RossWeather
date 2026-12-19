package com.rossweather

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import kotlinx.coroutines.flow.MutableStateFlow
import com.rossweather.ui.nav.AppNavigation
import com.rossweather.ui.theme.RossWeatherTheme

class MainActivity : ComponentActivity() {
    /** Schermata da aprire chiesta da una notifica (consumata dalla navigazione). */
    private val openRequest = MutableStateFlow<String?>(null)

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val container = (application as RossWeatherApp).container
        if (savedInstanceState == null) openRequest.value = intent.getStringExtra(EXTRA_OPEN)
        if (savedInstanceState == null) askNotificationsOnce(container)
        setContent {
            RossWeatherTheme { AppNavigation(container, openRequest) }
        }
    }

    /** Android 13+: una sola richiesta, al primo avvio; poi si accendono da More → Notifications. */
    private fun askNotificationsOnce(container: AppContainer) {
        if (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) return
        lifecycleScope.launch {
            if (container.settings.notificationPermissionAsked.first()) return@launch
            container.settings.setNotificationPermissionAsked()
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_OPEN)?.let { openRequest.value = it }
    }

    override fun onResume() {
        super.onResume()
        (application as RossWeatherApp).container.updates.onResume()
    }

    companion object {
        const val EXTRA_OPEN = "open"
        const val OPEN_MORE = "altro"
        const val OPEN_MODELS = "modelli"
    }
}
