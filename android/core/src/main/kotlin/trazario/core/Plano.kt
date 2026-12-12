package trazario.core

import trazario.core.Js.abs
import trazario.core.Js.cos
import trazario.core.Js.sin

/** Etiqueta de cota en pantalla (para tocarla y abrir el teclado). */
data class Etiqueta(val cx: Double, val cy: Double, val ang: Double, val w: Double, val h: Double, val id: Int, val i: Int, val nx: Double, val ny: Double) {
    /** 2.6: coseno y seno del ángulo, calculados una vez (chocaEtiqueta los usaba en cada prueba). */
    val co = cos(ang); val si = sin(ang)
}

/** Centro y esquinas (en medios anchos y altos) que [Plano.chocaEtiqueta] prueba de cada etiqueta. */
private val ESQUINAS_ETIQUETA = listOf(0.0 to 0.0, 1.0 to 1.0, -1.0 to 1.0, 1.0 to -1.0, -1.0 to -1.0)

/** Estado del teclado flotante mientras se edita un lado. */
class Edicion(
    val id: Int, val i: Int,
    val start: List<Forma>, var base: List<Forma>,
    var f: String, val vals: LinkedHashMap<String, Double>,
    var str: String, var fresh: Boolean, var anc: String,
) {
    /** Bug #21: el paso de deshacer se guarda con el primer cambio real. */
    var guardado = true
    /** Ancla impuesta por una unión ("a" o "b"), o null si se puede elegir. */
    var anclaForzada: String? = null
    /** Muro de muro a muro: su medida la dan los muros que une. */
    var bloqueado = false
    var aviso: String? = null
    /** Qué se mide: "lado" (la cota), "vano" (puerta o ventana [vano] del trazo) o "local" (altura del cuarto). */
    var tipo = "lado"
    var vano = -1
    /** 2.15: vano de antes (el de la separación «sep»: de su borde final al borde inicial de [vano]). */
    var vanoRef = -1
    /** 2.22 «Distancia»: el lado que se queda quieto ([refId], [refLado]); el que se mueve es ([id], [i]). */
    var refId = -1
    var refLado = -1
}

/**
 * 2.15: una cota parcial de la cadena de un lado con vanos (Rafael: «ya no puedo editar las cotas de cómo se divide»).
 * [campo]: "anc" (el vano mismo), "pos" (de la esquina [anc] al vano) o "sep" (entre el vano [ref] y [vano]).
 */
data class EtiquetaTramo(val cx: Double, val cy: Double, val ang: Double, val w: Double, val h: Double,
                         val id: Int, val vano: Int, val campo: String, val anc: String, val ref: Int = -1)

/** Lo que muestra la barra (equivale a ui() de la web). */
data class EstadoUi(
    val tool: String, val grosorActivo: Double, val puedeDeshacer: Boolean, val puedeRehacer: Boolean,
    val selVisible: Boolean, val selTexto: String?,
    val refActiva: String? = null, val puedeCambiarCara: Boolean = false,
    /** Alcance de la selección: "todo" el trazo, "uno" (solo el muro elegido) o "punto". */
    val modoSel: String = "todo", val puedeBorrarPunto: Boolean = false,
    /** Se puede poner una puerta o ventana en el lado tocado (es recto). */
    val puedeVano: Boolean = false,
    /** El trazo elegido es un local (cerrado): se le puede poner nombre y altura. */
    val esLocal: Boolean = false,
    /** Vano elegido: es puerta (abatible o doble: tiene abatimiento y mano). */
    val vanoAbatible: Boolean = false,
    /** Elemento elegido: su tipo ("nota", "simbolo", "eje", "nivel"), o null. */
    val elem: String? = null,
    /** La nota elegida tiene foto. */
    val elemFoto: Boolean = false,
    /** Clave del mueble o símbolo elegido (para saber si gira, si es de alzado…). */
    val elemClave: String = "",
    /** Lo que se va a poner con el siguiente toque o trazo (ver [Plano.colocando]). */
    val colocando: String? = null,
    /** 2.7: alargar las puntas sueltas hasta el muro de enfrente (extend). */
    val puedeAlargar: Boolean = false,
    /** 2.7: el punto elegido es una esquina de dos lados rectos: se puede redondear (fillet con radio). */
    val puedeRedondear: Boolean = false,
    /** 2.7: el punto elegido es una punta suelta con otra punta suelta cerca: se pueden unir en esquina (fillet 0). */
    val puedeEsquina: Boolean = false,
    /** 2.7: el punto elegido es de un cuarto de 4 lados: se puede corregir con la diagonal medida. */
    val puedeDiagonal: Boolean = false,
    /** 2.15: el punto elegido se puede separar (desoldar): abre el cuarto ahí o parte el trazo en dos. */
    val puedeSeparar: Boolean = false,
    /** 2.15: el trazo elegido es a mano alzada: se puede corregir a geometría limpia. */
    val esLibre: Boolean = false,
    /** 2.18: uso del lado elegido (o del objeto, o "" si es muro): "bajo", "barra", "isla", "mesa", "columna". */
    val usoSel: String = "",
    /** 2.18: el trazo elegido es cerrado (puede ser isla, mesa o columna) y si es chico (≤ 1.2 m: columna a la mano). */
    val cerrado: Boolean = false, val chico: Boolean = false,
    /** 2.18: el lado elegido (o el último tocado) es recto: se puede mover entero o dividir. */
    val ladoRecto: Boolean = false,
)

/** Lo que muestra el teclado flotante (setupPad/showVal). */
data class EstadoTeclado(
    val titulo: String, val campos: List<Pair<String, String>>, val campo: String, val esArco: Boolean,
    val ancla: String, val texto: String, val fresco: Boolean, val unidad: String,
    val ajuste: String = "v", val anclaForzada: String? = null, val bloqueado: Boolean = false, val aviso: String? = null,
    /** Fila de ancla: su título, o null para ocultarla. Fila de ajuste y tecla de curva: solo al medir lados. */
    val filaAncla: String? = "Queda fijo", val filaAjuste: Boolean = true, val curva: Boolean = true,
    /** 2.16: tecla «Siguiente lado» (levantar un cuarto escribiendo, lado tras lado). */
    val siguiente: Boolean = false,
)

/**
 * El plano y toda la lógica de la app (port 1:1 de web/src/app.js, sin DOM).
 * La interfaz (Android o pruebas) llama a estos métodos y escucha los avisos.
 */
/** Medida máxima que acepta el teclado (m): más que eso es un error de dedo y congelaría el dibujo. */
const val MAX_MEDIDA = 1000.0
/** 2.22: dos lados cuentan como paralelos hasta 3° de diferencia (seno de 3°). */
const val SENO_PARALELO = 0.0523
/** Campos del teclado al medir un mueble. */
val CAMPOS_MUEBLE = listOf("anc" to "Ancho", "fon" to "Fondo")

class Plano(var rnd: () -> Double = { Math.random() }, val compat: Boolean = false) {
    /** Reloj en ms (para el doble toque del borrador). */
    var ahora: () -> Long = { System.currentTimeMillis() }
    // ---------- estado ----------
    var shapes: MutableList<Forma> = mutableListOf(); var nextId = 1; var tool = "pen"; var curTh = 0.0
    var selId: Int? = null
        set(v) { if (v != field) { selLado = null; selPunto = null; selVano = null }; if (v != null) selElem = null; field = v }
    /** Notas, símbolos, ejes y niveles de la hoja (inmutables: se reemplazan). */
    var elems: MutableList<Elemento> = mutableListOf()
    /** Elemento elegido (su id). */
    var selElem: Int? = null; private set
    /**
     * Lo que se pone con el siguiente toque: "nota", "nivel" o "simbolo:<clave>"; o "eje", que se traza con el lápiz.
     * null = nada (el lápiz dibuja muros como siempre).
     */
    var colocando: String? = null; private set
    /** Trazos de otra hoja que se ven en gris debajo (calco de la otra planta). No se editan ni se guardan aquí. */
    var calco: List<Forma> = emptyList()
    /** Clase de la hoja: "planta" (locales, áreas, puertas en muros) o "alzado"/"corte" (sin locales ni áreas). */
    var clase = "planta"
        set(v) { if (field != v) { field = v; cacheLocales = null; if (v != "planta") selCuarto = null } }
    val esPlanta get() = clase == "planta"
    /** Alto (dp) de lo que tapa la orilla de abajo (la barra de herramientas del celular): la escala gráfica va encima. */
    var margenInferior = 0.0
    /** Pide a la interfaz el texto o la foto de una nota (recién puesta o para editarla). */
    var alNota: (Elemento) -> Unit = {}
    /** Vano (puerta o ventana) elegido del trazo seleccionado. */
    var selVano: Int? = null; private set
    /** Dónde se tocó el trazo al elegirlo (mundo): ahí se pone la puerta o ventana nueva. */
    private var toqueW: Pt? = null
    /** Con un trazo seleccionado: el lado elegido ("solo este muro"; null = todo el trazo) y el punto elegido. */
    var selLado: Int? = null; private set
    var selPunto: Int? = null; private set
    /** Lado que se tocó al seleccionar (el que toma "solo este muro"). */
    private var ladoTocado = 0
    private var consejoSel = false
    /** Línea de referencia para lo que se dibuja ("i", "c" o "e"). */
    var curRef = "i"
    var prefs = Prefs()
    var view = Vista(0.0, 0.0, 60.0); var W = 0.0; var H = 0.0
    val undoS = ArrayList<List<Forma>>(); var redoS = ArrayList<List<Forma>>(); var labels = ArrayList<Etiqueta>()
    var tramos = ArrayList<EtiquetaTramo>()
    var ed: Edicion? = null
    var padVisible = false; var popVisible = false
    /** Tamaño del teclado flotante en px CSS / dp (en la web: 280 × 422). */
    var padW = 280.0; var padH = 422.0
    var padPos: Pair<Double, Double>? = null

    // ---------- avisos hacia la interfaz ----------
    var lienzo: Lienzo = Grabador(grabar = false)
    var alPintar: () -> Unit = {}          // blit(): copiar el búfer a pantalla
    var alGuardar: (Plano) -> Unit = {}
    var alPrefs: (Prefs) -> Unit = {}
    var alUi: () -> Unit = {}
    var alAviso: (String) -> Unit = {}
    var alGesto: () -> Unit = {}           // gesture(): mover el búfer ya pintado; render diferido
    var alTinta: (Muestra, Muestra) -> Unit = { _, _ -> } // inkTo(): un segmento nuevo, sin redibujar el plano
    var alCancelarTinta: () -> Unit = {}
    /** 2.9 eje guía: cambió la guía mientras se traza (x de la vertical y y de la horizontal, px de pantalla; null = sin guía). */
    var alGuia: (Double?, Double?) -> Unit = { _, _ -> }
    /** 2.9: al trazar, guías alineadas con los vértices que ya existen; al soltar, el trazo se pega a ellas. */
    var ejeGuia = false
    /**
     * M20 (2.12.1): false = la guía no se calcula ni se pinta mientras se traza (tinta electrónica): el camino del trazo
     * queda igual que en 2.8.1 y solo al soltar se pega a las líneas de los vértices ([alinearConGuias]).
     */
    var guiaEnVivo = true
    /** Al soltar, el trazo se pegó a una guía (para el registro). */
    var alPegarGuia: () -> Unit = {}

    fun snap(): List<Forma> = Snap(deepCopy(shapes), elems.toList())
    /** Vuelve a un paso de deshacer: trazos y elementos. */
    private fun restaurar(x: List<Forma>) {
        shapes = deepCopy(x); elems = elemsDe(x).toMutableList()
        if (selElem != null && elems.none { it.id == selElem }) selElem = null
    }
    fun commit() { undoS.add(snap()); if (undoS.size > 100) undoS.removeAt(0); redoS = ArrayList() }
    fun save() = alGuardar(this)
    fun changed() { computeAtt(); save(); ui(); render() }
    /** Lo más que una punta a mano puede pasarse de un muro que cruza para recortarse a la unión (m). */
    private val SOBRANTE = .15
    /** M13 (2.4): al soltar se repinta solo la zona que cambió; la interfaz repasa el plano completo después. */
    var pinturaParcial = false
    /** El último render() fue parcial (solo [zonaUltima], en px de la vista). */
    var ultimoParcial = false; private set
    var zonaUltima: DoubleArray? = null; private set
    var zonasUltimas: List<DoubleArray> = emptyList(); private set
    /** Lo elegido cuando se pintó por última vez: si cambió, su marca está en cualquier lado y se repinta todo. */
    private var selPintada: List<Any?>? = null
    private fun firmaSeleccion(): List<Any?> = listOf(selId, selPunto, selLado, selVano, selElem, selCuarto, ed?.id, ed?.i, ed?.tipo, colocando, prefs.cotas, prefs.areas)
    private var zonaPendiente: DoubleArray? = null
    /** 2.4: si el lápiz agarra vértices del trazo elegido: "mantener" (quieto [MANTENER_NS]), "nunca" o "siempre". */
    var lapizVertices = "siempre"
    var reloj: () -> Long = { System.nanoTime() }
    private var vertPendiente = -1
    private var vertDesde = 0L
    private val MANTENER_NS = 450_000_000L
    /** M15 (2.4): guarda el trazo a mano de cada lado ya calculado y lo reusa mientras no cambie. */
    var guardarTrazos = true
    fun byId(id: Int?): Forma? = shapes.firstOrNull { it.id == id }
    fun sel() = byId(selId)

    fun norm(s: Forma): Forma { if (s.att.isEmpty()) s.att = mutableListOf(); return s }

    // ---------- uniones: soldar y muros en T ----------
    fun computeAtt() {
        if (!compat) { computeAttNuevo(); return }
        for (s in shapes) {
            s.att = mutableListOf(); if (s.closed) continue
            for (end in 0..1) {
                val E = if (end != 0) s.pts[s.pts.size - 1] else s.pts[0]; var found: Union? = null
                for (h in shapes) {
                    if (h === s) continue
                    val v = h.pts.indexOfFirst { D(it, E) < 1e-4 }; if (v >= 0) { found = Union(end, h.id, v = v); break }
                    for (j in 0 until segN(h)) { val r = nearOnSeg(h, j, E); if (r.d < 1e-4 && r.t > 1e-4 && r.t < 1 - 1e-4) { found = Union(end, h.id, seg = j, t = r.t); break } }
                    if (found != null) break
                }
                if (found != null) s.att.add(found)
            }
        }
    }

    /** Bug #22: si un extremo toca varios trazos, gana un vértice, luego el muro más grueso y luego el id menor. */
    private fun computeAttNuevo() {
        for (s in shapes) {
            s.att = mutableListOf(); if (s.closed) continue
            for (end in 0..1) {
                // 2.15: punta separada a mano: no se une sola (hasta que se arrastre)
                if (s.suelto and (1 shl end) != 0) continue
                val E = if (end != 0) s.pts[s.pts.size - 1] else s.pts[0]
                var best: Union? = null; var bk = Triple(9, 0.0, Int.MAX_VALUE)
                fun mejor(u: Union, tipo: Int, th: Double, id: Int) {
                    val k = Triple(tipo, -th, id)
                    if (compareValuesBy(k, bk, { it.first }, { it.second }, { it.third }) < 0) { bk = k; best = u }
                }
                for (h in shapes) {
                    if (h === s) continue
                    val v = h.pts.indexOfFirst { D(it, E) < 1e-4 }
                    // la punta suelta de otro trazo abierto pierde contra un lado: en una cruz, cada brazo se une al muro de en medio
                    if (v >= 0) { val u = Union(end, h.id, v = v); mejor(u, if (!h.closed && (v == 0 || v == h.pts.size - 1)) 2 else 0, hostTh(u, h), h.id); continue }
                    for (j in 0 until segN(h)) { val r = nearOnSeg(h, j, E); if (r.d < 1e-4 && r.t > 1e-4 && r.t < 1 - 1e-4) { mejor(Union(end, h.id, seg = j, t = r.t), 1, thAt(h, j), h.id); break } }
                }
                best?.let { s.att.add(it) }
            }
        }
        // Un extremo que llega a la punta de otro muro ya unido (p. ej. el otro brazo de una cruz) se une a lo mismo
        // que esa punta: así cada brazo hace su propia T con el muro de en medio.
        for (s in shapes) for (k in s.att.indices) {
            val u = s.att[k]; val v = u.v ?: continue; val h = byId(u.host) ?: continue
            if (h.closed || h.id == s.id) continue
            val endH = if (v == 0) 0 else if (v == h.pts.size - 1) 1 else continue
            val r = h.att.firstOrNull { it.end == endH && it.host != s.id } ?: continue
            s.att[k] = r.copy(end = u.end)
        }
        // Un muro recto que sigue en línea a otro (desde una esquina o una punta) toma su lado interior: si no, con
        // referencia interior quedaba centrado y desfasado del muro que continúa.
        for (s in shapes) {
            if (s.closed || s.cara != 0 || !hasWall(s) || s.refs.all { it == "c" } || ladoInterior(s) != 0) continue
            for (u in s.att) {
                val h = byId(u.host) ?: continue; val sh = ladoInterior(h); if (sh == 0) continue
                val js = if (u.end == 0) 0 else segN(s) - 1
                val (sa, sb) = segAB(s, js); val ls = D(sa, sb).let { if (it == 0.0) 1e-9 else it }
                val ds = Pt((sb.x - sa.x) / ls, (sb.y - sa.y) / ls)
                val m = segN(h)
                val cands = if (u.seg != null) listOf(u.seg) else listOfNotNull(u.v, if (h.closed) ((u.v ?: 0) - 1 + m) % m else (u.v ?: 0) - 1)
                val j = cands.filter { it in 0 until m && Js.o0(h.bulge.getOrNull(it)) == 0.0 }.firstOrNull { jj ->
                    val (ha, hb) = segAB(h, jj); val lh = D(ha, hb).let { if (it == 0.0) 1e-9 else it }
                    abs((ds.x * (hb.y - ha.y) - ds.y * (hb.x - ha.x)) / lh) < .02 } ?: continue
                val (ha, hb) = segAB(h, j)
                s.cara = sh * (if (ds.x * (hb.x - ha.x) + ds.y * (hb.y - ha.y) >= 0) 1 else -1); break
            }
        }
    }
    private fun hostTh(a: Union, h: Forma): Double { if (a.seg != null) return thAt(h, a.seg); val m = segN(h); val v = a.v ?: return 0.0; return Js.max(thAt(h, v), thAt(h, (v - 1 + m) % m)) }

    fun follow(ids: Set<Int>, depth: Int = 0) {
        if (!compat) { followNuevo(ids, depth); return }
        if (depth > 6) return; val moved = LinkedHashSet<Int>()
        for (s in shapes) {
            if (s.id in ids) continue
            for (a in s.att) {
                if (a.host !in ids) continue; val h = byId(a.host) ?: continue
                val E = if (a.end != 0) s.pts[s.pts.size - 1] else s.pts[0]
                val T = if (a.v != null) h.pts.getOrNull(a.v) else if (a.seg != null && a.seg < segN(h)) nearOnSeg(h, a.seg, E).p else null
                if (T == null) continue
                val dx = T.x - E.x; val dy = T.y - E.y
                if (Js.hypot(dx, dy) > 1e-9) { s.pts = s.pts.map { tr(it, dx, dy) }.toMutableList(); moved.add(s.id) }
                break
            }
        }
        if (moved.isNotEmpty()) follow(LinkedHashSet(ids).apply { addAll(moved) }, depth + 1)
    }

    /** Bug #5: si el otro extremo también está pegado, solo se mueve el extremo que sigue a su anfitrión. */
    private fun followNuevo(ids: Set<Int>, depth: Int) {
        if (depth > 6) return; val moved = LinkedHashSet<Int>()
        for (s in shapes) {
            if (s.id in ids || s.closed) continue
            fun destino(end: Int): Pt? {
                val a = s.att.firstOrNull { it.end == end && it.host in ids } ?: return null; val h = byId(a.host) ?: return null
                val E = if (end != 0) s.pts[s.pts.size - 1] else s.pts[0]
                return if (a.v != null) h.pts.getOrNull(a.v) else if (a.seg != null && a.seg < segN(h)) nearOnSeg(h, a.seg, E).p else null
            }
            val T0 = destino(0); val T1 = destino(1)
            val pegado0 = s.att.any { it.end == 0 }; val pegado1 = s.att.any { it.end == 1 }
            val E0 = s.pts[0]; val E1 = s.pts[s.pts.size - 1]
            var cambio = false
            if (T0 != null && T1 != null) {
                if (D(T0, E0) > 1e-9) { s.pts[0] = T0; cambio = true }
                if (D(T1, E1) > 1e-9) { s.pts[s.pts.size - 1] = T1; cambio = true }
            } else if (T0 != null && D(T0, E0) > 1e-9) {
                if (pegado1) s.pts[0] = T0 else s.pts = s.pts.map { tr(it, T0.x - E0.x, T0.y - E0.y) }.toMutableList(); cambio = true
            } else if (T1 != null && D(T1, E1) > 1e-9) {
                if (pegado0) s.pts[s.pts.size - 1] = T1 else s.pts = s.pts.map { tr(it, T1.x - E1.x, T1.y - E1.y) }.toMutableList(); cambio = true
            }
            if (cambio) moved.add(s.id)
        }
        if (moved.isNotEmpty()) followNuevo(LinkedHashSet(ids).apply { addAll(moved) }, depth + 1)
    }

    fun weld(sh: Forma): Forma {
        var cur = sh; val tol = 1e-6
        var pass = 0
        while (pass < 2 && !cur.closed) {
            var hit = false
            for (o in shapes) {
                if (o === cur || o.closed) continue
                // 2.15: un trazo a mano alzada no se funde con uno corregido (cada uno se pinta y se mide distinto)
                if (!compat && o.libre != cur.libre) continue
                val cs = cur.pts[0]; val ce = cur.pts[cur.pts.size - 1]; val os = o.pts[0]; val oe = o.pts[o.pts.size - 1]
                var A: Forma? = null; var B: Forma? = null
                if (D(ce, os) < tol) { A = cur; B = o } else if (D(ce, oe) < tol) { A = cur; B = reversed(o) }
                else if (D(cs, oe) < tol) { A = o; B = cur } else if (D(cs, os) < tol) { A = reversed(o); B = cur }
                if (A == null || B == null) continue
                // no se suelda en un punto donde ya llega a otro muro: ahí va una T o una cruz, no una esquina
                if (!compat && puntaUnida(o, if (D(cs, os) < tol || D(ce, os) < tol) 0 else 1)) continue
                val junta = A.pts.size - 1
                cur = Forma(o.id, false, (A.pts + B.pts.drop(1)).toMutableList(), (A.bulge + B.bulge).toMutableList(),
                    (A.ths + B.ths).toMutableList(), (A.fixed + B.fixed).toMutableList(), o.seed, mutableListOf(),
                    (A.refs + B.refs).toMutableList(), if (A.cara != 0) A.cara else B.cara)
                cur.libre = A.libre && B.libre
                if (!compat && !cur.libre) unirColineal(cur, junta)
                val oo = o; shapes = shapes.filter { it !== oo }.toMutableList(); hit = true; break
            }
            if (!hit) break
            pass++
        }
        if (!cur.closed && cur.pts.size > 3 && D(cur.pts[0], cur.pts[cur.pts.size - 1]) < tol) {
            cur.pts.removeAt(cur.pts.size - 1); cur.closed = true
            if (!compat) { cur.cara = 0; unirColineal(cur, 0) }
        }
        return cur
    }

    /** ¿La punta end del trazo abierto o está unida a un tercer muro (sobre un lado o en un vértice)? */
    private fun puntaUnida(o: Forma, end: Int): Boolean {
        val E = if (end != 0) o.pts[o.pts.size - 1] else o.pts[0]
        for (h in shapes) {
            if (h === o) continue
            if (h.pts.withIndex().any { (i, p) -> D(p, E) < 1e-4 && (h.closed || (i != 0 && i != h.pts.size - 1)) }) return true
            for (j in 0 until segN(h)) { val r = nearOnSeg(h, j, E); if (r.d < 1e-4 && r.t > 1e-4 && r.t < 1 - 1e-4) return true }
        }
        return false
    }

    /** Bug #8: al soldar, quita el vértice de la junta si los dos lados son rectos, colineales y del mismo muro. */
    private fun unirColineal(s: Forma, k: Int) {
        val n = s.pts.size; val m = segN(s)
        if (n < (if (s.closed) 4 else 3)) return
        if (!s.closed && (k <= 0 || k >= n - 1)) return
        val ip = (k - 1 + m) % m; val ik = k % m
        if (Js.o0(s.bulge.getOrNull(ip)) != 0.0 || Js.o0(s.bulge.getOrNull(ik)) != 0.0) return
        if (thAt(s, ip) != thAt(s, ik) || s.ref(ip) != s.ref(ik)) return
        val a = s.pts[(k - 1 + n) % n]; val b = s.pts[k]; val c = s.pts[(k + 1) % n]
        val g1 = Js.atan2(b.y - a.y, b.x - a.x); val g2 = Js.atan2(c.y - b.y, c.x - b.x); var dg = abs(g2 - g1); if (dg > Math.PI) dg = 2 * Math.PI - dg
        if (dg > .01) return
        val fx = s.fixed.getOrElse(ip) { false } && s.fixed.getOrElse(ik) { false }
        s.pts.removeAt(k)
        // el lado ip se alarga hasta c; se quita el lado ik
        s.fixed[ip] = fx
        s.bulge.removeAt(ik); s.ths.removeAt(ik); s.fixed.removeAt(ik); if (ik < s.refs.size) s.refs.removeAt(ik); s.extrasQuitar(ik)
        if (ik < ip) { /* k = 0 en un cerrado: el lado ip pasa a ser el último */ }
    }

    /** A vértices; si no, sobre un lado (unión en T). */
    fun snapEnds(sh: Forma) {
        if (sh.closed || !prefs.iman) return; val tol = 22 / view.z
        for (e in 0..1) {
            val idx = if (e != 0) sh.pts.size - 1 else 0; val E = sh.pts[idx]; var best: Pt? = null; var bd = tol
            for (o in shapes) for (v in o.pts) { val d = D(v, E); if (d < bd) { bd = d; best = v } }
            if (best == null) { bd = tol * .8; for (o in shapes) for (j in 0 until segN(o)) { val r = nearOnSeg(o, j, E); if (r.d < bd) { bd = r.d; best = r.p } } }
            val b = best ?: continue
            if (e == 0) { val dx = b.x - E.x; val dy = b.y - E.y; sh.pts = sh.pts.map { tr(it, dx, dy) }.toMutableList() } else sh.pts[idx] = b
        }
        if (!sh.closed && sh.pts.size > 3 && D(sh.pts[0], sh.pts[sh.pts.size - 1]) < 1e-6) { sh.pts.removeAt(sh.pts.size - 1); sh.closed = true }
    }

    // ---------- vista ----------
    fun toS(p: Pt) = Pt(p.x * view.z + view.x, p.y * view.z + view.y)
    fun toW(p: Pt) = Pt((p.x - view.x) / view.z, (p.y - view.y) / view.z)
    fun resize(w: Double, h: Double) { W = w; H = h; render() }
    fun fit() {
        if (shapes.isEmpty() && elems.isEmpty()) { view = Vista(W / 2, H / 2, 60.0); render(); return }
        var x0 = 1e9; var y0 = 1e9; var x1 = -1e9; var y1 = -1e9
        for (s in shapes) for (p in dense(s, .1)) { x0 = Js.min(x0, p.x); y0 = Js.min(y0, p.y); x1 = Js.max(x1, p.x); y1 = Js.max(y1, p.y) }
        // ejes (con su globo), símbolos, notas y niveles también entran en el encuadre
        for (e in elems) for (p in (if (e.tipo == "eje") { val L = D(e.p, e.p2).let { if (it < 1e-9) 1.0 else it }
                listOf(e.p2, Pt(e.x - (e.x2 - e.x) / L * .7, e.y - (e.y2 - e.y) / L * .7)) }
                else if (e.tipo == "terreno") listOf(e.p, e.p2)
                else if (e.tipo == "corte") ejeU(e).let { u -> listOf(Pt(e.x - u.x * .9, e.y - u.y * .9), Pt(e.x2 + u.x * .9, e.y2 + u.y * .9)) }
                else if (e.tipo == "mueble") Muebles.radio(e).let { r -> listOf(Pt(e.x - r, e.y - r), Pt(e.x + r, e.y + r)) }
                else listOf(e.p))) {
            x0 = Js.min(x0, p.x); y0 = Js.min(y0, p.y); x1 = Js.max(x1, p.x); y1 = Js.max(y1, p.y) }
        val t = if (W <= 820) 130.0 else 84.0; val b = 76.0
        val z = Js.min(Js.min((W - 170) / Js.max(x1 - x0, .5), (H - t - b - 110) / Js.max(y1 - y0, .5)), 400.0)
        view = Vista(W / 2 - (x0 + x1) / 2 * z, (t + H - b) / 2 - (y0 + y1) / 2 * z, z); render()
    }
    fun zoomAt(px: Double, py: Double, f: Double) {
        val z = Js.min(Js.max(view.z * f, 3.0), 2000.0)
        view.x = px - (px - view.x) * z / view.z; view.y = py - (py - view.y) * z / view.z; view.z = z
    }

    // ---------- dibujo ----------
    private fun semillaLado(a: Pt): Double {
        val h = (Math.round(a.x * 1000) * 73856093L) xor (Math.round(a.y * 1000) * 19349663L)
        return ((h % 1000 + 1000) % 1000) / 1000.0 * 37.0
    }
    fun noise(s: Double, seed: Double) = sin(s * 1.7 + seed) * .55 + sin(s * 4.3 + seed * 2.1) * .3 + sin(s * 9.1 + seed * .7) * .15

    private fun fillOutline(c: Lienzo, o: List<DoubleArray>) {
        if (o.size < 3) return
        c.beginPath(); c.moveTo(o[0][0], o[0][1])
        for (i in 1 until o.size) c.quadraticCurveTo(o[i - 1][0], o[i - 1][1], (o[i - 1][0] + o[i][0]) / 2, (o[i - 1][1] + o[i][1]) / 2)
        c.closePath(); c.fill()
    }

    /**
     * Trazos a mano ya calculados (M15, 2.4): el contorno de PerfectFreehand de cada lado, relativo a su primer punto.
     * No depende de dónde esté el lado en la pantalla, solo de su forma, del zoom, del grosor y de la semilla; así
     * mover el plano o soltar otro muro no lo recalcula (el ruido y PerfectFreehand eran ~40 % del pintado).
     */
    private class TrazoGuardado(val rel: DoubleArray, val contorno: List<DoubleArray>)
    private val trazos = HashMap<Long, TrazoGuardado>()
    private var trazosZ = 0.0

    fun inkPath(c: Lienzo, P0: List<Pt>, size: Double, seed: Double, over: Boolean) {
        if (P0.size < 2) return
        if (rapido) { c.strokeStyle("#111"); c.lineWidth(size * .8); c.lineCap("round"); c.beginPath(); ringPath(c, P0); c.stroke(); return }
        if (compat || !guardarTrazos) { fillOutline(c, contornoTinta(P0, size, seed, over)); return }
        if (trazosZ != view.z || trazos.size > 4000) { trazos.clear(); trazosZ = view.z }
        val o = P0[0]; val rel = DoubleArray(P0.size * 2 + 3)
        for (i in P0.indices) { rel[2 * i] = P0[i].x - o.x; rel[2 * i + 1] = P0[i].y - o.y }
        rel[rel.size - 3] = size; rel[rel.size - 2] = seed; rel[rel.size - 1] = if (over) 1.0 else 0.0
        val k = rel.contentHashCode().toLong() * 31 + P0.size
        val g = trazos[k]?.takeIf { it.rel.contentEquals(rel) } ?: run {
            val q = contornoTinta(P0.map { Pt(it.x - o.x, it.y - o.y) }, size, seed, over)
            TrazoGuardado(rel, q).also { trazos[k] = it }
        }
        val C = g.contorno
        if (C.size < 3) return
        c.beginPath(); c.moveTo(C[0][0] + o.x, C[0][1] + o.y)
        for (i in 1 until C.size) c.quadraticCurveTo(C[i - 1][0] + o.x, C[i - 1][1] + o.y, (C[i - 1][0] + C[i][0]) / 2 + o.x, (C[i - 1][1] + C[i][1]) / 2 + o.y)
        c.closePath(); c.fill()
    }

    private fun contornoTinta(P0: List<Pt>, size: Double, seed: Double, over: Boolean): List<DoubleArray> {
        var P = P0
        if (over && P.size == 2) {
            val L = D(P[0], P[1]); val o = Js.min(5.0, L * .08); val d = if (L == 0.0 || L.isNaN()) 1.0 else L
            val ux = (P[1].x - P[0].x) / d; val uy = (P[1].y - P[0].y) / d
            P = listOf(Pt(P[0].x - ux * o, P[0].y - uy * o), Pt(P[1].x + ux * o, P[1].y + uy * o))
        }
        val pts = ArrayList<DoubleArray>(); var acc = 0.0
        for (i in 0 until P.size - 1) {
            val a = P[i]; val b = P[i + 1]; val L = D(a, b); val k = Js.max(1.0, Js.ceil(L / 9)).let { if (it.isNaN()) 1.0 else it }.toInt()
            val Ld = if (L == 0.0 || L.isNaN()) 1.0 else L
            val nx = -(b.y - a.y) / Ld; val ny = (b.x - a.x) / Ld
            for (j in (if (i != 0) 1 else 0)..k) { val t = j.toDouble() / k; val s = (acc + L * t) / view.z * 3; val w = noise(s, seed) * .9
                pts.add(doubleArrayOf(a.x + (b.x - a.x) * t + nx * w, a.y + (b.y - a.y) * t + ny * w, .5)) }
            acc += L
        }
        val tot = pts.size
        pts.forEachIndexed { i, q -> q[2] = .42 + .28 * sin(Math.PI * i / (if (tot - 1 == 0) 1 else tot - 1)) + noise(i * .3, seed) * .05 }
        return PerfectFreehand.getStroke(pts, PerfectFreehand.Opciones(size = size, thinning = .55, smoothing = .55, streamline = .15,
            simulatePressure = false, last = true, startTaper = 0.0, startCap = true, endTaper = Js.min(14.0, acc * .15)))
    }

    fun inkPoly(c: Lienzo, p: Poli, size: Double, seed: Double, saltar: Forma? = null) {
        val m = segN(p)
        for (i in 0 until m) { if (saltar != null && saltar.uso(i) == "barra") continue; val (a, b, bu) = segAB(p, i)
            // 2.4: la semilla sale del punto donde empieza el lado, no de su número: al partir un muro en una unión, los
            // demás lados conservan su trazo (antes todos se volvían a dibujar distinto y el muro entero parpadeaba)
            val sd = if (compat) seed + i * 3.7 else seed + semillaLado(a)
            inkPath(c, segPts(a, b, bu, 4 / view.z).map { toS(it) }, size, sd, bu == 0.0) }
    }

    fun hostTh(a: Union): Double {
        val h = byId(a.host) ?: return 0.0
        if (a.seg != null) return thAt(h, a.seg)
        val m = segN(h); val v = a.v ?: return 0.0
        return Js.max(thAt(h, v), thAt(h, ((v - 1 + m) % m)))
    }
    fun tAtt(s: Forma, end: Int): Union? = s.att.firstOrNull { it.end == end && hostTh(it) > 0 }

    private fun ringPath(c: Lienzo, ring: List<Pt>) { ring.forEachIndexed { i, q -> if (i != 0) c.lineTo(q.x, q.y) else c.moveTo(q.x, q.y) } }

    /** Caras del muro (en compat: offsetPoly de la web). */
    fun caraDe(s: Forma, side: Int): Poli = if (compat) offsetPoly(s, side) else cara(s, side, true)

    fun fillShape(c: Lienzo, s: Forma) {
        if (!hasWall(s)) return
        val L = caraDe(s, 1); val R = caraDe(s, -1)
        val mano = usaMano(s)
        val dl = (if (mano) conMano(s, L) else dense(L, 3 / view.z)).map { toS(it) }; val dr = (if (mano) conMano(s, R) else dense(R, 3 / view.z)).map { toS(it) }
        c.fillStyle(Lienzo.PATRON); c.beginPath()
        if (s.closed) { for (ring in listOf(dl, dr)) { ringPath(c, ring); c.closePath() }; c.fill(evenOdd = true) }
        else { ringPath(c, dl + dr.reversed()); c.closePath(); c.fill() }
    }

    fun inkShape(c: Lienzo, s: Forma) {
        c.fillStyle("#111"); c.strokeStyle("#111")
        if (s.libre && !compat) { inkLibre(c, s); return }
        if (usaMano(s)) { inkLibre(c, s, mano = true); return }
        if (!hasWall(s)) { inkPoly(c, s, 3.0, s.seed); return }
        if (!compat && soloBarras(s)) return   // 2.18.1: la barra la pinta pintarUsos
        val barras = !compat && s.usos.any { it == "barra" }
        val L = caraDe(s, 1); val R = caraDe(s, -1); inkPoly(c, L, 2.6, s.seed, if (barras) s else null); inkPoly(c, R, 2.6, s.seed + 11, if (barras) s else null)
        if (!s.closed) {
            val n = s.pts.size - 1
            if (thAt(s, 0) != 0.0 && tAtt(s, 0) == null && s.uso(0) != "barra") inkPath(c, listOf(toS(L.pts[0]), toS(R.pts[0])), 2.4, s.seed + 5, true)
            if (thAt(s, n - 1) != 0.0 && tAtt(s, 1) == null && s.uso(n - 1) != "barra") inkPath(c, listOf(toS(L.pts[n]), toS(R.pts[n])), 2.4, s.seed + 7, true)
        }
        // 2.18.1: el muro que llega a una barra del mismo trazo termina a escuadra: su remate
        if (barras) for (v in 0 until s.pts.size) {
            val m = segN(s); val antes = if (v > 0) v - 1 else if (s.closed) m - 1 else -1; val desp = if (v < m) v else -1
            if (antes < 0 || desp < 0) continue
            val ba = s.uso(antes) == "barra"; val bd = s.uso(desp) == "barra"
            if (ba == bd) continue
            if (thAt(s, if (ba) desp else antes) <= 0) continue
            inkPath(c, listOf(toS(L.pts[v]), toS(R.pts[v])), 2.4, s.seed + 13 + v, true)
        }
    }

