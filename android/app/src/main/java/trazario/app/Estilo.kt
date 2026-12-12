package trazario.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import trazario.core.Svg

/**
 * El lenguaje visual de la web (index.html), en dp:
 * --ink #0d0d0d, --g1 #6b6b6b, --g2 #d6d6d6, --g3 #f2f2f2, radio 14, botones de 44, iconos de línea de 1.7.
 */
object Estilo {
    const val INK = 0xFF0D0D0D.toInt()
    const val G1 = 0xFF6B6B6B.toInt()
    const val G2 = 0xFFD6D6D6.toInt()
    const val G3 = 0xFFF2F2F2.toInt()
    const val DESHABILITADO = 0xFFBCBCBC.toInt()
    const val PELIGRO = 0xFFCC0000.toInt()
    const val BLANCO = Color.WHITE

    var densidad = 1f; private set
    /** Pantalla de tinta electrónica: sin sombras ni grises de adorno. */
    var tintaElectronica = false
    lateinit var sistema: Typeface; private set
    lateinit var sistemaMedio: Typeface; private set
    lateinit var sistemaSemi: Typeface; private set
    lateinit var sistemaNegrita: Typeface; private set
    lateinit var mano: Typeface; private set

    fun iniciar(ctx: Context) {
        densidad = ctx.resources.displayMetrics.density
        tintaElectronica = Build.MANUFACTURER.lowercase().contains("viwoods") || Build.BRAND.lowercase().contains("viwoods") || BuildConfig.FLAVOR == "viwoods"
        sistema = Typeface.SANS_SERIF
        if (Build.VERSION.SDK_INT >= 28) {
            sistemaMedio = Typeface.create(Typeface.SANS_SERIF, 500, false)
            sistemaSemi = Typeface.create(Typeface.SANS_SERIF, 600, false)
            sistemaNegrita = Typeface.create(Typeface.SANS_SERIF, 700, false)
        } else {
            sistemaMedio = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            sistemaSemi = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            sistemaNegrita = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        mano = try { Typeface.createFromAsset(ctx.assets, "fonts/ArchitectsDaughter.ttf") } catch (_: Exception) { Typeface.SERIF }
    }

    fun dp(v: Float) = v * densidad
    fun dp(v: Int) = (v * densidad + .5f).toInt()

    fun texto(tamDp: Float, color: Int, tf: Typeface = sistema) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(tamDp); this.color = color; typeface = tf; isSubpixelText = true
    }

    /** Sombra suave dibujada a mano (box-shadow), omitida en tinta electrónica. */
    fun sombra(c: Canvas, r: RectF, radio: Float, dy: Float, blur: Float, alfa: Float) {
        if (tintaElectronica || alfa <= 0f) return
        val p = Paint(Paint.ANTI_ALIAS_FLAG); val pasos = 6
        for (k in pasos downTo 1) {
            val e = blur * k / pasos / 2
            p.color = Color.argb((alfa * 255 / pasos * 1.2f).toInt().coerceIn(0, 255), 0, 0, 0)
            val q = RectF(r.left - e, r.top - e + dy, r.right + e, r.bottom + e + dy)
            c.drawRoundRect(q, radio + e, radio + e, p)
        }
    }

    /** Fondo de pastilla: blanco, borde #d6d6d6 de 1 dp y sombra 0 1 2 .06 / 0 6 18 .08. */
    fun pastilla(c: Canvas, r: RectF, radio: Float, sombraFuerte: Boolean = false) {
        if (sombraFuerte) sombra(c, r, radio, dp(12f), dp(44f), .18f) else { sombra(c, r, radio, dp(1f), dp(2f), .06f); sombra(c, r, radio, dp(6f), dp(18f), .08f) }
        val p = Paint(Paint.ANTI_ALIAS_FLAG); p.color = if (sombraFuerte) BLANCO else Color.argb(245, 255, 255, 255)
        c.drawRoundRect(r, radio, radio, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = dp(1f); p.color = G2
        val i = RectF(r); i.inset(dp(.5f), dp(.5f)); c.drawRoundRect(i, radio - dp(.5f), radio - dp(.5f), p)
    }
}

/** Iconos de línea de la web (viewBox 24×24, trazo 1.7, puntas redondas). */
object Iconos {
    private sealed class El { class P(val d: String) : El(); class Circ(val cx: Float, val cy: Float, val r: Float) : El(); class Rect(val x: Float, val y: Float, val w: Float, val h: Float, val rx: Float) : El() }
    private fun p(vararg d: String) = d.map { El.P(it) }

