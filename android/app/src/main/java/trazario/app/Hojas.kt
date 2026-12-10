package trazario.app

import android.annotation.SuppressLint
import android.content.Context
import android.widget.LinearLayout
import android.widget.ScrollView
import trazario.app.Estilo.dp
import trazario.core.Libretas

/**
 * 2.14 (Rafael: «estaría bien que pueda agregar planta alta… de una forma práctica, entendible y profesional»):
 * el botón con el nombre de la hoja abre las hojas de la libreta por tipo (Plantas, Alzados, Cortes). Se cambia de hoja
 * con un toque y se agrega una planta, un alzado o un corte con nombre de obra (Planta alta, Segundo nivel, Azotea…;
 * Fachada principal…; Corte A-A′…). Una planta nueva arranca con la de abajo como calco gris, para dibujar encima.
 * Abajo, el tipo de la hoja abierta (lo que antes estaba en el menú).
 */
@SuppressLint("ViewConstructor")
class PanelHojas(ctx: Context, private val libreta: Libretas.InfoLibreta, private val actual: String, private val claseActual: String,
                 private val alAbrir: (String) -> Unit, private val alAgregar: (nombre: String, clase: String, copiar: Boolean) -> Unit,
                 private val alClase: (String) -> Unit, private val alCerrar: () -> Unit,
                 /** 2.17: letras de las líneas de corte que hay en la planta (para dibujar el corte desde ella). */
                 private val cortes: List<String> = emptyList(),
                 /** 2.18: trazar una línea de corte en esta planta (null si la hoja abierta no es planta). */
                 private val alTrazarCorte: (() -> Unit)? = null) : Tarjeta(ctx) {
    companion object {
        val PLANTAS = listOf("Planta baja", "Planta alta", "Segundo nivel", "Tercer nivel", "Cuarto nivel", "Azotea", "Sótano", "Mezzanine")
        val ALZADOS = listOf("Fachada principal", "Fachada posterior", "Fachada lateral derecha", "Fachada lateral izquierda")
        /** Corte A-A′, B-B′… el siguiente que no exista. */
        fun siguienteCorte(nombres: Set<String>): String { for (c in 'A'..'Z') { val n = "Corte $c-$c′"; if (n !in nombres) return n }; return "Corte" }
        /** 2.16: la planta nueva arranca con la de abajo de calco gris (false) o con una copia de sus muros (true). */
        var copiarMuros = false
        /** 2.17: el alzado nuevo arranca con la fachada sacada de la planta (true) o en blanco. */
        var desdePlanta = true
        fun libre(base: String, nombres: Set<String>): String { if (base !in nombres) return base; var i = 2; while ("$base $i" in nombres) i++; return "$base $i" }
    }

    init { setPadding(0, dp(4), 0, dp(6)); lista() }

    private fun armar(titulo: String, sub: String?, volver: (() -> Unit)?, cuerpo: (LinearLayout) -> Unit) {
        removeAllViews()
        addView(Ui.encabezado(context, titulo, sub, volver, alCerrar))
        val scroll = ScrollView(context).apply { isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER }
        val col = LinearLayout(context).apply { orientation = VERTICAL }
        scroll.addView(col); addView(scroll, LayoutParams(-1, -2))
        cuerpo(col); requestLayout()
    }

    private fun lista(): Unit = armar("Hojas", libreta.nombre, null) { col ->
        // 2.18 (Rafael: «jamás vi cómo agregar una línea de corte o fachada»): lo primero que se ve
        val nombres0 = libreta.hojas.map { it.nombre }.toSet()
        if (claseActual == "planta") {
            col.addView(Ui.titulo(context, "Corte y fachada de esta planta"))
            col.addView(Ui.filaNav(context, "corte", "Trazar una línea de corte", if (cortes.isEmpty()) "Con el lápiz, de un extremo al otro; luego «Dibujar corte»" else "Ya hay ${cortes.size} · traza otra", false) { alTrazarCorte?.invoke() })
            if (cortes.isNotEmpty()) col.addView(Ui.filaNav(context, "cortehoja", "Sacar un corte de la planta", "Se dibuja solo: " + cortes.joinToString(", ") { "$it-$it′" }, true) { elegirCorte(nombres0) })
            col.addView(Ui.filaNav(context, "fachada", "Sacar una fachada de la planta", "Principal, posterior o laterales · se dibuja sola", true) { desdePlanta = true; elegir("Agregar alzado", ALZADOS, nombres0, "alzado") })
        }
        val grupos = listOf(Triple("planta", "Plantas", "planta"), Triple("alzado", "Alzados", "fachada"), Triple("corte", "Cortes", "cortehoja"))
        for ((clase, titulo, icono) in grupos) {
            col.addView(Ui.titulo(context, titulo))
            val hs = libreta.hojas.filter { it.clase == clase }
            for ((i, h) in hs.withIndex()) col.addView(Ui.filaNav(context, icono, h.nombre, if (h.id == actual) "Abierta" else null, i > 0) {
                if (h.id == actual) alCerrar() else alAbrir(h.id) })
            val nombres = libreta.hojas.map { it.nombre }.toSet()
            val agregar = when (clase) { "planta" -> "Agregar planta"; "alzado" -> "Agregar alzado"; else -> "Agregar corte" }
            col.addView(Ui.boton(context, agregar, "plus", Estilo.INK, {
                when (clase) { "planta" -> elegir("Agregar planta", PLANTAS, nombres, "planta"); "alzado" -> elegir("Agregar alzado", ALZADOS, nombres, "alzado")
                    else -> elegirCorte(nombres) }
            }, lineaArriba = hs.isNotEmpty()))
        }
        col.addView(Ui.titulo(context, "Esta hoja es"))
        val seg = Segmentado(context, listOf("planta" to "Planta", "alzado" to "Alzado", "corte" to "Corte"))
        seg.elegido = claseActual; seg.alElegir = alClase
        col.addView(seg, LayoutParams(-1, -2).apply { setMargins(dp(18), dp(6), dp(18), dp(4)) })
        col.addView(Ui.texto(context, "Una planta nueva arranca con la de abajo como calco gris. En alzado y corte no se calculan locales ni áreas.", 12.5f, Estilo.G1).apply {
            setLineSpacing(0f, 1.25f); layoutParams = LayoutParams(-1, -2).apply { setMargins(dp(18), dp(6), dp(18), dp(6)) } })
    }

    /** 2.17: el corte nuevo sale de una línea de corte de la planta o va en blanco. */
    private fun elegirCorte(nombres: Set<String>): Unit = armar("Agregar corte", null, { lista() }) { col ->
        if (cortes.isNotEmpty()) {
            col.addView(Ui.titulo(context, "Desde la planta"))
            for ((i, c) in cortes.withIndex()) { val n = "Corte $c-$c′"
                col.addView(Ui.filaNav(context, "cortehoja", n, if (n in nombres) "Ya existe · agrega otro" else "Se dibuja solo, desde la línea $c", i > 0) { alAgregar(libre(n, nombres), "corte", true) }) }
        }
        col.addView(Ui.titulo(context, "En blanco"))
        val enBlanco = siguienteCorte(nombres + cortes.map { "Corte $it-$it′" })
        col.addView(Ui.filaNav(context, "cortehoja", enBlanco, "Para dibujarlo a mano", false) { alAgregar(enBlanco, "corte", false) })
        if (cortes.isEmpty()) {
            if (alTrazarCorte != null) { col.addView(Ui.titulo(context, "Desde la planta"))
                col.addView(Ui.filaNav(context, "corte", "Trazar una línea de corte", "Luego tócala y «Dibujar corte»: se dibuja solo", false) { alTrazarCorte.invoke() }) }
            else col.addView(Ui.texto(context, "Para sacarlo de la planta, abre la planta y traza una línea de corte (botón Corte del riel, o Biblioteca → Anotar).", 12.5f, Estilo.G1).apply {
                setLineSpacing(0f, 1.25f); layoutParams = LayoutParams(-1, -2).apply { setMargins(dp(18), dp(8), dp(18), dp(6)) } }) }
    }

    private fun elegir(titulo: String, opciones: List<String>, nombres: Set<String>, clase: String): Unit = armar(titulo, null, { lista() }) { col ->
        if (clase == "alzado") {
            col.addView(Ui.titulo(context, "Empieza con"))
            val seg = Segmentado(context, listOf("planta" to "La fachada de la planta", "blanco" to "En blanco"))
            seg.elegido = if (desdePlanta) "planta" else "blanco"; seg.alElegir = { desdePlanta = it == "planta" }
            col.addView(seg, LayoutParams(-1, -2).apply { setMargins(dp(18), dp(6), dp(18), dp(4)) })
            col.addView(Ui.titulo(context, "Nombre"))
        }
        if (clase == "planta") {
            col.addView(Ui.titulo(context, "Empieza con"))
            val seg = Segmentado(context, listOf("calco" to "Calco gris", "copia" to "Copia de los muros"))
            seg.elegido = if (copiarMuros) "copia" else "calco"; seg.alElegir = { copiarMuros = it == "copia" }
            col.addView(seg, LayoutParams(-1, -2).apply { setMargins(dp(18), dp(6), dp(18), dp(4)) })
            col.addView(Ui.titulo(context, "Nombre"))
        }
        var primera = true
        for (o in opciones) {
            val ya = o in nombres
            col.addView(Ui.filaNav(context, if (clase == "planta") "planta" else "fachada", o, if (ya) "Ya existe · agrega otra" else null, !primera) { alAgregar(libre(o, nombres), clase, if (clase == "planta") copiarMuros else desdePlanta) })
            primera = false
        }
    }
}

