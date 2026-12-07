package app.moodora.android.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.moodora.android.data.AccountRepository
import app.moodora.android.data.CatalogRepository
import app.moodora.android.data.DeviceSession
import app.moodora.android.data.Facets
import app.moodora.android.data.ListInfo
import app.moodora.android.data.Me
import app.moodora.android.data.TitleState
import app.moodora.android.data.TitleSummary
import app.moodora.android.data.TokenStore
import app.moodora.android.data.UserPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** null while the stored token is still being read; then signed in or not. */
fun TokenStore.signedIn(vm: ViewModel): StateFlow<Boolean?> =
    state.map { (it as? TokenStore.State.Known)?.let { k -> k.token != null } }
        .stateIn(vm.viewModelScope, SharingStarted.Eagerly, null)

internal fun TokenStore.onAccountChange(vm: ViewModel, block: suspend (String?) -> Unit) = vm.viewModelScope.launch {
    state.filterIsInstance<TokenStore.State.Known>().map { it.token }.distinctUntilChanged().collect { block(it) }
}

// ------------------------------------------------------------------ sign in

data class SignInState(
    val createAccount: Boolean = false,
    val username: String = "",
    val password: String = "",
    val displayName: String = "",
    val busy: Boolean = false,
    val error: String? = null,
    val done: Boolean = false,
)

class SignInViewModel(private val account: AccountRepository) : ViewModel() {
    private val _state = MutableStateFlow(SignInState())
    val state = _state.asStateFlow()

    fun edit(t: (SignInState) -> SignInState) = _state.update { t(it).copy(error = null) }

    fun submit() {
        val s = _state.value
        if (s.busy || s.username.isBlank() || s.password.isEmpty()) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            val result = if (s.createAccount) account.register(s.username.trim(), s.password, s.displayName.trim())
            else account.login(s.username.trim(), s.password)
            _state.update { result.fold({ _ -> it.copy(busy = false, done = true, password = "") },
                { e -> it.copy(busy = false, error = e.message) }) }
        }
    }
}

// ------------------------------------------------------------------ library

data class LibraryEntry(val title: TitleSummary, val watched: Boolean, val rating: Int?, val note: String?)

/** [tab]: null = main watchlist, "watched", or a list id. */
data class LibraryState(
    val tab: String? = null,
    val lists: List<ListInfo> = emptyList(),
    val entries: List<LibraryEntry> = emptyList(),
    val watchedCount: Long? = null,
    val loading: Boolean = true,
    val error: String? = null,
)

class LibraryViewModel(private val account: AccountRepository) : ViewModel() {
    val signedIn = account.tokens.signedIn(this)
    private val _state = MutableStateFlow(LibraryState())
    val state = _state.asStateFlow()

    init { account.tokens.onAccountChange(this) { if (it != null) { _state.value = LibraryState(); refresh() } } }

    fun select(tab: String?) { _state.update { it.copy(tab = tab) }; refresh() }

    fun refresh() = viewModelScope.launch {
        _state.update { it.copy(loading = true, error = null) }
        val tab = _state.value.tab
        account.lists().onSuccess { l -> _state.update { it.copy(lists = l) } }
        if (tab == "watched") {
            account.watched().fold(
                { p -> _state.update { it.copy(loading = false, watchedCount = p.total,
                    entries = p.items.map { w -> LibraryEntry(w.title, true, w.rating, null) }) } },
                { e -> _state.update { it.copy(loading = false, error = e.message) } })
        } else {
            account.watchlist(tab).fold(
                { v -> _state.update { it.copy(loading = false, lists = v.lists,
                    entries = v.items.map { i -> LibraryEntry(i.title, i.watched, i.rating, i.note) }) } },
                { e -> _state.update { it.copy(loading = false, error = e.message) } })
        }
    }

    fun remove(titleId: String) = viewModelScope.launch {
        _state.update { s -> s.copy(entries = s.entries.filterNot { it.title.id == titleId }) } // optimistic
        account.unsave(titleId, _state.value.tab).onFailure { refresh() }
        account.lists().onSuccess { l -> _state.update { it.copy(lists = l) } }
    }

    fun createList(name: String) = viewModelScope.launch {
        account.createList(name.trim()).fold({ l -> select(l.id) }, { e -> _state.update { it.copy(error = e.message) } })
    }

    fun deleteCurrentList() = viewModelScope.launch {
        val id = _state.value.tab ?: return@launch
        account.deleteList(id).onSuccess { select(null) }
    }
}

// ------------------------------------------------------------------ per-title library actions

data class TitleLibraryState(val state: TitleState? = null, val lists: List<ListInfo> = emptyList(),
                             val busy: Boolean = false, val error: String? = null)

class TitleLibraryViewModel(private val account: AccountRepository, private val titleId: String) : ViewModel() {
    val signedIn = account.tokens.signedIn(this)
    private val _state = MutableStateFlow(TitleLibraryState())
    val state = _state.asStateFlow()

