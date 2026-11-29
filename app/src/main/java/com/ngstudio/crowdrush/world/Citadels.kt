package com.ngstudio.crowdrush.world

import com.ngstudio.crowdrush.engine.MeshData
import com.ngstudio.crowdrush.engine.MeshForge
import com.ngstudio.crowdrush.engine.Rgb
import com.ngstudio.crowdrush.engine.Xf
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * One citadel design per rival faction (keep, flanking towers, portcullis and curtain wall), so the ten armies
 * have recognisably different silhouettes — not just different colours.
 *
 * Gameplay anchors shared by every design (keep faces +z, origin on the ground at the keep centre):
 *  · gate opening centred at x = 0, up to y ≈ 2.1, front face at z ≈ 1.3 (the portcullis is drawn there)
 *  · HP plaque at (0, 3.52, 1.6) — the HP number is drawn on it by ArenaScene
 *  · flanking towers are drawn at x = ±3.35 (z + 0.25), the flag at y 4.4
 */
object Citadels {
    private const val PI_F = PI.toFloat()
    private val INK = Pal.INK
    private fun t(x: Float, y: Float, z: Float) = Xf.t(x, y, z)

    // ================================================================= keep
    fun keep(fa: Faction): MeshData {
        val f = MeshForge()
        when (fa.roof) {
            RoofStyle.SPIRE -> return Models.fortKeepClassic(fa)
            RoofStyle.CRENEL -> donjon(f, fa)
            RoofStyle.ICE -> icePalace(f, fa)
            RoofStyle.ONION -> domedPalace(f, fa)
            RoofStyle.SPIKE -> basaltFortress(f, fa)
            RoofStyle.PAGODA -> pagodaHall(f, fa)
            RoofStyle.BONE -> skullKeep(f, fa)
            RoofStyle.DISH -> neonBunker(f, fa)
            RoofStyle.NEST -> stockade(f, fa)
            RoofStyle.CANDY -> cakeCastle(f, fa)
        }
        plaque(f, fa)
        f.bakeGroundAO(0f, 0.7f, 0.65f)
        return f.build()
    }

    /** Dark gate recess (where troops pour out) with an optional arch frame. */
    private fun gateHole(f: MeshForge, frame: Rgb?, frameEmi: Float = 0.12f, z: Float = 1.33f, w: Float = 0.98f) {
        if (frame != null) {
            f.paint(frame, emi = frameEmi)
            f.with(t(0f, 1.2f, z)) { torus(0f, 0f, 0f, w, 0.11f, 18, 5, 0f, PI_F) }
            for (sx in floatArrayOf(-w, w)) f.roundedBox(sx, 0.85f, z, 0.11f, 0.38f, 0.11f, 0.05f, 1)
        }
        f.paint(INK)
        f.roundedBox(0f, 0.95f, z - 0.06f, 0.88f, 0.55f, 0.06f, 0.06f, 1)
        f.with(t(0f, 1.2f, z - 0.06f)) { ellipsoid(0f, 0f, 0f, 0.88f, 0.86f, 0.06f, 14, 6, 0f, 0.5f) }
    }

    private fun plaque(f: MeshForge, fa: Faction) {
        f.paint(fa.accent, emi = 0.15f)
        f.roundedBox(0f, 3.52f, 1.6f, 0.95f, 0.3f, 0.05f, 0.08f, 1)
        f.paint(Rgb.hex(0x120C22))
        f.roundedBox(0f, 3.52f, 1.64f, 0.86f, 0.23f, 0.04f, 0.06f, 1)
    }

    private fun plinth(f: MeshForge, c: Rgb, hx: Float = 3.0f, hz: Float = 1.75f) {
        f.paint(c)
        f.roundedBox(0f, 0.3f, 0f, hx, 0.3f, hz, 0.15f, 2)
    }

    // ---------------------------------------------------------------- Iron Crowns: square donjon with corner turrets
    private fun donjon(f: MeshForge, fa: Faction) {
        plinth(f, fa.dark)
        f.paint(fa.wall)
        val g = f.vertexCount
        f.roundedBox(0f, 2.3f, 0f, 2.0f, 1.8f, 1.3f, 0.12f, 1)
        f.gradientY(0.6f, 4.1f, 0.82f, 1.1f, g)
        // ashlar courses
        f.paint(fa.stone)
        for (y in floatArrayOf(1.0f, 1.8f, 2.6f, 3.4f)) f.roundedBox(0f, y, 1.31f, 2.0f, 0.04f, 0.03f, 0.02f, 1)
        // corner turrets with crenels and red pyramid caps
        for (sx in floatArrayOf(-1f, 1f)) for (sz in floatArrayOf(-1f, 1f)) {
            val x = sx * 2.05f; val z = sz * 1.15f
            f.paint(fa.stone)
            f.roundedBox(x, 2.7f, z, 0.5f, 2.7f, 0.5f, 0.08f, 1)
            f.paint(fa.wall.scale(1.08f))
            for (k in 0 until 4) { val a = k * PI_F / 2 + PI_F / 4; f.roundedBox(x + cos(a) * 0.38f, 5.55f, z + sin(a) * 0.38f, 0.13f, 0.16f, 0.13f, 0.04f, 1) }
            f.paint(fa.roofColor)
            f.with(t(x, 5.4f, z).mul(Xf.ry(PI_F / 4))) { lathe(floatArrayOf(0.62f, 0f, 0.001f, 1.1f), 4, capBottom = true) }
            f.paint(INK)
            f.roundedBox(x, 3.6f, z + sz * 0.51f, 0.06f, 0.28f, 0.02f, 0.02f, 1)
        }
        // battlements along the top
        f.paint(fa.wall.scale(1.08f))
        for (k in 0 until 5) { val x = -1.2f + k * 0.6f; f.roundedBox(x, 4.3f, 1.15f, 0.16f, 0.2f, 0.16f, 0.04f, 1) }
        // hanging war banners
        for (sx in floatArrayOf(-1f, 1f)) {
            f.paint(fa.roofColor)
            f.wallQuad(sx * 1.35f - 0.32f, 1.5f, sx * 1.35f + 0.32f, 3.9f, 1.33f)
            f.paint(fa.accent, emi = 0.2f)
            f.with(t(sx * 1.35f, 2.9f, 1.35f).mul(Xf.rx(PI_F / 2))) { cylinder(0.17f, -0.01f, 0.01f, 10) }
        }
        gateHole(f, fa.accent)
        // tall centre watch tower with a banner
        f.paint(fa.stone)
        f.roundedBox(0f, 4.9f, -0.3f, 0.7f, 0.8f, 0.7f, 0.08f, 1)
        f.paint(fa.roofColor)
        f.with(t(0f, 5.7f, -0.3f).mul(Xf.ry(PI_F / 4))) { lathe(floatArrayOf(1.05f, 0f, 0.001f, 1.3f), 4, capBottom = true) }
    }

