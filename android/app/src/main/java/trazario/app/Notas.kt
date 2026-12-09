package trazario.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import trazario.app.Estilo.dp
import trazario.core.Simbolos
import java.io.File
import java.io.InputStream

/**
 * Popover "Insertar": nota, eje y nivel arriba, y la paleta de símbolos en una cuadrícula (cada uno dibujado con el
 * mismo catálogo que va al plano y al DXF).
 */
class PanelInsertar(ctx: Context, val alElegir: (String) -> Unit) : Tarjeta(ctx) {
    init {
        val scroll = ScrollView(ctx).apply { isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER }
        val col = LinearLayout(ctx).apply { orientation = VERTICAL }
        scroll.addView(col); addView(scroll, LayoutParams(-1, -2))
        col.addView(Ui.titulo(ctx, "Insertar", seccion = false))
        col.addView(Ui.boton(ctx, "Nota o foto", "nota", Estilo.INK, { alElegir("nota") }))
        col.addView(Ui.boton(ctx, "Eje con globo", "eje", Estilo.INK, { alElegir("eje") }))
        col.addView(Ui.boton(ctx, "Nivel de piso", "nivel", Estilo.INK, { alElegir("nivel") }))
        var grupo = ""
        val celdas = ArrayList<Simbolos.Simbolo>()
        fun cerrarGrupo() { if (celdas.isNotEmpty()) { col.addView(RejillaSimbolos(ctx, ArrayList(celdas)) { alElegir("simbolo:$it") }, LayoutParams(-1, -2)); celdas.clear() } }
        for (sb in Simbolos.TODOS) {
            if (sb.grupo != grupo) { cerrarGrupo(); grupo = sb.grupo; col.addView(Ui.titulo(ctx, grupo)) }
            celdas.add(sb)
        }
        cerrarGrupo()
    }
}

/**
 * Popover "Amueblar": los muebles del espacio del local (por su nombre) en una cuadrícula y, abajo, los demás espacios.
 */
class PanelMuebles(ctx: Context, inicial: String?, val alElegir: (String) -> Unit) : Tarjeta(ctx) {
    private val col = LinearLayout(ctx).apply { orientation = VERTICAL }
    init {
        val scroll = ScrollView(ctx).apply { isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER }
        scroll.addView(col); addView(scroll, LayoutParams(-1, -2))
        armar(inicial ?: trazario.core.Muebles.ESPACIOS[0].nombre)
    }
    private fun armar(espacio: String) {
        col.removeAllViews()
        val e = trazario.core.Muebles.ESPACIOS.first { it.nombre == espacio }
        col.addView(Ui.titulo(context, "Amueblar · ${e.nombre}", seccion = false))
        col.addView(RejillaMuebles(context, e.muebles) { alElegir(it) }, LayoutParams(-1, -2))
        col.addView(Ui.texto(context, "Se pega al muro más cercano · luego ajusta ancho y fondo", 12.5f, Estilo.G1).apply {
            layoutParams = LayoutParams(-1, -2).apply { setMargins(dp(18), dp(2), dp(18), dp(6)) } })
        col.addView(Ui.titulo(context, "Otros espacios"))
        for ((i, o) in trazario.core.Muebles.ESPACIOS.filter { it.nombre != espacio }.withIndex())
            col.addView(Ui.boton(context, o.nombre, "mueble", Estilo.INK, { armar(o.nombre) }, lineaArriba = i > 0))
    }
}

/** Cuadrícula de muebles: dibujo a sus proporciones y nombre, tres por fila. */
class RejillaMuebles(ctx: Context, val muebles: List<trazario.core.Muebles.Mueble>, val alElegir: (String) -> Unit) : ViewGroup(ctx) {
    private val cols = 3
    init { for (m in muebles) addView(CeldaMueble(ctx, m).apply { alTocar = { alElegir(m.clave) } }) }
    override fun onMeasure(w: Int, h: Int) {
        val W = MeasureSpec.getSize(w); val cw = (W - dp(24)) / cols
        for (i in 0 until childCount) getChildAt(i).measure(MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(dp(86), MeasureSpec.EXACTLY))
        setMeasuredDimension(W, ((childCount + cols - 1) / cols) * dp(86) + dp(6))
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val cw = (width - dp(24)) / cols
        for (i in 0 until childCount) { val x = dp(12) + (i % cols) * cw; val y = (i / cols) * dp(86); getChildAt(i).layout(x, y, x + cw, y + dp(86)) }
    }
}