    /**
     * 2.15: trazo a mano alzada: una sola línea continua (antes cada pedacito se pintaba aparte, con su remate, y se veía
     * segmentado). Con grosor, sus dos caras, también continuas, y las puntas cerradas.
     */
    private fun inkLibre(c: Lienzo, s: Forma, mano: Boolean = false) {
        fun linea(p: Poli, size: Double, seed: Double) {
            val P = (if (mano) conMano(s, p) else dense(p, 4 / view.z)).map { toS(it) }.toMutableList(); if (p.closed && P.isNotEmpty()) P.add(P[0])
            inkPath(c, P, size, seed, false)
        }
        if (!hasWall(s)) { linea(s, 3.0, s.seed); return }
        val L = caraDe(s, 1); val R = caraDe(s, -1); linea(L, 2.6, s.seed); linea(R, 2.6, s.seed + 11)
        if (!s.closed) { val n = s.pts.size - 1
            if (tAtt(s, 0) == null) inkPath(c, listOf(toS(L.pts[0]), toS(R.pts[0])), 2.4, s.seed + 5, true)
            if (tAtt(s, 1) == null) inkPath(c, listOf(toS(L.pts[n]), toS(R.pts[n])), 2.4, s.seed + 7, true) }
    }

    // ---------- 2.17 «trazo doble»: se ve tu línea, se mide la geometría ----------
    /** El trazo se pinta con la línea que se dibujó a mano (guardada al «Corregir»). */
    fun usaMano(s: Forma) = !compat && prefs.trazoDoble && !s.libre && s.mano.size >= 3 && s.manoIdx.size == s.pts.size

    /**
     * Cuánto se aparta tu línea del lado [j] exacto: por cada punto de la línea, su avance t (0–1) sobre el lado y su
     * distancia d (m) sobre la normal, ya escalada al largo actual del lado (si cambias la medida, tu línea se estira con
     * él). null si el lado es curvo, tiene vanos o la línea no cuadra (se pinta exacto, como siempre).
     */
    private fun manoLado(s: Forma, j: Int): Pair<DoubleArray, DoubleArray>? {
        if (Js.o0(s.bulge.getOrNull(j)) != 0.0 || s.vanos.any { it.lado == j }) return null
        val n = s.pts.size; val i0 = s.manoIdx[j]
        val i1 = if (j + 1 < n) s.manoIdx[j + 1] else if (s.closed) s.manoIdx[0] else return null
        val M = s.mano
        val H = if (i1 > i0) M.subList(i0, i1 + 1) else if (s.closed && j == n - 1) M.subList(i0, M.size) + M.subList(0, i1 + 1) else return null
        if (H.size < 3) return null
        val h0 = H.first(); val h1 = H.last(); val lh = D(h0, h1); if (lh < 1e-6) return null
        val A = s.pts[j]; val B = s.pts[(j + 1) % n]; val L = D(A, B); if (L < 1e-6) return null
        val ux = (h1.x - h0.x) / lh; val uy = (h1.y - h0.y) / lh; val esc = L / lh
        val T = DoubleArray(H.size); val Dd = DoubleArray(H.size)
        for ((k, q) in H.withIndex()) { val dx = q.x - h0.x; val dy = q.y - h0.y
            T[k] = ((dx * ux + dy * uy) / lh).coerceIn(0.0, 1.0); Dd[k] = (-dx * uy + dy * ux) * esc }
        // una línea que se aparta mucho no es «tu trazo de ese lado»: mejor exacto
        if (Dd.maxOf { abs(it) } > Js.min(.3, .2 * L)) return null
        val ord = T.indices.sortedBy { T[it] }
        return DoubleArray(ord.size) { T[ord[it]] } to DoubleArray(ord.size) { Dd[ord[it]] }
    }
    private fun interpolar(P: Pair<DoubleArray, DoubleArray>, t: Double): Double {
        val (T, Dd) = P; if (t <= T[0]) return Dd[0]; if (t >= T[T.size - 1]) return Dd[Dd.size - 1]
        var lo = 0; var hi = T.size - 1
        while (hi - lo > 1) { val m = (lo + hi) / 2; if (T[m] <= t) lo = m else hi = m }
        val dt = T[hi] - T[lo]; return if (dt < 1e-12) Dd[lo] else Dd[lo] + (Dd[hi] - Dd[lo]) * (t - T[lo]) / dt
    }
    /** Los puntos de [F] (el eje o una cara del trazo [s]) movidos como tu línea, cada 3 px. */
    private fun conMano(s: Forma, F: Poli): MutableList<Pt> {
        val paso = 3 / view.z
        if (segN(F) != segN(s)) return dense(F, paso)
        val out = ArrayList<Pt>(); val n = s.pts.size
        for (j in 0 until segN(F)) {
            val (a, b, bu) = segAB(F, j); val ml = manoLado(s, j)
            val P = if (bu != 0.0) segPts(a, b, bu, paso) else { val k = Js.max(1.0, Math.ceil(D(a, b) / paso)).toInt(); (0..k).map { Pt(a.x + (b.x - a.x) * it / k, a.y + (b.y - a.y) * it / k) } }
            val A = s.pts[j]; val B = s.pts[(j + 1) % n]; val L = D(A, B)
            for (k in (if (j == 0) 0 else 1) until P.size) { val p = P[k]
                if (ml == null || L < 1e-9) { out.add(p); continue }
                val ux = (B.x - A.x) / L; val uy = (B.y - A.y) / L
                val t = (((p.x - A.x) * ux + (p.y - A.y) * uy) / L).coerceIn(0.0, 1.0); val d = interpolar(ml, t)
                out.add(Pt(p.x - uy * d, p.y + ux * d)) }
        }
        return out
    }
    /** Asigna a [f] la línea a mano [M0] (la que se corrigió): cada vértice toma el punto más cercano, en orden. */
    private fun asignarMano(f: Forma, M0: List<Pt>) {
        if (f.pts.size < 2 || M0.size < 3) return
        val tol = Js.max(.3, 30 / view.z)
        fun intentar(M: List<Pt>): List<Int>? {
            val idx = ArrayList<Int>(); var desde = 0
            for (v in f.pts) {
                var mejor = -1; var md = Double.MAX_VALUE
                for (i in desde until M.size) { val d = D(M[i], v)
                    if (d < md) { md = d; mejor = i }
                    // el primer mínimo dentro de la tolerancia: no saltar a otra pasada de la línea
                    else if (md < tol && d > md + tol) break }
                if (mejor < 0 || md > tol) return null
                idx.add(mejor); desde = mejor + 1
            }
            return idx
        }
        val M = M0.toMutableList()
        val idx = intentar(M) ?: run { M.reverse(); intentar(M) } ?: return
        f.mano = M; f.manoIdx = idx.toMutableList()
    }

    /** Limpia la unión en T: abre la cara del muro anfitrión. */
    fun patchT(c: Lienzo, s: Forma) {
        for (end in 0..1) {
            val a = tAtt(s, end) ?: continue; val hth = hostTh(a); val sth = if (end != 0) thAt(s, segN(s) - 1) else thAt(s, 0); if (sth == 0.0) continue
            // 2.18.1: una barra se apoya contra la cara del muro: no lo abre
            if (!compat && s.uso(if (end != 0) segN(s) - 1 else 0) == "barra") continue
            val E = if (end != 0) s.pts[s.pts.size - 1] else s.pts[0]; val u = endDir(s, end); val nx = -u.y; val ny = u.x
            val Q = if (compat) {
                val hw = sth / 2 - .6 / view.z; val dd = hth / 2 + 1.6 / view.z
                listOf(Pt(E.x + nx * hw, E.y + ny * hw), Pt(E.x + nx * hw + u.x * dd, E.y + ny * hw + u.y * dd),
                    Pt(E.x - nx * hw + u.x * dd, E.y - ny * hw + u.y * dd), Pt(E.x - nx * hw, E.y - ny * hw))
            } else {
                // banda del muro que llega (en su normal) y cara del anfitrión del lado por donde llega
                val (l0, l1) = bandaExtremo(s, end); val q0 = l0 + .6 / view.z; val q1 = l1 - .6 / view.z
                val (p0, p1) = tramoAnfitrion(a, E, u); val d0 = p0; val d1 = p1 + 1.6 / view.z
                // y las caras del muro que llega, en lo que queda dentro del anfitrión (en una cruz se veían seguidas)
                val r0 = l0 - 1.6 / view.z; val r1 = l1 + 1.6 / view.z; val lejana = 2 * p0 - p1
                // empieza pasando la cara lejana del anfitrión: esa cara no se toca (si no, la T se veía abierta como cruz)
                val e0 = lejana + 1.6 / view.z; val e1 = p1 - .6 / view.z
                if (e1 > e0) { val Q2 = listOf(Pt(E.x + nx * r1 + u.x * e0, E.y + ny * r1 + u.y * e0), Pt(E.x + nx * r1 + u.x * e1, E.y + ny * r1 + u.y * e1),
                    Pt(E.x + nx * r0 + u.x * e1, E.y + ny * r0 + u.y * e1), Pt(E.x + nx * r0 + u.x * e0, E.y + ny * r0 + u.y * e0)).map { toS(it) }
                    c.fillStyle(Lienzo.PATRON); c.beginPath(); ringPath(c, Q2); c.closePath(); c.fill() }
                listOf(Pt(E.x + nx * q1 + u.x * d0, E.y + ny * q1 + u.y * d0), Pt(E.x + nx * q1 + u.x * d1, E.y + ny * q1 + u.y * d1),
                    Pt(E.x + nx * q0 + u.x * d1, E.y + ny * q0 + u.y * d1), Pt(E.x + nx * q0 + u.x * d0, E.y + ny * q0 + u.y * d0))
            }.map { toS(it) }
            c.fillStyle(Lienzo.PATRON); c.beginPath(); ringPath(c, Q); c.closePath(); c.fill()
        }
    }

    /** Banda de un lado recto de un muro: cara izquierda (l0→l1) y derecha (r0→r1). */
    private class Banda(val s: Forma, val j: Int, val l0: Pt, val l1: Pt, val r0: Pt, val r1: Pt) {
        val x0 = minOf(l0.x, l1.x, r0.x, r1.x); val x1 = maxOf(l0.x, l1.x, r0.x, r1.x)
        val y0 = minOf(l0.y, l1.y, r0.y, r1.y); val y1 = maxOf(l0.y, l1.y, r0.y, r1.y)
        /** El cuadrilátero con las caras corridas e hacia afuera (e < 0: hacia adentro). */
        fun quad(e: Double): List<Pt> {
            fun mover(p: Pt, q: Pt): Pt { val d = D(p, q); if (d < 1e-12) return p; return Pt(p.x + (p.x - q.x) / d * e, p.y + (p.y - q.y) / d * e) }
            return listOf(mover(l0, r0), mover(l1, r1), mover(r1, l1), mover(r0, l0))
        }
    }

    /**
     * Cruces de muros que no se unen por un extremo (una cruz, o un muro que atraviesa otro): se tapan con el
     * rayado las caras que quedan dentro del otro muro, como en ArchiCAD. Las T las limpia patchT.
     */
    private fun limpiarCruces(c: Lienzo) {
        val bs = ArrayList<Banda>()
        for (s in shapes) {
            if (!hasWall(s)) continue
            val L = caraDe(s, 1); val R = caraDe(s, -1); val n = L.pts.size
            if (R.pts.size != n || n != s.pts.size) continue
            for (j in 0 until segN(s)) {
                if (thAt(s, j) <= 0 || Js.o0(s.bulge.getOrNull(j)) != 0.0 || s.uso(j) == "barra") continue
                bs.add(Banda(s, j, L.pts[j], L.pts[(j + 1) % n], R.pts[j], R.pts[(j + 1) % n]))
            }
        }
        if (bs.size < 2) return
        val ei = .6 / view.z; val eo = 1.6 / view.z
        fun unidos(a: Forma, b: Forma) = a.att.any { it.host == b.id } || b.att.any { it.host == a.id }
        for (i in bs.indices) for (k in i + 1 until bs.size) {
            val A = bs[i]; val B = bs[k]
            if (A.x1 < B.x0 - eo || B.x1 < A.x0 - eo || A.y1 < B.y0 - eo || B.y1 < A.y0 - eo) continue
            if (A.s === B.s) { val m = segN(A.s); val d = if (A.j > B.j) A.j - B.j else B.j - A.j; if (d <= 1 || (A.s.closed && d == m - 1)) continue }
            else if (unidos(A.s, B.s)) continue
            for (Q in listOf(recortarConvexo(B.quad(-ei), A.quad(eo)), recortarConvexo(A.quad(-ei), B.quad(eo)))) {
                if (Q.size < 3 || abs(areaOf(Q)) * view.z * view.z < 4) continue
                c.fillStyle(Lienzo.PATRON); c.beginPath(); ringPath(c, Q.map { toS(it) }); c.closePath(); c.fill()
            }
        }
    }

    /** Banda lateral [l0, l1] del muro que llega por el extremo end, medida sobre (−u.y, u.x) con u = endDir. */
    fun bandaExtremo(s: Forma, end: Int): Pair<Double, Double> {
        val j = if (end != 0) segN(s) - 1 else 0; val t = thAt(s, j); val c = ejes(s)[j]
        // en el extremo 0, (−u.y, u.x) es la normal izquierda del lado; en el 1 es la contraria
        return if (end == 0) (c - t / 2) to (c + t / 2) else (-c - t / 2) to (-c + t / 2)
    }

    /**
     * Unión en un vértice: el lado del anfitrión contra el que choca el muro que llega es el más atravesado respecto
     * a su dirección u (antes era el más grueso, y si era colineal la unión no limpiaba nada). Empate: el más grueso.
     */
    fun ladoEnVertice(h: Forma, v: Int, u: Pt): Int {
        val m = segN(h); val cands = listOf(v, (v - 1 + m) % m).filter { it in 0 until m && (h.closed || it == v || it == v - 1) }.distinct()
        if (cands.isEmpty()) return 0
        fun cruce(j: Int): Double { val (a, b) = segAB(h, j); val L = D(a, b).let { if (it == 0.0) 1e-9 else it }; return abs(((b.x - a.x) * u.y - (b.y - a.y) * u.x) / L) }
        return cands.maxWithOrNull(compareBy<Int>({ Math.round(cruce(it) * 20) }, { thAt(h, it) }))!!
    }

    /** Desde E y hacia u (hacia el cuerpo del muro que llega): dónde termina el muro anfitrión [0 .. cara cercana]. */
    fun tramoAnfitrion(a: Union, E: Pt, u: Pt): Pair<Double, Double> {
        val h = byId(a.host) ?: return 0.0 to 0.0
        val j = a.seg ?: ladoEnVertice(h, a.v ?: 0, u)
        if (j >= segN(h)) return 0.0 to 0.0
        val (ha, hb, hbu) = segAB(h, j)
        // normal izquierda del anfitrión en el punto de unión
        val tt = nearOnSeg(h, j, E).t
        val dir = if (hbu == 0.0) { val c = D(ha, hb).let { if (it == 0.0) 1e-9 else it }; Pt((hb.x - ha.x) / c, (hb.y - ha.y) / c) }
            else { val k = arcInfo(ha, hb, hbu); val g = k.a0 + k.sw * tt; val sg = Js.sign(k.sw); Pt(-Js.sin(g) * sg, Js.cos(g) * sg) }
        val n = Pt(-dir.y, dir.x); val k = u.x * n.x + u.y * n.y
        if (abs(k) < 1e-6) return 0.0 to 0.0
        val (mas, menos) = alcance(h, j)
        val f1 = mas / k; val f2 = -menos / k
        // de la mitad del cuerpo del anfitrión a su cara cercana: así la cara lejana sigue visible
        return (Js.min(f1, f2) + Js.max(f1, f2)) / 2 to Js.max(f1, f2)
    }

    fun drawDims(c: Lienzo, s: Forma) {
        if (!compat) { drawDimsNuevo(c, s); return }
        val m = segN(s); val P = if (s.closed) dense(s, .05) else null; val font = "\"Architects Daughter\",cursive"
        for (i in 0 until m) {
            val (a, b, bu) = segAB(s, i); val A = toS(a); val B = toS(b); val L = D(A, B); if (L < 30) continue
            val ux = (B.x - A.x) / L; val uy = (B.y - A.y) / L; var nx = -uy; var ny = ux; val mid: Pt
            if (bu != 0.0) {
                val k = arcInfo(a, b, bu); mid = toS(k.M)
                val r = Js.hypot(mid.x - (A.x + B.x) / 2, mid.y - (A.y + B.y) / 2).let { if (it == 0.0 || it.isNaN()) 1.0 else it }
                nx = (mid.x - (A.x + B.x) / 2) / r; ny = (mid.y - (A.y + B.y) / 2) / r
            } else {
                mid = Pt((A.x + B.x) / 2, (A.y + B.y) / 2)
                if (P != null && inPoly(toW(Pt(mid.x + nx * 4, mid.y + ny * 4)), P)) { nx = -nx; ny = -ny }
            }
            val tw0 = thAt(s, i) * view.z / 2; val off = tw0 + (if (bu != 0.0) 14 else 20); val e = ed; val act = e != null && e.id == s.id && e.i == i
            c.strokeStyle(if (act) "#000" else "#555"); c.lineWidth(if (act) 1.6 else 1.0); c.beginPath()
            if (bu == 0.0) {
                val g = tw0 + 4; val ee = off + 5
                c.moveTo(A.x + nx * g, A.y + ny * g); c.lineTo(A.x + nx * ee, A.y + ny * ee); c.moveTo(B.x + nx * g, B.y + ny * g); c.lineTo(B.x + nx * ee, B.y + ny * ee)
                val p1 = Pt(A.x + nx * off, A.y + ny * off); val p2 = Pt(B.x + nx * off, B.y + ny * off)
                c.moveTo(p1.x - ux * 6, p1.y - uy * 6); c.lineTo(p2.x + ux * 6, p2.y + uy * 6)
                for (q in listOf(p1, p2)) { c.moveTo(q.x - 4 * (ux + nx), q.y - 4 * (uy + ny)); c.lineTo(q.x + 4 * (ux + nx), q.y + 4 * (uy + ny)) }
            }
            c.stroke()
            val v = D(a, b)
            val fx = s.fixed.getOrElse(i) { false }
            val txt = if (bu != 0.0) "⌒ ${Js.toFixed(v, 2)}  R ${Js.toFixed(arcInfo(a, b, bu).R, 2)}" else (if (fx) "" else "~") + Js.toFixed(v, 2)
            var ang = Js.atan2(uy, ux); if (ang > Math.PI / 2 - 1e-3) ang -= Math.PI else if (ang <= -Math.PI / 2) ang += Math.PI
            val cx = mid.x + nx * (off + 11); val cy = mid.y + ny * (off + 11)
            c.save(); c.translate(cx, cy); c.rotate(ang); c.font("${if (fx) 700 else 400} 16px $font"); val tw = c.measureText(txt)
            if (act) { c.fillStyle("#000"); c.beginPath(); c.roundRect(-tw / 2 - 7, -13.0, tw + 14, 26.0, 7.0); c.fill(); c.fillStyle("#fff") }
            else { c.fillStyle("rgba(255,255,255,.88)"); c.fillRect(-tw / 2 - 4, -11.0, tw + 8, 22.0); c.fillStyle(if (fx) "#000" else "#666") }
            c.textAlign("center"); c.textBaseline("middle"); c.fillText(txt, 0.0, 1.0); c.restore()
            labels.add(Etiqueta(cx, cy, ang, Js.max(tw + 16, 48.0), 36.0, s.id, i, nx, ny))
        }
        if (s.closed && P != null) {
            val ar = abs(areaOf(P)); var gx = 0.0; var gy = 0.0; P.forEach { gx += it.x; gy += it.y }; val g = toS(Pt(gx / P.size, gy / P.size))
            if (ar * view.z * view.z > 6000) { c.font("15px $font"); c.fillStyle("#444"); c.textAlign("center"); c.textBaseline("middle"); c.fillText("${Js.toFixed(ar, 2)} m²", g.x, g.y) }
        }
    }

    /**
     * Cotas con las correcciones #25 (las verticales se leen de abajo hacia arriba), #26 y #4 (el área va en el
     * punto interior más alejado de los muros) y #30 (una cota que choca con otra o con otro trazo se aleja).
     */
    private fun drawDimsNuevo(c: Lienzo, s: Forma) {
        if (s.libre) { cotaLibre(c, s); return }
        val m = segN(s); val P = if (s.closed) dense(s, .05) else null; val font = "\"Architects Daughter\",cursive"
        val ejesS = ejes(s)
        for (i in 0 until m) {
            val (a, b, bu) = segAB(s, i); val A = toS(a); val B = toS(b); val L = D(A, B); if (L < 30) continue
            val ux = (B.x - A.x) / L; val uy = (B.y - A.y) / L; var nx = -uy; var ny = ux; val mid: Pt
            if (bu != 0.0) {
                val k = arcInfo(a, b, bu); mid = toS(k.M)
                val r = Js.hypot(mid.x - (A.x + B.x) / 2, mid.y - (A.y + B.y) / 2).let { if (it == 0.0 || it.isNaN()) 1.0 else it }
                nx = (mid.x - (A.x + B.x) / 2) / r; ny = (mid.y - (A.y + B.y) / 2) / r
            } else {
                mid = Pt((A.x + B.x) / 2, (A.y + B.y) / 2)
                if (P != null && inPoly(toW(Pt(mid.x + nx * 4, mid.y + ny * 4)), P)) { nx = -nx; ny = -ny }
            }
            // cuánto ocupa el muro del lado donde va la cota
            val (mas, menos) = alcance(s, i, ejesS); val haciaMas = nx * -uy + ny * ux >= 0
            val tw0 = (if (haciaMas) mas else menos) * view.z
            val e = ed; val act = e != null && e.tipo == "lado" && e.id == s.id && e.i == i
            val v = D(a, b); val fx = s.fixed.getOrElse(i) { false }
            val txt = if (bu != 0.0) "⌒ ${Js.toFixed(v, 2)}  R ${Js.toFixed(arcInfo(a, b, bu).R, 2)}" else (if (fx) "" else "~") + Js.toFixed(v, 2)
            var ang = Js.atan2(uy, ux); if (ang > Math.PI / 2 - 1e-3) ang -= Math.PI else if (ang <= -Math.PI / 2 - 1e-3) ang += Math.PI
            c.font("${if (fx) 700 else 400} 16px $font"); val tw = c.measureText(txt)
            val off0 = tw0 + (if (bu != 0.0) 14 else 20)
            // #30: si la etiqueta choca con otra o con otro trazo, se aleja o se corre a lo largo del lado
            var off = off0; var cx = mid.x + nx * (off + 11); var cy = mid.y + ny * (off + 11)
            val corr = (tw + 8) / 2 + 18; val maxCorr = Js.max(0.0, L / 2 - corr)
            run busca@{
                for (extra in listOf(0.0, 14.0, 28.0)) for (t in listOf(0.0, 1.0, -1.0, 2.0, -2.0)) {
                    val sh = Js.max(-maxCorr, Js.min(maxCorr, t * corr)); if (t != 0.0 && sh == 0.0) continue
                    val x = mid.x + nx * (off0 + extra + 11) + ux * sh; val y = mid.y + ny * (off0 + extra + 11) + uy * sh
                    if (!chocaEtiqueta(x, y, ang, tw + 8, 22.0, s)) { off = off0 + extra; cx = x; cy = y; return@busca }
                }
            }
            c.strokeStyle(if (act) "#000" else "#555"); c.lineWidth(if (act) 1.6 else 1.0); c.beginPath()
            if (bu == 0.0) {
                val g = tw0 + 4; val ee = off + 5
                c.moveTo(A.x + nx * g, A.y + ny * g); c.lineTo(A.x + nx * ee, A.y + ny * ee); c.moveTo(B.x + nx * g, B.y + ny * g); c.lineTo(B.x + nx * ee, B.y + ny * ee)
                val p1 = Pt(A.x + nx * off, A.y + ny * off); val p2 = Pt(B.x + nx * off, B.y + ny * off)
                c.moveTo(p1.x - ux * 6, p1.y - uy * 6); c.lineTo(p2.x + ux * 6, p2.y + uy * 6)
                for (q in listOf(p1, p2)) { c.moveTo(q.x - 4 * (ux + nx), q.y - 4 * (uy + ny)); c.lineTo(q.x + 4 * (ux + nx), q.y + 4 * (uy + ny)) }
            }
            c.stroke()
            c.save(); c.translate(cx, cy); c.rotate(ang); c.font("${if (fx) 700 else 400} 16px $font")
            if (act) { c.fillStyle("#000"); c.beginPath(); c.roundRect(-tw / 2 - 7, -13.0, tw + 14, 26.0, 7.0); c.fill(); c.fillStyle("#fff") }
            else { c.fillStyle("rgba(255,255,255,.88)"); c.fillRect(-tw / 2 - 4, -11.0, tw + 8, 22.0); c.fillStyle(if (fx) "#000" else "#666") }
            c.textAlign("center"); c.textBaseline("middle"); c.fillText(txt, 0.0, 1.0); c.restore()
            labels.add(Etiqueta(cx, cy, ang, Js.max(tw + 16, 48.0), 36.0, s.id, i, nx, ny))
            // cotas parciales de los vanos de este lado (esquina, vano, entre vanos, esquina), más afuera
            if (bu == 0.0 && s.vanos.any { it.lado == i }) cotasVanos(c, s, i, A, B, ux, uy, nx, ny, tw0, off + 30)
        }
        if (s.closed && prefs.totales && !rapido) cotasTotales(c, s)
    }

    /** 2.15: a mano alzada se mide el largo del trazo (y el área si es cerrado), con «≈»: es lo dibujado, no una medida. */
    private fun cotaLibre(c: Lienzo, s: Forma) {
        val P = dense(s, .05); if (P.size < 2) return
        var largo = 0.0; for (i in 1 until P.size) largo += D(P[i - 1], P[i]); if (s.closed) largo += D(P[P.size - 1], P[0])
        val q = toS(P[P.size / 2]); val font = "\"Architects Daughter\",cursive"
        val t = "≈ ${Js.toFixed(largo, 2)} m"; c.font("15px $font"); val tw = c.measureText(t)
        val off = thAt(s, 0) * view.z / 2 + 18
        c.fillStyle("rgba(255,255,255,.88)"); c.fillRect(q.x - tw / 2 - 4, q.y - off - 11, tw + 8, 22.0)
        c.fillStyle("#666"); c.textAlign("center"); c.textBaseline("middle"); c.fillText(t, q.x, q.y - off)
    }

    /** Cadena de cotas de un lado con puertas o ventanas: tramos entre esquinas y bordes de cada vano. */
    private fun cotasVanos(c: Lienzo, s: Forma, i: Int, A: Pt, B: Pt, ux: Double, uy: Double, nx: Double, ny: Double, tw0: Double, off: Double) {
        val (a, b) = segAB(s, i); val L = D(a, b); if (L < 1e-6) return
        val ds = sortedSetOf(0.0, L)
        // bordes de cada vano de este lado (redondeados igual que la cadena) para saber qué es cada tramo
        val bordes = ArrayList<Triple<Double, Double, Int>>()
        for ((k, v) in s.vanos.withIndex()) if (v.lado == i) vanoGeo(s, v)?.let { g -> val r0 = Js.round(g.d0 * 1e4) / 1e4; val r1 = Js.round(g.d1 * 1e4) / 1e4
            ds.add(r0); ds.add(r1); bordes.add(Triple(r0, r1, k)) }
        val k = D(A, B) / L
        fun en(d: Double, o: Double) = Pt(A.x + ux * d * k + nx * o, A.y + uy * d * k + ny * o)
        val font = "\"Architects Daughter\",cursive"
        c.strokeStyle("#777"); c.lineWidth(1.0); c.beginPath()
        val l = ds.toList()
        c.moveTo(en(0.0, off).x - ux * 6, en(0.0, off).y - uy * 6); c.lineTo(en(L, off).x + ux * 6, en(L, off).y + uy * 6)
        for (d in l) { val p0 = en(d, tw0 + 4); val p1 = en(d, off + 5); c.moveTo(p0.x, p0.y); c.lineTo(p1.x, p1.y)
            val q = en(d, off); c.moveTo(q.x - 3 * (ux + nx), q.y - 3 * (uy + ny)); c.lineTo(q.x + 3 * (ux + nx), q.y + 3 * (uy + ny)) }
        c.stroke()
        var ang = Js.atan2(uy, ux); if (ang > Math.PI / 2 - 1e-3) ang -= Math.PI else if (ang <= -Math.PI / 2 - 1e-3) ang += Math.PI
        c.font("13px $font")
        for (q in 0 until l.size - 1) {
            val len = l[q + 1] - l[q]; if (len * view.z * k < 26) continue
            val t = Js.toFixed(len, 2); val tw = c.measureText(t); val m = en((l[q] + l[q + 1]) / 2, off + 10)
            c.save(); c.translate(m.x, m.y); c.rotate(ang)
            c.fillStyle("rgba(255,255,255,.88)"); c.fillRect(-tw / 2 - 3, -9.0, tw + 6, 18.0)
            c.fillStyle("#555"); c.textAlign("center"); c.textBaseline("middle"); c.fillText(t, 0.0, 1.0); c.restore()
            // 2.15: cada tramo se puede tocar para escribir su medida
            if (!compat) tramoDe(l[q], l[q + 1], L, bordes)?.let { (k, campo, anc, ref) ->
                tramos.add(EtiquetaTramo(m.x, m.y, ang, Js.max(tw + 14, 44.0), 30.0, s.id, k, campo, anc, ref)) }
        }
    }

    private data class Tramo(val vano: Int, val campo: String, val anc: String, val ref: Int)
    /** Qué es el tramo [a, b] de la cadena: el ancho de un vano, de una esquina a un vano o entre dos vanos. */
    private fun tramoDe(a: Double, b: Double, L: Double, bordes: List<Triple<Double, Double, Int>>): Tramo? {
        val e = 1e-6
        bordes.firstOrNull { abs(it.first - a) < e && abs(it.second - b) < e }?.let { return Tramo(it.third, "anc", "a", -1) }
        val sigue = bordes.firstOrNull { abs(it.first - b) < e }; val antes = bordes.firstOrNull { abs(it.second - a) < e }
        if (a < e && sigue != null) return Tramo(sigue.third, "pos", "a", -1)
        if (abs(b - L) < e && antes != null) return Tramo(antes.third, "pos", "b", -1)
        if (antes != null && sigue != null) return Tramo(sigue.third, "sep", "a", antes.third)
        return null
    }

    fun hitTramo(x: Double, y: Double): EtiquetaTramo? {
        for (k in tramos.indices.reversed()) {
            val L = tramos[k]; val dx = x - L.cx; val dy = y - L.cy
            val lx = dx * cos(-L.ang) - dy * sin(-L.ang); val ly = dx * sin(-L.ang) + dy * cos(-L.ang)
            if (abs(lx) < L.w / 2 && abs(ly) < L.h / 2) return L
        }
        return null
    }

    /** 2.15: abre el teclado con la medida del tramo tocado (el vano queda elegido). */
    fun abrirTramo(t: EtiquetaTramo) {
        if (ed != null) closePad(true)
        val s = byId(t.id) ?: return; val v = s.vanos.getOrNull(t.vano) ?: return
        selId = s.id; selVano = t.vano; selLado = null; selPunto = null; ladoTocado = v.lado
        ed = Edicion(s.id, v.lado, snap(), snap(), t.campo, LinkedHashMap(), "", true, t.anc).apply { guardado = false; tipo = "vano"; vano = t.vano; vanoRef = t.ref }
        setupPad(); padVisible = true; render(); placePad(); ui()
    }

    /**
     * Cotas totales de un local, a lo ancho y a lo alto, fuera de las demás cotas. Solo si ningún lado solo ya mide
     * todo el ancho (o el alto): en un rectángulo serían repetidas.
     */
    private fun cotasTotales(c: Lienzo, s: Forma) {
        val P = dense(s, .05); if (P.size < 3) return
        val x0 = P.minOf { it.x }; val x1 = P.maxOf { it.x }; val y0 = P.minOf { it.y }; val y1 = P.maxOf { it.y }
        fun cubre(ancho: Boolean): Boolean = (0 until segN(s)).any { j -> val (a, b, bu) = segAB(s, j)
            bu == 0.0 && (if (ancho) abs(abs(b.x - a.x) - (x1 - x0)) < .01 && abs(b.y - a.y) < .01 else abs(abs(b.y - a.y) - (y1 - y0)) < .01 && abs(b.x - a.x) < .01) }
        val ext = (s.ths.maxOrNull() ?: 0.0) * view.z
        val font = "\"Architects Daughter\",cursive"
        val sep = 86.0 + ext + (if (s.vanos.isNotEmpty()) 30 else 0)
        c.strokeStyle("#333"); c.lineWidth(1.2)
        if (!cubre(true) && (x1 - x0) * view.z > 60) {
            val A = toS(Pt(x0, y0)); val B = toS(Pt(x1, y0)); val y = A.y - sep
            c.beginPath(); c.moveTo(A.x - 8, y); c.lineTo(B.x + 8, y)
            for (q in listOf(A, B)) { c.moveTo(q.x, y - 6); c.lineTo(q.x, y + 6); c.moveTo(q.x - 4, y + 4); c.lineTo(q.x + 4, y - 4) }
            c.stroke()
            val t = "Total ${Js.toFixed(x1 - x0, 2)}"; c.font("700 15px $font"); val tw = c.measureText(t)
            c.fillStyle("rgba(255,255,255,.9)"); c.fillRect((A.x + B.x) / 2 - tw / 2 - 4, y - 22, tw + 8, 18.0)
            c.fillStyle("#000"); c.textAlign("center"); c.textBaseline("middle"); c.fillText(t, (A.x + B.x) / 2, y - 12)
        }
        if (!cubre(false) && (y1 - y0) * view.z > 60) {
            val A = toS(Pt(x0, y0)); val B = toS(Pt(x0, y1)); val x = A.x - sep
            c.beginPath(); c.moveTo(x, A.y - 8); c.lineTo(x, B.y + 8)
            for (q in listOf(A, B)) { c.moveTo(x - 6, q.y); c.lineTo(x + 6, q.y); c.moveTo(x - 4, q.y + 4); c.lineTo(x + 4, q.y - 4) }
            c.stroke()
            val t = "Total ${Js.toFixed(y1 - y0, 2)}"; c.font("700 15px $font"); val tw = c.measureText(t)
            c.save(); c.translate(x - 12, (A.y + B.y) / 2); c.rotate(-Math.PI / 2)
            c.fillStyle("rgba(255,255,255,.9)"); c.fillRect(-tw / 2 - 4, -9.0, tw + 8, 18.0)
            c.fillStyle("#000"); c.textAlign("center"); c.textBaseline("middle"); c.fillText(t, 0.0, 0.0); c.restore()
        }
    }

    /** Nombre, área y altura del local, en el punto más despejado del cuarto. */
    private fun pintarLocal(c: Lienzo, L: Local) {
        val ar = L.area
        if (compat && ar * view.z * view.z <= 6000) return
        val g = toS(L.punto); val font = "\"Architects Daughter\",cursive"
        // 2.4: el área sale siempre que quepa dentro del cuarto (antes se escondía en cuartos de menos de ~77×77 px,
        // y al partir los cuartos en 2.3 los chicos perdían su área al alejar el plano); si no cabe, en letra chica
        for (escala in if (compat) listOf(1.0) else listOf(1.0, .75)) {
            fun px(n: Int) = Js.round(n * escala).toInt()
            val filas = ArrayList<Pair<String, String>>()
            if (L.nombre.isNotEmpty()) filas.add(L.nombre to "700 ${px(17)}px $font")
            val conArea = areaDe(L)
            if (conArea) filas.add("${Js.toFixed(ar, 2)} m²" to "${px(15)}px $font")
            if (conArea) L.closets.takeIf { it > 0 }?.let { filas.add("closet ${Js.toFixed(it, 2)} m²" to "${px(13)}px $font") }
            if (filas.isEmpty() && L.altura <= 0) return
            if (L.altura > 0) filas.add("h ${Js.toFixed(L.altura, 2)} m" to "${px(14)}px $font")
            val paso = 20.0 * escala
            if (!compat) {
                var w = 0.0; for (f in filas) { c.font(f.second); w = Js.max(w, c.measureText(f.first)) }
                val h = filas.size * paso; val P = (L.cuarto?.let { q -> q.libre.ifEmpty { q.linea } } ?: L.forma?.let { dense(it, .1) } ?: emptyList()).map { toS(it) }
                val x0 = g.x - w / 2 - 2; val x1 = g.x + w / 2 + 2; val y0 = g.y - h / 2; val y1 = g.y + h / 2
                val cabe = P.size >= 3 && listOf(Pt(x0, y0), Pt(x1, y0), Pt(x1, y1), Pt(x0, y1), Pt(g.x, y0), Pt(g.x, y1), Pt(x0, g.y), Pt(x1, g.y)).all { inPoly(it, P) }
                if (!cabe && escala == 1.0) continue
                if (!cabe && (x1 - x0) * (y1 - y0) > abs(areaOf(P)) * .9) return
            }
            c.textAlign("center"); c.textBaseline("middle")
            val ya = g.y - (filas.size - 1) * paso / 2
            for ((k, f) in filas.withIndex()) { c.font(f.second); c.fillStyle(if (k == 0 && L.nombre.isNotEmpty()) "#111" else "#444"); c.fillText(f.first, g.x, ya + k * paso) }
            return
        }
    }

    // ---------- cuartos y locales (Rafael, 2026-12-09) ----------
    /**
     * Un local del plano: un cuarto de la red de muros con su nombre, área libre, altura y closets. Si el cuarto es el
     * único de un trazo cerrado, sus datos son los del trazo ([forma]); si el trazo está partido en varios cuartos, cada
     * uno guarda su nombre y altura en un elemento "local" ([elem]) puesto dentro.
     */
    class Local(val nombre: String, val area: Double, val altura: Double, val punto: Pt, val closets: Double,
                val forma: Forma?, val cuarto: Cuarto?, val elem: Elemento?)

    private var cacheCuartos: Pair<Long, List<Cuarto>>? = null
    /** Los cuartos que forman todos los trazos (se recalculan solo cuando cambia la geometría). */
    fun cuartos(): List<Cuarto> {
        var f = calcularFirmaGeo()
        for (o in shapes) { for (t in o.ths) f = 31 * f + t.toRawBits(); f = 31 * f + o.refs.hashCode(); f = 31 * f + o.cara; f = 31 * f + o.usos.hashCode() + o.desfs.hashCode() }
        cacheCuartos?.let { if (it.first == f) return it.second }
        // 2.18: una isla, mesa o columna no forma cuartos
        val r = try { Cuartos.calcular(shapes.filter { !it.esObjeto }) } catch (t: Throwable) { emptyList() }
        cacheCuartos = f to r; return r
    }

