package app.moodora.android.data

import android.content.Context
import android.os.SystemClock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Where the API is right now.
 *
 * Release builds look the address up in the website's `app-config.json` ([configUrl]), which Cloudflare Pages
 * writes from the same `VITE_API_BASE` the website uses. So when the API moves (a quick tunnel gets a new address
 * on every restart), changing that one setting moves the website and every installed app, with no new APK.
 *
 * The last address found is remembered, so the app starts on it even offline; [builtIn] is used until the first
 * lookup succeeds. When the API can't be reached, the address is looked up again (at most every 30 s) and the
 * request retried once if it changed. Only https addresses are accepted unless [allowHttp] (debug builds).
 */
class ApiAddress(context: Context, builtIn: String, private val configUrl: String?, private val allowHttp: Boolean) {
    private val prefs = context.getSharedPreferences("api_address", Context.MODE_PRIVATE)
    private val lookups = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    @Volatile var current: HttpUrl = prefs.getString(KEY, null)?.let(::accept) ?: builtIn.toHttpUrl()
        private set
    @Volatile private var lastLookup = 0L
    /** Set once the first lookup of this run has finished, so requests started meanwhile wait for it. */
    @Volatile private var looked = false

    private fun accept(s: String): HttpUrl? = s.trim().toHttpUrlOrNull()?.takeIf { it.isHttps || allowHttp }

    /** Looks the address up, at most every 30 s, updating [current]. Runs on OkHttp's threads, never the main one. */
    @Synchronized
    fun refresh() {
        try {
            val url = configUrl?.takeIf { it.isNotBlank() } ?: return
            val now = SystemClock.elapsedRealtime()
            if (lastLookup != 0L && now - lastLookup < MIN_GAP_MS) return
            lastLookup = now
            val found = runCatching {
                lookups.newCall(Request.Builder().url(url).header("Cache-Control", "no-cache").build()).execute().use { r ->
                    if (!r.isSuccessful) null
                    else Json.parseToJsonElement(r.body?.string().orEmpty()).jsonObject["apiBase"]?.jsonPrimitive?.content
                }
            }.getOrNull()?.let(::accept) ?: return
            if (found != current) {
                current = found
                prefs.edit().putString(KEY, found.toString()).apply()
            }
        } finally {
            looked = true
        }
    }

    private fun Request.to(base: HttpUrl): Request =
        newBuilder().url(url.newBuilder().scheme(base.scheme).host(base.host).port(base.port).build()).build()

    /**
     * Sends every request to [current]. When the API can't be reached there, looks the address up again and retries
     * once if it is now somewhere else (perhaps found by another request meanwhile).
     */
    val interceptor = Interceptor { chain ->
        if (!looked) refresh() // the first lookup of this run; concurrent requests wait on the lock
        val request = chain.request()
        val used = current
        val response = try {
            chain.proceed(request.to(used))
        } catch (e: IOException) {
            refresh()
            val now = current
            if (now != used) return@Interceptor chain.proceed(request.to(now)) else throw e
        }
        if (response.code in GONE) {
            refresh()
            val now = current
            if (now != used) {
                response.close()
                return@Interceptor chain.proceed(request.to(now))
            }
        }
        response
    }

    private companion object {
        const val KEY = "base"
        const val MIN_GAP_MS = 30_000L
        /** What Cloudflare answers for a tunnel that no longer exists or has nothing behind it. */
        val GONE = setOf(404, 502, 530)
    }
}
