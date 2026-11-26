package com.ngstudio.crowdrush.world

import com.ngstudio.crowdrush.engine.MeshForge
import com.ngstudio.crowdrush.engine.Rgb
import com.ngstudio.crowdrush.engine.Xf
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Themed scenery props, built into a shared static mesh. Each builder works around the origin. */
object Scenery {
    private const val PI_F = PI.toFloat()

    fun build(f: MeshForge, set: PropSet, kind: Int, rng: java.util.Random) {
        val start = f.vertexCount
        when (set) {
            PropSet.CANDY -> candy(f, kind % 5, rng)
            PropSet.FROST -> frost(f, kind % 4, rng)
            PropSet.JUNGLE -> jungle(f, kind % 4, rng)
            PropSet.LAVA -> lava(f, kind % 4, rng)
            PropSet.NEON -> neon(f, kind % 4, rng)
            PropSet.MUSHROOM -> mushroom(f, kind % 4, rng)
            PropSet.TOY -> toy(f, kind % 4, rng)
            PropSet.CLOUD -> cloud(f, kind % 4, rng)
            PropSet.MOON -> moon(f, kind % 4, rng)
            PropSet.PIRATE -> pirate(f, kind % 4, rng)
        }
        f.bakeGroundAO(0f, 0.5f, 0.72f, start)
    }

    fun kinds(set: PropSet) = if (set == PropSet.CANDY) 5 else 4

    private fun pick(rng: java.util.Random, vararg c: Long) = Rgb.hex(c[rng.nextInt(c.size)])

    private fun sway(f: MeshForge, from: Int, y0: Float, y1: Float, amt: Float) = f.swayByHeight(y0, y1, amt, from)

    // ---------------------------------------------------------------- candy
    private fun candy(f: MeshForge, k: Int, rng: java.util.Random) {
        when (k) {
            0 -> { // lollipop
                f.paint(Rgb.hex(0xFFFFFF)); f.cylinder(0.06f, 0f, 1.7f, 6)
                val c = pick(rng, 0xFF5FA8, 0x5FD4FF, 0xFFD23F, 0x9B7BFF)
                val s = f.vertexCount
                f.paint(c, emi = 0.05f); f.ellipsoid(0f, 2.15f, 0f, 0.62f, 0.62f, 0.14f, 16, 8)
                f.paint(Rgb.WHITE); f.ellipsoid(0f, 2.15f, 0.06f, 0.42f, 0.42f, 0.1f, 14, 6)
                f.paint(c); f.ellipsoid(0f, 2.15f, 0.11f, 0.22f, 0.22f, 0.06f, 10, 5)
                sway(f, s, 1.5f, 2.8f, 0.12f)
            }
            1 -> { // gumdrop cluster
                for (n in 0 until 3) {
                    val c = pick(rng, 0xFF5FA8, 0x5FD4FF, 0xFFD23F, 0x7CF25B, 0xFF8A3D, 0xB57BFF)
                    f.paint(c, emi = 0.08f)
                    val r = 0.35f + rng.nextFloat() * 0.25f
                    f.with(Xf.t(n * 0.55f - 0.55f, 0f, rng.nextFloat() * 0.5f)) { lathe(floatArrayOf(r, 0f, r * 0.95f, r * 0.35f, r * 0.6f, r * 0.85f, 0.001f, r * 1.05f), 12) }
                }
            }
            2 -> { // candy cane
                val pts = floatArrayOf(0f, 0f, 0f, 0f, 0.6f, 0f, 0f, 1.2f, 0f, 0f, 1.7f, 0f, 0.12f, 2.0f, 0f, 0.38f, 2.1f, 0f, 0.6f, 1.95f, 0f, 0.66f, 1.75f, 0f)
                for (seg in 0 until 7) {
                    f.paint(if (seg % 2 == 0) Rgb.hex(0xFF3B5C) else Rgb.WHITE)
                    f.tube(pts.copyOfRange(seg * 3, seg * 3 + 6), 0.1f, 8)
                }
            }
            3 -> { // cotton candy tree
                f.paint(Rgb.hex(0xC98A6B)); f.cylinder(0.12f, 0f, 1.3f, 7)
                val s = f.vertexCount
                val c = pick(rng, 0xFFB8DC, 0xB8E4FF, 0xE2C8FF)
                for (n in 0 until 5) {
                    f.paint(c.scale(0.92f + rng.nextFloat() * 0.16f), emi = 0.05f)
                    f.sphere((rng.nextFloat() - 0.5f) * 0.8f, 1.5f + rng.nextFloat() * 0.6f, (rng.nextFloat() - 0.5f) * 0.8f, 0.45f + rng.nextFloat() * 0.2f, 10, 7)
                }
                sway(f, s, 1.2f, 2.6f, 0.15f)
            }
            else -> { // cupcake
                f.paint(Rgb.hex(0xFF9EC8)); f.lathe(floatArrayOf(0.35f, 0f, 0.45f, 0.45f, 0.48f, 0.5f), 12)
                f.paint(Rgb.hex(0xFFF4E8)); f.lathe(floatArrayOf(0.5f, 0.48f, 0.45f, 0.7f, 0.3f, 0.85f, 0.15f, 1.05f, 0.001f, 1.1f), 12)
                f.paint(Rgb.hex(0xFF2D55), emi = 0.1f); f.sphere(0f, 1.18f, 0f, 0.1f, 8, 6)
            }
        }
    }

