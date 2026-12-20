package com.rossweather.ui.nav

import com.rossweather.ui.climate.ClimateScreen
import com.rossweather.ui.climate.ClimateViewModel
import com.rossweather.ui.rivers.RiversScreen
import com.rossweather.ui.rivers.RiversViewModel
import com.rossweather.ui.day.DayScreen
import com.rossweather.ui.day.DayViewModel
import com.rossweather.weather.Units
import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.content.ContextCompat
import com.rossweather.data.local.NotificationSettings
import com.rossweather.ui.more.NotificationActions
import com.rossweather.ui.more.NotificationsUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.rossweather.MainActivity
import com.rossweather.ui.more.MoreActions
import com.rossweather.ui.more.MoreScreen
import com.rossweather.ui.more.MoreUi
import com.rossweather.update.UpdateState
import com.rossweather.update.UpdateWorker
import kotlinx.coroutines.flow.MutableStateFlow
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
private const val DAY_ROUTE = "giorno"
private const val CLIMATE_ROUTE = "clima"
private const val RIVERS_ROUTE = "fiumi"

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    Today("oggi", "Today", AppIcons.NavToday),
    Models("modelli", "Models", AppIcons.NavModels),
    Radar("radar", "Radar", AppIcons.NavRadar),
    More("altro", "More", AppIcons.NavMore),
}

