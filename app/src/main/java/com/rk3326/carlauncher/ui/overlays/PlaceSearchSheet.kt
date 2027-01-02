package com.rk3326.carlauncher.ui.overlays

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rk3326.carlauncher.core.navigation.PlaceSearchResult
import com.rk3326.carlauncher.core.navigation.RouteSummaryEta
import com.rk3326.carlauncher.core.navigation.SavedPlace
import com.rk3326.carlauncher.core.speedcam.GeoMath
import com.rk3326.carlauncher.ui.theme.CarColors
import com.rk3326.carlauncher.ui.theme.LocalTrackColors
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val QUICK_POIS = listOf("АЗС", "Кафе", "Мойка", "Парковка", "Магазин", "Аптека", "Автосервис", "Шиномонтаж")

private enum class PlacePickMode {
    NAVIGATE,
    ADD_WAYPOINT,
    SET_HOME,
    SET_WORK,
}

@Composable
fun PlaceSearchSheet(
    results: List<PlaceSearchResult>,
    recentDestinations: List<PlaceSearchResult>,
    homePlace: SavedPlace?,
    workPlace: SavedPlace?,
    homeEta: RouteSummaryEta?,
    workEta: RouteSummaryEta?,
    favorites: List<SavedPlace>,
    carLat: Double,
    carLon: Double,
    isSearching: Boolean,
    showBackButton: Boolean,
    initialAddWaypointMode: Boolean = false,
    onSearch: (query: String, boundedOnly: Boolean) -> Unit,
    onSelectPlace: (PlaceSearchResult) -> Unit,
    onAddWaypoint: (PlaceSearchResult) -> Unit,
    onNavigateSaved: (SavedPlace) -> Unit,
    onSetHome: (PlaceSearchResult) -> Unit,
    onSetWork: (PlaceSearchResult) -> Unit,
    onSaveCurrentAsHome: () -> Unit,
    onSaveCurrentAsWork: () -> Unit,
    onToggleFavorite: (PlaceSearchResult) -> Unit,
    onRemoveFavorite: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val trackColors = LocalTrackColors.current
    var query by remember { mutableStateOf("") }
    var pickMode by remember(initialAddWaypointMode) {
        mutableStateOf(if (initialAddWaypointMode) PlacePickMode.ADD_WAYPOINT else PlacePickMode.NAVIGATE)
    }

    LaunchedEffect(query) {
        val trimmed = query.trim()
        if (trimmed.length >= 3) {
            delay(450L)
            onSearch(trimmed, false)
        }
    }

    val showingIdleLists = query.isBlank() && results.isEmpty()

    val isFavoritePlace: (Double, Double) -> Boolean = { lat, lon ->
        favorites.any { abs(it.lat - lat) < 0.0005 && abs(it.lon - lon) < 0.0005 }
    }

    val handleSelectResult: (PlaceSearchResult) -> Unit = { place ->
        when (pickMode) {
            PlacePickMode.NAVIGATE -> onSelectPlace(place)
            PlacePickMode.ADD_WAYPOINT -> onAddWaypoint(place)
            PlacePickMode.SET_HOME -> {
                onSetHome(place)
                pickMode = PlacePickMode.NAVIGATE
            }
            PlacePickMode.SET_WORK -> {
                onSetWork(place)
                pickMode = PlacePickMode.NAVIGATE
            }
        }
    }

    val handleSelectSaved: (SavedPlace) -> Unit = { saved ->
        if (pickMode == PlacePickMode.ADD_WAYPOINT) {
            onAddWaypoint(
                PlaceSearchResult(
                    name = saved.name,
                    subtitle = saved.subtitle,
                    lat = saved.lat,
                    lon = saved.lon,
                ),
            )
        } else {
            onNavigateSaved(saved)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE806080C))
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(28.dp))
                .background(CarColors.SurfaceCard)
                .padding(horizontal = 22.dp, vertical = 18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (showBackButton || pickMode != PlacePickMode.NAVIGATE) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0x16FFFFFF))
                            .clickable {
                                if (pickMode == PlacePickMode.SET_HOME || pickMode == PlacePickMode.SET_WORK) {
                                    pickMode = PlacePickMode.NAVIGATE
                                } else {
                                    onDismiss()
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Назад",
                            tint = CarColors.TextPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Text(
                    text = when (pickMode) {
                        PlacePickMode.NAVIGATE -> "Куда поедем?"
                        PlacePickMode.ADD_WAYPOINT -> "Заехать по пути"
                        PlacePickMode.SET_HOME -> "Указать адрес: Дом"
                        PlacePickMode.SET_WORK -> "Указать адрес: Работа"
                    },
                    color = CarColors.TextPrimary,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.weight(1f))
                if (pickMode == PlacePickMode.SET_HOME || pickMode == PlacePickMode.SET_WORK) {
                    OutlinedButton(
                        onClick = {
                            if (pickMode == PlacePickMode.SET_HOME) onSaveCurrentAsHome()
                            else onSaveCurrentAsWork()
                            pickMode = PlacePickMode.NAVIGATE
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(42.dp),
                    ) {
                        Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Текущее место", fontSize = 12.sp, maxLines = 1)
                    }
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0x16FFFFFF))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Закрыть",
                        tint = CarColors.TextSecondary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (pickMode == PlacePickMode.NAVIGATE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HomeWorkCard(
                        icon = Icons.Rounded.Home,
                        title = "Дом",
                        place = homePlace,
                        eta = homeEta,
                        onClick = {
                            if (homePlace != null) handleSelectSaved(homePlace)
                            else pickMode = PlacePickMode.SET_HOME
                        },
                        onEdit = { pickMode = PlacePickMode.SET_HOME },
                        modifier = Modifier.weight(1f),
                    )
                    HomeWorkCard(
                        icon = Icons.Rounded.Work,
                        title = "Работа",
                        place = workPlace,
                        eta = workEta,
                        onClick = {
                            if (workPlace != null) handleSelectSaved(workPlace)
                            else pickMode = PlacePickMode.SET_WORK
                        },
                        onEdit = { pickMode = PlacePickMode.SET_WORK },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(
                        when (pickMode) {
                            PlacePickMode.SET_HOME -> "Введите адрес дома…"
                            PlacePickMode.SET_WORK -> "Введите адрес работы…"
                            PlacePickMode.ADD_WAYPOINT -> "АЗС, кафе, магазин или адрес остановки…"
                            else -> "Адрес, дом или место…"
                        },
                        color = CarColors.TextSecondary,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = trackColors.accent,
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Очистить",
                            tint = CarColors.TextSecondary,
                            modifier = Modifier.clickable { query = "" },
                        )
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = { onSearch(query, false) },
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = trackColors.accent.copy(alpha = 0.6f),
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = CarColors.TextPrimary,
                    unfocusedTextColor = CarColors.TextPrimary,
                    focusedContainerColor = Color(0x1AFFFFFF),
                    unfocusedContainerColor = Color(0x12FFFFFF),
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(10.dp))

            if (pickMode == PlacePickMode.NAVIGATE || pickMode == PlacePickMode.ADD_WAYPOINT) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QUICK_POIS.forEach { poi ->
                        Box(
                            modifier = Modifier
                                .height(38.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color(0x14FFFFFF))
                                .clickable {
                                    query = poi
                                    onSearch(poi, true)
                                }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = poi,
                                color = CarColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            when {
                isSearching -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = trackColors.accent)
                    }
                }
                showingIdleLists && (favorites.isNotEmpty() || recentDestinations.isNotEmpty()) -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (favorites.isNotEmpty() && (pickMode == PlacePickMode.NAVIGATE || pickMode == PlacePickMode.ADD_WAYPOINT)) {
                            item {
                                Text(
                                    text = "Избранное",
                                    color = CarColors.TextSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(bottom = 2.dp),
                                )
                            }
                            items(favorites, key = { "fav_${it.id}" }) { fav ->
                                val dist = GeoMath.distanceMeters(carLat, carLon, fav.lat, fav.lon).roundToInt()
                                PlaceRow(
                                    name = fav.name,
                                    subtitle = fav.subtitle,
                                    distanceMeters = dist,
                                    icon = Icons.Rounded.Star,
                                    isFavorite = true,
                                    onClick = { handleSelectSaved(fav) },
                                    onToggleFavorite = { onRemoveFavorite(fav.id) },
                                )
                            }
                        }
                        if (recentDestinations.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Недавние",
                                    color = CarColors.TextSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(top = if (favorites.isNotEmpty()) 6.dp else 0.dp, bottom = 2.dp),
                                )
                            }
                            items(recentDestinations) { place ->
                                val dist = place.distanceMeters
                                    ?: GeoMath.distanceMeters(carLat, carLon, place.lat, place.lon).roundToInt()
                                PlaceRow(
                                    name = place.name,
                                    subtitle = place.subtitle,
                                    distanceMeters = dist,
                                    icon = Icons.Rounded.History,
                                    isFavorite = isFavoritePlace(place.lat, place.lon),
                                    onClick = { handleSelectResult(place) },
                                    onToggleFavorite = { onToggleFavorite(place) },
                                )
                            }
                        }
                    }
                }
                results.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = when (pickMode) {
                                PlacePickMode.NAVIGATE -> "Введите адрес, выберите категорию выше или тапните точку на карте"
                                PlacePickMode.ADD_WAYPOINT -> "Введите адрес остановки или выберите категорию выше (АЗС, Кафе…)"
                                else -> "Введите адрес или нажмите «Текущее место» сверху"
                            },
                            color = CarColors.TextSecondary,
                            fontSize = 15.sp,
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(results) { place ->
                            val dist = place.distanceMeters
                                ?: GeoMath.distanceMeters(carLat, carLon, place.lat, place.lon).roundToInt()
                            PlaceRow(
                                name = place.name,
                                subtitle = place.subtitle,
                                distanceMeters = dist,
                                icon = Icons.Rounded.Place,
                                isFavorite = isFavoritePlace(place.lat, place.lon),
                                onClick = { handleSelectResult(place) },
                                onToggleFavorite = { onToggleFavorite(place) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeWorkCard(
    icon: ImageVector,
    title: String,
    place: SavedPlace?,
    eta: RouteSummaryEta?,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val trackColors = LocalTrackColors.current
    val etaMin = eta?.let { (it.durationSeconds / 60).coerceAtLeast(1) }
    val etaColor = when {
        (eta?.trafficDelaySeconds ?: 0) >= 600 -> CarColors.OverspeedRed
        (eta?.trafficDelaySeconds ?: 0) >= 300 -> CarColors.WarningAmber
        else -> trackColors.accent
    }

    Row(
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0x12FFFFFF))
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(trackColors.accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = trackColors.accent,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    color = CarColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                if (etaMin != null) {
                    Text(
                        text = "$etaMin мин",
                        color = etaColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(etaColor.copy(alpha = 0.16f))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
            Text(
                text = place?.name ?: "Задать адрес",
                color = CarColors.TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = "Изменить $title",
                tint = CarColors.TextMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun PlaceRow(
    name: String,
    subtitle: String,
    distanceMeters: Int,
    icon: ImageVector,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val trackColors = LocalTrackColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0x0DFFFFFF))
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(trackColors.accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (icon == Icons.Rounded.Star) CarColors.WarningAmber else trackColors.accent,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                color = CarColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = CarColors.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = formatPlaceDistance(distanceMeters),
            color = trackColors.accent,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            style = TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1,
        )
        IconButton(onClick = onToggleFavorite, modifier = Modifier.size(38.dp)) {
            Icon(
                imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                contentDescription = "Избранное",
                tint = if (isFavorite) CarColors.WarningAmber else CarColors.TextMuted,
                modifier = Modifier.size(20.dp),
            )
        }
        Icon(
            imageVector = Icons.Rounded.Navigation,
            contentDescription = "Маршрут",
            tint = trackColors.accent,
            modifier = Modifier
                .padding(end = 6.dp)
                .size(19.dp),
        )
    }
}

private fun formatPlaceDistance(meters: Int): String = when {
    meters < 1000 -> "$meters м"
    meters < 10_000 -> String.format(Locale.US, "%.1f км", meters / 1000.0).replace('.', ',')
    else -> "${(meters / 1000.0).roundToInt()} км"
}