    private var cacheLocales: Pair<List<Any>, List<Local>>? = null
    fun locales(): List<Local> {
        if (compat) return localesCalc()
        if (!esPlanta) return emptyList()
        firmaGeo = calcularFirmaGeo()
        val cs = cuartos()
        val k = listOf(System.identityHashCode(cs), cs.size, elems.hashCode(), shapes.map { Triple(it.id, it.nombre, it.altura) }, firmaGeo)
        cacheLocales?.let { if (it.first == k) return it.second }
        val r = localesCalc(); cacheLocales = k to r; return r
    }
    private fun localesCalc(): List<Local> {
        if (compat) return shapes.filter { it.closed && !it.esObjeto }.map { s -> Local(s.nombre, abs(areaOf(dense(s, .05))), s.altura, etiquetaArea(s), areaClosets(s), s, null, null) }
        val cs = cuartos(); val porDueno = cs.groupingBy { it.dueno }.eachCount()
        val r = ArrayList<Local>(cs.size)
        for (q in cs) {
            val s = q.dueno?.let { byId(it) }
            if (s != null && porDueno[q.dueno] == 1) { r.add(Local(s.nombre, q.area, s.altura, etiquetaArea(s), areaClosets(s), s, q, null)); continue }
            val e = elems.firstOrNull { it.tipo == "local" && dentroDe(it.p, q.linea) }
            r.add(Local(e?.texto ?: "", q.area, e?.valor ?: 0.0, q.centro, areaClosetsEn(q.linea), null, q, e))
        }
        // respaldo: un trazo cerrado que no dio ningún cuarto (p. ej. se cruza a sí mismo) se cuenta como antes
        for (s in shapes) if (s.closed && !s.esObjeto && porDueno[s.id] == null)
            r.add(Local(s.nombre, abs(areaOf(dense(s, .05))), s.altura, etiquetaArea(s), areaClosets(s), s, null, null))
        return r
    }

    /** Cuarto elegido con un toque adentro (uno de los que salen de partir un trazo cerrado): un punto suyo, o null. */
    var selCuarto: Pt? = null; private set
    fun cuartoElegido(): Local? = selCuarto?.let { p -> locales().firstOrNull { it.forma == null && it.cuarto != null && dentroDe(p, it.cuarto.linea) } }
    private fun localEn(w: Pt): Local? = locales().filter { it.forma == null && it.cuarto != null && dentroDe(w, it.cuarto.linea) }.minByOrNull { it.area }

    /** Puertas, ventanas y vanos de un trazo: hueco en el muro, jambas y su símbolo, a mano como los muros. */
    private fun pintarVanos(c: Lienzo, s: Forma) {
        if (s.vanos.isEmpty()) return
        val ej = ejes(s); val e1 = 3.5 / view.z
        for ((k, v) in s.vanos.withIndex()) {
            val g = vanoGeo(s, v, ej) ?: continue
            val conMuro = g.mas + g.menos > 1e-9
            val m0 = if (conMuro) -g.menos else -2.5 / view.z; val m1 = if (conMuro) g.mas else 2.5 / view.z
            // hueco: se borra el muro (rayado y caras) en el ancho del vano
            val Q = listOf(g.p(g.d0, m0 - e1), g.p(g.d1, m0 - e1), g.p(g.d1, m1 + e1), g.p(g.d0, m1 + e1)).map { toS(it) }
            c.fillStyle("#fff"); c.beginPath(); ringPath(c, Q); c.closePath(); c.fill()
            val sd = s.seed + 50 + k * 7.3
            c.fillStyle("#111"); c.strokeStyle("#111")
            if (conMuro) for (d in listOf(g.d0, g.d1)) inkPath(c, listOf(toS(g.p(d, m0)), toS(g.p(d, m1))), 2.4, sd + d, true)
            val mid = (m0 + m1) / 2
            fun linea(d0: Double, k0: Double, d1: Double, k1: Double, w: Double) {
                c.lineWidth(w); c.beginPath(); val p = toS(g.p(d0, k0)); val q = toS(g.p(d1, k1)); c.moveTo(p.x, p.y); c.lineTo(q.x, q.y); c.stroke() }
            fun hoja(dh: Double, dOtro: Double, w: Double, n: Int) {
                // hoja abierta a 90° y su arco de giro
                val f = if (v.abre > 0) m1 else m0
                val H = g.p(dh, f); val tip = g.p(dh, f + v.abre * w)
                inkPath(c, listOf(toS(H), toS(tip)), 2.2, sd + n, true)
                val dir = Js.sign(dOtro - dh); val pasos = 16
                c.strokeStyle("#444"); c.lineWidth(1.0); c.beginPath()
                for (q in 0..pasos) { val th = Math.PI / 2 * (1 - q.toDouble() / pasos)
                    val P = toS(Pt(H.x + (g.u.x * dir * Js.cos(th) + g.n.x * v.abre * Js.sin(th)) * w, H.y + (g.u.y * dir * Js.cos(th) + g.n.y * v.abre * Js.sin(th)) * w))
                    if (q == 0) c.moveTo(P.x, P.y) else c.lineTo(P.x, P.y) }
                c.stroke(); c.strokeStyle("#111")
            }
            when (v.tipo) {
                "puerta" -> if (v.mano > 0) hoja(g.d0, g.d1, v.ancho, 0) else hoja(g.d1, g.d0, v.ancho, 0)
                "doble" -> { hoja(g.d0, g.d1, v.ancho / 2, 0); hoja(g.d1, g.d0, v.ancho / 2, 1) }
                "corrediza" -> { val o = Js.max((m1 - m0) * .18, 2 / view.z); hojasCorredizas(v.nHojas, g.d0, g.d1, mid, o, 2.4, ::linea) }
                "ventana" -> { linea(g.d0, m0, g.d1, m0, 1.0); linea(g.d0, m1, g.d1, m1, 1.0)
                    val o = Js.max((m1 - m0) * .08, 1.5 / view.z); linea(g.d0, mid - o, g.d1, mid - o, 1.4); linea(g.d0, mid + o, g.d1, mid + o, 1.4) }
                "vcorrediza" -> { linea(g.d0, m0, g.d1, m0, 1.0); linea(g.d0, m1, g.d1, m1, 1.0)
                    val o = Js.max((m1 - m0) * .14, 2 / view.z); hojasCorredizas(v.nHojas, g.d0, g.d1, mid, o, 1.6, ::linea) }
                else -> { c.setLineDash(listOf(6.0, 5.0)); linea(g.d0, m0, g.d1, m0, 1.0); linea(g.d0, m1, g.d1, m1, 1.0); c.setLineDash(emptyList()) }
            }
        }
    }

    /** 2.18: [n] hojas de una corrediza en dos rieles alternados, cada una con 5 cm de traslape (con 2 = lo de siempre). */
    private fun hojasCorredizas(n: Int, d0: Double, d1: Double, mid: Double, o: Double, w: Double, linea: (Double, Double, Double, Double, Double) -> Unit) {
        val paso = (d1 - d0) / n
        for (i in 0 until n) { val a = d0 + i * paso - (if (i > 0) .05 else 0.0); val b = d0 + (i + 1) * paso + (if (i < n - 1) .05 else 0.0)
            val k = if (i % 2 == 0) mid + o else mid - o; linea(a, k, b, k, w) }
    }

    /** Firma de la geometría de todos los trazos: si no cambia, los puntos de las áreas siguen valiendo. */
    private var firmaGeo = 0L
    private val cacheArea = HashMap<Int, Pair<Long, Pt>>()
    private fun calcularFirmaGeo(): Long {
        var h = 1125899906842597L
        for (o in shapes) { h = 31 * h + o.id; h = 31 * h + (if (o.closed) 1 else 0)
            for (p in o.pts) { h = 31 * h + p.x.toRawBits(); h = 31 * h + p.y.toRawBits() }
            for (b in o.bulge) h = 31 * h + b.toRawBits() }
        return h
    }

    /**
     * Punto donde va el área de un cuarto (en el mundo). Se calcula en metros con precisión fija, sin depender del
     * zoom, y se guarda hasta que cambie la geometría: así mover o acercar el plano no lo recalcula (era el 90 % del
     * tiempo de cada repintado).
     */
    private fun etiquetaArea(s: Forma): Pt {
        cacheArea[s.id]?.let { (f, p) -> if (f == firmaGeo) return p }
        val P = dense(s, .25)
        val obst = ArrayList<Pair<Pt, Pt>>()
        for (o in shapes) { if (o === s) continue; val dd = dense(o, .25); for (q in 0 until dd.size - 1) obst.add(dd[q] to dd[q + 1]) }
        val g = polylabel(P, .02, obst)
        if (cacheArea.size > 256) cacheArea.clear()
        cacheArea[s.id] = firmaGeo to g
        return g
    }

    /** ¿La caja de una etiqueta (centro, ángulo, ancho, alto en px) tapa otra etiqueta u otro trazo? */
    private fun chocaEtiqueta(cx: Double, cy: Double, ang: Double, w: Double, h: Double, propio: Forma): Boolean {
        val co = cos(-ang); val si = sin(-ang)
        fun dentro(x: Double, y: Double, mw: Double, mh: Double): Boolean { val dx = x - cx; val dy = y - cy
            val lx = dx * co - dy * si; val ly = dx * si + dy * co; return abs(lx) < w / 2 + mw && abs(ly) < h / 2 + mh }
        // 2.6: descartes exactos por distancia (no cambian el resultado, solo evitan cuentas): ningún punto a más de
        // [radio] del centro puede caer dentro del rectángulo girado, aun con el margen de 2 px de los trazos
        val radio = Math.hypot(w / 2 + 2, h / 2 + 2) + 1e-6
        for (L in labels) {
            // aproximación: las esquinas de la otra etiqueta o su centro dentro de esta
            val hw = (L.w - 16) / 2 + 4; val hh = 11.0
            if (Math.hypot(L.cx - cx, L.cy - cy) > radio + Math.hypot(hw, hh)) continue
            val c2 = L.co; val s2 = L.si
            for ((qx, qy) in ESQUINAS_ETIQUETA) { val ex = qx * hw; val ey = qy * hh
                if (dentro(L.cx + ex * c2 - ey * s2, L.cy + ex * s2 + ey * c2, 0.0, 0.0)) return true }
        }
        // caja de la etiqueta en mundo (para descartar lados lejanos sin muestrearlos)
        val rw = radio / view.z; val wc = toW(Pt(cx, cy))
        for (o in shapes) {
            if (o === propio) continue
            for (j in 0 until segN(o)) { val (a, b, bu) = segAB(o, j)
                if (bu != 0.0) {
                    for (q in segPts(a, b, bu, 6 / view.z)) { val p = toS(q); if (dentro(p.x, p.y, 2.0, 2.0)) return true }
                    continue
                }
                if (wc.x < Js.min(a.x, b.x) - rw || wc.x > Js.max(a.x, b.x) + rw || wc.y < Js.min(a.y, b.y) - rw || wc.y > Js.max(a.y, b.y) + rw) continue
                // mismos puntos que antes (cada 6 px a lo largo del lado), sin armar listas
                val n = Js.max(1.0, Js.ceil(D(a, b) * view.z / 6)).toInt()
                for (k in 0..n) { val t = k.toDouble() / n
                    val px = lerp(a.x, b.x, t) * view.z + view.x; val py = lerp(a.y, b.y, t) * view.z + view.y
                    if (dentro(px, py, 2.0, 2.0)) return true }
            }
        }
        return false
    }

    /** Dibuja el plano completo en el lienzo dado (en la web: en el búfer). */
    /** Pintar para imprimir (PDF): sin cuadrícula, sin escala gráfica de pantalla ni textos de ayuda. */
    var impresion = false

    fun pintar(c: Lienzo, dpr: Double = 1.0, zona: DoubleArray? = null) {
        if (zona == null) { pintarTodo(c, dpr); return }
        c.setTransform(dpr, 0.0, 0.0, dpr, 0.0, 0.0)
        c.save(); c.clipRect(zona[0], zona[1], zona[2] - zona[0], zona[3] - zona[1])
        try { pintarTodo(c, dpr) } finally { c.restore() }
    }

    /** Pinta el plano completo pero solo dentro de los rectángulos [R] (un solo recorrido). */
    fun pintarZonas(c: Lienzo, R: List<DoubleArray>, dpr: Double = 1.0) {
        c.setTransform(dpr, 0.0, 0.0, dpr, 0.0, 0.0)
        c.save(); c.clipRects(R)
        try { pintarTodo(c, dpr) } finally { c.restore() }
    }

    private fun pintarTodo(c: Lienzo, dpr: Double) {
        c.setTransform(dpr, 0.0, 0.0, dpr, 0.0, 0.0); c.fillStyle("#fff"); c.fillRect(0.0, 0.0, W, H)
        val step = if (view.z >= 25) 1 else 5; val gp = step * view.z; c.fillStyle("#cfcfcf")
        var x = ((view.x % gp) + gp) % gp
        if (!impresion) while (x < W) { var y = ((view.y % gp) + gp) % gp; while (y < H) { c.fillRect(x - 1, y - 1, 2.0, 2.0); y += gp }; x += gp }
        labels = ArrayList(); tramos = ArrayList()
        if (!compat) firmaGeo = calcularFirmaGeo()
        if (!compat && calco.isNotEmpty()) pintarCalco(c)
        for (s in shapes) fillShape(c, s)
        for (s in shapes) inkShape(c, s)
        if (!compat) for (s in shapes) pintarUsos(c, s)
        for (s in shapes) if (!s.closed) patchT(c, s)
        if (!compat) { limpiarCruces(c); for (s in shapes) pintarVanos(c, s) }
        ed?.let { e -> if (e.tipo != "local") byId(e.id)?.let { s ->
            val (a, b, bu) = segAB(s, e.i)
            val P = (if (compat) segPts(a, b, bu, 3 / view.z) else ejeReal(s, true).let { ej -> val (ea, eb, ebu) = segAB(ej, e.i); segPts(ea, eb, ebu, 3 / view.z) }).map { toS(it) }
            c.strokeStyle("rgba(0,0,0,.16)"); c.lineWidth(12 + thAt(s, e.i) * view.z); c.lineCap("round"); c.beginPath(); ringPath(c, P); c.stroke()
        } }
        for (s in shapes) if (cotasDe(s)) drawDims(c, s)
        if (!compat) for (L in locales()) if (!rapido || (L.forma?.id ?: L.cuarto?.dueno) == selId) pintarLocal(c, L)
        if (guias.isNotEmpty() && mode == "drag") pintarGuias(c)
        if (!compat && mode == "drag") pintarIman(c)
        if (!compat) cuartoElegido()?.let { L -> L.cuarto?.let { q ->
            // el cuarto elegido: contorno punteado sobre sus líneas
            c.strokeStyle("#000"); c.lineWidth(1.0); c.setLineDash(listOf(5.0, 5.0)); c.beginPath(); ringPath(c, q.linea.map { toS(it) }); c.closePath(); c.stroke(); c.setLineDash(emptyList()) } }
        if (!compat && elems.isNotEmpty()) pintarElementos(c)
        val sh = sel()
        if (sh != null && ed == null) {
            c.strokeStyle("#000"); c.lineWidth(1.0); c.setLineDash(listOf(5.0, 5.0)); c.beginPath(); ringPath(c, dense(sh, 3 / view.z).map { toS(it) })
            if (sh.closed) c.closePath(); c.stroke(); c.setLineDash(emptyList())
            selLado?.takeIf { !compat && it < segN(sh) }?.let { j ->
                // "solo este muro": el lado elegido se resalta con una banda gris, como el lado que se edita
                val (a, b, bu) = ejeReal(sh, true).let { ej -> segAB(ej, j) }
                c.strokeStyle("rgba(0,0,0,.16)"); c.lineWidth(12 + thAt(sh, j) * view.z); c.lineCap("round"); c.beginPath(); ringPath(c, segPts(a, b, bu, 3 / view.z).map { toS(it) }); c.stroke()
                c.strokeStyle("#000")
            }
            selVano?.let { k -> sh.vanos.getOrNull(k)?.let { v -> vanoGeo(sh, v)?.let { g ->
                // el vano elegido: banda gris sobre el hueco
                val m = 6 / view.z
                val Q = listOf(g.p(g.d0, -g.menos - m), g.p(g.d1, -g.menos - m), g.p(g.d1, g.mas + m), g.p(g.d0, g.mas + m)).map { toS(it) }
                c.fillStyle("rgba(0,0,0,.16)"); c.beginPath(); ringPath(c, Q); c.closePath(); c.fill() } } }
            sh.pts.forEachIndexed { i, v -> if (sh.libre && !compat && !sh.closed && i != 0 && i != sh.pts.size - 1 && i != selPunto) return@forEachIndexed
                if (sh.libre && !compat && sh.closed && i != selPunto) return@forEachIndexed
                val q = toS(v); val elegido = !compat && i == selPunto
                c.beginPath(); c.arc(q.x, q.y, if (elegido) 9.0 else 7.0, 0.0, 7.0); c.fillStyle(if (elegido) "#000" else "#fff"); c.fill(); c.lineWidth(2.0); c.stroke() }
        }
        ed?.let { e -> if (e.tipo != "local") byId(e.id)?.let { s ->
            val (a, b) = segAB(s, e.i); val F = toS(if (e.anc == "b") b else a); val M = toS(if (e.anc == "b") a else b)
            c.fillStyle("#000"); c.beginPath(); c.moveTo(F.x, F.y - 9); c.lineTo(F.x + 9, F.y); c.lineTo(F.x, F.y + 9); c.lineTo(F.x - 9, F.y); c.closePath(); c.fill()
            c.beginPath(); c.arc(M.x, M.y, 7.0, 0.0, 7.0); c.fillStyle("#fff"); c.fill(); c.lineWidth(2.0); c.strokeStyle("#000"); c.stroke()
        } }
        if (impresion) return
        c.fillStyle("#111"); val bx = 16.0; val by = H - 22 - margenInferior; c.fillRect(bx, by, gp, 2.5); c.fillRect(bx, by - 6, 2.0, 10.0); c.fillRect(bx + gp - 2, by - 6, 2.0, 10.0)
        c.font("600 12px system-ui,sans-serif"); c.textAlign("left"); c.textBaseline("alphabetic"); c.fillText("$step m", bx + gp + 6, by + 4)
        if (shapes.isEmpty()) {
            c.textAlign("center"); c.fillStyle("#8a8a8a"); c.font("24px \"Architects Daughter\",cursive")
            c.fillText("Dibuja un muro o un cuarto con el lápiz", W / 2, H / 2 - 10); c.font("16px \"Architects Daughter\",cursive")
            c.fillText("Al soltar se vuelve polígono · toca una cota para escribir la medida", W / 2, H / 2 + 22)
        }
    }

    /** Si se dibujan las cotas de [s]: todas, o con las cotas ocultas solo las del trazo elegido o en edición. */
    fun cotasDe(s: Forma): Boolean = if (rapido) s.id == selId else prefs.cotas || s.id == selId || s.id == ed?.id

    /** Muestra u oculta las cotas de todo el plano (se guarda en las preferencias). */
    fun alternarCotas() { prefs.cotas = !prefs.cotas; alPrefs(prefs); alUi(); render() }

    /** 2.6: muestra u oculta las áreas de los cuartos (como las cotas: ocultas, se ve solo la del cuarto elegido). */
    fun alternarAreas() { prefs.areas = !prefs.areas; alPrefs(prefs); alUi(); render() }

    /** Si se dibuja el área (y el closet) del local [L]: todas, o con las áreas ocultas solo la del trazo o cuarto elegido. */
    fun areaDe(L: Local): Boolean = prefs.areas || (L.forma?.id ?: L.cuarto?.dueno).let { it != null && it == selId } ||
        (selCuarto != null && L.cuarto != null && dentroDe(selCuarto!!, L.cuarto.linea))

    /** Vista con la que se pintó el búfer por última vez (para mover el búfer en gestos). */
    var rv: Vista? = null
    fun render() {
        rapido = false
        val z = zonaPendiente; zonaPendiente = null
        val firmaSel = firmaSeleccion()
        val parcial = z != null && pinturaParcial && !compat && rv == view && firmaSel == selPintada
        // M25 (R3): solo cambió lo elegido
        motivoM25 = if (parcial) "M13" else if (z != null) "zona M13 sin usar" else if (firmaSel == selPintada) "no cambió lo elegido" else ""
        val Z = if (!parcial && z == null && zonasM25 && firmaSel != selPintada) zonasEleccion(firmaSel) else null
        selPintada = firmaSel; porM25 = Z != null
        ultimoParcial = parcial || Z != null; zonaUltima = if (parcial) z else Z?.let { caja(it) }; zonasUltimas = if (parcial) zonasCambio else Z ?: emptyList()
        if (parcial) pintarZonas(lienzo, zonasCambio) else if (Z != null) pintarZonas(lienzo, Z) else pintar(lienzo)
        if (zonasM25) recordarPintado() else pintado = null
        rv = view.copy(); alPintar()
    }

    /**
     * La interfaz pide el repintado a su ritmo (una vez por cuadro). Sin esto, cada punto del lápiz al arrastrar un
     * vértice repintaba el plano completo y la cola se llenaba hasta que Android cerraba la app.
     */
    var alPedirPintar: (() -> Unit)? = null
    /** Repintado ligero mientras se arrastra: trazos simples y solo las cotas del trazo elegido. */
    var rapido = false; private set
    private fun pintarArrastre() {
        val pedir = alPedirPintar
        if (pedir == null) { render(); return }
        pedir()
    }
    /**
     * Rectángulo de pantalla (dp: x0, y0, x1, y1) donde cambió el plano al soltar el último trazo: los trazos nuevos o
     * cambiados, con margen para el grosor y las cotas. La interfaz lo manda al panel rápido de Viwoods para que el
     * muro y sus cotas aparezcan al instante, sin esperar el refresco normal de la pantalla.
     */
    var zonaCambio: DoubleArray? = null
    private fun zonaCambiada(antes: List<Forma>): DoubleArray? {
        val R = zonasCambiadas(antes); zonasCambio = R
        if (R.isEmpty()) return null
        return doubleArrayOf(R.minOf { it[0] }, R.minOf { it[1] }, R.maxOf { it[2] }, R.maxOf { it[3] })
    }

    /** Rectángulos de pantalla (dp) donde cambió el plano al soltar: [zonaCambio] es la caja de todos. */
    var zonasCambio: List<DoubleArray> = emptyList(); private set

    /**
     * 2.4: rectángulos que cambian al soltar, por separado: cada lado nuevo o cambiado con sus cotas, las cotas totales de
     * los trazos cerrados que cambiaron y las etiquetas de los cuartos que cambiaron. Así partir el muro de afuera no
     * obliga a repintar toda la casa.
     */
    private fun zonasCambiadas(antes: List<Forma>, recalcular: Boolean = true, vanosPorLado: Boolean = false): List<DoubleArray> {
        val previos = antes.associateBy { it.id }
        val localesAntes = cacheLocales?.second ?: emptyList()
        val labelsAntes = labels
        // una pasada sin pintar (solo el núcleo, <1 ms con los trazos guardados) da dónde quedan las cotas nuevas
        if (recalcular) computeAtt(); pintarTodo(Grabador(false), 1.0)
        val R = ArrayList<DoubleArray>()
        val mg = 44.0 // líneas de cota y banda del muro
        fun caja(P: List<Pt>, m: Double) { if (P.isEmpty()) return
            R.add(doubleArrayOf(P.minOf { it.x } - m, P.minOf { it.y } - m, P.maxOf { it.x } + m, P.maxOf { it.y } + m)) }
        fun etiquetaCota(e: Etiqueta) { val r = Math.hypot(e.w, e.h) / 2 + 6; R.add(doubleArrayOf(e.cx - r, e.cy - r, e.cx + r, e.cy + r)) }
        fun lado(f: Forma, j: Int, nuevas: Boolean) { val (a, b, bu) = segAB(f, j); val m = (f.ths.maxOrNull() ?: 0.0) * view.z
            // M25: un lado con vanos lleva su cadena de cotas un renglón más afuera
            caja(segPts(a, b, bu, 4 / view.z).map { toS(it) }, m + mg + (if (vanosPorLado && f.vanos.any { it.lado == j }) 36 else 0) + (if (usaMano(f)) .3 * view.z else 0.0))
            for (e in (if (nuevas) labels else labelsAntes)) if (e.id == f.id && e.i == j) etiquetaCota(e) }
        fun todo(f: Forma, nuevas: Boolean) { for (j in 0 until segN(f)) lado(f, j, nuevas) }
        fun clave(f: Forma, j: Int): List<Any?> { val (a, b, bu) = segAB(f, j)
            return listOf(a.x, a.y, b.x, b.y, bu, thAt(f, j), f.refs.getOrNull(j), f.fixed.getOrNull(j)) }
        // cotas totales de un trazo cerrado (arriba y a la izquierda): cambian si cambian sus extremos o si un lado deja de cubrirlos
        fun firmaTotales(f: Forma): List<Any> { if (!f.closed) return emptyList(); val P = dense(f, .05); if (P.size < 3) return emptyList()
            val x0 = P.minOf { it.x }; val x1 = P.maxOf { it.x }; val y0 = P.minOf { it.y }; val y1 = P.maxOf { it.y }
            fun cubre(ancho: Boolean) = (0 until segN(f)).any { j -> val (a, b, bu) = segAB(f, j)
                bu == 0.0 && (if (ancho) abs(abs(b.x - a.x) - (x1 - x0)) < .01 && abs(b.y - a.y) < .01 else abs(abs(b.y - a.y) - (y1 - y0)) < .01 && abs(b.x - a.x) < .01) }
            return listOf(x0, x1, y0, y1, cubre(true), cubre(false), f.ths.maxOrNull() ?: 0.0, f.vanos.isNotEmpty()) }
        fun totales(f: Forma) { if (!f.closed) return; val P = dense(f, .05); if (P.size < 3) return
            val sep = 86.0 + (f.ths.maxOrNull() ?: 0.0) * view.z + (if (f.vanos.isNotEmpty()) 30 else 0)
            val A = toS(Pt(P.minOf { it.x }, P.minOf { it.y })); val B = toS(Pt(P.maxOf { it.x }, P.maxOf { it.y }))
            R.add(doubleArrayOf(A.x - 20, A.y - sep - 34, B.x + 20, A.y - sep + 14))
            R.add(doubleArrayOf(A.x - sep - 34, A.y - 20, A.x - sep + 14, B.y + 20)) }
        var hubo = false
        // el primer trazo quita el texto de «Dibuja un muro…» del centro: se repinta todo
        if (antes.isEmpty() && shapes.isNotEmpty()) R.add(doubleArrayOf(0.0, 0.0, W, H))
        for (f in shapes) {
            val a = previos[f.id]
            if (a == null) { todo(f, true); totales(f); hubo = true; continue }
            if (a == f) continue
            hubo = true
            if (firmaTotales(a) != firmaTotales(f)) { totales(f); totales(a) }
            if (a.closed != f.closed || a.cara != f.cara || (a.vanos != f.vanos && !vanosPorLado)) { todo(f, true); todo(a, false); continue }
            // M25: al arrastrar un vano solo cambia su lado y el hueco con su abatimiento (no todo el trazo)
            if (a.vanos != f.vanos) { for (v in a.vanos) if (v !in f.vanos) { if (v.lado < segN(a)) lado(a, v.lado, false); R.add(cajaVano(a, v)) }
                for (v in f.vanos) if (v !in a.vanos) { if (v.lado < segN(f)) lado(f, v.lado, true); R.add(cajaVano(f, v)) } }
            val ka = (0 until segN(a)).map { clave(a, it) }.toHashSet(); val kf = (0 until segN(f)).map { clave(f, it) }.toHashSet()
            for (j in 0 until segN(f)) if (clave(f, j) !in ka) lado(f, j, true)
            for (j in 0 until segN(a)) if (clave(a, j) !in kf) lado(a, j, false)
        }
        for (a in antes) if (shapes.none { it.id == a.id }) { todo(a, false); totales(a); hubo = true }
        if (!hubo) return emptyList()
        // cotas de otros lados que se movieron (al acomodarse para no encimarse con lo nuevo)
        // M25: sin el ancho (el pase sin pintar mide el texto distinto que la pantalla)
        fun claveE(e: Etiqueta) = if (vanosPorLado) listOf(e.cx, e.cy, e.ang, e.id, e.i) else listOf(e.cx, e.cy, e.ang, e.w)
        val ea = labelsAntes.map { claveE(it) }.toHashSet(); val en = labels.map { claveE(it) }.toHashSet()
        for (e in labels) if (claveE(e) !in ea) etiquetaCota(e)
        for (e in labelsAntes) if (claveE(e) !in en) etiquetaCota(e)
        // nombre y área de los cuartos que cambiaron (al partir un cuarto, su etiqueta se mueve)
        fun claveL(L: Local) = listOf(L.punto, L.area, L.nombre, L.altura, L.closets)
        val nuevos = locales(); val ka = localesAntes.map { claveL(it) }.toHashSet(); val kn = nuevos.map { claveL(it) }.toHashSet()
        fun etiqueta(w: Pt) { val q = toS(w); R.add(doubleArrayOf(q.x - 110, q.y - 60, q.x + 110, q.y + 60)) }
        for (L in nuevos) if (claveL(L) !in ka) etiqueta(L.punto)
        for (L in localesAntes) if (claveL(L) !in kn) etiqueta(L.punto)
        return unirCajas(R)
    }

    /**
     * Quita las cajas que caben en otra y, si quedan más de 12, junta las dos que menos área agregan. Las que se enciman
     * se dejan separadas: repintar dos veces lo mismo da los mismos píxeles, y juntarlas en una caja grande no.
     */
    private fun unirCajas(R0: List<DoubleArray>): List<DoubleArray> {
        fun area(a: DoubleArray) = (a[2] - a[0]) * (a[3] - a[1])
        fun dentro(a: DoubleArray, b: DoubleArray) = a[0] >= b[0] && a[1] >= b[1] && a[2] <= b[2] && a[3] <= b[3]
        fun union(a: DoubleArray, b: DoubleArray) = doubleArrayOf(minOf(a[0], b[0]), minOf(a[1], b[1]), maxOf(a[2], b[2]), maxOf(a[3], b[3]))
        val R = ArrayList<DoubleArray>()
        for (r in R0.sortedByDescending { area(it) }) if (R.none { dentro(r, it) }) R.add(r.copyOf())
        while (R.size > 12) {
            var bi = 0; var bj = 1; var mejor = Double.MAX_VALUE
            for (i in R.indices) for (j in i + 1 until R.size) { val d = area(union(R[i], R[j])) - area(R[i]) - area(R[j]); if (d < mejor) { mejor = d; bi = i; bj = j } }
            R[bi] = union(R[bi], R[bj]); R.removeAt(bj)
        }
        return R
    }

    /** Lo llama la interfaz en el siguiente cuadro tras alPedirPintar. */
    fun pintarPedido() {
        if (mode != "drag" && mode != "vano" && mode != "elem" && mode != "lado") return
        rapido = true
        val Z = if (zonasM25) zonasArrastre() else null
        porM25 = Z != null; ultimoParcial = Z != null; zonasUltimas = Z ?: emptyList(); zonaUltima = Z?.let { caja(it) }
        if (Z != null) pintarZonas(lienzo, Z) else pintar(lienzo)
        if (zonasM25) recordarPintado() else pintado = null
        rapido = false; rv = view.copy(); alPintar()
    }

    // ---------- M25 (2.16.1): arrastrar y elegir repintando solo lo que cambia ----------
    /**
     * M25: al arrastrar (vértice, vano, mueble) cada cuadro repinta solo donde estaba y donde está lo que se mueve, y
     * al elegir algo solo lo que se marca y lo que se desmarca, como M13 al soltar. Lo apaga la interfaz.
     */
    var zonasM25 = false
    /** El último pintado fue por zonas de M25 (para la marca del registro). */
    var porM25 = false; private set
    /** Lo que había en pantalla en el último pintado (copias), para saber qué cambió. */
    private var pintado: Pintado? = null
    private class Pintado(val formas: List<Forma>, val elems: List<Elemento>, val rapido: Boolean, val w: Double, val h: Double, val calco: Int,
        val guias: List<Pair<Pt, Pt>>, val iman: Pt?, val seleccion: List<DoubleArray>, val firma: List<Any?>, val tramos: List<EtiquetaTramo>)
    private fun recordarPintado() { pintado = Pintado(deepCopy(shapes), elems.toList(), rapido, W, H, System.identityHashCode(calco), guias, imanVertice, cajasSeleccion(), firmaSeleccion(), tramos.toList()) }
    /** Cotas de la cadena de vanos que cambiaron (no están en las etiquetas de lado). */
    private fun cajasTramos(antes: List<EtiquetaTramo>, R: MutableList<DoubleArray>) {
        fun k(t: EtiquetaTramo) = listOf(t.cx, t.cy, t.ang, t.id, t.vano, t.campo)
        val a = antes.map { k(it) }.toHashSet(); val n = tramos.map { k(it) }.toHashSet()
        fun caja(t: EtiquetaTramo) { val r = Math.hypot(t.w, t.h) / 2 + 8; R.add(doubleArrayOf(t.cx - r, t.cy - r, t.cx + r, t.cy + r)) }
        for (t in tramos) if (k(t) !in a) caja(t)
        for (t in antes) if (k(t) !in n) caja(t)
    }
    private fun caja(R: List<DoubleArray>) = doubleArrayOf(R.minOf { it[0] }, R.minOf { it[1] }, R.maxOf { it[2] }, R.maxOf { it[3] })
    private fun cajaVano(f: Forma, v: Vano): DoubleArray {
        val g = vanoGeo(f, v) ?: run { if (segN(f) == 0) return doubleArrayOf(0.0, 0.0, 0.0, 0.0)
            val (a, b, _) = segAB(f, v.lado.coerceIn(0, segN(f) - 1)); return cajaPts(listOf(a, b), 60.0) }
        val q = toS(g.p(g.centro, 0.0)); val r = (v.ancho + (f.ths.maxOrNull() ?: 0.0)) * view.z + 40
        return doubleArrayOf(q.x - r, q.y - r, q.x + r, q.y + r)
    }
    private fun cajaPts(P: List<Pt>, m: Double): DoubleArray { val S = P.map { toS(it) }
        return doubleArrayOf(S.minOf { it.x } - m, S.minOf { it.y } - m, S.maxOf { it.x } + m, S.maxOf { it.y } + m) }
    /** Cajas (dp) de las marcas de lo elegido: el trazo con su punteado, vértices, cotas y área; el mueble; el cuarto. */
    private fun cajasSeleccion(): List<DoubleArray> {
        val R = ArrayList<DoubleArray>()
        for (id in setOfNotNull(selId, ed?.id)) { val f = byId(id) ?: continue
            // con las cotas a la vista, elegir solo agrega el punteado, los vértices y la banda gris: una franja angosta
            val m = (f.ths.maxOrNull() ?: 0.0) * view.z + (if (prefs.cotas) 16 else 44)
            for (j in 0 until segN(f)) { val (a, b, bu) = segAB(f, j); R.add(cajaPts(segPts(a, b, bu, 4 / view.z), m + (if (!prefs.cotas && f.vanos.any { it.lado == j }) 36 else 0))) }
            if (f.closed && f.pts.size >= 3 && !prefs.cotas) { val sep = 86.0 + (f.ths.maxOrNull() ?: 0.0) * view.z + (if (f.vanos.isNotEmpty()) 30 else 0)
                val P = dense(f, .05); val A = toS(Pt(P.minOf { it.x }, P.minOf { it.y })); val B = toS(Pt(P.maxOf { it.x }, P.maxOf { it.y }))
                R.add(doubleArrayOf(A.x - 20, A.y - sep - 34, B.x + 20, A.y - sep + 14)); R.add(doubleArrayOf(A.x - sep - 34, A.y - 20, A.x - sep + 14, B.y + 20)) }
            if (!prefs.areas) for (L in locales()) if ((L.forma?.id ?: L.cuarto?.dueno) == id) { val q = toS(L.punto); R.add(doubleArrayOf(q.x - 110, q.y - 60, q.x + 110, q.y + 60)) }
            if (!prefs.cotas) for (e in labels) if (e.id == id) { val r = Math.hypot(e.w, e.h) / 2 + 6; R.add(doubleArrayOf(e.cx - r, e.cy - r, e.cx + r, e.cy + r)) }
        }
        selElemento()?.let { R.add(zonaElem(it)) }
        cuartoElegido()?.cuarto?.let { q -> val c = cajaPts(q.linea, 12.0); R.add(c)
            for (L in locales()) { val p = toS(L.punto); if (p.x >= c[0] && p.x <= c[2] && p.y >= c[1] && p.y <= c[3]) R.add(doubleArrayOf(p.x - 110, p.y - 60, p.x + 110, p.y + 60)) } }
        return R
    }
    /** Lo que se trazó de lado a lado (guías de Orto): franjas finas si son horizontales o verticales; null = toda la pantalla. */
    private fun cajasGuias(G: List<Pair<Pt, Pt>>): List<DoubleArray>? {
        val R = ArrayList<DoubleArray>()
        for ((A, u) in G) { val q = toS(A)
            when { abs(u.y) < 1e-9 -> R.add(doubleArrayOf(0.0, q.y - 6, W, q.y + 6)); abs(u.x) < 1e-9 -> R.add(doubleArrayOf(q.x - 6, 0.0, q.x + 6, H)); else -> return null }
            R.add(doubleArrayOf(q.x - 8, q.y - 8, q.x + 8, q.y + 8)) }
        return R
    }
    /** Si lo que cambió ocupa más que esto de la pantalla, se pinta todo (sale igual de caro y es más seguro). */
    private val M25_MAX = .55
    private fun acotar(R0: List<DoubleArray>): List<DoubleArray>? {
        val R = ArrayList<DoubleArray>()
        for (r in R0) { val q = doubleArrayOf(Js.max(r[0], 0.0), Js.max(r[1], 0.0), Js.min(r[2], W), Js.min(r[3], H)); if (q[2] > q[0] && q[3] > q[1]) R.add(q) }
        if (R.isEmpty()) return null
        val U = unirCajas(R)
        // el área real de la unión es menor que la suma; la suma basta para decidir
        if (U.sumOf { (it[2] - it[0]) * (it[3] - it[1]) } > M25_MAX * W * H) return null
        return U
    }
    /** Zonas de un cuadro del arrastre (dp) o null si hay que pintar todo. */
    private fun zonasArrastre(): List<DoubleArray>? {
        val P = pintado ?: return null
        // el primer cuadro del arrastre quita las cotas y áreas de lo no elegido: ese va completo
        if (!P.rapido || compat || rv != view || P.w != W || P.h != H || P.calco != System.identityHashCode(calco) || P.firma != firmaSeleccion()) return null
        val R = ArrayList<DoubleArray>()
        R.addAll(zonasCambiadas(P.formas, recalcular = false, vanosPorLado = true)); cajasTramos(P.tramos, R)
        val ea = P.elems.associateBy { it.id }; val en = elems.associateBy { it.id }
        for (e in elems) { val a = ea[e.id]; if (a != e) { R.add(zonaElem(e)); if (a != null) R.add(zonaElem(a)) } }
        for (a in P.elems) if (a.id !in en) R.add(zonaElem(a))
        R.addAll(cajasGuias(P.guias) ?: return null); R.addAll(cajasGuias(guias) ?: return null)
        for (q in listOfNotNull(P.iman, imanVertice)) { val s = toS(q); R.add(doubleArrayOf(s.x - 26, s.y - 26, s.x + 26, s.y + 26)) }
        // las marcas de lo elegido se mueven con los lados que cambiaron (ya incluidos); las demás quedan igual
        if (R.isEmpty()) return null
        return acotar(R)
    }
    /** R3: al tocar, si solo cambió lo elegido (mismo dibujo, misma vista), solo se repintan sus marcas. */
    /** Por qué el último toque no fue por zonas (para el registro y las pruebas). */
    var motivoM25 = ""; private set
    private fun zonasEleccion(firma: List<Any?>): List<DoubleArray>? {
        fun no(m: String): List<DoubleArray>? { motivoM25 = m; return null }
        val P = pintado ?: return no("sin pintado previo")
        if (P.rapido || compat || rv != view || P.w != W || P.h != H || P.calco != System.identityHashCode(calco)) return no("cambió la vista")
        // colocar, cotas y áreas cambian todo el plano
        if (P.firma.size != firma.size || P.firma.subList(9, P.firma.size) != firma.subList(9, firma.size)) return no("colocar, cotas o áreas")
        if (P.guias.isNotEmpty() || guias.isNotEmpty() || P.iman != null || imanVertice != null) return no("guías")
        if (P.formas != shapes) return no("cambiaron los trazos")
        if (P.elems != elems) return no("cambiaron los elementos")
        motivoM25 = "más de la mitad de la pantalla"
        val R = ArrayList<DoubleArray>(); R.addAll(P.seleccion)
        if (!prefs.cotas) {
            // con las cotas ocultas, las del trazo elegido aparecen y las del que se suelta se van (solo esas)
            val viejos = setOfNotNull(P.firma[0], P.firma[6]); val previas = labels
            pintarTodo(Grabador(false), 1.0)
            val nuevos = setOfNotNull(selId, ed?.id)
            fun cota(cx: Double, cy: Double, w: Double, h: Double) { val r = Math.hypot(w, h) / 2 + 8; R.add(doubleArrayOf(cx - r, cy - r, cx + r, cy + r)) }
            for (e in previas) if (e.id in viejos) cota(e.cx, e.cy, e.w, e.h)
            for (e in labels) if (e.id in nuevos) cota(e.cx, e.cy, e.w, e.h)
            for (t in P.tramos) if (t.id in viejos) cota(t.cx, t.cy, t.w, t.h)
            for (t in tramos) if (t.id in nuevos) cota(t.cx, t.cy, t.w, t.h)
        }
        R.addAll(cajasSeleccion())
        return acotar(R)
    }

