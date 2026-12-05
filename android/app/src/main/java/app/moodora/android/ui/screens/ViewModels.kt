package app.moodora.android.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.moodora.android.data.CatalogRepository
import app.moodora.android.data.MoodInterpretation
import app.moodora.android.data.TitleDetail
import app.moodora.android.data.TitleSummary
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ready<T>(val data: T) : Load<T>
    data class Failed(val message: String) : Load<Nothing>
}

private fun <T> Result<T>.toLoad(): Load<T> =
    fold({ Load.Ready(it) }, { Load.Failed(it.message ?: "Network error") })

class HomeViewModel(private val repo: CatalogRepository) : ViewModel() {
    private val _state = MutableStateFlow<Load<List<TitleSummary>>>(Load.Loading)
    val state: StateFlow<Load<List<TitleSummary>>> = _state.asStateFlow()
    init { load() }
    fun load() = viewModelScope.launch { _state.value = Load.Loading; _state.value = repo.popular().toLoad() }
}

data class ExploreState(
    val query: String = "",
    val type: String? = null,
    val country: String? = null,
    val results: Load<List<TitleSummary>> = Load.Loading,
)

class ExploreViewModel(private val repo: CatalogRepository) : ViewModel() {
    private val _state = MutableStateFlow(ExploreState())
    val state = _state.asStateFlow()
    private var job: Job? = null
    init { refresh() }

    fun onQuery(q: String) { _state.update { it.copy(query = q) }; refresh(debounce = true) }
    fun onType(t: String?) { _state.update { it.copy(type = t) }; refresh() }
    fun onCountry(c: String?) { _state.update { it.copy(country = c) }; refresh() }

    fun refresh(debounce: Boolean = false) {
        job?.cancel()
        job = viewModelScope.launch {
            if (debounce) delay(300)
            val s = _state.value
            val result = if (s.query.isNotBlank()) repo.search(s.query.trim()) else repo.browse(s.type, s.country, null)
            _state.update { it.copy(results = result.toLoad()) }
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
                    val picks = if (m.clarification == null)
                        repo.browse(m.contentType.takeIf { it in setOf("movie", "drama", "documentary") }, m.countries.firstOrNull(), m.genres.firstOrNull()).getOrDefault(emptyList())
                    else emptyList()
                    _state.update { it.copy(thinking = false, interpretation = m, candidates = picks.take(12)) }
                },
                onFailure = { _state.update { it.copy(thinking = false, error = true) } },
            )
        }
    }
}
