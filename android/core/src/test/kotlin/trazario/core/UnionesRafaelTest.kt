package trazario.core
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertTrue
/** Dibujo de Rafael (2026-12-09): cuarto chueco con un divisorio y una línea que lo cruza; las uniones deben aguantar ediciones. */
class UnionesRafaelTest {
    private fun trazo(A: Plano, pts: List<Pt>) {
        val s = pts.map { A.toS(it) }
        A.down(1, s[0].x, s[0].y, "pen", 0, .5)
        for (i in 1 until s.size) { val a = s[i - 1]; val b = s[i]; for (k in 1..25) { val t = k / 25.0; A.move(1, a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, .5) } }
        A.up(1)
    }
    private fun sueltos(A: Plano): String {
        val r = ArrayList<String>()
        for (s in A.shapes) { if (s.closed) continue
            for (end in 0..1) { val E = if (end == 0) s.pts[0] else s.pts[s.pts.size - 1]
                var best = 1e9; for (h in A.shapes) { if (h === s) continue; for (j in 0 until segN(h)) best = minOf(best, nearOnSeg(h, j, E).d) }
                r.add("id${s.id}.$end=${"%.3f".format(best)}${if (s.att.any { it.end == end }) "" else "(sin unión)"}") } }
        return r.joinToString(" ")
    }
    @Test fun unionesAguantanEdiciones() {
        fun m(x: Double, y: Double) = Pt((x - 288) / 150.6, (y - 1167) / 150.6)
        for (th in listOf(0.0, .15)) for (lado in 0..3) for (campo in listOf("len", "ang")) {
            val A = Plano(rnd = mulberry32(1)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = th
            A.soltar(Reconocido(mutableListOf(m(288.0, 1167.0), m(1057.0, 1141.0), m(1050.0, 1577.0), m(300.0, 1609.0)), MutableList(4) { 0.0 }, true)); A.computeAtt(); A.fit()
            val V = listOf(m(663.0, 1150.0), m(670.0, 1360.0), m(678.0, 1590.0)); val H = listOf(m(289.0, 1383.0), m(665.0, 1366.0), m(1050.0, 1355.0))
            trazo(A, V); trazo(A, H)
            val antes = sueltos(A); assertTrue(!antes.contains("sin unión") && antes.split(" ").all { it.substringAfter("=").toDouble() < 1e-3 }, antes)
            A.openPad(4, lado); if (campo == "ang") { A.elegirCampo("ang"); for (k in listOf("9", "0")) A.key(k) } else for (k in listOf("3", ".", "5")) A.key(k)
            A.key("ok"); if (A.ed != null) A.closePad(true)
            val despues = sueltos(A)
            assertTrue(!despues.contains("sin unión") && despues.split(" ").all { it.substringAfter("=").toDouble() < 1e-3 }, "th=$th lado=$lado $campo: $despues")
        }
    }
}
