package trazario.core

import trazario.core.Muebles.Mueble
import trazario.core.Muebles.caja
import trazario.core.Muebles.cajonera
import trazario.core.Muebles.cama
import trazario.core.Muebles.closet
import trazario.core.Muebles.conTexto
import trazario.core.Muebles.copa
import trazario.core.Muebles.elipse
import trazario.core.Muebles.entrepanos
import trazario.core.Muebles.ln
import trazario.core.Muebles.mesa
import trazario.core.Muebles.mesaRedonda
import trazario.core.Muebles.rect
import trazario.core.Muebles.sofa
import trazario.core.Simbolos.C
import trazario.core.Simbolos.L
import trazario.core.Simbolos.T
import trazario.core.Simbolos.Trazo

/**
 * 2.10: la biblioteca grande. Piezas que se suman a las de [Muebles] (las claves viejas no cambian, así que los
 * archivos de antes siguen abriendo igual). Misma convención: ancho en x, fondo en y, el respaldo en y = −fondo/2
 * (contra el muro); en alzado, ancho × alto con la base en y = +alto/2.
 */
object CatalogoMas {
    // ---------- ayudas de dibujo ----------
    private fun arco(cx: Double, cy: Double, r: Double, a0: Double, a1: Double, n: Int = 16) =
        L((0..n).map { val a = a0 + (a1 - a0) * it / n; Pt(cx + r * Js.cos(a), cy + r * Js.sin(a)) })
    private fun circ(cx: Double, cy: Double, r: Double) = C(Pt(cx, cy), r)
    private fun silla(cx: Double, cy: Double, s: Double = .44, haciaArriba: Boolean = false): List<Trazo> {
        val y0 = cy - s / 2; val y1 = cy + s / 2; val r = if (haciaArriba) y1 - .07 else y0 + .07
        return listOf(rect(cx - s / 2, y0, cx + s / 2, y1), ln(cx - s / 2, r, cx + s / 2, r))
    }
    private fun texto(t: List<Trazo>, s: String, w: Double, f: Double) = conTexto(t, s, w, f)
    private fun aparato(w: Double, f: Double, s: String) = texto(listOf(caja(w, f), ln(-w / 2, f / 2 - .05, w / 2, f / 2 - .05)), s, w, f)
    /** Rayado diagonal dentro de un rectángulo (líneas a 45° cada [paso]). */
    private fun rayado(x0: Double, y0: Double, x1: Double, y1: Double, paso: Double): List<Trazo> {
        val t = ArrayList<Trazo>(); val w = x1 - x0; val h = y1 - y0
        var d = paso
        while (d < w + h) {
            val a = Pt(x0 + Js.min(d, w), y0 + Js.max(0.0, d - w)); val b = Pt(x0 + Js.max(0.0, d - h), y0 + Js.min(d, h))
            t.add(L(listOf(a, b))); d += paso
        }
        return t
    }
    private fun lineasX(x0: Double, x1: Double, y0: Double, y1: Double, n: Int) = (1 until n).map { val x = x0 + (x1 - x0) * it / n; ln(x, y0, x, y1) }
    private fun lineasY(x0: Double, x1: Double, y0: Double, y1: Double, n: Int) = (1 until n).map { val y = y0 + (y1 - y0) * it / n; ln(x0, y, x1, y) }

