package com.ngstudio.crowdrush.world

import com.ngstudio.crowdrush.levels.Balance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rival factions: stable per level, varied between neighbours, introduced gradually. */
class FactionsTest {
    @Test
    fun idsMatchIndices() {
        assertTrue(Factions.all.withIndex().all { (i, f) -> f.id == i })
        assertEquals(Factions.all.size, Factions.all.map { it.name }.toSet().size)
    }

    @Test
    fun stableVariedAndGradual() {
        var prev = -1
        val seen = HashSet<Int>()
        for (l in 1..Balance.MAX_LEVEL) {
            val f = Factions.idForLevel(l)
            assertEquals("deterministic", f, Factions.idForLevel(l))
            if (l > 4) assertTrue("level $l repeats the previous rival", f != prev)
            prev = f
            seen.add(f)
            if (l <= 3) assertEquals("tutorial levels use the classic rival", 0, f)
        }
        assertEquals("every faction appears", Factions.all.size, seen.size)
        println("rivals 1-40: " + (1..40).joinToString(" ") { "$it:${Factions.idForLevel(it)}" })
        // all ten rivals show up early, so players see the variety
        val early = (1..60).map { Factions.idForLevel(it) }.toSet()
        assertTrue("only ${early.size} rivals in the first 60 levels", early.size >= 8)
    }

    /** Enemy troops must never read as the player's white squad: suit, helmet and head gear stay away from white. */
    @Test
    fun rivalsNeverLookLikeTheWhiteSquad() {
        for (f in Factions.all) for (c in listOf(f.suit, f.helmet, f.gearColor)) {
            val lum = Readability.lum(c)
            val sat = (maxOf(c.r, c.g, c.b) - minOf(c.r, c.g, c.b)) / maxOf(c.r, c.g, c.b).coerceAtLeast(0.001f)
            assertTrue("${f.name}: $c is too close to white (lum $lum, sat $sat)", lum < 0.8f || sat > 0.3f)
        }
    }

    @Test
    fun introCardOncePerFaction() {
        val intros = (1..200).filter { Factions.isIntro(it) }.map { Factions.idForLevel(it) }
        assertEquals("each faction introduced once", intros.size, intros.toSet().size)
    }
}
