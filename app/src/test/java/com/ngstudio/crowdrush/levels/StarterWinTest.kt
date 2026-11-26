package com.ngstudio.crowdrush.levels

import com.ngstudio.crowdrush.sim.Arena
import com.ngstudio.crowdrush.sim.ArenaBot
import com.ngstudio.crowdrush.sim.CannonType
import com.ngstudio.crowdrush.sim.Loadout
import com.ngstudio.crowdrush.sim.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StarterWinTest {
    /** Tutorial levels 1–4 can be won by anyone; from level 5 the player has to aim and defend. */
    @Test
    fun tutorialWonByEveryoneThenRealFights() {
        for (l in 1..4) {
            val a = ArenaBot.play(Arena(LevelForge.build(l), Loadout.typical(l)), ArenaBot.Skill.NAIVE)
            assertEquals("level $l", Phase.VICTORY, a.phase)
        }
        // levels 6–10: a skilled player wins, and the challenge is real (a player who never aims loses some)
        var naiveLosses = 0
        for (l in 6..10) {
            val bp = LevelForge.build(l)
            assertEquals("skilled level $l", Phase.VICTORY, ArenaBot.play(Arena(bp, Loadout.typical(l)), ArenaBot.Skill.SKILLED).phase)
            if (ArenaBot.play(Arena(bp, Loadout.typical(l)), ArenaBot.Skill.NAIVE).phase != Phase.VICTORY) naiveLosses++
            assertTrue("level $l must not have the tutorial guard", !bp.tutorialGuard)
        }
        assertTrue("levels 6–10 should beat a player who never aims at least twice ($naiveLosses)", naiveLosses >= 2)
    }

    /** Every vehicle firing pattern can clear early levels with skilled play (no trap purchases). */
    @Test
    fun everyCannonWinsEarlyLevels() {
        for (c in CannonType.entries) for (l in listOf(3, 7, 10)) {
            val a = ArenaBot.play(Arena(LevelForge.build(l), Loadout.typical(l, c)), ArenaBot.Skill.SKILLED)
            assertEquals("${c.title} level $l", Phase.VICTORY, a.phase)
        }
    }

    /** All 5,000 levels still generate with valid stages after the content update. */
    @Test
    fun allLevelsGenerate() {
        for (l in 1..Balance.MAX_LEVEL) {
            val bp = LevelForge.build(l)
            assertTrue("level $l has no stages", bp.stages.isNotEmpty())
        }
    }
}
