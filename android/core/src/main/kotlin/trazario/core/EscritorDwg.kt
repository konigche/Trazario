package trazario.core

import java.io.ByteArrayOutputStream
import java.util.UUID

// Escritor DWG R2000 (AC1015), propio y sin dependencias.
// El contenido sale del mismo DXF que exporta la app (buildDXF): mismas capas, colores, cotas y textos,
// así el DWG y el DXF de una hoja dicen exactamente lo mismo. Las polilíneas salen como LWPOLYLINE
// (la polilínea nativa de AutoCAD) y las cotas como cotas alineadas reales con su bloque *D.
// Se verifica con tools/leer_dwg.py, un lector independiente probado con DWG guardados por AutoCAD.

/** Flujo de bits DWG: el bit más significativo de cada byte va primero. */
internal class BitsOut {
    private var buf = ByteArray(512)
    var n = 0 // bits escritos
        private set

    private fun cabe(bits: Int) {
        val need = (n + bits + 7) / 8
        if (need > buf.size) buf = buf.copyOf(maxOf(need, buf.size * 2))
    }

    fun b(v: Int) {
        cabe(1)
        if (v and 1 != 0) buf[n ushr 3] = (buf[n ushr 3].toInt() or (0x80 ushr (n and 7))).toByte()
        n++
    }

    fun bits(v: Long, cuantos: Int) { for (i in cuantos - 1 downTo 0) b(((v ushr i) and 1L).toInt()) }
    fun rc(v: Int) = bits(v.toLong() and 0xFF, 8)
    fun rs(v: Int) { rc(v); rc(v ushr 8) }
    fun rl(v: Long) { for (i in 0..3) rc((v ushr (8 * i)).toInt()) }
    fun rd(v: Double) { val l = java.lang.Double.doubleToRawLongBits(v); for (i in 0..7) rc((l ushr (8 * i)).toInt()) }
    fun bb(v: Int) = bits(v.toLong(), 2)
    fun bs(v: Int) {
        val x = v and 0xFFFF
        when {
            x == 0 -> bb(2)
            x == 256 -> bb(3)
            x in 1..255 -> { bb(1); rc(x) }
            else -> { bb(0); rs(x) }
        }
    }
    fun bl(v: Long) {
        when {
            v == 0L -> bb(2)
            v in 1..255 -> { bb(1); rc(v.toInt()) }
            else -> { bb(0); rl(v) }
        }
    }
    fun bd(v: Double) {
        val raw = java.lang.Double.doubleToRawLongBits(v)
        when {
            raw == 0L -> bb(2)
            v == 1.0 -> bb(1)
            else -> { bb(0); rd(v) }
        }
    }
    /** Doble con valor por defecto: guarda solo los bytes que cambian. */
    fun dd(v: Double, def: Double) {
        val a = java.lang.Double.doubleToRawLongBits(v)
        val d = java.lang.Double.doubleToRawLongBits(def)
        when {
            a == d -> bb(0)
            (a ushr 32) == (d ushr 32) -> { bb(1); for (i in 0..3) rc((a ushr (8 * i)).toInt()) }
            (a ushr 48) == (d ushr 48) -> {
                bb(2); rc((a ushr 32).toInt()); rc((a ushr 40).toInt()); for (i in 0..3) rc((a ushr (8 * i)).toInt())
            }
            else -> { bb(3); rd(v) }
        }
    }
    fun bt(v: Double) { if (v == 0.0) b(1) else { b(0); bd(v) } }
    fun be(x: Double, y: Double, z: Double) { if (x == 0.0 && y == 0.0 && z == 1.0) b(1) else { b(0); bd(x); bd(y); bd(z) } }
    fun rd2(x: Double, y: Double) { rd(x); rd(y) }
    fun bd2(x: Double, y: Double) { bd(x); bd(y) }
    fun bd3(x: Double, y: Double, z: Double) { bd(x); bd(y); bd(z) }
    fun t(s: String) {
        val bytes = s.toByteArray(Charsets.ISO_8859_1.let { runCatching { charset("windows-1252") }.getOrDefault(it) })
        bs(bytes.size); for (x in bytes) rc(x.toInt())
    }
    fun h(code: Int, v: Long) {
        var cuantos = 0
        var x = v
        while (x != 0L) { cuantos++; x = x ushr 8 }
        bits(code.toLong(), 4); bits(cuantos.toLong(), 4)
        for (i in cuantos - 1 downTo 0) rc((v ushr (8 * i)).toInt())
    }
    fun h(r: RefDwg) = h(r.code, r.h)
    fun cmc(c: Int) = bs(c)

    /** Agrega otro flujo bit a bit (para pegar los handles detrás de los datos). */
    fun agregar(o: BitsOut) { val ob = o.bytes(); for (i in 0 until o.n) b((ob[i ushr 3].toInt() ushr (7 - (i and 7))) and 1) }
    /** Reescribe [cuantos] bits a partir de la posición [pos]. */
    fun poner(pos: Int, v: Long, cuantos: Int) {
        for (i in 0 until cuantos) {
            val p = pos + i; val bit = ((v ushr (cuantos - 1 - i)) and 1L).toInt()
            val m = 0x80 ushr (p and 7)
            buf[p ushr 3] = (if (bit != 0) buf[p ushr 3].toInt() or m else buf[p ushr 3].toInt() and m.inv()).toByte()
        }
    }
    fun bytes(): ByteArray = buf.copyOf((n + 7) / 8)
}

object EscritorDwg {
    /** La app ofrece DWG solo cuando esto es true. Rafael abrió el DWG de prueba en AutoCAD sin reparar (8 dic 2026). */
    const val LISTO = true

