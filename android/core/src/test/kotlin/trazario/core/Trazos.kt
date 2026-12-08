package trazario.core

/** Trazos sintéticos, iguales a los de tools/gen_vectores.mjs. */
object Trazos {
    fun poligono(rnd: () -> Double, vs: List<DoubleArray>, cerrar: Boolean, ruido: Double = 1.5, paso: Double = 6.0): List<DoubleArray> {
        val out = ArrayList<DoubleArray>(); val P = if (cerrar) vs + listOf(vs[0]) else vs
        for (i in 0 until P.size - 1) {
            val a = P[i]; val b = P[i + 1]; val L = Js.hypot(b[0] - a[0], b[1] - a[1]); val n = Js.max(2.0, Js.round(L / paso)).toInt()
            for (k in 0 until n) { val t = k.toDouble() / n
                val x = a[0] + (b[0] - a[0]) * t + (rnd() - .5) * 2 * ruido
                val y = a[1] + (b[1] - a[1]) * t + (rnd() - .5) * 2 * ruido
                out.add(doubleArrayOf(x, y)) }
        }
        out.add(P[P.size - 1].copyOf()); return out
    }
}
