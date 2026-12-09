package trazario.core

import org.junit.jupiter.api.Test

/** Mide cuántos trazos sintéticos de forma conocida salen con la estructura correcta, antes y después. */
class PrecisionReconocimientoTest {
    private fun cuartoD(rnd: () -> Double, lento: Boolean): List<DoubleArray> {
        val pts = ArrayList<DoubleArray>()
        fun L(a: DoubleArray, b: DoubleArray, n: Int) { for (i in 0 until n) { val t = i.toDouble() / n; pts.add(doubleArrayOf(a[0] + (b[0] - a[0]) * t + (rnd() * 3 - 1.5), a[1] + (b[1] - a[1]) * t + (rnd() * 3 - 1.5))) } }
        if (lento) repeat(25) { pts.add(doubleArrayOf(300 + rnd() * 2 - 1, 250 + rnd() * 2 - 1)) }
        val n = if (lento) 120 else 30
        L(doubleArrayOf(300.0, 250.0), doubleArrayOf(700.0, 255.0), n)
        for (i in 0 until n) { val g = -Math.PI / 2 + Math.PI * i / n; pts.add(doubleArrayOf(700 + 80 * Math.cos(g), 375 + 120 * Math.sin(g))) }
        L(doubleArrayOf(700.0, 495.0), doubleArrayOf(300.0, 490.0), n); L(doubleArrayOf(300.0, 490.0), doubleArrayOf(303.0, 253.0), n)
        for (i in 0 until 6) pts.add(doubleArrayOf(303.0 + i * 2, 253.0 + i * 3))
        return pts
    }

    /** (trazo, vértices esperados, arcos esperados, cerrado) */
    private fun trazo(rnd: () -> Double, t: Int): Pair<List<DoubleArray>, Triple<Int, Int, Boolean>> {
        val cx = 300 + rnd() * 500; val cy = 250 + rnd() * 300; val s = 60 + rnd() * 200; val ru = rnd() * 3
        fun P(vararg v: Pair<Double, Double>) = v.map { doubleArrayOf(it.first, it.second) }
        return when (t) {
            0 -> Trazos.poligono(rnd, P(cx to cy, cx + s * 1.5 to cy, cx + s * 1.5 to cy + s, cx to cy + s), true, ru) to Triple(4, 0, true)
            1 -> Trazos.poligono(rnd, P(cx to cy, cx + s to cy + (rnd() - .5) * 20), false, ru) to Triple(2, 0, false)
            2 -> Trazos.poligono(rnd, P(cx to cy, cx + s to cy, cx + s to cy + s * .8), false, ru) to Triple(3, 0, false)
            3 -> { val n = 40 + (rnd() * 60).toInt(); (0..n).map { i -> val g = 2 * Math.PI * i / n; doubleArrayOf(cx + s * Math.cos(g) + (rnd() - .5) * ru * 2, cy + s * .8 * Math.sin(g) + (rnd() - .5) * ru * 2) } to Triple(2, 2, true) }
            4 -> (0..30).map { i -> val g = Math.PI * i / 30; doubleArrayOf(cx + s * Math.cos(g), cy - s * .6 * Math.sin(g) + (rnd() - .5) * ru) } to Triple(2, 1, false)
            5 -> cuartoD(rnd, rnd() < .5).map { doubleArrayOf(it[0] + (cx - 500) * .3, it[1] + (cy - 370) * .3) } to Triple(4, 1, true)
            else -> { val vs = mutableListOf(doubleArrayOf(cx, cy)); var g = 0.0; val k = 2 + (rnd() * 4).toInt()
                for (i in 0 until k) { g += (if (rnd() < .5) 1 else -1) * Math.PI / 2 * (0.7 + rnd() * .6); val L = 40 + rnd() * 200; val p = vs.last(); vs.add(doubleArrayOf(p[0] + L * Math.cos(g), p[1] + L * Math.sin(g))) }
                Trazos.poligono(rnd, vs, false, ru) to Triple(vs.size, 0, false) }
        }
    }

    @Test fun precision() {
        val rnd = mulberry32(4242); val tipos = arrayOf("rectángulo", "recta", "L", "elipse", "arco", "cuarto D", "quebrada")
        val ok = Array(2) { Array(7) { IntArray(3) } }; val tot = Array(7) { IntArray(3) }
        repeat(1400) {
            val t = (rnd() * 7).toInt(); val (tr, esp) = trazo(rnd, t)
            for ((ki, k) in listOf(0.0, 50.0, 100.0).withIndex()) {
                tot[t][ki]++
                for ((mi, mej) in listOf(false, true).withIndex()) {
                    val r = recognize(tr.map { Muestra(it[0], it[1]) }, Vista(0.0, 0.0, 100.0), Prefs(k = k, orto = true), mej) ?: continue
                    if (r.pts.size == esp.first && r.bulge.count { it != 0.0 } == esp.second && r.closed == esp.third) ok[mi][t][ki]++
                }
            }
        }
        val sb = StringBuilder("Estructura correcta (web → nuevo), por k = 0 / 50 / 100:\n")
        for (t in 0 until 7) sb.append("  %-11s %s\n".format(tipos[t], (0 until 3).joinToString("   ") { "%3d%% → %3d%%".format(100 * ok[0][t][it] / tot[t][it], 100 * ok[1][t][it] / tot[t][it]) }))
        println(sb)
    }
}
