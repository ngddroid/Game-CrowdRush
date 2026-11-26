package com.ngstudio.crowdrush.world

import com.ngstudio.crowdrush.engine.MeshData
import com.ngstudio.crowdrush.engine.MeshForge
import com.ngstudio.crowdrush.engine.Rgb
import com.ngstudio.crowdrush.engine.Xf
import com.ngstudio.crowdrush.sim.CannonType
import com.ngstudio.crowdrush.sim.Vehicle
import com.ngstudio.crowdrush.sim.VehicleClass
import com.ngstudio.crowdrush.sim.Vehicles
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Procedural cannons. The carriage is shared; the barrel cluster depends on the [CannonType] and the
 * colours on the paint job ([BlasterSkin]). Model faces −z, ground at y = 0, wheels are separate meshes.
 */
object Cannons {
    private const val PI_F = PI.toFloat()
    const val AXIS_Y = 0.78f

    /** Original field cannon with a given firing pattern (kept for previews and tests). */
    fun build(skin: BlasterSkin, type: CannonType): MeshData = buildVehicle(skin, Vehicles.get(type.ordinal))

    // ================================================================= fleet
    /** Weapon mount for a vehicle: y, z and scale of the barrel cluster (model units, before BLASTER_VIS). */
    fun mount(v: Vehicle): FloatArray = when (v.cls) {
        VehicleClass.CANNON -> floatArrayOf(AXIS_Y + (if (v.style == Vehicles.BASTION) 0.12f else 0f), 0f, 1f)
        VehicleClass.TANK -> floatArrayOf(0.88f, -0.25f, 0.92f)
        VehicleClass.PANZER -> floatArrayOf(0.98f, -0.35f, 1.08f)
        VehicleClass.ARMY -> when (v.style) { 0 -> floatArrayOf(1.02f, 0.25f, 0.72f); 1 -> floatArrayOf(1.12f, 0.35f, 0.82f); else -> floatArrayOf(1.05f, -0.05f, 0.8f) }
        VehicleClass.HELI -> floatArrayOf(0.2f, -0.45f, 0.6f)
    }

    /** Height the vehicle body hovers at (helicopters fly over the rail). */
    fun hover(v: Vehicle): Float = if (v.cls == VehicleClass.HELI) 1.15f else 0f

    /** Wheel instances drawn by the scene: x, z pairs and the wheel scale; empty = tracks / no wheels. */
    fun wheels(v: Vehicle): FloatArray = when {
        v.cls == VehicleClass.CANNON && v.style != Vehicles.BASTION -> floatArrayOf(-0.64f, -0.38f, -0.64f, 0.38f, 0.64f, -0.38f, 0.64f, 0.38f)
        v.cls == VehicleClass.ARMY -> floatArrayOf(-0.66f, -0.55f, -0.66f, 0.55f, 0.66f, -0.55f, 0.66f, 0.55f)
        else -> FloatArray(0)
    }
    fun wheelScale(v: Vehicle) = if (v.cls == VehicleClass.ARMY) 1.25f else 1f

    fun buildVehicle(skin: BlasterSkin, v: Vehicle): MeshData {
        val f = MeshForge()
        val trimEmi = if (skin.glowTrim) 0.9f else 0.06f
        when (v.cls) {
            VehicleClass.CANNON -> when (v.style) {
                Vehicles.BASTION -> bastion(f, skin, trimEmi)
                Vehicles.ROYAL -> { carriage(f, skin, trimEmi); royal(f, skin) }
                Vehicles.IRON -> { carriage(f, skin, trimEmi); iron(f, skin) }
                else -> carriage(f, skin, trimEmi)
            }
            VehicleClass.TANK -> tank(f, skin, trimEmi, v.style)
            VehicleClass.PANZER -> panzer(f, skin, trimEmi, v.style)
            VehicleClass.ARMY -> army(f, skin, trimEmi, v.style)
            VehicleClass.HELI -> heli(f, skin, trimEmi, v.style)
        }
        val m = mount(v)
        f.with(Xf.t(0f, m[0], m[1]).mul(Xf.s(m[2])).mul(Xf.t(0f, -AXIS_Y, 0f))) { weapons(this, skin, v.fire, trimEmi) }
        if (v.cls != VehicleClass.HELI) f.bakeGroundAO(0f, 0.4f, 0.72f)
        return f.build()
    }

