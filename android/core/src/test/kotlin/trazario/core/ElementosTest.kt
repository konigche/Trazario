package trazario.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Notas con foto, símbolos, ejes con globo, niveles y el calco de otra planta. */
class ElementosTest {
    private fun cuarto(): Plano {
        val A = Plano(rnd = mulberry32(5)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = .15
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(5.0, 0.0), Pt(5.0, 4.0), Pt(0.0, 4.0)), MutableList(4) { 0.0 }, true))
        A.computeAtt(); A.fit(); A.render(); return A
    }
    private fun tocar(A: Plano, w: Pt) { val p = A.toS(w); A.down(1, p.x, p.y, "pen"); A.up(1) }
    private fun trazar(A: Plano, a: Pt, b: Pt) {
        val p = A.toS(a); val q = A.toS(b); A.down(1, p.x, p.y, "pen")
        for (k in 1..20) A.move(1, p.x + (q.x - p.x) * k / 20, p.y + (q.y - p.y) * k / 20)
        A.up(1)
    }

    @Test fun notaConTextoYDeshacer() {
        val A = cuarto(); var pedida: Elemento? = null; A.alNota = { pedida = it }
        A.prepararColocar("nota"); tocar(A, Pt(2.0, 2.0))
        assertEquals(1, A.elems.size); assertNotNull(pedida); assertEquals("nota", A.estadoUi().elem)
        A.cambiarNota(pedida!!.id, "Humedad en el muro\nrevisar", "foto-1.jpg")
        assertEquals("Humedad en el muro\nrevisar", A.elems[0].texto); assertEquals("foto-1.jpg", A.elems[0].foto)
        assertTrue(A.estadoUi().selTexto!!.startsWith("Nota 1 · Humedad"))
        A.deshacer(); assertEquals("", A.elems[0].texto)
        A.deshacer(); assertEquals(0, A.elems.size)
        A.rehacer(); A.rehacer(); assertEquals("foto-1.jpg", A.elems[0].foto)
        // tocar una cota mientras se coloca no abre el teclado: pone la nota
        A.prepararColocar("nota"); tocar(A, Pt(2.5, 0.0)); assertEquals(2, A.elems.size); assertEquals(false, A.padVisible)
    }

    @Test fun simboloGirarMoverYBorrar() {
        val A = cuarto()
        A.prepararColocar("simbolo:contacto"); tocar(A, Pt(1.0, 1.0))
        val e = A.elems.single(); assertEquals("contacto", e.clave); assertEquals("simbolo", A.estadoUi().elem)
        A.girarElem(); assertEquals(90.0, A.elems[0].rot)
        // arrastrar el símbolo elegido lo mueve
        trazar(A, Pt(1.0, 1.0), Pt(2.0, 1.5))
        assertEquals(2.0, A.elems[0].x, 1e-6); assertEquals(1.5, A.elems[0].y, 1e-6); assertEquals(1, A.shapes.size)
        A.otroIgual(); tocar(A, Pt(3.0, 3.0)); assertEquals(2, A.elems.size); assertEquals("contacto", A.elems[1].clave)
        A.borrarElem(); assertEquals(1, A.elems.size); assertNull(A.selElemento())
    }

    @Test fun ejesTrazadosConCotas() {
        val A = cuarto()
        A.prepararColocar("eje"); trazar(A, Pt(0.0, 5.0), Pt(.08, -1.0))
        val e1 = A.elems.single(); assertEquals("1", e1.texto); assertEquals(e1.x, e1.x2, 1e-9)
        assertTrue(e1.y < e1.y2) // el globo va arriba
        A.prepararColocar("eje"); trazar(A, Pt(5.0, -1.0), Pt(5.0, 5.0)); assertEquals("2", A.elems[1].texto)
        A.prepararColocar("eje"); trazar(A, Pt(-1.0, 0.0), Pt(6.0, 0.0)); assertEquals("A", A.elems[2].texto)
        A.nombrarEje("B'"); assertEquals("B'", A.elems[2].texto)
        val c = Ejes.cotas(A.elems); assertEquals(1, c.size); assertEquals(5.0, D(c[0].a, c[0].b), 1e-6)
        // un trazo corto con el eje pendiente no hace nada raro
        A.prepararColocar("eje"); tocar(A, Pt(2.0, 2.0)); assertEquals(3, A.elems.size)
    }

    @Test fun nivelConElTeclado() {
        val A = cuarto()
        A.prepararColocar("nivel"); tocar(A, Pt(2.0, 2.0))
        assertTrue(A.padVisible); assertEquals("Nivel de piso terminado", A.teclado()!!.titulo)
        for (k in listOf("0", ".", "1", "5", "neg")) A.key(k)
        A.key("ok"); assertEquals(-0.15, A.elems[0].valor, 1e-9); assertEquals("N.P.T. −0.15", A.textoElem(A.elems[0]))
        A.deshacer(); assertEquals(0.0, A.elems[0].valor)
    }

    @Test fun guardarYLeer() {
        val A = cuarto()
        A.prepararColocar("simbolo:escalera"); tocar(A, Pt(2.0, 2.0)); A.girarElem()
        A.prepararColocar("eje"); trazar(A, Pt(0.0, -1.0), Pt(0.0, 5.0))
        val h = Formato.Hoja("h", "Planta alta", A.shapes, A.nextId, null, A.undoS.toMutableList(), mutableListOf(), elems = A.elems, calco = "pb")
        val r = Formato.leerHoja(Formato.hojaJson(h), "h")
        assertEquals(A.elems, r.elems); assertEquals("pb", r.calco); assertEquals(A.undoS.size, r.undo.size)
        assertEquals(A.undoS.last(), r.undo.last())
        assertEquals(elemsDe(A.undoS.last()), elemsDe(r.undo.last()))
        // un archivo de antes, sin elementos, carga igual
        val viejo = Formato.leerHoja("""{"v":2,"nombre":"X","shapes":[],"undo":[[]]}""", "x")
        assertEquals(0, viejo.elems.size); assertNull(viejo.calco); assertEquals(1, viejo.undo.size)
        // basura: tipos desconocidos, símbolos que no existen, fotos con rutas
        val malo = Formato.leerElementos(JsonMin.parse("""[{"id":1,"tipo":"ovni","x":0,"y":0},{"id":1,"tipo":"simbolo","clave":"nada","x":0,"y":0},
            {"id":1,"tipo":"nota","x":1,"y":2,"foto":"../../secreto"},{"id":1,"tipo":"nota","x":3,"y":4}]"""))
        assertEquals(2, malo.size); assertEquals("", malo[0].foto); assertTrue(malo[0].id != malo[1].id)
    }

    @Test fun pintarCalcoYExportar() {
        val A = cuarto()
        A.calco = listOf(Forma(90, true, mutableListOf(Pt(-1.0, -1.0), Pt(6.0, -1.0), Pt(6.0, 5.0), Pt(-1.0, 5.0)), MutableList(4) { 0.0 }, MutableList(4) { .2 }, MutableList(4) { false }, 1.0))
        var n = 0
        for (sb in Simbolos.TODOS) { A.prepararColocar("simbolo:${sb.clave}"); tocar(A, Pt(.6 + (n % 6) * .75, .6 + (n / 6) * 1.0)); n++ }
        A.prepararColocar("nota"); tocar(A, Pt(4.4, 3.4)); A.cambiarNota(A.elems.last().id, "Grieta en el plafón", "")
        A.prepararColocar("nivel"); tocar(A, Pt(.5, 3.6)); A.key("ok")
        A.prepararColocar("eje"); trazar(A, Pt(0.0, -1.5), Pt(0.0, 5.0)); A.prepararColocar("eje"); trazar(A, Pt(5.0, -1.5), Pt(5.0, 5.0))
        A.quitarSeleccion(); A.fit()
        java.io.File("/tmp/vn").mkdirs()
        val l = LienzoJava2D(1100, 820, 1.0); A.pintar(l); javax.imageio.ImageIO.write(l.img, "png", java.io.File("/tmp/vn/elementos.png"))
        val g = Grabador(grabar = true); A.lienzo = g; A.render()
        assertTrue(g.ops.any { it.firstOrNull() == "fillText" && it[1] == "5.00" })
        val dxf = buildDXF(A)
        val dir = java.io.File("build/salidas/dwg").apply { mkdirs() }
        java.io.File(dir, "elementos.dxf").writeText(dxf, charset("windows-1252"))
        java.io.File(dir, "elementos.dwg").writeBytes(EscritorDwg.escribir(dxf, 1_765_238_400_000L, java.util.UUID(0x1234, 0x5678)))
        val ls = dxf.split("\r\n")
        fun capa(c: String) = (0 until ls.size - 1 step 2).count { ls[it] == "8" && ls[it + 1] == c }
        assertTrue(capa("NOTAS") > 0); assertTrue(capa("SIMBOLOS") > 0); assertTrue(capa("NIVELES") > 0)
        assertTrue(dxf.contains("Grieta en el plafón")); assertTrue(dxf.contains("N.P.T. +0.00"))
    }

    @Test fun distanciometroDaLaVuelta() {
        val A = cuarto()
        // una medida sin cota abierta espera: al tocar la cota se usa
        A.medidaLaser(5.4321); assertEquals(5.432, A.medidaSuelta)
        A.openPad(A.shapes[0].id, 0)
        // el lado 0 quedó medido y el teclado pasó al lado 1
        assertNull(A.medidaSuelta); assertEquals(5.432, segLen(A.shapes[0], 0), 1e-6); assertTrue(A.padVisible); assertEquals(1, A.ed!!.i)
        A.medidaLaser(3.9); assertEquals(3.9, segLen(A.shapes[0], 1), 1e-6); assertEquals(2, A.ed!!.i)
        A.key("ok"); A.deshacer(); assertEquals(5.432, segLen(A.shapes[0], 0), 1e-6)
    }
}
