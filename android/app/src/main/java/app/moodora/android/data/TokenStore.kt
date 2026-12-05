package app.moodora.android.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Response

private val Context.authStore by preferencesDataStore(name = "auth")

/**
 * The bearer token, kept in app-private DataStore. The app opts out of backups, so it never leaves the device.
 * [state] is Unknown until the stored value has been read, then Known(token or null when signed out).
 */
class TokenStore(private val context: Context, scope: CoroutineScope) {
    private val key = stringPreferencesKey("token")

    sealed interface State {
        data object Unknown : State
        data class Known(val token: String?) : State
    }

    val state: StateFlow<State> = context.authStore.data.map { State.Known(it[key]) }
        .stateIn(scope, SharingStarted.Eagerly, State.Unknown)

    suspend fun current(): String? = context.authStore.data.first()[key]

    suspend fun save(token: String?) {
        context.authStore.edit { if (token == null) it.remove(key) else it[key] = token }
    }

    /** Adds the token to API calls; forgets it if the server says it's no longer valid (revoked or expired). */
    fun interceptor(scope: CoroutineScope) = Interceptor { chain ->
        val token = runBlocking { current() } // DataStore serves this from memory after the first read
        val request = if (token == null) chain.request()
        else chain.request().newBuilder().header("Authorization", "Bearer $token").build()
        val response: Response = chain.proceed(request)
        if (response.code == 401 && token != null && !request.url.encodedPath.startsWith("/api/v1/auth/")) {
            scope.launch { if (current() == token) save(null) }
        }
        response
    }
}
