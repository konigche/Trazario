package trazario.core
import org.junit.jupiter.api.Test

/** Polígonos separados pintados por zonas (M13): igual que el pintado completo. */
class AreasParcialTest {
    private fun trazo(A: Plano, pts: List<Pt>) { val s = pts.map { A.toS(it) }; A.down(1, s[0].x, s[0].y, "pen", 0, .5)
        for (i in 1 until s.size) { val a = s[i - 1]; val b = s[i]; for (k in 1..25) { val t = k / 25.0; A.move(1, a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, .5) } }; A.up(1) }
    private fun rect(x: Double, y: Double, w: Double, h: Double) = listOf(Pt(x, y), Pt(x + w, y), Pt(x + w, y + h), Pt(x, y + h), Pt(x + .02, y + .03))
    @Test fun parcial() {
        for (th in listOf(0.0, .15)) {
            val L = LienzoJava2D(1100, 820, 1.0)
            val A = Plano(rnd = mulberry32(1)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = th; A.pinturaParcial = true; A.lienzo = L
            A.view = Vista(100.0, 100.0, 40.0); A.render()
            val R = listOf(rect(0.0, 0.0, 4.0, 3.0), rect(6.0, 0.0, 3.0, 3.0), rect(0.0, 5.0, 5.0, 4.0), rect(5.0, 5.0, 4.0, 4.0), rect(10.0, 1.0, 3.0, 6.0))
            for ((k, r) in R.withIndex()) {
                trazo(A, r)
                val B = LienzoJava2D(1100, 820, 1.0); A.pintar(B)
                var dif = 0; for (y in 0 until 820) for (x in 0 until 1100) if (Math.abs((L.img.getRGB(x, y) and 0xff) - (B.img.getRGB(x, y) and 0xff)) > 96) dif++
                println("PARC th=$th paso $k parcial=${A.ultimoParcial} locales=${A.locales().size} dif=$dif")
                org.junit.jupiter.api.Assertions.assertEquals(0, dif, "th=$th paso $k")
            }
        }
    }
}
/** Rafael (2026-12-09): al alejar el plano, los cuartos chicos perdían el área. Ahora sale si cabe en el cuarto. */
class AreasVisiblesTest {
    private fun trazo(A: Plano, pts: List<Pt>) { val s = pts.map { A.toS(it) }; A.down(1, s[0].x, s[0].y, "pen", 0, .5)
        for (i in 1 until s.size) { val a = s[i - 1]; val b = s[i]; for (k in 1..25) { val t = k / 25.0; A.move(1, a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, .5) } }; A.up(1) }
    @Test fun etiquetas() {
        val A = Plano(rnd = mulberry32(1)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = .15
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(12.0, 0.0), Pt(12.0, 9.0), Pt(0.0, 9.0)), MutableList(4) { 0.0 }, true)); A.computeAtt(); A.fit()
        trazo(A, listOf(Pt(.01, 4.0), Pt(11.99, 4.0))); trazo(A, listOf(Pt(4.0, .01), Pt(4.0, 8.99))); trazo(A, listOf(Pt(8.0, .01), Pt(8.0, 8.99)))
        trazo(A, listOf(Pt(8.01, 6.5), Pt(11.99, 6.5))); trazo(A, listOf(Pt(.01, 6.5), Pt(3.99, 6.5))); trazo(A, listOf(Pt(6.0, 4.01), Pt(6.0, 8.99)))
        for (z in listOf(80.0, 60.0, 40.0, 25.0)) { A.view.z = z
            val g = Grabador(); A.pintar(g); val n = g.ops.count { it[0] == "fillText" && (it[1] as String).endsWith("m²") }
            org.junit.jupiter.api.Assertions.assertEquals(A.locales().size, n, "z=$z") }
    }
}
