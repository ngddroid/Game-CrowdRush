package com.ngstudio.crowdrush.levels

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Collects hoops and props for one stage. Mirroring flips x so every pattern has a twin. */
class StageBuilder {
    val hoops = ArrayList<HoopSpec>()
    val props = ArrayList<PropSpec>()
    var mirror = false

    private fun mx(x: Float) = if (mirror) -x else x

    fun hoop(kind: HoopKind, x: Float, z: Float, halfW: Float, value: Int, moveAmp: Float = 0f, moveSpeed: Float = 0f,
             phase: Float = 0f, hp: Int = 0, slots: IntArray? = null) {
        hoops.add(HoopSpec(kind, mx(x), z, halfW, value, moveAmp, moveSpeed, phase, hp, slots))
    }

    fun mul(x: Float, z: Float, hw: Float, v: Int) = hoop(HoopKind.MULTIPLY, x, z, hw, v)
    fun wall(x1: Float, z1: Float, x2: Float, z2: Float) = props.add(PropSpec(PropKind.WALL, mx(x1), z1, mx(x2), z2))
    fun bumper(x: Float, z: Float, r: Float = 0.62f) = props.add(PropSpec(PropKind.BUMPER, mx(x), z, r = r))
    fun pillar(x: Float, z: Float, r: Float) = props.add(PropSpec(PropKind.PILLAR, mx(x), z, r = r))
    fun pipe(x: Float, z: Float, x2: Float, z2: Float) = props.add(PropSpec(PropKind.PIPE, mx(x), z, mx(x2), z2))
    fun fan(x: Float, z: Float, hx: Float, hz: Float, force: Float) = props.add(PropSpec(PropKind.FAN, mx(x), z, r = hx, r2 = hz, power = if (mirror) -force else force))
    fun sweeper(x: Float, z: Float, len: Float, speed: Float) = props.add(PropSpec(PropKind.SWEEPER, mx(x), z, r = len, power = if (mirror) -speed else speed))
    fun saw(x1: Float, x2: Float, z: Float, speed: Float, r: Float = 0.55f) = props.add(PropSpec(PropKind.SAW, mx(x1), z, mx(x2), z, r = r, power = speed))
    fun goo(x: Float, z: Float, hx: Float, hz: Float) = props.add(PropSpec(PropKind.GOO, mx(x), z, r = hx, r2 = hz))
    fun crate(x: Float, z: Float, hx: Float, hz: Float, hp: Int) = props.add(PropSpec(PropKind.CRATE, mx(x), z, r = hx, r2 = hz, hp = hp))
    fun conveyor(x: Float, z: Float, hx: Float, hz: Float, vel: Float) = props.add(PropSpec(PropKind.CONVEYOR, mx(x), z, r = hx, r2 = hz, power = if (mirror) -vel else vel))
    fun turret(x: Float, z: Float, period: Float) = props.add(PropSpec(PropKind.TURRET, mx(x), z, power = period))
}

/** Picks hoop values appropriate for a difficulty and the expected crowd size. */
class GateValues(val d: Float, val rng: Rng, level: Int) {
    private val scale = (PowerCurve.throughput(level) / Balance.BASE_FIRE_RATE).coerceAtLeast(1f)

    fun good(): Int = when {
        d < 0.3f -> rng.pick(listOf(2, 3, 3, 4, 5))
        d < 0.5f -> rng.pick(listOf(2, 2, 3, 3, 4))
        d < 0.8f -> rng.pick(listOf(2, 2, 2, 3, 3))
        else -> rng.pick(listOf(2, 2, 2, 2, 3))
    }

    fun big(): Int = DifficultyScript.bestMultiplier(d) + rng.intIn(1, 2)
    fun useNegative(): Boolean = rng.chance(DifficultyScript.negativeShare(d))
    fun divideValue(): Int = if (d > 0.8f && rng.chance(0.3f)) 3 else 2
    fun tollN(): Int = ((10 + 30 * d) * scale).roundToInt()
    fun burstN(): Int = ((10 + 14 * d) * sqrt(scale)).roundToInt()
    fun crateHp(): Int = ((8 + 26 * d) * scale).roundToInt()
    fun lockHp(): Int = ((20 + 60 * d) * scale).roundToInt()
    fun gateHp(): Int = ((15 + 40 * d) * scale).roundToInt()
    fun moveSpeed(): Float = max(0.6f, DifficultyScript.moveSpeed(d))

