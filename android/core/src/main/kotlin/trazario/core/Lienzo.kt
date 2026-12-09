package trazario.core

/**
 * Lo mínimo de un contexto 2D de canvas que usa el dibujo del plano.
 * En Android lo implementa un Canvas con Paint; en las pruebas, el Grabador.
 * Los estilos van como cadenas CSS ('#111', 'rgba(0,0,0,.16)', PATRON) para comparar con la web.
 */
interface Lienzo {
    fun setTransform(a: Double, b: Double, c: Double, d: Double, e: Double, f: Double)
    fun fillStyle(v: String)
    fun strokeStyle(v: String)
    fun lineWidth(v: Double)
    fun lineCap(v: String)
    fun lineJoin(v: String)
    fun font(v: String)
    fun textAlign(v: String)
    fun textBaseline(v: String)
    fun fillRect(x: Double, y: Double, w: Double, h: Double)
    fun beginPath()
    fun moveTo(x: Double, y: Double)
    fun lineTo(x: Double, y: Double)
    fun quadraticCurveTo(cx: Double, cy: Double, x: Double, y: Double)
    fun closePath()
    fun fill(evenOdd: Boolean = false)
    fun stroke()
    fun arc(x: Double, y: Double, r: Double, a0: Double, a1: Double)
    fun rect(x: Double, y: Double, w: Double, h: Double)
    fun roundRect(x: Double, y: Double, w: Double, h: Double, r: Double)
    fun save()
    fun restore()
    fun translate(x: Double, y: Double)
    fun rotate(a: Double)
    fun fillText(t: String, x: Double, y: Double)
    fun setLineDash(d: List<Double>)
    fun measureText(t: String): Double
    /** Recorta lo que sigue a un rectángulo (hasta el restore). Por defecto no hace nada (Grabador). */
    fun clipRect(x: Double, y: Double, w: Double, h: Double) {}
    /** Recorta a la unión de varios rectángulos (x0, y0, x1, y1). Por defecto, a la caja de todos. */
    fun clipRects(R: List<DoubleArray>) { if (R.isEmpty()) return
        val x0 = R.minOf { it[0] }; val y0 = R.minOf { it[1] }; clipRect(x0, y0, R.maxOf { it[2] } - x0, R.maxOf { it[3] } - y0) }

    companion object { const val PATRON = "patron" }
}

/** Métrica de texto determinista de las pruebas: caracteres × 0.55 × tamaño de letra. */
fun anchoTextoPrueba(font: String, txt: String): Double {
    val m = Regex("(\\d+(?:\\.\\d+)?)px").find(font)
    val px = m?.groupValues?.get(1)?.toDouble() ?: 10.0
    return txt.codePointCount(0, txt.length) * 0.55 * px
}

/** Lienzo que solo anota las órdenes (para pruebas de paridad y para calcular etiquetas sin pintar). */
class Grabador(val grabar: Boolean = true) : Lienzo {
    val ops = ArrayList<List<Any>>()
    private var fontActual = "10px sans-serif"
    private fun a(op: String, vararg args: Any) { if (grabar) ops.add(listOf(op, *args)) }
    override fun setTransform(a: Double, b: Double, c: Double, d: Double, e: Double, f: Double) = a("setTransform", a, b, c, d, e, f)
    override fun fillStyle(v: String) = a("set", "fillStyle", v)
    override fun strokeStyle(v: String) = a("set", "strokeStyle", v)
    override fun lineWidth(v: Double) = a("set", "lineWidth", v)
    override fun lineCap(v: String) = a("set", "lineCap", v)
    override fun lineJoin(v: String) = a("set", "lineJoin", v)
    override fun font(v: String) { fontActual = v; a("set", "font", v) }
    override fun textAlign(v: String) = a("set", "textAlign", v)
    override fun textBaseline(v: String) = a("set", "textBaseline", v)
    override fun fillRect(x: Double, y: Double, w: Double, h: Double) = a("fillRect", x, y, w, h)
    override fun beginPath() = a("beginPath")
    override fun moveTo(x: Double, y: Double) = a("moveTo", x, y)
    override fun lineTo(x: Double, y: Double) = a("lineTo", x, y)
    override fun quadraticCurveTo(cx: Double, cy: Double, x: Double, y: Double) = a("quadraticCurveTo", cx, cy, x, y)
    override fun closePath() = a("closePath")
    override fun fill(evenOdd: Boolean) = if (evenOdd) a("fill", "evenodd") else a("fill")
    override fun stroke() = a("stroke")
    override fun arc(x: Double, y: Double, r: Double, a0: Double, a1: Double) = a("arc", x, y, r, a0, a1)
    override fun rect(x: Double, y: Double, w: Double, h: Double) = a("rect", x, y, w, h)
    override fun roundRect(x: Double, y: Double, w: Double, h: Double, r: Double) = a("roundRect", x, y, w, h, r)
    override fun save() = a("save")
    override fun restore() = a("restore")
    override fun translate(x: Double, y: Double) = a("translate", x, y)
    override fun rotate(a: Double) = a("rotate", a)
    override fun fillText(t: String, x: Double, y: Double) = a("fillText", t, x, y)
    override fun setLineDash(d: List<Double>) = a("setLineDash", d)
    override fun measureText(t: String) = anchoTextoPrueba(fontActual, t)
}
