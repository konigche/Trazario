package trazario.core

import org.junit.jupiter.api.Test

/** Mide lo que pasa al levantar el lápiz (reconocer, unir, pintar) con un trazo a mano. Solo informa. */
class SoltarTest {
    @Test fun soltar() {
        val r = java.util.Random(3)
        fun trazo(A: Plano, pts: List<Pt>): Double {
            val s = pts.map { A.toS(it) }
            A.down(1, s[0].x, s[0].y, "pen", 0, .5)
            for (i in 1 until s.size) { val a = s[i - 1]; val b = s[i]; for (k in 1..20) { val t = k / 20.0
                A.move(1, a.x + (b.x - a.x) * t + r.nextGaussian(), a.y + (b.y - a.y) * t + r.nextGaussian(), .5) } }
            val t0 = System.nanoTime(); A.up(1); return (System.nanoTime() - t0) / 1e6
        }
        val A = Plano(rnd = mulberry32(1)); A.arrancar(1100.0, 820.0); A.curTh = .15
        repeat(30) { trazo(A, listOf(Pt(-3.0, -2.0), Pt(3.0, -2.0))); A.deshacer() }
        val ms = ArrayList<Double>()
        repeat(40) { ms.add(trazo(A, listOf(Pt(-3.0, -2.0), Pt(3.0, -2.0)))); A.deshacer() }
        val cuarto = ArrayList<Double>()
        repeat(40) { cuarto.add(trazo(A, listOf(Pt(-1.0, -1.0), Pt(1.0, -1.0), Pt(1.0, 1.0), Pt(-1.0, 1.0), Pt(-1.0, -1.0)))); A.deshacer() }
        println("SOLTAR muro: ${"%.2f".format(ms.sorted()[20])} ms; cuarto: ${"%.2f".format(cuarto.sorted()[20])} ms (mediana, JVM)")
        // perfil del cuarto
        val g = Grabador(false); A.lienzo = g
        var corre = true; val cuenta = HashMap<String, Int>()
        val th = Thread { while (corre) { trazo(A, listOf(Pt(-1.0, -1.0), Pt(1.0, -1.0), Pt(1.0, 1.0), Pt(-1.0, 1.0), Pt(-1.0, -1.0))); A.deshacer() } }; th.start()
        Thread.sleep(200)
        repeat(2000) { val vistos = HashSet<String>(); for (f in th.stackTrace) if (f.className.startsWith("trazario")) { val k = f.className.substringAfterLast('.') + "." + f.methodName; if (vistos.add(k)) cuenta[k] = (cuenta[k] ?: 0) + 1 }; Thread.sleep(0, 300_000) }
        corre = false; th.join()
        println("SOLTAR perfil: " + cuenta.entries.sortedByDescending { it.value }.take(25).joinToString { "${it.key}=${it.value}" })
    }
}
