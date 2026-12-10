package trazario.core

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 2.16: siguiente lado, cuarto por medidas, elegir al mantener, dos dedos, cuantificación. */
class Version216Test {
    private fun plano(): Plano { val A = Plano(rnd = mulberry32(8)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = .15; return A }
    private fun escribir(A: Plano, t: String, fin: String = "ok") { for (ch in t) A.key(ch.toString()); A.key(fin) }

    @Test fun cuartoPorMedidasYSiguienteLado() {
        val A = plano(); A.fit()
        A.prepararColocar("medida:cuarto"); val q = A.toS(Pt(0.0, 0.0)); A.down(1, q.x, q.y, "touch"); A.up(1)
        assertEquals(1, A.shapes.size); assertTrue(A.padVisible); assertTrue(A.teclado()!!.siguiente)
        escribir(A, "4.2", "next")
        assertTrue(A.padVisible, "sigue abierto en el lado siguiente")
        assertEquals(1, A.ed!!.i)
        escribir(A, "3.15")
        val s = A.shapes.single()
        assertEquals(4.2, D(s.pts[0], s.pts[1]), 1e-6); assertEquals(3.15, D(s.pts[1], s.pts[2]), 1e-6)
    }

    @Test fun mantenerEligeLoDeAbajo() {
        val A = plano()
        val s = A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(4.0, 0.0), Pt(4.0, 3.0), Pt(0.0, 3.0)), MutableList(4) { 0.0 }, true))
        s.vanos.add(Vano(0, 2.0, .9, "puerta")); A.changed(); A.fit(); A.render()
        val p = A.toS(Pt(2.0, 0.0)); assertTrue(A.elegirEn(p.x, p.y)); assertEquals("vano", A.estadoUi().modoSel)
        val e = A.toS(Pt(4.0, 3.0)); assertTrue(A.elegirEn(e.x, e.y)); assertEquals("punto", A.estadoUi().modoSel)
    }

    @Test fun dosDedosDeshacenTresRehacen() {
        val A = plano(); var t = 0L; A.reloj = { t }
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(4.0, 0.0)), mutableListOf(0.0), false)); A.commit(); A.shapes.clear(); A.changed()
        assertTrue(A.undoS.isNotEmpty()); A.fit()
        A.down(1, 300.0, 300.0, "touch"); A.down(2, 360.0, 300.0, "touch"); t += 100_000_000L; A.up(1); A.up(2)
        assertEquals(1, A.shapes.size, "dos dedos deshacen")
        A.down(1, 300.0, 300.0, "touch"); A.down(2, 360.0, 300.0, "touch"); A.down(3, 420.0, 300.0, "touch"); t += 100_000_000L; A.up(3); A.up(2); A.up(1)
        assertEquals(0, A.shapes.size, "tres rehacen")
        // un pellizco (zoom) no deshace
        A.down(1, 300.0, 300.0, "touch"); A.down(2, 360.0, 300.0, "touch"); A.move(2, 520.0, 300.0); t += 100_000_000L; A.up(1); A.up(2)
        assertEquals(0, A.shapes.size)
        A.prefs.gestos = false
        A.down(1, 300.0, 300.0, "touch"); A.down(2, 360.0, 300.0, "touch"); A.up(1); A.up(2)
        assertEquals(0, A.shapes.size)
    }

    @Test fun cuantificacionDescuentaVanos() {
        val A = plano()
        val s = A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(4.0, 0.0), Pt(4.0, 3.0), Pt(0.0, 3.0)), MutableList(4) { 0.0 }, true))
        s.vanos.add(Vano(0, 2.0, 1.0, "puerta", dintel = 2.0)); s.vanos.add(Vano(2, 2.0, 1.5, "ventana", alfeizar = .9, dintel = 2.1)); A.changed()
        val m = Cuantificacion.muros(A).single()
        assertEquals(.15, m.grosor, 1e-9); assertEquals(14.0, m.largo, 1e-6); assertEquals(14.0 * 2.5, m.bruto, 1e-6)
        assertEquals(2.0 + 1.5 * 1.2, m.vanos, 1e-6)
        val csv = Cuantificacion.csv(A, "Casa", "Planta baja")
        assertTrue(csv.contains("Muro neto") && csv.contains("15,14.00,35.00,3.80,31.20"), csv)
        assertEquals(1, Cuantificacion.locales(A).size)
    }

    @Test fun prefsGestosConDefecto() {
        assertTrue(Formato.leerPrefs("{}").gestos)
        val p = Prefs(); p.gestos = false; assertEquals(false, Formato.leerPrefs(Formato.prefsJson(p)).gestos)
    }
}
