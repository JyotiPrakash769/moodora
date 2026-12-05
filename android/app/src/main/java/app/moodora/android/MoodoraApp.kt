package app.moodora.android

import android.app.Application
import app.moodora.android.data.CatalogRepository
import app.moodora.android.data.MoodoraApi
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/** Manual dependency container. Small enough today; Hilt can replace it when the graph grows. */
class MoodoraApp : Application() {
    val repository: CatalogRepository by lazy {
        val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
        val client = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(50, TimeUnit.SECONDS) // local LLM can take a while on a 4 GB GPU
            .build()
        val api = Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(MoodoraApi::class.java)
        CatalogRepository(api)
    }
}
