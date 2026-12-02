package com.ngstudio.crowdrush.sim

import com.ngstudio.crowdrush.levels.Balance
import com.ngstudio.crowdrush.levels.BossSpec
import com.ngstudio.crowdrush.levels.Geo
import com.ngstudio.crowdrush.levels.HoopKind
import com.ngstudio.crowdrush.levels.HoopSpec
import com.ngstudio.crowdrush.levels.LevelBlueprint
import com.ngstudio.crowdrush.levels.LevelKind
import com.ngstudio.crowdrush.levels.PropKind
import com.ngstudio.crowdrush.levels.PropSpec
import com.ngstudio.crowdrush.levels.Rng
import com.ngstudio.crowdrush.levels.StageBlueprint
import com.ngstudio.crowdrush.sim.ArenaEvents.Companion as E
import com.ngstudio.crowdrush.sim.UnitPool.Kinds as K
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

enum class Phase { INTRO, PLAY, CLEAR, ADVANCE, VICTORY, DEFEAT }

/** Runtime state of a hoop. */
class HoopRt(val spec: HoopSpec, val bit: Int) {
    var kind = spec.kind
    var x = spec.x
    var active = true
    var hp = spec.hp.toFloat()
    var remaining = spec.value.toFloat()   // toll capacity
    var counter = 0
    var megaFill = 0f
    var slotIndex = 0
    var slotTimer = 0f
    var burstCharge = 1f
    var flash = 0f
    var value = spec.value
    var shake = 0f
    val halfW get() = spec.halfW
    val z get() = spec.z

    /** Signed current value: >0 multiply, <0 divide (slot hoops). */
    fun slotValue(): Int = spec.slotValues?.get(slotIndex) ?: value
}

/** Runtime state of a stage prop. */
class PropRt(val spec: PropSpec) {
    var angle = 0f
    var sawX = spec.x
    var timer = 0f
    var hp = spec.hp.toFloat()
    var alive = true
    var flash = 0f
    // turret projectile
    var shotActive = false
    var shotT = 0f
    var shotFromX = 0f; var shotFromZ = 0f
    var shotToX = 0f; var shotToZ = 0f
}

class BossRt(val spec: BossSpec) {
    var x = 0f
    var z = Geo.FORT_Z + 2f
    var hp = spec.hp.toFloat()
    val maxHp = spec.hp.toFloat()
    var stompTimer = spec.stompEvery
    var summonTimer = spec.summonEvery * 0.6f
    var windup = 0f
    var invuln = 0f
    var shieldsUsed = 0
    var flash = 0f
    var walk = 0f
    var alive = true
    var deathTime = 0f
    val radius = 1.55f
}

/**
 * The fixed-step game simulation for one level. Pure Kotlin, no Android dependencies, so it also runs
 * headless in unit tests (bots) at many times real-time.
 *
 * Coordinates are stage-local (see [Geo]); the renderer offsets them by the active stage origin.
 */
class Arena(val bp: LevelBlueprint, val loadout: Loadout, seed: Long = bp.number.toLong()) {
    val jellies = UnitPool(MAX_JELLIES)
    val grumps = UnitPool(MAX_GRUMPS)
    val events = ArenaEvents(2048)
    private val rng = Rng(seed * 31 + 7)
    private val gridJ = SpatialGrid(0.8f, -5.6f, 5.6f, -34f, 3f, MAX_JELLIES)
    private val gridG = SpatialGrid(0.8f, -5.6f, 5.6f, -34f, 3f, MAX_GRUMPS)

    // ---------------------------------------------------------------- public state
    var phase = Phase.INTRO; private set
    var phaseTime = 0f; private set
    var totalTime = 0f; private set
    var stageIndex = 0; private set
    lateinit var stage: StageBlueprint; private set
    var hoops: Array<HoopRt> = emptyArray(); private set
    var props: Array<PropRt> = emptyArray(); private set

    var blasterX = 0f; private set
    var blasterRecoil = 0f; private set
    var shield = loadout.shield.toFloat(); private set
    val shieldMax = loadout.shield.toFloat()
    var minShieldFrac = 1f; private set

    var fortHp = 0f; private set
    var fortMax = 1f; private set
    var fortX = 0f; private set
    var fortAlive = false; private set
    var fortFlash = 0f; private set
    var fortCrack = 0; private set
    var fortDownTime = 0f; private set

    var boss: BossRt? = null; private set

    // ---- enemy Warlord (see WarlordSpec); mirrored here for the HUD and the renderer
    /** True while the stage's Warlord is on the field. */
    var warlordAlive = false; private set
    var warlordX = 0f; private set
    var warlordZ = 0f; private set
    var warlordHp = 0f; private set
    var warlordMax = 1f; private set
    var warlordsDefeated = 0; private set
    private var warlordSpawned = false
    private var warlordTimer = 0f
    private var rallyTimer = 0f
    private var warlordSlammed = false
    private var warlordHpLeft = 0f
    /** The Warlord's banner shields the fort while he lives ([WARLORD_FORT_MUL]). */
    private val fortDamageMul get() = if (warlordAlive) WARLORD_FORT_MUL else 1f
    var vaultTime = 0f; private set
    var vaultCoins = 0f; private set
    val isVault get() = stage.vaultSeconds > 0f

    var charge = 0f; private set
    val chargeNeeded = loadout.heroCharge
    var heroReady = false; private set
    var fever = 0f; private set
    var feverTime = 0f; private set
    val feverActive get() = feverTime > 0f
    var revived = false; private set

    // ---------------------------------------------------------------- input (written by UI thread)
    @Volatile var firing = false
    private val dxLock = Any()
    private var pendingDx = 0f
    @Volatile var heroRequested = false

    fun addDrag(dx: Float) { synchronized(dxLock) { pendingDx += dx } }
    private fun takeDrag(): Float = synchronized(dxLock) { val d = pendingDx; pendingDx = 0f; d }

    // ---------------------------------------------------------------- stats
    var jelliesFired = 0; private set
    var jellyPops = 0; private set
    var grumpPops = 0; private set
    var hoopPasses = 0; private set
    var bossesDefeated = 0; private set
    var fortsDestroyed = 0; private set
    var damageDealt = 0f; private set
    var maxArmy = 0; private set
    var bumperHits = 0; private set
    var heroesLaunched = 0; private set
    var leftoverJellies = 0; private set

    private var fireAccum = 0f
    private var waveTimer = 0f
    private var pendingGrumps = 0
    private var pendingBrutes = 0
    private var spawnTimer = 0f
    private var burstQueue = 0
    private var burstX = 0f
    private var burstZ = 0f
    private var megaQueue = 0
    private var megaX = 0f
    private var megaZ = 0f
    private var shieldAlarm = 0f
    private var popBudget = 0
    private var shotCount = 0

    // ---------------------------------------------------------------- cannon & power-ups
    val cannon: CannonType get() = loadout.cannon
    private val powerLock = Any()
    private var pendingPower = -1
    private val powerCd = FloatArray(PowerUp.entries.size)
    /** How many of each power were used this level (the UI spends stock when queueing). */
    val powersUsed = IntArray(PowerUp.entries.size)
    var frenzyTime = 0f; private set
    var freezeAllTime = 0f; private set
    /** Per-missile timer: counts down to launch, then on through −STRIKE_FLIGHT to impact. [STRIKE_IDLE] = no missile. */
    private val strikeTimer = FloatArray(4) { STRIKE_IDLE }
    private val strikeX = FloatArray(4)
    private val strikeZ = FloatArray(4)

    val army: Int
        get() {
            var s = 0f
            val p = loadout.jellyPower
            for (i in 0 until jellies.n) s += jellies.hp[i] / p
            return s.toInt()
        }

    init { loadStage(0) }

    private fun loadStage(i: Int) {
        stageIndex = i
        stage = bp.stages[i]
        hoops = Array(stage.hoops.size) { HoopRt(stage.hoops[it], 1 shl min(it, 30)) }
        props = Array(stage.props.size) { PropRt(stage.props[it]) }
        jellies.clear(); grumps.clear()
        val f = stage.fort
        fortAlive = f != null
        fortHp = f?.hp?.toFloat() ?: 0f
        fortMax = max(1f, fortHp)
        fortX = f?.x ?: 0f
        fortCrack = 0
        fortDownTime = 0f
        boss = stage.boss?.let { BossRt(it) }
        val wl = stage.warlord
        warlordAlive = false; warlordSpawned = false; warlordSlammed = false
        warlordTimer = wl?.appearAt ?: 0f
        warlordHpLeft = wl?.hp?.toFloat() ?: 0f
        warlordHp = 0f; warlordMax = max(1f, warlordHpLeft)
        vaultTime = stage.vaultSeconds
        strikeTimer.fill(STRIKE_IDLE)
        freezeAllTime = 0f
        waveTimer = stage.waves?.firstDelay ?: 0f
        pendingGrumps = 0; pendingBrutes = 0
        blasterX = blasterX.coerceIn(-RAIL, RAIL)
        phase = Phase.INTRO
        phaseTime = 0f
        // starting squad
        val squad = loadout.startSquad
        for (k in 0 until min(squad, 200)) {
            val a = rng.range(0f, (2 * PI).toFloat()); val r = rng.range(0f, 1.6f)
            jellies.add(blasterX + cos(a) * r * 0.8f, -1.8f - abs(sin(a)) * r, loadout.jellyPower, K.JELLY, ph = rng.range(0f, 6.28f))
        }
        events.emit(E.STAGE_START, 0f, 0f, i.toFloat())
    }

