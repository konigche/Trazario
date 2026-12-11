package trazario.core

/**
 * 2.17: corte y fachada a partir de la planta. Es una base para dibujar encima (todo queda editable en su hoja):
 * - **Corte:** los muros que cruza la línea de corte, con su grosor y achurado; sus puertas y ventanas abiertas; la losa;
 *   y los muros de más allá vistos de frente, con sus aristas y vanos.
 * - **Fachada:** lo que se ve de la casa desde un lado (abajo, arriba, izquierda o derecha del plano): cada cara de muro
 *   visible con su altura, sus aristas y sus puertas y ventanas.
 *
 * Cómo se calcula lo que se ve: desde la línea (de corte o de vista) salen rayos cada 2 cm hacia donde se mira; cada uno
 * se queda con la primera cara de muro que toca. Los tramos seguidos sobre la misma cara forman un paño; donde cambia de
 * paño va una arista. Unidades en metros; en la hoja, la altura va hacia arriba (y negativa), el piso en y = 0.
 */
object Proyeccion {
    /** Alturas cuando la planta no las dice (m). Sin confirmar con Rafael. */
    const val ALTURA = 2.50
    const val LOSA = .12
    /** 2.18.1: firme del piso en el corte (10 cm bajo el nivel de piso ±0.00). */
    const val FIRME = .10
    const val DINTEL = 2.10
    const val ALFEIZAR = .90
    private const val PASO = .02

    class Resultado(val shapes: MutableList<Forma>, val elems: MutableList<Elemento>, val nextId: Int, val ancho: Double)

    /** Las fachadas que se pueden pedir: nombre → hacia dónde se mira en la planta (y hacia abajo). */
    val VISTAS = linkedMapOf("principal" to Pt(0.0, -1.0), "posterior" to Pt(0.0, 1.0), "izquierda" to Pt(1.0, 0.0), "derecha" to Pt(-1.0, 0.0))

    /** De qué lado se mira según el nombre de la hoja («Fachada posterior», «Fachada lateral derecha»…). */
    fun vistaDeNombre(nombre: String): String {
        val n = nombre.lowercase()
        return when { "posterior" in n -> "posterior"; "izquierd" in n -> "izquierda"; "derech" in n -> "derecha"; else -> "principal" }
    }

    private fun alturaDe(s: Forma) = if (s.altura > 0) s.altura else ALTURA
    /** 2.18: la altura del lado j (muro bajo, barra o una altura propia), o la del trazo. */
    private fun alturaLado(s: Forma, j: Int) = s.alt(j).takeIf { it > 0 } ?: Forma.alturaUso(s.uso(j)).takeIf { it > 0 } ?: alturaDe(s)

    /** Un pedazo recto de la cara de un muro. */
    private class Cara(val s: Forma, val lado: Int, val a: Pt, val b: Pt, val h: Double) {
        val d = Pt(b.x - a.x, b.y - a.y)
    }

    private fun caras(shapes: List<Forma>): List<Cara> {
        val R = ArrayList<Cara>()
        for (s in shapes) {
            if (s.ths.none { it > 0 } || s.pts.size < 2 || s.esObjeto) continue
            val h = alturaDe(s)
            for (lado in listOf(1, -1)) { val c = cara(s, lado, true)
                for (j in 0 until segN(c)) { val (a, b, bu) = segAB(c, j)
                    if (thAt(s, j) <= 0) continue
                    // 2.18: muro bajo, barra o un lado con su altura propia
                    val hj = s.alt(j).takeIf { it > 0 } ?: Forma.alturaUso(s.uso(j)).takeIf { it > 0 } ?: h
                    if (bu == 0.0) R.add(Cara(s, j, a, b, hj))
                    else { val P = segPts(a, b, bu, .05); for (k in 1 until P.size) R.add(Cara(s, j, P[k - 1], P[k], hj)) } } }
        }
        return R
    }

    private fun cruz(a: Pt, b: Pt) = a.x * b.y - a.y * b.x

