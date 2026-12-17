package com.burton.mqtt.data.api

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SessionStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs: SharedPreferences

    init {
        val master = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
        prefs = EncryptedSharedPreferences.create(
            "burton_mqtt_session",
            master,
            context,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    var origin: String
        get() = normalize(prefs.getString(KEY_ORIGIN, DEFAULT_ORIGIN) ?: DEFAULT_ORIGIN)
        set(value) {
            prefs.edit().putString(KEY_ORIGIN, normalize(value)).apply()
        }

    var sessionToken: String?
        get() = prefs.getString(KEY_TOKEN, null)?.takeIf { it.isNotEmpty() }
        set(value) {
            prefs.edit().putString(KEY_TOKEN, value.orEmpty()).apply()
        }

    fun clearSession() {
        prefs.edit().remove(KEY_TOKEN).apply()
    }

    companion object {
        const val DEFAULT_ORIGIN = "https://mqtt.burton.work"
        private const val KEY_ORIGIN = "origin"
        private const val KEY_TOKEN = "session"

        fun normalize(value: String): String {
            val trimmed = value.trim().trimEnd('/')
            return trimmed.ifEmpty { DEFAULT_ORIGIN }
        }
    }
}