    // ================================================================= tick
    fun tick(dt: Float) {
        totalTime += dt
        phaseTime += dt
        popBudget = 24
        val dx = takeDrag()
        if (phase == Phase.PLAY || phase == Phase.INTRO) blasterX = (blasterX + dx).coerceIn(-RAIL, RAIL)
        blasterRecoil = max(0f, blasterRecoil - dt * 6f)
        fortFlash = max(0f, fortFlash - dt * 5f)

        when (phase) {
            Phase.INTRO -> {
                stepWorld(dt, playing = false)
                if (phaseTime >= INTRO_TIME) setPhase(Phase.PLAY)
            }
            Phase.PLAY -> {
                stageTimeUpdate(dt)
                updatePowers(dt)
                fire(dt)
                stepWorld(dt, playing = true)
                checkOutcome()
            }
            Phase.CLEAR -> {
                stepWorld(dt, playing = false)
                // pop the leftover grumps, convert jellies to coins
                if (phaseTime > 0.25f) popAllGrumps()
                if (phaseTime >= CLEAR_TIME) {
                    if (stageIndex >= bp.stages.size - 1) finishVictory() else setPhase(Phase.ADVANCE)
                }
            }
            Phase.ADVANCE -> {
                if (phaseTime < 0.05f) {
                    leftoverJellies += jellies.n
                    jellies.clear(); grumps.clear()
                }
                if (phaseTime >= ADVANCE_TIME) {
                    // breather between stages: clearing a stage patches up 30% of the shield
                    shield = min(shieldMax, shield + shieldMax * STAGE_SHIELD_REFILL)
                    loadStage(stageIndex + 1)
                }
            }
            Phase.VICTORY, Phase.DEFEAT -> stepWorld(dt, playing = false)
        }
    }

    private fun setPhase(p: Phase) { phase = p; phaseTime = 0f; if (p == Phase.ADVANCE) events.emit(E.ADVANCE) }

    private fun stageTimeUpdate(dt: Float) {
        if (fever > 0f && feverTime <= 0f) fever = max(0f, fever - dt * 0.01f)
        if (feverTime > 0f) {
            feverTime -= dt
            if (feverTime <= 0f) { feverTime = 0f; events.emit(E.FEVER_END) }
        }
        if (isVault) {
            vaultTime -= dt
        }
    }

    private fun fire(dt: Float) {
        if (heroRequested) {
            heroRequested = false
            if (heroReady) launchHero()
        }
        if (!firing) return
        val c = cannon
        val rate = loadout.fireRate * c.rateMul * (if (feverActive) 1.6f else 1f) * (if (frenzyTime > 0f) 2f else 1f)
        fireAccum += rate * dt
        while (fireAccum >= 1f) {
            fireAccum -= 1f
            shotCount++
            val hp = loadout.jellyPower * c.powerMul * (if (feverActive) 1.5f else 1f)
            val giant = c.giantEvery > 0 && shotCount % c.giantEvery == 0
            if (giant) {
                val i = jellies.add(blasterX, -1.3f, hp * c.giantPower, K.BIG, ph = rng.range(0f, 6.28f))
                if (i >= 0) { jellies.vx[i] = rng.range(-0.4f, 0.4f); jellies.flash[i] = 1f; tagShot(i) }
                events.emit(E.GIANT_FIRE, blasterX, -1f)
            } else {
                val n = c.shots
                for (s in 0 until n) {
                    val lane = s - (n - 1) * 0.5f
                    val off = lane * (if (n >= 4) 0.42f else 0.5f)
                    val i = jellies.add(blasterX + off + rng.range(-0.15f, 0.15f), -1.2f - abs(lane) * 0.05f, hp, K.JELLY, ph = rng.range(0f, 6.28f))
                    if (i >= 0) {
                        jellies.vx[i] = rng.range(-c.spread, c.spread) + (if (c == CannonType.SPREAD) lane * 2.5f else 0f)
                        tagShot(i)
                    }
                }
            }
            jelliesFired += if (giant) 1 else c.shots
            blasterRecoil = 1f
            events.emit(E.FIRE, blasterX, -1f, c.shots.toFloat())
            if (!heroReady) {
                // charge per second is the same for every cannon
                charge += 1f / c.rateMul
                if (charge >= chargeNeeded) { heroReady = true; charge = chargeNeeded; events.emit(E.HERO_READY, blasterX, -1f) }
            }
        }
    }

    private fun tagShot(i: Int) {
        if (feverActive) jellies.flags[i] = jellies.flags[i] or UnitPool.FLAG_RAINBOW
        if (cannon == CannonType.PLASMA) jellies.flags[i] = jellies.flags[i] or UnitPool.FLAG_PLASMA
    }

    fun requestHero() { heroRequested = true }

    private fun launchHero() {
        heroReady = false
        charge = 0f
        heroesLaunched++
        val h = loadout.hero
        val hp = h.baseHp * loadout.heroPower * loadout.jellyPower
        val i = jellies.add(blasterX, -1.2f, hp, K.HERO, h.ordinal, ph = 0f)
        if (i >= 0) jellies.flash[i] = 1f
        events.emit(E.HERO_LAUNCH, blasterX, -1.2f, h.ordinal.toFloat())
    }

    // ================================================================= power-ups
    /** Seconds left before [p] can be used again. */
    fun powerCooldown(p: PowerUp): Float = powerCd[p.ordinal]

    /**
     * Called from the UI thread. Returns true when the power was accepted (the caller then spends one from stock).
     * The effect itself runs on the next simulation tick.
     */
    fun tryQueuePower(p: PowerUp): Boolean {
        synchronized(powerLock) {
            if (phase != Phase.PLAY || powerCd[p.ordinal] > 0f || pendingPower >= 0) return false
            pendingPower = p.ordinal
            powerCd[p.ordinal] = POWER_COOLDOWN
            return true
        }
    }

    private fun updatePowers(dt: Float) {
        for (k in powerCd.indices) powerCd[k] = max(0f, powerCd[k] - dt)
        val req = synchronized(powerLock) { val r = pendingPower; pendingPower = -1; r }
        if (req >= 0) {
            powersUsed[req]++
            when (PowerUp.entries[req]) {
                PowerUp.FRENZY -> { frenzyTime = FRENZY_SECONDS; events.emit(E.FRENZY, blasterX, -1f, 1f) }
                PowerUp.AIRSTRIKE -> { for (m in strikeTimer.indices) strikeTimer[m] = 0.15f + m * 0.32f }
                PowerUp.FREEZE -> {
                    freezeAllTime = FREEZE_SECONDS
                    for (i in 0 until grumps.n) grumps.frozen[i] = FREEZE_SECONDS
                    events.emit(E.FREEZE_ALL, 0f, -12f)
                }
                PowerUp.REPAIR -> {
                    shield = min(shieldMax, shield + shieldMax * 0.4f)
                    events.emit(E.REPAIR, blasterX, -0.5f)
                }
            }
        }
        if (frenzyTime > 0f) { frenzyTime -= dt; if (frenzyTime <= 0f) { frenzyTime = 0f; events.emit(E.FRENZY, blasterX, -1f, 0f) } }
        if (freezeAllTime > 0f) freezeAllTime -= dt
        for (m in strikeTimer.indices) {
            if (strikeTimer[m] <= STRIKE_IDLE) continue
            val before = strikeTimer[m]
            strikeTimer[m] -= dt
            // pick the target as the missile is launched, then land it STRIKE_FLIGHT seconds later
            if (before > 0f && strikeTimer[m] <= 0f) {
                pickStrikeTarget(tmp2)
                strikeX[m] = tmp2[0]; strikeZ[m] = tmp2[1]
                events.emit(E.STRIKE_INCOMING, strikeX[m], strikeZ[m])
            }
            if (strikeTimer[m] <= -STRIKE_FLIGHT) {
                strikeTimer[m] = STRIKE_IDLE
                strikeHit(strikeX[m], strikeZ[m])
            }
        }
    }

