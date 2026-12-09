package trazario.core

import kotlinx.serialization.json.jsonArray
import org.junit.jupiter.api.Test
import trazario.core.Vectores.forma

/** Mide cuánto tarda pintar el plano completo (lo que pasa al soltar el lápiz). Solo informa. */
class RendimientoTest {
    @Test fun pintar() {
        val planos = ArrayList<Pair<String, Plano>>()
        val A = Plano(rnd = mulberry32(1)); A.arrancar(1100.0, 820.0); planos.add("ejemplo" to A)
        val casos = Vectores.casos("dxf")
        val grande = casos.maxByOrNull { it["shapes"]!!.jsonArray.size }!!
        val B = Plano(rnd = mulberry32(1)); B.arrancar(1100.0, 820.0); B.shapes = grande["shapes"]!!.jsonArray.map(::forma).toMutableList(); B.computeAtt(); B.fit()
        planos.add("caso grande (${B.shapes.size} trazos)" to B)
        for ((n, P) in planos) {
            val l = LienzoJava2D(1100, 820, 1.0)
            repeat(20) { P.pintar(l) }
            val t0 = System.nanoTime(); val veces = 50
            repeat(veces) { P.pintar(l) }
            val ms = (System.nanoTime() - t0) / 1e6 / veces
            val g = Grabador(); P.pintar(g)
            val ops = g.ops.groupingBy { it[0] as String }.eachCount().entries.sortedByDescending { it.value }.take(8)
            val t1 = System.nanoTime(); repeat(veces) { P.pintar(Grabador(false)) }
            val soloNucleo = (System.nanoTime() - t1) / 1e6 / veces
            // en frío: la geometría cambia antes de cada pintado (como al soltar el lápiz o arrastrar un vértice)
            val sh = P.shapes.first(); val p0 = sh.pts[0]
            val t2 = System.nanoTime(); repeat(veces) { k -> sh.pts[0] = Pt(p0.x + k * 1e-4, p0.y); P.pintar(Grabador(false)) }; sh.pts[0] = p0
            val frio = (System.nanoTime() - t2) / 1e6 / veces
            println("RENDIMIENTO $n: en frío ${"%.2f".format(frio)} ms")
            println("RENDIMIENTO $n: ${"%.2f".format(ms)} ms por pintar (núcleo solo ${"%.2f".format(soloNucleo)} ms); ${g.ops.size} operaciones: $ops")
        }
    }
}
