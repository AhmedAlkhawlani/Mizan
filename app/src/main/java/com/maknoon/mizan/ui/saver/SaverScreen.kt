package com.maknoon.mizan.ui.saver

import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.maknoon.mizan.R
import com.maknoon.mizan.core.designsystem.theme.MizanPalette
import com.maknoon.mizan.core.designsystem.theme.MizanTheme
import com.maknoon.mizan.core.designsystem.theme.statusColors
import com.maknoon.mizan.core.domain.format.ByteFormatter
import com.maknoon.mizan.core.domain.format.isolateLtr
import com.maknoon.mizan.core.domain.format.isolateFirstStrong
import com.maknoon.mizan.core.domain.network.NetworkTransport
import com.maknoon.mizan.core.domain.network.ResolvedNetwork
import com.maknoon.mizan.core.domain.saver.FirewallList
import com.maknoon.mizan.core.domain.saver.BlockedTrafficSnapshot
import com.maknoon.mizan.core.domain.usage.GuardFilter
import com.maknoon.mizan.core.domain.usage.GuardSort
import com.maknoon.mizan.saver.OtherVpnDetector
import com.maknoon.mizan.saver.SaverFailure
import com.maknoon.mizan.saver.SaverPause
import com.maknoon.mizan.ui.apps.AppIcon
import com.maknoon.mizan.ui.component.AppTopBar
import java.util.LinkedHashSet

/**
 * The Guard section (docs/04), styled after the concept board's third phone.
 *
 * Consent is a system concept and stays in the composable; the blocklist and the tunnel state
 * live in [SaverViewModel] and [com.maknoon.mizan.saver.SaverStateHolder]. The screen never
 * claims protection is active unless the service reports an established tunnel, and the traffic
 * card only shows what the tunnel actually dropped.
 *
 * The section draws its own header — shield, title and enable switch — because the app-wide
 * chrome is now the concept board's dark palette, so nothing else needs to be scoped here.
 */
@Composable
fun SaverScreen(
    modifier: Modifier = Modifier,
    viewModel: SaverViewModel = viewModel(),
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var consentGranted by remember { mutableStateOf(VpnService.prepare(context) == null) }
    var pendingEnable by rememberSaveable { mutableStateOf(false) }
    var consentRefused by rememberSaveable { mutableStateOf(false) }
    // Taking the only VPN slot from another app is a decision, never a side effect.
    var vpnConflict by rememberSaveable { mutableStateOf(false) }

    val consentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        // The system is the authority, not the result code alone: re-check after the dialog.
        val granted = VpnService.prepare(context) == null
        consentGranted = granted
        consentRefused = !granted
        if (granted && pendingEnable) {
            pendingEnable = false
            viewModel.setEnabled(true)
        } else if (!granted) {
            pendingEnable = false
        }
    }

    val launchConsent: () -> Unit = {
        consentRefused = false
        val consentIntent = VpnService.prepare(context)
        if (consentIntent == null) {
            consentGranted = true
            if (pendingEnable) {
                pendingEnable = false
                viewModel.setEnabled(true)
            }
        } else {
            consentLauncher.launch(consentIntent)
        }
    }

    // A press on the switch with an empty list still means "turn protection on": once the
    // operator picks an app from the list on this screen, the request is honoured rather than
    // dropped. The empty-list state is the only thing standing between the two.
    LaunchedEffect(pendingEnable, uiState.blockedPackages.isEmpty()) {
        if (!pendingEnable || uiState.blockedPackages.isEmpty()) {
            return@LaunchedEffect
        }
        if (!uiState.serviceRunning && OtherVpnDetector.isActive(context)) {
            pendingEnable = false
            vpnConflict = true
            return@LaunchedEffect
        }
        if (consentGranted) {
            pendingEnable = false
            viewModel.setEnabled(true)
        } else {
            launchConsent()
        }
    }

    LifecycleResumeEffect(Unit) {
        val granted = VpnService.prepare(context) == null
        consentGranted = granted
        if (granted && pendingEnable) {
            pendingEnable = false
            viewModel.setEnabled(true)
        }
        viewModel.refreshNetwork()
        onPauseOrDispose { }
    }

    SaverContent(
        uiState = uiState,
        consentGranted = consentGranted,
        consentRefused = consentRefused,
        onRequestConsent = launchConsent,
        onEnabledChange = { enabled ->
            // The switch is never disabled: every press has a visible consequence.
            when (guardToggleAction(enabled, uiState.blockedPackages.size, consentGranted)) {
                GuardToggleAction.STOP -> {
                    pendingEnable = false
                    viewModel.setEnabled(false)
                }

                GuardToggleAction.START -> {
                    pendingEnable = false
                    if (!uiState.serviceRunning && OtherVpnDetector.isActive(context)) {
                        vpnConflict = true
                    } else {
                        viewModel.setEnabled(true)
                    }
                }

                GuardToggleAction.CHOOSE_APPS -> {
                    // The list is on this screen now: remember the intent and let the operator
                    // pick a row, which turns protection on when they do.
                    pendingEnable = true
                }

                GuardToggleAction.REQUEST_CONSENT -> {
                    pendingEnable = true
                    if (!uiState.serviceRunning && OtherVpnDetector.isActive(context)) {
                        vpnConflict = true
                    } else {
                        launchConsent()
                    }
                }
            }
        },
        onAppBlockedChange = viewModel::setAppBlocked,
        onUndoBulkChange = viewModel::undoBulkChange,
        onFilterChange = viewModel::setFilter,
        onSortChange = viewModel::setSort,
        onBlockSelected = viewModel::blockSelected,
        onAllowSelected = viewModel::allowSelected,
        onBlockAllExcept = viewModel::blockAllExcept,
        onListMembershipChange = viewModel::setListMembership,
        onActiveListChange = viewModel::setActiveList,
        onCreateList = viewModel::createList,
        onRenameList = viewModel::renameList,
        onDeleteList = viewModel::deleteList,
        modifier = modifier,
    )

    if (vpnConflict) {
        AlertDialog(
            onDismissRequest = {
                vpnConflict = false
                pendingEnable = false
            },
            title = { Text(text = stringResource(R.string.saver_vpn_conflict_title)) },
            text = { Text(text = stringResource(R.string.saver_vpn_conflict_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        vpnConflict = false
                        if (consentGranted) {
                            pendingEnable = false
                            viewModel.setEnabled(true)
                        } else {
                            pendingEnable = true
                            launchConsent()
                        }
                    },
                ) {
                    Text(text = stringResource(R.string.saver_vpn_conflict_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        vpnConflict = false
                        pendingEnable = false
                    },
                ) {
                    Text(text = stringResource(R.string.saver_vpn_conflict_cancel))
                }
            },
        )
    }
}

