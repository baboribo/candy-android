package dev.ema.musicprototype.app

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import dev.ema.musicprototype.ui.components.AmbientOption
import dev.ema.musicprototype.ui.components.AmbientTuning

/**
 * The listener's switches, kept on the device.
 * Developer flags (개발 플래그): switches for working on the app itself.
 */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private fun flag(key: String, default: Boolean) = Flag(prefs, key, default)
    private inline fun <reified T : Enum<T>> choice(key: String, default: T) = Choice(prefs, key, default, enumValues<T>())

    /** One saved choice among an enum's values. */
    class Choice<T : Enum<T>>(private val prefs: SharedPreferences, private val key: String, default: T, values: Array<T>) {
        private var state by mutableStateOf(values.firstOrNull { it.name == prefs.getString(key, null) } ?: default)
        var value: T
            get() = state
            set(v) {
                state = v
                prefs.edit { putString(key, v.name) }
            }
    }

    /** One saved switch; reading it in a composable recomposes when it changes. */
    class Flag(private val prefs: SharedPreferences, private val key: String, default: Boolean) {
        private var state by mutableStateOf(prefs.getBoolean(key, default))
        var value: Boolean
            get() = state
            set(v) {
                state = v
                prefs.edit { putBoolean(key, v) }
            }
    }

    /** The last player side panel: none, lyrics, or queue. Key matches the design's mpa.playerSide. */
    val playerSide = choice("mpa.playerSide", PlayerSide.NONE)

    /** The full player's right-hand time: total by default, or remaining when tapped. */
    val showRemainingTime = flag("display.showRemainingTime", false)

    /** The settings category last opened. Wide settings reopens it; compact still starts at the list. */
    val settingsCategory = choice("settings.category", SettingsCategory.PLAYBACK)

    /** 음질: 256 kbps, or 128 kbps to use less data. Applies from the next song. */
    val audioQuality = choice("playback.audioQuality", AudioQuality.HIGH)

    /** Optional fade for new time-based sleep timers. Active timers are never persisted. */
    val sleepTimerFadeOut = flag("playback.sleepTimerFadeOut", false)

    // Lyrics (가사)

    /** Plain lyrics from YouTube Music's own 가사 tab. */
    val youTubeMusicLyrics = flag("lyrics.youTubeMusic", true)

    /** Timed lyrics from LRCLIB. */
    val lrclibLyrics = flag("lyrics.lrclib", true)

    /** Pronunciation and Korean translation under the lyrics, made by an LLM on our server. */
    val lyricsExtras = flag("lyrics.extras", true)

    /** Shown in the lyrics, each turned on and off there: each word's reading, and each line's translation. */
    val showReadings = flag("lyrics.showReadings", true)
    val showTranslation = flag("lyrics.showTranslation", true)

    /**
     * Ambient lighting behind the full player. Preserve the existing stored preference and default.
     */
    val artColor = flag("display.artColor", true)

    var ambientTuning by mutableStateOf(AmbientConfigJson.decode(prefs.getString("display.ambient.v1", null)))
        private set

    fun setAmbient(option: AmbientOption, value: Float) {
        val next=ambientTuning.with(option,value)
        if(next==ambientTuning) return
        ambientTuning=next
        persistAmbient()
    }

    fun resetAmbient() {
        ambientTuning=AmbientTuning()
        artColor.value=true
        persistAmbient()
    }

    fun exportAmbientJson(): String = AmbientConfigJson.encode(ambientTuning,artColor.value)

    private fun persistAmbient() {
        prefs.edit { putString("display.ambient.v1",exportAmbientJson()) }
    }

    // Developer flags

    /** MOCK: playback position advances on its own while playing (there is no audio yet). */
    val mockPlaybackClock = flag("dev.mockPlaybackClock", true)

    /** Run on local sample data instead of the signed-in account; read when the app starts. */
    val sampleData = flag("dev.sampleData", false)

    /** Write playback events to a log file; stays on across launches until turned off. */
    val recordPlaybackLog = flag("dev.recordPlaybackLog", false)

    /** A panel over the app with what plays: stream, buffer, next track, how long finding it took. */
    val playbackOverlay = flag("dev.playbackOverlay", false)

    /** The last minute of playback events drawn on a time axis, over the app. */
    val playbackTimeline = flag("dev.playbackTimeline", false)
}

/** The listener's audio quality. */
enum class AudioQuality { HIGH, NORMAL }

/** Wide player's optional side panel. First launch is [NONE]. */
enum class PlayerSide { NONE, LYRICS, QUEUE }

/** Settings categories, in the order the list shows them. */
enum class SettingsCategory { PLAYBACK, LYRICS, DISPLAY, AMBIENT, STORAGE, ABOUT, DEV }
