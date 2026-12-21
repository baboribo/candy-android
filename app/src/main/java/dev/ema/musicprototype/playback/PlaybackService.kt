package dev.ema.musicprototype.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dev.ema.musicprototype.MainActivity
import dev.ema.musicprototype.MusicApp

/**
 * Keeps playing with the app in the background or the screen locked: a media session over the
 * app's player, with Media3's notification and lock screen controls while it plays.
 * The player itself belongs to the app ([ExoPlaybackEngine]); the service only presents it.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val engine = (application as MusicApp).graph.engine ?: return
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, engine.sessionPlayer).setSessionActivity(open).setCallback(resumption).build()
    }

    /**
     * The system's "resume" (the media controls after the app was closed, a headset's play button):
     * the queue saved by [QueueStore], which [dev.ema.musicprototype.app.AppGraph] restored at launch.
     */
    private val resumption = object : MediaSession.Callback {
        override fun onPlaybackResumption(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, isForPlayback: Boolean,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val graph = (application as MusicApp).graph
            val engine = graph.engine
            val track = graph.player.currentTrack
            if (engine == null || track == null) return Futures.immediateFailedFuture(UnsupportedOperationException("nothing to resume"))
            val positionMs = (graph.player.position * 1000).toLong()
            // Only a description is wanted (no network then, e.g. at boot) unless playback starts now.
            if (!isForPlayback) return Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(listOf(engine.mediaItem(PlaybackEngine.Media(track))), 0, positionMs))
            graph.player.prepareToResume()
            return Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(engine.playlist(), 0, positionMs))
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        // The player outlives the service; only the session goes.
        session?.release()
        session = null
        super.onDestroy()
    }
}
