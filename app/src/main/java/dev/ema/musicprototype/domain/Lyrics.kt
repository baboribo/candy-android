package dev.ema.musicprototype.domain

/**
 * A song's lyrics, whichever source they came from: timed lines when the source has them
 * ([synced]), else the plain text's lines. An empty line is a break (an instrumental passage,
 * or the gap between verses). [source] is who to credit ("LRCLIB", "Musixmatch"). [extras]: the
 * readings and translation, and [cast]: who sings, when the source has them itself (lyrics made
 * in the web editor). [aiUnchecked]: some of it (readings, translation) an AI made and no person
 * has checked yet. [meta]: where the song's lyric text came from and on what terms, when the web
 * editor recorded it. Empty for lyrics that did not come from there.
 */
data class Lyrics(
    val lines: List<Line>,
    val synced: Boolean,
    val source: String,
    val extras: LyricsExtras? = null,
    val cast: List<Singer> = emptyList(),
    val aiUnchecked: Boolean = false,
    val meta: LyricsMeta = LyricsMeta(),
    /** AI extras are blocked by the server. Human-written extras can still be present. */
    val aiBlocked: Boolean = false,
) {

    /**
     * [startMs] is null in plain lyrics. [singers]: who sings it, by their [Singer.ref] (several: sung
     * together). [background]: background vocals under it.
     */
    data class Line(
        val text: String,
        val startMs: Long?,
        val singers: List<String> = emptyList(),
        val background: Background? = null,
        val side: String? = null,
        val endMs: Long? = null,
        val wordTimes: List<WordTime> = emptyList(),
    ) {
        val isBreak: Boolean get() = text.isEmpty()
    }

    /** Background vocals: a smaller second tier under a line, with its own readings and translation. */
    data class Background(
        val text: String,
        val pieces: List<LyricsExtras.Piece>,
        val translation: String,
        val singers: List<String>,
        val wordTimes: List<WordTime> = emptyList(),
    )

    /** One format-3 timed unit, in [LyricsExtras.timedPieces] order. Times are absolute song ms.
     * Legacy data can lack the last word's end; do not invent a duration for it. */
    data class WordTime(val startMs: Long, val endMs: Long?)

    /** One of the song's singers: [ref] is how lines name them ("v1"), [image] a photo's address. */
    /** [voice]: whose voice the singer has in this song (a character's voice actor), when the web editor set it. */
    data class Singer(
        val ref: String,
        val name: String,
        val image: String?,
        val voice: String? = null,
        val artistId: String? = null,
        val nameKo: String? = null,
        val logo: String? = null,
        val kind: String? = null,
        val role: String? = null,
        val ytmArtistId: String? = null,
        val voiceArtist: Artist? = null,
    ) {
        /** "캐릭터(CV.성우)" when the voice is known, else the name. */
        val label get() = if (voice.isNullOrEmpty()) name else "$name(CV.$voice)"
    }

    /** A registered Candy artist. Its UUID is not the YouTube Music channel id. */
    data class Artist(
        val id: String,
        val name: String,
        val image: String? = null,
        val logo: String? = null,
        val nameKo: String? = null,
        val kind: String? = null,
        val role: String? = null,
        val ytmArtistId: String? = null,
    )

    /** The line being sung at [ms]: the last one started, or null before the first and in plain lyrics. */
    fun lineAt(ms: Long): Int? {
        if (!synced) return null
        var index: Int? = null
        var latest = Long.MIN_VALUE
        for (i in lines.indices) {
            val start = lines[i].startMs ?: continue
            if (start <= ms && start >= latest) {
                latest = start
                index = i
            }
        }
        return index
    }

    /** Use Candy's actual reference/cuts for the playing media, not the queue's song-side id.
     * Without video metadata, legacy/external timing is only safe on the song side it was asked for. */
    fun playbackTiming(media: QueueVariant?, sourceVideoId: String): PlaybackTiming {
        val id = media?.track?.id
        val timing = meta.videoTiming
        val direct = id != null && (id == timing?.mainVideoId ||
            (timing == null && media?.kind == MediaKind.SONG && id == sourceVideoId))
        val cuts = if (id != null) timing?.cuts?.get(id).orEmpty() else emptyList()
        return PlaybackTiming(this, direct, cuts)
    }

    class PlaybackTiming internal constructor(
        private val lyrics: Lyrics,
        private val direct: Boolean,
        private val cuts: List<LyricsMeta.VideoCut>,
    ) {
        val hasCuts: Boolean get() = cuts.isNotEmpty()
        val canSync: Boolean get() = lyrics.synced && (direct || hasCuts)

        /** A cut only activates lines that start in its saved song span, just as the timing editor
         * selects lines by their start. Never keep a line from an earlier cut active in a gap. */
        fun lineAt(videoMs: Long): Int? {
            if (!canSync || videoMs < 0) return null
            if (direct) return lyrics.lineAt(videoMs)
            val cut = cuts.firstOrNull { it.songTimeAt(videoMs) != null } ?: return null
            val songMs = cut.songTimeAt(videoMs) ?: return null
            val index = lyrics.lineAt(songMs) ?: return null
            val start = lyrics.lines[index].startMs ?: return null
            return index.takeIf { cut.videoTimeAt(start) != null }
        }

        /** A line without a unique saved destination remains readable but cannot seek. */
        fun seekMs(line: Line): Long? {
            if (!canSync) return null
            val start = line.startMs?.takeIf { it >= 0 } ?: return null
            return if (direct) start else cuts.mapNotNull { it.videoTimeAt(start) }.singleOrNull()
        }
    }

    companion object {
        fun plain(text: String, source: String) =
            Lyrics(text.trim().lines().map { Line(it.trim(), null) }, synced = false, source = source)
    }
}

