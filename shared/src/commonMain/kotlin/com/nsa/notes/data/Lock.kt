package com.nsa.notes.data

import androidx.compose.runtime.Composable
import okio.ByteString
import okio.ByteString.Companion.decodeHex
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString

/** How locked notes are opened: not chosen yet, with the phone's own screen lock, or with a password made in the app. */
enum class LockMethod { None, Phone, Password }

const val MIN_PASSWORD = 6

/** Salted, stretched password hash (PBKDF2 with HMAC-SHA256). The password itself is never stored. */
object PasswordHash {
    const val ROUNDS = 30_000

    fun newSalt(): String = secureRandomBytes(16).toByteString().hex()

    fun derive(password: String, saltHex: String, rounds: Int = ROUNDS): String {
        val key = password.encodeUtf8()
        var u: ByteString = (saltHex.decodeHex().toByteArray() + byteArrayOf(0, 0, 0, 1)).toByteString().hmacSha256(key)
        val out = u.toByteArray()
        repeat(rounds - 1) {
            u = u.hmacSha256(key)
            for (i in out.indices) out[i] = (out[i].toInt() xor u[i].toInt()).toByte()
        }
        return out.toByteString().hex()
    }

    /** Compares without stopping at the first difference. */
    fun same(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var d = 0
        for (i in a.indices) d = d or (a[i].code xor b[i].code)
        return d == 0
    }
}

/** Bytes from the system's secure random generator. */
expect fun secureRandomBytes(n: Int): ByteArray

/** What the phone would ask for: [Any] when it has both and does not say which, [None] when only a PIN or passcode is set up. */
enum class AuthKind { Fingerprint, Face, Any, None }

enum class AuthResult { Ok, Cancelled, Failed }

/** The system's "confirm it's you" prompt. Results arrive on the main thread. */
interface DeviceAuth {
    fun kind(): AuthKind
    /** True when the phone has a screen lock (PIN, pattern, password, passcode). */
    fun hasScreenLock(): Boolean
    /** True when a fingerprint or face is set up and can be used without the phone's PIN. */
    fun hasBiometrics(): Boolean
    /** Fingerprint, face or the phone's PIN. */
    fun phoneLock(onResult: (AuthResult) -> Unit)
    /** Fingerprint or face only. */
    fun biometrics(onResult: (AuthResult) -> Unit)
    /** Takes the system's prompt away again. */
    fun cancel()
}

@Composable
expect fun rememberDeviceAuth(): DeviceAuth

/** Hides the app's picture in the recent-apps list while locked notes are on screen. */
expect fun platformHideInRecents(hide: Boolean)

/**
 * Leaving the app locks the notes again. Opening the photo picker or a "save as" page from a note also leaves the app for a moment;
 * that one trip is let through.
 */
object LockSession {
    private var until = 0L
    fun allowTrip() { until = nowMillis() + 5 * 60_000 }
    fun takeTrip(): Boolean = (nowMillis() < until).also { until = 0L }
}
