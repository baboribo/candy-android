package dev.ema.musicprototype.ui.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.R
import dev.ema.musicprototype.domain.Route
import dev.ema.musicprototype.domain.ServiceLinks
import dev.ema.musicprototype.playback.PlayerModel
import dev.ema.musicprototype.ui.LocalSnackbarHost
import dev.ema.musicprototype.ui.components.addQueueTrack
import dev.ema.musicprototype.ui.components.AppSheetStack
import dev.ema.musicprototype.ui.components.AppInlineStatus
import dev.ema.musicprototype.ui.components.AppInlineLayout
import dev.ema.musicprototype.ui.AppSnackbarKind
import dev.ema.musicprototype.ui.showAppSnackbar
import kotlinx.coroutines.launch
import dev.ema.musicprototype.ui.components.AppSheetActionRow
import dev.ema.musicprototype.ui.components.AppSheetSwitchRow
import dev.ema.musicprototype.ui.components.AppSheetChoiceRow
import dev.ema.musicprototype.ui.components.AppSheetTrackHeader
import dev.ema.musicprototype.ui.components.SheetTrackLinks
import dev.ema.musicprototype.ui.components.SheetMetrics
import dev.ema.musicprototype.ui.components.AppIconButton
import dev.ema.musicprototype.ui.components.AppProgress
import dev.ema.musicprototype.ui.components.AppSwitch
import dev.ema.musicprototype.ui.components.ArtworkImage
import dev.ema.musicprototype.ui.components.LocalGraph
import dev.ema.musicprototype.ui.icons.AppIcons
import dev.ema.musicprototype.ui.navigation.LocalNavigator
import dev.ema.musicprototype.ui.theme.*

internal enum class PlayerMenuPage { ROOT, LYRICS, QUALITY }

/** One modal window, shared grip and a stack of pages; outside always closes, back pops. */
@Composable
internal fun PlayerMenuSheet(
    player: PlayerModel,
    session: PlayerLyricsSession,
    page: PlayerMenuPage,
    navigate: (PlayerMenuPage) -> Unit,
    close: () -> Unit,
    openSleepTimer: (() -> Unit)? = null,
) {
    val track = player.currentTrack ?: return
    val entryId = player.currentItem?.id
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val graph = LocalGraph.current
    val settings = graph.settings
    val snacks = LocalSnackbarHost.current
    val latestSession by rememberUpdatedState(session)
    val wide = LocalWindowLayout.current.fullFramePlayer
    // An event already queued for a disappearing sheet must never target the next song.
    fun current() = player.currentItem?.id == entryId && player.currentTrack?.id == track.id
    PlayerSheetStack(page, navigate, close, wide) { shown, dismiss ->
        fun action(block: () -> Unit) {
            // Wait for the sheet to reach Hidden before running navigation, sharing or playback.
            // If the current song changes during that animation, drop the old action.
            if (current() && shown == page) dismiss { if (current()) block() }
        }
        when (shown) {
            PlayerMenuPage.ROOT -> {
                AppSheetTrackHeader(track)
                if (player.playsVideo) AppSheetActionRow(
                    videoQualityLabel(player), AppIcons.Monitor, trailingIcon = AppIcons.ChevronRight,
                ) { if (current() && player.playsVideo) navigate(PlayerMenuPage.QUALITY) }
                AppSheetActionRow(stringResource(R.string.lyrics), AppIcons.Lyrics, trailingIcon = AppIcons.ChevronRight) {
                    if (current() && page == PlayerMenuPage.ROOT) navigate(PlayerMenuPage.LYRICS)
                }
                if(openSleepTimer != null) AppSheetActionRow(
                    stringResource(R.string.sleep_timer), AppIcons.Timer, trailingIcon=AppIcons.ChevronRight,
                ) { action(openSleepTimer) }
                AppSheetActionRow(stringResource(R.string.queue_add_next), AppIcons.ListStart,
                    enabled = player.canAddToQueue && track.isPlayable) {
                    action { addQueueTrack(graph, snacks, context, track, PlayerModel.QueuePlacement.NEXT) }
                }
                AppSheetActionRow(stringResource(R.string.queue_add_end), AppIcons.ListEnd,
                    enabled = player.canAddToQueue && track.isPlayable) {
                    action { addQueueTrack(graph, snacks, context, track, PlayerModel.QueuePlacement.END) }
                }
                val liked = player.currentTrackLikeState
                AppSheetActionRow(
                    stringResource(if (liked == true) R.string.unlike else R.string.liked),
                    if (liked == true) AppIcons.HeartFilled else AppIcons.Heart,
                    enabled = !player.isCurrentTrackLikeWriting,
                    modifier = Modifier.semantics { if (liked == null) contentDescription = context.getString(R.string.liked_unknown) },
                ) { action(player::toggleFavorite) }
                AppSheetActionRow(stringResource(R.string.start_mix), AppIcons.Radio, enabled = track.isPlayable) { action { player.startRadio(track) } }
                AppSheetActionRow(stringResource(R.string.share), AppIcons.Share) {
                    action {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, ServiceLinks.song(track.id))
                        context.startActivity(Intent.createChooser(send, null))
                    }
                }
                SheetTrackLinks(track, showAlbum = true, dismiss = ::action)
            }
            PlayerMenuPage.LYRICS -> LyricsSettingsContent(session, canAct = { current() && page == PlayerMenuPage.LYRICS }) { text ->
                val generation = session.request
                action {
                    // Hiding the sheet is asynchronous. Never publish text captured before
                    // a reconnect/retry, a new query, or a changed validated document.
                    val stillValid = latestSession === session && session.request == generation &&
                        (session.visibleFound as? Found.Some)?.lyrics?.copyableText(settings.showTranslation.value) == text
                    if (stillValid) context.getSystemService(ClipboardManager::class.java)?.let { clipboard ->
                        clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.lyrics), text))
                        graph.scope.launch {
                            // Informational feedback must not discard an actionable queue Undo.
                            snacks.showAppSnackbar(context.getString(R.string.lyrics_copied), AppSnackbarKind.SUCCESS)
                        }
                    }
                }
            }
            PlayerMenuPage.QUALITY -> if (player.playsVideo) {
                VideoQualityOptions(player.videoQualities, player.videoHeight, player.chosenVideoHeight) { height ->
                    if (page == PlayerMenuPage.QUALITY && player.playsVideo && (height == null || height in player.videoQualities)) action { player.setVideoQuality(height) }
                }
            }
        }
    }
}

