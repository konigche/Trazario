package trazario.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import kotlin.test.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** 2.21: muebles y escaleras en cortes y fachadas; cortes y fachadas conectados a la planta. */
class Version221Test {
    private fun casa(): Plano {
        val A = Plano(rnd = mulberry32(3)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = .15
        val s = A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(9.0, 0.0), Pt(9.0, 6.0), Pt(0.0, 6.0)), MutableList(4) { 0.0 }, true))
        s.vanos.add(Vano(0, 2.0, 1.5, "ventana", alfeizar = 1.0, dintel = 2.1)); s.vanos.add(Vano(2, 6.5, .9, "puerta"))
        A.soltar(Reconocido(mutableListOf(Pt(6.0, 0.0), Pt(6.0, 6.0)), mutableListOf(0.0), false)).vanos.add(Vano(0, 4.6, .9, "puerta"))
        A.elems.addAll(listOf(
            Elemento(10, "mueble", 2.0, 5.5, rot = 180.0, clave = "sofa3", ancho = 2.1, fondo = .9),
            Elemento(11, "mueble", 3.0, 2.6, clave = "mesa4", ancho = 1.2, fondo = .8),
            Elemento(12, "mueble", 2.2, 2.6, rot = 90.0, clave = "silla_com", ancho = .45, fondo = .5),
            Elemento(13, "mueble", 5.5, .5, clave = "refri_m", ancho = .8, fondo = .75),
            Elemento(14, "mueble", .7, .5, clave = "cama_ind", ancho = 1.0, fondo = 1.9),
            Elemento(15, "mueble", 7.0, 3.3, clave = "esc_recta", ancho = 1.0, fondo = 3.92),
            Elemento(16, "mueble", 4.8, 3.8, clave = "arbol"),
            Elemento(20, "corte", -1.0, 3.0, 10.0, 3.0, texto = "A"),
        ))
        A.computeAtt(); A.changed(); A.fit()
        return A
    }
    private fun png(r: Proyeccion.Resultado, clase: String, n: String) {
        val B = Plano(rnd = mulberry32(3)); B.arrancar(1100.0, 820.0); B.clase = clase; B.shapes = r.shapes; B.elems = r.elems; B.nextId = r.nextId; B.computeAtt(); B.fit(); B.render()
        val l = LienzoJava2D(1100, 820, 1.0); B.pintar(l); java.io.File("/tmp/v221").mkdirs(); javax.imageio.ImageIO.write(l.img, "png", java.io.File("/tmp/v221/$n.png"))
    }
    /** Alturas de lo visto de los muebles. */
    private fun alturas(r: Proyeccion.Resultado) = alturasE(r.elems)
    private fun alturasE(E: List<Elemento>) = E.filter { it.clave == Volumenes.VISTA }.flatMap { e -> Muebles.trazos(e).flatMap { t -> (t as Simbolos.L).p.map { Js.round(-(it.y + e.y) * 100) / 100 } } }.toSet()

    @Test fun corteConMuebles() {
        val A = casa(); val c = A.elems.first { it.tipo == "corte" }
        val sin = assertNotNull(Proyeccion.corte(A.shapes, c)); val con = assertNotNull(Proyeccion.corte(A.shapes, c, A.elems))
        png(con, "corte", "corte-muebles"); png(assertNotNull(Proyeccion.corte(A.shapes, c.copy(rot = 180.0), A.elems)), "corte", "corte-muebles-otro-lado")
        println("corte: ${sin.shapes.size} líneas sin muebles, ${con.shapes.size} con muebles; alturas ${alturas(con).sorted()}")
        assertTrue(con.elems.count { it.clave == Volumenes.VISTA } >= 2 && sin.elems.none { it.clave == Volumenes.VISTA })
        val otro = assertNotNull(Proyeccion.corte(A.shapes, c.copy(rot = 180.0), A.elems))
        val h = alturas(con) + alturas(otro)
        assertTrue(.76 in h && .72 in h, "la mesa: cubierta a .76")
        assertTrue(1.8 in h, "el refrigerador")
        assertTrue(h.any { it > 2.0 && it < 2.62 }, "los peldaños altos de la escalera")
    }

    @Test fun fachadaConMuebles() {
        val A = casa(); A.elems.add(Elemento(30, "mueble", 4.0, 8.0, clave = "auto", ancho = 1.8, fondo = 4.5, rot = 90.0))
        val r = assertNotNull(Proyeccion.fachada(A.shapes, "principal", A.elems)); png(r, "alzado", "fachada-auto")
        val h = alturas(r); println("fachada: alturas ${h.sorted()}")
        assertTrue(1.45 in h, "el auto se ve delante de la fachada")
        assertFalse(.76 in h, "la mesa de adentro no se ve")
    }

    @Test fun enVivo() {
        val A = casa(); A.elems.replaceAll { if (it.tipo == "corte") it.copy(rot = 180.0) else it }
        val h = Formato.Hoja("c", "Corte A-A′", clase = "corte", origen = "p", fuente = Proyeccion.fuenteDe("Corte A-A′", "corte"))
        assertEquals("corte:A", h.fuente)
        assertTrue(Proyeccion.sincronizar(h, A.shapes, A.elems)); val n1 = h.shapes.size; assertEquals(n1, h.auto.size)
        // lo que dibuja la persona encima
        h.shapes.add(Forma(h.nextId, false, mutableListOf(Pt(0.0, -3.0), Pt(2.0, -3.0)), mutableListOf(0.0), mutableListOf(0.0), mutableListOf(false), .3)); val mia = h.nextId; h.nextId++
        h.elems.add(Elemento(5000, "nota", 1.0, -1.0, texto = "Plafón"))
        assertFalse(Proyeccion.sincronizar(h, A.shapes, A.elems), "sin cambios en la planta no se rehace")
        // una nota en la planta no cambia el corte
        A.elems.add(Elemento(40, "nota", 1.0, 1.0, texto = "x")); assertFalse(Proyeccion.sincronizar(h, A.shapes, A.elems))
        // quitar el refri de la planta: el corte se rehace y lo mío se queda
        A.elems.removeAll { it.clave == "refri_m" }
        assertTrue(1.8 in alturasE(h.elems))
        assertTrue(Proyeccion.sincronizar(h, A.shapes, A.elems)); assertFalse(1.8 in alturasE(h.elems), "ya no hay refri")
        assertTrue(h.shapes.any { it.id == mia } && h.elems.any { it.texto == "Plafón" }, "lo dibujado encima se queda")
        assertEquals(h.shapes.size - 1, h.auto.size); assertEquals(h.elems.size - 1, h.autoElems.size); assertEquals(h.shapes.map { it.id }.toSet().size, h.shapes.size, "ids sin repetir")
        // mover un muro también
        A.shapes[1].pts[0] = Pt(5.0, 0.0); A.shapes[1].pts[1] = Pt(5.0, 6.0)
        assertTrue(Proyeccion.sincronizar(h, A.shapes, A.elems))
        // se guarda y se lee
        val h2 = Formato.leerHoja(Formato.hojaJson(h), "c")
        assertEquals("p", h2.origen); assertEquals("corte:A", h2.fuente); assertEquals(h.elems, h2.elems, "lo visto de los muebles se guarda y se lee"); assertEquals(h.auto, h2.auto); assertEquals(h.firma, h2.firma)
        assertFalse(Proyeccion.sincronizar(h2, A.shapes, A.elems))
        // hoja vieja (sin origen): no se toca
        val vieja = Formato.leerHoja(Formato.hojaJson(Formato.Hoja("v", "Corte B-B′", clase = "corte")), "v")
        assertEquals(null, vieja.origen); assertFalse(Proyeccion.sincronizar(vieja, A.shapes, A.elems))
    }
}
