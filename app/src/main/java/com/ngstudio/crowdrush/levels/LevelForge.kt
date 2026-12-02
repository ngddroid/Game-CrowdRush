package com.ngstudio.crowdrush.levels

import kotlin.math.max
import kotlin.math.pow
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** World / theme schedule: a new world every 50 levels, 10 themes × 10 colour variants = 100 worlds. */
object ThemeSchedule {
    const val LEVELS_PER_WORLD = 50
    const val THEME_COUNT = 10
    fun world(level: Int) = (level - 1) / LEVELS_PER_WORLD
    /** Base battlefield (0..9) of the level's random world. */
    fun theme(level: Int) = com.ngstudio.crowdrush.world.Worlds.forLevel(level) % THEME_COUNT
    /** World variant (0..51: time of day × colour mood) of the level's random world. */
    fun variant(level: Int) = com.ngstudio.crowdrush.world.Worlds.forLevel(level) / THEME_COUNT
}

/**
 * Deterministic level generator. Same level number → same level on every device.
 * Levels 1–10 come from [StarterLevels]; everything else is assembled from [ChunkCatalog] patterns,
 * then calibrated against the [PowerCurve] so the fort takes the target time for a typical player.
 */
object LevelForge {
    /** Real-world efficiency of the analytic gain (crowds spread, some jellies miss stacked hoops). */
    const val EFFICIENCY = 0.6f

    // Warlord balance knobs (see warlord()); tuned with WarlordTest
    const val WARLORD_ARMOR = 0.6f
    const val WARLORD_KILL_SECONDS = 48f
    /** Share of the stream that actually reaches the Warlord (the rest hits waves / the fort). */
    const val WARLORD_FOCUS = 0.5f
    const val WARLORD_SLAM = 0.55f
    const val WARLORD_POUND = 0.2f
    /** Escort pressure relative to the normal waves it replaces. */
    const val WARLORD_RALLY_PRESSURE = 1.1f

