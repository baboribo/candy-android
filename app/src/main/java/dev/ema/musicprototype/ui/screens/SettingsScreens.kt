@file:OptIn(ExperimentalMaterial3Api::class)

package dev.ema.musicprototype.ui.screens

import dev.ema.musicprototype.ui.icons.AppIcons
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import dev.ema.musicprototype.ui.components.AppDialog
import dev.ema.musicprototype.ui.components.AppTextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import dev.ema.musicprototype.ui.components.AppTextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import dev.ema.musicprototype.R
import dev.ema.musicprototype.app.AccountSession
import dev.ema.musicprototype.app.AppSettings
import dev.ema.musicprototype.app.AudioQuality
import dev.ema.musicprototype.app.SettingsCategory
import dev.ema.musicprototype.domain.Route
import dev.ema.musicprototype.ui.components.AppIconButton
import dev.ema.musicprototype.ui.components.AppListRow
import dev.ema.musicprototype.ui.components.AppOutlineButton
import dev.ema.musicprototype.ui.components.LocalGraph
import dev.ema.musicprototype.ui.components.Segment
import dev.ema.musicprototype.ui.components.SignOutDialog
import dev.ema.musicprototype.ui.components.pageMargin
import dev.ema.musicprototype.ui.components.segmentedGroup
import dev.ema.musicprototype.ui.navigation.LocalNavigator
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.AppType
import dev.ema.musicprototype.ui.theme.LocalWindowLayout
import dev.ema.musicprototype.ui.theme.Radius
import dev.ema.musicprototype.ui.theme.Space
import java.io.File
import kotlinx.coroutines.launch

// 설정: a category list, then one page per category. Wide windows show both at once.

@Composable
fun SettingsScreen(contentPadding: PaddingValues) {
    val selected = LocalGraph.current.settings.settingsCategory.value
    if (LocalWindowLayout.current.usesRail) {
        SettingsSplit(contentPadding, selected, searching = false, showBack = false)
    } else {
        SettingsPage(stringResource(R.string.settings), contentPadding, actions = { SearchAction() }, listTag = "settings-categories") {
            categoryLinks()
            signOutPill()
        }
    }
}

@Composable
fun PlaybackSettingsScreen(contentPadding: PaddingValues) = SettingsPlace(SettingsCategory.PLAYBACK, contentPadding)

@Composable
fun LyricsSettingsScreen(contentPadding: PaddingValues) = SettingsPlace(SettingsCategory.LYRICS, contentPadding)

@Composable
fun DisplaySettingsScreen(contentPadding: PaddingValues) = SettingsPlace(SettingsCategory.DISPLAY, contentPadding)

@Composable
fun AmbientSettingsScreen(contentPadding: PaddingValues) = SettingsPlace(SettingsCategory.AMBIENT, contentPadding)

@Composable
fun StorageSettingsScreen(contentPadding: PaddingValues) = SettingsPlace(SettingsCategory.STORAGE, contentPadding)

@Composable
fun AboutSettingsScreen(contentPadding: PaddingValues) = SettingsPlace(SettingsCategory.ABOUT, contentPadding)

@Composable
fun SettingsSearchScreen(contentPadding: PaddingValues) {
    if (LocalWindowLayout.current.usesRail) {
        SettingsSplit(contentPadding, LocalGraph.current.settings.settingsCategory.value, searching = true, showBack = true)
    } else {
        SearchResults(contentPadding, showBack = true)
    }
}

@Composable
private fun SettingsPlace(category: SettingsCategory, padding: PaddingValues) {
    val settings = LocalGraph.current.settings
    LaunchedEffect(category) { settings.settingsCategory.value = category }
    // A page opened through search/a deep link still has a working rail on wide windows.
    // The route chooses the initial category; subsequent rail clicks choose the current detail.
    if (LocalWindowLayout.current.usesRail)
        SettingsSplit(padding, settings.settingsCategory.value, searching = false, showBack = true)
    else SettingsDetailPage(category, padding, showBack = true)
}

