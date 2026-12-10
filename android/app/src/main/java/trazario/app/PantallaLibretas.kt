package trazario.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import trazario.app.Estilo.dp
import trazario.core.Libretas
import trazario.core.Plano
import trazario.core.Vista
import trazario.core.dense
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Inicio tipo libreta (§5.3): libretas como portadas, y dentro sus hojas en miniatura con el mismo trazo de lápiz.
 * Mantener presionado abre Renombrar, Duplicar, Exportar y Borrar. La papelera guarda lo borrado 30 días.
 */
@SuppressLint("ViewConstructor")
class PantallaLibretas(ctx: Context, private val L: Libretas, private val acciones: Acciones) : FrameLayout(ctx) {
    interface Acciones {
        fun abrirHoja(l: Libretas.InfoLibreta, hojaId: String)
        fun exportarHoja(l: Libretas.InfoLibreta, hojaId: String, formato: String, compartir: Boolean)
        fun exportarLibreta(l: Libretas.InfoLibreta, formato: String)
        fun respaldar(lid: String, manual: Boolean)
    }

    private val h = Handler(Looper.getMainLooper())
    private val trabajo = Executors.newSingleThreadExecutor()
    private val contenido = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    private val scroll = ScrollView(ctx).apply { isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER; isFillViewport = true }
    private var capa: View? = null
    private val aviso = Aviso(ctx)
    var vista = "inicio"; private set
    var libretaAbierta: String? = null; private set

