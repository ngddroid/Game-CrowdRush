package com.ngstudio.crowdrush.world

import com.ngstudio.crowdrush.engine.MeshData
import com.ngstudio.crowdrush.engine.MeshForge
import com.ngstudio.crowdrush.engine.Rgb
import com.ngstudio.crowdrush.engine.Xf
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Humanoid characters (troops, enemies, brutes, heroes) built on one shared skeleton so the vertex
 * shader can animate a run cycle. Every figure faces −z; enemies are drawn rotated by π.
 *
 * Limb codes are stored in the vertex "sway" channel and decoded by LIT_VS (anim types 6 and 7):
 * 0 body · 0.25 left leg · 0.5 right leg · 0.75 left arm · 1.0 right arm.
 * Pivots: legs at [HIP_Y], arms at [SHOULDER_Y] (model units, must match the shader).
 */
object Figures {
    const val HIP_Y = 0.25f
    const val SHOULDER_Y = 0.445f
    private const val PI_F = PI.toFloat()

    private const val BODY = 0f
    private const val LEG_L = 0.25f
    private const val LEG_R = 0.5f
    private const val ARM_L = 0.75f
    private const val ARM_R = 1f

    /** Colours of one figure. [suitMask]/[helmetMask] = 1 lets the instance tint recolour them (squad skins). */
    data class Look(
        val suit: Rgb, val suitMask: Float,
        val helmet: Rgb, val helmetMask: Float,
        val pants: Rgb, val boots: Rgb, val skin: Rgb,
        val eye: Rgb = Pal.INK, val eyeEmi: Float = 0f,
        val trim: Rgb = Rgb.hex(0x2A2F3D), val bulk: Float = 1f,
    )

    /** Player troops: white parts get the squad colour from the instance tint. */
    val TROOP = Look(
        suit = Rgb(1f, 1f, 1f), suitMask = 1f, helmet = Rgb(0.86f, 0.86f, 0.86f), helmetMask = 1f,
        pants = Rgb.hex(0x2B3142), boots = Rgb.hex(0x171A24), skin = Rgb.hex(0xF2C29A),
    )

