package dev.ema.musicprototype.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import dev.ema.musicprototype.domain.Track
import dev.ema.musicprototype.ui.theme.Radius
import dev.ema.musicprototype.ui.theme.Size

/** Catalog data adapter. The library owns the actual header geometry. */
@Composable
internal fun AppSheetTrackHeader(track: Track) {
    AppSheetMediaHeader(track.title, track.artist) {
        ArtworkImage(track.artwork, RoundedCornerShape(Radius.s), Modifier.size(Size.rowArt), requestSize = Size.rowArt)
    }
}