    /** Distancia por el rayo O + n·t hasta el segmento a–b, o null. */
    private fun rayo(O: Pt, n: Pt, a: Pt, b: Pt): Double? {
        val d = Pt(b.x - a.x, b.y - a.y); val den = cruz(n, d)
        if (Js.abs(den) < 1e-12) return null
        val w = Pt(a.x - O.x, a.y - O.y)
        val t = cruz(w, d) / den; val s = cruz(w, n) / den
        return if (t > 1e-4 && s >= -1e-9 && s <= 1 + 1e-9) t else null
    }

    /** Qué ve cada rayo: la cara, a qué distancia y el punto. */
    private class Vista(val cara: Cara, val t: Double, val p: Pt)

    private fun ver(O: Pt, n: Pt, C: List<Cara>): Vista? {
        var mejor: Vista? = null
        for (c in C) { val t = rayo(O, n, c.a, c.b) ?: continue; if (mejor == null || t < mejor.t) mejor = Vista(c, t, Pt(O.x + n.x * t, O.y + n.y * t)) }
        return mejor
    }

    /** Mismo paño: caras paralelas sobre la misma recta (dos trazos alineados no hacen arista). */
    private fun mismoPano(a: Cara, b: Cara): Boolean {
        if (a === b) return true
        // 2.21: los pedacitos de un mismo muro curvo son un solo paño (antes salía una arista cada 5 cm)
        if (a.s === b.s && a.lado == b.lado && Js.abs(a.h - b.h) < 1e-6 && (a.s.bulge.getOrNull(a.lado) ?: 0.0) != 0.0) return true
        val la = Js.hypot(a.d.x, a.d.y); val lb = Js.hypot(b.d.x, b.d.y); if (la < 1e-9 || lb < 1e-9) return false
        if (Js.abs(cruz(a.d, b.d)) / (la * lb) > 2e-3) return false
        return Js.abs(cruz(a.d, Pt(b.a.x - a.a.x, b.a.y - a.a.y))) / la < .01 && Js.abs(a.h - b.h) < 1e-6
    }

    /** El vano que se ve en el punto [p] de la cara [c], con su índice. */
    private fun vanoEn(c: Cara, p: Pt): Pair<Int, Vano>? {
        for ((k, v) in c.s.vanos.withIndex()) { if (v.lado != c.lado) continue
            val g = vanoGeo(c.s, v) ?: continue
            val t = (p.x - g.a.x) * g.u.x + (p.y - g.a.y) * g.u.y
            if (t >= g.d0 - 1e-6 && t <= g.d1 + 1e-6) return k to v }
        return null
    }

    /** Alturas de un vano en la vista: (abajo, arriba) en m. */
    private fun alturasVano(v: Vano, h: Double): Pair<Double, Double> = when {
        // 2.18: sin antepecho llega al piso; sin cerramiento llega al techo
        Vano.esVentana(v.tipo) -> (if (v.sinAntepecho) 0.0 else if (v.alfeizar > 0) v.alfeizar else ALFEIZAR) to (if (v.sinCerramiento) h else Js.min(h, if (v.dintel > 0) v.dintel else DINTEL))
        Vano.esPuerta(v.tipo) -> 0.0 to (if (v.sinCerramiento) h else Js.min(h, if (v.dintel > 0) v.dintel else DINTEL))
        else -> 0.0 to (if (v.sinCerramiento) h else if (v.dintel > 0) Js.min(h, v.dintel) else h)
    }

    /** Arma la hoja: líneas, muros con grosor, terreno y niveles. */
    private class Armador {
        val shapes = ArrayList<Forma>(); val elems = ArrayList<Elemento>(); var id = 1
        fun linea(P: List<Pt>, cerrada: Boolean = false, grosor: Double = 0.0) {
            val n = if (cerrada) P.size else P.size - 1
            if (n < 1) return
            shapes.add(Forma(id, cerrada, P.toMutableList(), MutableList(n) { 0.0 }, MutableList(n) { grosor }, MutableList(n) { false }, (id * .618034) % 1.0)); id++
        }
        fun elem(e: (Int) -> Elemento) { elems.add(e(1000 + elems.size)) }
    }

    /**
     * La vista desde la recta A + U·u (u de 0 a [L]) mirando hacia [n]. [x] pasa u a la x de la hoja. [cortados] son
     * los tramos de u ocupados por muros cortados (ahí no se ve nada más allá). Agrega aristas, vanos y, si [techos],
     * la línea de arriba de cada paño.
     */
    /** Lo que ve cada rayo (cada 2 cm): la cara de muro, o si ahí hay un muro cortado. */
    private class Muestras(val vistas: Array<Vista?>, val cortado: BooleanArray) { val N get() = vistas.size - 1 }