class CeldaMueble(ctx: Context, val m: trazario.core.Muebles.Mueble) : Control(ctx, m.nombre) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val txt = Estilo.texto(11f, Estilo.INK, Estilo.sistemaMedio).apply { textAlign = Paint.Align.CENTER }
    private val med = Estilo.texto(10f, Estilo.G1, Estilo.sistema).apply { textAlign = Paint.Align.CENTER }
    private val trazos = m.dibujo(m.ancho, m.fondo)
    override fun onDraw(c: Canvas) {
        val r = RectF(dp(3f), dp(3f), width - dp(3f), height - dp(3f))
        if (apretado) { val q = Paint(Paint.ANTI_ALIAS_FLAG); q.color = Estilo.G3; c.drawRoundRect(r, dp(10f), dp(10f), q) }
        dibujarTrazos(c, trazos, Math.max(m.ancho, m.fondo) / 2 * 1.15, width / 2f, dp(28f), dp(40f), Estilo.INK, p)
        val n = if (txt.measureText(m.nombre) > width - dp(6f)) m.nombre.substringBefore(' ') else m.nombre
        c.drawText(n, width / 2f, height - dp(20f), txt)
        c.drawText("${trazario.core.Js.toFixed(m.ancho, 2)} × ${trazario.core.Js.toFixed(m.fondo, 2)}", width / 2f, height - dp(7f), med)
    }
}

/** Cuadrícula de símbolos: dibujo y nombre, cuatro por fila, celdas de 72 dp (objetivo táctil holgado). */
class RejillaSimbolos(ctx: Context, val simbolos: List<Simbolos.Simbolo>, val alElegir: (String) -> Unit) : ViewGroup(ctx) {
    private val cols = 4
    init { for (sb in simbolos) addView(CeldaSimbolo(ctx, sb).apply { alTocar = { alElegir(sb.clave) } }) }
    override fun onMeasure(w: Int, h: Int) {
        val W = MeasureSpec.getSize(w); val cw = (W - dp(24)) / cols
        for (i in 0 until childCount) getChildAt(i).measure(MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(dp(72), MeasureSpec.EXACTLY))
        setMeasuredDimension(W, ((childCount + cols - 1) / cols) * dp(72) + dp(6))
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val cw = (width - dp(24)) / cols
        for (i in 0 until childCount) { val x = dp(12) + (i % cols) * cw; val y = (i / cols) * dp(72); getChildAt(i).layout(x, y, x + cw, y + dp(72)) }
    }
}

/** Un símbolo del catálogo como botón: su dibujo escalado a la celda y su nombre abajo. */
class CeldaSimbolo(ctx: Context, val sb: Simbolos.Simbolo) : Control(ctx, sb.nombre) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val txt = Estilo.texto(11f, Estilo.INK, Estilo.sistemaMedio).apply { textAlign = Paint.Align.CENTER }
    override fun onDraw(c: Canvas) {
        val r = RectF(dp(3f), dp(3f), width - dp(3f), height - dp(3f))
        if (apretado) { val q = Paint(Paint.ANTI_ALIAS_FLAG); q.color = Estilo.G3; c.drawRoundRect(r, dp(10f), dp(10f), q) }
        dibujarSimbolo(c, sb, width / 2f, dp(27f), dp(36f), Estilo.INK, p)
        val n = if (txt.measureText(sb.nombre) > width - dp(6f)) sb.nombre.substringBefore(' ') else sb.nombre
        c.drawText(n, width / 2f, height - dp(9f), txt)
    }
}

/** Dibuja un símbolo del catálogo centrado en (cx, cy) dentro de un cuadrado de lado [lado] px. */
fun dibujarSimbolo(c: Canvas, sb: Simbolos.Simbolo, cx: Float, cy: Float, lado: Float, color: Int, p: Paint) =
    dibujarTrazos(c, sb.trazos, sb.radio, cx, cy, lado, color, p)

/** Trazos de catálogo (en m, alrededor del centro, de radio [radio]) dentro de un cuadrado de lado [lado] px. */
fun dibujarTrazos(c: Canvas, trazos: List<Simbolos.Trazo>, radio: Double, cx: Float, cy: Float, lado: Float, color: Int, p: Paint) {
    val k = (lado / 2 / radio).toFloat()
    p.color = color; p.style = Paint.Style.STROKE; p.strokeWidth = dp(1.3f)
    for (t in trazos) when (t) {
        is Simbolos.L -> { val q = Path(); t.p.forEachIndexed { i, v -> val x = cx + v.x.toFloat() * k; val y = cy + v.y.toFloat() * k; if (i == 0) q.moveTo(x, y) else q.lineTo(x, y) }
            if (t.cerrada) q.close(); c.drawPath(q, p) }
        is Simbolos.C -> c.drawCircle(cx + t.c.x.toFloat() * k, cy + t.c.y.toFloat() * k, Math.max(dp(1.5f), t.r.toFloat() * k), p)
        is Simbolos.T -> { val tp = Estilo.texto(1f, color, Estilo.sistemaSemi).apply { textAlign = Paint.Align.CENTER; textSize = Math.max(dp(7f), t.h.toFloat() * k) }
            val fm = tp.fontMetrics; c.drawText(t.t, cx + t.p.x.toFloat() * k, cy + t.p.y.toFloat() * k - (fm.ascent + fm.descent) / 2, tp) }
    }
}