    private val tmp2 = FloatArray(2)

    /** Densest enemy cluster, or the fort/boss when the track is clear. */
    private fun pickStrikeTarget(out: FloatArray) {
        val g = grumps
        var best = -1; var bestCount = 0
        val step = max(1, g.n / 40)
        var i = 0
        while (i < g.n) {
            if (g.hp[i] > 0f) {
                var c = 0
                for (j in 0 until g.n) {
                    val dx = g.x[i] - g.x[j]; val dz = g.z[i] - g.z[j]
                    if (dx * dx + dz * dz < 6.25f) c++
                }
                // prefer clusters that are closer to the cannon
                val score = c + (if (g.z[i] > -10f) 3 else 0)
                if (score > bestCount) { bestCount = score; best = i }
            }
            i += step
        }
        if (best >= 0) { out[0] = g.x[best]; out[1] = g.z[best] - 0.6f; return }
        val b = boss
        if (b != null && b.alive) { out[0] = b.x; out[1] = b.z; return }
        out[0] = fortX + rng.range(-1.2f, 1.2f); out[1] = Geo.FORT_Z + 1.4f
    }

    private fun strikeHit(x: Float, z: Float) {
        val w = stage.waves
        val budget = 20f + (w?.size ?: 8) * (w?.grumpHp ?: 1f) * 0.9f
        explodeAt(x, z, 2.6f, killJellies = false, budget = budget)
        if (fortAlive && abs(x - fortX) < 3.2f && z < Geo.FORT_Z + 4f) {
            val d = fortMax * 0.05f
            fortHp -= d; damageDealt += d; fortFlash = 1f
            events.emit(E.FORT_HIT, x, Geo.FORT_Z + 1.2f, d)
            checkFortState()
        }
        val b = boss
        if (b != null && b.alive && b.invuln <= 0f) {
            val dx = b.x - x; val dz = b.z - z
            if (dx * dx + dz * dz < 4.5f * 4.5f) {
                val d = b.maxHp * 0.035f
                b.hp -= d; b.flash = 1f; damageDealt += d
                if (b.hp <= 0f) { b.hp = 0f; b.alive = false; bossesDefeated++; events.emit(E.BOSS_DOWN, b.x, b.z) }
            }
        }
        events.emit(E.STRIKE_HIT, x, z)
    }

    // ================================================================= world step
    private fun stepWorld(dt: Float, playing: Boolean) {
        updateHoops(dt)
        updateProps(dt, playing)
        if (playing) spawnEnemies(dt)
        updateBoss(dt, playing)
        moveJellies(dt)
        moveGrumps(dt, playing)
        gridJ.rebuild(jellies)
        separate(jellies, gridJ, 0.44f, dt)
        combat()
        updateWarlord(dt, playing)
        flushSpawnQueues()
        jellies.compact()
        grumps.compact()
        gridG.rebuild(grumps)
        separate(grumps, gridG, 0.5f, dt)
        val a = jellies.n
        if (a > maxArmy) maxArmy = a
    }

    private fun updateHoops(dt: Float) {
        for (h in hoops) {
            h.flash = max(0f, h.flash - dt * 4f)
            h.shake = max(0f, h.shake - dt * 3f)
            if (h.spec.moveAmp > 0f) h.x = h.spec.x + h.spec.moveAmp * sin(totalTime * h.spec.moveSpeed + h.spec.movePhase)
            if (h.kind == HoopKind.SLOT) {
                h.slotTimer += dt
                if (h.slotTimer >= 0.85f) { h.slotTimer = 0f; h.slotIndex = (h.slotIndex + 1) % (h.spec.slotValues?.size ?: 1) }
            }
            if (h.kind == HoopKind.BURST && h.burstCharge < 1f) h.burstCharge = min(1f, h.burstCharge + dt / 2.2f)
            // keep moving hoops inside the track
            h.x = h.x.coerceIn(-Geo.TRACK_HALF + h.halfW * 0.6f, Geo.TRACK_HALF - h.halfW * 0.6f)
        }
    }

    private fun updateProps(dt: Float, playing: Boolean) {
        for (p in props) {
            if (!p.alive) continue
            p.flash = max(0f, p.flash - dt * 4f)
            val s = p.spec
            when (s.kind) {
                PropKind.SWEEPER -> p.angle += s.power * dt
                PropKind.SAW -> {
                    val mid = (s.x + s.x2) * 0.5f; val half = abs(s.x2 - s.x) * 0.5f
                    p.sawX = mid + half * sin(totalTime * s.power / max(0.5f, half))
                    p.angle += dt * 12f
                }
                PropKind.FAN -> p.angle += dt * 14f
                PropKind.TURRET -> if (playing) {
                    p.timer += dt
                    if (!p.shotActive && p.timer >= s.power && jellies.n > 0) {
                        p.timer = 0f
                        val t = rng.int(jellies.n)
                        p.shotActive = true; p.shotT = 0f
                        p.shotFromX = s.x; p.shotFromZ = s.z
                        p.shotToX = jellies.x[t]; p.shotToZ = jellies.z[t] - 1.2f
                        events.emit(E.TURRET_FIRE, s.x, s.z)
                    }
                    if (p.shotActive) {
                        p.shotT += dt / 0.75f
                        if (p.shotT >= 1f) {
                            p.shotActive = false
                            explodeAt(p.shotToX, p.shotToZ, 0.95f, killJellies = true)
                            events.emit(E.TURRET_BLAST, p.shotToX, p.shotToZ)
                        }
                    }
                }
                else -> {}
            }
        }
    }

    private fun spawnEnemies(dt: Float) {
        val wl = stage.warlord
        if (wl != null && !warlordSpawned && fortAlive) {
            warlordTimer -= dt
            if (warlordTimer <= 0f) {
                val z0 = Geo.FORT_Z + 2.4f
                val i = grumps.add(fortX, z0, warlordHpLeft, K.WARLORD, ph = 0f)
                if (i >= 0) {
                    grumps.maxHp[i] = wl.hp.toFloat()
                    warlordSpawned = true; warlordAlive = true
                    warlordX = fortX; warlordZ = z0; warlordHp = warlordHpLeft; warlordMax = wl.hp.toFloat()
                    rallyTimer = wl.rallyEvery * 0.6f
                    events.emit(E.WARLORD_SPAWN, fortX, z0)
                }
            }
        }
        val w = stage.waves ?: return
        val guardPause = bp.tutorialGuard && shield < shieldMax * 0.4f
        // while the Warlord marches his rallied escort replaces the normal waves (see updateWarlord)
        if (!guardPause && !warlordAlive && (fortAlive || boss?.alive == true)) {
            waveTimer -= dt
            if (waveTimer <= 0f) {
                waveTimer = w.interval
                pendingGrumps += w.size
                if (w.bruteChance > 0f && rng.chance(w.bruteChance)) pendingBrutes++
                events.emit(E.WAVE, fortX, Geo.FORT_Z)
            }
        }
        if (pendingGrumps > 0 || pendingBrutes > 0) {
            spawnTimer -= dt
            val sx: Float; val sz: Float
            val b = boss
            if (b != null && b.alive) { sx = b.x; sz = b.z + 1.8f } else { sx = fortX; sz = Geo.FORT_Z + 2.2f }
            while (spawnTimer <= 0f && (pendingGrumps > 0 || pendingBrutes > 0)) {
                spawnTimer += 1f / 30f
                if (pendingBrutes > 0) {
                    pendingBrutes--
                    val i = grumps.add(sx + rng.range(-0.6f, 0.6f), sz, w.bruteHp.toFloat(), K.BRUTE, ph = rng.range(0f, 6.28f))
                    if (i >= 0) events.emit(E.BRUTE_SPAWN, grumps.x[i], grumps.z[i])
                } else {
                    pendingGrumps--
                    val kind = if (w.grumpHp > 1.5f) K.ARMORED else K.GRUMP
                    val gi = grumps.add(sx + rng.range(-w.spread, w.spread), sz + rng.range(-0.3f, 0.3f), w.grumpHp, kind, ph = rng.range(0f, 6.28f))
                    if (gi >= 0 && freezeAllTime > 0f) grumps.frozen[gi] = freezeAllTime
                }
            }
        }
    }