    private fun alzar(Ar: Armador, A: Pt, U: Pt, n: Pt, L: Double, C: List<Cara>, x: (Double) -> Double, cortados: List<Pair<Double, Double>>, techos: Boolean): Muestras {
        val N = Math.ceil(L / PASO).toInt()
        val vistas = arrayOfNulls<Vista>(N + 1); val cortado = BooleanArray(N + 1)
        for (k in 0..N) { val u = Js.min(k * PASO, L)
            if (cortados.any { u >= it.first - 1e-9 && u <= it.second + 1e-9 }) { cortado[k] = true; continue }
            vistas[k] = ver(Pt(A.x + U.x * u, A.y + U.y * u), n, C) }
        fun u(k: Int) = Js.min(k * PASO, L)
        // paños seguidos
        var k = 0
        val techosH = ArrayList<Triple<Double, Double, Double>>() // (u0, u1, h)
        while (k <= N) {
            val v = vistas[k]; if (v == null) { k++; continue }
            var f = k; while (f + 1 <= N && vistas[f + 1]?.let { mismoPano(it.cara, v.cara) } == true) f++
            val u0 = if (k == 0) 0.0 else (u(k - 1) + u(k)) / 2; val u1 = if (f == N) L else (u(f) + u(f + 1)) / 2
            techosH.add(Triple(u0, u1, v.cara.h))
            k = f + 1
        }
        // aristas: entre dos paños (o paño y nada), del piso a lo más alto de los dos; junto a un muro cortado, no
        for (i in techosH.indices) {
            val (u0, u1, h) = techosH[i]
            val antes = techosH.getOrNull(i - 1)?.takeIf { Js.abs(it.second - u0) < 1e-6 }
            val kIzq = Math.round(u0 / PASO).toInt() - 1
            val pegadoCorte = kIzq in 0..N && cortado[kIzq]
            if (!pegadoCorte && u0 > 1e-9) { val hh = Js.max(h, antes?.third ?: 0.0); Ar.linea(listOf(Pt(x(u0), 0.0), Pt(x(u0), -hh))) }
            val despues = techosH.getOrNull(i + 1)?.takeIf { Js.abs(it.first - u1) < 1e-6 }
            val kDer = Math.round(u1 / PASO).toInt() + 1
            if (despues == null && !(kDer in 0..N && cortado[kDer]) && u1 < L - 1e-9) Ar.linea(listOf(Pt(x(u1), 0.0), Pt(x(u1), -h)))
        }
        // techo de cada tramo seguido con la misma altura
        if (techos) { var i = 0
            while (i < techosH.size) { var j = i
                while (j + 1 < techosH.size && Js.abs(techosH[j + 1].first - techosH[j].second) < 1e-6 && Js.abs(techosH[j + 1].third - techosH[i].third) < 1e-6) j++
                Ar.linea(listOf(Pt(x(techosH[i].first), -techosH[i].third), Pt(x(techosH[j].second), -techosH[i].third))); i = j + 1 } }
        // vanos vistos
        k = 0
        while (k <= N) {
            val v = vistas[k]; val vv = v?.let { vanoEn(it.cara, it.p) }
            if (v == null || vv == null) { k++; continue }
            var f = k; while (f + 1 <= N && vistas[f + 1]?.let { w -> w.cara.s === v.cara.s && vanoEn(w.cara, w.p)?.first == vv.first } == true) f++
            val (ab, ar) = alturasVano(vv.second, v.cara.h); val x0 = x(u(k)); val x1 = x(u(f))
            if (Js.abs(x1 - x0) > .05) {
                if (ab > 0) Ar.linea(listOf(Pt(x0, -ab), Pt(x1, -ab), Pt(x1, -ar), Pt(x0, -ar)), cerrada = true)
                else Ar.linea(listOf(Pt(x0, 0.0), Pt(x0, -ar), Pt(x1, -ar), Pt(x1, 0.0)))
            }
            k = f + 1
        }
        return Muestras(vistas, cortado)
    }

