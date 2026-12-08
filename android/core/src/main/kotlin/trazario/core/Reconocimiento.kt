package trazario.core

import trazario.core.Js.abs
import trazario.core.Js.atan2

// Port 1:1 de "reconocimiento del trazo" de la web.

/** Muestra de entrada en px de pantalla, con presión 0–1. */
data class Muestra(val x: Double, val y: Double, val p: Double = .5)

fun resample(p: List<Pt>, S: Double): MutableList<Pt> {
    val o = mutableListOf(p[0]); var acc = 0.0
    for (i in 1 until p.size) {
        var a = p[i - 1]; val b = p[i]; var d = D(a, b)
        while (acc + d >= S && d > 0) { val t = (S - acc) / d; val q = Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t); o.add(q); a = q; d = D(a, b); acc = 0.0 }
        acc += d
    }
    if (D(o[o.size - 1], p[p.size - 1]) > S * .3) o.add(p[p.size - 1])
    return o
}

fun pathLen(p: List<Pt>): Double { var s = 0.0; for (i in 1 until p.size) s += D(p[i - 1], p[i]); return s }

fun atLen(p: List<Pt>, L: Double): Pt {
    var s = 0.0
    for (i in 1 until p.size) { val d = D(p[i - 1], p[i])
        if (s + d >= L) { val t = (L - s) / (if (d == 0.0 || d.isNaN()) 1.0 else d); return Pt(p[i - 1].x + (p[i].x - p[i - 1].x) * t, p[i - 1].y + (p[i].y - p[i - 1].y) * t) }
        s += d }
    return p[p.size - 1]
}

class Flecha(val h: Double, val bu: Double, val c: Double)

fun bulgeOf(sub: List<Pt>): Flecha {
    val a = sub[0]; val b = sub[sub.size - 1]; val c = D(a, b).let { if (it == 0.0 || it.isNaN()) 1e-9 else it }; val m = atLen(sub, pathLen(sub) / 2)
    val h = ((m.x - (a.x + b.x) / 2) * -(b.y - a.y) + (m.y - (a.y + b.y) / 2) * (b.x - a.x)) / c
    return Flecha(h, h / (c / 2), c)
}

fun smooth(p: List<Pt>): List<Pt> {
    if (p.size < 5) return p
    val o = mutableListOf(p[0])
    for (i in 1 until p.size - 1) { val a = p[i - 1]; val b = p[i]; val c = p[i + 1]; o.add(Pt((a.x + 2 * b.x + c.x) / 4, (a.y + 2 * b.y + c.y) / 4)) }
    o.add(p[p.size - 1]); return o
}

private class Run(var c: Double, var s: Int, var e: Int)

fun splitRuns(p: List<Pt>, i0: Int, i1: Int, tau: Double, minRun: Int): List<Int> {
    if (i1 - i0 < 2 * minRun) return emptyList()
    val w = 3; val cl = ArrayList<Double?>()
    for (i in i0..i1) {
        val ia = maxOf(i0, i - w); val ic = minOf(i1, i + w)
        // en la web se compara identidad de objetos: equivale a comparar índices
        if (ia == i || i == ic) { cl.add(null); continue }
        val a = p[ia]; val b = p[i]; val c = p[ic]
        var t = atan2(c.y - b.y, c.x - b.x) - atan2(b.y - a.y, b.x - a.x)
        while (t > Math.PI) t -= 2 * Math.PI; while (t < -Math.PI) t += 2 * Math.PI
        cl.add(if (abs(t) < tau) 0.0 else Js.sign(t))
    }
    for (k in cl.indices) if (cl[k] == null) cl[k] = cl.getOrNull(if (k != 0) k - 1 else 1) ?: 0.0
    val R = ArrayList<Run>()
    for (k in cl.indices) { val l = R.lastOrNull(); if (l != null && l.c == cl[k]) l.e = k else R.add(Run(cl[k]!!, k, k)) }
    var ch = true
    while (ch && R.size > 1) {
        ch = false
        for (k in R.indices) {
            if (R[k].e - R[k].s < minRun) {
                val nb = if (k != 0) k - 1 else 1
                R[nb].s = minOf(R[nb].s, R[k].s); R[nb].e = maxOf(R[nb].e, R[k].e); R.removeAt(k)
                var j = 1
                while (j < R.size) { if (R[j].c == R[j - 1].c) { R[j - 1].e = R[j].e; R.removeAt(j); j-- }; j++ }
                ch = true; break
            }
        }
    }
    return R.drop(1).map { i0 + it.s }
}

/** Resultado del reconocimiento: pts en metros, bulge por lado, cerrado. */
class Reconocido(val pts: MutableList<Pt>, val bulge: MutableList<Double>, var closed: Boolean)