/**
 * 2.14 (Rafael: «vaciar hoja puede ir en borrador así como está lápiz, puedes meter trim ahora en borrador»): segundo
 * toque a la Goma. Qué borra (por partes, recortar puntas, trazo completo) y Vaciar la hoja.
 */
@SuppressLint("ViewConstructor")
class PanelGoma(ctx: Context, modo: String, alModo: (String) -> Unit, alVaciar: () -> Unit) : Tarjeta(ctx) {
    private val nota = Ui.texto(ctx, "", 12.5f, Estilo.G1).apply { setLineSpacing(0f, 1.25f) }
    private fun explicar(m: String) { nota.text = when (m) {
        "recortar" -> "Recortar: solo quita las puntas que se pasan de otro muro (como TRIM). El muro que cruzan se queda."
        "completo" -> "Trazo completo: quita todo el trazo que tocas."
        else -> "Por partes: quita el pedazo entre los cruces más cercanos. Si empiezas en una punta que se pasa, la recorta." } }
    init {
        addView(Ui.titulo(ctx, "Qué borra la goma"))
        val seg = Segmentado(ctx, listOf("partes" to "Por partes", "recortar" to "Recortar", "completo" to "Trazo completo"))
        seg.elegido = modo; seg.alElegir = { alModo(it); explicar(it) }
        addView(seg, LayoutParams(-1, -2).apply { setMargins(dp(14), dp(4), dp(14), dp(4)) })
        explicar(modo)
        addView(nota, LayoutParams(-1, -2).apply { setMargins(dp(16), dp(6), dp(16), dp(8)) })
        addView(Ui.texto(ctx, "Doble toque con la goma: borra el trazo completo, en cualquier modo.", 12.5f, Estilo.G1), LayoutParams(-1, -2).apply { setMargins(dp(16), 0, dp(16), dp(8)) })
        addView(Ui.boton(ctx, "Vaciar la hoja", "trash", Estilo.PELIGRO, alVaciar))
    }
}
