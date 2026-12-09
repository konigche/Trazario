package trazario.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Lector de trayectorias SVG (atributo d) a órdenes absolutas M, L, C, Z.
 * Los iconos de la app son los mismos SVG de la web (viewBox 24×24).
 */
object Svg {
    sealed class Op {
        data class M(val x: Double, val y: Double) : Op()
        data class L(val x: Double, val y: Double) : Op()
        data class C(val x1: Double, val y1: Double, val x2: Double, val y2: Double, val x: Double, val y: Double) : Op()
        object Z : Op()
    }

    fun parse(d: String): List<Op> {
        val tok = Regex("[MmLlHhVvCcSsQqTtAaZz]|-?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?").findAll(d).map { it.value }.toList()
        val out = ArrayList<Op>(); var i = 0; var cmd = 'M'
        var x = 0.0; var y = 0.0; var sx = 0.0; var sy = 0.0; var cx = 0.0; var cy = 0.0; var qx = 0.0; var qy = 0.0; var prev = ' '
        fun n(): Double = tok[i++].toDouble()
        fun hayNumero() = i < tok.size && !tok[i][0].isLetter()
        while (i < tok.size) {
            if (tok[i][0].isLetter()) cmd = tok[i++][0]
            val rel = cmd.isLowerCase(); val ox = if (rel) x else 0.0; val oy = if (rel) y else 0.0
            when (cmd.uppercaseChar()) {
                'M' -> { x = ox + n(); y = oy + n(); sx = x; sy = y; out.add(Op.M(x, y)); cmd = if (rel) 'l' else 'L' }
                'L' -> { x = ox + n(); y = oy + n(); out.add(Op.L(x, y)) }
                'H' -> { x = (if (rel) x else 0.0) + n(); out.add(Op.L(x, y)) }
                'V' -> { y = (if (rel) y else 0.0) + n(); out.add(Op.L(x, y)) }
                'C' -> { val x1 = ox + n(); val y1 = oy + n(); cx = ox + n(); cy = oy + n(); x = ox + n(); y = oy + n(); out.add(Op.C(x1, y1, cx, cy, x, y)) }
                'S' -> { val x1 = if (prev in "CcSs") 2 * x - cx else x; val y1 = if (prev in "CcSs") 2 * y - cy else y
                    cx = ox + n(); cy = oy + n(); x = ox + n(); y = oy + n(); out.add(Op.C(x1, y1, cx, cy, x, y)) }
                'Q' -> { qx = ox + n(); qy = oy + n(); val x2 = ox + n(); val y2 = oy + n(); out.add(quad(x, y, qx, qy, x2, y2)); x = x2; y = y2 }
                'T' -> { if (prev !in "QqTt") { qx = x; qy = y } else { qx = 2 * x - qx; qy = 2 * y - qy }
                    val x2 = ox + n(); val y2 = oy + n(); out.add(quad(x, y, qx, qy, x2, y2)); x = x2; y = y2 }
                'A' -> { val rx = n(); val ry = n(); val rot = n(); val large = n() != 0.0; val sweep = n() != 0.0
                    val x2 = ox + n(); val y2 = oy + n(); arco(out, x, y, rx, ry, rot, large, sweep, x2, y2); x = x2; y = y2 }
                'Z' -> { out.add(Op.Z); x = sx; y = sy }
                else -> i++
            }
            prev = cmd
            if (cmd.uppercaseChar() == 'Z' && hayNumero()) cmd = 'L'
        }
        return out
    }

    private fun quad(x0: Double, y0: Double, qx: Double, qy: Double, x: Double, y: Double) =
        Op.C(x0 + 2.0 / 3 * (qx - x0), y0 + 2.0 / 3 * (qy - y0), x + 2.0 / 3 * (qx - x), y + 2.0 / 3 * (qy - y), x, y)

    /** Arco elíptico de SVG a cúbicas (algoritmo de la nota F.6 de SVG 1.1). */
    private fun arco(out: MutableList<Op>, x1: Double, y1: Double, rx0: Double, ry0: Double, rotDeg: Double, large: Boolean, sweep: Boolean, x2: Double, y2: Double) {
        if (x1 == x2 && y1 == y2) return
        var rx = abs(rx0); var ry = abs(ry0)
        if (rx == 0.0 || ry == 0.0) { out.add(Op.L(x2, y2)); return }
        val phi = rotDeg * PI / 180; val cp = cos(phi); val sp = sin(phi)
        val dx = (x1 - x2) / 2; val dy = (y1 - y2) / 2
        val x1p = cp * dx + sp * dy; val y1p = -sp * dx + cp * dy
        val lam = x1p * x1p / (rx * rx) + y1p * y1p / (ry * ry)
        if (lam > 1) { rx *= sqrt(lam); ry *= sqrt(lam) }
        val num = rx * rx * ry * ry - rx * rx * y1p * y1p - ry * ry * x1p * x1p
        val den = rx * rx * y1p * y1p + ry * ry * x1p * x1p
        var co = sqrt(Math.max(0.0, num / den)); if (large == sweep) co = -co
        val cxp = co * rx * y1p / ry; val cyp = -co * ry * x1p / rx
        val cx = cp * cxp - sp * cyp + (x1 + x2) / 2; val cy = sp * cxp + cp * cyp + (y1 + y2) / 2
        fun ang(ux: Double, uy: Double, vx: Double, vy: Double): Double {
            val d = (ux * vx + uy * vy) / (sqrt(ux * ux + uy * uy) * sqrt(vx * vx + vy * vy))
            val a = acos(d.coerceIn(-1.0, 1.0)); return if (ux * vy - uy * vx < 0) -a else a
        }
        val t1 = ang(1.0, 0.0, (x1p - cxp) / rx, (y1p - cyp) / ry)
        var dt = ang((x1p - cxp) / rx, (y1p - cyp) / ry, (-x1p - cxp) / rx, (-y1p - cyp) / ry)
        if (!sweep && dt > 0) dt -= 2 * PI else if (sweep && dt < 0) dt += 2 * PI
        val nseg = ceil(abs(dt) / (PI / 2)).toInt().coerceAtLeast(1); val step = dt / nseg
        var t = t1
        for (k in 0 until nseg) {
            val a = 4.0 / 3 * tan(step / 4)
            val c1 = cos(t); val s1 = sin(t); val c2 = cos(t + step); val s2 = sin(t + step)
            fun px(u: Double, v: Double) = cx + rx * u * cp - ry * v * sp
            fun py(u: Double, v: Double) = cy + rx * u * sp + ry * v * cp
            out.add(Op.C(px(c1 - a * s1, s1 + a * c1), py(c1 - a * s1, s1 + a * c1), px(c2 + a * s2, s2 - a * c2), py(c2 + a * s2, s2 - a * c2), px(c2, s2), py(c2, s2)))
            t += step
        }
    }
}
