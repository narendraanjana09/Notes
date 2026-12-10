package com.nsa.notes.auth

/** Result of the platform's native "Sign in with Google" sheet. */
sealed interface GoogleResult {
    data class Token(val idToken: String) : GoogleResult
    data object Cancelled : GoogleResult
    data class Failure(val message: String) : GoogleResult
}

/** Android: Credential Manager. iOS: a provider registered from Swift (see iosApp/README). */
expect suspend fun requestGoogleIdToken(): GoogleResult
