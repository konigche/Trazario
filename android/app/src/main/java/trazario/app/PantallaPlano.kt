package trazario.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import trazario.app.Estilo.dp
import trazario.core.Formato
import trazario.core.Js
import trazario.core.Libretas
import trazario.core.Plano
import trazario.core.Prefs
import trazario.core.Vano
import trazario.core.Vista
import trazario.core.deepCopy
import java.util.concurrent.Executors

/**
 * La pantalla del plano: el lienzo y, encima, las pastillas flotantes de la web
 * (historial, herramientas, documento, zoom, selección), el teclado flotante, los popovers y el aviso.
 */
@SuppressLint("ViewConstructor")
class PantallaPlano(
    ctx: Context,
    private val libretas: Libretas,
    val libreta: Libretas.InfoLibreta,
    private val hoja: Formato.Hoja,
    prefs: Prefs,
    private val acciones: Acciones,
) : ViewGroup(ctx) {
    interface Acciones {
        fun volver()
        fun exportar(pl: Plano, nombre: String, formato: String, compartir: Boolean)
        fun compartirRegistro()
        fun prefsCambiadas(p: Prefs)
        fun hayCamara(): Boolean
        /** Toma (cámara) o elige (galería) una foto y la guarda en [carpeta]; devuelve el nombre del archivo, o null. */
        fun pedirFoto(carpeta: java.io.File, camara: Boolean, listo: (String?) -> Unit)
        /** Distanciómetro láser: conectar (busca) o desconectar, y su estado. */
        /** Guarda (selector de archivos) o comparte un archivo ya hecho. */
        fun entregar(datos: ByteArray, archivo: String, formato: String, compartir: Boolean)
        fun alternarLaser()
        fun laserConectado(): Boolean
        fun estadoLaser(): String
        /** Respaldo en la nube: elegir la carpeta (selector de Android) y respaldar una libreta. */
        fun elegirCarpetaRespaldo()
        fun respaldar(lid: String, manual: Boolean)
    }

    companion object {
        /** Grosor elegido (se conserva entre hojas, como en la web durante la sesión). */
        var grosorSesion = 0.0
        private val guardador = Executors.newSingleThreadExecutor()
    }

    val pl = Plano(compat = false)
    val plano = PlanoView(ctx, pl)
    private val h = Handler(Looper.getMainLooper())

    // pastilla de historial
    private val bLibreta = BotonIcono(ctx, "libreta", "Volver a la libreta")
    private val bDeshacer = BotonIcono(ctx, "undo", "Deshacer")
    private val bRehacer = BotonIcono(ctx, "redo", "Rehacer")
    private val pHist = Pastilla(ctx)
    // herramientas
    private val herramientas = listOf("pen" to BotonIcono(ctx, "pen", "Lápiz"), "pan" to BotonIcono(ctx, "hand", "Mover"), "erase" to BotonIcono(ctx, "erase", "Borrador"))
    private val grosores = listOf(0.0 to ("Línea" to 2f), .10 to ("10" to 4f), .12 to ("12" to 5f), .15 to ("15" to 6f), .20 to ("20" to 8f), .25 to ("25" to 10f), .30 to ("30" to 12f))
        .map { (t, e) -> BotonGrosor(ctx, t, e.first, e.second) }
    private val refs = listOf(BotonRef(ctx, "i", "Int", "Referencia en la cara interior"), BotonRef(ctx, "c", "Eje", "Referencia en el eje"), BotonRef(ctx, "e", "Ext", "Referencia en la cara exterior"))
    private val bMuro = BotonMuro(ctx)
    /** Los 7 grosores agrupados en un botón (muestra el actual y abre la lista), para que la barra quepa. */
    private val bGrosor = BotonGrosorGrupo(ctx)
    /** Recoge o despliega la barra (en tableta): recogida queda como la del celular, con el botón de muro. */
    private val bBarra = BotonIcono(ctx, "recoger", "Recoger la barra")
    /** Insertar nota, eje, nivel o símbolo (abre su lista). */
    private val bInsertar = BotonIcono(ctx, "insertar", "Insertar nota, eje, nivel o símbolo")
    private val pTop = Pastilla(ctx)
    // documento y zoom
    private val bCotas = BotonIcono(ctx, "cotas", "Ocultar cotas")
    private val bAjustes = BotonIcono(ctx, "sliders", "Ajustes")
    private val bExportar = BotonIcono(ctx, "share", "Exportar DXF o DWG")
    private val pDoc = Pastilla(ctx)
    private val pZoom = Pastilla(ctx)
    // selección
    private val selTxt = Etiqueta(ctx)
    private val bCara = BotonIcono(ctx, "cara", "Cambiar cara del muro")
    private val pSel = Pastilla(ctx, relleno = 14, hueco = 6)
    /** A qué se aplican el grosor y la referencia del trazo elegido: a todo el trazo o solo al muro tocado. */
    private val alcance = Segmentado(ctx, listOf("todo" to "Todo el trazo", "uno" to "Solo este muro"), chico = true).apply { anchoFijo = 236 }
    private val bBorrar = BotonIcono(ctx, "trash", "Borrar trazo")
    // puertas, ventanas y locales
    private val bVano = BotonIcono(ctx, "puerta", "Poner puerta o ventana")
    private val bLocal = BotonIcono(ctx, "local", "Nombre y altura del local")
    private val bMedidas = BotonIcono(ctx, "regla", "Medidas de la puerta o ventana")
    private val bAbatir = BotonIcono(ctx, "abatir", "Abrir hacia el otro lado")
    private val bMano = BotonIcono(ctx, "mano", "Bisagra del otro lado")
    /** Capa a pantalla completa (diálogo de nombre); el lápiz no dibuja debajo. */
    private var capa: View? = null
    private val bQuitar = BotonIcono(ctx, "x", "Quitar selección")
    // notas, símbolos, ejes y niveles
    private val bEditar = BotonIcono(ctx, "lapiz", "Editar")
    private val bFoto = BotonIcono(ctx, "foto", "Ver la foto")
    private val bGirar = BotonIcono(ctx, "girar", "Girar 90°")
    private val bOtro = BotonIcono(ctx, "plus", "Poner otro igual")
    private val bAmueblar = BotonIcono(ctx, "mueble", "Amueblar este local")
    /** 2.4: lo que no es principal de la selección va agrupado aquí, con su nombre escrito (la barra ya no se encima). */
    private val bMas = BotonIcono(ctx, "mas", "Más opciones")
    // teclado, popovers, aviso
    private val teclado = Teclado(ctx) { k -> tecla(k) }
    private var popover: View? = null
    private var popoverTipo = ""
    private var panelAjustes: PanelAjustes? = null
    private val aviso = Aviso(ctx)
    private var celular = false

    init {
        clipChildren = false
        pl.prefs = prefs.copy(); pl.curRef = prefs.ref; pl.curTh = grosorSesion
        pl.padW = Teclado.ANCHO.toDouble(); pl.padH = Teclado.ALTO.toDouble()
        addView(plano)
        pHist.addView(bLibreta); pHist.addView(bDeshacer); pHist.addView(bRehacer)
        for ((t, b) in herramientas) { b.alTocar = { pl.elegirHerramienta(t); actualizar() } }
        for (b in grosores) b.alTocar = {
            pl.elegirGrosor(b.th); grosorSesion = pl.curTh
            // en la lista agrupada, elegir cierra la lista (como un menú)
            if (popoverTipo == "grosor") cerrarPopover()
            actualizar()
        }
        for (b in refs) b.alTocar = { pl.elegirRef(b.ref); if (pl.sel() == null && pl.ed == null) { pl.prefs.ref = b.ref; acciones.prefsCambiadas(pl.prefs) }; actualizar() }
        bMuro.alTocar = { alternarPopover("muro") }
        bGrosor.alTocar = { alternarPopover("grosor") }
        bBarra.alTocar = {
            if (popoverTipo == "muro" || popoverTipo == "grosor") cerrarPopover()
            pl.prefs.barra = !pl.prefs.barra; acciones.prefsCambiadas(pl.prefs); armarHerramientas(celular); actualizar()
        }
        armarHerramientas(false)
        bCotas.alTocar = {
            pl.alternarCotas()
            if (!pl.prefs.cotas) aviso.mostrar("Cotas ocultas · toca un trazo para ver las suyas")
        }
        pDoc.addView(bCotas); pDoc.addView(bAjustes); pDoc.addView(bExportar)
        val zOut = BotonIcono(ctx, "minus", "Alejar"); val fit = BotonIcono(ctx, "fit", "Encuadrar"); val zIn = BotonIcono(ctx, "plus", "Acercar")
        pZoom.addView(zOut); pZoom.addView(fit); pZoom.addView(zIn)
        zOut.alTocar = { pl.alejar() }; zIn.alTocar = { pl.acercar() }; fit.alTocar = { pl.fit(); plano.limpiezaProfunda("encuadrar") }
        pSel.addView(selTxt); pSel.addView(alcance); pSel.addView(bCara)
        pSel.addView(bVano); pSel.addView(bLocal); pSel.addView(bAmueblar); pSel.addView(bMedidas); pSel.addView(bAbatir); pSel.addView(bMano)
        pSel.addView(bEditar); pSel.addView(bFoto); pSel.addView(bGirar); pSel.addView(bOtro)
        pSel.addView(bMas); pSel.addView(bBorrar); pSel.addView(bQuitar)
        bMas.alTocar = { alternarPopover("mas") }
        bInsertar.alTocar = { alternarPopover("insertar") }
        bEditar.alTocar = { val el = pl.selElemento(); when (el?.tipo) { "nota" -> pl.editarNota(); "eje" -> pedirTexto("Nombre del eje", el.texto) { pl.nombrarEje(it); actualizar() }; "nivel" -> { pl.medirNivel(); actualizar() }; "mueble" -> { pl.medirMueble(); actualizar() } } }
        bFoto.alTocar = { pl.selElemento()?.foto?.takeIf { it.isNotEmpty() }?.let { verFoto(it) } }
        bGirar.alTocar = { pl.girarElem(); actualizar() }
        bOtro.alTocar = { pl.otroIgual(); actualizar() }
        pl.alNota = { e -> h.post { abrirNota(e.id) } }
        bVano.alTocar = { alternarPopover("vanos") }
        bLocal.alTocar = { alternarPopover("local") }
        bAmueblar.alTocar = { alternarPopover("amueblar") }
        bMedidas.alTocar = { cerrarPopover(); pl.medirVano(); actualizar() }
        bAbatir.alTocar = { pl.abatirVano(); actualizar() }
        bMano.alTocar = { pl.manoVano(); actualizar() }
        alcance.alElegir = { pl.elegirAlcance(it); actualizar() }
        bBorrar.alTocar = { when (pl.estadoUi().modoSel) { "punto" -> pl.borrarPunto(); "vano" -> pl.borrarVano(); "elem" -> pl.borrarElem(); else -> pl.borrarSeleccion() }; actualizar() }
        bQuitar.alTocar = { pl.quitarSeleccion() }; bCara.alTocar = { pl.cambiarCara() }
        bLibreta.alTocar = { salir() }
        bDeshacer.alTocar = { pl.deshacer() }; bRehacer.alTocar = { pl.rehacer() }
        bAjustes.alTocar = { alternarPopover("ajustes") }
        bExportar.alTocar = { alternarPopover("exportar") }
        teclado.alArrastrar = { x, y -> pl.moverPad(x / Estilo.densidad.toDouble(), y / Estilo.densidad.toDouble()); requestLayout() }
        for (v in listOf(pHist, pTop, pDoc, pZoom, pSel, teclado)) addView(v)
        addView(aviso)
        pSel.visibility = GONE; teclado.visibility = GONE

        pl.alUi = { actualizar() }
        pl.alAviso = { aviso.mostrar(it) }
        pl.alGuardar = { guardarPronto() }
        pl.alPrefs = { acciones.prefsCambiadas(it) }
        plano.zonasExcluidas = { zonas() }
        plano.permitirViwoods = prefs.tinta != "basica"
        plano.alListo = { arrancar() }
        plano.alClicBoton = { acc -> clicBoton(acc) }
    }

    /** M5: clic del botón del lápiz en el aire (Ajustes → Lápiz y pantalla). */
    private fun clicBoton(acc: String) {
        when (acc) {
            "deshacer" -> pl.deshacer()
            "rehacer" -> pl.rehacer()
            "borrador" -> pl.elegirHerramienta(if (pl.tool == "erase") "pen" else "erase")
            "mano" -> pl.elegirHerramienta(if (pl.tool == "pan") "pen" else "pan")
            "orto" -> { pl.prefs.orto = !pl.prefs.orto; acciones.prefsCambiadas(pl.prefs); aviso.mostrar(if (pl.prefs.orto) "Orto encendido" else "Orto apagado") }
            "encuadrar" -> { pl.fit(); plano.limpiezaProfunda("encuadrar") }
        }
        actualizar()
    }

    /** M8: «Probar lápiz» a pantalla completa; la tinta rápida del plano se detiene mientras está abierta. */
    private fun abrirPruebaLapiz() {
        cerrarPopover(); actualizar(); cerrarVisor()
        plano.limpiarCapa("Probar lápiz"); plano.detenerTinta()
        val v = PruebaLapiz(context) { cerrarVisor() }
        visor = v; addView(v); requestLayout()
    }

    /** Barra compacta: en el celular siempre; en tableta cuando el usuario la recoge. */
    private val compacta get() = celular || !pl.prefs.barra

    private fun armarHerramientas(cel: Boolean) {
        celular = cel
        pTop.removeAllViews()
        for ((_, b) in herramientas) { (b.parent as? ViewGroup)?.removeView(b); pTop.addView(b) }
        pTop.addView(bInsertar)
        pTop.addView(Divisor(context))
        if (compacta) pTop.addView(bMuro)
        else {
            pTop.addView(bGrosor)
            pTop.addView(Divisor(context))
            for (b in refs) { (b.parent as? ViewGroup)?.removeView(b); pTop.addView(b) }
        }
        if (!cel) {
            bBarra.icono = if (pl.prefs.barra) "recoger" else "desplegar"
            bBarra.contentDescription = if (pl.prefs.barra) "Recoger la barra" else "Desplegar la barra"
            bBarra.invalidate(); pTop.addView(bBarra)
        }
    }

    private fun arrancar() {
        val k = Estilo.densidad
        pl.arrancar(plano.width / k.toDouble(), plano.height / k.toDouble(), hoja.shapes to hoja.nextId, pl.prefs)
        pl.undoS.addAll(hoja.undo); pl.redoS = ArrayList(hoja.redo)
        pl.elems = hoja.elems.toMutableList(); cargarCalco()
        hoja.vista?.let { pl.view = it.copy(); pl.render() }
        if (esEjemplo) aviso.mostrar("Plano de ejemplo · toca una cota para corregirla")
        actualizar()
    }

    /** La primera hoja de la primera libreta trae el plano de ejemplo de la web. */
    var esEjemplo = false

    // ---------- estado → controles (ui() de la web) ----------
    fun actualizar() {
        val e = pl.estadoUi()
        for ((t, b) in herramientas) b.activo = e.tool == t
        for (b in grosores) b.activo = Js.abs(b.th - e.grosorActivo) < 1e-6
        for (b in refs) b.activo = b.ref == e.refActiva
        bMuro.fijar(e.grosorActivo, e.refActiva); bMuro.activo = popoverTipo == "muro"
        bGrosor.fijar(e.grosorActivo); bGrosor.activo = popoverTipo == "grosor"
        bDeshacer.habilitado = e.puedeDeshacer; bRehacer.habilitado = e.puedeRehacer
        pSel.visibility = if (e.selVisible) VISIBLE else GONE
        selTxt.texto = e.selTexto ?: ""
        val esVano = e.modoSel == "vano"
        val esElem = e.modoSel == "elem"; val poniendo = e.modoSel == "colocar"; val esCuarto = e.modoSel == "cuarto"; val nada = esElem || poniendo || esCuarto
        bInsertar.activo = popoverTipo == "insertar" || e.colocando != null
        bEditar.visibility = if (esElem && e.elem != "simbolo") VISIBLE else GONE
        bEditar.contentDescription = when (e.elem) { "nota" -> "Editar la nota"; "eje" -> "Nombre del eje"; "mueble" -> "Medidas del mueble"; else -> "Valor del nivel" }
        if (bEditar.icono != (if (e.elem == "mueble") "regla" else "lapiz")) { bEditar.icono = if (e.elem == "mueble") "regla" else "lapiz"; bEditar.invalidate() }
        bAmueblar.visibility = if (e.esLocal) VISIBLE else GONE; bAmueblar.activo = popoverTipo == "amueblar"
        bFoto.visibility = if (esElem && e.elemFoto) VISIBLE else GONE
        bGirar.visibility = if (esElem && (e.elem == "simbolo" || e.elem == "mueble")) VISIBLE else GONE
        bOtro.visibility = if (esElem && (e.elem == "simbolo" || e.elem == "mueble")) VISIBLE else GONE
        bCara.visibility = if (e.puedeCambiarCara && e.modoSel != "punto" && !esVano && !nada) VISIBLE else GONE
        alcance.visibility = if (e.modoSel == "punto" || esVano || nada) GONE else VISIBLE
        // 2.4: barra de abajo agrupada. A la vista solo lo principal (puerta/ventana, local, medidas, editar);
        // el alcance, la cara, amueblar, abatir, bisagra, foto, girar y otro igual van en «Más».
        val enMas = opcionesMas(e)
        bMas.visibility = if (enMas.isNotEmpty()) VISIBLE else GONE; bMas.activo = popoverTipo == "mas"
        bVano.visibility = if (e.puedeVano) VISIBLE else GONE
        bLocal.visibility = if (e.esLocal) VISIBLE else GONE
        bMedidas.visibility = if (esVano) VISIBLE else GONE
        bAbatir.visibility = if (esVano && e.vanoAbatible) VISIBLE else GONE
        bMano.visibility = if (esVano && e.vanoAbatible) VISIBLE else GONE
        bVano.activo = popoverTipo == "vanos"; bLocal.activo = popoverTipo == "local"
        alcance.elegido = if (e.modoSel == "uno") "uno" else "todo"
        alcance.fijarOpciones(if (celular) listOf("todo" to "Todo", "uno" to "Este muro") else listOf("todo" to "Todo el trazo", "uno" to "Solo este muro"))
        alcance.anchoFijo = if (celular) 168 else 236
        selTxt.visibility = if (celular && e.modoSel != "punto" && !esVano && !nada && e.modoSel != "cuarto") GONE else VISIBLE
        for (v in listOf(bCara, alcance, bAmueblar, bAbatir, bMano, bFoto, bGirar, bOtro)) v.visibility = GONE
        selTxt.maxAncho = dp(if (celular) 150 else 240)
        bBorrar.visibility = if ((e.modoSel == "punto" && !e.puedeBorrarPunto) || poniendo || esCuarto) GONE else VISIBLE
        bBorrar.contentDescription = when (e.modoSel) { "punto" -> "Borrar punto"; "vano" -> "Borrar puerta o ventana"; "elem" -> "Borrar"; else -> "Borrar trazo" }
        bQuitar.contentDescription = if (poniendo) "Cancelar" else "Quitar selección"
        val ic = if (pl.prefs.cotas) "cotas" else "cotasNo"
        if (bCotas.icono != ic) { bCotas.icono = ic; bCotas.contentDescription = if (pl.prefs.cotas) "Ocultar cotas" else "Mostrar cotas"; bCotas.invalidate() }
        bAjustes.activo = popoverTipo == "ajustes"; bExportar.activo = popoverTipo == "exportar"
        val t = pl.teclado()
        if (pl.padVisible && t != null) {
            teclado.mostrar(t); teclado.visibility = VISIBLE
            if (t.aviso != null && t.aviso != ultimoAviso) aviso.mostrar(t.aviso!!)
            ultimoAviso = t.aviso
        } else { teclado.visibility = GONE; ultimoAviso = null }
        if (!pl.popVisible && popover != null) cerrarPopover()
        // batería: solo se vuelve a maquetar si cambió algo que mueve controles
        // (la visibilidad y los textos de cada control ya piden maquetar por su cuenta)
        val clave = Triple(pl.padPos, popoverTipo, pl.prefs.barra)
        if (clave != ultimaClave) { ultimaClave = clave; requestLayout() }
    }
    private var ultimaClave: Any? = null
    private var ultimoAviso: String? = null

    private fun tecla(k: String) {
        if (k == "cancel") pl.closePad(false) else pl.key(k)
        actualizar()
    }

    init {
        teclado.campos.alElegir = { pl.elegirCampo(it); actualizar() }
        teclado.ancla.alElegir = { pl.elegirAncla(it); actualizar() }
        teclado.ajuste.alElegir = { pl.elegirAjuste(it); actualizar() }
    }

    // ---------- popovers ----------
    private fun alternarPopover(tipo: String) {
        if (popoverTipo == tipo) { cerrarPopover(); actualizar(); return }
        cerrarPopover()
        val v: View = when (tipo) {
            "ajustes" -> PanelAjustes(context, pl.prefs, plano.permitirViwoods || EnoteViwoods().disponible() || BuildConfig.FLAVOR == "viwoods", plano.estadoTinta,
                alCambiar = { p ->
                    acciones.prefsCambiadas(p)
                    val v = p.tinta != "basica"
                    if (v != plano.permitirViwoods) { plano.permitirViwoods = v; panelAjustes?.estadoTinta(plano.estadoTinta) }
                },
                alHojaNueva = { cerrarPopover(); pl.hojaNueva(); actualizar() },
                alCotas = { pl.alternarCotas() },
                alCotas2 = { pl.render() },
                alRegistro = { cerrarPopover(); actualizar(); acciones.compartirRegistro() },
                calco = nombreCalco(), alCalco = { cerrarPopover(); alternarPopover("calco") },
                laser = acciones.estadoLaser(), laserConectado = acciones.laserConectado(),
                alLaser = { acciones.alternarLaser(); panelAjustes?.estadoLaser(acciones.estadoLaser(), acciones.laserConectado()) },
                respaldo = true, alCarpeta = { cerrarPopover(); actualizar(); acciones.elegirCarpetaRespaldo() },
                alLapiz = { plano.ajustesLapizCambiados() }, alProbarLapiz = { abrirPruebaLapiz() },
                alRespaldar = { cerrarPopover(); actualizar(); guardarAhora { acciones.respaldar(libreta.id, true) } }).also { panelAjustes = it }
            "exportar" -> {
                val n = "${libreta.nombre} - ${hoja.nombre}"
                val ops = ArrayList<Triple<String, String?, () -> Unit>>()
                for (f in listOf("dxf", "dwg")) if (f == "dxf" || Exportar.hayDwg) {
                    val F = f.uppercase()
                    ops.add(Triple("Guardar $F", "dxf", { cerrarPopover(); actualizar(); acciones.exportar(pl, n, f, false) }))
                    ops.add(Triple("Compartir $F", "share", { cerrarPopover(); actualizar(); acciones.exportar(pl, n, f, true) }))
                }
                ops.add(Triple("PDF a escala…", "doc", { cerrarPopover(); alternarPopover("pdf") }))
                if (pl.elems.any { it.tipo == "nota" && it.foto.isNotEmpty() }) ops.add(Triple("Compartir fotos de las notas", "foto", { cerrarPopover(); actualizar(); compartirFotos(n) }))
                Menu(context, "Exportar · 1 unidad = 1 m", ops)
            }
            "grosor" -> PanelMuro(context, grosores, null)
            "vanos" -> Menu(context, "Poner en este muro", Vano.TIPOS.map { (t, n, _) ->
                Triple(n, if (Vano.esVentana(t)) "ventana" else "puerta", { cerrarPopover(); pl.agregarVano(t); actualizar() }) })
            "local" -> menuLocal()
            "mas" -> Menu(context, null, opcionesMas())
            "pdf" -> PanelPdf(context, pl) { hj, esc, compartir ->
                cerrarPopover(); actualizar()
                if (pl.shapes.isEmpty() && pl.elems.isEmpty()) aviso.mostrar("Aún no hay trazos")
                else try { acciones.entregar(Pdf.bytes(pl, hj, esc, libreta.nombre, hoja.nombre), Exportar.nombreArchivo("${libreta.nombre} - ${hoja.nombre}", "pdf"), "pdf", compartir) }
                catch (e: Throwable) { Registro.log("PDF falló: $e"); aviso.mostrar("No se pudo hacer el PDF") }
            }
            "amueblar" -> PanelMuebles(context, pl.espacioDelLocal()) { clave -> cerrarPopover(); pl.prepararColocar("mueble:$clave"); actualizar() }
            "insertar" -> PanelInsertar(context) { que -> cerrarPopover(); pl.prepararColocar(que); actualizar() }
            "calco" -> {
                val otras = libretas.info(libreta.id)?.hojas?.filter { it.id != hoja.id } ?: emptyList()
                val ops = ArrayList<Triple<String, String?, () -> Unit>>()
                ops.add(Triple("Sin calco" + (if (hoja.calco == null) "  ✓" else ""), "x", { cerrarPopover(); fijarCalco(null) }))
                for (o in otras) ops.add(Triple(o.nombre + (if (hoja.calco == o.id) "  ✓" else ""), "calco", { cerrarPopover(); fijarCalco(o.id) }))
                Menu(context, if (otras.isEmpty()) "Agrega otra hoja a la libreta para calcarla" else "Ver otra planta en gris debajo", ops)
            }
            else -> PanelMuro(context, grosores, refs)
        }
        popover = v; popoverTipo = tipo; pl.popVisible = true
        addView(v, childCount - 1)
        actualizar()
    }

    /** Opciones agrupadas en «Más» para la selección actual: (texto, icono, acción). */
    private fun opcionesMas(e: trazario.core.EstadoUi = pl.estadoUi()): List<Triple<String, String?, () -> Unit>> {
        val ops = ArrayList<Triple<String, String?, () -> Unit>>()
        val esVano = e.modoSel == "vano"; val esElem = e.modoSel == "elem"
        if (e.modoSel == "todo" || e.modoSel == "uno") {
            val uno = e.modoSel == "uno"
            ops.add(Triple("Grosor y referencia a todo el trazo" + (if (!uno) "  ✓" else ""), null, { cerrarPopover(); pl.elegirAlcance("todo"); actualizar() }))
            ops.add(Triple("Grosor y referencia solo a este muro" + (if (uno) "  ✓" else ""), null, { cerrarPopover(); pl.elegirAlcance("uno"); actualizar() }))
            if (e.puedeCambiarCara) ops.add(Triple("Cambiar cara del muro", "cara", { cerrarPopover(); pl.cambiarCara(); actualizar() }))
        }
        if (e.esLocal) ops.add(Triple("Amueblar este local", "mueble", { cerrarPopover(); alternarPopover("amueblar") }))
        if (esVano && e.vanoAbatible) {
            ops.add(Triple("Abrir hacia el otro lado", "abatir", { cerrarPopover(); pl.abatirVano(); actualizar() }))
            ops.add(Triple("Bisagra del otro lado", "mano", { cerrarPopover(); pl.manoVano(); actualizar() }))
        }
        if (esElem && e.elemFoto) ops.add(Triple("Ver la foto", "foto", { cerrarPopover(); pl.selElemento()?.foto?.takeIf { it.isNotEmpty() }?.let { verFoto(it) } }))
        if (esElem && (e.elem == "simbolo" || e.elem == "mueble")) {
            ops.add(Triple("Girar 90°", "girar", { cerrarPopover(); pl.girarElem(); actualizar() }))
            ops.add(Triple("Poner otro igual", "plus", { cerrarPopover(); pl.otroIgual(); actualizar() }))
        }
        return ops
    }

    /** Nombres de local frecuentes, otro nombre con el teclado del sistema (es texto, no medida) y la altura. */
    private fun menuLocal(): View {
        val nombres = listOf("Sala", "Comedor", "Cocina", "Recámara", "Baño", "Vestíbulo", "Terraza", "Cochera", "Closet", "Estudio", "Pasillo", "Patio")
        val ops = ArrayList<Triple<String, String?, () -> Unit>>()
        ops.add(Triple("Altura de piso a plafón", "regla", { cerrarPopover(); pl.medirAltura(); actualizar() }))
        ops.add(Triple("Otro nombre…", "lapiz", { cerrarPopover(); actualizar(); pedirNombre(pl.nombreLocalElegido()) }))
        if (pl.nombreLocalElegido().isNotEmpty()) ops.add(Triple("Quitar nombre", "x", { cerrarPopover(); pl.nombrarLocal(""); actualizar() }))
        val m = Menu(context, "Local", ops)
        // los nombres van en una cuadrícula de botones de texto, arriba de las opciones
        val rejilla = RejillaNombres(context, nombres) { n -> cerrarPopover(); pl.nombrarLocal(n); actualizar() }
        m.addView(rejilla, 1, android.widget.LinearLayout.LayoutParams(-1, -2))
        return m
    }

    private fun pedirNombre(inicial: String) = pedirTexto("Nombre del local", inicial) { pl.nombrarLocal(it); actualizar() }

    private fun pedirTexto(titulo: String, inicial: String, listo: (String) -> Unit) {
        cerrarCapa()
        val d = DialogoNombre(context, titulo, inicial, listo) { cerrarCapa() }
        capa = d; addView(d, childCount - 1); requestLayout()
    }

    // ---------- notas con foto ----------
    private val carpetaFotos get() = libretas.fotos(libreta.id)

    private fun abrirNota(id: Int) {
        val e = pl.elems.firstOrNull { it.id == id } ?: return
        cerrarCapa()
        val d = DialogoNota(context, "Nota ${pl.numeroNota(e)}", e.texto, e.foto, carpetaFotos, acciones.hayCamara(),
            pedirFoto = { cam, listo -> acciones.pedirFoto(carpetaFotos, cam, listo) },
            verFoto = { verFoto(it) },
            alAceptar = { t, f -> pl.cambiarNota(id, t, f); actualizar() }) { cerrarCapa() }
        capa = d; addView(d, childCount - 1); requestLayout()
    }

    /** La foto a pantalla completa, encima de todo (también del diálogo de la nota). */
    private var visor: View? = null
    private fun verFoto(nombre: String) {
        cerrarVisor()
        val v = VisorFoto(context, java.io.File(carpetaFotos, nombre)) { cerrarVisor() }
        visor = v; addView(v); requestLayout()
    }
    private fun cerrarVisor() { val v = visor; v?.let { removeView(it) }; visor = null; if (v is PruebaLapiz && plano.listo) plano.iniciarTinta() }

    private fun compartirFotos(nombre: String) {
        val notas = pl.elems.filter { it.tipo == "nota" }.sortedBy { it.id }
        val arch = notas.mapIndexedNotNull { i, e ->
            val f = java.io.File(carpetaFotos, e.foto); if (e.foto.isEmpty() || !f.isFile) null
            else try { Exportar.temporal(context, Exportar.nombreArchivo("$nombre - Nota ${i + 1}", "jpg"), f.readBytes()) } catch (_: Exception) { null }
        }
        if (arch.isEmpty()) { aviso.mostrar("No hay fotos"); return }
        Exportar.compartir(context, arch, "image/jpeg")
    }

    // ---------- calco de otra planta ----------
    private fun nombreCalco(): String = hoja.calco?.let { c -> libretas.info(libreta.id)?.hojas?.firstOrNull { it.id == c }?.nombre } ?: "Ninguna"
    private fun cargarCalco() {
        val c = hoja.calco
        pl.calco = if (c == null || c == hoja.id) emptyList() else try { libretas.cargarHoja(libreta.id, c).shapes } catch (_: Exception) { emptyList() }
    }
    private fun fijarCalco(id: String?) {
        hoja.calco = id; cargarCalco(); pl.render(); guardarPronto(); actualizar()
        aviso.mostrar(if (id == null) "Sin calco" else "Calco: ${nombreCalco()} en gris")
    }
    private fun cerrarCapa() { capa?.let { removeView(it) }; capa = null }

    private fun cerrarPopover() {
        val v = popover ?: return
        if (v is PanelMuro) { removeView(v); armarHerramientas(celular) } else removeView(v)
        popover = null; popoverTipo = ""; panelAjustes = null; pl.popVisible = false
    }

    // ---------- maquetación (posiciones del CSS) ----------
    override fun onMeasure(w: Int, hh: Int) {
        val W = MeasureSpec.getSize(w); val H = MeasureSpec.getSize(hh)
        setMeasuredDimension(W, H)
        val cel = W / Estilo.densidad < 600
        if (cel != celular && popoverTipo != "muro" && popoverTipo != "grosor") armarHerramientas(cel)
        plano.measure(MeasureSpec.makeMeasureSpec(W, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(H, MeasureSpec.EXACTLY))
        for (v in listOf(pHist, pTop, pDoc, pZoom, pSel)) v.measure(0, 0)
        teclado.measure(0, 0)
        popover?.let { p ->
            val ancho = when (popoverTipo) { "ajustes" -> 340; "exportar", "vanos", "calco" -> 300; "mas" -> 340; "pdf" -> 360; "local", "insertar", "amueblar" -> 340; else -> 380 }
            val alMinimo = popoverTipo == "muro" || popoverTipo == "grosor"
            p.measure(MeasureSpec.makeMeasureSpec(Math.min(dp(ancho), W - dp(24)), if (alMinimo) MeasureSpec.AT_MOST else MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(H - dp(140), MeasureSpec.AT_MOST))
        }
        capa?.measure(MeasureSpec.makeMeasureSpec(W, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(H, MeasureSpec.EXACTLY))
        visor?.measure(MeasureSpec.makeMeasureSpec(W, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(H, MeasureSpec.EXACTLY))
        aviso.maxWidth = (W * .9f).toInt(); aviso.measure(MeasureSpec.makeMeasureSpec((W * .9f).toInt(), MeasureSpec.AT_MOST), 0)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val W = r - l; val H = b - t; val angosta = W / Estilo.densidad <= 820
        plano.layout(0, 0, W, H)
        fun pon(v: View, x: Int, y: Int) = v.layout(x, y, x + v.measuredWidth, y + v.measuredHeight)
        val arriba = dp(if (angosta) 68 else 12)
        pon(pTop, (W - pTop.measuredWidth) / 2, dp(12))
        pon(pHist, dp(12), arriba)
        pon(pDoc, W - dp(12) - pDoc.measuredWidth, arriba)
        pon(pZoom, W - dp(12) - pZoom.measuredWidth, H - dp(12) - pZoom.measuredHeight)
        // 2.4: la barra de abajo nunca se encima con el zoom: se corre a la izquierda y, si no cabe, sube sobre él
        run {
            var x = (W - pSel.measuredWidth) / 2; var y = H - dp(12) - pSel.measuredHeight
            val limite = pZoom.left - dp(8)
            if (x + pSel.measuredWidth > limite) x = limite - pSel.measuredWidth
            if (x < dp(12)) { x = ((W - pSel.measuredWidth) / 2).coerceAtLeast(dp(12)); y = pZoom.top - dp(8) - pSel.measuredHeight }
            pon(pSel, x, y)
        }
        pl.padPos?.let { (x, y) -> pon(teclado, (x * Estilo.densidad).toInt(), (y * Estilo.densidad).toInt()) } ?: pon(teclado, -10000, 0)
        popover?.let { p ->
            when (popoverTipo) {
                "muro" -> pon(p, ((W - p.measuredWidth) / 2).coerceAtLeast(dp(12)), pTop.bottom + dp(8))
                // la lista de grosores cuelga de su botón
                // los menús de la selección salen arriba de su pastilla
                "vanos", "local", "amueblar", "mas" -> pon(p, ((W - p.measuredWidth) / 2).coerceAtLeast(dp(12)), (pSel.top - dp(8) - p.measuredHeight).coerceAtLeast(dp(12)))
                "grosor" -> pon(p, (pTop.left + bGrosor.left + bGrosor.width / 2 - p.measuredWidth / 2).coerceIn(dp(12), W - dp(12) - p.measuredWidth), pTop.bottom + dp(8))
                "insertar" -> pon(p, (pTop.left + bInsertar.left + bInsertar.width / 2 - p.measuredWidth / 2).coerceIn(dp(12), W - dp(12) - p.measuredWidth), pTop.bottom + dp(8))
                else -> pon(p, W - dp(12) - p.measuredWidth, if (angosta) dp(124) else dp(68))
            }
        }
        pon(aviso, (W - aviso.measuredWidth) / 2, H - dp(76) - aviso.measuredHeight)
        capa?.layout(0, 0, W, H)
        visor?.layout(0, 0, W, H)
    }

    /** Rectángulos de los controles visibles (px locales del lienzo), para la entrada directa del lápiz. */
    private fun zonas(): List<Rect> = listOfNotNull(pHist, pTop, pDoc, pZoom, pSel, teclado, popover, capa, visor).filter { it.visibility == VISIBLE && it.width > 0 }
        .map { Rect(it.left, it.top, it.right, it.bottom) }

    // ---------- guardar ----------
    private val tareaGuardar = Runnable { guardarAhora() }
    private fun guardarPronto() { h.removeCallbacks(tareaGuardar); h.postDelayed(tareaGuardar, 500) }

    fun guardarAhora(despues: (() -> Unit)? = null) {
        h.removeCallbacks(tareaGuardar)
        if (!plano.listo) { despues?.invoke(); return }
        val copia = Formato.Hoja(hoja.id, hoja.nombre, deepCopy(pl.shapes), pl.nextId, Vista(pl.view.x, pl.view.y, pl.view.z),
            ArrayList(pl.undoS.takeLast(Formato.HISTORIAL)), ArrayList(pl.redoS.takeLast(Formato.HISTORIAL)), hoja.creada,
            elems = pl.elems.toMutableList(), calco = hoja.calco)
        guardador.execute {
            try { libretas.guardarHoja(libreta.id, copia) } catch (e: Exception) { Registro.log("Guardar falló: $e") }
            if (despues != null) h.post(despues)
        }
    }

    fun salir() { if (pl.ed != null) pl.closePad(true); acciones.volver() }

    /** Atrás del sistema: cierra lo que esté abierto, y si no hay nada, vuelve a la libreta. */
    fun atras(): Boolean {
        when {
            visor != null -> cerrarVisor()
            capa != null -> cerrarCapa()
            pl.padVisible -> { pl.closePad(false); actualizar() }
            popover != null -> { cerrarPopover(); actualizar() }
            else -> salir()
        }
        return true
    }

    fun tecla(code: Int, e: KeyEvent): Boolean {
        val k = when (code) {
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> ('0' + (code - KeyEvent.KEYCODE_0)).toString()
            in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> ('0' + (code - KeyEvent.KEYCODE_NUMPAD_0)).toString()
            KeyEvent.KEYCODE_PERIOD, KeyEvent.KEYCODE_NUMPAD_DOT -> "."
            KeyEvent.KEYCODE_COMMA, KeyEvent.KEYCODE_NUMPAD_COMMA -> ","
            KeyEvent.KEYCODE_DEL -> "Backspace"
            KeyEvent.KEYCODE_FORWARD_DEL -> "Delete"
            KeyEvent.KEYCODE_MINUS, KeyEvent.KEYCODE_NUMPAD_SUBTRACT -> "-"
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> "Enter"
            KeyEvent.KEYCODE_ESCAPE -> "Escape"
            KeyEvent.KEYCODE_Z -> "z"
            else -> return false
        }
        val usada = pl.teclaFisica(k, e.isCtrlPressed, e.isShiftPressed)
        if (usada) actualizar()
        return usada
    }

    fun pausar() { guardarAhora(); plano.limpiarCapa("pausa"); plano.detenerTinta() }

    /** El distanciómetro cambió de estado: se ve en Ajustes y, si se conecta o se pierde, en un aviso. */
    fun estadoLaser(e: String) {
        panelAjustes?.estadoLaser(e, acciones.laserConectado())
        if (e.startsWith("Conectado")) aviso.mostrar("$e · toca una cota y mide")
        else if (e.startsWith("No se") || e.startsWith("Enciende")) aviso.mostrar(e)
    }
    fun reanudar() { if (plano.listo && visor !is PruebaLapiz) plano.iniciarTinta() }

    /** Cuadrícula de nombres de local: botones de texto de 44 dp, tres por fila. */
    private class RejillaNombres(ctx: Context, val nombres: List<String>, val alElegir: (String) -> Unit) : ViewGroup(ctx) {
        private val cols = 3
        init { for (n in nombres) addView(object : Control(ctx, n) {
            val t = Estilo.texto(14f, Estilo.INK, Estilo.sistemaMedio).apply { textAlign = Paint.Align.CENTER }
            override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), dp(44))
            override fun onDraw(c: Canvas) {
                val r = android.graphics.RectF(dp(2f), dp(2f), width - dp(2f), height - dp(2f))
                val q = Paint(Paint.ANTI_ALIAS_FLAG); q.color = if (apretado) Estilo.G2 else Estilo.G3; c.drawRoundRect(r, dp(10f), dp(10f), q)
                val fm = t.fontMetrics; c.drawText(n, width / 2f, height / 2f - (fm.ascent + fm.descent) / 2, t)
            }
        }.apply { alTocar = { alElegir(n) } }) }
        override fun onMeasure(w: Int, h: Int) {
            val W = MeasureSpec.getSize(w); val cw = (W - dp(28)) / cols
            for (i in 0 until childCount) getChildAt(i).measure(MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY), 0)
            setMeasuredDimension(W, ((childCount + cols - 1) / cols) * dp(44) + dp(8))
        }
        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            val cw = (width - dp(28)) / cols
            for (i in 0 until childCount) { val v = getChildAt(i); val x = dp(14) + (i % cols) * cw; val y = dp(4) + (i / cols) * dp(44); v.layout(x, y, x + cw, y + dp(44)) }
        }
    }

    /** Botón con el grosor actual (muestra achurada y medida) y una flecha: abre la lista de grosores. */
    private class BotonGrosorGrupo(ctx: Context) : Control(ctx, "Grosor del muro") {
        private var th = 0.0
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val txt = Estilo.texto(10.5f, Estilo.INK, Estilo.sistemaSemi).apply { textAlign = Paint.Align.CENTER }
        fun fijar(t: Double) { if (t != th) { th = t; invalidate() } }
        override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(dp(60), dp(44))
        override fun onDraw(c: Canvas) {
            val r = android.graphics.RectF(0f, 0f, width.toFloat(), height.toFloat())
            if (activo || apretado) { p.style = Paint.Style.FILL; p.color = if (activo) Estilo.INK else Estilo.G3; c.drawRoundRect(r, dp(10f), dp(10f), p) }
            val col = if (activo) Estilo.BLANCO else Estilo.INK
            val cx = width / 2f - dp(5f)
            val baseTxt = height - dp(5f) - txt.descent()
            val cy = (dp(7f) + baseTxt + txt.ascent()) / 2
            val w = dp(26f); val hh = if (th <= 0.0) dp(2f) else dp((4 + (th - .10) * 40).toFloat().coerceIn(4f, 12f))
            val m = android.graphics.RectF(cx - w / 2, cy - hh / 2, cx + w / 2, cy + hh / 2)
            p.color = col
            if (th <= 0.0) { p.style = Paint.Style.FILL; c.drawRect(m, p) }
            else {
                c.save(); c.clipRect(m); p.style = Paint.Style.STROKE; p.strokeWidth = dp(1f)
                val paso = dp(3.2f) * 1.4142f; var t = m.left - m.height()
                while (t < m.right + m.height()) { c.drawLine(t, m.bottom, t + m.height(), m.top, p); t += paso }
                c.restore(); val q = android.graphics.RectF(m); q.inset(dp(.5f), dp(.5f)); c.drawRect(q, p)
            }
            val et = when { th < 0 -> "Mixto"; th == 0.0 -> "Línea"; else -> "${Js.numToString(Js.round(th * 100))} cm" }
            txt.color = col; c.drawText(et, cx, baseTxt, txt)
            // flecha hacia abajo: hay más opciones
            Iconos.dibujar(c, "abajo", width - dp(9f), height / 2f, dp(14f), col, 2f)
        }
    }

    /** Botón de muro del celular: muestra el grosor y la referencia actuales y abre su tarjeta. */
    private class BotonMuro(ctx: Context) : Control(ctx, "Grosor y referencia del muro") {
        private var th = 0.0; private var ref: String? = "i"
        private val txt = Estilo.texto(10.5f, Estilo.INK, Estilo.sistemaSemi).apply { textAlign = Paint.Align.CENTER }
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun fijar(t: Double, r: String?) { if (t != th || r != ref) { th = t; ref = r; invalidate() } }
        override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(dp(64), dp(44))
        override fun onDraw(c: Canvas) {
            val r = android.graphics.RectF(0f, 0f, width.toFloat(), height.toFloat())
            if (activo || apretado) { p.color = if (activo) Estilo.INK else Estilo.G3; c.drawRoundRect(r, dp(10f), dp(10f), p) }
            val col = if (activo) Estilo.BLANCO else Estilo.INK
            Iconos.referencia(c, ref ?: "c", width / 2f, dp(13f), dp(18f), col)
            val et = when { th < 0 -> "Mixto"; th == 0.0 -> "Línea"; else -> "${Js.numToString(Js.round(th * 100))} cm" }
            txt.color = col; c.drawText(et, width / 2f, height - dp(5f) - txt.descent(), txt)
        }
    }
}
