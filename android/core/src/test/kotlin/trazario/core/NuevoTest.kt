package trazario.core

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import kotlin.math.abs

/** Lógica nueva (plan §6 y bugs #1–#30): invariantes y casos concretos. */
class NuevoTest {
    private fun cuarto(fixed: Boolean, th: Double = .15, ref: String = "c") = Forma(1, true,
        mutableListOf(Pt(0.0, 0.0), Pt(6.0, 0.0), Pt(6.0, 4.2), Pt(0.0, 4.2)), mutableListOf(0.0, 0.0, 0.0, 0.0),
        MutableList(4) { th }, MutableList(4) { fixed }, 7.0, mutableListOf(), MutableList(4) { ref })

    private fun cerca(a: Double, b: Double, tol: Double = 1e-7) = abs(a - b) < tol
    private fun assertPt(e: Pt, r: Pt, tol: Double = 1e-7) = assertTrue(cerca(e.x, r.x, tol) && cerca(e.y, r.y, tol), "esperado $e, real $r")

    private fun plano(vararg s: Forma): Plano { val A = Plano(rnd = mulberry32(3)); A.shapes = s.toMutableList(); A.nextId = s.maxOf { it.id } + 1; A.W = 1100.0; A.H = 820.0; A.view = Vista(126.9, 139.0, 130.95); A.computeAtt(); return A }

    // ---------- §6.1 la medida manda ----------
    @Test fun verticeSoloMueveElVerticeAfectado() {
        val s = cuarto(fixed = false)
        assertTrue(Solver.medida(s, 0, Cambio(L = 5.0), anclaB = false, escuadra = false).ok)
        assertPt(Pt(0.0, 0.0), s.pts[0]); assertPt(Pt(5.0, 0.0), s.pts[1]); assertPt(Pt(6.0, 4.2), s.pts[2]); assertPt(Pt(0.0, 4.2), s.pts[3])
    }

    @Test fun verticeTrasladaLosConfirmadosHastaElPrimerLadoLibre() {
        val s = cuarto(fixed = false); s.fixed[1] = true // el lado derecho está confirmado
        assertTrue(Solver.medida(s, 0, Cambio(L = 5.0), false, false).ok)
        assertPt(Pt(5.0, 0.0), s.pts[1]); assertPt(Pt(5.0, 4.2), s.pts[2]); assertPt(Pt(0.0, 4.2), s.pts[3])
        assertEquals(4.2, segLen(s, 1), 1e-9) // la medida confirmada no cambió
    }

    @Test fun todoConfirmadoBuscaLaFormaMasParecida() {
        // Bug #29: el lado paralelo confirmado ya no cambia. Rectángulo 6 × 4.20, arriba a 7.50 → trapecio.
        val s = cuarto(fixed = true)
        val r = Solver.medida(s, 2, Cambio(L = 7.5), anclaB = false, escuadra = false)
        assertTrue(r.ok, r.aviso)
        assertEquals(7.5, segLen(s, 2), 1e-7); assertEquals(6.0, segLen(s, 0), 1e-7)
        assertEquals(4.2, segLen(s, 1), 1e-7); assertEquals(4.2, segLen(s, 3), 1e-7)
        assertPt(Pt(6.0, 4.2), s.pts[2]) // el vértice fijo no se movió
    }

    @Test fun escuadraConservaAngulosYSoloAjustaLadosLibres() {
        val s = cuarto(fixed = false)
        assertTrue(Solver.medida(s, 0, Cambio(L = 5.0), false, escuadra = true).ok)
        assertPt(Pt(5.0, 0.0), s.pts[1]); assertPt(Pt(5.0, 4.2), s.pts[2]); assertPt(Pt(0.0, 4.2), s.pts[3])
    }

    @Test fun escuadraSinLadosLibresAvisaYNoCambia() {
        val s = cuarto(fixed = true); val antes = s.pts.toList()
        val r = Solver.medida(s, 0, Cambio(L = 5.0), false, escuadra = true)
        assertFalse(r.ok); assertEquals(Solver.NO_CIERRA, r.aviso); assertEquals(antes, s.pts)
    }

    @Test fun anclaFinalDejaFijoElFinal() {
        val s = cuarto(fixed = false)
        assertTrue(Solver.medida(s, 0, Cambio(L = 5.0), anclaB = true, escuadra = false).ok)
        assertPt(Pt(1.0, 0.0), s.pts[0]); assertPt(Pt(6.0, 0.0), s.pts[1]); assertPt(Pt(0.0, 4.2), s.pts[3])
    }

    @Test fun anguloEnVerticeRotaSoloElLado() {
        val s = cuarto(fixed = false)
        assertTrue(Solver.medida(s, 0, Cambio(u = Pt(Math.cos(Math.toRadians(-10.0)), -Math.sin(Math.toRadians(-10.0)))), false, false).ok)
        assertPt(Pt(0.0, 0.0), s.pts[0]); assertEquals(6.0, segLen(s, 0), 1e-9); assertPt(Pt(6.0, 4.2), s.pts[2])
    }