    init {
        setBackgroundColor(Color.WHITE)
        scroll.addView(contenido, LayoutParams(-1, -2))
        addView(scroll, LayoutParams(-1, -1))
        addView(aviso, LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(32) })
        mostrarInicio()
    }

    fun avisar(m: String) = aviso.mostrar(m)

    // ---------- vistas ----------
    fun mostrarInicio() {
        vista = "inicio"; libretaAbierta = null; cerrarCapa(); contenido.removeAllViews()
        val ls = L.libretas()
        contenido.addView(encabezado("Libretas", null, listOf(BotonIcono(context, "trash", "Papelera").apply { alTocar = { mostrarPapelera() } })))
        val g = Rejilla(context, 168, 262)
        g.addView(TarjetaNueva(context, "Nueva libreta", alto = 220).apply { alTocar = { pedirNombre("Nueva libreta", "Obra ${ls.size + 1}") { n -> elegirPlantilla(n) } } })
        for (l in ls) g.addView(Portada(context, l).apply {
            alTocar = { abrirLibreta(l.id) }
            alMantener = { menuLibreta(l) }
        })
        contenido.addView(g)
        if (ls.isEmpty()) contenido.addView(nota("Una libreta por obra; dentro, una hoja por planta."))
        scroll.scrollTo(0, 0)
    }

    fun abrirLibreta(lid: String) {
        val l = L.info(lid) ?: return mostrarInicio()
        vista = "libreta"; libretaAbierta = lid; cerrarCapa(); contenido.removeAllViews()
        val atras = BotonIcono(context, "chevron", "Libretas").apply { alTocar = { mostrarInicio() } }
        val mas = BotonIcono(context, "mas", "Opciones de la libreta").apply { alTocar = { menuLibreta(l) } }
        contenido.addView(encabezado(l.nombre, atras, listOf(mas), alTocarTitulo = { pedirNombre("Nombre de la libreta", l.nombre) { n -> L.renombrarLibreta(lid, n); abrirLibreta(lid) } }))
        val g = Rejilla(context, 228, 230)
        g.addView(TarjetaNueva(context, "Nueva hoja", alto = 171).apply { alTocar = { nuevaHoja(l) } })
        for (hj in l.hojas) g.addView(TarjetaHoja(context, l, hj).apply {
            alTocar = { acciones.abrirHoja(l, hj.id) }
            alMantener = { menuHoja(l, hj) }
        })
        contenido.addView(g)
        contenido.addView(nota("Mantén presionada una hoja para renombrarla, duplicarla, exportarla o borrarla."))
    }

    /** 2.5: una hoja nueva es de planta, alzado o corte (se puede cambiar luego en el menú ☰ de la hoja). */
    private fun nuevaHoja(l: Libretas.InfoLibreta) {
        fun crear(clase: String) { cerrarCapa(); pedirNombre("Nueva hoja", sugerirHoja(l, clase)) { n -> val hh = L.crearHoja(l.id, n, clase); acciones.abrirHoja(L.info(l.id)!!, hh.id) } }
        mostrarCapa(Menu(context, "¿Qué vas a dibujar?", listOf(
            Triple("Planta · muros, cuartos y áreas", "planta", { crear("planta") }),
            Triple("Alzado · fachadas", "fachada", { crear("alzado") }),
            Triple("Corte · muros y losas cortados", "cortehoja", { crear("corte") }))))
    }

    private fun sugerirHoja(l: Libretas.InfoLibreta, clase: String = "planta"): String {
        val usados = l.hojas.map { it.nombre }.toSet()
        val opciones = when (clase) {
            "alzado" -> listOf("Fachada principal", "Fachada posterior", "Fachada lateral derecha", "Fachada lateral izquierda")
            "corte" -> "ABCDEFGH".map { "Corte $it-$it′" }
            else -> listOf("Planta baja", "Planta alta", "Azotea", "Sótano")
        }
        return opciones.firstOrNull { it !in usados } ?: "Hoja ${l.hojas.size + 1}"
    }

    fun mostrarPapelera() {
        vista = "papelera"; cerrarCapa(); contenido.removeAllViews()
        val atras = BotonIcono(context, "chevron", "Libretas").apply { alTocar = { mostrarInicio() } }
        contenido.addView(encabezado("Papelera", atras, emptyList()))
        val items = L.papelera()
        val nombres = L.libretas().associate { it.id to it.nombre }
        if (items.isEmpty()) contenido.addView(nota("No hay nada en la papelera."))
        val lista = Tarjeta(context, 14f)
        for ((i, e) in items.withIndex()) {
            val dias = ((System.currentTimeMillis() - e.borrada) / 86_400_000L).toInt()
            val cuando = when (dias) { 0 -> "hoy"; 1 -> "ayer"; else -> "hace $dias días" }
            val que = if (e.tipo == "libreta") "Libreta" else "Hoja de «${nombres[e.libreta] ?: "una libreta borrada"}»"
            val restaurar = BotonIcono(context, "restaurar", "Restaurar ${e.nombre}").apply { alTocar = { L.restaurar(e); avisar("Restaurada: ${e.nombre}"); mostrarPapelera() } }
            lista.addView(Ui.fila(context, e.nombre.ifEmpty { "Sin nombre" }, "$que · borrada $cuando", restaurar, i > 0))
        }
        if (items.isNotEmpty()) contenido.addView(lista, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(24), dp(8), dp(24), dp(8)) })
        contenido.addView(nota("Lo que está en la papelera se borra para siempre a los 30 días."))
    }

    fun atras(): Boolean = when (vista) {
        "inicio" -> if (capa != null) { cerrarCapa(); true } else false
        else -> { if (capa != null) cerrarCapa() else mostrarInicio(); true }
    }

    fun refrescar() { when (vista) { "libreta" -> libretaAbierta?.let { abrirLibreta(it) } ?: mostrarInicio(); "papelera" -> mostrarPapelera(); else -> mostrarInicio() } }

    // ---------- menús ----------
    private fun menuLibreta(l: Libretas.InfoLibreta) {
        val ops = ArrayList<Triple<String, String?, () -> Unit>>()
        ops.add(Triple("Renombrar", "lapiz", { cerrarCapa(); pedirNombre("Nombre de la libreta", l.nombre) { n -> L.renombrarLibreta(l.id, n); refrescar() } }))
        ops.add(Triple("Duplicar", "doc", { cerrarCapa(); L.duplicarLibreta(l.id); avisar("Libreta duplicada"); refrescar() }))
        ops.add(Triple("Exportar todas las hojas (DXF)", "share", { cerrarCapa(); acciones.exportarLibreta(l, "dxf") }))
        if (Exportar.hayDwg) ops.add(Triple("Exportar todas las hojas (DWG)", "share", { cerrarCapa(); acciones.exportarLibreta(l, "dwg") }))
        ops.add(Triple("Respaldar en la nube", "nube", { cerrarCapa(); acciones.respaldar(l.id, true) }))
        ops.add(Triple("Borrar", "trash", { cerrarCapa(); L.borrarLibreta(l.id); avisar("Libreta en la papelera · 30 días para recuperarla"); mostrarInicio() }))
        mostrarCapa(Menu(context, l.nombre, ops, peligrosa = "Borrar"))
    }

    private fun menuHoja(l: Libretas.InfoLibreta, hj: Libretas.InfoHoja) {
        val ops = ArrayList<Triple<String, String?, () -> Unit>>()
        ops.add(Triple("Renombrar", "lapiz", { cerrarCapa(); pedirNombre("Nombre de la hoja", hj.nombre) { n -> L.renombrarHoja(l.id, hj.id, n); refrescar() } }))
        ops.add(Triple("Duplicar", "doc", { cerrarCapa(); L.duplicarHoja(l.id, hj.id); refrescar() }))
        ops.add(Triple("Guardar DXF", "dxf", { cerrarCapa(); acciones.exportarHoja(l, hj.id, "dxf", false) }))
        ops.add(Triple("Compartir DXF", "share", { cerrarCapa(); acciones.exportarHoja(l, hj.id, "dxf", true) }))
        if (Exportar.hayDwg) {
            ops.add(Triple("Guardar DWG", "dxf", { cerrarCapa(); acciones.exportarHoja(l, hj.id, "dwg", false) }))
            ops.add(Triple("Compartir DWG", "share", { cerrarCapa(); acciones.exportarHoja(l, hj.id, "dwg", true) }))
        }
        ops.add(Triple("Borrar", "trash", { cerrarCapa(); L.borrarHoja(l.id, hj.id); avisar("Hoja en la papelera · 30 días para recuperarla"); refrescar() }))
        mostrarCapa(Menu(context, hj.nombre, ops, peligrosa = "Borrar"))
    }

    /**
     * 2.16: la libreta nueva arranca con sus hojas ya nombradas (plantas, fachadas y cortes). La planta alta lleva la
     * baja de calco. Sin confirmar con Rafael: qué hojas lleva cada plantilla.
     */
    private fun elegirPlantilla(nombre: String) {
        val P = "planta"; val A = "alzado"; val C = "corte"
        val plantillas = listOf(
            Triple("Solo una planta", "planta", listOf<Pair<String, String>>()),
            Triple("Casa de un nivel", "local", listOf("Fachada principal" to A, "Fachada posterior" to A, "Corte A-A′" to C)),
            Triple("Casa de dos niveles", "planta", listOf("Planta alta" to P, "Azotea" to P, "Fachada principal" to A, "Fachada posterior" to A, "Corte A-A′" to C, "Corte B-B′" to C)),
            Triple("Local u oficina", "local", listOf("Fachada principal" to A, "Corte A-A′" to C)),
        )
        mostrarCapa(Menu(context, "¿Con qué hojas empieza?", plantillas.map { (t, ic, hojas) -> Triple(t, ic, {
            cerrarCapa()
            val l = L.crearLibreta(nombre); val baja = l.hojas.firstOrNull()?.id
            for ((hn, cl) in hojas) { val h = L.crearHoja(l.id, hn, cl)
                if (cl == P && baja != null) { val x = L.cargarHoja(l.id, h.id); x.calco = baja; L.guardarHoja(l.id, x) } }
            Registro.log("Libreta nueva con plantilla «$t» (${hojas.size + 1} hojas)")
            abrirLibreta(l.id) }) }))
    }

    private fun pedirNombre(titulo: String, inicial: String, ok: (String) -> Unit) {
        mostrarCapa(DialogoNombre(context, titulo, inicial, ok) { cerrarCapa() }, centrada = false)
    }

    private fun mostrarCapa(v: View, centrada: Boolean = true) {
        cerrarCapa()
        val fondo = if (centrada) FrameLayout(context).apply {
            setBackgroundColor(0x33000000); isClickable = true; setOnClickListener { cerrarCapa() }
            addView(v, LayoutParams(Math.min(dp(340), (resources.displayMetrics.widthPixels * .9f).toInt()), -2, Gravity.CENTER))
        } else v
        capa = fondo; addView(fondo, childCount - 1, LayoutParams(-1, -1))
    }

    private fun cerrarCapa() { capa?.let { removeView(it) }; capa = null }

    // ---------- piezas ----------
    private fun encabezado(titulo: String, izq: View?, der: List<View>, alTocarTitulo: (() -> Unit)? = null): View {
        val f = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14), dp(18), dp(14), dp(8)) }
        if (izq != null) f.addView(izq) else f.addView(View(context), LinearLayout.LayoutParams(dp(10), 1))
        val t = Ui.texto(context, titulo, 30f, Estilo.INK, Estilo.sistemaNegrita).apply {
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setPadding(dp(4), 0, dp(8), 0)
            if (alTocarTitulo != null) setOnClickListener { alTocarTitulo() }
        }
        f.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
        for (v in der) f.addView(v)
        return f
    }

    private fun nota(t: String) = Ui.texto(context, t, 13f, Estilo.G1).apply { setPadding(dp(24), dp(16), dp(24), dp(32)); gravity = Gravity.CENTER_HORIZONTAL }

    /** Cuadrícula de tarjetas de ancho fijo (dp), centrada. */
    private class Rejilla(ctx: Context, val anchoDp: Int, val altoDp: Int) : ViewGroup(ctx) {
        private val hueco get() = dp(24)
        private fun columnas(w: Int) = Math.max(1, (w - dp(48) + hueco) / (dp(anchoDp) + hueco))
        override fun onMeasure(ws: Int, hs: Int) {
            val w = MeasureSpec.getSize(ws); val c = columnas(w); val filas = (childCount + c - 1) / c
            for (i in 0 until childCount) getChildAt(i).measure(MeasureSpec.makeMeasureSpec(dp(anchoDp), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(dp(altoDp), MeasureSpec.EXACTLY))
            setMeasuredDimension(w, dp(8) + filas * dp(altoDp) + Math.max(0, filas - 1) * hueco)
        }
        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            val w = r - l; val c = columnas(w); val total = c * dp(anchoDp) + (c - 1) * hueco; val x0 = (w - total) / 2
            for (i in 0 until childCount) { val v = getChildAt(i); val x = x0 + (i % c) * (dp(anchoDp) + hueco); val y = dp(8) + (i / c) * (dp(altoDp) + hueco); v.layout(x, y, x + v.measuredWidth, y + v.measuredHeight) }
        }
    }

    private val fecha = SimpleDateFormat("d MMM yyyy", Locale("es", "MX"))

    /** "+ Nueva libreta" o "+ Nueva hoja": borde punteado. */
    private class TarjetaNueva(ctx: Context, val texto: String, val alto: Int) : Control(ctx, texto) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val t = Estilo.texto(15f, Estilo.INK, Estilo.sistemaSemi).apply { textAlign = Paint.Align.CENTER }
        override fun onDraw(c: Canvas) {
            val r = RectF(dp(1f), dp(1f), width - dp(1f), dp(alto.toFloat()) - dp(1f))
            if (apretado) { p.style = Paint.Style.FILL; p.color = Estilo.G3; c.drawRoundRect(r, dp(12f), dp(12f), p) }
            p.style = Paint.Style.STROKE; p.strokeWidth = dp(1.5f); p.color = Estilo.G1; p.pathEffect = DashPathEffect(floatArrayOf(dp(6f), dp(5f)), 0f)
            c.drawRoundRect(r, dp(12f), dp(12f), p); p.pathEffect = null
            Iconos.dibujar(c, "plus", r.centerX(), r.centerY() - dp(14f), dp(30f), Estilo.INK)
            c.drawText(texto, r.centerX(), r.centerY() + dp(26f), t)
        }
    }

    /** Portada de libreta: lomo negro, liga elástica y etiqueta con el nombre a mano. */
    private inner class Portada(ctx: Context, val l: Libretas.InfoLibreta) : Control(ctx, "Libreta ${l.nombre}, ${l.hojas.size} hojas") {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val nombre = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Estilo.mano; textSize = dp(21f); color = Estilo.INK }
        private val pie = Estilo.texto(13f, Estilo.G1)
        private val pieN = Estilo.texto(15f, Estilo.INK, Estilo.sistemaSemi)
        override fun onDraw(c: Canvas) {
            val alto = dp(220f); val r = RectF(dp(1f), dp(1f), width - dp(1f), alto)
            Estilo.sombra(c, r, dp(10f), dp(4f), dp(14f), .10f)
            p.style = Paint.Style.FILL; p.color = if (apretado) Estilo.G3 else Estilo.BLANCO; c.drawRoundRect(r, dp(10f), dp(10f), p)
            // lomo
            c.save(); c.clipPath(rutaRedonda(r, dp(10f))); p.color = Estilo.INK; c.drawRect(r.left, r.top, r.left + dp(16f), r.bottom, p); c.restore()
            // liga
            p.color = Estilo.INK; c.drawRect(r.right - dp(20f), r.top, r.right - dp(17f), r.bottom, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = dp(1.5f); c.drawRoundRect(r, dp(10f), dp(10f), p)
            // etiqueta
            val et = RectF(r.left + dp(28f), r.top + dp(34f), r.right - dp(30f), r.top + dp(130f))
            p.style = Paint.Style.FILL; p.color = Estilo.BLANCO; c.drawRoundRect(et, dp(4f), dp(4f), p)
            p.style = Paint.Style.STROKE; p.strokeWidth = dp(1f); p.color = Estilo.INK; c.drawRoundRect(et, dp(4f), dp(4f), p)
            val ancho = (et.width() - dp(12f)).toInt()
            val lay = StaticLayout.Builder.obtain(l.nombre, 0, l.nombre.length, nombre, ancho).setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(3).setEllipsize(TextUtils.TruncateAt.END).setLineSpacing(0f, .95f).build()
            c.save(); c.translate(et.left + dp(6f), et.centerY() - lay.height / 2f); lay.draw(c); c.restore()
            // pie
            c.drawText(TextUtils.ellipsize(l.nombre, TextPaint(pieN), width.toFloat(), TextUtils.TruncateAt.END).toString(), 0f, alto + dp(22f), pieN)
            val hs = if (l.hojas.size == 1) "1 hoja" else "${l.hojas.size} hojas"
            c.drawText("$hs · ${fecha.format(Date(l.modificada))}", 0f, alto + dp(40f), pie)
        }
    }

    /** Miniatura de una hoja, pintada con el mismo trazo del plano. */
    private inner class TarjetaHoja(ctx: Context, val l: Libretas.InfoLibreta, val hj: Libretas.InfoHoja) : Control(ctx, "Hoja ${hj.nombre}") {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val pieN = Estilo.texto(15f, Estilo.INK, Estilo.sistemaSemi)
        private val pie = Estilo.texto(13f, Estilo.G1)
        private val marca = Estilo.texto(11f, Estilo.BLANCO, Estilo.sistemaSemi).apply { letterSpacing = .06f }
        private var mini: Bitmap? = null
        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            val clave = "${l.id}/${hj.id}/${hj.modificada}"
            Miniaturas.cache[clave]?.let { mini = it; return }
            trabajo.execute {
                val b = try { Miniaturas.pintar(L, l.id, hj.id, 456, 342) } catch (e: Throwable) { Registro.log("Miniatura falló: $e"); null }
                if (b != null) { Miniaturas.cache[clave] = b; h.post { mini = b; invalidate() } }
            }
        }
        override fun onDraw(c: Canvas) {
            val r = RectF(dp(1f), dp(1f), width - dp(1f), dp(171f))
            p.style = Paint.Style.FILL; p.color = Estilo.BLANCO; c.drawRoundRect(r, dp(12f), dp(12f), p)
            mini?.let { b -> c.save(); c.clipPath(rutaRedonda(r, dp(12f))); c.drawBitmap(b, null, r, p); c.restore() }
            if (apretado) { p.color = 0x14000000; c.drawRoundRect(r, dp(12f), dp(12f), p) }
            p.style = Paint.Style.STROKE; p.strokeWidth = dp(1f); p.color = Estilo.G2; c.drawRoundRect(r, dp(12f), dp(12f), p)
            if (hj.clase != "planta") {
                // etiqueta de la clase de hoja en la esquina: ALZADO o CORTE
                val t = hj.clase.uppercase(); val tw = marca.measureText(t)
                val e = RectF(dp(10f), dp(10f), dp(10f) + tw + dp(16f), dp(32f))
                p.style = Paint.Style.FILL; p.color = Estilo.INK; c.drawRoundRect(e, dp(6f), dp(6f), p)
                c.drawText(t, e.left + dp(8f), e.bottom - dp(7f), marca)
            }
            c.drawText(TextUtils.ellipsize(hj.nombre, TextPaint(pieN), width.toFloat(), TextUtils.TruncateAt.END).toString(), dp(2f), dp(171f + 24f), pieN)
            c.drawText(fecha.format(Date(hj.modificada)), dp(2f), dp(171f + 42f), pie)
        }
    }
}

