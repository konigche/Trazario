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

    fun inicioTrazo() {
        puntos = 0; rects = 0; omitidos = 0; fantasmas = 0; retrasoSuma = 0; retrasoMax = 0; retrasoN = 0; dibujoMax = 0; dibujos = 0
        panelSuma = 0; panelMax = 0; panelN = 0
        inicio = System.nanoTime()
    }

    /** Nanosegundos desde que el punto salió del digitalizador hasta que lo procesó el hilo de la interfaz. */
    fun retraso(ns: Long) { if (ns < 0) return; retrasoSuma += ns; retrasoN++; if (ns > retrasoMax) retrasoMax = ns }

    /** Nanosegundos desde el último punto del digitalizador hasta que su rectángulo salió con renderWriting. */
    fun panel(ns: Long) { if (ns < 0 || ns > 1_000_000_000L) return; panelSuma += ns; panelN++; if (ns > panelMax) panelMax = ns }

    fun dibujo(ns: Long) { dibujos++; if (ns > dibujoMax) dibujoMax = ns }

    fun finTrazo() {
        if (inicio == 0L) return
        val dur = (System.nanoTime() - inicio) / 1e6; inicio = 0L
        val medio = if (retrasoN > 0) retrasoSuma / retrasoN / 1e6 else 0.0
        pendiente = "Trazo ${"%.0f".format(dur)} ms: $puntos puntos, retraso medio ${"%.1f".format(medio)} ms (máx ${"%.1f".format(retrasoMax / 1e6)}), " +
            "panel $rects rect ($omitidos omitidos por menús), lápiz→panel ${if (panelN > 0) "%.1f".format(panelSuma / panelN / 1e6) else "—"} ms (máx ${"%.1f".format(panelMax / 1e6)}), fantasmas $fantasmas, vista dibujada $dibujos veces (máx ${"%.1f".format(dibujoMax / 1e6)} ms)"
    }

    /** Milisegundos desde que se levantó el lápiz hasta que el plano quedó pintado (reconocer + pintar). */
    fun alSoltar(ms: Double, extra: String = "") {
        if (trazos++ >= 300) return
        Registro.log((pendiente ?: "Soltar") + "; al soltar ${"%.1f".format(ms)} ms$extra")
        pendiente = null
    }
}
