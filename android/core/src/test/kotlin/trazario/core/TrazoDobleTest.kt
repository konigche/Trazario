package trazario.core

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 2.17 «trazo doble»: al corregir un trazo a mano alzada se sigue viendo tu línea y se mide la geometría corregida. */
class TrazoDobleTest {
    private fun png(A: Plano, n: String) { val l = LienzoJava2D(1100, 820, 1.0); A.pintar(l); java.io.File("/tmp/vn").mkdirs(); javax.imageio.ImageIO.write(l.img, "png", java.io.File("/tmp/vn/$n.png")) }

    @Test fun corregirConservaLaLineaYMideExacto() {
        val A = Plano(rnd = mulberry32(5)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = .15; A.prefs.k = 0.0
        A.view.z = 60.0; A.view.x = 150.0; A.view.y = 120.0
        // un cuarto de 6 × 4 dibujado con temblor de mano (2–4 cm)
        val esquinas = listOf(Pt(0.0, 0.0), Pt(6.0, 0.0), Pt(6.0, 4.0), Pt(0.0, 4.0), Pt(0.0, 0.0))
        val P = ArrayList<Pt>()
        for (k in 0 until 4) { val a = esquinas[k]; val b = esquinas[k + 1]
            for (i in 0 until 60) { val t = i / 60.0; val w = Math.sin(t * Math.PI * 3 + k) * .035
                val nx = -(b.y - a.y) / D(a, b); val ny = (b.x - a.x) / D(a, b)
                P.add(Pt(a.x + (b.x - a.x) * t + nx * w, a.y + (b.y - a.y) * t + ny * w)) } }
        P.add(Pt(.01, .01))
        val s = P.map { A.toS(it) }; A.down(1, s[0].x, s[0].y, "pen"); for (q in s.drop(1)) A.move(1, q.x, q.y); A.up(1)
        val libre = A.shapes.single(); assertTrue(libre.libre, "a 0 % queda a mano alzada")
        png(A, "doble-0-libre")
        A.selId = libre.id; A.corregirLibre()
        val f = A.shapes.single { it.id == A.selId }
        assertFalse(f.libre); assertEquals(f.pts.size, f.manoIdx.size, "cada vértice tiene su punto de la línea")
        assertTrue(A.usaMano(f))
        png(A, "doble-1-corregido")
        // al guardar y abrir, la línea sigue
        val h = Formato.leerHoja(Formato.hojaJson(Formato.Hoja("h", "x", A.shapes, A.nextId)), "h")
        val g = h.shapes.single { it.id == f.id }; assertEquals(f.mano.size, g.mano.size); assertEquals(f.manoIdx, g.manoIdx)
        // se mide exacto: escribir 7.00 en el primer lado lo deja en 7.00 y tu línea se estira con él
        A.openPad(f.id, 0); for (ch in "7") A.key(ch.toString()); A.key("ok")
        val f2 = A.shapes.single { it.id == f.id }
        assertEquals(7.0, D(f2.pts[0], f2.pts[1]), 1e-6)
        assertTrue(A.usaMano(f2)); png(A, "doble-2-medido")
        // apagado: se ve como siempre
        A.prefs.trazoDoble = false; assertFalse(A.usaMano(f2)); png(A, "doble-3-apagado")
        // archivos viejos: sin línea, se ve como siempre
        val viejo = Forma(1, false, mutableListOf(Pt(0.0, 0.0), Pt(1.0, 0.0)), mutableListOf(0.0), mutableListOf(.15), mutableListOf(false), 1.0)
        assertTrue(Formato.leerHoja(Formato.hojaJson(Formato.Hoja("v", "x", mutableListOf(viejo), 2)), "v").shapes.single().mano.isEmpty())
    }
}