/** Miniaturas de las hojas: el plano completo, encuadrado, pintado en un bitmap pequeño. */
object Miniaturas {
    private val mapa = object : LinkedHashMap<String, Bitmap>(32, .75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Bitmap>?) = size > 60
    }
    class Cache(private val m: LinkedHashMap<String, Bitmap>) {
        operator fun get(k: String): Bitmap? = synchronized(m) { m[k] }
        operator fun set(k: String, b: Bitmap) { synchronized(m) { m[k] = b } }
    }
    val cache = Cache(mapa)

    fun pintar(L: Libretas, lid: String, hid: String, w: Int, h: Int): Bitmap {
        val hoja = L.cargarHoja(lid, hid)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        val pl = Plano(compat = false); pl.clase = hoja.clase; pl.shapes = hoja.shapes; pl.nextId = hoja.nextId; pl.elems = hoja.elems; pl.computeAtt()
        pl.W = w.toDouble(); pl.H = h.toDouble()
        if (hoja.shapes.isEmpty()) {
            c.drawColor(Color.WHITE); val p = Paint(); p.color = 0xFFCFCFCF.toInt()
            var x = 12f; while (x < w) { var y = 12f; while (y < h) { c.drawRect(x - 1, y - 1, x + 1, y + 1, p); y += 24f }; x += 24f }
            return b
        }
        var x0 = 1e9; var y0 = 1e9; var x1 = -1e9; var y1 = -1e9
        for (s in hoja.shapes) for (q in dense(s, .1)) { x0 = minOf(x0, q.x); y0 = minOf(y0, q.y); x1 = maxOf(x1, q.x); y1 = maxOf(y1, q.y) }
        val z = minOf((w - 90.0) / maxOf(x1 - x0, .5), (h - 90.0) / maxOf(y1 - y0, .5), 400.0)
        pl.view = Vista(w / 2 - (x0 + x1) / 2 * z, h / 2 - (y0 + y1) / 2 * z, z)
        pl.pintar(LienzoAndroid(c, 1f))
        return b
    }
}
