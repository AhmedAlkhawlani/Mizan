package com.maknoon.mizan.core.domain.saver

import org.junit.Assert.assertEquals
import org.junit.Test

class FlowOwnerCacheTest {

    @Test
    fun `a stored flow answers with its owner`() {
        val cache = FlowOwnerCache()
        cache.put(42L, 10_123)
        assertEquals(10_123, cache.get(42L))
    }

    @Test
    fun `an unknown flow answers zero`() {
        assertEquals(0, FlowOwnerCache().get(42L))
    }

    @Test
    fun `replacing an owner keeps one entry`() {
        val cache = FlowOwnerCache()
        cache.put(7L, 10_001)
        cache.put(7L, 10_002)
        assertEquals(10_002, cache.get(7L))
        assertEquals(1, cache.count)
    }

    /**
     * Every retry from a blocked app opens a new source port, so the cache fills with short-lived
     * flows; it has to keep answering correctly after growing several times.
     */
    @Test
    fun `growing keeps every earlier answer`() {
        val cache = FlowOwnerCache(maxEntries = 8)
        val expected = HashMap<Long, Int>()
        repeat(500) { i ->
            val key = i.toLong() * 2_654_435_761L
            val owner = 10_000 + i
            cache.put(key, owner)
            expected[key] = owner
        }
        expected.forEach { (key, owner) -> assertEquals(owner, cache.get(key)) }
        assertEquals(expected.size, cache.count)
    }

    @Test
    fun `zero is never stored as an owner`() {
        val cache = FlowOwnerCache()
        cache.put(5L, 0)
        assertEquals(0, cache.get(5L))
        assertEquals(0, cache.count)
    }

    @Test
    fun `clear empties the table`() {
        val cache = FlowOwnerCache()
        cache.put(1L, 10_001)
        cache.clear()
        assertEquals(0, cache.get(1L))
        assertEquals(0, cache.count)
    }

    /** Keys that differ only in the high bits must not collide in the table's low bits. */
    @Test
    fun `keys spread across the table still resolve`() {
        val cache = FlowOwnerCache()
        // `1L shl n` wraps above 63 in Kotlin, so the high bits are set explicitly instead.
        val keys = (1..200).map { it.toLong() shl 40 }
        keys.forEachIndexed { i, key -> cache.put(key, 20_000 + i) }
        keys.forEachIndexed { i, key -> assertEquals(20_000 + i, cache.get(key)) }
    }
}
