package trazario.core

import java.io.File

/**
 * Respaldo de una libreta en una carpeta elegida por el usuario (Google Drive, OneDrive, Dropbox… vía el
 * selector de documentos de Android). Aquí solo se decide QUÉ escribir; la app lo escribe con SAF.
 *
 * En la carpeta elegida, dentro de Trazario/, queda:
 *   <Libreta>/<Hoja>.dxf, .dwg y .pdf     para abrir en la PC
 *   <Libreta>/datos/libreta.json          las hojas tal cual (para recuperar la libreta)
 *   <Libreta>/datos/hoja-<id>.json
 *   <Libreta>/datos/fotos/ (las fotos .jpg)
 *
 * Es incremental: raiz/respaldo/<libreta>.json recuerda la firma de cada archivo escrito en ese destino, así que
 * solo se suben las hojas que cambiaron y cada foto una sola vez. Los archivos que este respaldo escribió y ya no
 * existen (hoja borrada o renombrada) se borran del destino; nada más se toca.
 */
class Respaldo(private val L: Libretas) {
    /** Un archivo a escribir: ruta relativa a la carpeta de la libreta (["datos", "fotos"]), nombre y contenido perezoso. */
    class Archivo(val carpeta: List<String>, val nombre: String, val mime: String, val firma: String, val datos: () -> ByteArray) {
        val ruta: String get() = (carpeta + nombre).joinToString("/")
        override fun toString() = ruta
    }

    /** Lo pendiente de una libreta: qué escribir, qué borrar y en qué subcarpeta del destino. */
    class Plan(val lid: String, val carpeta: String, val escribir: List<Archivo>, val borrar: List<String>, val total: Int) {
        val vacio: Boolean get() = escribir.isEmpty() && borrar.isEmpty()
    }

    /** Exporta una hoja: (plano, nombre de la libreta, nombre de la hoja, formato) → bytes, o null si no se pudo. */
    fun interface Exportador { fun exportar(pl: Plano, libreta: String, hoja: String, formato: String): ByteArray? }

    companion object {
        const val OCTETOS = "application/octet-stream"
        fun mime(formato: String) = when (formato) { "pdf" -> "application/pdf"; "jpg" -> "image/jpeg"; else -> OCTETOS }

        /** Nombre válido en Drive, OneDrive y Windows. */
        fun limpio(s: String, siVacio: String): String =
            s.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "-").trim().trimEnd('.').take(80).ifEmpty { siVacio }

