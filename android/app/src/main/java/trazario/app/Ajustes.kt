package trazario.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import trazario.app.Estilo.dp
import trazario.core.Prefs

/** .pop de la web: tarjeta blanca, radio 18, borde #d6d6d6, sombra 0 10 40 .14, padding 6 0. */
open class Tarjeta(ctx: Context, val radio: Float = 18f) : LinearLayout(ctx) {
    init { orientation = VERTICAL; setWillNotDraw(false); setPadding(0, dp(6), 0, dp(6)); isClickable = true }
    override fun onDraw(c: Canvas) {
        val r = RectF(0f, 0f, width.toFloat(), height.toFloat())
        Estilo.sombra(c, r, dp(radio), dp(10f), dp(40f), .14f)
        val p = Paint(Paint.ANTI_ALIAS_FLAG); p.color = Estilo.BLANCO; c.drawRoundRect(r, dp(radio), dp(radio), p)
        p.style = Paint.Style.STROKE; p.strokeWidth = dp(1f); p.color = Estilo.G2; r.inset(dp(.5f), dp(.5f)); c.drawRoundRect(r, dp(radio) - dp(.5f), dp(radio) - dp(.5f), p)
    }
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent) = true
}

object Ui {
    fun texto(ctx: Context, t: String, tam: Float, color: Int = Estilo.INK, tf: Typeface = Estilo.sistema) = TextView(ctx).apply {
        text = t; setTextSize(TypedValue.COMPLEX_UNIT_DIP, tam); setTextColor(color); typeface = tf; includeFontPadding = false
    }

