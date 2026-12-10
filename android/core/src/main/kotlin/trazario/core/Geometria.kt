package trazario.core

import trazario.core.Js.abs
import trazario.core.Js.atan2
import trazario.core.Js.cos
import trazario.core.Js.sin

// Port 1:1 de la sección "geometría" de web/src/app.js.

fun lerp(a: Double, b: Double, t: Double) = a + (b - a) * t
fun D(a: Pt, b: Pt) = Js.hypot(b.x - a.x, b.y - a.y)
fun tr(p: Pt, dx: Double, dy: Double) = Pt(p.x + dx, p.y + dy)
fun rot(x: Double, y: Double, a: Double) = Pt(x * cos(a) - y * sin(a), x * sin(a) + y * cos(a))
fun segN(s: Poli) = if (s.closed) s.pts.size else s.pts.size - 1

data class SegAB(val a: Pt, val b: Pt, val bu: Double)
fun segAB(s: Poli, i: Int) = SegAB(s.pts[i], s.pts[(i + 1) % s.pts.size], Js.o0(s.bulge.getOrNull(i)))
fun thAt(s: Forma, i: Int) = Js.o0(s.ths.getOrNull(i))
fun hasWall(s: Forma) = s.ths.any { it > 0 }

data class ArcInfo(val C: Pt, val R: Double, val a0: Double, val sw: Double, val M: Pt)

fun arcInfo(a: Pt, b: Pt, bu: Double): ArcInfo {
    val dx = b.x - a.x; val dy = b.y - a.y
    val c = Js.hypot(dx, dy).let { if (it == 0.0 || it.isNaN()) 1e-9 else it }
    val nx = -dy / c; val ny = dx / c; val h = bu * c / 2
    val M = Pt((a.x + b.x) / 2 + nx * h, (a.y + b.y) / 2 + ny * h)
    val th = abs(4 * Js.atan(bu)); val R = c / (2 * sin(th / 2)); val sg = Js.sign(bu)
    val C = Pt(M.x - nx * sg * R, M.y - ny * sg * R); val a0 = atan2(a.y - C.y, a.x - C.x)
    val t = { s: Double -> Pt(C.x + R * cos(a0 + s / 2), C.y + R * sin(a0 + s / 2)) }
    return ArcInfo(C, R, a0, if (D(t(-th), M) < D(t(th), M)) -th else th, M)
}

fun segPts(a: Pt, b: Pt, bu: Double, step: Double): List<Pt> {
    if (abs(bu) < 1e-6) return listOf(a, b)
    val k = arcInfo(a, b, bu)
    val nd = Js.min(400.0, Js.max(6.0, Js.ceil(abs(k.sw) * k.R / step)))
    if (nd.isNaN()) return emptyList()
    val n = nd.toInt()
    val o = ArrayList<Pt>(n + 1)
    for (j in 0..n) { val g = k.a0 + k.sw * j / n; o.add(Pt(k.C.x + k.R * cos(g), k.C.y + k.R * sin(g))) }
    return o
}

fun dense(p: Poli, step: Double): MutableList<Pt> {
    val o = ArrayList<Pt>(); val n = segN(p)
    for (i in 0 until n) { val (a, b, bu) = segAB(p, i); val s = segPts(a, b, bu, step); if (i == 0) o.addAll(s) else o.addAll(s.subList(1, s.size)) }
    return o
}

fun inPoly(pt: Pt, P: List<Pt>): Boolean {
    var c = false; var j = P.size - 1
    for (i in P.indices) { val a = P[i]; val b = P[j]
        if (((a.y > pt.y) != (b.y > pt.y)) && pt.x < (b.x - a.x) * (pt.y - a.y) / (b.y - a.y) + a.x) c = !c
        j = i }
    return c
}

fun areaOf(P: List<Pt>): Double { var s = 0.0; for (i in P.indices) { val a = P[i]; val b = P[(i + 1) % P.size]; s += a.x * b.y - b.x * a.y }; return s / 2 }

