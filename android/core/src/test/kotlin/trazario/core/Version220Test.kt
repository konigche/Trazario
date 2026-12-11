package trazario.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** 2.20: formas chicas bien reconocidas y «Volver geometría» (formas parecidas al trazo). */
class Version220Test {
    private fun plano(formas: Boolean = true): Plano { val A = Plano(rnd = mulberry32(7)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = .15
        A.prefs = A.prefs.copy(formas = formas); return A }

    /** Dibuja con el lápiz un caso sintético, centrado en la pantalla. */
    private fun dibujar(A: Plano, c: FormasSinteticas.Caso) {
        val m = c.muestras; val ox = 550.0; val oy = 410.0
        A.down(1, m[0].x + ox, m[0].y + oy, "pen")
        for (k in 1 until m.size) A.move(1, m[k].x + ox, m[k].y + oy, .5)
        A.up(1)
    }

    @Test fun cuadroChicoSaleCuadro() {
        val r = mulberry32(31)
        var bien = 0; var antes = 0; val n = 12
        repeat(n) {
            val c = FormasSinteticas.caso(FormasSinteticas.Clase.CUADRADO, 45.0, r)
            val v = Vista(0.0, 0.0, 100.0)
            if (FormasSinteticas.clasificar(recognize(c.muestras, v, Prefs(), mejorado = true, formas = true)) == "cuadrilatero") bien++
            if (FormasSinteticas.clasificar(recognize(c.muestras, v, Prefs(), mejorado = true, formas = false)) == "cuadrilatero") antes++
        }
        println("cuadros de 45 px: con formas $bien/$n, sin formas $antes/$n")
        assertTrue(bien >= n - 1, "los cuadros chicos salen cuadro")
        assertTrue(bien > antes, "mejora contra lo de antes")
    }

    @Test fun volverGeometria() {
        val A = plano()
        dibujar(A, FormasSinteticas.caso(FormasSinteticas.Clase.CUADRADO, 90.0, mulberry32(3)))
        val s = A.shapes.last(); val id = s.id
        assertTrue(s.closed, "cerrado")
        A.selId = id
        val alt = A.alternativas()
        println("alternativas: " + alt.joinToString { "${it.clave} ${"%.3f".format(it.error)}" })
        assertTrue(alt.first().clave in listOf("cuadrado", "rectangulo"), "lo más parecido es un cuadro")
        assertTrue(alt.any { it.clave == "circulo" } && alt.any { it.clave == "triangulo" }, "ofrece círculo y triángulo")
        assertEquals("mano", alt.last().clave, "como lo dibujé, al final")
        // a círculo: misma forma (id), mismo grosor, solo arcos
        A.volverGeometria(alt.first { it.clave == "circulo" })
        val c = A.shapes.first { it.id == id }
        assertTrue(c.closed && c.bulge.all { Math.abs(it) > .1 }, "círculo hecho de arcos")
        assertEquals(.15, c.ths[0], 1e-9, "conserva el grosor")
        // y de regreso a cuadrado, con deshacer intacto
        A.selId = id
        A.volverGeometria(A.alternativas().first { it.clave == "cuadrado" })
        val q = A.shapes.first { it.id == id }
        assertEquals(4, q.pts.size); assertTrue(q.bulge.all { it == 0.0 })
        val l = (0 until 4).map { D(q.pts[it], q.pts[(it + 1) % 4]) }
        assertEquals(l[0], l[1], 1e-9, "cuadrado: lados iguales")
        A.deshacer(); assertTrue(A.shapes.first { it.id == id }.bulge.all { Math.abs(it) > .1 }, "deshacer regresa al círculo")
    }

    @Test fun lineaAbiertaOfreceRectaYArco() {
        val A = plano()
        // una curva abierta, como un arco hecho a mano
        A.down(1, 400.0, 500.0, "pen")
        for (k in 1..40) { val t = k / 40.0; A.move(1, 400 + 300 * t, 500 - 120 * Math.sin(Math.PI * t), .5) }
        A.up(1)
        A.selId = A.shapes.last().id
        val alt = A.alternativas().map { it.clave }
        println("abierta: $alt")
        assertTrue("recta" in alt && "arco" in alt && "mano" in alt)
    }
}
