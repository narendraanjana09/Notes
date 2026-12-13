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
    val activity = AndroidContext.activity ?: return GoogleResult.Failure("Couldn't open Google sign-in. Please try again.")
    val manager = CredentialManager.create(activity)
    // The explicit "Sign in with Google" button flow: always shows the account chooser.
    val option = GetSignInWithGoogleOption.Builder(FirebaseConfig.GOOGLE_WEB_CLIENT_ID).build()
    val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
    return try {
        val credential = manager.getCredential(activity, request).credential
        if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            GoogleResult.Token(GoogleIdTokenCredential.createFrom(credential.data).idToken)
        } else {
            GoogleResult.Failure("Couldn't sign you in with Google. Please try again.")
        }
    } catch (e: GetCredentialCancellationException) {
        GoogleResult.Cancelled
    } catch (e: NoCredentialException) {
        GoogleResult.Failure("Add a Google account to this device, then try again.")
    } catch (e: GetCredentialException) {
        GoogleResult.Failure("Couldn't sign you in with Google. Please try again.")
    }
}
