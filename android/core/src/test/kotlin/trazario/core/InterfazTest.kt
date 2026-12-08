package trazario.core

import kotlinx.serialization.json.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import trazario.core.Vectores.d
import trazario.core.Vectores.dif
import trazario.core.Vectores.esNulo
import trazario.core.Vectores.forma
import trazario.core.Vectores.i
import trazario.core.Vectores.j
import trazario.core.Vectores.s
import trazario.core.Vectores.vista

/** Paridad de la parte interactiva: dibujo del plano, teclado flotante y escenarios con punteros. */
class InterfazTest {
    private fun reporta(nombre: String, fallas: List<String>, total: Int) {
        if (fallas.isNotEmpty()) fail<Unit>("$nombre: ${fallas.size} de $total casos difieren. Primeros:\n" + fallas.take(4).joinToString("\n\n"))
        println("$nombre: $total casos idénticos")
    }

    /** Como crearApp() del oráculo: 1100×820, plano de ejemplo, Math.random con semilla. */
    private fun app(semilla: Int): Plano {
        val A = Plano(rnd = mulberry32(semilla), compat = true); A.arrancar(1100.0, 820.0); return A
    }

    private fun jOp(op: List<Any>): JsonArray = buildJsonArray {
        add("c0")
        for (a in op) when (a) {
            is Double -> add(a); is Int -> add(a); is String -> add(a)
            is List<*> -> add(JsonArray(a.map { JsonPrimitive(it as Double) }))
            else -> add(a.toString())
        }
    }

    private fun jLabel(l: Etiqueta) = buildJsonObject { put("cx", l.cx); put("cy", l.cy); put("ang", l.ang); put("w", l.w); put("h", l.h); put("id", l.id); put("i", l.i); put("nx", l.nx); put("ny", l.ny) }

    @Test fun dibujo() {
        val casos = Vectores.casos("dibujo"); val fallas = ArrayList<String>()
        for (c in casos) {
            val e = c["estado"]!!.jsonObject
            val A = app(4)
            A.shapes = e["shapes"]!!.jsonArray.map(::forma).toMutableList(); A.view = vista(e["view"]!!)
            A.selId = e["selId"]?.takeUnless { it is JsonNull }?.i
            val ed = e["ed"]?.takeUnless { it is JsonNull }?.jsonObject
            if (ed != null) A.ed = Edicion(ed["id"]!!.i, ed["i"]!!.i, A.snap(), A.snap(), "len", LinkedHashMap(), "", true, ed["anc"]!!.s)
            val g = Grabador(); A.pintar(g)
            val real = buildJsonObject { put("ops", JsonArray(g.ops.map { jOp(it) })); put("labels", JsonArray(A.labels.map { jLabel(it) })) }
            val esp = buildJsonObject { put("ops", c["ops"]!!); put("labels", c["labels"]!!) }
            // las órdenes de la web vienen redondeadas a 6 decimales
            dif(esp, real, 2e-6)?.let { fallas.add("${c["nombre"]!!.s}: $it") }
        }
        reporta("dibujo", fallas, casos.size)
    }

