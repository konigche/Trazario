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
    private var buf: IntArray? = null

    /** Trama el bitmap en su lugar. Devuelve los ms que tardó. */
    fun aplicar(b: Bitmap): Double = aplicar(b, listOf(android.graphics.Rect(0, 0, b.width, b.height)))

    /**
     * M13 (2.4): trama solo los rectángulos [zonas] (px del bitmap), lo único que cambió al soltar.
     * M22 (2.13): con «Tramar con todos los núcleos», cada rectángulo grande se reparte en bandas entre los núcleos
     * (mismos píxeles; `TramaTest`). Apagada = 2.12.2, en un solo núcleo.
     */
    fun aplicar(b: Bitmap, zonas: List<android.graphics.Rect>): Double {
        val t0 = System.nanoTime()
        val paralelo = AjustesLapiz.tramaNucleos
        // M24 (2.14): si lo que cambió es más de la mitad de la pantalla, se copia todo el bitmap de un jalón (memoria
        // cruda) en vez de píxel por píxel con conversión. La medición de 2.13.1 dio ~90 ms de copia contra ~6 ms de cálculo.
        if (AjustesLapiz.copiaRapida && b.config == Bitmap.Config.ARGB_8888) {
            var area = 0L
            for (z in zonas) { val q = android.graphics.Rect(z); if (q.intersect(0, 0, b.width, b.height)) area += q.width().toLong() * q.height() }
            if (area * 2 >= b.width.toLong() * b.height) { completoCrudo(b, paralelo); return (System.nanoTime() - t0) / 1e6 }
        }
        for (z0 in zonas) {
            val z = android.graphics.Rect(z0)
            if (!z.intersect(0, 0, b.width, b.height)) continue
            val w = z.width(); val h = z.height(); val n = w * h
            var px = buf; if (px == null || px.size < n) { px = IntArray(n); buf = px }
            b.getPixels(px, 0, w, z.left, z.top, w, h)
            if (paralelo) trazario.core.Trama.paralelo(px, w, h, z.left, z.top) else trazario.core.Trama.renglones(px, w, z.left, z.top, 0, h)
            b.setPixels(px, 0, w, z.left, z.top, w, h)
        }
        return (System.nanoTime() - t0) / 1e6
    }

    private var crudo: IntArray? = null
    /** M24: todo el bitmap en crudo (copyPixelsToBuffer/FromBuffer, sin conversión de color). Mismo dibujo (`TramaTest`). */
    fun completoCrudo(b: Bitmap, paralelo: Boolean = AjustesLapiz.tramaNucleos) {
        val n = b.width * b.height
        var px = crudo; if (px == null || px.size != n) { px = IntArray(n); crudo = px }
        val ib = java.nio.IntBuffer.wrap(px)
        b.copyPixelsToBuffer(ib)
        if (paralelo) trazario.core.Trama.paralelo(px, b.width, b.height, 0, 0, crudo = true) else trazario.core.Trama.renglones(px, b.width, 0, 0, 0, b.height, crudo = true)
        ib.rewind(); b.copyPixelsFromBuffer(ib)
    }
}