    // ================================================================= generic body
    /**
     * Builds the shared body. [hi] adds the small details (eyes, hands, gear) that only show up close.
     * Returns nothing; parts are appended to [f].
     */
    fun body(f: MeshForge, l: Look, hi: Boolean, faceVisible: Boolean = true) {
        val seg = if (hi) 8 else 6
        val b = l.bulk
        // ---------------- legs (pivot at HIP_Y)
        for (s in floatArrayOf(-1f, 1f)) {
            f.sway = if (s < 0f) LEG_L else LEG_R
            val x = s * 0.06f * (0.85f + 0.15f * b)
            f.paint(l.pants)
            f.with(Xf.t(x, 0f, 0f)) { lathe(floatArrayOf(0.036f * b, 0.05f, 0.044f * b, 0.14f, 0.052f * b, HIP_Y + 0.01f), if (hi) 6 else 4) }
            f.paint(l.boots)
            f.ellipsoid(x, 0.045f, -0.012f, 0.046f * b, 0.042f, 0.066f, if (hi) 6 else 4, 3)
        }
        f.sway = BODY
        // ---------------- hips + torso
        f.paint(l.pants)
        f.lathe(floatArrayOf(0.07f * b, 0.215f, 0.096f * b, 0.255f, 0.1f * b, 0.285f), seg, rz = 0.68f)
        f.paint(l.trim)
        f.lathe(floatArrayOf(0.104f * b, 0.272f, 0.106f * b, 0.296f), seg, rz = 0.68f)
        f.paint(l.suit, mask = l.suitMask)
        f.lathe(floatArrayOf(0.1f * b, 0.29f, 0.108f * b, 0.34f, 0.118f * b, 0.41f, 0.1f * b, 0.455f, 0.05f, 0.478f), seg, rz = 0.66f)
        if (hi) {
            // chest strap and shoulder pads
            f.paint(l.trim)
            f.with(Xf.t(0f, 0.37f, 0f).mul(Xf.rz(0.62f))) { lathe(floatArrayOf(0.123f * b, -0.012f, 0.123f * b, 0.012f), seg, rz = 0.7f) }
            f.paint(l.helmet, mask = l.helmetMask)
            for (s in floatArrayOf(-1f, 1f)) f.ellipsoid(s * 0.112f * b, 0.448f, 0f, 0.05f * b, 0.034f, 0.05f, 6, 3)
        }
        // ---------------- neck + head
        f.paint(l.skin)
        f.cylinder(0.035f, 0.46f, 0.5f, if (hi) 6 else 4, caps = false)
        f.ellipsoid(0f, 0.548f, 0f, 0.088f, 0.09f, 0.088f, seg, if (hi) 5 else 3, 0.3f, 1f)
        // ---------------- helmet with brim
        f.paint(l.helmet, mask = l.helmetMask)
        f.ellipsoid(0f, 0.565f, 0.004f, 0.1f, 0.092f, 0.104f, seg, if (hi) 4 else 3, 0f, 0.52f)
        f.lathe(floatArrayOf(0.108f, 0.556f, 0.112f, 0.566f, 0.1f, 0.574f), seg)
        if (hi && faceVisible) {
            f.paint(l.eye, emi = l.eyeEmi)
            for (s in floatArrayOf(-1f, 1f)) f.ellipsoid(s * 0.033f, 0.54f, -0.08f, 0.015f, 0.021f, 0.01f, 5, 3)
            f.paint(l.skin)
        }
        // ---------------- arms (pivot at SHOULDER_Y)
        for (s in floatArrayOf(-1f, 1f)) {
            f.sway = if (s < 0f) ARM_L else ARM_R
            val sx = s * 0.128f * b
            f.paint(l.suit, mask = l.suitMask)
            f.tube(floatArrayOf(sx, SHOULDER_Y + 0.005f, 0f, sx + s * 0.018f, 0.36f, -0.005f, sx + s * 0.022f, 0.29f, -0.02f), 0.033f * (0.9f + 0.1f * b), if (hi) 6 else 4)
            if (hi) { f.paint(l.boots); f.sphere(sx + s * 0.022f, 0.275f, -0.024f, 0.033f * (0.9f + 0.1f * b), 5, 3) }
        }
        f.sway = BODY
    }

    // ================================================================= player troop
    /**
     * Player trooper. [gear]: 0 combat helmet, 1 cap with visor, 2 helmet + crown, 3 bandana, 4 glow visor.
     */
    fun troop(hi: Boolean, gear: Int = 0): MeshData {
        val f = MeshForge()
        body(f, TROOP, hi)
        if (hi) {
            // backpack — players see their troops from behind, so this sells the silhouette
            f.paint(Rgb.hex(0x3A4152))
            f.ellipsoid(0f, 0.385f, 0.085f, 0.072f, 0.07f, 0.036f, 6, 3)
            f.paint(Rgb(0.7f, 0.7f, 0.7f), mask = 1f)
            f.ellipsoid(0f, 0.425f, 0.1f, 0.05f, 0.02f, 0.02f, 5, 2)
        }
        gearOn(f, gear, hi)
        f.bakeGroundAO(0f, 0.3f, 0.7f)
        return f.build()
    }

