package trazario.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** 2.22 «Distancia»: separar dos muros o líneas paralelas a una medida (de cara a cara o de eje a eje). */
class ParaleloTest {
    private fun plano(th: Double = .15): Plano {
        val A = Plano(rnd = mulberry32(7)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = th
        return A
    }
    private fun muro(A: Plano, a: Pt, b: Pt) = A.soltar(Reconocido(mutableListOf(a, b), mutableListOf(0.0), false)).id
    private fun tocar(A: Plano, w: Pt) { val p = A.toS(w); A.down(1, p.x, p.y, "pen"); A.up(1) }
    private fun teclear(A: Plano, t: String) { for (ch in t) A.key(ch.toString()) }
    private fun s(A: Plano, id: Int) = A.shapes.first { it.id == id }
    private fun lado(A: Plano, id: Int, pred: (Pt, Pt) -> Boolean) = (0 until segN(s(A, id))).first { val (a, b) = segAB(s(A, id), it); pred(a, b) }
    /** Elige el lado [j] de [id] como lo haría el lápiz (un toque en su centro). */
    private fun elegir(A: Plano, id: Int, j: Int) {
        val (a, b) = segAB(s(A, id), j); val L = D(a, b); val o = ejes(s(A, id))[j]
        A.quitarSeleccion(); A.selId = null; tocar(A, Pt((a.x + b.x) / 2 - (b.y - a.y) / L * o, (a.y + b.y) / 2 + (b.x - a.x) / L * o))
        assertEquals(id, A.selId); A.elegirAlcance("uno")
    }

    @Test fun dosMurosSueltosDeCaraACara() {
        val A = plano(); val m1 = muro(A, Pt(0.0, 0.0), Pt(6.0, 0.0)); val m2 = muro(A, Pt(0.0, 3.0), Pt(6.0, 3.0))
        A.computeAtt(); A.fit(); A.render()
        elegir(A, m1, 0); A.empezarParalelo()
        assertTrue(A.colocando!!.startsWith("paralelo:")); assertEquals("Toca el muro o la línea paralela", A.textoColocar(A.colocando!!))
        tocar(A, Pt(3.0, 3.0))
        val e = assertNotNull(A.ed).let { A.ed!! }
        assertEquals("paralelo", e.tipo); assertEquals(m2, e.id); assertEquals(m1, e.refId)
        val m = A.medirParalelo(s(A, m1), 0, s(A, m2), 0, "lib")!!
        assertEquals(3.0 - .15, m.valor, 1e-9, "libre entre caras")
        assertEquals(3.0, A.medirParalelo(s(A, m1), 0, s(A, m2), 0, "eje")!!.valor, 1e-9)
        assertTrue(A.teclado()!!.campos.map { it.second } == listOf("Entre caras", "Entre ejes"))
        teclear(A, "2.4"); A.key("ok")
        assertNull(A.ed)
        assertEquals(2.4, A.medirParalelo(s(A, m1), 0, s(A, m2), 0, "lib")!!.valor, 1e-6)
        assertEquals(0.0, s(A, m1).pts[0].y, 1e-9, "el primero no se mueve")
        assertEquals(6.0, s(A, m2).pts[1].x - s(A, m2).pts[0].x, 1e-9, "el que se mueve no cambia de largo")
        // de eje a eje
        elegir(A, m1, 0); A.empezarParalelo(); tocar(A, Pt(3.0, s(A, m2).pts[0].y))
        A.elegirCampo("eje"); teclear(A, "3.2"); A.key("ok")
        assertEquals(3.2, A.medirParalelo(s(A, m1), 0, s(A, m2), 0, "eje")!!.valor, 1e-6)
        // deshacer vuelve a la medida de antes
        A.deshacer(); assertEquals(2.4, A.medirParalelo(s(A, m1), 0, s(A, m2), 0, "lib")!!.valor, 1e-6)
    }

    @Test fun ladosOpuestosDeUnCuartoYMuroInvertido() {
        val A = plano()
        val c = A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(5.0, 0.0), Pt(5.0, 4.0), Pt(0.0, 4.0)), MutableList(4) { 0.0 }, true)).id
        // un muro suelto dibujado al revés (de derecha a izquierda), a la izquierda del cuarto
        val m = muro(A, Pt(-2.0, 4.0), Pt(-2.0, 0.0))
        A.computeAtt(); A.fit(); A.render()
        val arriba = lado(A, c) { a, b -> Math.abs(a.y) < 1e-9 && Math.abs(b.y) < 1e-9 }
        val abajo = lado(A, c) { a, b -> Math.abs(a.y - 4) < 1e-9 && Math.abs(b.y - 4) < 1e-9 }
        val izq = lado(A, c) { a, b -> Math.abs(a.x) < 1e-9 && Math.abs(b.x) < 1e-9 }
        elegir(A, c, arriba); A.empezarParalelo(); tocar(A, Pt(2.5, 4.0))
        assertEquals("paralelo", A.ed!!.tipo)
        // un cuarto se dibuja por su cara interior (ref «i»): de cara a cara adentro es lo dibujado
        assertEquals(4.0, A.medirParalelo(s(A, c), arriba, s(A, c), abajo, "lib")!!.valor, 1e-6, "medida interior")
        assertEquals(4.15, A.medirParalelo(s(A, c), arriba, s(A, c), abajo, "eje")!!.valor, 1e-6)
        teclear(A, "3"); A.key("ok")
        assertEquals(3.0, A.medirParalelo(s(A, c), arriba, s(A, c), abajo, "lib")!!.valor, 1e-6)
        assertEquals(4, s(A, c).pts.size); assertTrue(s(A, c).closed)
        // el muro suelto, a 1.20 libres del cuarto; se mueve el muro (el que se tocó al final)
        val izq2 = lado(A, c) { a, b -> Math.abs(a.x) < 1e-9 && Math.abs(b.x) < 1e-9 }
        assertEquals(izq, izq2)
        elegir(A, c, izq); A.empezarParalelo(); tocar(A, Pt(-2.0, 1.5))
        assertEquals(m, A.ed!!.id)
        teclear(A, "1.2"); A.key("ok")
        assertEquals(1.2, A.medirParalelo(s(A, c), izq, s(A, m), 0, "lib")!!.valor, 1e-6)
        // cara exterior del cuarto en x = -0.15; el muro suelto (al centro, 0.15) queda con su eje en -0.15 - 1.20 - 0.075
        assertEquals(-1.425, s(A, m).pts[0].x, 1e-6)
    }

    @Test fun rechazaLoQueNoEsParaleloYLineasSinGrosor() {
        val A = plano(0.0); val m1 = muro(A, Pt(0.0, 0.0), Pt(6.0, 0.0))
        val chueco = muro(A, Pt(0.0, 2.0), Pt(6.0, 3.0))
        val m2 = muro(A, Pt(0.0, 5.0), Pt(6.0, 5.0))
        A.computeAtt(); A.fit(); A.render()
        val avisos = mutableListOf<String>(); A.alAviso = { avisos.add(it) }
        elegir(A, m1, 0); A.empezarParalelo()
        tocar(A, Pt(3.0, 2.5))
        assertNull(A.ed, "no abre el teclado"); assertTrue(A.colocando!!.startsWith("paralelo:"), "sigue esperando el otro")
        assertTrue(avisos.last().startsWith("No son paralelos"), avisos.last())
        tocar(A, Pt(3.0, 0.0)); assertTrue(avisos.last().contains("mismo muro"))
        tocar(A, Pt(3.0, 5.0))
        assertEquals(listOf("Separación"), A.teclado()!!.campos.map { it.second }, "sin grosor: un solo campo")
        assertEquals(5.0, A.medirParalelo(s(A, m1), 0, s(A, m2), 0, "lib")!!.valor, 1e-9)
        teclear(A, "0"); A.key("ok")
        assertEquals(5.0, A.medirParalelo(s(A, m1), 0, s(A, m2), 0, "lib")!!.valor, 1e-6, "cero no se aplica")
        if (A.ed != null) A.closePad(false)
        // Escape cancela la espera
        elegir(A, m1, 0); A.empezarParalelo(); A.quitarSeleccion(); assertNull(A.colocando)
        assertEquals(chueco, s(A, chueco).id)
    }
}
