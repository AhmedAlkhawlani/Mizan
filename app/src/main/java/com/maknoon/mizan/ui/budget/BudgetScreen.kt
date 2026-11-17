package com.maknoon.mizan.ui.budget

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.maknoon.mizan.R
import com.maknoon.mizan.core.designsystem.theme.MizanTheme
import com.maknoon.mizan.ui.component.AppTopBar
import com.maknoon.mizan.ui.component.AppTopBarRow
import com.maknoon.mizan.ui.component.BudgetLimitField
import com.maknoon.mizan.ui.component.CycleStartDayStepper

/**
 * The device budget and cycle editor (docs/04, settings): a daily cap, a monthly cap that
 * follows the billing cycle, and the cycle's start day.
 *
 * It is reached from the dashboard header, so it carries its own back affordance and title.
 */
@Composable
fun BudgetScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
) {
    val application = LocalContext.current.applicationContext as Application
    val viewModel: BudgetViewModel = viewModel(factory = BudgetViewModel.factory(application))
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    BudgetContent(
        uiState = uiState,
        onDailyLimitChange = { viewModel.onDailyLimitChange(it, uiState.daily.unit) },
        onDailyEnabledChange = viewModel::onDailyEnabledChange,
        onDailyUnitChange = viewModel::onDailyUnitChange,
        onMonthlyLimitChange = { viewModel.onMonthlyLimitChange(it, uiState.monthly.unit) },
        onMonthlyEnabledChange = viewModel::onMonthlyEnabledChange,
        onMonthlyUnitChange = viewModel::onMonthlyUnitChange,
        onCycleStartDayChange = viewModel::setCycleStartDay,
        onBack = onBack,
        modifier = modifier,
    )
}

@Composable
internal fun BudgetContent(
    uiState: BudgetUiState,
    onDailyLimitChange: (String) -> Unit,
    onDailyEnabledChange: (Boolean) -> Unit,
    onDailyUnitChange: (BudgetUnit) -> Unit,
    onMonthlyLimitChange: (String) -> Unit,
    onMonthlyEnabledChange: (Boolean) -> Unit,
    onMonthlyUnitChange: (BudgetUnit) -> Unit,
    onCycleStartDayChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
) {
    Column(modifier = modifier.fillMaxSize()) {
        AppTopBar {
            AppTopBarRow {
                IconButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.budget_back),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.budget_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = stringResource(R.string.budget_subtitle),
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
            item(key = "daily") {
                BudgetCard(
                    title = stringResource(R.string.budget_daily_title),
                    field = uiState.daily,
                    onLimitChange = onDailyLimitChange,
                    onEnabledChange = onDailyEnabledChange,
                    onUnitChange = onDailyUnitChange,
                )
            }
            item(key = "monthly") {
                BudgetCard(
                    title = stringResource(R.string.budget_monthly_title),
                    field = uiState.monthly,
                    onLimitChange = onMonthlyLimitChange,
                    onEnabledChange = onMonthlyEnabledChange,
                    onUnitChange = onMonthlyUnitChange,
                )
            }
            item(key = "cycle") {
                CycleCard(cycleStartDay = uiState.cycleStartDay, onCycleStartDayChange = onCycleStartDayChange)
            }
        }
    }
}

@Composable
private fun BudgetCard(
    title: String,
    field: BudgetFieldUi,
    onLimitChange: (String) -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onUnitChange: (BudgetUnit) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
            )
            BudgetLimitField(
                text = field.text,
                enabled = field.enabled,
                error = field.error,
                unit = field.unit,
                onTextChange = onLimitChange,
                onEnabledChange = onEnabledChange,
                onUnitChange = onUnitChange,
            )
        }
    }
}

@Composable
private fun CycleCard(
    cycleStartDay: Int,
    onCycleStartDayChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.budget_cycle_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.budget_cycle_start_day),
                    style = MaterialTheme.typography.bodyMedium,
                )
                CycleStartDayStepper(day = cycleStartDay, onDayChange = onCycleStartDayChange)
            }
            Text(
                text = stringResource(R.string.budget_cycle_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(name = "Budget — Arabic RTL", locale = "ar", showBackground = true)
@Composable
private fun BudgetPreview() {
    MizanTheme(darkTheme = true, dynamicColor = false) {
        BudgetContent(
            uiState = BudgetUiState(
                daily = BudgetFieldUi(text = "2.5", enabled = true),
                monthly = BudgetFieldUi(text = "50", enabled = true),
                cycleStartDay = 1,
            ),
            onDailyLimitChange = {},
            onDailyEnabledChange = {},
            onDailyUnitChange = {},
            onMonthlyLimitChange = {},
            onMonthlyEnabledChange = {},
            onMonthlyUnitChange = {},
            onCycleStartDayChange = {},
        )
    }
}
