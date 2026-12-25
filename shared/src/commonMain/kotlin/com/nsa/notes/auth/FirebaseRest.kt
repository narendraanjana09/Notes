package com.nsa.notes.auth

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

val appJson = Json { ignoreUnknownKeys = true; isLenient = true; explicitNulls = false }

fun createHttpClient(): HttpClient = HttpClient {
    install(ContentNegotiation) { json(appJson) }
    expectSuccess = false
}

open class FirebaseException(message: String) : Exception(message)
/** Firebase only deletes an account soon after its owner signed in. */
class SignInAgainException : FirebaseException("Sign in again first.")

@Serializable
data class AuthResponse(
    val idToken: String = "",
    val refreshToken: String = "",
    val localId: String = "",
    val email: String = "",
    val displayName: String = "",
    val expiresIn: String = "3600",
)

/** No defaults on purpose: kotlinx.serialization skips default values, and Firebase needs every field sent. */
@Serializable private data class IdpRequest(
    val postBody: String, val requestUri: String, val returnIdpCredential: Boolean, val returnSecureToken: Boolean,
)
private fun idp(postBody: String) = IdpRequest(postBody, "http://localhost", returnIdpCredential = true, returnSecureToken = true)
@Serializable private data class TokenRequest(val idToken: String)
@Serializable private data class NameRequest(val idToken: String, val displayName: String, val returnSecureToken: Boolean)
@Serializable private data class LookupUser(val displayName: String = "")
@Serializable private data class LookupResponse(val users: List<LookupUser> = emptyList())
@Serializable private data class RefreshResponse(val id_token: String = "", val refresh_token: String = "", val user_id: String = "")

/** Firebase Authentication through its public REST API, so it works unchanged on Android and iOS. */
class FirebaseAuthRest(private val http: HttpClient) {
    private val base = "https://identitytoolkit.googleapis.com/v1"

    private suspend fun HttpResponse.orThrow(): HttpResponse {
        if (!status.isSuccess()) {
            val msg = runCatching {
                appJson.parseToJsonElement(bodyAsText()).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
            }.getOrNull()
            println("NotesAuth: firebase error " + status + " " + msg)
            if (msg != null && (msg.startsWith("CREDENTIAL_TOO_OLD") || msg.startsWith("TOKEN_EXPIRED"))) throw SignInAgainException()
            throw FirebaseException(friendly(msg))
        }
        return this
    }

    private fun friendly(code: String?): String = when {
        code == null -> "Something went wrong. Please try again."
        code.startsWith("EMAIL_EXISTS") || code.startsWith("CREDENTIAL_ALREADY_IN_USE") ->
            "This email is already linked to another sign-in method. Try the other one."
        code.startsWith("USER_DISABLED") -> "This account has been disabled."
        code.startsWith("TOO_MANY_ATTEMPTS") -> "Too many attempts. Try again in a little while."
        else -> "Couldn't sign you in. Please try again."

    }

    suspend fun signInWithGoogle(googleIdToken: String): AuthResponse =
        http.post("$base/accounts:signInWithIdp") {
            parameter("key", FirebaseConfig.API_KEY)
            contentType(ContentType.Application.Json)
            setBody(idp("id_token=$googleIdToken&providerId=google.com"))
        }.orThrow().body()

    suspend fun signInWithApple(appleIdToken: String, rawNonce: String): AuthResponse =
        http.post("$base/accounts:signInWithIdp") {
            parameter("key", FirebaseConfig.API_KEY)
            contentType(ContentType.Application.Json)
            setBody(idp("id_token=$appleIdToken&providerId=apple.com&nonce=$rawNonce"))
        }.orThrow().body()

    /** The name saved with the account, or empty. */
    suspend fun savedName(idToken: String): String =
        http.post("$base/accounts:lookup") {
            parameter("key", FirebaseConfig.API_KEY)
            contentType(ContentType.Application.Json)
            setBody(TokenRequest(idToken))
        }.orThrow().body<LookupResponse>().users.firstOrNull()?.displayName.orEmpty()

    /** Saves [name] with the account, so the next sign-in starts from it. */
    suspend fun saveName(idToken: String, name: String) {
        http.post("$base/accounts:update") {
            parameter("key", FirebaseConfig.API_KEY)
            contentType(ContentType.Application.Json)
            setBody(NameRequest(idToken, name, returnSecureToken = false))
        }.orThrow()
    }

    /** Permanently deletes the Firebase Auth account the ID token belongs to. */
    suspend fun deleteAccount(idToken: String) {
        http.post("$base/accounts:delete") {
            parameter("key", FirebaseConfig.API_KEY)
            contentType(ContentType.Application.Json)
            setBody("""{"idToken":"$idToken"}""")
        }.orThrow()
    }

    /** Exchanges a refresh token for a fresh ID token, or null if the session is no longer valid. */
    suspend fun refresh(refreshToken: String): Pair<String, String>? {
        val resp = http.post("https://securetoken.googleapis.com/v1/token") {
            parameter("key", FirebaseConfig.API_KEY)
            contentType(ContentType.Application.FormUrlEncoded)
            setBody("grant_type=refresh_token&refresh_token=$refreshToken")
        }
        if (!resp.status.isSuccess()) return null
        val r: RefreshResponse = resp.body()
        return r.id_token to r.refresh_token
    }
}

/** Minimal Realtime Database client over its REST API, authenticated with the user's ID token. */
class RealtimeDbRest(private val http: HttpClient) {
    private fun url(path: String) = "${FirebaseConfig.DATABASE_URL}/$path.json"

    /** Returns the JSON at [path], or null when nothing is stored there. */
    suspend fun get(path: String, idToken: String): JsonElement? {
        val resp = http.get(url(path)) { parameter("auth", idToken) }
        if (!resp.status.isSuccess()) throw FirebaseException("Database read failed (${resp.status.value}).")
        val el = appJson.parseToJsonElement(resp.bodyAsText())
        return if (el is JsonNull) null else el
    }

    /** Child keys under [path] without downloading their values. */
    suspend fun keys(path: String, idToken: String): Set<String> {
        val resp = http.get(url(path)) { parameter("auth", idToken); parameter("shallow", "true") }
        if (!resp.status.isSuccess()) throw FirebaseException("Database read failed (${resp.status.value}).")
        val el = appJson.parseToJsonElement(resp.bodyAsText())
        return (el as? JsonObject)?.keys ?: emptySet()
    }

    suspend fun put(path: String, json: String, idToken: String) {
        val resp = http.put(url(path)) {
            parameter("auth", idToken)
            contentType(ContentType.Application.Json); setBody(json)
        }
        if (!resp.status.isSuccess()) throw FirebaseException("Database write failed (${resp.status.value}).")
    }

    suspend fun delete(path: String, idToken: String) {
        val resp = http.delete(url(path)) { parameter("auth", idToken) }
        if (!resp.status.isSuccess()) throw FirebaseException("Database delete failed (${resp.status.value}).")
    }
}

fun JsonElement?.asObjectOrEmpty(): JsonObject = (this as? JsonObject) ?: JsonObject(emptyMap())