    // ---------- CRC y codificaciones de bytes ----------
    private val TABLA = IntArray(256) { i -> var c = i; repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor 0xA001 else c ushr 1 }; c }
    internal fun crc(d: ByteArray, desde: Int, hasta: Int, semilla: Int): Int {
        var s = semilla
        for (i in desde until hasta) s = (s ushr 8) xor TABLA[(s xor d[i].toInt()) and 0xFF]
        return s and 0xFFFF
    }

    private fun ms(out: ByteArrayOutputStream, v: Int) {
        var x = v
        while (true) {
            if (x >= 0x8000) { val w = (x and 0x7FFF) or 0x8000; out.write(w and 0xFF); out.write(w ushr 8); x = x ushr 15 }
            else { out.write(x and 0xFF); out.write(x ushr 8); return }
        }
    }
    private fun mcSinSigno(out: ByteArrayOutputStream, v: Long) {
        var x = v
        while (x >= 0x80) { out.write(((x and 0x7F) or 0x80).toInt()); x = x ushr 7 }
        out.write(x.toInt())
    }
    private fun mcConSigno(out: ByteArrayOutputStream, v: Long) {
        var x = if (v < 0) -v else v
        while (x >= 0x40) { out.write(((x and 0x7F) or 0x80).toInt()); x = x ushr 7 }
        out.write((x or (if (v < 0) 0x40L else 0L)).toInt())
    }
    private fun ByteArrayOutputStream.rl(v: Long) { for (i in 0..3) write(((v ushr (8 * i)) and 0xFF).toInt()) }
    private fun ByteArrayOutputStream.rs(v: Int) { write(v and 0xFF); write((v ushr 8) and 0xFF) }

    private fun hexa(s: String) = ByteArray(s.length / 2) { s.substring(2 * it, 2 * it + 2).toInt(16).toByte() }
    private val CENT_ARCHIVO = hexa("95A04E2899821AE55E41E05F9D3A4D00")
    private val CENT_VARS_INI = hexa("CF7B1F23FDDE38A95F7C68B84E6D335F")
    private val CENT_VARS_FIN = hexa("3084E0DC0221C756A0839747B192CCA0")
    private val CENT_CLASES_INI = hexa("8DA1C4B8C4A9F8C5C0DCF45FE7CFB68A")
    private val CENT_CLASES_FIN = hexa("725E3B473B56073A3F230BA018304975")
    private val CENT_MINI_INI = hexa("1F256D07D43628289D57CA3F9D44102B")
    private val CENT_MINI_FIN = hexa("E0DA92F82BC9D7D762A835C062BBEFD4")
    private val CENT_2DO_INI = hexa("D47B21CE28939FBF53244009123CAA01")
    private val CENT_2DO_FIN = hexa("2B84DE31D76C6040ACDBBFF6EDC355FE")

    // ---------- tipos de objeto ----------
    private const val T_TEXT = 1; private const val T_BLOCK = 4; private const val T_ENDBLK = 5
    private const val T_LINE = 19; private const val T_DIM_ALIGNED = 22; private const val T_DICTIONARY = 42
    private const val T_BLOCK_CONTROL = 48; private const val T_BLOCK_HEADER = 49
    private const val T_LAYER_CONTROL = 50; private const val T_LAYER = 51
    private const val T_STYLE_CONTROL = 52; private const val T_STYLE = 53
    private const val T_LTYPE_CONTROL = 56; private const val T_LTYPE = 57
    private const val T_VIEW_CONTROL = 60; private const val T_UCS_CONTROL = 62
    private const val T_VPORT_CONTROL = 64; private const val T_VPORT = 65
    private const val T_APPID_CONTROL = 66; private const val T_APPID = 67
    private const val T_DIMSTYLE_CONTROL = 68; private const val T_DIMSTYLE = 69
    private const val T_VX_CONTROL = 70; private const val T_MLINESTYLE = 73; private const val T_LWPOLYLINE = 77
    private const val T_DICTIONARYWDFLT = 500; private const val T_PLACEHOLDER = 501; private const val T_LAYOUT = 502

    // ---------- handles fijos (los mismos que usa AutoCAD en un dibujo nuevo) ----------
    private const val H_BLOCK_CONTROL = 0x1L; private const val H_LAYER_CONTROL = 0x2L; private const val H_STYLE_CONTROL = 0x3L
    private const val H_LTYPE_CONTROL = 0x5L; private const val H_VIEW_CONTROL = 0x6L; private const val H_UCS_CONTROL = 0x7L
    private const val H_VPORT_CONTROL = 0x8L; private const val H_APPID_CONTROL = 0x9L; private const val H_DIMSTYLE_CONTROL = 0xAL
    private const val H_VX_CONTROL = 0xBL; private const val H_RAIZ = 0xCL; private const val H_GRUPOS = 0xDL
    private const val H_ESTILOS_TRAZADO = 0xEL; private const val H_NORMAL = 0xFL; private const val H_CAPA0 = 0x10L
    private const val H_STANDARD = 0x11L; private const val H_ACAD = 0x12L; private const val H_BYBLOCK = 0x14L
    private const val H_BYLAYER = 0x15L; private const val H_CONTINUOUS = 0x16L; private const val H_MLINE_DIC = 0x17L
    private const val H_MLINE = 0x18L; private const val H_PLOTSET_DIC = 0x19L; private const val H_LAYOUT_DIC = 0x1AL
    private const val H_MS = 0x1FL; private const val H_MS_BLOCK = 0x20L; private const val H_MS_ENDBLK = 0x21L
    private const val H_MODEL = 0x22L; private const val H_DIMSTYLE = 0x27L; private const val H_PS = 0x50L
    private const val H_LAYOUT1 = 0x51L; private const val H_PS_BLOCK = 0x52L; private const val H_PS_ENDBLK = 0x53L
    private const val H_VPORT = 0x60L; private const val H_PRIMERO_LIBRE = 0x61L

    // ---------- contenido leído del DXF ----------
    internal sealed class Ent { abstract val capa: String; abstract val color: Int }
    internal class Poli(override val capa: String, override val color: Int, val cerrada: Boolean, val xs: DoubleArray, val ys: DoubleArray, val bulges: DoubleArray) : Ent()
    internal class Linea(override val capa: String, override val color: Int, val x1: Double, val y1: Double, val x2: Double, val y2: Double) : Ent()
    internal class Texto(override val capa: String, override val color: Int, val x: Double, val y: Double, val alto: Double, val texto: String,
                         val grados: Double, val alinH: Int, val ax: Double, val ay: Double) : Ent()
    internal class Cota(override val capa: String, override val color: Int, val bloque: String, val dx: Double, val dy: Double, val tx: Double, val ty: Double,
                        val x13: Double, val y13: Double, val x14: Double, val y14: Double, val texto: String) : Ent()
    internal class Bloque(val nombre: String, val ents: List<Ent>)
    internal class Contenido(val capas: List<Pair<String, Int>>, val bloques: List<Bloque>, val ents: List<Ent>)

    /** Lee el DXF R12 que escribe buildDXF (pares código/valor). */
    internal fun leerDxf(dxf: String): Contenido {
        val l = dxf.split("\r\n", "\n")
        val pares = ArrayList<Pair<Int, String>>()
        var i = 0
        while (i + 1 < l.size) { val c = l[i].trim(); if (c.isEmpty()) { i++; continue }; pares.add(c.toInt() to l[i + 1]); i += 2 }
        val capas = ArrayList<Pair<String, Int>>(); val bloques = ArrayList<Bloque>(); val ents = ArrayList<Ent>()
        var k = 0
        fun grupo(): Map<Int, MutableList<String>> {
            val m = LinkedHashMap<Int, MutableList<String>>(); k++
            while (k < pares.size && pares[k].first != 0) { m.getOrPut(pares[k].first) { ArrayList() }.add(pares[k].second); k++ }
            return m
        }
        fun Map<Int, MutableList<String>>.s(c: Int, d: String = "") = this[c]?.firstOrNull() ?: d
        fun Map<Int, MutableList<String>>.d(c: Int, d: Double = 0.0) = this[c]?.firstOrNull()?.trim()?.toDouble() ?: d
        fun Map<Int, MutableList<String>>.i(c: Int, d: Int = 0) = this[c]?.firstOrNull()?.trim()?.toInt() ?: d
        var seccion = ""
        var bloque: Pair<String, ArrayList<Ent>>? = null
        while (k < pares.size) {
            val (c, v) = pares[k]
            if (c != 0) { k++; continue }
            val tipo = v.trim()
            if (tipo == "SECTION") { val g = grupo(); seccion = g.s(2); continue }
            if (tipo == "ENDSEC" || tipo == "EOF" || tipo == "TABLE" || tipo == "ENDTAB") { grupo(); continue }
            val g = grupo()
            val destino: MutableList<Ent> = bloque?.second ?: ents
            when (tipo) {
                "LAYER" -> capas.add(g.s(2) to g.i(62, 7))
                "BLOCK" -> bloque = g.s(2) to ArrayList()
                "ENDBLK" -> { val b = bloque!!; bloques.add(Bloque(b.first, b.second)); bloque = null }
                "POLYLINE" -> {
                    val xs = ArrayList<Double>(); val ys = ArrayList<Double>(); val bs = ArrayList<Double>()
                    while (k < pares.size && pares[k].second.trim() == "VERTEX") { val vg = grupo(); xs.add(vg.d(10)); ys.add(vg.d(20)); bs.add(vg.d(42)) }
                    if (k < pares.size && pares[k].second.trim() == "SEQEND") grupo()
                    destino.add(Poli(g.s(8, "0"), g.i(62, 256), g.i(70) and 1 != 0, xs.toDoubleArray(), ys.toDoubleArray(), bs.toDoubleArray()))
                }
                "LINE" -> destino.add(Linea(g.s(8, "0"), g.i(62, 256), g.d(10), g.d(20), g.d(11), g.d(21)))
                "TEXT" -> destino.add(Texto(g.s(8, "0"), g.i(62, 256), g.d(10), g.d(20), g.d(40), g.s(1), g.d(50), g.i(72), g.d(11, g.d(10)), g.d(21, g.d(20))))
                "DIMENSION" -> destino.add(Cota(g.s(8, "0"), g.i(62, 256), g.s(2), g.d(10), g.d(20), g.d(11), g.d(21), g.d(13), g.d(23), g.d(14), g.d(24), g.s(1)))
                else -> {}
            }
        }
        return Contenido(capas, bloques, ents)
    }

    // ---------- objetos ----------
    private class Obj(val h: Long, val tipo: Int) {
        val d = BitsOut(); val hs = BitsOut(); var posBitsize = 0
    }

    private fun nuevo(h: Long, tipo: Int): Obj {
        val o = Obj(h, tipo)
        o.d.bs(tipo); o.posBitsize = o.d.n; o.d.rl(0); o.d.h(0, h)
        o.d.bs(0) // sin datos extendidos
        return o
    }

    /** Objeto no gráfico: reactores en los datos; dueño, reactores y diccionario propio en los handles. */
    private fun objeto(h: Long, tipo: Int, dueno: Long, reactores: List<Long> = emptyList()): Obj {
        val o = nuevo(h, tipo)
        o.d.bl(reactores.size.toLong())
        o.hs.h(4, dueno); for (r in reactores) o.hs.h(4, r); o.hs.h(3, 0)
        return o
    }

    private fun tabla(o: Obj, nombre: String) {
        o.d.t(nombre); o.d.b(1); o.d.bs(0); o.d.b(0)
        o.hs.h(5, 0) // sin xref
    }

    /** Entidad: modo 0 (dentro de un bloque, con dueño), 1 (espacio papel) o 2 (espacio modelo). */
    private fun entidad(h: Long, tipo: Int, modo: Int, dueno: Long, color: Int, capa: Long, prev: Long, next: Long): Obj {
        val o = nuevo(h, tipo)
        o.d.b(0) // sin imagen
        o.d.bb(modo); o.d.bl(0); o.d.b(0) // sin reactores; enlaces explícitos
        o.d.cmc(color); o.d.bd(1.0); o.d.bb(0); o.d.bb(0); o.d.bs(0); o.d.rc(29)
        if (modo == 0) o.hs.h(4, dueno)
        o.hs.h(3, 0)
        o.hs.h(4, prev); o.hs.h(4, next)
        o.hs.h(5, capa)
        return o
    }

    private fun cerrar(o: Obj): ByteArray {
        o.d.poner(o.posBitsize, 0, 32)
        val bitsize = o.d.n.toLong()
        for (i in 0..3) o.d.poner(o.posBitsize + 8 * i, (bitsize ushr (8 * i)) and 0xFF, 8)
        o.d.agregar(o.hs)
        val datos = o.d.bytes()
        val out = ByteArrayOutputStream()
        ms(out, datos.size); out.write(datos)
        val sinCrc = out.toByteArray()
        out.rs(0)
        val todo = out.toByteArray()
        val c = crc(sinCrc, 0, sinCrc.size, 0xC0C1)
        todo[todo.size - 2] = (c and 0xFF).toByte(); todo[todo.size - 1] = (c ushr 8).toByte()
        return todo
    }

    // ---------- acotado (igual al DXF) ----------
    private val ACOTADO: Map<String, Any> = linkedMapOf(
        "DIMPOST" to "", "DIMAPOST" to "", "DIMSCALE" to 1.0, "DIMASZ" to 0.05, "DIMEXO" to 0.05, "DIMDLI" to 0.38,
        "DIMEXE" to 0.05, "DIMRND" to 0.01, "DIMDLE" to 0.0, "DIMTP" to 0.0, "DIMTM" to 0.0, "DIMTOL" to 0, "DIMLIM" to 0,
        "DIMTIH" to 0, "DIMTOH" to 0, "DIMSE1" to 0, "DIMSE2" to 0, "DIMTAD" to 1, "DIMZIN" to 8, "DIMAZIN" to 0,
        "DIMTXT" to 0.1, "DIMCEN" to 0.09, "DIMTSZ" to 0.04, "DIMALTF" to 25.4, "DIMLFAC" to 1.0, "DIMTVP" to 0.0,
        "DIMTFAC" to 1.0, "DIMGAP" to 0.03, "DIMALTRND" to 0.0, "DIMALT" to 0, "DIMALTD" to 2, "DIMTOFL" to 0,
        "DIMSAH" to 0, "DIMTIX" to 0, "DIMSOXD" to 0, "DIMCLRD" to 0, "DIMCLRE" to 0, "DIMCLRT" to 0, "DIMADEC" to 0,
        "DIMDEC" to 2, "DIMTDEC" to 2, "DIMALTU" to 2, "DIMALTTD" to 2, "DIMAUNIT" to 0, "DIMFRAC" to 0, "DIMLUNIT" to 2,
        "DIMDSEP" to 46, "DIMTMOVE" to 0, "DIMJUST" to 0, "DIMSD1" to 0, "DIMSD2" to 0, "DIMTOLJ" to 1, "DIMTZIN" to 0,
        "DIMALTZ" to 0, "DIMALTTZ" to 0, "DIMUPT" to 0, "DIMATFIT" to 3, "DIMLWD" to 65534, "DIMLWE" to 65534,
    )
    private val TIPOS_ACOTADO = linkedMapOf(
        "DIMPOST" to "T", "DIMAPOST" to "T", "DIMSCALE" to "BD", "DIMASZ" to "BD", "DIMEXO" to "BD", "DIMDLI" to "BD",
        "DIMEXE" to "BD", "DIMRND" to "BD", "DIMDLE" to "BD", "DIMTP" to "BD", "DIMTM" to "BD", "DIMTOL" to "B", "DIMLIM" to "B",
        "DIMTIH" to "B", "DIMTOH" to "B", "DIMSE1" to "B", "DIMSE2" to "B", "DIMTAD" to "BS", "DIMZIN" to "BS", "DIMAZIN" to "BS",
        "DIMTXT" to "BD", "DIMCEN" to "BD", "DIMTSZ" to "BD", "DIMALTF" to "BD", "DIMLFAC" to "BD", "DIMTVP" to "BD",
        "DIMTFAC" to "BD", "DIMGAP" to "BD", "DIMALTRND" to "BD", "DIMALT" to "B", "DIMALTD" to "BS", "DIMTOFL" to "B",
        "DIMSAH" to "B", "DIMTIX" to "B", "DIMSOXD" to "B", "DIMCLRD" to "CMC", "DIMCLRE" to "CMC", "DIMCLRT" to "CMC", "DIMADEC" to "BS",
        "DIMDEC" to "BS", "DIMTDEC" to "BS", "DIMALTU" to "BS", "DIMALTTD" to "BS", "DIMAUNIT" to "BS", "DIMFRAC" to "BS", "DIMLUNIT" to "BS",
        "DIMDSEP" to "BS", "DIMTMOVE" to "BS", "DIMJUST" to "BS", "DIMSD1" to "B", "DIMSD2" to "B", "DIMTOLJ" to "BS", "DIMTZIN" to "BS",
        "DIMALTZ" to "BS", "DIMALTTZ" to "BS", "DIMUPT" to "B", "DIMATFIT" to "BS", "DIMLWD" to "BS", "DIMLWE" to "BS",
    )

    private fun escribirValor(b: BitsOut, tipo: String, v: Any?) {
        when (tipo) {
            "B" -> b.b((v as Number).toInt())
            "BS" -> b.bs((v as Number).toInt())
            "BL" -> b.bl((v as Number).toLong())
            "RC" -> b.rc((v as Number).toInt())
            "BD" -> b.bd((v as Number).toDouble())
            "CMC" -> b.cmc((v as Number).toInt())
            "T", "TV" -> b.t(v as String)
            "H" -> b.h(v as RefDwg)
            "3BD" -> { val a = v as DoubleArray; b.bd3(a[0], a[1], a[2]) }
            "2RD" -> { val a = v as DoubleArray; b.rd2(a[0], a[1]) }
            else -> throw IllegalArgumentException(tipo)
        }
    }

    fun escribir(pl: Plano): ByteArray = escribir(buildDXF(pl), System.currentTimeMillis(), UUID.randomUUID())

    /** Convierte el DXF de la app en un DWG R2000. [ahora] y [guid] se pasan para que las pruebas sean repetibles. */
    fun escribir(dxf: String, ahora: Long, guid: UUID): ByteArray {
        val c = leerDxf(dxf)
        var libre = H_PRIMERO_LIBRE
        fun nuevoHandle() = libre++

        // capas: la 0 primero, luego las del DXF
        val capas = LinkedHashMap<String, Pair<Long, Int>>()
        capas["0"] = H_CAPA0 to (c.capas.firstOrNull { it.first == "0" }?.second ?: 7)
        for ((n, col) in c.capas) if (n != "0" && n !in capas) capas[n] = nuevoHandle() to col
        fun capa(n: String): Long = capas.getOrPut(n) { nuevoHandle() to 7 }.first
        for (b in c.bloques) for (e in b.ents) capa(e.capa)
        for (e in c.ents) capa(e.capa)

        // handles de bloques *D y de entidades
        class BloqueH(val b: Bloque, val bh: Long, val ini: Long, val ents: List<Long>, val fin: Long)
        val bloques = c.bloques.map { b -> val bh = nuevoHandle(); val ini = nuevoHandle(); val es = b.ents.map { nuevoHandle() }; BloqueH(b, bh, ini, es, nuevoHandle()) }
        val porNombre = bloques.associateBy { it.b.nombre }
        val entsMs = c.ents.map { nuevoHandle() }
        val semilla = libre

        val objs = LinkedHashMap<Long, ByteArray>()
        fun pon(o: Obj) { objs[o.h] = cerrar(o) }

        // ---- extensión del dibujo ----
        var x0 = Double.POSITIVE_INFINITY; var y0 = Double.POSITIVE_INFINITY; var x1 = Double.NEGATIVE_INFINITY; var y1 = Double.NEGATIVE_INFINITY
        fun ext(x: Double, y: Double) { if (x < x0) x0 = x; if (y < y0) y0 = y; if (x > x1) x1 = x; if (y > y1) y1 = y }
        fun extEnt(e: Ent) {
            when (e) {
                is Poli -> for (i in e.xs.indices) ext(e.xs[i], e.ys[i])
                is Linea -> { ext(e.x1, e.y1); ext(e.x2, e.y2) }
                is Texto -> ext(e.x, e.y)
                is Cota -> { ext(e.x13, e.y13); ext(e.x14, e.y14); ext(e.dx, e.dy); ext(e.tx, e.ty); porNombre[e.bloque]?.b?.ents?.forEach { extEnt(it) } }
            }
        }
        c.ents.forEach { extEnt(it) }
        if (x0 > x1) { x0 = 0.0; y0 = 0.0; x1 = 10.0; y1 = 10.0 }

        // ---- tablas de control ----
        fun control(h: Long, tipo: Int, entradas: List<Long>, extra: (Obj) -> Unit = {}) {
            val o = objeto(h, tipo, 0)
            o.d.bs(entradas.size)
            if (tipo == T_DIMSTYLE_CONTROL) o.d.rc(0)
            for (e in entradas) o.hs.h(2, e)
            extra(o); pon(o)
        }
        control(H_BLOCK_CONTROL, T_BLOCK_CONTROL, bloques.map { it.bh }) { it.hs.h(3, H_MS); it.hs.h(3, H_PS) }
        control(H_LAYER_CONTROL, T_LAYER_CONTROL, capas.values.map { it.first })
        control(H_STYLE_CONTROL, T_STYLE_CONTROL, listOf(H_STANDARD))
        control(H_LTYPE_CONTROL, T_LTYPE_CONTROL, listOf(H_CONTINUOUS)) { it.hs.h(3, H_BYBLOCK); it.hs.h(3, H_BYLAYER) }
        control(H_VIEW_CONTROL, T_VIEW_CONTROL, emptyList())
        control(H_UCS_CONTROL, T_UCS_CONTROL, emptyList())
        control(H_VPORT_CONTROL, T_VPORT_CONTROL, listOf(H_VPORT))
        control(H_APPID_CONTROL, T_APPID_CONTROL, listOf(H_ACAD))
        control(H_DIMSTYLE_CONTROL, T_DIMSTYLE_CONTROL, listOf(H_DIMSTYLE))
        control(H_VX_CONTROL, T_VX_CONTROL, emptyList())

        // ---- diccionarios ----
        fun diccionario(h: Long, dueno: Long, reactores: List<Long>, items: List<Pair<String, Long>>, tipo: Int = T_DICTIONARY, defecto: Long? = null) {
            val o = objeto(h, tipo, dueno, reactores)
            o.d.bl(items.size.toLong()); o.d.bs(1); o.d.rc(0)
            for ((n, _) in items) o.d.t(n)
            for ((_, x) in items) o.hs.h(2, x)
            if (defecto != null) o.hs.h(5, defecto)
            pon(o)
        }
        diccionario(H_RAIZ, 0, emptyList(), listOf("ACAD_GROUP" to H_GRUPOS, "ACAD_LAYOUT" to H_LAYOUT_DIC, "ACAD_MLINESTYLE" to H_MLINE_DIC,
            "ACAD_PLOTSETTINGS" to H_PLOTSET_DIC, "ACAD_PLOTSTYLENAME" to H_ESTILOS_TRAZADO))
        diccionario(H_GRUPOS, H_RAIZ, listOf(H_RAIZ), emptyList())
        diccionario(H_ESTILOS_TRAZADO, H_RAIZ, listOf(H_RAIZ), listOf("Normal" to H_NORMAL), T_DICTIONARYWDFLT, H_NORMAL)
        pon(objeto(H_NORMAL, T_PLACEHOLDER, H_ESTILOS_TRAZADO, listOf(H_ESTILOS_TRAZADO)))
        diccionario(H_MLINE_DIC, H_RAIZ, listOf(H_RAIZ), listOf("Standard" to H_MLINE))
        diccionario(H_PLOTSET_DIC, H_RAIZ, listOf(H_RAIZ), emptyList())
        diccionario(H_LAYOUT_DIC, H_RAIZ, listOf(H_RAIZ), listOf("Layout1" to H_LAYOUT1, "Model" to H_MODEL))

        run { // estilo de multilínea STANDARD (obligatorio)
            val o = objeto(H_MLINE, T_MLINESTYLE, H_MLINE_DIC, listOf(H_MLINE_DIC))
            o.d.t("STANDARD"); o.d.t(""); o.d.bs(0); o.d.cmc(256); o.d.bd(Math.PI / 2); o.d.bd(Math.PI / 2)
            o.d.rc(2); o.d.bd(0.5); o.d.cmc(256); o.d.bs(32767); o.d.bd(-0.5); o.d.cmc(256); o.d.bs(32767)
            pon(o)
        }

        // ---- capas ----
        for ((nombre, v) in capas) {
            val o = objeto(v.first, T_LAYER, H_LAYER_CONTROL); tabla(o, nombre)
            o.d.bs(16 or (31 shl 5)) // se imprime, grosor por defecto
            o.d.cmc(v.second)
            o.hs.h(5, H_NORMAL); o.hs.h(5, H_CONTINUOUS)
            pon(o)
        }
        run { // estilo de texto
            val o = objeto(H_STANDARD, T_STYLE, H_STYLE_CONTROL); tabla(o, "Standard")
            o.d.b(0); o.d.b(0); o.d.bd(0.0); o.d.bd(1.0); o.d.bd(0.0); o.d.rc(0); o.d.bd(0.1); o.d.t("txt"); o.d.t("")
            pon(o)
        }
        run { val o = objeto(H_ACAD, T_APPID, H_APPID_CONTROL); tabla(o, "ACAD"); o.d.rc(0); pon(o) }
        for ((h, nombre, desc) in listOf(Triple(H_BYBLOCK, "ByBlock", ""), Triple(H_BYLAYER, "ByLayer", ""), Triple(H_CONTINUOUS, "Continuous", "Solid line"))) {
            val o = objeto(h, T_LTYPE, H_LTYPE_CONTROL); tabla(o, nombre)
            o.d.t(desc); o.d.bd(0.0); o.d.rc('A'.code); o.d.rc(0)
            repeat(256) { o.d.rc(0) }
            pon(o)
        }
        run { // estilo de cota
            val o = objeto(H_DIMSTYLE, T_DIMSTYLE, H_DIMSTYLE_CONTROL); tabla(o, "Standard")
            for ((n, t) in TIPOS_ACOTADO) escribirValor(o.d, t, ACOTADO.getValue(n))
            o.d.b(0)
            o.hs.h(5, H_STANDARD); repeat(4) { o.hs.h(5, 0) }
            pon(o)
        }
        run { // vista activa: el plano completo
            val o = objeto(H_VPORT, T_VPORT, H_VPORT_CONTROL); tabla(o, "*Active")
            val w = maxOf(x1 - x0, 1.0); val h = maxOf(y1 - y0, 1.0)
            val alto = maxOf(h, w / 1.6) * 1.1
            o.d.bd(alto); o.d.bd(alto * 1.6); o.d.rd2((x0 + x1) / 2, (y0 + y1) / 2)
            o.d.bd3(0.0, 0.0, 0.0); o.d.bd3(0.0, 0.0, 1.0); o.d.bd(0.0); o.d.bd(50.0); o.d.bd(0.0); o.d.bd(0.0)
            o.d.bits(1, 4); o.d.rc(0); o.d.rd2(0.0, 0.0); o.d.rd2(1.0, 1.0)
            o.d.b(0); o.d.bs(1000); o.d.b(1); o.d.bb(3); o.d.b(0); o.d.rd2(1.0, 1.0); o.d.b(0); o.d.b(0); o.d.bs(0)
            o.d.bd(0.0); o.d.rd2(0.0, 0.0); o.d.rd2(1.0, 1.0)
            o.d.b(0); o.d.b(1); o.d.bd3(0.0, 0.0, 0.0); o.d.bd3(1.0, 0.0, 0.0); o.d.bd3(0.0, 1.0, 0.0); o.d.bd(0.0); o.d.bs(0)
            o.hs.h(5, 0); o.hs.h(5, 0)
            pon(o)
        }

        // ---- espacios modelo y papel ----
        fun cabeceraBloque(h: Long, nombre: String, anonimo: Boolean, ini: Long, prim: Long, ult: Long, fin: Long, layout: Long) {
            val o = objeto(h, T_BLOCK_HEADER, H_BLOCK_CONTROL); tabla(o, nombre)
            o.d.b(if (anonimo) 1 else 0); o.d.b(0); o.d.b(0); o.d.b(0); o.d.b(0)
            o.d.bd3(0.0, 0.0, 0.0); o.d.t(""); o.d.rc(0); o.d.t(""); o.d.bl(0)
            o.hs.h(3, ini); o.hs.h(4, prim); o.hs.h(4, ult); o.hs.h(3, fin); o.hs.h(5, layout)
            pon(o)
        }
        fun inicioFin(hIni: Long, hFin: Long, modo: Int, dueno: Long, nombre: String) {
            val a = entidad(hIni, T_BLOCK, modo, dueno, 256, H_CAPA0, 0, 0); a.d.t(nombre); pon(a)
            pon(entidad(hFin, T_ENDBLK, modo, dueno, 256, H_CAPA0, 0, 0))
        }
        cabeceraBloque(H_MS, "*Model_Space", false, H_MS_BLOCK, entsMs.firstOrNull() ?: 0, entsMs.lastOrNull() ?: 0, H_MS_ENDBLK, H_MODEL)
        inicioFin(H_MS_BLOCK, H_MS_ENDBLK, 2, H_MS, "*Model_Space")
        cabeceraBloque(H_PS, "*Paper_Space", false, H_PS_BLOCK, 0, 0, H_PS_ENDBLK, H_LAYOUT1)
        inicioFin(H_PS_BLOCK, H_PS_ENDBLK, 1, H_PS, "*Paper_Space")

        fun layout(h: Long, bloque: Long, nombre: String, tab: Int, modelo: Boolean) {
            val o = objeto(h, T_LAYOUT, H_LAYOUT_DIC, listOf(H_LAYOUT_DIC))
            if (modelo) {
                o.d.t(""); o.d.t("none_device"); o.d.bs(11952); o.d.bd(6.35); o.d.bd(19.05); o.d.bd(6.35); o.d.bd(19.05)
                o.d.bd(215.9); o.d.bd(279.4); o.d.t("ANSI_A_(8.50_x_11.00_Inches)"); o.d.bd2(0.0, 0.0)
                o.d.bs(0); o.d.bs(1); o.d.bs(0); o.d.bd2(0.0, 0.0); o.d.bd2(0.0, 0.0); o.d.t("")
                o.d.bd(1.0); o.d.bd(1.0); o.d.t(""); o.d.bs(0); o.d.bd(1.0); o.d.bd2(0.0, 0.0)
            } else {
                o.d.t(""); o.d.t("None"); o.d.bs(688); o.d.bd(0.0); o.d.bd(0.0); o.d.bd(0.0); o.d.bd(0.0)
                o.d.bd(0.0); o.d.bd(0.0); o.d.t(""); o.d.bd2(0.0, 0.0)
                o.d.bs(0); o.d.bs(0); o.d.bs(5); o.d.bd2(0.0, 0.0); o.d.bd2(0.0, 0.0); o.d.t("")
                o.d.bd(1.0); o.d.bd(1.0); o.d.t(""); o.d.bs(16); o.d.bd(1.0); o.d.bd2(0.0, 0.0)
            }
            o.d.t(nombre); o.d.bs(tab); o.d.bs(1)
            o.d.bd3(0.0, 0.0, 0.0); o.d.rd2(0.0, 0.0); o.d.rd2(12.0, 9.0)
            o.d.bd3(0.0, 0.0, 0.0); o.d.bd3(1.0, 0.0, 0.0); o.d.bd3(0.0, 1.0, 0.0); o.d.bd(0.0); o.d.bs(0)
            o.d.bd3(0.0, 0.0, 0.0); o.d.bd3(0.0, 0.0, 0.0)
            o.hs.h(4, bloque); o.hs.h(4, 0); o.hs.h(5, 0); o.hs.h(5, 0)
            pon(o)
        }
        layout(H_MODEL, H_MS, "Model", 0, true)
        layout(H_LAYOUT1, H_PS, "Layout1", 1, false)

        // ---- entidades ----
        fun escribirEnt(e: Ent, h: Long, modo: Int, dueno: Long, prev: Long, next: Long) {
            val capaH = capa(e.capa)
            when (e) {
                is Linea -> {
                    val o = entidad(h, T_LINE, modo, dueno, e.color, capaH, prev, next)
                    o.d.b(1); o.d.rd(e.x1); o.d.dd(e.x2, e.x1); o.d.rd(e.y1); o.d.dd(e.y2, e.y1)
                    o.d.bt(0.0); o.d.be(0.0, 0.0, 1.0); pon(o)
                }
                is Poli -> {
                    val o = entidad(h, T_LWPOLYLINE, modo, dueno, e.color, capaH, prev, next)
                    val conArcos = e.bulges.any { it != 0.0 }
                    o.d.bs((if (e.cerrada) 512 else 0) or (if (conArcos) 16 else 0))
                    o.d.bl(e.xs.size.toLong())
                    if (conArcos) o.d.bl(e.xs.size.toLong())
                    for (i in e.xs.indices) {
                        if (i == 0) o.d.rd2(e.xs[0], e.ys[0]) else { o.d.dd(e.xs[i], e.xs[i - 1]); o.d.dd(e.ys[i], e.ys[i - 1]) }
                    }
                    if (conArcos) for (bu in e.bulges) o.d.bd(bu)
                    pon(o)
                }
                is Texto -> {
                    val o = entidad(h, T_TEXT, modo, dueno, e.color, capaH, prev, next)
                    val rot = e.grados * Math.PI / 180
                    val alineado = e.alinH != 0
                    var fl = 0x01 or 0x04 or 0x10 or 0x20 or 0x80 // sin elevación, oblicuo, ancho, generación ni alineación vertical
                    if (!alineado) fl = fl or 0x02 or 0x40
                    if (rot == 0.0) fl = fl or 0x08
                    o.d.rc(fl)
                    o.d.rd2(e.x, e.y)
                    if (alineado) { o.d.dd(e.ax, e.x); o.d.dd(e.ay, e.y) }
                    o.d.be(0.0, 0.0, 1.0); o.d.bt(0.0)
                    if (rot != 0.0) o.d.rd(rot)
                    o.d.rd(e.alto)
                    o.d.t(e.texto)
                    if (alineado) o.d.bs(e.alinH)
                    o.hs.h(5, H_STANDARD)
                    pon(o)
                }
                is Cota -> {
                    val b = porNombre[e.bloque] ?: return
                    val o = entidad(h, T_DIM_ALIGNED, modo, dueno, e.color, capaH, prev, next)
                    o.d.bd3(0.0, 0.0, 1.0); o.d.rd2(e.tx, e.ty); o.d.bd(0.0)
                    o.d.rc(10) // texto donde lo pusimos, con su bloque
                    o.d.t(e.texto); o.d.bd(0.0); o.d.bd(0.0); o.d.bd3(1.0, 1.0, 1.0); o.d.bd(0.0)
                    o.d.bs(5); o.d.bs(1); o.d.bd(1.0)
                    o.d.bd(Math.hypot(e.x14 - e.x13, e.y14 - e.y13))
                    o.d.rd2(0.0, 0.0)
                    o.d.bd3(e.x13, e.y13, 0.0); o.d.bd3(e.x14, e.y14, 0.0); o.d.bd3(e.dx, e.dy, 0.0); o.d.bd(0.0)
                    o.hs.h(5, H_DIMSTYLE); o.hs.h(5, b.bh)
                    pon(o)
                }
            }
        }
        for (b in bloques) {
            cabeceraBloque(b.bh, b.b.nombre, true, b.ini, b.ents.firstOrNull() ?: 0, b.ents.lastOrNull() ?: 0, b.fin, 0)
            inicioFin(b.ini, b.fin, 0, b.bh, b.b.nombre)
            for ((i, e) in b.b.ents.withIndex()) escribirEnt(e, b.ents[i], 0, b.bh, b.ents.getOrElse(i - 1) { 0 }, b.ents.getOrElse(i + 1) { 0 })
        }
        for ((i, e) in c.ents.withIndex()) escribirEnt(e, entsMs[i], 2, H_MS, entsMs.getOrElse(i - 1) { 0 }, entsMs.getOrElse(i + 1) { 0 })

        // ---- variables de encabezado ----
        val dia = Math.floorDiv(ahora, 86_400_000L) + 2440588
        val ms = Math.floorMod(ahora, 86_400_000L)
        val cambios = HashMap<String, Any?>()
        cambios.putAll(ACOTADO)
        cambios["DIMPOST"] = ""; cambios["DIMAPOST"] = ""
        val refs = mapOf(
            "HANDSEED" to RefDwg(0, semilla), "CLAYER" to RefDwg(5, H_CAPA0), "TEXTSTYLE" to RefDwg(5, H_STANDARD), "CELTYPE" to RefDwg(5, H_BYLAYER),
            "DIMSTYLE" to RefDwg(5, H_DIMSTYLE), "CMLSTYLE" to RefDwg(5, H_MLINE), "DIMTXSTY" to RefDwg(5, H_STANDARD),
            "BLOCK_CONTROL_OBJECT" to RefDwg(3, H_BLOCK_CONTROL), "LAYER_CONTROL_OBJECT" to RefDwg(3, H_LAYER_CONTROL),
            "STYLE_CONTROL_OBJECT" to RefDwg(3, H_STYLE_CONTROL), "LINETYPE_CONTROL_OBJECT" to RefDwg(3, H_LTYPE_CONTROL),
            "VIEW_CONTROL_OBJECT" to RefDwg(3, H_VIEW_CONTROL), "UCS_CONTROL_OBJECT" to RefDwg(3, H_UCS_CONTROL),
            "VPORT_CONTROL_OBJECT" to RefDwg(3, H_VPORT_CONTROL), "APPID_CONTROL_OBJECT" to RefDwg(3, H_APPID_CONTROL),
            "DIMSTYLE_CONTROL_OBJECT" to RefDwg(3, H_DIMSTYLE_CONTROL), "VIEWPORT_ENTITY_HEADER_CONTROL_OBJECT" to RefDwg(3, H_VX_CONTROL),
            "ACAD_GROUP_DICTIONARY" to RefDwg(5, H_GRUPOS), "ACAD_MLINESTYLE_DICTIONARY" to RefDwg(5, H_MLINE_DIC),
            "ROOT_DICTIONARY" to RefDwg(3, H_RAIZ), "LAYOUTS_DICTIONARY" to RefDwg(5, H_LAYOUT_DIC),
            "PLOTSETTINGS_DICTIONARY" to RefDwg(5, H_PLOTSET_DIC), "PLOTSTYLES_DICTIONARY" to RefDwg(5, H_ESTILOS_TRAZADO),
            "PAPER_SPACE_BLOCK_RECORD" to RefDwg(5, H_PS), "MODEL_SPACE_BLOCK_RECORD" to RefDwg(5, H_MS),
            "BYLAYER_LTYPE" to RefDwg(5, H_BYLAYER), "BYBLOCK_LTYPE" to RefDwg(5, H_BYBLOCK), "CONTINUOUS_LTYPE" to RefDwg(5, H_CONTINUOUS),
        )
        cambios.putAll(refs)
        cambios["EXTMIN"] = doubleArrayOf(x0, y0, 0.0); cambios["EXTMAX"] = doubleArrayOf(x1, y1, 0.0)
        cambios["LIMMIN"] = doubleArrayOf(x0, y0); cambios["LIMMAX"] = doubleArrayOf(x1, y1)
        cambios["INSUNITS"] = 6 // metros
        cambios["TEXTSIZE"] = 0.1
        cambios["TDCREATE"] = dia; cambios["TDCREATE#2"] = ms; cambios["TDUPDATE"] = dia; cambios["TDUPDATE#2"] = ms
        cambios["TDINDWG"] = 0; cambios["TDINDWG#2"] = 0; cambios["TDUSRTIMER"] = 0; cambios["TDUSRTIMER#2"] = 0
        cambios["VERSIONGUID"] = "{" + guid.toString().uppercase() + "}"
        val vars = BitsOut()
        var cepsn = 0
        for (v in VariablesDwg.R2000) {
            if (v.nombre == "CPSNID") { if (cepsn == 3) escribirValor(vars, "H", RefDwg(5, 0)); continue }
            val valor = if (cambios.containsKey(v.nombre)) cambios[v.nombre] else v.valor
            if (v.tipo == "H" && valor is RefDwg && !cambios.containsKey(v.nombre)) escribirValor(vars, "H", RefDwg(valor.code, 0))
            else escribirValor(vars, v.tipo, valor)
            if (v.nombre == "CEPSNTYPE") cepsn = (valor as Number).toInt()
        }

        // ---- clases ----
        val clases = BitsOut()
        for ((num, cpp, dxfNombre) in listOf(Triple(T_DICTIONARYWDFLT, "AcDbDictionaryWithDefault", "ACDBDICTIONARYWDFLT"),
            Triple(T_PLACEHOLDER, "AcDbPlaceHolder", "ACDBPLACEHOLDER"), Triple(T_LAYOUT, "AcDbLayout", "LAYOUT"))) {
            clases.bs(num); clases.bs(0); clases.t("ObjectDBX Classes"); clases.t(cpp); clases.t(dxfNombre); clases.b(0); clases.bs(0x1F3)
        }

        // ---- armado del archivo ----
        val out = ByteArrayOutputStream()
        val tamCabecera = 25 + 6 * 9 + 2 + 16
        out.write(ByteArray(tamCabecera))
        // encabezado auxiliar (sección 5), como lo guarda AutoCAD
        val dirAux = out.size()
        run {
            val a = ByteArrayOutputStream()
            a.write(0xFF); a.write(0x77); a.write(0x01)
            a.rs(0x19); a.rs(0); a.rl(1); a.rl(0xFFFFFFFFL); a.rs(1); a.rs(0); a.rl(0)
            a.rs(0x16); a.rs(0x2E); a.rs(0x16); a.rs(0x2E)
            for (x in intArrayOf(4, 0x565, 5, 0x893, 0, 1)) a.rs(x)
            repeat(5) { a.rl(0) }
            a.rl(dia); a.rl(ms); a.rl(dia); a.rl(ms)
            a.rl(semilla); a.rl(0); a.rs(0); a.rs(1); a.rl(0); a.rl(1); a.rl(0); a.rl(0); a.rl(0); a.rl(0); a.rl(1); a.rl(0)
            out.write(a.toByteArray())
        }
        val tamAux = out.size() - dirAux
        check(tamAux == 123)
        // miniatura vacía
        val dirMini = out.size()
        out.write(CENT_MINI_INI); out.rl(1); out.write(0); out.write(CENT_MINI_FIN)
        // secciones con centinelas
        fun seccion(ini: ByteArray, fin: ByteArray, datos: BitsOut): Pair<Int, Int> {
            val dir = out.size()
            val bytes = datos.bytes()
            val s = ByteArrayOutputStream(); s.rl(bytes.size.toLong()); s.write(bytes)
            val cuerpo = s.toByteArray()
            val cr = crc(cuerpo, 0, cuerpo.size, 0xC0C1)
            out.write(ini); out.write(cuerpo); out.rs(cr); out.write(fin)
            return dir to (out.size() - dir)
        }
        val secVars = seccion(CENT_VARS_INI, CENT_VARS_FIN, vars)
        val secClases = seccion(CENT_CLASES_INI, CENT_CLASES_FIN, clases)
        out.rl(0x0DCA)
        val dirs = java.util.TreeMap<Long, Int>()
        for ((h, bytes) in objs.toSortedMap()) { dirs[h] = out.size(); out.write(bytes) }
        // mapa de objetos
        val dirMapa = out.size()
        run {
            val pares = dirs.entries.toList()
            var i = 0
            while (true) {
                val blq = ByteArrayOutputStream()
                var hAnt = 0L; var dAnt = 0L
                while (i < pares.size && blq.size() < 2030) {
                    mcSinSigno(blq, pares[i].key - hAnt); mcConSigno(blq, pares[i].value.toLong() - dAnt)
                    hAnt = pares[i].key; dAnt = pares[i].value.toLong(); i++
                }
                val tam = blq.size() + 2
                val b = byteArrayOf((tam ushr 8).toByte(), tam.toByte()) + blq.toByteArray()
                val cr = crc(b, 0, b.size, 0xC0C1)
                out.write(b); out.write(cr ushr 8); out.write(cr and 0xFF)
                if (tam == 2) break
            }
        }
        val tamMapa = out.size() - dirMapa
        // segundo encabezado
        val dirSegundo = out.size()
        val secciones = listOf(Triple(0, secVars.first, secVars.second), Triple(1, secClases.first, secClases.second),
            Triple(2, dirMapa, tamMapa), Triple(3, 0, 0), Triple(4, 0, 0), Triple(5, dirAux, tamAux))
        run {
            out.write(CENT_2DO_INI)
            val s = BitsOut()
            s.rl(0); s.bl(dirSegundo.toLong())
            for (ch in "AC1015") s.rc(ch.code); repeat(5) { s.rc(0) }
            s.rc(0x0F); s.rc(1); s.bs(0x19); s.rs(30); s.bs(6)
            for ((num, dir, tam) in secciones) { s.rc(num); s.bl(dir.toLong()); s.bl(tam.toLong()) }
            val hs = listOf(semilla, H_BLOCK_CONTROL, H_LAYER_CONTROL, H_STYLE_CONTROL, H_LTYPE_CONTROL, H_VIEW_CONTROL, H_UCS_CONTROL,
                H_VPORT_CONTROL, H_APPID_CONTROL, H_DIMSTYLE_CONTROL, H_VX_CONTROL, H_RAIZ, H_MLINE_DIC, H_GRUPOS)
            s.bs(hs.size)
            for ((i, h) in hs.withIndex()) {
                var nb = 0; var x = h; while (x != 0L) { nb++; x = x ushr 8 }; if (nb == 0) nb = 1
                s.rc(nb); s.rc(i); for (k in nb - 1 downTo 0) s.rc((h ushr (8 * k)).toInt())
            }
            val cuerpo = s.bytes()
            val tam = cuerpo.size + 2 + 8
            for (k in 0..3) cuerpo[k] = (tam ushr (8 * k)).toByte()
            val cr = crc(cuerpo, 0, cuerpo.size, 0xC0C1)
            out.write(cuerpo); out.rs(cr)
            out.write(hexa("0BF096F6BB14B21A"))
            out.write(CENT_2DO_FIN)
        }
        // plantilla: sin descripción, unidades métricas
        val dirPlantilla = out.size()
        out.rs(0); out.rs(1)

        // encabezado del archivo
        val todo = out.toByteArray()
        val cab = ByteArrayOutputStream()
        cab.write("AC1015".toByteArray(Charsets.US_ASCII)); repeat(5) { cab.write(0) }
        cab.write(0x0F); cab.write(1); cab.rl(dirMini.toLong()); cab.write(0x19); cab.write(0); cab.rs(30); cab.rl(6)
        val locs = listOf(Triple(0, secVars.first, secVars.second), Triple(1, secClases.first, secClases.second),
            Triple(2, dirMapa, tamMapa), Triple(3, 0, 0), Triple(4, dirPlantilla, 4), Triple(5, dirAux, tamAux))
        for ((num, dir, tam) in locs) { cab.write(num); cab.rl(dir.toLong()); cab.rl(tam.toLong()) }
        val cb = cab.toByteArray()
        val cr = crc(cb, 0, cb.size, 0) xor 0x8461
        cab.rs(cr); cab.write(CENT_ARCHIVO)
        val cabBytes = cab.toByteArray()
        check(cabBytes.size == tamCabecera)
        System.arraycopy(cabBytes, 0, todo, 0, cabBytes.size)
        return todo
    }
}
