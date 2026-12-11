package trazario.core

import trazario.core.Simbolos.C
import trazario.core.Simbolos.L
import trazario.core.Simbolos.T
import trazario.core.Simbolos.Trazo

/**
 * 2.19 (Rafael: «un sistema fácil de escaleras… que pueda hacer muchos tipos y dimensiones pero extremadamente fácil de
 * editar… si debajo de la escalera se usa, que pueda poner un baño, bodega, cava… y señalarlo súper fácil»).
 *
 * Una escalera es un mueble (se pone, se mueve, se gira, se duplica y se exporta igual) con clave `esc_<tipo>` o
 * `esc_<tipo>_izq` (en espejo). Lo propio de la escalera va en campos del elemento:
 * - [Elemento.ancho] × [Elemento.fondo]: lo que ocupa en planta (local x, local y). Arranca abajo (y = +fondo/2) y sube
 *   hacia y = −fondo/2.
 * - [Elemento.valor]: altura a salvar, de piso a piso (0 = [ALTURA]).
 * - [Elemento.x2]: número de peraltes (0 = el que da peraltes de hasta 18 cm).
 * - [Elemento.y2]: ancho de cada tramo en L y en U (0 = el que cabe).
 * - [Elemento.texto]: qué hay debajo ("" nada, "bodega", "baño", "cava", "closet", "lavado"…).
 * En el plano se ve como se dibuja en México: huellas, flecha con «SUBE» desde el arranque, línea de corte a ~1.10 m
 * y lo de arriba del corte en discontinua; lo de debajo, rayado en discontinua con su nombre.
 */
object Escaleras {
    const val ALTURA = 2.62
    const val PERALTE_MAX = .18
    /** Altura del plano de corte de la planta. */
    const val CORTE = 1.10
    /** Altura libre mínima para usar el espacio de abajo. */
    const val LIBRE = 1.10

    val TIPOS = listOf("esc_recta" to "recta", "esc_l" to "en L", "esc_u" to "en U", "esc_caracol" to "caracol")
    val USOS = listOf("" to "Nada", "bodega" to "Bodega", "baño" to "Medio baño", "cava" to "Cava", "closet" to "Clóset", "lavado" to "Lavado", "alacena" to "Alacena")
    fun nombreUso(u: String) = USOS.firstOrNull { it.first == u }?.second ?: u.replaceFirstChar { it.uppercase() }

    fun es(clave: String) = clave.startsWith("esc_")
    fun tipo(clave: String) = clave.removeSuffix("_izq")
    fun espejo(clave: String) = clave.endsWith("_izq")
    fun volteada(clave: String) = if (espejo(clave)) tipo(clave) else "${tipo(clave)}_izq"

    /** Medidas de inicio (ancho × fondo) de cada tipo, para 2.62 m con peraltes de 17.5 cm y huellas de 28 cm. */
    fun medidas(tipo: String): Pair<Double, Double> = when (tipo) {
        "esc_l" -> 2.68 to 2.96
        "esc_u" -> 2.10 to 2.96
        "esc_caracol" -> 1.80 to 1.80
        else -> 1.00 to 3.92
    }

    class Info(val tipo: String, val peraltes: Int, val peralte: Double, val huellas: List<Double>, val tramo: Double, val altura: Double) {
        val huella get() = huellas.minOrNull() ?: 0.0
        /** Regla de Blondel: 2 peraltes + 1 huella entre 61 y 65 cm. */
        val comoda get() = if (tipo == "esc_caracol") huella >= .20 && peralte <= .20 else huellas.all { h -> val b = 2 * peralte + h; b >= .60 && b <= .66 } && peralte <= PERALTE_MAX + 1e-9 && huella >= .25 - 1e-9
    }

    fun altura(e: Elemento) = e.valor.takeIf { it > 0 } ?: ALTURA
    fun peraltes(e: Elemento) = e.x2.toInt().takeIf { it >= 2 } ?: Math.ceil(altura(e) / PERALTE_MAX - 1e-9).toInt().coerceAtLeast(2)
    fun tramo(e: Elemento): Double {
        val w = e.ancho; val f = e.fondo
        return when (tipo(e.clave)) {
            "esc_l" -> (e.y2.takeIf { it > 0 } ?: Js.min(1.0, Js.min(w, f) / 2)).coerceIn(.3, Js.min(w, f) - .2)
            "esc_u" -> (e.y2.takeIf { it > 0 } ?: Js.min(1.2, (w - .10) / 2)).coerceIn(.3, Js.max(.3, w / 2))
            "esc_caracol" -> Js.min(w, f) / 2
            else -> w
        }
    }

