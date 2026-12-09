package trazario.core

/**
 * Plano impreso a escala (PDF): tamaño de hoja, orientación, dónde va el dibujo y el cuadro de datos, y la vista
 * del plano para que 1 m mida 1000/escala mm. Todo en puntos PDF (1/72 in) salvo donde dice mm.
 */
object Impresion {
    class Hoja(val nombre: String, val anchoMm: Double, val altoMm: Double)
    val HOJAS = listOf(Hoja("Carta", 215.9, 279.4), Hoja("Doble carta", 279.4, 431.8), Hoja("A3", 297.0, 420.0))
    val ESCALAS = listOf(50, 75, 100, 200)

    const val PT_MM = 72 / 25.4
    /** Los textos y trazos de la pantalla (en px) se imprimen a esta fracción: 13 px de cota → 7.8 pt. */
    const val K = .6
    /** Margen de la hoja y alto del cuadro de datos (mm). */
    const val MARGEN = 10.0
    const val CUADRO = 34.0
    /** Lugar para las cotas alrededor del dibujo (mm de papel, no dependen de la escala). */
    const val COTAS = 24.0

    /** Rectángulo en puntos. */
    class Caja(val x0: Double, val y0: Double, val x1: Double, val y1: Double) { val w get() = x1 - x0; val h get() = y1 - y0 }

    class Pagina(val ancho: Double, val alto: Double, val horizontal: Boolean, val dibujo: Caja, val cuadro: Caja,
                 val cabe: Boolean, val vista: Vista, val escala: Int)

    /** Límites del dibujo en metros: trazos y elementos (con el globo de los ejes). */
    fun limites(pl: Plano): DoubleArray? {
        var x0 = 1e18; var y0 = 1e18; var x1 = -1e18; var y1 = -1e18
        fun q(p: Pt) { x0 = Js.min(x0, p.x); y0 = Js.min(y0, p.y); x1 = Js.max(x1, p.x); y1 = Js.max(y1, p.y) }
        for (s in pl.shapes) dense(s, .1).forEach(::q)
        for (e in pl.elems) { q(e.p); if (e.tipo == "terreno" || e.tipo == "corte") { q(e.p2); q(Pt(e.x - .6, e.y - .6)); q(Pt(e.x2 + .6, e.y2 + .6)) }
            if (e.tipo == "nivelz") q(Pt(e.x + 1.2, e.y - .4))
            if (e.tipo == "mueble") { val r = Muebles.radio(e); q(Pt(e.x - r, e.y - r)); q(Pt(e.x + r, e.y + r)) }
             if (e.tipo == "eje") { q(e.p2); val L = D(e.p, e.p2).let { if (it < 1e-9) 1.0 else it }; q(Pt(e.x - (e.x2 - e.x) / L * .8, e.y - (e.y2 - e.y) / L * .8)) } }
        return if (x0 > x1) null else doubleArrayOf(x0, y0, x1, y1)
    }

    /** Puntos de papel por metro a esta escala. */
    fun ptPorMetro(escala: Int) = 1000.0 / escala * PT_MM

    /** Arma la página: la orientación en la que cabe mejor el dibujo, centrado arriba del cuadro de datos. */
    fun componer(pl: Plano, hoja: Hoja, escala: Int): Pagina {
        val l = limites(pl) ?: doubleArrayOf(0.0, 0.0, 1.0, 1.0)
        val k = ptPorMetro(escala); val w = (l[2] - l[0]) * k + 2 * COTAS * PT_MM; val h = (l[3] - l[1]) * k + 2 * COTAS * PT_MM
        fun pagina(horizontal: Boolean): Pagina {
            val W = (if (horizontal) hoja.altoMm else hoja.anchoMm) * PT_MM; val H = (if (horizontal) hoja.anchoMm else hoja.altoMm) * PT_MM
            val m = MARGEN * PT_MM
            val dib = Caja(m, m, W - m, H - m - CUADRO * PT_MM); val cua = Caja(m, H - m - CUADRO * PT_MM, W - m, H - m)
            val cabe = w <= dib.w + 1e-6 && h <= dib.h + 1e-6
            // centro del dibujo en el centro de su zona; la vista del plano va en unidades de pantalla (pt / K)
            val cx = (dib.x0 + dib.x1) / 2; val cy = (dib.y0 + dib.y1) / 2
            val z = k / K
            val vista = Vista(cx / K - (l[0] + l[2]) / 2 * z, cy / K - (l[1] + l[3]) / 2 * z, z)
            return Pagina(W, H, horizontal, dib, cua, cabe, vista, escala)
        }
        // acostada si el dibujo es más ancho que alto, salvo que así no quepa y parada sí
        val v = pagina(false); val hz = pagina(true)
        val pref = if (w >= h) hz else v; val otra = if (pref === hz) v else hz
        return if (pref.cabe || !otra.cabe) pref else otra
    }

    /** La escala más detallada (de [ESCALAS]) a la que el dibujo cabe en la hoja, o la más chica si no cabe en ninguna. */
    fun mejorEscala(pl: Plano, hoja: Hoja): Int = ESCALAS.firstOrNull { componer(pl, hoja, it).cabe } ?: ESCALAS.last()

    /** Prepara un plano para imprimir con la vista de la página (no toca el plano de la pantalla). */
    fun planoParaImprimir(pl: Plano, p: Pagina): Plano {
        val q = Plano(rnd = { .5 }, compat = false)
        q.clase = pl.clase; q.shapes = deepCopy(pl.shapes); q.nextId = pl.nextId; q.elems = pl.elems.toMutableList()
        q.prefs = pl.prefs.copy(cotas = true); q.computeAtt()
        q.impresion = true; q.W = p.ancho / K; q.H = p.alto / K; q.view = p.vista.copy()
        return q
    }

    /** Filas del cuadro de áreas: nombre y área de cada local cerrado. */
    fun areas(pl: Plano): List<Pair<String, Double>> {
        var k = 0
        return pl.locales().map { L -> L.nombre.ifEmpty { "Local ${++k}" } to L.area }
    }
}
