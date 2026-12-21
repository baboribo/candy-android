@file:OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dev.ema.musicprototype.ui.screens

import dev.ema.musicprototype.ui.icons.AppIcons
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.ExperimentalMaterial3Api
import dev.ema.musicprototype.ui.components.AppChip
import dev.ema.musicprototype.ui.components.AppSwitch
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.ema.musicprototype.R
import dev.ema.musicprototype.ui.components.AppListRow
import dev.ema.musicprototype.ui.components.Segment
import dev.ema.musicprototype.ui.components.description
import dev.ema.musicprototype.ui.components.pageMargin
import dev.ema.musicprototype.ui.components.segment
import dev.ema.musicprototype.ui.navigation.LocalNavigator
import dev.ema.musicprototype.ui.theme.Space

// The parts every settings page is made of.

/** A settings page: large title that collapses, back, and its groups of rows. */
@Composable
internal fun SettingsPage(
    title: String,
    contentPadding: PaddingValues,
    showBack: Boolean = true,
    actions: @Composable () -> Unit = {},
    listTag: String = "settings-list",
    content: LazyListScope.() -> Unit,
) {
    val navigator = LocalNavigator.current
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Column(Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection)) {
        dev.ema.musicprototype.ui.components.AppLargeTopBar(title, scroll,
            backLabel = if (showBack) stringResource(R.string.back) else null,
            onBack = if (showBack) navigator::back else null, actions = actions)
        LazyColumn(Modifier.fillMaxSize().testTag(listTag), contentPadding = PaddingValues(top = Space.s, bottom = contentPadding.calculateBottomPadding())) {
            content()
        }
    }
}

/** A group title above its rows. */
internal fun LazyListScope.groupLabel(@StringRes text: Int) = item {
    Text(
        stringResource(text), style = dev.ema.musicprototype.ui.theme.AppType.label, color = dev.ema.musicprototype.ui.theme.AppColors.textSecondary,
        modifier = Modifier.padding(horizontal = pageMargin, vertical = Space.s),
    )
}

/** Space between groups of rows. */
internal fun LazyListScope.groupGap() = item { Spacer(Modifier.height(Space.xl)) }

/** A short explanation above or below a group. */
internal fun LazyListScope.note(@StringRes text: Int) = item {
    Row(Modifier.padding(horizontal = pageMargin, vertical = Space.s), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
        Icon(AppIcons.Info, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A row that opens a page under this one. */
@Composable
internal fun LinkRow(icon: ImageVector, title: String, supporting: String?, segment: Segment = Segment.Single,
    modifier: Modifier = Modifier, onClick: () -> Unit) =
    LinkRow({ Icon(icon, null) }, title, supporting, segment, modifier, onClick)

@Composable
internal fun LinkRow(leading: @Composable () -> Unit, title: String, supporting: String?, segment: Segment = Segment.Single,
    modifier: Modifier = Modifier, onClick: () -> Unit) {
    AppListRow(
        modifier = modifier,
        onClick = onClick,
        horizontalContentPadding = pageMargin,
        verticalContentPadding = Space.m,
        contentGap = Space.l,
        labelGap = Space.xs,
        leadingContent = leading,
        supportingContent = supporting?.let { { Text(it) } },
        trailingContent = { Icon(AppIcons.ChevronRight, null) },
    ) { Text(title) }
}

/** A saved on/off switch; the whole row toggles it. */
@Composable
internal fun SwitchRow(title: String, supporting: String, checked: Boolean, segment: Segment, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    AppListRow(
        checked = checked && enabled,
        onCheckedChange = onChange,
        enabled = enabled,
        horizontalContentPadding = pageMargin,
        verticalContentPadding = Space.m,
        contentGap = Space.l,
        labelGap = Space.xs,
        supportingContent = { Text(supporting) },
        trailingContent = { AppSwitch(checked, onChange, enabled = enabled, clicks = false) },
    ) { Text(title) }
}


/** One choice among a few, as chips under the title. */
@Composable
internal fun <T> ChoiceRow(
    title: String, supporting: String, options: List<Pair<T, String>>, selected: T,
    segment: Segment, enabled: Boolean = true, onSelect: (T) -> Unit,
) {
    AppListRow(
        horizontalContentPadding = pageMargin,
        verticalContentPadding = Space.m,
        contentGap = Space.l,
        labelGap = Space.xs,
        enabled = enabled,
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
                Text(supporting)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s),
                    verticalArrangement = Arrangement.spacedBy(Space.s)) {
                    options.forEach { (value, label) ->
                        AppChip(label, selected = value == selected, onClick = { onSelect(value) }, enabled = enabled)
                    }
                }
            }
        },
    ) { Text(title) }
}
