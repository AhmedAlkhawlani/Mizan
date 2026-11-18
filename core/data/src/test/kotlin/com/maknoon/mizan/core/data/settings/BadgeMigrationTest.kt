package com.maknoon.mizan.core.data.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.2.0 changed the badge default to "unit under the figure", but only for fresh installs. The
 * first attempt asked whether any preference had been written, and onboarding writes one seconds
 * after a clean install — so the second launch of a new install was pinned to the old shape. These
 * cases pin the signal that replaced it.
 */
class BadgeMigrationTest {

    private val minute = 60_000L

    @Test
    fun `a package installed and not updated is a fresh install`() {
        assertFalse(isUpdatedInstall(firstInstallTime = 1_000L, lastUpdateTime = 1_000L))
    }

    @Test
    fun `the seconds an installer adds do not count as an update`() {
        assertFalse(isUpdatedInstall(firstInstallTime = 1_000L, lastUpdateTime = 1_000L + 5_000L))
    }

    @Test
    fun `a package whose update time moved past the window was updated`() {
        assertTrue(isUpdatedInstall(firstInstallTime = 0L, lastUpdateTime = 10 * minute))
    }

    /** A platform that refuses to answer must not be read as "this is an update". */
    @Test
    fun `two zero timestamps are not an update`() {
        assertFalse(isUpdatedInstall(firstInstallTime = 0L, lastUpdateTime = 0L))
    }
}
