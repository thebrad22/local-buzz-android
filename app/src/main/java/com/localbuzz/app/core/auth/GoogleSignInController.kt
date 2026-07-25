package com.localbuzz.app.core.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

/**
 * Wraps Android Credential Manager + the Google ID library for Sign In and
 * Create Account's "Continue with Google" — the only place a Credential
 * Manager type is touched; call sites only ever see [GoogleSignInResult].
 * Not Hilt-injected (it needs the calling Activity's [Context], not an
 * application-scoped one, since `getCredential` shows system UI) —
 * constructed directly with `LocalContext.current` where used, see
 * `GoogleSignInButton`.
 */
sealed interface GoogleSignInResult {
    data class Success(val idToken: String) : GoogleSignInResult

    /** The user dismissed the system account picker — never treated as an
     * error (APP_SPEC.md: "handle user cancellation without showing an error"). */
    data object Cancelled : GoogleSignInResult

    /** No web client ID configured (no `google-services.json`), no Google
     * Play Services, or no Google account on the device. */
    data object NotAvailable : GoogleSignInResult
    data class Error(val message: String?) : GoogleSignInResult
}

class GoogleSignInController(private val context: Context) {

    /** [filterByAuthorizedAccounts] is `false` for the common "sign in or
     * register with any Google account" case; a future "Link Google
     * account" flow could set this `true` to only offer accounts already
     * used with this app. */
    suspend fun signIn(filterByAuthorizedAccounts: Boolean = false): GoogleSignInResult {
        val webClientId = resolveGoogleWebClientId(context) ?: return GoogleSignInResult.NotAvailable

        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(filterByAuthorizedAccounts)
            .setServerClientId(webClientId)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val response = CredentialManager.create(context).getCredential(context, request)
            val bundleData = response.credential.data
            try {
                GoogleSignInResult.Success(GoogleIdTokenCredential.createFrom(bundleData).idToken)
            } catch (parseError: GoogleIdTokenParsingException) {
                GoogleSignInResult.Error("Couldn't read the Google credential.")
            }
        } catch (cancellation: GetCredentialCancellationException) {
            GoogleSignInResult.Cancelled
        } catch (noCredential: NoCredentialException) {
            GoogleSignInResult.NotAvailable
        } catch (other: GetCredentialException) {
            GoogleSignInResult.Error(other.message)
        }
    }
}