@Composable
internal fun SaverContent(
    uiState: SaverUiState,
    consentGranted: Boolean,
    onRequestConsent: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onAppBlockedChange: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    consentRefused: Boolean = false,
    onUndoBulkChange: () -> Unit = {},
    onFilterChange: (GuardFilter) -> Unit = {},
    onSortChange: (GuardSort) -> Unit = {},
    onBlockSelected: (Set<String>) -> Unit = {},
    onAllowSelected: (Set<String>) -> Unit = {},
    onBlockAllExcept: (Set<String>) -> Unit = {},
    onListMembershipChange: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onActiveListChange: (String) -> Unit = {},
    onCreateList: (String) -> Unit = {},
    onRenameList: (String, String) -> Unit = { _, _ -> },
    onDeleteList: (String) -> Unit = {},
) {
    var showCreate by rememberSaveable { mutableStateOf(false) }
    var renamingId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    var managingApp by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var selection by rememberSaveable(
        stateSaver = listSaver(save = { it.toList() }, restore = { it.toSet() }),
    ) { mutableStateOf(emptySet<String>()) }

    // One list, one search, one chip: the dialog that used to duplicate this screen is gone.
    val filtered = remember(uiState.visibleApps, query) {
        val needle = query.trim()
        if (needle.isEmpty()) {
            uiState.visibleApps
        } else {
            uiState.visibleApps.filter { app ->
                app.label.contains(needle, ignoreCase = true) ||
                    app.packageName.contains(needle, ignoreCase = true)
            }
        }
    }
    val visibleNames = remember(filtered) { filtered.mapTo(HashSet()) { it.packageName } }
    val selectionMode = selection.isNotEmpty()
    val allSelected = filtered.isNotEmpty() && filtered.all { it.packageName in selection }

    managingApp?.let { packageName ->
        val app = uiState.apps.firstOrNull { it.packageName == packageName }
        AppListsDialog(
            appLabel = app?.label ?: packageName,
            lists = uiState.lists,
            isMember = { list -> packageName in list.packages },
            onToggle = { list, member -> onListMembershipChange(list.id, packageName, member) },
            onDismiss = { managingApp = null },
        )
    }

    renamingId?.let { id ->
        val list = uiState.lists.firstOrNull { it.id == id }
        if (list != null) {
            RenameListDialog(
                current = list.label(),
                onDismiss = { renamingId = null },
                onRename = { name ->
                    renamingId = null
                    onRenameList(id, name)
                },
            )
        }
    }

    deletingId?.let { id ->
        val list = uiState.lists.firstOrNull { it.id == id }
        if (list != null) {
            AlertDialog(
                onDismissRequest = { deletingId = null },
                title = { Text(text = stringResource(R.string.list_delete_title)) },
                text = {
                    Text(text = stringResource(R.string.list_delete_body, list.label()))
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            deletingId = null
                            onDeleteList(id)
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.list_delete_confirm),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { deletingId = null }) {
                        Text(text = stringResource(R.string.saver_selection_cancel))
                    }
                },
            )
        }
    }

    if (showCreate) {
        CreateListDialog(
            onDismiss = { showCreate = false },
            onCreate = { name ->
                showCreate = false
                onCreateList(name)
            },
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        GuardHeader(
            uiState = uiState,
            consentGranted = consentGranted,
            consentRefused = consentRefused,
            onEnabledChange = onEnabledChange,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                ListBar(
                    lists = uiState.lists,
                    activeId = uiState.activeListId,
                    onSelect = onActiveListChange,
                    onCreate = { showCreate = true },
                )
                // Rename and delete belong to the list you are looking at, and only when it is
                // one you made: the default is the guard's home and cannot be removed.
                val active = uiState.lists.firstOrNull { it.id == uiState.activeListId }
                if (active != null && !active.isDefault) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = { renamingId = active.id }) {
                            Text(text = stringResource(R.string.list_rename))
                        }
                        TextButton(onClick = { deletingId = active.id }) {
                            Text(
                                text = stringResource(R.string.list_delete),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
            item {
                ConsentCard(
                    consentGranted = consentGranted,
                    onRequestConsent = onRequestConsent,
                )
            }
            item { NetworkCard(uiState = uiState) }
            item { TrafficCard(uiState = uiState) }

            if (uiState.appsLoading) {
                item {
                    Text(
                        text = stringResource(R.string.saver_picker_loading),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                item {
                    AppsHeader(
                        blockedCount = uiState.blockedCount,
                        allowedCount = uiState.allowedCount,
                    )
                }
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(text = stringResource(R.string.saver_picker_search)) },
                    )
                }
                item {
                    GuardFilterChips(
                        filter = uiState.filter,
                        onFilterChange = onFilterChange,
                    )
                }
                item { SortLine(sort = uiState.sort, onSortChange = onSortChange) }
                if (selectionMode) {
                    item {
                        SelectionActions(
                            onBlockSelected = {
                                onBlockSelected(selection)
                                selection = emptySet()
                            },
                            onAllowSelected = {
                                onAllowSelected(selection)
                                selection = emptySet()
                            },
                            onBlockAllExcept = {
                                onBlockAllExcept(selection)
                                selection = emptySet()
                            },
                            onSelectAll = {
                                selection = if (allSelected) emptySet() else visibleNames
                            },
                            allSelected = allSelected,
                            count = selection.size,
                            onCancel = { selection = emptySet() },
                        )
                    }
                }
                if (filtered.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            text = stringResource(R.string.saver_list_empty_filter),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(filtered, key = { it.packageName }) { app ->
                    AppRow(
                        app = app,
                        blocked = app.packageName in uiState.blockedPackages,
                        selectionMode = selectionMode,
                        selected = app.packageName in selection,
                        onBlockedChange = onAppBlockedChange,
                        onToggleSelection = {
                            selection = if (app.packageName in selection) {
                                selection - app.packageName
                            } else {
                                selection + app.packageName
                            }
                        },
                        onStartSelection = { selection = setOf(app.packageName) },
                        onManage = { managingApp = app.packageName },
                    )
                }
            }

            // The bar outlives the picker: a bulk change is made in the dialog, and the dialog is
            // usually closed straight after, so the offer has to survive the dismissal.
            uiState.undo?.let { undo ->
                item(key = "undo") { UndoBar(undo = undo, onUndo = onUndoBulkChange) }
            }
            item {
                ExplanationCard(
                    titleRes = R.string.saver_how_title,
                    bodyRes = R.string.saver_how_body,
                )
            }
            item {
                ExplanationCard(
                    titleRes = R.string.saver_privacy_title,
                    bodyRes = R.string.saver_privacy_body,
                )
            }
            item {
                ExplanationCard(
                    titleRes = R.string.saver_limits_title,
                    bodyRes = R.string.saver_limits_body,
                    warn = true,
                )
            }
            item {
                Text(
                    text = stringResource(R.string.saver_revoke_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** A dark, rounded panel with a hairline border, the concept board's `.card` treatment. */
@Composable
private fun GuardCard(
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

/**
 * The Guard header is this screen's top bar (concept board): the shield, the title and the
 * enable switch on one row, the live firewall status and the local-VPN note under them. Nothing
 * else sits above it, so the switch is the first thing the operator reaches.
 */
@Composable
private fun GuardHeader(
    uiState: SaverUiState,
    consentGranted: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    consentRefused: Boolean = false,
) {
    val blockedCount = uiState.blockedPackages.size
    val failure = uiState.failure
    val statusText = when {
        failure != null -> stringResource(failure.messageRes())
        uiState.active -> pluralStringResource(
            R.plurals.saver_active_status,
            uiState.activeBlockedCount,
            uiState.activeBlockedCount,
        )

        // Said before "starting", which would otherwise stay on screen forever: the tunnel is not
        // coming up because another VPN owns the slot, not because it is still connecting.
        uiState.enabled && uiState.anotherVpnActive ->
            stringResource(R.string.saver_status_other_vpn)

        uiState.pause == SaverPause.NO_CONNECTION ->
            stringResource(R.string.saver_status_no_connection)

        uiState.enabled -> stringResource(R.string.saver_status_starting)
        else -> stringResource(R.string.saver_status_stopped)
    }
    val statusColor = when {
        failure != null -> MaterialTheme.colorScheme.error
        uiState.active -> MaterialTheme.statusColors.guard
        uiState.enabled && uiState.anotherVpnActive -> MizanPalette.Warning
        uiState.pause != SaverPause.NONE -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val hintRes = when {
        consentRefused -> R.string.saver_consent_refused
        !consentGranted -> R.string.saver_need_consent
        blockedCount == 0 -> R.string.saver_need_apps
        else -> null
    }

    AppTopBar(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = uiState.enabled,
                    enabled = true,
                    role = Role.Switch,
                    onValueChange = onEnabledChange,
                ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MizanPalette.Guard.copy(alpha = 0.14f))
                    .border(
                        width = 1.dp,
                        color = MizanPalette.Guard.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(14.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_shield),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = MizanPalette.Guard,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.saver_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = stringResource(R.string.saver_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Switch(
                checked = uiState.enabled,
                onCheckedChange = null,
            )
        }
        StatusLine(text = statusText, color = statusColor)
        if (hintRes != null) {
            // The reason a press cannot start the tunnel has to be as visible as the switch:
            // a faint grey line under a live-looking switch reads as a broken button.
            val hintColor =
                if (consentRefused) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.primary
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(hintColor.copy(alpha = 0.10f))
                    .border(1.dp, hintColor.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_info),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = hintColor,
                )
                Text(
                    text = stringResource(hintRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = hintColor,
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.saver_local_vpn_pill),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(999.dp),
                    )
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            )
            Text(
                text = stringResource(R.string.saver_vpn_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ConsentCard(
    consentGranted: Boolean,
    onRequestConsent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GuardCard(modifier = modifier) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(
                    if (consentGranted) R.drawable.ic_check_circle else R.drawable.ic_shield,
                ),
                contentDescription = null,
                modifier = Modifier.size(26.dp),
                tint = MizanPalette.Guard,
            )
            Text(
                text = stringResource(
                    if (consentGranted) {
                        R.string.saver_consent_granted_title
                    } else {
                        R.string.saver_consent_title
                    },
                ),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
        }
        Text(
            text = stringResource(
                if (consentGranted) {
                    R.string.saver_consent_granted_body
                } else {
                    R.string.saver_consent_body
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!consentGranted) {
            Button(
                onClick = onRequestConsent,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(text = stringResource(R.string.saver_consent_action))
            }
        }
    }
}

@Composable
private fun StatusLine(text: String, color: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.10f))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = color,
        )
    }
}

@Composable
private fun NetworkCard(
    uiState: SaverUiState,
    modifier: Modifier = Modifier,
) {
    val network = uiState.network
    GuardCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.saver_network_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            if (network != null && network.connected) {
                TransportPill(transport = network.transport)
            }
        }

        when {
            network == null -> Text(
                text = stringResource(R.string.saver_network_reading),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            !network.connected -> {
                NetworkChip(
                    text = stringResource(R.string.saver_network_disconnected),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                BehaviorLine(
                    text = stringResource(R.string.saver_behavior_disconnected),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            else -> {
                // No metered chip: the list applies whatever the connection is metered or not,
                // so showing "metered" beside a firewall that ignores it only invites the
                // question it used to answer.
                val behavior = when {
                    !uiState.enabled -> R.string.saver_behavior_off
                    else -> R.string.saver_behavior_in_scope
                }
                BehaviorLine(
                    text = stringResource(behavior),
                    // Blocking is the state the operator asked for, so it is not a warning:
                    // amber here read as "something is wrong" while the guard was working.
                    color = if (uiState.enabled) {
                        MaterialTheme.statusColors.guard
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                network.profile?.let { profile ->
                    Text(
                        text = stringResource(R.string.saver_profile_label, profile.name),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (network.roaming) {
                    Text(
                        text = stringResource(R.string.saver_network_roaming),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.statusColors.warning,
                    )
                }
            }
        }
        // No scope control: a list applies on every network, always. The only thing that can
        // stop it is having no connection at all, which the status line above already says.
    }
}

@Composable
private fun TransportPill(transport: NetworkTransport, modifier: Modifier = Modifier) {
    Text(
        text = stringResource(transport.labelRes()),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                shape = RoundedCornerShape(999.dp),
            )
            .padding(horizontal = 9.dp, vertical = 4.dp),
    )
}

@Composable
private fun NetworkChip(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.10f))
            .border(
                width = 1.dp,
                color = color.copy(alpha = 0.28f),
                shape = RoundedCornerShape(999.dp),
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
private fun BehaviorLine(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        modifier = modifier,
    )
}

@Composable
private fun TrafficCard(
    uiState: SaverUiState,
    modifier: Modifier = Modifier,
) {
    val snapshot = uiState.blockedTraffic
    val rows = remember(snapshot, uiState.apps) { trafficRows(snapshot, uiState.apps) }

    GuardCard(modifier = modifier) {
        Text(
            text = stringResource(R.string.saver_traffic_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        if (snapshot.totalPackets == 0L) {
            Text(
                text = stringResource(R.string.saver_traffic_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatBox(
                    label = stringResource(R.string.saver_traffic_packets_label),
                    value = snapshot.totalPackets.toString(),
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f),
                )
                StatBox(
                    label = stringResource(R.string.saver_traffic_bytes_label),
                    value = ByteFormatter.data(snapshot.totalBytes),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
            }
            rows.forEach { row -> TrafficRowItem(row = row) }
            if (snapshot.unknown.packets > 0) {
                TrafficRowItem(
                    row = TrafficRow(
                        packageName = null,
                        label = stringResource(R.string.saver_traffic_unknown),
                        packets = snapshot.unknown.packets,
                        bytes = snapshot.unknown.bytes,
                    ),
                )
            }
        }
    }
}

@Composable
private fun StatBox(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = 0.09f))
            .border(
                width = 1.dp,
                color = color.copy(alpha = 0.20f),
                shape = RoundedCornerShape(14.dp),
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall
                .copy(textDirection = TextDirection.Ltr),
            color = color,
        )
    }
}

private data class TrafficRow(
    val packageName: String?,
    val label: String,
    val packets: Long,
    val bytes: Long,
)

private fun trafficRows(
    snapshot: BlockedTrafficSnapshot,
    apps: List<SaverApp>,
): List<TrafficRow> {
    val labels = apps.associate { it.packageName to it.label }
    return snapshot.perPackage.entries
        .sortedByDescending { it.value.bytes }
        .map { (packageName, count) ->
            TrafficRow(
                packageName = packageName,
                label = labels[packageName] ?: packageName,
                packets = count.packets,
                bytes = count.bytes,
            )
        }
}

@Composable
private fun TrafficRowItem(row: TrafficRow, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.03f))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(12.dp),
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val packageName = row.packageName
        if (packageName != null) {
            AppIcon(packageName = packageName)
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_apps),
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = isolateFirstStrong(row.label),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    R.string.saver_traffic_row,
                    row.packets,
                    ByteFormatter.data(row.bytes),
                ),
                style = MaterialTheme.typography.bodySmall
                    .copy(textDirection = TextDirection.Ltr),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AppsHeader(
    blockedCount: Int,
    allowedCount: Int,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.saver_apps_section_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            Text(
                text = stringResource(
                    R.string.saver_apps_counts,
                    blockedCount,
                    allowedCount,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = stringResource(
                when {
                    blockedCount == 0 -> R.string.saver_apps_empty
                    else -> R.string.saver_apps_allow_note
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRow(
    app: SaverApp,
    blocked: Boolean,
    selectionMode: Boolean,
    selected: Boolean,
    onBlockedChange: (String, Boolean) -> Unit,
    onToggleSelection: () -> Unit,
    onStartSelection: () -> Unit,
    onManage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rowModifier = if (selectionMode) {
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                } else {
                    Color.Transparent
                },
            )
            .toggleable(value = selected, role = Role.Checkbox, onValueChange = { onToggleSelection() })
    } else {
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.03f))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(12.dp),
            )
            .combinedClickable(
                onClick = { onBlockedChange(app.packageName, !blocked) },
                onLongClick = onStartSelection,
            )
    }

    Row(
        modifier = rowModifier
            .heightIn(min = 58.dp)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selectionMode) {
            Checkbox(checked = selected, onCheckedChange = null)
        }
        AppIcon(packageName = app.packageName)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = isolateFirstStrong(app.label),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = app.packageName,
                style = MaterialTheme.typography.bodySmall
                    .copy(textDirection = TextDirection.Ltr),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // Same figure as the picker: the row sits where it does because of it.
        Text(
            text = app.bytesToday?.let { isolateLtr(ByteFormatter.data(it)) }
                ?: stringResource(R.string.saver_app_bytes_unknown),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        StatusTag(blocked = blocked)
        if (!selectionMode) {
            // The second direction: pick which of your lists this app belongs to.
            Text(
                text = "⋯",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onManage)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
            Switch(checked = blocked, onCheckedChange = null)
        }
    }
}

@Composable
private fun StatusTag(
    blocked: Boolean,
    modifier: Modifier = Modifier,
) {
    // "Allowed" is the exceptional state now: it is what the operator deliberately named, so it
    // earns the guard colour. Blocked stays red.
    val color = if (blocked) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.statusColors.guard
    }
    Text(
        text = stringResource(
            if (blocked) R.string.saver_apps_tag_blocked else R.string.saver_apps_tag_allowed,
        ),
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun GuardFilterChips(
    filter: GuardFilter,
    onFilterChange: (GuardFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GuardFilter.entries.forEach { entry ->
            FilterChip(
                selected = filter == entry,
                onClick = { if (filter != entry) onFilterChange(entry) },
                label = { Text(text = stringResource(entry.labelRes())) },
            )
        }
    }
}

@Composable
private fun SortLine(
    sort: GuardSort,
    onSortChange: (GuardSort) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(
                R.string.saver_sort_label,
                stringResource(sort.labelRes()),
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = {
                onSortChange(
                    if (sort == GuardSort.HEAVIEST) GuardSort.NAME else GuardSort.HEAVIEST,
                )
            },
        ) {
            // The button names the order it switches to, not the one in force.
            Text(
                text = stringResource(
                    if (sort == GuardSort.HEAVIEST) {
                        R.string.saver_sort_name
                    } else {
                        R.string.saver_sort_heaviest
                    },
                ),
            )
        }
    }
}

/**
 * Three actions, none of them "select all and block": the safe bulk direction is "block
 * everything except these", which cannot be reached by two stray taps (docs/16 §4).
 */
@Composable
private fun SelectionActions(
    onBlockSelected: () -> Unit,
    onAllowSelected: () -> Unit,
    onBlockAllExcept: () -> Unit,
    onSelectAll: () -> Unit,
    allSelected: Boolean,
    count: Int,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onCancel) {
                Text(
                    text = stringResource(R.string.saver_selection_cancel),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Text(
                text = pluralStringResource(
                    R.plurals.saver_selection_count,
                    count,
                    count,
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
            )
            TextButton(onClick = onSelectAll) {
                Text(
                    text = stringResource(
                        if (allSelected) R.string.saver_selection_clear
                        else R.string.saver_selection_all,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilledTonalButton(
            onClick = onBlockSelected,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp),
        ) {
            Text(
                text = stringResource(R.string.saver_selection_block),
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
            )
        }
        OutlinedButton(
            onClick = onAllowSelected,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp),
        ) {
            Text(
                text = stringResource(R.string.saver_selection_allow),
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
            )
        }
        OutlinedButton(
            onClick = onBlockAllExcept,
            modifier = Modifier
                .weight(1.2f)
                .heightIn(min = 48.dp),
        ) {
            Text(
                text = stringResource(R.string.saver_selection_except),
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
    }
}

@Composable
private fun UndoBar(
    undo: UndoState,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val message = when {
        undo.removed == 0 -> pluralStringResource(
            R.plurals.saver_undo_blocked,
            undo.added,
            undo.added,
        )
        undo.added == 0 -> pluralStringResource(
            R.plurals.saver_undo_allowed,
            undo.removed,
            undo.removed,
        )
        else -> stringResource(R.string.saver_undo_changed, undo.added, undo.removed)
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onUndo) {
                Text(text = stringResource(R.string.saver_undo_action))
            }
        }
    }
}

@Composable
private fun AppPickerRow(
    app: SaverApp,
    checked: Boolean,
    selectionMode: Boolean,
    selected: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onToggleSelection: () -> Unit,
    onStartSelection: () -> Unit,
    onManage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rowModifier = if (selectionMode) {
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                } else {
                    Color.Transparent
                },
            )
            .toggleable(
                value = selected,
                role = Role.Checkbox,
                onValueChange = { onToggleSelection() },
            )
    } else {
        modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { onCheckedChange(!checked) },
                onLongClick = onStartSelection,
            )
    }

    Row(
        modifier = rowModifier
            .heightIn(min = 56.dp)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selectionMode) {
            Checkbox(checked = selected, onCheckedChange = null)
        }
        AppIcon(packageName = app.packageName)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = isolateFirstStrong(app.label),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = app.packageName,
                style = MaterialTheme.typography.bodySmall
                    .copy(textDirection = TextDirection.Ltr),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // Today's figure is why the row sits where it does, so it is shown rather than implied.
        Text(
            text = app.bytesToday?.let { isolateLtr(ByteFormatter.data(it)) }
                ?: stringResource(R.string.saver_app_bytes_unknown),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!selectionMode) {
            Switch(checked = checked, onCheckedChange = null)
        }
    }
}

@Composable
private fun ExplanationCard(
    @StringRes titleRes: Int,
    @StringRes bodyRes: Int,
    modifier: Modifier = Modifier,
    warn: Boolean = false,
) {
    GuardCard(modifier = modifier) {
        Text(
            text = stringResource(titleRes),
            style = MaterialTheme.typography.titleMedium,
            color = if (warn) {
                MaterialTheme.statusColors.warning
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(bodyRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The operator's lists, and the one being enforced.
 *
 * One chip per list plus a "+" that opens the create sheet: nothing here is a fixed template, and
 * the guard always applies the active list on every network.
 */
/**
 * Name plus rule, nothing else.
 *
 * The rule is the one decision a list cannot recover from quietly: "block the listed apps" and
 * "block everything else" are opposites, and a list created with the wrong one blocks the phone's
 * browser instead of a game. The two options are spelled out with the consequence in each.
 */
@Composable
private fun CreateListDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.create_list_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.create_list_name)) },
                )
                // Said once, plainly: a new list starts empty, and an empty allow list blocks
                // every app on the phone. That is the strongest setting, not the weakest.
                Text(
                    text = stringResource(R.string.create_list_rule_allow_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(name) },
                enabled = name.isNotBlank(),
            ) {
                Text(text = stringResource(R.string.create_list_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.saver_selection_cancel))
            }
        },
    )
}

/**
 * Which lists this app belongs to.
 *
 * Tapping a list adds or removes the app there, in place: no navigation, no confirmation. The
 * checkmark reflects membership, not "blocked", because under an allow rule membership means the
 * opposite — the row above already shows the effect.
 */
@Composable
private fun AppListsDialog(
    appLabel: String,
    lists: List<FirewallList>,
    isMember: (FirewallList) -> Boolean,
    onToggle: (FirewallList, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = appLabel) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                lists.forEach { list ->
                    val member = isMember(list)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .toggleable(value = member, role = Role.Checkbox) { onToggle(list, !member) }
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Checkbox(checked = member, onCheckedChange = null)
                        Text(text = list.label(), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.create_list_done))
            }
        },
    )
}

@Composable
private fun RenameListDialog(
    current: String,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.list_rename_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(text = stringResource(R.string.create_list_name)) },
            )
        },
        confirmButton = {
            TextButton(onClick = { onRename(name) }, enabled = name.isNotBlank()) {
                Text(text = stringResource(R.string.list_rename_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.saver_selection_cancel))
            }
        },
    )
}

