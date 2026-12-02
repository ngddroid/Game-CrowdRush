package com.ngstudio.crowdrush.sim

/**
 * Structure-of-arrays storage for a crowd. No per-unit objects, no allocation during play.
 * Dead units are flagged and compacted once per tick.
 */
class UnitPool(val capacity: Int) {
    var n = 0
    @JvmField val x = FloatArray(capacity)
    @JvmField val z = FloatArray(capacity)
    @JvmField val pz = FloatArray(capacity)      // z on previous tick (gate crossing)
    @JvmField val vx = FloatArray(capacity)
    @JvmField val hp = FloatArray(capacity)
    @JvmField val maxHp = FloatArray(capacity)
    @JvmField val kind = ByteArray(capacity)     // see Kinds
    @JvmField val sub = ByteArray(capacity)      // hero type / variant
    @JvmField val gates = IntArray(capacity)     // used-hoop bitmask
    @JvmField val phase = FloatArray(capacity)
    @JvmField val age = FloatArray(capacity)
    @JvmField val frozen = FloatArray(capacity)
    @JvmField val pipe = ByteArray(capacity)     // -1 not in pipe
    @JvmField val pipeT = FloatArray(capacity)
    @JvmField val flags = IntArray(capacity)
    @JvmField val flash = FloatArray(capacity)

    fun clear() { n = 0 }

    fun add(px: Float, pzv: Float, hpv: Float, k: Int, subv: Int = 0, gateMask: Int = 0, ph: Float = 0f): Int {
        if (n >= capacity) return -1
        val i = n++
        x[i] = px; z[i] = pzv; pz[i] = pzv; vx[i] = 0f
        hp[i] = hpv; maxHp[i] = hpv
        kind[i] = k.toByte(); sub[i] = subv.toByte()
        gates[i] = gateMask; phase[i] = ph; age[i] = 0f; frozen[i] = 0f
        pipe[i] = -1; pipeT[i] = 0f; flags[i] = 0; flash[i] = 0f
        return i
    }

    /** Removes all units with hp <= 0, preserving nothing about order. */
    fun compact() {
        var i = 0
        while (i < n) {
            if (hp[i] <= 0.0001f) {
                val last = n - 1
                if (i != last) copy(last, i)
                n--
            } else i++
        }
    }

    private fun copy(from: Int, to: Int) {
        x[to] = x[from]; z[to] = z[from]; pz[to] = pz[from]; vx[to] = vx[from]
        hp[to] = hp[from]; maxHp[to] = maxHp[from]; kind[to] = kind[from]; sub[to] = sub[from]
        gates[to] = gates[from]; phase[to] = phase[from]; age[to] = age[from]; frozen[to] = frozen[from]
        pipe[to] = pipe[from]; pipeT[to] = pipeT[from]; flags[to] = flags[from]; flash[to] = flash[from]
    }

    object Kinds {
        const val JELLY = 0
        const val BIG = 1
        const val HERO = 2
        const val GRUMP = 10
        const val BRUTE = 11
        const val ARMORED = 12
        /** Enemy commander (one per warlord stage): armoured, rallies escorts, besieges the base. */
        const val WARLORD = 13
    }

    companion object {
        const val FLAG_BUFFED = 1
        const val FLAG_EXPLODED = 2
        const val FLAG_RAINBOW = 4
        const val FLAG_PLASMA = 16
    }
}

/** Uniform grid over the stage for neighbour queries (counting-sort rebuild each tick). */
class SpatialGrid(private val cell: Float, private val minX: Float, maxX: Float, private val minZ: Float, maxZ: Float, capacity: Int) {
    val cols = ((maxX - minX) / cell).toInt() + 1
    val rows = ((maxZ - minZ) / cell).toInt() + 1
    val start = IntArray(cols * rows + 1)
    private val count = IntArray(cols * rows)
    val items = IntArray(capacity)
    private val cellOf = IntArray(capacity)

    fun cx(x: Float) = ((x - minX) / cell).toInt().coerceIn(0, cols - 1)
    fun cz(z: Float) = ((z - minZ) / cell).toInt().coerceIn(0, rows - 1)

    fun rebuild(p: UnitPool) {
        java.util.Arrays.fill(count, 0)
        for (i in 0 until p.n) {
            val c = cz(p.z[i]) * cols + cx(p.x[i])
            cellOf[i] = c
            count[c]++
        }
        var acc = 0
        for (c in 0 until cols * rows) { start[c] = acc; acc += count[c] }
        start[cols * rows] = acc
        java.util.Arrays.fill(count, 0)
        for (i in 0 until p.n) {
            val c = cellOf[i]
            items[start[c] + count[c]] = i
            count[c]++
        }
    }
}
