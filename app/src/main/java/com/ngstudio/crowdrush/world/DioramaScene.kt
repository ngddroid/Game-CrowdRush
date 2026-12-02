package com.ngstudio.crowdrush.world

import com.ngstudio.crowdrush.engine.Camera
import com.ngstudio.crowdrush.engine.DecalField
import com.ngstudio.crowdrush.engine.GpuMesh
import com.ngstudio.crowdrush.engine.Lighting
import com.ngstudio.crowdrush.engine.LitInstance
import com.ngstudio.crowdrush.engine.MeshForge
import com.ngstudio.crowdrush.engine.ParticleField
import com.ngstudio.crowdrush.engine.RenderKit
import com.ngstudio.crowdrush.engine.Rgb
import com.ngstudio.crowdrush.engine.Shape
import com.ngstudio.crowdrush.engine.StaticDraw
import com.ngstudio.crowdrush.engine.Xf
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Home-screen showcase: the equipped Blaster on a themed island with a hopping jelly squad,
 * a few grumplings watching from afar, scenery and a slowly orbiting camera.
 */
class DioramaScene(private val kit: RenderKit, private val bank: MeshBank, val theme: ThemeSpec, var cos: Cosmetics, rival: Int = 0) {
    /** Scouts of the player's next rival watch from a far island. */
    var rival: Int = rival
        set(v) { field = v; scouts = bank.grump(Factions.get(v)) }
    private var scouts = bank.grump(Factions.get(rival))
    private val cam = Camera()
    private val light = Lighting()
    private val particles = ParticleField(600)
    private val partA = kit.newParticles(256)
    private val partAdd = kit.newParticles(256)
    private val flats = kit.newFlat(128)
    private var time = 0f
    private val island: StaticDraw
    private val islandTop: StaticDraw
    private val water: StaticDraw
    private val scenery: StaticDraw
    private val squad = Array(14) { i -> floatArrayOf((i / 14f) * 2f * PI.toFloat(), 1.7f + (i % 3) * 0.55f, i * 0.7f) }
    private var spawnT = 0f
    var hopBoost = 0f

    init {
        light.sun = theme.sun; light.sky = theme.ambSky.scale(0.55f); light.ground = theme.ambGround.scale(0.55f)
        light.rim = theme.rim; light.fog = theme.fog; light.skyTop = theme.skyTop; light.skyBottom = theme.skyBottom
        light.glow = theme.sun.scale(0.2f); light.fogNear = 18f; light.fogFar = 60f; light.fogMax = 0.8f
        light.stars = Themes.stars(theme)
        light.normalizeSun()

        val top = MeshForge(); top.paint(Rgb.WHITE)
        // octagon-ish disc top for pattern
        top.disc(4.6f, 0.02f, 32, down = false)
        islandTop = StaticDraw(GpuMesh(top.build()))

        val f = MeshForge()
        f.paint(theme.trackSide)
        f.lathe(floatArrayOf(3.2f, -2.2f, 4.2f, -1.2f, 4.75f, -0.3f, 4.8f, 0.0f), 32)
        f.paint(theme.trim)
        f.with(Xf.t(0f, 0.05f, 0f).mul(Xf.rx(PI.toFloat() / 2))) { torus(0f, 0f, 0f, 4.72f, 0.16f, 40, 6) }
        island = StaticDraw(GpuMesh(f.build()))

        val w = MeshForge(); w.paint(Rgb.WHITE)
        w.groundQuad(-60f, 60f, 60f, -60f, LAVA_Y, 4, 4)
        water = StaticDraw(GpuMesh(w.build()))

        val s = MeshForge()
        val rng = java.util.Random(theme.id * 31L + 5)
        val kinds = Scenery.kinds(theme.props)
        for (k in 0 until 26) {
            val a = rng.nextFloat() * 2f * PI.toFloat()
            val r = 7.5f + rng.nextFloat() * 9f
            val x = cos(a) * r; val z = sin(a) * r
            if (z > 2f && kotlin.math.abs(x) < 6f) continue // keep the front view clear
            s.push(Xf.trs(x, -0.9f + 0.9f, z, rotY = rng.nextFloat() * 6.28f, sx = 0.9f + rng.nextFloat() * 0.8f))
            var kind = rng.nextInt(kinds)
            // the glowing lava shards read as stray red lines around the home island: use a plain dark spire instead
            if (theme.props == PropSet.LAVA && kind == 1) kind = 3
            Scenery.build(s, theme.props, kind, rng)
            s.pop()
        }
        // little islands under the scenery
        for (k in 0 until 7) {
            val a = k / 7f * 2f * PI.toFloat() + 0.4f
            val r = 11f
            s.paint(theme.terrainA)
            s.with(Xf.t(cos(a) * r, ISLE_TOP, sin(a) * r)) { lathe(floatArrayOf(4.5f, -0.4f, 4.2f, 0.0f, 0.001f, 0.0f), 18) }
        }
        scenery = StaticDraw(GpuMesh(s.build()))
    }

    private companion object {
        /** Lava plane height. */
        const val LAVA_Y = -0.9f
        /** Top of the small outer islands: kept clearly above the lava, or the two surfaces z-fight into orange stripes. */
        const val ISLE_TOP = LAVA_Y + 0.12f
    }

    fun release() { island.delete(); islandTop.delete(); water.delete(); scenery.delete() }

