package com.eaz.gdrive.drive

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

sealed interface DriveAuthResult {
    data class Authorized(val accessToken: String, val email: String?) : DriveAuthResult
    data class NeedsResolution(val pendingIntent: PendingIntent) : DriveAuthResult
    data class Error(val message: String) : DriveAuthResult
    data object Cancelled : DriveAuthResult
}

class GoogleDriveAuthManager(context: Context) {

    private val client = Identity.getAuthorizationClient(context)

    private val request: AuthorizationRequest = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(DRIVE_SCOPE)))
        .build()

    suspend fun authorize(): DriveAuthResult = try {
        toResult(client.authorize(request).await())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        DriveAuthResult.Error(describe(e))
    }

    fun parseConsentResult(data: Intent?): DriveAuthResult {
        if (data == null) return DriveAuthResult.Cancelled
        return try {
            toResult(client.getAuthorizationResultFromIntent(data))
        } catch (e: ApiException) {
            if (e.statusCode == CommonStatusCodes.CANCELED) DriveAuthResult.Cancelled
            else DriveAuthResult.Error(describe(e))
        } catch (e: Exception) {
            DriveAuthResult.Error(describe(e))
        }
    }

    private fun toResult(result: AuthorizationResult): DriveAuthResult {
        if (result.hasResolution()) {
            val intent = result.pendingIntent
                ?: return DriveAuthResult.Error("Google needs your permission but could not open the prompt.")
            return DriveAuthResult.NeedsResolution(intent)
        }
        val token = result.accessToken
        if (token.isNullOrBlank()) return DriveAuthResult.Error("Google did not return an access token.")
        val email = runCatching { result.toGoogleSignInAccount()?.email }.getOrNull()
        return DriveAuthResult.Authorized(token, email)
    }

    private fun describe(e: Exception): String {
        if (e is ApiException && e.statusCode == DEVELOPER_ERROR) {
            return "Google sign-in is not set up for this build. Check the package name and " +
                "SHA-1 fingerprint of the OAuth client in Google Cloud Console."
        }
        return e.localizedMessage ?: "Google sign-in failed."
    }

    companion object {
        /** Full Drive access is needed to find and reuse folders that already exist. */
        const val DRIVE_SCOPE = "https://www.googleapis.com/auth/drive"
        private const val DEVELOPER_ERROR = 10
    }
}