    init {
        account.tokens.onAccountChange(this) { token ->
            if (token == null) _state.value = TitleLibraryState()
            else {
                account.titleState(titleId).onSuccess { s -> _state.update { it.copy(state = s) } }
                account.lists().onSuccess { l -> _state.update { it.copy(lists = l) } }
            }
        }
    }

    private fun change(op: suspend () -> Result<TitleState>) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            op().fold({ s -> _state.update { it.copy(state = s, busy = false) } },
                { e -> _state.update { it.copy(busy = false, error = e.message) } })
        }
    }

    fun toggleSaved() { val s = _state.value.state ?: return; change { if (s.inWatchlist) account.unsave(titleId) else account.save(titleId) } }
    fun toggleWatched() { val s = _state.value.state ?: return; change { account.setWatched(titleId, !s.watched) } }
    /** Tapping the current rating clears it. */
    fun rate(v: Int) { val s = _state.value.state ?: return; change { account.rate(titleId, if (s.rating == v) null else v) } }
    fun saveNote(note: String) = change { account.setNote(titleId, note) }
    fun toggleList(id: String, on: Boolean) = change { if (on) account.save(titleId, id) else account.unsave(titleId, id) }
}

// ------------------------------------------------------------------ profile

data class ProfileState(
    val me: Me? = null,
    val saved: UserPreferences? = null,
    val draft: UserPreferences? = null,
    val facets: Facets? = null,
    val sessions: List<DeviceSession> = emptyList(),
    /** What MOODORA has learned from the person's reactions. */
    val taste: app.moodora.android.data.Taste? = null,
    val saving: Boolean = false,
    val message: String? = null,
    val error: String? = null,
) {
    val dirty get() = draft != null && draft != saved
}

class ProfileViewModel(private val account: AccountRepository, private val catalog: CatalogRepository) : ViewModel() {
    val signedIn = account.tokens.signedIn(this)
    private val _state = MutableStateFlow(ProfileState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch { catalog.facets().onSuccess { f -> _state.update { it.copy(facets = f) } } }
        account.tokens.onAccountChange(this) { token ->
            _state.update { ProfileState(facets = it.facets) }
            if (token != null) load()
        }
    }

    private suspend fun load() {
        account.me().onSuccess { m -> _state.update { it.copy(me = m) } }
        account.preferences().onSuccess { p -> _state.update { it.copy(saved = p, draft = p) } }
        account.sessions().onSuccess { s -> _state.update { it.copy(sessions = s) } }
        loadTaste()
    }

    private suspend fun loadTaste() = account.taste().onSuccess { t -> _state.update { it.copy(taste = t) } }

    /** Called when the profile is shown again, since ratings and saves elsewhere change what has been learned. */
    fun refreshTaste() = viewModelScope.launch { if (signedIn.value == true) loadTaste() }

    /** Start fresh: earlier reactions stop shaping picks. Lists, ratings and history stay. */
    fun resetTaste() = viewModelScope.launch {
        account.resetTaste().fold(
            { loadTaste(); _state.update { it.copy(message = "Starting fresh") } },
            { e -> _state.update { it.copy(error = e.message) } })
    }

    fun edit(t: (UserPreferences) -> UserPreferences) = _state.update { s -> s.copy(draft = s.draft?.let(t), message = null) }
    fun discard() = _state.update { it.copy(draft = it.saved) }

    fun save() {
        val draft = _state.value.draft ?: return
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            account.savePreferences(draft).fold(
                { p -> _state.update { it.copy(saved = p, draft = p, saving = false, message = "Preferences saved") }; loadTaste() },
                { e -> _state.update { it.copy(saving = false, error = e.message) } })
        }
    }

    fun rename(name: String) = viewModelScope.launch {
        account.updateMe(name).fold({ m -> _state.update { it.copy(me = m, message = "Name updated") } },
            { e -> _state.update { it.copy(error = e.message) } })
    }

    fun changePassword(current: String, new: String, done: () -> Unit) = viewModelScope.launch {
        account.changePassword(current, new).fold(
            { _state.update { it.copy(message = "Password changed. Other devices were signed out.") }; done()
              account.sessions().onSuccess { s -> _state.update { it.copy(sessions = s) } } },
            { e -> _state.update { it.copy(error = e.message) } })
    }

    fun signOut(everywhere: Boolean) = viewModelScope.launch { account.logout(everywhere) }

    fun clearMoodHistory() = viewModelScope.launch {
        account.clearMoodHistory().fold(
            { c -> _state.update { it.copy(message = "Cleared ${c.deleted} saved mood session${if (c.deleted == 1) "" else "s"}") } },
            { e -> _state.update { it.copy(error = e.message) } })
    }

    /** Fetches the export; the screen writes it wherever the person chose with the system file picker. */
    fun export(write: (String) -> Unit) = viewModelScope.launch {
        account.export().fold({ json -> write(json); _state.update { it.copy(message = "Your data was saved") } },
            { e -> _state.update { it.copy(error = e.message) } })
    }

    fun deleteAccount(password: String) = viewModelScope.launch {
        account.deleteAccount(password).onFailure { e -> _state.update { it.copy(error = e.message) } }
    }

    fun dismissMessage() = _state.update { it.copy(message = null, error = null) }
}
