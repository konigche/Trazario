package trazario.core

/**
 * Puerta, ventana o vano en el lado [lado] (recto) de un trazo. [d]: distancia en m del inicio del lado (su primer
 * vértice, sobre la línea dibujada) al centro del vano; así, si el lado cambia de medida, el vano queda a la misma
 * distancia de esa esquina. [abre]: hacia qué cara abre la hoja (+1 la de la normal izquierda, −1 la otra).
 * [mano]: +1 bisagra del lado del inicio, −1 del lado del final. Alturas en m (0 = sin dato).
 */
data class Vano(
    val lado: Int, val d: Double, val ancho: Double, val tipo: String,
    val abre: Int = 1, val mano: Int = 1, val alfeizar: Double = 0.0, val dintel: Double = 0.0,
    /** 2.18: hojas de una corrediza (0 = 2, lo de siempre). */
    val hojas: Int = 0,
    /** 2.18: bit 1 = sin antepecho (llega al piso), bit 2 = sin cerramiento (llega al techo). */
    val flags: Int = 0,
) {
    /** 2.18: «antepecho» es la altura del alféizar; «cerramiento» la del dintel (Rafael los nombra así en obra). */
    val sinAntepecho get() = flags and 1 != 0
    val sinCerramiento get() = flags and 2 != 0
    val nHojas get() = if (hojas > 0) hojas else 2

    companion object {
        /** Tipos, en el orden del menú: clave, nombre y ancho por defecto. */
        val TIPOS = listOf(
            Triple("puerta", "Puerta", .90), Triple("doble", "Puerta doble", 1.40), Triple("corrediza", "Puerta corrediza", 1.60),
            Triple("ventana", "Ventana", 1.20), Triple("vcorrediza", "Ventana corrediza", 1.50), Triple("vano", "Hueco (vano)", .90),
        )
        fun nombre(tipo: String) = TIPOS.firstOrNull { it.first == tipo }?.second ?: "Vano"
        fun esPuerta(tipo: String) = tipo == "puerta" || tipo == "doble" || tipo == "corrediza"
        fun esVentana(tipo: String) = tipo == "ventana" || tipo == "vcorrediza"
    }
}

/** Punto en metros (eje Y hacia abajo). Inmutable: la web nunca modifica un punto en su lugar. */
data class Pt(val x: Double, val y: Double)

/** Unión de un extremo de un trazo abierto con otro trazo: en un vértice (v) o sobre un lado (seg, t). */
data class Union(val end: Int, val host: Int, val v: Int? = null, val seg: Int? = null, val t: Double? = null)

/**
 * Polilínea con arcos: pts, bulge por lado (tan(θ/4), convención DXF) y cerrada o abierta.
 * Es lo que devuelve offsetPoly; Forma le agrega lo de un trazo del plano.
 */
open class Poli(
    var pts: MutableList<Pt>,
    var bulge: MutableList<Double>,
    var closed: Boolean,
)

/** Línea de referencia del muro: interior, eje o exterior (como ArchiCAD). */
enum class Ref(val clave: String) { INTERIOR("i"), EJE("c"), EXTERIOR("e");
    companion object { fun de(c: String?) = entries.firstOrNull { it.clave == c } ?: EJE }
}

