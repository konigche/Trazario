package trazario.core

import trazario.core.Js.abs
import trazario.core.Js.cos
import trazario.core.Js.sin

/** Etiqueta de cota en pantalla (para tocarla y abrir el teclado). */
data class Etiqueta(val cx: Double, val cy: Double, val ang: Double, val w: Double, val h: Double, val id: Int, val i: Int, val nx: Double, val ny: Double)

/** Estado del teclado flotante mientras se edita un lado. */
class Edicion(
    val id: Int, val i: Int,
    val start: List<Forma>, var base: List<Forma>,
    var f: String, val vals: LinkedHashMap<String, Double>,
    var str: String, var fresh: Boolean, var anc: String,
)

/** Lo que muestra la barra (equivale a ui() de la web). */
data class EstadoUi(
    val tool: String, val grosorActivo: Double, val puedeDeshacer: Boolean, val puedeRehacer: Boolean,
    val selVisible: Boolean, val selTexto: String?,
)

/** Lo que muestra el teclado flotante (setupPad/showVal). */
data class EstadoTeclado(
    val titulo: String, val campos: List<Pair<String, String>>, val campo: String, val esArco: Boolean,
    val ancla: String, val texto: String, val fresco: Boolean, val unidad: String,
)

/**
 * El plano y toda la lógica de la app (port 1:1 de web/src/app.js, sin DOM).
 * La interfaz (Android o pruebas) llama a estos métodos y escucha los avisos.
 */
class Plano(var rnd: () -> Double = { Math.random() }) {
    // ---------- estado ----------
    var shapes: MutableList<Forma> = mutableListOf(); var nextId = 1; var selId: Int? = null; var tool = "pen"; var curTh = 0.0
    var prefs = Prefs()
    var view = Vista(0.0, 0.0, 60.0); var W = 0.0; var H = 0.0
    val undoS = ArrayList<List<Forma>>(); var redoS = ArrayList<List<Forma>>(); var labels = ArrayList<Etiqueta>()
    var ed: Edicion? = null
    var padVisible = false; var popVisible = false
    /** Tamaño del teclado flotante en px CSS / dp (en la web: 280 × 422). */
    var padW = 280.0; var padH = 422.0
    var padPos: Pair<Double, Double>? = null

    // ---------- avisos hacia la interfaz ----------
    var lienzo: Lienzo = Grabador(grabar = false)
    var alPintar: () -> Unit = {}          // blit(): copiar el búfer a pantalla
    var alGuardar: (Plano) -> Unit = {}
    var alPrefs: (Prefs) -> Unit = {}
    var alUi: () -> Unit = {}
    var alAviso: (String) -> Unit = {}
    var alGesto: () -> Unit = {}           // gesture(): mover el búfer ya pintado; render diferido
    var alTinta: (Muestra, Muestra) -> Unit = { _, _ -> } // inkTo(): un segmento nuevo, sin redibujar el plano
    var alCancelarTinta: () -> Unit = {}

    fun snap(): List<Forma> = deepCopy(shapes)
    fun commit() { undoS.add(snap()); if (undoS.size > 100) undoS.removeAt(0); redoS = ArrayList() }
    fun save() = alGuardar(this)
    fun changed() { computeAtt(); save(); ui(); render() }
    fun byId(id: Int?): Forma? = shapes.firstOrNull { it.id == id }
    fun sel() = byId(selId)

    fun norm(s: Forma): Forma { if (s.att.isEmpty()) s.att = mutableListOf(); return s }

    // ---------- uniones: soldar y muros en T ----------
    fun computeAtt() {
        for (s in shapes) {
            s.att = mutableListOf(); if (s.closed) continue
            for (end in 0..1) {
                val E = if (end != 0) s.pts[s.pts.size - 1] else s.pts[0]; var found: Union? = null
                for (h in shapes) {
                    if (h === s) continue
                    val v = h.pts.indexOfFirst { D(it, E) < 1e-4 }; if (v >= 0) { found = Union(end, h.id, v = v); break }
                    for (j in 0 until segN(h)) { val r = nearOnSeg(h, j, E); if (r.d < 1e-4 && r.t > 1e-4 && r.t < 1 - 1e-4) { found = Union(end, h.id, seg = j, t = r.t); break } }
                    if (found != null) break
                }
                if (found != null) s.att.add(found)
            }
        }
    }

    fun follow(ids: Set<Int>, depth: Int = 0) {
        if (depth > 6) return; val moved = LinkedHashSet<Int>()
        for (s in shapes) {
            if (s.id in ids) continue
            for (a in s.att) {
                if (a.host !in ids) continue; val h = byId(a.host) ?: continue
                val E = if (a.end != 0) s.pts[s.pts.size - 1] else s.pts[0]
                val T = if (a.v != null) h.pts.getOrNull(a.v) else if (a.seg != null && a.seg < segN(h)) nearOnSeg(h, a.seg, E).p else null
                if (T == null) continue
                val dx = T.x - E.x; val dy = T.y - E.y
                if (Js.hypot(dx, dy) > 1e-9) { s.pts = s.pts.map { tr(it, dx, dy) }.toMutableList(); moved.add(s.id) }
                break
            }
        }
        if (moved.isNotEmpty()) follow(LinkedHashSet(ids).apply { addAll(moved) }, depth + 1)
    }

