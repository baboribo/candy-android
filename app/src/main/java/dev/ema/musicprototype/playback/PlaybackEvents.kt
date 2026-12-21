package dev.ema.musicprototype.playback

import android.os.SystemClock
import java.io.File
import java.io.Writer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * What playback did, for developers. A short history stays in memory (the timeline overlay draws
 * it); while recording is on, the same events are also written to a file that can be shared or
 * pulled with adb. Like a dashcam: always watching, keeping the tape only when asked.
 *
 * Events name tracks by id and say what happened; they never hold URLs, signatures or cookies.
 * Safe to call from any thread.
 */
class PlaybackEvents(
    private val logDir: File,
    /** Monotonic milliseconds for the timeline (survives clock changes). */
    private val now: () -> Long = SystemClock::elapsedRealtime,
    private val wallClock: () -> Long = System::currentTimeMillis,
) {
    enum class Kind {
        /** Finding a track's stream (`/player`, solver, probe). */
        RESOLVE,
        /** One byte range of audio downloaded. */
        CHUNK,
        /** The player's own changes: play, pause, seek, next track, buffering. */
        PLAYER,
        ERROR,
    }

    /** [at] is when it ended (monotonic ms); [durationMillis] how long it took, for spans. */
    class Event(val at: Long, val kind: Kind, val text: String, val durationMillis: Long = 0)

    private val history = ArrayDeque<Event>()
    private var writer: Writer? = null

    /** The file being written, or null when not recording. */
    @Volatile var recordingFile: File? = null
        private set

    fun record(kind: Kind, text: String, durationMillis: Long = 0) {
        val event = Event(now(), kind, text, durationMillis)
        synchronized(this) {
            history.addLast(event)
            if (history.size > HISTORY_SIZE) history.removeFirst()
            writer?.run {
                write(line(event))
                flush()
            }
        }
    }

    /** Events that ended in the last [windowMillis], oldest first. */
    fun recent(windowMillis: Long): List<Event> {
        val from = now() - windowMillis
        return synchronized(this) { history.filter { it.at >= from } }
    }

    /** The current monotonic time, on the same clock as [Event.at]. */
    fun clock(): Long = now()

    /** Starts a new log file (stopping any current one). Only the newest [KEPT_FILES] are kept. */
    fun startRecording(): File = synchronized(this) {
        stopRecording()
        logDir.mkdirs()
        logFiles().sortedByDescending { it.name }.drop(KEPT_FILES - 1).forEach { it.delete() }
        val file = File(logDir, "playback-${FILE_STAMP.format(Date(wallClock()))}.txt")
        writer = file.bufferedWriter()
        recordingFile = file
        file
    }

    fun stopRecording() = synchronized(this) {
        writer?.close()
        writer = null
        recordingFile = null
    }

    /** The newest log file, recording or not. */
    fun latestFile(): File? = logFiles().maxByOrNull { it.name }

    private fun logFiles(): List<File> = logDir.listFiles { f -> f.name.startsWith("playback-") }.orEmpty().toList()

    private fun line(event: Event): String {
        val took = if (event.durationMillis > 0) " (${event.durationMillis} ms)" else ""
        return "${LINE_STAMP.format(Date(wallClock()))} ${event.kind} ${event.text}$took\n"
    }

    companion object {
        /** About the last few minutes of a busy session. */
        const val HISTORY_SIZE = 2000
        /** Recording restarts with each launch, so old files are pruned. */
        const val KEPT_FILES = 10
        private val FILE_STAMP = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT)
        private val LINE_STAMP = SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT)
    }
}
