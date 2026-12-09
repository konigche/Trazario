package trazario.app

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import trazario.core.Respaldo

/**
 * Escribe un respaldo en la carpeta que el usuario eligió con el selector de documentos (Drive, OneDrive, Dropbox
 * o la memoria del equipo). Sin cuentas ni claves: la app de la nube sube los archivos por su cuenta.
 * Corre fuera del hilo de la interfaz.
 */
class Nube(private val cr: ContentResolver, private val arbol: Uri) {
    class Resultado(val escritos: Int, val borrados: Int, val fallas: Int, val primeraFalla: String?)

    /** documentId de cada carpeta ya buscada o creada, por ruta ("" = la carpeta elegida). */
    private val carpetas = HashMap<String, String>()
    /** Hijos de cada carpeta: nombre en minúsculas → (documentId, es carpeta). */
    private val hijos = HashMap<String, MutableMap<String, Pair<String, Boolean>>>()

    private fun uriDoc(id: String) = DocumentsContract.buildDocumentUriUsingTree(arbol, id)

    private fun listar(id: String): MutableMap<String, Pair<String, Boolean>> = hijos.getOrPut(id) {
        val m = HashMap<String, Pair<String, Boolean>>()
        val u = DocumentsContract.buildChildDocumentsUriUsingTree(arbol, id)
        cr.query(u, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val nombre = c.getString(1) ?: continue
                m[nombre.lowercase()] = c.getString(0) to (c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR)
            }
        }
        m
    }

    /** La carpeta de esa ruta, creándola si falta. */
    private fun carpeta(ruta: List<String>): String {
        val clave = ruta.joinToString("/")
        carpetas[clave]?.let { return it }
        val id = if (ruta.isEmpty()) DocumentsContract.getTreeDocumentId(arbol) else {
            val padre = carpeta(ruta.dropLast(1)); val nombre = ruta.last()
            val h = listar(padre)[nombre.lowercase()]
            if (h != null && h.second) h.first else {
                val nueva = DocumentsContract.createDocument(cr, uriDoc(padre), DocumentsContract.Document.MIME_TYPE_DIR, nombre)
                    ?: throw java.io.IOException("No se pudo crear la carpeta $nombre")
                val nid = DocumentsContract.getDocumentId(nueva)
                listar(padre)[nombre.lowercase()] = nid to true; hijos[nid] = HashMap()
                nid
            }
        }
        carpetas[clave] = id; return id
    }

    private fun escribir(base: List<String>, a: Respaldo.Archivo) {
        val datos = a.datos()
        val padre = carpeta(base + a.carpeta)
        val existente = listar(padre)[a.nombre.lowercase()]?.takeIf { !it.second }?.first
        val uri = if (existente != null) uriDoc(existente) else {
            val u = DocumentsContract.createDocument(cr, uriDoc(padre), a.mime, a.nombre) ?: throw java.io.IOException("No se pudo crear ${a.nombre}")
            listar(padre)[a.nombre.lowercase()] = DocumentsContract.getDocumentId(u) to false
            u
        }
        // "wt" trunca; algunos proveedores solo aceptan "w"
        val salida = try { cr.openOutputStream(uri, "wt") } catch (e: Exception) { null } ?: cr.openOutputStream(uri, "w")
            ?: throw java.io.IOException("No se pudo abrir ${a.nombre}")
        salida.use { it.write(datos); it.flush() }
    }

    private fun borrar(base: List<String>, ruta: String) {
        val partes = ruta.split("/"); val padre = carpeta(base + partes.dropLast(1))
        val h = listar(padre)[partes.last().lowercase()] ?: return
        if (h.second) return   // solo archivos que este respaldo escribió
        DocumentsContract.deleteDocument(cr, uriDoc(h.first)); listar(padre).remove(partes.last().lowercase())
    }

    /** Cumple el plan dentro de "Trazario/<Libreta>/" y anota lo que sí llegó. */
    fun respaldar(R: Respaldo, p: Respaldo.Plan, destino: String): Resultado {
        val base = listOf("Trazario", p.carpeta)
        val ok = ArrayList<Respaldo.Archivo>(); val fuera = ArrayList<String>(); var fallas = 0; var primera: String? = null
        for (a in p.escribir) try { escribir(base, a); ok.add(a) } catch (e: Throwable) {
            fallas++; if (primera == null) primera = "${a.ruta}: $e"; Registro.log("Respaldo: ${a.ruta} falló: $e")
            if (e is SecurityException) break   // perdimos el permiso de la carpeta: no tiene caso seguir
        }
        if (fallas == 0) for (b in p.borrar) try { borrar(base, b); fuera.add(b) } catch (e: Throwable) { Registro.log("Respaldo: borrar $b falló: $e") }
        R.anotar(p, destino, ok, fuera)
        return Resultado(ok.size, fuera.size, fallas, primera)
    }
}