    private fun gearOn(f: MeshForge, gear: Int, hi: Boolean) {
        when (gear) {
            1 -> { // field cap: forward visor
                f.paint(Rgb(0.7f, 0.7f, 0.7f), mask = 1f)
                f.with(Xf.t(0f, 0.585f, -0.075f).mul(Xf.rx(-0.25f))) { ellipsoid(0f, 0f, 0f, 0.085f, 0.012f, 0.06f, 7, 2) }
            }
            2 -> { // tiny crown
                f.paint(Pal.GOLD, emi = 0.15f)
                f.cylinder(0.06f, 0.64f, 0.67f, 8, caps = false)
                for (k in 0 until 5) {
                    val a = k / 5f * 2f * PI_F
                    f.with(Xf.t(cos(a) * 0.05f, 0.665f, sin(a) * 0.05f)) { cone(0.016f, 0f, 0.04f, 4, cap = false) }
                }
            }
            3 -> { // bandana knot at the back
                f.paint(Rgb.hex(0xE53950))
                f.lathe(floatArrayOf(0.104f, 0.575f, 0.106f, 0.6f), if (hi) 8 else 6)
                f.ellipsoid(0f, 0.585f, 0.11f, 0.03f, 0.02f, 0.02f, 5, 2)
            }
            4 -> { // glowing visor band
                f.paint(Rgb.hex(0x7CF7FF), emi = 1.2f)
                f.with(Xf.t(0f, 0.545f, 0f)) { lathe(floatArrayOf(0.094f, -0.014f, 0.096f, 0.014f), 10, rz = 1.02f) }
            }
        }
    }

    // ================================================================= far-crowd LOD
    /**
     * ~100-triangle figure for distant units in very large crowds. Keeps the limb codes so it still runs.
     * [enemy] uses the Grump look (dark helmet, glowing eyes are dropped at this size).
     */
    fun mini(enemy: Boolean, fa: Faction = Factions.get(0)): MeshData {
        val f = MeshForge()
        val l = if (enemy) lookOf(fa) else TROOP
        for (s in floatArrayOf(-1f, 1f)) {
            f.sway = if (s < 0f) LEG_L else LEG_R
            f.paint(l.pants)
            f.with(Xf.t(s * 0.06f, 0f, 0f)) { cylinder(0.05f, 0.02f, HIP_Y + 0.01f, 4, caps = false) }
            f.sway = if (s < 0f) ARM_L else ARM_R
            f.paint(l.suit, mask = l.suitMask)
            f.tube(floatArrayOf(s * 0.13f, SHOULDER_Y, 0f, s * 0.15f, 0.3f, -0.02f), 0.035f, 4)
        }
        f.sway = BODY
        f.paint(l.suit, mask = l.suitMask)
        f.lathe(floatArrayOf(0.09f, 0.24f, 0.12f, 0.36f, 0.09f, 0.47f), 5, rz = 0.7f)
        f.paint(l.skin)
        f.ellipsoid(0f, 0.545f, 0f, 0.088f, 0.09f, 0.088f, 5, 3)
        f.paint(l.helmet, mask = l.helmetMask)
        f.ellipsoid(0f, 0.565f, 0.004f, 0.102f, 0.094f, 0.105f, 5, 2, 0f, 0.55f)
        f.bakeGroundAO(0f, 0.3f, 0.7f)
        return f.build()
    }

    // ================================================================= enemies
    /** Uniform of a rival faction's troops. Masks are 1 so the freeze tint can cool them. */
    fun lookOf(fa: Faction): Look {
        val glowEyes = fa.eye.r + fa.eye.g + fa.eye.b > 1.2f
        return Look(
            suit = fa.suit, suitMask = 1f, helmet = fa.helmet, helmetMask = 1f,
            pants = fa.pants, boots = fa.dark.scale(0.7f), skin = fa.skin,
            eye = fa.eye, eyeEmi = if (glowEyes) 1.4f else 0f, trim = fa.dark.scale(0.8f),
        )
    }

    /** Enemy grunt of faction [fa]. [armored] adds a steel chest plate and pauldrons. */
    fun grunt(fa: Faction, armored: Boolean, hi: Boolean = true): MeshData {
        val f = MeshForge()
        body(f, lookOf(fa), hi)
        factionGear(f, fa, hi, 1f)
        if (armored) {
            f.paint(Pal.STEEL, mask = 1f)
            f.lathe(floatArrayOf(0.125f, 0.33f, 0.132f, 0.4f, 0.108f, 0.462f), 8, rz = 0.74f)
            f.paint(Rgb.hex(0x6B7385), mask = 1f)
            for (s in floatArrayOf(-1f, 1f)) f.with(Xf.t(s * 0.13f, 0.46f, 0f).mul(Xf.rz(-s * 0.9f))) { cone(0.03f, 0f, 0.08f, 5, cap = false) }
        }
        f.bakeGroundAO(0f, 0.3f, 0.7f)
        return f.build()
    }

