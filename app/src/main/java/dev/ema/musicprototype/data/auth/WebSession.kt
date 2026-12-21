package dev.ema.musicprototype.data.auth

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.edit
import dev.ema.musicprototype.data.innertube.Json
import dev.ema.musicprototype.domain.ServiceLinks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * The app's own signed-in music.youtube.com session, kept by the WebView cookie store
 * (Android's counterpart of the iOS app's WebKit data store).
 *
 * Credentials live only in this app's WebView storage. They are read at request time and
 * dropped: never logged or copied elsewhere. Sign-in happens on the official pages in a
 * WebView sharing that store; local sign-out clears it (no server-side logout).
 */
class WebSession(private val context: Context) {

    /** What a signed-in YouTube Music page reports about itself (values stay in memory). */
    data class PageConfig(
        val loggedIn: Boolean,
        val clientVersion: String?,
        val sessionIndex: String?,
        val delegatedSessionId: String?,
        val visitorData: String?,
    )

    private val configCache = context.applicationContext.getSharedPreferences("session-page-config", Context.MODE_PRIVATE)

    /**
     * A previously verified page's routing metadata, bound to the signed-in cookie fingerprint.
     * No cookies, hashes used for Authorization, or readable authentication values are stored here.
     */
    fun cachedPageConfig(fingerprint: String, nowMillis: Long = System.currentTimeMillis()): PageConfig? {
        val storedAt = configCache.getLong("savedAt", 0L)
        if (configCache.getString("fingerprint", null) != fingerprint ||
            nowMillis - storedAt !in 0 until CONFIG_MAX_AGE_MILLIS
        ) return null
        val raw = configCache.getString("page", null) ?: return null
        val json = runCatching { Json.parse(raw) }.getOrNull() ?: return null
        val version = json["clientVersion"]?.string?.takeIf { it.isNotBlank() } ?: return null
        return PageConfig(
            loggedIn = true,
            clientVersion = version,
            sessionIndex = json["sessionIndex"]?.string,
            delegatedSessionId = json["delegated"]?.string,
            visitorData = json["visitor"]?.string,
        )
    }

    fun rememberPageConfig(fingerprint: String, config: PageConfig, nowMillis: Long = System.currentTimeMillis()) {
        if (!config.loggedIn || config.clientVersion.isNullOrBlank()) return
        val json = Json.obj(
            "clientVersion" to Json.of(config.clientVersion),
            "sessionIndex" to (config.sessionIndex?.let(Json::of) ?: Json.Null),
            "delegated" to (config.delegatedSessionId?.let(Json::of) ?: Json.Null),
            "visitor" to (config.visitorData?.let(Json::of) ?: Json.Null),
        )
        configCache.edit {
            putString("fingerprint", fingerprint)
            putLong("savedAt", nowMillis)
            putString("page", json.encode())
        }
    }

    fun forgetPageConfig() = configCache.edit { clear() }

    /** youtube.com cookies of this store as one Cookie header, HttpOnly included. */
    fun cookieHeader(): String? = CookieManager.getInstance().getCookie(ORIGIN)?.takeIf { it.isNotBlank() }

    /**
     * Loads music.youtube.com in a hidden WebView on this store and reads its `ytcfg`.
     * Only a WEB_REMIX page counts; anything else returns null and requests use the fallback version.
     */
    @SuppressLint("SetJavaScriptEnabled")
    suspend fun pageConfig(): PageConfig? = withContext(Dispatchers.Main) {
        val webView = WebView(context.applicationContext)
        try {
            webView.settings.javaScriptEnabled = true
            webView.settings.domStorageEnabled = true
            val loaded = withTimeoutOrNull(12_000) {
                suspendCancellableCoroutine { continuation ->
                    webView.webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String) {
                            if (continuation.isActive) continuation.resume(Unit)
                        }
                    }
                    webView.loadUrl("$ORIGIN/")
                }
            }
            if (loaded == null) Log.i(TAG, "page config: load timed out")
            val raw = withTimeoutOrNull(4_000) {
                suspendCancellableCoroutine<String> { continuation ->
                    webView.evaluateJavascript(CONFIG_SCRIPT) { if (continuation.isActive) continuation.resume(it) }
                }
            } ?: return@withContext null
            val result = runCatching { Json.parse(raw) }.getOrNull()
            if (result?.get("clientName")?.string != "WEB_REMIX") {
                Log.i(TAG, "page config unavailable (client ${result?.get("clientName")?.string ?: "-"})")
                return@withContext null
            }
            val config = result ?: return@withContext null
            PageConfig(
                loggedIn = config["loggedIn"]?.bool == true,
                clientVersion = config["clientVersion"]?.string,
                sessionIndex = config["sessionIndex"]?.string,
                delegatedSessionId = config["delegated"]?.string,
                visitorData = config["visitor"]?.string,
            ).also {
                // Presence and the public client version only.
                Log.i(TAG, "page config: loggedIn ${it.loggedIn} client ${it.clientVersion ?: "-"} brand ${it.delegatedSessionId != null}")
            }
        } finally {
            webView.stopLoading()
            webView.destroy()
        }
    }

    /** App-local sign-out: removes everything this store holds. The server session is not revoked. */
    suspend fun clear() = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { continuation ->
            CookieManager.getInstance().removeAllCookies { if (continuation.isActive) continuation.resume(Unit) }
        }
        WebStorage.getInstance().deleteAllData()
        CookieManager.getInstance().flush()
        forgetPageConfig()
        Log.i(TAG, "local sign-out: web storage cleared")
    }

    /** Writes the cookie store to disk so a sign-in survives the process. */
    fun persist() = CookieManager.getInstance().flush()

    companion object {
        const val ORIGIN = ServiceLinks.ORIGIN
        /** The official Google sign-in, returning to YouTube Music. */
        const val SIGN_IN_URL = "https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F"
        // Not "Auth": Google Play services logs under that tag too.
        private const val TAG = "WebSession"
        private const val CONFIG_MAX_AGE_MILLIS = 24 * 60 * 60 * 1000L

        private val CONFIG_SCRIPT = """
            (function() {
              const c = (window.ytcfg && ytcfg.get) ? ytcfg : null;
              const ctx = c ? (c.get('INNERTUBE_CONTEXT') || {}) : {};
              return {
                loggedIn: c ? !!c.get('LOGGED_IN') : false,
                clientName: ctx.client ? ctx.client.clientName : null,
                clientVersion: ctx.client ? ctx.client.clientVersion : null,
                sessionIndex: c && c.get('SESSION_INDEX') !== undefined ? String(c.get('SESSION_INDEX')) : null,
                delegated: c ? (c.get('DELEGATED_SESSION_ID') || null) : null,
                visitor: c ? (c.get('VISITOR_DATA') || null) : null
              };
            })();
        """.trimIndent()
    }
}
