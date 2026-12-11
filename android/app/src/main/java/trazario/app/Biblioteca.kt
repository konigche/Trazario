package trazario.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import trazario.app.Estilo.dp
import trazario.core.Js
import trazario.core.Muebles
import trazario.core.Simbolos

/**
 * 2.5: la biblioteca. Un solo lugar para todo lo que se pone en la hoja, con pestañas:
 * - Planta: Muebles (por espacio) · Vegetación · Símbolos (eléctrico e hidráulico) · Anotar (nota, eje, nivel, corte y estructura).
 * - Alzado y corte: Fachada (puertas, ventanas, barandal) · Entorno (personas y vegetación) · Anotar (terreno, nivel, nota, eje).
 * Ya no hace falta elegir un local para amueblar: si hay uno elegido, la pestaña de muebles abre en su espacio.
 */
@SuppressLint("ViewConstructor")
class PanelBiblioteca(ctx: Context, private val clase: String, espacioLocal: String?, private val alElegir: (String) -> Unit, alCerrar: () -> Unit) : Tarjeta(ctx) {
    companion object {
        /** Lo último que se vio (se conserva mientras la app está abierta). */
        var pestanaPlanta = "muebles"; var pestanaAlzado = "fachada"; var espacio = "Recámara"
    }

    private val esPlanta = clase == "planta"
    private val cuerpo = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    private val pestanas = Segmentado(ctx,
        if (esPlanta) listOf("vanos" to "Vanos", "muebles" to "Muebles", "escaleras" to "Escaleras", "vegetacion" to "Vegetación", "simbolos" to "Símbolos", "anotar" to "Anotar")
        else listOf("fachada" to "Fachada", "entorno" to "Entorno", "anotar" to "Anotar"))

    init {
        setPadding(0, dp(4), 0, dp(10))
        if (esPlanta && espacioLocal != null) { pestanaPlanta = "muebles"; espacio = espacioLocal }
        addView(Ui.encabezado(ctx, "Biblioteca", if (esPlanta) "Toca una pieza y luego toca el plano" else "Toca una pieza y luego toca el dibujo", null, alCerrar))
        pestanas.elegido = if (esPlanta) pestanaPlanta else pestanaAlzado
        pestanas.alElegir = { if (esPlanta) pestanaPlanta = it else pestanaAlzado = it; armar() }
        addView(pestanas, LayoutParams(-1, -2).apply { setMargins(dp(14), dp(4), dp(14), dp(4)) })
        val scroll = ScrollView(ctx).apply { isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER }
        scroll.addView(cuerpo); addView(scroll, LayoutParams(-1, -2))
        armar()
    }

