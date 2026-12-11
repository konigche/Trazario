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
class Reconocido(val pts: MutableList<Pt>, val bulge: MutableList<Double>, var closed: Boolean) {
    /** 2.15: a mano alzada (corrección en 0 %). */
    var libre = false
}

/**
 * @param mejorado correcciones #1 (tramos vecinos que juntos son una recta o un arco se unen),
 *   #9 (un gancho exige un regreso brusco) y #27 (un arco exige más flecha y curvatura pareja).
 *   Con false es idéntico a la web.
 */
fun recognize(rawS: List<Muestra>, view: Vista, prefs: Prefs, mejorado: Boolean = false, formas: Boolean = false): Reconocido? {
    val r = recognize0(rawS, view, prefs, mejorado) ?: return null
    if (!formas || !mejorado || prefs.k <= 0.0 || r.libre) return r
    return ajustarCerrada(rawS, view, prefs, r) ?: r
}

/**
 * 2.20: un trazo cerrado chico (menos de 150 px), o uno que salió círculo, mezcla de rectas y arcos, o abierto aunque
 * se cerró, se cambia por el círculo, triángulo o cuadrilátero que mejor le ajusta, si ajusta claramente mejor.
 * Lo grande y de puras rectas (un cuarto, una L) se queda como lo partió el reconocimiento de siempre.
 */
private fun ajustarCerrada(rawS: List<Muestra>, view: Vista, prefs: Prefs, r: Reconocido): Reconocido? {
    val k = prefs.k / 100; val px = 1 / view.z
    val raw = rawS.map { Pt((it.x - view.x) / view.z, (it.y - view.y) / view.z) }
    val tl = pathLen(raw); if (tl < 60 * px) return null
    val closeD = Js.max(lerp(18.0, 34.0, k) * px, tl * lerp(.04, .08, k))
    val L = FormasCerradas.lazo(raw, closeD) ?: return null
    val tamPx = Js.sqrt(abs(areaOf(L))) / px
    val m = r.pts.size; val arcos = (0 until m).count { Js.o0(r.bulge.getOrNull(it)) != 0.0 }
    val sospechoso = !r.closed || tamPx < 150 || (arcos > 0 && arcos < m) || (arcos == m && m <= 2)
    if (!sospechoso) return null
    // un trazo abierto solo se cierra si de verdad volvió al arranque (no una U)
    val a = FormasCerradas.elegir(L) ?: return null
    val f = a.forma
    if (a.clase != "circulo") { mergeCollinear(f, lerp(.05, .2, k)); if (prefs.orto) orthoSnap(f, lerp(.07, .2, k)) }
    return f
}

private fun recognize0(rawS: List<Muestra>, view: Vista, prefs: Prefs, mejorado: Boolean): Reconocido? {
    val k = prefs.k / 100
    val pS = mutableListOf(Pt(rawS[0].x, rawS[0].y))
    for (q in rawS) { val qq = Pt(q.x, q.y); if (D(qq, pS[pS.size - 1]) > 1.2) pS.add(qq) }
    if (pS.size < 2) return null
    val raw = pS.map { Pt((it.x - view.x) / view.z, (it.y - view.y) / view.z) }
    val tl = pathLen(raw); val px = 1 / view.z; if (tl < 10 * px) return null
    // 2.14: corrección en 0 % = a mano alzada (Rafael: «nunca queda en 0 o mano alzada»). Antes el 0 seguía partiendo
    // en rectas y arcos, juntando tramos y enderezando con Orto. Ahora queda el trazo como se dibujó, solo sin el
    // temblor de menos de 1.5 px (Douglas-Peucker); se cierra si las puntas casi se tocan.
    if (mejorado && prefs.k <= 0.0) return manoAlzada(raw, tl, px)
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
    val lineTol0 = lerp(.025, .07, k); val linePx0 = lerp(3.0, 7.0, k) * px
    if (mejorado) fusionarTramos(p, idx, lineTol0, linePx0)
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
        B.add(if (!mejorado) (if (abs(r.h) < Js.max(lineTol * r.c, linePx)) 0.0 else r.bu) else if (esArco(sub, r, lineTol, linePx)) r.bu else 0.0)
    }
    V.add(p[n - 1])
    val hook = Js.max(14 * px, tl * lerp(.02, .045, k))
    if (V.size > 3 && D(V[0], V[1]) < hook && (!mejorado || regresoBrusco(V[0], V[1], V[2]))) { V.removeAt(0); B.removeAt(0) }
    if (V.size > 3 && D(V[V.size - 1], V[V.size - 2]) < hook && (!mejorado || regresoBrusco(V[V.size - 1], V[V.size - 2], V[V.size - 3]))) { V.removeAt(V.size - 1); B.removeAt(B.size - 1) }
    val closed = D(V[0], V[V.size - 1]) < closeD && tl > 60 * px && V.size > 3
    if (closed) V.removeAt(V.size - 1)
    val sh = Reconocido(V, B, closed)
    if (mejorado) { esquinasRedondeadas(sh, tl); verticesSobrantes(sh, lineTol, linePx) }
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


