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
 * Dos bitmaps: `plano` con el plano completo pintado por el núcleo, y `pantalla`, el bitmap que la capa rápida de
 * Viwoods manda al panel con renderWriting (el plano más la tinta provisional del trazo).
 *
 * Reglas contra el lag y los parpadeos (entrega 2):
 * - La tinta rápida de Viwoods se pinta en el hilo del digitalizador, sin esperar al hilo de la interfaz.
 * - A renderWriting solo van los rectangulitos del trazo y nunca uno que toque un control flotante (antes se mandaba
 *   la pantalla completa en cada repintado y tapaba los menús: de ahí los parpadeos).
 * - Durante el trazo no hay invalidate(): en tinta electrónica cada invalidate es un refresco de pantalla completa.
 * - Todo lo demás (soltar, mover, zoom, deshacer) va por la vía normal de Android con un solo invalidate.
 */
@SuppressLint("ViewConstructor")
class PlanoView(ctx: Context, val pl: Plano) : View(ctx) {
    private val k = Estilo.densidad
    private var planoBmp: Bitmap? = null
    @Volatile private var pantallaBmp: Bitmap? = null
    @Volatile private var cPantalla: Canvas? = null
    /** Protege `pantalla` y la tinta provisional, que también usa el hilo del digitalizador. */
    private val candado = Any()
    val lienzo = LienzoAndroid(Canvas(), k)
    private val h = Handler(Looper.getMainLooper())

    /** Zonas de los controles flotantes (px locales): un toque del lápiz ahí no es tinta. */
    var zonasExcluidas: () -> List<Rect> = { emptyList() }
    /** Copia de las zonas para el hilo del digitalizador (se renueva en el hilo de la interfaz al bajar el lápiz). */
    @Volatile private var zonasCopia: List<Rect> = emptyList()
    /** Se llama cuando el lienzo ya tiene tamaño por primera vez. */
    var alListo: (() -> Unit)? = null
    var listo = false; private set