/**
 * The song-level lyric record from `lyrics-song`, the same fields `songs.get` returns.
 * [source] is the provider key (`lrclib`, `piapro`, …), separate from [Lyrics.source] (who a line
 * is credited to on screen). A missing term is not recorded; `"unknown"` means it was checked and
 * the answer is unknown. [credits] stay in the order they were saved.
 */
data class LyricsMeta(
    val source: String? = null,
    val sourceUrl: String? = null,
    val credits: List<Credit> = emptyList(),
    val terms: Terms = Terms(),
    val termsExtra: String? = null,
    val termsCheckedAt: String? = null,
    /** Ordered artists linked to the song, not its per-line cast. */
    val artists: List<Lyrics.Artist> = emptyList(),
    /** Null on old responses without video timing metadata. */
    val videoTiming: VideoTiming? = null,
) {
    /** One stored song span on another video's clock. The DB uses half-open intervals. */
    data class VideoCut(val songFromMs: Long, val songToMs: Long, val videoAtMs: Long) {
        val videoEndMs: Long get() = videoAtMs + (songToMs - songFromMs)

        fun songTimeAt(videoMs: Long): Long? =
            if (videoMs >= videoAtMs && videoMs < videoEndMs) songFromMs + (videoMs - videoAtMs) else null

        fun videoTimeAt(songMs: Long): Long? =
            if (songMs >= songFromMs && songMs < songToMs) videoAtMs + (songMs - songFromMs) else null
    }

    /** The main video is the timing reference; other video IDs have only their saved cuts. */
    data class VideoTiming(val mainVideoId: String?, val cuts: Map<String, List<VideoCut>>) {
        fun songTimeAt(videoId: String, videoMs: Long): Long? {
            if (videoMs < 0) return null
            if (videoId == mainVideoId) return videoMs
            return cuts[videoId]?.firstNotNullOfOrNull { it.songTimeAt(videoMs) }
        }

        /** Repeated song spans can have several video positions. Do not choose one arbitrarily. */
        fun videoTimesAt(videoId: String, songMs: Long): List<Long> {
            if (songMs < 0) return emptyList()
            if (videoId == mainVideoId) return listOf(songMs)
            return cuts[videoId].orEmpty().mapNotNull { it.videoTimeAt(songMs) }
        }
    }


    /**
     * [name] is the text saved with the song. [artistId] points at an artist record when the editor
     * linked one. [artist] is that record as it is now; missing when the link is gone, so [name] stays.
     */
    data class Credit(
        val role: String,
        val name: String,
        val nameOriginal: String? = null,
        val artistId: String? = null,
        val artist: Artist? = null,
    ) {
        data class Artist(
            val id: String,
            val name: String,
            val kind: String,
            val imagePath: String? = null,
            val role: String? = null,
            val nameKo: String? = null,
            val ytmArtistId: String? = null,
            val logo: String? = null,
        )
    }

    data class Terms(
        val modifyAllowed: String? = null,
        val translationAllowed: String? = null,
        val aiAllowed: String? = null,
        val republishAllowed: String? = null,
        val commercialAllowed: String? = null,
        val creditRequired: String? = null,
        val linkRequired: String? = null,
        val permission: String? = null,
    )
}

