package app.moodora.android.ui.screens

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.moodora.android.data.CatalogRepository
import app.moodora.android.data.DiscoverHit
import app.moodora.android.data.Discovery
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Recent Discover searches, kept on this device only. */
class RecentSearches(context: Context) {
    private val prefs = context.getSharedPreferences("discover", Context.MODE_PRIVATE)
    fun load(): List<String> = prefs.getString(KEY, null)?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()
    fun save(items: List<String>) = prefs.edit().putString(KEY, items.joinToString("\n")).apply()
    private companion object { const val KEY = "recent" }
}

private val ARTICLE = Regex("""^(the|a|an)\s+""", RegexOption.IGNORE_CASE)

data class DiscoverState(
    val draft: String = "",
    /** As-you-type predictions for [draft]. */
    val suggestions: List<DiscoverHit> = emptyList(),
    /** The query whose full results are showing; blank before the first search. */
    val query: String = "",
    val result: Load<Discovery>? = null,
    val recent: List<String> = emptyList(),
) {
    /** The rest of the top prediction's title, when [draft] is its start: shown greyed after the cursor. */
    val completion: String get() {
        val top = suggestions.firstOrNull()?.title?.title ?: return ""
        if (draft.isEmpty()) return ""
        // "dark kn" completes "The Dark Knight" too: a leading article may be left out.
        val name = listOf(top, top.replace(ARTICLE, ""))
            .firstOrNull { it.length > draft.length && it.startsWith(draft, ignoreCase = true) } ?: return ""
        return name.substring(draft.length)
    }
    val predicting get() = suggestions.isNotEmpty() && draft.trim() != query
}

class DiscoverViewModel(private val repo: CatalogRepository, private val recentStore: RecentSearches) : ViewModel() {
    private val _state = MutableStateFlow(DiscoverState(recent = recentStore.load()))
    val state = _state.asStateFlow()
    private var typing: Job? = null
    private var searching: Job? = null

    fun onDraft(text: String) {
        _state.update { it.copy(draft = text) }
        typing?.cancel()
        val q = text.trim()
        if (q.length < 2) { _state.update { it.copy(suggestions = emptyList()) }; return }
        typing = viewModelScope.launch {
            delay(140)
            repo.suggest(q).onSuccess { hits -> _state.update { if (it.draft.trim() == q) it.copy(suggestions = hits) else it } }
        }
    }

    /** Takes the greyed completion into the box. */
    fun complete() {
        val s = _state.value
        if (s.completion.isNotEmpty()) onDraft(s.draft + s.completion)
    }

    fun search(text: String = _state.value.draft) {
        val q = text.trim()
        if (q.isEmpty()) return
        typing?.cancel()
        remember(q)
        _state.update { it.copy(draft = q, query = q, suggestions = emptyList(), result = Load.Loading) }
        searching?.cancel()
        searching = viewModelScope.launch {
            val r = repo.discover(q)
            _state.update {
                it.copy(result = r.fold({ d -> Load.Ready(d) }, { e -> Load.Failed(e.message ?: "Network error") }))
            }
        }
    }

    fun retry() = search(_state.value.query)

    fun opened(hit: DiscoverHit) = remember(hit.title.title)

    fun clearQuery() {
        typing?.cancel(); searching?.cancel()
        _state.update { it.copy(draft = "", query = "", suggestions = emptyList(), result = null) }
    }

    fun clearRecent() {
        recentStore.save(emptyList())
        _state.update { it.copy(recent = emptyList()) }
    }

    private fun remember(q: String) {
        val next = (listOf(q) + _state.value.recent.filterNot { it.equals(q, ignoreCase = true) }).take(8)
        recentStore.save(next)
        _state.update { it.copy(recent = next) }
    }
}