    private val defs: Map<String, List<El>> = mapOf(
        "pen" to p("M4 20l1.2-4.6L15.6 5a2 2 0 0 1 2.8 0l.6.6a2 2 0 0 1 0 2.8L8.6 18.8z", "M13.8 6.8l3.4 3.4", "M4 20l4.6-1.2"),
        "hand" to p("M8 12.5V6.2a1.6 1.6 0 0 1 3.2 0V11", "M11.2 10.5V4.8a1.6 1.6 0 0 1 3.2 0v5.7", "M14.4 10.5V6.2a1.6 1.6 0 0 1 3.2 0v7.6c0 4-2.6 6.7-6.3 6.7-2.4 0-3.8-1-5-2.8l-2.4-3.7a1.5 1.5 0 0 1 2.4-1.8L8 14"),
        "erase" to p("M15.2 4.8l4 4a1.8 1.8 0 0 1 0 2.5l-7.7 7.7H7.6l-3-3a1.8 1.8 0 0 1 0-2.5l8.1-8.7a1.8 1.8 0 0 1 2.5 0z", "M9.3 9.2l5.5 5.5", "M11.5 19H20"),
        "undo" to p("M9 14L4.5 9.5 9 5", "M4.5 9.5H15a5 5 0 0 1 0 10h-3"),
        "redo" to p("M15 14l4.5-4.5L15 5", "M19.5 9.5H9a5 5 0 0 0 0 10h3"),
        "share" to p("M12 3.5v11", "M8 7.2l4-3.8 4 3.8", "M8.5 10.5H7a2 2 0 0 0-2 2V18a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-5.5a2 2 0 0 0-2-2h-1.5"),
        "sliders" to listOf(El.P("M4 7h9M17 7h3M4 17h3M11 17h9"), El.Circ(15f, 7f, 2f), El.Circ(9f, 17f, 2f)),
        "plus" to p("M12 5v14M5 12h14"),
        "minus" to p("M5 12h14"),
        "fit" to listOf(El.P("M4 9V5.5A1.5 1.5 0 0 1 5.5 4H9M15 4h3.5A1.5 1.5 0 0 1 20 5.5V9M20 15v3.5a1.5 1.5 0 0 1-1.5 1.5H15M9 20H5.5A1.5 1.5 0 0 1 4 18.5V15"), El.Rect(8.5f, 8.5f, 7f, 7f, 1f)),
        "trash" to p("M4.5 7h15M9.5 7V5a1 1 0 0 1 1-1h3a1 1 0 0 1 1 1v2", "M6.5 7l.9 12a1.5 1.5 0 0 0 1.5 1.4h6.2a1.5 1.5 0 0 0 1.5-1.4l.9-12", "M10.2 11v5.5M13.8 11v5.5"),
        "check" to p("M5 12.5l4.5 4.5L19 7.5"),
        "x" to p("M6.5 6.5l11 11M17.5 6.5l-11 11"),
        "back" to p("M9 5.5h9.5A1.5 1.5 0 0 1 20 7v10a1.5 1.5 0 0 1-1.5 1.5H9L3.8 12z", "M11.5 9.5l5 5M16.5 9.5l-5 5"),
        "arc" to listOf(El.P("M4 18C4 10 8.5 5.5 12 5.5S20 10 20 18"), El.Circ(4f, 18f, 1.3f), El.Circ(20f, 18f, 1.3f)),
        "line" to listOf(El.P("M4.5 18.5l15-13"), El.Circ(4.5f, 18.5f, 1.3f), El.Circ(19.5f, 5.5f, 1.3f)),
        "grip" to p("M8 10h8M8 14h8"),
        "doc" to p("M7 3.5h6.5L18 8v11a1.5 1.5 0 0 1-1.5 1.5h-9A1.5 1.5 0 0 1 6 19V5a1.5 1.5 0 0 1 1-1.5z", "M13 3.5V8h5M12 11.5v6M9 14.5h6"),
        // añadidos con el mismo trazo
        "libreta" to p("M7 3.5h10.5A1.5 1.5 0 0 1 19 5v14a1.5 1.5 0 0 1-1.5 1.5H7z", "M7 3.5v17", "M4.5 7.5h4.5M4.5 12h4.5M4.5 16.5h4.5", "M11 8h5"),
        "cara" to p("M5 8.5h13.5", "M15 5l3.5 3.5L15 12", "M19 15.5H5.5", "M9 12l-3.5 3.5L9 19"),
        "chevron" to p("M14.5 5.5L8 12l6.5 6.5"),
        "mas" to listOf(El.Circ(6f, 12f, .9f), El.Circ(12f, 12f, .9f), El.Circ(18f, 12f, .9f)),
        "restaurar" to p("M4.5 12a7.5 7.5 0 1 0 2.2-5.3L4.5 9", "M4.5 4.5V9H9"),
        "carpeta" to p("M3.5 7.5a2 2 0 0 1 2-2h4l2 2h7a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2z"),
        "dxf" to p("M12 3.5v11", "M8 10.8l4 3.7 4-3.7", "M5 17.5v1a1.5 1.5 0 0 0 1.5 1.5h11a1.5 1.5 0 0 0 1.5-1.5v-1"),
        "cotas" to p("M4 15.5h16", "M4 12v7M20 12v7", "M6.5 15.5l1.6-1.6M16 15.5l1.6-1.6", "M9 8.5h6M12 5.5v6"),
        "cotasNo" to p("M4 15.5h16", "M4 12v7M20 12v7", "M9 8.5h6M12 5.5v6", "M3.5 3.5l17 17"),
        // puertas, ventanas y locales
        "puerta" to p("M3 20h4M17 20h4", "M7 20V8", "M7 8A12 12 0 0 1 19 20"),
        "ventana" to p("M3 9h18M3 15h18", "M3 9v6M21 9v6", "M3 11.4h18M3 12.6h18"),
        // 2.15: hueco en el muro, separar un punto, corregir a mano alzada, grosor del muro
        "hueco" to p("M2 9h7M2 15h7M15 9h7M15 15h7", "M9 9v6M15 9v6"),
        "separar" to p("M3 12h6M15 12h6", "M9 8.5v7M15 8.5v7", "M10.5 5l1.5-2 1.5 2M10.5 19l1.5 2 1.5-2"),
        "corregir" to p("M3 9c2.5-3 4.5 2.5 7 0s4.5-3 7 0c1 1 2 1.5 4 .5", "M3 17h18", "M12 11.5v3.5M10.3 13.3l1.7 1.7 1.7-1.7"),
        "grosor" to p("M3 7h18M3 17h18", "M6 17l4-10M11 17l4-10M16 17l4-10"),
        "local" to p("M4.5 4.5h15v15h-15z", "M8 10h8M8 13.5h5"),
        "regla" to p("M3.5 15.5l12-12 5 5-12 12z", "M7 12l1.8 1.8M9.8 9.2l2.6 2.6M12.6 6.4l1.8 1.8"),
        "abatir" to p("M4 12h16", "M12 4v5M12 15v5", "M9 6.5L12 4l3 2.5M9 17.5l3 2.5 3-2.5"),
        "mano" to p("M12 4v16", "M9 8L5 12l4 4", "M15 8l4 4-4 4"),
        "abajo" to p("M7 10l5 5 5-5"),
        "recoger" to p("M15.5 6.5L10 12l5.5 5.5", "M9.5 6.5L4 12l5.5 5.5"),
        "desplegar" to p("M8.5 6.5L14 12l-5.5 5.5", "M14.5 6.5L20 12l-5.5 5.5"),
        "lapiz" to p("M4 20l1.2-4.6L15.6 5a2 2 0 0 1 2.8 0l.6.6a2 2 0 0 1 0 2.8L8.6 18.8z"),
        // notas, símbolos, ejes, niveles y calco
        "insertar" to listOf(El.Circ(12f, 12f, 8.5f), El.P("M12 8v8M8 12h8")),
        "nota" to listOf(El.P("M12 21s-6-5.6-6-10.5a6 6 0 0 1 12 0C18 15.4 12 21 12 21z"), El.Circ(12f, 10.5f, 2.2f)),
        "foto" to listOf(El.P("M4 8.5a2 2 0 0 1 2-2h2l1.5-2h5L16 6.5h2a2 2 0 0 1 2 2V17a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2z"), El.Circ(12f, 12.5f, 3.3f)),
        "girar" to p("M19 12a7 7 0 1 1-2.05-4.95", "M19.5 4v4.5H15"),
        "eje" to listOf(El.Circ(12f, 6f, 3.5f), El.P("M12 9.5v3M12 14.5v2M12 18.5v2")),
        "nivel" to listOf(El.Circ(8.5f, 12f, 4f), El.P("M4.5 12h16M8.5 8v8")),
        "simbolos" to listOf(El.Rect(4f, 4f, 7f, 7f, 1f), El.Circ(16.5f, 7.5f, 3.5f), El.P("M4 20l3.5-6 3.5 6z"), El.Rect(13f, 13f, 7f, 7f, 1f)),
        "mueble" to p("M5 11V8.5A2.5 2.5 0 0 1 7.5 6h9A2.5 2.5 0 0 1 19 8.5V11", "M3.5 12.5a1.5 1.5 0 0 1 3 0V14h11v-1.5a1.5 1.5 0 0 1 3 0V18h-17z", "M5.5 18v1.5M18.5 18v1.5"),
        "nube" to p("M7 18.5h10.5a4 4 0 0 0 .6-7.95A5.5 5.5 0 0 0 7.5 9.1 4.75 4.75 0 0 0 7 18.5z", "M12 16.5v-5.5", "M9.6 13.3 12 11l2.4 2.3"),
        // 2.5: menú, biblioteca, vegetación, alzados y cortes
        "menu" to p("M4 7h16M4 12h16M4 17h16"),
        "biblioteca" to listOf(El.Rect(4f, 4f, 7f, 7f, 1.6f), El.Rect(13f, 4f, 7f, 7f, 1.6f), El.Rect(4f, 13f, 7f, 7f, 1.6f), El.Circ(16.5f, 16.5f, 3.6f)),
        "arbol" to p("M12 21v-7.5", "M9.6 16.2 12 14l2.2 1.8", "M7.8 13.5a4 4 0 0 1-.6-7.2 4.6 4.6 0 0 1 9.6 0 4 4 0 0 1-.6 7.2z"),
        "instalaciones" to p("M13.2 3 6.5 13h5l-.8 8L17.5 11h-5z"),
        "corte" to p("M3 15h3.5M9.5 15h5M17.5 15H21", "M4 15V8.5", "M2 10.5 4 8.5l2 2", "M20 15V8.5", "M18 10.5l2-2 2 2"),
        "terreno" to p("M3 9.5h18", "M6.5 9.5 3.5 14M10.5 9.5l-3 4.5M14.5 9.5l-3 4.5M18.5 9.5l-3 4.5"),
        "nivelz" to p("M3 17h18", "M7 9.5h8L11 17z", "M7 9.5h4V17"),
        "persona" to listOf(El.Circ(12f, 5f, 2.2f), El.P("M8.8 21v-6.6L7.6 13V9.8A1.8 1.8 0 0 1 9.4 8h5.2a1.8 1.8 0 0 1 1.8 1.8V13l-1.2 1.4V21"), El.P("M12 15v6")),
        "fachada" to p("M3.5 20h17", "M5.5 20V10.2L12 5l6.5 5.2V20", "M10 20v-5h4v5", "M8 11.5h2M14 11.5h2"),
        "planta" to p("M4 4h16v16H4z", "M4 12.5h6.5v3", "M14.5 4v6M14.5 14v6M14.5 12.5H20"),
        // 2.20: volver geometría y sus formas
        "geometria" to listOf(El.Circ(8f, 8f, 4.5f), El.Rect(12.5f, 12.5f, 8f, 8f, 0f), El.P("M4 20l4.5-6.5 4.5 6.5z")),
        "circulo" to listOf(El.Circ(12f, 12f, 7.5f)),
        "cuadrado" to listOf(El.Rect(5f, 5f, 14f, 14f, 0f)),
        "rectangulo" to listOf(El.Rect(3f, 7f, 18f, 10f, 0f)),
        "triangulo" to p("M12 4.5 20 19H4z"),
        "trazolibre" to p("M4 16c2-6 4-8 6-4s4 4 6-2 3-4 4-2"),
        // 2.19: escalera y lo de debajo
        "escalera" to p("M4 20h4v-4h4v-4h4V8h4", "M4 20V8"),
        "debajo" to listOf(El.P("M3 20h18"), El.P("M3 20 21 6"), El.Rect(5f, 14f, 6f, 6f, 0f)),
        // 2.18: convertir, dividir, mover un muro, columna y altura
        "convertir" to listOf(El.Rect(3f, 3f, 8.5f, 8.5f, 1.6f), El.Circ(16.5f, 16.5f, 4.2f), El.P("M14 6.5h4.5V11"), El.P("M16.5 9l2 2 2-2")),
        "dividir" to p("M3 12h18", "M12 6.5v11", "M9.5 6.5h5M9.5 17.5h5"),
        // 2.22 «Distancia»: dos muros paralelos y la cota entre ellos
        "paralelo" to p("M5 4v16", "M19 4v16", "M8 12h8", "M10 10l-2 2 2 2", "M14 10l2 2-2 2"),
        "mover" to p("M3 12h18", "M12 3.5v5M9.8 5.7 12 3.5l2.2 2.2", "M12 20.5v-5M9.8 18.3l2.2 2.2 2.2-2.2"),
        "columna" to listOf(El.Rect(6.5f, 6.5f, 11f, 11f, 1f), El.P("M6.5 6.5l11 11M17.5 6.5l-11 11")),
        "altura" to p("M12 4v16", "M9.5 6.5 12 4l2.5 2.5", "M9.5 17.5 12 20l2.5-2.5", "M4 20h16", "M4 4h16"),
        "cortehoja" to p("M3.5 20h17", "M5.5 20V10.2L12 5l6.5 5.2V20", "M5.5 13.5h13", "M8 13.5 5.5 16M11 13.5 8 17M14 13.5l-3 3.5M17 13.5l-3 3.5"),
        "duplicar" to listOf(El.Rect(8.5f, 8.5f, 11.5f, 11.5f, 2f), El.P("M15.5 8.5V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v7.5a2 2 0 0 0 2 2h2.5")),
        "voltear" to p("M5 8.5h14", "M15.5 5 19 8.5 15.5 12", "M19 15.5H5", "M8.5 12 5 15.5 8.5 19"),
        // 2.7: alargar hasta el muro, redondear esquina, unir en esquina y diagonal del cuarto
        "alargar" to p("M4 12h12", "M12.5 8.5 16 12l-3.5 3.5", "M19.5 4.5v15"),
        "redondear" to p("M5 19.5v-6a8.5 8.5 0 0 1 8.5-8.5h6"),
        "esquina" to listOf(El.P("M5 19.5V5h14.5"), El.Circ(5f, 5f, 1.8f)),
        "diagonal" to p("M5 5h14v14H5z", "M5 19 19 5"),
        "chevronDer" to p("M9.5 5.5 16 12l-6.5 6.5"),
        "ajustes" to listOf(El.Circ(12f, 12f, 3f), El.P("M12 3.5v2.2M12 18.3v2.2M3.5 12h2.2M18.3 12h2.2M6 6l1.6 1.6M16.4 16.4 18 18M6 18l1.6-1.6M16.4 7.6 18 6"), El.Circ(12f, 12f, 6.3f)),
        "foto2" to listOf(El.Rect(3.5f, 5.5f, 17f, 13f, 2f), El.Circ(9f, 10.5f, 1.6f), El.P("M20.5 15.5l-4.5-4.5-8 8")),
        // 2.11: islas
        "buscar" to listOf(El.Circ(10.5f, 10.5f, 6f), El.P("M15 15l5.5 5.5")),
        "vista" to listOf(El.P("M2.5 12s3.5-6.5 9.5-6.5S21.5 12 21.5 12s-3.5 6.5-9.5 6.5S2.5 12 2.5 12z"), El.Circ(12f, 12f, 3f)),
        "exportar" to p("M12 3.5v11", "M7.5 10.5 12 15l4.5-4.5", "M4.5 16.5v3h15v-3"),
        "orto" to p("M5 4v15h15", "M5 13.5h5.5V19"),
        "guia" to listOf(El.P("M12 2.5v3M12 8.5v2M12 13.5v2M12 18.5v3M2.5 12h3M8.5 12h2M13.5 12h2M18.5 12h3"), El.Circ(12f, 12f, 2f)),
        "iman" to p("M6 4v8a6 6 0 0 0 12 0V4", "M6 4h3.5v8a2.5 2.5 0 0 0 5 0V4H18", "M6 8h3.5M14.5 8H18"),
        "calco" to listOf(El.Rect(3.5f, 3.5f, 12f, 12f, 1.5f), El.P("M8.5 18.5v1.5a.5.5 0 0 0 .5.5h11a.5.5 0 0 0 .5-.5V9a.5.5 0 0 0-.5-.5h-1.5")),
    )

