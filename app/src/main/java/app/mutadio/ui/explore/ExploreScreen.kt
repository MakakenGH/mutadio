package app.mutadio.ui.explore

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.mutadio.core.explore.HomeFeed
import app.mutadio.core.model.Station
import app.mutadio.core.model.StationFilters
import app.mutadio.ui.common.OfflineBadge
import app.mutadio.ui.common.SectionHeader
import app.mutadio.ui.common.StationRow
import app.mutadio.ui.common.Stock
import app.mutadio.ui.common.TerminalAction
import app.mutadio.ui.common.terminalClickable
import app.mutadio.ui.theme.LocalMutadioPalette
import app.mutadio.ui.theme.MutadioType

private enum class PickerKind { COUNTRY, LANGUAGE, GENRE }

/**
 * Explore: search, pickers, map preview, discovery rails and the dial. The
 * screen is stateless; pickers apply through [onApplyFilters], never through
 * extra callbacks.
 */
@Composable
fun ExploreScreen(
    state: ExploreUiState,
    onQueryChange: (String) -> Unit,
    onOpenStation: (Station) -> Unit,
    onToggleFavourite: (Station) -> Unit,
    onOpenMap: () -> Unit,
    onOpenFilters: () -> Unit,
    onCloseFilters: () -> Unit,
    onApplyFilters: (StationFilters) -> Unit,
    onSpin: () -> Unit,
    favouriteIds: Set<String> = emptySet(),
) {
    val palette = LocalMutadioPalette.current
    var picker by remember { mutableStateOf<PickerKind?>(null) }
    var expandedRails by remember { mutableStateOf<Set<String>>(emptySet()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        SearchField(query = state.query, onQueryChange = onQueryChange)
        Spacer(modifier = Modifier.height(8.dp))
        PickerRow(
            state = state,
            onPick = { picker = it },
            onOpenFilters = onOpenFilters,
        )
        Spacer(modifier = Modifier.height(16.dp))
        MapPreview(onClick = onOpenMap)
        Spacer(modifier = Modifier.height(16.dp))

        if (state.fromCache) {
            OfflineBadge()
            Spacer(modifier = Modifier.height(10.dp))
        }
        state.error?.let { error ->
            Text(
                text = "! $error",
                style = MutadioType.meta,
                color = palette.error,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (state.query.isBlank()) {
            ExploreRails(
                home = state.home,
                isLoading = state.isLoading,
                hasError = state.error != null,
                expandedRails = expandedRails,
                onToggleRail = { title ->
                    expandedRails = if (title in expandedRails) {
                        expandedRails - title
                    } else {
                        expandedRails + title
                    }
                },
                onOpenStation = onOpenStation,
                onToggleFavourite = onToggleFavourite,
                favouriteIds = favouriteIds,
            )
        } else {
            SearchResults(
                state = state,
                onOpenStation = onOpenStation,
                onToggleFavourite = onToggleFavourite,
                favouriteIds = favouriteIds,
            )
        }

        Spacer(modifier = Modifier.height(20.dp))
        TerminalAction(
            label = "SPIN THE DIAL",
            onClick = onSpin,
            modifier = Modifier.testTag("spin"),
        )
        Spacer(modifier = Modifier.height(8.dp))
    }

    when (picker) {
        PickerKind.COUNTRY -> PickerSheet(
            title = "Country",
            options = buildList {
                add(PickerOption(value = null, label = "ANY COUNTRY"))
                state.countries.forEach { country ->
                    add(
                        PickerOption(
                            value = country.code,
                            label = "${country.name.uppercase()} · ${country.stationCount}",
                        ),
                    )
                }
            },
            selected = state.filters.countryCode,
            onSelect = { value ->
                picker = null
                onApplyFilters(state.filters.copy(countryCode = value))
            },
            onDismiss = { picker = null },
        )

        PickerKind.LANGUAGE -> PickerSheet(
            title = "Language",
            options = buildList {
                add(PickerOption(value = null, label = "ANY LANGUAGE"))
                state.languages.forEach { language ->
                    add(
                        PickerOption(
                            value = language.name,
                            label = "${language.name.uppercase()} · ${language.stationCount}",
                        ),
                    )
                }
            },
            selected = state.filters.language,
            onSelect = { value ->
                picker = null
                onApplyFilters(state.filters.copy(language = value))
            },
            onDismiss = { picker = null },
        )

        PickerKind.GENRE -> PickerSheet(
            title = "Genre",
            options = buildList {
                add(PickerOption(value = null, label = "ANY GENRE"))
                state.genres.forEach { genre ->
                    add(PickerOption(value = genre, label = genre.uppercase()))
                }
            },
            selected = state.filters.genreTag,
            onSelect = { value ->
                picker = null
                onApplyFilters(state.filters.copy(genreTag = value))
            },
            onDismiss = { picker = null },
        )

        null -> Unit
    }

    if (state.showFilters) {
        FilterSheet(
            filters = state.filters,
            onDismiss = onCloseFilters,
            onApply = onApplyFilters,
        )
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    val palette = LocalMutadioPalette.current
    val focusManager = LocalFocusManager.current

    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = MutadioType.body.copy(color = palette.bright),
        cursorBrush = SolidColor(palette.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .border(width = 1.dp, color = palette.line)
            .padding(start = 12.dp)
            .testTag("search-field"),
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "›",
                    style = MutadioType.body,
                    color = palette.dim,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = "SEARCH STATIONS",
                            style = MutadioType.body,
                            color = palette.dim,
                        )
                    }
                    innerTextField()
                }
                if (query.isNotEmpty()) {
                    ClearSearchButton(
                        focusManager = focusManager,
                        onClick = { onQueryChange("") },
                    )
                }
            }
        },
    )
}

