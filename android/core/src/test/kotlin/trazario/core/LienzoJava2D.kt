package trazario.core

import java.awt.*
import java.awt.geom.*
import java.awt.image.BufferedImage

/** Lienzo sobre Java2D, para ver el plano como imagen en las pruebas (no se usa en la app). */
class LienzoJava2D(val w: Int, val h: Int, val escala: Double = 1.0) : Lienzo {
    val img = BufferedImage((w * escala).toInt(), (h * escala).toInt(), BufferedImage.TYPE_INT_RGB)
    private val g = img.createGraphics().apply {
        setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
    }
    private var path = Path2D.Double()
    private var fill: Paint = Color.BLACK; private var strokeC: Paint = Color.BLACK
    private var lw = 1.0; private var cap = BasicStroke.CAP_BUTT; private var join = BasicStroke.JOIN_MITER; private var dash: FloatArray? = null
    private var fuente = Font("SansSerif", Font.PLAIN, 10); private var align = "start"; private var base = "alphabetic"
    private val pila = ArrayList<AffineTransform>()
    private val patron: Paint by lazy {
        val t = BufferedImage(9, 9, BufferedImage.TYPE_INT_RGB); val q = t.createGraphics()
        q.color = Color.WHITE; q.fillRect(0, 0, 9, 9); q.color = Color(0x8a8a8a); q.drawLine(0, 9, 9, 0); q.drawLine(-2, 2, 2, -2); q.drawLine(7, 11, 11, 7)
        TexturePaint(t, Rectangle2D.Double(0.0, 0.0, 9.0, 9.0))
    }
    init { g.transform = AffineTransform.getScaleInstance(escala, escala) }

    private fun color(v: String): Paint {
        if (v == Lienzo.PATRON) return patron
        if (v.startsWith("#")) { val h = v.substring(1); val full = if (h.length == 3) h.map { "$it$it" }.joinToString("") else h; return Color(full.toInt(16)) }
        val m = Regex("rgba?\\(([^)]*)\\)").find(v) ?: return Color.BLACK
        val p = m.groupValues[1].split(",").map { it.trim() }
        return Color(p[0].toInt(), p[1].toInt(), p[2].toInt(), ((p.getOrNull(3)?.toDouble() ?: 1.0) * 255).toInt())
    }
    override fun setTransform(a: Double, b: Double, c: Double, d: Double, e: Double, f: Double) { g.transform = AffineTransform(a * escala, b * escala, c * escala, d * escala, e * escala, f * escala) }
    override fun fillStyle(v: String) { fill = color(v) }
    override fun strokeStyle(v: String) { strokeC = color(v) }
    override fun lineWidth(v: Double) { lw = v }
    override fun lineCap(v: String) { cap = when (v) { "round" -> BasicStroke.CAP_ROUND; "square" -> BasicStroke.CAP_SQUARE; else -> BasicStroke.CAP_BUTT } }
    override fun lineJoin(v: String) { join = when (v) { "round" -> BasicStroke.JOIN_ROUND; "bevel" -> BasicStroke.JOIN_BEVEL; else -> BasicStroke.JOIN_MITER } }
    override fun font(v: String) {
        val px = Regex("(\\d+(?:\\.\\d+)?)px").find(v)?.groupValues?.get(1)?.toDouble() ?: 10.0
        val bold = Regex("\\b(600|700|bold)\\b").containsMatchIn(v)
        fuente = Font(if (v.contains("Architects")) "Serif" else "SansSerif", if (bold) Font.BOLD else Font.PLAIN, 1).deriveFont(px.toFloat())
    }
    override fun textAlign(v: String) { align = v }
    override fun textBaseline(v: String) { base = v }
    override fun fillRect(x: Double, y: Double, w: Double, h: Double) { g.paint = fill; g.fill(Rectangle2D.Double(x, y, w, h)) }
    override fun beginPath() { path = Path2D.Double() }
    override fun moveTo(x: Double, y: Double) = path.moveTo(x, y)
    override fun lineTo(x: Double, y: Double) { if (path.currentPoint == null) path.moveTo(x, y) else path.lineTo(x, y) }
    override fun quadraticCurveTo(cx: Double, cy: Double, x: Double, y: Double) = path.quadTo(cx, cy, x, y)
    override fun closePath() { if (path.currentPoint != null) path.closePath() }
    override fun fill(evenOdd: Boolean) { path.windingRule = if (evenOdd) Path2D.WIND_EVEN_ODD else Path2D.WIND_NON_ZERO; g.paint = fill; g.fill(path) }
    override fun stroke() { g.paint = strokeC; g.stroke = BasicStroke(lw.toFloat(), cap, join, 10f, dash, 0f); g.draw(path) }
    override fun arc(x: Double, y: Double, r: Double, a0: Double, a1: Double) {
        val ext = Math.toDegrees(-(Math.min(a1 - a0, 2 * Math.PI)))
        path.append(Arc2D.Double(x - r, y - r, 2 * r, 2 * r, Math.toDegrees(-a0), ext, Arc2D.OPEN), path.currentPoint != null)
    }
    override fun rect(x: Double, y: Double, w: Double, h: Double) = path.append(Rectangle2D.Double(x, y, w, h), false)
    override fun roundRect(x: Double, y: Double, w: Double, h: Double, r: Double) = path.append(RoundRectangle2D.Double(x, y, w, h, 2 * r, 2 * r), false)
    private val pilaClip = ArrayList<Shape?>()
    override fun save() { pila.add(g.transform); pilaClip.add(g.clip) }
    override fun restore() { if (pila.isNotEmpty()) g.transform = pila.removeAt(pila.size - 1); if (pilaClip.isNotEmpty()) g.clip = pilaClip.removeAt(pilaClip.size - 1) }
    override fun clipRect(x: Double, y: Double, w: Double, h: Double) { g.clip(Rectangle2D.Double(x, y, w, h)) }
    override fun clipRects(R: List<DoubleArray>) { val a = Area(); for (r in R) a.add(Area(Rectangle2D.Double(r[0], r[1], r[2] - r[0], r[3] - r[1]))); g.clip(a) }
    override fun translate(x: Double, y: Double) = g.translate(x, y)
    override fun rotate(a: Double) = g.rotate(a)
    override fun fillText(t: String, x: Double, y: Double) {
        g.font = fuente; g.paint = fill; val fm = g.fontMetrics; val tw = fm.stringWidth(t)
        val dx = when (align) { "center" -> -tw / 2.0; "right", "end" -> -tw.toDouble(); else -> 0.0 }
        val dy = when (base) { "middle" -> (fm.ascent - fm.descent) / 2.0; "top" -> fm.ascent.toDouble(); else -> 0.0 }
        g.drawString(t, (x + dx).toFloat(), (y + dy).toFloat())
    }
    override fun setLineDash(d: List<Double>) { dash = if (d.isEmpty()) null else d.map { it.toFloat() }.toFloatArray() }
    override fun measureText(t: String): Double { g.font = fuente; return g.fontMetrics.stringWidth(t).toDouble() }
}
