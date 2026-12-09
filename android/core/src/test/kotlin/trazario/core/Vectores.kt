package trazario.core

import kotlinx.serialization.json.*
import java.io.File

/** Utilidades para leer los vectores de testdata/ (generados con la web) y compararlos. */
object Vectores {
    val dir: File = File(System.getProperty("trazario.testdata") ?: "../../testdata")

    fun leer(nombre: String): JsonObject = Json.parseToJsonElement(File(dir, "$nombre/$nombre.json").readText()).jsonObject
    private val fuzz: JsonObject? by lazy { System.getProperty("trazario.fuzz")?.let { Json.parseToJsonElement(File(it).readText()).jsonObject } }
    /** Casos de testdata/; con -Ptrazario.fuzz, además los casos aleatorios de ese archivo. */
    fun casos(nombre: String): List<JsonObject> = leer(nombre)["casos"]!!.jsonArray.map { it.jsonObject } +
        (fuzz?.get(nombre)?.jsonArray?.map { it.jsonObject } ?: emptyList())

    val JsonElement.d: Double get() = jsonPrimitive.double
    val JsonElement.i: Int get() = jsonPrimitive.int
    val JsonElement.s: String get() = jsonPrimitive.content
    val JsonElement.b: Boolean get() = jsonPrimitive.boolean
    fun JsonElement?.esNulo() = this == null || this is JsonNull

    fun pt(e: JsonElement) = Pt(e.jsonObject["x"]!!.d, e.jsonObject["y"]!!.d)

    fun forma(e: JsonElement): Forma {
        val o = e.jsonObject
        return Forma(o["id"]?.i ?: 0, o["closed"]!!.b, o["pts"]!!.jsonArray.map(::pt).toMutableList(),
            o["bulge"]!!.jsonArray.map { it.d }.toMutableList(),
            (o["ths"]?.jsonArray?.map { it.d } ?: emptyList()).toMutableList(),
            (o["fixed"]?.jsonArray?.map { it.b } ?: emptyList()).toMutableList(),
            o["seed"]?.d ?: 0.0,
            (o["att"]?.jsonArray?.map { union(it) } ?: emptyList()).toMutableList())
    }
    fun union(e: JsonElement): Union { val o = e.jsonObject
        return Union(o["end"]!!.i, o["host"]!!.i, o["v"]?.takeUnless { it is JsonNull }?.i, o["seg"]?.takeUnless { it is JsonNull }?.i, o["t"]?.takeUnless { it is JsonNull }?.d) }

    fun vista(e: JsonElement) = Vista(e.jsonObject["x"]!!.d, e.jsonObject["y"]!!.d, e.jsonObject["z"]!!.d)

    // ---------- a JSON (para comparar con la misma forma que guarda la web) ----------
    fun j(v: Double): JsonPrimitive = JsonPrimitive(v)
    fun j(p: Pt): JsonObject = buildJsonObject { put("x", p.x); put("y", p.y) }
    fun jPts(l: List<Pt>): JsonArray = JsonArray(l.map { j(it) })
    fun j(u: Union): JsonObject = buildJsonObject { put("end", u.end); put("host", u.host); u.v?.let { put("v", it) }; u.seg?.let { put("seg", it) }; u.t?.let { put("t", it) } }
    fun j(s: Forma): JsonObject = buildJsonObject {
        put("id", s.id); put("closed", s.closed); put("pts", jPts(s.pts)); put("bulge", JsonArray(s.bulge.map { j(it) }))
        put("ths", JsonArray(s.ths.map { j(it) })); put("fixed", JsonArray(s.fixed.map { JsonPrimitive(it) })); put("seed", s.seed)
        put("att", JsonArray(s.att.map { j(it) }))
    }
    fun j(p: Poli): JsonObject = buildJsonObject { put("pts", jPts(p.pts)); put("bulge", JsonArray(p.bulge.map { j(it) })); put("closed", p.closed) }

    /** Compara JSON con tolerancia numérica relativa; devuelve la primera diferencia o null. */
    fun dif(esperado: JsonElement?, real: JsonElement?, tol: Double, ruta: String = "$", ignorar: Set<String> = emptySet()): String? {
        if (esperado.esNulo() && real.esNulo()) return null
        if (esperado.esNulo() || real.esNulo()) return "$ruta: esperado $esperado, real $real"
        when (esperado) {
            is JsonObject -> {
                if (real !is JsonObject) return "$ruta: esperado objeto, real $real"
                for (k in esperado.keys + real.keys) { if (k in ignorar) continue
                    dif(esperado[k], real[k], tol, "$ruta.$k", ignorar)?.let { return it } }
                return null
            }
            is JsonArray -> {
                if (real !is JsonArray) return "$ruta: esperado arreglo, real $real"
                if (esperado.size != real.size) return "$ruta: tamaño ${esperado.size} ≠ ${real.size}\n  esperado ${esperado.toString().take(400)}\n  real     ${real.toString().take(400)}"
                for (k in esperado.indices) dif(esperado[k], real[k], tol, "$ruta[$k]", ignorar)?.let { return it }
                return null
            }
            is JsonPrimitive -> {
                val r = real as? JsonPrimitive ?: return "$ruta: esperado $esperado, real $real"
                val a = esperado.doubleOrNull; val b = r.doubleOrNull
                if (!esperado.isString && !r.isString && a != null && b != null) {
                    if (a == b) return null
                    val e = kotlin.math.abs(a - b); val m = maxOf(1.0, kotlin.math.abs(a), kotlin.math.abs(b))
                    return if (e <= tol * m) null else "$ruta: esperado $a, real $b (dif $e)"
                }
                return if (esperado.content == r.content) null else "$ruta: esperado ${esperado.content}, real ${r.content}"
            }
            else -> return "$ruta: tipo desconocido"
        }
    }
}
