package trazario.core

import trazario.core.Js.abs

// Muros con línea de referencia (interior, eje o exterior), como en ArchiCAD.
//
// Convención: la normal "izquierda" de un lado a→b es n = (−uy, ux) (la que usa offsetPoly).
// Las caras de un lado están a distancias c ± t/2 sobre n, con c = 0 (eje), −s·t/2 (interior) o +s·t/2 (exterior),
// donde s = +1 si "adentro" está hacia +n y −1 si está hacia −n.

/** Hacia qué lado de la normal izquierda está "adentro": +1, −1 o 0 si no se puede saber (línea recta suelta). */
fun ladoInterior(s: Forma): Int {
    if (s.closed) { val a = areaOf(dense(s, .05)); return if (a > 0) 1 else if (a < 0) -1 else 0 }
    if (s.cara != 0) return s.cara
    // trazo abierto: hacia dónde gira (área del polígono que cierra la cuerda)
    val P = dense(s, .05); if (P.size < 3) return 0
    val a = areaOf(P); val L = pathLen(P)
    return if (abs(a) > .02 * L * L) (if (a > 0) 1 else -1) else 0
}

/** Desplazamiento del eje del muro respecto a la línea dibujada, por lado (en unidades de la normal izquierda). */
fun ejes(s: Forma): DoubleArray {
    val m = segN(s); val o = DoubleArray(m)
    if (s.refs.all { it == "c" } && s.desfs.all { it == 0.0 } && s.usos.none { it == "barra" }) return o
    val si = ladoInterior(s)
    for (i in 0 until m) { val t = thAt(s, i)
        // 2.18: una barra empieza a [desf] de la línea dibujada y crece hacia adentro (con desfase negativo, hacia afuera)
        o[i] = if (s.uso(i) == "barra") (if (si == 0) 1 else si) * (s.desf(i) + t / 2)
            else when (s.ref(i)) { "i" -> -si * t / 2; "e" -> si * t / 2; else -> 0.0 } }
    return o
}

/**
 * Cara del muro hacia side = ±1 (sobre la normal izquierda). Con todo en eje y [corregirArcos] = false
 * es exactamente offsetPoly de la web.
 */
fun cara(s: Forma, side: Int, corregirArcos: Boolean): Poli {
    val c = ejes(s); val m = segN(s)
    // 2.18.1: la barra no es muro: sus caras se quedan sobre la línea dibujada (grosor cero), así el muro vecino
    // termina a escuadra contra ella en vez de hacer inglete a 45°; la barra se pinta aparte (Plano.barraContorno)
    val d = DoubleArray(m) { if (s.uso(it) == "barra") 0.0 else c[it] + side * thAt(s, it) / 2 }
    val P = offsetPolyD(s, d)
    if (corregirArcos) corregirBulges(s, P)
    return P
}

/** Eje real del muro (centro entre las dos caras). */
fun ejeReal(s: Forma, corregirArcos: Boolean): Poli {
    val c = ejes(s); if (c.all { it == 0.0 }) return Poli(s.pts.toMutableList(), MutableList(segN(s)) { Js.o0(s.bulge.getOrNull(it)) }, s.closed)
    val P = offsetPolyD(s, c); if (corregirArcos) corregirBulges(s, P); return P
}

/**
 * Bug #18: la cara de un muro curvo conservaba el bulge del eje aunque sus extremos se movieron
 * por la intersección con los lados vecinos. Se recalcula con el ángulo real visto desde el centro del arco.
 */
fun corregirBulges(s: Poli, cara: Poli) {
    val m = segN(s)
    for (i in 0 until m) {
        val (a, b, bu) = segAB(s, i); if (bu == 0.0) continue
        val k = arcInfo(a, b, bu)
        val p = cara.pts[i]; val q = cara.pts[(i + 1) % cara.pts.size]
        var g = Js.atan2(q.y - k.C.y, q.x - k.C.x) - Js.atan2(p.y - k.C.y, p.x - k.C.x)
        // mismo sentido y vuelta que el arco original
        while (g - k.sw > Math.PI) g -= 2 * Math.PI
        while (g - k.sw < -Math.PI) g += 2 * Math.PI
        val th = abs(g)
        cara.bulge[i] = Js.sign(bu) * Math.tan(th / 4)
    }
}

/** 2.18.1: todos los lados del trazo son barra (no se pinta como muro). */
fun soloBarras(s: Forma): Boolean { val m = segN(s); return m > 0 && (0 until m).all { s.uso(it) == "barra" } }

/** Distancia (en la normal izquierda del lado j) que ocupa el muro hacia +n y hacia −n desde la línea dibujada. */
fun alcance(s: Forma, j: Int, c: DoubleArray = ejes(s)): Pair<Double, Double> {
    val t = thAt(s, j); val e = c.getOrElse(j) { 0.0 }
    return Js.max(0.0, e + t / 2) to Js.max(0.0, -(e - t / 2))
}
