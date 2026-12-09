package trazario.core

import trazario.core.Js.abs

/**
 * "La medida manda" (plan §6.1): al cambiar la medida o el ángulo de un lado,
 * el vértice fijo no se mueve, las medidas confirmadas nunca cambian solas y
 * solo se mueve lo que toca el vértice que se desliza.
 *
 *  - Vértice (por defecto): el extremo libre se desliza; los lados confirmados que siguen
 *    se trasladan sin deformarse hasta el primer lado "~", que absorbe el cambio.
 *    Si todos están confirmados, se busca la forma con todas las medidas exactas que mueva
 *    lo menos posible los vértices (mínimos cuadrados con restricciones).
 *  - Escuadra: conserva los ángulos y ajusta solo lados "~". Si no hay forma, no cambia nada.
 */
object Solver {
    const val NO_CIERRA = "No cierra con esa medida"

    class Resultado(val ok: Boolean, val aviso: String? = null)

    /**
     * @param anclaB true si el extremo fijo es el final del lado (b), false si es el inicio (a)
     * @param extremoPegado para trazos abiertos: si el extremo 0 (inicio) o 1 (final) del trazo está pegado a otro
     */
    fun medida(sh: Forma, i: Int, ch: Cambio, anclaB: Boolean, escuadra: Boolean, extremoPegado: (Int) -> Boolean = { false }): Resultado {
        val n = sh.pts.size; val m = segN(sh)
        if (i < 0 || i >= m) return Resultado(false)
        val a = sh.pts[i]; val b = sh.pts[(i + 1) % n]; val c0 = D(a, b)
        val u = ch.u ?: if (c0 > 1e-12) Pt((b.x - a.x) / c0, (b.y - a.y) / c0) else Pt(1.0, 0.0)
        val L = ch.L ?: c0
        if (!(L > 0) || !L.isFinite()) return Resultado(false)
        val F = if (anclaB) (i + 1) % n else i; val M = if (anclaB) i else (i + 1) % n
        val Mnew = if (anclaB) Pt(b.x - u.x * L, b.y - u.y * L) else Pt(a.x + u.x * L, a.y + u.y * L)
        // Recorrido desde M alejándose de F: (vértice siguiente, lado que los une)
        val camino = ArrayList<Pair<Int, Int>>()
        run {
            var v = M; var k = 0
            while (k < m - 1) {
                val e: Int; val w: Int
                if (!anclaB) { e = v; w = (v + 1) % n; if (!sh.closed && v >= n - 1) break }
                else { e = (v - 1 + n) % n; w = e; if (!sh.closed && v <= 0) break }
                camino.add(w to e); v = w; k++
                if (sh.closed && w == F) break
            }
        }
        val P0 = sh.pts.toList(); val delta = Pt(Mnew.x - P0[M].x, Mnew.y - P0[M].y)
        // ¿El otro extremo del recorrido queda fijo? (cerrado: vuelve a F; abierto: extremo pegado)
        val finFijo = if (sh.closed) true else extremoPegado(if (anclaB) 0 else 1)
        if (!finFijo) {
            // Abierto con el extremo libre: todo lo que sigue se traslada sin deformarse (Vértice y Escuadra).
            val P = P0.toMutableList(); P[M] = Mnew
            for ((w, _) in camino) P[w] = tr(P0[w], delta.x, delta.y)
            sh.pts = P; return Resultado(true)
        }
        if (camino.isEmpty()) return Resultado(false, "Ese extremo está pegado")
        return if (escuadra) escuadra(sh, i, M, Mnew, camino, anclaB) else vertice(sh, i, F, M, Mnew, camino, delta)
    }

