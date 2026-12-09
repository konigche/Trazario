package trazario.core

import org.junit.jupiter.api.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 2.6 recorte con la goma (como TRIM de AutoCAD): si el gesto empieza en una punta que se pasa de otro trazo, solo se
 * quitan puntas que se pasan, nunca el muro que cruzan. Escribe PNG en /tmp/recorte para revisarlos a ojo.
 */
class RecorteTest {
    private fun plano(th: Double, vararg trazos: Pair<List<Pt>, Boolean>): Plano {
        val A = Plano(rnd = mulberry32(1)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf()
        A.curTh = th
        for ((p, cerrado) in trazos) {
            val r = Reconocido(p.toMutableList(), MutableList(if (cerrado) p.size else p.size - 1) { 0.0 }, cerrado)
            A.soltar(r); A.computeAtt()
        }
        A.fit(); return A
    }
    /** Pasa la goma por los puntos (en metros), con un punto cada 3 px como el lápiz. */
    private fun goma(A: Plano, vararg w: Pt) {
        A.tool = "erase"; val s = w.map { A.toS(it) }
        A.down(1, s[0].x, s[0].y, "pen")
        for (k in 1 until s.size) { val a = s[k - 1]; val b = s[k]; val n = (D(a, b) / 3).toInt().coerceAtLeast(1)
            for (i in 1..n) A.move(1, a.x + (b.x - a.x) * i / n, a.y + (b.y - a.y) * i / n) }
        A.up(1)
    }
    private fun txt(A: Plano) = A.shapes.joinToString(" | ") { (if (it.closed) "C " else "A ") + it.pts.joinToString(" ") { p -> "(${"%.2f".format(p.x)},${"%.2f".format(p.y)})" } }
    private fun png(A: Plano, n: String) { File("/tmp/recorte").mkdirs(); val l = LienzoJava2D(1100, 820, 1.0); A.pintar(l)
        javax.imageio.ImageIO.write(l.img, "png", File("/tmp/recorte/$n.png")); println("RECORTE $n: ${txt(A)}") }

    private val cuarto = listOf(Pt(0.0, 0.0), Pt(5.0, 0.0), Pt(5.0, 4.0), Pt(0.0, 4.0)) to true
    private val divisorPasado = listOf(Pt(2.0, 0.0), Pt(2.0, 4.6)) to false
    private val esperado = "C (0.00,0.00) (2.00,0.00) (5.00,0.00) (5.00,4.00) (2.00,4.00) (0.00,4.00) | A (2.00,0.00) (2.00,4.00)"

    @Test fun laPuntaSeVaYElMuroSeQueda() {
        for (th in listOf(0.0, .15)) {
            val t = if (th == 0.0) "linea" else "muro"
            // cruzando la punta, a lo largo hasta el muro, a lo largo pasando el muro y con un garabato
            val gestos = listOf(
                "cruzando" to arrayOf(Pt(1.8, 4.3), Pt(2.2, 4.3)),
                "a-lo-largo" to arrayOf(Pt(2.0, 4.6), Pt(2.0, 4.02)),
                "pasando-el-muro" to arrayOf(Pt(2.05, 4.6), Pt(2.05, 3.7)),
                "garabato" to arrayOf(Pt(1.85, 4.45), Pt(2.15, 4.35), Pt(1.85, 4.25), Pt(2.15, 4.15)),
            )
            for ((n, g) in gestos) {
                val A = plano(th, cuarto, divisorPasado)
                goma(A, *g); png(A, "$t-$n")
                assertEquals(esperado, txt(A), "$t $n")
                assertEquals(1, A.recortesGesto, "$t $n")
            }
        }
    }

    @Test fun laLRecortadaQuedaComoEsquina() {
        for (th in listOf(0.0, .15)) {
            val A = plano(th, listOf(Pt(0.0, 0.0), Pt(4.5, 0.0)) to false, listOf(Pt(4.0, -0.5), Pt(4.0, 3.0)) to false)
            goma(A, Pt(4.3, -0.2), Pt(4.3, 0.2)); goma(A, Pt(3.8, -0.3), Pt(4.2, -0.3))
            png(A, "L-$th")
            assertEquals(1, A.shapes.size, "una sola forma: ${txt(A)}")
            val P = A.shapes[0].pts.map { "(${"%.2f".format(it.x)},${"%.2f".format(it.y)})" }.toSet()
            assertEquals(setOf("(0.00,0.00)", "(4.00,0.00)", "(4.00,3.00)"), P)
        }
    }

    @Test fun lasDosPuntasDeUnaCruzEnUnSoloGesto() {
        // una línea que cruza el muro de arriba y se pasa de los dos lados... y una que cruza el cuarto entero
        val A = plano(.15, cuarto, listOf(Pt(-0.6, 2.0), Pt(5.6, 2.0)) to false)
        goma(A, Pt(-0.5, 1.8), Pt(-0.3, 2.2))
        goma(A, Pt(5.3, 1.8), Pt(5.5, 2.2))
        png(A, "cruza-el-cuarto")
        val linea = A.shapes.first { !it.closed }
        assertTrue(linea.pts.all { it.x >= -1e-6 && it.x <= 5 + 1e-6 }, txt(A))
        assertTrue(A.shapes.any { it.closed && it.pts.size >= 4 }, "el cuarto sigue cerrado: ${txt(A)}")
    }

    @Test fun borrarPorPartesSigueIgual() {
        // tocar un muro (no una punta) sigue quitando ese pedazo, como antes
        val A = plano(.15, cuarto, divisorPasado)
        goma(A, Pt(1.0, 4.3), Pt(1.0, 3.7))
        png(A, "por-partes")
        assertEquals(0, A.recortesGesto)
        assertTrue(A.shapes.none { it.closed }, "el pedazo de muro se borró: ${txt(A)}")
    }
}
