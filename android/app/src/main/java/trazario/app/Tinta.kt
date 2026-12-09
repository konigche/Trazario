package trazario.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import java.io.File
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Registro a archivo (en la Viwoods no hay logcat). Ajustes → Compartir registro. */
object Registro {
    private var archivo: File? = null
    private val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    fun iniciar(ctx: Context) {
        val dir = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        archivo = File(dir, "registro.txt").also { f -> if (f.length() > 512 * 1024) f.renameTo(File(dir, "registro-anterior.txt")) }
    }
    /** Escribe en un hilo aparte: el disco nunca frena el lápiz ni la aparición del muro al soltar. */
    private val escritor = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "registro").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
    fun log(m: String) {
        val f = archivo ?: return; val cuando = System.currentTimeMillis()
        try { escritor.execute { try { f.appendText("${fmt.format(Date(cuando))}  $m\n") } catch (_: Exception) {} } } catch (_: Exception) {}
    }
    fun archivo(): File? = archivo

    /** Los cierres de la app quedan en el registro (sin adb ni logcat en la Viwoods, es la única pista). */
    fun vigilarCierres() {
        val previo = Thread.getDefaultUncaughtExceptionHandler()
        if (previo is Vigia) return
        Thread.setDefaultUncaughtExceptionHandler(Vigia(previo))
    }
    private class Vigia(val previo: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(t: Thread, e: Throwable) {
            try { archivo?.appendText("${fmt.format(Date())}  CIERRE en ${t.name}: ${android.util.Log.getStackTraceString(e).take(4000)}\n") } catch (_: Throwable) {}
            previo?.uncaughtException(t, e)
        }
    }
}

/**
 * Puente propio, por reflexión, a la clase oculta android.os.enote.ENoteSetting de Viwoods (HANDOFF §9, plan §4.2).
 * No incluye código de Viwoods ni del SDK no oficial: solo llama por nombre a lo que el sistema ya trae.
 * Todo falla en silencio: si algo no existe, la app sigue con la entrada normal de Android.
 */
class EnoteViwoods {
    fun interface Receptor {
        /** x, y en píxeles de pantalla; presión 0–1024; acción de MotionEvent (7 = HOVER_MOVE con presión es trazo). */
        fun alEntrar(x: Int, y: Int, presion: Int, inclinacion: Float, herramienta: Int, accion: Int, botonAccion: Int, botones: Int)
    }

    private var clase: Class<*>? = null
    private var oyenteClase: Class<*>? = null
    private var ajuste: Any? = null
    private var oyente: Any? = null

    companion object {
        private val CLASES = listOf("android.os.enote.ENoteSetting", "android.p000os.enote.ENoteSetting", "android.p001os.enote.ENoteSetting", "android.p002os.enote.ENoteSetting")
    }

    fun disponible(): Boolean {
        if (ajuste != null) return true
        for (n in CLASES) {
            try {
                val c = Class.forName(n); val inst = c.getMethod("getInstance").invoke(null)
                val o = Class.forName(n.substring(0, n.lastIndexOf('.') + 1) + "ENoteWritingInputListener")
                clase = c; oyenteClase = o; ajuste = inst; Registro.log("ENote: $n"); return true
            } catch (_: Throwable) { }
        }
        return false
    }

    private fun metodo(nombre: String, args: Array<out Any?>): Method {
        val c = clase ?: throw NoSuchMethodException(nombre)
        for (m in c.methods) {
            if (m.name != nombre || m.parameterTypes.size != args.size) continue
            if (m.parameterTypes.indices.all { coincide(m.parameterTypes[it], args[it]) }) return m
        }
        throw NoSuchMethodException(nombre)
    }

    private fun coincide(t: Class<*>, v: Any?): Boolean = when {
        v == null -> !t.isPrimitive
        !t.isPrimitive -> t.isInstance(v)
        else -> (t == java.lang.Boolean.TYPE && v is Boolean) || (t == Integer.TYPE && v is Int) || (t == java.lang.Long.TYPE && v is Long) ||
            (t == java.lang.Float.TYPE && v is Float) || (t == java.lang.Double.TYPE && v is Double)
    }

    private fun llamar(nombre: String, vararg args: Any?): Boolean = try {
        val m = metodo(nombre, args); m.isAccessible = true; m.invoke(ajuste, *args); true
    } catch (t: Throwable) { Registro.log("ENote $nombre falló: $t"); false }

    fun escuchar(r: Receptor?): Boolean {
        val oc = oyenteClase ?: return false
        return try {
            oyente = if (r == null) null else Proxy.newProxyInstance(oc.classLoader, arrayOf(oc), InvocationHandler { _, m, a ->
                if (m.name == "onInput" && a != null && a.size == 8) {
                    fun i(k: Int) = (a[k] as? Number)?.toInt() ?: 0
                    r.alEntrar(i(0), i(1), i(2), (a[3] as? Number)?.toFloat() ?: 0f, i(4), i(5), i(6), i(7))
                }
                when (m.name) { "hashCode" -> System.identityHashCode(r); "equals" -> false; "toString" -> "TrazarioENote"; else -> null }
            })
            val m = metodo("setWritingInputlistener", arrayOf(oyente)); m.isAccessible = true; m.invoke(ajuste, oyente); true
        } catch (t: Throwable) { Registro.log("ENote setWritingInputlistener falló: $t"); false }
    }

