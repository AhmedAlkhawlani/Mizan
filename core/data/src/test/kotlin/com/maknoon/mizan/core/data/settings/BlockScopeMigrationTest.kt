package com.maknoon.mizan.core.data.settings

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import com.maknoon.mizan.core.domain.saver.BlockScope
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The block scope replaced a boolean (`data_saver_protect_every_network`). An install that never
 * wrote a scope must land on the same behaviour it had before the update, so these three cases
 * are the whole migration.
 */
class BlockScopeMigrationTest {

    private val protectEveryNetwork = booleanPreferencesKey("data_saver_protect_every_network")

    @Test
    fun `an install that never chose anything gets every network`() {
        assertEquals(BlockScope.ALL, legacyBlockScope(preferencesOf()))
    }

    @Test
    fun `an operator who left the switch on keeps every network`() {
        assertEquals(
            BlockScope.ALL,
            legacyBlockScope(preferencesOf(protectEveryNetwork to true)),
        )
    }

    /** The switch off meant "metered connections only"; the cellular transport is that intent. */
    @Test
    fun `an operator who turned the switch off keeps a cellular scope`() {
        assertEquals(
            BlockScope.CELLULAR,
            legacyBlockScope(preferencesOf(protectEveryNetwork to false)),
        )
    }
}
