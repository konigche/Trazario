package trazario.core

import trazario.core.Js.hypot

/**
 * Port 1:1 de perfect-freehand 1.2.2 (MIT, Steve Ruiz), solo con lo que usa Trazario.
 * Da el contorno de un trazo a lápiz a partir de puntos [x, y, presión].
 */
object PerfectFreehand {
    private const val RATE_OF_PRESSURE_CHANGE = .275
    private val FIXED_PI = Math.PI + 1e-4

    class Opciones(
        val size: Double = 16.0,
        val thinning: Double = .5,
        val smoothing: Double = .5,
        val streamline: Double = .5,
        val simulatePressure: Boolean = true,
        val last: Boolean = false,
        val startTaper: Double = 0.0,
        val startCap: Boolean = true,
        val endTaper: Double = 0.0,
        val endCap: Boolean = true,
    )

    private class SP(val point: DoubleArray, val pressure: Double, var vector: DoubleArray, val distance: Double, val runningLength: Double)

    private fun add(a: DoubleArray, b: DoubleArray) = doubleArrayOf(a[0] + b[0], a[1] + b[1])
    private fun sub(a: DoubleArray, b: DoubleArray) = doubleArrayOf(a[0] - b[0], a[1] - b[1])
    private fun mul(a: DoubleArray, n: Double) = doubleArrayOf(a[0] * n, a[1] * n)
    private fun div(a: DoubleArray, n: Double) = doubleArrayOf(a[0] / n, a[1] / n)
    private fun per(a: DoubleArray) = doubleArrayOf(a[1], -a[0])
    private fun neg(a: DoubleArray) = doubleArrayOf(-a[0], -a[1])
    private fun dpr(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1]
    private fun isEqual(a: DoubleArray, b: DoubleArray) = a[0] == b[0] && a[1] == b[1]
    private fun len(a: DoubleArray) = hypot(a[0], a[1])
    private fun len2(a: DoubleArray) = a[0] * a[0] + a[1] * a[1]
    private fun dist2(a: DoubleArray, b: DoubleArray) = len2(sub(a, b))
    private fun uni(a: DoubleArray) = div(a, len(a))
    private fun dist(a: DoubleArray, b: DoubleArray) = hypot(a[1] - b[1], a[0] - b[0])
    private fun rotAround(a: DoubleArray, c: DoubleArray, r: Double): DoubleArray {
        val s = Js.sin(r); val co = Js.cos(r); val px = a[0] - c[0]; val py = a[1] - c[1]
        val nx = px * co - py * s; val ny = px * s + py * co
        return doubleArrayOf(nx + c[0], ny + c[1])
    }
    private fun lrp(a: DoubleArray, b: DoubleArray, t: Double) = add(a, mul(sub(b, a), t))
    private fun prj(a: DoubleArray, b: DoubleArray, c: Double) = add(a, mul(b, c))

    private fun radius(size: Double, thinning: Double, pressure: Double) = size * (.5 - thinning * (.5 - pressure))

    /** getStroke(points, options): puntos [x, y, presión] (presión < 0 o ausente = sin dato). */
    fun getStroke(points: List<DoubleArray>, o: Opciones): List<DoubleArray> = outline(strokePoints(points, o), o)

    private fun pres(p: DoubleArray, def: Double) = if (p.size > 2 && p[2] >= 0) p[2] else def

    private fun strokePoints(input: List<DoubleArray>, o: Opciones): List<SP> {
        if (input.isEmpty()) return emptyList()
        val t = .15 + (1 - o.streamline) * .85
        var pts: MutableList<DoubleArray> = input.toMutableList()
        if (pts.size == 2) { val last = pts[1]; pts = pts.subList(0, 1).toMutableList(); for (i in 1 until 5) pts.add(lrp(pts[0], last, i / 4.0)) }
        if (pts.size == 1) pts = mutableListOf(pts[0], doubleArrayOf(pts[0][0] + 1, pts[0][1] + 1) + pts[0].copyOfRange(2, pts[0].size))
        val out = mutableListOf(SP(doubleArrayOf(pts[0][0], pts[0][1]), pres(pts[0], .25), doubleArrayOf(1.0, 1.0), 0.0, 0.0))
        var reached = false; var running = 0.0; var prev = out[0]; val maxI = pts.size - 1
        for (i in 1 until pts.size) {
            val point = if (o.last && i == maxI) doubleArrayOf(pts[i][0], pts[i][1]) else lrp(prev.point, pts[i], t)
            if (isEqual(prev.point, point)) continue
            val d = dist(point, prev.point)
            running += d
            if (i < maxI && !reached) { if (running < o.size) continue; reached = true }
            prev = SP(point, pres(pts[i], .5), uni(sub(prev.point, point)), d, running)
            out.add(prev)
        }
        val v1 = out.getOrNull(1)?.vector
        // `f[1]?.vector || [0,0]`: un arreglo siempre es verdadero
        out[0].vector = v1 ?: doubleArrayOf(0.0, 0.0)
        return out
    }

