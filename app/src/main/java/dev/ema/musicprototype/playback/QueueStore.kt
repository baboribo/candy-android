package dev.ema.musicprototype.playback

import dev.ema.musicprototype.data.innertube.Json
import dev.ema.musicprototype.data.innertube.PlaylistIds
import dev.ema.musicprototype.domain.Artwork
import dev.ema.musicprototype.domain.ArtworkTheme
import dev.ema.musicprototype.domain.CatalogContinuation
import dev.ema.musicprototype.domain.MediaKind
import dev.ema.musicprototype.domain.QueueItem
import dev.ema.musicprototype.domain.QueueSource
import dev.ema.musicprototype.domain.QueueVariant
import dev.ema.musicprototype.domain.Route
import dev.ema.musicprototype.domain.SegmentMap
import dev.ema.musicprototype.domain.Track
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** The paused playback state restored when the app restarts. */
data class SavedQueue(
    val items: List<QueueItem>,
    val index: Int,
    val position: Double,
    val prefersVideo: Boolean,
    val source: QueueSource?,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val isShuffling: Boolean = false,
    /** Entry IDs in their unshuffled order, including any recommendations already loaded. */
    val originalOrder: List<String> = items.map { it.id },
    /** The size of the original-list prefix in [originalOrder], or null when repeat-all is unavailable. */
    val repeatScopeSize: Int? = when (source) {
        null, is QueueSource.Mix, is QueueSource.Radio -> null
        is QueueSource.Page -> {
            val playlistId = (source.destination as? Route.PlaylistPage)?.id.orEmpty()
            items.size.takeUnless {
                playlistId.startsWith(PlaylistIds.MIX_PAGE_PREFIX) &&
                    !playlistId.startsWith(PlaylistIds.EDITORIAL_PAGE_PREFIX)
            }
        }
        else -> items.size
    },
    val originalContinuation: CatalogContinuation? = null,
    /** Suppress service rows explicitly removed from this playback queue. */
    val removedIds: Set<String> = emptySet(),
)

/**
 * Keeps the queue in a file so it survives process death. An unfinished finite list can resume
 * its original pagination via its saved continuation.
 */
class QueueStore(private val file: File) {

    fun save(saved: SavedQueue) {
        val temporary = File(file.parentFile, "${file.name}.part")
        try {
            temporary.writeText(encode(saved))
            Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            if (temporary.isFile) temporary.delete()
        }
    }

    /** The saved queue, or null when the file is missing, unreadable, or has an unknown version. */
    fun load(): SavedQueue? = runCatching { decode(Json.parse(file.readText())) }.getOrNull()

    fun clear() {
        Files.deleteIfExists(file.toPath())
    }

