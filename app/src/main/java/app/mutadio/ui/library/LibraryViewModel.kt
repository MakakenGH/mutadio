package app.mutadio.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mutadio.core.data.LibraryRepository
import app.mutadio.core.data.LibrarySnapshot
import app.mutadio.core.data.SavedStation
import app.mutadio.core.model.Station
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Favourites and recents, each newest first. */
data class LibraryUiState(
    val favourites: List<SavedStation> = emptyList(),
    val recents: List<SavedStation> = emptyList(),
)

/**
 * Projects the local [LibraryRepository] into screen state. Everything here is
 * local: the library never performs network work.
 */
class LibraryViewModel(private val repo: LibraryRepository) : ViewModel() {

    val state: StateFlow<LibraryUiState> = repo.library
        .map { it.toUiState() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = repo.library.value.toUiState(),
        )

    fun toggleFavourite(station: Station) {
        repo.toggleFavourite(station)
    }

    fun recordPlayed(station: Station) {
        repo.recordPlayed(station)
    }

    fun exportJson(): String = repo.exportJson()

    private fun LibrarySnapshot.toUiState(): LibraryUiState = LibraryUiState(
        favourites = favourites.sortedByDescending { it.savedAtMs },
        recents = recents.sortedByDescending { it.savedAtMs },
    )
}
