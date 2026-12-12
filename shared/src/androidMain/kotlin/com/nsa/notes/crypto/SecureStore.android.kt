package com.nsa.notes.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.nsa.notes.data.AndroidContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

actual fun secureRandom(n: Int): ByteArray = ByteArray(n).also { java.security.SecureRandom().nextBytes(it) }

private const val ALIAS = "notes_master_wrap_v1"

actual fun loadOrCreateMasterKey(): ByteArray {
    val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    if (!ks.containsAlias(ALIAS)) {
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        }.generateKey()
    }
    val wrap = ks.getKey(ALIAS, null) as SecretKey
    val prefs = AndroidContext.app.getSharedPreferences("vault", android.content.Context.MODE_PRIVATE)
    prefs.getString("mk", null)?.let { stored ->
        runCatching {
            val raw = unb64(stored)
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, wrap, GCMParameterSpec(128, raw.copyOfRange(0, 12))) }
            return c.doFinal(raw.copyOfRange(12, raw.size))
        }
    }
    val mk = secureRandom(32)
    val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, wrap) }
    prefs.edit().putString("mk", b64(c.iv + c.doFinal(mk))).commit()
    return mk
}
