package trazario.core

import kotlinx.serialization.json.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import trazario.core.Vectores.b
import trazario.core.Vectores.d
import trazario.core.Vectores.dif
import trazario.core.Vectores.esNulo
import trazario.core.Vectores.forma
import trazario.core.Vectores.i
import trazario.core.Vectores.j
import trazario.core.Vectores.jPts
import trazario.core.Vectores.pt
import trazario.core.Vectores.s
import trazario.core.Vectores.vista

/** Paridad con la web: cada caso de testdata/ debe dar lo mismo en Kotlin. */
class ParidadTest {
    private fun reporta(nombre: String, fallas: List<String>, total: Int) {
        if (fallas.isNotEmpty()) fail<Unit>("$nombre: ${fallas.size} de $total casos difieren. Primeros:\n" + fallas.take(5).joinToString("\n\n"))
        println("$nombre: $total casos idénticos")
    }

    @Test fun geometria() {
        val casos = Vectores.casos("geometria"); val fallas = ArrayList<String>()
        for ((n, c) in casos.withIndex()) {
            val s = forma(c["forma"]!!); val w = pt(c["w"]!!); val m = segN(s)
            val segs = buildJsonArray { for (i in 0 until m) { val (a, b, bu) = segAB(s, i); add(buildJsonObject {
                put("arcInfo", if (bu != 0.0) arcInfo(a, b, bu).let { k -> buildJsonObject { put("C", j(k.C)); put("R", k.R); put("a0", k.a0); put("sw", k.sw); put("M", j(k.M)) } } else JsonNull)
                put("segPts", jPts(segPts(a, b, bu, .1)))
                put("nearOnSeg", nearOnSeg(s, i, w).let { r -> buildJsonObject { put("t", r.t); put("d", r.d); put("p", j(r.p)) } })
                put("pointAt", jPts(listOf(0.0, .25, .5, 1.0).map { pointAt(s, i, it) })); put("segLen", segLen(s, i)); put("angOf", angOf(s, i))
            }) } }
            val P = dense(s, .05)
            val real = buildJsonObject {
                put("forma", j(s)); put("w", j(w)); put("segs", segs)
                put("offsetPoly", JsonArray(listOf(j(offsetPoly(s, 1)), j(offsetPoly(s, -1))))); put("dense", jPts(dense(s, .2))); put("areaOf", areaOf(P))
                put("inPoly", if (s.closed) JsonArray(listOf(w, s.pts[0]).map { JsonPrimitive(inPoly(it, P)) }) else JsonNull)
                put("reversed", if (s.closed) JsonNull else j(reversed(s)))
                put("endDir", if (s.closed) JsonNull else jPts(listOf(endDir(s, 0), endDir(s, 1))))
            }
            dif(c, real, 1e-9)?.let { fallas.add("caso $n: $it") }
        }
        reporta("geometría", fallas, casos.size)
    }

    @Test fun reconocimiento() {
        val casos = Vectores.casos("reconocimiento"); val fallas = ArrayList<String>()
        for ((n, c) in casos.withIndex()) {
            val tr = c["trazo"]!!.jsonArray.map { val a = it.jsonArray; Muestra(a[0].d, a[1].d, .5) }
            val r = recognize(tr, vista(c["vista"]!!), Prefs(k = c["k"]!!.d, orto = c["orto"]!!.b))
            val real = r?.let { buildJsonObject { put("pts", jPts(it.pts)); put("bulge", JsonArray(it.bulge.map { b -> j(b) })); put("closed", it.closed) } }
            dif(c["resultado"], real, 1e-9)?.let { fallas.add("caso $n (${c["nombre"]!!.s}, k=${c["k"]}, orto=${c["orto"]}): $it") }
        }
        reporta("reconocimiento", fallas, casos.size)
    }

    @Test fun solver() {
        val casos = Vectores.casos("solver"); val fallas = ArrayList<String>()
        for ((n, c) in casos.withIndex()) {
            val s = forma(c["forma"]!!); val i = c["lado"]!!.i; val v = c["valor"]!!.d; val anc = c["ancla"]!!.s
            if (c["op"]!!.s == "len") setLen(s, i, v, anc) else setAng(s, i, v, anc)
            val real = buildJsonObject { put("pts", jPts(s.pts)); put("fixed", JsonArray(s.fixed.map { JsonPrimitive(it) })) }
            dif(c["resultado"], real, 1e-9)?.let { fallas.add("caso $n (${c["op"]} lado $i → $v, ancla $anc): $it") }
        }
        reporta("solver", fallas, casos.size)
    }

    @Test fun uniones() {
        val casos = Vectores.casos("uniones"); val fallas = ArrayList<String>()
        for ((n, c) in casos.withIndex()) {
            val A = Plano(compat = true); A.view = vista(c["vista"]!!); A.prefs = Prefs(k = c["k"]!!.d, orto = c["orto"]!!.b)
            var falla: String? = null
            for ((k, paso) in c["pasos"]!!.jsonArray.withIndex()) {
                val p = paso.jsonObject; A.curTh = p["curTh"]!!.d
                val tr = p["trazo"]!!.jsonArray.map { val a = it.jsonArray; Muestra(a[0].d, a[1].d, .5) }
                recognize(tr, A.view, A.prefs)?.let { A.soltar(it, seed = 50.0); A.computeAtt() }
                val real = buildJsonObject { put("shapes", JsonArray(A.shapes.map { j(it) })); put("nextId", A.nextId) }
                falla = dif(buildJsonObject { put("shapes", p["shapes"]!!); put("nextId", p["nextId"]!!) }, real, 1e-9)?.let { "paso $k: $it" }
                if (falla != null) break
            }
            if (falla == null && A.shapes.isNotEmpty()) { val s = A.shapes[0]; setLen(s, 0, segLen(s, 0) * 1.2, "a"); A.follow(setOf(s.id)); A.computeAtt()
                falla = dif(c["trasEditar"], JsonArray(A.shapes.map { j(it) }), 1e-9)?.let { "tras editar: $it" } }
            falla?.let { fallas.add("caso $n: $it") }
        }
        reporta("uniones", fallas, casos.size)
    }

    @Test fun dxf() {
        val casos = Vectores.casos("dxf"); val fallas = ArrayList<String>()
        for ((n, c) in casos.withIndex()) {
            val A = Plano(compat = true); A.shapes = c["shapes"]!!.jsonArray.map(::forma).toMutableList(); A.computeAtt()
            val real = buildDXF(A); val esp = c["dxf"]!!.s
            if (real != esp) {
                val a = esp.split("\r\n"); val b = real.split("\r\n"); val k = (0 until minOf(a.size, b.size)).firstOrNull { a[it] != b[it] } ?: minOf(a.size, b.size)
                fallas.add("caso $n: línea $k: esperado '${a.getOrNull(k)}', real '${b.getOrNull(k)}' (contexto: ${a.subList(maxOf(0, k - 6), k)})")
            }
        }
        reporta("dxf", fallas, casos.size)
    }
}