    /** Barrel cluster for a firing pattern, built around (0, AXIS_Y, −0.15) pointing −z. */
    private fun weapons(f: MeshForge, skin: BlasterSkin, type: CannonType, trimEmi: Float) {
        when (type) {
            CannonType.ROOKIE -> barrel(f, skin, 0f, AXIS_Y, 0f, 0f, 1f, 1.15f, trimEmi)
            CannonType.TWIN -> for (s in floatArrayOf(-1f, 1f)) barrel(f, skin, s * 0.2f, AXIS_Y, 0f, 0f, 0.78f, 1.15f, trimEmi)
            CannonType.SPREAD -> {
                barrel(f, skin, 0f, AXIS_Y + 0.02f, 0f, 0f, 0.74f, 1.2f, trimEmi)
                for (s in floatArrayOf(-1f, 1f)) barrel(f, skin, s * 0.24f, AXIS_Y - 0.03f, s * 0.32f, 0f, 0.66f, 1.0f, trimEmi)
            }
            CannonType.GATLING -> gatling(f, skin, trimEmi)
            CannonType.PLASMA -> plasma(f, skin)
            CannonType.MORTAR -> barrel(f, skin, 0f, AXIS_Y - 0.06f, 0f, 0.62f, 1.75f, 0.72f, trimEmi, muzzle = false)
            CannonType.STORM -> {
                for (sy in floatArrayOf(-1f, 1f)) for (sx in floatArrayOf(-1f, 1f)) barrel(f, skin, sx * 0.17f, AXIS_Y + sy * 0.1f, 0f, 0f, 0.6f, 1.05f, trimEmi)
                f.paint(skin.body.scale(0.8f))
                f.roundedBox(0f, AXIS_Y, 0.1f, 0.34f, 0.24f, 0.22f, 0.06f, 1)
                f.paint(skin.accent, emi = 0.3f)
                for (s in floatArrayOf(-1f, 1f)) f.roundedBox(s * 0.35f, AXIS_Y, 0.08f, 0.02f, 0.14f, 0.16f, 0.01f, 1)
            }
        }
    }