@Composable
fun AppNavigation(container: AppContainer, openRequest: MutableStateFlow<String?>) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route
    val updates = container.updates
    val available by updates.available.collectAsStateWithLifecycle(null)
    var bannerDismissed by rememberSaveable { mutableStateOf(false) }

    fun goTo(tab: Tab) = nav.navigate(tab.route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    val open by openRequest.collectAsStateWithLifecycle()
    LaunchedEffect(open) {
        when (open) {
            MainActivity.OPEN_MORE -> goTo(Tab.More)
            MainActivity.OPEN_MODELS -> goTo(Tab.Models)
            null -> {}
            else -> goTo(Tab.Today)
        }
        openRequest.value = null
    }

    Column(Modifier.fillMaxSize().background(Yaru.Surface).statusBarsPadding().navigationBarsPadding()) {
        NavHost(nav, startDestination = Tab.Today.route, modifier = Modifier.weight(1f).background(Yaru.Background)) {
            composable(Tab.Today.route) {
                val vm: TodayViewModel = viewModel(
                    factory = viewModelFactory { initializer { TodayViewModel(container.locations, container.weather, container.deviceLocator, container.alerts, container.climate, container.rivers, container.observations) } },
                )
                val state by vm.state.collectAsStateWithLifecycle()
                TodayScreen(
                    state,
                    onSelect = vm::select,
                    onRefresh = vm::refresh,
                    onManageLocations = { nav.navigate(LOCATIONS_ROUTE) { launchSingleTop = true } },
                    onOpenModels = { goTo(Tab.Models) },
                    onOpenDay = { date -> nav.navigate("$DAY_ROUTE/$date") { launchSingleTop = true } },
                    onOpenClimate = { nav.navigate(CLIMATE_ROUTE) { launchSingleTop = true } },
                    onRetryClimate = vm::retryClimate,
                    onOpenRivers = { nav.navigate(RIVERS_ROUTE) { launchSingleTop = true } },
                )
            }
            composable("$DAY_ROUTE/{date}") { backStack ->
                val start = backStack.arguments?.getString("date").orEmpty()
                val vm: DayViewModel = viewModel(
                    factory = viewModelFactory { initializer { DayViewModel(container.locations, container.weather, container.climate, start) } },
                )
                val state by vm.state.collectAsStateWithLifecycle()
                DayScreen(
                    state,
                    onBack = { nav.popBackStack() },
                    onShow = vm::show,
                    onCompareModels = { date ->
                        container.modelsFocus.value = date
                        goTo(Tab.Models)
                    },
                )
            }
            composable(CLIMATE_ROUTE) {
                val vm: ClimateViewModel = viewModel(
                    factory = viewModelFactory { initializer { ClimateViewModel(container.locations, container.weather, container.climate) } },
                )
                val state by vm.state.collectAsStateWithLifecycle()
                ClimateScreen(state, onBack = { nav.popBackStack() })
            }
            composable(RIVERS_ROUTE) {
                val vm: RiversViewModel = viewModel(
                    factory = viewModelFactory { initializer { RiversViewModel(container.locations, container.rivers) } },
                )
                val state by vm.state.collectAsStateWithLifecycle()
                RiversScreen(state, onBack = { nav.popBackStack() }, onRefresh = vm::refresh)
            }
            composable(LOCATIONS_ROUTE) {
                val vm: LocationsViewModel = viewModel(
                    factory = viewModelFactory { initializer { LocationsViewModel(container.locations, container.deviceLocator, container.climate::forget) } },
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
                    factory = viewModelFactory { initializer { ModelsViewModel(container.locations, container.weather, container.modelsFocus) } },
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
            composable(Tab.More.route) { MoreRoute(container) }
        }
        val update = available
        if (current == Tab.Today.route && update != null && !bannerDismissed) {
            UpdateBanner(update.versionName, onOpen = { goTo(Tab.More) }, onDismiss = { bannerDismissed = true })
        }
        if (current != LOCATIONS_ROUTE && current != CLIMATE_ROUTE && current != RIVERS_ROUTE && current?.startsWith(DAY_ROUTE) != true) BottomBar(current, badge = if (available != null) Tab.More else null, onSelect = ::goTo)
    }
}

/** Barra in basso 64 dp, 4 voci, voce attiva con riga arancione sopra (come nel mockup). */
@Composable
private fun BottomBar(current: String?, badge: Tab?, onSelect: (Tab) -> Unit) {
    val border = Yaru.Border
    val accent = Yaru.Accent
    Row(
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .background(Yaru.Surface)
            .drawBehind { drawLine(border, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) },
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
                        if (selected) drawRect(accent, size = size.copy(height = 3.dp.toPx()))
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box {
                    Icon(tab.icon, null, tint = color, modifier = Modifier.size(24.dp))
                    if (tab == badge) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 3.dp, y = (-2).dp)
                                .size(9.dp)
                                .background(Yaru.Accent, CircleShape)
                                .semantics { contentDescription = "Update available" },
                        )
                    }
                }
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

/** Schermata Altro: stato aggiornamenti, permesso notifiche, attribuzioni. */
@Composable
private fun MoreRoute(container: AppContainer) {
    val updates = container.updates
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by updates.state.collectAsStateWithLifecycle()
    val available by updates.available.collectAsStateWithLifecycle(null)
    val lastCheck by updates.lastCheck.collectAsStateWithLifecycle(null)
    val notifySettings by container.settings.notifications.collectAsStateWithLifecycle(NotificationSettings())
    val selected by container.locations.selected.collectAsStateWithLifecycle(null)
    val units by Units.flow.collectAsStateWithLifecycle()
    val clockAnimation by container.settings.clockAnimation.collectAsStateWithLifecycle(true)
    val covered by produceState<Boolean?>(null, selected?.id) {
        value = selected?.let { loc -> withContext(Dispatchers.Default) { container.alerts.zones.zoneAt(loc.latitude, loc.longitude) != null } }
    }
    val inPiedmont by produceState<Boolean?>(null, selected?.id) {
        value = selected?.let { loc -> container.rivers.stationsFor(loc.latitude, loc.longitude).isNotEmpty() }
    }
    var notifyAllowed by remember { mutableStateOf(UpdateWorker.canNotify(context)) }
    var askedOnce by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        notifyAllowed = UpdateWorker.canNotify(context)
        onPauseOrDispose { }
    }
    val openSystemSettings = {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            )
        }
    }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifyAllowed = granted && UpdateWorker.canNotify(context)
    }
    MoreScreen(
        MoreUi(
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            updatesEnabled = updates.enabled,
            state = state,
            available = available,
            lastCheck = lastCheck,
            notifications = NotificationsUi(notifySettings, notifyAllowed, selected?.name, covered, inPiedmont),
            units = units,
            clockAnimation = clockAnimation,
        ),
        MoreActions(
            onCheck = updates::checkNow,
            onUpdate = updates::start,
            onCancel = updates::cancel,
            onGrantInstall = { runCatching { context.startActivity(updates.permissionIntent()) } },
            onConfirmInstall = {
                (state as? UpdateState.NeedsConfirmation)?.intent?.let { runCatching { context.startActivity(it) } }
            },
            notifications = NotificationActions(
                onChange = { change -> scope.launch { container.settings.updateNotifications(change) } },
                // Prima volta: richiesta di Android; se negato o spento a mano, le impostazioni di sistema.
                onAllow = {
                    val granted = Build.VERSION.SDK_INT < 33 ||
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                    if (!granted && !askedOnce) {
                        askedOnce = true
                        askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        openSystemSettings()
                    }
                },
                onPickTime = {
                    val m = notifySettings.summaryMinutes
                    TimePickerDialog(context, { _, h, min ->
                        scope.launch { container.settings.updateNotifications { it.copy(summaryMinutes = h * 60 + min) } }
                    }, m / 60, m % 60, true).show()
                },
            ),
            onUnits = { u -> scope.launch { container.settings.setUnits(u) } },
            onClockAnimation = { on -> scope.launch { container.settings.setClockAnimation(on) } },
        ),
    )
}

/** Avviso sopra la barra in basso, solo nella schermata Oggi. */
@Composable
private fun UpdateBanner(versionName: String, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val border = Yaru.Border
    Row(
        Modifier
            .fillMaxWidth()
            .background(Yaru.Surface)
            .drawBehind { drawLine(border, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }
            .clickable(onClickLabel = "Open updates", onClick = onOpen)
            .heightIn(min = 48.dp)
            .padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(Yaru.Accent, CircleShape))
        Spacer(Modifier.width(10.dp))
        Text("Version $versionName is available", style = MaterialTheme.typography.bodySmall, color = Yaru.Text, modifier = Modifier.weight(1f))
        Text("View", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = Yaru.AccentText)
        Box(
            Modifier.size(48.dp).clickable(onClickLabel = "Dismiss", onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) { Icon(AppIcons.Close, null, tint = Yaru.TextSecondary, modifier = Modifier.size(18.dp)) }
    }
}