    /** Either a good multiplier or (with negative share) a red hoop. */
    fun maybeBad(b: StageBuilder, x: Float, z: Float, hw: Float) {
        if (useNegative()) {
            if (rng.chance(0.5f)) b.hoop(HoopKind.DIVIDE, x, z, hw, divideValue()) else b.hoop(HoopKind.TOLL, x, z, hw, tollN())
        } else b.mul(x, z, hw, good())
    }
}

class Chunk(val name: String, val minD: Float, val maxD: Float = 99f, val weight: Float = 1f, val build: (StageBuilder, GateValues, Float) -> Unit)

/** ~40 hand-designed layout patterns. Each fills one zone ~8.5 m deep starting at z = zt (going negative). */
object ChunkCatalog {
    private const val PI_F = PI.toFloat()

    val all: List<Chunk> = listOf(
        Chunk("wide_double", 0f, 0.35f, 1.2f) { b, v, zt ->
            b.mul(0f, zt - 3f, 2.6f, max(2, v.good()))
        },
        Chunk("twin_choice", 0f, weight = 1.3f) { b, v, zt ->
            b.wall(0f, zt - 0.8f, 0f, zt - 5.2f)
            b.mul(-2.5f, zt - 3f, 2.0f, v.good())
            v.maybeBad(b, 2.5f, zt - 3f, 2.0f)
        },
        Chunk("triple_lanes", 0.15f, weight = 1.2f) { b, v, zt ->
            b.wall(-1.7f, zt - 0.8f, -1.7f, zt - 5f)
            b.wall(1.7f, zt - 0.8f, 1.7f, zt - 5f)
            b.mul(-3.35f, zt - 3f, 1.4f, v.good())
            v.maybeBad(b, 0f, zt - 3f, 1.45f)
            b.mul(3.35f, zt - 3f, 1.4f, v.big())
        },
        Chunk("stack_ladder", 0.1f, weight = 1.2f) { b, v, zt ->
            b.wall(0.7f, zt - 0.5f, 0.7f, zt - 7.6f)
            b.mul(2.85f, zt - 1.6f, 1.75f, 2)
            b.mul(2.85f, zt - 4.1f, 1.75f, 2)
            b.mul(2.85f, zt - 6.6f, 1.75f, 2)
            b.mul(-2.2f, zt - 4f, 2.3f, v.good())
        },
        Chunk("burst_center", 0.1f) { b, v, zt ->
            b.hoop(HoopKind.BURST, 0f, zt - 3f, 1.6f, v.burstN())
            v.maybeBad(b, -3.35f, zt - 3f, 1.4f)
            v.maybeBad(b, 3.35f, zt - 3f, 1.4f)
            b.mul(0f, zt - 6.6f, 2.8f, 2)
        },
        Chunk("funnel", 0.05f) { b, v, zt ->
            b.wall(-4.9f, zt - 0.4f, -1.5f, zt - 4f)
            b.wall(4.9f, zt - 0.4f, 1.5f, zt - 4f)
            b.mul(0f, zt - 5.2f, 1.5f, v.good() + 1)
        },
        Chunk("bumper_field", 0.2f) { b, v, zt ->
            b.bumper(-2.5f, zt - 2f); b.bumper(0f, zt - 3.2f); b.bumper(2.5f, zt - 2f)
            if (v.d > 0.4f) { b.bumper(-1.25f, zt - 5f); b.bumper(1.25f, zt - 5f) }
            b.mul(0f, zt - 7.3f, 3.2f, v.good())
        },
        Chunk("pipe_shortcut", 0.25f) { b, v, zt ->
            b.pipe(3.9f, zt - 0.8f, -3.2f, zt - 6.6f)
            b.mul(-3.2f, zt - 7.6f, 1.35f, v.big())
            b.mul(0.6f, zt - 4f, 2.2f, 2)
        },
        Chunk("crate_vault", 0.3f) { b, v, zt ->
            b.wall(0.8f, zt - 1.6f, 0.8f, zt - 7.2f)
            b.crate(2.85f, zt - 3f, 1.6f, 0.55f, v.crateHp())
            b.mul(2.85f, zt - 5.6f, 1.6f, v.big() + 2)
            b.mul(-2.2f, zt - 4f, 2.4f, 2)
        },
        Chunk("moving_pair", 0.3f) { b, v, zt ->
            val s = v.moveSpeed()
            b.hoop(HoopKind.MULTIPLY, 0f, zt - 2.5f, 1.5f, v.good(), 2.9f, s, 0f)
            b.hoop(HoopKind.MULTIPLY, 0f, zt - 6.2f, 1.5f, v.good(), 2.9f, s, PI_F)
        },
        Chunk("slot_alley", 0.45f) { b, v, zt ->
            b.wall(-2.3f, zt - 2f, -2.3f, zt - 6f)
            b.wall(2.3f, zt - 2f, 2.3f, zt - 6f)
            val slots = if (v.d > 0.8f) intArrayOf(2, 3, -2, -3) else intArrayOf(2, 4, -2)
            b.hoop(HoopKind.SLOT, 0f, zt - 4f, 2.0f, 2, slots = slots)
            b.mul(-3.7f, zt - 4f, 1.1f, 2)
            b.mul(3.7f, zt - 4f, 1.1f, 2)
        },
        Chunk("toll_booth", 0.35f) { b, v, zt ->
            b.wall(3.0f, zt - 1.4f, 3.0f, zt - 4.6f)
            b.hoop(HoopKind.TOLL, -0.9f, zt - 3f, 3.6f, v.tollN())
            b.mul(4.0f, zt - 3f, 0.9f, v.big())
            b.mul(0f, zt - 6.6f, 3f, 2)
        },
        Chunk("zigzag", 0.4f) { b, v, zt ->
            b.wall(-4.9f, zt - 1f, 1.4f, zt - 3f)
            b.wall(4.9f, zt - 4.2f, -1.4f, zt - 6.2f)
            b.mul(2.9f, zt - 2.4f, 1.6f, 2)
            b.mul(-3.0f, zt - 5.6f, 1.7f, v.good())
            b.mul(2.5f, zt - 7.7f, 2.1f, 2)
        },
        Chunk("divider_trap", 0.35f) { b, v, zt ->
            b.wall(0.4f, zt - 1f, 0.4f, zt - 7.2f)
            b.hoop(HoopKind.DIVIDE, 2.7f, zt - 2.4f, 1.9f, 2)
            b.mul(2.7f, zt - 5.4f, 1.9f, v.big() + 1)
            b.mul(-2.4f, zt - 3.2f, 2.2f, 2)
            b.mul(-2.4f, zt - 6.4f, 2.2f, 2)
        },
        Chunk("fan_lane", 0.45f) { b, v, zt ->
            b.fan(0f, zt - 3f, 4.6f, 1.1f, 6.5f)
            b.mul(3.2f, zt - 5.6f, 1.6f, v.big())
            b.mul(-1.2f, zt - 5.6f, 1.6f, 2)
        },
        Chunk("sweeper", 0.5f) { b, v, zt ->
            b.sweeper(0f, zt - 4f, 2.6f, 1.6f + v.d)
            b.mul(-3.75f, zt - 4f, 1.15f, v.good())
            b.mul(3.75f, zt - 4f, 1.15f, 2)
            b.mul(0f, zt - 7.5f, 2.6f, 2)
        },
        Chunk("saw_rail", 0.5f) { b, v, zt ->
            b.saw(-4f, 4f, zt - 2f, 2f + 2f * v.d)
            b.mul(0f, zt - 4.6f, 3.1f, v.good())
            v.maybeBad(b, 0f, zt - 7.2f, 1.6f)
        },
        Chunk("goo_pool", 0.4f) { b, v, zt ->
            b.goo(-2.3f, zt - 3f, 2.5f, 1.6f)
            b.mul(-2.3f, zt - 5.8f, 1.8f, v.big())
            b.mul(2.6f, zt - 4f, 2f, 2)
        },
        Chunk("locked_prize", 0.4f) { b, v, zt ->
            b.hoop(HoopKind.LOCKED, 0f, zt - 4f, 1.6f, 6 + (if (v.d < 0.8f) 4 else 2), hp = v.lockHp())
            b.mul(-3.5f, zt - 4f, 1.3f, 2)
            b.mul(3.5f, zt - 4f, 1.3f, 2)
        },
        Chunk("mega_station", 0.55f) { b, v, zt ->
            b.wall(0f, zt - 2f, 0f, zt - 6f)
            b.hoop(HoopKind.MEGA, -2.6f, zt - 4f, 2.0f, 10)
            b.mul(2.6f, zt - 4f, 2.0f, v.good())
            b.mul(0f, zt - 7.5f, 2.4f, 2)
        },
        Chunk("grump_ambush", 0.6f, weight = 0.8f) { b, v, zt ->
            b.mul(-3.2f, zt - 2.8f, 1.6f, v.good())
            b.mul(3.2f, zt - 2.8f, 1.6f, 2)
            b.hoop(HoopKind.GRUMP_GATE, 0f, zt - 6.6f, 2.3f, 2, hp = v.gateHp())
        },
        Chunk("turret_nest", 0.65f, weight = 0.8f) { b, v, zt ->
            b.turret(4.55f, zt - 4f, max(1.6f, 3.6f - v.d))
            b.crate(2.2f, zt - 2.4f, 0.9f, 0.45f, v.crateHp() / 2)
            b.mul(0f, zt - 5f, 2.5f, v.good())
            b.mul(-3.6f, zt - 7f, 1.2f, 2)
        },
        Chunk("diagonal_deflector", 0.25f) { b, v, zt ->
            b.wall(-4.7f, zt - 1f, 2.0f, zt - 6f)
            b.mul(3.4f, zt - 6.6f, 1.5f, v.good())
            b.mul(-3.2f, zt - 6.2f, 1.6f, 2)
        },
        Chunk("gauntlet", 0.55f) { b, v, zt ->
            b.wall(-1.6f, zt - 0.5f, -1.6f, zt - 8f)
            b.wall(1.6f, zt - 0.5f, 1.6f, zt - 8f)
            b.mul(0f, zt - 2f, 1.4f, 2)
            b.mul(0f, zt - 4.6f, 1.4f, 2)
            b.saw(-1.1f, 1.1f, zt - 6.6f, 1.6f + v.d, 0.45f)
            v.maybeBad(b, -3.3f, zt - 4f, 1.6f)
            v.maybeBad(b, 3.3f, zt - 4f, 1.6f)
        },
        Chunk("pinball_arc", 0.3f) { b, v, zt ->
            b.bumper(-3.5f, zt - 1.5f); b.bumper(-2.2f, zt - 3f); b.bumper(-0.6f, zt - 3.9f); b.bumper(1.0f, zt - 3.9f)
            b.mul(3f, zt - 6.2f, 1.8f, v.big())
            b.mul(-2.5f, zt - 6.6f, 1.8f, 2)
        },
        Chunk("twin_pipes", 0.6f) { b, v, zt ->
            b.pipe(-3.8f, zt - 0.9f, 2.6f, zt - 6.6f)
            b.pipe(3.8f, zt - 0.9f, -2.6f, zt - 6.6f)
            b.mul(2.6f, zt - 7.6f, 1.25f, v.big())
            v.maybeBad(b, -2.6f, zt - 7.6f, 1.25f)
            b.mul(0f, zt - 4f, 1.8f, 2)
        },
        Chunk("conveyor_push", 0.5f) { b, v, zt ->
            b.conveyor(0f, zt - 2.5f, 4.6f, 1f, 3.5f)
            b.mul(3.6f, zt - 5f, 1.3f, v.big())
            b.mul(-1.2f, zt - 5f, 2f, 2)
        },
        Chunk("checker", 0.45f) { b, v, zt ->
            b.mul(-2.5f, zt - 2.5f, 2.2f, v.good())
            v.maybeBad(b, 2.5f, zt - 2.5f, 2.2f)
            v.maybeBad(b, -2.5f, zt - 6f, 2.2f)
            b.mul(2.5f, zt - 6f, 2.2f, v.good())
        },
        Chunk("center_pillar", 0.15f) { b, v, zt ->
            b.pillar(0f, zt - 2.5f, 1.2f)
            b.mul(-2.8f, zt - 4.6f, 2.0f, v.good())
            b.mul(2.8f, zt - 4.6f, 2.0f, 2)
        },
        Chunk("risk_triad", 0.5f) { b, v, zt ->
            b.hoop(HoopKind.MULTIPLY, 0f, zt - 2.8f, 0.95f, v.big(), 3.2f, v.moveSpeed() * 1.2f, 0f)
            b.mul(-3f, zt - 6f, 1.6f, v.good())
            b.hoop(HoopKind.BURST, 3f, zt - 6f, 1.6f, v.burstN())
        },
        Chunk("crate_line", 0.35f) { b, v, zt ->
            val hp = max(4, v.crateHp() / 2)
            for (x in floatArrayOf(-3.75f, -1.25f, 1.25f, 3.75f)) b.crate(x, zt - 2.5f, 1.15f, 0.5f, hp)
            b.mul(0f, zt - 5f, 4.6f, 2)
        },
        Chunk("moving_stack", 0.65f) { b, v, zt ->
            val s = v.moveSpeed()
            b.hoop(HoopKind.MULTIPLY, 0f, zt - 1.8f, 1.2f, 2, 3.2f, s, 0f)
            b.hoop(HoopKind.MULTIPLY, 0f, zt - 4.2f, 1.2f, 2, 3.2f, s, PI_F)
            b.hoop(HoopKind.MULTIPLY, 0f, zt - 6.6f, 1.2f, 2, 3.2f, s, PI_F * 0.5f)
        },
        Chunk("funnel_tight", 0.7f) { b, v, zt ->
            b.wall(-5f, zt - 1.6f, -0.75f, zt - 3.6f)
            b.wall(5f, zt - 1.6f, 0.75f, zt - 3.6f)
            b.mul(0f, zt - 4.6f, 0.75f, v.big() + 1)
            b.mul(0f, zt - 7f, 2.5f, 2)
        },
        Chunk("split_merge", 0.4f) { b, v, zt ->
            b.wall(-1.7f, zt - 1f, -1.7f, zt - 6.4f)
            b.wall(1.7f, zt - 1f, 1.7f, zt - 6.4f)
            v.maybeBad(b, -3.35f, zt - 3.4f, 1.4f)
            b.mul(0f, zt - 2.6f, 1.45f, 2)
            b.mul(0f, zt - 5.2f, 1.45f, 2)
            b.mul(3.35f, zt - 3.4f, 1.4f, v.good())
        },
        Chunk("bumper_gate", 0.35f) { b, v, zt ->
            b.bumper(-1.2f, zt - 2f); b.bumper(1.2f, zt - 2f)
            b.mul(0f, zt - 4.4f, 1.0f, v.big())
            b.mul(0f, zt - 7f, 3.5f, 2)
        },
        Chunk("wind_tunnel", 0.7f, weight = 0.8f) { b, v, zt ->
            b.fan(0f, zt - 2f, 4.6f, 0.9f, 6f)
            b.fan(0f, zt - 5.2f, 4.6f, 0.9f, -6f)
            b.mul(-3.3f, zt - 3.6f, 1.5f, v.good())
            b.mul(3.3f, zt - 7f, 1.5f, v.good())
        },
        Chunk("double_doors", 0.2f) { b, v, zt ->
            b.mul(-1.6f, zt - 2.4f, 1.5f, 2)
            b.mul(1.6f, zt - 2.4f, 1.5f, 2)
            b.mul(0f, zt - 5.6f, 2.2f, v.good())
        },
        Chunk("side_pocket", 0.3f) { b, v, zt ->
            b.wall(-2.6f, zt - 0.8f, -2.6f, zt - 6.8f)
            b.mul(-3.85f, zt - 3.8f, 1.05f, v.big() + 1)
            b.mul(1.2f, zt - 3f, 3.4f, 2)
            v.maybeBad(b, 1.2f, zt - 6.2f, 2.6f)
        },
        Chunk("crate_wall_slot", 0.5f) { b, v, zt ->
            b.crate(-2.6f, zt - 2.4f, 2.3f, 0.55f, v.crateHp())
            b.crate(2.6f, zt - 2.4f, 2.3f, 0.55f, v.crateHp())
            b.mul(0f, zt - 2.4f, 0.3f, 2)
            b.mul(-2.6f, zt - 5f, 2.2f, v.big())
            b.mul(2.6f, zt - 5f, 2.2f, v.good())
        },
        Chunk("goo_bumpers", 0.6f) { b, v, zt ->
            b.goo(0f, zt - 2.8f, 4.6f, 1.0f)
            b.bumper(-2f, zt - 5f); b.bumper(2f, zt - 5f)
            b.mul(0f, zt - 6.8f, 2.2f, v.big())
        },
    )

