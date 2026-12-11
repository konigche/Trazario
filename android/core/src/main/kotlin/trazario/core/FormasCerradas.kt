package trazario.core

import trazario.core.Js.abs

/**
 * 2.20 (Rafael: «el reconocimiento de formas no siempre es bueno, sobre todo en cosas pequeñas como cuadrados, lo vuelve
 * círculo»): ajuste de un trazo cerrado a círculo, triángulo o cuadrilátero por mínimos cuadrados, comparando qué tan
 * bien queda cada uno (no por esquinas detectadas, que en lo chico se pierden porque la mano las redondea).
 *
 * Todo en metros (como `recognize` después de dividir entre el zoom). Lo usan:
 * - `recognize` (con [Prefs.formas]): un trazo cerrado chico, o uno que salió círculo o mezcla de rectas y arcos, se
 *   cambia por la forma que mejor ajusta si ajusta claramente mejor.
 * - «Volver geometría» (`Plano.alternativas`): la lista de formas parecidas a un trazo ya hecho.
 */
object FormasCerradas {
    class Ajuste(val clase: String, val forma: Reconocido, val error: Double)

    /** El lazo cerrado del trazo (sin lo que se pasó del inicio), remuestreado a [n] puntos; null si no cierra. */
    fun lazo(raw: List<Pt>, cierre: Double, n: Int = 128): List<Pt>? {
        if (raw.size < 8) return null
        var fin = raw.size - 1
        if (D(raw[0], raw[fin]) > cierre) {
            // ¿se pasó del inicio? el punto del último 30 % más cercano al arranque
            var mj = -1; var md = cierre
            for (j in (raw.size * 7 / 10) until raw.size) { val d = D(raw[0], raw[j]); if (d < md) { md = d; mj = j } }
            if (mj < 0) return null
            fin = mj
        } else {
            // se pasó y regresó: corta donde pasa más cerca del arranque en el último 30 %
            var mj = fin; var md = D(raw[0], raw[fin])
            for (j in (raw.size * 7 / 10) until raw.size) { val d = D(raw[0], raw[j]); if (d < md) { md = d; mj = j } }
            fin = mj
        }
        val P = raw.subList(0, fin + 1) + listOf(raw[0])
        val L = pathLen(P); if (L <= 0) return null
        return (0 until n).map { atLen(P, L * it / n) }
    }

    private fun casco(P: List<Pt>): List<Pt> {
        val s = P.sortedWith(compareBy({ it.x }, { it.y })); if (s.size < 3) return s
        fun cr(o: Pt, a: Pt, b: Pt) = (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)
        val lo = ArrayList<Pt>(); for (p in s) { while (lo.size >= 2 && cr(lo[lo.size - 2], lo[lo.size - 1], p) <= 0) lo.removeAt(lo.size - 1); lo.add(p) }
        val up = ArrayList<Pt>(); for (p in s.reversed()) { while (up.size >= 2 && cr(up[up.size - 2], up[up.size - 1], p) <= 0) up.removeAt(up.size - 1); up.add(p) }
        return lo.dropLast(1) + up.dropLast(1)
    }
    private fun areaAbs(P: List<Pt>) = abs(areaOf(P))

    private fun distSeg(p: Pt, a: Pt, b: Pt): Double {
        val dx = b.x - a.x; val dy = b.y - a.y; val l2 = dx * dx + dy * dy
        val t = if (l2 < 1e-18) 0.0 else (((p.x - a.x) * dx + (p.y - a.y) * dy) / l2).coerceIn(0.0, 1.0)
        return Js.hypot(p.x - a.x - dx * t, p.y - a.y - dy * t)
    }
    private fun errorPoli(L: List<Pt>, V: List<Pt>): Double = L.sumOf { p -> V.indices.minOf { distSeg(p, V[it], V[(it + 1) % V.size]) } } / L.size

