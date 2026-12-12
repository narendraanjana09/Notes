package com.nsa.notes.crypto

/** Standard, dependency-free primitives (verified against the RFC test vectors in the unit tests). */

object Sha256 {
    private val K = intArrayOf(
        0x428a2f98, 0x71374491, -0x4a3f0431, -0x164a245b, 0x3956c25b, 0x59f111f1, -0x6dc07d5c, -0x54e3a12b, -0x27f85568, 0x12835b01, 0x243185be, 0x550c7dc3,
        0x72be5d74, -0x7f214e02, -0x6423f959, -0x3e640e8c, -0x1b64963f, -0x1041b87a, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
        -0x67c1aeae, -0x57ce3993, -0x4ffcd838, -0x40a68039, -0x391ff40d, -0x2a586eb9, 0x06ca6351, 0x14292967, 0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13,
        0x650a7354, 0x766a0abb, -0x7e3d36d2, -0x6d8dd37b, -0x5d40175f, -0x57e599b5, -0x3db47490, -0x3893ae5d, -0x2e6d17e7, -0x2966f9dc, -0xbf1ca7b, 0x106aa070,
        0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3, 0x748f82ee, 0x78a5636f, -0x7b3787ec, -0x7338fdf8,
        -0x6f410006, -0x5baf9315, -0x41065c09, -0x398e870e,
    )

    fun hash(data: ByteArray): ByteArray {
        val h = intArrayOf(0x6a09e667, -0x4498517b, 0x3c6ef372, -0x5ab00ac6, 0x510e527f, -0x64fa9774, 0x1f83d9ab, 0x5be0cd19)
        val bitLen = data.size.toLong() * 8
        val padded = ByteArray(((data.size + 9 + 63) / 64) * 64)
        data.copyInto(padded); padded[data.size] = 0x80.toByte()
        for (i in 0 until 8) padded[padded.size - 1 - i] = (bitLen ushr (8 * i)).toByte()
        val w = IntArray(64)
        for (off in padded.indices step 64) {
            for (i in 0 until 16) w[i] = ((padded[off + i * 4].toInt() and 0xFF) shl 24) or ((padded[off + i * 4 + 1].toInt() and 0xFF) shl 16) or ((padded[off + i * 4 + 2].toInt() and 0xFF) shl 8) or (padded[off + i * 4 + 3].toInt() and 0xFF)
            for (i in 16 until 64) {
                val s0 = w[i - 15].rotateRight(7) xor w[i - 15].rotateRight(18) xor (w[i - 15] ushr 3)
                val s1 = w[i - 2].rotateRight(17) xor w[i - 2].rotateRight(19) xor (w[i - 2] ushr 10)
                w[i] = w[i - 16] + s0 + w[i - 7] + s1
            }
            var a = h[0]; var b = h[1]; var c = h[2]; var d = h[3]; var e = h[4]; var f = h[5]; var g = h[6]; var hh = h[7]
            for (i in 0 until 64) {
                val t1 = hh + (e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)) + ((e and f) xor (e.inv() and g)) + K[i] + w[i]
                val t2 = (a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)) + ((a and b) xor (a and c) xor (b and c))
                hh = g; g = f; f = e; e = d + t1; d = c; c = b; b = a; a = t1 + t2
            }
            h[0] += a; h[1] += b; h[2] += c; h[3] += d; h[4] += e; h[5] += f; h[6] += g; h[7] += hh
        }
        val out = ByteArray(32)
        for (i in 0 until 8) for (j in 0 until 4) out[i * 4 + j] = (h[i] ushr (24 - 8 * j)).toByte()
        return out
    }
}

object Hmac {
    fun sha256(key: ByteArray, msg: ByteArray): ByteArray {
        var k = if (key.size > 64) Sha256.hash(key) else key
        k = k.copyOf(64)
        val ipad = ByteArray(64) { (k[it].toInt() xor 0x36).toByte() }
        val opad = ByteArray(64) { (k[it].toInt() xor 0x5c).toByte() }
        return Sha256.hash(opad + Sha256.hash(ipad + msg))
    }
}

object Kdf {
    /** RFC 5869 HKDF-SHA256. */
    fun hkdf(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int = 32): ByteArray {
        val prk = Hmac.sha256(if (salt.isEmpty()) ByteArray(32) else salt, ikm)
        val out = ByteArray(length); var t = ByteArray(0); var pos = 0; var i = 1
        while (pos < length) {
            t = Hmac.sha256(prk, t + info + byteArrayOf(i.toByte())); i++
            val n = minOf(t.size, length - pos); t.copyInto(out, pos, 0, n); pos += n
        }
        return out
    }

