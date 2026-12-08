package trazario.core

// Port 1:1 de "DXF (R12, con cotas DIMENSION)" de la web: mismo texto, byte a byte.

fun buildDXF(pl: Plano): String {
    if (!pl.compat) return buildDXFNuevo(pl)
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

    // huecos en las caras de los muros donde llega un muro en T
    class Hueco(val seg: Int, val t0: Double, val t1: Double)
    val gaps = LinkedHashMap<String, MutableList<Hueco>>()
    for (s in shapes) {
        if (s.closed) continue
        for (end in 0..1) {
            val a = pl.tAtt(s, end) ?: continue; if (a.seg == null) continue
            val h = pl.byId(a.host)!!; val sth = if (end != 0) thAt(s, segN(s) - 1) else thAt(s, 0); if (sth == 0.0) continue
            val u = endDir(s, end); val (ha, hb) = segAB(h, a.seg); val c = D(ha, hb).let { if (it == 0.0 || it.isNaN()) 1e-9 else it }
            val nl = Pt(-(hb.y - ha.y) / c, (hb.x - ha.x) / c); val side = if (u.x * nl.x + u.y * nl.y > 0) 1 else -1
            val F = offsetPoly(h, side); if (Js.o0(F.bulge.getOrNull(a.seg)) != 0.0) continue
            val fa = F.pts[a.seg]; val fb = F.pts[(a.seg + 1) % F.pts.size]; val fl = D(fa, fb).let { if (it == 0.0 || it.isNaN()) 1e-9 else it }
            val P = pointAt(h, a.seg, a.t!!); val tc = ((P.x - fa.x) * (fb.x - fa.x) + (P.y - fa.y) * (fb.y - fa.y)) / (fl * fl); val hw = sth / 2 / fl
            gaps.getOrPut("${h.id}:$side") { ArrayList() }.add(Hueco(a.seg, Js.max(0.0, tc - hw), Js.min(1.0, tc + hw)))
        }
    }
    class Tramo(val a: Pt, val b: Pt, val bu: Double, var brk: Boolean)
    fun polyGaps(p: Poli, G: List<Hueco>?, layer: String, col: Int) {
        if (G.isNullOrEmpty()) { polyTo(E, p, layer, col); return }
        val m = segN(p); fun at(a: Pt, b: Pt, t: Double) = Pt(lerp(a.x, b.x, t), lerp(a.y, b.y, t))
        var el = ArrayList<Tramo>(); var carry = false
        for (j in 0 until m) {
            val (a, b, bu) = segAB(p, j); val gs = G.filter { it.seg == j }.sortedBy { it.t0 }
            if (bu != 0.0 || gs.isEmpty()) { el.add(Tramo(a, b, bu, carry)); carry = false; continue }
            var cur = 0.0; var brk = carry; carry = false
            for (q in gs) { if (q.t0 > cur + 1e-6) el.add(Tramo(at(a, b, cur), at(a, b, q.t0), 0.0, brk)); brk = true; cur = Js.max(cur, q.t1) }
            if (cur < 1 - 1e-6) el.add(Tramo(at(a, b, cur), b, 0.0, brk)) else carry = true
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
    fun dim(a: Pt, b: Pt, nx: Double, ny: Double, off: Double) { // cota alineada real de AutoCAD + su bloque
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
        if (hasWall(s)) {
            val L = offsetPoly(s, 1); val R = offsetPoly(s, -1); val n = s.pts.size - 1
            if (!s.closed) for (end in 0..1) {
                val a = pl.tAtt(s, end) ?: continue; val d = pl.hostTh(a) / 2; val u = endDir(s, end); val k = if (end != 0) n else 0
                L.pts[k] = tr(L.pts[k], u.x * d, u.y * d); R.pts[k] = tr(R.pts[k], u.x * d, u.y * d)
            }
            polyGaps(L, gaps["${s.id}:1"], "MUROS", 7); polyGaps(R, gaps["${s.id}:-1"], "MUROS", 7); polyTo(E, s, "EJES", 8)
            if (!s.closed) {
                if (thAt(s, 0) != 0.0 && pl.tAtt(s, 0) == null) lineTo(E, L.pts[0], R.pts[0], "MUROS", 7)
                if (thAt(s, n - 1) != 0.0 && pl.tAtt(s, 1) == null) lineTo(E, L.pts[n], R.pts[n], "MUROS", 7)
            }
        } else polyTo(E, s, "LINEAS", 7)
        val P = if (s.closed) dense(s, .05) else null
        for (i in 0 until segN(s)) {
            val (a, b, bu) = segAB(s, i); val c = D(a, b); if (c < .01) continue; val ux = (b.x - a.x) / c; val uy = (b.y - a.y) / c
            var nx = -uy; var ny = ux; var mid = Pt((a.x + b.x) / 2, (a.y + b.y) / 2)
            if (bu != 0.0) {
                val k = arcInfo(a, b, bu); nx = k.M.x - mid.x; ny = k.M.y - mid.y; val r = Js.hypot(nx, ny).let { if (it == 0.0 || it.isNaN()) 1.0 else it }; nx /= r; ny /= r; mid = k.M
                var ang = Js.atan2(-uy, ux) * 180 / Math.PI; if (ang > 90.01) ang -= 180; if (ang < -89.99) ang += 180; val o = thAt(s, i) / 2 + .4
                textTo(E, mid.x + nx * o, mid.y + ny * o, .1, "R${Js.toFixed(arcInfo(a, b, bu).R, 2)} C${Js.toFixed(c, 2)}", ang, "COTAS"); continue
            }
            if (P != null && inPoly(Pt(mid.x + nx * .01, mid.y + ny * .01), P)) { nx = -nx; ny = -ny }
            dim(a, b, nx, ny, thAt(s, i) / 2 + .3)
        }
    }
    val H = ArrayList<String>()
    g(H, 0, "SECTION", 2, "HEADER", 9, "\$ACADVER", 1, "AC1009", 9, "\$DIMSCALE", 40, 1, 9, "\$DIMTXT", 40, .1, 9, "\$DIMTSZ", 40, .04, 9, "\$DIMRND", 40, .01, 9, "\$DIMZIN", 70, 8, 9, "\$DIMTAD", 70, 1, 0, "ENDSEC")
    val T = ArrayList<String>(); val layers = listOf("0" to 7, "MUROS" to 7, "EJES" to 8, "LINEAS" to 7, "COTAS" to 3)
    g(T, 0, "SECTION", 2, "TABLES", 0, "TABLE", 2, "LTYPE", 70, 1, 0, "LTYPE", 2, "CONTINUOUS", 70, 0, 3, "Solid line", 72, 65, 73, 0, 40, 0, 0, "ENDTAB")
    g(T, 0, "TABLE", 2, "LAYER", 70, layers.size); for ((n, c) in layers) g(T, 0, "LAYER", 2, n, 70, 0, 62, c, 6, "CONTINUOUS"); g(T, 0, "ENDTAB")
    g(T, 0, "TABLE", 2, "STYLE", 70, 1, 0, "STYLE", 2, "STANDARD", 70, 0, 40, 0, 41, 1, 50, 0, 71, 0, 42, .1, 3, "txt", 4, "", 0, "ENDTAB")
    g(T, 0, "TABLE", 2, "DIMSTYLE", 70, 1, 0, "DIMSTYLE", 2, "STANDARD", 70, 0, 40, 1, 41, .05, 42, .05, 44, .05, 45, .01, 140, .1, 142, .04, 147, .03, 77, 1, 78, 8, 0, "ENDTAB", 0, "ENDSEC")
    val out = ArrayList<String>(H); out.addAll(T); g(out, 0, "SECTION", 2, "BLOCKS"); out.addAll(BL); g(out, 0, "ENDSEC", 0, "SECTION", 2, "ENTITIES"); out.addAll(E); g(out, 0, "ENDSEC", 0, "EOF")
    return out.joinToString("\r\n") + "\r\n"
}
