package com.rmc8.mionmobile.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormattersTest {
    @Test
    fun formatDurationSeconds_formatsMinutesAndHours() {
        assertEquals("0:00", formatDurationSeconds(0))
        assertEquals("0:00", formatDurationSeconds(-10))
        assertEquals("1:05", formatDurationSeconds(65))
        assertEquals("1:02:03", formatDurationSeconds(3723))
    }

    @Test
    fun formatDurationMs_truncatesToWholeSeconds() {
        assertEquals("0:00", formatDurationMs(-500))
        assertEquals("1:05", formatDurationMs(65_999))
    }

    @Test
    fun formatDate_handlesNonPositiveTimestamps() {
        assertNull(formatDate(0L))
        assertNull(formatDate(-1L))
        assertEquals("", formatHistoryDate(0L))
    }
}
