package trazario.core
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
/** 2.4: el lápiz sobre un vértice del trazo elegido dibuja; solo lo agarra quieto ½ s («Manteniendo») o con «Siempre». */
class VerticesLapizTest {
    private var t = 0L
    private fun plano(modo: String): Plano {
        val A = Plano(rnd = mulberry32(1)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.lapizVertices = modo; A.reloj = { t }
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(4.0, 0.0), Pt(4.0, 3.0), Pt(0.0, 3.0)), MutableList(4) { 0.0 }, true)); A.computeAtt(); A.fit()
        val q = A.toS(Pt(2.0, 1.5)); A.down(1, A.toS(Pt(4.0, 1.5)).x, A.toS(Pt(4.0, 1.5)).y, "pen"); A.up(1) // elegir el trazo tocando su lado
        return A
    }
    private fun arrastrar(A: Plano, tipo: String, quieto: Long) {
        val a = A.toS(Pt(4.0, 3.0)); val b = A.toS(Pt(5.0, 4.0))
        A.down(1, a.x, a.y, tipo); t += quieto; A.move(1, a.x + 1, a.y)
        for (k in 1..20) A.move(1, a.x + (b.x - a.x) * k / 20, a.y + (b.y - a.y) * k / 20); A.up(1)
    }
    @Test fun mantenerDibujaSiNoSeQueda() {
        val A = plano("mantener"); assertTrue(A.sel() != null, "trazo elegido")
        arrastrar(A, "pen", 0)
        assertEquals(Pt(4.0, 3.0), A.shapes[0].pts[2], "el vértice no se movió")
    }
    @Test fun mantenerAgarraQuieto() {
        val A = plano("mantener"); arrastrar(A, "pen", 500_000_000L)
        assertTrue(D(A.shapes[0].pts[2], Pt(5.0, 4.0)) < .05, "el vértice se movió: ${A.shapes[0].pts[2]}")
    }
    @Test fun nuncaNoAgarra() {
        val A = plano("nunca"); arrastrar(A, "pen", 900_000_000L)
        assertEquals(Pt(4.0, 3.0), A.shapes[0].pts[2])
    }
    @Test fun siempreComoAntes() {
        val A = plano("siempre"); arrastrar(A, "pen", 0)
        assertTrue(D(A.shapes[0].pts[2], Pt(5.0, 4.0)) < .05)
    }
    @Test fun dedoAgarraAunqueNoDibuje() {
        val A = plano("nunca"); A.prefs.finger = false; arrastrar(A, "touch", 0)
        assertTrue(D(A.shapes[0].pts[2], Pt(5.0, 4.0)) < .05, "con el dedo sí: ${A.shapes[0].pts[2]}")
    }
}
