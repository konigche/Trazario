package trazario.app

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import trazario.core.Plano
import trazario.core.buildDXF
import java.io.File

/** Exportar una hoja a DXF (R12) o DWG (R2000), en metros. */
object Exportar {
    /** El DWG se ofrece cuando el escritor está disponible en el núcleo. */
    val hayDwg: Boolean get() = Dwg.disponible

    fun bytes(pl: Plano, formato: String): ByteArray = when (formato) {
        "dwg" -> Dwg.escribir(pl)
        else -> buildDXF(pl).toByteArray(charset("windows-1252"))
    }

    fun mime(formato: String) = when (formato) { "dwg" -> "image/vnd.dwg"; "pdf" -> "application/pdf"; "csv" -> "text/csv"; else -> "image/vnd.dxf" }

    fun nombreArchivo(nombre: String, formato: String): String =
        nombre.replace(Regex("[\\\\/:*?\"<>|]"), "-").trim().ifEmpty { "levantamiento" } + "." + formato

    /** Archivo temporal para compartir (cache/exportar). */
    fun temporal(ctx: Context, nombre: String, datos: ByteArray): File {
        val d = File(ctx.cacheDir, "exportar"); d.mkdirs()
        d.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 86_400_000L) it.delete() }
        val f = File(d, nombre); f.writeBytes(datos); return f
    }

    fun uri(ctx: Context, f: File): Uri = Uri.parse("content://${ctx.packageName}.archivos/${Uri.encode(f.parentFile!!.name)}/${Uri.encode(f.name)}")

    fun compartir(ctx: Context, archivos: List<File>, mime: String) {
        val uris = ArrayList(archivos.map { uri(ctx, it) })
        val i = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        i.type = mime; i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        i.putExtra(Intent.EXTRA_SUBJECT, archivos.joinToString { it.nameWithoutExtension })
        ctx.startActivity(Intent.createChooser(i, "Compartir").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }
}

/**
 * Proveedor mínimo de solo lectura para compartir archivos de cache/exportar y el registro
 * (sin AndroidX: content://<paquete>.archivos/<carpeta>/<archivo>).
 */
class ProveedorArchivos : ContentProvider() {
    override fun onCreate() = true

    private fun archivo(uri: Uri): File? {
        val ctx = context ?: return null
        val seg = uri.pathSegments; if (seg.size != 2) return null
        val base = when (seg[0]) {
            "exportar" -> File(ctx.cacheDir, "exportar")
            "registro" -> ctx.getExternalFilesDir(null) ?: ctx.filesDir
            // la cámara escribe aquí la foto de una nota (luego se comprime a la carpeta de la libreta)
            "camara" -> File(ctx.cacheDir, "camara")
            else -> return null
        }
        val f = File(base, seg[1])
        return if (f.canonicalPath.startsWith(base.canonicalPath + File.separator) && f.isFile) f else null
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val f = archivo(uri) ?: throw java.io.FileNotFoundException(uri.toString())
        // solo la foto de la cámara se puede escribir
        if (mode.contains('w') && uri.pathSegments[0] == "camara") return ParcelFileDescriptor.open(f, ParcelFileDescriptor.parseMode(mode))
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
        val f = archivo(uri) ?: return null
        val cols = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val c = MatrixCursor(cols)
        c.addRow(cols.map { when (it) { OpenableColumns.DISPLAY_NAME -> f.name; OpenableColumns.SIZE -> f.length(); else -> null } }.toTypedArray())
        return c
    }

    override fun getType(uri: Uri): String = when (uri.lastPathSegment?.substringAfterLast('.')?.lowercase()) {
        "dxf" -> "image/vnd.dxf"; "dwg" -> "image/vnd.dwg"; "txt" -> "text/plain"; "csv" -> "text/csv"; "jpg" -> "image/jpeg"; "pdf" -> "application/pdf"; else -> "application/octet-stream"
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
