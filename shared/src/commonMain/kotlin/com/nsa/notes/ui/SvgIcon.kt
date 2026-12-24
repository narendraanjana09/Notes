package com.nsa.notes.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Draws one of the design's inline SVG icons natively. Stroke icons are tinted with [tint]; icons that
 * carry their own colours (logo, Google "G", illustrations) ignore it.
 */
@Composable
fun SvgIcon(
    id: String,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color = Color.Unspecified,
    strokeWidth: Float = 2f,
    filled: Boolean = false,
    round: Boolean = true,
) {
    val parsed = remember(id) { SvgCache.get(id) } ?: return
    val resolvedTint = if (tint == Color.Unspecified) N.c.ink else tint
    Canvas(modifier.size(size)) {
        val scale = this.size.width / parsed.vbW
        scale(scale, scale, pivot = Offset.Zero) {
            parsed.nodes.forEach { drawNode(it, resolvedTint, strokeWidth, filled, round, parsed) }
        }
    }
}

/** Same as [SvgIcon] but sized by width and keeping the SVG aspect ratio (illustrations). */
@Composable
fun SvgImage(id: String, modifier: Modifier = Modifier) {
    val parsed = remember(id) { SvgCache.get(id) } ?: return
    Canvas(modifier) {
        val s = minOf(size.width / parsed.vbW, size.height / parsed.vbH)
        val dx = (size.width - parsed.vbW * s) / 2f
        val dy = (size.height - parsed.vbH * s) / 2f
        translate(dx, dy) { scale(s, s, pivot = Offset.Zero) { parsed.nodes.forEach { drawNode(it, Color.Unspecified, 2f, false, true, parsed) } } }
    }
}

// ---------- model ----------

private sealed interface Node {
    val fill: String?; val stroke: String?; val strokeWidth: Float?; val opacity: Float
    val cap: String?; val join: String?
}
private class PathNode(val d: String, override val fill: String?, override val stroke: String?, override val strokeWidth: Float?,
    override val opacity: Float, override val cap: String?, override val join: String?) : Node {
    val path: Path by lazy { PathParser().parsePathString(d).toPath() }
}
private class RectNode(val x: Float, val y: Float, val w: Float, val h: Float, val rx: Float, override val fill: String?, override val stroke: String?,
    override val strokeWidth: Float?, override val opacity: Float, override val cap: String?, override val join: String?) : Node
private class EllipseNode(val cx: Float, val cy: Float, val rx: Float, val ry: Float, override val fill: String?, override val stroke: String?,
    override val strokeWidth: Float?, override val opacity: Float, override val cap: String?, override val join: String?) : Node
private class GroupNode(val children: List<Node>, val rotate: Triple<Float, Float, Float>?, val translate: Pair<Float, Float>?,
    override val opacity: Float) : Node {
    override val fill: String? = null; override val stroke: String? = null; override val strokeWidth: Float? = null
    override val cap: String? = null; override val join: String? = null
}
private class TextNode(val text: String, val x: Float, val y: Float, val size: Float, override val fill: String?) : Node {
    override val stroke: String? = null; override val strokeWidth: Float? = null; override val opacity = 1f
    override val cap: String? = null; override val join: String? = null
}
private class Gradient(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val stops: List<Pair<Float, Color>>)
private class Parsed(val vbW: Float, val vbH: Float, val nodes: List<Node>, val gradients: Map<String, Gradient>)

// ---------- parser (tiny, only what the design's icons use) ----------

private object SvgCache {
    private val cache = HashMap<String, Parsed?>()
    fun get(id: String): Parsed? = cache.getOrPut(id) {
        val data = IconData.all[id] ?: DuoIcons.all[id] ?: return@getOrPut null
        val vb = Regex("""<!--vb ([\d.]+) ([\d.]+) ([\d.]+) ([\d.]+)-->""").find(data.body)
        val w = vb?.groupValues?.get(3)?.toFloat() ?: data.viewBox
        val h = vb?.groupValues?.get(4)?.toFloat() ?: data.viewBox
        val body = data.body.replace(Regex("""<!--.*?-->"""), "")
        val gradients = HashMap<String, Gradient>()
        Regex("""<linearGradient([^>]*)>(.*?)</linearGradient>""").findAll(body).forEach { m ->
            val a = attrs(m.groupValues[1])
            val stops = Regex("""<stop([^>]*)/?>""").findAll(m.groupValues[2]).map { s ->
                val sa = attrs(s.groupValues[1]); (sa["offset"]?.toFloat() ?: 0f) to parseColor(sa["stop-color"] ?: "#000000")
            }.toList()
            gradients[a["id"] ?: ""] = Gradient(a["x1"]?.toFloat() ?: 0f, a["y1"]?.toFloat() ?: 0f, a["x2"]?.toFloat() ?: 1f, a["y2"]?.toFloat() ?: 0f, stops)
        }
        val stripped = body.replace(Regex("""<defs>.*?</defs>"""), "")
        Parsed(w, h, parseNodes(stripped), gradients)
    }