    private fun updateBoss(dt: Float, playing: Boolean) {
        val b = boss ?: return
        b.flash = max(0f, b.flash - dt * 5f)
        if (!b.alive) { b.deathTime += dt; return }
        if (!playing) return
        b.invuln = max(0f, b.invuln - dt)
        if (freezeAllTime > 0f) return
        if (b.windup > 0f) {
            b.windup -= dt
            if (b.windup <= 0f) {
                // stomp!
                var killed = 0
                for (i in 0 until jellies.n) {
                    val dx = jellies.x[i] - b.x; val dz = jellies.z[i] - b.z
                    if (dx * dx + dz * dz < 2.8f * 2.8f && jellies.kind[i].toInt() != K.HERO) { jellies.hp[i] = 0f; killed++ }
                }
                jellyPops += killed
                events.emit(E.BOSS_STOMP, b.x, b.z, killed.toFloat())
            }
            return
        }
        val reachZ = -3.2f
        if (b.z < reachZ) {
            b.z += b.spec.speed * dt
            b.walk += dt * 3.2f
        } else {
            damageShield(6f * dt * (1f + bp.difficulty), b.x, b.z, quiet = true)
        }
        // drift toward the blaster lane slowly
        b.x += ((blasterX * 0.5f) - b.x) * dt * 0.15f
        b.stompTimer -= dt
        if (b.stompTimer <= 0f) { b.stompTimer = b.spec.stompEvery; b.windup = 0.8f; events.emit(E.BOSS_ROAR, b.x, b.z) }
        b.summonTimer -= dt
        if (b.summonTimer <= 0f) {
            b.summonTimer = b.spec.summonEvery
            pendingGrumps += b.spec.summonCount
        }
    }

    // ---------------------------------------------------------------- jellies
    private fun moveJellies(dt: Float) {
        val p = jellies
        val speedBase = Balance.JELLY_SPEED
        val b = boss
        for (i in 0 until p.n) {
            if (p.hp[i] <= 0f) continue
            p.age[i] += dt
            p.flash[i] = max(0f, p.flash[i] - dt * 4f)
            p.pz[i] = p.z[i]
            val k = p.kind[i].toInt()
            if (p.pipe[i] >= 0) {
                val pr = props[p.pipe[i].toInt()].spec
                val len = pipeLength(pr)
                p.pipeT[i] += dt * 11f / len
                if (p.pipeT[i] >= 1f) {
                    p.pipe[i] = -1
                    p.x[i] = pr.x2 + rng.range(-0.2f, 0.2f)
                    p.z[i] = pr.z2 - 0.2f
                    p.pz[i] = p.z[i]
                    p.vx[i] = 0f
                }
                continue
            }
            var speed = if (k == K.HERO) 4.2f else speedBase * cannon.speedMul
            if (k == K.BIG) speed *= 0.9f
            // zone effects
            for (pi in props.indices) {
                val pr = props[pi]
                if (!pr.alive) continue
                val s = pr.spec
                when (s.kind) {
                    PropKind.GOO -> if (abs(p.x[i] - s.x) < s.r && abs(p.z[i] - s.z) < s.r2) speed *= 0.45f
                    PropKind.FAN -> if (abs(p.x[i] - s.x) < s.r && abs(p.z[i] - s.z) < s.r2) p.vx[i] += s.power * dt
                    PropKind.CONVEYOR -> if (abs(p.x[i] - s.x) < s.r && abs(p.z[i] - s.z) < s.r2) p.x[i] += s.power * dt
                    PropKind.PIPE -> if (k != K.HERO) {
                        val dx = p.x[i] - s.x; val dz = p.z[i] - s.z
                        if (dx * dx + dz * dz < 0.72f * 0.72f) { p.pipe[i] = pi.toByte(); p.pipeT[i] = 0f }
                    }
                    else -> {}
                }
            }
            if (p.pipe[i] >= 0) continue
            // steering toward the target near the end of the stage
            val tz = Geo.FORT_Z
            if (p.z[i] < tz + 9f) {
                val targetX = if (b != null && b.alive) b.x else fortX
                p.vx[i] += (targetX - p.x[i]) * 2.2f * dt
            } else if (b != null && b.alive && p.z[i] < b.z + 6f) {
                p.vx[i] += (b.x - p.x[i]) * 1.5f * dt
            }
            // magnet hero aura
            p.vx[i] *= (1f - min(1f, 3.2f * dt))
            p.x[i] += p.vx[i] * dt
            p.z[i] -= speed * dt
            collideStatic(p, i, 0.21f + (if (k == K.HERO) 0.35f else if (k == K.BIG) 0.15f else 0f), isJelly = true)
            p.x[i] = p.x[i].coerceIn(-Geo.TRACK_HALF + 0.25f, Geo.TRACK_HALF - 0.25f)
            hoopCrossing(i)
            // reaching the target
            if (fortAlive && p.z[i] <= Geo.FORT_Z + 1.7f && abs(p.x[i] - fortX) < 2.7f) {
                hitFort(i)
            } else if (isVault && p.z[i] <= Geo.FORT_Z + 1.5f) {
                vaultCoins += p.hp[i] / loadout.jellyPower
                p.hp[i] = 0f
                events.emit(E.VAULT_COIN, p.x[i], p.z[i])
            } else if (b != null && b.alive) {
                val dx = p.x[i] - b.x; val dz = p.z[i] - b.z
                if (dx * dx + dz * dz < (b.radius + 0.25f) * (b.radius + 0.25f)) hitBoss(i, b)
            }
            if (p.z[i] < Geo.FORT_Z - 2f) p.hp[i] = 0f
        }
        // hero auras
        for (i in 0 until p.n) {
            if (p.kind[i].toInt() != K.HERO || p.hp[i] <= 0f) continue
            when (HeroType.entries[p.sub[i].toInt()]) {
                HeroType.MAGS -> for (j in 0 until p.n) {
                    if (j == i || p.kind[j].toInt() == K.HERO) continue
                    val dx = p.x[i] - p.x[j]; val dz = p.z[i] - p.z[j]
                    if (dx * dx + dz * dz < 2.6f * 2.6f) {
                        p.vx[j] += dx * 1.5f * dt
                        if (p.flags[j] and UnitPool.FLAG_BUFFED == 0) { p.flags[j] = p.flags[j] or UnitPool.FLAG_BUFFED; p.hp[j] += loadout.jellyPower * 0.5f * loadout.heroPower }
                    }
                }
                HeroType.BRRR -> for (j in 0 until grumps.n) {
                    val dx = p.x[i] - grumps.x[j]; val dz = p.z[i] - grumps.z[j]
                    if (dx * dx + dz * dz < 3f * 3f && grumps.frozen[j] <= 0f) { grumps.frozen[j] = 2f * loadout.heroPower; events.emit(E.FREEZE, grumps.x[j], grumps.z[j]) }
                }
                HeroType.VOLT -> {
                    // pipeT is unused for heroes (they never enter pipes): reuse it as the zap timer
                    p.pipeT[i] -= dt
                    if (p.pipeT[i] <= 0f) {
                        p.pipeT[i] = 0.5f
                        zapNearest(p.x[i], p.z[i], 4.8f, 4, 7f * loadout.heroPower * loadout.jellyPower)
                    }
                }
                HeroType.BLAZE -> {
                    val burn = 14f * loadout.heroPower * loadout.jellyPower * dt
                    var touched = false
                    for (j in 0 until grumps.n) {
                        if (grumps.hp[j] <= 0f) continue
                        val dz = p.z[i] - grumps.z[j]; val dx = grumps.x[j] - p.x[i]
                        // cone in front of the hero (enemies have smaller z = further ahead)
                        if (dz in 0f..3.4f && abs(dx) < 0.5f + dz * 0.45f) {
                            grumps.hp[j] -= burn
                            grumps.flash[j] = 0.5f
                            touched = true
                            if (grumps.hp[j] <= 0f) { grumps.hp[j] = 0f; grumpPop(j) }
                        }
                    }
                    p.pipeT[i] -= dt
                    if (p.pipeT[i] <= 0f) { p.pipeT[i] = if (touched) 0.05f else 0.12f; events.emit(E.FLAME, p.x[i], p.z[i] - 0.8f, if (touched) 1f else 0f) }
                }
                else -> {}
            }
        }
    }

