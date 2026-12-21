package dev.ema.musicprototype.data.innertube

import dev.ema.musicprototype.domain.Lyrics
import dev.ema.musicprototype.domain.LyricsQuery
import dev.ema.musicprototype.domain.LyricsSource

/**
 * The service's own lyrics for the song, as its 가사 tab shows them: the watch page (`next`)
 * names the tab's page, and that page (`browse`) holds the text and its credit. Signed in on the
 * web, they come as plain text, without times (checked 2026-10-18 on five songs).
 */
class YouTubeMusicLyrics(private val transport: InnerTubeTransport) : LyricsSource {
    override val name = SOURCE

    override suspend fun find(query: LyricsQuery): Lyrics? {
        val page = lyricsPage(transport.post("next", mapOf("videoId" to Json.of(query.videoId)))) ?: return null
        return lyrics(transport.post("browse", mapOf("browseId" to Json.of(page))))
    }

    companion object {
        /** The 가사 tab's page (`MPLY…`), or null when the song has none. */
        fun lyricsPage(next: Json): String? =
            next.at("contents.singleColumnMusicWatchNextResultsRenderer.tabbedRenderer.watchNextTabbedResultsRenderer.tabs")
                ?.array.orEmpty()
                .firstNotNullOfOrNull { it.at("tabRenderer.endpoint.browseEndpoint.browseId")?.string?.takeIf { id -> id.startsWith("MPLY") } }

        /** The text, credited to the provider its footer names ("출처: Musixmatch" → Musixmatch). */
        fun lyrics(page: Json): Lyrics? {
            val shelf = page.first("musicDescriptionShelfRenderer") ?: return null
            val text = shelf["description"]?.get("runs")?.array.orEmpty().joinToString("") { it["text"]?.string.orEmpty() }
            if (text.isBlank()) return null
            val credit = shelf["footer"]?.get("runs")?.array.orEmpty().joinToString("") { it["text"]?.string.orEmpty() }
            return Lyrics.plain(text, source = credit.substringAfterLast(':').trim().ifEmpty { SOURCE })
        }

        const val SOURCE = "YouTube Music"
    }
}
