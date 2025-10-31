// GpsApplication.kt
package com.jerry.rastradorgps

import android.app.Application
import android.util.Log

class GpsApplication : Application() {
    companion object {
        private const val TAG = "GpsApplication"
    }

    override fun onCreate() {
        super.onCreate()

        Log.d(TAG, "🚀 GpsApplication iniciando...")
        println("🚀 GpsApplication iniciando...")

        // Inicializar TokenManager ANTES de que cualquier Activity se cree
        TokenManager.init(this)

        Log.d(TAG, "✅ TokenManager inicializado")
        println("✅ TokenManager inicializado correctamente")

        // Verificar si ya hay token guardado
        val hasToken = TokenManager.getToken() != null
        val deviceId = TokenManager.getDeviceId()
        val email = TokenManager.getEmail()
        val isAuth = TokenManager.isAuthenticated()

        Log.d(TAG, "📊 Estado inicial:")
        Log.d(TAG, "  - Token presente: $hasToken")
        Log.d(TAG, "  - DeviceID: $deviceId")
        Log.d(TAG, "  - Email: $email")
        Log.d(TAG, "  - isAuthenticated: $isAuth")

        println("📊 Estado inicial:")
        println("  - Token presente: $hasToken")
        println("  - DeviceID: $deviceId")
        println("  - Email: $email")
        println("  - isAuthenticated: $isAuth")

        if (hasToken) {
            Log.d(TAG, "✅ Usuario ya autenticado, listo para rastrear")
        } else {
            Log.d(TAG, "⚠️ No hay token, usuario debe autenticarse")
        }
    }
}