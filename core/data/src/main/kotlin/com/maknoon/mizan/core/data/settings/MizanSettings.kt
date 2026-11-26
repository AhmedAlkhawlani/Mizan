package com.maknoon.mizan.core.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.maknoon.mizan.core.domain.cycle.BillingCycleCalculator
import com.maknoon.mizan.core.domain.saver.DEFAULT_TEMPORARY_MINUTES
import com.maknoon.mizan.core.domain.saver.FirewallList
import com.maknoon.mizan.core.domain.saver.normalizedTemporaryMinutes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** One DataStore for the whole process; the delegate guarantees a single instance per file. */
private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "mizan_settings",
)

/**
 * Local, unencrypted-by-design settings (docs/03). Nothing here ever leaves the device, so the
 * store is a plain preferences file rather than anything synchronised.
 */
class MizanSettings(context: Context) {

    private val appContext: Context = context.applicationContext
    private val store: DataStore<Preferences> = appContext.settingsDataStore

    /** Whether the user asked monitoring to run; the boot receiver restarts it from here. */
    val monitoringEnabled: Flow<Boolean> = store.data
        .map { preferences -> preferences[MONITORING_ENABLED] ?: false }
        .distinctUntilChanged()

    suspend fun setMonitoringEnabled(enabled: Boolean) {
        store.edit { preferences -> preferences[MONITORING_ENABLED] = enabled }
    }

    /**
     * The day of the month the operator's billing cycle starts on (docs/03), capped at 28 so
     * every month has it. Read outside this class through [BillingCycleCalculator].
     */
    val cycleStartDay: Flow<Int> = store.data
        .map { preferences -> preferences[CYCLE_START_DAY] ?: DEFAULT_CYCLE_START_DAY }
        .distinctUntilChanged()

    suspend fun setCycleStartDay(day: Int) {
        val normalized = BillingCycleCalculator.normalizedStartDay(day)
        store.edit { preferences -> preferences[CYCLE_START_DAY] = normalized }
    }

    /**
     * The firewall's master switch and the packages the operator chose to block (docs/04).
     * Only the package names are stored; the labels and icons are read from PackageManager, so
     * an app that is uninstalled or renamed never leaves a stale name on screen.
     */
    val dataSaverEnabled: Flow<Boolean> = store.data
        .map { preferences -> preferences[DATA_SAVER_ENABLED] ?: false }
        .distinctUntilChanged()

    suspend fun setDataSaverEnabled(enabled: Boolean) {
        store.edit { preferences -> preferences[DATA_SAVER_ENABLED] = enabled }
    }

    /**
     * The lists the operator created, in the order the switcher shows them.
     *
     * Stored as one string set of ids plus a few keys per list rather than a JSON blob: there is
     * no serialization dependency in this project, and a hand-rolled parser is another thing that
     * can break an upgrade. Absent means "not seeded yet"; [seedFirewallLists] writes the single
     * default list once.
     */
    val firewallLists: Flow<List<FirewallList>> = store.data
        .map { preferences -> readLists(preferences) }
        .distinctUntilChanged()

    val activeFirewallListId: Flow<String> = store.data
        .map { preferences -> preferences[ACTIVE_FIREWALL_LIST] ?: FirewallList.DEFAULT_LIST_ID }
        .distinctUntilChanged()

    suspend fun setActiveFirewallList(id: String) {
        store.edit { preferences -> preferences[ACTIVE_FIREWALL_LIST] = id }
    }

    /** Writes one list, adding its id to the index if this is a new one. */
    suspend fun saveFirewallList(list: FirewallList) {
        store.edit { preferences ->
            val ids = preferences[FIREWALL_LISTS]?.toMutableSet() ?: LinkedHashSet()
            ids.add(list.id)
            preferences[FIREWALL_LISTS] = ids
            preferences[listNameKey(list.id)] = list.name
            preferences[listPackagesKey(list.id)] = list.packages
        }
    }

    /**
     * Creates a list and returns its id.
     *
     * The id comes from the clock, not the name, so renaming a list never orphans the apps stored
     * under it.
     */
    suspend fun createFirewallList(name: String): String {
        val id = "list-" + System.currentTimeMillis().toString(36)
        saveFirewallList(FirewallList(id = id, name = name.trim(), packages = emptySet()))
        return id
    }