    /** Afina un polígono: cada lado, recta de mínimos cuadrados con los puntos que le tocan (sin las esquinas). */
    private fun afinar(L: List<Pt>, V0: List<Pt>, vueltas: Int = 3): List<Pt> {
        var V = V0
        repeat(vueltas) {
            val k = V.size; val grupos = List(k) { ArrayList<Pt>() }
            for (p in L) { var bj = 0; var bd = Double.MAX_VALUE
                for (j in 0 until k) { val d = distSeg(p, V[j], V[(j + 1) % k]); if (d < bd) { bd = d; bj = j } }
                val a = V[bj]; val b = V[(bj + 1) % k]; val l = D(a, b); if (l < 1e-12) continue
                val t = ((p.x - a.x) * (b.x - a.x) + (p.y - a.y) * (b.y - a.y)) / (l * l)
                if (t > .15 && t < .85) grupos[bj].add(p) }
            val rectas = (0 until k).map { j -> val g = grupos[j]
                if (g.size < 3) { val a = V[j]; val b = V[(j + 1) % k]; Pair(Pt((a.x + b.x) / 2, (a.y + b.y) / 2), Pt(b.x - a.x, b.y - a.y)) }
                else { val cx = g.sumOf { it.x } / g.size; val cy = g.sumOf { it.y } / g.size
                    var sxx = 0.0; var syy = 0.0; var sxy = 0.0; for (p in g) { val x = p.x - cx; val y = p.y - cy; sxx += x * x; syy += y * y; sxy += x * y }
                    val ang = .5 * Math.atan2(2 * sxy, sxx - syy); Pair(Pt(cx, cy), Pt(Js.cos(ang), Js.sin(ang))) } }
            val nuevo = (0 until k).map { j -> val (p, r) = rectas[(j - 1 + k) % k]; val (q, s) = rectas[j]
                interLines(p, r, q, s) ?: V[j] }
            // si alguna esquina se fue lejos (lados casi paralelos), se queda la anterior
            val tam = Js.sqrt(areaAbs(V).coerceAtLeast(1e-12))
            V = nuevo.mapIndexed { i, x -> if (D(x, V[i]) > tam) V[i] else x }
        }
        return V
    }

    /** Rectángulo de área mínima que contiene el casco (calibre giratorio). */
    private fun rectMinimo(H: List<Pt>): List<Pt> {
        var mejor: List<Pt>? = null; var ma = Double.MAX_VALUE
        for (i in H.indices) {
            val a = H[i]; val b = H[(i + 1) % H.size]; val l = D(a, b); if (l < 1e-12) continue
            val ux = (b.x - a.x) / l; val uy = (b.y - a.y) / l
            var u0 = Double.MAX_VALUE; var u1 = -Double.MAX_VALUE; var v0 = Double.MAX_VALUE; var v1 = -Double.MAX_VALUE
            for (p in H) { val u = p.x * ux + p.y * uy; val v = -p.x * uy + p.y * ux; u0 = Js.min(u0, u); u1 = Js.max(u1, u); v0 = Js.min(v0, v); v1 = Js.max(v1, v) }
            val ar = (u1 - u0) * (v1 - v0)
            if (ar < ma) { ma = ar
                val P = { u: Double, v: Double -> Pt(u * ux - v * uy, u * uy + v * ux) }
                mejor = listOf(P(u0, v0), P(u1, v0), P(u1, v1), P(u0, v1)) }
        }
        return mejor ?: H
    }

    /** Triángulo de área máxima con vértices en el casco. */
    private fun trianguloMaximo(H: List<Pt>): List<Pt> {
        val h = H.size; if (h < 3) return H
        var best = Triple(0, 1, 2); var ba = -1.0
        val paso = Js.max(1.0, (h / 40).toDouble()).toInt()
        for (i in 0 until h step paso) for (j in i + 1 until h step paso) for (k in j + 1 until h step paso) {
            val a = abs((H[j].x - H[i].x) * (H[k].y - H[i].y) - (H[j].y - H[i].y) * (H[k].x - H[i].x))
            if (a > ba) { ba = a; best = Triple(i, j, k) } }
        return listOf(H[best.first], H[best.second], H[best.third])
    }

