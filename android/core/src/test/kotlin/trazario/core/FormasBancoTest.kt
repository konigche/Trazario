package trazario.core

import org.junit.jupiter.api.Test

/** 2.20: banco de formas cerradas a mano (medición; imprime aciertos por clase y tamaño). */
class FormasBancoTest {
    @Test fun medir() {
        val casos = FormasSinteticas.juego(2020, 40)
        val view = Vista(0.0, 0.0, 100.0)
        val res = HashMap<String, IntArray>(); val conf = HashMap<String, HashMap<String, Int>>()
        var bien = 0
        val t0 = System.nanoTime()
        for (c in casos) {
            val r = recognize(c.muestras, view, Prefs(), mejorado = true, formas = System.getProperty("formas") != "no")
            val got = FormasSinteticas.clasificar(r); val ok = got == FormasSinteticas.esperado(c.clase)
            if (ok) bien++
            val k = "${c.clase} ${c.px.toInt()}px"; val a = res.getOrPut(k) { IntArray(2) }; a[1]++; if (ok) a[0]++
            conf.getOrPut(c.clase.toString()) { HashMap() }.merge(got, 1, Int::plus)
        }
        val ms = (System.nanoTime() - t0) / 1e6 / casos.size
        println("BANCO total ${bien}/${casos.size} = ${"%.1f".format(100.0 * bien / casos.size)} %  (${"%.2f".format(ms)} ms por trazo)")
        for ((k, v) in res.toSortedMap()) println("BANCO  $k: ${v[0]}/${v[1]}")
        for ((k, v) in conf) println("BANCO  $k -> $v")
    }
}
