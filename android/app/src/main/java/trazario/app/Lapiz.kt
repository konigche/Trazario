package trazario.app

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import trazario.app.Estilo.dp

/**
 * Mejoras de tinta electrónica de la versión 2.1 (investigación del 2026-12-09). Cada una tiene su interruptor en
 * Ajustes → Lápiz y pantalla, y deja su huella en el registro con la etiqueta [M2]…[M24]: si algo falla en la Viwoods
 * se apaga esa sola y el registro dice dónde atacar.
 *
 * M2 modo de refresco por app · M3 gesto cancelado se descarta · M4 palma (dedo ignorado con el lápiz cerca)
 * M5 botón del lápiz configurable · M6 limpiar la capa rápida al salir y al perder el foco · M7 limpieza GC
 * M8 umbral de presión calibrado · M9 huella del firmware y recuperación de la tinta rápida.
 */
object AjustesLapiz {
    private var sp: SharedPreferences? = null

    @Volatile var modoPorApp = true
    @Volatile var cancelarGesto = true
    @Volatile var palmaCerca = true
    @Volatile var botonConfig = true
    @Volatile var limpiarCapa = true
    @Volatile var limpiezaGC = true
    @Volatile var umbralCalibrado = true
    @Volatile var recuperar = true
    /** M10 (2.2): la presión debe sostenerse antes de empezar un trazo (adiós al punto al acercar el lápiz). */
    @Volatile var presionFirme = true
    /** M11 (2.3): el plano en pantalla en blanco y negro con grises tramados (ver [Tramado]). */
    @Volatile var blancoNegro = true
    /** M12 (2.3): con el plano en blanco y negro, el panel se queda en modo rápido (sin la pasada de grises GL16). */
    @Volatile var soloRapido = true
    /** M13 (2.4): al soltar se repinta, se trama y se copia solo la zona que cambió; un repaso completo va después. */
    @Volatile var porZonas = true
    /** M14 (2.4): cada punto del lápiz se manda al panel en cuanto llega (antes de dos en dos). */
    @Volatile var puntoAPunto = true
    /** M15 (2.4): el trazo a mano de cada lado y el centro de cada cuarto se guardan y se reusan. */
    @Volatile var guardarTrazos = true
    /** M17 (2.8): como las apps nativas: el lápiz nunca cambia el modo del panel; la pantalla se queda en GL16. */
    @Volatile var comoNativas = true
    /** M18 (2.8.1): el «bajó el lápiz» del digitalizador también espera la presión firme (sin punto ni trazo fantasma). */
    @Volatile var soloPresion = true
    /** M19 (2.9): al trazar sale una guía punteada alineada con los vértices que ya existen y el trazo se pega a ella. */
    @Volatile var ejeGuia = true
    /**
     * M20 (2.12.1): en tinta electrónica la guía de M19 no se pinta ni se calcula mientras se traza (las tiras de lado a
     * lado que mandaba por la capa rápida frenaban el lápiz); el trazo igual se pega a ella al soltar.
     */
    @Volatile var guiaSinPintar = true
    /**
     * M21 (2.12.2): en tinta electrónica el eje guía se ve con marcas chicas (un cuadro en el vértice con el que te
     * alineas y una rayita donde el lápiz entró a la guía), cada una del tamaño de un punto de tinta. Manda sobre M20.
     */
    @Volatile var guiaMarcas = true
    /** M22 (2.13): el tramado de M11 se reparte entre los núcleos (los mismos píxeles, en menos tiempo). */
    @Volatile var tramaNucleos = true
    /**
     * M23 (2.13): con el lápiz cerca de la pantalla (el digitalizador lo ve en el aire) se espera para el repaso del
     * plano (M13) y el refresco de calidad: así no ocupan a la app justo cuando empieza el trazo siguiente.
     */
    @Volatile var esperarLapiz = true
    /**
     * M24 (2.14): tramar la pantalla completa copiando la memoria del bitmap de un jalón (sin convertir color).
     * APAGADA por defecto (regla de Rafael: lo nuevo en la Viwoods, apagado hasta que él lo pruebe); «Medir rendimiento»
     * dice cuánto ahorraría en su tableta.
     */
    @Volatile var copiaRapida = false
    /**
     * M25 (2.16.1): al arrastrar (vértice, vano, mueble) cada cuadro repinta y trama solo donde estaba y donde está lo
     * que se mueve, y al elegir algo solo sus marcas (R2/R3 del análisis). APAGADA por defecto hasta que Rafael la pruebe.
     */
    @Volatile var zonasArrastre = false
    /** 2.17.1: el vigía de trabas (Ajustes → Diagnóstico). No toca el lápiz ni la tinta: solo anota. */
    @Volatile var vigia = true
    /** M10: ms que la presión debe sostenerse (con al menos 3 lecturas). 30 de fábrica; 2.4 deja elegir 15 o 20. */
    @Volatile var firmeMs = 30L
    val OPCIONES_FIRME = listOf("30" to "30 ms (seguro)", "20" to "20 ms", "15" to "15 ms (más rápido)")
    /** 2.4: si el lápiz agarra los vértices del trazo elegido: "mantener" (dejándolo quieto ½ s), "nunca" o "siempre". */
    @Volatile var lapizVertices = "mantener"
    val OPCIONES_VERTICES = listOf("mantener" to "Manteniendo el lápiz", "nunca" to "Nunca (solo el dedo)", "siempre" to "Siempre (como antes)")

