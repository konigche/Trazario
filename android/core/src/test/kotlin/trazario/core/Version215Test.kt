package trazario.core

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 2.15: cotas parciales de vanos, vanos desde la biblioteca, soldar y separar vértices, trazo a mano alzada. */
class Version215Test {
    private fun plano(): Plano { val A = Plano(rnd = mulberry32(5)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = .15; return A }
    private fun cuarto(A: Plano, x: Double = 0.0, y: Double = 0.0, w: Double = 4.0, h: Double = 3.0) =
        A.soltar(Reconocido(mutableListOf(Pt(x, y), Pt(x + w, y), Pt(x + w, y + h), Pt(x, y + h)), MutableList(4) { 0.0 }, true))
    private fun escribir(A: Plano, t: String) { for (ch in t) A.key(ch.toString()); A.key("ok") }
    private fun dedo(A: Plano, p: Pt) { A.down(1, p.x, p.y, "touch"); A.up(1) }

    @Test fun tramoDeEsquinaAlVanoSeEdita() {
        val A = plano(); val s = cuarto(A); s.vanos.add(Vano(0, 1.0, .9, "puerta")); A.changed(); A.fit(); A.render()
        val t = A.tramos.first { it.campo == "pos" && it.anc == "a" }
        A.abrirTramo(t); escribir(A, "1.2")
        val f = A.shapes.first { it.id == s.id }; val g = vanoGeo(f, f.vanos[0])!!
        assertEquals(1.2, g.d0, 1e-6); assertEquals(.9, f.vanos[0].ancho, 1e-9)
    }

    @Test fun tramoEntreVanosYAnchoSeEditan() {
        val A = plano(); val s = cuarto(A, w = 6.0)
        s.vanos.add(Vano(0, 1.0, .9, "puerta")); s.vanos.add(Vano(0, 3.5, 1.2, "ventana")); A.changed(); A.fit(); A.render()
        // tocar la cota entre los dos vanos (como el dedo)
        val sep = A.tramos.first { it.campo == "sep" }
        A.down(1, sep.cx, sep.cy, "touch"); A.up(1); escribir(A, ".5")
        var f = A.shapes.first { it.id == s.id }
        val g0 = vanoGeo(f, f.vanos[0])!!; val g1 = vanoGeo(f, f.vanos[1])!!
        assertEquals(.5, g1.d0 - g0.d1, 1e-6)
        A.render(); A.abrirTramo(A.tramos.first { it.campo == "anc" && it.vano == 0 }); escribir(A, "1")
        f = A.shapes.first { it.id == s.id }; assertEquals(1.0, f.vanos[0].ancho, 1e-9)
    }

    @Test fun huecoDesdeLaBiblioteca() {
        val A = plano(); val s = cuarto(A); A.fit(); A.render()
        A.prepararColocar("vano:vano")
        dedo(A, A.toS(Pt(2.0, 3.0)))
        assertEquals(1, s.vanos.size); assertEquals("vano", s.vanos[0].tipo); assertEquals(2, s.vanos[0].lado)
        assertEquals(null, A.colocando)
    }

    @Test fun puntaArrastradaSeSuelda() {
        val A = plano()
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(3.0, 0.0)), mutableListOf(0.0), false))
        A.soltar(Reconocido(mutableListOf(Pt(3.2, .15), Pt(3.2, 3.0)), mutableListOf(0.0), false)); A.changed(); A.fit(); A.render()
        val b = A.shapes.first { it.pts[0].x > 3.1 }
        dedo(A, A.toS(Pt(3.2, 1.5)))                            // elegir el segundo trazo
        val p0 = A.toS(b.pts[0]); val dest = A.toS(Pt(3.0, 0.0))
        A.down(1, p0.x, p0.y, "touch"); A.move(1, p0.x + 3, p0.y - 3); A.move(1, dest.x + 4, dest.y + 3)
        assertTrue(A.imanVertice != null, "debe avisar que se va a soldar")
        A.up(1)
        assertTrue(A.shapes.any { s -> s.pts.any { D(it, Pt(3.0, 0.0)) < 1e-9 } && s.pts.any { D(it, Pt(3.2, 3.0)) < 1e-9 } }, "${A.shapes.map { it.pts }}")
    }

    @Test fun esquinaDeCuartoSePegaAOtro() {
        val A = plano(); cuarto(A); val b = cuarto(A, 4.25, .1, 3.0, 3.0); A.changed(); A.fit(); A.render()
        dedo(A, A.toS(Pt(7.25, 1.5)))
        val p0 = A.toS(b.pts[0]); val dest = A.toS(Pt(4.0, 0.0))
        A.down(1, p0.x, p0.y, "touch"); A.move(1, p0.x - 3, p0.y); A.move(1, dest.x + 5, dest.y + 4); A.up(1)
        assertEquals(Pt(4.0, 0.0), A.shapes.first { it.id == b.id }.pts[0])
    }

    @Test fun separarParteElTrazoYNoSeVuelveAPegar() {
        val A = plano()
        val s = A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(3.0, 0.0), Pt(3.0, 3.0)), mutableListOf(0.0, 0.0), false)); A.changed(); A.fit(); A.render()
        dedo(A, A.toS(Pt(1.5, 0.0))); dedo(A, A.toS(Pt(3.0, 0.0)))
        assertTrue(A.estadoUi().puedeSeparar)
        A.separarPunto()
        assertEquals(2, A.shapes.size)
        assertTrue(A.shapes.all { it.att.isEmpty() }, "las puntas separadas no se unen solas: ${A.shapes.map { it.att }}")
        // mover una no arrastra a la otra
        val b = A.shapes.first { it.id != s.id }
        dedo(A, A.toS(Pt(3.0, 2.0))); val p = A.toS(b.pts[0]); val q = A.toS(Pt(3.0, .8))
        A.down(1, p.x, p.y, "touch"); A.move(1, p.x, p.y + 10); A.move(1, q.x, q.y); A.up(1)
        assertEquals(Pt(3.0, 0.0), A.shapes.first { it.id == s.id }.pts.last())
    }

    @Test fun separarAbreElCuarto() {
        val A = plano(); val s = cuarto(A); A.changed(); A.fit(); A.render()
        dedo(A, A.toS(Pt(2.0, 0.0))); dedo(A, A.toS(Pt(4.0, 3.0)))
        A.separarPunto()
        assertFalse(s.closed); assertEquals(5, s.pts.size); assertEquals(Pt(4.0, 3.0), s.pts[0]); assertEquals(s.pts[0], s.pts[4])
    }

    @Test fun manoAlzadaSeVeContinuaYSeCorrige() {
        val v = Vista(0.0, 0.0, 100.0)
        val m = (0..80).map { i -> Muestra(50 + i * 5.0, 200 + 30 * Math.sin(i / 12.0), .5) }
        val p = Prefs(); p.k = 0.0
        val r = recognize(m, v, p, mejorado = true)!!
        assertTrue(r.libre)
        val A = plano(); A.prefs.k = 0.0; val s = A.soltar(r); A.changed()
        assertTrue(s.libre)
        val leido = Formato.leerForma(Formato.forma(s))!!; assertTrue(leido.libre)
        assertFalse(Formato.leerForma(Formato.forma(Forma(9, false, mutableListOf(Pt(0.0, 0.0), Pt(1.0, 0.0)), mutableListOf(0.0), mutableListOf(0.0), mutableListOf(false), 1.0)))!!.libre)
        A.fit(); A.render(); dedo(A, A.toS(s.pts[s.pts.size / 2]))
        assertTrue(A.estadoUi().esLibre)
        val n = s.pts.size; A.corregirLibre()
        val c = A.shapes.single(); assertFalse(c.libre); assertTrue(c.pts.size < n)
    }
}
