package com.maknoon.mizan.ui.setup

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.maknoon.mizan.core.data.db.AppUsageDao
import com.maknoon.mizan.core.data.db.MizanDatabaseProvider
import com.maknoon.mizan.core.data.settings.MizanSettings
import com.maknoon.mizan.core.domain.saver.FirewallMode
import com.maknoon.mizan.core.platform.usage.AndroidDefaultApps
import com.maknoon.mizan.saver.SaverControl
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The three answers the first-run screen offers. */
enum class ModeSetupChoice {
    PROTECT,
    PAYMENT,
    MANUAL,
}

/**
 * Applies the first-run choice, then marks the screen as answered.
 *
 * Each answer activates a preset and gives it a starting list:
 * - [ModeSetupChoice.PROTECT] is the saver mode, seeded with today's ten heaviest apps. The card
 *   says "today", not "in the background": the platform's per-app counters here do not separate
 *   foreground from background, and a label that claims more than the data is a lie.
 * - [ModeSetupChoice.PAYMENT] is the allow mode, seeded with the phone's own default SMS app,
 *   dialer and browser. Wallets are not guessed: no API knows which app moves money.
 * - [ModeSetupChoice.MANUAL] is the general mode with an empty list.
 */
class ModeSetupViewModel(application: Application) : AndroidViewModel(application) {

    private val settings = MizanSettings(application)
    private val usageDao: AppUsageDao = MizanDatabaseProvider.appUsageDao(application)

    fun apply(choice: ModeSetupChoice) {
        viewModelScope.launch {
            val (id, packages) = when (choice) {
                ModeSetupChoice.PROTECT -> FirewallMode.SAVER to heaviestToday()
                ModeSetupChoice.PAYMENT -> FirewallMode.PAYMENT to defaultApps()
                ModeSetupChoice.MANUAL -> FirewallMode.GENERAL to emptySet()
            }
            settings.seedFirewallModes()
            val mode = settings.firewallModes.first().firstOrNull { it.id == id }
                ?: FirewallMode.defaultMode()
            settings.saveFirewallMode(mode.copy(packages = packages))
            settings.setActiveFirewallMode(id)
            settings.setFirewallSetupCompleted()
            // A tunnel that is already up still holds the old list: the setup screen can run on a
            // device where protection was switched on before it was answered. Rebuilding it here
            // is the difference between "the mode changed" and "the mode changed and nothing
            // happened".
            if (settings.dataSaverEnabled.first()) {
                SaverControl.start(getApplication())
            }
        }
    }

    fun skip() {
        viewModelScope.launch {
            settings.seedFirewallModes()
            settings.setFirewallSetupCompleted()
        }
    }

    private suspend fun heaviestToday(): Set<String> {
        val today = LocalDate.now().toEpochDay()
        val totals = withContext(Dispatchers.IO) {
            runCatching { usageDao.totalsByPackage(today, today) }.getOrDefault(emptyList())
        }
        return totals
            .sortedByDescending { it.bytes }
            .take(SUGGESTION_COUNT)
            .filter { it.bytes > 0L }
            .mapTo(LinkedHashSet()) { it.packageName }
    }

    private fun defaultApps(): Set<String> =
        AndroidDefaultApps(getApplication()).allowList().toCollection(LinkedHashSet())

    private companion object {
        const val SUGGESTION_COUNT = 10
    }
}
