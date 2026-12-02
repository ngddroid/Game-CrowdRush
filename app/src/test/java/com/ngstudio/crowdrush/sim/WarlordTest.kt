package com.ngstudio.crowdrush.sim

import com.ngstudio.crowdrush.levels.Balance
import com.ngstudio.crowdrush.levels.DifficultyScript
import com.ngstudio.crowdrush.levels.LevelBlueprint
import com.ngstudio.crowdrush.levels.LevelForge
import com.ngstudio.crowdrush.levels.PowerCurve
import com.ngstudio.crowdrush.levels.Upgrade
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

/**
 * The enemy Warlord must be hard for a player with only the typical upgrades for the level, and clearly beatable
 * once Fire Rate, Troop Power, Starting Squad and Base Shield are raised (headless bot runs on the real simulation).
 */
class WarlordTest {

    /** The typical player's upgrade levels for [level], shifted by [delta] (clamped to the upgrade range). */
    private fun loadout(level: Int, delta: Int): Loadout {
        fun lv(raw: Int, u: Upgrade) = (raw + delta).coerceIn(0, u.maxLevel)
        val fire = lv(((PowerCurve.fireRate(level) - Balance.BASE_FIRE_RATE) / 0.27f).roundToInt(), Upgrade.FIRE_RATE)
        val power = lv(((PowerCurve.jellyPower(level) - 1f) / 0.07f).roundToInt(), Upgrade.JELLY_POWER)
        val squad = lv((PowerCurve.squad(level) / 4f).roundToInt(), Upgrade.START_SQUAD)
        val shield = lv(PowerCurve.shieldLevel(level), Upgrade.SHIELD)
        return Loadout.typical(level).copy(
            fireRate = Balance.fireRate(fire), jellyPower = Balance.jellyPower(power),
            startSquad = Balance.startSquad(squad), shield = Balance.shield(shield),
        )
    }

    private fun withoutWarlord(bp: LevelBlueprint) = bp.copy(stages = bp.stages.map { it.copy(warlord = null) })

    private class Run(val won: Boolean, val slain: Boolean)

    private fun play(bp: LevelBlueprint, lo: Loadout, skill: ArenaBot.Skill): Run {
        val a = ArenaBot.play(Arena(bp, lo), skill)
        return Run(a.phase == Phase.VICTORY, a.warlordsDefeated > 0)
    }

    private val levels = listOf(18, 28, 38, 48, 58, 78, 98, 128, 168, 208, 258, 308, 503, 708, 1208, 2508, 4008)

    @Test
    fun warlordOnlyOnWarlordLevels() {
        for (l in 11..400) {
            val bp = LevelForge.build(l)
            val lords = bp.stages.count { it.warlord != null }
            if (DifficultyScript.hasWarlord(l)) {
                assertTrue("L$l should have exactly one warlord", lords == 1)
                assertNotNull("L$l warlord leads the last stage", bp.stages.last().warlord)
            } else assertTrue("L$l must not have a warlord", lords == 0)
        }
        assertNull(LevelForge.build(20).stages.last().warlord) // boss level
        assertNull(LevelForge.build(25).stages.last().warlord) // bonus level
    }

    private class Summary(val under: Int, val typical: Int, val upgraded: Int, val noLord: Int, val upgradable: Int, val upgradedOfUpgradable: Int, val upgradedSlain: Int)

    private fun evaluate(skill: ArenaBot.Skill): Summary {
        var under = 0; var typical = 0; var upgraded = 0; var noLord = 0; var upgradable = 0; var upgradedOfUpgradable = 0
        var typicalSlain = 0; var upgradedSlain = 0
        for (l in levels) {
            val bp = LevelForge.build(l)
            val u = play(bp, loadout(l, -4), skill)
            val t = play(bp, loadout(l, 0), skill)
            val up = play(bp, loadout(l, +5), skill)
            val n = play(withoutWarlord(bp), loadout(l, 0), skill)
            if (u.won) under++
            if (t.won) typical++
            if (up.won) upgraded++
            if (n.won) noLord++
            if (t.slain) typicalSlain++
            if (up.slain) upgradedSlain++
            // late levels: typical players are already maxed out, so "upgraded" equals "typical" there
            if (loadout(l, +5) != loadout(l, 0)) { upgradable++; if (up.won) upgradedOfUpgradable++ }
            val w = bp.stages.last().warlord!!
            println("WARLORD $skill L$l hp=${w.hp} armor=${"%.2f".format(w.armor)} rally=${w.rallyCount}x${w.rallyHp} | under=${u.won} typical=${t.won}(slain ${t.slain}) upgraded=${up.won}(slain ${up.slain}) noWarlord=${n.won}")
        }
        println("WARLORD SUMMARY $skill under=$under typical=$typical upgraded=$upgraded noWarlord=$noLord / ${levels.size}; upgradable won when upgraded $upgradedOfUpgradable/$upgradable; slain typical=$typicalSlain upgraded=$upgradedSlain")
        return Summary(under, typical, upgraded, noLord, upgradable, upgradedOfUpgradable, upgradedSlain)
    }

    @Test
    fun hardForTypicalBeatableWhenUpgraded() {
        val total = levels.size
        // CASUAL reacts late and drags slowly, like a real player: the Warlord is tuned against it
        val c = evaluate(ArenaBot.Skill.CASUAL)
        val s = evaluate(ArenaBot.Skill.SKILLED)
        assertTrue("warlord must make levels harder for a casual player: ${c.typical} vs no warlord ${c.noLord}", c.typical < c.noLord)
        assertTrue("casual typical players should still win some warlord levels: ${c.typical}/$total", c.typical >= total * 0.25f)
        // measured with these knobs: casual under 9, typical 12, upgraded 15, no-warlord 17 of 17; skilled upgraded 17
        assertTrue("casual typical players should lose a good share: ${c.typical}/$total", c.typical <= total * 0.75f)
        assertTrue("upgrading must help a casual player: ${c.upgraded} vs ${c.typical}", c.upgraded > c.typical)
        assertTrue("casual upgraded players beat most upgradable warlord levels: ${c.upgradedOfUpgradable}/${c.upgradable}", c.upgradedOfUpgradable >= c.upgradable * 0.7f)
        assertTrue("under-upgraded casual players struggle: ${c.under} vs ${c.typical}", c.under <= c.typical)
        // never impossible: a skilled player with the upgrades beats every upgradable one
        assertTrue("skilled upgraded players beat warlord levels: ${s.upgradedOfUpgradable}/${s.upgradable}", s.upgradedOfUpgradable >= s.upgradable * 0.9f)
        assertTrue("skilled upgraded players usually kill the Warlord: ${s.upgradedSlain}/$total", s.upgradedSlain >= total * 0.6f)
    }
}
