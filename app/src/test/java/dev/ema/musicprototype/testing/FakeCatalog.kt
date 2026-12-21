package dev.ema.musicprototype.testing

import androidx.compose.runtime.snapshots.Snapshot
import dev.ema.musicprototype.domain.Artwork
import dev.ema.musicprototype.domain.CatalogException
import dev.ema.musicprototype.domain.CatalogScope
import dev.ema.musicprototype.domain.LibraryEdit
import dev.ema.musicprototype.domain.MockMusicCatalog
import dev.ema.musicprototype.domain.MusicCatalog
import dev.ema.musicprototype.domain.QueueItem
import dev.ema.musicprototype.domain.CatalogContinuation
import dev.ema.musicprototype.domain.QueuePage
import dev.ema.musicprototype.domain.QueueSeed
import dev.ema.musicprototype.domain.SearchFilter
import dev.ema.musicprototype.domain.SearchResults
import dev.ema.musicprototype.domain.SearchScope
import dev.ema.musicprototype.domain.Track

/** The fixture catalog, with the calls tests need to steer or count. */
class FakeCatalog(private val base: MusicCatalog = MockMusicCatalog()) : MusicCatalog by base {
    /** Writes: the scopes returned, or the error thrown. */
    var applyResult: () -> Set<CatalogScope> = { setOf(CatalogScope.Library) }
    val applied = mutableListOf<LibraryEdit>()

    override suspend fun apply(edit: LibraryEdit): Set<CatalogScope> {
        applied += edit
        return applyResult()
    }

    /** Queues: replaced per test; the fixtures' own queue by default. */
    var queueResult: suspend (QueueSeed) -> QueuePage = { base.queue(it) }

    val queueSeeds = mutableListOf<QueueSeed>()

    override suspend fun queue(seed: QueueSeed): QueuePage {
        queueSeeds += seed
        return queueResult(seed)
    }

    var resolveResult: suspend (Track) -> QueueItem? = { base.resolveQueueItem(it) }
    override suspend fun resolveQueueItem(track: Track) = resolveResult(track)

    var queuePageResult: suspend (CatalogContinuation) -> QueuePage = { base.queuePage(it) }
    override suspend fun queuePage(continuation: CatalogContinuation) = queuePageResult(continuation)

    val searches = mutableListOf<String>()

    override suspend fun search(query: String, filter: SearchFilter, scope: SearchScope): SearchResults {
        searches += query
        return base.search(query, filter, scope)
    }
}

fun track(id: String, duration: Double? = 200.0, playable: Boolean = true) =
    Track(id, "Title $id", "Artist", null, "", null, Artwork.Midnight, duration, isPlayable = playable)

val failure = CatalogException.Offline()

/** What the Compose runtime does each frame: tells snapshotFlow and derived state about writes. */
fun applySnapshot() = Snapshot.sendApplyNotifications()
