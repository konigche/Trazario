package trazario.core

import trazario.core.Js.abs

/**
 * 2.16: tabla de áreas por local y cuantificación de muros por grosor (m² de muro descontando vanos), para presupuesto.
 * Todo en metros. El CSV usa coma entre columnas y punto decimal (lo abre Excel y Google Sheets en México).
 */
object Cuantificacion {
    class FilaLocal(val nombre: String, val area: Double, val perimetro: Double, val altura: Double)
    class FilaMuro(val grosor: Double, val largo: Double, val bruto: Double, val vanos: Double) { val neto get() = bruto - vanos }

    /** Altura que se usa cuando el muro o el local no la tiene. */
    const val ALTURA = 2.50

    fun locales(pl: Plano): List<FilaLocal> = pl.locales().map { L ->
        val P = L.cuarto?.linea ?: L.forma?.let { dense(it, .05) } ?: emptyList()
        var per = 0.0; for (i in P.indices) per += D(P[i], P[(i + 1) % P.size])
        FilaLocal(L.nombre.ifEmpty { "Local" }, abs(L.area), if (P.size > 2) per else 0.0, L.altura)
    }

    /** Alto de un vano en el muro: puertas y huecos hasta su dintel; ventanas de alféizar a dintel (1.20 si no hay dato). */
    fun altoVano(v: Vano, altura: Double): Double = when {
        // 2.18: sin antepecho / sin cerramiento
        Vano.esVentana(v.tipo) && (v.sinAntepecho || v.sinCerramiento) -> (if (v.sinCerramiento) altura else (v.dintel.takeIf { it > 0 } ?: 2.10)) - (if (v.sinAntepecho) 0.0 else (v.alfeizar.takeIf { it > 0 } ?: .90))
        v.sinCerramiento -> altura
        Vano.esVentana(v.tipo) -> if (v.dintel > v.alfeizar && v.dintel > 0) v.dintel - v.alfeizar else 1.20
        v.dintel > 0 -> v.dintel
        Vano.esPuerta(v.tipo) -> 2.10
        else -> altura
    }.coerceAtMost(altura)

    fun muros(pl: Plano): List<FilaMuro> {
        val por = LinkedHashMap<Long, DoubleArray>() // grosor en mm → largo, bruto, vanos
        for (s in pl.shapes) for (j in 0 until segN(s)) {
            val th = thAt(s, j); if (th <= 0) continue
            // 2.18: la barra no es muro; el muro bajo y el lado con altura propia van con la suya
            if (s.uso(j) == "barra" || s.esObjeto) continue
            val h = s.alt(j).takeIf { it > 0 } ?: Forma.alturaUso(s.uso(j)).takeIf { it > 0 } ?: if (s.altura > 0) s.altura else ALTURA
            val (a, b, bu) = segAB(s, j); val L = if (bu == 0.0) D(a, b) else arcInfo(a, b, bu).let { abs(it.sw) * it.R }
            val q = por.getOrPut(Math.round(th * 1000)) { DoubleArray(3) }
            q[0] += L; q[1] += L * h
            for (v in s.vanos) if (v.lado == j) q[2] += v.ancho * altoVano(v, h)
        }
        return por.entries.sortedBy { it.key }.map { (k, q) -> FilaMuro(k / 1000.0, q[0], q[1], q[2]) }
    }

    private fun n(v: Double) = Js.toFixed(v, 2)
    private fun texto(t: String) = "\"" + t.replace("\"", "\"\"") + "\""

    fun csv(pl: Plano, libreta: String, hoja: String): String {
        val sb = StringBuilder()
        sb.append(texto("$libreta · $hoja")).append('\n').append('\n')
        sb.append("Local,Área (m²),Perímetro (m),Altura (m)\n")
        val ls = locales(pl)
        for (f in ls) sb.append(texto(f.nombre)).append(',').append(n(f.area)).append(',').append(n(f.perimetro)).append(',').append(if (f.altura > 0) n(f.altura) else "").append('\n')
        sb.append(texto("Total")).append(',').append(n(ls.sumOf { it.area })).append(",,\n\n")
        sb.append("Muro (grosor cm),Largo (m),Muro bruto (m²),Vanos (m²),Muro neto (m²)\n")
        val ms = muros(pl)
        for (m in ms) sb.append(Js.numToString(Math.round(m.grosor * 1000) / 10.0)).append(',').append(n(m.largo)).append(',').append(n(m.bruto)).append(',').append(n(m.vanos)).append(',').append(n(m.neto)).append('\n')
        sb.append(texto("Total")).append(',').append(n(ms.sumOf { it.largo })).append(',').append(n(ms.sumOf { it.bruto })).append(',').append(n(ms.sumOf { it.vanos })).append(',').append(n(ms.sumOf { it.neto })).append('\n')
        sb.append('\n').append(texto("Altura de muro sin dato: ${n(ALTURA)} m. Muros dibujados por separado cuentan cada uno.")).append('\n')
        return sb.toString()
    }
}
