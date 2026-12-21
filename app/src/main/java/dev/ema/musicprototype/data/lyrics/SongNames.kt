package dev.ema.musicprototype.data.lyrics

import java.text.Normalizer

/**
 * Telling whether two services name the same song: they write titles and artists differently
 * (extras in brackets, a romanized name after the title, an artist in Korean letters).
 */
internal object SongNames {
    private val Featuring = Regex("""\s*[(（][^)）]*\b(?:feat|ft)\.?[^)）]*[)）]""", RegexOption.IGNORE_CASE)
    private val Punctuation = Regex("""[\s\p{P}\p{S}]""")
    private val Bracketed = Regex("""\s*[(（][^)）]*[)）]""")
    private val ArtistSeparator = Regex("""\s*(?:,|、|&| x | feat\.? | ft\.? )\s*""", RegexOption.IGNORE_CASE)

    /**
     * The title without "(feat. …)", and without what YouTube Music adds after " - " or " / "
     * (a romanized name: "強風オールバック - Kyoufuu All Back").
     */
    fun mainTitle(title: String) = title.replace(Featuring, "").substringBefore(" - ").substringBefore(" / ").trim()

    /** The main title to compare, without anything in brackets ("強風オールバック (强风大背头)"). */
    fun bareTitle(title: String) = comparable(mainTitle(title).replace(Bracketed, ""))

    /**
     * Each name a title gives the song: the main title, and the romanized one after " - " when
     * there is one, as either service may use either ("勇者 - Yūsha" is "Yūsha" elsewhere).
     */
    fun titleNames(title: String): Set<String> {
        val alias = title.replace(Featuring, "").substringAfter(" - ", "").replace(Bracketed, "")
        return setOf(bareTitle(title), comparable(alias)) - ""
    }

    /**
     * Each artist credited, comparable, also in Latin letters when written in Korean ones: YouTube
     * Music in Korean names YOASOBI 요아소비 and TAK 탁.
     */
    fun artistNames(artists: String): Set<String> =
        artists.split(ArtistSeparator).flatMap { listOf(comparable(it), comparable(Hangul.romanized(it))) }.toSet() - ""

    /** Width-folded (ｱ → ア, ！ → !), lower-cased, without spaces and punctuation. */
    fun comparable(text: String) = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase().replace(Punctuation, "")
}

/** Korean letters in Latin ones, by the Revised Romanization (요아소비 → yoasobi). */
internal object Hangul {
    private val Initials = listOf("g", "kk", "n", "d", "tt", "r", "m", "b", "pp", "s", "ss", "", "j", "jj", "ch", "k", "t", "p", "h")
    private val Vowels = listOf("a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa", "wae", "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i")
    private val Finals = listOf("", "k", "k", "k", "n", "n", "n", "t", "l", "k", "m", "l", "l", "l", "p", "l", "m", "p", "p", "t", "t", "ng", "t", "t", "k", "t", "p", "t")

    fun romanized(text: String) = buildString {
        for (c in text) {
            val syllable = c - '가'
            if (syllable !in 0 until 11172) { append(c); continue }
            append(Initials[syllable / 588]).append(Vowels[syllable % 588 / 28]).append(Finals[syllable % 28])
        }
    }
}