@Composable
private fun SettingsDetailPage(category: SettingsCategory, padding: PaddingValues, showBack: Boolean) {
    // Different categories must not share a LazyListState or a document-picker owner.
    key(category) {
        val body = categoryBody(category)
        SettingsPage(stringResource(category.titleRes), padding, showBack = showBack,
            listTag = "settings-detail-${category.name}", content = body)
    }
}

@Composable
private fun SettingsSplit(
    padding: PaddingValues,
    selected: SettingsCategory,
    searching: Boolean,
    showBack: Boolean,
) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding())) {
        // 320dp is the design list. On a 522dp window the app rail is already there, so the list yields room to the page.
        val list = minOf(RailWidth, maxWidth * 0.42f)
        Row(Modifier.fillMaxSize()) {
            CategoryRail(if (searching) null else selected, list)
            Box(Modifier.weight(1f).fillMaxHeight()) {
                if (searching) SearchResults(PaddingValues(0.dp), showBack = showBack)
                else SettingsDetailPage(selected, PaddingValues(0.dp), showBack = showBack)
            }
        }
    }
}

@Composable
private fun CategoryRail(selected: SettingsCategory?, width: Dp) {
    val graph = LocalGraph.current
    Column(Modifier.width(width).fillMaxHeight()) {
        Row(Modifier.fillMaxWidth().padding(start = Space.s, end = Space.s, top = Space.xl), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.settings), style = AppType.titleM, modifier = Modifier.weight(1f).padding(start = Space.s))
            SearchAction()
        }
        LazyColumn(Modifier.weight(1f).testTag("settings-categories")) { categoryLinks(selected) }
        if (graph.account.state == AccountSession.State.SIGNED_IN) {
            SignOutButton(Modifier.padding(pageMargin))
        }
    }
}

private fun LazyListScope.categoryLinks(selected: SettingsCategory? = null) {
    SettingsCategory.entries.forEach { category ->
        if (category == SettingsCategory.DEV) {
            item("before-dev") {
                Box(Modifier.padding(horizontal = pageMargin, vertical = Space.l).fillMaxWidth().height(1.dp).background(AppColors.lineSubtle))
            }
        }
        item(category.name) {
            val graph = LocalGraph.current
            val navigator = LocalNavigator.current
            val wide = LocalWindowLayout.current.usesRail
            val title = stringResource(category.titleRes)
            val summary = stringResource(category.summaryRes)
            val open = {
                graph.settings.settingsCategory.value = category
                if (!wide) navigator.navigate(category.route)
            }
            if (wide) {
                AppListRow(
                    onClick = open,
                    selected = category == selected,
                    modifier = Modifier.testTag("settings-category-${category.name}").padding(horizontal = pageMargin, vertical = Space.xs).clip(RoundedCornerShape(Radius.l)),
                    horizontalContentPadding = Space.m,
                    verticalContentPadding = Space.m,
                    contentGap = Space.l,
                    labelGap = Space.xs,
                    leadingContent = { Icon(category.icon, null) },
                    supportingContent = { Text(summary) },
                ) { Text(title) }
            } else {
                LinkRow(category.icon, title, summary, modifier = Modifier.testTag("settings-category-${category.name}"), onClick = open)
            }
        }
    }
}

private fun LazyListScope.signOutPill() {
    item {
        val account = LocalGraph.current.account
        if (account.state == AccountSession.State.SIGNED_IN) {
            SignOutButton(Modifier.padding(horizontal = pageMargin, vertical = Space.xl))
        }
    }
}

@Composable
private fun SignOutButton(modifier: Modifier) {
    var confirming by remember { mutableStateOf(false) }
    val account = LocalGraph.current.account
    AppOutlineButton(stringResource(R.string.sign_out), onClick = { confirming = true }, modifier = modifier.fillMaxWidth())
    if (confirming) SignOutDialog(dismiss = { confirming = false }, confirm = {
        confirming = false
        account.signOut()
    })
}

@Composable
private fun SearchAction() {
    val navigator = LocalNavigator.current
    AppIconButton(AppIcons.Search, stringResource(R.string.settings_search), onClick = { navigator.navigate(Route.SettingsSearch) })
}