/**
 * Diálogo de una nota: texto libre (teclado del sistema, es texto) y foto. La foto se toma con la cámara o se elige
 * de la galería; se guarda comprimida en la carpeta de la libreta.
 */
@SuppressLint("ViewConstructor")
class DialogoNota(ctx: Context, titulo: String, inicial: String, private var foto: String, private val carpeta: File,
                  private val hayCamara: Boolean, private val pedirFoto: (camara: Boolean, listo: (String?) -> Unit) -> Unit,
                  private val verFoto: (String) -> Unit,
                  val alAceptar: (texto: String, foto: String) -> Unit, val alCerrar: () -> Unit) : FrameLayout(ctx) {
    private val campo = EditText(ctx)
    private val filaFoto = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    init {
        setBackgroundColor(0x33000000); isClickable = true
        val t = Tarjeta(ctx).apply { setPadding(0, dp(6), 0, dp(12)) }
        t.addView(Ui.titulo(ctx, titulo, seccion = false))
        campo.setText(inicial); campo.setSelection(inicial.length); campo.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17f)
        campo.setTextColor(Estilo.INK); campo.hint = "Qué viste aquí"; campo.setHintTextColor(Estilo.G1)
        campo.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        campo.minLines = 3; campo.maxLines = 7; campo.gravity = Gravity.TOP or Gravity.START
        campo.background = android.graphics.drawable.GradientDrawable().apply { setColor(Estilo.G3); cornerRadius = dp(10f) }
        campo.setPadding(dp(12), dp(10), dp(12), dp(10))
        t.addView(campo, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(18), dp(6), dp(18), dp(10)) })
        t.addView(filaFoto, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(10), 0, dp(10), dp(4)) })
        armarFoto()
        val fila = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
        fila.addView(BotonTexto(ctx, "Cancelar", Estilo.G1) { cerrar() })
        fila.addView(BotonTexto(ctx, "Guardar", Estilo.INK) { aceptar() })
        t.addView(fila, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(10), 0, dp(10), 0) })
        addView(t, LayoutParams(Math.min(dp(420), (ctx.resources.displayMetrics.widthPixels * .92f).toInt()), -2, Gravity.CENTER))
    }

    private fun armarFoto() {
        filaFoto.removeAllViews()
        if (foto.isNotEmpty()) {
            filaFoto.addView(Miniatura(context, File(carpeta, foto)).apply { alTocar = { verFoto(foto) } }, LinearLayout.LayoutParams(dp(64), dp(64)).apply { leftMargin = dp(8) })
            filaFoto.addView(BotonTexto(context, "Cambiar foto", Estilo.INK) { elegir() })
            filaFoto.addView(BotonTexto(context, "Quitar", Estilo.PELIGRO) { foto = ""; armarFoto() })
        } else {
            if (hayCamara) filaFoto.addView(BotonTexto(context, "Tomar foto", Estilo.INK, "foto") { tomar(true) })
            filaFoto.addView(BotonTexto(context, "Elegir foto", Estilo.INK, if (hayCamara) null else "foto") { tomar(false) })
        }
    }
    private fun elegir() { if (hayCamara) tomar(true) else tomar(false) }
    private fun tomar(camara: Boolean) { ocultarTeclado(); pedirFoto(camara) { f -> if (f != null) { foto = f; armarFoto() } } }

    private fun ocultarTeclado() { (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(campo.windowToken, 0) }
    private fun aceptar() { ocultarTeclado(); alAceptar(campo.text.toString().trim(), foto); alCerrar() }
    fun cerrar() { ocultarTeclado(); alCerrar() }
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked == MotionEvent.ACTION_UP) cerrar(); return true }
}

