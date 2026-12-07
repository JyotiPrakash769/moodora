package app.moodora.android.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import retrofit2.HttpException
import java.io.IOException

/** Accounts, preferences and the personal library. Everything lives on the server, so web and Android stay in sync. */
class AccountRepository(private val api: MoodoraApi, val tokens: TokenStore) {
    /** Applied app-wide once known; follows the account across devices. */
    private val _reducedMotion = MutableStateFlow(false)
    val reducedMotion: StateFlow<Boolean> = _reducedMotion.asStateFlow()

    private suspend fun <T> call(block: suspend () -> T): Result<T> =
        runCatching { block() }.recoverCatching { throw Friendly(it.friendlyMessage(), it) }

    suspend fun register(username: String, password: String, displayName: String?) = call {
        api.register(RegisterRequest(username, password, displayName?.ifBlank { null })).also { tokens.save(it.token) }
    }

    suspend fun login(username: String, password: String) = call {
        api.login(LoginRequest(username, password)).also { tokens.save(it.token) }
    }

    /** Always forgets the local token, even if the server can't be reached. */
    suspend fun logout(everywhere: Boolean = false) {
        runCatching { api.logout(everywhere) }
        tokens.save(null)
        _reducedMotion.value = false
    }

    suspend fun me() = call { api.me() }
    suspend fun updateMe(name: String) = call { api.updateMe(UpdateMe(name)) }
    suspend fun changePassword(current: String, new: String) = call { api.changePassword(ChangePassword(current, new)) }
    suspend fun deleteAccount(password: String) = call {
        api.deleteAccount(PasswordOnly(password))
        tokens.save(null)
        _reducedMotion.value = false
    }
    suspend fun export() = call { api.export().string() }
    suspend fun preferences() = call { api.preferences().also { _reducedMotion.value = it.reducedMotion } }
    suspend fun savePreferences(p: UserPreferences) = call { api.savePreferences(p).also { _reducedMotion.value = it.reducedMotion } }
    suspend fun sessions() = call { api.sessions() }
    suspend fun clearMoodHistory() = call { api.clearMoodHistory() }
    suspend fun forYou(size: Int = 20) = call { api.forYou(size) }
    suspend fun taste() = call { api.taste() }
    suspend fun resetTaste() = call { api.resetTaste().also { if (!it.isSuccessful) throw retrofit2.HttpException(it) } }

    suspend fun watchlist(list: String? = null) = call { api.watchlist(list) }
    suspend fun lists() = call { api.lists() }
    suspend fun save(titleId: String, list: String? = null) = call { api.save(AddRequest(titleId, list)) }
    suspend fun unsave(titleId: String, list: String? = null) = call { api.unsave(titleId, list) }
    suspend fun createList(name: String) = call { api.createList(ListName(name)) }
    suspend fun deleteList(id: String) = call { api.deleteList(id) }
    suspend fun titleState(id: String) = call { api.titleState(id) }
    suspend fun setWatched(id: String, watched: Boolean) = call { if (watched) api.markWatched(id) else api.unmarkWatched(id) }
    suspend fun rate(id: String, rating: Int?) = call { if (rating == null) api.clearRating(id) else api.rate(id, RatingBody(rating)) }
    suspend fun setNote(id: String, note: String) = call { if (note.isBlank()) api.clearNote(id) else api.setNote(id, NoteBody(note.trim())) }
    suspend fun watched() = call { api.watched() }
}

class Friendly(message: String, cause: Throwable) : Exception(message, cause)

private val errorJson = Json { ignoreUnknownKeys = true }

/** The backend answers errors with RFC 9457 problem details; show their `detail` line. */
fun Throwable.friendlyMessage(): String = when (this) {
    is Friendly -> message ?: "Something went wrong"
    is HttpException -> response()?.errorBody()?.string()
        ?.let { runCatching { errorJson.parseToJsonElement(it).jsonObject["detail"]?.jsonPrimitive?.content }.getOrNull() }
        ?: "Request failed (${code()})"
    is IOException -> "Can’t reach MOODORA right now"
    else -> message ?: "Something went wrong"
}
