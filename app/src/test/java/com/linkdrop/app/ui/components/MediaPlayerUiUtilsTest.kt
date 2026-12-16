package com.linkdrop.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaPlayerUiUtilsTest {

    @Test
    fun `formatDurationMs formats seconds, minutes, and hours cleanly`() {
        assertEquals("0:00", MediaPlayerUiUtils.formatDurationMs(-100L))
        assertEquals("0:00", MediaPlayerUiUtils.formatDurationMs(0L))
        assertEquals("0:09", MediaPlayerUiUtils.formatDurationMs(9_000L))
        assertEquals("2:05", MediaPlayerUiUtils.formatDurationMs(125_000L))
        assertEquals("1:01:05", MediaPlayerUiUtils.formatDurationMs(3_665_000L))
    }

    @Test
    fun `calculateProgressFraction handles zero duration and clamps bounds`() {
        assertEquals(0f, MediaPlayerUiUtils.calculateProgressFraction(500L, 0L), 0.0001f)
        assertEquals(0.5f, MediaPlayerUiUtils.calculateProgressFraction(500L, 1000L), 0.0001f)
        assertEquals(1f, MediaPlayerUiUtils.calculateProgressFraction(1500L, 1000L), 0.0001f)
        assertEquals(0f, MediaPlayerUiUtils.calculateProgressFraction(-50L, 1000L), 0.0001f)
    }
}