package trazario.app

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import trazario.core.Lienzo

/**
 * El contexto 2D de canvas de la web sobre un Canvas de Android.
 * Coordenadas en dp (px CSS): `densidad` convierte a píxeles en cada setTransform, como el dpr de la web.
 */
class LienzoAndroid(var canvas: Canvas, var densidad: Float) : Lienzo {
    private val path = Path()
    private var vacio = true
    private val mFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val mStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeMiter = 10f }
    private val mTexto = Paint(Paint.ANTI_ALIAS_FLAG).apply { isSubpixelText = true }
    private val matriz = Matrix()
    private var base = "alphabetic"
    private var fuenteActual = ""

    companion object {
        private val colores = java.util.concurrent.ConcurrentHashMap<String, Int>()
        fun color(v: String): Int = colores.getOrPut(v) {
            val s = v.trim()
            if (s.startsWith("#")) {
                val h = s.substring(1); val full = if (h.length == 3) h.map { "$it$it" }.joinToString("") else h
                return@getOrPut (0xFF000000.toInt() or full.toInt(16))
            }
            val m = Regex("rgba?\\(([^)]*)\\)").find(s) ?: return@getOrPut Color.BLACK
            val p = m.groupValues[1].split(",").map { it.trim() }
            Color.argb(((p.getOrNull(3)?.toFloat() ?: 1f) * 255 + .5f).toInt(), p[0].toInt(), p[1].toInt(), p[2].toInt())
        }

        @Volatile private var patron: Pair<Float, BitmapShader>? = null
        /** El achurado de muros: el mismo lienzo de 9×9 de la web, a la densidad de la pantalla. */
        fun achurado(densidad: Float): BitmapShader {
            patron?.let { if (it.first == densidad) return it.second }
            val n = Math.max(9, Math.round(9 * densidad)); val k = n / 9f
            val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); val c = Canvas(b)
            c.drawColor(Color.WHITE)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF8A8A8A.toInt(); strokeWidth = k; style = Paint.Style.STROKE }
            c.scale(k, k); c.drawLine(0f, 9f, 9f, 0f, p); c.drawLine(-2f, 2f, 2f, -2f, p); c.drawLine(7f, 11f, 11f, 7f, p)
            val sh = BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            sh.setLocalMatrix(Matrix().apply { setScale(1 / k, 1 / k) })
            patron = densidad to sh; return sh
        }

        private val fuentes = java.util.concurrent.ConcurrentHashMap<String, Pair<Typeface, Float>>()
        fun fuente(v: String): Pair<Typeface, Float> = fuentes.getOrPut(v) {
            val px = Regex("(\\d+(?:\\.\\d+)?)px").find(v)?.groupValues?.get(1)?.toFloat() ?: 10f
            val peso = Regex("^\\s*(\\d00)\\b").find(v)?.groupValues?.get(1)?.toInt() ?: if (v.contains("bold")) 700 else 400
            val tf = if (v.contains("Architects")) Estilo.mano else when {
                peso >= 700 -> Estilo.sistemaNegrita; peso >= 600 -> Estilo.sistemaSemi; peso >= 500 -> Estilo.sistemaMedio; else -> Estilo.sistema
            }
            tf to px
        }
    }

    override fun setTransform(a: Double, b: Double, c: Double, d: Double, e: Double, f: Double) {
        val k = densidad
        matriz.setValues(floatArrayOf((a * k).toFloat(), (c * k).toFloat(), (e * k).toFloat(), (b * k).toFloat(), (d * k).toFloat(), (f * k).toFloat(), 0f, 0f, 1f))
        canvas.setMatrix(matriz)
    }

    private fun estilo(p: Paint, v: String) {
        if (v == Lienzo.PATRON) { p.shader = achurado(densidad); p.color = Color.BLACK } else { p.shader = null; p.color = color(v) }
    }
    override fun fillStyle(v: String) { estilo(mFill, v); if (v != Lienzo.PATRON) mTexto.color = color(v) }
    override fun strokeStyle(v: String) = estilo(mStroke, v)
    override fun lineWidth(v: Double) { mStroke.strokeWidth = v.toFloat() }
    override fun lineCap(v: String) { mStroke.strokeCap = when (v) { "round" -> Paint.Cap.ROUND; "square" -> Paint.Cap.SQUARE; else -> Paint.Cap.BUTT } }
    override fun lineJoin(v: String) { mStroke.strokeJoin = when (v) { "round" -> Paint.Join.ROUND; "bevel" -> Paint.Join.BEVEL; else -> Paint.Join.MITER } }
    override fun font(v: String) {
        if (v == fuenteActual) return; fuenteActual = v
        val (tf, px) = fuente(v); mTexto.typeface = tf; mTexto.textSize = px
        // Architects Daughter solo trae el peso normal: el 700 de las cotas confirmadas se simula
        mTexto.isFakeBoldText = v.contains("Architects") && Regex("^\\s*(700|bold)").containsMatchIn(v)
    }
    override fun textAlign(v: String) { mTexto.textAlign = when (v) { "center" -> Paint.Align.CENTER; "right", "end" -> Paint.Align.RIGHT; else -> Paint.Align.LEFT } }
    override fun textBaseline(v: String) { base = v }
    override fun fillRect(x: Double, y: Double, w: Double, h: Double) { canvas.drawRect(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat(), mFill) }
    override fun beginPath() { path.rewind(); vacio = true }
    override fun moveTo(x: Double, y: Double) { path.moveTo(x.toFloat(), y.toFloat()); vacio = false }
    override fun lineTo(x: Double, y: Double) { if (vacio) moveTo(x, y) else path.lineTo(x.toFloat(), y.toFloat()) }
    override fun quadraticCurveTo(cx: Double, cy: Double, x: Double, y: Double) { if (vacio) moveTo(cx, cy); path.quadTo(cx.toFloat(), cy.toFloat(), x.toFloat(), y.toFloat()) }
    override fun closePath() { if (!vacio) path.close() }
    override fun fill(evenOdd: Boolean) { path.fillType = if (evenOdd) Path.FillType.EVEN_ODD else Path.FillType.WINDING; canvas.drawPath(path, mFill) }
    override fun stroke() { canvas.drawPath(path, mStroke) }
    override fun arc(x: Double, y: Double, r: Double, a0: Double, a1: Double) {
        val sw = Math.min(a1 - a0, 2 * Math.PI)
        if (sw >= 2 * Math.PI - 1e-9) {
            if (!vacio) path.lineTo((x + r * Math.cos(a0)).toFloat(), (y + r * Math.sin(a0)).toFloat())
            path.addCircle(x.toFloat(), y.toFloat(), r.toFloat(), Path.Direction.CW); vacio = false; return
        }
        val o = RectF((x - r).toFloat(), (y - r).toFloat(), (x + r).toFloat(), (y + r).toFloat())
        path.arcTo(o, Math.toDegrees(a0).toFloat(), Math.toDegrees(sw).toFloat(), vacio); vacio = false
    }
    override fun rect(x: Double, y: Double, w: Double, h: Double) { path.addRect(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat(), Path.Direction.CW); vacio = false }
    override fun roundRect(x: Double, y: Double, w: Double, h: Double, r: Double) {
        path.addRoundRect(RectF(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat()), r.toFloat(), r.toFloat(), Path.Direction.CW); vacio = false
    }
    override fun clipRect(x: Double, y: Double, w: Double, h: Double) { canvas.clipRect(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat()) }
    /** M13: recorta a la unión de los rectángulos que cambiaron (un camino de rectángulos, relleno sin huecos). */
    override fun clipRects(R: List<DoubleArray>) {
        if (R.isEmpty()) return
        val q = Path(); q.fillType = Path.FillType.WINDING
        for (r in R) q.addRect(r[0].toFloat(), r[1].toFloat(), r[2].toFloat(), r[3].toFloat(), Path.Direction.CW)
        canvas.clipPath(q)
    }
    override fun save() { canvas.save() }
    override fun restore() { canvas.restore() }
    override fun translate(x: Double, y: Double) { canvas.translate(x.toFloat(), y.toFloat()) }
    override fun rotate(a: Double) { canvas.rotate(Math.toDegrees(a).toFloat()) }
    override fun fillText(t: String, x: Double, y: Double) {
        val fm = mTexto.fontMetrics
        val dy = when (base) { "middle" -> -(fm.ascent + fm.descent) / 2; "top", "hanging" -> -fm.ascent; "bottom" -> -fm.descent; else -> 0f }
        canvas.drawText(t, x.toFloat(), (y + dy).toFloat(), mTexto)
    }
    override fun setLineDash(d: List<Double>) { mStroke.pathEffect = if (d.isEmpty()) null else DashPathEffect(d.map { it.toFloat() }.toFloatArray(), 0f) }
    override fun measureText(t: String): Double = mTexto.measureText(t).toDouble()
}
