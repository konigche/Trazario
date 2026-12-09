package trazario.core

import trazario.core.Js.abs

/**
 * Un cuarto: cada espacio cerrado que forman los muros y las líneas, aunque sean de trazos distintos (un cuarto partido
 * por un divisorio da dos cuartos). [linea] es el contorno sobre las líneas dibujadas; [libre] el área libre, ya sin
 * la banda de los muros que entra al cuarto; [area] es la de [libre] (m²), menos lo que ocupen muros sueltos adentro.
 * [dueno] es el trazo cerrado que lo contiene (el más chico), o null.
 */
class Cuarto(val linea: List<Pt>, val libre: List<Pt>, val area: Double, val dueno: Int?) {
    /** Un punto dentro del cuarto, lejos de sus bordes (para la etiqueta y para tocarlo). */
    val centro: Pt by lazy { Cuartos.centroDe(libre.ifEmpty { linea }) }
}

object Cuartos {
    /**
     * Centros ya calculados por contorno (2.4): al soltar un trazo los cuartos se recalculan todos, pero solo los que
     * cambiaron de forma necesitan su polylabel (era ~20 % del tiempo de soltar en una casa de 9 cuartos).
     */
    private val centros = LinkedHashMap<List<Pt>, Pt>(64, .75f, true)
    @Volatile var guardarCentros = true
    fun centroDe(P: List<Pt>): Pt {
        if (!guardarCentros) return polylabel(P, .02)
        synchronized(centros) { centros[P]?.let { return it } }
        val c = polylabel(P, .02)
        synchronized(centros) { centros[P] = c; if (centros.size > 512) centros.remove(centros.keys.first()) }
        return c
    }
    private class Seg(val a: Pt, val b: Pt, val forma: Forma, val lado: Int)
    private class Arista(val u: Int, val v: Int, val seg: Seg)

