package trazario.core

/**
 * Elementos sueltos de la hoja (no cuelgan de un muro): notas con foto, símbolos, ejes con globo y niveles.
 * En metros, Y hacia abajo, como todo el plano. Son inmutables: cambiar uno es reemplazarlo en la lista.
 *
 * - "nota": pin numerado en (x, y) con [texto] y [foto] (nombre del archivo en la carpeta fotos/ de la libreta).
 * - "simbolo": [clave] del catálogo [Simbolos], centrado en (x, y), girado [rot] grados.
 * - "eje": línea de (x, y) a (x2, y2) con su globo en (x, y) y su [texto] ("A", "1"…).
 * - "nivel": marca de nivel en (x, y) con [valor] en metros ("N.P.T. +0.15").
 * - "local": nombre ([texto]) y altura ([valor]) de un cuarto que sale de partir un trazo cerrado; va dentro del cuarto.
 * - "mueble": [clave] del catálogo [Muebles], centrado en (x, y), girado [rot] grados, de [ancho] × [fondo] m.
 *   También la vegetación en planta y lo de alzado (puertas, ventanas, personas, árboles: [fondo] es el alto).
 * - "terreno": línea de terreno de un alzado o corte, de (x, y) a (x2, y2), siempre horizontal; es el ±0.00.
 * - "nivelz": nivel de alzado o corte en (x, y); su valor sale de su altura sobre el terreno (ver [NivelesZ]).
 * - "corte": línea de corte en planta de (x, y) a (x2, y2) con su [texto] ("A"); [rot] 0 o 180 dice hacia dónde mira.
 */
data class Elemento(
    val id: Int, val tipo: String, val x: Double, val y: Double,
    val x2: Double = 0.0, val y2: Double = 0.0, val rot: Double = 0.0,
    val clave: String = "", val texto: String = "", val foto: String = "", val valor: Double = 0.0,
    /** Mueble: medidas (m) a lo ancho (x local) y de fondo (y local). */
    val ancho: Double = 0.0, val fondo: Double = 0.0,
) {
    val p get() = Pt(x, y)
    val p2 get() = Pt(x2, y2)
    fun movido(dx: Double, dy: Double) = if (tipo in LINEALES) copy(x = x + dx, y = y + dy, x2 = x2 + dx, y2 = y2 + dy) else copy(x = x + dx, y = y + dy)

    companion object {
        val TIPOS = setOf("nota", "simbolo", "eje", "nivel", "mueble", "local", "terreno", "nivelz", "corte")
        /** Los que van de un punto a otro (se trazan con el lápiz). */
        val LINEALES = setOf("eje", "terreno", "corte")
        /** Texto de un nivel: "N.P.T. +0.15". */
        fun textoNivel(v: Double): String = "N.P.T. " + (if (v >= 0) "+" else "−") + Js.toFixed(Js.abs(v), 2)
    }
}

/**
 * Paso de deshacer: los trazos y los elementos. Es una lista de trazos (así todo lo que ya trataba el historial como
 * lista de formas sigue igual) que además lleva los elementos.
 */
class Snap(val formas: List<Forma>, val elems: List<Elemento>) : List<Forma> by formas {
    override fun equals(other: Any?): Boolean {
        if (other !is List<*>) return false
        return formas == other && elems == ((other as? Snap)?.elems ?: emptyList<Elemento>())
    }
    override fun hashCode() = formas.hashCode() * 31 + elems.hashCode()
    override fun toString() = "Snap($formas, $elems)"
}

/** Los elementos de un paso de deshacer (un paso viejo, de antes de los elementos, no tiene). */
fun elemsDe(x: List<Forma>): List<Elemento> = (x as? Snap)?.elems ?: emptyList()

/** Catálogo de símbolos: trazos en metros alrededor del centro, sin girar. */
object Simbolos {
    sealed class Trazo
    /** Polilínea (cerrada o no). */
    data class L(val p: List<Pt>, val cerrada: Boolean = false) : Trazo()
    /** Círculo. */
    data class C(val c: Pt, val r: Double) : Trazo()
    /** Texto centrado de alto [h] (m). */
    data class T(val p: Pt, val t: String, val h: Double) : Trazo()

