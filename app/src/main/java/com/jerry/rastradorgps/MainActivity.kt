// MainActivity.kt - CON BROADCASTRECEIVER
package com.jerry.rastradorgps

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {

    private var viewModel: MainViewModel? = null

    // BroadcastReceiver para recibir actualizaciones del LocationService
    private val locationUpdateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == "LOCATION_UPDATE") {
                val sent = intent.getBooleanExtra("sent", false)
                val latitude = intent.getDoubleExtra("latitude", 0.0)
                val longitude = intent.getDoubleExtra("longitude", 0.0)

                if (sent) {
                    println("📱 MainActivity recibió: Ubicación enviada - Lat: $latitude, Lng: $longitude")
                    viewModel?.updateLocationSent(latitude, longitude)
                }
            }
        }
    }

    // Launcher para permisos múltiples
    private val permissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val locationGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] ?: false
        val backgroundLocationGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            permissions[Manifest.permission.ACCESS_BACKGROUND_LOCATION] ?: false
        } else {
            true
        }
        val notificationGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions[Manifest.permission.POST_NOTIFICATIONS] ?: false
        } else {
            true
        }

        if (locationGranted && notificationGranted) {
            startTrackingService()
            viewModel?.setTracking(true)

            if (!backgroundLocationGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                requestBackgroundLocationPermission()
            }
        } else {
            viewModel?.clearError()
            if (!locationGranted) {
                showPermissionDeniedDialog("ubicación")
            } else if (!notificationGranted) {
                showPermissionDeniedDialog("notificaciones")
            }
        }
    }

    private val backgroundLocationLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (!isGranted) {
            showBackgroundLocationWarning()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Registrar el BroadcastReceiver
        val filter = IntentFilter("LOCATION_UPDATE")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(locationUpdateReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(locationUpdateReceiver, filter)
        }
        println("✅ BroadcastReceiver registrado")

        setContent {
            viewModel = viewModel(factory = MainViewModelFactory(applicationContext))

            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainScreen(
                        viewModel = viewModel!!,
                        onStartTracking = { requestPermissionsAndStartTracking() },
                        onStopTracking = { stopTrackingService() }
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Desregistrar el receiver
        try {
            unregisterReceiver(locationUpdateReceiver)
            println("✅ BroadcastReceiver desregistrado")
        } catch (e: Exception) {
            println("⚠️ Error desregistrando receiver: ${e.message}")
        }
    }

    private fun requestPermissionsAndStartTracking() {
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            permissions.add(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        }

        permissionsLauncher.launch(permissions.toTypedArray())
    }

    private fun requestBackgroundLocationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        }
    }

    private fun startTrackingService() {
        val serviceIntent = Intent(this, LocationService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }
        println("✅ Servicio de ubicación iniciado")
    }

    private fun stopTrackingService() {
        val serviceIntent = Intent(this, LocationService::class.java)
        stopService(serviceIntent)
        viewModel?.setTracking(false)
        viewModel?.resetLocationStats()
        println("⏹️ Servicio de ubicación detenido")
    }

    private fun showPermissionDeniedDialog(permissionType: String) {
        println("⚠️ Permiso de $permissionType denegado")
    }

    private fun showBackgroundLocationWarning() {
        println("⚠️ El rastreo en segundo plano puede ser menos preciso")
    }
}

@Composable
fun MainScreen(
    viewModel: MainViewModel,
    onStartTracking: () -> Unit,
    onStopTracking: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(uiState.shouldStartTracking) {
        if (uiState.shouldStartTracking && !uiState.isTracking) {
            onStartTracking()
            viewModel.clearShouldStartTracking()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        if (uiState.isCheckingToken) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center)
            )
        } else if (!uiState.isAuthenticated) {
            LoginScreen(
                email = uiState.email,
                phoneNumber = uiState.phoneNumber,
                isLoading = uiState.isLoading,
                error = uiState.error,
                onEmailChange = { viewModel.setEmail(it) },
                onPhoneChange = { viewModel.setPhoneNumber(it) },
                onAuthenticate = { viewModel.authenticateDevice() },
                onErrorDismiss = { viewModel.clearError() }
            )
        } else {
            TrackingScreen(
                uiState = uiState,
                onStartTracking = onStartTracking,
                onStopTracking = onStopTracking,
                onLogout = { viewModel.logout() }
            )
        }
    }
}

@Composable
fun LoginScreen(
    email: String,
    phoneNumber: String,
    isLoading: Boolean,
    error: String?,
    onEmailChange: (String) -> Unit,
    onPhoneChange: (String) -> Unit,
    onAuthenticate: () -> Unit,
    onErrorDismiss: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Rastreador GPS",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(32.dp))

        OutlinedTextField(
            value = email,
            onValueChange = onEmailChange,
            label = { Text("Email") },
            enabled = !isLoading,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = phoneNumber,
            onValueChange = onPhoneChange,
            label = { Text("Número o Placa") },
            enabled = !isLoading,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = onAuthenticate,
            enabled = !isLoading,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Text("Autenticar")
            }
        }

        if (error != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
fun TrackingScreen(
    uiState: UiState,
    onStartTracking: () -> Unit,
    onStopTracking: () -> Unit,
    onLogout: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Bienvenido",
            style = MaterialTheme.typography.headlineSmall
        )
        Text(
            text = uiState.email,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "ID: ${uiState.deviceId}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(32.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (uiState.isTracking) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (uiState.isTracking) "🟢 Rastreo Activo" else "⚫ Rastreo Inactivo",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                if (uiState.isTracking) {
                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = if (uiState.isMoving) "🚗 En Movimiento" else "🅿️ Detenido",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Ubicaciones enviadas: ${uiState.locationsSent}",
                        style = MaterialTheme.typography.bodyMedium
                    )

                    if (uiState.lastLatitude != null && uiState.lastLongitude != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Última posición:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Lat: ${"%.6f".format(uiState.lastLatitude)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "Lng: ${"%.6f".format(uiState.lastLongitude)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "Hora: ${uiState.lastUpdateTime}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = {
                if (uiState.isTracking) {
                    onStopTracking()
                } else {
                    onStartTracking()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (uiState.isTracking) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )
        ) {
            Text(if (uiState.isTracking) "Detener Rastreo" else "Iniciar Rastreo")
        }

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedButton(
            onClick = onLogout,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Cerrar Sesión")
        }
    }
}

class MainViewModelFactory(private val context: Context) : androidx.lifecycle.ViewModelProvider.Factory {
    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return MainViewModel(context) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}