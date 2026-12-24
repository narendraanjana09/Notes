package com.nsa.notes.auth

import com.nsa.notes.data.Prefs

enum class AuthProvider { Google, Apple }

sealed interface AuthOutcome {
    /** The account is known, but nothing is saved on the device until [AuthRepository.complete]. [name] may be empty. */
    data class Success(val uid: String, val name: String, val email: String, val idToken: String, val refreshToken: String, val provider: AuthProvider) : AuthOutcome
    data object Cancelled : AuthOutcome
    data class Error(val message: String) : AuthOutcome
}

/** Sign-in orchestration. The session (uid, name, email, refresh token) is stored in DataStore. */
class AuthRepository(private val rest: FirebaseAuthRest, private val prefs: Prefs) {

    suspend fun signInWithGoogle(): AuthOutcome = when (val g = requestGoogleIdToken()) {
        GoogleResult.Cancelled -> AuthOutcome.Cancelled
        is GoogleResult.Failure -> AuthOutcome.Error(g.message)
        is GoogleResult.Token -> runCatchingAuth(AuthProvider.Google) { rest.signInWithGoogle(g.idToken) }
    }

    suspend fun signInWithApple(): AuthOutcome = when (val a = requestAppleIdToken()) {
        AppleResult.Cancelled -> AuthOutcome.Cancelled
        is AppleResult.Failure -> AuthOutcome.Error(a.message)
        is AppleResult.Token -> runCatchingAuth(AuthProvider.Apple, a.name) { rest.signInWithApple(a.idToken, a.rawNonce) }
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

    private suspend fun runCatchingAuth(provider: AuthProvider, givenName: String = "", block: suspend () -> AuthResponse): AuthOutcome =
        try { block().toOutcome(provider, givenName.trim()) } catch (e: FirebaseException) { com.nsa.notes.CrashReporter.record("firebase sign-in", e); AuthOutcome.Error(e.message ?: "Couldn't sign you in. Please try again.") }
        catch (e: Exception) { AuthOutcome.Error("Network error. Check your connection and try again.") }

    private suspend fun AuthResponse.toOutcome(provider: AuthProvider, givenName: String): AuthOutcome {
        // The name confirmed at an earlier sign-in comes first, then the one Google or Apple gives.
        val saved = quietly { rest.savedName(idToken) }.orEmpty()
        // Apple won't repeat the name, so keep it with the account even if this sign-in is cancelled.
        if (saved.isBlank() && givenName.isNotEmpty()) quietly { rest.saveName(idToken, givenName) }
        // With no name at all, the email's first part is a better start than an empty field, unless it's one of Apple's made-up addresses.
        val fromEmail = if (email.endsWith("@privaterelay.appleid.com")) "" else email.substringBefore('@').replace('.', ' ')
        val name = listOf(saved, displayName, givenName, fromEmail).firstOrNull { it.isNotBlank() }.orEmpty().trim()
        return AuthOutcome.Success(localId, name, email, idToken, refreshToken, provider)
    }

    /** Signs in on this device under the confirmed [name]. */
    suspend fun complete(a: AuthOutcome.Success, name: String) {
        prefs.setUser(a.uid, name, a.email, a.refreshToken)
        if (name != a.name) quietly { rest.saveName(a.idToken, name) }
    }

    private suspend fun <T> quietly(block: suspend () -> T): T? =
        try { block() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
}
