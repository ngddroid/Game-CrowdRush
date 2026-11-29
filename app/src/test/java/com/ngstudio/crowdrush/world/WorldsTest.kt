package com.ngstudio.crowdrush.world

import com.ngstudio.crowdrush.levels.Balance
import com.ngstudio.crowdrush.levels.ThemeSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorldsTest {
    @Test
    fun fiveHundredTwentyNamedWorlds() {
        assertEquals(520, Worlds.COUNT)
        val names = (0 until Worlds.COUNT).map { Worlds.spec(it).name }
        assertEquals("world names must be unique", Worlds.COUNT, names.toSet().size)
        assertEquals("Golden Isles", Worlds.spec(0).name)
        for (w in 0 until Worlds.COUNT) {
            val t = Worlds.spec(w)
            for (c in listOf(t.skyTop, t.trackA, t.trackB, t.terrainA, t.liquidA, t.trim)) {
                assertTrue("$w ${t.name} colour out of range", c.r in 0f..1f && c.g in 0f..1f && c.b in 0f..1f && !c.r.isNaN())
            }
        }
    }

    /** Playground visibility: daylight only, a light neutral track, no night/neon-on-black combinations. */
    @Test
    fun everyWorldKeepsThePlaygroundReadable() {
        for (w in 0 until Worlds.COUNT) {
            val t = Worlds.spec(w)
            for (c in listOf(t.trackA, t.trackB)) {
                assertTrue("$w ${t.name}: track too dark (${Readability.lum(c)})", Readability.lum(c) >= 0.48f)
                assertTrue("$w ${t.name}: track too bright for white troops (${Readability.lum(c)})", Readability.lum(c) <= 0.7f)
                val sat = (maxOf(c.r, c.g, c.b) - minOf(c.r, c.g, c.b)) / maxOf(c.r, c.g, c.b)
                assertTrue("$w ${t.name}: track too saturated ($sat)", sat <= 0.34f)
            }
            for (c in listOf(t.terrainA, t.terrainB, t.liquidA)) assertTrue("$w ${t.name}: surroundings too dark", Readability.lum(c) >= 0.32f)
            for (c in listOf(t.skyTop, t.skyBottom)) assertTrue("$w ${t.name}: night sky", Readability.lum(c) >= 0.34f)
            assertEquals("$w ${t.name}: starfield means night", 0f, Themes.stars(t), 0f)
            assertTrue("$w ${t.name}: neon-on-black track", t.trackPattern != Pattern.NEON)
        }
    }

    @Test
    fun everyLevelGetsARandomStableWorld() {
        val used = HashSet<Int>()
        var prevBase = -1
        for (l in 1..Balance.MAX_LEVEL) {
            val w = Worlds.forLevel(l)
            assertEquals("deterministic", w, Worlds.forLevel(l))
            assertTrue(w in 0 until Worlds.COUNT)
            assertTrue("level $l repeats the previous base battlefield", w % 10 != prevBase)
            assertEquals(w % 10, ThemeSchedule.theme(l))
            assertEquals(w / 10, ThemeSchedule.variant(l))
            prevBase = w % 10
            used.add(w)
        }
        assertEquals("level 1 starts in the classic world", 0, Worlds.forLevel(1))
        assertTrue("5,000 levels should visit almost every world (${used.size})", used.size >= 500)
    }

    @Test
    fun sixtyFourVehiclePaints() {
        val skins = Catalog.blasters
        assertTrue("paint count ${skins.size}", skins.size >= 62)
        assertTrue(skins.withIndex().all { (i, s) -> s.id == i })
        assertEquals(skins.size, skins.map { it.name }.toSet().size)
        assertTrue(skins.drop(1).all { it.price > 0 || it.gems > 0 })
    }
}
