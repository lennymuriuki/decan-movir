package com.example.data.firebase

import android.util.Log
import com.example.util.AppCrashLogStore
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

internal fun redactFirestorePath(path: String?): String? {
  if (path.isNullOrBlank()) return path
  return path.replace(Regex("""(^|/)users/[^/]+"""), "$1users/{uid}")
}

fun handleFirestoreError(
  exception: Throwable,
  operationType: OperationType,
  path: String?,
): String {
  val causes = generateSequence(exception) { it.cause }
  val firestoreError =
    causes.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
  val rootError =
    firestoreError
      ?: causes.firstOrNull { it !is CancellationException }
      ?: exception

  val redactedPath = redactFirestorePath(path)
  val errorCode = firestoreError?.code?.name ?: rootError::class.java.simpleName

  val errorInfoJson =
    JSONObject().apply {
      put("operationType", operationType.value)
      put("path", redactedPath ?: "")
      put("errorCode", errorCode)
    }

  val jsonString = errorInfoJson.toString()
  val logLevel = if (errorCode == "UNAVAILABLE" || errorCode == "DEADLINE_EXCEEDED") "WARN" else "ERROR"
  if (logLevel == "WARN") {
    Log.w("FirestoreError", "Firestore Warning: $jsonString")
  } else {
    Log.e("FirestoreError", "Firestore Error: $jsonString")
  }
  AppCrashLogStore.record(
    tag = "FirestoreError",
    level = logLevel,
    message = "$errorCode on ${operationType.value} (${redactedPath ?: "unknown"})",
  )
  return jsonString
}