    fun weld(sh: Forma): Forma {
        var cur = sh; val tol = 1e-6
        var pass = 0
        while (pass < 2 && !cur.closed) {
            var hit = false
            for (o in shapes) {
                if (o === cur || o.closed) continue
                val cs = cur.pts[0]; val ce = cur.pts[cur.pts.size - 1]; val os = o.pts[0]; val oe = o.pts[o.pts.size - 1]
                var A: Forma? = null; var B: Forma? = null
                if (D(ce, os) < tol) { A = cur; B = o } else if (D(ce, oe) < tol) { A = cur; B = reversed(o) }
                else if (D(cs, oe) < tol) { A = o; B = cur } else if (D(cs, os) < tol) { A = reversed(o); B = cur }
                if (A == null || B == null) continue
                cur = Forma(o.id, false, (A.pts + B.pts.drop(1)).toMutableList(), (A.bulge + B.bulge).toMutableList(),
                    (A.ths + B.ths).toMutableList(), (A.fixed + B.fixed).toMutableList(), o.seed, mutableListOf())
                val oo = o; shapes = shapes.filter { it !== oo }.toMutableList(); hit = true; break
            }
            if (!hit) break
            pass++
        }
        if (!cur.closed && cur.pts.size > 3 && D(cur.pts[0], cur.pts[cur.pts.size - 1]) < tol) { cur.pts.removeAt(cur.pts.size - 1); cur.closed = true }
        return cur
    }

    /** A vértices; si no, sobre un lado (unión en T). */
    fun snapEnds(sh: Forma) {
        if (sh.closed) return; val tol = 22 / view.z
        for (e in 0..1) {
            val idx = if (e != 0) sh.pts.size - 1 else 0; val E = sh.pts[idx]; var best: Pt? = null; var bd = tol
            for (o in shapes) for (v in o.pts) { val d = D(v, E); if (d < bd) { bd = d; best = v } }
            if (best == null) { bd = tol * .8; for (o in shapes) for (j in 0 until segN(o)) { val r = nearOnSeg(o, j, E); if (r.d < bd) { bd = r.d; best = r.p } } }
            val b = best ?: continue
            if (e == 0) { val dx = b.x - E.x; val dy = b.y - E.y; sh.pts = sh.pts.map { tr(it, dx, dy) }.toMutableList() } else sh.pts[idx] = b
        }
        if (!sh.closed && sh.pts.size > 3 && D(sh.pts[0], sh.pts[sh.pts.size - 1]) < 1e-6) { sh.pts.removeAt(sh.pts.size - 1); sh.closed = true }
    }

    // ---------- vista ----------
    fun toS(p: Pt) = Pt(p.x * view.z + view.x, p.y * view.z + view.y)
    fun toW(p: Pt) = Pt((p.x - view.x) / view.z, (p.y - view.y) / view.z)
    fun resize(w: Double, h: Double) { W = w; H = h; render() }
    fun fit() {
        if (shapes.isEmpty()) { view = Vista(W / 2, H / 2, 60.0); render(); return }
        var x0 = 1e9; var y0 = 1e9; var x1 = -1e9; var y1 = -1e9
        for (s in shapes) for (p in dense(s, .1)) { x0 = Js.min(x0, p.x); y0 = Js.min(y0, p.y); x1 = Js.max(x1, p.x); y1 = Js.max(y1, p.y) }
        val t = if (W <= 820) 130.0 else 84.0; val b = 76.0
        val z = Js.min(Js.min((W - 170) / Js.max(x1 - x0, .5), (H - t - b - 110) / Js.max(y1 - y0, .5)), 400.0)
        view = Vista(W / 2 - (x0 + x1) / 2 * z, (t + H - b) / 2 - (y0 + y1) / 2 * z, z); render()
    }
    fun zoomAt(px: Double, py: Double, f: Double) {
        val z = Js.min(Js.max(view.z * f, 3.0), 2000.0)
        view.x = px - (px - view.x) * z / view.z; view.y = py - (py - view.y) * z / view.z; view.z = z
    }

    // ---------- dibujo ----------
    fun noise(s: Double, seed: Double) = sin(s * 1.7 + seed) * .55 + sin(s * 4.3 + seed * 2.1) * .3 + sin(s * 9.1 + seed * .7) * .15

    private fun fillOutline(c: Lienzo, o: List<DoubleArray>) {
        if (o.size < 3) return
        c.beginPath(); c.moveTo(o[0][0], o[0][1])
        for (i in 1 until o.size) c.quadraticCurveTo(o[i - 1][0], o[i - 1][1], (o[i - 1][0] + o[i][0]) / 2, (o[i - 1][1] + o[i][1]) / 2)
        c.closePath(); c.fill()
    }