    // ---------- planta: dibujos ----------
    private fun litera(w: Double, f: Double) = cama(w, f) + listOf(ln(-w / 2, -f / 2, w / 2, f / 2), ln(-w / 2 + .05, f / 2 - .05, -w / 2 + .35, f / 2 - .05))
    private fun cuna(w: Double, f: Double): List<Trazo> = listOf(caja(w, f), caja(w - .08, f - .08)) + lineasX(-w / 2 + .04, w / 2 - .04, -f / 2, -f / 2 + .04, 6) + lineasX(-w / 2 + .04, w / 2 - .04, f / 2 - .04, f / 2, 6)
    private fun tocador(w: Double, f: Double): List<Trazo> = listOf(caja(w, f), rect(-w * .3, -f / 2, w * .3, -f / 2 + .04)) + silla(0.0, f / 2 + .28, .4, haciaArriba = true)
    private fun lEscritorio(w: Double, f: Double): List<Trazo> {
        val a = .6
        return listOf(L(listOf(Pt(-w / 2, -f / 2), Pt(w / 2, -f / 2), Pt(w / 2, -f / 2 + a), Pt(-w / 2 + a, -f / 2 + a), Pt(-w / 2 + a, f / 2), Pt(-w / 2, f / 2)), true),
            circ(-w / 2 + a + .32, -f / 2 + a + .32, .25))
    }
    private fun sofaL(w: Double, f: Double): List<Trazo> {
        val d = .9
        return sofa(w, d).map { mover(it, 0.0, -f / 2 + d / 2) } + listOf(rect(w / 2 - d, -f / 2 + d, w / 2, f / 2), ln(w / 2 - .18, -f / 2 + d, w / 2 - .18, f / 2))
    }
    private fun mover(t: Trazo, dx: Double, dy: Double): Trazo = when (t) {
        is L -> L(t.p.map { Pt(it.x + dx, it.y + dy) }, t.cerrada); is C -> C(Pt(t.c.x + dx, t.c.y + dy), t.r); is T -> T(Pt(t.p.x + dx, t.p.y + dy), t.t, t.h)
    }
    private fun reclinable(w: Double, f: Double) = sofa(w, f * .75).map { mover(it, 0.0, -f * .125) } + listOf(rect(-w / 2 + .16, f / 2 - f * .25, w / 2 - .16, f / 2))
    private fun puf(w: Double, f: Double): List<Trazo> = listOf(elipse(0.0, 0.0, w / 2, f / 2), elipse(0.0, 0.0, w / 2 - .05, f / 2 - .05))
    private fun chimenea(w: Double, f: Double): List<Trazo> = listOf(caja(w, f), L(listOf(Pt(-w * .3, f / 2), Pt(-w * .22, -f / 2 + .1), Pt(w * .22, -f / 2 + .1), Pt(w * .3, f / 2)))) + rayado(-w * .2, -f / 2 + .12, w * .2, f / 2 - .02, .08)
    private fun pianoVertical(w: Double, f: Double): List<Trazo> = listOf(caja(w, f), rect(-w / 2 + .05, f / 2 - .18, w / 2 - .05, f / 2)) + lineasX(-w / 2 + .05, w / 2 - .05, f / 2 - .18, f / 2, 14) + listOf(rect(-.3, f / 2 + .08, .3, f / 2 + .42))
    private fun pianoCola(w: Double, f: Double): List<Trazo> {
        // teclado arriba (contra el músico), lado izquierdo recto, lado derecho que se cierra en curva hacia la cola
        val P = arrayListOf(Pt(-w / 2, -f / 2), Pt(w / 2, -f / 2), Pt(w / 2, -f / 2 + f * .3))
        for (i in 1..16) { val q = i / 16.0; P.add(Pt(w / 2 - w * .6 * q * q, -f / 2 + f * .3 + f * .7 * Js.sin(Math.PI / 2 * q))) }
        for (i in 1..8) { val a = Math.PI / 2 * i / 8; P.add(Pt(-w / 2 + w * .1 + w * .3 * (Js.cos(a) - 1) / 3, f / 2 - f * .12 * Js.sin(a))) }
        P.add(Pt(-w / 2, f / 2 - f * .12))
        return listOf(L(P, true), rect(-w / 2, -f / 2, w / 2, -f / 2 + .15), rect(-.3, -f / 2 - .45, .3, -f / 2 - .1)) + lineasX(-w / 2, w / 2, -f / 2, -f / 2 + .15, 18)
    }
    private fun tapete(w: Double, f: Double): List<Trazo> = listOf(caja(w, f), caja(w - .12, f - .12)) + lineasX(-w / 2, w / 2, f / 2, f / 2 + .05, Js.max(2.0, Js.round(w / .06)).toInt())
    private fun lamparaPie(w: Double, f: Double): List<Trazo> = listOf(circ(0.0, 0.0, w / 2), circ(0.0, 0.0, w / 6), ln(-w / 2, 0.0, w / 2, 0.0), ln(0.0, -f / 2, 0.0, f / 2))
    private fun mesaCuadrada(w: Double, f: Double): List<Trazo> = listOf<Trazo>(caja(w, f)) + silla(0.0, -f / 2 - .28) + silla(0.0, f / 2 + .28, haciaArriba = true) +
        listOf(rect(-w / 2 - .5, -.22, -w / 2 - .06, .22), rect(w / 2 + .06, -.22, w / 2 + .5, .22))
    private fun mesaOvalada(w: Double, f: Double, sillas: Int): List<Trazo> {
        val t = arrayListOf<Trazo>(elipse(0.0, 0.0, w / 2, f / 2, 40)); val n = sillas / 2
        for (i in 0 until n) { val x = -w / 2 + w * (i + .5) / n * .9 + w * .05; t += silla(x, -f / 2 - .26); t += silla(x, f / 2 + .26, haciaArriba = true) }
        return t
    }
    private fun barraBancos(w: Double, f: Double): List<Trazo> {
        val t = arrayListOf<Trazo>(caja(w, f)); val n = Js.max(1.0, Js.floor(w / .6)).toInt()
        for (i in 0 until n) t.add(circ(-w / 2 + w * (i + .5) / n, f / 2 + .25, .17))
        return t
    }
    private fun vitrina(w: Double, f: Double): List<Trazo> = listOf(caja(w, f), ln(-w / 2, f / 2 - .03, w / 2, f / 2 - .03), ln(0.0, f / 2 - .03, 0.0, f / 2)) + rayado(-w / 2 + .03, -f / 2 + .03, w / 2 - .03, f / 2 - .06, .12)
    private fun cava(w: Double, f: Double): List<Trazo> { val t = arrayListOf<Trazo>(caja(w, f)); val n = 4
        for (i in 0 until n) for (j in 0 until 3) t.add(circ(-w / 2 + w * (i + .5) / n, -f / 2 + f * (j + .5) / 3, Js.min(w / n, f / 3) * .32)); return t }
    private fun gabineteEsq(w: Double, f: Double): List<Trazo> { val a = .6
        return listOf(L(listOf(Pt(-w / 2, -f / 2), Pt(w / 2, -f / 2), Pt(w / 2, -f / 2 + a), Pt(-w / 2 + a, -f / 2 + a), Pt(-w / 2 + a, f / 2), Pt(-w / 2, f / 2)), true),
            ln(-w / 2 + a, -f / 2 + a, -w / 2, -f / 2)) }
    private fun tarjaDoble(w: Double, f: Double): List<Trazo> = listOf(caja(w, f), rect(-w / 2 + .05, -f / 2 + .08, -.02, f / 2 - .08), rect(.02, -f / 2 + .08, w / 2 - .05, f / 2 - .08),
        circ(0.0, -f / 2 + .05, .025))
    private fun parrilla(w: Double, f: Double, n: Int): List<Trazo> {
        val t = arrayListOf<Trazo>(caja(w, f))
        val pos = if (n == 5) listOf(-w / 3 to -f / 4, w / 3 to -f / 4, 0.0 to 0.0, -w / 3 to f / 4, w / 3 to f / 4) else listOf(-w / 4 to -f / 4, w / 4 to -f / 4, -w / 4 to f / 4, w / 4 to f / 4)
        for ((x, y) in pos) { t.add(circ(x, y, Js.min(w, f) * .14)); t.add(circ(x, y, Js.min(w, f) * .06)) }
        return t
    }
    private fun refriDuplex(w: Double, f: Double): List<Trazo> = listOf(caja(w, f), ln(0.0, -f / 2, 0.0, f / 2), ln(-w / 2, f / 2 - .06, w / 2, f / 2 - .06), T(Pt(0.0, 0.0), "R", Js.min(.22, w * .25)))
    private fun campana(w: Double, f: Double): List<Trazo> = listOf(caja(w, f), caja(w * .5, f * .5), ln(-w / 2, -f / 2, -w / 4, -f / 4), ln(w / 2, -f / 2, w / 4, -f / 4), ln(-w / 2, f / 2, -w / 4, f / 4), ln(w / 2, f / 2, w / 4, f / 4))
    private fun islaTarja(w: Double, f: Double): List<Trazo> = listOf(caja(w, f), rect(-w * .2, -f / 2 + .1, w * .2, f * .1), circ(0.0, -f / 2 + .06, .025)) + barraBancos(w, .01).drop(1).map { mover(it, 0.0, f / 2 - .01) }
    private fun bote(w: Double, f: Double): List<Trazo> = listOf(circ(0.0, 0.0, w / 2), ln(-w * .3, 0.0, w * .3, 0.0))
    private fun mesaCocina(w: Double, f: Double): List<Trazo> = listOf<Trazo>(caja(w, f)) + silla(-w / 4, f / 2 + .28, haciaArriba = true) + silla(w / 4, f / 2 + .28, haciaArriba = true)
    private fun wcSuspendido(w: Double, f: Double): List<Trazo> = listOf(rect(-w / 2, -f / 2, w / 2, -f / 2 + .08), elipse(0.0, -f / 2 + .08 + (f - .08) / 2, w * .48, (f - .08) / 2), elipse(0.0, -f / 2 + .1 + (f - .08) / 2, w * .3, (f - .08) / 2 - .08))
    private fun lavaboDoble(w: Double, f: Double): List<Trazo> = listOf(caja(w, f), elipse(-w / 4, .02, w * .14, f * .3), elipse(w / 4, .02, w * .14, f * .3), circ(-w / 4, -f / 2 + .06, .02), circ(w / 4, -f / 2 + .06, .02))
    private fun pedestal(w: Double, f: Double): List<Trazo> = listOf(L((0..24).map { val a = Math.PI * it / 24; Pt(w / 2 * Js.cos(a), -f / 2 + f * Js.sin(a)) } + Pt(-w / 2, -f / 2), true), elipse(0.0, -f / 2 + f * .5, w * .3, f * .28))
    private fun mingitorio(w: Double, f: Double): List<Trazo> = listOf(L((0..20).map { val a = Math.PI * it / 20; Pt(w / 2 * Js.cos(a), -f / 2 + f * Js.sin(a)) }, true), arco(0.0, -f / 2, w * .3, 0.0, Math.PI, 12))
    private fun bidet(w: Double, f: Double): List<Trazo> = listOf(elipse(0.0, 0.0, w / 2, f / 2), elipse(0.0, .02, w * .3, f * .32), circ(0.0, -f / 2 + .08, .025))
    private fun regaderaRect(w: Double, f: Double): List<Trazo> = listOf(caja(w, f), caja(w - .06, f - .06), ln(-w / 2, -f / 2, w / 2, f / 2), ln(-w / 2, f / 2, w / 2, -f / 2), circ(0.0, 0.0, .05))
    private fun regaderaEsq(w: Double, f: Double): List<Trazo> {
        val P = arrayListOf(Pt(-w / 2, -f / 2), Pt(w / 2, -f / 2))
        for (i in 0..16) { val a = Math.PI / 2 * i / 16; P.add(Pt(-w / 2 + w * Js.cos(a), -f / 2 + f * Js.sin(a))) }
        return listOf(L(P, true), circ(-w / 2 + .15, -f / 2 + .15, .05))
    }
    private fun tinaExenta(w: Double, f: Double): List<Trazo> = listOf(elipse(0.0, 0.0, w / 2, f / 2, 40), elipse(0.0, 0.0, w / 2 - .07, f / 2 - .07, 40), circ(w / 2 - .25, 0.0, .03))
    private fun hidromasaje(w: Double, f: Double): List<Trazo> = listOf(caja(w, f), elipse(0.0, 0.0, w / 2 - .12, f / 2 - .12, 40), circ(-w / 4, -f / 4, .03), circ(w / 4, -f / 4, .03), circ(-w / 4, f / 4, .03), circ(w / 4, f / 4, .03))
    private fun ovalin(w: Double, f: Double): List<Trazo> = listOf(caja(w, f), elipse(0.0, .02, w * .28, f * .3), circ(0.0, -f / 2 + .06, .02), ln(0.0, f / 2 - .03, 0.0, f / 2))
    private fun vestidorL(w: Double, f: Double): List<Trazo> { val a = .6
        return listOf(L(listOf(Pt(-w / 2, -f / 2), Pt(w / 2, -f / 2), Pt(w / 2, -f / 2 + a), Pt(-w / 2 + a, -f / 2 + a), Pt(-w / 2 + a, f / 2), Pt(-w / 2, f / 2)), true),
            ln(-w / 2 + a, -f / 2 + a / 2, w / 2, -f / 2 + a / 2), ln(-w / 2 + a / 2, -f / 2 + a, -w / 2 + a / 2, f / 2)) }
    private fun tuboDoble(w: Double, f: Double): List<Trazo> = closet(w, f) + listOf(ln(-w / 2 + .05, .08, w / 2 - .05, .08))
    private fun espejo(w: Double, f: Double): List<Trazo> = listOf(caja(w, f), ln(-w / 2 + .03, f / 2 - .03, w / 2 - .03, f / 2 - .03))
    private fun ejecutivo(w: Double, f: Double): List<Trazo> = listOf(caja(w, f), rect(w / 2 - .5, -f / 2, w / 2, -f / 2 + .45)) + sillaOficina(0.0, f / 2 + .32, true)
    /** Silla de oficina: asiento redondo y respaldo en arco; [respaldoAbajo] la deja de frente a un escritorio que está arriba. */
    private fun sillaOficina(cx: Double, cy: Double, respaldoAbajo: Boolean = false): List<Trazo> =
        listOf(circ(cx, cy, .22), if (respaldoAbajo) arco(cx, cy, .28, Math.PI * .2, Math.PI * .8, 10) else arco(cx, cy, .28, Math.PI * 1.2, Math.PI * 1.8, 10))
    private fun estacion(w: Double, f: Double): List<Trazo> = listOf(caja(w, f), rect(-w / 2, -f / 2, w / 2, -f / 2 + .05)) + sillaOficina(0.0, f / 2 + .32, true)
    private fun juntas(w: Double, f: Double, n: Int): List<Trazo> { val t = arrayListOf<Trazo>(L(listOf(Pt(-w / 2 + f / 2, -f / 2), Pt(w / 2 - f / 2, -f / 2)) + (0..12).map { val a = -Math.PI / 2 + Math.PI * it / 12; Pt(w / 2 - f / 2 + f / 2 * Js.cos(a), f / 2 * Js.sin(a)) } +
            listOf(Pt(-w / 2 + f / 2, f / 2)) + (0..12).map { val a = Math.PI / 2 + Math.PI * it / 12; Pt(-w / 2 + f / 2 + f / 2 * Js.cos(a), f / 2 * Js.sin(a)) }, true))
        val por = n / 2; for (i in 0 until por) { val x = -w / 2 + f / 2 + (w - f) * (i + .5) / por; t.add(circ(x, -f / 2 - .3, .24)); t.add(circ(x, f / 2 + .3, .24)) }
        return t }
    private fun recepcion(w: Double, f: Double): List<Trazo> = listOf(L((0..24).map { val a = Math.PI + Math.PI * it / 24; Pt(w / 2 * Js.cos(a), f / 2 + (f) * Js.sin(a) * .9) }, false),
        L((0..24).map { val a = Math.PI + Math.PI * it / 24; Pt((w / 2 - .35) * Js.cos(a), f / 2 + (f - .35) * Js.sin(a) * .9) }, false), ln(-w / 2, f / 2, -w / 2 + .35, f / 2), ln(w / 2, f / 2, w / 2 - .35, f / 2))
    private fun lavadora(w: Double, f: Double, s: String?): List<Trazo> = listOf<Trazo>(caja(w, f), circ(0.0, .02, Js.min(w, f) * .34), ln(-w / 2, -f / 2 + .1, w / 2, -f / 2 + .1)) + (if (s != null) listOf(T(Pt(0.0, .02), s, .14)) else emptyList())
    private fun lavadero(w: Double, f: Double): List<Trazo> = listOf<Trazo>(caja(w, f), rect(-w / 2 + .05, -f / 2 + .05, -.02, f / 2 - .05), rect(.02, -f / 2 + .05, w / 2 - .05, f / 2 - .05)) + lineasY(-w / 2 + .05, -.02, -f / 2 + .05, f / 2 - .05, 7)
    private fun tendedero(w: Double, f: Double): List<Trazo> = listOf<Trazo>(caja(w, f)) + lineasY(-w / 2, w / 2, -f / 2, f / 2, 6)
    private fun planchado(w: Double, f: Double): List<Trazo> = listOf(L(listOf(Pt(-w / 2, -f / 2), Pt(w / 2 - f / 2, -f / 2), Pt(w / 2, 0.0), Pt(w / 2 - f / 2, f / 2), Pt(-w / 2, f / 2)), true))
    private fun sombrilla(w: Double, f: Double): List<Trazo> { val t = arrayListOf<Trazo>(L((0 until 8).map { val a = 2 * Math.PI * it / 8; Pt(w / 2 * Js.cos(a), f / 2 * Js.sin(a)) }, true), circ(0.0, 0.0, .04))
        for (i in 0 until 8) { val a = 2 * Math.PI * i / 8; t.add(ln(0.0, 0.0, w / 2 * Js.cos(a), f / 2 * Js.sin(a))) }; return t }
    private fun hamaca(w: Double, f: Double): List<Trazo> = listOf(L((0..20).map { val q = it / 20.0; Pt(-w / 2 + .3 + (w - .6) * q, -f / 2 * Js.sin(Math.PI * q)) } + (20 downTo 0).map { val q = it / 20.0; Pt(-w / 2 + .3 + (w - .6) * q, f / 2 * Js.sin(Math.PI * q)) }, true),
        ln(-w / 2, 0.0, -w / 2 + .3, 0.0), ln(w / 2 - .3, 0.0, w / 2, 0.0), circ(-w / 2, 0.0, .05), circ(w / 2, 0.0, .05))
    private fun jacuzzi(w: Double, f: Double): List<Trazo> = listOf(caja(w, f), circ(0.0, 0.0, Js.min(w, f) / 2 - .12), circ(0.0, 0.0, Js.min(w, f) / 2 - .5))
    private fun fogatero(w: Double, f: Double): List<Trazo> = listOf<Trazo>(circ(0.0, 0.0, w / 2), circ(0.0, 0.0, w / 2 - .12)) + (0 until 6).map { val a = Math.PI * it / 6; ln(-w * .25 * Js.cos(a), -w * .25 * Js.sin(a), w * .25 * Js.cos(a), w * .25 * Js.sin(a)) }
    private fun alberca(w: Double, f: Double): List<Trazo> = listOf<Trazo>(caja(w, f), caja(w - .3, f - .3)) + (0 until 3).map { i -> val x = w / 2 - .15 - .3 * (i + 1); ln(x, -f / 2 + .15, x, -f / 2 + .15 + Js.min(1.2, f * .4)) } +
        listOf(ln(w / 2 - 1.05, -f / 2 + .15 + Js.min(1.2, f * .4), w / 2 - .15, -f / 2 + .15 + Js.min(1.2, f * .4))) +
        (0 until 3).map { k -> L((0..12).map { i -> val q = i / 12.0; Pt(-w * .3 + w * .3 * q, f * (k - 1) * .12 + .06 * Js.sin(2 * Math.PI * q * 2)) }) }
    private fun pickup(w: Double, f: Double): List<Trazo> = Muebles.auto(w, f * .62).map { mover(it, 0.0, -f * .19) } + listOf(rect(-w / 2, f / 2 - f * .38, w / 2, f / 2), rect(-w / 2 + .08, f / 2 - f * .38 + .08, w / 2 - .08, f / 2 - .08))
    private fun bici(w: Double, f: Double): List<Trazo> = listOf(elipse(0.0, -f / 2 + .32, .05, .32), elipse(0.0, f / 2 - .32, .05, .32), ln(0.0, -f / 2 + .32, 0.0, f / 2 - .32), ln(-w / 2, -f / 2 + .45, w / 2, -f / 2 + .45))
    private fun cajon(w: Double, f: Double, disc: Boolean): List<Trazo> { val t = arrayListOf<Trazo>(L(listOf(Pt(-w / 2, f / 2), Pt(-w / 2, -f / 2), Pt(w / 2, -f / 2), Pt(w / 2, f / 2))))
        if (disc) { t.add(ln(-w / 2 + 2.5, -f / 2, -w / 2 + 2.5, f / 2)); t += rayado(-w / 2 + 2.5, -f / 2, w / 2, f / 2, .4).map { it }; t.add(circ(-w / 2 + 1.25, 0.0, .45)); t.add(T(Pt(-w / 2 + 1.25, 0.0), "D", .4)) }
        return t }
    private fun caminadora(w: Double, f: Double): List<Trazo> = listOf(caja(w, f), rect(-w / 2 + .1, -f / 2 + .4, w / 2 - .1, f / 2 - .1), rect(-w / 2, -f / 2, w / 2, -f / 2 + .25)) + lineasY(-w / 2 + .1, w / 2 - .1, -f / 2 + .4, f / 2 - .1, 8)
    private fun biciFija(w: Double, f: Double): List<Trazo> = listOf(elipse(0.0, 0.0, w / 2, f / 2), circ(0.0, -f / 2 + .2, .14), rect(-.12, f / 2 - .35, .12, f / 2 - .15), ln(-w / 2, -f / 2 + .2, w / 2, -f / 2 + .2))
    private fun bancoPesas(w: Double, f: Double): List<Trazo> = listOf(rect(-w * .3, -f / 2 + .3, w * .3, f / 2), ln(-w / 2, -f / 2 + .15, w / 2, -f / 2 + .15), rect(-w / 2, -f / 2 + .05, -w / 2 + .08, -f / 2 + .25), rect(w / 2 - .08, -f / 2 + .05, w / 2, -f / 2 + .25))
    private fun mancuernas(w: Double, f: Double): List<Trazo> { val t = arrayListOf<Trazo>(caja(w, f)); val n = Js.max(1.0, Js.floor(w / .25)).toInt()
        for (i in 0 until n) { val x = -w / 2 + w * (i + .5) / n; t.add(circ(x, -f / 4, .06)); t.add(circ(x, f / 4, .06)) }; return t }
    private fun eliptica(w: Double, f: Double): List<Trazo> = listOf(elipse(0.0, .1, w / 2, f / 2 - .1), rect(-w * .3, -f / 2, w * .3, -f / 2 + .2), ln(-w / 4, -f / 2 + .2, -w / 4, f / 2 - .2), ln(w / 4, -f / 2 + .2, w / 4, f / 2 - .2))

