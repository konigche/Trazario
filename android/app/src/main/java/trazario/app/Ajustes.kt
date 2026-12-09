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
class PanelAjustes(ctx: Context, prefs: Prefs, val mostrarTintaViwoods: Boolean, estadoTinta: String,
                   val alCambiar: (Prefs) -> Unit, val alHojaNueva: () -> Unit, val alCotas: () -> Unit, val alRegistro: () -> Unit,
                   val alCotas2: () -> Unit = {}, calco: String? = null, val alCalco: () -> Unit = {},
                   laser: String? = null, laserConectado: Boolean = false, val alLaser: () -> Unit = {},
                   respaldo: Boolean = false, val alCarpeta: () -> Unit = {}, val alRespaldar: () -> Unit = {},
                   val alLapiz: () -> Unit = {}, val alProbarLapiz: (() -> Unit)? = null) : Tarjeta(ctx) {
    private var filaLaser: LinearLayout? = null
    private val kOut = Ui.texto(ctx, "${prefs.k.toInt()}%", 15f, Estilo.G1).apply { fontFeatureSettings = "tnum" }
    private var detalleTinta: TextView? = null

    init {
        val scroll = ScrollView(ctx).apply { isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER }
        val col = LinearLayout(ctx).apply { orientation = VERTICAL }
        scroll.addView(col)
        addView(scroll, LayoutParams(-1, -2))
        fun nota(t: String) = Ui.texto(ctx, t, 12.5f, Estilo.G1).apply {
            setLineSpacing(0f, 1.3f); layoutParams = LayoutParams(-1, -2).apply { setMargins(dp(18), dp(2), dp(18), dp(12)) }
        }

        col.addView(Ui.titulo(ctx, "Dibujo"))
        // rango de corrección
        val rng = LinearLayout(ctx).apply { orientation = VERTICAL; setPadding(dp(18), dp(10), dp(18), dp(12)) }
        val lab = LinearLayout(ctx).apply { orientation = HORIZONTAL }
        lab.addView(Ui.texto(ctx, "Corrección del trazo", 15f), LayoutParams(0, -2, 1f)); lab.addView(kOut)
        rng.addView(lab)
        val d = Deslizador(ctx); d.valor = prefs.k.toInt()
        d.alCambiar = { v -> prefs.k = v.toDouble(); kOut.text = "$v%"; alCambiar(prefs) }
        rng.addView(d, LayoutParams(-1, -2).apply { topMargin = dp(8) })
        val ends = LinearLayout(ctx).apply { orientation = HORIZONTAL }
        ends.addView(Ui.texto(ctx, "Respeta tu mano", 12f, Estilo.G1), LayoutParams(0, -2, 1f))
        ends.addView(Ui.texto(ctx, "Geometría limpia", 12f, Estilo.G1))
        rng.addView(ends, LayoutParams(-1, -2).apply { topMargin = dp(6) })
        col.addView(rng)
        val orto = Interruptor(ctx, "Orto").apply { encendido = prefs.orto; alCambiar = { prefs.orto = it; this@PanelAjustes.alCambiar(prefs) } }
        col.addView(Ui.fila(ctx, "Orto", "Endereza a 0° y 90° lo que ya va casi recto", orto, true))
        val dedo = Interruptor(ctx, "Dibujar con el dedo").apply { encendido = prefs.finger; alCambiar = { prefs.finger = it; this@PanelAjustes.alCambiar(prefs) } }
        col.addView(Ui.fila(ctx, "Dibujar con el dedo", "Apagado: el dedo mueve, hace zoom y toca cotas", dedo, true))

        col.addView(Ui.titulo(ctx, "Plano"))
        val cotas = Interruptor(ctx, "Mostrar cotas").apply { encendido = prefs.cotas; alCambiar = { if (it != prefs.cotas) this@PanelAjustes.alCotas() } }
        col.addView(Ui.fila(ctx, "Mostrar cotas", "Ocultas: tocar un trazo muestra solo las suyas", cotas, false))
        val totales = Interruptor(ctx, "Cotas totales").apply { encendido = prefs.totales; alCambiar = { prefs.totales = it; this@PanelAjustes.alCambiar(prefs); this@PanelAjustes.alCotas2() } }
        col.addView(Ui.fila(ctx, "Cotas totales", "Ancho y alto completos de los locales que no son rectángulos", totales, true))
        if (calco != null) col.addView(Ui.boton(ctx, "Calco de otra planta: $calco", "calco", Estilo.INK, alCalco))

        if (laser != null) {
            col.addView(Ui.titulo(ctx, "Distanciómetro láser"))
            val f = LinearLayout(ctx).apply { orientation = VERTICAL }
            filaLaser = f; armarLaser(laser, laserConectado)
            col.addView(f)
            col.addView(nota("Leica DISTO o Bosch GLM con Bluetooth. Con una cota abierta, cada medida del láser se escribe sola y pasa al lado siguiente."))
        }

        if (respaldo) {
            col.addView(Ui.titulo(ctx, "Respaldo en la nube"))
            val hay = prefs.respaldo.isNotEmpty()
            col.addView(Ui.fila(ctx, if (hay) "Carpeta" else "Sin carpeta", if (hay) prefs.respaldoNombre.ifEmpty { "Carpeta elegida" } else "Elige una carpeta de Drive, OneDrive o Dropbox", null, false))
            col.addView(Ui.boton(ctx, if (hay) "Cambiar carpeta" else "Elegir carpeta", "nube", Estilo.INK, alCarpeta))
            if (hay) {
                val auto = Interruptor(ctx, "Respaldar al salir de la hoja").apply { encendido = prefs.respaldoAuto; alCambiar = { prefs.respaldoAuto = it; this@PanelAjustes.alCambiar(prefs) } }
                col.addView(Ui.fila(ctx, "Al salir de la hoja", "Sube solo lo que cambió", auto, true))
                col.addView(Ui.boton(ctx, "Respaldar esta libreta ahora", "share", Estilo.INK, alRespaldar))
            }
            col.addView(nota("En la carpeta queda Trazario/<libreta> con el DXF, DWG y PDF de cada hoja para abrir en la PC, y los datos y fotos para recuperar la libreta."))
        }

        if (mostrarTintaViwoods) {
            col.addView(Ui.titulo(ctx, "Pantalla de tinta"))
            val sw = Interruptor(ctx, "Tinta rápida de Viwoods").apply { encendido = prefs.tinta != "basica"; alCambiar = { prefs.tinta = if (it) "auto" else "basica"; this@PanelAjustes.alCambiar(prefs) } }
            val f = Ui.fila(ctx, "Tinta rápida", estadoTinta, sw, false)
            detalleTinta = f.findViewWithTag("detalle")
            col.addView(f)
            col.addView(nota("El lápiz dibuja directo en la pantalla, como en las notas de Viwoods. Al soltar, el trazo se vuelve muro."))
        }

        alProbarLapiz?.let { SeccionLapiz.armar(ctx, col, mostrarTintaViwoods, alLapiz, it) }

        col.addView(Ui.boton(ctx, "Hoja nueva", "doc", Estilo.PELIGRO, alHojaNueva))
        col.addView(Ui.boton(ctx, "Registro de diagnóstico", null, Estilo.G1, alRegistro))
        val version = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName } catch (_: Exception) { "" }
        col.addView(Ui.texto(ctx, "Trazario $version", 12f, Estilo.G1).apply { gravity = Gravity.CENTER; setPadding(dp(18), dp(8), dp(18), dp(8)) }, LayoutParams(-1, -2))
    }

    fun estadoTinta(t: String) { detalleTinta?.text = t }

    private fun armarLaser(estado: String, conectado: Boolean) {
        val f = filaLaser ?: return; f.removeAllViews()
        f.addView(Ui.fila(context, if (conectado) "Distanciómetro" else "Sin distanciómetro", estado, null, false))
        f.addView(Ui.boton(context, if (conectado) "Desconectar" else "Conectar distanciómetro", if (conectado) "x" else "plus", if (conectado) Estilo.PELIGRO else Estilo.INK, alLaser))
    }
    fun estadoLaser(e: String, conectado: Boolean) = armarLaser(e, conectado)
}