    private val cache = object : LinkedHashMap<Long, LevelBlueprint>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, LevelBlueprint>?) = size > 12
    }

    fun build(level: Int, assist: Float = 0f): LevelBlueprint {
        val key = level.toLong() * 1000 + (assist * 100).roundToInt()
        synchronized(cache) { cache[key]?.let { return it } }
        val bp = if (level <= 10) StarterLevels.build(level) else generate(level, assist)
        synchronized(cache) { cache[key] = bp }
        return bp
    }

    private fun generate(level: Int, assist: Float): LevelBlueprint {
        val kind = DifficultyScript.kindOf(level)
        val d = max(0.05f, DifficultyScript.difficulty(level) + assist)
        val rng = Rng.forLevel(level)
        val stageCount = DifficultyScript.stageCount(level, d)
        val stages = ArrayList<StageBlueprint>()
        val recent = ArrayDeque<String>()
        for (s in 0 until stageCount) {
            val isLast = s == stageCount - 1
            val stage = when {
                kind == LevelKind.BONUS -> bonusStage(level, d, rng)
                kind == LevelKind.BOSS && isLast -> bossStage(level, d, rng, s, recent)
                else -> normalStage(level, d, rng, s, recent)
            }
            stages.add(stage)
        }
        return LevelBlueprint(
            number = level, kind = kind,
            theme = ThemeSchedule.theme(level), themeVariant = ThemeSchedule.variant(level),
            difficulty = d, stages = stages,
            parSeconds = DifficultyScript.parSeconds(level, stageCount, d),
            tutorialGuard = false,
            tutorial = firstAppearanceCue(level),
        )
    }

    private fun firstAppearanceCue(level: Int): TutorialCue? = if (level == DifficultyScript.FIRST_WARLORD) TutorialCue.WARLORD else null

    private class Layout(val b: StageBuilder, val r: LaneGraph.Result, val fortX: Float, val names: List<String>)

    private fun layout(level: Int, d: Float, rng: Rng, recent: ArrayDeque<String>): Layout {
        repeat(16) {
            val b = StageBuilder()
            val v = GateValues(d, rng, level)
            val used = HashSet<String>(recent)
            val names = ArrayList<String>(2)
            for (zt in floatArrayOf(Geo.ZONE_A_TOP, Geo.ZONE_B_TOP)) {
                val c = ChunkCatalog.pick(d, rng, used)
                used.add(c.name)
                names.add(c.name)
                b.mirror = rng.chance(0.5f)
                c.build(b, v, zt)
            }
            val fortX = if (d < 0.4f) 0f else rng.range(-1.4f, 1.4f)
            ChunkCatalog.approach(b, v, level, fortX)
            val r = LaneGraph.analyze(b.hoops, b.props)
            if (r.bestGain in 2.5f..80f && r.avgGain >= 0.9f) return Layout(b, r, fortX, names)
        }
        // fallback: guaranteed-safe pattern
        val b = StageBuilder()
        val v = GateValues(min(d, 0.25f), rng, level)
        ChunkCatalog.all.first { it.name == "twin_choice" }.build(b, v, Geo.ZONE_A_TOP)
        ChunkCatalog.all.first { it.name == "wide_double" }.build(b, v, Geo.ZONE_B_TOP)
        ChunkCatalog.approach(b, v, level, 0f)
        return Layout(b, LaneGraph.analyze(b.hoops, b.props), 0f, listOf("twin_choice", "wide_double"))
    }

    private fun calibratedHp(level: Int, d: Float, r: LaneGraph.Result, stageIndex: Int, seconds: Float): Int {
        val eff = (r.avgGain + (r.bestGain - r.avgGain) * DifficultyScript.skillFactor(d)) * EFFICIENCY
        // waves absorb a share of the player's multiplied army; the fort budget is what is left over
        val absorb = min(0.85f, DifficultyScript.enemyPressure(d) * DifficultyScript.lateFactor(level))
        val net = PowerCurve.throughput(level) * eff * (1f - absorb * 0.75f)
        val hp = net * seconds * (1f + 0.1f * stageIndex) * DifficultyScript.hpFactor(level)
        return roundNice(hp)
    }

    private fun waves(level: Int, d: Float, r: LaneGraph.Result, props: List<PropSpec> = emptyList()): WaveSpec {
        val interval = DifficultyScript.waveInterval(d)
        val tier = DifficultyScript.masteryTier(level)
        val pScale = PowerCurve.throughput(level) / Balance.BASE_FIRE_RATE
        val grumpHp = max(if (tier >= 1 && level % 3 == 0) 2f else 1f, pScale.toDouble().pow(0.7).roundToInt().toFloat())
        // waves scale with the player's realistic multiplied stream (not the raw cannon rate), so they stay a threat
        val pressure = min(0.85f, DifficultyScript.enemyPressure(d) * DifficultyScript.lateFactor(level))
        // lane analysis over-estimates chained gates (real crowds merge and fight); measured gains sit around ×5–10
        val effGain0 = (r.avgGain + (r.bestGain - r.avgGain) * DifficultyScript.skillFactor(d)).coerceIn(4.5f, 7f)
        // bumpers, sweepers, saws and goo scatter or slow troops, so stages full of them get smaller waves
        val waste = props.count { it.kind == PropKind.BUMPER || it.kind == PropKind.SWEEPER || it.kind == PropKind.SAW || it.kind == PropKind.GOO }
        val effGain = effGain0 * Math.pow(0.9, waste.toDouble()).toFloat()
        val rate = pressure * PowerCurve.throughput(level) * effGain
        val size = max(1, (rate * interval / grumpHp).roundToInt())
        val brutePower = (PowerCurve.throughput(level) / Balance.BASE_FIRE_RATE)
        return WaveSpec(
            firstDelay = if (d < 0.4f) 4.5f else 3f,
            interval = interval,
            size = size,
            bruteChance = DifficultyScript.bruteChance(d),
            bruteHp = (20f * brutePower * (1f + 0.5f * min(d, 1.3f))).roundToInt(),
            grumpHp = grumpHp,
            spread = DifficultyScript.waveSpread(d),
            speedMul = DifficultyScript.grumpSpeed(d),
            shieldDamageMul = DifficultyScript.shieldDamageMul(level),
        )
    }

    private fun normalStage(level: Int, d: Float, rng: Rng, index: Int, recent: ArrayDeque<String>): StageBlueprint {
        val lay = layout(level, d, rng, recent)
        remember(recent, lay.names)
        val b = lay.b; val r = lay.r
        val hp = calibratedHp(level, d, r, index, DifficultyScript.stageTargetSeconds(d))
        val w = waves(level, d, r, b.props)
        // the Warlord leads the final stage of a warlord level
        val isLast = index == DifficultyScript.stageCount(level, d) - 1
        val lord = if (isLast && DifficultyScript.hasWarlord(level)) warlord(level, d, r, w) else null
        return StageBlueprint(b.hoops, b.props, FortSpec(lay.fortX, Geo.FORT_Z, hp), null, w,
            bestLaneX = r.bestX, bestGain = r.bestGain, avgGain = r.avgGain, warlord = lord)
    }

    /**
     * Warlord tuning, all relative to the typical player for [level] (PowerCurve):
     *  - armour = WARLORD_ARMOR × typical troop power, so a typical troop deals ~half, an under-upgraded one far less;
     *  - HP = what a typical player's focused, multiplied stream (after armour) deals in [killSeconds];
     *  - the slam + pound are shares of the typical shield, so a Base Shield upgrade buys real time.
     */
    private fun warlord(level: Int, d: Float, r: LaneGraph.Result, w: WaveSpec): WarlordSpec {
        val power = PowerCurve.jellyPower(level)
        val armor = WARLORD_ARMOR * power
        val gain = (r.avgGain + (r.bestGain - r.avgGain) * DifficultyScript.skillFactor(d)).coerceIn(4.5f, 7f) * EFFICIENCY
        val perTroop = power - armor
        val killSeconds = WARLORD_KILL_SECONDS + 3f * min(d, 1.3f)
        // no late-game growth factors here: upgrades cap out around level 800, so the Warlord must stay beatable
        // by a fully upgraded player and one slam must never be a one-shot
        val hp = PowerCurve.fireRate(level) * gain * perTroop * killSeconds * WARLORD_FOCUS
        val shield = Balance.shield(PowerCurve.shieldLevel(level)).toFloat()
        val rallyHp = max(2f, w.grumpHp * 2f)
        val rallyEvery = max(3.6f, 6.5f - 2f * min(d, 1.3f))
        // the escort replaces the normal waves while he lives, at a little more than the same pressure
        val waveHpPerSecond = w.size * w.grumpHp / w.interval
        val rallyCount = (WARLORD_RALLY_PRESSURE * waveHpPerSecond * rallyEvery / rallyHp).roundToInt().coerceIn(2, 16)
        return WarlordSpec(
            hp = roundNice(hp), armor = armor,
            speed = 1.25f * DifficultyScript.grumpSpeed(d),
            appearAt = 0.15f * DifficultyScript.stageTargetSeconds(d),
            slam = WARLORD_SLAM * shield, pound = WARLORD_POUND * shield,
            rallyEvery = rallyEvery, rallyCount = rallyCount, rallyHp = rallyHp,
        )
    }

    private fun bossStage(level: Int, d: Float, rng: Rng, index: Int, recent: ArrayDeque<String>): StageBlueprint {
        val lay = layout(level, d, rng, recent)
        remember(recent, lay.names)
        val b = lay.b; val r = lay.r
        val seconds = DifficultyScript.stageTargetSeconds(d) * 1.8f
        val hp = calibratedHp(level, d, r, index, seconds)
        val travel = 24f
        val speed = travel / (seconds * 2.4f)
        val style = ((level / 10) - 1).mod(10)
        val boss = BossSpec(style, hp, speed, stompEvery = max(3.2f, 6f - 2f * d), summonEvery = max(4.5f, 9f - 3f * d),
            summonCount = max(3, (DifficultyScript.enemyPressure(d) * PowerCurve.throughput(level) * 1.5f).roundToInt()))
        val w = waves(level, d, r, b.props)
        return StageBlueprint(b.hoops, b.props, null, boss, w.copy(size = max(1, w.size / 2), interval = w.interval * 1.4f),
            bestLaneX = r.bestX, bestGain = r.bestGain, avgGain = r.avgGain)
    }

    private fun bonusStage(level: Int, d: Float, rng: Rng): StageBlueprint {
        val b = StageBuilder()
        val v = GateValues(0.2f, rng, level)
        val friendly = ChunkCatalog.all.filter { it.minD <= 0.35f && it.name !in setOf("toll_booth", "divider_trap", "crate_vault") }
        for (zt in floatArrayOf(Geo.ZONE_A_TOP, Geo.ZONE_B_TOP)) {
            b.mirror = rng.chance(0.5f)
            rng.pick(friendly).build(b, v, zt)
        }
        // strip any negatives for a pure reward level
        val hoops = b.hoops.filter { !it.kind.isNegative && it.kind != HoopKind.GRUMP_GATE }
        val props = b.props.filter { it.kind != PropKind.TURRET && it.kind != PropKind.SAW && it.kind != PropKind.SWEEPER }
        b.mirror = false
        val bb = StageBuilder()
        bb.wall(-5f, -23.2f, -2.9f, -27.2f); bb.wall(5f, -23.2f, 2.9f, -27.2f)
        val r = LaneGraph.analyze(hoops, props + bb.props)
        return StageBlueprint(hoops, props + bb.props, null, null, null, vaultSeconds = 20f,
            bestLaneX = r.bestX, bestGain = r.bestGain, avgGain = r.avgGain)
    }

    private fun remember(recent: ArrayDeque<String>, names: List<String>) {
        recent.addAll(names)
        while (recent.size > 4) recent.removeFirst()
    }

    /** Rounds HP to friendly numbers (e.g. 1,237 → 1,240; 18,420 → 18,400). */
    fun roundNice(v: Float): Int {
        val x = max(20f, v)
        val step = when { x < 200 -> 5f; x < 1000 -> 10f; x < 10000 -> 50f; x < 100000 -> 100f; else -> 1000f }
        return ((x / step).roundToInt() * step).toInt()
    }
}
