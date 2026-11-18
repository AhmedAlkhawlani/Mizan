package com.maknoon.mizan.core.domain.usage

import org.junit.Assert.assertEquals
import org.junit.Test

class GuardListTest {

    private val day = 24L * 60L * 60L * 1000L
    private val now = 1_700_000_000_000L

    @Test
    fun `the default order is heaviest first`() {
        val rows = guardRows(
            rows = listOf(
                row("com.small", "Small", bytes = 10L),
                row("com.heavy", "Heavy", bytes = 900L),
                row("com.middle", "Middle", bytes = 100L),
            ),
            filter = GuardFilter.ALL,
            sort = GuardSort.HEAVIEST,
            nowMillis = now,
        )
        assertEquals(listOf("com.heavy", "com.middle", "com.small"), rows.map { it.packageName })
    }

    /** An unmeasured app is not a zero-byte app, so it goes last instead of tying with one. */
    @Test
    fun `unmeasured apps fall below measured ones and sort by name among themselves`() {
        val rows = guardRows(
            rows = listOf(
                row("com.zebra", "Zebra", bytes = null),
                row("com.alpha", "Alpha", bytes = null),
                row("com.measured", "Measured", bytes = 1L),
            ),
            filter = GuardFilter.ALL,
            sort = GuardSort.HEAVIEST,
            nowMillis = now,
        )
        assertEquals(
            listOf("com.measured", "com.alpha", "com.zebra"),
            rows.map { it.packageName },
        )
    }

    @Test
    fun `the name sort ignores case`() {
        val rows = guardRows(
            rows = listOf(
                row("com.b", "banana", bytes = 900L),
                row("com.a", "Apple", bytes = 1L),
            ),
            filter = GuardFilter.ALL,
            sort = GuardSort.NAME,
            nowMillis = now,
        )
        assertEquals(listOf("com.a", "com.b"), rows.map { it.packageName })
    }

    @Test
    fun `the blocked chip keeps only blocked apps`() {
        val rows = guardRows(
            rows = listOf(
                row("com.a", "A", bytes = 5L, blocked = true),
                row("com.b", "B", bytes = 9L, blocked = false),
            ),
            filter = GuardFilter.BLOCKED,
            sort = GuardSort.HEAVIEST,
            nowMillis = now,
        )
        assertEquals(listOf("com.a"), rows.map { it.packageName })
    }

    @Test
    fun `the heaviest chip drops apps without a measurement`() {
        val rows = guardRows(
            rows = listOf(
                row("com.a", "A", bytes = 0L),
                row("com.b", "B", bytes = null),
                row("com.c", "C", bytes = 7L),
            ),
            filter = GuardFilter.HEAVIEST,
            sort = GuardSort.NAME,
            nowMillis = now,
        )
        // The chip ranks, so it overrides the name sort the toggle was left on.
        assertEquals(listOf("com.c"), rows.map { it.packageName })
    }

    @Test
    fun `the recent chip keeps what was installed inside the window`() {
        val rows = guardRows(
            rows = listOf(
                row("com.new", "New", bytes = 1L, installedAt = now - 2 * day),
                row("com.old", "Old", bytes = 1L, installedAt = now - 30 * day),
                row("com.unknown", "Unknown", bytes = 1L, installedAt = 0L),
            ),
            filter = GuardFilter.RECENT,
            sort = GuardSort.HEAVIEST,
            nowMillis = now,
        )
        assertEquals(listOf("com.new"), rows.map { it.packageName })
    }

    @Test
    fun `an empty list stays empty`() {
        assertEquals(
            emptyList<GuardRow>(),
            guardRows(emptyList(), GuardFilter.ALL, GuardSort.HEAVIEST, now),
        )
    }

    private fun row(
        packageName: String,
        label: String,
        bytes: Long?,
        installedAt: Long = now - 100 * day,
        blocked: Boolean = false,
    ) = GuardRow(
        packageName = packageName,
        label = label,
        bytesToday = bytes,
        installedAt = installedAt,
        blocked = blocked,
    )
}
