package trazario.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import trazario.core.Formato
import trazario.core.Libretas
import trazario.core.Plano
import trazario.core.Prefs
import trazario.core.Proyeccion
import java.io.File
import java.util.concurrent.Executors

/** Una sola actividad: la libreta de inicio y, encima, la hoja abierta. Sin AndroidX. */
class MainActivity : Activity(), PantallaPlano.Acciones, PantallaLibretas.Acciones {
    private lateinit var raiz: FrameLayout
    private lateinit var L: Libretas
    private lateinit var prefs: Prefs
    private lateinit var inicio: PantallaLibretas
    private var plano: PantallaPlano? = null
    private val io = Executors.newSingleThreadExecutor()
    /** El respaldo va en su propio hilo: la nube puede tardar y no debe frenar el guardado. */
    private val nube = Executors.newSingleThreadExecutor()
    private val respaldo by lazy { trazario.core.Respaldo(L) }
    /** Libreta por respaldar en cuanto se elija la carpeta. */
    private var respaldarTras: String? = null
    /** Para avisar una sola vez si el respaldo automático falla. */
    private var avisoFalla = false
    private var pendiente: Pair<ByteArray, String>? = null

    companion object { private const val GUARDAR = 41; private const val FOTO = 42; private const val PERMISOS_LASER = 43; private const val CARPETA = 44 }
    private val laser by lazy { Distanciometro(this).apply {
        alMedir = { m -> plano?.let { p -> p.pl.medidaLaser(m); p.actualizar() } }
        alEstado = { e -> plano?.estadoLaser(e) }
    } }
    /** Foto pedida para una nota: carpeta de la libreta, si es de la cámara, y a quién avisar con el nombre del archivo. */
    private var fotoPendiente: Triple<File, Boolean, (String?) -> Unit>? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Estilo.iniciar(this); Registro.iniciar(this); Registro.vigilarCierres(); AjustesLapiz.iniciar(this)
        Registro.log("Inicio ${Build.MANUFACTURER} ${Build.MODEL} Android ${Build.VERSION.RELEASE} (${BuildConfig.FLAVOR} ${BuildConfig.VERSION_NAME})")
        // 2.17.1: por qué se cerró la vez anterior (Android lo guarda; antes un cierre sin error no dejaba pista)
        Vigia.encendido = AjustesLapiz.vigia; Vigia.cierreAnterior(this)
        window.statusBarColor = Color.WHITE; window.navigationBarColor = Color.WHITE
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or (if (Build.VERSION.SDK_INT >= 26) View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0)
        if (Build.VERSION.SDK_INT >= 28) window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES

        L = Libretas(File(filesDir, "datos"))
        val primeraVez = !File(L.raiz, "prefs.json").exists()
        prefs = L.prefs()
        Animar.permitidas = prefs.animaciones
        if (primeraVez) {
            // Sin lápiz, el dedo dibuja (plan §5.4).
            val hayLapiz = InputDevice.getDeviceIds().any { InputDevice.getDevice(it)?.supportsSource(InputDevice.SOURCE_STYLUS) == true }
            if (!hayLapiz) prefs.finger = true
            L.guardarPrefs(prefs)
        }
        var ejemplo: Pair<Libretas.InfoLibreta, String>? = null
        if (L.libretas().isEmpty() && L.papelera().isEmpty()) {
            val l = L.crearLibreta("Mi primera obra")
            val h = L.cargarHoja(l.id, l.hojas[0].id); val p = Plano(); p.sample(); h.shapes = p.shapes; h.nextId = p.nextId; L.guardarHoja(l.id, h)
            ejemplo = L.info(l.id)!! to h.id
        }
        io.execute { L.limpiarPapelera() }

