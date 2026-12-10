package trazario.app

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import java.util.concurrent.locks.LockSupport

/**
 * 2.17.1: el vigía de trabas. Rafael (2.17): con muebles, una línea iba casi un segundo atrás del lápiz y la siguiente
 * congeló la app hasta que Android la cerró, sin dejar error en el registro. El vigía es un hilo aparte que le manda un
 * «latido» a la pantalla cada 250 ms; si la pantalla no lo atiende en 600 ms, anota en el registro qué estaba haciendo
 * (la pila del hilo de la pantalla) y cuánto duró la traba. Así la próxima traba dice su causa exacta.
 *
 * Batería: solo trabaja con la hoja abierta y mientras hay uso (lápiz, dedo o teclado en los últimos 20 s); si no,
 * duerme sin gastar nada hasta el siguiente toque. Nunca toca la tinta ni el panel.
 */
object Vigia {
    @Volatile var encendido = true
    /** La hoja está en pantalla (PantallaPlano). */
    @Volatile var activo = false
        set(v) { field = v; if (v) despertar() }
    @Volatile private var usoMs = 0L
    @Volatile private var latidoMs = 0L
    @Volatile private var dormido = false
    /** Qué hace el lápiz ahora (para el registro). */
    @Volatile var estadoLapiz: () -> String = { "" }
    private var hilo: Thread? = null
    private val principal = Handler(Looper.getMainLooper())
    private const val CADA = 250L
    private const val TRABA = 600L
    private const val INACTIVO = 20_000L
    private var trabas = 0

    /** Hubo uso: lápiz, dedo o tecla. Barato: se llama en cada lectura del digitalizador. */
    fun uso() {
        usoMs = SystemClock.uptimeMillis()
        if (dormido) despertar()
    }

    private fun despertar() {
        if (!encendido) return
        val t = hilo
        if (t == null) { synchronized(this) { if (hilo == null) hilo = Thread({ vigilar() }, "vigia").apply { isDaemon = true; priority = Thread.MIN_PRIORITY; start() } } }
        else if (dormido) LockSupport.unpark(t)
    }

    private fun vigilar() {
        while (true) {
            val ahora = SystemClock.uptimeMillis()
            if (!encendido || !activo || ahora - usoMs > INACTIVO) { dormido = true; LockSupport.park(); dormido = false; continue }
            val enviado = SystemClock.uptimeMillis()
            principal.post { latidoMs = SystemClock.uptimeMillis() }
            try { Thread.sleep(CADA) } catch (_: InterruptedException) {}
            if (latidoMs >= enviado) continue
            // la pantalla no atendió en 250 ms: se espera hasta 600 ms y, si sigue, se anota qué hace
            var anotada = false; var muestras = 0
            while (latidoMs < enviado) {
                val dur = SystemClock.uptimeMillis() - enviado
                if (dur >= TRABA && !anotada && trabas < 30) { anotada = true; trabas++; muestras++; anotar(dur, false) }
                else if (anotada && dur >= 1500L * muestras && muestras < 4) { muestras++; anotar(dur, true) }
                try { Thread.sleep(50) } catch (_: InterruptedException) {}
            }
            if (anotada) Registro.log("[Vigía] se destrabó tras ${latidoMs - enviado} ms")
        }
    }

    private fun anotar(dur: Long, sigue: Boolean) {
        val pila = Looper.getMainLooper().thread.stackTrace
        val r = Runtime.getRuntime()
        val mem = "memoria ${(r.totalMemory() - r.freeMemory()) / 1048576} de ${r.maxMemory() / 1048576} MB"
        Registro.log("[Vigía] ${if (sigue) "sigue trabada" else "la pantalla se trabó"} $dur ms (${estadoLapiz()}; $mem) en: ${pilaCorta(pila)}")
    }

    /** Los renglones de la pila que dicen algo: los de Trazario completos y, antes del primero, los de Android que lo llaman. */
    fun pilaCorta(pila: Array<StackTraceElement>, max: Int = 16): String {
        val partes = ArrayList<String>()
        for ((i, f) in pila.withIndex()) {
            if (f.className.startsWith("android.os.Looper") || f.className.startsWith("android.app.ActivityThread")) break
            val propio = f.className.startsWith("trazario.")
            // de Android solo lo de arriba (en qué estaba esperando o dibujando); de Trazario, todo
            if (!propio && i >= 6) continue
            partes.add("${if (propio) "*" else ""}${f.className.substringAfterLast('.')}.${f.methodName}:${f.lineNumber}")
            if (partes.size >= max) break
        }
        return partes.joinToString(" ← ")
    }

