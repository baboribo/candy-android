package dev.ema.musicprototype.playback

import dev.ema.musicprototype.domain.StreamFormat
import dev.ema.musicprototype.domain.VideoStream
import java.util.Locale

/**
 * Writes a video's streams as a DASH manifest (MPD), the menu YouTube's own web player works
 * from: every picture quality is listed, and the player picks one segment at a time, moving up
 * or down with the connection, or staying at the quality the listener chose.
 *
 * The service doesn't send this file; it sends the same facts per format in `/player`, so the
 * app writes it. Each stream is one file whose segment table ([StreamFormat.indexRange]) says
 * where each few seconds start: the on-demand profile, `SegmentBase` in DASH terms.
 */
object DashManifest {

    fun write(stream: VideoStream): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine(
            """<MPD xmlns="urn:mpeg:dash:schema:mpd:2011" type="static" profiles="urn:mpeg:dash:profile:isoff-on-demand:2011" """ +
                """minBufferTime="PT1.5S" mediaPresentationDuration="${seconds(stream.durationSeconds)}">""",
        )
        appendLine("<Period>")
        // One set per container: a player switches quality within a set, not between mp4 and webm.
        for ((container, formats) in stream.video.groupBy { container(it) }) adaptationSet(container, formats)
        adaptationSet(container(stream.audio), listOf(stream.audio))
        appendLine("</Period>")
        appendLine("</MPD>")
    }

    private fun StringBuilder.adaptationSet(container: String, formats: List<StreamFormat>) {
        appendLine("""<AdaptationSet mimeType="${escape(container)}" subsegmentAlignment="true">""")
        for (format in formats) {
            val picture = if (format.height != null) """ width="${format.width ?: 0}" height="${format.height}"""" else ""
            val rate = format.fps?.let { """ frameRate="$it"""" }.orEmpty()
            appendLine("""<Representation id="${format.itag}" codecs="${escape(codecs(format))}" bandwidth="${format.bitrate}"$picture$rate>""")
            appendLine("<BaseURL>${escape(format.url)}</BaseURL>")
            appendLine("""<SegmentBase indexRange="${range(format.indexRange)}"><Initialization range="${range(format.initRange)}"/></SegmentBase>""")
            appendLine("</Representation>")
        }
        appendLine("</AdaptationSet>")
    }

    /** `video/mp4; codecs="avc1.640028"` → `video/mp4`. */
    private fun container(format: StreamFormat) = format.mimeType.substringBefore(';').trim()

    /** `video/mp4; codecs="avc1.640028"` → `avc1.640028`. */
    private fun codecs(format: StreamFormat) = format.mimeType.substringAfter("codecs=", "").trim('"', ' ')

    private fun range(range: LongRange) = "${range.first}-${range.last}"

    private fun seconds(value: Double) = String.format(Locale.ROOT, "PT%.3fS", value)

    private fun escape(text: String) = text.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;")
}