    /** Legacy entry point (Grump Legion). */
    fun grunt(armored: Boolean, hi: Boolean = true): MeshData = grunt(Factions.get(0), armored, hi)

    /** Enemy brute of faction [fa]: a hulking armoured giant (drawn ~2× a grunt). */
    fun brute(fa: Faction = Factions.get(0)): MeshData {
        val f = MeshForge()
        val base = lookOf(fa)
        val l = base.copy(suit = fa.suit.scale(0.82f), helmet = fa.helmet.scale(0.75f), bulk = 1.55f)
        body(f, l, true)
        // armour: chest plate, spiked pauldrons
        f.paint(Rgb.hex(0x434A5E), mask = 1f)
        f.lathe(floatArrayOf(0.17f, 0.31f, 0.19f, 0.39f, 0.16f, 0.465f), 10, rz = 0.72f)
        f.paint(Rgb.hex(0x2B2F3D), mask = 1f)
        for (s in floatArrayOf(-1f, 1f)) {
            f.ellipsoid(s * 0.17f, 0.455f, 0f, 0.075f, 0.05f, 0.075f, 8, 4, 0f, 0.6f)
            f.paint(fa.gearColor)
            for (k in 0 until 2) f.with(Xf.t(s * (0.16f + k * 0.04f), 0.49f, -0.02f + k * 0.04f).mul(Xf.rz(-s * 0.5f))) { cone(0.02f, 0f, 0.07f, 5, cap = false) }
            f.paint(Rgb.hex(0x2B2F3D), mask = 1f)
        }
        factionGear(f, fa, true, 1.12f)
        // jaw guard with tusks
        f.paint(Rgb.hex(0x2B2F3D), mask = 1f)
        f.ellipsoid(0f, 0.5f, -0.06f, 0.07f, 0.03f, 0.04f, 7, 3)
        f.paint(Rgb.WHITE)
        for (s in floatArrayOf(-1f, 1f)) f.with(Xf.t(s * 0.04f, 0.5f, -0.09f)) { cone(0.012f, 0f, 0.04f, 4, cap = false) }
        f.bakeGroundAO(0f, 0.3f, 0.65f)
        return f.build()
    }

