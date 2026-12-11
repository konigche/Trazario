package trazario.core

// DXF R12 con la lógica nueva: caras según la línea de referencia (interior/eje/exterior),
// eje real en EJES, huecos en uniones en T, en vértice (#6) y sobre arcos (#7), y caras de arco corregidas (#18).
// Mismo formato y capas que la web.

/** Hueco en la cara de un muro: lado j, de t0 a t1 (en el parámetro de pointAt). */
class Hueco(val seg: Int, val t0: Double, val t1: Double)

/** Huecos que abren los muros que llegan en T o a un vértice. Clave: "id:side". */
fun huecosDeUniones(pl: Plano): Map<String, List<Hueco>> {
    val gaps = LinkedHashMap<String, MutableList<Hueco>>()
    for (s in pl.shapes) {
        if (s.closed) continue
        for (end in 0..1) {
            val a = pl.tAtt(s, end) ?: continue; val h = pl.byId(a.host) ?: continue
            val sth = if (end != 0) thAt(s, segN(s) - 1) else thAt(s, 0); if (sth == 0.0) continue
            if (s.uso(if (end != 0) segN(s) - 1 else 0) == "barra") continue   // 2.18.1: la barra no abre el muro
            val E = if (end != 0) s.pts[s.pts.size - 1] else s.pts[0]; val u = endDir(s, end); val nl = Pt(-u.y, u.x)
            val (b0, b1) = pl.bandaExtremo(s, end)
            val m = segN(h)
            val segs = if (a.seg != null) listOf(a.seg) else { val v = a.v!!; listOf((v - 1 + m) % m, v % m).filter { h.closed || it in 0 until m }.distinct() }
            for (j in segs) {
                if (j < 0 || j >= m) continue
                val (ha, hb, hbu) = segAB(h, j)
                val tt = nearOnSeg(h, j, E).t
                val dir = if (hbu == 0.0) { val c = D(ha, hb).let { if (it == 0.0) 1e-9 else it }; Pt((hb.x - ha.x) / c, (hb.y - ha.y) / c) }
                    else { val k = arcInfo(ha, hb, hbu); val g = k.a0 + k.sw * tt; val sg = Js.sign(k.sw); Pt(-Js.sin(g) * sg, Js.cos(g) * sg) }
                val side = if (u.x * -dir.y + u.y * dir.x > 0) 1 else -1
                val F = pl.caraDe(h, side)
                val X0 = Pt(E.x + nl.x * b0, E.y + nl.y * b0); val X1 = Pt(E.x + nl.x * b1, E.y + nl.y * b1)
                val (fa, fb, fbu) = segAB(F, j)
                val (ta, tb) = if (fbu == 0.0) {
                    val fl = D(fa, fb).let { if (it == 0.0) 1e-9 else it }
                    fun t(X: Pt) = ((X.x - fa.x) * (fb.x - fa.x) + (X.y - fa.y) * (fb.y - fa.y)) / (fl * fl)
                    t(X0) to t(X1)
                } else nearOnSeg(F, j, X0).t to nearOnSeg(F, j, X1).t
                val t0 = Js.max(0.0, Js.min(ta, tb)); val t1 = Js.min(1.0, Js.max(ta, tb))
                if (t1 - t0 < 1e-6) continue
                gaps.getOrPut("${h.id}:$side") { ArrayList() }.add(Hueco(j, t0, t1))
            }
        }
    }
    return gaps
}