    private fun outline(points: List<SP>, o: Opciones): List<DoubleArray> {
        val size = o.size; val thinning = o.thinning
        if (points.isEmpty() || size <= 0) return emptyList()
        val totalLength = points[points.size - 1].runningLength
        val taperStart = o.startTaper; val taperEnd = o.endTaper
        val minDist = Math.pow(size * o.smoothing, 2.0)
        val left = ArrayList<DoubleArray>(); val right = ArrayList<DoubleArray>()
        var prevPressure = points.take(10).fold(points[0].pressure) { acc, cur ->
            var pr = cur.pressure
            if (o.simulatePressure) { val sp = minOf(1.0, cur.distance / size); val rp = minOf(1.0, 1 - sp); pr = minOf(1.0, acc + (rp - acc) * (sp * RATE_OF_PRESSURE_CHANGE)) }
            (acc + pr) / 2
        }
        var r = radius(size, thinning, points[points.size - 1].pressure)
        var firstRadius: Double? = null
        var prevVector = points[0].vector
        var pl = points[0].point; var pr = pl; var tl = pl; var trr = pr
        var isPrevSharp = false
        for (i in points.indices) {
            var pressure = points[i].pressure
            val point = points[i].point; val vector = points[i].vector; val distance = points[i].distance; val running = points[i].runningLength
            if (i < points.size - 1 && totalLength - running < 3) continue
            if (thinning != 0.0) {
                if (o.simulatePressure) { val sp = minOf(1.0, distance / size); val rp = minOf(1.0, 1 - sp); pressure = minOf(1.0, prevPressure + (rp - prevPressure) * (sp * RATE_OF_PRESSURE_CHANGE)) }
                r = radius(size, thinning, pressure)
            } else r = size / 2
            if (firstRadius == null) firstRadius = r
            val ts = if (running < taperStart) { val x = running / taperStart; x * (2 - x) } else 1.0
            val te = if (totalLength - running < taperEnd) { val x = (totalLength - running) / taperEnd - 1; x * x * x + 1 } else 1.0
            r = Math.max(.01, r * Math.min(ts, te))
            val nextVector = (if (i < points.size - 1) points[i + 1] else points[i]).vector
            val nextDpr = if (i < points.size - 1) dpr(vector, nextVector) else 1.0
            val prevDpr = dpr(vector, prevVector)
            val isPointSharp = prevDpr < 0 && !isPrevSharp
            val isNextSharp = nextDpr < 0
            if (isPointSharp || isNextSharp) {
                val off = mul(per(prevVector), r)
                val step = 1.0 / 13; var t = 0.0
                while (t <= 1) { tl = rotAround(sub(point, off), point, FIXED_PI * t); left.add(tl); trr = rotAround(add(point, off), point, FIXED_PI * -t); right.add(trr); t += step }
                pl = tl; pr = trr
                if (isNextSharp) isPrevSharp = true
                continue
            }
            isPrevSharp = false
            if (i == points.size - 1) { val off = mul(per(vector), r); left.add(sub(point, off)); right.add(add(point, off)); continue }
            val off = mul(per(lrp(nextVector, vector, nextDpr)), r)
            tl = sub(point, off); if (i <= 1 || dist2(pl, tl) > minDist) { left.add(tl); pl = tl }
            trr = add(point, off); if (i <= 1 || dist2(pr, trr) > minDist) { right.add(trr); pr = trr }
            prevPressure = pressure; prevVector = vector
        }
        val first = doubleArrayOf(points[0].point[0], points[0].point[1])
        val last = if (points.size > 1) doubleArrayOf(points[points.size - 1].point[0], points[points.size - 1].point[1]) else add(points[0].point, doubleArrayOf(1.0, 1.0))
        val startCap = ArrayList<DoubleArray>(); val endCap = ArrayList<DoubleArray>()
        if (points.size == 1) {
            if (!(taperStart != 0.0 || taperEnd != 0.0) || o.last) {
                val start = prj(first, uni(per(sub(first, last))), -(firstRadius.let { if (it == null || it == 0.0) r else it }))
                val dot = ArrayList<DoubleArray>(); val step = 1.0 / 13; var t = step
                while (t <= 1) { dot.add(rotAround(start, first, FIXED_PI * 2 * t)); t += step }
                return dot
            }
        } else {
            if (!(taperStart != 0.0 || (taperEnd != 0.0 && points.size == 1))) {
                if (o.startCap) { val step = 1.0 / 13; var t = step; while (t <= 1) { startCap.add(rotAround(right[0], first, FIXED_PI * t)); t += step } }
                else { val c = sub(left[0], right[0]); val a = mul(c, .5); val b = mul(c, .51); startCap.add(sub(first, a)); startCap.add(sub(first, b)); startCap.add(add(first, b)); startCap.add(add(first, a)) }
            }
            val direction = per(neg(points[points.size - 1].vector))
            if (taperEnd != 0.0 || (taperStart != 0.0 && points.size == 1)) endCap.add(last)
            else if (o.endCap) { val start = prj(last, direction, r); val step = 1.0 / 29; var t = step; while (t < 1) { endCap.add(rotAround(start, last, FIXED_PI * 3 * t)); t += step } }
            else { endCap.add(add(last, mul(direction, r))); endCap.add(add(last, mul(direction, r * .99))); endCap.add(sub(last, mul(direction, r * .99))); endCap.add(sub(last, mul(direction, r))) }
        }
        return left + endCap + right.reversed() + startCap
    }
}