    // ---------------------------------------------------------------- cannon variants
    private fun turretHousing(f: MeshForge, skin: BlasterSkin, trimEmi: Float, y0: Float) {
        f.paint(skin.body.scale(0.6f))
        f.cylinder(0.5f, y0, y0 + 0.08f, 20)
        f.paint(skin.trim, emi = trimEmi)
        f.with(Xf.t(0f, y0 + 0.08f, 0f).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, 0.5f, 0.035f, 22, 5) }
        f.paint(skin.body)
        val g1 = f.vertexCount
        f.lathe(floatArrayOf(0.46f, y0 + 0.08f, 0.47f, y0 + 0.18f, 0.42f, y0 + 0.42f, 0.3f, y0 + 0.58f, 0.001f, y0 + 0.62f), 20)
        f.gradientY(y0 + 0.08f, y0 + 0.62f, 0.85f, 1.12f, g1)
    }

    /** Fortified ring base with sandbags (no wheels: it slides on a skid). */
    private fun bastion(f: MeshForge, skin: BlasterSkin, trimEmi: Float) {
        val stone = skin.wheel.mix(Rgb.hex(0x8A8F9A), 0.6f)
        f.paint(stone.scale(0.75f))
        f.lathe(floatArrayOf(0.98f, 0f, 1.02f, 0.12f, 0.92f, 0.5f, 0.8f, 0.56f, 0.001f, 0.56f), 8)
        f.paint(skin.trim, emi = trimEmi)
        f.with(Xf.t(0f, 0.5f, 0f).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, 0.86f, 0.04f, 24, 4) }
        // sandbag ring
        for (k in 0 until 12) {
            val a = k / 12f * 2 * PI_F
            f.paint(Rgb.hex(0xC8B07A).scale(0.88f + (k % 3) * 0.06f))
            f.with(Xf.t(cos(a) * 1.02f, 0.15f, sin(a) * 1.02f).mul(Xf.ry(-a))) { ellipsoid(0f, 0f, 0f, 0.14f, 0.12f, 0.28f, 8, 4) }
        }
        turretHousing(f, skin, trimEmi, 0.56f)
        f.paint(skin.accent, emi = 0.1f)
        f.roundedBox(0f, 0.75f, 0.5f, 0.28f, 0.12f, 0.1f, 0.04f, 1)
    }

    /** Gold rings, crown finial and velvet side panels on the field carriage. */
    private fun royal(f: MeshForge, skin: BlasterSkin) {
        f.paint(Pal.GOLD, emi = 0.2f)
        f.with(Xf.t(0f, 0.72f, 0f).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, 0.47f, 0.035f, 22, 5) }
        f.cylinder(0.12f, 1.07f, 1.14f, 12)
        for (k in 0 until 5) {
            val a = k / 5f * 2f * PI_F
            f.with(Xf.t(cos(a) * 0.1f, 1.12f, sin(a) * 0.1f)) { cone(0.035f, 0f, 0.12f, 4) }
        }
        f.paint(Rgb.hex(0xFF4FD8), emi = 0.8f)
        f.sphere(0f, 1.2f, 0f, 0.05f, 6, 4)
        f.paint(Rgb.hex(0x8A1C3A))
        for (s in floatArrayOf(-1f, 1f)) f.roundedBox(s * 0.62f, 0.32f, 0.06f, 0.02f, 0.08f, 0.4f, 0.02f, 1)
        f.paint(Pal.GOLD, emi = 0.15f)
        for (s in floatArrayOf(-1f, 1f)) f.roundedBox(s * 0.635f, 0.32f, 0.06f, 0.01f, 0.02f, 0.38f, 0.01f, 1)
    }

    /** Riveted iron plates and a smokestack. */
    private fun iron(f: MeshForge, skin: BlasterSkin) {
        f.paint(Rgb.hex(0x6B7385))
        for (s in floatArrayOf(-1f, 1f)) for (k in 0 until 5) f.sphere(s * 0.59f, 0.36f, -0.36f + k * 0.2f, 0.03f, 5, 3)
        f.paint(Rgb.hex(0x3A3F4E))
        f.with(Xf.t(-0.34f, 0.42f, 0.4f)) { cylinder(0.07f, 0f, 0.62f, 10) }
        f.paint(Rgb.hex(0x1B1F2B))
        f.with(Xf.t(-0.34f, 1.04f, 0.4f)) { lathe(floatArrayOf(0.07f, 0f, 0.11f, 0.06f, 0.11f, 0.12f), 10) }
        f.paint(skin.wheel.mix(Rgb.hex(0x9AA3B5), 0.5f))
        f.roundedBox(0f, 0.47f, -0.45f, 0.42f, 0.06f, 0.08f, 0.03f, 1)
    }

    // ---------------------------------------------------------------- tanks & panzers
    private fun tracks(f: MeshForge, halfW: Float, len: Float, h: Float) {
        for (s in floatArrayOf(-1f, 1f)) {
            f.paint(Rgb.hex(0x22252E))
            f.roundedBox(s * halfW, h, 0f, 0.2f, h, len, h * 0.9f, 2)
            f.paint(Rgb.hex(0x3A3F4E))
            val n = (len * 3.4f).toInt().coerceAtLeast(3)
            for (k in 0 until n) {
                val z = -len + 0.18f + k * (2 * len - 0.36f) / (n - 1)
                f.with(Xf.t(s * (halfW + 0.2f), h, z).mul(Xf.rz(PI_F / 2))) { cylinder(h * 0.72f, -0.015f, 0.015f, 10) }
            }
            f.paint(Rgb.hex(0x5A6070))
            for (k in 0 until n) {
                val z = -len + 0.18f + k * (2 * len - 0.36f) / (n - 1)
                f.with(Xf.t(s * (halfW + 0.215f), h, z).mul(Xf.rz(PI_F / 2))) { cylinder(h * 0.25f, -0.01f, 0.01f, 6) }
            }
        }
    }

    private fun tank(f: MeshForge, skin: BlasterSkin, trimEmi: Float, style: Int) {
        tracks(f, 0.62f, 0.9f, 0.24f)
        f.paint(skin.body.scale(0.85f))
        val g0 = f.vertexCount
        f.roundedBox(0f, 0.5f, 0.05f, 0.62f, 0.17f, 0.88f, 0.08f, 1)
        f.gradientY(0.33f, 0.67f, 0.8f, 1.08f, g0)
        // sloped glacis plate
        f.with(Xf.t(0f, 0.5f, -0.88f).mul(Xf.rx(0.6f))) { roundedBox(0f, 0f, 0f, 0.6f, 0.04f, 0.2f, 0.03f, 1) }
        // track guards
        f.paint(skin.body.scale(0.7f))
        for (s in floatArrayOf(-1f, 1f)) f.roundedBox(s * 0.82f, 0.5f, 0f, 0.16f, 0.03f, 0.95f, 0.02f, 1)
        f.paint(skin.trim, emi = trimEmi)
        f.roundedBox(0f, 0.68f, 0.05f, 0.6f, 0.012f, 0.86f, 0.01f, 1)
        // turret
        f.paint(skin.body)
        val g1 = f.vertexCount
        if (style == 0) f.lathe(floatArrayOf(0.48f, 0.66f, 0.47f, 0.78f, 0.4f, 0.96f, 0.22f, 1.06f, 0.001f, 1.08f), 18)
        else f.roundedBox(0f, 0.86f, 0.05f, 0.52f, 0.2f, 0.6f, 0.12f, 2)
        f.gradientY(0.66f, 1.08f, 0.85f, 1.12f, g1)
        f.paint(skin.body.scale(0.6f))
        f.cylinder(0.14f, 1.02f, 1.12f, 12)
        f.paint(Rgb.hex(0x3A3F4E))
        f.with(Xf.t(0.3f, 1.0f, 0.35f)) { cylinder(0.012f, 0f, 0.6f, 4) }
        f.paint(skin.accent, emi = 0.4f)
        f.sphere(0.3f, 1.62f, 0.35f, 0.03f, 5, 3)
        // tool box at the back
        f.paint(skin.accent, emi = 0.06f)
        f.roundedBox(0f, 0.72f, 0.82f, 0.32f, 0.08f, 0.08f, 0.03f, 1)
    }

    private fun panzer(f: MeshForge, skin: BlasterSkin, trimEmi: Float, style: Int) {
        tracks(f, 0.68f, 1.08f, 0.24f)
        // side skirts
        f.paint(skin.body.scale(0.72f))
        for (s in floatArrayOf(-1f, 1f)) f.with(Xf.t(s * 0.92f, 0.36f, 0f).mul(Xf.rz(s * 0.08f))) { roundedBox(0f, 0f, 0f, 0.03f, 0.18f, 1.05f, 0.02f, 1) }
        // sloped hull
        f.paint(skin.body.scale(0.85f))
        val g0 = f.vertexCount
        f.roundedBox(0f, 0.52f, 0.1f, 0.66f, 0.18f, 0.95f, 0.06f, 1)
        f.with(Xf.t(0f, 0.55f, -0.95f).mul(Xf.rx(0.9f))) { roundedBox(0f, 0f, 0f, 0.64f, 0.04f, 0.28f, 0.03f, 1) }
        f.with(Xf.t(0f, 0.5f, 1.05f).mul(Xf.rx(-0.7f))) { roundedBox(0f, 0f, 0f, 0.64f, 0.04f, 0.18f, 0.03f, 1) }
        f.gradientY(0.3f, 0.75f, 0.8f, 1.08f, g0)
        // angular turret
        f.paint(skin.body)
        val g1 = f.vertexCount
        f.roundedBox(0f, 0.86f, 0.05f, 0.5f, 0.17f, 0.62f, 0.05f, 1)
        f.with(Xf.t(0f, 0.86f, -0.62f).mul(Xf.rx(0.5f))) { roundedBox(0f, 0f, 0f, 0.48f, 0.15f, 0.06f, 0.03f, 1) }
        f.gradientY(0.69f, 1.03f, 0.85f, 1.12f, g1)
        f.paint(skin.trim, emi = trimEmi)
        f.roundedBox(0f, 1.035f, 0.05f, 0.46f, 0.012f, 0.58f, 0.01f, 1)
        // commander cupola and spare track links / exhausts
        f.paint(skin.body.scale(0.65f))
        f.with(Xf.t(-0.22f, 1.03f, 0.25f)) { cylinder(0.13f, 0f, 0.1f, 10) }
        if (style == 1) {
            f.paint(Rgb.hex(0x22252E))
            for (k in 0 until 4) f.roundedBox(-0.35f + k * 0.23f, 0.72f, 0.95f, 0.1f, 0.04f, 0.06f, 0.02f, 1)
        } else {
            f.paint(Rgb.hex(0x3A3F4E))
            for (s in floatArrayOf(-1f, 1f)) f.with(Xf.t(s * 0.45f, 0.62f, 1.05f).mul(Xf.rx(PI_F / 2))) { cylinder(0.06f, 0f, 0.14f, 8) }
        }
        f.paint(skin.accent, emi = 0.15f)
        f.roundedBox(0.36f, 0.78f, -0.3f, 0.06f, 0.06f, 0.06f, 0.02f, 1)
    }

    // ---------------------------------------------------------------- army vehicles
    private fun army(f: MeshForge, skin: BlasterSkin, trimEmi: Float, style: Int) {
        f.paint(Rgb.hex(0x2A2F3D))
        f.roundedBox(0f, 0.36f, 0f, 0.58f, 0.06f, 0.88f, 0.03f, 1)
        when (style) {
            0 -> { // jeep: low tub, hood, windshield frame, roll bar
                f.paint(skin.body.scale(0.9f))
                val g0 = f.vertexCount
                f.roundedBox(0f, 0.56f, 0.15f, 0.6f, 0.16f, 0.72f, 0.1f, 2)
                f.roundedBox(0f, 0.56f, -0.65f, 0.55f, 0.13f, 0.3f, 0.1f, 2)
                f.gradientY(0.4f, 0.72f, 0.82f, 1.08f, g0)
                f.paint(Rgb.hex(0x3A3F4E))
                f.roundedBox(0f, 0.86f, -0.32f, 0.52f, 0.17f, 0.02f, 0.02f, 1)
                f.paint(Rgb.hex(0x9FE7FF), emi = 0.25f)
                f.roundedBox(0f, 0.86f, -0.335f, 0.46f, 0.13f, 0.01f, 0.01f, 1)
                f.paint(Rgb.hex(0x3A3F4E))
                f.tube(floatArrayOf(-0.5f, 0.7f, 0.55f, -0.5f, 1.05f, 0.5f, 0.5f, 1.05f, 0.5f, 0.5f, 0.7f, 0.55f), 0.035f, 6)
                f.paint(Rgb.hex(0xFFE36B), emi = 0.9f)
                for (s in floatArrayOf(-1f, 1f)) f.sphere(s * 0.38f, 0.58f, -0.95f, 0.07f, 8, 5)
            }
            1 -> { // truck: cab in front, flatbed behind
                f.paint(skin.body)
                val g0 = f.vertexCount
                f.roundedBox(0f, 0.78f, -0.55f, 0.58f, 0.36f, 0.34f, 0.12f, 2)
                f.gradientY(0.42f, 1.14f, 0.82f, 1.1f, g0)
                f.paint(Rgb.hex(0x9FE7FF), emi = 0.25f)
                f.roundedBox(0f, 0.92f, -0.89f, 0.5f, 0.14f, 0.01f, 0.01f, 1)
                f.paint(skin.body.scale(0.75f))
                f.roundedBox(0f, 0.5f, 0.38f, 0.6f, 0.1f, 0.52f, 0.04f, 1)
                for (s in floatArrayOf(-1f, 1f)) f.roundedBox(s * 0.58f, 0.66f, 0.38f, 0.03f, 0.1f, 0.5f, 0.02f, 1)
                f.paint(Rgb.hex(0xFFE36B), emi = 0.9f)
                for (s in floatArrayOf(-1f, 1f)) f.sphere(s * 0.4f, 0.62f, -0.9f, 0.07f, 8, 5)
            }
            else -> { // APC: sloped armoured box
                f.paint(skin.body.scale(0.9f))
                val g0 = f.vertexCount
                f.roundedBox(0f, 0.66f, 0.05f, 0.62f, 0.27f, 0.85f, 0.1f, 2)
                f.with(Xf.t(0f, 0.66f, -0.85f).mul(Xf.rx(0.7f))) { roundedBox(0f, 0f, 0f, 0.6f, 0.04f, 0.3f, 0.03f, 1) }
                f.gradientY(0.38f, 0.94f, 0.8f, 1.1f, g0)
                f.paint(Rgb.hex(0x9FE7FF), emi = 0.25f)
                for (s in floatArrayOf(-1f, 1f)) f.roundedBox(s * 0.25f, 0.84f, -0.98f, 0.12f, 0.04f, 0.01f, 0.01f, 1)
                f.paint(skin.trim, emi = trimEmi)
                for (s in floatArrayOf(-1f, 1f)) f.roundedBox(s * 0.625f, 0.66f, 0.05f, 0.01f, 0.03f, 0.8f, 0.01f, 1)
            }
        }
        // weapon pedestal
        f.paint(skin.body.scale(0.6f))
        val m = mount(Vehicle(0, "", VehicleClass.ARMY, CannonType.ROOKIE, style, 0, 0, 0f))
        f.with(Xf.t(0f, 0f, m[1])) { cylinder(0.12f, 0.6f, m[0] - 0.1f, 10) }
        f.paint(skin.trim, emi = trimEmi)
        f.with(Xf.t(0f, m[0] - 0.12f, m[1]).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, 0.26f, 0.04f, 16, 4) }
    }

    // ---------------------------------------------------------------- helicopters
    private fun heli(f: MeshForge, skin: BlasterSkin, trimEmi: Float, style: Int) {
        // skids
        f.paint(Rgb.hex(0x3A3F4E))
        for (s in floatArrayOf(-1f, 1f)) {
            f.tube(floatArrayOf(s * 0.42f, 0.02f, -0.7f, s * 0.42f, 0.0f, -0.6f, s * 0.42f, 0.0f, 0.55f, s * 0.42f, 0.04f, 0.65f), 0.03f, 6)
            for (z in floatArrayOf(-0.35f, 0.35f)) f.tube(floatArrayOf(s * 0.42f, 0.02f, z, s * 0.3f, 0.32f, z), 0.025f, 5)
        }
        // fuselage
        f.paint(skin.body)
        val g0 = f.vertexCount
        f.ellipsoid(0f, 0.62f, 0f, 0.46f, 0.4f, 0.85f, 18, 10)
        f.gradientY(0.22f, 1.02f, 0.78f, 1.12f, g0)
        f.paint(skin.body.scale(0.8f))
        f.ellipsoid(0f, 0.42f, 0.1f, 0.4f, 0.14f, 0.7f, 14, 6)
        // cockpit glass
        f.paint(Rgb.hex(0x7CE6FF), emi = 0.35f)
        f.ellipsoid(0f, 0.72f, -0.48f, 0.34f, 0.27f, 0.4f, 14, 8, 0f, 0.62f)
        f.paint(Rgb.WHITE, emi = 0.6f)
        f.ellipsoid(-0.12f, 0.9f, -0.62f, 0.07f, 0.04f, 0.1f, 6, 3)
        // tail boom, fin and tail rotor
        f.paint(skin.body.scale(0.9f))
        f.tube(floatArrayOf(0f, 0.7f, 0.6f, 0f, 0.8f, 1.3f, 0f, 0.92f, 1.95f), 0.11f, 10)
        f.with(Xf.t(0f, 1.05f, 1.95f).mul(Xf.rx(-0.35f))) { roundedBox(0f, 0f, 0f, 0.03f, 0.28f, 0.14f, 0.02f, 1) }
        f.roundedBox(0f, 0.88f, 1.85f, 0.32f, 0.03f, 0.1f, 0.02f, 1)
        f.paint(Rgb.hex(0x2A2F3D))
        f.with(Xf.t(0.06f, 1.08f, 2.0f).mul(Xf.rz(PI_F / 2))) { cylinder(0.24f, -0.01f, 0.01f, 12) }
        f.paint(skin.trim, emi = trimEmi)
        f.with(Xf.t(0f, 0.62f, 0f).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, 0.44f, 0.02f, 20, 4, 0f, PI_F) }
        // engine hump + rotor mast
        f.paint(skin.body.scale(0.85f))
        f.roundedBox(0f, 1.02f, 0.15f, 0.22f, 0.1f, 0.35f, 0.08f, 1)
        f.paint(Rgb.hex(0x3A3F4E))
        f.cylinder(0.05f, 1.08f, 1.22f, 8)
        if (style == 1) { // stub wings with pods
            f.paint(skin.body.scale(0.7f))
            f.roundedBox(0f, 0.5f, 0.05f, 0.85f, 0.03f, 0.14f, 0.02f, 1)
            f.paint(skin.accent, emi = 0.1f)
            for (s in floatArrayOf(-1f, 1f)) f.with(Xf.t(s * 0.78f, 0.44f, 0.05f).mul(Xf.rx(PI_F / 2))) { cylinder(0.07f, -0.25f, 0.25f, 10) }
        }
        f.paint(Rgb.hex(0xFF4B5C), emi = 1.0f)
        f.sphere(0f, 0.95f, 2.0f, 0.04f, 6, 4)
    }

    /** Main rotor: 4 blades + hub, spun around y by the scene. */
    fun rotor(): MeshData {
        val f = MeshForge()
        f.paint(Rgb.hex(0x2A2F3D))
        for (k in 0 until 4) {
            val a = k / 4f * 2 * PI_F
            f.with(Xf.ry(a)) { roundedBox(0.85f, 0f, 0f, 0.85f, 0.015f, 0.07f, 0.012f, 1) }
        }
        f.paint(Rgb.hex(0x9AA3B5))
        f.cylinder(0.09f, -0.04f, 0.05f, 10)
        return f.build()
    }

    /** Barrel tips for muzzle flashes, in vehicle model units (x, y, z triples), before BLASTER_VIS. */
    fun muzzles(v: Vehicle): FloatArray {
        val base = when (v.fire) {
            CannonType.ROOKIE -> floatArrayOf(0f, AXIS_Y, -1.45f)
            CannonType.TWIN -> floatArrayOf(-0.2f, AXIS_Y, -1.45f, 0.2f, AXIS_Y, -1.45f)
            CannonType.SPREAD -> floatArrayOf(0f, AXIS_Y, -1.5f, -0.55f, AXIS_Y, -1.25f, 0.55f, AXIS_Y, -1.25f)
            CannonType.GATLING -> floatArrayOf(0f, AXIS_Y, -1.35f)
            CannonType.PLASMA -> floatArrayOf(0f, AXIS_Y, -1.65f)
            CannonType.MORTAR -> floatArrayOf(0f, AXIS_Y + 0.75f, -0.75f)
            CannonType.STORM -> floatArrayOf(-0.17f, AXIS_Y + 0.1f, -1.3f, 0.17f, AXIS_Y + 0.1f, -1.3f, -0.17f, AXIS_Y - 0.1f, -1.3f, 0.17f, AXIS_Y - 0.1f, -1.3f)
        }
        val m = mount(v)
        val h = hover(v)
        val out = FloatArray(base.size)
        for (i in base.indices step 3) {
            out[i] = base[i] * m[2]
            out[i + 1] = m[0] + (base[i + 1] - AXIS_Y) * m[2] + h
            out[i + 2] = m[1] + base[i + 2] * m[2]
        }
        return out
    }

    private fun carriage(f: MeshForge, skin: BlasterSkin, trimEmi: Float) {
        // chassis slab with beveled edges
        f.paint(skin.body.scale(0.82f))
        val g0 = f.vertexCount
        f.roundedBox(0f, 0.3f, 0.06f, 0.58f, 0.13f, 0.58f, 0.09f, 1)
        f.gradientY(0.17f, 0.43f, 0.75f, 1.05f, g0)
        // side skirts (cover the axle ends)
        f.paint(skin.wheel.scale(1.2f))
        for (s in floatArrayOf(-1f, 1f)) f.roundedBox(s * 0.6f, 0.36f, 0.06f, 0.05f, 0.06f, 0.5f, 0.03f, 1)
        // trim stripe around the chassis
        f.paint(skin.trim, emi = trimEmi)
        f.roundedBox(0f, 0.41f, 0.06f, 0.6f, 0.022f, 0.6f, 0.02f, 1)
        // turret ring and rotating housing
        f.paint(skin.body.scale(0.6f))
        f.cylinder(0.5f, 0.42f, 0.5f, 20)
        f.paint(skin.trim, emi = trimEmi)
        f.with(Xf.t(0f, 0.5f, 0f).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, 0.5f, 0.035f, 22, 5) }
        f.paint(skin.body)
        val g1 = f.vertexCount
        f.lathe(floatArrayOf(0.46f, 0.5f, 0.47f, 0.6f, 0.42f, 0.84f, 0.3f, 1.0f, 0.001f, 1.04f), 20)
        f.gradientY(0.5f, 1.04f, 0.85f, 1.12f, g1)
        // hatch + periscope on the top (visible from the camera behind)
        f.paint(skin.body.scale(0.7f))
        f.cylinder(0.16f, 1.0f, 1.07f, 14)
        f.paint(skin.trim, emi = trimEmi)
        f.with(Xf.t(0f, 1.07f, 0f).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, 0.16f, 0.018f, 14, 4) }
        f.paint(Rgb.hex(0x1B1F2B))
        f.roundedBox(0.2f, 1.0f, 0.16f, 0.05f, 0.08f, 0.04f, 0.015f, 1)
        f.paint(Rgb.hex(0x7CF7FF), emi = 0.8f)
        f.roundedBox(0.2f, 1.05f, 0.12f, 0.035f, 0.02f, 0.008f, 0.006f, 1)
        // ammo crate at the back with the accent colour and two exhaust pipes
        f.paint(skin.accent, emi = 0.08f)
        f.roundedBox(0f, 0.56f, 0.52f, 0.3f, 0.13f, 0.12f, 0.04f, 1)
        f.paint(Rgb.hex(0x1B1F2B))
        f.roundedBox(0f, 0.6f, 0.645f, 0.18f, 0.02f, 0.008f, 0.008f, 1)
        f.paint(Rgb.hex(0x3A3F4E))
        for (s in floatArrayOf(-1f, 1f)) f.with(Xf.t(s * 0.42f, 0.42f, 0.56f)) { cylinder(0.045f, 0f, 0.3f, 8); paint(Rgb.hex(0x101218)); disc(0.03f, 0.301f, 8, false); paint(Rgb.hex(0x3A3F4E)) }
        // axles
        f.paint(Rgb.hex(0x2A2F3D))
        for (z in floatArrayOf(-0.38f, 0.38f)) f.with(Xf.t(0f, 0.26f, z).mul(Xf.rz(PI_F / 2))) { cylinder(0.05f, -0.68f, 0.68f, 8, false) }
    }

    /**
     * One barrel from the turret toward −z. [yaw] fans it sideways, [pitch] tilts it up (mortar),
     * [r] scales the calibre, [len] the length.
     */
    private fun barrel(f: MeshForge, skin: BlasterSkin, x: Float, y: Float, yaw: Float, pitch: Float, r: Float, len: Float, trimEmi: Float, muzzle: Boolean = true) {
        val xf = Xf.t(x, y, -0.15f).mul(Xf.ry(-yaw)).mul(Xf.rx(-PI_F / 2 + pitch))
        f.with(xf) {
            // in this frame +y points along the barrel
            paint(skin.body.scale(0.7f))
            lathe(floatArrayOf(0.2f * r, -0.05f, 0.2f * r, 0.18f), 14, capBottom = true)
            paint(skin.wheel.scale(1.4f).mix(Pal.STEEL, 0.5f))
            lathe(floatArrayOf(0.14f * r, 0.18f, 0.13f * r, 0.6f * len, 0.115f * r, len), 14)
            paint(skin.trim, emi = trimEmi)
            with(Xf.t(0f, 0.3f * len, 0f)) { lathe(floatArrayOf(0.15f * r, -0.03f, 0.155f * r, 0f, 0.15f * r, 0.03f), 14) }
            if (muzzle) {
                paint(skin.body.scale(0.75f))
                lathe(floatArrayOf(0.15f * r, len - 0.02f, 0.16f * r, len + 0.04f, 0.16f * r, len + 0.12f, 0.12f * r, len + 0.13f), 14)
                paint(Rgb.hex(0x0E1016))
                disc(0.11f * r, len + 0.125f, 14, false)
            } else {
                paint(skin.trim, emi = trimEmi)
                lathe(floatArrayOf(0.12f * r, len - 0.02f, 0.14f * r, len + 0.02f, 0.11f * r, len + 0.04f), 14)
                paint(Rgb.hex(0x0E1016))
                disc(0.1f * r, len + 0.035f, 14, false)
            }
        }
    }

    private fun gatling(f: MeshForge, skin: BlasterSkin, trimEmi: Float) {
        f.with(Xf.t(0f, AXIS_Y, -0.15f).mul(Xf.rx(-PI_F / 2))) {
            paint(skin.body.scale(0.7f))
            lathe(floatArrayOf(0.2f, -0.05f, 0.21f, 0.25f), 14, capBottom = true)
            paint(skin.trim, emi = trimEmi)
            for (yy in floatArrayOf(0.3f, 0.75f, 1.08f)) with(Xf.t(0f, yy, 0f)) { lathe(floatArrayOf(0.17f, -0.03f, 0.17f, 0.03f), 14, capBottom = true, capTop = true) }
            paint(skin.wheel.scale(1.4f).mix(Pal.STEEL, 0.6f))
            for (k in 0 until 6) {
                val a = k / 6f * 2f * PI_F
                with(Xf.t(cos(a) * 0.11f, 0f, sin(a) * 0.11f)) {
                    lathe(floatArrayOf(0.04f, 0.25f, 0.038f, 1.15f), 6)
                    paint(Rgb.hex(0x0E1016)); disc(0.03f, 1.151f, 6, false); paint(skin.wheel.scale(1.4f).mix(Pal.STEEL, 0.6f))
                }
            }
        }
        // ammo drum + feed belt on the right
        f.paint(skin.accent, emi = 0.06f)
        f.with(Xf.t(0.42f, AXIS_Y - 0.05f, 0.05f).mul(Xf.rz(PI_F / 2))) { cylinder(0.17f, -0.09f, 0.09f, 14) }
        f.paint(Pal.GOLD, emi = 0.15f)
        f.tube(floatArrayOf(0.36f, AXIS_Y + 0.05f, -0.05f, 0.25f, AXIS_Y + 0.08f, -0.2f, 0.12f, AXIS_Y + 0.02f, -0.3f), 0.03f, 5)
    }

    private fun plasma(f: MeshForge, skin: BlasterSkin) {
        val glow = Rgb.hex(0x5CF4FF)
        f.with(Xf.t(0f, AXIS_Y, -0.15f).mul(Xf.rx(-PI_F / 2))) {
            paint(skin.body.scale(0.7f))
            lathe(floatArrayOf(0.22f, -0.05f, 0.22f, 0.22f, 0.16f, 0.3f), 16, capBottom = true)
            paint(Rgb.hex(0x2A2F3D))
            lathe(floatArrayOf(0.09f, 0.28f, 0.09f, 1.4f), 12)
            paint(glow, emi = 1.4f)
            for (k in 0 until 4) with(Xf.t(0f, 0.45f + k * 0.24f, 0f).mul(Xf.rx(PI_F / 2))) { torus(0f, 0f, 0f, 0.125f, 0.035f, 16, 5) }
            paint(skin.trim, emi = 0.4f)
            for (s in floatArrayOf(-1f, 1f)) with(Xf.t(s * 0.15f, 0f, 0f)) { lathe(floatArrayOf(0.025f, 0.3f, 0.02f, 1.35f), 6) }
            paint(glow, emi = 1.8f)
            sphere(0f, 1.45f, 0f, 0.085f, 10, 7)
        }
    }
}