    /** Presión mínima (de 1024) para que el digitalizador cuente el lápiz como apoyado. Nunca menos de 6 (1.6). */
    @Volatile var umbral = UMBRAL_BASE
    /** Ventana de la palma: un dedo que baja hasta estos ms después de ver el lápiz se ignora. */
    const val PALMA_MS = 800L
    const val UMBRAL_BASE = 6

    /** Botón lateral apretado al dibujar, clic del botón con el lápiz en el aire, y punta de goma. */
    var botonMantener = "borrador"
    var botonClic = "nada"
    var goma = "borrador"

    /** Qué puede hacer el botón mientras se dibuja (o la goma). */
    val ACCIONES_MANTENER = listOf("borrador" to "Borrador", "mano" to "Mover el plano", "nada" to "Nada (dibuja)")
    /** Qué puede hacer un clic del botón con el lápiz en el aire. */
    val ACCIONES_CLIC = listOf("nada" to "Nada", "deshacer" to "Deshacer", "rehacer" to "Rehacer", "borrador" to "Borrador sí/no",
        "mano" to "Mano sí/no", "orto" to "Orto sí/no", "encuadrar" to "Encuadrar")

    fun nombre(lista: List<Pair<String, String>>, v: String) = lista.firstOrNull { it.first == v }?.second ?: v
    fun siguiente(lista: List<Pair<String, String>>, v: String): String { val i = lista.indexOfFirst { it.first == v }; return lista[(i + 1).mod(lista.size)].first }

    fun iniciar(ctx: Context) {
        val s = ctx.getSharedPreferences("lapiz", Context.MODE_PRIVATE); sp = s
        modoPorApp = s.getBoolean("m2", true); cancelarGesto = s.getBoolean("m3", true); palmaCerca = s.getBoolean("m4", true)
        botonConfig = s.getBoolean("m5", true); limpiarCapa = s.getBoolean("m6", true); limpiezaGC = s.getBoolean("m7", true)
        umbralCalibrado = s.getBoolean("m8", true); recuperar = s.getBoolean("m9", true); presionFirme = s.getBoolean("m10", true)
        blancoNegro = s.getBoolean("m11", true); soloRapido = s.getBoolean("m12", true)
        porZonas = s.getBoolean("m13", true); puntoAPunto = s.getBoolean("m14", true); guardarTrazos = s.getBoolean("m15", true)
        comoNativas = s.getBoolean("m17", true); soloPresion = s.getBoolean("m18", true); ejeGuia = s.getBoolean("m19", true); guiaSinPintar = s.getBoolean("m20", true); guiaMarcas = s.getBoolean("m21", true); tramaNucleos = s.getBoolean("m22", true); esperarLapiz = s.getBoolean("m23", true); copiaRapida = s.getBoolean("m24", false); zonasArrastre = s.getBoolean("m25", false); vigia = s.getBoolean("vigia", true)
        firmeMs = s.getLong("firmeMs", 30L); lapizVertices = s.getString("vertices", "mantener")!!
        umbral = Math.max(UMBRAL_BASE, s.getInt("umbral", UMBRAL_BASE))
        botonMantener = s.getString("mantener", "borrador")!!; botonClic = s.getString("clic", "nada")!!; goma = s.getString("goma", "borrador")!!
        Registro.log("Lápiz 2.13: ${resumen()}")
    }

