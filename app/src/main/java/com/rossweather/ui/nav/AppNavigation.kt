package com.rossweather.ui.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.rossweather.AppContainer
import com.rossweather.BuildConfig
import com.rossweather.ui.locations.LocationsScreen
import com.rossweather.ui.locations.LocationsViewModel
import com.rossweather.ui.models.ModelsScreen
import com.rossweather.ui.models.ModelsViewModel
import com.rossweather.ui.radar.RadarScreen
import com.rossweather.ui.radar.RadarViewModel
import com.rossweather.ui.theme.AppIcons
import com.rossweather.ui.theme.Yaru
import com.rossweather.ui.today.TodayScreen
import com.rossweather.ui.today.TodayViewModel

private const val LOCATIONS_ROUTE = "localita"

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    Today("oggi", "Oggi", AppIcons.NavToday),
    Models("modelli", "Modelli", AppIcons.NavModels),
    Radar("radar", "Radar", AppIcons.NavRadar),
    More("altro", "Altro", AppIcons.NavMore),
}

@Composable
fun AppNavigation(container: AppContainer) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route

    fun goTo(tab: Tab) = nav.navigate(tab.route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    Column(Modifier.fillMaxSize().background(Yaru.Surface).statusBarsPadding().navigationBarsPadding()) {
        NavHost(nav, startDestination = Tab.Today.route, modifier = Modifier.weight(1f).background(Yaru.Background)) {
            composable(Tab.Today.route) {
                val vm: TodayViewModel = viewModel(
                    factory = viewModelFactory { initializer { TodayViewModel(container.locations, container.weather, container.deviceLocator) } },
                )
                val state by vm.state.collectAsStateWithLifecycle()
                TodayScreen(
                    state,
                    onSelect = vm::select,
                    onRefresh = vm::refresh,
                    onManageLocations = { nav.navigate(LOCATIONS_ROUTE) { launchSingleTop = true } },
                    onOpenModels = { goTo(Tab.Models) },
                )
            }
            composable(LOCATIONS_ROUTE) {
                val vm: LocationsViewModel = viewModel(
                    factory = viewModelFactory { initializer { LocationsViewModel(container.locations, container.deviceLocator) } },
                )
                val state by vm.state.collectAsStateWithLifecycle()
                val back: () -> Unit = { nav.popBackStack() }
                LocationsScreen(
                    state,
                    onBack = back,
                    onQuery = vm::onQuery,
                    onAdd = { vm.add(it, back) },
                    onSelect = { vm.select(it, back) },
                    onRemove = vm::remove,
                    onMove = vm::move,
                    onDeviceLocation = { vm.useDeviceLocation(it, back) },
                )
            }
            composable(Tab.Models.route) {
                val vm: ModelsViewModel = viewModel(
                    factory = viewModelFactory { initializer { ModelsViewModel(container.locations, container.weather) } },
                )
                val state by vm.state.collectAsStateWithLifecycle()
                ModelsScreen(
                    state,
                    onVariable = vm::setVariable,
                    onHorizon = vm::setHorizon,
                    onSelect = vm::select,
                    onHighlight = vm::toggleHighlight,
                )
            }
            composable(Tab.Radar.route) {
                val vm: RadarViewModel = viewModel(
                    factory = viewModelFactory { initializer { RadarViewModel(container.radar, container.locations, container.weather) } },
                )
                val state by vm.state.collectAsStateWithLifecycle()
                RadarScreen(
                    state,
                    onTogglePlay = vm::togglePlay,
                    onSeek = vm::seek,
                    onReload = vm::reload,
                    onVisible = vm::reloadIfStale,
                )
            }
            composable(Tab.More.route) {
                ComingSoon(
                    "Altro",
                    "Impostazioni e aggiornamenti: prossime fasi.\n\nDati meteo: Open-Meteo (CC BY 4.0).\nRadar: Radar-DPC – Dipartimento della Protezione Civile (CC BY-SA); riserva: RainViewer.\nMappa: OpenFreeMap, © OpenMapTiles, dati © OpenStreetMap.\nVersione ${BuildConfig.VERSION_NAME}.",
                )
            }
        }
        if (current != LOCATIONS_ROUTE) BottomBar(current, ::goTo)
    }
}

/** Barra in basso 64 dp, 4 voci, voce attiva con riga arancione sopra (come nel mockup). */
@Composable
private fun BottomBar(current: String?, onSelect: (Tab) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .background(Yaru.Surface)
            .drawBehind { drawLine(Yaru.Border, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) },
    ) {
        Tab.entries.forEach { tab ->
            val selected = current == tab.route
            val color = if (selected) Yaru.AccentText else Yaru.TextSecondary
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .semantics { this.selected = selected }
                    .clickable(role = Role.Tab) { onSelect(tab) }
                    .drawBehind {
                        if (selected) drawRect(Yaru.Accent, size = size.copy(height = 3.dp.toPx()))
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(tab.icon, null, tint = color, modifier = Modifier.size(24.dp))
                Spacer(Modifier.height(3.dp))
                Text(
                    tab.label,
                    color = color,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
private fun ComingSoon(title: String, text: String) {
    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxWidth().height(56.dp).background(Yaru.Surface).padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart,
        ) { Text(title, style = MaterialTheme.typography.titleLarge) }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Yaru.TextSecondary, modifier = Modifier.padding(16.dp))
    }
}
