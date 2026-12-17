package com.burton.mqtt.data.ble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellyFramesTest {
    @Test
    fun lengthPrefixIsFourByteBigEndian() {
        assertEquals(byteArrayOf(0, 0, 0, 0).toList(), ShellyFrames.lengthPrefix(0).toList())
        assertEquals(byteArrayOf(0, 0, 1, 0).toList(), ShellyFrames.lengthPrefix(256).toList())
        assertEquals(byteArrayOf(0, 0, 0x12, 0x34).toList(), ShellyFrames.lengthPrefix(0x1234).toList())
        assertEquals(0x1234, ShellyFrames.readLength(ShellyFrames.lengthPrefix(0x1234)))
    }

    @Test
    fun chunksCoverThePayloadWithoutOverlap() {
        val payload = ByteArray(5) { it.toByte() }
        val parts = ShellyFrames.chunks(payload, 2)
        assertEquals(3, parts.size)
        assertEquals(listOf(0, 1), parts[0].map { it.toInt() })
        assertEquals(listOf(2, 3), parts[1].map { it.toInt() })
        assertEquals(listOf(4), parts[2].map { it.toInt() })
        assertTrue(ShellyFrames.chunks(ByteArray(0), 20).isEmpty())
    }

    @Test
    fun mqttConfigMatchesTheEnrollmentScript() {
        val plain = ShellyFrames.mqttConfig(
            server = "mqtt.burton.work:1883",
            user = "abc",
            pass = "p\"ass",
            topicPrefix = "burton/abc",
            tls = false,
        )
        assertTrue(plain.contains(""""server":"mqtt.burton.work:1883""""))
        assertTrue(plain.contains(""""user":"abc""""))
        assertTrue(plain.contains(""""pass":"p\"ass""""))
        assertTrue(plain.contains(""""topic_prefix":"burton/abc""""))
        assertTrue(plain.contains(""""enable_control":true"""))
        assertTrue(plain.contains(""""rpc_ntf":true"""))
        assertTrue(plain.contains(""""status_ntf":true"""))
        assertFalse(plain.contains("ssl_ca"))

        val tls = ShellyFrames.mqttConfig("mqtt.burton.work:8883", "abc", "def", "burton/abc", true)
        assertTrue(tls.contains(""""ssl_ca":"*""""))
        assertFalse(tls.contains("1883"))
    }

    @Test
    fun requestNamesBurtonAsTheSource() {
        val json = ShellyFrames.request(7, "Mqtt.SetConfig", """{"config":{}}""")
        assertTrue(json.contains(""""id":7"""))
        assertTrue(json.contains(""""src":"burton""""))
        assertTrue(json.contains(""""method":"Mqtt.SetConfig""""))
    }
}