    // ---------------------------------------------------------------- Frost Clan: oval ice drum, icicles, crystal spire
    private fun icePalace(f: MeshForge, fa: Faction) {
        plinth(f, fa.dark.scale(1.3f))
        val ice = fa.wall
        f.paint(ice)
        val g = f.vertexCount
        f.lathe(floatArrayOf(2.3f, 0.6f, 2.15f, 2.4f, 2.0f, 3.9f, 0.001f, 3.9f), 20, capTop = true, rz = 0.6f)
        f.gradientY(0.6f, 3.9f, 0.85f, 1.15f, g)
        // snow crown + hanging icicles
        f.paint(Rgb.WHITE)
        f.with(t(0f, 3.92f, 0f)) { lathe(floatArrayOf(2.1f, 0f, 2.2f, 0.12f, 1.6f, 0.3f, 0.001f, 0.32f), 20, capTop = true, rz = 0.62f) }
        f.paint(fa.glow.mix(Rgb.WHITE, 0.5f), emi = 0.35f)
        for (k in 0 until 14) {
            val a = PI_F * (0.1f + 0.8f * k / 13f)
            val x = cos(a) * 2.05f; val z = sin(a) * 2.05f * 0.6f
            if (kotlin.math.abs(x) < 1.0f && z > 0.9f) continue // keep the gate clear
            f.with(t(x, 3.9f, z).mul(Xf.rx(PI_F))) { cone(0.1f, 0f, 0.35f + (k % 3) * 0.15f, 5, cap = false) }
        }
        // crystal clusters at the base
        f.paint(fa.glow.mix(ice, 0.4f), emi = 0.5f)
        for (sx in floatArrayOf(-1f, 1f)) for (k in 0 until 3) {
            f.with(t(sx * (1.9f + k * 0.3f), 0.5f, 0.9f - k * 0.5f).mul(Xf.rz(-sx * (0.25f + k * 0.15f)))) { lathe(floatArrayOf(0.001f, 0f, 0.22f, 0.35f, 0.001f, 1.3f - k * 0.25f), 5) }
        }
        gateHole(f, Rgb.WHITE, 0.2f)
        // tall central ice spire
        f.paint(fa.roofColor)
        val g2 = f.vertexCount
        f.with(t(0f, 4.15f, -0.2f)) { lathe(floatArrayOf(0.9f, 0f, 0.55f, 1.2f, 0.12f, 2.6f, 0.001f, 2.85f), 12, capBottom = true) }
        f.gradientY(4.15f, 7.0f, 0.85f, 1.3f, g2)
        f.paint(fa.glow, emi = 1.3f)
        f.with(t(0f, 7.0f, -0.2f)) { lathe(floatArrayOf(0.001f, 0f, 0.18f, 0.25f, 0.001f, 0.7f), 6) }
    }

