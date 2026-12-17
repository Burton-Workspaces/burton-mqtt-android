package com.burton.mqtt.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class MqttJsonTest {
    @Test
    fun createdDeviceKeepsTheOneTimePasswordBesideMqtt() {
        val created = MqttJson.created(
            """
            {
              "device": {"id":"abc","name":"Kitchen","online":false,"output":null,"apower":null},
              "password":"secret",
              "script":"ignored",
              "mqtt": {"server":"mqtt.burton.work:8883","user":"abc","topicPrefix":"burton/abc","tls":true}
            }
            """.trimIndent(),
        )
        assertEquals("secret", created.password)
        assertEquals("mqtt.burton.work:8883", created.mqtt.server)
        assertEquals("burton/abc", created.mqtt.topicPrefix)
        assertEquals(true, created.mqtt.tls)
        assertEquals("Kitchen", created.plug.name)
        assertNull(created.plug.output)
    }

    @Test
    fun plugListReadsPowerAndOnline() {
        val plugs = MqttJson.plugs(
            """{"devices":[{"id":"abc","name":"Kitchen","online":true,"output":true,"apower":12.5}]}""",
        )
        assertEquals(1, plugs.size)
        assertEquals(true, plugs[0].online)
        assertEquals(true, plugs[0].output)
        assertEquals(12.5, plugs[0].apower!!, 0.001)
        assertFalse(MqttJson.plug("""{"id":"abc","name":"Kitchen","online":false}""").online)
    }
}
