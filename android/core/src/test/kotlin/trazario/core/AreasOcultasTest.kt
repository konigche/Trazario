package trazario.core

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/** 2.6: las áreas se ocultan como las cotas; ocultas, solo se ve la del trazo elegido. El nombre siempre se ve. */
class AreasOcultasTest {
    private fun textos(A: Plano): List<String> { val g = Grabador(); A.pintar(g); return g.ops.filter { it[0] == "fillText" }.map { it[1] as String } }

    @Test fun seOcultanYVuelven() {
        val A = Plano(rnd = mulberry32(1)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = .15
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(5.0, 0.0), Pt(5.0, 4.0), Pt(0.0, 4.0)), MutableList(4) { 0.0 }, true)); A.computeAtt()
        A.soltar(Reconocido(mutableListOf(Pt(8.0, 0.0), Pt(11.0, 0.0), Pt(11.0, 3.0), Pt(8.0, 3.0)), MutableList(4) { 0.0 }, true)); A.computeAtt()
        A.shapes[0].nombre = "Sala"; A.fit()
        assertEquals(2, textos(A).count { it.endsWith("m²") })
        A.alternarAreas()
        val t = textos(A)
        assertEquals(0, t.count { it.endsWith("m²") }, "ocultas: $t")
        assertEquals(1, t.count { it == "Sala" }, "el nombre se queda")
        A.selId = A.shapes[1].id
        assertEquals(1, textos(A).count { it.endsWith("m²") }, "solo la del elegido")
        A.alternarAreas(); A.selId = null
        assertEquals(2, textos(A).count { it.endsWith("m²") })
        // se guarda en las preferencias
        assertEquals(false, Formato.leerPrefs(Formato.prefsJson(Prefs(areas = false))).areas)
    }
}