    fun inkPath(c: Lienzo, P0: List<Pt>, size: Double, seed: Double, over: Boolean) {
        var P = P0
        if (P.size < 2) return
        if (over && P.size == 2) {
            val L = D(P[0], P[1]); val o = Js.min(5.0, L * .08); val d = if (L == 0.0 || L.isNaN()) 1.0 else L
            val ux = (P[1].x - P[0].x) / d; val uy = (P[1].y - P[0].y) / d
            P = listOf(Pt(P[0].x - ux * o, P[0].y - uy * o), Pt(P[1].x + ux * o, P[1].y + uy * o))
        }
        val pts = ArrayList<DoubleArray>(); var acc = 0.0
        for (i in 0 until P.size - 1) {
            val a = P[i]; val b = P[i + 1]; val L = D(a, b); val k = Js.max(1.0, Js.ceil(L / 9)).let { if (it.isNaN()) 1.0 else it }.toInt()
            val Ld = if (L == 0.0 || L.isNaN()) 1.0 else L
            val nx = -(b.y - a.y) / Ld; val ny = (b.x - a.x) / Ld
            for (j in (if (i != 0) 1 else 0)..k) { val t = j.toDouble() / k; val s = (acc + L * t) / view.z * 3; val w = noise(s, seed) * .9
                pts.add(doubleArrayOf(a.x + (b.x - a.x) * t + nx * w, a.y + (b.y - a.y) * t + ny * w, .5)) }
            acc += L
        }
        val tot = pts.size
        pts.forEachIndexed { i, q -> q[2] = .42 + .28 * sin(Math.PI * i / (if (tot - 1 == 0) 1 else tot - 1)) + noise(i * .3, seed) * .05 }
        fillOutline(c, PerfectFreehand.getStroke(pts, PerfectFreehand.Opciones(size = size, thinning = .55, smoothing = .55, streamline = .15,
            simulatePressure = false, last = true, startTaper = 0.0, startCap = true, endTaper = Js.min(14.0, acc * .15))))
    }

    fun inkPoly(c: Lienzo, p: Poli, size: Double, seed: Double) {
        val m = segN(p)
        for (i in 0 until m) { val (a, b, bu) = segAB(p, i); inkPath(c, segPts(a, b, bu, 4 / view.z).map { toS(it) }, size, seed + i * 3.7, bu == 0.0) }
    }

    fun hostTh(a: Union): Double {
        val h = byId(a.host) ?: return 0.0
        if (a.seg != null) return thAt(h, a.seg)
        val m = segN(h); val v = a.v ?: return 0.0
        return Js.max(thAt(h, v), thAt(h, ((v - 1 + m) % m)))
    }
    fun tAtt(s: Forma, end: Int): Union? = s.att.firstOrNull { it.end == end && hostTh(it) > 0 }

    private fun ringPath(c: Lienzo, ring: List<Pt>) { ring.forEachIndexed { i, q -> if (i != 0) c.lineTo(q.x, q.y) else c.moveTo(q.x, q.y) } }

    fun fillShape(c: Lienzo, s: Forma) {
        if (!hasWall(s)) return
        val L = offsetPoly(s, 1); val R = offsetPoly(s, -1)
        val dl = dense(L, 3 / view.z).map { toS(it) }; val dr = dense(R, 3 / view.z).map { toS(it) }
        c.fillStyle(Lienzo.PATRON); c.beginPath()
        if (s.closed) { for (ring in listOf(dl, dr)) { ringPath(c, ring); c.closePath() }; c.fill(evenOdd = true) }
        else { ringPath(c, dl + dr.reversed()); c.closePath(); c.fill() }
    }

    fun inkShape(c: Lienzo, s: Forma) {
        c.fillStyle("#111"); c.strokeStyle("#111")
        if (!hasWall(s)) { inkPoly(c, s, 3.0, s.seed); return }
        val L = offsetPoly(s, 1); val R = offsetPoly(s, -1); inkPoly(c, L, 2.6, s.seed); inkPoly(c, R, 2.6, s.seed + 11)
        if (!s.closed) {
            val n = s.pts.size - 1
            if (thAt(s, 0) != 0.0 && tAtt(s, 0) == null) inkPath(c, listOf(toS(L.pts[0]), toS(R.pts[0])), 2.4, s.seed + 5, true)
            if (thAt(s, n - 1) != 0.0 && tAtt(s, 1) == null) inkPath(c, listOf(toS(L.pts[n]), toS(R.pts[n])), 2.4, s.seed + 7, true)
        }
    }

    /** Limpia la unión en T: abre la cara del muro anfitrión. */
    fun patchT(c: Lienzo, s: Forma) {
        for (end in 0..1) {
            val a = tAtt(s, end) ?: continue; val hth = hostTh(a); val sth = if (end != 0) thAt(s, segN(s) - 1) else thAt(s, 0); if (sth == 0.0) continue
            val E = if (end != 0) s.pts[s.pts.size - 1] else s.pts[0]; val u = endDir(s, end); val nx = -u.y; val ny = u.x
            val hw = sth / 2 - .6 / view.z; val dd = hth / 2 + 1.6 / view.z
            val Q = listOf(Pt(E.x + nx * hw, E.y + ny * hw), Pt(E.x + nx * hw + u.x * dd, E.y + ny * hw + u.y * dd),
                Pt(E.x - nx * hw + u.x * dd, E.y - ny * hw + u.y * dd), Pt(E.x - nx * hw, E.y - ny * hw)).map { toS(it) }
            c.fillStyle(Lienzo.PATRON); c.beginPath(); ringPath(c, Q); c.closePath(); c.fill()
        }
    }

