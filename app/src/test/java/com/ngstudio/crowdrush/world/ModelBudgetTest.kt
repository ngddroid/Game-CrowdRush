package com.ngstudio.crowdrush.world

import com.ngstudio.crowdrush.engine.MeshData
import com.ngstudio.crowdrush.sim.CannonType
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every procedural model builds, stays inside its triangle budget and carries valid limb codes for the run cycle. */
class ModelBudgetTest {

    private fun limbCodes(m: MeshData): Set<Float> {
        val out = HashSet<Float>()
        for (i in 0 until m.vertexCount) out.add(m.vertices[i * MeshData.STRIDE + 11])
        return out
    }

    private fun checkFigure(name: String, m: MeshData, maxTris: Int) {
        println("$name tris=${m.triangleCount}")
        assertTrue("$name has ${m.triangleCount} tris (budget $maxTris)", m.triangleCount in 1..maxTris)
        val codes = limbCodes(m)
        assertTrue("$name limb codes $codes", codes.all { it in setOf(0f, 0.25f, 0.5f, 0.75f, 1f) })
        assertTrue("$name must have both legs and arms", codes.containsAll(listOf(0.25f, 0.5f, 0.75f, 1f)))
        for (ix in m.indices) assertTrue(ix in 0 until m.vertexCount)
        for (v in m.vertices) assertTrue("$name has NaN", !v.isNaN())
        // feet on the ground, head around 0.6–0.9 (the shader pivots assume this skeleton)
        var minY = 9f; var maxY = -9f
        for (i in 0 until m.vertexCount) { val y = m.vertices[i * MeshData.STRIDE + 1]; minY = minOf(minY, y); maxY = maxOf(maxY, y) }
        assertTrue("$name minY $minY", minY in -0.02f..0.02f)
        assertTrue("$name maxY $maxY", maxY in 0.6f..1.0f)
    }

    @Test
    fun figures() {
        for (gear in 0..4) {
            checkFigure("troop_hi_$gear", Figures.troop(true, gear), 900)
            checkFigure("troop_lo_$gear", Figures.troop(false, gear), 420)
        }
        checkFigure("grunt", Figures.grunt(false), 900)
        checkFigure("grunt_lo", Figures.grunt(false, hi = false), 420)
        checkFigure("grunt_armor", Figures.grunt(true), 1100)
        checkFigure("brute", Figures.brute(), 1600)
        checkFigure("troop_mini", Figures.mini(false), 140)
        checkFigure("grunt_mini", Figures.mini(true), 140)
        for (h in 0 until Figures.heroColors.size) checkFigure("hero_$h", Figures.hero(h), 2000)
    }

    @Test
    fun cannons() {
        for (skin in Catalog.blasters) for (t in CannonType.entries) {
            val m = Cannons.build(skin, t)
            if (skin.id == 0) println("cannon ${t.title} tris=${m.triangleCount}")
            assertTrue("${skin.name}/${t.title} tris ${m.triangleCount}", m.triangleCount in 200..12000)
            for (v in m.vertices) assertTrue(!v.isNaN())
        }
    }

    @Test
    fun fleetOf50() {
        val all = com.ngstudio.crowdrush.sim.Vehicles.all
        assertTrue("fleet size ${all.size}", all.size in 40..50)
        val cannons = all.count { it.cls == com.ngstudio.crowdrush.sim.VehicleClass.CANNON }
        assertTrue("half must be cannons ($cannons/${all.size})", cannons * 2 >= all.size)
        assertTrue("ids are stable indices", all.withIndex().all { (i, v) -> v.id == i })
        // the first 7 ids are the original cannons (saves stay valid)
        for (t in CannonType.entries) assertTrue(all[t.ordinal].fire == t && all[t.ordinal].cls == com.ngstudio.crowdrush.sim.VehicleClass.CANNON)
        assertTrue("unique names", all.map { it.name }.toSet().size == all.size)
        for (v in all) {
            val m = Cannons.buildVehicle(Catalog.blasters[0], v)
            assertTrue("${v.name} tris ${m.triangleCount}", m.triangleCount in 300..14000)
            for (x in m.vertices) assertTrue("${v.name} NaN", !x.isNaN())
            val mz = Cannons.muzzles(v)
            assertTrue(mz.size % 3 == 0 && mz.isNotEmpty())
            assertTrue("${v.name} price", v.coins > 0 || v.gems > 0 || v.id == 0)
        }
        assertTrue(Cannons.rotor().triangleCount > 0)
    }

    @Test
    fun propsAndBosses() {
        val all = listOf(Models.fortKeep(), Models.fortTower(), Models.fortGate(), Models.cloud(1), Models.flag(), Models.rubble(), Models.pillar(), Models.sweeperBar(), Models.turret(), Models.wheel(), Models.blasterDome(false))
        for (m in all) assertTrue(m.triangleCount > 0)
        for (b in 0 until Models.bosses.size) { assertTrue(Models.bossBody(b).triangleCount > 0); assertTrue(Models.bossArm(b).triangleCount > 0) }
    }
}
