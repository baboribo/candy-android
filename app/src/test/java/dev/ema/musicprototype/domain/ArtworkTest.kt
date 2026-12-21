package dev.ema.musicprototype.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ArtworkTest {
    @Test fun googleImagesAreFetchedAtTheAskedSize() {
        assertEquals(
            "https://lh3.googleusercontent.com/abc=w825-h825-l90-rj",
            Artwork.Remote("https://lh3.googleusercontent.com/abc=w544-h544-l90-rj").sized(825),
        )
    }

    @Test fun smallArtworkUsesStableRequestSizes() {
        val cover = Artwork.Remote("https://lh3.googleusercontent.com/abc=w544-h544-l90-rj")
        assertEquals("https://lh3.googleusercontent.com/abc=w160-h160-l90-rj", cover.sizedFor(144))
        assertEquals(cover.sizedFor(144), cover.sizedFor(150))
        assertEquals("https://lh3.googleusercontent.com/abc=w384-h384-l90-rj", cover.sizedFor(320))
        assertEquals(cover.url, cover.sizedFor(0))
        assertEquals(cover.url, cover.sizedFor(1600))
    }

    @Test fun otherImagesStayAsTheyAre() {
        val video = "https://i.ytimg.com/vi/abc/hq720.jpg?sqp=x"
        assertEquals(video, Artwork.Remote(video).sized(825))
        assertEquals(video, Artwork.Remote(video).sizedFor(144))
    }
}