    fun drawDims(c: Lienzo, s: Forma) {
        val m = segN(s); val P = if (s.closed) dense(s, .05) else null; val font = "\"Architects Daughter\",cursive"
        for (i in 0 until m) {
            val (a, b, bu) = segAB(s, i); val A = toS(a); val B = toS(b); val L = D(A, B); if (L < 30) continue
            val ux = (B.x - A.x) / L; val uy = (B.y - A.y) / L; var nx = -uy; var ny = ux; val mid: Pt
            if (bu != 0.0) {
                val k = arcInfo(a, b, bu); mid = toS(k.M)
                val r = Js.hypot(mid.x - (A.x + B.x) / 2, mid.y - (A.y + B.y) / 2).let { if (it == 0.0 || it.isNaN()) 1.0 else it }
                nx = (mid.x - (A.x + B.x) / 2) / r; ny = (mid.y - (A.y + B.y) / 2) / r
            } else {
                mid = Pt((A.x + B.x) / 2, (A.y + B.y) / 2)
                if (P != null && inPoly(toW(Pt(mid.x + nx * 4, mid.y + ny * 4)), P)) { nx = -nx; ny = -ny }
            }
            val tw0 = thAt(s, i) * view.z / 2; val off = tw0 + (if (bu != 0.0) 14 else 20); val e = ed; val act = e != null && e.id == s.id && e.i == i
            c.strokeStyle(if (act) "#000" else "#555"); c.lineWidth(if (act) 1.6 else 1.0); c.beginPath()
            if (bu == 0.0) {
                val g = tw0 + 4; val ee = off + 5
                c.moveTo(A.x + nx * g, A.y + ny * g); c.lineTo(A.x + nx * ee, A.y + ny * ee); c.moveTo(B.x + nx * g, B.y + ny * g); c.lineTo(B.x + nx * ee, B.y + ny * ee)
                val p1 = Pt(A.x + nx * off, A.y + ny * off); val p2 = Pt(B.x + nx * off, B.y + ny * off)
                c.moveTo(p1.x - ux * 6, p1.y - uy * 6); c.lineTo(p2.x + ux * 6, p2.y + uy * 6)
                for (q in listOf(p1, p2)) { c.moveTo(q.x - 4 * (ux + nx), q.y - 4 * (uy + ny)); c.lineTo(q.x + 4 * (ux + nx), q.y + 4 * (uy + ny)) }
            }
            c.stroke()
            val v = D(a, b)
            val fx = s.fixed.getOrElse(i) { false }
            val txt = if (bu != 0.0) "⌒ ${Js.toFixed(v, 2)}  R ${Js.toFixed(arcInfo(a, b, bu).R, 2)}" else (if (fx) "" else "~") + Js.toFixed(v, 2)
            var ang = Js.atan2(uy, ux); if (ang > Math.PI / 2 - 1e-3) ang -= Math.PI else if (ang <= -Math.PI / 2) ang += Math.PI
            val cx = mid.x + nx * (off + 11); val cy = mid.y + ny * (off + 11)
            c.save(); c.translate(cx, cy); c.rotate(ang); c.font("${if (fx) 700 else 400} 16px $font"); val tw = c.measureText(txt)
            if (act) { c.fillStyle("#000"); c.beginPath(); c.roundRect(-tw / 2 - 7, -13.0, tw + 14, 26.0, 7.0); c.fill(); c.fillStyle("#fff") }
            else { c.fillStyle("rgba(255,255,255,.88)"); c.fillRect(-tw / 2 - 4, -11.0, tw + 8, 22.0); c.fillStyle(if (fx) "#000" else "#666") }
            c.textAlign("center"); c.textBaseline("middle"); c.fillText(txt, 0.0, 1.0); c.restore()
            labels.add(Etiqueta(cx, cy, ang, Js.max(tw + 16, 48.0), 36.0, s.id, i, nx, ny))
        }
        if (s.closed && P != null) {
            val ar = abs(areaOf(P)); var gx = 0.0; var gy = 0.0; P.forEach { gx += it.x; gy += it.y }; val g = toS(Pt(gx / P.size, gy / P.size))
            if (ar * view.z * view.z > 6000) { c.font("15px $font"); c.fillStyle("#444"); c.textAlign("center"); c.textBaseline("middle"); c.fillText("${Js.toFixed(ar, 2)} m²", g.x, g.y) }
        }
    }

