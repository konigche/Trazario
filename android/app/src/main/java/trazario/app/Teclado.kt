package trazario.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextUtils
import android.view.MotionEvent
import android.view.ViewGroup
import trazario.app.Estilo.dp
import trazario.core.EstadoTeclado

/** Tecla del teclado flotante (.key): 50 de alto, radio 12, fondo #f2f2f2; .soft blanca con borde; .ok tinta. */
@SuppressLint("ViewConstructor")
class Tecla(ctx: Context, val clave: String, var texto: String?, var icono: String?, val tipo: Int, descripcion: String) : Control(ctx, descripcion) {
    companion object { const val NORMAL = 0; const val SUAVE = 1; const val OK = 2 }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Estilo.texto(22f, Estilo.INK, Estilo.sistemaMedio).apply { textAlign = Paint.Align.CENTER }
    private val r = RectF()
    override fun onDraw(c: Canvas) {
        r.set(0f, 0f, width.toFloat(), height.toFloat())
        p.style = Paint.Style.FILL
        p.color = when (tipo) { OK -> Estilo.INK; SUAVE -> if (apretado) Estilo.G3 else Estilo.BLANCO; else -> if (apretado) Estilo.G2 else Estilo.G3 }
        c.drawRoundRect(r, dp(12f), dp(12f), p)
        if (tipo == OK && apretado) { p.color = 0x33FFFFFF; c.drawRoundRect(r, dp(12f), dp(12f), p) }
        if (tipo == SUAVE) { p.style = Paint.Style.STROKE; p.strokeWidth = dp(1f); p.color = Estilo.G2; val q = RectF(r); q.inset(dp(.5f), dp(.5f)); c.drawRoundRect(q, dp(11.5f), dp(11.5f), p) }
        val col = if (!habilitado) Estilo.DESHABILITADO else if (tipo == OK) Estilo.BLANCO else Estilo.INK
        val ic = icono
        if (ic != null) Iconos.dibujar(c, ic, width / 2f, height / 2f, dp(22f), col)
        else texto?.let { txt.color = col; val fm = txt.fontMetrics; c.drawText(it, width / 2f, height / 2f - (fm.ascent + fm.descent) / 2, txt) }
    }
}

/**
 * El teclado flotante inspirado en Shapr3D (.pad de la web, 280 dp, radio 20), con la fila nueva "Ajuste".
 * Las medidas siguen el CSS: padding 8 10 10, asa de 34, pestañas de 36, valor de 56, filas de 32 y teclas de 50.
 */
@SuppressLint("ViewConstructor")
class Teclado(ctx: Context, private val alTecla: (String) -> Unit) : ViewGroup(ctx) {
    companion object { const val ANCHO = 280; const val ALTO = 460 }

    val cancelar = BotonIcono(ctx, "x", "Cancelar", lado = 34)
    val campos = Segmentado(ctx, listOf("len" to "Longitud", "ang" to "Ángulo"))
    val ancla = Segmentado(ctx, listOf("a" to "Inicio", "b" to "Final"), chico = true)
    val ajuste = Segmentado(ctx, listOf("v" to "Vértice", "e" to "Escuadra"), chico = true)
    private val teclas = ArrayList<Tecla>()
    private val curva: Tecla
    /** 2.16: «Siguiente lado» abajo a la derecha; con ella, Aceptar se acorta a una tecla (las dos ≥ 50 dp). */
    private val siguiente: Tecla
    private var conSiguiente = false

    private var estado: EstadoTeclado? = null
    private val pFondo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pTitulo = Estilo.texto(13f, Estilo.G1, Estilo.sistemaSemi)
    private val pEtiqueta = Estilo.texto(13f, Estilo.G1)
    private val pValor = Estilo.texto(32f, Estilo.INK, Estilo.sistemaSemi).apply { letterSpacing = -.5f / 32f; fontFeatureSettings = "tnum" }
    private val pUnidad = Estilo.texto(16f, Estilo.G1)

    /** Arrastrar por el asa (posición nueva en px del padre). */
    var alArrastrar: ((Float, Float) -> Unit)? = null

