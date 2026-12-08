package trazario.core

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Semántica numérica de JavaScript (V8) para que el núcleo dé exactamente lo mismo que la web.
 * Las funciones trigonométricas usan StrictMath (fdlibm), igual que V8.
 */
object Js {
    const val PI = Math.PI

    fun sin(x: Double) = StrictMath.sin(x)
    fun cos(x: Double) = StrictMath.cos(x)
    fun atan(x: Double) = StrictMath.atan(x)
    fun atan2(y: Double, x: Double) = StrictMath.atan2(y, x)
    fun exp(x: Double) = StrictMath.exp(x)
    fun sqrt(x: Double) = kotlin.math.sqrt(x)
    fun abs(x: Double) = kotlin.math.abs(x)
    fun floor(x: Double) = kotlin.math.floor(x)
    fun ceil(x: Double) = kotlin.math.ceil(x)

    /** Math.min/Math.max de JS (NaN se propaga; -0 < +0). */
    fun min(a: Double, b: Double): Double = kotlin.math.min(a, b)
    fun max(a: Double, b: Double): Double = kotlin.math.max(a, b)

    /** Math.sign: conserva ±0 y NaN. */
    fun sign(x: Double): Double = if (x > 0) 1.0 else if (x < 0) -1.0 else x

    /** Math.round: el entero más cercano; los empates van hacia +∞. */
    fun round(x: Double): Double {
        if (x.isNaN() || x.isInfinite()) return x
        val f = kotlin.math.floor(x)
        val r = if (x - f >= 0.5) f + 1 else f
        // Math.round(-0.4) es -0 en JS
        return if (r == 0.0 && (x < 0 || (x == 0.0 && 1.0 / x < 0))) -0.0 else r
    }

    /** Math.hypot de V8: escala por el máximo y suma con compensación de Kahan. */
    fun hypot(a: Double, b: Double): Double {
        val x = kotlin.math.abs(a); val y = kotlin.math.abs(b)
        if (x == Double.POSITIVE_INFINITY || y == Double.POSITIVE_INFINITY) return Double.POSITIVE_INFINITY
        if (x.isNaN() || y.isNaN()) return Double.NaN
        val mx = if (x > y) x else y
        if (mx == 0.0) return 0.0
        var sum = 0.0; var comp = 0.0
        for (v in doubleArrayOf(x, y)) {
            val n = v / mx
            val summand = n * n - comp
            val pre = sum + summand
            comp = (pre - sum) - summand
            sum = pre
        }
        return kotlin.math.sqrt(sum) * mx
    }

    /** `v || 0` para números: NaN, -0 y 0 dan +0. */
    fun o0(v: Double?): Double = if (v == null || v.isNaN() || v == 0.0) 0.0 else v

    /** Number.prototype.toFixed(d) exacto (redondeo del valor decimal exacto, empates hacia arriba). */
    fun toFixed(x: Double, d: Int): String {
        if (x.isNaN()) return "NaN"
        if (kotlin.math.abs(x) >= 1e21 || x.isInfinite()) return numToString(x)
        val neg = x < 0
        val bd = BigDecimal(kotlin.math.abs(x)).setScale(d, RoundingMode.HALF_UP)
        val s = bd.toPlainString()
        return if (neg) "-$s" else s
    }

    /** String(numero) de JS. */
    fun numToString(x: Double): String {
        if (x.isNaN()) return "NaN"
        if (x == Double.POSITIVE_INFINITY) return "Infinity"
        if (x == Double.NEGATIVE_INFINITY) return "-Infinity"
        if (x == 0.0) return "0"
        val ax = kotlin.math.abs(x)
        // Dígitos más cortos que vuelven al mismo double (JDK ≥ 19 los da en Double.toString).
        val bd = BigDecimal(java.lang.Double.toString(ax)).stripTrailingZeros()
        val digits = bd.unscaledValue().toString()
        val k = digits.length
        val n = k - bd.scale() // posición del punto decimal: valor = 0.digits × 10^n
        val sb = StringBuilder()
        if (x < 0) sb.append('-')
        when {
            n in k..21 -> { sb.append(digits); repeat(n - k) { sb.append('0') } }
            n in 1..21 -> { sb.append(digits, 0, n); sb.append('.'); sb.append(digits, n, k) }
            n in -5..0 -> { sb.append("0."); repeat(-n) { sb.append('0') }; sb.append(digits) }
            else -> {
                val e = n - 1
                sb.append(digits[0])
                if (k > 1) { sb.append('.'); sb.append(digits, 1, k) }
                sb.append('e'); sb.append(if (e >= 0) "+" else "-"); sb.append(kotlin.math.abs(e))
            }
        }
        return sb.toString()
    }

    /** parseFloat de JS para las cadenas del teclado ("-", "1.", "-0.5", ""). */
    fun parseFloat(s: String): Double {
        val m = Regex("^[+-]?(\\d+\\.?\\d*|\\.\\d+)([eE][+-]?\\d+)?").find(s.trimStart()) ?: return Double.NaN
        return m.value.toDouble()
    }
}
