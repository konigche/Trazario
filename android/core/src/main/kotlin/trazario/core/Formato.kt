package trazario.core

/**
 * Formato guardado de una hoja (compatible con lo que guarda la web en localStorage) y lector que valida y repara (#23).
 * Hoja: {"v":2, "nombre", "shapes":[...], "nextId", "vista":{x,y,z}, "undo":[[...]], "redo":[[...]], "creada", "modificada"}
 */
object Formato {
    const val VERSION = 2
    /** Pasos de deshacer que se guardan con la hoja (bug #12). */
    const val HISTORIAL = 40

    class Hoja(
        var id: String,
        var nombre: String,
        var shapes: MutableList<Forma> = mutableListOf(),
        var nextId: Int = 1,
        var vista: Vista? = null,
        var undo: MutableList<List<Forma>> = mutableListOf(),
        var redo: MutableList<List<Forma>> = mutableListOf(),
        var creada: Long = System.currentTimeMillis(),
        var modificada: Long = creada,
    )

    // ---------- escribir ----------
    fun forma(s: Forma): Map<String, Any?> = linkedMapOf(
        "id" to s.id, "closed" to s.closed,
        "pts" to s.pts.map { linkedMapOf("x" to it.x, "y" to it.y) },
        "bulge" to s.bulge, "ths" to s.ths, "fixed" to s.fixed, "seed" to s.seed,
        "refs" to s.refs, "cara" to s.cara,
    ).also { m ->
        // campos nuevos solo si traen algo: los archivos sin locales ni vanos quedan igual que antes
        if (s.nombre.isNotEmpty()) m["nombre"] = s.nombre
        if (s.altura > 0) m["altura"] = s.altura
        if (s.vanos.isNotEmpty()) m["vanos"] = s.vanos.map { v -> linkedMapOf<String, Any?>("lado" to v.lado, "d" to v.d, "ancho" to v.ancho, "tipo" to v.tipo,
            "abre" to v.abre, "mano" to v.mano, "alfeizar" to v.alfeizar, "dintel" to v.dintel) }
    }

    fun formas(l: List<Forma>) = l.map { forma(it) }

    fun hojaJson(h: Hoja): String = JsonMin.write(linkedMapOf(
        "v" to VERSION, "nombre" to h.nombre, "shapes" to formas(h.shapes), "nextId" to h.nextId,
        "vista" to h.vista?.let { linkedMapOf("x" to it.x, "y" to it.y, "z" to it.z) },
        "undo" to h.undo.takeLast(HISTORIAL).map { formas(it) }, "redo" to h.redo.takeLast(HISTORIAL).map { formas(it) },
        "creada" to h.creada, "modificada" to h.modificada,
    ))

    fun prefsJson(p: Prefs): String = JsonMin.write(linkedMapOf(
        "k" to p.k, "orto" to p.orto, "finger" to p.finger, "anc" to p.anc, "ref" to p.ref, "ajuste" to p.ajuste, "tinta" to p.tinta,
        "cotas" to p.cotas, "barra" to p.barra, "totales" to p.totales,
    ))

    // ---------- leer (valida y repara) ----------
    private fun num(v: Any?): Double? = (v as? Number)?.toDouble()?.takeIf { it.isFinite() }

