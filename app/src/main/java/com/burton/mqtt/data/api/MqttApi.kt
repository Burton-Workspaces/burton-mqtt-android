package com.burton.mqtt.data.api

import com.burton.mqtt.domain.CreatedDevice
import com.burton.mqtt.domain.Plug
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

class ApiException(message: String, val code: Int) : Exception(message)

@Singleton
class SessionInterceptor @Inject constructor(
    private val session: SessionStore,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val outgoing = chain.request().newBuilder()
        session.sessionToken?.let { token ->
            outgoing.header("Cookie", "burton_mqtt_session=$token")
        }
        val response = chain.proceed(outgoing.build())
        response.headers("Set-Cookie").forEach { header ->
            val pair = header.substringBefore(';').trim()
            if (!pair.startsWith("burton_mqtt_session=")) return@forEach
            val value = pair.substringAfter("=")
            session.sessionToken = value.ifEmpty { null }
        }
        return response
    }
}

@Singleton
class MqttApi @Inject constructor(
    private val client: OkHttpClient,
    private val session: SessionStore,
) {
    private val json = "application/json; charset=utf-8".toMediaType()

    suspend fun sessionState(): SessionState = withContext(Dispatchers.IO) {
        val body = call("GET", "/api/session", null)
        val obj = org.json.JSONObject(body)
        SessionState(
            setupRequired = obj.optBoolean("setupRequired", false),
            authenticated = obj.optBoolean("authenticated", false),
        )
    }

    suspend fun login(origin: String, passphrase: String) = withContext(Dispatchers.IO) {
        session.origin = origin
        session.clearSession()
        call("POST", "/api/login", """{"passphrase":${org.json.JSONObject.quote(passphrase)}}""")
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        runCatching { call("POST", "/api/logout", "{}") }
        session.clearSession()
    }

    suspend fun listPlugs(): List<Plug> = withContext(Dispatchers.IO) {
        MqttJson.plugs(call("GET", "/api/devices", null))
    }

    suspend fun plug(id: String): Plug = withContext(Dispatchers.IO) {
        MqttJson.plug(call("GET", "/api/devices/$id", null))
    }

    suspend fun create(name: String): CreatedDevice = withContext(Dispatchers.IO) {
        val body = call(
            "POST",
            "/api/devices",
            """{"name":${org.json.JSONObject.quote(name)}}""",
        )
        MqttJson.created(body)
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        call("DELETE", "/api/devices/$id", null)
    }

    suspend fun switch(id: String, on: Boolean) = withContext(Dispatchers.IO) {
        call("POST", "/api/devices/$id/switch", """{"on":$on}""")
    }

    suspend fun awaitOnline(id: String): Plug {
        var last = plug(id)
        repeat(20) {
            if (last.online) return last
            delay(2_000)
            last = plug(id)
        }
        return last
    }

    private fun call(method: String, path: String, body: String?): String {
        val builder = Request.Builder().url(session.origin + path)
        when (method) {
            "GET" -> builder.get()
            "DELETE" -> builder.delete()
            else -> builder.method(method, (body ?: "{}").toRequestBody(json))
        }
        client.newCall(builder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (response.code == 204) return text
            if (!response.isSuccessful) {
                throw ApiException(MqttJson.errorMessage(text, "Request failed"), response.code)
            }
            return text
        }
    }
}

data class SessionState(
    val setupRequired: Boolean,
    val authenticated: Boolean,
)