    /** Una caja de mueble en la hoja: x de la hoja, alturas (m, hacia arriba) y qué tan lejos está del que mira. */
    private class Caja(val x0: Double, val x1: Double, val z0: Double, val z1: Double, val t: Double, val g: Int)

    /**
     * 2.21: muebles y escaleras de la planta en la vista. Cada volumen se proyecta a una caja; se dibuja lo que no tapan
     * los muros ni las cajas más cercanas, y se borra de los muros ya dibujados (desde [desde]) lo que tapan los muebles.
     * [x] pasa u a la x de la hoja y de regreso (es su propia inversa).
     */
    private fun muebles(Ar: Armador, A: Pt, U: Pt, n: Pt, L: Double, x: (Double) -> Double, M: Muestras, elems: List<Elemento>, desde: Int) {
        val cajas = ArrayList<Caja>()
        for ((g, e) in elems.withIndex()) for (v in Volumenes.de(e)) {
            var u0 = 1e18; var u1 = -1e18; var t0 = 1e18; var t1 = -1e18
            for (q in v.pts) { val wx = q.x - A.x; val wy = q.y - A.y; val u = wx * U.x + wy * U.y; val t = wx * n.x + wy * n.y
                u0 = Js.min(u0, u); u1 = Js.max(u1, u); t0 = Js.min(t0, t); t1 = Js.max(t1, t) }
            if (t1 <= 0 || u1 <= 0 || u0 >= L) continue
            val a = Js.max(0.0, u0); val b = Js.min(L, u1); if (b - a < .01 || v.z1 - v.z0 < .005) continue
            cajas.add(Caja(Js.min(x(a), x(b)), Js.max(x(a), x(b)), v.z0, v.z1, Js.max(0.0, t0), g))
        }
        if (cajas.isEmpty()) return
        val N = M.N
        fun k(xs: Double) = Math.round(x(xs) / PASO).toInt().coerceIn(0, N)
        // ¿un muro tapa el punto (xs, z) que está a [t] del que mira?
        fun muroTapa(xs: Double, z: Double, t: Double): Boolean { val i = k(xs)
            if (M.cortado[i]) return t > 1e-6
            val v = M.vistas[i] ?: return false
            return v.t < t - 1e-3 && z < v.cara.h - 1e-4 }
        fun cajaTapa(xs: Double, z: Double, t: Double, propia: Caja?) = cajas.any { it !== propia && it.t < t - 1e-3 &&
            xs > it.x0 + 1e-4 && xs < it.x1 - 1e-4 && z > it.z0 + 1e-4 && z < it.z1 - 1e-4 }
        // lo que ya se dibujó de muros (líneas delgadas): se tapa donde haya un mueble delante
        val viejas = ArrayList(Ar.shapes.subList(desde, Ar.shapes.size)); while (Ar.shapes.size > desde) Ar.shapes.removeAt(Ar.shapes.size - 1)
        for (s in viejas) {
            if (s.ths.any { it > 0 }) { Ar.shapes.add(s); continue }
            fun prof(xs: Double): Double { val i = k(xs); return (i - 1..i + 1).mapNotNull { M.vistas.getOrNull(it)?.t }.minOrNull() ?: 1e9 }
            val bx0 = s.pts.minOf { it.x }; val bx1 = s.pts.maxOf { it.x }; val bz0 = s.pts.minOf { -it.y }; val bz1 = s.pts.maxOf { -it.y }
            if (cajas.none { it.x1 > bx0 && it.x0 < bx1 && it.z1 > bz0 && it.z0 < bz1 }) { Ar.shapes.add(s); continue }
            val P = if (s.closed) s.pts + listOf(s.pts[0]) else s.pts
            for (T in recortar(P) { q, _, _ -> !cajaTapa(q.x, -q.y, prof(q.x), null) }) Ar.linea(T)
        }
        // las cajas: lo que se ve de cada una, agrupado por mueble (un elemento «visto» por mueble, en gris y sin cotas)
        val porMueble = LinkedHashMap<Int, MutableList<Simbolos.Trazo>>()
        for (c in cajas) {
            val R = listOf(Pt(c.x0, -c.z0), Pt(c.x1, -c.z0), Pt(c.x1, -c.z1), Pt(c.x0, -c.z1), Pt(c.x0, -c.z0))
            // las cajas de un mismo mueble a la misma distancia se ven como una sola silueta (escalera de lado, mesa con patas)
            val hermanas = cajas.filter { it.g == c.g && Js.abs(it.t - c.t) < 1e-3 }
            fun dentro(x: Double, z: Double) = hermanas.any { x > it.x0 - 1e-6 && x < it.x1 + 1e-6 && z > it.z0 - 1e-6 && z < it.z1 + 1e-6 }
            val T = recortar(R) { q, nx, nz -> !muroTapa(q.x, -q.y, c.t) && !cajaTapa(q.x, -q.y, c.t, c) &&
                !(dentro(q.x + nx * 1e-3, -q.y + nz * 1e-3) && dentro(q.x - nx * 1e-3, -q.y - nz * 1e-3)) }
            val L = porMueble.getOrPut(c.g) { ArrayList() }
            // entera: como rectángulo cerrado (se ve hecho a mano de una pieza)
            if (T.size == 1 && T[0].size == 5 && D(T[0][0], T[0][4]) < 1e-9) L.add(Simbolos.L(T[0].dropLast(1), true)) else for (Q in T) L.add(Simbolos.L(Q))
        }
        for ((_, L) in porMueble) { if (L.isEmpty()) continue; val v = Volumenes.visto(L); Ar.elem { v.copy(id = it) } }
    }

