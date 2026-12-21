package dev.ema.musicprototype.domain

/** Addresses on YouTube Music's own site: for sharing, and for the account's channel. */
object ServiceLinks {
    const val ORIGIN = "https://music.youtube.com"

    fun song(videoId: String) = "$ORIGIN/watch?v=$videoId"

    fun channel(browseId: String) = "$ORIGIN/channel/$browseId"

    /** A site path the service gave (`/@handle`), as a full address. */
    fun path(path: String) = "$ORIGIN$path"
}
