package com.nsa.notes.crypto

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

private fun hex(s: String) = s.replace(" ", "").replace(":", "").chunked(2).map { it.toInt(16).toByte() }.toByteArray()
private fun ByteArray.hex() = joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }

class CryptoTest {
    @Test fun sha256Abc() = assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Sha256.hash("abc".encodeToByteArray()).hex())

    @Test fun hmacRfc4231Case2() =
        assertEquals("5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843", Hmac.sha256("Jefe".encodeToByteArray(), "what do ya want for nothing?".encodeToByteArray()).hex())

    @Test fun pbkdf2Rfc7914() =
        assertEquals("120fb6cffcf8b32c43e7225256c4f837a86548c92ccc35480805987cb70be17b", Kdf.pbkdf2("password".encodeToByteArray(), "salt".encodeToByteArray(), 1).hex())

    @Test fun hkdfRfc5869Case1() = assertEquals(
        "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865",
        Kdf.hkdf(ByteArray(22) { 0x0b }, hex("000102030405060708090a0b0c"), hex("f0f1f2f3f4f5f6f7f8f9"), 42).hex(),
    )

    @Test fun poly1305Rfc8439() = assertEquals(
        "a8061dc1305136c6c22b8baf0c0127a9",
        ChaCha20Poly1305.poly1305(hex("85d6be7857556d337f4452fe42d506a80103808afb0db2fd4abff6af4149f51b"), "Cryptographic Forum Research Group".encodeToByteArray()).hex(),
    )

    @Test fun chachaPolyRfc8439Aead() {
        val key = ByteArray(32) { (0x80 + it).toByte() }
        val nonce = hex("070000004041424344454647")
        val aad = hex("50515253c0c1c2c3c4c5c6c7")
        val pt = "Ladies and Gentlemen of the class of '99: If I could offer you only one tip for the future, sunscreen would be it.".encodeToByteArray()
        val sealed = ChaCha20Poly1305.seal(key, nonce, aad, pt)
        assertEquals("1ae10b594f09e26a7e902ecbd0600691", sealed.copyOfRange(sealed.size - 16, sealed.size).hex())
        assertEquals("d31a8d34648e60db7b86afbc53ef7ec2", sealed.copyOfRange(0, 16).hex())
        assertContentEquals(pt, ChaCha20Poly1305.open(key, nonce, aad, sealed))
    }

    @Test fun tamperingIsRejected() {
        val key = ByteArray(32) { it.toByte() }; val nonce = ByteArray(12)
        val sealed = ChaCha20Poly1305.seal(key, nonce, ByteArray(0), "secret".encodeToByteArray())
        sealed[0] = (sealed[0].toInt() xor 1).toByte()
        assertNull(ChaCha20Poly1305.open(key, nonce, ByteArray(0), sealed))
    }

    @Test fun cloudRoundTripAndIsolation() {
        val a = Vault.cloud("user-a"); val b = Vault.cloud("user-b")
        val s = a.seal("my private note", "body")
        assertEquals("my private note", a.open(s, "body"))
        assertNull(b.open(s, "body"))      // another account can't read it
        assertNull(a.open(s, "title"))     // can't be moved to another field
        assertNotEquals(s, a.seal("my private note", "body")) // random nonce
        assertEquals(a.tag("Work"), a.tag("work"))
        assertNotEquals(a.tag("Work"), b.tag("Work"))
    }

    @Test fun backupPasswordRoundTrip() {
        val data = ByteArray(5000) { (it * 7).toByte() }
        val enc = BackupCrypto.encrypt(data, "correct horse", iterations = 1000)
        kotlin.test.assertTrue(BackupCrypto.isEncrypted(enc))
        assertContentEquals(data, BackupCrypto.decrypt(enc, "correct horse"))
        assertNull(BackupCrypto.decrypt(enc, "wrong"))
    }
}
