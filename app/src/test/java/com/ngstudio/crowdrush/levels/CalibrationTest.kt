package com.ngstudio.crowdrush.levels

import com.ngstudio.crowdrush.sim.Arena
import com.ngstudio.crowdrush.sim.ArenaBot
import com.ngstudio.crowdrush.sim.Loadout
import com.ngstudio.crowdrush.sim.Phase
import org.junit.Test

class CalibrationTest {
    @Test
    fun bands() {
        val bands = listOf(11..50, 51..120, 121..300, 301..800, 801..2000, 2001..5000)
        for (band in bands) {
            val levels = band.filter { it % 10 != 5 }.let { l -> (0 until 24).map { l[(it * l.size) / 24] } }
            for (skill in ArenaBot.Skill.entries) {
                var wins = 0; var shieldLoss = 0f; var stageTime = 0f; var stagesPlayed = 0
                for (l in levels) {
                    val bp = LevelForge.build(l)
                    val a = ArenaBot.play(Arena(bp, Loadout.typical(l)), skill)
                    if (a.phase == Phase.VICTORY) { wins++; stageTime += a.totalTime / bp.stages.size; stagesPlayed++ }
                    shieldLoss += 1f - a.minShieldFrac
                }
                println("BAND $band $skill win=${wins}/${levels.size} avgShieldLoss=${"%.2f".format(shieldLoss / levels.size)} avgStageTime=${"%.1f".format(if (stagesPlayed > 0) stageTime / stagesPlayed else 0f)}s")
            }
        }
    }
}