    /** h3 de la tarjeta: 12px 600 gris, margen 10 18 4. */
    fun titulo(ctx: Context, t: String, seccion: Boolean = true) = texto(ctx, if (seccion) t.uppercase() else t, if (seccion) 11.5f else 12.5f, Estilo.G1, Estilo.sistemaSemi).apply {
        if (seccion) letterSpacing = .06f
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(18), dp(14), dp(18), dp(4)) }
    }

    /** .row: título con detalle pequeño y un control a la derecha; padding 10 18, alto mínimo 50, línea #f2f2f2 entre filas. */
    fun fila(ctx: Context, t: String, detalle: String?, control: View?, lineaArriba: Boolean): LinearLayout {
        val f = object : LinearLayout(ctx) {
            override fun onDraw(c: Canvas) { if (lineaArriba) { val p = Paint(); p.color = Estilo.G3; c.drawRect(0f, 0f, width.toFloat(), dp(1f), p) } }
        }
        f.setWillNotDraw(false); f.orientation = LinearLayout.HORIZONTAL; f.gravity = Gravity.CENTER_VERTICAL
        f.setPadding(dp(18), dp(10), dp(18), dp(10)); f.minimumHeight = dp(50)
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        col.addView(texto(ctx, t, 15f))
        if (detalle != null) col.addView(texto(ctx, detalle, 12.5f, Estilo.G1).apply { tag = "detalle"; setPadding(0, dp(3), 0, 0); setLineSpacing(0f, 1.15f) })
        f.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        if (control != null) f.addView(control, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(12) })
        return f
    }

    /**
     * 2.5: encabezado de panel: atrás (opcional), título grande con subtítulo gris y cerrar (opcional).
     */
    fun encabezado(ctx: Context, t: String, sub: String?, alVolver: (() -> Unit)?, alCerrar: (() -> Unit)?): LinearLayout {
        val f = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(if (alVolver != null) 4 else 18), dp(4), dp(6), dp(2)) }
        if (alVolver != null) f.addView(BotonIcono(ctx, "chevron", "Atrás").apply { alTocar = alVolver })
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        col.addView(texto(ctx, t, 18f, Estilo.INK, Estilo.sistemaSemi).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
        if (sub != null) col.addView(texto(ctx, sub, 12.5f, Estilo.G1).apply { setPadding(0, dp(3), 0, 0); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
        f.addView(col, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = if (alVolver != null) dp(2) else 0 })
        if (alCerrar != null) f.addView(BotonIcono(ctx, "x", "Cerrar").apply { alTocar = alCerrar })
        f.minimumHeight = dp(56)
        return f
    }

    /** Fila que lleva a otra pantalla o elige algo: icono, título, valor gris y flecha. */
    fun filaNav(ctx: Context, icono: String?, t: String, valor: String?, lineaArriba: Boolean, accion: () -> Unit): View {
        val v = object : Control(ctx, t + (valor?.let { ": $it" } ?: "")) {
            val p = Estilo.texto(15f, Estilo.INK)
            val pv = Estilo.texto(14f, Estilo.G1).apply { textAlign = Paint.Align.RIGHT }
            override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), dp(52))
            override fun onDraw(c: Canvas) {
                val q = Paint(); q.color = Estilo.G3
                if (apretado) c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), q)
                if (lineaArriba) c.drawRect(dp(if (icono != null) 48f else 18f), 0f, width.toFloat(), dp(1f), q)
                var x = dp(18f)
                if (icono != null) { Iconos.dibujar(c, icono, x + dp(11f), height / 2f, dp(22f), Estilo.INK); x += dp(30f) }
                val fm = p.fontMetrics; val y = height / 2f - (fm.ascent + fm.descent) / 2
                c.drawText(t, x, y, p)
                Iconos.dibujar(c, "chevronDer", width - dp(22f), height / 2f, dp(18f), Estilo.G1, 2f)
                if (valor != null) { val disp = width - dp(40f) - (x + p.measureText(t) + dp(16f))
                    if (disp > dp(30f)) c.drawText(android.text.TextUtils.ellipsize(valor, android.text.TextPaint(pv), disp, android.text.TextUtils.TruncateAt.END).toString(), width - dp(38f), y, pv) }
            }
        }
        v.alTocar = accion; return v
    }

    /** Fila con un icono, título y detalle, y botones chicos a la derecha (Guardar · Compartir). */
    fun filaBotones(ctx: Context, icono: String, t: String, detalle: String?, botones: List<Pair<String, () -> Unit>>, lineaArriba: Boolean): View {
        val f = object : LinearLayout(ctx) {
            override fun onDraw(c: Canvas) { if (lineaArriba) { val p = Paint(); p.color = Estilo.G3; c.drawRect(dp(48f), 0f, width.toFloat(), dp(1f), p) } }
        }
        f.setWillNotDraw(false); f.orientation = LinearLayout.HORIZONTAL; f.gravity = Gravity.CENTER_VERTICAL
        f.setPadding(dp(18), dp(6), dp(12), dp(6)); f.minimumHeight = dp(56)
        f.addView(object : View(ctx) {
            override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(dp(30), dp(24))
            override fun onDraw(c: Canvas) = Iconos.dibujar(c, icono, dp(11f), height / 2f, dp(22f), Estilo.INK)
        })
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        col.addView(texto(ctx, t, 15f))
        if (detalle != null) col.addView(texto(ctx, detalle, 12.5f, Estilo.G1).apply { setPadding(0, dp(3), 0, 0) })
        f.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        for ((i, b) in botones.withIndex()) f.addView(BotonChico(ctx, b.first, b.second), LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(if (i == 0) 8 else 6) })
        return f
    }

    /** Botón de texto de una fila (como .danger, o normal). */
    fun boton(ctx: Context, t: String, icono: String?, color: Int, accion: () -> Unit, lineaArriba: Boolean = true): View {
        val v = object : Control(ctx, t) {
            val p = Estilo.texto(15f, color, Estilo.sistemaSemi)
            override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), dp(54))
            override fun onDraw(c: Canvas) {
                if (apretado) { val q = Paint(); q.color = Estilo.G3; c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), q) }
                if (lineaArriba) { val q = Paint(); q.color = Estilo.G3; c.drawRect(0f, 0f, width.toFloat(), dp(1f), q) }
                var x = dp(18f)
                if (icono != null) { Iconos.dibujar(c, icono, x + dp(11f), height / 2f, dp(22f), color); x += dp(30f) }
                val fm = p.fontMetrics; c.drawText(t, x, height / 2f - (fm.ascent + fm.descent) / 2, p)
            }
        }
        v.alTocar = accion; return v
    }
}

