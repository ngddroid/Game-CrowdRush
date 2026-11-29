package com.ngstudio.crowdrush.world

import com.ngstudio.crowdrush.engine.MeshData
import com.ngstudio.crowdrush.engine.MeshForge
import com.ngstudio.crowdrush.engine.Rgb
import com.ngstudio.crowdrush.engine.Xf
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Brand palette shared by 3D and UI. */
object Pal {
    val MINT = Rgb.hex(0x2FE6C8)
    val MINT_LIGHT = Rgb.hex(0xB8FFF3)
    val CORAL = Rgb.hex(0xFF6B4A)
    val CORAL_DARK = Rgb.hex(0xC73E25)
    val BROW = Rgb.hex(0x3A1A2E)
    val PURPLE = Rgb.hex(0x4B1FA0)
    val PURPLE_DEEP = Rgb.hex(0x2A1257)
    val VIOLET = Rgb.hex(0x7B4DFF)
    val GOLD = Rgb.hex(0xFFC93C)
    val GOLD_DARK = Rgb.hex(0xFF9F1C)
    val PINK = Rgb.hex(0xFF4FA3)
    val SKY = Rgb.hex(0x3DB7FF)
    val LIME = Rgb.hex(0x7CF25B)
    val WHITE = Rgb.WHITE
    val INK = Rgb.hex(0x1B1030)
    val STEEL = Rgb.hex(0x9AA3B5)
    val CREAM = Rgb.hex(0xFFF4E0)
    /** Player team default (sun gold) and enemy faction (violet with magenta glow). */
    val TEAM = Rgb.hex(0xFFC21A)
    val FOE = Rgb.hex(0x8B3BFF)
    val FOE_DARK = Rgb.hex(0x3E1690)
    val FOE_GLOW = Rgb.hex(0xFF4FD8)
}

/** Blaster skin definition (store items). */
data class BlasterSkin(val id: Int, val name: String, val body: Rgb, val trim: Rgb, val wheel: Rgb, val accent: Rgb, val glowTrim: Boolean = false, val tallDome: Boolean = false, val price: Int, val gems: Int = 0)

/** Jelly skin definition (store items). */
data class JellySkin(val id: Int, val name: String, val color: Rgb, val hat: Int, val price: Int, val gems: Int = 0)