    // ---------- entrada ----------
    private val ptrs = LinkedHashMap<Int, Pt>()
    var mode: String? = null; private set
    var stroke: MutableList<Muestra>? = null; private set
    private var toqueDedo: Pt? = null
    private var penP = false; private var last: Pt? = null; private var pinchD = 0.0; private var pinchM = Pt(0.0, 0.0); private var pinchV = Vista()
    private var dragAntes: List<Double> = emptyList()
    private var dragI = -1; private var downAt: Pt? = null; private var erased = false
    private var vanoMovido = false
    private var elemMovido = false; private var elemAntes: Elemento? = null
    val punteros: Int get() = ptrs.size

    fun hitLabel(x: Double, y: Double): Etiqueta? {
        for (k in labels.indices.reversed()) {
            val L = labels[k]; val dx = x - L.cx; val dy = y - L.cy
            val lx = dx * cos(-L.ang) - dy * sin(-L.ang); val ly = dx * sin(-L.ang) + dy * cos(-L.ang)
            if (abs(lx) < L.w / 2 && abs(ly) < L.h / 2) return L
        }
        return null
    }

    fun hitShape(x: Double, y: Double): Forma? {
        val w = toW(Pt(x, y)); val tol = 16 / view.z; var best: Forma? = null; var bd = tol
        for (s in shapes) for (j in 0 until segN(s)) { val d = distBanda(s, j, w); if (d < bd) { bd = d; best = s } }
        return best
    }

    /** Distancia de w a la banda del muro del lado j (en compat: a la línea menos medio grosor, como la web). */
    fun distBanda(s: Forma, j: Int, w: Pt): Double {
        val r = nearOnSeg(s, j, w)
        if (compat) return r.d - thAt(s, j) / 2
        val (mas, menos) = alcance(s, j)
        if (mas == 0.0 && menos == 0.0) return r.d
        // distancia con signo a la línea (positiva hacia la normal izquierda)
        val (a, b, bu) = segAB(s, j)
        val dir = if (bu == 0.0) Pt(b.x - a.x, b.y - a.y) else { val k = arcInfo(a, b, bu); val g = k.a0 + k.sw * r.t; val sg = Js.sign(k.sw); Pt(-sin(g) * sg, cos(g) * sg) }
        val sd = (w.x - r.p.x) * -dir.y + (w.y - r.p.y) * dir.x
        val sdn = sd / Js.hypot(dir.x, dir.y).let { if (it == 0.0) 1.0 else it }
        val perp = abs(sdn); val along = Math.sqrt(Js.max(0.0, r.d * r.d - perp * perp))
        val fuera = if (sdn >= 0) Js.max(0.0, sdn - mas) else Js.max(0.0, -sdn - menos)
        // adentro de la banda: negativo (como la web), para que gane el muro en el que se está más metido
        if (fuera == 0.0 && along < 1e-12) return -Js.min(mas - sdn, menos + sdn)
        return Js.hypot(along, fuera)
    }

    /** El trazo y el lado más cercanos a un punto de pantalla. */
    fun hitLado(x: Double, y: Double): Pair<Forma, Int>? {
        val w = toW(Pt(x, y)); val tol = 16 / view.z; var best: Pair<Forma, Int>? = null; var bd = tol
        for (s in shapes) for (j in 0 until segN(s)) { val d = distBanda(s, j, w); if (d < bd) { bd = d; best = s to j } }
        return best
    }

    private fun inkTo(q: Muestra) { val st = stroke ?: return; val a = st[st.size - 1]; st.add(q); alTinta(a, q); if (ejeGuia && guiaEnVivo && !compat) guiaEn(q.x, q.y) }

    // ---------- 2.9: eje guía al trazar ----------
    /** x y y (px de pantalla, ordenados) de los vértices al empezar el trazo; la vista no cambia mientras se traza. */
    private var guiaXs = DoubleArray(0); private var guiaYs = DoubleArray(0)
    /** Guías mostradas ahora (px de pantalla). */
    var guiaX: Double? = null; private set
    var guiaY: Double? = null; private set
    /** Los vértices (px de pantalla, sin ordenar, en pares) de donde salen las guías: para marcar con cuál se alinea. */
    private var vertX = DoubleArray(0); private var vertY = DoubleArray(0)
    /** M21: el vértice de la guía vertical y el de la horizontal que se ven ahora, y la punta del lápiz al cambiar. */
    var guiaRefV: Pt? = null; private set
    var guiaRefH: Pt? = null; private set
    var guiaPunta: Pt = Pt(0.0, 0.0); private set
    private fun prepararGuias(inicio: Pt) {
        var n = 1; for (sh in shapes) n += sh.pts.size
        val xs = DoubleArray(n); val ys = DoubleArray(n); var j = 0
        for (sh in shapes) for (v in sh.pts) { val qx = v.x * view.z + view.x; val qy = v.y * view.z + view.y
            if (qx < -50 || qy < -50 || qx > W + 50 || qy > H + 50) continue
            xs[j] = qx; ys[j] = qy; j++ }
        // el punto donde empezó el trazo también guía (para cerrar a escuadra o trazar recto desde ahí)
        xs[j] = inicio.x; ys[j] = inicio.y; j++
        vertX = xs.copyOf(j); vertY = ys.copyOf(j)
        guiaXs = vertX.copyOf().also { it.sort() }; guiaYs = vertY.copyOf().also { it.sort() }
        guiaX = null; guiaY = null
    }
    /** El valor de [a] (ordenado) más cercano a v, si está a menos de [tol]. Búsqueda binaria: sin costo por punto. */
    private fun cercano(a: DoubleArray, v: Double, tol: Double): Double? {
        if (a.isEmpty()) return null
        var lo = 0; var hi = a.size - 1
        while (lo < hi) { val m = (lo + hi) ushr 1; if (a[m] < v) lo = m + 1 else hi = m }
        var mejor = Double.NaN; var md = tol
        if (lo - 1 >= 0) { val d = abs(a[lo - 1] - v); if (d < md) { md = d; mejor = a[lo - 1] } }
        run { val d = abs(a[lo] - v); if (d < md) { md = d; mejor = a[lo] } }
        return if (mejor.isNaN()) null else mejor
    }
    /** Con histéresis: entra a 8 px y sale a 14 px, para que la guía no parpadee con el temblor de la mano. */
    private fun guiaEn(x: Double, y: Double) {
        val st = stroke ?: return
        val d0 = st[0]; if (abs(x - d0.x) < 24 && abs(y - d0.y) < 24) { if (guiaX != null || guiaY != null) { guiaX = null; guiaY = null; alGuia(null, null) }; return }
        val gx = guiaX?.takeIf { abs(it - x) < 14 } ?: cercano(guiaXs, x, 8.0)
        val gy = guiaY?.takeIf { abs(it - y) < 14 } ?: cercano(guiaYs, y, 8.0)
        if (gx != guiaX || gy != guiaY) { guiaX = gx; guiaY = gy
            // solo al cambiar (no por punto): de qué vértice sale cada guía, el más cercano a la punta
            guiaRefV = gx?.let { v -> refDe(vertX, vertY, v, y)?.let { Pt(v, it) } }
            guiaRefH = gy?.let { v -> refDe(vertY, vertX, v, x)?.let { Pt(it, v) } }
            guiaPunta = Pt(x, y); alGuia(gx, gy) }
    }
    private fun refDe(a: DoubleArray, b: DoubleArray, v: Double, cerca: Double): Double? {
        var mejor = Double.NaN; var md = Double.MAX_VALUE
        for (i in a.indices) if (abs(a[i] - v) < 1e-9) { val d = abs(b[i] - cerca); if (d < md) { md = d; mejor = b[i] } }
        return if (mejor.isNaN()) null else mejor
    }
    private fun quitarGuias() { if (guiaX != null || guiaY != null) { guiaX = null; guiaY = null; alGuia(null, null) }; guiaXs = DoubleArray(0); guiaYs = DoubleArray(0) }

    /**
     * Al soltar, cada vértice del trazo reconocido que quedó a menos de 10 px de la línea de un vértice existente se
     * pega a ella; los lados rectos verticales u horizontales que salen de él se mueven juntos para no torcerse.
     */
    fun alinearConGuias(sh: Reconocido): Boolean {
        val tol = 10 / view.z
        var nv = 0; for (o in shapes) nv += o.pts.size
        if (nv == 0) return false
        val ax = DoubleArray(nv); val ay = DoubleArray(nv); var j = 0
        for (o in shapes) for (v in o.pts) { ax[j] = v.x; ay[j] = v.y; j++ }
        ax.sort(); ay.sort(); var movio = false
        val n = sh.pts.size
        fun lado(i: Int, j: Int): Boolean { // ¿i y j vecinos por un lado recto?
            val k = if ((i + 1) % n == j) i else if ((j + 1) % n == i) j else return false
            if (!sh.closed && k == n - 1) return false
            return Js.o0(sh.bulge.getOrNull(k)) == 0.0 }
        for (eje in 0..1) {
            val hecho = BooleanArray(n)
            for (i in 0 until n) { if (hecho[i]) continue
                val v = if (eje == 0) sh.pts[i].x else sh.pts[i].y
                val g = cercano(if (eje == 0) ax else ay, v, tol) ?: continue
                val d = g - v; if (abs(d) < 1e-9) { hecho[i] = true; continue }
                // el grupo: los vecinos por lados verticales (eje x) u horizontales (eje y) se mueven juntos
                val grupo = arrayListOf(i); hecho[i] = true; var c = 0
                while (c < grupo.size) { val a = grupo[c++]
                    for (b in listOf((a + 1) % n, (a - 1 + n) % n)) { if (hecho[b] || !lado(a, b)) continue
                        val va = if (eje == 0) sh.pts[a].x else sh.pts[a].y; val vb = if (eje == 0) sh.pts[b].x else sh.pts[b].y
                        if (abs(va - vb) < 1e-9) { hecho[b] = true; grupo.add(b) } } }
                for (k in grupo) { val p0 = sh.pts[k]; sh.pts[k] = if (eje == 0) Pt(p0.x + d, p0.y) else Pt(p0.x, p0.y + d) }
                movio = true
            }
        }
        return movio
    }

    private var toqueBorrador: Triple<Long, Pt, Int>? = null
    private var borradorLejos = false
    /** 2.14: último punto donde pasó la goma; entre él y el nuevo se borra todo el camino (antes solo en cada punto). */
    private var ultGoma: Pt? = null
    /** 2.14: diagnóstico de la goma: puntos del gesto y distancia (px) al trazo más cercano cuando no tocó nada. */
    private var gomaPuntos = 0; private var gomaMinPx = Double.MAX_VALUE
    /** Un gesto de goma terminó sin borrar: (puntos, px al trazo más cercano). Para el registro. */
    var alGomaVacia: (Int, Double) -> Unit = { _, _ -> }

    fun erase(p: Pt) {
        if (!compat) { borrarParte(p); return }
        val s = hitShape(p.x, p.y) ?: return
        if (!erased) { commit(); erased = true }
        shapes = shapes.filter { it !== s }.toMutableList(); if (selId == s.id) selId = null; changed()
    }

    /**
     * 2.6 recorte (como TRIM de AutoCAD, con la goma): si el gesto empieza sobre una punta que se pasa de otro trazo
     * («colita»), en todo ese gesto la goma solo quita colitas, y nunca el muro que cruzan. null = el gesto aún no tocó
     * nada; true = recorta; false = borrar por partes como siempre.
     */
    private var gomaRecorta: Boolean? = null
    private var consejoRecorte = false
    var recortesGesto = 0; private set

    /** Borrar por partes (§6.2): quita el pedazo del lado tocado entre los cruces más cercanos. */
    private fun borrarParte(p: Pt) {
        val w = toW(p); gomaPuntos++
        if (prefs.modoGoma == "recortar") gomaRecorta = true
        val hit = (if (gomaRecorta == true) hitColita(p.x, p.y) else hitLado(p.x, p.y))
        if (hit == null) { if (!erased) { val d = distanciaTrazoPx(w); if (d < gomaMinPx) gomaMinPx = d }; return }
        val (s, j) = hit
        if (prefs.modoGoma == "completo" || s.libre) {
            if (!erased) { commit(); erased = true }
            conVanos { shapes.remove(s) }
            if (selId == s.id) selId = null
            changed(); return
        }
        if (gomaRecorta == null) gomaRecorta = esColita(s, j, w)
        if (!erased) { commit(); erased = true }
        conVanos {
            val piezas = recortar(s, j, w, shapes) { nextId++ }
            val k = shapes.indexOf(s); shapes.removeAt(k); shapes.addAll(k, piezas)
            // al recortar una L (las dos puntas pasadas), los dos trazos que ahora se tocan punta con punta se sueldan:
            // la esquina queda limpia, como un trazo de dos lados
            // (weld busca en shapes: la pieza se saca antes para que no se suelde consigo misma)
            if (gomaRecorta == true) for (q in piezas) { val i = shapes.indexOf(q); if (i < 0) continue
                shapes.removeAt(i); val u = weld(q); shapes.add(Js.min(i.toDouble(), shapes.size.toDouble()).toInt(), u) }
        }
        if (gomaRecorta == true) { recortesGesto++
            if (!consejoRecorte) { consejoRecorte = true; alAviso("Recorte: la goma quita solo la punta que se pasa, el muro se queda") } }
        if (selId == s.id) selId = null
        changed()
    }

    /** Distancia en px de pantalla al lado más cercano (solo para el diagnóstico de la goma). */
    private fun distanciaTrazoPx(w: Pt): Double {
        var bd = Double.MAX_VALUE
        for (s in shapes) for (j in 0 until segN(s)) { val d = distBanda(s, j, w); if (d < bd) bd = d }
        return bd * view.z
    }

    /** El lado más cercano (como [hitLado]) que sea una colita: una punta suelta que se pasa de otro trazo. */
    private fun hitColita(x: Double, y: Double): Pair<Forma, Int>? {
        val w = toW(Pt(x, y)); val tol = 16 / view.z; var best: Pair<Forma, Int>? = null; var bd = tol
        for (s in shapes) { if (s.closed) continue
            for (j in listOf(0, segN(s) - 1).distinct()) { val d = distBanda(s, j, w); if (d < bd && esColita(s, j, w)) { bd = d; best = s to j } } }
        return best
    }

    /**
     * ¿El pedazo del lado j de s que toca w es una colita? Llega a una punta del trazo abierto que no toca nada, y su
     * otro extremo es un cruce o una unión con otro trazo. Un trazo suelto entero, o un pedazo entre dos cruces, no lo es.
     */
    fun esColita(s: Forma, j: Int, w: Pt): Boolean {
        if (s.closed) return false
        val m = segN(s)
        val (t0, t1) = tramo(s, j, w, shapes)
        val inicio = j == 0 && t0 <= 0.0
        val fin = j == m - 1 && t1 >= 1.0
        if (inicio == fin) return false
        val E = if (inicio) s.pts[0] else s.pts[s.pts.size - 1]
        if (tocaOtro(s, E)) return false
        return if (inicio) t1 < 1.0 || tocaOtro(s, s.pts[1]) else t0 > 0.0 || tocaOtro(s, s.pts[j])
    }

    /** ¿P está sobre otro trazo (en un vértice o dentro de un lado)? */
    private fun tocaOtro(s: Forma, P: Pt): Boolean {
        for (h in shapes) { if (h === s) continue
            if (h.pts.any { D(it, P) < 1e-4 }) return true
            for (k in 0 until segN(h)) if (nearOnSeg(h, k, P).d < 1e-4) return true }
        return false
    }

    /** Doble toque con el borrador: borra el trazo completo (deshace el pedazo del primer toque). */
    private fun dobleToqueBorrador(p: Pt): Boolean {
        val t = ahora(); val prev = toqueBorrador
        if (prev != null && t - prev.first < 400 && D(prev.second, p) < 24 && undoS.isNotEmpty()) {
            toqueBorrador = null
            restaurar(undoS[undoS.size - 1])
            val s = hitShape(p.x, p.y)
            if (s != null) { shapes = shapes.filter { it !== s }.toMutableList(); if (selId == s.id) selId = null }
            erased = true; changed(); return true
        }
        toqueBorrador = Triple(t, p, 0); return false
    }

    /** pointerdown. tipo: "pen", "touch" o "mouse"; boton: 0 principal, 1 central, 2 secundario. */
    fun down(id: Int, x: Double, y: Double, tipo: String, boton: Int = 0, presion: Double = .5) {
        val p = Pt(x, y); val touch = tipo == "touch"
        if (touch && mode == "draw" && penP) return
        if (popVisible) { popVisible = false; alUi(); if (tool != "erase") return }
        ptrs[id] = p
        // 2.16: toque con varios dedos (dos = deshacer, tres = rehacer): se cuenta desde el primer dedo
        if (touch && !compat) { if (ptrs.size == 1) { dedosMax = 1; dedosDesde = reloj(); dedosVista = view.copy() } else dedosMax = Js.max(dedosMax.toDouble(), ptrs.size.toDouble()).toInt() }
        if (ptrs.size >= 3 && touch && !compat) { toqueDedo = null; mode = "multi"; return }
        if (ptrs.size == 2 && touch) {
            toqueDedo = null
            if (mode == "draw") { stroke = null; quitarGuias(); alCancelarTinta(); alPintar() }
            mode = "pinch"; val (a, b) = ptrs.values.toList()
            pinchD = D(a, b); pinchM = Pt((a.x + b.x) / 2, (a.y + b.y) / 2); pinchV = view.copy(); return
        }
        // 2.4: con el dedo (aunque no dibuje) se agarra el vértice del trazo elegido; sin moverse es elegirlo
        if (!compat && touch && boton == 0 && ptrs.size == 1 && tool != "erase" && colocando == null && ed == null) sel()?.let { s0 ->
            val w = toW(p); val vi = verticeCerca(s0, w, 22 / view.z)
            if (vi >= 0) { mode = "vert"; dragI = vi; downAt = p; return } }
        if (tool == "pan" || boton == 1 || boton == 2 || (touch && !prefs.finger)) {
            mode = "pan"; last = p
            // con el dedo, un toque sin arrastrar abre la cota tocada o elige el trazo (al levantar)
            toqueDedo = if (!compat && touch && boton == 0 && ptrs.size == 1) p else null
            return
        }
        if (tool == "erase") {
            mode = "erase"; erased = false; downAt = p; borradorLejos = false; gomaRecorta = null; recortesGesto = 0
            ultGoma = p; gomaPuntos = 0; gomaMinPx = Double.MAX_VALUE
            if (!compat && dobleToqueBorrador(p)) return
            erase(p); return
        }
        if (!compat && colocando == null) hitTramo(p.x, p.y)?.let { mode = null; abrirTramo(it); return }
        val L = if (colocando == null) hitLabel(p.x, p.y) else null; if (L != null) { mode = null; openPad(L.id, L.i); return }
        if (ed != null) closePad(true)
        selElemento()?.let { el -> if (!compat && hitElem(p.x, p.y)?.id == el.id) { mode = "elem"; downAt = p; elemMovido = false; elemAntes = el; return } }
        val s = sel()
        val sv = selVano
        if (s != null && sv != null) { val hv = hitVano(p.x, p.y); if (hv != null && hv.first === s && hv.second == sv) { mode = "vano"; downAt = p; vanoMovido = false; return } }
        vertPendiente = -1
        // 2.18: con «Solo este muro», arrastrar el lado elegido lo mueve entero (lejos de sus vértices)
        if (!compat && s != null && sv == null && selPunto == null) selLado?.takeIf { it < segN(s) && Js.o0(s.bulge.getOrNull(it)) == 0.0 }?.let { j ->
            val w = toW(p); if (verticeCerca(s, w, 16 / view.z) < 0 && nearOnSeg(s, j, w).d < thAt(s, j) / 2 + 14 / view.z) { empezarLado(s, j, p); return } }
        if (s != null) { val w = toW(p); val vi = verticeCerca(s, w, 16 / view.z); if (vi >= 0) {
            // sin moverse es elegir el punto; al arrastrar más de 7 px empieza a mover el vértice
            if (compat) { commit(); mode = "drag"; dragI = vi; dragAntes = (0 until segN(s)).map { segLen(s, it) }; return }
            // 2.4: con el lápiz, salvo «Siempre», se dibuja: el vértice solo se agarra dejando el lápiz quieto (o nunca)
            if (tipo != "pen" || lapizVertices == "siempre") { mode = "vert"; dragI = vi; downAt = p; return }
            vertPendiente = vi; vertDesde = reloj()
        } }
        mode = "draw"; penP = tipo == "pen"; downAt = p
        stroke = mutableListOf(Muestra(p.x, p.y, if (penP) Js.o0(presion).let { if (it == 0.0) .5 else it } else .5))
        if (ejeGuia && guiaEnVivo && !compat) prepararGuias(p)
    }

    /** pointermove (o pointerrawupdate) con sus muestras agrupadas, en orden. */
    fun move(id: Int, x: Double, y: Double, presion: Double = .5, muestras: List<Muestra> = emptyList()) {
        if (!ptrs.containsKey(id)) return; val p = Pt(x, y); ptrs[id] = p
        when (mode) {
            "draw" -> if (stroke != null) {
                if (vertPendiente >= 0) {
                    if (D(p, downAt!!) > 7) vertPendiente = -1
                    else if (lapizVertices == "mantener" && reloj() - vertDesde >= MANTENER_NS) {
                        // el lápiz se quedó quieto sobre el vértice: se agarra y el punto que se pintó se borra
                        stroke = null; quitarGuias(); alCancelarTinta(); mode = "vert"; dragI = vertPendiente; vertPendiente = -1
                        alAviso("Vértice agarrado: arrástralo"); render(); return
                    }
                }
                for (q in (if (muestras.isNotEmpty()) muestras else listOf(Muestra(x, y, presion))))
                inkTo(Muestra(q.x, q.y, if (penP) (if (q.p == 0.0 || q.p.isNaN()) .5 else q.p) else .5)) }
            "pan" -> { val l = last!!; view.x += p.x - l.x; view.y += p.y - l.y; last = p; alGesto() }
            "pinch" -> if (ptrs.size >= 2) {
                val (a, b) = ptrs.values.toList(); val d = D(a, b); val m = Pt((a.x + b.x) / 2, (a.y + b.y) / 2)
                val k = Js.min(Js.max(pinchV.z * d / pinchD, 3.0), 2000.0) / pinchV.z
                view.z = pinchV.z * k; view.x = m.x - (pinchM.x - pinchV.x) * k; view.y = m.y - (pinchM.y - pinchV.y) * k; alGesto()
            }
            "vert" -> if (D(p, downAt ?: p) >= 7) { val s = sel(); if (s != null) { commit(); mode = "drag"; selPunto = null; dragAntes = (0 until segN(s)).map { segLen(s, it) }; s.pts[dragI] = ortoVertice(s, dragI, toW(p))
                if (!compat) { imanVertice = puntoParaSoldar(s, dragI, s.pts[dragI]); imanVertice?.let { s.pts[dragI] = it } }
                follow(setOf(s.id)); pintarArrastre() } }
            "vano" -> if (vanoMovido || D(p, downAt ?: p) >= 7) { val s = sel(); val k = selVano
                if (s != null && k != null && k < s.vanos.size) { val v = s.vanos[k]; val g = vanoGeo(s, v)
                    if (g != null) { if (!vanoMovido) { commit(); vanoMovido = true }
                        val w = toW(p); val al = (w.x - g.a.x) * g.u.x + (w.y - g.a.y) * g.u.y
                        s.vanos[k] = v.copy(d = Js.min(Js.max(al, v.ancho / 2), g.largo - v.ancho / 2)); pintarArrastre() } } }
            "elem" -> if (elemMovido || D(p, downAt ?: p) >= 7) { val a = elemAntes; val k = elems.indexOfFirst { it.id == a?.id }
                if (a != null && k >= 0) { if (!elemMovido) { commit(); elemMovido = true }
                    val w0 = toW(downAt!!); val w = toW(p); elems[k] = a.movido(w.x - w0.x, w.y - w0.y); pintarArrastre() } }
            "lado" -> arrastrarLado(p)
            "drag" -> { val s = sel(); if (s != null) { s.pts[dragI] = ortoVertice(s, dragI, toW(p))
                if (!compat) { imanVertice = puntoParaSoldar(s, dragI, s.pts[dragI]); imanVertice?.let { s.pts[dragI] = it } }
                follow(setOf(s.id)); if (compat) render() else pintarArrastre() } }
            "erase" -> if (compat) erase(p) else {
                // un toque con temblor no borra de más: hay que arrastrar al menos 8 px
                if (!borradorLejos && D(p, downAt ?: p) >= 8) borradorLejos = true
                if (borradorLejos) {
                    // 2.14: todo el camino desde el punto anterior, cada 6 px: un trazo rápido ya no salta por encima de una línea
                    val a = ultGoma ?: p; val d = D(a, p); val n = Js.max(1.0, Math.ceil(d / 6)).toInt()
                    for (i in 1..n) { val t = i.toDouble() / n; erase(Pt(a.x + (p.x - a.x) * t, a.y + (p.y - a.y) * t)) }
                    ultGoma = p
                }
            }
        }
    }

    /** pointerup / pointercancel. */
    private var dedosMax = 0; private var dedosDesde = 0L; private var dedosVista = Vista(0.0, 0.0, 1.0)
    /** 2.16: el último dedo de un toque rápido con 2 o 3 dedos, casi sin mover el plano: deshacer o rehacer. */
    private fun toqueVariosDedos(): Boolean {
        val n = dedosMax; dedosMax = 0
        if (n < 2 || !prefs.gestos || reloj() - dedosDesde > 320_000_000L) return false
        if (abs(view.z / dedosVista.z - 1) > .06 || Js.hypot(view.x - dedosVista.x, view.y - dedosVista.y) > 24) return false
        view.x = dedosVista.x; view.y = dedosVista.y; view.z = dedosVista.z
        if (n == 2) { if (undoS.isEmpty()) { alAviso("Nada que deshacer"); render(); return true }; deshacer(); alAviso("Deshacer") }
        else { if (redoS.isEmpty()) { alAviso("Nada que rehacer"); render(); return true }; rehacer(); alAviso("Rehacer") }
        return true
    }

    fun up(id: Int) {
        if (!ptrs.containsKey(id)) return; ptrs.remove(id)
        if (ptrs.isEmpty() && dedosMax >= 2 && !compat && toqueVariosDedos()) { mode = null; toqueDedo = null; return }
        val st = stroke
        if (mode == "draw" && st != null) quitarGuias()
        if (mode == "drag") { guias = emptyList(); imanVertice = null }
        if (mode == "draw" && st != null) {
            val d0 = downAt!!
            val moved = st.fold(0.0) { m, q -> Js.max(m, D(Pt(q.x, q.y), d0)) }
            if (!compat && colocando in Elemento.LINEALES && moved >= 7) { stroke = null; mode = null; ponerLineal(colocando!!, st); return }
            if (moved < 7 && !compat && vertPendiente >= 0) {
                // un toque del lápiz sobre un vértice lo elige, como antes
                selPunto = if (selPunto == vertPendiente) null else vertPendiente; selLado = null; vertPendiente = -1
                stroke = null; ui(); render(); mode = null; return }
            vertPendiente = -1
            if (moved < 7) {
                if (compat) { val s = hitShape(d0.x, d0.y); selId = if (s != null && s.id != selId) s.id else null }
                else elegirConToque(d0)
                stroke = null; ui(); render(); mode = null; return }
            val sh = recognize(st, view, prefs, mejorado = !compat, formas = !compat && prefs.formas); stroke = null
            if (sh != null && ejeGuia && !compat && alinearConGuias(sh)) alPegarGuia()
            if (sh != null) { commit(); val f = soltar(sh); if (!compat) guardarCrudo(f, st); selId = null; zonaCambio = if (compat) null else zonaCambiada(undoS[undoS.size - 1]); zonaPendiente = zonaCambio; changed() } else render()
        } else if (mode == "drag") { if (!compat) soltarVertice(); changed() }
        else if (mode == "erase" && !compat && !erased) alGomaVacia(gomaPuntos, gomaMinPx)
        else if (mode == "vano") { if (vanoMovido) changed() else { selVano = null; ui(); render() } }
        else if (mode == "elem") { if (elemMovido) changed() else { selElem = null; ui(); render() } }
        else if (mode == "lado") { ladoBase = null; if (ladoMovido) changed() else { downAt?.let { elegirConToque(it) }; ui(); render() } }
        else if (mode == "vert") { selPunto = if (selPunto == dragI) null else dragI; selLado = null; ui(); render() }
        else if (mode == "pan" && toqueDedo != null && ptrs.isEmpty() && D(toqueDedo!!, last ?: toqueDedo!!) < 8) {
            val q = toqueDedo!!; toqueDedo = null; mode = null
            if (!compat && colocando == null) hitTramo(q.x, q.y)?.let { abrirTramo(it); return }
            val L = if (colocando == null) hitLabel(q.x, q.y) else null
            if (L != null) { openPad(L.id, L.i); return }
            if (ed != null) closePad(true)
            elegirConToque(q)
            ui(); render(); return
        }
        else if (mode == "pan" || mode == "pinch") { if (ptrs.isEmpty()) render() }
        if (ptrs.isEmpty()) mode = null else if (mode == "pinch" && ptrs.size == 1) { mode = "pan"; last = ptrs.values.first() }
    }

    /**
     * pointercancel de verdad (Android canceló el gesto: palma, otra ventana, FLAG_CANCELED). A diferencia de up(),
     * no confirma nada que no haya pasado ya: el trazo en curso se tira sin reconocerse, un toque no abre cotas ni
     * elige, y un punto o una puerta sin mover no cambian la selección. Lo que ya se movió (vértice, vano, mueble,
     * lo que borró la goma) queda como está, con su deshacer.
     */
    fun cancelar(id: Int) {
        if (!ptrs.containsKey(id)) return
        when (mode) {
            "draw" -> { ptrs.remove(id); stroke = null; quitarGuias(); if (ptrs.isEmpty()) mode = null; alCancelarTinta(); render(); return }
            "vert" -> { ptrs.remove(id); if (ptrs.isEmpty()) mode = null; render(); return }
            "vano" -> if (!vanoMovido) { ptrs.remove(id); if (ptrs.isEmpty()) mode = null; render(); return }
            "elem" -> if (!elemMovido) { ptrs.remove(id); if (ptrs.isEmpty()) mode = null; render(); return }
            "pan" -> toqueDedo = null
        }
        up(id)
    }

    /** Hace [op] (que parte, suelda o quita lados) y vuelve a poner las puertas y ventanas donde estaban. */
    private inline fun conVanos(op: () -> Unit) {
        val antes = if (compat) emptyList() else vanosEnMundo(shapes)
        op(); reubicarVanos(antes, shapes)
    }

    /** Un toque (lápiz o dedo) sin arrastrar: elige una puerta o ventana, un trazo, o cambia o suelta la selección. */
    private fun elegirConToque(q: Pt) {
        colocando?.let { c -> if (c.startsWith("paralelo:")) { elegirParalelo(q, c); return } }
        colocando?.let { c -> if (c.startsWith("vano:")) { ponerVanoEn(q, c.substringAfter(':')); return } }
        colocando?.let { c -> if (c.startsWith("medida:")) { porMedidas(toW(q), c.substringAfter(':')); return } }
        colocando?.let { c -> if (c !in Elemento.LINEALES) { colocar(c, toW(q)); return } else { alAviso(avisoTrazar(c)); return } }
        val he = hitElem(q.x, q.y)
        if (he != null) { if (selElem == he.id) selElem = null else { selId = null; selElem = he.id }; return }
        if (selElem != null) { selElem = null; return }
        val hv = hitVano(q.x, q.y)
        if (hv != null) {
            val (s, k) = hv
            if (selId == s.id && selVano == k) selVano = null
            else { selId = s.id; selVano = k; selLado = null; selPunto = null; ladoTocado = s.vanos[k].lado; toqueW = toW(q) }
            return
        }
        val s = hitShape(q.x, q.y)
        val antes = selCuarto; selCuarto = null
        if (s == null) {
            selId = null
            if (!compat) localEn(toW(q))?.let { L -> if (antes == null || !dentroDe(antes, L.cuarto!!.linea)) { selCuarto = L.cuarto!!.centro; selElem = null } }
            return
        }
        if (s.id != selId) {
            selId = s.id; ladoTocado = ladoCercano(s, q.x, q.y); toqueW = toW(q)
            if (!consejoSel) { consejoSel = true; alAviso("Toca un punto para elegirlo o borrarlo · «Solo este muro» cambia un solo lado") }
            return
        }
        // otro toque al trazo elegido: con "solo este muro" cambia de lado; si no, suelta la selección
        val j = ladoCercano(s, q.x, q.y); ladoTocado = j; toqueW = toW(q)
        if (selVano != null) selVano = null
        else if (selPunto != null) selPunto = null
        else if (selLado != null && selLado != j) selLado = j
        else selId = null
    }

    /** La puerta o ventana bajo un punto de pantalla (con su abatimiento): el trazo y el índice del vano. */
    fun hitVano(x: Double, y: Double): Pair<Forma, Int>? {
        if (compat) return null
        val w = toW(Pt(x, y)); val tol = 10 / view.z
        for (s in shapes.reversed()) { if (s.vanos.isEmpty()) continue; val ej = ejes(s)
            for ((k, v) in s.vanos.withIndex()) { val g = vanoGeo(s, v, ej) ?: continue
                val al = (w.x - g.a.x) * g.u.x + (w.y - g.a.y) * g.u.y; val tr = (w.x - g.a.x) * g.n.x + (w.y - g.a.y) * g.n.y
                if (al < g.d0 - tol || al > g.d1 + tol) continue
                val abat = if (v.tipo == "puerta") v.ancho else if (v.tipo == "doble") v.ancho / 2 else 0.0
                val hi = g.mas + tol + (if (v.abre > 0) abat else 0.0); val lo = -g.menos - tol - (if (v.abre < 0) abat else 0.0)
                if (tr in lo..hi) return s to k } }
        return null
    }

    /** Bugs #2 y #3: al soltar un vértice, los lados que cambiaron pasan a "~" y un extremo se pega y se suelda. */
    /** Las guías del arrastre: punteadas, de lado a lado de la pantalla, y un cuadrito en el vértice vecino. */
    private fun pintarGuias(c: Lienzo) {
        c.save(); c.strokeStyle("#000"); c.lineWidth(1.2); c.setLineDash(listOf(6.0, 5.0)); c.beginPath()
        val L = (W + H) / view.z
        for ((A, u) in guias) { val a = toS(Pt(A.x - u.x * L, A.y - u.y * L)); val b = toS(Pt(A.x + u.x * L, A.y + u.y * L)); c.moveTo(a.x, a.y); c.lineTo(b.x, b.y) }
        c.stroke(); c.setLineDash(emptyList()); c.lineWidth(1.6); c.beginPath()
        for ((A, _) in guias) { val q = toS(A); c.rect(q.x - 4, q.y - 4, 8.0, 8.0) }
        c.stroke(); c.restore()
    }