    /** RFC 8018 PBKDF2-HMAC-SHA256 (used to turn a backup password into a key). */
    fun pbkdf2(password: ByteArray, salt: ByteArray, iterations: Int, length: Int = 32): ByteArray {
        val out = ByteArray(length); var block = 1; var pos = 0
        val k = (if (password.size > 64) Sha256.hash(password) else password).copyOf(64)
        val ipad = ByteArray(64) { (k[it].toInt() xor 0x36).toByte() }; val opad = ByteArray(64) { (k[it].toInt() xor 0x5c).toByte() }
        fun mac(m: ByteArray) = Sha256.hash(opad + Sha256.hash(ipad + m))
        while (pos < length) {
            var u = mac(salt + byteArrayOf((block ushr 24).toByte(), (block ushr 16).toByte(), (block ushr 8).toByte(), block.toByte()))
            val t = u.copyOf()
            for (i in 1 until iterations) { u = mac(u); for (j in t.indices) t[j] = (t[j].toInt() xor u[j].toInt()).toByte() }
            val n = minOf(32, length - pos); t.copyInto(out, pos, 0, n); pos += n; block++
        }
        return out
    }
}

/** RFC 8439 ChaCha20-Poly1305 AEAD. [seal] returns ciphertext || 16-byte tag; [open] returns null if the tag does not verify. */
object ChaCha20Poly1305 {
    private fun le32(b: ByteArray, o: Int) = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8) or ((b[o + 2].toInt() and 0xFF) shl 16) or ((b[o + 3].toInt() and 0xFF) shl 24)

    private fun block(key: ByteArray, counter: Int, nonce: ByteArray, out: ByteArray, outOff: Int) {
        val s = IntArray(16)
        s[0] = 0x61707865; s[1] = 0x3320646e; s[2] = 0x79622d32; s[3] = 0x6b206574
        for (i in 0 until 8) s[4 + i] = le32(key, i * 4)
        s[12] = counter; for (i in 0 until 3) s[13 + i] = le32(nonce, i * 4)
        val x = s.copyOf()
        fun qr(a: Int, b: Int, c: Int, d: Int) {
            x[a] += x[b]; x[d] = (x[d] xor x[a]).rotateLeft(16)
            x[c] += x[d]; x[b] = (x[b] xor x[c]).rotateLeft(12)
            x[a] += x[b]; x[d] = (x[d] xor x[a]).rotateLeft(8)
            x[c] += x[d]; x[b] = (x[b] xor x[c]).rotateLeft(7)
        }
        repeat(10) { qr(0, 4, 8, 12); qr(1, 5, 9, 13); qr(2, 6, 10, 14); qr(3, 7, 11, 15); qr(0, 5, 10, 15); qr(1, 6, 11, 12); qr(2, 7, 8, 13); qr(3, 4, 9, 14) }
        for (i in 0 until 16) { val v = x[i] + s[i]; for (j in 0 until 4) out[outOff + i * 4 + j] = (v ushr (8 * j)).toByte() }
    }

    private fun xor(key: ByteArray, nonce: ByteArray, data: ByteArray): ByteArray {
        val out = ByteArray(data.size); val ks = ByteArray(64); var counter = 1
        var i = 0
        while (i < data.size) {
            block(key, counter++, nonce, ks, 0)
            val n = minOf(64, data.size - i)
            for (j in 0 until n) out[i + j] = (data[i + j].toInt() xor ks[j].toInt()).toByte()
            i += n
        }
        return out
    }

    private class Poly(private val key: ByteArray) {
        private val m = 0x3ffffffL
        private fun w(o: Int) = le32(key, o).toLong() and 0xffffffffL
        private val r0 = w(0) and 0x3ffffff
        private val r1 = (w(3) ushr 2) and 0x3ffff03
        private val r2 = (w(6) ushr 4) and 0x3ffc0ff
        private val r3 = (w(9) ushr 6) and 0x3f03fff
        private val r4 = (w(12) ushr 8) and 0x00fffff
        private val pad = LongArray(4) { le32(key, 16 + it * 4).toLong() and 0xffffffffL }
        private var h0 = 0L; private var h1 = 0L; private var h2 = 0L; private var h3 = 0L; private var h4 = 0L

        private fun u32(b: ByteArray, o: Int) = le32(b, o).toLong() and 0xffffffffL

        private fun blk(b: ByteArray, o: Int, hibit: Long) {
            val t0 = u32(b, o); val t1 = u32(b, o + 4); val t2 = u32(b, o + 8); val t3 = u32(b, o + 12)
            h0 += t0 and m
            h1 += ((t0 ushr 26) or (t1 shl 6)) and m
            h2 += ((t1 ushr 20) or (t2 shl 12)) and m
            h3 += ((t2 ushr 14) or (t3 shl 18)) and m
            h4 += (t3 ushr 8) or hibit
            val s1 = r1 * 5; val s2 = r2 * 5; val s3 = r3 * 5; val s4 = r4 * 5
            var d0 = h0 * r0 + h1 * s4 + h2 * s3 + h3 * s2 + h4 * s1
            var d1 = h0 * r1 + h1 * r0 + h2 * s4 + h3 * s3 + h4 * s2
            var d2 = h0 * r2 + h1 * r1 + h2 * r0 + h3 * s4 + h4 * s3
            var d3 = h0 * r3 + h1 * r2 + h2 * r1 + h3 * r0 + h4 * s4
            var d4 = h0 * r4 + h1 * r3 + h2 * r2 + h3 * r1 + h4 * r0
            var c = d0 ushr 26; h0 = d0 and m
            d1 += c; c = d1 ushr 26; h1 = d1 and m
            d2 += c; c = d2 ushr 26; h2 = d2 and m
            d3 += c; c = d3 ushr 26; h3 = d3 and m
            d4 += c; c = d4 ushr 26; h4 = d4 and m
            h0 += c * 5; c = h0 ushr 26; h0 = h0 and m; h1 += c
        }

        fun update(data: ByteArray) {
            var i = 0
            while (data.size - i >= 16) { blk(data, i, 1L shl 24); i += 16 }
            if (i < data.size) { val last = ByteArray(16); data.copyInto(last, 0, i, data.size); last[data.size - i] = 1; blk(last, 0, 0) }
        }

        fun finish(): ByteArray {
            var c = h1 ushr 26; h1 = h1 and m; h2 += c
            c = h2 ushr 26; h2 = h2 and m; h3 += c
            c = h3 ushr 26; h3 = h3 and m; h4 += c
            c = h4 ushr 26; h4 = h4 and m; h0 += c * 5
            c = h0 ushr 26; h0 = h0 and m; h1 += c
            var g0 = h0 + 5; c = g0 ushr 26; g0 = g0 and m
            var g1 = h1 + c; c = g1 ushr 26; g1 = g1 and m
            var g2 = h2 + c; c = g2 ushr 26; g2 = g2 and m
            var g3 = h3 + c; c = g3 ushr 26; g3 = g3 and m
            val g4 = h4 + c - (1L shl 26)
            if (g4 >= 0) { h0 = g0; h1 = g1; h2 = g2; h3 = g3; h4 = g4 }
            val f0 = (h0 or (h1 shl 26)) and 0xffffffffL
            val f1 = ((h1 ushr 6) or (h2 shl 20)) and 0xffffffffL
            val f2 = ((h2 ushr 12) or (h3 shl 14)) and 0xffffffffL
            val f3 = ((h3 ushr 18) or (h4 shl 8)) and 0xffffffffL
            var f = f0 + pad[0]; val o0 = f and 0xffffffffL
            f = f1 + pad[1] + (f ushr 32); val o1 = f and 0xffffffffL
            f = f2 + pad[2] + (f ushr 32); val o2 = f and 0xffffffffL
            f = f3 + pad[3] + (f ushr 32); val o3 = f and 0xffffffffL
            val out = ByteArray(16)
            longArrayOf(o0, o1, o2, o3).forEachIndexed { i, v -> for (j in 0 until 4) out[i * 4 + j] = (v ushr (8 * j)).toByte() }
            return out
        }
    }

    fun poly1305(key: ByteArray, msg: ByteArray): ByteArray = Poly(key).also { it.update(msg) }.finish()

    private fun macData(aad: ByteArray, ct: ByteArray): ByteArray {
        fun pad16(n: Int) = (16 - n % 16) % 16
        val out = ByteArray(aad.size + pad16(aad.size) + ct.size + pad16(ct.size) + 16)
        aad.copyInto(out, 0); ct.copyInto(out, aad.size + pad16(aad.size))
        val lo = out.size - 16
        for (i in 0 until 8) { out[lo + i] = (aad.size.toLong() ushr (8 * i)).toByte(); out[lo + 8 + i] = (ct.size.toLong() ushr (8 * i)).toByte() }
        return out
    }

    private fun tag(key: ByteArray, nonce: ByteArray, aad: ByteArray, ct: ByteArray): ByteArray {
        val otk = ByteArray(64); block(key, 0, nonce, otk, 0)
        return poly1305(otk.copyOf(32), macData(aad, ct))
    }

    fun seal(key: ByteArray, nonce: ByteArray, aad: ByteArray, plain: ByteArray): ByteArray {
        require(key.size == 32 && nonce.size == 12)
        val ct = xor(key, nonce, plain)
        return ct + tag(key, nonce, aad, ct)
    }

    fun open(key: ByteArray, nonce: ByteArray, aad: ByteArray, sealed: ByteArray): ByteArray? {
        if (sealed.size < 16) return null
        val ct = sealed.copyOfRange(0, sealed.size - 16); val given = sealed.copyOfRange(sealed.size - 16, sealed.size)
        val expect = tag(key, nonce, aad, ct)
        var diff = 0; for (i in 0 until 16) diff = diff or (expect[i].toInt() xor given[i].toInt())
        return if (diff == 0) xor(key, nonce, ct) else null
    }
}
