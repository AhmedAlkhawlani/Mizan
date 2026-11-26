package com.maknoon.mizan.core.domain.saver

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * An admission is a deadline, not a mode (docs/16 §2, 8.1). These tests pin the two ways one ends:
 * the grace runs out after the operator leaves the app, or the temporary duration is spent.
 */
class SmartGrantsTest {

    private val now = 1_000_000L

    @Test
    fun `an empty holder admits nothing`() {
        assertThat(SmartGrants().activeAt(now)).isEmpty()
        assertThat(SmartGrants().isEmpty).isTrue()
    }

    @Test
    fun `a renewed session admits the app immediately`() {
        val grants = SmartGrants().renewed("com.example.video", now)
        assertThat(grants.activeAt(now)).containsExactly("com.example.video")
    }

    @Test
    fun `a session survives exactly until its grace elapses`() {
        val grants = SmartGrants().renewed("com.example.video", now)
        val deadline = now + SESSION_GRACE_MILLIS
        assertThat(grants.isActive("com.example.video", deadline - 1)).isTrue()
        assertThat(grants.isActive("com.example.video", deadline)).isFalse()
    }

    @Test
    fun `renewing pushes the deadline forward`() {
        val first = SmartGrants().renewed("com.example.video", now)
        val later = first.renewed("com.example.video", now + 10_000L)
        assertThat(later.sessionDeadlines["com.example.video"])
            .isEqualTo(now + 10_000L + SESSION_GRACE_MILLIS)
    }

    @Test
    fun `a session does not leak to another app`() {
        val grants = SmartGrants().renewed("com.example.video", now)
        assertThat(grants.isActive("com.example.chat", now)).isFalse()
    }

    @Test
    fun `a temporary grant lasts its whole duration`() {
        val grants = SmartGrants().withTemporary("com.example.video", now + 15 * 60_000L)
        assertThat(grants.isActive("com.example.video", now + 14 * 60_000L)).isTrue()
        assertThat(grants.isActive("com.example.video", now + 15 * 60_000L)).isFalse()
    }

    @Test
    fun `both kinds appear in the active set`() {
        val grants = SmartGrants()
            .renewed("com.example.video", now)
            .withTemporary("com.example.chat", now + 60_000L)
        assertThat(grants.activeAt(now)).containsExactly("com.example.video", "com.example.chat")
    }

    @Test
    fun `an ended admission leaves both maps`() {
        val grants = SmartGrants()
            .renewed("com.example.video", now)
            .withTemporary("com.example.video", now + 60_000L)
            .without("com.example.video")
        assertThat(grants.activeAt(now)).isEmpty()
        assertThat(grants.isEmpty).isTrue()
    }

    @Test
    fun `pruning drops expired deadlines and keeps live ones`() {
        val grants = SmartGrants()
            .renewed("com.example.video", now)
            .withTemporary("com.example.chat", now + 60_000L)
        val pruned = grants.pruned(now + SESSION_GRACE_MILLIS)
        assertThat(pruned.sessionDeadlines).isEmpty()
        assertThat(pruned.temporaryUntil).containsKey("com.example.chat")
    }

    @Test
    fun `pruning everything leaves an empty holder`() {
        val grants = SmartGrants().renewed("com.example.video", now).pruned(now + 1_000_000L)
        assertThat(grants.isEmpty).isTrue()
    }

    @Test
    fun `widening a list adds the admitted apps and keeps the operator's own`() {
        val list = FirewallList(id = "general", name = "", packages = setOf("com.example.chat"))
        val widened = withGrants(list, SmartGrants().renewed("com.example.video", now), now)
        assertThat(widened.packages).containsExactly("com.example.chat", "com.example.video")
    }

    @Test
    fun `widening with no admissions returns the list untouched`() {
        val list = FirewallList(id = "general", name = "", packages = setOf("com.example.chat"))
        assertThat(withGrants(list, SmartGrants(), now)).isSameInstanceAs(list)
    }

    @Test
    fun `widening never mutates the stored list`() {
        val packages = setOf("com.example.chat")
        val list = FirewallList(id = "general", name = "", packages = packages)
        withGrants(list, SmartGrants().withTemporary("com.example.video", now + 60_000L), now)
        assertThat(list.packages).containsExactly("com.example.chat")
    }

    @Test
    fun `an expired grant stops widening the list`() {
        val list = FirewallList(id = "general", name = "", packages = emptySet())
        val grants = SmartGrants().withTemporary("com.example.video", now + 1_000L)
        assertThat(withGrants(list, grants, now + 2_000L).packages).isEmpty()
    }

    @Test
    fun `every offered duration is honoured`() {
        TEMPORARY_DURATIONS_MINUTES.forEach { minutes ->
            assertThat(normalizedTemporaryMinutes(minutes)).isEqualTo(minutes)
        }
    }

    @Test
    fun `an unknown duration falls back to the default instead of zero`() {
        assertThat(normalizedTemporaryMinutes(0)).isEqualTo(DEFAULT_TEMPORARY_MINUTES)
        assertThat(normalizedTemporaryMinutes(-5)).isEqualTo(DEFAULT_TEMPORARY_MINUTES)
        assertThat(normalizedTemporaryMinutes(999)).isEqualTo(DEFAULT_TEMPORARY_MINUTES)
    }
}
