package com.nsa.notes.auth

import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.nsa.notes.data.AndroidContext

actual suspend fun requestGoogleIdToken(): GoogleResult {
    val activity = AndroidContext.activity ?: return GoogleResult.Failure("No active screen to show Google sign-in.")
    val manager = CredentialManager.create(activity)
    // The explicit "Sign in with Google" button flow: always shows the account chooser.
    val option = GetSignInWithGoogleOption.Builder(FirebaseConfig.GOOGLE_WEB_CLIENT_ID).build()
    val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
    return try {
        val credential = manager.getCredential(activity, request).credential
        if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            GoogleResult.Token(GoogleIdTokenCredential.createFrom(credential.data).idToken)
        } else {
            GoogleResult.Failure("Unexpected credential type.")
        }
    } catch (e: GetCredentialCancellationException) {
        GoogleResult.Cancelled
    } catch (e: NoCredentialException) {
        GoogleResult.Failure("No Google account found on this device.")
    } catch (e: GetCredentialException) {
        GoogleResult.Failure(e.message ?: "Google sign-in failed.")
    }
}