object Catalog {
    /** Cannon paint jobs (cosmetic). */
    val blasters = listOf(
        BlasterSkin(0, "Gunmetal", Rgb.hex(0x46506A), Pal.TEAM, Rgb.hex(0x1B1F2B), Pal.TEAM, price = 0),
        BlasterSkin(1, "Jungle Camo", Rgb.hex(0x5B7A3E), Rgb.hex(0xD9C78A), Rgb.hex(0x2C3A1E), Rgb.hex(0xD9C78A), price = 1200),
        BlasterSkin(2, "Desert Storm", Rgb.hex(0xC8A46A), Rgb.hex(0x6B4A2A), Rgb.hex(0x3D2A18), Rgb.hex(0xFF8A3D), price = 2500),
        BlasterSkin(3, "Arctic Ops", Rgb.hex(0xE2E9F2), Rgb.hex(0x3FA9F5), Rgb.hex(0x2E4A66), Rgb.hex(0x3FA9F5), price = 4000),
        BlasterSkin(4, "Crimson Fury", Rgb.hex(0xB3263A), Rgb.hex(0x2B2B2B), Rgb.hex(0x1E1E22), Pal.GOLD, price = 6000),
        BlasterSkin(5, "Navy Steel", Rgb.hex(0x23406E), Rgb.hex(0xFFD166), Rgb.hex(0x12203A), Rgb.hex(0xFFD166), price = 8000),
        BlasterSkin(6, "Bronze Age", Rgb.hex(0x9A6532), Rgb.hex(0xFFE0A3), Rgb.hex(0x4A2C16), Rgb.hex(0x2F7A5A), price = 11000),
        BlasterSkin(7, "Neon Night", Rgb.hex(0x171B2E), Rgb.hex(0x3DE8FF), Rgb.hex(0x0C0E18), Rgb.hex(0xFF4FD8), glowTrim = true, price = 15000),
        BlasterSkin(8, "Toxic", Rgb.hex(0x2A3326), Rgb.hex(0x9DFF3C), Rgb.hex(0x151A12), Rgb.hex(0x9DFF3C), glowTrim = true, price = 20000),
        BlasterSkin(9, "Galaxy", Rgb.hex(0x2B1B5A), Rgb.hex(0xB8A6FF), Rgb.hex(0x15102E), Rgb.hex(0xFFE36B), glowTrim = true, price = 0, gems = 150),
        BlasterSkin(10, "Golden Legend", Rgb.hex(0xE7B12E), Rgb.hex(0xFFF6D6), Rgb.hex(0x6B4A00), Rgb.hex(0xFFFFFF), price = 0, gems = 300),
        BlasterSkin(11, "Inferno", Rgb.hex(0x2A1414), Rgb.hex(0xFF6A1F), Rgb.hex(0x140A0A), Rgb.hex(0xFFB347), glowTrim = true, price = 0, gems = 500),
        // ---- 52 more paint jobs (ids 12–63): military, gems, metals, neon, elements, sports, candy, legendary
        BlasterSkin(12, "Olive Drab", Rgb.hex(0x556B2F), Rgb.hex(0xC8B97A), Rgb.hex(0x2A2F1E), Rgb.hex(0xC8B97A), price = 3000, gems = 0),
        BlasterSkin(13, "Woodland", Rgb.hex(0x3E5B33), Rgb.hex(0x8A6B3E), Rgb.hex(0x20291A), Rgb.hex(0xD9C27A), price = 3500, gems = 0),
        BlasterSkin(14, "Urban Grey", Rgb.hex(0x6F737C), Rgb.hex(0xD8DCE3), Rgb.hex(0x2B2E35), Rgb.hex(0xFFC21A), price = 4000, gems = 0),
        BlasterSkin(15, "Snow Camo", Rgb.hex(0xDDE4EC), Rgb.hex(0x7F8C9A), Rgb.hex(0x3A4350), Rgb.hex(0x3FA9F5), price = 4500, gems = 0),
        BlasterSkin(16, "Tiger Stripe", Rgb.hex(0xC77A2A), Rgb.hex(0x1E1A16), Rgb.hex(0x2A2017), Rgb.hex(0xF2D49B), price = 5000, gems = 0),
        BlasterSkin(17, "Sand Viper", Rgb.hex(0xD2B074), Rgb.hex(0x7A5A2E), Rgb.hex(0x4A3820), Rgb.hex(0x2F7A5A), price = 5500, gems = 0),
        BlasterSkin(18, "Night Ops", Rgb.hex(0x1E2230), Rgb.hex(0x5A6478), Rgb.hex(0x0E1018), Rgb.hex(0x7CF7FF), price = 6000, gems = 0),
        BlasterSkin(19, "Marine Blue", Rgb.hex(0x1F4E8C), Rgb.hex(0xE8EEF6), Rgb.hex(0x13233D), Rgb.hex(0xFF4B5C), price = 6500, gems = 0),
        BlasterSkin(20, "Ruby", Rgb.hex(0xB0122E), Rgb.hex(0xFFD0DA), Rgb.hex(0x3A0A14), Rgb.hex(0xFFE36B), price = 7500, gems = 0),
        BlasterSkin(21, "Sapphire", Rgb.hex(0x1D4ED8), Rgb.hex(0xBFD7FF), Rgb.hex(0x0E1F5C), Rgb.hex(0xFFFFFF), price = 8000, gems = 0),
        BlasterSkin(22, "Emerald", Rgb.hex(0x0F8A5F), Rgb.hex(0xB8F5DA), Rgb.hex(0x083B29), Rgb.hex(0xFFD166), price = 8500, gems = 0),
        BlasterSkin(23, "Amethyst", Rgb.hex(0x7B3FD1), Rgb.hex(0xE3D2FF), Rgb.hex(0x2E1660), Rgb.hex(0xFFC21A), price = 9000, gems = 0),
        BlasterSkin(24, "Topaz", Rgb.hex(0xE59A12), Rgb.hex(0xFFF1C2), Rgb.hex(0x5C3A05), Rgb.hex(0x2EC8FF), price = 9500, gems = 0),
        BlasterSkin(25, "Onyx", Rgb.hex(0x15161A), Rgb.hex(0x9AA3B5), Rgb.hex(0x08080A), Rgb.hex(0xFF4FD8), price = 10000, gems = 0),
        BlasterSkin(26, "Pearl", Rgb.hex(0xF1EDE6), Rgb.hex(0xD7B98E), Rgb.hex(0x8A8378), Rgb.hex(0x9FD8FF), price = 11000, gems = 0),
        BlasterSkin(27, "Obsidian", Rgb.hex(0x241A2E), Rgb.hex(0x8B3BFF), Rgb.hex(0x0C0812), Rgb.hex(0xFF4FD8), glowTrim = true, price = 0, gems = 140),
        BlasterSkin(28, "Chrome", Rgb.hex(0xC8CDD6), Rgb.hex(0xFFFFFF), Rgb.hex(0x5A6070), Rgb.hex(0x2EE6FF), price = 12000, gems = 0),
        BlasterSkin(29, "Titanium", Rgb.hex(0x8E949E), Rgb.hex(0xE6E9EE), Rgb.hex(0x3A3F48), Rgb.hex(0xFF7A1A), price = 12500, gems = 0),
        BlasterSkin(30, "Copper", Rgb.hex(0xB8632E), Rgb.hex(0xFFD2A8), Rgb.hex(0x4A2410), Rgb.hex(0x2F7A5A), price = 13000, gems = 0),
        BlasterSkin(31, "Brass", Rgb.hex(0xC9A13A), Rgb.hex(0xFFF0B8), Rgb.hex(0x5C4612), Rgb.hex(0x8A1C3A), price = 13500, gems = 0),
        BlasterSkin(32, "Gunmetal Gold", Rgb.hex(0x3A3F4E), Rgb.hex(0xFFC21A), Rgb.hex(0x1B1F2B), Rgb.hex(0xFFC21A), price = 14000, gems = 0),
        BlasterSkin(33, "Rose Gold", Rgb.hex(0xD99A8A), Rgb.hex(0xFFE6DA), Rgb.hex(0x6B3A30), Rgb.hex(0xFFFFFF), price = 15000, gems = 0),
        BlasterSkin(34, "Platinum", Rgb.hex(0xDCE2EA), Rgb.hex(0xFFFFFF), Rgb.hex(0x8A93A3), Rgb.hex(0x7B3FD1), glowTrim = true, price = 0, gems = 180),
        BlasterSkin(35, "Cyber Pink", Rgb.hex(0x1A1024), Rgb.hex(0xFF4FD8), Rgb.hex(0x0C0812), Rgb.hex(0x2EE6FF), glowTrim = true, price = 16000, gems = 0),
        BlasterSkin(36, "Laser Lime", Rgb.hex(0x14201A), Rgb.hex(0x9DFF3C), Rgb.hex(0x0A100C), Rgb.hex(0xFF4FD8), glowTrim = true, price = 16500, gems = 0),
        BlasterSkin(37, "Synthwave", Rgb.hex(0x2A1660), Rgb.hex(0xFF7AC8), Rgb.hex(0x120A30), Rgb.hex(0x2EE6FF), glowTrim = true, price = 17000, gems = 0),
        BlasterSkin(38, "Hologram", Rgb.hex(0x2B3A66), Rgb.hex(0x7CF7FF), Rgb.hex(0x141C36), Rgb.hex(0xFFFFFF), glowTrim = true, price = 18000, gems = 0),
        BlasterSkin(39, "Arcade", Rgb.hex(0x101828), Rgb.hex(0xFFE94D), Rgb.hex(0x080C14), Rgb.hex(0xFF4B5C), glowTrim = true, price = 18500, gems = 0),
        BlasterSkin(40, "Glitch", Rgb.hex(0x1E1E2A), Rgb.hex(0x2EFF9A), Rgb.hex(0x0E0E16), Rgb.hex(0xFF2E6B), glowTrim = true, price = 0, gems = 200),
        BlasterSkin(41, "Magma", Rgb.hex(0x3A1410), Rgb.hex(0xFF5A1F), Rgb.hex(0x1A0806), Rgb.hex(0xFFB347), glowTrim = true, price = 20000, gems = 0),
        BlasterSkin(42, "Glacier", Rgb.hex(0xBFE6F5), Rgb.hex(0x4FA9E6), Rgb.hex(0x3A6A8A), Rgb.hex(0xFFFFFF), price = 20500, gems = 0),
        BlasterSkin(43, "Thunderstorm", Rgb.hex(0x2E3550), Rgb.hex(0xFFE94D), Rgb.hex(0x141828), Rgb.hex(0x9FE7FF), glowTrim = true, price = 21000, gems = 0),
        BlasterSkin(44, "Deep Ocean", Rgb.hex(0x0E3A5C), Rgb.hex(0x2ED3D9), Rgb.hex(0x07202F), Rgb.hex(0xFFC21A), price = 21500, gems = 0),
        BlasterSkin(45, "Forest Spirit", Rgb.hex(0x1F5A34), Rgb.hex(0x9DFF3C), Rgb.hex(0x0F2A18), Rgb.hex(0xFFE36B), glowTrim = true, price = 22000, gems = 0),
        BlasterSkin(46, "Desert Sun", Rgb.hex(0xE2A85A), Rgb.hex(0xFF5A1F), Rgb.hex(0x7A4E22), Rgb.hex(0xFFF3B0), price = 22500, gems = 0),
        BlasterSkin(47, "Toxic Sludge", Rgb.hex(0x3A4A1A), Rgb.hex(0xB8FF3C), Rgb.hex(0x1A220C), Rgb.hex(0x9B3BFF), glowTrim = true, price = 0, gems = 220),
        BlasterSkin(48, "Aurora", Rgb.hex(0x1A2E4A), Rgb.hex(0x6BFFB8), Rgb.hex(0x0C1626), Rgb.hex(0xFF7AC8), glowTrim = true, price = 0, gems = 240),
        BlasterSkin(49, "Racing Red", Rgb.hex(0xE0283F), Rgb.hex(0xFFFFFF), Rgb.hex(0x1E1E22), Rgb.hex(0xFFC21A), price = 24000, gems = 0),
        BlasterSkin(50, "Rally Blue", Rgb.hex(0x1E6FE0), Rgb.hex(0xFFE94D), Rgb.hex(0x14284A), Rgb.hex(0xFFFFFF), price = 24500, gems = 0),
        BlasterSkin(51, "Track Orange", Rgb.hex(0xFF7A1A), Rgb.hex(0x1B1F2B), Rgb.hex(0x1B1F2B), Rgb.hex(0xFFFFFF), price = 25000, gems = 0),
        BlasterSkin(52, "Checker", Rgb.hex(0xEDEDED), Rgb.hex(0x15161A), Rgb.hex(0x15161A), Rgb.hex(0xE0283F), price = 26000, gems = 0),
        BlasterSkin(53, "Speed Teal", Rgb.hex(0x16BFA4), Rgb.hex(0xFFFFFF), Rgb.hex(0x07665A), Rgb.hex(0xFF4B5C), price = 27000, gems = 0),
        BlasterSkin(54, "Bumblebee", Rgb.hex(0xFFC21A), Rgb.hex(0x15161A), Rgb.hex(0x15161A), Rgb.hex(0xFFFFFF), price = 28000, gems = 0),
        BlasterSkin(55, "Bubblegum", Rgb.hex(0xFF7AC8), Rgb.hex(0xFFFFFF), Rgb.hex(0x8A1C5A), Rgb.hex(0x7CF7FF), price = 30000, gems = 0),
        BlasterSkin(56, "Mint Choc", Rgb.hex(0x8FE3C2), Rgb.hex(0x5A3A22), Rgb.hex(0x2E1E12), Rgb.hex(0xFFFFFF), price = 31000, gems = 0),
        BlasterSkin(57, "Grape Soda", Rgb.hex(0x8A4FD8), Rgb.hex(0xFFE36B), Rgb.hex(0x3A1A6E), Rgb.hex(0x9DFF3C), price = 32000, gems = 0),
        BlasterSkin(58, "Lemon Ice", Rgb.hex(0xFFE94D), Rgb.hex(0x7CF7FF), Rgb.hex(0x8A7A10), Rgb.hex(0xFF7AC8), price = 33000, gems = 0),
        BlasterSkin(59, "Phoenix", Rgb.hex(0xFF5A1F), Rgb.hex(0xFFE94D), Rgb.hex(0x5A1A08), Rgb.hex(0xFFFFFF), glowTrim = true, price = 0, gems = 320),
        BlasterSkin(60, "Dragon Scale", Rgb.hex(0x1F7A4A), Rgb.hex(0xFFC21A), Rgb.hex(0x0A3A20), Rgb.hex(0xFF4B5C), glowTrim = true, price = 0, gems = 360),
        BlasterSkin(61, "Void Walker", Rgb.hex(0x0C0812), Rgb.hex(0x9B3BFF), Rgb.hex(0x000000), Rgb.hex(0x2EE6FF), glowTrim = true, price = 0, gems = 400),
        BlasterSkin(62, "Royal Crown", Rgb.hex(0x5A1A8A), Rgb.hex(0xFFD84D), Rgb.hex(0x2A0A44), Rgb.hex(0xFFFFFF), glowTrim = true, price = 0, gems = 450),
        BlasterSkin(63, "Diamond Elite", Rgb.hex(0xEAF6FF), Rgb.hex(0x7CF7FF), Rgb.hex(0x8AA3C2), Rgb.hex(0xFFFFFF), glowTrim = true, price = 0, gems = 500),
    )

    /** Squad uniforms: [JellySkin.color] tints the troops, [JellySkin.hat] picks the head gear. */
    val jellies = listOf(
        JellySkin(0, "Sun Squad", Pal.TEAM, 0, 0),
        JellySkin(1, "Lime Ops", Rgb.hex(0x6BE34A), 0, 800),
        JellySkin(2, "Blaze Unit", Rgb.hex(0xFF7A1A), 0, 1500),
        JellySkin(3, "Arctic Wolves", Rgb.hex(0xEAF2FA), 1, 2500),
        JellySkin(4, "Shadow Ops", Rgb.hex(0x3A4052), 1, 3500),
        JellySkin(5, "Teal Strike", Rgb.hex(0x1ED6B4), 0, 4500),
        JellySkin(6, "Rose Brigade", Rgb.hex(0xFF5FA2), 3, 6000),
        JellySkin(7, "Royal Guard", Rgb.hex(0xF4F0FF), 2, 9000),
        JellySkin(8, "Desert Rats", Rgb.hex(0xD8B47A), 1, 12000),
        JellySkin(9, "Copper Core", Rgb.hex(0xD07A3A), 3, 15000),
        JellySkin(10, "Golden Elite", Rgb.hex(0xFFD84D), 2, 0, gems = 120),
        JellySkin(11, "Cyber Squad", Rgb.hex(0x7CF7FF), 4, 0, gems = 220),
    )

