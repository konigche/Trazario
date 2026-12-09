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
import trazario.core.Muebles
import trazario.core.Plano
import trazario.core.Prefs
import trazario.core.Vano
import trazario.core.Vista
import trazario.core.deepCopy
import java.util.concurrent.Executors

/**
 * La pantalla de la hoja: el lienzo y, encima, sus controles flotantes (2.5, reorganizados):
 * - arriba a la izquierda: libreta, deshacer y rehacer;
 * - herramientas (lápiz, mover, borrador, biblioteca y muro): arriba al centro en tableta, abajo en el celular;
 * - arriba a la derecha: el menú ☰ (exportar, vista, hoja y ajustes);
 * - abajo: la barra de lo elegido, con acciones con nombre; el zoom en tableta.
 * Además el teclado flotante, los paneles y el aviso.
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
        /** Guarda (selector de archivos) o comparte un archivo ya hecho. */
        fun entregar(datos: ByteArray, archivo: String, formato: String, compartir: Boolean)
        /** Distanciómetro láser: conectar (busca) o desconectar, y su estado. */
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

    // arriba a la izquierda: libreta e historial
    private val bLibreta = BotonIcono(ctx, "libreta", "Volver a la libreta")
    private val bDeshacer = BotonIcono(ctx, "undo", "Deshacer")
    private val bRehacer = BotonIcono(ctx, "redo", "Rehacer")
    private val pHist = Pastilla(ctx)
    // herramientas
    private val herramientas = listOf("pen" to BotonIcono(ctx, "pen", "Lápiz"), "pan" to BotonIcono(ctx, "hand", "Mover"), "erase" to BotonIcono(ctx, "erase", "Borrador"))
    private val grosores = listOf(0.0 to ("Línea" to 2f), .10 to ("10" to 4f), .12 to ("12" to 5f), .15 to ("15" to 6f), .20 to ("20" to 8f), .25 to ("25" to 10f), .30 to ("30" to 12f))
        .map { (t, e) -> BotonGrosor(ctx, t, e.first, e.second) }
    private val refs = listOf(BotonRef(ctx, "i", "Int", "Referencia en la cara interior"), BotonRef(ctx, "c", "Eje", "Referencia en el eje"), BotonRef(ctx, "e", "Ext", "Referencia en la cara exterior"))
    /** Divisor antes de Int/Eje/Ext: se esconde con ellos cuando se dibuja con línea (sin grosor no hay cara). */
    private val divRefs = Divisor(ctx)
    private val bMuro = BotonMuro(ctx)
    /** Los 7 grosores agrupados en un botón (muestra el actual y abre la lista), para que la barra quepa. */
    private val bGrosor = BotonGrosorGrupo(ctx)
    /** Recoge o despliega la barra (en tableta): recogida queda como la del celular, con el botón de muro. */
    private val bBarra = BotonIcono(ctx, "recoger", "Recoger la barra")
    /** 2.5: la biblioteca (muebles, vegetación, símbolos y anotaciones; en alzado, fachada, entorno y niveles). */
    private val bBiblioteca = BotonIcono(ctx, "biblioteca", "Biblioteca: muebles, vegetación, símbolos y anotaciones")
    private val pTop = Pastilla(ctx)
    // arriba a la derecha: el menú ☰
    private val bMenu = BotonIcono(ctx, "menu", "Menú: exportar, vista, hoja y ajustes")
    private val pMenu = Pastilla(ctx)
    private val pZoom = Pastilla(ctx)
    // la barra de lo elegido: acciones con nombre (las que no quepan van en «Más»)
    private val barra = BarraSeleccion(ctx)
    /** A qué se aplican el grosor y la referencia del trazo elegido: a todo el trazo o solo al muro tocado. */
    private val alcance = Segmentado(ctx, listOf("todo" to "Todo el trazo", "uno" to "Solo este muro"), chico = true).apply { anchoFijo = 236 }
    private val aVano = BotonAccion(ctx, "puerta", "Vanos")
    private val aLocal = BotonAccion(ctx, "local", "Local")
    private val aCara = BotonAccion(ctx, "cara", "Cara")
    private val aMedidas = BotonAccion(ctx, "regla", "Medidas")
    private val aAbatir = BotonAccion(ctx, "abatir", "Abatir")
    private val aMano = BotonAccion(ctx, "mano", "Bisagra")
    private val aEditar = BotonAccion(ctx, "lapiz", "Editar")
    private val aFoto = BotonAccion(ctx, "foto", "Foto")
    private val aGirar = BotonAccion(ctx, "girar", "Girar")
    private val aDuplicar = BotonAccion(ctx, "duplicar", "Duplicar")
    private val aAlargar = BotonAccion(ctx, "alargar", "Alargar")
    private val aRedondear = BotonAccion(ctx, "redondear", "Redondear")
    private val aEsquina = BotonAccion(ctx, "esquina", "Esquina")
    private val aDiagonal = BotonAccion(ctx, "diagonal", "Diagonal")
    private val aBorrar = BotonAccion(ctx, "trash", "Borrar", peligro = true)
    /** Capa a pantalla completa (diálogo de nombre); el lápiz no dibuja debajo. */
    private var capa: View? = null
    // teclado, paneles, aviso
    private val teclado = Teclado(ctx) { k -> tecla(k) }
    private var popover: View? = null
    private var popoverTipo = ""
    private var panelAjustes: PanelAjustes? = null
    private val aviso = Aviso(ctx)
    private var celular = false
    /** En tableta angosta la barra desplegada no cabe entre las de los lados: se recoge sola (nunca se encima). */
    private var recogidaSola = false

    init {
        clipChildren = false
        pl.prefs = prefs.copy(); pl.curRef = prefs.ref; pl.curTh = grosorSesion
        pl.clase = hoja.clase
        // en un alzado se dibuja con línea (los muros con grosor son de planta y de corte)
        if (hoja.clase == "alzado") pl.curTh = 0.0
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
        bBiblioteca.alTocar = { if (pl.colocando != null && popoverTipo != "biblioteca") { pl.prepararColocar(null) }; alternarPopover("biblioteca") }
        armarHerramientas(false)
        pMenu.addView(bMenu)
        bMenu.alTocar = { alternarPopover("menu") }
        val zOut = BotonIcono(ctx, "minus", "Alejar"); val fit = BotonIcono(ctx, "fit", "Encuadrar"); val zIn = BotonIcono(ctx, "plus", "Acercar")
        pZoom.addView(zOut); pZoom.addView(fit); pZoom.addView(zIn)
        zOut.alTocar = { pl.alejar() }; zIn.alTocar = { pl.acercar() }; fit.alTocar = { encuadrar() }
        // la barra de lo elegido: en orden de pantalla, con su prioridad (la mayor se queda a la vista)
        barra.titulo.maxAncho = dp(280)
        barra.agregar(alcance, 40); barra.agregar(aVano, 90); barra.agregar(aLocal, 85); barra.agregar(aCara, 50)
        barra.agregar(aMedidas, 95); barra.agregar(aAbatir, 60); barra.agregar(aMano, 55)
        barra.agregar(aEditar, 95); barra.agregar(aFoto, 70); barra.agregar(aGirar, 60); barra.agregar(aDuplicar, 65)
        barra.agregar(aAlargar, 80); barra.agregar(aRedondear, 80); barra.agregar(aEsquina, 82); barra.agregar(aDiagonal, 75)
        barra.agregar(aBorrar, 100)
        barra.mas.alTocar = { alternarPopover("mas") }
        barra.cerrar.alTocar = { cerrarPopover(); pl.quitarSeleccion(); actualizar() }
        aEditar.alTocar = { val el = pl.selElemento(); when (el?.tipo) {
            "nota" -> pl.editarNota()
            "eje" -> pedirTexto("Nombre del eje", el.texto) { pl.nombrarEje(it); actualizar() }
            "corte" -> pedirTexto("Letra del corte", el.texto) { pl.nombrarEje(it); actualizar() }
            "nivel", "nivelz" -> { cerrarPopover(); pl.medirNivel(); actualizar() }
            "mueble" -> { cerrarPopover(); pl.medirMueble(); actualizar() } } }
        aFoto.alTocar = { pl.selElemento()?.foto?.takeIf { it.isNotEmpty() }?.let { verFoto(it) } }
        aGirar.alTocar = { pl.girarElem(); actualizar() }
        aDuplicar.alTocar = { pl.otroIgual(); actualizar() }
        aAlargar.alTocar = { pl.alargar(); actualizar() }
        aRedondear.alTocar = { pl.pedirRadio(); actualizar() }
        aEsquina.alTocar = { pl.unirEsquina(); actualizar() }
        aDiagonal.alTocar = { pl.pedirDiagonal(); actualizar() }
        pl.alNota = { e -> h.post { abrirNota(e.id) } }
        aVano.alTocar = { alternarPopover("vanos") }
        aLocal.alTocar = { alternarPopover("local") }
        aMedidas.alTocar = { cerrarPopover(); pl.medirVano(); actualizar() }
        aAbatir.alTocar = { pl.abatirVano(); actualizar() }
        aMano.alTocar = { pl.manoVano(); actualizar() }
        aCara.alTocar = { pl.cambiarCara(); actualizar() }
        alcance.alElegir = { pl.elegirAlcance(it); actualizar() }
        aBorrar.alTocar = { cerrarPopover(); when (pl.estadoUi().modoSel) { "punto" -> pl.borrarPunto(); "vano" -> pl.borrarVano(); "elem" -> pl.borrarElem(); else -> pl.borrarSeleccion() }; actualizar() }
        bLibreta.alTocar = { salir() }
        bDeshacer.alTocar = { pl.deshacer() }; bRehacer.alTocar = { pl.rehacer() }
        teclado.alArrastrar = { x, y -> pl.moverPad(x / Estilo.densidad.toDouble(), y / Estilo.densidad.toDouble()); requestLayout() }
        for (v in listOf(pHist, pTop, pMenu, pZoom, barra, teclado)) addView(v)
        addView(aviso)
        barra.visibility = GONE; teclado.visibility = GONE

        pl.alUi = { actualizar() }
        pl.alAviso = { aviso.mostrar(it) }
        pl.alGuardar = { guardarPronto() }
        pl.alPrefs = { acciones.prefsCambiadas(it) }
        plano.zonasExcluidas = { zonas() }
        plano.permitirViwoods = prefs.tinta != "basica"
        plano.alListo = { arrancar() }
        plano.alClicBoton = { acc -> clicBoton(acc) }
    }

    private fun encuadrar() { pl.fit(); plano.limpiezaProfunda("encuadrar") }

    /** M5: clic del botón del lápiz en el aire (Ajustes → Lápiz y pantalla). */
    private fun clicBoton(acc: String) {
        when (acc) {
            "deshacer" -> pl.deshacer()
            "rehacer" -> pl.rehacer()
            "borrador" -> pl.elegirHerramienta(if (pl.tool == "erase") "pen" else "erase")
            "mano" -> pl.elegirHerramienta(if (pl.tool == "pan") "pen" else "pan")
            "orto" -> { pl.prefs.orto = !pl.prefs.orto; acciones.prefsCambiadas(pl.prefs); aviso.mostrar(if (pl.prefs.orto) "Orto encendido" else "Orto apagado") }
            "encuadrar" -> encuadrar()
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

    /** Barra compacta: en el celular siempre; en tableta cuando el usuario la recoge o cuando no cabe desplegada. */
    private val compacta get() = celular || !pl.prefs.barra || recogidaSola

    private fun armarHerramientas(cel: Boolean) {
        celular = cel
        pTop.removeAllViews()
        for ((_, b) in herramientas) { (b.parent as? ViewGroup)?.removeView(b); pTop.addView(b) }
        pTop.addView(Divisor(context))
        pTop.addView(bBiblioteca)
        pTop.addView(Divisor(context))
        if (compacta) pTop.addView(bMuro)
        else {
            pTop.addView(bGrosor)
            (divRefs.parent as? ViewGroup)?.removeView(divRefs); pTop.addView(divRefs)
            for (b in refs) { (b.parent as? ViewGroup)?.removeView(b); pTop.addView(b) }
        }
        if (!cel && !recogidaSola) {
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
        else if (pl.shapes.isEmpty() && pl.elems.isEmpty() && hoja.clase != "planta")
            aviso.mostrar(if (hoja.clase == "alzado") "Alzado · dibuja la fachada y pon el terreno desde la biblioteca" else "Corte · dibuja muros y losas con grosor y pon el terreno desde la biblioteca")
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
        val conCara = if (e.grosorActivo == 0.0) GONE else VISIBLE
        if (divRefs.visibility != conCara) { divRefs.visibility = conCara; for (b in refs) b.visibility = conCara }
        bMuro.fijar(e.grosorActivo, e.refActiva); bMuro.activo = popoverTipo == "muro"
        bGrosor.fijar(e.grosorActivo); bGrosor.activo = popoverTipo == "grosor"
        bDeshacer.habilitado = e.puedeDeshacer; bRehacer.habilitado = e.puedeRehacer
        bBiblioteca.activo = popoverTipo == "biblioteca" || e.colocando != null
        bMenu.activo = popoverTipo == "menu" || popoverTipo == "ajustes" || popoverTipo == "calco" || popoverTipo == "pdf"

        // la barra de lo elegido
        barra.visibility = if (e.selVisible) VISIBLE else GONE
        barra.titulo.texto = e.selTexto ?: ""
        val esVano = e.modoSel == "vano"; val esElem = e.modoSel == "elem"; val poniendo = e.modoSel == "colocar"; val esCuarto = e.modoSel == "cuarto"
        val trazo = e.modoSel == "todo" || e.modoSel == "uno"
        fun ver(v: View, si: Boolean) { val q = if (si) VISIBLE else GONE; if (v.visibility != q) v.visibility = q }
        ver(alcance, trazo); ver(aVano, e.puedeVano); ver(aLocal, e.esLocal); ver(aCara, trazo && e.puedeCambiarCara)
        ver(aMedidas, esVano); ver(aAbatir, esVano && e.vanoAbatible); ver(aMano, esVano && e.vanoAbatible)
        val el = e.elem
        val gira = esElem && (el == "simbolo" || el == "corte" || (el == "mueble" && Muebles.gira(e.elemClave)))
        ver(aEditar, esElem && el != "simbolo" && el != "terreno"); ver(aFoto, esElem && e.elemFoto)
        ver(aGirar, gira); ver(aDuplicar, esElem && (el == "simbolo" || el == "mueble"))
        ver(aAlargar, e.puedeAlargar); ver(aRedondear, e.puedeRedondear); ver(aEsquina, e.puedeEsquina); ver(aDiagonal, e.puedeDiagonal)
        ver(aBorrar, !((e.modoSel == "punto" && !e.puedeBorrarPunto) || poniendo || esCuarto))
        val (icE, txE) = when (el) { "eje" -> "lapiz" to "Nombre"; "corte" -> "lapiz" to "Letra"; "nivel", "nivelz" -> "regla" to "Valor"; "mueble" -> "regla" to "Medidas"; else -> "lapiz" to "Editar" }
        if (aEditar.icono != icE) { aEditar.icono = icE; aEditar.invalidate() }; aEditar.etiqueta = txE
        val (icG, txG) = if (el == "corte") "voltear" to "Voltear" else "girar" to "Girar"
        if (aGirar.icono != icG) { aGirar.icono = icG; aGirar.invalidate() }; aGirar.etiqueta = txG
        aBorrar.etiqueta = if (e.modoSel == "punto") "Borrar punto" else "Borrar"
        barra.cerrar.etiqueta = if (poniendo) "Cancelar" else "Cerrar"
        aVano.activo = popoverTipo == "vanos"; aLocal.activo = popoverTipo == "local"; barra.mas.activo = popoverTipo == "mas"
        alcance.elegido = if (e.modoSel == "uno") "uno" else "todo"
        alcance.fijarOpciones(if (celular) listOf("todo" to "Todo", "uno" to "Este muro") else listOf("todo" to "Todo el trazo", "uno" to "Solo este muro"))
        alcance.anchoFijo = if (celular) 150 else 236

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

    // ---------- paneles ----------
    private fun cerrarYActualizar() { cerrarPopover(); actualizar() }

    private fun alternarPopover(tipo: String) {
        if (popoverTipo == tipo) { cerrarPopover(); actualizar(); return }
        cerrarPopover()
        val nombre = "${libreta.nombre} - ${hoja.nombre}"
        val v: View = when (tipo) {
            "menu" -> PanelMenu(context, hoja.nombre, "${libreta.nombre} · " + when (hoja.clase) { "alzado" -> "alzado"; "corte" -> "corte"; else -> "planta" },
                Exportar.hayDwg, pl.elems.any { it.tipo == "nota" && it.foto.isNotEmpty() }, pl.prefs.cotas, pl.prefs.areas, pl.prefs.totales, nombreCalco(), hoja.clase,
                alExportar = { f, compartir -> cerrarYActualizar(); acciones.exportar(pl, nombre, f, compartir) },
                alPdf = { cerrarPopover(); alternarPopover("pdf") },
                alFotos = { cerrarYActualizar(); compartirFotos(nombre) },
                alCotas = { if (it != pl.prefs.cotas) pl.alternarCotas() },
                alAreas = { if (it != pl.prefs.areas) pl.alternarAreas() },
                alTotales = { pl.prefs.totales = it; acciones.prefsCambiadas(pl.prefs); pl.render() },
                alCalco = { cerrarPopover(); alternarPopover("calco") },
                alEncuadrar = { cerrarYActualizar(); encuadrar() },
                alClase = { c -> fijarClase(c) },
                alVaciar = { cerrarYActualizar(); pl.hojaNueva(); actualizar() },
                alAjustes = { cerrarPopover(); alternarPopover("ajustes") },
                alCerrar = { cerrarYActualizar() })
            "ajustes" -> PanelAjustes(context, pl.prefs, plano.permitirViwoods || EnoteViwoods().disponible() || BuildConfig.FLAVOR == "viwoods", plano.estadoTinta,
                alCambiar = { p ->
                    acciones.prefsCambiadas(p)
                    val v = p.tinta != "basica"
                    if (v != plano.permitirViwoods) { plano.permitirViwoods = v; panelAjustes?.estadoTinta(plano.estadoTinta) }
                },
                alRegistro = { cerrarYActualizar(); acciones.compartirRegistro() },
                laser = acciones.estadoLaser(), laserConectado = acciones.laserConectado(),
                alLaser = { acciones.alternarLaser(); panelAjustes?.estadoLaser(acciones.estadoLaser(), acciones.laserConectado()) },
                respaldo = true, alCarpeta = { cerrarYActualizar(); acciones.elegirCarpetaRespaldo() },
                alLapiz = { plano.ajustesLapizCambiados() }, alProbarLapiz = { abrirPruebaLapiz() },
                alRespaldar = { cerrarYActualizar(); guardarAhora { acciones.respaldar(libreta.id, true) } },
                alVolver = { cerrarPopover(); alternarPopover("menu") }, alCerrar = { cerrarYActualizar() }).also { panelAjustes = it }
            "biblioteca" -> PanelBiblioteca(context, pl.clase, if (pl.clase == "planta") pl.espacioDelLocal() else null,
                alElegir = { que -> cerrarPopover(); pl.prepararColocar(que); actualizar() }, alCerrar = { cerrarYActualizar() })
            "grosor" -> PanelMuro(context, grosores, null)
            "vanos" -> Menu(context, "Poner en este muro", Vano.TIPOS.map { (t, n, _) ->
                Triple(n, if (Vano.esVentana(t)) "ventana" else "puerta", { cerrarPopover(); pl.agregarVano(t); actualizar() }) })
            "local" -> menuLocal()
            "mas" -> Menu(context, null, opcionesMas(), peligrosa = "Borrar")
            "pdf" -> PanelPdf(context, pl) { hj, esc, compartir ->
                cerrarYActualizar()
                if (pl.shapes.isEmpty() && pl.elems.isEmpty()) aviso.mostrar("Aún no hay trazos")
                else try { acciones.entregar(Pdf.bytes(pl, hj, esc, libreta.nombre, hoja.nombre), Exportar.nombreArchivo(nombre, "pdf"), "pdf", compartir) }
                catch (e: Throwable) { Registro.log("PDF falló: $e"); aviso.mostrar("No se pudo hacer el PDF") }
            }
            "calco" -> {
                val otras = libretas.info(libreta.id)?.hojas?.filter { it.id != hoja.id } ?: emptyList()
                val ops = ArrayList<Triple<String, String?, () -> Unit>>()
                ops.add(Triple("Sin calco" + (if (hoja.calco == null) "  ✓" else ""), "x", { cerrarPopover(); fijarCalco(null) }))
                for (o in otras) ops.add(Triple(o.nombre + (if (hoja.calco == o.id) "  ✓" else ""), "calco", { cerrarPopover(); fijarCalco(o.id) }))
                Menu(context, if (otras.isEmpty()) "Agrega otra hoja a la libreta para calcarla" else "Ver otra hoja en gris debajo", ops)
            }
            else -> PanelMuro(context, grosores, refs)
        }
        popover = v; popoverTipo = tipo; pl.popVisible = true
        addView(v, childCount - 1)
        actualizar()
    }

    /** Cambia la hoja a planta, alzado o corte (se guarda con la hoja). */
    private fun fijarClase(c: String) {
        if (c == hoja.clase) return
        hoja.clase = c; pl.clase = c; pl.quitarSeleccion(); pl.render(); guardarPronto(); actualizar()
        aviso.mostrar(when (c) { "alzado" -> "Hoja de alzado · sin locales ni áreas"; "corte" -> "Hoja de corte · sin locales ni áreas"; else -> "Hoja de planta" })
    }

    /** Lo que no cupo en la barra de abajo, con su nombre completo: (texto, icono, acción). */
    private fun opcionesMas(): List<Triple<String, String?, () -> Unit>> {
        val ops = ArrayList<Triple<String, String?, () -> Unit>>()
        val e = pl.estadoUi()
        for (v in barra.desbordadas) when (v) {
            alcance -> { val uno = e.modoSel == "uno"
                ops.add(Triple("Grosor y referencia a todo el trazo" + (if (!uno) "  ✓" else ""), null, { cerrarPopover(); pl.elegirAlcance("todo"); actualizar() }))
                ops.add(Triple("Grosor y referencia solo a este muro" + (if (uno) "  ✓" else ""), null, { cerrarPopover(); pl.elegirAlcance("uno"); actualizar() })) }
            aVano -> ops.add(Triple("Poner puerta o ventana", "puerta", { cerrarPopover(); alternarPopover("vanos") }))
            aLocal -> ops.add(Triple("Nombre y altura del local", "local", { cerrarPopover(); alternarPopover("local") }))
            aCara -> ops.add(Triple("Cambiar cara del muro", "cara", { cerrarYActualizar(); pl.cambiarCara() }))
            aAbatir -> ops.add(Triple("Abrir hacia el otro lado", "abatir", { cerrarYActualizar(); pl.abatirVano() }))
            aMano -> ops.add(Triple("Bisagra del otro lado", "mano", { cerrarYActualizar(); pl.manoVano() }))
            aFoto -> ops.add(Triple("Ver la foto", "foto", { cerrarYActualizar(); aFoto.alTocar?.invoke() }))
            aGirar -> ops.add(Triple(if (e.elem == "corte") "Voltear hacia dónde mira" else "Girar 90°", aGirar.icono, { cerrarYActualizar(); pl.girarElem() }))
            aDuplicar -> ops.add(Triple("Poner otro igual", "duplicar", { cerrarYActualizar(); pl.otroIgual() }))
            aAlargar -> ops.add(Triple("Alargar hasta el muro", "alargar", { cerrarYActualizar(); pl.alargar() }))
            aRedondear -> ops.add(Triple("Redondear la esquina", "redondear", { cerrarPopover(); pl.pedirRadio(); actualizar() }))
            aEsquina -> ops.add(Triple("Unir en esquina con la punta cercana", "esquina", { cerrarYActualizar(); pl.unirEsquina() }))
            aDiagonal -> ops.add(Triple("Corregir con la diagonal", "diagonal", { cerrarPopover(); pl.pedirDiagonal(); actualizar() }))
            aMedidas -> ops.add(Triple("Medidas", "regla", { cerrarYActualizar(); aMedidas.alTocar?.invoke() }))
            aEditar -> ops.add(Triple(aEditar.etiqueta, aEditar.icono, { cerrarYActualizar(); aEditar.alTocar?.invoke() }))
            aBorrar -> ops.add(Triple("Borrar", "trash", { aBorrar.alTocar?.invoke() }))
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

    // ---------- maquetación ----------
    /** Arriba de lo que ocupa la orilla de abajo (barra de herramientas del celular y barra de lo elegido). */
    private var topeAbajo = 0
    private var topeArriba = 0
    /** Ancho de la barra de herramientas desplegada (la última vez que se vio así). */
    private var anchoDesplegada = 0

    override fun onMeasure(w: Int, hh: Int) {
        val W = MeasureSpec.getSize(w); val H = MeasureSpec.getSize(hh)
        setMeasuredDimension(W, H)
        val cel = W / Estilo.densidad < 600
        val panelMuro = popoverTipo == "muro" || popoverTipo == "grosor"
        if (cel != celular && !panelMuro) armarHerramientas(cel)
        plano.measure(MeasureSpec.makeMeasureSpec(W, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(H, MeasureSpec.EXACTLY))
        for (v in listOf(pHist, pTop, pMenu, pZoom)) v.measure(0, 0)
        // en tableta, si la barra desplegada no cabe entre las de los lados, se recoge sola (nunca se encima ni las empuja)
        if (!celular && !panelMuro) {
            val libre = W - 2 * (Math.max(pHist.measuredWidth, pMenu.measuredWidth) + dp(12) + dp(10))
            if (!recogidaSola && pl.prefs.barra) anchoDesplegada = pTop.measuredWidth
            val debe = pl.prefs.barra && anchoDesplegada > libre
            if (debe != recogidaSola) { recogidaSola = debe; armarHerramientas(false); pTop.measure(0, 0) }
        }
        pZoom.visibility = if (celular) GONE else VISIBLE
        // la escala gráfica va arriba del renglón de abajo (nunca debajo de la barra de lo elegido); se fija antes
        // de acomodar el plano para que su primer dibujo ya la ponga en su lugar
        pl.margenInferior = (dp(12) + (if (celular) pTop.measuredHeight + dp(8 + 62) else pZoom.measuredHeight)) / Estilo.densidad.toDouble()
        barra.anchoMax = if (celular) W - dp(16) else W - pZoom.measuredWidth - dp(36)
        barra.measure(MeasureSpec.makeMeasureSpec(W, MeasureSpec.AT_MOST), 0)
        teclado.measure(0, 0)
        // lo que queda libre entre las barras de arriba y las de abajo (los paneles del celular caben ahí)
        topeArriba = dp(12) + pHist.measuredHeight + dp(8)
        topeAbajo = if (celular) H - dp(12) - pTop.measuredHeight - (if (barra.visibility == VISIBLE) barra.measuredHeight + dp(8) else 0) - dp(8)
            else H - dp(12)
        popover?.let { p ->
            val ancho = when (popoverTipo) { "menu", "ajustes" -> 380; "biblioteca" -> 460; "calco" -> 320; "vanos" -> 300; "pdf" -> 360; "local", "mas" -> 340; else -> 380 }
            val anchoPx = if (celular && !panelMuro) W - dp(16) else Math.min(dp(ancho), W - dp(24))
            val altoMax = if (celular) topeAbajo - topeArriba else if (popoverTipo in setOf("vanos", "local", "mas")) H - dp(160) else H - topeArriba - dp(84)
            p.measure(MeasureSpec.makeMeasureSpec(anchoPx, if (panelMuro) MeasureSpec.AT_MOST else MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(Math.max(dp(160), altoMax), MeasureSpec.AT_MOST))
        }
        capa?.measure(MeasureSpec.makeMeasureSpec(W, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(H, MeasureSpec.EXACTLY))
        visor?.measure(MeasureSpec.makeMeasureSpec(W, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(H, MeasureSpec.EXACTLY))
        aviso.maxWidth = (W * .9f).toInt(); aviso.measure(MeasureSpec.makeMeasureSpec((W * .9f).toInt(), MeasureSpec.AT_MOST), 0)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val W = r - l; val H = b - t
        plano.layout(0, 0, W, H)
        fun pon(v: View, x: Int, y: Int) = v.layout(x, y, x + v.measuredWidth, y + v.measuredHeight)
        pon(pHist, dp(12), dp(12))
        pon(pMenu, W - dp(12) - pMenu.measuredWidth, dp(12))
        if (celular) {
            // celular: las herramientas abajo, al alcance del pulgar; lo elegido justo encima. Arriba solo libreta y ☰.
            pon(pTop, (W - pTop.measuredWidth) / 2, H - dp(12) - pTop.measuredHeight)
            pon(barra, ((W - barra.measuredWidth) / 2).coerceAtLeast(dp(8)), pTop.top - dp(8) - barra.measuredHeight)
            pZoom.layout(-10000, 0, -10000 + pZoom.measuredWidth, pZoom.measuredHeight)
        } else {
            // tableta: herramientas arriba al centro; si chocan con las de los lados, bajan un renglón (no se enciman)
            var x = (W - pTop.measuredWidth) / 2; var y = dp(12)
            if (x < pHist.right + dp(8) || x + pTop.measuredWidth > W - dp(12) - pMenu.measuredWidth - dp(8)) { x = x.coerceAtLeast(dp(12)); y = topeArriba }
            pon(pTop, x, y)
            pon(pZoom, W - dp(12) - pZoom.measuredWidth, H - dp(12) - pZoom.measuredHeight)
            // la barra de lo elegido nunca se encima con el zoom
            var bx = (W - barra.measuredWidth) / 2; var by = H - dp(12) - barra.measuredHeight
            val limite = pZoom.left - dp(8)
            if (bx + barra.measuredWidth > limite) bx = limite - barra.measuredWidth
            if (bx < dp(12)) { bx = ((W - barra.measuredWidth) / 2).coerceAtLeast(dp(12)); by = pZoom.top - dp(8) - barra.measuredHeight }
            pon(barra, bx, by)
        }
        pl.padPos?.let { (x, y) -> pon(teclado, (x * Estilo.densidad).toInt(), (y * Estilo.densidad).toInt()) } ?: pon(teclado, -10000, 0)
        popover?.let { p ->
            val pw = p.measuredWidth; val ph = p.measuredHeight
            if (celular) {
                // celular: los paneles van a todo lo ancho, pegados arriba de las barras de abajo
                pon(p, ((W - pw) / 2).coerceAtLeast(dp(8)), (topeAbajo - ph).coerceAtLeast(topeArriba))
            } else when (popoverTipo) {
                "muro" -> pon(p, ((W - pw) / 2).coerceAtLeast(dp(12)), pTop.bottom + dp(8))
                "grosor" -> pon(p, (pTop.left + bGrosor.left + bGrosor.width / 2 - pw / 2).coerceIn(dp(12), W - dp(12) - pw), pTop.bottom + dp(8))
                "biblioteca" -> pon(p, (pTop.left + bBiblioteca.left + bBiblioteca.width / 2 - pw / 2).coerceIn(dp(12), W - dp(12) - pw), pTop.bottom + dp(8))
                // los menús de lo elegido salen arriba de su barra
                "vanos", "local", "mas" -> pon(p, (barra.left + barra.width / 2 - pw / 2).coerceIn(dp(12), W - dp(12) - pw), (barra.top - dp(8) - ph).coerceAtLeast(dp(12)))
                // el menú ☰ y lo que sale de él cuelgan de su botón
                else -> pon(p, W - dp(12) - pw, pMenu.bottom + dp(8))
            }
        }
        val avisoY = if (celular) (if (barra.visibility == VISIBLE) barra.top else pTop.top) - dp(12) - aviso.measuredHeight
            else Math.min(H - dp(76), if (barra.visibility == VISIBLE) barra.top - dp(8) else H) - aviso.measuredHeight
        pon(aviso, (W - aviso.measuredWidth) / 2, avisoY)
        capa?.layout(0, 0, W, H)
        visor?.layout(0, 0, W, H)
    }

    /** Rectángulos de los controles visibles (px locales del lienzo), para la entrada directa del lápiz. */
    private fun zonas(): List<Rect> = listOfNotNull(pHist, pTop, pMenu, pZoom, barra, teclado, popover, capa, visor).filter { it.visibility == VISIBLE && it.width > 0 && it.left > -5000 }
        .map { Rect(it.left, it.top, it.right, it.bottom) }

    // ---------- guardar ----------
    private val tareaGuardar = Runnable { guardarAhora() }
    private fun guardarPronto() { h.removeCallbacks(tareaGuardar); h.postDelayed(tareaGuardar, 500) }

    fun guardarAhora(despues: (() -> Unit)? = null) {
        h.removeCallbacks(tareaGuardar)
        if (!plano.listo) { despues?.invoke(); return }
        val copia = Formato.Hoja(hoja.id, hoja.nombre, deepCopy(pl.shapes), pl.nextId, Vista(pl.view.x, pl.view.y, pl.view.z),
            ArrayList(pl.undoS.takeLast(Formato.HISTORIAL)), ArrayList(pl.redoS.takeLast(Formato.HISTORIAL)), hoja.creada,
            elems = pl.elems.toMutableList(), calco = hoja.calco, clase = hoja.clase)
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
