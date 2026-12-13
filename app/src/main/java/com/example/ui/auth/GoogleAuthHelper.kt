package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

object GoogleAuthHelper {

    suspend fun attemptAutoSignIn(context: Context): Result<Boolean> {
        val activity = context.findActivity() ?: return Result.success(false)
        val credentialManager = CredentialManager.create(context)
        val webClientId = context.getString(R.string.default_web_client_id)

        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setAutoSelectEnabled(true)
            .setServerClientId(webClientId)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val result = credentialManager.getCredential(activity, request)
            signInWithGoogleCredential(result.credential)
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (_: NoCredentialException) {
            // Expected on first launch before the user has authorized an account
            Result.success(false)
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Silent Google sign-in cancelled by user", e)
            Result.success(false)
        } catch (e: GetCredentialException) {
            Log.w("Auth", "Silent Google sign-in unavailable: ${e.message}")
            Result.success(false)
        } catch (e: Exception) {
            Log.e("Auth", "Silent Google sign-in error", e)
            Result.failure(e)
        }
    }

    suspend fun onGoogleSignInClicked(context: Context): Result<Unit> {
        val activity = context.findActivity()
            ?: return Result.failure(IllegalStateException("Unable to locate Activity context for Google Sign-In."))
        val credentialManager = CredentialManager.create(context)
        val webClientId = context.getString(R.string.default_web_client_id)

        val signInOption = GetSignInWithGoogleOption.Builder(webClientId)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        return try {
            val result = credentialManager.getCredential(activity, request)
            signInWithGoogleCredential(result.credential)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "User cancelled Google Sign-In", e)
            Result.failure(IllegalStateException("Sign-in cancelled."))
        } catch (e: GetCredentialException) {
            Log.e("Auth", "Google Sign-In failed: ${e.type} - ${e.message}", e)
            Result.failure(IllegalStateException("Google Sign-In failed. Please try again."))
        } catch (e: Exception) {
            Log.e("Auth", "Unexpected error during Google Sign-In", e)
            Result.failure(IllegalStateException("Unable to sign in right now. Please try again."))
        }
    }

    private suspend fun signInWithGoogleCredential(credential: androidx.credentials.Credential) {
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCred = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
            Firebase.auth.signInWithCredential(firebaseCred).await()
        } else {
            throw IllegalStateException("Unsupported credential type received.")
        }
    }

    suspend fun signOut(context: Context) {
        withContext(NonCancellable) {
            try {
                Firebase.auth.signOut()
                val credentialManager = CredentialManager.create(context)
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Error clearing credential state on sign-out", e)
            }
        }
    }
}