class Forma(
    var id: Int,
    closed: Boolean,
    pts: MutableList<Pt>,
    bulge: MutableList<Double>,
    var ths: MutableList<Double>,
    var fixed: MutableList<Boolean>,
    var seed: Double,
    var att: MutableList<Union> = mutableListOf(),
    /** Línea de referencia por lado: "i" interior, "c" eje, "e" exterior. Datos viejos: todo "c". */
    var refs: MutableList<String> = MutableList(bulge.size) { "c" },
    /** Trazos abiertos: hacia qué lado (+1/−1 respecto a la normal izquierda) está "adentro"; 0 = deducirlo. */
    var cara: Int = 0,
    /** Local (trazo cerrado): nombre ("Recámara 1") y altura de piso a plafón en m (0 = sin dato). */
    var nombre: String = "",
    var altura: Double = 0.0,
    /** Puertas, ventanas y vanos en los lados rectos del trazo. */
    var vanos: MutableList<Vano> = mutableListOf(),
) : Poli(pts, bulge, closed) {
    /**
     * 2.15: trazo a mano alzada (corrección en 0 %): se ve como se dibujó, en una sola línea continua, y se mide por su
     * largo total. «Corregir» lo vuelve geometría limpia.
     */
    var libre = false
    /** 2.15: puntas separadas a mano («Separar»): bit 1 = inicio, bit 2 = final. No se unen solas a otra punta. */
    var suelto = 0
    /**
     * 2.17 «trazo doble»: la línea que dibujaste a mano (mundo) y, por vértice, el punto de esa línea que le toca. Se ve
     * tu línea (acomodada a cada lado exacto) y se mide la geometría. Vacío = se ve como siempre.
     */
    var mano: MutableList<Pt> = mutableListOf()
    var manoIdx: MutableList<Int> = mutableListOf()

    /**
     * 2.18, por lado: uso ("" muro, "bajo" muro bajo, "barra", y en un trazo cerrado "isla", "mesa" o "columna"), altura
     * en m (0 = la del local o 2.50) y desfase de la cara cercana de una barra desde la línea dibujada (m). Vacías = muro
     * normal (los archivos viejos y los trazos nuevos). Pueden ser más cortas que los lados: se leen con [uso], [alt], [desf].
     */
    var usos: MutableList<String> = mutableListOf()
    var alts: MutableList<Double> = mutableListOf()
    var desfs: MutableList<Double> = mutableListOf()
    fun uso(i: Int) = usos.getOrNull(i) ?: ""
    fun alt(i: Int) = alts.getOrNull(i) ?: 0.0
    fun desf(i: Int) = desfs.getOrNull(i) ?: 0.0
    fun tieneExtras() = usos.any { it.isNotEmpty() } || alts.any { it != 0.0 } || desfs.any { it != 0.0 }
    /** Todo el trazo es un objeto (isla, mesa, columna): no es muro ni forma cuartos. */
    val esObjeto get() = closed && usos.isNotEmpty() && (0 until pts.size).all { uso(it) in Forma.OBJETOS }
    /** Las listas por lado con al menos [m] renglones (lo que falta es muro normal). */
    fun extrasA(m: Int) { while (usos.size < m) usos.add(""); while (alts.size < m) alts.add(0.0); while (desfs.size < m) desfs.add(0.0) }
    /** El lado j se partió en dos (j y j+1): el nuevo hereda lo del j. */
    fun extrasInsertar(j: Int) { if (!tieneExtras()) return; extrasA(j + 1); usos.add(j + 1, usos[j]); alts.add(j + 1, alts[j]); desfs.add(j + 1, desfs[j]) }
    fun extrasQuitar(j: Int) { if (j < usos.size) usos.removeAt(j); if (j < alts.size) alts.removeAt(j); if (j < desfs.size) desfs.removeAt(j) }
    /** Reordena las listas por lado como [orden] (índices viejos), si hay algo que reordenar. */
    fun extrasReordenar(m: Int, orden: List<Int>) { if (!tieneExtras()) return; extrasA(m)
        val u = orden.map { usos[it] }; val a = orden.map { alts[it] }; val d = orden.map { desfs[it] }
        usos = u.toMutableList(); alts = a.toMutableList(); desfs = d.toMutableList() }
    fun copiarExtras(de: Forma) { usos = de.usos.toMutableList(); alts = de.alts.toMutableList(); desfs = de.desfs.toMutableList() }

    /** Copia profunda, como JSON.parse(JSON.stringify(s)): -0 pasa a 0. */
    fun copia(): Forma = Forma(id, closed, pts.map { Pt(z(it.x), z(it.y)) }.toMutableList(),
        bulge.map { z(it) }.toMutableList(), ths.map { z(it) }.toMutableList(), fixed.toMutableList(), z(seed),
        att.map { it.copy(t = it.t?.let(::z)) }.toMutableList(), refs.toMutableList(), cara, nombre, z(altura), vanos.toMutableList())
        .also { it.libre = libre; it.suelto = suelto; it.mano = mano.toMutableList(); it.manoIdx = manoIdx.toMutableList(); it.copiarExtras(this) }

    fun ref(i: Int) = refs.getOrNull(i) ?: "c"

    override fun equals(other: Any?): Boolean = other is Forma && id == other.id && closed == other.closed &&
        pts == other.pts && bulge == other.bulge && ths == other.ths && fixed == other.fixed && seed == other.seed && att == other.att &&
        refs == other.refs && cara == other.cara && nombre == other.nombre && altura == other.altura && vanos == other.vanos &&
        libre == other.libre && suelto == other.suelto && usos == other.usos && alts == other.alts && desfs == other.desfs
    override fun hashCode(): Int = id
    override fun toString() = "Forma(id=$id, closed=$closed, pts=$pts, bulge=$bulge, ths=$ths, fixed=$fixed, att=$att)"

    companion object {
        private fun z(v: Double) = if (v == 0.0) 0.0 else v
        /** Usos de un trazo cerrado entero (no son muro). */
        val OBJETOS = setOf("isla", "mesa", "columna")
        /** Usos que se pueden elegir, con su nombre. */
        val USOS = listOf("" to "Muro", "bajo" to "Muro bajo", "barra" to "Barra", "isla" to "Isla", "mesa" to "Mesa", "columna" to "Columna")
        fun nombreUso(u: String) = USOS.firstOrNull { it.first == u }?.second ?: "Muro"
        /** Altura por defecto de cada uso (m). */
        fun alturaUso(u: String) = when (u) { "bajo" -> 1.00; "barra" -> .90; "isla" -> .90; "mesa" -> .75; else -> 0.0 }
    }
}