    // ---------------------------------------------------------------- Sand Sultans: palace, horseshoe gate, great dome, minarets
    private fun domedPalace(f: MeshForge, fa: Faction) {
        plinth(f, fa.dark.scale(1.4f), 3.1f)
        f.paint(fa.wall)
        val g = f.vertexCount
        f.roundedBox(0f, 1.9f, 0f, 2.4f, 1.3f, 1.3f, 0.1f, 1)
        f.gradientY(0.6f, 3.2f, 0.85f, 1.08f, g)
        // patterned tile band + pointed merlons
        f.paint(fa.roofColor)
        f.roundedBox(0f, 3.0f, 1.31f, 2.4f, 0.12f, 0.03f, 0.02f, 1)
        f.paint(fa.wall.scale(1.06f))
        f.roundedBox(0f, 3.4f, 0f, 2.45f, 0.18f, 1.35f, 0.05f, 1)
        for (k in 0 until 9) {
            val x = -2.2f + k * 0.55f
            f.with(t(x, 3.58f, 1.25f)) { lathe(floatArrayOf(0.16f, 0f, 0.1f, 0.2f, 0.001f, 0.38f), 4, capBottom = true) }
        }
        // horseshoe arch around the gate (wider than half a circle) + side niches
        f.paint(fa.accent, emi = 0.15f)
        f.with(t(0f, 1.25f, 1.33f)) { torus(0f, 0f, 0f, 1.02f, 0.12f, 20, 5, -0.35f, PI_F + 0.35f) }
        for (sx in floatArrayOf(-1.75f, 1.75f)) {
            f.paint(fa.roofColor.scale(0.7f))
            f.roundedBox(sx, 1.6f, 1.29f, 0.32f, 0.55f, 0.03f, 0.03f, 1)
            f.with(t(sx, 2.15f, 1.29f)) { ellipsoid(0f, 0f, 0f, 0.32f, 0.36f, 0.03f, 10, 4, 0f, 0.5f) }
        }
        gateHole(f, null)
        // drum + great onion dome with a gold finial
        f.paint(fa.wall.scale(1.05f))
        f.with(t(0f, 3.55f, -0.25f)) { cylinder(1.05f, 0f, 0.7f, 16) }
        f.paint(fa.roofColor)
        val g2 = f.vertexCount
        f.with(t(0f, 4.25f, -0.25f)) { lathe(floatArrayOf(1.05f, 0f, 1.35f, 0.5f, 1.2f, 1.1f, 0.6f, 1.75f, 0.1f, 2.25f, 0.001f, 2.35f), 18, capBottom = true) }
        f.gradientY(4.25f, 6.6f, 0.85f, 1.25f, g2)
        f.paint(fa.accent, emi = 0.3f)
        f.cylinder(0.04f, 6.5f, 7.1f, 6)
        f.sphere(0f, 7.15f, -0.25f, 0.12f, 8, 5)
        // two slim minarets on the front corners
        for (sx in floatArrayOf(-1f, 1f)) {
            val x = sx * 2.25f
            f.paint(fa.wall.scale(1.08f))
            f.with(t(x, 0.6f, 1.0f)) { lathe(floatArrayOf(0.34f, 0f, 0.3f, 4.2f, 0.001f, 4.2f), 10) }
            f.paint(fa.accent, emi = 0.15f)
            f.with(t(x, 3.6f, 1.0f).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, 0.4f, 0.06f, 12, 3) }
            f.paint(fa.roofColor)
            f.with(t(x, 4.8f, 1.0f)) { lathe(floatArrayOf(0.3f, 0f, 0.42f, 0.25f, 0.3f, 0.55f, 0.06f, 0.85f, 0.001f, 0.95f), 10, capBottom = true) }
        }
    }

    // ---------------------------------------------------------------- Ember Horde: basalt pyramid, lava cracks, horned skull
    private fun basaltFortress(f: MeshForge, fa: Faction) {
        plinth(f, fa.dark)
        f.paint(fa.wall)
        val g = f.vertexCount
        f.with(Xf.ry(PI_F / 4)) { lathe(floatArrayOf(3.4f, 0.6f, 2.9f, 2.6f, 2.0f, 4.2f, 0.001f, 4.2f), 4, capTop = true, rz = 0.62f) }
        f.gradientY(0.6f, 4.2f, 0.8f, 1.15f, g)
        // jagged rocks on the flanks
        f.paint(fa.stone)
        for (k in 0 until 6) {
            val sx = if (k % 2 == 0) -1f else 1f
            f.rock(sx * (1.8f + (k / 2) * 0.35f), 0.7f + (k / 2) * 0.9f, 0.6f - (k / 2) * 0.35f, 0.45f, k + 41)
        }
        // glowing lava cracks
        f.paint(fa.glow, emi = 1.6f)
        for (sx in floatArrayOf(-1f, 1f)) {
            f.with(t(sx * 1.3f, 1.6f, 1.22f).mul(Xf.rz(sx * 0.5f))) { roundedBox(0f, 0f, 0f, 0.05f, 0.6f, 0.03f, 0.02f, 1) }
            f.with(t(sx * 1.55f, 2.5f, 1.08f).mul(Xf.rz(-sx * 0.4f))) { roundedBox(0f, 0f, 0f, 0.04f, 0.45f, 0.03f, 0.02f, 1) }
        }
        gateHole(f, fa.glow, 1.2f)
        // spiked crown
        f.paint(fa.dark)
        for (k in 0 until 7) {
            val x = -1.5f + k * 0.5f
            f.with(t(x, 3.75f, 0.55f).mul(Xf.rz((k - 3) * 0.12f))) { cone(0.14f, 0f, 0.8f + (if (k % 2 == 0) 0.3f else 0f), 5) }
        }
        // horned skull above the gate, glowing eyes
        f.paint(fa.stone.scale(1.4f))
        f.sphere(0f, 4.45f, 0.35f, 0.65f, 12, 8)
        f.paint(fa.glow, emi = 1.6f)
        for (s in floatArrayOf(-1f, 1f)) f.sphere(s * 0.24f, 4.52f, 0.95f, 0.11f, 8, 5)
        f.paint(fa.dark.scale(1.5f))
        for (s in floatArrayOf(-1f, 1f)) f.with(t(s * 0.5f, 4.75f, 0.35f).mul(Xf.rz(-s * 0.95f))) { cone(0.18f, 0f, 1.1f, 6) }
    }

    // ---------------------------------------------------------------- Jade Dynasty: three-tier pagoda hall, moon gate
    private fun pagodaHall(f: MeshForge, fa: Faction) {
        // stepped stone platform
        f.paint(fa.dark.scale(1.6f))
        f.roundedBox(0f, 0.2f, 0f, 3.1f, 0.2f, 1.8f, 0.06f, 1)
        f.roundedBox(0f, 0.5f, 0f, 2.8f, 0.12f, 1.6f, 0.05f, 1)
        // pale walls with red pillars
        f.paint(Rgb.hex(0xF2E6D0))
        f.roundedBox(0f, 2.15f, 0f, 2.1f, 1.55f, 1.25f, 0.05f, 1)
        f.paint(fa.wall)
        for (k in 0 until 6) {
            val x = -2.0f + k * 0.8f
            if (kotlin.math.abs(x) < 0.9f) continue
            f.with(t(x, 0.6f, 1.3f)) { cylinder(0.13f, 0f, 3.15f, 8) }
        }
        f.roundedBox(0f, 3.55f, 1.3f, 2.15f, 0.12f, 0.06f, 0.03f, 1)
        // round moon gate
        f.paint(fa.wall)
        f.with(t(0f, 1.25f, 1.31f)) { torus(0f, 0f, 0f, 1.0f, 0.13f, 22, 5) }
        gateHole(f, null)
        // three flared roof tiers (square, rotated) with gold ridge tips
        val tiers = floatArrayOf(3.85f, 2.9f, 5.0f, 2.05f, 5.95f, 1.35f)
        for (i in 0 until 3) {
            val y = tiers[i * 2]; val r = tiers[i * 2 + 1]
            if (i > 0) { f.paint(fa.wall); f.roundedBox(0f, y - 0.35f, -0.1f, r * 0.45f, 0.35f, r * 0.38f, 0.04f, 1) }
            f.paint(fa.roofColor)
            val g = f.vertexCount
            f.with(t(0f, y, -0.1f).mul(Xf.ry(PI_F / 4))) { lathe(floatArrayOf(r, 0f, r * 0.85f, 0.15f, r * 0.42f, 0.55f, 0.001f, 0.68f), 4, capBottom = true) }
            f.gradientY(y, y + 0.7f, 0.8f, 1.2f, g)
            f.paint(fa.accent, emi = 0.25f)
            for (k in 0 until 4) {
                val a = k * PI_F / 2
                f.sphere(cos(a) * r * 0.98f, y + 0.08f, -0.1f + sin(a) * r * 0.98f, 0.1f, 6, 4)
            }
        }
        f.paint(fa.accent, emi = 0.3f)
        f.with(t(0f, 6.6f, -0.1f)) { cone(0.08f, 0f, 0.8f, 6) }
    }

    // ---------------------------------------------------------------- Bone Raiders: a giant skull with a toothy gate
    private fun skullKeep(f: MeshForge, fa: Faction) {
        plinth(f, fa.dark, 3.0f, 1.8f)
        val bone = fa.accent
        f.paint(bone)
        val g = f.vertexCount
        f.ellipsoid(0f, 2.5f, -0.1f, 2.3f, 2.2f, 1.45f, 20, 12)
        f.gradientY(0.6f, 4.7f, 0.82f, 1.1f, g)
        // cheekbones and brow ridge
        f.paint(bone.scale(1.05f))
        for (s in floatArrayOf(-1f, 1f)) f.ellipsoid(s * 1.35f, 1.9f, 0.85f, 0.75f, 0.45f, 0.5f, 10, 6)
        f.ellipsoid(0f, 3.45f, 0.9f, 1.9f, 0.32f, 0.45f, 12, 6)
        // eye sockets with green fire
        for (s in floatArrayOf(-1f, 1f)) {
            f.paint(INK); f.ellipsoid(s * 0.85f, 2.75f, 1.12f, 0.55f, 0.45f, 0.18f, 12, 6)
            f.paint(fa.glow, emi = 1.8f); f.sphere(s * 0.85f, 2.72f, 1.22f, 0.18f, 8, 5)
        }
        // mouth gate with teeth
        gateHole(f, null, z = 1.38f)
        f.paint(bone.mix(Rgb.WHITE, 0.3f))
        for (k in 0 until 6) {
            val x = -0.75f + k * 0.3f
            f.with(t(x, 2.05f, 1.36f).mul(Xf.rx(PI_F))) { cone(0.12f, 0f, 0.32f, 5) }
        }
        // horns / tusks
        f.paint(bone.scale(0.9f))
        for (s in floatArrayOf(-1f, 1f)) {
            f.with(t(s * 1.9f, 3.6f, 0f).mul(Xf.rz(-s * 0.7f))) { cone(0.32f, 0f, 1.6f, 7) }
            f.with(t(s * 1.2f, 0.7f, 1.1f).mul(Xf.rz(-s * 0.35f)).mul(Xf.rx(0.5f))) { cone(0.14f, 0f, 0.7f, 5) }
        }
        // crooked bone spikes on top
        for (k in 0 until 5) {
            val x = -1.0f + k * 0.5f
            f.with(t(x, 4.4f, -0.2f).mul(Xf.rz((k - 2) * 0.25f))) { cone(0.1f, 0f, 0.7f + (k % 2) * 0.3f, 5) }
        }
    }

    // ---------------------------------------------------------------- Neon Syndicate: rounded bunker, neon strips, blast door
    private fun neonBunker(f: MeshForge, fa: Faction) {
        plinth(f, fa.dark)
        f.paint(fa.wall)
        val g = f.vertexCount
        f.roundedBox(0f, 1.9f, 0f, 2.45f, 1.3f, 1.3f, 0.55f, 3)
        f.gradientY(0.6f, 3.2f, 0.85f, 1.1f, g)
        f.paint(fa.stone)
        f.roundedBox(0f, 3.4f, -0.1f, 1.9f, 0.3f, 1.0f, 0.25f, 2)
        // neon edge strips
        f.paint(fa.glow, emi = 1.6f)
        f.roundedBox(0f, 3.05f, 1.28f, 2.1f, 0.045f, 0.03f, 0.02f, 1)
        for (sx in floatArrayOf(-1f, 1f)) f.roundedBox(sx * 2.35f, 1.9f, 1.0f, 0.045f, 0.9f, 0.03f, 0.02f, 1)
        f.paint(fa.roofColor, emi = 1.5f)
        for (sx in floatArrayOf(-1f, 1f)) f.roundedBox(sx * 1.55f, 2.4f, 1.3f, 0.35f, 0.05f, 0.02f, 0.02f, 1)
        // square blast-door frame
        f.paint(Rgb.hex(0x2B2F3D))
        for (sx in floatArrayOf(-1f, 1f)) f.roundedBox(sx * 1.0f, 1.1f, 1.33f, 0.12f, 0.95f, 0.1f, 0.03f, 1)
        f.roundedBox(0f, 2.15f, 1.33f, 1.12f, 0.12f, 0.1f, 0.03f, 1)
        f.paint(fa.glow, emi = 1.3f)
        f.roundedBox(0f, 2.15f, 1.44f, 0.9f, 0.03f, 0.02f, 0.01f, 1)
        f.paint(INK)
        f.roundedBox(0f, 1.05f, 1.27f, 0.88f, 0.98f, 0.06f, 0.04f, 1)
        // side vents
        f.paint(fa.stone.scale(0.8f))
        for (sx in floatArrayOf(-1f, 1f)) for (k in 0 until 3) f.roundedBox(sx * 1.6f, 1.1f + k * 0.25f, 1.32f, 0.4f, 0.05f, 0.03f, 0.02f, 1)
        // roof dish + antennas
        f.paint(Rgb.hex(0xD8DEE8))
        f.with(t(0.6f, 4.3f, -0.2f).mul(Xf.rx(-0.6f)).mul(Xf.rz(0.3f))) { ellipsoid(0f, 0f, 0f, 0.85f, 0.18f, 0.85f, 14, 5, 0f, 0.55f) }
        f.paint(fa.dark)
        f.with(t(0.6f, 3.7f, -0.2f)) { cylinder(0.08f, 0f, 0.6f, 6) }
        for (x in floatArrayOf(-1.2f, -0.8f)) f.with(t(x, 3.7f, -0.3f)) { cylinder(0.035f, 0f, 1.8f + (x + 1.2f), 5) }
        f.paint(fa.glow, emi = 1.6f)
        f.sphere(-1.2f, 5.5f, -0.3f, 0.1f, 6, 4)
        f.paint(fa.roofColor, emi = 1.6f)
        f.sphere(-0.8f, 5.9f, -0.3f, 0.1f, 6, 4)
    }

    // ---------------------------------------------------------------- Pirate Brethren: log stockade, fort house, crow's nest
    private fun stockade(f: MeshForge, fa: Faction) {
        // plank deck
        f.paint(fa.stone)
        f.roundedBox(0f, 0.2f, 0f, 3.0f, 0.2f, 1.75f, 0.06f, 1)
        // fort house behind the palisade
        f.paint(fa.wall)
        val g = f.vertexCount
        f.roundedBox(0f, 2.6f, -0.4f, 1.9f, 1.4f, 0.95f, 0.06f, 1)
        f.gradientY(1.2f, 4.0f, 0.85f, 1.1f, g)
        f.paint(fa.roofColor)
        f.with(t(0f, 4.0f, -0.4f).mul(Xf.rz(PI_F / 2))) { lathe(floatArrayOf(0.001f, -2.05f, 0.95f, -2.05f, 0.95f, 2.05f, 0.001f, 2.05f), 3, capBottom = true, capTop = true) }
        // palisade logs with sharpened tops (gate gap in the middle)
        for (k in 0 until 14) {
            val x = -2.6f + k * 0.4f
            if (kotlin.math.abs(x) < 0.95f) continue
            val h = 2.6f + (k % 3) * 0.2f
            f.paint(fa.wall.scale(0.9f + (k % 2) * 0.12f))
            f.with(t(x, 0.35f, 1.2f)) { cylinder(0.19f, 0f, h, 7, caps = false) }
            f.paint(fa.accent.scale(0.85f))
            f.with(t(x, 0.35f + h, 1.2f)) { cone(0.19f, 0f, 0.35f, 7, cap = false) }
        }
        // gate posts + plank lintel
        f.paint(fa.stone)
        for (sx in floatArrayOf(-1f, 1f)) f.with(t(sx * 1.0f, 0.35f, 1.3f)) { cylinder(0.2f, 0f, 3.1f, 8) }
        f.roundedBox(0f, 2.55f, 1.32f, 1.25f, 0.14f, 0.1f, 0.03f, 1)
        gateHole(f, null)
        // cannons poking through the palisade
        f.paint(Rgb.hex(0x2A2830))
        for (sx in floatArrayOf(-1f, 1f)) f.with(t(sx * 1.8f, 1.6f, 1.45f).mul(Xf.rx(PI_F / 2))) { cylinder(0.14f, 0f, 0.55f, 8) }
        // crow's nest mast with a jolly flag
        f.paint(fa.stone.scale(0.9f))
        f.with(t(1.4f, 4.0f, -0.6f)) { cylinder(0.1f, 0f, 3.4f, 6) }
        f.paint(fa.wall)
        f.with(t(1.4f, 6.3f, -0.6f)) { lathe(floatArrayOf(0.42f, 0f, 0.5f, 0.4f, 0.001f, 0.4f), 10, capBottom = true) }
        f.paint(Rgb.hex(0x1E1A24))
        f.with(t(1.4f, 0f, -0.6f)) { wallQuad(0.1f, 6.9f, 1.05f, 7.4f, 0f) }
        f.with(t(1.4f, 0f, -0.6f).mul(Xf.ry(PI_F))) { wallQuad(-1.05f, 6.9f, -0.1f, 7.4f, 0f) }
        f.paint(fa.accent)
        f.sphere(1.95f, 7.15f, -0.57f, 0.1f, 6, 4)
    }

    // ---------------------------------------------------------------- Candy Kingdom: layered cake, icing drips, cherry
    private fun cakeCastle(f: MeshForge, fa: Faction) {
        // cake plate
        f.paint(fa.accent)
        f.lathe(floatArrayOf(3.2f, 0f, 3.25f, 0.12f, 3.1f, 0.2f, 0.001f, 0.2f), 22, capTop = true, rz = 0.56f)
        // tier 1 (wide, oval so its front face sits at the gate) / tier 2 / tier 3
        val r = floatArrayOf(2.4f, 1.75f, 1.2f)
        val y0 = floatArrayOf(0.2f, 1.95f, 3.3f)
        val h = floatArrayOf(1.75f, 1.35f, 1.05f)
        for (i in 0 until 3) {
            f.paint(if (i % 2 == 0) fa.wall else fa.accent)
            f.with(t(0f, y0[i], if (i == 0) 0f else -0.15f)) { lathe(floatArrayOf(r[i], 0f, r[i], h[i], 0.001f, h[i]), 22, capTop = true, rz = if (i == 0) 0.55f else 0.62f) }
            // icing rim and drips
            f.paint(Rgb.hex(0xFFF6FA))
            f.with(t(0f, y0[i] + h[i], if (i == 0) 0f else -0.15f).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, r[i], 0.1f, 22, 4) }
            for (k in 0 until 10) {
                val a = PI_F * (0.08f + 0.84f * k / 9f)
                val x = cos(a) * r[i]; val z = sin(a) * r[i] * (if (i == 0) 0.55f else 0.62f) + (if (i == 0) 0f else -0.15f)
                if (i == 0 && kotlin.math.abs(x) < 1.0f) continue
                f.ellipsoid(x, y0[i] + h[i] - 0.18f - (k % 3) * 0.05f, z, 0.09f, 0.2f + (k % 3) * 0.06f, 0.09f, 6, 4)
            }
        }
        // candy-cane pillars by the gate
        for (sx in floatArrayOf(-1f, 1f)) for (k in 0 until 6) {
            f.paint(if (k % 2 == 0) Rgb.hex(0xFF3B5C) else Rgb.WHITE)
            f.with(t(sx * 1.15f, 0.2f + k * 0.3f, 1.32f)) { cylinder(0.13f, 0f, 0.3f, 8, caps = false) }
        }
        // chocolate door arch
        gateHole(f, Rgb.hex(0x6A3A22), 0f)
        // gumdrops on the top tier + a big cherry
        for (k in 0 until 6) {
            val a = k / 6f * 2 * PI_F
            f.paint(if (k % 2 == 0) fa.roofColor else fa.glow)
            f.with(t(cos(a) * 0.85f, 4.35f, -0.15f + sin(a) * 0.55f)) { lathe(floatArrayOf(0.18f, 0f, 0.12f, 0.2f, 0.001f, 0.26f), 8, capBottom = true) }
        }
        f.paint(Rgb.hex(0xE0102E), emi = 0.1f)
        f.sphere(0f, 4.85f, -0.15f, 0.5f, 14, 10)
        f.paint(Rgb.WHITE)
        f.sphere(-0.15f, 5.05f, 0.25f, 0.1f, 6, 4)
        f.paint(Rgb.hex(0x4A7A2A))
        f.tube(floatArrayOf(0f, 5.3f, -0.15f, 0.2f, 5.8f, -0.2f, 0.45f, 5.95f, -0.25f), 0.04f, 5)
    }

    // ================================================================= flanking towers (drawn at x = ±3.35)
    fun tower(fa: Faction): MeshData {
        val f = MeshForge()
        when (fa.roof) {
            RoofStyle.ICE -> { // crystal obelisk
                f.paint(fa.dark.scale(1.3f)); f.cylinder(0.85f, 0f, 0.3f, 8)
                f.paint(fa.wall)
                val g = f.vertexCount
                f.lathe(floatArrayOf(0.75f, 0.3f, 0.6f, 3.0f, 0.45f, 4.6f, 0.001f, 6.0f), 6)
                f.gradientY(0.3f, 6.0f, 0.8f, 1.3f, g)
                f.paint(fa.glow, emi = 1.0f)
                for (k in 0 until 3) f.with(t(0f, 1.5f + k * 1.2f, 0f).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, 0.68f - k * 0.08f, 0.05f, 6, 3) }
                f.paint(Rgb.WHITE); f.with(t(0f, 0.3f, 0f).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, 0.78f, 0.12f, 10, 4) }
            }
            RoofStyle.SPIKE -> { // obsidian spike tower with a lava band
                f.paint(fa.dark); f.cylinder(0.95f, 0f, 0.3f, 6)
                f.paint(fa.wall)
                val g = f.vertexCount
                f.lathe(floatArrayOf(0.85f, 0.3f, 0.6f, 3.6f, 0.001f, 5.6f), 5)
                f.gradientY(0.3f, 5.6f, 0.8f, 1.2f, g)
                f.paint(fa.glow, emi = 1.6f)
                f.with(t(0f, 2.2f, 0f).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, 0.74f, 0.07f, 10, 3) }
                f.paint(fa.dark.scale(1.6f))
                for (k in 0 until 5) { val a = k / 5f * 2 * PI_F; f.with(t(cos(a) * 0.62f, 3.2f, sin(a) * 0.62f).mul(Xf.rz(-cos(a) * 1.0f)).mul(Xf.rx(sin(a) * 1.0f))) { cone(0.12f, 0f, 0.6f, 5) } }
            }
            RoofStyle.BONE -> { // stacked vertebrae column
                f.paint(fa.dark); f.cylinder(0.9f, 0f, 0.3f, 12)
                for (k in 0 until 7) {
                    f.paint(fa.accent.scale(0.92f + (k % 2) * 0.1f))
                    f.ellipsoid(0f, 0.65f + k * 0.62f, 0f, 0.62f - k * 0.03f, 0.3f, 0.62f - k * 0.03f, 10, 5)
                }
                f.paint(fa.accent.mix(Rgb.WHITE, 0.3f))
                f.sphere(0f, 5.0f, 0.05f, 0.55f, 12, 8)
                f.paint(INK); for (s in floatArrayOf(-1f, 1f)) f.sphere(s * 0.2f, 5.05f, 0.47f, 0.13f, 6, 4)
                f.paint(fa.glow, emi = 1.8f); for (s in floatArrayOf(-1f, 1f)) f.sphere(s * 0.2f, 5.05f, 0.55f, 0.06f, 5, 3)
            }
            RoofStyle.DISH -> { // silo with neon rings and a dish
                f.paint(fa.dark); f.cylinder(0.95f, 0f, 0.3f, 14)
                f.paint(fa.wall)
                val g = f.vertexCount
                f.cylinder(0.78f, 0.3f, 3.9f, 14)
                f.gradientY(0.3f, 3.9f, 0.85f, 1.1f, g)
                f.paint(fa.glow, emi = 1.6f)
                for (y in floatArrayOf(1.2f, 2.4f, 3.6f)) f.with(t(0f, y, 0f).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, 0.8f, 0.04f, 16, 3) }
                f.paint(fa.stone.scale(1.1f)); f.with(t(0f, 3.9f, 0f)) { ellipsoid(0f, 0f, 0f, 0.8f, 0.5f, 0.8f, 12, 5, 0f, 0.5f) }
                f.paint(Rgb.hex(0xD8DEE8)); f.with(t(0f, 4.6f, 0.1f).mul(Xf.rx(-0.7f))) { ellipsoid(0f, 0f, 0f, 0.6f, 0.13f, 0.6f, 12, 4, 0f, 0.55f) }
                f.paint(fa.roofColor, emi = 1.6f); f.sphere(0f, 4.75f, 0.3f, 0.08f, 6, 4)
            }
            RoofStyle.NEST -> { // stilted watchtower
                f.paint(fa.stone.scale(0.9f))
                for (sx in floatArrayOf(-1f, 1f)) for (sz in floatArrayOf(-1f, 1f)) f.with(t(sx * 0.6f, 0f, sz * 0.6f)) { cylinder(0.11f, 0f, 3.2f, 6) }
                f.paint(fa.stone)
                for (y in floatArrayOf(1.0f, 2.1f)) { f.roundedBox(0f, y, 0.6f, 0.7f, 0.05f, 0.05f, 0.02f, 1); f.roundedBox(0f, y, -0.6f, 0.7f, 0.05f, 0.05f, 0.02f, 1) }
                f.paint(fa.wall); f.roundedBox(0f, 3.25f, 0f, 0.85f, 0.1f, 0.85f, 0.03f, 1)
                f.roundedBox(0f, 3.75f, 0f, 0.7f, 0.45f, 0.7f, 0.04f, 1)
                f.paint(fa.roofColor); f.with(t(0f, 4.2f, 0f).mul(Xf.ry(PI_F / 4))) { lathe(floatArrayOf(1.1f, 0f, 0.001f, 0.8f), 4, capBottom = true) }
                f.paint(Rgb.hex(0xDADFE8)); f.cylinder(0.03f, 4.9f, 5.8f, 5)
                f.paint(Rgb.hex(0x1E1A24)); f.wallQuad(0.03f, 5.35f, 0.6f, 5.75f, 0f); f.with(Xf.ry(PI_F)) { wallQuad(-0.6f, 5.35f, -0.03f, 5.75f, 0f) }
            }
            RoofStyle.CANDY -> { // candy-cane striped tower with a lollipop cap
                f.paint(fa.accent); f.cylinder(0.95f, 0f, 0.3f, 16)
                for (k in 0 until 9) {
                    f.paint(if (k % 2 == 0) fa.wall else Rgb.WHITE)
                    f.cylinder(0.72f, 0.3f + k * 0.4f, 0.7f + k * 0.4f, 16, caps = false)
                }
                f.paint(Rgb.hex(0xFFF6FA)); f.with(t(0f, 3.9f, 0f).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, 0.74f, 0.12f, 16, 4) }
                f.paint(fa.accent); f.cylinder(0.08f, 3.9f, 4.8f, 6)
                f.paint(fa.roofColor); f.sphere(0f, 5.3f, 0f, 0.6f, 14, 9)
                f.paint(fa.glow, emi = 0.25f); f.with(t(0f, 5.3f, 0f).mul(Xf.rz(0.5f))) { torus(0f, 0f, 0f, 0.6f, 0.07f, 16, 4) }
            }
            else -> return Models.fortTowerClassic(fa)
        }
        f.bakeGroundAO(0f, 0.9f, 0.68f)
        return f.build()
    }

    // ================================================================= portcullis / door (drops into the ground while a wave marches out)
    fun gate(fa: Faction): MeshData {
        val f = MeshForge()
        when (fa.roof) {
            RoofStyle.NEST -> { // wooden double door with iron bands
                f.paint(fa.stone.scale(0.85f))
                for (k in 0 until 6) f.roundedBox(-0.72f + k * 0.29f, 1.1f, 1.29f, 0.13f, 0.85f, 0.04f, 0.02f, 1)
                f.paint(Rgb.hex(0x2A2830)); for (y in floatArrayOf(0.6f, 1.6f)) f.roundedBox(0f, y, 1.32f, 0.86f, 0.05f, 0.02f, 0.01f, 1)
            }
            RoofStyle.DISH -> { // sliding blast door
                f.paint(Rgb.hex(0x3A4058))
                for (k in 0 until 5) f.roundedBox(0f, 0.35f + k * 0.38f, 1.29f, 0.86f, 0.17f, 0.04f, 0.02f, 1)
                f.paint(fa.glow, emi = 1.4f); f.roundedBox(0f, 1.1f, 1.33f, 0.04f, 0.9f, 0.01f, 0.01f, 1)
            }
            RoofStyle.BONE -> { // jaw of bone teeth
                f.paint(fa.accent.mix(Rgb.WHITE, 0.3f))
                for (k in 0 until 6) f.with(t(-0.75f + k * 0.3f, 0.12f, 1.3f)) { cone(0.12f, 0f, 0.6f, 5) }
                f.paint(fa.glow, emi = 1.0f); f.roundedBox(0f, 0.08f, 1.3f, 0.86f, 0.06f, 0.05f, 0.02f, 1)
            }
            RoofStyle.ICE -> { // ice bars
                f.paint(fa.glow.mix(Rgb.WHITE, 0.5f), emi = 0.4f)
                for (k in 0 until 5) f.with(t(-0.7f + k * 0.35f, 0.25f, 1.29f)) { lathe(floatArrayOf(0.06f, 0f, 0.05f, 1.6f, 0.001f, 1.85f), 5) }
                for (k in 0 until 2) f.roundedBox(0f, 0.8f + k * 0.6f, 1.31f, 0.86f, 0.04f, 0.04f, 0.02f, 1)
            }
            RoofStyle.CANDY -> { // chocolate bar door
                f.paint(Rgb.hex(0x5A2E18))
                for (r in 0 until 3) for (c in 0 until 3) f.roundedBox(-0.56f + c * 0.56f, 0.45f + r * 0.55f, 1.29f, 0.25f, 0.24f, 0.06f, 0.05f, 1)
            }
            else -> return Models.fortGateClassic(fa)
        }
        return f.build()
    }

    // ================================================================= curtain wall behind the keep (static dressing)
    fun wall(f: MeshForge, fa: Faction) {
        when (fa.roof) {
            RoofStyle.NEST -> palisadeWall(f, fa)
            RoofStyle.DISH -> barrierWall(f, fa)
            RoofStyle.CANDY -> waferWall(f, fa)
            RoofStyle.BONE -> boneWall(f, fa)
            else -> Models.citadelWallClassic(f, fa)
        }
    }

    private fun palisadeWall(f: MeshForge, fa: Faction) {
        var x = -11.2f
        var k = 0
        while (x <= 11.2f) {
            val h = 3.0f + (k % 3) * 0.25f
            f.paint(fa.wall.scale(0.88f + (k % 2) * 0.12f))
            f.with(t(x, 0f, 0f)) { cylinder(0.22f, 0f, h, 6, caps = false) }
            f.paint(fa.accent.scale(0.85f))
            f.with(t(x, h, 0f)) { cone(0.22f, 0f, 0.4f, 6, cap = false) }
            x += 0.44f; k++
        }
        f.paint(fa.stone)
        for (y in floatArrayOf(0.9f, 2.3f)) f.roundedBox(0f, y, 0.25f, 11.3f, 0.1f, 0.06f, 0.03f, 1)
        for (s in floatArrayOf(-1f, 1f)) {
            f.push(t(s * 7.2f, 0f, 0.3f));
            f.paint(fa.stone.scale(0.9f))
            for (sx in floatArrayOf(-1f, 1f)) for (sz in floatArrayOf(-1f, 1f)) f.with(t(sx * 0.7f, 0f, sz * 0.7f)) { cylinder(0.13f, 0f, 4.0f, 6) }
            f.paint(fa.wall); f.roundedBox(0f, 4.1f, 0f, 1.0f, 0.12f, 1.0f, 0.03f, 1)
            f.roundedBox(0f, 4.65f, 0f, 0.85f, 0.45f, 0.85f, 0.04f, 1)
            f.paint(fa.roofColor); f.with(t(0f, 5.1f, 0f).mul(Xf.ry(PI_F / 4))) { lathe(floatArrayOf(1.3f, 0f, 0.001f, 0.9f), 4, capBottom = true) }
            f.pop()
        }
    }

    private fun barrierWall(f: MeshForge, fa: Faction) {
        f.paint(fa.wall)
        val g = f.vertexCount
        f.roundedBox(0f, 1.5f, 0f, 11f, 1.5f, 0.7f, 0.35f, 2)
        f.gradientY(0f, 3.0f, 0.75f, 1.08f, g)
        f.paint(fa.stone)
        var x = -10.5f
        while (x < 10.6f) { f.roundedBox(x, 1.5f, 0.71f, 0.04f, 1.3f, 0.02f, 0.01f, 1); x += 1.5f }
        f.paint(fa.glow, emi = 1.6f)
        f.roundedBox(0f, 2.75f, 0.68f, 11f, 0.05f, 0.03f, 0.02f, 1)
        f.paint(fa.roofColor, emi = 1.5f)
        f.roundedBox(0f, 0.5f, 0.71f, 11f, 0.04f, 0.02f, 0.02f, 1)
        for (s in floatArrayOf(-1f, 1f)) for (px in floatArrayOf(4.0f, 8.5f)) {
            f.paint(fa.dark); f.with(t(s * px, 3.0f, 0f)) { cylinder(0.08f, 0f, 2.2f, 6) }
            f.paint(fa.glow, emi = 1.8f); f.sphere(s * px, 5.3f, 0f, 0.18f, 8, 5)
        }
        for (s in floatArrayOf(-1f, 1f)) {
            f.paint(fa.wall.scale(1.05f)); f.with(t(s * 11.4f, 0f, 0f)) { cylinder(1.5f, 0f, 4.2f, 14) }
            f.paint(fa.stone.scale(1.1f)); f.with(t(s * 11.4f, 4.2f, 0f)) { ellipsoid(0f, 0f, 0f, 1.5f, 0.9f, 1.5f, 14, 6, 0f, 0.5f) }
            f.paint(fa.glow, emi = 1.6f); f.with(t(s * 11.4f, 2.6f, 0f).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, 1.52f, 0.05f, 16, 3) }
        }
    }

    private fun waferWall(f: MeshForge, fa: Faction) {
        var x = -11f
        var k = 0
        while (x < 11.01f) {
            f.paint(if (k % 2 == 0) fa.wall else fa.accent)
            f.roundedBox(x + 0.25f, 1.6f, 0f, 0.25f, 1.6f, 0.75f, 0.06f, 1)
            x += 0.5f; k++
        }
        f.paint(Rgb.hex(0xFFF6FA))
        f.roundedBox(0f, 3.25f, 0f, 11.1f, 0.12f, 0.8f, 0.08f, 1)
        for (q in 0 until 22) f.ellipsoid(-10.5f + q * 1.0f, 3.0f - (q % 3) * 0.06f, 0.78f, 0.12f, 0.3f + (q % 3) * 0.08f, 0.08f, 6, 4)
        for (q in 0 until 11) { f.paint(if (q % 2 == 0) fa.roofColor else fa.glow); f.with(t(-10f + q * 2f, 3.37f, 0f)) { lathe(floatArrayOf(0.25f, 0f, 0.16f, 0.25f, 0.001f, 0.32f), 8, capBottom = true) } }
        for (s in floatArrayOf(-1f, 1f)) {
            for (k2 in 0 until 10) { f.paint(if (k2 % 2 == 0) fa.wall else Rgb.WHITE); f.with(t(s * 11.4f, k2 * 0.45f, 0f)) { cylinder(1.3f, 0f, 0.45f, 16, caps = false) } }
            f.paint(fa.roofColor); f.sphere(s * 11.4f, 5.3f, 0f, 1.1f, 14, 9)
        }
    }

    private fun boneWall(f: MeshForge, fa: Faction) {
        f.paint(fa.dark.scale(1.3f))
        val g = f.vertexCount
        f.roundedBox(0f, 1.4f, -0.2f, 11f, 1.4f, 0.7f, 0.2f, 1)
        f.gradientY(0f, 2.8f, 0.75f, 1.05f, g)
        val bone = fa.accent
        // ribs arching over the wall
        var x = -10.5f
        while (x < 10.6f) {
            f.paint(bone.scale(0.95f))
            f.with(t(x, 2.6f, 0.4f)) { torus(0f, 0f, 0f, 0.5f, 0.09f, 10, 4, 0f, PI_F) }
            x += 1.5f
        }
        // skulls on spikes
        for (s in floatArrayOf(-1f, 1f)) for (px in floatArrayOf(3.5f, 7.5f)) {
            f.paint(fa.stone); f.with(t(s * px, 2.8f, 0.3f)) { cylinder(0.06f, 0f, 1.2f, 5) }
            f.paint(bone.mix(Rgb.WHITE, 0.3f)); f.sphere(s * px, 4.15f, 0.3f, 0.35f, 10, 7)
            f.paint(INK); for (e in floatArrayOf(-1f, 1f)) f.sphere(s * px + e * 0.12f, 4.18f, 0.6f, 0.08f, 5, 3)
            f.paint(fa.glow, emi = 1.6f); for (e in floatArrayOf(-1f, 1f)) f.sphere(s * px + e * 0.12f, 4.18f, 0.66f, 0.04f, 4, 3)
        }
        for (s in floatArrayOf(-1f, 1f)) {
            f.paint(bone.scale(0.92f))
            f.with(t(s * 11.4f, 0f, 0f)) { lathe(floatArrayOf(1.6f, 0f, 1.2f, 2.0f, 0.7f, 4.4f, 0.001f, 5.6f), 7, capBottom = false) }
            f.paint(bone)
            f.with(t(s * 11.4f, 4.6f, 0.2f).mul(Xf.rz(-s * 0.8f))) { cone(0.3f, 0f, 1.5f, 6) }
        }
    }
}
