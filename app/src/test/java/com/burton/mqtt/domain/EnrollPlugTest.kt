package com.burton.mqtt.domain

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class EnrollPlugTest {
    @Test
    fun writesMqttBeforeWifiAndDoesNotKeepThePassword() = runBlocking {
        val link = FakeLink(ip = null)
        var deleted: String? = null
        val enroll = EnrollPlug(
            create = { name ->
                CreatedDevice(
                    plug = Plug(id = "dev", name = name, online = false, output = null, apower = null),
                    password = "one-time",
                    mqtt = MqttSettings("mqtt.burton.work:1883", "dev", "burton/dev", tls = false),
                )
            },
            delete = { deleted = it },
            awaitOnline = { id -> Plug(id, "Kitchen", online = true, output = false, apower = 0.0) },
        )
        val plug = enroll.run(link, " Kitchen ", "House", "secret")
        assertEquals(listOf("info", "wifi", "mqtt", "wifi-set", "reboot"), link.calls)
        assertEquals("one-time", link.mqttPassword)
        assertEquals("mqtt.burton.work:1883", link.mqttServer)
        assertEquals("House", link.ssid)
        assertEquals(null, deleted)
        assertTrue(plug.online)
        assertEquals("Kitchen", plug.name)
    }

    @Test
    fun skipsWifiWhenThePlugAlreadyHasAnAddress() = runBlocking {
        val link = FakeLink(ip = "10.0.0.8")
        val enroll = enroller()
        enroll.run(link, "Plug", null, null)
        assertEquals(listOf("info", "wifi", "mqtt"), link.calls)
    }

    @Test
    fun deletesTheBrokerDeviceWhenMqttWriteFails() = runBlocking {
        val link = FakeLink(ip = "10.0.0.8", failMqtt = true)
        var deleted: String? = null
        val enroll = EnrollPlug(
            create = {
                CreatedDevice(
                    Plug("dev", "Plug", false, null, null),
                    "one-time",
                    MqttSettings("host:1883", "dev", "burton/dev", false),
                )
            },
            delete = { deleted = it },
            awaitOnline = { throw AssertionError("should not wait") },
        )
        try {
            enroll.run(link, "Plug", null, null)
            fail("expected failure")
        } catch (error: EnrollmentException) {
            assertEquals("write failed", error.message)
        }
        assertEquals("dev", deleted)
        assertEquals(listOf("info", "wifi", "mqtt"), link.calls)
    }

    @Test
    fun refusesAClosedSetupWindowBeforeCreatingADevice() = runBlocking {
        val link = FakeLink(ip = null, provision = "complete")
        var created = false
        val enroll = EnrollPlug(
            create = {
                created = true
                throw AssertionError("created")
            },
            delete = {},
            awaitOnline = { throw AssertionError("waited") },
        )
        try {
            enroll.run(link, "Plug", "House", "secret")
            fail("expected refusal")
        } catch (error: EnrollmentException) {
            assertTrue(error.message!!.contains("setup window"))
        }
        assertEquals(false, created)
        assertEquals(listOf("info"), link.calls)
    }

    private fun enroller() = EnrollPlug(
        create = {
            CreatedDevice(
                Plug("dev", "Plug", false, null, null),
                "one-time",
                MqttSettings("host:1883", "dev", "burton/dev", false),
            )
        },
        delete = {},
        awaitOnline = { Plug(it, "Plug", true, false, null) },
    )

    private class FakeLink(
        private val ip: String?,
        private val provision: String = "pending",
        private val failMqtt: Boolean = false,
    ) : ShellyLink {
        val calls = mutableListOf<String>()
        var mqttPassword: String? = null
        var mqttServer: String? = null
        var ssid: String? = null

        override suspend fun identity(): ShellyIdentity {
            calls += "info"
            return ShellyIdentity("id", "Kitchen", 4, "PlugUSG4", "S3PL-00112US", provision)
        }

        override suspend fun stationIp(): String? {
            calls += "wifi"
            return ip
        }

        override suspend fun setMqtt(settings: MqttSettings, password: String) {
            calls += "mqtt"
            mqttPassword = password
            mqttServer = settings.server
            if (failMqtt) throw EnrollmentException("write failed")
        }

        override suspend fun setWifi(ssid: String, password: String) {
            calls += "wifi-set"
            this.ssid = ssid
        }

        override suspend fun reboot() {
            calls += "reboot"
        }
    }
}