/**
 * How each line of some [Lyrics] is said (in Hangul) and what it means (in Korean), one entry per
 * line in the same order. A line comes in [Piece]s, about a word each, whose texts together spell
 * the line; each piece has its own reading (empty for English and spaces). [revision] rises
 * whenever the entry is corrected, so a device can tell its copy is outdated.
 */
data class LyricsExtras(val revision: Int, val lines: List<Line>) {
    data class Line(val pieces: List<Piece>, val translation: String)
    data class Piece(val text: String, val reading: String)

    companion object {
        // Match JavaScript's \s in format3.ts and the editor, including full-width spaces.
        private val Word = Regex("""[^\u0009-\u000D\u0020\u00A0\u1680\u2000-\u200A\u2028\u2029\u202F\u205F\u3000\uFEFF]+""")

        /** Format-3 timing units: a captioned piece, or a word without a reading.
         * Spaces are not timed; adjacent explicit syllables remain separate. */
        fun timedPieces(pieces: List<Piece>): List<Piece> = pieces.flatMap { piece ->
            if (piece.reading.isNotEmpty()) listOf(piece)
            else Word.findAll(piece.text).map { Piece(it.value, "") }.toList()
        }
    }
}

/**
 * What a lyrics source is asked: the song as the service has it. [otherVideoId]: the same song's
 * other version (its music video), which the web editor may have linked instead.
 */
data class LyricsQuery(val videoId: String, val title: String, val artist: String, val durationSeconds: Double?, val otherVideoId: String? = null)

/** An entry's song side: a music video's intro and outro would throw the length off, and its title carries extras. */
fun QueueItem.lyricsQuery(): LyricsQuery = variant(video = false).track.let { song ->
    LyricsQuery(song.id, song.title, song.artist, song.duration, otherVideoId = variant(video = true).track.id.takeIf { it != song.id })
}

fun interface LyricsSource {
    /** The song's lyrics, or null when this source has none. Throws on network failure. */
    suspend fun find(query: LyricsQuery): Lyrics?

    /** Who is being asked, shown while lyrics load ("LRCLIB"). */
    val name: String get() = ""
}

/**
 * LRC, the timed-lyrics text format: `[mm:ss.xx]text` per line. Handles what lyric files in the
 * wild carry: several times on one line (a repeated chorus), `mm:ss`, `mm:ss.xxx` and `mm:ss:xx`,
 * an `[offset:±ms]` tag, empty timed lines (breaks), and per-word `<mm:ss.xx>` times (dropped
 * for now). Tags (`[ar:…]`) and untimed lines are left out.
 */
object Lrc {
    private val Time = Regex("""\[(\d+):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val Offset = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
    private val WordTime = Regex("""<\d+:\d{1,2}(?:[.:]\d{1,3})?>""")

    fun parse(text: String): List<Lyrics.Line> {
        val rows = text.removePrefix("\uFEFF").lines().map { it.trim() }
        val offset = rows.mapNotNull { Offset.matchEntire(it)?.groupValues?.get(1)?.toLongOrNull() }.lastOrNull() ?: 0L
        return rows.flatMap { raw ->
            // The times lead the line; the text is what follows the last of them.
            val times = generateSequence(Time.matchAt(raw, 0)) { Time.matchAt(raw, it.range.last + 1) }.toList()
            if (times.isEmpty()) return@flatMap emptyList()
            val words = raw.substring(times.last().range.last + 1).replace(WordTime, "").trim()
            times.mapNotNull {
                val start = millis(it) ?: return@mapNotNull null
                if (offset < 0 && start > Long.MAX_VALUE + offset) return@mapNotNull null
                Lyrics.Line(words, (start - offset).coerceAtLeast(0))
            }
        }.sortedBy { it.startMs }
    }

    private fun millis(time: MatchResult): Long? {
        val (minutes, seconds, fraction) = time.destructured
        // "5" is 500 ms, "45" is 450 ms, "345" is 345 ms.
        val ms = fraction.padEnd(3, '0').take(3).ifEmpty { "0" }.toLong()
        val m = minutes.toLongOrNull() ?: return null
        val rest = seconds.toLong() * 1000 + ms
        if (m > (Long.MAX_VALUE - rest) / 60000) return null
        return m * 60000 + rest
    }
}