    /**
     * Enemy Warlord: a bigger, darker brute in gold armour with a crown, a red cape and the faction's war banner
     * on its back. Same skeleton (face toward −z), so it animates like the other troops.
     */
    fun warlord(fa: Faction = Factions.get(0)): MeshData {
        val f = MeshForge()
        val base = lookOf(fa)
        val l = base.copy(suit = fa.suit.scale(0.72f), helmet = fa.helmet.scale(0.68f), bulk = 1.7f)
        val gold = Rgb.hex(0xFFC93C)
        val goldDeep = Rgb.hex(0xD9901A)
        // cape behind the body (back = +z)
        f.paint(Rgb.hex(0xB0182E))
        f.roundedBox(0f, 0.31f, 0.15f, 0.2f, 0.19f, 0.018f, 0.018f, 1)
        f.paint(Rgb.hex(0x7A0F20))
        f.roundedBox(0f, 0.49f, 0.135f, 0.17f, 0.025f, 0.03f, 0.02f, 1)
        body(f, l, true)
        // gold chest plate and pauldrons
        f.paint(gold, emi = 0.08f)
        f.lathe(floatArrayOf(0.18f, 0.31f, 0.2f, 0.39f, 0.17f, 0.47f), 10, rz = 0.72f)
        f.paint(goldDeep)
        for (s in floatArrayOf(-1f, 1f)) {
            f.ellipsoid(s * 0.19f, 0.46f, 0f, 0.09f, 0.06f, 0.09f, 8, 4, 0f, 0.6f)
            f.paint(gold)
            for (k in 0 until 3) f.with(Xf.t(s * (0.17f + k * 0.035f), 0.5f, -0.03f + k * 0.03f).mul(Xf.rz(-s * 0.5f))) { cone(0.018f, 0f, 0.075f, 5, cap = false) }
            f.paint(goldDeep)
        }
        factionGear(f, fa, true, 1.15f)
        // crown: a gold ring with five points
        f.paint(gold, emi = 0.25f)
        f.with(Xf.t(0f, 0.655f, 0f).mul(Xf.rx(PI.toFloat() / 2))) { torus(0f, 0f, 0f, 0.088f, 0.02f, 16, 6) }
        for (k in 0 until 5) {
            val a = k * 2f * PI.toFloat() / 5f
            f.with(Xf.t(cos(a) * 0.088f, 0.66f, sin(a) * 0.088f)) { cone(0.022f, 0f, 0.07f, 5, cap = false) }
        }
        f.paint(Rgb.hex(0xE53950), emi = 0.4f)
        f.ellipsoid(0f, 0.66f, -0.09f, 0.018f, 0.018f, 0.012f, 6, 4)
        // war banner on a pole behind the right shoulder
        f.paint(Rgb.hex(0x5A3A1E))
        f.with(Xf.t(0.15f, 0f, 0.17f)) { cylinder(0.011f, 0.22f, 1.05f, 6) }
        f.paint(fa.roofColor)
        f.roundedBox(0.25f, 0.9f, 0.17f, 0.1f, 0.12f, 0.007f, 0.005f, 1)
        f.paint(gold, emi = 0.2f)
        f.ellipsoid(0.25f, 0.92f, 0.16f, 0.035f, 0.035f, 0.012f, 8, 4)
        f.ellipsoid(0.15f, 1.07f, 0.17f, 0.024f, 0.024f, 0.024f, 6, 4)
        f.bakeGroundAO(0f, 0.32f, 0.7f)
        return f.build()
    }

