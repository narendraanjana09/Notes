package com.nsa.notes.data

/** Minimal ZIP container (STORED entries, UTF-8 names) so backups are portable with no platform code. */
object Zip {
    private val table = IntArray(256) { n -> var c = n; repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor -306674912 else c ushr 1 }; c }
    fun crc32(b: ByteArray): Int { var c = -1; for (x in b) c = table[(c xor x.toInt()) and 0xFF] xor (c ushr 8); return c.inv() }

    private fun ByteArrayBuilder.u16(v: Int) { add(v and 0xFF); add((v ushr 8) and 0xFF) }
    private fun ByteArrayBuilder.u32(v: Int) { u16(v and 0xFFFF); u16((v ushr 16) and 0xFFFF) }

    private class ByteArrayBuilder {
        private var buf = ByteArray(1024); var size = 0; private set
        fun add(b: Int) { ensure(1); buf[size++] = b.toByte() }
        fun add(b: ByteArray) { ensure(b.size); b.copyInto(buf, size); size += b.size }
        private fun ensure(n: Int) { if (size + n > buf.size) buf = buf.copyOf(maxOf(buf.size * 2, size + n)) }
        fun bytes(): ByteArray = buf.copyOf(size)
    }

    fun write(entries: List<Pair<String, ByteArray>>): ByteArray {
        val out = ByteArrayBuilder(); val central = ByteArrayBuilder()
        for ((name, data) in entries) {
            val n = name.encodeToByteArray(); val crc = crc32(data); val offset = out.size
            out.u32(0x04034b50); out.u16(20); out.u16(0x0800); out.u16(0); out.u16(0); out.u16(0x21)
            out.u32(crc); out.u32(data.size); out.u32(data.size); out.u16(n.size); out.u16(0); out.add(n); out.add(data)
            central.u32(0x02014b50); central.u16(20); central.u16(20); central.u16(0x0800); central.u16(0); central.u16(0); central.u16(0x21)
            central.u32(crc); central.u32(data.size); central.u32(data.size); central.u16(n.size); central.u16(0); central.u16(0)
            central.u16(0); central.u16(0); central.u32(0); central.u32(offset); central.add(n)
        }
        val cdOffset = out.size; val cd = central.bytes(); out.add(cd)
        out.u32(0x06054b50); out.u16(0); out.u16(0); out.u16(entries.size); out.u16(entries.size); out.u32(cd.size); out.u32(cdOffset); out.u16(0)
        return out.bytes()
    }

    private fun ByteArray.u16(o: Int) = (this[o].toInt() and 0xFF) or ((this[o + 1].toInt() and 0xFF) shl 8)
    private fun ByteArray.u32(o: Int) = u16(o) or (u16(o + 2) shl 16)

    /** Reads every entry of a ZIP whose entries are stored uncompressed (what [write] produces). */
    fun read(z: ByteArray): Map<String, ByteArray> {
        var eocd = z.size - 22
        while (eocd >= 0 && z.u32(eocd) != 0x06054b50) eocd--
        require(eocd >= 0) { "Not a zip file" }
        val count = z.u16(eocd + 10); var p = z.u32(eocd + 16)
        val out = LinkedHashMap<String, ByteArray>()
        repeat(count) {
            require(z.u32(p) == 0x02014b50) { "Corrupt zip" }
            val method = z.u16(p + 10); val size = z.u32(p + 24); val nameLen = z.u16(p + 28); val extra = z.u16(p + 30); val comment = z.u16(p + 32); val lho = z.u32(p + 42)
            val name = z.decodeToString(p + 46, p + 46 + nameLen)
            require(method == 0) { "This zip uses compression the app can't read; re-export it from Notes." }
            val start = lho + 30 + z.u16(lho + 26) + z.u16(lho + 28)
            if (!name.endsWith("/")) out[name] = z.copyOfRange(start, start + size)
            p += 46 + nameLen + extra + comment
        }
        return out
    }
}
