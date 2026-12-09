package app.moodora.android.data

import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.HTTP
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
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

    @GET("api/v1/discover")
    suspend fun discover(@Query("q") q: String, @Query("limit") limit: Int = 30): Discovery

    /** As-you-type predictions. */
    @GET("api/v1/discover/suggest")
    suspend fun suggest(@Query("q") q: String, @Query("limit") limit: Int = 6): List<DiscoverHit>

    @GET("api/v1/titles/{id}")
    suspend fun title(@Path("id") id: String): TitleDetail

    @POST("api/v1/ai/mood/interpret")
    suspend fun interpret(@Body body: MoodRequest): MoodInterpretation

    @POST("api/v1/ai/recommend")
    suspend fun recommend(@Body body: RecommendRequest): RecommendResult

    /** Couple Mode: picks for two people at once. Never saved to mood history. */
    @POST("api/v1/ai/couple")
    suspend fun couple(@Body body: CoupleRequest): CoupleResult

    /** Body: a 16 kHz mono WAV recording (audio/wav), never stored by the server. */
    @POST("api/v1/ai/transcribe")
    suspend fun transcribe(@Body wav: RequestBody): TranscribeResponse

    @POST("api/v1/ai/explain")
    suspend fun explain(@Body body: ExplainRequest): ExplainResponse

    @POST("api/v1/ai/feedback")
    suspend fun feedback(@Body body: FeedbackRequest)

    @GET("api/v1/ai/hidden-gems")
    suspend fun hiddenGems(@Query("size") size: Int = 20): Gems

    /** 204 when there's nothing recent to go on. */
    @GET("api/v1/ai/feels-like")
    suspend fun feelsLike(@Query("size") size: Int = 20): retrofit2.Response<FeelsLike>

    @GET("api/v1/ai/similar/{id}")
    suspend fun similar(@Path("id") id: String, @Query("size") size: Int = 12): SimilarResponse

    @GET("api/v1/ai/history")
    suspend fun moodHistory(): List<MoodHistoryEntry>

    @DELETE("api/v1/ai/history/{id}")
    suspend fun forgetMood(@Path("id") id: String)

    // ------------------------------------------------------------------ accounts

    @POST("api/v1/auth/register")
    suspend fun register(@Body body: RegisterRequest): AuthResponse

    @POST("api/v1/auth/login")
    suspend fun login(@Body body: LoginRequest): AuthResponse

    @POST("api/v1/auth/logout")
    suspend fun logout(@Query("everywhere") everywhere: Boolean = false)

    @GET("api/v1/users/me")
    suspend fun me(): Me

    @PATCH("api/v1/users/me")
    suspend fun updateMe(@Body body: UpdateMe): Me

    @POST("api/v1/users/me/password")
    suspend fun changePassword(@Body body: ChangePassword)

    @HTTP(method = "DELETE", path = "api/v1/users/me", hasBody = true)
    suspend fun deleteAccount(@Body body: PasswordOnly)

    @GET("api/v1/users/me/export")
    suspend fun export(): ResponseBody

    @GET("api/v1/users/me/preferences")
    suspend fun preferences(): UserPreferences

    @PUT("api/v1/users/me/preferences")
    suspend fun savePreferences(@Body body: UserPreferences): UserPreferences

    @GET("api/v1/users/me/sessions")
    suspend fun sessions(): List<DeviceSession>

    @DELETE("api/v1/users/me/recommendation-history")
    suspend fun clearMoodHistory(): Cleared

    @GET("api/v1/users/me/taste")
    suspend fun taste(): Taste

    /** Start fresh: earlier reactions stop shaping picks. Lists and ratings stay. */
    @DELETE("api/v1/users/me/taste")
    suspend fun resetTaste(): retrofit2.Response<Unit>

    @GET("api/v1/users/me/for-you")
    suspend fun forYou(@Query("size") size: Int = 20): ForYou

    // ------------------------------------------------------------------ library

    @GET("api/v1/watchlist")
    suspend fun watchlist(@Query("list") list: String? = null): ListView

    @POST("api/v1/watchlist")
    suspend fun save(@Body body: AddRequest): TitleState

    @DELETE("api/v1/watchlist/{titleId}")
    suspend fun unsave(@Path("titleId") titleId: String, @Query("list") list: String? = null): TitleState

    @GET("api/v1/watchlist/lists")
    suspend fun lists(): List<ListInfo>

    @POST("api/v1/watchlist/lists")
    suspend fun createList(@Body body: ListName): ListInfo

    @DELETE("api/v1/watchlist/lists/{id}")
    suspend fun deleteList(@Path("id") id: String)

    @GET("api/v1/library/titles/{id}")
    suspend fun titleState(@Path("id") id: String): TitleState

    @PUT("api/v1/library/titles/{id}/watched")
    suspend fun markWatched(@Path("id") id: String): TitleState

    @DELETE("api/v1/library/titles/{id}/watched")
    suspend fun unmarkWatched(@Path("id") id: String): TitleState

    @PUT("api/v1/library/titles/{id}/rating")
    suspend fun rate(@Path("id") id: String, @Body body: RatingBody): TitleState

    @DELETE("api/v1/library/titles/{id}/rating")
    suspend fun clearRating(@Path("id") id: String): TitleState

    @PUT("api/v1/library/titles/{id}/note")
    suspend fun setNote(@Path("id") id: String, @Body body: NoteBody): TitleState

    @DELETE("api/v1/library/titles/{id}/note")
    suspend fun clearNote(@Path("id") id: String): TitleState

    @GET("api/v1/library/watched")
    suspend fun watched(@Query("page") page: Int = 1, @Query("size") size: Int = 60): Page<WatchedItem>
}
