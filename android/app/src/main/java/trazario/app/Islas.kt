package trazario.app

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import trazario.app.Estilo.dp

/**
 * 2.11: los menús en islas (como Shapr3D). Botones rectangulares con icono y nombre; lo activo va relleno en negro.
 * En tinta electrónica las islas llevan borde negro y nada se anima.
 */
@SuppressLint("ViewConstructor")
class BotonIsla(ctx: Context, var icono: String, etiqueta: String, descripcion: String? = null) : Control(ctx, descripcion ?: etiqueta) {
    var etiqueta: String = etiqueta; set(v) { if (field != v) { field = v; requestLayout(); invalidate() } }
    /** 2.12: solo icono (48 dp); el nombre sale al mantener presionado. Con nombre, 64 dp (52 en celular). */
    var conNombre = false; set(v) { if (field != v) { field = v; requestLayout(); invalidate() } }
    /** Lado del botón con nombre (64 en tableta, 52 en celular). */
    var lado = 64; set(v) { if (field != v) { field = v; requestLayout() } }
    /** Marca chica abajo a la derecha (el grosor actual en el Lápiz): dice que un segundo toque abre más opciones. */
    var marca: String? = null; set(v) { if (field != v) { field = v; invalidate() } }
    /** Interruptor apagado (Orto, Eje guía, Imán): el icono va tachado. Encendido se ve normal, sin bloque negro. */
    var apagado = false; set(v) { if (field != v) { field = v; invalidate() } }
    private val txt = Estilo.texto(12f, Estilo.INK, Estilo.sistemaSemi).apply { textAlign = Paint.Align.CENTER }
    private val pm = Estilo.texto(9.5f, Estilo.INK, Estilo.sistemaNegrita).apply { textAlign = Paint.Align.RIGHT }
    private val q = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    override fun onMeasure(w: Int, h: Int) {
        if (!conNombre) { setMeasuredDimension(dp(48), dp(48)); return }
        txt.textSize = dp(if (lado < 60) 10.5f else 12f)
        setMeasuredDimension(Math.max(dp(lado), txt.measureText(etiqueta).toInt() + dp(12)), dp(lado))
    }
    override fun onDraw(c: Canvas) {
        r.set(0f, 0f, width.toFloat(), height.toFloat())
        if (activo || apretado) { q.color = if (activo) Estilo.INK else Estilo.G3; c.drawRoundRect(r, dp(10f), dp(10f), q) }
        val col = if (!habilitado) Estilo.DESHABILITADO else if (activo) Estilo.BLANCO else Estilo.INK
        if (!conNombre) {
            val m = marca
            Iconos.dibujar(c, icono, width / 2f - (if (m != null) dp(3f) else 0f), height / 2f - (if (m != null) dp(3f) else 0f), dp(24f), col, 1.9f)
            if (m != null) { pm.color = col; c.drawText(m, width - dp(4f), height - dp(5f), pm) }
            if (apagado) { q.color = col; q.strokeWidth = dp(2f); q.strokeCap = Paint.Cap.ROUND
                c.drawLine(width / 2f - dp(13f), height / 2f + dp(13f), width / 2f + dp(13f), height / 2f - dp(13f), q)
                q.color = if (apretado) Estilo.G3 else Estilo.BLANCO; q.strokeWidth = dp(1.2f)
                c.drawLine(width / 2f - dp(13f) + dp(2f), height / 2f + dp(13f) + dp(.5f), width / 2f + dp(13f) + dp(2f), height / 2f - dp(13f) + dp(.5f), q) }
            return
        }
        val chico = lado < 60
        Iconos.dibujar(c, icono, width / 2f, height / 2f - dp(if (chico) 7f else 8f), dp(if (chico) 22f else 26f), col, 1.9f)
        txt.color = col; c.drawText(etiqueta, width / 2f, height - dp(if (chico) 7f else 9f), txt)
    }
}

/** Nombre de la hoja con su tipo debajo; al tocarlo abre el menú de la hoja. */
@SuppressLint("ViewConstructor")
class TituloHoja(ctx: Context) : Control(ctx, "Hoja") {
    var nombre = ""; set(v) { if (field != v) { field = v; contentDescription = v; requestLayout(); invalidate() } }
    var sub = ""; set(v) { if (field != v) { field = v; requestLayout(); invalidate() } }
    /** Ancho máximo (px); lo que no cabe termina en «…». */
    var maxAncho = Int.MAX_VALUE
    private val p1 = Estilo.texto(15f, Estilo.INK, Estilo.sistemaNegrita)
    private val p2 = Estilo.texto(12.5f, Estilo.G1, Estilo.sistemaMedio)
    private val q = Paint(Paint.ANTI_ALIAS_FLAG)
    private fun corta(t: String, p: Paint, m: Int) = android.text.TextUtils.ellipsize(t, android.text.TextPaint(p), m.toFloat(), android.text.TextUtils.TruncateAt.END).toString()
    override fun onMeasure(w: Int, h: Int) {
        val nat = Math.max(p1.measureText("$nombre ▾"), p2.measureText(sub)).toInt() + dp(20)
        setMeasuredDimension(Math.min(nat, maxAncho), dp(48))
    }
    override fun onDraw(c: Canvas) {
        if (apretado || activo) { q.color = if (activo) Estilo.INK else Estilo.G3; c.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), dp(10f), dp(10f), q) }
        val m = width - dp(20)
        p1.color = if (activo) Estilo.BLANCO else Estilo.INK; p2.color = if (activo) Estilo.BLANCO else if (Estilo.tintaElectronica) Estilo.INK else Estilo.G1
        c.drawText(corta("$nombre ▾", p1, m), dp(10f), height / 2f - dp(1f), p1)
        c.drawText(corta(sub, p2, m), dp(10f), height / 2f + dp(15f), p2)
    }
}