@Composable
private fun ClearSearchButton(focusManager: FocusManager, onClick: () -> Unit) {
    val palette = LocalMutadioPalette.current

    Box(
        modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics { contentDescription = "Clear search" }
            .testTag("search-clear")
            .terminalClickable(
                onClick = {
                    focusManager.clearFocus()
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "×",
            style = MutadioType.title,
            color = palette.mid,
        )
    }
}

@Composable
private fun PickerRow(
    state: ExploreUiState,
    onPick: (PickerKind) -> Unit,
    onOpenFilters: () -> Unit,
) {
    val countryLabel = state.filters.countryCode?.let { code ->
        state.countries.firstOrNull { it.code == code }?.name ?: code
    } ?: "COUNTRY"
    val languageLabel = state.filters.language ?: "LANGUAGE"
    val genreLabel = state.filters.genreTag ?: "GENRE"
    val filtersActive = state.filters.codec != null ||
        state.filters.minBitrateKbps != 0 ||
        !state.filters.httpsOnly ||
        !state.filters.includeHls

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FilterChip(
            label = countryLabel,
            active = state.filters.countryCode != null,
            onClick = { onPick(PickerKind.COUNTRY) },
            modifier = Modifier.testTag("picker-country"),
        )
        FilterChip(
            label = languageLabel,
            active = state.filters.language != null,
            onClick = { onPick(PickerKind.LANGUAGE) },
            modifier = Modifier.testTag("picker-language"),
        )
        FilterChip(
            label = genreLabel,
            active = state.filters.genreTag != null,
            onClick = { onPick(PickerKind.GENRE) },
            modifier = Modifier.testTag("picker-genre"),
        )
        FilterChip(
            label = "FILTERS",
            active = filtersActive,
            onClick = onOpenFilters,
            modifier = Modifier.testTag("open-filters"),
        )
    }
}

@Composable
private fun FilterChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMutadioPalette.current

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .border(width = 1.dp, color = if (active) palette.accent else palette.line)
            .terminalClickable(onClick = onClick)
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label.uppercase(),
            style = MutadioType.meta,
            color = if (active) palette.accent else palette.mid,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MapPreview(onClick: () -> Unit) {
    val palette = LocalMutadioPalette.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(132.dp)
            .background(palette.surface)
            .border(width = 1.dp, color = palette.line)
            .semantics { contentDescription = "Open world map" }
            .terminalClickable(onClick = onClick)
            .testTag("map-preview"),
    ) {
        MapDots(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp),
        ) {
            Text(
                text = "THE WORLD",
                style = MutadioType.title,
                color = palette.accent,
            )
            Text(
                text = "TAP TO EXPLORE",
                style = MutadioType.micro,
                color = palette.dim,
            )
        }
        Text(
            text = "MAP",
            style = MutadioType.micro,
            color = palette.dim,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp),
        )
    }
}