/**
 * Popover de Ajustes, ordenado como los ajustes de iOS: secciones con título corto,
 * filas con interruptor y una nota gris al pie de la sección (sin cajas ni colores).
 */
class PanelAjustes(ctx: Context, val prefs: Prefs, val mostrarTintaViwoods: Boolean, var estadoTintaTexto: String,
                   val alCambiar: (Prefs) -> Unit, val alRegistro: () -> Unit,
                   val laser: String? = null, val laserConectado: Boolean = false, val alLaser: () -> Unit = {},
                   val respaldo: Boolean = false, val alCarpeta: () -> Unit = {}, val alRespaldar: () -> Unit = {},
                   val alLapiz: () -> Unit = {}, val alProbarLapiz: (() -> Unit)? = null, val alMedir: (() -> Unit)? = null,
                   val alVolver: (() -> Unit)? = null, val alCerrar: (() -> Unit)? = null) : Tarjeta(ctx) {
    private var filaLaser: LinearLayout? = null
    private var detalleTinta: TextView? = null
    private var laserEstado = laser; private var laserOn = laserConectado
    /**
     * 2.14 (Rafael: «vamos a organizar el menú ajustes»): Ajustes en páginas cortas en vez de una lista larga. Lo que
     * ya tiene botón propio (Orto, Eje guía, Imán en la barra; cotas y áreas en Vista; tipo de hoja en el botón de la
     * hoja) ya no se repite aquí.
     */
    var pagina = "inicio"; private set

    init { setPadding(0, dp(4), 0, dp(6)); mostrar("inicio") }

    fun mostrar(pag: String) {
        pagina = pag; removeAllViews(); filaLaser = null; detalleTinta = null
        val titulos = mapOf("inicio" to "Ajustes", "dibujo" to "Dibujo", "lapiz" to "Lápiz", "tinta" to "Pantalla de tinta",
            "laser" to "Distanciómetro láser", "respaldo" to "Respaldo en la nube", "diagnostico" to "Diagnóstico")
        addView(Ui.encabezado(context, titulos[pag] ?: "Ajustes", null, if (pag == "inicio") alVolver else ({ mostrar("inicio") }), alCerrar))
        val scroll = ScrollView(context).apply { isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER }
        val col = LinearLayout(context).apply { orientation = VERTICAL }
        scroll.addView(col); addView(scroll, LayoutParams(-1, -2))
        when (pag) {
            "inicio" -> inicio(col); "dibujo" -> dibujo(col); "lapiz" -> alProbarLapiz?.let { SeccionLapiz.armar(context, col, mostrarTintaViwoods, alLapiz, it, "lapiz") }
            "tinta" -> tinta(col); "laser" -> laserPag(col); "respaldo" -> respaldoPag(col); "diagnostico" -> diagnostico(col)
        }
        requestLayout()
    }

    private fun nota(t: String) = Ui.texto(context, t, 12.5f, Estilo.G1).apply {
        setLineSpacing(0f, 1.3f); layoutParams = LayoutParams(-1, -2).apply { setMargins(dp(18), dp(2), dp(18), dp(12)) }
    }
    private fun pct(k: Int) = if (k <= 0) "0 % · a mano alzada" else "$k %"

    private fun inicio(col: LinearLayout) {
        var primera = true
        fun nav(icono: String, t: String, valor: String?, pag: String) { col.addView(Ui.filaNav(context, icono, t, valor, !primera) { mostrar(pag) }); primera = false }
        nav("lapiz", "Dibujo", "Corrección ${pct(prefs.k.toInt())}", "dibujo")
        if (alProbarLapiz != null) nav("pen", "Lápiz", "Botón, goma, vértices", "lapiz")
        if (mostrarTintaViwoods) nav("vista", "Pantalla de tinta", if (prefs.tinta != "basica") "Rápida" else "Normal", "tinta")
        if (laser != null) nav("regla", "Distanciómetro láser", if (laserOn) "Conectado" else null, "laser")
        if (respaldo) nav("nube", "Respaldo en la nube", if (prefs.respaldo.isNotEmpty()) prefs.respaldoNombre.ifEmpty { "Carpeta elegida" } else "Sin carpeta", "respaldo")
        nav("sliders", "Diagnóstico", "Registro y rendimiento", "diagnostico")
        col.addView(nota("Orto, Eje guía e Imán están en la barra de herramientas; cotas y áreas, en Vista; el tipo de hoja y las plantas, en el botón con el nombre de la hoja."))
        val version = try { context.packageManager.getPackageInfo(context.packageName, 0).versionName } catch (_: Exception) { "" }
        col.addView(Ui.texto(context, "Trazario $version", 12f, Estilo.G1).apply { gravity = Gravity.CENTER; setPadding(dp(18), dp(4), dp(18), dp(8)) }, LayoutParams(-1, -2))
    }

    private fun dibujo(col: LinearLayout) {
        val kOut = Ui.texto(context, pct(prefs.k.toInt()), 15f, Estilo.G1).apply { fontFeatureSettings = "tnum" }
        val rng = LinearLayout(context).apply { orientation = VERTICAL; setPadding(dp(18), dp(10), dp(18), dp(12)) }
        val lab = LinearLayout(context).apply { orientation = HORIZONTAL }
        lab.addView(Ui.texto(context, "Corrección del trazo", 15f), LayoutParams(0, -2, 1f)); lab.addView(kOut)
        rng.addView(lab)
        val d = Deslizador(context); d.valor = prefs.k.toInt()
        d.alCambiar = { v -> prefs.k = v.toDouble(); kOut.text = pct(v); alCambiar(prefs) }
        rng.addView(d, LayoutParams(-1, -2).apply { topMargin = dp(8) })
        val ends = LinearLayout(context).apply { orientation = HORIZONTAL }
        ends.addView(Ui.texto(context, "A mano alzada", 12f, Estilo.G1), LayoutParams(0, -2, 1f))
        ends.addView(Ui.texto(context, "Geometría limpia", 12f, Estilo.G1))
        rng.addView(ends, LayoutParams(-1, -2).apply { topMargin = dp(6) })
        col.addView(rng)
        col.addView(nota("En 0 % el trazo queda como lo dibujaste (sin rectas, arcos ni Orto). Desde 5 % se corrige: más alto, más limpio."))
        val dedo = Interruptor(context, "Dibujar con el dedo").apply { encendido = prefs.finger; alCambiar = { prefs.finger = it; this@PanelAjustes.alCambiar(prefs) } }
        col.addView(Ui.fila(context, "Dibujar con el dedo", "Apagado: el dedo mueve, hace zoom y toca cotas", dedo, true))
        val ges = Interruptor(context, "Deshacer con dos dedos").apply { encendido = prefs.gestos; alCambiar = { prefs.gestos = it; this@PanelAjustes.alCambiar(prefs) } }
        col.addView(Ui.fila(context, "Deshacer con dos dedos", "Toque rápido: dos dedos deshacen, tres rehacen", ges, true))
        // 2.17 trazo doble
        val dob = Interruptor(context, "Conservar mi trazo al corregir").apply { encendido = prefs.trazoDoble; alCambiar = { prefs.trazoDoble = it; this@PanelAjustes.alCambiar(prefs) } }
        col.addView(Ui.fila(context, "Conservar mi trazo al corregir", "«Corregir» mide cada lado exacto pero se sigue viendo tu línea", dob, true))
        // 2.20 (Rafael: «el reconocimiento… en cosas pequeñas como cuadrados lo vuelve círculo»)
        val fms = Interruptor(context, "Reconocer formas chicas").apply { encendido = prefs.formas; alCambiar = { prefs.formas = it; this@PanelAjustes.alCambiar(prefs) } }
        col.addView(Ui.fila(context, "Reconocer formas chicas", "Cuadro, rectángulo, triángulo o círculo por cómo ajusta, no por esquinas (2.20)", fms, true))
        if (!Estilo.tintaElectronica) {
            val anim = Interruptor(context, "Animaciones").apply { encendido = prefs.animaciones; alCambiar = { prefs.animaciones = it; Animar.permitidas = it; this@PanelAjustes.alCambiar(prefs) } }
            col.addView(Ui.fila(context, "Animaciones", "Menús y zoom con movimiento suave (en tinta electrónica siempre apagadas)", anim, true))
        }
    }

    private fun tinta(col: LinearLayout) {
        val sw = Interruptor(context, "Tinta rápida de Viwoods").apply { encendido = prefs.tinta != "basica"; alCambiar = { prefs.tinta = if (it) "auto" else "basica"; this@PanelAjustes.alCambiar(prefs) } }
        val f = Ui.fila(context, "Tinta rápida", estadoTintaTexto, sw, false)
        detalleTinta = f.findViewWithTag("detalle")
        col.addView(f)
        col.addView(nota("El lápiz dibuja directo en la pantalla, como en las notas de Viwoods. Al soltar, el trazo se vuelve muro."))
        alProbarLapiz?.let { SeccionLapiz.armar(context, col, mostrarTintaViwoods, alLapiz, it, "tinta") }
    }

    private fun laserPag(col: LinearLayout) {
        val f = LinearLayout(context).apply { orientation = VERTICAL }
        filaLaser = f; armarLaser(laserEstado ?: "", laserOn)
        col.addView(f)
        col.addView(nota("Leica DISTO o Bosch GLM con Bluetooth. Con una cota abierta, cada medida del láser se escribe sola y pasa al lado siguiente."))
    }

    private fun respaldoPag(col: LinearLayout) {
        val hay = prefs.respaldo.isNotEmpty()
        col.addView(Ui.fila(context, if (hay) "Carpeta" else "Sin carpeta", if (hay) prefs.respaldoNombre.ifEmpty { "Carpeta elegida" } else "Elige una carpeta de Drive, OneDrive o Dropbox", null, false))
        col.addView(Ui.boton(context, if (hay) "Cambiar carpeta" else "Elegir carpeta", "nube", Estilo.INK, alCarpeta))
        if (hay) {
            val auto = Interruptor(context, "Respaldar al salir de la hoja").apply { encendido = prefs.respaldoAuto; alCambiar = { prefs.respaldoAuto = it; this@PanelAjustes.alCambiar(prefs) } }
            col.addView(Ui.fila(context, "Al salir de la hoja", "Sube solo lo que cambió", auto, true))
            col.addView(Ui.boton(context, "Respaldar esta libreta ahora", "share", Estilo.INK, alRespaldar))
        }
        col.addView(nota("En la carpeta queda Trazario/<libreta> con el DXF, DWG y PDF de cada hoja para abrir en la PC, y los datos y fotos para recuperar la libreta."))
    }

    private fun diagnostico(col: LinearLayout) {
        col.addView(Ui.filaNav(context, null, "Compartir el registro", null, false, alRegistro))
        alMedir?.let { col.addView(Ui.filaNav(context, null, "Medir rendimiento", "~10 s", true, it)) }
        alProbarLapiz?.let { col.addView(Ui.filaNav(context, null, "Probar lápiz", null, true, it)) }
        val vig = Interruptor(context, "Vigilar trabas").apply { encendido = AjustesLapiz.vigia; alCambiar = { AjustesLapiz.vigia = it; Vigia.encendido = it; AjustesLapiz.guardar() } }
        col.addView(Ui.fila(context, "Vigilar trabas", "Si la pantalla se congela, anota en el registro en qué se atoró. Solo trabaja mientras dibujas", vig, true))
        col.addView(nota("Medir rendimiento prueba en esta tableta el pintado, el blanco y negro, el refresco y la tinta rápida, y resume tu uso real. Todo queda en el registro."))
    }

    fun estadoTinta(t: String) { estadoTintaTexto = t; detalleTinta?.text = t }

    private fun armarLaser(estado: String, conectado: Boolean) {
        val f = filaLaser ?: return; f.removeAllViews()
        f.addView(Ui.fila(context, if (conectado) "Distanciómetro" else "Sin distanciómetro", estado, null, false))
        f.addView(Ui.boton(context, if (conectado) "Desconectar" else "Conectar distanciómetro", if (conectado) "x" else "plus", if (conectado) Estilo.PELIGRO else Estilo.INK, alLaser))
    }
    fun estadoLaser(e: String, conectado: Boolean) { laserEstado = e; laserOn = conectado; armarLaser(e, conectado) }
}