    init {
        setWillNotDraw(false); clipChildren = false
        isClickable = true
        contentDescription = "Medida"
        addView(cancelar); addView(campos); addView(ancla); addView(ajuste)
        cancelar.alTocar = { alTecla("cancel") }
        val defs = listOf(
            Triple("7", "7", Tecla.NORMAL), Triple("8", "8", Tecla.NORMAL), Triple("9", "9", Tecla.NORMAL), Triple("back", null, Tecla.SUAVE),
            Triple("4", "4", Tecla.NORMAL), Triple("5", "5", Tecla.NORMAL), Triple("6", "6", Tecla.NORMAL), Triple("curve", null, Tecla.SUAVE),
            Triple("1", "1", Tecla.NORMAL), Triple("2", "2", Tecla.NORMAL), Triple("3", "3", Tecla.NORMAL), Triple("ok", null, Tecla.OK),
            Triple(".", ".", Tecla.NORMAL), Triple("0", "0", Tecla.NORMAL), Triple("neg", "±", Tecla.NORMAL), Triple("next", null, Tecla.SUAVE),
        )
        for ((k, t, tipo) in defs) {
            val ic = when (k) { "back" -> "back"; "curve" -> "arc"; "ok" -> "check"; "next" -> "chevronDer"; else -> null }
            val d = when (k) { "back" -> "Borrar"; "curve" -> "Convertir en curva"; "ok" -> "Aceptar"; "neg" -> "Cambiar signo"; "." -> "Punto"; "next" -> "Aceptar y medir el lado siguiente"; else -> k }
            val v = Tecla(ctx, k, t, ic, tipo, d); v.alTocar = { alTecla(k) }; teclas.add(v); addView(v)
        }
        curva = teclas.first { it.clave == "curve" }
        siguiente = teclas.first { it.clave == "next" }
        siguiente.visibility = GONE
    }

    fun mostrar(e: EstadoTeclado) {
        estado = e
        campos.fijarOpciones(e.campos); campos.elegido = e.campo
        ancla.elegido = e.ancla; ancla.habilitado = e.anclaForzada == null && !e.bloqueado
        ancla.contentDescription = "Queda fijo: " + if (e.ancla == "b") "Final" else "Inicio"
        ajuste.elegido = e.ajuste
        // al medir puertas, ventanas o alturas: sin fila de ajuste ni curva; la de ancla dice desde dónde se mide
        ancla.visibility = if (e.filaAncla != null) VISIBLE else INVISIBLE
        ajuste.visibility = if (e.filaAjuste) VISIBLE else INVISIBLE
        curva.habilitado = e.curva
        curva.icono = if (e.esArco) "line" else "arc"; curva.contentDescription = if (e.esArco) "Convertir en recta" else "Convertir en curva"; curva.invalidate()
        for (t in teclas) { val num = t.clave.length == 1 || t.clave == "neg" || t.clave == "back"; t.habilitado = !(e.bloqueado && num) && !(t.clave == "neg" && !e.curva) }
        curva.habilitado = e.curva
        if (conSiguiente != e.siguiente) { conSiguiente = e.siguiente; siguiente.visibility = if (e.siguiente) VISIBLE else GONE; requestLayout() }
        contentDescription = "${e.titulo}. ${e.texto} ${if (e.unidad == "°") "grados" else "metros"}"
        invalidate()
    }

    override fun onMeasure(w: Int, h: Int) {
        setMeasuredDimension(dp(ANCHO), dp(ALTO))
        cancelar.measure(0, 0)
        val inner = dp(ANCHO) - dp(2) - dp(20)
        campos.measure(MeasureSpec.makeMeasureSpec(inner, MeasureSpec.EXACTLY), 0)
        val seg = inner - anchoEtiquetas() - dp(10)
        ancla.measure(MeasureSpec.makeMeasureSpec(seg, MeasureSpec.EXACTLY), 0)
        ajuste.measure(MeasureSpec.makeMeasureSpec(seg, MeasureSpec.EXACTLY), 0)
        val cw = (inner - dp(18)) / 4
        for (t in teclas) t.measure(MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(if (t.tipo == Tecla.OK && !conSiguiente) dp(106) else dp(50), MeasureSpec.EXACTLY))
    }

    private fun anchoEtiquetas() = Math.ceil(maxOf(pEtiqueta.measureText("Queda fijo"), pEtiqueta.measureText("Medir desde"), pEtiqueta.measureText("Ajuste")).toDouble()).toInt()