/** Source handoff sheet: cover full width, wide 440dp centered / 24dp bottom.
 * Use the same native modal sheet mechanism as AppSheet, not a dialog styled to look like one.
 * Its drag anchors, nested scrolling, scrim and window modality own the vertical transition.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerSheetStack(
    page: PlayerMenuPage,
    navigate: (PlayerMenuPage) -> Unit,
    close: () -> Unit,
    wide: Boolean,
    content: @Composable (PlayerMenuPage, (() -> Unit) -> Unit) -> Unit,
) {
    AppSheetStack(page, PlayerMenuPage.ROOT, navigate, close, wide, "player-menu-sheet",
        backLabel = stringResource(R.string.back),
        title = { shown -> stringResource(if (shown == PlayerMenuPage.LYRICS) R.string.lyrics else R.string.video_quality) },
        content = content)
}

@Composable
internal fun LyricsSettingsContent(session: PlayerLyricsSession, canAct: () -> Boolean = { true }, copy: (String) -> Unit) {
    val settings = LocalGraph.current.settings
    val found = session.visibleFound
    val lyrics = (found as? Found.Some)?.lyrics
    @Composable fun Note(label: String, busy: Boolean = false) {
        AppInlineStatus(label, layout = AppInlineLayout.SHEET, loading = busy)
    }
    when (found) {
        is Found.Looking -> Note(stringResource(R.string.lyrics_looking), true)
        Found.None -> Note(stringResource(R.string.lyrics_none))
        Found.Failed -> {
            Note(stringResource(R.string.lyrics_failed))
            AppSheetActionRow(stringResource(R.string.retry), AppIcons.RefreshCw, onClick = { if (canAct()) session.retry() })
        }
        is Found.Some -> {
            if (found.lyrics.aiBlocked) Note(stringResource(R.string.lyrics_ai_blocked))
            when (session.making) {
                Making.YES -> Note(stringResource(R.string.lyrics_ai_working_detail), true)
                Making.FAILED -> {
                    Note(stringResource(R.string.lyrics_ai_failed_detail))
                    AppSheetActionRow(stringResource(R.string.retry), AppIcons.RefreshCw, onClick = { if (canAct()) session.retry() })
                }
                Making.NO -> Unit
            }
        }
    }
    AppSheetSwitchRow(stringResource(R.string.player_lyrics_readings), settings.showReadings.value, lyrics?.canShowReadings() == true) {
        if (canAct() && (session.visibleFound as? Found.Some)?.lyrics?.canShowReadings() == true) settings.showReadings.value = it
    }
    AppSheetSwitchRow(stringResource(R.string.player_lyrics_translation), settings.showTranslation.value, lyrics?.canShowTranslation() == true) {
        if (canAct() && (session.visibleFound as? Found.Some)?.lyrics?.canShowTranslation() == true) settings.showTranslation.value = it
    }
    Box(Modifier.fillMaxWidth().padding(horizontal = SheetMetrics.contentPadding, vertical = Space.s).height(1.dp).background(AppColors.lineSubtle))
    AppSheetActionRow(stringResource(R.string.copy_lyrics), AppIcons.Copy, enabled = lyrics != null && lyrics.copyableText(settings.showTranslation.value).isNotBlank()) {
        // Re-read the current validated result at click time (a reconnect/retry can invalidate it).
        if (canAct()) (session.visibleFound as? Found.Some)?.lyrics?.copyableText(settings.showTranslation.value)?.takeIf { it.isNotBlank() }?.let(copy)
    }
}

@Composable
internal fun VideoQualityOptions(available: List<Int>, playing: Int?, chosen: Int?, select: (Int?) -> Unit) {
    Column(Modifier.selectableGroup()) {
        @Composable fun Option(label: String, height: Int?) {
            AppSheetChoiceRow(label, chosen == height) { select(height) }
        }
        Option(if (playing == null) stringResource(R.string.video_quality_auto) else stringResource(R.string.video_quality_auto_playing, playing), null)
        for (height in available.distinct()) Option(stringResource(R.string.video_quality_height, height), height)
    }
}