    class Simbolo(val clave: String, val nombre: String, val grupo: String, val trazos: List<Trazo>) {
        /** Los de baño y cocina ya están como muebles (con medidas): se siguen leyendo, pero no salen en la biblioteca. */
        val enCatalogo: Boolean get() = grupo != "Baño" && grupo != "Cocina"
        /** Radio que lo contiene (para tocarlo y para la zona que cambia). */
        val radio: Double = trazos.maxOf { t -> when (t) { is L -> t.p.maxOf { Js.hypot(it.x, it.y) }; is C -> Js.hypot(t.c.x, t.c.y) + t.r; is T -> Js.hypot(t.p.x, t.p.y) + t.h } }
    }

    private fun rect(w: Double, h: Double, cx: Double = 0.0, cy: Double = 0.0) =
        L(listOf(Pt(cx - w / 2, cy - h / 2), Pt(cx + w / 2, cy - h / 2), Pt(cx + w / 2, cy + h / 2), Pt(cx - w / 2, cy + h / 2)), true)
    private fun ln(x0: Double, y0: Double, x1: Double, y1: Double) = L(listOf(Pt(x0, y0), Pt(x1, y1)))
    private fun elipse(cx: Double, cy: Double, rx: Double, ry: Double, n: Int = 20) =
        L((0 until n).map { val a = 2 * Math.PI * it / n; Pt(cx + rx * Js.cos(a), cy + ry * Js.sin(a)) }, true)

    private fun escalera(): List<Trazo> {
        val w = 1.0; val l = 2.8; val n = 10; val t = ArrayList<Trazo>()
        t.add(rect(w, l))
        for (k in 1 until n) { val y = -l / 2 + l * k / n; t.add(ln(-w / 2, y, w / 2, y)) }
        // flecha de subida: del primer escalón (abajo) hacia arriba
        t.add(C(Pt(0.0, l / 2 - .14), .05)); t.add(ln(0.0, l / 2 - .19, 0.0, -l / 2 + .12))
        t.add(L(listOf(Pt(-.1, -l / 2 + .3), Pt(0.0, -l / 2 + .12), Pt(.1, -l / 2 + .3))))
        return t
    }