    // ---------- por qué se cerró la vez anterior ----------
    /** Android 11+ guarda por qué terminó cada proceso de la app: se anota lo que no fue normal, una sola vez. */
    fun cierreAnterior(ctx: Context) {
        if (Build.VERSION.SDK_INT < 30) return
        try {
            val am = ctx.getSystemService(ActivityManager::class.java) ?: return
            val sp = ctx.getSharedPreferences("vigia", Context.MODE_PRIVATE)
            val visto = sp.getLong("cierre", 0L)
            val lista = am.getHistoricalProcessExitReasons(ctx.packageName, 0, 8).filter { it.timestamp > visto }.sortedBy { it.timestamp }
            for (i in lista) {
                val normal = i.reason == ApplicationExitInfo.REASON_USER_REQUESTED || i.reason == ApplicationExitInfo.REASON_EXIT_SELF ||
                    i.reason == ApplicationExitInfo.REASON_USER_STOPPED || i.reason == 16 /* actualización de la app */
                val f = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date(i.timestamp))
                if (normal) continue
                Registro.log("[Cierre anterior] $f: ${motivo(i.reason)} · ${i.description ?: "sin descripción"} · memoria ${i.pss / 1024} MB (pss), ${i.rss / 1024} MB (rss)")
                if (i.reason == ApplicationExitInfo.REASON_ANR) try {
                    val txt = i.traceInputStream?.bufferedReader()?.use { it.readText() } ?: ""
                    val ini = txt.indexOf("\"main\"")
                    if (ini >= 0) {
                        val lineas = txt.substring(ini).lineSequence().take(40).map { it.trim() }.filter { it.isNotEmpty() }.toList()
                        Registro.log("[Cierre anterior] la pantalla estaba en: " + lineas.drop(1).filter { it.startsWith("at ") || it.startsWith("-") }.take(24).joinToString(" ← ") { it.removePrefix("at ") })
                    }
                } catch (t: Throwable) { Registro.log("[Cierre anterior] no se pudo leer la pila: $t") }
            }
            lista.maxOfOrNull { it.timestamp }?.let { sp.edit().putLong("cierre", it).apply() }
        } catch (t: Throwable) { Registro.log("[Cierre anterior] no se pudo consultar: $t") }
    }

    private fun motivo(r: Int) = when (r) {
        ApplicationExitInfo.REASON_ANR -> "Android la cerró porque la pantalla no respondía (ANR)"
        ApplicationExitInfo.REASON_CRASH -> "error de la app"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "error en código nativo (sistema o tinta)"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "Android la cerró por falta de memoria"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "Android la cerró por gastar demasiados recursos"
        ApplicationExitInfo.REASON_SIGNALED -> "el sistema la terminó (señal)"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "falló al arrancar"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "cambió un permiso"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "se cerró algo de lo que dependía"
        14 -> "congelada por el sistema"
        else -> "otro motivo ($r)"
    }

    // ---------- batería ----------
    private var bat0 = -1; private var cpu0 = 0L; private var t0 = 0L
    private fun bateria(ctx: Context): Int = try { (ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) } catch (_: Throwable) { -1 }

    /** La app pasó a primer plano: se apuntan la batería y el procesador gastado hasta ahora. */
    fun inicioSesion(ctx: Context) { bat0 = bateria(ctx); cpu0 = Process.getElapsedCpuTime(); t0 = SystemClock.elapsedRealtime() }

    /** Lo que gastó desde [inicioSesion]; null si fue muy corto para decir algo. */
    fun resumenSesion(ctx: Context): String? {
        if (t0 == 0L) return null
        val min = (SystemClock.elapsedRealtime() - t0) / 60000.0
        if (min < .5) return null
        val cpu = (Process.getElapsedCpuTime() - cpu0) / 1000.0; val bat = bateria(ctx)
        val pct = cpu / (min * 60) * 100
        return "${"%.0f".format(min)} min en pantalla: batería ${if (bat0 >= 0) "$bat0 %" else "—"} → ${if (bat >= 0) "$bat %" else "—"}, " +
            "procesador ${"%.0f".format(cpu)} s (${"%.1f".format(pct)} % de un núcleo)"
    }
    fun finSesion(ctx: Context) { resumenSesion(ctx)?.let { Registro.log("[Batería] $it") }; t0 = 0L }
}