    // ---------- tinta ----------
    private val pincel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF111111.toInt(); strokeCap = Paint.Cap.ROUND; style = Paint.Style.STROKE }
    private val pincelRapido = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF000000.toInt(); strokeCap = Paint.Cap.ROUND; style = Paint.Style.STROKE }
    /** Tinta provisional del trazo en curso: segmentos x0,y0,x1,y1,grosor (dp). onDraw la pinta encima del plano. */
    private var tinta = FloatArray(1024); private var nTinta = 0

    private val enote = EnoteViwoods()
    /** Tinta rápida de Viwoods activa (bitmap + renderWriting). */
    @Volatile var viwoods = false; private set
    /** Además, la entrada directa del digitalizador funciona. */
    private var entradaNativa = false
    private var nativoProbado = false
    var estadoTinta = "Normal de Android"; private set
    var permitirViwoods = true
        set(v) { field = v; if (listo) { detenerTinta(); iniciarTinta() } }

    init {
        isFocusable = true; isFocusableInTouchMode = true
        pl.lienzo = lienzo
        pl.alPintar = { alPintar() }
        pl.alGesto = { gesto() }
        pl.alPedirPintar = { modoRapido(); calidadPronto(); if (!pintarPendiente) { pintarPendiente = true; postOnAnimation { pintarPendiente = false
            val t0 = System.nanoTime(); val m = pl.mode; pl.pintarPedido()
            if (m != null && pl.mode == m) Medidor.cuadro((System.nanoTime() - t0) / 1e6, pl.porM25, pctZonas()) } } }
        pl.alTinta = { a, q -> tintaA(a, q) }
        aplicarAjustesNucleo()
        pl.alCancelarTinta = { dibujaDirecto = false; synchronized(candado) { nTinta = 0 }; invalidate() }
        pl.alGuia = { gx, gy -> mostrarGuia(gx, gy) }
        // 2.14: la goma que no borró nada deja su marca, para saber si falló por lejos o por rápida
        pl.alGomaVacia = { n, d -> if (avisosGoma < 30) { avisosGoma++; Registro.log("[Goma] gesto sin borrar: $n puntos, el trazo más cercano a ${if (d > 1e6) "—" else d.toInt()} px") } }
        pl.alPegarGuia = { if (avisosPegar < 5) { avisosPegar++; Registro.log("[M20] al soltar, el trazo se pegó al eje guía") } }
    }

    override fun onSizeChanged(w: Int, hh: Int, ow: Int, oh: Int) {
        if (w <= 0 || hh <= 0) return
        detenerTinta()
        planoBmp = Bitmap.createBitmap(w, hh, Bitmap.Config.ARGB_8888).also { lienzo.canvas = Canvas(it) }
        synchronized(candado) { pantallaBmp = Bitmap.createBitmap(w, hh, Bitmap.Config.ARGB_8888).also { cPantalla = Canvas(it); it.eraseColor(Color.WHITE) } }
        if (!listo) { listo = true; alListo?.invoke() } else pl.resize(w / k.toDouble(), hh / k.toDouble())
        // el origen en pantalla se lee cuando la maquetación ya terminó
        post { if (isAttachedToWindow) iniciarTinta() }
    }

    private var pintarPendiente = false
    private val mGesto = Matrix()
    private val pFiltro = Paint(Paint.FILTER_BITMAP_FLAG)

    override fun onDraw(c: Canvas) {
        val t0 = System.nanoTime()
        planoBmp?.let { b ->
            val rv = pl.rv
            if (rv == null || (rv.x == pl.view.x && rv.y == pl.view.y && rv.z == pl.view.z)) c.drawBitmap(b, 0f, 0f, null)
            else { c.drawColor(Color.WHITE); matrizGesto(rv, mGesto); c.drawBitmap(b, mGesto, if (viwoods && AjustesLapiz.blancoNegro) null else pFiltro) }
        }
        synchronized(candado) {
            if (nTinta > 0) {
                c.save(); c.scale(k, k)
                var i = 0
                while (i < nTinta) { pincel.strokeWidth = tinta[i + 4]; c.drawLine(tinta[i], tinta[i + 1], tinta[i + 2], tinta[i + 3], pincel); i += 5 }
                c.restore()
            }
            guiaVx?.let { c.drawLine(it, 0f, it, height.toFloat(), pincelGuia) }
            guiaHy?.let { c.drawLine(0f, it, width.toFloat(), it, pincelGuia) }
        }
        Medidor.dibujo(System.nanoTime() - t0)
    }

    /** Transformación de blit(): del plano pintado con la vista rv a la vista actual. */
    private fun matrizGesto(rv: trazario.core.Vista, m: Matrix) {
        val s = (pl.view.z / rv.z).toFloat()
        m.setScale(s, s); m.postTranslate(((pl.view.x - rv.x * s) * k).toFloat(), ((pl.view.y - rv.y * s) * k).toFloat())
    }

    // ---------- pintar ----------
    private var soltadoEn = 0L
    private val invalidarTarde: Runnable = object : Runnable { override fun run() { if (esperarPorLapiz(this, "refresco")) return; calidad() } }

    /**
     * M23 (2.13): el lápiz está cerca (el digitalizador lo vio, en el aire o apoyado, hace menos de 500 ms). El registro
     * de Rafael mostró que un trazo que empieza menos de 0.9 s después de otro esperaba 54 ms de mediana (p90 146 ms)
     * porque la app seguía con el refresco y el repaso del anterior; pasados 1.7 s, 10 ms.
     */
    private fun lapizCerca() = viwoods && AjustesLapiz.esperarLapiz && android.os.SystemClock.uptimeMillis() - lapizVistoMs < 500
    private var esperaDesde = 0L; private var avisosM23 = 0
    /** Si el lápiz está cerca, vuelve a programar [r] y devuelve true. Nunca espera más de 10 s seguidos. */
    private fun esperarPorLapiz(r: Runnable, que: String): Boolean {
        val ahora = android.os.SystemClock.uptimeMillis()
        if (!lapizCerca() || (esperaDesde != 0L && ahora - esperaDesde > 10_000)) { esperaDesde = 0L; return false }
        if (esperaDesde == 0L) { esperaDesde = ahora; if (avisosM23 < 5) { avisosM23++; Registro.log("[M23] $que en espera: el lápiz está cerca") } }
        h.removeCallbacks(r); h.postDelayed(r, 300); return true
    }

    /**
     * Modo de refresco del panel (ENoteSetting.setPictureMode, como ForestNote y la guía de la API de AiPaper):
     * FAST (4, 1 bit, ~12 ms) mientras se dibuja, se arrastra o se mueve el plano, para que el muro y el plano
     * aparezcan sin esperar; GL16 (3, 16 grises, ~300 ms) al quedar quieto, para que los grises (cuadrícula,
     * bordes, bandas) se vean bien. Al pausar la app se deja en GL16 para no afectar a otras apps.
     */
    private var modoPanel = 0
    /**
     * M17 (2.8) «Como las apps nativas»: el lápiz nunca cambia el modo del panel. Como WiNote y el SDK no oficial, la
     * tinta y el muro salen por la capa rápida (renderWriting, que ya es rápida por sí sola) y el resto de la pantalla
     * se queda en GL16: los menús nítidos sin ninguna pasada extra. Solo los gestos del dedo (mover, zoom) y arrastrar
     * un vértice siguen pidiendo FAST, y a los 900 ms quieto se vuelve a GL16.
     */
    private fun comoNativas() = viwoods && AjustesLapiz.comoNativas
    private var avisosM17 = 0
    private fun modoRapido(porLapiz: Boolean = false) {
        if (!viwoods || modoPanel == 4) return
        if (porLapiz && comoNativas()) { if (avisosM17 < 3) { avisosM17++; Registro.log("[M17] el lápiz no cambia el modo (panel en ${modoPanel}, real ${enote.leer("getCurrRealEpdMode")})") }; return }
        if (fijarModo(4)) modoPanel = 4
    }
    private fun calidad() {
        if (viwoods && modoPanel == 4 && pl.punteros == 0 && estadoNativo == null) {
            // M12: con el plano en 1 bit el modo rápido ya lo muestra exacto; pasar a GL16 solo repintaría lo mismo
            if (quedarseRapido()) { if (avisosM12 < 3) { avisosM12++; Registro.log("[M12] quieto: se queda en modo rápido") } }
            else if (fijarModo(3)) modoPanel = 3
        }
        invalidate()
    }
    private var avisosM12 = 0
    private fun quedarseRapido() = AjustesLapiz.blancoNegro && AjustesLapiz.soloRapido && !AjustesLapiz.comoNativas
    private var avisosM11 = 0
    /** M11: trama el plano a blanco y negro (dentro del candado: el hilo del digitalizador lo copia a la capa rápida). */
    private fun tramar(zonas: List<Rect>?) {
        if (!viwoods || !AjustesLapiz.blancoNegro) return
        val b = planoBmp ?: return
        try {
            val ms = if (zonas != null) Tramado.aplicar(b, zonas) else Tramado.aplicar(b)
            if (avisosM11 < 5 || ms > 120) { avisosM11++; Registro.log("[M11] plano tramado en ${"%.1f".format(ms)} ms (${b.width}×${b.height}${if (AjustesLapiz.copiaRapida) ", M24 copia rápida" else ""})") }
        } catch (t: Throwable) { Registro.log("[M11] el tramado falló: $t") }
    }

    /** M2: setAppModeAbility funcionó y el modo se pide solo para Trazario. */
    private var modoAppListo = false
    private var registrosModo = 0
    /** Cambia el modo del panel: solo para esta app (M2) o, si no se puede o está apagado, el global de antes. */
    private fun fijarModo(m: Int): Boolean {
        if (AjustesLapiz.modoPorApp && modoAppListo) {
            if (enote.modoApp(context.packageName, m)) {
                if (registrosModo < 8) { registrosModo++; h.postDelayed({ Registro.log("[M2] modo pedido $m, real ${enote.leer("getCurrRealEpdMode")}") }, 80) }
                return true
            }
            Registro.log("[M2] setAppMode falló: se vuelve al modo global"); modoAppListo = false
        }
        return enote.modo(m)
    }

    /**
     * M7: limpieza profunda (GC, modo 17) en una sola pasada, como el gcRefresh de ForestNote: quita las sombras que deja
     * el modo rápido de 1 bit. Solo al abrir la hoja y al Encuadrar, nunca tras cada gesto (destella).
     */
    fun limpiezaProfunda(motivo: String) {
        if (!viwoods || !AjustesLapiz.limpiezaGC) return
        if (pl.punteros > 0 || estadoNativo != null) { Registro.log("[M7] limpieza omitida ($motivo): lápiz o dedo en la pantalla"); return }
        h.removeCallbacks(finGC)
        if (fijarModo(17)) { modoPanel = 17; Registro.log("[M7] limpieza GC ($motivo)") } else Registro.log("[M7] el modo GC falló ($motivo)")
        invalidate()
        h.postDelayed(finGC, 350)
    }
    private val finGC = Runnable { if (viwoods && modoPanel == 17) { val m = if (quedarseRapido()) 4 else 3; if (fijarModo(m)) modoPanel = m } }
    private fun calidadPronto() { h.removeCallbacks(invalidarTarde); h.postDelayed(invalidarTarde, 900) }

    /** Parte de la pantalla que ocupan las zonas del último pintado (%, sumando las encimadas). */
    private fun pctZonas(): Double = if (!pl.ultimoParcial) 100.0 else pl.zonasUltimas.sumOf { (it[2] - it[0]) * (it[3] - it[1]) } * k * k * 100.0 / Math.max(1, width * height)
    private var avisosM25 = 0

    /** El núcleo terminó de pintar el plano: se copia a `pantalla` y se muestra con un solo invalidate. */
    private var avisosMedia = 0
    private fun alPintar() {
        if (estadoNativo == "dibuja" && dibujaDirecto && avisosMedia < 10) { avisosMedia++
            Registro.log("[Vigía] el plano se pintó a media línea (la tinta pasa al hilo de la pantalla) desde: ${Vigia.pilaCorta(Thread.currentThread().stackTrace.drop(3).toTypedArray(), 8)}") }
        dibujaDirecto = false
        // M13: si el núcleo solo repintó lo que cambió, solo eso se trama y se copia a la capa rápida
        val zonas = if (pl.ultimoParcial) pl.zonasUltimas.map { r -> Rect((r[0] * k).toInt() - 2, (r[1] * k).toInt() - 2, (r[2] * k).toInt() + 3, (r[3] * k).toInt() + 3) } else null
        synchronized(candado) {
            nTinta = 0
            tramar(zonas)
            if (viwoods) { val p = planoBmp; val c = cPantalla
                if (p != null && c != null) { if (zonas == null) c.drawBitmap(p, 0f, 0f, null) else for (z in zonas) c.drawBitmap(p, z, z, null) } }
        }
        invalidate()
        reconciliarPanel()
        // M25: un cuadro del arrastre no necesita repaso (al soltar se pinta todo); un toque por zonas sí, como M13
        val cuadroArrastre = pl.porM25 && pl.mode.let { it == "drag" || it == "vano" || it == "elem" }
        if (zonas != null && !cuadroArrastre) { h.removeCallbacks(repaso); h.postDelayed(repaso, 1500) }
        // terminó un arrastre: su renglón en el registro
        if (pl.mode == null) Medidor.finArrastre(AjustesLapiz.zonasArrastre)
        if (soltadoEn != 0L) {
            val extra = if (zonas != null) " [${if (pl.porM25) "M25" else "M13"}] por zonas (${zonas.size}, ${"%.0f".format(zonas.sumOf { it.width().toLong() * it.height() } * 100.0 / Math.max(1, width * height))} % de la pantalla)"
                else if (AjustesLapiz.zonasArrastre && viwoods && avisosM25 < 20 && pl.motivoM25.isNotEmpty()) { avisosM25++; " [M25] completo: ${pl.motivoM25}" } else ""
            Medidor.alSoltar((System.nanoTime() - soltadoEn) / 1e6, extra); soltadoEn = 0L
            // la capa rápida termina su propio refresco al soltar; un segundo invalidate deja el plano firme
            if (viwoods) calidadPronto()
        }
    }

    /**
     * M13: repaso del plano completo después de pintar por zonas, por si algo cambió fuera de ellas. Con el plano en blanco
     * y negro solo cambian los píxeles que de verdad cambiaron (casi siempre ninguno), así que no se ve el refresco.
     */
    private var vueltasRepaso = 0
    private val repaso: Runnable = object : Runnable { override fun run() {
        // 2.17.1 (batería): si algo se queda «en uso» (un gesto que no terminó), no se reintenta para siempre cada 0.8 s
        if (pl.punteros > 0 || estadoNativo != null || pl.mode != null) { if (++vueltasRepaso < 40) h.postDelayed(this, 800) else vueltasRepaso = 0; return }
        vueltasRepaso = 0
        if (esperarPorLapiz(this, "repaso del plano")) return
        pl.render()
    } }

    private val renderTardio = Runnable { if (pl.punteros == 0) { pl.render(); if (viwoods) calidadPronto() } }

    /** blit() de la web: el búfer ya pintado se desplaza y escala; el plano se vuelve a pintar 180 ms después. */
    private fun gesto() {
        modoRapido()
        invalidate()
        h.removeCallbacks(renderTardio); h.postDelayed(renderTardio, 180)
    }

    /** inkTo() del núcleo: solo el segmento nuevo, sin redibujar el plano. */
    private fun tintaA(a: Muestra, q: Muestra) {
        // con la entrada directa de Viwoods la tinta ya la pintó el hilo del digitalizador
        if (dibujaDirecto) return
        val w = anchoTinta(q.p)
        val x0 = a.x.toFloat(); val y0 = a.y.toFloat(); val x1 = q.x.toFloat(); val y1 = q.y.toFloat()
        if (viwoods) pintarRapido(x0 * k, y0 * k, x1 * k, y1 * k, w)
        else {
            synchronized(candado) { agregarTinta(x0, y0, x1, y1, w) }
            val m = w / 2 + 2
            invalidate(((Math.min(x0, x1) - m) * k).toInt(), ((Math.min(y0, y1) - m) * k).toInt(), ((Math.max(x0, x1) + m) * k).toInt() + 1, ((Math.max(y0, y1) + m) * k).toInt() + 1)
        }
    }

    private fun anchoTinta(p: Double) = (1.3 + p * 2.2).toFloat()

    // ---------- M19 (2.9): eje guía al trazar ----------
    /** Guías que se ven ahora (px locales). Con `candado`. */
    private var guiaVx: Float? = null; private var guiaHy: Float? = null
    private val pincelGuia = Paint().apply { color = Color.BLACK; style = Paint.Style.STROKE; strokeWidth = 1.2f * Estilo.densidad
        pathEffect = android.graphics.DashPathEffect(floatArrayOf(6f * Estilo.densidad, 5f * Estilo.densidad), 0f) }
    private var avisosM19 = 0
    private var avisoM20: String? = null
    private var avisosPegar = 0
    private var avisosGoma = 0

    /**
     * El núcleo cambió la guía (px de pantalla en dp; null = ninguna). Con la tinta rápida de Viwoods se pinta en el
     * bitmap de la capa rápida y se manda solo la tira de la guía, recortada alrededor de los menús; al quitarla, la
     * tira se repone desde el plano y se le vuelve a pintar la tinta que la cruzaba. Sin invalidar la vista.
     */
    private fun mostrarGuia(gx: Double?, gy: Double?) {
        val nx = gx?.let { (it * k).toFloat() }; val ny = gy?.let { (it * k).toFloat() }
        if (avisosM19 < 5 && (nx != null || ny != null)) { avisosM19++; Registro.log("[M19] eje guía: ${if (nx != null) "vertical" else ""} ${if (ny != null) "horizontal" else ""}") }
        if (Estilo.tintaElectronica && AjustesLapiz.guiaMarcas) { if (viwoods) mostrarMarcas(nx, ny); return }
        if (!viwoods) {
            synchronized(candado) { guiaVx = nx; guiaHy = ny }
            invalidate(); return
        }
        val tiras = ArrayList<Rect>()
        synchronized(candado) {
            val c = cPantalla ?: return; val p = planoBmp ?: return
            val m = (2 * k).toInt() + 1
            fun tiraV(x: Float) = Rect(x.toInt() - m, 0, x.toInt() + m + 1, height)
            fun tiraH(y: Float) = Rect(0, y.toInt() - m, width, y.toInt() + m + 1)
            // quitar las que ya no van: se repone el plano y la tinta que pasaba por ahí
            val viejas = ArrayList<Rect>()
            guiaVx?.let { if (it != nx) viejas.add(tiraV(it)) }; guiaHy?.let { if (it != ny) viejas.add(tiraH(it)) }
            for (r in viejas) {
                c.drawBitmap(p, r, r, null)
                c.save(); c.clipRect(r); c.scale(k, k)
                var i = 0
                while (i < nTinta) { pincelRapido.strokeWidth = tinta[i + 4]; c.drawLine(tinta[i], tinta[i + 1], tinta[i + 2], tinta[i + 3], pincelRapido); i += 5 }
                c.restore(); tiras.add(r)
            }
            nx?.let { if (it != guiaVx) { c.drawLine(it, 0f, it, height.toFloat(), pincelGuia); tiras.add(tiraV(it)) } }
            ny?.let { if (it != guiaHy) { c.drawLine(0f, it, width.toFloat(), it, pincelGuia); tiras.add(tiraH(it)) } }
            guiaVx = nx; guiaHy = ny
        }
        val reg = android.graphics.Region()
        for (r in tiras) reg.op(r, android.graphics.Region.Op.UNION)
        for (z in zonasCopia) reg.op(z, android.graphics.Region.Op.DIFFERENCE)
        val it = android.graphics.RegionIterator(reg); val q = Rect(); val trozos = ArrayList<Rect>()
        while (it.next(q)) trozos.add(Rect(q))
        // al soltar se vuelven a mandar con el plano final (reconciliarPanel), ya recortadas alrededor de los menús
        synchronized(candado) { for (r in trozos) enPanel.add(Rect(r)) }
        for (r in trozos) { r.offset(origenX, origenY); if (!enote.pintar(r)) pidioRecuperar(); Medidor.rects++ }
    }

    // ---------- M21 (2.12.2): el eje guía con marcas chicas ----------
    /** Marcas que se ven ahora (px locales): el cuadro del vértice y la rayita de cada guía. Con `candado`. */
    private val marcaV = ArrayList<Rect>(2); private val marcaH = ArrayList<Rect>(2)
    private val pincelMarca = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.STROKE; strokeWidth = 2f * Estilo.densidad; strokeCap = Paint.Cap.SQUARE }
    private var avisosM21 = 0

    /**
     * Como M19, pero sin la línea de lado a lado: un cuadro de 12 dp en el vértice con el que se alinea y una rayita de
     * 16 dp que cruza la guía donde entró el lápiz. Cada marca es un rectángulo chico que sale por la capa rápida como
     * un punto de tinta; al cambiar de guía se repone ese rectángulo desde el plano con la tinta que lo cruza.
     */
    private fun mostrarMarcas(nx: Float?, ny: Float?) {
        val refV = pl.guiaRefV; val refH = pl.guiaRefH; val punta = pl.guiaPunta
        val cambios = ArrayList<Rect>(8)
        synchronized(candado) {
            val c = cPantalla ?: return; val p = planoBmp ?: return
            val vCambio = nx != guiaVx; val hCambio = ny != guiaHy
            fun borrar(l: ArrayList<Rect>) {
                for (r in l) {
                    c.drawBitmap(p, r, r, null)
                    // la tinta del trazo que cruza la marca (solo los segmentos cuya caja la toca)
                    c.save(); c.clipRect(r); c.scale(k, k)
                    val x0 = r.left / k - 4; val y0 = r.top / k - 4; val x1 = r.right / k + 4; val y1 = r.bottom / k + 4
                    var i = 0
                    while (i < nTinta) {
                        val ax = tinta[i]; val ay = tinta[i + 1]; val bx = tinta[i + 2]; val by = tinta[i + 3]
                        if (Math.max(ax, bx) >= x0 && Math.min(ax, bx) <= x1 && Math.max(ay, by) >= y0 && Math.min(ay, by) <= y1) {
                            pincelRapido.strokeWidth = tinta[i + 4]; c.drawLine(ax, ay, bx, by, pincelRapido) }
                        i += 5 }
                    c.restore(); cambios.add(r)
                }
                l.clear()
            }
            val lado = 6 * Estilo.densidad; val raya = 8 * Estilo.densidad; val m = (3 * Estilo.densidad).toInt() + 1
            fun cuadro(x: Float, y: Float, l: ArrayList<Rect>) {
                c.drawRect(x - lado, y - lado, x + lado, y + lado, pincelMarca)
                l.add(Rect((x - lado).toInt() - m, (y - lado).toInt() - m, (x + lado).toInt() + m, (y + lado).toInt() + m))
            }
            if (vCambio) { borrar(marcaV)
                if (nx != null) {
                    refV?.let { cuadro((it.x * k).toFloat(), (it.y * k).toFloat(), marcaV) }
                    val y = (punta.y * k).toFloat(); c.drawLine(nx - raya, y, nx + raya, y, pincelMarca)
                    marcaV.add(Rect((nx - raya).toInt() - m, y.toInt() - m, (nx + raya).toInt() + m, y.toInt() + m))
                }
            }
            if (hCambio) { borrar(marcaH)
                if (ny != null) {
                    refH?.let { cuadro((it.x * k).toFloat(), (it.y * k).toFloat(), marcaH) }
                    val x = (punta.x * k).toFloat(); c.drawLine(x, ny - raya, x, ny + raya, pincelMarca)
                    marcaH.add(Rect(x.toInt() - m, (ny - raya).toInt() - m, x.toInt() + m, (ny + raya).toInt() + m))
                }
            }
            for (r in marcaV) cambios.add(r); for (r in marcaH) cambios.add(r)
            guiaVx = nx; guiaHy = ny
        }
        if (avisosM21 < 5 && (nx != null || ny != null)) { avisosM21++; Registro.log("[M21] marcas de guía: ${cambios.size} rect chicos") }
        // cada rect por separado (nunca la caja de todos), sin tocar los menús
        for (r0 in cambios) {
            val r = Rect(r0); if (!r.intersect(0, 0, width, height)) continue
            if (zonasCopia.any { Rect.intersects(it, r) }) continue
            synchronized(candado) { enPanel.add(Rect(r)) }
            r.offset(origenX, origenY); if (!enote.pintar(r)) pidioRecuperar(); Medidor.rects++
        }
    }


    // ---------- 2.13.1: «Medir rendimiento» ----------
    /**
     * Prueba que mide en la propia Viwoods lo que el análisis del 2026-12-10 estimó con el registro: cuánto tarda pintar
     * el plano completo (lo que pasa al tocar y en cada cuadro de arrastre), el tramado en uno y en todos los núcleos,
     * si avisarle a Android solo de un rectángulo cambia algo (teoría R6) y cuánto cuesta la capa rápida según el área.
     * No cambia el plano: lo vuelve a pintar igual. Tarda ~10 s. Cada renglón va también al registro con [Medir].
     */
    fun medir(alAvance: (String) -> Unit, alFin: (String) -> Unit) {
        val b = planoBmp ?: run { alFin("El plano todavía no está listo."); return }
        val out = StringBuilder()
        fun linea(t: String) { out.append(t).append('\n'); Registro.log("[Medir] $t") }
        fun med(a: List<Double>): Double = a.sorted()[a.size / 2]
        fun f(v: Double) = "%.1f".format(v)
        val pasos = ArrayList<() -> Long>() // cada paso devuelve cuánto esperar antes del siguiente (ms)
        val version = try { context.packageManager.getPackageInfo(context.packageName, 0).versionName } catch (_: Exception) { "" }
        linea("Prueba de rendimiento · Trazario $version · ${b.width}×${b.height} px · ${trazario.core.Trama.nucleos} núcleos · " +
            "${pl.shapes.size} trazos, ${pl.elems.size} elementos · tinta ${if (viwoods) "rápida de Viwoods" else "normal"}")

        // 1) pintar el plano completo, con y sin tramado
        val conTrama = ArrayList<Double>(); val sinTrama = ArrayList<Double>()
        pasos.add { alAvance("Pintando el plano completo…"); repeat(6) { val t = System.nanoTime(); pl.render(); conTrama.add((System.nanoTime() - t) / 1e6) }; 150 }
        var gris: IntArray? = null
        pasos.add {
            val bn = AjustesLapiz.blancoNegro; AjustesLapiz.blancoNegro = false
            try { repeat(6) { val t = System.nanoTime(); pl.render(); sinTrama.add((System.nanoTime() - t) / 1e6) }
                gris = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
            } finally { AjustesLapiz.blancoNegro = bn }
            pl.render(); 150 }
        pasos.add {
            val c = med(conTrama); val s0 = med(sinTrama)
            linea("1) Pintar el plano completo (pasa al tocar, al soltar sin zonas y en CADA cuadro al arrastrar):")
            linea("   con blanco y negro ${f(c)} ms (máx ${f(conTrama.max())}) · sin tramar ${f(s0)} ms")
            linea("   → arrastrar hoy da unos ${"%.0f".format(1000 / Math.max(1.0, c))} cuadros por segundo")
            0 }

        // 2) tramado: un núcleo contra todos (mismos píxeles)
        val uno = ArrayList<Double>(); val todos = ArrayList<Double>()
        pasos.add { alAvance("Tramando en uno y en todos los núcleos…")
            val g = gris
            if (g != null) repeat(5) {
                val a = g.copyOf(); var t = System.nanoTime(); trazario.core.Trama.renglones(a, b.width, 0, 0, 0, b.height); uno.add((System.nanoTime() - t) / 1e6)
                val c = g.copyOf(); t = System.nanoTime(); trazario.core.Trama.paralelo(c, b.width, b.height, 0, 0); todos.add((System.nanoTime() - t) / 1e6)
                if (!a.contentEquals(c)) linea("   ¡OJO! el tramado en varios núcleos dio otros píxeles")
            }
            if (uno.isNotEmpty()) {
                linea("2) Tramar la pantalla completa: 1 núcleo ${f(med(uno))} ms · ${trazario.core.Trama.nucleos} núcleos ${f(med(todos))} ms (${"%.1f".format(med(uno) / Math.max(.1, med(todos)))} veces más rápido) · ahora se usa: ${if (AjustesLapiz.tramaNucleos) "todos" else "uno"}")
            }
            100 }

        // 2b) M24: copiar el bitmap píxel por píxel (getPixels/setPixels) contra de un jalón (memoria cruda)
        val lento = ArrayList<Double>(); val rapido = ArrayList<Double>()
        pasos.add { alAvance("Copiando la pantalla: píxel por píxel contra de un jalón…")
            val g = gris
            if (g != null) {
                val px = IntArray(b.width * b.height); val ib = java.nio.IntBuffer.wrap(px)
                repeat(5) {
                    var t = System.nanoTime(); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height); b.setPixels(px, 0, b.width, 0, 0, b.width, b.height); lento.add((System.nanoTime() - t) / 1e6)
                    t = System.nanoTime(); ib.rewind(); b.copyPixelsToBuffer(ib); ib.rewind(); b.copyPixelsFromBuffer(ib); rapido.add((System.nanoTime() - t) / 1e6)
                }
                // el mismo dibujo: tramar en crudo y comparar con el tramado normal
                val normal = g.copyOf(); trazario.core.Trama.paralelo(normal, b.width, b.height, 0, 0)
                val c = IntArray(g.size) { trazario.core.Trama.cambiarRojoAzul(g[it]) }; trazario.core.Trama.paralelo(c, b.width, b.height, 0, 0, crudo = true)
                var iguales = true; for (i in c.indices) if (trazario.core.Trama.cambiarRojoAzul(c[i]) != normal[i]) { iguales = false; break }
                linea("2b) Copiar la pantalla (M24): píxel por píxel ${f(med(lento))} ms · de un jalón ${f(med(rapido))} ms · mismo dibujo: ${if (iguales) "sí" else "¡NO!"} · ahora se usa: ${if (AjustesLapiz.copiaRapida) "de un jalón" else "píxel por píxel"}")
            }
            gris = null
            pl.render(); 100 }

        // 3) teoría R6: avisar a Android de toda la vista o solo de un rectángulo
        val ventana = (context as? android.app.Activity)?.window
        val completa = ArrayList<DoubleArray>(); val rect = ArrayList<DoubleArray>(); var fase = 0
        val oyente = android.view.Window.OnFrameMetricsAvailableListener { _, m, _ ->
            val fila = doubleArrayOf(m.getMetric(android.view.FrameMetrics.DRAW_DURATION) / 1e6, m.getMetric(android.view.FrameMetrics.SWAP_BUFFERS_DURATION) / 1e6,
                m.getMetric(android.view.FrameMetrics.TOTAL_DURATION) / 1e6)
            if (fase == 1) completa.add(fila) else if (fase == 2) rect.add(fila)
        }
        pasos.add { alAvance("Avisando a Android: toda la vista contra un rectángulo…")
            if (ventana != null) ventana.addOnFrameMetricsAvailableListener(oyente, h); fase = 1; 200 }
        repeat(8) { pasos.add { invalidate(); 180 } }
        pasos.add { fase = 2; 200 }
        repeat(8) { pasos.add { invalidate(width / 2 - 150, height / 2 - 150, width / 2 + 150, height / 2 + 150); 180 } }
        pasos.add {
            fase = 0; try { ventana?.removeOnFrameMetricsAvailableListener(oyente) } catch (_: Exception) {}
            fun r(l: List<DoubleArray>) = if (l.isEmpty()) "sin datos" else "dibujo ${f(med(l.map { it[0] }))} ms, entrega ${f(med(l.map { it[1] }))} ms, total ${f(med(l.map { it[2] }))} ms (${l.size} cuadros)"
            linea("3) Teoría R6, avisar a Android: toda la vista → ${r(completa)}")
            linea("   solo un rectángulo de 300×300 px → ${r(rect)}")
            if (completa.size >= 3 && rect.size >= 3) {
                val a = med(completa.map { it[2] }); val c = med(rect.map { it[2] })
                linea("   → ${if (c < a * .7) "SÍ ayuda: el rectángulo tarda ${"%.0f".format(100 - c * 100 / a)} % menos" else "NO cambia lo suficiente: la teoría no se sostiene en esta tableta"} (solo mide a Android; la tinta física se mide con video en cámara lenta)")
            }
            0 }

        // 4) capa rápida: costo por área (por qué el eje guía de lado a lado frenaba)
        if (viwoods) {
            val tam = listOf("24×24 px" to Rect(0, 0, 24, 24), "300×300 px" to Rect(0, 0, 300, 300), "franja 24 px × todo el alto" to Rect(0, 0, 24, height))
            val tiempos = tam.map { ArrayList<Double>() }
            pasos.add { alAvance("Midiendo la capa rápida por tamaño…"); leerOrigen(); zonasCopia = zonasExcluidas(); 100 }
            for ((i, par) in tam.withIndex()) repeat(5) { pasos.add {
                // en un lugar sin menús: se manda el mismo plano que ya se ve, así que no cambia nada en pantalla
                val r = Rect(par.second); val dx = width / 2; r.offset(dx, if (r.height() >= height) 0 else (height * .7).toInt())
                val reg = android.graphics.Region(r); for (z in zonasCopia) reg.op(z, android.graphics.Region.Op.DIFFERENCE)
                val it = android.graphics.RegionIterator(reg); val q = Rect(); var t = 0L
                while (it.next(q)) { val rr = Rect(q); rr.offset(origenX, origenY); val t0 = System.nanoTime(); enote.pintar(rr); t += System.nanoTime() - t0 }
                tiempos[i].add(t / 1e6); 150 } }
            pasos.add {
                linea("4) Capa rápida (lo que tarda en aceptar cada envío): " + tam.indices.joinToString(" · ") { "${tam[it].first} ${f(med(tiempos[it]))} ms" })
                0 }
        }

        // 5) uso real
        pasos.add {
            linea("5) Uso real desde que abriste la app:")
            for (l in Medidor.resumenUso().split('\n')) linea(l)
            0 }

        // 6) M25: un cuadro de arrastre por zonas contra uno completo (con lo elegido, como al mover un vértice)
        val completoM25 = ArrayList<Double>(); val zonaM25 = ArrayList<Double>()
        if (viwoods) pasos.add { alAvance("Midiendo un cuadro de arrastre por zonas…")
            synchronized(candado) {
                val z = listOf(Rect(width / 2 - 150, height / 2 - 150, width / 2 + 150, height / 2 + 150), Rect(width / 4, height / 3, width / 4 + 400, height / 3 + 60))
                repeat(5) {
                    var t = System.nanoTime(); tramar(null); cPantalla?.drawBitmap(b, 0f, 0f, null); completoM25.add((System.nanoTime() - t) / 1e6)
                    t = System.nanoTime(); tramar(z); for (r in z) cPantalla?.drawBitmap(b, r, r, null); zonaM25.add((System.nanoTime() - t) / 1e6)
                }
            }
            linea("6) Arrastrar y elegir por zonas (M25, ${if (AjustesLapiz.zonasArrastre) "prendida" else "apagada"}): tramar y copiar toda la pantalla ${f(med(completoM25))} ms · " +
                "dos zonas típicas (300×300 y 400×60 px) ${f(med(zonaM25))} ms, sin contar el dibujo")
            Vigia.resumenSesion(context)?.let { linea("7) Batería y procesador desde que se abrió la app: $it") }
            pl.render(); 100 }

        fun correr(i: Int) {
            if (i >= pasos.size) { alFin(out.toString()); return }
            val espera = try { pasos[i]() } catch (t: Throwable) { linea("   (este paso falló: $t)"); 0L }
            h.postDelayed({ correr(i + 1) }, espera)
        }
        correr(0)
    }

    /** Con `candado`. */
    private fun agregarTinta(x0: Float, y0: Float, x1: Float, y1: Float, w: Float) {
        if (nTinta + 5 > tinta.size) tinta = tinta.copyOf(tinta.size * 2)
        tinta[nTinta++] = x0; tinta[nTinta++] = y0; tinta[nTinta++] = x1; tinta[nTinta++] = y1; tinta[nTinta++] = w
    }

    private val rSeg = Rect()
    /**
     * Pinta un segmento (px locales; grosor en dp) en `pantalla` y lo manda al panel. Se llama desde el hilo del
     * digitalizador o desde el de la interfaz; nunca toca la vista de Android.
     */
    private fun pintarRapido(x0: Float, y0: Float, x1: Float, y1: Float, w: Float) {
        synchronized(candado) {
            val c = cPantalla ?: return
            pincelRapido.strokeWidth = w * k; c.drawLine(x0, y0, x1, y1, pincelRapido)
            agregarTinta(x0 / k, y0 / k, x1 / k, y1 / k, w)
            val m = w * k / 2 + 2
            rSeg.set((Math.min(x0, x1) - m).toInt(), (Math.min(y0, y1) - m).toInt(), (Math.max(x0, x1) + m).toInt() + 1, (Math.max(y0, y1) + m).toInt() + 1)
            refrescarPanel(rSeg)
        }
    }

    // ---------- panel de Viwoods ----------
    private val lote = Rect(); private var enLote = 0
    private val pos = IntArray(2)
    @Volatile private var origenX = 0
    @Volatile private var origenY = 0

    private fun leerOrigen() { getLocationOnScreen(pos); origenX = pos[0]; origenY = pos[1] }

    /**
     * Manda al panel un rectángulo del trazo (px locales), en lotes de 2. Nunca la pantalla completa, y nunca un
     * rectángulo que toque un control flotante: ahí el bitmap no tiene los menús y los taparía. Con `candado`.
     */
    private fun refrescarPanel(r: Rect) {
        if (!viwoods) return
        val q = Rect(r)
        if (!q.intersect(0, 0, width, height)) return
        if (enLote == 0) lote.set(q) else lote.union(q)
        enLote++
        if (enLote < (if (AjustesLapiz.puntoAPunto) 1 else 2)) return
        vaciarLote()
    }

    /** Con `candado`. */
    private fun vaciarLote() {
        if (enLote == 0) return
        enLote = 0
        val q = Rect(lote)
        for (z in zonasCopia) if (Rect.intersects(z, q)) { Medidor.omitidos++; return }
        enPanel.add(Rect(q))
        q.offset(origenX, origenY)
        if (!enote.pintar(q)) pidioRecuperar()
        Medidor.rects++
        val d = ultimoDigNs; if (d != 0L) Medidor.panel(System.nanoTime() - d)
    }

    // ---------- M9: recuperación de la tinta rápida ----------
    private var recuperaciones = 0
    private val recuperarAhora = Runnable { recuperarTinta() }
    /** renderWriting falló 5 veces seguidas: se reinicia la tinta rápida en el hilo de la interfaz. */
    private fun pidioRecuperar() {
        if (AjustesLapiz.recuperar && enote.fallasPintar >= 5) { h.removeCallbacks(recuperarAhora); h.post(recuperarAhora) }
    }
    private fun recuperarTinta() {
        if (!viwoods || enote.fallasPintar < 5) return
        if (pl.punteros > 0 || estadoNativo != null) { h.postDelayed(recuperarAhora, 300); return }
        recuperaciones++
        if (recuperaciones > 3) {
            Registro.log("[M9] la tinta rápida falló otra vez tras 3 reinicios: queda la normal de Android")
            detenerTinta(); estadoTinta = "Normal de Android (la tinta rápida dejó de responder)"; invalidate(); return
        }
        Registro.log("[M9] renderWriting falló ${enote.fallasPintar} veces seguidas: reinicio $recuperaciones de la tinta rápida")
        detenerTinta(); iniciarTinta(); invalidate()
    }

    /** Rectángulos que la capa rápida mostró con tinta provisional en este trazo (px locales). Con `candado`. */
    private val enPanel = ArrayList<Rect>()

    /**
     * Al soltar: la capa rápida de Viwoods conserva en el panel la tinta provisional hasta que se le manda otra cosa
     * (Android no la borra, porque para él esos píxeles no cambiaron). Se le manda el plano final, solo en los
     * rectángulos que tuvieron tinta, juntando los vecinos mientras la unión no toque ningún menú.
     */
    private fun reconciliarPanel() {
        val lista: MutableList<Rect>
        synchronized(candado) { lista = ArrayList(enPanel); enPanel.clear() }
        if (!viwoods || lista.isEmpty()) { pl.zonaCambio = null; return }
        val zonas = zonasCopia
        // El truco para que el muro y sus cotas salgan al instante: además de los rects con tinta, se manda por la
        // capa rápida la zona donde cambió el plano (el muro con su grosor, las uniones y las cotas), recortada
        // alrededor de los menús. El refresco normal de Android llega después y deja los grises finos.
        pl.zonaCambio?.let { z0 ->
            // M13: las zonas que cambiaron por separado (no la caja de todas)
            val Z = if (AjustesLapiz.porZonas && pl.zonasCambio.isNotEmpty()) pl.zonasCambio else listOf(z0)
            val reg = android.graphics.Region()
            for (z in Z) { val r = Rect((z[0] * k).toInt(), (z[1] * k).toInt(), (z[2] * k).toInt() + 1, (z[3] * k).toInt() + 1)
                if (r.intersect(0, 0, width, height)) reg.op(r, android.graphics.Region.Op.UNION) }
            for (zz in zonas) reg.op(zz, android.graphics.Region.Op.DIFFERENCE)
            val it = android.graphics.RegionIterator(reg); val q = Rect()
            while (it.next(q)) lista.add(Rect(q))
        }
        pl.zonaCambio = null
        var act: Rect? = null
        fun mandar(r: Rect) { val q = Rect(r); q.offset(origenX, origenY); if (!enote.pintar(q)) pidioRecuperar(); Medidor.rects++ }
        for (r in lista) {
            val a = act
            if (a == null) { act = Rect(r); continue }
            val u = Rect(a); u.union(r)
            if (zonas.none { Rect.intersects(it, u) }) act = u else { mandar(a); act = Rect(r) }
        }
        act?.let { mandar(it) }
    }

    fun iniciarTinta() {
        viwoods = false; entradaNativa = false
        val b = pantallaBmp ?: return
        if (!permitirViwoods) { estadoTinta = "Normal de Android"; return }
        if (!enote.disponible()) { estadoTinta = "Normal de Android (esta tableta no tiene la tinta rápida de Viwoods)"; return }
        leerOrigen(); zonasCopia = zonasExcluidas()
        val orient = resources.configuration.orientation
        synchronized(candado) { planoBmp?.let { p -> cPantalla?.drawBitmap(p, 0f, 0f, null) } }
        if (!enote.configurar(b, orient, origenX, origenY)) { enote.liberar(); estadoTinta = "Normal de Android (no se pudo configurar la tinta rápida)"; Registro.log("Viwoods: configurar falló"); return }
        entradaNativa = enote.escuchar { x, y, p, _, herr, acc, _, bs -> digitalizador(x, y, p, herr, acc, bs) }
        enote.habilitar(true)
        viwoods = true
        if (!huellaHecha) { huellaHecha = true; Registro.log("[M9] ${Huella.texto(enote)}") }
        modoAppListo = AjustesLapiz.modoPorApp && enote.habilitarModoApp(context.packageName)
        if (AjustesLapiz.modoPorApp) Registro.log("[M2] modo por app: ${if (modoAppListo) "sí" else "no (setAppModeAbility falló, se usa el global)"}")
        // M17: el panel arranca en GL16 una sola vez (por si 2.7 lo dejó en FAST para esta app; la limpieza GC de M7
        // también termina en GL16). Es al abrir la hoja, nunca con el lápiz.
        if (comoNativas()) {
            if (fijarModo(3)) modoPanel = 3
            if (!metodosRegistrados) { metodosRegistrados = true; Registro.log("[M17] como las apps nativas: el panel queda en GL16. ENote: ${enote.metodos()}") }
        }
        // M7: la hoja se abre (o se vuelve a ella) con una limpieza profunda cuando el plano ya está pintado
        h.removeCallbacks(gcAlIniciar); h.postDelayed(gcAlIniciar, 450)
        estadoTinta = if (entradaNativa) "Rápida de Viwoods" else "Rápida de Viwoods (solo pantalla)"
        Registro.log("Viwoods iniciada: entradaNativa=$entradaNativa origen=($origenX,$origenY) tamaño=${b.width}x${b.height}")
    }

    private val gcAlIniciar = Runnable { limpiezaProfunda("abrir la hoja") }
    private var metodosRegistrados = false

    fun detenerTinta() {
        h.removeCallbacks(invalidarTarde); h.removeCallbacks(gcAlIniciar); h.removeCallbacks(finGC)
        if (viwoods) { if (modoPanel == 4 || modoPanel == 17) fijarModo(3); modoPanel = 0; enote.liberar(); Registro.log("Viwoods detenida") }
        viwoods = false; entradaNativa = false; estadoNativo = null; dibujaDirecto = false; synchronized(candado) { trazoDigital = false }; candidato = false
        synchronized(candado) { enLote = 0 }
    }

    /** Cambió algo en Ajustes → Lápiz y pantalla: lo que se lee al vuelo no necesita nada; el modo por app sí. */
    /** Los ajustes del lápiz que vive en el núcleo (M13, M15 y los vértices con el lápiz). */
    private fun aplicarAjustesNucleo() {
        pl.pinturaParcial = AjustesLapiz.porZonas; pl.zonasM25 = AjustesLapiz.zonasArrastre; pl.guardarTrazos = AjustesLapiz.guardarTrazos; pl.ejeGuia = AjustesLapiz.ejeGuia
        // M20: en tinta electrónica, nada de guía durante el trazo (el camino del lápiz queda como en 2.8.1)
        // M21: con marcas chicas sí se calcula (las marcas cuestan lo que un punto de tinta)
        val marcas = Estilo.tintaElectronica && AjustesLapiz.guiaMarcas
        pl.guiaEnVivo = marcas || !(AjustesLapiz.guiaSinPintar && Estilo.tintaElectronica)
        val modo = if (marcas) "marcas chicas [M21]" else if (pl.guiaEnVivo) "línea completa (M20 apagada)" else "sin pintar; solo se pega al soltar [M20]"
        if (pl.ejeGuia && avisoM20 != modo) { avisoM20 = modo; Registro.log("[M20/M21] guía al trazar: $modo") }
        trazario.core.Cuartos.guardarCentros = AjustesLapiz.guardarTrazos; pl.lapizVertices = AjustesLapiz.lapizVertices
    }

    fun ajustesLapizCambiados() {
        aplicarAjustesNucleo()
        // M11/M12: repintar para tramar o destramar ya, y volver a GL16 si se apagó el modo rápido fijo
        if (viwoods) { pl.render(); if (!quedarseRapido() && modoPanel == 4) calidadPronto() }
        if (viwoods && AjustesLapiz.modoPorApp && !modoAppListo) {
            modoAppListo = enote.habilitarModoApp(context.packageName)
            Registro.log("[M2] modo por app al encenderlo: ${if (modoAppListo) "sí" else "no"}")
        }
    }

    // ---------- M6: limpiar la capa rápida ----------
    /**
     * La capa rápida de Viwoods se compone ENCIMA de las vistas de Android y es de todo el sistema: si se suelta con el
     * plano puesto, puede quedar el plano encima de Libretas, de la cortina de avisos o de otra app. Antes de soltarla
     * se le manda un cuadro transparente de toda la vista (como blankPanelForFullScreenUi de ForestNote).
     */
    fun limpiarCapa(motivo: String) {
        if (!viwoods || !AjustesLapiz.limpiarCapa || width <= 0 || height <= 0) return
        try {
            val vacio = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            enote.configurar(vacio, resources.configuration.orientation, origenX, origenY)
            val ok = enote.pintar(Rect(origenX, origenY, origenX + width, origenY + height))
            Registro.log("[M6] capa rápida limpiada ($motivo)${if (ok) "" else ": renderWriting falló"}")
        } catch (t: Throwable) { Registro.log("[M6] limpiar la capa falló ($motivo): $t") }
    }

    /** La tinta rápida se detuvo porque la ventana perdió el foco (cortina, diálogo del sistema, otra ventana). */
    private var suspendidaPorFoco = false
    override fun onWindowFocusChanged(foco: Boolean) {
        super.onWindowFocusChanged(foco)
        if (!AjustesLapiz.limpiarCapa) return
        if (!foco) {
            if (!viwoods) return
            if (estadoNativo == "dibuja") { Registro.log("[M6] trazo abierto al perder el foco: se descarta"); cancelarNativo() }
            limpiarCapa("perdió el foco"); detenerTinta(); suspendidaPorFoco = true
            Registro.log("[M6] tinta rápida en pausa: la ventana perdió el foco")
        } else if (suspendidaPorFoco) {
            suspendidaPorFoco = false
            if (!viwoods && listo && isAttachedToWindow) { iniciarTinta(); Registro.log("[M6] tinta rápida de vuelta: la ventana recuperó el foco") }
        }
    }

    // ---------- entrada directa del digitalizador (Viwoods) ----------
    /**
     * Hilo del digitalizador: filtra picos, guarda los puntos y pinta la tinta provisional al instante (cuando el hilo
     * de la interfaz ya confirmó el trazo). El hilo de la interfaz toma los puntos guardados y se los pasa al núcleo.
     *
     * Toques fantasma (el lápiz en el aire dibujaba, incluso tras cerrar la app): el digitalizador manda HOVER_MOVE
     * en el aire y al escribir, y solo la presión los distingue; si esa presión se queda pegada, todo es trazo.
     * Por eso un trazo rápido no dibuja nada hasta que Android confirma que el lápiz tocó la pantalla (su ACTION_DOWN
     * del lápiz, unos milisegundos después). Los puntos de esa espera se pintan de golpe al confirmar. Si Android dice
     * que el lápiz está en el aire (onHoverEvent), el trazo se descarta o se cierra. Si este equipo no manda eventos
     * del lápiz a Android, se confirma solo tras 250 ms sin señales de aire.
     */
    private val filtro = FiltroPicos()
    @Volatile private var trazoDigital = false
    /** El hilo de la interfaz confirmó que el trazo en curso dibuja: el digitalizador pinta la tinta él mismo. */
    @Volatile private var dibujaDirecto = false
    /** Puntos filtrados del trazo en curso (px locales y presión 0–1), y hasta dónde ya se pintaron. Con `candado`. */
    private var dig = FloatArray(3 * 512); private var nDig = 0; private var pintadoDig = 0
    private var conPresion = 0
    private var sinPresion = 0
    @Volatile private var inicioDigitalMs = 0L
    private val avancePendiente = java.util.concurrent.atomic.AtomicBoolean(false)

    private fun digitalizador(rx: Int, ry: Int, presion: Int, herr: Int, accion0: Int, botones: Int) {
        if (!viwoods || !entradaNativa) return
        val t = System.nanoTime()
        lapizVistoMs = android.os.SystemClock.uptimeMillis(); Vigia.uso()
        var accion = accion0
        when (accion) {
            MotionEvent.ACTION_HOVER_MOVE -> {
                if (!trazoDigital) {
                    if (!AjustesLapiz.presionFirme) {
                        // como en 2.1: 2 lecturas seguidas sobre el umbral bastan
                        if (presion <= AjustesLapiz.umbralActivo) { conPresion = 0; return }
                        if (++conPresion < 2) return
                        accion = MotionEvent.ACTION_DOWN
                    } else if (!candidatoDigital(rx, ry, presion)) return
                    else accion = MotionEvent.ACTION_DOWN
                } else {
                    // sin presión: no se dibuja; 10 seguidos terminan el trazo aunque no llegue ACTION_UP
                    if (presion <= 0) { if (++sinPresion >= 10) soltarDigital(rx, ry, herr, botones, t); return }
                    sinPresion = 0; accion = MotionEvent.ACTION_MOVE
                }
            }
            // como en 1.2: entrar o salir del aire no corta un trazo (cortarlo dejaba la tinta a medias)
            MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_EXIT -> { if (!trazoDigital) conPresion = 0; return }
            // M18 (2.8.1): el «bajó el lápiz» del digitalizador también pasa por la presión firme (M10). Antes empezaba el
            // trazo al instante aunque trajera presión 0, y el ruido del lápiz que se acerca dejaba un punto o un trazo
            // fantasma. Ahora solo se toma como una lectura más: el trazo empieza cuando la presión se sostiene.
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> if (!trazoDigital && AjustesLapiz.presionFirme && AjustesLapiz.soloPresion) {
                if (accion == MotionEvent.ACTION_DOWN) { bajadasM18++; if (avisosM18 < 10) { avisosM18++; Registro.log("[M18] bajada del lápiz con presión $presion: espera presión firme") } }
                if (!candidatoDigital(rx, ry, presion)) return
                accion = MotionEvent.ACTION_DOWN
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (!trazoDigital && candidato && AjustesLapiz.soloPresion) { descartarCandidato("se levantó antes de la presión firme"); return }
        }
        val lx = (rx - origenX).toFloat(); val ly = (ry - origenY).toFloat()
        when (accion) {
            MotionEvent.ACTION_DOWN -> {
                if (trazoDigital) return
                synchronized(candado) {
                    trazoDigital = true; dibujaDirecto = false
                    // con presión firme (M10) los puntos de la espera ya están guardados: el trazo empieza donde tocó
                    if (!candidato) { nDig = 0; pintadoDig = 0; agregarDig(lx, ly, presion); filtro.reiniciar(lx, ly) }
                    candidato = false
                }
                sinPresion = 0; inicioDigitalMs = android.os.SystemClock.uptimeMillis()
                h.post { nativoInicio(rx, ry, presion, herr, botones, t) }
            }
            MotionEvent.ACTION_MOVE -> {
                ultimoDigNs = t
                synchronized(candado) { if (!trazoDigital) return; for (q in filtro.pasar(lx, ly)) agregarDig(q[0], q[1], presion); if (dibujaDirecto) pintarDig() }
                if (avancePendiente.compareAndSet(false, true)) h.post { avancePendiente.set(false); nativoAvanzar(t) }
            }
            MotionEvent.ACTION_UP -> soltarDigital(rx, ry, herr, botones, t)
            MotionEvent.ACTION_CANCEL -> {
                // M3: un CANCEL del digitalizador no confirma el trazo (antes se reconocía como si se hubiera soltado)
                if (AjustesLapiz.cancelarGesto && trazoDigital) { cancelDigital = true; Registro.log("[M3] el digitalizador canceló el trazo") }
                soltarDigital(rx, ry, herr, botones, t)
            }
        }
    }

    // ---------- M10: presión firme (puntos fantasma al acercar el lápiz) ----------
    /**
     * Rafael (2.1): al acercar el lápiz salía un punto que desaparecía y el plano parpadeaba. Es un trazo de presión
     * breve en el aire: con 2 lecturas sobre el umbral la app ya lo daba por toque, lo pintaba, y al soltar volvía a
     * dibujar la pantalla y cambiaba de modo (el parpadeo). Ahora la presión tiene que sostenerse 3 lecturas y
     * [AjustesLapiz.FIRME_MS] ms; mientras tanto los puntos se guardan sin pintar, y al confirmarse el trazo empieza
     * donde tocó (no se pierde el arranque, solo se ve unos ms después). Si la presión se cae antes, se descarta
     * sin pintar ni avisar a la interfaz: no hay punto ni repintado.
     */
    private var candidato = false
    private var candT0 = 0L; private var candUlt = 0L; private var candN = 0; private var candCeros = 0; private var candPmax = 0
    private var fantasmasEvitados = 0; private var firmesRegistrados = 0
    /** M18: bajadas del digitalizador que esperaron la presión firme (para el registro). */
    private var bajadasM18 = 0; private var avisosM18 = 0

    /** Hilo del digitalizador, sin trazo abierto. Devuelve true cuando la presión ya es firme. */
    private fun candidatoDigital(rx: Int, ry: Int, presion: Int): Boolean {
        val ahora = android.os.SystemClock.uptimeMillis()
        // una espera vieja (el lápiz se fue sin que la presión bajara) no se junta con la nueva
        if (candidato && ahora - candUlt > 60) descartarCandidato("se interrumpió")
        candUlt = ahora
        if (presion <= AjustesLapiz.umbralActivo) {
            // una o dos lecturas bajas sueltas no cortan un toque real; tres seguidas sí
            if (candidato && ++candCeros >= 3) descartarCandidato("la presión se cayó")
            return false
        }
        val lx = (rx - origenX).toFloat(); val ly = (ry - origenY).toFloat()
        if (!candidato) {
            candidato = true; candT0 = ahora; candN = 0; candPmax = 0
            synchronized(candado) { nDig = 0; pintadoDig = 0; filtro.reiniciar(lx, ly); agregarDig(lx, ly, presion) }
        } else synchronized(candado) { for (q in filtro.pasar(lx, ly)) agregarDig(q[0], q[1], presion) }
        candCeros = 0; candN++; if (presion > candPmax) candPmax = presion
        val dur = ahora - candT0
        if (candN < 3 || dur < AjustesLapiz.firmeMs) return false
        if (firmesRegistrados < 10) { firmesRegistrados++; Registro.log("[M10] trazo confirmado tras $dur ms ($candN lecturas, presión máx $candPmax)") }
        return true
    }

    private fun descartarCandidato(motivo: String) {
        if (!candidato) return
        val dur = android.os.SystemClock.uptimeMillis() - candT0
        candidato = false
        synchronized(candado) { nDig = 0; pintadoDig = 0 }
        Medidor.fantasmas++
        if (fantasmasEvitados++ < 40) Registro.log("[M10] punto fantasma evitado ($motivo): $candN lecturas en $dur ms, presión máx $candPmax")
    }

    /** M4: último evento del lápiz (en el aire o apoyado), de Viwoods o de Android (uptime ms). */
    @Volatile private var lapizVistoMs = 0L
    /** M3: el trazo del digitalizador terminó con CANCEL. */
    @Volatile private var cancelDigital = false
    /** Hora (nanoTime) del último punto del digitalizador, para medir hasta renderWriting. */
    @Volatile private var ultimoDigNs = 0L

    /** Termina el trazo del digitalizador (desde su hilo o, como red de seguridad, desde el de la interfaz). */
    private fun soltarDigital(rx: Int, ry: Int, herr: Int, botones: Int, t: Long) {
        synchronized(candado) {
            if (!trazoDigital) return
            trazoDigital = false; conPresion = 0; sinPresion = 0
            val ult = if (nDig >= 3) dig[nDig - 1] else .5f
            for (q in filtro.soltar()) { if (nDig + 3 > dig.size) dig = dig.copyOf(dig.size * 2); dig[nDig++] = q[0]; dig[nDig++] = q[1]; dig[nDig++] = ult }
            if (dibujaDirecto) { pintarDig(); vaciarLote() }
        }
        val cancelado = cancelDigital; cancelDigital = false
        h.post { nativoFin(t, cancelado) }
    }

    /** Con `candado`. */
    private fun agregarDig(x: Float, y: Float, p: Int) {
        if (nDig + 3 > dig.size) dig = dig.copyOf(dig.size * 2)
        dig[nDig++] = x; dig[nDig++] = y; dig[nDig++] = presionDe(p).toFloat()
    }

    /** Pinta lo que falte del trazo del digitalizador. Con `candado`. */
    private fun pintarDig() {
        if (pintadoDig == 0) pintadoDig = 3
        while (pintadoDig + 3 <= nDig) {
            val i = pintadoDig
            pintarRapido(dig[i - 3], dig[i - 2], dig[i], dig[i + 1], anchoTinta(dig[i + 2].toDouble()))
            pintadoDig += 3
        }
    }

    // --- hilo de la interfaz ---
    /** Estado del trazo rápido: null (ninguno), "espera" (falta que Android confirme), "dibuja", "ignorado". */
    private var estadoNativo: String? = null
    private var finPendiente = false
    private var alimentado = 0
    private var nativoHerr = 0; private var nativoBotones = 0
    private var gomaTemporal: String? = null
    private var eventosNativos = 0
    private var duenoLapiz: String? = null // "nativo" o "android" durante un trazo con el lápiz
    /** Último aviso de Android de lápiz en el aire y de lápiz apoyado (uptime ms). */
    private var aireAndroidMs = 0L
    private var toqueAndroidMs = 0L
    /** Este equipo no manda a Android los eventos del lápiz: no se espera su confirmación. */
    private var androidMudo = false
    private val confirmarTarde = Runnable { esperaVencida() }
    private val nativoActivo: Boolean get() = estadoNativo != null

    private fun nativoInicio(rx: Int, ry: Int, presion: Int, herr: Int, botones: Int, t: Long) {
        if (!viwoods || !entradaNativa) return
        if (eventosNativos++ < 6) Registro.log("Nativo inicio x=$rx y=$ry p=$presion herr=$herr")
        nativoProbado = true
        Medidor.retraso(System.nanoTime() - t)
        if (estadoNativo != null) return
        finPendiente = false; alimentado = 0; nativoHerr = herr; nativoBotones = botones
        if (duenoLapiz == "android") { estadoNativo = "ignorado"; return }
        leerOrigen(); zonasCopia = zonasExcluidas()
        val lx = rx - origenX; val ly = ry - origenY
        if (lx < 0 || ly < 0 || lx >= width || ly >= height || zonasCopia.any { it.contains(lx, ly) }) { estadoNativo = "ignorado"; return }
        // 1.6: se confirma al instante, como en 1.2. Esperar a Android (1.3–1.5) cortaba los trazos en la Viwoods,
        // porque ahí Android ve el lápiz apoyado como "en el aire con presión". El umbral de presión del
        // digitalizador (UMBRAL_PRESION, 2 eventos) es la defensa contra los toques fantasma.
        estadoNativo = "espera"
        confirmar()
    }

    /** Android confirmó el lápiz apoyado (o no hay forma de saberlo): empieza el trazo en el núcleo. */
    private fun confirmar() {
        if (estadoNativo != "espera") return
        h.removeCallbacks(confirmarTarde)
        estadoNativo = "dibuja"; duenoLapiz = "nativo"
        Medidor.inicioTrazo()
        empezarEscritura()
        botonAireDesde = 0L
        val acc = accionLapiz(nativoHerr, nativoBotones, "digitalizador")
        if (acc == "borrador" && pl.tool != "erase") { gomaTemporal = pl.tool; pl.tool = "erase" }
        val x0: Float; val y0: Float; val p0: Float
        synchronized(candado) { x0 = dig[0]; y0 = dig[1]; p0 = dig[2] }
        alimentado = 3
        pl.down(ID_NATIVO, x0 / k.toDouble(), y0 / k.toDouble(), "pen", if (acc == "mano") 1 else 0, p0.toDouble())
        if (pl.mode == "draw") synchronized(candado) { dibujaDirecto = true; pintarDig() }
        nativoAvanzar(System.nanoTime())
        if (finPendiente) nativoFin(System.nanoTime(), finCancelado)
    }
    private var finCancelado = false

    /** El trazo del digitalizador se tira sin confirmarse (M3/M6). */
    private fun cancelarNativo() {
        synchronized(candado) { trazoDigital = false; dibujaDirecto = false; conPresion = 0; sinPresion = 0; vaciarLote() }
        if (estadoNativo == "dibuja") { pl.cancelar(ID_NATIVO); enote.finEscritura() }
        estadoNativo = null; finPendiente = false; if (duenoLapiz == "nativo") duenoLapiz = null
        gomaTemporal?.let { pl.tool = it; gomaTemporal = null }
    }

    /**
     * M5: qué hace el lápiz según la punta y el botón lateral: "borrador", "mano" (mueve el plano) o "nada" (dibuja).
     * Con el interruptor apagado es lo de 2.0: la goma y el botón borran.
     */
    private var registrosBoton = 0
    private fun accionLapiz(herr: Int, botones: Int, fuente: String): String {
        val goma = herr == MotionEvent.TOOL_TYPE_ERASER
        val boton = (botones and MotionEvent.BUTTON_STYLUS_PRIMARY) != 0
        val acc = if (!AjustesLapiz.botonConfig) (if (goma || boton) "borrador" else "nada")
            else if (goma) AjustesLapiz.goma else if (boton) AjustesLapiz.botonMantener else "nada"
        if ((goma || boton) && registrosBoton < 30) { registrosBoton++; Registro.log("[M5] ${if (goma) "punta de goma" else "botón apretado"} ($fuente, botones=$botones) → $acc") }
        return acc
    }

    /** M5: el botón se apretó con el lápiz en el aire, fuera de un trazo (uptime ms; 0 = no). */
    private var botonAireDesde = 0L
    private var botonAireAntes = false
    /** M5: acción de un clic del botón en el aire; la ejecuta la pantalla del plano (deshacer, orto, encuadrar…). */
    var alClicBoton: ((String) -> Unit)? = null

    /** Pasó el tiempo de espera sin el toque de Android. */
    private fun esperaVencida() {
        if (estadoNativo != "espera") return
        val ahora = android.os.SystemClock.uptimeMillis()
        if (ahora - aireAndroidMs > 500) { androidMudo = true; Registro.log("Android no manda eventos del lápiz: la tinta rápida ya no espera su confirmación"); confirmar() }
        else descartar("sin toque de Android tras 250 ms")
    }

    /** Un trazo fantasma: no llega al núcleo y no se pintó nada. */
    private fun descartar(motivo: String) {
        h.removeCallbacks(confirmarTarde)
        Medidor.fantasmas++
        if (Medidor.fantasmas < 20) Registro.log("Trazo fantasma descartado ($motivo)")
        estadoNativo = null; finPendiente = false
        if (duenoLapiz == "nativo") duenoLapiz = null
        synchronized(candado) { dibujaDirecto = false }
    }

    /** Pasa al núcleo los puntos nuevos del digitalizador. */
    private fun nativoAvanzar(t: Long) {
        if (estadoNativo != "dibuja") return
        Medidor.retraso(System.nanoTime() - t)
        while (true) {
            val x: Float; val y: Float; val p: Float
            synchronized(candado) { if (alimentado + 3 > nDig) return; x = dig[alimentado]; y = dig[alimentado + 1]; p = dig[alimentado + 2] }
            alimentado += 3; Medidor.puntos++
            pl.move(ID_NATIVO, x / k.toDouble(), y / k.toDouble(), p.toDouble())
        }
    }

    private fun nativoFin(t: Long, cancelado: Boolean = false) {
        when (estadoNativo) {
            null -> return
            "ignorado" -> { estadoNativo = null; if (duenoLapiz == "nativo") duenoLapiz = null; return }
            // un toque muy corto: Android aún no confirma; se espera lo que falte de los 250 ms
            "espera" -> { finPendiente = true; finCancelado = cancelado; return }
        }
        nativoAvanzar(t)
        estadoNativo = null; finPendiente = false
        synchronized(candado) { vaciarLote() }
        soltadoEn = System.nanoTime(); Medidor.finTrazo()
        if (cancelado) pl.cancelar(ID_NATIVO) else pl.up(ID_NATIVO)
        duenoLapiz = null; synchronized(candado) { dibujaDirecto = false }
        // El plano final (muro con grosor y cotas) ya salió por la capa rápida; onWritingEnd va después.
        // Al revés (1.6) la capa se apagaba antes y el muro esperaba al refresco lento de Android.
        enote.finEscritura()
        soltadoEn = 0L // por si no hubo repintado (p. ej. un toque del borrador sin cambios)
        gomaTemporal?.let { pl.tool = it; gomaTemporal = null }
    }

    /** Android dice que el lápiz está en el aire: un trazo rápido abierto era un fantasma. */
    override fun onHoverEvent(e: MotionEvent): Boolean {
        val lapiz = e.getToolType(0).let { it == MotionEvent.TOOL_TYPE_STYLUS || it == MotionEvent.TOOL_TYPE_ERASER }
        if (lapiz) {
            aireAndroidMs = e.eventTime; lapizVistoMs = android.os.SystemClock.uptimeMillis()
            clicEnElAire(e)
            // Solo diagnóstico: en la Viwoods Android manda HOVER con presión mientras el lápiz escribe, así que
            // esto NO sirve para saber si el lápiz está en el aire (cerrar trazos aquí los cortaba en 1.3–1.5).
            if (estadoNativo == "dibuja" && hoverRegistrados < 6) { hoverRegistrados++; Registro.log("Android hover durante trazo: acc=${e.actionMasked} p=${e.getPressure(0)}") }
        }
        return super.onHoverEvent(e)
    }

    /**
     * M5: clic del botón lateral con el lápiz en el aire. En la Viwoods llega como HOVER_MOVE con buttonState 32 y
     * luego 0 (tkreek, nov. 2026). Solo cuenta si el botón se apretó y soltó en el aire, sin trazo de por medio, en
     * menos de 1.5 s. Nunca corta ni cambia un trazo (lección de 1.3–1.5).
     */
    private fun clicEnElAire(e: MotionEvent) {
        val ahora = e.eventTime
        val apretado = (e.buttonState and MotionEvent.BUTTON_STYLUS_PRIMARY) != 0
        if (estadoNativo != null || duenoLapiz != null) { botonAireDesde = 0L; botonAireAntes = apretado; return }
        if (apretado && !botonAireAntes) botonAireDesde = ahora
        if (!apretado && botonAireAntes && botonAireDesde != 0L) {
            val dur = ahora - botonAireDesde; botonAireDesde = 0L
            val acc = AjustesLapiz.botonClic
            if (AjustesLapiz.botonConfig && dur < 1500 && acc != "nada") { Registro.log("[M5] clic del botón en el aire ($dur ms) → $acc"); alClicBoton?.invoke(acc) }
            else if (registrosBoton < 30) { registrosBoton++; Registro.log("[M5] clic en el aire sin acción ($dur ms, acción=$acc)") }
        }
        botonAireAntes = apretado
    }

    /** Cierra el trazo del digitalizador si sigue abierto (su fin llega por nativoFin). */
    private var hoverRegistrados = 0
    private fun soltarSiAbierto() { if (trazoDigital) soltarDigital(0, 0, 0, 0, System.nanoTime()) }

    /** Secuencia de la guía al bajar el lápiz: el bitmap con el origen de la vista y onWritingStart(). */
    private fun empezarEscritura() {
        // si el plano quedó desplazado por un gesto, el bitmap de la capa rápida debe ser el de ahora
        pl.rv?.let { rv -> if (rv.x != pl.view.x || rv.y != pl.view.y || rv.z != pl.view.z) { h.removeCallbacks(renderTardio); pl.render() } }
        synchronized(candado) { enPanel.clear() }
        pantallaBmp?.let { enote.configurarEscritura(it, resources.configuration.orientation, origenX, origenY) }
        modoRapido(porLapiz = true)
        enote.inicioEscritura()
    }

    private fun presionDe(v: Int): Double = if (v <= 0) .5 else Math.min(1.0, Math.max(.1, v / 1024.0))

    // ---------- entrada normal de Android ----------
    private fun tipo(e: MotionEvent, i: Int) = when (e.getToolType(i)) {
        MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.TOOL_TYPE_ERASER -> "pen"
        MotionEvent.TOOL_TYPE_MOUSE -> "mouse"
        else -> "touch"
    }

    @SuppressLint("ClickableViewAccessibility")
    // ---------- 2.16: mantener el dedo = menú de lo que está debajo ----------
    /** Lo llama al mantener el dedo quieto 0.55 s (px de la vista / densidad). Solo el dedo: el lápiz no cambia. */
    var alMantener: ((Double, Double) -> Unit)? = null
    private var mantener: FloatArray? = null; private var mantenerId = -1
    private val tareaMantener = Runnable {
        val m = mantener ?: return@Runnable; mantener = null
        if (pl.punteros != 1 || lapizOcupado() || pl.mode == "draw") return@Runnable
        pl.cancelar(mantenerId)
        alMantener?.invoke(m[0] / k.toDouble(), m[1] / k.toDouble())
    }
    /**
     * 2.17.1: el lápiz está dibujando o se vio hace menos de [AjustesLapiz.PALMA_MS]. Antes, la palma quieta 0.55 s
     * mientras se dibujaba abría el menú de lo que estuviera debajo (un mueble) a media línea: se repintaba el plano y
     * el resto de la tinta pasaba al hilo de la pantalla (la línea «aparecía con trabajo»).
     */
    private fun lapizOcupado(): Boolean = estadoNativo != null || duenoLapiz != null ||
        android.os.SystemClock.uptimeMillis() - lapizVistoMs < AjustesLapiz.PALMA_MS
    private fun vigilarMantener(e: MotionEvent, a: Int) {
        val dedo = e.getToolType(e.actionIndex) == MotionEvent.TOOL_TYPE_FINGER
        when (a) {
            MotionEvent.ACTION_DOWN -> if (dedo && alMantener != null && !lapizOcupado()) { mantener = floatArrayOf(e.x, e.y); mantenerId = e.getPointerId(0); h.postDelayed(tareaMantener, 550) }
            MotionEvent.ACTION_POINTER_DOWN -> if (mantener != null) { mantener = null; h.removeCallbacks(tareaMantener) }
            MotionEvent.ACTION_MOVE -> mantener?.let { if (Math.hypot((e.x - it[0]).toDouble(), (e.y - it[1]).toDouble()) > 12 * Estilo.densidad) { mantener = null; h.removeCallbacks(tareaMantener) } }
            else -> if (mantener != null) { mantener = null; h.removeCallbacks(tareaMantener) }
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val a = e.actionMasked
        Vigia.uso()
        vigilarMantener(e, a)
        val lapiz = e.getToolType(e.actionIndex).let { it == MotionEvent.TOOL_TYPE_STYLUS || it == MotionEvent.TOOL_TYPE_ERASER }
        // El toque real del lápiz según Android: confirma el trazo rápido que espera (ver toques fantasma).
        if (lapiz && a == MotionEvent.ACTION_DOWN) { toqueAndroidMs = e.eventTime; if (estadoNativo == "espera") confirmar() }
        if (lapiz) lapizVistoMs = android.os.SystemClock.uptimeMillis()
        // Con la entrada directa de Viwoods probada, el lápiz llega por ella: aquí se ignora para no dibujar dos veces.
        if (lapiz && viwoods && entradaNativa && (nativoProbado || duenoLapiz == "nativo")) { if (duenoLapiz != "android") return true }
        when (a) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                if (!lapiz && e.getToolType(i) == MotionEvent.TOOL_TYPE_FINGER && esPalma()) return true
                if (lapiz) {
                    requestUnbufferedDispatch(e); zonasCopia = zonasExcluidas()
                    if (duenoLapiz == null) { duenoLapiz = "android"; if (viwoods) { leerOrigen(); empezarEscritura() } }
                }
                if (a == MotionEvent.ACTION_DOWN) Medidor.inicioTrazo()
                val boton = when {
                    e.getToolType(i) == MotionEvent.TOOL_TYPE_MOUSE && (e.buttonState and MotionEvent.BUTTON_SECONDARY) != 0 -> 2
                    e.getToolType(i) == MotionEvent.TOOL_TYPE_MOUSE && (e.buttonState and MotionEvent.BUTTON_TERTIARY) != 0 -> 1
                    else -> 0
                }
                val acc = if (lapiz) { botonAireDesde = 0L; accionLapiz(e.getToolType(i), e.buttonState, "Android") } else "nada"
                if (acc == "borrador" && pl.tool != "erase") { gomaTemporal = pl.tool; pl.tool = "erase" }
                pl.down(e.getPointerId(i), e.getX(i) / k.toDouble(), e.getY(i) / k.toDouble(), tipo(e, i), if (acc == "mano") 1 else boton, presion(e.getPressure(i)))
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until e.pointerCount) {
                    val id = e.getPointerId(i)
                    val m = ArrayList<Muestra>(e.historySize + 1)
                    for (hI in 0 until e.historySize) m.add(Muestra(e.getHistoricalX(i, hI) / k.toDouble(), e.getHistoricalY(i, hI) / k.toDouble(), presion(e.getHistoricalPressure(i, hI))))
                    m.add(Muestra(e.getX(i) / k.toDouble(), e.getY(i) / k.toDouble(), presion(e.getPressure(i))))
                    Medidor.puntos += m.size; Medidor.retraso((android.os.SystemClock.uptimeMillis() - e.eventTime) * 1_000_000L)
                    pl.move(id, e.getX(i) / k.toDouble(), e.getY(i) / k.toDouble(), presion(e.getPressure(i)), m)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val finAndroid = a == MotionEvent.ACTION_UP && viwoods && duenoLapiz == "android"
                // M3: Android 13 marca con FLAG_CANCELED el dedo que resultó ser palma (o un gesto que tomó el sistema)
                val cancelado = AjustesLapiz.cancelarGesto && android.os.Build.VERSION.SDK_INT >= 33 && (e.flags and MotionEvent.FLAG_CANCELED) != 0
                if (a == MotionEvent.ACTION_UP) { synchronized(candado) { vaciarLote() }; Medidor.finTrazo(); soltadoEn = System.nanoTime() }
                if (cancelado) { registrarCancel("FLAG_CANCELED", e); pl.cancelar(e.getPointerId(e.actionIndex)) } else pl.up(e.getPointerId(e.actionIndex))
                soltadoEn = 0L
                if (finAndroid) enote.finEscritura()
                if (a == MotionEvent.ACTION_UP) terminarGestoAndroid()
            }
            MotionEvent.ACTION_CANCEL -> {
                // M3: antes un CANCEL confirmaba el trazo y los toques (abría cotas, elegía); ahora se tira
                if (AjustesLapiz.cancelarGesto) {
                    registrarCancel("ACTION_CANCEL", e)
                    val finAndroid = viwoods && duenoLapiz == "android"
                    synchronized(candado) { vaciarLote() }
                    for (i in 0 until e.pointerCount) pl.cancelar(e.getPointerId(i))
                    if (finAndroid) enote.finEscritura()
                } else for (i in 0 until e.pointerCount) pl.up(e.getPointerId(i))
                terminarGestoAndroid()
            }
        }
        return true
    }

    private var registrosCancel = 0
    private fun registrarCancel(que: String, e: MotionEvent) {
        if (registrosCancel++ < 40) Registro.log("[M3] $que descartado: herr=${e.getToolType(e.actionIndex)} punteros=${e.pointerCount} modo=${pl.mode}")
    }

    /**
     * M4: rechazo de la palma por cercanía del lápiz. Un dedo que baja mientras el lápiz dibuja o hasta 800 ms después
     * de verlo (en el aire o apoyado) se ignora entero: no toca cotas, no elige, no mueve ni hace zoom. Es lo que hace
     * InkDraw (tkreek) en la AiPaper; Android 13 no trae otra cosa para esto.
     */
    private var palmas = 0
    private fun esPalma(): Boolean {
        if (!AjustesLapiz.palmaCerca) return false
        val hace = android.os.SystemClock.uptimeMillis() - lapizVistoMs
        val activo = nativoActivo || duenoLapiz != null
        if (!activo && hace >= AjustesLapiz.PALMA_MS) return false
        if (palmas++ < 40) Registro.log("[M4] dedo ignorado (palma): ${if (activo) "el lápiz está dibujando" else "lápiz visto hace $hace ms"}")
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

    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); Vigia.activo = false; detenerTinta(); h.removeCallbacksAndMessages(null) }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); Vigia.estadoLapiz = { estadoParaVigia() }; Vigia.activo = true; Vigia.uso() }
    /** Para el vigía: qué hacía el lápiz cuando se trabó. Se lee desde otro hilo: solo campos sueltos. */
    private fun estadoParaVigia(): String = when {
        estadoNativo == "dibuja" -> "lápiz dibujando, ${if (dibujaDirecto) "tinta por el hilo del lápiz" else "tinta por el hilo de la pantalla"}"
        estadoNativo != null -> "lápiz: $estadoNativo"
        pl.mode != null -> "modo ${pl.mode}"
        else -> "sin lápiz"
    }

    /** El plano completo como imagen (para la miniatura de la hoja). */
    fun planoBitmap(): Bitmap? = planoBmp

    companion object {
        /** M9: la huella del firmware se escribe una vez por arranque. */
        private var huellaHecha = false
        const val ID_NATIVO = 9001
        /** Presión mínima (de 1024) de 2.0; desde 2.1 se usa AjustesLapiz.umbralActivo (nunca menor). */
        const val UMBRAL_PRESION = AjustesLapiz.UMBRAL_BASE
    }
}
