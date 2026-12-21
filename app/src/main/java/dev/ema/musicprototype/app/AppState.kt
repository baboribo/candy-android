package dev.ema.musicprototype.app

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.ema.musicprototype.data.auth.SessionCredentialStore
import dev.ema.musicprototype.data.auth.WebSession
import dev.ema.musicprototype.data.network.NetworkValidation
import dev.ema.musicprototype.domain.AccountProfile
import dev.ema.musicprototype.domain.CatalogContinuation
import dev.ema.musicprototype.domain.CatalogException
import dev.ema.musicprototype.domain.CatalogScope
import dev.ema.musicprototype.domain.LibraryEdit
import dev.ema.musicprototype.domain.LibraryMembership
import dev.ema.musicprototype.domain.MusicCatalog
import dev.ema.musicprototype.domain.PlaylistDetail
import dev.ema.musicprototype.domain.QueueItem
import dev.ema.musicprototype.domain.ServiceToggle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The signed-in state as the UI sees it. Null [web] = fixtures (no in-app sign-in). */
class AccountSession(
    private val web: WebSession?,
    private val store: SessionCredentialStore?,
    private val scope: CoroutineScope,
    private val catalog: MusicCatalog,
) {
    enum class State { CHECKING, SIGNED_IN, SIGNED_OUT, UNMANAGED }

    var state by mutableStateOf(if (web == null) State.UNMANAGED else State.CHECKING)
        private set
    /** Changes when the signed-in session changes: account data on screen must reload. */
    var generation by mutableIntStateOf(0)
        private set
    var isPresentingSignIn by mutableStateOf(false)
    /** Set when this device signs out, so the new shell can show the confirmation. Cleared once shown. */
    var justSignedOut by mutableStateOf(false)
    /** Name, handle and photo from the service's account menu; null until loaded or when signed out. */
    var profile by mutableStateOf<AccountProfile?>(null)
        private set

    val canSignIn: Boolean get() = web != null

    internal var onLikeSessionReset: () -> Unit = {}

    init {
        store?.onRejected = {
            scope.launch {
                if (state != State.SIGNED_OUT) {
                    onLikeSessionReset()
                    state = State.SIGNED_OUT
                    profile = null
                    generation++
                }
            }
        }
    }

    suspend fun refresh() {
        val store = store
        if (store != null) state = if (store.isSignedIn()) State.SIGNED_IN else State.SIGNED_OUT
        loadProfile()
    }

    /** The profile for the current session; a failure leaves it empty (screens fall back to an icon). */
    suspend fun loadProfile() {
        if (state != State.SIGNED_IN && state != State.UNMANAGED) { profile = null; return }
        val started = generation
        val loaded = try {
            catalog.profile()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.i("Account", "profile not loaded: ${e.javaClass.simpleName}")
            null
        }
        if (started == generation && (state == State.SIGNED_IN || state == State.UNMANAGED)) profile = loaded
    }

    fun presentSignIn() {
        if (canSignIn) isPresentingSignIn = true
    }

    /** After the sign-in screen closes: re-read the session; a new sign-in reloads account data. */
    fun signInClosed() {
        isPresentingSignIn = false
        val web = web ?: return
        scope.launch {
            val before = state
            if (before != State.SIGNED_IN) onLikeSessionReset()
            web.persist()
            store?.reset()
            refresh()
            if (state == State.SIGNED_IN && before != State.SIGNED_IN) generation++
        }
    }

    fun signOut() {
        val web = web ?: return
        scope.launch {
            onLikeSessionReset()
            web.clear()
            store?.reset()
            state = State.SIGNED_OUT
            profile = null
            justSignedOut = true
            generation++
        }
    }
}

/** Why a request failed, as screens explain it; [detail] is the error's own text when it's none of the known cases. */
data class LoadFailure(val reason: Reason, val status: Int? = null, val detail: String? = null) {
    enum class Reason { SIGNED_OUT, HTTP, UNEXPECTED_RESPONSE, NOT_FOUND, OFFLINE, OTHER }

    /** Signing in would help. */
    val needsSignIn: Boolean get() = reason == Reason.SIGNED_OUT

    companion object {
        fun of(error: Throwable) = when (error) {
            is CatalogException.SignedOut -> LoadFailure(Reason.SIGNED_OUT)
            is CatalogException.Http -> LoadFailure(Reason.HTTP, status = error.status)
            is CatalogException.UnexpectedResponse -> LoadFailure(Reason.UNEXPECTED_RESPONSE)
            is CatalogException.NotFound -> LoadFailure(Reason.NOT_FOUND)
            is CatalogException.Offline -> LoadFailure(Reason.OFFLINE)
            else -> LoadFailure(Reason.OTHER, detail = error.message)
        }
    }
}

