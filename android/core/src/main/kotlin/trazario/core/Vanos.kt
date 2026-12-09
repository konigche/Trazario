package trazario.core

import trazario.core.Js.abs

// Puertas, ventanas y vanos: geometría compartida por el dibujo, la selección y la exportación.

/**
 * Un vano ya ubicado en el mundo. Lado recto de a a b, dirección u y normal izquierda n.
 * El vano va de [d0] a [d1] (m desde a, sobre la línea dibujada) y atraviesa el muro de −[menos] a +[mas] sobre n.
 */
class VanoGeo(val s: Forma, val v: Vano, val a: Pt, val u: Pt, val n: Pt, val largo: Double, val d0: Double, val d1: Double, val mas: Double, val menos: Double) {
    val centro get() = (d0 + d1) / 2
    /** Punto a [d] m del inicio del lado y [k] m sobre la normal. */
    fun p(d: Double, k: Double) = Pt(a.x + u.x * d + n.x * k, a.y + u.y * d + n.y * k)
}

/** Geometría del vano [v] del trazo [s], con el vano corrido para que quepa en el lado; null si no cabe o el lado es curvo. */
fun vanoGeo(s: Forma, v: Vano, ej: DoubleArray = ejes(s)): VanoGeo? {
    if (v.lado < 0 || v.lado >= segN(s)) return null
    val (a, b, bu) = segAB(s, v.lado); if (bu != 0.0) return null
    val L = D(a, b); if (L < 1e-6 || v.ancho > L + 1e-9) return null
    val u = Pt((b.x - a.x) / L, (b.y - a.y) / L); val n = Pt(-u.y, u.x)
    val c = Js.min(Js.max(v.d, v.ancho / 2), L - v.ancho / 2)
    val (mas, menos) = alcance(s, v.lado, ej)
    return VanoGeo(s, v, a, u, n, L, c - v.ancho / 2, c + v.ancho / 2, mas, menos)
}

/** Un vano visto en el mundo (para volver a ubicarlo cuando el trazo cambia de lados). */
class VanoMundo(val dueno: Int, val v: Vano, val c: Pt, val u: Pt)

fun vanosEnMundo(shapes: List<Forma>): List<VanoMundo> {
    val r = ArrayList<VanoMundo>()
    for (s in shapes) for (v in s.vanos) { val g = vanoGeo(s, v) ?: continue; r.add(VanoMundo(s.id, v, g.p(g.centro, 0.0), g.u)) }
    return r
}

/**
 * Vuelve a poner los vanos en los trazos después de partir, soldar o quitar vértices: cada vano va al lado recto
 * paralelo que pasa por su centro (primero en su mismo trazo). Si ya no hay muro ahí (se borró), el vano se quita.
 */
fun reubicarVanos(antes: List<VanoMundo>, shapes: List<Forma>) {
    if (antes.isEmpty()) return
    for (s in shapes) s.vanos = mutableListOf()
    for (vm in antes) {
        var mejor: Triple<Forma, Int, Double>? = null; var bd = .02
        for (s in shapes.sortedBy { if (it.id == vm.dueno) 0 else 1 }) for (j in 0 until segN(s)) {
            val (a, b, bu) = segAB(s, j); if (bu != 0.0) continue
            val L = D(a, b); if (L < vm.v.ancho - 1e-9) continue
            val ux = (b.x - a.x) / L; val uy = (b.y - a.y) / L
            if (abs(ux * vm.u.y - uy * vm.u.x) > .02) continue
            val t = (vm.c.x - a.x) * ux + (vm.c.y - a.y) * uy
            if (t < -1e-6 || t > L + 1e-6) continue
            val dist = abs((vm.c.x - a.x) * -uy + (vm.c.y - a.y) * ux)
            if (dist < bd) { bd = dist; mejor = Triple(s, j, t) }
        }
        val (s, j, t) = mejor ?: continue
        val (a, b) = segAB(s, j); val L = D(a, b)
        val mismo = (b.x - a.x) / L * vm.u.x + (b.y - a.y) / L * vm.u.y > 0
        // si el lado quedó al revés, la normal izquierda y el inicio se invierten
        s.vanos.add(if (mismo) vm.v.copy(lado = j, d = t) else vm.v.copy(lado = j, d = t, abre = -vm.v.abre, mano = -vm.v.mano))
    }
}

/** Nombre sugerido para un local: si ya hay uno igual, se numera (Recámara 2). */
fun nombreLibre(base: String, shapes: List<Forma>, propio: Forma?): String {
    val usados = shapes.filter { it !== propio }.map { it.nombre }.toSet()
    if (base !in usados && usados.none { it.startsWith("$base ") && it.removePrefix("$base ").toIntOrNull() != null }) return base
    var k = 2; while ("$base $k" in usados) k++
    return "$base $k"
}
