package trazario.core

/**
 * 2.21: los muebles y escaleras de la planta como volúmenes sencillos (huella en planta + de qué altura a qué altura),
 * para que salgan en cortes y fachadas. Rafael: «los cortes también deben mostrar los muebles».
 *
 * Cada pieza se arma con pocas cajas que dan su silueta reconocible de lado o de frente: la mesa con su cubierta y
 * patas, el sofá con asiento, respaldo y brazos, la cama con su cabecera, el excusado con su tanque. Medidas típicas
 * de México (sin confirmar con Rafael). El respaldo del mueble va en y = −fondo/2 (contra el muro), como en la planta.
 */
object Volumenes {
    /** Huella en planta (metros, mundo) y alturas desde el piso. */
    class Vol(val pts: List<Pt>, val z0: Double, val z1: Double)

    /** Caja local: x a lo ancho, y de fondo (y = −f/2 es el respaldo). */
    private class B(val x0: Double, val y0: Double, val x1: Double, val y1: Double, val z0: Double, val z1: Double)

    /** Alturas por clave (la primera que empiece igual). 0 = no sale en cortes (tapete, pasto, regadera…). */
    private val ALTURAS: List<Pair<String, Double>> = listOf(
        "tapete" to 0.0, "cesped" to 0.0, "pastos" to 0.0, "cubresuelo" to 0.0, "piedras" to 0.0, "rocas" to 0.0, "regadera" to 0.0,
        "alberca" to 0.0, "tendedero" to 0.0, "sombrilla" to 0.0,
        "refri_duplex" to 1.85, "refri" to 1.80, "alacena" to 2.10, "despensa" to 2.10, "closet" to 2.40, "ropero" to 2.00,
        "vitrina" to 2.00, "cava" to 1.80, "librero" to 2.00, "anaquel" to 1.80, "archivero" to 1.30, "cajonera_alta" to 1.30,
        "lav_sec" to 1.80, "perchero" to 1.80, "lampara_pie" to 1.60, "litera" to 1.60, "boiler" to 1.20, "calentador" to 1.20,
        "zapat" to 1.00, "juguetero" to 1.00, "cuna" to 1.00, "piano_cola" to 1.00, "piano" to 1.25, "chimenea" to 1.10,
        "bar" to 1.10, "barra" to 1.05, "desayunador" to 1.05, "recepcion" to 1.10, "copiadora" to 1.10, "asador" to 1.00,
        "fogatero" to .45, "cambiador" to .95, "lavadero" to .90, "planchado" to .90, "banco_trabajo" to .90,
        "gabinete" to .90, "tarja" to .90, "fregadero" to .90, "estufa" to .90, "parrilla" to .90, "lavavajillas" to .90, "horno" to .90,
        "isla" to .90, "lavadora" to .90, "secadora" to .90, "lavabo" to .85, "ovalin" to .85, "mueble_bano" to .85,
        "comoda" to .85, "recibidor" to .85, "consola" to .80, "credenza" to .75, "trinchador" to .90, "tocador" to .75,
        "tina_exenta" to .60, "tina" to .55, "hidromasaje" to .60, "jacuzzi" to .80, "buro" to .55, "tv" to .50,
        "banca" to .45, "puf" to .42, "camastro" to .40, "hamaca" to .90, "bidet" to .40, "fuente" to .80, "maceta" to .50,
        "macetero" to .50, "jardinera" to .45, "bote" to .65, "paraguero" to .60, "cajon" to 0.0,
        "auto" to 1.45, "camioneta" to 1.85, "pickup" to 1.85, "moto" to 1.10, "bici" to 1.00, "caminadora" to 1.40,
        "eliptica" to 1.60, "banco_pesas" to .50, "mancuernas" to .80,
    )

    private fun altura(clave: String): Double = ALTURAS.firstOrNull { clave.startsWith(it.first) }?.second ?: .75

