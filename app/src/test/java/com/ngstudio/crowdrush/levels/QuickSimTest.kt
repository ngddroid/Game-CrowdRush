package com.ngstudio.crowdrush.levels

import com.ngstudio.crowdrush.sim.Arena
import com.ngstudio.crowdrush.sim.ArenaBot
import com.ngstudio.crowdrush.sim.Loadout
import org.junit.Test

class QuickSimTest {
    @Test
    fun smoke() {
        for (l in listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 15, 19, 20, 30, 50, 100, 200, 500, 1000, 2500, 5000)) {
            val bp = LevelForge.build(l)
            for (skill in listOf(ArenaBot.Skill.NAIVE, ArenaBot.Skill.SKILLED)) {
                val t0 = System.nanoTime()
                val a = ArenaBot.play(Arena(bp, Loadout.typical(l)), skill)
                val ms = (System.nanoTime() - t0) / 1_000_000
                println("L$l ${bp.kind} D=${"%.2f".format(bp.difficulty)} st=${bp.stages.size} hp=${bp.stages.map { it.fort?.hp ?: it.boss?.hp ?: 0 }} best=${bp.stages.map { "%.1f".format(it.bestGain) }} $skill -> ${a.phase} t=${"%.1f".format(a.totalTime)}s stage=${a.stageIndex} shield=${a.shield.toInt()}/${a.shieldMax.toInt()} stars=${a.stars()} maxArmy=${a.maxArmy} fired=${a.jelliesFired} ms=$ms")
            }
        }
    }
}
