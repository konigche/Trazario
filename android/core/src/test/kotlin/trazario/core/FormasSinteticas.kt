package trazario.core

/**
 * 2.20: trazos sintéticos «a mano» de formas cerradas para entrenar y medir el reconocimiento: círculos, cuadrados,
 * rectángulos, triángulos y elipses suaves, de 30 a 400 px, con esquinas redondeadas por la mano, temblor, ondulación,
 * giro, inicio en cualquier punto, cierre que se pasa o no llega, y más puntos donde el lápiz va lento (esquinas).
 */
object FormasSinteticas {
    /** Lo que se quiso dibujar. */
    enum class Clase { CIRCULO, CUADRADO, RECTANGULO, TRIANGULO }

    class Caso(val clase: Clase, val px: Double, val muestras: List<Muestra>)

    /** Contorno ideal (en px, centrado en 0) como lista de vértices, o null si es círculo. */
    private fun vertices(c: Clase, s: Double, r: () -> Double): List<Pt>? = when (c) {
        Clase.CIRCULO -> null
        Clase.CUADRADO -> { val h = s / 2 * (1 + (r() - .5) * .08); val v = s / 2 * (1 + (r() - .5) * .08); listOf(Pt(-h, -v), Pt(h, -v), Pt(h, v), Pt(-h, v)) }
        Clase.RECTANGULO -> { val asp = 1.35 + r() * 1.9; val w = s; val h = s / asp; listOf(Pt(-w / 2, -h / 2), Pt(w / 2, -h / 2), Pt(w / 2, h / 2), Pt(-w / 2, h / 2)) }
        Clase.TRIANGULO -> { val k = r(); val a = Pt(-s / 2, s * .36); val b = Pt(s / 2, s * .36); val cx = -s / 2 + s * (.2 + .6 * k); listOf(a, b, Pt(cx, -s * (.45 + .25 * r()))) }
    }

    /** Recorrido ideal denso (paso 1 px) con esquinas redondeadas de radio [rc] (fracción del lado más corto). */
    private fun contorno(c: Clase, s: Double, rc: Double, asp: Double, r: () -> Double): List<Pt> {
        val V = vertices(c, s, r)
        if (V == null) { val R = s / 2; val Ry = R / asp; val n = Math.max(40, (2 * Math.PI * R).toInt())
            return (0 until n).map { val g = 2 * Math.PI * it / n; Pt(R * Math.cos(g), Ry * Math.sin(g)) } }
        val out = ArrayList<Pt>(); val n = V.size
        val lmin = (0 until n).minOf { D(V[it], V[(it + 1) % n]) }; val rad = rc * lmin
        for (i in 0 until n) {
            val a = V[(i - 1 + n) % n]; val b = V[i]; val c2 = V[(i + 1) % n]
            val la = D(a, b); val lc = D(b, c2)
            val p0 = Pt(b.x + (a.x - b.x) / la * rad, b.y + (a.y - b.y) / la * rad); val p1 = Pt(b.x + (c2.x - b.x) / lc * rad, b.y + (c2.y - b.y) / lc * rad)
            // la esquina: curva de Bézier cuadrática p0 → b → p1
            val m = Math.max(2, (rad / 1.0).toInt())
            for (k in 0..m) { val t = k.toDouble() / m; val u = 1 - t
                out.add(Pt(u * u * p0.x + 2 * u * t * b.x + t * t * p1.x, u * u * p0.y + 2 * u * t * b.y + t * t * p1.y)) }
            // el lado hasta la siguiente esquina
            val q0 = p1; val l2 = D(c2, V[(i + 2) % n]); val q1 = Pt(c2.x + (b.x - c2.x) / lc * rad, c2.y + (b.y - c2.y) / lc * rad)
            val L = D(q0, q1); val mm = Math.max(2, L.toInt())
            for (k in 1 until mm) { val t = k.toDouble() / mm; out.add(Pt(q0.x + (q1.x - q0.x) * t, q0.y + (q1.y - q0.y) * t)) }
            if (l2 < 0) break
        }
        return out
    }