    /** Trails: colour of the sparkle trail behind launched jellies. */
    data class Trail(val id: Int, val name: String, val color: Rgb, val shape: Int, val price: Int, val gems: Int = 0)

    val trails = listOf(
        Trail(0, "None", Rgb.WHITE, -1, 0),
        Trail(1, "Sparkle Dust", Rgb.hex(0xFFF3A0), 2, 1500),
        Trail(2, "Bubble Stream", Rgb.hex(0xBDEBFF), 1, 3000),
        Trail(3, "Candy Hearts", Rgb.hex(0xFF7AB8), 0, 5000),
        Trail(4, "Mint Mist", Pal.MINT_LIGHT, 5, 7000),
        Trail(5, "Ember Sparks", Rgb.hex(0xFF9A3C), 2, 10000),
        Trail(6, "Rainbow Ribbon", Rgb.hex(0xFF6BD5), 2, 0, gems = 100),
        Trail(7, "Star Shower", Rgb.hex(0xFFE36B), 2, 0, gems = 180),
    )
}

/**
 * All character / object models, built procedurally with [MeshForge].
 * Model space: y up, ground at y = 0. Jellies & Blaster face −z; enemies & fort face +z.
 */
object Models {
    private const val PI_F = PI.toFloat()

    /** Two cartoon eyes. dir = -1 faces −z, +1 faces +z. Pupils are painted by vertex colour. */
    fun eyes(f: MeshForge, sep: Float, y: Float, z: Float, rx: Float, ry: Float, dir: Float, pupil: Rgb = Pal.INK) {
        for (s in floatArrayOf(-1f, 1f)) {
            val start = f.vertexCount
            f.paint(Rgb.WHITE)
            f.ellipsoid(s * sep, y, z, rx, ry, rx * 0.65f, 8, 6)
            // recolour the front-most vertices as the pupil
            recolorFront(f, start, z, dir, rx * 0.42f, pupil)
        }
    }

    private fun recolorFront(f: MeshForge, from: Int, zc: Float, dir: Float, depth: Float, c: Rgb) {
        for (i in from until f.vertexCount) {
            if ((f.pos(i, 2) - zc) * dir > depth) f.recolor(i, c)
        }
    }

    // ---------------------------------------------------------------- blaster (player launcher)
    fun blasterDome(tall: Boolean): MeshData {
        val f = MeshForge()
        f.paint(Rgb(0.85f, 0.95f, 1f), emi = 0.15f)
        if (tall) f.ellipsoid(0f, 1.38f, 0f, 0.5f, 0.6f, 0.5f, 18, 12) else f.sphere(0f, 1.36f, 0f, 0.5f, 18, 12)
        return f.build()
    }

    fun wheel(): MeshData {
        val f = MeshForge()
        f.paint(Rgb(0.95f, 0.95f, 0.95f), mask = 1f)
        f.with(Xf.rz(PI_F / 2)) {
            lathe(floatArrayOf(0.2f, -0.1f, 0.25f, -0.09f, 0.27f, -0.05f, 0.27f, 0.05f, 0.25f, 0.09f, 0.2f, 0.1f), 14, capBottom = true, capTop = true)
        }
        f.paint(Pal.GOLD, emi = 0.1f)
        for (s in floatArrayOf(-1f, 1f)) f.with(Xf.t(s * 0.1f, 0f, 0f).mul(Xf.rz(PI_F / 2))) { cylinder(0.1f, -0.015f, 0.015f, 10) }
        // tread bumps so rotation reads
        f.paint(Rgb(0.6f, 0.6f, 0.6f), mask = 1f)
        for (k in 0 until 8) {
            val a = k / 8f * 2 * PI_F
            f.with(Xf.t(0f, cos(a) * 0.265f, sin(a) * 0.265f)) { roundedBox(0f, 0f, 0f, 0.09f, 0.025f, 0.03f, 0.012f, 1) }
        }
        return f.build()
    }

    // ---------------------------------------------------------------- fort (enemy base), styled per rival faction
    /** Default (Grump Legion) palette, kept for effects that have no faction at hand. */
    val FORT_WALL = Rgb.hex(0x6E4BB0)
    val FORT_STONE = Rgb.hex(0x52398A)
    val FORT_ROOF = Rgb.hex(0x9A3BFF)

    private fun t(x: Float, y: Float, z: Float) = Xf.t(x, y, z)

    /**
     * Gatehouse keep of the rival citadel (the hit target). Faces +z. Same footprint for every faction (gate, HP
     * plaque, eyes); colours, crenellations and the crown piece follow [fa]. The portcullis is [fortGate].
     */
    /** Keep of the rival citadel: one design per faction (see [Citadels]). */
    fun fortKeep(fa: Faction = Factions.get(0)): MeshData = Citadels.keep(fa)

    /** The original gatehouse keep (Grump Legion). */
    fun fortKeepClassic(fa: Faction): MeshData {
        val f = MeshForge()
        // plinth
        f.paint(fa.dark)
        f.roundedBox(0f, 0.3f, 0f, 3.0f, 0.3f, 1.75f, 0.15f, 2)
        // main block with a vertical light gradient
        f.paint(fa.wall)
        val g0 = f.vertexCount
        f.roundedBox(0f, 1.95f, 0f, 2.25f, 1.45f, 1.3f, 0.2f, 2)
        f.gradientY(0.5f, 3.4f, 0.8f, 1.12f, g0)
        // raised stone bricks on the facade (skip the gate)
        val rng = java.util.Random(7)
        for (row in 0 until 4) for (col in 0 until 6) {
            val x = -1.9f + col * 0.76f + (if (row % 2 == 0) 0.19f else -0.19f)
            if (x > 2.0f || x < -2.0f) continue
            if (row <= 2 && kotlin.math.abs(x) < 1.05f) continue
            f.paint(fa.stone.scale(0.9f + rng.nextFloat() * 0.25f))
            f.roundedBox(x, 0.78f + row * 0.62f, 1.3f, 0.33f, 0.25f, 0.05f, 0.05f, 1)
        }
        // gate arch frame and dark recess
        f.paint(fa.accent, emi = 0.12f)
        f.with(t(0f, 1.2f, 1.33f)) { torus(0f, 0f, 0f, 0.98f, 0.11f, 18, 5, 0f, PI_F) }
        for (sx in floatArrayOf(-0.98f, 0.98f)) f.roundedBox(sx, 0.85f, 1.33f, 0.11f, 0.38f, 0.11f, 0.05f, 1)
        f.paint(Pal.INK)
        f.roundedBox(0f, 0.95f, 1.27f, 0.88f, 0.55f, 0.06f, 0.06f, 1)
        f.with(t(0f, 1.2f, 1.27f)) { ellipsoid(0f, 0f, 0f, 0.88f, 0.86f, 0.06f, 14, 6, 0f, 0.5f) }
        // angry window eyes with glowing pupils + brows
        for (s in floatArrayOf(-1f, 1f)) {
            f.paint(Pal.INK)
            f.with(t(s * 1.45f, 2.55f, 1.31f).mul(Xf.rz(s * 0.3f))) { roundedBox(0f, 0f, 0f, 0.42f, 0.2f, 0.06f, 0.08f, 1) }
            f.paint(fa.glow, emi = 1.5f)
            f.sphere(s * 1.36f, 2.5f, 1.36f, 0.12f, 8, 6)
            f.paint(fa.dark)
            f.with(t(s * 1.45f, 2.92f, 1.33f).mul(Xf.rz(-s * 0.35f))) { roundedBox(0f, 0f, 0f, 0.5f, 0.08f, 0.08f, 0.04f, 1) }
        }
        // overhanging crown band
        f.paint(fa.stone.scale(0.85f))
        f.roundedBox(0f, 3.5f, 0f, 2.45f, 0.17f, 1.5f, 0.08f, 1)
        f.paint(fa.accent, emi = 0.1f)
        f.roundedBox(0f, 3.33f, 1.49f, 2.4f, 0.04f, 0.04f, 0.02f, 1)
        crenels(f, fa, 2.1f, 1.25f)
        // HP plaque on the crown (the HP number is drawn on it)
        f.paint(fa.accent, emi = 0.15f)
        f.roundedBox(0f, 3.52f, 1.6f, 0.95f, 0.3f, 0.05f, 0.08f, 1)
        f.paint(Rgb.hex(0x120C22))
        f.roundedBox(0f, 3.52f, 1.64f, 0.86f, 0.23f, 0.04f, 0.06f, 1)
        crownPiece(f, fa)
        f.bakeGroundAO(0f, 0.7f, 0.65f)
        return f.build()
    }

    /** Battlements along the front and back edge of the keep crown, shaped per faction. */
    private fun crenels(f: MeshForge, fa: Faction, halfX: Float, z: Float) {
        for (k in 0 until 6) {
            val x = -halfX + k * (halfX * 2f / 5f)
            for (zz in floatArrayOf(z, -z)) when (fa.roof) {
                RoofStyle.SPIKE -> { f.paint(fa.dark); f.with(t(x, 3.67f, zz)) { cone(0.13f, 0f, 0.55f, 5) } }
                RoofStyle.BONE -> { f.paint(fa.accent); f.with(t(x, 3.67f, zz).mul(Xf.rz(if (k % 2 == 0) 0.25f else -0.25f))) { cone(0.08f, 0f, 0.5f, 5) } }
                RoofStyle.NEST -> { f.paint(fa.stone.scale(1.1f)); f.with(t(x, 3.67f, zz)) { cylinder(0.12f, 0f, 0.42f, 6) }; f.with(t(x, 4.09f, zz)) { cone(0.12f, 0f, 0.14f, 6) } }
                RoofStyle.CANDY -> { f.paint(if (k % 2 == 0) fa.roofColor else fa.accent); f.sphere(x, 3.82f, zz, 0.18f, 8, 5) }
                RoofStyle.PAGODA -> { f.paint(fa.roofColor); f.with(t(x, 3.72f, zz)) { cone(0.22f, 0f, 0.22f, 4) } }
                else -> { f.paint(fa.wall.scale(1.08f)); f.roundedBox(x, 3.85f, zz, 0.24f, 0.2f, 0.22f, 0.06f, 1) }
            }
        }
    }

