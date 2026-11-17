package com.maknoon.mizan.ui.settings

import android.app.Application
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.maknoon.mizan.R
import com.maknoon.mizan.core.data.settings.MizanSettings
import com.maknoon.mizan.core.data.settings.SpeedBadgeStyle
import com.maknoon.mizan.core.data.settings.StatusBarSpeedMode
import com.maknoon.mizan.core.domain.format.SpeedBadge
import com.maknoon.mizan.monitoring.SpeedIconGenerator
import com.maknoon.mizan.ui.component.AppTopBar
import com.maknoon.mizan.ui.component.AppTopBarRow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Everything about the small figure the notification draws beside the clock.
 *
 * It lives in Settings rather than in the budget editor: none of it has anything to do with a
 * spending cap, and mixing the two made the budget screen look like the app's junk drawer.
 */
@Composable
fun StatusBadgeScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    viewModel: StatusBadgeViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    StatusBadgeContent(
        state = state,
        onBack = onBack,
        onModeChange = viewModel::setMode,
        onShowBytesChange = viewModel::setShowBytes,
        onStyleChange = viewModel::setStyle,
        onBoldChange = viewModel::setBold,
        modifier = modifier,
    )
}

@Composable
internal fun StatusBadgeContent(
    state: StatusBadgeUiState,
    onBack: () -> Unit,
    onModeChange: (StatusBarSpeedMode) -> Unit,
    onShowBytesChange: (Boolean) -> Unit,
    onStyleChange: (SpeedBadgeStyle) -> Unit,
    onBoldChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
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
                        text = stringResource(R.string.settings_badge_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = stringResource(R.string.settings_badge_subtitle),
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
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "badge") {
                StatusBarIconCard(
                    mode = state.mode,
                    showBytes = state.showBytes,
                    style = state.style,
                    bold = state.bold,
                    onModeChange = onModeChange,
                    onShowBytesChange = onShowBytesChange,
                    onStyleChange = onStyleChange,
                    onBoldChange = onBoldChange,
                )
            }
            item(key = "samsung") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_badge_launcher_title),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = stringResource(R.string.settings_badge_launcher_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** One snapshot of the four preferences the badge renderer reads. */
data class StatusBadgeUiState(
    val mode: StatusBarSpeedMode = StatusBarSpeedMode.DOWNLOAD,
    val showBytes: Boolean = false,
    val style: SpeedBadgeStyle = SpeedBadgeStyle.RAISED,
    val bold: Boolean = true,
)

class StatusBadgeViewModel(application: Application) : AndroidViewModel(application) {

    private val settings = MizanSettings(application)

    val uiState: StateFlow<StatusBadgeUiState> = combine(
        settings.statusBarSpeedMode,
        settings.statusBarShowBytes,
        settings.statusBarBadgeStyle,
        settings.statusBarBoldGlyphs,
    ) { mode, showBytes, style, bold ->
        StatusBadgeUiState(mode = mode, showBytes = showBytes, style = style, bold = bold)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = StatusBadgeUiState(),
    )

    fun setMode(mode: StatusBarSpeedMode) {
        viewModelScope.launch { settings.setStatusBarSpeedMode(mode) }
    }

    fun setShowBytes(showBytes: Boolean) {
        viewModelScope.launch { settings.setStatusBarShowBytes(showBytes) }
    }

    fun setStyle(style: SpeedBadgeStyle) {
        viewModelScope.launch { settings.setStatusBarBadgeStyle(style) }
    }

    fun setBold(bold: Boolean) {
        viewModelScope.launch { settings.setStatusBarBoldGlyphs(bold) }
    }
}

@Composable
private fun StatusBarIconCard(
    mode: StatusBarSpeedMode,
    showBytes: Boolean,
    style: SpeedBadgeStyle,
    bold: Boolean,
    onModeChange: (StatusBarSpeedMode) -> Unit,
    onShowBytesChange: (Boolean) -> Unit,
    onStyleChange: (SpeedBadgeStyle) -> Unit,
    onBoldChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_status_icon_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.settings_status_icon_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            StatusBarOption(
                mode = StatusBarSpeedMode.DOWNLOAD,
                label = stringResource(R.string.settings_status_icon_download),
                selected = mode == StatusBarSpeedMode.DOWNLOAD,
                onSelect = onModeChange,
            )
            StatusBarOption(
                mode = StatusBarSpeedMode.UPLOAD,
                label = stringResource(R.string.settings_status_icon_upload),
                selected = mode == StatusBarSpeedMode.UPLOAD,
                onSelect = onModeChange,
            )
            StatusBarOption(
                mode = StatusBarSpeedMode.OFF,
                label = stringResource(R.string.settings_status_icon_off),
                selected = mode == StatusBarSpeedMode.OFF,
                onSelect = onModeChange,
            )
            HorizontalDivider(
                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            Text(
                text = stringResource(R.string.settings_status_icon_style_title),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            SpeedBadgeStyle.entries.forEach { option ->
                BadgeStyleOption(
                    style = option,
                    label = stringResource(option.labelRes),
                    selected = option == style,
                    bold = bold,
                    onSelect = onStyleChange,
                )
            }
            HorizontalDivider(
                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            StatusBarWeightOption(bold = bold, onBoldChange = onBoldChange)
            StatusBarBytesOption(showBytes = showBytes, onShowBytesChange = onShowBytesChange)
        }
    }
}

@Composable
private fun StatusBarWeightOption(
    bold: Boolean,
    onBoldChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = bold,
                role = Role.Switch,
                onClick = { onBoldChange(!bold) },
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.settings_status_icon_weight),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(R.string.settings_status_icon_weight_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = bold, onCheckedChange = null)
    }
}

