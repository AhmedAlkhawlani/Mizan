package com.maknoon.mizan.core.domain.saver

/**
 * A tiny fixed-purpose map from a packet flow key to an owning uid, with no boxing.
 *
 * The tunnel asks this question once per packet. `HashMap<Long, Int>` would box a `Long` on every
 * lookup — at a few thousand packets a second that is the same garbage the counter used to make,
 * which measured as a third of a core while the phone was offline. Open addressing over two
 * primitive arrays keeps the whole loop allocation-free.
 *
 * `0` marks an empty slot, which is safe because a real owner is a package uid (10000 and up) and
 * the platform's "no owner" answer is `-1`.
 */
class FlowOwnerCache(private val maxEntries: Int = DEFAULT_MAX_ENTRIES) {

    private var keys = LongArray(minCapacityFor(maxEntries))
    private var owners = IntArray(minCapacityFor(maxEntries))
    private var size = 0

    /** The cached owner, or 0 when this flow has not been resolved yet. */
    fun get(key: Long): Int {
        val mask = keys.size - 1
        var slot = index(key, mask)
        while (true) {
            val owner = owners[slot]
            if (owner == 0) return 0
            if (keys[slot] == key) return owner
            slot = (slot + 1) and mask
        }
    }

    /** Stores [owner] for [key]; a repeat answer for the same flow replaces the old one. */
    fun put(key: Long, owner: Int) {
        if (owner == 0) return
        if (size >= keys.size * LOAD_NUMERATOR / LOAD_DENOMINATOR) grow()
        val mask = keys.size - 1
        var slot = index(key, mask)
        while (true) {
            when (val existing = owners[slot]) {
                0 -> {
                    keys[slot] = key
                    owners[slot] = owner
                    size++
                    return
                }

                else -> if (keys[slot] == key) {
                    owners[slot] = owner
                    return
                }
            }
            slot = (slot + 1) and mask
        }
    }

    fun clear() {
        keys.fill(0)
        owners.fill(0)
        size = 0
    }

    val count: Int get() = size

    private fun grow() {
        val oldKeys = keys
        val oldOwners = owners
        keys = LongArray(oldKeys.size * 2)
        owners = IntArray(oldOwners.size * 2)
        size = 0
        val mask = keys.size - 1
        for (i in oldKeys.indices) {
            val owner = oldOwners[i]
            if (owner == 0) continue
            var slot = index(oldKeys[i], mask)
            while (owners[slot] != 0) slot = (slot + 1) and mask
            keys[slot] = oldKeys[i]
            owners[slot] = owner
            size++
        }
    }

    private fun index(key: Long, mask: Int): Int {
        // Fibonacci hashing spreads the low bits a flow key shares across the table.
        val mixed = key * GOLDEN_RATIO
        return (mixed xor (mixed ushr 32)).toInt() and mask
    }

    private fun minCapacityFor(entries: Int): Int {
        var capacity = MIN_CAPACITY
        while (capacity * LOAD_NUMERATOR / LOAD_DENOMINATOR < entries) capacity *= 2
        return capacity
    }

    private companion object {
        const val DEFAULT_MAX_ENTRIES = 4096
        const val MIN_CAPACITY = 64
        const val LOAD_NUMERATOR = 3
        const val LOAD_DENOMINATOR = 4
        const val GOLDEN_RATIO = -0x61c8864680b583ebL
    }
}
