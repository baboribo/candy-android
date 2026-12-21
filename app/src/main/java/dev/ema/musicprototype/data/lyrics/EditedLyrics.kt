package dev.ema.musicprototype.data.lyrics

import dev.ema.musicprototype.data.innertube.Json
import dev.ema.musicprototype.data.innertube.YouTubeMusicLyrics
import dev.ema.musicprototype.data.innertube.await
import dev.ema.musicprototype.domain.Lyrics
import dev.ema.musicprototype.domain.LyricsExtras
import dev.ema.musicprototype.domain.LyricsMeta
import dev.ema.musicprototype.domain.LyricsQuery
import dev.ema.musicprototype.domain.LyricsSource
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
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.coroutines.CoroutineContext

/**
 * Lyrics made in the web editor (Supabase function `lyrics-song`): the song's current revision,
 * found by its YouTube videoId or its music video's, with the readings and translation inside
 * (format 3, docs/lyrics-format.md). Nothing when no song in the editor is linked to that video.
 * The last answer is kept on the device: the server is asked only whether it changed, and without
 * a connection that copy is used.
 */
class EditedLyrics(private val http: OkHttpClient, private val url: String, private val key: String, private val dir: File) : LyricsSource, CandyLyricsSource {
    override val name = SOURCE

    override suspend fun find(query: LyricsQuery): Lyrics? {
        val result = lookup(query)
        if (result.lyrics == null) result.failure?.let { throw it }
        return result.lyrics
    }

