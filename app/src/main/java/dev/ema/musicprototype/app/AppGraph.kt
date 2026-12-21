package dev.ema.musicprototype.app

import android.content.Context
import android.util.Log
import dev.ema.musicprototype.playback.SavedQueue
import kotlinx.coroutines.CancellationException
import androidx.compose.runtime.snapshotFlow
import dev.ema.musicprototype.BuildConfig
import dev.ema.musicprototype.data.auth.SessionCredentialStore
import dev.ema.musicprototype.data.auth.WebSession
import dev.ema.musicprototype.data.innertube.InnerTubeClient
import dev.ema.musicprototype.data.innertube.LiveMusicCatalog
import dev.ema.musicprototype.data.innertube.YouTubeMusicLyrics
import dev.ema.musicprototype.data.innertube.await
import dev.ema.musicprototype.data.lyrics.Lrclib
import dev.ema.musicprototype.data.lyrics.EditedLyrics
import dev.ema.musicprototype.data.lyrics.LyricsExtrasServer
import dev.ema.musicprototype.data.lyrics.LyricsFinder
import dev.ema.musicprototype.data.playback.PlaybackResolver
import dev.ema.musicprototype.data.playback.SandboxSolver
import dev.ema.musicprototype.data.playback.WebPlayerScripts
import dev.ema.musicprototype.domain.LyricsQuery
import dev.ema.musicprototype.domain.LyricsSource
import dev.ema.musicprototype.domain.MockMusicCatalog
import dev.ema.musicprototype.domain.MusicCatalog
import dev.ema.musicprototype.playback.ExoPlaybackEngine
import dev.ema.musicprototype.playback.PlaybackEvents
import dev.ema.musicprototype.playback.PlayerModel
import dev.ema.musicprototype.playback.QueueStore
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Which data and session sources the app runs on, decided once per process.
 * Default: the WebView session (in-app sign-in). Fixtures when `USE_MOCK_CATALOG` (debug) is set
 * or the 샘플 데이터 developer flag is on; [useFixtures] overrides both (tests).
 * Audio plays only on the account's data; fixtures keep the mock clock.
 * [fixtureLyrics] supplies lyrics on fixtures (tests); live data ignores it.
 */
class AppGraph(context: Context, useFixtures: Boolean? = null, fixtureLyrics: LyricsFinder? = null) {
    val settings = AppSettings(context.applicationContext)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val web: WebSession?
    val catalog: MusicCatalog
    val account: AccountSession
    val changes = CatalogChanges()
    val actions: LibraryActions
    val player: PlayerModel
    /** Real audio (live data only); [dev.ema.musicprototype.playback.PlaybackService] presents it. */
    val engine: ExoPlaybackEngine?
    /** Lyrics (live data only: they come from the network). */
    val lyrics: LyricsFinder?
    /** Pronunciation and translation of lyrics (live data, and only with the server set in local.properties). */
    val lyricsExtras: LyricsExtrasServer?
    /** Playback's developer log and timeline (adb: Android/data/<app>/files/logs). */
    val events = PlaybackEvents(File(context.getExternalFilesDir(null) ?: context.filesDir, "logs"))

    init {
        if (useFixtures ?: (BuildConfig.USE_MOCK_CATALOG || settings.sampleData.value)) {
            web = null
            catalog = MockMusicCatalog()
            account = AccountSession(null, null, scope, catalog)
            engine = null
            // Production fixtures have no lyrics (they come from the network). Tests pass a finder.
            lyrics = fixtureLyrics
            lyricsExtras = null
        } else {
            val session = WebSession(context.applicationContext)
            val store = SessionCredentialStore(session)
            val http = OkHttpClient()
            val client = InnerTubeClient(store, http)
            web = session
            catalog = LiveMusicCatalog(client)
            account = AccountSession(session, store, scope, catalog)
            val cache = File(context.cacheDir, "playback")
            val resolver = PlaybackResolver(
                client, WebPlayerScripts(http, cache), SandboxSolver(context.applicationContext, http, cache),
                probe = { url -> http.newCall(Request.Builder().url(url).header("Range", "bytes=0-1").build()).await().use { it.code } },
                audioItags = {
                    when (settings.audioQuality.value) {
                        AudioQuality.HIGH -> PlaybackResolver.HIGH_QUALITY_ITAGS
                        AudioQuality.NORMAL -> PlaybackResolver.NORMAL_QUALITY_ITAGS
                    }
                },
            )
            engine = ExoPlaybackEngine(context.applicationContext, resolver, resolver, http, events)
            // 설정 › 가사 can turn LRCLIB and YouTube Music off; an off source finds nothing.
            val lrclib = Lrclib(http)
            val lrclibWhenOn = object : LyricsSource {
                override val name = Lrclib.SOURCE
                override suspend fun find(query: LyricsQuery) = if (settings.lrclibLyrics.value) lrclib.find(query) else null
            }
            val service = YouTubeMusicLyrics(client)
            val serviceWhenOn = object : LyricsSource {
                override val name = YouTubeMusicLyrics.SOURCE
                override suspend fun find(query: LyricsQuery) = if (settings.youTubeMusicLyrics.value) service.find(query) else null
            }
            val server = BuildConfig.LYRICS_SERVER_URL.takeIf { it.isNotEmpty() }
            lyrics = LyricsFinder(
                timed = listOf(lrclibWhenOn), service = serviceWhenOn,
                edited = server?.let { EditedLyrics(http, it, BuildConfig.LYRICS_SERVER_KEY, File(context.filesDir, "edited-lyrics")) },
            )
            lyricsExtras = server?.let { url ->
                LyricsExtrasServer(http, url, BuildConfig.LYRICS_SERVER_KEY, File(context.filesDir, "edited-lyrics"))
            }
        }
        actions = LibraryActions(catalog, changes, scope)
        account.onLikeSessionReset = actions::resetLikes
        player = PlayerModel(catalog, actions, scope, engine, events)
        player.mockClock = settings.mockPlaybackClock.value
        if (settings.recordPlaybackLog.value) events.startRecording()
        if (engine != null) keepQueue(QueueStore(File(context.filesDir, "queue.json")))
        // The session and profile are app data: they load with the app, not with whichever screen comes first.
        scope.launch { account.refresh() }
    }

    /**
     * Restores the paused queue and saves queue changes as they happen. Position-only updates are
     * sampled to avoid writing on every playback tick. Signing out clears the saved queue.
     */
    @OptIn(FlowPreview::class)
    private fun keepQueue(store: QueueStore) {
        store.load()?.let(player::restore)
        scope.launch {
            val queueChanges = snapshotFlow { player.saved(position = 0.0) }.map { Unit }
            val positionChanges = snapshotFlow { player.position }.sample(SAVE_EVERY_MILLIS).map { Unit }
            var persisted: SavedQueue? = null
            var valid = false
            merge(queueChanges, positionChanges).conflate().collect {
                val saved = player.saved()
                if (valid && saved == persisted) return@collect
                try {
                    withContext(Dispatchers.IO) { if (saved == null) store.clear() else store.save(saved) }
                    persisted = saved
                    valid = true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    valid = false
                    Log.w("Queue", "Could not persist playback state: ${e.javaClass.simpleName}")
                }
            }
        }
    }

    /** Developer flag: the last account menu response's key paths (live data only). */
    fun accountMenuShape(): List<String> = (catalog as? LiveMusicCatalog)?.lastAccountMenuShape.orEmpty()

    private companion object {
        /** How often to save the position when only the playhead moved. */
        const val SAVE_EVERY_MILLIS = 5_000L
    }
}
