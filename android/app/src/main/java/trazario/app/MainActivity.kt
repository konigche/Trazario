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
import trazario.core.Libretas
import trazario.core.Plano
import trazario.core.Prefs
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
    private var pendiente: Pair<ByteArray, String>? = null

    companion object { private const val GUARDAR = 41 }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Estilo.iniciar(this); Registro.iniciar(this); Registro.vigilarCierres()
        Registro.log("Inicio ${Build.MANUFACTURER} ${Build.MODEL} Android ${Build.VERSION.RELEASE} (${BuildConfig.FLAVOR} ${BuildConfig.VERSION_NAME})")
        window.statusBarColor = Color.WHITE; window.navigationBarColor = Color.WHITE
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or (if (Build.VERSION.SDK_INT >= 26) View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0)
        if (Build.VERSION.SDK_INT >= 28) window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES

        L = Libretas(File(filesDir, "datos"))
        val primeraVez = !File(L.raiz, "prefs.json").exists()
        prefs = L.prefs()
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
        val p = PantallaPlano(this, L, l, hoja, prefs, this); p.esEjemplo = esEjemplo
        plano = p; raiz.addView(p, FrameLayout.LayoutParams(-1, -1))
        inicio.visibility = View.GONE
        p.plano.requestFocus()
    }

    private fun cerrarHoja(despues: (() -> Unit)? = null) {
        val p = plano
        if (p == null) { despues?.invoke(); return }
        p.guardarAhora(despues); p.plano.detenerTinta(); raiz.removeView(p)
        plano = null
    }

    override fun volver() {
        val lid = plano?.libreta?.id
        inicio.visibility = View.VISIBLE
        // la miniatura se pinta con lo guardado: se refresca cuando termina de escribirse
        cerrarHoja { if (lid != null) inicio.abrirLibreta(lid) else inicio.refrescar() }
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

    override fun onPause() { super.onPause(); plano?.pausar() }
    override fun onResume() { super.onResume(); plano?.reanudar() }

    override fun prefsCambiadas(p: Prefs) { prefs = p.copy(); val c = prefs; io.execute { L.guardarPrefs(c) } }

    // ---------- exportar ----------
    override fun exportar(pl: Plano, nombre: String, formato: String, compartir: Boolean) {
        if (pl.shapes.isEmpty()) { avisar("Aún no hay trazos"); return }
        val datos = try { Exportar.bytes(pl, formato) } catch (e: Throwable) { Registro.log("Exportar $formato falló: $e"); avisar("No se pudo exportar"); return }
        entregar(datos, Exportar.nombreArchivo(nombre, formato), formato, compartir)
    }

    override fun exportarHoja(l: Libretas.InfoLibreta, hojaId: String, formato: String, compartir: Boolean) {
        val h = L.cargarHoja(l.id, hojaId)
        exportar(planoDe(h), "${l.nombre} - ${h.nombre}", formato, compartir)
    }

    override fun exportarLibreta(l: Libretas.InfoLibreta, formato: String) {
        val archivos = l.hojas.mapNotNull { hj ->
            val h = L.cargarHoja(l.id, hj.id); if (h.shapes.isEmpty()) return@mapNotNull null
            try { Exportar.temporal(this, Exportar.nombreArchivo("${l.nombre} - ${h.nombre}", formato), Exportar.bytes(planoDe(h), formato)) } catch (e: Throwable) { Registro.log("Exportar falló: $e"); null }
        }
        if (archivos.isEmpty()) { avisar("Aún no hay trazos"); return }
        Exportar.compartir(this, archivos, Exportar.mime(formato))
    }

    private fun planoDe(h: trazario.core.Formato.Hoja): Plano = Plano(compat = false).also { it.shapes = h.shapes; it.nextId = h.nextId; it.computeAtt() }

    private fun entregar(datos: ByteArray, archivo: String, formato: String, compartir: Boolean) {
        if (compartir) { Exportar.compartir(this, listOf(Exportar.temporal(this, archivo, datos)), Exportar.mime(formato)); return }
        pendiente = datos to formato
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(Exportar.mime(formato)).putExtra(Intent.EXTRA_TITLE, archivo)
        try { @Suppress("DEPRECATION") startActivityForResult(i, GUARDAR) }
        catch (e: Exception) { Registro.log("Sin selector de archivos: $e"); Exportar.compartir(this, listOf(Exportar.temporal(this, archivo, datos)), Exportar.mime(formato)) }
    }

    @Deprecated("Resultado del selector de archivos")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(req, res, data)
        if (req != GUARDAR) return
        val (datos, formato) = pendiente ?: return; pendiente = null
        val uri = data?.data ?: return
        if (res != RESULT_OK) return
        try { contentResolver.openOutputStream(uri, "wt")?.use { it.write(datos) }; avisar("${formato.uppercase()} listo · 1 unidad = 1 m") }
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