    /**
     * Deletes a list. The default cannot be deleted: the guard needs somewhere to live when the
     * operator removes the list they were using, and an app with zero lists has no firewall.
     */
    suspend fun deleteFirewallList(id: String) {
        if (id == FirewallList.DEFAULT_LIST_ID) return
        store.edit { preferences ->
            val ids = preferences[FIREWALL_LISTS]?.toMutableSet() ?: return@edit
            ids.remove(id)
            preferences[FIREWALL_LISTS] = ids
            preferences.remove(listNameKey(id))
            preferences.remove(listPackagesKey(id))
            if (preferences[ACTIVE_FIREWALL_LIST] == id) {
                preferences[ACTIVE_FIREWALL_LIST] = FirewallList.DEFAULT_LIST_ID
            }
        }
    }

    /**
     * The block list from 1.x, if this device ever had one.
     *
     * Only read once, by the seeding step: it is what makes an upgrade keep its intent instead of
     * starting from the essentials.
     */
    suspend fun legacyBlockedPackages(): Set<String> =
        store.data.first()[BLOCKED_PACKAGES] ?: emptySet()

    /**
     * Writes the default list once, from an already-decided allow set.
     *
     * The decision belongs to [com.maknoon.mizan.core.domain.saver.initialAllowList] because it
     * needs both the old block list and the managed apps; this only stores the answer.
     */
    suspend fun seedFirewallLists(allowed: Set<String> = emptySet()) {
        store.edit { preferences ->
            if (!preferences[FIREWALL_LISTS].isNullOrEmpty()) return@edit
            val seeded = FirewallList.default().copy(packages = allowed)
            preferences[FIREWALL_LISTS] = linkedSetOf(seeded.id)
            preferences[listNameKey(seeded.id)] = seeded.name
            preferences[listPackagesKey(seeded.id)] = seeded.packages
            if (preferences[ACTIVE_FIREWALL_LIST] == null) {
                preferences[ACTIVE_FIREWALL_LIST] = seeded.id
            }
        }
    }

    private fun readLists(preferences: Preferences): List<FirewallList> {
        val ids = preferences[FIREWALL_LISTS]
        if (ids.isNullOrEmpty()) return listOf(FirewallList.default())
        return ids.map { id ->
            FirewallList(
                id = id,
                name = preferences[listNameKey(id)].orEmpty(),
                packages = preferences[listPackagesKey(id)] ?: emptySet(),
            )
        }.ifEmpty { listOf(FirewallList.default()) }
    }

    /**
     * The apps of the active list.
     *
     * Kept under its old name because every screen and the service already read it; the storage
     * moved per list, so switching lists switches the apps with it.
     */
    val blockedPackages: Flow<Set<String>> = combine(
        activeFirewallListId,
        firewallLists,
    ) { id, lists ->
        lists.firstOrNull { it.id == id }?.packages ?: emptySet()
    }.distinctUntilChanged()

    suspend fun setBlockedPackages(packages: Set<String>) {
        val normalized = packages.filterTo(LinkedHashSet()) { it.isNotBlank() }
        val id = activeFirewallListId.first()
        val list = firewallLists.first().firstOrNull { it.id == id } ?: return
        saveFirewallList(list.copy(packages = normalized))
    }

    /**
     * The active list as one value; the service reads this to decide what to admit.
     *
     * The fallback keeps the requested id instead of returning the default list: the id and the
     * list set are two flows, and a frame where the id has moved but the set has not yet arrived
     * would otherwise make the screen highlight "general" while the tunnel was already enforcing
     * the new, empty list. Keeping the id means the highlight follows the truth.
     */
    val activeFirewallList: Flow<FirewallList> = combine(
        activeFirewallListId,
        firewallLists,
    ) { id, lists ->
        lists.firstOrNull { it.id == id } ?: FirewallList(id = id, name = "", packages = emptySet())
    }.distinctUntilChanged()

    /**
     * Whether the first-run walkthrough has been completed or skipped. Absent means "not seen",
     * so an update that introduces it shows the flow once instead of hiding it from every
     * existing install.
     */
    val onboardingCompleted: Flow<Boolean> = store.data
        .map { preferences -> preferences[ONBOARDING_COMPLETED] ?: false }
        .distinctUntilChanged()

