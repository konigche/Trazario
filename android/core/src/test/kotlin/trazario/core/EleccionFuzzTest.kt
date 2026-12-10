package trazario.core

import org.junit.jupiter.api.Test
import kotlin.test.assertTrue

/** 2.8.1: Rafael tuvo un cierre al elegir una línea. Se toca cada punto y lado de varios planos y se pide el estado. */
class EleccionFuzzTest {
    private fun trazo(A: Plano, pts: List<Pt>) {
        val s = pts.map { A.toS(it) }
        A.down(1, s[0].x, s[0].y, "pen", 0, .5)
        for (i in 1 until s.size) { val a = s[i - 1]; val b = s[i]; for (k in 1..25) { val t = k / 25.0; A.move(1, a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, .5) } }
        A.up(1)
    }
    private fun tocar(A: Plano, w: Pt) { val p = A.toS(w); A.down(1, p.x, p.y, "pen"); A.up(1) }

    private fun escenas(): List<Pair<String, Plano>> {
        val r = ArrayList<Pair<String, Plano>>()
        for (th in listOf(0.0, .15)) {
            fun nuevo(): Plano { val A = Plano(rnd = mulberry32(1)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = th; return A }
            // casa de BancoSoltar
            var A = nuevo()
            A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(12.0, 0.0), Pt(12.0, 9.0), Pt(0.0, 9.0)), MutableList(4) { 0.0 }, true)); A.computeAtt(); A.fit()
            for (l in listOf(listOf(Pt(.01, 4.0), Pt(11.99, 4.0)), listOf(Pt(4.0, .01), Pt(4.0, 8.99)), listOf(Pt(8.0, .01), Pt(8.0, 8.99)),
                    listOf(Pt(8.01, 6.5), Pt(11.99, 6.5)), listOf(Pt(6.0, 4.01), Pt(6.0, 8.99)))) trazo(A, l)
            r.add("casa th=$th" to A)
            // líneas sueltas, con arco, en L, cortas, que se cruzan
            A = nuevo()
            A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(4.0, 0.0)), mutableListOf(0.0), false)); A.computeAtt()
            A.soltar(Reconocido(mutableListOf(Pt(0.0, 2.0), Pt(4.0, 2.0)), mutableListOf(.4), false)); A.computeAtt()
            A.soltar(Reconocido(mutableListOf(Pt(6.0, 0.0), Pt(9.0, 0.0), Pt(9.0, 3.0)), mutableListOf(0.0, 0.0), false)); A.computeAtt()
            A.soltar(Reconocido(mutableListOf(Pt(6.0, 5.0), Pt(6.3, 5.0)), mutableListOf(0.0), false)); A.computeAtt()
            A.soltar(Reconocido(mutableListOf(Pt(10.0, 5.0), Pt(12.0, 5.0), Pt(12.0, 7.0)), mutableListOf(.3, -.2), false)); A.computeAtt()
            A.soltar(Reconocido(mutableListOf(Pt(1.0, 4.0), Pt(1.0, 7.0), Pt(4.0, 7.0), Pt(4.0, 4.0)), MutableList(4) { 0.0 }, true)); A.computeAtt()
            A.soltar(Reconocido(mutableListOf(Pt(1.0, 9.0), Pt(3.0, 9.0), Pt(2.0, 10.0)), MutableList(3) { .2 }, true)); A.computeAtt()
            A.fit(); trazo(A, listOf(Pt(0.0, 3.0), Pt(5.0, 3.0))); trazo(A, listOf(Pt(2.0, -1.0), Pt(2.0, 2.5)))
            r.add("líneas th=$th" to A)
        }
        return r
    }

    @Test fun elegirCadaPuntoYLado() {
        val fallas = ArrayList<String>()
        for ((n, A) in escenas()) {
            for (si in A.shapes.indices) {
                val s = A.shapes.getOrNull(si) ?: continue
                val pts = s.pts.toList(); val m = segN(s)
                val objetivos = pts + (0 until m).map { j -> val (a, b, _) = segAB(s, j); Pt((a.x + b.x) / 2, (a.y + b.y) / 2) }
                for (o in objetivos) for (veces in 1..3) {
                    try { A.selId = null; repeat(veces) { tocar(A, o) }; A.estadoUi()
                        val e = A.estadoUi()
                        if (e.puedeAlargar) { A.commit(); A.alargar(); A.deshacer() }
                    } catch (t: Throwable) { fallas.add("$n forma $si en (${"%.2f".format(o.x)},${"%.2f".format(o.y)}) x$veces: $t\n" + t.stackTrace.take(6).joinToString("\n  ")) }
                }
            }
        }
        assertTrue(fallas.isEmpty(), fallas.take(5).joinToString("\n\n") + "\n(total ${fallas.size})")
    }
}
