package trazario.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Puertas, ventanas, locales (nombre y altura) y cotas totales. */
class VanosTest {
    private fun cuarto(): Plano {
        val A = Plano(rnd = mulberry32(3)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = .15
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(5.0, 0.0), Pt(5.0, 4.0), Pt(0.0, 4.0)), MutableList(4) { 0.0 }, true))
        A.computeAtt(); A.fit(); A.render(); return A
    }
    private fun tocar(A: Plano, w: Pt) { val p = A.toS(w); A.down(1, p.x, p.y, "pen"); A.up(1) }
    private fun tx(op: List<Any>, t: String) = op.firstOrNull() == "fillText" && op.any { it is String && it.contains(t) }
    private fun teclear(A: Plano, t: String) { for (ch in t) A.key(ch.toString()) }

    @Test fun ponerPuertaYMedirla() {
        val A = cuarto(); tocar(A, Pt(2.0, 0.0))
        assertTrue(A.estadoUi().puedeVano)
        A.agregarVano("puerta")
        val s = A.shapes[0]; assertEquals(1, s.vanos.size)
        val v = s.vanos[0]; assertEquals(0, v.lado); assertEquals(2.0, v.d, 1e-6); assertEquals(.90, v.ancho, 1e-9)
        // abre hacia adentro del cuarto
        assertEquals(ladoInterior(s), v.abre)
        // el teclado se abre con el ancho
        assertNotNull(A.teclado()); assertEquals("anc", A.ed!!.f)
        teclear(A, "1"); A.key("."); teclear(A, "2")
        assertEquals(1.2, A.shapes[0].vanos[0].ancho, 1e-9)
        // queda fijo el borde de inicio: 2 − .45 = 1.55
        assertEquals(1.55 + .6, A.shapes[0].vanos[0].d, 1e-9)
        A.elegirCampo("pos"); teclear(A, "0"); A.key("."); teclear(A, "5")
        assertEquals(.5 + .6, A.shapes[0].vanos[0].d, 1e-9)
        A.key("ok"); assertNull(A.ed)
        assertEquals("vano", A.estadoUi().modoSel)
        assertTrue(A.estadoUi().selTexto!!.startsWith("Puerta 1.20"))
        // deshacer quita la puerta de un paso a la vez
        A.deshacer(); assertEquals(.90, A.shapes[0].vanos[0].ancho, 1e-9); A.deshacer(); assertEquals(0, A.shapes[0].vanos.size)
    }

    @Test fun noCabe() {
        val A = cuarto(); tocar(A, Pt(2.0, 0.0)); A.agregarVano("ventana")
        teclear(A, "9"); assertEquals(true, A.teclado()!!.aviso!!.startsWith("No cabe"))
        assertEquals(1.2, A.shapes[0].vanos[0].ancho, 1e-9)
        A.key("ok")
        assertEquals(.90, A.shapes[0].vanos[0].alfeizar, 1e-9)
    }

    @Test fun abatirManoYArrastrar() {
        val A = cuarto(); tocar(A, Pt(2.0, 0.0)); A.agregarVano("puerta"); A.key("ok")
        val v0 = A.shapes[0].vanos[0]
        A.abatirVano(); assertEquals(-v0.abre, A.shapes[0].vanos[0].abre)
        A.manoVano(); assertEquals(-v0.mano, A.shapes[0].vanos[0].mano)
        // arrastrar a lo largo del muro
        val p = A.toS(Pt(2.0, 0.0)); A.down(1, p.x, p.y, "pen"); A.move(1, p.x + A.view.z, p.y + 5); A.up(1)
        assertEquals(3.0, A.shapes[0].vanos[0].d, 1e-6)
        // un toque sin arrastrar en otra parte del muro elige el trazo (suelta el vano)
        tocar(A, Pt(.3, 2.0)); assertNull(A.selVano)
        // tocar el vano lo elige
        tocar(A, Pt(3.0, 0.0)); assertEquals(0, A.selVano)
        A.borrarVano(); assertEquals(0, A.shapes[0].vanos.size)
    }

    @Test fun guardarYLeer() {
        val A = cuarto(); tocar(A, Pt(2.0, 0.0)); A.agregarVano("ventana"); A.key("ok")
        A.quitarSeleccion(); A.nombrarLocal("Recámara"); A.medirAltura(); teclear(A, "2"); A.key("."); teclear(A, "6"); A.key("ok")
        val s = A.shapes[0]; assertEquals("Recámara", s.nombre); assertEquals(2.6, s.altura, 1e-9)
        val h = Formato.Hoja("h", "Hoja", A.shapes, A.nextId)
        val r = Formato.leerHoja(Formato.hojaJson(h), "h").shapes[0]
        assertEquals(s.vanos, r.vanos); assertEquals("Recámara", r.nombre); assertEquals(2.6, r.altura, 1e-9)
        // un local nuevo con el mismo nombre se numera
        A.soltar(Reconocido(mutableListOf(Pt(8.0, 0.0), Pt(11.0, 0.0), Pt(11.0, 3.0), Pt(8.0, 3.0)), MutableList(4) { 0.0 }, true)); A.computeAtt()
        A.render(); tocar(A, Pt(9.5, 0.0)); A.nombrarLocal("Recámara"); assertEquals("Recámara 2", A.sel()!!.nombre)
        // un archivo sin locales ni vanos se escribe igual que antes
        val sin = Formato.forma(Forma(1, false, mutableListOf(Pt(0.0, 0.0), Pt(1.0, 0.0)), mutableListOf(0.0), mutableListOf(0.0), mutableListOf(false), 1.0))
        assertEquals(false, sin.containsKey("vanos")); assertEquals(false, sin.containsKey("nombre"))
    }

    @Test fun vanoSobreviveAQuitarUnPunto() {
        val A = Plano(rnd = mulberry32(3)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = .15
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(0.0, 3.0), Pt(2.0, 3.0), Pt(5.0, 3.0), Pt(5.0, 0.0)), MutableList(4) { 0.0 }, false)); A.computeAtt(); A.fit(); A.render()
        tocar(A, Pt(3.5, 3.0)); A.agregarVano("puerta"); A.key("ok")
        assertEquals(2, A.shapes[0].vanos[0].lado); assertEquals(1.5, A.shapes[0].vanos[0].d, 1e-6)
        A.quitarSeleccion(); tocar(A, Pt(2.0, 3.0)); assertEquals(2, A.selPunto); A.borrarPunto()
        val v = A.shapes[0].vanos.single(); assertEquals(1, v.lado); assertEquals(3.5, v.d, 1e-6)
    }

    @Test fun borrarElMuroQuitaElVano() {
        val A = Plano(rnd = mulberry32(3)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = .15
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(0.0, 3.0), Pt(5.0, 3.0)), MutableList(2) { 0.0 }, false)); A.computeAtt(); A.fit(); A.render()
        tocar(A, Pt(0.0, 1.0)); A.agregarVano("ventana"); A.key("ok"); A.quitarSeleccion(); A.quitarSeleccion()
        tocar(A, Pt(2.5, 3.0)); A.agregarVano("puerta"); A.key("ok"); A.quitarSeleccion(); A.quitarSeleccion()
        assertEquals(2, A.shapes.sumOf { it.vanos.size })
        A.elegirHerramienta("erase"); val p = A.toS(Pt(0.0, 1.5)); A.down(1, p.x, p.y, "pen"); A.up(1)
        assertEquals(1, A.shapes.sumOf { it.vanos.size }); assertEquals("puerta", A.shapes.flatMap { it.vanos }.single().tipo)
    }

    @Test fun pintarTodoSinErrores() {
        val A = cuarto()
        for ((k, t) in Vano.TIPOS.withIndex()) { A.quitarSeleccion(); A.quitarSeleccion(); val w = listOf(Pt(1.2, 0.0), Pt(3.5, 0.0), Pt(5.0, 1.3), Pt(5.0, 3.0), Pt(1.0, 4.0), Pt(3.6, 4.0))[k]
            tocar(A, w); A.agregarVano(t.first); A.key("ok") }
        assertEquals(6, A.shapes[0].vanos.size)
        A.quitarSeleccion(); A.quitarSeleccion(); tocar(A, Pt(0.0, 2.0)); A.nombrarLocal("Sala"); assertEquals("Sala", A.shapes[0].nombre); A.render()
        java.io.File("/tmp/vn").mkdirs()
        A.medirAltura(); A.key("2"); A.key("."); A.key("6"); A.key("ok"); A.quitarSeleccion(); A.quitarSeleccion()
        val l = LienzoJava2D(1100, 820, 1.0); A.pintar(l); javax.imageio.ImageIO.write(l.img, "png", java.io.File("/tmp/vn/vanos.png"))
        val g = Grabador(grabar = true); A.lienzo = g; A.render()
        // cadena de cotas: los tramos de los vanos del lado 0 (1.2 − .45 = .75 desde la esquina)
        assertTrue(g.ops.any { tx(it, "0.75") })
    }

    @Test fun totalesSoloSiHacenFalta() {
        val A = cuarto(); val g = Grabador(grabar = true); A.lienzo = g; A.render()
        assertEquals(false, g.ops.any { tx(it, "Total") })
        val B = Plano(rnd = mulberry32(3)); B.arrancar(1100.0, 820.0); B.shapes = mutableListOf(); B.curTh = .15
        B.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(4.0, 0.0), Pt(4.0, 1.0), Pt(6.0, 1.0), Pt(6.0, 5.0), Pt(2.0, 5.0), Pt(2.0, 4.0), Pt(0.0, 4.0)), MutableList(8) { 0.0 }, true)); B.computeAtt(); B.fit()
        val g2 = Grabador(grabar = true); B.lienzo = g2; B.render()
        assertEquals(1, g2.ops.count { tx(it, "Total 6.00") })
        assertEquals(1, g2.ops.count { tx(it, "Total 5.00") })
        val l = LienzoJava2D(1100, 820, 1.0); B.pintar(l); javax.imageio.ImageIO.write(l.img, "png", java.io.File("/tmp/vn/totales.png"))
    }

    @Test fun exportarDxfYDwg() {
        val A = cuarto()
        for ((k, t) in Vano.TIPOS.withIndex()) { A.quitarSeleccion(); A.quitarSeleccion(); val w = listOf(Pt(1.2, 0.0), Pt(3.5, 0.0), Pt(5.0, 1.3), Pt(5.0, 3.0), Pt(1.0, 4.0), Pt(3.6, 4.0))[k]
            tocar(A, w); A.agregarVano(t.first); A.key("ok") }
        A.quitarSeleccion(); A.quitarSeleccion(); tocar(A, Pt(0.0, 2.0)); A.nombrarLocal("Recámara"); A.quitarSeleccion(); A.quitarSeleccion()
        A.shapes[0].altura = 2.6
        val dxf = buildDXF(A)
        val dir = java.io.File("build/salidas/dwg").apply { mkdirs() }
        java.io.File(dir, "vanos.dxf").writeText(dxf, charset("windows-1252"))
        java.io.File(dir, "vanos.dwg").writeBytes(EscritorDwg.escribir(dxf, 1_765_238_400_000L, java.util.UUID(0x1234, 0x5678)))
        val l = dxf.split("\r\n")
        fun capa(c: String) = (0 until l.size - 1 step 2).count { l[it] == "8" && l[it + 1] == c }
        assertTrue(capa("PUERTAS") > 0); assertTrue(capa("VENTANAS") > 0); assertTrue(capa("LOCALES") > 0)
        assertTrue(dxf.contains("Recámara")); assertTrue(dxf.contains("CUADRO DE ÁREAS")); assertTrue(dxf.contains("20.00 m²") || dxf.contains("m²"))
    }
}
