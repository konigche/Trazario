package trazario.app

/**
 * Medidor de tiempos para el Registro de diagnóstico (en la Viwoods no hay logcat).
 * Por trazo anota: puntos, retraso de los puntos hasta el hilo de la interfaz, rectángulos mandados al panel,
 * los que se omitieron por tocar un menú, el dibujo más lento de la vista y cuánto tardó el plano al soltar.
 */
object Medidor {
    @Volatile var puntos = 0
    @Volatile var rects = 0
    @Volatile var omitidos = 0
    /** Trazos cerrados porque el lápiz estaba en el aire (toques fantasma evitados). */
    @Volatile var fantasmas = 0
    private var retrasoSuma = 0L; private var retrasoMax = 0L; private var retrasoN = 0
    private var dibujoMax = 0L; private var dibujos = 0
    private var panelSuma = 0L; private var panelMax = 0L; private var panelN = 0
    private var trazos = 0
    private var inicio = 0L
    private var pendiente: String? = null

    // 2.13.1: uso real de la sesión para «Medir rendimiento» (sin leer el registro)
    /** [ms al soltar, 1 = trazo con capa rápida / 0 = toque, 1 = por zonas] */
    private val soltares = ArrayList<FloatArray>()
    /** [ms desde que terminó el trazo anterior, retraso máximo del trazo en ms] */
    private val arranques = ArrayList<FloatArray>()
    private var finAnterior = 0L; private var hueco = -1f; private var ultRects = 0; private var ultPuntos = 0

    fun inicioTrazo() {
        puntos = 0; rects = 0; omitidos = 0; fantasmas = 0; retrasoSuma = 0; retrasoMax = 0; retrasoN = 0; dibujoMax = 0; dibujos = 0
        panelSuma = 0; panelMax = 0; panelN = 0
        inicio = System.nanoTime()
        hueco = if (finAnterior != 0L) ((inicio - finAnterior) / 1e6).toFloat() else -1f
    }

    /** Nanosegundos desde que el punto salió del digitalizador hasta que lo procesó el hilo de la interfaz. */
    fun retraso(ns: Long) { if (ns < 0) return; retrasoSuma += ns; retrasoN++; if (ns > retrasoMax) retrasoMax = ns }

    /** Nanosegundos desde el último punto del digitalizador hasta que su rectángulo salió con renderWriting. */
    fun panel(ns: Long) { if (ns < 0 || ns > 1_000_000_000L) return; panelSuma += ns; panelN++; if (ns > panelMax) panelMax = ns }

    fun dibujo(ns: Long) { dibujos++; if (ns > dibujoMax) dibujoMax = ns }

    fun finTrazo() {
        if (inicio == 0L) return
        val dur = (System.nanoTime() - inicio) / 1e6; inicio = 0L
        finAnterior = System.nanoTime(); ultRects = rects; ultPuntos = puntos
        synchronized(arranques) { if (hueco >= 0 && puntos >= 3 && arranques.size < 2000) arranques.add(floatArrayOf(hueco, (retrasoMax / 1e6).toFloat())) }
        val medio = if (retrasoN > 0) retrasoSuma / retrasoN / 1e6 else 0.0
        pendiente = "Trazo ${"%.0f".format(dur)} ms: $puntos puntos, retraso medio ${"%.1f".format(medio)} ms (máx ${"%.1f".format(retrasoMax / 1e6)}), " +
            "panel $rects rect ($omitidos omitidos por menús), lápiz→panel ${if (panelN > 0) "%.1f".format(panelSuma / panelN / 1e6) else "—"} ms (máx ${"%.1f".format(panelMax / 1e6)}), fantasmas $fantasmas, vista dibujada $dibujos veces (máx ${"%.1f".format(dibujoMax / 1e6)} ms)"
    }

