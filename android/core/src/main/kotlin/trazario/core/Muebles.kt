package trazario.core

import trazario.core.Simbolos.C
import trazario.core.Simbolos.L
import trazario.core.Simbolos.T
import trazario.core.Simbolos.Trazo

/**
 * Muebles modulares por espacio, con medidas estándar en metros (editables con el teclado flotante).
 * Se dibujan con ancho (eje x local) y fondo (eje y local); el respaldo va en y = −fondo/2, contra el muro.
 */
object Muebles {
    class Mueble(val clave: String, val nombre: String, val ancho: Double, val fondo: Double, val dibujo: (Double, Double) -> List<Trazo>)
    class Espacio(val nombre: String, val muebles: List<Mueble>)

    private fun rect(x0: Double, y0: Double, x1: Double, y1: Double) = L(listOf(Pt(x0, y0), Pt(x1, y0), Pt(x1, y1), Pt(x0, y1)), true)
    private fun ln(x0: Double, y0: Double, x1: Double, y1: Double) = L(listOf(Pt(x0, y0), Pt(x1, y1)))
    private fun caja(w: Double, f: Double) = rect(-w / 2, -f / 2, w / 2, f / 2)
    private fun elipse(cx: Double, cy: Double, rx: Double, ry: Double, n: Int = 24) =
        L((0 until n).map { val a = 2 * Math.PI * it / n; Pt(cx + rx * Js.cos(a), cy + ry * Js.sin(a)) }, true)

    private fun cama(w: Double, f: Double): List<Trazo> {
        val t = arrayListOf<Trazo>(caja(w, f), ln(-w / 2, -f / 2 + .08, w / 2, -f / 2 + .08))
        // almohadas: una en camas angostas, dos en las demás; y la sábana doblada
        val n = if (w < 1.2) 1 else 2; val aw = (w - .2 - (n - 1) * .1) / n
        for (i in 0 until n) { val x = -w / 2 + .1 + i * (aw + .1); t.add(rect(x, -f / 2 + .14, x + aw, -f / 2 + .48)) }
        t.add(ln(-w / 2, -f / 2 + .62, w / 2, -f / 2 + .62)); t.add(ln(-w / 2, -f / 2 + .62, -w / 2 + .3, -f / 2 + .8))
        return t
    }
    private fun sofa(w: Double, f: Double): List<Trazo> {
        val b = .18; val br = .16; val t = arrayListOf<Trazo>(caja(w, f), ln(-w / 2 + br, -f / 2 + b, w / 2 - br, -f / 2 + b),
            ln(-w / 2 + br, -f / 2 + b, -w / 2 + br, f / 2), ln(w / 2 - br, -f / 2 + b, w / 2 - br, f / 2))
        // cojines
        val n = Js.max(1.0, Js.round((w - 2 * br) / .65)).toInt(); val cw = (w - 2 * br) / n
        for (i in 1 until n) { val x = -w / 2 + br + i * cw; t.add(ln(x, -f / 2 + b, x, f / 2)) }
        return t
    }
    private fun mesa(w: Double, f: Double, sillas: Int): List<Trazo> {
        val t = arrayListOf<Trazo>(caja(w, f)); val s = .42; val g = .06
        val porLado = Js.max(1.0, Js.floor(sillas / 2.0)).toInt()
        for (lado in listOf(-1, 1)) for (i in 0 until porLado) {
            val x = -w / 2 + w * (i + .5) / porLado
            val y0 = if (lado < 0) -f / 2 - g - s * .75 else f / 2 + g; t.add(rect(x - s / 2, y0, x + s / 2, y0 + s * .75))
        }
        if (sillas % 2 == 1 || sillas >= 6) for (lado in listOf(-1, 1)) { val x0 = if (lado < 0) -w / 2 - g - s * .75 else w / 2 + g; t.add(rect(x0, -s / 2, x0 + s * .75, s / 2)) }
        return t
    }
    private fun mesaRedonda(w: Double, sillas: Int): List<Trazo> {
        val r = w / 2; val t = arrayListOf<Trazo>(C(Pt(0.0, 0.0), r))
        for (i in 0 until sillas) { val a = 2 * Math.PI * i / sillas; val c = Pt(Js.cos(a) * (r + .25), Js.sin(a) * (r + .25)); t.add(C(c, .2)) }
        return t
    }
    private fun closet(w: Double, f: Double): List<Trazo> {
        // módulo de closet: puertas al frente, tubo al centro y ganchos
        val t = arrayListOf<Trazo>(caja(w, f), ln(-w / 2, f / 2 - .04, w / 2, f / 2 - .04), ln(-w / 2 + .05, 0.0, w / 2 - .05, 0.0))
        var x = -w / 2 + .12; while (x < w / 2 - .08) { t.add(ln(x - .04, -.12, x + .04, .12)); x += .12 }
        return t
    }
    private fun cajonera(w: Double, f: Double): List<Trazo> = listOf(caja(w, f), ln(-w / 2, -f / 2, w / 2, f / 2), ln(-w / 2, f / 2, w / 2, -f / 2))
    private fun entrepanos(w: Double, f: Double): List<Trazo> = listOf(caja(w, f), ln(-w / 2, -f / 6, w / 2, -f / 6), ln(-w / 2, f / 6, w / 2, f / 6))
    private fun auto(w: Double, f: Double): List<Trazo> {
        val t = arrayListOf<Trazo>(L(listOf(Pt(-w / 2 + .15, -f / 2), Pt(w / 2 - .15, -f / 2), Pt(w / 2, -f / 2 + .3), Pt(w / 2, f / 2 - .25),
            Pt(w / 2 - .2, f / 2), Pt(-w / 2 + .2, f / 2), Pt(-w / 2, f / 2 - .25), Pt(-w / 2, -f / 2 + .3)), true))
        t.add(rect(-w / 2 + .15, -f / 2 + 1.1, w / 2 - .15, -f / 2 + 1.6)); t.add(rect(-w / 2 + .15, f / 2 - 1.3, w / 2 - .15, f / 2 - .95))
        return t
    }
    private fun conTexto(t: List<Trazo>, s: String, w: Double, f: Double) = t + T(Pt(0.0, 0.0), s, Js.min(.25, Js.min(w, f) * .3))