    val TODOS: List<Simbolo> = listOf(
        Simbolo("columna", "Columna", "Estructura", listOf(rect(.3, .3), ln(-.15, -.15, .15, .15), ln(-.15, .15, .15, -.15))),
        Simbolo("escalera", "Escalera", "Estructura", escalera()),
        Simbolo("norte", "Norte", "Estructura", listOf(C(Pt(0.0, 0.0), .3), L(listOf(Pt(0.0, -.3), Pt(.12, .2), Pt(0.0, .1), Pt(-.12, .2)), true), T(Pt(0.0, -.45), "N", .18))),
        Simbolo("contacto", "Contacto", "Eléctrico", listOf(C(Pt(0.0, 0.0), .09), ln(-.03, -.045, -.03, .045), ln(.03, -.045, .03, .045))),
        Simbolo("apagador", "Apagador", "Eléctrico", listOf(C(Pt(0.0, 0.0), .09), T(Pt(0.0, 0.0), "S", .1))),
        Simbolo("lampara", "Salida de centro", "Eléctrico", listOf(C(Pt(0.0, 0.0), .12), ln(-.085, -.085, .085, .085), ln(-.085, .085, .085, -.085))),
        Simbolo("carga", "Centro de carga", "Eléctrico", listOf(rect(.4, .15), L(listOf(Pt(-.2, .075), Pt(.2, -.075))))),
        Simbolo("agua", "Salida de agua", "Hidráulico", listOf(C(Pt(0.0, 0.0), .08), C(Pt(0.0, 0.0), .03))),
        Simbolo("coladera", "Coladera", "Hidráulico", listOf(C(Pt(0.0, 0.0), .1), ln(-.1, 0.0, .1, 0.0), ln(0.0, -.1, 0.0, .1))),
        Simbolo("registro", "Registro", "Hidráulico", listOf(rect(.4, .6), ln(-.2, -.3, .2, .3))),
        Simbolo("calentador", "Calentador", "Hidráulico", listOf(C(Pt(0.0, 0.0), .25), T(Pt(0.0, 0.0), "C", .16))),
        Simbolo("wc", "Excusado", "Baño", listOf(rect(.5, .2, 0.0, -.25), elipse(0.0, .1, .19, .25))),
        Simbolo("lavabo", "Lavabo", "Baño", listOf(rect(.55, .45), elipse(0.0, .03, .2, .14))),
        Simbolo("regadera", "Regadera", "Baño", listOf(rect(.9, .9), ln(-.45, -.45, .45, .45), ln(-.45, .45, .45, -.45), C(Pt(0.0, 0.0), .05))),
        Simbolo("tarja", "Tarja", "Cocina", listOf(rect(.8, .55), rect(.32, .38, -.19, .02), rect(.32, .38, .19, .02))),
        Simbolo("estufa", "Estufa", "Cocina", listOf(rect(.76, .6), C(Pt(-.18, -.14), .1), C(Pt(.18, -.14), .1), C(Pt(-.18, .14), .1), C(Pt(.18, .14), .1))),
        Simbolo("refri", "Refrigerador", "Cocina", listOf(rect(.75, .7), T(Pt(0.0, 0.0), "R", .22))),
        Simbolo("lavadora", "Lavadora", "Cocina", listOf(rect(.6, .6), C(Pt(0.0, 0.0), .22))),
        // 2.10: más símbolos de instalaciones (las claves de arriba no cambian)
        Simbolo("contacto_doble", "Contacto doble", "Eléctrico", listOf(C(Pt(0.0, 0.0), .09), ln(-.04, -.045, -.04, .045), ln(-.015, -.045, -.015, .045), ln(.015, -.045, .015, .045), ln(.04, -.045, .04, .045))),
        Simbolo("contacto_tierra", "Contacto con tierra", "Eléctrico", listOf(C(Pt(0.0, 0.0), .09), ln(-.03, -.045, -.03, .045), ln(.03, -.045, .03, .045), ln(-.06, .12, .06, .12), ln(0.0, .09, 0.0, .12))),
        Simbolo("contacto_220", "Contacto 220 V", "Eléctrico", listOf(C(Pt(0.0, 0.0), .1), ln(-.07, -.07, .07, .07), ln(-.07, .07, .07, -.07), T(Pt(0.0, .18), "220", .07))),
        Simbolo("apagador_esc", "Apagador de escalera", "Eléctrico", listOf(C(Pt(0.0, 0.0), .09), T(Pt(0.0, 0.0), "S3", .08))),
        Simbolo("apagador_doble", "Apagador doble", "Eléctrico", listOf(C(Pt(0.0, 0.0), .09), T(Pt(0.0, 0.0), "S2", .08))),
        Simbolo("arbotante", "Arbotante", "Eléctrico", listOf(L(listOf(Pt(-.12, 0.0), Pt(.12, 0.0))), L((0..12).map { val a = Math.PI * it / 12; Pt(.12 * Js.cos(a), .12 * Js.sin(a)) }), ln(-.06, .05, .06, .05))),
        Simbolo("spot", "Spot empotrado", "Eléctrico", listOf(C(Pt(0.0, 0.0), .08), C(Pt(0.0, 0.0), .035))),
        Simbolo("lampara_colgante", "Lámpara colgante", "Eléctrico", listOf(C(Pt(0.0, 0.0), .14), C(Pt(0.0, 0.0), .07), ln(-.14, 0.0, .14, 0.0), ln(0.0, -.14, 0.0, .14))),
        Simbolo("ventilador", "Ventilador de techo", "Eléctrico", listOf<Trazo>(C(Pt(0.0, 0.0), .08)) + (0 until 3).map { k -> L(elipse(0.0, -.3, .06, .2).p.map { mundo(it, Pt(0.0, 0.0), 120.0 * k) }, true) }),
        Simbolo("tv_salida", "Salida de TV", "Eléctrico", listOf(rect(.2, .14), T(Pt(0.0, 0.0), "TV", .07))),
        Simbolo("datos", "Salida de datos", "Eléctrico", listOf(L(listOf(Pt(0.0, -.1), Pt(.1, .08), Pt(-.1, .08)), true), T(Pt(0.0, .03), "D", .07))),
        Simbolo("telefono", "Teléfono", "Eléctrico", listOf(L(listOf(Pt(0.0, -.1), Pt(.1, .08), Pt(-.1, .08)), true), T(Pt(0.0, .03), "T", .07))),
        Simbolo("timbre", "Timbre", "Eléctrico", listOf(C(Pt(0.0, 0.0), .09), L((0..10).map { val a = Math.PI + Math.PI * it / 10; Pt(.05 * Js.cos(a), .02 + .05 * Js.sin(a)) }), ln(-.05, .02, .05, .02))),
        Simbolo("interfon", "Interfón", "Eléctrico", listOf(rect(.16, .22), C(Pt(0.0, -.04), .035), ln(-.04, .06, .04, .06))),
        Simbolo("humo", "Detector de humo", "Eléctrico", listOf(C(Pt(0.0, 0.0), .1), C(Pt(0.0, 0.0), .04), T(Pt(0.0, .17), "DH", .07))),
        Simbolo("medidor_luz", "Medidor de luz", "Eléctrico", listOf(rect(.3, .3), C(Pt(0.0, 0.0), .1), T(Pt(0.0, 0.0), "M", .08))),
        Simbolo("llave_paso", "Llave de paso", "Hidráulico", listOf(L(listOf(Pt(-.12, -.07), Pt(.12, .07), Pt(.12, -.07), Pt(-.12, .07)), true))),
        Simbolo("valvula", "Válvula check", "Hidráulico", listOf(L(listOf(Pt(-.12, -.07), Pt(.12, .07), Pt(.12, -.07), Pt(-.12, .07)), true), ln(0.0, -.12, 0.0, 0.0))),
        Simbolo("bajada", "Bajada pluvial", "Hidráulico", listOf(C(Pt(0.0, 0.0), .07), T(Pt(0.0, .16), "BAP", .07))),
        Simbolo("tuberia_sube", "Sube tubería", "Hidráulico", listOf(C(Pt(0.0, 0.0), .06), ln(0.0, 0.0, .2, -.2), L(listOf(Pt(.12, -.2), Pt(.2, -.2), Pt(.2, -.12))))),
        Simbolo("tinaco", "Tinaco", "Hidráulico", listOf(C(Pt(0.0, 0.0), .55), C(Pt(0.0, 0.0), .45), T(Pt(0.0, 0.0), "TIN", .14))),
        Simbolo("cisterna", "Cisterna", "Hidráulico", listOf(rect(1.6, 1.2), ln(-.8, -.6, .8, .6), ln(-.8, .6, .8, -.6), rect(.6, .6), T(Pt(0.0, .78), "CISTERNA", .12))),
        Simbolo("medidor_agua", "Medidor de agua", "Hidráulico", listOf(C(Pt(0.0, 0.0), .1), T(Pt(0.0, 0.0), "MA", .07))),
        Simbolo("bomba", "Bomba", "Hidráulico", listOf(C(Pt(0.0, 0.0), .12), L(listOf(Pt(-.06, -.08), Pt(.1, 0.0), Pt(-.06, .08)), true))),
        Simbolo("gas_tanque", "Tanque de gas", "Gas", listOf(C(Pt(0.0, 0.0), .5), C(Pt(0.0, 0.0), .1), T(Pt(0.0, .3), "GAS", .12))),
        Simbolo("gas_medidor", "Medidor de gas", "Gas", listOf(rect(.3, .25), T(Pt(0.0, 0.0), "MG", .08))),
        Simbolo("gas_salida", "Salida de gas", "Gas", listOf(C(Pt(0.0, 0.0), .08), L(listOf(Pt(-.05, .04), Pt(0.0, -.05), Pt(.05, .04)), true))),
        Simbolo("gas_llave", "Llave de gas", "Gas", listOf(L(listOf(Pt(-.12, -.07), Pt(.12, .07), Pt(.12, -.07), Pt(-.12, .07)), true), T(Pt(0.0, .16), "G", .07))),
        Simbolo("aire", "Aire acondicionado", "Clima", listOf(rect(.8, .25), ln(-.35, 0.0, .35, 0.0), T(Pt(0.0, .25), "A/A", .09))),
        Simbolo("difusor", "Difusor", "Clima", listOf(rect(.4, .4), rect(.24, .24), ln(-.2, -.2, -.12, -.12), ln(.2, -.2, .12, -.12), ln(-.2, .2, -.12, .12), ln(.2, .2, .12, .12))),
        Simbolo("extractor", "Extractor", "Clima", listOf(rect(.3, .3), C(Pt(0.0, 0.0), .1), ln(-.1, 0.0, .1, 0.0), ln(0.0, -.1, 0.0, .1))),
        Simbolo("nivel_piso", "Nivel de piso", "Estructura", listOf(C(Pt(0.0, 0.0), .1), L(listOf(Pt(0.0, -.1), Pt(.1, 0.0), Pt(0.0, .1), Pt(-.1, 0.0)), true), ln(-.1, 0.0, .1, 0.0))),
        Simbolo("pendiente", "Pendiente", "Estructura", listOf(ln(-.4, 0.0, .4, 0.0), L(listOf(Pt(.28, -.07), Pt(.4, 0.0), Pt(.28, .07))), T(Pt(0.0, -.12), "2%", .1))),
        Simbolo("columna_red", "Columna redonda", "Estructura", listOf(C(Pt(0.0, 0.0), .15), ln(-.106, -.106, .106, .106), ln(-.106, .106, .106, -.106))),
    )

