package app.moodora.android.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.moodora.android.data.AccountRepository
import app.moodora.android.data.CatalogRepository
import app.moodora.android.data.MoodHistoryEntry
import app.moodora.android.data.RecommendResult
import app.moodora.android.data.friendlyMessage
import app.moodora.android.voice.VoiceRecorder
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MoodState(
    val text: String = "",
    /** What was last sent, so an answer to a clarifying question builds on it. */
    val asked: String = "",
    val thinking: Boolean = false,
    val result: RecommendResult? = null,
    val hidden: Set<String> = emptySet(),
    val saved: Set<String> = emptySet(),
    val liked: Set<String> = emptySet(),
    val history: List<MoodHistoryEntry> = emptyList(),
    val error: Boolean = false,
    val voice: Voice = Voice.Idle,
    /** Why the last recording couldn't be used, in words to show. */
    val voiceError: String? = null,
) {
    val clarifying get() = result?.interpretation?.clarification != null
}

enum class Voice { Idle, Recording, Transcribing }

class MoodViewModel(private val repo: CatalogRepository, private val account: AccountRepository) : ViewModel() {
    private val _state = MutableStateFlow(MoodState())
    val state = _state.asStateFlow()
    val signedIn = account.tokens.signedIn(this)

    init {
        // A different account (or none) means a different history.
        account.tokens.onAccountChange(this) { token ->
            _state.update { it.copy(history = emptyList()) }
            if (token != null) refreshHistory()
        }
    }

    fun refreshHistory() = viewModelScope.launch {
        if (signedIn.value != true) return@launch
        repo.moodHistory().onSuccess { h -> _state.update { it.copy(history = h) } }
    }

    fun onText(t: String) = _state.update { it.copy(text = t) }

    fun submit(text: String = _state.value.text) {
        val s = _state.value
        if (text.isBlank() || s.thinking) return
        val full = if (s.clarifying && s.asked.isNotBlank()) "${s.asked} ${text.trim()}" else text.trim()
        _state.update { it.copy(text = if (s.clarifying) "" else text, asked = full, thinking = true, error = false) }
        viewModelScope.launch {
            repo.recommend(full).fold(
                onSuccess = { r ->
                    _state.update {
                        it.copy(thinking = false, result = r, hidden = emptySet(), liked = emptySet(),
                            saved = r.items.filter { i -> i.saved }.map { i -> i.title.id }.toSet())
                    }
                    if (r.sessionId != null) refreshHistory()
                    explain(r)
                },
                onFailure = { _state.update { it.copy(thinking = false, error = true) } },
            )
        }
    }

    /** Model-written notes follow the results; the instant profile-based ones stay if the model is busy. */
    private fun explain(r: RecommendResult) = viewModelScope.launch {
        val want = r.want ?: return@launch
        if (r.items.isEmpty()) return@launch
        repo.explain(want, r.items.take(6).map { it.title.id }).onSuccess { notes ->
            if (notes.isEmpty()) return@onSuccess
            _state.update { st ->
                if (st.result !== r) st // a newer request replaced these results
                else st.copy(result = r.copy(items = r.items.map { i ->
                    notes[i.title.id]?.let { i.copy(explanation = it, explanationSource = "ai") } ?: i
                }))
            }
        }
    }

    val recorder = VoiceRecorder()
    private var recording: Job? = null

    /** Records until [stopVoice] (or 30 s), turns the speech into text on the server, then searches with it. */
    fun startVoice() {
        if (recording != null || _state.value.thinking) return
        _state.update { it.copy(voice = Voice.Recording, voiceError = null) }
        recording = viewModelScope.launch {
            val started = System.currentTimeMillis()
            val wav = runCatching { recorder.record() }.getOrElse {
                _state.update { it.copy(voice = Voice.Idle, voiceError = "The microphone isn’t available.") }
                recording = null
                return@launch
            }
            recording = null
            if (System.currentTimeMillis() - started < 600) {
                _state.update { it.copy(voice = Voice.Idle, voiceError = "Hold on a little longer, then tap stop.") }
                return@launch
            }
            _state.update { it.copy(voice = Voice.Transcribing) }
            repo.transcribe(wav).fold(
                onSuccess = { text -> _state.update { it.copy(voice = Voice.Idle, text = text) }; submit(text) },
                onFailure = { e -> _state.update { it.copy(voice = Voice.Idle, voiceError = e.friendlyMessage()) } },
            )
        }
    }

    fun stopVoice() = recorder.stop()

    fun voiceDenied() = _state.update { it.copy(voiceError = "Microphone access is off. You can type instead.") }

    override fun onCleared() { recorder.stop() }

    fun startOver() = _state.update { MoodState(history = it.history) }

    private fun send(titleId: String, signal: String, undo: Boolean = false) = viewModelScope.launch {
        repo.feedback(titleId, signal, _state.value.result?.sessionId, undo)
    }

    fun notMyMood(titleId: String) {
        _state.update { it.copy(hidden = it.hidden + titleId) }
        send(titleId, "not_my_mood")
    }

    fun toggleLike(titleId: String) {
        val liked = titleId in _state.value.liked
        _state.update { it.copy(liked = if (liked) it.liked - titleId else it.liked + titleId) }
        send(titleId, "like", undo = liked)
    }

    fun toggleSave(titleId: String) {
        val saved = titleId in _state.value.saved
        _state.update { it.copy(saved = if (saved) it.saved - titleId else it.saved + titleId) }
        viewModelScope.launch {
            val r = if (saved) account.unsave(titleId) else account.save(titleId)
            if (r.isFailure) _state.update { it.copy(saved = if (saved) it.saved + titleId else it.saved - titleId) }
            else if (!saved) send(titleId, "saved")
        }
    }

    fun forget(id: String) {
        _state.update { it.copy(history = it.history.filterNot { h -> h.id == id }) }
        viewModelScope.launch { repo.forgetMood(id) }
    }
}