        raiz = FrameLayout(this).apply { setBackgroundColor(Color.WHITE) }
        raiz.setOnApplyWindowInsetsListener { v, ins ->
            @Suppress("DEPRECATION")
            v.setPadding(ins.systemWindowInsetLeft, ins.systemWindowInsetTop, ins.systemWindowInsetRight, ins.systemWindowInsetBottom); ins
        }
        inicio = PantallaLibretas(this, L, this)
        raiz.addView(inicio, FrameLayout.LayoutParams(-1, -1))
        setContentView(raiz)
        ejemplo?.let { (l, hid) -> abrirHoja(l, hid, esEjemplo = true) }
    }

    // ---------- navegación ----------
    override fun abrirHoja(l: Libretas.InfoLibreta, hojaId: String) = abrirHoja(l, hojaId, false)

    private fun abrirHoja(l: Libretas.InfoLibreta, hojaId: String, esEjemplo: Boolean) {
        cerrarHoja()
        val hoja = L.cargarHoja(l.id, hojaId)
        val alDia = alDiaConLaPlanta(l, hoja)
        val p = PantallaPlano(this, L, l, hoja, prefs, this); p.esEjemplo = esEjemplo
        if (alDia) p.avisoAlAbrir("Al día con la planta")
        plano = p; raiz.addView(p, FrameLayout.LayoutParams(-1, -1))
        inicio.visibility = View.GONE
        p.plano.requestFocus()
    }

    /**
     * 2.21: un corte o fachada conectado a su planta se rehace al abrirlo si la planta cambió (lo dibujado encima se
     * queda). Solo aquí: dibujar en la planta no cuesta nada. Devuelve true si se rehízo.
     */
    private fun alDiaConLaPlanta(l: Libretas.InfoLibreta, hoja: Formato.Hoja): Boolean {
        val o = hoja.origen ?: return false
        if (l.hojas.none { it.id == o }) return false
        return try {
            val t0 = System.nanoTime(); val base = L.cargarHoja(l.id, o)
            val cambio = Proyeccion.sincronizar(hoja, base.shapes, base.elems)
            val ms = (System.nanoTime() - t0) / 1_000_000
            if (cambio) { L.guardarHoja(l.id, hoja); Registro.log("[En vivo] ${hoja.nombre} rehecho desde la planta: ${hoja.auto.size} líneas, ${hoja.autoElems.size} elementos, $ms ms") }
            else Registro.log("[En vivo] ${hoja.nombre} ya estaba al día ($ms ms)")
            cambio
        } catch (e: Exception) { Registro.log("[En vivo] no se pudo rehacer ${hoja.nombre}: $e"); false }
    }

    private fun cerrarHoja(despues: (() -> Unit)? = null) {
        val p = plano
        if (p == null) { despues?.invoke(); return }
        p.guardarAhora(despues); p.plano.limpiarCapa("volver a Libretas"); p.plano.detenerTinta(); raiz.removeView(p)
        plano = null
    }

    /** 2.14: cambiar de hoja dentro de la libreta: guarda la abierta y, ya guardada, abre la otra. */
    override fun irAHoja(hid: String) {
        val lid = plano?.libreta?.id ?: return
        cerrarHoja { L.info(lid)?.let { abrirHoja(it, hid) } }
    }

    override fun volver() {
        val lid = plano?.libreta?.id
        inicio.visibility = View.VISIBLE
        // la miniatura se pinta con lo guardado: se refresca cuando termina de escribirse
        cerrarHoja {
            if (lid != null) { inicio.abrirLibreta(lid); if (prefs.respaldoAuto) respaldar(lid, false) } else inicio.refrescar()
        }
    }

    @Deprecated("Atrás del sistema")
    override fun onBackPressed() {
        val p = plano
        if (p != null) { p.atras(); return }
        if (!inicio.atras()) @Suppress("DEPRECATION") super.onBackPressed()
    }

    override fun onKeyDown(code: Int, e: KeyEvent): Boolean {
        val p = plano
        if (p != null && code != KeyEvent.KEYCODE_BACK && p.tecla(code, e)) return true
        return super.onKeyDown(code, e)
    }

    override fun onPause() { super.onPause(); Vigia.finSesion(this); plano?.pausar(); if (laser.conectado || laser.direccion != null) laser.desconectar(olvidar = false) }
    // Al salir de la app con una hoja abierta (apagar la pantalla, cambiar de app) también se respalda lo que cambió.
    override fun onStop() { super.onStop(); val p = plano ?: return; if (prefs.respaldoAuto && prefs.respaldo.isNotEmpty()) p.guardarAhora { respaldar(p.libreta.id, false) } }
    override fun onResume() { super.onResume(); Vigia.inicioSesion(this); plano?.reanudar(); if (laser.direccion != null && permisosLaser().isEmpty()) laser.reconectar() }

    // ---------- distanciómetro ----------
    /** Permisos que faltan para buscar y conectar el láser (según la versión de Android y el targetSdk). */
    private fun permisosLaser(): List<String> {
        if (Build.VERSION.SDK_INT < 23) return emptyList()
        val nuevos = Build.VERSION.SDK_INT >= 31 && applicationInfo.targetSdkVersion >= 31
        val p = if (nuevos) listOf(android.Manifest.permission.BLUETOOTH_SCAN, android.Manifest.permission.BLUETOOTH_CONNECT)
            else listOf(android.Manifest.permission.ACCESS_FINE_LOCATION)
        return p.filter { checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
    }

    override fun laserConectado() = laser.conectado || laser.direccion != null
    override fun estadoLaser() = laser.estado
    override fun alternarLaser() {
        if (laserConectado()) { laser.desconectar(); return }
        if (!laser.hayBluetooth()) { avisar("Este equipo no tiene Bluetooth"); return }
        val faltan = permisosLaser()
        if (faltan.isNotEmpty()) { requestPermissions(faltan.toTypedArray(), PERMISOS_LASER); return }
        laser.buscar()
    }

    override fun onRequestPermissionsResult(req: Int, permisos: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(req, permisos, res)
        if (req != PERMISOS_LASER) return
        if (permisosLaser().isEmpty()) laser.buscar()
        else avisar("Sin el permiso de Bluetooth no se puede conectar el láser")
    }

    override fun prefsCambiadas(p: Prefs) { prefs = p.copy(); val c = prefs; io.execute { L.guardarPrefs(c) } }

    // ---------- respaldo en la nube ----------
    override fun elegirCarpetaRespaldo() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
        try { @Suppress("DEPRECATION") startActivityForResult(i, CARPETA) }
        catch (e: Exception) { Registro.log("Sin selector de carpetas: $e"); respaldarTras = null; avisar("Este equipo no permite elegir carpetas") }
    }

    private fun carpetaElegida(res: Int, data: Intent?) {
        val lid = respaldarTras; respaldarTras = null
        val uri = data?.data
        if (res != RESULT_OK || uri == null) return
        val f = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try { contentResolver.takePersistableUriPermission(uri, f) }
        catch (e: Exception) { Registro.log("Permiso de carpeta falló: $e"); avisar("No se pudo usar esa carpeta"); return }
        // soltar el permiso de la carpeta anterior
        if (prefs.respaldo.isNotEmpty() && prefs.respaldo != uri.toString())
            try { contentResolver.releasePersistableUriPermission(android.net.Uri.parse(prefs.respaldo), f) } catch (_: Exception) {}
        val nombre = nombreCarpeta(uri)
        prefs.respaldo = uri.toString(); prefs.respaldoNombre = nombre
        plano?.pl?.prefs?.let { it.respaldo = prefs.respaldo; it.respaldoNombre = nombre }
        val c = prefs.copy(); io.execute { L.guardarPrefs(c) }
        nube.execute { respaldo.olvidar() }
        Registro.log("Carpeta de respaldo: $nombre")
        if (lid != null) respaldar(lid, true)
        else plano?.let { p -> p.guardarAhora { respaldar(p.libreta.id, true) } } ?: avisar("Respaldo en $nombre")
    }

    /** "Drive · Obras": la app de la carpeta y el nombre de la carpeta. */
    private fun nombreCarpeta(uri: android.net.Uri): String {
        val app = try { packageManager.resolveContentProvider(uri.authority ?: "", 0)?.loadLabel(packageManager)?.toString() } catch (_: Exception) { null }
        val doc = try {
            val d = android.provider.DocumentsContract.buildDocumentUriUsingTree(uri, android.provider.DocumentsContract.getTreeDocumentId(uri))
            contentResolver.query(d, arrayOf(android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        } catch (_: Exception) { null }
        return listOfNotNull(app, doc).distinct().joinToString(" · ").ifEmpty { "Carpeta elegida" }
    }

    /** Respalda una libreta (lo que cambió). A mano avisa siempre; el automático solo si falla. */
    override fun respaldar(lid: String, manual: Boolean) {
        if (prefs.respaldo.isEmpty()) { if (manual) { respaldarTras = lid; elegirCarpetaRespaldo() }; return }
        val destino = prefs.respaldo; val nombre = prefs.respaldoNombre.ifEmpty { "la nube" }
        val formatos = listOfNotNull("dxf", if (Exportar.hayDwg) "dwg" else null, "pdf")
        if (manual) avisar("Respaldando…")
        nube.execute {
            val m = try {
                val p = respaldo.plan(lid, destino, formatos, BuildConfig.VERSION_CODE.toString()) { pl, lib, hoja, f ->
                    if (f == "pdf") { val h = trazario.core.Impresion.HOJAS[1]; Pdf.bytes(pl, h, trazario.core.Impresion.mejorEscala(pl, h), lib, hoja) }
                    else Exportar.bytes(pl, f)
                }
                when {
                    p == null -> null
                    p.vacio -> if (manual) "Ya estaba respaldada en $nombre" else null
                    else -> {
                        val r = Nube(contentResolver, android.net.Uri.parse(destino)).respaldar(respaldo, p, destino)
                        Registro.log("Respaldo ${p.carpeta}: ${r.escritos} escritos, ${r.borrados} borrados, ${r.fallas} fallas")
                        when {
                            r.fallas == 0 -> { avisoFalla = false; if (manual) "Respaldada en $nombre · ${r.escritos} ${if (r.escritos == 1) "archivo" else "archivos"}" else null }
                            r.primeraFalla?.contains("SecurityException") == true -> "Sin permiso para la carpeta de respaldo: elígela otra vez en Ajustes"
                            else -> "El respaldo quedó a medias (${r.fallas} sin subir); se reintenta al salir de la hoja"
                        }
                    }
                }
            } catch (e: Throwable) {
                Registro.log("Respaldo falló: $e")
                if (e is SecurityException) "Sin permiso para la carpeta de respaldo: elígela otra vez en Ajustes" else "No se pudo respaldar"
            }
            if (m != null) runOnUiThread {
                val falla = !m.startsWith("Respaldada") && !m.startsWith("Ya estaba")
                if (manual || !avisoFalla) avisar(m)
                if (falla && !manual) avisoFalla = true
            }
        }
    }

    // ---------- exportar ----------
    override fun exportar(pl: Plano, nombre: String, formato: String, compartir: Boolean) {
        if (pl.shapes.isEmpty() && pl.elems.isEmpty()) { avisar("Aún no hay trazos"); return }
        val datos = try { Exportar.bytes(pl, formato) } catch (e: Throwable) { Registro.log("Exportar $formato falló: $e"); avisar("No se pudo exportar"); return }
        entregar(datos, Exportar.nombreArchivo(nombre, formato), formato, compartir)
    }

    override fun exportarHoja(l: Libretas.InfoLibreta, hojaId: String, formato: String, compartir: Boolean) {
        val h = L.cargarHoja(l.id, hojaId)
        exportar(planoDe(h), "${l.nombre} - ${h.nombre}", formato, compartir)
    }

    override fun exportarLibreta(l: Libretas.InfoLibreta, formato: String) {
        val archivos = l.hojas.mapNotNull { hj ->
            val h = L.cargarHoja(l.id, hj.id); if (h.shapes.isEmpty() && h.elems.isEmpty()) return@mapNotNull null
            try { Exportar.temporal(this, Exportar.nombreArchivo("${l.nombre} - ${h.nombre}", formato), Exportar.bytes(planoDe(h), formato)) } catch (e: Throwable) { Registro.log("Exportar falló: $e"); null }
        }
        if (archivos.isEmpty()) { avisar("Aún no hay trazos"); return }
        Exportar.compartir(this, archivos, Exportar.mime(formato))
    }

    private fun planoDe(h: trazario.core.Formato.Hoja): Plano = Plano(compat = false).also { it.clase = h.clase; it.shapes = h.shapes; it.nextId = h.nextId; it.elems = h.elems; it.computeAtt() }

    override fun entregar(datos: ByteArray, archivo: String, formato: String, compartir: Boolean) {
        if (compartir) { Exportar.compartir(this, listOf(Exportar.temporal(this, archivo, datos)), Exportar.mime(formato)); return }
        pendiente = datos to formato
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(Exportar.mime(formato)).putExtra(Intent.EXTRA_TITLE, archivo)
        try { @Suppress("DEPRECATION") startActivityForResult(i, GUARDAR) }
        catch (e: Exception) { Registro.log("Sin selector de archivos: $e"); Exportar.compartir(this, listOf(Exportar.temporal(this, archivo, datos)), Exportar.mime(formato)) }
    }

    // ---------- fotos de las notas ----------
    override fun hayCamara(): Boolean = packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_ANY) &&
        Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).resolveActivity(packageManager) != null

    private fun archivoCamara() = File(File(cacheDir, "camara").apply { mkdirs() }, "foto.jpg")

    override fun pedirFoto(carpeta: File, camara: Boolean, listo: (String?) -> Unit) {
        fotoPendiente = Triple(carpeta, camara, listo)
        val i = if (camara) {
            val f = archivoCamara(); f.delete(); f.createNewFile()
            val uri = Exportar.uri(this, f)
            Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).putExtra(android.provider.MediaStore.EXTRA_OUTPUT, uri)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .also { it.clipData = android.content.ClipData.newRawUri("", uri) }
        } else Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
        try { @Suppress("DEPRECATION") startActivityForResult(i, FOTO) }
        catch (e: Exception) { Registro.log("Sin app de fotos: $e"); fotoPendiente = null; avisar(if (camara) "No hay cámara disponible" else "No hay galería disponible"); listo(null) }
    }

    private fun fotoLista(res: Int, data: Intent?) {
        val (carpeta, camara, listo) = fotoPendiente ?: return; fotoPendiente = null
        if (res != RESULT_OK) { listo(null); return }
        val origen = data?.data
        val nombre = "foto-" + java.lang.Long.toString(System.currentTimeMillis(), 36) + ".jpg"
        val destino = File(carpeta, nombre)
        avisar("Guardando la foto…")
        io.execute {
            val ok = try {
                if (camara) Fotos.guardar({ archivoCamara().takeIf { it.length() > 0 }?.inputStream() }, destino)
                else origen != null && Fotos.guardar({ contentResolver.openInputStream(origen) }, destino)
            } catch (e: Throwable) { Registro.log("Foto falló: $e"); false }
            if (camara) archivoCamara().delete()
            runOnUiThread { if (ok) listo(nombre) else { avisar("No se pudo leer la foto"); listo(null) } }
        }
    }

    @Deprecated("Resultado del selector de archivos")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(req, res, data)
        if (req == FOTO) { fotoLista(res, data); return }
        if (req == CARPETA) { carpetaElegida(res, data); return }
        if (req != GUARDAR) return
        val (datos, formato) = pendiente ?: return; pendiente = null
        val uri = data?.data ?: return
        if (res != RESULT_OK) return
        try { contentResolver.openOutputStream(uri, "wt")?.use { it.write(datos) }; avisar(if (formato == "pdf") "PDF listo" else "${formato.uppercase()} listo · 1 unidad = 1 m") }
        catch (e: Exception) { Registro.log("Guardar exportación falló: $e"); avisar("No se pudo guardar el archivo") }
    }

    override fun compartirRegistro() {
        val f = Registro.archivo() ?: return
        if (!f.exists()) f.writeText("")
        val uri = android.net.Uri.parse("content://$packageName.archivos/registro/${f.name}")
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(i, "Registro de diagnóstico").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }

    private fun avisar(m: String) { plano?.let { it.pl.alAviso(m) } ?: inicio.avisar(m) }

    @Suppress("unused") private fun insets(i: WindowInsets) = i
}
