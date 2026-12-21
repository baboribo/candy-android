package dev.ema.musicprototype.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Every spacing value the app uses, on Material's 4 dp grid. Screens take spacing from here
 * (and leave the padding built into Material components alone) instead of writing numbers inline.
 */
object Space {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val xxxl = 48.dp
}

/**
 * Compact is below [WideMinDp] (the folded cover). Medium is the wide layout from [WideMinDp]
 * up to [ExpandedMinDp]: rail, content, and the player side panel. Expanded is [ExpandedMinDp]
 * and up. Cover-screen landscape is not a separate case.
 */
enum class WidthClass { COMPACT, MEDIUM, EXPANDED }

/** Folded cover stays one column. Wide layouts begin at 500dp, including narrow multi-window sizes. */
const val WideMinDp = 500

/** The Fold8 inner screen and wider windows are Expanded. The wide shell starts at [WideMinDp]. */
const val ExpandedMinDp = 840

fun widthClassOf(widthDp: Int): WidthClass = when {
    widthDp >= ExpandedMinDp -> WidthClass.EXPANDED
    widthDp >= WideMinDp -> WidthClass.MEDIUM
    else -> WidthClass.COMPACT
}

/** The layout decisions that follow from the window width. */
@Immutable
data class WindowLayout(val width: WidthClass) {
    /** Page margins: 16 dp on Compact windows, 24 dp from Medium up. */
    val margin: Dp get() = if (width == WidthClass.COMPACT) Space.l else Space.xl

    /** Navigation rail instead of the bottom card. */
    val usesRail: Boolean get() = width != WidthClass.COMPACT

    /** The optional player side panel (lyrics or queue beside the player) on every wide window. */
    val fullFramePlayer: Boolean get() = usesRail
}

val LocalWindowLayout = staticCompositionLocalOf { WindowLayout(WidthClass.COMPACT) }

/** The current window's layout, from its width in dp (not Material's 600dp Medium breakpoint). */
@Composable
fun currentWindowLayout(): WindowLayout = WindowLayout(widthClassOf(LocalConfiguration.current.screenWidthDp))
