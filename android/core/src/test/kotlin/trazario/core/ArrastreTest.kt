package trazario.core

import org.junit.jupiter.api.Test

/** Arrastres de vértices al azar sobre el plano de ejemplo y otros: no debe lanzar excepciones. */
class ArrastreTest {
    @Test fun arrastresAlAzar() {
        val r = java.util.Random(7); val kr = kotlin.random.Random(7); var errores = 0; var n = 0
        val casos = Vectores.casos("dxf").map { c -> c["shapes"]!!.let { kotlinx.serialization.json.Json.encodeToString(kotlinx.serialization.json.JsonElement.serializer(), it) } }
        repeat(400) { it ->
            val A = Plano(rnd = mulberry32(it)); A.arrancar(1100.0, 820.0); A.curTh = listOf(0.0, .1, .15, .2)[it % 4]
            if (it % 3 == 1 && casos.isNotEmpty()) { A.shapes = kotlinx.serialization.json.Json.parseToJsonElement(casos[it % casos.size]).let { e -> (e as kotlinx.serialization.json.JsonArray).map(Vectores::forma).toMutableList() }; A.computeAtt(); A.fit() }
            try {
                repeat(6) {
                    val s = A.shapes.randomOrNull(kr) ?: return@repeat
                    val c = A.toS(s.pts[r.nextInt(s.pts.size)])
                    // elegir el trazo tocando un lado, luego arrastrar un vértice
                    val (a, b) = segAB(s, 0); val m = A.toS(Pt((a.x + b.x) / 2, (a.y + b.y) / 2))
                    A.down(1, m.x, m.y, "pen"); A.up(1)
                    if (A.selId != s.id) { A.down(1, m.x, m.y, "pen"); A.up(1) }
                    A.down(1, c.x, c.y, "pen")
                    var x = c.x; var y = c.y
                    repeat(30) { x += r.nextGaussian() * 15; y += r.nextGaussian() * 15; A.move(1, x, y) }
                    if (r.nextBoolean()) { val o = A.shapes.random(kr); val q = A.toS(o.pts[r.nextInt(o.pts.size)]); A.move(1, q.x + r.nextGaussian(), q.y + r.nextGaussian()) }
                    A.up(1); n++
                    if (r.nextInt(4) == 0) A.deshacer()
                    if (r.nextInt(5) == 0 && A.sel() != null) { A.elegirAlcance("uno"); A.elegirGrosor(.3) }
                }
            } catch (e: Throwable) { errores++; if (errores < 6) { println("ARRASTRE error caso $it: $e"); e.stackTrace.take(8).forEach { f -> println("   $f") } } }
        }
        println("ARRASTRE $n arrastres, $errores errores")
        check(errores == 0)
    }
}
