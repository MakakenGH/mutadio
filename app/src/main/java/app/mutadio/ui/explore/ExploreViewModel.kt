package app.mutadio.ui.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mutadio.core.data.SettingsRepository
import app.mutadio.core.explore.ExploreSource
import app.mutadio.core.model.Station
import app.mutadio.core.model.StationFilters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Owns Explore state: a debounced search pipeline over the directory, the four
 * home rails, and one-shot taxonomy loading. Filters apply immediately, while
 * typed queries settle for [QUERY_DEBOUNCE_MS] and superseded requests are
 * cancelled so a slow answer can never replace a newer one.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class ExploreViewModel(
    private val repo: ExploreSource,
    private val settings: SettingsRepository,
) : ViewModel() {

    private val initialSettings = settings.settings.value
    private val initialFilters = StationFilters(
        minBitrateKbps = initialSettings.minBitrateKbps,
        httpsOnly = initialSettings.httpsOnly,
    )

    private val _state = MutableStateFlow(
        ExploreUiState(filters = initialFilters, isLoading = true),
    )
    val state: StateFlow<ExploreUiState> = _state.asStateFlow()

    private val queryInput = MutableStateFlow(QueryInput("", 0L))
    private val filterInput = MutableStateFlow(initialFilters)
    private val refreshTicks = MutableStateFlow(0L)

    private val _spins = MutableSharedFlow<Station>(extraBufferCapacity = 1)

    /** One-shot stations from [spin] for the shell to open. */
    val spins: SharedFlow<Station> = _spins.asSharedFlow()

    private var latestGeneration = 0L

    init {
        loadTaxonomy()
        observeRequests()
        observeSettings()
    }

    fun setQuery(q: String) {
        if (_state.value.query == q) return
        _state.update { it.copy(query = q, isQueryPending = q.isNotBlank()) }
        // The epoch keeps a clear-then-retype of the same text distinct after
        // debounce; without it distinctUntilChanged would drop the reload and
        // leave isQueryPending stuck forever.
        queryInput.update { QueryInput(query = q, epoch = it.epoch + 1) }
    }

    fun applyFilters(f: StationFilters) {
        _state.update { it.copy(filters = f, showFilters = false) }
        filterInput.value = f
    }

    fun openFilters() {
        _state.update { it.copy(showFilters = true) }
    }

    fun closeFilters() {
        _state.update { it.copy(showFilters = false) }
    }

    fun spin() {
        viewModelScope.launch {
            try {
                val result = repo.spin(_state.value.filters)
                _state.update { it.copy(error = null) }
                result.data?.let { _spins.emit(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(error = ERROR_UNREACHABLE) }
            }
        }
    }

    fun refresh() {
        refreshTicks.update { it + 1 }
    }

    private fun observeRequests() {
        combine(
            queryInput.debounce(QUERY_DEBOUNCE_MS).distinctUntilChanged(),
            filterInput,
            refreshTicks,
        ) { query, filters, tick -> Request(query.query, filters, tick, query.epoch) }
            .distinctUntilChanged()
            .flatMapLatest { request -> flow<Unit> { load(request) } }
            .launchIn(viewModelScope)
    }

    /**
     * Settings owns the global quality floor and HTTPS policy. A change made in
     * the settings sheet applies to the current Explore session immediately
     * while leaving country/language/genre/codec filters alone; the filter
     * sheet can still override either value for this session.
     */
    private fun observeSettings() {
        settings.settings
            .map { it.minBitrateKbps to it.httpsOnly }
            .distinctUntilChanged()
            .drop(1)
            .onEach { (minBitrate, httpsOnly) ->
                val current = _state.value.filters
                val next = current.copy(
                    minBitrateKbps = minBitrate,
                    httpsOnly = httpsOnly,
                )
                if (next != current) {
                    _state.update { it.copy(filters = next) }
                    filterInput.value = next
                }
            }
            .launchIn(viewModelScope)
    }

    private suspend fun load(request: Request) {
        val generation = ++latestGeneration
        _state.update { it.copy(isLoading = true, error = null) }
        try {
            if (request.query.isBlank()) {
                val feed = repo.home(request.filters)
                if (generation != latestGeneration) return
                _state.update {
                    it.copy(
                        home = feed,
                        isLoading = false,
                        isQueryPending = pendingFor(it, request),
                        fromCache = feed.fromCache,
                    )
                }
            } else {
                val result = repo.search(request.query, request.filters)
                if (generation != latestGeneration) return
                _state.update {
                    it.copy(
                        results = result.data,
                        isLoading = false,
                        isQueryPending = pendingFor(it, request),
                        fromCache = result.fromCache,
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (generation != latestGeneration) return
            _state.update {
                it.copy(
                    isLoading = false,
                    isQueryPending = pendingFor(it, request),
                    error = ERROR_UNREACHABLE,
                )
            }
        }
    }

    /** Keep the skeleton up when a newer keystroke is still waiting to load. */
    private fun pendingFor(state: ExploreUiState, request: Request): Boolean =
        state.query != request.query && state.query.isNotBlank()

    private fun loadTaxonomy() {
        viewModelScope.launch {
            val countries = attempt { repo.countries().data } ?: return@launch
            val languages = attempt { repo.languages().data } ?: return@launch
            val genres = attempt { repo.genres() } ?: return@launch
            _state.update {
                it.copy(countries = countries, languages = languages, genres = genres)
            }
        }
    }

    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private data class QueryInput(
        val query: String,
        val epoch: Long,
    )

    private data class Request(
        val query: String,
        val filters: StationFilters,
        val tick: Long,
        val epoch: Long,
    )

    private companion object {
        const val QUERY_DEBOUNCE_MS = 350L
        const val ERROR_UNREACHABLE = "DIRECTORY UNREACHABLE"
    }
}
