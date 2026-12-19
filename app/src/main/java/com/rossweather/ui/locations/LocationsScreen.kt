package com.rossweather.ui.locations

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rossweather.ui.common.CardShape
import com.rossweather.ui.common.YaruCard
import com.rossweather.ui.theme.AppIcons
import com.rossweather.ui.theme.Yaru
import com.rossweather.weather.PlaceResult
import com.rossweather.weather.SavedLocation

@Composable
fun LocationsScreen(
    state: LocationsState,
    onBack: () -> Unit,
    onQuery: (String) -> Unit,
    onAdd: (PlaceResult) -> Unit,
    onSelect: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    onMove: (Long, Int) -> Unit,
    onDeviceLocation: (Boolean) -> Unit,
) {
    val border = Yaru.Border
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        onDeviceLocation(granted)
    }
    Column(Modifier.fillMaxSize().background(Yaru.Background).imePadding()) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(Yaru.Surface)
                .drawBehind { drawLine(border, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(AppIcons.Back, "Back", tint = Yaru.Text, modifier = Modifier.size(22.dp)) }
            Text("Locations", style = MaterialTheme.typography.titleLarge)
        }

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQuery,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search for a city", color = Yaru.TextSecondary) },
                    leadingIcon = { Icon(AppIcons.Search, null, tint = Yaru.TextSecondary, modifier = Modifier.size(20.dp)) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { onQuery("") }) {
                                Icon(AppIcons.Close, "Clear", tint = Yaru.TextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = CardShape,
                    textStyle = MaterialTheme.typography.bodyLarge,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Search),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Yaru.Accent,
                        unfocusedBorderColor = Yaru.Border,
                        focusedContainerColor = Yaru.Surface,
                        unfocusedContainerColor = Yaru.Surface,
                        cursorColor = Yaru.Accent,
                    ),
                )
            }

            if (state.query.trim().length >= 2) {
                item { SearchResults(state.search, onAdd) }
            } else {
                item {
                    YaruCard(padding = PaddingValues(0.dp)) {
                        ActionRow(
                            icon = AppIcons.Locate,
                            title = "Use my location",
                            subtitle = state.locateError
                                ?: if (state.saved.any { it.isDevice }) "Already in the list: tap to update and select it"
                                else "The forecast follows the phone's location",
                            subtitleIsError = state.locateError != null,
                            busy = state.locating,
                            onClick = { permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
                        )
                    }
                }
                item {
                    Text("Saved locations", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
                }
                item {
                    YaruCard(padding = PaddingValues(0.dp)) {
                        state.saved.forEachIndexed { i, loc ->
                            if (i > 0) HorizontalDivider(color = Yaru.Border)
                            SavedRow(
                                loc = loc,
                                selected = loc.id == state.selectedId,
                                canMoveUp = i > 0,
                                canMoveDown = i < state.saved.lastIndex,
                                canRemove = state.saved.size > 1,
                                onSelect = { onSelect(loc.id) },
                                onMove = { onMove(loc.id, it) },
                                onRemove = { onRemove(loc.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResults(search: SearchState, onAdd: (PlaceResult) -> Unit) {
    YaruCard(padding = PaddingValues(0.dp)) {
        when (search) {
            SearchState.Idle, SearchState.Loading -> Box(Modifier.fillMaxWidth().padding(20.dp), Alignment.Center) {
                CircularProgressIndicator(color = Yaru.Accent, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
            }
            is SearchState.Error -> Text(search.message, style = MaterialTheme.typography.bodyMedium, color = Yaru.AccentText, modifier = Modifier.padding(16.dp))
            is SearchState.Results -> if (search.places.isEmpty()) {
                Text("No locations found", style = MaterialTheme.typography.bodyMedium, color = Yaru.TextSecondary, modifier = Modifier.padding(16.dp))
            } else {
                search.places.forEachIndexed { i, p ->
                    if (i > 0) HorizontalDivider(color = Yaru.Border)
                    ActionRow(icon = AppIcons.Plus, title = p.name, subtitle = p.subtitle, onClick = { onAdd(p) })
                }
            }
        }
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    subtitleIsError: Boolean = false,
    busy: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = !busy, onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) CircularProgressIndicator(color = Yaru.Accent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        else Icon(icon, null, tint = Yaru.AccentText, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (subtitleIsError) Yaru.AccentText else Yaru.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SavedRow(
    loc: SavedLocation,
    selected: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    canRemove: Boolean,
    onSelect: () -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onSelect).heightIn(min = 56.dp).padding(start = 14.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (loc.isDevice) AppIcons.Locate else AppIcons.Pin,
            null,
            tint = if (selected) Yaru.AccentText else Yaru.TextSecondary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                loc.name,
                style = MaterialTheme.typography.bodyLarge,
                color = if (selected) Yaru.AccentText else Yaru.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            loc.region?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        IconButton(onClick = { onMove(-1) }, enabled = canMoveUp) {
            Icon(AppIcons.Up, "Move up", tint = if (canMoveUp) Yaru.TextSecondary else Yaru.Border, modifier = Modifier.size(20.dp))
        }
        IconButton(onClick = { onMove(1) }, enabled = canMoveDown) {
            Icon(AppIcons.Down, "Move down", tint = if (canMoveDown) Yaru.TextSecondary else Yaru.Border, modifier = Modifier.size(20.dp))
        }
        IconButton(onClick = onRemove, enabled = canRemove) {
            Icon(AppIcons.Trash, "Delete ${loc.name}", tint = if (canRemove) Yaru.TextSecondary else Yaru.Border, modifier = Modifier.size(20.dp))
        }
    }
}