    /**
     * Faction head gear on the shared skeleton (head centre ≈ (0, 0.55, 0), face toward −z). Silhouettes are
     * kept big on purpose so rivals read apart even on the low-detail model. [k] scales the pieces (brutes).
     */
    fun factionGear(f: MeshForge, fa: Faction, hi: Boolean, k: Float) {
        val seg = if (hi) 8 else 5
        val c = fa.gearColor
        when (fa.gear) {
            TroopGear.HORNS -> {
                f.paint(c)
                for (s in floatArrayOf(-1f, 1f)) f.with(Xf.t(s * 0.07f, 0.62f, 0f).mul(Xf.rz(-s * 0.55f))) { cone(0.022f * k, 0f, 0.07f * k, 5, cap = false) }
            }
            TroopGear.PLUME -> { // knight helm with a crest
                f.paint(fa.helmet.scale(1.1f), mask = 1f)
                f.ellipsoid(0f, 0.57f, 0.004f, 0.108f, 0.1f, 0.112f, seg, 3, 0f, 0.56f)
                f.paint(c)
                f.ellipsoid(0f, 0.67f, 0.035f, 0.02f * k, 0.065f * k, 0.09f * k, 5, 4)
                if (hi) { f.paint(Pal.INK); f.roundedBox(0f, 0.55f, -0.1f, 0.06f, 0.012f, 0.012f, 0.006f, 1) }
            }
            TroopGear.HOOD -> { // fur hood with a thick collar
                f.paint(c)
                f.ellipsoid(0f, 0.57f, 0.02f, 0.115f * k, 0.105f, 0.115f * k, seg, 4, 0f, 0.62f)
                f.lathe(floatArrayOf(0.1f, 0.445f, 0.13f * k, 0.465f, 0.09f, 0.49f), seg)
            }
            TroopGear.TURBAN -> {
                f.paint(c)
                f.lathe(floatArrayOf(0.1f, 0.56f, 0.118f * k, 0.6f, 0.11f * k, 0.645f, 0.06f, 0.675f, 0.001f, 0.68f), seg)
                f.paint(Pal.GOLD, emi = 0.25f)
                f.sphere(0f, 0.6f, -0.113f * k, 0.018f, 5, 3)
            }
            TroopGear.FLAME_HORNS -> { // big swept horns with glowing tips
                f.paint(fa.helmet)
                for (s in floatArrayOf(-1f, 1f)) f.with(Xf.t(s * 0.08f, 0.6f, 0f).mul(Xf.rz(-s * 0.95f))) { cone(0.03f * k, 0f, 0.11f * k, 5, cap = false) }
                f.paint(c, emi = 1.2f)
                for (s in floatArrayOf(-1f, 1f)) f.sphere(s * (0.08f + 0.09f * k), 0.6f + 0.06f * k, 0f, 0.016f * k, 4, 3)
            }
            TroopGear.KASA -> { // wide conical straw hat
                f.paint(c)
                f.lathe(floatArrayOf(0.2f * k, 0.585f, 0.19f * k, 0.6f, 0.06f, 0.67f, 0.001f, 0.69f), if (hi) 10 else 6, capBottom = true)
            }
            TroopGear.SKULL -> { // skull mask with glowing sockets
                f.paint(c)
                f.ellipsoid(0f, 0.555f, -0.012f, 0.098f, 0.098f, 0.1f, seg, 4)
                if (hi) {
                    f.paint(Pal.INK)
                    for (s in floatArrayOf(-1f, 1f)) f.ellipsoid(s * 0.035f, 0.56f, -0.095f, 0.025f, 0.025f, 0.012f, 5, 3)
                    f.paint(fa.eye, emi = 1.6f)
                    for (s in floatArrayOf(-1f, 1f)) f.sphere(s * 0.035f, 0.56f, -0.103f, 0.01f, 4, 3)
                }
            }
            TroopGear.VISOR -> { // neon visor band + antenna
                f.paint(c, emi = 1.3f)
                f.with(Xf.t(0f, 0.55f, 0f)) { lathe(floatArrayOf(0.098f, -0.016f, 0.1f, 0.016f), seg + 2, rz = 1.03f) }
                f.paint(Rgb.hex(0x1E2236))
                f.cylinder(0.008f, 0.62f, 0.72f, 4)
                f.paint(c, emi = 1.3f)
                f.sphere(0f, 0.73f, 0f, 0.016f, 4, 3)
            }
            TroopGear.BANDANA -> { // bandana with a knot and an eye patch
                f.paint(c)
                f.lathe(floatArrayOf(0.104f, 0.575f, 0.108f, 0.61f, 0.09f, 0.64f), seg)
                f.ellipsoid(0f, 0.59f, 0.11f, 0.03f, 0.022f, 0.022f, 5, 2)
                if (hi) { f.paint(Pal.INK); f.ellipsoid(0.034f, 0.54f, -0.084f, 0.022f, 0.022f, 0.01f, 5, 3) }
            }
            TroopGear.GUMDROP -> { // gumdrop helmet with sprinkles
                f.paint(c)
                f.lathe(floatArrayOf(0.11f * k, 0.565f, 0.1f * k, 0.63f, 0.05f, 0.685f, 0.001f, 0.695f), seg, capBottom = true)
                if (hi) {
                    f.paint(Rgb.WHITE)
                    for (q in 0 until 4) { val a = q * 1.6f; f.sphere(cos(a) * 0.07f, 0.64f, sin(a) * 0.07f, 0.012f, 4, 2) }
                }
            }
        }
    }

    // ================================================================= heroes
    val heroColors = listOf(0xFFFF9F1C, 0xFFFF4B5C, 0xFFE040FB, 0xFF3D8BFF, 0xFF8FEFFF, 0xFFFFE94D, 0xFFFF6A1F, 0xFF8FA3B8)

