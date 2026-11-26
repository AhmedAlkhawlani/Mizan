package com.maknoon.mizan.ui.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.maknoon.mizan.R
import com.maknoon.mizan.ui.component.AppTopBar
import com.maknoon.mizan.ui.component.AppTopBarRow

/**
 * The fifth destination: everything that configures the app rather than showing a figure.
 *
 * The dashboard's gear used to open the budget editor, which also carried the status-bar badge
 * options — so a screen named "budget" held two unrelated things and there was no way to reach
 * the language or the guide without going through "About". Each row here opens one screen, and
 * the sections that do not exist yet are gathered in a single honest group instead of being
 * scattered as grey rows.
 */
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    onOpenBudget: () -> Unit = {},
    onOpenSmartWindow: () -> Unit = {},
    onOpenBadge: () -> Unit = {},
    onOpenLanguage: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onOpenHelp: () -> Unit = {},
) {
    Column(modifier = modifier.fillMaxSize()) {
        AppTopBar {
            AppTopBarRow {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = stringResource(R.string.settings_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "guard") {
                SettingsGroup(title = stringResource(R.string.settings_section_guard)) {
                    SettingsRow(
                        icon = R.drawable.ic_shield,
                        title = stringResource(R.string.settings_row_smart_window_title),
                        subtitle = stringResource(R.string.settings_row_smart_window_subtitle),
                        onClick = onOpenSmartWindow,
                    )
                }
            }
            item(key = "budget") {
                SettingsGroup(title = stringResource(R.string.settings_section_budget)) {
                    SettingsRow(
                        icon = R.drawable.ic_cycle,
                        title = stringResource(R.string.settings_row_budget_title),
                        subtitle = stringResource(R.string.settings_row_budget_subtitle),
                        onClick = onOpenBudget,
                    )
                }
            }
            item(key = "display") {
                SettingsGroup(title = stringResource(R.string.settings_section_display)) {
                    SettingsRow(
                        icon = R.drawable.ic_notification_monitor,
                        title = stringResource(R.string.settings_row_badge_title),
                        subtitle = stringResource(R.string.settings_row_badge_subtitle),
                        onClick = onOpenBadge,
                    )
                }
            }
            item(key = "app") {
                SettingsGroup(title = stringResource(R.string.settings_section_app)) {
                    SettingsRow(
                        icon = R.drawable.ic_info,
                        title = stringResource(R.string.settings_row_language_title),
                        subtitle = stringResource(R.string.settings_row_language_subtitle),
                        onClick = onOpenLanguage,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsRow(
                        icon = R.drawable.ic_info,
                        title = stringResource(R.string.settings_row_about_title),
                        subtitle = stringResource(R.string.settings_row_about_subtitle),
                        onClick = onOpenAbout,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsRow(
                        icon = R.drawable.ic_apps,
                        title = stringResource(R.string.settings_row_help_title),
                        subtitle = stringResource(R.string.settings_row_help_subtitle),
                        onClick = onOpenHelp,
                    )
                }
            }
            item(key = "soon") {
                SettingsGroup(title = stringResource(R.string.settings_section_soon)) {
                    SettingsRow(
                        icon = R.drawable.ic_settings,
                        title = stringResource(R.string.settings_row_quiet_title),
                        subtitle = stringResource(R.string.settings_row_quiet_subtitle),
                        onClick = null,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsRow(
                        icon = R.drawable.ic_export,
                        title = stringResource(R.string.settings_row_backup_title),
                        subtitle = stringResource(R.string.settings_row_backup_subtitle),
                        onClick = null,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .semantics { heading() },
        )
        Card(modifier = Modifier.fillMaxWidth()) {
            Column { content() }
        }
    }
}

/**
 * One destination. A null [onClick] means "not yet": the row stays visible and labelled so the
 * roadmap is legible, but it is dimmed, unclickable and announced as coming soon.
 */
@Composable
private fun SettingsRow(
    @DrawableRes icon: Int,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)?,
) {
    val enabled = onClick != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .alpha(if (enabled) 1f else 0.45f)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        if (enabled) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_back),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                // The back arrow points right in RTL; half a turn makes it point the way a
                // "go deeper" chevron should.
                modifier = Modifier
                    .size(16.dp)
                    .rotate(180f),
            )
        } else {
            Text(
                text = stringResource(R.string.settings_soon),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