/** Botón chico de texto (dentro de una fila): pastilla gris clara, 44 dp de alto para el dedo. */
@SuppressLint("ViewConstructor")
class BotonChico(ctx: Context, val t: String, a: () -> Unit) : Control(ctx, t) {
    private val p = Estilo.texto(14f, Estilo.INK, Estilo.sistemaSemi).apply { textAlign = Paint.Align.CENTER }
    private val q = Paint(Paint.ANTI_ALIAS_FLAG)
    init { alTocar = a }
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(p.measureText(t).toInt() + dp(26), dp(44))
    override fun onDraw(c: Canvas) {
        val r = RectF(0f, dp(5f), width.toFloat(), height - dp(5f))
        q.style = Paint.Style.FILL; q.color = if (apretado) Estilo.INK else Estilo.G3; c.drawRoundRect(r, dp(9f), dp(9f), q)
        if (Estilo.tintaElectronica && !apretado) { q.style = Paint.Style.STROKE; q.strokeWidth = dp(1f); q.color = Estilo.G2; c.drawRoundRect(r, dp(9f), dp(9f), q) }
        p.color = if (apretado) Estilo.BLANCO else Estilo.INK
        val fm = p.fontMetrics; c.drawText(t, width / 2f, height / 2f - (fm.ascent + fm.descent) / 2, p)
    }
}

