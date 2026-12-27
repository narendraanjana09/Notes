package com.nsa.notes.data

/**
 * Notes are stored as plain text, one block per line:
 *  `- [ ] x` / `- [x] x` checklist, `- x` bullet, `## x` heading, `---` divider, anything else a paragraph.
 * A line may carry style flags right after its marker: `{u}` underline, `{s}` strikethrough, `{h}` highlight
 * (combinable, e.g. `{us}`). Ranges of any of these, bold and italic follow a `;` inside the same braces, e.g. `{u;b0-5,h2-4}` (start-end, end exclusive). Legacy notes are plain paragraphs, so they open unchanged.
 */
sealed interface Block {
    data class Paragraph(val text: String, val fmt: String = "") : Block
    data class Heading(val text: String, val fmt: String = "") : Block
    data class Check(val text: String, val done: Boolean, val fmt: String = "") : Block
    data class Bullet(val text: String, val fmt: String = "") : Block
    data object Divider : Block
    /** A picture stored by the platform under [name] (a file name, never a full path). */
    data class Image(val name: String) : Block
    /** A hand drawing; [data] is the compact stroke encoding of [Strokes]. */
    data class Drawing(val data: String) : Block
}

object NoteBody {
    private val FmtRegex = Regex("^\\{(?=[^}])([ush]{0,3}(?:;[biush0-9,\\-]*)?)\\}")

    fun parse(body: String): List<Block> = if (body.isEmpty()) emptyList() else body.split('\n').map(::parseLine)

    private fun split(s: String): Pair<String, String> {
        val m = FmtRegex.find(s) ?: return "" to s
        return m.groupValues[1] to s.substring(m.value.length)
    }

    fun parseLine(line: String): Block = when {
        line.startsWith("- [ ] ") -> split(line.removePrefix("- [ ] ")).let { Block.Check(it.second, false, it.first) }
        line == "- [ ]" -> Block.Check("", false)
        line.startsWith("- [x] ") -> split(line.removePrefix("- [x] ")).let { Block.Check(it.second, true, it.first) }
        line == "- [x]" -> Block.Check("", true)
        line.startsWith("- ") -> split(line.removePrefix("- ")).let { Block.Bullet(it.second, it.first) }
        line.startsWith("## ") -> split(line.removePrefix("## ")).let { Block.Heading(it.second, it.first) }
        line == "---" -> Block.Divider
        line.startsWith("![img](") && line.endsWith(")") -> Block.Image(line.removePrefix("![img](").removeSuffix(")"))
        line.startsWith("~draw ") -> Block.Drawing(line.removePrefix("~draw "))
        else -> split(line).let { Block.Paragraph(it.second, it.first) }
    }

    private fun f(fmt: String) = if (fmt.isEmpty()) "" else "{$fmt}"

    fun serialize(blocks: List<Block>): String = blocks.joinToString("\n") {
        when (it) {
            is Block.Paragraph -> f(it.fmt) + it.text
            is Block.Heading -> "## ${f(it.fmt)}${it.text}"
            is Block.Check -> (if (it.done) "- [x] " else "- [ ] ") + f(it.fmt) + it.text
            is Block.Bullet -> "- ${f(it.fmt)}${it.text}"
            Block.Divider -> "---"
            is Block.Image -> "![img](${it.name})"
            is Block.Drawing -> "~draw ${it.data}"
        }
    }

    /** Plain-text preview used on cards and when sharing. */
    fun plain(body: String): String = parse(body).joinToString("\n") {
        when (it) {
            is Block.Paragraph -> it.text
            is Block.Heading -> it.text
            is Block.Check -> (if (it.done) "☑ " else "☐ ") + it.text
            is Block.Bullet -> "• " + it.text
            Block.Divider -> "———"
            is Block.Image -> "[Image]"
            is Block.Drawing -> "[Drawing]"
        }
    }.trim()

    /** Whether any line is a task. Looks only at how lines start, as it runs over every note. */
    fun isChecklist(body: String): Boolean {
        var at = 0
        while (true) {
            if (body.startsWith("- [ ]", at) || body.startsWith("- [x]", at)) { val next = body.getOrNull(at + 5); if (next == null || next == ' ' || next == '\n') return true }
            at = body.indexOf('\n', at) + 1
            if (at == 0) return false
        }
    }
}

/** A pen stroke in a drawing: [argb] colour, [width] in drawing units, [pts] as x,y pairs in a 1000x750 space. */
class Stroke(val argb: Long, val width: Int, val pts: List<Pair<Int, Int>>)

/** Compact text encoding so drawings live inside the note body and sync with it: `RRGGBB,w:x,y x,y;...`. */
object Strokes {
    const val W = 1000
    const val H = 750

    fun encode(strokes: List<Stroke>): String = strokes.joinToString(";") { s ->
        (s.argb and 0xFFFFFF).toString(16).padStart(6, '0') + "," + s.width + ":" + s.pts.joinToString(" ") { "${it.first},${it.second}" }
    }

    fun decode(data: String): List<Stroke> = if (data.isBlank()) emptyList() else data.split(';').mapNotNull { part ->
        runCatching {
            val (head, pts) = part.split(':', limit = 2)
            val (col, w) = head.split(',')
            Stroke(0xFF000000 or col.toLong(16), w.toInt(), pts.split(' ').filter { it.isNotEmpty() }.map { p -> p.split(',').let { it[0].toInt() to it[1].toInt() } })
        }.getOrNull()
    }
}