    fun info(e: Elemento): Info {
        val n = peraltes(e); val H = altura(e); val p = H / n; val a = tramo(e); val w = e.ancho; val f = e.fondo
        val hs = when (tipo(e.clave)) {
            "esc_l" -> { val (t1, t2) = reparto(n - 2, f - a, w - a); listOf((f - a) / t1, (w - a) / t2) }
            "esc_u" -> { val t1 = Math.ceil((n - 2) / 2.0).toInt().coerceAtLeast(1); listOf((f - a) / t1) }
            "esc_caracol" -> { val R = Js.min(w, f) / 2; val tot = Js.min(360.0, (n - 1) * 30.0) * Math.PI / 180; listOf(R * .6 * tot / (n - 1)) }
            else -> listOf(f / (n - 1).coerceAtLeast(1))
        }
        return Info(tipo(e.clave), n, p, hs, a, H)
    }

    /** Cuántas huellas van en cada tramo de una L (proporcional a su largo; al menos una en cada uno). */
    private fun reparto(T: Int, L1: Double, L2: Double): Pair<Int, Int> {
        val t = T.coerceAtLeast(2); val t1 = Math.round(t * L1 / Js.max(1e-9, L1 + L2)).toInt().coerceIn(1, t - 1)
        return t1 to (t - t1)
    }

    /** Texto de la barra de lo elegido: «Escalera en L · 15 peraltes de 17.5 cm · huella 28 cm · bodega debajo». */
    fun texto(e: Elemento): String {
        val i = info(e)
        val hs = i.huellas.map { Js.toFixed(it * 100, 0) }.distinct().joinToString("/")
        val nombre = "Escalera " + (TIPOS.firstOrNull { it.first == i.tipo }?.second ?: "")
        return "$nombre · ${i.peraltes} peraltes de ${Js.toFixed(i.peralte * 100, 1)} cm · huella $hs cm" +
            (if (!i.comoda) " · incómoda" else "") + (if (e.texto.isNotEmpty()) " · ${nombreUso(e.texto).lowercase()} debajo" else "")
    }

