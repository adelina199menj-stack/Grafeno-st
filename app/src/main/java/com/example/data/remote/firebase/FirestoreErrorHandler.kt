package com.example.data.remote.firebase

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?,
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

object FirestoreErrorHandler {
    fun toUserMessage(exception: Throwable): String {
        val causes = generateSequence(exception) { it.cause }
        val fsError = causes.firstOrNull { it is FirebaseFirestoreException } as? FirebaseFirestoreException
        if (fsError != null) {
            return when (fsError.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                    "No tienes permisos para realizar esta acción."
                FirebaseFirestoreException.Code.UNAVAILABLE ->
                    "Sin conexión con el servidor. Intenta de nuevo en unos momentos."
                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                    "La operación tardó demasiado. Intenta nuevamente."
                FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                    "Inicia sesión con tu cuenta de Google para continuar."
                FirebaseFirestoreException.Code.FAILED_PRECONDITION ->
                    "Esta operación requiere una condición previa no cumplida."
                FirebaseFirestoreException.Code.ALREADY_EXISTS ->
                    "Este registro ya existe."
                FirebaseFirestoreException.Code.NOT_FOUND ->
                    "No se encontró el elemento solicitado."
                FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED ->
                    "Límite de solicitudes alcanzado temporalmente. Intenta más tarde."
                else -> fsError.localizedMessage?.take(140) ?: "Error al sincronizar con la nube."
            }
        }
        return exception.localizedMessage?.take(140) ?: "No se pudo completar la operación."
    }
}
