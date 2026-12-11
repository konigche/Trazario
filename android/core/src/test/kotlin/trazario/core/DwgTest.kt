package trazario.core

import kotlinx.serialization.json.jsonArray
import trazario.core.Vectores.forma
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.File
import java.util.UUID

/**
 * Escribe DWG de prueba en build/salidas/dwg para revisarlos con tools/leer_dwg.py
 * (un lector propio probado con DWG de AutoCAD) y revisa lo que se puede revisar aquí.
 */
class DwgTest {
    private val ahora = 1_765_238_400_000L // 9 dic 2025, fijo para que el archivo sea repetible
    private val guid = UUID(0x1234, 0x5678)

    private fun ejemplo(ref: String?): Plano {
        val A = Plano(rnd = mulberry32(1)); A.arrancar(1100.0, 820.0)
        if (ref != null) for (s in A.shapes) s.refs = MutableList(segN(s)) { ref }
        A.computeAtt(); return A
    }

    @Test fun escribeEjemplos() {
        val dir = File("build/salidas/dwg").apply { mkdirs() }
        fun par(nombre: String, A: Plano) {
            val dxf = buildDXF(A)
            File(dir, "$nombre.dxf").writeText(dxf, charset("windows-1252"))
            File(dir, "$nombre.dwg").writeBytes(EscritorDwg.escribir(dxf, ahora, guid))
        }
        for (ref in listOf("i", "c", "e")) par("ejemplo-$ref", ejemplo(ref))
        val casos = Vectores.casos("dxf")
        for ((n, c) in casos.withIndex()) {
            val A = Plano(); A.shapes = c["shapes"]!!.jsonArray.map(::forma).toMutableList(); A.computeAtt()
            par("caso-$n", A)
        }
        par("vacio", Plano())
        // grande: muchos objetos (varios bloques del mapa, handles de 2 bytes) y una polilínea de más de 32 KB
        val sb = StringBuilder()
        fun g(vararg kv: Any) { var k = 0; while (k < kv.size) { sb.append(kv[k]).append("\r\n").append(kv[k + 1]).append("\r\n"); k += 2 } }
        g(0, "SECTION", 2, "TABLES", 0, "TABLE", 2, "LAYER", 70, 2, 0, "LAYER", 2, "0", 70, 0, 62, 7, 6, "CONTINUOUS",
            0, "LAYER", 2, "MUROS", 70, 0, 62, 7, 6, "CONTINUOUS", 0, "ENDTAB", 0, "ENDSEC", 0, "SECTION", 2, "ENTITIES")
        for (i in 0 until 3000) g(0, "LINE", 8, "MUROS", 62, 7, 10, Js.toFixed(i * .013, 4), 20, Js.toFixed(-i * .007, 4), 30, 0, 11, Js.toFixed(i * .013 + 1, 4), 21, "2.5000", 31, 0)
        g(0, "POLYLINE", 8, "MUROS", 62, 7, 66, 1, 70, 1, 10, 0, 20, 0, 30, 0)
        for (i in 0 until 2500) { g(0, "VERTEX", 8, "MUROS", 10, Js.toFixed(Math.cos(i * .01) * (3 + i * .001), 4), 20, Js.toFixed(Math.sin(i * .01) * 3, 4), 30, 0); if (i % 3 == 0) g(42, "0.1250") }
        g(0, "SEQEND", 8, "MUROS")
        g(0, "TEXT", 8, "MUROS", 62, 3, 10, "1.0000", 20, "1.0000", 30, 0, 40, "0.1000", 1, "Cocina ñandú – 3,50 m²", 50, "33.0000", 72, 1, 11, "1.0000", 21, "1.0000", 31, 0)
        g(0, "ENDSEC", 0, "EOF")
        File(dir, "grande.dxf").writeText(sb.toString(), charset("windows-1252"))
        File(dir, "grande.dwg").writeBytes(EscritorDwg.escribir(sb.toString(), ahora, guid))
    }

    @Test fun repetible() {
        val a = EscritorDwg.escribir(buildDXF(ejemplo(null)), ahora, guid)
        val b = EscritorDwg.escribir(buildDXF(ejemplo(null)), ahora, guid)
        assertArrayEquals(a, b)
    }

    @Test fun leeTodoElDxf() {
        val dxf = buildDXF(ejemplo(null))
        val c = EscritorDwg.leerDxf(dxf)
        val l = dxf.split("\r\n")
        fun cuenta(t: String) = (0 until l.size - 1 step 2).count { l[it] == "0" && l[it + 1] == t }
        assertEquals(cuenta("POLYLINE"), (c.ents + c.bloques.flatMap { it.ents }).count { it is EscritorDwg.Poli })
        assertEquals(cuenta("LINE"), (c.ents + c.bloques.flatMap { it.ents }).count { it is EscritorDwg.Linea })
        assertEquals(cuenta("TEXT"), (c.ents + c.bloques.flatMap { it.ents }).count { it is EscritorDwg.Texto })
        assertEquals(cuenta("DIMENSION"), c.ents.count { it is EscritorDwg.Cota })
        assertEquals(cuenta("BLOCK"), c.bloques.size)
        assertEquals(listOf("0", "MUROS", "EJES", "LINEAS", "COTAS", "PUERTAS", "VENTANAS", "LOCALES", "NOTAS", "SIMBOLOS", "NIVELES", "MOBILIARIO", "CLOSET", "VEGETACION", "ALZADO", "TERRENO", "CORTES", "ESCALERAS"), c.capas.map { it.first })
    }

    @Test fun bits() {
        val b = BitsOut()
        b.bs(0); b.bs(256); b.bs(7); b.bs(1000); b.bd(0.0); b.bd(1.0); b.h(5, 0x1F); b.h(0, 0)
        // 10 11 01 00000111 00 11101000 00000011 10 01 0101 0001 00011111 0000 0000
        val esperado = "10" + "11" + "01" + "00000111" + "00" + "11101000" + "00000011" + "10" + "01" + "0101" + "0001" + "00011111" + "0000" + "0000"
        val real = (0 until b.n).joinToString("") { i -> ((b.bytes()[i ushr 3].toInt() ushr (7 - (i and 7))) and 1).toString() }
        assertEquals(esperado, real)
    }
}