    private fun estado(A: Plano): JsonObject {
        val ed = A.ed; val t = A.teclado()
        return buildJsonObject {
            put("shapes", JsonArray(A.shapes.map { j(it) })); put("nextId", A.nextId); put("selId", A.selId?.let { JsonPrimitive(it) } ?: JsonNull)
            put("tool", A.tool); put("curTh", A.curTh); put("view", buildJsonObject { put("x", A.view.x); put("y", A.view.y); put("z", A.view.z) })
            put("undo", A.undoS.size); put("redo", A.redoS.size)
            put("prefs", buildJsonObject { put("k", A.prefs.k); put("orto", A.prefs.orto); put("finger", A.prefs.finger); put("anc", A.prefs.anc) })
            put("ed", if (ed == null) JsonNull else buildJsonObject { put("id", ed.id); put("i", ed.i); put("f", ed.f); put("str", ed.str); put("fresh", ed.fresh); put("anc", ed.anc)
                put("vals", buildJsonObject { for ((k, v) in ed.vals) put(k, v) }) })
            put("padTexto", t?.texto ?: ULTIMO_TEXTO[A] ?: "0.00"); put("padTitulo", t?.titulo ?: ULTIMO_TITULO[A] ?: "Lado 1")
            put("padPos", if (ed == null) JsonNull else A.padPos!!.let { (x, y) -> buildJsonArray { add(Js.numToString(x) + "px"); add(Js.numToString(y) + "px") } })
        }
    }
    // En la web el texto del teclado se queda escrito aunque se cierre: lo recordamos aquí.
    private val ULTIMO_TEXTO = HashMap<Plano, String>(); private val ULTIMO_TITULO = HashMap<Plano, String>()
    private fun recuerda(A: Plano) { A.teclado()?.let { ULTIMO_TEXTO[A] = it.texto; ULTIMO_TITULO[A] = it.titulo } }

    @Test fun teclado() {
        val casos = Vectores.casos("teclado"); val fallas = ArrayList<String>()
        for ((n, c) in casos.withIndex()) {
            val A = app(9); A.alUi = { recuerda(A) }
            val ab = c["abrir"]!!.jsonArray; A.openPad(ab[0].i, ab[1].i); recuerda(A)
            val pasos = c["pasos"]!!.jsonArray; var falla = dif(pasos[0], estado(A), 1e-9)?.let { "al abrir: $it" }
            for ((k, a) in c["acciones"]!!.jsonArray.map { it.s }.withIndex()) {
                if (falla != null) break
                when {
                    a.startsWith("anc:") -> A.elegirAncla(a.substring(4))
                    a.startsWith("f:") -> A.elegirCampo(a.substring(2))
                    a.startsWith("th:") -> A.elegirGrosor(a.substring(3).toDouble())
                    a == "cancel" -> A.closePad(false)
                    else -> A.key(a)
                }
                recuerda(A)
                falla = dif(pasos[k + 1], estado(A), 1e-9)?.let { "tras '$a' (acción $k de ${c["acciones"]}): $it" }
            }
            falla?.let { fallas.add("caso $n: $it") }
        }
        reporta("teclado", fallas, casos.size)
    }

    // ---------- escenarios con punteros ----------
    private fun trazoPoligono(r: () -> Double, vs: List<DoubleArray>, cerrar: Boolean, ru: Double): List<DoubleArray> = Trazos.poligono(r, vs, cerrar, ru)

    private fun puntero(A: Plano, tipo: String, x: Double, y: Double, id: Int = 1, ptype: String = "pen", presion: Double = .5) {
        when (tipo) { "down" -> A.down(id, x, y, ptype, 0, presion); "move" -> A.move(id, x, y, presion); "up" -> A.up(id) }
    }
    private fun trazo(A: Plano, tr: List<DoubleArray>, id: Int = 1, ptype: String = "pen") {
        puntero(A, "down", tr[0][0], tr[0][1], id, ptype)
        for (p in tr.drop(1)) puntero(A, "move", p[0], p[1], id, ptype)
        puntero(A, "up", tr.last()[0], tr.last()[1], id, ptype)
    }
    private fun pts(vararg p: Pair<Number, Number>) = p.map { doubleArrayOf(it.first.toDouble(), it.second.toDouble()) }

