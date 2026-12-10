package com.nsa.notes.auth

/**
 * iOS has no built-in Google account sheet. Swift registers a provider at launch that wraps the
 * GoogleSignIn-iOS SDK and returns the ID token (see iosApp/README.md).
 */
object IosGoogleSignIn {
    var provider: (suspend () -> String?)? = null
}

actual suspend fun requestGoogleIdToken(): GoogleResult {
    val p = IosGoogleSignIn.provider
        ?: return GoogleResult.Failure("Google sign-in is not configured on iOS yet.")
    return runCatching { p() }.fold(
        onSuccess = { if (it.isNullOrEmpty()) GoogleResult.Cancelled else GoogleResult.Token(it) },
        onFailure = { GoogleResult.Failure(it.message ?: "Google sign-in failed.") },
    )
}
