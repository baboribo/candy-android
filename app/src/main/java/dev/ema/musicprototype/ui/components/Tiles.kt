@file:OptIn(ExperimentalMaterial3Api::class)

package dev.ema.musicprototype.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextOverflow
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.AppType
import dev.ema.musicprototype.ui.theme.Radius
import dev.ema.musicprototype.ui.theme.Size
import androidx.compose.ui.unit.Dp
import dev.ema.musicprototype.domain.BrowseItem
import dev.ema.musicprototype.domain.ServiceToggle
import dev.ema.musicprototype.ui.navigation.LocalNavigator
import dev.ema.musicprototype.ui.theme.LocalWindowLayout
import dev.ema.musicprototype.ui.theme.Space
import dev.ema.musicprototype.ui.theme.WidthClass

/** Artwork (round for artists) with one or two lines below; the artwork grows into the page it opens. */
@Composable
fun ItemTile(
    item: BrowseItem, width: Dp?, onClick: () -> Unit, modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null, showSubtitle: Boolean = true,
) {
    val sized = if (width != null) Modifier.width(width) else Modifier.fillMaxWidth()
    val corner = if (item.isArtist) Radius.xl else Radius.m
    @OptIn(ExperimentalFoundationApi::class)
    Column(
        modifier.then(sized).combinedClickable(onClick = onClick, onLongClick = onLongClick),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        ArtworkImage(item.artwork, RoundedCornerShape(corner), Modifier.sharedPageArt(item.route).then(sized), requestSize = width ?: Size.shelfArtCompact)
        Text(item.title, style = AppType.titleS, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (showSubtitle && item.subtitle.isNotEmpty()) {
            Text(item.subtitle, style = AppType.bodyS, color = AppColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Opens a page, or starts a song's mix (YouTube Music's tap semantics for shelf items). */
@Composable
fun rememberOpen(): (BrowseItem) -> Unit {
    val navigator = LocalNavigator.current
    val player = LocalGraph.current.player
    return remember(navigator, player) {
        { item -> item.route?.let(navigator::navigate) ?: (item as? BrowseItem.TrackItem)?.let { player.startMix(it.track) } }
    }
}

/** Horizontal shelf; long press offers the service's 다시 듣기 pin when the card has one. */
@Composable
fun Shelf(items: List<BrowseItem>, pins: Map<String, ServiceToggle> = emptyMap()) {
    val open = rememberOpen()
    LazyRow(contentPadding = PaddingValues(horizontal = pageMargin), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
        items(items, key = { it.id }) { item ->
            var menu by remember { mutableStateOf(false) }
            val pin = pins[item.id]
            val wide = LocalWindowLayout.current.width != WidthClass.COMPACT
            Box(Modifier.animateItem()) {
                ItemTile(item, if (wide) Size.shelfArtWide else Size.shelfArtCompact, onClick = { open(item) },
                    onLongClick = pin?.let { { menu = true } })
                pin?.let { toggle ->
                    AppMenu(menu, onDismissRequest = { menu = false }) { PinMenuItem(item.id, toggle) { menu = false } }
                }
            }
        }
    }
}
