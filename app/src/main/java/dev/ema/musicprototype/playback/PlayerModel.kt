package dev.ema.musicprototype.playback

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.ema.musicprototype.app.LibraryActions
import dev.ema.musicprototype.domain.Artist
import dev.ema.musicprototype.domain.CatalogContinuation
import dev.ema.musicprototype.domain.MusicCatalog
import dev.ema.musicprototype.domain.PlaybackException
import dev.ema.musicprototype.domain.QueueItem
import dev.ema.musicprototype.domain.QueuePage
import dev.ema.musicprototype.domain.QueueSeed
import dev.ema.musicprototype.domain.QueueSource
import dev.ema.musicprototype.domain.QueueVariant
import dev.ema.musicprototype.domain.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.util.UUID

enum class RepeatMode { OFF, ALL, ONE }

/**
 * The service's real queue (`/next`) and what plays from it. The queue lives here; [engine] plays
 * the current entry with the next one prepared, and reports position, gapless advances and skips
 * from outside the app. Without an engine (sample data, tests) a mock clock stands in for audio:
 * it moves the position once a second while playing and moves on at the end of a song.
 */
class PlayerModel(
    private val catalog: MusicCatalog,
    private val actions: LibraryActions,
    private val scope: CoroutineScope,
    private val engine: PlaybackEngine? = null,
    private val events: PlaybackEvents? = null,
    sleepNow: () -> Long = android.os.SystemClock::elapsedRealtime,
) {
    enum class QueueStatus { IDLE, LOADING, FAILED }

    var queue by mutableStateOf<List<QueueItem>>(emptyList())
        private set
    var selectedIndex by mutableIntStateOf(0)
        private set
    private var playingState by mutableStateOf(false)
    var isPlaying: Boolean
        get() = playingState
        private set(value) {
            playingState = value
            // A restored queue loads its audio only when it is played.
            if (value && engineIdle) {
                syncEngine(restart = true)
                prefetch()
            } else {
                engine?.setPlaying(value)
            }
            runClock()
        }
    var position by mutableDoubleStateOf(0.0)
        private set
    var isShuffling by mutableStateOf(false)
        private set
    var repeatMode by mutableStateOf(RepeatMode.OFF)
        private set
    /** Where the queue came from, shown in the Queue header ("출처: … 믹스"). */
    var queueSource by mutableStateOf<QueueSource?>(null)
        private set
    var queueStatus by mutableStateOf(QueueStatus.IDLE)
        private set
    /**
     * The listener's 노래/동영상 choice. It carries over to later entries, as in YouTube Music:
     * each entry shows that side when it has one.
     */
    var prefersVideo by mutableStateOf(false)
        private set

    private var unshuffled by mutableStateOf<List<QueueItem>>(emptyList())
    /** Original entries always precede recommendations, in both orders. Null marks an open-ended queue. */
    private var repeatScopeSize by mutableStateOf<Int?>(null)
    /** A continuation is part of its original read, not a new snapshot of account likes. */
    private data class QueueContinuation(val token: CatalogContinuation, val likeRead: Long, val original: Boolean)
    private var continuation by mutableStateOf<QueueContinuation?>(null)
    /** What the service plays once the queue runs out (an album's 자동 믹스), fetched near the end. */
    private var automix by mutableStateOf<QueueSeed.Automix?>(null)
    private var lastSeed: QueueSeed? = null
    private var loadJob: Job? = null
    private var pageJob: Job? = null
    /** An advance at a page boundary whose next entry isn't available yet. */
    private enum class PendingAdvance { MANUAL, AT_END }
    private var pendingAdvance: PendingAdvance? = null
    private var shuffleFromStart = false
    private val failedEntries = mutableStateMapOf<String, Unit>()
    private val removedIds = mutableSetOf<String>()
    private var duplicateAttempt: Pair<String, QueuePlacement>? = null
    // A new queue/account invalidates any in-flight read before it may mutate playback.
    private var pendingQueueAdd by mutableStateOf<Any?>(null)
    private var queueGeneration = 0L
    private var lastRemoval: QueueRemoval? = null
    /** Process-owned timer, shared by both player layouts and the real session. */
    internal val sleepTimer = SleepTimer(scope, sleepNow,
        pausePlayback = { pendingAdvance = null; isPlaying = false },
        pauseAtTrackEnd = { engine?.setPauseAtTrackEnd(it) },
        applyGain = { engine?.setSleepGain(it) })

    /** MOCK: stands in for the audio clock when there is no engine. */
    private var clock: Job? = null

    /** MOCK: whether the stand-in clock runs without an engine (developer flag); off, the position moves only when scrubbed. */
    var mockClock: Boolean = true
        set(value) {
            field = value
            runClock()
        }
    /** Lengths the engine read from the audio, for tracks whose listing had none (an artist's top songs). */
    private val audioDurations = mutableStateMapOf<String, Double>()

    /** Why the current song stopped, until the listener has seen it. */
    var failure by mutableStateOf<Throwable?>(null)
        private set
    /** The track already given its one automatic retry (cleared when the track changes). */
    private var retried: String? = null
    /** A restored queue whose audio the engine hasn't been given yet. */
    private var engineIdle = false

    /** The current video's picture heights on offer, best first (empty for audio). */
    var videoQualities by mutableStateOf<List<Int>>(emptyList())
        private set
    /** The picture height playing now, if a picture is. */
    var videoHeight by mutableStateOf<Int?>(null)
        private set
    /** The height the listener fixed, or null for automatic. Kept for later videos. */
    var chosenVideoHeight by mutableStateOf<Int?>(null)
        private set

    fun dismissFailure() {
        failure = null
    }

    init {
        engine?.listener = object : PlaybackEngine.Listener {
            override fun onPlayingChanged(playing: Boolean) {
                playingState = playing
                if(playing) sleepTimer.expireIfDue()
            }

            override fun onDuration(trackId: String, seconds: Double) {
                if (seconds > 0 && seconds.isFinite() && audioDurations[trackId] != seconds) audioDurations[trackId] = seconds
            }

            override fun onPosition(seconds: Double) {
                position = boundedPosition(seconds)
            }

            override fun onAdvanced() {
                // A transition can already be in flight when pause-at-end is armed.
                // The engine has dropped the finished item. Restore that item paused,
                // preserving the selection and the next entry for explicit navigation.
                if (sleepTimer.finishTrack()) {
                    position = duration
                    syncEngine(restart = true)
                    return
                }
                val next = nextPlayable() ?: return
                duplicateAttempt = null
                selectedIndex = next
                position = 0.0
                retried = null
                syncEngine(restart = false)
                prefetch()
            }

            override fun onEnded() = reachedEnd()

            override fun onSleepBoundary() {
                if(sleepTimer.finishTrack()) position = duration
            }

            override fun onFailed(error: Throwable) = recover(error)

            override fun onSkip(next: Boolean) = if (next) next() else previous()

            override fun onVideoQualities(heights: List<Int>, playing: Int?) {
                videoQualities = heights
                videoHeight = playing
            }
        }
    }

    val currentItem: QueueItem? get() = queue.getOrNull(selectedIndex)
    /** The side of the current entry being shown (song or its video). */
    val currentVariant: QueueVariant? get() = currentItem?.variant(prefersVideo)
    val currentTrack: Track? get() = currentVariant?.track
    /** Whether the current entry has both a song and a video. */
    val canSwitchMedia: Boolean get() = currentItem?.let { item ->
        item.counterpart?.let { it.kind.isVideo != item.primary.kind.isVideo }
    } == true
    val isShowingVideo: Boolean get() = currentVariant?.kind?.isVideo == true
    /** Whether the current entry plays as a video with its picture (동영상 chosen, or the entry is only a video). */
    val playsVideo: Boolean get() = engine != null && currentItem?.let { media(it).video } == true
    /** The entries after the current one (a view of [queue], which is replaced rather than changed). */
    val upcoming: List<QueueItem> get() = queue.subList((selectedIndex + 1).coerceAtMost(playbackLimit), playbackLimit)

    /** UI-only partition of the already playable upcoming order. Never guess recommendation
     * membership for open-ended sources (or invent a repeat boundary). */
    internal data class UpcomingSections(val next: List<QueueItem>, val recommended: List<QueueItem>)
    internal data class UpcomingGroup(val recommended: Boolean, val items: List<QueueItem>)
    private fun isRecommendation(index: Int): Boolean =
        repeatScopeSize?.let { index >= it && !queue[index].manuallyAdded } == true

    internal val upcomingSections: UpcomingSections
        get() {
            val groups = upcomingGroups
            return UpcomingSections(groups.filterNot { it.recommended }.flatMap { it.items },
                groups.filter { it.recommended }.flatMap { it.items })
        }

    // Preserve exact playback order even after stepping back into a previously played
    // recommendation. Manual entries retain their origin instead of being relabelled.
    internal val upcomingGroups: List<UpcomingGroup>
        get() {
            val groups = mutableListOf<UpcomingGroup>()
            var start = (selectedIndex + 1).coerceAtMost(playbackLimit)
            while (start < playbackLimit) {
                val recommended = isRecommendation(start)
                var end = start + 1
                while (end < playbackLimit && isRecommendation(end) == recommended) end++
                groups += UpcomingGroup(recommended, queue.subList(start, end))
                start = end
            }
            return groups
        }

    enum class QueuePlacement { NEXT, END }
    enum class QueueAddResult { ADDED, DUPLICATE, UNAVAILABLE, METADATA_UNAVAILABLE }

    // The initial watch response can replace fallback entries and IDs. Do not accept an
    // edit that would be silently lost while that response is still being resolved.
    val canEditQueue: Boolean
        get() = currentItem != null && queueStatus == QueueStatus.IDLE &&
            (repeatMode != RepeatMode.ALL || selectedIndex < playbackLimit)

    val canAddToQueue: Boolean get() = canEditQueue && pendingQueueAdd == null

    suspend fun addToQueue(track: Track, placement: QueuePlacement): QueueAddResult {
        if (!canAddToQueue || !track.isPlayable) {
            duplicateAttempt = null
            return QueueAddResult.UNAVAILABLE
        }
        val attempt = track.id to placement
        // Warn before making a network request when the exact ID is already present.
        if (upcoming.any { it.isPlayable && it.matches(track) } && duplicateAttempt != attempt) {
            duplicateAttempt = attempt
            return QueueAddResult.DUPLICATE
        }
        val currentId = currentItem?.id
        val generationAtRequest = queueGeneration
        val request = Any()
        val cached = queue.firstOrNull { item -> item.isPlayable && item.matches(track) &&
            // Local fallback rows may lack service metadata. A validated manual entry,
            // a paired item, or a service row can be copied without another read.
            (item.manuallyAdded || item.counterpart != null || !item.id.startsWith("local."))
        }
        pendingQueueAdd = request
        val resolved = try {
            cached ?: catalog.resolveQueueItem(track)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } finally {
            // Do not clear a newer operation after a queue replacement.
            if (pendingQueueAdd === request) pendingQueueAdd = null
        }
        currentCoroutineContext().ensureActive()
        // A replacement explicitly invalidates the request even if it starts with the same track.
        // See the generation guard below; current entry change also invalidates placement.
        if (generationAtRequest != queueGeneration) return QueueAddResult.UNAVAILABLE
        if (!canEditQueue || currentItem?.id != currentId) {
            duplicateAttempt = null
            return QueueAddResult.UNAVAILABLE
        }
        if (resolved == null || !resolved.isPlayable || !resolved.matches(track) ||
            listOfNotNull(resolved.primary, resolved.counterpart).none { it.track.id == track.id && it.track.isPlayable }) {
            duplicateAttempt = null
            return QueueAddResult.METADATA_UNAVAILABLE
        }
        // The returned counterpart may reveal a duplicate that wasn't identifiable
        // from the catalog row's video ID alone. Re-check against the current queue.
        val ids = listOfNotNull(resolved.primary.track.id, resolved.counterpart?.track?.id).toSet()
        val duplicate = upcoming.any { it.isPlayable && (it.primary.track.id in ids || it.counterpart?.track?.id in ids) }
        if (duplicate && duplicateAttempt != attempt) {
            duplicateAttempt = attempt
            return QueueAddResult.DUPLICATE
        }
        duplicateAttempt = null
        lastRemoval = null
        val entry = resolved.copy(id = "manual.${UUID.randomUUID()}", manuallyAdded = true)
        val current = checkNotNull(currentItem)
        val boundary = repeatScopeSize
        val inOriginal = boundary != null && selectedIndex < boundary
        val index = when {
            placement == QueuePlacement.NEXT -> selectedIndex + 1
            // END means the end of the *loaded* original segment. A later page
            // extends it without moving entries the listener has already placed.
            inOriginal -> boundary!!
            else -> ((selectedIndex + 1) until playbackLimit).firstOrNull(::isRecommendation) ?: playbackLimit
        }
        val target = queue.getOrNull(index)
        val originalIndex = when {
            placement == QueuePlacement.NEXT -> unshuffled.indexOfFirst { it.id == current.id } + 1
            inOriginal -> boundary!!
            target != null -> unshuffled.indexOfFirst { it.id == target.id }.coerceAtLeast(0)
            else -> unshuffled.size
        }
        queue = queue.toMutableList().apply { add(index, entry) }
        unshuffled = unshuffled.toMutableList().apply { add(originalIndex, entry) }
        if (inOriginal) repeatScopeSize = boundary!! + 1
        finishPendingAdvance()
        syncEngine(restart = false)
        return QueueAddResult.ADDED
    }

    data class QueueRemoval internal constructor(
        internal val item: QueueItem, internal val previousId: String?, internal val nextId: String?,
        internal val originalPreviousId: String?, internal val originalNextId: String?,
        internal val original: Boolean, internal val failed: Boolean,
    )

    fun removeUpcoming(id: String): QueueRemoval? {
        val index = queue.indexOfFirst { it.id == id }
        if (!canEditQueue || index <= selectedIndex || index >= playbackLimit) return null
        val originalIndex = unshuffled.indexOfFirst { it.id == id }
        if (originalIndex < 0) return null
        val original = repeatScopeSize?.let { index < it } == true
        val removal = QueueRemoval(queue[index], queue.getOrNull(index - 1)?.id, queue.getOrNull(index + 1)?.id,
            unshuffled.getOrNull(originalIndex - 1)?.id, unshuffled.getOrNull(originalIndex + 1)?.id,
            original, id in failedEntries)
        queue = queue.filterNot { it.id == id }
        unshuffled = unshuffled.filterNot { it.id == id }
        if (original) repeatScopeSize = repeatScopeSize!! - 1
        removedIds += id
        failedEntries.remove(id)
        duplicateAttempt = null
        lastRemoval = removal
        syncEngine(restart = false)
        prefetch()
        return removal
    }

    fun undoQueueRemoval(removal: QueueRemoval): Boolean {
        if (!canEditQueue || lastRemoval !== removal || queue.any { it.id == removal.item.id }) return false
        fun insertion(items: List<QueueItem>, previous: String?, next: String?): Int? {
            val after = next?.let { id -> items.indexOfFirst { it.id == id } }?.takeIf { it >= 0 }
            val before = previous?.let { id -> items.indexOfFirst { it.id == id } }?.takeIf { it >= 0 }
            return after ?: before?.plus(1)
        }
        val index = insertion(queue, removal.previousId, removal.nextId) ?: return false
        val originalIndex = insertion(unshuffled, removal.originalPreviousId, removal.originalNextId) ?: return false
        if (index <= selectedIndex || index > playbackLimit) return false
        val boundary = repeatScopeSize
        if (boundary != null && (if (removal.original) index > boundary || originalIndex > boundary
                else index < boundary || originalIndex < boundary)) return false
        queue = queue.toMutableList().apply { add(index, removal.item) }
        unshuffled = unshuffled.toMutableList().apply { add(originalIndex, removal.item) }
        if (removal.original) repeatScopeSize = boundary!! + 1
        removedIds.remove(removal.item.id)
        if (removal.failed) failedEntries[removal.item.id] = Unit
        lastRemoval = null
        duplicateAttempt = null
        finishPendingAdvance()
        syncEngine(restart = false)
        return true
    }

    fun canMoveUpcoming(id: String, targetId: String): Boolean {
        if (!canEditQueue || id == targetId) return false
        val from = queue.indexOfFirst { it.id == id }
        val to = queue.indexOfFirst { it.id == targetId }
        if (from <= selectedIndex || to <= selectedIndex || from >= playbackLimit || to >= playbackLimit) return false
        val boundary = repeatScopeSize ?: queue.size
        // Stay within the known origin/repeat boundary until a cross-group policy is agreed.
        return (from < boundary) == (to < boundary) &&
            (minOf(from, to)..maxOf(from, to)).all { isRecommendation(it) == isRecommendation(from) }
    }

    fun moveUpcoming(id: String, targetId: String): Boolean {
        if (!canMoveUpcoming(id, targetId)) return false
        val from = queue.indexOfFirst { it.id == id }
        val to = queue.indexOfFirst { it.id == targetId }
        val forward = to > from
        val item = queue[from]
        queue = queue.toMutableList().apply { removeAt(from); add(to, item) }
        unshuffled = unshuffled.toMutableList().apply {
            removeAll { it.id == id }
            val target = indexOfFirst { it.id == targetId }
            add(target + if (forward) 1 else 0, item)
        }
        duplicateAttempt = null
        lastRemoval = null
        syncEngine(restart = false)
        return true
    }

    private fun clearQueueEdits() {
        queueGeneration++
        pendingQueueAdd = null
        removedIds.clear()
        duplicateAttempt = null
        lastRemoval = null
    }
    val duration: Double
        get() {
            val track = currentTrack ?: return 0.0
            return track.duration?.takeIf { it.isFinite() && it > 0 } ?: audioDurations[track.id] ?: 0.0
        }
    /** How much of the song has played, 0 to 1 (0 while the length is unknown). */
    val progress: Float get() = if (duration > 0) (position / duration).toFloat().coerceIn(0f, 1f) else 0f
    val canGoNext: Boolean get() = nextPlayable() != null || canFetchNext()
    val canGoPrevious: Boolean get() = currentTrack != null

    fun likeState(id: String): Boolean? = actions.value(LibraryActions.Key.Like(id), null)
    fun isFavorite(id: String): Boolean = likeState(id) == true
    val currentTrackLikeState: Boolean? get() = currentTrack?.let { likeState(it.id) }
    val isCurrentTrackFavorite: Boolean get() = currentTrackLikeState == true
    val isCurrentTrackLikeWriting: Boolean get() = currentTrack?.let { actions.isWriting(LibraryActions.Key.Like(it.id)) } == true

    fun toggleFavorite() {
        val id = currentTrack?.id ?: return
        // Unknown is an explicit add, never an unverified removal.
        actions.setLiked(id, likeState(id) != true)
    }

    // Starting playback

    /** YouTube Music starts a song's radio from a Home or search song. */
    fun startMix(track: Track) = start(QueueSeed.Radio(track), track, QueueSource.Mix(track.title))

    fun startRadio(track: Track) = start(QueueSeed.Radio(track), track, QueueSource.Radio(track.title))

    /** Artist page play: the artist's 믹스 queue when the page offered one. */
    fun startRadio(artist: Artist, songs: List<Track>, playlistId: String?) =
        start(QueueSeed.ArtistMix(playlistId, songs), songs.firstOrNull(), QueueSource.Radio(artist.name))

    fun play(
        track: Track, tracks: List<Track>, source: QueueSource?, playlistId: String? = null,
        shuffle: Boolean = false, infinite: Boolean = false,
    ) = start(QueueSeed.FromList(playlistId, tracks, track), track, source, shuffle, infinite)

    private fun start(
        seed: QueueSeed, showing: Track?, source: QueueSource?, shuffle: Boolean = false, infinite: Boolean = false,
    ) {
        sleepTimer.cancelTrackEnd()
        loadJob?.cancel(); pageJob?.cancel()
        clearQueueEdits()
        lastSeed = seed
        queueSource = source
        queueStatus = QueueStatus.LOADING
        continuation = null
        automix = null
        pendingAdvance = null
        failedEntries.clear()
        repeatScopeSize = 0.takeIf { seed is QueueSeed.FromList && source != null && !infinite }
        repeatMode = if (seed is QueueSeed.FromList) RepeatMode.OFF else supportedRepeatMode(repeatMode)
        isShuffling = shuffle
        shuffleFromStart = shuffle
        // Start immediately and keep known original rows available if the service is slow or unavailable.
        if (showing != null) {
            val knownStart = if (seed is QueueSeed.FromList && repeatScopeSize != null) startIndex(seed) else -1
            if (knownStart >= 0 && seed is QueueSeed.FromList) {
                setQueue(seed.tracks.mapIndexed(::localEntry), knownStart)
            } else {
                setQueue(listOf(QueueItem.local(showing)), 0)
            }
            isPlaying = true
        } else {
            // Nothing to show until the service answers; don't leave the previous song on screen.
            setQueue(emptyList(), 0)
            isPlaying = false
        }
        load(seed)
    }

    fun retryQueue() {
        if (queueStatus != QueueStatus.FAILED) return
        val seed = lastSeed ?: return
        loadJob?.cancel()
        pageJob?.cancel()
        continuation = null
        automix = null
        load(seed)
    }

    private fun load(seed: QueueSeed) {
        queueStatus = QueueStatus.LOADING
        val likeRead = actions.beginLikeRead()
        loadJob = scope.launch {
            try {
                val page = catalog.queue(seed)
                currentCoroutineContext().ensureActive()
                queueStatus = QueueStatus.IDLE
                apply(seed, page, likeRead)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A transport may throw after cancellation; it must not mark the replacement queue failed.
                currentCoroutineContext().ensureActive()
                queueStatus = QueueStatus.FAILED
                finishPendingAdvance()
                stopWaitingForAdvance()
                syncEngine(restart = false)
            }
        }
    }

    private fun apply(seed: QueueSeed, page: QueuePage, likeRead: Long) {
        actions.observeQueueLikes(page.items, likeRead)
        if (page.isInfinite) {
            repeatScopeSize = null
            repeatMode = supportedRepeatMode(repeatMode)
        }
        val selected = page.selectedIndex?.takeIf { page.items.getOrNull(it)?.isPlayable == true }
            ?: page.items.indexOfFirst { it.isPlayable && it.track.id == currentTrack?.id }.takeIf { it >= 0 }
            ?: page.items.indexOfFirst { it.isPlayable }.coerceAtLeast(0)
        val prefix = if (seed is QueueSeed.FromList && repeatScopeSize != null) missingPrefix(seed, page.items, selected) else emptyList()
        continuation = page.next?.let { QueueContinuation(it, likeRead, original = repeatScopeSize != null) }
        automix = page.automix
        if (page.items.isNotEmpty()) {
            val items = prefix + page.items
            // A skip on the fallback queue while /next was loading keeps the song already playing.
            val advancedTo = currentItem?.takeIf { seed is QueueSeed.FromList && it.track.id != seed.start.id && repeatScopeSize != null }
            val index = advancedTo?.let { current -> items.indexOfFirst { it.track.id == current.track.id } }?.takeIf { it >= 0 }
                ?: prefix.size + selected
            setQueue(items, index)
        } else syncEngine(restart = false)
        finishPendingAdvance()
        if (!canFetchNext()) stopWaitingForAdvance()
        events?.record(PlaybackEvents.Kind.PLAYER, "queue ${page.items.size} entries, more ${page.next != null}, automix ${page.automix != null}")
        if (currentTrack == null) isPlaying = false
        prefetch()
    }

    /** A service queue opened on a later song can omit the beginning already shown on the detail page. */
    private fun missingPrefix(seed: QueueSeed.FromList, items: List<QueueItem>, selected: Int): List<QueueItem> {
        if (items.getOrNull(selected)?.matches(seed.start) != true) return emptyList()
        var known = startIndex(seed) - 1
        var returned = selected - 1
        while (known >= 0 && returned >= 0) {
            val track = seed.tracks[known]
            val item = items[returned]
            when {
                item.matches(track) -> { known--; returned-- }
                !item.isPlayable -> returned--
                !track.isPlayable -> known--
                else -> return emptyList()
            }
        }
        return seed.tracks.take((known + 1).coerceAtLeast(0)).mapIndexed(::localEntry)
    }

    private fun QueueItem.matches(track: Track): Boolean = this.track.id == track.id || counterpart?.track?.id == track.id

    private fun startIndex(seed: QueueSeed.FromList): Int =
        seed.tracks.indexOfFirst { it === seed.start }.takeIf { it >= 0 }
            ?: seed.tracks.indexOfFirst { it.id == seed.start.id }

    private fun localEntry(index: Int, track: Track): QueueItem = QueueItem.local(track, "local.$index.${track.id}")

    /**
     * Fetches more when the listener nears the end of what's loaded: the queue's next page, or once it
     * has none, the 자동 믹스 the service offered after it (which then continues like a radio).
     */
    fun loadMoreQueue() {
        if (continuation == null && (automix == null || repeatMode == RepeatMode.ALL)) return
        if (pageJob?.isActive == true) return
        pageJob = scope.launch {
            val requested = mutableSetOf<CatalogContinuation>()
            try {
                do {
                    val token = continuation
                    val after = automix.takeIf { repeatMode != RepeatMode.ALL }
                    if (token == null && after == null) break
                    // Continuations inherit the original like-read ticket. An automix has its own.
                    val likeRead = token?.likeRead ?: actions.beginLikeRead()
                    val page = if (token != null) {
                        requested += token.token
                        catalog.queuePage(token.token)
                    } else {
                        catalog.queue(checkNotNull(after))
                    }
                    currentCoroutineContext().ensureActive()
                    val original = token?.original == true
                    val next = page.next?.takeUnless { it in requested }
                    continuation = next?.let { QueueContinuation(it, likeRead, original) }
                    if (token == null) automix = null
                    else if (original && page.automix != null) automix = page.automix
                    actions.observeQueueLikes(page.items, likeRead)
                    val known = queue.mapTo(removedIds.toMutableSet()) { it.id }
                    val added = page.items.filter { known.add(it.id) }
                    val boundary = repeatScopeSize
                    if (original && boundary != null) {
                        unshuffled = unshuffled.toMutableList().apply { addAll(boundary, added) }
                        queue = queue.toMutableList().apply { addAll(boundary, if (isShuffling) added.shuffled() else added) }
                        if (selectedIndex >= boundary) selectedIndex += added.size
                        repeatScopeSize = boundary + added.size
                    } else {
                        unshuffled = unshuffled + added
                        queue = queue + if (isShuffling) added.shuffled() else added
                    }
                    finishPendingAdvance()
                    syncEngine(restart = false)
                } while (needsPrefetch() && (continuation?.original == true ||
                    (continuation == null && automix != null && repeatMode != RepeatMode.ALL)))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                currentCoroutineContext().ensureActive()
                // Keep what's loaded; the next approach to the end tries again.
            }
            stopWaitingForAdvance()
        }
    }

    private fun finishPendingAdvance() {
        if (pendingAdvance == null) return
        nextPlayable()?.let(::select)
    }

    private fun stopWaitingForAdvance() {
        val pending = pendingAdvance
        pendingAdvance = null
        if (pending == PendingAdvance.AT_END) isPlaying = false
    }

    private fun needsPrefetch(): Boolean = (selectedIndex + 1 until playbackLimit)
        .asSequence().filter(::isPlayable).take(PREFETCH_WHEN_UPCOMING_BELOW).count() < PREFETCH_WHEN_UPCOMING_BELOW

    private fun prefetch() {
        if (needsPrefetch()) loadMoreQueue()
    }

    /**
     * Replaces the queue. Another track starts from the beginning; the same track keeps its position,
     * and restarts there only if it now plays differently (the service says the tapped song is a video).
     */
    private fun setQueue(items: List<QueueItem>, index: Int) {
        val before = currentItem?.let(::media)
        repeatScopeSize = repeatScopeSize?.let { items.size }
        unshuffled = items
        val prefixSize = (index + 1).coerceAtMost(items.size)
        queue = when {
            !isShuffling -> items
            shuffleFromStart && items.isNotEmpty() -> listOf(items[index]) +
                (items.take(index) + items.drop(index + 1)).shuffled()
            else -> items.take(prefixSize) + items.drop(prefixSize).shuffled()
        }
        selectedIndex = if (isShuffling && shuffleFromStart) 0 else index
        val after = currentItem?.let(::media)
        val otherTrack = before?.track?.id != after?.track?.id
        if (otherTrack) {
            sleepTimer.cancelTrackEnd()
            position = 0.0
            retried = null
        }
        syncEngine(restart = otherTrack || before?.video != after?.video)
    }

    /**
     * Tells the engine what plays now and what follows. [restart]: the current entry's media changed,
     * so it starts at [position]; otherwise only the prepared next entry is updated.
     */
    private fun syncEngine(restart: Boolean) {
        val engine = engine ?: return
        val current = currentItem?.let(::media) ?: return engine.stop()
        engine.setRepeat(repeatMode == RepeatMode.ONE)
        if (engineIdle && !restart) return
        val next = nextPlayable()?.let { media(queue[it]) }
        if (restart) {
            engineIdle = false
            engine.load(current, next, position, playingState)
        } else {
            engine.setNext(next)
        }
    }

    /**
     * An entry as the engine plays it: the side the listener chose, with its picture when that side is
     * a video and either 동영상 was chosen or the entry has no song to choose (an upload, a clip).
     */
    private fun media(item: QueueItem): PlaybackEngine.Media {
        val variant = item.variant(prefersVideo)
        val videoOnly = listOfNotNull(item.primary, item.counterpart).all { it.kind.isVideo }
        return PlaybackEngine.Media(variant.track, video = variant.kind.isVideo && (prefersVideo || videoOnly))
    }

    // Video picture

    /** How many video surfaces are on screen now (the full player and the side pane can both be). */
    private var pictureViewers = 0

    /** A video surface appeared or went away (the app went to the background, the player closed). */
    fun videoShown(shown: Boolean) {
        pictureViewers = (pictureViewers + if (shown) 1 else -1).coerceAtLeast(0)
        engine?.setVideoShown(pictureViewers > 0)
    }

    /** Fixes the picture height for this and later videos; null follows the connection. */
    fun setVideoQuality(height: Int?) {
        chosenVideoHeight = height
        engine?.setVideoQuality(height)
    }

    // Surviving the app being closed (QueueStore)

    // Recompute on queue/confirmed-like changes, not on each playback position tick.
    private val savedItems by derivedStateOf {
        fun confirmed(variant: QueueVariant) = variant.copy(isLiked = actions.confirmedLiked(variant.track.id))
        queue.map { it.copy(primary = confirmed(it.primary), counterpart = it.counterpart?.let(::confirmed)) }
    }

    /** What to save, or null when there's nothing to bring back. */
    fun saved(position: Double = this.position): SavedQueue? =
        if (currentTrack == null) null else SavedQueue(
            savedItems, selectedIndex, position, prefersVideo, queueSource,
            repeatMode, isShuffling, unshuffled.map { it.id }, repeatScopeSize,
            continuation?.takeIf { it.original }?.token,
            removedIds.toSet(),
        )

    /** Shows a saved queue again, paused where it was. Its audio loads when it's played. */
    fun restore(saved: SavedQueue) {
        sleepTimer.cancel()
        loadJob?.cancel(); pageJob?.cancel()
        automix = null; lastSeed = null
        clearQueueEdits()
        removedIds.addAll(saved.removedIds)
        pendingAdvance = null
        shuffleFromStart = false
        failedEntries.clear()
        queueStatus = QueueStatus.IDLE
        val likeRead = actions.beginLikeRead()
        actions.observeQueueLikes(saved.items, likeRead)
        queue = saved.items
        val byId = saved.items.associateBy { it.id }
        unshuffled = saved.originalOrder.mapNotNull { byId[it] }
        repeatScopeSize = saved.repeatScopeSize
        repeatMode = supportedRepeatMode(saved.repeatMode)
        isShuffling = saved.isShuffling
        continuation = saved.originalContinuation?.let { QueueContinuation(it, likeRead, original = true) }
        selectedIndex = saved.index
        prefersVideo = saved.prefersVideo
        queueSource = saved.source
        position = saved.position
        playingState = false
        engineIdle = engine != null
    }

    /** Gives the engine the restored queue's audio now, still paused (the system is about to resume it). */
    fun prepareToResume() {
        if (engineIdle) {
            syncEngine(restart = true)
            prefetch()
        }
    }

    /**
     * Switches between the song and its video. The position follows the service's segment map
     * (the video often has an intro the song doesn't); outside it, the position is kept as far as it fits.
     */
    fun showVideo(video: Boolean) {
        val item = currentItem
        val from = currentVariant
        prefersVideo = video
        val to = currentVariant
        if (item == null || from == null || to == null || from == to) return
        position = boundedPosition(item.mapPosition(from, to, position) ?: position)
        syncEngine(restart = true)
    }

    // Transport (local state only)

    internal fun startSleepTimer(minutes: Int, fade: Boolean): Boolean =
        currentTrack != null && sleepTimer.start(minutes,fade)

    internal fun sleepAfterTrack(): Boolean {
        if(currentTrack == null) return false
        sleepTimer.startAtTrackEnd()
        return true
    }

    fun togglePlayPause() {
        if (currentTrack == null) return
        pendingAdvance = null
        // Playing again after the queue ran out starts the last song over.
        if (!isPlaying && duration > 0 && position >= duration) seek(0.0)
        isPlaying = !isPlaying
    }

    // Manual navigation preserves play/pause; unplayable entries are skipped.
    fun next() {
        val next = nextPlayable()
        if (next != null) select(next)
        else if (canFetchNext()) {
            if (pendingAdvance == null) pendingAdvance = PendingAdvance.MANUAL
            loadMoreQueue()
        }
    }

    /** Restarts the current song, or steps back when already near its start. */
    fun previous() {
        if (currentTrack == null) return
        val target = (minOf(selectedIndex, playbackLimit) - 1 downTo 0).firstOrNull(::isPlayable)
        if (target == null || position > RESTART_AFTER_SECONDS) seek(0.0) else select(target)
    }

    fun selectUpcoming(item: QueueItem) {
        val index = queue.indexOfFirst { it.id == item.id }
        if (index <= selectedIndex || index >= playbackLimit || !item.isPlayable) return
        select(index)
        isPlaying = true
    }

    /**
     * A failed track: one the service won't play is skipped; anything else (network, server) gets
     * one more try from where it stopped. Only when that doesn't help does playback stop and say why.
     * A signed-out session or an outdated solver stops at once: trying again or skipping can't help.
     */
    private fun recover(error: Throwable) {
        val track = currentTrack ?: return
        val trackCantPlay = error is PlaybackException.Unplayable || error is PlaybackException.NoAudioFormat ||
            error is PlaybackException.NoVideoFormat
        if (trackCantPlay) currentItem?.let { failedEntries[it.id] = Unit }
        val next = nextPlayable()
        val worthRetrying = !trackCantPlay && error !is PlaybackException.SignedOut && error !is PlaybackException.SolverOutdated
        when {
            trackCantPlay && next != null -> {
                events?.record(PlaybackEvents.Kind.PLAYER, "${track.id} can't play here, skipping")
                select(next)
            }
            worthRetrying && retried != track.id -> {
                retried = track.id
                events?.record(PlaybackEvents.Kind.PLAYER, "${track.id} retrying at ${position.toInt()} s")
                syncEngine(restart = true)
            }
            else -> {
                sleepTimer.cancelTrackEnd()
                failure = error
                isPlaying = false
            }
        }
    }

    /** Plays queue entry [index] from [seconds], back or ahead: the timeline player's tap and drag. */
    fun jump(index: Int, seconds: Double = 0.0) {
        if (index >= playbackLimit || queue.getOrNull(index)?.isPlayable != true) return
        if (index == selectedIndex) seek(seconds) else select(index, from = seconds.coerceAtLeast(0.0))
        isPlaying = true
    }

    private fun select(index: Int, from: Double = 0.0) {
        if(index != selectedIndex) sleepTimer.cancelTrackEnd()
        pendingAdvance = null
        duplicateAttempt = null
        selectedIndex = index
        position = from
        retried = null
        syncEngine(restart = true)
        prefetch()
    }

    private fun boundedPosition(seconds: Double): Double =
        if (duration > 0) seconds.coerceIn(0.0, duration) else seconds.coerceAtLeast(0.0)

    fun seek(to: Double) {
        if (currentTrack == null || !to.isFinite()) return
        pendingAdvance = null
        position = boundedPosition(to)
        engine?.seek(position)
    }

    /** MOCK: a second of playback; at the end, repeat or move on as the player would. */
    private fun runClock() {
        if (!playingState || !mockClock || engine != null) { clock?.cancel(); clock = null; return }
        if (clock?.isActive == true) return
        clock = scope.launch {
            while (true) {
                delay(1_000)
                val length = duration
                if (length <= 0) continue
                if (position + 1 < length) { position += 1; continue }
                if(sleepTimer.finishTrack()) {
                    position = length
                    return@launch
                }
                val next = nextPlayable()
                when {
                    repeatMode == RepeatMode.ONE -> position = 0.0
                    next != null -> select(next)
                    pendingAdvance == null -> reachedEnd()
                }
            }
        }
    }

    fun toggleShuffle() {
        val current = currentItem ?: return
        isShuffling = !isShuffling
        duplicateAttempt = null
        lastRemoval = null
        shuffleFromStart = false
        queue = if (isShuffling) {
            val head = queue.take(selectedIndex + 1)
            val scopeEnd = repeatScopeSize ?: queue.size
            val original = queue.subList(head.size.coerceAtMost(scopeEnd), scopeEnd).shuffled()
            val recommendations = queue.drop(maxOf(head.size, scopeEnd))
            head + original + recommendations.filter { it.manuallyAdded }.shuffled() +
                recommendations.filterNot { it.manuallyAdded }.shuffled()
        } else unshuffled
        selectedIndex = queue.indexOfFirst { it.id == current.id }
        syncEngine(restart = false)
        prefetch()
    }

    fun toggleRepeat() {
        duplicateAttempt = null
        repeatMode = when (repeatMode) {
            RepeatMode.OFF -> if (repeatScopeSize == null) RepeatMode.ONE else RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        val restart = repeatMode == RepeatMode.ONE && pendingAdvance == PendingAdvance.AT_END
        if (restart) {
            pendingAdvance = null
            position = 0.0
        }
        syncEngine(restart = restart)
        prefetch()
    }

    private fun supportedRepeatMode(mode: RepeatMode): RepeatMode =
        if (mode == RepeatMode.ALL && repeatScopeSize == null) RepeatMode.OFF else mode

    /** A sign-in or sign-out: the queue belongs to the previous session. */
    fun reset() {
        sleepTimer.cancel()
        loadJob?.cancel(); pageJob?.cancel()
        queue = emptyList(); unshuffled = emptyList()
        clearQueueEdits()
        repeatScopeSize = null
        repeatMode = RepeatMode.OFF
        isShuffling = false
        pendingAdvance = null
        failedEntries.clear()
        selectedIndex = 0; position = 0.0; isPlaying = false
        continuation = null; automix = null; lastSeed = null; queueSource = null
        queueStatus = QueueStatus.IDLE
        actions.resetLikes()
        audioDurations.clear()
        failure = null
        engineIdle = false
        engine?.stop()
    }

    private fun reachedEnd() {
        position = duration
        if(sleepTimer.finishTrack()) return
        if (repeatMode != RepeatMode.ONE && isPlaying && canFetchNext()) {
            pendingAdvance = PendingAdvance.AT_END
            loadMoreQueue()
        } else {
            isPlaying = false
        }
    }

    private val playbackLimit: Int
        get() = if (repeatMode == RepeatMode.ALL) repeatScopeSize ?: queue.size else queue.size

    private fun canFetchNext(): Boolean =
        queueStatus == QueueStatus.LOADING ||
            if (repeatMode == RepeatMode.ALL) continuation?.original == true else continuation != null || automix != null

    private fun isPlayable(index: Int): Boolean = queue[index].let { it.isPlayable && it.id !in failedEntries }

    /** The prepared and manual next entry use the same order. Native repeat-one only intercepts natural endings. */
    private fun nextPlayable(): Int? {
        val limit = playbackLimit
        return (selectedIndex + 1 until limit).firstOrNull(::isPlayable)
            ?: if (repeatMode == RepeatMode.ALL && continuation?.original != true && queueStatus != QueueStatus.LOADING) {
                (0 until limit).firstOrNull(::isPlayable)
            } else null
    }

    companion object {
        /** Previous restarts the song once this far in, as players do, instead of stepping back. */
        const val RESTART_AFTER_SECONDS = 3.0

        /** The next queue page is fetched when fewer entries than this are left after the current one. */
        const val PREFETCH_WHEN_UPCOMING_BELOW = 5
    }
}
