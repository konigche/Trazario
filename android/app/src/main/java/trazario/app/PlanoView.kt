package trazario.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import trazario.core.Muestra
import trazario.core.Plano

/**
 * El lienzo del plano (equivale a #cv y su búfer en la web).
 * Dos bitmaps: `plano` con el plano completo pintado por el núcleo, y `pantalla` con lo que se ve
 * (el plano, o el plano desplazado durante un gesto, más la tinta provisional del trazo).
 * En la Viwoods, `pantalla` es el bitmap que el sistema manda al panel con renderWriting.
 */
@SuppressLint("ViewConstructor")
class PlanoView(ctx: Context, val pl: Plano) : View(ctx) {
    private val k = Estilo.densidad
    private var planoBmp: Bitmap? = null
    private var pantallaBmp: Bitmap? = null
    private var cPantalla: Canvas? = null
    val lienzo = LienzoAndroid(Canvas(), k)
    private val h = Handler(Looper.getMainLooper())

    /** Zonas de los controles flotantes (px locales): un toque del lápiz ahí no es tinta. */
    var zonasExcluidas: () -> List<Rect> = { emptyList() }
    /** Se llama cuando el lienzo ya tiene tamaño por primera vez. */
    var alListo: (() -> Unit)? = null
    var listo = false; private set

