package com.maknoon.mizan.core.platform.usage

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Process
import android.view.inputmethod.InputMethodManager
import com.maknoon.mizan.core.domain.usage.InstalledApp

/**
 * Lists the installed packages that can actually use the network.
 *
 * Package visibility on Android 11+ hides other apps unless `QUERY_ALL_PACKAGES` is declared
 * (docs/02 §8). Filtering on the INTERNET permission keeps the list to apps the platform can
 * attribute bytes to, so the sync does not carry entries that can never have a counter.
 *
 * Framework UIDs below `FIRST_APPLICATION_UID` are dropped as well: `com.android.shell` (the
 * adb connection) and the system uid do consume bytes, but they are not apps an operator can
 * manage, and showing them would top the list with traffic the screen cannot explain.
 */
class AndroidInstalledAppsSource(
    private val context: Context,
) {

    /**
     * The packages that answer the home intent.
     *
     * They are not apps the operator chose to block, even when they declare INTERNET — One UI Home
     * does on Samsung — and the smart window must never ask about them. Read from the intent
     * resolver rather than hard-coded, so a third-party launcher is covered too.
     */
    fun homePackages(): Set<String> = runCatching {
        context.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            0,
        ).mapTo(LinkedHashSet()) { it.activityInfo.packageName }
    }.getOrDefault(emptySet())

    /**
     * The enabled keyboard packages.
     *
     * An IME can declare INTERNET (many third-party keyboards do) and shows up in the usage
     * events while the operator types. It is a system surface, not an app to ask about, so the
     * smart window must stay silent over the keyboard.
     */
    fun inputMethodPackages(): Set<String> = runCatching {
        val manager = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        manager?.enabledInputMethodList
            ?.mapTo(LinkedHashSet()) { it.packageName }
            .orEmpty()
    }.getOrDefault(emptySet())

    /**
     * Surfaces that hold INTERNET without being apps the operator chose to block: the launcher,
     * the keyboards, and SystemUI (the notification shade and the status bar). The smart window
     * receives this set as `systemPackages` and never draws its card over them.
     */
    fun systemSurfaces(): Set<String> = buildSet {
        add(SYSTEM_UI_PACKAGE)
        addAll(homePackages())
        addAll(inputMethodPackages())
    }

    fun appsWithInternetAccess(): List<InstalledApp> {
        val packageManager = context.packageManager
        return packageManager.getInstalledPackages(PackageManager.GET_PERMISSIONS)
            .asSequence()
            .filter { packageInfo ->
                packageInfo.requestedPermissions?.contains(Manifest.permission.INTERNET) == true
            }
            .mapNotNull { packageInfo ->
                val appInfo = packageInfo.applicationInfo ?: return@mapNotNull null
                if (appInfo.uid < Process.FIRST_APPLICATION_UID) return@mapNotNull null
                InstalledApp(
                    packageName = packageInfo.packageName,
                    uid = appInfo.uid,
                    label = appInfo.loadLabel(packageManager).toString()
                        .ifBlank { packageInfo.packageName },
                    // API 9+, no permission needed: the guard list ranks "recently added" by it.
                    installedAt = packageInfo.firstInstallTime,
                )
            }
            .sortedBy { it.packageName }
            .toList()
    }

    private companion object {
        const val SYSTEM_UI_PACKAGE = "com.android.systemui"
    }
}
