package trazario.core
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
/**
 * Dibujo de Rafael (2026-12-09): un rectángulo cerrado, luego una línea horizontal de izquierda a derecha y luego una
 * vertical de arriba abajo. Los muros se parten en cada unión y cruce, y salen cuatro cuartos con su área.
 */
class CuartosTest {
    private fun trazo(A: Plano, pts: List<Pt>) {
        val s = pts.map { A.toS(it) }
        A.down(1, s[0].x, s[0].y, "pen", 0, .5)
        for (i in 1 until s.size) { val a = s[i - 1]; val b = s[i]; for (k in 1..25) { val t = k / 25.0; A.move(1, a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, .5) } }
        A.up(1)
    }
    private fun plano(th: Double): Plano {
        val A = Plano(rnd = mulberry32(1)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = th
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(4.0, 0.0), Pt(4.0, 3.0), Pt(0.0, 3.0)), MutableList(4) { 0.0 }, true)); A.computeAtt(); A.fit()
        trazo(A, listOf(Pt(.01, 1.5), Pt(2.0, 1.5), Pt(3.99, 1.5)))
        trazo(A, listOf(Pt(2.0, .01), Pt(2.0, 1.5), Pt(2.0, 2.99)))
        return A
    }
    @Test fun rectanguloPartidoEnCuatro() {
        val A = plano(0.0)
        assertEquals(3, A.shapes.size)
        val R = A.shapes.first { it.closed }
        assertEquals(8, R.pts.size, "el rectángulo tiene vértice en cada unión: ${R.pts}")
        for (s in A.shapes.filter { !it.closed }) assertEquals(3, s.pts.size, "cada línea tiene vértice en el cruce: ${s.pts}")
        val L = A.locales()
        assertEquals(4, L.size, "cuatro cuartos")
        for (l in L) assertEquals(3.0, l.area, 1e-3)
    }
    @Test fun conMurosElAreaEsLaLibre() {
        val A = plano(.15)
        val L = A.locales()
        assertEquals(4, L.size, "cuatro cuartos con muro")
        val total = L.sumOf { it.area }
        assertTrue(total < 12.0 - .5 && total > 10.0, "área libre total $total")
    }
    @Test fun editarUnaCotaConservaLosCuartos() {
        val A = plano(0.0)
        val R = A.shapes.first { it.closed }
        A.openPad(R.id, 0); for (k in listOf("1", ".", "8")) A.key(k); A.key("ok"); if (A.ed != null) A.closePad(true)
        assertEquals(4, A.locales().size, "siguen cuatro cuartos tras editar")
        A.deshacer(); assertEquals(4, A.locales().size)
    }
    @Test fun unTrazoCerradoSoloSigueIgual() {
        val A = Plano(rnd = mulberry32(1)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf()
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(4.0, 0.0), Pt(4.0, 3.0), Pt(0.0, 3.0)), MutableList(4) { 0.0 }, true))
        val L = A.locales(); assertEquals(1, L.size); assertEquals(12.0, L[0].area, 1e-6); assertTrue(L[0].forma != null)
    }
    @Test fun nombrarYAlturaDeUnCuarto() {
        val A = plano(.15)
        val q = A.toS(Pt(3.0, 2.2)); A.down(1, q.x, q.y, "pen", 0, .5); A.up(1)
        assertEquals("cuarto", A.estadoUi().modoSel, "un toque adentro elige el cuarto")
        A.nombrarLocal("Baño")
        val L = A.locales().filter { it.nombre == "Baño" }
        assertEquals(1, L.size); assertTrue(inPoly(Pt(3.0, 2.2), L[0].cuarto!!.linea))
        A.medirAltura(); for (k in listOf("2", ".", "4")) A.key(k); A.key("ok"); if (A.ed != null) A.closePad(true)
        assertEquals(2.4, A.locales().first { it.nombre == "Baño" }.altura, 1e-9)
        val dxf = buildDXFNuevo(A); assertTrue(dxf.contains("Baño") && dxf.contains("h = 2.40 m"), "el DXF lleva el nombre y la altura del cuarto")
    }
}
