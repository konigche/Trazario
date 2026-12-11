package trazario.core

import org.junit.jupiter.api.Test

class FormasDiagTest {
    @Test fun ratios() {
        val casos = FormasSinteticas.juego(77, 30)
        val view = Vista(0.0, 0.0, 100.0); val px = .01
        val rows = HashMap<String, ArrayList<DoubleArray>>()
        for (c in casos) {
            val raw = c.muestras.map { Pt(it.x / 100, it.y / 100) }
            val tl = pathLen(raw); val L = FormasCerradas.lazo(raw, Js.max(26 * px, tl * .06)) ?: continue
            val A = FormasCerradas.ajustes(L).associateBy { it.clase }
            rows.getOrPut(c.clase.toString()) { ArrayList() }.add(doubleArrayOf(A["circulo"]!!.error, A["cuadrilatero"]!!.error, A["triangulo"]!!.error))
        }
        for ((k, v) in rows) {
            fun q(xs: List<Double>) = xs.sorted().let { s -> listOf(.05, .25, .5, .75, .95).map { "%.3f".format(s[(it * (s.size - 1)).toInt()]) } }
            println("DIAG $k n=${v.size} ec=${q(v.map { it[0] })} eq=${q(v.map { it[1] })} et=${q(v.map { it[2] })} ec/eq=${q(v.map { it[0] / it[1] })} et/eq=${q(v.map { it[2] / it[1] })}")
        }
    }
}