    suspend fun setOnboardingCompleted(completed: Boolean) {
        store.edit { preferences -> preferences[ONBOARDING_COMPLETED] = completed }
    }

    /**
     * Which rate the status-bar icon draws. Download is the default because it is the number
     * most people check; an unknown stored value falls back to it rather than crashing.
     */
    val statusBarSpeedMode: Flow<StatusBarSpeedMode> = store.data
        .map { preferences ->
            preferences[STATUS_BAR_SPEED_MODE]
                ?.let { stored -> StatusBarSpeedMode.entries.firstOrNull { it.name == stored } }
                ?: StatusBarSpeedMode.DOWNLOAD
        }
        .distinctUntilChanged()

    suspend fun setStatusBarSpeedMode(mode: StatusBarSpeedMode) {
        store.edit { preferences -> preferences[STATUS_BAR_SPEED_MODE] = mode.name }
    }

    /**
     * Whether the status-bar icon may drop to the bytes unit. Off by default: a number that
     * changes every second over a few hundred bytes looks like an alarm for background chatter,
     * so the bar stays static until the rate is worth a kilobyte.
     */
    val statusBarShowBytes: Flow<Boolean> = store.data
        .map { preferences -> preferences[STATUS_BAR_SHOW_BYTES] ?: false }
        .distinctUntilChanged()

    suspend fun setStatusBarShowBytes(showBytes: Boolean) {
        store.edit { preferences -> preferences[STATUS_BAR_SHOW_BYTES] = showBytes }
    }

    /**
     * Which template the badge draws. The unit-under-the-figure shape is the default for a new
     * install because it is the only one that stays legible when the unit is a full `KB/s`; an
     * unknown stored value falls back to it rather than crashing.
     */
    val statusBarBadgeStyle: Flow<SpeedBadgeStyle> = store.data
        .map { preferences ->
            preferences[STATUS_BAR_BADGE_STYLE]
                ?.let { stored -> SpeedBadgeStyle.entries.firstOrNull { it.name == stored } }
                ?: SpeedBadgeStyle.UNDER
        }
        .distinctUntilChanged()

    suspend fun setStatusBarBadgeStyle(style: SpeedBadgeStyle) {
        store.edit { preferences -> preferences[STATUS_BAR_BADGE_STYLE] = style.name }
    }

    /**
     * Pins the old default for anyone who already uses the app, so the new default only ever
     * applies to a fresh install.
     *
     * The first version of this asked whether any other preference had been written, and that was
     * wrong: onboarding writes one within seconds of a fresh install, so the second launch of a
     * new install looked exactly like a returning operator and pinned them to the old shape.
     * Found on a real device by installing 1.2.0 clean.
     *
     * The signal is now the package itself — a fresh install's `lastUpdateTime` equals its
     * `firstInstallTime`, an updated one's does not — and the answer is recorded once, so a later
     * launch can never re-decide it. An explicit choice is never touched.
     */
    suspend fun pinLegacyBadgeStyleForExistingInstall() {
        val (firstInstallTime, lastUpdateTime) = installTimestamps()
        store.edit { preferences ->
            if (preferences[BADGE_STYLE_MIGRATED] != null) return@edit
            preferences[BADGE_STYLE_MIGRATED] = true
            if (preferences[STATUS_BAR_BADGE_STYLE] != null) return@edit
            if (isUpdatedInstall(firstInstallTime, lastUpdateTime)) {
                preferences[STATUS_BAR_BADGE_STYLE] = SpeedBadgeStyle.RAISED.name
            }
        }
    }

    private fun installTimestamps(): Pair<Long, Long> = runCatching {
        val info = appContext.packageManager
            .getPackageInfo(appContext.packageName, 0)
        info.firstInstallTime to info.lastUpdateTime
    }.getOrDefault(0L to 0L)

    /**
     * Whether the badge glyphs are drawn heavy. Bold is the default because a regular weight
     * thins into the system icons beside it at 24dp; the light option is for whoever finds the
     * badge louder than the rest of the bar.
     */
    val statusBarBoldGlyphs: Flow<Boolean> = store.data
        .map { preferences -> preferences[STATUS_BAR_BOLD_GLYPHS] ?: true }
        .distinctUntilChanged()