/** Separador de isla: vertical en las horizontales, horizontal en las verticales. */
class DivisorIsla(ctx: Context, private val vertical: Boolean) : View(ctx) {
    private val p = Paint().apply { color = if (Estilo.tintaElectronica) Estilo.INK else Estilo.G2 }
    override fun onMeasure(w: Int, h: Int) = if (vertical) setMeasuredDimension(dp(30), dp(9)) else setMeasuredDimension(dp(9), dp(30))
    override fun onDraw(c: Canvas) {
        if (vertical) c.drawRect(dp(4f), dp(4f), width - dp(4f), dp(5f), p) else c.drawRect(dp(4f), dp(4f), dp(5f), height - dp(4f), p)
    }
}

/** Una isla: fila (o columna) de controles sobre fondo blanco con borde; radio 14. */
class Isla(ctx: Context, val vertical: Boolean = false) : ViewGroup(ctx) {
    private val r = RectF()
    private val pad get() = dp(4)
    private val hueco get() = dp(1)
    init { setWillNotDraw(false); clipChildren = false; clipToPadding = false }
    override fun onMeasure(wSpec: Int, hSpec: Int) {
        var a = 0; var b = 0; var n = 0
        for (i in 0 until childCount) { val v = getChildAt(i); if (v.visibility == GONE) continue
            v.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
            val largo = if (vertical) v.measuredHeight else v.measuredWidth; val ancho = if (vertical) v.measuredWidth else v.measuredHeight
            a += largo + (if (n > 0) hueco else 0); b = maxOf(b, ancho); n++ }
        // en una columna todos los botones toman el ancho del más ancho (se ven como un riel parejo)
        if (vertical) for (i in 0 until childCount) { val v = getChildAt(i); if (v.visibility != GONE && v !is DivisorIsla && v.measuredWidth < b)
            v.measure(MeasureSpec.makeMeasureSpec(b, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(v.measuredHeight, MeasureSpec.EXACTLY)) }
        if (vertical) setMeasuredDimension(b + 2 * pad, a + 2 * pad) else setMeasuredDimension(a + 2 * pad, b + 2 * pad)
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, rr: Int, bb: Int) {
        var x = pad; var n = 0
        for (i in 0 until childCount) { val v = getChildAt(i); if (v.visibility == GONE) continue
            if (n > 0) x += hueco
            if (vertical) { val y0 = (width - v.measuredWidth) / 2; v.layout(y0, x, y0 + v.measuredWidth, x + v.measuredHeight); x += v.measuredHeight }
            else { val y0 = (height - v.measuredHeight) / 2; v.layout(x, y0, x + v.measuredWidth, y0 + v.measuredHeight); x += v.measuredWidth }
            n++ }
    }
    override fun onDraw(c: Canvas) {
        r.set(0f, 0f, width.toFloat(), height.toFloat())
        if (Estilo.tintaElectronica) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG); p.color = Estilo.BLANCO; c.drawRoundRect(r, dp(14f), dp(14f), p)
            p.style = Paint.Style.STROKE; p.strokeWidth = dp(1.5f); p.color = Estilo.INK
            val i = RectF(r); i.inset(dp(.75f), dp(.75f)); c.drawRoundRect(i, dp(13.5f), dp(13.5f), p)
        } else Estilo.pastilla(c, r, dp(14f))
    }
}

/**
 * 2.11: animaciones con resorte (Android normal). Nunca en tinta electrónica: ahí cada cuadro es un refresco del panel.
 * Todo pasa por aquí para que un solo interruptor (Ajustes → Animaciones) las apague.
 */
object Animar {
    @Volatile var permitidas = true
    val activo get() = permitidas && !Estilo.tintaElectronica
    private val resorte = OvershootInterpolator(1.4f)
    private val suave = PathInterpolator(.2f, 0f, 0f, 1f)

    /** Un panel o isla que aparece: crece desde [desdeY] (dp) con rebote leve y se aclara. */
    fun aparecer(v: View, desdeY: Float = 10f, escala: Float = .94f) {
        if (!activo) return
        v.animate().cancel()
        v.alpha = 0f; v.scaleX = escala; v.scaleY = escala; v.translationY = dp(desdeY)
        v.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setDuration(320).setInterpolator(resorte).start()
    }