/** Revisions per scope; a completed write bumps the scopes it affected. */
class CatalogChanges {
    private val revisions = mutableStateMapOf<CatalogScope, Int>()

    fun revision(scope: CatalogScope): Int = revisions[scope] ?: 0

    fun invalidate(scopes: Set<CatalogScope>) {
        for (s in scopes) revisions[s] = (revisions[s] ?: 0) + 1
    }
}

/**
 * Every account write goes through here: the change shows at once, a second tap waits for the
 * write in flight, a failure restores what was shown before and is reported once, and a success
 * invalidates only the scopes the catalog says it changed.
 */
class LibraryActions(
    private val catalog: MusicCatalog,
    private val changes: CatalogChanges,
    private val scope: CoroutineScope,
) {
    /** What a write changes, as the screens show it. */
    sealed interface Key {
        data class Like(val trackId: String) : Key
        data class Save(val listId: String) : Key
        data class SongInLibrary(val trackId: String) : Key
        data class Pin(val itemId: String) : Key
    }

    /** A write that failed (and was undone on screen): what was tried, and why it failed. */
    data class Failure(val edit: LibraryEdit, val cause: LoadFailure)

    /** The last failure, until the listener has seen it. */
    var failure by mutableStateOf<Failure?>(null)
        private set

    private val written = mutableStateMapOf<Key, Boolean>()
    private val inFlight = mutableStateMapOf<Key, Unit>()

    private val likes = LikeLedger()
    private data class FirstLikedPage(val ids: List<String>, val summary: String?, val ticket: Long)
    private var firstLikedPage: FirstLikedPage? = null

    /** Cached first pages retain their own read ticket; an equal fresh page still starts a new chain. */
    data class PlaylistRead(val detail: PlaylistDetail, val likeTicket: Long?)
    private var sessionEpoch = 0L
    private val writes = mutableMapOf<Key, Job>()
    private val foregroundLikeRefresh = Mutex()

    /** Likes use fresh observations after the optimistic write completes; other edits keep their existing behavior. */
    fun value(key: Key, given: Boolean?): Boolean? =
        written[key] ?: if (key is Key.Like) likes.value(key.trackId) ?: given else given

    fun confirmedLiked(id: String): Boolean? = likes.value(id)
    fun beginLikeRead(): Long = likes.beginRead()

    fun observeQueueLikes(items: List<QueueItem>, ticket: Long) {
        for (item in items) for (variant in listOfNotNull(item.primary, item.counterpart)) {
            likes.queue(variant.track.id, variant.isLiked, ticket)
        }
    }

    /** Session boundary shared by likes, saved items, pins and song membership. */
    fun resetLikes() {
        sessionEpoch++
        writes.values.toList().forEach { it.cancel() }
        writes.clear()
        likes.reset()
        firstLikedPage = null
        written.clear()
        inFlight.clear()
        failure = null
    }

    private fun observeFirstLikedPage(detail: PlaylistDetail, ticket: Long): Boolean {
        if (!likes.isCurrent(ticket)) return false
        val ids = detail.tracks.map { it.id }
        likes.playlist(ids, ticket)
        // A malformed first page can supply positive evidence but cannot replace the fingerprint.
        if (!detail.membershipReadable) return false
        val previous = firstLikedPage
        if (previous != null && previous.ticket > ticket) return false
        firstLikedPage = FirstLikedPage(ids, detail.summary, ticket)
        return previous != null && (previous.ids != ids || previous.summary != detail.summary)
    }

    /** Ingest only actual network/catalog results, never a cached Compose screen replay. */
    suspend fun loadPlaylist(id: String): PlaylistRead {
        val ticket = likes.beginRead()
        val detail = catalog.playlist(id)
        if (id == catalog.likedSongsPageId && detail.playlist.id == id && likes.isCurrent(ticket)) {
            observeFirstLikedPage(detail, ticket)
            if (detail.next == null && detail.membershipReadable) {
                likes.completePlaylist(detail.tracks.mapTo(hashSetOf()) { it.id }, ticket)
            }
            return PlaylistRead(detail, ticket)
        }
        return PlaylistRead(detail, null)
    }

    suspend fun loadPlaylistPage(id: String, token: CatalogContinuation, ticket: Long?): PlaylistDetail.Page {
        // A cached screen/continuation inherits the first page's ticket, not the time of this request.
        val page = catalog.playlistPage(token)
        if (id == catalog.likedSongsPageId && ticket != null && likes.isCurrent(ticket)) {
            likes.playlist(page.tracks.map { it.id }, ticket)
        }
        return page
    }

    /**
     * A watcher belongs to the session that started it. In particular a retry scheduled just
     * before a logout must not acquire a NEW session's read ticket. The mutex also prevents
     * overlapping foreground scans if two lifecycle owners briefly coexist.
     */
    internal suspend fun watchLikedSongs(network: Flow<NetworkValidation>) {
        val session = sessionEpoch
        refreshLikesOnConnectivity(network) {
            foregroundLikeRefresh.withLock {
                if (session == sessionEpoch) refreshLikedSongs() else LikedRefreshResult.STOPPED
            }
        }
    }

    /**
     * One sequential, cancellable foreground refresh, independent of playback. Positive evidence
     * is useful immediately. A malformed, failed, repeated or bounded traversal cannot remove it.
     */
    internal suspend fun refreshLikedSongs(): LikedRefreshResult {
        val id = catalog.likedSongsPageId ?: return LikedRefreshResult.STOPPED
        val ticket = likes.beginRead()
        try {
            val first = catalog.playlist(id)
            currentCoroutineContext().ensureActive()
            if (first.playlist.id != id || !likes.isCurrent(ticket)) return LikedRefreshResult.STOPPED
            val seen = first.tracks.mapTo(hashSetOf()) { it.id }
            val firstChanged = observeFirstLikedPage(first, ticket)
            if (firstChanged) changes.invalidate(setOf(CatalogScope.PlaylistScope(id)))
            var readable = first.membershipReadable
            var next = first.next
            val tokens = hashSetOf<CatalogContinuation>()
            while (next != null) {
                val token = next
                if (tokens.size >= 100 || !tokens.add(token) || !likes.isCurrent(ticket)) return LikedRefreshResult.STOPPED
                // Yield between pages; a large account list must not monopolize the network.
                delay(150)
                if (!likes.isCurrent(ticket)) return LikedRefreshResult.STOPPED
                val page = catalog.playlistPage(token)
                currentCoroutineContext().ensureActive()
                if (!likes.isCurrent(ticket)) return LikedRefreshResult.STOPPED
                val ids = page.tracks.map { it.id }
                seen.addAll(ids)
                likes.playlist(ids, ticket)
                readable = readable && page.membershipReadable
                next = page.next
            }
            if (readable && likes.completePlaylist(seen, ticket) && !firstChanged) {
                // An external edit on a later page may leave the first page unchanged.
                changes.invalidate(setOf(CatalogScope.PlaylistScope(id)))
            }
            return if (readable) LikedRefreshResult.COMPLETE else LikedRefreshResult.STOPPED
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            Log.i("Write", "liked songs refresh failed: ${e.javaClass.simpleName}")
            // A network can still be validated when an individual request fails.
            // Only a transport failure is retried, and only by the bounded foreground policy.
            return if (likes.isCurrent(ticket) && e is CatalogException.Offline) LikedRefreshResult.RETRYABLE
                else LikedRefreshResult.STOPPED
        }
    }

    fun isWriting(key: Key) = key in inFlight

    fun dismissFailure() { failure = null }

    fun setLiked(trackId: String, liked: Boolean) =
        perform(LibraryEdit.Like(trackId, liked), Key.Like(trackId), liked)

    fun setSaved(membership: LibraryMembership, saved: Boolean) =
        perform(LibraryEdit.Save(membership.listId, saved), Key.Save(membership.listId), saved)

    fun setInLibrary(trackId: String, toggle: ServiceToggle, inLibrary: Boolean) =
        perform(LibraryEdit.SongInLibrary(toggle, inLibrary), Key.SongInLibrary(trackId), inLibrary)

    /** [itemId] is the card's id (BrowseItem.id). */
    fun setPinned(itemId: String, toggle: ServiceToggle, pinned: Boolean) =
        perform(LibraryEdit.Pin(toggle, pinned), Key.Pin(itemId), pinned)

    private fun perform(edit: LibraryEdit, key: Key, showing: Boolean) {
        if (key in inFlight) return
        Log.i("Write", "write ${key::class.simpleName} → $showing")
        val previous = written[key]
        val session = sessionEpoch
        fun current() = session == sessionEpoch
        written[key] = showing
        inFlight[key] = Unit
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                if (!current()) return@launch
                val affected = catalog.apply(edit)
                if (!current()) return@launch
                if (key is Key.Like) {
                    likes.written(key.trackId, showing)
                    written.remove(key)
                }
                changes.invalidate(affected)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!current()) return@launch
                // Back to what was shown before: the earlier write, or else the data's own value.
                if (previous == null) written.remove(key) else written[key] = previous
                Log.e("Write", "write failed, reverted: ${e.message}")
                failure = Failure(edit, LoadFailure.of(e))
            } finally {
                if (current()) {
                    if (key is Key.Like) written.remove(key)
                    writes.remove(key)
                    inFlight.remove(key)
                }
            }
        }
        writes[key] = job
        job.start()
    }
}
