package trazario.app

import android.view.View
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import org.junit.Rule
import org.junit.Test
import trazario.core.Formato
import trazario.core.Libretas
import trazario.core.Plano
import trazario.core.Prefs
import trazario.core.Pt
import trazario.core.Reconocido

abstract class Base(dc: DeviceConfig) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = dc, maxPercentDifference = 100.0)

    class Stub : PantallaPlano.Acciones {
        override fun volver() {}
        override fun exportar(pl: Plano, nombre: String, formato: String, compartir: Boolean) {}
        override fun compartirRegistro() {}
        override fun prefsCambiadas(p: Prefs) {}
        override fun hayCamara() = false
        override fun pedirFoto(carpeta: java.io.File, camara: Boolean, listo: (String?) -> Unit) {}
        override fun entregar(datos: ByteArray, archivo: String, formato: String, compartir: Boolean) {}
        override fun alternarLaser() {}
        override fun laserConectado() = false
        override fun estadoLaser() = "Sin conectar"
        override fun elegirCarpetaRespaldo() {}
        override fun respaldar(lid: String, manual: Boolean) {}
        override fun irAHoja(hid: String) {}
    }

    fun pantalla(clase: String = "planta", armar: (Plano) -> Unit = { it.sample() }): PantallaPlano {
        Estilo.iniciar(paparazzi.context)
        Animar.permitidas = false   // Paparazzi no corre animaciones: sin esto los paneles salen transparentes
        val raiz = java.nio.file.Files.createTempDirectory("trz").toFile()
        val L = Libretas(raiz); val l = L.crearLibreta("Casa Pérez")
        val h = L.cargarHoja(l.id, l.hojas[0].id); h.clase = clase; h.nombre = if (clase == "planta") "Planta baja" else "Fachada principal"
        val p = Plano(); p.clase = clase; armar(p); h.shapes = p.shapes; h.nextId = p.nextId; h.elems = p.elems; L.guardarHoja(l.id, h)
        val hoja = L.cargarHoja(l.id, h.id)
        return PantallaPlano(paparazzi.context, L, L.info(l.id)!!, hoja, Prefs(), Stub())
    }
    fun campo(v: Any, n: String): Any { val f = PantallaPlano::class.java.getDeclaredField(n); f.isAccessible = true; return f.get(v) }
    fun tocar(v: PantallaPlano, n: String) { (campo(v, n) as Control).performClick() }
    /** Lo pinta una vez para que el plano se arranque (onSizeChanged) y luego aplica [luego]. */
    fun foto(nombre: String, v: PantallaPlano, luego: (PantallaPlano) -> Unit = {}) {
        paparazzi.snapshot(v, "previa-$nombre")
        luego(v); v.actualizar(); v.requestLayout()
        paparazzi.snapshot(v, nombre)
    }
    fun elegirMuro(v: PantallaPlano) { v.pl.selId = v.pl.shapes[0].id; v.pl.ui() }
    fun alzado(p: Plano) {
        p.arrancar(800.0, 1000.0, emptyList<trazario.core.Forma>() to 1)
        p.soltar(Reconocido(mutableListOf(Pt(0.0, 0.0), Pt(8.0, 0.0), Pt(8.0, -2.7), Pt(0.0, -2.7)), MutableList(4) { 0.0 }, true))
        p.soltar(Reconocido(mutableListOf(Pt(0.0, -2.7), Pt(8.0, -2.7), Pt(8.0, -5.4), Pt(0.0, -5.4)), MutableList(4) { 0.0 }, true))
        p.computeAtt()
        p.elems = mutableListOf(
            trazario.core.Elemento(1, "terreno", -2.0, 0.0, 10.0, 0.0),
            trazario.core.Elemento(2, "mueble", 2.0, -1.05, clave = "puerta_z", ancho = .9, fondo = 2.1),
            trazario.core.Elemento(3, "mueble", 5.5, -1.5, clave = "ventana_z", ancho = 1.2, fondo = 1.2),
            trazario.core.Elemento(4, "mueble", 4.0, -4.2, clave = "ventana_corr_z", ancho = 1.8, fondo = 1.2),
            trazario.core.Elemento(5, "mueble", 3.5, -.85, clave = "persona_z", ancho = .5, fondo = 1.7),
            trazario.core.Elemento(6, "mueble", 9.5, -2.5, clave = "arbol_z", ancho = 4.0, fondo = 5.0),
            trazario.core.Elemento(7, "nivelz", 8.6, -2.7), trazario.core.Elemento(8, "nivelz", 8.6, -5.4), trazario.core.Elemento(9, "nivelz", 8.6, 0.0))
    }
}

