package trazario.core

import org.junit.jupiter.api.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 2.7: alargar (extend), redondear y unir en esquina (fillet) y corregir un cuarto con su diagonal. */
class EmpalmeTest {
    private fun plano(th: Double, vararg trazos: Pair<List<Pt>, Boolean>): Plano {
        val A = Plano(rnd = mulberry32(1)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = th
        for ((p, c) in trazos) { A.soltar(Reconocido(p.toMutableList(), MutableList(if (c) p.size else p.size - 1) { 0.0 }, c)); A.computeAtt() }
        A.fit(); return A
    }
    private fun tocar(A: Plano, w: Pt) { val p = A.toS(w); A.down(1, p.x, p.y, "pen"); A.up(1) }
    private fun teclear(A: Plano, t: String) { for (c in t) A.key(c.toString()); A.key("ok") }
    private fun r(v: Double) = Math.round(v * 100) / 100.0 + 0.0
    private fun f(p: Pt) = "(${"%.2f".format(r(p.x))},${"%.2f".format(r(p.y))})"
    private fun txt(A: Plano) = A.shapes.joinToString(" | ") { (if (it.closed) "C " else "A ") + it.pts.joinToString(" ") { p -> f(p) } }
    private fun png(A: Plano, n: String) { File("/tmp/empalme").mkdirs(); val l = LienzoJava2D(1100, 820, 1.0); A.pintar(l)
        javax.imageio.ImageIO.write(l.img, "png", File("/tmp/empalme/$n.png")); println("EMPALME $n: ${txt(A)}") }

    private val cuarto = listOf(Pt(0.0, 0.0), Pt(5.0, 0.0), Pt(5.0, 4.0), Pt(0.0, 4.0)) to true

    @Test fun alargarHastaElMuro() {
        val A = plano(.15, cuarto, listOf(Pt(2.0, 0.0), Pt(2.0, 2.5)) to false)
        tocar(A, Pt(2.0, 1.2)); assertTrue(A.estadoUi().puedeAlargar)
        A.alargar(); png(A, "alargar")
        val d = A.shapes.first { !it.closed }
        assertEquals(setOf("(2.00,0.00)", "(2.00,4.00)"), d.pts.map { f(it) }.toSet())
        // el muro de abajo queda partido en la T
        assertTrue(A.shapes.first { it.closed }.pts.any { f(it) == "(2.00,4.00)" }, txt(A))
        // ya no hay puntas sueltas que alargar
        tocar(A, Pt(2.0, 1.2)); assertEquals(false, A.estadoUi().puedeAlargar)
        A.deshacer(); assertEquals("(2.00,2.50)", f(A.shapes.first { !it.closed }.pts.last()))
    }

    @Test fun redondearUnaEsquina() {
        for (th in listOf(0.0, .15)) {
            val A = plano(th, listOf(Pt(0.0, 0.0), Pt(4.0, 0.0), Pt(4.0, 3.0)) to false)
            tocar(A, Pt(2.0, 0.0)); tocar(A, Pt(4.0, 0.0))
            assertEquals(1, A.selPunto); assertTrue(A.estadoUi().puedeRedondear)
            A.pedirRadio(); teclear(A, "1"); png(A, "redondear-$th")
            val s = A.shapes[0]
            assertEquals(listOf("(0.00,0.00)", "(3.00,0.00)", "(4.00,1.00)", "(4.00,3.00)"), s.pts.map { f(it) })
            val k = arcInfo(s.pts[1], s.pts[2], s.bulge[1])
            assertEquals(1.0, k.R, 1e-9); assertEquals(3.0, k.C.x, 1e-9); assertEquals(1.0, k.C.y, 1e-9)
            assertEquals(0.0, s.bulge[0]); assertEquals(0.0, s.bulge[2])
        }
        // un radio que no cabe avisa y no cambia nada
        val A = plano(.15, listOf(Pt(0.0, 0.0), Pt(1.0, 0.0), Pt(1.0, 3.0)) to false)
        tocar(A, Pt(.5, 0.0)); tocar(A, Pt(1.0, 0.0)); A.pedirRadio(); A.key("5")
        assertTrue(A.teclado()!!.aviso!!.startsWith("No cabe"), A.teclado()!!.aviso)
        assertEquals(3, A.shapes[0].pts.size)
    }

    @Test fun redondearEsquinaDeCuarto() {
        val A = plano(.15, cuarto)
        tocar(A, Pt(2.5, 0.0)); tocar(A, Pt(0.0, 0.0)); assertEquals(0, A.selPunto)
        A.pedirRadio(); teclear(A, "0.5"); png(A, "redondear-cuarto")
        val s = A.shapes[0]; assertTrue(s.closed); assertEquals(5, s.pts.size)
        assertEquals(1, s.bulge.count { it != 0.0 })
        val i = s.bulge.indexOfFirst { it != 0.0 }
        val k = arcInfo(s.pts[i], s.pts[(i + 1) % 5], s.bulge[i]); assertEquals(.5, k.R, 1e-9)
        assertEquals(.5, k.C.x, 1e-9); assertEquals(.5, k.C.y, 1e-9)
    }

    @Test fun unirEnEsquina() {
        for (th in listOf(0.0, .15)) {
            // dos muros que no llegan a tocarse, y otros dos que se pasan
            for ((a, b) in listOf(
                (listOf(Pt(0.0, 0.0), Pt(3.6, 0.0)) to listOf(Pt(4.0, 0.4), Pt(4.0, 3.0))),
                (listOf(Pt(0.0, 0.0), Pt(3.6, 0.0)) to listOf(Pt(4.0, 3.0), Pt(4.0, 0.5))))) {
                val A = plano(th, a to false, b to false)
                tocar(A, Pt(1.5, 0.0)); tocar(A, Pt(3.6, 0.0))
                assertTrue(A.estadoUi().puedeEsquina, txt(A))
                A.unirEsquina(); png(A, "esquina-$th")
                assertEquals(1, A.shapes.size, txt(A))
                assertEquals(setOf("(0.00,0.00)", "(4.00,0.00)", "(4.00,3.00)"), A.shapes[0].pts.map { f(it) }.toSet())
            }
        }
    }

    @Test fun diagonalPoneEnEscuadra() {
        // un cuarto de 5 × 4 dibujado chueco (rombo): con la diagonal √41 queda a escuadra
        val g = Math.toRadians(80.0)
        val A = plano(.15, listOf(Pt(0.0, 0.0), Pt(5.0, 0.0), Pt(5.0 + 4 * Math.cos(g), 4 * Math.sin(g)), Pt(4 * Math.cos(g), 4 * Math.sin(g))) to true)
        tocar(A, Pt(2.5, 0.0)); tocar(A, Pt(0.0, 0.0)); assertEquals(0, A.selPunto); assertTrue(A.estadoUi().puedeDiagonal)
        A.pedirDiagonal(); teclear(A, Js.toFixed(Math.sqrt(41.0), 4)); png(A, "diagonal")
        val P = A.shapes[0].pts
        assertEquals("(0.00,0.00)", f(P[0])); assertEquals("(5.00,0.00)", f(P[1]))
        assertEquals("(5.00,4.00)", f(P[2])); assertEquals("(0.00,4.00)", f(P[3]))
        // una diagonal imposible avisa
        A.pedirDiagonal(); A.key("2"); A.key("0")
        assertTrue(A.teclado()!!.aviso!!.startsWith("No cierra"), A.teclado()!!.aviso)
    }
}