    fun guardar() {
        sp?.edit()?.putBoolean("m2", modoPorApp)?.putBoolean("m3", cancelarGesto)?.putBoolean("m4", palmaCerca)?.putBoolean("m5", botonConfig)
            ?.putBoolean("m6", limpiarCapa)?.putBoolean("m7", limpiezaGC)?.putBoolean("m8", umbralCalibrado)?.putBoolean("m9", recuperar)?.putBoolean("m10", presionFirme)
            ?.putBoolean("m11", blancoNegro)?.putBoolean("m12", soloRapido)
            ?.putBoolean("m13", porZonas)?.putBoolean("m14", puntoAPunto)?.putBoolean("m15", guardarTrazos)?.putBoolean("m17", comoNativas)?.putBoolean("m18", soloPresion)?.putBoolean("m19", ejeGuia)?.putBoolean("m20", guiaSinPintar)?.putBoolean("m21", guiaMarcas)?.putBoolean("m22", tramaNucleos)?.putBoolean("m23", esperarLapiz)?.putBoolean("m24", copiaRapida)?.putBoolean("m25", zonasArrastre)?.putBoolean("vigia", vigia)
            ?.putLong("firmeMs", firmeMs)?.putString("vertices", lapizVertices)
            ?.putInt("umbral", umbral)?.putString("mantener", botonMantener)?.putString("clic", botonClic)?.putString("goma", goma)?.apply()
        Registro.log("Lápiz 2.13 cambiado: ${resumen()}")
    }

    /** Presión mínima que usa el digitalizador ahora. */
    val umbralActivo: Int get() = if (umbralCalibrado) Math.max(UMBRAL_BASE, umbral) else UMBRAL_BASE

    fun resumen() = "M2=${b(modoPorApp)} M3=${b(cancelarGesto)} M4=${b(palmaCerca)} M5=${b(botonConfig)} M6=${b(limpiarCapa)} " +
        "M7=${b(limpiezaGC)} M8=${b(umbralCalibrado)}(umbral $umbral) M9=${b(recuperar)} M10=${b(presionFirme)} M11=${b(blancoNegro)} M12=${b(soloRapido)} M13=${b(porZonas)} M14=${b(puntoAPunto)} M15=${b(guardarTrazos)} M17=${b(comoNativas)} M18=${b(soloPresion)} M19=${b(ejeGuia)} M20=${b(guiaSinPintar)} M21=${b(guiaMarcas)} M22=${b(tramaNucleos)}(${trazario.core.Trama.nucleos} núcleos) M23=${b(esperarLapiz)} M24=${b(copiaRapida)} M25=${b(zonasArrastre)} vigía=${b(vigia)} firme=${firmeMs}ms vértices=$lapizVertices botón=$botonMantener clic=$botonClic goma=$goma"
    private fun b(v: Boolean) = if (v) "sí" else "no"
}

