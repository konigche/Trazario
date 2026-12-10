package trazario.core

import org.junit.jupiter.api.Test
import kotlin.test.assertTrue

/** M22: tramar en varios núcleos da exactamente los mismos píxeles que en uno. */
class TramaTest {
    @Test fun paraleloIgualAUnNucleo() {
        val r = mulberry32(7)
        for ((w, h, l, t) in listOf(listOf(1920, 2500, 0, 0), listOf(333, 517, 13, 61), listOf(40, 30, 3, 2), listOf(1200, 65, 7, 1))) {
            val a = IntArray(w * h) { val g = (r() * 255).toInt(); if (r() < .3) Trama.BLANCO else if (r() < .1) Trama.NEGRO else (0xFF shl 24) or (g shl 16) or ((g * 3 / 4) shl 8) or (g / 2) }
            val b = a.copyOf()
            Trama.renglones(a, w, l, t, 0, h)
            Trama.paralelo(b, w, h, l, t)
            assertTrue(a.contentEquals(b), "distinto en ${w}x$h")
        }
    }

    /** M24: tramar los píxeles crudos de la memoria (rojo y azul cambiados) da el mismo dibujo. */
    @Test fun crudoIgualQueArgb() {
        val r = mulberry32(11)
        val (w, h) = 517 to 333
        val argb = IntArray(w * h) { if (r() < .3) Trama.BLANCO else if (r() < .1) Trama.NEGRO else (0xFF shl 24) or ((r() * 255).toInt() shl 16) or ((r() * 255).toInt() shl 8) or (r() * 255).toInt() }
        val crudo = IntArray(argb.size) { Trama.cambiarRojoAzul(argb[it]) }
        Trama.renglones(argb, w, 5, 9, 0, h)
        Trama.paralelo(crudo, w, h, 5, 9, crudo = true)
        for (i in argb.indices) assertTrue(argb[i] == Trama.cambiarRojoAzul(crudo[i]), "distinto en el píxel $i")
        assertTrue(Trama.cambiarRojoAzul(Trama.cambiarRojoAzul(0x12345678)) == 0x12345678)
    }
}
