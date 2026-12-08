package trazario.core

import kotlinx.serialization.json.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import trazario.core.Vectores.b
import trazario.core.Vectores.d
import trazario.core.Vectores.s
import trazario.core.Vectores.vista

/** Reconocimiento con las correcciones #1, #9 y #27. */
class ReconocimientoMejoradoTest {
    private fun r(c: JsonObject, mejorado: Boolean) = recognize(c["trazo"]!!.jsonArray.map { val a = it.jsonArray; Muestra(a[0].d, a[1].d) },
        vista(c["vista"]!!), Prefs(k = c["k"]!!.d, orto = c["orto"]!!.b), mejorado)

    @Test fun cuartoEnDConCorreccionCero() {
        // Bug #1: con k = 0 el cuarto en D salía con 5 vértices; deben ser 4 y una sola curva.
        for (c in Vectores.casos("reconocimiento").filter { it["nombre"]!!.s.startsWith("cuartoD") && it["k"]!!.d == 0.0 }) {
            val v = r(c, true)!!; val o = r(c, false)!!

            assertEquals(4, v.pts.size, "${c["nombre"]!!.s}: ${v.pts.size} vértices, bulge ${v.bulge}")
            assertEquals(1, v.bulge.count { it != 0.0 }, "${c["nombre"]!!.s}: bulge ${v.bulge}")
            assertTrue(v.closed)
        }
    }

    @Test fun resumenDeCambios() {
        var iguales = 0; var distintos = 0; val ej = ArrayList<String>()
        for (c in Vectores.casos("reconocimiento")) {
            val a = r(c, false); val b = r(c, true)
            val fa = a?.let { "${it.pts.size}v ${it.bulge.count { x -> x != 0.0 }}a ${if (it.closed) "C" else "A"}" }
            val fb = b?.let { "${it.pts.size}v ${it.bulge.count { x -> x != 0.0 }}a ${if (it.closed) "C" else "A"}" }
            if (fa == fb) iguales++ else { distintos++; if (ej.size < 40) ej.add("${c["nombre"]!!.s} k=${c["k"]} orto=${c["orto"]}: $fa → $fb") }
        }
        println("reconocimiento mejorado: $iguales con la misma estructura, $distintos distintos\n" + ej.joinToString("\n"))
    }
}
