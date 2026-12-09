package trazario.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** Selección por lado ("solo este muro") y por punto (elegir y borrar un vértice). */
class SeleccionTest {
    private fun plano(): Plano {
        val A = Plano(rnd = mulberry32(1)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = .15
        // un trazo abierto en U con un punto de más en el lado de abajo
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(0.0, 3.0), Pt(2.0, 3.0), Pt(4.0, 3.0), Pt(4.0, 0.0)), MutableList(4) { 0.0 }, false))
        A.computeAtt(); A.fit(); return A
    }
    private fun tocar(A: Plano, w: Pt) { val p = A.toS(w); A.down(1, p.x, p.y, "pen"); A.up(1) }

    @Test fun soloEsteMuro() {
        val A = plano(); val s = A.shapes[0]
        tocar(A, Pt(1.0, 3.0)) // lado 1
        assertEquals(s.id, A.selId); assertEquals("todo", A.estadoUi().modoSel)
        A.elegirAlcance("uno"); assertEquals(1, A.selLado); assertEquals("uno", A.estadoUi().modoSel)
        A.elegirGrosor(.30)
        assertEquals(listOf(.15, .30, .15, .15), A.shapes[0].ths)
        A.elegirRef("e"); assertEquals("e", A.shapes[0].ref(1)); assertEquals("i", A.shapes[0].ref(0))
        // otro toque en otro lado del mismo trazo: cambia el lado elegido
        tocar(A, Pt(0.0, 1.5)); assertEquals(0, A.selLado)
        A.elegirAlcance("todo"); A.elegirGrosor(.20)
        assertEquals(listOf(.20, .20, .20, .20), A.shapes[0].ths)
        A.deshacer(); assertEquals(listOf(.15, .30, .15, .15), A.shapes[0].ths)
    }

    @Test fun elegirYBorrarPunto() {
        val A = plano()
        tocar(A, Pt(1.0, 3.0)); val id = A.selId
        tocar(A, Pt(2.0, 3.0)) // el vértice de más
        assertEquals(id, A.selId); assertEquals(2, A.selPunto); assertEquals(true, A.estadoUi().puedeBorrarPunto)
        A.borrarPunto()
        val s = A.shapes[0]
        assertEquals(listOf(Pt(0.0, 0.0), Pt(0.0, 3.0), Pt(4.0, 3.0), Pt(4.0, 0.0)), s.pts)
        assertEquals(3, s.bulge.size); assertEquals(3, s.ths.size); assertEquals(3, s.refs.size); assertEquals(3, s.fixed.size)
        assertNull(A.selPunto)
        A.deshacer(); assertEquals(5, A.shapes[0].pts.size)
    }

    @Test fun arrastrarVerticeSigueFuncionando() {
        val A = plano(); tocar(A, Pt(1.0, 3.0))
        val p = A.toS(Pt(2.0, 3.0)); A.down(1, p.x, p.y, "pen"); A.move(1, p.x, p.y + 40); A.up(1)
        val s = A.shapes[0]; assertEquals(3.0 + 40 / A.view.z, s.pts[2].y, 1e-6); assertNull(A.selPunto)
    }

    @Test fun puntaDeCerradoYExtremos() {
        val A = Plano(rnd = mulberry32(1)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = .15
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(4.0, 0.0), Pt(4.0, 3.0), Pt(0.0, 3.0)), MutableList(4) { 0.0 }, true)); A.computeAtt(); A.fit()
        tocar(A, Pt(2.0, 0.0)); tocar(A, Pt(0.0, 0.0)); assertEquals(0, A.selPunto)
        A.borrarPunto()
        val s = A.shapes[0]; assertEquals(true, s.closed); assertEquals(listOf(Pt(4.0, 0.0), Pt(4.0, 3.0), Pt(0.0, 3.0)), s.pts); assertEquals(3, s.ths.size)
        // con 3 puntos ya no se puede quitar otro
        tocar(A, Pt(4.0, 1.5)); tocar(A, Pt(4.0, 0.0)); assertEquals(false, A.estadoUi().puedeBorrarPunto)
    }

    @Test fun dedoAbreCota() {
        val A = plano(); A.render()
        val L = A.labels.first()
        A.down(5, L.cx, L.cy, "touch"); A.up(5)
        assertEquals(true, A.padVisible)
        A.closePad(true)
        // arrastrar con el dedo sigue moviendo el plano y no abre nada
        val vx = A.view.x; A.down(5, 300.0, 300.0, "touch"); A.move(5, 360.0, 300.0); A.up(5)
        assertEquals(false, A.padVisible); assertEquals(vx + 60, A.view.x, 1e-9)
        // un toque con el dedo sobre un trazo lo elige
        val p = A.toS(Pt(0.0, 1.5)); A.down(5, p.x, p.y, "touch"); A.up(5); assertEquals(A.shapes[0].id, A.selId)
    }

    @Test fun cotasOcultas() {
        val A = plano(); A.soltar(Reconocido(mutableListOf(Pt(6.0, 0.0), Pt(9.0, 0.0), Pt(9.0, 2.0)), MutableList(2) { 0.0 }, false)); A.computeAtt(); A.fit(); A.render()
        val todas = A.labels.size; assertEquals(true, todas >= 6)
        A.alternarCotas(); assertEquals(false, A.prefs.cotas); assertEquals(0, A.labels.size)
        // tocar un trazo muestra solo sus cotas, y se pueden abrir
        tocar(A, Pt(1.0, 3.0)); val id = A.selId
        assertEquals(true, A.labels.isNotEmpty()); assertEquals(true, A.labels.all { it.id == id })
        A.quitarSeleccion(); assertEquals(0, A.labels.size)
        A.alternarCotas(); assertEquals(todas, A.labels.size)
        assertEquals(false, Formato.leerPrefs(Formato.prefsJson(Prefs(cotas = false))).cotas)
    }
}
