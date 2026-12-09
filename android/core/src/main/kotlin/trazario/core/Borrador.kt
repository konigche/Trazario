package trazario.core

import trazario.core.Js.abs

/** Un lado suelto con todo lo que lleva (para recortar y volver a armar trazos). */
class Lado(val a: Pt, val b: Pt, val bu: Double, val th: Double, val fixed: Boolean, val ref: String)

fun lados(s: Forma): List<Lado> = (0 until segN(s)).map { i -> val (a, b, bu) = segAB(s, i)
    Lado(a, b, bu, thAt(s, i), s.fixed.getOrElse(i) { false }, s.ref(i)) }

/** Tramo [t0, t1] del lado i (t como en pointAt: proporción del ángulo en arcos, de la longitud en rectas). */
fun subLado(s: Poli, i: Int, t0: Double, t1: Double): Triple<Pt, Pt, Double> {
    val (_, _, bu) = segAB(s, i)
    val p = pointAt(s, i, t0); val q = pointAt(s, i, t1)
    if (bu == 0.0) return Triple(p, q, 0.0)
    val th = 4 * Js.atan(abs(bu)) * (t1 - t0)
    return Triple(p, q, Js.sign(bu) * Math.tan(th / 4))
}

/** Arma un trazo abierto con una lista de lados consecutivos. */
fun formaDeLados(id: Int, seed: Double, L: List<Lado>, cara: Int): Forma =
    Forma(id, false, (listOf(L[0].a) + L.map { it.b }).toMutableList(), L.map { it.bu }.toMutableList(),
        L.map { it.th }.toMutableList(), L.map { it.fixed }.toMutableList(), seed, mutableListOf(), L.map { it.ref }.toMutableList(), cara)

/** Cruces de una polilínea densa con otra: puntos de intersección. */
private fun cruces(A: List<Pt>, B: List<Pt>, out: MutableList<Pt>) {
    for (i in 0 until A.size - 1) {
        val p = A[i]; val r = Pt(A[i + 1].x - p.x, A[i + 1].y - p.y)
        for (j in 0 until B.size - 1) {
            val q = B[j]; val s = Pt(B[j + 1].x - q.x, B[j + 1].y - q.y)
            val cr = r.x * s.y - r.y * s.x; if (abs(cr) < 1e-14) continue
            val t = ((q.x - p.x) * s.y - (q.y - p.y) * s.x) / cr; val u = ((q.x - p.x) * r.y - (q.y - p.y) * r.x) / cr
            if (t >= -1e-9 && t <= 1 + 1e-9 && u >= -1e-9 && u <= 1 + 1e-9) out.add(Pt(p.x + r.x * t, p.y + r.y * t))
        }
    }
}

/**
 * 2.6: el pedazo [t0, t1] del lado j de s donde cae w: entre los dos cruces más cercanos con otros trazos (o con lados no
 * vecinos del mismo), o el lado completo si no hay cruces. Es lo que quita la goma.
 */
fun tramo(s: Forma, j: Int, w: Pt, otras: List<Forma>): Pair<Double, Double> {
    val (a, b, bu) = segAB(s, j)
    val th = nearOnSeg(s, j, w).t
    val S = segPts(a, b, bu, .01)
    val X = ArrayList<Pt>()
    for (o in otras) {
        if (o === s) continue
        for (k in 0 until segN(o)) { val (oa, ob, obu) = segAB(o, k); cruces(S, segPts(oa, ob, obu, .01), X) }
        for (v in listOf(o.pts.first(), o.pts.last())) if (nearOnSeg(s, j, v).d < 1e-4) X.add(v)
    }
    // también los lados no vecinos del mismo trazo que lo cruzan
    val m = segN(s)
    for (k in 0 until m) { if (k == j || k == (j + 1) % m || k == (j - 1 + m) % m) continue
        val (oa, ob, obu) = segAB(s, k); cruces(S, segPts(oa, ob, obu, .01), X) }
    val ts = X.map { nearOnSeg(s, j, it).t }.filter { it > 1e-4 && it < 1 - 1e-4 }
    val t0 = ts.filter { it < th }.maxOrNull() ?: 0.0
    val t1 = ts.filter { it > th }.minOrNull() ?: 1.0
    return t0 to t1
}

/**
 * Borrar por partes (plan §6.2): quita del lado j de s el pedazo entre los dos cruces más cercanos
 * a w con otros trazos (o el lado completo si no hay cruces). Devuelve lo que queda: 0, 1 o 2 trazos abiertos.
 * Un cerrado queda como un solo trazo abierto que conserva sus esquinas; los extremos nuevos quedan sobre la línea original.
 */
fun recortar(s: Forma, j: Int, w: Pt, otras: List<Forma>, nuevoId: () -> Int): List<Forma> {
    val (t0, t1) = tramo(s, j, w, otras)
    val m = segN(s)
    val L = lados(s); val me = L[j]
    fun parte(u0: Double, u1: Double): Lado { val (p, q, b2) = subLado(s, j, u0, u1); return Lado(p, q, b2, me.th, false, me.ref) }
    val caraAntes = ladoInterior(s)
    val res = ArrayList<Lado>(); val res2 = ArrayList<Lado>()
    if (s.closed) {
        if (t1 < 1) res.add(parte(t1, 1.0))
        for (k in 1 until m) res.add(L[(j + k) % m])
        if (t0 > 0) res.add(parte(0.0, t0))
        val f = res.filter { D(it.a, it.b) > 1e-6 }
        return if (f.isEmpty()) emptyList() else listOf(formaDeLados(s.id, s.seed, f, caraAntes))
    }
    for (k in 0 until j) res.add(L[k]); if (t0 > 0) res.add(parte(0.0, t0))
    if (t1 < 1) res2.add(parte(t1, 1.0)); for (k in j + 1 until m) res2.add(L[k])
    val out = ArrayList<Forma>()
    val f1 = res.filter { D(it.a, it.b) > 1e-6 }; val f2 = res2.filter { D(it.a, it.b) > 1e-6 }
    if (f1.isNotEmpty()) out.add(formaDeLados(s.id, s.seed, f1, caraAntes))
    if (f2.isNotEmpty()) out.add(formaDeLados(if (out.isEmpty()) s.id else nuevoId(), if (out.isEmpty()) s.seed else s.seed + 13.7, f2, caraAntes))
    return out
}
