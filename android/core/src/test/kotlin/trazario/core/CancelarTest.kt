package trazario.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Mejora 3 (tinta electrónica): un gesto cancelado por Android (palma, FLAG_CANCELED) no confirma nada. */
class CancelarTest {
    private fun plano(): Plano {
        val A = Plano(rnd = mulberry32(1)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = .15
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(0.0, 3.0), Pt(4.0, 3.0), Pt(4.0, 0.0)), MutableList(3) { 0.0 }, false))
        A.computeAtt(); A.fit(); return A
    }
    private fun trazo(A: Plano, a: Pt, b: Pt) {
        val s = A.toS(a); val e = A.toS(b)
        A.down(1, s.x, s.y, "pen", 0, .5)
        for (k in 1..30) { val t = k / 30.0; A.move(1, s.x + (e.x - s.x) * t, s.y + (e.y - s.y) * t, .5) }
    }

    @Test fun trazoCanceladoNoSeConfirma() {
        val A = plano(); val n = A.shapes.size; val u = A.undoS.size
        var cancelada = 0; A.alCancelarTinta = { cancelada++ }
        trazo(A, Pt(-2.0, -2.0), Pt(6.0, -2.0))
        A.cancelar(1)
        assertEquals(n, A.shapes.size); assertEquals(u, A.undoS.size); assertEquals(1, cancelada); assertNull(A.mode)
        // el mismo trazo con up() sí se confirma (control)
        trazo(A, Pt(-2.0, -2.0), Pt(6.0, -2.0)); A.up(1)
        assertTrue(A.shapes.size > n)
    }

    @Test fun toqueDeDedoCanceladoNoElige() {
        val A = plano(); val p = A.toS(Pt(2.0, 3.0))
        A.down(5, p.x, p.y, "touch"); A.cancelar(5)
        assertNull(A.selId); assertNull(A.mode)
        A.down(5, p.x, p.y, "touch"); A.up(5)
        assertEquals(A.shapes[0].id, A.selId)
    }

    @Test fun puntoSinMoverCanceladoNoCambiaSeleccion() {
        val A = plano(); val p = A.toS(Pt(2.0, 3.0))
        A.down(1, p.x, p.y, "pen"); A.up(1); val id = A.selId
        val v = A.toS(Pt(4.0, 3.0))
        A.down(1, v.x, v.y, "pen"); A.cancelar(1)
        assertEquals(id, A.selId); assertNull(A.selPunto); assertNull(A.mode)
    }
}
