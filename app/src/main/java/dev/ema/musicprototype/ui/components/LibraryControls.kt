@file:OptIn(ExperimentalMaterial3Api::class)

package dev.ema.musicprototype.ui.components

import dev.ema.musicprototype.ui.icons.AppIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.ema.musicprototype.ui.theme.Space
import androidx.compose.ui.res.stringResource
import dev.ema.musicprototype.R
import dev.ema.musicprototype.app.LibraryActions
import dev.ema.musicprototype.domain.LibraryMembership
import dev.ema.musicprototype.domain.ServiceToggle

// Controls that write to the account (pin, save) and the release/playlist play buttons.

/** "다시 듣기에 고정 / 고정 해제" from the card's own service toggle. */
@Composable
fun PinMenuItem(itemId: String, toggle: ServiceToggle, close: () -> Unit) {
    val actions = LocalGraph.current.actions
    val key = LibraryActions.Key.Pin(itemId)
    val pinned = actions.value(key, toggle.isOn) == true
    AppMenuItem(
        text = { Text(if (pinned) stringResource(R.string.unpin_from_listen_again) else stringResource(R.string.pin_to_listen_again)) },
        leadingIcon = { Icon(AppIcons.Pin, null) },
        enabled = !actions.isWriting(key),
        onClick = {
            close()
            actions.setPinned(itemId, toggle, !pinned)
        },
    )
}

/** Saves a release or playlist to the library on the service. */
@Composable
fun SaveButton(membership: LibraryMembership, modifier: Modifier = Modifier) {
    val actions = LocalGraph.current.actions
    val key = LibraryActions.Key.Save(membership.listId)
    val saved = actions.value(key, membership.isSaved) == true
    AppIconButton(
        if (saved) AppIcons.CircleCheck else AppIcons.CirclePlus,
        stringResource(if (saved) R.string.remove_from_library else R.string.save_to_library),
        onClick = { actions.setSaved(membership, !saved) },
        modifier = modifier,
        enabled = !actions.isWriting(key),
    )
}

/** Shuffle · Play · trailing (save or download), the release/playlist page actions. */
@Composable
fun PlaybackActions(shuffle: () -> Unit, play: () -> Unit, enabled: Boolean, trailing: (@Composable (Modifier) -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = pageMargin),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIconButton(AppIcons.Shuffle, stringResource(R.string.shuffle), onClick = shuffle, enabled = enabled)
        AppButton(stringResource(R.string.play), play, Modifier.weight(1f), enabled = enabled, icon = AppIcons.Play)
        trailing?.invoke(Modifier)
    }
}
