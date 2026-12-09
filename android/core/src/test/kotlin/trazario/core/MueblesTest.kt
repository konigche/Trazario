package trazario.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MueblesTest {
    private fun cuarto(): Plano {
        val A = Plano(rnd = mulberry32(7)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = .15
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(5.0, 0.0), Pt(5.0, 4.0), Pt(0.0, 4.0)), MutableList(4) { 0.0 }, true))
        A.computeAtt(); A.fit(); A.shapes[0].nombre = "Recámara"; A.render(); return A
    }
    private fun tocar(A: Plano, w: Pt) { val p = A.toS(w); A.down(1, p.x, p.y, "pen"); A.up(1) }

    @Test fun camaSePegaAlMuroYSeMide() {
        val A = cuarto()
        A.selId = A.shapes[0].id; assertEquals("Recámara", A.espacioDelLocal()); A.quitarSeleccion()
        A.prepararColocar("mueble:cama_queen"); tocar(A, Pt(2.3, .5))
        val e = A.elems.single()
        // respaldo contra la cara interior del muro de arriba (y = 0), de frente al cuarto
        assertEquals(0.0, e.rot, 1e-6); assertEquals(1.0, e.y, 1e-6); assertEquals(2.3, e.x, 1e-6)
        // en el muro de la derecha queda girada 90°
        A.prepararColocar("mueble:buro"); tocar(A, Pt(4.6, 2.0)); val b = A.elems.last()
        assertEquals(90.0, b.rot, 1e-6); assertEquals(5.0 - .2, b.x, 1e-6)
        // medidas con el teclado
        A.quitarSeleccion(); tocar(A, Pt(2.3, 1.0)); assertEquals("mueble", A.estadoUi().elem)
        A.medirMueble(); A.key("1"); A.key("."); A.key("8"); A.elegirCampo("fon"); A.key("2"); A.key("ok")
        val c = A.elems.first(); assertEquals(1.8, c.ancho, 1e-9); assertEquals(2.0, c.fondo, 1e-9)
        A.deshacer(); assertEquals(1.55, A.elems.first().ancho, 1e-9)
    }

    @Test fun closetSeReportaYSeExporta() {
        val A = cuarto()
        A.prepararColocar("mueble:closet"); tocar(A, Pt(1.0, 3.7))
        assertEquals(1.2 * .6, A.areaClosets(A.shapes[0]), 1e-9)
        var n = 0
        for (m in Muebles.TODOS.take(12)) { A.prepararColocar("mueble:${m.clave}"); tocar(A, Pt(1.0 + (n % 4) * 1.1, 1.2 + (n / 4) * 1.0)); n++ }
        A.quitarSeleccion(); A.fit()
        val l = LienzoJava2D(1100, 820, 1.0); A.pintar(l); java.io.File("/tmp/vn").mkdirs(); javax.imageio.ImageIO.write(l.img, "png", java.io.File("/tmp/vn/muebles.png"))
        val dxf = buildDXF(A)
        val dir = java.io.File("build/salidas/dwg").apply { mkdirs() }
        java.io.File(dir, "muebles.dxf").writeText(dxf, charset("windows-1252"))
        java.io.File(dir, "muebles.dwg").writeBytes(EscritorDwg.escribir(dxf, 1_765_238_400_000L, java.util.UUID(0x1234, 0x5678)))
        assertTrue(dxf.contains("MOBILIARIO")); assertTrue(dxf.contains("Closets (incluidos)"))
        val h = Formato.Hoja("h", "x", A.shapes, A.nextId, elems = A.elems)
        assertEquals(A.elems, Formato.leerHoja(Formato.hojaJson(h), "h").elems)
    }
}