    /** Dibuja el plano completo en el lienzo dado (en la web: en el búfer). */
    fun pintar(c: Lienzo, dpr: Double = 1.0) {
        c.setTransform(dpr, 0.0, 0.0, dpr, 0.0, 0.0); c.fillStyle("#fff"); c.fillRect(0.0, 0.0, W, H)
        val step = if (view.z >= 25) 1 else 5; val gp = step * view.z; c.fillStyle("#cfcfcf")
        var x = ((view.x % gp) + gp) % gp
        while (x < W) { var y = ((view.y % gp) + gp) % gp; while (y < H) { c.fillRect(x - 1, y - 1, 2.0, 2.0); y += gp }; x += gp }
        labels = ArrayList()
        for (s in shapes) fillShape(c, s)
        for (s in shapes) inkShape(c, s)
        for (s in shapes) if (!s.closed) patchT(c, s)
        ed?.let { e -> byId(e.id)?.let { s ->
            val (a, b, bu) = segAB(s, e.i); val P = segPts(a, b, bu, 3 / view.z).map { toS(it) }
            c.strokeStyle("rgba(0,0,0,.16)"); c.lineWidth(12 + thAt(s, e.i) * view.z); c.lineCap("round"); c.beginPath(); ringPath(c, P); c.stroke()
        } }
        for (s in shapes) drawDims(c, s)
        val sh = sel()
        if (sh != null && ed == null) {
            c.strokeStyle("#000"); c.lineWidth(1.0); c.setLineDash(listOf(5.0, 5.0)); c.beginPath(); ringPath(c, dense(sh, 3 / view.z).map { toS(it) })
            if (sh.closed) c.closePath(); c.stroke(); c.setLineDash(emptyList())
            for (v in sh.pts) { val q = toS(v); c.beginPath(); c.arc(q.x, q.y, 7.0, 0.0, 7.0); c.fillStyle("#fff"); c.fill(); c.lineWidth(2.0); c.stroke() }
        }
        ed?.let { e -> byId(e.id)?.let { s ->
            val (a, b) = segAB(s, e.i); val F = toS(if (e.anc == "b") b else a); val M = toS(if (e.anc == "b") a else b)
            c.fillStyle("#000"); c.beginPath(); c.moveTo(F.x, F.y - 9); c.lineTo(F.x + 9, F.y); c.lineTo(F.x, F.y + 9); c.lineTo(F.x - 9, F.y); c.closePath(); c.fill()
            c.beginPath(); c.arc(M.x, M.y, 7.0, 0.0, 7.0); c.fillStyle("#fff"); c.fill(); c.lineWidth(2.0); c.strokeStyle("#000"); c.stroke()
        } }
        c.fillStyle("#111"); val bx = 16.0; val by = H - 22; c.fillRect(bx, by, gp, 2.5); c.fillRect(bx, by - 6, 2.0, 10.0); c.fillRect(bx + gp - 2, by - 6, 2.0, 10.0)
        c.font("600 12px system-ui,sans-serif"); c.textAlign("left"); c.textBaseline("alphabetic"); c.fillText("$step m", bx + gp + 6, by + 4)
        if (shapes.isEmpty()) {
            c.textAlign("center"); c.fillStyle("#8a8a8a"); c.font("24px \"Architects Daughter\",cursive")
            c.fillText("Dibuja un muro o un cuarto con el lápiz", W / 2, H / 2 - 10); c.font("16px \"Architects Daughter\",cursive")
            c.fillText("Al soltar se vuelve polígono · toca una cota para escribir la medida", W / 2, H / 2 + 22)
        }
    }

    /** Vista con la que se pintó el búfer por última vez (para mover el búfer en gestos). */
    var rv: Vista? = null
    fun render() { pintar(lienzo); rv = view.copy(); alPintar() }

    // ---------- entrada ----------
    private val ptrs = LinkedHashMap<Int, Pt>()
    var mode: String? = null; private set
    var stroke: MutableList<Muestra>? = null; private set
    private var penP = false; private var last: Pt? = null; private var pinchD = 0.0; private var pinchM = Pt(0.0, 0.0); private var pinchV = Vista()
    private var dragI = -1; private var downAt: Pt? = null; private var erased = false
    val punteros: Int get() = ptrs.size

    fun hitLabel(x: Double, y: Double): Etiqueta? {
        for (k in labels.indices.reversed()) {
            val L = labels[k]; val dx = x - L.cx; val dy = y - L.cy
            val lx = dx * cos(-L.ang) - dy * sin(-L.ang); val ly = dx * sin(-L.ang) + dy * cos(-L.ang)
            if (abs(lx) < L.w / 2 && abs(ly) < L.h / 2) return L
        }
        return null
    }

    fun hitShape(x: Double, y: Double): Forma? {
        val w = toW(Pt(x, y)); val tol = 16 / view.z; var best: Forma? = null; var bd = tol
        for (s in shapes) for (j in 0 until segN(s)) { val d = nearOnSeg(s, j, w).d - thAt(s, j) / 2; if (d < bd) { bd = d; best = s } }
        return best
    }

    private fun inkTo(q: Muestra) { val st = stroke ?: return; val a = st[st.size - 1]; st.add(q); alTinta(a, q) }

    fun erase(p: Pt) {
        val s = hitShape(p.x, p.y) ?: return
        if (!erased) { commit(); erased = true }
        shapes = shapes.filter { it !== s }.toMutableList(); if (selId == s.id) selId = null; changed()
    }

    /** pointerdown. tipo: "pen", "touch" o "mouse"; boton: 0 principal, 1 central, 2 secundario. */
    fun down(id: Int, x: Double, y: Double, tipo: String, boton: Int = 0, presion: Double = .5) {
        val p = Pt(x, y); val touch = tipo == "touch"
        if (touch && mode == "draw" && penP) return
        if (popVisible) { popVisible = false; alUi(); return }
        ptrs[id] = p
        if (ptrs.size == 2 && touch) {
            if (mode == "draw") { stroke = null; alCancelarTinta(); alPintar() }
            mode = "pinch"; val (a, b) = ptrs.values.toList()
            pinchD = D(a, b); pinchM = Pt((a.x + b.x) / 2, (a.y + b.y) / 2); pinchV = view.copy(); return
        }
        if (tool == "pan" || boton == 1 || boton == 2 || (touch && !prefs.finger)) { mode = "pan"; last = p; return }
        if (tool == "erase") { mode = "erase"; erased = false; erase(p); return }
        val L = hitLabel(p.x, p.y); if (L != null) { mode = null; openPad(L.id, L.i); return }
        if (ed != null) closePad(true)
        val s = sel()
        if (s != null) { val w = toW(p); val vi = s.pts.indexOfFirst { D(it, w) < 16 / view.z }; if (vi >= 0) { commit(); mode = "drag"; dragI = vi; return } }
        mode = "draw"; penP = tipo == "pen"; downAt = p
        stroke = mutableListOf(Muestra(p.x, p.y, if (penP) Js.o0(presion).let { if (it == 0.0) .5 else it } else .5))
    }