    suspend fun setStatusBarBoldGlyphs(bold: Boolean) {
        store.edit { preferences -> preferences[STATUS_BAR_BOLD_GLYPHS] = bold }
    }

    /**
     * Whether the guard speaks up when a blocked app is opened (docs/16 §2, 8.1).
     *
     * Off by default, and not because the feature is unfinished: turning it on is what asks the
     * operator for two system permissions, and a permission prompt with no stated reason is the
     * kind that gets denied forever. The Guard tab keeps working exactly as it did without it.
     */
    val smartWindowEnabled: Flow<Boolean> = store.data
        .map { preferences -> preferences[SMART_WINDOW_ENABLED] ?: false }
        .distinctUntilChanged()

    suspend fun setSmartWindowEnabled(enabled: Boolean) {
        store.edit { preferences -> preferences[SMART_WINDOW_ENABLED] = enabled }
    }

    /**
     * The duration behind the notification's single "temporary" action.
     *
     * The overlay offers 5, 15 and 30 side by side; a notification cannot, so it uses this one and
     * says which. An unknown stored value is normalized rather than trusted, because a grant of
     * zero minutes would look like a button that does nothing.
     */
    val smartWindowTemporaryMinutes: Flow<Int> = store.data
        .map { preferences ->
            normalizedTemporaryMinutes(preferences[SMART_WINDOW_TEMP_MINUTES] ?: DEFAULT_TEMPORARY_MINUTES)
        }
        .distinctUntilChanged()

    suspend fun setSmartWindowTemporaryMinutes(minutes: Int) {
        store.edit { preferences ->
            preferences[SMART_WINDOW_TEMP_MINUTES] = normalizedTemporaryMinutes(minutes)
        }
    }

    private companion object {
        val MONITORING_ENABLED = booleanPreferencesKey("monitoring_enabled")
        val CYCLE_START_DAY = intPreferencesKey("cycle_start_day")
        val DATA_SAVER_ENABLED = booleanPreferencesKey("data_saver_enabled")
        val BLOCKED_PACKAGES = stringSetPreferencesKey("data_saver_blocked_packages")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val STATUS_BAR_SPEED_MODE = stringPreferencesKey("status_bar_speed_mode")
        val STATUS_BAR_SHOW_BYTES = booleanPreferencesKey("status_bar_show_bytes")
        val STATUS_BAR_BADGE_STYLE = stringPreferencesKey("status_bar_badge_style")
        val BADGE_STYLE_MIGRATED = booleanPreferencesKey("badge_style_migration_done")
        val FIREWALL_LISTS = stringSetPreferencesKey("firewall_lists")
        val ACTIVE_FIREWALL_LIST = stringPreferencesKey("active_firewall_list")

        fun listNameKey(id: String) = stringPreferencesKey("firewall_list_" + id + "_name")
        fun listPackagesKey(id: String) = stringSetPreferencesKey("firewall_list_" + id + "_packages")
        val STATUS_BAR_BOLD_GLYPHS = booleanPreferencesKey("status_bar_bold_glyphs")
        val SMART_WINDOW_ENABLED = booleanPreferencesKey("smart_window_enabled")
        val SMART_WINDOW_TEMP_MINUTES = intPreferencesKey("smart_window_temp_minutes")
        const val DEFAULT_CYCLE_START_DAY = BillingCycleCalculator.MIN_START_DAY
    }
}

/**
 * The boolean this setting used to be, read for installs that never wrote a scope.
 *
 * `true` meant "every network" and `false` meant "metered only". The closest scope to
 * metered-only is the cellular transport, which is what an operator who turned the switch off
 * was protecting: their mobile allowance. Absent means every network, which was the default.
 */
/**
 * Whether this package was installed over a previous version rather than for the first time.
 *
 * A fresh install reports `lastUpdateTime == firstInstallTime`; an update moves `lastUpdateTime`
 * forward. The window absorbs the seconds a store or a package installer can add at install time.
 */
internal fun isUpdatedInstall(
    firstInstallTime: Long,
    lastUpdateTime: Long,
    freshWindowMillis: Long = 60_000L,
): Boolean = lastUpdateTime - firstInstallTime > freshWindowMillis