    private val cache = HashMap<String, List<Path>>()

    private fun rutas(nombre: String): List<Path> = cache.getOrPut(nombre) {
        (defs[nombre] ?: emptyList()).map { e ->
            val q = Path()
            when (e) {
                is El.P -> for (op in Svg.parse(e.d)) when (op) {
                    is Svg.Op.M -> q.moveTo(op.x.toFloat(), op.y.toFloat())
                    is Svg.Op.L -> q.lineTo(op.x.toFloat(), op.y.toFloat())
                    is Svg.Op.C -> q.cubicTo(op.x1.toFloat(), op.y1.toFloat(), op.x2.toFloat(), op.y2.toFloat(), op.x.toFloat(), op.y.toFloat())
                    Svg.Op.Z -> q.close()
                }
                is El.Circ -> q.addCircle(e.cx, e.cy, e.r, Path.Direction.CW)
                is El.Rect -> q.addRoundRect(RectF(e.x, e.y, e.x + e.w, e.y + e.h), e.rx, e.rx, Path.Direction.CW)
            }
            q
        }
    }

    private val pincel = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

    /** Dibuja el icono centrado en (cx, cy) con lado `lado` (22 dp en la web). */
    fun dibujar(c: Canvas, nombre: String, cx: Float, cy: Float, lado: Float, color: Int, grosor: Float = 1.7f) {
        val k = lado / 24f
        c.save(); c.translate(cx - lado / 2, cy - lado / 2); c.scale(k, k)
        pincel.color = color; pincel.strokeWidth = grosor
        for (r in rutas(nombre)) c.drawPath(r, pincel)
        c.restore()
    }