    val ESPACIOS: List<Espacio> = listOf(
        Espacio("Recámara", listOf(
            Mueble("cama_ind", "Cama individual", 1.00, 1.90, ::cama), Mueble("cama_mat", "Cama matrimonial", 1.35, 1.90, ::cama),
            Mueble("cama_queen", "Cama queen", 1.55, 2.00, ::cama), Mueble("cama_king", "Cama king", 1.95, 2.00, ::cama),
            Mueble("buro", "Buró", .50, .40, { w, f -> listOf(caja(w, f), C(Pt(0.0, 0.0), Js.min(w, f) * .25)) }),
            Mueble("comoda", "Cómoda", 1.20, .50, ::cajonera), Mueble("escritorio", "Escritorio", 1.20, .60, { w, f -> listOf(caja(w, f), rect(-.22, f / 2 + .04, .22, f / 2 + .42)) }),
        )),
        Espacio("Sala", listOf(
            Mueble("sofa3", "Sofá 3 plazas", 2.10, .90, ::sofa), Mueble("sofa2", "Sofá 2 plazas", 1.60, .90, ::sofa), Mueble("sillon", "Sillón", .90, .90, ::sofa),
            Mueble("mesa_centro", "Mesa de centro", 1.10, .60, { w, f -> listOf(caja(w, f), caja(w - .1, f - .1)) }),
            Mueble("tv", "Mueble de TV", 1.80, .45, { w, f -> listOf(caja(w, f), rect(-w * .35, -f / 2, w * .35, -f / 2 + .06)) }),
        )),
        Espacio("Comedor", listOf(
            Mueble("mesa4", "Mesa para 4", 1.20, .80, { w, f -> mesa(w, f, 4) }), Mueble("mesa6", "Mesa para 6", 1.80, .90, { w, f -> mesa(w, f, 6) }),
            Mueble("mesa_red", "Mesa redonda", 1.10, 1.10, { w, _ -> mesaRedonda(w, 4) }), Mueble("trinchador", "Trinchador", 1.60, .45, ::cajonera),
        )),
        Espacio("Cocina", listOf(
            Mueble("gabinete", "Gabinete 60", .60, .60, { w, f -> listOf(caja(w, f), ln(-w / 2, f / 2 - .05, w / 2, f / 2 - .05)) }),
            Mueble("tarja_m", "Tarja", .80, .60, { w, f -> listOf(caja(w, f), rect(-w / 2 + .06, -f / 2 + .08, w / 2 - .06, f / 2 - .08), C(Pt(0.0, -f / 2 + .05), .025)) }),
            Mueble("estufa_m", "Estufa", .76, .60, { w, f -> listOf(caja(w, f), C(Pt(-w / 4, -f / 4), .09), C(Pt(w / 4, -f / 4), .09), C(Pt(-w / 4, f / 4), .09), C(Pt(w / 4, f / 4), .09)) }),
            Mueble("refri_m", "Refrigerador", .80, .75, { w, f -> conTexto(listOf(caja(w, f)), "R", w, f) }),
            Mueble("alacena", "Alacena", .60, .35, ::entrepanos), Mueble("isla", "Isla", 1.50, .90, { w, f -> listOf(caja(w, f), caja(w - .1, f - .1)) }),
        )),
        Espacio("Baño", listOf(
            Mueble("wc_m", "Excusado", .40, .70, { w, f -> listOf(rect(-w / 2, -f / 2, w / 2, -f / 2 + .2), elipse(0.0, -f / 2 + .2 + (f - .2) / 2, w * .48, (f - .2) / 2)) }),
            Mueble("lavabo_m", "Lavabo", .55, .45, { w, f -> listOf(caja(w, f), elipse(0.0, .02, w * .36, f * .32)) }),
            Mueble("regadera_m", "Regadera", .90, .90, { w, f -> listOf(caja(w, f), ln(-w / 2, -f / 2, w / 2, f / 2), ln(-w / 2, f / 2, w / 2, -f / 2), C(Pt(0.0, 0.0), .05)) }),
            Mueble("tina", "Tina", 1.70, .75, { w, f -> listOf(caja(w, f), elipse(0.0, 0.0, w / 2 - .08, f / 2 - .08), C(Pt(-w / 2 + .2, 0.0), .03)) }),
        )),
        Espacio("Closet", listOf(
            Mueble("closet", "Closet con tubo", 1.20, .60, ::closet), Mueble("closet_cajones", "Cajonera", .60, .60, ::cajonera),
            Mueble("closet_entrepanos", "Entrepaños", .60, .60, ::entrepanos), Mueble("zapatera", "Zapatera", .60, .35, ::entrepanos),
        )),
        Espacio("Vestíbulo", listOf(
            Mueble("consola", "Consola", 1.00, .35, { w, f -> listOf(caja(w, f)) }), Mueble("banca", "Banca", 1.20, .40, { w, f -> listOf(caja(w, f), ln(-w / 2, 0.0, w / 2, 0.0)) }),
            Mueble("perchero", "Perchero", .40, .40, { w, _ -> listOf(C(Pt(0.0, 0.0), w / 2), C(Pt(0.0, 0.0), .04)) }),
        )),
        Espacio("Terraza", listOf(
            Mueble("mesa_ext", "Mesa redonda", .90, .90, { w, _ -> mesaRedonda(w, 4) }), Mueble("camastro", "Camastro", .70, 1.90, { w, f -> listOf(caja(w, f), ln(-w / 2, -f / 2 + .6, w / 2, -f / 2 + .6)) }),
            Mueble("asador", "Asador", .80, .60, { w, f -> listOf(caja(w, f), C(Pt(0.0, 0.0), Js.min(w, f) * .35)) }), Mueble("maceta", "Maceta", .50, .50, { w, _ -> listOf(C(Pt(0.0, 0.0), w / 2), C(Pt(0.0, 0.0), w / 4)) }),
        )),
        Espacio("Cochera", listOf(
            Mueble("auto", "Automóvil", 1.80, 4.50, ::auto), Mueble("camioneta", "Camioneta", 2.00, 5.20, ::auto),
            Mueble("moto", "Motocicleta", .80, 2.10, { w, f -> listOf(elipse(0.0, 0.0, w / 2, f / 2), C(Pt(0.0, -f / 2 + .3), .25), C(Pt(0.0, f / 2 - .3), .25)) }),
        )),
    )

