package trazario.core

/**
 * Formato guardado de una hoja (compatible con lo que guarda la web en localStorage) y lector que valida y repara (#23).
 * Hoja: {"v":2, "nombre", "shapes":[...], "nextId", "vista":{x,y,z}, "undo":[[...]], "redo":[[...]], "creada", "modificada"}
 */
object Formato {
    const val VERSION = 2
    /** Pasos de deshacer que se guardan con la hoja (bug #12). */
    const val HISTORIAL = 40
    /** Clases de hoja: planta, alzado o corte. */
    val CLASES = listOf("planta", "alzado", "corte")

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
        /** Notas, símbolos, ejes y niveles. */
        var elems: MutableList<Elemento> = mutableListOf(),
        /** Hoja de la misma libreta que se ve en gris debajo (calco de la otra planta); null = ninguna. */
        var calco: String? = null,
        /** Qué se dibuja en la hoja: "planta" (con locales y áreas), "alzado" o "corte". */
        var clase: String = "planta",
        /** 2.21: corte o fachada conectada a una planta: id de la planta (null = hoja suelta). */
        var origen: String? = null,
        /** De dónde sale: "corte:A" o "fachada:principal". */
        var fuente: String = "",
        /** Lo que salió de la planta (se rehace); lo demás lo dibujó la persona y se queda. */
        var auto: MutableList<Int> = mutableListOf(),
        var autoElems: MutableList<Int> = mutableListOf(),
        /** Huella de la planta con la que se hizo (si cambia, se rehace al abrir). */
        var firma: String = "",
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
        if (s.libre) m["libre"] = true
        if (s.suelto != 0) m["suelto"] = s.suelto
        if (s.mano.size >= 2 && s.manoIdx.size == s.pts.size) { m["mano"] = s.mano.flatMap { listOf(it.x, it.y) }; m["manoIdx"] = s.manoIdx }
        if (s.altura > 0) m["altura"] = s.altura
        // 2.18: uso, altura y desfase por lado, solo si alguno no es el de un muro normal
        if (s.tieneExtras()) { val n = segN(s); s.extrasA(n); m["usos"] = s.usos.take(n); m["alts"] = s.alts.take(n); m["desfs"] = s.desfs.take(n) }
        if (s.vanos.isNotEmpty()) m["vanos"] = s.vanos.map { v -> linkedMapOf<String, Any?>("lado" to v.lado, "d" to v.d, "ancho" to v.ancho, "tipo" to v.tipo,
            "abre" to v.abre, "mano" to v.mano, "alfeizar" to v.alfeizar, "dintel" to v.dintel).also { q -> if (v.hojas > 0) q["hojas"] = v.hojas; if (v.flags != 0) q["flags"] = v.flags } }
    }

    fun formas(l: List<Forma>) = l.map { forma(it) }

    fun elemento(e: Elemento): Map<String, Any?> = linkedMapOf<String, Any?>("id" to e.id, "tipo" to e.tipo, "x" to e.x, "y" to e.y).also { m ->
        if (e.tipo in Elemento.LINEALES) { m["x2"] = e.x2; m["y2"] = e.y2 }
        if (e.rot != 0.0) m["rot"] = e.rot
        if (e.clave.isNotEmpty()) m["clave"] = e.clave
        if (e.texto.isNotEmpty()) m["texto"] = e.texto
        if (e.foto.isNotEmpty()) m["foto"] = e.foto
        if (e.tipo == "nivel" || ((e.tipo == "local" || e.tipo == "nivelz") && e.valor != 0.0)) m["valor"] = e.valor
        if (e.tipo == "mueble") { m["ancho"] = e.ancho; m["fondo"] = e.fondo }
        // 2.19: escalera: altura a salvar, peraltes y ancho de tramo (0 = automático: no se escriben)
        if (e.tipo == "mueble" && Escaleras.es(e.clave)) { if (e.valor > 0) m["valor"] = e.valor; if (e.x2 > 0) m["peraltes"] = e.x2; if (e.y2 > 0) m["tramo"] = e.y2 }
    }

    /** Un paso de deshacer: la lista de formas de siempre o, si tiene elementos, {"f": formas, "e": elementos}. */
    private fun paso(l: List<Forma>): Any = elemsDe(l).let { el -> if (el.isEmpty()) formas(l) else linkedMapOf("f" to formas(l), "e" to el.map { elemento(it) }) }

    fun hojaJson(h: Hoja): String = JsonMin.write(linkedMapOf(
        "v" to VERSION, "nombre" to h.nombre, "shapes" to formas(h.shapes), "nextId" to h.nextId,
        "vista" to h.vista?.let { linkedMapOf("x" to it.x, "y" to it.y, "z" to it.z) },
        "undo" to h.undo.takeLast(HISTORIAL).map { paso(it) }, "redo" to h.redo.takeLast(HISTORIAL).map { paso(it) },
        "creada" to h.creada, "modificada" to h.modificada,
    ).also { m -> if (h.elems.isNotEmpty()) m["elems"] = h.elems.map { elemento(it) }; if (h.calco != null) m["calco"] = h.calco; if (h.clase != "planta") m["clase"] = h.clase
        if (h.origen != null) { m["origen"] = h.origen; m["fuente"] = h.fuente; m["auto"] = h.auto; m["autoElems"] = h.autoElems; m["firma"] = h.firma } })

    fun prefsJson(p: Prefs): String = JsonMin.write(linkedMapOf(
        "k" to p.k, "orto" to p.orto, "finger" to p.finger, "anc" to p.anc, "ref" to p.ref, "ajuste" to p.ajuste, "tinta" to p.tinta,
        "cotas" to p.cotas, "areas" to p.areas, "barra" to p.barra, "totales" to p.totales,
        "respaldo" to p.respaldo, "respaldoNombre" to p.respaldoNombre, "respaldoAuto" to p.respaldoAuto,
        "iman" to p.iman, "animaciones" to p.animaciones, "modoGoma" to p.modoGoma, "gestos" to p.gestos, "trazoDoble" to p.trazoDoble, "formas" to p.formas,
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
                num(v["alfeizar"])?.coerceIn(0.0, 100.0) ?: 0.0, num(v["dintel"])?.coerceIn(0.0, 100.0) ?: 0.0,
                num(v["hojas"])?.toInt()?.coerceIn(0, 12) ?: 0, (num(v["flags"])?.toInt() ?: 0) and 3)
        }?.toMutableList() ?: mutableListOf()
        return Forma(id, closed, pts, bulge, ths, fixed, seed, mutableListOf(), refs, if (closed) 0 else cara, nombre, altura, vanos).also {
            it.libre = m["libre"] == true; it.suelto = (num(m["suelto"])?.toInt() ?: 0) and 3
            // 2.18: por lado (lo que falte o no se entienda = muro normal)
            val usosValidos = Forma.USOS.map { u -> u.first }.toSet()
            (m["usos"] as? List<*>)?.let { l -> it.usos = l.take(n).map { u -> (u as? String)?.takeIf { x -> x in usosValidos } ?: "" }.toMutableList() }
            (m["alts"] as? List<*>)?.let { l -> it.alts = l.take(n).map { a -> num(a)?.takeIf { x -> x in 0.0..100.0 } ?: 0.0 }.toMutableList() }
            (m["desfs"] as? List<*>)?.let { l -> it.desfs = l.take(n).map { a -> num(a)?.takeIf { x -> Math.abs(x) <= 100 } ?: 0.0 }.toMutableList() }
            // 2.17: la línea a mano del trazo doble (si no cuadra con los vértices, se ignora)
            val mn = (m["mano"] as? List<*>)?.mapNotNull { num(it) }; val mi = (m["manoIdx"] as? List<*>)?.mapNotNull { num(it)?.toInt() }
            if (mn != null && mi != null && mn.size >= 4 && mn.size % 2 == 0 && mi.size == pts.size && mi.all { k -> k in 0 until mn.size / 2 }) {
                it.mano = (0 until mn.size / 2).map { k -> Pt(mn[2 * k], mn[2 * k + 1]) }.toMutableList(); it.manoIdx = mi.toMutableList() } }
    }

    /** Un elemento guardado, validado; null si no se puede salvar. */
    fun leerElemento(o: Any?): Elemento? {
        val m = o as? Map<*, *> ?: return null
        val tipo = (m["tipo"] as? String)?.takeIf { it in Elemento.TIPOS } ?: return null
        fun c(k: String) = num(m[k])?.takeIf { Math.abs(it) <= 1e6 }
        val x = c("x") ?: return null; val y = c("y") ?: return null
        val clave = (m["clave"] as? String) ?: ""
        if (tipo == "simbolo" && Simbolos.de(clave) == null) return null
        // 2.21: lo visto de un mueble en un corte o fachada no está en el catálogo (sus líneas van en el texto)
        val vista = tipo == "mueble" && clave == Volumenes.VISTA
        val mu = if (tipo == "mueble" && !vista) Muebles.de(clave) ?: return null else null
        val lineal = tipo in Elemento.LINEALES
        val esc = mu != null && Escaleras.es(clave)
        val x2 = if (lineal) c("x2") ?: x else if (esc) c("peraltes")?.takeIf { it >= 2 && it <= 200 }?.let { Math.round(it).toDouble() } ?: 0.0 else 0.0
        val y2 = if (lineal) c("y2") ?: y else if (esc) c("tramo")?.takeIf { it > 0 && it <= 20 } ?: 0.0 else 0.0
        if (lineal && D(Pt(x, y), Pt(x2, y2)) < 1e-6) return null
        val foto = ((m["foto"] as? String) ?: "").takeIf { Regex("[A-Za-z0-9._-]{1,80}").matches(it) && !it.startsWith(".") } ?: ""
        return Elemento(num(m["id"])?.toInt() ?: 0, tipo, x, y, x2, y2, ((num(m["rot"]) ?: 0.0) % 360 + 360) % 360, clave,
            ((m["texto"] as? String) ?: "").take(if (vista) 200000 else 2000), foto, (c("valor") ?: 0.0).coerceIn(-10000.0, 10000.0),
            if (mu != null) c("ancho")?.takeIf { it > 0 && it <= 50 } ?: mu.ancho else if (vista) c("ancho") ?: .01 else 0.0,
            if (mu != null) c("fondo")?.takeIf { it > 0 && it <= 50 } ?: mu.fondo else if (vista) c("fondo") ?: .01 else 0.0)
    }

    /** Lista de elementos con ids únicos y positivos. */
    fun leerElementos(o: Any?): MutableList<Elemento> {
        val l = (o as? List<*>)?.mapNotNull { leerElemento(it) } ?: return mutableListOf()
        val usados = HashSet<Int>(); var max = l.maxOfOrNull { it.id } ?: 0
        return l.map { e -> if (e.id > 0 && usados.add(e.id)) e else e.copy(id = ++max).also { usados.add(it.id) } }.toMutableList()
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
        fun hist(k: String) = (o[k] as? List<*>)?.map { p ->
            if (p is Map<*, *>) Snap(leerFormas(p["f"]).first, leerElementos(p["e"])) as List<Forma> else leerFormas(p).first as List<Forma>
        }?.takeLast(HISTORIAL)?.toMutableList() ?: mutableListOf()
        val ahora = System.currentTimeMillis()
        val creada = num(o["creada"])?.toLong() ?: ahora
        return Hoja(id, (o["nombre"] as? String)?.takeIf { it.isNotBlank() } ?: nombre, shapes, sig, vista, hist("undo"), hist("redo"),
            creada, num(o["modificada"])?.toLong() ?: creada, leerElementos(o["elems"]), (o["calco"] as? String)?.takeIf { it.isNotBlank() },
            (o["clase"] as? String)?.takeIf { it in CLASES } ?: "planta",
            (o["origen"] as? String)?.takeIf { it.isNotBlank() }, (o["fuente"] as? String) ?: "",
            enteros(o["auto"]), enteros(o["autoElems"]), (o["firma"] as? String) ?: "")
    }
    private fun enteros(v: Any?): MutableList<Int> = (v as? List<*>)?.mapNotNull { num(it)?.toInt() }?.toMutableList() ?: mutableListOf()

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
        (o["areas"] as? Boolean)?.let { p.areas = it }
        (o["barra"] as? Boolean)?.let { p.barra = it }
        (o["totales"] as? Boolean)?.let { p.totales = it }
        (o["respaldo"] as? String)?.let { if (it.startsWith("content://")) p.respaldo = it }
        (o["respaldoNombre"] as? String)?.let { p.respaldoNombre = it.take(120) }
        (o["respaldoAuto"] as? Boolean)?.let { p.respaldoAuto = it }
        (o["iman"] as? Boolean)?.let { p.iman = it }
        (o["gestos"] as? Boolean)?.let { p.gestos = it }
        (o["trazoDoble"] as? Boolean)?.let { p.trazoDoble = it }
        (o["formas"] as? Boolean)?.let { p.formas = it }
        (o["modoGoma"] as? String)?.takeIf { it in setOf("partes", "recortar", "completo") }?.let { p.modoGoma = it }
        (o["animaciones"] as? Boolean)?.let { p.animaciones = it }
        return p
    }
}