@Composable
private fun RuleOption(
    selected: Boolean,
    title: String,
    body: String,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .border(
                width = 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                } else {
                    MaterialTheme.colorScheme.outline
                },
                shape = RoundedCornerShape(12.dp),
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ListBar(
    lists: List<FirewallList>,
    activeId: String,
    onSelect: (String) -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        lists.forEach { list ->
            FilterChip(
                selected = list.id == activeId,
                onClick = { if (list.id != activeId) onSelect(list.id) },
                label = { Text(text = list.label()) },
            )
        }
        FilterChip(
            selected = false,
            onClick = onCreate,
            label = { Text(text = stringResource(R.string.list_new)) },
        )
    }
}

@Composable
private fun FirewallList.label(): String =
    if (isDefault) stringResource(R.string.list_default_name) else name

@StringRes
private fun GuardFilter.labelRes(): Int = when (this) {
    GuardFilter.ALL -> R.string.saver_filter_all
    GuardFilter.BLOCKED -> R.string.saver_filter_blocked
    GuardFilter.HEAVIEST -> R.string.saver_filter_heaviest
    GuardFilter.RECENT -> R.string.saver_filter_recent
}

@StringRes
private fun GuardSort.labelRes(): Int = when (this) {
    GuardSort.HEAVIEST -> R.string.saver_sort_heaviest
    GuardSort.NAME -> R.string.saver_sort_name
}

