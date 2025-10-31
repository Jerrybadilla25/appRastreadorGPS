// ApiService.kt
package com.jerry.rastradorgps

import android.content.Context
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

// Data classes para el nuevo sistema
data class DeviceRequest(val email: String, val deviceId: String)
data class DeviceResponse(
    val ok: Boolean,
    val message: String,
    val token: String,
    val userId: String,
    val deviceId: String,
    val email: String
)
data class PositionRequest(val deviceId: String, val lat: Double, val lng: Double)
data class PositionResponse(val ok: Boolean, val entry: Any?)
data class VerifyResponse(
    val ok: Boolean,
    val message: String,
    val userId: String?,
    val email: String?,
    val deviceId: String?
)

class ApiService(private val context: Context) {
    private val baseUrl = "https://api.jerrybd.lat"

    //https://api.jerrybd.lat
    //http://192.168.0.44:4000
    // Ya no necesitamos función getDeviceId() porque ahora se pasa desde la UI

    // Nueva función de autenticación con deviceID personalizado
    suspend fun authenticateDeviceWithPhone(email: String, deviceId: String): DeviceResponse = withContext(Dispatchers.IO) {
        try {
            val url = URL("$baseUrl/auth/device")
            val connection = url.openConnection() as HttpURLConnection

            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json")
            connection.doOutput = true

            val jsonBody = JSONObject().apply {
                put("email", email)
                put("deviceId", deviceId)  // Usar el deviceId generado desde el número
            }

            OutputStreamWriter(connection.outputStream).use { writer ->
                writer.write(jsonBody.toString())
            }

            val responseCode = connection.responseCode
            val response = if (responseCode == HttpURLConnection.HTTP_OK) {
                connection.inputStream.bufferedReader().readText()
            } else {
                connection.errorStream?.bufferedReader()?.readText() ?: "Error desconocido"
            }

            val jsonResponse = JSONObject(response)
            DeviceResponse(
                ok = jsonResponse.getBoolean("ok"),
                message = jsonResponse.getString("message"),
                token = if (jsonResponse.has("token")) jsonResponse.getString("token") else "",
                userId = if (jsonResponse.has("userId")) jsonResponse.getString("userId") else "",
                deviceId = deviceId,  // Retornar el deviceId que enviamos
                email = email
            )
        } catch (e: Exception) {
            DeviceResponse(
                ok = false,
                message = "Error de conexión: ${e.message}",
                token = "",
                userId = "",
                deviceId = deviceId,
                email = email
            )
        }
    }

    // Verificar si el token sigue siendo válido
    suspend fun verifyToken(): VerifyResponse = withContext(Dispatchers.IO) {
        try {
            val token = TokenManager.getToken() ?: throw Exception("No token")
            val url = URL("$baseUrl/auth/verify")
            val connection = url.openConnection() as HttpURLConnection

            connection.requestMethod = "GET"
            connection.setRequestProperty("Authorization", "Bearer $token")

            val responseCode = connection.responseCode
            val response = if (responseCode == HttpURLConnection.HTTP_OK) {
                connection.inputStream.bufferedReader().readText()
            } else {
                connection.errorStream?.bufferedReader()?.readText() ?: "Error desconocido"
            }

            val jsonResponse = JSONObject(response)
            VerifyResponse(
                ok = jsonResponse.getBoolean("ok"),
                message = jsonResponse.getString("message"),
                userId = if (jsonResponse.has("userId")) jsonResponse.getString("userId") else null,
                email = if (jsonResponse.has("email")) jsonResponse.getString("email") else null,
                deviceId = if (jsonResponse.has("deviceId")) jsonResponse.getString("deviceId") else null
            )
        } catch (e: Exception) {
            VerifyResponse(
                ok = false,
                message = "Error al verificar token: ${e.message}",
                userId = null,
                email = null,
                deviceId = null
            )
        }
    }

    // El endpoint de posición sigue igual (ya usa el token)
    suspend fun sendPosition(deviceId: String, lat: Double, lng: Double): PositionResponse = withContext(Dispatchers.IO) {
        try {
            val token = TokenManager.getToken() ?: throw Exception("No token")
            val url = URL("$baseUrl/api/position")
            val connection = url.openConnection() as HttpURLConnection

            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.doOutput = true

            val jsonBody = JSONObject().apply {
                put("deviceId", deviceId)
                put("lat", lat)
                put("lng", lng)
            }

            OutputStreamWriter(connection.outputStream).use { writer ->
                writer.write(jsonBody.toString())
            }

            val responseCode = connection.responseCode
            val response = if (responseCode == HttpURLConnection.HTTP_OK) {
                connection.inputStream.bufferedReader().readText()
            } else {
                connection.errorStream?.bufferedReader()?.readText() ?: "Error desconocido"
            }

            val jsonResponse = JSONObject(response)
            PositionResponse(
                ok = jsonResponse.getBoolean("ok"),
                entry = jsonResponse.opt("entry")
            )
        } catch (e: Exception) {
            PositionResponse(false, null)
        }
    }
}