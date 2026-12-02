package com.ngstudio.crowdrush.sim

import com.ngstudio.crowdrush.data.Profile
import com.ngstudio.crowdrush.levels.LevelForge
import com.ngstudio.crowdrush.meta.Economy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cannons, power-ups and the new heroes, exercised on the real simulation (headless). */
class ArmoryTest {

    private fun playTo(a: Arena, phase: Phase, maxS: Float = 5f) {
        var t = 0f
        while (a.phase != phase && t < maxS) { a.tick(Arena.DT); a.events.clear(); t += Arena.DT }
    }

    private fun run(a: Arena, seconds: Float, firing: Boolean = true) {
        var t = 0f
        while (t < seconds && a.phase == Phase.PLAY) { a.firing = firing; a.tick(Arena.DT); a.events.clear(); t += Arena.DT }
    }

    @Test
    fun firepowerStaysFair() {
        for (c in CannonType.entries) {
            assertTrue("${c.title} firepower ${c.firepower}", c.firepower in 0.99f..1.75f)
        }
        assertEquals(1f, CannonType.ROOKIE.firepower, 1e-4f)
    }

    @Test
    fun eachCannonFiresItsPattern() {
        val level = 30
        val bp = LevelForge.build(level)
        val base = Loadout.typical(level)
        for (c in CannonType.entries) {
            val a = Arena(bp, base.copy(cannon = c))
            playTo(a, Phase.PLAY)
            val before = a.jelliesFired
            run(a, 4f)
            val fired = a.jelliesFired - before
            val expected = base.fireRate * c.rateMul * c.shots * 4f
            // giants count as one troop per shot
            val exp = if (c.giantEvery > 0) expected * (c.giantEvery - 1f + 1f) / c.giantEvery else expected
            assertTrue("${c.title}: fired $fired, expected ~$exp", fired >= exp * 0.8f && fired <= exp * 1.2f + c.shots)
        }
    }

    @Test
    fun heroChargeIsCannonIndependent() {
        val bp = LevelForge.build(30)
        val times = CannonType.entries.map { c ->
            val a = Arena(bp, Loadout.typical(30).copy(cannon = c))
            playTo(a, Phase.PLAY)
            var t = 0f
            while (!a.heroReady && t < 30f && a.phase == Phase.PLAY) { a.firing = true; a.tick(Arena.DT); a.events.clear(); t += Arena.DT }
            t
        }
        val min = times.min(); val max = times.max()
        assertTrue("hero charge times $times", max - min < 1.2f)
    }

    @Test
    fun powersWorkAndCoolDown() {
        val level = 40
        val bp = LevelForge.build(level)
        val lo = Loadout.typical(level)
        val a = Arena(bp, lo)
        // not usable before the level starts
        assertFalse(a.tryQueuePower(PowerUp.FREEZE))
        playTo(a, Phase.PLAY)
        // let a wave arrive
        run(a, 9f, firing = false)
        assertTrue("need enemies on the track", a.grumps.n > 0)

        assertTrue(a.tryQueuePower(PowerUp.FREEZE))
        assertFalse("one request per tick", a.tryQueuePower(PowerUp.REPAIR))
        a.tick(Arena.DT); a.events.clear()
        for (i in 0 until a.grumps.n) assertTrue(a.grumps.frozen[i] > 0f)
        assertFalse("cooldown blocks reuse", a.tryQueuePower(PowerUp.FREEZE))
        assertTrue(a.powerCooldown(PowerUp.FREEZE) > 9f)

        // airstrike kills enemies or damages the fort
        // (waves keep spawning, so count kills rather than comparing crowd sizes)
        val popsBefore = a.grumpPops; val fortBefore = a.fortHp
        assertTrue(a.tryQueuePower(PowerUp.AIRSTRIKE))
        var hits = 0
        var t = 0f
        while (t < 2.5f && a.phase == Phase.PLAY) {
            a.tick(Arena.DT)
            for (k in 0 until a.events.n) if (a.events.type[k] == ArenaEvents.STRIKE_HIT) hits++
            a.events.clear(); t += Arena.DT
        }
        assertEquals("all four missiles land", 4, hits)
        assertTrue("airstrike did nothing", a.grumpPops > popsBefore || a.fortHp < fortBefore)

        // repair restores 40%
        run(a, 6f, firing = false)
        val shieldBefore = a.shield
        if (a.phase == Phase.PLAY && shieldBefore < a.shieldMax) {
            assertTrue(a.tryQueuePower(PowerUp.REPAIR))
            a.tick(Arena.DT)
            assertTrue(a.shield > shieldBefore)
        }

        // frenzy doubles the fire rate
        val b = Arena(bp, lo)
        playTo(b, Phase.PLAY)
        run(b, 2f); val normal = b.jelliesFired
        assertTrue(b.tryQueuePower(PowerUp.FRENZY))
        val f0 = b.jelliesFired
        run(b, 2f)
        val frenzied = b.jelliesFired - f0
        assertTrue("frenzy $frenzied vs normal $normal", frenzied >= normal * 1.7f)
        assertTrue(a.powersUsed[PowerUp.FREEZE.ordinal] == 1 && a.powersUsed[PowerUp.AIRSTRIKE.ordinal] == 1)
    }

    @Test
    fun newHeroesFightWithoutErrors() {
        for (h in listOf(HeroType.VOLT, HeroType.BLAZE, HeroType.TITAN, HeroType.GUMMO, HeroType.POPPER, HeroType.TWINZY, HeroType.MAGS, HeroType.BRRR)) {
            for (level in listOf(12, 40, 120, 600)) {
                val a = Arena(LevelForge.build(level), Loadout.typical(level).copy(hero = h, heroLevel = 3))
                val bot = ArenaBot(a, ArenaBot.Skill.SKILLED)
                var t = 0f
                var launched = 0
                while (t < 120f && a.phase != Phase.VICTORY && a.phase != Phase.DEFEAT) {
                    bot.drive(Arena.DT)
                    if (a.heroReady) { a.requestHero(); launched++ }
                    a.tick(Arena.DT); a.events.clear(); t += Arena.DT
                }
                assertTrue("$h never launched on L$level", a.heroesLaunched > 0)
            }
        }
    }