/**
 * 2.5: el menú ☰ de la hoja. Todo lo que antes estaba suelto arriba a la derecha (cotas, ajustes, exportar), ordenado:
 * Exportar · Vista · Hoja · Ajustes. Lo de la vista se cambia aquí mismo; exportar es un toque.
 */
class PanelMenu(ctx: Context, titulo: String, sub: String,
                hayDwg: Boolean, hayFotos: Boolean, cotas: Boolean, areas: Boolean, totales: Boolean, calco: String, clase: String,
                alExportar: (String, Boolean) -> Unit, alPdf: () -> Unit, alFotos: () -> Unit,
                alCotas: (Boolean) -> Unit, alAreas: (Boolean) -> Unit, alTotales: (Boolean) -> Unit, alCalco: () -> Unit, alEncuadrar: () -> Unit,
                alHojas: () -> Unit, alAjustes: () -> Unit, alCerrar: () -> Unit, alCuantificar: () -> Unit = {},
                /** 2.11: qué secciones lleva (las islas abren Vista y Exportar por separado). */
                secciones: Set<String> = setOf("exportar", "vista", "hoja", "app")) : Tarjeta(ctx) {
    init {
        setPadding(0, dp(4), 0, dp(6))
        addView(Ui.encabezado(ctx, titulo, sub, null, alCerrar))
        val scroll = ScrollView(ctx).apply { isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER }
        val col = LinearLayout(ctx).apply { orientation = VERTICAL }
        scroll.addView(col); addView(scroll, LayoutParams(-1, -2))

        if ("exportar" in secciones) {
        col.addView(Ui.titulo(ctx, "Exportar"))
        col.addView(Ui.filaBotones(ctx, "dxf", "DXF", "AutoCAD R12 · metros", listOf("Guardar" to { alExportar("dxf", false) }, "Compartir" to { alExportar("dxf", true) }), false))
        if (hayDwg) col.addView(Ui.filaBotones(ctx, "dxf", "DWG", "AutoCAD 2000", listOf("Guardar" to { alExportar("dwg", false) }, "Compartir" to { alExportar("dwg", true) }), true))
        col.addView(Ui.filaNav(ctx, "doc", "PDF a escala", null, true, alPdf))
        if (hayFotos) col.addView(Ui.filaNav(ctx, "foto", "Fotos de las notas", null, true, alFotos))
        if (clase == "planta") col.addView(Ui.filaNav(ctx, "local", "Áreas y muros", "Tabla y CSV", true, alCuantificar))
        }

        if ("vista" in secciones) {
        col.addView(Ui.titulo(ctx, "Vista"))
        val sc = Interruptor(ctx, "Cotas").apply { encendido = cotas; alCambiar = alCotas }
        col.addView(Ui.fila(ctx, "Cotas", "Ocultas: al tocar un trazo se ven las suyas", sc, false))
        val sa = Interruptor(ctx, "Áreas").apply { encendido = areas; alCambiar = alAreas }
        col.addView(Ui.fila(ctx, "Áreas", "Ocultas: al tocar un cuarto se ve la suya", sa, true))
        val st = Interruptor(ctx, "Cotas totales").apply { encendido = totales; alCambiar = alTotales }
        col.addView(Ui.fila(ctx, "Cotas totales", "Ancho y alto completos de lo que no es rectángulo", st, true))
        col.addView(Ui.filaNav(ctx, "calco", "Calco de otra hoja", calco, true, alCalco))
        col.addView(Ui.filaNav(ctx, "fit", "Encuadrar el dibujo", null, true, alEncuadrar))
        }

        // 2.14: el tipo de hoja y Vaciar ya no van aquí (Rafael: «lo estás repitiendo»): el tipo y las plantas están en
        // el botón de la hoja y Vaciar en la Goma. En el celular, donde el nombre de la hoja no cabe arriba, queda la entrada.
        if ("hoja" in secciones) {
        col.addView(Ui.titulo(ctx, "Hoja"))
        col.addView(Ui.filaNav(ctx, "planta", "Hojas y plantas", clase.replaceFirstChar { it.uppercase() }, false, alHojas))
        }

        if ("app" in secciones) {
        col.addView(Ui.titulo(ctx, "App"))
        col.addView(Ui.filaNav(ctx, "ajustes", "Ajustes", "Dibujo, lápiz, láser, respaldo", false, alAjustes))
        val version = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName } catch (_: Exception) { "" }
        col.addView(Ui.texto(ctx, "Trazario $version", 12f, Estilo.G1).apply { gravity = Gravity.CENTER; setPadding(dp(18), dp(12), dp(18), dp(6)) }, LayoutParams(-1, -2))
        }
    }
}