    fun update(dt: Float, aspect: Float) {
        time += dt
        kit.time = time
        hopBoost = kotlin.math.max(0f, hopBoost - dt)
        val orbit = sin(time * 0.18f) * 0.35f
        cam.aspect = aspect
        cam.fov = if (aspect < 0.6f) 44f else 36f
        cam.eyeX = sin(orbit) * 17f
        cam.eyeZ = cos(orbit) * 17f
        cam.eyeY = 8.5f
        cam.tgtX = 0f; cam.tgtY = 0.2f; cam.tgtZ = 0f
        cam.update(dt)
        particles.update(dt)
        spawnT -= dt
        if (spawnT <= 0f) {
            spawnT = 0.18f
            val a = particles.rand() * 6.28f
            particles.spawn(cos(a) * 5f, 0.2f, sin(a) * 5f, 0f, 0.7f, 0f, 3f, 0.1f, 0.02f, Rgb(1f, 0.95f, 0.7f), 0.9f, Shape.SPARK, add = true)
        }
    }

    fun celebrate() {
        hopBoost = 1.5f
        particles.burst(0f, 2f, 0f, 50, 6f, 1.8f, 0.15f, 0.12f, Pal.GOLD, Shape.CONFETTI, gravity = -6f, spinV = 12f)
        particles.burst(0f, 2f, 0f, 40, 6f, 1.8f, 0.15f, 0.12f, Pal.PINK, Shape.CONFETTI, gravity = -6f, spinV = 12f)
    }

    fun draw() {
        bank.clearAll(); flats.clear(); partA.clear(); partAdd.clear()
        kit.begin3D()
        kit.drawSky(light)
        kit.beginGround(cam, light)
        kit.groundPattern(theme.liquidPattern, theme.liquidA, theme.liquidB); water.draw()
        kit.groundPattern(theme.trackPattern, theme.trackA, theme.trackB); islandTop.draw()
        kit.beginLit(cam, light, 0.15f, 0f)
        island.draw(); scenery.draw()

        // cannon in the centre, turned toward the camera a bit
        val skin = cos.blaster
        val yaw = PI.toFloat() + 0.55f + sin(time * 0.6f) * 0.2f
        val cs = 1.3f
        val veh = cos.vehicle
        val hov = Cannons.hover(veh) * cs + (if (veh.cls == com.ngstudio.crowdrush.sim.VehicleClass.HELI) sin(time * 2f) * 0.1f else 0f)
        LitInstance.putYaw(bank.vehicleBody(skin, veh), 0f, hov, 0f, cs, yaw)
        val wl = Cannons.wheels(veh); val ws = Cannons.wheelScale(veh)
        var wi = 0
        while (wi < wl.size) {
            val sx = wl[wi]; val wz = wl[wi + 1]; wi += 2
            val c = cos(yaw); val s = sin(yaw)
            val wx = sx * c + wz * s; val wzz = -sx * s + wz * c
            LitInstance.putYaw(bank.wheel, wx * cs, 0.26f * cs * ws, wzz * cs, cs * ws, yaw, tint = skin.wheel, tintAmt = 1f)
        }
        if (veh.cls == com.ngstudio.crowdrush.sim.VehicleClass.HELI) {
            val c = cos(yaw); val s = sin(yaw)
            LitInstance.putYaw(bank.rotor, 0.15f * s * cs, hov + 1.22f * cs, 0.15f * c * cs, cs, time * 14f)
        }
        DecalField.put(flats, 0f, 0.04f, 0f, 0f, 1.9f, 1.9f, 0f, 0f, Rgb.BLACK, 0.45f)

        // the squad marches in a ring around the cannon
        val hb = bank.jellyHi(cos.jelly.hat)
        for (j in squad) {
            val a = j[0] + time * 0.25f
            val r = j[1]
            val x = cos(a) * r; val z = sin(a) * r
            // heading along the circle (counter-clockwise), model faces -z
            val face = kotlin.math.atan2(sin(a), -cos(a))
            val cheer = hopBoost > 0f
            LitInstance.putYaw(hb, x, if (cheer) kotlin.math.abs(sin(time * 9f + j[2])) * 0.35f else 0f, z, 1.45f, face, tint = cos.jelly.color, tintAmt = 1f,
                phase = j[2], amp = if (cheer) 0.3f else 0.75f, type = 7f)
            DecalField.put(flats, x, 0.04f, z, 0f, 0.42f, 0.42f, 0f, 0f, Rgb.BLACK, 0.35f)
        }
        // the equipped hero stands guard
        val heroT = cos.hero.coerceIn(0, Figures.heroColors.size - 1)
        LitInstance.putYaw(bank.hero(heroT), 2.6f, 0f, 1.3f, 2.2f, PI.toFloat() * 0.85f, phase = 1f, amp = 0.12f, type = 7f)
        DecalField.put(flats, 2.6f, 0.04f, 1.3f, 0f, 0.8f, 0.8f, 0f, 0f, Rgb.BLACK, 0.4f)
        // enemy scouts plotting on a far island
        for (k in 0 until 4) {
            val a = -2.2f + k * 0.3f
            val x = cos(a) * 11f; val z = sin(a) * 11f
            LitInstance.putYaw(scouts, x, ISLE_TOP, z, 1.8f, kotlin.math.atan2(x, z), phase = k.toFloat(), amp = 0.25f, type = 7f)
        }

        kit.litMaterial(0.5f, 0f, edge = 0.25f); bank.vehicleBody(skin, veh).draw(); bank.rotor.draw()
        kit.litMaterial(0.15f, 0f); bank.wheel.draw()
        kit.litMaterial(0.32f, 0.08f, edge = 0.42f); scouts.draw()
        kit.litMaterial(0.38f, 0.1f, edge = 0.42f); hb.draw(); bank.hero(heroT).draw()

        kit.drawFlat(cam, flats)
        particles.emit(partA, partAdd)
        kit.drawParticles(cam, partA, partAdd)
    }
}