    /**
     * Icono de línea de referencia: una esquina de muro (L) con la línea marcada en la cara interior, el eje o la cara exterior.
     * Lo de adentro de la L es el cuarto.
     */
    fun referencia(c: Canvas, ref: String, cx: Float, cy: Float, lado: Float, color: Int) {
        val k = lado / 24f
        c.save(); c.translate(cx - lado / 2, cy - lado / 2); c.scale(k, k)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; this.color = color }
        // achurado del muro, entre la cara exterior (4) y la interior (10)
        val banda = Path().apply { moveTo(4f, 21f); lineTo(4f, 4f); lineTo(21f, 4f); lineTo(21f, 10f); lineTo(10f, 10f); lineTo(10f, 21f); close() }
        c.save(); c.clipPath(banda)
        p.strokeWidth = .9f; p.alpha = 150
        var t = -20f; while (t < 30f) { c.drawLine(t, 24f, t + 24f, 0f, p); t += 3.2f }
        c.restore(); p.alpha = 255
        p.strokeWidth = 1.1f
        c.drawPath(Path().apply { moveTo(4f, 21f); lineTo(4f, 4f); lineTo(21f, 4f) }, p)
        c.drawPath(Path().apply { moveTo(10f, 21f); lineTo(10f, 10f); lineTo(21f, 10f) }, p)
        // la línea de referencia, gruesa
        val o = when (ref) { "e" -> 4f; "c" -> 7f; else -> 10f }
        p.strokeWidth = 2.8f
        c.drawPath(Path().apply { moveTo(o, 22f); lineTo(o, o); lineTo(22f, o) }, p)
        c.restore()
    }
}