    // ---------- tinta ----------
    private val pincel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF111111.toInt(); strokeCap = Paint.Cap.ROUND; style = Paint.Style.STROKE }
    /** Tinta provisional en modo normal: segmentos x0,y0,x1,y1,grosor (dp). */
    private var tinta = FloatArray(1024); private var nTinta = 0

    private val enote = EnoteViwoods()
    /** Tinta rápida de Viwoods activa (bitmap + renderWriting). */
    var viwoods = false; private set
    /** Además, la entrada directa del digitalizador funciona. */
    private var entradaNativa = false
    private var nativoProbado = false
    var estadoTinta = "Normal de Android"; private set
    var permitirViwoods = true
        set(v) { field = v; if (listo) { detenerTinta(); iniciarTinta() } }

    init {
        isFocusable = true; isFocusableInTouchMode = true
        pl.lienzo = lienzo
        pl.alPintar = { copiarAPantalla(); invalidate(); refrescarPanel(null) }
        pl.alGesto = { gesto() }
        pl.alTinta = { a, q -> tintaA(a, q) }
        pl.alCancelarTinta = { nTinta = 0; invalidate() }
    }

    override fun onSizeChanged(w: Int, hh: Int, ow: Int, oh: Int) {
        if (w <= 0 || hh <= 0) return
        planoBmp = Bitmap.createBitmap(w, hh, Bitmap.Config.ARGB_8888).also { lienzo.canvas = Canvas(it) }
        pantallaBmp = Bitmap.createBitmap(w, hh, Bitmap.Config.ARGB_8888).also { cPantalla = Canvas(it); it.eraseColor(Color.WHITE) }
        detenerTinta()
        if (!listo) { listo = true; alListo?.invoke() } else pl.resize(w / k.toDouble(), hh / k.toDouble())
        // el origen en pantalla se lee cuando la maquetación ya terminó
        post { if (isAttachedToWindow) iniciarTinta() }
    }

    private val mGesto = Matrix()
    private val pFiltro = Paint(Paint.FILTER_BITMAP_FLAG)

    override fun onDraw(c: Canvas) {
        if (viwoods) pantallaBmp?.let { c.drawBitmap(it, 0f, 0f, null) }
        else planoBmp?.let { b ->
            val rv = pl.rv
            if (rv == null || (rv.x == pl.view.x && rv.y == pl.view.y && rv.z == pl.view.z)) c.drawBitmap(b, 0f, 0f, null)
            else { c.drawColor(Color.WHITE); matrizGesto(rv, mGesto); c.drawBitmap(b, mGesto, pFiltro) }
        }
        if (nTinta > 0) {
            c.save(); c.scale(k, k)
            var i = 0
            while (i < nTinta) { pincel.strokeWidth = tinta[i + 4]; c.drawLine(tinta[i], tinta[i + 1], tinta[i + 2], tinta[i + 3], pincel); i += 5 }
            c.restore()
        }
    }

    /** Transformación de blit(): del plano pintado con la vista rv a la vista actual. */
    private fun matrizGesto(rv: trazario.core.Vista, m: Matrix) {
        val s = (pl.view.z / rv.z).toFloat()
        m.setScale(s, s); m.postTranslate(((pl.view.x - rv.x * s) * k).toFloat(), ((pl.view.y - rv.y * s) * k).toFloat())
    }

    // ---------- pintar ----------
    private fun copiarAPantalla() {
        nTinta = 0
        if (!viwoods) return
        val p = planoBmp ?: return; val c = cPantalla ?: return
        c.drawBitmap(p, 0f, 0f, null)
    }

    private var gestoPendiente = false
    private val renderTardio = Runnable { if (pl.punteros == 0) pl.render() }

    /** blit() de la web: el búfer ya pintado se desplaza y escala; el plano se vuelve a pintar 180 ms después. */
    private fun gesto() {
        if (!viwoods) invalidate()
        else if (!gestoPendiente) {
            gestoPendiente = true
            postOnAnimation {
                gestoPendiente = false
                val p = planoBmp; val c = cPantalla; val rv = pl.rv
                if (p != null && c != null && viwoods) {
                    if (rv == null || (rv.x == pl.view.x && rv.y == pl.view.y && rv.z == pl.view.z)) c.drawBitmap(p, 0f, 0f, null)
                    else { c.drawColor(Color.WHITE); matrizGesto(rv, mGesto); c.drawBitmap(p, mGesto, pFiltro) }
                    invalidate(); refrescarPanel(null)
                }
            }
        }
        h.removeCallbacks(renderTardio); h.postDelayed(renderTardio, 180)
    }

    private val rTmp = Rect()
    private var invalidarPendiente = false
    private val invalidarTarde = Runnable { invalidarPendiente = false; invalidate() }
    /** inkTo(): solo el segmento nuevo, sin redibujar el plano. */
    private fun tintaA(a: Muestra, q: Muestra) {
        val w = (1.3 + q.p * 2.2).toFloat()
        val x0 = a.x.toFloat(); val y0 = a.y.toFloat(); val x1 = q.x.toFloat(); val y1 = q.y.toFloat()
        if (viwoods) {
            val c = cPantalla ?: return
            pincel.strokeWidth = w * k; c.drawLine(x0 * k, y0 * k, x1 * k, y1 * k, pincel)
            val m = w * k / 2 + 1
            rTmp.set((Math.min(x0, x1) * k - m).toInt(), (Math.min(y0, y1) * k - m).toInt(), (Math.max(x0, x1) * k + m).toInt() + 1, (Math.max(y0, y1) * k + m).toInt() + 1)
            refrescarPanel(rTmp, lote = true)
            // el panel lo actualiza renderWriting; la vista normal de Android se pone al día sin prisa
            if (!invalidarPendiente) { invalidarPendiente = true; h.postDelayed(invalidarTarde, 120) }
        } else {
            if (nTinta + 5 > tinta.size) tinta = tinta.copyOf(tinta.size * 2)
            tinta[nTinta++] = x0; tinta[nTinta++] = y0; tinta[nTinta++] = x1; tinta[nTinta++] = y1; tinta[nTinta++] = w
            invalidate()
        }
    }

    // ---------- panel de Viwoods ----------
    private val lote = Rect(); private var enLote = 0
    private val pos = IntArray(2)
    private var origenX = 0; private var origenY = 0

    private fun leerOrigen() { getLocationOnScreen(pos); origenX = pos[0]; origenY = pos[1] }

    /** Manda al panel el rectángulo cambiado (px locales), con margen de 12 px y en lotes de 2; null = todo. */
    private fun refrescarPanel(r: Rect?, lote: Boolean = false) {
        if (!viwoods) return
        val q = if (r == null) Rect(0, 0, width, height) else Rect(r).apply { inset(-12, -12) }
        if (!q.intersect(0, 0, width, height)) return
        if (lote) {
            if (enLote == 0) this.lote.set(q) else this.lote.union(q)
            enLote++
            if (enLote < 2) return
            q.set(this.lote); enLote = 0
        } else if (enLote > 0) { q.union(this.lote); enLote = 0 }
        q.offset(origenX, origenY)
        enote.pintar(q)
    }

    private fun vaciarLote() { if (enLote > 0) { val q = Rect(lote); enLote = 0; q.offset(origenX, origenY); enote.pintar(q) } }

    fun iniciarTinta() {
        viwoods = false; entradaNativa = false
        val b = pantallaBmp ?: return
        if (!permitirViwoods) { estadoTinta = "Normal de Android"; return }
        if (!enote.disponible()) { estadoTinta = "Normal de Android (esta tableta no tiene la tinta rápida de Viwoods)"; return }
        leerOrigen()
        val orient = resources.configuration.orientation
        if (!enote.configurar(b, orient, origenX, origenY)) { enote.liberar(); estadoTinta = "Normal de Android (no se pudo configurar la tinta rápida)"; Registro.log("Viwoods: configurar falló"); return }
        entradaNativa = enote.escuchar { x, y, p, t, herr, acc, ba, bs -> h.post { nativo(x, y, p, herr, acc, bs) } }
        enote.habilitar(true)
        viwoods = true
        copiarAPantalla()
        estadoTinta = if (entradaNativa) "Rápida de Viwoods" else "Rápida de Viwoods (solo pantalla)"
        Registro.log("Viwoods iniciada: entradaNativa=$entradaNativa origen=($origenX,$origenY) tamaño=${b.width}x${b.height}")
        refrescarPanel(null)
    }

    fun detenerTinta() {
        if (viwoods) { enote.liberar(); Registro.log("Viwoods detenida") }
        viwoods = false; entradaNativa = false; nativoActivo = false
    }

    // ---------- entrada directa del digitalizador (Viwoods) ----------
    private val filtro = FiltroPicos()
    private var nativoActivo = false
    private var nativoIgnorado = false
    private var nativoPresion = .5
    private var gomaTemporal: String? = null
    private var eventosNativos = 0
    private var duenoLapiz: String? = null // "nativo" o "android" durante un trazo con el lápiz

    private fun nativo(rx: Int, ry: Int, presion: Int, herr: Int, accion0: Int, botones: Int) {
        if (!viwoods || !entradaNativa) return
        var accion = accion0
        if (accion == MotionEvent.ACTION_HOVER_MOVE) accion = if (nativoActivo) MotionEvent.ACTION_MOVE else if (presion > 0) MotionEvent.ACTION_DOWN else return
        if (accion == MotionEvent.ACTION_HOVER_ENTER || accion == MotionEvent.ACTION_HOVER_EXIT) return
        if (eventosNativos++ < 6) Registro.log("Nativo acc=$accion0 x=$rx y=$ry p=$presion herr=$herr")
        nativoProbado = true
        when (accion) {
            MotionEvent.ACTION_DOWN -> {
                if (nativoActivo) return
                if (duenoLapiz == "android") { nativoIgnorado = true; nativoActivo = true; return }
                leerOrigen()
                val lx = rx - origenX; val ly = ry - origenY
                nativoActivo = true
                nativoIgnorado = lx < 0 || ly < 0 || lx >= width || ly >= height || zonasExcluidas().any { it.contains(lx, ly) }
                if (nativoIgnorado) return
                duenoLapiz = "nativo"
                filtro.reiniciar(lx.toFloat(), ly.toFloat())
                enote.inicioEscritura(); pantallaBmp?.let { enote.configurarEscritura(it, resources.configuration.orientation, origenX, origenY) }
                val goma = herr == MotionEvent.TOOL_TYPE_ERASER || (botones and MotionEvent.BUTTON_STYLUS_PRIMARY) != 0
                if (goma && pl.tool != "erase") { gomaTemporal = pl.tool; pl.tool = "erase" }
                nativoPresion = presionDe(presion)
                pl.down(ID_NATIVO, lx / k.toDouble(), ly / k.toDouble(), "pen", 0, nativoPresion)
            }
            MotionEvent.ACTION_MOVE -> {
                if (!nativoActivo || nativoIgnorado) return
                for (q in filtro.pasar((rx - origenX).toFloat(), (ry - origenY).toFloat())) {
                    nativoPresion = presionDe(presion)
                    pl.move(ID_NATIVO, q[0] / k.toDouble(), q[1] / k.toDouble(), nativoPresion)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!nativoActivo) return
                nativoActivo = false
                if (nativoIgnorado) { nativoIgnorado = false; if (duenoLapiz == "nativo") duenoLapiz = null; return }
                for (q in filtro.soltar()) pl.move(ID_NATIVO, q[0] / k.toDouble(), q[1] / k.toDouble(), nativoPresion)
                vaciarLote(); enote.finEscritura()
                pl.up(ID_NATIVO); duenoLapiz = null
                gomaTemporal?.let { pl.tool = it; gomaTemporal = null }
            }
        }
    }

    private fun presionDe(v: Int): Double = if (v <= 0) .5 else Math.min(1.0, Math.max(.1, v / 1024.0))

    // ---------- entrada normal de Android ----------
    private fun tipo(e: MotionEvent, i: Int) = when (e.getToolType(i)) {
        MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.TOOL_TYPE_ERASER -> "pen"
        MotionEvent.TOOL_TYPE_MOUSE -> "mouse"
        else -> "touch"
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val a = e.actionMasked
        val lapiz = e.getToolType(e.actionIndex).let { it == MotionEvent.TOOL_TYPE_STYLUS || it == MotionEvent.TOOL_TYPE_ERASER }
        // Con la entrada directa de Viwoods probada, el lápiz llega por ella: aquí se ignora para no dibujar dos veces.
        if (lapiz && viwoods && entradaNativa && (nativoProbado || duenoLapiz == "nativo")) { if (duenoLapiz != "android") return true }
        when (a) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                if (lapiz) { requestUnbufferedDispatch(e); if (duenoLapiz == null) duenoLapiz = "android" }
                val boton = when {
                    e.getToolType(i) == MotionEvent.TOOL_TYPE_MOUSE && (e.buttonState and MotionEvent.BUTTON_SECONDARY) != 0 -> 2
                    e.getToolType(i) == MotionEvent.TOOL_TYPE_MOUSE && (e.buttonState and MotionEvent.BUTTON_TERTIARY) != 0 -> 1
                    else -> 0
                }
                val goma = e.getToolType(i) == MotionEvent.TOOL_TYPE_ERASER || (lapiz && (e.buttonState and MotionEvent.BUTTON_STYLUS_PRIMARY) != 0)
                if (goma && pl.tool != "erase") { gomaTemporal = pl.tool; pl.tool = "erase" }
                pl.down(e.getPointerId(i), e.getX(i) / k.toDouble(), e.getY(i) / k.toDouble(), tipo(e, i), boton, presion(e.getPressure(i)))
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until e.pointerCount) {
                    val id = e.getPointerId(i)
                    val m = ArrayList<Muestra>(e.historySize + 1)
                    for (hI in 0 until e.historySize) m.add(Muestra(e.getHistoricalX(i, hI) / k.toDouble(), e.getHistoricalY(i, hI) / k.toDouble(), presion(e.getHistoricalPressure(i, hI))))
                    m.add(Muestra(e.getX(i) / k.toDouble(), e.getY(i) / k.toDouble(), presion(e.getPressure(i))))
                    pl.move(id, e.getX(i) / k.toDouble(), e.getY(i) / k.toDouble(), presion(e.getPressure(i)), m)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                pl.up(e.getPointerId(e.actionIndex))
                if (a == MotionEvent.ACTION_UP) terminarGestoAndroid()
            }
            MotionEvent.ACTION_CANCEL -> { for (i in 0 until e.pointerCount) pl.up(e.getPointerId(i)); terminarGestoAndroid() }
        }
        return true
    }

    private fun terminarGestoAndroid() {
        if (duenoLapiz == "android") duenoLapiz = null
        gomaTemporal?.let { if (!nativoActivo) { pl.tool = it; gomaTemporal = null } }
    }

    private fun presion(p: Float): Double = if (p.isNaN()) .5 else p.toDouble()

    override fun onGenericMotionEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_SCROLL) {
            val v = e.getAxisValue(MotionEvent.AXIS_VSCROLL)
            if (v != 0f) { pl.wheel(e.x / k.toDouble(), e.y / k.toDouble(), -v * 100.0); return true }
        }
        return super.onGenericMotionEvent(e)
    }

    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); detenerTinta(); h.removeCallbacksAndMessages(null) }

    /** El plano completo como imagen (para la miniatura de la hoja). */
    fun planoBitmap(): Bitmap? = planoBmp

    companion object { const val ID_NATIVO = 9001 }
}
