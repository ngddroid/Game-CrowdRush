package com.ngstudio.crowdrush.levels

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

/**
 * Fast analytic path tracer used for the solvability check and by the bot.
 * Traces a jelly fired from x0 straight up the track, following walls, bumpers, pipes and fans,
 * and multiplies the expected gain of every hoop it crosses.
 */
object LaneGraph {

    class Result(val bestX: Float, val bestGain: Float, val avgGain: Float, val gains: FloatArray, val xs: FloatArray)

    fun analyze(hoops: List<HoopSpec>, props: List<PropSpec>): Result {
        val xs = FloatArray(37) { -4.5f + it * 0.25f }
        val gains = FloatArray(xs.size) { trace(hoops, props, xs[it]) }
        var best = 0; var sum = 0f
        for (i in gains.indices) { sum += gains[i]; if (gains[i] > gains[best]) best = i }
        // prefer the centre of the widest best plateau so the bot aims robustly
        var lo = best; var hi = best
        while (lo > 0 && gains[lo - 1] >= gains[best] * 0.999f) lo--
        while (hi < gains.size - 1 && gains[hi + 1] >= gains[best] * 0.999f) hi++
        val bx = (xs[lo] + xs[hi]) * 0.5f
        return Result(bx, gains[best], sum / gains.size, gains, xs)
    }

    fun trace(hoops: List<HoopSpec>, props: List<PropSpec>, x0: Float): Float {
        var x = x0
        var z = -0.8f
        var gain = 1f
        val used = BooleanArray(hoops.size)
        val step = 0.2f
        var guard = 0
        outer@ while (z > Geo.FORT_Z + 2f && guard++ < 600) {
            val nz = z - step
            for (p in props) {
                when (p.kind) {
                    PropKind.PIPE -> if (abs(x - p.x) < 0.8f && z >= p.z && nz < p.z) {
                        x = p.x2; z = p.z2 - 0.3f; continue@outer
                    }
                    PropKind.WALL -> {
                        val hit = segHit(x, z, x, nz, p)
                        if (hit) {
                            // slide toward the wall end that lies further up the track
                            val (ex, ez) = if (p.z2 < p.z) p.x2 to p.z2 else p.x to p.z
                            val (ox, _) = if (p.z2 < p.z) p.x to p.z else p.x2 to p.z2
                            val away = if (abs(ex - ox) < 0.05f) sign(x - ex).let { if (it == 0f) 1f else it } * 0.45f else sign(ex - ox) * 0.45f
                            x = (ex + away).coerceIn(-4.7f, 4.7f)
                            z = min(z, ez - 0.25f)
                            continue@outer
                        }
                    }
                    PropKind.BUMPER, PropKind.PILLAR -> {
                        val dx = x - p.x; val dz = nz - p.z
                        if (dx * dx + dz * dz < (p.r + 0.25f) * (p.r + 0.25f)) {
                            val s = if (dx >= 0f) 1f else -1f
                            x = (p.x + s * (p.r + 0.55f)).coerceIn(-4.7f, 4.7f)
                            if (p.kind == PropKind.BUMPER) gain *= 1.01f
                        }
                    }
                    PropKind.FAN, PropKind.CONVEYOR -> if (abs(x - p.x) < p.r && abs(nz - p.z) < p.r2) {
                        x = (x + p.power * 0.022f).coerceIn(-4.7f, 4.7f)
                    }
                    PropKind.CRATE -> if (abs(x - p.x) < p.r + 0.2f && z >= p.z + p.r2 && nz < p.z + p.r2) {
                        gain *= 0.8f
                    }
                    PropKind.SWEEPER -> if (abs(x - p.x) < p.r && z >= p.z && nz < p.z) gain *= 0.9f
                    PropKind.SAW -> if (x >= min(p.x, p.x2) - 0.4f && x <= max(p.x, p.x2) + 0.4f && z >= p.z && nz < p.z) gain *= 0.92f
                    PropKind.TURRET -> if (z >= p.z && nz < p.z) gain *= 0.96f
                    PropKind.GOO -> {}
                }
            }
            for (i in hoops.indices) {
                if (used[i]) continue
                val h = hoops[i]
                if (z >= h.z && nz < h.z && abs(x - h.x) <= h.halfW + (if (h.moveAmp > 0f) h.moveAmp else 0f)) {
                    if (h.moveAmp > 0f && abs(x - h.x) > h.halfW) {
                        // only crosses part of the time while sliding
                        val frac = (h.halfW * 2f / (h.moveAmp * 2f + h.halfW * 2f)).coerceIn(0.2f, 0.8f)
                        gain *= 1f + (effect(h) - 1f) * frac
                    } else if (h.moveAmp > 0f) {
                        gain *= 1f + (effect(h) - 1f) * 0.55f
                    } else gain *= effect(h)
                    used[i] = true
                }
            }
            z = nz
            x = x.coerceIn(-4.7f, 4.7f)
        }
        return gain
    }

    fun effect(h: HoopSpec): Float = when (h.kind) {
        HoopKind.MULTIPLY -> h.value.toFloat()
        HoopKind.DIVIDE -> 1f / h.value
        HoopKind.TOLL -> 0.85f
        HoopKind.BURST -> 1.35f
        HoopKind.LOCKED -> max(1f, h.value * 0.45f)
        HoopKind.MEGA -> 1.15f
        HoopKind.GRUMP_GATE -> 0.95f
        HoopKind.SLOT -> {
            val s = h.slotValues ?: intArrayOf(2)
            s.map { if (it > 0) it.toFloat() else 1f / -it }.average().toFloat()
        }
    }

    private fun segHit(ax: Float, az: Float, bx: Float, bz: Float, w: PropSpec): Boolean {
        // thick segment: treat as hit if the step endpoint is within 0.35 of the wall segment
        val px = bx; val pz = bz
        val vx = w.x2 - w.x; val vz = w.z2 - w.z
        val l2 = vx * vx + vz * vz
        val t = if (l2 < 1e-6f) 0f else (((px - w.x) * vx + (pz - w.z) * vz) / l2).coerceIn(0f, 1f)
        val cx = w.x + vx * t; val cz = w.z + vz * t
        val dx = px - cx; val dz = pz - cz
        return dx * dx + dz * dz < 0.35f * 0.35f && (az > bz)
    }
}
