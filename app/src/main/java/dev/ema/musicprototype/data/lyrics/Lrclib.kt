package dev.ema.musicprototype.data.lyrics

import dev.ema.musicprototype.data.innertube.Json
import dev.ema.musicprototype.data.innertube.await
import dev.ema.musicprototype.domain.Lrc
import dev.ema.musicprototype.domain.Lyrics
import dev.ema.musicprototype.domain.LyricsQuery
import dev.ema.musicprototype.domain.LyricsSource
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.math.abs

/**
 * LRCLIB (lrclib.net), a free, open database of timed lyrics. A search by title and artist
 * returns every version it knows (live takes, edits, mistagged uploads), so the one used is the
 * one as long as the song playing: album names differ too much between services to match on.
 * Without timed lyrics that way, the title alone is searched too (the artist may be named
 * differently, 요아소비 for YOASOBI), taking only the same title by the same artist.
 */
class Lrclib(private val http: OkHttpClient) : LyricsSource {
    override val name = SOURCE

    override suspend fun find(query: LyricsQuery): Lyrics? {
        val found = pick(search("track_name" to query.title, "artist_name" to query.artist), query)
        if (found?.synced == true || query.durationSeconds == null) return found
        return pickByTitle(search("track_name" to SongNames.mainTitle(query.title)), query) ?: found
    }

    private suspend fun search(vararg params: Pair<String, String>): Json {
        val url = "$API/search".toHttpUrl().newBuilder()
            .apply { for ((name, value) in params) addQueryParameter(name, value) }
            .build()
        // LRCLIB asks apps to name themselves.
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        val text = http.newCall(request).await().use { response ->
            if (!response.isSuccessful) throw LyricsException("LRCLIB HTTP ${response.code}")
            response.body?.string().orEmpty()
        }
        return Json.parse(text)
    }

    companion object {
        private const val API = "https://lrclib.net/api"
        private const val USER_AGENT = "MusicPrototypeAndroid (personal prototype)"
        /** LRCLIB's own matching allows this much difference in length. */
        private const val DURATION_TOLERANCE_SECONDS = 2.0
        /**
         * For an entry with our title and artist: the same recording cut a few seconds differently
         * (FX戦士くるみちゃん: 199 s on LRCLIB, 204 s on YouTube Music). Its times may be off by as much.
         */
        private const val SAME_NAMES_TOLERANCE_SECONDS = 5.0

        /** One of the entry's titles is ours, and one of its artists (in Latin letters too). */
        private fun sameNames(entry: Json, query: LyricsQuery) =
            SongNames.titleNames(entry["trackName"]?.string.orEmpty()).any(SongNames.titleNames(query.title)::contains) &&
                SongNames.artistNames(entry["artistName"]?.string.orEmpty()).any(SongNames.artistNames(query.artist)::contains)

        /**
         * From search results, the entry closest in length to the song, within what it is allowed
         * (timed lyrics preferred), as [Lyrics]. Without a known length nothing can be told apart,
         * so nothing is taken.
         */
        fun pick(results: Json, query: LyricsQuery): Lyrics? {
            val songLength = query.durationSeconds ?: return null
            val sameLength = results.array.mapNotNull { entry ->
                val gap = abs((entry["duration"]?.number ?: return@mapNotNull null) - songLength)
                val allowed = if (sameNames(entry, query)) SAME_NAMES_TOLERANCE_SECONDS else DURATION_TOLERANCE_SECONDS
                entry.takeIf { gap <= allowed && entry["instrumental"]?.bool != true }?.let { it to gap }
            }.sortedBy { it.second }.map { it.first }
            sameLength.firstNotNullOfOrNull { it["syncedLyrics"]?.string?.let(Lrc::parse)?.takeIf(List<Lyrics.Line>::isNotEmpty) }
                ?.let { return Lyrics(it, synced = true, source = SOURCE) }
            return sameLength.firstNotNullOfOrNull { it["plainLyrics"]?.string?.takeIf(String::isNotBlank) }
                ?.let { Lyrics.plain(it, source = SOURCE) }
        }

        /**
         * From a search by title alone, timed lyrics of the same song: with our title and artist,
         * and as long. A title alone finds other artists' songs as long as ours ("Biri Biri" by
         * King Saha for YOASOBI's).
         */
        fun pickByTitle(results: Json, query: LyricsQuery): Lyrics? =
            pick(Json.Arr(results.array.filter { sameNames(it, query) }), query)?.takeIf { it.synced }

        const val SOURCE = "LRCLIB"
    }
}

class LyricsException(message: String) : Exception(message)
