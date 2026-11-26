package com.ngstudio.crowdrush.meta

import com.ngstudio.crowdrush.data.Profile
import com.ngstudio.crowdrush.data.QuestState
import com.ngstudio.crowdrush.levels.Balance
import com.ngstudio.crowdrush.levels.DifficultyScript
import com.ngstudio.crowdrush.levels.LevelKind
import com.ngstudio.crowdrush.levels.Upgrade
import com.ngstudio.crowdrush.sim.CannonType
import com.ngstudio.crowdrush.sim.HeroType
import com.ngstudio.crowdrush.sim.PowerUp
import com.ngstudio.crowdrush.sim.Vehicle
import com.ngstudio.crowdrush.sim.Vehicles
import com.ngstudio.crowdrush.sim.Loadout
import com.ngstudio.crowdrush.world.Catalog
import com.ngstudio.crowdrush.world.Cosmetics
import com.ngstudio.crowdrush.world.Themes
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Result of one level, used by the results screen and for rewards. */
data class LevelResult(
    val level: Int, val kind: LevelKind, val won: Boolean, val stars: Int, val progress: Float,
    val pops: Int, val grumps: Int, val hoops: Int, val heroes: Int, val forts: Int, val bosses: Int,
    val leftover: Int, val vaultCoins: Int, val seconds: Float,
)

data class Reward(val coins: Int, val gems: Int, val firstClear: Boolean, val newStars: Int)

/** All game-economy rules in one place (pure functions over [Profile]). */
object Economy {

    fun loadout(p: Profile): Loadout = Loadout(
        fireRate = Balance.fireRate(p.upgrade(Upgrade.FIRE_RATE)),
        jellyPower = Balance.jellyPower(p.upgrade(Upgrade.JELLY_POWER)),
        startSquad = Balance.startSquad(p.upgrade(Upgrade.START_SQUAD)),
        heroCharge = Balance.heroCharge(p.upgrade(Upgrade.HERO_CHARGE)),
        shield = Balance.shield(p.upgrade(Upgrade.SHIELD)),
        hero = HeroType.entries[p.hero.coerceIn(0, HeroType.entries.size - 1)],
        heroLevel = max(0, p.heroLevels.getOrElse(p.hero.coerceIn(0, HeroType.entries.size - 1)) { 0 }),
        cannon = Vehicles.get(p.cannon).fire,
        powers = p.powerStock.copyOf(),
    ).let { lo -> lo.copy(jellyPower = lo.jellyPower * (1f + Vehicles.get(p.cannon).bonus)) }

    fun cosmetics(p: Profile) = Cosmetics(
        blaster = Catalog.blasters[p.blaster.coerceIn(0, Catalog.blasters.size - 1)],
        jelly = Catalog.jellies[p.jelly.coerceIn(0, Catalog.jellies.size - 1)],
        trail = Catalog.trails[p.trail.coerceIn(0, Catalog.trails.size - 1)],
        themeOverride = -1, // every level now has its own random world (the Worlds tab is gone)
        vehicle = Vehicles.get(p.cannon),
        hero = p.hero.coerceIn(0, HeroType.entries.size - 1),
    )

    /** Flow assist (−difficulty) after consecutive losses on this level. */
    fun assist(p: Profile, level: Int): Float = if (p.lossLevel == level) DifficultyScript.flowAssist(p.lossCount) else 0f

    // ---------------------------------------------------------------- level rewards
    fun reward(p: Profile, r: LevelResult): Reward {
        val coinMul = Balance.coinBonus(p.upgrade(Upgrade.COIN_BONUS))
        if (!r.won) {
            val c = (Balance.winCoins(r.level, r.kind) * 0.25f * r.progress.coerceIn(0.1f, 1f) * coinMul).roundToInt()
            return Reward(c, 0, false, 0)
        }
        val base = if (r.kind == LevelKind.BONUS) (r.vaultCoins * Balance.vaultCoinValue(r.level)).roundToInt() + Balance.winCoins(r.level, r.kind) / 2
        else Balance.winCoins(r.level, r.kind)
        val coins = ((base * Balance.starMultiplier(r.stars) + min(r.leftover, 300) * 0.5f) * coinMul).roundToInt()
        val first = r.level >= p.maxUnlocked
        val prevStars = p.starsOf(r.level)
        val gems = (if (first) Balance.gemsForWin(r.level, r.kind) else 0) + (if (r.stars == 3 && prevStars < 3) 1 else 0)
        // replays pay half so players push forward
        val c = if (first) coins else coins / 2
        return Reward(c, gems, first, max(0, r.stars - prevStars))
    }