/** Botón de texto de los diálogos (44 dp de alto), con icono opcional. */
class BotonTexto(ctx: Context, val t: String, val color: Int, val icono: String? = null, a: () -> Unit) : Control(ctx, t) {
    private val p = Estilo.texto(15f, color, Estilo.sistemaSemi).apply { textAlign = Paint.Align.LEFT }
    init { alTocar = a }
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(p.measureText(t).toInt() + dp(32) + (if (icono != null) dp(28) else 0), dp(44))
    override fun onDraw(c: Canvas) {
        if (apretado) { val q = Paint(Paint.ANTI_ALIAS_FLAG); q.color = Estilo.G3; c.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), dp(10f), dp(10f), q) }
        var x = dp(16f)
        if (icono != null) { Iconos.dibujar(c, icono, x + dp(10f), height / 2f, dp(20f), color); x += dp(28f) }
        val fm = p.fontMetrics; c.drawText(t, x, height / 2f - (fm.ascent + fm.descent) / 2, p)
    }
}

/** Miniatura de una foto (se carga reducida). */
class Miniatura(ctx: Context, val f: File) : Control(ctx, "Ver foto") {
    private val bmp: Bitmap? = Fotos.cargar(f, dp(128))
    override fun onDraw(c: Canvas) {
        val r = RectF(0f, 0f, width.toFloat(), height.toFloat())
        val b = bmp
        if (b != null) {
            val k = Math.max(width / b.width.toFloat(), height / b.height.toFloat())
            c.save(); val clip = Path().apply { addRoundRect(r, dp(8f), dp(8f), Path.Direction.CW) }; c.clipPath(clip)
            c.drawBitmap(b, Matrix().apply { setScale(k, k); postTranslate((width - b.width * k) / 2, (height - b.height * k) / 2) }, Paint(Paint.FILTER_BITMAP_FLAG))
            c.restore()
        }
        val q = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = dp(1f); color = Estilo.G2 }
        c.drawRoundRect(r, dp(8f), dp(8f), q)
    }
}

/** La foto de una nota a pantalla completa; un toque la cierra. */
@SuppressLint("ViewConstructor")
class VisorFoto(ctx: Context, f: File, val alCerrar: () -> Unit) : View(ctx) {
    private val bmp: Bitmap? = Fotos.cargar(f, Math.max(ctx.resources.displayMetrics.widthPixels, ctx.resources.displayMetrics.heightPixels))
    private val txt = Estilo.texto(14f, Estilo.BLANCO, Estilo.sistemaSemi).apply { textAlign = Paint.Align.CENTER }
    init { isClickable = true; contentDescription = "Foto de la nota · toca para cerrar" }
    override fun onDraw(c: Canvas) {
        c.drawColor(0xFF000000.toInt())
        val b = bmp
        if (b == null) { c.drawText("No se encontró la foto", width / 2f, height / 2f, txt); return }
        val k = Math.min(width / b.width.toFloat(), (height - dp(60)) / b.height.toFloat())
        c.drawBitmap(b, Matrix().apply { setScale(k, k); postTranslate((width - b.width * k) / 2, (height - dp(60) - b.height * k) / 2) }, Paint(Paint.FILTER_BITMAP_FLAG))
        c.drawText("Toca para cerrar", width / 2f, height - dp(24f), txt)
    }
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked == MotionEvent.ACTION_UP) alCerrar(); return true }
}

/** Fotos de las notas: se guardan una sola vez a 1600 px como JPEG 80, ya derechas. */
object Fotos {
    const val LADO = 1600

    /** Lee una imagen (de la cámara o la galería), la endereza, la reduce y la guarda en [destino]. */
    fun guardar(abrir: () -> InputStream?, destino: File): Boolean {
        val op = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        abrir()?.use { BitmapFactory.decodeStream(it, null, op) } ?: return false
        if (op.outWidth <= 0 || op.outHeight <= 0) return false
        var s = 1; while (Math.max(op.outWidth, op.outHeight) / (s * 2) >= LADO) s *= 2
        val b0 = abrir()?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) } ?: return false
        val giro = try { abrir()?.use { android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1) } ?: 1 } catch (_: Exception) { 1 }
        val m = Matrix()
        when (giro) { 6 -> m.postRotate(90f); 3 -> m.postRotate(180f); 8 -> m.postRotate(270f) }
        val k = Math.min(1f, LADO / Math.max(b0.width, b0.height).toFloat()); m.postScale(k, k)
        val b = Bitmap.createBitmap(b0, 0, 0, b0.width, b0.height, m, true)
        destino.parentFile?.mkdirs()
        val tmp = File(destino.parentFile, destino.name + ".tmp")
        tmp.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        if (b !== b0) b.recycle(); b0.recycle()
        return tmp.renameTo(destino)
    }

    /** Carga una foto reducida para que su lado mayor quede cerca de [lado] px. */
    fun cargar(f: File, lado: Int): Bitmap? {
        if (!f.isFile) return null
        val op = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, op)
        var s = 1; while (Math.max(op.outWidth, op.outHeight) / (s * 2) >= lado) s *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
    }
}