    /** Parte la polilínea [P] en los tramos donde [ve] (punto, normal x, normal z) es cierto, probando cada 2 cm. */
    private fun recortar(P: List<Pt>, ve: (Pt, Double, Double) -> Boolean): List<List<Pt>> {
        val out = ArrayList<List<Pt>>(); var cur = ArrayList<Pt>()
        for (i in 1 until P.size) { val a = P[i - 1]; val b = P[i]; val d = D(a, b); if (d < 1e-9) continue
            val m = Math.max(1, Math.ceil(d / PASO).toInt()); val nx = -(b.y - a.y) / d; val nz = -(b.x - a.x) / d
            for (j in 0 until m) { val p0 = Pt(a.x + (b.x - a.x) * j / m, a.y + (b.y - a.y) * j / m); val p1 = Pt(a.x + (b.x - a.x) * (j + 1) / m, a.y + (b.y - a.y) * (j + 1) / m)
                if (ve(Pt((p0.x + p1.x) / 2, (p0.y + p1.y) / 2), nx, nz)) { if (cur.isEmpty()) cur.add(p0); if (j == m - 1) cur.add(p1) }
                else if (cur.isNotEmpty()) { cur.add(p0); if (cur.size >= 2) out.add(cur); cur = ArrayList() } } }
        if (cur.size >= 2) out.add(cur)
        // quitar puntos repetidos o en línea
        return out.map { T -> val Q = ArrayList<Pt>(); for (q in T) { if (Q.isNotEmpty() && D(Q.last(), q) < 1e-9) continue
            if (Q.size >= 2) { val o = Q[Q.size - 2]; val l = Q.last(); if (Js.abs((l.x - o.x) * (q.y - o.y) - (l.y - o.y) * (q.x - o.x)) < 1e-9) Q.removeAt(Q.size - 1) }
            Q.add(q) }; Q }.filter { it.size >= 2 && D(it.first(), it.last()) + (if (it.size > 2) 1.0 else 0.0) > .005 }
    }

    private fun terrenoYNiveles(Ar: Armador, x0: Double, x1: Double, alturas: List<Double>) {
        Ar.elem { Elemento(it, "terreno", x0 - .8, 0.0, x1 + .8, 0.0) }
        Ar.elem { Elemento(it, "nivelz", x1 + 1.2, 0.0) }
        for (h in alturas.distinct()) Ar.elem { Elemento(it, "nivelz", x1 + 1.2, -h) }
    }

