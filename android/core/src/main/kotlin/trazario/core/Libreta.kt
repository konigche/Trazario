package trazario.core

import java.io.File
import java.io.FileOutputStream

/**
 * Libretas y hojas en disco (§5.3 y §6.5 del plan):
 *   raiz/libretas/<libreta>/libreta.json      nombre, fechas y orden de hojas
 *   raiz/libretas/<libreta>/hoja-<id>.json    una hoja (Formato.Hoja)
 *   raiz/papelera/<entrada>/                  lo borrado, 30 días
 *   raiz/prefs.json
 * Toda escritura es atómica: archivo temporal, sincronizar y renombrar.
 */
class Libretas(val raiz: File, val ahora: () -> Long = { System.currentTimeMillis() }) {
    data class InfoHoja(val id: String, val nombre: String, val modificada: Long, val clase: String = "planta")
    data class InfoLibreta(val id: String, val nombre: String, val creada: Long, val modificada: Long, val hojas: List<InfoHoja>)
    data class EnPapelera(val carpeta: String, val tipo: String, val nombre: String, val libreta: String, val hoja: String?, val borrada: Long)

    private val dirLibretas = File(raiz, "libretas")
    private val dirPapelera = File(raiz, "papelera")
    private var cuenta = 0

    init { dirLibretas.mkdirs(); dirPapelera.mkdirs() }

    fun nuevoId(): String = java.lang.Long.toString(ahora(), 36) + java.lang.Long.toString(((cuenta++ % 1296) + Math.random() * 1296 * 1296).toLong(), 36)

