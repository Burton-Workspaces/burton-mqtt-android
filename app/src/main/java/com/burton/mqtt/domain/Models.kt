package com.burton.mqtt.domain

data class MqttSettings(
    val server: String,
    val user: String,
    val topicPrefix: String,
    val tls: Boolean,
)

data class Plug(
    val id: String,
    val name: String,
    val online: Boolean,
    val output: Boolean?,
    val apower: Double?,
)

data class CreatedDevice(
    val plug: Plug,
    val password: String,
    val mqtt: MqttSettings,
)

data class ShellySighting(
    val address: String,
    val name: String,
    val rssi: Int,
)

data class ShellyIdentity(
    val id: String,
    val name: String,
    val gen: Int?,
    val app: String,
    val model: String,
    val provision: String?,
)

interface ShellyLink {
    suspend fun identity(): ShellyIdentity
    suspend fun stationIp(): String?
    suspend fun setMqtt(settings: MqttSettings, password: String)
    suspend fun setWifi(ssid: String, password: String)
    suspend fun reboot()
}

class EnrollmentException(message: String) : Exception(message)

fun isShellyAdvertisement(name: String?): Boolean =
    name?.startsWith("Shelly", ignoreCase = true) == true

fun isGen4Plug(gen: Int?, app: String?, model: String?): Boolean {
    if (gen != 4) return false
    val appName = app.orEmpty()
    val modelName = model.orEmpty()
    return appName.contains("Plug", ignoreCase = true) ||
        modelName.contains("PL-", ignoreCase = true) ||
        modelName.contains("PLUG", ignoreCase = true)
}

fun provisionAllowsRpc(provision: String?): Boolean {
    val value = provision?.trim()?.lowercase().orEmpty()
    return value.isEmpty() || value == "pending" || value == "confirmed"
}

fun wifiNeedsSetup(stationIp: String?): Boolean {
    val ip = stationIp?.trim().orEmpty()
    return ip.isEmpty() || ip == "0.0.0.0" || ip.equals("null", ignoreCase = true)
}

fun cleanPlugName(name: String): String {
    val trimmed = name.trim()
    if (trimmed.isEmpty() || trimmed.length > 40 || trimmed.any { it.isISOControl() }) {
        throw EnrollmentException("Use a name up to 40 characters.")
    }
    return trimmed
}

fun suggestedPlugName(identity: ShellyIdentity): String {
    val name = identity.name.trim()
    if (name.isNotEmpty() && !name.equals(identity.id, ignoreCase = true)) {
        return name.take(40)
    }
    return "Plug"
}
