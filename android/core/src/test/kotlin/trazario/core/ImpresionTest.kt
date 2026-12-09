package trazario.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ImpresionTest {
    private fun casa(): Plano {
        val A = Plano(rnd = mulberry32(9)); A.arrancar(1100.0, 820.0); A.shapes = mutableListOf(); A.curTh = .15
        A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(9.0, 0.0), Pt(9.0, 6.0), Pt(0.0, 6.0)), MutableList(4) { 0.0 }, true))
        A.computeAtt(); A.shapes[0].nombre = "Sala"; return A
    }

    @Test fun unMetroSonDiezMilimetrosA1a100() {
        val A = casa(); val p = Impresion.componer(A, Impresion.HOJAS[0], 100)
        // 1 m en el papel: z (unidades de pantalla por m) × K (pt por unidad) / (pt por mm)
        assertEquals(10.0, p.vista.z * Impresion.K / Impresion.PT_MM, 1e-9)
        assertEquals(20.0, Impresion.componer(A, Impresion.HOJAS[0], 50).vista.z * Impresion.K / Impresion.PT_MM, 1e-9)
        assertTrue(p.cabe); assertTrue(p.horizontal) // 9 × 6 m va mejor acostada
        // 9 × 6 m más 24 mm de cotas por lado: en A3 acostada cabe a 1:50 (228 × 168 mm); en carta, a 1:75 (168 × 128 mm)
        assertEquals(50, Impresion.mejorEscala(A, Impresion.HOJAS[2]))
        assertEquals(75, Impresion.mejorEscala(A, Impresion.HOJAS[0]))
        val q = Impresion.planoParaImprimir(A, p)
        // el dibujo queda dentro de su zona
        val a = q.toS(Pt(0.0, 0.0)); val b = q.toS(Pt(9.0, 6.0))
        assertTrue(a.x * Impresion.K > p.dibujo.x0 && b.x * Impresion.K < p.dibujo.x1 && a.y * Impresion.K > p.dibujo.y0 && b.y * Impresion.K < p.dibujo.y1)
        assertEquals(listOf("Sala" to 54.0), Impresion.areas(A).map { it.first to Js.round(it.second * 100) / 100 })
        // vista previa: la página como la imprime la app (sin el cuadro, que lo dibuja Android)
        val l = LienzoJava2D(q.W.toInt(), q.H.toInt(), 1.5 * Impresion.K); q.pintar(l)
        java.io.File("/tmp/vn").mkdirs(); javax.imageio.ImageIO.write(l.img, "png", java.io.File("/tmp/vn/pdf.png"))
    }
}