/** Vista: pantalla = mundo·z + (x, y), en px CSS (dp en Android). */
data class Vista(var x: Double = 0.0, var y: Double = 0.0, var z: Double = 60.0)

/** Preferencias guardadas: corrección k (0–100), orto, dibujar con el dedo y ancla por defecto. */
data class Prefs(
    var k: Double = 50.0, var orto: Boolean = true, var finger: Boolean = false, var anc: String = "a",
    /** Línea de referencia para muros nuevos (por defecto interior, como se levanta en obra). */
    var ref: String = "i",
    /** Ajuste al cambiar una medida: "v" Vértice (solo se mueve lo afectado) o "e" Escuadra (conserva ángulos). */
    var ajuste: String = "v",
    /** Tinta: "auto", "viwoods", "rapida" (búfer frontal) o "basica". */
    var tinta: String = "auto",
    /** Cotas visibles; si están ocultas solo se ven las del trazo elegido o el que se edita. */
    var cotas: Boolean = true,
    /** 2.6: áreas de los cuartos visibles; si están ocultas solo se ve la del trazo o cuarto elegido (el nombre y la altura siempre). */
    var areas: Boolean = true,
    /** Barra de herramientas desplegada (false = recogida en un botón). */
    var barra: Boolean = true,
    /** Cotas totales de los locales (ancho y alto completos) cuando ningún lado las da. */
    var totales: Boolean = true,
    /** Carpeta de respaldo (URI de árbol de documentos de Android) y su nombre para mostrar; vacío = sin respaldo. */
    var respaldo: String = "", var respaldoNombre: String = "",
    /** Respaldar al salir de una hoja que cambió (si no, solo a mano desde la libreta). */
    var respaldoAuto: Boolean = true,
    /** 2.11: imán: las puntas sueltas de un trazo nuevo se pegan al vértice o muro cercano. */
    var iman: Boolean = true,
    /** 2.11: animaciones con resorte en los menús y el zoom (solo en Android normal; en tinta electrónica nunca). */
    var animaciones: Boolean = true,
    /** 2.14: qué quita la goma: "partes" (el pedazo entre cruces; recorta si empieza en una punta), "recortar" (solo puntas que se pasan) o "completo". */
    var modoGoma: String = "partes",
    /** 2.16: toque con dos dedos = deshacer, con tres = rehacer. */
    var gestos: Boolean = true,
    /** 2.17: al corregir un trazo a mano alzada se sigue viendo tu línea (se mide la geometría corregida). */
    var trazoDoble: Boolean = true,
    /** 2.20: formas cerradas chicas por ajuste (círculo, triángulo, cuadrilátero); ver [FormasCerradas]. */
    var formas: Boolean = true,
)

fun deepCopy(shapes: List<Forma>): MutableList<Forma> = shapes.map { it.copia() }.toMutableList()