    fun hero(type: Int): MeshData {
        val f = MeshForge()
        val c = Rgb.hex(heroColors[type.coerceIn(0, heroColors.size - 1)] and 0xFFFFFF)
        val dark = c.scale(0.55f)
        val look = Look(
            suit = c, suitMask = 0f, helmet = c.scale(0.8f), helmetMask = 0f,
            pants = Rgb.hex(0x262B38), boots = Rgb.hex(0x15181F), skin = Rgb.hex(0xF2C29A),
            trim = dark, bulk = if (type == 0 || type == 7) 1.35f else 1.12f,
        )
        body(f, look, true)
        when (type) {
            0 -> { // Gummo: knight helm crest + tower shield on the left arm
                f.paint(Pal.STEEL)
                f.ellipsoid(0f, 0.57f, 0.004f, 0.115f, 0.105f, 0.12f, 10, 4, 0f, 0.56f)
                f.paint(Rgb.hex(0xFF4B5C))
                f.ellipsoid(0f, 0.67f, 0.03f, 0.018f, 0.06f, 0.085f, 5, 4)
                f.sway = ARM_L
                f.paint(Pal.GOLD, emi = 0.1f)
                f.with(Xf.t(-0.2f, 0.36f, -0.04f).mul(Xf.rz(PI_F / 2))) { cylinder(0.11f, -0.018f, 0.018f, 12) }
                f.paint(Rgb.hex(0xFF4B5C))
                f.with(Xf.t(-0.222f, 0.36f, -0.04f).mul(Xf.rz(PI_F / 2))) { cylinder(0.055f, -0.008f, 0.008f, 10) }
                f.sway = BODY
            }
            1 -> { // Popper: bomb on the back with a glowing fuse, goggles
                f.paint(Rgb.hex(0x2B2140))
                f.sphere(0f, 0.43f, 0.12f, 0.1f, 10, 7)
                f.paint(Rgb.hex(0xFFE36B), emi = 1.4f)
                f.sphere(0.03f, 0.55f, 0.15f, 0.025f, 6, 4)
                f.paint(Rgb.hex(0x7CF7FF), emi = 0.6f)
                for (s in floatArrayOf(-1f, 1f)) f.ellipsoid(s * 0.035f, 0.575f, -0.088f, 0.026f, 0.022f, 0.012f, 6, 3)
            }
            2 -> { // Twinzy: star badge + antenna balls
                f.paint(Rgb.hex(0xFFE36B), emi = 0.4f)
                star(f, 0f, 0.39f, -0.09f, 0.045f)
                f.paint(Rgb.hex(0xFF7AC8))
                for (s in floatArrayOf(-1f, 1f)) {
                    f.tube(floatArrayOf(s * 0.04f, 0.63f, 0f, s * 0.08f, 0.71f, 0f), 0.008f, 4)
                    f.sphere(s * 0.085f, 0.725f, 0f, 0.022f, 6, 4)
                }
            }
            3 -> { // Mags: rally banner pole on the back
                f.paint(Rgb.hex(0xDADFE8))
                f.cylinder(0.01f, 0.3f, 0.9f, 5)
                f.paint(Rgb.hex(0xFFD23F), emi = 0.2f)
                f.with(Xf.t(0f, 0f, 0.11f)) { wallQuad(0.01f, 0.68f, 0.2f, 0.88f, 0f) }
                f.with(Xf.t(0f, 0f, 0.11f).mul(Xf.ry(PI_F))) { wallQuad(-0.2f, 0.68f, -0.01f, 0.88f, 0f) }
            }
            4 -> { // Brrr: ice crown + scarf
                f.paint(Rgb.hex(0xDFFBFF), emi = 0.3f)
                for (k in 0 until 6) {
                    val a = k / 6f * 2 * PI_F
                    f.with(Xf.t(cos(a) * 0.07f, 0.63f, sin(a) * 0.07f)) { cone(0.022f, 0f, 0.07f + (k % 2) * 0.03f, 5, cap = false) }
                }
                f.paint(Rgb.hex(0x2E6BD6))
                f.lathe(floatArrayOf(0.06f, 0.455f, 0.075f, 0.475f, 0.06f, 0.5f), 10)
            }
            5 -> { // Volt: lightning crest + glowing coil pack
                f.paint(Rgb.hex(0xFFFFFF), emi = 1.2f)
                f.with(Xf.t(0f, 0.68f, 0f)) { zigzag(this) }
                f.paint(Rgb.hex(0x47F0FF), emi = 1.1f)
                for (k in 0 until 3) f.with(Xf.t(0f, 0.34f + k * 0.045f, 0.1f).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, 0.045f, 0.01f, 10, 4) }
            }
            6 -> { // Blaze: fuel tanks + flame nozzle
                f.paint(Rgb.hex(0x6B2A12))
                for (s in floatArrayOf(-1f, 1f)) f.with(Xf.t(s * 0.045f, 0.3f, 0.1f)) { cylinder(0.04f, 0f, 0.17f, 8) }
                f.sway = ARM_R
                f.paint(Rgb.hex(0x3A3F4E))
                f.tube(floatArrayOf(0.15f, 0.3f, -0.03f, 0.15f, 0.29f, -0.16f), 0.018f, 6)
                f.paint(Rgb.hex(0xFFB347), emi = 1.4f)
                f.sphere(0.15f, 0.29f, -0.17f, 0.022f, 6, 4)
                f.sway = BODY
            }
            7 -> { // Titan: horned great-helm and stone pauldrons
                f.paint(Rgb.hex(0x5A6270))
                f.ellipsoid(0f, 0.57f, 0.004f, 0.12f, 0.11f, 0.125f, 10, 4, 0f, 0.6f)
                f.paint(Rgb.hex(0xF2E6D0))
                for (s in floatArrayOf(-1f, 1f)) f.with(Xf.t(s * 0.1f, 0.62f, 0f).mul(Xf.rz(-s * 1.0f))) { cone(0.03f, 0f, 0.13f, 6, cap = false) }
                f.paint(Rgb.hex(0x7A8394))
                for (s in floatArrayOf(-1f, 1f)) f.ellipsoid(s * 0.17f, 0.455f, 0f, 0.08f, 0.055f, 0.08f, 8, 4, 0f, 0.6f)
                f.paint(Rgb.hex(0x9EF7FF), emi = 1.2f)
                f.ellipsoid(0f, 0.545f, -0.105f, 0.06f, 0.01f, 0.01f, 6, 2)
            }
        }
        f.bakeGroundAO(0f, 0.3f, 0.7f)
        return f.build()
    }

    private fun zigzag(f: MeshForge) {
        // flat lightning bolt crest (double sided)
        val pts = floatArrayOf(-0.02f, 0f, 0.03f, 0.05f, -0.005f, 0.05f, 0.04f, 0.11f, -0.035f, 0.045f, 0.0f, 0.045f)
        for (side in floatArrayOf(-1f, 1f)) {
            val base = f.vertexCount
            for (k in 0 until 6) f.vertex(side * 0.004f, pts[k * 2 + 1], pts[k * 2], side, 0f, 0f)
            if (side > 0) { f.tri(base, base + 1, base + 2); f.tri(base + 2, base + 3, base + 1); f.tri(base + 4, base + 5, base) }
            else { f.tri(base, base + 2, base + 1); f.tri(base + 2, base + 1, base + 3); f.tri(base + 4, base, base + 5) }
        }
    }

    private fun star(f: MeshForge, cx: Float, cy: Float, cz: Float, r: Float) {
        val c = f.vertex(cx, cy, cz - 0.006f, 0f, 0f, -1f)
        val base = f.vertexCount
        for (k in 0..10) {
            val a = PI_F / 2 + k * PI_F / 5
            val rr = if (k % 2 == 0) r else r * 0.45f
            f.vertex(cx + cos(a) * rr, cy + sin(a) * rr, cz, 0f, 0f, -1f)
        }
        for (k in 0 until 10) f.tri(c, base + k + 1, base + k)
    }
}
