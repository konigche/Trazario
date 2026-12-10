package trazario.core

import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * M11 (2.3) y M22 (2.13): los grises del plano a blanco y negro puros con la matriz de Bayer 4×4, sobre los píxeles
 * ARGB de un rectángulo. Vive en el núcleo (JVM puro) para poder probar que la versión en varios núcleos da los mismos
 * píxeles que la de uno.
 */
object Trama {
    private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
    /** Umbral de cada celda en la escala de luminancia ×16: blanco si l·16 > umbral. */
    private val UMBRAL = IntArray(16) { BAYER[it] * 255 + 127 }
    const val BLANCO = -1 // 0xFFFFFFFF
    const val NEGRO = -0x1000000 // 0xFF000000

    /**
     * Trama los renglones [f0, f1) de [px] (ancho w, el rectángulo empieza en [left], [top] del bitmap).
     * M24 (2.14): con [crudo] los píxeles vienen tal como están en la memoria del bitmap (copyPixelsToBuffer):
     * 0xAABBGGRR en vez de 0xAARRGGBB. Solo cambia dónde está el rojo y el azul; blanco y negro puros son iguales.
     */
    fun renglones(px: IntArray, w: Int, left: Int, top: Int, f0: Int, f1: Int, crudo: Boolean = false) {
        val sr = if (crudo) 0 else 16; val sb = if (crudo) 16 else 0
        for (f in f0 until f1) {
            val fila = ((top + f) and 3) shl 2
            var i = f * w
            for (x in left until left + w) {
                val c = px[i]
                if (c != BLANCO && c != NEGRO) {
                    val l = ((c shr sr and 255) * 77 + (c shr 8 and 255) * 150 + (c shr sb and 255) * 29) shr 8
                    px[i] = if (l * 16 > UMBRAL[fila + (x and 3)]) BLANCO else NEGRO
                }
                i++
            }
        }
    }

    /** Hilos para tramar en paralelo: uno por núcleo (máximo 8), creados una vez. */
    val nucleos = Math.min(8, Math.max(1, Runtime.getRuntime().availableProcessors()))
    private val hilos: ExecutorService by lazy {
        Executors.newFixedThreadPool(nucleos) { r -> Thread(r, "trama").apply { isDaemon = true; priority = Thread.NORM_PRIORITY } }
    }

    /**
     * Como [renglones] para todo el rectángulo, repartido en bandas entre los núcleos. Cada renglón solo depende de sí
     * mismo, así que el resultado es idéntico. Rectángulos chicos (menos de 64 renglones o 40 000 píxeles) van en uno.
     */
    fun paralelo(px: IntArray, w: Int, h: Int, left: Int, top: Int, crudo: Boolean = false) {
        if (nucleos == 1 || h < 64 || w.toLong() * h < 40_000) { renglones(px, w, left, top, 0, h, crudo); return }
        val partes = nucleos; val paso = (h + partes - 1) / partes
        val tareas = ArrayList<Callable<Unit>>(partes)
        var f = 0
        while (f < h) { val a = f; val b = Math.min(h, f + paso); tareas.add(Callable { renglones(px, w, left, top, a, b, crudo) }); f = b }
        for (r in hilos.invokeAll(tareas)) r.get()
    }

    /** ARGB ↔ formato crudo de la memoria (cambia rojo por azul; es su propia inversa). */
    fun cambiarRojoAzul(c: Int): Int = (c and 0xFF00FF00.toInt()) or ((c shr 16) and 255) or ((c and 255) shl 16)
}