    /** pointermove (o pointerrawupdate) con sus muestras agrupadas, en orden. */
    fun move(id: Int, x: Double, y: Double, presion: Double = .5, muestras: List<Muestra> = emptyList()) {
        if (!ptrs.containsKey(id)) return; val p = Pt(x, y); ptrs[id] = p
        when (mode) {
            "draw" -> if (stroke != null) for (q in (if (muestras.isNotEmpty()) muestras else listOf(Muestra(x, y, presion))))
                inkTo(Muestra(q.x, q.y, if (penP) (if (q.p == 0.0 || q.p.isNaN()) .5 else q.p) else .5))
            "pan" -> { val l = last!!; view.x += p.x - l.x; view.y += p.y - l.y; last = p; alGesto() }
            "pinch" -> if (ptrs.size >= 2) {
                val (a, b) = ptrs.values.toList(); val d = D(a, b); val m = Pt((a.x + b.x) / 2, (a.y + b.y) / 2)
                val k = Js.min(Js.max(pinchV.z * d / pinchD, 3.0), 2000.0) / pinchV.z
                view.z = pinchV.z * k; view.x = m.x - (pinchM.x - pinchV.x) * k; view.y = m.y - (pinchM.y - pinchV.y) * k; alGesto()
            }
            "drag" -> { val s = sel(); if (s != null) { s.pts[dragI] = toW(p); follow(setOf(s.id)); render() } }
            "erase" -> erase(p)
        }
    }

    /** pointerup / pointercancel. */
    fun up(id: Int) {
        if (!ptrs.containsKey(id)) return; ptrs.remove(id)
        val st = stroke
        if (mode == "draw" && st != null) {
            val d0 = downAt!!
            val moved = st.fold(0.0) { m, q -> Js.max(m, D(Pt(q.x, q.y), d0)) }
            if (moved < 7) { val s = hitShape(d0.x, d0.y); selId = if (s != null && s.id != selId) s.id else null; stroke = null; ui(); render(); mode = null; return }
            val sh = recognize(st, view, prefs); stroke = null
            if (sh != null) { commit(); soltar(sh); selId = null; changed() } else render()
        } else if (mode == "drag") changed()
        else if (mode == "pan" || mode == "pinch") { if (ptrs.isEmpty()) render() }
        if (ptrs.isEmpty()) mode = null else if (mode == "pinch" && ptrs.size == 1) { mode = "pan"; last = ptrs.values.first() }
    }

    /** Lo que pasa con un trazo reconocido al soltar el lápiz (grosor, uniones, soldar). */
    fun soltar(r: Reconocido, seed: Double = rnd() * 100): Forma {
        val sh = Forma(0, r.closed, r.pts, r.bulge, r.bulge.map { curTh }.toMutableList(), r.bulge.map { false }.toMutableList(), seed, mutableListOf())
        snapEnds(sh); sh.id = nextId++; val w = weld(sh); shapes.add(w); return w
    }

    fun wheel(x: Double, y: Double, deltaY: Double) { zoomAt(x, y, Js.exp(-deltaY * .0015)); alGesto() }

    // ---------- teclado flotante ----------
    fun openPad(id: Int, i: Int) {
        if (ed != null) closePad(true); if (byId(id) == null) return
        commit(); selId = null
        ed = Edicion(id, i, snap(), snap(), "len", LinkedHashMap(), "", true, prefs.anc)
        setupPad(); padVisible = true; render(); placePad(); ui()
    }
    private fun edS() = byId(ed!!.id)!!
    fun curVal(f: String): Double { val e = ed!!; val s = edS(); val c = segLen(s, e.i); val bu = Js.o0(s.bulge.getOrNull(e.i)); return if (f == "len") c else if (f == "ang") angOf(s, e.i) else bu * c / 2 }

    fun camposDe(s: Forma, i: Int) = if (Js.o0(s.bulge.getOrNull(i)) != 0.0) listOf("len" to "Cuerda", "sag" to "Flecha") else listOf("len" to "Longitud", "ang" to "Ángulo")

    private fun setupPad() {
        val e = ed!!; val s = edS(); val F = camposDe(s, e.i)
        if (F.none { it.first == e.f }) e.f = "len"
        e.str = Js.toFixed(curVal(e.f), if (e.f == "ang") 1 else 2); e.fresh = true
    }

    fun teclado(): EstadoTeclado? {
        val e = ed ?: return null; val s = byId(e.id) ?: return null; val i = e.i
        val titulo = "Lado ${i + 1} de ${segN(s)}" + (if (thAt(s, i) != 0.0) " · muro ${Js.numToString(Js.round(thAt(s, i) * 100))} cm" else "")
        return EstadoTeclado(titulo, camposDe(s, i), e.f, Js.o0(s.bulge.getOrNull(i)) != 0.0, e.anc, e.str.ifEmpty { "0" }, e.fresh, if (e.f == "ang") "°" else "m")
    }

