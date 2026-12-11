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
    /**
     * Grupo del catálogo. [categoria]: "muebles" (planta, se pegan al muro), "vegetacion" (planta, quedan donde se tocan)
     * o "alzado" (alzados y cortes: ancho × alto, el eje y local va hacia abajo y la base queda en y = +alto/2).
     */
    class Espacio(val nombre: String, val muebles: List<Mueble>, val categoria: String = "muebles")

    internal fun rect(x0: Double, y0: Double, x1: Double, y1: Double) = L(listOf(Pt(x0, y0), Pt(x1, y0), Pt(x1, y1), Pt(x0, y1)), true)
    internal fun ln(x0: Double, y0: Double, x1: Double, y1: Double) = L(listOf(Pt(x0, y0), Pt(x1, y1)))
    internal fun caja(w: Double, f: Double) = rect(-w / 2, -f / 2, w / 2, f / 2)
    internal fun elipse(cx: Double, cy: Double, rx: Double, ry: Double, n: Int = 24) =
        L((0 until n).map { val a = 2 * Math.PI * it / n; Pt(cx + rx * Js.cos(a), cy + ry * Js.sin(a)) }, true)

    internal fun cama(w: Double, f: Double): List<Trazo> {
        val t = arrayListOf<Trazo>(caja(w, f), ln(-w / 2, -f / 2 + .08, w / 2, -f / 2 + .08))
        // almohadas: una en camas angostas, dos en las demás; y la sábana doblada
        val n = if (w < 1.2) 1 else 2; val aw = (w - .2 - (n - 1) * .1) / n
        for (i in 0 until n) { val x = -w / 2 + .1 + i * (aw + .1); t.add(rect(x, -f / 2 + .14, x + aw, -f / 2 + .48)) }
        t.add(ln(-w / 2, -f / 2 + .62, w / 2, -f / 2 + .62)); t.add(ln(-w / 2, -f / 2 + .62, -w / 2 + .3, -f / 2 + .8))
        return t
    }
    internal fun sofa(w: Double, f: Double): List<Trazo> {
        val b = .18; val br = .16; val t = arrayListOf<Trazo>(caja(w, f), ln(-w / 2 + br, -f / 2 + b, w / 2 - br, -f / 2 + b),
            ln(-w / 2 + br, -f / 2 + b, -w / 2 + br, f / 2), ln(w / 2 - br, -f / 2 + b, w / 2 - br, f / 2))
        // cojines
        val n = Js.max(1.0, Js.round((w - 2 * br) / .65)).toInt(); val cw = (w - 2 * br) / n
        for (i in 1 until n) { val x = -w / 2 + br + i * cw; t.add(ln(x, -f / 2 + b, x, f / 2)) }
        return t
    }
    internal fun mesa(w: Double, f: Double, sillas: Int): List<Trazo> {
        val t = arrayListOf<Trazo>(caja(w, f)); val s = .42; val g = .06
        val porLado = Js.max(1.0, Js.floor(sillas / 2.0)).toInt()
        for (lado in listOf(-1, 1)) for (i in 0 until porLado) {
            val x = -w / 2 + w * (i + .5) / porLado
            val y0 = if (lado < 0) -f / 2 - g - s * .75 else f / 2 + g; t.add(rect(x - s / 2, y0, x + s / 2, y0 + s * .75))
        }
        if (sillas % 2 == 1 || sillas >= 6) for (lado in listOf(-1, 1)) { val x0 = if (lado < 0) -w / 2 - g - s * .75 else w / 2 + g; t.add(rect(x0, -s / 2, x0 + s * .75, s / 2)) }
        return t
    }
    internal fun mesaRedonda(w: Double, sillas: Int): List<Trazo> {
        val r = w / 2; val t = arrayListOf<Trazo>(C(Pt(0.0, 0.0), r))
        for (i in 0 until sillas) { val a = 2 * Math.PI * i / sillas; val c = Pt(Js.cos(a) * (r + .25), Js.sin(a) * (r + .25)); t.add(C(c, .2)) }
        return t
    }
    internal fun closet(w: Double, f: Double): List<Trazo> {
        // módulo de closet: puertas al frente, tubo al centro y ganchos
        val t = arrayListOf<Trazo>(caja(w, f), ln(-w / 2, f / 2 - .04, w / 2, f / 2 - .04), ln(-w / 2 + .05, 0.0, w / 2 - .05, 0.0))
        var x = -w / 2 + .12; while (x < w / 2 - .08) { t.add(ln(x - .04, -.12, x + .04, .12)); x += .12 }
        return t
    }
    internal fun cajonera(w: Double, f: Double): List<Trazo> = listOf(caja(w, f), ln(-w / 2, -f / 2, w / 2, f / 2), ln(-w / 2, f / 2, w / 2, -f / 2))
    internal fun entrepanos(w: Double, f: Double): List<Trazo> = listOf(caja(w, f), ln(-w / 2, -f / 6, w / 2, -f / 6), ln(-w / 2, f / 6, w / 2, f / 6))
    internal fun auto(w: Double, f: Double): List<Trazo> {
        val t = arrayListOf<Trazo>(L(listOf(Pt(-w / 2 + .15, -f / 2), Pt(w / 2 - .15, -f / 2), Pt(w / 2, -f / 2 + .3), Pt(w / 2, f / 2 - .25),
            Pt(w / 2 - .2, f / 2), Pt(-w / 2 + .2, f / 2), Pt(-w / 2, f / 2 - .25), Pt(-w / 2, -f / 2 + .3)), true))
        t.add(rect(-w / 2 + .15, -f / 2 + 1.1, w / 2 - .15, -f / 2 + 1.6)); t.add(rect(-w / 2 + .15, f / 2 - 1.3, w / 2 - .15, f / 2 - .95))
        return t
    }
    internal fun conTexto(t: List<Trazo>, s: String, w: Double, f: Double) = t + T(Pt(0.0, 0.0), s, Js.min(.25, Js.min(w, f) * .3))


    // ---------- vegetación en planta ----------
    /**
     * Copa de árbol vista desde arriba: contorno de nube con [lobulos] gajos de profundidad [prof] (0–1 del radio),
     * en una elipse de [rx] × [ry] centrada en (cx, cy).
     */
    internal fun copa(rx: Double, ry: Double, lobulos: Int, prof: Double, cx: Double = 0.0, cy: Double = 0.0, n: Int = 96,
                     desde: Double = 0.0, hasta: Double = 2 * Math.PI, cerrada: Boolean = true): L =
        L((0..(if (cerrada) n - 1 else n)).map { i ->
            val u = i.toDouble() / n; val a = desde + (hasta - desde) * u
            val r = 1 - prof + prof * Math.sqrt(Js.abs(Js.sin(Math.PI * lobulos * u)))
            Pt(cx + rx * r * Js.cos(a), cy + ry * r * Js.sin(a))
        }, cerrada)
    internal fun ramas(rx: Double, ry: Double, n: Int, r0: Double, r1: Double, giro: Double = .35): List<Trazo> =
        (0 until n).map { i -> val a = 2 * Math.PI * i / n + giro; ln(rx * r0 * Js.cos(a), ry * r0 * Js.sin(a), rx * r1 * Js.cos(a), ry * r1 * Js.sin(a)) }
    internal fun arbol(w: Double, f: Double): List<Trazo> =
        listOf(copa(w / 2, f / 2, 11, .09), C(Pt(0.0, 0.0), Js.min(w, f) * .03 + .04)) + ramas(w / 2, f / 2, 5, .12, .55)
    internal fun arbolFrondoso(w: Double, f: Double): List<Trazo> =
        listOf(copa(w / 2, f / 2, 15, .07), copa(w * .3, f * .3, 8, .12), C(Pt(0.0, 0.0), Js.min(w, f) * .025 + .04))
    internal fun conifera(w: Double, f: Double): List<Trazo> =
        listOf<Trazo>(elipse(0.0, 0.0, w / 2, f / 2, 48), C(Pt(0.0, 0.0), Js.min(w, f) * .05)) + ramas(w / 2, f / 2, 16, .12, .98, 0.0) +
            (0 until 16).map { i -> val a = 2 * Math.PI * (i + .5) / 16; ln(w / 2 * .45 * Js.cos(a), f / 2 * .45 * Js.sin(a), w / 2 * .8 * Js.cos(a), f / 2 * .8 * Js.sin(a)) }
    internal fun palmera(w: Double, f: Double): List<Trazo> {
        val t = arrayListOf<Trazo>(C(Pt(0.0, 0.0), Js.min(w, f) * .05 + .03))
        val n = 8
        for (i in 0 until n) {
            val a = 2 * Math.PI * i / n + .2; val ux = Js.cos(a); val uy = Js.sin(a); val nx = -uy; val ny = ux
            // hoja: lente que se curva un poco hacia un lado, con la nervadura al centro
            val lado = (0..10).map { k -> val q = k / 10.0; val r = .08 + .92 * q; val o = Js.sin(Math.PI * q) * .14 + q * q * .08
                Pt(w / 2 * (ux * r + nx * o), f / 2 * (uy * r + ny * o)) }
            val otro = (10 downTo 0).map { k -> val q = k / 10.0; val r = .08 + .92 * q; val o = -Js.sin(Math.PI * q) * .1 + q * q * .08
                Pt(w / 2 * (ux * r + nx * o), f / 2 * (uy * r + ny * o)) }
            t.add(L(lado + otro.drop(1), true))
            t.add(L((0..10).map { k -> val q = k / 10.0; val r = .08 + .92 * q; val o = q * q * .08 + Js.sin(Math.PI * q) * .02; Pt(w / 2 * (ux * r + nx * o), f / 2 * (uy * r + ny * o)) }))
        }
        return t
    }
    internal fun arbusto(w: Double, f: Double): List<Trazo> = listOf(copa(w / 2, f / 2, 7, .16), copa(w / 5, f / 5, 5, .2))
    /** Contorno de nube a lo largo de un rectángulo (seto): gajos de ~[paso] m hacia afuera. */
    internal fun nubeRect(w: Double, f: Double, paso: Double): L {
        val P = ArrayList<Pt>()
        val esquinas = listOf(Pt(-w / 2, -f / 2), Pt(w / 2, -f / 2), Pt(w / 2, f / 2), Pt(-w / 2, f / 2))
        for (k in 0 until 4) {
            val a = esquinas[k]; val b = esquinas[(k + 1) % 4]; val L = D(a, b); val n = Js.max(1.0, Js.round(L / paso)).toInt()
            val ux = (b.x - a.x) / L; val uy = (b.y - a.y) / L; val nx = uy; val ny = -ux
            val amp = Js.min(paso, Js.min(w, f)) * .22
            for (g in 0 until n) for (q in 0 until 8) { val t = (g + q / 8.0) / n; val o = amp * Js.sin(Math.PI * q / 8.0)
                P.add(Pt(a.x + ux * L * t + nx * o, a.y + uy * L * t + ny * o)) }
        }
        return L(P, true)
    }
    internal fun seto(w: Double, f: Double): List<Trazo> = listOf(nubeRect(w, f, Js.max(.3, Js.min(w, f) * .7)), ln(-w / 2 + f * .4, 0.0, w / 2 - f * .4, 0.0))
    internal fun jardinera(w: Double, f: Double): List<Trazo> {
        val t = arrayListOf<Trazo>(caja(w, f), caja(w - .1, f - .1))
        val n = Js.max(1.0, Js.round((w - .1) / Js.max(.35, f))).toInt(); val cw = (w - .1) / n; val r = Js.min(cw, f - .1) / 2 * .8
        for (i in 0 until n) t.add(copa(r, r, 6, .2, -w / 2 + .05 + cw * (i + .5), 0.0, 48))
        return t
    }
    internal fun cesped(w: Double, f: Double): List<Trazo> {
        val t = arrayListOf<Trazo>(caja(w, f)); val paso = Js.max(.35, Js.min(w, f) / 6)
        var fila = 0; var y = -f / 2 + paso * .6
        while (y < f / 2 - paso * .2) { var x = -w / 2 + paso * (if (fila % 2 == 0) .5 else 1.0)
            while (x < w / 2 - paso * .3) { val h = paso * .28
                t.add(L(listOf(Pt(x - h * .5, y - h), Pt(x, y), Pt(x + h * .5, y - h)))); t.add(ln(x, y, x, y - h * 1.1)); x += paso }
            y += paso * .8; fila++ }
        return t
    }
    internal fun maceta(w: Double, f: Double): List<Trazo> = listOf(elipse(0.0, 0.0, w / 2, f / 2, 32), copa(w * .36, f * .36, 6, .22, n = 48))

    // ---------- alzados y cortes (x a lo ancho, y hacia abajo; la base en y = +alto/2) ----------
    internal fun puertaZ(w: Double, h: Double): List<Trazo> {
        val m = Js.min(.06, w * .07); val b = h / 2; val arriba = -h / 2 + m
        return listOf(rect(-w / 2, -h / 2, w / 2, b), L(listOf(Pt(-w / 2 + m, b), Pt(-w / 2 + m, arriba), Pt(w / 2 - m, arriba), Pt(w / 2 - m, b))),
            L(listOf(Pt(w / 2 - m, arriba), Pt(-w / 2 + m, (arriba + b) / 2), Pt(w / 2 - m, b))),
            C(Pt(w / 2 - m - .08, b - Js.min(1.0, h * .48)), .03))
    }
    internal fun puertaDobleZ(w: Double, h: Double): List<Trazo> {
        val m = Js.min(.06, w * .05); val b = h / 2; val arriba = -h / 2 + m
        return listOf(rect(-w / 2, -h / 2, w / 2, b), L(listOf(Pt(-w / 2 + m, b), Pt(-w / 2 + m, arriba), Pt(w / 2 - m, arriba), Pt(w / 2 - m, b))), ln(0.0, arriba, 0.0, b),
            L(listOf(Pt(-.02, arriba), Pt(-w / 2 + m, (arriba + b) / 2), Pt(-.02, b))), L(listOf(Pt(.02, arriba), Pt(w / 2 - m, (arriba + b) / 2), Pt(.02, b))),
            C(Pt(-.07, b - Js.min(1.0, h * .48)), .03), C(Pt(.07, b - Js.min(1.0, h * .48)), .03))
    }
    internal fun ventanaZ(w: Double, h: Double): List<Trazo> {
        val m = Js.min(.06, Js.min(w, h) * .07)
        return listOf(rect(-w / 2, -h / 2, w / 2, h / 2), rect(-w / 2 + m, -h / 2 + m, w / 2 - m, h / 2 - m), ln(0.0, -h / 2 + m, 0.0, h / 2 - m),
            rect(-w / 2 - .05, h / 2, w / 2 + .05, h / 2 + .04))
    }
    internal fun ventanaCorrZ(w: Double, h: Double): List<Trazo> {
        val m = Js.min(.06, Js.min(w, h) * .07); val c = w * .04
        return listOf(rect(-w / 2, -h / 2, w / 2, h / 2), rect(-w / 2 + m, -h / 2 + m, c, h / 2 - m), rect(-c, -h / 2 + m * 1.6, w / 2 - m, h / 2 - m * 1.6),
            L(listOf(Pt(w * .12, 0.0), Pt(w * .3, 0.0))), L(listOf(Pt(w * .26, -.04), Pt(w * .3, 0.0), Pt(w * .26, .04))),
            rect(-w / 2 - .05, h / 2, w / 2 + .05, h / 2 + .04))
    }
    internal fun barandalZ(w: Double, h: Double): List<Trazo> {
        val t = arrayListOf<Trazo>(rect(-w / 2, -h / 2, w / 2, -h / 2 + .05), ln(-w / 2, h / 2 - .08, w / 2, h / 2 - .08), ln(-w / 2, -h / 2 + .05, -w / 2, h / 2), ln(w / 2, -h / 2 + .05, w / 2, h / 2))
        val n = Js.max(1.0, Js.round(w / .12)).toInt()
        for (i in 1 until n) { val x = -w / 2 + w * i / n; t.add(ln(x, -h / 2 + .05, x, h / 2 - .08)) }
        return t
    }
    /** Figura humana de escala: silueta de 0.50 × 1.70 m estirada a [w] × [h]. */
    internal fun personaZ(w: Double, h: Double): List<Trazo> {
        val sx = w / .5; val sy = h / 1.7
        val cuerpo = listOf(-.05 to -.6, -.2 to -.55, -.25 to -.08, -.19 to -.08, -.155 to -.42, -.15 to -.02, -.13 to .85, -.03 to .85, 0.0 to .02,
            .03 to .85, .13 to .85, .15 to -.02, .155 to -.42, .19 to -.08, .25 to -.08, .2 to -.55, .05 to -.6).map { (x, y) -> Pt(x * sx, y * sy) }
        return listOf(L(cuerpo, true), elipse(0.0, -.73 * sy, .105 * sx, .11 * sy, 24))
    }
    internal fun arbolZ(w: Double, h: Double): List<Trazo> {
        val b = h / 2; val tronco = h * .32; val tw = Js.max(.08, w * .045)
        val cy = -h / 2 + h * .36; val ry = h * .36
        return listOf(L(listOf(Pt(-tw, b), Pt(-tw * .8, b - tronco), Pt(-w * .14, cy + ry * .35))), L(listOf(Pt(tw, b), Pt(tw * .8, b - tronco), Pt(w * .12, cy + ry * .4))),
            ln(-tw * .8, b - tronco, w * .1, cy), copa(w / 2, ry, 13, .08, 0.0, cy), ln(-w * .4, b, w * .4, b))
    }
    internal fun arbustoZ(w: Double, h: Double): List<Trazo> =
        listOf(copa(w / 2, h, 9, .12, 0.0, h / 2, 72, Math.PI, 2 * Math.PI, cerrada = false), ln(-w / 2, h / 2, w / 2, h / 2))
    internal fun palmeraZ(w: Double, h: Double): List<Trazo> {
        val b = h / 2; val top = Pt(w * .06, -h / 2 + h * .18); val t = ArrayList<Trazo>()
        // tronco un poco curvo, con anillos
        val tr = (0..12).map { k -> val q = k / 12.0; Pt(top.x * q * q, b + (top.y - b) * q) }
        val tw = Js.max(.07, w * .03)
        t.add(L(tr.map { Pt(it.x - tw, it.y) })); t.add(L(tr.map { Pt(it.x + tw, it.y) }))
        for (k in 1 until 12 step 2) t.add(ln(tr[k].x - tw, tr[k].y, tr[k].x + tw, tr[k].y - .03))
        // hojas: arcos que caen desde la copa
        for (s in listOf(-1.0, 1.0)) for ((alc, caida) in listOf(.95 to .55, .75 to .75, .5 to .9, .25 to .45)) {
            t.add(L((0..10).map { k -> val q = k / 10.0; Pt(top.x + s * w / 2 * alc * q, top.y - h * .1 * Js.sin(Math.PI * q * .7) + h * .18 * caida * q * q) }))
        }
        return t
    }

    val ESPACIOS: List<Espacio> = listOf(
        Espacio("Recámara", listOf(
            Mueble("cama_ind", "Cama individual", 1.00, 1.90, ::cama), Mueble("cama_mat", "Cama matrimonial", 1.35, 1.90, ::cama),
            Mueble("cama_queen", "Cama queen", 1.55, 2.00, ::cama), Mueble("cama_king", "Cama king", 1.95, 2.00, ::cama),
            Mueble("buro", "Buró", .50, .40, { w, f -> listOf(caja(w, f), C(Pt(0.0, 0.0), Js.min(w, f) * .25)) }),
            Mueble("comoda", "Cómoda", 1.20, .50, ::cajonera), Mueble("escritorio", "Escritorio", 1.20, .60, { w, f -> listOf(caja(w, f), rect(-.22, f / 2 + .04, .22, f / 2 + .42)) }),
        ) + CatalogoMas.RECAMARA),
        Espacio("Sala", listOf(
            Mueble("sofa3", "Sofá 3 plazas", 2.10, .90, ::sofa), Mueble("sofa2", "Sofá 2 plazas", 1.60, .90, ::sofa), Mueble("sillon", "Sillón", .90, .90, ::sofa),
            Mueble("mesa_centro", "Mesa de centro", 1.10, .60, { w, f -> listOf(caja(w, f), caja(w - .1, f - .1)) }),
            Mueble("tv", "Mueble de TV", 1.80, .45, { w, f -> listOf(caja(w, f), rect(-w * .35, -f / 2, w * .35, -f / 2 + .06)) }),
        ) + CatalogoMas.SALA),
        Espacio("Comedor", listOf(
            Mueble("mesa4", "Mesa para 4", 1.20, .80, { w, f -> mesa(w, f, 4) }), Mueble("mesa6", "Mesa para 6", 1.80, .90, { w, f -> mesa(w, f, 6) }),
            Mueble("mesa_red", "Mesa redonda", 1.10, 1.10, { w, _ -> mesaRedonda(w, 4) }), Mueble("trinchador", "Trinchador", 1.60, .45, ::cajonera),
        ) + CatalogoMas.COMEDOR),
        Espacio("Cocina", listOf(
            Mueble("gabinete", "Gabinete 60", .60, .60, { w, f -> listOf(caja(w, f), ln(-w / 2, f / 2 - .05, w / 2, f / 2 - .05)) }),
            Mueble("tarja_m", "Tarja", .80, .60, { w, f -> listOf(caja(w, f), rect(-w / 2 + .06, -f / 2 + .08, w / 2 - .06, f / 2 - .08), C(Pt(0.0, -f / 2 + .05), .025)) }),
            Mueble("estufa_m", "Estufa", .76, .60, { w, f -> listOf(caja(w, f), C(Pt(-w / 4, -f / 4), .09), C(Pt(w / 4, -f / 4), .09), C(Pt(-w / 4, f / 4), .09), C(Pt(w / 4, f / 4), .09)) }),
            Mueble("refri_m", "Refrigerador", .80, .75, { w, f -> conTexto(listOf(caja(w, f)), "R", w, f) }),
            Mueble("alacena", "Alacena", .60, .35, ::entrepanos), Mueble("isla", "Isla", 1.50, .90, { w, f -> listOf(caja(w, f), caja(w - .1, f - .1)) }),
        ) + CatalogoMas.COCINA),
        Espacio("Baño", listOf(
            Mueble("wc_m", "Excusado", .40, .70, { w, f -> listOf(rect(-w / 2, -f / 2, w / 2, -f / 2 + .2), elipse(0.0, -f / 2 + .2 + (f - .2) / 2, w * .48, (f - .2) / 2)) }),
            Mueble("lavabo_m", "Lavabo", .55, .45, { w, f -> listOf(caja(w, f), elipse(0.0, .02, w * .36, f * .32)) }),
            Mueble("regadera_m", "Regadera", .90, .90, { w, f -> listOf(caja(w, f), ln(-w / 2, -f / 2, w / 2, f / 2), ln(-w / 2, f / 2, w / 2, -f / 2), C(Pt(0.0, 0.0), .05)) }),
            Mueble("tina", "Tina", 1.70, .75, { w, f -> listOf(caja(w, f), elipse(0.0, 0.0, w / 2 - .08, f / 2 - .08), C(Pt(-w / 2 + .2, 0.0), .03)) }),
        ) + CatalogoMas.BANO),
        Espacio("Closet", listOf(
            Mueble("closet", "Closet con tubo", 1.20, .60, ::closet), Mueble("closet_cajones", "Cajonera", .60, .60, ::cajonera),
            Mueble("closet_entrepanos", "Entrepaños", .60, .60, ::entrepanos), Mueble("zapatera", "Zapatera", .60, .35, ::entrepanos),
        ) + CatalogoMas.CLOSET),
        Espacio("Vestíbulo", listOf(
            Mueble("consola", "Consola", 1.00, .35, { w, f -> listOf(caja(w, f)) }), Mueble("banca", "Banca", 1.20, .40, { w, f -> listOf(caja(w, f), ln(-w / 2, 0.0, w / 2, 0.0)) }),
            Mueble("perchero", "Perchero", .40, .40, { w, _ -> listOf(C(Pt(0.0, 0.0), w / 2), C(Pt(0.0, 0.0), .04)) }),
        ) + CatalogoMas.VESTIBULO),
        Espacio("Terraza", listOf(
            Mueble("mesa_ext", "Mesa redonda", .90, .90, { w, _ -> mesaRedonda(w, 4) }), Mueble("camastro", "Camastro", .70, 1.90, { w, f -> listOf(caja(w, f), ln(-w / 2, -f / 2 + .6, w / 2, -f / 2 + .6)) }),
            Mueble("asador", "Asador", .80, .60, { w, f -> listOf(caja(w, f), C(Pt(0.0, 0.0), Js.min(w, f) * .35)) }), Mueble("maceta", "Maceta", .50, .50, { w, _ -> listOf(C(Pt(0.0, 0.0), w / 2), C(Pt(0.0, 0.0), w / 4)) }),
        ) + CatalogoMas.TERRAZA),
        Espacio("Cochera", listOf(
            Mueble("auto", "Automóvil", 1.80, 4.50, ::auto), Mueble("camioneta", "Camioneta", 2.00, 5.20, ::auto),
            Mueble("moto", "Motocicleta", .80, 2.10, { w, f -> listOf(elipse(0.0, 0.0, w / 2, f / 2), C(Pt(0.0, -f / 2 + .3), .25), C(Pt(0.0, f / 2 - .3), .25)) }),
        ) + CatalogoMas.COCHERA),
        Espacio("Oficina", CatalogoMas.OFICINA),
        Espacio("Lavado", CatalogoMas.LAVADO),
        Espacio("Gimnasio", CatalogoMas.GIMNASIO),
    )

    /** Vegetación en planta: se pone donde se toca (no se pega al muro). */
    val VEGETACION: List<Espacio> = listOf(
        Espacio("Árboles", listOf(
            Mueble("arbol", "Árbol", 4.0, 4.0, ::arbol), Mueble("arbol_frondoso", "Árbol frondoso", 6.0, 6.0, ::arbolFrondoso),
            Mueble("conifera", "Pino", 3.0, 3.0, ::conifera), Mueble("palmera", "Palmera", 3.5, 3.5, ::palmera),
        ) + CatalogoMas.VEGETACION_MAS.take(3), "vegetacion"),
        Espacio("Jardín", listOf(
            Mueble("arbusto", "Arbusto", 1.2, 1.2, ::arbusto), Mueble("seto", "Seto", 3.0, .6, ::seto),
            Mueble("jardinera", "Jardinera", 2.0, .6, ::jardinera), Mueble("cesped", "Pasto", 3.0, 2.0, ::cesped),
            Mueble("maceta_planta", "Maceta", .6, .6, ::maceta),
        ) + CatalogoMas.VEGETACION_MAS.drop(3), "vegetacion"),
        Espacio("Exterior", CatalogoMas.EXTERIOR, "vegetacion"),
    )

    /** Alzados y cortes: ancho × alto; lo que se apoya queda con la base sobre el piso más cercano. */
    val ALZADO: List<Espacio> = listOf(
        Espacio("Puertas", listOf(
            Mueble("puerta_z", "Puerta", .90, 2.10, ::puertaZ), Mueble("puerta_doble_z", "Puerta doble", 1.60, 2.10, ::puertaDobleZ),
        ) + CatalogoMas.ALZADO_PUERTAS, "alzado"),
        Espacio("Ventanas", listOf(
            Mueble("ventana_z", "Ventana", 1.20, 1.20, ::ventanaZ), Mueble("ventana_corr_z", "Ventana corrediza", 1.80, 1.20, ::ventanaCorrZ),
        ) + CatalogoMas.ALZADO_VENTANAS, "alzado"),
        Espacio("Fachada", listOf(
            Mueble("barandal_z", "Barandal", 1.50, .90, ::barandalZ),
        ) + CatalogoMas.ALZADO_FACHADA, "alzado"),
        Espacio("Personas y autos", listOf(Mueble("persona_z", "Persona", .50, 1.70, ::personaZ)) + CatalogoMas.ALZADO_ENTORNO.take(4), "alzado"),
        Espacio("Vegetación", listOf(
            Mueble("arbol_z", "Árbol", 4.0, 5.0, ::arbolZ), Mueble("arbusto_z", "Arbusto", 1.4, .9, ::arbustoZ), Mueble("palmera_z", "Palmera", 3.0, 6.0, ::palmeraZ),
        ) + CatalogoMas.ALZADO_ENTORNO.drop(4), "alzado"),
    )
    /** Cuántos espacios de [ALZADO] van en la pestaña «Fachada» (el resto va en «Entorno»). */
    const val ALZADO_FACHADA = 3

    /** 2.19: escaleras (ver [Escaleras]); las «_izq» son las mismas en espejo (no salen en la biblioteca). */
    val ESCALERAS: Espacio = Espacio("Escaleras", Escaleras.TIPOS.flatMap { (k, n) -> val (w, f) = Escaleras.medidas(k)
        listOf(k, "${k}_izq").map { c -> Mueble(c, "Escalera $n", w, f, { a, b -> Escaleras.trazos(Elemento(0, "mueble", 0.0, 0.0, clave = c, ancho = a, fondo = b)) }) } }, "escalera")

    private val categorias: Map<String, String> = (ESPACIOS + VEGETACION + ALZADO + ESCALERAS).flatMap { e -> e.muebles.map { it.clave to e.categoria } }.toMap()
    val TODOS: List<Mueble> = (ESPACIOS + VEGETACION + ALZADO + ESCALERAS).flatMap { it.muebles }
    fun de(clave: String): Mueble? = TODOS.firstOrNull { it.clave == clave }
    fun esCloset(clave: String) = clave.startsWith("closet") || clave == "zapatera"
    fun categoria(clave: String): String = categorias[clave] ?: "muebles"
    fun esVegetacion(clave: String) = categoria(clave) == "vegetacion"
    fun esAlzado(clave: String) = categoria(clave) == "alzado"
    /** Los muebles se pegan al muro cercano; la vegetación y lo de alzado quedan donde se tocan. */
    fun pegaAMuro(clave: String) = categoria(clave) == "muebles"
    /** En alzado, lo que se apoya en el piso (puertas, barandales, personas, árboles); las ventanas, toldos y lámparas no. */
    fun seApoya(clave: String) = esAlzado(clave) && !CatalogoMas.alzadoSinApoyo(clave)
    /** Se gira 90° (en alzado no tiene sentido). */
    fun gira(clave: String) = !esAlzado(clave)
    /** Se dibuja con tinta fuerte (closets, puertas, ventanas y barandales de alzado); lo demás en gris, como en un plano. */
    fun tintaFuerte(clave: String) = esCloset(clave) || (esAlzado(clave) && (clave.startsWith("puerta") || clave.startsWith("ventana") || clave.startsWith("barandal")))
    /** Capa del DXF. */
    fun capa(clave: String) = when { Escaleras.es(clave) -> "ESCALERAS"; esCloset(clave) -> "CLOSET"; esVegetacion(clave) -> "VEGETACION"; esAlzado(clave) -> "ALZADO"; else -> "MOBILIARIO" }
    /** Nombres de las medidas en el teclado: en alzado es ancho × alto. */
    fun campos(clave: String): List<Pair<String, String>> = if (Escaleras.es(clave)) listOf("anc" to "Ancho", "fon" to "Largo", "esc" to "Peraltes", "alt" to "Altura") +
        (if (Escaleras.tipo(clave) == "esc_l" || Escaleras.tipo(clave) == "esc_u") listOf("tra" to "Tramo") else emptyList())
        else if (esAlzado(clave)) listOf("anc" to "Ancho", "fon" to "Alto") else listOf("anc" to "Ancho", "fon" to "Fondo")

    /** El espacio que corresponde al nombre de un local ("Recámara 2" → Recámara); null si no se reconoce. */
    fun espacioDe(nombre: String): Espacio? {
        val n = nombre.lowercase()
        val alias = mapOf("estudio" to "Recámara", "cuarto" to "Recámara", "baño" to "Baño", "medio baño" to "Baño", "patio" to "Terraza",
            "jardín" to "Terraza", "garage" to "Cochera", "pasillo" to "Vestíbulo", "vestidor" to "Closet", "lavandería" to "Lavado", "cuarto de lavado" to "Lavado", "lavado" to "Lavado", "servicio" to "Lavado",
            "despacho" to "Oficina", "oficina" to "Oficina", "gym" to "Gimnasio", "gimnasio" to "Gimnasio", "estancia" to "Sala", "cuarto de tv" to "Sala")
        return ESPACIOS.firstOrNull { n.startsWith(it.nombre.lowercase()) } ?: alias.entries.firstOrNull { n.startsWith(it.key) }?.let { a -> ESPACIOS.first { it.nombre == a.value } }
    }

    /** Trazos de un mueble con sus medidas actuales. */
    fun trazos(e: Elemento): List<Trazo> = if (e.clave == Volumenes.VISTA) Volumenes.trazosVisto(e) else if (Escaleras.es(e.clave)) Escaleras.trazos(e) else de(e.clave)?.dibujo?.invoke(e.ancho, e.fondo) ?: emptyList()
    fun radio(e: Elemento) = Js.hypot(e.ancho, e.fondo) / 2
}
