package trazario.core

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** 2.17: corte y fachada desde la planta. */
class ProyeccionTest {
    private fun casa(): Plano {
        val A = Plano(rnd = mulberry32(3)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = .15
        val s = A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(10.0, 0.0), Pt(10.0, 8.0), Pt(0.0, 8.0)), MutableList(4) { 0.0 }, true))
        // puerta en la fachada de abajo (lado 2 va de (10,8) a (0,8)), ventana arriba, divisorio con puerta
        s.vanos.add(Vano(2, 7.0, .9, "puerta")); s.vanos.add(Vano(0, 3.0, 1.5, "ventana", alfeizar = 1.0, dintel = 2.1))
        val d = A.soltar(Reconocido(mutableListOf(Pt(6.0, 0.0), Pt(6.0, 8.0)), mutableListOf(0.0), false))
        d.vanos.add(Vano(0, 4.0, .8, "puerta"))
        A.computeAtt(); A.changed(); A.fit()
        return A
    }
    private fun png(r: Proyeccion.Resultado, clase: String, n: String): Plano {
        val B = Plano(rnd = mulberry32(3)); B.arrancar(1100.0, 820.0); B.clase = clase; B.shapes = r.shapes; B.elems = r.elems; B.nextId = r.nextId; B.computeAtt(); B.fit(); B.render()
        val l = LienzoJava2D(1100, 820, 1.0); B.pintar(l); java.io.File("/tmp/vn").mkdirs(); javax.imageio.ImageIO.write(l.img, "png", java.io.File("/tmp/vn/$n.png"))
        return B
    }

    @Test fun corteCruzaMurosYPuertas() {
        val A = casa()
        // corte vertical por x = 3 (pasa por la ventana de arriba) mirando a la derecha... y otro por la puerta del divisorio
        val c = Elemento(1, "corte", 3.0, -1.0, 3.0, 9.0, texto = "A")
        val r = assertNotNull(Proyeccion.corte(A.shapes, c))
        val gruesos = r.shapes.filter { s -> s.ths.any { it > 0 } }
        // muro de arriba partido por la ventana (abajo y arriba), muro de abajo entero, y la losa
        assertEquals(5, gruesos.size, "muros cortados, losa y firme: ${gruesos.map { it.pts }}")
        assertTrue(r.elems.any { it.tipo == "terreno" }); assertTrue(r.elems.count { it.tipo == "nivelz" } >= 2)
        val B = png(r, "corte", "corte-A")
        assertTrue(B.locales().isEmpty())
        // horizontal por y = 4: cruza los dos muros de afuera y el divisorio justo en su puerta
        val c2 = Elemento(2, "corte", -1.0, 4.0, 11.0, 4.0, texto = "B")
        val r2 = assertNotNull(Proyeccion.corte(A.shapes, c2)); png(r2, "corte", "corte-B")
        val g2 = r2.shapes.filter { s -> s.ths.any { it > 0 } }
        assertEquals(5, g2.size, "dos muros, el divisorio sobre su puerta, la losa y el firme")
    }

    @Test fun fachadasDesdeLosCuatroLados() {
        val A = casa()
        for (v in Proyeccion.VISTAS.keys) { val r = assertNotNull(Proyeccion.fachada(A.shapes, v)); png(r, "alzado", "fachada-$v")
            assertTrue(r.shapes.size >= 3, "$v: contorno") }
        // la principal (desde abajo) ve la puerta: un vano abierto de 0 a 2.10
        val r = Proyeccion.fachada(A.shapes, "principal")!!
        assertTrue(r.shapes.any { s -> !s.closed && s.pts.size == 4 && s.pts.any { Js.abs(it.y + 2.1) < 1e-6 } }, "la puerta")
        // la posterior (desde arriba) ve la ventana: rectángulo cerrado de 1.00 a 2.10
        val p = Proyeccion.fachada(A.shapes, "posterior")!!
        assertTrue(p.shapes.any { s -> s.closed && s.pts.any { Js.abs(it.y + 1.0) < 1e-6 } && s.pts.any { Js.abs(it.y + 2.1) < 1e-6 } }, "la ventana")
        assertEquals("posterior", Proyeccion.vistaDeNombre("Fachada posterior")); assertEquals("derecha", Proyeccion.vistaDeNombre("Fachada lateral derecha"))
    }
}