    fun de(clave: String): Simbolo? = TODOS.firstOrNull { it.clave == clave }

    /** Un punto del símbolo (local, en m) llevado al mundo: girado [rot] grados y centrado en [c]. */
    fun mundo(q: Pt, c: Pt, rot: Double): Pt {
        val a = rot * Math.PI / 180; val co = Js.cos(a); val si = Js.sin(a)
        return Pt(c.x + q.x * co - q.y * si, c.y + q.x * si + q.y * co)
    }
}

/** Líneas de corte en planta: letra siguiente libre (A, B, C… sin I ni O). */
object Cortes {
    fun siguiente(elems: List<Elemento>): String {
        val usados = elems.filter { it.tipo == "corte" }.map { it.texto }.toSet()
        for (c in "ABCDEFGHJKLMNPQRSTUVWXYZ") if ("$c" !in usados) return "$c"
        var n = 1; while ("A$n" in usados) n++; return "A$n"
    }
}

/** Ejes con globo: lo que se calcula a partir de la lista (letra siguiente y cotas entre ejes paralelos). */
object Ejes {
    /** Un eje que va más arriba-abajo que de lado se numera (1, 2, 3); uno horizontal lleva letra (A, B, C). */
    fun esVertical(e: Elemento) = Js.abs(e.y2 - e.y) > Js.abs(e.x2 - e.x)

