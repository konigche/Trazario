package trazario.app

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import trazario.app.Estilo.dp
import trazario.core.Cuantificacion
import trazario.core.Js
import trazario.core.Plano

/** 2.16: tabla de áreas por local y m² de muro por grosor (descontando vanos), con CSV para presupuesto. */
@SuppressLint("ViewConstructor")
class PanelCuantificacion(ctx: Context, pl: Plano, alCsv: (compartir: Boolean) -> Unit, alCerrar: () -> Unit) : Tarjeta(ctx) {
    private fun fila(col: LinearLayout, celdas: List<String>, pesos: List<Float>, fuerte: Boolean, lineaArriba: Boolean) {
        val f = LinearLayout(context).apply { orientation = HORIZONTAL; setPadding(dp(18), dp(7), dp(18), dp(7)) }
        for ((i, t) in celdas.withIndex()) f.addView(Ui.texto(context, t, 13.5f, Estilo.INK, if (fuerte) Estilo.sistemaSemi else Estilo.sistema).apply {
            gravity = if (i == 0) Gravity.START else Gravity.END; maxLines = 2 }, LinearLayout.LayoutParams(0, -2, pesos[i]))
        if (lineaArriba) col.addView(android.view.View(context).apply { setBackgroundColor(if (Estilo.tintaElectronica) Estilo.INK else Estilo.G2) }, LayoutParams(-1, 1).apply { setMargins(dp(18), 0, dp(18), 0) })
        col.addView(f)
    }
    init {
        setPadding(0, dp(4), 0, dp(6))
        addView(Ui.encabezado(ctx, "Áreas y muros", "Para presupuesto · m y m²", null, alCerrar))
        val scroll = ScrollView(ctx).apply { isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER }
        val col = LinearLayout(ctx).apply { orientation = VERTICAL }
        scroll.addView(col); addView(scroll, LayoutParams(-1, 0, 1f))
        fun n(v: Double) = Js.toFixed(v, 2)
        col.addView(Ui.titulo(ctx, "Locales"))
        val ls = Cuantificacion.locales(pl)
        val pl4 = listOf(2.2f, 1f, 1.1f, 1f)
        if (ls.isEmpty()) col.addView(Ui.texto(ctx, "Aún no hay cuartos cerrados en esta hoja.", 13f, Estilo.G1).apply { setPadding(dp(18), dp(4), dp(18), dp(8)) })
        else {
            fila(col, listOf("Local", "Área m²", "Perím. m", "Altura"), pl4, true, false)
            for (f in ls) fila(col, listOf(f.nombre, n(f.area), n(f.perimetro), if (f.altura > 0) n(f.altura) else "—"), pl4, false, true)
            fila(col, listOf("Total", n(ls.sumOf { it.area }), "", ""), pl4, true, true)
        }
        col.addView(Ui.titulo(ctx, "Muros por grosor"))
        val ms = Cuantificacion.muros(pl)
        val pm = listOf(1.1f, 1f, 1f, 1f, 1f)
        if (ms.isEmpty()) col.addView(Ui.texto(ctx, "No hay muros con grosor.", 13f, Estilo.G1).apply { setPadding(dp(18), dp(4), dp(18), dp(8)) })
        else {
            fila(col, listOf("Grosor", "Largo m", "Bruto m²", "Vanos m²", "Neto m²"), pm, true, false)
            for (m in ms) fila(col, listOf("${Js.numToString(Math.round(m.grosor * 1000) / 10.0)} cm", n(m.largo), n(m.bruto), n(m.vanos), n(m.neto)), pm, false, true)
            fila(col, listOf("Total", n(ms.sumOf { it.largo }), n(ms.sumOf { it.bruto }), n(ms.sumOf { it.vanos }), n(ms.sumOf { it.neto })), pm, true, true)
        }
        col.addView(Ui.texto(ctx, "Muro sin altura: ${n(Cuantificacion.ALTURA)} m (escribe la altura del local para usar la suya). Ventanas de alféizar a dintel; puertas hasta su altura.", 12f, Estilo.G1).apply {
            setLineSpacing(0f, 1.25f); setPadding(dp(18), dp(8), dp(18), dp(6)) })
        addView(Ui.filaBotones(ctx, "doc", "Tabla CSV", "Excel, Google Sheets", listOf("Guardar" to { alCsv(false) }, "Compartir" to { alCsv(true) }), true))
    }
}
