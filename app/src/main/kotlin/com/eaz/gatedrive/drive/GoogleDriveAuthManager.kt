package com.eaz.gatedrive.drive

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.tasks.await

sealed interface DriveAuthResult {
    data class Authorized(val accessToken: String) : DriveAuthResult
    data class NeedsResolution(val pendingIntent: PendingIntent) : DriveAuthResult
    data class Error(val message: String) : DriveAuthResult
}

class GoogleDriveAuthManager(private val context: Context) {

    private val authClient = Identity.getAuthorizationClient(context)

    suspend fun authorize(): DriveAuthResult {
        return try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(DRIVE_SCOPE)))
                .build()

            val result = authClient.authorize(request).await()
            if (result.hasResolution()) {
                val pendingIntent = result.pendingIntent
                if (pendingIntent != null) {
                    DriveAuthResult.NeedsResolution(pendingIntent)
                } else {
                    DriveAuthResult.Error("Google authorization requires user action, but no consent intent was provided.")
                }
            } else {
                val token = result.accessToken
                if (!token.isNullOrBlank()) {
                    DriveAuthResult.Authorized(token)
                } else {
                    DriveAuthResult.Error("Google authorization succeeded without an access token.")
                }
            }
        } catch (e: Exception) {
            DriveAuthResult.Error(
                e.localizedMessage
                    ?: "Google Drive sign-in failed. Make sure this app's SHA-1 is registered in Google Cloud Console."
            )
        }
    }

    fun handleAuthorizationIntentResult(data: Intent?): DriveAuthResult {
        if (data == null) {
            return DriveAuthResult.Error("Sign-in was cancelled.")
        }
        return try {
            val result = authClient.getAuthorizationResultFromIntent(data)
            val token = result.accessToken
            if (!token.isNullOrBlank()) {
                DriveAuthResult.Authorized(token)
            } else {
                DriveAuthResult.Error("No access token returned after sign-in.")
            }
        } catch (e: Exception) {
            DriveAuthResult.Error(e.localizedMessage ?: "Failed to complete Google sign-in.")
        }
    }

    companion object {
        // Full Drive scope is required so the app can discover and upload into an already-existing 'gate' folder.
        const val DRIVE_SCOPE = "https://www.googleapis.com/auth/drive"
    }
}
