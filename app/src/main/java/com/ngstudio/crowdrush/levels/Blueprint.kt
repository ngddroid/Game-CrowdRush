package com.ngstudio.crowdrush.levels

/**
 * Level data model. All coordinates are stage-local:
 *  x in [-5, 5] (track width 10 m), z = 0 at the Blaster rail, negative toward the fort (fort at z = FORT_Z).
 */
object Geo {
    const val TRACK_HALF = 5.0f
    const val FORT_Z = -30f
    const val STAGE_SPACING = 46f
    const val ZONE_A_TOP = -5.5f
    const val ZONE_B_TOP = -15f
    const val ZONE_H = 8.5f
}

enum class LevelKind { NORMAL, BONUS, BOSS }

enum class HoopKind {
    MULTIPLY, BURST, DIVIDE, TOLL, SLOT, LOCKED, MEGA, GRUMP_GATE;

    val isNegative get() = this == DIVIDE || this == TOLL
}

/** A Power Hoop (gate). [value] meaning depends on kind. */
data class HoopSpec(
    val kind: HoopKind,
    val x: Float,
    val z: Float,
    val halfW: Float,
    val value: Int,
    val moveAmp: Float = 0f,
    val moveSpeed: Float = 0f,
    val movePhase: Float = 0f,
    val hp: Int = 0,
    val slotValues: IntArray? = null,
)

enum class PropKind {
    WALL,        // x,z -> x2,z2 segment
    BUMPER,      // circle at x,z radius r, bouncy
    PILLAR,      // circle at x,z radius r, solid (not bouncy)
    PIPE,        // mouth x,z -> exit x2,z2
    FAN,         // zone centre x,z, half extents r (x), r2 (z); force = power (signed, +x)
    SWEEPER,     // rotating bar centre x,z, length r, angular speed power
    SAW,         // moving saw along x from x to x2 at z, radius r, speed power
    GOO,         // slow zone centre x,z half extents r, r2
    CRATE,       // blocker centre x,z half extents r, r2, hp
    CONVEYOR,    // push zone centre x,z half extents r,r2, velocity power (+x)
    TURRET,      // enemy turret at x,z, fire period power
}

data class PropSpec(
    val kind: PropKind,
    val x: Float,
    val z: Float,
    val x2: Float = 0f,
    val z2: Float = 0f,
    val r: Float = 0.5f,
    val r2: Float = 0.5f,
    val power: Float = 0f,
    val hp: Int = 0,
)

data class FortSpec(val x: Float, val z: Float, val hp: Int)

data class WaveSpec(
    val firstDelay: Float,
    val interval: Float,
    val size: Int,
    val bruteChance: Float,
    val bruteHp: Int,
    val grumpHp: Float = 1f,
    val spread: Float = 1.6f,
    val speedMul: Float = 1f,
    val shieldDamageMul: Float = 1f,
)

data class BossSpec(val style: Int, val hp: Int, val speed: Float, val stompEvery: Float, val summonEvery: Float, val summonCount: Int)

/**
 * Enemy Warlord: an armoured commander that marches on the player's base mid-stage.
 * [armor] is subtracted from every troop hit (weak troops barely scratch it, so Troop Power matters);
 * every [rallyEvery] s it calls [rallyCount] armoured grumps of [rallyHp]; while it lives the fort takes half
 * damage. At the base it slams the shield for [slam], then pounds [pound] per second until killed.
 */
data class WarlordSpec(
    val hp: Int,
    val armor: Float,
    val speed: Float,
    val appearAt: Float,
    val slam: Float,
    val pound: Float,
    val rallyEvery: Float,
    val rallyCount: Int,
    val rallyHp: Float,
)

data class StageBlueprint(
    val hoops: List<HoopSpec>,
    val props: List<PropSpec>,
    val fort: FortSpec?,
    val boss: BossSpec?,
    val waves: WaveSpec?,
    val vaultSeconds: Float = 0f,
    val bestLaneX: Float = 0f,
    val bestGain: Float = 1f,
    val avgGain: Float = 1f,
    val warlord: WarlordSpec? = null,
)

data class LevelBlueprint(
    val number: Int,
    val kind: LevelKind,
    val theme: Int,
    val themeVariant: Int,
    val difficulty: Float,
    val stages: List<StageBlueprint>,
    val parSeconds: Int,
    val tutorialGuard: Boolean,
    val tutorial: TutorialCue? = null,
)

enum class TutorialCue { AIM_AND_FIRE, CHOOSE_LANE, STOP_GRUMPS, BURST_HOOP, SUGAR_RUSH, HERO, BUMPERS, RED_HOOPS, BRUTE, BOSS, WARLORD }