@StringRes
private fun NetworkTransport.labelRes(): Int = when (this) {
    NetworkTransport.WIFI -> R.string.saver_transport_wifi
    NetworkTransport.CELLULAR -> R.string.saver_transport_cellular
    NetworkTransport.ETHERNET -> R.string.saver_transport_ethernet
    NetworkTransport.VPN -> R.string.saver_transport_vpn
    NetworkTransport.OTHER -> R.string.saver_transport_other
}

@StringRes
private fun SaverFailure.messageRes(): Int = when (this) {
    SaverFailure.CONSENT_MISSING -> R.string.saver_failure_consent
    SaverFailure.NO_APPS -> R.string.saver_failure_no_apps
    SaverFailure.ESTABLISH_FAILED -> R.string.saver_failure_establish
    SaverFailure.REVOKED -> R.string.saver_failure_revoked
}

@Preview(name = "Guard — consent needed", locale = "ar", showBackground = true)
@Composable
private fun SaverConsentPreview() {
    MizanTheme(darkTheme = true, dynamicColor = false) {
        SaverContent(
            uiState = SaverUiState(
                network = ResolvedNetwork(
                    connected = true,
                    transport = NetworkTransport.WIFI,
                    metered = true,
                    roaming = false,
                    profile = null,
                ),
            ),
            consentGranted = false,
            onRequestConsent = {},
            onEnabledChange = {},
            onAppBlockedChange = { _, _ -> },
        )
    }
}

