package com.ngstudio.crowdrush.sim

import com.ngstudio.crowdrush.levels.Balance
import com.ngstudio.crowdrush.levels.PowerCurve

/** Champions launched with the charge meter. Order is persisted (hero levels by index): only append. */
enum class HeroType(val title: String, val role: String, val baseHp: Float) {
    GUMMO("Gummo", "Tank · plows through crowds", 60f),
    POPPER("Popper", "Bomber · explodes on impact", 25f),
    TWINZY("Twinzy", "Splitter · multiplies at gates", 30f),
    MAGS("Mags", "Rally · powers up nearby troops", 40f),
    BRRR("Brrr", "Freezer · freezes enemies", 35f),
    VOLT("Volt", "Storm · chain lightning zaps", 34f),
    BLAZE("Blaze", "Inferno · burns enemies ahead", 38f),
    TITAN("Titan", "Colossus · grows at every gate", 70f);
}

/**
 * Cannon models the player can own. Each one changes how troops leave the barrel.
 * [rateMul] scales shots per second, [shots] troops per shot, [powerMul] troop strength,
 * [giantEvery] makes every Nth shot a giant worth [giantPower] troops, [speedMul] scales troop speed.
 * Net firepower stays within ~1.0–1.7× of the Rookie so levels remain fair. Persisted by index: only append.
 */
enum class CannonType(
    val title: String, val blurb: String,
    val rateMul: Float, val shots: Int, val powerMul: Float, val spread: Float,
    val giantEvery: Int = 0, val giantPower: Float = 1f, val speedMul: Float = 1f,
    val coins: Int, val gems: Int = 0,
) {
    ROOKIE("Rookie", "Steady single shot", 1f, 1, 1f, 0.3f, coins = 0),
    TWIN("Twin Barrel", "Two troops per shot", 0.62f, 2, 1f, 0.42f, coins = 2500),
    SPREAD("Tri-Spread", "Fans 3 troops across the track", 0.46f, 3, 1f, 1.1f, coins = 7000),
    GATLING("Gatling", "Blazing stream of light troops", 2.3f, 1, 0.5f, 0.55f, coins = 14000),
    PLASMA("Plasma Rail", "Fast, tough plasma troopers", 0.9f, 1, 1.35f, 0.2f, speedMul = 1.3f, coins = 24000),
    MORTAR("Heavy Mortar", "Every 5th shot drops a giant", 0.85f, 1, 1f, 0.3f, giantEvery = 5, giantPower = 4f, coins = 0, gems = 150),
    STORM("Storm Quad", "Four barrels of pure firepower", 0.42f, 4, 1f, 0.75f, coins = 0, gems = 400);

    /** Troop-strength output per second relative to the Rookie (used by the shop and tests). */
    val firepower: Float
        get() {
            val giantShare = if (giantEvery > 0) (giantEvery - 1f + giantPower) / giantEvery else 1f
            return rateMul * shots * powerMul * giantShare
        }
}

/** One-tap boosts used during a level. Stock is bought in the shop. Persisted by index: only append. */
enum class PowerUp(val title: String, val blurb: String, val price: Int) {
    FRENZY("Frenzy", "Double fire rate for 6 s", 350),
    AIRSTRIKE("Airstrike", "Missiles blast the biggest crowd", 500),
    FREEZE("Deep Freeze", "Freezes every enemy for 4 s", 400),
    REPAIR("Repair Kit", "Restores 40% shield", 300);

    companion object {
        /** Powers stay hidden in the tutorial levels. */
        const val UNLOCK_LEVEL = 8
    }
}

/** Everything the player brings into a level (from upgrades, the cannon and the equipped hero). */
data class Loadout(
    val fireRate: Float,
    val jellyPower: Float,
    val startSquad: Int,
    val heroCharge: Float,
    val shield: Int,
    val hero: HeroType,
    val heroLevel: Int,
    val cannon: CannonType = CannonType.ROOKIE,
    val powers: IntArray = IntArray(PowerUp.entries.size),
) {
    val heroPower get() = 1f + 0.15f * heroLevel

    companion object {
        /** A player with the typical upgrades for [level] (used by bots and tests). */
        fun typical(level: Int, cannon: CannonType = CannonType.ROOKIE) = Loadout(
            fireRate = PowerCurve.fireRate(level),
            jellyPower = PowerCurve.jellyPower(level),
            startSquad = PowerCurve.squad(level).toInt(),
            heroCharge = Balance.heroCharge(0),
            shield = Balance.shield(PowerCurve.shieldLevel(level)),
            hero = HeroType.GUMMO,
            heroLevel = 0,
            cannon = cannon,
        )
    }
}
