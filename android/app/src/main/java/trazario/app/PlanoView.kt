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
        pl.alPedirPintar = { modoRapido(); calidadPronto(); if (!pintarPendiente) { pintarPendiente = true; postOnAnimation { pintarPendiente = false; pl.pintarPedido() } } }
        pl.alTinta = { a, q -> tintaA(a, q) }
        pl.alCancelarTinta = { dibujaDirecto = false; synchronized(candado) { nTinta = 0 }; invalidate() }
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
            else { c.drawColor(Color.WHITE); matrizGesto(rv, mGesto); c.drawBitmap(b, mGesto, pFiltro) }
        }
        synchronized(candado) {
            if (nTinta > 0) {
                c.save(); c.scale(k, k)
                var i = 0
                while (i < nTinta) { pincel.strokeWidth = tinta[i + 4]; c.drawLine(tinta[i], tinta[i + 1], tinta[i + 2], tinta[i + 3], pincel); i += 5 }
                c.restore()
            }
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
    private val invalidarTarde = Runnable { calidad() }

    /**
     * Modo de refresco del panel (ENoteSetting.setPictureMode, como ForestNote y la guía de la API de AiPaper):
     * FAST (4, 1 bit, ~12 ms) mientras se dibuja, se arrastra o se mueve el plano, para que el muro y el plano
     * aparezcan sin esperar; GL16 (3, 16 grises, ~300 ms) al quedar quieto, para que los grises (cuadrícula,
     * bordes, bandas) se vean bien. Al pausar la app se deja en GL16 para no afectar a otras apps.
     */
    private var modoPanel = 0
    private fun modoRapido() { if (viwoods && modoPanel != 4) { if (enote.modo(4)) modoPanel = 4 } }
    private fun calidad() {
        if (viwoods && modoPanel == 4 && pl.punteros == 0 && estadoNativo == null) { if (enote.modo(3)) modoPanel = 3 }
        invalidate()
    }
    private fun calidadPronto() { h.removeCallbacks(invalidarTarde); h.postDelayed(invalidarTarde, 900) }

    /** El núcleo terminó de pintar el plano: se copia a `pantalla` y se muestra con un solo invalidate. */
    private fun alPintar() {
        dibujaDirecto = false
        synchronized(candado) {
            nTinta = 0
            if (viwoods) { val p = planoBmp; val c = cPantalla; if (p != null && c != null) c.drawBitmap(p, 0f, 0f, null) }
        }
        invalidate()
        reconciliarPanel()
        if (soltadoEn != 0L) {
            Medidor.alSoltar((System.nanoTime() - soltadoEn) / 1e6); soltadoEn = 0L
            // la capa rápida termina su propio refresco al soltar; un segundo invalidate deja el plano firme
            if (viwoods) calidadPronto()
        }
    }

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
        if (enLote < 2) return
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
        enote.pintar(q); Medidor.rects++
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
        pl.zonaCambio?.let { z ->
            val r = Rect((z[0] * k).toInt(), (z[1] * k).toInt(), (z[2] * k).toInt() + 1, (z[3] * k).toInt() + 1)
            if (r.intersect(0, 0, width, height)) {
                val reg = android.graphics.Region(r)
                for (zz in zonas) reg.op(zz, android.graphics.Region.Op.DIFFERENCE)
                val it = android.graphics.RegionIterator(reg); val q = Rect()
                while (it.next(q)) lista.add(Rect(q))
            }
        }
        pl.zonaCambio = null
        var act: Rect? = null
        fun mandar(r: Rect) { val q = Rect(r); q.offset(origenX, origenY); enote.pintar(q); Medidor.rects++ }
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
        estadoTinta = if (entradaNativa) "Rápida de Viwoods" else "Rápida de Viwoods (solo pantalla)"
        Registro.log("Viwoods iniciada: entradaNativa=$entradaNativa origen=($origenX,$origenY) tamaño=${b.width}x${b.height}")
    }

    fun detenerTinta() {
        h.removeCallbacks(invalidarTarde)
        if (viwoods) { if (modoPanel == 4) enote.modo(3); modoPanel = 0; enote.liberar(); Registro.log("Viwoods detenida") }
        viwoods = false; entradaNativa = false; estadoNativo = null; dibujaDirecto = false; synchronized(candado) { trazoDigital = false }
        synchronized(candado) { enLote = 0 }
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
        var accion = accion0
        when (accion) {
            MotionEvent.ACTION_HOVER_MOVE -> {
                if (!trazoDigital) {
                    if (presion <= UMBRAL_PRESION) { conPresion = 0; return }
                    if (++conPresion < 2) return
                    accion = MotionEvent.ACTION_DOWN
                } else {
                    // sin presión: no se dibuja; 10 seguidos terminan el trazo aunque no llegue ACTION_UP
                    if (presion <= 0) { if (++sinPresion >= 10) soltarDigital(rx, ry, herr, botones, t); return }
                    sinPresion = 0; accion = MotionEvent.ACTION_MOVE
                }
            }
            // como en 1.2: entrar o salir del aire no corta un trazo (cortarlo dejaba la tinta a medias)
            MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_EXIT -> { if (!trazoDigital) conPresion = 0; return }
        }
        val lx = (rx - origenX).toFloat(); val ly = (ry - origenY).toFloat()
        when (accion) {
            MotionEvent.ACTION_DOWN -> {
                if (trazoDigital) return
                synchronized(candado) { trazoDigital = true; dibujaDirecto = false; nDig = 0; pintadoDig = 0; agregarDig(lx, ly, presion); filtro.reiniciar(lx, ly) }
                sinPresion = 0; inicioDigitalMs = android.os.SystemClock.uptimeMillis()
                h.post { nativoInicio(rx, ry, presion, herr, botones, t) }
            }
            MotionEvent.ACTION_MOVE -> {
                synchronized(candado) { if (!trazoDigital) return; for (q in filtro.pasar(lx, ly)) agregarDig(q[0], q[1], presion); if (dibujaDirecto) pintarDig() }
                if (avancePendiente.compareAndSet(false, true)) h.post { avancePendiente.set(false); nativoAvanzar(t) }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> soltarDigital(rx, ry, herr, botones, t)
        }
    }

    /** Termina el trazo del digitalizador (desde su hilo o, como red de seguridad, desde el de la interfaz). */
    private fun soltarDigital(rx: Int, ry: Int, herr: Int, botones: Int, t: Long) {
        synchronized(candado) {
            if (!trazoDigital) return
            trazoDigital = false; conPresion = 0; sinPresion = 0
            val ult = if (nDig >= 3) dig[nDig - 1] else .5f
            for (q in filtro.soltar()) { if (nDig + 3 > dig.size) dig = dig.copyOf(dig.size * 2); dig[nDig++] = q[0]; dig[nDig++] = q[1]; dig[nDig++] = ult }
            if (dibujaDirecto) { pintarDig(); vaciarLote() }
        }
        h.post { nativoFin(t) }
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
        val goma = nativoHerr == MotionEvent.TOOL_TYPE_ERASER || (nativoBotones and MotionEvent.BUTTON_STYLUS_PRIMARY) != 0
        if (goma && pl.tool != "erase") { gomaTemporal = pl.tool; pl.tool = "erase" }
        val x0: Float; val y0: Float; val p0: Float
        synchronized(candado) { x0 = dig[0]; y0 = dig[1]; p0 = dig[2] }
        alimentado = 3
        pl.down(ID_NATIVO, x0 / k.toDouble(), y0 / k.toDouble(), "pen", 0, p0.toDouble())
        if (pl.mode == "draw") synchronized(candado) { dibujaDirecto = true; pintarDig() }
        nativoAvanzar(System.nanoTime())
        if (finPendiente) nativoFin(System.nanoTime())
    }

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

    private fun nativoFin(t: Long) {
        when (estadoNativo) {
            null -> return
            "ignorado" -> { estadoNativo = null; if (duenoLapiz == "nativo") duenoLapiz = null; return }
            // un toque muy corto: Android aún no confirma; se espera lo que falte de los 250 ms
            "espera" -> { finPendiente = true; return }
        }
        nativoAvanzar(t)
        estadoNativo = null; finPendiente = false
        synchronized(candado) { vaciarLote() }
        soltadoEn = System.nanoTime(); Medidor.finTrazo()
        pl.up(ID_NATIVO); duenoLapiz = null; synchronized(candado) { dibujaDirecto = false }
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
            aireAndroidMs = e.eventTime
            // Solo diagnóstico: en la Viwoods Android manda HOVER con presión mientras el lápiz escribe, así que
            // esto NO sirve para saber si el lápiz está en el aire (cerrar trazos aquí los cortaba en 1.3–1.5).
            if (estadoNativo == "dibuja" && hoverRegistrados < 6) { hoverRegistrados++; Registro.log("Android hover durante trazo: acc=${e.actionMasked} p=${e.getPressure(0)}") }
        }
        return super.onHoverEvent(e)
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
        modoRapido()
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
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val a = e.actionMasked
        val lapiz = e.getToolType(e.actionIndex).let { it == MotionEvent.TOOL_TYPE_STYLUS || it == MotionEvent.TOOL_TYPE_ERASER }
        // El toque real del lápiz según Android: confirma el trazo rápido que espera (ver toques fantasma).
        if (lapiz && a == MotionEvent.ACTION_DOWN) { toqueAndroidMs = e.eventTime; if (estadoNativo == "espera") confirmar() }
        // Con la entrada directa de Viwoods probada, el lápiz llega por ella: aquí se ignora para no dibujar dos veces.
        if (lapiz && viwoods && entradaNativa && (nativoProbado || duenoLapiz == "nativo")) { if (duenoLapiz != "android") return true }
        when (a) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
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
                    Medidor.puntos += m.size; Medidor.retraso((android.os.SystemClock.uptimeMillis() - e.eventTime) * 1_000_000L)
                    pl.move(id, e.getX(i) / k.toDouble(), e.getY(i) / k.toDouble(), presion(e.getPressure(i)), m)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val finAndroid = a == MotionEvent.ACTION_UP && viwoods && duenoLapiz == "android"
                if (a == MotionEvent.ACTION_UP) { synchronized(candado) { vaciarLote() }; Medidor.finTrazo(); soltadoEn = System.nanoTime() }
                pl.up(e.getPointerId(e.actionIndex)); soltadoEn = 0L
                if (finAndroid) enote.finEscritura()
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

    companion object {
        const val ID_NATIVO = 9001
        /** Presión mínima (de 1024) para que un evento en el aire cuente como lápiz apoyado. */
        const val UMBRAL_PRESION = 6
    }
}
