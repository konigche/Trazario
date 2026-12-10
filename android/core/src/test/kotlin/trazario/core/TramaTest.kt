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
}