    fun applyPad() {
        val e = ed!!
        shapes = deepCopy(e.base); val s = edS(); val i = e.i; val V = e.vals
        V["len"]?.let { if (it > 0) { setLen(s, i, it, e.anc); s.fixed[i] = true } }
        V["ang"]?.let { if (it.isFinite()) setAng(s, i, it, e.anc) }
        V["sag"]?.let { if (it.isFinite()) { val c = segLen(s, i); if (c > 0) s.bulge[i] = 2 * it / c } }
        follow(setOf(s.id)); render()
    }
    fun bake() { applyPad(); ed!!.base = snap(); ed!!.vals.clear() }

    fun key(k: String) {
        val e = ed ?: return
        if (k == "ok") return closePad(true)
        if (k == "curve") { bake(); val s = edS(); s.bulge[e.i] = if (Js.o0(s.bulge.getOrNull(e.i)) != 0.0) 0.0 else .3; e.base = snap(); setupPad(); render(); return }
        if (e.fresh && k != "back" && k != "neg") { e.str = ""; e.fresh = false }
        when (k) {
            "back" -> { e.str = if (e.fresh) "" else e.str.dropLast(1); e.fresh = false }
            "neg" -> { e.str = if (e.str.startsWith("-")) e.str.substring(1) else "-" + e.str; e.fresh = false }
            "." -> { if (!e.str.contains('.')) e.str = (if (e.str == "" || e.str == "-") e.str + "0" else e.str) + "." }
            else -> if (e.str.replace(Regex("[-.]"), "").length < 7) e.str += k
        }
        val v = Js.parseFloat(e.str); if (v.isFinite()) { e.vals[e.f] = v; applyPad() }
    }

    fun closePad(ok: Boolean) {
        val e = ed ?: return
        if (!ok) { shapes = deepCopy(e.start); if (undoS.isNotEmpty()) undoS.removeAt(undoS.size - 1) }
        else if (undoS.isNotEmpty() && snap() == undoS[undoS.size - 1]) undoS.removeAt(undoS.size - 1)
        ed = null; padVisible = false; changed()
    }

    /** Cambiar Longitud/Ángulo/Cuerda/Flecha. */
    fun elegirCampo(f: String) {
        val e = ed ?: return; val s = byId(e.id) ?: return
        if (camposDe(s, e.i).none { it.first == f }) return
        e.f = f; e.str = Js.toFixed(curVal(f), if (f == "ang") 1 else 2); e.fresh = true; alUi()
    }

    /** Qué extremo queda fijo (Inicio = "a", Final = "b"). */
    fun elegirAncla(a: String) { val e = ed ?: return; e.anc = a; prefs.anc = a; alPrefs(prefs); applyPad(); alUi() }

    /** Junto a la cota, sin tapar el lado que editas. */
    fun placePad() {
        val pw = padW; val ph = padH; val m = 12.0; val topM = if (W <= 820) 124.0 else 72.0; val botM = 70.0
        val e = ed ?: return; val s = edS(); val (a, b, bu) = segAB(s, e.i)
        class Caja(val x0: Double, val y0: Double, val x1: Double, val y1: Double, val l: Etiqueta?)
        fun box(): Caja {
            val P = segPts(a, b, bu, .05).map { toS(it) }.toMutableList(); val l = labels.firstOrNull { it.id == s.id && it.i == e.i }
            if (l != null) P.add(Pt(l.cx, l.cy))
            val g = 14 + thAt(s, e.i) * view.z / 2
            return Caja(P.minOf { it.x } - g, P.minOf { it.y } - g, P.maxOf { it.x } + g, P.maxOf { it.y } + g, l)
        }
        fun ov(r: Caja, q: Caja) = Js.max(0.0, Js.min(r.x1, q.x1) - Js.max(r.x0, q.x0)) * Js.max(0.0, Js.min(r.y1, q.y1) - Js.max(r.y0, q.y0))
        fun pick(): Pair<Caja, Caja> {
            val B = box(); val L = B.l ?: Etiqueta((B.x0 + B.x1) / 2, (B.y0 + B.y1) / 2, 0.0, 0.0, 0.0, 0, 0, 0.0, -1.0); val gap = 18.0
            val cx = L.cx; val cy = L.cy
            val C = listOf(
                Pt(cx + L.nx * (gap + pw / 2) - pw / 2, cy + L.ny * (gap + ph / 2) - ph / 2),
                Pt(B.x1 + gap, cy - ph / 2), Pt(B.x0 - gap - pw, cy - ph / 2), Pt(cx - pw / 2, B.y1 + gap), Pt(cx - pw / 2, B.y0 - gap - ph),
                Pt(B.x1 + gap, B.y0 - ph / 3), Pt(B.x0 - gap - pw, B.y0 - ph / 3), Pt(B.x1 + gap, B.y1 - ph * 2 / 3), Pt(B.x0 - gap - pw, B.y1 - ph * 2 / 3))
            var best: Caja? = null; var bs = 1e18
            for (q in C) {
                val x = Js.min(Js.max(q.x, m), W - m - pw); val y = Js.min(Js.max(q.y, topM), H - botM - ph)
                val r = Caja(x, y, x + pw, y + ph, null)
                val sc = ov(r, B) * 1e6 + Js.hypot(x + pw / 2 - cx, y + ph / 2 - cy); if (sc < bs) { bs = sc; best = r }
            }
            return best!! to B
        }
        var (best, B) = pick()
        if (ov(best, B) > 0) { // no cabe junto: desplazar el plano lo justo
            val gap2 = 24.0
            val bcx = (B.x0 + B.x1) / 2; val bcy = (B.y0 + B.y1) / 2; val left = bcx > W / 2
            val tx = if (left) (W - pw - m - gap2) / 2 else pw + m + gap2 + (W - pw - m - gap2) / 2
            view.x += tx - bcx; view.y += (topM + H - botM) / 2 - bcy; render(); best = pick().first
        }
        padPos = best.x0 to best.y0
    }

