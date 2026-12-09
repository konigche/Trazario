package trazario.app

import android.graphics.Bitmap

/**
 * M11 (2.3): el plano de la pantalla en blanco y negro puros, con los grises tramados (matriz de Bayer 4×4).
 *
 * Por qué: el modo rápido de Viwoods (FAST, 1 bit) muestra los grises como negro o blanco, y el modo de calidad (GL16,
 * 16 grises) los vuelve a pintar como gris. Al soltar el trazo el panel pasaba de uno a otro y todos los grises del
 * plano (cuadrícula, rayado de muros, bordes suavizados) cambiaban a la vez: se veía refrescar todo el lienzo. Con el
 * plano ya en 1 bit los dos modos muestran los mismos píxeles y solo cambia lo que de verdad cambió.
 *
 * Solo toca el bitmap de la pantalla: el DXF, el DWG, el PDF y las imágenes se pintan aparte y no se traman.
 * Es idempotente (un píxel blanco o negro se queda igual), así que repintar solo una parte del plano no lo daña.
 */
object Tramado {
    private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
    /** Umbral de cada celda en la escala de luminancia ×16: blanco si l·16 > umbral. */
    private val UMBRAL = IntArray(16) { BAYER[it] * 255 + 127 }
    private const val BLANCO = -1 // 0xFFFFFFFF
    private const val NEGRO = -0x1000000 // 0xFF000000
    private var buf: IntArray? = null

    /** Trama el bitmap en su lugar. Devuelve los ms que tardó. */
    fun aplicar(b: Bitmap): Double = aplicar(b, listOf(android.graphics.Rect(0, 0, b.width, b.height)))

    /** M13 (2.4): trama solo los rectángulos [zonas] (px del bitmap), lo único que cambió al soltar. */
    fun aplicar(b: Bitmap, zonas: List<android.graphics.Rect>): Double {
        val t0 = System.nanoTime()
        for (z0 in zonas) {
            val z = android.graphics.Rect(z0)
            if (!z.intersect(0, 0, b.width, b.height)) continue
            val w = z.width(); val h = z.height(); val n = w * h
            var px = buf; if (px == null || px.size < n) { px = IntArray(n); buf = px }
            b.getPixels(px, 0, w, z.left, z.top, w, h)
            var i = 0
            for (y in z.top until z.bottom) {
                val fila = (y and 3) shl 2
                for (x in z.left until z.right) {
                    val c = px[i]
                    if (c != BLANCO && c != NEGRO) {
                        val l = ((c shr 16 and 255) * 77 + (c shr 8 and 255) * 150 + (c and 255) * 29) shr 8
                        px[i] = if (l * 16 > UMBRAL[fila + (x and 3)]) BLANCO else NEGRO
                    }
                    i++
                }
            }
            b.setPixels(px, 0, w, z.left, z.top, w, h)
        }
        return (System.nanoTime() - t0) / 1e6
    }
}
