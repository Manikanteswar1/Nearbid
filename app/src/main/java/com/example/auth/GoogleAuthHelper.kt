package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CreatePasswordRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPasswordOption
import androidx.credentials.PasswordCredential
import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.auth.userProfileChangeRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

object EmailAuthValidator {
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun validateEmail(rawEmail: String): String? {
        val email = rawEmail.trim()
        if (email.isEmpty()) return "Please enter your email address."
        if (email.length > 160 || !EMAIL_REGEX.matches(email)) {
            return "Please enter a valid email address."
        }
        return null
    }

    fun validateSignIn(email: String, password: String): String? {
        validateEmail(email)?.let { return it }
        if (password.isEmpty()) return "Please enter your password."
        if (password.length > 128) return "Password is too long."
        return null
    }

    fun validateSignUp(
        displayName: String,
        email: String,
        password: String,
        confirmPassword: String
    ): String? {
        val cleanName = displayName.trim()
        if (cleanName.length < 2) return "Please enter your full name (at least 2 characters)."
        if (cleanName.length > 60) return "Name must be 60 characters or fewer."
        validateEmail(email)?.let { return it }
        if (password.length < 6) return "Password must be at least 6 characters."
        if (password.length > 128) return "Password must be 128 characters or fewer."
        if (password != confirmPassword) return "Passwords do not match."
        return null
    }
}

private fun friendlyAuthError(e: Exception, isSignUp: Boolean): String {
    return when (e) {
        is FirebaseAuthWeakPasswordException ->
            "Please choose a stronger password (at least 6 characters)."
        is FirebaseAuthUserCollisionException ->
            "An account with this email already exists. Try signing in instead."
        is FirebaseAuthInvalidCredentialsException ->
            if (isSignUp) "Please enter a valid email address."
            else "Incorrect email or password. Please check and try again."
        is FirebaseAuthException -> when (e.errorCode) {
            "ERROR_OPERATION_NOT_ALLOWED" ->
                "Email & Password sign-in is not enabled in Firebase Console yet."
            "ERROR_TOO_MANY_REQUESTS" ->
                "Too many attempts. Please wait a moment and try again."
            "ERROR_NETWORK_REQUEST_FAILED" ->
                "Network error. Please check your internet connection."
            "ERROR_USER_DISABLED" ->
                "This account has been disabled."
            else -> e.localizedMessage ?: "Authentication failed. Please try again."
        }
        else -> e.localizedMessage ?: "Authentication failed. Please try again."
    }
}

fun signInWithEmail(
    email: String,
    password: String,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onCredentialsReady: ((email: String, password: String) -> Unit)? = null
) {
    val validationError = EmailAuthValidator.validateSignIn(email, password)
    if (validationError != null) {
        onAuthError(validationError)
        return
    }
    val cleanEmail = email.trim()
    scope.launch {
        try {
            withContext(NonCancellable) {
                Firebase.auth.signInWithEmailAndPassword(cleanEmail, password).await()
                onCredentialsReady?.invoke(cleanEmail, password)
            }
            onAuthSuccess()
        } catch (e: Exception) {
            Log.e("Auth", "Email sign-in failed: ${e.javaClass.simpleName}")
            onAuthError(friendlyAuthError(e, isSignUp = false))
        }
    }
}

fun signUpWithEmail(
    displayName: String,
    email: String,
    password: String,
    confirmPassword: String,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onCredentialsReady: ((email: String, password: String) -> Unit)? = null
) {
    val validationError = EmailAuthValidator.validateSignUp(
        displayName = displayName,
        email = email,
        password = password,
        confirmPassword = confirmPassword
    )
    if (validationError != null) {
        onAuthError(validationError)
        return
    }
    val cleanName = displayName.trim().take(60)
    val cleanEmail = email.trim()
    scope.launch {
        try {
            withContext(NonCancellable) {
                val result = Firebase.auth.createUserWithEmailAndPassword(cleanEmail, password).await()
                val user = result.user
                if (user != null) {
                    runCatching {
                        user.updateProfile(
                            userProfileChangeRequest {
                                this.displayName = cleanName
                            }
                        ).await()
                    }
                }
                onCredentialsReady?.invoke(cleanEmail, password)
            }
            onAuthSuccess()
        } catch (e: Exception) {
            Log.e("Auth", "Email sign-up failed: ${e.javaClass.simpleName}")
            onAuthError(friendlyAuthError(e, isSignUp = true))
        }
    }
}

