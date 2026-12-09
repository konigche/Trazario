package trazario.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.view.Gravity
import android.widget.LinearLayout
import trazario.app.Estilo.dp
import trazario.core.Impresion
import trazario.core.Js
import trazario.core.Plano
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** PDF a escala: el mismo dibujo del plano (sin cuadrícula) y un cuadro de datos con escala gráfica y áreas. */
object Pdf {
    fun bytes(pl: Plano, hoja: Impresion.Hoja, escala: Int, proyecto: String, plano: String): ByteArray {
        val p = Impresion.componer(pl, hoja, escala)
        val doc = PdfDocument()
        val pag = doc.startPage(PdfDocument.PageInfo.Builder(Math.round(p.ancho).toInt(), Math.round(p.alto).toInt(), 1).create())
        val c = pag.canvas
        // el dibujo, recortado a su zona
        c.save(); c.clipRect(p.dibujo.x0.toFloat(), p.dibujo.y0.toFloat(), p.dibujo.x1.toFloat(), p.dibujo.y1.toFloat())
        Impresion.planoParaImprimir(pl, p).pintar(LienzoAndroid(c, Impresion.K.toFloat()))
        c.restore()
        cuadro(c, p, pl, proyecto, plano)
        doc.finishPage(pag)
        val out = ByteArrayOutputStream(); doc.writeTo(out); doc.close()
        return out.toByteArray()
    }

    private fun cuadro(c: Canvas, p: Impresion.Pagina, pl: Plano, proyecto: String, plano: String) {
        val mm = Impresion.PT_MM.toFloat()
        val linea = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = .6f; color = 0xFF111111.toInt() }
        fun t(tam: Float, negrita: Boolean = false, gris: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = tam; typeface = if (negrita) Estilo.sistemaNegrita else Estilo.sistema; color = if (gris) 0xFF6B6B6B.toInt() else 0xFF111111.toInt() }
        // marco de la hoja y del cuadro
        val m = Impresion.MARGEN.toFloat() * mm
        c.drawRect(m, m, p.ancho.toFloat() - m, p.alto.toFloat() - m, linea)
        val q = p.cuadro; val x0 = q.x0.toFloat(); val y0 = q.y0.toFloat(); val x1 = q.x1.toFloat(); val y1 = q.y1.toFloat()
        c.drawLine(x0, y0, x1, y0, linea)
        val w = x1 - x0
        val c1 = x0 + w * .40f; val c2 = x0 + w * .66f
        c.drawLine(c1, y0, c1, y1, linea); c.drawLine(c2, y0, c2, y1, linea)
        val pad = 3 * mm
        // proyecto y plano
        var y = y0 + pad + 6f
        c.drawText("PROYECTO", x0 + pad, y, t(6f, gris = true)); y += 13f
        c.drawText(recortar(proyecto, t(12f, true), c1 - x0 - 2 * pad), x0 + pad, y, t(12f, true)); y += 14f
        c.drawText("PLANO", x0 + pad, y, t(6f, gris = true)); y += 11f
        c.drawText(recortar(plano, t(10f), c1 - x0 - 2 * pad), x0 + pad, y, t(10f))
        c.drawText("Levantamiento hecho con Trazario", x0 + pad, y1 - pad, t(6f, gris = true))
        // fecha, escala, levantó y escala gráfica
        y = y0 + pad + 6f
        val fecha = SimpleDateFormat("d 'de' MMMM 'de' yyyy", Locale("es", "MX")).format(Date())
        for ((et, v) in listOf("FECHA" to fecha, "ESCALA" to "1:${p.escala} · cotas en metros")) {
            c.drawText(et, c1 + pad, y, t(6f, gris = true)); y += 10f; c.drawText(v, c1 + pad, y, t(8.5f)); y += 11f
        }
        c.drawText("LEVANTÓ", c1 + pad, y, t(6f, gris = true)); y += 12f
        c.drawLine(c1 + pad + 30f, y, c2 - pad, y, linea.apply { strokeWidth = .4f }); linea.strokeWidth = .6f
        // escala gráfica: 0 1 2 5 m
        val k = Impresion.ptPorMetro(p.escala).toFloat()
        val largo = if (5 * k <= c2 - c1 - 2 * pad - 10f) 5 else if (2 * k <= c2 - c1 - 2 * pad - 10f) 2 else 1
        val by = y1 - pad - 8f; val bx = c1 + pad
        val relleno = Paint().apply { color = 0xFF111111.toInt() }
        for (i in 0 until largo) { val r = RectF(bx + i * k, by, bx + (i + 1) * k, by + 3f); if (i % 2 == 0) c.drawRect(r, relleno) else c.drawRect(r, linea) }
        val tn = t(6f).apply { textAlign = Paint.Align.CENTER }
        for (i in listOf(0, 1, largo).distinct()) c.drawText("$i", bx + i * k, by + 10f, tn)
        c.drawText("m", bx + largo * k + 8f, by + 10f, t(6f))
        // cuadro de áreas
        val filas = Impresion.areas(pl)
        y = y0 + pad + 6f
        c.drawText("CUADRO DE ÁREAS", c2 + pad, y, t(6f, gris = true)); y += 10f
        val tr = t(7.5f).apply { textAlign = Paint.Align.RIGHT }
        val caben = Math.max(1, ((y1 - pad - 12f - y) / 9f).toInt())
        val mostrar = if (filas.size <= caben) filas else filas.take(caben - 1) + listOf("Otros ${filas.size - caben + 1}" to filas.drop(caben - 1).sumOf { it.second })
        for ((n, a) in mostrar) {
            c.drawText(recortar(n, t(7.5f), (x1 - c2) * .6f), c2 + pad, y, t(7.5f)); c.drawText("${Js.toFixed(a, 2)} m²", x1 - pad, y, tr); y += 9f
        }
        if (filas.isNotEmpty()) {
            c.drawLine(c2 + pad, y1 - pad - 9f, x1 - pad, y1 - pad - 9f, linea.apply { strokeWidth = .4f })
            c.drawText("TOTAL", c2 + pad, y1 - pad, t(7.5f, true)); c.drawText("${Js.toFixed(filas.sumOf { it.second }, 2)} m²", x1 - pad, y1 - pad, t(7.5f, true).apply { textAlign = Paint.Align.RIGHT })
        } else c.drawText("Sin locales cerrados", c2 + pad, y, t(7.5f, gris = true))
    }

    private fun recortar(s: String, p: Paint, max: Float): String {
        if (p.measureText(s) <= max) return s
        var r = s; while (r.isNotEmpty() && p.measureText("$r…") > max) r = r.dropLast(1)
        return "$r…"
    }
}

