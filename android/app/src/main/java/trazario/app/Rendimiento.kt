package trazario.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import trazario.app.Estilo.dp

/**
 * 2.13.1: tarjeta «Medir rendimiento» (Ajustes → Diagnóstico). Ocupa solo la parte de arriba para que la prueba de la
 * capa rápida tenga plano libre abajo. Muestra el avance y el resultado; el resultado también queda en el registro.
 */
@SuppressLint("ViewConstructor")
class PanelMedicion(ctx: Context, val alMedir: () -> Unit, val alCompartir: () -> Unit, val alCerrar: () -> Unit) : FrameLayout(ctx) {
    private val texto = TextView(ctx).apply { setTextColor(Estilo.INK); textSize = 12.5f; setLineSpacing(0f, 1.25f); setTextIsSelectable(false) }
    private val r = RectF()
    private val borde = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = dp(1.5f); color = Estilo.INK }
    private val fondo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Estilo.BLANCO }
    private val botones = ArrayList<Control>()
    var midiendo = false; private set

    init {
        setWillNotDraw(false); isClickable = true
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(10), dp(14), dp(10)) }
        val barra = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        barra.addView(Ui.texto(ctx, "Medir rendimiento", 17f, Estilo.INK, Estilo.sistemaSemi), LinearLayout.LayoutParams(0, -2, 1f))
        for ((t, a) in listOf("Medir otra vez" to { if (!midiendo) alMedir() }, "Compartir el registro" to alCompartir, "Cerrar" to { if (!midiendo) alCerrar() })) {
            val b = boton(ctx, t, a); botones.add(b); barra.addView(b, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(6) })
        }
        col.addView(barra, LinearLayout.LayoutParams(-1, -2))
        val scroll = ScrollView(ctx).apply { isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER }
        scroll.addView(texto)
        col.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(6) })
        addView(col, LayoutParams(-1, -1))
    }

    fun empezar() { midiendo = true; texto.text = "Midiendo… no toques la pantalla (unos 10 segundos).\nEl plano se vuelve a pintar igual; abajo pueden verse pequeños refrescos." }
    fun avance(t: String) { texto.text = "Midiendo… no toques la pantalla.\n$t" }
    fun resultado(t: String) {
        midiendo = false
        texto.text = t + "\nLo mismo quedó en el registro (renglones [Medir]). Para la tinta física: graba en cámara lenta al soltar un trazo y cuenta los cuadros."
    }

    override fun onDraw(c: Canvas) {
        r.set(dp(.75f), dp(.75f), width - dp(.75f), height - dp(.75f))
        c.drawRoundRect(r, dp(14f), dp(14f), fondo); c.drawRoundRect(r, dp(14f), dp(14f), borde)
    }

    private fun boton(ctx: Context, t: String, a: () -> Unit) = object : Control(ctx, t) {
        val p = Estilo.texto(14f, Estilo.INK, Estilo.sistemaSemi).apply { textAlign = Paint.Align.CENTER }
        val q = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = dp(1f) }
        override fun onMeasure(w: Int, hh: Int) = setMeasuredDimension(p.measureText(t).toInt() + dp(28), dp(44))
        override fun onDraw(c: Canvas) {
            q.color = if (apretado) Estilo.INK else Estilo.G2
            c.drawRoundRect(dp(3f), dp(4f), width - dp(3f), height - dp(4f), dp(10f), dp(10f), q)
            val fm = p.fontMetrics; c.drawText(t, width / 2f, height / 2f - (fm.ascent + fm.descent) / 2, p)
        }
    }.apply { alTocar = a }
}