    private fun vertice(sh: Forma, i: Int, F: Int, M: Int, Mnew: Pt, camino: List<Pair<Int, Int>>, delta: Pt): Resultado {
        val P0 = sh.pts.toList(); val P = P0.toMutableList(); P[M] = Mnew
        val fin = camino.last().first // F en un cerrado; el extremo pegado en un abierto
        val mover = ArrayList<Int>()
        var absorbe = -1
        for ((w, e) in camino) {
            if (!sh.fixed.getOrElse(e) { false }) { absorbe = e; break }
            if (w == fin) break
            mover.add(w)
        }
        if (absorbe >= 0) {
            for (w in mover) P[w] = tr(P0[w], delta.x, delta.y)
            sh.pts = P; return Resultado(true)
        }
        // Todo confirmado: la forma más parecida que cumpla todas las medidas.
        val libres = camino.map { it.first }.filter { it != F && it != M && it != fin }.distinct()
        val lados = camino.map { it.second }.filter { it != i }.distinct()
        val sol = minimosCuadrados(P, libres, lados.map { e -> Triple(e, (e + 1) % P.size, D(P0[e], P0[(e + 1) % P0.size])) }) ?: return Resultado(false, NO_CIERRA)
        sh.pts = sol; return Resultado(true)
    }

    private fun escuadra(sh: Forma, i: Int, M: Int, Mnew: Pt, camino: List<Pair<Int, Int>>, anclaB: Boolean): Resultado {
        val P0 = sh.pts.toList(); val n = P0.size
        // Lados del recorrido con su dirección (en el sentido del recorrido) y su medida
        val lados = camino.map { it.second }
        val dir = HashMap<Int, Pt>(); val len = HashMap<Int, Double>()
        var v = M
        for ((w, e) in camino) { val d = D(P0[v], P0[w]); len[e] = d; dir[e] = if (d > 1e-12) Pt((P0[w].x - P0[v].x) / d, (P0[w].y - P0[v].y) / d) else Pt(1.0, 0.0); v = w }
        val fin = camino.last().first
        // Cierre: Mnew + Σ l_e·dir_e = P(fin)
        val rx = P0[fin].x - Mnew.x; val ry = P0[fin].y - Mnew.y
        var sx = 0.0; var sy = 0.0; for (e in lados) { sx += len[e]!! * dir[e]!!.x; sy += len[e]!! * dir[e]!!.y }
        val ex = rx - sx; val ey = ry - sy // lo que falta
        val libres = lados.filter { !sh.fixed.getOrElse(it) { false } }
        var a11 = 1e-12; var a12 = 0.0; var a22 = 1e-12
        for (e in libres) { val d = dir[e]!!; a11 += d.x * d.x; a12 += d.x * d.y; a22 += d.y * d.y }
        val det = a11 * a22 - a12 * a12
        if (libres.isEmpty() || det < 1e-15) return if (Js.hypot(ex, ey) < 1e-9) Resultado(true).also { mover(sh, M, Mnew, camino, len, dir) } else Resultado(false, NO_CIERRA)
        val mx = (a22 * ex - a12 * ey) / det; val my = (-a12 * ex + a11 * ey) / det
        val nl = HashMap(len); for (e in libres) nl[e] = len[e]!! + dir[e]!!.x * mx + dir[e]!!.y * my
        var cx = 0.0; var cy = 0.0; for (e in lados) { cx += nl[e]!! * dir[e]!!.x; cy += nl[e]!! * dir[e]!!.y }
        if (Js.hypot(cx - rx, cy - ry) > 1e-7 || libres.any { nl[it]!! < .005 }) return Resultado(false, NO_CIERRA)
        mover(sh, M, Mnew, camino, nl, dir); return Resultado(true)
    }

    private fun mover(sh: Forma, M: Int, Mnew: Pt, camino: List<Pair<Int, Int>>, len: Map<Int, Double>, dir: Map<Int, Pt>) {
        val P = sh.pts.toMutableList(); P[M] = Mnew; var p = Mnew
        for ((w, e) in camino.dropLast(1)) { val q = Pt(p.x + len[e]!! * dir[e]!!.x, p.y + len[e]!! * dir[e]!!.y); P[w] = q; p = q }
        sh.pts = P
    }

