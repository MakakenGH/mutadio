package app.mutadio.ui.explore

import app.mutadio.core.explore.HomeFeed
import app.mutadio.core.model.Station
import app.mutadio.core.model.StationFilters
import app.mutadio.core.net.CountryOption
import app.mutadio.core.net.LanguageOption

/**
 * Everything the Explore screen renders. Search text and filters update
 * immediately; [results] and [home] hold whichever surface is current.
 */
data class ExploreUiState(
    val query: String = "",
    val filters: StationFilters = StationFilters(),
    val home: HomeFeed? = null,
    val results: List<Station> = emptyList(),
    val countries: List<CountryOption> = emptyList(),
    val languages: List<LanguageOption> = emptyList(),
    val genres: List<String> = emptyList(),
    val isLoading: Boolean = false,
    val isQueryPending: Boolean = false,
    val fromCache: Boolean = false,
    val error: String? = null,
    val showFilters: Boolean = false,
)
