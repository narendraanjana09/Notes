package com.nsa.notes.crypto

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** Platform secure random bytes. */
expect fun secureRandom(n: Int): ByteArray

/**
 * The device master key: 32 random bytes that never leave the device.
 * Android: wrapped by an AndroidKeyStore key. iOS: Keychain (available after first unlock, included in encrypted device backups).
 */
expect fun loadOrCreateMasterKey(): ByteArray

@OptIn(ExperimentalEncodingApi::class)
internal fun b64(b: ByteArray) = Base64.encode(b)
@OptIn(ExperimentalEncodingApi::class)
internal fun unb64(s: String) = Base64.decode(s)

/**
 * Encryption for everything the app stores or syncs.
 *
 *  - **Local** text fields and picture files use sub-keys of the device master key ([seal]/[open], [sealBytes]/[openBytes]).
 *  - **Cloud** documents use a key derived from the signed-in account ([cloud]), so every device of that account can read them.
 *  - **Backups** use a key derived from a password the user picks ([BackupCrypto]).
 *
 * Every value is ChaCha20-Poly1305 with a random 96-bit nonce and a context string as associated data, so a value can't be
 * moved to another field, and any tampering is detected. Sealed strings start with [PREFIX]; anything without the prefix is
 * treated as legacy plain text, which is how existing notes are migrated in place.
 */
object Vault {
    const val PREFIX = "e1:"
    private val IMG_MAGIC = byteArrayOf(0x4E, 0x45, 0x4E, 0x43, 0x31) // "NENC1"

    private val master: ByteArray by lazy { loadOrCreateMasterKey() }
    private val textKey: ByteArray by lazy { Kdf.hkdf(master, "notes".encodeToByteArray(), "local-text-v1".encodeToByteArray()) }
    private val imageKey: ByteArray by lazy { Kdf.hkdf(master, "notes".encodeToByteArray(), "local-image-v1".encodeToByteArray()) }

    internal fun sealWith(key: ByteArray, ctx: String, plain: ByteArray): ByteArray {
        val nonce = secureRandom(12)
        return nonce + ChaCha20Poly1305.seal(key, nonce, ctx.encodeToByteArray(), plain)
    }
    internal fun openWith(key: ByteArray, ctx: String, data: ByteArray): ByteArray? =
        if (data.size < 28) null else ChaCha20Poly1305.open(key, data.copyOfRange(0, 12), ctx.encodeToByteArray(), data.copyOfRange(12, data.size))

    fun isSealed(s: String) = s.startsWith(PREFIX)

    /** Encrypts a text field. Empty strings stay empty (nothing to hide, and it keeps blank titles cheap). */
    fun seal(plain: String, field: String): String =
        if (plain.isEmpty() || isSealed(plain)) plain else PREFIX + b64(sealWith(textKey, "local:$field", plain.encodeToByteArray()))

    /** Decrypts a text field; legacy plain text passes through; an undecryptable value returns [UNREADABLE]. */
    fun open(stored: String, field: String): String {
        if (!isSealed(stored)) return stored
        val raw = runCatching { unb64(stored.removePrefix(PREFIX)) }.getOrNull() ?: return UNREADABLE
        return openWith(textKey, "local:$field", raw)?.decodeToString() ?: UNREADABLE
    }
    const val UNREADABLE = "🔒 Can't be decrypted on this device"

    fun isSealedBytes(b: ByteArray) = b.size > IMG_MAGIC.size + 28 && IMG_MAGIC.indices.all { b[it] == IMG_MAGIC[it] }
    fun sealBytes(plain: ByteArray, name: String): ByteArray = if (isSealedBytes(plain)) plain else IMG_MAGIC + sealWith(imageKey, "img:$name", plain)
    fun openBytes(stored: ByteArray, name: String): ByteArray? =
        if (!isSealedBytes(stored)) stored else openWith(imageKey, "img:$name", stored.copyOfRange(IMG_MAGIC.size, stored.size))

    // ---- cloud ----
    /** Same on every device signed in as [uid]. */
    fun cloud(uid: String): CloudCrypto = CloudCrypto(Kdf.hkdf(CLOUD_PEPPER.encodeToByteArray(), uid.encodeToByteArray(), "cloud-v1".encodeToByteArray()))

    private const val CLOUD_PEPPER = "com.nsa.notes/cloud/2026-pepper-v1"
}

class CloudCrypto internal constructor(private val key: ByteArray) {
    fun seal(plain: String, ctx: String): String = "c1:" + b64(Vault.sealWith(key, "cloud:$ctx", plain.encodeToByteArray()))
    /** Null when the value isn't ours or fails authentication. Plain legacy values (no prefix) are returned as is. */
    fun open(stored: String, ctx: String): String? {
        if (!stored.startsWith("c1:")) return stored
        val raw = runCatching { unb64(stored.removePrefix("c1:")) }.getOrNull() ?: return null
        return Vault.openWith(key, "cloud:$ctx", raw)?.decodeToString()
    }
    /** Stable, non-reversible id for a name (used for folder keys so the cloud doesn't see folder names). */
    fun tag(name: String): String = Hmac.sha256(key, name.lowercase().encodeToByteArray()).take(10).joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
}

/** Password-protected backups: "NBKP1" | iterations(4) | salt(16) | sealed payload. */
object BackupCrypto {
    private val MAGIC = "NBKP1".encodeToByteArray()
    private const val ITER = 120_000

    fun isEncrypted(b: ByteArray) = b.size > MAGIC.size + 20 && MAGIC.indices.all { b[it] == MAGIC[it] }

    fun encrypt(payload: ByteArray, password: String, iterations: Int = ITER): ByteArray {
        val salt = secureRandom(16)
        val key = Kdf.pbkdf2(password.encodeToByteArray(), salt, iterations)
        val it4 = byteArrayOf((iterations ushr 24).toByte(), (iterations ushr 16).toByte(), (iterations ushr 8).toByte(), iterations.toByte())
        return MAGIC + it4 + salt + Vault.sealWith(key, "backup-v1", payload)
    }

    /** Returns null for a wrong password or a damaged file. */
    fun decrypt(file: ByteArray, password: String): ByteArray? {
        if (!isEncrypted(file)) return null
        var p = MAGIC.size
        val iterations = ((file[p].toInt() and 0xFF) shl 24) or ((file[p + 1].toInt() and 0xFF) shl 16) or ((file[p + 2].toInt() and 0xFF) shl 8) or (file[p + 3].toInt() and 0xFF)
        p += 4
        if (iterations !in 1..2_000_000) return null
        val salt = file.copyOfRange(p, p + 16); p += 16
        val key = Kdf.pbkdf2(password.encodeToByteArray(), salt, iterations)
        return Vault.openWith(key, "backup-v1", file.copyOfRange(p, file.size))
    }
}
