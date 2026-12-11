package trazario.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** 2.19: escaleras recta, en L, en U y caracol, con su uso debajo. */
class Version219Test {
    private fun png(A: Plano, n: String) { A.render(); val l = LienzoJava2D(1100, 820, 1.0); A.pintar(l); java.io.File("/tmp/v219").mkdirs(); javax.imageio.ImageIO.write(l.img, "png", java.io.File("/tmp/v219/$n.png")) }

    @Test fun lasCuatroConSuUso() {
        val A = Plano(rnd = mulberry32(5)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = .15
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(12.0, 0.0), Pt(12.0, 5.0), Pt(0.0, 5.0)), MutableList(4) { 0.0 }, true))
        var id = 50
        fun poner(clave: String, x: Double, uso: String) { val (w, f) = Escaleras.medidas(Escaleras.tipo(clave)); A.elems.add(Elemento(id++, "mueble", x, 2.5, clave = clave, ancho = w, fondo = f, texto = uso)) }
        poner("esc_recta", 1.0, "bodega"); poner("esc_l", 3.6, "baño"); poner("esc_u_izq", 7.0, "cava"); poner("esc_caracol", 10.2, "")
        A.computeAtt(); A.changed(); A.fit(); png(A, "escaleras")
        val r = A.elems.first { it.clave == "esc_recta" }
        val i = Escaleras.info(r)
        assertEquals(15, i.peraltes); assertEquals(2.62 / 15, i.peralte, 1e-9); assertEquals(.28, i.huella, 1e-9); assertTrue(i.comoda)
        println(A.elems.map { Escaleras.texto(it) })
        // guardar y leer: tipo, espejo, uso, y lo editado
        val e2 = r.copy(valor = 2.80, x2 = 16.0, texto = "bodega")
        val l = Formato.leerElemento(Formato.elemento(e2))!!
        assertEquals(e2, l)
        val u = Formato.leerElemento(Formato.elemento(A.elems.first { it.clave == "esc_u_izq" }.copy(y2 = 1.0)))!!
        assertEquals("esc_u_izq", u.clave); assertEquals(1.0, u.y2, 1e-9)
        // DXF: capa ESCALERAS
        val dxf = buildDXFNuevo(A); java.io.File("/tmp/v219/escaleras.dxf").writeText(dxf); assertTrue(dxf.contains("ESCALERAS"))
    }

    @Test fun editarConElTeclado() {
        val A = Plano(rnd = mulberry32(5)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf()
        A.elems.add(Elemento(7, "mueble", 2.0, 2.0, clave = "esc_recta", ancho = 1.0, fondo = 3.92)); A.fit(); A.render()
        val q = A.toS(Pt(2.0, 2.0)); A.elegirEn(q.x, q.y)
        A.medirMueble(); A.elegirCampo("esc"); for (ch in "17") A.key(ch.toString()); A.key("ok")
        assertEquals(17.0, A.elems[0].x2, 1e-9)
        A.medirMueble(); A.elegirCampo("alt"); for (ch in "3.06") A.key(ch.toString()); A.key("ok")
        assertEquals(3.06, A.elems[0].valor, 1e-9)
        val i = Escaleras.info(A.elems[0]); assertEquals(.18, i.peralte, 1e-9)
        A.voltearEscalera(); assertEquals("esc_recta_izq", A.elems[0].clave)
        A.usoEscalera("cava"); assertEquals("cava", A.elems[0].texto)
        A.deshacer(); assertEquals("", A.elems[0].texto)
    }
}
