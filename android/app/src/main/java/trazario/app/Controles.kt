package trazario.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import trazario.app.Estilo.dp

/** Control tocable: respuesta inmediata al apoyar (sin animaciones) y clic al soltar dentro. */
@SuppressLint("ViewConstructor")
open class Control(ctx: Context, descripcion: String? = null) : View(ctx) {
    var alTocar: (() -> Unit)? = null
    /** Mantener presionado (menú de opciones). */
    var alMantener: (() -> Unit)? = null
    private var mantenido = false
    private val mantener = Runnable { val m = alMantener; if (m != null && apretado) { mantenido = true; apretado = false; invalidate(); performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); m() } }
    var activo = false; set(v) { if (field != v) { field = v; invalidate() } }
    var habilitado = true; set(v) { if (field != v) { field = v; isEnabled = v; invalidate() } }
    protected var apretado = false

    init { contentDescription = descripcion; isClickable = true; isFocusable = true }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!habilitado) return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { apretado = true; mantenido = false; invalidate(); Animar.presionar(this, true); if (alMantener != null) postDelayed(mantener, ViewConfiguration.getLongPressTimeout().toLong()) }
            MotionEvent.ACTION_MOVE -> { if (mantenido) return true; val dentro = e.x >= -dp(8f) && e.y >= -dp(8f) && e.x <= width + dp(8f) && e.y <= height + dp(8f); if (dentro != apretado) { apretado = dentro; invalidate(); Animar.presionar(this, dentro); if (!dentro) removeCallbacks(mantener) } }
            MotionEvent.ACTION_UP -> { removeCallbacks(mantener); Animar.presionar(this, false); if (mantenido) { mantenido = false; return true }; val ok = apretado; apretado = false; invalidate(); if (ok) { if (!Estilo.tintaElectronica) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); performClick() } }
            MotionEvent.ACTION_CANCEL -> { removeCallbacks(mantener); Animar.presionar(this, false); apretado = false; mantenido = false; invalidate() }
        }
        return true
    }

    override fun performClick(): Boolean { super.performClick(); alTocar?.invoke(); return true }
    override fun performLongClick(): Boolean { val m = alMantener ?: return super.performLongClick(); m(); return true }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info); info.isCheckable = false; info.isSelected = activo
    }
}

/** .ib de la web: 44×44, radio 10; .on = fondo tinta e icono blanco; deshabilitado #bcbcbc. */
class BotonIcono(ctx: Context, var icono: String, descripcion: String, val lado: Int = 44) : Control(ctx, descripcion) {
    private val fondo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(dp(lado), dp(lado))
    override fun onDraw(c: Canvas) {
        r.set(0f, 0f, width.toFloat(), height.toFloat())
        if (activo) { fondo.color = Estilo.INK; c.drawRoundRect(r, dp(10f), dp(10f), fondo) }
        else if (apretado) { fondo.color = Estilo.G3; c.drawRoundRect(r, dp(10f), dp(10f), fondo) }
        val col = if (!habilitado) Estilo.DESHABILITADO else if (activo) Estilo.BLANCO else Estilo.INK
        Iconos.dibujar(c, icono, width / 2f, height / 2f, dp(22f), col)
    }
}

