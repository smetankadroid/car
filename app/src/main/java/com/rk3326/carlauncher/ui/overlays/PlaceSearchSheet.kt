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
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rk3326.carlauncher.core.navigation.PlaceSearchResult
import com.rk3326.carlauncher.core.speedcam.GeoMath
import com.rk3326.carlauncher.ui.theme.CarColors
import com.rk3326.carlauncher.ui.theme.LocalTrackColors
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

private val QUICK_POIS = listOf("АЗС", "Кафе", "Мойка", "Парковка", "Магазин", "Аптека", "Автосервис")

@Composable
fun PlaceSearchSheet(
    results: List<PlaceSearchResult>,
    recentDestinations: List<PlaceSearchResult>,
    carLat: Double,
    carLon: Double,
    isSearching: Boolean,
    showBackButton: Boolean,
    onSearch: (query: String, boundedOnly: Boolean) -> Unit,
    onSelectPlace: (PlaceSearchResult) -> Unit,
    onDismiss: () -> Unit,
) {
    val trackColors = LocalTrackColors.current
    var query by remember { mutableStateOf("") }

    // Instant debounced Russian address/POI search (RoutingClient keeps POI queries strictly local)
    LaunchedEffect(query) {
        val trimmed = query.trim()
        if (trimmed.length >= 3) {
            delay(450L)
            onSearch(trimmed, false)
        }
    }

    val showingRecents = query.isBlank() && results.isEmpty()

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
                if (showBackButton) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0x16FFFFFF))
                            .clickable(onClick = onDismiss),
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
                    text = "Куда поедем?",
                    color = CarColors.TextPrimary,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.weight(1f))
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

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Адрес, дом или место…", color = CarColors.TextSecondary) },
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

            Spacer(modifier = Modifier.height(12.dp))

            when {
                isSearching -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = trackColors.accent)
                    }
                }
                showingRecents && recentDestinations.isNotEmpty() -> {
                    Text(
                        text = "Недавние",
                        color = CarColors.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                    PlaceList(
                        items = recentDestinations,
                        carLat = carLat,
                        carLon = carLon,
                        isRecent = true,
                        onSelectPlace = onSelectPlace,
                    )
                }
                results.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Введите адрес, выберите категорию выше или тапните точку на карте",
                            color = CarColors.TextSecondary,
                            fontSize = 15.sp,
                        )
                    }
                }
                else -> {
                    PlaceList(
                        items = results,
                        carLat = carLat,
                        carLon = carLon,
                        isRecent = false,
                        onSelectPlace = onSelectPlace,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaceList(
    items: List<PlaceSearchResult>,
    carLat: Double,
    carLon: Double,
    isRecent: Boolean,
    onSelectPlace: (PlaceSearchResult) -> Unit,
) {
    val trackColors = LocalTrackColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(items) { place ->
            val distanceMeters = place.distanceMeters
                ?: GeoMath.distanceMeters(carLat, carLon, place.lat, place.lon).roundToInt()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0x0DFFFFFF))
                    .clickable { onSelectPlace(place) }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(trackColors.accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isRecent) Icons.Rounded.History else Icons.Rounded.Place,
                        contentDescription = null,
                        tint = trackColors.accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = place.name,
                        color = CarColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (place.subtitle.isNotBlank()) {
                        Text(
                            text = place.subtitle,
                            color = CarColors.TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = formatPlaceDistance(distanceMeters),
                    color = trackColors.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Rounded.Navigation,
                    contentDescription = "Маршрут",
                    tint = trackColors.accent,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

private fun formatPlaceDistance(meters: Int): String = when {
    meters < 1000 -> "$meters м"
    meters < 10_000 -> String.format(Locale.US, "%.1f км", meters / 1000.0).replace('.', ',')
    else -> "${(meters / 1000.0).roundToInt()} км"
}
