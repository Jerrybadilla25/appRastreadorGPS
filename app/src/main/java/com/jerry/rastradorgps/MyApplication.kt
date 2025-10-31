package com.jerry.rastradorgps

import android.app.Application

class MyApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        // CRÍTICO: Inicializar TokenManager al arrancar la app
        TokenManager.init(this)
        println("✅ TokenManager inicializado correctamente")
    }
}