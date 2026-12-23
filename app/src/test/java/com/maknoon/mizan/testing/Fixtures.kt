package com.maknoon.mizan.testing

import com.maknoon.mizan.core.domain.network.NetworkTransport
import com.maknoon.mizan.core.domain.saver.FirewallList
import com.maknoon.mizan.core.domain.usage.GuardFilter
import com.maknoon.mizan.core.domain.usage.GuardSort
import com.maknoon.mizan.ui.apps.AppDetailUiState
import com.maknoon.mizan.ui.apps.AppUsageRowUi
import com.maknoon.mizan.ui.apps.AppsPeriod
import com.maknoon.mizan.ui.apps.AppsUiState
import com.maknoon.mizan.ui.apps.AppDayBarUi
import com.maknoon.mizan.ui.apps.AppNetworkSplitUi
import com.maknoon.mizan.ui.budget.BudgetFieldUi
import com.maknoon.mizan.ui.budget.BudgetUiState
import com.maknoon.mizan.ui.budget.BudgetUnit
import com.maknoon.mizan.ui.dashboard.DashboardUiState
import com.maknoon.mizan.ui.dashboard.TopAppRow
import com.maknoon.mizan.ui.history.DayBarUi
import com.maknoon.mizan.ui.history.HistoryUiState
import com.maknoon.mizan.ui.history.HourBarUi
import com.maknoon.mizan.ui.saver.SaverApp
import com.maknoon.mizan.ui.saver.SaverException
import com.maknoon.mizan.saver.SaverFailure
import com.maknoon.mizan.ui.saver.SaverUiState
import com.maknoon.mizan.ui.saver.UndoState
import com.maknoon.mizan.ui.settings.StatusBadgeUiState
import com.maknoon.mizan.core.data.settings.SpeedBadgeStyle
import com.maknoon.mizan.core.data.settings.StatusBarSpeedMode

/** Deterministic sample states shared by the screen tests. */
object Fixtures {

    val dashboardRunning = DashboardUiState(
        running = true,
        speedAvailable = true,
        downSpeed = "12.4 MB/s",
        upSpeed = "1.2 MB/s",
        todayTotal = "1.24 GB",
        mobileTotal = "120 MB",
        wifiTotal = "1.12 GB",
        networkTransport = NetworkTransport.WIFI,
        guardProtected = true,
        dailyBudgetLimit = "2.00 GB",
        dailyBudgetFraction = 0.62f,
        topApps = listOf(
            TopAppRow(label = "Chrome", bytes = "420 MB", fraction = 1f),
            TopAppRow(label = "YouTube", bytes = "310 MB", fraction = 0.74f),
        ),
    )

    val dashboardStopped = DashboardUiState(
        running = false,
        networkTransport = null,
        guardProtected = false,
    )

    val history = HistoryUiState(
        days = (0L..6L).map { index ->
            DayBarUi(
                epochDay = 20_760L + index,
                rxBytes = (index + 1) * 240_000_000L,
                txBytes = (index + 1) * 40_000_000L,
                fraction = (index + 1) / 7f,
                partial = index == 6L,
            )
        },
        hours = List(24) { hour ->
            HourBarUi(
                hour = hour,
                rxBytes = hour * 1_000_000L,
                txBytes = hour * 100_000L,
                fraction = hour / 23f,
            )
        },
        todayEpochDay = 20_766L,
        weekTotalLabel = "6.20 GB",
        weekPeakLabel = "1.68 GB",
        todayTotalLabel = "1.68 GB",
        cycleStartDay = 1,
        cycleStartEpochDay = 20_756L,
        cycleEndEpochDay = 20_786L,
        cycleTotalLabel = "8.40 GB",
        cyclePartial = true,
        anyPartial = true,
        hasData = true,
    )