/** #9: un gancho es un regreso brusco (> 120°) en la punta, no un remate legítimo. */
private fun regresoBrusco(punta: Pt, b: Pt, c: Pt): Boolean {
    val d1 = D(punta, b); val d2 = D(b, c); if (d1 == 0.0 || d2 == 0.0) return true
    val ux = (b.x - punta.x) / d1; val uy = (b.y - punta.y) / d1; val vx = (c.x - b.x) / d2; val vy = (c.y - b.y) / d2
    return ux * vx + uy * vy < -.5
}

/** Desviación máxima de los puntos respecto a la cuerda. */
private fun desvRecta(sub: List<Pt>): Double {
    val a = sub[0]; val b = sub[sub.size - 1]; val c = D(a, b).let { if (it == 0.0) 1e-9 else it }
    return sub.maxOf { abs((it.x - a.x) * -(b.y - a.y) + (it.y - a.y) * (b.x - a.x)) / c }
}

/** Círculo por los extremos y el punto medio (por longitud); desviación radial máxima, o null si es casi recto. */
private fun desvArco(sub: List<Pt>): Double? {
    val a = sub[0]; val b = sub[sub.size - 1]; val m = atLen(sub, pathLen(sub) / 2)
    val d = 2 * (a.x * (m.y - b.y) + m.x * (b.y - a.y) + b.x * (a.y - m.y)); if (abs(d) < 1e-12) return null
    val a2 = a.x * a.x + a.y * a.y; val m2 = m.x * m.x + m.y * m.y; val b2 = b.x * b.x + b.y * b.y
    val C = Pt((a2 * (m.y - b.y) + m2 * (b.y - a.y) + b2 * (a.y - m.y)) / d, (a2 * (b.x - m.x) + m2 * (a.x - b.x) + b2 * (m.x - a.x)) / d)
    val R = D(C, a); if (!R.isFinite()) return null
    return sub.maxOf { abs(D(it, C) - R) }
}

/** #27: un arco necesita flecha clara y curvatura pareja; si no, es una recta dibujada un poco combada. */
private fun esArco(sub: List<Pt>, r: Flecha, lineTol: Double, linePx: Double): Boolean {
    if (abs(r.h) < Js.max(1.6 * lineTol * r.c, 2 * linePx)) return false
    val dv = desvArco(sub) ?: return false
    return dv <= .35 * abs(r.h)
}

/** #1: une tramos vecinos (de dos o tres en dos o tres) si juntos se ajustan a una sola recta o a un solo arco. */
private fun fusionarTramos(p: List<Pt>, idx: MutableList<Int>, lineTol: Double, linePx: Double) {
    var cambio = true
    while (cambio && idx.size > 2) {
        cambio = false
        loop@ for (w in 2..3) for (j in 0..idx.size - 1 - w) {
            val a = idx[j]; val c = idx[j + w]
            if (c - a < 2) continue
            val todo = p.subList(a, c + 1); val ch = D(todo[0], todo[todo.size - 1])
            val recta = w == 2 && desvRecta(todo) <= Js.max(lineTol * ch, linePx)
            var arco = false
            if (!recta) {
                val rt = bulgeOf(todo)
                if (abs(rt.h) >= Js.max(lineTol * rt.c, linePx) && abs(rt.bu) < 1.2) { // a lo más ~200°
                    val dv = desvArco(todo); arco = dv != null && dv <= Js.max(.5 * lineTol * ch, linePx)
                }
            }
            if (recta || arco) { for (k in 1 until w) idx.removeAt(j + 1); cambio = true; break@loop }
        }
    }
}

