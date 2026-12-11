package trazario.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** 2.18.1: la barra contra el muro (a escuadra y desde su cara), no como muro con inglete. */
class Version2181Test {
    private fun plano(): Plano { val A = Plano(rnd = mulberry32(5)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = .15; return A }
    private fun png(A: Plano, n: String) { A.fit(); A.render(); val l = LienzoJava2D(1100, 820, 1.0); A.pintar(l); java.io.File("/tmp/v2181").mkdirs(); javax.imageio.ImageIO.write(l.img, "png", java.io.File("/tmp/v2181/$n.png")) }
    private fun s(A: Plano, id: Int) = A.shapes.first { it.id == id }
    private fun rect(A: Plano, x0: Double, y0: Double, w: Double, h: Double) =
        A.soltar(Reconocido(mutableListOf(Pt(x0, y0), Pt(x0 + w, y0), Pt(x0 + w, y0 + h), Pt(x0, y0 + h)), MutableList(4) { 0.0 }, true))

    @Test fun ladoDelCuartoComoBarra() {
        // un trazo en U: muro, barra (lado de abajo), muro; la barra debe ir de cara a cara de los muros, a escuadra
        val A = plano()
        val u = A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(0.0, 3.0), Pt(3.0, 3.0), Pt(3.0, 0.0)), MutableList(3) { 0.0 }, false)).id
        // muros dibujados por su eje (así la barra no puede empezar en la línea: debe ir a la cara)
        s(A, u).refs.clear(); s(A, u).refs.addAll(List(3) { "c" })
        A.computeAtt(); A.fit(); A.render()
        val q = A.toS(Pt(1.5, 3.0)); A.elegirEn(q.x, q.y); A.elegirAlcance("uno"); A.convertir("barra"); A.closePad(true)
        val sh = s(A, u); assertEquals("barra", sh.uso(1))
        val (atras, frente) = A.barraContorno(sh, 1)!!
        val c0 = cara(sh, 1, true); val c1 = cara(sh, -1, true)
        println("barra atras=$atras frente=$frente  caras muro izq ${c0.pts} der ${c1.pts}")
        // a escuadra: las puntas de cada cara tienen la misma x (atrás y enfrente)
        assertEquals(atras[0].x, frente[0].x, 1e-6, "inicio a escuadra"); assertEquals(atras[1].x, frente[1].x, 1e-6, "final a escuadra")
        // y empiezan en la cara de los muros, no en su eje
        val xs = listOf(atras[0].x, atras[1].x).sorted()
        assertEquals(.075, xs[0], 1e-6, "empieza en la cara del muro"); assertEquals(2.925, xs[1], 1e-6, "termina en la cara del otro")
        png(A, "u-barra")
    }

    @Test fun barraSobreElMuroYEnT() {
        val A = plano(); val r = rect(A, 0.0, 0.0, 5.0, 4.0); r.refs.clear(); r.refs.addAll(List(4) { "c" })
        // línea dibujada sobre el eje del muro de la izquierda (x = 0), a lo largo
        val sobre = A.soltar(Reconocido(mutableListOf(Pt(0.0, 3.6), Pt(0.0, .4)), mutableListOf(0.0), false)).id
        // línea que sale del muro de arriba (T), hacia adentro: una península
        val pen = A.soltar(Reconocido(mutableListOf(Pt(3.5, 0.0), Pt(3.5, 2.0)), mutableListOf(0.0), false)).id
        A.computeAtt(); A.fit(); A.render()
        A.selId = sobre; A.convertir("barra"); A.closePad(true)
        A.selId = pen; A.convertir("barra"); A.closePad(true)
        val muro = A.shapes[0]; val ci = cara(muro, 1, true).pts + cara(muro, -1, true).pts
        val (a1, f1) = A.barraContorno(s(A, sobre), 0)!!
        println("sobre: atras=$a1 frente=$f1 caras del cuarto=$ci")
        // la barra sobre el muro empieza en su cara de adentro (x = grosor interior del muro), no en x = 0
        assertEquals(.075, Math.min(a1[0].x, f1[0].x), 1e-6, "sobre el eje: empieza en la cara de adentro"); assertEquals(.525, Math.max(a1[0].x, f1[0].x), 1e-6)
        val (a2, f2) = A.barraContorno(s(A, pen), 0)!!
        println("península: atras=$a2 frente=$f2")
        assertEquals(a2[0].y, f2[0].y, 1e-6, "contra el muro, a escuadra")
        assertEquals(.075, a2[0].y, 1e-6, "empieza en la cara del muro, no en su eje")
        png(A, "sobre-y-t")
        // DXF: la barra va en MOBILIARIO
        assertTrue(buildDXFNuevo(A).contains("MOBILIARIO"))
    }
}
