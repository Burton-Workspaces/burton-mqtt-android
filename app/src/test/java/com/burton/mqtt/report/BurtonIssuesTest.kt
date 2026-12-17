package com.burton.mqtt.report

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BurtonIssuesTest {
    @Test
    fun catalogPackageStripsDebugSuffix() {
        assertEquals("com.burton.mqtt", BurtonIssues.catalogPackage("com.burton.mqtt.debug"))
        assertEquals("com.burton.mqtt", BurtonIssues.catalogPackage("com.burton.mqtt"))
    }

    @Test
    fun newIssueUriUsesCatalogPackage() {
        assertEquals(
            "burtonissues://new?package=com.burton.mqtt",
            BurtonIssues.newIssueUri("com.burton.mqtt.debug"),
        )
    }
}

class ShakeDetectorTest {
    @Test
    fun twoPeaksWithinWindowFireOnce() {
        var now = 0L
        var fired = 0
        val detector = ShakeDetector(nowMs = { now }, onShake = { fired += 1 })
        assertFalse(detector.onAcceleration(20f, 20f, 20f))
        now = 200
        assertTrue(detector.onAcceleration(20f, 20f, 20f))
        assertEquals(1, fired)
    }
}