    // ---------- dibujo ----------
    private fun ln(a: Pt, b: Pt) = L(listOf(a, b))
    /** Línea discontinua (lo que queda arriba del corte o lo que está debajo): trazos de 10 cm cada 16 cm. */
    private fun rayada(a: Pt, b: Pt, out: MutableList<Trazo>, paso: Double = .16, raya: Double = .10) {
        val d = D(a, b); if (d < 1e-6) return
        val ux = (b.x - a.x) / d; val uy = (b.y - a.y) / d
        var s = 0.0
        while (s < d - 1e-6) { val e = Js.min(d, s + raya); out.add(ln(Pt(a.x + ux * s, a.y + uy * s), Pt(a.x + ux * e, a.y + uy * e))); s += paso }
    }
    private fun linea(a: Pt, b: Pt, arriba: Boolean, out: MutableList<Trazo>) { if (arriba) rayada(a, b, out) else out.add(ln(a, b)) }
    private fun flecha(P: List<Pt>, kCorte: Double, out: MutableList<Trazo>) {
        // P: el recorrido (centro de los tramos). Antes del corte, continua; después, discontinua; punta al final.
        if (P.size < 2) return
        var acum = 0.0; val tot = (1 until P.size).sumOf { D(P[it - 1], P[it]) }; val cut = tot * kCorte
        for (i in 1 until P.size) { val a = P[i - 1]; val b = P[i]; val d = D(a, b); if (d < 1e-9) continue
            if (acum + d <= cut) out.add(ln(a, b))
            else if (acum >= cut) rayada(a, b, out, .12, .07)
            else { val t = (cut - acum) / d; val m = Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t); out.add(ln(a, m)); rayada(m, b, out, .12, .07) }
            acum += d }
        out.add(C(P[0], .045))
        val b = P.last(); val a = P[P.size - 2]; val d = D(a, b).let { if (it < 1e-9) 1.0 else it }
        val ux = (b.x - a.x) / d; val uy = (b.y - a.y) / d; val s = .12
        out.add(L(listOf(Pt(b.x - ux * s - uy * s * .5, b.y - uy * s + ux * s * .5), b, Pt(b.x - ux * s + uy * s * .5, b.y - uy * s - ux * s * .5))))
    }
    /** Línea de corte en zigzag que atraviesa el tramo, de [a] a [b]. */
    private fun corte(a: Pt, b: Pt, out: MutableList<Trazo>) {
        val m = Pt((a.x + b.x) / 2, (a.y + b.y) / 2); val d = D(a, b).let { if (it < 1e-9) 1.0 else it }
        val ux = (b.x - a.x) / d; val uy = (b.y - a.y) / d; val z = .07
        out.add(L(listOf(Pt(a.x - ux * .08, a.y - uy * .08), Pt(m.x - ux * z, m.y - uy * z), Pt(m.x - ux * z * .3 - uy * z * 1.6, m.y - uy * z * .3 + ux * z * 1.6),
            Pt(m.x + ux * z * .3 + uy * z * 1.6, m.y + uy * z * .3 - ux * z * 1.6), Pt(m.x + ux * z, m.y + uy * z), Pt(b.x + ux * .08, b.y + uy * .08))))
    }
    /** El espacio de abajo: contorno en discontinua, rayitas diagonales suaves y su nombre. */
    private fun debajo(x0: Double, y0: Double, x1: Double, y1: Double, uso: String, out: MutableList<Trazo>) {
        if (uso.isEmpty()) return
        val a = Js.min(x0, x1) + .06; val b = Js.max(x0, x1) - .06; val c = Js.min(y0, y1) + .06; val d = Js.max(y0, y1) - .06
        if (b - a < .15 || d - c < .15) return
        rayada(Pt(a, c), Pt(b, c), out, .10, .05); rayada(Pt(b, c), Pt(b, d), out, .10, .05); rayada(Pt(b, d), Pt(a, d), out, .10, .05); rayada(Pt(a, d), Pt(a, c), out, .10, .05)
        val h = Js.min(.16, Js.min(b - a, d - c) * .22)
        out.add(T(Pt((a + b) / 2, (c + d) / 2), nombreUso(uso), h))
    }

    fun trazos(e: Elemento): List<Trazo> {
        val out = ArrayList<Trazo>()
        val i = info(e); val w = e.ancho; val f = e.fondo; val n = i.peraltes; val p = i.peralte; val a = i.tramo
        val kc = Math.ceil(CORTE / p - 1e-9).toInt()           // peraltes debajo del plano de corte
        val ku = Math.ceil((LIBRE + .15) / p - 1e-9).toInt()    // desde aquí hay altura libre debajo (con 15 cm de losa)
        when (i.tipo) {
            "esc_l" -> {
                val (t1, t2) = reparto(n - 2, f - a, w - a); val h1 = (f - a) / t1; val h2 = (w - a) / t2
                val x0 = -w / 2; val xa = -w / 2 + a; val yt = -f / 2; val ya = -f / 2 + a
                out.add(L(listOf(Pt(x0, f / 2), Pt(xa, f / 2), Pt(xa, ya), Pt(w / 2, ya), Pt(w / 2, yt), Pt(x0, yt)), true))
                for (k in 1 until t1) { val y = f / 2 - k * h1; linea(Pt(x0, y), Pt(xa, y), k > kc, out) }
                linea(Pt(x0, ya), Pt(xa, ya), t1 > kc, out)                      // llegada al descanso
                linea(Pt(xa, yt), Pt(xa, ya), t1 + 1 > kc, out)                  // salida del descanso
                for (k in 1 until t2) { val x = xa + k * h2; linea(Pt(x, yt), Pt(x, ya), t1 + 1 + k > kc, out) }
                if (kc < t1) corte(Pt(x0, f / 2 - kc * h1 - .05), Pt(xa, f / 2 - kc * h1 + .05), out)
                else if (kc - t1 - 1 in 0 until t2) { val x = xa + (kc - t1 - 1) * h2 + h2 / 2; corte(Pt(x - .05, yt), Pt(x + .05, ya), out) }
                val cx = (x0 + xa) / 2; val cy = (yt + ya) / 2
                val ruta = listOf(Pt(cx, f / 2 - h1 / 2), Pt(cx, cy), Pt(w / 2 - h2 / 2, cy))
                flecha(ruta, kCorte(kc, n), out)
                out.add(T(Pt(cx, f / 2 + .12), "SUBE", .09))
                // debajo: el tramo de arriba (y el descanso) ya tienen altura libre
                if (ku <= t1 + 1) debajo(if (ku <= t1) x0 else xa, yt, w / 2, ya, e.texto, out)
                if (kc in t1..t1 + 1 && kc - t1 - 1 !in 0 until t2) corte(Pt(x0, ya + h1 / 2 + .05), Pt(xa, ya + h1 / 2 - .05), out)
            }
            "esc_u" -> {
                val t1 = Math.ceil((n - 2) / 2.0).toInt().coerceAtLeast(1); val t2 = (n - 2 - t1).coerceAtLeast(1)
                val L1 = f - a; val h1 = L1 / t1; val h2 = h1
                val x0 = -w / 2; val xa = -w / 2 + a; val xb = w / 2 - a; val yt = -f / 2; val ya = -f / 2 + a
                out.add(L(listOf(Pt(x0, f / 2), Pt(w / 2, f / 2), Pt(w / 2, yt), Pt(x0, yt)), true))
                out.add(ln(Pt(xa, f / 2), Pt(xa, ya))); if (xb - xa > .01) out.add(ln(Pt(xb, f / 2), Pt(xb, ya)))
                for (k in 1 until t1) { val y = f / 2 - k * h1; linea(Pt(x0, y), Pt(xa, y), k > kc, out) }
                val y2 = f / 2 - t2 * h2   // salida del descanso hacia el segundo tramo
                linea(Pt(x0, ya), Pt(xa, ya), t1 > kc, out); linea(Pt(xb, y2), Pt(w / 2, y2), t1 + 1 > kc, out)
                for (k in 1 until t2) { val y = y2 + k * h2; linea(Pt(xb, y), Pt(w / 2, y), t1 + 1 + k > kc, out) }
                if (kc < t1) corte(Pt(x0, f / 2 - kc * h1 - .05), Pt(xa, f / 2 - kc * h1 + .05), out)
                else if (kc <= t1 + 1) corte(Pt(x0, ya + h1 / 2 + .05), Pt(xa, ya + h1 / 2 - .05), out)
                val c1 = (x0 + xa) / 2; val c2 = (xb + w / 2) / 2; val cy = (yt + ya) / 2
                flecha(listOf(Pt(c1, f / 2 - h1 / 2), Pt(c1, cy), Pt(c2, cy), Pt(c2, f / 2 - h2 / 2)), kCorte(kc, n), out)
                out.add(T(Pt(c1, f / 2 + .12), "SUBE", .09))
                // debajo: el segundo tramo va por encima de la altura libre
                debajo(xb, y2, w / 2, f / 2, e.texto, out)
            }
            "esc_caracol" -> {
                val R = Js.min(w, f) / 2; val r0 = Js.max(.06, R * .1); val tn = n - 1
                val tot = Js.min(360.0, tn * 30.0) * Math.PI / 180; val paso = tot / tn
                val g0 = Math.PI / 2  // arranca abajo (y hacia abajo es +)
                out.add(C(Pt(0.0, 0.0), R)); out.add(C(Pt(0.0, 0.0), r0))
                for (k in 0..tn) { val g = g0 - k * paso; linea(Pt(r0 * Js.cos(g), r0 * Js.sin(g)), Pt(R * Js.cos(g), R * Js.sin(g)), k > kc, out) }
                val rm = (R + r0) / 2
                val ruta = (0..24).map { val g = g0 - paso / 2 - (tot - paso) * it / 24; Pt(rm * Js.cos(g), rm * Js.sin(g)) }
                flecha(ruta, kCorte(kc, n), out)
                if (kc < tn) { val g = g0 - (kc + .5) * paso; corte(Pt(r0 * Js.cos(g), r0 * Js.sin(g)), Pt(R * Js.cos(g), R * Js.sin(g)), out) }
                out.add(T(Pt(0.0, R + .14), "SUBE", .09))
                if (e.texto.isNotEmpty() && ku < tn) { val g = g0 - (ku + (tn - ku) / 2.0) * paso
                    out.add(T(Pt(rm * 1.05 * Js.cos(g), rm * 1.05 * Js.sin(g)), nombreUso(e.texto), Js.min(.14, R * .14))) }
            }
            else -> {
                val tn = n - 1; val h = f / tn; val x0 = -w / 2; val x1 = w / 2
                out.add(L(listOf(Pt(x0, f / 2), Pt(x1, f / 2), Pt(x1, -f / 2), Pt(x0, -f / 2)), true))
                for (k in 1 until tn) { val y = f / 2 - k * h; linea(Pt(x0, y), Pt(x1, y), k > kc, out) }
                if (kc < tn) corte(Pt(x0, f / 2 - kc * h - .06), Pt(x1, f / 2 - kc * h + .06), out)
                flecha(listOf(Pt(0.0, f / 2 - h / 2), Pt(0.0, -f / 2 + h / 2)), kCorte(kc, n), out)
                out.add(T(Pt(0.0, f / 2 + .12), "SUBE", .09))
                if (ku < tn) debajo(x0, -f / 2, x1, f / 2 - ku * h, e.texto, out)
            }
        }
        return if (espejo(e.clave)) out.map { voltear(it) } else out
    }
    /**
     * 2.21: cada huella como polígono local con la altura de su nivel, para cortes y fachadas (se ve maciza desde el
     * piso). La última llegada es el piso de arriba, no va.
     */
    fun peldanos(e: Elemento): List<Pair<List<Pt>, Double>> {
        val i = info(e); val w = e.ancho; val f = e.fondo; val n = i.peraltes; val p = i.peralte; val a = i.tramo
        val out = ArrayList<Pair<List<Pt>, Double>>()
        fun caja(x0: Double, y0: Double, x1: Double, y1: Double, k: Int) = out.add(listOf(Pt(x0, y0), Pt(x1, y0), Pt(x1, y1), Pt(x0, y1)) to k * p)
        val x0 = -w / 2
        when (i.tipo) {
            "esc_l" -> { val (t1, t2) = reparto(n - 2, f - a, w - a); val h1 = (f - a) / t1; val h2 = (w - a) / t2
                val xa = x0 + a; val yt = -f / 2; val ya = yt + a
                for (k in 0 until t1) caja(x0, f / 2 - (k + 1) * h1, xa, f / 2 - k * h1, k + 1)
                caja(x0, yt, xa, ya, t1 + 1)
                for (k in 0 until t2) caja(xa + k * h2, yt, xa + (k + 1) * h2, ya, t1 + 2 + k) }
            "esc_u" -> { val t1 = Math.ceil((n - 2) / 2.0).toInt().coerceAtLeast(1); val t2 = (n - 2 - t1).coerceAtLeast(1)
                val h = (f - a) / t1; val xa = x0 + a; val xb = w / 2 - a; val yt = -f / 2; val ya = yt + a; val y2 = f / 2 - t2 * h
                for (k in 0 until t1) caja(x0, f / 2 - (k + 1) * h, xa, f / 2 - k * h, k + 1)
                caja(x0, yt, w / 2, Js.max(ya, y2), t1 + 1)
                for (k in 0 until t2) caja(xb, y2 + k * h, w / 2, y2 + (k + 1) * h, t1 + 2 + k) }
            "esc_caracol" -> { val R = Js.min(w, f) / 2; val r0 = Js.max(.06, R * .1); val tn = n - 1
                val tot = Js.min(360.0, tn * 30.0) * Math.PI / 180; val paso = tot / tn; val g0 = Math.PI / 2
                for (k in 0 until tn) { val ga = g0 - k * paso; val gb = g0 - (k + 1) * paso; val gm = (ga + gb) / 2
                    out.add(listOf(Pt(r0 * Js.cos(ga), r0 * Js.sin(ga)), Pt(R * Js.cos(ga), R * Js.sin(ga)), Pt(R * Js.cos(gm), R * Js.sin(gm)),
                        Pt(R * Js.cos(gb), R * Js.sin(gb)), Pt(r0 * Js.cos(gb), r0 * Js.sin(gb))) to (k + 1) * p) } }
            else -> { val tn = n - 1; val h = f / tn
                for (k in 0 until tn) caja(x0, f / 2 - (k + 1) * h, w / 2, f / 2 - k * h, k + 1) }
        }
        return if (espejo(e.clave)) out.map { (P, z) -> P.map { Pt(-it.x, it.y) } to z } else out
    }
    private fun kCorte(kc: Int, n: Int) = (kc.toDouble() / Js.max(1.0, (n - 1).toDouble())).coerceIn(0.0, 1.0)
    private fun voltear(t: Trazo): Trazo = when (t) {
        is L -> L(t.p.map { Pt(-it.x, it.y) }, t.cerrada)
        is C -> C(Pt(-t.c.x, t.c.y), t.r)
        is T -> T(Pt(-t.p.x, t.p.y), t.t, t.h)
    }
}
