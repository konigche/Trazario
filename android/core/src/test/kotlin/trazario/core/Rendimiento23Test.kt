package trazario.core

import org.junit.jupiter.api.Test

/**
 * Rendimiento de la 2.3 con una casa completa dibujada a lápiz (muros con grosor, divisorios en T y en cruz, puertas):
 * cuánto tarda cada paso al soltar, al arrastrar y al pintar. Solo informa (no falla).
 */
class Rendimiento23Test {
    private fun trazo(A: Plano, pts: List<Pt>): Double {
        val s = pts.map { A.toS(it) }
        A.down(1, s[0].x, s[0].y, "pen", 0, .5)
        for (i in 1 until s.size) { val a = s[i - 1]; val b = s[i]; for (k in 1..25) { val t = k / 25.0; A.move(1, a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, .5) } }
        val t0 = System.nanoTime(); A.up(1); return (System.nanoTime() - t0) / 1e6
    }
    private fun casa(lienzo: Lienzo?, th: Double = .15): Pair<Plano, List<Double>> {
        val A = Plano(rnd = mulberry32(1)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = th
        if (lienzo != null) A.lienzo = lienzo
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(12.0, 0.0), Pt(12.0, 9.0), Pt(0.0, 9.0)), MutableList(4) { 0.0 }, true)); A.computeAtt(); A.fit()
        val t = ArrayList<Double>()
        t += trazo(A, listOf(Pt(.01, 4.0), Pt(6.0, 4.0), Pt(11.99, 4.0)))
        t += trazo(A, listOf(Pt(4.0, .01), Pt(4.0, 4.5), Pt(4.0, 8.99)))
        t += trazo(A, listOf(Pt(8.0, .01), Pt(8.0, 4.5), Pt(8.0, 8.99)))
        t += trazo(A, listOf(Pt(8.01, 6.5), Pt(11.99, 6.5)))
        t += trazo(A, listOf(Pt(.01, 6.5), Pt(3.99, 6.5)))
        t += trazo(A, listOf(Pt(6.0, 4.01), Pt(6.0, 8.99)))
        return A to t
    }
    private fun ms(veces: Int, f: (Int) -> Unit): Double { repeat(5) { f(it) }; val t0 = System.nanoTime(); repeat(veces) { f(it) }; return (System.nanoTime() - t0) / 1e6 / veces }

    @Test fun casaCompleta() {
        val (A, soltar) = casa(null)
        println("R23 trazos=${A.shapes.size} cuartos=${A.cuartos().size} vértices=${A.shapes.sumOf { it.pts.size }}")
        println("R23 soltar (núcleo, con pintar a Grabador): " + soltar.joinToString { "%.1f".format(it) } + " ms")
        val sh = A.shapes.first(); val p0 = sh.pts[0]
        fun tocar(k: Int) { sh.pts[0] = Pt(p0.x + (k % 50) * 1e-4, p0.y) }
        println("R23 cuartos() en frío: %.2f ms".format(ms(40) { tocar(it); A.cuartos() }))
        println("R23 locales() en frío: %.2f ms".format(ms(40) { tocar(it); A.locales() }))
        println("R23 computeAtt: %.2f ms".format(ms(40) { A.computeAtt() }))
        println("R23 pintar en frío (núcleo): %.2f ms".format(ms(40) { tocar(it); A.pintar(Grabador(false)) }))
        println("R23 pintar en caliente (núcleo): %.2f ms".format(ms(40) { A.pintar(Grabador(false)) }))
        val L = LienzoJava2D(1100, 820, 1.0)
        println("R23 pintar en frío (Java2D): %.2f ms".format(ms(20) { tocar(it); A.pintar(L) }))
        sh.pts[0] = p0
        val g = Grabador(); A.pintar(g)
        println("R23 operaciones de dibujo: ${g.ops.size}: " + g.ops.groupingBy { it[0] as String }.eachCount().entries.sortedByDescending { it.value }.take(8))
        // soltar con Java2D (incluye pintar el plano como en la tableta)
        val (_, s2) = casa(LienzoJava2D(1100, 820, 1.0))
        println("R23 soltar con Java2D: " + s2.joinToString { "%.1f".format(it) } + " ms")
        // costo por punto del lápiz durante el trazo
        val q = A.toS(Pt(1.0, 1.0)); A.down(1, q.x, q.y, "pen", 0, .5)
        val tm = ms(400) { k -> A.move(1, q.x + k * .5, q.y + (k % 7), .5) }; A.cancelar(1)
        println("R23 move() por punto: %.4f ms".format(tm))
    }

    /** Perfil por muestreo de soltar un trazo (reconocer, partir, uniones, cuartos y pintar). */
    @Test fun perfilSoltar() {
        val cuenta = HashMap<String, Int>(); val propio = HashMap<String, Int>()
        var corre = true
        val t = Thread { while (corre) casa(null) }; t.start()
        Thread.sleep(500)
        repeat(4000) {
            val st = t.stackTrace; val vistos = HashSet<String>()
            for (f in st) if (f.className.startsWith("trazario")) { val k = f.className.substringAfterLast('.') + "." + f.methodName; if (vistos.add(k)) cuenta[k] = (cuenta[k] ?: 0) + 1 }
            st.firstOrNull { it.className.startsWith("trazario") }?.let { val k = it.className.substringAfterLast('.') + "." + it.methodName; propio[k] = (propio[k] ?: 0) + 1 }
            Thread.sleep(0, 300_000)
        }
        corre = false; t.join()
        println("R23 PERFIL inclusivo: " + cuenta.entries.sortedByDescending { it.value }.take(30).joinToString { "${it.key}=${it.value}" })
        println("R23 PERFIL propio: " + propio.entries.sortedByDescending { it.value }.take(15).joinToString { "${it.key}=${it.value}" })
    }
}