    /** Las cajas de la silueta de cada pieza, en coordenadas locales. */
    private fun cajas(clave: String, w: Double, f: Double): List<B> {
        val x0 = -w / 2; val x1 = w / 2; val y0 = -f / 2; val y1 = f / 2
        fun todo(z0: Double, z1: Double) = B(x0, y0, x1, y1, z0, z1)
        fun patas(h: Double): List<B> { val p = Js.min(.05, Js.min(w, f) / 6); val m = Js.min(.04, Js.min(w, f) / 10)
            return listOf(B(x0 + m, y0 + m, x0 + m + p, y0 + m + p, 0.0, h), B(x1 - m - p, y0 + m, x1 - m, y0 + m + p, 0.0, h),
                B(x0 + m, y1 - m - p, x0 + m + p, y1 - m, 0.0, h), B(x1 - m - p, y1 - m - p, x1 - m, y1 - m, 0.0, h)) }
        fun mesa(h: Double) = listOf(todo(h - .04, h)) + patas(h - .04)
        val c = clave
        return when {
            c.startsWith("mesa_centro") -> mesa(.42)
            c.startsWith("mesa_lateral") -> mesa(.55)
            c.startsWith("mesa") || c.startsWith("juntas") || c.startsWith("escritorio") || c.startsWith("estacion") ||
                c.startsWith("comedor") -> mesa(.76)
            c.startsWith("silla") -> listOf(todo(.42, .46), B(x0, y0, x1, y0 + Js.min(.05, f / 6), .46, .90)) + patas(.42)
            c.startsWith("sofa") || c.startsWith("sillon") || c.startsWith("loveseat") || c.startsWith("reclinable") || c.startsWith("sala_ext") -> {
                val br = Js.min(.16, w / 6); val re = Js.min(.18, f / 4)
                listOf(todo(0.0, .42), B(x0, y0, x1, y0 + re, .42, .80), B(x0, y0 + re, x0 + br, y1, .42, .62), B(x1 - br, y0 + re, x1, y1, .42, .62))
            }
            c.startsWith("cama") -> listOf(todo(0.0, .50), B(x0, y0, x1, y0 + Js.min(.05, f / 10), 0.0, 1.00))
            c == "wc_susp" -> listOf(B(x0, y0 + Js.min(.10, f / 4), x1, y1, .22, .40), B(x0, y0, x1, y0 + Js.min(.10, f / 4), .22, .40))
            c.startsWith("wc") -> { val t = Js.min(.20, f * .3); listOf(B(x0 + w * .1, y0 + t, x1 - w * .1, y1, 0.0, .40), B(x0, y0, x1, y0 + t, 0.0, .75)) }
            c.startsWith("auto") || c == "camioneta" || c == "pickup" -> {
                // de lado: llantas, carrocería y cabina; de frente: lo mismo, más angosto arriba
                val H = altura(c); val r = Js.min(.34, H * .24); val ll = Js.min(.62, f * .15); val ay = f * .32
                val cab0 = if (c == "pickup") -f * .05 else -f * .22; val cab1 = if (c == "pickup") f * .2 else f * .18
                listOf(B(x0, y0, x1, y1, r * .7, H * .58), B(x0 + w * .08, cab0, x1 - w * .08, cab1, H * .58, H),
                    B(x0, -ay - ll / 2, x0 + .22, -ay + ll / 2, 0.0, r * .7), B(x1 - .22, -ay - ll / 2, x1, -ay + ll / 2, 0.0, r * .7),
                    B(x0, ay - ll / 2, x0 + .22, ay + ll / 2, 0.0, r * .7), B(x1 - .22, ay - ll / 2, x1, ay + ll / 2, 0.0, r * .7))
            }
            c == "mingitorio" -> listOf(todo(.45, 1.05))
            c == "lavabo_ped" -> listOf(todo(.72, .86), B(-Js.min(.09, w / 4), y0, Js.min(.09, w / 4), y0 + Js.min(.18, f / 2), 0.0, .72))
            c == "campana" -> listOf(todo(1.60, 2.30))
            c == "microondas" -> listOf(todo(.90, 1.20))
            c == "pizarron" -> listOf(todo(.90, 2.10))
            c == "toallero" -> listOf(todo(.90, 1.10))
            else -> { val h = altura(c); if (h <= 0) emptyList() else listOf(todo(0.0, h)) }
        }
    }

    // ---------- el mueble visto en un corte o fachada ----------
    /** Clave del elemento «mueble» que guarda lo que se ve de un mueble en un corte o fachada (líneas en [Elemento.texto]). */
    const val VISTA = "vista"

    /** Elemento con las líneas [L] (coordenadas de la hoja), centrado en su caja; se dibuja en gris y no se elige. */
    fun visto(L: List<Simbolos.Trazo>): Elemento {
        val P = L.flatMap { (it as Simbolos.L).p }
        val x0 = P.minOf { it.x }; val x1 = P.maxOf { it.x }; val y0 = P.minOf { it.y }; val y1 = P.maxOf { it.y }
        val cx = (x0 + x1) / 2; val cy = (y0 + y1) / 2
        fun n(v: Double) = Js.toFixed(v, 3).trimEnd('0').trimEnd('.').ifEmpty { "0" }.let { if (it == "-0") "0" else it }
        val texto = L.joinToString("|") { t -> t as Simbolos.L; (if (t.cerrada) "c" else "") + t.p.joinToString(";") { n(it.x - cx) + "," + n(it.y - cy) } }
        return Elemento(0, "mueble", cx, cy, clave = VISTA, texto = texto, ancho = Js.max(.01, x1 - x0), fondo = Js.max(.01, y1 - y0))
    }

    private val cache = HashMap<String, List<Simbolos.Trazo>>()
    /** Las líneas de un mueble visto (relativas a su centro). Se leen una vez por texto. */
    fun trazosVisto(e: Elemento): List<Simbolos.Trazo> {
        cache[e.texto]?.let { return it }
        val r = e.texto.split('|').mapNotNull { s -> val c = s.startsWith("c")
            val P = s.removePrefix("c").split(';').mapNotNull { q -> val k = q.split(','); if (k.size != 2) null else {
                val x = k[0].toDoubleOrNull(); val y = k[1].toDoubleOrNull(); if (x == null || y == null) null else Pt(x, y) } }
            if (P.size >= 2) Simbolos.L(P, c) else null }
        if (cache.size > 600) cache.clear()
        cache[e.texto] = r; return r
    }

    /** Los volúmenes de un elemento de la planta (vacío si no es mueble, es vegetación o no se levanta del piso). */
    fun de(e: Elemento): List<Vol> {
        if (e.tipo != "mueble" || e.clave == VISTA) return emptyList()
        if (Escaleras.es(e.clave)) return Escaleras.peldanos(e).map { (P, z) -> Vol(P.map { Simbolos.mundo(it, e.p, e.rot) }, 0.0, z) }
        if (Muebles.esVegetacion(e.clave) || Muebles.esAlzado(e.clave)) return emptyList()
        val w = if (e.ancho > 0) e.ancho else Muebles.de(e.clave)?.ancho ?: return emptyList()
        val f = if (e.fondo > 0) e.fondo else Muebles.de(e.clave)?.fondo ?: return emptyList()
        return cajas(e.clave, w, f).map { b ->
            Vol(listOf(Pt(b.x0, b.y0), Pt(b.x1, b.y0), Pt(b.x1, b.y1), Pt(b.x0, b.y1)).map { Simbolos.mundo(it, e.p, e.rot) }, b.z0, b.z1) }
    }
}