/** Quita vértices que no hacen esquina: el punto queda sobre la recta de sus vecinos (también en el cierre). */
private fun verticesSobrantes(sh: Reconocido, lineTol: Double, linePx: Double) {
    var cambio = true
    while (cambio && sh.pts.size > (if (sh.closed) 3 else 2)) {
        cambio = false; val n = sh.pts.size
        for (k in (if (sh.closed) 0 else 1) until (if (sh.closed) n else n - 1)) {
            val ip = (k - 1 + n) % n
            if (Js.o0(sh.bulge.getOrNull(ip)) != 0.0 || Js.o0(sh.bulge.getOrNull(k)) != 0.0) continue
            val a = sh.pts[ip]; val b = sh.pts[k]; val c = sh.pts[(k + 1) % n]; val ch = D(a, c); if (ch == 0.0) continue
            val dv = abs((b.x - a.x) * -(c.y - a.y) + (b.y - a.y) * (c.x - a.x)) / ch
            val dentro = ((b.x - a.x) * (c.x - a.x) + (b.y - a.y) * (c.y - a.y)) / (ch * ch)
            if (dv <= Js.max(lineTol * ch, linePx) && dentro > 0 && dentro < 1) {
                sh.pts.removeAt(k); if (k < sh.bulge.size) sh.bulge.removeAt(k); cambio = true; break
            }
        }
    }
}

/** Un arco corto entre dos rectas es una esquina dibujada despacio: se vuelve esquina. */
private fun esquinasRedondeadas(sh: Reconocido, tl: Double) {
    var cambio = true
    while (cambio) {
        cambio = false; val n = sh.pts.size; val m = if (sh.closed) n else n - 1
        if (n < 3) return
        for (i in 0 until m) {
            if (Js.o0(sh.bulge.getOrNull(i)) == 0.0) continue
            if (!sh.closed && (i == 0 || i == m - 1)) continue
            val ip = (i - 1 + m) % m; val inx = (i + 1) % m
            if (Js.o0(sh.bulge.getOrNull(ip)) != 0.0 || Js.o0(sh.bulge.getOrNull(inx)) != 0.0) continue
            val a = sh.pts[i]; val b = sh.pts[(i + 1) % n]; val c = D(a, b)
            val l1 = D(sh.pts[ip], a); val l2 = D(b, sh.pts[(i + 2) % n])
            if (c > .12 * tl || c > .35 * Js.min(l1, l2)) continue
            val p0 = sh.pts[ip]; val r = Pt(a.x - p0.x, a.y - p0.y); val q0 = sh.pts[(i + 2) % n]; val s2 = Pt(b.x - q0.x, b.y - q0.y)
            val X = interLines(p0, r, q0, s2) ?: continue
            if (D(X, a) > 1.5 * c || D(X, b) > 1.5 * c) continue
            sh.pts[i] = X; sh.pts.removeAt((i + 1) % n); sh.bulge.removeAt(i)
            if ((i + 1) % n == 0) { /* se quitó el primer punto de un cerrado */ }
            cambio = true; break
        }
    }
}

/** 2.14: trazo a mano alzada (corrección en 0 %): la línea como se dibujó, sin el temblor fino. */
fun manoAlzada(raw: List<Pt>, tl: Double, px: Double): Reconocido {
    // 2.15: más fino (0.75 px): la línea se pinta continua y suavizada, así que los puntos no se notan
    val V = simplificar(raw, .75 * px).toMutableList()
    var closed = false
    if (V.size > 3 && D(V[0], V[V.size - 1]) < Js.max(18 * px, tl * .04) && tl > 60 * px) { V.removeAt(V.size - 1); closed = true }
    if (V.size < 2) return Reconocido(mutableListOf(raw[0], raw[raw.size - 1]), mutableListOf(0.0), false)
    return Reconocido(V, MutableList(if (closed) V.size else V.size - 1) { 0.0 }, closed).also { it.libre = V.size > 2 }
}

/** Douglas-Peucker: quita los puntos que se apartan menos de [tol] de la recta entre sus vecinos que se quedan. */
fun simplificar(p: List<Pt>, tol: Double): List<Pt> {
    if (p.size < 3) return p.toList()
    val queda = BooleanArray(p.size); queda[0] = true; queda[p.size - 1] = true
    val pila = ArrayDeque<IntArray>(); pila.add(intArrayOf(0, p.size - 1))
    while (pila.isNotEmpty()) {
        val (a, b) = pila.removeLast().let { it[0] to it[1] }
        if (b - a < 2) continue
        val A = p[a]; val B = p[b]; val L = D(A, B)
        var mi = -1; var md = tol
        for (i in a + 1 until b) {
            val q = p[i]
            val d = if (L < 1e-12) D(q, A) else abs((q.x - A.x) * (B.y - A.y) - (q.y - A.y) * (B.x - A.x)) / L
            if (d > md) { md = d; mi = i }
        }
        if (mi >= 0) { queda[mi] = true; pila.add(intArrayOf(a, mi)); pila.add(intArrayOf(mi, b)) }
    }
    return p.filterIndexed { i, _ -> queda[i] }
}
