package com.maknoon.mizan.core.domain.saver

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * When Mizan speaks up, and — more importantly — when it stays quiet (docs/16 §2, 8.1).
 *
 * The feature's whole cost is interruption. A question about an app the operator already allowed,
 * or a second question about one they just asked to keep blocked, is what turns a guard into a nag.
 */
class SmartWindowOfferTest {

    private val managed = setOf("com.example.video", "com.example.chat", "com.example.game")
    private val self = "com.maknoon.mizan"

    private fun offer(
        foreground: String?,
        allowed: Set<String> = emptySet(),
        muted: Set<String> = emptySet(),
        managedPackages: Collection<String> = managed,
        systemPackages: Set<String> = emptySet(),
    ) = smartWindowOffer(
        foreground = foreground,
        managedPackages = managedPackages,
        allowedPackages = allowed,
        mutedPackages = muted,
        selfPackage = self,
        systemPackages = systemPackages,
    )

    @Test
    fun `a blocked managed app earns a question`() {
        assertThat(offer("com.example.video")?.packageName).isEqualTo("com.example.video")
    }

    @Test
    fun `nothing in front means no question`() {
        assertThat(offer(null)).isNull()
    }

    @Test
    fun `an allowed app is not questioned`() {
        assertThat(offer("com.example.chat", allowed = setOf("com.example.chat"))).isNull()
    }

    @Test
    fun `a muted app is not questioned again in the same session`() {
        assertThat(offer("com.example.game", muted = setOf("com.example.game"))).isNull()
    }

    @Test
    fun `muting one app does not silence another`() {
        assertThat(offer("com.example.video", muted = setOf("com.example.game")))
            .isNotNull()
    }

    @Test
    fun `mizan never questions itself`() {
        assertThat(offer(self, managedPackages = managed + self)).isNull()
    }

    @Test
    fun `the launcher and system ui fall out because they are not managed`() {
        assertThat(offer("com.android.launcher3")).isNull()
        assertThat(offer("com.android.systemui")).isNull()
    }

    @Test
    fun `the home screen is never questioned even when it holds internet permission`() {
        // Found on the device: One UI Home declares INTERNET, so it arrived as a managed app and
        // was asked about every time the operator pressed home. The resolver names it, and the
        // name is what keeps the question off the launcher.
        val launcher = "com.sec.android.app.launcher"
        assertThat(
            offer(launcher, managedPackages = managed + launcher, systemPackages = setOf(launcher)),
        ).isNull()
    }

    @Test
    fun `excluding the launcher does not silence the app beside it`() {
        val launcher = "com.sec.android.app.launcher"
        assertThat(
            offer(
                "com.example.video",
                managedPackages = managed + launcher,
                systemPackages = setOf(launcher),
            ),
        ).isNotNull()
    }

    @Test
    fun `a framework uid is not a managed app`() {
        assertThat(offer("com.android.shell")).isNull()
    }

    @Test
    fun `an app without internet permission is not questioned`() {
        // It can never enter the tunnel, so a question about it would be about nothing.
        assertThat(offer("com.example.offline", managedPackages = managed)).isNull()
    }

    @Test
    fun `a new app earns exactly one question`() {
        assertThat(
            shouldAskAboutNewApp("com.example.video", false, self, emptySet()),
        ).isTrue()
    }

    @Test
    fun `an update is not a new app`() {
        // PACKAGE_ADDED re-fires with EXTRA_REPLACING on every update; asking then would flood.
        assertThat(
            shouldAskAboutNewApp("com.example.video", true, self, emptySet()),
        ).isFalse()
    }

    @Test
    fun `a reinstalled app that is already allowed is not asked about`() {
        assertThat(
            shouldAskAboutNewApp("com.example.video", false, self, setOf("com.example.video")),
        ).isFalse()
    }

    @Test
    fun `mizan is never asked about as a new app`() {
        assertThat(shouldAskAboutNewApp(self, false, self, emptySet())).isFalse()
    }

    @Test
    fun `systemui and keyboards are system surfaces, not apps to question`() {
        val system = setOf("com.android.systemui", "com.example.keyboard")
        assertThat(offer("com.android.systemui", managedPackages = managed + "com.android.systemui", systemPackages = system)).isNull()
        assertThat(offer("com.example.keyboard", managedPackages = managed + "com.example.keyboard", systemPackages = system)).isNull()
        assertThat(offer("com.example.video", managedPackages = managed, systemPackages = system)).isNotNull()
    }

    @Test
    fun `a broadcast without a package asks nothing`() {
        assertThat(shouldAskAboutNewApp(null, false, self, emptySet())).isFalse()
        assertThat(shouldAskAboutNewApp("  ", false, self, emptySet())).isFalse()
    }
}
