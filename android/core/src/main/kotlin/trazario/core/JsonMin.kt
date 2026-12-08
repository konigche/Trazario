package trazario.core

/**
 * JSON mínimo, sin dependencias (el núcleo corre igual en Android y en la JVM de pruebas).
 * Objetos → LinkedHashMap<String, Any?>, listas → ArrayList<Any?>, números → Double.
 */
object JsonMin {
    class Error(msg: String) : Exception(msg)

    fun parse(s: String): Any? {
        val p = Lector(s); p.ws(); val v = p.valor(); p.ws()
        if (p.i != s.length) throw Error("Sobra texto en ${p.i}")
        return v
    }

    fun write(v: Any?): String = StringBuilder().also { esc(it, v) }.toString()

    private fun esc(b: StringBuilder, v: Any?) {
        when (v) {
            null -> b.append("null")
            is Boolean -> b.append(v)
            is Int -> b.append(v)
            is Long -> b.append(v)
            is Number -> { val d = v.toDouble(); if (d.isFinite()) b.append(Js.numToString(d)) else b.append("null") }
            is String -> texto(b, v)
            is Map<*, *> -> { b.append('{'); var pri = true
                for ((k, x) in v) { if (!pri) b.append(','); pri = false; texto(b, k.toString()); b.append(':'); esc(b, x) }
                b.append('}') }
            is Iterable<*> -> { b.append('['); var pri = true; for (x in v) { if (!pri) b.append(','); pri = false; esc(b, x) }; b.append(']') }
            is DoubleArray -> esc(b, v.toList())
            else -> texto(b, v.toString())
        }
    }

    private fun texto(b: StringBuilder, s: String) {
        b.append('"')
        for (c in s) when {
            c == '"' -> b.append("\\\"")
            c == '\\' -> b.append("\\\\")
            c == '\n' -> b.append("\\n")
            c == '\r' -> b.append("\\r")
            c == '\t' -> b.append("\\t")
            c < ' ' -> b.append("\\u%04x".format(c.code))
            else -> b.append(c)
        }
        b.append('"')
    }

    private class Lector(val s: String) {
        var i = 0
        fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun valor(): Any? {
            if (i >= s.length) throw Error("Fin inesperado")
            return when (val c = s[i]) {
                '{' -> objeto()
                '[' -> lista()
                '"' -> cadena()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                else -> if (c == '-' || c.isDigit()) numero() else throw Error("Carácter inesperado '$c' en $i")
            }
        }
        fun lit(t: String, v: Any?): Any? { if (!s.startsWith(t, i)) throw Error("Se esperaba $t en $i"); i += t.length; return v }
        fun numero(): Double {
            val a = i; if (s[i] == '-') i++
            while (i < s.length && (s[i].isDigit() || s[i] in ".eE+-")) i++
            return s.substring(a, i).toDoubleOrNull() ?: throw Error("Número inválido en $a")
        }
        fun cadena(): String {
            i++; val b = StringBuilder()
            while (true) {
                if (i >= s.length) throw Error("Cadena sin cerrar")
                val c = s[i++]
                when (c) {
                    '"' -> return b.toString()
                    '\\' -> { val e = s[i++]; when (e) {
                        'n' -> b.append('\n'); 'r' -> b.append('\r'); 't' -> b.append('\t'); 'b' -> b.append('\b'); 'f' -> b.append('\u000c')
                        'u' -> { b.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                        else -> b.append(e)
                    } }
                    else -> b.append(c)
                }
            }
        }
        fun lista(): ArrayList<Any?> {
            i++; val l = ArrayList<Any?>(); ws()
            if (s.getOrNull(i) == ']') { i++; return l }
            while (true) { ws(); l.add(valor()); ws(); when (s.getOrNull(i)) { ',' -> i++; ']' -> { i++; return l }; else -> throw Error("Se esperaba , o ] en $i") } }
        }
        fun objeto(): LinkedHashMap<String, Any?> {
            i++; val m = LinkedHashMap<String, Any?>(); ws()
            if (s.getOrNull(i) == '}') { i++; return m }
            while (true) {
                ws(); if (s.getOrNull(i) != '"') throw Error("Se esperaba clave en $i")
                val k = cadena(); ws(); if (s.getOrNull(i) != ':') throw Error("Se esperaba : en $i"); i++; ws()
                m[k] = valor(); ws()
                when (s.getOrNull(i)) { ',' -> i++; '}' -> { i++; return m }; else -> throw Error("Se esperaba , o } en $i") }
            }
        }
    }
}