    private fun armar() {
        cuerpo.removeAllViews()
        when (if (esPlanta) pestanaPlanta else pestanaAlzado) {
            "muebles" -> {
                val e = Muebles.ESPACIOS.firstOrNull { it.nombre == espacio } ?: Muebles.ESPACIOS[0]
                cuerpo.addView(Chips(context, Muebles.ESPACIOS.map { it.nombre }, e.nombre) { espacio = it; armar() }, LayoutParams(-1, -2).apply { setMargins(dp(12), dp(8), dp(12), dp(2)) })
                rejilla(e.muebles.map { celdaMueble(it) })
                pie("Se pega al muro más cercano, de frente al cuarto. Luego ajusta ancho y fondo.")
            }
            // 2.15 (Rafael: «agrega inserción de vanos en el muro, o huecos»): se elige y se toca el muro donde va
            "vanos" -> {
                titulo("Puertas")
                rejilla(trazario.core.Vano.TIPOS.filter { trazario.core.Vano.esPuerta(it.first) }.map { (t, n, a) -> celdaIcono("puerta", n, "vano:$t", "${Js.toFixed(a, 2)} m") })
                titulo("Ventanas y huecos")
                rejilla(trazario.core.Vano.TIPOS.filter { !trazario.core.Vano.esPuerta(it.first) }.map { (t, n, a) -> celdaIcono(if (t == "vano") "hueco" else "ventana", n, "vano:$t", "${Js.toFixed(a, 2)} m") })
                pie("Elige y toca el muro donde va: queda centrada donde tocas y se abre el teclado con su ancho. Toca cada cota de la cadena para escribir su medida.")
            }
            // 2.19 (Rafael: «un sistema fácil de escaleras… muy fácil, pero potente y versátil»)
            "escaleras" -> {
                titulo("Escaleras")
                rejilla(Muebles.ESCALERAS.muebles.filter { !it.clave.endsWith("_izq") }.map { celdaMueble(it) })
                pie("Toca donde arranca (donde dice SUBE). Luego: Medidas (ancho, largo, peraltes, altura y tramo), Girar, Voltear y Debajo para marcar bodega, medio baño, cava o clóset bajo la escalera.")
            }
            "vegetacion" -> {
                for (e in Muebles.VEGETACION) { titulo(e.nombre); rejilla(e.muebles.map { celdaMueble(it) }) }
                pie("Queda donde tocas. Con Medidas ajustas la copa o el largo.")
            }
            "simbolos" -> {
                for ((g, l) in Simbolos.TODOS.filter { it.enCatalogo && it.grupo != "Estructura" }.groupBy { it.grupo }) { titulo(g); rejilla(l.map { celdaSimbolo(it) }) }
            }
            "fachada" -> {
                for (e in Muebles.ALZADO.take(Muebles.ALZADO_FACHADA)) { titulo(e.nombre); rejilla(e.muebles.map { celdaMueble(it) }) }
                pie("Las puertas, barandales y escalones se apoyan en el piso más cercano. Las ventanas, toldos y lámparas quedan donde tocas.")
            }
            "entorno" -> {
                for (e in Muebles.ALZADO.drop(Muebles.ALZADO_FACHADA)) { titulo(e.nombre); rejilla(e.muebles.map { celdaMueble(it) }) }
                pie("Dan la escala del dibujo y se apoyan en el piso o en el terreno.")
            }
            "anotar" -> if (esPlanta) {
                // 2.16: dibujar escribiendo: se toca dónde va y se escriben las medidas
                titulo("Por medidas")
                rejilla(listOf(celdaIcono("local", "Cuarto", "medida:cuarto", "lado por lado"), celdaIcono("line", "Muro recto", "medida:muro", "largo y ángulo")))
                titulo("Anotaciones")
                rejilla(listOf(celdaIcono("nota", "Nota o foto", "nota"), celdaIcono("eje", "Eje", "eje"), celdaIcono("nivel", "Nivel de piso", "nivel"),
                    celdaIcono("corte", "Línea de corte", "corte")))
                titulo("Estructura")
                rejilla(Simbolos.TODOS.filter { it.grupo == "Estructura" }.map { celdaSimbolo(it) })
                pie("El eje y la línea de corte se trazan con el lápiz, de un extremo al otro.")
            } else {
                rejilla(listOf(celdaIcono("terreno", "Terreno ±0.00", "terreno"), celdaIcono("nivelz", "Nivel", "nivelz"),
                    celdaIcono("nota", "Nota o foto", "nota"), celdaIcono("eje", "Eje", "eje")))
                pie("Traza primero la línea de terreno: es el ±0.00. Cada nivel se ajusta a la línea cercana y marca su altura exacta.")
            }
        }
    }

    private fun titulo(t: String) = cuerpo.addView(Ui.titulo(context, t))
    private fun pie(t: String) = cuerpo.addView(Ui.texto(context, t, 12.5f, Estilo.G1).apply {
        setLineSpacing(0f, 1.25f); layoutParams = LayoutParams(-1, -2).apply { setMargins(dp(18), dp(6), dp(18), dp(4)) } })
    private fun rejilla(celdas: List<CeldaCatalogo>) = cuerpo.addView(RejillaCatalogo(context, celdas), LayoutParams(-1, -2).apply { setMargins(0, dp(6), 0, 0) })