@Composable
private fun categoryBody(category: SettingsCategory): LazyListScope.() -> Unit = when (category) {
    SettingsCategory.PLAYBACK -> playbackBody()
    SettingsCategory.LYRICS -> lyricsBody()
    SettingsCategory.DISPLAY -> displayBody()
    SettingsCategory.AMBIENT -> ambientBody()
    SettingsCategory.STORAGE -> storageBody()
    SettingsCategory.ABOUT -> aboutBody()
    SettingsCategory.DEV -> devBody()
}

private fun playbackBody(): LazyListScope.() -> Unit = {
    item {
        val graph = LocalGraph.current
        val quality = graph.settings.audioQuality
        ChoiceRow(
            stringResource(R.string.settings_audio_quality), stringResource(R.string.settings_audio_quality_summary),
            listOf(AudioQuality.HIGH to stringResource(R.string.audio_quality_high), AudioQuality.NORMAL to stringResource(R.string.audio_quality_normal)),
            quality.value, Segment.Single,
        ) { chosen ->
            quality.value = chosen
            graph.engine?.forgetStreams()
        }
    }
}

private fun lyricsBody(): LazyListScope.() -> Unit = {
    groupLabel(R.string.lyrics_group_sources)
    segmentedGroup(
        {
            val graph = LocalGraph.current
            val settings = graph.settings
            val scope = rememberCoroutineScope()
            SwitchRow(stringResource(R.string.lyrics_youtube_music), stringResource(R.string.lyrics_youtube_music_summary), settings.youTubeMusicLyrics.value, it) { on ->
                settings.youTubeMusicLyrics.value = on
                scope.launch { graph.lyrics?.forget() }
            }
        },
        {
            val graph = LocalGraph.current
            val settings = graph.settings
            val scope = rememberCoroutineScope()
            SwitchRow(stringResource(R.string.lyrics_lrclib), stringResource(R.string.lyrics_lrclib_summary), settings.lrclibLyrics.value, it) { on ->
                settings.lrclibLyrics.value = on
                scope.launch { graph.lyrics?.forget() }
            }
        },
    )
    groupGap()
    groupLabel(R.string.lyrics_group_extras)
    segmentedGroup(
        {
            val settings = LocalGraph.current.settings
            SwitchRow(stringResource(R.string.lyrics_extras), stringResource(R.string.lyrics_extras_summary), settings.lyricsExtras.value, it) { on ->
                settings.lyricsExtras.value = on
            }
        },
        {
            val settings = LocalGraph.current.settings
            SwitchRow(
                stringResource(R.string.lyrics_show_readings), stringResource(R.string.lyrics_show_readings_summary),
                settings.showReadings.value, it, enabled = settings.lyricsExtras.value,
            ) { on -> settings.showReadings.value = on }
        },
        {
            val settings = LocalGraph.current.settings
            SwitchRow(
                stringResource(R.string.lyrics_show_translation), stringResource(R.string.lyrics_show_translation_summary),
                settings.showTranslation.value, it, enabled = settings.lyricsExtras.value,
            ) { on -> settings.showTranslation.value = on }
        },
    )
}

private fun displayBody(): LazyListScope.() -> Unit = {
    item {
        val art = LocalGraph.current.settings.artColor
        SwitchRow(stringResource(R.string.settings_art_color), stringResource(R.string.settings_art_color_summary), art.value, Segment.Single) { on ->
            art.value = on
        }
    }
    item {
        val navigator=LocalNavigator.current
        val settings=LocalGraph.current.settings
        val wide=LocalWindowLayout.current.usesRail
        LinkRow(AppIcons.Monitor,stringResource(R.string.settings_ambient),stringResource(R.string.settings_ambient_summary),
            modifier=Modifier.testTag("settings-display-ambient")) {
            settings.settingsCategory.value=SettingsCategory.AMBIENT
            if(!wide) navigator.navigate(Route.AmbientSettings)
        }
    }
    note(R.string.settings_motion_note)
}