    // ---------- piezas de planta por espacio (se suman a las de Muebles) ----------
    val RECAMARA = listOf(
        Mueble("cama_ind90", "Cama individual 0.90", .90, 1.90, ::cama), Mueble("litera", "Litera", .95, 1.95, ::litera),
        Mueble("cuna", "Cuna", .70, 1.30, ::cuna), Mueble("cambiador", "Cambiador", .80, .50, { w, f -> listOf(caja(w, f), caja(w - .12, f - .12)) }),
        Mueble("tocador", "Tocador", 1.00, .45, ::tocador), Mueble("sillon_lectura", "Sillón de lectura", .80, .85, ::sofa),
        Mueble("banca_pie", "Banca pie de cama", 1.20, .40, { w, f -> listOf(caja(w, f), ln(-w / 2, 0.0, w / 2, 0.0)) }),
        Mueble("librero_rec", "Librero", .90, .35, ::entrepanos), Mueble("escritorio_l", "Escritorio en L", 1.50, 1.50, ::lEscritorio),
        Mueble("ropero", "Ropero", 1.20, .60, ::closet), Mueble("cajonera_alta", "Cajonera alta", .80, .50, ::cajonera),
        Mueble("buro_red", "Buró redondo", .45, .45, { w, _ -> listOf(circ(0.0, 0.0, w / 2), circ(0.0, 0.0, w / 5)) }),
        Mueble("juguetero", "Juguetero", .80, .40, ::entrepanos), Mueble("silla_rec", "Silla", .45, .45, { w, f -> silla(0.0, 0.0, Js.min(w, f)) }),
    )
    val SALA = listOf(
        Mueble("sofa_l", "Sofá en L", 2.60, 1.80, ::sofaL), Mueble("sofa4", "Sofá 4 plazas", 2.50, .95, ::sofa), Mueble("loveseat", "Love seat", 1.40, .90, ::sofa),
        Mueble("reclinable", "Sillón reclinable", .95, 1.00, ::reclinable), Mueble("puf", "Puf", .50, .50, ::puf),
        Mueble("mesa_lateral", "Mesa lateral", .50, .50, { w, f -> listOf(caja(w, f), caja(w - .08, f - .08)) }),
        Mueble("mesa_centro_red", "Mesa de centro redonda", .90, .90, { w, _ -> listOf(circ(0.0, 0.0, w / 2), circ(0.0, 0.0, w / 2 - .05)) }),
        Mueble("chimenea", "Chimenea", 1.20, .45, ::chimenea), Mueble("piano", "Piano vertical", 1.50, .60, ::pianoVertical), Mueble("piano_cola", "Piano de cola", 1.50, 1.90, ::pianoCola),
        Mueble("librero_sala", "Librero", 1.20, .35, ::entrepanos), Mueble("tapete", "Tapete", 2.00, 1.40, ::tapete), Mueble("lampara_pie", "Lámpara de pie", .40, .40, ::lamparaPie),
        Mueble("credenza", "Credenza", 1.60, .45, ::cajonera), Mueble("bar", "Bar", 1.50, .50, { w, f -> listOf(caja(w, f), rect(-w / 2, f / 2 - .06, w / 2, f / 2)) + barraBancos(w, .01).drop(1).map { mover(it, 0.0, f / 2) } }),
    )
    val COMEDOR = listOf(
        Mueble("mesa2", "Mesa para 2", .75, .75, { w, f -> mesa(w, f, 2) }), Mueble("mesa_cuad4", "Mesa cuadrada 4", .90, .90, ::mesaCuadrada),
        Mueble("mesa8", "Mesa para 8", 2.40, 1.00, { w, f -> mesa(w, f, 8) }), Mueble("mesa10", "Mesa para 10", 3.00, 1.10, { w, f -> mesa(w, f, 10) }),
        Mueble("mesa_red6", "Mesa redonda 6", 1.40, 1.40, { w, _ -> mesaRedonda(w, 6) }), Mueble("mesa_oval6", "Mesa ovalada 6", 2.00, 1.10, { w, f -> mesaOvalada(w, f, 6) }),
        Mueble("barra_bancos", "Barra con bancos", 1.80, .50, ::barraBancos), Mueble("vitrina", "Vitrina", 1.00, .45, ::vitrina), Mueble("cava", "Cava", .60, .60, ::cava),
        Mueble("silla_com", "Silla", .45, .50, { w, f -> silla(0.0, 0.0, Js.min(w, f)) }),
    )
    val COCINA = listOf(
        Mueble("gabinete30", "Gabinete 30", .30, .60, { w, f -> listOf(caja(w, f), ln(-w / 2, f / 2 - .05, w / 2, f / 2 - .05)) }),
        Mueble("gabinete45", "Gabinete 45", .45, .60, { w, f -> listOf(caja(w, f), ln(-w / 2, f / 2 - .05, w / 2, f / 2 - .05)) }),
        Mueble("gabinete90", "Gabinete 90", .90, .60, { w, f -> listOf(caja(w, f), ln(-w / 2, f / 2 - .05, w / 2, f / 2 - .05), ln(0.0, f / 2 - .05, 0.0, f / 2)) }),
        Mueble("gabinete_esq", "Gabinete esquinero", .90, .90, ::gabineteEsq), Mueble("tarja_doble", "Tarja doble", 1.00, .60, ::tarjaDoble),
        Mueble("parrilla4", "Parrilla 4", .60, .55, { w, f -> parrilla(w, f, 4) }), Mueble("parrilla5", "Parrilla 5", .90, .55, { w, f -> parrilla(w, f, 5) }),
        Mueble("horno", "Horno", .60, .60, { w, f -> aparato(w, f, "H") }), Mueble("lavavajillas", "Lavavajillas", .60, .60, { w, f -> aparato(w, f, "LV") }),
        Mueble("microondas", "Microondas", .50, .40, { w, f -> aparato(w, f, "M") }), Mueble("refri_duplex", "Refrigerador dúplex", .90, .75, ::refriDuplex),
        Mueble("campana", "Campana", .90, .50, ::campana), Mueble("despensa", "Despensa", .90, .60, ::entrepanos), Mueble("desayunador", "Barra desayunador", 1.50, .45, ::barraBancos),
        Mueble("isla_tarja", "Isla con tarja", 2.00, 1.00, ::islaTarja), Mueble("bote", "Bote de basura", .35, .35, ::bote), Mueble("mesa_cocina", "Mesa de cocina", 1.00, .70, ::mesaCocina),
    )
    val BANO = listOf(
        Mueble("wc_susp", "Excusado suspendido", .37, .55, ::wcSuspendido), Mueble("lavabo_doble", "Lavabo doble", 1.40, .50, ::lavaboDoble),
        Mueble("lavabo_ped", "Lavabo de pedestal", .50, .45, ::pedestal), Mueble("ovalin", "Ovalín en mueble", .80, .50, ::ovalin),
        Mueble("mingitorio", "Mingitorio", .40, .35, ::mingitorio), Mueble("bidet", "Bidet", .38, .55, ::bidet),
        Mueble("regadera_rect", "Regadera 1.20", 1.20, .80, ::regaderaRect), Mueble("regadera_esq", "Regadera esquinera", .90, .90, ::regaderaEsq),
        Mueble("tina_exenta", "Tina exenta", 1.70, .80, ::tinaExenta), Mueble("hidromasaje", "Hidromasaje", 1.80, 1.20, ::hidromasaje),
        Mueble("mueble_bano", "Mueble de baño", .80, .40, ::cajonera), Mueble("toallero", "Toallero", .60, .10, { w, f -> listOf(caja(w, f)) }),
    )
    val CLOSET = listOf(
        Mueble("closet180", "Closet 1.80", 1.80, .60, ::closet), Mueble("closet240", "Closet 2.40", 2.40, .60, ::closet),
        Mueble("closet_tubo2", "Tubo doble", 1.00, .60, ::tuboDoble), Mueble("closet_vestidor", "Vestidor en L", 2.00, 2.00, ::vestidorL),
        Mueble("isla_vestidor", "Isla de vestidor", 1.20, .60, ::cajonera),
    )
    val VESTIBULO = listOf(
        Mueble("recibidor", "Recibidor con espejo", 1.00, .30, ::espejo), Mueble("zapatero", "Mueble zapatero", 1.00, .35, ::entrepanos),
        Mueble("paraguero", "Paragüero", .30, .30, { w, _ -> listOf(circ(0.0, 0.0, w / 2), circ(0.0, 0.0, w / 4)) }),
        Mueble("silla_vest", "Silla", .45, .45, { w, f -> silla(0.0, 0.0, Js.min(w, f)) }),
    )
    val OFICINA = listOf(
        Mueble("escritorio_ejec", "Escritorio ejecutivo", 1.80, .80, ::ejecutivo), Mueble("escritorio_l_of", "Escritorio en L", 1.60, 1.60, ::lEscritorio),
        Mueble("estacion", "Estación de trabajo", 1.40, .70, ::estacion), Mueble("silla_oficina", "Silla de oficina", .60, .60, { _, _ -> sillaOficina(0.0, .03) }),
        Mueble("juntas6", "Mesa de juntas 6", 2.40, 1.10, { w, f -> juntas(w, f, 6) }), Mueble("juntas10", "Mesa de juntas 10", 3.60, 1.20, { w, f -> juntas(w, f, 10) }),
        Mueble("archivero", "Archivero", .50, .60, ::cajonera), Mueble("librero_of", "Librero", .90, .35, ::entrepanos),
        Mueble("copiadora", "Copiadora", .70, .60, { w, f -> aparato(w, f, "CP") }), Mueble("sofa_espera", "Sofá de espera", 1.60, .70, ::sofa),
        Mueble("recepcion", "Recepción", 2.00, .80, ::recepcion), Mueble("pizarron", "Pizarrón", 1.80, .10, { w, f -> listOf(caja(w, f)) }),
    )
    val LAVADO = listOf(
        Mueble("lavadora", "Lavadora", .60, .65, { w, f -> lavadora(w, f, null) }), Mueble("secadora", "Secadora", .60, .65, { w, f -> lavadora(w, f, "S") }),
        Mueble("lav_sec", "Lavadora y secadora", .60, .65, { w, f -> lavadora(w, f, "L/S") }), Mueble("lavadero", "Lavadero", .70, .60, ::lavadero),
        Mueble("fregadero", "Fregadero de servicio", .60, .50, { w, f -> listOf(caja(w, f), caja(w - .1, f - .1), circ(0.0, 0.0, .03)) }),
        Mueble("calentador_m", "Calentador", .50, .50, { w, _ -> listOf(circ(0.0, 0.0, w / 2), T(Pt(0.0, 0.0), "C", .16)) }),
        Mueble("boiler_paso", "Calentador de paso", .40, .25, { w, f -> aparato(w, f, "CP") }), Mueble("tendedero", "Tendedero", 1.50, .80, ::tendedero),
        Mueble("planchado", "Mesa de planchado", 1.30, .38, ::planchado), Mueble("anaquel", "Anaquel", .90, .40, ::entrepanos),
    )
    val TERRAZA = listOf(
        Mueble("sala_ext", "Sofá exterior", 2.00, .85, ::sofa), Mueble("comedor_ext6", "Comedor exterior 6", 1.80, .90, { w, f -> mesa(w, f, 6) }),
        Mueble("sombrilla", "Sombrilla", 2.50, 2.50, ::sombrilla), Mueble("hamaca", "Hamaca", 3.00, .90, ::hamaca), Mueble("jacuzzi", "Jacuzzi", 2.00, 2.00, ::jacuzzi),
        Mueble("fogatero", "Fogatero", 1.00, 1.00, ::fogatero), Mueble("barra_ext", "Barra exterior", 2.00, .60, ::barraBancos),
        Mueble("asador_carbon", "Asador de carbón", .60, .60, { w, _ -> listOf(circ(0.0, 0.0, w / 2)) + lineasY(-w * .35, w * .35, -w * .35, w * .35, 6) }),
    )
    val COCHERA = listOf(
        Mueble("auto_compacto", "Auto compacto", 1.70, 4.00, Muebles::auto), Mueble("pickup", "Pickup", 2.00, 5.60, ::pickup), Mueble("bici", "Bicicleta", .60, 1.80, ::bici),
        Mueble("cajon_est", "Cajón de estacionamiento", 2.50, 5.00, { w, f -> cajon(w, f, false) }), Mueble("cajon_disc", "Cajón para discapacidad", 3.80, 5.00, { w, f -> cajon(w, f, true) }),
        Mueble("banco_trabajo", "Banco de trabajo", 1.80, .60, { w, f -> listOf(caja(w, f), caja(w - .1, f - .1)) }), Mueble("anaquel_coch", "Anaquel", 1.20, .45, ::entrepanos),
    )
    val GIMNASIO = listOf(
        Mueble("caminadora", "Caminadora", .80, 2.00, ::caminadora), Mueble("bici_fija", "Bicicleta fija", .60, 1.20, ::biciFija), Mueble("banco_pesas", "Banco de pesas", .60, 1.40, ::bancoPesas),
        Mueble("mancuernas", "Rack de mancuernas", 1.50, .50, ::mancuernas), Mueble("tapete_yoga", "Tapete de yoga", .60, 1.80, { w, f -> listOf(caja(w, f), ln(-w / 2, f / 2 - .15, w / 2, f / 2 - .15)) }),
        Mueble("eliptica", "Elíptica", .70, 1.80, ::eliptica),
    )