    private fun celdaMueble(m: Muebles.Mueble) = CeldaCatalogo(context, m.nombre, "${Js.toFixed(m.ancho, 2)} × ${Js.toFixed(m.fondo, 2)}") { c, cx, cy, lado, p ->
        dibujarTrazos(c, m.dibujo(m.ancho, m.fondo), Math.max(m.ancho, m.fondo) / 2 * 1.06, cx, cy, lado, Estilo.INK, p)
    }.apply { alTocar = { alElegir("mueble:${m.clave}") } }
    private fun celdaSimbolo(sb: Simbolos.Simbolo) = CeldaCatalogo(context, sb.nombre, null) { c, cx, cy, lado, p ->
        dibujarSimbolo(c, sb, cx, cy, lado * .8f, Estilo.INK, p)
    }.apply { alTocar = { alElegir("simbolo:${sb.clave}") } }
    private fun celdaIcono(icono: String, nombre: String, que: String, sub: String? = null) = CeldaCatalogo(context, nombre, sub) { c, cx, cy, lado, _ ->
        Iconos.dibujar(c, icono, cx, cy, lado * .62f, Estilo.INK, 1.5f)
    }.apply { alTocar = { alElegir(que) } }
}

/** Una pieza de la biblioteca: su dibujo a escala, el nombre y (si tiene) sus medidas. Borde fino; al apoyar, borde tinta. */
@SuppressLint("ViewConstructor")
class CeldaCatalogo(ctx: Context, private val nombre: String, private val detalle: String?,
                    private val dibujo: (Canvas, Float, Float, Float, Paint) -> Unit) : Control(ctx, nombre) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val q = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = TextPaint(Estilo.texto(12f, Estilo.INK, Estilo.sistemaMedio)).apply { textAlign = Paint.Align.CENTER }
    private val med = TextPaint(Estilo.texto(10.5f, Estilo.G1)).apply { textAlign = Paint.Align.CENTER; fontFeatureSettings = "tnum" }
    private val r = RectF()
    override fun onDraw(c: Canvas) {
        r.set(dp(3f), dp(3f), width - dp(3f), height - dp(3f))
        q.style = Paint.Style.FILL; q.color = if (apretado) Estilo.G3 else Estilo.BLANCO; c.drawRoundRect(r, dp(12f), dp(12f), q)
        q.style = Paint.Style.STROKE; q.strokeWidth = dp(if (apretado) 2f else 1f); q.color = if (apretado) Estilo.INK else Estilo.G2
        c.drawRoundRect(r, dp(12f), dp(12f), q)
        val abajo = height - dp(if (detalle != null) 34f else 22f)
        val lado = Math.min(width - dp(26f), abajo - dp(12f))
        c.save(); c.clipRect(r)
        dibujo(c, width / 2f, dp(8f) + (abajo - dp(8f)) / 2, lado, p)
        c.restore()
        val n = TextUtils.ellipsize(nombre, txt, width - dp(12f), TextUtils.TruncateAt.END).toString()
        c.drawText(n, width / 2f, height - dp(if (detalle != null) 22f else 12f), txt)
        if (detalle != null) c.drawText(detalle, width / 2f, height - dp(9f), med)
    }
}

/** Cuadrícula de piezas: tantas columnas como quepan (celdas de al menos 100 dp, entre 3 y 5), sin desplazamiento lateral. */
class RejillaCatalogo(ctx: Context, celdas: List<CeldaCatalogo>) : ViewGroup(ctx) {
    init { celdas.forEach { addView(it) } }
    private fun cols(W: Int) = ((W - dp(20)) / dp(100)).coerceIn(3, 5)
    private val alto get() = dp(104)
    override fun onMeasure(w: Int, h: Int) {
        val W = MeasureSpec.getSize(w); val n = cols(W); val cw = (W - dp(20)) / n
        for (i in 0 until childCount) getChildAt(i).measure(MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(alto, MeasureSpec.EXACTLY))
        setMeasuredDimension(W, ((childCount + n - 1) / n) * alto)
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val n = cols(width); val cw = (width - dp(20)) / n
        for (i in 0 until childCount) { val x = dp(10) + (i % n) * cw; val y = (i / n) * alto; getChildAt(i).layout(x, y, x + cw, y + alto) }
    }
}