    private fun zapNearest(x: Float, z: Float, range: Float, count: Int, dmg: Float) {
        val g = grumps
        val r2 = range * range
        for (c in 0 until count) {
            var best = -1; var bd = r2
            for (j in 0 until g.n) {
                if (g.hp[j] <= 0f || (g.flags[j] and ZAPPED) != 0) continue
                val dx = g.x[j] - x; val dz = g.z[j] - z
                val d2 = dx * dx + dz * dz
                if (d2 < bd) { bd = d2; best = j }
            }
            if (best < 0) {
                // nothing in range: the bolt hits the fort / boss when close enough
                val b = boss
                if (c == 0 && b != null && b.alive && b.invuln <= 0f && (b.x - x) * (b.x - x) + (b.z - z) * (b.z - z) < r2 * 1.6f) {
                    b.hp -= dmg * 2f; b.flash = 1f; damageDealt += dmg * 2f
                    events.emit(E.ZAP, b.x, b.z, x)
                    if (b.hp <= 0f) { b.hp = 0f; b.alive = false; bossesDefeated++; events.emit(E.BOSS_DOWN, b.x, b.z) }
                } else if (c == 0 && fortAlive && z < Geo.FORT_Z + range) {
                    fortHp -= dmg * 2f * fortDamageMul; damageDealt += dmg * 2f * fortDamageMul; fortFlash = 1f
                    events.emit(E.ZAP, fortX, Geo.FORT_Z + 1f, x)
                    events.emit(E.FORT_HIT, fortX, Geo.FORT_Z + 1.2f, dmg * 2f)
                    checkFortState()
                }
                break
            }
            g.flags[best] = g.flags[best] or ZAPPED
            g.hp[best] -= dmg
            g.flash[best] = 1f
            events.emit(E.ZAP, g.x[best], g.z[best], x)
            if (g.hp[best] <= 0f) { g.hp[best] = 0f; grumpPop(best) }
        }
        for (j in 0 until g.n) g.flags[j] = g.flags[j] and ZAPPED.inv()
    }

    private fun pipeLength(s: PropSpec): Float {
        val dx = s.x2 - s.x; val dz = s.z2 - s.z
        return sqrt(dx * dx + dz * dz) + 3f
    }

    private fun hoopCrossing(i: Int) {
        val p = jellies
        val k = p.kind[i].toInt()
        for (h in hoops) {
            if (!h.active) continue
            if ((p.gates[i] and h.bit) != 0) continue
            if (!(p.pz[i] > h.z && p.z[i] <= h.z)) continue
            if (abs(p.x[i] - h.x) > h.halfW) continue
            p.gates[i] = p.gates[i] or h.bit
            h.flash = 1f
            when (h.kind) {
                HoopKind.MULTIPLY -> multiply(i, h.value, h)
                HoopKind.SLOT -> {
                    val v = h.slotValue()
                    if (v > 0) multiply(i, v, h) else divide(i, -v, h)
                }
                HoopKind.DIVIDE -> divide(i, h.value, h)
                HoopKind.TOLL -> {
                    if (h.remaining > 0f && k != K.HERO) {
                        val w = p.hp[i] / loadout.jellyPower
                        h.remaining -= w
                        p.hp[i] = 0f
                        jellyPop(i)
                        events.emit(E.TOLL, h.x, h.z, max(0f, h.remaining))
                        if (h.remaining <= 0f) { h.active = false; events.emit(E.GATE_UNLOCK, h.x, h.z) }
                    }
                }
                HoopKind.BURST -> {
                    if (h.burstCharge >= 1f) {
                        h.burstCharge = 0f
                        burstQueue += h.value
                        burstX = h.x; burstZ = h.z - 0.3f
                        events.emit(E.BURST, h.x, h.z, h.value.toFloat())
                    }
                }
                HoopKind.LOCKED -> {
                    if (k != K.HERO) {
                        h.hp -= p.hp[i]
                        p.hp[i] = 0f
                        h.shake = 1f
                        events.emit(E.CRATE_HIT, h.x, h.z)
                        if (h.hp <= 0f) { h.kind = HoopKind.MULTIPLY; h.value = h.spec.value; events.emit(E.GATE_UNLOCK, h.x, h.z) }
                    } else { h.hp = 0f; h.kind = HoopKind.MULTIPLY; h.value = h.spec.value; events.emit(E.GATE_UNLOCK, h.x, h.z) }
                }
                HoopKind.MEGA -> if (k == K.JELLY) {
                    h.megaFill += p.hp[i] / loadout.jellyPower
                    p.hp[i] = 0f
                    while (h.megaFill >= 10f) {
                        h.megaFill -= 10f
                        megaQueue++
                        megaX = h.x; megaZ = h.z - 0.4f
                    }
                }
                HoopKind.GRUMP_GATE -> {
                    if (k != K.HERO) {
                        h.hp -= p.hp[i]
                        p.hp[i] = 0f
                        h.shake = 1f
                    } else h.hp -= 30f * loadout.heroPower
                    if (h.hp <= 0f) { h.active = false; events.emit(E.GRUMP_GATE_BREAK, h.x, h.z) }
                }
            }
            if (p.hp[i] <= 0f) return
        }
    }

    private fun multiply(i: Int, n: Int, h: HoopRt) {
        val p = jellies
        hoopPasses++
        addFever(0.0022f)
        events.emit(E.HOOP_PASS, h.x, h.z, n.toFloat())
        val k = p.kind[i].toInt()
        if (k == K.HERO) {
            val sub = HeroType.entries[p.sub[i].toInt()]
            if (sub == HeroType.TITAN) {
                // the colossus doesn't split, it grows
                p.hp[i] *= (1f + (n - 1) * 0.6f)
                p.flash[i] = 1f
                events.emit(E.TITAN_GROW, p.x[i], p.z[i], p.hp[i] / p.maxHp[i])
                return
            }
            // every other hero multiplies like troops do: ×2 -> 2 heroes, ×3 -> 3 heroes, each at full strength
            val extra = n - 1
            val copies = min(extra, MAX_HEROES - countHeroes()).coerceAtLeast(0)
            for (c in 0 until copies) addClone(i, p.hp[i], K.HERO)
            // past the hero cap the missing copies arrive as troops instead; Twinzy (the splitter) always adds them
            val troopCopies = if (sub == HeroType.TWINZY) extra else extra - copies
            for (c in 0 until troopCopies * 3) addClone(i, loadout.jellyPower, K.JELLY)
            events.emit(E.MULTIPLY, p.x[i], p.z[i], n.toFloat())
            return
        }
        val extra = n - 1
        if (p.n + extra > SOFT_CAP) {
            // merge: keep the count exact by stacking hp into one bigger jelly
            p.hp[i] *= n.toFloat()
            p.maxHp[i] = p.hp[i]
            p.kind[i] = K.BIG.toByte()
            p.flash[i] = 1f
        } else {
            for (c in 0 until extra) addClone(i, p.hp[i], k)
        }
        events.emit(E.MULTIPLY, p.x[i], p.z[i], n.toFloat())
    }

    private fun divide(i: Int, n: Int, h: HoopRt) {
        val p = jellies
        events.emit(E.DIVIDE, h.x, h.z, n.toFloat())
        if (p.kind[i].toInt() == K.BIG) {
            p.hp[i] /= n.toFloat()
            if (p.hp[i] < loadout.jellyPower * 1.5f) p.kind[i] = K.JELLY.toByte()
            return
        }
        if (p.kind[i].toInt() == K.HERO) { p.hp[i] /= n.toFloat(); return }
        h.counter++
        if (h.counter % n != 0) { p.hp[i] = 0f; jellyPop(i) }
    }

    private fun countHeroes(): Int { var c = 0; for (j in 0 until jellies.n) if (jellies.kind[j].toInt() == K.HERO) c++; return c }

    private fun addClone(i: Int, hp: Float, k: Int) {
        val p = jellies
        val j = p.add(p.x[i] + rng.range(-0.45f, 0.45f), p.z[i] + rng.range(0.05f, 0.7f), hp, k, p.sub[i].toInt(), p.gates[i], rng.range(0f, 6.28f))
        if (j >= 0) {
            p.vx[j] = rng.range(-1.6f, 1.6f)
            p.flags[j] = p.flags[i]
            p.flash[j] = 0.6f
        }
    }

    private fun flushSpawnQueues() {
        var n = min(burstQueue, 12)
        while (n > 0) {
            val j = jellies.add(burstX + rng.range(-0.9f, 0.9f), burstZ - rng.range(0f, 0.6f), loadout.jellyPower, K.JELLY, ph = rng.range(0f, 6.28f))
            if (j >= 0) { jellies.vx[j] = rng.range(-2f, 2f); jellies.flash[j] = 0.8f; markUsedAbove(j, burstZ + 0.4f) }
            n--; burstQueue--
        }
        while (megaQueue > 0) {
            megaQueue--
            val hp = 10f * loadout.jellyPower * 1.35f
            val j = jellies.add(megaX, megaZ, hp, K.BIG, ph = rng.range(0f, 6.28f))
            if (j >= 0) { jellies.flash[j] = 1f; markUsedAbove(j, megaZ + 0.4f) }
            events.emit(E.MEGA, megaX, megaZ)
        }
    }

    /** Mark hoops at or behind [zLimit] as used so spawned jellies don't re-trigger them. */
    private fun markUsedAbove(j: Int, zLimit: Float) {
        for (h in hoops) if (h.z >= zLimit - 0.5f) jellies.gates[j] = jellies.gates[j] or h.bit
    }

