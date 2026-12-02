package com.ngstudio.crowdrush.levels

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * The difficulty script for all 5,000 levels.
 *
 *  Levels 1–10 : hand-tuned 0.05 → 0.25, Tutorial Guard on (cannot be lost).
 *  Levels 11+  : base(B) = 0.30 + 0.50·(1 − e^(−(B−1)/6)) + 0.20·(1 − e^(−(B−1)/120)), B = 10-level block
 *                D(L) = base(B) + saw[(L−1) mod 10]   (harder, harder, breather bonus, harder, BOSS)
 */
object DifficultyScript {
    private val STARTER = floatArrayOf(0.05f, 0.07f, 0.09f, 0.11f, 0.12f, 0.24f, 0.28f, 0.32f, 0.36f, 0.40f)
    private val SAW = floatArrayOf(0f, 0.03f, 0.06f, 0.09f, -0.06f, 0.10f, 0.13f, 0.16f, 0.19f, 0.26f)

    fun base(level: Int): Float {
        val b = (level - 1) / 10
        val t = (b - 1).toFloat()
        // harder from the start (user feedback: levels after 5 were too easy) and a faster early ramp
        return (0.44f + 0.48f * (1f - exp(-t / 5f)) + 0.22f * (1f - exp(-t / 120f)))
    }

    fun difficulty(level: Int): Float {
        if (level <= 10) return STARTER[(level - 1).coerceIn(0, 9)]
        return base(level) + SAW[(level - 1) % 10]
    }

    /** First level with an enemy Warlord. */
    const val FIRST_WARLORD = 18

    /** Warlord levels: the hard step before each boss (x8), and from level 300 also x3. Never bonus/boss levels. */
    fun hasWarlord(level: Int): Boolean =
        level >= FIRST_WARLORD && kindOf(level) == LevelKind.NORMAL && (level % 10 == 8 || (level >= 300 && level % 10 == 3))

    fun kindOf(level: Int): LevelKind = when {
        level % 10 == 0 -> LevelKind.BOSS
        level % 10 == 5 -> LevelKind.BONUS
        else -> LevelKind.NORMAL
    }

    fun stageCount(level: Int, d: Float): Int = when {
        kindOf(level) == LevelKind.BONUS -> 1
        level <= 3 -> 1
        level <= 8 -> 2
        level == 9 -> 3
        kindOf(level) == LevelKind.BOSS -> 1 + (if (d >= 0.45f) 1 else 0) + (if (d >= 0.85f) 1 else 0)
        else -> 2 + (if (d >= 0.45f) 1 else 0) + (if (d >= 0.8f) 1 else 0)
    }

    /** Target seconds to destroy one fort for a player of typical strength using a decent lane. */
    fun stageTargetSeconds(d: Float) = 10f + 14f * min(d, 1.3f)

    /** Fraction of a typical player's stream the enemy waves are sized to absorb. */
    /** Share of the player's multiplied army that enemy waves are sized to absorb (0.30 → 0.75). */
    fun enemyPressure(d: Float) = 0.36f + 0.50f * (min(d, 1.3f) / 1.3f)

    /** Extra pressure once upgrades flatten out, so levels keep getting harder all the way to 5,000. */
    fun lateFactor(level: Int): Float = 1f + 0.24f * (kotlin.math.ln(1f + level / 400f) / kotlin.math.ln(2f))

    /** Fort / boss HP growth beyond the power curve: stages run longer (more waves) as levels climb. */
    fun hpFactor(level: Int): Float {
        if (level <= 10) return 1f
        val l = level.toFloat()
        return 1f + 0.8f * (1f - kotlin.math.exp(-(l - 10f) / 200f)) + 0.45f * kotlin.math.ln(1f + l / 800f)
    }

    /** Late worlds: leaked grumplings hit the shield harder (upgrades max out around level 800). */
    fun shieldDamageMul(level: Int): Float =
        if (level <= 700) 1f else 1f + 0.5f * (kotlin.math.ln(level / 700f) / kotlin.math.ln(2f))

    /** Lateral spread of an enemy wave (wider waves force the player to sweep). */
    fun waveSpread(d: Float) = 1.4f + 2.4f * min(d, 1f)

    /** Grumpling speed multiplier. */
    fun grumpSpeed(d: Float) = 1f + 0.25f * min(d, 1.3f)

    fun waveInterval(d: Float) = max(2.4f, 7.8f - 5.0f * d)
    fun bruteChance(d: Float) = ((d - 0.30f) * 0.5f).coerceIn(0f, 0.35f)
    fun negativeShare(d: Float) = ((d - 0.25f) * 0.5f).coerceIn(0f, 0.40f)
    fun moveSpeed(d: Float) = (d - 0.3f).coerceIn(0f, 0.9f) * 1.8f
    fun obstaclesPerStage(d: Float) = (d * 4.5f).toInt().coerceIn(0, 5)
    fun bestMultiplier(d: Float) = when { d < 0.3f -> 5; d < 0.5f -> 4; d < 0.8f -> 3; else -> 2 }

    /** How close to the best lane a player must aim to hit the target time (0 = average lane, 1 = best lane). */
    fun skillFactor(d: Float) = (0.35f + 0.45f * min(d, 1f)).coerceIn(0f, 0.9f)

    /** Mastery tier unlocks new elements as levels progress past the numeric curve. */
    fun masteryTier(level: Int): Int = when {
        level < 150 -> 0
        level < 250 -> 1
        level < 400 -> 2
        level < 600 -> 3
        level < 800 -> 4
        level < 1000 -> 5
        else -> 6 + (level - 1000) / 500
    }

    /** Flow assist: difficulty eased after consecutive losses on the same level (max −0.15). */
    fun flowAssist(consecutiveLosses: Int): Float = -min(0.15f, 0.05f * max(0, consecutiveLosses - 1))

    fun parSeconds(level: Int, stages: Int, d: Float): Int = (stages * (stageTargetSeconds(d) * 1.35f + 4f)).toInt()

    @Suppress("unused")
    fun describe(level: Int): String {
        val d = difficulty(level)
        return "L$level D=${"%.3f".format(d)} kind=${kindOf(level)} stages=${stageCount(level, d)} " +
            "wave=${"%.1f".format(waveInterval(d))}s neg=${(negativeShare(d) * 100).toInt()}% " +
            "brute=${(bruteChance(d) * 100).toInt()}% best=x${bestMultiplier(d)} pow=${"%.2f".format(PowerCurve.throughput(level).toDouble().pow(1.0))}"
    }
}