/** Fila de opciones como pastillas que se acomodan en renglones (sin desplazar de lado, que en tinta electrónica estorba). */
@SuppressLint("ViewConstructor")
class Chips(ctx: Context, opciones: List<String>, private val elegida: String, alElegir: (String) -> Unit) : ViewGroup(ctx) {
    init { for (o in opciones) addView(Chip(ctx, o, o == elegida).apply { alTocar = { alElegir(o) } }) }
    override fun onMeasure(w: Int, h: Int) {
        val W = MeasureSpec.getSize(w); var x = 0; var y = 0
        for (i in 0 until childCount) { val v = getChildAt(i); v.measure(0, 0)
            if (x > 0 && x + v.measuredWidth > W) { x = 0; y += v.measuredHeight + dp(6) }
            x += v.measuredWidth + dp(6) }
        setMeasuredDimension(W, y + (if (childCount > 0) getChildAt(0).measuredHeight else 0))
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        var x = 0; var y = 0
        for (i in 0 until childCount) { val v = getChildAt(i)
            if (x > 0 && x + v.measuredWidth > width) { x = 0; y += v.measuredHeight + dp(6) }
            v.layout(x, y, x + v.measuredWidth, y + v.measuredHeight); x += v.measuredWidth + dp(6) }
    }

    private class Chip(ctx: Context, val t: String, val on: Boolean) : Control(ctx, t) {
        private val txt = Estilo.texto(13.5f, Estilo.INK, Estilo.sistemaMedio).apply { textAlign = Paint.Align.CENTER }
        private val q = Paint(Paint.ANTI_ALIAS_FLAG)
        init { activo = on }
        override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(txt.measureText(t).toInt() + dp(30), dp(44))
        override fun onDraw(c: Canvas) {
            val r = RectF(dp(.5f), dp(4f), width - dp(.5f), height - dp(4f))
            q.style = Paint.Style.FILL; q.color = if (activo) Estilo.INK else if (apretado) Estilo.G3 else Estilo.BLANCO
            c.drawRoundRect(r, r.height() / 2, r.height() / 2, q)
            if (!activo) { q.style = Paint.Style.STROKE; q.strokeWidth = dp(1f); q.color = Estilo.G2; c.drawRoundRect(r, r.height() / 2, r.height() / 2, q) }
            txt.color = if (activo) Estilo.BLANCO else Estilo.INK
            val fm = txt.fontMetrics; c.drawText(t, width / 2f, height / 2f - (fm.ascent + fm.descent) / 2, txt)
        }
    }
}

/** Botón de la barra de selección: icono y su nombre debajo (así se entiende qué hace sin adivinar). */
@SuppressLint("ViewConstructor")
class BotonAccion(ctx: Context, var icono: String, etiqueta: String, val peligro: Boolean = false) : Control(ctx, etiqueta) {
    var etiqueta: String = etiqueta; set(v) { if (field != v) { field = v; contentDescription = v; requestLayout(); invalidate() } }
    private val txt = Estilo.texto(11f, Estilo.INK, Estilo.sistemaMedio).apply { textAlign = Paint.Align.CENTER }
    private val q = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(Math.max(dp(54), txt.measureText(etiqueta).toInt() + dp(14)), dp(52))
    override fun onDraw(c: Canvas) {
        r.set(0f, 0f, width.toFloat(), height.toFloat())
        if (activo || apretado) { q.color = if (activo) Estilo.INK else Estilo.G3; c.drawRoundRect(r, dp(10f), dp(10f), q) }
        val col = if (!habilitado) Estilo.DESHABILITADO else if (activo) Estilo.BLANCO else if (peligro && !Estilo.tintaElectronica) Estilo.PELIGRO else Estilo.INK
        Iconos.dibujar(c, icono, width / 2f, dp(19f), dp(22f), col)
        txt.color = col; c.drawText(etiqueta, width / 2f, height - dp(8f), txt)
    }
}