class Tableta : Base(DeviceConfig(screenHeight = 2560, screenWidth = 1920, xdpi = 300, ydpi = 300, orientation = com.android.resources.ScreenOrientation.PORTRAIT, density = Density.XHIGH, softButtons = false)) {
    @Test fun t1_inicio() = foto("t1-inicio", pantalla())
    @Test fun t2_muro() = foto("t2-muro", pantalla()) { elegirMuro(it) }
    @Test fun t3_menu() = foto("t3-menu", pantalla()) { tocar(it, "bMenu") }
    @Test fun t4_biblioteca() = foto("t4-biblioteca", pantalla()) { PanelBiblioteca.pestanaPlanta = "muebles"; tocar(it, "bBiblioteca") }
    @Test fun t5_vegetacion() = foto("t5-vegetacion", pantalla()) { PanelBiblioteca.pestanaPlanta = "vegetacion"; tocar(it, "bBiblioteca") }
    @Test fun t6_alzado() = foto("t6-alzado", pantalla("alzado") { alzado(it) }) { it.pl.fit(); PanelBiblioteca.pestanaAlzado = "fachada"; tocar(it, "bBiblioteca") }
    @Test fun t7_ajustes() = foto("t7-ajustes", pantalla()) { tocar(it, "bMenu"); val m = campo(it, "popover"); it.pl.popVisible = true }
    @Test fun t9_buscar() = foto("t9-buscar", pantalla()) { tocar(it, "bBuscar") }
    @Test fun t10_vista() = foto("t10-vista", pantalla()) { tocar(it, "bVista") }
    @Test fun t11_exportar() = foto("t11-exportar", pantalla()) { tocar(it, "bExportar") }
    @Test fun t12_hoja() = foto("t12-hoja", pantalla()) { tocar(it, "tituloHoja") }
    @Suppress("UNCHECKED_CAST")
    @Test fun t13_grosor() = foto("t13-grosor", pantalla()) { (campo(it, "herramientas") as List<Pair<String, Control>>)[0].second.performClick() }
    @Test fun t14_tinta() { val v = pantalla(); Estilo.tintaElectronica = true; try { foto("t14-tinta", v) { elegirMuro(it) } } finally { Estilo.tintaElectronica = false } }
    @Test fun t15_medicion() {
        val v = pantalla(); paparazzi.snapshot(v, "previa-t15")
        val m = PanelMedicion(paparazzi.context, {}, {}, {})
        m.resultado("Prueba de rendimiento · Trazario 2.13.1 · 1920×2500 px · 8 núcleos · 14 trazos, 6 elementos · tinta rápida de Viwoods\n" +
            "1) Pintar el plano completo (pasa al tocar, al soltar sin zonas y en CADA cuadro al arrastrar):\n   con blanco y negro 118.4 ms (máx 160.2) · sin tramar 31.0 ms\n   → arrastrar hoy da unos 8 cuadros por segundo\n" +
            "2) Tramar la pantalla completa: 1 núcleo 92.3 ms · 8 núcleos 21.7 ms (4.3 veces más rápido) · ahora se usa: todos\n" +
            "3) Teoría R6, avisar a Android: toda la vista → dibujo 2.1 ms, entrega 6.3 ms, total 14.8 ms (8 cuadros)\n   solo un rectángulo de 300×300 px → dibujo 0.9 ms, entrega 2.0 ms, total 7.7 ms (8 cuadros)\n   → SÍ ayuda: el rectángulo tarda 48 % menos\n" +
            "4) Capa rápida: 24×24 px 0.4 ms · 300×300 px 1.8 ms · franja 24 px × todo el alto 6.2 ms\n5) Uso real desde que abriste la app:\n  Toques (elegir, cotas…), al soltar: mediana 52 ms, 9 de cada 10 bajo 70 ms, máx 95 ms (23)\n")
        v.addView(m); v.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2560, View.MeasureSpec.EXACTLY))
        m.measure(View.MeasureSpec.makeMeasureSpec(1920 - 64, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1075, View.MeasureSpec.EXACTLY)); m.layout(32, 32, 32 + 1856, 32 + 1075)
        paparazzi.snapshot(v, "t15-medicion")
    }
    @Suppress("UNCHECKED_CAST")
    @Test fun t16_goma() = foto("t16-goma", pantalla()) { val g = (campo(it, "herramientas") as List<Pair<String, Control>>)[2].second; g.performClick(); g.performClick() }
    @Test fun t17_ajustesDibujo() = foto("t17-ajustes-dibujo", pantalla()) { tocar(it, "bMenu"); (campo(it, "popover") as PanelAjustes).mostrar("dibujo") }
    @Test fun t18_ajustesLapiz() = foto("t18-ajustes-lapiz", pantalla()) { tocar(it, "bMenu"); (campo(it, "popover") as PanelAjustes).mostrar("lapiz") }
    @Test fun t19_ajustesTinta() = foto("t19-ajustes-tinta", pantalla()) { tocar(it, "bMenu"); (campo(it, "popover") as PanelAjustes).mostrar("tinta") }
    @Test fun t20_vanos() = foto("t20-vanos", pantalla()) { PanelBiblioteca.pestanaPlanta = "vanos"; tocar(it, "bBiblioteca") }
    @Test fun t21_libre() = foto("t21-libre", pantalla { p -> p.sample()
        val r = Reconocido((0..60).map { i -> Pt(1.0 + i * .08, 5.6 + .35 * Math.sin(i / 7.0)) }.toMutableList(), MutableList(60) { 0.0 }, false).also { it.libre = true }
        p.curTh = 0.0; p.soltar(r) }) { it.pl.fit(); val s = it.pl.shapes.last(); val q = it.pl.toS(s.pts[30]); it.pl.down(1, q.x, q.y, "touch"); it.pl.up(1) }
    @Test fun t22_vanoElegido() = foto("t22-vano", pantalla { p -> p.sample(); p.shapes[0].vanos.add(trazario.core.Vano(0, 3.0, .9, "puerta")); p.computeAtt() }) {
        it.pl.fit(); it.pl.render(); val t = it.pl.tramos.first { x -> x.campo == "pos" }; it.pl.abrirTramo(t) }
    @Test fun t23_siguiente() = foto("t23-siguiente", pantalla()) { it.pl.openPad(it.pl.shapes[0].id, 0); it.pl.ui() }
    @Test fun t24_contexto() = foto("t24-contexto", pantalla()) { val s = it.pl.shapes[0]; val a = s.pts[0]; val b = s.pts[1]
        val q = it.pl.toS(Pt((a.x + b.x) / 2, (a.y + b.y) / 2)); (campo(it, "plano") as PlanoView).alMantener!!(q.x, q.y) }
    @Test fun t25_cuantificar() = foto("t25-cuantificar", pantalla()) { val m = PantallaPlano::class.java.getDeclaredMethod("alternarPopover", String::class.java); m.isAccessible = true; m.invoke(it, "cuantificar") }
    @Test fun t26_plantaNueva() = foto("t26-planta-nueva", pantalla()) { tocar(it, "tituloHoja"); val h = campo(it, "popover")
        val m = h.javaClass.declaredMethods.first { m -> m.name.startsWith("elegir") }; m.isAccessible = true
        m.invoke(h, "Agregar planta", PanelHojas.PLANTAS, setOf("Planta baja"), "planta") }
    @Test fun t27_porMedidas() = foto("t27-por-medidas", pantalla()) { PanelBiblioteca.pestanaPlanta = "anotar"; tocar(it, "bBiblioteca") }
    @Test fun t28_dibujarCorte() = foto("t28-dibujar-corte", pantalla { p -> p.sample(); p.elems.add(trazario.core.Elemento(77, "corte", 2.0, -1.0, 2.0, 6.0, texto = "A")) }) { val q = it.pl.toS(trazario.core.Pt(2.0, -.9)); it.pl.elegirEn(q.x, q.y) }
    @Test fun t29_cortesHojas() = foto("t29-cortes-hojas", pantalla { p -> p.sample(); p.elems.add(trazario.core.Elemento(77, "corte", 2.0, -1.0, 2.0, 6.0, texto = "A")) }) { tocar(it, "tituloHoja"); val h = campo(it, "popover")
        val m = h.javaClass.declaredMethods.first { m -> m.name.startsWith("elegirCorte") }; m.isAccessible = true; m.invoke(h, setOf("Planta baja")) }
    @Test fun t30_alzadoNuevo() = foto("t30-alzado-nuevo", pantalla()) { tocar(it, "tituloHoja"); val h = campo(it, "popover")
        val m = h.javaClass.declaredMethods.first { m -> m.name.startsWith("elegir") && !m.name.startsWith("elegirCorte") }; m.isAccessible = true
        m.invoke(h, "Agregar alzado", PanelHojas.ALZADOS, setOf("Planta baja"), "alzado") }
    // 2.18: convertir, mover y dividir un muro; barra e isla; ventana con antepecho, cerramiento y hojas; corte a la vista
    fun tocarLado(v: PantallaPlano, j: Int) { v.pl.fit(); v.pl.render(); val s = v.pl.shapes[0]; val a = s.pts[j]; val b = s.pts[(j + 1) % s.pts.size]
        val q = v.pl.toS(Pt((a.x + b.x) / 2 + .4, (a.y + b.y) / 2)); v.pl.elegirEn(q.x, q.y) }
    @Test fun t31_muroElegido() = foto("t31-muro-elegido", pantalla()) { tocarLado(it, 2) }
    @Test fun t32_convertir() = foto("t32-convertir", pantalla()) { tocarLado(it, 2); val m = PantallaPlano::class.java.getDeclaredMethod("alternarPopover", String::class.java); m.isAccessible = true; m.invoke(it, "convertir") }
    @Test fun t33_cocina() = foto("t33-cocina", pantalla { p -> p.sample()
        p.soltar(Reconocido(mutableListOf(Pt(.15, 1.0), Pt(.15, 3.4)), MutableList(1) { 0.0 }, false))
        p.soltar(Reconocido(mutableListOf(Pt(2.0, 1.8), Pt(3.2, 1.8), Pt(3.2, 2.7), Pt(2.0, 2.7)), MutableList(4) { 0.0 }, true))
        p.soltar(Reconocido(mutableListOf(Pt(5.0, 3.2), Pt(5.4, 3.2), Pt(5.4, 3.6), Pt(5.0, 3.6)), MutableList(4) { 0.0 }, true)) }) {
        val pl = it.pl; val n = pl.shapes.size
        pl.selId = pl.shapes[n - 3].id; pl.convertir("barra"); pl.closePad(true)
        pl.selId = pl.shapes[n - 2].id; pl.convertir("isla"); pl.closePad(true)
        pl.selId = pl.shapes[n - 1].id; pl.convertir("columna"); pl.selId = null; pl.fit(); pl.ui() }
    @Test fun t34_hojasCorte() = foto("t34-hojas-corte", pantalla()) { tocar(it, "tituloHoja") }
    @Test fun t35_ventana() = foto("t35-ventana", pantalla { p -> p.sample(); p.shapes[0].vanos.add(trazario.core.Vano(2, 2.0, 1.8, "vcorrediza", hojas = 3)); p.computeAtt() }) {
        it.pl.fit(); it.pl.render(); val s = it.pl.shapes[0]; val a = s.pts[2]; val b = s.pts[3]; val L = Math.hypot(b.x - a.x, b.y - a.y); val t = 2.9 / L
        val q = it.pl.toS(Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)); it.pl.elegirEn(q.x, q.y); tocar(it, "aMedidas") }
    // 2.18.1: la hoja de corte sacada de la planta (terreno y niveles a la vista)
    @Test fun t36_corteHoja() = foto("t36-corte-hoja", pantalla("corte") { p -> p.sample(); p.computeAtt()
        val r = trazario.core.Proyeccion.corte(p.shapes, trazario.core.Elemento(77, "corte", 2.0, -1.0, 2.0, 6.0, texto = "A"))!!
        p.shapes = r.shapes; p.elems = r.elems; p.nextId = r.nextId }) { it.pl.fit() }
    // 2.19: escaleras
    @Test fun t37_escaleras() = foto("t37-escaleras", pantalla()) { PanelBiblioteca.pestanaPlanta = "escaleras"; tocar(it, "bBiblioteca") }
    @Test fun t38_escaleraElegida() = foto("t38-escalera", pantalla { p -> p.sample()
        p.elems.add(trazario.core.Elemento(60, "mueble", 4.6, 2.1, clave = "esc_l", ancho = 2.68, fondo = 2.96, texto = "bodega")) }) {
        it.pl.fit(); it.pl.render(); val q = it.pl.toS(Pt(3.6, 3.0)); it.pl.elegirEn(q.x, q.y)
        val m = PantallaPlano::class.java.getDeclaredMethod("alternarPopover", String::class.java); m.isAccessible = true; m.invoke(it, "debajo") }
    @Test fun t39_volverGeometria() = foto("t39-forma", pantalla()) {
        it.pl.fit(); it.pl.render(); val c = Pt(it.pl.W * .72, it.pl.H * .78); val r = 38.0
        // un cuadro chico a mano, un poco chueco
        it.pl.down(1, c.x - r, c.y - r, "pen")
        for (k in 1..80) { val t = k / 80.0 * 4; val i = t.toInt().coerceAtMost(3); val f = t - i
            val P = listOf(Pt(-r, -r), Pt(r, -r * .9), Pt(r * 1.05, r), Pt(-r * .95, r), Pt(-r, -r * .97))
            val x = P[i].x + (P[i + 1].x - P[i].x) * f; val y = P[i].y + (P[i + 1].y - P[i].y) * f
            it.pl.move(1, c.x + x + Math.sin(k * 1.7) * 1.5, c.y + y + Math.cos(k * 1.3) * 1.5, .5) }
        it.pl.up(1); it.pl.selId = it.pl.shapes.last().id
        val m = PantallaPlano::class.java.getDeclaredMethod("alternarPopover", String::class.java); m.isAccessible = true; m.invoke(it, "forma") }
    // 2.21: corte con muebles y escalera, sacado de la planta
    @Test fun t40_corteMuebles() = foto("t40-corte-muebles", pantalla("corte") { p -> p.sample(); p.computeAtt()
        val E = listOf(trazario.core.Elemento(60, "mueble", 1.6, 3.7, rot = 180.0, clave = "sofa3", ancho = 2.1, fondo = .9),
            trazario.core.Elemento(61, "mueble", 1.6, 2.75, clave = "mesa_centro", ancho = 1.1, fondo = .6),
            trazario.core.Elemento(62, "mueble", 4.6, .45, clave = "refri_m", ancho = .8, fondo = .75),
            trazario.core.Elemento(63, "mueble", 3.7, .4, clave = "gabinete90", ancho = .9, fondo = .6),
            trazario.core.Elemento(64, "mueble", 4.6, 3.0, clave = "mesa4", ancho = 1.2, fondo = .8),
            trazario.core.Elemento(65, "mueble", 4.6, 2.45, clave = "silla_com", ancho = .45, fondo = .5),
            trazario.core.Elemento(66, "mueble", 1.5, .55, rot = 90.0, clave = "esc_recta", ancho = .9, fondo = 2.6),
            trazario.core.Elemento(77, "corte", -1.0, 2.0, 7.0, 2.0, rot = 180.0, texto = "A"))
        val r = trazario.core.Proyeccion.corte(p.shapes, E.last(), E)!!
        p.shapes = r.shapes; p.elems = r.elems; p.nextId = r.nextId }) { it.pl.fit() }
    @Test fun t8_nivel() = foto("t8-nivel", pantalla("alzado") { alzado(it) }) { it.pl.fit(); val q = it.pl.toS(Pt(5.5, -1.5)); it.pl.down(1, q.x, q.y, "pen"); it.pl.up(1) }
}