    /** El globo (inicio) va arriba en un eje vertical y a la izquierda en uno horizontal. */
    fun normalizar(e: Elemento): Elemento {
        val voltear = if (esVertical(e)) e.y2 < e.y else e.x2 < e.x
        return if (voltear) e.copy(x = e.x2, y = e.y2, x2 = e.x, y2 = e.y) else e
    }

    /** Nombre siguiente libre para un eje nuevo. */
    fun siguiente(elems: List<Elemento>, vertical: Boolean): String {
        val usados = elems.filter { it.tipo == "eje" }.map { it.texto }.toSet()
        if (vertical) { var n = 1; while ("$n" in usados) n++; return "$n" }
        val letras = "ABCDEFGHJKLMNPQRSTUVWXYZ" // sin I ni O, como en los planos
        for (c in letras) if ("$c" !in usados) return "$c"
        var n = 1; while ("A$n" in usados) n++; return "A$n"
    }

    /**
     * Cotas entre ejes paralelos: para cada grupo de ejes con la misma dirección (±1°), en orden, la distancia de uno
     * al siguiente, sobre una línea perpendicular a los ejes a [fuera] m del inicio (el globo) del eje más saliente.
     * Los ejes se guardan con el globo arriba o a la izquierda ([normalizar]), así los de un grupo miran igual.
     */
    class Cota(val a: Pt, val b: Pt)
    fun cotas(elems: List<Elemento>, fuera: Double = .6): List<Cota> {
        val ejes = elems.filter { it.tipo == "eje" && D(it.p, it.p2) > 1e-6 }
        val usados = HashSet<Int>(); val r = ArrayList<Cota>()
        for (e in ejes) {
            if (e.id in usados) continue
            val L = D(e.p, e.p2); val u = Pt((e.x2 - e.x) / L, (e.y2 - e.y) / L)
            val grupo = ejes.filter { o -> val Lo = D(o.p, o.p2); val c = Js.abs((o.x2 - o.x) / Lo * u.x + (o.y2 - o.y) / Lo * u.y); c > Js.cos(Math.PI / 180) }
            usados.addAll(grupo.map { it.id }); if (grupo.size < 2) continue
            // normal a los ejes; cada eje queda en su desplazamiento sobre ella
            val n = Pt(-u.y, u.x)
            val orden = grupo.sortedBy { it.x * n.x + it.y * n.y }
            // la línea de cotas pasa del lado de los globos (inicio de cada eje), más allá del globo más lejano
            fun alo(q: Pt) = q.x * u.x + q.y * u.y
            val baseAlo = grupo.minOf { alo(it.p) } - fuera
            for (k in 0 until orden.size - 1) {
                val o1 = orden[k]; val o2 = orden[k + 1]
                val d1 = o1.x * n.x + o1.y * n.y; val d2 = o2.x * n.x + o2.y * n.y
                if (d2 - d1 < .005) continue
                val A = Pt(u.x * baseAlo + n.x * d1, u.y * baseAlo + n.y * d1); val B = Pt(u.x * baseAlo + n.x * d2, u.y * baseAlo + n.y * d2)
                r.add(Cota(A, B))
            }
        }
        return r
    }
}