/** Popover del PDF: hoja, escala, si cabe, y guardar o compartir. */
class PanelPdf(ctx: Context, val pl: Plano, val alExportar: (Impresion.Hoja, Int, Boolean) -> Unit) : Tarjeta(ctx) {
    private var hoja = Impresion.HOJAS[0]
    private var escala = Impresion.mejorEscala(pl, hoja)
    private val estado = Ui.texto(ctx, "", 12.5f, Estilo.G1).apply { setLineSpacing(0f, 1.25f) }
    private val segEscala = Segmentado(ctx, Impresion.ESCALAS.map { "$it" to "1:$it" }, chico = true)
    init {
        addView(Ui.titulo(ctx, "PDF a escala", seccion = false))
        addView(Ui.titulo(ctx, "Hoja"))
        val segHoja = Segmentado(ctx, Impresion.HOJAS.map { it.nombre to it.nombre }, chico = true).apply { elegido = hoja.nombre }
        segHoja.alElegir = { n -> hoja = Impresion.HOJAS.first { it.nombre == n }; segHoja.elegido = n; revisar() }
        addView(segHoja, LinearLayout.LayoutParams(-1, dp(32)).apply { setMargins(dp(14), dp(4), dp(14), dp(4)) })
        addView(Ui.titulo(ctx, "Escala"))
        segEscala.elegido = "$escala"
        segEscala.alElegir = { e -> escala = e.toInt(); segEscala.elegido = e; revisar() }
        addView(segEscala, LinearLayout.LayoutParams(-1, dp(32)).apply { setMargins(dp(14), dp(4), dp(14), dp(4)) })
        addView(estado, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(18), dp(10), dp(18), dp(6)) })
        estado.gravity = Gravity.START
        addView(Ui.boton(ctx, "Guardar PDF", "dxf", Estilo.INK, { alExportar(hoja, escala, false) }))
        addView(Ui.boton(ctx, "Compartir PDF", "share", Estilo.INK, { alExportar(hoja, escala, true) }))
        revisar()
    }
    private fun revisar() {
        val p = Impresion.componer(pl, hoja, escala)
        estado.text = if (p.cabe) "Cabe en ${hoja.nombre} ${if (p.horizontal) "horizontal" else "vertical"} · 1 m = ${Js.numToString(Js.round(10000.0 / escala) / 10)} mm"
            else "No cabe a 1:$escala en ${hoja.nombre}: se recorta. Cabe a 1:${Impresion.mejorEscala(pl, hoja)}."
        estado.setTextColor(if (p.cabe) Estilo.G1 else Estilo.PELIGRO)
    }
}