/** Menú en tarjeta: una lista de opciones con icono (exportar, opciones de hoja o libreta). */
class Menu(ctx: Context, titulo: String?, opciones: List<Triple<String, String?, () -> Unit>>, peligrosa: String? = null) : Tarjeta(ctx) {
    init {
        if (titulo != null) addView(Ui.titulo(ctx, titulo, seccion = false))
        for ((i, o) in opciones.withIndex()) addView(Ui.boton(ctx, o.first, o.second, if (o.first == peligrosa) Estilo.PELIGRO else Estilo.INK, o.third, lineaArriba = i > 0 || titulo != null))
    }
}

/** En el celular, el grosor y la referencia del muro van en su propia tarjeta (plan §5.4). */
class PanelMuro(ctx: Context, val botonesGrosor: List<BotonGrosor>, val botonesRef: List<BotonRef>?, arriba: List<View> = emptyList()) : Tarjeta(ctx) {
    /** El título de la línea de referencia (se esconde, con los botones, cuando se dibuja con línea). Va antes de init. */
    var tituloRef: View? = null
    init {
        for (v in arriba) addView(v)
        addView(Ui.titulo(ctx, "Grosor"))
        val g = Pastilla(ctx, relleno = 0, hueco = 2).apply { setWillNotDraw(true) }
        botonesGrosor.forEach { (it.parent as? ViewGroup)?.removeView(it); g.addView(it) }
        addView(g, LayoutParams(-2, -2).apply { setMargins(dp(12), 0, dp(12), dp(if (botonesRef == null) 8 else 6)) })
        if (botonesRef != null) armarRefs(ctx, botonesRef)
    }
    private fun armarRefs(ctx: Context, botonesRef: List<BotonRef>) {
        val t = Ui.titulo(ctx, "Línea de referencia del muro"); tituloRef = t
        if (botonesRef.all { it.visibility == View.GONE }) t.visibility = View.GONE
        addView(t)
        val r = Pastilla(ctx, relleno = 0, hueco = 2).apply { setWillNotDraw(true) }
        botonesRef.forEach { (it.parent as? ViewGroup)?.removeView(it); r.addView(it) }
        addView(r, LayoutParams(-2, -2).apply { setMargins(dp(12), 0, dp(12), dp(8)) })
    }
}

