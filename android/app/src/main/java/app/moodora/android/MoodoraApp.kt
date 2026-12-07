package app.moodora.android

import android.app.Application
import app.moodora.android.data.AccountRepository
import app.moodora.android.data.ApiAddress
import app.moodora.android.data.CatalogRepository
import app.moodora.android.data.MoodoraApi
import app.moodora.android.data.TokenStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/** Manual dependency container. Small enough today; Hilt can replace it when the graph grows. */
class MoodoraApp : Application() {
    /** Lives as long as the process; used for work that must outlast a screen (e.g. forgetting a revoked token). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val tokens: TokenStore by lazy { TokenStore(this, appScope) }

    /** The API's current address, looked up from the website in release builds. */
    private val address by lazy {
        ApiAddress(this, BuildConfig.API_BASE, BuildConfig.API_CONFIG.ifBlank { null }, allowHttp = BuildConfig.DEBUG)
    }

    private val api: MoodoraApi by lazy {
        // encodeDefaults: request bodies must send every field (e.g. personalisationEnabled = true), not only changed ones.
        val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }
        val client = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(50, TimeUnit.SECONDS) // local LLM can take a while on a 4 GB GPU
            .addInterceptor(address.interceptor)
            .addInterceptor(tokens.interceptor(appScope))
            .build()
        Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(MoodoraApi::class.java)
    }

    val repository: CatalogRepository by lazy { CatalogRepository(api) }
    val account: AccountRepository by lazy { AccountRepository(api, tokens) }
}
