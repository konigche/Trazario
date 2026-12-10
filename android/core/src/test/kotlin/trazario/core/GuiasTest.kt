package trazario.core

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 2.9: Orto al arrastrar un vértice y eje guía al trazar. */
class GuiasTest {
    private fun plano(): Plano { val A = Plano(rnd = mulberry32(1)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = .15; return A }
    private fun trazo(A: Plano, pts: List<Pt>) {
        val s = pts.map { A.toS(it) }
        A.down(1, s[0].x, s[0].y, "pen", 0, .5)
        for (i in 1 until s.size) { val a = s[i - 1]; val b = s[i]; for (k in 1..25) { val t = k / 25.0; A.move(1, a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, .5) } }
        A.up(1)
    }
    private fun r(v: Double) = Math.round(v * 1000) / 1000.0 + 0.0

    @Test fun arrastreSePegaA90() {
        val A = plano()
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(4.0, 0.0), Pt(4.0, 3.0), Pt(0.0, 3.0)), MutableList(4) { 0.0 }, true)); A.computeAtt(); A.fit()
        val s = A.shapes[0]; val casi = Pt(4.0 + 6 / A.view.z, 3.0 + 4 / A.view.z) // a 6 y 4 px de la esquina
        val X = A.ortoVertice(s, 2, casi)
        assertEquals(4.0, r(X.x)); assertEquals(3.0, r(X.y)); assertEquals(2, A.guias.size)
        // lejos de cualquier escuadra no se pega
        val lejos = Pt(4.6, 3.7); assertEquals(lejos, A.ortoVertice(s, 2, lejos)); assertTrue(A.guias.isEmpty())
        // con Orto apagado nunca
        A.prefs.orto = false; assertEquals(casi, A.ortoVertice(s, 2, casi))
    }

    @Test fun arrastreEnCuartoGirado() {
        val A = plano(); val c = Math.cos(.5); val sn = Math.sin(.5)
        fun g(x: Double, y: Double) = Pt(x * c - y * sn, x * sn + y * c)
        A.soltar(Reconocido(mutableListOf(g(0.0, 0.0), g(4.0, 0.0), g(4.0, 3.0), g(0.0, 3.0)), MutableList(4) { 0.0 }, true)); A.computeAtt(); A.fit()
        val s = A.shapes[0]; val e = g(4.0, 3.0); val casi = Pt(e.x + 5 / A.view.z, e.y - 3 / A.view.z)
        val X = A.ortoVertice(s, 2, casi)
        assertTrue(D(X, e) < 1e-6, "quedó en $X y no en $e")
    }

    @Test fun trazoSePegaALaGuia() {
        val A = plano(); A.ejeGuia = true
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(4.0, 0.0)), mutableListOf(0.0), false)); A.computeAtt(); A.fit()
        val guias = ArrayList<Pair<Double?, Double?>>(); A.alGuia = { x, y -> guias.add(x to y) }
        // una línea vertical lejos, cuya punta de abajo queda 5 px a la derecha de la x del vértice (4, 0)
        val dx = 5 / A.view.z
        trazo(A, listOf(Pt(4.0 + dx, 2.0), Pt(4.0 + dx, 5.0)))
        val n = A.shapes.last()
        assertTrue(guias.any { it.first != null }, "no salió la guía vertical: $guias")
        assertEquals(null to null, guias.last())
        assertTrue(n.pts.all { r(it.x) == 4.0 }, "no se pegó: ${n.pts}")
    }

    /** M20: en tinta electrónica no sale ninguna guía al trazar, pero al soltar el trazo igual se pega. */
    @Test fun sinGuiaEnVivoIgualSePega() {
        val A = plano(); A.ejeGuia = true; A.guiaEnVivo = false
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(4.0, 0.0)), mutableListOf(0.0), false)); A.computeAtt(); A.fit()
        var llamadas = 0; A.alGuia = { _, _ -> llamadas++ }; var pego = 0; A.alPegarGuia = { pego++ }
        val dx = 5 / A.view.z
        trazo(A, listOf(Pt(4.0 + dx, 2.0), Pt(4.0 + dx, 5.0)))
        assertEquals(0, llamadas, "no debe pedir pintar guías mientras se traza")
        assertEquals(1, pego)
        assertTrue(A.shapes.last().pts.all { r(it.x) == 4.0 }, "no se pegó: ${A.shapes.last().pts}")
    }

    /** M21: con cada guía, el núcleo dice de qué vértice sale (para marcarlo con un cuadro chico). */
    @Test fun guiaDiceSuVertice() {
        val A = plano(); A.ejeGuia = true
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(4.0, 0.0)), mutableListOf(0.0), false)); A.computeAtt(); A.fit()
        val refs = ArrayList<Pt>(); A.alGuia = { x, _ -> if (x != null) A.guiaRefV?.let { refs.add(it) } }
        val dx = 5 / A.view.z
        // en diagonal: la x del arranque no coincide; al final la punta queda a 5 px de la x del vértice (4, 0)
        trazo(A, listOf(Pt(7.0, 2.0), Pt(4.0 + dx, 5.0)))
        val v = A.toS(Pt(4.0, 0.0))
        assertTrue(refs.isNotEmpty() && refs.any { Math.abs(it.x - v.x) < 1e-6 && Math.abs(it.y - v.y) < 1e-6 }, "vértice de la guía: $refs, esperaba $v")
    }
}