/** Menú en tarjeta: una lista de opciones con icono (exportar, opciones de hoja o libreta). */
class Menu(ctx: Context, titulo: String?, opciones: List<Triple<String, String?, () -> Unit>>, peligrosa: String? = null) : Tarjeta(ctx) {
    init {
        if (titulo != null) addView(Ui.titulo(ctx, titulo, seccion = false))
        for ((i, o) in opciones.withIndex()) addView(Ui.boton(ctx, o.first, o.second, if (o.first == peligrosa) Estilo.PELIGRO else Estilo.INK, o.third, lineaArriba = i > 0 || titulo != null))
    }
}

/** En el celular, el grosor y la referencia del muro van en su propia tarjeta (plan §5.4). */
class PanelMuro(ctx: Context, val botonesGrosor: List<BotonGrosor>, val botonesRef: List<BotonRef>?) : Tarjeta(ctx) {
    init {
        addView(Ui.titulo(ctx, "Grosor"))
        val g = Pastilla(ctx, relleno = 0, hueco = 2).apply { setWillNotDraw(true) }
        botonesGrosor.forEach { (it.parent as? ViewGroup)?.removeView(it); g.addView(it) }
        addView(g, LayoutParams(-2, -2).apply { setMargins(dp(12), 0, dp(12), dp(if (botonesRef == null) 8 else 6)) })
        if (botonesRef != null) armarRefs(ctx, botonesRef)
    }
    private fun armarRefs(ctx: Context, botonesRef: List<BotonRef>) {
        addView(Ui.titulo(ctx, "Línea de referencia del muro"))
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
    fun mostrar(m: String) { text = m; visibility = VISIBLE; removeCallbacks(ocultar); postDelayed(ocultar, 2600) }
}