    fun caso(c: Clase, px: Double, r: () -> Double, asp: Double = 1.0): Caso {
        // la mano: más redondeo y ondulación relativa en lo chico
        val chico = px < 90
        val rc = (if (chico) .10 + r() * .32 else .04 + r() * .22)
        val P0 = contorno(c, px, rc, asp, r)
        val n = P0.size
        val inicio = (r() * n).toInt()
        val giro = (r() - .5) * (if (c == Clase.TRIANGULO) 40.0 else 14.0) * Math.PI / 180
        val amp1 = px * (.006 + r() * (if (chico) .03 else .018)); val f1 = 1 + r() * 2.5; val ph1 = r() * 6.28
        val amp2 = px * (.003 + r() * .012); val f2 = 3 + r() * 5; val ph2 = r() * 6.28
        val jit = .4 + r() * 1.0
        // cierre: se pasa (+) o no llega (−), hasta 10 % del perímetro
        val cierre = (r() - .3) * .17
        val total = (n * (1 + cierre)).toInt().coerceAtLeast(n / 2)
        val out = ArrayList<Muestra>()
        var acum = 0.0
        val cx = 400 + r() * 200; val cy = 400 + r() * 200
        // curvatura local para «más lento en las esquinas» (más muestras)
        for (k in 0 until total) {
            val i = (inicio + k) % n; val p = P0[i]; val a = P0[(i - 2 + n) % n]; val b = P0[(i + 2) % n]
            val g1 = Math.atan2(p.y - a.y, p.x - a.x); val g2 = Math.atan2(b.y - p.y, b.x - p.x)
            var dg = g2 - g1; while (dg > Math.PI) dg -= 2 * Math.PI; while (dg < -Math.PI) dg += 2 * Math.PI
            val paso = (2.0 + r() * 4.0) / (1 + Math.abs(dg) * 6)
            acum += 1.0
            if (acum < paso) continue
            acum = 0.0
            val t = k.toDouble() / n * 2 * Math.PI
            val nx = -(b.y - a.y); val ny = b.x - a.x; val nl = Math.hypot(nx, ny).let { if (it < 1e-9) 1.0 else it }
            val off = amp1 * Math.sin(f1 * t + ph1) + amp2 * Math.sin(f2 * t + ph2)
            val x0 = p.x + nx / nl * off + (r() - .5) * 2 * jit; val y0 = p.y + ny / nl * off + (r() - .5) * 2 * jit
            val x = x0 * Math.cos(giro) - y0 * Math.sin(giro); val y = x0 * Math.sin(giro) + y0 * Math.cos(giro)
            out.add(Muestra(cx + x, cy + y))
        }
        return Caso(c, px, out)
    }

    /** El juego de entrenamiento/medición: [n] casos por clase y tamaño. */
    fun juego(semilla: Int, n: Int, tamanos: List<Double> = listOf(32.0, 45.0, 60.0, 80.0, 110.0, 160.0, 240.0, 380.0)): List<Caso> {
        val r = mulberry32(semilla); val out = ArrayList<Caso>()
        for (c in Clase.values()) for (s in tamanos) repeat(n) {
            val asp = if (c == Clase.CIRCULO && r() < .3) 1.1 + r() * .35 else 1.0
            out.add(caso(c, s, r, asp)) }
        return out
    }

    /** Qué salió: círculo (arcos), triángulo (3 rectas), cuadrilátero (4 rectas), u otra cosa. */
    fun clasificar(s: Reconocido?): String {
        if (s == null) return "nada"
        if (!s.closed) return "abierto"
        val m = s.pts.size; val arcos = (0 until m).count { Js.o0(s.bulge.getOrNull(it)) != 0.0 }
        return when {
            arcos == m -> "circulo"
            arcos == 0 && m == 3 -> "triangulo"
            arcos == 0 && m == 4 -> "cuadrilatero"
            else -> "otro($m,$arcos)"
        }
    }
    fun esperado(c: Clase) = when (c) { Clase.CIRCULO -> "circulo"; Clase.TRIANGULO -> "triangulo"; else -> "cuadrilatero" }
}
