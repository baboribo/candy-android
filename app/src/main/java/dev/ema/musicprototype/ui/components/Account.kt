@file:OptIn(ExperimentalMaterial3Api::class)

package dev.ema.musicprototype.ui.components

import dev.ema.musicprototype.ui.icons.AppIcons
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import dev.ema.musicprototype.R
import dev.ema.musicprototype.app.AccountSession
import dev.ema.musicprototype.domain.Route
import dev.ema.musicprototype.ui.navigation.LocalNavigator
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.AppType
import dev.ema.musicprototype.ui.theme.Radius
import dev.ema.musicprototype.ui.theme.Space

// The account entry: the profile photo in Home's top bar opens a sheet. The sheet header is the
// handle only (no name, no email). Rows: 내 채널 when a link exists, 설정, and 로그아웃.

/** What the sheet header shows when there is no handle yet. */
@Composable
private fun AccountSession.headerLine(): String {
    profile?.handle?.takeIf { it.isNotBlank() }?.let { return it }
    return when (state) {
        AccountSession.State.SIGNED_IN -> profile?.name ?: stringResource(R.string.account_default_name)
        AccountSession.State.SIGNED_OUT -> stringResource(R.string.account_signed_out)
        AccountSession.State.CHECKING -> stringResource(R.string.account_checking)
        AccountSession.State.UNMANAGED -> stringResource(R.string.account_sample)
    }
}

private val AccountSession.fallbackIcon: ImageVector
    get() = if (state == AccountSession.State.SIGNED_OUT) AppIcons.UserX else AppIcons.CircleUser

/** The account's photo in a circle, or the account icon while there is none. */
@Composable
fun ProfileAvatar(account: AccountSession, size: Dp, modifier: Modifier = Modifier) {
    val photo = account.profile?.photo
    if (photo != null) ArtworkImage(photo, CircleShape, modifier.size(size), requestSize = size)
    else Icon(account.fallbackIcon, null, modifier.size(size))
}

/** Confirms signing out of this device. Cancel is secondary; 로그아웃 is primary. */
@Composable
internal fun SignOutDialog(dismiss: () -> Unit, confirm: () -> Unit) {
    AppMessageDialog(
        title = stringResource(R.string.sign_out_confirm), message = stringResource(R.string.sign_out_note),
        confirmLabel = stringResource(R.string.sign_out), onConfirm = confirm, onDismissRequest = dismiss,
        cancelLabel = stringResource(R.string.cancel), kind = AppDialogKind.CONFIRM,
    )
}

/** Home's top-bar entry: the profile photo; opens the account sheet. */
@Composable
fun ProfileButton(account: AccountSession) {
    var open by remember { mutableStateOf(false) }
    AppIconTarget(description = stringResource(R.string.account_and_settings), onClick = { open = true }) {
        ProfileAvatar(account, Space.xxl)
    }
    if (open) AccountSheet(account) { open = false }
}

@Composable
private fun AccountSheet(account: AccountSession, close: () -> Unit) {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    var confirming by remember { mutableStateOf(false) }
    // Text owns its inset; rows own their inset INSIDE the clickable background.
    AppActionSheet(onDismissRequest = close, contentInset = 0.dp) { closing, dismiss ->
        Text(
            account.headerLine(), style = AppType.titleM, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = SheetMetrics.contentPadding).padding(bottom = Space.l),
        )
        if (account.state == AccountSession.State.SIGNED_OUT) {
            Text(
                stringResource(R.string.account_signed_out_hint), style = AppType.bodyS, color = AppColors.textSecondary,
                modifier = Modifier.padding(horizontal = SheetMetrics.contentPadding).padding(bottom = Space.l),
            )
        }
        if (!account.canSignIn) {
            Text(
                stringResource(R.string.account_sample_note), style = AppType.bodyS, color = AppColors.textSecondary,
                modifier = Modifier.padding(horizontal = SheetMetrics.contentPadding).padding(bottom = Space.l),
            )
        }
        val rows = buildList {
            if (account.state == AccountSession.State.SIGNED_OUT && account.canSignIn) {
                add(SheetRow(AppIcons.LogIn, stringResource(R.string.sign_in)) { dismiss { account.presentSignIn() } })
            }
            account.profile?.channelUrl?.let { url ->
                add(SheetRow(AppIcons.SquareUser, stringResource(R.string.my_channel)) {
                    dismiss { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
                })
            }
            add(SheetRow(AppIcons.Settings, stringResource(R.string.settings)) { dismiss { navigator.navigate(Route.Settings) } })
            if (account.state == AccountSession.State.SIGNED_IN) {
                add(SheetRow(AppIcons.LogOut, stringResource(R.string.sign_out), showLink = false) { confirming = true })
            }
        }
        rows.forEach { row ->
            AppSheetActionRow(
                label = row.title, leadingIcon = row.icon,
                trailingIcon = AppIcons.ChevronRight.takeIf { row.showLink },
                minHeight = dev.ema.musicprototype.ui.theme.Size.accountAction,
                enabled = !closing, onClick = row.onClick,
            )
        }
        if (confirming) SignOutDialog(dismiss = { confirming = false }, confirm = {
            confirming = false
            dismiss { account.signOut() }
        })
    }
}

private class SheetRow(val icon: ImageVector, val title: String, val showLink: Boolean = true, val onClick: () -> Unit)
