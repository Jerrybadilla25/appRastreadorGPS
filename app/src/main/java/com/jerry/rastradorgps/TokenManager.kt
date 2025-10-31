// TokenManager.kt
package com.jerry.rastradorgps

import android.content.Context
import android.content.SharedPreferences

object TokenManager {
    private const val PREF_NAME = "rastreador_gps_prefs"
    private const val TOKEN_KEY = "auth_token"
    private const val USER_ID_KEY = "user_id"
    private const val EMAIL_KEY = "user_email"
    private const val DEVICE_ID_KEY = "device_id"
    private const val AUTHENTICATED_KEY = "is_authenticated"

    private lateinit var sharedPreferences: SharedPreferences

    fun init(context: Context) {
        sharedPreferences = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    // Guardar todos los datos del dispositivo autenticado
    fun saveDeviceAuth(
        token: String,
        userId: String,
        email: String,
        deviceId: String
    ) {
        sharedPreferences.edit().apply {
            putString(TOKEN_KEY, token)
            putString(USER_ID_KEY, userId)
            putString(EMAIL_KEY, email)
            putString(DEVICE_ID_KEY, deviceId)
            putBoolean(AUTHENTICATED_KEY, true)
        }.apply()
    }

    // Getters individuales
    fun getToken(): String? {
        return sharedPreferences.getString(TOKEN_KEY, null)
    }

    fun getUserId(): String? {
        return sharedPreferences.getString(USER_ID_KEY, null)
    }

    fun getEmail(): String? {
        return sharedPreferences.getString(EMAIL_KEY, null)
    }

    fun getDeviceId(): String? {
        return sharedPreferences.getString(DEVICE_ID_KEY, null)
    }

    fun isAuthenticated(): Boolean {
        return sharedPreferences.getBoolean(AUTHENTICATED_KEY, false) &&
                getToken() != null
    }

    // Limpiar toda la autenticación
    fun clearAuth() {
        sharedPreferences.edit().clear().apply()
    }

    // Solo limpiar token (mantener email para próximo login)
    fun clearToken() {
        sharedPreferences.edit().apply {
            remove(TOKEN_KEY)
            remove(USER_ID_KEY)
            remove(DEVICE_ID_KEY)
            putBoolean(AUTHENTICATED_KEY, false)
            // Mantenemos el email para conveniencia del usuario
        }.apply()
    }
}