/** Sección «Lápiz y pantalla» de Ajustes: un interruptor por mejora, el botón del lápiz y «Probar lápiz». */
object SeccionLapiz {
    fun armar(ctx: Context, col: LinearLayout, viwoods: Boolean, alCambio: () -> Unit, alProbar: () -> Unit, parte: String = "todo") {
        val A = AjustesLapiz
        fun nota(t: String) = Ui.texto(ctx, t, 12.5f, Estilo.G1).apply {
            setLineSpacing(0f, 1.3f); layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(18), dp(2), dp(18), dp(12)) }
        }
        fun sw(t: String, detalle: String, v: Boolean, linea: Boolean, poner: (Boolean) -> Unit) {
            val i = Interruptor(ctx, t).apply { encendido = v; alCambiar = { poner(it); A.guardar(); alCambio() } }
            col.addView(Ui.fila(ctx, t, detalle, i, linea))
        }
        /** Fila que al tocarla pasa a la siguiente opción. */
        fun opcion(t: String, lista: List<Pair<String, String>>, leer: () -> String, poner: (String) -> Unit) {
            val valor = Ui.texto(ctx, A.nombre(lista, leer()), 15f, Estilo.G1)
            val f = Ui.fila(ctx, t, null, valor, true)
            f.isClickable = true
            f.setOnClickListener { poner(A.siguiente(lista, leer())); valor.text = A.nombre(lista, leer()); A.guardar(); alCambio() }
            col.addView(f)
        }

        if (parte != "tinta") {
        sw("Ignorar la palma", "Con el lápiz cerca, el dedo no toca cotas ni mueve el plano", A.palmaCerca, false) { A.palmaCerca = it }
        sw("Descartar gestos cancelados", "Si Android cancela un toque, no se dibuja ni se elige nada", A.cancelarGesto, true) { A.cancelarGesto = it }
        sw("Botón del lápiz a elegir", "Apagado: el botón y la goma siempre borran, como en 2.0", A.botonConfig, true) { A.botonConfig = it }
        opcion("Botón apretado al dibujar", A.ACCIONES_MANTENER, { A.botonMantener }) { A.botonMantener = it }
        opcion("Clic del botón en el aire", A.ACCIONES_CLIC, { A.botonClic }) { A.botonClic = it }
        opcion("Punta de goma", A.ACCIONES_MANTENER, { A.goma }) { A.goma = it }
        opcion("Mover vértices con el lápiz", A.OPCIONES_VERTICES, { A.lapizVertices }) { A.lapizVertices = it }
        col.addView(Ui.boton(ctx, "Probar lápiz", "pen", Estilo.INK, alProbar))
        }
        if (parte == "lapiz") return
        // 2.14: los ajustes finos de la tinta (cada mejora M con su interruptor), en su propia página
        col.addView(Ui.titulo(ctx, "Ajustes finos (para pruebas)"))
        sw("Redibujar solo lo que cambió", "Al soltar se repinta solo el muro nuevo y sus cotas; el resto se repasa después", A.porZonas, true) { A.porZonas = it }
        sw("Guardar los trazos dibujados", "Cada muro calcula su trazo a mano una vez y lo reusa", A.guardarTrazos, true) { A.guardarTrazos = it }
        if (viwoods) {
            sw("Como las apps nativas", "El lápiz no cambia el modo de la pantalla: botones nítidos y sin parpadeo. Apagado = 2.7", A.comoNativas, true) { A.comoNativas = it }
            sw("Refresco solo de Trazario", "El modo rápido no cambia el de otras apps", A.modoPorApp, true) { A.modoPorApp = it }
            sw("Limpiar la tinta al salir", "Sin restos del plano en Libretas, avisos o la cortina", A.limpiarCapa, true) { A.limpiarCapa = it }
            sw("Limpieza profunda", "Un destello al abrir la hoja y al Encuadrar quita las sombras", A.limpiezaGC, true) { A.limpiezaGC = it }
            sw("Tramar con todos los núcleos", "El plano en blanco y negro se calcula repartido en ${trazario.core.Trama.nucleos} núcleos: mismo dibujo, más rápido. Apagado = 2.12.2", A.tramaNucleos, true) { A.tramaNucleos = it }
            sw("Esperar con el lápiz cerca", "Con el lápiz cerca de la pantalla, el repaso del plano y el refresco esperan a que lo alejes. Apagado = 2.12.2", A.esperarLapiz, true) { A.esperarLapiz = it }
            sw("Arrastrar y elegir por zonas", "Al mover un vértice, una puerta o un mueble, y al elegir algo, se repinta solo lo que cambia en vez de toda la pantalla: mismo dibujo, lo que mueves va sin tirones. Apagado = 2.16", A.zonasArrastre, false) { A.zonasArrastre = it }
            sw("Copia rápida al tramar", "Al tramar toda la pantalla, copia la memoria de un jalón en vez de píxel por píxel: mismo dibujo, menos espera al tocar y al arrastrar. Apagado = 2.13.1", A.copiaRapida, false) { A.copiaRapida = it }
            sw("Plano en blanco y negro", "Grises tramados: al soltar el trazo solo cambia lo nuevo, sin refrescar todo el lienzo", A.blancoNegro, true) { A.blancoNegro = it }
            sw("Quedarse en modo rápido", "Sin la segunda pasada de grises al quedar quieto (solo con el plano en blanco y negro y sin «Como las apps nativas»)", A.soloRapido, true) { A.soloRapido = it }
            sw("Esperar presión firme", "Sin puntos sueltos al acercar el lápiz; el trazo se ve unos ms después", A.presionFirme, true) { A.presionFirme = it }
            sw("Eje guía con marcas chicas", "Un cuadro en el vértice con el que te alineas y una rayita junto al lápiz, en vez de la línea de lado a lado. Apagado = 2.12.1", A.guiaMarcas, true) { A.guiaMarcas = it }
            sw("Guía sin pintar al trazar", "La línea del eje guía no se dibuja mientras trazas (frenaba el lápiz); al soltar, el trazo igual se pega. Apagado = 2.12", A.guiaSinPintar, true) { A.guiaSinPintar = it }
            sw("Tocar solo con presión", "Cuando el lápiz «baja» sin presión tampoco dibuja hasta que la presión sea firme. Apagado = 2.8", A.soloPresion, true) { A.soloPresion = it }
            opcion("Espera de presión firme", A.OPCIONES_FIRME, { A.firmeMs.toString() }) { A.firmeMs = it.toLong() }
            sw("Mandar cada punto al instante", "El trazo sale punto por punto, sin esperar al siguiente", A.puntoAPunto, true) { A.puntoAPunto = it }
            sw("Presión calibrada", "Umbral de este lápiz: ${A.umbralActivo} (se mide en Probar lápiz)", A.umbralCalibrado, true) { A.umbralCalibrado = it }
            sw("Recuperar la tinta rápida", "Si la pantalla deja de responder al lápiz, se reinicia sola", A.recuperar, true) { A.recuperar = it }
        }
        col.addView(nota("Si algo falla, apaga solo esa opción y manda el registro (Ajustes → Diagnóstico): cada una deja su marca (M2 a M25). El Eje guía se prende y apaga en la barra de herramientas."))
    }
}