    /** Arrastrar el teclado por su barra. */
    fun moverPad(x: Double, y: Double) { padPos = Js.min(Js.max(x, 0.0), W - padW) to Js.min(Js.max(y, 0.0), H - padH) }

    // ---------- barra ----------
    fun ui() = alUi()

    fun estadoUi(): EstadoUi {
        val s = sel(); val e = ed; val es = e?.let { byId(it.id) }
        val th = if (es != null) thAt(es, e.i) else if (s != null) (if (s.ths.all { it == s.ths[0] }) s.ths[0] else -1.0) else curTh
        var txt: String? = null
        if (s != null) {
            val u = s.ths.all { it == s.ths[0] }
            txt = (if (u) (if (s.ths[0] != 0.0) "Muro ${Js.numToString(Js.round(s.ths[0] * 100))} cm" else "Línea") else "Muros mixtos") +
                (if (s.closed) " · cerrado" else "") + " · ${segN(s)} lados"
        }
        return EstadoUi(tool, th, undoS.isNotEmpty(), redoS.isNotEmpty(), s != null && e == null, txt)
    }

    fun elegirHerramienta(t: String) { tool = t; if (t != "pen") { selId = null; render() }; ui() }

    fun elegirGrosor(v: Double) {
        curTh = v
        val e = ed
        if (e != null) { bake(); edS().ths[e.i] = v; e.base = snap(); setupPad(); render(); ui(); return } // grosor del lado que editas
        val s = sel()
        if (s != null && s.ths.any { it != v }) { commit(); s.ths = s.ths.map { v }.toMutableList(); changed() } else ui()
    }

    fun deshacer() { if (ed != null) closePad(false); if (undoS.isEmpty()) return; redoS.add(snap()); shapes = deepCopy(undoS.removeAt(undoS.size - 1)); selId = null; changed() }
    fun rehacer() { if (redoS.isEmpty()) return; undoS.add(snap()); shapes = deepCopy(redoS.removeAt(redoS.size - 1)); selId = null; changed() }
    fun borrarSeleccion() { val s = sel() ?: return; commit(); shapes = shapes.filter { it !== s }.toMutableList(); selId = null; changed() }
    fun quitarSeleccion() { selId = null; ui(); render() }
    fun acercar() { zoomAt(W / 2, H / 2, 1.4); render() }
    fun alejar() { zoomAt(W / 2, H / 2, 1 / 1.4); render() }
    fun hojaNueva() { popVisible = false; if (shapes.isEmpty()) return; commit(); shapes = mutableListOf(); selId = null; changed(); alAviso("Hoja nueva · con deshacer la recuperas") }

    /** Arranque (final de app.js): preferencias, plano guardado o de ejemplo, uniones, encuadre. */
    fun arrancar(w: Double, h: Double, guardado: Pair<List<Forma>, Int>? = null, prefsGuardadas: Prefs? = null) {
        if (prefsGuardadas != null) prefs = prefsGuardadas.copy()
        if (guardado != null) { shapes = guardado.first.toMutableList(); nextId = guardado.second }
        else { sample(); alAviso("Plano de ejemplo · toca una cota para corregirla") }
        computeAtt(); resize(w, h); fit(); ui()
    }

    /** Teclado físico (keydown). Devuelve true si la tecla se usó. */
    fun teclaFisica(k: String, ctrl: Boolean = false, shift: Boolean = false): Boolean {
        if (ed != null) {
            when {
                k.length == 1 && k[0] in '0'..'9' -> key(k)
                k == "." || k == "," -> key(".")
                k == "Backspace" -> key("back")
                k == "-" -> key("neg")
                k == "Enter" -> key("ok")
                k == "Escape" -> closePad(false)
                else -> return false
            }
            return true
        }
        var usada = false
        if (ctrl && k == "z") { if (shift) { if (redoS.isNotEmpty()) rehacer() } else { if (undoS.isNotEmpty()) deshacer() }; usada = true }
        if ((k == "Delete" || k == "Backspace") && sel() != null) { borrarSeleccion(); usada = true }
        return usada
    }

    fun sample() {
        shapes = mutableListOf(
            Forma(1, true, mutableListOf(Pt(0.0, 0.0), Pt(6.0, 0.0), Pt(6.0, 4.2), Pt(0.0, 4.2)), mutableListOf(0.0, -.22, 0.0, 0.0), mutableListOf(.15, .15, .15, .15), mutableListOf(true, true, true, true), 7.0),
            Forma(2, false, mutableListOf(Pt(3.6, 0.0), Pt(3.6, 2.4)), mutableListOf(0.0), mutableListOf(.10), mutableListOf(true), 23.0),
            Forma(3, false, mutableListOf(Pt(1.2, 4.2), Pt(1.2, 3.3)), mutableListOf(0.0), mutableListOf(0.0), mutableListOf(false), 41.0),
        ); nextId = 4
    }
}