@Composable
private fun StatusBarBytesOption(
    showBytes: Boolean,
    onShowBytesChange: (Boolean) -> Unit,
) {
    // One selectable row like the radio options above, so TalkBack reads a single switch.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = showBytes,
                role = Role.Switch,
                onClick = { onShowBytesChange(!showBytes) },
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.settings_status_icon_bytes),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(R.string.settings_status_icon_bytes_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = showBytes, onCheckedChange = null)
    }
}

@Composable
private fun StatusBarOption(
    mode: StatusBarSpeedMode,
    label: String,
    selected: Boolean,
    onSelect: (StatusBarSpeedMode) -> Unit,
) {
    // The whole row is the radio target; the button itself has no listener so TalkBack
    // announces one selectable item instead of a row and a control.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = { onSelect(mode) },
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(modifier = Modifier.width(12.dp))
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * The reading every style preview draws. One figure for all three keeps the comparison honest:
 * only the template changes, never the number.
 */
private val PREVIEW_BADGE = SpeedBadge("345", "K")

@Composable
private fun BadgeStyleOption(
    style: SpeedBadgeStyle,
    label: String,
    selected: Boolean,
    bold: Boolean,
    onSelect: (SpeedBadgeStyle) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = { onSelect(style) },
            )
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpeedBadgePreview(style, bold)
        Spacer(modifier = Modifier.width(12.dp))
        RadioButton(selected = selected, onClick = null)
        Spacer(modifier = Modifier.width(12.dp))
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * The badge drawn by the notification's own renderer, so the operator picks the shape they
 * actually see in the bar rather than an approximation of it.
 *
 * 44dp rather than the 28dp slot: the point of the preview is to make bold-versus-thin and
 * bytes-versus-kilobytes visible, which a thumbnail at real size cannot do.
 */
@Composable
private fun SpeedBadgePreview(style: SpeedBadgeStyle, bold: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                val saved = native.save()
                native.scale(
                    size.width / SpeedIconGenerator.CANVAS_SIZE,
                    size.height / SpeedIconGenerator.CANVAS_SIZE,
                )
                SpeedIconGenerator.draw(native, PREVIEW_BADGE, style, bold)
                native.restoreToCount(saved)
            }
        }
    }
}

@get:StringRes
private val SpeedBadgeStyle.labelRes: Int
    get() = when (this) {
        SpeedBadgeStyle.RAISED -> R.string.settings_status_icon_style_raised
        SpeedBadgeStyle.UNDER -> R.string.settings_status_icon_style_under
        SpeedBadgeStyle.UNIFORM -> R.string.settings_status_icon_style_uniform
    }
