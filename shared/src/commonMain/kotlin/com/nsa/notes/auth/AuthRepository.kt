package com.nsa.notes.auth

import com.nsa.notes.data.Prefs

sealed interface AuthOutcome {
    data class Success(val uid: String, val name: String, val email: String, val idToken: String) : AuthOutcome
    data object Cancelled : AuthOutcome
    data class Error(val message: String) : AuthOutcome
}

/** Sign-in orchestration. The session (uid, name, email, refresh token) is stored in DataStore. */
class AuthRepository(private val rest: FirebaseAuthRest, private val prefs: Prefs) {

    suspend fun signInWithGoogle(): AuthOutcome = when (val g = requestGoogleIdToken()) {
        GoogleResult.Cancelled -> AuthOutcome.Cancelled
        is GoogleResult.Failure -> AuthOutcome.Error(g.message)
        is GoogleResult.Token -> runCatchingAuth { rest.signInWithGoogle(g.idToken) }
    }

    suspend fun signInWithApple(): AuthOutcome = when (val a = requestAppleIdToken()) {
        AppleResult.Cancelled -> AuthOutcome.Cancelled
        is AppleResult.Failure -> AuthOutcome.Error(a.message)
        is AppleResult.Token -> runCatchingAuth { rest.signInWithApple(a.idToken, a.rawNonce) }
    }

    /** A valid ID token for the signed-in user, refreshing it if needed; null when signed out. */
    suspend fun freshIdToken(): Pair<String, String>? {
        val s = prefs.current()
        if (!s.signedIn) return null
        val refresh = prefs.refreshToken() ?: return null
        val (id, newRefresh) = rest.refresh(refresh) ?: return null
        if (newRefresh.isNotEmpty() && newRefresh != refresh) prefs.setUser(s.userUid, s.userName, s.userEmail, newRefresh)
        return s.userUid to id
    }

    suspend fun signOut() = prefs.clearUser()

    /** Deletes the Firebase account itself (call after the cloud data is gone), then signs out locally. */
    suspend fun deleteAccount(idToken: String) { rest.deleteAccount(idToken); prefs.clearUser() }

    private suspend fun runCatchingAuth(block: suspend () -> AuthResponse): AuthOutcome =
        try { block().persist() } catch (e: FirebaseException) { com.nsa.notes.CrashReporter.record("firebase sign-in", e); AuthOutcome.Error(e.message ?: "Couldn't sign you in. Please try again.") }
        catch (e: Exception) { AuthOutcome.Error("Network error. Check your connection and try again.") }

    private suspend fun AuthResponse.persist(): AuthOutcome {
        val display = displayName.ifBlank { email.substringBefore('@') }
        prefs.setUser(localId, display, email, refreshToken)
        return AuthOutcome.Success(localId, display, email, idToken)
    }
}
