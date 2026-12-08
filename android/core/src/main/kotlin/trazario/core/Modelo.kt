package trazario.core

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
) : Poli(pts, bulge, closed) {
    /** Copia profunda, como JSON.parse(JSON.stringify(s)): -0 pasa a 0. */
    fun copia(): Forma = Forma(id, closed, pts.map { Pt(z(it.x), z(it.y)) }.toMutableList(),
        bulge.map { z(it) }.toMutableList(), ths.map { z(it) }.toMutableList(), fixed.toMutableList(), z(seed),
        att.map { it.copy(t = it.t?.let(::z)) }.toMutableList())

    override fun equals(other: Any?): Boolean = other is Forma && id == other.id && closed == other.closed &&
        pts == other.pts && bulge == other.bulge && ths == other.ths && fixed == other.fixed && seed == other.seed && att == other.att
    override fun hashCode(): Int = id
    override fun toString() = "Forma(id=$id, closed=$closed, pts=$pts, bulge=$bulge, ths=$ths, fixed=$fixed, att=$att)"

    private companion object { fun z(v: Double) = if (v == 0.0) 0.0 else v }
}

/** Vista: pantalla = mundo·z + (x, y), en px CSS (dp en Android). */
data class Vista(var x: Double = 0.0, var y: Double = 0.0, var z: Double = 60.0)

/** Preferencias guardadas: corrección k (0–100), orto, dibujar con el dedo y ancla por defecto. */
data class Prefs(var k: Double = 50.0, var orto: Boolean = true, var finger: Boolean = false, var anc: String = "a")

fun deepCopy(shapes: List<Forma>): MutableList<Forma> = shapes.map { it.copia() }.toMutableList()
