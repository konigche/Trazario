package trazario.core

import org.junit.jupiter.api.Test
import kotlin.test.assertTrue

/**
 * M25 (2.16.1): arrastrar (vértice, vano, mueble) y elegir repintando solo lo que cambia da el mismo plano que pintar
 * todo. Dos planos idénticos reciben los mismos toques: uno con M25 y otro sin; cada cuadro se compara píxel por píxel.
 */
class ZonasM25Test {
    private val W = 1100; private val H = 820
    private fun casa(m25: Boolean, L: LienzoJava2D, ocultas: Boolean): Plano {
        val A = Plano(rnd = mulberry32(1)); A.arrancar(W.toDouble(), H.toDouble()); A.shapes = mutableListOf(); A.curTh = .15
        if (ocultas) { A.prefs.cotas = false; A.prefs.areas = false }
        A.pinturaParcial = true; A.zonasM25 = m25; A.lienzo = L; A.alPedirPintar = {}
        val s = A.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(12.0, 0.0), Pt(12.0, 9.0), Pt(0.0, 9.0)), MutableList(4) { 0.0 }, true))
        s.vanos.add(Vano(0, 3.0, .9, "puerta")); s.vanos.add(Vano(2, 6.0, 1.5, "ventana", alfeizar = .9, dintel = 2.1))
        A.soltar(Reconocido(mutableListOf(Pt(6.0, 0.0), Pt(6.0, 5.0)), mutableListOf(0.0), false))
        A.soltar(Reconocido(mutableListOf(Pt(6.0, 5.0), Pt(9.0, 5.0)), mutableListOf(0.0), false))
        A.elems.add(Elemento(900, "mueble", 3.0, 6.0, clave = "cama_queen", ancho = 1.6, fondo = 2.0))
        A.computeAtt(); A.changed(); A.fit(); A.render()
        return A
    }
    private fun dif(a: LienzoJava2D, b: LienzoJava2D): Int {
        var n = 0
        for (y in 0 until H) for (x in 0 until W) if (Math.abs((a.img.getRGB(x, y) and 0xff) - (b.img.getRGB(x, y) and 0xff)) > 96) n++
        return n
    }

    @Test fun conCotasYAreas() = escenario(false)
    @Test fun conCotasYAreasOcultas() = escenario(true)

    private fun escenario(ocultas: Boolean) {
        val La = LienzoJava2D(W, H); val Lb = LienzoJava2D(W, H)
        val A = casa(true, La, ocultas); val B = casa(false, Lb, ocultas)
        var zonas = 0; var cuadros = 0; var peor = 0; var area = 0.0
        fun ambos(f: (Plano) -> Unit, que: String) {
            f(A); f(B)
            val d = dif(La, Lb); cuadros++
            if (A.porM25) { zonas++; area += A.zonasUltimas.sumOf { (it[2] - it[0]) * (it[3] - it[1]) } / (W * H) }
            if (d > peor) { peor = d; java.io.File("/tmp/uni").mkdirs()
                javax.imageio.ImageIO.write(La.img, "png", java.io.File("/tmp/uni/m25-zonas$ocultas.png")); javax.imageio.ImageIO.write(Lb.img, "png", java.io.File("/tmp/uni/m25-completo$ocultas.png")) }
            println("M25${if (ocultas) " ocultas" else ""} $que: ${if (A.porM25) "zonas ${A.zonasUltimas.size} (${"%.0f".format(A.zonasUltimas.sumOf { (it[2] - it[0]) * (it[3] - it[1]) } / (W * H) * 100)} %) " + A.zonasUltimas.joinToString(" ") { z -> z.joinToString(",") { "%.0f".format(it) } } else "completo (" + A.motivoM25 + ")"}, píxeles distintos $d")
        }
        fun toque(P: Plano, w: Pt) { val q = P.toS(w); P.down(1, q.x, q.y, "touch"); P.up(1) }
        fun arrastre(P: Plano, de: Pt, a: Pt, pasos: Int, i: Int, tipo: String = "touch") { val q0 = P.toS(de); val q1 = P.toS(a)
            if (i == 0) P.down(1, q0.x, q0.y, tipo)
            val t = (i + 1).toDouble() / pasos; P.move(1, q0.x + (q1.x - q0.x) * t, q0.y + (q1.y - q0.y) * t)
            assertTrue(P.mode in setOf("drag", "vano", "elem"), "arrastrando: ${P.mode}"); P.pintarPedido() }

        // elegir: el muro divisorio, luego el cuarto de afuera, luego nada (R3)
        ambos({ toque(it, Pt(6.0, 2.5)) }, "elegir divisorio")
        ambos({ toque(it, Pt(9.0, 0.0)) }, "elegir muro de afuera")
        // arrastrar la esquina de abajo a la derecha (vértice de un trazo elegido)
        for (i in 0 until 6) ambos({ arrastre(it, Pt(12.0, 9.0), Pt(13.0, 10.0), 6, i) }, "vértice $i")
        ambos({ it.up(1) }, "soltar vértice")
        // elegir y arrastrar la puerta
        fun elegir(P: Plano, w: Pt) { val q = P.toS(w); assertTrue(P.elegirEn(q.x, q.y)) }
        ambos({ elegir(it, Pt(3.0, 0.0)) }, "elegir puerta")
        for (i in 0 until 5) ambos({ arrastre(it, Pt(3.0, 0.0), Pt(4.5, 0.0), 5, i, "pen") }, "puerta $i")
        ambos({ it.up(1) }, "soltar puerta")
        // elegir y arrastrar el mueble
        ambos({ elegir(it, Pt(3.0, 6.0)) }, "elegir mueble")
        for (i in 0 until 5) ambos({ arrastre(it, Pt(3.0, 6.0), Pt(2.0, 5.0), 5, i, "pen") }, "mueble $i")
        ambos({ it.up(1) }, "soltar mueble")
        ambos({ toque(it, Pt(20.0, 20.0)) }, "soltar la selección")

        println("M25 $zonas de $cuadros cuadros por zonas, área media ${"%.0f".format(if (zonas > 0) area / zonas * 100 else 0.0)} % (sumando encimadas), peor $peor píxeles")
        assertTrue(zonas >= 10, "la mayoría de los cuadros del arrastre van por zonas: $zonas")
        assertTrue(peor < 400, "por zonas queda igual que completo: $peor píxeles distintos")
    }
}