    /** 2.9: líneas guía del arrastre con Orto (mundo): por dónde pasa y su dirección unitaria. Se pintan punteadas. */
    var guias: List<Pair<Pt, Pt>> = emptyList(); private set

    /**
     * 2.9 Orto al arrastrar un vértice: si el lado hacia un vértice vecino queda a menos de 12 px de ser horizontal,
     * vertical, o a escuadra / paralelo con el lado siguiente del vecino, el vértice se pega a esa línea. Con dos
     * vecinos que pegan, queda en el cruce (esquina a 90° exacta). Se apaga con Orto.
     */
    fun ortoVertice(s: Forma, i: Int, w: Pt): Pt {
        guias = emptyList()
        if (compat || !prefs.orto) return w
        val n = s.pts.size; val m = segN(s); val tol = 12 / view.z
        val lineas = ArrayList<Triple<Pt, Pt, Double>>()
        fun vecino(k: Int, lado: Int, otroLado: Int?, otro: Int?) {
            if (Js.o0(s.bulge.getOrNull(lado)) != 0.0) return
            val N = s.pts[k]; if (D(N, w) < 1e-6) return
            val dirs = arrayListOf(Pt(1.0, 0.0), Pt(0.0, 1.0))
            if (otroLado != null && otro != null && Js.o0(s.bulge.getOrNull(otroLado)) == 0.0) {
                val O = s.pts[otro]; val L = D(N, O)
                if (L > 1e-6) { val u = Pt((O.x - N.x) / L, (O.y - N.y) / L); dirs.add(u); dirs.add(Pt(-u.y, u.x)) } }
            var mejor: Triple<Pt, Pt, Double>? = null
            for (u in dirs) { val d = abs((w.x - N.x) * -u.y + (w.y - N.y) * u.x)
                if (d < tol && (mejor == null || d < mejor.third)) mejor = Triple(N, u, d) }
            mejor?.let { lineas.add(it) }
        }
        val prev = if (i > 0) i - 1 else if (s.closed) n - 1 else -1
        val next = if (i < n - 1) i + 1 else if (s.closed) 0 else -1
        if (prev >= 0) { val lado = (prev) % m; val pp = if (prev > 0) prev - 1 else if (s.closed) n - 1 else -1
            vecino(prev, lado, if (pp >= 0) (pp % m) else null, if (pp >= 0 && pp != i) pp else null) }
        if (next >= 0) { val lado = i % m; val nn = if (next < n - 1) next + 1 else if (s.closed) 0 else -1
            vecino(next, lado, if (nn >= 0) (next % m) else null, if (nn >= 0 && nn != i) nn else null) }
        if (lineas.isEmpty()) return w
        lineas.sortBy { it.third }
        val (A, u, _) = lineas[0]
        if (lineas.size >= 2) { val (B, v, _) = lineas[1]
            val X = interLines(A, u, B, v)
            if (X != null && D(X, w) < tol * 1.5) { guias = listOf(A to u, B to v); return X } }
        val t = (w.x - A.x) * u.x + (w.y - A.y) * u.y
        guias = listOf(A to u)
        return Pt(A.x + u.x * t, A.y + u.y * t)
    }

    private fun soltarVertice() {
        val s = sel() ?: return; val m = segN(s); val n = s.pts.size
        // la punta que se arrastró ya no está «suelta»: si cayó en otro trazo, se une
        if (!s.closed) { if (dragI == 0) s.suelto = s.suelto and 2.inv(); if (dragI == n - 1) s.suelto = s.suelto and 1.inv() }
        for (j in listOf((dragI - 1 + m) % m, dragI % m)) {
            if (j < 0 || j >= m || (!s.closed && (j == m && dragI == n - 1))) continue
            if (abs(segLen(s, j) - dragAntes.getOrElse(j) { segLen(s, j) }) > 1e-3) s.fixed[j] = false
        }
        if (s.closed || (dragI != 0 && dragI != n - 1)) { follow(setOf(s.id)); return }
        val end = if (dragI == 0) 0 else 1; val E = s.pts[dragI]; val tol = 22 / view.z
        var best: Pt? = null; var bd = tol
        for (o in shapes) { if (o === s) continue; for (v in o.pts) { val d = D(v, E); if (d < bd) { bd = d; best = v } } }
        if (best == null) { bd = tol * .8; for (o in shapes) { if (o === s) continue; for (j in 0 until segN(o)) { val r = nearOnSeg(o, j, E); if (r.d < bd) { bd = r.d; best = r.p } } } }
        // también cierra el propio trazo si el extremo llega a su otro extremo
        val otro = s.pts[if (end == 0) n - 1 else 0]
        if (n > 3 && D(otro, E) < bd) { best = otro }
        best?.let { s.pts[dragI] = it }
        val k = shapes.indexOf(s)
        if (n > 3 && D(s.pts[0], s.pts[n - 1]) < 1e-6) { s.pts.removeAt(n - 1); s.closed = true; s.cara = 0; follow(setOf(s.id)); return }
        var w = s
        conVanos { w = weld(s); if (w !== s) { shapes.remove(s); shapes.add(Js.min(k.toDouble(), shapes.size.toDouble()).toInt(), w); selId = w.id } }
        follow(setOf(w.id))
    }

    /**
     * 2.16: elige lo que está bajo el dedo sin soltar lo ya elegido (para el menú al mantener): un elemento, un vano,
     * un punto del trazo elegido, un trazo o un cuarto. Devuelve si eligió algo.
     */
    fun elegirEn(x: Double, y: Double): Boolean {
        if (compat) return false
        if (ed != null) closePad(true)
        val q = Pt(x, y); val w = toW(q)
        fun listo(): Boolean { ui(); render(); return true }
        hitElem(x, y)?.let { selId = null; selCuarto = null; selElem = it.id; return listo() }
        hitVano(x, y)?.let { (s, k) -> selId = s.id; selVano = k; selLado = null; selPunto = null; ladoTocado = s.vanos[k].lado; toqueW = w; return listo() }
        sel()?.let { s -> val vi = verticeCerca(s, w, 22 / view.z); if (vi >= 0) { selVano = null; selLado = null; selPunto = vi; return listo() } }
        hitShape(x, y)?.let { s -> selCuarto = null; if (s.id != selId) selId = s.id; ladoTocado = ladoCercano(s, x, y); toqueW = w; return listo() }
        localEn(w)?.let { L -> L.cuarto?.let { selId = null; selElem = null; selCuarto = it.centro; return listo() } }
        return false
    }

    /** Vértice de s a menos de tol de w (en uno a mano alzada solo cuentan sus puntas), o −1. */
    private fun verticeCerca(s: Forma, w: Pt, tol: Double): Int {
        if (s.libre && !compat) { if (s.closed) return -1; val n = s.pts.size - 1; return if (D(s.pts[0], w) < tol) 0 else if (D(s.pts[n], w) < tol) n else -1 }
        return s.pts.indexOfFirst { D(it, w) < tol }
    }

    // ---------- 2.15: soldar y separar vértices (Rafael: «quiero correrlos para soldarlos… y viceversa desoldar») ----------
    /** Al arrastrar un vértice: el vértice de otro trazo (o la otra punta del mismo) al que se va a pegar, o null. */
    var imanVertice: Pt? = null; private set
    private fun puntoParaSoldar(s: Forma, i: Int, w: Pt): Pt? {
        val tol = 18 / view.z; var best: Pt? = null; var bd = tol
        for (o in shapes) { if (o === s) continue
            val ends = o.libre; val n = o.pts.size
            for ((k, v) in o.pts.withIndex()) { if (ends && k != 0 && k != n - 1) continue; val d = D(v, w); if (d < bd) { bd = d; best = v } } }
        if (!s.closed && s.pts.size > 3 && (i == 0 || i == s.pts.size - 1)) { val otro = s.pts[if (i == 0) s.pts.size - 1 else 0]; if (D(otro, w) < bd) best = otro }
        return best
    }
    private fun pintarIman(c: Lienzo) {
        val p = imanVertice ?: return; val q = toS(p)
        c.strokeStyle("#000"); c.lineWidth(2.5); c.beginPath(); c.arc(q.x, q.y, 14.0, 0.0, 7.0); c.stroke()
        c.lineWidth(1.0); c.beginPath(); c.arc(q.x, q.y, 20.0, 0.0, 7.0); c.stroke()
    }

    /**
     * Separa en el punto elegido: un cuarto (cerrado) se abre ahí, y un trazo abierto se parte en dos. Las dos puntas
     * nuevas quedan en el mismo lugar pero sueltas: no se vuelven a unir solas; se arrastra una para apartarla.
     */
    fun separarPunto() {
        val s = sel() ?: return; val k = selPunto ?: return; val n = s.pts.size; val m = segN(s)
        if (!s.closed && (k <= 0 || k >= n - 1)) { alAviso("Ese punto ya es una punta: arrástralo para apartarlo"); return }
        commit()
        if (s.closed) {
            fun <T> girar(l: MutableList<T>): MutableList<T> = (l.subList(k, l.size) + l.subList(0, k)).toMutableList()
            s.pts = (girar(s.pts) + s.pts[k]).toMutableList()
            s.bulge = girar(s.bulge); s.ths = girar(s.ths); s.fixed = girar(s.fixed); s.refs = girar(s.refs)
            s.extrasReordenar(m, (0 until m).map { (it + k) % m })
            s.vanos = s.vanos.map { it.copy(lado = (it.lado - k + m) % m) }.toMutableList()
            val adentro = ladoInterior(s); s.closed = false; s.cara = if (adentro != 0) adentro else 0; s.suelto = 3
            selPunto = null; changed(); alAviso("Cuarto abierto en ese punto: arrastra una punta para separarla"); return
        }
        val B = Forma(nextId++, false, s.pts.subList(k, n).toMutableList(), s.bulge.subList(k, m).toMutableList(), s.ths.subList(k, m).toMutableList(),
            s.fixed.subList(k, m).toMutableList(), s.seed + 13, mutableListOf(), s.refs.subList(k, m).toMutableList(), s.cara)
        B.vanos = s.vanos.filter { it.lado >= k }.map { it.copy(lado = it.lado - k) }.toMutableList(); B.libre = s.libre; B.suelto = 1 or (s.suelto and 2)
        if (s.tieneExtras()) { s.extrasA(m); B.usos = s.usos.subList(k, m).toMutableList(); B.alts = s.alts.subList(k, m).toMutableList(); B.desfs = s.desfs.subList(k, m).toMutableList()
            s.usos = s.usos.subList(0, k).toMutableList(); s.alts = s.alts.subList(0, k).toMutableList(); s.desfs = s.desfs.subList(0, k).toMutableList() }
        s.pts = s.pts.subList(0, k + 1).toMutableList(); s.bulge = s.bulge.subList(0, k).toMutableList(); s.ths = s.ths.subList(0, k).toMutableList()
        s.fixed = s.fixed.subList(0, k).toMutableList(); s.refs = s.refs.subList(0, k).toMutableList()
        s.vanos = s.vanos.filter { it.lado < k }.toMutableList(); s.suelto = (s.suelto and 1) or 2
        shapes.add(shapes.indexOf(s) + 1, B)
        selPunto = null; changed(); alAviso("Separado en dos trazos: arrastra una punta para apartarla")
    }

    /** 2.15: un trazo a mano alzada pasa a geometría limpia (rectas, arcos, Orto) con la corrección de Ajustes (o 50 %). */
    fun corregirLibre() {
        val s = sel() ?: return; if (!s.libre) return
        val pr = prefs.copy(k = if (prefs.k <= 0.0) 50.0 else prefs.k)
        val raw = s.pts.map { val q = toS(it); Muestra(q.x, q.y, .5) } + (if (s.closed) listOf(toS(s.pts[0]).let { Muestra(it.x, it.y, .5) }) else emptyList())
        val r = recognize(raw, view, pr, mejorado = true, formas = prefs.formas) ?: run { alAviso("No se pudo corregir este trazo"); return }
        r.libre = false
        commit()
        val th = s.ths.maxOrNull() ?: 0.0; val ref = s.ref(0); val thAntes = curTh; val refAntes = curRef
        // 2.17 trazo doble: la línea como la dibujaste se queda para pintarla sobre la geometría corregida
        val mano = s.pts.map { Pt(it.x, it.y) } + (if (s.closed) listOf(Pt(s.pts[0].x, s.pts[0].y)) else emptyList())
        val primero = nextId
        conVanos { shapes.remove(s) }
        curTh = th; curRef = ref
        val w = try { soltar(r) } finally { curTh = thAntes; curRef = refAntes }
        for (f in shapes) if (f.id >= primero) asignarMano(f, mano)
        selId = w.id; changed(); alAviso(if (prefs.trazoDoble && shapes.any { it.id >= primero && it.mano.isNotEmpty() }) "Corregido: se ve tu trazo y se mide cada lado" else "Corregido: ya se mide cada lado")
    }

    /** Lo que pasa con un trazo reconocido al soltar el lápiz (grosor, uniones, soldar). */
    fun soltar(r: Reconocido, seed: Double = rnd() * 100): Forma {
        val sh = Forma(0, r.closed, r.pts, r.bulge, r.bulge.map { curTh }.toMutableList(), r.bulge.map { false }.toMutableList(), seed, mutableListOf(),
            r.bulge.map { if (compat) "c" else curRef }.toMutableList())
        if (!compat) sh.libre = r.libre
        snapEnds(sh); sh.id = nextId++
        var w = sh
        conVanos { w = weld(sh); shapes.add(w); if (!compat) partirEnUniones(w) }
        return w
    }

    // ---------- partir los muros en cada unión (Rafael, 2026-12-09) ----------
    /**
     * Un muro que llega a otro (T) o lo cruza (cruz) lo parte: el anfitrión gana un vértice en la unión y cada pedazo
     * tiene su propia cota, y en un cruce los dos trazos ganan el vértice. Así la red queda soldada: al elegir el cuarto
     * se ven los puntos de unión, cambiar la cota de un pedazo mueve el divisorio, y los cuartos salen de la red.
     * Una punta suelta que se pasa menos de [SOBRANTE] m de un muro que cruza se recorta a la unión (trazo a mano).
     */
    private fun partirEnUniones(nueva: Forma) {
        // 1) puntas que se pasan un poco de un muro: se recortan a la unión
        if (!nueva.closed) recortarSobrantes(nueva)
        // 2) puntas de la nueva sobre lados de otros, y puntas de otros sobre lados de la nueva
        if (!nueva.closed) for (E in listOf(nueva.pts[0], nueva.pts[nueva.pts.size - 1])) for (h in shapes) if (h !== nueva) partirEnPunto(h, E)
        for (o in shapes) if (o !== nueva && !o.closed) for (E in listOf(o.pts[0], o.pts[o.pts.size - 1])) partirEnPunto(nueva, E)
        // 3) cruces entre lados rectos
        var vueltas = 0
        while (vueltas++ < 200) {
            val c = primerCruce(nueva) ?: break
            val (o, j, k, P) = c
            insertarVertice(o, j, P); insertarVertice(nueva, k, P)
        }
    }

    /** Si P cae dentro de un lado de s (no en sus puntas), s gana un vértice exactamente en P. */
    private fun partirEnPunto(s: Forma, P: Pt): Boolean {
        if (s.pts.any { D(it, P) < 1e-3 }) return false
        for (j in 0 until segN(s)) {
            val r = nearOnSeg(s, j, P)
            if (r.d < 1e-4 && r.t > 0 && r.t < 1) { insertarVertice(s, j, P); return true }
        }
        return false
    }

    private data class Cruce(val o: Forma, val j: Int, val k: Int, val p: Pt)

    /** El primer cruce propio entre un lado recto de [n] (k) y un lado recto de otro trazo (j), lejos de sus vértices. */
    private fun primerCruce(n: Forma): Cruce? {
        for (k in 0 until segN(n)) {
            val (a, b, bu) = segAB(n, k); if (bu != 0.0) continue
            for (o in shapes) { if (o === n) continue
                for (j in 0 until segN(o)) {
                    val (c, d, bo) = segAB(o, j); if (bo != 0.0) continue
                    val P = cruceSegmentos(a, b, c, d) ?: continue
                    if (D(P, a) < 1e-3 || D(P, b) < 1e-3 || D(P, c) < 1e-3 || D(P, d) < 1e-3) continue
                    return Cruce(o, j, k, P)
                }
            }
        }
        return null
    }

    /** Recorta una punta suelta de [n] que se pasa menos de SOBRANTE de un muro recto que cruza su primer o último lado. */
    private fun recortarSobrantes(n: Forma) {
        for (end in 0..1) {
            if (n.pts.size < 2) return
            val iE = if (end == 0) 0 else n.pts.size - 1; val iV = if (end == 0) 1 else n.pts.size - 2
            val E = n.pts[iE]; val V = n.pts[iV]
            if (Js.o0(n.bulge.getOrNull(if (end == 0) 0 else segN(n) - 1)) != 0.0) continue
            if (puntaSobreOtro(n, E)) continue
            var mejor: Pt? = null; var md = SOBRANTE
            for (o in shapes) { if (o === n) continue
                for (j in 0 until segN(o)) { val (c, d, bo) = segAB(o, j); if (bo != 0.0) continue
                    val P = cruceSegmentos(V, E, c, d) ?: continue
                    val dd = D(P, E); if (dd < md && D(P, V) > 1e-3) { md = dd; mejor = P } } }
            mejor?.let { n.pts[iE] = it }
        }
    }

    private fun puntaSobreOtro(n: Forma, E: Pt): Boolean = shapes.any { h -> h !== n && (h.pts.any { D(it, E) < 1e-4 } || (0 until segN(h)).any { nearOnSeg(h, it, E).d < 1e-4 }) }

    /** Inserta en el lado j de s un vértice en P: el lado se parte en dos con su grosor, referencia y curvatura. */
    private fun insertarVertice(s: Forma, j: Int, P: Pt) {
        val (a, b, bu) = segAB(s, j)
        var b1 = 0.0; var b2 = 0.0
        if (bu != 0.0) { val t = nearOnSeg(s, j, P).t; val th = 4 * Js.atan(bu); b1 = Math.tan(th * t / 4); b2 = Math.tan(th * (1 - t) / 4) }
        s.pts.add(j + 1, P)
        s.bulge[j] = b1; s.bulge.add(j + 1, b2)
        s.ths.add(j + 1, thAt(s, j))
        // los pedazos de una medida confirmada ya no son la medida confirmada
        s.fixed[j] = false; s.fixed.add(j + 1, false)
        if (j < s.refs.size) s.refs.add(j + 1, s.refs[j])
        s.extrasInsertar(j)
    }

    fun wheel(x: Double, y: Double, deltaY: Double) { zoomAt(x, y, Js.exp(-deltaY * .0015)); alGesto() }

    // ---------- teclado flotante ----------
    fun openPad(id: Int, i: Int) {
        if (ed != null) closePad(true); val s = byId(id) ?: return
        if (compat) commit()
        selId = null
        ed = Edicion(id, i, snap(), snap(), "len", LinkedHashMap(), "", true, prefs.anc)
        if (!compat) ed!!.apply {
            guardado = false; anc = "a"
            if (!s.closed) {
                val p0 = s.att.any { it.end == 0 }; val p1 = s.att.any { it.end == 1 }
                when {
                    p0 && p1 && segN(s) == 1 -> { bloqueado = true; aviso = "Va de muro a muro: cambia la medida del cuarto" }
                    p0 && !p1 -> { anclaForzada = "a"; anc = "a" }
                    p1 && !p0 -> { anclaForzada = "b"; anc = "b" }
                }
            }
        }
        setupPad(); padVisible = true; render(); placePad(); ui()
        if (!compat) usarMedidaSuelta()
    }

    /** Teclado para las medidas del vano elegido (ancho, posición, alturas). */
    fun medirVano() {
        val s = sel() ?: return; val k = selVano ?: return; val v = s.vanos.getOrNull(k) ?: return
        if (ed != null) closePad(true)
        ed = Edicion(s.id, v.lado, snap(), snap(), "anc", LinkedHashMap(), "", true, "a").apply { guardado = false; tipo = "vano"; vano = k }
        setupPad(); padVisible = true; render(); placePad(); ui()
    }

    /** Teclado para la altura del local elegido. */
    fun medirAltura() {
        if (sel() == null) { val L = cuartoElegido() ?: return
            if (ed != null) closePad(true)
            var e = L.elem
            if (e == null) { commit(); e = Elemento(nuevoIdElem(), "local", L.punto.x, L.punto.y); elems.add(e) }
            ed = Edicion(-1, 0, snap(), snap(), "alt", LinkedHashMap(), "", true, "a").apply { guardado = false; tipo = "cuarto"; vano = e.id }
            setupPad(); padVisible = true; render(); placePad(); ui(); return }
        val s = sel() ?: return; if (!s.closed) return
        if (ed != null) closePad(true)
        ed = Edicion(s.id, 0, snap(), snap(), "alt", LinkedHashMap(), "", true, "a").apply { guardado = false; tipo = "local" }
        setupPad(); padVisible = true; render(); placePad(); ui()
    }

    /** Bug #21: el paso de deshacer se guarda con el primer cambio real, no al abrir el teclado. */
    private fun marcarCambio() {
        val e = ed ?: return
        if (e.guardado) return
        undoS.add(Snap(deepCopy(e.start), elemsDe(e.start))); if (undoS.size > 100) undoS.removeAt(0); redoS = ArrayList(); e.guardado = true
    }

    private fun extremoPegado(s: Forma): (Int) -> Boolean = { end -> s.att.any { it.end == end } }
    private fun edS() = byId(ed!!.id)!!
    fun curVal(f: String): Double {
        val e = ed!!
        if (e.tipo == "nivel") return elems.firstOrNull { it.id == e.vano }?.let { if (it.tipo == "nivelz") NivelesZ.valor(elems, it) else it.valor } ?: 0.0
        if (e.tipo == "cuarto") return elems.firstOrNull { it.id == e.vano }?.valor?.takeIf { it > 0 } ?: 2.50
        if (e.tipo == "mueble") return elems.firstOrNull { it.id == e.vano }?.let { when (f) { "fon" -> it.fondo; "esc" -> Escaleras.peraltes(it).toDouble()
            "alt" -> Escaleras.altura(it); "tra" -> Escaleras.tramo(it); else -> it.ancho } } ?: 0.0
        val s = edS()
        if (e.tipo == "local") return s.altura.takeIf { it > 0 } ?: 2.50
        if (e.tipo == "uso") return valorUso(e, s, f)
        if (e.tipo == "mover") return 0.0
        if (e.tipo == "paralelo") return byId(e.refId)?.let { r -> medirParalelo(r, e.refLado, s, e.i, f)?.valor } ?: 0.0
        if (e.tipo == "radio") return 0.0
        if (e.tipo == "diag") { val B = e.base.firstOrNull { it.id == e.id } ?: s; return D(B.pts[e.i], B.pts[(e.i + 2) % 4]) }
        if (e.tipo == "vano") {
            val v = s.vanos.getOrNull(e.vano) ?: return 0.0; val g = vanoGeo(s, v)
            return when (f) {
                "anc" -> v.ancho
                "pos" -> if (g == null) 0.0 else if (e.anc == "b") g.largo - g.d1 else g.d0
                "sep" -> { val r = s.vanos.getOrNull(e.vanoRef)?.let { vanoGeo(s, it) }; if (g == null || r == null) 0.0 else g.d0 - r.d1 }
                "alf" -> if (v.sinAntepecho) 0.0 else v.alfeizar.takeIf { it > 0 } ?: .90
                "hoj" -> v.nHojas.toDouble()
                else -> if (v.sinCerramiento) 0.0 else v.dintel.takeIf { it > 0 } ?: 2.10
            }
        }
        val c = segLen(s, e.i); val bu = Js.o0(s.bulge.getOrNull(e.i)); return if (f == "len") c else if (f == "ang") angOf(s, e.i) else bu * c / 2
    }

    /** Campos del teclado según lo que se mide. */
    private fun camposEd(e: Edicion, s: Forma): List<Pair<String, String>> = when (e.tipo) {
        "local" -> listOf("alt" to "Altura")
        "radio" -> listOf("rad" to "Radio")
        "diag" -> listOf("dia" to "Diagonal")
        "vano" -> { val t = s.vanos.getOrNull(e.vano)?.tipo ?: "vano"
            // 2.18: como se dice en obra: antepecho (altura del alféizar) y cerramiento (altura del dintel); 0 = no tiene
            (if (e.vanoRef >= 0) listOf("sep" to "Separación") else emptyList()) +
            listOf("anc" to "Ancho", "pos" to "Posición") + (if (Vano.esVentana(t)) listOf("alf" to "Antepecho", "din" to "Cerramiento") else listOf("din" to "Altura")) +
            (if (t == "corrediza" || t == "vcorrediza") listOf("hoj" to "Hojas") else emptyList()) }
        "uso" -> camposUso(e, s)
        "mover" -> listOf("mov" to "Mover")
        "paralelo" -> camposParalelo(e, s)
        else -> camposDe(s, e.i)
    }

    private fun camposMueble(e: Edicion) = elems.firstOrNull { it.id == e.vano }?.let { Muebles.campos(it.clave) } ?: CAMPOS_MUEBLE

    fun camposDe(s: Forma, i: Int) = if (Js.o0(s.bulge.getOrNull(i)) != 0.0) listOf("len" to "Cuerda", "sag" to "Flecha") else listOf("len" to "Longitud", "ang" to "Ángulo")

    private fun setupPad() {
        val e = ed!!; val F = if (e.tipo == "nivel") listOf("niv" to "Nivel") else if (e.tipo == "cuarto") listOf("alt" to "Altura") else if (e.tipo == "mueble") camposMueble(e) else camposEd(e, edS())
        if (F.none { it.first == e.f }) e.f = F[0].first
        e.str = Js.toFixed(curVal(e.f), if (e.f == "ang") 1 else if (e.f == "hoj" || e.f == "esc") 0 else 2); e.fresh = true
    }

    fun teclado(): EstadoTeclado? {
        val e = ed ?: return null
        if (e.tipo == "mueble") return EstadoTeclado(elems.firstOrNull { it.id == e.vano }?.let { Muebles.de(it.clave)?.nombre } ?: "Mueble", camposMueble(e), e.f, false, e.anc,
            e.str.ifEmpty { "0" }, e.fresh, "m", prefs.ajuste, null, false, e.aviso, filaAncla = null, filaAjuste = false, curva = false)
        if (e.tipo == "cuarto") return EstadoTeclado((elems.firstOrNull { it.id == e.vano }?.texto?.ifEmpty { null } ?: "Cuarto") + " · altura de piso a plafón",
            listOf("alt" to "Altura"), e.f, false, e.anc, e.str.ifEmpty { "0" }, e.fresh, "m", prefs.ajuste, null, false, e.aviso, filaAncla = null, filaAjuste = false, curva = false)
        if (e.tipo == "nivel") return EstadoTeclado(elems.firstOrNull { it.id == e.vano }?.takeIf { it.tipo == "nivelz" }?.let { z ->
                if (elems.any { it.tipo == "terreno" }) "Nivel sobre el terreno ±0.00" else if (NivelesZ.esReferencia(elems, z)) "Nivel de referencia" else "Nivel sobre la referencia" }
                ?: "Nivel de piso terminado", listOf("niv" to "Nivel"), e.f, false, e.anc, e.str.ifEmpty { "0" }, e.fresh, "m",
            prefs.ajuste, null, false, e.aviso, filaAncla = null, filaAjuste = false, curva = false)
        val s = byId(e.id) ?: return null; val i = e.i
        if (e.tipo == "local") return EstadoTeclado((s.nombre.ifEmpty { "Local" }) + " · altura de piso a plafón", camposEd(e, s), e.f, false, e.anc, e.str.ifEmpty { "0" }, e.fresh, "m",
            prefs.ajuste, null, false, e.aviso, filaAncla = null, filaAjuste = false, curva = false)
        if (e.tipo == "uso") { val j = Js.max(e.vano.toDouble(), 0.0).toInt()
            val t = Forma.nombreUso(s.uso(j)) + (if (e.vano >= 0 && segN(s) > 1) " · lado ${e.vano + 1} de ${segN(s)}" else if (!s.esObjeto && segN(s) > 1) " · todo el trazo" else "") +
                (if (e.f == "dsf") " · de la línea a la barra" else if (e.f == "alt") " · altura sobre el piso" else "")
            return EstadoTeclado(t, camposEd(e, s), e.f, false, e.anc, e.str.ifEmpty { "0" }, e.fresh, "m", prefs.ajuste, null, false, e.aviso, filaAncla = null, filaAjuste = false, curva = false) }
        if (e.tipo == "mover") return EstadoTeclado("Mover el lado ${i + 1} · ${textoMover(s, i)}", camposEd(e, s), e.f, false, e.anc, e.str.ifEmpty { "0" }, e.fresh, "m",
            prefs.ajuste, null, false, e.aviso, filaAncla = null, filaAjuste = false, curva = false)
        if (e.tipo == "paralelo") return EstadoTeclado("Distancia entre paralelos · se mueve el que tocaste al último", camposEd(e, s), e.f, false, e.anc, e.str.ifEmpty { "0" }, e.fresh, "m",
            prefs.ajuste, null, false, e.aviso, filaAncla = null, filaAjuste = false, curva = false)
        if (e.tipo == "radio") return EstadoTeclado("Redondear la esquina · punto ${i + 1}", camposEd(e, s), e.f, false, e.anc, e.str.ifEmpty { "0" }, e.fresh, "m",
            prefs.ajuste, null, false, e.aviso, filaAncla = null, filaAjuste = false, curva = false)
        if (e.tipo == "diag") return EstadoTeclado("Diagonal del punto ${i + 1} al ${(i + 2) % 4 + 1} · los lados no cambian", camposEd(e, s), e.f, false, e.anc, e.str.ifEmpty { "0" }, e.fresh, "m",
            prefs.ajuste, null, false, e.aviso, filaAncla = null, filaAjuste = false, curva = false)
        if (e.tipo == "vano") { val v = s.vanos.getOrNull(e.vano)
            return EstadoTeclado("${Vano.nombre(v?.tipo ?: "vano")} · lado ${i + 1}", camposEd(e, s), e.f, false, e.anc, e.str.ifEmpty { "0" }, e.fresh, "m",
                prefs.ajuste, null, false, e.aviso, filaAncla = "Medir desde", filaAjuste = false, curva = false) }
        val titulo = "Lado ${i + 1} de ${segN(s)}" + (if (thAt(s, i) != 0.0) " · muro ${Js.numToString(Js.round(thAt(s, i) * 100))} cm" else "")
        return EstadoTeclado(titulo, camposDe(s, i), e.f, Js.o0(s.bulge.getOrNull(i)) != 0.0, e.anc, e.str.ifEmpty { "0" }, e.fresh, if (e.f == "ang") "°" else "m",
            prefs.ajuste, e.anclaForzada, e.bloqueado, e.aviso, siguiente = !compat && segN(s) > 1)
    }

    fun applyPad() {
        val e = ed!!
        if (e.tipo == "cuarto") { restaurar(e.base); e.vals["alt"]?.let { v -> val k = elems.indexOfFirst { it.id == e.vano }
            if (k >= 0) { if (v > 0 && v <= 50) { elems[k] = elems[k].copy(valor = v); e.aviso = null } else e.aviso = "Entre 0 y 50 m" } }; render(); return }
        if (e.tipo == "nivel") { restaurar(e.base); e.vals["niv"]?.let { v -> val k = elems.indexOfFirst { it.id == e.vano }
            if (k >= 0) { if (Js.abs(v) <= 10000) { e.aviso = null
                val el = elems[k]; val r = NivelesZ.referencia(elems)
                // en alzado lo que no se ve es exacto: el nivel se mueve a su altura (la referencia cambia su valor)
                elems[k] = if (el.tipo != "nivelz" || r == null || NivelesZ.esReferencia(elems, el)) el.copy(valor = v)
                    else el.copy(y = r.first - (v - r.second))
            } else e.aviso = "Máximo 10000 m" } }; render(); return }
        if (e.tipo == "mueble") { restaurar(e.base); val k = elems.indexOfFirst { it.id == e.vano }; e.aviso = null
            if (k >= 0) for ((f, v) in e.vals) {
                val m = elems[k]
                // 2.19: lo propio de la escalera
                if (f == "esc") { if (v >= 2 && v <= 60) elems[k] = m.copy(x2 = Math.round(v).toDouble()) else e.aviso = "De 2 a 60 peraltes"; continue }
                if (f == "alt") { if (v >= .2 && v <= 10) elems[k] = m.copy(valor = v) else e.aviso = "Entre 0.20 y 10 m"; continue }
                if (f == "tra") { if (v >= .3 && v <= Js.min(m.ancho, m.fondo)) elems[k] = m.copy(y2 = v) else e.aviso = "Entre 0.30 y ${Js.toFixed(Js.min(m.ancho, m.fondo), 2)} m"; continue }
                if (v <= 0 || v > 50) { e.aviso = "Entre 0 y 50 m"; continue }
                // lo que se apoya en el piso (alzado) crece hacia arriba: la base no se mueve
                elems[k] = if (f == "fon") (if (Muebles.seApoya(m.clave)) m.copy(fondo = v, y = m.y + m.fondo / 2 - v / 2) else m.copy(fondo = v)) else m.copy(ancho = v) }
            render(); return }
        if (e.tipo == "radio") { shapes = deepCopy(e.base); val f = edS(); e.aviso = null
            e.vals["rad"]?.let { r -> if (r > 0) conVanos { e.aviso = redondear(f, e.i, r) } }; follow(setOf(f.id)); render(); return }
        if (e.tipo == "diag") { shapes = deepCopy(e.base); val f = edS()
            e.aviso = e.vals["dia"]?.let { d -> aplicarDiagonal(f, e.i, d) }; follow(setOf(f.id)); render(); return }
        if (e.tipo == "paralelo") { shapes = deepCopy(e.base); val f = edS(); e.aviso = null
            for ((k, x) in e.vals) e.aviso = aplicarParalelo(e, f, k, x) ?: e.aviso
            follow(setOf(f.id)); render(); return }
        if (e.tipo != "lado") { shapes = deepCopy(e.base); aplicarMedidaExtra(e, edS()); render(); return }
        shapes = deepCopy(e.base); val s = edS(); val i = e.i; val V = e.vals
        if (compat) {
            V["len"]?.let { if (it > 0) { setLen(s, i, it, e.anc); s.fixed[i] = true } }
            V["ang"]?.let { if (it.isFinite()) setAng(s, i, it, e.anc) }
        } else {
            e.aviso = if (e.bloqueado) e.aviso else null
            val esc = prefs.ajuste == "e"
            V["len"]?.let { L -> if (L > 0 && L <= MAX_MEDIDA) {
                val r = Solver.medida(s, i, Cambio(L = L), e.anc == "b", esc, extremoPegado(s))
                if (r.ok) s.fixed[i] = true else e.aviso = r.aviso ?: Solver.NO_CIERRA
            } else if (L > MAX_MEDIDA) e.aviso = "Máximo ${Js.numToString(MAX_MEDIDA)} m" }
            V["ang"]?.let { if (it.isFinite()) { val g = it * Math.PI / 180
                val r = Solver.medida(s, i, Cambio(u = Pt(Js.cos(g), -Js.sin(g))), e.anc == "b", esc, extremoPegado(s))
                if (!r.ok) e.aviso = r.aviso ?: Solver.NO_CIERRA } }
        }
        V["sag"]?.let { if (it.isFinite()) { val c = segLen(s, i); if (c > 0) s.bulge[i] = 2 * it / c } }
        follow(setOf(s.id)); render()
    }
    /** Medidas del teclado para un vano (ancho, posición, alféizar, dintel) o un local (altura). */
    private fun aplicarMedidaExtra(e: Edicion, s: Forma) {
        e.aviso = null
        if (e.tipo == "local") { e.vals["alt"]?.let { if (it > 0 && it <= 50) s.altura = it else if (it > 50) e.aviso = "Máximo 50 m" }; return }
        if (e.tipo == "uso") { aplicarUso(e, s); return }
        if (e.tipo == "mover") { e.vals["mov"]?.let { d -> if (Js.abs(d) > 100) e.aviso = "Máximo 100 m" else if (!moverLadoGeo(s, e.i, d * signoMover(s, e.i))) e.aviso = "Solo se mueve un lado recto" }
            follow(setOf(s.id)); return }
        var v = s.vanos.getOrNull(e.vano) ?: return
        val (a, b) = segAB(s, v.lado); val L = D(a, b)
        val desdeFin = e.anc == "b"
        fun borde0(x: Vano) = (vanoGeo(s, x)?.d0 ?: (x.d - x.ancho / 2))
        for ((f, x) in e.vals) when (f) {
            "anc" -> if (x <= 0) e.aviso = "El ancho debe ser mayor que 0" else if (x > L + 1e-9) e.aviso = "No cabe: el muro mide ${Js.toFixed(L, 2)} m" else {
                // queda fijo el borde del lado elegido (Inicio o Final)
                val d0 = borde0(v); val d1 = d0 + v.ancho
                v = v.copy(ancho = x, d = if (desdeFin) d1 - x / 2 else d0 + x / 2) }
            "pos" -> { val dd = if (desdeFin) L - x - v.ancho / 2 else x + v.ancho / 2
                if (x < 0 || dd - v.ancho / 2 < -1e-9 || dd + v.ancho / 2 > L + 1e-9) e.aviso = "No cabe: el muro mide ${Js.toFixed(L, 2)} m" else v = v.copy(d = dd) }
            "sep" -> { val r = s.vanos.getOrNull(e.vanoRef)?.let { vanoGeo(s, it)?.d1 }
                // se mueve este vano (con su ancho); el de antes se queda
                if (r != null) { val d0 = r + x
                    if (x < 0 || d0 + v.ancho > L + 1e-9) e.aviso = "No cabe: del vano anterior a la esquina hay ${Js.toFixed(L - r, 2)} m" else v = v.copy(d = d0 + v.ancho / 2) } }
            // 2.18: 0 = no tiene (sin antepecho: llega al piso; sin cerramiento: llega al techo)
            "alf" -> if (x >= 0 && x <= 50) v = if (x == 0.0 && Vano.esVentana(v.tipo)) v.copy(flags = v.flags or 1) else v.copy(alfeizar = x, flags = v.flags and 1.inv())
            "din" -> if (x >= 0 && x <= 50) v = if (x == 0.0) v.copy(flags = v.flags or 2) else v.copy(dintel = x, flags = v.flags and 2.inv())
            "hoj" -> if (x >= 1 && x <= 12) v = v.copy(hojas = x.toInt()) else e.aviso = "De 1 a 12 hojas"
        }
        s.vanos[e.vano] = v
    }

