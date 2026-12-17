package com.burton.mqtt.ui.plugs

import com.burton.mqtt.domain.Plug
import org.junit.Assert.assertEquals
import org.junit.Test

class StatusLineTest {
    @Test
    fun offlineAndWatts() {
        val offline = Plug("a", "Kitchen", online = false, output = null, apower = null)
        assertEquals("Offline", statusLine(offline))
        val online = offline.copy(online = true, apower = 12.0)
        assertEquals("Online · 12 W", statusLine(online))
        assertEquals("Online · 12.5 W", statusLine(online.copy(apower = 12.5)))
        assertEquals("Online", statusLine(online.copy(apower = null)))
    }
}
