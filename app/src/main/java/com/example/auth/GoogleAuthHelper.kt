package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.data.firebase.FirestoreClientProvider
import com.example.data.settings.LocalLibraryStore
import com.example.data.settings.PlaybackProgressStore
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

internal const val PLACEHOLDER_WEB_CLIENT_ID = "YOUR_DEFAULT_WEB_CLIENT_ID"

internal fun isUsableWebClientId(raw: String?): Boolean {
  val trimmed = raw?.trim().orEmpty()
  return trimmed.isNotBlank() &&
    trimmed != PLACEHOLDER_WEB_CLIENT_ID &&
    !trimmed.startsWith("YOUR_", ignoreCase = true)
}

private fun resolveDefaultWebClientId(context: Context): String? =
  runCatching { context.getString(R.string.default_web_client_id) }
    .getOrNull()
    ?.trim()
    ?.takeIf(::isUsableWebClientId)

fun isGoogleSignInConfigured(context: Context): Boolean =
  FirebaseApp.getApps(context).isNotEmpty() && resolveDefaultWebClientId(context) != null

fun attemptAutoSignIn(
  context: Context,
  credentialManager: CredentialManager,
  onAuthSuccess: () -> Unit,
  onUnauthenticated: () -> Unit,
  scope: CoroutineScope,
) {
  if (FirebaseApp.getApps(context).isEmpty()) {
    onUnauthenticated()
    return
  }
  if (Firebase.auth.currentUser != null) {
    onAuthSuccess()
    return
  }
  val clientId =
    resolveDefaultWebClientId(context)
      ?: run {
        onUnauthenticated()
        return
      }
  val googleIdOption =
    GetGoogleIdOption.Builder()
      .setFilterByAuthorizedAccounts(true)
      .setServerClientId(clientId)
      .setAutoSelectEnabled(true)
      .build()
  val activityContext = context.findActivity() ?: context
  val request = GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build()
  scope.launch {
    try {
      val cred = credentialManager.getCredential(activityContext, request).credential
      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        onAuthSuccess()
      } else {
        onUnauthenticated()
      }
    } catch (_: Exception) {
      onUnauthenticated()
    }
  }
}


@Composable
fun GoogleSignInButton(
  onAuthSuccess: () -> Unit,
  onAuthError: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }
  var isLoading by remember { mutableStateOf(false) }

  Button(
    onClick = {
      isLoading = true
      onGoogleSignInClicked(
        context = context,
        credentialManager = credentialManager,
        onAuthSuccess = {
          isLoading = false
          onAuthSuccess()
        },
        onAuthError = { msg ->
          isLoading = false
          onAuthError(msg)
        },
        scope = scope,
        onAuthCancelled = { isLoading = false },
      )
    },
    enabled = !isLoading,
    shape = RoundedCornerShape(10.dp),
    elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp, pressedElevation = 1.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.14f)),
    colors =
      ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
      ),
    modifier = modifier.fillMaxWidth().height(54.dp).testTag("google_sign_in_button"),
  ) {
    if (isLoading) {
      CircularProgressIndicator(
        modifier = Modifier.size(22.dp),
        color = MaterialTheme.colorScheme.onPrimary,
        strokeWidth = 2.5.dp,
      )
    } else {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
      ) {
        androidx.compose.material3.Surface(
          color = androidx.compose.ui.graphics.Color.White,
          shape = RoundedCornerShape(7.dp),
          shadowElevation = 1.dp,
          modifier = Modifier.size(28.dp),
        ) {
          androidx.compose.foundation.layout.Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(28.dp),
          ) {
            androidx.compose.foundation.Image(
              painter = androidx.compose.ui.res.painterResource(id = R.drawable.ic_google_logo),
              contentDescription = null,
              modifier = Modifier.size(17.dp),
            )
          }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
          text = stringResource(R.string.sign_in_google),
          style = MaterialTheme.typography.titleMedium,
        )
      }
    }
  }
}

private tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext?.findActivity()
    else -> null
  }

fun onGoogleSignInClicked(
  context: Context,
  credentialManager: CredentialManager,
  onAuthSuccess: () -> Unit,
  onAuthError: (String) -> Unit,
  scope: CoroutineScope,
  onAuthCancelled: () -> Unit = {},
) {
  if (FirebaseApp.getApps(context).isEmpty()) {
    onAuthError("Sign-in unavailable in this build")
    return
  }
  val clientId =
    resolveDefaultWebClientId(context)
      ?: run {
        onAuthError("Sign-in unavailable in this build")
        return
      }
  val activityContext = context.findActivity()
  if (activityContext == null) {
    onAuthError("Unable to start sign-in outside an Activity context.")
    return
  }
  scope.launch {
    try {
      val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
      val req = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
      val cred = credentialManager.getCredential(activityContext, req).credential

      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        onAuthSuccess()
      } else {
        onAuthError("Unexpected credential type returned.")
      }
    } catch (e: GetCredentialCancellationException) {
      Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
      onAuthCancelled()
    } catch (e: NoCredentialException) {
      Log.w("Auth", "No Google credential found: ${e.message}", e)
      onAuthError(
        "No matching Google account credential was returned. Sign into a Google account on this device or continue as Guest."
      )
    } catch (e: GetCredentialException) {
      Log.e("Auth", "CredentialManager error: ${e.type} - ${e.message}", e)
      onAuthError(
        "Google Sign-In could not complete (${e.errorMessage ?: "service unavailable"}). You can continue as Guest anytime."
      )
    } catch (e: Exception) {
      Log.e("Auth", "Google Sign-In failed", e)
      onAuthError(e.localizedMessage ?: "Sign in failed — you can continue as Guest.")
    }
  }
}

fun signOut(
  credentialManager: CredentialManager,
  scope: CoroutineScope,
  context: Context? = null,
  onSignOutComplete: () -> Unit = {},
) {
  scope.launch {
    withContext(NonCancellable) {
      try {
        credentialManager.clearCredentialState(ClearCredentialStateRequest())
      } catch (e: Exception) {
        Log.w("Auth", "Failed to clear credential state: ${e.message}")
      }
      runCatching { Firebase.auth.signOut() }
      if (context != null) {
        val appCtx = context.applicationContext
        runCatching { LocalLibraryStore(appCtx).clearAll() }
        runCatching { PlaybackProgressStore(appCtx).clearAllUserProgress() }
        runCatching { FirestoreClientProvider.clearCacheAndTerminate(appCtx) }
      }
      onSignOutComplete()
    }
  }
}