fun recognize(rawS: List<Muestra>, view: Vista, prefs: Prefs): Reconocido? {
    val k = prefs.k / 100
    val pS = mutableListOf(Pt(rawS[0].x, rawS[0].y))
    for (q in rawS) { val qq = Pt(q.x, q.y); if (D(qq, pS[pS.size - 1]) > 1.2) pS.add(qq) }
    if (pS.size < 2) return null
    val raw = pS.map { Pt((it.x - view.x) / view.z, (it.y - view.y) / view.z) }
    val tl = pathLen(raw); val px = 1 / view.z; if (tl < 10 * px) return null
    val S = Js.max(tl / lerp(130.0, 55.0, k), 2.5 * px); val p = smooth(resample(raw, S)); val n = p.size; val w = 3
    val cs = mutableListOf(0)
    if (n > 2 * w + 2) {
        val st = DoubleArray(n); for (i in w until n - w) st[i] = D(p[i - w], p[i + w]); val thr = lerp(.9, .8, k) * 2 * w * S
        var i = w
        while (i < n - w) {
            if (st[i] < thr) { var mi = i; var mv = st[i]
                while (i < n - w && st[i] < thr) { if (st[i] < mv) { mv = st[i]; mi = i }; i++ }
                if (mi > w && mi < n - 1 - w) cs.add(mi) }
            i++
        }
    }
    cs.add(n - 1)
    val tau = lerp(.1, .17, k); val minRun = Js.round(lerp(3.0, 6.0, k)).toInt(); val idx = mutableListOf(0)
    for (j in 0 until cs.size - 1) { idx.addAll(splitRuns(p, cs[j], cs[j + 1], tau, minRun)); idx.add(cs[j + 1]) }
    val closeD = Js.max(lerp(18.0, 34.0, k) * px, tl * lerp(.04, .08, k))
    if (D(p[0], p[n - 1]) < closeD && tl > 60 * px && idx.size < 4) {
        val h = n shr 1
        return Reconocido(mutableListOf(p[0], p[h]), mutableListOf(bulgeOf(p.subList(0, h + 1)).bu, bulgeOf(p.subList(h, n)).bu), true)
    }
    val lineTol = lerp(.025, .07, k); val linePx = lerp(3.0, 7.0, k) * px
    val V = mutableListOf<Pt>(); val B = mutableListOf<Double>()
    for (j in 0 until idx.size - 1) {
        // p.slice(a, b+1): si a > b+1 queda vacío
        val from = idx[j]; val to = minOf(idx[j + 1] + 1, n)
        val sub = if (to > from) p.subList(from, to) else emptyList()
        V.add(p[idx[j]])
        if (sub.isEmpty()) { B.add(Double.NaN); continue } // no ocurre con índices crecientes
        val r = bulgeOf(sub)
        B.add(if (abs(r.h) < Js.max(lineTol * r.c, linePx)) 0.0 else r.bu)
    }
    V.add(p[n - 1])
    val hook = Js.max(14 * px, tl * lerp(.02, .045, k))
    if (V.size > 3 && D(V[0], V[1]) < hook) { V.removeAt(0); B.removeAt(0) }
    if (V.size > 3 && D(V[V.size - 1], V[V.size - 2]) < hook) { V.removeAt(V.size - 1); B.removeAt(B.size - 1) }
    val closed = D(V[0], V[V.size - 1]) < closeD && tl > 60 * px && V.size > 3
    if (closed) V.removeAt(V.size - 1)
    val sh = Reconocido(V, B, closed)
    mergeCollinear(sh, lerp(.05, .2, k))
    if (prefs.orto) orthoSnap(sh, lerp(.07, .2, k))
    return sh
}

private fun Reconocido.bu(i: Int) = Js.o0(bulge.getOrNull(i))

fun mergeCollinear(sh: Reconocido, tol: Double) {
    var again = true
    while (again && sh.pts.size > (if (sh.closed) 3 else 2)) {
        again = false; val n = sh.pts.size
        var k = if (sh.closed) 0 else 1
        while (k < (if (sh.closed) n else n - 1)) {
            val ip = (k - 1 + n) % n
            if (sh.bu(ip) != 0.0 || sh.bu(k) != 0.0) { k++; continue }
            val a = sh.pts[ip]; val b = sh.pts[k]; val c = sh.pts[(k + 1) % n]
            val g1 = atan2(b.y - a.y, b.x - a.x); val g2 = atan2(c.y - b.y, c.x - b.x); var dg = abs(g2 - g1); if (dg > Math.PI) dg = 2 * Math.PI - dg
            if (dg < tol) { sh.pts.removeAt(k); if (k < sh.bulge.size) sh.bulge.removeAt(k); again = true; break }
            k++
        }
    }
}

fun orthoSnap(sh: Reconocido, tol: Double) {
    val m = if (sh.closed) sh.pts.size else sh.pts.size - 1
    for (i in 0 until m) {
        if (sh.closed && i == m - 1) break
        if (sh.bu(i) != 0.0) continue
        val a = sh.pts[i]; val b = sh.pts[(i + 1) % sh.pts.size]
        val g = atan2(b.y - a.y, b.x - a.x); val q = Js.round(g / (Math.PI / 2)) * (Math.PI / 2)
        if (abs(g - q) < tol) { val c = D(a, b); val dx = a.x + Js.cos(q) * c - b.x; val dy = a.y + Js.sin(q) * c - b.y
            for (k in i + 1 until sh.pts.size) sh.pts[k] = tr(sh.pts[k], dx, dy) }
    }
}