/** .th de la web: muestra del muro con achurado (o línea) y la medida debajo. */
class BotonGrosor(ctx: Context, val th: Double, val etiqueta: String, private val altoMuestra: Float) :
    Control(ctx, if (th == 0.0) "Línea" else "Muro $etiqueta cm") {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Estilo.texto(10.5f, Estilo.INK, Estilo.sistemaSemi).apply { textAlign = Paint.Align.CENTER }
    private val r = RectF()
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(dp(44), dp(44))
    override fun onDraw(c: Canvas) {
        r.set(0f, 0f, width.toFloat(), height.toFloat())
        if (activo) { p.color = Estilo.INK; p.style = Paint.Style.FILL; c.drawRoundRect(r, dp(10f), dp(10f), p) }
        else if (apretado) { p.color = Estilo.G3; p.style = Paint.Style.FILL; c.drawRoundRect(r, dp(10f), dp(10f), p) }
        val col = if (activo) Estilo.BLANCO else Estilo.INK
        // grid-template-rows: 1fr auto con padding 7 arriba y 5 abajo: la muestra centrada arriba, el texto abajo
        val baseTxt = height - dp(5f) - txt.descent()
        val arribaTxt = baseTxt + txt.ascent()
        val cy = (dp(7f) + arribaTxt) / 2
        val w = dp(26f); val hh = dp(altoMuestra); val x0 = width / 2f - w / 2
        val m = RectF(x0, cy - hh / 2, x0 + w, cy + hh / 2)
        p.color = col
        if (th == 0.0) { p.style = Paint.Style.FILL; c.drawRect(m, p) }
        else {
            c.save(); c.clipRect(m)
            p.style = Paint.Style.STROKE; p.strokeWidth = dp(1f)
            // repeating-linear-gradient(135deg, currentColor 0 1px, transparent 1px 3.2px)
            val paso = dp(3.2f) * 1.4142f; var t = m.left - m.height()
            while (t < m.right + m.height()) { c.drawLine(t, m.bottom, t + m.height(), m.top, p); t += paso }
            c.restore()
            p.style = Paint.Style.STROKE; p.strokeWidth = dp(1f); val q = RectF(m); q.inset(dp(.5f), dp(.5f)); c.drawRect(q, p)
        }
        txt.color = col; c.drawText(etiqueta, width / 2f, baseTxt, txt)
    }
}

/** Botón de línea de referencia del muro: esquina con la línea en la cara interior, el eje o la exterior. */
class BotonRef(ctx: Context, val ref: String, val etiqueta: String, descripcion: String) : Control(ctx, descripcion) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Estilo.texto(10.5f, Estilo.INK, Estilo.sistemaSemi).apply { textAlign = Paint.Align.CENTER }
    private val r = RectF()
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(dp(44), dp(44))
    override fun onDraw(c: Canvas) {
        r.set(0f, 0f, width.toFloat(), height.toFloat())
        if (activo) { p.color = Estilo.INK; c.drawRoundRect(r, dp(10f), dp(10f), p) }
        else if (apretado) { p.color = Estilo.G3; c.drawRoundRect(r, dp(10f), dp(10f), p) }
        val col = if (!habilitado) Estilo.DESHABILITADO else if (activo) Estilo.BLANCO else Estilo.INK
        val baseTxt = height - dp(5f) - txt.descent()
        Iconos.referencia(c, ref, width / 2f, dp(4f) + dp(9f), dp(18f), col)
        txt.color = col; c.drawText(etiqueta, width / 2f, baseTxt, txt)
    }
}

/** .div: separador de 1×26 con margen de 4 a cada lado. */
class Divisor(ctx: Context) : View(ctx) {
    private val p = Paint().apply { color = Estilo.G2 }
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(dp(9), dp(26))
    override fun onDraw(c: Canvas) { c.drawRect(dp(4f), 0f, dp(5f), height.toFloat(), p) }
}

/** Texto de la pastilla de selección (600 14px). */
class Etiqueta(ctx: Context) : View(ctx) {
    var texto = ""; set(v) { if (field != v) { field = v; contentDescription = v; requestLayout(); invalidate() } }
    /** Ancho máximo en px (0 = sin límite): lo que no cabe termina en «…» (2.4, para que la barra no crezca). */
    var maxAncho = 0; set(v) { if (field != v) { field = v; requestLayout(); invalidate() } }
    /** Límite que pone el padre al medir (sin pedir otra maquetación); gana sobre [maxAncho]. */
    var limite = 0
    private val p = Estilo.texto(14f, Estilo.INK, Estilo.sistemaSemi)
    fun anchoNatural() = p.measureText(texto).toInt() + 1
    private fun visible(): String { val m = if (limite > 0) limite else maxAncho
        return if (m <= 0) texto else android.text.TextUtils.ellipsize(texto, android.text.TextPaint(p), m.toFloat(), android.text.TextUtils.TruncateAt.END).toString() }
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(p.measureText(visible()).toInt() + 1, dp(44))
    override fun onDraw(c: Canvas) { val fm = p.fontMetrics; c.drawText(visible(), 0f, height / 2f - (fm.ascent + fm.descent) / 2, p) }
}

/**
 * .pill: fila de controles en una pastilla flotante (padding 4, gap 2, radio 14, borde #d6d6d6).
 * `relleno` es el padding izquierdo (14 en la pastilla de selección) y `hueco` el gap.
 */