    fun bake() { applyPad(); ed!!.base = snap(); ed!!.vals.clear() }

    fun key(k: String) {
        val e = ed ?: return
        if (k == "ok") return closePad(true)
        // 2.16: acepta y abre el lado siguiente (en un cuarto da la vuelta; queda fijo el inicio, como al ir midiendo en obra)
        if (k == "next") { if (e.tipo != "lado" || compat) return; val id = e.id; val n = byId(id)?.let { segN(it) } ?: return
            closePad(true); openPad(id, (e.i + 1) % n); return }
        if (e.tipo != "lado" && (k == "curve" || (k == "neg" && e.tipo != "nivel" && e.tipo != "mover" && !(e.tipo == "uso" && e.f == "dsf")))) return
        if (k == "curve") { if (!compat) marcarCambio(); bake(); val s = edS(); s.bulge[e.i] = if (Js.o0(s.bulge.getOrNull(e.i)) != 0.0) 0.0 else .3; e.base = snap(); setupPad(); render(); return }
        if (!compat && e.bloqueado) return
        if (e.fresh && k != "back" && k != "neg") { e.str = ""; e.fresh = false }
        when (k) {
            "back" -> { e.str = if (e.fresh) "" else e.str.dropLast(1); e.fresh = false }
            "neg" -> { e.str = if (e.str.startsWith("-")) e.str.substring(1) else "-" + e.str; e.fresh = false }
            "." -> { if (!e.str.contains('.')) e.str = (if (e.str == "" || e.str == "-") e.str + "0" else e.str) + "." }
            else -> if (e.str.replace(Regex("[-.]"), "").length < 7) e.str += k
        }
        val v = Js.parseFloat(e.str); if (v.isFinite()) { if (!compat) marcarCambio(); e.vals[e.f] = v; applyPad() }
    }

    fun closePad(ok: Boolean) {
        val e = ed ?: return
        if (!ok) { restaurar(e.start); if (e.guardado && undoS.isNotEmpty()) undoS.removeAt(undoS.size - 1) }
        else if (e.guardado && undoS.isNotEmpty() && snap() == undoS[undoS.size - 1]) undoS.removeAt(undoS.size - 1)
        // 2.7: al redondear, los vértices se recorren: el punto elegido ya no es el mismo
        if (e.tipo == "radio") { selPunto = null; selLado = null }
        ed = null; padVisible = false; changed()
    }

    /** Cambiar Longitud/Ángulo/Cuerda/Flecha. */
    fun elegirCampo(f: String) {
        val e = ed ?: return
        if (e.tipo == "mueble") { if (camposMueble(e).none { it.first == f }) return; if (e.vals.isNotEmpty()) bake(); e.f = f; e.str = Js.toFixed(curVal(f), if (f == "esc") 0 else 2); e.fresh = true; alUi(); return }
        val s = byId(e.id) ?: return
        if (camposEd(e, s).none { it.first == f }) return
        e.f = f; e.str = Js.toFixed(curVal(f), if (f == "ang") 1 else if (f == "hoj" || f == "esc") 0 else 2); e.fresh = true; alUi()
    }

    /** Qué extremo queda fijo (Inicio = "a", Final = "b"). */
    fun elegirAncla(a: String) {
        val e = ed ?: return
        if (compat) { e.anc = a; prefs.anc = a; alPrefs(prefs); applyPad(); alUi(); return }
        if (e.tipo == "vano") { if (e.vals.isNotEmpty()) bake(); e.anc = a; setupPad(); render(); alUi(); return }
        if (e.tipo == "local" || e.tipo == "nivel" || e.tipo == "mueble" || e.tipo == "cuarto" || e.tipo == "radio" || e.tipo == "diag" || e.tipo == "paralelo") return
        if (e.anclaForzada != null || e.bloqueado) return // #28: el extremo pegado manda
        e.anc = a; if (e.vals.isNotEmpty()) { marcarCambio(); applyPad() } else render(); alUi()
    }

    /** "Vértice" (solo se mueve lo afectado) o "Escuadra" (conserva los ángulos). */
    fun elegirAjuste(a: String) {
        prefs.ajuste = a; alPrefs(prefs); val e = ed
        if (e != null && e.vals.isNotEmpty()) applyPad(); alUi()
    }

    /** Junto a la cota, sin tapar el lado que editas. */
    fun placePad() {
        val pw = padW; val ph = padH; val m = 12.0; val topM = if (W <= 820) 124.0 else 72.0; val botM = 70.0
        val e = ed ?: return
        val el = if (e.tipo == "nivel" || e.tipo == "mueble" || e.tipo == "cuarto") elems.firstOrNull { it.id == e.vano } else null
        val s = if (el != null) Forma(-1, false, mutableListOf(el.p, Pt(el.x + 1e-3, el.y)), mutableListOf(0.0), mutableListOf(0.0), mutableListOf(false), 0.0) else edS()
        val (a, b, bu) = segAB(s, if (el != null) 0 else e.i)
        class Caja(val x0: Double, val y0: Double, val x1: Double, val y1: Double, val l: Etiqueta?)
        fun box(): Caja {
            val P = segPts(a, b, bu, .05).map { toS(it) }.toMutableList(); val l = labels.firstOrNull { it.id == s.id && it.i == e.i }
            if (l != null) P.add(Pt(l.cx, l.cy))
            val g = if (el != null) 40.0 else 14 + thAt(s, e.i) * view.z / 2
            return Caja(P.minOf { it.x } - g, P.minOf { it.y } - g, P.maxOf { it.x } + g, P.maxOf { it.y } + g, l)
        }
        fun ov(r: Caja, q: Caja) = Js.max(0.0, Js.min(r.x1, q.x1) - Js.max(r.x0, q.x0)) * Js.max(0.0, Js.min(r.y1, q.y1) - Js.max(r.y0, q.y0))
        fun pick(): Pair<Caja, Caja> {
            val B = box(); val L = B.l ?: Etiqueta((B.x0 + B.x1) / 2, (B.y0 + B.y1) / 2, 0.0, 0.0, 0.0, 0, 0, 0.0, -1.0); val gap = 18.0
            val cx = L.cx; val cy = L.cy
            val C = listOf(
                Pt(cx + L.nx * (gap + pw / 2) - pw / 2, cy + L.ny * (gap + ph / 2) - ph / 2),
                Pt(B.x1 + gap, cy - ph / 2), Pt(B.x0 - gap - pw, cy - ph / 2), Pt(cx - pw / 2, B.y1 + gap), Pt(cx - pw / 2, B.y0 - gap - ph),
                Pt(B.x1 + gap, B.y0 - ph / 3), Pt(B.x0 - gap - pw, B.y0 - ph / 3), Pt(B.x1 + gap, B.y1 - ph * 2 / 3), Pt(B.x0 - gap - pw, B.y1 - ph * 2 / 3))
            var best: Caja? = null; var bs = 1e18
            for (q in C) {
                val x = Js.min(Js.max(q.x, m), W - m - pw); val y = Js.min(Js.max(q.y, topM), H - botM - ph)
                val r = Caja(x, y, x + pw, y + ph, null)
                val sc = ov(r, B) * 1e6 + Js.hypot(x + pw / 2 - cx, y + ph / 2 - cy); if (sc < bs) { bs = sc; best = r }
            }
            return best!! to B
        }
        var (best, B) = pick()
        if (ov(best, B) > 0) { // no cabe junto: desplazar el plano lo justo
            val gap2 = 24.0
            val bcx = (B.x0 + B.x1) / 2; val bcy = (B.y0 + B.y1) / 2; val left = bcx > W / 2
            val tx = if (left) (W - pw - m - gap2) / 2 else pw + m + gap2 + (W - pw - m - gap2) / 2
            view.x += tx - bcx; view.y += (topM + H - botM) / 2 - bcy; render(); best = pick().first
        }
        padPos = best.x0 to best.y0
    }

    /** Arrastrar el teclado por su barra. */
    fun moverPad(x: Double, y: Double) { padPos = Js.min(Js.max(x, 0.0), W - padW) to Js.min(Js.max(y, 0.0), H - padH) }

    // ---------- barra ----------
    fun ui() = alUi()

    fun estadoUi(): EstadoUi {
        val s = sel(); val e = ed; val es = e?.let { byId(it.id) }
        val th = if (es != null) thAt(es, e.i) else if (s != null) (if (s.ths.all { it == s.ths[0] }) s.ths[0] else -1.0) else curTh
        var txt: String? = null
        val lado = if (s != null) selLado?.takeIf { it < segN(s) } else null
        val punto = if (s != null) selPunto?.takeIf { it < s.pts.size } else null
        val vano = if (s != null && !compat) selVano?.let { s.vanos.getOrNull(it) } else null
        if (s != null) {
            val u = s.ths.all { it == s.ths[0] }
            txt = if (compat) (if (u) (if (s.ths[0] != 0.0) "Muro ${Js.numToString(Js.round(s.ths[0] * 100))} cm" else "Línea") else "Muros mixtos") +
                (if (s.closed) " · cerrado" else "") + " · ${segN(s)} lados"
            else if (vano != null) "${Vano.nombre(vano.tipo)} ${Js.toFixed(vano.ancho, 2)} m" +
                (if (Vano.esVentana(vano.tipo)) (if (vano.sinAntepecho) " · sin antepecho" else if (vano.alfeizar > 0) " · antepecho ${Js.toFixed(vano.alfeizar, 2)}" else "") else "") +
                (if (vano.sinCerramiento) " · sin cerramiento" else if (vano.dintel > 0) (if (Vano.esVentana(vano.tipo)) " · cerramiento " else " · h ") + Js.toFixed(vano.dintel, 2) else "") +
                (if ((vano.tipo == "corrediza" || vano.tipo == "vcorrediza") && vano.hojas > 0) " · ${vano.hojas} hojas" else "")
            else if (s.libre && punto == null) "A mano alzada · ≈ ${Js.toFixed(dense(s, .05).zipWithNext { a, b -> D(a, b) }.sum() + (if (s.closed) D(s.pts.last(), s.pts[0]) else 0.0), 2)} m" +
                (if (s.ths[0] != 0.0) " · muro ${Js.numToString(Js.round(s.ths[0] * 100))} cm" else "")
            else if (punto != null) (if (s.libre) "Punta" else "Punto ${punto + 1} de ${s.pts.size}")
            else if (s.esObjeto) Forma.nombreUso(s.uso(0)) + (if (s.alt(0) > 0) " · h ${Js.toFixed(s.alt(0), 2)}" else "")
            else if (lado != null) (if (s.uso(lado).isNotEmpty()) Forma.nombreUso(s.uso(lado)) + " ${Js.numToString(Js.round(thAt(s, lado) * 100))} cm" else if (thAt(s, lado) != 0.0) "Muro ${Js.numToString(Js.round(thAt(s, lado) * 100))} cm" else "Línea") +
                (if (s.alt(lado) > 0) " · h ${Js.toFixed(s.alt(lado), 2)}" else "") + " · lado ${lado + 1} de ${segN(s)}"
            else (if (s.nombre.isNotEmpty()) s.nombre + " · " else "") +
                (if (u) (if (s.ths[0] != 0.0) "Muro ${Js.numToString(Js.round(s.ths[0] * 100))} cm" else "Línea") else "Grosores mixtos") +
                (if (s.closed && s.nombre.isEmpty()) " · cerrado" else "") + " · ${segN(s)} lados"
        }
        val thSel = if (es == null && s != null && lado != null) thAt(s, lado) else th
        val ref = if (es != null) es.ref(e.i) else if (s != null && lado != null) s.ref(lado) else if (s != null) (if (s.refs.all { it == s.ref(0) }) s.ref(0) else null) else curRef
        colocando?.let { c -> if (e == null) return EstadoUi(tool, curTh, undoS.isNotEmpty(), redoS.isNotEmpty(), true,
            textoColocar(c), curRef, modoSel = "colocar", colocando = c) }
        if (s == null && el0() == null && e == null) cuartoElegido()?.let { L ->
            return EstadoUi(tool, curTh, undoS.isNotEmpty(), redoS.isNotEmpty(), true,
                (if (L.nombre.isNotEmpty()) L.nombre + " · " else "Cuarto · ") + "${Js.toFixed(L.area, 2)} m²" + (if (L.altura > 0) " · h ${Js.toFixed(L.altura, 2)}" else ""),
                curRef, modoSel = "cuarto", esLocal = true, colocando = colocando) }
        val el = selElemento()
        if (el != null && s == null) return EstadoUi(tool, curTh, undoS.isNotEmpty(), redoS.isNotEmpty(), e == null, textoElem(el), curRef,
            modoSel = "elem", elem = el.tipo, elemFoto = el.foto.isNotEmpty(), elemClave = el.clave, colocando = colocando)
        return EstadoUi(tool, thSel, undoS.isNotEmpty(), redoS.isNotEmpty(), s != null && e == null, txt, ref, s != null && !s.closed && hasWall(s),
            modoSel = if (vano != null) "vano" else if (punto != null) "punto" else if (lado != null) "uno" else "todo",
            puedeBorrarPunto = punto != null && s != null && s.pts.size > (if (s.closed) 3 else 2),
            puedeVano = !compat && esPlanta && s != null && !s.libre && vano == null && punto == null && ladoParaVano(s) != null,
            esLocal = !compat && esPlanta && s != null && s.closed && vano == null && punto == null,
            vanoAbatible = vano != null && (vano.tipo == "puerta" || vano.tipo == "doble"), colocando = colocando,
            puedeAlargar = !compat && s != null && vano == null && e == null && puntasAlargables(s, punto).isNotEmpty(),
            puedeRedondear = !compat && s != null && punto != null && e == null && esEsquinaRecta(s, punto),
            puedeEsquina = !compat && s != null && punto != null && e == null && parejaEsquina(s, punto) != null,
            puedeDiagonal = !compat && s != null && punto != null && e == null && s.closed && s.pts.size == 4,
            puedeSeparar = !compat && s != null && punto != null && e == null && (s.closed || (punto > 0 && punto < s.pts.size - 1)),
            esLibre = !compat && s != null && s.libre && punto == null && vano == null,
            usoSel = if (s == null || compat) "" else if (s.esObjeto) s.uso(0) else lado?.let { s.uso(it) } ?: (s.uso(0).takeIf { u -> (0 until segN(s)).all { s.uso(it) == u } } ?: ""),
            cerrado = s != null && s.closed && !s.libre,
            chico = s != null && s.closed && !s.libre && s.pts.let { P -> (P.maxOf { it.x } - P.minOf { it.x }) <= 1.2 && (P.maxOf { it.y } - P.minOf { it.y }) <= 1.2 },
            ladoRecto = s != null && !s.libre && ((lado ?: ladoTocado).let { j -> j < segN(s) && Js.o0(s.bulge.getOrNull(j)) == 0.0 }))
    }

    fun elegirHerramienta(t: String) { tool = t; if (t != "pen") { selId = null; selElem = null; colocando = null; render() }; ui() }

    fun elegirGrosor(v: Double) {
        curTh = v
        val e = ed
        if (e != null && (e.tipo == "nivel" || e.tipo == "mueble" || e.tipo == "cuarto")) { ui(); return }
        if (e != null) { if (!compat) marcarCambio(); bake(); edS().ths[e.i] = v; e.base = snap(); setupPad(); render(); ui(); return } // grosor del lado que editas
        val s = sel()
        val j = selLado?.takeIf { s != null && it < segN(s) }
        if (s != null && j != null) { if (thAt(s, j) != v) { commit(); while (s.ths.size < segN(s)) s.ths.add(thAt(s, 0)); s.ths[j] = v; changed() } else ui(); return }
        if (s != null && s.ths.any { it != v }) { commit(); s.ths = s.ths.map { v }.toMutableList(); changed() } else ui()
    }

    /** Línea de referencia: al trazo nuevo, al lado en edición o a todo el trazo seleccionado. */
    fun elegirRef(r: String) {
        curRef = r
        val e = ed
        if (e != null && (e.tipo == "nivel" || e.tipo == "mueble" || e.tipo == "cuarto")) { ui(); return }
        if (e != null) { marcarCambio(); bake(); val s = edS(); while (s.refs.size < segN(s)) s.refs.add("c"); s.refs[e.i] = r; e.base = snap(); setupPad(); render(); ui(); return }
        val s = sel()
        val j = selLado?.takeIf { s != null && it < segN(s) }
        if (s != null && j != null) { if (s.ref(j) != r) { commit(); while (s.refs.size < segN(s)) s.refs.add("c"); s.refs[j] = r; changed() } else ui(); return }
        if (s != null && s.refs.any { it != r }) { commit(); s.refs = MutableList(segN(s)) { r }; changed() } else ui()
    }

    /** "⇄ Cambiar cara" de un trazo abierto: el muro crece hacia el otro lado. */
    fun cambiarCara() {
        val s = sel() ?: return; if (s.closed) return
        commit(); val eff = ladoInterior(s); s.cara = if (eff == 0) 1 else -eff; changed()
    }

    fun deshacer() { if (ed != null) closePad(false); if (undoS.isEmpty()) return; redoS.add(snap()); restaurar(undoS.removeAt(undoS.size - 1)); selId = null; selElem = null; changed() }
    fun rehacer() { if (!compat && ed != null) closePad(true); if (redoS.isEmpty()) return; undoS.add(snap()); restaurar(redoS.removeAt(redoS.size - 1)); selId = null; selElem = null; changed() }
    fun borrarSeleccion() { val s = sel() ?: return; commit(); shapes = shapes.filter { it !== s }.toMutableList(); selId = null; changed() }
    fun quitarSeleccion() {
        if (colocando != null) colocando = null
        else if (selCuarto != null) selCuarto = null
        else if (selElem != null) selElem = null
        else if (!compat && (selLado != null || selPunto != null || selVano != null)) { selLado = null; selPunto = null; selVano = null } else selId = null
        ui(); render() }

    /** Lado recto donde va una puerta o ventana nueva: el elegido o el tocado. */
    private fun ladoParaVano(s: Forma): Int? {
        val j = (selLado ?: ladoTocado).takeIf { it < segN(s) } ?: return null
        return if (Js.o0(s.bulge.getOrNull(j)) == 0.0 && segLen(s, j) > .3) j else null
    }

    /** Pone una puerta, ventana o vano en el lado tocado, centrado donde se tocó, y abre el teclado con su ancho. */
    fun agregarVano(tipo: String) {
        val s = sel() ?: return; val j = ladoParaVano(s) ?: return
        val (a, b) = segAB(s, j); val L = D(a, b)
        val ancho = Js.min(Vano.TIPOS.firstOrNull { it.first == tipo }?.third ?: .9, L)
        val w = toqueW ?: Pt((a.x + b.x) / 2, (a.y + b.y) / 2)
        val ux = (b.x - a.x) / L; val uy = (b.y - a.y) / L
        val d = Js.min(Js.max((w.x - a.x) * ux + (w.y - a.y) * uy, ancho / 2), L - ancho / 2)
        // abre hacia adentro del cuarto (o hacia donde se tocó, en un muro suelto)
        val si = ladoInterior(s); val lado = (w.x - a.x) * -uy + (w.y - a.y) * ux
        val abre = if (si != 0) si else if (lado >= 0) 1 else -1
        commit()
        s.vanos.add(Vano(j, d, ancho, tipo, abre, 1, if (Vano.esVentana(tipo)) .90 else 0.0, if (tipo == "vano") 0.0 else 2.10))
        selLado = null; selPunto = null; selVano = s.vanos.size - 1
        changed(); medirVano()
    }

    /** Cambia hacia qué lado abre la puerta. */
    fun abatirVano() { val s = sel() ?: return; val k = selVano ?: return; val v = s.vanos.getOrNull(k) ?: return
        commit(); s.vanos[k] = v.copy(abre = -v.abre); changed() }

    /** Cambia de qué lado está la bisagra. */
    /** 2.15: cambia la puerta por ventana, hueco, etc., en el mismo lugar (conserva el ancho si cabe). */
    fun cambiarTipoVano(tipo: String) { val s = sel() ?: return; val k = selVano ?: return; val v = s.vanos.getOrNull(k) ?: return
        if (v.tipo == tipo) return
        commit(); s.vanos[k] = v.copy(tipo = tipo, alfeizar = if (Vano.esVentana(tipo)) (v.alfeizar.takeIf { it > 0 } ?: .90) else 0.0,
            dintel = if (tipo == "vano") v.dintel else (v.dintel.takeIf { it > 0 } ?: 2.10)); changed() }

    fun manoVano() { val s = sel() ?: return; val k = selVano ?: return; val v = s.vanos.getOrNull(k) ?: return
        commit(); s.vanos[k] = v.copy(mano = -v.mano); changed() }

    fun borrarVano() { val s = sel() ?: return; val k = selVano ?: return; if (k >= s.vanos.size) return
        commit(); s.vanos.removeAt(k); selVano = null; changed() }

    /** Nombre del local elegido (si ya hay otro igual, se numera). */
    fun nombrarLocal(nombre: String) {
        if (sel() == null) { cuartoElegido()?.let { L -> nombrarCuarto(L, nombre) }; return }
        val s = sel() ?: return; if (!s.closed) return
        val n = nombre.trim().take(60); val libre = if (n.isEmpty()) "" else nombreLibre(n, shapes, s)
        if (libre == s.nombre) return
        commit(); s.nombre = libre; changed()
    }

    /** Nombre de un cuarto que sale de partir un trazo cerrado: va en un elemento "local" dentro del cuarto. */
    private fun nombrarCuarto(L: Local, nombre: String) {
        val n = nombre.trim().take(60)
        val usados = locales().filter { it !== L }.map { it.nombre }.toSet() + shapes.map { it.nombre }
        val libre = if (n.isEmpty() || n !in usados) n else { var k = 2; while ("$n $k" in usados) k++; "$n $k" }
        if (libre == L.nombre) return
        commit()
        val e = L.elem
        if (e != null) { val k = elems.indexOfFirst { it.id == e.id }; if (libre.isEmpty() && e.valor <= 0) elems.removeAt(k) else elems[k] = e.copy(texto = libre) }
        else if (libre.isNotEmpty()) elems.add(Elemento(nuevoIdElem(), "local", L.punto.x, L.punto.y, texto = libre))
        changed()
    }

    /** Nombre del local elegido (trazo cerrado o cuarto), para el menú. */
    fun nombreLocalElegido(): String = sel()?.takeIf { it.closed }?.nombre ?: cuartoElegido()?.nombre ?: ""

    // ---------- notas, símbolos, ejes y niveles ----------
    private fun el0() = selElemento()
    fun selElemento(): Elemento? = selElem?.let { id -> elems.firstOrNull { it.id == id } }
    private fun nuevoIdElem() = (elems.maxOfOrNull { it.id } ?: 0) + 1
    /** Número de una nota (en el orden en que se pusieron). */
    fun numeroNota(e: Elemento) = elems.filter { it.tipo == "nota" }.sortedBy { it.id }.indexOfFirst { it.id == e.id } + 1

    fun textoElem(e: Elemento): String = when (e.tipo) {
        "nota" -> "Nota ${numeroNota(e)}" + (if (e.texto.isNotEmpty()) " · " + e.texto.lineSequence().first().let { if (it.length > 28) it.take(27) + "…" else it } else "")
        "simbolo" -> Simbolos.de(e.clave)?.nombre ?: "Símbolo"
        "eje" -> "Eje ${e.texto}"
        "mueble" -> if (Escaleras.es(e.clave)) Escaleras.texto(e) else (Muebles.de(e.clave)?.nombre ?: "Mueble") + " ${Js.toFixed(e.ancho, 2)} × ${Js.toFixed(e.fondo, 2)}"
        "terreno" -> "Terreno ±0.00 · ${Js.toFixed(D(e.p, e.p2), 2)} m"
        "nivelz" -> "Nivel " + NivelesZ.texto(NivelesZ.valor(elems, e)) + (if (elems.none { it.tipo == "terreno" } && NivelesZ.esReferencia(elems, e)) " · referencia" else "")
        "corte" -> "Corte ${e.texto}–${e.texto}′"
        "local" -> e.texto.ifEmpty { "Local" }
        else -> Elemento.textoNivel(e.valor)
    }

    /** Lo que pondrá el siguiente toque (o trazo, si es un eje). null lo cancela. */
    fun prepararColocar(que: String?) {
        if (ed != null) closePad(true)
        colocando = que; selId = null; selElem = null; selCuarto = null
        if (tool != "pen") tool = "pen"
        when {
            que == null -> {}
            que in Elemento.LINEALES -> alAviso(avisoTrazar(que))
            que == "nivelz" -> alAviso(if (elems.any { it.tipo == "terreno" || it.tipo == "nivelz" }) "Toca a la altura del nivel · se ajusta a la línea cercana" else "Toca donde va el nivel ±0.00 · o traza antes la línea de terreno")
            que.startsWith("mueble:") -> { val k = que.substringAfter(':')
                // la barra ya dice «Toca donde va»; el aviso solo agrega cómo se acomoda
                alAviso(if (Muebles.pegaAMuro(k)) "Se pega al muro más cercano, de frente al cuarto" else if (Muebles.seApoya(k)) "Se apoya en el piso más cercano" else textoColocar(que)) }
            else -> alAviso(textoColocar(que))
        }
        ui(); render()
    }

    /** Qué dice la barra mientras se coloca [c]. */
    /**
     * 2.16: cuarto o muro por medidas: aparece donde se tocó (cuarto de 3 × 3 con la esquina ahí, muro de 3 m hacia la
     * derecha) con el grosor del lápiz, y se abre el teclado en su primer lado; «Siguiente» recorre los demás.
     */
    private fun porMedidas(w: Pt, que: String) {
        colocando = null
        val r = if (que == "cuarto") Reconocido(mutableListOf(w, Pt(w.x + 3, w.y), Pt(w.x + 3, w.y + 3), Pt(w.x, w.y + 3)), MutableList(4) { 0.0 }, true)
            else Reconocido(mutableListOf(w, Pt(w.x + 3, w.y)), mutableListOf(0.0), false)
        commit(); val s = soltar(r); changed()
        alAviso(if (que == "cuarto") "Escribe cada lado · «›» pasa al siguiente" else "Escribe el largo · en Ángulo, su dirección")
        openPad(s.id, 0)
    }

    /** 2.15: puerta, ventana o hueco desde la biblioteca: se toca el muro donde va (Rafael: «inserción de vanos en el muro»). */
    private fun ponerVanoEn(q: Pt, tipo: String) {
        val h = hitLado(q.x, q.y)
        if (h == null || Js.o0(h.first.bulge.getOrNull(h.second)) != 0.0 || segLen(h.first, h.second) <= .3) {
            alAviso("Toca un muro recto para poner: " + Vano.nombre(tipo).lowercase()); return }
        colocando = null
        selId = h.first.id; selLado = null; selPunto = null; selVano = null; ladoTocado = h.second; toqueW = toW(q)
        agregarVano(tipo)
    }

    fun textoColocar(c: String): String = when {
        c.startsWith("paralelo:") -> "Toca el muro o la línea paralela"
        c.startsWith("vano:") -> "Toca el muro donde va: " + Vano.nombre(c.substringAfter(':')).lowercase()
        c == "medida:cuarto" -> "Toca donde va la esquina del cuarto"
        c == "medida:muro" -> "Toca donde empieza el muro"
        c in Elemento.LINEALES -> avisoTrazar(c).substringBefore(',')
        c == "nota" -> "Toca donde va la nota"
        c == "nivel" || c == "nivelz" -> "Toca donde va el nivel"
        c.startsWith("mueble:") -> "Toca donde va: " + (Muebles.de(c.substringAfter(':'))?.nombre?.lowercase() ?: "el mueble")
        else -> "Toca donde va: " + (Simbolos.de(c.substringAfter(':'))?.nombre?.lowercase() ?: "el símbolo")
    }
    private fun avisoTrazar(c: String) = when (c) {
        "terreno" -> "Traza la línea de terreno con el lápiz, de un extremo al otro"
        "corte" -> "Traza la línea de corte con el lápiz, de un extremo al otro"
        else -> "Traza el eje con el lápiz, de un extremo al otro"
    }

    /** Pone lo que se estaba colocando en el punto [w] (mundo). */
    private fun colocar(que: String, w: Pt) {
        colocando = null
        val id = nuevoIdElem()
        val e = when {
            que == "nota" -> Elemento(id, "nota", w.x, w.y)
            que == "nivel" -> Elemento(id, "nivel", w.x, w.y)
            // el nivel se ajusta a la línea horizontal cercana (piso, losa, pretil): su valor sale exacto
            que == "nivelz" -> Elemento(id, "nivelz", w.x, pisoCercano(w, 16 / view.z, abajo = false, margenX = Js.max(1.5, 160 / view.z)) ?: w.y)
            que.startsWith("simbolo:") -> Simbolos.de(que.substringAfter(':'))?.let { Elemento(id, "simbolo", w.x, w.y, clave = it.clave) }
            que.startsWith("mueble:") -> Muebles.de(que.substringAfter(':'))?.let { m -> val n = Elemento(id, "mueble", w.x, w.y, clave = m.clave, ancho = m.ancho, fondo = m.fondo)
                when { Muebles.pegaAMuro(m.clave) -> pegarAMuro(n)
                    Muebles.seApoya(m.clave) -> pisoCercano(w, m.fondo + Js.max(.6, 40 / view.z), abajo = true, margenX = m.ancho / 2)?.let { y -> n.copy(y = y - m.fondo / 2) } ?: n
                    else -> n } }
            else -> null
        } ?: return
        commit(); elems.add(e); selId = null; selElem = id; zonaCambio = zonaElem(e); zonasCambio = listOf(zonaCambio!!); changed()
        when (e.tipo) { "nota" -> alNota(e); "nivel" -> medirNivel() }
        if (e.tipo == "nivelz") alAviso(if (NivelesZ.esReferencia(elems, e)) "Nivel ±0.00 de referencia · los demás se miden desde aquí"
            else "Nivel " + NivelesZ.texto(NivelesZ.valor(elems, e)) + " · escribe otro valor para moverlo")
    }

    /**
     * Un eje, una línea de terreno o una línea de corte trazados con el lápiz: rectos entre los extremos, a escuadra si
     * casi lo están (el terreno siempre horizontal), con su letra o número.
     */
    private fun ponerLineal(tipo: String, st: List<Muestra>) {
        colocando = null
        var a = toW(Pt(st.first().x, st.first().y)); var b = toW(Pt(st.last().x, st.last().y))
        if (D(a, b) * view.z < 30) { alAviso(when (tipo) { "terreno" -> "La línea de terreno es muy corta"; "corte" -> "La línea de corte es muy corta"; else -> "El eje es muy corto" }); ui(); render(); return }
        val ang = Js.atan2(b.y - a.y, b.x - a.x) * 180 / Math.PI
        val r = ((ang % 90) + 90) % 90
        if (tipo == "terreno") { val y = pisoCercano(Pt((a.x + b.x) / 2, (a.y + b.y) / 2), 16 / view.z, abajo = false, margenX = Js.abs(b.x - a.x) / 2) ?: (a.y + b.y) / 2
            val x0 = Js.min(a.x, b.x); val x1 = Js.max(a.x, b.x); a = Pt(x0, y); b = Pt(x1, y) }
        else if (r < 4 || r > 86) { if (Js.abs(b.x - a.x) >= Js.abs(b.y - a.y)) b = Pt(b.x, a.y) else b = Pt(a.x, b.y) }
        var e = Elemento(nuevoIdElem(), tipo, a.x, a.y, b.x, b.y)
        e = when (tipo) {
            "eje" -> Ejes.normalizar(e).let { it.copy(texto = Ejes.siguiente(elems, Ejes.esVertical(it))) }
            "corte" -> e.copy(texto = Cortes.siguiente(elems))
            else -> e
        }
        commit(); elems.add(e); selId = null; selElem = e.id; zonaCambio = zonaElem(e); zonasCambio = listOf(zonaCambio!!); changed()
        if (tipo == "terreno") alAviso("Terreno ±0.00 · los niveles se miden desde aquí")
        // 2.18 (Rafael: «jamás vi cómo agregar una línea de corte»): el paso que sigue, dicho al ponerla
        if (tipo == "corte") alAviso("Corte ${e.texto} listo · toca «Dibujar corte» para sacarlo en su hoja")
    }

    /**
     * La altura (y del mundo) de la línea horizontal más cercana a [w]: un lado recto horizontal de un trazo (sus caras,
     * si es muro) o una línea de terreno, que pase por x (± [margenX]) y esté a menos de [tol] m. Con [abajo], solo las
     * que están debajo de [w]: el piso donde cae lo que se apoya.
     */
    fun pisoCercano(w: Pt, tol: Double, abajo: Boolean, margenX: Double = .05): Double? {
        var mejor: Double? = null; var bd = tol
        fun probar(a: Pt, b: Pt) {
            if (Js.abs(a.y - b.y) > 1e-3) return
            val x0 = Js.min(a.x, b.x) - margenX; val x1 = Js.max(a.x, b.x) + margenX; if (w.x < x0 || w.x > x1) return
            val y = (a.y + b.y) / 2; val d = if (abajo) (y - w.y).let { if (it < -.02) 1e9 else it } else Js.abs(y - w.y)
            if (d < bd) { bd = d; mejor = y }
        }
        for (e in elems) if (e.tipo == "terreno") probar(e.p, e.p2)
        for (s in shapes) {
            val lineas = if (s.ths.any { it > 0 }) listOf(cara(s, 1, true), cara(s, -1, true)) else listOf(s)
            for (q in lineas) for (j in 0 until segN(q)) { val (a, b, bu) = segAB(q, j); if (bu == 0.0) probar(a, b) }
        }
        return mejor
    }

    /** Zona de pantalla (dp) de un elemento recién puesto, para que la Viwoods lo muestre al instante. */
    private fun zonaElem(e: Elemento): DoubleArray {
        val a = toS(e.p); val b = if (e.tipo in Elemento.LINEALES) toS(e.p2) else a
        val m = when (e.tipo) { "simbolo" -> Js.max(20.0, (Simbolos.de(e.clave)?.radio ?: .3) * view.z + 8); "mueble" -> Muebles.radio(e) * view.z + 40; "eje" -> 40.0; "corte" -> 60.0; "terreno" -> 30.0; else -> 50.0 }
        val extra = when (e.tipo) { "nivel", "nivelz" -> 110.0; "nota" -> 60.0; else -> 0.0 }
        return doubleArrayOf(Js.min(a.x, b.x) - m, Js.min(a.y, b.y) - m, Js.max(a.x, b.x) + m + extra, Js.max(a.y, b.y) + m)
    }

    fun borrarElem() { val e = selElemento() ?: return; commit(); elems.removeAll { it.id == e.id }; selElem = null; changed() }

    /** Gira el símbolo elegido 90°. */
    fun girarElem() { val e = selElemento() ?: return; val k = elems.indexOf(e)
        if (e.tipo == "corte") { commit(); elems[k] = e.copy(rot = if (e.rot == 0.0) 180.0 else 0.0); changed(); return }
        if (e.tipo != "simbolo" && e.tipo != "mueble") return; if (e.tipo == "mueble" && !Muebles.gira(e.clave)) return
        commit(); elems[k] = e.copy(rot = (e.rot + 90) % 360); changed() }

    /** Pone otro símbolo igual al elegido (el siguiente toque lo coloca). */
    fun otroIgual() { val e = selElemento() ?: return; if (e.tipo == "simbolo" || e.tipo == "mueble") prepararColocar("${e.tipo}:${e.clave}") }

    /** Texto y foto de una nota (la interfaz los pide con [alNota]). */
    fun cambiarNota(id: Int, texto: String, foto: String) {
        val k = elems.indexOfFirst { it.id == id }; if (k < 0) return; val e = elems[k]
        val n = e.copy(texto = texto.take(2000), foto = foto)
        if (n == e) return
        commit(); elems[k] = n; changed()
    }

    fun editarNota() { selElemento()?.takeIf { it.tipo == "nota" }?.let { alNota(it) } }

    /** Nombre del eje elegido ("A", "2", "A'"…). */
    fun nombrarEje(t: String) {
        val e = selElemento() ?: return; if (e.tipo != "eje" && e.tipo != "corte") return
        val n = t.trim().take(6); if (n.isEmpty() || n == e.texto) return
        commit(); elems[elems.indexOf(e)] = e.copy(texto = n); changed()
    }

    /**
     * Un mueble recién puesto se pega al muro más cercano (a menos de 70 cm): respaldo contra la cara del muro,
     * de frente al cuarto y sin salirse del lado.
     */
    private fun pegarAMuro(e: Elemento): Elemento {
        var mejor: Elemento? = null; var bd = .7
        for (s in shapes) { val ej = ejeReal(s, true)
            for (j in 0 until segN(s)) { val (a, b, bu) = segAB(ej, j); if (bu != 0.0) continue
                val L = D(a, b); if (L < 1e-6) continue
                val u = Pt((b.x - a.x) / L, (b.y - a.y) / L); val t = (e.x - a.x) * u.x + (e.y - a.y) * u.y
                if (t < -.1 || t > L + .1) continue
                val pie = Pt(a.x + u.x * t, a.y + u.y * t); val d = D(pie, e.p); val th = thAt(s, j) / 2
                if (d - th >= bd) continue
                val lado = if ((e.x - pie.x) * -u.y + (e.y - pie.y) * u.x >= 0) 1.0 else -1.0
                val n = Pt(-u.y * lado, u.x * lado)
                val tt = if (L >= e.ancho) Js.min(Js.max(t, e.ancho / 2), L - e.ancho / 2) else L / 2
                val c = Pt(a.x + u.x * tt + n.x * (th + e.fondo / 2), a.y + u.y * tt + n.y * (th + e.fondo / 2))
                var rot = Js.atan2(-n.x, n.y) * 180 / Math.PI; rot = ((rot % 360) + 360) % 360
                bd = d - th; mejor = e.copy(x = c.x, y = c.y, rot = Js.round(rot * 1e6) / 1e6)
            } }
        return mejor ?: e
    }