    // ---------- vegetación y exterior ----------
    private fun bambu(w: Double, f: Double): List<Trazo> { val t = ArrayList<Trazo>(); var sem = 7L; val r = { sem = (sem * 1103515245L + 12345L) and 0x7fffffffL; sem / 2147483648.0 }
        for (i in 0 until 14) { val a = 2 * Math.PI * r(); val q = Math.sqrt(r()) * .8; t.add(circ(w / 2 * q * Js.cos(a), f / 2 * q * Js.sin(a), Js.min(w, f) * .05)) }
        return t + copa(w / 2, f / 2, 9, .1) }
    private fun agave(w: Double, f: Double): List<Trazo> = (0 until 10).map { i -> val a = 2 * Math.PI * i / 10; val ux = Js.cos(a); val uy = Js.sin(a); val nx = -uy; val ny = ux
        L(listOf(Pt(w * .05 * nx, f * .05 * ny), Pt(w / 2 * ux, f / 2 * uy), Pt(-w * .05 * nx, -f * .05 * ny)), false) } + listOf(circ(0.0, 0.0, Js.min(w, f) * .08))
    private fun rocas(w: Double, f: Double): List<Trazo> = listOf(L(listOf(Pt(-w / 2, 0.0), Pt(-w * .3, -f / 2), Pt(w * .1, -f * .42), Pt(w / 2, -f * .1), Pt(w * .35, f / 2), Pt(-w * .2, f * .4)), true),
        L(listOf(Pt(-w * .3, -f / 2), Pt(-w * .05, -f * .05), Pt(w / 2, -f * .1))), ln(-w * .05, -f * .05, -w * .2, f * .4))
    private fun fuente(w: Double, f: Double): List<Trazo> = listOf(circ(0.0, 0.0, w / 2), circ(0.0, 0.0, w / 2 - .1), circ(0.0, 0.0, w * .18), circ(0.0, 0.0, w * .06))
    private fun piedras(w: Double, f: Double): List<Trazo> { val n = Js.max(2.0, Js.round(f / .6)).toInt()
        return (0 until n).map { i -> elipse(if (i % 2 == 0) -w * .1 else w * .1, -f / 2 + f * (i + .5) / n, w * .38, f / n * .38, 16) } }
    private fun arbolChico(w: Double, f: Double): List<Trazo> = listOf<Trazo>(copa(w / 2, f / 2, 7, .14), circ(0.0, 0.0, Js.min(w, f) * .04)) + Muebles.ramas(w / 2, f / 2, 3, .1, .5, 1.0)
    private fun arbolGrande(w: Double, f: Double): List<Trazo> = listOf<Trazo>(copa(w / 2, f / 2, 22, .05), copa(w * .36, f * .36, 12, .08), copa(w * .18, f * .18, 7, .12), circ(0.0, 0.0, Js.min(w, f) * .02 + .05))
    private fun pastos(w: Double, f: Double): List<Trazo> = (0 until 3).flatMap { k -> val cx = w * .22 * Js.cos(2 * Math.PI * k / 3 + .4); val cy = f * .22 * Js.sin(2 * Math.PI * k / 3 + .4)
        (0 until 12).map { i -> val a = 2 * Math.PI * i / 12 + k; ln(cx, cy, cx + w * .26 * Js.cos(a), cy + f * .26 * Js.sin(a)) } }
    private fun cubresuelo(w: Double, f: Double): List<Trazo> { var sem = 11L; val r = { sem = (sem * 1103515245L + 12345L) and 0x7fffffffL; sem / 2147483648.0 }
        val t = arrayListOf<Trazo>(Muebles.nubeRect(w, f, Js.max(.25, Js.min(w, f) * .35)))
        repeat(18) { t.add(circ(-w / 2 + .15 + (w - .3) * r(), -f / 2 + .15 + (f - .3) * r(), .05 + .04 * r())) }
        return t }
    val VEGETACION_MAS = listOf(
        Mueble("arbol_chico", "Árbol chico", 2.5, 2.5, ::arbolChico), Mueble("arbol_grande", "Árbol grande", 8.0, 8.0, ::arbolGrande),
        Mueble("bambu", "Bambú", 1.5, 1.5, ::bambu), Mueble("agave", "Agave", 1.2, 1.2, ::agave), Mueble("rocas", "Rocas", 1.0, .7, ::rocas),
        Mueble("pastos", "Pastos ornamentales", .8, .8, ::pastos), Mueble("cubresuelo", "Cubresuelo", 2.0, 1.2, ::cubresuelo),
    )
    val EXTERIOR = listOf(
        Mueble("alberca", "Alberca", 8.0, 4.0, ::alberca), Mueble("fuente", "Fuente", 1.6, 1.6, ::fuente), Mueble("piedras", "Andador de piedras", .6, 3.0, ::piedras),
        Mueble("macetero", "Macetero grande", 1.0, 1.0, Muebles::maceta), Mueble("jardinera_red", "Jardinera redonda", 1.2, 1.2, { w, f -> listOf(circ(0.0, 0.0, w / 2), copa(w / 2 - .1, f / 2 - .1, 8, .15)) }),
    )