    @Test fun anclaInteligenteNoDespegaElMuroEnT() {
        // Bug #28: la línea 3 está pegada al muro de abajo; aunque se pida fijar el final, el inicio pegado manda.
        val A = Plano(rnd = mulberry32(3)); A.arrancar(1100.0, 820.0)
        A.prefs.anc = "b"; A.openPad(3, 0)
        assertEquals("a", A.ed!!.anc); assertEquals("a", A.teclado()!!.anclaForzada)
        A.elegirAncla("b"); assertEquals("a", A.ed!!.anc)
        A.key("2"); A.key("ok")
        val s = A.byId(3)!!
        assertPt(Pt(1.2, 4.2), s.pts[0]); assertEquals(2.0, segLen(s, 0), 1e-9)
        assertTrue(s.att.any { it.end == 0 && it.host == 1 }, "sigue pegado")
    }

    @Test fun abrirElTecladoNoBorraRehacer() {
        // Bug #21
        val A = Plano(rnd = mulberry32(3)); A.arrancar(1100.0, 820.0)
        A.hojaNueva(); A.deshacer(); assertEquals(1, A.redoS.size)
        A.openPad(1, 0); A.closePad(true)
        assertEquals(1, A.redoS.size); assertEquals(0, A.undoS.size)
    }

    @Test fun medidaAbsurdaNoCongela() {
        val A = Plano(rnd = mulberry32(3)); A.arrancar(1100.0, 820.0)
        A.openPad(1, 0); for (k in "823225") A.key(k.toString())
        assertNotNull(A.teclado()!!.aviso); assertEquals(6.0, segLen(A.byId(1)!!, 0), 1e-9)
    }

    // ---------- §6.2 borrar por partes ----------
    @Test fun borrarUnLadoDeUnCerradoLoDejaAbiertoYEnlazado() {
        val s = cuarto(fixed = true)
        val r = recortar(s, 1, Pt(6.0, 2.0), listOf(s)) { 99 }
        assertEquals(1, r.size); val o = r[0]
        assertFalse(o.closed); assertEquals(listOf(Pt(6.0, 4.2), Pt(0.0, 4.2), Pt(0.0, 0.0), Pt(6.0, 0.0)), o.pts)
        assertEquals(listOf(true, true, true), o.fixed)
    }

    @Test fun borrarEntreCruces() {
        val A = Plano(rnd = mulberry32(3)); A.arrancar(1100.0, 820.0)
        val s = A.byId(1)!!
        val r = recortar(s, 0, Pt(5.0, 0.0), A.shapes) { 99 }
        assertEquals(1, r.size); val o = r[0]
        assertPt(Pt(6.0, 0.0), o.pts.first()); assertPt(Pt(3.6, 0.0), o.pts.last())
        assertFalse(o.fixed.last()) // el pedazo que quedó del lado cortado es "~"
        assertEquals(-.22, o.bulge[0], 1e-12) // el arco intacto
    }

    @Test fun borrarEnMedioDeUnAbiertoDejaDos() {
        val s = Forma(5, false, mutableListOf(Pt(0.0, 0.0), Pt(4.0, 0.0), Pt(4.0, 3.0)), mutableListOf(0.0, 0.0), mutableListOf(.1, .1), mutableListOf(true, true), 1.0)
        val cruz = Forma(6, false, mutableListOf(Pt(2.0, -1.0), Pt(2.0, 1.0)), mutableListOf(0.0), mutableListOf(0.0), mutableListOf(false), 2.0)
        val r = recortar(s, 0, Pt(3.0, 0.0), listOf(s, cruz)) { 7 }
        assertEquals(2, r.size)
        assertEquals(listOf(Pt(0.0, 0.0), Pt(2.0, 0.0)), r[0].pts.map { Pt(Math.round(it.x * 1e9) / 1e9, Math.round(it.y * 1e9) / 1e9) })
        assertEquals(listOf(Pt(4.0, 0.0), Pt(4.0, 3.0)), r[1].pts); assertEquals(7, r[1].id)
    }

    @Test fun borradorEnElPlano() {
        val A = plano(cuarto(fixed = true)); A.render()
        A.elegirHerramienta("erase")
        val p = A.toS(Pt(3.0, 4.2)); A.down(1, p.x, p.y, "pen"); A.up(1)
        assertEquals(1, A.shapes.size); assertFalse(A.shapes[0].closed); assertEquals(4, A.shapes[0].pts.size)
        A.deshacer(); assertTrue(A.shapes[0].closed)
    }

    // ---------- §6.3 línea de referencia ----------
    @Test fun muroInteriorCreceHaciaAfuera() {
        val s = cuarto(fixed = true, th = .15, ref = "i")
        val L = cara(s, 1, true); val R = cara(s, -1, true)
        val ys = (L.pts + R.pts).map { it.y }.sorted()
        // las caras quedan en la línea (interior) y a 15 cm por fuera
        assertEquals(-.15, ys.first(), 1e-9); assertEquals(4.35, ys.last(), 1e-9)
        assertTrue((L.pts + R.pts).any { cerca(it.y, 0.0) && cerca(it.x, 0.0) })
    }