    companion object {
        private const val VERSION = 2.0
        private const val LEGACY_VERSION = 1.0

        fun encode(saved: SavedQueue): String = Json.obj(
            "version" to Json.Num(VERSION),
            "items" to Json.Arr(saved.items.map(::item)),
            "index" to Json.Num(saved.index.toDouble()),
            "position" to Json.Num(saved.position),
            "prefersVideo" to Json.of(saved.prefersVideo),
            "source" to (saved.source?.let(::source) ?: Json.Null),
            "repeatMode" to Json.of(saved.repeatMode.name),
            "isShuffling" to Json.of(saved.isShuffling),
            "originalOrder" to Json.Arr(saved.originalOrder.map(Json::of)),
            "repeatScopeSize" to (saved.repeatScopeSize?.let { Json.Num(it.toDouble()) } ?: Json.Null),
            "originalContinuation" to (saved.originalContinuation?.token?.let(Json::of) ?: Json.Null),
            "removedIds" to Json.Arr(saved.removedIds.sorted().map(Json::of)),
        ).encode()

        fun decode(json: Json): SavedQueue? {
            val version = json["version"]?.number
            if (version != VERSION && version != LEGACY_VERSION) return null
            val items = json["items"]?.array.orEmpty().map { item(it) ?: return null }
            val index = json["index"]?.number?.toInt() ?: return null
            if (index !in items.indices) return null
            val saved = SavedQueue(
                items, index, json["position"]?.number ?: 0.0,
                json["prefersVideo"]?.bool == true, json["source"]?.let(::source),
            )
            if (version == LEGACY_VERSION) return saved

            val originalOrder = (json["originalOrder"] as? Json.Arr)?.items
                ?.map { it.string ?: return null } ?: return null
            if (originalOrder.groupingBy { it }.eachCount() != saved.originalOrder.groupingBy { it }.eachCount()) return null
            val repeatScopeSize = json["repeatScopeSize"]?.number?.let {
                it.toInt().takeIf { size -> size.toDouble() == it && size in 0..items.size } ?: return null
            }
            if (repeatScopeSize != null &&
                originalOrder.take(repeatScopeSize).groupingBy { it }.eachCount() !=
                saved.originalOrder.take(repeatScopeSize).groupingBy { it }.eachCount()
            ) return null
            return saved.copy(
                repeatMode = RepeatMode.entries.firstOrNull { it.name == json["repeatMode"]?.string } ?: RepeatMode.OFF,
                isShuffling = json["isShuffling"]?.bool == true,
                originalOrder = originalOrder,
                repeatScopeSize = repeatScopeSize,
                originalContinuation = json["originalContinuation"]?.string?.takeIf { it.isNotBlank() }
                    ?.takeIf { repeatScopeSize != null }?.let(::CatalogContinuation),
                removedIds = json["removedIds"]?.array.orEmpty().mapNotNull { it.string }.toSet() - items.map { it.id }.toSet(),
            )
        }

        private fun item(item: QueueItem) = Json.obj(
            "id" to Json.of(item.id),
            "primary" to variant(item.primary),
            "counterpart" to (item.counterpart?.let(::variant) ?: Json.Null),
            "segments" to (item.segmentMap?.segments?.let { segments ->
                Json.Arr(segments.map { Json.arr(Json.Num(it.primaryStart), Json.Num(it.counterpartStart), Json.Num(it.duration)) })
            } ?: Json.Null),
            "unplayable" to (item.unplayableReason?.let(Json::of) ?: Json.Null),
            "manuallyAdded" to Json.of(item.manuallyAdded),
        )

        private fun item(json: Json): QueueItem? = QueueItem(
            id = json["id"]?.string ?: return null,
            primary = json["primary"]?.let(::variant) ?: return null,
            counterpart = json["counterpart"]?.let(::variant),
            segmentMap = json["segments"]?.takeIf { it is Json.Arr }?.array?.map { s ->
                SegmentMap.Segment(s[0]?.number ?: return null, s[1]?.number ?: return null, s[2]?.number ?: return null)
            }?.let(::SegmentMap),
            unplayableReason = json["unplayable"]?.string,
            manuallyAdded = json["manuallyAdded"]?.bool == true,
        )

        private fun variant(variant: QueueVariant) = Json.obj(
            "track" to track(variant.track),
            "kind" to Json.of(variant.kind.name),
            "liked" to (variant.isLiked?.let(Json::of) ?: Json.Null),
        )

        private fun variant(json: Json): QueueVariant? = QueueVariant(
            track = json["track"]?.let(::track) ?: return null,
            kind = MediaKind.entries.firstOrNull { it.name == json["kind"]?.string } ?: return null,
            isLiked = json["liked"]?.bool,
        )

        private fun track(track: Track) = Json.obj(
            "id" to Json.of(track.id),
            "title" to Json.of(track.title),
            "artist" to Json.of(track.artist),
            "artistId" to (track.artistId?.let(Json::of) ?: Json.Null),
            "album" to Json.of(track.album),
            "releaseId" to (track.releaseId?.let(Json::of) ?: Json.Null),
            "artwork" to when (val art = track.artwork) {
                is Artwork.Remote -> Json.obj("url" to Json.of(art.url))
                is Artwork.Theme -> Json.obj("theme" to Json.of(art.theme.name))
            },
            "duration" to (track.duration?.let(Json::Num) ?: Json.Null),
            "explicit" to Json.of(track.isExplicit),
            "playable" to Json.of(track.isPlayable),
        )

        private fun track(json: Json): Track? {
            val artwork = json["artwork"]
            return Track(
                id = json["id"]?.string ?: return null,
                title = json["title"]?.string ?: return null,
                artist = json["artist"]?.string.orEmpty(),
                artistId = json["artistId"]?.string,
                album = json["album"]?.string.orEmpty(),
                releaseId = json["releaseId"]?.string,
                artwork = artwork?.get("url")?.string?.let(Artwork::Remote)
                    ?: ArtworkTheme.entries.firstOrNull { it.name == artwork?.get("theme")?.string }?.let(Artwork::Theme)
                    ?: Artwork.Midnight,
                duration = json["duration"]?.number,
                isExplicit = json["explicit"]?.bool == true,
                isPlayable = json["playable"]?.bool != false,
            )
        }

        private fun source(source: QueueSource): Json = when (source) {
            is QueueSource.Mix -> Json.obj("mix" to Json.of(source.title))
            is QueueSource.Radio -> Json.obj("radio" to Json.of(source.name))
            is QueueSource.Page -> when (val destination = source.destination) {
                is Route.ReleasePage -> Json.obj("page" to Json.of(source.title), "releaseId" to Json.of(destination.id))
                is Route.PlaylistPage -> Json.obj("page" to Json.of(source.title), "playlistId" to Json.of(destination.id))
                else -> Json.obj("page" to Json.of(source.title))
            }
            is QueueSource.ArtistSongs -> Json.obj("artistSongs" to Json.of(source.artist), "artistId" to (source.artistId?.let { Json.of(it) } ?: Json.Null))
            QueueSource.LibrarySongs -> Json.obj("librarySongs" to Json.of(true))
        }

        private fun source(json: Json): QueueSource? {
            json["mix"]?.string?.let { return QueueSource.Mix(it) }
            json["radio"]?.string?.let { return QueueSource.Radio(it) }
            json["page"]?.string?.let { title ->
                val releaseId = json["releaseId"]?.string?.takeIf { it.isNotBlank() }
                val playlistId = json["playlistId"]?.string?.takeIf { it.isNotBlank() }
                val destination = when {
                    releaseId != null && playlistId == null -> Route.ReleasePage(releaseId)
                    playlistId != null && releaseId == null -> Route.PlaylistPage(playlistId)
                    else -> null
                }
                return QueueSource.Page(title, destination)
            }
            json["artistSongs"]?.string?.let { return QueueSource.ArtistSongs(it, json["artistId"]?.string?.takeIf { id -> id.isNotBlank() }) }
            return if (json["librarySongs"] != null) QueueSource.LibrarySongs else null
        }
    }
}