/**
 * Pantalla «Probar lápiz» (mejora 8): muestra en vivo lo que mandan el digitalizador de Viwoods y Android
 * (acción, presión, herramienta, botones, inclinación, distancia), mide la presión del lápiz en el aire para calibrar
 * el umbral contra la escritura fantasma, y prueba el botón, la goma y la palma. No toca el plano: mientras está
 * abierta, la tinta rápida del plano está detenida (la capa es de todo el sistema).
 */
@SuppressLint("ViewConstructor")
class PruebaLapiz(ctx: Context, val alCerrar: () -> Unit) : FrameLayout(ctx) {
    private val h = Handler(Looper.getMainLooper())
    private val enote = EnoteViwoods()
    private val texto = TextView(ctx).apply { setTextColor(Estilo.INK); textSize = 13f; typeface = android.graphics.Typeface.MONOSPACE; setLineSpacing(0f, 1.2f) }
    private val lienzo = Lienzo(ctx)
    private val botonUmbral: View

    // estadísticas
    @Volatile private var nativos = 0
    @Volatile private var nativoUltimo = "—"
    @Volatile private var nativoAireMax = 0
    @Volatile private var nativoAireN = 0
    @Volatile private var nativoApoyoMin = Int.MAX_VALUE
    private var androidUltimo = "—"
    private var androidHover = 0; private var androidToques = 0; private var dedos = 0; private var cancelados = 0
    private var botonEventos = 0; private var clicsAire = 0; private var botonAntes = 0
    private var gomaVista = false
    private var aireAndroidMax = 0f
    /** Calibración: 0 apagada, >0 = hasta cuándo (uptime ms). */
    private var calibrandoHasta = 0L
    private var sugerido = 0
    private val pintarTarde = Runnable { pendiente = false; actualizar() }
    private var pendiente = false

