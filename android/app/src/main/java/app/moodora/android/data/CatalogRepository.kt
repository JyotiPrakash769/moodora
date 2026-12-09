package app.moodora.android.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

/** Filters understood by GET /titles. Null means "any". */
data class TitleQuery(
    val type: String? = null,
    val country: String? = null,
    val language: String? = null,
    val genre: String? = null,
    val yearFrom: Int? = null,
    val sort: String? = null,
)

/**
 * Single entry point the UI uses for data. Swapping the backend host (laptop → cloud)
 * only changes the base URL, never this contract (spec §9).
 */
class CatalogRepository(private val api: MoodoraApi) {
    suspend fun titles(q: TitleQuery, page: Int = 0, size: Int = 30) = runCatching {
        api.titles(q.type, q.country, q.genre, q.language, q.yearFrom, q.sort, page, size)
    }
    suspend fun search(q: String) = runCatching { api.search(q) }
    suspend fun discover(q: String) = runCatching { api.discover(q) }
    suspend fun suggest(q: String) = runCatching { api.suggest(q) }
    suspend fun title(id: String) = runCatching { api.title(id) }
    suspend fun facets() = runCatching { api.facets() }
    suspend fun interpret(text: String) = runCatching { api.interpret(MoodRequest(text)) }

    // VibeAI. The token interceptor signs these in when there is a session; they work signed out too.
    suspend fun recommend(text: String) = runCatching { api.recommend(RecommendRequest(text)) }
    suspend fun couple(first: Partner, second: Partner) = runCatching { api.couple(CoupleRequest(first, second)) }
    suspend fun transcribe(wav: ByteArray) = runCatching {
        api.transcribe(wav.toRequestBody("audio/wav".toMediaType())).text
    }
    suspend fun explain(want: String, ids: List<String>) = runCatching { api.explain(ExplainRequest(want, ids)).explanations }
    suspend fun feedback(titleId: String, signal: String, sessionId: String?, undo: Boolean = false) =
        runCatching { api.feedback(FeedbackRequest(titleId, signal, sessionId, undo)) }
    suspend fun hiddenGems() = runCatching { api.hiddenGems(20) }
    suspend fun feelsLike() = runCatching {
        val r = api.feelsLike(20)
        if (r.isSuccessful) r.body()?.takeIf { it.items.isNotEmpty() } else throw retrofit2.HttpException(r)
    }
    suspend fun similar(id: String) = runCatching { api.similar(id, 16).items }
    suspend fun moodHistory() = runCatching { api.moodHistory() }
    suspend fun forgetMood(id: String) = runCatching { api.forgetMood(id) }
}
