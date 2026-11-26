package com.maknoon.mizan.ui.settings

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maknoon.mizan.R
import com.maknoon.mizan.core.data.settings.MizanSettings
import com.maknoon.mizan.core.designsystem.theme.MizanPalette
import com.maknoon.mizan.core.domain.saver.TEMPORARY_DURATIONS_MINUTES
import com.maknoon.mizan.core.platform.usage.UsageAccess
import com.maknoon.mizan.saver.SaverStateHolder
import com.maknoon.mizan.ui.component.AppTopBar
import com.maknoon.mizan.ui.component.AppTopBarRow
import kotlinx.coroutines.launch

/**
 * The smart window's one screen (docs/16 §2, 8.1).
 *
 * Three things live here and nowhere else, because each of them is a decision the operator has to
 * make knowingly:
 *
 * - **The switch.** Turning it on is what asks for `SYSTEM_ALERT_WINDOW`, so the permission is
 *   never requested at install, at boot, or in the background — only from this gesture.
 * - **The two permissions, stated separately.** Drawing over apps is optional (the notification is
 *   the fallback); Usage access is not (without it nothing can be detected at all). Collapsing them
 *   into one card would let the operator think a denied overlay also disabled the feature.
 * - **The duration.** The notification can only afford one temporary action, so the duration behind
 *   it is chosen here and named on the button.
 */
@Composable
fun SmartWindowScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = remember { MizanSettings(context.applicationContext) }
    val enabled by settings.smartWindowEnabled.collectAsStateWithLifecycle(initialValue = false)
    val minutes by settings.smartWindowTemporaryMinutes
        .collectAsStateWithLifecycle(initialValue = TEMPORARY_DURATIONS_MINUTES.first())

    // Both permissions are granted outside the app, so they are re-read on every resume rather
    // than cached: a switch that claims a permission the system has since taken away is a lie.
    var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var usageGranted by remember { mutableStateOf(UsageAccess.isGranted(context)) }
    val guardRunning by SaverStateHolder.state.collectAsStateWithLifecycle()

    val overlayLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        overlayGranted = Settings.canDrawOverlays(context)
    }
    val usageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        usageGranted = UsageAccess.isGranted(context)
    }

    LifecycleResumeEffect(Unit) {
        overlayGranted = Settings.canDrawOverlays(context)
        usageGranted = UsageAccess.isGranted(context)
        onPauseOrDispose { }
    }

    Column(modifier = modifier.fillMaxSize()) {
        AppTopBar {
            AppTopBarRow {
                IconButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.settings_back),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.smart_window_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = stringResource(R.string.smart_window_subtitle),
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "switch") {
                SmartCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = enabled,
                                role = Role.Switch,
                                onValueChange = { wanted ->
                                    scope.launch { settings.setSmartWindowEnabled(wanted) }
                                    // Asked on the gesture that needs it, with the explanation
                                    // already on screen behind the system dialog.
                                    if (wanted && !Settings.canDrawOverlays(context)) {
                                        overlayLauncher.launch(overlaySettingsIntent(context))
                                    }
                                },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.smart_window_toggle_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = stringResource(R.string.smart_window_toggle_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = enabled, onCheckedChange = null)
                    }
                    if (enabled && !guardRunning.active) {
                        Text(
                            text = stringResource(R.string.smart_window_needs_guard),
                            style = MaterialTheme.typography.bodySmall,
                            color = MizanPalette.Warning,
                        )
                    }
                }
            }

            item(key = "overlay") {
                PermissionCard(
                    granted = overlayGranted,
                    titleRes = if (overlayGranted) {
                        R.string.smart_window_overlay_granted_title
                    } else {
                        R.string.smart_window_overlay_needed_title
                    },
                    bodyRes = if (overlayGranted) {
                        R.string.smart_window_overlay_granted_body
                    } else {
                        R.string.smart_window_overlay_needed_body
                    },
                    actionRes = R.string.smart_window_overlay_action,
                    onAction = { overlayLauncher.launch(overlaySettingsIntent(context)) },
                )
            }

            item(key = "usage") {
                PermissionCard(
                    granted = usageGranted,
                    titleRes = if (usageGranted) {
                        R.string.smart_window_usage_granted
                    } else {
                        R.string.smart_window_usage_needed_title
                    },
                    bodyRes = if (usageGranted) {
                        R.string.smart_window_usage_granted_body
                    } else {
                        R.string.smart_window_usage_needed_body
                    },
                    actionRes = R.string.smart_window_usage_action,
                    onAction = { usageLauncher.launch(UsageAccess.settingsIntent()) },
                )
            }

            item(key = "duration") {
                SmartCard {
                    Text(
                        text = stringResource(R.string.smart_window_duration_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = stringResource(R.string.smart_window_duration_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TEMPORARY_DURATIONS_MINUTES.forEach { option ->
                            FilterChip(
                                selected = option == minutes,
                                onClick = {
                                    scope.launch { settings.setSmartWindowTemporaryMinutes(option) }
                                },
                                label = {
                                    Text(text = stringResource(R.string.smart_window_minutes, option))
                                },
                            )
                        }
                    }
                }
            }

            item(key = "privacy") {
                SmartCard {
                    Text(
                        text = stringResource(R.string.smart_window_privacy_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MizanPalette.Guard,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = stringResource(R.string.smart_window_privacy_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** The system's own draw-over-apps page, scoped to this package where the OEM honours it. */
private fun overlaySettingsIntent(context: Context): Intent =
    Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        "package:${context.packageName}".toUri(),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

@Composable
private fun SmartCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

/**
 * One permission, with its own consequence.
 *
 * A granted permission keeps the button: revoking it from the system is the operator's right, and
 * the page is where they would go to do it.
 */
@Composable
private fun PermissionCard(
    granted: Boolean,
    @StringRes titleRes: Int,
    @StringRes bodyRes: Int,
    @StringRes actionRes: Int,
    onAction: () -> Unit,
) {
    SmartCard {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(
                    if (granted) R.drawable.ic_check_circle else R.drawable.ic_info,
                ),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = if (granted) MizanPalette.Guard else MizanPalette.Warning,
            )
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
        }
        Text(
            text = stringResource(bodyRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!granted) {
            Button(
                onClick = onAction,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(text = stringResource(actionRes))
            }
        }
    }
}
