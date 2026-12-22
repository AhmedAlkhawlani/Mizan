package com.maknoon.mizan.ui.saver

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.maknoon.mizan.core.data.settings.MizanSettings
import com.maknoon.mizan.core.domain.network.ResolvedNetwork
import com.maknoon.mizan.core.domain.saver.FirewallList
import com.maknoon.mizan.core.domain.saver.managedBlockedPackages
import com.maknoon.mizan.core.data.db.AppUsageDao
import com.maknoon.mizan.core.data.db.MizanDatabaseProvider
import com.maknoon.mizan.core.domain.usage.GuardFilter
import com.maknoon.mizan.core.domain.usage.GuardRow
import com.maknoon.mizan.core.domain.usage.GuardSort
import com.maknoon.mizan.core.domain.usage.guardRows
import com.maknoon.mizan.core.platform.usage.AndroidInstalledAppsSource
import com.maknoon.mizan.network.ResolvedNetworkHolder
import com.maknoon.mizan.saver.OtherVpnDetector
import com.maknoon.mizan.saver.SaverControl
import com.maknoon.mizan.saver.SaverFailure
import com.maknoon.mizan.saver.SaverPause
import com.maknoon.mizan.saver.SaverStateHolder
import com.maknoon.mizan.saver.SmartWindowController
import com.maknoon.mizan.saver.SmartWindowGrantsHolder
import java.util.LinkedHashSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import kotlinx.coroutines.withContext

/** One selectable app, with the label the package manager reported for the current locale. */
data class SaverApp(
    val packageName: String,
    val label: String,
    /** Bytes attributed to the app today, or null when the platform has no measurement. */
    val bytesToday: Long? = null,
    val installedAt: Long = 0L,
)

/** What the undo bar offers: the list as it was, and how much of it moved. */
data class UndoState(
    val previous: Set<String>,
    val added: Int,
    val removed: Int,
)

/**
 * One admission the smart window granted, as the Guard screen shows it.
 *
 * [untilMillis] is null for a session, which has no fixed end: it lasts until the operator leaves
 * the app or the screen goes off. The distinction is the whole reason the card exists — "allowed
 * for a while" and "allowed until you leave" are different promises and read differently.
 */
data class SaverException(
    val packageName: String,
    val label: String,
    val untilMillis: Long?,
)

data class SaverUiState(
    val enabled: Boolean = false,
    val blockedPackages: Set<String> = emptySet(),
    /** Every installed app, in the order the package manager returned. */
    val apps: List<SaverApp> = emptyList(),
    /** [apps] after the chip and the sort, which is what both surfaces render. */
    val visibleApps: List<SaverApp> = emptyList(),
    val appsLoading: Boolean = true,
    val blockedCount: Int = 0,
    val allowedCount: Int = 0,
    val serviceRunning: Boolean = false,
    val active: Boolean = false,
    val activeBlockedCount: Int = 0,
    val failure: SaverFailure? = null,
    /** Why the service is on without a tunnel; [SaverPause.NONE] while one is up. */
    val pause: SaverPause = SaverPause.NONE,
    val network: ResolvedNetwork? = null,
    /** The lists the operator created, and the one being enforced. */
    val lists: List<FirewallList> = emptyList(),
    val activeListId: String = FirewallList.DEFAULT_LIST_ID,
    /** The chip currently selected above the list. */
    val filter: GuardFilter = GuardFilter.ALL,
    val sort: GuardSort = GuardSort.HEAVIEST,
    /** Non-null for ten seconds after a bulk change. */
    val undo: UndoState? = null,
    /**
     * Some other app currently owns the single VPN slot, so protection is paused rather than
     * silently evicting it. Only meaningful while [serviceRunning] is false.
     */
    val anotherVpnActive: Boolean = false,
    /** Live smart-window admissions; empty unless the operator allowed something for a while. */
    val exceptions: List<SaverException> = emptyList(),
)

/**
 * Connects the Guard screen to the persisted blocklist and the VPN service.
 *
 * The service is the only component that decides whether a tunnel exists; this view model just
 * writes the selection and asks [SaverControl] to start or stop. A failed start is reported back
 * through [SaverStateHolder], which also turns the switch off.
 *
 * The current connection is resolved here with the same 4.6 rules the service uses, so the
 * status screen can explain what the firewall would do even before it is switched on. The
 * callback is transport-filtered like the service's, so the tunnel becoming the default network
 * cannot trigger a re-read loop.
 */
class SaverViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application
    private val settings = MizanSettings(app)
    private val usageDao: AppUsageDao = MizanDatabaseProvider.appUsageDao(app)
    private val listState = MutableStateFlow(ListState())

    // Read-then-write of a String set is not atomic; every selection change shares one lock.
    private val writeMutex = Mutex()
    private var applyJob: Job? = null
    private var undoJob: Job? = null

    /** Refreshed on resume; not a flow, because the platform offers no VPN-change callback here. */
    private val otherVpnActive = MutableStateFlow(false)

    private data class GuardContext(
        val network: ResolvedNetwork?,
        val list: FirewallList,
        val lists: List<FirewallList>,
        val otherVpn: Boolean,
        val admissions: Map<String, Long?>,
    )

    private val guardContext = combine(
        ResolvedNetworkHolder.state,
        settings.activeFirewallList,
        settings.firewallLists,
        otherVpnActive,
        SmartWindowGrantsHolder.visibleAdmissions,
    ) { resolved, list, lists, otherVpn, admissions ->
        GuardContext(resolved, list, lists, otherVpn, admissions)
    }

    val uiState: StateFlow<SaverUiState> = combine(
        settings.dataSaverEnabled,
        settings.blockedPackages,
        listState,
        SaverStateHolder.state,
        guardContext,
    ) { enabled, blocked, list, runtime, guard ->
        val installedNames = list.apps.mapTo(HashSet()) { it.packageName }
        val listed = blocked.filterTo(LinkedHashSet()) { it in installedNames }
        // Every list is an allow list, so "blocked" is everything the active list does not name.
        // The rows and the counters both read this one set, so the header can never disagree with
        // the switches under it. A live smart-window admission is subtracted too: it is an app the
        // tunnel really admits right now, and counting it as blocked made the header say 272 while
        // the guard's own notification said 271.
        val admittedNow = guard.admissions.keys
        val blockedInstalled = installedNames.filterTo(LinkedHashSet()) {
            it !in listed && it != app.packageName && it !in admittedNow
        }
        val ranked = guardRows(
            rows = list.apps.map { app ->
                GuardRow(
                    packageName = app.packageName,
                    label = app.label,
                    bytesToday = list.usage[app.packageName],
                    installedAt = app.installedAt,
                    blocked = app.packageName in blockedInstalled,
                )
            },
            filter = list.filter,
            sort = list.sort,
            nowMillis = System.currentTimeMillis(),
        )
        SaverUiState(
            enabled = enabled,
            blockedPackages = blockedInstalled,
            apps = list.apps,
            visibleApps = ranked.map { row ->
                SaverApp(
                    packageName = row.packageName,
                    label = row.label,
                    bytesToday = row.bytesToday,
                    installedAt = row.installedAt,
                )
            },
            appsLoading = list.loading,
            blockedCount = blockedInstalled.size,
            allowedCount = list.apps.size - blockedInstalled.size,
            filter = list.filter,
            sort = list.sort,
            undo = list.undo,
            serviceRunning = runtime.serviceRunning,
            active = runtime.active,
            activeBlockedCount = runtime.blockedCount,
            failure = runtime.failure,
            pause = runtime.pause,
            network = guard.network,
            lists = guard.lists,
            activeListId = guard.list.id,
            anotherVpnActive = guard.otherVpn,
            exceptions = exceptionsOf(guard.admissions, list.apps),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = SaverUiState(),
    )

    init {
        ResolvedNetworkHolder.start(app)
        ResolvedNetworkHolder.refresh()
        refreshOtherVpn()

        viewModelScope.launch {
            val self = app.packageName
            val apps = withContext(Dispatchers.IO) {
                AndroidInstalledAppsSource(app)
                    .appsWithInternetAccess()
                    .asSequence()
                    .filter { it.packageName != self }
                    .map {
                        SaverApp(
                            packageName = it.packageName,
                            label = it.label,
                            installedAt = it.installedAt,
                        )
                    }
                    .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
                    .toList()
            }
            listState.update { it.copy(loading = false, apps = apps) }
            loadTodayUsage()
        }
    }

    /**
     * Today's bytes per package, for the ranking only.
     *
     * Read once per screen open rather than observed: the sync writes these rows on its own
     * cadence, and a list that reorders itself under the operator's finger while they are
     * picking apps would be worse than figures that are a few minutes old.
     */
    private suspend fun loadTodayUsage() {
        val today = LocalDate.now().toEpochDay()
        val usage = withContext(Dispatchers.IO) {
            runCatching { usageDao.totalsByPackage(today, today) }
                .getOrDefault(emptyList())
                .associate { it.packageName to it.bytes }
        }
        if (usage.isNotEmpty()) listState.update { it.copy(usage = usage) }
    }

    /** Switching lists switches which apps are enforced, so the tunnel is rebuilt. */
    fun setActiveList(id: String) {
        viewModelScope.launch {
            settings.setActiveFirewallList(id)
            scheduleRuntimeApply()
        }
    }

    /** Creates a list, makes it active, and leaves the operator to fill it. */
    fun createList(name: String) {
        viewModelScope.launch {
            val id = settings.createFirewallList(name)
            settings.setActiveFirewallList(id)
            scheduleRuntimeApply()
        }
    }

    /** Renames a list in place; the id never changes, so its apps stay with it. */
    fun renameList(id: String, name: String) {
        viewModelScope.launch {
            val list = settings.firewallLists.first().firstOrNull { it.id == id } ?: return@launch
            val trimmed = name.trim()
            if (trimmed.isEmpty() || trimmed == list.name) return@launch
            settings.saveFirewallList(list.copy(name = trimmed))
        }
    }

    /**
     * Deletes a list. Deleting the active one falls back to the default inside the store, so the
     * guard is never left with no list to enforce.
     */
    fun deleteList(id: String) {
        viewModelScope.launch {
            settings.deleteFirewallList(id)
            scheduleRuntimeApply()
        }
    }

    /**
     * Adds or removes one app in a specific list — the second direction of control.
     *
     * The operator can work from the list (open it, add apps) or from the app (tap it, choose the
     * list). Both write the same field, so neither can drift from the other.
     */
    fun setListMembership(listId: String, packageName: String, member: Boolean) {
        viewModelScope.launch {
            val list = settings.firewallLists.first().firstOrNull { it.id == listId } ?: return@launch
            val next = if (member) list.packages + packageName else list.packages - packageName
            if (next == list.packages) return@launch
            settings.saveFirewallList(list.copy(packages = next))
            scheduleRuntimeApply()
        }
    }

    /**
     * The admissions still in force, labelled from the list the screen already holds.
     *
     * One row per app, and the fixed deadline wins over "until you leave" when an app somehow holds
     * both: the clock is the more useful of the two facts.
     */
    private fun exceptionsOf(
        admissions: Map<String, Long?>,
        apps: List<SaverApp>,
    ): List<SaverException> {
        val labels = apps.associate { app -> app.packageName to app.label }
        return admissions
            .map { (packageName, until) ->
                SaverException(packageName, labels[packageName] ?: packageName, until)
            }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    /** Ends one admission now, whether it was a session or a timer. */
    fun endException(packageName: String) {
        SmartWindowController.get(app).endAdmission(packageName)
    }

    fun setFilter(filter: GuardFilter) {
        listState.update { it.copy(filter = filter) }
    }

    fun setSort(sort: GuardSort) {
        listState.update { it.copy(sort = sort) }
    }

    /** Re-reads the connection when the screen resumes, in case the callback was too early. */
    fun refreshNetwork() {
        ResolvedNetworkHolder.refresh()
        refreshOtherVpn()
    }

    /**
     * Our own tunnel also reports a VPN transport, so the sample is only taken while the service
     * is down; otherwise the screen would claim a conflict with itself.
     */
    private fun refreshOtherVpn() {
        otherVpnActive.value =
            !SaverStateHolder.state.value.serviceRunning && OtherVpnDetector.isActive(app)
    }

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch {
            applyJob?.cancel()
            if (!enabled) {
                settings.setDataSaverEnabled(false)
                SaverControl.stop(app)
                return@launch
            }
            // The app list is read off the main thread on first open; waiting for it here means
            // an early press on the switch is honoured instead of being dropped silently.
            val apps = listState.first { !it.loading }
            val installedNames = apps.apps.mapTo(HashSet()) { it.packageName }
            val list = settings.activeFirewallList.first()
            // In an allow list an empty list is the strongest setting, not the weakest: it blocks
            // every managed app. Asking whether the *stored* list is empty would refuse to switch
            // on exactly when the operator asked for the most.
            val effective = managedBlockedPackages(list, installedNames, app.packageName)
            if (effective.isEmpty()) return@launch
            // The stored list is not rewritten here: it is the operator's allow list, and
            // dropping entries for apps that happen to be uninstalled (or have no internet
            // permission) would silently edit a decision they made. The tunnel filters by what is
            // managed when it computes the block set.
            settings.setDataSaverEnabled(true)
            // The operator has just agreed to take the slot (the screen asks first when another
            // VPN is up), so the stale conflict must not colour the status while we connect.
            otherVpnActive.value = false
            SaverControl.start(app)
        }
    }

    fun setAppBlocked(packageName: String, blocked: Boolean) {
        viewModelScope.launch {
            if (listState.value.loading) return@launch
            writeMutex.withLock {
                val installedNames = listState.value.apps.mapTo(HashSet()) { it.packageName }
                if (packageName !in installedNames) return@withLock
                // The stored set is the allow list, so "block this app" means "stop allowing it".
                val current = settings.blockedPackages.first()
                val next = if (blocked) current - packageName else current + packageName
                // Dropping names that are no longer installed keeps the stored list runnable.
                settings.setBlockedPackages(
                    next.filterTo(LinkedHashSet()) { it in installedNames },
                )
            }
            scheduleRuntimeApply()
        }
    }

    /**
     * Adds [packages] to the list.
     *
     * A bulk change is one write and one undo point, not one per app: the tunnel is rebuilt once
     * and "undo" restores the list as it was before the operator touched it.
     */
    fun blockSelected(packages: Set<String>) {
        rewriteList { current, installed ->
            (current - packages).filterTo(LinkedHashSet()) { it in installed }
        }
    }

    fun allowSelected(packages: Set<String>) {
        rewriteList { current, installed ->
            (current + packages).filterTo(LinkedHashSet()) { it in installed }
        }
    }

    /**
     * The list becomes exactly [kept]: "block everything except the selected". The safe bulk
     * action, because the selected few are the ones that survive.
     */
    fun blockAllExcept(kept: Set<String>) {
        rewriteList { _, installed ->
            kept.filterTo(LinkedHashSet()) { it in installed }
        }
    }

    /** Restores the list exactly as it was before the last bulk change. */
    fun undoBulkChange() {
        val undo = listState.value.undo ?: return
        viewModelScope.launch {
            writeMutex.withLock {
                settings.setBlockedPackages(undo.previous)
                listState.update { it.copy(undo = null) }
            }
            scheduleRuntimeApply()
        }
    }

    private fun rewriteList(transform: (Set<String>, Set<String>) -> Set<String>) {
        viewModelScope.launch {
            if (listState.value.loading) return@launch
            writeMutex.withLock {
                val installed = listState.value.apps.mapTo(HashSet()) { it.packageName }
                val current = settings.blockedPackages.first()
                    .filterTo(LinkedHashSet()) { it in installed }
                val next = transform(current, installed)
                if (next == current) return@withLock
                settings.setBlockedPackages(next)
                listState.update {
                    it.copy(
                        // The stored set is the allow list: leaving it means blocking, joining
                        // it means unblocking, so the counts are the other way round.
                        undo = UndoState(
                            previous = current,
                            added = (current - next).size,
                            removed = (next - current).size,
                        ),
                    )
                }
            }
            scheduleUndoExpiry()
            scheduleRuntimeApply()
        }
    }

    /**
     * The undo bar is a ten-second window, not a permanent offer: keeping a stale snapshot around
     * would let a later undo resurrect a list the operator has since edited by hand.
     */
    private fun scheduleUndoExpiry() {
        undoJob?.cancel()
        undoJob = viewModelScope.launch {
            delay(UNDO_WINDOW_MILLIS)
            listState.update { it.copy(undo = null) }
        }
    }

    /**
     * A running tunnel cannot change its allowlist, so every selection change rebuilds it.
     * Debouncing turns a burst of picker taps into one brief re-establishment.
     */
    private fun scheduleRuntimeApply() {
        applyJob?.cancel()
        applyJob = viewModelScope.launch {
            delay(APPLY_DEBOUNCE_MILLIS)
            if (!settings.dataSaverEnabled.first()) return@launch
            val installedNames = listState.value.apps.mapTo(HashSet()) { it.packageName }
            val list = settings.activeFirewallList.first()
            if (managedBlockedPackages(list, installedNames, app.packageName).isEmpty()) {
                settings.setDataSaverEnabled(false)
                SaverControl.stop(app)
            } else {
                SaverControl.start(app)
            }
        }
    }

    /**
     * Everything the list needs before the chip and the sort are applied. One flow rather than
     * four, because `combine` stops at five and the guard state already uses the others.
     */
    private data class ListState(
        val loading: Boolean = true,
        val apps: List<SaverApp> = emptyList(),
        /** Bytes per package for today; absent means the platform has no measurement. */
        val usage: Map<String, Long> = emptyMap(),
        val filter: GuardFilter = GuardFilter.ALL,
        val sort: GuardSort = GuardSort.HEAVIEST,
        val undo: UndoState? = null,
    )

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val APPLY_DEBOUNCE_MILLIS = 400L
        const val UNDO_WINDOW_MILLIS = 10_000L
    }
}