    private fun attrs(s: String): Map<String, String> =
        Regex("""([\w-]+)="([^"]*)"""").findAll(s).associate { it.groupValues[1] to it.groupValues[2] }

    private fun parseNodes(src: String): List<Node> {
        val out = ArrayList<Node>()
        var i = 0
        val tag = Regex("""<(/?)(\w+)([^>]*?)(/?)>""")
        val stack = ArrayList<Triple<Map<String, String>, ArrayList<Node>, Int>>()
        var current = out
        var pendingText: Triple<Map<String, String>, Int, Int>? = null
        for (m in tag.findAll(src)) {
            val closing = m.groupValues[1] == "/"; val name = m.groupValues[2]; val a = attrs(m.groupValues[3]); val self = m.groupValues[4] == "/"
            if (closing) {
                if (name == "g" && stack.isNotEmpty()) {
                    val (ga, children, _) = stack.removeAt(stack.size - 1)
                    current = if (stack.isEmpty()) out else stack.last().second
                    val tr = ga["transform"].orEmpty()
                    val rot = Regex("""rotate\(([-\d.]+)[ ,]+([-\d.]+)[ ,]+([-\d.]+)\)""").find(tr)?.let { Triple(it.groupValues[1].toFloat(), it.groupValues[2].toFloat(), it.groupValues[3].toFloat()) }
                    val tra = Regex("""translate\(([-\d.]+)[ ,]+([-\d.]+)\)""").find(tr)?.let { it.groupValues[1].toFloat() to it.groupValues[2].toFloat() }
                    current.add(GroupNode(children, rot, tra, ga["opacity"]?.toFloat() ?: 1f))
                } else if (name == "text") {
                    val (ta, start, _) = pendingText ?: continue
                    val content = src.substring(start, m.range.first)
                    current.add(TextNode(content, ta["x"]?.toFloat() ?: 0f, ta["y"]?.toFloat() ?: 0f, ta["font-size"]?.toFloat() ?: 10f, ta["fill"]))
                    pendingText = null
                }
                continue
            }
            val op = a["opacity"]?.toFloat() ?: 1f
            when (name) {
                "g" -> { val list = ArrayList<Node>(); stack.add(Triple(a, list, 0)); current = list }
                "text" -> pendingText = Triple(a, m.range.last + 1, 0)
                "path" -> current.add(PathNode(a["d"].orEmpty(), a["fill"], a["stroke"], a["stroke-width"]?.toFloat(), op, a["stroke-linecap"], a["stroke-linejoin"]))
                "rect" -> current.add(RectNode(a["x"]?.toFloat() ?: 0f, a["y"]?.toFloat() ?: 0f, a["width"]?.toFloat() ?: 0f, a["height"]?.toFloat() ?: 0f,
                    a["rx"]?.toFloat() ?: 0f, a["fill"], a["stroke"], a["stroke-width"]?.toFloat(), op, a["stroke-linecap"], a["stroke-linejoin"]))
                "circle" -> { val r = a["r"]?.toFloat() ?: 0f
                    current.add(EllipseNode(a["cx"]?.toFloat() ?: 0f, a["cy"]?.toFloat() ?: 0f, r, r, a["fill"], a["stroke"], a["stroke-width"]?.toFloat(), op, a["stroke-linecap"], a["stroke-linejoin"])) }
                "ellipse" -> current.add(EllipseNode(a["cx"]?.toFloat() ?: 0f, a["cy"]?.toFloat() ?: 0f, a["rx"]?.toFloat() ?: 0f, a["ry"]?.toFloat() ?: 0f,
                    a["fill"], a["stroke"], a["stroke-width"]?.toFloat(), op, a["stroke-linecap"], a["stroke-linejoin"]))
            }
            if (self && name == "g") { /* empty group */ val (ga, ch, _) = stack.removeAt(stack.size - 1); current = if (stack.isEmpty()) out else stack.last().second; current.add(GroupNode(ch, null, null, 1f)) }
        }
        return out
    }

    fun parseColor(s: String): Color {
        val h = s.trim().removePrefix("#")
        return when (h.length) {
            3 -> Color(("FF" + h.map { "$it$it" }.joinToString("")).toLong(16))
            6 -> Color(("FF$h").toLong(16))
            8 -> Color(h.toLong(16))
            else -> Color.Black
        }
    }
}

// ---------- drawing ----------

private fun DrawScope.drawNode(n: Node, tint: Color, strokeWidth: Float, filledTint: Boolean, round: Boolean, parsed: Parsed) {
    when (n) {
        is GroupNode -> {
            val inner: DrawScope.() -> Unit = { n.children.forEach { drawNode(it, tint, strokeWidth, filledTint, round, parsed) } }
            val withTranslate: DrawScope.() -> Unit = if (n.translate != null) ({ translate(n.translate.first, n.translate.second, inner) }) else inner
            if (n.rotate != null) rotate(n.rotate.first, Offset(n.rotate.second, n.rotate.third), withTranslate) else withTranslate()
        }
        is TextNode -> { /* the only text is a decorative glyph in the strikethrough icon; the line below carries the meaning */ }
        else -> drawShape(n, tint, strokeWidth, filledTint, round, parsed)
    }
}

private fun DrawScope.drawShape(n: Node, tint: Color, strokeWidth: Float, filledTint: Boolean, round: Boolean, parsed: Parsed) {
    val explicitPaint = n.fill != null && n.fill != "none" && n.fill != "currentColor" || (n.stroke != null && n.stroke != "none")
    // Icons that hard-code the light-mode ink colour follow the tint instead, so they stay visible in dark mode.
    fun ink(c: Color) = if (c.copy(alpha = 1f) == Color(0xFF2B1A10)) tint.copy(alpha = tint.alpha * c.alpha) else c
    // Fill
    val fillBrush: Brush? = when {
        n.fill == null -> if (filledTint && !explicitPaint) SolidColor(tint.copy(alpha = tint.alpha * n.opacity)) else null
        n.fill == "none" -> null
        n.fill == "currentColor" -> SolidColor(tint)
        n.fill!!.startsWith("url(#") -> {
            val g = parsed.gradients[n.fill!!.removePrefix("url(#").removeSuffix(")")]
            val b = boundsOf(n)
            g?.let { Brush.linearGradient(colors = it.stops.map { s -> s.second }, start = Offset(b.left + it.x1 * b.width, b.top + it.y1 * b.height), end = Offset(b.left + it.x2 * b.width, b.top + it.y2 * b.height)) }
        }
        else -> SolidColor(ink(SvgCache.parseColor(n.fill!!)).let { it.copy(alpha = it.alpha * n.opacity) })
    }
    // Stroke: shapes with no explicit paint are stroked in the tint (the icon set is stroke based)
    val strokeColor: Color? = when {
        n.stroke != null && n.stroke != "none" -> ink(SvgCache.parseColor(n.stroke!!)).let { it.copy(alpha = it.alpha * n.opacity) }
        n.stroke == null && (n.fill == null || n.fill == "none") -> tint
        else -> null
    }
    val sw = n.strokeWidth ?: strokeWidth
    val style = Stroke(
        width = sw,
        cap = if (n.cap == "round" || (n.cap == null && round)) StrokeCap.Round else StrokeCap.Butt,
        join = if (n.join == "round" || (n.join == null && round)) StrokeJoin.Round else StrokeJoin.Miter,
    )
    fun paint(draw: (Brush?, Color?) -> Unit) = draw(fillBrush, strokeColor)
    when (n) {
        is PathNode -> { fillBrush?.let { drawPath(n.path, it) }; strokeColor?.let { drawPath(n.path, it, style = style) } }
        is RectNode -> {
            val rr = RoundRect(Rect(n.x, n.y, n.x + n.w, n.y + n.h), CornerRadius(n.rx, n.rx))
            val p = Path().apply { addRoundRect(rr) }
            fillBrush?.let { drawPath(p, it) }; strokeColor?.let { drawPath(p, it, style = style) }
        }
        is EllipseNode -> {
            val p = Path().apply { addOval(Rect(n.cx - n.rx, n.cy - n.ry, n.cx + n.rx, n.cy + n.ry)) }
            fillBrush?.let { drawPath(p, it) }; strokeColor?.let { drawPath(p, it, style = style) }
        }
        else -> {}
    }
}

private fun boundsOf(n: Node): Rect = when (n) {
    is RectNode -> Rect(n.x, n.y, n.x + n.w, n.y + n.h)
    is EllipseNode -> Rect(n.cx - n.rx, n.cy - n.ry, n.cx + n.rx, n.cy + n.ry)
    is PathNode -> n.path.getBounds()
    else -> Rect(Offset.Zero, Size(1f, 1f))
}
