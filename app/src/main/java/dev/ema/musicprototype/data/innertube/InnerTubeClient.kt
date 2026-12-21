package dev.ema.musicprototype.data.innertube

import android.util.Log
import dev.ema.musicprototype.data.auth.SessionCredentialStore
import dev.ema.musicprototype.domain.CatalogException
import dev.ema.musicprototype.domain.ServiceLinks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Signed-in WEB_REMIX requests to music.youtube.com's InnerTube API (browse data only; no
 * playback). The client version is the signed-in page's own when known.
 */
class InnerTubeClient(
    private val store: SessionCredentialStore,
    // No cookie jar: the only cookies sent are the session's own, per request.
    private val http: OkHttpClient = OkHttpClient(),
) : InnerTubeTransport {

    override suspend fun post(endpoint: String, body: Map<String, Json>): Json {
        // Throws without a request when this session was already rejected.
        val credential = store.current()
        val clientVersion = credential.clientVersion ?: FALLBACK_CLIENT_VERSION

        val client = linkedMapOf<String, Json>(
            "clientName" to Json.of(CLIENT_NAME), "clientVersion" to Json.of(clientVersion),
            "hl" to Json.of("ko"), "gl" to Json.of("KR"),
        )
        credential.visitorId?.let { client["visitorData"] = Json.of(it) }
        val payload = LinkedHashMap(body)
        payload["context"] = Json.obj("client" to Json.Obj(client))

        val request = Request.Builder()
            .url("$ORIGIN/youtubei/v1/$endpoint?prettyPrint=false")
            .post(Json.Obj(payload).encode().toRequestBody("application/json".toMediaType()))
            .header("User-Agent", USER_AGENT)
            .header("X-YouTube-Client-Name", CLIENT_NAME_ID)
            .header("X-YouTube-Client-Version", clientVersion)
            .header("Origin", ORIGIN)
            .header("Referer", "$ORIGIN/")
            .apply {
                credential.visitorId?.let { header("X-Goog-Visitor-Id", it) }
                credential.pageId?.let { header("X-Goog-PageId", it) }
                credential.headers(ORIGIN).forEach { (name, value) -> header(name, value) }
            }
            .build()

        Log.i(TAG, "request $endpoint")
        val (status, text) = try {
            withContext(Dispatchers.IO) {
                http.newCall(request).await().use { it.code to (it.body?.string() ?: "") }
            }
        } catch (e: IOException) {
            throw CatalogException.Offline()
        }
        // A rejected request signature or revoked cookie.
        if (status == 401 || status == 403) {
            Log.i(TAG, "session rejected (HTTP $status)")
            store.markRejected()
            throw CatalogException.SignedOut()
        }
        if (status != 200) throw CatalogException.Http(status)
        val json = try { withContext(Dispatchers.Default) { Json.parse(text) } }
        catch (e: JsonParseException) { throw CatalogException.UnexpectedResponse() }
        // An expired or signed-out cookie still gets 200, as an anonymous response.
        if (json.loggedIn == false) {
            Log.i(TAG, "session rejected (logged_in=0)")
            store.markRejected()
            throw CatalogException.SignedOut()
        }
        return json
    }

    companion object {
        private const val TAG = "InnerTube"
        private const val ORIGIN = ServiceLinks.ORIGIN
        private const val CLIENT_NAME = "WEB_REMIX"
        private const val CLIENT_NAME_ID = "67"
        /** Used only when no signed-in page reported its own (the page value on 2026-09-29). */
        const val FALLBACK_CLIENT_VERSION = "1.20260927.17.00"
        const val USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"
    }
}

/** Cancellable OkHttp call: cancelling the coroutine cancels the request. */
internal suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) {
            continuation.resume(response) { _, unusedResponse, _ -> unusedResponse.close() }
        }
        override fun onFailure(call: Call, e: IOException) {
            if (continuation.isActive) continuation.resumeWithException(e)
        }
    })
}