    fun configurar(b: Bitmap, orientacion: Int, x: Int, y: Int): Boolean {
        fallasPintar = 0
        var ok = llamar("setWritingJavaBitmap", b, orientacion, x, y)
        ok = llamar("setWritingJavaBackgroundBitmap", b, orientacion, x, y) && ok
        llamar("setWritingInputJumpPointCount", 1); llamar("setRenderWritingDelayCount", 0)
        return ok
    }
    fun configurarEscritura(b: Bitmap, orientacion: Int, x: Int, y: Int) = llamar("setWritingJavaBitmap", b, orientacion, x, y)
    fun habilitar(si: Boolean) = llamar("setWritingEnabled", si)
    fun inicioEscritura(): Boolean { val ok = llamar("onWritingStart"); llamar("setWritingEnabled", true); return ok }
    fun finEscritura() = llamar("onWritingEnd")
    /** renderWriting. Cuenta las fallas seguidas para la recuperación (mejora 9) y no llena el registro. */
    fun pintar(r: Rect): Boolean {
        val ok = try { val m = metodo("renderWriting", arrayOf(r)); m.isAccessible = true; m.invoke(ajuste, r); true }
            catch (t: Throwable) { if (fallasPintar < 5 || fallasPintar % 200 == 0) Registro.log("[M9] ENote renderWriting falló (${fallasPintar + 1} seguidas): $t"); false }
        fallasPintar = if (ok) 0 else fallasPintar + 1
        return ok
    }
    /** renderWriting que fallaron seguidos (0 = el último funcionó). */
    @Volatile var fallasPintar = 0; private set
    fun modo(m: Int) = llamar("setPictureMode", m)
    /** M17: los métodos de ENoteSetting que hablan de modo, refresco o región, para el registro (investigación). */
    fun metodos(): String = try {
        (clase?.methods ?: emptyArray()).map { it.name }.distinct().filter { n -> listOf("Mode", "Refresh", "Region", "Rect", "AutoDraw", "Epd", "Waveform", "Update").any { n.contains(it, true) } }.sorted().joinToString(",")
    } catch (t: Throwable) { "—" }

    /**
     * Mejora 2: modo de refresco solo para esta app (setAppModeAbility + setAppMode, sin permisos; probado por tkreek
     * en la AiPaper 3.15.15). No cambia el modo de las demás apps aunque Trazario se cierre a la mala.
     */
    fun habilitarModoApp(pkg: String) = llamar("setAppModeAbility", pkg, 1)
    fun modoApp(pkg: String, m: Int) = llamar("setAppMode", pkg, m)
    /** Lee un valor sin argumentos (versiones del firmware, modo real del panel) para el registro. */
    fun leer(nombre: String): String = try { val m = metodo(nombre, arrayOf()); m.isAccessible = true; m.invoke(ajuste)?.toString() ?: "null" } catch (t: Throwable) { "—" }
    fun liberar() {
        if (ajuste == null) return
        escuchar(null); llamar("setWritingEnabled", false); llamar("onWritingEnd")
        llamar("releaseWritingJavaBitmap"); llamar("releaseWritingJavaBackgroundBitmap")
    }
}

/** Filtro de picos de ForestNote: un salto > 72 px se retiene y se descarta si el siguiente punto vuelve a < 24 px. */
class FiltroPicos {
    private var ultimo: FloatArray? = null
    private var retenido: FloatArray? = null
    fun reiniciar(x: Float, y: Float) { ultimo = floatArrayOf(x, y); retenido = null }
    /** Devuelve los puntos aceptados (0, 1 o 2). */
    fun pasar(x: Float, y: Float): List<FloatArray> {
        val u = ultimo ?: return listOf(floatArrayOf(x, y)).also { ultimo = floatArrayOf(x, y) }
        val r = retenido
        if (r != null) {
            retenido = null
            return if (Math.hypot((x - u[0]).toDouble(), (y - u[1]).toDouble()) < 24) { Registro.log("Pico descartado (${r[0]},${r[1]})"); ultimo = floatArrayOf(x, y); listOf(floatArrayOf(x, y)) }
            else { ultimo = floatArrayOf(x, y); listOf(r, floatArrayOf(x, y)) }
        }
        if (Math.hypot((x - u[0]).toDouble(), (y - u[1]).toDouble()) > 72) { retenido = floatArrayOf(x, y); return emptyList() }
        ultimo = floatArrayOf(x, y); return listOf(floatArrayOf(x, y))
    }
    /** Al levantar: lo retenido se acepta. */
    fun soltar(): List<FloatArray> { val r = retenido; retenido = null; return if (r != null) listOf(r) else emptyList() }
}

internal fun ahoraMs() = SystemClock.uptimeMillis()
