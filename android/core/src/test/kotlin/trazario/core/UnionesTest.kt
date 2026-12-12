package trazario.core

import org.junit.jupiter.api.Test
import java.io.File

/** Escenarios de uniones de muros (T, cruz, T sobre un muro ya unido). Escribe PNG para revisarlos a ojo. */
class UnionesTest {
    private fun plano(vararg trazos: Pair<List<Pt>, Boolean>): Plano {
        val A = Plano(rnd = mulberry32(1)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf()
        A.curTh = .2
        for ((p, cerrado) in trazos) {
            val r = Reconocido(p.toMutableList(), MutableList(if (cerrado) p.size else p.size - 1) { 0.0 }, cerrado)
            A.soltar(r); A.computeAtt()
        }
        A.fit(); return A
    }
    private fun png(A: Plano, n: String) { val l = LienzoJava2D(1100, 820, 1.0); A.pintar(l); File("/tmp/uni").mkdirs(); javax.imageio.ImageIO.write(l.img, "png", File("/tmp/uni/$n.png"))
        println("UNI $n: " + A.shapes.joinToString(" | ") { "id${it.id} ${if (it.closed) "cerrado" else "abierto"} pts=${it.pts.map { p -> "(${"%.2f".format(p.x)},${"%.2f".format(p.y)})" }} att=${it.att}" }) }

    @Test fun escenarios() {
        val muro = listOf(Pt(0.0, 0.0), Pt(6.0, 0.0)) to false
        png(plano(muro, listOf(Pt(3.0, 0.0), Pt(3.0, 3.0)) to false), "1-T")
        png(plano(muro, listOf(Pt(3.0, 0.0), Pt(3.0, 3.0)) to false, listOf(Pt(3.0, -3.0), Pt(3.0, 0.0)) to false), "2-cruz-por-el-punto")
        png(plano(muro, listOf(Pt(3.0, 0.0), Pt(3.0, 3.0)) to false, listOf(Pt(0.5, 1.5), Pt(3.0, 1.5)) to false), "3-T-sobre-muro-unido")
        png(plano(muro, listOf(Pt(3.0, 0.0), Pt(3.0, 3.0)) to false, listOf(Pt(4.5, 0.0), Pt(4.5, 3.0)) to false), "4-dos-T")
        png(plano(muro, listOf(Pt(1.0, -2.0), Pt(1.0, 2.0)) to false), "5-cruza-sin-terminar")
        val cuarto = listOf(Pt(0.0, 0.0), Pt(5.0, 0.0), Pt(5.0, 4.0), Pt(0.0, 4.0)) to true
        png(plano(cuarto, listOf(Pt(2.0, 0.0), Pt(2.0, 4.0)) to false), "6-cuarto-muro-de-lado-a-lado")
        png(plano(cuarto, listOf(Pt(2.0, 0.0), Pt(2.0, 4.0)) to false, listOf(Pt(0.0, 2.0), Pt(2.0, 2.0)) to false), "7-cuarto-T-sobre-divisorio")
        png(plano(cuarto, listOf(Pt(2.0, 0.0), Pt(2.0, 4.0)) to false, listOf(Pt(0.0, 2.0), Pt(5.0, 2.0)) to false), "8-cuarto-cruz")
        png(plano(cuarto, listOf(Pt(5.0, 0.0), Pt(7.0, 0.0)) to false), "9-desde-esquina")
        png(plano(cuarto, listOf(Pt(2.0, -3.0), Pt(2.0, 0.0)) to false), "11-T-desde-afuera")
        png(plano(cuarto, listOf(Pt(2.0, 4.0), Pt(2.0, 2.0)) to false), "12-T-desde-adentro")
        png(plano(muro, listOf(Pt(3.0, 0.0), Pt(3.0, 3.0)) to false, listOf(Pt(3.0, 3.0), Pt(5.0, 3.0)) to false, listOf(Pt(3.0, 3.0), Pt(1.0, 3.0)) to false), "10-T-en-extremo-de-unido")
    }
}