    /** Milisegundos desde que se levantó el lápiz hasta que el plano quedó pintado (reconocer + pintar). */
    /** Resumen del uso real desde que se abrió la app: lo mismo que se calculó a mano con el registro (análisis 2026-12-10). */
    fun resumenUso(): String {
        fun q(a: List<Float>): String { if (a.isEmpty()) return "sin datos"; val s = a.sorted()
            return "mediana ${"%.0f".format(s[s.size / 2])} ms, 9 de cada 10 bajo ${"%.0f".format(s[Math.min(s.size - 1, (s.size * 9) / 10)])} ms, máx ${"%.0f".format(s.last())} ms (${s.size})" }
        val so = synchronized(soltares) { soltares.toList() }; val ar = synchronized(arranques) { arranques.toList() }
        val b = StringBuilder()
        b.append("  Toques (elegir, cotas…), al soltar: ").append(q(so.filter { it[1] == 0f && it[2] != 2f }.map { it[0] })).append('\n')
        b.append("  Toques por zonas (M25), al soltar: ").append(q(so.filter { it[1] == 0f && it[2] == 2f }.map { it[0] })).append('\n')
        b.append("  Trazos pintando todo, al soltar: ").append(q(so.filter { it[1] == 1f && it[2] == 0f }.map { it[0] })).append('\n')
        b.append("  Trazos por zonas (M13), al soltar: ").append(q(so.filter { it[1] == 1f && it[2] == 1f }.map { it[0] })).append('\n')
        b.append("  Trazo que empieza < 0.9 s tras otro, espera: ").append(q(ar.filter { it[0] < 900 }.map { it[1] })).append('\n')
        b.append("  Trazo que empieza > 1.7 s tras otro, espera: ").append(q(ar.filter { it[0] > 1700 }.map { it[1] })).append('\n')
        val cu = synchronized(cuadros) { cuadros.toList() }
        b.append("  Arrastre, cada cuadro pintando todo: ").append(q(cu.filter { it[1] == 0f }.map { it[0] })).append('\n')
        b.append("  Arrastre, cada cuadro por zonas (M25): ").append(q(cu.filter { it[1] == 1f }.map { it[0] }))
        return b.toString()
    }

    // 2.16.1 (M25): cada cuadro de un arrastre [ms, 1 = por zonas, % de pantalla]
    private val cuadros = ArrayList<FloatArray>()
    private val arrastre = ArrayList<FloatArray>()
    fun cuadro(ms: Double, zonas: Boolean, pct: Double) { synchronized(cuadros) { if (cuadros.size < 4000) cuadros.add(floatArrayOf(ms.toFloat(), if (zonas) 1f else 0f, pct.toFloat())) }
        arrastre.add(floatArrayOf(ms.toFloat(), if (zonas) 1f else 0f, pct.toFloat())) }
    private var avisosArrastre = 0
    /** Terminó un arrastre: un renglón con sus cuadros (para comparar M25 prendida y apagada). */
    fun finArrastre(m25: Boolean) {
        if (arrastre.isEmpty()) return
        val a = arrastre.toList(); arrastre.clear()
        if (avisosArrastre++ >= 200) return
        val ms = a.map { it[0] }.sorted(); val z = a.count { it[1] == 1f }; val pct = a.filter { it[1] == 1f }.map { it[2] }.sorted()
        Registro.log("[M25${if (m25) "" else " apagada"}] arrastre: ${a.size} cuadros, $z por zonas${if (pct.isNotEmpty()) " (mediana ${"%.0f".format(pct[pct.size / 2])} % de la pantalla)" else ""}, " +
            "mediana ${"%.1f".format(ms[ms.size / 2])} ms, máx ${"%.1f".format(ms.last())} ms")
    }

    fun alSoltar(ms: Double, extra: String = "") {
        synchronized(soltares) { if (soltares.size < 2000) soltares.add(floatArrayOf(ms.toFloat(), if (ultRects >= 5) 1f else 0f, if (extra.contains("M25")) 2f else if (extra.contains("M13")) 1f else 0f)) }
        if (trazos++ >= 300) return
        Registro.log((pendiente ?: "Soltar") + "; al soltar ${"%.1f".format(ms)} ms$extra")
        pendiente = null
    }
}