    /** Teclado flotante para las medidas (ancho y fondo) del mueble elegido. */
    fun medirMueble() {
        val e = selElemento() ?: return; if (e.tipo != "mueble") return
        if (ed != null) closePad(true)
        ed = Edicion(-1, 0, snap(), snap(), "anc", LinkedHashMap(), "", true, "a").apply { guardado = false; tipo = "mueble"; vano = e.id }
        setupPad(); padVisible = true; render(); placePad(); ui()
    }

    /** El espacio del catálogo de muebles que le toca al local elegido (por su nombre), o null. */
    fun espacioDelLocal(): String? = Muebles.espacioDe(nombreLocalElegido())?.nombre

    /** Área de los closets cuyo centro cae dentro del local [s]. */
    fun areaClosets(s: Forma): Double { if (!s.closed) return 0.0; return areaClosetsEn(dense(s, .05)) }
    fun areaClosetsEn(P: List<Pt>): Double = elems.filter { it.tipo == "mueble" && Muebles.esCloset(it.clave) && dentroDe(it.p, P) }.sumOf { it.ancho * it.fondo }
    private fun dentroDe(q: Pt, P: List<Pt>): Boolean { var c = false; var j = P.size - 1
        for (i in P.indices) { val a = P[i]; val b = P[j]; if ((a.y > q.y) != (b.y > q.y) && q.x < (b.x - a.x) * (q.y - a.y) / (b.y - a.y) + a.x) c = !c; j = i }
        return c }

    /** Teclado flotante para el valor del nivel elegido. */
    fun medirNivel() {
        val e = selElemento() ?: return; if (e.tipo != "nivel" && e.tipo != "nivelz") return
        if (ed != null) closePad(true)
        ed = Edicion(-1, 0, snap(), snap(), "niv", LinkedHashMap(), "", true, "a").apply { guardado = false; tipo = "nivel"; vano = e.id }
        setupPad(); padVisible = true; render(); placePad(); ui()
    }

    /** El elemento bajo un punto de pantalla (el de encima gana). */
    fun hitElem(x: Double, y: Double): Elemento? {
        if (compat) return null
        val q = Pt(x, y); var best: Elemento? = null; var bd = 1e18
        for (e in elems.asReversed()) {
            val p = toS(e.p)
            val d = when (e.tipo) {
                "local" -> 1e9
                "terreno" -> distSeg(q, p, toS(e.p2)) - 9
                "nivelz" -> if (q.x > p.x - 12 && q.x < p.x + 78 && q.y > p.y - 24 && q.y < p.y + 6) -.5 else 1e9
                "corte" -> { val b = toS(e.p2); val u = ejeU(e)
                    Js.min(distSeg(q, p, b) - 8, Js.min(D(q, Pt(p.x - u.x * 20, p.y - u.y * 20)), D(q, Pt(b.x + u.x * 20, b.y + u.y * 20))) - 18) }
                "nota" -> D(q, Pt(p.x, p.y - 17)) - 16
                "nivel" -> Js.min(D(q, p) - 14, if (q.x > p.x && q.x < p.x + 110 && Js.abs(q.y - p.y + 10) < 12) 0.0 else 1e9)
                "eje" -> { val u = ejeU(e); val g = Pt(p.x - u.x * 15, p.y - u.y * 15)
                    Js.min(D(q, g) - 16, distSeg(q, p, toS(e.p2)) - 6) }
                // 2.21: lo visto de un mueble en un corte o fachada sale de la planta: no se elige ni se mueve
                "mueble" -> if (e.clave == Volumenes.VISTA) 1e9 else { val a = -e.rot * Math.PI / 180; val w = toW(q); val dx = w.x - e.x; val dy = w.y - e.y
                    val lx = dx * Js.cos(a) - dy * Js.sin(a); val ly = dx * Js.sin(a) + dy * Js.cos(a); val t = 8 / view.z
                    if (Js.abs(lx) <= e.ancho / 2 + t && Js.abs(ly) <= e.fondo / 2 + t) -1.0 else 1.0 }
                else -> { val sb = Simbolos.de(e.clave); D(q, p) - Js.max(14.0, (sb?.radio ?: .3) * view.z) }
            }
            if (d <= 0 && d < bd) { bd = d; best = e; if (d < -1e8) break }
        }
        return best
    }
    private fun ejeU(e: Elemento): Pt { val L = D(e.p, e.p2).let { if (it < 1e-9) 1.0 else it }; return Pt((e.x2 - e.x) / L, (e.y2 - e.y) / L) }
    private fun distSeg(q: Pt, a: Pt, b: Pt): Double {
        val dx = b.x - a.x; val dy = b.y - a.y; val l2 = dx * dx + dy * dy
        val t = if (l2 < 1e-12) 0.0 else Js.min(1.0, Js.max(0.0, ((q.x - a.x) * dx + (q.y - a.y) * dy) / l2))
        return D(q, Pt(a.x + dx * t, a.y + dy * t))
    }

    /** La otra planta en gris, debajo de todo: caras de los muros (o la línea) sin rayado ni cotas. */
    private fun pintarCalco(c: Lienzo) {
        c.strokeStyle("#c4c4c4"); c.lineWidth(1.3); c.lineCap("round"); c.lineJoin("round")
        fun poli(P: Poli) { val Q = dense(P, 4 / view.z).map { toS(it) }; if (Q.size < 2) return
            c.beginPath(); ringPath(c, Q); if (P.closed) c.closePath(); c.stroke() }
        for (o in calco) {
            if (o.ths.any { it > 0 }) { poli(cara(o, 1, true)); poli(cara(o, -1, true)) } else poli(o)
        }
    }

    private fun pintarElementos(c: Lienzo) {
        val font = "\"Architects Daughter\",cursive"
        val sel = selElem
        // cotas entre ejes paralelos (con las cotas visibles)
        if (prefs.cotas && !rapido) {
            c.strokeStyle("#555"); c.lineWidth(1.0)
            for (k in Ejes.cotas(elems, 44 / view.z)) {
                val A = toS(k.a); val B = toS(k.b); val L = D(A, B); if (L < 20) continue
                val ux = (B.x - A.x) / L; val uy = (B.y - A.y) / L
                c.beginPath(); c.moveTo(A.x - ux * 6, A.y - uy * 6); c.lineTo(B.x + ux * 6, B.y + uy * 6)
                for (q in listOf(A, B)) { c.moveTo(q.x - 3 * (ux - uy), q.y - 3 * (uy + ux)); c.lineTo(q.x + 3 * (ux - uy), q.y + 3 * (uy + ux)) }
                c.stroke()
                val t = Js.toFixed(D(k.a, k.b), 2); c.font("13px $font"); val tw = c.measureText(t)
                var ang = Js.atan2(uy, ux); if (ang > Math.PI / 2 - 1e-3) ang -= Math.PI else if (ang <= -Math.PI / 2 - 1e-3) ang += Math.PI
                val m = Pt((A.x + B.x) / 2 - uy * 10, (A.y + B.y) / 2 + ux * 10)
                c.save(); c.translate(m.x, m.y); c.rotate(ang)
                c.fillStyle("rgba(255,255,255,.88)"); c.fillRect(-tw / 2 - 3, -9.0, tw + 6, 18.0)
                c.fillStyle("#333"); c.textAlign("center"); c.textBaseline("middle"); c.fillText(t, 0.0, 1.0); c.restore()
            }
        }
        for (e in elems) {
            val p = toS(e.p); val elegido = e.id == sel
            when (e.tipo) {
                "eje" -> {
                    val q = toS(e.p2); val u = ejeU(e); val r = 15.0; val g = Pt(p.x - u.x * r, p.y - u.y * r)
                    c.strokeStyle(if (elegido) "#000" else "#666"); c.lineWidth(if (elegido) 1.6 else 1.0); c.setLineDash(listOf(16.0, 4.0, 3.0, 4.0))
                    c.beginPath(); c.moveTo(p.x, p.y); c.lineTo(q.x, q.y); c.stroke(); c.setLineDash(emptyList())
                    c.beginPath(); c.arc(g.x, g.y, r, 0.0, 7.0); c.fillStyle(if (elegido) "#000" else "#fff"); c.fill()
                    c.strokeStyle("#111"); c.lineWidth(1.8); c.stroke()
                    c.font("700 15px $font"); c.fillStyle(if (elegido) "#fff" else "#111"); c.textAlign("center"); c.textBaseline("middle"); c.fillText(e.texto, g.x, g.y + 1)
                }
                "nivel" -> {
                    // círculo partido en cuartos, dos rellenos, y el texto a la derecha
                    val r = 7.0
                    c.fillStyle("#fff"); c.beginPath(); c.arc(p.x, p.y, r, 0.0, 7.0); c.fill()
                    c.fillStyle("#111"); for (a0 in listOf(-Math.PI / 2, Math.PI / 2)) { c.beginPath(); c.moveTo(p.x, p.y); c.arc(p.x, p.y, r, a0, a0 + Math.PI / 2); c.closePath(); c.fill() }
                    c.strokeStyle("#111"); c.lineWidth(1.4); c.beginPath(); c.arc(p.x, p.y, r, 0.0, 7.0); c.stroke()
                    c.beginPath(); c.moveTo(p.x + r, p.y); c.lineTo(p.x + r + 92, p.y); c.stroke()
                    c.font("700 13px $font"); c.textAlign("left"); c.textBaseline("alphabetic"); c.fillStyle("#111"); c.fillText(Elemento.textoNivel(e.valor), p.x + r + 4, p.y - 4)
                    if (elegido) { c.strokeStyle("rgba(0,0,0,.25)"); c.lineWidth(10.0); c.beginPath(); c.moveTo(p.x - r, p.y); c.lineTo(p.x + r + 92, p.y); c.stroke() }
                }
                "terreno" -> {
                    // línea de terreno: gruesa, con el achurado de tierra abajo y N.T. ±0.00
                    val q = toS(e.p2)
                    if (elegido) { c.strokeStyle("rgba(0,0,0,.16)"); c.lineWidth(14.0); c.lineCap("round"); c.beginPath(); c.moveTo(p.x, p.y); c.lineTo(q.x, q.y); c.stroke() }
                    c.strokeStyle("#555"); c.lineWidth(1.0); c.lineCap("butt"); c.beginPath()
                    var x = Js.min(p.x, q.x) + 6; while (x < Js.max(p.x, q.x) - 2) { c.moveTo(x, p.y + 1); c.lineTo(x - 7, p.y + 8); x += 9 }
                    c.stroke()
                    c.strokeStyle("#111"); c.lineWidth(2.4); c.lineCap("round"); c.beginPath(); c.moveTo(p.x, p.y); c.lineTo(q.x, q.y); c.stroke()
                    c.font("700 12px $font"); c.fillStyle("#111"); c.textAlign("left"); c.textBaseline("alphabetic"); c.fillText("N.T. ±0.00", Js.min(p.x, q.x), p.y - 6)
                }
                "nivelz" -> {
                    // nivel de alzado: triángulo con la punta en la línea, medio relleno, y su altura exacta
                    if (elegido) { c.fillStyle("rgba(0,0,0,.14)"); c.fillRect(p.x - 14, p.y - 24, 92.0, 30.0) }
                    c.strokeStyle("#111"); c.lineWidth(1.2); c.beginPath(); c.moveTo(p.x - 12, p.y); c.lineTo(p.x + 74, p.y); c.stroke()
                    c.fillStyle("#fff"); c.beginPath(); c.moveTo(p.x - 7, p.y - 12); c.lineTo(p.x + 7, p.y - 12); c.lineTo(p.x, p.y); c.closePath(); c.fill()
                    c.fillStyle("#111"); c.beginPath(); c.moveTo(p.x - 7, p.y - 12); c.lineTo(p.x, p.y - 12); c.lineTo(p.x, p.y); c.closePath(); c.fill()
                    c.lineWidth(1.4); c.beginPath(); c.moveTo(p.x - 7, p.y - 12); c.lineTo(p.x + 7, p.y - 12); c.lineTo(p.x, p.y); c.closePath(); c.stroke()
                    c.font("700 13px $font"); c.textAlign("left"); c.textBaseline("alphabetic"); c.fillStyle("#111")
                    c.fillText(NivelesZ.texto(NivelesZ.valor(elems, e)), p.x + 11, p.y - 4)
                }
                "corte" -> {
                    // línea de corte: trazo y punto fino, extremos gruesos, flechas hacia donde se mira y la letra
                    val q = toS(e.p2); val u = ejeU(e); val sgn = if (e.rot == 0.0) 1.0 else -1.0; val n = Pt(-u.y * sgn, u.x * sgn)
                    if (elegido) { c.strokeStyle("rgba(0,0,0,.16)"); c.lineWidth(16.0); c.lineCap("round"); c.beginPath(); c.moveTo(p.x, p.y); c.lineTo(q.x, q.y); c.stroke() }
                    c.strokeStyle("#555"); c.lineWidth(1.0); c.setLineDash(listOf(16.0, 4.0, 3.0, 4.0)); c.beginPath(); c.moveTo(p.x, p.y); c.lineTo(q.x, q.y); c.stroke(); c.setLineDash(emptyList())
                    c.strokeStyle("#111"); c.lineWidth(4.0); c.lineCap("butt")
                    val L = D(p, q); val g = Js.min(26.0, L / 3)
                    c.beginPath(); c.moveTo(p.x, p.y); c.lineTo(p.x + u.x * g, p.y + u.y * g); c.moveTo(q.x, q.y); c.lineTo(q.x - u.x * g, q.y - u.y * g); c.stroke()
                    for (k in listOf(p, q)) {
                        val f = Pt(k.x + n.x * 22, k.y + n.y * 22)
                        c.lineWidth(1.6); c.beginPath(); c.moveTo(k.x, k.y); c.lineTo(f.x, f.y); c.stroke()
                        c.fillStyle("#111"); c.beginPath(); c.moveTo(f.x + n.x * 4, f.y + n.y * 4); c.lineTo(f.x - n.x * 7 + u.x * 5, f.y - n.y * 7 + u.y * 5); c.lineTo(f.x - n.x * 7 - u.x * 5, f.y - n.y * 7 - u.y * 5); c.closePath(); c.fill()
                    }
                    val ga = Pt(p.x - u.x * 20, p.y - u.y * 20); val gb = Pt(q.x + u.x * 20, q.y + u.y * 20)
                    c.font("700 15px $font"); c.textAlign("center"); c.textBaseline("middle")
                    for ((k, t) in listOf(ga to e.texto, gb to e.texto + "′")) {
                        c.beginPath(); c.arc(k.x, k.y, 13.0, 0.0, 7.0); c.fillStyle(if (elegido) "#000" else "#fff"); c.fill(); c.strokeStyle("#111"); c.lineWidth(1.6); c.stroke()
                        c.fillStyle(if (elegido) "#fff" else "#111"); c.fillText(t, k.x, k.y + 1)
                    }
                    c.lineCap("round")
                }
                "nota" -> {
                    // pin: círculo con el número y una punta hacia el punto
                    val cy = p.y - 17; val r = 12.0
                    c.fillStyle(if (elegido) "#000" else "#fff"); c.beginPath(); c.moveTo(p.x, p.y); c.lineTo(p.x - 6, cy + 8); c.lineTo(p.x + 6, cy + 8); c.closePath(); c.fill()
                    c.beginPath(); c.arc(p.x, cy, r, 0.0, 7.0); c.fill()
                    c.strokeStyle("#111"); c.lineWidth(1.8); c.beginPath(); c.moveTo(p.x - 6.5, cy + 9.5); c.lineTo(p.x, p.y); c.lineTo(p.x + 6.5, cy + 9.5); c.stroke()
                    c.beginPath(); c.arc(p.x, cy, r, 0.0, 7.0); c.stroke()
                    c.font("700 13px system-ui,sans-serif"); c.fillStyle(if (elegido) "#fff" else "#111"); c.textAlign("center"); c.textBaseline("middle"); c.fillText("${numeroNota(e)}", p.x, cy + 1)
                    if (e.foto.isNotEmpty()) { c.fillStyle("#111"); c.fillRect(p.x + 8, cy - 15, 9.0, 7.0); c.fillStyle("#fff"); c.beginPath(); c.arc(p.x + 12.5, cy - 11.5, 1.8, 0.0, 7.0); c.fill() }
                    if (e.texto.isNotEmpty() && prefs.cotas && !rapido) {
                        val t = e.texto.lineSequence().first().let { if (it.length > 30) it.take(29) + "…" else it }
                        c.font("14px $font"); val tw = c.measureText(t)
                        c.fillStyle("rgba(255,255,255,.88)"); c.fillRect(p.x + r + 4, cy - 10, tw + 6, 20.0)
                        c.fillStyle("#333"); c.textAlign("left"); c.textBaseline("middle"); c.fillText(t, p.x + r + 7, cy + 1)
                    }
                }
                "mueble" -> {
                    if (elegido) { val a = e.ancho / 2 + 6 / view.z; val f = e.fondo / 2 + 6 / view.z
                        c.fillStyle("rgba(0,0,0,.12)"); c.beginPath(); ringPath(c, listOf(Pt(-a, -f), Pt(a, -f), Pt(a, f), Pt(-a, f)).map { toS(Simbolos.mundo(it, e.p, e.rot)) }); c.closePath(); c.fill() }
                    pintarTrazos(c, Muebles.trazos(e), e.p, e.rot, e.id * 2.3, gris = !Muebles.tintaFuerte(e.clave))
                }
                else -> {
                    val sb = Simbolos.de(e.clave) ?: continue
                    if (elegido) { c.fillStyle("rgba(0,0,0,.12)"); c.beginPath(); c.arc(p.x, p.y, Js.max(14.0, sb.radio * view.z) + 4, 0.0, 7.0); c.fill() }
                    pintarSimbolo(c, sb, e.p, e.rot, e.id * 3.1)
                }
            }
        }
    }

    /** Un símbolo del catálogo en el mundo (centro [w], giro [rot] grados), a mano. */
    fun pintarSimbolo(c: Lienzo, sb: Simbolos.Simbolo, w: Pt, rot: Double, seed: Double) = pintarTrazos(c, sb.trazos, w, rot, seed)

    /** Trazos de catálogo (símbolo o mueble) en el mundo, a mano; los muebles van más finos y en gris, como en un plano. */
    fun pintarTrazos(c: Lienzo, trazos: List<Simbolos.Trazo>, w: Pt, rot: Double, seed: Double, gris: Boolean = false) {
        val tinta = if (gris) "#555" else "#111"
        c.fillStyle(tinta); c.strokeStyle(tinta)
        for ((k, t) in trazos.withIndex()) when (t) {
            is Simbolos.L -> { val P = (if (t.cerrada) t.p + t.p[0] else t.p).map { toS(Simbolos.mundo(it, w, rot)) }
                if (rapido || P.size > 8 || gris) { c.lineWidth(if (gris) 1.1 else 1.4); c.lineCap("round"); c.lineJoin("round"); c.beginPath(); ringPath(c, P); c.stroke() }
                else for (i in 0 until P.size - 1) inkPath(c, listOf(P[i], P[i + 1]), 1.9, seed + k * 1.7 + i, false) }
            is Simbolos.C -> { val q = toS(Simbolos.mundo(t.c, w, rot)); c.lineWidth(1.4); c.beginPath(); c.arc(q.x, q.y, Js.max(2.0, t.r * view.z), 0.0, 7.0); c.stroke() }
            is Simbolos.T -> { val q = toS(Simbolos.mundo(t.p, w, rot)); c.font("700 ${Js.toFixed(Js.max(8.0, t.h * view.z), 1)}px system-ui,sans-serif")
                c.textAlign("center"); c.textBaseline("middle"); c.fillText(t.t, q.x, q.y) }
        }
    }

    // ---------- distanciómetro láser ----------
    /** Última medida del láser que no tenía a dónde ir (se usa al abrir la siguiente cota). */
    var medidaSuelta: Double? = null; private set
    private var medidaSueltaT = 0L

    /**
     * Llega una medida del distanciómetro (m). Con una cota abierta en el teclado la escribe; en un lado, además,
     * lo confirma y pasa al lado siguiente del trazo, para levantar un cuarto dando la vuelta. Sin teclado abierto
     * se guarda y se avisa.
     */
    fun medidaLaser(m0: Double) {
        if (!m0.isFinite() || m0 <= 0 || m0 > MAX_MEDIDA) return
        val m = Js.round(m0 * 1000) / 1000
        val e = ed
        if (e == null) { medidaSuelta = m; medidaSueltaT = ahora(); alAviso("Láser ${Js.toFixed(m, 3)} m · toca una cota para usarla"); return }
        medidaSuelta = null
        if (e.tipo == "lado" && e.f != "len" && e.f != "sag") elegirCampo("len")
        if (e.tipo == "nivel" || e.tipo == "cuarto") return
        if (e.tipo == "mueble" && e.f != "anc" && e.f != "fon" && e.f != "alt" && e.f != "tra") return
        if (!compat && e.bloqueado) { alAviso(e.aviso ?: "Esta medida no se puede cambiar"); return }
        if (!compat) marcarCambio()
        e.str = Js.toFixed(m, 3); e.fresh = false; e.vals[e.f] = m; applyPad()
        if (e.aviso != null) { ui(); return }
        if (e.tipo == "lado") {
            val s = byId(e.id) ?: return; val sig = e.i + 1
            closePad(true)
            if (sig < segN(s) && byId(s.id) != null) openPad(s.id, sig) else alAviso("Listo · ${segN(s)} lados medidos")
        } else ui()
    }

    /** Usa la medida del láser que llegó (hace menos de un minuto) antes de abrir esta cota. */
    private fun usarMedidaSuelta() { val m = medidaSuelta ?: return; medidaSuelta = null
        if (ed?.tipo == "lado" && ahora() - medidaSueltaT < 60_000) medidaLaser(m) }

    /** "Todo el trazo" o "Solo este muro": a qué se aplican el grosor y la referencia. */
    fun elegirAlcance(modo: String) {
        val s = sel() ?: return
        selPunto = null; selVano = null
        selLado = if (modo == "uno") Js.min(ladoTocado.toDouble(), (segN(s) - 1).toDouble()).toInt() else null
        ui(); render()
    }

    /** Quita el punto elegido: los dos lados que llegaban a él se vuelven uno recto. */
    // ---------- 2.7: alargar, empalme (redondear y esquina) y diagonal ----------

    /** Punta [end] (0 inicio, 1 final) de un trazo abierto: su punto, el anterior y si el lado de la punta es recto. */
    private fun punta(s: Forma, end: Int): Triple<Pt, Pt, Boolean> {
        val n = s.pts.size
        return if (end == 0) Triple(s.pts[0], s.pts[1], Js.o0(s.bulge.getOrNull(0)) == 0.0)
        else Triple(s.pts[n - 1], s.pts[n - 2], Js.o0(s.bulge.getOrNull(segN(s) - 1)) == 0.0)
    }

    /** Hasta dónde llega la punta [end] siguiendo su dirección: el primer muro o línea que encuentra (máx. 30 m). */
    private fun destinoAlargar(s: Forma, end: Int): Pt? {
        if (s.closed || s.pts.size < 2) return null
        val (E, Q, recto) = punta(s, end); if (!recto) return null
        val L = D(Q, E); if (L < 1e-6) return null
        val F = Pt(E.x + (E.x - Q.x) / L * 30, E.y + (E.y - Q.y) / L * 30)
        var mejor: Pt? = null; var md = Double.MAX_VALUE
        fun probar(o: Forma, j: Int) { val (a, b, bu) = segAB(o, j)
            val S = segPts(a, b, bu, .02)
            for (k in 0 until S.size - 1) { val X = cruceSegmentos(E, F, S[k], S[k + 1]) ?: continue
                val d = D(E, X); if (d > 1e-4 && d < md) { md = d; mejor = X } } }
        for (o in shapes) { if (o === s) continue; for (j in 0 until segN(o)) probar(o, j) }
        // también un lado del mismo trazo que no sea el de la punta
        val m = segN(s); for (j in 0 until m) if (j != (if (end == 0) 0 else m - 1)) probar(s, j)
        return mejor
    }

    /** Las puntas sueltas que se pueden alargar: la del punto elegido, o las dos del trazo si no hay punto. */
    fun puntasAlargables(s: Forma, punto: Int? = null): List<Int> {
        if (s.closed) return emptyList()
        val ends = when (punto) { null -> listOf(0, 1); 0 -> listOf(0); s.pts.size - 1 -> listOf(1); else -> emptyList() }
        return ends.filter { end -> !tocaOtro(s, punta(s, end).first) && destinoAlargar(s, end) != null }
    }

    /** Alarga (extend) las puntas sueltas del trazo elegido hasta el muro de enfrente; quedan unidas en T. */
    fun alargar() {
        val s = sel() ?: return
        val ends = puntasAlargables(s, selPunto?.takeIf { it < s.pts.size }); if (ends.isEmpty()) { alAviso("No hay un muro enfrente de la punta"); return }
        commit()
        conVanos {
            for (end in ends) { val X = destinoAlargar(s, end) ?: continue
                val n = s.pts.size; val j = if (end == 0) 0 else segN(s) - 1
                if (end == 0) s.pts[0] = X else s.pts[n - 1] = X
                if (j < s.fixed.size) s.fixed[j] = false }
            partirEnUniones(s)
        }
        selPunto = null; selLado = null
        alAviso(if (ends.size == 1) "Alargado hasta el muro" else "Puntas alargadas hasta los muros")
        changed()
    }

    /** ¿El vértice k de s es una esquina entre dos lados rectos (no una punta)? */
    fun esEsquinaRecta(s: Forma, k: Int): Boolean {
        val n = s.pts.size; if (k >= n) return false
        if (!s.closed && (k == 0 || k == n - 1)) return false
        if (s.closed && n < 3) return false
        val m = segN(s); val ji = (k - 1 + m) % m; val jo = k % m
        if (Js.o0(s.bulge.getOrNull(ji)) != 0.0 || Js.o0(s.bulge.getOrNull(jo)) != 0.0) return false
        val A = s.pts[(k - 1 + n) % n]; val P = s.pts[k]; val B = s.pts[(k + 1) % n]
        val cr = (A.x - P.x) * (B.y - P.y) - (A.y - P.y) * (B.x - P.x)
        return abs(cr) > 1e-9 * D(A, P) * D(B, P)
    }

    /** Abre el teclado flotante para redondear la esquina elegida con un radio (fillet). */
    fun pedirRadio() {
        val s = sel() ?: return; val k = selPunto ?: return; if (!esEsquinaRecta(s, k)) return
        if (ed != null) closePad(true)
        ed = Edicion(s.id, k, snap(), snap(), "rad", LinkedHashMap(), "", true, "a").apply { guardado = false; tipo = "radio" }
        setupPad(); padVisible = true; render(); placePad(); ui()
    }

    /**
     * Redondea (fillet) la esquina k de s con radio r: los dos lados rectos se acortan hasta las tangentes y entre ellas
     * va un arco (bulge). Devuelve un aviso si no cabe.
     */
    fun redondear(s: Forma, k: Int, r: Double): String? {
        if (!esEsquinaRecta(s, k)) return "Solo en una esquina de dos lados rectos"
        val n = s.pts.size; val m = segN(s)
        val A = s.pts[(k - 1 + n) % n]; val P = s.pts[k]; val B = s.pts[(k + 1) % n]
        val la = D(A, P); val lb = D(P, B)
        val u1 = Pt((A.x - P.x) / la, (A.y - P.y) / la); val u2 = Pt((B.x - P.x) / lb, (B.y - P.y) / lb)
        val th = Math.acos((u1.x * u2.x + u1.y * u2.y).coerceIn(-1.0, 1.0))
        val t = r / Math.tan(th / 2)
        val tMax = Js.min(la, lb) - 1e-3
        if (t > tMax) return "No cabe: el radio máximo es ${Js.toFixed(tMax * Math.tan(th / 2), 2)} m"
        val T1 = Pt(P.x + u1.x * t, P.y + u1.y * t); val T2 = Pt(P.x + u2.x * t, P.y + u2.y * t)
        val ji = (k - 1 + m) % m
        insertarVertice(s, ji, T1)
        val iT1 = ji + 1; val iP = (iT1 + 1) % s.pts.size
        s.pts[iP] = T2
        // el arco se abre hacia la esquina: signo según la normal izquierda del lado T1→T2
        val c = D(T1, T2); val nx = -(T2.y - T1.y) / c; val ny = (T2.x - T1.x) / c
        val mx = (T1.x + T2.x) / 2; val my = (T1.y + T2.y) / 2
        val sg = if ((P.x - mx) * nx + (P.y - my) * ny >= 0) 1.0 else -1.0
        s.bulge[iT1] = sg * Math.tan((Math.PI - th) / 4)
        // los lados vecinos cambiaron de medida
        s.fixed[ji] = false; s.fixed[iT1] = false; s.fixed[iT1 % segN(s)] = false; s.fixed[(iT1 + 1) % segN(s)] = false
        return null
    }

    /** Para unir en esquina: otra punta suelta a menos de 2 m cuyo lado recto corta al de la punta k (y dónde). */
    fun parejaEsquina(s: Forma, k: Int): Pair<Pair<Forma, Int>, Pt>? {
        if (s.closed) return null
        val end = when (k) { 0 -> 0; s.pts.size - 1 -> 1; else -> return null }
        val (E, Q, recto) = punta(s, end); if (!recto || tocaOtro(s, E)) return null
        var mejor: Pair<Pair<Forma, Int>, Pt>? = null; var md = 2.0
        for (o in shapes) { if (o === s || o.closed) continue
            for (oe in listOf(0, 1)) { val (F, R, ok) = punta(o, oe); if (!ok || D(E, F) >= md || tocaOtro(o, F)) continue
                val X = interLines(E, Pt(E.x - Q.x, E.y - Q.y), F, Pt(F.x - R.x, F.y - R.y)) ?: continue
                if (D(X, E) > 5 || D(X, F) > 5) continue
                // la esquina no puede comerse el lado entero
                if (D(X, Q) < 1e-3 || D(X, R) < 1e-3) continue
                md = D(E, F); mejor = (o to oe) to X } }
        return mejor
    }

    /** Une en esquina (fillet 0) la punta elegida con la punta suelta más cercana: las dos llegan al cruce y se sueldan. */
    fun unirEsquina() {
        val s = sel() ?: return; val k = selPunto ?: return
        val (par, X) = parejaEsquina(s, k) ?: run { alAviso("No hay otra punta suelta cerca"); return }
        val (o, oe) = par
        commit()
        conVanos {
            if (k == 0) s.pts[0] = X else s.pts[s.pts.size - 1] = X
            if (oe == 0) o.pts[0] = X else o.pts[o.pts.size - 1] = X
            val js = if (k == 0) 0 else segN(s) - 1; s.fixed[js] = false
            val jo = if (oe == 0) 0 else segN(o) - 1; o.fixed[jo] = false
            val i = shapes.indexOf(s); shapes.removeAt(i)
            val u = weld(s); shapes.add(Js.min(i.toDouble(), shapes.size.toDouble()).toInt(), u); selId = u.id
        }
        selPunto = null; selLado = null
        alAviso("Esquina unida")
        changed()
    }

    /** Abre el teclado flotante para escribir (o medir con el láser) la diagonal del cuarto de 4 lados. */
    fun pedirDiagonal() {
        val s = sel() ?: return; val k = selPunto ?: return; if (!s.closed || s.pts.size != 4) return
        if (ed != null) closePad(true)
        ed = Edicion(s.id, k, snap(), snap(), "dia", LinkedHashMap(), "", true, "a").apply { guardado = false; tipo = "diag" }
        setupPad(); padVisible = true; render(); placePad(); ui()
    }

    /**
     * Corrige un cuarto de 4 lados con su diagonal medida (del punto k al k+2): los cuatro lados conservan su medida y
     * cambian los ángulos. Quedan fijos el punto k y la dirección de su lado. Devuelve un aviso si no cierra.
     */
    fun aplicarDiagonal(s: Forma, k: Int, d: Double): String? {
        if (!s.closed || s.pts.size != 4) return "Solo en cuartos de 4 lados"
        val P = (0 until 4).map { s.pts[(k + it) % 4] }
        val a = D(P[0], P[1]); val b = D(P[1], P[2]); val c = D(P[2], P[3]); val e = D(P[3], P[0])
        val min = Js.max(abs(a - b), abs(c - e)); val max = Js.min(a + b, c + e)
        if (d <= min + 1e-6 || d >= max - 1e-6) return "No cierra: la diagonal debe medir entre ${Js.toFixed(min, 2)} y ${Js.toFixed(max, 2)} m"
        fun cruz(o: Pt, p: Pt, q: Pt) = (p.x - o.x) * (q.y - o.y) - (p.y - o.y) * (q.x - o.x)
        val s1 = Js.sign(cruz(P[0], P[2], P[1])); val s3 = Js.sign(cruz(P[0], P[2], P[3]))
        fun girar(v: Pt, g: Double) = Pt(v.x * Math.cos(g) - v.y * Math.sin(g), v.x * Math.sin(g) + v.y * Math.cos(g))
        val u = Pt((P[1].x - P[0].x) / a, (P[1].y - P[0].y) / a)
        val al = Math.acos(((a * a + d * d - b * b) / (2 * a * d)).coerceIn(-1.0, 1.0))
        var w = girar(u, al); var N2 = Pt(P[0].x + w.x * d, P[0].y + w.y * d)
        if (Js.sign(cruz(P[0], N2, P[1])) != s1) { w = girar(u, -al); N2 = Pt(P[0].x + w.x * d, P[0].y + w.y * d) }
        val be = Math.acos(((d * d + e * e - c * c) / (2 * d * e)).coerceIn(-1.0, 1.0))
        var v = girar(w, be); var N3 = Pt(P[0].x + v.x * e, P[0].y + v.y * e)
        if (Js.sign(cruz(P[0], N2, N3)) != s3) { v = girar(w, -be); N3 = Pt(P[0].x + v.x * e, P[0].y + v.y * e) }
        s.pts[(k + 2) % 4] = N2; s.pts[(k + 3) % 4] = N3
        return null
    }

    fun borrarPunto() {
        val s = sel() ?: return; val v = selPunto ?: return; val n = s.pts.size
        if (v >= n || n <= (if (s.closed) 3 else 2)) return
        commit()
        val antesV = vanosEnMundo(shapes)
        val m = segN(s)
        fun quitar(j: Int) { if (j < s.bulge.size) s.bulge.removeAt(j); if (j < s.ths.size) s.ths.removeAt(j); if (j < s.fixed.size) s.fixed.removeAt(j); if (j < s.refs.size) s.refs.removeAt(j); s.extrasQuitar(j) }
        if (!s.closed && v == 0) { s.pts.removeAt(0); quitar(0) }
        else if (!s.closed && v == n - 1) { s.pts.removeAt(n - 1); quitar(m - 1) }
        else {
            // el lado v−1 se estira hasta el punto siguiente; el lado v se quita
            val prev = (v - 1 + m) % m
            s.pts.removeAt(v); quitar(v)
            val p2 = if (prev > v) prev - 1 else prev
            if (p2 < s.bulge.size) s.bulge[p2] = 0.0; if (p2 < s.fixed.size) s.fixed[p2] = false
        }
        reubicarVanos(antesV, shapes)
        selPunto = null; selLado = null; changed()
    }

    /** Lado del trazo s más cercano al punto de pantalla (x, y). */
    private fun ladoCercano(s: Forma, x: Double, y: Double): Int {
        val w = toW(Pt(x, y)); var bj = 0; var bd = Double.MAX_VALUE
        for (j in 0 until segN(s)) { val d = distBanda(s, j, w); if (d < bd) { bd = d; bj = j } }
        return bj
    }
    fun acercar() { zoomAt(W / 2, H / 2, 1.4); render() }
    fun alejar() { zoomAt(W / 2, H / 2, 1 / 1.4); render() }
    fun hojaNueva() { popVisible = false; if (shapes.isEmpty() && elems.isEmpty()) return; commit(); shapes = mutableListOf(); elems = mutableListOf(); selId = null; selElem = null; changed(); alAviso("Hoja nueva · con deshacer la recuperas") }

    /** Arranque (final de app.js): preferencias, plano guardado o de ejemplo, uniones, encuadre. */
    fun arrancar(w: Double, h: Double, guardado: Pair<List<Forma>, Int>? = null, prefsGuardadas: Prefs? = null) {
        if (prefsGuardadas != null) prefs = prefsGuardadas.copy()
        if (guardado != null) { shapes = guardado.first.toMutableList(); nextId = guardado.second }
        else { sample(); alAviso("Plano de ejemplo · toca una cota para corregirla") }
        computeAtt(); resize(w, h); fit(); ui()
    }

    /** Teclado físico (keydown). Devuelve true si la tecla se usó. */
    fun teclaFisica(k: String, ctrl: Boolean = false, shift: Boolean = false): Boolean {
        if (ed != null) {
            when {
                k.length == 1 && k[0] in '0'..'9' -> key(k)
                k == "." || k == "," -> key(".")
                k == "Backspace" -> key("back")
                k == "-" -> key("neg")
                k == "Enter" -> key("ok")
                k == "Escape" -> closePad(false)
                else -> return false
            }
            return true
        }
        var usada = false
        if (ctrl && k == "z") { if (shift) { if (redoS.isNotEmpty()) rehacer() } else { if (undoS.isNotEmpty()) deshacer() }; usada = true }
        if (k == "Escape" && colocando != null) { quitarSeleccion(); usada = true }
        if ((k == "Delete" || k == "Backspace") && selElem != null && ed == null) { borrarElem(); usada = true }
        else if ((k == "Delete" || k == "Backspace") && sel() != null) { if (selVano != null) borrarVano() else borrarSeleccion(); usada = true }
        return usada
    }

    fun sample() {
        shapes = mutableListOf(
            Forma(1, true, mutableListOf(Pt(0.0, 0.0), Pt(6.0, 0.0), Pt(6.0, 4.2), Pt(0.0, 4.2)), mutableListOf(0.0, -.22, 0.0, 0.0), mutableListOf(.15, .15, .15, .15), mutableListOf(true, true, true, true), 7.0),
            Forma(2, false, mutableListOf(Pt(3.6, 0.0), Pt(3.6, 2.4)), mutableListOf(0.0), mutableListOf(.10), mutableListOf(true), 23.0),
            Forma(3, false, mutableListOf(Pt(1.2, 4.2), Pt(1.2, 3.3)), mutableListOf(0.0), mutableListOf(0.0), mutableListOf(false), 41.0),
        ); nextId = 4
    }

