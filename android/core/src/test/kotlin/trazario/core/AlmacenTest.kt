package trazario.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Guardado: JSON, lector que repara (#23), libretas, historial (#12) y papelera. */
class AlmacenTest {
    @Test fun jsonIdaYVuelta() {
        val o = linkedMapOf("a" to 1.5, "b" to listOf(true, null, "x\"y\n"), "c" to linkedMapOf("d" to -0.25))
        val s = JsonMin.write(o)
        assertEquals(s, JsonMin.write(JsonMin.parse(s)))
        assertEquals("""{"a":1.5,"b":[true,null,"x\"y\n"],"c":{"d":-0.25}}""", s)
    }

    @Test fun leeLoQueGuardaLaWeb() {
        // formato de localStorage["trazo-levantamiento-v1"] sin refs ni cara
        val web = """{"shapes":[{"id":1,"closed":true,"ths":[0.15,0.15,0.15,0.15],"seed":7,"pts":[{"x":0,"y":0},{"x":6,"y":0},{"x":6,"y":4.2},{"x":0,"y":4.2}],"bulge":[0,-0.22,0,0],"fixed":[true,true,true,true],"att":[]},{"id":2,"closed":false,"th":0.1,"seed":23,"pts":[{"x":3.6,"y":0},{"x":3.6,"y":2.4}],"bulge":[0]}],"nextId":3}"""
        val h = Formato.leerHoja(web, "h1")
        assertEquals(2, h.shapes.size); assertEquals(3, h.nextId)
        assertEquals(listOf("c", "c", "c", "c"), h.shapes[0].refs)
        assertEquals(listOf(0.1), h.shapes[1].ths); assertEquals(listOf(false), h.shapes[1].fixed)
    }

    @Test fun reparaDatosCorruptos() {
        val malo = """{"shapes":[{"id":1,"closed":true,"pts":[{"x":0,"y":0},{"x":"a","y":1}],"bulge":[0]},
            {"id":5,"closed":true,"pts":[{"x":0,"y":0},{"x":1,"y":0},{"x":1,"y":1}],"bulge":[0,"x"],"ths":[0.1,9],"refs":["q"]},
            {"id":5,"closed":false,"pts":[{"x":0,"y":0},{"x":2,"y":0}],"bulge":[0,0,0],"ths":[]},
            "basura", null],"nextId":2}"""
        val h = Formato.leerHoja(malo, "h")
        assertEquals(2, h.shapes.size)
        val a = h.shapes[0]
        assertEquals(3, a.bulge.size); assertEquals(listOf(0.1, 2.0, 2.0), a.ths); assertEquals(listOf("c", "c", "c"), a.refs)
        val b = h.shapes[1]
        assertEquals(1, b.bulge.size); assertTrue(b.id != a.id)
        assertTrue(h.nextId > maxOf(a.id, b.id))
        // texto que no es JSON: hoja vacía, sin excepción
        assertEquals(0, Formato.leerHoja("{roto", "h").shapes.size)
    }

    @Test fun hojaConHistorial() {
        val pl = Plano(compat = false); pl.sample(); pl.commit(); pl.shapes.removeAt(0); pl.commit()
        val h = Formato.Hoja("h", "Planta baja", pl.shapes, pl.nextId, Vista(1.0, 2.0, 30.0), pl.undoS.toMutableList(), mutableListOf())
        val r = Formato.leerHoja(Formato.hojaJson(h), "h")
        assertEquals(pl.shapes, r.shapes); assertEquals(2, r.undo.size); assertEquals(pl.undoS[0], r.undo[0]); assertEquals(Vista(1.0, 2.0, 30.0), r.vista)
        assertEquals("Planta baja", r.nombre)
    }

    @Test fun libretasYPapelera() {
        val dir = Files.createTempDirectory("trazario").toFile()
        var t = 1_000_000_000_000L
        val L = Libretas(dir) { t }
        val l = L.crearLibreta("Casa Roma 42")
        assertEquals(1, l.hojas.size); assertEquals("Planta baja", l.hojas[0].nombre)
        t += 1000
        val h2 = L.crearHoja(l.id, "Planta alta")
        val hoja = L.cargarHoja(l.id, h2.id); val pl = Plano(); pl.sample(); hoja.shapes = pl.shapes; hoja.nextId = pl.nextId
        L.guardarHoja(l.id, hoja)
        assertEquals(3, L.cargarHoja(l.id, h2.id).shapes.size)
        L.renombrarHoja(l.id, h2.id, "Azotea \"norte\"")
        assertEquals(listOf("Planta baja", "Azotea \"norte\""), L.info(l.id)!!.hojas.map { it.nombre })
        val d = L.duplicarHoja(l.id, h2.id)
        assertEquals(listOf("Planta baja", "Azotea \"norte\"", "Azotea \"norte\" (copia)"), L.info(l.id)!!.hojas.map { it.nombre })
        assertEquals(3, L.cargarHoja(l.id, d.id).shapes.size)
        // borrar y restaurar una hoja
        L.borrarHoja(l.id, h2.id)
        assertEquals(2, L.info(l.id)!!.hojas.size)
        val p = L.papelera(); assertEquals(1, p.size); assertEquals("hoja", p[0].tipo)
        assertTrue(L.restaurar(p[0])); assertEquals(3, L.info(l.id)!!.hojas.size); assertEquals(0, L.papelera().size)
        // borrar la libreta completa, restaurarla y que la papelera se vacíe a los 30 días
        L.borrarLibreta(l.id); assertEquals(0, L.libretas().size)
        assertTrue(L.restaurar(L.papelera()[0])); assertEquals(1, L.libretas().size)
        L.borrarLibreta(L.libretas()[0].id); t += 31L * 24 * 3600 * 1000; L.limpiarPapelera()
        assertEquals(0, L.papelera().size)
        // duplicar libreta
        val l2 = L.crearLibreta("Obra"); val c = L.duplicarLibreta(l2.id)
        assertNotNull(c); assertEquals("Obra (copia)", c.nombre)
        // sin archivos temporales colgando
        assertTrue(dir.walk().none { it.name.endsWith(".tmp") })
        // preferencias
        L.guardarPrefs(Prefs(k = 35.0, ajuste = "e", tinta = "basica")); val pr = L.prefs()
        assertEquals(35.0, pr.k); assertEquals("e", pr.ajuste); assertEquals("basica", pr.tinta)
        dir.deleteRecursively()
    }

    @Test fun svgDeLosIconos() {
        val ops = Svg.parse("M4 20l1.2-4.6L15.6 5a2 2 0 0 1 2.8 0l.6.6z")
        assertEquals(Svg.Op.M(4.0, 20.0), ops[0])
        val l = ops[1] as Svg.Op.L; assertEquals(5.2, l.x, 1e-9); assertEquals(15.4, l.y, 1e-9)
        val fin = ops.filterIsInstance<Svg.Op.C>().last(); assertEquals(18.4, fin.x, 1e-9); assertEquals(5.0, fin.y, 1e-9)
        assertTrue(ops.last() == Svg.Op.Z)
        val h = Svg.parse("M4 7h9M17 7h3"); assertEquals(Svg.Op.L(13.0, 7.0), h[1]); assertEquals(Svg.Op.L(20.0, 7.0), h[3])
    }
}
