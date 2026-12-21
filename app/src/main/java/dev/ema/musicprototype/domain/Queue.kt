package dev.ema.musicprototype.domain

/** What a playback queue is built from. Local tracks are the fallback order. */
sealed interface QueueSeed {
    /** A song's radio/mix (`RDAMVM<videoId>` on the service). */
    data class Radio(val track: Track) : QueueSeed
    /** A release or playlist started at [start]. */
    data class FromList(val playlistId: String?, val tracks: List<Track>, val start: Track) : QueueSeed
    /** An artist's 믹스 (`RDEM…`) or 셔플 (`RDAO…`) queue; [songs] is the fallback. */
    data class ArtistMix(val playlistId: String?, val songs: List<Track>) : QueueSeed
    /** What the service plays after an album or playlist ends (its 자동 믹스), as the queue's last page offered it. */
    data class Automix(val playlistId: String, val params: String?) : QueueSeed
}

/** Where a queue came from, as the queue's header names it ("출처: … 믹스"). */
sealed interface QueueSource {
    /** A song's mix, started from a Home or search song. */
    data class Mix(val title: String) : QueueSource
    /** A song's or an artist's radio. */
    data class Radio(val name: String) : QueueSource
    /** A release or playlist page; old saved queues may have only its title. */
    data class Page(val title: String, val destination: Route? = null) : QueueSource
    data object LibrarySongs : QueueSource
    data class ArtistSongs(val artist: String, val artistId: String? = null) : QueueSource
}

/** The service's kind for a queue entry's media; Song ↔ Video pairs a song with its video. */
enum class MediaKind {
    SONG, OFFICIAL_VIDEO, USER_VIDEO, OTHER;

    /** Which side of the 노래/동영상 switch this media is on. */
    val isVideo: Boolean get() = this != SONG
}

data class QueueVariant(val track: Track, val kind: MediaKind, val isLiked: Boolean? = null)

/** How positions line up between an entry's primary and counterpart media (seconds). */
data class SegmentMap(val segments: List<Segment>) {
    data class Segment(val primaryStart: Double, val counterpartStart: Double, val duration: Double)

    fun counterpartPosition(primary: Double): Double? =
        segments.firstOrNull { primary >= it.primaryStart && primary < it.primaryStart + it.duration }
            ?.let { it.counterpartStart + (primary - it.primaryStart) }

    fun primaryPosition(counterpart: Double): Double? =
        segments.firstOrNull { counterpart >= it.counterpartStart && counterpart < it.counterpartStart + it.duration }
            ?.let { it.primaryStart + (counterpart - it.counterpartStart) }
}

/** One queue entry: the media the service put there, and optionally its song/video counterpart. */
data class QueueItem(
    /** Unique per entry (the service's `playlistSetVideoId`); the same video can appear twice. */
    val id: String,
    val primary: QueueVariant,
    val counterpart: QueueVariant? = null,
    val segmentMap: SegmentMap? = null,
    /** The service's reason when the entry can't play here. */
    val unplayableReason: String? = null,
    /** User-inserted local entry, not an automatic recommendation. */
    val manuallyAdded: Boolean = false,
) {
    val isPlayable: Boolean get() = unplayableReason == null
    val track: Track get() = primary.track

    /** The media to show for the listener's 노래/동영상 choice; the primary when the entry has no such side. */
    fun variant(video: Boolean): QueueVariant =
        listOfNotNull(primary, counterpart).firstOrNull { it.kind.isVideo == video } ?: primary

    /**
     * Where [position] in [from] lands in [to] (seconds), by the service's segment map.
     * Null outside the mapped span (an intro only the video has), or when they aren't this entry's pair.
     */
    fun mapPosition(from: QueueVariant, to: QueueVariant, position: Double): Double? {
        if (from == to) return position
        val map = segmentMap ?: return null
        return when {
            from == primary && to == counterpart -> map.counterpartPosition(position)
            from == counterpart && to == primary -> map.primaryPosition(position)
            else -> null
        }
    }

    companion object {
        /** A local entry for a track (fixtures, and the seed while the service queue loads). */
        fun local(track: Track, id: String = "local.${track.id}") = QueueItem(
            id = id, primary = QueueVariant(track, MediaKind.SONG),
            unplayableReason = if (track.isPlayable) null else "",
        )
    }
}

data class QueuePage(
    val items: List<QueueItem>,
    /** The entry the service marked as current (`selected`), if any. */
    val selectedIndex: Int? = null,
    val next: CatalogContinuation? = null,
    /** Radio/mix queues keep producing pages. */
    val isInfinite: Boolean = false,
    /** What follows once this queue runs out (an album's 자동 믹스), if the service offers it. */
    val automix: QueueSeed.Automix? = null,
)
