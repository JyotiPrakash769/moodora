package app.moodora.android.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.moodora.android.data.AccountRepository
import app.moodora.android.data.CatalogRepository
import app.moodora.android.data.ForYou
import app.moodora.android.data.TokenStore
import app.moodora.android.data.Facets
import app.moodora.android.data.MoodInterpretation
import app.moodora.android.data.TitleDetail
import app.moodora.android.data.TitleQuery
import app.moodora.android.data.TitleSummary
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ready<T>(val data: T) : Load<T>
    data class Failed(val message: String) : Load<Nothing>
}

private fun <T> Result<T>.toLoad(): Load<T> =
    fold({ Load.Ready(it) }, { Load.Failed(it.message ?: "Network error") })

data class HomeRow(val heading: String, val items: List<TitleSummary>)

/** Each row is its own query so Home scales with the catalogue. */
private val HOME_ROWS = listOf(
    "Popular around the world" to TitleQuery(),
    "Korean dramas" to TitleQuery(type = "drama", country = "KR"),
    "Indian cinema" to TitleQuery(type = "movie", country = "IN"),
    "Anime" to TitleQuery(type = "anime"),
    "Odia cinema" to TitleQuery(language = "or"),
    "Malayalam cinema" to TitleQuery(language = "ml"),
    "Series worth following" to TitleQuery(type = "series"),
    "French cinema" to TitleQuery(country = "FR"),
    "Latin American stories" to TitleQuery(country = "MX"),
    "Fresh releases" to TitleQuery(yearFrom = 2022, sort = "newest"),
)

class HomeViewModel(private val repo: CatalogRepository, private val account: AccountRepository) : ViewModel() {
    private val _state = MutableStateFlow<Load<List<HomeRow>>>(Load.Loading)
    val state: StateFlow<Load<List<HomeRow>>> = _state.asStateFlow()

    /** Personal row; null when signed out or personalisation is off. Refreshed when the account changes. */
    private val _forYou = MutableStateFlow<ForYou?>(null)
    val forYou = _forYou.asStateFlow()

    init {
        load()
        viewModelScope.launch {
            account.tokens.state.filterIsInstance<TokenStore.State.Known>().map { it.token }.distinctUntilChanged()
                .collect { token -> _forYou.value = null; if (token != null) refreshForYou() }
        }
    }

    fun refreshForYou() = viewModelScope.launch {
        if (account.tokens.current() == null) return@launch
        account.forYou().onSuccess { f -> _forYou.value = f.takeIf { it.personalised && it.items.isNotEmpty() } }
    }

    fun load() = viewModelScope.launch {
        _state.value = Load.Loading
        val results = HOME_ROWS.map { (heading, q) -> async { heading to repo.titles(q, size = 20) } }.awaitAll()
        val first = results.first().second
        _state.value = if (first.isFailure) Load.Failed(first.exceptionOrNull()?.message ?: "Network error")
        else Load.Ready(results.mapNotNull { (h, r) -> r.getOrNull()?.items?.takeIf { it.isNotEmpty() }?.let { HomeRow(h, it) } })
    }
}

data class ExploreState(
    val query: String = "",
    val filter: TitleQuery = TitleQuery(),
    val facets: Facets? = null,
    val items: List<TitleSummary> = emptyList(),
    val total: Long = 0,
    val page: Int = 0,
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val error: String? = null,
) {
    val canLoadMore get() = query.isBlank() && items.size < total
}

class ExploreViewModel(private val repo: CatalogRepository) : ViewModel() {
    private val _state = MutableStateFlow(ExploreState())
    val state = _state.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch { repo.facets().onSuccess { f -> _state.update { it.copy(facets = f) } } }
        refresh()
    }

    fun onQuery(q: String) { _state.update { it.copy(query = q) }; refresh(debounce = true) }
    fun onFilter(transform: (TitleQuery) -> TitleQuery) { _state.update { it.copy(filter = transform(it.filter)) }; refresh() }

    fun refresh(debounce: Boolean = false) {
        job?.cancel()
        job = viewModelScope.launch {
            if (debounce) delay(300)
            _state.update { it.copy(loading = true, error = null) }
            val s = _state.value
            if (s.query.isNotBlank()) {
                repo.search(s.query.trim()).fold(
                    { r -> _state.update { it.copy(items = r, total = r.size.toLong(), page = 0, loading = false) } },
                    { e -> _state.update { it.copy(loading = false, error = e.message ?: "Network error") } })
            } else {
                repo.titles(s.filter).fold(
                    { p -> _state.update { it.copy(items = p.items, total = p.total, page = 0, loading = false) } },
                    { e -> _state.update { it.copy(loading = false, error = e.message ?: "Network error") } })
            }
        }
    }

    fun loadMore() {
        val s = _state.value
        if (!s.canLoadMore || s.loadingMore || s.loading) return
        _state.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            repo.titles(s.filter, page = s.page + 1).fold(
                { p -> _state.update { it.copy(items = it.items + p.items, page = p.page, loadingMore = false) } },
                { _state.update { it.copy(loadingMore = false) } })
        }
    }
}

class TitleViewModel(private val repo: CatalogRepository, private val id: String) : ViewModel() {
    private val _state = MutableStateFlow<Load<TitleDetail>>(Load.Loading)
    val state = _state.asStateFlow()
    init { load() }
    fun load() = viewModelScope.launch { _state.value = Load.Loading; _state.value = repo.title(id).toLoad() }
}

data class MoodState(
    val text: String = "",
    val thinking: Boolean = false,
    val interpretation: MoodInterpretation? = null,
    val candidates: List<TitleSummary> = emptyList(),
    val error: Boolean = false,
)

class MoodViewModel(private val repo: CatalogRepository) : ViewModel() {
    private val _state = MutableStateFlow(MoodState())
    val state = _state.asStateFlow()

    fun onText(t: String) = _state.update { it.copy(text = t) }

    fun submit(text: String = _state.value.text) {
        if (text.isBlank() || _state.value.thinking) return
        _state.update { it.copy(text = text, thinking = true, error = false) }
        viewModelScope.launch {
            repo.interpret(text.trim()).fold(
                onSuccess = { m ->
                    val picks = if (m.clarification == null) {
                        val type = m.contentType.takeIf { it in setOf("movie", "drama", "documentary", "anime") }
                        repo.titles(TitleQuery(type = type, country = m.countries.firstOrNull(), genre = m.genres.firstOrNull()), size = 12)
                            .getOrNull()?.items.orEmpty()
                    } else emptyList()
                    _state.update { it.copy(thinking = false, interpretation = m, candidates = picks) }
                },
                onFailure = { _state.update { it.copy(thinking = false, error = true) } },
            )
        }
    }
}