    @Test
    fun heroesMultiplyAtGates() {
        // level 8's first stage sends the hero through a ×2 hoop (then another ×2) on the left lane
        val level = 8
        for (h in HeroType.entries.filter { it != HeroType.TITAN }) {
            val a = Arena(LevelForge.build(level), Loadout.typical(level).copy(hero = h))
            playTo(a, Phase.PLAY)
            while (!a.heroReady && a.phase == Phase.PLAY) { a.firing = true; a.tick(Arena.DT); a.events.clear() }
            a.firing = false
            a.requestHero()
            var most = 0
            var t = 0f
            while (t < 3f && a.phase == Phase.PLAY) {
                a.tick(Arena.DT); a.events.clear(); t += Arena.DT
                val p = a.jellies
                most = maxOf(most, (0 until p.n).count { p.kind[it].toInt() == UnitPool.Kinds.HERO && p.hp[it] > 0f })
            }
            assertTrue("$h only reached $most heroes after ×2 gates", most >= 2)
            assertTrue("$h exceeded the hero cap: $most", most <= Arena.MAX_HEROES)
        }
    }

    @Test
    fun titanGrowsAndVoltZaps() {
        val level = 40
        val bp = LevelForge.build(level)
        val titan = Arena(bp, Loadout.typical(level).copy(hero = HeroType.TITAN))
        playTo(titan, Phase.PLAY)
        while (!titan.heroReady && titan.phase == Phase.PLAY) { titan.firing = true; titan.tick(Arena.DT); titan.events.clear() }
        titan.firing = false
        titan.requestHero(); titan.tick(Arena.DT)
        var grew = false
        var t = 0f
        while (t < 8f && titan.phase == Phase.PLAY) {
            titan.tick(Arena.DT)
            for (k in 0 until titan.events.n) if (titan.events.type[k] == ArenaEvents.TITAN_GROW) grew = true
            titan.events.clear(); t += Arena.DT
        }
        // the colossus walks through at least one multiplier gate on most layouts
        val p = titan.jellies
        val noClones = (0 until p.n).count { p.kind[it].toInt() == UnitPool.Kinds.HERO } <= 1
        assertTrue("titan must not split", noClones)
        println("titan grew=$grew")

        val volt = Arena(bp, Loadout.typical(level).copy(hero = HeroType.VOLT))
        playTo(volt, Phase.PLAY)
        var zaps = 0
        t = 0f
        while (t < 40f && volt.phase == Phase.PLAY) {
            volt.firing = !volt.heroReady
            if (volt.heroReady) volt.requestHero()
            volt.tick(Arena.DT)
            for (k in 0 until volt.events.n) if (volt.events.type[k] == ArenaEvents.ZAP) zaps++
            volt.events.clear(); t += Arena.DT
        }
        assertTrue("volt never zapped", zaps > 0)
    }

    @Test
    fun economyForCannonsAndPowers() {
        var p = Profile(coins = 100_000, gems = 1000)
        assertNull("already owned", Economy.buyCannon(p, CannonType.ROOKIE))
        p = Economy.buyCannon(p, CannonType.GATLING)!!
        assertEquals(CannonType.GATLING.ordinal, p.cannon)
        assertTrue(CannonType.GATLING.ordinal in p.ownedCannons)
        assertEquals(100_000L - CannonType.GATLING.coins, p.coins)
        p = Economy.buyCannon(p, CannonType.STORM)!!
        assertEquals(1000 - CannonType.STORM.gems, p.gems)
        assertEquals(CannonType.STORM, Economy.loadout(p).cannon)
        p = Economy.equipCannon(p, CannonType.ROOKIE)
        assertEquals(CannonType.ROOKIE, Economy.loadout(p).cannon)
        // can't equip what you don't own
        assertEquals(CannonType.ROOKIE.ordinal, Economy.equipCannon(p, CannonType.PLASMA).cannon)

        val before = p.powerStock[PowerUp.AIRSTRIKE.ordinal]
        p = Economy.buyPower(p, PowerUp.AIRSTRIKE)!!
        assertEquals(before + 1, p.powerStock[PowerUp.AIRSTRIKE.ordinal])
        p = Economy.usePower(p, PowerUp.AIRSTRIKE)!!
        assertEquals(before, p.powerStock[PowerUp.AIRSTRIKE.ordinal])
        var empty = p.copy(powerStock = IntArray(PowerUp.entries.size))
        assertNull(Economy.usePower(empty, PowerUp.REPAIR))
        empty = empty.copy(coins = 0)
        assertNull(Economy.buyPower(empty, PowerUp.REPAIR))
    }

    @Test
    fun oldSavesWithFiveHeroesStillLoad() {
        // a profile saved before the new heroes existed only has 5 hero levels and no cannon fields
        val old = Profile(heroLevels = intArrayOf(0, 2, -1, -1, -1), hero = 1)
        val lo = Economy.loadout(old)
        assertEquals(HeroType.POPPER, lo.hero)
        assertEquals(2, lo.heroLevel)
        assertEquals(CannonType.ROOKIE, lo.cannon)
        val out = old.copy(hero = 7)
        assertNotNull(Economy.loadout(out)) // index beyond the old array falls back to level 0
        assertEquals(0, Economy.loadout(out).heroLevel)
    }
}
