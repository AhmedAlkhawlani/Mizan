package com.maknoon.mizan.core.platform.usage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony
import android.telecom.TelecomManager

/**
 * The apps the phone already treats as "the ones you answer with".
 *
 * The first-run "payment" card needs a starting allow list, and inventing one is worse than
 * asking the platform: the default SMS app, the default browser and the default dialer are the
 * three the operator has already chosen for themselves. Everything else — wallets especially —
 * they add by hand, because no API says which of their apps moves money.
 *
 * Every answer is null when the platform has no default, and the caller simply skips it.
 */
class AndroidDefaultApps(private val context: Context) {

    fun sms(): String? = runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()

    fun dialer(): String? = runCatching {
        context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
    }.getOrNull()

    fun browser(): String? = runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
        val resolved = context.packageManager
            .resolveActivity(intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
        // A resolver UI is not a browser; keep only packages that can actually be launched.
        resolved?.takeIf { context.packageManager.getLaunchIntentForPackage(it) != null }
    }.getOrNull()

    /** The three, without duplicates or blanks, in the order they should be shown. */
    fun allowList(): List<String> = listOfNotNull(sms(), dialer(), browser())
        .filter { it.isNotBlank() }
        .distinct()
}