fun interLines(p: Pt, r: Pt, q: Pt, s: Pt): Pt? {
    val cr = r.x * s.y - r.y * s.x; if (abs(cr) < 1e-6) return null
    val t = ((q.x - p.x) * s.y - (q.y - p.y) * s.x) / cr; return Pt(p.x + r.x * t, p.y + r.y * t)
}

/** Punto donde se cruzan los segmentos a–b y c–d (incluidas sus puntas), o null si no se tocan o son paralelos. */
fun cruceSegmentos(a: Pt, b: Pt, c: Pt, d: Pt): Pt? {
    val rx = b.x - a.x; val ry = b.y - a.y; val sx = d.x - c.x; val sy = d.y - c.y
    val cr = rx * sy - ry * sx; if (abs(cr) < 1e-12) return null
    val t = ((c.x - a.x) * sy - (c.y - a.y) * sx) / cr; val u = ((c.x - a.x) * ry - (c.y - a.y) * rx) / cr
    val e = 1e-9
    if (t < -e || t > 1 + e || u < -e || u > 1 + e) return null
    return Pt(a.x + rx * t, a.y + ry * t)
}

fun pointAt(s: Poli, i: Int, t: Double): Pt {
    val (a, b, bu) = segAB(s, i)
    if (bu == 0.0) return Pt(lerp(a.x, b.x, t), lerp(a.y, b.y, t))
    val k = arcInfo(a, b, bu); val g = k.a0 + k.sw * t; return Pt(k.C.x + k.R * cos(g), k.C.y + k.R * sin(g))
}

data class Cercano(val t: Double, val d: Double, val p: Pt)

fun nearOnSeg(s: Poli, i: Int, w: Pt): Cercano {
    val (a, b, bu) = segAB(s, i)
    if (bu == 0.0) {
        val L2 = ((b.x - a.x) * (b.x - a.x) + (b.y - a.y) * (b.y - a.y)).let { if (it == 0.0 || it.isNaN()) 1e-12 else it }
        var t = ((w.x - a.x) * (b.x - a.x) + (w.y - a.y) * (b.y - a.y)) / L2; t = Js.max(0.0, Js.min(1.0, t))
        val p = Pt(lerp(a.x, b.x, t), lerp(a.y, b.y, t)); return Cercano(t, D(p, w), p)
    }
    val k = arcInfo(a, b, bu); var g = atan2(w.y - k.C.y, w.x - k.C.x) - k.a0
    while (g * Js.sign(k.sw) < 0) g += 2 * Math.PI * Js.sign(k.sw)
    while (abs(g) > 2 * Math.PI) g -= 2 * Math.PI * Js.sign(g)
    var t = g / k.sw
    if (t > 1) { val e1 = pointAt(s, i, 1.0); val e0 = pointAt(s, i, 0.0); t = if (D(e1, w) < D(e0, w)) 1.0 else 0.0 }
    val p = pointAt(s, i, t); return Cercano(t, D(p, w), p)
}

private class OffSeg(val a: Pt, val b: Pt, val ts: Pt, val te: Pt, val bu: Double, val d: Double)

/** Cara del muro a un lado del eje (side = ±1), con medio grosor por lado. */
fun offsetPoly(sh: Forma, side: Int): Poli = offsetPolyD(sh, DoubleArray(segN(sh)) { side * thAt(sh, it) / 2 })

