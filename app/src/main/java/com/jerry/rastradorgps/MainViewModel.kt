// MainViewModel.kt
package com.jerry.rastradorgps

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class UiState(
    val isAuthenticated: Boolean = false,
    val email: String = "",
    val phoneNumber: String = "",
    val isLoading: Boolean = false,
    val error: String? = null,
    val isTracking: Boolean = false,
    val deviceId: String = "",
    val isCheckingToken: Boolean = true,
    val shouldStartTracking: Boolean = false, // Nuevo flag
    // Estados para movimiento
    val isMoving: Boolean = false,
    val locationsSent: Int = 0,
    val lastLatitude: Double? = null,
    val lastLongitude: Double? = null,
    val lastUpdateTime: String = ""
)

class MainViewModel(private val context: Context) : ViewModel() {
    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val apiService = ApiService(context)

    init {
        // Cargar email guardado si existe
        val savedEmail = TokenManager.getEmail()
        if (savedEmail != null) {
            _uiState.value = _uiState.value.copy(email = savedEmail)
        }

        // Verificar si hay token válido
        checkExistingAuth()
    }

    private fun checkExistingAuth() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isCheckingToken = true)

            if (TokenManager.isAuthenticated()) {
                // Verificar si el token sigue siendo válido
                try {
                    val verifyResponse = apiService.verifyToken()
                    if (verifyResponse.ok) {
                        _uiState.value = _uiState.value.copy(
                            isAuthenticated = true,
                            isCheckingToken = false,
                            email = verifyResponse.email ?: TokenManager.getEmail() ?: "",
                            deviceId = verifyResponse.deviceId ?: TokenManager.getDeviceId() ?: "",
                            shouldStartTracking = true // Auto-iniciar si ya estaba autenticado
                        )
                    } else {
                        // Token inválido, limpiar y pedir login
                        TokenManager.clearToken()
                        _uiState.value = _uiState.value.copy(
                            isAuthenticated = false,
                            isCheckingToken = false,
                            error = "Sesión expirada, ingresa tu email nuevamente"
                        )
                    }
                } catch (e: Exception) {
                    _uiState.value = _uiState.value.copy(
                        isAuthenticated = false,
                        isCheckingToken = false,
                        error = "Error de conexión"
                    )
                }
            } else {
                _uiState.value = _uiState.value.copy(
                    isAuthenticated = false,
                    isCheckingToken = false
                )
            }
        }
    }

    fun setEmail(email: String) {
        _uiState.value = _uiState.value.copy(email = email, error = null)
    }

    fun setPhoneNumber(phoneNumber: String) {
        _uiState.value = _uiState.value.copy(phoneNumber = phoneNumber, error = null)
    }

    fun setTracking(isTracking: Boolean) {
        _uiState.value = _uiState.value.copy(isTracking = isTracking)
    }

    fun clearShouldStartTracking() {
        _uiState.value = _uiState.value.copy(shouldStartTracking = false)
    }

    // Funciones para actualizar estado de movimiento
    fun updateMovementStatus(isMoving: Boolean) {
        _uiState.value = _uiState.value.copy(isMoving = isMoving)
    }

    fun updateLocationSent(lat: Double, lng: Double) {
        val currentTime = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
            .format(java.util.Date())

        _uiState.value = _uiState.value.copy(
            locationsSent = _uiState.value.locationsSent + 1,
            lastLatitude = lat,
            lastLongitude = lng,
            lastUpdateTime = currentTime
        )
    }

    fun resetLocationStats() {
        _uiState.value = _uiState.value.copy(
            locationsSent = 0,
            lastLatitude = null,
            lastLongitude = null,
            lastUpdateTime = "",
            isMoving = false
        )
    }

    fun authenticateDevice() {
        val currentState = _uiState.value

        // Validaciones
        when {
            currentState.email.isBlank() -> {
                _uiState.value = currentState.copy(error = "El email es requerido")
                return
            }
            currentState.phoneNumber.isBlank() -> {
                _uiState.value = currentState.copy(error = "El número o placa es requerido")
                return
            }
        }

        viewModelScope.launch {
            _uiState.value = currentState.copy(isLoading = true, error = null)

            try {
                // Generar deviceID con el número: GPS_87654321
                val deviceId = "GPS_${currentState.phoneNumber}"

                val response = apiService.authenticateDeviceWithPhone(
                    email = currentState.email,
                    deviceId = deviceId
                )

                if (response.ok) {
                    // Guardar información completa
                    TokenManager.saveDeviceAuth(
                        token = response.token,
                        userId = response.userId,
                        email = response.email,
                        deviceId = deviceId
                    )

                    _uiState.value = currentState.copy(
                        isAuthenticated = true,
                        isLoading = false,
                        deviceId = deviceId,
                        error = null,
                        shouldStartTracking = true // Auto-iniciar rastreo después de autenticar
                    )
                } else {
                    _uiState.value = currentState.copy(
                        error = response.message,
                        isLoading = false
                    )
                }
            } catch (e: Exception) {
                _uiState.value = currentState.copy(
                    error = "Error de conexión: ${e.message}",
                    isLoading = false
                )
            }
        }
    }

    fun logout() {
        TokenManager.clearAuth()
        _uiState.value = UiState(email = _uiState.value.email)
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}