private fun storageBody(): LazyListScope.() -> Unit = { note(R.string.settings_storage_note) }

private fun aboutBody(): LazyListScope.() -> Unit = {
    note(R.string.settings_about_note)
    item {
        val assets = LocalContext.current.assets
        val notices = remember(assets) { assets.list("licenses").orEmpty().sorted() }
        androidx.compose.foundation.text.selection.SelectionContainer {
            androidx.compose.foundation.layout.Column {
                notices.forEach { file ->
                    val notice = remember(file, assets) {
                        assets.open("licenses/$file").bufferedReader().use { it.readText() }
                    }
                    Text(file, style = AppType.titleM, modifier = Modifier.padding(pageMargin))
                    Text(notice, style = AppType.body, color = AppColors.textSecondary,
                        modifier = Modifier.padding(horizontal = pageMargin))
                }
            }
        }
    }
}

private fun devBody(): LazyListScope.() -> Unit = {
    segmentedGroup(
        {
            val graph = LocalGraph.current
            val settings = graph.settings
            SwitchRow(stringResource(R.string.dev_mock_clock), stringResource(R.string.dev_mock_clock_summary), settings.mockPlaybackClock.value, it) { on ->
                settings.mockPlaybackClock.value = on
                graph.player.mockClock = on
            }
        },
        {
            val settings = LocalGraph.current.settings
            SwitchRow(stringResource(R.string.dev_sample_data), stringResource(R.string.dev_sample_data_summary), settings.sampleData.value, it) { on ->
                settings.sampleData.value = on
            }
        },
    )
    groupGap()
    segmentedGroup(
        {
            val graph = LocalGraph.current
            val settings = graph.settings
            SwitchRow(stringResource(R.string.dev_record_log), stringResource(R.string.dev_record_log_summary), settings.recordPlaybackLog.value, it) { on ->
                settings.recordPlaybackLog.value = on
                if (on) graph.events.startRecording() else graph.events.stopRecording()
            }
        },
        {
            val graph = LocalGraph.current
            val context = LocalContext.current
            val file = remember(graph.settings.recordPlaybackLog.value) { graph.events.latestFile() }
            LinkRow(AppIcons.Share, stringResource(R.string.dev_share_log), file?.name ?: stringResource(R.string.dev_share_log_none), it) {
                if (file != null) shareLog(context, file)
            }
        },
        {
            val settings = LocalGraph.current.settings
            SwitchRow(stringResource(R.string.dev_playback_overlay), stringResource(R.string.dev_playback_overlay_summary), settings.playbackOverlay.value, it) { on ->
                settings.playbackOverlay.value = on
            }
        },
        {
            val settings = LocalGraph.current.settings
            SwitchRow(stringResource(R.string.dev_playback_timeline), stringResource(R.string.dev_playback_timeline_summary), settings.playbackTimeline.value, it) { on ->
                settings.playbackTimeline.value = on
            }
        },
    )
    groupGap()
    item {
        var showingShape by remember { mutableStateOf(false) }
        val graph = LocalGraph.current
        val scope = rememberCoroutineScope()
        LinkRow(AppIcons.Braces, stringResource(R.string.dev_response_shape), stringResource(R.string.dev_response_shape_summary)) { showingShape = true }
        if (showingShape) ResponseShapeDialog(graph.accountMenuShape(), reload = { scope.launch { graph.account.loadProfile() } }) { showingShape = false }
    }
}

/** Switches for working on the app itself. Visible in release builds. */
@Composable
fun DeveloperFlagsScreen(contentPadding: PaddingValues) = SettingsPlace(SettingsCategory.DEV, contentPadding)

/** Opens the share sheet with [file] (through the app's FileProvider; read-only, for that share). */
private fun shareLog(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.logs", file)
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, file.name))
}

/**
 * The key paths of the last `account/account_menu` response, without values, to check its shape
 * on a real account. Selectable, so it can be copied.
 */
