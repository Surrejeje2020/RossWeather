package com.rossweather

import android.content.Intent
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

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val container = (application as RossWeatherApp).container
        if (savedInstanceState == null) openRequest.value = intent.getStringExtra(EXTRA_OPEN)
        setContent {
            RossWeatherTheme { AppNavigation(container, openRequest) }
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
