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
import com.maknoon.mizan.core.domain.saver.BlockScope
import com.maknoon.mizan.core.domain.saver.FirewallMode
import com.maknoon.mizan.core.domain.saver.FirewallPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** One DataStore for the whole process; the delegate guarantees a single instance per file. */
private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "mizan_settings",
)

/** Superseded by `data_saver_block_scope`; still read so an existing choice survives the update. */
private val PROTECT_EVERY_NETWORK = booleanPreferencesKey("data_saver_protect_every_network")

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
     * The firewall modes, in the order the switcher shows them.
     *
     * Stored as one string set of ids plus a few keys per mode rather than a JSON blob: there is
     * no serialization dependency in this project, and a hand-rolled parser is another thing that
     * can break on an upgrade. Absent means "not seeded yet"; [seedFirewallModes] writes the three
     * presets once, carrying the old flat list into "general" so an existing selection survives.
     */
    val firewallModes: Flow<List<FirewallMode>> = store.data
        .map { preferences -> readModes(preferences) }
        .distinctUntilChanged()

    /**
     * Whether the first-run mode picker has been answered or skipped.
     *
     * Absent means "not seen", so an update that introduces it shows the cards once instead of
     * hiding them from every existing install.
     */
    val firewallSetupCompleted: Flow<Boolean> = store.data
        .map { preferences -> preferences[FIREWALL_SETUP_COMPLETED] ?: false }
        .distinctUntilChanged()

    suspend fun setFirewallSetupCompleted() {
        store.edit { preferences -> preferences[FIREWALL_SETUP_COMPLETED] = true }
    }

    val activeFirewallModeId: Flow<String> = store.data
        .map { preferences ->
            preferences[ACTIVE_FIREWALL_MODE] ?: FirewallMode.GENERAL
        }
        .distinctUntilChanged()

    suspend fun setActiveFirewallMode(id: String) {
        store.edit { preferences -> preferences[ACTIVE_FIREWALL_MODE] = id }
    }

    suspend fun saveFirewallMode(mode: FirewallMode) {
        store.edit { preferences ->
            val ids = preferences[FIREWALL_MODES]?.toMutableSet() ?: LinkedHashSet()
            ids.add(mode.id)
            preferences[FIREWALL_MODES] = ids
            preferences[modeNameKey(mode.id)] = mode.name ?: ""
            preferences[modeScopeKey(mode.id)] = mode.scope.name
            preferences[modePolicyKey(mode.id)] = mode.policy.name
            preferences[modePackagesKey(mode.id)] = mode.packages
        }
    }

    /**
     * Writes the three presets once, so a device that has been running 1.1.x keeps its list.
     *
     * The flat `blockedPackages`/`blockScope` pair becomes the "general" mode: that is what those
     * two settings meant. Idempotent — an existing mode set is left alone.
     */
    suspend fun seedFirewallModes() {
        store.edit { preferences ->
            if (!preferences[FIREWALL_MODES].isNullOrEmpty()) return@edit
            val legacyPackages = preferences[BLOCKED_PACKAGES] ?: emptySet()
            val legacyScope = preferences[BLOCK_SCOPE]
                ?.let { stored -> BlockScope.entries.firstOrNull { it.name == stored } }
                ?: legacyBlockScope(preferences)
            val seeded = seedModes(legacyPackages, legacyScope)
            preferences[FIREWALL_MODES] = seeded.mapTo(LinkedHashSet()) { it.id }
            seeded.forEach { mode ->
                preferences[modeNameKey(mode.id)] = mode.name ?: ""
                preferences[modeScopeKey(mode.id)] = mode.scope.name
                preferences[modePolicyKey(mode.id)] = mode.policy.name
                preferences[modePackagesKey(mode.id)] = mode.packages
            }
            if (preferences[ACTIVE_FIREWALL_MODE] == null) {
                preferences[ACTIVE_FIREWALL_MODE] = FirewallMode.GENERAL
            }
        }
    }

    private fun readModes(preferences: Preferences): List<FirewallMode> {
        val ids = preferences[FIREWALL_MODES]
        if (ids.isNullOrEmpty()) return FirewallMode.presets()
        return ids.mapNotNull { id ->
            val scope = preferences[modeScopeKey(id)]
                ?.let { stored -> BlockScope.entries.firstOrNull { it.name == stored } }
                ?: return@mapNotNull null
            val policy = preferences[modePolicyKey(id)]
                ?.let { stored -> FirewallPolicy.entries.firstOrNull { it.name == stored } }
                ?: FirewallPolicy.BLOCK_LISTED
            FirewallMode(
                id = id,
                name = preferences[modeNameKey(id)]?.takeIf { it.isNotBlank() },
                scope = scope,
                policy = policy,
                packages = preferences[modePackagesKey(id)] ?: emptySet(),
            )
        }.ifEmpty { FirewallMode.presets() }
    }

    /**
     * The list of the active mode.
     *
     * Kept under its old name because every screen and the service already read it; the storage
     * moved per mode, so switching modes switches the list with it.
     */
    val blockedPackages: Flow<Set<String>> = combine(
        activeFirewallModeId,
        firewallModes,
    ) { id, modes ->
        modes.firstOrNull { it.id == id }?.packages ?: emptySet()
    }.distinctUntilChanged()

    suspend fun setBlockedPackages(packages: Set<String>) {
        val normalized = packages.filterTo(LinkedHashSet()) { it.isNotBlank() }
        val id = activeFirewallModeId.first()
        val mode = firewallModes.first().firstOrNull { it.id == id } ?: return
        saveFirewallMode(mode.copy(packages = normalized))
    }

    /** The active mode as one value; the service reads this to decide what to admit. */
    val activeFirewallMode: Flow<FirewallMode> = combine(
        activeFirewallModeId,
        firewallModes,
    ) { id, modes ->
        modes.firstOrNull { it.id == id } ?: FirewallMode.defaultMode()
    }.distinctUntilChanged()

    /**
     * Which connections the blocklist applies to.
     *
     * The scope belongs to the list rather than to each app (docs/16 §5), and it defaults to
     * [BlockScope.ALL]: a blocklist is the operator's instruction. The tunnel used to stand down
     * on any unmetered network, so a blocked app opened normally on home Wi-Fi and the screen
     * looked broken.
     *
     * An unknown stored value falls back to [BlockScope.ALL] rather than crashing.
     */
    val blockScope: Flow<BlockScope> = store.data
        .map { preferences ->
            preferences[BLOCK_SCOPE]
                ?.let { stored -> BlockScope.entries.firstOrNull { it.name == stored } }
                ?: legacyBlockScope(preferences)
        }
        .distinctUntilChanged()

    suspend fun setBlockScope(scope: BlockScope) {
        store.edit { preferences -> preferences[BLOCK_SCOPE] = scope.name }
    }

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

    private companion object {
        val MONITORING_ENABLED = booleanPreferencesKey("monitoring_enabled")
        val CYCLE_START_DAY = intPreferencesKey("cycle_start_day")
        val DATA_SAVER_ENABLED = booleanPreferencesKey("data_saver_enabled")
        val BLOCKED_PACKAGES = stringSetPreferencesKey("data_saver_blocked_packages")
        val BLOCK_SCOPE = stringPreferencesKey("data_saver_block_scope")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val STATUS_BAR_SPEED_MODE = stringPreferencesKey("status_bar_speed_mode")
        val STATUS_BAR_SHOW_BYTES = booleanPreferencesKey("status_bar_show_bytes")
        val STATUS_BAR_BADGE_STYLE = stringPreferencesKey("status_bar_badge_style")
        val BADGE_STYLE_MIGRATED = booleanPreferencesKey("badge_style_migration_done")
        val FIREWALL_MODES = stringSetPreferencesKey("firewall_modes")
        val ACTIVE_FIREWALL_MODE = stringPreferencesKey("active_firewall_mode")
        val FIREWALL_SETUP_COMPLETED = booleanPreferencesKey("firewall_setup_completed")

        fun modeNameKey(id: String) = stringPreferencesKey("firewall_mode_" + id + "_name")
        fun modeScopeKey(id: String) = stringPreferencesKey("firewall_mode_" + id + "_scope")
        fun modePolicyKey(id: String) = stringPreferencesKey("firewall_mode_" + id + "_policy")
        fun modePackagesKey(id: String) =
            stringSetPreferencesKey("firewall_mode_" + id + "_packages")
        val STATUS_BAR_BOLD_GLYPHS = booleanPreferencesKey("status_bar_bold_glyphs")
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

/**
 * The three modes as they are written on first run.
 *
 * "General" inherits the flat list and scope from 1.1.x, because that pair was the only mode that
 * existed. The other two start empty: an allow list that arrives pre-filled with apps the operator
 * never chose would be a firewall they did not ask for.
 */
internal fun seedModes(
    legacyPackages: Set<String>,
    legacyScope: BlockScope,
): List<FirewallMode> = FirewallMode.presets().map { preset ->
    if (preset.id == FirewallMode.GENERAL) {
        preset.copy(packages = legacyPackages, scope = legacyScope)
    } else {
        preset
    }
}

internal fun legacyBlockScope(preferences: Preferences): BlockScope =
    if (preferences[PROTECT_EVERY_NETWORK] == false) {
        BlockScope.CELLULAR
    } else {
        BlockScope.ALL
    }