@Composable
private fun ResponseShapeDialog(shape: List<String>, reload: () -> Unit, close: () -> Unit) {
    AppDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.dev_response_shape)) },
        text = {
            if (shape.isEmpty()) Text(stringResource(R.string.dev_response_shape_empty))
            else SelectionContainer {
                Text(
                    shape.joinToString("\n"), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.heightIn(max = ShapeListHeight).verticalScroll(rememberScrollState()),
                )
            }
        },
        confirmButton = { AppTextButton(stringResource(R.string.close), onClick = close) },
        dismissButton = { AppTextButton(stringResource(R.string.dev_reload), onClick = reload) },
    )
}

private val ShapeListHeight = 400.dp
private val RailWidth = 320.dp

private val SettingsCategory.titleRes: Int
    get() = when (this) {
        SettingsCategory.PLAYBACK -> R.string.settings_playback
        SettingsCategory.LYRICS -> R.string.settings_lyrics
        SettingsCategory.DISPLAY -> R.string.settings_display
        SettingsCategory.AMBIENT -> R.string.settings_ambient
        SettingsCategory.STORAGE -> R.string.settings_storage
        SettingsCategory.ABOUT -> R.string.settings_about
        SettingsCategory.DEV -> R.string.settings_dev
    }

private val SettingsCategory.summaryRes: Int
    get() = when (this) {
        SettingsCategory.PLAYBACK -> R.string.settings_playback_summary
        SettingsCategory.LYRICS -> R.string.settings_lyrics_summary
        SettingsCategory.DISPLAY -> R.string.settings_display_summary
        SettingsCategory.AMBIENT -> R.string.settings_ambient_summary
        SettingsCategory.STORAGE -> R.string.settings_storage_summary
        SettingsCategory.ABOUT -> R.string.settings_about_summary
        SettingsCategory.DEV -> R.string.settings_dev_summary
    }

private val SettingsCategory.icon: ImageVector
    get() = when (this) {
        SettingsCategory.PLAYBACK -> AppIcons.Play
        SettingsCategory.LYRICS -> AppIcons.Lyrics
        SettingsCategory.DISPLAY -> AppIcons.Monitor
        SettingsCategory.AMBIENT -> AppIcons.Monitor
        SettingsCategory.STORAGE -> AppIcons.Download
        SettingsCategory.ABOUT -> AppIcons.Info
        SettingsCategory.DEV -> AppIcons.Code
    }

private val SettingsCategory.route: Route
    get() = when (this) {
        SettingsCategory.PLAYBACK -> Route.PlaybackSettings
        SettingsCategory.LYRICS -> Route.LyricsSettings
        SettingsCategory.DISPLAY -> Route.DisplaySettings
        SettingsCategory.AMBIENT -> Route.AmbientSettings
        SettingsCategory.STORAGE -> Route.StorageSettings
        SettingsCategory.ABOUT -> Route.AboutSettings
        SettingsCategory.DEV -> Route.DeveloperFlags
    }

/** One settings row search can find. [group] is the section under the category, when it has one. */
internal data class SettingRow(val category: String, val group: String?, val title: String, val summary: String, val open: SettingsCategory)

internal fun settingPath(category: String, group: String?): String = if (group.isNullOrBlank()) category else "$category › $group"

/** [query] drawn bold inside [text]. The match keeps the source's own letters. */
internal fun boldMatch(text: String, query: String) = buildAnnotatedString {
    val start = if (query.isBlank()) -1 else text.indexOf(query, ignoreCase = true)
    if (start < 0) {
        append(text)
        return@buildAnnotatedString
    }
    append(text.substring(0, start))
    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = AppColors.textPrimary)) {
        append(text.substring(start, start + query.length))
    }
    append(text.substring(start + query.length))
}