    /**
     * Mueve lo mínimo los vértices [libres] para que cada lado (a, b, L) mida L.
     * Gauss-Newton con multiplicadores de Lagrange y un número fijo de iteraciones (determinista).
     */
    fun minimosCuadrados(P: List<Pt>, libres: List<Int>, lados: List<Triple<Int, Int, Double>>): MutableList<Pt>? {
        if (libres.isEmpty()) return if (lados.all { abs(D(P[it.first], P[it.second]) - it.third) < 1e-9 }) P.toMutableList() else null
        val idx = HashMap<Int, Int>(); libres.forEachIndexed { k, v -> idx[v] = k }
        val nv = libres.size * 2; val nc = lados.size
        val x0 = DoubleArray(nv); libres.forEachIndexed { k, v -> x0[2 * k] = P[v].x; x0[2 * k + 1] = P[v].y }
        val x = x0.copyOf()
        fun pos(v: Int) = idx[v]?.let { Pt(x[2 * it], x[2 * it + 1]) } ?: P[v]
        repeat(60) {
            // c_j(x) = |pb − pa|² − L²   ;   minimizar |x − x0|²
            val J = Array(nc) { DoubleArray(nv) }; val c = DoubleArray(nc)
            for ((j, l) in lados.withIndex()) {
                val pa = pos(l.first); val pb = pos(l.second); val dx = pb.x - pa.x; val dy = pb.y - pa.y
                c[j] = dx * dx + dy * dy - l.third * l.third
                idx[l.first]?.let { J[j][2 * it] -= 2 * dx; J[j][2 * it + 1] -= 2 * dy }
                idx[l.second]?.let { J[j][2 * it] += 2 * dx; J[j][2 * it + 1] += 2 * dy }
            }
            // paso: dx = −g − Jᵀλ,  con  J·dx = −c  →  (J Jᵀ) λ = c − J g ,  g = x − x0
            val g = DoubleArray(nv) { x[it] - x0[it] }
            val A = Array(nc) { r -> DoubleArray(nc) { q -> var s = 0.0; for (k in 0 until nv) s += J[r][k] * J[q][k]; s } }
            for (r in 0 until nc) A[r][r] += 1e-12
            val rhs = DoubleArray(nc) { r -> var s = c[r]; for (k in 0 until nv) s -= J[r][k] * g[k]; s }
            val lam = resolver(A, rhs) ?: return null
            for (k in 0 until nv) { var s = 0.0; for (r in 0 until nc) s += J[r][k] * lam[r]; x[k] += -g[k] - s }
        }
        val out = P.toMutableList(); libres.forEachIndexed { k, v -> out[v] = Pt(x[2 * k], x[2 * k + 1]) }
        if (lados.any { abs(D(out[it.first], out[it.second]) - it.third) > 1e-7 } || out.any { !it.x.isFinite() || !it.y.isFinite() }) return null
        return out
    }

    /** Eliminación gaussiana con pivoteo parcial. */
    private fun resolver(A0: Array<DoubleArray>, b0: DoubleArray): DoubleArray? {
        val n = b0.size; val A = Array(n) { A0[it].copyOf() }; val b = b0.copyOf()
        for (c in 0 until n) {
            var p = c; for (r in c + 1 until n) if (abs(A[r][c]) > abs(A[p][c])) p = r
            if (abs(A[p][c]) < 1e-18) return null
            if (p != c) { val t = A[p]; A[p] = A[c]; A[c] = t; val tb = b[p]; b[p] = b[c]; b[c] = tb }
            for (r in c + 1 until n) { val f = A[r][c] / A[c][c]; if (f == 0.0) continue; for (k in c until n) A[r][k] -= f * A[c][k]; b[r] -= f * b[c] }
        }
        val x = DoubleArray(n); for (r in n - 1 downTo 0) { var s = b[r]; for (k in r + 1 until n) s -= A[r][k] * x[k]; x[r] = s / A[r][r] }
        return x
    }
}
