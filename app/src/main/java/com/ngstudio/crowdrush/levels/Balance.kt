package com.ngstudio.crowdrush.levels

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** Workshop upgrades. Order is persisted in saves: never reorder, only append. */
enum class Upgrade(val title: String, val costBase: Int, val maxLevel: Int) {
    FIRE_RATE("Fire Rate", 60, 30),
    JELLY_POWER("Troop Power", 70, 30),
    START_SQUAD("Starting Squad", 50, 30),
    HERO_CHARGE("Hero Charge", 80, 30),
    SHIELD("Base Shield", 45, 30),
    COIN_BONUS("Coin Bonus", 90, 30);
}

/** Shared game-balance tables used by the simulation, the level generator and the economy. */
object Balance {
    const val MAX_LEVEL = 5000
    const val BASE_FIRE_RATE = 6f
    const val JELLY_SPEED = 5.6f
    const val GRUMP_SPEED = 2.3f
    const val BRUTE_SPEED = 1.45f

    fun upgradeCost(u: Upgrade, level: Int): Int = (u.costBase * 1.17.pow(level)).roundToInt()

    fun fireRate(lvl: Int) = BASE_FIRE_RATE + 0.27f * lvl
    fun jellyPower(lvl: Int) = 1f + 0.07f * lvl
    fun startSquad(lvl: Int) = 4 * lvl
    fun heroCharge(lvl: Int) = max(18f, 40f - 0.75f * lvl)
    fun shield(lvl: Int) = 30 + 4 * lvl
    fun coinBonus(lvl: Int) = 1f + 0.035f * lvl

    /** Coins for winning level [level] before star / bonus multipliers. */
    fun winCoins(level: Int, kind: LevelKind): Int {
        val base = 30f + 4f * level.toFloat().pow(0.7f)
        val k = when (kind) { LevelKind.BOSS -> 2f; LevelKind.BONUS -> 1f; LevelKind.NORMAL -> 1f }
        return (base * k).roundToInt()
    }

    fun starMultiplier(stars: Int) = 1f + 0.25f * (stars - 1).coerceAtLeast(0)

    /** Coin value of one jelly delivered to the vault in a Sugar Rush bonus level. */
    fun vaultCoinValue(level: Int) = 0.08f + 0.012f * level.toFloat().pow(0.65f)

    fun gemsForWin(level: Int, kind: LevelKind): Int = when (kind) {
        LevelKind.BOSS -> 5 + min(15, level / 100)
        else -> if (level % 25 == 0) 2 else 0
    }
}

/**
 * Expected player strength by level, from a simulation of a typical player who spends most coins on
 * the cheapest core upgrade. Forts and waves scale with this so upgrades always matter but never become a wall.
 */
object PowerCurve {
    private val fire = FloatArray(Balance.MAX_LEVEL + 2)
    private val power = FloatArray(Balance.MAX_LEVEL + 2)
    private val squad = FloatArray(Balance.MAX_LEVEL + 2)
    private val shieldLv = IntArray(Balance.MAX_LEVEL + 2)

    init {
        val lv = IntArray(Upgrade.entries.size)
        var coins = 0f
        val core = listOf(Upgrade.FIRE_RATE, Upgrade.JELLY_POWER, Upgrade.START_SQUAD, Upgrade.SHIELD)
        for (l in 1..Balance.MAX_LEVEL + 1) {
            fire[l] = Balance.fireRate(lv[Upgrade.FIRE_RATE.ordinal])
            power[l] = Balance.jellyPower(lv[Upgrade.JELLY_POWER.ordinal])
            squad[l] = Balance.startSquad(lv[Upgrade.START_SQUAD.ordinal]).toFloat()
            shieldLv[l] = lv[Upgrade.SHIELD.ordinal]
            val kind = DifficultyScript.kindOf(l)
            coins += Balance.winCoins(l, kind) * 1.25f * 0.7f // avg 2 stars, 70% of coins go to upgrades
            while (true) {
                val next = core.filter { lv[it.ordinal] < it.maxLevel }.minByOrNull { Balance.upgradeCost(it, lv[it.ordinal]) } ?: break
                val c = Balance.upgradeCost(next, lv[next.ordinal])
                if (c > coins) break
                coins -= c
                lv[next.ordinal]++
            }
        }
    }

    fun fireRate(level: Int) = fire[level.coerceIn(1, Balance.MAX_LEVEL)]
    fun jellyPower(level: Int) = power[level.coerceIn(1, Balance.MAX_LEVEL)]
    fun squad(level: Int) = squad[level.coerceIn(1, Balance.MAX_LEVEL)]
    fun shieldLevel(level: Int) = shieldLv[level.coerceIn(1, Balance.MAX_LEVEL)]

    /** Expected raw throughput in jelly-HP per second before hoops. */
    fun throughput(level: Int) = fireRate(level) * jellyPower(level)
}