    val budget = BudgetUiState(
        daily = BudgetFieldUi(text = "2.5", enabled = true, unit = BudgetUnit.GIGABYTES),
        monthly = BudgetFieldUi(text = "60", enabled = true, unit = BudgetUnit.GIGABYTES),
        cycleStartDay = 15,
    )

    val apps = AppsUiState(
        period = AppsPeriod.WEEK,
        rows = listOf(
            AppUsageRowUi(
                packageName = "com.android.chrome",
                label = "Chrome",
                rxBytes = 400_000_000L,
                txBytes = 20_000_000L,
                bytes = 420_000_000L,
                share = 0.6f,
                dailyLimitBytes = 100_000_000L,
            ),
            AppUsageRowUi(
                packageName = "com.google.android.youtube",
                label = "YouTube",
                rxBytes = 300_000_000L,
                txBytes = 10_000_000L,
                bytes = 310_000_000L,
                share = 0.4f,
            ),
        ),
        totalBytes = 730_000_000L,
        lastSyncedAtMillis = 1_700_000_000_000L,
    )

    val appDetail = AppDetailUiState(
        packageName = "com.android.chrome",
        label = "Chrome",
        days = (0L..6L).map { index ->
            AppDayBarUi(
                epochDay = 20_760L + index,
                rxBytes = (index + 1) * 10_000_000L,
                txBytes = (index + 1) * 1_000_000L,
                fraction = (index + 1) / 7f,
            )
        },
        split = AppNetworkSplitUi(
            mobileRxBytes = 100_000_000L,
            mobileTxBytes = 10_000_000L,
            wifiRxBytes = 180_000_000L,
            wifiTxBytes = 18_000_000L,
        ),
        totalBytes = 308_000_000L,
        lastSyncedAtMillis = 1_700_000_000_000L,
    )

    val appDetailEmpty = AppDetailUiState(
        packageName = "com.example.empty",
        label = "Empty",
    )

    val saver = SaverUiState(
        enabled = true,
        blockedPackages = setOf("com.google.android.youtube"),
        apps = listOf(
            SaverApp("com.android.chrome", "Chrome", bytesToday = 120_000_000L, installedAt = 1L),
            SaverApp("com.google.android.youtube", "YouTube", bytesToday = 80_000_000L, installedAt = 2L),
        ),
        visibleApps = listOf(
            SaverApp("com.android.chrome", "Chrome", bytesToday = 120_000_000L, installedAt = 1L),
            SaverApp("com.google.android.youtube", "YouTube", bytesToday = 80_000_000L, installedAt = 2L),
        ),
        appsLoading = false,
        blockedCount = 1,
        allowedCount = 1,
        serviceRunning = true,
        active = true,
        activeBlockedCount = 1,
        lists = listOf(
            FirewallList(id = FirewallList.DEFAULT_LIST_ID, name = "", packages = setOf("com.android.chrome")),
            FirewallList(id = "list-travel", name = "Travel", packages = setOf("com.google.android.youtube")),
        ),
        activeListId = FirewallList.DEFAULT_LIST_ID,
        filter = GuardFilter.ALL,
        sort = GuardSort.HEAVIEST,
        exceptions = listOf(
            SaverException("com.google.android.youtube", "YouTube", untilMillis = null),
        ),
        undo = UndoState(previous = setOf("com.android.chrome"), added = 1, removed = 0),
    )

    val saverConsentNeeded = SaverUiState(
        enabled = false,
        apps = emptyList(),
        visibleApps = emptyList(),
        appsLoading = false,
        serviceRunning = false,
        active = false,
        lists = listOf(FirewallList.default()),
    )

    val saverFailure = SaverUiState(
        enabled = false,
        appsLoading = false,
        failure = SaverFailure.REVOKED,
        lists = listOf(FirewallList.default()),
    )

    val badge = StatusBadgeUiState(
        mode = StatusBarSpeedMode.DOWNLOAD,
        showBytes = false,
        style = SpeedBadgeStyle.UNDER,
        bold = true,
    )
}
