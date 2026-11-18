package com.maknoon.mizan.core.domain.usage

/**
 * One row of the guard list, before the screen decides how to draw it.
 *
 * [bytesToday] is null when the platform has no measurement for the package, never zero: an app
 * that has not been measured is not an app that used nothing, and the two sort differently.
 * [installedAt] is 0 when the platform did not report an install time.
 */
data class GuardRow(
    val packageName: String,
    val label: String,
    val bytesToday: Long?,
    val installedAt: Long,
    val blocked: Boolean,
)

/** The chips above the list. */
enum class GuardFilter {
    ALL,
    BLOCKED,

    /** Only apps with a measurement, heaviest first — the answer to "what is eating my data". */
    HEAVIEST,

    /** Installed within [RECENT_WINDOW_DAYS], newest first. */
    RECENT,
}

enum class GuardSort {
    /** Heaviest first; apps with no measurement fall to the bottom, alphabetically. */
    HEAVIEST,
    NAME,
}

/** Two weeks: long enough to cover "I just set this phone up", short enough to stay useful. */
const val RECENT_WINDOW_DAYS = 14

/**
 * Applies the chip and the sort to the raw list (docs/16 §4).
 *
 * A 270-row alphabetical list is not a list an operator can act on: the apps worth blocking are
 * the ones that used the most, and they were somewhere in the middle. The alphabetical order
 * stays available, but it is no longer the default.
 */
fun guardRows(
    rows: List<GuardRow>,
    filter: GuardFilter,
    sort: GuardSort,
    nowMillis: Long,
    recentWindowMillis: Long = RECENT_WINDOW_DAYS * 24L * 60L * 60L * 1000L,
): List<GuardRow> {
    val filtered = rows.filter { row ->
        when (filter) {
            GuardFilter.ALL -> true
            GuardFilter.BLOCKED -> row.blocked
            GuardFilter.HEAVIEST -> row.bytesToday != null && row.bytesToday > 0L
            GuardFilter.RECENT ->
                row.installedAt > 0L && nowMillis - row.installedAt <= recentWindowMillis
        }
    }
    // "Heaviest" is a ranking, so it carries its own order whatever the sort toggle says.
    val effectiveSort = if (filter == GuardFilter.HEAVIEST) GuardSort.HEAVIEST else sort
    return when (effectiveSort) {
        // -1 puts the unmeasured rows below every measured one without inventing a zero.
        GuardSort.HEAVIEST -> filtered.sortedWith(
            compareByDescending<GuardRow> { it.bytesToday ?: -1L }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label },
        )

        GuardSort.NAME -> filtered.sortedWith(
            compareBy(String.CASE_INSENSITIVE_ORDER) { it.label },
        )
    }
}
