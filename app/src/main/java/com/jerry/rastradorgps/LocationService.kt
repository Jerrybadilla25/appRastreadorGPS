// LocationService.kt - CON LOGS DETALLADOS PARA DEBUG
package com.jerry.rastradorgps

import android.app.*
import android.content.Context
import android.content.Intent
import android.location.Location
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import com.google.android.gms.location.*
import kotlinx.coroutines.*

class LocationService : Service() {
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var locationRequest: LocationRequest
    private lateinit var locationCallback: LocationCallback
    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var apiService: ApiService

    private var lastSavedLocation: Location? = null
    private var lastSentTime: Long = 0

    companion object {
        private const val TAG = "LocationService"
        const val NOTIFICATION_ID = 1
        const val CHANNEL_ID = "location_service_channel"

        private const val GPS_UPDATE_INTERVAL = 15000L  // 15 segundos
        private const val HEARTBEAT_INTERVAL = 300000L  // 5 minutos
        private const val MIN_DISTANCE_CHANGE = 10f  // 10 metros
    }

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "🚀 onCreate() - Servicio creándose...")

        createNotificationChannel()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        apiService = ApiService(this)

        // Verificar estado de autenticación
        val hasToken = TokenManager.getToken() != null
        val deviceId = TokenManager.getDeviceId()
        val email = TokenManager.getEmail()

        Log.d(TAG, "📊 Estado de autenticación:")
        Log.d(TAG, "  - Token presente: $hasToken")
        Log.d(TAG, "  - DeviceID: $deviceId")
        Log.d(TAG, "  - Email: $email")

        if (!hasToken || deviceId.isNullOrEmpty()) {
            Log.e(TAG, "❌ ERROR CRÍTICO: No hay token o deviceID. El servicio NO podrá enviar ubicaciones.")
        } else {
            Log.d(TAG, "✅ Autenticación OK, listo para enviar ubicaciones")
        }

        setupLocationRequest()
        setupLocationCallback()

        Log.d(TAG, "✅ onCreate() completado")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "🎬 onStartCommand() - Iniciando servicio foreground...")

        startForeground(NOTIFICATION_ID, createNotification("Iniciando rastreo..."))
        startLocationUpdates()

        Log.d(TAG, "✅ Servicio foreground iniciado")
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        Log.d(TAG, "⚠️ onTaskRemoved() - App cerrada, programando reinicio...")

        val restartServiceIntent = Intent(applicationContext, LocationService::class.java)
        val restartServicePendingIntent = PendingIntent.getService(
            applicationContext,
            1,
            restartServiceIntent,
            PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
        )

        val alarmService = applicationContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmService.set(
            AlarmManager.ELAPSED_REALTIME,
            android.os.SystemClock.elapsedRealtime() + 1000,
            restartServicePendingIntent
        )
    }

    override fun onDestroy() {
        Log.d(TAG, "💀 onDestroy() - Servicio destruyéndose...")
        super.onDestroy()
        stopLocationUpdates()
        serviceScope.cancel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Servicio de Ubicación",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Servicio para rastrear ubicación en segundo plano"
            }

            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
            Log.d(TAG, "✅ Canal de notificación creado")
        }
    }

    private fun createNotification(status: String = "Rastreando"): Notification {
        val email = TokenManager.getEmail() ?: "Usuario"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Rastreador GPS")
            .setContentText("$email - $status")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateNotification(status: String) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                Log.w(TAG, "⚠️ No hay permiso de notificaciones")
                return
            }
        }

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NOTIFICATION_ID, createNotification(status))
    }

    private fun setupLocationRequest() {
        locationRequest = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY,
            GPS_UPDATE_INTERVAL
        )
            .setWaitForAccurateLocation(false)
            .setMinUpdateIntervalMillis(GPS_UPDATE_INTERVAL)
            .build()

        Log.d(TAG, "✅ LocationRequest configurado (cada ${GPS_UPDATE_INTERVAL/1000}s)")
    }

    private fun setupLocationCallback() {
        locationCallback = object : LocationCallback() {
            override fun onLocationResult(locationResult: LocationResult) {
                super.onLocationResult(locationResult)
                locationResult.lastLocation?.let { newLocation ->
                    Log.d(TAG, "📍 LocationCallback recibió nueva ubicación")
                    processLocation(newLocation)
                }
            }
        }
        Log.d(TAG, "✅ LocationCallback configurado")
    }

    private fun startLocationUpdates() {
        try {
            Log.d(TAG, "🎯 Solicitando actualizaciones de ubicación...")

            fusedLocationClient.requestLocationUpdates(
                locationRequest,
                locationCallback,
                Looper.getMainLooper()
            )

            Log.d(TAG, "✅ Actualizaciones de ubicación iniciadas (cada ${GPS_UPDATE_INTERVAL/1000} seg)")
        } catch (e: SecurityException) {
            Log.e(TAG, "❌ Error de permisos: ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error iniciando actualizaciones: ${e.message}")
        }
    }

    private fun stopLocationUpdates() {
        fusedLocationClient.removeLocationUpdates(locationCallback)
        Log.d(TAG, "⏹️ Actualizaciones de ubicación detenidas")
    }

    private fun processLocation(newLocation: Location) {
        val currentTime = System.currentTimeMillis()
        val timeSinceLastSent = currentTime - lastSentTime

        Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        Log.d(TAG, "📍 NUEVA UBICACIÓN RECIBIDA:")
        Log.d(TAG, "  Lat: ${newLocation.latitude}")
        Log.d(TAG, "  Lng: ${newLocation.longitude}")
        Log.d(TAG, "  Precisión: ${newLocation.accuracy.toInt()}m")
        Log.d(TAG, "  Provider: ${newLocation.provider}")

        // CASO 1: Primera ubicación
        if (lastSavedLocation == null) {
            Log.d(TAG, "✅ CASO 1: PRIMERA UBICACIÓN - Enviando...")
            sendLocationToServer(newLocation)
            lastSavedLocation = newLocation
            lastSentTime = currentTime
            updateNotification("Primera ubicación enviada")
            return
        }

        // CASO 2: Heartbeat
        if (timeSinceLastSent >= HEARTBEAT_INTERVAL) {
            Log.d(TAG, "💓 CASO 2: HEARTBEAT (${timeSinceLastSent/1000}seg) - Enviando...")
            sendLocationToServer(newLocation)
            lastSavedLocation = newLocation
            lastSentTime = currentTime
            updateNotification("Heartbeat enviado")
            return
        }

        // CASO 3: Comparar distancia
        val distanceChanged = lastSavedLocation!!.distanceTo(newLocation)
        Log.d(TAG, "📏 Distancia desde última ubicación: ${distanceChanged.toInt()}m")

        if (distanceChanged >= MIN_DISTANCE_CHANGE) {
            Log.d(TAG, "✅ CASO 3: MOVIMIENTO DETECTADO (${distanceChanged.toInt()}m) - Enviando...")
            sendLocationToServer(newLocation)
            lastSavedLocation = newLocation
            lastSentTime = currentTime
            updateNotification("Movimiento: ${distanceChanged.toInt()}m")
        } else {
            Log.d(TAG, "⏭️ CASO 4: SIN MOVIMIENTO SIGNIFICATIVO (${distanceChanged.toInt()}m) - No enviando")
            updateNotification("Sin movimiento: ${distanceChanged.toInt()}m")
        }
        Log.d(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
    }

    private fun sendLocationToServer(location: Location) {
        serviceScope.launch {
            try {
                Log.d(TAG, "📤 sendLocationToServer() iniciado...")

                val token = TokenManager.getToken()
                val deviceId = TokenManager.getDeviceId()

                Log.d(TAG, "🔑 Verificando credenciales:")
                Log.d(TAG, "  - Token: ${if (token != null) "✅ Presente (${token.take(20)}...)" else "❌ NULL"}")
                Log.d(TAG, "  - DeviceID: ${deviceId ?: "❌ NULL"}")

                if (token != null && !deviceId.isNullOrEmpty()) {
                    Log.d(TAG, "✅ Credenciales OK, llamando a apiService.sendPosition()...")

                    val response = apiService.sendPosition(
                        deviceId = deviceId,
                        lat = location.latitude,
                        lng = location.longitude
                    )

                    Log.d(TAG, "📥 Respuesta del servidor recibida:")
                    Log.d(TAG, "  - OK: ${response.ok}")
                    Log.d(TAG, "  - Entry: ${response.entry}")

                    if (response.ok) {
                        Log.d(TAG, "✅✅✅ POSICIÓN ENVIADA EXITOSAMENTE AL SERVIDOR ✅✅✅")
                        broadcastLocationUpdate(true, location)
                    } else {
                        Log.e(TAG, "❌ Error del servidor al enviar posición")
                    }
                } else {
                    Log.e(TAG, "❌❌❌ NO HAY TOKEN O DEVICEID - NO SE PUEDE ENVIAR ❌❌❌")
                }
            } catch (e: Exception) {
                Log.e(TAG, "❌ EXCEPCIÓN enviando posición: ${e.message}")
                Log.e(TAG, "❌ Stack trace:", e)
                e.printStackTrace()
            }
        }
    }

    private fun broadcastLocationUpdate(sent: Boolean, location: Location) {
        val intent = Intent("LOCATION_UPDATE").apply {
            putExtra("sent", sent)
            putExtra("latitude", location.latitude)
            putExtra("longitude", location.longitude)
            putExtra("accuracy", location.accuracy)
            putExtra("timestamp", System.currentTimeMillis())
        }
        sendBroadcast(intent)
        Log.d(TAG, "📡 Broadcast enviado a MainActivity")
    }
}