        /** Nombres únicos sin distinguir mayúsculas: el segundo "Planta" queda "Planta 2". */
        fun unicos(nombres: List<String>): List<String> {
            val usados = HashSet<String>()
            return nombres.map { n ->
                var c = n; var i = 2
                while (!usados.add(c.lowercase())) c = "$n ${i++}"
                c
            }
        }
    }

    private val dir get() = File(L.raiz, "respaldo")
    private fun archivoEstado(lid: String) = File(dir, "$lid.json")

    /** Carpeta de la libreta en el destino; si dos libretas se llaman igual, la segunda lleva parte de su id. */
    fun carpetaDe(lid: String): String? {
        val i = L.info(lid) ?: return null
        val base = limpio(i.nombre, "Libreta")
        val otra = L.libretas().any { it.id != lid && limpio(it.nombre, "Libreta").equals(base, true) && it.creada < i.creada }
        return if (otra) "$base (${lid.takeLast(4)})" else base
    }

    /** Firmas ya escritas en ese destino y carpeta; vacío si el destino o la carpeta cambiaron. */
    private fun estado(lid: String, destino: String, carpeta: String): Map<String, String> {
        val o = Libretas.leer(archivoEstado(lid))?.let { try { JsonMin.parse(it) as? Map<*, *> } catch (_: JsonMin.Error) { null } } ?: return emptyMap()
        if (o["destino"] != destino || o["carpeta"] != carpeta) return emptyMap()
        return (o["archivos"] as? Map<*, *>)?.entries?.mapNotNull { (k, v) -> if (k is String && v is String) k to v else null }?.toMap() ?: emptyMap()
    }

    /** Destino y carpeta del último respaldo de la libreta (para saber si la carpeta vieja quedó atrás). */
    fun ultimo(lid: String): Pair<String, Long>? {
        val o = Libretas.leer(archivoEstado(lid))?.let { try { JsonMin.parse(it) as? Map<*, *> } catch (_: JsonMin.Error) { null } } ?: return null
        val c = o["carpeta"] as? String ?: return null
        return c to ((o["cuando"] as? Number)?.toLong() ?: 0L)
    }

    /** Todo lo que debe existir en el destino para la libreta, con su firma. */
    fun archivos(lid: String, formatos: List<String>, version: String, exportar: Exportador): List<Archivo> {
        val i = L.info(lid) ?: return emptyList()
        val raizLib = File(File(L.raiz, "libretas"), lid)
        val r = ArrayList<Archivo>()
        fun firma(f: File) = "${f.length()}:${f.lastModified()}"
        val meta = File(raizLib, "libreta.json")
        if (meta.isFile) r.add(Archivo(listOf("datos"), "libreta.json", OCTETOS, firma(meta)) { meta.readBytes() })
        val nombres = unicos(i.hojas.map { limpio(it.nombre, "Hoja") })
        for ((k, hj) in i.hojas.withIndex()) {
            val f = File(raizLib, "hoja-${hj.id}.json"); if (!f.isFile) continue
            val fh = firma(f)
            r.add(Archivo(listOf("datos"), f.name, OCTETOS, fh) { f.readBytes() })
            val h = L.cargarHoja(lid, hj.id)
            if (h.shapes.isEmpty() && h.elems.isEmpty()) continue
            for (fmt in formatos) {
                // la exportación depende de la hoja, del nombre de la libreta (va en el cuadro del PDF) y de la versión de la app
                r.add(Archivo(emptyList(), "${nombres[k]}.$fmt", mime(fmt), "$fh|${i.nombre}|$version") {
                    val pl = Plano(compat = false).also { it.clase = h.clase; it.shapes = h.shapes; it.nextId = h.nextId; it.elems = h.elems; it.computeAtt() }
                    exportar.exportar(pl, i.nombre, hj.nombre, fmt) ?: throw java.io.IOException("No se pudo exportar ${hj.nombre} a $fmt")
                })
            }
        }
        // las fotos nunca cambian una vez tomadas: basta el nombre y el tamaño
        L.fotos(lid).listFiles()?.filter { it.isFile && it.name.endsWith(".jpg") }?.sortedBy { it.name }?.forEach { f ->
            r.add(Archivo(listOf("datos", "fotos"), f.name, "image/jpeg", "${f.length()}") { f.readBytes() })
        }
        return r
    }

    /** Lo que falta escribir (o sobra) en el destino para esta libreta. */
    fun plan(lid: String, destino: String, formatos: List<String>, version: String, exportar: Exportador): Plan? {
        val carpeta = carpetaDe(lid) ?: return null
        val todos = archivos(lid, formatos, version, exportar)
        val antes = estado(lid, destino, carpeta)
        val rutas = todos.map { it.ruta }.toSet()
        return Plan(lid, carpeta, todos.filter { antes[it.ruta] != it.firma }, antes.keys.filter { it !in rutas }.sorted(), todos.size)
    }

    /**
     * Anota lo que sí se escribió y borró. Lo que falló queda pendiente para el siguiente respaldo.
     * Se llama aunque haya fallas, para no volver a subir lo que ya llegó.
     */
    fun anotar(p: Plan, destino: String, escritos: Collection<Archivo>, borrados: Collection<String>) {
        val m = LinkedHashMap(estado(p.lid, destino, p.carpeta))
        for (a in escritos) m[a.ruta] = a.firma
        for (b in borrados) m.remove(b)
        Libretas.escribir(archivoEstado(p.lid), JsonMin.write(linkedMapOf(
            "destino" to destino, "carpeta" to p.carpeta, "cuando" to L.ahora(), "archivos" to m)))
    }

    /** Olvida lo respaldado (al cambiar de carpeta): el siguiente respaldo escribe todo. */
    fun olvidar() { dir.listFiles()?.forEach { it.delete() } }
}
