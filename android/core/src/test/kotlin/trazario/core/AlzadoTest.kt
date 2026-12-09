package trazario.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** 2.5: vegetación en planta, hojas de alzado y corte (terreno, niveles exactos, lo que se apoya) y línea de corte. */
class AlzadoTest {
    private fun plano(clase: String = "planta"): Plano {
        val A = Plano(rnd = mulberry32(11)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.clase = clase; return A
    }
    private fun tocar(A: Plano, w: Pt) { val p = A.toS(w); A.down(1, p.x, p.y, "pen"); A.up(1) }
    private fun trazar(A: Plano, a: Pt, b: Pt) {
        val p = A.toS(a); val q = A.toS(b); A.down(1, p.x, p.y, "pen")
        for (k in 1..10) { val t = k / 10.0; A.move(1, p.x + (q.x - p.x) * t, p.y + (q.y - p.y) * t) }
        A.up(1)
    }
    private fun png(A: Plano, n: String) {
        val l = LienzoJava2D(1100, 820, 1.0); A.pintar(l); java.io.File("/tmp/vn").mkdirs()
        javax.imageio.ImageIO.write(l.img, "png", java.io.File("/tmp/vn/$n.png"))
    }

    @Test fun vegetacionQuedaDondeSeTocaYVaASuCapa() {
        val A = plano(); A.curTh = .15
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(8.0, 0.0), Pt(8.0, 6.0), Pt(0.0, 6.0)), MutableList(4) { 0.0 }, true)); A.computeAtt(); A.fit()
        // un arbusto junto al muro no se pega a él (un mueble sí lo haría)
        A.prepararColocar("mueble:arbusto"); tocar(A, Pt(1.0, .5))
        val e = A.elems.single(); assertEquals(1.0, e.x, 1e-9); assertEquals(.5, e.y, 1e-9); assertEquals(0.0, e.rot, 1e-9)
        var n = 0
        for (esp in Muebles.VEGETACION) for (m in esp.muebles) { A.prepararColocar("mueble:${m.clave}"); tocar(A, Pt(1.6 + (n % 4) * 1.9, 1.6 + (n / 4) * 1.9)); n++ }
        A.quitarSeleccion(); A.fit(); png(A, "vegetacion")
        val dxf = buildDXF(A)
        assertTrue(dxf.contains("VEGETACION"))
        EscritorDwg.escribir(dxf, 1_765_238_400_000L, java.util.UUID(1, 2))
        val h = Formato.Hoja("h", "x", A.shapes, A.nextId, elems = A.elems)
        assertEquals(A.elems, Formato.leerHoja(Formato.hojaJson(h), "h").elems)
    }

    @Test fun alzadoSinLocalesNiAreas() {
        val A = plano("alzado"); A.curTh = 0.0
        // la silueta de una fachada (cerrada): en planta sería un local con área; en alzado no
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(8.0, 0.0), Pt(8.0, -5.4), Pt(0.0, -5.4)), MutableList(4) { 0.0 }, true)); A.computeAtt(); A.fit()
        assertTrue(A.locales().isEmpty())
        A.selId = A.shapes[0].id
        val ui = A.estadoUi(); assertFalse(ui.esLocal); assertFalse(ui.puedeVano)
        A.clase = "planta"; assertEquals(1, A.locales().size)
        val h = Formato.Hoja("h", "Fachada", A.shapes, A.nextId, clase = "alzado")
        assertEquals("alzado", Formato.leerHoja(Formato.hojaJson(h), "h").clase)
        assertEquals("planta", Formato.leerHoja(Formato.hojaJson(Formato.Hoja("h", "x")), "h").clase)
    }

    @Test fun terrenoNivelesExactosYApoyo() {
        val A = plano("alzado")
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(8.0, 0.0), Pt(8.0, -2.7), Pt(0.0, -2.7)), MutableList(4) { 0.0 }, true))
        A.soltar(Reconocido(mutableListOf(Pt(0.0, -2.7), Pt(8.0, -2.7), Pt(8.0, -5.4), Pt(0.0, -5.4)), MutableList(4) { 0.0 }, true))
        A.computeAtt(); A.fit()
        // terreno trazado un poco chueco: queda horizontal y pegado al piso (y = 0)
        A.prepararColocar("terreno"); trazar(A, Pt(-1.0, .08), Pt(9.0, .02))
        val t = A.elems.single { it.tipo == "terreno" }; assertEquals(0.0, t.y, 1e-9); assertEquals(t.y, t.y2, 0.0); assertEquals(-1.0, t.x, .05)
        // un nivel tocado cerca de la losa se ajusta a ella: +2.70 exacto
        A.prepararColocar("nivelz"); tocar(A, Pt(8.5, -2.74))
        val nz = A.elems.last(); assertEquals(-2.7, nz.y, 1e-9); assertEquals(2.7, NivelesZ.valor(A.elems, nz), 1e-9)
        // escribir otro valor lo mueve a su altura
        A.medirNivel(); A.key("5"); A.key("."); A.key("4"); A.key("ok")
        val nz2 = A.elems.last(); assertEquals(-5.4, nz2.y, 1e-9); assertEquals("+5.40", NivelesZ.texto(NivelesZ.valor(A.elems, nz2)))
        // una puerta se apoya en el piso: su base queda en el terreno
        A.prepararColocar("mueble:puerta_z"); tocar(A, Pt(2.0, -1.3))
        val pu = A.elems.last(); assertEquals(0.0, pu.y + pu.fondo / 2, 1e-9)
        // al hacerla más alta, crece hacia arriba
        A.medirMueble(); A.elegirCampo("fon"); A.key("2"); A.key("."); A.key("4"); A.key("ok")
        val pu2 = A.elems.last(); assertEquals(2.4, pu2.fondo, 1e-9); assertEquals(0.0, pu2.y + pu2.fondo / 2, 1e-9)
        // la persona y el árbol también; la ventana queda donde se toca
        A.prepararColocar("mueble:persona_z"); tocar(A, Pt(5.0, -.6)); assertEquals(0.0, A.elems.last().let { it.y + it.fondo / 2 }, 1e-9)
        A.prepararColocar("mueble:ventana_z"); tocar(A, Pt(5.5, -4.0)); assertEquals(-4.0, A.elems.last().y, 1e-9)
        A.prepararColocar("mueble:ventana_corr_z"); tocar(A, Pt(2.5, -4.0))
        A.prepararColocar("mueble:arbol_z"); tocar(A, Pt(10.5, -2.0)); assertEquals(0.0, A.elems.last().let { it.y + it.fondo / 2 }, 1e-9)
        A.prepararColocar("mueble:arbusto_z"); tocar(A, Pt(-1.5, -.3))
        A.prepararColocar("mueble:palmera_z"); tocar(A, Pt(-4.0, -3.0))
        A.prepararColocar("mueble:barandal_z"); tocar(A, Pt(6.5, -3.1))
        A.prepararColocar("nivelz"); tocar(A, Pt(8.5, .03))
        // en alzado no se gira
        A.girarElem(); assertEquals(0.0, A.elems.last().rot, 0.0)
        A.quitarSeleccion(); A.fit(); png(A, "alzado")
        val dxf = buildDXF(A)
        assertTrue(dxf.contains("TERRENO")); assertTrue(dxf.contains("ALZADO")); assertTrue(dxf.contains("%%p0.00")); assertTrue(dxf.contains("+5.40"))
        assertFalse(dxf.contains("CUADRO DE ÁREAS"))
        EscritorDwg.escribir(dxf, 1_765_238_400_000L, java.util.UUID(1, 2))
        val h = Formato.Hoja("h", "x", A.shapes, A.nextId, elems = A.elems, clase = "alzado")
        assertEquals(A.elems, Formato.leerHoja(Formato.hojaJson(h), "h").elems)
    }

    @Test fun nivelSinTerrenoEsLaReferencia() {
        val A = plano("corte"); A.fit()
        A.prepararColocar("nivelz"); tocar(A, Pt(0.0, 0.0))
        val r = A.elems.single(); assertTrue(NivelesZ.esReferencia(A.elems, r)); assertEquals("±0.00", NivelesZ.texto(NivelesZ.valor(A.elems, r)))
        A.prepararColocar("nivelz"); tocar(A, Pt(0.0, -3.0))
        assertEquals(3.0, NivelesZ.valor(A.elems, A.elems.last()), 1e-9)
        // la referencia cambia de valor: los demás la siguen
        A.quitarSeleccion(); tocar(A, Pt(r.x + .3, r.y)); assertEquals(r.id, A.selElemento()?.id); A.medirNivel(); A.key("1"); A.key("ok")
        assertEquals(4.0, NivelesZ.valor(A.elems, A.elems.last()), 1e-9)
    }

    @Test fun lineaDeCorteEnPlanta() {
        val A = plano(); A.curTh = .15
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(6.0, 0.0), Pt(6.0, 5.0), Pt(0.0, 5.0)), MutableList(4) { 0.0 }, true)); A.computeAtt(); A.fit()
        A.prepararColocar("corte"); trazar(A, Pt(-1.0, 2.5), Pt(7.0, 2.55))
        val c = A.elems.single(); assertEquals("corte", c.tipo); assertEquals("A", c.texto); assertEquals(c.y, c.y2, 1e-9)
        A.prepararColocar("corte"); trazar(A, Pt(3.0, -1.0), Pt(3.05, 6.0)); assertEquals("B", A.elems.last().texto)
        // girar voltea hacia dónde mira
        A.girarElem(); assertEquals(180.0, A.elems.last().rot, 0.0)
        assertTrue(A.estadoUi().selTexto!!.startsWith("Corte B"))
        A.quitarSeleccion(); png(A, "corte")
        val dxf = buildDXF(A); assertTrue(dxf.contains("CORTES"))
        assertNull(A.selElemento())
    }
}