    private fun hitFort(i: Int) {
        val p = jellies
        val dmg = p.hp[i]
        val k = p.kind[i].toInt()
        var total = dmg
        if (k == K.HERO && HeroType.entries[p.sub[i].toInt()] == HeroType.POPPER) {
            total += 35f * loadout.heroPower * loadout.jellyPower
            events.emit(E.HERO_EXPLODE, p.x[i], p.z[i])
        }
        total *= fortDamageMul
        fortHp -= total
        damageDealt += min(total, max(0f, fortHp + total))
        p.hp[i] = 0f
        fortFlash = 1f
        events.emit(E.FORT_HIT, p.x[i], Geo.FORT_Z + 1.2f, total)
        checkFortState()
    }

    private fun checkFortState() {
        val frac = fortHp / fortMax
        val crack = when { frac < 0.25f -> 3; frac < 0.55f -> 2; frac < 0.8f -> 1; else -> 0 }
        if (crack > fortCrack) { fortCrack = crack; events.emit(E.FORT_CRACK, fortX, Geo.FORT_Z, crack.toFloat()) }
        if (fortHp <= 0f && fortAlive) {
            fortHp = 0f
            fortAlive = false
            fortsDestroyed++
            events.emit(E.FORT_DOWN, fortX, Geo.FORT_Z)
        }
    }

    private fun hitBoss(i: Int, b: BossRt) {
        val p = jellies
        if (b.invuln > 0f) {
            p.hp[i] = 0f
            jellyPop(i)
            return
        }
        var dmg = p.hp[i]
        if (p.kind[i].toInt() == K.HERO && HeroType.entries[p.sub[i].toInt()] == HeroType.POPPER) {
            dmg += 35f * loadout.heroPower * loadout.jellyPower
            events.emit(E.HERO_EXPLODE, p.x[i], p.z[i])
        }
        b.hp -= dmg
        damageDealt += dmg
        p.hp[i] = 0f
        b.flash = 1f
        events.emit(E.BOSS_HIT, p.x[i], p.z[i], dmg)
        val frac = b.hp / b.maxHp
        if ((b.shieldsUsed == 0 && frac < 0.66f) || (b.shieldsUsed == 1 && frac < 0.33f)) {
            b.shieldsUsed++
            b.invuln = 2.5f
            pendingGrumps += b.spec.summonCount + 2
            events.emit(E.BOSS_SHIELD, b.x, b.z)
        }
        if (b.hp <= 0f) {
            b.hp = 0f
            b.alive = false
            bossesDefeated++
            events.emit(E.BOSS_DOWN, b.x, b.z)
        }
    }

    // ---------------------------------------------------------------- grumps
    private fun moveGrumps(dt: Float, playing: Boolean) {
        val g = grumps
        val guard = bp.tutorialGuard && shield < shieldMax * 0.4f
        for (i in 0 until g.n) {
            if (g.hp[i] <= 0f) continue
            g.age[i] += dt
            g.flash[i] = max(0f, g.flash[i] - dt * 4f)
            g.pz[i] = g.z[i]
            if (g.frozen[i] > 0f) { g.frozen[i] -= dt; continue }
            val k = g.kind[i].toInt()
            var speed = (when (k) { K.BRUTE -> Balance.BRUTE_SPEED; else -> Balance.GRUMP_SPEED }) * (stage.waves?.speedMul ?: 1f)
            if (k == K.WARLORD) speed = stage.warlord?.speed ?: speed
            if (guard) speed *= 0.45f
            if (!playing) speed *= 0.3f
            for (pr in props) {
                if (!pr.alive) continue
                val s = pr.spec
                when (s.kind) {
                    PropKind.GOO -> if (abs(g.x[i] - s.x) < s.r && abs(g.z[i] - s.z) < s.r2) speed *= 0.5f
                    PropKind.FAN -> if (abs(g.x[i] - s.x) < s.r && abs(g.z[i] - s.z) < s.r2) g.vx[i] += s.power * dt * 0.7f
                    PropKind.CONVEYOR -> if (abs(g.x[i] - s.x) < s.r && abs(g.z[i] - s.z) < s.r2) g.x[i] += s.power * dt * 0.7f
                    else -> {}
                }
            }
            // drift gently toward the blaster lane so waves feel purposeful
            g.vx[i] += (blasterX - g.x[i]) * 0.12f * dt
            g.vx[i] *= (1f - min(1f, 2.5f * dt))
            g.x[i] += g.vx[i] * dt
            g.z[i] += speed * dt
            collideStatic(g, i, when (k) { K.BRUTE -> 0.5f; K.WARLORD -> 0.75f; else -> 0.26f }, isJelly = false)
            g.x[i] = g.x[i].coerceIn(-Geo.TRACK_HALF + 0.3f, Geo.TRACK_HALF - 0.3f)
            // grump gates multiply enemies
            for (h in hoops) {
                if (!h.active || h.kind != HoopKind.GRUMP_GATE || k == K.WARLORD) continue
                if ((g.gates[i] and h.bit) != 0) continue
                if (g.pz[i] < h.z && g.z[i] >= h.z && abs(g.x[i] - h.x) <= h.halfW) {
                    g.gates[i] = g.gates[i] or h.bit
                    h.flash = 1f
                    for (c in 1 until h.value) {
                        val j = g.add(g.x[i] + rng.range(-0.4f, 0.4f), g.z[i] - rng.range(0.1f, 0.5f), g.hp[i], k, gateMask = g.gates[i], ph = rng.range(0f, 6.28f))
                        if (j >= 0) g.vx[j] = rng.range(-1.2f, 1.2f)
                    }
                }
            }
            if (g.z[i] >= -0.55f && k == K.WARLORD) {
                // the Warlord does not die at the wall: it slams the shield once, then keeps pounding it
                g.z[i] = -0.55f
                val wl = stage.warlord
                if (phase == Phase.PLAY && wl != null) {
                    if (!warlordSlammed) { warlordSlammed = true; damageShield(wl.slam, g.x[i], g.z[i], quiet = false); events.emit(E.WARLORD_SLAM, g.x[i], g.z[i]) }
                    else damageShield(wl.pound * dt, g.x[i], g.z[i], quiet = true)
                }
            } else if (g.z[i] >= -0.55f) {
                val dmg = (if (k == K.BRUTE) 10f else g.hp[i]) * (stage.waves?.shieldDamageMul ?: 1f)
                g.hp[i] = 0f
                // once the level is decided, stragglers just vanish (no more shield hits / cues)
                if (phase == Phase.PLAY) damageShield(dmg, g.x[i], g.z[i], quiet = false) else grumpPop(i)
            }
        }
    }

    /** Tracks the Warlord (index moves on compaction), detects its death and runs its rally. */
    private fun updateWarlord(dt: Float, playing: Boolean) {
        if (!warlordAlive) return
        val g = grumps
        var idx = -1
        for (i in 0 until g.n) if (g.kind[i].toInt() == K.WARLORD && g.hp[i] > 0f) { idx = i; break }
        if (idx < 0) {
            warlordAlive = false; warlordHp = 0f
            if (phase == Phase.PLAY) { warlordsDefeated++; events.emit(E.WARLORD_DOWN, warlordX, warlordZ) }
            return
        }
        warlordX = g.x[idx]; warlordZ = g.z[idx]; warlordHp = g.hp[idx]; warlordMax = g.maxHp[idx]
        val wl = stage.warlord ?: return
        // no rally while frozen, outside play, or once he is already at the base (he pounds instead)
        if (!playing || g.frozen[idx] > 0f || warlordZ > -4f) return
        rallyTimer -= dt
        if (rallyTimer <= 0f) {
            rallyTimer = wl.rallyEvery
            val n = wl.rallyCount
            for (c in 0 until n) {
                val a = c * 6.2832f / n
                val j = g.add(warlordX + cos(a) * 1.3f, warlordZ - 0.3f + sin(a) * 0.9f, wl.rallyHp, K.ARMORED, ph = rng.range(0f, 6.28f))
                if (j >= 0) { g.vx[j] = cos(a) * 1.5f; if (freezeAllTime > 0f) g.frozen[j] = freezeAllTime }
            }
            events.emit(E.WARLORD_RALLY, warlordX, warlordZ, n.toFloat())
        }
    }

