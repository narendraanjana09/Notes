package com.nsa.notes.auth

/**
 * iOS has no built-in Google account sheet. Swift (GoogleSignInProvider.swift) registers a provider at launch
 * that runs Google's OAuth flow in a system web sheet and returns the ID token.
 */
object IosGoogleSignIn {
    var provider: ((onToken: (String) -> Unit, onCancel: () -> Unit, onError: (String) -> Unit) -> Unit)? = null
}

actual suspend fun requestGoogleIdToken(): GoogleResult {
    val p = IosGoogleSignIn.provider
        ?: return GoogleResult.Failure("Google sign-in isn't available right now. Try Apple instead.")
    return kotlin.coroutines.suspendCoroutine { cont ->
        var done = false
        fun finish(r: GoogleResult) { if (!done) { done = true; cont.resumeWith(Result.success(r)) } }
        runCatching { p({ finish(GoogleResult.Token(it)) }, { finish(GoogleResult.Cancelled) }, { println("NotesAuth: google provider error " + it); finish(GoogleResult.Failure("Couldn't sign you in with Google. Please try again.")) }) }
            .onFailure { finish(GoogleResult.Failure("Couldn't sign you in with Google. Please try again.")) }
    }
}
