package com.maknoon.mizan.core.domain.saver

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * The foreground rule (docs/16 §2, 8.1).
 *
 * Polling every two seconds means most windows contain no resume event, so "nothing new" must mean
 * "the app is still the same one" — the single mistake that would make the window flash every other
 * second or never appear at all.
 */
class ForegroundTrackerTest {

    @Test
    fun `an empty window keeps the app that was already in front`() {
        assertThat(nextForeground("com.example.video", emptyList()))
            .isEqualTo("com.example.video")
    }

    @Test
    fun `an empty window with nothing known stays unknown`() {
        assertThat(nextForeground(null, emptyList())).isNull()
    }

    @Test
    fun `a single resume event becomes the foreground app`() {
        val events = listOf(ForegroundEvent("com.example.video", 10L))
        assertThat(nextForeground(null, events)).isEqualTo("com.example.video")
    }

    @Test
    fun `the latest of several events wins`() {
        val events = listOf(
            ForegroundEvent("com.example.video", 30L),
            ForegroundEvent("com.example.chat", 10L),
            ForegroundEvent("com.example.game", 20L),
        )
        assertThat(nextForeground(null, events)).isEqualTo("com.example.video")
    }

    @Test
    fun `the platform may hand the events back out of order`() {
        val events = listOf(
            ForegroundEvent("com.example.game", 20L),
            ForegroundEvent("com.example.video", 30L),
        )
        assertThat(nextForeground(null, events)).isEqualTo("com.example.video")
    }

    @Test
    fun `a blank package never becomes the foreground app`() {
        val events = listOf(ForegroundEvent("", 40L), ForegroundEvent("com.example.chat", 10L))
        assertThat(nextForeground(null, events)).isEqualTo("com.example.chat")
    }

    @Test
    fun `a blank package does not erase what is known`() {
        assertThat(nextForeground("com.example.video", listOf(ForegroundEvent("", 40L))))
            .isEqualTo("com.example.video")
    }

    @Test
    fun `leaving to the launcher is a foreground change like any other`() {
        // That is what ends a session: the home screen is the new front, so the app stops being
        // renewed and its grace runs out. No special case is needed for "the user pressed home".
        val events = listOf(ForegroundEvent("com.android.launcher3", 50L))
        assertThat(nextForeground("com.example.video", events)).isEqualTo("com.android.launcher3")
    }
}
