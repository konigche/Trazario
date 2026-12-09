package trazario.core

import org.junit.jupiter.api.Test

/** Perfil por muestreo de pintar(): qué funciones del núcleo se llevan el tiempo. Solo informa. */
class PerfilTest {
    @Test fun perfil() {
        val A = Plano(rnd = mulberry32(1)); A.arrancar(1100.0, 820.0)
        val g = Grabador(false)
        var corre = true
        val sh = A.shapes.first(); val p0 = sh.pts[0]; var k = 0
        // en frío: la geometría cambia antes de cada pintado
        val t = Thread { while (corre) { k++; sh.pts[0] = Pt(p0.x + (k % 100) * 1e-4, p0.y); A.pintar(g) } }; t.start()
        val cuenta = HashMap<String, Int>(); val propio = HashMap<String, Int>()
        Thread.sleep(300)
        repeat(3000) {
            val st = t.stackTrace
            val vistos = HashSet<String>()
            for (f in st) if (f.className.startsWith("trazario")) { val k = f.className.substringAfterLast('.') + "." + f.methodName; if (vistos.add(k)) cuenta[k] = (cuenta[k] ?: 0) + 1 }
            st.firstOrNull()?.let { val k = it.className.substringAfterLast('.') + "." + it.methodName; propio[k] = (propio[k] ?: 0) + 1 }
            Thread.sleep(0, 300_000)
        }
        corre = false; t.join()
        println("PERFIL inclusivo: " + cuenta.entries.sortedByDescending { it.value }.take(25).joinToString { "${it.key}=${it.value}" })
        println("PERFIL propio: " + propio.entries.sortedByDescending { it.value }.take(15).joinToString { "${it.key}=${it.value}" })
    }
}