/** Diálogo de nombre (renombrar o crear): aquí sí se usa el teclado del sistema, porque es texto. */
class DialogoNombre(ctx: Context, titulo: String, inicial: String, val alAceptar: (String) -> Unit, val alCerrar: () -> Unit) : FrameLayout(ctx) {
    private val campo = EditText(ctx)
    init {
        setBackgroundColor(0x33000000)
        isClickable = true
        val t = Tarjeta(ctx).apply { setPadding(0, dp(6), 0, dp(12)) }
        t.addView(Ui.titulo(ctx, titulo, seccion = false))
        campo.setText(inicial); campo.setSelection(inicial.length); campo.setSingleLine(); campo.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17f)
        campo.setTextColor(Estilo.INK); campo.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        campo.imeOptions = EditorInfo.IME_ACTION_DONE
        campo.background = android.graphics.drawable.GradientDrawable().apply { setColor(Estilo.G3); cornerRadius = dp(10f) }
        campo.setPadding(dp(12), dp(10), dp(12), dp(10))
        campo.setOnEditorActionListener { _, _, _ -> aceptar(); true }
        t.addView(campo, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(18), dp(6), dp(18), dp(12)) })
        val fila = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
        fila.addView(botonTexto(ctx, "Cancelar", Estilo.G1) { cerrar() })
        fila.addView(botonTexto(ctx, "Aceptar", Estilo.INK) { aceptar() })
        t.addView(fila, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(10), 0, dp(10), 0) })
        addView(t, LayoutParams(Math.min(dp(360), (ctx.resources.displayMetrics.widthPixels * .9f).toInt()), -2, Gravity.CENTER))
        post { campo.requestFocus(); (ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(campo, 0) }
    }
    private fun botonTexto(ctx: Context, t: String, color: Int, a: () -> Unit) = object : Control(ctx, t) {
        val p = Estilo.texto(15f, color, Estilo.sistemaSemi).apply { textAlign = Paint.Align.CENTER }
        override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(p.measureText(t).toInt() + dp(32), dp(44))
        override fun onDraw(c: Canvas) {
            if (apretado) { val q = Paint(Paint.ANTI_ALIAS_FLAG); q.color = Estilo.G3; c.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), dp(10f), dp(10f), q) }
            val fm = p.fontMetrics; c.drawText(t, width / 2f, height / 2f - (fm.ascent + fm.descent) / 2, p)
        }
    }.apply { alTocar = a }
    private fun ocultarTeclado() { (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(campo.windowToken, 0) }
    private fun aceptar() { val t = campo.text.toString().trim(); ocultarTeclado(); if (t.isNotEmpty()) alAceptar(t); alCerrar() }
    fun cerrar() { ocultarTeclado(); alCerrar() }
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked == MotionEvent.ACTION_UP) cerrar(); return true }
}

/** Aviso (.toast): fondo tinta, texto blanco, 2.6 s. */
class Aviso(ctx: Context) : TextView(ctx) {
    private val ocultar = Runnable { visibility = GONE }
    init {
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f); setTextColor(Estilo.BLANCO); typeface = Estilo.sistema; gravity = Gravity.CENTER
        setPadding(dp(16), dp(10), dp(16), dp(10)); visibility = GONE
        background = android.graphics.drawable.GradientDrawable().apply { setColor(Estilo.INK); cornerRadius = dp(12f) }
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES; accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }
    fun mostrar(m: String) { val nuevo = visibility != VISIBLE; text = m; visibility = VISIBLE; if (nuevo) Animar.aparecer(this, 12f, .9f); removeCallbacks(ocultar); postDelayed(ocultar, 2600) }
}