    // ---------- alzados ----------
    private fun puertaVidrioZ(w: Double, h: Double): List<Trazo> { val m = Js.min(.06, w * .07); val b = h / 2
        return listOf(rect(-w / 2, -h / 2, w / 2, b), rect(-w / 2 + m, -h / 2 + m, w / 2 - m, b), rect(-w / 2 + m * 2.2, -h / 2 + m * 2.2, w / 2 - m * 2.2, b - .25),
            ln(-w * .15, -h * .1, w * .05, -h * .25), ln(-w * .05, h * .05, w * .15, -h * .1), C(Pt(w / 2 - m - .08, b - Js.min(1.0, h * .48)), .03)) }
    private fun porton(w: Double, h: Double): List<Trazo> = listOf<Trazo>(rect(-w / 2, -h / 2, w / 2, h / 2)) + lineasY(-w / 2, w / 2, -h / 2, h / 2, Js.max(2.0, Js.round(h / .5)).toInt())
    private fun portonHerreria(w: Double, h: Double): List<Trazo> = listOf<Trazo>(rect(-w / 2, -h / 2, w / 2, h / 2), ln(-w / 2, -h / 2 + .15, w / 2, -h / 2 + .15), ln(-w / 2, h / 2 - .15, w / 2, h / 2 - .15), ln(0.0, -h / 2, 0.0, h / 2)) +
        lineasX(-w / 2, w / 2, -h / 2 + .15, h / 2 - .15, Js.max(2.0, Js.round(w / .12)).toInt())
    private fun corredizaVidrioZ(w: Double, h: Double): List<Trazo> { val m = .05
        return listOf(rect(-w / 2, -h / 2, w / 2, h / 2), rect(-w / 2 + m, -h / 2 + m, .02, h / 2 - m), rect(-.02, -h / 2 + m * 1.6, w / 2 - m, h / 2 - m * 1.6),
            ln(-w * .3, -h * .1, -w * .15, -h * .25), ln(w * .15, -h * .1, w * .3, -h * .25), L(listOf(Pt(w * .1, 0.0), Pt(w * .25, 0.0))), L(listOf(Pt(w * .21, -.04), Pt(w * .25, 0.0), Pt(w * .21, .04)))) }
    private fun ventanaFijaZ(w: Double, h: Double): List<Trazo> { val m = Js.min(.05, Js.min(w, h) * .07)
        return listOf(rect(-w / 2, -h / 2, w / 2, h / 2), rect(-w / 2 + m, -h / 2 + m, w / 2 - m, h / 2 - m), ln(-w * .2, -h * .05, 0.0, -h * .25), rect(-w / 2 - .05, h / 2, w / 2 + .05, h / 2 + .04)) }
    private fun ventanaAbatibleZ(w: Double, h: Double): List<Trazo> { val m = Js.min(.05, Js.min(w, h) * .07)
        return listOf(rect(-w / 2, -h / 2, w / 2, h / 2), rect(-w / 2 + m, -h / 2 + m, w / 2 - m, h / 2 - m), L(listOf(Pt(-w / 2 + m, -h / 2 + m), Pt(w / 2 - m, 0.0), Pt(-w / 2 + m, h / 2 - m))), rect(-w / 2 - .05, h / 2, w / 2 + .05, h / 2 + .04)) }
    private fun ventanaProyZ(w: Double, h: Double): List<Trazo> { val m = Js.min(.05, Js.min(w, h) * .07)
        return listOf(rect(-w / 2, -h / 2, w / 2, h / 2), rect(-w / 2 + m, -h / 2 + m, w / 2 - m, h / 2 - m), L(listOf(Pt(-w / 2 + m, h / 2 - m), Pt(0.0, -h / 2 + m), Pt(w / 2 - m, h / 2 - m))), rect(-w / 2 - .05, h / 2, w / 2 + .05, h / 2 + .04)) }
    private fun ventanalZ(w: Double, h: Double): List<Trazo> { val m = .05; val n = Js.max(2.0, Js.round(w / 1.0)).toInt()
        return listOf<Trazo>(rect(-w / 2, -h / 2, w / 2, h / 2), rect(-w / 2 + m, -h / 2 + m, w / 2 - m, h / 2 - m)) + lineasX(-w / 2 + m, w / 2 - m, -h / 2 + m, h / 2 - m, n) + listOf(ln(-w / 2 + m, -h / 2 + h * .25, w / 2 - m, -h / 2 + h * .25)) }
    private fun toldoZ(w: Double, h: Double): List<Trazo> = listOf<Trazo>(L(listOf(Pt(-w / 2, -h / 2), Pt(w / 2, -h / 2), Pt(w / 2 + .05, h / 2 - .1), Pt(-w / 2 - .05, h / 2 - .1)), true)) +
        (0 until Js.max(2.0, Js.round(w / .25)).toInt()).map { i -> val n = Js.max(2.0, Js.round(w / .25)).toInt(); val x = -w / 2 - .05 + (w + .1) * (i + .5) / n; arco(x, h / 2 - .1, (w + .1) / n / 2, 0.0, Math.PI, 6) }
    private fun escalonesZ(w: Double, h: Double): List<Trazo> { val n = Js.max(1.0, Js.round(h / .18)).toInt(); val t = ArrayList<Trazo>()
        for (i in 0 until n) { val y0 = h / 2 - h * (i + 1) / n; val x0 = -w / 2 + w * i / n * .5; t.add(rect(x0, y0, w / 2, y0 + h / n)) }; return t }
    private fun lamparaMuroZ(w: Double, h: Double): List<Trazo> = listOf(rect(-w / 2, -h / 2, w / 2, h * .1), L(listOf(Pt(-w / 2, h * .1), Pt(-w / 2 - w * .3, h / 2))), L(listOf(Pt(w / 2, h * .1), Pt(w / 2 + w * .3, h / 2))), ln(0.0, h * .1, 0.0, h / 2))
    private fun celosiaZ(w: Double, h: Double): List<Trazo> = listOf<Trazo>(rect(-w / 2, -h / 2, w / 2, h / 2)) + lineasX(-w / 2, w / 2, -h / 2, h / 2, Js.max(2.0, Js.round(w / .1)).toInt())
    private fun barandalVidrioZ(w: Double, h: Double): List<Trazo> = listOf(rect(-w / 2, -h / 2, w / 2, -h / 2 + .05), rect(-w / 2 + .03, -h / 2 + .05, w / 2 - .03, h / 2), ln(-w * .2, -h * .05, 0.0, -h * .25), ln(w * .1, h * .1, w * .3, -h * .1))
    private fun bajadaZ(w: Double, h: Double): List<Trazo> = listOf(rect(-w / 2, -h / 2, w / 2, h / 2), L(listOf(Pt(-w / 2, h / 2), Pt(-w / 2 - .1, h / 2 + .08), Pt(w / 2 + .1, h / 2 + .08), Pt(w / 2, h / 2))))
    private fun sentadaZ(w: Double, h: Double): List<Trazo> { val sx = w / .6; val sy = h / 1.3
        val c = listOf(-.08 to -.38, -.2 to -.33, -.22 to .1, .22 to .1, .26 to .62, .16 to .62, .12 to .22, -.12 to .22, -.12 to -.05, .05 to -.05, .05 to -.38).map { (x, y) -> Pt(x * sx, y * sy) }
        return listOf(L(c, true), elipse(-.06 * sx, -.5 * sy, .1 * sx, .11 * sy, 20), L(listOf(Pt(-.3 * sx, .1 * sy), Pt(-.3 * sx, .65 * sy))), L(listOf(Pt(-.3 * sx, .2 * sy), Pt(.2 * sx, .2 * sy)))) }
    private fun autoZ(w: Double, h: Double): List<Trazo> { val r = Js.min(.33, h * .23)
        return listOf(L(listOf(Pt(-w / 2, h / 2 - r), Pt(-w / 2, -h * .05), Pt(-w * .3, -h * .1), Pt(-w * .15, -h / 2), Pt(w * .2, -h / 2), Pt(w * .32, -h * .1), Pt(w / 2, -h * .02), Pt(w / 2, h / 2 - r)), true),
            circ(-w * .3, h / 2 - r, r), circ(w * .3, h / 2 - r, r), ln(-w * .28, -h * .1, w * .32, -h * .1), ln(w * .02, -h / 2, w * .02, -h * .1)) }
    private fun biciZ(w: Double, h: Double): List<Trazo> { val r = Js.min(w * .2, h * .35)
        return listOf(circ(-w / 2 + r, h / 2 - r, r), circ(w / 2 - r, h / 2 - r, r), L(listOf(Pt(-w / 2 + r, h / 2 - r), Pt(-w * .05, -h * .05), Pt(w * .25, -h * .05), Pt(w / 2 - r, h / 2 - r))),
            L(listOf(Pt(-w * .05, -h * .05), Pt(0.0, h / 2 - r), Pt(w * .25, -h * .05))), ln(-w * .12, -h * .15, w * .02, -h * .15), ln(w * .22, -h * .2, w * .3, -h * .25)) }
    private fun pinoZ(w: Double, h: Double): List<Trazo> = listOf(L(listOf(Pt(0.0, -h / 2), Pt(w * .3, -h * .15), Pt(w * .15, -h * .15), Pt(w * .42, h * .15), Pt(w * .2, h * .15), Pt(w / 2, h * .38), Pt(-w / 2, h * .38), Pt(-w * .2, h * .15), Pt(-w * .42, h * .15), Pt(-w * .15, -h * .15), Pt(-w * .3, -h * .15)), true),
        rect(-w * .05, h * .38, w * .05, h / 2), ln(-w * .4, h / 2, w * .4, h / 2))
    private fun macetaZ(w: Double, h: Double): List<Trazo> = listOf(L(listOf(Pt(-w * .35, h * .05), Pt(w * .35, h * .05), Pt(w * .25, h / 2), Pt(-w * .25, h / 2)), true), copa(w / 2, h * .55, 7, .15, 0.0, h * .05, 48, Math.PI, 2 * Math.PI, cerrada = false))
    private fun ninoZ(w: Double, h: Double): List<Trazo> = Muebles.personaZ(w, h)
    val ALZADO_PUERTAS = listOf(
        Mueble("puerta_vidrio_z", "Puerta de vidrio", .90, 2.10, ::puertaVidrioZ), Mueble("puerta_corr_z", "Corrediza de vidrio", 2.40, 2.10, ::corredizaVidrioZ),
        Mueble("puerta_cochera_z", "Portón seccional", 2.50, 2.20, ::porton), Mueble("puerta_herreria_z", "Portón de herrería", 3.00, 2.00, ::portonHerreria),
    )
    val ALZADO_VENTANAS = listOf(
        Mueble("ventana_fija_z", "Ventana fija", 1.20, 1.20, ::ventanaFijaZ), Mueble("ventana_bano_z", "Ventana de baño", .60, .40, ::ventanaProyZ),
        Mueble("ventana_abat_z", "Ventana abatible", .80, 1.20, ::ventanaAbatibleZ), Mueble("ventana_proy_z", "Ventana proyectante", 1.00, .60, ::ventanaProyZ),
        Mueble("ventana_ventanal_z", "Ventanal", 3.00, 2.20, ::ventanalZ),
    )
    val ALZADO_FACHADA = listOf(
        Mueble("barandal_vidrio_z", "Barandal de vidrio", 1.50, .90, ::barandalVidrioZ), Mueble("toldo_z", "Toldo", 2.00, .50, ::toldoZ),
        Mueble("escalones_z", "Escalones", 1.20, .54, ::escalonesZ), Mueble("lampara_muro_z", "Lámpara de muro", .20, .30, ::lamparaMuroZ),
        Mueble("celosia_z", "Celosía", 1.50, 2.00, ::celosiaZ), Mueble("bajada_z", "Bajada pluvial", .10, 3.00, ::bajadaZ),
    )
    val ALZADO_ENTORNO = listOf(
        Mueble("sentada_z", "Persona sentada", .60, 1.30, ::sentadaZ), Mueble("nino_z", "Niño", .35, 1.10, ::ninoZ),
        Mueble("auto_z", "Auto", 4.50, 1.50, ::autoZ), Mueble("bici_z", "Bicicleta", 1.70, 1.00, ::biciZ),
        Mueble("arbol_alto_z", "Árbol alto", 3.0, 8.0, Muebles::arbolZ), Mueble("pino_z", "Pino", 3.0, 6.0, ::pinoZ), Mueble("maceta_z", "Maceta", .60, .90, ::macetaZ),
    )
    /** Lo de alzado que no se apoya en el piso: queda donde se toca. */
    fun alzadoSinApoyo(clave: String) = clave.startsWith("ventana") || clave.startsWith("toldo") || clave.startsWith("lampara")
}