/**
 * La barra de abajo cuando hay algo elegido: a la izquierda qué es (y sus medidas), luego sus acciones con nombre y al
 * final Cerrar. Si no cabe (celular), primero se acorta el título y luego las acciones de menor [prioridad] pasan a «Más»;
 * nunca se encima con nada ni se sale de la pantalla.
 */
class BarraSeleccion(ctx: Context) : ViewGroup(ctx) {
    val titulo = Etiqueta(ctx)
    val mas = BotonAccion(ctx, "mas", "Más")
    val cerrar = BotonAccion(ctx, "x", "Cerrar")
    private val divisor = Divisor(ctx)
    /** Acciones en orden de pantalla, con su prioridad (mayor = se queda a la vista). */
    private val acciones = ArrayList<Pair<android.view.View, Int>>()
    /** Las que no cupieron (van en «Más»). */
    val desbordadas = LinkedHashSet<android.view.View>()
    /** Ancho máximo (px) que le deja la pantalla. */
    var anchoMax = Int.MAX_VALUE; set(v) { if (field != v) { field = v; requestLayout() } }
    /** Opciones que siempre van en «Más» (además de las que no quepan). */
    var hayExtras = false
    private val r = RectF()

    init { setWillNotDraw(false); clipChildren = false; addView(titulo); addView(mas); addView(divisor); addView(cerrar) }

    fun agregar(v: android.view.View, prioridad: Int) { acciones.add(v to prioridad); addView(v, childCount - 3) }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val pad = dp(10); val gap = dp(2)
        val vis = acciones.filter { it.first.visibility != GONE }
        for (v in listOf(mas, cerrar, divisor) + vis.map { it.first }) v.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
        titulo.limite = 0; titulo.measure(0, 0)
        val avail = Math.min(anchoMax, MeasureSpec.getSize(wSpec).takeIf { MeasureSpec.getMode(wSpec) != MeasureSpec.UNSPECIFIED } ?: Int.MAX_VALUE) - pad * 2 - dp(2)
        val minTitulo = dp(96)
        desbordadas.clear()
        fun ocupado(conMas: Boolean) = vis.filter { it.first !in desbordadas }.sumOf { it.first.measuredWidth + gap } +
            (if (conMas) mas.measuredWidth + gap else 0) + divisor.measuredWidth + cerrar.measuredWidth + dp(8)
        var fijo = ocupado(hayExtras)
        if (titulo.measuredWidth + fijo > avail) {
            // primero se acorta el título; si aún no cabe, las acciones de menor prioridad se van a «Más»
            for ((v, _) in vis.sortedBy { it.second }) { if (minTitulo + fijo <= avail) break; desbordadas.add(v); fijo = ocupado(true) }
            titulo.limite = Math.max(dp(40), avail - fijo); titulo.measure(0, 0)
        }
        val conMas = hayExtras || desbordadas.isNotEmpty()
        val w = pad + titulo.measuredWidth + dp(8) + ocupado(conMas) + pad
        setMeasuredDimension(w, dp(52) + dp(10))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, rr: Int, b: Int) {
        val gap = dp(2); var x = dp(10)
        fun pon(v: android.view.View) { val y = (height - v.measuredHeight) / 2; v.layout(x, y, x + v.measuredWidth, y + v.measuredHeight); x += v.measuredWidth + gap }
        pon(titulo); x += dp(8) - gap
        for ((v, _) in acciones) if (v.visibility == GONE || v in desbordadas) v.layout(0, 0, 0, 0) else pon(v)
        if (hayExtras || desbordadas.isNotEmpty()) pon(mas) else mas.layout(0, 0, 0, 0)
        x += dp(4); pon(divisor); x += dp(2); pon(cerrar)
    }

    override fun onDraw(c: Canvas) { r.set(0f, 0f, width.toFloat(), height.toFloat()); Estilo.pastilla(c, r, dp(16f)) }

    /** Las acciones escondidas (ancho 0) no se pintan: sin esto su texto se dibujaba fuera de la barra. */
    override fun drawChild(c: Canvas, child: android.view.View, t: Long): Boolean =
        if (child.width <= 0) false else super.drawChild(c, child, t)
}