    // ---------- archivos ----------
    companion object {
        const val DIAS_PAPELERA = 30
        fun escribir(f: File, texto: String) {
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, f.name + ".tmp")
            FileOutputStream(tmp).use { o -> o.write(texto.toByteArray(Charsets.UTF_8)); o.flush(); try { o.fd.sync() } catch (_: Exception) {} }
            if (!tmp.renameTo(f)) { f.delete(); if (!tmp.renameTo(f)) throw java.io.IOException("No se pudo guardar ${f.name}") }
        }
        fun leer(f: File): String? = try { if (f.isFile) f.readText(Charsets.UTF_8) else null } catch (_: Exception) { null }
    }

    private fun dir(lid: String) = File(dirLibretas, lid)
    /** Carpeta de las fotos de las notas de una libreta (las comparten todas sus hojas). */
    fun fotos(lid: String) = File(dir(lid), "fotos")
    private fun archivoHoja(lid: String, hid: String) = File(dir(lid), "hoja-$hid.json")

    private fun meta(lid: String): MutableMap<String, Any?>? =
        leer(File(dir(lid), "libreta.json"))?.let { try { @Suppress("UNCHECKED_CAST") (JsonMin.parse(it) as? MutableMap<String, Any?>) } catch (_: JsonMin.Error) { null } }

    private fun guardarMeta(lid: String, m: Map<String, Any?>) = escribir(File(dir(lid), "libreta.json"), JsonMin.write(m))

    private fun ordenHojas(lid: String, m: Map<String, Any?>?): MutableList<String> {
        val orden = (m?.get("hojas") as? List<*>)?.mapNotNull { it as? String }?.toMutableList() ?: mutableListOf()
        // Hojas en la carpeta que no estén en el orden (por ejemplo, tras un corte de luz) se agregan al final.
        val enDisco = dir(lid).listFiles()?.mapNotNull { f -> Regex("^hoja-(.+)\\.json$").find(f.name)?.groupValues?.get(1) }?.sorted() ?: emptyList()
        orden.retainAll(enDisco.toSet()); for (h in enDisco) if (h !in orden) orden.add(h)
        return orden
    }

    // ---------- consultar ----------
    fun libretas(): List<InfoLibreta> = (dirLibretas.listFiles()?.filter { it.isDirectory } ?: emptyList()).mapNotNull { info(it.name) }
        .sortedByDescending { it.modificada }

    fun info(lid: String): InfoLibreta? {
        if (!dir(lid).isDirectory) return null
        val m = meta(lid)
        val hojas = ordenHojas(lid, m).map { hid ->
            val f = archivoHoja(lid, hid)
            val txt = leer(f)
            val nombre = txt?.let { Regex("\"nombre\":\"((?:[^\"\\\\]|\\\\.)*)\"").find(it)?.groupValues?.get(1)?.let { n -> JsonMin.parse("\"$n\"") as String } } ?: "Hoja"
            val clase = txt?.let { Regex("\"clase\":\"(\\w+)\"").find(it)?.groupValues?.get(1) }?.takeIf { it in Formato.CLASES } ?: "planta"
            InfoHoja(hid, nombre, f.lastModified(), clase)
        }
        val creada = (m?.get("creada") as? Number)?.toLong() ?: dir(lid).lastModified()
        val mod = maxOf((m?.get("modificada") as? Number)?.toLong() ?: creada, hojas.maxOfOrNull { it.modificada } ?: 0L)
        return InfoLibreta(lid, (m?.get("nombre") as? String)?.takeIf { it.isNotBlank() } ?: "Libreta", creada, mod, hojas)
    }

    fun cargarHoja(lid: String, hid: String): Formato.Hoja = leer(archivoHoja(lid, hid))?.let { Formato.leerHoja(it, hid) } ?: Formato.Hoja(hid, "Hoja")

    fun guardarHoja(lid: String, h: Formato.Hoja) { h.modificada = ahora(); escribir(archivoHoja(lid, h.id), Formato.hojaJson(h)) }

    // ---------- libretas ----------
    fun crearLibreta(nombre: String, primeraHoja: String = "Planta baja"): InfoLibreta {
        val lid = nuevoId(); val t = ahora()
        val h = Formato.Hoja(nuevoId(), primeraHoja, creada = t)
        guardarHoja(lid, h)
        guardarMeta(lid, linkedMapOf("v" to 1, "nombre" to nombre, "creada" to t, "modificada" to t, "hojas" to listOf(h.id)))
        return info(lid)!!
    }

    fun renombrarLibreta(lid: String, nombre: String) {
        val m = meta(lid) ?: linkedMapOf<String, Any?>("v" to 1, "creada" to ahora())
        m["nombre"] = nombre.trim().ifEmpty { "Libreta" }; m["modificada"] = ahora(); m["hojas"] = ordenHojas(lid, m); guardarMeta(lid, m)
    }

    fun duplicarLibreta(lid: String): InfoLibreta? {
        val i = info(lid) ?: return null; val nuevo = nuevoId(); val t = ahora()
        val hojas = i.hojas.map { h -> val c = cargarHoja(lid, h.id); val viejo = c.id; c.id = nuevoId(); c.undo.clear(); c.redo.clear(); viejo to c }
        // el calco apunta a la hoja copiada, no a la de la libreta original
        val mapa = hojas.associate { (v, c) -> v to c.id }
        for ((_, c) in hojas) { c.calco = c.calco?.let { mapa[it] }; guardarHoja(nuevo, c) }
        val ids = hojas.map { it.second.id }
        fotos(lid).takeIf { it.isDirectory }?.copyRecursively(fotos(nuevo), true)
        guardarMeta(nuevo, linkedMapOf("v" to 1, "nombre" to "${i.nombre} (copia)", "creada" to t, "modificada" to t, "hojas" to ids))
        return info(nuevo)
    }

    fun borrarLibreta(lid: String) {
        val i = info(lid) ?: return
        mandarAPapelera(dir(lid), linkedMapOf("tipo" to "libreta", "nombre" to i.nombre, "libreta" to lid, "borrada" to ahora()))
    }

    // ---------- hojas ----------
    fun crearHoja(lid: String, nombre: String, clase: String = "planta"): InfoHoja {
        val h = Formato.Hoja(nuevoId(), nombre, clase = clase.takeIf { it in Formato.CLASES } ?: "planta"); guardarHoja(lid, h)
        val m = meta(lid) ?: linkedMapOf<String, Any?>("v" to 1, "nombre" to "Libreta", "creada" to ahora())
        val orden = ordenHojas(lid, m); if (h.id !in orden) orden.add(h.id)
        m["hojas"] = orden; m["modificada"] = ahora(); guardarMeta(lid, m)
        return InfoHoja(h.id, nombre, ahora(), h.clase)
    }

    fun renombrarHoja(lid: String, hid: String, nombre: String) { val h = cargarHoja(lid, hid); h.nombre = nombre.trim().ifEmpty { "Hoja" }; guardarHoja(lid, h) }

    fun duplicarHoja(lid: String, hid: String): InfoHoja {
        val h = cargarHoja(lid, hid); val nuevo = nuevoId(); h.id = nuevo; h.nombre = "${h.nombre} (copia)"; h.undo.clear(); h.redo.clear(); h.creada = ahora()
        guardarHoja(lid, h)
        val m = meta(lid) ?: linkedMapOf<String, Any?>("v" to 1, "nombre" to "Libreta", "creada" to ahora())
        val orden = ordenHojas(lid, m); orden.remove(nuevo); orden.add(orden.indexOf(hid) + 1, nuevo)
        m["hojas"] = orden; m["modificada"] = ahora(); guardarMeta(lid, m)
        return InfoHoja(nuevo, h.nombre, ahora())
    }

    fun borrarHoja(lid: String, hid: String) {
        val f = archivoHoja(lid, hid); if (!f.isFile) return
        val nombre = cargarHoja(lid, hid).nombre
        val e = File(dirPapelera, "${ahora()}-$lid-$hid"); e.mkdirs()
        if (!f.renameTo(File(e, f.name))) { f.copyTo(File(e, f.name), true); f.delete() }
        escribir(File(e, "papelera.json"), JsonMin.write(linkedMapOf("tipo" to "hoja", "nombre" to nombre, "libreta" to lid, "hoja" to hid, "borrada" to ahora())))
        meta(lid)?.let { m -> m["hojas"] = ordenHojas(lid, m); m["modificada"] = ahora(); guardarMeta(lid, m) }
    }

    // ---------- papelera ----------
    private fun mandarAPapelera(origen: File, info: Map<String, Any?>) {
        val e = File(dirPapelera, "${ahora()}-${origen.name}")
        if (!origen.renameTo(e)) { origen.copyRecursively(e, true); origen.deleteRecursively() }
        escribir(File(e, "papelera.json"), JsonMin.write(info))
    }

    fun papelera(): List<EnPapelera> = (dirPapelera.listFiles()?.filter { it.isDirectory } ?: emptyList()).mapNotNull { d ->
        val m = leer(File(d, "papelera.json"))?.let { try { JsonMin.parse(it) as? Map<*, *> } catch (_: JsonMin.Error) { null } } ?: return@mapNotNull null
        EnPapelera(d.name, m["tipo"] as? String ?: "hoja", m["nombre"] as? String ?: "", m["libreta"] as? String ?: "", m["hoja"] as? String,
            (m["borrada"] as? Number)?.toLong() ?: d.lastModified())
    }.sortedByDescending { it.borrada }

    /** Devuelve lo borrado a su lugar. Si su libreta ya no existe, la hoja vuelve en una libreta nueva. */
    fun restaurar(e: EnPapelera): Boolean {
        val d = File(dirPapelera, e.carpeta); if (!d.isDirectory) return false
        File(d, "papelera.json").delete()
        if (e.tipo == "libreta") {
            var destino = dir(e.libreta); if (destino.exists()) destino = dir(nuevoId())
            if (!d.renameTo(destino)) { d.copyRecursively(destino, true); d.deleteRecursively() }
            return true
        }
        val hid = e.hoja ?: return false
        var lid = e.libreta
        if (!dir(lid).isDirectory) lid = crearLibretaVacia("Recuperada")
        val f = File(d, "hoja-$hid.json"); val destino = archivoHoja(lid, hid)
        if (!f.renameTo(destino)) { f.copyTo(destino, true) }
        d.deleteRecursively()
        meta(lid)?.let { m -> m["hojas"] = ordenHojas(lid, m); m["modificada"] = ahora(); guardarMeta(lid, m) }
        return true
    }

    private fun crearLibretaVacia(nombre: String): String {
        val lid = nuevoId(); val t = ahora(); dir(lid).mkdirs()
        guardarMeta(lid, linkedMapOf("v" to 1, "nombre" to nombre, "creada" to t, "modificada" to t, "hojas" to emptyList<String>()))
        return lid
    }

    fun borrarDePapelera(e: EnPapelera) { File(dirPapelera, e.carpeta).deleteRecursively() }

    /** Lo que lleva más de 30 días en la papelera se borra de verdad. */
    fun limpiarPapelera() {
        val limite = ahora() - DIAS_PAPELERA * 24L * 3600 * 1000
        for (e in papelera()) if (e.borrada < limite) borrarDePapelera(e)
    }

    // ---------- preferencias ----------
    fun prefs(): Prefs = Formato.leerPrefs(leer(File(raiz, "prefs.json")))
    fun guardarPrefs(p: Prefs) = escribir(File(raiz, "prefs.json"), Formato.prefsJson(p))
}