    init {
        setBackgroundColor(Color.WHITE); isClickable = true
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val barra = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), dp(8), dp(8), dp(4)) }
        barra.addView(Ui.texto(ctx, "Probar lápiz", 17f, Estilo.INK, Estilo.sistemaSemi).apply { setPadding(dp(10), 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f))
        barra.addView(chico(ctx, "Medir aire (5 s)") { calibrar() })
        botonUmbral = chico(ctx, "Usar umbral") { usarUmbral() }
        barra.addView(botonUmbral)
        barra.addView(chico(ctx, "Cerrar") { cerrar() })
        col.addView(barra, LinearLayout.LayoutParams(-1, -2))
        col.addView(texto, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(18), dp(4), dp(18), dp(4)) })
        col.addView(lienzo, LinearLayout.LayoutParams(-1, 0, 1f))
        addView(col, LayoutParams(-1, -1))
        botonUmbral.visibility = View.GONE
    }

    private fun chico(ctx: Context, t: String, a: () -> Unit) = object : Control(ctx, t) {
        val p = Estilo.texto(14f, Estilo.INK, Estilo.sistemaSemi).apply { textAlign = Paint.Align.CENTER }
        override fun onMeasure(w: Int, hh: Int) = setMeasuredDimension(p.measureText(t).toInt() + dp(28), dp(44))
        override fun onDraw(c: Canvas) {
            val q = Paint(Paint.ANTI_ALIAS_FLAG); q.style = Paint.Style.STROKE; q.strokeWidth = dp(1f); q.color = if (apretado) Estilo.INK else Estilo.G2
            c.drawRoundRect(dp(3f), dp(4f), width - dp(3f), height - dp(4f), dp(10f), dp(10f), q)
            val fm = p.fontMetrics; c.drawText(t, width / 2f, height / 2f - (fm.ascent + fm.descent) / 2, p)
        }
    }.apply { alTocar = a }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val hay = enote.disponible()
        val ok = hay && enote.escuchar { x, y, p, incl, herr, acc, bAcc, bs -> alNativo(x, y, p, incl, herr, acc, bAcc, bs) }
        Registro.log("[M8] Probar lápiz abierto: ENote=${if (hay) "sí" else "no"} oyente=${if (ok) "sí" else "no"} umbral=${AjustesLapiz.umbralActivo}")
        Registro.log("[M9] ${Huella.texto(enote)}")
        actualizar()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        enote.escuchar(null); h.removeCallbacksAndMessages(null)
        Registro.log("[M8] Probar lápiz cerrado: nativos=$nativos aireMax=$nativoAireMax apoyoMin=${if (nativoApoyoMin == Int.MAX_VALUE) "—" else nativoApoyoMin} " +
            "androidHover=$androidHover toques=$androidToques dedos=$dedos cancelados=$cancelados botón=$botonEventos clicsAire=$clicsAire goma=$gomaVista")
    }

    fun cerrar() = alCerrar()

    /** Hilo del digitalizador. */
    private fun alNativo(x: Int, y: Int, p: Int, incl: Float, herr: Int, acc: Int, bAcc: Int, bs: Int) {
        nativos++
        nativoUltimo = "acc=${accion(acc)} p=$p herr=$herr botones=$bs botónAcc=$bAcc incl=${"%.2f".format(incl)} x=$x y=$y"
        if (acc == MotionEvent.ACTION_HOVER_MOVE && p <= 0) { nativoAireN++ }
        if (android.os.SystemClock.uptimeMillis() < calibrandoHasta && p > nativoAireMax) nativoAireMax = p
        if (p > AjustesLapiz.umbralActivo && p < nativoApoyoMin && android.os.SystemClock.uptimeMillis() >= calibrandoHasta) nativoApoyoMin = p
        if (herr == MotionEvent.TOOL_TYPE_ERASER) gomaVista = true
        h.post { pedirPintar() }
    }

    private fun accion(a: Int) = when (a) {
        MotionEvent.ACTION_DOWN -> "DOWN"; MotionEvent.ACTION_UP -> "UP"; MotionEvent.ACTION_MOVE -> "MOVE"; MotionEvent.ACTION_CANCEL -> "CANCEL"
        MotionEvent.ACTION_HOVER_MOVE -> "HOVER"; MotionEvent.ACTION_HOVER_ENTER -> "H_ENTER"; MotionEvent.ACTION_HOVER_EXIT -> "H_EXIT"; else -> a.toString()
    }

    private fun calibrar() {
        nativoAireMax = 0; aireAndroidMax = 0f
        calibrandoHasta = android.os.SystemClock.uptimeMillis() + 5000
        Registro.log("[M8] Midiendo el lápiz en el aire 5 s")
        h.postDelayed({ terminarCalibracion() }, 5100)
        actualizar()
    }

    private fun terminarCalibracion() {
        calibrandoHasta = 0
        val aire = Math.max(nativoAireMax, (aireAndroidMax * 1024).toInt())
        sugerido = Math.max(AjustesLapiz.UMBRAL_BASE, aire + 4)
        botonUmbral.visibility = View.VISIBLE
        Registro.log("[M8] Aire: máx nativo=$nativoAireMax, máx Android=${"%.3f".format(aireAndroidMax)} → umbral sugerido $sugerido")
        actualizar()
    }

    private fun usarUmbral() {
        if (sugerido <= 0) return
        AjustesLapiz.umbral = sugerido; AjustesLapiz.umbralCalibrado = true; AjustesLapiz.guardar()
        Registro.log("[M8] Umbral calibrado: $sugerido")
        botonUmbral.visibility = View.GONE; actualizar()
    }

    private fun pedirPintar() { if (!pendiente) { pendiente = true; h.postDelayed(pintarTarde, 120) } }

    private fun actualizar() {
        val ahora = android.os.SystemClock.uptimeMillis()
        val A = AjustesLapiz
        val calib = when {
            calibrandoHasta > ahora -> "Midiendo: deja el lápiz quieto a 1 cm de la pantalla, SIN tocarla… ${(calibrandoHasta - ahora) / 1000 + 1} s"
            sugerido > 0 -> "En el aire llegó presión hasta ${Math.max(nativoAireMax, (aireAndroidMax * 1024).toInt())}: umbral sugerido $sugerido (ahora ${A.umbralActivo})"
            else -> "Umbral actual ${A.umbralActivo}. Toca «Medir aire» para calibrarlo con este lápiz."
        }
        texto.text = buildString {
            appendLine(calib)
            appendLine("Viwoods directo: $nativos eventos · $nativoUltimo")
            appendLine("Toque más suave medido: ${if (nativoApoyoMin == Int.MAX_VALUE) "—" else nativoApoyoMin}" + (if (nativoApoyoMin != Int.MAX_VALUE && nativoApoyoMin <= A.umbralActivo + 2) "  ⚠ muy cerca del umbral" else ""))
            appendLine("Android: $androidUltimo")
            appendLine("Hover $androidHover · toques lápiz $androidToques · dedos $dedos · cancelados $cancelados")
            appendLine("Botón visto $botonEventos veces · clics en el aire $clicsAire · goma ${if (gomaVista) "vista" else "—"}")
            append("Prueba: escribe, aprieta el botón al escribir, haz clic en el aire, voltea el lápiz y apoya la palma.")
        }
    }

    private fun alAndroid(e: MotionEvent, fuente: String) {
        val i = e.actionIndex
        val herr = e.getToolType(i)
        val dist = e.getAxisValue(MotionEvent.AXIS_DISTANCE, i)
        val canc = Build.VERSION.SDK_INT >= 33 && (e.flags and MotionEvent.FLAG_CANCELED) != 0
        androidUltimo = "$fuente acc=${e.actionMasked} herr=$herr p=${"%.3f".format(e.getPressure(i))} botones=${e.buttonState} dist=${"%.2f".format(dist)}" +
            " incl=${"%.2f".format(e.getAxisValue(MotionEvent.AXIS_TILT, i))}" + (if (canc) " CANCELADO" else "")
        if (herr == MotionEvent.TOOL_TYPE_ERASER) gomaVista = true
        if (e.buttonState and MotionEvent.BUTTON_STYLUS_PRIMARY != 0) botonEventos++
        if (e.actionMasked == MotionEvent.ACTION_HOVER_MOVE || e.actionMasked == MotionEvent.ACTION_HOVER_ENTER) {
            androidHover++
            if (calibrandoHasta > android.os.SystemClock.uptimeMillis()) aireAndroidMax = Math.max(aireAndroidMax, e.getPressure(i))
            val b = e.buttonState and MotionEvent.BUTTON_STYLUS_PRIMARY
            if (botonAntes != 0 && b == 0) { clicsAire++; Registro.log("[M5] Probar lápiz: clic del botón en el aire") }
            botonAntes = b
        }
        if (e.actionMasked == MotionEvent.ACTION_CANCEL || canc) { cancelados++; Registro.log("[M3] Probar lápiz: gesto cancelado por Android ($fuente herr=$herr)") }
        pedirPintar()
    }

    /** Zona de prueba: dibuja lo que llega por Android (lápiz y dedos), para ver la palma y la goma. */
    private inner class Lienzo(ctx: Context) : View(ctx) {
        private val trazos = Path()
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = dp(2f); color = Estilo.INK }
        private val marco = Paint().apply { style = Paint.Style.STROKE; strokeWidth = dp(1f); color = Estilo.G2 }
        private val dedoP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = dp(1f); color = Estilo.G1 }
        private val dedosPts = ArrayList<FloatArray>()
        override fun onDraw(c: Canvas) {
            c.drawRect(dp(12f), dp(4f), width - dp(12f), height - dp(12f), marco)
            c.drawPath(trazos, p)
            for (d in dedosPts) c.drawCircle(d[0], d[1], dp(14f), dedoP)
        }
        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            alAndroid(e, "toque")
            val i = e.actionIndex
            val lapiz = e.getToolType(i).let { it == MotionEvent.TOOL_TYPE_STYLUS || it == MotionEvent.TOOL_TYPE_ERASER }
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                    if (lapiz) { androidToques++; trazos.moveTo(e.getX(i), e.getY(i)) } else { dedos++; dedosPts.add(floatArrayOf(e.getX(i), e.getY(i))); if (dedosPts.size > 40) dedosPts.removeAt(0) }
                }
                MotionEvent.ACTION_MOVE -> if (lapiz) trazos.lineTo(e.getX(0), e.getY(0))
            }
            if (e.actionMasked != MotionEvent.ACTION_MOVE) invalidate() else if (!pendienteL) { pendienteL = true; postDelayed({ pendienteL = false; invalidate() }, 150) }
            return true
        }
        private var pendienteL = false
        override fun onHoverEvent(e: MotionEvent): Boolean { alAndroid(e, "aire"); return true }
        override fun onGenericMotionEvent(e: MotionEvent): Boolean { if (e.actionMasked != MotionEvent.ACTION_HOVER_MOVE) alAndroid(e, "genérico"); return super.onGenericMotionEvent(e) }
    }
}

/** Huella del equipo y del firmware (mejora 9): queda en el registro para saber con qué versión pasó cada cosa. */
object Huella {
    fun texto(e: EnoteViwoods): String {
        val enote = if (e.disponible()) " wacom=${e.leer("getWacomVersion")} onda=${e.leer("getWaveVersion")} t1000=${e.leer("getT1000Version")}" +
            " modo=${e.leer("getPictureMode")} modoReal=${e.leer("getCurrRealEpdMode")}" else " sin ENote"
        return "Huella: ${Build.MANUFACTURER} ${Build.MODEL} display=${Build.DISPLAY} incremental=${Build.VERSION.INCREMENTAL} sdk=${Build.VERSION.SDK_INT}$enote"
    }
}
