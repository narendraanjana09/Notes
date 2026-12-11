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

class FirebaseException(message: String) : Exception(message)

@Serializable
data class AuthResponse(
    val idToken: String = "",
    val refreshToken: String = "",
    val localId: String = "",
    val email: String = "",
    val displayName: String = "",
    val expiresIn: String = "3600",
)

@Serializable private data class IdpRequest(
    val postBody: String, val requestUri: String = "http://localhost",
    val returnIdpCredential: Boolean = true, val returnSecureToken: Boolean = true,
)
@Serializable private data class RefreshResponse(val id_token: String = "", val refresh_token: String = "", val user_id: String = "")

/** Firebase Authentication through its public REST API, so it works unchanged on Android and iOS. */
class FirebaseAuthRest(private val http: HttpClient) {
    private val base = "https://identitytoolkit.googleapis.com/v1"

    private suspend fun HttpResponse.orThrow(): HttpResponse {
        if (!status.isSuccess()) {
            val msg = runCatching {
                appJson.parseToJsonElement(bodyAsText()).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
            }.getOrNull()
            throw FirebaseException(friendly(msg))
        }
        return this
    }

    private fun friendly(code: String?): String = when {
        code == null -> "Something went wrong. Please try again."
        code.startsWith("EMAIL_EXISTS") -> "An account with this email already exists."
        code.startsWith("INVALID_LOGIN_CREDENTIALS") || code.startsWith("INVALID_PASSWORD") || code.startsWith("EMAIL_NOT_FOUND") ->
            "Incorrect email or password."
        code.startsWith("WEAK_PASSWORD") -> "Password must be at least 6 characters."
        code.startsWith("INVALID_EMAIL") -> "Enter a valid email address."
        code.startsWith("TOO_MANY_ATTEMPTS") -> "Too many attempts. Try again later."
        code.startsWith("OPERATION_NOT_ALLOWED") -> "This sign-in method is not enabled in Firebase yet."
        else -> code.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
    }

    suspend fun signInWithGoogle(googleIdToken: String): AuthResponse =
        http.post("$base/accounts:signInWithIdp") {
            parameter("key", FirebaseConfig.API_KEY)
            contentType(ContentType.Application.Json)
            setBody(IdpRequest(postBody = "id_token=$googleIdToken&providerId=google.com"))
        }.orThrow().body()

    suspend fun signInWithApple(appleIdToken: String, rawNonce: String): AuthResponse =
        http.post("$base/accounts:signInWithIdp") {
            parameter("key", FirebaseConfig.API_KEY)
            contentType(ContentType.Application.Json)
            setBody(IdpRequest(postBody = "id_token=$appleIdToken&providerId=apple.com&nonce=$rawNonce"))
        }.orThrow().body()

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
