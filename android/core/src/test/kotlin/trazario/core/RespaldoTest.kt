package trazario.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Respaldo incremental: solo sube lo que cambió, cada foto una vez, y borra lo suyo que ya no existe. */
class RespaldoTest {
    private val destino = "content://com.google.android.apps.docs.storage/tree/abc"
    private val fmts = listOf("dxf", "pdf")
    private val exp = Respaldo.Exportador { pl, _, hoja, f -> "$f:$hoja:${pl.shapes.size}".toByteArray() }

    private fun conTrazo(L: Libretas, lid: String, hid: String) {
        val h = L.cargarHoja(lid, hid); val p = Plano(); p.sample(); h.shapes = p.shapes; h.nextId = p.nextId; L.guardarHoja(lid, h)
    }

    /** Escribe todo el plan, como lo haría la app. */
    private fun cumplir(R: Respaldo, p: Respaldo.Plan, destino: MutableMap<String, ByteArray>) {
        for (a in p.escribir) destino["${p.carpeta}/${a.ruta}"] = a.datos()
        for (b in p.borrar) destino.remove("${p.carpeta}/$b")
        R.anotar(p, this.destino, p.escribir, p.borrar)
    }

    @Test fun incremental() {
        val raiz = Files.createTempDirectory("respaldo").toFile()
        var t = 1_000_000L
        val L = Libretas(raiz) { t++ }
        val l = L.crearLibreta("Casa Pérez: obra/1")
        val h1 = l.hojas[0].id
        conTrazo(L, l.id, h1)
        val h2 = L.crearHoja(l.id, "Planta baja").id   // mismo nombre que la primera, vacía
        L.fotos(l.id).mkdirs(); File(L.fotos(l.id), "foto-a.jpg").writeBytes(ByteArray(10) { 1 })
        val R = Respaldo(L)
        val nube = LinkedHashMap<String, ByteArray>()

        val p1 = R.plan(l.id, destino, fmts, "11", exp)!!
        assertEquals("Casa Pérez- obra-1", p1.carpeta)
        // libreta.json, 2 hojas JSON, DXF y PDF solo de la hoja con trazos, y la foto
        assertEquals(setOf("datos/libreta.json", "datos/hoja-$h1.json", "datos/hoja-$h2.json", "Planta baja.dxf", "Planta baja.pdf", "datos/fotos/foto-a.jpg"),
            p1.escribir.map { it.ruta }.toSet())
        cumplir(R, p1, nube)
        assertTrue(R.plan(l.id, destino, fmts, "11", exp)!!.vacio, "sin cambios no se sube nada")

        // la segunda hoja recibe trazos: se suben su JSON y sus exportaciones, con nombre único
        Thread.sleep(5); conTrazo(L, l.id, h2)
        val p2 = R.plan(l.id, destino, fmts, "11", exp)!!
        assertEquals(setOf("datos/hoja-$h2.json", "Planta baja 2.dxf", "Planta baja 2.pdf"), p2.escribir.map { it.ruta }.toSet())
        cumplir(R, p2, nube)

        // nueva versión de la app: se vuelven a exportar los planos, pero no los datos ni las fotos
        val p3 = R.plan(l.id, destino, fmts, "12", exp)!!
        assertEquals(4, p3.escribir.size); assertTrue(p3.escribir.all { it.carpeta.isEmpty() })
        cumplir(R, p3, nube)

        // renombrar la segunda hoja: se escribe el nuevo nombre y se borra el viejo
        Thread.sleep(5); L.renombrarHoja(l.id, h2, "Azotea")
        val p4 = R.plan(l.id, destino, fmts, "12", exp)!!
        assertEquals(listOf("Planta baja 2.dxf", "Planta baja 2.pdf"), p4.borrar)
        cumplir(R, p4, nube)
        assertTrue("Casa Pérez- obra-1/Azotea.dxf" in nube && "Casa Pérez- obra-1/Planta baja 2.dxf" !in nube)

        // otra carpeta de destino: se escribe todo de nuevo
        assertEquals(p1.total + 2, R.plan(l.id, "content://otro/tree/x", fmts, "12", exp)!!.escribir.size)
        // una falla deja pendiente solo lo que no llegó
        Thread.sleep(5); conTrazo(L, l.id, h1)
        val p5 = R.plan(l.id, destino, fmts, "12", exp)!!
        R.anotar(p5, destino, p5.escribir.filter { it.nombre.endsWith(".json") }, emptyList())
        assertEquals(setOf("Planta baja.dxf", "Planta baja.pdf"), R.plan(l.id, destino, fmts, "12", exp)!!.escribir.map { it.ruta }.toSet())
        raiz.deleteRecursively()
    }

    @Test fun libretasHomonimas() {
        val raiz = Files.createTempDirectory("respaldo2").toFile()
        var t = 5_000L
        val L = Libretas(raiz) { t += 10; t }
        val a = L.crearLibreta("Obra"); val b = L.crearLibreta("obra")
        val R = Respaldo(L)
        assertEquals("Obra", R.carpetaDe(a.id))
        assertEquals("obra (${b.id.takeLast(4)})", R.carpetaDe(b.id))
        assertEquals(listOf("A", "a 2", "B", "A 3"), Respaldo.unicos(listOf("A", "a", "B", "A")))
        raiz.deleteRecursively()
    }

    @Test fun prefsGuardanLaCarpeta() {
        val p = Prefs(respaldo = "content://x/tree/y", respaldoNombre = "Drive · Obras", respaldoAuto = false)
        val q = Formato.leerPrefs(Formato.prefsJson(p))
        assertEquals(p.respaldo, q.respaldo); assertEquals(p.respaldoNombre, q.respaldoNombre); assertEquals(false, q.respaldoAuto)
        assertEquals("", Formato.leerPrefs("""{"respaldo":"file:///sdcard"}""").respaldo)
    }
}