/** offsetPoly con la distancia de cada lado ya calculada (positiva = a la izquierda del sentido del trazo en pantalla). */
fun offsetPolyD(sh: Poli, dist: DoubleArray): Poli {
    val P = sh.pts; val n = P.size; val m = segN(sh); val S = ArrayList<OffSeg>(m)
    for (i in 0 until m) {
        val (a, b, bu) = segAB(sh, i); val d = dist[i]
        val c = D(a, b).let { if (it == 0.0 || it.isNaN()) 1e-9 else it }
        val ux = (b.x - a.x) / c; val uy = (b.y - a.y) / c; val h = 2 * Js.atan(bu)
        val ts = rot(ux, uy, h); val te = rot(ux, uy, -h)
        S.add(OffSeg(Pt(a.x - ts.y * d, a.y + ts.x * d), Pt(b.x - te.y * d, b.y + te.x * d), ts, te, bu, d))
    }
    val V = ArrayList<Pt>(n)
    for (k in 0 until n) {
        if (!sh.closed && k == 0) { V.add(S[0].a); continue }
        if (!sh.closed && k == n - 1) { V.add(S[m - 1].b); continue }
        val pr = S[(k - 1 + m) % m]; val nx = S[k]
        var q = interLines(pr.b, pr.te, nx.a, nx.ts)
        if (q == null || D(q, P[k]) > 4 * Js.max(abs(pr.d), abs(nx.d)) + 1e-3) q = Pt((pr.b.x + nx.a.x) / 2, (pr.b.y + nx.a.y) / 2)
        V.add(q)
    }
    return Poli(V, S.map { it.bu }.toMutableList(), sh.closed)
}

fun segLen(s: Poli, i: Int): Double { val (a, b) = segAB(s, i); return D(a, b) }

fun reversed(s: Forma) = Forma(s.id, s.closed, s.pts.reversed().toMutableList(), s.bulge.reversed().map { -it }.toMutableList(),
    s.ths.reversed().toMutableList(), s.fixed.reversed().toMutableList(), s.seed, mutableListOf(), s.refs.reversed().toMutableList(), -s.cara)
    .also { r -> val m = segN(s); if (s.tieneExtras()) { r.copiarExtras(s); r.extrasReordenar(m, (0 until m).reversed().toList()) } }

/** Dirección desde el extremo hacia el cuerpo del trazo. */
fun endDir(s: Poli, end: Int): Pt {
    val n = s.pts.size; val i = if (end != 0) n - 2 else 0; val (a, b, bu) = segAB(s, i); val P = segPts(a, b, bu, .02)
    val q = if (end != 0) P[P.size - 1] else P[0]; val r = if (end != 0) P[P.size - 2] else P[1]
    val c = D(q, r).let { if (it == 0.0 || it.isNaN()) 1e-9 else it }
    return Pt((r.x - q.x) / c, (r.y - q.y) / c)
}

fun angOf(sh: Poli, i: Int): Double { val (a, b) = segAB(sh, i); val g = atan2(-(b.y - a.y), b.x - a.x) * 180 / Math.PI; return if (g < 0) g + 360 else g }

/** Distancia con signo de un punto al contorno de un polígono (positiva adentro). */
fun distContorno(p: Pt, P: List<Pt>): Double {
    var dmin = Double.MAX_VALUE
    for (i in P.indices) { val a = P[i]; val b = P[(i + 1) % P.size]
        val dx = b.x - a.x; val dy = b.y - a.y; val L2 = dx * dx + dy * dy
        var t = if (L2 > 0) ((p.x - a.x) * dx + (p.y - a.y) * dy) / L2 else 0.0; t = Js.max(0.0, Js.min(1.0, t))
        val d = Js.hypot(p.x - (a.x + dx * t), p.y - (a.y + dy * t)); if (d < dmin) dmin = d }
    return if (inPoly(p, P)) dmin else -dmin
}