    /** Corte por la línea [e] (elemento «corte» de la planta), mirando hacia donde apuntan sus flechas. */
    fun corte(shapes: List<Forma>, e: Elemento, elems: List<Elemento> = emptyList()): Resultado? {
        val A = e.p; val B = e.p2; val L = D(A, B); if (L < .3) return null
        val U = Pt((B.x - A.x) / L, (B.y - A.y) / L); val sg = if (e.rot == 0.0) 1.0 else -1.0; val n = Pt(-U.y * sg, U.x * sg)
        // a la derecha del que mira va la x positiva (si no, el dibujo saldría al revés)
        val r = Pt(-n.y, n.x); val espejo = r.x * U.x + r.y * U.y < 0
        val x: (Double) -> Double = { u -> if (espejo) L - u else u }
        val Ar = Armador(); val C = caras(shapes)
        // muros cortados
        class Corte(val u: Double, val w: Double, val s: Forma, val j: Int, val p: Pt)
        val cortes = ArrayList<Corte>()
        for (s in shapes) { if (s.ths.none { it > 0 } || s.esObjeto) continue
            val ej = ejeReal(s, true)
            for (j in 0 until segN(ej)) { val th = thAt(s, j); if (th <= 0) continue
                val (a, b, bu) = segAB(ej, j); val P = if (bu == 0.0) listOf(a, b) else segPts(a, b, bu, .05)
                for (k in 1 until P.size) { val p = P[k - 1]; val q = P[k]; val d = Pt(q.x - p.x, q.y - p.y); val ld = Js.hypot(d.x, d.y); if (ld < 1e-9) continue
                    val den = cruz(U, d); val sen = Js.abs(den) / ld; if (sen < .15) continue
                    val w = Pt(p.x - A.x, p.y - A.y); val u = cruz(w, d) / den; val t = cruz(w, U) / den
                    if (u < 0 || u > L || t < 0 || t > 1) continue
                    cortes.add(Corte(u, th / sen, s, j, Pt(A.x + U.x * u, A.y + U.y * u))) } } }
        if (cortes.isEmpty() && C.isEmpty() && elems.none { Volumenes.de(it).isNotEmpty() }) return null
        val hMax = (cortes.map { alturaLado(it.s, it.j) } + C.map { it.h }).maxOrNull() ?: ALTURA
        for (c in cortes) { val h = alturaLado(c.s, c.j); val xc = x(c.u)
            // ¿pasa el corte por una puerta o ventana de ese muro?
            val v = c.s.vanos.firstOrNull { v -> v.lado == c.j && vanoGeo(c.s, v)?.let { g -> val t = (c.p.x - g.a.x) * g.u.x + (c.p.y - g.a.y) * g.u.y; t >= g.d0 && t <= g.d1 } == true }
            if (v == null) Ar.linea(listOf(Pt(xc, 0.0), Pt(xc, -h)), grosor = c.w)
            else { val (ab, ar) = alturasVano(v, h)
                if (ab > 0) Ar.linea(listOf(Pt(xc, 0.0), Pt(xc, -ab)), grosor = c.w)
                if (ar < h - 1e-6) Ar.linea(listOf(Pt(xc, -ar), Pt(xc, -h)), grosor = c.w)
                // la ventana: su vidrio como una línea delgada
                if (ab > 0) Ar.linea(listOf(Pt(xc, -ab), Pt(xc, -ar))) }
        }
        val cortados = cortes.map { (it.u - it.w / 2) to (it.u + it.w / 2) }
        val desde = Ar.shapes.size
        val M = alzar(Ar, A, U, n, L, C, x, cortados, techos = cortes.isEmpty())
        muebles(Ar, A, U, n, L, x, M, elems, desde)
        // la losa sobre los muros cortados
        if (cortes.isNotEmpty()) { val a = cortes.minOf { x(it.u) - it.w / 2 }; val b = cortes.maxOf { x(it.u) + it.w / 2 }
            Ar.linea(listOf(Pt(a, -hMax - LOSA / 2), Pt(b, -hMax - LOSA / 2)), grosor = LOSA)
            // 2.18.1 (Rafael: «los cortes no ponen nivel de piso»): el firme del piso entre los muros cortados, bajo el ±0.00
            Ar.linea(listOf(Pt(a, FIRME / 2), Pt(b, FIRME / 2)), grosor = FIRME) }
        terrenoYNiveles(Ar, 0.0, L, listOf(hMax))
        return Resultado(Ar.shapes, Ar.elems, Ar.id, L)
    }

