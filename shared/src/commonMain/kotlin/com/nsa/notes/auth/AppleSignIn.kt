package com.nsa.notes.auth

/** Result of "Sign in with Apple". The raw nonce is sent to Firebase; Apple received its SHA-256. */
sealed interface AppleResult {
    data class Token(val idToken: String, val rawNonce: String) : AppleResult
    data object Cancelled : AppleResult
    data class Failure(val message: String) : AppleResult
}

/** iOS only: Swift registers this at launch (AuthenticationServices). Callback-based so Swift can call it. */
object AppleSignIn {
    var provider: ((onToken: (String, String) -> Unit, onCancel: () -> Unit, onError: (String) -> Unit) -> Unit)? = null
    val available: Boolean get() = provider != null
}

suspend fun requestAppleIdToken(): AppleResult {
    val p = AppleSignIn.provider ?: return AppleResult.Failure("Sign in with Apple is not available on this device.")
    return kotlin.coroutines.suspendCoroutine { cont ->
        var done = false
        fun finish(r: AppleResult) { if (!done) { done = true; cont.resumeWith(Result.success(r)) } }
        runCatching { p({ t, n -> finish(AppleResult.Token(t, n)) }, { finish(AppleResult.Cancelled) }, { finish(AppleResult.Failure(it)) }) }
            .onFailure { finish(AppleResult.Failure(it.message ?: "Sign in with Apple failed.")) }
    }
}
