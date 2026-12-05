package app.moodora.android.data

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
    suspend fun title(id: String) = runCatching { api.title(id) }
    suspend fun facets() = runCatching { api.facets() }
    suspend fun interpret(text: String) = runCatching { api.interpret(MoodRequest(text)) }
}