/**
 * Niveles de alzado y corte: lo que no se ve es exacto. Cada nivel vale su altura sobre la línea de terreno (±0.00);
 * sin terreno, el primer nivel que se puso es la referencia y guarda su propio valor.
 */
object NivelesZ {
    /** La referencia: (y del mundo, valor en ella). */
    fun referencia(elems: List<Elemento>): Pair<Double, Double>? {
        elems.firstOrNull { it.tipo == "terreno" }?.let { return it.y to 0.0 }
        return elems.filter { it.tipo == "nivelz" }.minByOrNull { it.id }?.let { it.y to it.valor }
    }
    /** El nivel que se ve en [e] (m). */
    fun valor(elems: List<Elemento>, e: Elemento): Double {
        val r = referencia(elems) ?: return e.valor
        return Js.round((r.second + (r.first - e.y)) * 1000) / 1000
    }
    /** Si [e] es la referencia (sin terreno, el primer nivel). */
    fun esReferencia(elems: List<Elemento>, e: Elemento) = elems.none { it.tipo == "terreno" } && elems.filter { it.tipo == "nivelz" }.minByOrNull { it.id }?.id == e.id
    /** Texto del nivel: "±0.00", "+2.70", "−0.45". */
    fun texto(v: Double): String = if (Js.abs(v) < .0005) "±0.00" else (if (v > 0) "+" else "−") + Js.toFixed(Js.abs(v), 2)
}
