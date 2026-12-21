package dev.ema.musicprototype.data.lyrics

import dev.ema.musicprototype.data.innertube.Json
import dev.ema.musicprototype.data.innertube.YouTubeMusicLyrics
import dev.ema.musicprototype.data.innertube.await
import dev.ema.musicprototype.domain.Lyrics
import dev.ema.musicprototype.domain.LyricsQuery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Pronunciation and translation from our server (Supabase function `lyric-extras`): it has an LLM
 * make them once and keeps the song in the web editor's tables, the lyrics as found here (LRCLIB
 * or YouTube Music) with the AI's readings and translation marked AI, unchecked
 * (docs/lyrics-format.md). The answer is that song as [EditedLyrics] reads it, and is kept where
 * [EditedLyrics] keeps its copies, so the next time the song is found there first.
 * Japanese lyrics (read aloud in Hangul and translated) and English ones (translated) are sent.
 */
class LyricsExtrasServer(http: OkHttpClient, private val url: String, private val key: String, private val dir: File) {
    // A song the server hasn't seen waits for the LLM (12–40 s measured), well past OkHttp's 10 s.
    private val http = http.newBuilder().readTimeout(90, TimeUnit.SECONDS).build()

    /** Whether [make] would ask for [lyrics]: from a source the server knows, and Japanese or English. */
    fun wanted(lyrics: Lyrics, recheckBlocked: Boolean = false): Boolean =
        (!lyrics.aiBlocked || recheckBlocked) && lyrics.source in SOURCES && needsExtras(lyrics)

    /** [lyrics] with extras, or the original with its AI block marked; null on other failures or when not wanted. */
    suspend fun make(lyrics: Lyrics, query: LyricsQuery, recheckBlocked: Boolean = false): Lyrics? = withContext(Dispatchers.IO) {
        if (!wanted(lyrics, recheckBlocked)) return@withContext null
        val source = SOURCES.getValue(lyrics.source)
        val body = Json.obj(
            "video_id" to Json.of(query.videoId), "title" to Json.of(query.title), "artist" to Json.of(query.artist),
            "source" to Json.of(source),
            "lines" to Json.Arr(lyrics.lines.map { line ->
                line.startMs?.let { Json.obj("text" to Json.of(line.text), "start" to Json.Num(it.toDouble())) } ?: Json.obj("text" to Json.of(line.text))
            }),
        ).encode()
        val request = Request.Builder().url("$url/functions/v1/lyric-extras")
            .supabaseApiKey(key)
            .post(body.toRequestBody("application/json".toMediaType())).build()
        val (status, text) = try {
            http.newCall(request).await().use { response -> response.code to response.body?.string() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return@withContext null
        }
        currentCoroutineContext().ensureActive()
        if (text == null || (status != 200 && status != 403)) return@withContext null
        val answer = runCatching { Json.parse(text) }.getOrNull() ?: return@withContext null
        if (status == 403) {
            if (answer["code"]?.string != "ai_blocked") return@withContext null
            val level = answer["level"]?.string
            if (level != "ai_off" && level != "full") return@withContext null
            EditedLyrics.rememberBlock(dir, query.videoId, full = level == "full", context = currentCoroutineContext())
            // Candy's full block does not prevent displaying the original from an external provider.
            return@withContext lyrics.copy(aiBlocked = true)
        }
        val made = runCatching { EditedLyrics.lyrics(answer) }.getOrNull() ?: return@withContext null
        EditedLyrics.saveAnswer(dir, query.videoId, text, made, currentCoroutineContext())
        made
    }

    companion object {
        /** The sources whose lyrics are sent, by the name the server knows them. */
        private val SOURCES = mapOf(Lrclib.SOURCE to "lrclib", YouTubeMusicLyrics.SOURCE to "youtube_music")
        private val Kana = Regex("[\\u3040-\\u30FF]")
        private val Latin = Regex("[A-Za-z]")

        /**
         * Japanese lyrics (any kana), or English ones (most letters Latin: a Korean song with an
         * English hook stays Korean). Korean and Chinese lyrics are left as they are.
         */
        fun needsExtras(lyrics: Lyrics): Boolean {
            val text = lyrics.lines.joinToString("") { it.text }
            if (Kana.containsMatchIn(text)) return true
            val letters = text.count(Char::isLetter)
            return letters > 0 && Latin.findAll(text).count() * 2 > letters
        }
    }
}