@Composable
private fun MapDots(modifier: Modifier = Modifier) {
    val palette = LocalMutadioPalette.current

    Canvas(modifier = modifier.clearAndSetSemantics { }) {
        val columns = 32
        val rows = 10
        val stepX = size.width / columns
        val stepY = size.height / rows
        val dot = 1.5.dp.toPx()
        for (row in 0 until rows) {
            for (column in 0 until columns) {
                val wobble = ((column * 7 + row * 11) % 13)
                if (wobble < 4) continue
                drawRect(
                    color = palette.dim.copy(alpha = 0.55f),
                    topLeft = androidx.compose.ui.geometry.Offset(
                        x = column * stepX + stepX / 2f - dot / 2f,
                        y = row * stepY + stepY / 2f - dot / 2f,
                    ),
                    size = androidx.compose.ui.geometry.Size(dot, dot),
                )
            }
        }
    }
}

@Composable
private fun ExploreRails(
    home: HomeFeed?,
    isLoading: Boolean,
    hasError: Boolean,
    expandedRails: Set<String>,
    onToggleRail: (String) -> Unit,
    onOpenStation: (Station) -> Unit,
    onToggleFavourite: (Station) -> Unit,
    favouriteIds: Set<String>,
) {
    if (home == null) {
        if (!hasError) Stock()
        return
    }

    val rails = listOf(
        "TRENDING" to home.trending,
        "MOST LOVED" to home.loved,
        "BEST QUALITY" to home.quality,
        "RECENTLY VERIFIED" to home.verified,
    ).filter { (_, stations) -> stations.isNotEmpty() }

    if (rails.isEmpty()) {
        if (!isLoading && !hasError) {
            EmptyMessage(
                title = "NO STATIONS MATCH",
                detail = "Try another country, genre or the dial.",
            )
        }
        return
    }

    rails.forEachIndexed { index, (title, stations) ->
        if (index > 0) Spacer(modifier = Modifier.height(12.dp))
        val expanded = title in expandedRails
        SectionHeader(
            title = title,
            action = if (expanded) "LESS" else "ALL",
            onAction = { onToggleRail(title) },
        )
        if (expanded) {
            Column {
                stations.forEachIndexed { stationIndex, station ->
                    StationRow(
                        station = station,
                        isFavourite = station.id in favouriteIds,
                        onOpen = { onOpenStation(station) },
                        onToggleFavourite = { onToggleFavourite(station) },
                    )
                    if (stationIndex < stations.lastIndex) {
                        HorizontalDivider(thickness = 1.dp, color = LocalMutadioPalette.current.line)
                    }
                }
            }
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(stations, key = { it.id }) { station ->
                    StationRow(
                        station = station,
                        isFavourite = station.id in favouriteIds,
                        onOpen = { onOpenStation(station) },
                        onToggleFavourite = { onToggleFavourite(station) },
                        modifier = Modifier.width(312.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchResults(
    state: ExploreUiState,
    onOpenStation: (Station) -> Unit,
    onToggleFavourite: (Station) -> Unit,
    favouriteIds: Set<String>,
) {
    val palette = LocalMutadioPalette.current

    when {
        state.results.isEmpty() && state.isLoading -> Stock()

        state.results.isEmpty() && state.error == null -> EmptyMessage(
            title = "NO STATIONS MATCH",
            detail = "Nothing on the air for that search.",
        )

        state.results.isNotEmpty() -> {
            SectionHeader(
                title = "STATIONS",
                action = state.results.size.toString(),
            )
            state.results.forEachIndexed { index, station ->
                StationRow(
                    station = station,
                    isFavourite = station.id in favouriteIds,
                    onOpen = { onOpenStation(station) },
                    onToggleFavourite = { onToggleFavourite(station) },
                )
                if (index < state.results.lastIndex) {
                    HorizontalDivider(thickness = 1.dp, color = palette.line)
                }
            }
        }
    }
}

@Composable
private fun EmptyMessage(title: String, detail: String) {
    val palette = LocalMutadioPalette.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MutadioType.title.copy(fontWeight = FontWeight.Medium),
            color = palette.mid,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = detail,
            style = MutadioType.meta,
            color = palette.dim,
            textAlign = TextAlign.Center,
        )
    }
}
