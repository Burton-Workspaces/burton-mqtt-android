package com.burton.mqtt.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlugFilterTest {
    @Test
    fun advertisementNameStartsWithShelly() {
        assertTrue(isShellyAdvertisement("ShellyPlugUSG4-AABBCCDDEEFF"))
        assertTrue(isShellyAdvertisement("shellyplus1-abc"))
        assertFalse(isShellyAdvertisement("Plug"))
        assertFalse(isShellyAdvertisement(null))
    }

    @Test
    fun onlyGen4PlugsAreAccepted() {
        assertTrue(isGen4Plug(4, "PlugUSG4", "S3PL-00112US"))
        assertTrue(isGen4Plug(4, "Other", "S4PL-0001"))
        assertFalse(isGen4Plug(2, "PlugUSG4", "SNSW-001P16EU"))
        assertFalse(isGen4Plug(4, "Plus1", "SNSW-001X16EU"))
        assertFalse(isGen4Plug(null, "PlugUSG4", "S3PL-00112US"))
    }

    @Test
    fun setupWindowAndWifi() {
        assertTrue(provisionAllowsRpc("pending"))
        assertTrue(provisionAllowsRpc("confirmed"))
        assertTrue(provisionAllowsRpc(null))
        assertFalse(provisionAllowsRpc("complete"))
        assertFalse(provisionAllowsRpc("locked"))
        assertTrue(wifiNeedsSetup(null))
        assertTrue(wifiNeedsSetup(""))
        assertTrue(wifiNeedsSetup("0.0.0.0"))
        assertFalse(wifiNeedsSetup("192.168.1.20"))
    }

    @Test
    fun suggestedNameIgnoresTheDeviceId() {
        val named = ShellyIdentity("shellyplug-1", "Kitchen", 4, "PlugUSG4", "S3PL-00112US", "pending")
        assertEquals("Kitchen", suggestedPlugName(named))
        val unnamed = named.copy(name = "shellyplug-1")
        assertEquals("Plug", suggestedPlugName(unnamed))
    }
}