    fun apply(p: Profile, r: LevelResult, rw: Reward, multiplier: Int = 1): Profile {
        val stars = p.stars.copyOf()
        if (r.won && r.level in 1..Balance.MAX_LEVEL) stars[r.level] = max(stars[r.level].toInt(), r.stars).toByte()
        val nextMax = if (r.won) min(Balance.MAX_LEVEL, max(p.maxUnlocked, r.level + 1)) else p.maxUnlocked
        val s = p.stats
        val coins = rw.coins.toLong() * multiplier
        val lossLevel = if (r.won) 0 else r.level
        val lossCount = if (r.won) 0 else if (p.lossLevel == r.level) p.lossCount + 1 else 1
        val p2 = p.copy(
            stars = stars, maxUnlocked = nextMax, coins = p.coins + coins, gems = p.gems + rw.gems,
            lossLevel = lossLevel, lossCount = lossCount,
            stats = s.copy(
                pops = s.pops + r.pops, grumps = s.grumps + r.grumps, hoops = s.hoops + r.hoops,
                wins = s.wins + (if (r.won) 1 else 0), bosses = s.bosses + r.bosses, coinsEarned = s.coinsEarned + coins,
                heroes = s.heroes + r.heroes, perfect = s.perfect + (if (r.won && r.stars == 3 && p.starsOf(r.level) < 3) 1 else 0),
                forts = s.forts + r.forts, plays = s.plays + 1,
            ),
        )
        return Quests.progress(p2, r)
    }

    // ---------------------------------------------------------------- spending
    fun canAfford(p: Profile, coins: Int, gems: Int) = p.coins >= coins && p.gems >= gems

    fun spend(p: Profile, coins: Int, gems: Int): Profile? {
        if (!canAfford(p, coins, gems)) return null
        return p.copy(coins = p.coins - coins, gems = p.gems - gems, stats = p.stats.copy(coinsSpent = p.stats.coinsSpent + coins))
    }

    fun upgradeCost(p: Profile, u: Upgrade): Int? = p.upgrade(u).let { if (it >= u.maxLevel) null else Balance.upgradeCost(u, it) }

    fun buyUpgrade(p: Profile, u: Upgrade): Profile? {
        val cost = upgradeCost(p, u) ?: return null
        val paid = spend(p, cost, 0) ?: return null
        val up = paid.upgrades.copyOf(); up[u.ordinal]++
        return paid.copy(upgrades = up)
    }

    val heroUnlockGems = intArrayOf(0, 60, 90, 120, 160, 200, 240, 300)
    val heroUnlockLevel = intArrayOf(6, 16, 26, 36, 46, 60, 75, 90)
    fun heroUpgradeCost(level: Int) = (300 * Math_pow(1.32, level)).roundToInt()
    const val HERO_MAX = 10

    fun unlockHero(p: Profile, t: Int): Profile? {
        if (p.heroLevels.getOrElse(t) { -1 } >= 0) return null
        val paid = spend(p, 0, heroUnlockGems[t]) ?: return null
        val hl = heroArray(paid); hl[t] = 0
        return paid.copy(heroLevels = hl, hero = t)
    }

    fun upgradeHero(p: Profile, t: Int): Profile? {
        val lv = p.heroLevels.getOrElse(t) { -1 }
        if (lv < 0 || lv >= HERO_MAX) return null
        val paid = spend(p, heroUpgradeCost(lv), 0) ?: return null
        val hl = heroArray(paid); hl[t] = lv + 1
        return paid.copy(heroLevels = hl)
    }

    /** Hero levels padded to the current roster size (old saves have fewer entries). */
    private fun heroArray(p: Profile): IntArray = IntArray(HeroType.entries.size) { p.heroLevels.getOrElse(it) { -1 } }

    // ---------------------------------------------------------------- cannons & power-ups
    /** Vehicles (the profile keeps the historic field names: `cannon` = equipped vehicle id, `ownedCannons` = owned ids). */
    fun buyVehicle(p: Profile, v: Vehicle): Profile? {
        if (v.id in p.ownedCannons) return null
        val paid = spend(p, v.coins, v.gems) ?: return null
        return paid.copy(ownedCannons = paid.ownedCannons + v.id, cannon = v.id)
    }

    fun equipVehicle(p: Profile, v: Vehicle): Profile = if (v.id in p.ownedCannons) p.copy(cannon = v.id) else p

    fun buyCannon(p: Profile, c: CannonType): Profile? = buyVehicle(p, Vehicles.get(c.ordinal))
    fun equipCannon(p: Profile, c: CannonType): Profile = equipVehicle(p, Vehicles.get(c.ordinal))

    const val POWER_STOCK_MAX = 99