    /** Cuartos de la planta. Lo que no cierra (líneas sueltas, puntas que no llegan) no forma cuarto. */
    fun calcular(shapes: List<Forma>): List<Cuarto> {
        // 1) lados como segmentos (los arcos en pedazos)
        val segs = ArrayList<Seg>()
        for (s in shapes) for (j in 0 until segN(s)) {
            val (a, b, bu) = segAB(s, j)
            if (D(a, b) < 1e-6) continue
            if (bu == 0.0) segs.add(Seg(a, b, s, j))
            else { val P = segPts(a, b, bu, Js.max(D(a, b) / 24, .02)); for (q in 0 until P.size - 1) if (D(P[q], P[q + 1]) > 1e-9) segs.add(Seg(P[q], P[q + 1], s, j)) }
        }
        if (segs.size < 3) return emptyList()
        // 2) cortes: cruces y puntas que caen sobre otro segmento (5 mm)
        val cortes = Array(segs.size) { arrayListOf(0.0, 1.0) }
        for (i in segs.indices) for (k in i + 1 until segs.size) {
            val A = segs[i]; val B = segs[k]
            cruceSegmentos(A.a, A.b, B.a, B.b)?.let { P -> cortes[i].add(param(A, P)); cortes[k].add(param(B, P)) }
            for (E in listOf(B.a, B.b)) cerca(A, E)?.let { cortes[i].add(it) }
            for (E in listOf(A.a, A.b)) cerca(B, E)?.let { cortes[k].add(it) }
        }
        // 3) nodos (1 mm) y aristas únicas
        val nodos = ArrayList<Pt>(); val rejilla = HashMap<Long, MutableList<Int>>()
        fun clave(x: Long, y: Long) = x * 73856093L xor y * 19349663L
        fun nodo(p: Pt): Int {
            val gx = Math.floor(p.x / 1e-3).toLong(); val gy = Math.floor(p.y / 1e-3).toLong()
            for (dx in -1L..1L) for (dy in -1L..1L) rejilla[clave(gx + dx, gy + dy)]?.forEach { if (D(nodos[it], p) < 1e-3) return it }
            nodos.add(p); rejilla.getOrPut(clave(gx, gy)) { ArrayList() }.add(nodos.size - 1); return nodos.size - 1
        }
        val aristas = ArrayList<Arista>(); val vistas = HashSet<Long>()
        for ((i, s) in segs.withIndex()) {
            val ts = cortes[i].filter { it in 0.0..1.0 }.sorted()
            var prev = nodo(punto(s, ts[0]))
            for (q in 1 until ts.size) {
                val cur = nodo(punto(s, ts[q])); if (cur == prev) continue
                val k = Math.min(prev, cur).toLong() * 1_000_000L + Math.max(prev, cur)
                if (vistas.add(k)) aristas.add(Arista(prev, cur, s))
                prev = cur
            }
        }
        // 4) se quitan las puntas sueltas (nodos de grado 1), una y otra vez; se guardan para restar su banda
        val vivas = BooleanArray(aristas.size) { true }
        val grado = IntArray(nodos.size); for (e in aristas) { grado[e.u]++; grado[e.v]++ }
        val sueltas = ArrayList<Arista>()
        var cambio = true
        while (cambio) { cambio = false
            for ((i, e) in aristas.withIndex()) if (vivas[i] && (grado[e.u] == 1 || grado[e.v] == 1)) {
                vivas[i] = false; grado[e.u]--; grado[e.v]--; sueltas.add(e); cambio = true } }
        // 5) vecinos ordenados por ángulo y recorrido de caras
        val vec = Array(nodos.size) { ArrayList<Pair<Int, Int>>() } // (vecino, arista)
        for ((i, e) in aristas.withIndex()) if (vivas[i]) { vec[e.u].add(e.v to i); vec[e.v].add(e.u to i) }
        for (n in nodos.indices) vec[n].sortBy { (m, _) -> Js.atan2(nodos[m].y - nodos[n].y, nodos[m].x - nodos[n].x) }
        val usada = HashSet<Long>()
        class Ciclo(val nodos: List<Int>, val aristas: List<Int>, val area: Double)
        val ciclos = ArrayList<Ciclo>()
        for (n0 in nodos.indices) for ((m0, _) in vec[n0]) {
            if (!usada.add(n0.toLong() * 1_000_000L + m0)) continue
            val ns = arrayListOf(n0); val es = ArrayList<Int>()
            var u = n0; var v = m0; var guard = 0
            es.add(vec[u].first { it.first == v }.second)
            while (guard++ < 100_000) {
                val L = vec[v]; val idx = L.indexOfFirst { it.first == u }
                val (w, e) = L[(idx - 1 + L.size) % L.size]
                u = v; v = w
                if (u == n0 && v == m0) break
                ns.add(u); es.add(e)
                if (!usada.add(u.toLong() * 1_000_000L + v)) break
            }
            ciclos.add(Ciclo(ns, es, areaOf(ns.map { nodos[it] })))
        }
        // 6) por componente, la cara de mayor área es la de afuera (sentido contrario a las demás)
        val comp = IntArray(nodos.size) { it }
        fun raiz(x: Int): Int { var r = x; while (comp[r] != r) r = comp[r]; var y = x; while (comp[y] != r) { val z = comp[y]; comp[y] = r; y = z }; return r }
        for ((i, e) in aristas.withIndex()) if (vivas[i]) comp[raiz(e.u)] = raiz(e.v)
        val afuera = HashMap<Int, Ciclo>()
        for (c in ciclos) { val r = raiz(c.nodos[0]); val a = afuera[r]; if (a == null || abs(c.area) > abs(a.area)) afuera[r] = c }
        val acotados = ciclos.filter { c -> afuera[raiz(c.nodos[0])] !== c && abs(c.area) > 1e-4 && Js.sign(c.area) != Js.sign(afuera[raiz(c.nodos[0])]!!.area) }
        // 7) área libre de cada cuarto
        val cerrados = shapes.filter { it.closed }.map { it to dense(it, .05) }
        val r = ArrayList<Cuarto>()
        for (c in acotados) {
            val P = c.nodos.map { nodos[it] }; val sg = if (c.area > 0) 1.0 else -1.0
            val dist = DoubleArray(P.size)
            for (q in P.indices) {
                val p = P[q]; val nq = P[(q + 1) % P.size]; val sgm = aristas[c.aristas[q]].seg
                val L = D(p, nq); if (L < 1e-12) continue
                // normal hacia adentro del cuarto y cuánto entra la banda del muro de ese lado
                val inx = -(nq.y - p.y) / L * sg; val iny = (nq.x - p.x) / L * sg
                val sL = D(sgm.a, sgm.b); val nsx = -(sgm.b.y - sgm.a.y) / sL; val nsy = (sgm.b.x - sgm.a.x) / sL
                val (mas, menos) = alcance(sgm.forma, sgm.lado)
                val entra = if (inx * nsx + iny * nsy > 0) mas else menos
                dist[q] = sg * entra
            }
            val libre = if (dist.all { it == 0.0 }) P else simplificar(offsetPolyD(Poli(P.toMutableList(), MutableList(P.size) { 0.0 }, true), dist).pts, P, c.area)
            var area = abs(areaOf(libre))
            // muros sueltos (puntas) adentro: se resta su huella
            for (e in sueltas) { val m = Pt((nodos[e.u].x + nodos[e.v].x) / 2, (nodos[e.u].y + nodos[e.v].y) / 2)
                if (inPoly(m, P)) area -= D(nodos[e.u], nodos[e.v]) * thAt(e.seg.forma, e.seg.lado) }
            // huecos: otra red entera adentro (una columna, un ducto)
            for ((rr, a) in afuera) { if (rr == raiz(c.nodos[0])) continue
                val Q = a.nodos.map { nodos[it] }; if (abs(a.area) < abs(c.area) && inPoly(Q[0], P)) area -= abs(a.area) }
            val g = Pt(P.sumOf { it.x } / P.size, P.sumOf { it.y } / P.size)
            val dueno = cerrados.filter { (_, D) -> inPoly(centroDentro(P, g), D) }.minByOrNull { abs(areaOf(it.second)) }?.first?.id
            r.add(Cuarto(P, libre, Js.max(0.0, area), dueno))
        }
        return r
    }

    private fun param(s: Seg, P: Pt): Double { val dx = s.b.x - s.a.x; val dy = s.b.y - s.a.y; return ((P.x - s.a.x) * dx + (P.y - s.a.y) * dy) / (dx * dx + dy * dy) }
    private fun punto(s: Seg, t: Double) = Pt(s.a.x + (s.b.x - s.a.x) * t, s.a.y + (s.b.y - s.a.y) * t)
    /** Si E cae sobre s (a menos de 5 mm), su parámetro. */
    private fun cerca(s: Seg, E: Pt): Double? { val t = param(s, E); if (t <= 0 || t >= 1) return null; return if (D(punto(s, t), E) < .005) t else null }

    /** Un punto del cuarto que de seguro está adentro (el centroide de un cuarto en L puede caer afuera). */
    private fun centroDentro(P: List<Pt>, g: Pt): Pt = if (inPoly(g, P)) g else polylabel(P, .05)

    /** Si el desplazamiento volteó el polígono (cuarto más angosto que sus muros), se queda vacío. */
    private fun simplificar(L: List<Pt>, P: List<Pt>, areaLinea: Double): List<Pt> =
        if (Js.sign(areaOf(L)) != Js.sign(areaLinea) || abs(areaOf(L)) > abs(areaLinea) + 1e-9) emptyList() else L
}