    /** Una forma guardada, reparada; null si no se puede salvar (menos de 2 puntos válidos). */
    fun leerForma(o: Any?, rnd: () -> Double = { Math.random() }): Forma? {
        val m = o as? Map<*, *> ?: return null
        val pts = (m["pts"] as? List<*>)?.mapNotNull { p ->
            val q = p as? Map<*, *> ?: return@mapNotNull null
            val x = num(q["x"]); val y = num(q["y"]); if (x == null || y == null || Math.abs(x) > 1e6 || Math.abs(y) > 1e6) null else Pt(x, y)
        }?.toMutableList() ?: return null
        if (pts.size < 2) return null
        var closed = m["closed"] == true
        if (closed && pts.size < 3) closed = false
        val n = if (closed) pts.size else pts.size - 1
        fun <T> ajustar(l: List<T>, def: T): MutableList<T> = MutableList(n) { l.getOrNull(it) ?: def }
        val bulge = ajustar((m["bulge"] as? List<*>)?.map { num(it)?.coerceIn(-20.0, 20.0) ?: 0.0 } ?: emptyList(), 0.0)
        val th0 = num(m["th"]) ?: 0.0
        val thsL = (m["ths"] as? List<*>)?.map { num(it)?.coerceIn(0.0, 2.0) ?: 0.0 }
        val ths = ajustar(thsL ?: emptyList(), thsL?.lastOrNull() ?: th0.coerceIn(0.0, 2.0))
        val fixed = ajustar((m["fixed"] as? List<*>)?.map { it == true } ?: emptyList(), false)
        val refs = ajustar((m["refs"] as? List<*>)?.map { if (it == "i" || it == "c" || it == "e") it as String else "c" } ?: emptyList(), "c")
        val cara = num(m["cara"])?.let { Js.sign(it).toInt() } ?: 0
        val seed = num(m["seed"]) ?: (rnd() * 100)
        val id = num(m["id"])?.toInt() ?: 0
        val nombre = (m["nombre"] as? String)?.take(60) ?: ""
        val altura = num(m["altura"])?.takeIf { it in 0.0..100.0 } ?: 0.0
        val tipos = Vano.TIPOS.map { it.first }
        val vanos = (m["vanos"] as? List<*>)?.mapNotNull { q -> val v = q as? Map<*, *> ?: return@mapNotNull null
            val lado = num(v["lado"])?.toInt() ?: return@mapNotNull null; val d = num(v["d"]) ?: return@mapNotNull null
            val ancho = num(v["ancho"])?.takeIf { it > 0 && it < 100 } ?: return@mapNotNull null
            if (lado !in 0 until n) return@mapNotNull null
            Vano(lado, d, ancho, (v["tipo"] as? String)?.takeIf { it in tipos } ?: "vano",
                if ((num(v["abre"]) ?: 1.0) < 0) -1 else 1, if ((num(v["mano"]) ?: 1.0) < 0) -1 else 1,
                num(v["alfeizar"])?.coerceIn(0.0, 100.0) ?: 0.0, num(v["dintel"])?.coerceIn(0.0, 100.0) ?: 0.0)
        }?.toMutableList() ?: mutableListOf()
        return Forma(id, closed, pts, bulge, ths, fixed, seed, mutableListOf(), refs, if (closed) 0 else cara, nombre, altura, vanos)
    }

    /** Lista de formas con ids únicos y positivos; devuelve también el siguiente id. */
    fun leerFormas(o: Any?, nextId: Int? = null): Pair<MutableList<Forma>, Int> {
        val l = (o as? List<*>)?.mapNotNull { leerForma(it) }?.toMutableList() ?: mutableListOf()
        val usados = HashSet<Int>(); var max = 0
        for (s in l) if (s.id > 0 && usados.add(s.id)) max = Math.max(max, s.id) else s.id = 0
        for (s in l) if (s.id == 0) { s.id = ++max; usados.add(s.id) }
        val sig = Math.max(nextId ?: 0, max + 1)
        return l to sig
    }

    fun leerHoja(texto: String, id: String, nombre: String = "Hoja"): Hoja {
        val o = try { JsonMin.parse(texto) as? Map<*, *> } catch (e: JsonMin.Error) { null } ?: return Hoja(id, nombre)
        val (shapes, sig) = leerFormas(o["shapes"], num(o["nextId"])?.toInt())
        val vista = (o["vista"] as? Map<*, *>)?.let { v -> val x = num(v["x"]); val y = num(v["y"]); val z = num(v["z"])
            if (x != null && y != null && z != null && z > 0) Vista(x, y, z.coerceIn(3.0, 2000.0)) else null }
        fun hist(k: String) = (o[k] as? List<*>)?.map { leerFormas(it).first as List<Forma> }?.takeLast(HISTORIAL)?.toMutableList() ?: mutableListOf()
        val ahora = System.currentTimeMillis()
        val creada = num(o["creada"])?.toLong() ?: ahora
        return Hoja(id, (o["nombre"] as? String)?.takeIf { it.isNotBlank() } ?: nombre, shapes, sig, vista, hist("undo"), hist("redo"),
            creada, num(o["modificada"])?.toLong() ?: creada)
    }

    fun leerPrefs(texto: String?): Prefs {
        val p = Prefs(); val o = try { texto?.let { JsonMin.parse(it) } as? Map<*, *> } catch (e: JsonMin.Error) { null } ?: return p
        num(o["k"])?.let { p.k = Js.round(it.coerceIn(0.0, 100.0) / 5) * 5 }
        (o["orto"] as? Boolean)?.let { p.orto = it }
        (o["finger"] as? Boolean)?.let { p.finger = it }
        (o["anc"] as? String)?.let { if (it == "a" || it == "b") p.anc = it }
        (o["ref"] as? String)?.let { if (it in listOf("i", "c", "e")) p.ref = it }
        (o["ajuste"] as? String)?.let { if (it == "v" || it == "e") p.ajuste = it }
        (o["tinta"] as? String)?.let { if (it in listOf("auto", "viwoods", "rapida", "basica")) p.tinta = it }
        (o["cotas"] as? Boolean)?.let { p.cotas = it }
        (o["barra"] as? Boolean)?.let { p.barra = it }
        (o["totales"] as? Boolean)?.let { p.totales = it }
        return p
    }
}