    /** The emblem on top of the keep: tells the factions apart at a glance. */
    private fun crownPiece(f: MeshForge, fa: Faction) {
        val y = 3.67f
        when (fa.roof) {
            RoofStyle.SPIRE -> {
                f.paint(Rgb.hex(0x3A3F4E)); f.cylinder(0.05f, 3.6f, 5.4f, 6)
                f.paint(fa.glow, emi = 1.3f); f.with(t(0f, 4.3f, 0.2f)) { ellipsoid(0f, 0f, 0f, 0.34f, 0.5f, 0.34f, 8, 6) }
                f.paint(fa.accent, emi = 0.2f); f.with(t(0f, 4.3f, 0.2f).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, 0.42f, 0.05f, 16, 4) }
            }
            RoofStyle.CRENEL -> { // square watchtower with a war banner
                f.paint(fa.stone); f.roundedBox(0f, y + 0.6f, -0.2f, 0.6f, 0.6f, 0.6f, 0.06f, 1)
                f.paint(fa.roofColor); f.with(t(0f, y + 1.2f, -0.2f)) { lathe(floatArrayOf(0.78f, 0f, 0.001f, 0.9f), 4, capBottom = true) }
                f.paint(Rgb.hex(0xDADFE8)); f.cylinder(0.035f, y + 1.9f, y + 3.0f, 5)
                f.paint(fa.roofColor); f.with(t(0f, 0f, -0.2f)) { wallQuad(0.03f, y + 2.45f, 0.75f, y + 2.95f, 0f) }
                f.with(t(0f, 0f, -0.2f).mul(Xf.ry(PI_F))) { wallQuad(-0.75f, y + 2.45f, -0.03f, y + 2.95f, 0f) }
            }
            RoofStyle.ICE -> { // great ice crystal
                f.paint(fa.wall.mix(Rgb.WHITE, 0.3f), emi = 0.35f)
                f.with(t(0f, y + 0.9f, 0f).mul(Xf.rz(0.08f))) { lathe(floatArrayOf(0.001f, -0.9f, 0.42f, 0f, 0.001f, 1.5f), 6, capBottom = false) }
                f.paint(fa.glow, emi = 1.0f)
                for (s in floatArrayOf(-1f, 1f)) f.with(t(s * 0.55f, y + 0.5f, 0f).mul(Xf.rz(-s * 0.5f))) { lathe(floatArrayOf(0.001f, -0.4f, 0.18f, 0f, 0.001f, 0.7f), 5) }
            }
            RoofStyle.ONION -> { // golden onion dome
                f.paint(fa.wall.scale(1.05f)); f.with(t(0f, y, 0f)) { cylinder(0.85f, 0f, 0.5f, 16) }
                f.paint(fa.roofColor)
                val g = f.vertexCount
                f.with(t(0f, y + 0.5f, 0f)) { lathe(floatArrayOf(0.85f, 0f, 1.0f, 0.4f, 0.85f, 0.9f, 0.4f, 1.35f, 0.08f, 1.75f, 0.001f, 1.85f), 16, capBottom = true) }
                f.gradientY(y + 0.5f, y + 2.35f, 0.85f, 1.2f, g)
                f.paint(fa.accent, emi = 0.25f); f.cylinder(0.03f, y + 2.3f, y + 2.75f, 5); f.sphere(0f, y + 2.8f, 0f, 0.09f, 8, 5)
            }
            RoofStyle.SPIKE -> { // horned ember skull
                f.paint(fa.dark); f.sphere(0f, y + 0.55f, 0.1f, 0.6f, 12, 8)
                f.paint(fa.glow, emi = 1.6f); for (s in floatArrayOf(-1f, 1f)) f.sphere(s * 0.22f, y + 0.62f, 0.62f, 0.11f, 8, 5)
                f.paint(fa.stone.scale(1.3f))
                for (s in floatArrayOf(-1f, 1f)) f.with(t(s * 0.45f, y + 0.85f, 0.1f).mul(Xf.rz(-s * 0.9f))) { cone(0.16f, 0f, 0.9f, 6) }
            }
            RoofStyle.PAGODA -> { // two-tier pagoda pavilion
                f.paint(fa.wall); f.roundedBox(0f, y + 0.45f, -0.1f, 0.75f, 0.45f, 0.75f, 0.06f, 1)
                f.paint(fa.roofColor)
                f.with(t(0f, y + 0.9f, -0.1f)) { lathe(floatArrayOf(1.35f, 0.05f, 1.15f, 0.18f, 0.6f, 0.5f, 0.001f, 0.6f), 4, capBottom = true) }
                f.with(t(0f, y + 1.5f, -0.1f)) { lathe(floatArrayOf(0.85f, 0.03f, 0.7f, 0.12f, 0.35f, 0.38f, 0.001f, 0.45f), 4, capBottom = true) }
                f.paint(fa.accent, emi = 0.25f); f.with(t(0f, y + 1.95f, -0.1f)) { cone(0.07f, 0f, 0.5f, 6) }
            }
            RoofStyle.BONE -> { // giant skull with glowing sockets
                f.paint(fa.accent.mix(Rgb.WHITE, 0.4f)); f.ellipsoid(0f, y + 0.65f, 0.15f, 0.7f, 0.62f, 0.62f, 12, 8)
                f.ellipsoid(0f, y + 0.18f, 0.45f, 0.42f, 0.2f, 0.3f, 10, 5)
                f.paint(Pal.INK); for (s in floatArrayOf(-1f, 1f)) f.sphere(s * 0.25f, y + 0.7f, 0.66f, 0.15f, 8, 5)
                f.paint(fa.glow, emi = 1.6f); for (s in floatArrayOf(-1f, 1f)) f.sphere(s * 0.25f, y + 0.7f, 0.74f, 0.07f, 6, 4)
            }
            RoofStyle.DISH -> { // radar dish + antenna
                f.paint(fa.stone); f.with(t(0f, y, 0f)) { cylinder(0.5f, 0f, 0.4f, 12) }
                f.paint(Rgb.hex(0xD8DEE8)); f.with(t(0f, y + 1.05f, 0f).mul(Xf.rx(-0.6f))) { ellipsoid(0f, 0f, 0f, 0.85f, 0.18f, 0.85f, 14, 5, 0f, 0.55f) }
                f.paint(fa.dark); f.cylinder(0.05f, y + 0.4f, y + 2.4f, 6)
                f.paint(fa.glow, emi = 1.6f); f.sphere(0f, y + 2.45f, 0f, 0.12f, 8, 5)
                f.paint(fa.roofColor, emi = 0.9f); f.roundedBox(0f, y + 0.2f, 0.5f, 0.45f, 0.06f, 0.02f, 0.02f, 1)
            }
            RoofStyle.NEST -> { // ship mast with crow's nest and jolly flag
                f.paint(fa.stone.scale(0.9f)); f.cylinder(0.09f, y, y + 3.2f, 6)
                f.paint(fa.wall); f.with(t(0f, y + 2.2f, 0f)) { lathe(floatArrayOf(0.42f, 0f, 0.5f, 0.38f, 0.001f, 0.38f), 10, capBottom = true) }
                f.paint(Rgb.hex(0x1E1A24)); f.with(t(0f, 0f, 0f)) { wallQuad(0.09f, y + 2.7f, 0.95f, y + 3.2f, 0f) }
                f.with(Xf.ry(PI_F)) { wallQuad(-0.95f, y + 2.7f, -0.09f, y + 3.2f, 0f) }
                f.paint(fa.accent); f.sphere(0.5f, y + 2.95f, 0.03f, 0.1f, 6, 4)
            }
            RoofStyle.CANDY -> { // big swirl lollipop
                f.paint(fa.accent); f.cylinder(0.06f, y, y + 1.6f, 6)
                f.paint(fa.roofColor); f.with(t(0f, y + 2.1f, 0f).mul(Xf.rx(PI_F / 2))) { cylinder(0.65f, -0.16f, 0.16f, 18) }
                f.paint(fa.glow, emi = 0.25f)
                for (r in floatArrayOf(0.25f, 0.5f)) f.with(t(0f, y + 2.1f, 0.17f)) { torus(0f, 0f, 0f, r, 0.05f, 16, 4) }
            }
        }
    }

    /** Portcullis for the gate arch (drawn at the keep position, offset down when the gate is open). */
    fun fortGate(fa: Faction = Factions.get(0)): MeshData = Citadels.gate(fa)

    fun fortGateClassic(fa: Faction): MeshData {
        val f = MeshForge()
        f.paint(if (fa.roof == RoofStyle.NEST) fa.stone.scale(0.8f) else Rgb.hex(0x2B2F3D))
        for (k in 0 until 5) f.roundedBox(-0.7f + k * 0.35f, 1.15f, 1.29f, 0.05f, 0.75f, 0.05f, 0.02f, 1)
        for (k in 0 until 3) f.roundedBox(0f, 0.65f + k * 0.42f, 1.31f, 0.86f, 0.045f, 0.05f, 0.02f, 1)
        f.paint(fa.glow, emi = 1.0f)
        for (k in 0 until 5) f.with(t(-0.7f + k * 0.35f, 0.38f, 1.29f).mul(Xf.rx(PI_F))) { cone(0.06f, 0f, 0.16f, 5) }
        return f.build()
    }

    /** Spawner tower flanking the keep: round or square body with the faction's roof. */
    fun fortTower(fa: Faction = Factions.get(0)): MeshData = Citadels.tower(fa)

    fun fortTowerClassic(fa: Faction): MeshData {
        val f = MeshForge()
        val sq = fa.squareTowers
        f.paint(fa.dark)
        if (sq) f.roundedBox(0f, 0.17f, 0f, 0.95f, 0.17f, 0.95f, 0.08f, 1) else f.cylinder(0.95f, 0f, 0.35f, 16)
        f.paint(fa.stone)
        val g0 = f.vertexCount
        if (sq) {
            f.roundedBox(0f, 2.0f, 0f, 0.76f, 1.7f, 0.76f, 0.1f, 1)
            f.roundedBox(0f, 3.75f, 0f, 0.9f, 0.16f, 0.9f, 0.06f, 1)
        } else f.lathe(floatArrayOf(0.85f, 0.3f, 0.8f, 1.0f, 0.72f, 3.4f, 0.9f, 3.55f, 0.92f, 3.85f, 0.001f, 3.85f), 16, capBottom = false)
        f.gradientY(0.3f, 3.85f, 0.82f, 1.12f, g0)
        f.bakeGroundAO(0f, 0.9f, 0.68f)
        // accent bands
        f.paint(fa.accent, emi = 0.12f)
        for (y in floatArrayOf(1.0f, 2.3f)) {
            if (sq) f.roundedBox(0f, y, 0f, 0.79f, 0.04f, 0.79f, 0.02f, 1)
            else f.with(t(0f, y, 0f).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, 0.79f - (y - 1f) * 0.03f, 0.045f, 18, 4) }
        }
        // battlement teeth (domed and candy roofs sit on a plain rim)
        if (fa.roof != RoofStyle.ONION && fa.roof != RoofStyle.CANDY && fa.roof != RoofStyle.PAGODA) {
            f.paint(fa.wall.scale(1.05f))
            for (k in 0 until 8) {
                val a = k / 8f * 2 * PI_F
                val rr = if (sq) 0.82f / maxOf(kotlin.math.abs(cos(a)), kotlin.math.abs(sin(a))).coerceAtLeast(0.7f) * 0.85f else 0.86f
                f.with(t(cos(a) * rr, 4.0f, sin(a) * rr)) { roundedBox(0f, 0f, 0f, 0.16f, 0.17f, 0.16f, 0.05f, 1) }
            }
        }
        // glowing slit windows (front and sides)
        for (a in floatArrayOf(PI_F / 2, PI_F / 2 - 0.9f, PI_F / 2 + 0.9f)) {
            val rr = if (sq) 0.77f else 0.74f
            val x = cos(a) * rr; val z = sin(a) * rr
            f.paint(Pal.INK)
            f.with(t(x, 2.85f, z).mul(Xf.ry(PI_F / 2 - a))) { roundedBox(0f, 0f, 0f, 0.1f, 0.3f, 0.05f, 0.04f, 1) }
            f.paint(fa.glow, emi = 1.2f)
            f.with(t(x * 1.03f, 2.8f, z * 1.03f).mul(Xf.ry(PI_F / 2 - a))) { roundedBox(0f, 0f, 0f, 0.05f, 0.2f, 0.03f, 0.02f, 1) }
        }
        towerRoof(f, fa, 0f, 3.95f, 0f, 1.0f, sq)
        return f.build()
    }

    /** Roof of a tower whose top rim is at [y] with radius [r] (square towers get 4-sided roofs). */
    private fun towerRoof(f: MeshForge, fa: Faction, x: Float, y: Float, z: Float, r: Float, square: Boolean) {
        val seg = if (square) 4 else 16
        when (fa.roof) {
            RoofStyle.SPIRE -> {
                f.paint(fa.roofColor)
                val g = f.vertexCount
                f.with(t(x, y, z)) { lathe(floatArrayOf(r * 1.08f, 0f, r * 0.98f, 0.17f, r * 0.5f, 1.0f, r * 0.1f, 1.6f, 0.001f, 1.65f), seg, capBottom = true) }
                f.gradientY(y, y + 1.65f, 0.75f, 1.15f, g)
                f.paint(fa.glow, emi = 1.3f); f.sphere(x, y + 1.73f, z, 0.15f * r, 8, 6)
            }
            RoofStyle.CRENEL -> {
                f.paint(fa.stone.scale(0.9f)); f.with(t(x, y, z)) { cylinder(r * 0.7f, 0f, 0.1f, seg) }
                f.paint(Rgb.hex(0xDADFE8)); f.cylinder(0.03f, y, y + 1.3f, 5)
                f.paint(fa.roofColor)
                f.with(t(x, 0f, z)) { wallQuad(0.03f, y + 0.85f, 0.6f * r, y + 1.28f, 0f) }
                f.with(t(x, 0f, z).mul(Xf.ry(PI_F))) { wallQuad(-0.6f * r, y + 0.85f, -0.03f, y + 1.28f, 0f) }
            }
            RoofStyle.ICE -> {
                f.paint(fa.roofColor)
                val g = f.vertexCount
                f.with(t(x, y, z)) { lathe(floatArrayOf(r * 1.02f, 0f, r * 0.55f, 0.9f, r * 0.12f, 2.2f, 0.001f, 2.4f), 10, capBottom = true) }
                f.gradientY(y, y + 2.4f, 0.8f, 1.25f, g)
                f.paint(Rgb.WHITE); f.with(t(x, y + 0.05f, z).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, r * 0.98f, 0.1f, 14, 4) }
                f.paint(fa.glow, emi = 1.2f); f.with(t(x, y + 2.4f, z)) { lathe(floatArrayOf(0.001f, 0f, 0.1f, 0.15f, 0.001f, 0.45f), 5) }
            }
            RoofStyle.ONION -> {
                f.paint(fa.roofColor)
                val g = f.vertexCount
                f.with(t(x, y, z)) { lathe(floatArrayOf(r * 0.85f, 0f, r * 1.05f, 0.35f, r * 0.9f, 0.8f, r * 0.45f, 1.2f, r * 0.08f, 1.55f, 0.001f, 1.62f), seg, capBottom = true) }
                f.gradientY(y, y + 1.62f, 0.85f, 1.2f, g)
                f.paint(fa.accent, emi = 0.25f); f.cylinder(0.025f, y + 1.55f, y + 1.95f, 5); f.sphere(x, y + 2.0f, z, 0.08f, 6, 4)
            }
            RoofStyle.SPIKE -> {
                f.paint(fa.dark); f.with(t(x, y, z)) { cylinder(r * 0.8f, 0f, 0.12f, seg) }
                f.paint(fa.stone.scale(1.25f))
                for (k in 0 until 6) {
                    val a = k / 6f * 2 * PI_F
                    f.with(t(x + cos(a) * r * 0.55f, y + 0.1f, z + sin(a) * r * 0.55f).mul(Xf.rz(-cos(a) * 0.3f)).mul(Xf.rx(sin(a) * 0.3f))) { cone(0.13f, 0f, 0.9f, 5) }
                }
                f.paint(fa.glow, emi = 1.5f); f.with(t(x, y + 0.13f, z).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, r * 0.55f, 0.05f, 12, 3) }
            }
            RoofStyle.PAGODA -> {
                f.paint(fa.roofColor)
                f.with(t(x, y, z)) { lathe(floatArrayOf(r * 1.4f, 0.05f, r * 1.15f, 0.2f, r * 0.55f, 0.55f, 0.001f, 0.62f), 4, capBottom = true) }
                f.with(t(x, y + 0.6f, z)) { lathe(floatArrayOf(r * 0.95f, 0.03f, r * 0.75f, 0.14f, r * 0.35f, 0.4f, 0.001f, 0.46f), 4, capBottom = true) }
                f.paint(fa.accent, emi = 0.25f); f.with(t(x, y + 1.04f, z)) { cone(0.06f, 0f, 0.45f, 5) }
            }
            RoofStyle.BONE -> {
                f.paint(fa.roofColor)
                f.with(t(x, y, z).mul(Xf.rz(0.12f))) { lathe(floatArrayOf(r * 1.05f, 0f, r * 0.6f, 0.8f, r * 0.15f, 1.6f, 0.001f, 1.75f), 7, capBottom = true) }
                f.paint(fa.accent.mix(Rgb.WHITE, 0.4f))
                for (k in 0 until 4) {
                    val a = k / 4f * 2 * PI_F + 0.4f
                    f.with(t(x + cos(a) * r * 0.75f, y + 0.25f, z + sin(a) * r * 0.75f).mul(Xf.rz(-cos(a) * 0.9f)).mul(Xf.rx(sin(a) * 0.9f))) { cone(0.07f, 0f, 0.55f, 5) }
                }
                f.sphere(x + 0.2f, y + 1.7f, z, 0.17f, 8, 5)
            }
            RoofStyle.DISH -> {
                f.paint(fa.stone.scale(1.1f)); f.with(t(x, y, z)) { ellipsoid(0f, 0f, 0f, r * 0.85f, 0.55f, r * 0.85f, 12, 5, 0f, 0.5f) }
                f.paint(fa.dark); f.cylinder(0.04f, y + 0.4f, y + 1.6f, 5)
                f.paint(fa.glow, emi = 1.6f); f.sphere(x, y + 1.65f, z, 0.09f, 6, 4)
                f.paint(fa.roofColor, emi = 1.0f); f.with(t(x, y + 0.08f, z).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, r * 0.86f, 0.035f, 14, 3) }
            }
            RoofStyle.NEST -> {
                f.paint(fa.stone.scale(0.85f)); f.with(t(x, y, z)) { cylinder(0.08f, 0f, 1.5f, 6) }
                f.paint(fa.wall); f.with(t(x, y + 0.9f, z)) { lathe(floatArrayOf(r * 0.38f, 0f, r * 0.45f, 0.3f, 0.001f, 0.3f), 8, capBottom = true) }
                f.paint(fa.roofColor)
                f.with(t(x, 0f, z)) { wallQuad(0.08f, y + 1.15f, 0.62f, y + 1.48f, 0f) }
                f.with(t(x, 0f, z).mul(Xf.ry(PI_F))) { wallQuad(-0.62f, y + 1.15f, -0.08f, y + 1.48f, 0f) }
            }
            RoofStyle.CANDY -> {
                f.paint(fa.accent); f.with(t(x, y, z)) { lathe(floatArrayOf(r * 0.95f, 0f, r * 1.05f, 0.18f, r * 0.6f, 0.4f, 0.001f, 0.45f), seg, capBottom = true) }
                f.paint(fa.roofColor); f.sphere(x, y + 0.95f, z, r * 0.55f, 12, 8)
                f.paint(fa.glow, emi = 0.2f); f.with(t(x, y + 0.95f, z).mul(Xf.rz(0.5f))) { torus(0f, 0f, 0f, r * 0.56f, 0.06f, 16, 4) }
            }
        }
    }

    /**
     * Citadel curtain wall behind the keep, spanning both banks (static, baked into the arena dressing).
     * Local origin at the wall centre, faces +z.
     */
    fun citadelWall(f: MeshForge, fa: Faction = Factions.get(0)) = Citadels.wall(f, fa)

    fun citadelWallClassic(f: MeshForge, fa: Faction) {
        val halfLen = 11f
        // wall body
        f.paint(fa.wall.scale(0.95f))
        val g0 = f.vertexCount
        f.roundedBox(0f, 1.7f, 0f, halfLen, 1.7f, 0.85f, 0.18f, 2)
        f.gradientY(0f, 3.4f, 0.74f, 1.08f, g0)
        f.paint(fa.dark)
        f.roundedBox(0f, 0.25f, 0.15f, halfLen + 0.1f, 0.25f, 0.95f, 0.1f, 1)
        // walkway cap + battlements on the front edge
        f.paint(fa.stone.scale(0.9f))
        f.roundedBox(0f, 3.45f, 0f, halfLen + 0.1f, 0.12f, 0.98f, 0.06f, 1)
        var x = -halfLen + 0.45f
        var k = 0
        while (x < halfLen) {
            when (fa.roof) {
                RoofStyle.SPIKE -> { f.paint(fa.dark); f.with(t(x, 3.57f, 0.72f)) { cone(0.12f, 0f, 0.5f, 5) } }
                RoofStyle.CANDY -> { f.paint(if (k % 2 == 0) fa.roofColor else fa.accent); f.sphere(x, 3.72f, 0.72f, 0.17f, 6, 4) }
                RoofStyle.NEST -> { f.paint(fa.stone.scale(1.1f)); f.with(t(x, 3.57f, 0.72f)) { cylinder(0.13f, 0f, 0.45f, 6) } }
                else -> { f.paint(fa.wall.scale(1.1f)); f.roundedBox(x, 3.75f, 0.72f, 0.24f, 0.2f, 0.2f, 0.06f, 1) }
            }
            x += 0.9f; k++
        }
        // brick rows on the face
        val rng = java.util.Random(11)
        for (row in 0 until 3) {
            var bx = -halfLen + 0.5f + (if (row % 2 == 0) 0f else 0.4f)
            while (bx < halfLen - 0.3f) {
                f.paint(fa.stone.scale(0.88f + rng.nextFloat() * 0.25f))
                f.roundedBox(bx, 0.85f + row * 0.85f, 0.86f, 0.34f, 0.3f, 0.04f, 0.05f, 1)
                bx += 0.82f
            }
        }
        // towers on the wall and corner bastions, all wearing the faction roof
        for (s in floatArrayOf(-1f, 1f)) {
            f.paint(fa.stone)
            f.roundedBox(s * 6.4f, 2.4f, 0.1f, 0.95f, 2.4f, 1.05f, 0.14f, 1)
            f.paint(fa.accent, emi = 0.12f)
            f.roundedBox(s * 6.4f, 4.86f, 0.1f, 1.05f, 0.08f, 1.15f, 0.04f, 1)
            towerRoof(f, fa, s * 6.4f, 4.9f, 0.1f, 1.0f, true)
            f.paint(fa.glow, emi = 1.2f)
            f.roundedBox(s * 6.4f, 3.3f, 1.16f, 0.12f, 0.35f, 0.03f, 0.03f, 1)
            // bastion
            f.paint(fa.stone.scale(0.95f))
            if (fa.squareTowers) f.roundedBox(s * (halfLen + 0.4f), 2.25f, 0f, 1.45f, 2.25f, 1.45f, 0.12f, 1)
            else f.with(t(s * (halfLen + 0.4f), 0f, 0f)) { lathe(floatArrayOf(1.6f, 0f, 1.5f, 0.4f, 1.35f, 4.0f, 1.55f, 4.15f, 1.55f, 4.5f, 0.001f, 4.5f), 16) }
            towerRoof(f, fa, s * (halfLen + 0.4f), 4.5f, 0f, 1.6f, fa.squareTowers)
            // hanging banners (sway from the bottom)
            for (bxp in floatArrayOf(3.4f, 8.8f)) {
                val bxx = s * bxp
                f.paint(fa.roofColor.scale(0.92f))
                f.sway = 0f
                val b = f.vertexCount
                f.wallQuad(bxx - 0.42f, 1.0f, bxx + 0.42f, 3.25f, 0.9f)
                f.swayByHeight(3.25f, 1.0f, 0.22f, b)
                f.paint(fa.accent, emi = 0.25f)
                val b2 = f.vertexCount
                f.with(t(bxx, 2.4f, 0.91f)) { sphere(0f, 0f, 0f, 0.18f, 8, 4) }
                f.swayByHeight(3.25f, 1.0f, 0.12f, b2)
                f.paint(fa.accent, emi = 0.1f)
                f.roundedBox(bxx, 3.28f, 0.92f, 0.5f, 0.05f, 0.04f, 0.02f, 1)
            }
        }
        f.sway = 0f
    }

    fun flag(fa: Faction = Factions.get(0)): MeshData {
        val f = MeshForge()
        f.paint(Rgb.hex(0xE0E0E0))
        f.cylinder(0.04f, 0f, 1.3f, 6)
        f.paint(fa.roofColor)
        f.sway = 1f
        val b = f.vertexCount
        // cloth quad (double sided)
        f.wallQuad(0.02f, 0.85f, 0.8f, 1.28f, 0f)
        f.with(Xf.ry(PI_F)) { wallQuad(-0.8f, 0.85f, -0.02f, 1.28f, 0f) }
        f.swayByHeight(0f, 1f, 0f, b)
        // sway weight by x distance from pole
        f.swayByX(b, 0f, 0.8f, 0.25f)
        f.sway = 0f
        return f.build()
    }

    fun debrisBlock(): MeshData {
        val f = MeshForge()
        f.paint(Rgb(0.95f, 0.95f, 0.95f), mask = 1f)
        f.roundedBox(0f, 0f, 0f, 0.3f, 0.22f, 0.26f, 0.06f, 1)
        return f.build()
    }

    fun rubble(fa: Faction = Factions.get(0)): MeshData {
        val f = MeshForge()
        val rng = java.util.Random(3)
        for (k in 0 until 18) {
            val a = rng.nextFloat() * 2 * PI_F
            val r = rng.nextFloat() * 2.4f
            f.paint(if (k % 3 == 0) fa.roofColor else fa.stone.scale(0.8f + rng.nextFloat() * 0.3f))
            f.rock(cos(a) * r, 0.15f + rng.nextFloat() * 0.25f, sin(a) * r * 0.6f, 0.35f + rng.nextFloat() * 0.35f, k + 11)
        }
        f.bakeGroundAO(0f, 0.6f, 0.65f)
        return f.build()
    }

    // ---------------------------------------------------------------- bonus vault (candy jar)
    fun vaultBase(): MeshData {
        val f = MeshForge()
        f.paint(Pal.GOLD, emi = 0.1f)
        f.lathe(floatArrayOf(1.7f, 0f, 1.8f, 0.15f, 1.75f, 0.35f, 0.001f, 0.35f), 24)
        f.lathe(floatArrayOf(1.35f, 3.3f, 1.45f, 3.35f, 1.45f, 3.6f, 1.2f, 3.75f, 0.001f, 3.8f), 24)
        f.paint(Pal.PINK)
        f.sphere(0f, 3.95f, 0f, 0.22f, 10, 7)
        // coins pile
        val rng = java.util.Random(5)
        for (k in 0 until 26) {
            val a = rng.nextFloat() * 2 * PI_F; val r = rng.nextFloat() * 1.2f
            f.paint(if (k % 4 == 0) Pal.GOLD_DARK else Pal.GOLD, emi = 0.2f)
            f.with(Xf.t(cos(a) * r, 0.42f + rng.nextFloat() * 0.6f, sin(a) * r).mul(Xf.rx(rng.nextFloat() * 1.2f - 0.6f))) { cylinder(0.22f, -0.03f, 0.03f, 10) }
        }
        return f.build()
    }

    fun vaultGlass(): MeshData {
        val f = MeshForge()
        f.paint(Rgb(0.9f, 0.97f, 1f), emi = 0.2f)
        f.lathe(floatArrayOf(1.65f, 0.3f, 1.8f, 0.8f, 1.85f, 2.2f, 1.6f, 3.0f, 1.35f, 3.35f), 24)
        return f.build()
    }

    // ---------------------------------------------------------------- hoops
    /** Gate pylon (spec C4): chunky bevelled post, tinted by the instance, with a glowing edge strip and a cap light. */
    fun hoopPost(): MeshData {
        val f = MeshForge()
        f.paint(Rgb.hex(0x2B3142))
        f.roundedBox(0f, 0.08f, 0f, 0.3f, 0.08f, 0.34f, 0.05f, 1)
        f.paint(Rgb(0.95f, 0.95f, 0.95f), mask = 1f)
        val g0 = f.vertexCount
        f.roundedBox(0f, 0.78f, 0f, 0.19f, 0.7f, 0.24f, 0.08f, 2)
        f.gradientY(0.1f, 1.5f, 0.7f, 1.05f, g0)
        f.paint(Rgb(1f, 1f, 1f), mask = 1f, emi = 0.9f)
        f.roundedBox(0f, 0.78f, 0.245f, 0.05f, 0.58f, 0.02f, 0.02f, 1)
        f.paint(Rgb.hex(0x2B3142))
        f.roundedBox(0f, 1.52f, 0f, 0.23f, 0.06f, 0.28f, 0.03f, 1)
        f.paint(Rgb(1f, 1f, 1f), mask = 1f, emi = 1.0f)
        f.sphere(0f, 1.66f, 0f, 0.13f, 10, 6)
        f.paint(Rgb(1f, 1f, 1f), emi = 0.6f)
        f.sphere(-0.04f, 1.71f, 0.07f, 0.04f, 6, 4)
        return f.build()
    }

    /** Top bar of a gate: unit length along x (−0.5…0.5), drawn scaled to the gate width. */
    fun hoopBeam(): MeshData {
        val f = MeshForge()
        f.paint(Rgb(0.95f, 0.95f, 0.95f), mask = 1f, emi = 0.12f)
        f.roundedBox(0f, 0f, 0f, 0.5f, 0.11f, 0.17f, 0.05f, 1)
        f.paint(Rgb(1f, 1f, 1f), mask = 1f, emi = 0.9f)
        f.roundedBox(0f, -0.115f, 0.0f, 0.48f, 0.015f, 0.12f, 0.01f, 1)
        return f.build()
    }

    fun hoopPanel(): MeshData {
        val f = MeshForge()
        f.paint(Rgb(1f, 1f, 1f), mask = 1f, emi = 1f)
        f.wallQuad(-0.5f, 0f, 0.5f, 1f, 0f)
        f.with(Xf.ry(PI_F)) { wallQuad(-0.5f, 0f, 0.5f, 1f, 0f) }
        return f.build()
    }

    // ---------------------------------------------------------------- props
    fun bumper(): MeshData {
        val f = MeshForge()
        f.paint(Pal.INK)
        f.cylinder(1f, 0f, 0.22f, 18)
        f.paint(Rgb(0.95f, 0.95f, 0.95f), mask = 1f)
        f.lathe(floatArrayOf(0.95f, 0.22f, 0.98f, 0.35f, 0.9f, 0.5f, 0.6f, 0.58f, 0.001f, 0.6f), 18)
        f.paint(Rgb(1f, 1f, 1f), mask = 1f, emi = 0.9f)
        f.with(Xf.t(0f, 0.36f, 0f).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, 0.99f, 0.06f, 24, 6) }
        f.paint(Pal.GOLD, emi = 0.5f)
        f.sphere(0f, 0.62f, 0f, 0.2f, 10, 7)
        return f.build()
    }

    fun pillar(): MeshData {
        val f = MeshForge()
        f.paint(Rgb.hex(0x3A4262))
        f.lathe(floatArrayOf(1.12f, 0f, 1.12f, 0.2f, 0.92f, 0.28f, 0.88f, 1.5f, 1.02f, 1.6f, 1.02f, 1.78f, 0.001f, 1.78f), 18, capBottom = false)
        f.bakeGroundAO(0f, 0.6f, 0.7f)
        f.paint(Pal.TEAM, emi = 0.6f)
        f.with(Xf.t(0f, 0.9f, 0f).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, 0.9f, 0.05f, 20, 5) }
        return f.build()
    }

    fun fanBase(): MeshData {
        val f = MeshForge()
        f.paint(Rgb.hex(0x5A6B8C))
        f.roundedBox(0f, 0.25f, 0f, 0.35f, 0.25f, 0.6f, 0.08f, 1)
        f.paint(Rgb.hex(0x8FA3C8))
        f.with(Xf.t(0f, 0.9f, 0f).mul(Xf.rz(PI_F / 2))) { torus(0f, 0f, 0f, 0.62f, 0.07f, 20, 6) }
        f.paint(Rgb.hex(0x3D4A63))
        f.with(Xf.t(0f, 0.6f, 0f)) { roundedBox(0f, 0f, 0f, 0.12f, 0.35f, 0.12f, 0.04f, 1) }
        return f.build()
    }

    fun fanRotor(): MeshData {
        val f = MeshForge()
        f.paint(Rgb.hex(0xE8F4FF), emi = 0.1f)
        for (k in 0 until 3) {
            val a = k / 3f * 2 * PI_F
            f.with(Xf.rx(a).mul(Xf.t(0f, 0.3f, 0f))) { roundedBox(0f, 0f, 0f, 0.03f, 0.26f, 0.1f, 0.02f, 1) }
        }
        f.paint(Pal.GOLD)
        f.with(Xf.rz(PI_F / 2)) { cylinder(0.09f, -0.06f, 0.06f, 10) }
        return f.build()
    }

    fun sweeperHub(): MeshData {
        val f = MeshForge()
        f.paint(Pal.INK)
        f.cylinder(0.55f, 0f, 0.3f, 16)
        f.paint(Pal.GOLD, emi = 0.2f)
        f.cylinder(0.3f, 0.3f, 0.75f, 14)
        f.sphere(0f, 0.8f, 0f, 0.22f, 10, 7)
        return f.build()
    }

    fun sweeperBar(): MeshData {
        val f = MeshForge()
        // unit length along x (-1..1), striped candy bar
        for (k in 0 until 8) {
            // hazard stripes
            f.paint(if (k % 2 == 0) Pal.TEAM else Rgb.hex(0x1B1F2B), emi = if (k % 2 == 0) 0.15f else 0f)
            f.roundedBox(-0.875f + k * 0.25f, 0f, 0f, 0.13f, 0.14f, 0.14f, 0.05f, 1)
        }
        return f.build()
    }

    fun sawBlade(): MeshData {
        val f = MeshForge()
        f.paint(Rgb.hex(0xD8DEE8))
        f.with(Xf.rx(PI_F / 2)) { cylinder(1f, -0.05f, 0.05f, 20) }
        f.paint(Rgb.hex(0xF2F5FA))
        for (k in 0 until 12) {
            val a = k / 12f * 2 * PI_F
            f.with(Xf.rz(a).mul(Xf.t(0f, 1f, 0f))) { cone(0.16f, 0f, 0.28f, 4) }
        }
        f.paint(Pal.CORAL)
        f.with(Xf.rx(PI_F / 2)) { cylinder(0.28f, -0.08f, 0.08f, 12) }
        return f.build()
    }

    fun crate(): MeshData {
        val f = MeshForge()
        f.paint(Rgb.hex(0xF6E1C0), mask = 1f)
        f.roundedBox(0f, 0.5f, 0f, 0.5f, 0.5f, 0.5f, 0.08f, 2)
        f.paint(Rgb.hex(0xB07A48), mask = 0.6f)
        for (s in floatArrayOf(-1f, 1f)) {
            f.roundedBox(s * 0.36f, 0.5f, 0f, 0.07f, 0.52f, 0.52f, 0.03f, 1)
        }
        f.roundedBox(0f, 0.5f, 0f, 0.52f, 0.07f, 0.52f, 0.03f, 1)
        f.bakeGroundAO(0f, 0.4f, 0.72f)
        return f.build()
    }

    fun turret(): MeshData {
        val f = MeshForge()
        f.paint(Pal.FOE_DARK)
        f.cylinder(0.55f, 0f, 0.4f, 16)
        f.paint(Pal.FOE)
        f.ellipsoid(0f, 0.45f, 0f, 0.5f, 0.38f, 0.5f, 14, 7, 0f, 0.55f)
        f.paint(Pal.INK)
        f.with(Xf.t(0f, 0.6f, 0.3f).mul(Xf.rx(PI_F / 2.4f))) { cylinder(0.14f, 0f, 0.6f, 10) }
        eyes(f, 0.15f, 0.62f, 0.42f, 0.07f, 0.06f, 1f)
        return f.build()
    }

    fun ball(): MeshData {
        val f = MeshForge()
        f.paint(Rgb.hex(0x2B2140))
        f.sphere(0f, 0f, 0f, 0.25f, 10, 7)
        f.paint(Rgb.hex(0xFFB347), emi = 1.2f)
        f.sphere(0f, 0.2f, 0f, 0.07f, 6, 4)
        return f.build()
    }

    fun pipeMouth(): MeshData {
        val f = MeshForge()
        f.paint(Rgb(0.95f, 0.95f, 0.95f), mask = 1f, emi = 0.1f)
        f.torus(0f, 0f, 0f, 0.62f, 0.14f, 20, 8)
        f.paint(Rgb.hex(0x1B1030))
        f.disc(0.6f, 0f, 16, false)
        return f.build()
    }

    // ---------------------------------------------------------------- bosses (parametric)
    data class BossLook(val name: String, val body: Rgb, val belly: Rgb, val accent: Rgb, val horn: Int, val spikes: Boolean, val crown: Boolean, val wide: Float)

    val bosses = listOf(
        BossLook("Bubblegum Golem", Rgb.hex(0xFF7AB8), Rgb.hex(0xFFC4E0), Pal.PURPLE, 0, false, false, 1.1f),
        BossLook("Frost Yeti", Rgb.hex(0xEAF6FF), Rgb.hex(0xBFE3FF), Rgb.hex(0x5AC8FA), 1, false, false, 1.0f),
        BossLook("Jungle Totem", Rgb.hex(0x5DBB63), Rgb.hex(0xC7E89A), Rgb.hex(0xFFB23E), 2, true, false, 0.95f),
        BossLook("Lava Crab", Rgb.hex(0xE8553A), Rgb.hex(0xFFB37A), Rgb.hex(0xFFE14D), 3, true, false, 1.25f),
        BossLook("Neon Dragon", Rgb.hex(0x7B4DFF), Rgb.hex(0xFF4FD8), Rgb.hex(0x3DE8FF), 1, true, true, 1.0f),
        BossLook("Mushroom Ogre", Rgb.hex(0xB0E06B), Rgb.hex(0xF2E1C9), Rgb.hex(0xFF4B5C), 4, false, false, 1.15f),
        BossLook("Toy Titan", Rgb.hex(0x4CC9F0), Rgb.hex(0xFFD166), Rgb.hex(0xEF476F), 2, false, true, 1.05f),
        BossLook("Cloud Kraken", Rgb.hex(0xC9B5FF), Rgb.hex(0xFFFFFF), Rgb.hex(0xFFD34D), 0, false, true, 1.1f),
        BossLook("Moon Mech", Rgb.hex(0xAAB3C7), Rgb.hex(0x6BF4FF), Rgb.hex(0xFF6B4A), 2, true, false, 1.0f),
        BossLook("Captain Grumpbeard", Rgb.hex(0xFF8C5A), Rgb.hex(0xFFE0C2), Rgb.hex(0x2B2140), 5, false, true, 1.1f),
    )

    fun bossBody(style: Int): MeshData {
        val b = bosses[style.mod(bosses.size)]
        val f = MeshForge()
        val w = b.wide
        f.paint(b.body)
        f.lathe(floatArrayOf(0.001f, 0f, 1.1f * w, 0f, 1.45f * w, 0.35f, 1.55f * w, 1.2f, 1.42f * w, 2.1f, 1.1f * w, 2.8f, 0.6f, 3.25f, 0.001f, 3.35f), 18)
        f.bakeGroundAO(0f, 1f, 0.65f)
        f.paint(b.belly)
        f.ellipsoid(0f, 1.15f, 0.95f * w, 0.95f * w, 0.85f, 0.6f, 12, 8)
        eyes(f, 0.5f, 2.35f, 1.12f * w, 0.28f, 0.3f, 1f)
        f.paint(Pal.BROW)
        for (s in floatArrayOf(-1f, 1f)) f.with(Xf.t(s * 0.5f, 2.78f, 1.15f * w).mul(Xf.rz(-s * 0.45f))) { roundedBox(0f, 0f, 0f, 0.36f, 0.08f, 0.1f, 0.05f, 1) }
        f.paint(Pal.BROW)
        f.ellipsoid(0f, 1.85f, 1.32f * w, 0.42f, 0.16f, 0.12f, 12, 5)
        f.paint(Rgb.WHITE)
        for (s in floatArrayOf(-1f, 1f)) f.with(Xf.t(s * 0.22f, 1.95f, 1.38f * w).mul(Xf.rx(PI_F))) { cone(0.08f, 0f, 0.2f, 4) }
        f.paint(b.accent, emi = 0.15f)
        when (b.horn) {
            0 -> for (s in floatArrayOf(-1f, 1f)) f.sphere(s * 0.75f, 3.0f, 0f, 0.32f, 10, 7)
            1 -> for (s in floatArrayOf(-1f, 1f)) f.with(Xf.t(s * 0.65f, 2.9f, 0f).mul(Xf.rz(-s * 0.5f))) { cone(0.22f, 0f, 0.8f, 8) }
            2 -> f.with(Xf.t(0f, 3.25f, 0f)) { cylinder(0.08f, 0f, 0.7f, 6); sphere(0f, 0.8f, 0f, 0.18f, 8, 6) }
            3 -> for (s in floatArrayOf(-1f, 1f)) f.with(Xf.t(s * 0.5f, 3.05f, 0.4f)) { cylinder(0.07f, 0f, 0.5f, 6); sphere(0f, 0.55f, 0f, 0.16f, 8, 6) }
            4 -> { f.paint(Rgb.hex(0xFF4B5C)); f.ellipsoid(0f, 3.3f, 0f, 1.5f, 0.55f, 1.5f, 16, 8, 0f, 0.55f); f.paint(Rgb.WHITE); for (k in 0 until 7) { val a = k / 7f * 2 * PI_F; f.sphere(cos(a) * 0.9f, 3.55f, sin(a) * 0.9f, 0.16f, 6, 4) } }
            5 -> { f.paint(Rgb.hex(0x2B2140)); f.with(Xf.t(0f, 3.2f, 0f)) { lathe(floatArrayOf(1.3f, 0f, 1.25f, 0.12f, 0.7f, 0.2f, 0.65f, 0.75f, 0.001f, 0.8f), 16, capBottom = true) }; f.paint(Rgb.WHITE); f.sphere(0f, 3.75f, 0.62f, 0.14f, 8, 6) }
        }
        if (b.spikes) {
            f.paint(b.accent)
            for (k in 0 until 5) f.with(Xf.t(0f, 0.9f + k * 0.48f, -1.25f * w + k * 0.1f).mul(Xf.rx(-1f))) { cone(0.2f, 0f, 0.5f, 6) }
        }
        if (b.crown) {
            f.paint(Pal.GOLD, emi = 0.25f)
            f.with(Xf.t(0f, 3.15f, 0f)) { cylinder(0.55f, 0f, 0.25f, 14, false) }
            for (k in 0 until 6) { val a = k / 6f * 2 * PI_F; f.with(Xf.t(cos(a) * 0.5f, 3.38f, sin(a) * 0.5f)) { cone(0.12f, 0f, 0.3f, 5) } }
        }
        return f.build()
    }

    fun bossArm(style: Int): MeshData {
        val b = bosses[style.mod(bosses.size)]
        val f = MeshForge()
        f.paint(b.body.scale(0.92f))
        f.with(Xf.rz(-0.3f)) { ellipsoid(0f, -0.6f, 0f, 0.35f, 0.75f, 0.35f, 10, 7) }
        f.paint(b.accent)
        f.sphere(0.25f, -1.35f, 0f, 0.5f, 12, 8)
        return f.build()
    }

    // ---------------------------------------------------------------- foreground cloud (spec C2, v2)
    /** Solid cartoon cloud: a flat base puff with rounded lobes on top, bright white fading to a cool blue underside. */
    fun cloud(seed: Int): MeshData {
        val f = MeshForge()
        val rng = java.util.Random(seed.toLong())
        val top = Rgb(1f, 1f, 1f)
        f.paint(top, emi = 0.32f)
        val g0 = f.vertexCount
        f.ellipsoid(0f, 0.35f, 0f, 1.45f, 0.42f, 0.95f, 18, 10)
        val lobes = 6 + rng.nextInt(3)
        for (k in 0 until lobes) {
            val t = k / (lobes - 1f)
            val x = -1.15f + t * 2.3f + (rng.nextFloat() - 0.5f) * 0.2f
            val r = 0.42f + rng.nextFloat() * 0.32f - kotlin.math.abs(t - 0.5f) * 0.25f
            val y = 0.55f + r * 0.55f + (if (k % 2 == 0) 0.08f else 0f)
            val z = (rng.nextFloat() - 0.5f) * 0.7f
            f.ellipsoid(x, y, z, r * 1.05f, r, r * 0.95f, 14, 9)
        }
        // one big crown lobe
        f.ellipsoid(0.1f, 1.15f, 0f, 0.62f, 0.58f, 0.6f, 16, 10)
        // cool shading from the bottom up (vertex colours), so the cloud reads as 3D even under flat light
        f.gradientY(0f, 1.6f, 0.80f, 1.0f, g0)
        val s = MeshData.STRIDE
        // tint the lower half slightly blue
        val m = f.build()
        for (i in 0 until m.vertexCount) {
            val y = m.vertices[i * s + 1]
            val k = ((0.75f - y) / 0.75f).coerceIn(0f, 1f)
            m.vertices[i * s + 6] *= 1f - 0.12f * k
            m.vertices[i * s + 7] *= 1f - 0.05f * k
        }
        return m
    }

    // ---------------------------------------------------------------- generic quad for decals / particles / text
    fun unitQuadXZ(): MeshData {
        val f = MeshForge()
        f.groundQuad(-1f, -1f, 1f, 1f, 0f)
        return f.build()
    }
}
