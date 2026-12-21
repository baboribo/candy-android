package dev.ema.musicprototype.data.innertube

// YouTube Music's fixed identifiers, in one place, with what each one is. They come from the web
// player's own requests (music.youtube.com, WEB_REMIX); the service can change them.

/** Browse ids of the service's own pages. */
internal object BrowseIds {
    const val HOME = "FEmusic_home"
    /** Where 빠른 선곡's "more" button leads; marks the listen-again shelf. */
    const val LISTEN_AGAIN = "FEmusic_listen_again"
    const val LIBRARY_LANDING = "FEmusic_library_landing"
    const val LIBRARY_PLAYLISTS = "FEmusic_liked_playlists"
    const val LIBRARY_SONGS = "FEmusic_liked_videos"
    const val LIBRARY_ALBUMS = "FEmusic_liked_albums"
    /** The artists of the library's songs ("27곡"). */
    const val LIBRARY_SONG_ARTISTS = "FEmusic_library_corpus_track_artists"
    /** Subscribed artist channels. */
    const val LIBRARY_SUBSCRIPTIONS = "FEmusic_library_corpus_artists"
}

/** Playlist id shapes. */
internal object PlaylistIds {
    /** A playlist's page is browsed as `VL` + its playlist id. */
    const val BROWSE_PREFIX = "VL"
    /** 좋아요 표시한 음악, as a page. */
    const val LIKED_SONGS_PAGE = "VLLM"
    /** Generated lists the listener doesn't own (episodes for later and the like), as pages. */
    const val GENERATED_PAGE_PREFIX = "VLSE"
    /** Mixes and radios (`RD…`), as pages. */
    const val MIX_PAGE_PREFIX = "VLRD"
    /** Editorial lists also start with RD, as `RDCLAK…`. */
    const val EDITORIAL_PAGE_PREFIX = "VLRDCLAK"
    /** A release's own playlist, which its queue is built from. */
    const val RELEASE_PREFIX = "OLAK5uy_"
    /** A song's radio: this prefix + the song's video id. */
    const val SONG_RADIO_PREFIX = "RDAMVM"

    fun songRadio(videoId: String) = SONG_RADIO_PREFIX + videoId

    /** The playlist behind a `VL…` page id, which its queue is built from; null for other pages. */
    fun ofPage(browseId: String): String? = browseId.takeIf { it.startsWith(BROWSE_PREFIX) }?.drop(BROWSE_PREFIX.length)
}

/** `/next` params the web player sends when it starts a song's radio. */
internal const val RADIO_PARAMS = "wAEB"

/** Home arrives in pages (빠른 선곡 is usually on the last); at most this many are requested. */
internal const val HOME_MAX_PAGES = 8