@Preview(name = "Guard — active", locale = "ar", showBackground = true)
@Composable
private fun SaverActivePreview() {
    val apps = listOf(
        SaverApp(packageName = "com.example.video", label = "تطبيق فيديو"),
        SaverApp(packageName = "com.example.social", label = "شبكة اجتماعية"),
    )
    val blocked = apps.mapTo(LinkedHashSet()) { it.packageName }
    MizanTheme(darkTheme = true, dynamicColor = false) {
        SaverContent(
            uiState = SaverUiState(
                enabled = true,
                blockedPackages = blocked,
                apps = apps,
                appsLoading = false,
                serviceRunning = true,
                active = true,
                activeBlockedCount = blocked.size,
                network = ResolvedNetwork(
                    connected = true,
                    transport = NetworkTransport.WIFI,
                    metered = true,
                    roaming = false,
                    profile = null,
                ),
                blockedTraffic = BlockedTrafficSnapshot(
                    perPackage = mapOf(
                        "com.example.video" to com.maknoon.mizan.core.domain.saver.TrafficCount(
                            packets = 82,
                            bytes = 5_518,
                        ),
                    ),
                    unknown = com.maknoon.mizan.core.domain.saver.TrafficCount(
                        packets = 3,
                        bytes = 210,
                    ),
                ),
            ),
            consentGranted = true,
            onRequestConsent = {},
            onEnabledChange = {},
            onAppBlockedChange = { _, _ -> },
        )
    }
}