    // posiciones (dp) según el CSS
    private val x0 get() = dp(11)
    private val inner get() = dp(ANCHO) - dp(22)
    private val yAsa get() = dp(9)
    private val yCampos get() = dp(47)
    private val yValor get() = dp(91)
    private val yAncla get() = dp(153)
    private val yAjuste get() = dp(191)
    private val yTeclas get() = dp(231)

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val cx = x0 + inner - cancelar.measuredWidth
        cancelar.layout(cx, yAsa, cx + cancelar.measuredWidth, yAsa + cancelar.measuredHeight)
        campos.layout(x0, yCampos, x0 + campos.measuredWidth, yCampos + campos.measuredHeight)
        val sx = x0 + anchoEtiquetas() + dp(10)
        ancla.layout(sx, yAncla, sx + ancla.measuredWidth, yAncla + ancla.measuredHeight)
        ajuste.layout(sx, yAjuste, sx + ajuste.measuredWidth, yAjuste + ajuste.measuredHeight)
        val cw = (inner - dp(18)) / 4
        for ((i, k) in teclas.withIndex()) {
            val fila = i / 4; val col = i % 4
            val x = x0 + col * (cw + dp(6)); val y = yTeclas + fila * dp(56)
            k.layout(x, y, x + k.measuredWidth, y + k.measuredHeight)
        }
    }

    override fun onDraw(c: Canvas) {
        val r = RectF(0f, 0f, width.toFloat(), height.toFloat())
        Estilo.sombra(c, r, dp(20f), dp(12f), dp(44f), .18f)
        pFondo.style = Paint.Style.FILL; pFondo.color = Estilo.BLANCO; c.drawRoundRect(r, dp(20f), dp(20f), pFondo)
        pFondo.style = Paint.Style.STROKE; pFondo.strokeWidth = dp(1f); pFondo.color = Estilo.G2
        val ri = RectF(r); ri.inset(dp(.5f), dp(.5f)); c.drawRoundRect(ri, dp(19.5f), dp(19.5f), pFondo)
        val e = estado ?: return
        // asa: icono de agarre, título
        val cyAsa = yAsa + dp(17f)
        Iconos.dibujar(c, "grip", x0 + dp(11f), cyAsa, dp(22f), 0xFFAAAAAA.toInt())
        val tx = x0 + dp(22f) + dp(6f); val tw = cancelar.left - dp(6f) - tx
        val titulo = TextUtils.ellipsize(e.titulo, android.text.TextPaint(pTitulo), tw, TextUtils.TruncateAt.END).toString()
        val fm = pTitulo.fontMetrics; c.drawText(titulo, tx, cyAsa - (fm.ascent + fm.descent) / 2, pTitulo)
        // valor
        val rv = RectF(x0.toFloat(), yValor.toFloat(), (x0 + inner).toFloat(), (yValor + dp(56)).toFloat())
        pFondo.style = Paint.Style.STROKE; pFondo.strokeWidth = dp(1.5f); pFondo.color = Estilo.INK
        val rvi = RectF(rv); rvi.inset(dp(.75f), dp(.75f)); c.drawRoundRect(rvi, dp(11.25f), dp(11.25f), pFondo)
        val uw = pUnidad.measureText(e.unidad)
        val ux = rv.right - dp(12f) - uw
        val nw = pValor.measureText(e.texto)
        val nx = ux - dp(6f) - nw - (if (e.fresco) dp(6f) else 0f)
        val fmv = pValor.fontMetrics; val base = rv.centerY() - (fmv.ascent + fmv.descent) / 2
        if (e.fresco) {
            pFondo.style = Paint.Style.FILL; pFondo.color = Estilo.INK
            c.drawRoundRect(RectF(nx - dp(6f), rv.centerY() - dp(22f), nx + nw + dp(6f), rv.centerY() + dp(22f)), dp(6f), dp(6f), pFondo)
            pValor.color = Estilo.BLANCO
        } else pValor.color = Estilo.INK
        c.drawText(e.texto, nx, base, pValor)
        c.drawText(e.unidad, ux, base, pUnidad)
        // etiquetas de las filas
        val fe = pEtiqueta.fontMetrics
        e.filaAncla?.let { c.drawText(it, x0.toFloat(), yAncla + dp(16f) - (fe.ascent + fe.descent) / 2, pEtiqueta) }
        if (e.filaAjuste) c.drawText("Ajuste", x0.toFloat(), yAjuste + dp(16f) - (fe.ascent + fe.descent) / 2, pEtiqueta)
    }

    // arrastre por el asa
    private var arrastre: FloatArray? = null
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> if (ev.y < yAsa + dp(34)) arrastre = floatArrayOf(ev.rawX - x, ev.rawY - y)
            MotionEvent.ACTION_MOVE -> arrastre?.let { alArrastrar?.invoke(ev.rawX - it[0], ev.rawY - it[1]) }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> arrastre = null
        }
        return true // el teclado nunca deja pasar toques al plano
    }
}