    // ---------------------------------------------------------------- frost
    private fun frost(f: MeshForge, k: Int, rng: java.util.Random) {
        when (k) {
            0 -> { // snowy pine
                f.paint(Rgb.hex(0x7A5A40)); f.cylinder(0.12f, 0f, 0.5f, 6)
                val s = f.vertexCount
                for (n in 0 until 3) {
                    val y = 0.4f + n * 0.6f; val r = 0.95f - n * 0.25f
                    f.paint(Rgb.hex(0x2F8F6A)); f.cone(r, y, y + 1.0f, 9)
                    f.paint(Rgb.WHITE); f.with(Xf.t(0f, 0.05f, 0f)) { cone(r * 0.55f, y + 0.45f, y + 1.02f, 9, cap = false) }
                }
                sway(f, s, 0.5f, 2.6f, 0.06f)
            }
            1 -> { // ice crystals
                for (n in 0 until 4) {
                    f.paint(Rgb.hex(0xBDEBFF).mix(Rgb.WHITE, rng.nextFloat() * 0.3f), emi = 0.25f)
                    val h = 0.8f + rng.nextFloat() * 1.2f
                    f.with(Xf.t((rng.nextFloat() - 0.5f) * 0.9f, 0f, (rng.nextFloat() - 0.5f) * 0.9f).mul(Xf.rz((rng.nextFloat() - 0.5f) * 0.6f))) { cone(0.22f, 0f, h, 5) }
                }
            }
            2 -> { // snowman
                f.paint(Rgb.WHITE); f.sphere(0f, 0.4f, 0f, 0.45f, 12, 8); f.sphere(0f, 1.05f, 0f, 0.32f, 12, 8); f.sphere(0f, 1.55f, 0f, 0.23f, 10, 7)
                f.paint(Rgb.hex(0xFF8A3D)); f.with(Xf.t(0f, 1.55f, 0.2f).mul(Xf.rx(PI_F / 2))) { cone(0.05f, 0f, 0.25f, 6) }
                f.paint(Pal.INK); f.sphere(-0.08f, 1.62f, 0.2f, 0.03f, 5, 4); f.sphere(0.08f, 1.62f, 0.2f, 0.03f, 5, 4)
                f.paint(Rgb.hex(0xFF4B5C)); f.with(Xf.t(0f, 1.32f, 0f).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, 0.25f, 0.06f, 14, 5) }
            }
            else -> { // snowy rock
                f.paint(Rgb.hex(0x8C9AB3)); f.rock(0f, 0.3f, 0f, 0.8f, rng.nextInt(1000))
                f.paint(Rgb.WHITE); f.rock(0f, 0.62f, 0f, 0.55f, rng.nextInt(1000), 0.4f)
            }
        }
    }

    // ---------------------------------------------------------------- jungle
    fun palm(f: MeshForge, rng: java.util.Random, frond: Rgb = Rgb.hex(0x3CCB73), trunk: Rgb = Rgb.hex(0xB98A5A), emi: Float = 0f) {
        val lean = (rng.nextFloat() - 0.5f) * 0.6f
        val pts = FloatArray(18)
        for (i in 0 until 6) { val t = i / 5f; pts[i * 3] = lean * t * t * 1.5f; pts[i * 3 + 1] = t * 2.6f; pts[i * 3 + 2] = 0f }
        for (i in 0 until 5) { f.paint(trunk.scale(if (i % 2 == 0) 1f else 0.85f)); f.tube(pts.copyOfRange(i * 3, i * 3 + 6), 0.13f - i * 0.012f, 7) }
        val topX = lean * 1.5f
        val s = f.vertexCount
        for (n in 0 until 6) {
            val a = n / 6f * 2 * PI_F
            f.paint(frond.scale(0.9f + rng.nextFloat() * 0.2f), emi = emi)
            f.with(Xf.t(topX + cos(a) * 0.55f, 2.55f, sin(a) * 0.55f).mul(Xf.ry(-a)).mul(Xf.rz(-0.45f))) { ellipsoid(0f, 0f, 0f, 0.75f, 0.06f, 0.22f, 8, 4) }
        }
        f.paint(Rgb.hex(0x7A5A30)); f.sphere(topX, 2.5f, 0f, 0.14f, 6, 5)
        sway(f, s, 2.2f, 2.9f, 0.2f)
    }

    private fun jungle(f: MeshForge, k: Int, rng: java.util.Random) {
        when (k) {
            0 -> palm(f, rng)
            1 -> { // fern bush
                val s = f.vertexCount
                for (n in 0 until 6) {
                    f.paint(Rgb.hex(0x2FA24A).scale(0.85f + rng.nextFloat() * 0.3f))
                    val a = n / 6f * 2 * PI_F
                    f.with(Xf.t(cos(a) * 0.3f, 0.35f, sin(a) * 0.3f).mul(Xf.ry(-a)).mul(Xf.rz(-0.6f))) { ellipsoid(0f, 0f, 0f, 0.6f, 0.08f, 0.2f, 8, 4) }
                }
                sway(f, s, 0f, 0.8f, 0.12f)
            }
            2 -> { // ruin pillar
                f.paint(Rgb.hex(0xC9B98F)); f.roundedBox(0f, 0.2f, 0f, 0.55f, 0.2f, 0.55f, 0.06f, 1)
                f.paint(Rgb.hex(0xD8C8A0)); f.cylinder(0.38f, 0.4f, 1.6f + rng.nextFloat() * 0.8f, 10)
                f.paint(Rgb.hex(0x4CAF50)); f.ellipsoid(0.1f, 1.2f, 0.32f, 0.25f, 0.4f, 0.1f, 6, 4)
            }
            else -> { // totem
                val cols = listOf(Rgb.hex(0xE0A050), Rgb.hex(0xD9573F), Rgb.hex(0x4FB6C9))
                for (n in 0 until 3) {
                    f.paint(cols[n]); f.roundedBox(0f, 0.35f + n * 0.68f, 0f, 0.34f, 0.32f, 0.3f, 0.08f, 1)
                    f.paint(Pal.INK); f.roundedBox(-0.12f, 0.42f + n * 0.68f, 0.3f, 0.06f, 0.04f, 0.02f, 0.02f, 1); f.roundedBox(0.12f, 0.42f + n * 0.68f, 0.3f, 0.06f, 0.04f, 0.02f, 0.02f, 1)
                }
                f.paint(Rgb.hex(0x3CCB73)); f.with(Xf.t(0f, 2.3f, 0f)) { ellipsoid(0f, 0f, 0f, 0.6f, 0.08f, 0.2f, 8, 4) }
            }
        }
    }

    // ---------------------------------------------------------------- lava
    private fun lava(f: MeshForge, k: Int, rng: java.util.Random) {
        when (k) {
            0 -> {
                f.paint(Rgb.hex(0x3A2830)); f.rock(0f, 0.35f, 0f, 0.9f, rng.nextInt(1000))
                f.paint(Rgb.hex(0xFF7A1C), emi = 1.2f)
                for (n in 0 until 3) f.roundedBox((rng.nextFloat() - 0.5f) * 0.8f, 0.15f + rng.nextFloat() * 0.4f, 0.55f, 0.18f, 0.03f, 0.03f, 0.015f, 1)
            }
            1 -> for (n in 0 until 4) {
                f.paint(Rgb.hex(0xFF5A3C).mix(Rgb.hex(0xFFB347), rng.nextFloat()), emi = 0.7f)
                f.with(Xf.t((rng.nextFloat() - 0.5f) * 0.9f, 0f, (rng.nextFloat() - 0.5f) * 0.9f).mul(Xf.rz((rng.nextFloat() - 0.5f) * 0.7f))) { cone(0.2f, 0f, 0.9f + rng.nextFloat() * 1f, 5) }
            }
            2 -> {
                f.paint(Rgb.hex(0x4A3A44)); f.lathe(floatArrayOf(0.25f, 0f, 0.3f, 0.8f, 0.5f, 1.0f, 0.5f, 1.15f, 0.001f, 1.1f), 10)
                f.paint(Rgb.hex(0xFFB02E), emi = 1.5f); f.ellipsoid(0f, 1.25f, 0f, 0.35f, 0.4f, 0.35f, 8, 6)
            }
            else -> { f.paint(Rgb.hex(0x2B1E33)); f.cone(0.5f, 0f, 2.2f + rng.nextFloat(), 6) }
        }
    }

    // ---------------------------------------------------------------- neon
    private fun neon(f: MeshForge, k: Int, rng: java.util.Random) {
        val glow = pick(rng, 0xFF4FD8, 0x3DE8FF, 0xFFE14D, 0x7CF25B)
        when (k) {
            0 -> {
                f.paint(Rgb.hex(0x1E1838)); f.roundedBox(0f, 1.2f, 0f, 0.35f, 1.2f, 0.35f, 0.05f, 1)
                f.paint(glow, emi = 1.4f)
                for (n in 0 until 3) f.roundedBox(0f, 0.7f + n * 0.65f, 0.36f, 0.25f, 0.06f, 0.02f, 0.02f, 1)
            }
            1 -> {
                val h = 2.5f + rng.nextFloat() * 3f
                f.paint(Rgb.hex(0x251C4A)); f.roundedBox(0f, h / 2, 0f, 1.1f, h / 2, 1.1f, 0.06f, 1)
                f.paint(glow, emi = 1.1f)
                var y = 0.6f
                while (y < h - 0.3f) { for (x in floatArrayOf(-0.6f, 0f, 0.6f)) if (rng.nextFloat() < 0.7f) f.roundedBox(x, y, 1.11f, 0.15f, 0.12f, 0.01f, 0.01f, 1); y += 0.55f }
            }
            2 -> {
                f.paint(Rgb.hex(0x3A3460)); f.cylinder(0.07f, 0f, 2.4f, 6)
                f.paint(glow, emi = 1.6f); f.sphere(0f, 2.5f, 0f, 0.2f, 8, 6)
            }
            else -> palm(f, rng, frond = glow, trunk = Rgb.hex(0x2D2450), emi = 0.9f)
        }
    }

    // ---------------------------------------------------------------- mushroom
    private fun mushroom(f: MeshForge, k: Int, rng: java.util.Random) {
        when (k) {
            0, 3 -> {
                val h = if (k == 0) 1.4f + rng.nextFloat() else 2.3f + rng.nextFloat()
                f.paint(Rgb.hex(0xF6E8D2)); f.lathe(floatArrayOf(0.3f, 0f, 0.22f, h * 0.5f, 0.2f, h), 10)
                val cap = if (k == 0) Rgb.hex(0xFF4B5C) else Rgb.hex(0xA77BFF)
                val s = f.vertexCount
                f.paint(cap, emi = 0.05f); f.ellipsoid(0f, h, 0f, 0.95f, 0.6f, 0.95f, 14, 8, 0f, 0.55f)
                f.paint(Rgb.WHITE)
                for (n in 0 until 6) { val a = n / 6f * 2 * PI_F; f.sphere(cos(a) * 0.55f, h + 0.38f, sin(a) * 0.55f, 0.12f, 6, 4) }
                sway(f, s, h - 0.2f, h + 0.6f, 0.06f)
            }
            1 -> for (n in 0 until 4) {
                val x = (rng.nextFloat() - 0.5f) * 0.9f; val z = (rng.nextFloat() - 0.5f) * 0.9f; val h = 0.3f + rng.nextFloat() * 0.4f
                f.paint(Rgb.hex(0xDDEFFF)); f.with(Xf.t(x, 0f, z)) { cylinder(0.05f, 0f, h, 6) }
                f.paint(Rgb.hex(0x5BE7FF), emi = 1.1f); f.ellipsoid(x, h, z, 0.2f, 0.12f, 0.2f, 8, 4, 0f, 0.55f)
            }
            else -> {
                val s = f.vertexCount
                f.paint(Rgb.hex(0x3CB45A)); f.cylinder(0.04f, 0f, 0.8f, 5)
                val c = pick(rng, 0xFF7AB8, 0xFFD23F, 0xFFFFFF, 0x9B7BFF)
                f.paint(c); for (n in 0 until 5) { val a = n / 5f * 2 * PI_F; f.sphere(cos(a) * 0.16f, 0.85f, sin(a) * 0.16f, 0.12f, 6, 4) }
                f.paint(Rgb.hex(0xFFB02E), emi = 0.2f); f.sphere(0f, 0.86f, 0f, 0.09f, 6, 4)
                sway(f, s, 0f, 1f, 0.12f)
            }
        }
    }

    // ---------------------------------------------------------------- toy
    private fun toy(f: MeshForge, k: Int, rng: java.util.Random) {
        when (k) {
            0 -> {
                var y = 0f
                for (n in 0 until 2 + rng.nextInt(3)) {
                    val s = 0.35f + rng.nextFloat() * 0.15f
                    f.paint(pick(rng, 0xEF476F, 0xFFD166, 0x06D6A0, 0x118AB2, 0x9B5DE5))
                    f.with(Xf.t((rng.nextFloat() - 0.5f) * 0.2f, y + s, 0f).mul(Xf.ry(rng.nextFloat()))) { roundedBox(0f, 0f, 0f, s, s, s, 0.07f, 1) }
                    y += s * 2
                }
            }
            1 -> {
                f.paint(pick(rng, 0xFFD166, 0x8FA3C8, 0xEF476F))
                f.with(Xf.t(0f, 1.0f, 0f)) {
                    torus(0f, 0f, 0f, 0.7f, 0.18f, 18, 6)
                    for (n in 0 until 10) { val a = n / 10f * 2 * PI_F; this.with(Xf.rz(a).mul(Xf.t(0f, 0.92f, 0f))) { roundedBox(0f, 0f, 0f, 0.12f, 0.12f, 0.16f, 0.03f, 1) } }
                }
            }
            2 -> {
                val r = 0.5f + rng.nextFloat() * 0.3f
                f.paint(pick(rng, 0xEF476F, 0x118AB2, 0x06D6A0)); f.ellipsoid(0f, r, 0f, r, r, r, 14, 10, 0f, 0.5f)
                f.paint(Rgb.WHITE); f.ellipsoid(0f, r, 0f, r, r, r, 14, 10, 0.5f, 1f)
            }
            else -> {
                f.paint(pick(rng, 0xFFD166, 0x06D6A0, 0x9B5DE5)); f.cylinder(0.2f, 0f, 1.6f, 6)
                f.paint(Rgb.hex(0xF6D9B5)); f.cone(0.2f, 1.6f, 2.0f, 6)
                f.paint(Pal.INK); f.cone(0.07f, 1.88f, 2.02f, 6)
            }
        }
    }

    // ---------------------------------------------------------------- cloud
    private fun cloud(f: MeshForge, k: Int, rng: java.util.Random) {
        when (k) {
            0 -> {
                val y = 0.6f + rng.nextFloat() * 1.2f
                for (n in 0 until 5) { f.paint(Rgb.WHITE, emi = 0.12f); f.sphere((n - 2) * 0.45f, y + (if (n % 2 == 0) 0f else 0.25f), (rng.nextFloat() - 0.5f) * 0.3f, 0.45f + rng.nextFloat() * 0.2f, 10, 7) }
            }
            1 -> {
                val cols = listOf(0xFF5A5A, 0xFFA63D, 0xFFE14D, 0x7CF25B, 0x3DB7FF, 0x9B7BFF)
                for ((i, c) in cols.withIndex()) { f.paint(Rgb.hex(c.toLong()), emi = 0.35f); f.torus(0f, 0f, 0f, 2.0f - i * 0.16f, 0.08f, 24, 5, 0f, PI_F) }
            }
            2 -> { f.paint(Pal.GOLD, emi = 0.15f); f.lathe(floatArrayOf(0.5f, 0f, 0.5f, 0.2f, 0.32f, 0.3f, 0.3f, 2.2f, 0.45f, 2.3f, 0.45f, 2.45f, 0.001f, 2.45f), 12) }
            else -> {
                f.paint(Rgb.hex(0xE6EEFF)); f.cylinder(0.06f, 0f, 1.8f, 6)
                f.paint(Rgb.hex(0xFFE36B), emi = 1.3f)
                f.with(Xf.t(0f, 2.0f, 0f)) { ellipsoid(0f, 0f, 0f, 0.25f, 0.25f, 0.08f, 8, 6) }
            }
        }
    }

    // ---------------------------------------------------------------- moon
    private fun moon(f: MeshForge, k: Int, rng: java.util.Random) {
        when (k) {
            0 -> { f.paint(Rgb.hex(0x9A9FB2)); f.rock(0f, 0.3f, 0f, 0.7f + rng.nextFloat() * 0.5f, rng.nextInt(1000)) }
            1 -> {
                f.paint(Rgb.hex(0x7D8296)); f.with(Xf.rx(PI_F / 2).mul(Xf.s(1f, 1f, 0.35f))) { torus(0f, 0f, 0f, 1.1f, 0.3f, 18, 6) }
                f.paint(Rgb.hex(0x5A5F72)); f.disc(1.0f, 0.02f, 16, false)
            }
            2 -> {
                f.paint(Rgb.hex(0xC8CEDC)); f.cylinder(0.08f, 0f, 1.8f, 6)
                f.paint(Rgb.hex(0xE6EBF5)); f.with(Xf.t(0f, 2f, 0f).mul(Xf.rx(-0.7f))) { ellipsoid(0f, 0f, 0f, 0.6f, 0.25f, 0.6f, 12, 6, 0.5f, 1f) }
                f.paint(Rgb.hex(0xFF4B5C), emi = 1.5f); f.sphere(0f, 2.3f, 0f, 0.07f, 6, 4)
            }
            else -> {
                f.paint(Rgb.hex(0xDDE6F5)); f.ellipsoid(0f, 0f, 0f, 1.3f, 1.0f, 1.3f, 16, 8, 0f, 0.5f)
                f.paint(Rgb.hex(0x6BF4FF), emi = 1.2f); f.with(Xf.t(0f, 0.35f, 0f).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, 1.2f, 0.05f, 22, 4) }
            }
        }
    }

    // ---------------------------------------------------------------- pirate
    private fun pirate(f: MeshForge, k: Int, rng: java.util.Random) {
        when (k) {
            0 -> palm(f, rng)
            1 -> {
                f.paint(Rgb.hex(0xA8703C)); f.lathe(floatArrayOf(0.38f, 0f, 0.46f, 0.45f, 0.38f, 0.9f), 12, capTop = true)
                f.paint(Rgb.hex(0x5A4A3A))
                for (y in floatArrayOf(0.15f, 0.75f)) f.with(Xf.t(0f, y, 0f).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, 0.43f, 0.03f, 14, 4) }
            }
            2 -> {
                f.paint(Rgb.hex(0x8A5A2B)); f.roundedBox(0f, 0.35f, 0f, 0.6f, 0.35f, 0.4f, 0.06f, 1)
                f.paint(Rgb.hex(0x9A6A3B)); f.ellipsoid(0f, 0.7f, 0f, 0.6f, 0.25f, 0.4f, 12, 6, 0f, 0.5f)
                f.paint(Pal.GOLD, emi = 0.4f); f.roundedBox(0f, 0.55f, 0.41f, 0.1f, 0.12f, 0.02f, 0.02f, 1)
                for (n in 0 until 4) f.sphere((n - 1.5f) * 0.2f, 0.82f, 0.1f, 0.1f, 6, 4)
            }
            else -> { f.paint(Rgb.hex(0xB8A58A)); f.rock(0f, 0.25f, 0f, 0.7f, rng.nextInt(1000)) }
        }
    }
}
