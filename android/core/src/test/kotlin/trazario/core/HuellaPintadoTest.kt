package trazario.core

import org.junit.jupiter.api.Test
import java.security.MessageDigest

/**
 * 2.6: huella exacta de lo que pinta el núcleo (todas las operaciones de dibujo) en varias escenas y zooms. Sirve para
 * optimizar sin cambiar ni un píxel: la huella debe ser la misma antes y después. Solo informa.
 */
class HuellaPintadoTest {
    private fun plano(th: Double, vararg trazos: Pair<List<Pt>, List<Double>?>): Plano {
        val A = Plano(rnd = mulberry32(1)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = th
        for ((p, bu) in trazos) { val cerrado = bu != null && bu.size == p.size
            A.soltar(Reconocido(p.toMutableList(), (bu ?: List(p.size - 1) { 0.0 }).toMutableList(), cerrado)); A.computeAtt() }
        A.fit(); return A
    }
    private fun huella(A: Plano): String {
        val g = Grabador(); A.pintar(g)
        val md = MessageDigest.getInstance("SHA-256"); for (o in g.ops) md.update(o.toString().toByteArray())
        return md.digest().take(6).joinToString("") { "%02x".format(it) } + " ops=${g.ops.size} cotas=${A.labels.size}"
    }
    @Test fun huellas() {
        val cuarto = listOf(Pt(0.0, 0.0), Pt(12.0, 0.0), Pt(12.0, 9.0), Pt(0.0, 9.0)) to List(4) { 0.0 }
        val escenas = listOf(
            "casa" to plano(.15, cuarto, listOf(Pt(0.0, 4.0), Pt(12.0, 4.0)) to null, listOf(Pt(4.0, 0.0), Pt(4.0, 9.0)) to null,
                listOf(Pt(8.0, 0.0), Pt(8.0, 9.0)) to null, listOf(Pt(8.0, 6.5), Pt(12.0, 6.5)) to null, listOf(Pt(0.0, 6.5), Pt(4.0, 6.5)) to null,
                listOf(Pt(6.0, 4.0), Pt(6.0, 9.0)) to null),
            "curva" to plano(.12, listOf(Pt(0.0, 0.0), Pt(6.0, 0.0), Pt(6.0, 4.0), Pt(0.0, 4.0)) to listOf(0.0, -0.4, 0.0, 0.0), listOf(Pt(3.0, 0.0), Pt(3.0, 4.0)) to null),
            "lineas" to plano(0.0, listOf(Pt(0.0, 0.0), Pt(3.0, 0.0), Pt(3.0, 2.0), Pt(0.0, 2.0)) to List(4) { 0.0 }, listOf(Pt(1.0, -1.0), Pt(1.0, 3.0)) to null,
                listOf(Pt(-1.0, 1.0), Pt(4.0, 1.0)) to null),
        )
        for ((n, A) in escenas) for (z in listOf(1.0, 0.45, 2.2)) {
            val v = A.view.copy(); A.view.z = v.z * z; A.view.x = 550 - (550 - v.x) * z; A.view.y = 410 - (410 - v.y) * z
            println("HUELLA $n z×$z: ${huella(A)}"); A.view.x = v.x; A.view.y = v.y; A.view.z = v.z
        }
    }
}