    private fun damageShield(dmg: Float, x: Float, z: Float, quiet: Boolean) {
        val before = shield
        shield -= dmg
        if (bp.tutorialGuard && shield < 1f) shield = 1f
        if (!quiet || shieldAlarm <= 0f) { events.emit(E.SHIELD_HIT, x, z, dmg); shieldAlarm = 0.4f }
        shieldAlarm -= 0.016f
        minShieldFrac = min(minShieldFrac, max(0f, shield) / shieldMax)
        if (before > 0f && shield <= 0f) {
            shield = 0f
            events.emit(E.SHIELD_BREAK, blasterX, -0.5f)
        }
    }

    // ---------------------------------------------------------------- collisions
    private fun collideStatic(p: UnitPool, i: Int, r: Float, isJelly: Boolean) {
        for (pr in props) {
            if (!pr.alive) continue
            val s = pr.spec
            when (s.kind) {
                PropKind.WALL -> {
                    val vx = s.x2 - s.x; val vz = s.z2 - s.z
                    val l2 = vx * vx + vz * vz
                    val t = if (l2 < 1e-6f) 0f else (((p.x[i] - s.x) * vx + (p.z[i] - s.z) * vz) / l2).coerceIn(0f, 1f)
                    val cx = s.x + vx * t; val cz = s.z + vz * t
                    val dx = p.x[i] - cx; val dz = p.z[i] - cz
                    val d2 = dx * dx + dz * dz
                    val rr = r + WALL_HALF
                    if (d2 < rr * rr) {
                        val d = sqrt(d2).coerceAtLeast(1e-4f)
                        var nx = dx / d; var nz = dz / d
                        if (d2 < 1e-6f) { nx = 1f; nz = 0f }
                        val push = rr - d
                        p.x[i] += nx * push; p.z[i] += nz * push
                        // remove inward lateral velocity
                        val vn = p.vx[i] * nx
                        if (vn < 0f) p.vx[i] -= vn * nx
                        // slide: add tangential nudge along the wall so crowds flow off the end
                        p.vx[i] += nx * 0.8f
                    }
                }
                PropKind.BUMPER, PropKind.PILLAR -> {
                    val dx = p.x[i] - s.x; val dz = p.z[i] - s.z
                    val rr = s.r + r
                    val d2 = dx * dx + dz * dz
                    if (d2 < rr * rr) {
                        val d = sqrt(d2).coerceAtLeast(1e-4f)
                        val nx = dx / d; val nz = dz / d
                        p.x[i] = s.x + nx * rr; p.z[i] = s.z + nz * rr
                        if (s.kind == PropKind.BUMPER) {
                            p.vx[i] = nx * 5.5f + (if (abs(nx) < 0.2f) rng.sign() * 2.5f else 0f)
                            if (isJelly) {
                                pr.flash = 1f
                                if (p.age[i] > 0.1f && (p.flags[i] and 8) == 0) { p.flags[i] = p.flags[i] or 8; bumperHits++; addFever(0.004f) }
                                if (bumperHits % 7 == 0) events.emit(E.BUMPER, s.x, s.z)
                            }
                        } else {
                            p.vx[i] += nx * 1.5f
                        }
                    }
                }
                PropKind.CRATE -> {
                    val dx = p.x[i] - s.x; val dz = p.z[i] - s.z
                    val ox = s.r + r - abs(dx); val oz = s.r2 + r - abs(dz)
                    if (ox > 0f && oz > 0f) {
                        if (isJelly) {
                            pr.hp -= p.hp[i]
                            p.hp[i] = 0f
                            pr.flash = 1f
                            if (pr.hp <= 0f) { pr.alive = false; events.emit(E.CRATE_BREAK, s.x, s.z) }
                            else if (rng.chance(0.25f)) events.emit(E.CRATE_HIT, s.x, s.z)
                        } else {
                            if (ox < oz) { p.x[i] += if (dx > 0) ox else -ox; p.vx[i] += if (dx > 0) 1.5f else -1.5f } else p.z[i] += if (dz > 0) oz else -oz
                        }
                    }
                }
                PropKind.SWEEPER -> {
                    val ex = cos(pr.angle) * s.r; val ez = sin(pr.angle) * s.r
                    if (segDist2(p.x[i], p.z[i], s.x - ex, s.z - ez, s.x + ex, s.z + ez) < (r + 0.22f) * (r + 0.22f)) {
                        if (p.kind[i].toInt() == K.HERO || p.kind[i].toInt() == K.BRUTE || p.kind[i].toInt() == K.WARLORD) { p.vx[i] += 3f } else killUnit(p, i, isJelly)
                    }
                }
                PropKind.SAW -> {
                    val dx = p.x[i] - pr.sawX; val dz = p.z[i] - s.z
                    if (dx * dx + dz * dz < (s.r + r) * (s.r + r)) {
                        if (p.kind[i].toInt() == K.HERO || p.kind[i].toInt() == K.BRUTE || p.kind[i].toInt() == K.WARLORD) p.hp[i] -= 0.5f else killUnit(p, i, isJelly)
                    }
                }
                else -> {}
            }
            if (p.hp[i] <= 0f) return
        }
    }

    private fun killUnit(p: UnitPool, i: Int, isJelly: Boolean) {
        if (p.kind[i].toInt() == K.BIG) { p.hp[i] -= loadout.jellyPower * 2f; if (p.hp[i] > 0f) return }
        p.hp[i] = 0f
        if (isJelly) jellyPop(i) else grumpPop(i)
        events.emit(E.SAW_KILL, p.x[i], p.z[i])
    }

    private fun segDist2(px: Float, pz: Float, ax: Float, az: Float, bx: Float, bz: Float): Float {
        val vx = bx - ax; val vz = bz - az
        val l2 = vx * vx + vz * vz
        val t = if (l2 < 1e-6f) 0f else (((px - ax) * vx + (pz - az) * vz) / l2).coerceIn(0f, 1f)
        val dx = px - (ax + vx * t); val dz = pz - (az + vz * t)
        return dx * dx + dz * dz
    }

    private fun separate(p: UnitPool, grid: SpatialGrid, dist: Float, dt: Float) {
        val d2max = dist * dist
        for (i in 0 until p.n) {
            if (p.hp[i] <= 0f || p.pipe[i] >= 0) continue
            val cx = grid.cx(p.x[i]); val cz = grid.cz(p.z[i])
            var pushX = 0f; var pushZ = 0f
            var checked = 0
            for (zz in max(0, cz - 1)..min(grid.rows - 1, cz + 1)) {
                for (xx in max(0, cx - 1)..min(grid.cols - 1, cx + 1)) {
                    val c = zz * grid.cols + xx
                    for (k in grid.start[c] until grid.start[c + 1]) {
                        val j = grid.items[k]
                        if (j == i || j >= p.n) continue
                        val dx = p.x[i] - p.x[j]; val dz = p.z[i] - p.z[j]
                        val d2 = dx * dx + dz * dz
                        val lim = if (p.kind[i].toInt() == K.JELLY && p.kind[j].toInt() == K.JELLY) d2max else d2max * 2.6f
                        if (d2 < lim && d2 > 1e-6f) {
                            val d = sqrt(d2)
                            val s = (sqrt(lim) - d) / d
                            pushX += dx * s; pushZ += dz * s
                        }
                        if (++checked > 24) break
                    }
                }
            }
            p.x[i] += pushX * 0.45f
            p.z[i] += pushZ * 0.25f
            p.vx[i] += pushX * 2f * dt
        }
    }