    /** Círculo de mínimos cuadrados (Kasa). */
    private fun circulo(L: List<Pt>): Pair<Pt, Double>? {
        val n = L.size; val mx = L.sumOf { it.x } / n; val my = L.sumOf { it.y } / n
        var suu = 0.0; var svv = 0.0; var suv = 0.0; var suuu = 0.0; var svvv = 0.0; var suvv = 0.0; var svuu = 0.0
        for (p in L) { val u = p.x - mx; val v = p.y - my; suu += u * u; svv += v * v; suv += u * v; suuu += u * u * u; svvv += v * v * v; suvv += u * v * v; svuu += v * u * u }
        val det = suu * svv - suv * suv; if (abs(det) < 1e-18) return null
        val b1 = .5 * (suuu + suvv); val b2 = .5 * (svvv + svuu)
        val uc = (b1 * svv - b2 * suv) / det; val vc = (suu * b2 - suv * b1) / det
        val C = Pt(mx + uc, my + vc); val R = Js.sqrt(uc * uc + vc * vc + (suu + svv) / n)
        return if (R.isFinite() && R > 0) C to R else null
    }

    /** Los ajustes posibles del lazo, del mejor al peor (error relativo al tamaño). */
    fun ajustes(L: List<Pt>): List<Ajuste> {
        val H = casco(L); if (H.size < 3) return emptyList()
        val tam = Js.sqrt(areaAbs(H)).takeIf { it > 1e-9 } ?: return emptyList()
        val out = ArrayList<Ajuste>()
        circulo(L)?.let { (C, R) ->
            val e = L.sumOf { abs(D(it, C) - R) } / L.size / tam
            // círculo como dos medias vueltas (así lo guarda el modelo): de arriba a abajo
            val pts = mutableListOf(Pt(C.x, C.y - R), Pt(C.x, C.y + R))
            // el mismo sentido de giro que se dibujó
            val sg = if (areaOf(dense(Poli(pts, mutableListOf(1.0, 1.0), true), R / 8)) * areaOf(L) >= 0) 1.0 else -1.0
            out.add(Ajuste("circulo", Reconocido(pts, mutableListOf(sg, sg), true), e)) }
        val Q = afinar(L, rectMinimo(H)).let { orientar(it, L) }
        out.add(Ajuste("cuadrilatero", Reconocido(Q.toMutableList(), MutableList(4) { 0.0 }, true), errorPoli(L, Q) / tam))
        val T = afinar(L, trianguloMaximo(H)).let { orientar(it, L) }
        out.add(Ajuste("triangulo", Reconocido(T.toMutableList(), MutableList(3) { 0.0 }, true), errorPoli(L, T) / tam))
        return out.sortedBy { it.error }
    }

    /** Mismo sentido de giro que se dibujó (las caras de los muros dependen de él) y empieza cerca del arranque. */
    private fun orientar(V: List<Pt>, L: List<Pt>): List<Pt> {
        val sentido = Js.sign(areaOf(L)); var W = if (Js.sign(areaOf(V)) != sentido && sentido != 0.0) V.reversed() else V
        val i0 = W.indices.minByOrNull { D(W[it], L[0]) } ?: 0
        W = W.drop(i0) + W.take(i0); return W
    }

    /**
     * La forma que toca según el ajuste, o null si ninguna ajusta claramente (entonces se queda lo que dio el
     * reconocimiento de siempre). Umbrales sacados del banco de trazos a mano (`FormasBancoTest`, `FormasDiagTest`):
     * - triángulo: ajusta casi igual que un cuadrilátero (un cuadrilátero con un lado de nada) y bien en absoluto;
     * - cuadrilátero: error < 2.8 % del tamaño (un círculo nunca baja de ~3.4 % con cuatro lados);
     * - círculo: error < 5 % (una elipse muy alargada no: se queda lo de siempre).
     */
    fun elegir(L: List<Pt>): Ajuste? {
        val A = ajustes(L).associateBy { it.clase }
        val c = A["circulo"]; val q = A["cuadrilatero"] ?: return null; val t = A["triangulo"]
        if (t != null && t.error < .035 && t.error <= 2.5 * q.error) return t
        if (q.error < .028) return q
        if (c != null && c.error < .05) return c
        return null
    }
}