    val TODOS: List<Mueble> = ESPACIOS.flatMap { it.muebles }
    fun de(clave: String): Mueble? = TODOS.firstOrNull { it.clave == clave }
    fun esCloset(clave: String) = clave.startsWith("closet") || clave == "zapatera"

    /** El espacio que corresponde al nombre de un local ("Recámara 2" → Recámara); null si no se reconoce. */
    fun espacioDe(nombre: String): Espacio? {
        val n = nombre.lowercase()
        val alias = mapOf("estudio" to "Recámara", "cuarto" to "Recámara", "baño" to "Baño", "medio baño" to "Baño", "patio" to "Terraza",
            "jardín" to "Terraza", "garage" to "Cochera", "pasillo" to "Vestíbulo", "vestidor" to "Closet", "lavandería" to "Cocina")
        return ESPACIOS.firstOrNull { n.startsWith(it.nombre.lowercase()) } ?: alias.entries.firstOrNull { n.startsWith(it.key) }?.let { a -> ESPACIOS.first { it.nombre == a.value } }
    }

    /** Trazos de un mueble con sus medidas actuales. */
    fun trazos(e: Elemento): List<Trazo> = de(e.clave)?.dibujo?.invoke(e.ancho, e.fondo) ?: emptyList()
    fun radio(e: Elemento) = Js.hypot(e.ancho, e.fondo) / 2
}
