package trazario.core

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 2.14: goma que borra todo su camino, modos de la goma y corrección en 0 % = a mano alzada. */
class Version214Test {
    private fun plano(): Plano { val A = Plano(rnd = mulberry32(3)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = .15; return A }

    @Test fun gomaRapidaNoSaltaLaLinea() {
        val A = plano()
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(4.0, 0.0)), mutableListOf(0.0), false)); A.computeAtt(); A.fit()
        val antes = A.shapes.size; A.tool = "erase"
        // un trazo de goma rápido: solo 2 muestras, una 60 px arriba y otra 60 px abajo de la línea
        val a = A.toS(Pt(2.0, 0.0)); A.down(1, a.x, a.y - 60, "pen"); A.move(1, a.x, a.y + 60, .5); A.up(1)
        assertTrue(A.shapes.size != antes || A.shapes.sumOf { it.pts.size } != 2, "la goma no borró: ${A.shapes.map { it.pts }}")
    }

    @Test fun gomaVaciaAvisa() {
        val A = plano()
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(4.0, 0.0)), mutableListOf(0.0), false)); A.computeAtt(); A.fit()
        var aviso: Pair<Int, Double>? = null; A.alGomaVacia = { n, d -> aviso = n to d }; A.tool = "erase"
        val a = A.toS(Pt(2.0, 0.0)); A.down(1, a.x, a.y - 80, "pen"); A.move(1, a.x + 40, a.y - 80, .5); A.up(1)
        val v = aviso; assertTrue(v != null && v.second > 60 && v.second < 100, "aviso $v")
    }

    @Test fun gomaTrazoCompleto() {
        val A = plano(); A.prefs.modoGoma = "completo"
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(4.0, 0.0)), mutableListOf(0.0), false))
        A.soltar(Reconocido(mutableListOf(Pt(2.0, -2.0), Pt(2.0, 2.0)), mutableListOf(0.0), false)); A.computeAtt(); A.fit()
        val n = A.shapes.size; A.tool = "erase"
        val a = A.toS(Pt(.5, 0.0)); A.down(1, a.x, a.y, "pen"); A.up(1)
        assertEquals(n - 1, A.shapes.size)
    }

    @Test fun prefsGomaSeLeenConDefecto() {
        assertEquals("partes", Formato.leerPrefs("{}").modoGoma)
        val p = Prefs(); p.modoGoma = "recortar"; assertEquals("recortar", Formato.leerPrefs(Formato.prefsJson(p)).modoGoma)
    }

    @Test fun ceroEsManoAlzada() {
        val v = Vista(0.0, 0.0, 100.0)
        // una línea con una curva suave, que con corrección se volvería recta o arco
        val m = (0..80).map { i -> val x = i * 5.0; Muestra(x + 50, 200 + 30 * Math.sin(i / 12.0) + (if (i % 2 == 0) .3 else -.3), .5) }
        val p = Prefs(); p.k = 0.0; p.orto = true
        val r = recognize(m, v, p, mejorado = true)!!
        assertTrue(r.pts.size > 6, "a mano alzada debe conservar la forma: ${r.pts.size} puntos")
        assertTrue(r.bulge.all { it == 0.0 })
        p.k = 50.0
        val c = recognize(m, v, p, mejorado = true)!!
        assertTrue(c.pts.size < r.pts.size, "con corrección debe simplificar más")
    }
}