/** Polo de inaccesibilidad (algoritmo polylabel de Mapbox): el punto interior más alejado del contorno. */
fun polylabel(P: List<Pt>, precision: Double = .01, obstaculos: List<Pair<Pt, Pt>> = emptyList()): Pt {
    fun dObst(p: Pt): Double { var dm = Double.MAX_VALUE
        for ((a, b) in obstaculos) { val dx = b.x - a.x; val dy = b.y - a.y; val L2 = dx * dx + dy * dy
            var t = if (L2 > 0) ((p.x - a.x) * dx + (p.y - a.y) * dy) / L2 else 0.0; t = Js.max(0.0, Js.min(1.0, t))
            val d = Js.hypot(p.x - (a.x + dx * t), p.y - (a.y + dy * t)); if (d < dm) dm = d }
        return dm }
    fun dist(p: Pt): Double { val d = distContorno(p, P); return if (d > 0 && obstaculos.isNotEmpty()) Js.min(d, dObst(p)) else d }
    var x0 = Double.MAX_VALUE; var y0 = Double.MAX_VALUE; var x1 = -Double.MAX_VALUE; var y1 = -Double.MAX_VALUE
    for (p in P) { x0 = Js.min(x0, p.x); y0 = Js.min(y0, p.y); x1 = Js.max(x1, p.x); y1 = Js.max(y1, p.y) }
    val ancho = x1 - x0; val alto = y1 - y0; val cell = Js.min(ancho, alto)
    if (cell <= 0) return Pt(x0, y0)
    // (antes la caja se llamaba h y la celda leía la altura del contorno en vez de su medio lado: nunca se podaba
    // ninguna celda y siempre se llegaba al tope de 4000; era el 90 % del tiempo de cada repintado)
    class Celda(val x: Double, val y: Double, val h: Double) { val d = dist(Pt(x, y)); val max = d + this.h * Math.sqrt(2.0) }
    val cola = java.util.PriorityQueue<Celda>(compareByDescending { it.max })
    var hc = cell / 2
    var x = x0; while (x < x1) { var y = y0; while (y < y1) { cola.add(Celda(x + hc, y + hc, hc)); y += cell }; x += cell }
    // centroide del área como primera apuesta
    var a = 0.0; var cx = 0.0; var cy = 0.0
    for (i in P.indices) { val p = P[i]; val q = P[(i + 1) % P.size]; val f = p.x * q.y - q.x * p.y; cx += (p.x + q.x) * f; cy += (p.y + q.y) * f; a += f * 3 }
    var best = if (a != 0.0) Celda(cx / a, cy / a, 0.0) else Celda(x0 + ancho / 2, y0 + alto / 2, 0.0)
    val bb = Celda(x0 + ancho / 2, y0 + alto / 2, 0.0); if (bb.d > best.d) best = bb
    var n = 0
    while (cola.isNotEmpty() && n < 4000) {
        val c = cola.poll(); n++
        if (c.d > best.d) best = c
        if (c.max - best.d <= precision) continue
        hc = c.h / 2
        cola.add(Celda(c.x - hc, c.y - hc, hc)); cola.add(Celda(c.x + hc, c.y - hc, hc)); cola.add(Celda(c.x - hc, c.y + hc, hc)); cola.add(Celda(c.x + hc, c.y + hc, hc))
    }
    return Pt(best.x, best.y)
}

/** Intersección de dos polígonos convexos (Sutherland–Hodgman). Sirve con cualquier orientación. */
fun recortarConvexo(sujeto: List<Pt>, recorte: List<Pt>): List<Pt> {
    if (sujeto.size < 3 || recorte.size < 3) return emptyList()
    val o = if (areaOf(recorte) >= 0) 1.0 else -1.0
    var out = sujeto
    for (i in recorte.indices) {
        val a = recorte[i]; val b = recorte[(i + 1) % recorte.size]
        fun dentro(p: Pt) = o * ((b.x - a.x) * (p.y - a.y) - (b.y - a.y) * (p.x - a.x)) >= 0
        fun corte(p: Pt, q: Pt): Pt {
            val d1 = (b.x - a.x) * (p.y - a.y) - (b.y - a.y) * (p.x - a.x); val d2 = (b.x - a.x) * (q.y - a.y) - (b.y - a.y) * (q.x - a.x)
            val t = if (d1 == d2) 0.0 else d1 / (d1 - d2); return Pt(p.x + (q.x - p.x) * t, p.y + (q.y - p.y) * t)
        }
        val ent = out; if (ent.isEmpty()) return ent
        val sal = ArrayList<Pt>()
        for (k in ent.indices) {
            val p = ent[k]; val q = ent[(k + 1) % ent.size]
            val pd = dentro(p); val qd = dentro(q)
            if (pd) { sal.add(p); if (!qd) sal.add(corte(p, q)) } else if (qd) sal.add(corte(p, q))
        }
        out = sal
    }
    return out
}
