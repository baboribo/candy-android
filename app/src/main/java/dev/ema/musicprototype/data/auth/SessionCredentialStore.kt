package dev.ema.musicprototype.data.auth

import dev.ema.musicprototype.data.innertube.SessionCredential
import dev.ema.musicprototype.domain.CatalogException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Hands out the current credential and remembers which one the server rejected.
 * A cookie set the server rejected is identified by an in-memory fingerprint and not sent
 * again; signing in again changes it. Never falls back to anonymous requests.
 */
class SessionCredentialStore(private val session: WebSession) {
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob())
    private var rejectedFingerprint: String? = null
    private var lastFingerprint: String? = null
    private var generation = 0L
    private var page: Pair<String, Deferred<WebSession.PageConfig?>>? = null

    /** Called whenever the server rejects the session (for the account state). */
    @Volatile var onRejected: (() -> Unit)? = null

    suspend fun current(): SessionCredential {
        val cookie = session.cookieHeader() ?: throw CatalogException.SignedOut()
        val bare = SessionCredential(cookie)
        val fingerprint = bare.fingerprint ?: throw CatalogException.SignedOut()
        val config = mutex.withLock {
            if (fingerprint == rejectedFingerprint) throw CatalogException.SignedOut()
            lastFingerprint = fingerprint
            // Reuse verified account routing from the same cookie set; avoid launching a hidden WebView on every startup.
            if (page?.first != fingerprint) {
                val currentGeneration = generation
                page = fingerprint to scope.async {
                    session.cachedPageConfig(fingerprint) ?: session.pageConfig().also { loaded ->
                        if (loaded != null) mutex.withLock {
                            if (currentGeneration == generation && page?.first == fingerprint) {
                                session.rememberPageConfig(fingerprint, loaded)
                            }
                        }
                    }
                }
            }
            page!!.second
        }.await()
        return SessionCredential(
            cookie = cookie, authUser = config?.sessionIndex ?: "0", visitorId = config?.visitorData,
            clientVersion = config?.clientVersion, pageId = config?.delegatedSessionId,
        )
    }

    /** Whether a usable session is there now (no API request is made). */
    suspend fun isSignedIn(): Boolean = try {
        current()
        val config = mutex.withLock { page?.second }?.await()
        config?.loggedIn != false
    } catch (e: CatalogException.SignedOut) {
        false
    }

    suspend fun markRejected() {
        mutex.withLock {
            rejectedFingerprint = lastFingerprint
            generation++
            page?.second?.cancel()
            page = null
            session.forgetPageConfig()
        }
        onRejected?.invoke()
    }

    /** After a sign-in or sign-out: forget what was learned about the previous session. */
    suspend fun reset() = mutex.withLock {
        rejectedFingerprint = null
        generation++
        page?.second?.cancel()
        page = null
        session.forgetPageConfig()
    }
}