    fun buyPower(p: Profile, u: PowerUp, count: Int = 1): Profile? {
        val stock = p.powerStock.getOrElse(u.ordinal) { 0 }
        if (stock + count > POWER_STOCK_MAX) return null
        val paid = spend(p, u.price * count, 0) ?: return null
        val s = paid.powerStock.copyOf(PowerUp.entries.size); s[u.ordinal] = stock + count
        return paid.copy(powerStock = s)
    }

    /** Spends one power from stock (the arena already accepted it). */
    fun usePower(p: Profile, u: PowerUp): Profile? {
        val stock = p.powerStock.getOrElse(u.ordinal) { 0 }
        if (stock <= 0) return null
        val s = p.powerStock.copyOf(PowerUp.entries.size); s[u.ordinal] = stock - 1
        return p.copy(powerStock = s)
    }

    fun themeUnlockable(p: Profile, id: Int) = p.totalStars >= Themes.all[id].starCost

    // ---------------------------------------------------------------- daily systems
    fun today(): Long = System.currentTimeMillis() / 86_400_000L + 0 // UTC day number

    fun dailyAvailable(p: Profile, day: Long = today()) = p.dailyLast < day

    fun dailyRewards(p: Profile): List<Pair<Int, Int>> {
        val k = 1f + p.maxUnlocked / 100f
        return listOf(100 to 0, 200 to 0, 0 to 5, 400 to 0, 0 to 10, 800 to 0, 1500 to 25).map { (c, g) -> (c * k).roundToInt() to g }
    }

    fun claimDaily(p: Profile, day: Long = today(), multiplier: Int = 1): Profile? {
        if (!dailyAvailable(p, day)) return null
        val streak = if (p.dailyLast == day - 1) p.dailyDay else 0
        val (c, g) = dailyRewards(p)[streak % 7]
        return p.copy(coins = p.coins + c * multiplier, gems = p.gems + g * multiplier, dailyDay = (streak + 1) % 7, dailyLast = day)
    }

    fun currentDailyIndex(p: Profile, day: Long = today()): Int = if (p.dailyLast == day - 1 || p.dailyLast == day) p.dailyDay % 7 else 0

    data class SpinPrize(val label: String, val coins: Int, val gems: Int, val weight: Int)

    fun spinPrizes(p: Profile): List<SpinPrize> {
        val k = 1f + p.maxUnlocked / 120f
        fun c(v: Int) = (v * k).roundToInt()
        return listOf(
            SpinPrize("${c(100)}", c(100), 0, 22), SpinPrize("5", 0, 5, 14), SpinPrize("${c(250)}", c(250), 0, 18), SpinPrize("${c(500)}", c(500), 0, 10),
            SpinPrize("10", 0, 10, 9), SpinPrize("${c(150)}", c(150), 0, 20), SpinPrize("${c(1000)}", c(1000), 0, 4), SpinPrize("25", 0, 25, 3),
        )
    }

    fun freeSpinAvailable(p: Profile, day: Long = today()) = p.spinLast < day

    fun rollSpin(p: Profile, rnd: java.util.Random = java.util.Random()): Int {
        val prizes = spinPrizes(p)
        var t = rnd.nextInt(prizes.sumOf { it.weight })
        for ((i, pr) in prizes.withIndex()) { t -= pr.weight; if (t < 0) return i }
        return 0
    }

    fun claimSpin(p: Profile, index: Int, free: Boolean, day: Long = today()): Profile {
        val pr = spinPrizes(p)[index]
        return p.copy(coins = p.coins + pr.coins, gems = p.gems + pr.gems, spinLast = if (free) day else p.spinLast)
    }

    // ---------------------------------------------------------------- star chests
    const val STARS_PER_CHEST = 30
    fun nextChestAt(p: Profile) = (p.starChests + 1) * STARS_PER_CHEST
    fun chestReady(p: Profile) = p.totalStars >= nextChestAt(p)
    fun chestReward(p: Profile) = (300 + p.maxUnlocked * 8) to (5 + p.starChests / 3)
    fun openChest(p: Profile): Profile? {
        if (!chestReady(p)) return null
        val (c, g) = chestReward(p)
        return p.copy(coins = p.coins + c, gems = p.gems + g, starChests = p.starChests + 1)
    }

    @Suppress("FunctionName")
    private fun Math_pow(a: Double, b: Int) = Math.pow(a, b.toDouble())
}

/** Daily quests: three per day, chosen deterministically from the date. */
object Quests {
    data class Def(val id: Int, val title: String, val base: Int, val coins: Int, val gems: Int)