    @Test fun escenarios() {
        val casos = Vectores.casos("escenarios").associateBy { it["nombre"]!!.s }; val fallas = ArrayList<String>()
        val def: Map<String, (Plano) -> Unit> = linkedMapOf(
            "soldar-y-T" to { A -> A.hojaNueva(); A.elegirGrosor(.15)
                for (vs in listOf(pts(250 to 250, 600 to 252, 602 to 500), pts(604 to 503, 260 to 505), pts(258 to 500, 252 to 256), pts(420 to 252, 420 to 400), pts(600 to 252, 800 to 252)))
                    trazo(A, trazoPoligono(mulberry32(5), vs, false, 1.0)) },
            "tocar-selecciona-y-deselecciona" to { A -> puntero(A, "down", 500.0, 139.0); puntero(A, "up", 501.0, 139.0); puntero(A, "down", 500.0, 139.0); puntero(A, "up", 500.0, 140.0) },
            "tocar-cota-abre-teclado" to { A -> val L = A.labels[0]; puntero(A, "down", L.cx, L.cy); puntero(A, "up", L.cx, L.cy); A.key("5"); A.key("ok") },
            "deshacer-rehacer" to { A -> A.hojaNueva(); A.deshacer(); A.rehacer(); A.deshacer() },
            "borrador-arrastre" to { A -> A.elegirHerramienta("erase"); trazo(A, pts(300 to 139, 500 to 139, 700 to 139, 880 to 300, 880 to 500)) },
            "pan-con-dedo" to { A -> trazo(A, pts(400 to 400, 450 to 420, 500 to 440), 2, "touch") },
            "pellizco" to { A -> puntero(A, "down", 400.0, 400.0, 3, "touch"); puntero(A, "down", 600.0, 400.0, 4, "touch"); puntero(A, "move", 700.0, 400.0, 4, "touch"); puntero(A, "up", 700.0, 400.0, 4, "touch"); puntero(A, "up", 400.0, 400.0, 3, "touch") },
            "palma-mientras-dibuja" to { A -> puntero(A, "down", 300.0, 600.0); puntero(A, "move", 400.0, 600.0); puntero(A, "down", 500.0, 500.0, 7, "touch"); puntero(A, "move", 600.0, 602.0); puntero(A, "up", 600.0, 602.0) },
            "dibujar-con-dedo" to { A -> A.prefs.finger = true; trazo(A, trazoPoligono(mulberry32(8), pts(250 to 775, 650 to 775), false, 1.0), 9, "touch") },
            "arrastrar-vertice" to { A -> puntero(A, "down", 500.0, 139.0); puntero(A, "up", 500.0, 139.0); val v = A.toS(A.shapes[0].pts[1]); trazo(A, pts(v.x to v.y, v.x + 40 to v.y + 10, v.x + 80 to v.y + 20)) },
            "hoja-nueva-y-deshacer" to { A -> A.hojaNueva(); A.deshacer() },
            "grosor-a-seleccion" to { A -> puntero(A, "down", 500.0, 139.0); puntero(A, "up", 500.0, 139.0); A.elegirGrosor(.30) },
            "teclado-fisico" to { A -> A.openPad(1, 0); for (k in listOf("8", ",", "2", "Backspace", "5", "Enter")) A.teclaFisica(k) },
            "ctrl-z" to { A -> A.hojaNueva(); A.teclaFisica("z", ctrl = true) },
        )
        for ((nombre, f) in def) {
            val A = app(11); A.alUi = { recuerda(A) }; f(A); recuerda(A)
            val esp = casos[nombre]!!["final"]!!
            dif(esp, estado(A), 1e-9, ignorar = setOf("padTexto", "padTitulo"))?.let { fallas.add("$nombre: $it") }
        }
        reporta("escenarios", fallas, def.size)
    }
}

/** mulberry32, igual que tools/oraculo.mjs. */
fun mulberry32(seed: Int): () -> Double {
    var a = seed
    return {
        a = a + 0x6D2B79F5
        var t = imul(a xor (a ushr 15), 1 or a)
        t = (t + imul(t xor (t ushr 7), 61 or t)) xor t
        ((t xor (t ushr 14)).toLong() and 0xffffffffL).toDouble() / 4294967296.0
    }
}
private fun imul(a: Int, b: Int) = a * b
