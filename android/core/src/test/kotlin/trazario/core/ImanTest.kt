package trazario.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** 2.11: el Imán (pegar puntas) se puede apagar y se guarda; los ajustes viejos lo leen encendido. */
class ImanTest {
    @Test fun seGuardaYLeeConDefecto() {
        val p = Prefs(iman = false, animaciones = false)
        val q = Formato.leerPrefs(Formato.prefsJson(p))
        assertEquals(false, q.iman); assertEquals(false, q.animaciones)
        val viejo = Formato.leerPrefs("{\"k\":50,\"orto\":true}")
        assertTrue(viejo.iman); assertTrue(viejo.animaciones)
    }

    @Test fun sinImanLaPuntaNoSePega() {
        val A = Plano(rnd = mulberry32(3)); A.arrancar(1000.0, 800.0); A.shapes = mutableListOf()
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(4.0, 0.0)), MutableList(1) { 0.0 }, false))
        val s = Forma(99, false, mutableListOf(Pt(4.05, .03), Pt(4.0, 3.0)), mutableListOf(0.0), mutableListOf(0.0), mutableListOf(false), 1.0)
        A.prefs.iman = false; A.snapEnds(s); assertEquals(4.05, s.pts[0].x, 1e-9)
        A.prefs.iman = true; A.snapEnds(s); assertEquals(4.0, s.pts[0].x, 1e-9); assertEquals(0.0, s.pts[0].y, 1e-9)
    }
}
