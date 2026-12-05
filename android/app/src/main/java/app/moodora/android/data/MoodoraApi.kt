package app.moodora.android.data

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface MoodoraApi {
    @GET("api/v1/titles")
    suspend fun titles(
        @Query("type") type: String? = null,
        @Query("country") country: String? = null,
        @Query("genre") genre: String? = null,
        @Query("language") language: String? = null,
        @Query("yearFrom") yearFrom: Int? = null,
        @Query("sort") sort: String? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 30,
    ): Page<TitleSummary>

    @GET("api/v1/facets")
    suspend fun facets(): Facets

    @GET("api/v1/titles/search")
    suspend fun search(@Query("q") q: String): List<TitleSummary>

    @GET("api/v1/titles/{id}")
    suspend fun title(@Path("id") id: String): TitleDetail

    @POST("api/v1/ai/mood/interpret")
    suspend fun interpret(@Body body: MoodRequest): MoodInterpretation
}
