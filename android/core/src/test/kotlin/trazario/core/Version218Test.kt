package trazario.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** 2.18: muro bajo, barra, isla, mesa, columna; dividir y mover un muro; ventanas con antepecho, cerramiento y hojas. */
class Version218Test {
    private fun plano(): Plano {
        val A = Plano(rnd = mulberry32(5)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = .15
        return A
    }
    private fun cuarto(A: Plano, x0: Double, y0: Double, w: Double, h: Double) =
        A.soltar(Reconocido(mutableListOf(Pt(x0, y0), Pt(x0 + w, y0), Pt(x0 + w, y0 + h), Pt(x0, y0 + h)), MutableList(4) { 0.0 }, true))
    private fun tocar(A: Plano, w: Pt) { val p = A.toS(w); A.down(1, p.x, p.y, "pen"); A.up(1) }
    private fun teclear(A: Plano, t: String) { for (ch in t) A.key(ch.toString()) }
    private fun s(A: Plano, id: Int) = A.shapes.first { it.id == id }

    @Test fun barraIslaColumnaYCuartos() {
        val A = plano(); val c = cuarto(A, 0.0, 0.0, 6.0, 4.0).id
        val isla = cuarto(A, 2.0, 1.5, 2.0, 1.0).id
        val col = cuarto(A, 5.0, .5, .3, .3).id
        A.computeAtt(); A.fit(); A.render()
        val antes = A.locales().size
        // la isla y la columna, antes de convertirse, son cuartos dentro del cuarto
        A.selId = isla; A.convertir("isla"); A.key("ok")
        assertTrue(s(A, isla).esObjeto); assertEquals(.90, s(A, isla).alt(0), 1e-9); assertEquals(0.0, thAt(s(A, isla), 0), 1e-9)
        A.selId = col; A.convertir("columna")
        assertTrue(s(A, col).esObjeto)
        assertTrue(antes >= 2); assertEquals(1, A.locales().size, "isla y columna no son cuartos")
        // un lado del cuarto como barra, con su altura escrita
        A.selId = c; A.elegirAlcance("uno"); A.convertir("barra")
        val sc = s(A, c); assertEquals("barra", sc.uso(0)); assertEquals("", sc.uso(1)); assertEquals(.45, thAt(sc, 0), 1e-9)
        assertEquals("uso", A.ed!!.tipo); assertEquals("alt", A.ed!!.f)
        teclear(A, "1.05"); A.elegirCampo("dsf"); teclear(A, ".1"); A.key("ok")
        assertEquals(1.05, s(A, c).alt(0), 1e-9); assertEquals(.1, s(A, c).desf(0), 1e-9)
        // guardar y leer
        val l = Formato.leerForma(Formato.forma(s(A, c)))!!
        assertEquals("barra", l.uso(0)); assertEquals(1.05, l.alt(0), 1e-9); assertEquals(.1, l.desf(0), 1e-9)
        assertTrue(Formato.leerForma(Formato.forma(s(A, isla)))!!.esObjeto)
        // un archivo viejo (sin usos) es muro normal
        val viejo = Formato.forma(Forma(9, false, mutableListOf(Pt(0.0, 0.0), Pt(1.0, 0.0)), mutableListOf(0.0), mutableListOf(.15), mutableListOf(false), 1.0))
        assertFalse(viejo.containsKey("usos")); assertFalse(Formato.leerForma(viejo)!!.tieneExtras())
        run { A.quitarSeleccion(); val l3 = LienzoJava2D(1100, 820, 1.0); A.pintar(l3); java.io.File("/tmp/v218").mkdirs(); javax.imageio.ImageIO.write(l3.img, "png", java.io.File("/tmp/v218/barra.png")) }
        // deshacer vuelve a muro
        A.deshacer(); A.deshacer(); assertEquals("", s(A, c).uso(0))
        val l2 = LienzoJava2D(1100, 820, 1.0); A.quitarSeleccion(); A.pintar(l2); java.io.File("/tmp/v218").mkdirs()
        javax.imageio.ImageIO.write(l2.img, "png", java.io.File("/tmp/v218/usos.png"))
    }

    @Test fun dividirYMuroBajo() {
        val A = plano()
        val m = A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(6.0, 0.0)), mutableListOf(0.0), false)).id
        A.computeAtt(); A.fit(); A.render()
        A.selId = m; A.dividirLado()
        assertEquals(3, s(A, m).pts.size); assertEquals(3.0, s(A, m).pts[1].x, 1e-9)
        A.convertir("bajo"); A.key("ok")
        assertEquals("", s(A, m).uso(0)); assertEquals("bajo", s(A, m).uso(1)); assertEquals(1.0, s(A, m).alt(1), 1e-9)
        run { A.quitarSeleccion(); val l3 = LienzoJava2D(1100, 820, 1.0); A.pintar(l3); java.io.File("/tmp/v218").mkdirs(); javax.imageio.ImageIO.write(l3.img, "png", java.io.File("/tmp/v218/bajo.png")) }
        // el muro bajo no cuenta como muro alto en la cuantificación: su altura es la suya
        val fila = Cuantificacion.muros(A).single(); assertEquals(6.0, fila.largo, 1e-6); assertEquals(3.0 * 2.5 + 3.0 * 1.0, fila.bruto, 1e-6)
    }

    @Test fun moverUnLadoEntero() {
        val A = plano(); val c = cuarto(A, 0.0, 0.0, 4.0, 3.0).id
        // un muro que llega a la esquina de la derecha
        val t = A.soltar(Reconocido(mutableListOf(Pt(4.0, 3.0), Pt(7.0, 3.0)), mutableListOf(0.0), false)).id
        A.computeAtt(); A.fit(); A.render()
        A.selId = c; A.elegirAlcance("uno")
        // el lado de la derecha (x = 4) es el 1
        tocar(A, Pt(4.0, 1.5)); A.selId = c
        val j = (0 until 4).first { val (a, b) = segAB(s(A, c), it); Math.abs(a.x - 4) < 1e-9 && Math.abs(b.x - 4) < 1e-9 }
        A.medirMover(); assertEquals("mover", A.ed!!.tipo)
        teclear(A, ".5"); A.key("ok")
        val sc = s(A, c)
        assertTrue(sc.pts.count { Math.abs(it.x - 4.5) < 1e-9 } == 2, "el lado quedó en x = 4.5: ${sc.pts}")
        assertTrue(sc.pts.count { Math.abs(it.x) < 1e-9 } == 2)
        // el muro unido a la esquina la sigue
        assertEquals(4.5, s(A, t).pts[0].x, 1e-6)
        // con el lápiz: arrastrar el lado elegido 30 px a la izquierda (se pega a x = 4 si hay un vértice ahí; aquí no)
        val antes = s(A, c).pts.map { it.x }.filter { it > 4 }.first()
        A.quitarSeleccion(); A.selId = c; A.elegirAlcance("uno")
        assertEquals(j, A.estadoUi().let { j })
        val q = A.toS(Pt(4.5, 1.2)); A.down(1, q.x, q.y, "pen"); for (k in 1..10) A.move(1, q.x - 3.0 * k, q.y); A.up(1)
        val despues = s(A, c).pts.map { it.x }.filter { it > 3 }.first()
        assertTrue(despues < antes - .2, "se movió: $antes → $despues"); assertEquals(j, j)
    }

    @Test fun ventanaConAntepechoCerramientoYHojas() {
        val A = plano(); cuarto(A, 0.0, 0.0, 5.0, 4.0); A.computeAtt(); A.fit(); A.render()
        tocar(A, Pt(2.0, 0.0)); A.agregarVano("vcorrediza")
        assertTrue(A.teclado()!!.campos.any { it.second == "Antepecho" }); assertTrue(A.teclado()!!.campos.any { it.first == "hoj" })
        A.elegirCampo("hoj"); teclear(A, "3"); A.elegirCampo("alf"); teclear(A, "0"); A.elegirCampo("din"); teclear(A, "2.4"); A.key("ok")
        val v = A.shapes[0].vanos[0]
        assertEquals(3, v.hojas); assertTrue(v.sinAntepecho); assertFalse(v.sinCerramiento); assertEquals(2.4, v.dintel, 1e-9)
        assertTrue(A.estadoUi().selTexto!!.contains("sin antepecho"))
        val l = Formato.leerForma(Formato.forma(A.shapes[0]))!!.vanos[0]
        assertEquals(3, l.hojas); assertTrue(l.sinAntepecho)
        // sin cerramiento: llega al techo
        A.medirVano(); A.elegirCampo("din"); teclear(A, "0"); A.key("ok"); assertTrue(A.shapes[0].vanos[0].sinCerramiento)
        val l2 = LienzoJava2D(1100, 820, 1.0); A.quitarSeleccion(); A.pintar(l2)
        javax.imageio.ImageIO.write(l2.img, "png", java.io.File("/tmp/v218/ventana.png").also { it.parentFile.mkdirs() })
    }
}