class Celular : Base(DeviceConfig.PIXEL_5) {
    @Test fun c1_inicio() = foto("c1-inicio", pantalla())
    @Test fun c2_muro() = foto("c2-muro", pantalla()) { elegirMuro(it) }
    @Test fun c3_menu() = foto("c3-menu", pantalla()) { tocar(it, "bMenu") }
    @Test fun c4_biblioteca() = foto("c4-biblioteca", pantalla()) { PanelBiblioteca.pestanaPlanta = "muebles"; tocar(it, "bBiblioteca") }
    @Test fun c5_vegetacion() = foto("c5-vegetacion", pantalla()) { PanelBiblioteca.pestanaPlanta = "vegetacion"; tocar(it, "bBiblioteca") }
    @Test fun c6_alzado() = foto("c6-alzado", pantalla("alzado") { alzado(it) }) { it.pl.fit() }
    @Test fun c8_modos() = foto("c8-modos", pantalla()) { tocar(it, "bModos") }
    @Test fun c9_buscar() = foto("c9-buscar", pantalla()) { tocar(it, "bBuscar") }
    @Test fun c10_vanos() = foto("c10-vanos", pantalla()) { PanelBiblioteca.pestanaPlanta = "vanos"; tocar(it, "bBiblioteca") }
    @Test fun c7_mueble() = foto("c7-mueble", pantalla()) { val q = it.pl.toS(Pt(0.0, 0.0)); it.pl.prepararColocar("mueble:cama_queen") }
}
