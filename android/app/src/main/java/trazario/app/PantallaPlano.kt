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
import trazario.core.Forma
import trazario.core.Formato
import trazario.core.Js
import trazario.core.Libretas
import trazario.core.Muebles
import trazario.core.Plano
import trazario.core.Prefs
import trazario.core.Proyeccion
import trazario.core.Simbolos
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
        /** 2.14: guarda esta hoja y abre otra de la misma libreta (plantas, alzados y cortes desde el nombre de la hoja). */
        fun irAHoja(hid: String)
    }

    companion object {
        /** Grosor elegido (se conserva entre hojas, como en la web durante la sesión). */
        var grosorSesion = 0.0
        private val guardador = Executors.newSingleThreadExecutor()
    }

    val pl = Plano(compat = false)
    val plano = PlanoView(ctx, pl)
    private val h = Handler(Looper.getMainLooper())

    // 2.11: menús en islas (como Shapr3D). (1) arriba a la izquierda: libretas, la hoja e historial
    private val bLibreta = BotonIsla(ctx, "libreta", "Libretas", "Volver a la libreta")
    private val tituloHoja = TituloHoja(ctx)
    private val bDeshacer = BotonIsla(ctx, "undo", "Deshacer")
    private val bRehacer = BotonIsla(ctx, "redo", "Rehacer")
    private val pHist = Isla(ctx)
    // (3) herramientas: riel a la izquierda en tableta, abajo al pulgar en celular
    private val herramientas = listOf("pen" to BotonIsla(ctx, "pen", "Lápiz"), "pan" to BotonIsla(ctx, "hand", "Mano", "Mover el plano"), "erase" to BotonIsla(ctx, "erase", "Goma", "Borrador"))
    private val bNota = BotonIsla(ctx, "nota", "Nota", "Poner una nota o foto")
    private val bEje = BotonIsla(ctx, "eje", "Eje", "Trazar un eje")
    /** 2.18: la línea de corte a la vista en el riel (en planta, tableta). */
    private val bCorte = BotonIsla(ctx, "corte", "Corte", "Trazar una línea de corte")
    /** Celular: abre Orto, Eje guía, Imán, grosor y referencia en una tarjeta. */
    private val bModos = BotonIsla(ctx, "sliders", "Modos", "Orto, eje guía, imán y grosor")
    // (4) modos: interruptores a la vista
    private val bOrto = BotonIsla(ctx, "orto", "Orto", "Orto: endereza a 0° y 90°")
    private val bGuia = BotonIsla(ctx, "guia", "Eje guía", "Eje guía al trazar")
    private val bIman = BotonIsla(ctx, "iman", "Imán", "Imán: las puntas se pegan al vértice cercano")
    private val pModos = Isla(ctx)
    private val grosores = listOf(0.0 to ("Línea" to 2f), .10 to ("10" to 4f), .12 to ("12" to 5f), .15 to ("15" to 6f), .20 to ("20" to 8f), .25 to ("25" to 10f), .30 to ("30" to 12f))
        .map { (t, e) -> BotonGrosor(ctx, t, e.first, e.second) }
    private val refs = listOf(BotonRef(ctx, "i", "Int", "Referencia en la cara interior"), BotonRef(ctx, "c", "Eje", "Referencia en el eje"), BotonRef(ctx, "e", "Ext", "Referencia en la cara exterior"))
    /** Divisor antes de Int/Eje/Ext: se esconde con ellos cuando se dibuja con línea (sin grosor no hay cara). */
    private val divRefs = DivisorIsla(ctx, false)
    private val bMuro = BotonMuro(ctx)
    /** Los 7 grosores agrupados en un botón (muestra el actual y abre la lista), para que la barra quepa. */
    private val bGrosor = BotonGrosorGrupo(ctx)
    /** 2.5: la biblioteca (muebles, vegetación, símbolos y anotaciones; en alzado, fachada, entorno y niveles). */
    private val bBiblioteca = BotonIsla(ctx, "biblioteca", "Biblioteca", "Biblioteca: muebles, vegetación, símbolos y anotaciones")
    /** El riel de herramientas (vertical en tableta, fila de abajo en celular). */
    private var pTop = Isla(ctx, vertical = true)
    // (2) arriba a la derecha: buscar, vista, exportar y menú
    private val bBuscar = BotonIsla(ctx, "buscar", "Buscar", "Buscar herramientas y piezas")
    private val bVista = BotonIsla(ctx, "vista", "Vista", "Vista: cotas, áreas, calco")
    private val bExportar = BotonIsla(ctx, "exportar", "Exportar", "Exportar DXF, DWG o PDF")
    private val bMenu = BotonIsla(ctx, "menu", "Menú", "Menú: hoja y ajustes")
    private val pMenu = Isla(ctx)
    // (6) zoom abajo a la derecha
    private val pZoom = Isla(ctx)
    // la barra de lo elegido: acciones con nombre (las que no quepan van en «Más»)
    private val barra = BarraSeleccion(ctx)
    /** A qué se aplican el grosor y la referencia del trazo elegido: a todo el trazo o solo al muro tocado. */
    private val alcance = Segmentado(ctx, listOf("todo" to "Todo el trazo", "uno" to "Solo este muro"), chico = true).apply { anchoFijo = 236 }
    private val aVano = BotonAccion(ctx, "puerta", "Vanos")
    private val aLocal = BotonAccion(ctx, "local", "Local")
    private val aCara = BotonAccion(ctx, "cara", "Cara")
    private val aMedidas = BotonAccion(ctx, "regla", "Medidas y alturas")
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
    // 2.15 (Rafael: «cuando haya una selección deben aparecer todas las opciones que permite esa edición»)
    private val aSeparar = BotonAccion(ctx, "separar", "Separar")
    private val aCorregir = BotonAccion(ctx, "corregir", "Corregir")
    /** 2.17: con una línea de corte elegida en planta, dibuja su hoja de corte. */
    private val aDibujarCorte = BotonAccion(ctx, "cortehoja", "Dibujar corte")
    /** 2.18: muro bajo, barra, isla, mesa o columna; dividir y mover un muro entero; altura del lado o del objeto. */
    private val aConvertir = BotonAccion(ctx, "convertir", "Convertir")
    private val aDividir = BotonAccion(ctx, "dividir", "Dividir")
    private val aMover = BotonAccion(ctx, "mover", "Mover")
    /** 2.22: separar este muro de otro paralelo a una medida (se toca el otro). */
    private val aDistancia = BotonAccion(ctx, "paralelo", "Distancia")
    private val aAltura = BotonAccion(ctx, "altura", "Altura")
    private val aColumna = BotonAccion(ctx, "columna", "Columna")
    /** 2.19: escalera en espejo y lo que hay debajo. */
    private val aVoltearEsc = BotonAccion(ctx, "voltear", "Voltear")
    /** 2.20: «Volver geometría»: formas parecidas al trazo elegido. */
    private val aForma = BotonAccion(ctx, "geometria", "Forma")
    private var alternativas: List<Plano.Alternativa> = emptyList()
    private val aDebajo = BotonAccion(ctx, "debajo", "Debajo")
    private val aTipoVano = BotonAccion(ctx, "puerta", "Cambiar")
    private val aGrosor = BotonAccion(ctx, "grosor", "Grosor")
    private val aBorrar = BotonAccion(ctx, "trash", "Borrar", peligro = true)
    /** 2.16: dónde se mantuvo el dedo (px), para el menú de lo elegido. */
    private var ctxPos: Pair<Int, Int>? = null
    /** Las acciones de la barra de lo elegido que aplican ahora (visibles o mandadas a «Más»). */
    private fun accionesBarra(): List<BotonAccion> = listOf(aVano, aLocal, aCara, aMedidas, aAbatir, aMano, aEditar, aFoto, aGirar, aDuplicar,
        aAlargar, aRedondear, aEsquina, aDiagonal, aCorregir, aForma, aConvertir, aColumna, aMover, aDistancia, aDividir, aAltura, aVoltearEsc, aDebajo, aGrosor, aTipoVano, aSeparar, aDibujarCorte, aBorrar).filter { it.visibility == VISIBLE }
    /** Capa a pantalla completa (diálogo de nombre); el lápiz no dibuja debajo. */
    private var capa: View? = null
    // teclado, paneles, aviso
    private val teclado = Teclado(ctx) { k -> tecla(k) }
    private var popover: View? = null
    private var popoverTipo = ""
    private var panelAjustes: PanelAjustes? = null
    private val aviso = Aviso(ctx)
    private var celular = false
    /** En tableta angosta los modos no caben completos: el grosor y la referencia van en un solo botón (como en celular). */
    private var recogidaSola = false

    init {
        clipChildren = false
        pl.prefs = prefs.copy(); pl.curRef = prefs.ref; pl.curTh = grosorSesion
        pl.clase = hoja.clase
        // en un alzado se dibuja con línea (los muros con grosor son de planta y de corte)
        if (hoja.clase == "alzado") pl.curTh = 0.0
        pl.padW = Teclado.ANCHO.toDouble(); pl.padH = Teclado.ALTO.toDouble()
        addView(plano)
        tituloHoja.alTocar = { alternarPopover("hoja") }
        tituloHoja.nombre = hoja.nombre; tituloHoja.sub = subHoja()
        for ((t, b) in herramientas) { b.alTocar = { pl.elegirHerramienta(t); actualizar() } }
        // 2.12: un segundo toque al Lápiz abre el grosor y la línea de referencia (como las herramientas de dibujo)
        herramientas[0].second.alTocar = { if (pl.tool == "pen" || popoverTipo == "muro") alternarPopover("muro") else { pl.elegirHerramienta("pen"); actualizar() } }
        // 2.14: igual con la Goma: el segundo toque abre qué borra (por partes, recortar, trazo completo) y Vaciar la hoja
        herramientas[2].second.alTocar = { if (pl.tool == "erase" || popoverTipo == "goma") alternarPopover("goma") else { pl.elegirHerramienta("erase"); actualizar() } }
        for (b in grosores) b.alTocar = {
            pl.elegirGrosor(b.th); grosorSesion = pl.curTh
            // en la lista agrupada, elegir cierra la lista (como un menú)
            if (popoverTipo == "grosor") cerrarPopover()
            actualizar()
        }
        for (b in refs) b.alTocar = { pl.elegirRef(b.ref); if (pl.sel() == null && pl.ed == null) { pl.prefs.ref = b.ref; acciones.prefsCambiadas(pl.prefs) }; actualizar() }
        bMuro.alTocar = { alternarPopover("muro") }
        bGrosor.alTocar = { alternarPopover("grosor") }
        bBiblioteca.alTocar = { if (pl.colocando != null && popoverTipo != "biblioteca") { pl.prepararColocar(null) }; alternarPopover("biblioteca") }
        bNota.alTocar = { cerrarPopover(); pl.prepararColocar(if (pl.colocando == "nota") null else "nota"); actualizar() }
        bCorte.alTocar = { cerrarPopover(); pl.prepararColocar(if (pl.colocando == "corte") null else "corte"); actualizar() }
        bEje.alTocar = { cerrarPopover(); val q = queEje(); pl.prepararColocar(if (pl.colocando == q) null else q); actualizar() }
        bModos.alTocar = { alternarPopover("modos") }
        bOrto.alTocar = { alternarOrto() }
        bGuia.alTocar = { alternarGuia() }
        bIman.alTocar = { alternarIman() }
        armarHerramientas(false)
        for (b in listOf(bLibreta, bDeshacer, bRehacer, bBuscar, bVista, bExportar, bMenu, bBiblioteca, bNota, bEje, bModos, bOrto, bGuia, bIman) + herramientas.map { it.second })
            b.alMantener = { aviso.mostrar(nombreDe(b)) }
        bBuscar.alTocar = { alternarPopover("buscar") }
        bVista.alTocar = { alternarPopover("vista") }
        bExportar.alTocar = { alternarPopover("exportar") }
        // 2.14 (Rafael: el menú repetía lo que ya tiene botón): en tableta el último botón es Ajustes directo;
        // en el celular sigue siendo el menú (ahí no caben Vista, Exportar ni el nombre de la hoja)
        bMenu.alTocar = { alternarPopover(if (celular) "menu" else "ajustes") }
        val zOut = BotonIsla(ctx, "minus", "Alejar"); val fit = BotonIsla(ctx, "fit", "Encuadrar"); val zIn = BotonIsla(ctx, "plus", "Acercar")
        pZoom.addView(zOut); pZoom.addView(zIn); pZoom.addView(DivisorIsla(ctx, false)); pZoom.addView(fit)
        for (b in listOf(zOut, zIn, fit)) b.alMantener = { aviso.mostrar(b.etiqueta) }
        zOut.alTocar = { zoomSuave(1 / 1.4) }; zIn.alTocar = { zoomSuave(1.4) }; fit.alTocar = { encuadrar() }
        // la barra de lo elegido: en orden de pantalla, con su prioridad (la mayor se queda a la vista)
        barra.titulo.maxAncho = dp(280)
        barra.agregar(alcance, 40); barra.agregar(aVano, 90); barra.agregar(aLocal, 85); barra.agregar(aCara, 50)
        barra.agregar(aMedidas, 95); barra.agregar(aAbatir, 60); barra.agregar(aMano, 55)
        barra.agregar(aEditar, 95); barra.agregar(aFoto, 70); barra.agregar(aGirar, 60); barra.agregar(aDuplicar, 65)
        barra.agregar(aAlargar, 80); barra.agregar(aRedondear, 80); barra.agregar(aEsquina, 82); barra.agregar(aDiagonal, 75)
        barra.agregar(aCorregir, 92); barra.agregar(aConvertir, 89); barra.agregar(aColumna, 91); barra.agregar(aMover, 87); barra.agregar(aDistancia, 86); barra.agregar(aDividir, 78); barra.agregar(aAltura, 84); barra.agregar(aVoltearEsc, 85); barra.agregar(aForma, 93); barra.agregar(aDebajo, 90)
        barra.agregar(aGrosor, 70); barra.agregar(aTipoVano, 88); barra.agregar(aSeparar, 86); barra.agregar(aDibujarCorte, 94)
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
        aSeparar.alTocar = { cerrarPopover(); pl.separarPunto(); actualizar() }
        // 2.16: mantener el dedo sobre algo lo elige y abre ahí mismo todas sus acciones
        plano.alMantener = { x, y -> cerrarPopover()
            if (pl.elegirEn(x, y)) {
                // 2.18.1 (Rafael: «cuando mantengo presionado quiero solo seleccionar ese tramo de trazo o muro»)
                val e0 = pl.estadoUi()
                if (e0.modoSel == "todo" && !e0.esLibre && !(e0.cerrado && e0.usoSel in Forma.OBJETOS)) pl.elegirAlcance("uno")
                actualizar(); ctxPos = (x * Estilo.densidad).toInt() to (y * Estilo.densidad).toInt()
                if (accionesBarra().isNotEmpty()) alternarPopover("contexto") } }
        aCorregir.alTocar = { cerrarPopover(); pl.corregirLibre(); actualizar() }
        aDibujarCorte.alTocar = { cerrarPopover(); dibujarCorte() }
        aConvertir.alTocar = { alternarPopover("convertir") }
        aVoltearEsc.alTocar = { cerrarPopover(); pl.voltearEscalera(); actualizar() }
        aForma.alTocar = { alternarPopover("forma") }
        aDebajo.alTocar = { alternarPopover("debajo") }
        aColumna.alTocar = { cerrarPopover(); pl.convertir("columna"); actualizar() }
        aMover.alTocar = { cerrarPopover(); pl.medirMover(); actualizar() }
        aDistancia.alTocar = { cerrarPopover(); pl.empezarParalelo(); actualizar() }
        aDividir.alTocar = { cerrarPopover(); pl.dividirLado(); actualizar() }
        aAltura.alTocar = { cerrarPopover(); pl.medirUso(); actualizar() }
        aTipoVano.alTocar = { alternarPopover("tipovano") }
        aGrosor.alTocar = { alternarPopover("grosor") }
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
        for (v in listOf(pHist, pTop, pModos, pMenu, pZoom, barra, teclado)) addView(v)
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

    private fun encuadrar() {
        if (!Animar.activo) { pl.fit(); plano.limpiezaProfunda("encuadrar"); return }
        // Android normal: de la vista actual a la encuadrada, con zoom geométrico suave
        val v0 = pl.view.copy(); pl.fit(); val v1 = pl.view.copy()
        zoomAnim?.cancel()
        zoomAnim = Animar.valor(380) { t ->
            val z = v0.z * Math.pow(v1.z / v0.z, t.toDouble())
            pl.view = v1.copy(x = v0.x + (v1.x - v0.x) * t, y = v0.y + (v1.y - v0.y) * t, z = z); pl.render()
        }
    }
    private var zoomAnim: android.animation.ValueAnimator? = null
    /** Acercar o alejar desde los botones: en Android normal llega en 260 ms con freno suave. */
    private fun zoomSuave(f: Double) {
        if (!Animar.activo) { if (f > 1) pl.acercar() else pl.alejar(); return }
        zoomAnim?.cancel(); var hecho = 0.0
        zoomAnim = Animar.valor(260) { t -> val q = Math.log(f) * t; pl.zoomAt(pl.W / 2, pl.H / 2, Math.exp(q - hecho)); hecho = q; pl.render() }
    }
    /** Nombre que dice el aviso al mantener presionado un botón de las islas. */
    private fun nombreDe(b: BotonIsla): String = when (b) {
        herramientas[0].second -> "Lápiz · toca otra vez para grosor y línea"
        herramientas[2].second -> "Goma · toca otra vez para el modo y vaciar la hoja"
        bOrto -> if (pl.prefs.orto) "Orto encendido" else "Orto apagado"
        bGuia -> if (AjustesLapiz.ejeGuia) "Eje guía encendido" else "Eje guía apagado"
        bIman -> if (pl.prefs.iman) "Imán encendido" else "Imán apagado"
        else -> b.etiqueta
    }
    private fun subHoja() = libreta.nombre + " · " + when (hoja.clase) { "alzado" -> "Alzado"; "corte" -> "Corte"; else -> "Planta" }
    /** Lo que pone el botón «Eje» del riel: en alzado, la línea de terreno. */
    private fun queEje() = if (hoja.clase == "alzado") "terreno" else "eje"
    private fun alternarOrto() { pl.prefs.orto = !pl.prefs.orto; acciones.prefsCambiadas(pl.prefs); aviso.mostrar(if (pl.prefs.orto) "Orto encendido" else "Orto apagado"); actualizar() }
    private fun alternarGuia() { AjustesLapiz.ejeGuia = !AjustesLapiz.ejeGuia; AjustesLapiz.guardar(); plano.ajustesLapizCambiados(); aviso.mostrar(if (AjustesLapiz.ejeGuia) "Eje guía encendido" else "Eje guía apagado"); actualizar() }
    private fun alternarIman() { pl.prefs.iman = !pl.prefs.iman; acciones.prefsCambiadas(pl.prefs); aviso.mostrar(if (pl.prefs.iman) "Imán encendido" else "Imán apagado"); actualizar() }

    /** M5: clic del botón del lápiz en el aire (Ajustes → Lápiz y pantalla). */
    private fun clicBoton(acc: String) {
        when (acc) {
            "deshacer" -> pl.deshacer()
            "rehacer" -> pl.rehacer()
            "borrador" -> pl.elegirHerramienta(if (pl.tool == "erase") "pen" else "erase")
            "mano" -> pl.elegirHerramienta(if (pl.tool == "pan") "pen" else "pan")
            "orto" -> alternarOrto()
            "encuadrar" -> encuadrar()
        }
        actualizar()
    }

    /** M8: «Probar lápiz» a pantalla completa; la tinta rápida del plano se detiene mientras está abierta. */
    // ---------- 2.13.1: medir rendimiento ----------
    private var medicion: PanelMedicion? = null
    private fun abrirMedicion() {
        cerrarPopover(); actualizar(); cerrarVisor()
        val m = medicion ?: PanelMedicion(context, alMedir = { correrMedicion() }, alCompartir = { acciones.compartirRegistro() },
            alCerrar = { medicion?.let { removeView(it) }; medicion = null; requestLayout() }).also { medicion = it; addView(it) }
        requestLayout()
        // después de la maquetación, para que la tarjeta ya cuente como zona de menú
        h.postDelayed({ if (medicion === m) correrMedicion() }, 400)
    }
    private fun correrMedicion() {
        val m = medicion ?: return
        if (!plano.listo) { m.resultado("El plano todavía no está listo."); return }
        m.empezar()
        plano.medir({ m.avance(it) }, { m.resultado(it) })
    }

    private fun abrirPruebaLapiz() {
        cerrarPopover(); actualizar(); cerrarVisor()
        plano.limpiarCapa("Probar lápiz"); plano.detenerTinta()
        val v = PruebaLapiz(context) { cerrarVisor() }
        visor = v; addView(v); requestLayout()
    }

    /** Grosor y referencia en un solo botón: en el celular siempre; en tableta cuando los modos no caben completos. */
    private val compacta get() = celular || recogidaSola

    private fun quitar(v: View) { (v.parent as? ViewGroup)?.removeView(v) }

    /** Arma las islas según el aparato: riel vertical y modos completos en tableta; fila de abajo en celular. */
    private fun armarHerramientas(cel: Boolean) {
        val cambio = cel != celular || pTop.vertical == cel
        celular = cel
        if (cambio) { val i = indexOfChild(pTop); removeView(pTop); pTop = Isla(context, vertical = !cel); if (i >= 0) addView(pTop, i) }
        val lado = if (cel) 52 else 64
        for (b in listOf(bLibreta, bDeshacer, bRehacer, bBuscar, bVista, bExportar, bMenu, bBiblioteca, bNota, bEje, bCorte, bModos, bOrto, bGuia, bIman) + herramientas.map { it.second }) b.lado = lado
        for (i in 0 until pZoom.childCount) (pZoom.getChildAt(i) as? BotonIsla)?.lado = lado
        // (1) archivo
        pHist.removeAllViews()
        pHist.addView(bLibreta)
        if (!cel) { pHist.addView(DivisorIsla(context, false)); quitar(tituloHoja); pHist.addView(tituloHoja); pHist.addView(DivisorIsla(context, false)) }
        pHist.addView(bDeshacer); pHist.addView(bRehacer)
        // (2) hoja
        pMenu.removeAllViews()
        pMenu.addView(bBuscar)
        if (!cel) { pMenu.addView(DivisorIsla(context, false)); pMenu.addView(bVista); pMenu.addView(bExportar) }
        // 2.14: en tableta es Ajustes (engrane); en el celular, el menú
        bMenu.icono = if (cel) "menu" else "ajustes"; bMenu.etiqueta = if (cel) "Menú" else "Ajustes"; bMenu.contentDescription = if (cel) "Menú: exportar, vista, hojas y ajustes" else "Ajustes"; bMenu.invalidate()
        pMenu.addView(bMenu)
        // (3) herramientas; 2.12: en tableta los modos (Orto, Eje guía, Imán) van al final del riel
        pTop.removeAllViews()
        for ((_, b) in herramientas) { quitar(b); pTop.addView(b) }
        if (cel) { quitar(bBiblioteca); pTop.addView(bBiblioteca); pTop.addView(bModos) }
        else { pTop.addView(DivisorIsla(context, true)); pTop.addView(bBiblioteca); pTop.addView(bNota); pTop.addView(bEje); pTop.addView(bCorte)
            pTop.addView(DivisorIsla(context, true)); pTop.addView(bOrto); pTop.addView(bGuia); pTop.addView(bIman) }
        // 2.12: el grosor y la referencia ya no están a la vista: salen con el segundo toque al Lápiz
        pModos.removeAllViews()
        pModos.visibility = GONE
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
        for ((t, b) in herramientas) { val on = e.tool == t; if (on && !b.activo) Animar.saltar(b); b.activo = on }
        for (b in grosores) b.activo = Js.abs(b.th - e.grosorActivo) < 1e-6
        for (b in refs) b.activo = b.ref == e.refActiva
        val conCara = if (e.grosorActivo == 0.0) GONE else VISIBLE
        if (divRefs.visibility != conCara) { divRefs.visibility = conCara; for (b in refs) b.visibility = conCara }
        (popover as? PanelMuro)?.tituloRef?.let { if (it.visibility != conCara) it.visibility = conCara }
        bMuro.fijar(e.grosorActivo, e.refActiva); bMuro.activo = popoverTipo == "muro"
        herramientas[0].second.marca = if (e.grosorActivo == 0.0) "—" else grosores.firstOrNull { Js.abs(it.th - e.grosorActivo) < 1e-6 }?.etiqueta ?: Js.toFixed(e.grosorActivo * 100, 0)
        bGrosor.fijar(e.grosorActivo); bGrosor.activo = popoverTipo == "grosor"
        bDeshacer.habilitado = e.puedeDeshacer; bRehacer.habilitado = e.puedeRehacer
        bBiblioteca.activo = popoverTipo == "biblioteca" || (e.colocando != null && e.colocando != "nota" && e.colocando != queEje() && e.colocando?.startsWith("paralelo:") != true)
        bNota.activo = e.colocando == "nota"
        val q = queEje(); bEje.activo = e.colocando == q
        bCorte.activo = e.colocando == "corte"; bCorte.visibility = if (hoja.clase == "planta") VISIBLE else GONE
        if (bEje.icono != q) { bEje.icono = q; bEje.etiqueta = if (q == "terreno") "Terreno" else "Eje"; bEje.invalidate() }
        bMenu.activo = popoverTipo == "menu" || popoverTipo == "ajustes"
        bVista.activo = popoverTipo == "vista" || popoverTipo == "calco"
        bExportar.activo = popoverTipo == "exportar" || popoverTipo == "pdf" || popoverTipo == "cuantificar"
        bBuscar.activo = popoverTipo == "buscar"
        bModos.activo = popoverTipo == "modos"
        // 2.12: encendidos se ven normales (sin bloque negro, que pesaba); apagados, tachados
        bOrto.apagado = !pl.prefs.orto; bGuia.apagado = !AjustesLapiz.ejeGuia; bIman.apagado = !pl.prefs.iman
        tituloHoja.nombre = hoja.nombre
        tituloHoja.sub = subHoja()
        tituloHoja.activo = popoverTipo == "hoja"

        // la barra de lo elegido
        val barraAntes = barra.visibility
        barra.visibility = if (e.selVisible) VISIBLE else GONE
        if (barraAntes != VISIBLE && barra.visibility == VISIBLE) Animar.aparecer(barra, 18f, .96f)
        barra.titulo.texto = e.selTexto ?: ""
        val esVano = e.modoSel == "vano"; val esElem = e.modoSel == "elem"; val poniendo = e.modoSel == "colocar"; val esCuarto = e.modoSel == "cuarto"
        val trazo = e.modoSel == "todo" || e.modoSel == "uno"
        fun ver(v: View, si: Boolean) { val q = if (si) VISIBLE else GONE; if (v.visibility != q) v.visibility = q }
        ver(alcance, trazo && !e.esLibre); ver(aVano, e.puedeVano); ver(aLocal, e.esLocal); ver(aCara, trazo && e.puedeCambiarCara)
        ver(aMedidas, esVano); ver(aAbatir, esVano && e.vanoAbatible); ver(aMano, esVano && e.vanoAbatible)
        val el = e.elem
        val gira = esElem && (el == "simbolo" || el == "corte" || (el == "mueble" && Muebles.gira(e.elemClave)))
        ver(aEditar, esElem && el != "simbolo" && el != "terreno"); ver(aFoto, esElem && e.elemFoto)
        ver(aGirar, gira); ver(aDuplicar, esElem && (el == "simbolo" || el == "mueble"))
        ver(aAlargar, e.puedeAlargar); ver(aRedondear, e.puedeRedondear); ver(aEsquina, e.puedeEsquina); ver(aDiagonal, e.puedeDiagonal)
        ver(aBorrar, !((e.modoSel == "punto" && !e.puedeBorrarPunto) || poniendo || esCuarto))
        ver(aSeparar, e.puedeSeparar); ver(aCorregir, e.esLibre && !(trazo && e.modoSel == "todo" && hoja.clase != "alzado")); ver(aTipoVano, esVano); ver(aGrosor, trazo && hoja.clase != "alzado")
        ver(aDibujarCorte, esElem && el == "corte" && hoja.clase == "planta")
        val enPlanta = hoja.clase != "alzado"
        ver(aConvertir, trazo && !e.esLibre && enPlanta); ver(aColumna, trazo && e.chico && e.usoSel != "columna" && enPlanta)
        // 2.18: Mover y Dividir toman el lado tocado aunque esté elegido todo el trazo (sin cambiar a «Solo este muro»)
        val objeto = e.cerrado && e.usoSel in Forma.OBJETOS
        ver(aMover, trazo && e.ladoRecto && !objeto); ver(aDistancia, trazo && !e.esLibre && e.ladoRecto && !objeto)
        aDistancia.activo = e.colocando?.startsWith("paralelo:") == true; ver(aDividir, trazo && !e.esLibre && e.ladoRecto && !objeto)
        ver(aAltura, trazo && enPlanta && e.usoSel != "columna")
        aConvertir.activo = popoverTipo == "convertir"
        val esEsc = esElem && el == "mueble" && trazario.core.Escaleras.es(e.elemClave)
        ver(aVoltearEsc, esEsc); ver(aDebajo, esEsc); aDebajo.activo = popoverTipo == "debajo"
        ver(aForma, trazo && e.modoSel == "todo" && enPlanta); aForma.activo = popoverTipo == "forma"
        aTipoVano.activo = popoverTipo == "tipovano"; aGrosor.activo = popoverTipo == "grosor"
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
            teclado.mostrar(t); if (teclado.visibility != VISIBLE) { teclado.visibility = VISIBLE; Animar.aparecer(teclado, 8f, .95f) }
            if (t.aviso != null && t.aviso != ultimoAviso) aviso.mostrar(t.aviso!!)
            ultimoAviso = t.aviso
        } else { teclado.visibility = GONE; ultimoAviso = null }
        if (!pl.popVisible && popover != null) cerrarPopover()
        // batería: solo se vuelve a maquetar si cambió algo que mueve controles
        // (la visibilidad y los textos de cada control ya piden maquetar por su cuenta)
        val clave = Triple(pl.padPos, popoverTipo, hoja.clase)
        if (clave != ultimaClave) { ultimaClave = clave; requestLayout() }
    }
    private var ultimaClave: Any? = null
    /** 2.17: el «Conservar mi trazo» con que se pintó (al cambiarlo se repinta el plano). */
    private var dobleVisto = true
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
            "hoja" -> panelHojas()
            "goma" -> PanelGoma(context, pl.prefs.modoGoma, alModo = { m -> pl.prefs.modoGoma = m; acciones.prefsCambiadas(pl.prefs) },
                alVaciar = { cerrarYActualizar(); pl.hojaNueva(); actualizar() })
            "menu", "vista", "exportar" -> PanelMenu(context, when (tipo) { "vista" -> "Vista"; "exportar" -> "Exportar"; else -> hoja.nombre }, "${libreta.nombre} · " + when (hoja.clase) { "alzado" -> "alzado"; "corte" -> "corte"; else -> "planta" },
                Exportar.hayDwg, pl.elems.any { it.tipo == "nota" && it.foto.isNotEmpty() }, pl.prefs.cotas, pl.prefs.areas, pl.prefs.totales, nombreCalco(), hoja.clase,
                alExportar = { f, compartir -> cerrarYActualizar(); acciones.exportar(pl, nombre, f, compartir) },
                alPdf = { cerrarPopover(); alternarPopover("pdf") },
                alFotos = { cerrarYActualizar(); compartirFotos(nombre) },
                alCotas = { if (it != pl.prefs.cotas) pl.alternarCotas() },
                alAreas = { if (it != pl.prefs.areas) pl.alternarAreas() },
                alTotales = { pl.prefs.totales = it; acciones.prefsCambiadas(pl.prefs); pl.render() },
                alCalco = { cerrarPopover(); alternarPopover("calco") },
                alEncuadrar = { cerrarYActualizar(); encuadrar() },
                alHojas = { cerrarPopover(); alternarPopover("hoja") },
                alCuantificar = { cerrarPopover(); alternarPopover("cuantificar") },
                alAjustes = { cerrarPopover(); alternarPopover("ajustes") },
                alCerrar = { cerrarYActualizar() },
                secciones = when (tipo) { "vista" -> setOf("vista"); "exportar" -> setOf("exportar")
                    else -> if (celular) setOf("exportar", "vista", "hoja", "app") else setOf("app") })
            "buscar" -> PanelBuscar(context, comandos(), comandosInicio(), alCerrar = { cerrarYActualizar() })
            "modos" -> PanelMuro(context, grosores, refs, arriba = filasModos())
            "ajustes" -> PanelAjustes(context, pl.prefs, plano.permitirViwoods || EnoteViwoods().disponible() || BuildConfig.FLAVOR == "viwoods", plano.estadoTinta,
                alCambiar = { p ->
                    acciones.prefsCambiadas(p)
                    val v = p.tinta != "basica"
                    if (v != plano.permitirViwoods) { plano.permitirViwoods = v; panelAjustes?.estadoTinta(plano.estadoTinta) }
                    if (p.trazoDoble != dobleVisto) { dobleVisto = p.trazoDoble; pl.render() }
                },
                alRegistro = { cerrarYActualizar(); acciones.compartirRegistro() },
                laser = acciones.estadoLaser(), laserConectado = acciones.laserConectado(),
                alLaser = { acciones.alternarLaser(); panelAjustes?.estadoLaser(acciones.estadoLaser(), acciones.laserConectado()) },
                respaldo = true, alCarpeta = { cerrarYActualizar(); acciones.elegirCarpetaRespaldo() },
                alLapiz = { plano.ajustesLapizCambiados() }, alProbarLapiz = { abrirPruebaLapiz() }, alMedir = { abrirMedicion() },
                alRespaldar = { cerrarYActualizar(); guardarAhora { acciones.respaldar(libreta.id, true) } },
                alVolver = if (celular) ({ cerrarPopover(); alternarPopover("menu") }) else null, alCerrar = { cerrarYActualizar() }).also { panelAjustes = it }
            "biblioteca" -> PanelBiblioteca(context, pl.clase, if (pl.clase == "planta") pl.espacioDelLocal() else null,
                alElegir = { que -> cerrarPopover(); pl.prepararColocar(que); actualizar() }, alCerrar = { cerrarYActualizar() })
            "grosor" -> PanelMuro(context, grosores, null)
            "vanos" -> Menu(context, "Poner en este muro", Vano.TIPOS.map { (t, n, _) ->
                Triple(n, if (Vano.esVentana(t)) "ventana" else "puerta", { cerrarPopover(); pl.agregarVano(t); actualizar() }) })
            "local" -> menuLocal()
            "cuantificar" -> PanelCuantificacion(context, pl, alCsv = { compartir -> cerrarYActualizar()
                    acciones.entregar(trazario.core.Cuantificacion.csv(pl, libreta.nombre, hoja.nombre).toByteArray(Charsets.UTF_8), Exportar.nombreArchivo("$nombre - áreas", "csv"), "csv", compartir) },
                alCerrar = { cerrarYActualizar() })
            "contexto" -> Menu(context, pl.estadoUi().selTexto, accionesBarra().map { b ->
                Triple(b.etiqueta, b.icono, { cerrarPopover(); b.alTocar?.invoke(); actualizar() }) }, peligrosa = aBorrar.etiqueta)
            "convertir" -> { val est = pl.estadoUi()
                val ops = Forma.USOS.filter { (u, _) -> est.cerrado || u !in Forma.OBJETOS }.map { (u, n) ->
                    val det = when (u) { "" -> "con su grosor, hasta el techo"; "bajo" -> "sin rayado, con su altura"; "barra" -> "ancho, altura y a qué distancia de la línea"
                        "isla" -> "forma cerrada, no cuenta como cuarto"; "mesa" -> "forma cerrada, no cuenta como cuarto"; else -> "elemento estructural, relleno" }
                    Triple(n + " · " + det + (if (est.usoSel == u) "  ✓" else ""), if (u == "") "grosor" else if (u == "columna") "columna" else "convertir", { cerrarPopover(); pl.convertir(u); actualizar() }) }
                Menu(context, if (est.modoSel == "uno") "Convertir este lado en" else "Convertir en", ops) }
            "forma" -> { alternativas = pl.alternativas()
                // 2.21: «Corregir» del trazo a mano alzada vive aquí (no se repite en la barra)
                val corregir = if (pl.estadoUi().esLibre) listOf(Triple("Corregir (automático)", "corregir", { cerrarPopover(); pl.corregirLibre(); actualizar() })) else emptyList()
                Menu(context, "Volver geometría", corregir + alternativas.map { a ->
                    val ic = when (a.clave) { "recta" -> "line"; "arco" -> "arc"; "mano" -> "trazolibre"; else -> a.clave }
                    Triple(a.nombre, ic, { cerrarPopover(); pl.volverGeometria(a); actualizar() }) }) }
            "debajo" -> { val uso = pl.selElemento()?.texto ?: ""
                Menu(context, "Debajo de la escalera", trazario.core.Escaleras.USOS.map { (u, n) ->
                    Triple(n + (if (u == uso) "  ✓" else ""), if (u.isEmpty()) "x" else "debajo", { cerrarPopover(); pl.usoEscalera(u); actualizar() }) }) }
            "tipovano" -> {
                Menu(context, "Cambiar a", Vano.TIPOS.map { (t, n, _) ->
                    Triple(n, if (t == "vano") "hueco" else if (Vano.esVentana(t)) "ventana" else "puerta", { cerrarPopover(); pl.cambiarTipoVano(t); actualizar() }) }) }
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
        Animar.aparecer(v, if (tipo in setOf("vanos", "local", "mas", "grosor", "muro", "goma", "tipovano", "contexto") || (celular && tipo != "hoja")) 14f else -10f)
        actualizar()
    }

    /** 2.21: aviso al abrir la hoja (p. ej. el corte se rehízo con la planta). */
    fun avisoAlAbrir(t: String) { h.post { aviso.mostrar(t) } }

    /** 2.14: las hojas de la libreta por tipo; cambiar de hoja y agregar planta, alzado o corte. */
    private fun panelHojas(): View {
        val info = libretas.info(libreta.id) ?: libreta
        // el tipo de esta hoja puede no estar guardado aún: se muestra el de la pantalla
        val vista = info.copy(hojas = info.hojas.map { if (it.id == hoja.id) it.copy(nombre = hoja.nombre, clase = hoja.clase) else it })
        return PanelHojas(context, vista, hoja.id, hoja.clase,
            alAbrir = { hid -> cerrarPopover(); acciones.irAHoja(hid) },
            alAgregar = { nombre, clase, copiar -> cerrarPopover(); agregarHoja(vista, nombre, clase, copiar) },
            alClase = { c -> fijarClase(c); cerrarPopover(); alternarPopover("hoja") },
            alCerrar = { cerrarYActualizar() },
            alTrazarCorte = if (hoja.clase == "planta") ({ cerrarPopover(); pl.prepararColocar("corte"); actualizar() }) else null,
            cortes = basePlanta(vista)?.let { b -> elemsDe(b) }?.filter { it.tipo == "corte" }?.map { it.texto }?.distinct() ?: emptyList())
    }

    /** 2.17: la hoja de corte de la línea elegida (si ya hay una con ese nombre, agrega «… 2»). */
    private fun dibujarCorte() {
        val e = pl.selElemento()?.takeIf { it.tipo == "corte" } ?: return
        val info = libretas.info(libreta.id) ?: libreta
        val nombres = info.hojas.map { it.nombre }.toSet()
        agregarHoja(info, PanelHojas.libre("Corte ${e.texto}-${e.texto}′", nombres), "corte", true)
    }

    /** La planta de referencia para una hoja nueva: la abierta si es planta, o la primera de la libreta. */
    private fun basePlanta(info: Libretas.InfoLibreta): String? = if (hoja.clase == "planta") hoja.id else info.hojas.firstOrNull { it.clase == "planta" }?.id
    private fun elemsDe(hid: String): List<trazario.core.Elemento> = if (hid == hoja.id) pl.elems else libretas.cargarHoja(libreta.id, hid).elems
    private fun formasDe(hid: String): List<trazario.core.Forma> = if (hid == hoja.id) pl.shapes else libretas.cargarHoja(libreta.id, hid).shapes

    /** Crea la hoja y la abre. Una planta nueva lleva de calco la planta abierta (o la primera), para dibujar encima. */
    private fun agregarHoja(info: Libretas.InfoLibreta, nombre: String, clase: String, copiar: Boolean = false) {
        try {
            // 2.17: alzado o corte sacados de la planta (si no se puede, se avisa y no se crea la hoja)
            if (clase != "planta" && copiar) {
                val b = basePlanta(info)
                // 2.21: queda conectada a la planta (se rehace sola al abrirla si la planta cambió)
                val fuente = Proyeccion.fuenteDe(nombre, clase)
                val r = if (b == null) null else Proyeccion.generar(formasDe(b), elemsDe(b), fuente)
                if (b == null || r == null) { aviso.mostrar(if (b == null) "No hay planta de dónde sacarlo" else "La planta no tiene muros con grosor que se vean de ese lado"); return }
                val nueva = libretas.crearHoja(libreta.id, nombre, clase)
                val h = libretas.cargarHoja(libreta.id, nueva.id); h.origen = b; h.fuente = fuente
                Proyeccion.sincronizar(h, formasDe(b), elemsDe(b)); libretas.guardarHoja(libreta.id, h)
                Registro.log("Hoja nueva: $nombre ($clase) conectada a la planta: ${h.auto.size} líneas, ${h.autoElems.size} elementos")
                acciones.irAHoja(nueva.id); return
            }
            val nueva = libretas.crearHoja(libreta.id, nombre, clase)
            val base = if (clase != "planta") null else basePlanta(info)
            if (base != null) { val h = libretas.cargarHoja(libreta.id, nueva.id)
                if (copiar) {
                    // 2.16: copia de los muros de la planta de abajo (sin puertas, ventanas ni nombres) y de sus ejes
                    val (formas, sig) = if (base == hoja.id) deepCopy(pl.shapes) to pl.nextId else libretas.cargarHoja(libreta.id, base).let { deepCopy(it.shapes) to it.nextId }
                    for (s in formas) { s.vanos = mutableListOf(); s.nombre = ""; s.altura = 0.0 }
                    h.shapes = formas; h.nextId = sig
                    h.elems = (if (base == hoja.id) pl.elems else libretas.cargarHoja(libreta.id, base).elems).filter { it.tipo == "eje" }.toMutableList()
                    h.vista = Vista(pl.view.x, pl.view.y, pl.view.z)
                } else h.calco = base
                libretas.guardarHoja(libreta.id, h) }
            Registro.log("Hoja nueva: $nombre ($clase)" + (if (base != null) (if (copiar) ", con copia de muros" else ", con calco") else ""))
            acciones.irAHoja(nueva.id)
        } catch (e: Exception) { Registro.log("Agregar hoja falló: $e"); aviso.mostrar("No se pudo agregar la hoja") }
    }

    /** Celular: Orto, Eje guía e Imán arriba de la tarjeta de grosor. */
    private fun filasModos(): List<View> {
        val c = context
        val o = Interruptor(c, "Orto").apply { encendido = pl.prefs.orto; alCambiar = { if (it != pl.prefs.orto) alternarOrto() } }
        val g = Interruptor(c, "Eje guía").apply { encendido = AjustesLapiz.ejeGuia; alCambiar = { if (it != AjustesLapiz.ejeGuia) alternarGuia() } }
        val i = Interruptor(c, "Imán").apply { encendido = pl.prefs.iman; alCambiar = { if (it != pl.prefs.iman) alternarIman() } }
        return listOf(Ui.titulo(c, "Modos"), Ui.fila(c, "Orto", "Endereza a 0° y 90°", o, false),
            Ui.fila(c, "Eje guía", "Línea punteada al alinearte con un vértice", g, true), Ui.fila(c, "Imán", "Las puntas se pegan al vértice cercano", i, true))
    }

    /** Lo que encuentra Buscar: herramientas, modos, grosores, exportar, vista, hoja y todas las piezas de la biblioteca. */
    private fun comandos(): List<Comando> {
        val L = ArrayList<Comando>()
        fun c(n: String, d: String?, ic: String?, pal: String = "", a: () -> Unit) = L.add(Comando(n, d, ic, pal) { cerrarPopover(); a(); actualizar() })
        val nombre = "${libreta.nombre} - ${hoja.nombre}"
        c("Lápiz", "Herramienta", "pen", "dibujar trazar muro") { pl.elegirHerramienta("pen") }
        c("Mano", "Herramienta", "hand", "mover desplazar pan") { pl.elegirHerramienta("pan") }
        c("Goma", "Herramienta", "erase", "borrar borrador recortar") { pl.elegirHerramienta("erase") }
        c("Biblioteca", "Muebles, vegetación, símbolos", "biblioteca", "catalogo") { alternarPopover("biblioteca") }
        c("Áreas y muros", "Tabla de locales y m² de muro, CSV", "local", "cuantificacion presupuesto superficie") { alternarPopover("cuantificar") }
        c("Cuarto por medidas", "Tocas dónde va y escribes cada lado", "local", "rectangulo habitacion") { pl.prepararColocar("medida:cuarto") }
        c("Muro por medidas", "Tocas dónde empieza y escribes el largo", "line", "linea pared") { pl.prepararColocar("medida:muro") }
        c("Puerta", "Toca el muro donde va", "puerta", "vano") { pl.prepararColocar("vano:puerta") }
        c("Ventana", "Toca el muro donde va", "ventana", "vano") { pl.prepararColocar("vano:ventana") }
        c("Hueco (vano)", "Toca el muro donde va", "hueco", "vano abertura") { pl.prepararColocar("vano:vano") }
        c("Nota o foto", "Anotar", "nota", "texto comentario camara") { pl.prepararColocar("nota") }
        if (hoja.clase == "alzado") { c("Terreno ±0.00", "Anotar", "terreno", "nivel suelo") { pl.prepararColocar("terreno") }; c("Nivel", "Anotar", "nivelz", "altura") { pl.prepararColocar("nivelz") } }
        else { c("Eje", "Anotar", "eje", "reticula") { pl.prepararColocar("eje") }; c("Nivel de piso", "Anotar", "nivel", "npt") { pl.prepararColocar("nivel") }
            c("Línea de corte", "Anotar", "corte", "seccion") { pl.prepararColocar("corte") } }
        c("Volver geometría", "Formas parecidas al trazo elegido", "geometria", "forma circulo cuadrado rectangulo triangulo recta arco reconocer corregir") {
            if (pl.sel() != null) alternarPopover("forma") else aviso.mostrar("Toca primero el trazo") }
        if (hoja.clase == "planta") c("Escalera", "Recta, en L, en U o caracol", "escalera", "escaleras subir bajar peldaños caracol helicoidal bodega bajo") {
            PanelBiblioteca.pestanaPlanta = "escaleras"; alternarPopover("biblioteca") }
        if (hoja.clase != "alzado") {
            c("Convertir en barra, muro bajo, isla, mesa o columna", "Elige un trazo primero", "convertir", "cocina barra isla mesa columna estructural pretil") { if (pl.sel() != null) alternarPopover("convertir") else aviso.mostrar("Toca primero el trazo que quieres convertir") }
            c("Mover un muro entero", "Elige el muro y «Solo este muro», luego arrastra o escribe", "mover", "alinear eje desplazar recorrer") { if (pl.sel() != null) { pl.elegirAlcance("uno"); pl.medirMover() } else aviso.mostrar("Toca primero el muro que quieres mover") }
            c("Separar dos muros paralelos a una distancia", "Elige un muro, «Distancia» y toca el paralelo: se mueve ese", "paralelo", "paralelo separacion separación distancia offset ancho libre entre muros pasillo") { if (pl.sel() != null) { pl.elegirAlcance("uno"); pl.empezarParalelo() } else aviso.mostrar("Toca primero el muro que se queda quieto") }
            c("Dividir un muro", "Para darle a cada parte su grosor, altura o uso", "dividir", "partir cortar segmento") { if (pl.sel() != null) { pl.elegirAlcance("uno"); pl.dividirLado() } else aviso.mostrar("Toca primero el muro que quieres dividir") }
        }
        c("Deshacer", null, "undo", "atras") { pl.deshacer() }
        c("Rehacer", null, "redo") { pl.rehacer() }
        c("Encuadrar el dibujo", "Vista", "fit", "zoom todo ajustar") { encuadrar() }
        c("Acercar", "Vista", "plus", "zoom") { zoomSuave(1.4) }
        c("Alejar", "Vista", "minus", "zoom") { zoomSuave(1 / 1.4) }
        c("Orto", if (pl.prefs.orto) "Encendido · toca para apagar" else "Apagado · toca para encender", "orto", "90 recto escuadra") { alternarOrto() }
        c("Eje guía", if (AjustesLapiz.ejeGuia) "Encendido · toca para apagar" else "Apagado · toca para encender", "guia", "alinear") { alternarGuia() }
        c("Imán", if (pl.prefs.iman) "Encendido · toca para apagar" else "Apagado · toca para encender", "iman", "pegar snap") { alternarIman() }
        for (b in grosores) c(if (b.th == 0.0) "Línea sin grosor" else "Muro de ${b.etiqueta} cm", "Grosor", null, "grosor espesor") { pl.elegirGrosor(b.th); grosorSesion = pl.curTh }
        for (b in refs) c("Referencia ${b.etiqueta.lowercase()}", b.contentDescription?.toString(), null, "cara linea") { pl.elegirRef(b.ref) }
        c("Exportar DXF", "Guardar", "dxf", "autocad") { acciones.exportar(pl, nombre, "dxf", false) }
        c("Compartir DXF", "Enviar", "dxf", "autocad mandar") { acciones.exportar(pl, nombre, "dxf", true) }
        if (Exportar.hayDwg) { c("Exportar DWG", "Guardar", "dxf", "autocad") { acciones.exportar(pl, nombre, "dwg", false) }
            c("Compartir DWG", "Enviar", "dxf", "autocad mandar") { acciones.exportar(pl, nombre, "dwg", true) } }
        c("PDF a escala", "Exportar", "doc", "imprimir") { alternarPopover("pdf") }
        c("Cotas", if (pl.prefs.cotas) "Visibles · toca para ocultar" else "Ocultas · toca para mostrar", "cotas", "medidas") { pl.alternarCotas() }
        c("Áreas", if (pl.prefs.areas) "Visibles · toca para ocultar" else "Ocultas · toca para mostrar", "local", "m2 superficie") { pl.alternarAreas() }
        c("Calco de otra hoja", "Vista", "calco", "fondo") { alternarPopover("calco") }
        c("Hojas y plantas", "Agregar planta alta, alzado o corte", "planta", "nivel piso hoja nueva") { alternarPopover("hoja") }
        c("Hoja de planta", "Tipo de hoja", "planta") { fijarClase("planta") }
        c("Hoja de alzado", "Tipo de hoja", "fachada") { fijarClase("alzado") }
        c("Hoja de corte", "Tipo de hoja", "cortehoja", "seccion") { fijarClase("corte") }
        c("Corte o fachada desde la planta", "Hojas · se dibuja solo", "fachada", "alzado seccion automatico generar") { alternarPopover("hoja") }
        c("Ajustes", "App", "ajustes", "configuracion lapiz laser respaldo") { alternarPopover("ajustes") }
        c("Volver a las libretas", null, "libreta", "salir") { salir() }
        // las piezas de la biblioteca que sirven en esta hoja
        val espacios = if (hoja.clase == "planta") Muebles.ESPACIOS + Muebles.VEGETACION else Muebles.ALZADO
        for (e in espacios) for (m in e.muebles) c(m.nombre, "${e.nombre} · ${trazario.core.Js.toFixed(m.ancho, 2)} × ${trazario.core.Js.toFixed(m.fondo, 2)}",
            if (e.categoria == "vegetacion") "arbol" else if (e.categoria == "alzado") "fachada" else "mueble", e.categoria) { pl.prepararColocar("mueble:${m.clave}") }
        if (hoja.clase == "planta") for (sb in Simbolos.TODOS.filter { it.enCatalogo }) c(sb.nombre, "Símbolo · ${sb.grupo}", "simbolos", "instalacion") { pl.prepararColocar("simbolo:${sb.clave}") }
        return L
    }
    /** Lo que se ve antes de escribir. */
    private fun comandosInicio(): List<Comando> {
        val todos = comandos(); val q = listOf("Encuadrar el dibujo", "Exportar DXF", "PDF a escala", "Cotas", "Orto", "Imán", "Calco de otra hoja", "Ajustes")
        return q.mapNotNull { n -> todos.firstOrNull { it.nombre == n } }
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
            aSeparar -> ops.add(Triple("Separar en este punto", "separar", { cerrarYActualizar(); pl.separarPunto() }))
            aCorregir -> ops.add(Triple("Corregir a geometría limpia", "corregir", { cerrarYActualizar(); pl.corregirLibre() }))
            aDibujarCorte -> ops.add(Triple("Dibujar la hoja de este corte", "cortehoja", { cerrarPopover(); dibujarCorte() }))
            aTipoVano -> ops.add(Triple("Cambiar a otro tipo", "puerta", { cerrarPopover(); alternarPopover("tipovano") }))
            aGrosor -> ops.add(Triple("Grosor del muro", "grosor", { cerrarPopover(); alternarPopover("grosor") }))
            aRedondear -> ops.add(Triple("Redondear la esquina", "redondear", { cerrarPopover(); pl.pedirRadio(); actualizar() }))
            aEsquina -> ops.add(Triple("Unir en esquina con la punta cercana", "esquina", { cerrarYActualizar(); pl.unirEsquina() }))
            aDiagonal -> ops.add(Triple("Corregir con la diagonal", "diagonal", { cerrarPopover(); pl.pedirDiagonal(); actualizar() }))
            aMedidas -> ops.add(Triple("Medidas y alturas", "regla", { cerrarYActualizar(); aMedidas.alTocar?.invoke() }))
            aForma -> ops.add(Triple("Volver geometría: formas parecidas", "geometria", { cerrarPopover(); alternarPopover("forma") }))
            aVoltearEsc -> ops.add(Triple("Voltear la escalera (gira al otro lado)", "voltear", { cerrarYActualizar(); pl.voltearEscalera() }))
            aDebajo -> ops.add(Triple("Qué hay debajo: bodega, baño, cava…", "debajo", { cerrarPopover(); alternarPopover("debajo") }))
            aConvertir -> ops.add(Triple("Convertir en muro bajo, barra, isla, mesa o columna", "convertir", { cerrarPopover(); alternarPopover("convertir") }))
            aColumna -> ops.add(Triple("Hacerlo columna (estructural)", "columna", { cerrarYActualizar(); pl.convertir("columna") }))
            aMover -> ops.add(Triple("Mover este muro entero", "mover", { cerrarPopover(); pl.medirMover(); actualizar() }))
            aDistancia -> ops.add(Triple("Distancia a otro muro paralelo", "paralelo", { cerrarPopover(); pl.empezarParalelo(); actualizar() }))
            aDividir -> ops.add(Triple("Dividir este muro en dos", "dividir", { cerrarYActualizar(); pl.dividirLado() }))
            aAltura -> ops.add(Triple("Altura, grosor y desfase", "altura", { cerrarPopover(); pl.medirUso(); actualizar() }))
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
        if (v is PanelBuscar) v.ocultarTeclado()
        // el panel de grosor tiene prestados los botones de la barra: se quita al instante y se devuelven
        if (v is PanelMuro) { removeView(v); armarHerramientas(celular) } else Animar.desaparecer(v) { removeView(v) }
        popover = null; popoverTipo = ""; panelAjustes = null; pl.popVisible = false
    }

    // ---------- maquetación ----------
    /** Arriba de lo que ocupa la orilla de abajo (barra de herramientas del celular y barra de lo elegido). */
    private var topeAbajo = 0
    private var topeArriba = 0

    /** Arriba de la fila de abajo (modos y zoom en tableta): ahí va la barra de lo elegido. */
    private var topeFila = 0
    /** El zoom no cupo junto a los modos y subió un renglón. */
    private var zoomArriba = false

    override fun onMeasure(w: Int, hh: Int) {
        val W = MeasureSpec.getSize(w); val H = MeasureSpec.getSize(hh)
        setMeasuredDimension(W, H)
        val cel = W / Estilo.densidad < 600
        val panelMuro = popoverTipo == "muro" || popoverTipo == "grosor" || popoverTipo == "modos"
        if (cel != celular && !panelMuro) armarHerramientas(cel)
        // tableta angosta: si los modos completos chocan con el zoom, el grosor y la referencia van en un botón
        if (!celular && !panelMuro) {
            val debe = W / Estilo.densidad < 820
            if (debe != recogidaSola) { recogidaSola = debe; armarHerramientas(false) }
        }
        plano.measure(MeasureSpec.makeMeasureSpec(W, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(H, MeasureSpec.EXACTLY))
        // el nombre de la hoja se acorta para que las dos islas de arriba nunca se encimen
        tituloHoja.maxAncho = Int.MAX_VALUE
        for (v in listOf(pMenu, pZoom, pModos, pTop)) v.measure(0, 0)
        pHist.measure(0, 0)
        if (!celular) {
            val sobra = W - dp(36) - pMenu.measuredWidth - pHist.measuredWidth
            if (sobra < 0) { tituloHoja.maxAncho = Math.max(dp(60), tituloHoja.measuredWidth + sobra); pHist.measure(0, 0) }
        }
        pZoom.visibility = if (celular) GONE else VISIBLE
        zoomArriba = false
        val filaAbajo = if (celular) pTop.measuredHeight else pZoom.measuredHeight
        topeFila = H - dp(12) - filaAbajo
        // la escala gráfica: en tableta va en la esquina de abajo a la izquierda (ahí no hay islas; 2.14, Rafael: «ya no
        // está en la esquina inferior izquierda»); en el celular, arriba de la barra de herramientas y de la de lo elegido
        // (siempre con lugar para la barra de lo elegido: así no hay que repintar el plano cuando aparece)
        pl.margenInferior = if (celular) (dp(12) + filaAbajo + dp(8 + 62)) / Estilo.densidad.toDouble() else 0.0
        barra.anchoMax = if (celular) W - dp(16) else W - 2 * (pTop.measuredWidth + dp(20))
        barra.measure(MeasureSpec.makeMeasureSpec(W, MeasureSpec.AT_MOST), 0)
        teclado.measure(0, 0)
        // lo que queda libre entre las islas de arriba y las de abajo (los paneles del celular caben ahí)
        topeArriba = dp(12) + Math.max(pHist.measuredHeight, pMenu.measuredHeight) + dp(8)
        topeAbajo = if (celular) H - dp(12) - pTop.measuredHeight - (if (barra.visibility == VISIBLE) barra.measuredHeight + dp(8) else 0) - dp(8)
            else H - dp(12)
        popover?.let { p ->
            val ancho = when (popoverTipo) { "menu", "ajustes", "hoja" -> 380; "goma" -> 340; "biblioteca" -> 460; "calco" -> 320; "vanos" -> 300; "pdf" -> 360; "local", "mas", "vista", "exportar" -> 340; "tipovano" -> 300; "convertir" -> 420; "debajo" -> 300; "forma" -> 300; "contexto" -> 300; "cuantificar" -> 440; "buscar" -> 420; else -> 380 }
            val anchoPx = if (celular && popoverTipo != "muro" && popoverTipo != "grosor") W - dp(16) else Math.min(dp(ancho), W - dp(24))
            val altoMax = if (celular) topeAbajo - topeArriba else if (popoverTipo in setOf("vanos", "local", "mas", "grosor", "muro", "tipovano")) topeFila - dp(160) else topeAbajo - topeArriba
            val exacto = !(popoverTipo == "muro" || popoverTipo == "grosor")
            p.measure(MeasureSpec.makeMeasureSpec(anchoPx, if (exacto) MeasureSpec.EXACTLY else MeasureSpec.AT_MOST),
                MeasureSpec.makeMeasureSpec(Math.max(dp(160), altoMax), MeasureSpec.AT_MOST))
        }
        capa?.measure(MeasureSpec.makeMeasureSpec(W, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(H, MeasureSpec.EXACTLY))
        visor?.measure(MeasureSpec.makeMeasureSpec(W, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(H, MeasureSpec.EXACTLY))
        medicion?.measure(MeasureSpec.makeMeasureSpec(W - dp(32), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec((H * .42).toInt(), MeasureSpec.EXACTLY))
        aviso.maxWidth = (W * .9f).toInt(); aviso.measure(MeasureSpec.makeMeasureSpec((W * .9f).toInt(), MeasureSpec.AT_MOST), 0)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val W = r - l; val H = b - t
        plano.layout(0, 0, W, H)
        fun pon(v: View, x: Int, y: Int) = v.layout(x, y, x + v.measuredWidth, y + v.measuredHeight)
        val m = dp(12)
        pon(pHist, m, m)
        pon(pMenu, W - m - pMenu.measuredWidth, m)
        if (celular) {
            // celular: las herramientas abajo, al alcance del pulgar; lo elegido justo encima
            pon(pTop, (W - pTop.measuredWidth) / 2, H - m - pTop.measuredHeight)
            pon(barra, ((W - barra.measuredWidth) / 2).coerceAtLeast(dp(8)), pTop.top - dp(8) - barra.measuredHeight)
            pZoom.layout(-10000, 0, -10000 + pZoom.measuredWidth, pZoom.measuredHeight)
            pModos.layout(-10000, 0, -10000 + pModos.measuredWidth, pModos.measuredHeight)
        } else {
            // (6) zoom abajo a la derecha
            pModos.layout(-10000, 0, -10000 + pModos.measuredWidth, pModos.measuredHeight)
            pon(pZoom, W - m - pZoom.measuredWidth, H - m - pZoom.measuredHeight)
            // (3) el riel, centrado entre las islas de arriba y la orilla de abajo
            val libre0 = topeArriba; val libre1 = H - m
            pon(pTop, m, Math.max(libre0, libre0 + (libre1 - libre0 - pTop.measuredHeight) / 2))
            // (5) lo elegido abajo al centro; si choca con el zoom o con el riel, sube un renglón
            var bx = (W - barra.measuredWidth) / 2; var by = H - m - barra.measuredHeight
            if (bx + barra.measuredWidth > pZoom.left - dp(8)) bx = pZoom.left - dp(8) - barra.measuredWidth
            if (bx < pTop.right + dp(8) && by + barra.measuredHeight > pTop.top) bx = Math.max(bx, pTop.right + dp(8))
            if (bx + barra.measuredWidth > pZoom.left - dp(8)) { bx = ((W - barra.measuredWidth) / 2).coerceAtLeast(m); by = pZoom.top - dp(8) - barra.measuredHeight }
            pon(barra, bx, by)
        }
        pl.padPos?.let { (x, y) -> pon(teclado, (x * Estilo.densidad).toInt(), (y * Estilo.densidad).toInt()) } ?: pon(teclado, -10000, 0)
        popover?.let { p ->
            val pw = p.measuredWidth; val ph = p.measuredHeight
            fun bajoDe(v: View, x: Int) = pon(p, x.coerceIn(m, W - m - pw), v.bottom + dp(8))
            if (celular) {
                // celular: los paneles van a todo lo ancho, pegados arriba de las barras de abajo
                pon(p, ((W - pw) / 2).coerceAtLeast(dp(8)), (topeAbajo - ph).coerceAtLeast(topeArriba))
            } else when (popoverTipo) {
                // grosor y referencia salen arriba de los modos, sobre su botón
                // grosor y línea salen a un lado del riel, a la altura del Lápiz
                "muro", "grosor" -> pon(p, pTop.right + dp(8), (pTop.top + herramientas[0].second.top).coerceIn(topeArriba, Math.max(topeArriba, H - m - ph)))
                "goma" -> pon(p, pTop.right + dp(8), (pTop.top + herramientas[2].second.top).coerceIn(topeArriba, Math.max(topeArriba, H - m - ph)))
                // la biblioteca sale a un lado del riel, a la altura de su botón
                "biblioteca" -> pon(p, pTop.right + dp(8), (pTop.top + bBiblioteca.top - dp(40)).coerceIn(topeArriba, Math.max(topeArriba, topeAbajo - ph)))
                // los menús de lo elegido salen arriba de su barra
                // 2.16: el menú de mantener sale junto al dedo (abajo; si no cabe, arriba)
                "contexto" -> { val (cx, cy) = ctxPos ?: (W / 2 to H / 2)
                    val y = if (cy + dp(28) + ph <= H - m) cy + dp(28) else (cy - dp(28) - ph).coerceAtLeast(m)
                    pon(p, (cx - pw / 2).coerceIn(m, Math.max(m, W - m - pw)), y) }
                "vanos", "local", "mas", "tipovano", "convertir", "debajo", "forma" -> pon(p, (barra.left + barra.width / 2 - pw / 2).coerceIn(m, W - m - pw), (barra.top - dp(8) - ph).coerceAtLeast(m))
                "hoja" -> bajoDe(pHist, pHist.left + tituloHoja.left)
                "vista", "calco" -> bajoDe(pMenu, pMenu.left + bVista.left)
                "exportar", "pdf", "cuantificar" -> bajoDe(pMenu, pMenu.left + bExportar.left)
                "buscar" -> bajoDe(pMenu, pMenu.left + bBuscar.left)
                // el menú y lo que sale de él cuelgan de su botón
                else -> pon(p, W - m - pw, pMenu.bottom + dp(8))
            }
        }
        val avisoY = if (celular) (if (barra.visibility == VISIBLE) barra.top else pTop.top) - dp(12) - aviso.measuredHeight
            else (if (barra.visibility == VISIBLE) barra.top else pZoom.top) - dp(10) - aviso.measuredHeight
        pon(aviso, (W - aviso.measuredWidth) / 2, avisoY)
        capa?.layout(0, 0, W, H)
        visor?.layout(0, 0, W, H)
        medicion?.let { it.layout(dp(16), dp(16), dp(16) + it.measuredWidth, dp(16) + it.measuredHeight) }
    }

    /** Rectángulos de los controles visibles (px locales del lienzo), para la entrada directa del lápiz. */
    private fun zonas(): List<Rect> = listOfNotNull(pHist, pTop, pModos, pMenu, pZoom, barra, teclado, popover, capa, visor, medicion).filter { it.visibility == VISIBLE && it.width > 0 && it.left > -5000 }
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

    fun pausar() { Vigia.activo = false; guardarAhora(); plano.limpiarCapa("pausa"); plano.detenerTinta() }

    /** El distanciómetro cambió de estado: se ve en Ajustes y, si se conecta o se pierde, en un aviso. */
    fun estadoLaser(e: String) {
        panelAjustes?.estadoLaser(e, acciones.laserConectado())
        if (e.startsWith("Conectado")) aviso.mostrar("$e · toca una cota y mide")
        else if (e.startsWith("No se") || e.startsWith("Enciende")) aviso.mostrar(e)
    }
    fun reanudar() { Vigia.activo = true; if (plano.listo && visor !is PruebaLapiz) plano.iniciarTinta() }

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
