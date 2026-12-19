package com.example.data.remote

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

fun handleFirestoreError(
    exception: Exception,
    operationType: OperationType,
    path: String?
): JSONObject {
    val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
    val providers = JSONArray().apply {
        currentUser?.providerData?.forEach { profile ->
            put(
                JSONObject().apply {
                    put("providerId", profile.providerId)
                    put("email", profile.email ?: "")
                    put("displayName", profile.displayName ?: "")
                }
            )
        }
    }
    val payload = JSONObject().apply {
        put("error", exception.localizedMessage ?: exception.message ?: exception.javaClass.simpleName)
        put("operationType", operationType.value)
        put("path", path ?: "")
        put(
            "authInfo",
            JSONObject().apply {
                put("userId", currentUser?.uid ?: "")
                put("email", currentUser?.email ?: "")
                put("emailVerified", currentUser?.isEmailVerified ?: false)
                put("isAnonymous", currentUser?.isAnonymous ?: false)
                put("providerInfo", providers)
            }
        )
    }
    Log.e("FirestoreError", payload.toString(), exception)
    return payload
}
