package com.ngstudio.crowdrush.levels

import com.ngstudio.crowdrush.sim.Arena
import com.ngstudio.crowdrush.sim.ArenaBot
import com.ngstudio.crowdrush.sim.Loadout
import com.ngstudio.crowdrush.sim.Phase
import org.junit.Test

/** Prints per-level outcomes for the early game so the curve can be tuned (not an assertion test). */
class EarlyCurveTest {
    @Test
    fun earlyLevels() {
        for (l in 1..30) {
            if (DifficultyScript.kindOf(l) == LevelKind.BONUS) continue
            val bp = LevelForge.build(l)
            val row = StringBuilder("L$l d=${"%.2f".format(bp.difficulty)} st=${bp.stages.size}")
            for (skill in ArenaBot.Skill.entries) {
                var wins = 0; var loss = 0f
                for (seed in 0 until 3) {
                    val a = ArenaBot.play(Arena(bp, Loadout.typical(l), seed = l * 13L + seed), skill)
                    if (a.phase == Phase.VICTORY) wins++
                    loss += 1f - a.minShieldFrac
                }
                row.append("  $skill ${wins}/3 sh-${"%.2f".format(loss / 3)}")
            }
            println(row)
        }
    }
}
