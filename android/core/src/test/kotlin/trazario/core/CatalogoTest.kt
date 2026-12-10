package trazario.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import trazario.core.Simbolos.C
import trazario.core.Simbolos.L
import trazario.core.Simbolos.T
import trazario.core.Simbolos.Trazo
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.Path2D
import java.awt.image.BufferedImage

/** 2.10: la biblioteca grande. Claves únicas, dibujos sanos y una hoja de muestra para revisarlos a ojo. */
class CatalogoTest {
    private fun puntos(t: List<Trazo>): List<Pt> = t.flatMap { when (it) { is L -> it.p; is C -> listOf(Pt(it.c.x - it.r, it.c.y - it.r), Pt(it.c.x + it.r, it.c.y + it.r)); is T -> listOf(it.p) } }

    @Test fun clavesUnicasYDibujosSanos() {
        val claves = Muebles.TODOS.map { it.clave }
        assertEquals(claves.size, claves.toSet().size, "claves repetidas: ${claves.groupBy { it }.filter { it.value.size > 1 }.keys}")
        val sim = Simbolos.TODOS.map { it.clave }; assertEquals(sim.size, sim.toSet().size)
        println("Catálogo: ${Muebles.TODOS.size} piezas + ${Simbolos.TODOS.size} símbolos = ${Muebles.TODOS.size + Simbolos.TODOS.size}")
        assertTrue(Muebles.TODOS.size + Simbolos.TODOS.count { it.enCatalogo } >= 200)
        for (m in Muebles.TODOS) {
            val t = m.dibujo(m.ancho, m.fondo); assertTrue(t.isNotEmpty(), m.clave)
            val p = puntos(t); assertTrue(p.all { it.x.isFinite() && it.y.isFinite() }, m.clave)
            // nada se sale mucho de su caja (las sillas y bancos pueden asomar ~0.8 m)
            val lim = Js.max(m.ancho, m.fondo) / 2 + .9
            assertTrue(p.all { Js.abs(it.x) <= lim && Js.abs(it.y) <= lim }, "${m.clave} se sale de su caja")
            // también con otras medidas (el teclado deja cambiarlas)
            assertTrue(puntos(m.dibujo(m.ancho * 1.7, m.fondo * .6)).all { it.x.isFinite() && it.y.isFinite() }, m.clave)
        }
        // las claves viejas siguen (archivos de antes)
        for (k in listOf("cama_ind", "sofa3", "mesa4", "gabinete", "wc_m", "closet", "consola", "mesa_ext", "auto", "arbol", "cesped", "puerta_z", "ventana_z", "barandal_z", "persona_z", "palmera_z"))
            assertTrue(Muebles.de(k) != null, k)
        assertEquals("Lavado", Muebles.espacioDe("Lavandería")?.nombre); assertEquals("Oficina", Muebles.espacioDe("Despacho")?.nombre)
        assertTrue(Muebles.seApoya("puerta_vidrio_z")); assertTrue(!Muebles.seApoya("toldo_z")); assertTrue(!Muebles.seApoya("ventanal_z".let { "ventana_ventanal_z" }))
    }

    @Test fun hojaDeMuestra() {
        val grupos = (Muebles.ESPACIOS + Muebles.VEGETACION + Muebles.ALZADO).map { e -> e.nombre to e.muebles.map { m -> Triple(m.nombre, m.dibujo(m.ancho, m.fondo), Js.max(m.ancho, m.fondo)) } } +
            Simbolos.TODOS.filter { it.enCatalogo }.groupBy { it.grupo }.map { (g, l) -> "Símbolos · $g" to l.map { s -> Triple(s.nombre, s.trazos, s.radio * 2) } }
        val col = 10; val celda = 150; val tit = 34
        val filas = grupos.sumOf { (it.second.size + col - 1) / col }
        val img = BufferedImage(col * celda, filas * celda + grupos.size * tit, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics(); g.color = Color.WHITE; g.fillRect(0, 0, img.width, img.height)
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        var y0 = 0
        for ((nombre, piezas) in grupos) {
            g.color = Color.BLACK; g.font = Font("SansSerif", Font.BOLD, 20); g.drawString("$nombre (${piezas.size})", 8, y0 + 25); y0 += tit
            piezas.forEachIndexed { i, (n, t, tam) ->
                val cx = (i % col) * celda + celda / 2.0; val cy = y0 + (i / col) * celda + celda / 2.0 - 8
                val esc = (celda - 40) / Js.max(tam + .4, .3)
                g.color = Color(0, 0, 0); g.stroke = BasicStroke(1.2f)
                for (tr in t) when (tr) {
                    is L -> { val p = Path2D.Double(); tr.p.forEachIndexed { k, q -> if (k == 0) p.moveTo(cx + q.x * esc, cy + q.y * esc) else p.lineTo(cx + q.x * esc, cy + q.y * esc) }; if (tr.cerrada) p.closePath(); g.draw(p) }
                    is C -> g.draw(Ellipse2D.Double(cx + (tr.c.x - tr.r) * esc, cy + (tr.c.y - tr.r) * esc, 2 * tr.r * esc, 2 * tr.r * esc))
                    is T -> { g.font = Font("SansSerif", Font.PLAIN, Js.max(8.0, tr.h * esc).toInt()); val w = g.fontMetrics.stringWidth(tr.t); g.drawString(tr.t, (cx + tr.p.x * esc - w / 2).toFloat(), (cy + tr.p.y * esc + tr.h * esc * .35).toFloat()) }
                }
                g.color = Color.DARK_GRAY; g.font = Font("SansSerif", Font.PLAIN, 12); val w = g.fontMetrics.stringWidth(n)
                g.drawString(n, (cx - w / 2).toFloat(), (y0 + (i / col) * celda + celda - 6).toFloat())
            }
            y0 += (piezas.size + col - 1) / col * celda
        }
        java.io.File("/tmp/vn").mkdirs(); javax.imageio.ImageIO.write(img, "png", java.io.File("/tmp/vn/catalogo.png"))
    }
}