    @Test fun muroExteriorCreceHaciaAdentro() {
        val s = cuarto(fixed = true, th = .2, ref = "e")
        val all = cara(s, 1, true).pts + cara(s, -1, true).pts
        assertEquals(0.0, all.minOf { it.y }, 1e-9); assertEquals(.2, all.filter { it.y > 0 && it.y < 1 }.minOf { it.y }, 1e-9)
    }

    @Test fun ejeEsLoDeSiempre() {
        val s = cuarto(fixed = true, th = .15, ref = "c")
        val L = cara(s, 1, false); val o = offsetPoly(s, 1)
        assertEquals(o.pts, L.pts)
    }

    // ---------- bugs ----------
    @Test fun bug18CaraDeArcoConElCentroCorrecto() {
        val A = Plano(rnd = mulberry32(3)); A.arrancar(1100.0, 820.0)
        val s = A.byId(1)!!; val k = arcInfo(s.pts[1], s.pts[2], s.bulge[1])
        for (side in listOf(1, -1)) {
            val c = cara(s, side, true); val (a, b, bu) = segAB(c, 1); val k2 = arcInfo(a, b, bu)
            assertTrue(D(k.C, k2.C) < .02, "centro desplazado ${D(k.C, k2.C)}")
        }
    }

    @Test fun bug5ConLosDosExtremosPegadosSigueAAmbos() {
        val h1 = Forma(1, false, mutableListOf(Pt(0.0, 0.0), Pt(0.0, 4.0)), mutableListOf(0.0), mutableListOf(.15), mutableListOf(true), 1.0)
        val h2 = Forma(2, false, mutableListOf(Pt(5.0, 0.0), Pt(5.0, 4.0)), mutableListOf(0.0), mutableListOf(.15), mutableListOf(true), 1.0)
        val w = Forma(3, false, mutableListOf(Pt(0.0, 2.0), Pt(5.0, 2.0)), mutableListOf(0.0), mutableListOf(.1), mutableListOf(false), 1.0)
        val A = plano(h1, h2, w)
        h2.pts = h2.pts.map { tr(it, 1.0, 0.0) }.toMutableList(); A.follow(setOf(2))
        assertPt(Pt(0.0, 2.0), w.pts[0]); assertPt(Pt(6.0, 2.0), w.pts[1])
    }

    @Test fun bug8AlSoldarNoQuedaVerticeEnLaJunta() {
        val A = plano(Forma(1, false, mutableListOf(Pt(0.0, 0.0), Pt(3.0, 0.0)), mutableListOf(0.0), mutableListOf(.15), mutableListOf(false), 1.0))
        val nuevo = Forma(2, false, mutableListOf(Pt(3.0, 0.0), Pt(5.0, 0.0)), mutableListOf(0.0), mutableListOf(.15), mutableListOf(false), 1.0)
        val w = A.weld(nuevo)
        assertEquals(listOf(Pt(0.0, 0.0), Pt(5.0, 0.0)), w.pts)
    }

    @Test fun bug22PrefiereVerticeYLuegoMuroGrueso() {
        val delgado = Forma(1, false, mutableListOf(Pt(0.0, 0.0), Pt(4.0, 0.0)), mutableListOf(0.0), mutableListOf(.1), mutableListOf(false), 1.0)
        val grueso = Forma(2, false, mutableListOf(Pt(0.0, -1.0), Pt(4.0, 1.0)), mutableListOf(0.0), mutableListOf(.3), mutableListOf(false), 1.0)
        val t = Forma(3, false, mutableListOf(Pt(2.0, 0.0), Pt(2.0, 3.0)), mutableListOf(0.0), mutableListOf(.1), mutableListOf(false), 1.0)
        val A = plano(delgado, grueso, t)
        assertEquals(2, t.att.first { it.end == 0 }.host)
    }

    @Test fun bug26ElAreaVaLejosDeLosMuros() {
        val A = Plano(rnd = mulberry32(3)); A.arrancar(1100.0, 820.0)
        val P = dense(A.byId(1)!!, .05); val p = polylabel(P, .005)
        assertTrue(distContorno(p, P) > 2.0, "el área queda a ${distContorno(p, P)} m del muro más cercano")
    }

    @Test fun bug2ArrastrarUnVerticeQuitaLasNegritas() {
        val A = plano(cuarto(fixed = true)); A.render(); A.selId = 1
        val v = A.toS(Pt(6.0, 4.2)); A.down(1, v.x, v.y, "pen"); A.move(1, v.x + 40, v.y + 10); A.up(1)
        val s = A.byId(1)!!
        assertEquals(listOf(true, false, false, true), s.fixed)
    }

    @Test fun bug25CotasVerticalesDeAbajoHaciaArriba() {
        val A = plano(cuarto(fixed = true)); A.render()
        val verticales = A.labels.filter { abs(abs(it.ang) - Math.PI / 2) < 1e-6 }
        assertEquals(2, verticales.size); assertTrue(verticales.all { cerca(it.ang, -Math.PI / 2) }, verticales.toString())
    }
}
