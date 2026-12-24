package com.nsa.notes.auth

/** Result of "Sign in with Apple". The raw nonce is sent to Firebase; Apple received its SHA-256.
 * [Token.name] is empty except the first time someone signs in: Apple shares it only once. */
sealed interface AppleResult {
    data class Token(val idToken: String, val rawNonce: String, val name: String) : AppleResult
    data object Cancelled : AppleResult
    data class Failure(val message: String) : AppleResult
}

/** iOS only: Swift registers this at launch (AuthenticationServices). Callback-based so Swift can call it. */
object AppleSignIn {
    var provider: ((onToken: (String, String, String) -> Unit, onCancel: () -> Unit, onError: (String) -> Unit) -> Unit)? = null
    val available: Boolean get() = provider != null
}

suspend fun requestAppleIdToken(): AppleResult {
    val p = AppleSignIn.provider ?: return AppleResult.Failure("Sign in with Apple isn't available on this device.")
    return kotlin.coroutines.suspendCoroutine { cont ->
        var done = false
        fun finish(r: AppleResult) { if (!done) { done = true; cont.resumeWith(Result.success(r)) } }
        runCatching { p({ t, n, name -> finish(AppleResult.Token(t, n, name)) }, { finish(AppleResult.Cancelled) }, { finish(AppleResult.Failure("Couldn't sign you in with Apple. Please try again.")) }) }
            .onFailure { finish(AppleResult.Failure("Couldn't sign you in with Apple. Please try again.")) }
    }
}
