package com.maknoon.mizan.testing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.app.ActivityOptionsCompat
import com.maknoon.mizan.app.AppLanguage
import com.maknoon.mizan.app.LanguagePreference
import com.maknoon.mizan.app.LocalizedDirection
import com.maknoon.mizan.core.designsystem.theme.MizanTheme

/**
 * Wraps a screen the way the app does, for JVM Compose tests.
 *
 * `createComposeRule` launches a plain ComponentActivity, which has neither the app's
 * `attachBaseContext` language override nor the dark-only theme. This helper supplies both:
 * it writes the language choice, provides a context resolved for that language (so
 * `stringResource` follows it), and applies [LocalizedDirection] and the dark theme. [fontScale]
 * simulates the system font-size setting without changing the host configuration.
 */
@Composable
fun TestApp(
    language: String = AppLanguage.ARABIC,
    fontScale: Float = 1f,
    content: @Composable () -> Unit,
) {
    val base = LocalContext.current
    val localized = remember(language, base) {
        LanguagePreference.set(base, language)
        AppLanguage.localized(base)
    }
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalContext provides localized,
        LocalDensity provides Density(density.density, fontScale),
        // Screens that request a permission compose rememberLauncherForActivityResult; the plain
        // test activity does not provide an owner, and the tests never launch the contract.
        LocalActivityResultRegistryOwner provides TestRegistryOwner,
    ) {
        LocalizedDirection {
            MizanTheme(darkTheme = true, dynamicColor = false) {
                content()
            }
        }
    }
}

private object TestRegistryOwner : ActivityResultRegistryOwner {
    override val activityResultRegistry: ActivityResultRegistry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(
            requestCode: Int,
            contract: ActivityResultContract<I, O>,
            input: I,
            options: ActivityOptionsCompat?,
        ) = Unit
    }
}
