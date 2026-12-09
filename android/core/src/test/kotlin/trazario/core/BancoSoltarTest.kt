package trazario.core

import org.junit.jupiter.api.Test

/** 2.6: banco de tiempos para comparar optimizaciones (mediana de muchas corridas). Solo informa. */
class BancoSoltarTest {
    private fun trazo(A: Plano, pts: List<Pt>): Double {
        val s = pts.map { A.toS(it) }
        A.down(1, s[0].x, s[0].y, "pen", 0, .5)
        for (i in 1 until s.size) { val a = s[i - 1]; val b = s[i]; for (k in 1..25) { val t = k / 25.0; A.move(1, a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, .5) } }
        val t0 = System.nanoTime(); A.up(1); return (System.nanoTime() - t0) / 1e6
    }
    private fun casa(): List<Double> {
        val A = Plano(rnd = mulberry32(1)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = .15; A.lienzo = Grabador(false); A.pinturaParcial = true
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(12.0, 0.0), Pt(12.0, 9.0), Pt(0.0, 9.0)), MutableList(4) { 0.0 }, true)); A.computeAtt(); A.fit()
        return listOf(trazo(A, listOf(Pt(.01, 4.0), Pt(11.99, 4.0))), trazo(A, listOf(Pt(4.0, .01), Pt(4.0, 8.99))), trazo(A, listOf(Pt(8.0, .01), Pt(8.0, 8.99))),
            trazo(A, listOf(Pt(8.01, 6.5), Pt(11.99, 6.5))), trazo(A, listOf(Pt(.01, 6.5), Pt(3.99, 6.5))), trazo(A, listOf(Pt(6.0, 4.01), Pt(6.0, 8.99))))
    }
    @Test fun banco() {
        repeat(30) { casa() }
        val r = List(60) { casa() }
        val med = (0 until 6).map { i -> r.map { it[i] }.sorted()[30] }
        println("BANCO soltar (up, por zonas) mediana por trazo: " + med.joinToString { "%.2f".format(it) } + " ms; suma %.2f ms".format(med.sum()))
    }
}