    private fun combat() {
        val g = grumps
        val p = jellies
        gridJ.rebuild(p)
        for (i in 0 until g.n) {
            if (g.hp[i] <= 0f) continue
            val gk = g.kind[i].toInt()
            val gr = when (gk) { K.BRUTE -> 0.55f; K.WARLORD -> 0.8f; else -> 0.27f }
            val cx = gridJ.cx(g.x[i]); val cz = gridJ.cz(g.z[i])
            // the Warlord's reach (~1 m) is wider than one 0.8 m cell
            val reach = if (gk == K.WARLORD) 2 else 1
            loop@ for (zz in max(0, cz - reach)..min(gridJ.rows - 1, cz + reach)) {
                for (xx in max(0, cx - reach)..min(gridJ.cols - 1, cx + reach)) {
                    val c = zz * gridJ.cols + xx
                    for (k in gridJ.start[c] until gridJ.start[c + 1]) {
                        val j = gridJ.items[k]
                        if (p.hp[j] <= 0f || p.pipe[j] >= 0) continue
                        val jk = p.kind[j].toInt()
                        val jr = when (jk) { K.HERO -> 0.6f; K.BIG -> 0.36f; else -> 0.21f }
                        val dx = g.x[i] - p.x[j]; val dz = g.z[i] - p.z[j]
                        val rr = gr + jr
                        if (dx * dx + dz * dz < rr * rr) {
                            if (jk == K.HERO && HeroType.entries[p.sub[j].toInt()] == HeroType.POPPER && (p.flags[j] and UnitPool.FLAG_EXPLODED) == 0) {
                                p.flags[j] = p.flags[j] or UnitPool.FLAG_EXPLODED
                                explodeAt(p.x[j], p.z[j], 3.2f, killJellies = false, budget = 40f * loadout.heroPower * loadout.jellyPower)
                                p.hp[j] = 0f
                                events.emit(E.HERO_EXPLODE, p.x[j], p.z[j])
                                break@loop
                            }
                            if (gk == K.WARLORD) {
                                // armour: every hit loses a flat amount (min 12 % gets through), so troop power matters
                                val fb = if (g.frozen[i] > 0f) 2f else 1f
                                val raw = p.hp[j] * fb
                                val armor = stage.warlord?.armor ?: 0f
                                val dealt = min(g.hp[i], max(raw * 0.12f, raw - armor))
                                g.hp[i] -= dealt
                                damageDealt += dealt
                                if (jk == K.HERO) p.hp[j] -= (dealt + min(raw, armor)) / fb else p.hp[j] = 0f
                                if (p.hp[j] <= 0.0001f) { p.hp[j] = 0f; jellyPop(j) } else p.flash[j] = 0.5f
                                g.flash[i] = 0.6f
                                if (g.hp[i] <= 0.0001f) { g.hp[i] = 0f; grumpPop(i); break@loop }
                                continue
                            }
                            val frozenBonus = if (g.frozen[i] > 0f) 2f else 1f
                            val d = min(g.hp[i], p.hp[j] * frozenBonus)
                            g.hp[i] -= d
                            p.hp[j] -= d / frozenBonus
                            if (p.hp[j] <= 0.0001f) { p.hp[j] = 0f; jellyPop(j) } else p.flash[j] = 0.5f
                            if (g.hp[i] <= 0.0001f) { g.hp[i] = 0f; grumpPop(i); break@loop } else g.flash[i] = 0.6f
                        }
                    }
                }
            }
        }
    }

    private fun explodeAt(x: Float, z: Float, radius: Float, killJellies: Boolean, budget: Float = Float.MAX_VALUE) {
        val r2 = radius * radius
        if (killJellies) {
            for (j in 0 until jellies.n) {
                val dx = jellies.x[j] - x; val dz = jellies.z[j] - z
                if (dx * dx + dz * dz < r2 && jellies.kind[j].toInt() != K.HERO) { jellies.hp[j] = 0f; jellyPop(j) }
            }
        } else {
            var left = budget
            for (i in 0 until grumps.n) {
                if (left <= 0f) break
                val dx = grumps.x[i] - x; val dz = grumps.z[i] - z
                if (dx * dx + dz * dz < r2) {
                    val d = min(left, grumps.hp[i])
                    grumps.hp[i] -= d; left -= d
                    if (grumps.hp[i] <= 0f) grumpPop(i)
                }
            }
            val b = boss
            if (b != null && b.alive && b.invuln <= 0f) {
                val dx = b.x - x; val dz = b.z - z
                if (dx * dx + dz * dz < (radius + b.radius) * (radius + b.radius)) { b.hp -= budget * 0.5f; b.flash = 1f; if (b.hp <= 0f) { b.hp = 0f; b.alive = false; bossesDefeated++; events.emit(E.BOSS_DOWN, b.x, b.z) } }
            }
        }
    }

    private fun jellyPop(i: Int) {
        jellyPops++
        if (popBudget > 0) { popBudget--; events.emit(if (jellies.kind[i].toInt() == K.BIG) E.BIG_POP else E.JELLY_POP, jellies.x[i], jellies.z[i]) }
    }

    private fun grumpPop(i: Int) {
        grumpPops++
        if (popBudget > 0) { popBudget--; events.emit(E.GRUMP_POP, grumps.x[i], grumps.z[i], grumps.kind[i].toFloat()) }
    }

    private fun popAllGrumps() {
        for (i in 0 until grumps.n) if (grumps.hp[i] > 0f) { grumps.hp[i] = 0f; grumpPop(i) }
    }

    private fun addFever(v: Float) {
        if (feverActive) return
        fever = min(1f, fever + v)
        if (fever >= 1f) { fever = 0f; feverTime = FEVER_SECONDS; events.emit(E.FEVER_START) }
    }

    // ---------------------------------------------------------------- outcome
    private fun checkOutcome() {
        val b = boss
        val stageWon = when {
            isVault -> vaultTime <= 0f
            b != null -> !b.alive
            else -> !fortAlive
        }
        if (stageWon) {
            events.emit(E.STAGE_CLEAR, fortX, Geo.FORT_Z)
            setPhase(Phase.CLEAR)
            // keep `firing` as the player left it: a finger held through the stage change keeps shooting
            // in the next stage (fire() only runs during PLAY, so nothing fires in between)
            return
        }
        if (shield <= 0f && !bp.tutorialGuard) {
            setPhase(Phase.DEFEAT)
            firing = false
            events.emit(E.DEFEAT)
        }
    }

    private fun finishVictory() {
        setPhase(Phase.VICTORY)
        events.emit(E.VICTORY)
    }

    /** Revive after a defeat (rewarded ad): restores half the shield and clears the board. */
    /** Debug builds only (adb `--ei stage N`): jump straight to stage [i] (clamped) to test late-stage content. */
    fun debugJumpToStage(i: Int) {
        if (phase != Phase.INTRO && phase != Phase.PLAY) return
        loadStage(i.coerceIn(0, bp.stages.size - 1))
        warlordTimer = min(warlordTimer, 0.3f) // bring a Warlord in right away for testing
    }

    fun revive() {
        if (phase != Phase.DEFEAT || revived) return
        revived = true
        shield = shieldMax * 0.5f
        // a living Warlord withdraws and marches in again a little later with the HP it had left
        if (warlordAlive) {
            warlordHpLeft = max(1f, warlordHp)
            warlordAlive = false; warlordSpawned = false; warlordSlammed = false
            warlordTimer = 5f
        }
        for (i in 0 until grumps.n) grumps.hp[i] = 0f
        grumps.compact()
        val b = boss
        if (b != null) { b.z = min(b.z, -14f) }
        waveTimer = 4f
        pendingGrumps = 0; pendingBrutes = 0
        setPhase(Phase.PLAY)
    }

    // ---------------------------------------------------------------- results
    fun stars(): Int {
        if (phase != Phase.VICTORY) return 0
        if (bp.kind == LevelKind.BONUS) return 3
        val f = max(0f, shield) / shieldMax
        var s = when { f >= 0.7f -> 3; f >= 0.35f -> 2; else -> 1 }
        if (s == 3 && totalTime > bp.parSeconds) s = 2
        if (revived) s = min(s, 1)
        return s
    }

    val stageProgress: Float
        get() = when {
            isVault -> 1f - (vaultTime / max(0.01f, stage.vaultSeconds)).coerceIn(0f, 1f)
            boss != null -> 1f - (boss!!.hp / boss!!.maxHp)
            else -> 1f - fortHp / fortMax
        }

    /** Pipe position for rendering a jelly travelling inside a pipe (returns x, y, z into out). */
    fun pipePos(i: Int, out: FloatArray) {
        val s = props[jellies.pipe[i].toInt()].spec
        val t = jellies.pipeT[i].coerceIn(0f, 1f)
        out[0] = s.x + (s.x2 - s.x) * t
        out[2] = s.z + (s.z2 - s.z) * t
        out[1] = 0.6f + sin(t * PI.toFloat()) * 2.2f
    }

    @Suppress("unused")
    fun headingOf(i: Int): Float = atan2(jellies.vx[i], -Balance.JELLY_SPEED)

    companion object {
        const val MAX_JELLIES = 1500
        const val MAX_GRUMPS = 900
        const val SOFT_CAP = 1150
        /** Share of damage the fort takes while the Warlord's banner flies (he lives). */
        const val WARLORD_FORT_MUL = 0.35f
        /** Most heroes alive at once; gate chains past this turn extra hero copies into troops. */
        const val MAX_HEROES = 12
        const val RAIL = 4.3f
        const val WALL_HALF = 0.18f
        const val INTRO_TIME = 1.1f
        const val CLEAR_TIME = 2.2f
        const val ADVANCE_TIME = 1.9f
        const val FEVER_SECONDS = 5f
        const val DT = 1f / 60f
        const val POWER_COOLDOWN = 10f
        const val STAGE_SHIELD_REFILL = 0.3f
        const val FRENZY_SECONDS = 6f
        const val FREEZE_SECONDS = 4f
        const val STRIKE_FLIGHT = 0.5f
        private const val STRIKE_IDLE = -99f
        private const val ZAPPED = 32
    }
}
