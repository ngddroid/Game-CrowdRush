package com.ngstudio.crowdrush.levels

/** Deterministic SplitMix64 RNG: identical sequences on every device and JVM. */
class Rng(seed: Long) {
    private var s = seed

    fun nextLong(): Long {
        s += -0x61c8864680b583ebL
        var z = s
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }

    fun nextFloat(): Float = ((nextLong() ushr 40).toFloat() / (1L shl 24).toFloat())
    fun range(a: Float, b: Float): Float = a + (b - a) * nextFloat()
    fun int(n: Int): Int = ((nextLong() ushr 33) % n).toInt()
    fun intIn(a: Int, b: Int): Int = a + int(b - a + 1)
    fun chance(p: Float): Boolean = nextFloat() < p
    fun sign(): Float = if (nextFloat() < 0.5f) -1f else 1f
    fun <T> pick(list: List<T>): T = list[int(list.size)]

    companion object {
        fun forLevel(level: Int, salt: Long = 0x5EED_C0DEL): Rng = Rng(level.toLong() * 0x9E3779B97F4A7C15uL.toLong() xor salt)
    }
}