@Composable
private fun settingRows(): List<SettingRow> {
    val playback = stringResource(R.string.settings_playback)
    val lyrics = stringResource(R.string.settings_lyrics)
    val display = stringResource(R.string.settings_display)
    val sources = stringResource(R.string.lyrics_group_sources)
    val extras = stringResource(R.string.lyrics_group_extras)
    return listOf(
        SettingRow(playback, null, stringResource(R.string.settings_audio_quality), stringResource(R.string.settings_audio_quality_summary), SettingsCategory.PLAYBACK),
        SettingRow(lyrics, sources, stringResource(R.string.lyrics_youtube_music), stringResource(R.string.lyrics_youtube_music_summary), SettingsCategory.LYRICS),
        SettingRow(lyrics, sources, stringResource(R.string.lyrics_lrclib), stringResource(R.string.lyrics_lrclib_summary), SettingsCategory.LYRICS),
        SettingRow(lyrics, extras, stringResource(R.string.lyrics_extras), stringResource(R.string.lyrics_extras_summary), SettingsCategory.LYRICS),
        SettingRow(lyrics, extras, stringResource(R.string.lyrics_show_readings), stringResource(R.string.lyrics_show_readings_summary), SettingsCategory.LYRICS),
        SettingRow(lyrics, extras, stringResource(R.string.lyrics_show_translation), stringResource(R.string.lyrics_show_translation_summary), SettingsCategory.LYRICS),
        SettingRow(display, null, stringResource(R.string.settings_art_color), stringResource(R.string.settings_art_color_summary), SettingsCategory.DISPLAY),
        SettingRow(stringResource(R.string.settings_dev), null, stringResource(R.string.dev_mock_clock), stringResource(R.string.dev_mock_clock_summary), SettingsCategory.DEV),
        SettingRow(stringResource(R.string.settings_dev), null, stringResource(R.string.dev_sample_data), stringResource(R.string.dev_sample_data_summary), SettingsCategory.DEV),
        SettingRow(stringResource(R.string.settings_dev), null, stringResource(R.string.dev_record_log), stringResource(R.string.dev_record_log_summary), SettingsCategory.DEV),
        SettingRow(stringResource(R.string.settings_dev), null, stringResource(R.string.dev_share_log), stringResource(R.string.dev_share_log_none), SettingsCategory.DEV),
        SettingRow(stringResource(R.string.settings_dev), null, stringResource(R.string.dev_playback_overlay), stringResource(R.string.dev_playback_overlay_summary), SettingsCategory.DEV),
        SettingRow(stringResource(R.string.settings_dev), null, stringResource(R.string.dev_playback_timeline), stringResource(R.string.dev_playback_timeline_summary), SettingsCategory.DEV),
        SettingRow(stringResource(R.string.settings_dev), null, stringResource(R.string.dev_response_shape), stringResource(R.string.dev_response_shape_summary), SettingsCategory.DEV),
    ) + ambientSearchRows()
}

@Composable
private fun SearchResults(padding: PaddingValues, showBack: Boolean) {
    var query by remember { mutableStateOf("") }
    val rows = settingRows()
    val found = if (query.isBlank()) emptyList() else rows.filter { it.title.contains(query, true) || it.summary.contains(query, true) }
    SettingsPage(stringResource(R.string.settings_search), padding, showBack = showBack) {
        item {
            AppTextField(query, { query = it }, stringResource(R.string.settings_search),
                modifier = Modifier.fillMaxWidth().padding(horizontal = pageMargin), compact = false)

        }
        if (query.isBlank()) item {
            Text(stringResource(R.string.settings_search_empty), style = AppType.body, color = AppColors.textSecondary, modifier = Modifier.padding(pageMargin))
        } else if (found.isEmpty()) item {
            Text(stringResource(R.string.settings_search_none), style = AppType.body, color = AppColors.textSecondary, modifier = Modifier.padding(pageMargin))
        } else found.forEach { row ->
            item("${row.open.name}/${row.group}/${row.title}") {
                val navigator = LocalNavigator.current
                val graph = LocalGraph.current
                AppListRow(
                    onClick = {
                        graph.settings.settingsCategory.value = row.open
                        navigator.navigate(row.open.route)
                    },
                    horizontalContentPadding = pageMargin,
                    verticalContentPadding = Space.m,
                    labelGap = Space.xs,
                    supportingContent = { Text(settingPath(row.category, row.group)) },
                ) { Text(boldMatch(row.title, query), style = AppType.titleS) }
            }
        }
    }
}