    // ---------- 2.20: volver geometría ----------
    /** El trazo tal como se dibujó (metros), de los últimos trazos: para ofrecer formas parecidas. No se guarda en el archivo. */
    private val crudos = LinkedHashMap<Int, List<Pt>>()
    private fun guardarCrudo(f: Forma, st: List<Muestra>) {
        if (st.size < 4) return
        val P = st.map { toW(Pt(it.x, it.y)) }
        crudos.remove(f.id); crudos[f.id] = if (P.size > 600) P.filterIndexed { i, _ -> i % (P.size / 300 + 1) == 0 } else P
        while (crudos.size > 40) crudos.remove(crudos.keys.first())
    }

    class Alternativa(val clave: String, val nombre: String, val forma: Reconocido, val error: Double)

    /**
     * Rafael: «cuando toque de nuevo, salga volver geometría y salga una lista de geometrías similares». Formas
     * parecidas al trazo elegido, de la que más se le parece a la que menos: círculo, cuadrado, rectángulo,
     * triángulo (cerrados); recta y arco (abiertos); y «como lo dibujé» si se tiene el trazo original.
     */
    fun alternativas(): List<Alternativa> {
        val s = sel() ?: return emptyList()
        val crudo = crudos[s.id]
        val base: List<Pt> = crudo ?: dense(s, Js.max(.01, Js.sqrt(abs(areaOf(dense(s, .05)))).coerceAtLeast(pathLen(dense(s, .05)) / 4) / 60))
        if (base.size < 4) return emptyList()
        val tl = pathLen(base); val out = ArrayList<Alternativa>()
        val cierre = if (s.closed && crudo == null) Double.MAX_VALUE else Js.max(30 / view.z, tl * .08)
        val lazo = if (s.closed && crudo == null) base.let { b -> val L = pathLen(b + listOf(b[0])); (0 until 128).map { atLen(b + listOf(b[0]), L * it / 128) } }
            else FormasCerradas.lazo(base, cierre)
        if (lazo != null) {
            for (a in FormasCerradas.ajustes(lazo)) when (a.clase) {
                "circulo" -> out.add(Alternativa("circulo", "Círculo", a.forma, a.error))
                "triangulo" -> out.add(Alternativa("triangulo", "Triángulo", a.forma, a.error))
                "cuadrilatero" -> {
                    val Q = a.forma.pts; val l = (0 until 4).map { D(Q[it], Q[(it + 1) % 4]) }
                    val asp = Js.max(l[0] + l[2], l[1] + l[3]) / Js.max(1e-9, Js.min(l[0] + l[2], l[1] + l[3]))
                    // rectángulo a escuadra con los lados del ajuste, y el cuadrado del mismo tamaño
                    val rect = escuadra(Q, null)
                    out.add(Alternativa("rectangulo", "Rectángulo", rect, a.error * (if (asp < 1.15) 1.3 else 1.0)))
                    out.add(Alternativa("cuadrado", "Cuadrado", escuadra(Q, Js.sqrt(abs(areaOf(Q)))), a.error * (if (asp < 1.15) 1.0 else 1.0 + (asp - 1))))
                }
            }
        }
        if (!s.closed || lazo == null) {
            val a = base.first(); val b = base.last()
            out.add(Alternativa("recta", "Recta", Reconocido(mutableListOf(a, b), mutableListOf(0.0), false), desvio(base, a, b) / Js.max(1e-9, D(a, b))))
            val m = atLen(base, tl / 2)
            arcoPor(a, m, b)?.let { bu -> out.add(Alternativa("arco", "Arco", Reconocido(mutableListOf(a, b), mutableListOf(bu), false), .02)) }
        }
        if (crudo != null) out.add(Alternativa("mano", "Como lo dibujé", manoAlzada(crudo, tl, 1 / view.z), 9.0))
        return out.sortedBy { it.error }
    }
    private fun desvio(P: List<Pt>, a: Pt, b: Pt): Double { val c = D(a, b).let { if (it == 0.0) 1e-9 else it }
        return P.maxOf { abs((it.x - a.x) * -(b.y - a.y) + (it.y - a.y) * (b.x - a.x)) / c } }
    /** Bulge del arco que pasa por a, m y b (null si están en línea). */
    private fun arcoPor(a: Pt, m: Pt, b: Pt): Double? {
        val c = D(a, b); if (c < 1e-9) return null
        val h = ((m.x - a.x) * -(b.y - a.y) + (m.y - a.y) * (b.x - a.x)) / c
        if (abs(h) < .01 * c) return null
        // flecha s sobre media cuerda: tan(θ/4) = s / (c/2); el signo, el que deja el punto medio del arco junto a m
        val bu = abs(h) / (c / 2)
        return listOf(bu, -bu).minByOrNull { D(arcInfo(a, b, it).M, m) }
    }
    /** Rectángulo a escuadra con la orientación del cuadrilátero [Q]; con [lado], cuadrado de ese lado. */
    private fun escuadra(Q: List<Pt>, lado: Double?): Reconocido {
        val c = Pt(Q.sumOf { it.x } / 4, Q.sumOf { it.y } / 4)
        val u0 = Pt(Q[1].x - Q[0].x + Q[2].x - Q[3].x, Q[1].y - Q[0].y + Q[2].y - Q[3].y); val l0 = Js.hypot(u0.x, u0.y).let { if (it == 0.0) 1.0 else it }
        val ux = u0.x / l0; val uy = u0.y / l0
        val w = lado ?: ((D(Q[0], Q[1]) + D(Q[3], Q[2])) / 2); val h = lado ?: ((D(Q[1], Q[2]) + D(Q[0], Q[3])) / 2)
        val sg = if (areaOf(Q) >= 0) 1.0 else -1.0
        fun P(a: Double, b: Double) = Pt(c.x + ux * a - uy * b * sg, c.y + uy * a + ux * b * sg)
        return Reconocido(mutableListOf(P(-w / 2, -h / 2), P(w / 2, -h / 2), P(w / 2, h / 2), P(-w / 2, h / 2)), MutableList(4) { 0.0 }, true)
    }

    /** Cambia la geometría del trazo elegido por la alternativa (conserva grosor, referencia, nombre y altura). */
    fun volverGeometria(a: Alternativa) {
        val s = sel() ?: return
        val k = shapes.indexOfFirst { it.id == s.id }; if (k < 0) return
        if (ed != null) closePad(true)
        commit()
        val r = a.forma; val m = r.bulge.size
        val th = thAt(s, 0); val ref = s.ref(0)
        val f = Forma(s.id, r.closed, r.pts.toMutableList(), r.bulge.toMutableList(), MutableList(m) { th }, MutableList(m) { false }, s.seed, mutableListOf(), MutableList(m) { ref })
        f.libre = r.libre; f.nombre = s.nombre; f.altura = s.altura; f.cara = s.cara
        if (segN(s) == m) { f.vanos = s.vanos; f.copiarExtras(s) }
        shapes[k] = f; selLado = null; selPunto = null; selVano = null
        changed(); alAviso(a.nombre + (if (a.clave == "mano") "" else " · toca sus cotas para darle medida"))
    }

    // ---------- 2.19: escaleras ----------
    /** La escalera elegida en espejo (gira hacia el otro lado). */
    fun voltearEscalera() {
        val e = selElemento()?.takeIf { it.tipo == "mueble" && Escaleras.es(it.clave) } ?: return
        val k = elems.indexOfFirst { it.id == e.id }; if (k < 0) return
        commit(); elems[k] = e.copy(clave = Escaleras.volteada(e.clave)); changed()
    }
    /** Qué hay debajo de la escalera elegida ("" nada). */
    fun usoEscalera(u: String) {
        val e = selElemento()?.takeIf { it.tipo == "mueble" && Escaleras.es(it.clave) } ?: return
        val k = elems.indexOfFirst { it.id == e.id }; if (k < 0) return
        commit(); elems[k] = e.copy(texto = u); changed()
        alAviso(if (u.isEmpty()) "Sin uso debajo" else Escaleras.nombreUso(u) + " debajo de la escalera")
    }

    // ---------- 2.18: usos por lado (muro bajo, barra, isla, mesa, columna), dividir y mover un muro ----------
    /**
     * Rafael (2.17): «que pueda dividir el muro o el trazo, para ponerle grosor diferente y altura diferente, quizás uno
     * sea barra»; «barras de cocina, islas… que un rectángulo, círculo, polígono pueda convertir en muro bajo, barra,
     * mesa»; «un cuadrado pequeño… opción de elemento estructural»; «mover esa línea sin mover los vértices uno por uno».
     */
    private fun ladosSel(s: Forma): List<Int> = selLado?.takeIf { it < segN(s) }?.let { listOf(it) } ?: (0 until segN(s)).toList()
    private fun ponerTh(s: Forma, j: Int, v: Double) { while (s.ths.size < segN(s)) s.ths.add(thAt(s, 0)); s.ths[j] = v }

    /** Convierte el trazo elegido (o solo su lado, con «Solo este muro») en muro, muro bajo, barra, isla, mesa o columna. */
    fun convertir(uso: String) {
        val s = sel() ?: return
        if (uso in Forma.OBJETOS && !s.closed) { alAviso("Isla, mesa y columna son para una forma cerrada: dibújala cerrada"); return }
        if (ed != null) closePad(true)
        commit(); val m = segN(s); s.extrasA(m)
        val L = if (uso in Forma.OBJETOS || s.uso(ladosSel(s).first()) in Forma.OBJETOS) (0 until m).toList() else ladosSel(s)
        for (j in L) {
            val antes = s.uso(j); s.usos[j] = uso
            when (uso) {
                "" -> { s.desfs[j] = 0.0; if (antes != "") s.alts[j] = 0.0; if (thAt(s, j) == 0.0 && antes in Forma.OBJETOS) ponerTh(s, j, if (curTh > 0) curTh else .15) }
                "bajo" -> { s.desfs[j] = 0.0; if (antes != "bajo") s.alts[j] = Forma.alturaUso("bajo"); if (thAt(s, j) == 0.0) ponerTh(s, j, .15) }
                "barra" -> { if (antes != "barra") s.alts[j] = Forma.alturaUso("barra"); if (thAt(s, j) < .3) ponerTh(s, j, .45) }
                else -> { ponerTh(s, j, 0.0); s.desfs[j] = 0.0; if (antes != uso) s.alts[j] = Forma.alturaUso(uso) }
            }
        }
        if (uso in Forma.OBJETOS) { selLado = null; s.nombre = "" }
        changed()
        alAviso(when (uso) { "" -> "Muro"; "columna" -> "Columna (elemento estructural)"; else -> Forma.nombreUso(uso) + " · escribe su altura" })
        if (uso == "bajo" || uso == "barra" || uso == "isla" || uso == "mesa") medirUso()
    }

    /** Teclado de altura, grosor (o ancho) y desfase del lado elegido, o de todo el trazo. */
    fun medirUso() {
        val s = sel() ?: return
        if (ed != null) closePad(true)
        val j = selLado?.takeIf { it < segN(s) && !s.esObjeto } ?: -1
        ed = Edicion(s.id, Js.max(j.toDouble(), 0.0).toInt(), snap(), snap(), "alt", LinkedHashMap(), "", true, "a").apply { guardado = false; tipo = "uso"; vano = j }
        setupPad(); padVisible = true; render(); placePad(); ui()
    }

    private fun camposUso(e: Edicion, s: Forma): List<Pair<String, String>> {
        val u = s.uso(Js.max(e.vano.toDouble(), 0.0).toInt())
        return listOf("alt" to "Altura") + (if (u !in Forma.OBJETOS) listOf("grs" to (if (u == "barra") "Ancho" else "Grosor")) else emptyList()) +
            (if (u == "barra") listOf("dsf" to "Desde la línea") else emptyList())
    }
    private fun valorUso(e: Edicion, s: Forma, f: String): Double {
        val j = Js.max(e.vano.toDouble(), 0.0).toInt(); val u = s.uso(j)
        return when (f) {
            "grs" -> thAt(s, j)
            "dsf" -> s.desf(j)
            else -> s.alt(j).takeIf { it > 0 } ?: Forma.alturaUso(u).takeIf { it > 0 } ?: s.altura.takeIf { it > 0 } ?: 2.50
        }
    }
    private fun aplicarUso(e: Edicion, s: Forma) {
        val m = segN(s); s.extrasA(m)
        val L = if (e.vano >= 0 && e.vano < m) listOf(e.vano) else (0 until m).toList()
        for ((f, x) in e.vals) when (f) {
            "alt" -> if (x < 0 || x > 50) e.aviso = "Entre 0 y 50 m" else for (j in L) s.alts[j] = x
            "grs" -> if (x < 0 || x > 3) e.aviso = "Entre 0 y 3 m" else for (j in L) ponerTh(s, j, x)
            "dsf" -> if (Js.abs(x) > 10) e.aviso = "Máximo 10 m" else for (j in L) s.desfs[j] = x
        }
    }

    /** Parte el lado tocado en dos donde se tocó (o a la mitad): cada parte con su grosor, altura y uso. */
    fun dividirLado() {
        val s = sel() ?: return
        if (s.libre) { alAviso("Corrige el trazo a mano alzada para dividirlo"); return }
        val j = (selLado ?: ladoTocado).takeIf { it < segN(s) } ?: return
        val (a, b, bu) = segAB(s, j); val L = D(a, b)
        var P = toqueW?.let { nearOnSeg(s, j, it) }?.takeIf { it.t * L > .05 && (1 - it.t) * L > .05 }?.p
        if (P == null) P = if (bu == 0.0) Pt((a.x + b.x) / 2, (a.y + b.y) / 2) else arcInfo(a, b, bu).M
        if (ed != null) closePad(true)
        commit(); conVanos { insertarVertice(s, j, P) }
        selPunto = null; selVano = null; selLado = j + 1
        changed(); alAviso("Muro dividido en dos · elige cada parte para darle su grosor, altura o uso")
    }

    /** Hacia dónde es «+» al mover el lado j: a la derecha (lado vertical) o hacia arriba (horizontal); +1/−1 sobre su normal izquierda. */
    private fun signoMover(s: Forma, j: Int): Int { val (a, b) = segAB(s, j); val L = D(a, b).let { if (it == 0.0) 1e-9 else it }
        val nx = -(b.y - a.y) / L; val ny = (b.x - a.x) / L
        return if (Js.abs(nx) >= Js.abs(ny)) (if (nx >= 0) 1 else -1) else (if (ny <= 0) 1 else -1) }
    private fun textoMover(s: Forma, j: Int): String { val (a, b) = segAB(s, j); return if (Js.abs(b.x - a.x) <= Js.abs(b.y - a.y)) "+ a la derecha, − a la izquierda" else "+ hacia arriba, − hacia abajo" }

    /** Mueve el lado j [d] m sobre su normal izquierda; sus vecinos rectos se alargan o acortan para seguirlo. */
    fun moverLadoGeo(s: Forma, j: Int, d: Double): Boolean {
        val m = segN(s); val n = s.pts.size
        if (j !in 0 until m) return false
        val (a, b, bu) = segAB(s, j); if (bu != 0.0) return false
        val L = D(a, b); if (L < 1e-9) return false
        val nx = -(b.y - a.y) / L; val ny = (b.x - a.x) / L
        val a2 = Pt(a.x + nx * d, a.y + ny * d); val b2 = Pt(b.x + nx * d, b.y + ny * d)
        fun cruce(p: Pt, q: Pt): Pt? { // recta p-q contra recta a2-b2
            val rx = q.x - p.x; val ry = q.y - p.y; val sx = b2.x - a2.x; val sy = b2.y - a2.y
            val den = rx * sy - ry * sx; if (Js.abs(den) < 1e-9 * Js.hypot(rx, ry) * Js.hypot(sx, sy) + 1e-15) return null
            val t = ((a2.x - p.x) * sy - (a2.y - p.y) * sx) / den; return Pt(p.x + rx * t, p.y + ry * t) }
        val prev = if (s.closed || j > 0) (j - 1 + m) % m else -1
        val next = if (s.closed || j < m - 1) (j + 1) % m else -1
        var na = a2; var nb = b2
        if (prev >= 0 && prev != j && Js.o0(s.bulge.getOrNull(prev)) == 0.0) { val (pa, pb) = segAB(s, prev); cruce(pa, pb)?.let { na = it } }
        if (next >= 0 && next != j && Js.o0(s.bulge.getOrNull(next)) == 0.0) { val (qa, qb) = segAB(s, next); cruce(qa, qb)?.let { nb = it } }
        s.pts[j] = na; s.pts[(j + 1) % n] = nb
        if (prev >= 0) s.fixed[prev] = false; if (next >= 0) s.fixed[next] = false
        return true
    }

    /** Teclado «Mover»: el lado elegido se recorre la distancia escrita (los muros unidos lo siguen). */
    fun medirMover() {
        val s = sel() ?: return
        val j = (selLado ?: ladoTocado).takeIf { it < segN(s) } ?: return
        if (Js.o0(s.bulge.getOrNull(j)) != 0.0) { alAviso("Solo se mueve un lado recto"); return }
        if (ed != null) closePad(true)
        selLado = j
        ed = Edicion(s.id, j, snap(), snap(), "mov", LinkedHashMap(), "", true, "a").apply { guardado = false; tipo = "mover" }
        setupPad(); padVisible = true; render(); placePad(); ui()
    }

    // ---------- 2.22: distancia entre dos muros o líneas paralelas ----------
    // Rafael: «que dos trazos se puedan separar paralelamente por distancia». Se elige un lado recto, «Distancia», y se
    // toca otro lado recto paralelo (del mismo trazo o de otro). El teclado da la separación de cara a cara (lo que se
    // mide en obra) o de eje a eje; al escribirla se recorre el lado que se tocó al último, paralelo a sí mismo, y los
    // muros unidos lo siguen (como «Mover»). El primero no se mueve.

    /** Separación de dos lados casi paralelos: [valor] en m y hacia dónde (sobre la normal izquierda del que se mueve) se aleja. */
    class Paralelo(val valor: Double, val alejar: Double)

    /**
     * Separación entre el lado [ja] de [A] (quieto) y el lado [jb] de [B] (el que se mueve), medida sobre la normal de
     * [A] en el centro de [B]: "lib" de cara a cara (si son líneas, de línea a línea) o "eje" de eje a eje.
     * null si alguno es curvo, no son paralelos (más de 3°) o están sobre la misma recta.
     */
    fun medirParalelo(A: Forma, ja: Int, B: Forma, jb: Int, que: String): Paralelo? {
        if (ja !in 0 until segN(A) || jb !in 0 until segN(B) || (A.id == B.id && ja == jb)) return null
        val (a0, a1, bua) = segAB(A, ja); val (b0, b1, bub) = segAB(B, jb)
        if (bua != 0.0 || bub != 0.0) return null
        val La = D(a0, a1); val Lb = D(b0, b1); if (La < 1e-9 || Lb < 1e-9) return null
        val ux = (a1.x - a0.x) / La; val uy = (a1.y - a0.y) / La; val vx = (b1.x - b0.x) / Lb; val vy = (b1.y - b0.y) / Lb
        if (Js.abs(ux * vy - uy * vx) > SENO_PARALELO) return null
        val nax = -uy; val nay = ux; val nbx = -vy; val nby = vx
        val dot = if (nax * nbx + nay * nby >= 0) 1.0 else -1.0
        val dB = ((b0.x + b1.x) / 2 - a0.x) * nax + ((b0.y + b1.y) / 2 - a0.y) * nay
        if (Js.abs(dB) < 1e-6) return null
        val sg = if (dB > 0) 1.0 else -1.0
        // posiciones sobre la normal de A: el eje de cada muro (la línea dibujada más su desfase) y su medio grosor
        val pA = ejes(A).getOrElse(ja) { 0.0 }; val pB = dB + ejes(B).getOrElse(jb) { 0.0 } * dot
        val tA = if (A.uso(ja) == "barra") 0.0 else thAt(A, ja); val tB = if (B.uso(jb) == "barra") 0.0 else thAt(B, jb)
        val v = if (que == "eje") Js.abs(pB - pA) else if (sg > 0) (pB - tB / 2) - (pA + tA / 2) else (pA - tA / 2) - (pB + tB / 2)
        return Paralelo(v, sg * dot)
    }

    private fun camposParalelo(e: Edicion, s: Forma): List<Pair<String, String>> {
        val r = byId(e.refId); val conGrosor = thAt(s, e.i) != 0.0 || (r != null && thAt(r, e.refLado) != 0.0)
        return if (conGrosor) listOf("lib" to "Entre caras", "eje" to "Entre ejes") else listOf("lib" to "Separación")
    }

    /** Recorre el lado que se mueve para que la separación [que] quede en [x]. Devuelve el aviso, o null si quedó. */
    private fun aplicarParalelo(e: Edicion, s: Forma, que: String, x: Double): String? {
        val r = byId(e.refId) ?: return "Ya no existe el otro muro"
        if (x <= 0) return "La separación debe ser mayor que 0"
        if (x > 100) return "Máximo 100 m"
        val m = medirParalelo(r, e.refLado, s, e.i, que) ?: return "Ya no son paralelos"
        val d = (x - m.valor) * m.alejar
        if (!moverLadoGeo(s, e.i, d)) return "Solo se mueve un lado recto"
        // si el lado quieto es del mismo trazo y lo arrastró un vecino, se avisa (no se corrige a la fuerza)
        val despues = medirParalelo(r, e.refLado, s, e.i, que)?.valor ?: return "Ya no son paralelos"
        return if (Js.abs(despues - x) > 5e-4) "No se pudo: los muros unidos no lo permiten" else null
    }

    /** Barra de lo elegido → «Distancia»: el lado elegido se queda quieto y se toca el otro. */
    fun empezarParalelo() {
        val s = sel() ?: return
        if (s.libre) { alAviso("Corrige el trazo a mano alzada para medir su distancia"); return }
        val j = (selLado ?: ladoTocado).takeIf { it < segN(s) } ?: return
        if (Js.o0(s.bulge.getOrNull(j)) != 0.0) { alAviso("Solo entre lados rectos"); return }
        if (ed != null) closePad(true)
        selLado = j; colocando = "paralelo:${s.id}:$j"
        alAviso("Toca el muro o la línea paralela · se moverá esa"); ui(); render()
    }

    private fun elegirParalelo(q: Pt, c: String) {
        val p = c.removePrefix("paralelo:").split(':'); val r = p.getOrNull(0)?.toIntOrNull()?.let { byId(it) }; val ja = p.getOrNull(1)?.toIntOrNull()
        if (r == null || ja == null || ja >= segN(r)) { colocando = null; ui(); render(); return }
        val h = hitLado(q.x, q.y)
        if (h == null) { alAviso("Toca el otro muro o línea, paralelo al elegido"); return }
        val (s, jb) = h
        if (s.id == r.id && jb == ja) { alAviso("Ese es el mismo muro: toca el de enfrente"); return }
        if (s.libre) { alAviso("Corrige el trazo a mano alzada para medir su distancia"); return }
        if (Js.o0(s.bulge.getOrNull(jb)) != 0.0) { alAviso("Solo entre lados rectos"); return }
        if (medirParalelo(r, ja, s, jb, "lib") == null) {
            val (a0, a1) = segAB(r, ja); val (b0, b1) = segAB(s, jb)
            var g = Js.abs(Js.atan2(a1.y - a0.y, a1.x - a0.x) - Js.atan2(b1.y - b0.y, b1.x - b0.x)) * 180 / Math.PI % 180
            if (g > 90) g = 180 - g
            alAviso(if (g < 3) "Están sobre la misma línea" else "No son paralelos: hay ${Js.toFixed(g, 1)}° entre ellos"); return }
        colocando = null; selId = s.id; selLado = jb; selPunto = null; selVano = null
        ed = Edicion(s.id, jb, snap(), snap(), "lib", LinkedHashMap(), "", true, "a").apply { guardado = false; tipo = "paralelo"; refId = r.id; refLado = ja }
        setupPad(); padVisible = true; render(); placePad(); ui()
    }

    /** Arrastre de un lado elegido: base, punto de partida y si ya se movió. */
    private var ladoBase: Forma? = null; private var ladoMovido = false; private var ladoGuias = DoubleArray(0)
    private fun empezarLado(s: Forma, j: Int, p: Pt) {
        mode = "lado"; downAt = p; ladoMovido = false; ladoBase = s.copia(); dragI = j
        // valores (x o y, mundo) de los vértices de los demás trazos: el lado se pega a ellos al pasar cerca (alinear a un eje)
        val (a, b) = segAB(s, j); val vertical = Js.abs(b.x - a.x) < 1e-6; val horizontal = Js.abs(b.y - a.y) < 1e-6
        ladoGuias = if (!vertical && !horizontal) DoubleArray(0) else shapes.filter { it.id != s.id }.flatMap { o -> o.pts.map { if (vertical) it.x else it.y } }
            .plus(elems.filter { it.tipo == "eje" }.flatMap { listOf(if (vertical) it.x else it.y, if (vertical) it.x2 else it.y2) }).sorted().toDoubleArray()
    }
    private fun arrastrarLado(p: Pt) {
        val s = sel() ?: return; val B = ladoBase ?: return; val j = dragI
        if (!ladoMovido && D(p, downAt ?: p) < 7) return
        if (!ladoMovido) { commit(); ladoMovido = true }
        s.pts = B.pts.toMutableList(); s.fixed = B.fixed.toMutableList()
        val (a, b) = segAB(B, j); val L = D(a, b).let { if (it == 0.0) 1e-9 else it }
        val nx = -(b.y - a.y) / L; val ny = (b.x - a.x) / L
        val w0 = toW(downAt!!); val w = toW(p)
        var d = (w.x - w0.x) * nx + (w.y - w0.y) * ny
        // pegar a la línea de otro vértice (8 px)
        if (ladoGuias.isNotEmpty()) { val vertical = Js.abs(nx) > .5; val actual = (if (vertical) a.x + nx * d else a.y + ny * d)
            var mejor = Double.NaN; var md = 8 / view.z
            for (g in ladoGuias) { val dd = Js.abs(g - actual); if (dd < md) { md = dd; mejor = g } }
            if (!mejor.isNaN()) d = if (vertical) (mejor - a.x) / nx else (mejor - a.y) / ny }
        moverLadoGeo(s, j, d); follow(setOf(s.id)); pintarArrastre()
    }

    /** 2.18: pinta lo que no es muro normal: muro bajo y barra (sin rayado, con su altura), isla, mesa y columna. */
    /**
     * 2.18.1 (Rafael: «una meseta pegada al muro nunca está en eje al muro, siempre empieza en la cara»; «no queda en
     * uniones de 90 grados, sino de 45»): contorno de la barra del lado j, en metros. Sus dos caras corren a [desf] y a
     * [desf + ancho] de la línea dibujada, hacia adentro; si la línea cae dentro de un muro paralelo, empiezan en la cara
     * de ese muro. Cada punta se corta contra la cara del muro con el que choca (mismo trazo o unión en T), en inglete
     * si sigue otra barra, o a escuadra si no hay nada. Devuelve la cara de atrás y la de enfrente, del inicio al final.
     */
    fun barraContorno(s: Forma, j: Int): Pair<List<Pt>, List<Pt>>? {
        val m = segN(s); if (j !in 0 until m) return null
        val t = thAt(s, j); if (t <= 0) return null
        val si = ladoInterior(s).let { if (it == 0) 1 else it }
        val (a, b, bu) = segAB(s, j)
        val base = apoyoBarra(s, j, si)
        val o1 = si * (base + s.desf(j)); val o2 = si * (base + s.desf(j) + t)
        if (bu != 0.0) { // curva: las dos caras desplazadas, puntas a escuadra
            val P = segPts(a, b, bu, .03); if (P.size < 2) return null
            fun corrida(o: Double) = P.indices.map { i -> val p = P[Js.max(0.0, (i - 1).toDouble()).toInt()]; val q = P[Js.min((P.size - 1).toDouble(), (i + 1).toDouble()).toInt()]
                val L = D(p, q).let { if (it == 0.0) 1e-9 else it }; Pt(P[i].x - (q.y - p.y) / L * o, P[i].y + (q.x - p.x) / L * o) }
            return corrida(o1) to corrida(o2)
        }
        val L = D(a, b); if (L < 1e-6) return null
        val u = Pt((b.x - a.x) / L, (b.y - a.y) / L); val nL = Pt(-u.y, u.x)
        fun cruce(p0: Pt, q0: Pt, v: Pt): Double? { val den = u.x * v.y - u.y * v.x; if (Js.abs(den) < 1e-6) return null
            return ((q0.x - p0.x) * v.y - (q0.y - p0.y) * v.x) / den }
        val mid = Pt((a.x + b.x) / 2 + nL.x * (o1 + o2) / 2, (a.y + b.y) / 2 + nL.y * (o1 + o2) / 2)
        /** Recta (punto, dirección) contra la que se corta la punta del lado j en el vértice [inicio]; null = a escuadra. */
        fun tope(inicio: Boolean, o: Double): Pt? {
            val k = if (inicio) (if (j > 0) j - 1 else if (s.closed) m - 1 else -1) else (if (j < m - 1) j + 1 else if (s.closed) 0 else -1)
            val p0 = Pt((if (inicio) a.x else b.x) + nL.x * o, (if (inicio) a.y else b.y) + nL.y * o)
            fun contraMuro(h: Forma, jh: Int, otra: Boolean): Pt? {
                val (ha, hb, hbu) = segAB(h, jh); if (hbu != 0.0) return null
                val Lh = D(ha, hb); if (Lh < 1e-6) return null
                val uh = Pt((hb.x - ha.x) / Lh, (hb.y - ha.y) / Lh); val nh = Pt(-uh.y, uh.x)
                val th = thAt(h, jh); val ch = ejes(h)[jh]
                val dq = (mid.x - ha.x) * nh.x + (mid.y - ha.y) * nh.y
                val f = if (th <= 0 || (h === s && h.uso(jh) == "barra")) 0.0 else ch + (if (dq >= ch) 1 else -1) * th / 2
                val q0 = Pt(ha.x + nh.x * f, ha.y + nh.y * f)
                val lam = cruce(p0, q0, uh) ?: return null
                return Pt(p0.x + u.x * lam, p0.y + u.y * lam).takeIf { lam > -L && lam < 2 * L || otra }
            }
            if (k >= 0) {
                if (Js.o0(s.bulge.getOrNull(k)) != 0.0) return null
                if (s.uso(k) == "barra" && thAt(s, k) > 0) { // inglete con la otra barra, cara con cara
                    val (ka, kb) = segAB(s, k); val Lk = D(ka, kb); if (Lk < 1e-6) return null
                    val uk = Pt((kb.x - ka.x) / Lk, (kb.y - ka.y) / Lk); val nk = Pt(-uk.y, uk.x)
                    val bk = apoyoBarra(s, k, si); val ok = si * (bk + s.desf(k) + (if (o == o1) 0.0 else thAt(s, k)))
                    val lam = cruce(p0, Pt(ka.x + nk.x * ok, ka.y + nk.y * ok), uk) ?: return null
                    return Pt(p0.x + u.x * lam, p0.y + u.y * lam)
                }
                if (thAt(s, k) <= 0) return null
                return contraMuro(s, k, false)
            }
            val un = tAtt(s, if (inicio) 0 else 1) ?: return null
            val h = byId(un.host) ?: return null
            val E = if (inicio) a else b
            val jh = un.seg ?: ladoEnVertice(h, un.v ?: 0, endDir(s, if (inicio) 0 else 1))
            if (jh !in 0 until segN(h)) return null
            return contraMuro(h, jh, true).takeIf { D(it ?: E, E) < thAt(h, jh) + .5 }
        }
        val A1 = tope(true, o1) ?: Pt(a.x + nL.x * o1, a.y + nL.y * o1); val A2 = tope(true, o2) ?: Pt(a.x + nL.x * o2, a.y + nL.y * o2)
        val B1 = tope(false, o1) ?: Pt(b.x + nL.x * o1, b.y + nL.y * o1); val B2 = tope(false, o2) ?: Pt(b.x + nL.x * o2, b.y + nL.y * o2)
        return listOf(A1, B1) to listOf(A2, B2)
    }

    /**
     * Si la línea de la barra cae dentro de un muro paralelo (dibujada sobre su eje o sobre una de sus caras), cuánto
     * hay que recorrerla hacia adentro para que empiece en la cara de ese muro. 0 si no hay tal muro.
     */
    private fun apoyoBarra(s: Forma, j: Int, si: Int): Double {
        val (a, b, bu) = segAB(s, j); if (bu != 0.0) return 0.0
        val L = D(a, b); if (L < 1e-6) return 0.0
        val u = Pt((b.x - a.x) / L, (b.y - a.y) / L); val g = Pt(-u.y * si, u.x * si)
        val mid = Pt((a.x + b.x) / 2, (a.y + b.y) / 2)
        var mejor = 0.0
        for (h in shapes) { if (h.esObjeto) continue
            val mh = segN(h); val ej = ejes(h)
            for (k in 0 until mh) {
                if (h === s && k == j) continue
                if (h.uso(k) == "barra" || Js.o0(h.bulge.getOrNull(k)) != 0.0) continue
                val th = thAt(h, k); if (th <= 0) continue
                val (ha, hb) = segAB(h, k); val Lh = D(ha, hb); if (Lh < 1e-6) continue
                val uh = Pt((hb.x - ha.x) / Lh, (hb.y - ha.y) / Lh)
                if (Js.abs(u.x * uh.y - u.y * uh.x) > .05) continue
                val nh = Pt(-uh.y, uh.x)
                // el eje real del muro y si el centro de la barra cae en su banda (y a lo largo, dentro del muro)
                val dEje = (mid.x - ha.x) * nh.x + (mid.y - ha.y) * nh.y - ej[k]
                if (Js.abs(dEje) > th / 2 + .01) continue
                val tl = (mid.x - ha.x) * uh.x + (mid.y - ha.y) * uh.y; if (tl < -.05 || tl > Lh + .05) continue
                // las dos caras, medidas desde la línea de la barra hacia donde crece
                val sg = nh.x * g.x + nh.y * g.y
                val cara = Js.max(sg * (-dEje + th / 2), sg * (-dEje - th / 2))
                if (cara > mejor) mejor = cara
            }
        }
        return mejor
    }

    private fun pintarUsos(c: Lienzo, s: Forma) {
        if (s.usos.none { it.isNotEmpty() }) return
        val m = segN(s); val font = "\"Architects Daughter\",cursive"
        if (s.esObjeto) {
            val P = dense(s, 3 / view.z).map { toS(it) }
            val u = s.uso(0)
            if (u == "columna") { c.fillStyle("#111"); c.beginPath(); ringPath(c, P); c.closePath(); c.fill(); return }
            val g = toS(etiquetaArea(s)); val h = s.alt(0)
            val t = Forma.nombreUso(u) + (if (h > 0) " h ${Js.toFixed(h, 2)}" else "")
            // la mesa con su cubierta: una segunda línea adentro
            if (u == "isla" || u == "mesa") { val ins = dense(offsetPolyD(s, DoubleArray(segN(s)) { ladoInterior(s) * .05 }), 3 / view.z).map { toS(it) }
                if (u == "isla" && ins.size > 2) { c.strokeStyle("#555"); c.lineWidth(1.0); c.setLineDash(listOf(4.0, 4.0)); c.beginPath(); ringPath(c, ins); c.closePath(); c.stroke(); c.setLineDash(emptyList()) } }
            c.font("13px $font"); c.fillStyle("#333"); c.textAlign("center"); c.textBaseline("middle"); c.fillText(t, g.x, g.y)
            return
        }
        val Lc = caraDe(s, 1); val Rc = caraDe(s, -1)
        for (j in 0 until m) {
            val u = s.uso(j); if (u != "bajo" && u != "barra") continue
            if (thAt(s, j) <= 0) continue
            val (A, B) = if (u == "barra") (barraContorno(s, j) ?: continue).let { (x, y) -> x.map { toS(it) } to y.map { toS(it) } }
                else { val (la, lb, lbu) = segAB(Lc, j); val (ra, rb, rbu) = segAB(Rc, j)
                    segPts(la, lb, lbu, 3 / view.z).map { toS(it) } to segPts(ra, rb, rbu, 3 / view.z).map { toS(it) } }
            // sin rayado: se ve que no llega al techo
            c.fillStyle("#fff"); c.beginPath(); ringPath(c, A + B.reversed()); c.closePath(); c.fill()
            c.strokeStyle("#111"); c.lineWidth(1.6); c.beginPath(); ringPath(c, A); c.stroke(); c.beginPath(); ringPath(c, B); c.stroke()
            // remates donde empieza y termina (contra el muro de al lado)
            c.lineWidth(1.2); c.beginPath(); c.moveTo(A[0].x, A[0].y); c.lineTo(B[0].x, B[0].y); c.moveTo(A.last().x, A.last().y); c.lineTo(B.last().x, B.last().y); c.stroke()
            if (u == "barra") { // la cubierta: una línea a 3/4 del ancho
                c.strokeStyle("#555"); c.lineWidth(1.0); c.setLineDash(listOf(5.0, 4.0)); c.beginPath()
                A.forEachIndexed { i, q -> val r = B[Js.min(i.toDouble(), (B.size - 1).toDouble()).toInt()]; val x = q.x + (r.x - q.x) * .75; val y = q.y + (r.y - q.y) * .75; if (i == 0) c.moveTo(x, y) else c.lineTo(x, y) }
                c.stroke(); c.setLineDash(emptyList()) }
            val h = s.alt(j); val t = (if (u == "bajo") "M. bajo" else "Barra") + (if (h > 0) " h ${Js.toFixed(h, 2)}" else "")
            fun mitad(P: List<Pt>) = if (P.size == 2) Pt((P[0].x + P[1].x) / 2, (P[0].y + P[1].y) / 2) else P[P.size / 2]
            val mA = mitad(A); val mB = mitad(B); val mx = (mA.x + mB.x) / 2; val my = (mA.y + mB.y) / 2
            var ang = Js.atan2(A.last().y - A[0].y, A.last().x - A[0].x); if (ang > Math.PI / 2) ang -= Math.PI; if (ang < -Math.PI / 2) ang += Math.PI
            c.font("12px $font"); val tw = c.measureText(t)
            val ancho = D(mA, mB)
            c.save(); c.translate(mx, my); c.rotate(ang)
            if (ancho < 16) { c.fillStyle("rgba(255,255,255,.9)"); c.fillRect(-tw / 2 - 3, -ancho / 2 - 18.0, tw + 6, 15.0); c.fillStyle("#333"); c.textAlign("center"); c.textBaseline("middle"); c.fillText(t, 0.0, -ancho / 2 - 10.5) }
            else { c.fillStyle("#333"); c.textAlign("center"); c.textBaseline("middle"); c.fillText(t, 0.0, 1.0) }
            c.restore()
        }
    }

}
