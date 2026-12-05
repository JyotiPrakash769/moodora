package app.moodora.android.data

/**
 * Single entry point the UI uses for data. Swapping the backend host (laptop → cloud)
 * only changes the base URL, never this contract (spec §9).
 */
class CatalogRepository(private val api: MoodoraApi) {
    suspend fun popular() = runCatching { api.titles().items }
    suspend fun browse(type: String?, country: String?, genre: String?) =
        runCatching { api.titles(type = type, country = country, genre = genre).items }
    suspend fun search(q: String) = runCatching { api.search(q) }
    suspend fun title(id: String) = runCatching { api.title(id) }
    suspend fun interpret(text: String) = runCatching { api.interpret(MoodRequest(text)) }
}
