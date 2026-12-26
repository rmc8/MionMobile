package com.rmc8.mionmobile.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MionCapabilitiesTest {
    @Test
    fun parsesVersionsWithSuffixAndMissingPatch() {
        assertEquals(listOf(0, 1, 15), parseMionVersion("0.1.15"))
        assertEquals(listOf(0, 1, 15), parseMionVersion(" 0.1.15-alpha+build "))
        assertEquals(listOf(1, 2, 0), parseMionVersion("1.2"))
        assertNull(parseMionVersion("unknown"))
        assertNull(parseMionVersion("1"))
        assertNull(parseMionVersion("1.x.3"))
    }

    @Test
    fun syncEventsRequireMionPatchVersionOneTen() {
        assertFalse(mionServerSupportsSyncEvents("0.1.9"))
        assertFalse(mionServerSupportsSyncEvents("0.0.99"))
        assertFalse(mionServerSupportsSyncEvents("unknown"))
        assertTrue(mionServerSupportsSyncEvents("0.1.10"))
        assertTrue(mionServerSupportsSyncEvents("0.1.15-alpha"))
        assertTrue(mionServerSupportsSyncEvents("0.2.0"))
        assertTrue(mionServerSupportsSyncEvents("1.0.0"))
    }
}