    // ---------- 2.21: cortes y fachadas conectados a la planta ----------
    /** Rafael: «que sean en vivo, si se modifica la planta también cortes, fachadas, etc., todo esté conectado». */
    fun fuenteDe(nombre: String, clase: String): String =
        if (clase == "alzado") "fachada:" + vistaDeNombre(nombre) else "corte:" + nombre.removePrefix("Corte ").substringBefore("-").trim()

    /** Huella de lo que usa la vista: muros (con vanos, alturas, usos), muebles y la línea de corte. Cambia si cambian. */
    fun firma(shapes: List<Forma>, elems: List<Elemento>, fuente: String): String {
        val b = StringBuilder(fuente)
        for (s in shapes) b.append('|').append(Formato.forma(s))
        val letra = fuente.removePrefix("corte:")
        for (e in elems) if (e.tipo == "mueble" || (e.tipo == "corte" && e.texto == letra)) b.append('#').append(e)
        return b.length.toString(16) + "-" + b.toString().hashCode().toUInt().toString(16)
    }

    fun generar(shapes: List<Forma>, elems: List<Elemento>, fuente: String): Resultado? = when {
        fuente.startsWith("corte:") -> elems.firstOrNull { it.tipo == "corte" && it.texto == fuente.removePrefix("corte:") }?.let { corte(shapes, it, elems) }
        fuente.startsWith("fachada:") -> fachada(shapes, fuente.removePrefix("fachada:"), elems)
        else -> null
    }

    /**
     * Rehace lo que salió de la planta en la hoja [h] si la planta cambió. Lo que la persona dibujó encima se queda.
     * Devuelve true si cambió algo. No cuesta nada al dibujar: solo corre al abrir la hoja (o al crearla).
     */
    fun sincronizar(h: Formato.Hoja, shapes: List<Forma>, elems: List<Elemento>): Boolean {
        if (h.origen == null || h.fuente.isEmpty()) return false
        val f = firma(shapes, elems, h.fuente)
        if (f == h.firma) return false
        val r = generar(shapes, elems, h.fuente)
        h.firma = f
        if (r == null) return false   // la línea de corte ya no está: se queda lo último
        val viejos = h.auto.toSet(); val viejosE = h.autoElems.toSet()
        h.shapes.removeAll { it.id in viejos }; h.elems.removeAll { it.id in viejosE }
        var id = Js.max(h.nextId.toDouble(), (h.shapes.maxOfOrNull { it.id } ?: 0) + 1.0).toInt()
        h.auto = r.shapes.map { s -> s.id = id++; s.id }.toMutableList(); h.shapes.addAll(0, r.shapes); h.nextId = id
        var ide = (h.elems.maxOfOrNull { it.id } ?: 999) + 1
        val nuevos = r.elems.map { it.copy(id = ide++) }
        h.autoElems = nuevos.map { it.id }.toMutableList(); h.elems.addAll(0, nuevos)
        // deshacer guardaba lo de antes: ya no aplica
        h.undo.clear(); h.redo.clear()
        return true
    }

    /** Fachada vista desde [vista] ("principal" = desde abajo del plano, "posterior", "izquierda", "derecha"). */
    fun fachada(shapes: List<Forma>, vista: String, elems: List<Elemento> = emptyList()): Resultado? {
        val n = VISTAS[vista] ?: VISTAS.getValue("principal")
        val C = caras(shapes); if (C.isEmpty()) return null
        val r = Pt(-n.y, n.x)
        val P = C.flatMap { listOf(it.a, it.b) } + elems.flatMap { e -> Volumenes.de(e).flatMap { it.pts } }
        val rmin = P.minOf { it.x * r.x + it.y * r.y } - 1; val rmax = P.maxOf { it.x * r.x + it.y * r.y } + 1
        val nmin = P.minOf { it.x * n.x + it.y * n.y } - 1
        val A = Pt(r.x * rmin + n.x * nmin, r.y * rmin + n.y * nmin); val L = rmax - rmin
        val Ar = Armador()
        val M = alzar(Ar, A, r, n, L, C, { it }, emptyList(), techos = true)
        if (Ar.shapes.isEmpty()) return null
        muebles(Ar, A, r, n, L, { it }, M, elems, 0)
        val alturas = C.map { it.h }.distinct()
        terrenoYNiveles(Ar, 0.0, L, alturas)
        return Resultado(Ar.shapes, Ar.elems, Ar.id, L)
    }
}