    /** Desaparece y luego [fin] (quitarlo de la vista). Sin animaciones, [fin] de inmediato. */
    fun desaparecer(v: View, haciaY: Float = 8f, fin: () -> Unit) {
        if (!activo) { fin(); return }
        v.animate().cancel()
        v.animate().alpha(0f).scaleX(.96f).scaleY(.96f).translationY(dp(haciaY)).setDuration(150).setInterpolator(suave)
            .withEndAction { v.alpha = 1f; v.scaleX = 1f; v.scaleY = 1f; v.translationY = 0f; fin() }.start()
    }

    /** Al apoyar el dedo el botón se hunde un poco; al soltar regresa con resorte. */
    fun presionar(v: View, abajo: Boolean) {
        if (!activo) return
        if (abajo) v.animate().scaleX(.92f).scaleY(.92f).setDuration(90).setInterpolator(suave).start()
        else v.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(resorte).start()
    }

    /** Un botón que se acaba de activar da un pequeño salto. */
    fun saltar(v: View) {
        if (!activo) return
        v.animate().cancel(); v.scaleX = 1.1f; v.scaleY = 1.1f
        v.animate().scaleX(1f).scaleY(1f).setDuration(300).setInterpolator(resorte).start()
    }

    /** Anima un valor de 0 a 1 en [ms] (zoom y encuadre); sin animaciones llama paso(1) de una vez. */
    fun valor(ms: Long, paso: (Float) -> Unit): ValueAnimator? {
        if (!activo) { paso(1f); return null }
        return ValueAnimator.ofFloat(0f, 1f).apply { duration = ms; interpolator = DecelerateInterpolator(2f)
            addUpdateListener { paso(it.animatedValue as Float) }; start() }
    }
}

/** Un comando que se puede buscar: nombre, detalle gris, icono y qué hace. */
class Comando(val nombre: String, val detalle: String?, val icono: String?, val palabras: String = "", val hacer: () -> Unit)

/**
 * 2.11: Buscar (como la búsqueda de comandos de Shapr3D). Se escribe «sofá», «dxf» o «grosor» y sale la herramienta o la
 * pieza de la biblioteca; un toque la usa. Aquí sí se abre el teclado del sistema: es texto, no una medida.
 */
@SuppressLint("ViewConstructor")
class PanelBuscar(ctx: Context, private val comandos: List<Comando>, private val inicio: List<Comando>, alCerrar: () -> Unit) : Tarjeta(ctx) {
    private val campo = android.widget.EditText(ctx)
    private val lista = android.widget.LinearLayout(ctx).apply { orientation = VERTICAL }
    init {
        setPadding(0, dp(4), 0, dp(6))
        addView(Ui.encabezado(ctx, "Buscar", "Herramientas, piezas de la biblioteca y opciones", null, alCerrar))
        campo.setSingleLine(); campo.hint = "Escribe: sofá, puerta, DXF, grosor…"; campo.setHintTextColor(Estilo.G1)
        campo.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 17f); campo.setTextColor(Estilo.INK)
        campo.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        campo.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
        campo.background = android.graphics.drawable.GradientDrawable().apply {
            setColor(Estilo.G3); cornerRadius = dp(10f); if (Estilo.tintaElectronica) setStroke(dp(1), Estilo.INK) }
        campo.setPadding(dp(12), dp(10), dp(12), dp(10))
        campo.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) { mostrar(s?.toString() ?: "") }
        })
        campo.setOnEditorActionListener { _, _, _ -> resultados(campo.text.toString()).firstOrNull()?.let { ocultarTeclado(); it.hacer() }; true }
        addView(campo, LayoutParams(-1, -2).apply { setMargins(dp(14), dp(4), dp(14), dp(6)) })
        val scroll = android.widget.ScrollView(ctx).apply { isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER }
        scroll.addView(lista); addView(scroll, LayoutParams(-1, -2))
        mostrar("")
        post { campo.requestFocus(); (ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showSoftInput(campo, 0) }
    }

    /** Sin acentos ni mayúsculas, para que «comoda» encuentre «Cómoda». */
    private fun norm(t: String) = java.text.Normalizer.normalize(t.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    private fun resultados(q: String): List<Comando> {
        val t = norm(q.trim()); if (t.isEmpty()) return inicio
        val partes = t.split(Regex("\\s+"))
        return comandos.map { c -> val n = norm(c.nombre); val todo = n + " " + norm(c.detalle ?: "") + " " + norm(c.palabras)
            val ok = partes.all { todo.contains(it) }
            c to if (!ok) -1 else if (n.startsWith(t)) 3 else if (n.split(' ').any { it.startsWith(partes[0]) }) 2 else 1 }
            .filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }.take(40)
    }

    private fun mostrar(q: String) {
        lista.removeAllViews()
        val r = resultados(q)
        if (r.isEmpty()) { lista.addView(Ui.texto(context, "Nada con «$q»", 14f, Estilo.G1).apply { setPadding(dp(18), dp(14), dp(18), dp(14)) }); return }
        for ((i, c) in r.withIndex()) lista.addView(Ui.filaNav(context, c.icono, c.nombre, c.detalle, i > 0) { ocultarTeclado(); c.hacer() })
    }

    fun ocultarTeclado() { (context.getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).hideSoftInputFromWindow(campo.windowToken, 0) }
}
