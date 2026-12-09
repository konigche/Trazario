package trazario.core

import trazario.core.Js.abs

// Port 1:1 de "medidas: solver con ancla" de la web (comportamiento original, con sus bugs #28 y #29).
// El solver nuevo ("la medida manda") vive en Solver.kt.

class Cambio(val L: Double? = null, val u: Pt? = null)

fun solveClosed(sh: Forma, i: Int, ch: Cambio, av: Int): Boolean {
    val m = segN(sh); val l0 = DoubleArray(m); val u = arrayOfNulls<Pt>(m)
    for (j in 0 until m) { val (a, b) = segAB(sh, j); val c = D(a, b); l0[j] = c
        u[j] = if (c > 1e-9) Pt((b.x - a.x) / c, (b.y - a.y) / c) else Pt(1.0, 0.0) }
    val l = l0.copyOf(); if (ch.L != null) l[i] = ch.L; if (ch.u != null) u[i] = ch.u
    val U = u.map { it!! }
    fun tryFree(free: List<Int>): DoubleArray? {
        var rx = 0.0; var ry = 0.0; for (j in 0 until m) { rx += l[j] * U[j].x; ry += l[j] * U[j].y }
        var a11 = 1e-9; var a12 = 0.0; var a22 = 1e-9
        for (j in free) { a11 += U[j].x * U[j].x; a12 += U[j].x * U[j].y; a22 += U[j].y * U[j].y }
        val det = a11 * a22 - a12 * a12; if (det < 1e-15) return null
        val mx = (a22 * rx - a12 * ry) / det; val my = (-a12 * rx + a11 * ry) / det; val d = l.copyOf()
        for (j in free) d[j] = l[j] - (U[j].x * mx + U[j].y * my)
        var ex = 0.0; var ey = 0.0; for (j in 0 until m) { ex += d[j] * U[j].x; ey += d[j] * U[j].y }
        if (Js.hypot(ex, ey) > 1e-5 || free.any { d[it] < .005 }) return null
        return d
    }
    val others = (0 until m).filter { it != i }
    val d = tryFree(others.filter { !sh.fixed.getOrElse(it) { false } }) ?: tryFree(others) ?: return false
    val P = sh.pts.toMutableList(); var p = P[av]
    for (k in 0 until m - 1) { val j = (av + k) % m; val q = Pt(p.x + d[j] * U[j].x, p.y + d[j] * U[j].y); P[(j + 1) % m] = q; p = q }
    sh.pts = P
    for (j in others) if (abs(d[j] - l0[j]) > 1e-3) sh.fixed[j] = false
    return true
}

fun setLen(sh: Forma, i: Int, L: Double, anc: String) {
    val (a, b) = segAB(sh, i); val c = D(a, b).let { if (it == 0.0 || it.isNaN()) 1e-9 else it }
    val ux = (b.x - a.x) / c; val uy = (b.y - a.y) / c; val n = sh.pts.size
    if (sh.closed) {
        if (solveClosed(sh, i, Cambio(L = L), if (anc == "b") (i + 1) % n else i)) return
        // respaldo: estirar en esa dirección
        val dx = ux * (L - c); val dy = uy * (L - c); val bi = (i + 1) % n
        sh.pts = sh.pts.mapIndexed { k, v -> if (k != i && (k == bi || (v.x - a.x) * ux + (v.y - a.y) * uy >= c - 1e-3)) tr(v, dx, dy) else v }.toMutableList()
        return
    }
    if (anc == "b") { for (k in 0..i) sh.pts[k] = tr(sh.pts[k], -ux * (L - c), -uy * (L - c)) }
    else for (k in i + 1 until n) sh.pts[k] = tr(sh.pts[k], ux * (L - c), uy * (L - c))
}

fun setAng(sh: Forma, i: Int, deg: Double, anc: String) {
    val (a, b) = segAB(sh, i); val c = D(a, b); val g = deg * Math.PI / 180; val u = Pt(Js.cos(g), -Js.sin(g)); val n = sh.pts.size
    if (sh.closed) { solveClosed(sh, i, Cambio(u = u), if (anc == "b") (i + 1) % n else i); return }
    if (anc == "b") { val na = Pt(b.x - u.x * c, b.y - u.y * c); val dx = na.x - a.x; val dy = na.y - a.y; for (k in 0..i) sh.pts[k] = tr(sh.pts[k], dx, dy) }
    else { val nb = Pt(a.x + u.x * c, a.y + u.y * c); val dx = nb.x - b.x; val dy = nb.y - b.y; for (k in i + 1 until n) sh.pts[k] = tr(sh.pts[k], dx, dy) }
}