    /** Fort approach: funnels the crowd toward the fort and optionally adds a final element. */
    fun approach(b: StageBuilder, v: GateValues, level: Int, fortX: Float) {
        b.mirror = false
        b.wall(-5f, -23.2f, fortX - 2.9f, -27.2f)
        b.wall(5f, -23.2f, fortX + 2.9f, -27.2f)
        if (v.d < 0.35f) b.mul(fortX, -24.6f, 2.6f, 2)
        else if (DifficultyScript.masteryTier(level) >= 1 && v.rng.chance(0.25f)) {
            b.hoop(HoopKind.GRUMP_GATE, fortX, -24.8f, 2.4f, 2, hp = v.gateHp())
        }
    }

    fun eligible(d: Float): List<Chunk> = all.filter { d >= it.minD && d <= it.maxD }

    fun pick(d: Float, rng: Rng, avoid: Set<String>): Chunk {
        val pool = eligible(d).filter { it.name !in avoid }.ifEmpty { eligible(d) }
        // favour newer / harder patterns as difficulty rises
        val weights = pool.map { it.weight * (1f + (it.minD * d * 2f)) }
        var t = rng.nextFloat() * weights.sum()
        for (i in pool.indices) {
            t -= weights[i]
            if (t <= 0f) return pool[i]
        }
        return pool.last()
    }
}
