package com.burton.mqtt.domain

class EnrollPlug(
    private val create: suspend (String) -> CreatedDevice,
    private val delete: suspend (String) -> Unit,
    private val awaitOnline: suspend (String) -> Plug,
) {
    suspend fun run(
        link: ShellyLink,
        name: String,
        ssid: String?,
        wifiPassword: String?,
    ): Plug {
        val identity = link.identity()
        if (!isGen4Plug(identity.gen, identity.app, identity.model)) {
            throw EnrollmentException("This is not a Shelly Plug Gen4.")
        }
        if (!provisionAllowsRpc(identity.provision)) {
            throw EnrollmentException(
                "The plug's setup window is closed. Reset its network, power it on, and scan again.",
            )
        }
        val needsWifi = wifiNeedsSetup(link.stationIp())
        if (needsWifi && ssid.isNullOrBlank()) {
            throw EnrollmentException("This plug needs a Wi-Fi network.")
        }
        val cleaned = cleanPlugName(name)
        val created = create(cleaned)
        try {
            link.setMqtt(created.mqtt, created.password)
            if (needsWifi) {
                link.setWifi(ssid!!.trim(), wifiPassword.orEmpty())
                link.reboot()
            }
        } catch (error: Exception) {
            runCatching { delete(created.plug.id) }
            throw error
        }
        return awaitOnline(created.plug.id)
    }
}