fun sendPasswordReset(
    email: String,
    scope: CoroutineScope,
    onSuccess: (String) -> Unit,
    onError: (String) -> Unit
) {
    val emailError = EmailAuthValidator.validateEmail(email)
    if (emailError != null) {
        onError(emailError)
        return
    }
    val cleanEmail = email.trim()
    scope.launch {
        try {
            Firebase.auth.sendPasswordResetEmail(cleanEmail).await()
            onSuccess("If an account exists for $cleanEmail, a password reset link has been sent.")
        } catch (e: Exception) {
            Log.e("Auth", "Password reset failed: ${e.javaClass.simpleName}")
            onError(friendlyAuthError(e, isSignUp = false))
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext?.findActivity()
    else -> null
}

private fun resolveDefaultWebClientId(context: Context): String? {
    val resId = context.resources.getIdentifier(
        "default_web_client_id",
        "string",
        context.packageName
    )
    if (resId == 0) return null
    return runCatching { context.getString(resId) }.getOrNull()?.takeIf { it.isNotBlank() }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = resolveDefaultWebClientId(context)
    if (clientId == null) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val activityContext = context.findActivity() ?: context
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

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val clientId = resolveDefaultWebClientId(context)
    if (clientId == null) {
        onAuthError("Google Sign-In is not configured in this APK (missing google-services.json Web Client ID).")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val activity = context.findActivity()
            if (activity == null) {
                onAuthError("Unable to launch Google Sign-In from this screen context.")
                return@launch
            }
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type received.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In cancelled or rejected by Play Services (check Firebase SHA-1 registration): ${e.message}", e)
            onAuthCancelled()
        } catch (e: NoCredentialException) {
            Log.w("Auth", "No Google account available on device: ${e.message}", e)
            onAuthError("No Google account found on this device. Add a Google account in Android Settings and try again.")
        } catch (e: GetCredentialProviderConfigurationException) {
            Log.e("Auth", "Credential provider missing or outdated Play Services", e)
            onAuthError("Google Play Services is unavailable or needs an update to use Google Sign-In.")
        } catch (e: GetCredentialException) {
            Log.e("Auth", "Google Sign-In credential error (${e.type}): ${e.message}", e)
            onAuthError("Google Sign-In failed (${e.errorMessage ?: e.localizedMessage ?: "check SHA-1 & Firebase config"}). Please try again.")
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Sign in failed. Please try again.")
        }
    }
}

/**
 * Prompts Google Password Manager (via Android Credential Manager) to save the user's
 * email & password right after successful email sign-in or account creation.
 */
suspend fun savePasswordToGoogle(
    context: Context,
    credentialManager: CredentialManager,
    email: String,
    password: String
) {
    val cleanEmail = email.trim()
    if (cleanEmail.isBlank() || password.isBlank()) return
    val activity = context.findActivity() ?: return
    withContext(NonCancellable) {
        try {
            val request = CreatePasswordRequest(
                id = cleanEmail,
                password = password
            )
            credentialManager.createCredential(
                context = activity,
                request = request
            )
            Log.d("Auth", "Password saved to Google Password Manager")
        } catch (e: CreateCredentialCancellationException) {
            Log.d("Auth", "User declined saving password to Google: ${e.message}")
        } catch (e: CreateCredentialException) {
            Log.w("Auth", "Could not save password to Google Password Manager: ${e.type} - ${e.message}")
        } catch (e: Exception) {
            Log.w("Auth", "Unexpected error saving password: ${e.message}")
        }
    }
}

/**
 * Opens Google Password Manager with a single-option GetPasswordOption request so users
 * can sign in with a previously saved NearBid email & password in one tap.
 */
fun onUseSavedPasswordClicked(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onPasswordSelected: (email: String, password: String) -> Unit,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onCancelled: () -> Unit = {}
) {
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(GetPasswordOption())
        .build()

    scope.launch {
        try {
            val activity = context.findActivity()
            if (activity == null) {
                onAuthError("Unable to open saved passwords from this screen.")
                return@launch
            }
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is PasswordCredential) {
                onPasswordSelected(cred.id, cred.password)
                Firebase.auth.signInWithEmailAndPassword(cred.id.trim(), cred.password).await()
                onAuthSuccess()
            } else {
                onAuthError("No saved password selected.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.d("Auth", "Saved password picker cancelled: ${e.message}")
            onCancelled()
        } catch (e: NoCredentialException) {
            Log.d("Auth", "No saved passwords found in Google Password Manager")
            onAuthError("No saved NearBid password found in Google Password Manager yet.")
        } catch (e: Exception) {
            Log.e("Auth", "Saved password sign-in failed", e)
            onAuthError(friendlyAuthError(e, isSignUp = false))
        }
    }
}

fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}