class Pastilla(ctx: Context, private val relleno: Int = 4, private val hueco: Int = 2) : ViewGroup(ctx) {
    private val r = RectF()
    init { setWillNotDraw(false); clipChildren = false; clipToPadding = false }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        var w = dp(relleno) + dp(4) + dp(2); var h = 0; var n = 0
        for (i in 0 until childCount) { val v = getChildAt(i); if (v.visibility == GONE) continue
            v.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED); w += v.measuredWidth + (if (n > 0) dp(hueco) else 0); h = maxOf(h, v.measuredHeight); n++ }
        setMeasuredDimension(w, h + dp(8) + dp(2))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, rr: Int, b: Int) {
        var x = dp(1) + dp(relleno); var n = 0
        for (i in 0 until childCount) { val v = getChildAt(i); if (v.visibility == GONE) continue
            if (n > 0) x += dp(hueco)
            val y = (height - v.measuredHeight) / 2
            v.layout(x, y, x + v.measuredWidth, y + v.measuredHeight); x += v.measuredWidth; n++ }
    }

    override fun onDraw(c: Canvas) { r.set(0f, 0f, width.toFloat(), height.toFloat()); Estilo.pastilla(c, r, dp(14f)) }
}

/** .seg de la web: control segmentado gris con la opción elegida en blanco. `chico` = .seg.sm. */
class Segmentado(ctx: Context, var opciones: List<Pair<String, String>>, val chico: Boolean = false) : View(ctx) {
    /** Ancho fijo en dp (dentro de una pastilla, que mide sin límite); null = el ancho que le den. */
    var anchoFijo: Int? = null; set(v) { if (field != v) { field = v; requestLayout() } }
    var elegido: String? = null; set(v) { if (field != v) { field = v; invalidate() } }
    var habilitado = true; set(v) { if (field != v) { field = v; invalidate() } }
    var alElegir: ((String) -> Unit)? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Estilo.texto(if (chico) 12.5f else 13f, Estilo.G1, Estilo.sistemaSemi).apply { textAlign = Paint.Align.CENTER }
    private val r = RectF()
    init { isClickable = true }

    fun fijarOpciones(o: List<Pair<String, String>>) { if (o != opciones) { opciones = o; invalidate() } }

    /**
     * 2.18: dónde empieza cada opción. Iguales si caben; si no (p. ej. Ancho · Posición · Antepecho · Cerramiento ·
     * Hojas), cada una del ancho de su texto, para que ninguna se encime con la de al lado.
     */
    private fun bordes(): FloatArray {
        val n = opciones.size; val xs = FloatArray(n + 1); val util = width - dp(4f) - dp(2f) * (n - 1)
        txt.textSize = dp(if (chico) 12.5f else 13f)
        val tws = FloatArray(n) { txt.measureText(opciones[it].second) + dp(10f) }
        val igual = tws.all { it <= util / n }
        val suma = tws.sum()
        var x = dp(2f)
        for (i in 0 until n) { xs[i] = x; x += (if (igual) util / n else util * tws[i] / suma) + dp(2f) }
        xs[n] = x; return xs
    }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(anchoFijo?.let { dp(it) } ?: MeasureSpec.getSize(w), dp(if (chico) 32 else 36))