fun buildDXFNuevo(pl: Plano): String {
    val shapes = pl.shapes
    val E = ArrayList<String>(); val BL = ArrayList<String>()
    fun f(v: Double) = Js.toFixed(v, 4)
    fun Y(v: Double) = f(-v)
    fun str(v: Any): String = when (v) { is Double -> Js.numToString(v); is Int -> v.toString(); else -> v.toString() }
    fun g(o: MutableList<String>, vararg kv: Any) { var k = 0; while (k < kv.size) { o.add(str(kv[k])); o.add(str(kv[k + 1])); k += 2 } }
    fun polyTo(o: MutableList<String>, p: Poli, layer: String, col: Int) {
        g(o, 0, "POLYLINE", 8, layer, 62, col, 66, 1, 70, if (p.closed) 1 else 0, 10, 0, 20, 0, 30, 0)
        p.pts.forEachIndexed { i, v -> g(o, 0, "VERTEX", 8, layer, 10, f(v.x), 20, Y(v.y), 30, 0); val b = Js.o0(p.bulge.getOrNull(i)); if (b != 0.0 && (p.closed || i < p.pts.size - 1)) g(o, 42, f(b)) }
        g(o, 0, "SEQEND", 8, layer)
    }
    fun lineTo(o: MutableList<String>, a: Pt, b: Pt, layer: String, col: Int) = g(o, 0, "LINE", 8, layer, 62, col, 10, f(a.x), 20, Y(a.y), 30, 0, 11, f(b.x), 21, Y(b.y), 31, 0)
    fun textTo(o: MutableList<String>, x: Double, y: Double, h: Double, s: String, ang: Double, layer: String) =
        g(o, 0, "TEXT", 8, layer, 62, 3, 10, f(x), 20, Y(y), 30, 0, 40, f(h), 1, s, 50, f(ang), 72, 1, 11, f(x), 21, Y(y), 31, 0)

    fun txt(x: Double, y: Double, h: Double, t: String, layer: String, al: Int = 1) =
        g(E, 0, "TEXT", 8, layer, 62, 256, 10, f(x), 20, Y(y), 30, 0, 40, f(h), 1, t, 50, 0, 72, al, 11, f(x), 21, Y(y), 31, 0)

    // huecos de las uniones y de las puertas y ventanas (en las dos caras del muro, o en la línea si no tiene grosor)
    val huecos = HashMap<String, MutableList<Hueco>>()
    for ((k, v) in huecosDeUniones(pl)) huecos[k] = ArrayList(v)
    for (s in shapes) {
        if (s.vanos.isEmpty()) continue; val ej = ejes(s)
        for (v in s.vanos) {
            val gv = vanoGeo(s, v, ej) ?: continue
            if (!hasWall(s) || gv.mas + gv.menos < 1e-9) { huecos.getOrPut("${s.id}:0") { ArrayList() }.add(Hueco(v.lado, gv.d0 / gv.largo, gv.d1 / gv.largo)); continue }
            for (side in listOf(1, -1)) {
                val F = pl.caraDe(s, side); if (v.lado >= segN(F)) continue
                val (fa, fb, fbu) = segAB(F, v.lado); if (fbu != 0.0) continue
                val fl = D(fa, fb); if (fl < 1e-9) continue
                fun t(X: Pt) = ((X.x - fa.x) * (fb.x - fa.x) + (X.y - fa.y) * (fb.y - fa.y)) / (fl * fl)
                val k = if (side > 0) gv.mas else -gv.menos
                val ta = t(gv.p(gv.d0, k)); val tb = t(gv.p(gv.d1, k))
                huecos.getOrPut("${s.id}:$side") { ArrayList() }.add(Hueco(v.lado, Js.max(0.0, Js.min(ta, tb)), Js.min(1.0, Js.max(ta, tb))))
            }
        }
    }
    val gaps: MutableMap<String, List<Hueco>> = LinkedHashMap(huecos)
    class Tramo(val a: Pt, val b: Pt, val bu: Double, var brk: Boolean)
    fun polyGaps(p: Poli, G: List<Hueco>?, layer: String, col: Int) {
        if (G.isNullOrEmpty()) { polyTo(E, p, layer, col); return }
        val m = segN(p)
        var el = ArrayList<Tramo>(); var carry = false
        for (j in 0 until m) {
            val (a, b, bu) = segAB(p, j); val gs = G.filter { it.seg == j }.sortedBy { it.t0 }
            if (gs.isEmpty()) { el.add(Tramo(a, b, bu, carry)); carry = false; continue }
            var cur = 0.0; var brk = carry; carry = false
            for (q in gs) { if (q.t0 > cur + 1e-6) { val (x, y, bb) = subLado(p, j, cur, q.t0); el.add(Tramo(x, y, bb, brk)) }; brk = true; cur = Js.max(cur, q.t1) }
            if (cur < 1 - 1e-6) { val (x, y, bb) = subLado(p, j, cur, 1.0); el.add(Tramo(x, y, bb, brk)) } else carry = true
        }
        if (el.isEmpty()) return
        if (p.closed) {
            if (carry) el[0].brk = true; val k = el.indexOfFirst { it.brk }
            if (k < 0) { polyTo(E, p, layer, col); return }
            if (k > 0) el = ArrayList(el.subList(k, el.size) + el.subList(0, k))
        }
        val runs = ArrayList<Poli>()
        for (e in el) { if (runs.isEmpty() || e.brk) runs.add(Poli(mutableListOf(e.a), mutableListOf(), false)); val r = runs[runs.size - 1]; r.pts.add(e.b); r.bulge.add(e.bu) }
        for (r in runs) if (r.pts.size > 1) polyTo(E, r, layer, col)
    }
    var dn = 0
    fun dim(a: Pt, b: Pt, nx: Double, ny: Double, off: Double) {
        val name = "*D" + (++dn); val c = D(a, b); val ux = (b.x - a.x) / c; val uy = (b.y - a.y) / c
        val p1 = Pt(a.x + nx * off, a.y + ny * off); val p2 = Pt(b.x + nx * off, b.y + ny * off); val tm = Pt((p1.x + p2.x) / 2 + nx * .1, (p1.y + p2.y) / 2 + ny * .1)
        var ang = Js.atan2(-uy, ux) * 180 / Math.PI; if (ang > 90.01) ang -= 180; if (ang < -89.99) ang += 180
        g(BL, 0, "BLOCK", 8, "0", 2, name, 70, 1, 10, 0, 20, 0, 30, 0, 3, name)
        lineTo(BL, p1, p2, "COTAS", 3); lineTo(BL, Pt(a.x + nx * .05, a.y + ny * .05), Pt(p1.x + nx * .05, p1.y + ny * .05), "COTAS", 3)
        lineTo(BL, Pt(b.x + nx * .05, b.y + ny * .05), Pt(p2.x + nx * .05, p2.y + ny * .05), "COTAS", 3)
        for (q in listOf(p1, p2)) lineTo(BL, Pt(q.x - .04 * (ux + nx), q.y - .04 * (uy + ny)), Pt(q.x + .04 * (ux + nx), q.y + .04 * (uy + ny)), "COTAS", 3)
        textTo(BL, tm.x, tm.y, .1, Js.toFixed(c, 2), ang, "COTAS")
        g(BL, 0, "ENDBLK", 8, "0")
        g(E, 0, "DIMENSION", 8, "COTAS", 62, 3, 2, name, 10, f(p2.x), 20, Y(p2.y), 30, 0, 11, f(tm.x), 21, Y(tm.y), 31, 0, 70, 1, 1, "", 13, f(a.x), 23, Y(a.y), 33, 0, 14, f(b.x), 24, Y(b.y), 34, 0)
    }
    for (s in shapes) {
        val ej = ejes(s)
        // 2.18.1: la barra va en MOBILIARIO con su contorno (empieza en la cara del muro); no se exporta como muro
        for (j in 0 until segN(s)) if (s.uso(j) == "barra") pl.barraContorno(s, j)?.let { (A, B) ->
            val ring = (A + B.reversed()).toMutableList(); polyTo(E, Poli(ring, MutableList(ring.size) { 0.0 }, true), "MOBILIARIO", 8) }
        if (hasWall(s) && !soloBarras(s)) {
            val barras = (0 until segN(s)).filter { s.uso(it) == "barra" }
            if (barras.isNotEmpty()) for (k in listOf("${s.id}:1", "${s.id}:-1")) { val l = (gaps[k] ?: emptyList()).toMutableList(); for (j in barras) l.add(Hueco(j, 0.0, 1.0)); gaps[k] = l }
            val L = pl.caraDe(s, 1); val R = pl.caraDe(s, -1); val n = s.pts.size - 1
            if (!s.closed) for (end in 0..1) {
                val a = pl.tAtt(s, end) ?: continue
                val Ee = if (end != 0) s.pts[s.pts.size - 1] else s.pts[0]; val u = endDir(s, end); val d = Js.max(0.0, pl.tramoAnfitrion(a, Ee, u).second)
                val k = if (end != 0) n else 0
                L.pts[k] = tr(L.pts[k], u.x * d, u.y * d); R.pts[k] = tr(R.pts[k], u.x * d, u.y * d)
            }
            polyGaps(L, gaps["${s.id}:1"], "MUROS", 7); polyGaps(R, gaps["${s.id}:-1"], "MUROS", 7); polyTo(E, ejeReal(s, true), "EJES", 8)
            if (!s.closed) {
                if (thAt(s, 0) != 0.0 && pl.tAtt(s, 0) == null && s.uso(0) != "barra") lineTo(E, L.pts[0], R.pts[0], "MUROS", 7)
                if (thAt(s, n - 1) != 0.0 && pl.tAtt(s, 1) == null && s.uso(n - 1) != "barra") lineTo(E, L.pts[n], R.pts[n], "MUROS", 7)
            }
            // el muro que llega a una barra del mismo trazo: su remate a escuadra
            if (barras.isNotEmpty()) { val m = segN(s)
                for (v in 0 until s.pts.size) { val an = if (v > 0) v - 1 else if (s.closed) m - 1 else -1; val de = if (v < m) v else -1
                    if (an < 0 || de < 0) continue; val ba = s.uso(an) == "barra"; val bd = s.uso(de) == "barra"
                    if (ba != bd && thAt(s, if (ba) de else an) > 0) lineTo(E, L.pts[v], R.pts[v], "MUROS", 7) } }
        } else polyGaps(s, gaps["${s.id}:0"], "LINEAS", 7)
        val P = if (s.closed) dense(s, .05) else null
        for (i in 0 until segN(s)) {
            val (a, b, bu) = segAB(s, i); val c = D(a, b); if (c < .01) continue; val ux = (b.x - a.x) / c; val uy = (b.y - a.y) / c
            var nx = -uy; var ny = ux; var mid = Pt((a.x + b.x) / 2, (a.y + b.y) / 2)
            val (mas, menos) = alcance(s, i, ej)
            if (bu != 0.0) {
                val k = arcInfo(a, b, bu); nx = k.M.x - mid.x; ny = k.M.y - mid.y; val r = Js.hypot(nx, ny).let { if (it == 0.0 || it.isNaN()) 1.0 else it }; nx /= r; ny /= r; mid = k.M
                var ang = Js.atan2(-uy, ux) * 180 / Math.PI; if (ang > 90.01) ang -= 180; if (ang < -89.99) ang += 180
                val o = (if (nx * -uy + ny * ux >= 0) mas else menos) + .4
                textTo(E, mid.x + nx * o, mid.y + ny * o, .1, "R${Js.toFixed(arcInfo(a, b, bu).R, 2)} C${Js.toFixed(c, 2)}", ang, "COTAS"); continue
            }
            if (P != null && inPoly(Pt(mid.x + nx * .01, mid.y + ny * .01), P)) { nx = -nx; ny = -ny }
            val off = (if (nx * -uy + ny * ux >= 0) mas else menos) + .3
            dim(a, b, nx, ny, off)
            // cadena de cotas de los vanos del lado, más afuera
            val ds = sortedSetOf(0.0, c)
            for (v in s.vanos) if (v.lado == i) vanoGeo(s, v, ej)?.let { gv -> ds.add(Js.round(gv.d0 * 1e4) / 1e4); ds.add(Js.round(gv.d1 * 1e4) / 1e4) }
            if (ds.size > 2) { val l = ds.toList(); for (q in 0 until l.size - 1) if (l[q + 1] - l[q] > .005)
                dim(Pt(a.x + ux * l[q], a.y + uy * l[q]), Pt(a.x + ux * l[q + 1], a.y + uy * l[q + 1]), nx, ny, off + .35) }
        }
        // puertas, ventanas y vanos: jambas en MUROS y su símbolo en su capa
        for (v in s.vanos) {
            val gv = vanoGeo(s, v, ej) ?: continue
            val con = gv.mas + gv.menos > 1e-9; val m0 = if (con) -gv.menos else 0.0; val m1 = if (con) gv.mas else 0.0
            if (con) for (d in listOf(gv.d0, gv.d1)) lineTo(E, gv.p(d, m0), gv.p(d, m1), "MUROS", 7)
            val capa = if (Vano.esPuerta(v.tipo)) "PUERTAS" else if (Vano.esVentana(v.tipo)) "VENTANAS" else "MUROS"
            fun linea(d0: Double, k0: Double, d1: Double, k1: Double) = lineTo(E, gv.p(d0, k0), gv.p(d1, k1), capa, 256)
            fun hoja(dh: Double, dOtro: Double, w: Double) {
                val fc = if (v.abre > 0) m1 else m0; val H = gv.p(dh, fc)
                lineTo(E, H, gv.p(dh, fc + v.abre * w), capa, 256)
                val dir = Js.sign(dOtro - dh)
                val arco = (0..12).map { q -> val th = Math.PI / 2 * (1 - q / 12.0)
                    Pt(H.x + (gv.u.x * dir * Js.cos(th) + gv.n.x * v.abre * Js.sin(th)) * w, H.y + (gv.u.y * dir * Js.cos(th) + gv.n.y * v.abre * Js.sin(th)) * w) }
                polyTo(E, Poli(arco.toMutableList(), MutableList(arco.size - 1) { 0.0 }, false), capa, 256)
            }
            val mid = (m0 + m1) / 2
            when (v.tipo) {
                "puerta" -> if (v.mano > 0) hoja(gv.d0, gv.d1, v.ancho) else hoja(gv.d1, gv.d0, v.ancho)
                "doble" -> { hoja(gv.d0, gv.d1, v.ancho / 2); hoja(gv.d1, gv.d0, v.ancho / 2) }
                "corrediza" -> { val o = Js.max((m1 - m0) * .18, .02); linea(gv.d0, mid + o, gv.centro + .05, mid + o); linea(gv.centro - .05, mid - o, gv.d1, mid - o) }
                "ventana" -> { linea(gv.d0, m0, gv.d1, m0); linea(gv.d0, m1, gv.d1, m1); val o = Js.max((m1 - m0) * .08, .01); linea(gv.d0, mid - o, gv.d1, mid - o); linea(gv.d0, mid + o, gv.d1, mid + o) }
                "vcorrediza" -> { linea(gv.d0, m0, gv.d1, m0); linea(gv.d0, m1, gv.d1, m1); val o = Js.max((m1 - m0) * .14, .015)
                    linea(gv.d0, mid + o, gv.centro + .05, mid + o); linea(gv.centro - .05, mid - o, gv.d1, mid - o) }
                else -> { linea(gv.d0, m0, gv.d1, m0); linea(gv.d0, m1, gv.d1, m1) }
            }
            val alt = if (Vano.esVentana(v.tipo) && (v.alfeizar > 0 || v.dintel > 0)) "${Vano.nombre(v.tipo)} ${Js.toFixed(v.ancho, 2)} · alf ${Js.toFixed(v.alfeizar, 2)} · din ${Js.toFixed(v.dintel, 2)}"
                else if (v.dintel > 0) "${Vano.nombre(v.tipo)} ${Js.toFixed(v.ancho, 2)} × ${Js.toFixed(v.dintel, 2)}" else null
            if (alt != null) { val q = gv.p(gv.centro, (if (v.abre > 0) m0 else m1) - v.abre * .14)
                var ang = Js.atan2(-gv.u.y, gv.u.x) * 180 / Math.PI; if (ang > 90.01) ang -= 180; if (ang < -89.99) ang += 180
                g(E, 0, "TEXT", 8, capa, 62, 256, 10, f(q.x), 20, Y(q.y), 30, 0, 40, f(.08), 1, alt, 50, f(ang), 72, 1, 11, f(q.x), 21, Y(q.y), 31, 0) }
        }
        // cotas totales del local (si ningún lado ya da el ancho o el alto completos)
        if (s.closed && pl.prefs.totales) {
            val Pd = dense(s, .05); val x0 = Pd.minOf { it.x }; val x1 = Pd.maxOf { it.x }; val y0 = Pd.minOf { it.y }; val y1 = Pd.maxOf { it.y }
            fun cubre(ancho: Boolean): Boolean = (0 until segN(s)).any { j -> val (a, b, bu) = segAB(s, j)
                bu == 0.0 && (if (ancho) Js.abs(Js.abs(b.x - a.x) - (x1 - x0)) < .01 && Js.abs(b.y - a.y) < .01 else Js.abs(Js.abs(b.y - a.y) - (y1 - y0)) < .01 && Js.abs(b.x - a.x) < .01) }
            val sep = 1.1 + (s.ths.maxOrNull() ?: 0.0) + (if (s.vanos.isNotEmpty()) .35 else 0.0)
            if (!cubre(true) && x1 - x0 > .01) dim(Pt(x0, y0), Pt(x1, y0), 0.0, -1.0, sep)
            if (!cubre(false) && y1 - y0 > .01) dim(Pt(x0, y0), Pt(x0, y1), -1.0, 0.0, sep)
        }
    }

    // cuadros (áreas y notas) a la derecha de todo lo dibujado
    val todos = shapes.flatMap { it.pts } + pl.elems.flatMap { if (it.tipo in Elemento.LINEALES) listOf(it.p, it.p2) else listOf(it.p) }
    val tx = (todos.maxOfOrNull { it.x } ?: 0.0) + 2.0; var ty = todos.minOfOrNull { it.y } ?: 0.0

    // locales: nombre, área y altura dentro del cuarto, y el cuadro de áreas a la derecha del plano
    val locales = pl.locales()
    if (locales.isNotEmpty()) {
        var k = 0; val filas = ArrayList<Pair<String, Double>>()
        for (L in locales) {
            val ar = L.area; val nombre = L.nombre.ifEmpty { "Local ${++k}" }
            val q = L.punto
            txt(q.x, q.y - .2, .15, nombre, "LOCALES"); txt(q.x, q.y + .05, .12, "${Js.toFixed(ar, 2)} m²", "LOCALES")
            if (L.altura > 0) txt(q.x, q.y + .28, .1, "h = ${Js.toFixed(L.altura, 2)} m", "LOCALES")
            L.closets.takeIf { it > 0 }?.let { txt(q.x, q.y + (if (L.altura > 0) .48 else .28), .1, "closet ${Js.toFixed(it, 2)} m²", "CLOSET") }
            filas.add(nombre to ar)
        }
        txt(tx, ty, .18, "CUADRO DE ÁREAS", "LOCALES", 0); ty += .45
        for ((n, a) in filas) { txt(tx, ty, .13, n, "LOCALES", 0); txt(tx + 4.0, ty, .13, "${Js.toFixed(a, 2)} m²", "LOCALES", 2); ty += .3 }
        lineTo(E, Pt(tx, ty - .15), Pt(tx + 4.0, ty - .15), "LOCALES", 256); ty += .15
        txt(tx, ty, .14, "TOTAL", "LOCALES", 0); txt(tx + 4.0, ty, .14, "${Js.toFixed(filas.sumOf { it.second }, 2)} m²", "LOCALES", 2)
        val cl = locales.sumOf { it.closets }
        if (cl > 0) { ty += .3; txt(tx, ty, .12, "Closets (incluidos)", "CLOSET", 0); txt(tx + 4.0, ty, .12, "${Js.toFixed(cl, 2)} m²", "CLOSET", 2) }
        ty += .8
    }

    // notas, símbolos, ejes y niveles
    fun circulo(c: Pt, r: Double, layer: String, col: Int = 256) =
        polyTo(E, Poli(mutableListOf(Pt(c.x - r, c.y), Pt(c.x + r, c.y)), mutableListOf(1.0, 1.0), true), layer, col)
    val notas = pl.elems.filter { it.tipo == "nota" }.sortedBy { it.id }
    for (e in pl.elems) when (e.tipo) {
        "nota" -> { val n = notas.indexOf(e) + 1; circulo(e.p, .14, "NOTAS"); txt(e.x, e.y + .05, .13, "$n", "NOTAS") }
        "simbolo", "mueble" -> {
            val capa = if (e.tipo == "simbolo") "SIMBOLOS" else Muebles.capa(e.clave)
            val trazos = if (e.tipo == "simbolo") Simbolos.de(e.clave)?.trazos ?: continue else Muebles.trazos(e)
            for (t in trazos) when (t) {
                is Simbolos.L -> polyTo(E, Poli(t.p.map { Simbolos.mundo(it, e.p, e.rot) }.toMutableList(), MutableList(t.p.size) { 0.0 }, t.cerrada), capa, 256)
                is Simbolos.C -> circulo(Simbolos.mundo(t.c, e.p, e.rot), t.r, capa)
                is Simbolos.T -> { val q = Simbolos.mundo(t.p, e.p, e.rot); txt(q.x, q.y + t.h / 2, t.h, t.t, capa) }
            } }
        "eje" -> { val L = D(e.p, e.p2); val u = Pt((e.x2 - e.x) / L, (e.y2 - e.y) / L); val r = .3
            lineTo(E, e.p, e.p2, "EJES", 1); val g = Pt(e.x - u.x * r, e.y - u.y * r)
            circulo(g, r, "EJES", 1); txt(g.x, g.y + .125, .25, e.texto, "EJES") }
        "terreno" -> { val x0 = Js.min(e.x, e.x2); val x1 = Js.max(e.x, e.x2)
            lineTo(E, Pt(x0, e.y), Pt(x1, e.y), "TERRENO", 256)
            var x = x0 + .12; while (x < x1 - .02) { lineTo(E, Pt(x, e.y), Pt(x - .1, e.y + .1), "TERRENO", 256); x += .15 }
            txt(x0, e.y - .08, .12, "N.T. %%p0.00", "TERRENO", 0) }
        "nivelz" -> { val v = NivelesZ.valor(pl.elems, e)
            lineTo(E, Pt(e.x - .15, e.y), Pt(e.x + 1.0, e.y), "NIVELES", 256)
            polyTo(E, Poli(mutableListOf(Pt(e.x - .1, e.y - .17), Pt(e.x + .1, e.y - .17), e.p), mutableListOf(0.0, 0.0, 0.0), true), "NIVELES", 256)
            lineTo(E, Pt(e.x, e.y - .17), e.p, "NIVELES", 256)
            txt(e.x + .15, e.y - .06, .12, NivelesZ.texto(v).replace('−', '-').replace("±", "%%p"), "NIVELES", 0) }
        "corte" -> { val L = D(e.p, e.p2); val u = Pt((e.x2 - e.x) / L, (e.y2 - e.y) / L); val sg = if (e.rot == 0.0) 1.0 else -1.0; val n = Pt(-u.y * sg, u.x * sg)
            lineTo(E, e.p, e.p2, "CORTES", 256)
            for ((k, t, du) in listOf(Triple(e.p, e.texto, -1.0), Triple(e.p2, e.texto + "'", 1.0))) {
                val f0 = Pt(k.x + n.x * .5, k.y + n.y * .5); lineTo(E, k, f0, "CORTES", 256)
                polyTo(E, Poli(mutableListOf(Pt(f0.x + n.x * .1, f0.y + n.y * .1), Pt(f0.x - n.x * .12 + u.x * .09, f0.y - n.y * .12 + u.y * .09), Pt(f0.x - n.x * .12 - u.x * .09, f0.y - n.y * .12 - u.y * .09)),
                    mutableListOf(0.0, 0.0, 0.0), true), "CORTES", 256)
                val gq = Pt(k.x + u.x * du * .45, k.y + u.y * du * .45); circulo(gq, .25, "CORTES"); txt(gq.x, gq.y + .1, .2, t, "CORTES") } }
        "nivel" -> { val r = .1; circulo(e.p, r, "NIVELES")
            lineTo(E, Pt(e.x - r, e.y), Pt(e.x + r + 1.2, e.y), "NIVELES", 256); lineTo(E, Pt(e.x, e.y - r), Pt(e.x, e.y + r), "NIVELES", 256)
            txt(e.x + r + .05, e.y - .05, .12, Elemento.textoNivel(e.valor).replace('−', '-'), "NIVELES", 0) }
    }
    for (k in Ejes.cotas(pl.elems, .9)) { val L = D(k.a, k.b); val u = Pt((k.b.x - k.a.x) / L, (k.b.y - k.a.y) / L); dim(k.a, k.b, -u.y, u.x, 0.0) }
    if (notas.isNotEmpty()) {
        txt(tx, ty, .18, "NOTAS", "NOTAS", 0); ty += .45
        for ((i, e) in notas.withIndex()) {
            val lineas = (e.texto.ifEmpty { "(sin texto)" }.lines() + (if (e.foto.isNotEmpty()) listOf("Foto: ${e.foto}") else emptyList())).flatMap { l -> l.chunked(60).ifEmpty { listOf("") } }
            txt(tx, ty, .13, "${i + 1}.", "NOTAS", 0)
            for (l in lineas) { txt(tx + .35, ty, .13, l, "NOTAS", 0); ty += .25 }
            ty += .1
        }
    }
    val H = ArrayList<String>()
    g(H, 0, "SECTION", 2, "HEADER", 9, "\$ACADVER", 1, "AC1009", 9, "\$DIMSCALE", 40, 1, 9, "\$DIMTXT", 40, .1, 9, "\$DIMTSZ", 40, .04, 9, "\$DIMRND", 40, .01, 9, "\$DIMZIN", 70, 8, 9, "\$DIMTAD", 70, 1, 0, "ENDSEC")
    val T = ArrayList<String>(); val layers = listOf("0" to 7, "MUROS" to 7, "EJES" to 8, "LINEAS" to 7, "COTAS" to 3, "PUERTAS" to 30, "VENTANAS" to 4, "LOCALES" to 2,
        "NOTAS" to 6, "SIMBOLOS" to 7, "NIVELES" to 5, "MOBILIARIO" to 8, "CLOSET" to 32,
        "VEGETACION" to 3, "ALZADO" to 7, "TERRENO" to 8, "CORTES" to 1, "ESCALERAS" to 7)
    g(T, 0, "SECTION", 2, "TABLES", 0, "TABLE", 2, "LTYPE", 70, 1, 0, "LTYPE", 2, "CONTINUOUS", 70, 0, 3, "Solid line", 72, 65, 73, 0, 40, 0, 0, "ENDTAB")
    g(T, 0, "TABLE", 2, "LAYER", 70, layers.size); for ((n, c) in layers) g(T, 0, "LAYER", 2, n, 70, 0, 62, c, 6, "CONTINUOUS"); g(T, 0, "ENDTAB")
    g(T, 0, "TABLE", 2, "STYLE", 70, 1, 0, "STYLE", 2, "STANDARD", 70, 0, 40, 0, 41, 1, 50, 0, 71, 0, 42, .1, 3, "txt", 4, "", 0, "ENDTAB")
    g(T, 0, "TABLE", 2, "DIMSTYLE", 70, 1, 0, "DIMSTYLE", 2, "STANDARD", 70, 0, 40, 1, 41, .05, 42, .05, 44, .05, 45, .01, 140, .1, 142, .04, 147, .03, 77, 1, 78, 8, 0, "ENDTAB", 0, "ENDSEC")
    val out = ArrayList<String>(H); out.addAll(T); g(out, 0, "SECTION", 2, "BLOCKS"); out.addAll(BL); g(out, 0, "ENDSEC", 0, "SECTION", 2, "ENTITIES"); out.addAll(E); g(out, 0, "ENDSEC", 0, "EOF")
    return out.joinToString("\r\n") + "\r\n"
}
