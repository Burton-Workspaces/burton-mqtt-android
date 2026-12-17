package com.burton.mqtt.data.api

import com.burton.mqtt.domain.CreatedDevice
import com.burton.mqtt.domain.MqttSettings
import com.burton.mqtt.domain.Plug
import org.json.JSONObject

object MqttJson {
    fun plugs(body: String): List<Plug> {
        val array = JSONObject(body).getJSONArray("devices")
        return List(array.length()) { index -> plugObject(array.getJSONObject(index)) }
    }

    fun plug(body: String): Plug = plugObject(JSONObject(body))

    fun created(body: String): CreatedDevice {
        val root = JSONObject(body)
        val mqtt = mqttObject(root.getJSONObject("mqtt"))
        return CreatedDevice(
            plug = plugObject(root.getJSONObject("device")),
            password = root.getString("password"),
            mqtt = mqtt,
        )
    }

    fun errorMessage(body: String, fallback: String): String {
        if (body.isBlank()) return fallback
        return runCatching { JSONObject(body).optString("error", fallback) }.getOrDefault(fallback)
    }

    private fun plugObject(obj: JSONObject): Plug = Plug(
        id = obj.getString("id"),
        name = obj.optString("name"),
        online = obj.optBoolean("online", false),
        output = obj.nullableBoolean("output"),
        apower = obj.nullableDouble("apower"),
    )

    private fun mqttObject(obj: JSONObject): MqttSettings = MqttSettings(
        server = obj.getString("server"),
        user = obj.getString("user"),
        topicPrefix = obj.getString("topicPrefix"),
        tls = obj.optBoolean("tls", false),
    )

    private fun JSONObject.nullableDouble(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        return optDouble(key).takeUnless { it.isNaN() }
    }

    private fun JSONObject.nullableBoolean(key: String): Boolean? {
        if (!has(key) || isNull(key)) return null
        return getBoolean(key)
    }
}