    override suspend fun lookup(query: LyricsQuery): CandyLookup = withContext(Dispatchers.IO) {
        val file = file(dir, query.videoId)
        // Read the marker and body together, so a concurrent confirmed refusal cannot be missed
        // between the two reads.
        val (refused, raw) = synchronized(cacheWrites) {
            val marker = blockFile(dir, query.videoId).exists()
            marker to file.takeIf { !marker && it.exists() }?.let { runCatching { Json.parse(it.readText()) }.getOrNull() }
        }
        val cached = raw?.let(::lyrics)
        val knownBlock = refused || cached?.aiBlocked == true
        val saved = raw.takeIf { cached != null }
        val body = Json.obj(
            "video_ids" to Json.Arr(listOfNotNull(query.videoId, query.otherVideoId).map(Json::of)),
            "have" to (saved?.get("number") ?: Json.Null),
            // Null when this copy has no stamp yet, so a metadata-only edit is not answered 304.
            "have_meta" to (saved?.get("lyrics_meta_stamp") ?: Json.Null),
        ).encode()
        val request = Request.Builder().url("$url/functions/v1/lyrics-song")
            .supabaseApiKey(key)
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        try {
            http.newCall(request).await().use { response ->
                when (response.code) {
                    200 -> {
                        val text = response.body?.string() ?: throw LyricsException("empty lyrics-song body")
                        val lyrics = lyrics(Json.parse(text)) ?: throw LyricsException("invalid lyrics-song body")
                        saveAnswer(dir, query.videoId, text, lyrics, currentCoroutineContext())
                        CandyLookup(lyrics = lyrics)
                    }
                    304 -> CandyLookup(lyrics = cached ?: throw LyricsException("304 without a cached body"))
                    404 -> {
                        val body = response.body?.string()?.let { runCatching { Json.parse(it) }.getOrNull() }
                        val full = body?.get("code")?.string == "lyrics_blocked"
                        if (!full && body?.get("error")?.string != "no song for this video") {
                            throw LyricsException("unrecognized lyrics-song 404")
                        }
                        // An ordinary miss cannot prove an unlinked artist's earlier refusal was lifted.
                        val context = currentCoroutineContext()
                        if (full) rememberBlock(dir, query.videoId, full = true, context = context)
                        else synchronized(cacheWrites) {
                            context.ensureActive()
                            if (knownBlock && !refused) rememberBlock(dir, query.videoId, full = false, context = context)
                            file.delete()
                        }
                        CandyLookup(blocked = full || knownBlock, mayRequestExtras = !full)
                    }
                    else -> throw LyricsException("lyrics-song HTTP ${response.code}")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            CandyLookup(lyrics = cached, blocked = knownBlock, failure = e)
        }
    }

    companion object {
        const val SOURCE = "Candy"
        private const val FORMAT = 3

        /** Silence longer than this between sung lines (or before the first) is a break (docs/lyrics-format.md). */
        const val BREAK_MS = 5000L

        /** Where the device keeps its copy of [videoId]'s answer (also written by [LyricsExtrasServer]). */
        fun file(dir: File, videoId: String) = File(dir, "$videoId.json")

        internal fun blockFile(dir: File, videoId: String) = File(dir, "$videoId.blocked")

        // Both endpoints share the disk cache. A cancelled response cannot write after a newer
        // one acquired this lock, and readers never see a half-written JSON body.
        private val cacheWrites = Any()

        private fun writeAtomically(file: File, text: String) {
            file.parentFile!!.mkdirs()
            val temp = File.createTempFile(".lyrics-", ".tmp", file.parentFile)
            try {
                temp.writeText(text)
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } finally {
                temp.delete()
            }
        }

        /** Keep only the refusal marker, not an error body pretending to be lyrics. */
        internal fun rememberBlock(dir: File, videoId: String, full: Boolean, context: CoroutineContext) {
            synchronized(cacheWrites) {
                context.ensureActive()
                val marker = runCatching { writeAtomically(blockFile(dir, videoId), if (full) "full" else "ai_off") }
                if (full || marker.isFailure) file(dir, videoId).delete()
            }
        }

        /** A newer validated body supersedes the remembered refusal. */
        internal fun saveAnswer(dir: File, videoId: String, text: String, lyrics: Lyrics, context: CoroutineContext) {
            synchronized(cacheWrites) {
                context.ensureActive()
                val saved = runCatching { writeAtomically(file(dir, videoId), text) }
                if (saved.isSuccess) blockFile(dir, videoId).delete()
                else if (lyrics.aiBlocked) rememberBlock(dir, videoId, full = false, context = context)
            }
        }

        /** Providers' names by how a doc's `prov` names them. */
        private val PROVIDERS = mapOf("lrclib" to Lrclib.SOURCE, "youtube_music" to YouTubeMusicLyrics.SOURCE)

        /**
         * The answer's doc as [Lyrics]: timed when every sung line has a start, readings and
         * translation as its extras. A blank line is only spacing and is left out; a break (♪) goes
         * where the song is silent for longer than [BREAK_MS]. A blank line that carries a start
         * (written before breaks were worked out from silence) is still a break. The source is the
         * provider when every sung line's text is still as it came from one, else [SOURCE]; and
         * whether a field the AI made is still unchecked by a person.
         */
        fun lyrics(answer: Json): Lyrics? {
            val doc = answer["doc"] ?: return null
            if (doc["format"]?.number?.toInt() != FORMAT) return null
            val revision = answer["number"]?.number?.toInt() ?: return null
            val aiBlocked = answer["ai"]?.string == "blocked"
            val kept = doc["lines"]?.array.orEmpty().filter { pieces(it["text"]?.string.orEmpty()).isNotEmpty() || it["start"] != null }
            val synced = kept.isNotEmpty() && kept.all { it["start"] != null }
            // A gap in document order is not necessarily silence in a legacy out-of-order song.
            // Keep explicit breaks, but never manufacture a break across a later row's voice.
            val inferBreaks = synced && (1 until kept.size).all { i ->
                val previous = kept[i - 1]["start"]?.number ?: return@all false
                val next = kept[i]["start"]?.number ?: return@all false
                previous <= next
            }
            val lines = mutableListOf<Lyrics.Line>()
            val extras = mutableListOf<LyricsExtras.Line>()
            // The latest end so far: a break is silence after everything sung before it has ended.
            var sungUntil: Long? = if (synced) 0L else null
            for (line in kept) {
                val start = line["start"]?.number?.toLong()
                val end = line["end"]?.number?.toLong()
                val original = pieces(line["text"]?.string.orEmpty())
                val pieces = visiblePieces(line, original, aiBlocked)
                if (inferBreaks && start != null && pieces.isNotEmpty()) {
                    val quiet = sungUntil
                    if (quiet != null && start - quiet > BREAK_MS && lines.lastOrNull()?.isBreak != true) {
                        lines += Lyrics.Line("", quiet)
                        extras += LyricsExtras.Line(emptyList(), "")
                    }
                    // Without an end the line lasts until the next one starts: no silence to find.
                    sungUntil = if (end == null) null else maxOf(end, sungUntil ?: 0L)
                }
                if (pieces.isEmpty()) sungUntil = null // an old break line: it is the break
                lines += Lyrics.Line(
                    pieces.joinToString("") { it.text }, start.takeIf { synced }, refs(line["singers"]),
                    background(line["bg"], end, aiBlocked), line["side"]?.string,
                    endMs = end.takeIf { synced },
                    wordTimes = wordTimes(line["words"], pieces, end, original),
                )
                extras += LyricsExtras.Line(pieces, translation(line, aiBlocked))
            }
            val sung = kept.filter { pieces(it["text"]?.string.orEmpty()).isNotEmpty() }
            val textFrom = sung.map { it["prov"]?.get("text")?.get("src")?.string }.distinct().singleOrNull()
            val aiUnchecked = sung.any { line ->
                uncheckedAi(line, aiBlocked) || uncheckedAi(line["bg"], aiBlocked)
            }
            return Lyrics(
                lines = lines,
                synced = synced,
                source = PROVIDERS[textFrom] ?: SOURCE,
                aiUnchecked = aiUnchecked,
                extras = LyricsExtras(revision, extras),
                cast = answer["singers"]?.array.orEmpty().mapNotNull { singer ->
                    Lyrics.Singer(
                        ref = singer["ref"]?.string ?: return@mapNotNull null,
                        name = singer["name"]?.string.orEmpty(),
                        image = singer["image"]?.string,
                        voice = singer["voice"]?.string,
                        artistId = candyArtistId(singer["artist_id"]),
                        nameKo = text(singer["name_ko"]),
                        logo = text(singer["logo"]),
                        kind = artistKind(singer["kind"]),
                        role = artistRole(singer["role"]),
                        ytmArtistId = ytmArtistId(singer["ytm_artist_id"]),
                        voiceArtist = artistCard(singer["voice_artist"]),
                    )
                },
                meta = meta(answer),
                aiBlocked = aiBlocked,
            )
        }

        /**
         * Song-level source, credits and terms beside the doc. Anything missing or the wrong shape
         * is left empty; a bad credit line is skipped. The line-level [Lyrics.source] is unchanged.
         */
        fun meta(answer: Json) = LyricsMeta(
            source = text(answer["lyrics_source"]),
            sourceUrl = text(answer["lyrics_source_url"]),
            credits = answer["lyrics_credits"]?.array.orEmpty().mapNotNull { credit ->
                val role = credit["role"]?.string?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val name = credit["name"]?.string?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                LyricsMeta.Credit(
                    role,
                    name,
                    nameOriginal = credit["name_original"]?.string?.trim()?.takeIf { it.isNotEmpty() },
                    artistId = credit["artist_id"]?.string?.trim()?.takeIf { it.isNotEmpty() },
                    artist = artist(credit["artist"]),
                )
            },
            terms = answer["lyrics_terms"].let { terms ->
                LyricsMeta.Terms(
                    modifyAllowed = term(terms, "modify_allowed"),
                    translationAllowed = term(terms, "translation_allowed"),
                    aiAllowed = term(terms, "ai_allowed"),
                    republishAllowed = term(terms, "republish_allowed"),
                    commercialAllowed = term(terms, "commercial_allowed"),
                    creditRequired = term(terms, "credit_required"),
                    linkRequired = term(terms, "link_required"),
                    permission = term(terms, "permission"),
                )
            },
            termsExtra = text(answer["lyrics_terms_extra"]),
            termsCheckedAt = text(answer["lyrics_terms_checked_at"]),
            artists = answer["artists"]?.array.orEmpty().mapNotNull(::artistCard),
            videoTiming = videoTiming(answer),
        )

        /** Optional timing metadata must not discard otherwise valid lyrics. */
        private fun videoTiming(answer: Json): LyricsMeta.VideoTiming? {
            val main = answer["main_video_id"]
            val map = answer["video_timing"] as? Json.Obj
            val mainId = main?.string?.takeIf { VideoId.matches(it) }
            if (mainId == null && main != Json.Null && map == null) return null
            val cuts = map?.fields.orEmpty().mapNotNull { (id, raw) ->
                if (!VideoId.matches(id) || id == mainId) return@mapNotNull null
                val entries = videoCuts(raw) ?: return@mapNotNull null
                id to entries
            }.toMap()
            return LyricsMeta.VideoTiming(mainId, cuts)
        }

        private val VideoId = Regex("[A-Za-z0-9_-]{11}")

        private fun videoMs(node: Json?): Long? =
            node?.let(::wholeMs)?.takeIf { it <= Int.MAX_VALUE.toLong() }

        /** Reject a malformed video's whole map, not just one cut that might hide an overlap. */
        private fun videoCuts(raw: Json): List<LyricsMeta.VideoCut>? {
            val rows = (raw as? Json.Arr)?.array ?: return null
            if (rows.isEmpty()) return null
            val cuts = rows.map { row ->
                val from = videoMs(row["song_from_ms"]) ?: return null
                val to = videoMs(row["song_to_ms"]) ?: return null
                val at = videoMs(row["video_at_ms"]) ?: return null
                if (to <= from) return null
                LyricsMeta.VideoCut(from, to, at)
            }
            if (cuts.zipWithNext().any { (a, b) -> b.videoAtMs < a.videoEndMs }) return null
            return cuts
        }

        /** A linked artist. A missing id or name drops the object; the credit's own name still stands. */
        private fun artist(node: Json?): LyricsMeta.Credit.Artist? {
            val id = node?.get("id")?.string?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val name = node["name"]?.string?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            return LyricsMeta.Credit.Artist(
                id, name, node["kind"]?.string?.trim().orEmpty(), text(node["image_path"]),
                role = artistRole(node["role"]),
                nameKo = text(node["name_ko"]),
                ytmArtistId = ytmArtistId(node["ytm_artist_id"]),
                logo = text(node["logo"]),
            )
        }

        /** An optional malformed card must not make the whole lyric document unreadable. */
        private fun artistCard(node: Json?): Lyrics.Artist? {
            val id = candyArtistId(node?.get("id")) ?: return null
            val name = text(node?.get("name")) ?: return null
            return Lyrics.Artist(
                id, name, text(node?.get("image")), text(node?.get("logo")),
                nameKo = text(node?.get("name_ko")),
                kind = artistKind(node?.get("kind")),
                role = artistRole(node?.get("role")),
                ytmArtistId = ytmArtistId(node?.get("ytm_artist_id")),
            )
        }

        private val ArtistId = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
        private val YtmArtistId = Regex("UC[A-Za-z0-9_-]{22}")

        private fun candyArtistId(value: Json?) = text(value)?.takeIf { ArtistId.matches(it) }?.lowercase()
        private fun ytmArtistId(value: Json?) = text(value)?.takeIf { YtmArtistId.matches(it) }
        private fun artistKind(value: Json?) = text(value)?.takeIf { it == "person" || it == "group" || it == "character" || it == "vocal_synth" }
        private fun artistRole(value: Json?) = text(value)?.takeIf { it == "singer" || it == "artist" || it == "voice_actor" }
        private fun text(value: Json?) = value?.string?.trim()?.takeIf { it.isNotEmpty() }

        private fun term(terms: Json?, key: String) = text(terms?.get(key))

        private fun refs(singers: Json?) = singers?.array.orEmpty().mapNotNull { it.string }

        /** Same human-only gate as server #18 and the site. Also covers older blocked cache bodies. */
        private fun extraAllowed(track: Json, field: String, aiBlocked: Boolean) =
            !aiBlocked || track["prov"]?.get(field)?.get("src")?.string == "human"

        private fun visiblePieces(track: Json, pieces: List<LyricsExtras.Piece>, aiBlocked: Boolean) =
            if (extraAllowed(track, "reading", aiBlocked)) pieces else pieces.map { it.copy(reading = "") }

        private fun translation(track: Json, aiBlocked: Boolean) =
            if (extraAllowed(track, "tr", aiBlocked)) track["tr"]?.string.orEmpty() else ""

        private fun uncheckedAi(track: Json?, aiBlocked: Boolean): Boolean =
            (track?.get("prov") as? Json.Obj)?.fields.orEmpty().any { (field, stamp) ->
                !(aiBlocked && (field == "reading" || field == "tr")) &&
                    stamp["src"]?.string == "ai" && stamp["checked"]?.bool != true
            }

        private fun background(bg: Json?, lineEnd: Long?, aiBlocked: Boolean): Lyrics.Background? {
            val original = pieces(bg?.get("text")?.string ?: return null).takeIf { it.isNotEmpty() } ?: return null
            val pieces = visiblePieces(bg, original, aiBlocked)
            return Lyrics.Background(
                pieces.joinToString("") { it.text }, pieces, translation(bg, aiBlocked), refs(bg["singers"]),
                wordTimes(bg["words"], pieces, lineEnd, original),
            )
        }

        /** Decode the server's format-3 timing arrays (including pre-2026-10-20 starts).
         * An invalid optional timing array must not lose the text, readings, or other vocal part. */
        private fun wordTimes(
            node: Json?, pieces: List<LyricsExtras.Piece>, lineEnd: Long?, original: List<LyricsExtras.Piece>,
        ): List<Lyrics.WordTime> {
            val entries = node?.array.orEmpty()
            if (entries.isEmpty()) return emptyList()
            val units = LyricsExtras.timedPieces(pieces)
            if (entries.size != units.size) return emptyList()
            // A hidden caption can split a multi-word timing unit. Do not attach its time to other words.
            if (pieces !== original && units.map { it.text } != LyricsExtras.timedPieces(original).map { it.text }) return emptyList()
            if (entries.all { it is Json.Num }) {
                val starts = entries.map { wholeMs(it) ?: return emptyList() }
                if (starts.zipWithNext().any { (a, b) -> b < a }) return emptyList()
                return starts.mapIndexed { i, start ->
                    Lyrics.WordTime(start, starts.getOrNull(i + 1) ?: lineEnd?.takeIf { it >= start })
                }
            }
            val spans = entries.map { entry ->
                if (entry !is Json.Arr || entry.array.size != 2) return emptyList()
                val start = wholeMs(entry.array[0]) ?: return emptyList()
                val end = wholeMs(entry.array[1]) ?: return emptyList()
                if (end < start) return emptyList()
                Lyrics.WordTime(start, end)
            }
            if (spans.zipWithNext().any { (a, b) -> b.startMs < a.endMs!! }) return emptyList()
            return spans
        }

        private fun wholeMs(node: Json): Long? =
            node.number?.takeIf { it.isFinite() && it >= 0 && it < Long.MAX_VALUE.toDouble() && it % 1.0 == 0.0 }?.toLong()

        /**
         * A line in {word|reading} notation as pieces, as the server's `pieces()` reads it: each
         * group, and the plain text between groups split at spaces; a line with no group stays one
         * piece. A backslash keeps { } | or \ as a letter; a group that doesn't close is plain text.
         */
        fun pieces(text: String): List<LyricsExtras.Piece> {
            val runs = mutableListOf<Pair<String, String?>>()
            val plain = StringBuilder()
            var i = 0
            while (i < text.length) {
                val c = text[i]
                if (c == '\\' && i + 1 < text.length) { plain.append(text[i + 1]); i += 2; continue }
                if (c == '{') {
                    val group = group(text, i + 1)
                    if (group != null) {
                        if (plain.isNotEmpty()) runs += plain.toString() to null
                        plain.clear()
                        runs += group.first to group.second
                        i = group.third
                        continue
                    }
                }
                plain.append(c)
                i++
            }
            if (plain.isNotEmpty()) runs += plain.toString() to null
            if (runs.all { it.second == null }) return runs.firstOrNull()?.let { listOf(LyricsExtras.Piece(it.first, "")) }.orEmpty()
            return runs.flatMap { (text, reading) ->
                if (reading != null) listOf(LyricsExtras.Piece(text, reading))
                else Spaced.findAll(text).map { LyricsExtras.Piece(it.value, "") }.toList()
            }
        }

        private val Spaced = Regex("""\s+|\S+""")

        /** The {word|reading} group starting after its "{": word, reading, and where it ends; null when it doesn't close. */
        private fun group(text: String, from: Int): Triple<String, String, Int>? {
            val word = StringBuilder()
            val reading = StringBuilder()
            var inReading = false
            var i = from
            while (i < text.length) {
                var c = text[i]
                if (c == '\\' && i + 1 < text.length) c = text[++i]
                else if (c == '|' && !inReading) { inReading = true; i++; continue }
                else if (c == '}' && inReading) return Triple(word.toString(), reading.toString(), i + 1)
                (if (inReading) reading else word).append(c)
                i++
            }
            return null
        }
    }
}