    val defs = listOf(
        Def(0, "Defeat %d Grumps", 300, 250, 0),
        Def(1, "Win %d levels", 3, 300, 0),
        Def(2, "Pass %d gates", 1500, 250, 0),
        Def(3, "Launch %d heroes", 4, 200, 3),
        Def(4, "Earn %d stars", 6, 0, 5),
        Def(5, "Destroy %d forts", 6, 300, 0),
        Def(6, "Play %d levels", 5, 200, 2),
    )

    fun ensureToday(p: Profile, day: Long = Economy.today()): Profile {
        if (p.questDay == day && p.quests.size == 3) return p
        val rnd = java.util.Random(day * 977)
        val ids = defs.indices.shuffled(rnd).take(3)
        val scale = 1f + p.maxUnlocked / 400f
        val qs = ids.map { id -> val d = defs[id]; QuestState(id, if (d.base > 20) (d.base * scale).roundToInt() else d.base, 0, false) }
        return p.copy(questDay = day, quests = qs)
    }

    fun progress(p: Profile, r: LevelResult): Profile {
        if (p.quests.isEmpty()) return p
        val q = p.quests.map { qs ->
            val add = when (qs.id) {
                0 -> r.grumps; 1 -> if (r.won) 1 else 0; 2 -> r.hoops; 3 -> r.heroes
                4 -> if (r.won) r.stars else 0; 5 -> r.forts + r.bosses; else -> 1
            }
            qs.copy(progress = min(qs.target, qs.progress + add))
        }
        return p.copy(quests = q)
    }

    fun claim(p: Profile, index: Int): Profile? {
        val qs = p.quests.getOrNull(index) ?: return null
        if (qs.claimed || qs.progress < qs.target) return null
        val d = defs[qs.id]
        val k = 1f + p.maxUnlocked / 150f
        val list = p.quests.toMutableList(); list[index] = qs.copy(claimed = true)
        return p.copy(quests = list, coins = p.coins + (d.coins * k).roundToInt(), gems = p.gems + d.gems)
    }

    fun title(qs: QuestState) = defs[qs.id].title.format(qs.target)
    fun rewardOf(p: Profile, qs: QuestState): Pair<Int, Int> { val d = defs[qs.id]; return (d.coins * (1f + p.maxUnlocked / 150f)).roundToInt() to d.gems }
}

/** Long-term achievements with gem rewards. */
object Achievements {
    data class Def(val key: String, val title: String, val tiers: List<Long>, val stat: (Profile) -> Long)

    val defs = listOf(
        Def("climber", "Level Climber", listOf(10, 50, 100, 250, 500, 1000, 2500, 5000)) { (it.maxUnlocked - 1).toLong() },
        Def("popper", "Grump Buster", listOf(100, 1000, 10_000, 100_000, 1_000_000)) { it.stats.grumps },
        Def("boss", "Boss Buster", listOf(1, 10, 50, 100, 250, 500)) { it.stats.bosses.toLong() },
        Def("hoops", "Gate Master", listOf(1000, 10_000, 100_000, 1_000_000)) { it.stats.hoops },
        Def("stars", "Star Collector", listOf(30, 150, 500, 1500, 5000, 15000)) { it.totalStars.toLong() },
        Def("hero", "Hero Caller", listOf(10, 100, 1000)) { it.stats.heroes.toLong() },
        Def("perfect", "Perfectionist", listOf(10, 100, 500, 2000)) { it.stats.perfect.toLong() },
        Def("spender", "Big Spender", listOf(10_000, 100_000, 1_000_000)) { it.stats.coinsSpent },
        Def("style", "Fashionista", listOf(5, 15, 30)) { (it.ownedBlasters.size + it.ownedJellies.size + it.ownedTrails.size + it.ownedThemes.size).toLong() },
    )

    data class Item(val def: Def, val tier: Int, val target: Long, val value: Long, val claimed: Boolean) {
        val key get() = "${def.key}_$tier"
        val ready get() = value >= target && !claimed
        val gems get() = 5 + tier * 5
    }

    /** Current visible tier for each achievement (the first unclaimed tier). */
    fun items(p: Profile): List<Item> = defs.map { d ->
        val v = d.stat(p)
        var tier = 0
        while (tier < d.tiers.size - 1 && "${d.key}_$tier" in p.achievementsClaimed) tier++
        Item(d, tier, d.tiers[tier], v, "${d.key}_$tier" in p.achievementsClaimed)
    }

    fun claim(p: Profile, item: Item): Profile? {
        if (!item.ready) return null
        return p.copy(gems = p.gems + item.gems, achievementsClaimed = p.achievementsClaimed + item.key)
    }

    fun anyReady(p: Profile) = items(p).any { it.ready }
}