    override fun onDraw(c: Canvas) {
        r.set(0f, 0f, width.toFloat(), height.toFloat()); p.color = Estilo.G3; p.style = Paint.Style.FILL
        c.drawRoundRect(r, dp(10f), dp(10f), p)
        val n = opciones.size; if (n == 0) return
        val xs = bordes()
        for ((i, o) in opciones.withIndex()) {
            val x = xs[i]; val bw = xs[i + 1] - x - dp(2f); val b = RectF(x, dp(2f), x + bw, height - dp(2f))
            val on = o.first == elegido
            if (on) {
                if (!Estilo.tintaElectronica) { p.color = 0x26000000; c.drawRoundRect(RectF(b.left, b.top + dp(1f), b.right, b.bottom + dp(1.5f)), dp(8f), dp(8f), p) }
                p.color = Estilo.BLANCO; c.drawRoundRect(b, dp(8f), dp(8f), p)
                if (Estilo.tintaElectronica) { p.style = Paint.Style.STROKE; p.strokeWidth = dp(1f); p.color = Estilo.G2; c.drawRoundRect(b, dp(8f), dp(8f), p); p.style = Paint.Style.FILL }
            }
            txt.color = if (!habilitado) Estilo.DESHABILITADO else if (on) Estilo.INK else Estilo.G1
            // 2.5: si el texto no cabe (celular), se achica un poco en vez de salirse
            val base = dp(if (chico) 12.5f else 13f); txt.textSize = base
            val tw = txt.measureText(o.second); if (tw > bw - dp(8f)) txt.textSize = Math.max(base * .78f, base * (bw - dp(8f)) / tw)
            val fm = txt.fontMetrics; c.drawText(o.second, b.centerX(), b.centerY() - (fm.ascent + fm.descent) / 2, txt)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP && habilitado && opciones.isNotEmpty()) {
            val xs = bordes(); var i = 0; while (i < opciones.size - 1 && e.x >= xs[i + 1]) i++
            val k = opciones[i].first
            if (k != elegido) { elegido = k; alElegir?.invoke(k) }
        }
        return true
    }
}

/** Interruptor .sw: 51×31, fondo #d6d6d6 o tinta, perilla blanca de 27. */
class Interruptor(ctx: Context, descripcion: String) : Control(ctx, descripcion) {
    var encendido = false; set(v) { if (field != v) { field = v; invalidate() } }
    var alCambiar: ((Boolean) -> Unit)? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    init { alTocar = { encendido = !encendido; alCambiar?.invoke(encendido) } }
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(dp(51), dp(31))
    override fun onDraw(c: Canvas) {
        p.color = if (encendido) Estilo.INK else Estilo.G2
        c.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), dp(16f), dp(16f), p)
        val cx = if (encendido) dp(22f + 13.5f) else dp(2f + 13.5f)
        if (!Estilo.tintaElectronica) { p.color = 0x40000000; c.drawCircle(cx, dp(15.5f) + dp(1f), dp(13.5f) + dp(.5f), p) }
        p.color = Estilo.BLANCO; c.drawCircle(cx, dp(15.5f), dp(13.5f), p)
        if (Estilo.tintaElectronica && !encendido) { p.style = Paint.Style.STROKE; p.strokeWidth = dp(1f); p.color = Estilo.G1; c.drawCircle(cx, dp(15.5f), dp(13.5f), p); p.style = Paint.Style.FILL }
    }
    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info); info.isCheckable = true; info.isChecked = encendido
    }
}

/** input[type=range] 0–100 en pasos de 5, con el color de la tinta. */
class Deslizador(ctx: Context) : View(ctx) {
    var valor = 50; set(v) { val q = (Math.round(v / 5f) * 5).coerceIn(0, 100); if (field != q) { field = q; invalidate() } }
    var alCambiar: ((Int) -> Unit)? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    init { isClickable = true; contentDescription = "Intensidad de corrección" }
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), dp(28))
    override fun onDraw(c: Canvas) {
        val r = dp(10f); val x0 = r; val x1 = width - r; val cy = height / 2f
        val x = x0 + (x1 - x0) * valor / 100f
        p.color = Estilo.G2; c.drawRoundRect(RectF(x0, cy - dp(2f), x1, cy + dp(2f)), dp(2f), dp(2f), p)
        p.color = Estilo.INK; c.drawRoundRect(RectF(x0, cy - dp(2f), x, cy + dp(2f)), dp(2f), dp(2f), p)
        c.drawCircle(x, cy, r, p)
    }
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> parent?.requestDisallowInterceptTouchEvent(true)
        }
        if (e.actionMasked == MotionEvent.ACTION_DOWN || e.actionMasked == MotionEvent.ACTION_MOVE || e.actionMasked == MotionEvent.ACTION_UP) {
            val r = dp(10f); val v = ((e.x - r) / (width - 2 * r) * 100).coerceIn(0f, 100f)
            val antes = valor; valor = Math.round(v / 5f) * 5
            if (valor != antes) alCambiar?.invoke(valor)
        }
        return true
    }
}

/** Ruta de rectángulo redondeado (para recortes). */
fun rutaRedonda(r: RectF, radio: Float) = Path().apply { addRoundRect(r, radio, radio, Path.Direction.CW) }
