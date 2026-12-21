package dev.ema.musicprototype.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.ui.theme.LocalWindowLayout
import dev.ema.musicprototype.ui.theme.Space
import dev.ema.musicprototype.ui.theme.Size

/** Component sizes (spacing lives in [Space]; page margins in the window layout). */
object Metrics {
    /** Alias to the canonical list-row artwork token. */
    val rowArtwork = Size.rowArt
    val shelfTile = 160.dp
    val artistTile = 128.dp
}

/** A content description for screen readers, worded by the caller (a string resource). */
fun Modifier.description(text: String): Modifier = semantics { contentDescription = text }

/** The current page margin (16 dp Compact, 24 dp from Medium up). */
val pageMargin: Dp @Composable get() = LocalWindowLayout.current.margin
