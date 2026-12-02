package com.ngstudio.crowdrush.world

import com.ngstudio.crowdrush.engine.Camera
import com.ngstudio.crowdrush.engine.DecalField
import com.ngstudio.crowdrush.engine.GpuMesh
import com.ngstudio.crowdrush.engine.InstanceBatch
import com.ngstudio.crowdrush.engine.Lighting
import com.ngstudio.crowdrush.engine.LitInstance
import com.ngstudio.crowdrush.engine.ParticleField
import com.ngstudio.crowdrush.engine.RenderKit
import com.ngstudio.crowdrush.engine.Rgb
import com.ngstudio.crowdrush.engine.Shape
import com.ngstudio.crowdrush.engine.StaticDraw
import com.ngstudio.crowdrush.engine.TextAtlas
import com.ngstudio.crowdrush.levels.Geo
import com.ngstudio.crowdrush.levels.HoopKind
import com.ngstudio.crowdrush.levels.LevelBlueprint
import com.ngstudio.crowdrush.levels.LevelKind
import com.ngstudio.crowdrush.levels.PropKind
import com.ngstudio.crowdrush.sim.Arena
import com.ngstudio.crowdrush.sim.ArenaEvents
import com.ngstudio.crowdrush.sim.HoopRt
import com.ngstudio.crowdrush.sim.Phase
import com.ngstudio.crowdrush.sim.UnitPool
import com.ngstudio.crowdrush.sim.CannonType
import com.ngstudio.crowdrush.sim.HeroType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Cosmetic choices that change how the arena looks. */
data class Cosmetics(val blaster: BlasterSkin, val jelly: JellySkin, val trail: Catalog.Trail, val themeOverride: Int = -1,
                     val vehicle: com.ngstudio.crowdrush.sim.Vehicle = com.ngstudio.crowdrush.sim.Vehicles.get(0), val hero: Int = 0)

/** Audio / haptics / UI hooks implemented by the app layer. */
interface ArenaFeedback {
    fun sound(name: String, volume: Float = 1f, rate: Float = 1f)
    fun haptic(kind: Int)
    fun cue(type: Int, value: Int = 0)

    companion object {
        const val H_TICK = 0
        const val H_LIGHT = 1
        const val H_MEDIUM = 2
        const val H_HEAVY = 3

        const val CUE_STAGE_START = 1
        const val CUE_STAGE_CLEAR = 2
        const val CUE_WAVE = 3
        const val CUE_SHIELD_HIT = 4
        const val CUE_HERO_READY = 5
        const val CUE_FEVER = 6
        const val CUE_VICTORY = 7
        const val CUE_DEFEAT = 8
        const val CUE_BRUTE = 9
        const val CUE_BOSS_SHIELD = 10
        const val CUE_GATE_UNLOCK = 11
        const val CUE_COMBO = 12
        const val CUE_POWER = 13      // value = PowerUp ordinal (start)
        const val CUE_POWER_END = 14
        const val CUE_WARLORD = 15
        const val CUE_WARLORD_DOWN = 16
    }
}

/** Snapshot of HUD values written by the GL thread and read by Compose. */
class HudState {
    @Volatile var phase = Phase.INTRO
    @Volatile var stage = 0
    @Volatile var stages = 1
    @Volatile var progress = 0f
    @Volatile var targetHp = 0
    @Volatile var targetMax = 1
    @Volatile var shield = 1f
    @Volatile var charge = 0f
    @Volatile var heroReady = false
    @Volatile var fever = 0f
    @Volatile var feverOn = false
    @Volatile var army = 0
    @Volatile var vaultLeft = 0f
    @Volatile var vaultCoins = 0
    @Volatile var isBoss = false
    @Volatile var bossName = ""
    @Volatile var isVault = false
    /** Enemy Warlord on the field (second HUD bar). */
    @Volatile var warlordOn = false
    @Volatile var warlordHp = 0
    @Volatile var warlordMax = 1
    @Volatile var firing = false
    @Volatile var fps = 60
    /** Running average fps over the whole level (feeds Auto graphics quality). */
    @Volatile var avgFps = 60
    @Volatile var frenzy = 0f
    @Volatile var frozen = 0f
    /** Cannon position on screen (0..1, y down) for UI pinned to it (charge gauge). */
    @Volatile var cannonSx = 0.5f
    @Volatile var cannonSy = 0.78f
    @Volatile var cannonVisible = false
    /** Rival faction of the level (name + ARGB colour) for the HUD. */
    @Volatile var factionName = ""
    @Volatile var factionColor = 0xFF8B3BFFL
}

/**
 * Renders a running [Arena]: static dressing, every actor, effects and labels.
 * Also translates simulation events into particles, sounds, haptics and HUD cues.
 */
class ArenaScene(
    private val kit: RenderKit,
    private val bank: MeshBank,
    val bp: LevelBlueprint,
    val arena: Arena,
    private val dressing: ArenaDressing,
    val theme: ThemeSpec,
    val cos: Cosmetics,
    private val fb: ArenaFeedback,
    /** 1 = low (budget phones), 2 = high. */
    val quality: Int = 2,
) {
    private val low = quality <= 1
    val hud = HudState()
    private val cam = Camera()
    private val light = Lighting()
    private val particles = ParticleField(if (quality <= 1) 1300 else 2600)
    private val decals = DecalField()
    private val partA = kit.newParticles(1024)
    private val partAdd = kit.newParticles(1024)
    private val flats = kit.newFlat(1024)
    private val glowFlats = kit.newFlat(64)
    private val texts = kit.newText(512)
    private val trackDraw = StaticDraw(GpuMesh(dressing.trackTop))
    private val terrainDraw = StaticDraw(GpuMesh(dressing.terrain))
    private val liquidDraw = StaticDraw(GpuMesh(dressing.liquid))
    private val litChunks = dressing.chunks.map { Triple(it.zMin, it.zMax, StaticDraw(GpuMesh(it.mesh))) }

    private var simAccum = 0f
    private var timeScale = 1f
    private var slowmo = 0f
    private var hitStop = 0f
    private var time = 0f
    private var camZ = 0f
    private var wheelSpin = 0f
    private var lastBlasterX = 0f
    private var lastBlasterX2 = 0f
    private var shieldFlash = 0f
    private var heroGlow = 0f
    private var combo = 0
    private var comboTimer = 0f
    private var fireSoundT = 0f
    private var popSoundT = 0f
    private var grumpSoundT = 0f
    private var hitSoundT = 0f
    private var hoopSoundT = 0f
    private var coinSoundT = 0f
    private var waveSoundT = 0f
    private var hapticT = 0f
    private var fortWobble = 0f
    private var fortFxT = 0f
    private var gateOpen = 0f
    private var gateTimer = 0f
    private var dmgAccum = 0f
    private var dmgTimer = 0f
    private var lastPhase = Phase.INTRO
    private val floatTexts = ArrayList<FloatText>()
    private val debris = ArrayList<Debris>()
    private val tmp = FloatArray(3)
    private var ambientT = 0f
    private var fpsFrames = 0
    private var fpsSamples = 0
    private var fpsSum = 0
    private var fpsTime = 0f
    private var reported = false

    private class FloatText(val s: String, var x: Float, var y: Float, var z: Float, var life: Float, val size: Float, val c: Rgb)
    private class Missile(val tx: Float, val tz: Float, var t: Float)
    private val missiles = ArrayList<Missile>()
    private var frenzyGlow = 0f
    private var freezeFlash = 0f
    private var repairGlow = 0f

    private class Debris(var x: Float, var y: Float, var z: Float, var vx: Float, var vy: Float, var vz: Float, var rx: Float, var ry: Float, var spin: Float, val s: Float, val c: Rgb, var life: Float)

    private val jellyTint = cos.jelly.color
    /** The rival army of this level: citadel architecture, troop look and effect colours. */
    val faction: Faction = Factions.forLevel(bp.number)
    private val coral = faction.suit
    private val foeGlow = faction.glow
    private val foeDark = faction.dark
    // Blob shadows fall away from the sun: offset along the light's ground direction and stretched,
    // so units and buildings look grounded and lit from one side (cheap stand-in for real shadow maps).
    private var shDx = 0.6f
    private var shDz = -0.5f
    private var shRot = 0f

    private val fGrump = bank.grump(faction)
    private val fGrumpLo = bank.grumpLo(faction)
    private val fGrumpMini = bank.grumpMini(faction)
    private val fGrumpArmor = bank.grumpArmor(faction)
    private val fBrute = bank.brute(faction)
    private val fWarlord = bank.warlord(faction)
    private val fKeep = bank.fortKeep(faction)
    private val fTower = bank.fortTower(faction)
    private val fGate = bank.fortGate(faction)
    private val fFlag = bank.flag(faction)
    private val fRubble = bank.rubble(faction)

    init {
        light.sun = theme.sun
        light.sky = theme.ambSky.scale(0.55f)
        light.ground = theme.ambGround.scale(0.55f)
        light.rim = theme.rim
        light.fog = theme.fog
        light.skyTop = theme.skyTop
        light.skyBottom = theme.skyBottom
        light.glow = theme.sun.scale(0.18f)
        light.fogNear = 70f; light.fogFar = 170f; light.fogMax = 0.85f
        light.stars = Themes.stars(theme)
        light.normalizeSun()
        run {
            val gx = -light.sunX; val gz = -light.sunZ
            val l = kotlin.math.sqrt(gx * gx + gz * gz).coerceAtLeast(0.001f)
            shDx = gx / l; shDz = gz / l
            shRot = kotlin.math.atan2(shDz, shDx)
        }
        hud.stages = bp.stages.size
        hud.factionName = faction.name
        hud.factionColor = faction.ui
    }

    fun release() {
        trackDraw.delete(); terrainDraw.delete(); liquidDraw.delete(); for (c in litChunks) c.third.delete()
    }

    private fun stageZ(i: Int) = ArenaDressing.stageOrigin(i)

    // ================================================================= update
    fun update(dtRaw: Float, aspect: Float) {
        val dt = min(dtRaw, 0.05f)
        time += dt
        kit.time = time
        // time scaling: slow motion after a fort falls, short hit stop on big hits
        slowmo = max(0f, slowmo - dt)
        hitStop = max(0f, hitStop - dt)
        timeScale = when { hitStop > 0f -> 0.08f; slowmo > 0f -> 0.35f; else -> 1f }
        simAccum += dt * timeScale
        var steps = 0
        while (simAccum >= Arena.DT && steps < 4) {
            arena.tick(Arena.DT)
            simAccum -= Arena.DT
            steps++
        }
        if (steps == 4) simAccum = 0f
        consumeEvents()
        particles.update(dt * max(timeScale, 0.25f))
        decals.update(dt)
        updateDebris(dt * max(timeScale, 0.25f))
        updateFloatTexts(dt)
        updateMissiles(dt)
        frenzyGlow = if (arena.frenzyTime > 0f) 1f else max(0f, frenzyGlow - dt * 2f)
        freezeFlash = max(0f, freezeFlash - dt * 1.5f)
        repairGlow = max(0f, repairGlow - dt)
        cannonMotion(dt)
        if (arena.phase == Phase.VICTORY && arena.phaseTime < 1.8f) coinFountain()
        gateTimer = max(0f, gateTimer - dt)
        gateOpen += ((if (gateTimer > 0f) 1f else 0f) - gateOpen) * min(1f, dt * 6f)
        fortFx(dt)
        ambient(dt)
        updateCamera(dt, aspect)
        updateHud(dt)
        if (arena.phase != lastPhase) {
            lastPhase = arena.phase
        }
    }

    private fun updateCamera(dt: Float, aspect: Float) {
        val target = when (arena.phase) {
            Phase.ADVANCE -> {
                val t = (arena.phaseTime / Arena.ADVANCE_TIME).coerceIn(0f, 1f)
                val e = t * t * (3 - 2 * t)
                stageZ(arena.stageIndex) + (stageZ(arena.stageIndex + 1) - stageZ(arena.stageIndex)) * e
            }
            else -> stageZ(arena.stageIndex)
        }
        camZ += (target - camZ) * min(1f, dt * 8f)
        if (abs(target - camZ) > 30f) camZ = target
        val bx = arena.blasterX
        cam.aspect = aspect
        val tall = aspect < 0.62f
        // long-lens, steep framing (spec C1): the track fills the width and the citadel sits below the HUD
        if (tall) {
            cam.fov = 40f
            cam.eyeX = bx * 0.08f; cam.eyeY = 33f; cam.eyeZ = camZ + 24f
            cam.tgtX = bx * 0.04f; cam.tgtY = 0f; cam.tgtZ = camZ - 12.2f
        } else {
            cam.fov = 44f
            cam.eyeX = bx * 0.12f; cam.eyeY = 30f; cam.eyeZ = camZ + 16f
            cam.tgtX = bx * 0.06f; cam.tgtY = 0f; cam.tgtZ = camZ - 12f
        }
        // victory: pull back and up to show the fallen citadel and the crowd flooding in
        val vt = if (arena.phase == Phase.VICTORY) (arena.phaseTime / 1.4f).coerceIn(0f, 1f) else 0f
        if (vt > 0f) {
            val e = vt * vt * (3 - 2 * vt)
            cam.eyeY += e * 10f
            cam.eyeZ -= e * 8f
            cam.tgtZ += ((camZ + Geo.FORT_Z + 2f) - cam.tgtZ) * e * 0.85f
        }
        if (arena.phase == Phase.INTRO && arena.stageIndex == 0) {
            val t = (arena.phaseTime / Arena.INTRO_TIME).coerceIn(0f, 1f)
            val e = 1f - (1f - t) * (1f - t)
            cam.eyeY += (1f - e) * 9f
            cam.eyeZ -= (1f - e) * 14f
        }
        cam.update(dt)
    }

    private fun updateHud(dt: Float) {
        val a = arena
        hud.phase = a.phase
        hud.stage = a.stageIndex
        hud.progress = a.stageProgress
        val b = a.boss
        hud.isBoss = b != null
        hud.isVault = a.isVault
        // HP rounded up: a target that is still standing never reads 0
        if (b != null) { hud.targetHp = kotlin.math.ceil(b.hp).toInt(); hud.targetMax = b.maxHp.toInt(); hud.bossName = Models.bosses[b.spec.style.mod(Models.bosses.size)].name }
        else { hud.targetHp = kotlin.math.ceil(a.fortHp).toInt(); hud.targetMax = a.fortMax.toInt() }
        hud.warlordOn = a.warlordAlive
        hud.warlordHp = kotlin.math.ceil(a.warlordHp).toInt(); hud.warlordMax = a.warlordMax.toInt().coerceAtLeast(1)
        hud.shield = (a.shield / a.shieldMax).coerceIn(0f, 1f)
        hud.charge = (a.charge / a.chargeNeeded).coerceIn(0f, 1f)
        hud.heroReady = a.heroReady
        hud.fever = a.fever
        hud.feverOn = a.feverActive
        hud.army = a.army
        hud.vaultLeft = a.vaultTime
        hud.vaultCoins = a.vaultCoins.toInt()
        hud.firing = a.firing
        hud.frenzy = a.frenzyTime
        hud.frozen = a.freezeAllTime
        if (a.phase == Phase.PLAY || a.phase == Phase.INTRO) {
            val ok = cam.project(a.blasterX, 1.0f, stageZ(a.stageIndex) + 0.3f, tmp)
            hud.cannonSx = tmp[0]; hud.cannonSy = tmp[1]; hud.cannonVisible = ok
        } else hud.cannonVisible = false
        // paused frames (dt = 0) must not count, or the meter (and Auto quality) reads hundreds of fps
        if (dt > 0f) { fpsFrames++; fpsTime += dt }
        if (fpsTime >= 2f) {
            hud.fps = (fpsFrames / fpsTime).toInt()
            fpsSamples++; fpsSum += hud.fps
            hud.avgFps = fpsSum / fpsSamples
            if (com.ngstudio.crowdrush.BuildConfig.DEBUG) android.util.Log.i("RushPerf", "fps=${hud.fps} jellies=${arena.jellies.n} grumps=${arena.grumps.n} particles=${particles.n}")
            fpsFrames = 0; fpsTime = 0f
        }
    }

    // ================================================================= events → fx / audio / haptics
    private fun consumeEvents() {
        val e = arena.events
        val oz = stageZ(arena.stageIndex)
        fireSoundT -= 0.016f; popSoundT -= 0.016f; grumpSoundT -= 0.016f; hitSoundT -= 0.016f
        hoopSoundT -= 0.016f; coinSoundT -= 0.016f; waveSoundT -= 0.016f; hapticT -= 0.016f
        comboTimer -= 0.016f
        if (comboTimer <= 0f) combo = 0
        for (k in 0 until e.n) {
            val x = e.x[k]; val z = oz + e.z[k]; val v = e.v[k]
            when (e.type[k]) {
                ArenaEvents.FIRE -> {
                    if (fireSoundT <= 0f || arena.cannon.rateMul < 1.5f) muzzleFlash(x, oz, false)
                    if (cos.trail.shape >= 0) particles.spawn(x, 0.5f, oz - 1.6f, (particles.rand() - 0.5f) * 0.6f, 0.3f, -2.5f, 0.6f, 0.16f, 0.04f, cos.trail.color, 0.9f, cos.trail.shape.toFloat(), add = true)
                    if (fireSoundT <= 0f) {
                        // each vehicle class has its own voice: tanks boom low, helicopters chatter high
                        val classPitch = when (cos.vehicle.cls) {
                            com.ngstudio.crowdrush.sim.VehicleClass.TANK -> 0.78f; com.ngstudio.crowdrush.sim.VehicleClass.PANZER -> 0.7f
                            com.ngstudio.crowdrush.sim.VehicleClass.ARMY -> 0.95f; com.ngstudio.crowdrush.sim.VehicleClass.HELI -> 1.2f; else -> 1f
                        }
                        fb.sound("fire_plop", 0.35f, ((if (arena.cannon.rateMul > 1.5f) 1.25f else 0.85f) + particles.rand() * 0.2f) * classPitch)
                        fireSoundT = if (arena.cannon.rateMul > 1.5f) 0.06f else 0.075f
                    }
                }
                ArenaEvents.GIANT_FIRE -> {
                    muzzleFlash(x, oz, true)
                    cam.addShake(0.25f)
                    fb.sound("boss_stomp", 0.45f, 1.5f); fb.haptic(ArenaFeedback.H_LIGHT)
                }
                ArenaEvents.JELLY_POP, ArenaEvents.BIG_POP -> {
                    val big = e.type[k] == ArenaEvents.BIG_POP
                    // troop knocked out: team-coloured sparks and a puff of dust
                    particles.burst(x, 0.45f, z, if (big) 9 else 4, if (big) 3.6f else 2.6f, 0.4f, if (big) 0.13f else 0.08f, 0.02f, jellyTint, Shape.SPARK, gravity = -6f, add = true)
                    if (big || particles.rand() < 0.5f) particles.spawn(x, 0.3f, z, 0f, 0.6f, 0f, 0.5f, 0.2f, if (big) 0.9f else 0.5f, Rgb(0.75f, 0.72f, 0.78f), 0.45f, Shape.SMOKE)
                    decals.splat(x, z, if (big) 0.5f else 0.26f, jellyTint.scale(0.45f), 1.4f)
                    if (popSoundT <= 0f) { fb.sound("jelly_pop_" + (1 + (particles.rand() * 3).toInt()), 0.3f, 0.75f + particles.rand() * 0.2f); popSoundT = 0.045f }
                }
                ArenaEvents.GRUMP_POP -> {
                    particles.burst(x, 0.45f, z, 5, 2.8f, 0.45f, 0.09f, 0.02f, foeGlow, Shape.SPARK, gravity = -6f, add = true)
                    if (particles.rand() < 0.3f) particles.spawn(x, 0.8f, z, 0f, 0.6f, 0f, 0.22f, 0.65f, 0.15f, Rgb.WHITE, 1f, Shape.SPARK, add = true)
                    if (particles.rand() < 0.5f) particles.spawn(x, 0.3f, z, 0f, 0.6f, 0f, 0.5f, 0.2f, 0.55f, Rgb(0.55f, 0.45f, 0.7f), 0.45f, Shape.SMOKE)
                    decals.splat(x, z, 0.3f, foeDark, 1.4f)
                    if (grumpSoundT <= 0f) { fb.sound("grump_pop_" + (1 + (particles.rand() * 2).toInt()), 0.4f, 0.9f + particles.rand() * 0.25f); grumpSoundT = 0.05f }
                }
                ArenaEvents.ZAP -> {
                    lightning(v, 1.2f, voltHeroZ(), x, 0.6f, z)
                    particles.spawn(x, 0.6f, z, 0f, 0f, 0f, 0.25f, 0.5f, 1.1f, Rgb.hex(0x9FF6FF), 0.9f, Shape.GLOW, add = true)
                    if (hitSoundT <= 0f) { fb.sound("freeze", 0.35f, 1.8f); hitSoundT = 0.08f }
                }
                ArenaEvents.FLAME -> {
                    for (q in 0 until if (v > 0f) 3 else 1) {
                        val c = if (particles.rand() < 0.5f) Rgb.hex(0xFFB347) else Rgb.hex(0xFF5A1F)
                        particles.spawn(x + (particles.rand() - 0.5f) * 0.4f, 0.7f, z, (particles.rand() - 0.5f) * 2.2f, 0.6f + particles.rand(), -4.5f - particles.rand() * 2f,
                            0.45f, 0.25f, 0.75f, c, 0.85f, Shape.GLOW, add = true)
                    }
                }
                ArenaEvents.STRIKE_INCOMING -> {
                    missiles.add(Missile(x, z, 0f))
                    fb.sound("whoosh", 0.7f, 0.8f)
                }
                ArenaEvents.STRIKE_HIT -> {
                    particles.burst(x, 0.6f, z, 34, 7f, 0.8f, 0.4f, 0.05f, Rgb.hex(0xFFB347), Shape.GLOW, gravity = 0f, add = true)
                    particles.burst(x, 0.6f, z, 12, 1.8f, 1.4f, 0.9f, 2.4f, Rgb(0.35f, 0.3f, 0.38f), Shape.SMOKE, gravity = 0.6f, alpha = 0.75f)
                    particles.burst(x, 0.6f, z, 16, 6f, 1f, 0.12f, 0.06f, Rgb.hex(0xFFE36B), Shape.SPARK, gravity = -9f, add = true)
                    particles.spawn(x, 0.3f, z, 0f, 0f, 0f, 0.5f, 0.6f, 6.5f, Rgb.hex(0xFFE36B), 0.9f, Shape.RING, add = true)
                    decals.splat(x, z, 2.4f, Rgb(0.12f, 0.1f, 0.12f), 3.5f, 1f)
                    cam.addShake(0.75f)
                    hitStop = 0.04f
                    fb.sound("hero_explode", 1f); fb.haptic(ArenaFeedback.H_HEAVY)
                }
                ArenaEvents.FREEZE_ALL -> {
                    freezeFlash = 1f
                    for (q in 0 until 60) particles.spawn((particles.rand() - 0.5f) * 11f, 4f + particles.rand() * 4f, oz - 4f - particles.rand() * 26f, 0f, -2.5f, 0f, 1.6f, 0.14f, 0.1f, Rgb.hex(0xE6FBFF), 0.9f, Shape.SPARK, add = true)
                    fb.sound("freeze", 1f, 0.8f); fb.haptic(ArenaFeedback.H_MEDIUM)
                    fb.cue(ArenaFeedback.CUE_POWER, com.ngstudio.crowdrush.sim.PowerUp.FREEZE.ordinal)
                }
                ArenaEvents.REPAIR -> {
                    repairGlow = 1f; shieldFlash = 1f
                    particles.burst(arena.blasterX, 1f, oz, 30, 3f, 1f, 0.16f, 0.03f, Rgb.hex(0x7CFFB0), Shape.SPARK, gravity = 3f, add = true)
                    fb.sound("unlock", 0.9f, 1.1f); fb.haptic(ArenaFeedback.H_MEDIUM)
                    fb.cue(ArenaFeedback.CUE_POWER, com.ngstudio.crowdrush.sim.PowerUp.REPAIR.ordinal)
                }
                ArenaEvents.FRENZY -> if (v > 0f) {
                    particles.burst(arena.blasterX, 1.2f, oz, 24, 4f, 0.8f, 0.18f, 0.03f, Rgb.hex(0xFF7A1A), Shape.SPARK, gravity = -2f, add = true)
                    fb.sound("fever_start", 0.8f, 1.2f); fb.haptic(ArenaFeedback.H_MEDIUM)
                    fb.cue(ArenaFeedback.CUE_POWER, com.ngstudio.crowdrush.sim.PowerUp.FRENZY.ordinal)
                } else fb.cue(ArenaFeedback.CUE_POWER_END, com.ngstudio.crowdrush.sim.PowerUp.FRENZY.ordinal)
                ArenaEvents.TITAN_GROW -> {
                    particles.spawn(x, 0.4f, z, 0f, 0f, 0f, 0.5f, 0.6f, 3.5f, Pal.GOLD, 0.9f, Shape.RING, add = true)
                    fb.sound("multiply_burst", 0.7f, 0.7f)
                }
                ArenaEvents.HOOP_PASS -> {
                    combo++; comboTimer = 0.7f
                    particles.spawn(x + (particles.rand() - 0.5f) * 2f, 1.2f, z, 0f, 1.6f, 0f, 0.5f, 0.32f, 0.05f, Rgb(0.85f, 1f, 1f), 0.9f, Shape.SPARK, add = true)
                    if (hoopSoundT <= 0f) {
                        fb.sound("hoop_pass", 0.32f, (0.9f + min(combo, 40) * 0.012f))
                        hoopSoundT = 0.07f
                    }
                    if (combo == 50 || combo == 150 || combo == 400) fb.cue(ArenaFeedback.CUE_COMBO, combo)
                }
                ArenaEvents.MULTIPLY -> {}
                ArenaEvents.BUMPER -> {
                    particles.spawn(x, 0.5f, z, 0f, 0f, 0f, 0.35f, 0.6f, 1.6f, Pal.GOLD, 0.8f, Shape.RING, add = true)
                    fb.sound("bumper_hit", 0.45f, 0.95f + particles.rand() * 0.2f)
                }
                ArenaEvents.FORT_HIT, ArenaEvents.BOSS_HIT -> {
                    fortWobble = 1f
                    dmgAccum += v
                    if (particles.rand() < 0.4f) particles.burst(x, 1.2f, z, 2, 3f, 0.6f, 0.09f, 0.04f, faction.stone, Shape.CONFETTI, spinV = 10f)
                    // loot juice: coins pop out of the walls as they take damage (visual only; rewards are paid at the end)
                    if (particles.rand() < (if (low) 0.08f else 0.16f)) particles.spawn(x + (particles.rand() - 0.5f) * 1.5f, 2.2f, z + 0.8f, (particles.rand() - 0.5f) * 3f, 6f + particles.rand() * 3f, 2.5f,
                        1.1f, 0.3f, 0.26f, Rgb.WHITE, 1f, Shape.COIN, gravity = -12f)
                    if (hitSoundT <= 0f) { fb.sound("fort_hit", 0.4f, 0.9f + particles.rand() * 0.2f); hitSoundT = 0.09f }
                    if (hapticT <= 0f) { fb.haptic(ArenaFeedback.H_TICK); hapticT = 0.12f }
                }
                ArenaEvents.FORT_CRACK -> {
                    particles.burst(arena.fortX, 2.5f, oz + Geo.FORT_Z, 14, 5f, 1.2f, 0.22f, 0.1f, faction.stone, Shape.CONFETTI, spinV = 12f)
                    particles.burst(arena.fortX, 2f, oz + Geo.FORT_Z + 1f, 6, 1.5f, 1.4f, 0.8f, 1.8f, Rgb(0.95f, 0.9f, 0.9f), Shape.SMOKE, gravity = 0f, alpha = 0.6f)
                    cam.addShake(0.35f)
                    fb.sound("fort_crack", 0.8f)
                    fb.haptic(ArenaFeedback.H_MEDIUM)
                    if (v >= 2f) for (s in floatArrayOf(-1f, 1f)) spawnDebris(arena.fortX + s * 2.4f, 4.6f, oz + Geo.FORT_Z, 6, faction.roofColor)
                }
                ArenaEvents.FORT_DOWN, ArenaEvents.BOSS_DOWN -> {
                    val bx = if (e.type[k] == ArenaEvents.BOSS_DOWN) x else arena.fortX
                    val bz = if (e.type[k] == ArenaEvents.BOSS_DOWN) z else oz + Geo.FORT_Z
                    spawnDebris(bx, 2f, bz, 22, faction.wall)
                    particles.burst(bx, 1.5f, bz, 14, 2.2f, 1.8f, 1.0f, 2.6f, Rgb(1f, 0.95f, 0.95f), Shape.SMOKE, gravity = 0.5f, alpha = 0.7f)
                    particles.burst(bx, 3f, bz, 60, 9f, 2.2f, 0.16f, 0.12f, Pal.GOLD, Shape.CONFETTI, gravity = -6f, spinV = 14f)
                    particles.burst(bx, 3f, bz, 40, 8f, 2.2f, 0.16f, 0.12f, Pal.PINK, Shape.CONFETTI, gravity = -6f, spinV = 14f)
                    particles.burst(bx, 3f, bz, 30, 7f, 1.8f, 0.3f, 0.25f, Rgb.WHITE, Shape.COIN, gravity = -9f)
                    particles.spawn(bx, 0.4f, bz, 0f, 0f, 0f, 0.6f, 1f, 9f, Rgb.WHITE, 0.9f, Shape.RING, add = true)
                    cam.addShake(1.1f)
                    slowmo = 0.7f
                    hitStop = 0.06f
                    fb.sound("fort_collapse", 1f)
                    fb.haptic(ArenaFeedback.H_HEAVY)
                }
                ArenaEvents.HERO_READY -> { fb.sound("hero_ready", 0.8f); fb.haptic(ArenaFeedback.H_LIGHT); fb.cue(ArenaFeedback.CUE_HERO_READY) }
                ArenaEvents.HERO_LAUNCH -> {
                    particles.spawn(x, 0.4f, oz - 1.2f, 0f, 0f, 0f, 0.5f, 0.6f, 3.5f, Pal.GOLD, 0.9f, Shape.RING, add = true)
                    particles.burst(x, 0.8f, oz - 1.3f, 20, 4f, 0.7f, 0.2f, 0.02f, Pal.GOLD, Shape.SPARK, gravity = -2f, add = true)
                    cam.addShake(0.3f)
                    fb.sound("hero_launch", 0.9f)
                    fb.haptic(ArenaFeedback.H_MEDIUM)
                }
                ArenaEvents.HERO_EXPLODE, ArenaEvents.TURRET_BLAST -> {
                    val big = e.type[k] == ArenaEvents.HERO_EXPLODE
                    particles.burst(x, 0.6f, z, if (big) 30 else 14, if (big) 6f else 4f, 0.8f, 0.35f, 0.05f, Rgb.hex(0xFFB347), Shape.GLOW, gravity = 0f, add = true)
                    particles.burst(x, 0.6f, z, if (big) 10 else 5, 1.5f, 1.2f, 0.8f, 2f, Rgb(0.4f, 0.35f, 0.45f), Shape.SMOKE, gravity = 0.5f, alpha = 0.7f)
                    particles.spawn(x, 0.3f, z, 0f, 0f, 0f, 0.5f, 0.6f, if (big) 7f else 3.5f, Rgb.hex(0xFFE36B), 0.9f, Shape.RING, add = true)
                    decals.splat(x, z, if (big) 2.4f else 1.2f, Rgb(0.2f, 0.15f, 0.2f), 3f, 1f)
                    cam.addShake(if (big) 0.7f else 0.35f)
                    fb.sound(if (big) "hero_explode" else "fort_hit", if (big) 1f else 0.6f)
                    fb.haptic(if (big) ArenaFeedback.H_HEAVY else ArenaFeedback.H_LIGHT)
                }
                ArenaEvents.FREEZE -> {
                    particles.spawn(x, 0.5f, z, 0f, 0.8f, 0f, 0.8f, 0.25f, 0.05f, Rgb.hex(0xCFF8FF), 1f, Shape.SPARK, add = true)
                    if (grumpSoundT <= 0f) { fb.sound("freeze", 0.45f); grumpSoundT = 0.3f }
                }
                ArenaEvents.SHIELD_HIT -> {
                    shieldFlash = 1f
                    particles.burst(x, 0.5f, oz - 0.3f, 6, 2.5f, 0.5f, 0.12f, 0.02f, Rgb.hex(0x9FEFFF), Shape.SPARK, add = true)
                    fb.sound("shield_hit", 0.6f, 0.9f + particles.rand() * 0.2f)
                    if (hapticT <= 0f) { fb.haptic(ArenaFeedback.H_LIGHT); hapticT = 0.15f }
                    fb.cue(ArenaFeedback.CUE_SHIELD_HIT)
                    cam.addShake(0.18f)
                }
                ArenaEvents.SHIELD_BREAK -> {
                    particles.burst(x, 1f, oz, 40, 6f, 1.2f, 0.2f, 0.05f, Rgb.hex(0xBDF4FF), Shape.SPARK, add = true)
                    fb.sound("shield_break", 1f); fb.haptic(ArenaFeedback.H_HEAVY); cam.addShake(0.8f)
                }
                ArenaEvents.FEVER_START -> { fb.sound("fever_start", 0.9f); fb.cue(ArenaFeedback.CUE_FEVER, 1); fb.haptic(ArenaFeedback.H_MEDIUM) }
                ArenaEvents.FEVER_END -> fb.cue(ArenaFeedback.CUE_FEVER, 0)
                ArenaEvents.BOSS_STOMP -> {
                    decals.splat(x, z, 1.2f, Rgb.WHITE, 0.6f, 2f, growTo = 3.2f)
                    particles.burst(x, 0.3f, z, 14, 4f, 1.0f, 0.7f, 1.6f, Rgb(0.9f, 0.85f, 0.8f), Shape.SMOKE, gravity = 0f, alpha = 0.6f)
                    cam.addShake(0.8f)
                    fb.sound("boss_stomp", 1f); fb.haptic(ArenaFeedback.H_HEAVY)
                }
                ArenaEvents.BOSS_ROAR -> { fb.sound("boss_roar", 0.9f); cam.addShake(0.3f) }
                ArenaEvents.BOSS_SHIELD -> { fb.sound("freeze", 0.8f, 0.7f); fb.cue(ArenaFeedback.CUE_BOSS_SHIELD) }
                ArenaEvents.WAVE -> {
                    gateTimer = 2.2f
                    if (waveSoundT <= 0f) { fb.sound("wave_horn", 0.5f); waveSoundT = 4f; fb.cue(ArenaFeedback.CUE_WAVE) }
                }
                ArenaEvents.BRUTE_SPAWN -> { fb.sound("boss_stomp", 0.5f, 1.3f); fb.cue(ArenaFeedback.CUE_BRUTE) }
                ArenaEvents.WARLORD_SPAWN -> {
                    particles.burst(x, 1.2f, z, 16, 3f, 1.4f, 0.9f, 2.2f, Rgb(0.95f, 0.9f, 0.85f), Shape.SMOKE, gravity = 0f, alpha = 0.6f)
                    cam.addShake(0.5f)
                    fb.sound("boss_roar", 1f, 0.85f); fb.haptic(ArenaFeedback.H_MEDIUM); fb.cue(ArenaFeedback.CUE_WARLORD)
                }
                ArenaEvents.WARLORD_RALLY -> {
                    particles.spawn(x, 0.4f, z, 0f, 0f, 0f, 0.6f, 1f, 6f, WARLORD_GOLD, 0.8f, Shape.RING, add = true)
                    fb.sound("wave_horn", 0.6f, 0.8f)
                }
                ArenaEvents.WARLORD_SLAM -> {
                    decals.splat(x, z, 1.4f, Rgb.WHITE, 0.6f, 2f, growTo = 3.6f)
                    particles.burst(x, 0.4f, z, 18, 4.5f, 1.0f, 0.8f, 1.8f, Rgb(0.9f, 0.85f, 0.8f), Shape.SMOKE, gravity = 0f, alpha = 0.6f)
                    cam.addShake(1.0f)
                    fb.sound("boss_stomp", 1f, 0.8f); fb.haptic(ArenaFeedback.H_HEAVY)
                }
                ArenaEvents.WARLORD_DOWN -> {
                    spawnDebris(x, 2f, z, 14, WARLORD_GOLD)
                    particles.burst(x, 2.5f, z, 50, 8f, 2f, 0.16f, 0.12f, Pal.GOLD, Shape.CONFETTI, gravity = -6f, spinV = 14f)
                    particles.burst(x, 2.5f, z, 24, 7f, 1.8f, 0.3f, 0.25f, Rgb.WHITE, Shape.COIN, gravity = -9f)
                    particles.spawn(x, 0.4f, z, 0f, 0f, 0f, 0.6f, 1f, 8f, Rgb.WHITE, 0.9f, Shape.RING, add = true)
                    cam.addShake(0.9f)
                    fb.sound("boss_roar", 0.9f, 1.25f); fb.haptic(ArenaFeedback.H_HEAVY); fb.cue(ArenaFeedback.CUE_WARLORD_DOWN)
                }
                ArenaEvents.STAGE_CLEAR -> { fb.sound("stage_clear", 0.9f); fb.cue(ArenaFeedback.CUE_STAGE_CLEAR, arena.stageIndex) }
                ArenaEvents.STAGE_START -> { fb.cue(ArenaFeedback.CUE_STAGE_START, v.toInt()); if (v > 0f) fb.sound("go_horn", 0.7f) }
                ArenaEvents.ADVANCE -> fb.sound("whoosh", 0.7f)
                ArenaEvents.VICTORY -> if (!reported) { reported = true; fb.cue(ArenaFeedback.CUE_VICTORY) }
                ArenaEvents.DEFEAT -> { reported = false; fb.cue(ArenaFeedback.CUE_DEFEAT) }
                ArenaEvents.CRATE_HIT -> {
                    particles.burst(x, 0.8f, z, 2, 2.5f, 0.5f, 0.08f, 0.04f, Rgb.hex(0xC9925A), Shape.CONFETTI, spinV = 10f)
                    if (hitSoundT <= 0f) { fb.sound("fort_hit", 0.3f, 1.2f); hitSoundT = 0.08f }
                }
                ArenaEvents.CRATE_BREAK -> {
                    spawnDebris(x, 0.8f, z, 8, Rgb.hex(0xE8C99A))
                    particles.burst(x, 0.8f, z, 8, 2f, 0.8f, 0.4f, 0.9f, Rgb.WHITE, Shape.SMOKE, gravity = 0f, alpha = 0.6f)
                    fb.sound("fort_crack", 0.7f, 1.2f); fb.haptic(ArenaFeedback.H_MEDIUM)
                }
                ArenaEvents.GATE_UNLOCK -> {
                    particles.burst(x, 1.2f, z, 24, 4f, 0.9f, 0.22f, 0.03f, Pal.GOLD, Shape.SPARK, gravity = -2f, add = true)
                    fb.sound("unlock", 0.8f); fb.cue(ArenaFeedback.CUE_GATE_UNLOCK)
                }
                ArenaEvents.GRUMP_GATE_BREAK -> {
                    particles.burst(x, 1.2f, z, 24, 4f, 0.9f, 0.16f, 0.05f, coral, Shape.CONFETTI, spinV = 12f)
                    fb.sound("fort_crack", 0.8f, 1.1f); fb.haptic(ArenaFeedback.H_MEDIUM)
                }
                ArenaEvents.VAULT_COIN -> {
                    particles.spawn(x, 1f, z, (particles.rand() - 0.5f) * 2f, 5f, 0f, 0.7f, 0.26f, 0.2f, Rgb.WHITE, 1f, Shape.COIN, gravity = -9f)
                    if (coinSoundT <= 0f) { fb.sound("coin_single", 0.35f, 0.95f + particles.rand() * 0.3f); coinSoundT = 0.07f }
                }
                ArenaEvents.TURRET_FIRE -> { particles.burst(x, 1f, z, 5, 1.2f, 0.6f, 0.3f, 0.7f, Rgb(0.9f, 0.9f, 0.9f), Shape.SMOKE, gravity = 0f, alpha = 0.6f); fb.sound("whoosh", 0.4f, 1.4f) }
                ArenaEvents.BURST, ArenaEvents.MEGA -> {
                    particles.burst(x, 1f, z, 18, 3.5f, 0.8f, 0.2f, 0.03f, Pal.GOLD, Shape.SPARK, gravity = -2f, add = true)
                    fb.sound("multiply_burst", 0.6f)
                }
                ArenaEvents.TOLL, ArenaEvents.DIVIDE -> {
                    particles.spawn(x + (particles.rand() - 0.5f) * 2f, 1.2f, z, 0f, 1.2f, 0f, 0.4f, 0.25f, 0.05f, Rgb.hex(0xFF5A6E), 0.9f, Shape.SPARK, add = true)
                }
                ArenaEvents.SAW_KILL -> {}
            }
        }
        e.clear()
        // aggregated damage numbers
        dmgTimer -= 0.016f
        if (dmgAccum > 0f && dmgTimer <= 0f) {
            val target = arena.boss
            val tx = target?.x ?: arena.fortX
            val tz = (target?.z ?: Geo.FORT_Z) + stageZ(arena.stageIndex)
            floatTexts.add(FloatText("-" + TextAtlas.compact(dmgAccum.toInt().coerceAtLeast(1)), tx + (particles.rand() - 0.5f) * 2f, 4.2f, tz + 1f, 0.8f, 0.55f, Rgb.hex(0xFFE14D)))
            dmgAccum = 0f; dmgTimer = 0.22f
        }
        fortWobble = max(0f, fortWobble - 0.05f)
    }

    /** Muzzle offsets (x, y, z) relative to the cannon for each barrel of the equipped type. */
    private val muzzles: FloatArray = Cannons.muzzles(cos.vehicle).also { m -> for (i in m.indices) m[i] *= BLASTER_VIS }
    private val vehicleWheels = Cannons.wheels(cos.vehicle)
    private val vehicleHover = Cannons.hover(cos.vehicle) * BLASTER_VIS
    private val isHeli = cos.vehicle.cls == com.ngstudio.crowdrush.sim.VehicleClass.HELI
    private var heliRoll = 0f

    private fun muzzleFlash(bx: Float, oz: Float, big: Boolean) {
        val plasma = arena.cannon == CannonType.PLASMA
        val flashCol = if (plasma) Rgb.hex(0x6CF6FF) else Rgb.hex(0xFFD27A)
        var m = 0
        while (m < muzzles.size) {
            val mx = bx + muzzles[m]; val my = muzzles[m + 1]; val mz = oz + 0.3f + muzzles[m + 2]
            particles.spawn(mx, my, mz, 0f, 0f, -2f, 0.09f, if (big) 1.1f else 0.55f, if (big) 1.6f else 0.8f, flashCol, 0.95f, Shape.GLOW, add = true)
            if (!low || big) particles.spawn(mx, my, mz, (particles.rand() - 0.5f) * 0.6f, 0.9f, -1.6f, 0.5f, 0.2f, if (big) 1.2f else 0.55f, Rgb(0.8f, 0.8f, 0.85f), 0.35f, Shape.SMOKE)
            m += 3
        }
    }

    private fun voltHeroZ(): Float {
        val p = arena.jellies
        for (i in 0 until p.n) if (p.kind[i].toInt() == UnitPool.Kinds.HERO && p.sub[i].toInt() == HeroType.VOLT.ordinal) return p.z[i] + stageZ(arena.stageIndex)
        return stageZ(arena.stageIndex) - 6f
    }

    /** Jagged lightning bolt made of short-lived additive sparks. */
    private fun lightning(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float) {
        val dx = x1 - x0; val dy = y1 - y0; val dz = z1 - z0
        val len = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
        val steps = (len / 0.3f).toInt().coerceIn(3, 24)
        for (k in 0..steps) {
            val t = k / steps.toFloat()
            val j = if (k == 0 || k == steps) 0f else 0.35f
            particles.spawn(x0 + dx * t + (particles.rand() - 0.5f) * j, y0 + dy * t + (particles.rand() - 0.5f) * j, z0 + dz * t + (particles.rand() - 0.5f) * j,
                0f, 0f, 0f, 0.14f, 0.22f, 0.12f, if (k % 2 == 0) Rgb.hex(0xE8FDFF) else Rgb.hex(0x6CF6FF), 1f, Shape.GLOW, add = true)
        }
    }

    private fun updateMissiles(dt: Float) {
        val it = missiles.iterator()
        val oz = stageZ(arena.stageIndex)
        while (it.hasNext()) {
            val m = it.next()
            m.t += dt / Arena.STRIKE_FLIGHT
            if (m.t >= 1f) { it.remove(); continue }
            val (mx, my, mz) = missilePos(m, oz)
            particles.spawn(mx, my, mz, 0f, 0.3f, 0f, 0.45f, 0.25f, 0.7f, Rgb(0.7f, 0.68f, 0.72f), 0.5f, Shape.SMOKE)
            particles.spawn(mx, my, mz, 0f, 0f, 0f, 0.06f, 0.5f, 0.3f, Rgb.hex(0xFFB347), 1f, Shape.GLOW, add = true)
        }
    }

    private fun missilePos(m: Missile, oz: Float): Triple<Float, Float, Float> {
        val t = m.t
        val sx = m.tx + 4f; val sy = 16f; val sz = oz + m.tz + 9f
        val ex = m.tx; val ey = 0.4f; val ez = oz + m.tz
        return Triple(sx + (ex - sx) * t, sy + (ey - sy) * t * t, sz + (ez - sz) * t)
    }

    private fun spawnDebris(x: Float, y: Float, z: Float, n: Int, c: Rgb) {
        for (i in 0 until n) {
            val a = particles.rand() * 6.28f
            val sp = 2f + particles.rand() * 5f
            debris.add(Debris(x + (particles.rand() - 0.5f) * 2f, y + particles.rand(), z, cos(a) * sp, 4f + particles.rand() * 6f, sin(a) * sp * 0.6f + 1.5f,
                particles.rand() * 6f, particles.rand() * 6f, (particles.rand() - 0.5f) * 12f, 0.6f + particles.rand() * 0.8f, c.scale(0.85f + particles.rand() * 0.25f), 2.5f + particles.rand()))
        }
        if (debris.size > 90) debris.subList(0, debris.size - 90).clear()
    }

    private fun updateDebris(dt: Float) {
        val it = debris.iterator()
        while (it.hasNext()) {
            val d = it.next()
            d.life -= dt
            if (d.life <= 0f) { it.remove(); continue }
            d.vy -= 18f * dt
            d.x += d.vx * dt; d.y += d.vy * dt; d.z += d.vz * dt
            d.rx += d.spin * dt; d.ry += d.spin * 0.7f * dt
            if (d.y < 0.2f) { d.y = 0.2f; d.vy = -d.vy * 0.35f; d.vx *= 0.6f; d.vz *= 0.6f; d.spin *= 0.6f }
        }
    }

    private fun updateFloatTexts(dt: Float) {
        val it = floatTexts.iterator()
        while (it.hasNext()) {
            val t = it.next()
            t.life -= dt
            t.y += dt * 1.6f
            if (t.life <= 0f) it.remove()
        }
    }

    private fun ambient(dt: Float) {
        ambientT -= dt
        if (ambientT > 0f) return
        ambientT = 0.12f
        val cz = camZ - 10f
        val x = (particles.rand() - 0.5f) * 26f
        val z = cz + (particles.rand() - 0.5f) * 34f
        when (theme.ambient) {
            Ambient.PETALS -> particles.spawn(x, 9f, z, 0.6f, -1.2f, 0.3f, 6f, 0.14f, 0.12f, Rgb.hex(0xFFB8DC), 0.9f, Shape.CONFETTI, spinV = 3f)
            Ambient.SNOW -> particles.spawn(x, 10f, z, 0.3f, -1.4f, 0f, 7f, 0.12f, 0.1f, Rgb.WHITE, 0.95f, Shape.DOT)
            Ambient.LEAVES -> particles.spawn(x, 9f, z, 0.8f, -1f, 0f, 7f, 0.16f, 0.14f, Rgb.hex(0x6FD27A), 0.9f, Shape.CONFETTI, spinV = 4f)
            Ambient.EMBERS -> particles.spawn(x, 0f, z, 0.2f, 1.6f, 0f, 4f, 0.1f, 0.02f, Rgb.hex(0xFF9A3C), 1f, Shape.GLOW, add = true)
            Ambient.SPARKS -> particles.spawn(x, 6f, z, 0f, -0.5f, 0f, 4f, 0.12f, 0.04f, Rgb.hex(0x3DE8FF), 0.9f, Shape.SPARK, add = true)
            Ambient.SPORES -> particles.spawn(x, 0.5f, z, 0.2f, 0.6f, 0f, 6f, 0.1f, 0.08f, Rgb.hex(0x9EF7FF), 0.9f, Shape.GLOW, add = true)
            Ambient.CONFETTI -> particles.spawn(x, 9f, z, 0.4f, -1.5f, 0f, 6f, 0.13f, 0.13f, Pal.GOLD.mix(Pal.SKY, particles.rand()), 1f, Shape.CONFETTI, spinV = 5f)
            Ambient.SPARKLES -> particles.spawn(x, 3f + particles.rand() * 4f, z, 0f, 0.1f, 0f, 2f, 0.22f, 0.02f, Rgb.hex(0xFFF3B0), 0.9f, Shape.SPARK, add = true)
            Ambient.STARS -> particles.spawn(x * 2f, 8f + particles.rand() * 4f, z - 20f, 0f, 0f, 0f, 3f, 0.2f, 0.05f, Rgb.WHITE, 0.9f, Shape.SPARK, add = true)
            Ambient.BUBBLES -> particles.spawn(x, 0f, z, 0f, 0.8f, 0f, 4f, 0.08f, 0.16f, Rgb.hex(0xCFF4FF), 0.7f, Shape.RING)
        }
    }

    // ================================================================= draw
    fun draw() {
        bank.clearAll()
        flats.clear(); glowFlats.clear(); texts.clear(); partA.clear(); partAdd.clear()

        kit.begin3D()
        kit.drawSky(light)

        // ground layers
        kit.beginGround(cam, light)
        kit.groundPattern(theme.terrainPattern, theme.terrainA, theme.terrainB); terrainDraw.draw()
        kit.groundPattern(theme.liquidPattern, theme.liquidA, theme.liquidB); liquidDraw.draw()
        kit.groundPattern(theme.trackPattern, theme.trackA, theme.trackB); trackDraw.draw()

        // static lit dressing
        kit.beginLit(cam, light, gloss = 0.12f, sss = 0f)
        // draw only the scenery slices the camera can see
        val far = camZ - (if (arena.phase == Phase.VICTORY) 80f else 64f)
        val near = camZ + 14f
        for ((z0, z1, d) in litChunks) if (z1 >= far && z0 <= near) d.draw()

        fillActors()
        drawLitBatches()

        // decals (shadows, splats, goo) then glows
        decals.emit(flats)
        kit.drawFlat(cam, flats)
        kit.drawFlat(cam, glowFlats, additive = true)

        drawTransparent()

        particles.emit(partA, partAdd)
        kit.drawParticles(cam, partA, partAdd)

        fillTexts()
        kit.drawText(cam, texts)
    }

    private val matteBatches by lazy {
        arrayOf(fKeep, fTower, fGate, fFlag, fRubble, bank.debris, bank.crate, bank.fanBase, bank.fanRotor,
            bank.sweeperHub, bank.sweeperBar, bank.saw, bank.turret, bank.vaultBase, bank.wheel, bank.hoopPost, bank.hoopBeam)
    }

    private fun drawLitBatches() {
        // opaque, matte things
        kit.litMaterial(0.15f, 0f)
        for (b in matteBatches) b.draw()
        // glossy plastic / candy
        kit.litMaterial(0.55f, 0.1f)
        bank.bumper.draw()
        // cannon: painted metal with a soft ink edge
        kit.litMaterial(0.5f, 0f, edge = 0.25f)
        bank.vehicleBody(cos.blaster, cos.vehicle).draw()
        bank.rotor.draw()
        bank.ball.draw()
        val b = arena.boss
        kit.litMaterial(0.55f, 0.1f, edge = 0.3f)
        if (b != null) { bank.bossBody(b.spec.style).draw(); bank.bossArm(b.spec.style).draw() }
        // characters: satin uniforms with a cartoon ink edge
        kit.litMaterial(0.32f, 0.08f, edge = 0.42f)
        fGrump.draw(); fGrumpLo.draw(); fGrumpMini.draw(); fGrumpArmor.draw(); fBrute.draw(); fWarlord.draw()
        kit.litMaterial(0.38f, 0.1f, edge = 0.42f)
        bank.jellyHi(cos.jelly.hat).draw(); bank.jellyLo(cos.jelly.hat).draw(); bank.troopMini.draw()
        for (t in HeroType.entries.indices) bank.hero(t).draw()

    }

    private fun drawTransparent() {
        kit.beginTransparent()
        // hoop energy panels: tinted glass with glow
        kit.cull(false)
        kit.litMaterial(0.6f, 0f, 0.42f)
        bank.hoopPanel.draw()
        // glass: dome, vault, shield bubble
        kit.cull(true)
        kit.litMaterial(1f, 0f, 0.28f)
        bank.vaultGlass.draw()
        if (shieldFlash > 0.01f) {
            kit.litMaterial(1f, 0f, 0.35f * shieldFlash)
            bank.shieldBubble.draw()
        }
        kit.endTransparent()
    }

    // ---------------------------------------------------------------- actors
    private fun fillActors() {
        val a = arena
        val si = a.stageIndex
        val oz = stageZ(si)
        val dz = if (a.phase == Phase.ADVANCE) camZ - oz else 0f

        // blaster
        val bx = a.blasterX
        wheelSpin += (bx - lastBlasterX) / 0.27f
        lastBlasterX = bx
        val bz = oz + 0.3f + dz
        val recoil = a.blasterRecoil
        val sq = 1f + recoil * 0.06f
        val skin = cos.blaster
        val glow = (if (a.heroReady) 0.12f + 0.12f * sin(time * 8f) else 0f) + frenzyGlow * (0.12f + 0.1f * sin(time * 20f))
        // recoil kicks the cannon back a touch
        val vb = bank.vehicleBody(skin, cos.vehicle)
        if (isHeli) {
            // helicopters hover over the rail, bob and bank into their slide
            val vel = (bx - lastBlasterX2) / 0.016f
            lastBlasterX2 = bx
            heliRoll += ((-vel * 0.04f).coerceIn(-0.35f, 0.35f) - heliRoll) * 0.15f
            val hy = vehicleHover + sin(time * 2.4f) * 0.08f
            val h = heliRoll * 0.5f
            LitInstance.put(vb, bx, hy, bz + recoil * 0.1f, BLASTER_VIS, 0f, 0f, sin(h), cos(h), flash = glow, emi = frenzyGlow * 0.25f)
            val ry = time * 28f * 0.5f
            LitInstance.put(bank.rotor, bx, hy + 1.22f * BLASTER_VIS, bz + 0.15f * BLASTER_VIS, BLASTER_VIS * 0.78f, 0f, sin(ry), 0f, cos(ry))
            ParticleField.sprite(partA, bx, hy + 1.22f * BLASTER_VIS, bz + 0.15f * BLASTER_VIS, 2.1f, Rgb(0.85f, 0.88f, 0.95f), 0.12f, Shape.RING)
        } else {
            LitInstance.putYaw(vb, bx, 0f, bz + recoil * 0.12f, BLASTER_VIS, 0f, sx = 1f / sq, sy = sq, sz = 1f / sq, flash = glow,
                emi = frenzyGlow * 0.25f)
        }
        if (frenzyGlow > 0.01f) ParticleField.sprite(partAdd, bx, 1.2f, bz - 0.4f, 3.2f, Rgb.hex(0xFF7A1A), 0.28f * frenzyGlow)
        if (repairGlow > 0.01f) ParticleField.sprite(partAdd, bx, 1f, bz, 4f, Rgb.hex(0x7CFFB0), 0.35f * repairGlow)
        // airstrike missiles in flight
        for (m in missiles) {
            val (mx, my, mz) = missilePos(m, oz)
            LitInstance.putYaw(bank.ball, mx, my, mz, 1.3f, 0f)
            DecalField.put(glowFlats, m.tx, 0.05f, oz + m.tz, 0f, 2.6f * (0.4f + m.t * 0.6f), 2.6f * (0.4f + m.t * 0.6f), 2f, 0f, Rgb.hex(0xFF5A3C), 0.8f)
        }
        val ws = Cannons.wheelScale(cos.vehicle)
        var wi = 0
        while (wi < vehicleWheels.size) {
            val sx = vehicleWheels[wi]; val wz = vehicleWheels[wi + 1]; wi += 2
            val h = wheelSpin * 0.5f / ws
            LitInstance.put(bank.wheel, bx + sx * BLASTER_VIS, 0.26f * BLASTER_VIS * ws, bz + recoil * 0.12f + wz * BLASTER_VIS, BLASTER_VIS * ws, sin(h), 0f, 0f, cos(h), tr = skin.wheel.r, tg = skin.wheel.g, tb = skin.wheel.b, ta = 1f)
        }
        shadow(bx, bz, if (isHeli) 2.6f else 2.2f, if (isHeli) 0.3f else 0.45f)
        shieldFlash = max(0f, shieldFlash - 0.04f)
        if (shieldFlash > 0.01f) LitInstance.putYaw(bank.shieldBubble, bx, -0.6f, bz, 3.2f, 0f, tint = Rgb.hex(0x8FE9FF), tintAmt = 1f, emi = 0.6f)
        // danger stripes flash in front of the rail when enemies get close (spec C6)
        if (a.phase == Phase.PLAY) {
            var closest = -99f
            val g = a.grumps
            for (i in 0 until g.n) if (g.hp[i] > 0f && g.z[i] > closest) closest = g.z[i]
            if (closest > -7.5f) {
                val pulse = 0.35f + 0.3f * (0.5f + 0.5f * sin(time * 12f))
                DecalField.put(flats, 0f, 0.035f, bz - 1.6f, 0f, 5.1f, 0.55f, 5f, 0f, Rgb.WHITE, pulse * ((closest + 7.5f) / 3f).coerceIn(0.3f, 1f))
            }
        }
        // aim guide while firing
        if (a.firing && a.phase == Phase.PLAY) {
            for (k in 1..6) DecalField.put(flats, bx, 0.03f, bz - 1.2f - k * 0.9f, 0f, 0.09f, 0.09f, 3f, 0f, Rgb.WHITE, 0.45f - k * 0.06f)
        }

        // stages: forts / rubble / boss / vault
        for (i in bp.stages.indices) {
            val st = bp.stages[i]
            val sz = stageZ(i)
            if (i > si + 1) continue
            if (st.vaultSeconds > 0f) {
                LitInstance.putYaw(bank.vaultBase, 0f, 0f, sz + Geo.FORT_Z, 1f, 0f)
                LitInstance.putYaw(bank.vaultGlass, 0f, 0f, sz + Geo.FORT_Z, 1f, 0f)
                shadow(0f, sz + Geo.FORT_Z, 3.8f, 0.4f)
                continue
            }
            val f = st.fort
            if (f != null) {
                val alive = i > si || (i == si && a.fortAlive)
                if (alive) drawFort(f.x, sz + f.z, if (i == si) a.fortCrack else 0, if (i == si) a.fortFlash else 0f, i == si)
                else LitInstance.putYaw(fRubble, f.x, 0f, sz + f.z, 1f, 0f)
            }
        }
        val boss = a.boss
        if (boss != null && (boss.alive || boss.deathTime < 0.2f)) drawBoss(boss.x, oz + boss.z, boss)

        // hoops & props of the current (and next) stage
        drawHoops(a.hoops, oz, true)
        if (si + 1 < bp.stages.size) drawStaticHoops(si + 1)
        drawProps(oz)

        // units
        drawJellies(oz)
        drawGrumps(oz)

        // debris
        for (d in debris) {
            val hx = d.rx * 0.5f; val hy = d.ry * 0.5f
            val qx = sin(hx) * cos(hy); val qy = cos(hx) * sin(hy); val qz = sin(hx) * sin(hy); val qw = cos(hx) * cos(hy)
            LitInstance.put(bank.debris, d.x, d.y, d.z, d.s, qx, qy, qz, qw, tr = d.c.r, tg = d.c.g, tb = d.c.b, ta = 1f)
        }
    }

    private fun shadow(x: Float, z: Float, size: Float, alpha: Float) {
        val off = size * 0.38f
        DecalField.put(flats, x + shDx * off, 0.02f, z + shDz * off, shRot, size * 1.3f, size * 0.86f, 0f, 0f, Rgb.BLACK, alpha)
    }

    private fun drawFort(x: Float, z: Float, crack: Int, flash: Float, current: Boolean) {
        // the Warlord's banner shields the fort while he lives: a slow gold glow over the keep
        if (current && arena.warlordAlive) ParticleField.sprite(partAdd, x, 2.6f, z, 8.5f + 0.4f * sin(time * 3f), WARLORD_GOLD, 0.16f + 0.05f * sin(time * 3f))
        val w = fortWobble * 0.05f
        val sq = 1f - flash * 0.03f
        LitInstance.putYaw(fKeep, x, 0f, z, 1f, 0f, flash = flash * 0.35f, amp = w, type = 5f, phase = 0f, sx = 1f + flash * 0.02f, sy = sq)
        // portcullis drops into the ground while a wave marches out
        val open = if (current) gateOpen else 0f
        LitInstance.putYaw(fGate, x, -1.25f * open, z, 1f, 0f, flash = flash * 0.3f)
        if (current && open > 0.05f) DecalField.put(glowFlats, x, 0.05f, z + 1.6f, 0f, 1.3f, 0.9f, 3f, 0f, foeGlow, 0.45f * open)
        for (s in floatArrayOf(-1f, 1f)) {
            val lean = if (crack >= 2) 0.1f * s else 0f
            val h = lean * 0.5f
            LitInstance.put(fTower, x + s * 3.35f, 0f, z + 0.25f, 1f, 0f, 0f, sin(h), cos(h), flash = flash * 0.3f,
                sx = 1f, sy = if (crack >= 3) 0.86f else 1f, sz = 1f)
            shadow(x + s * 3.35f, z + 0.25f, 1.6f, 0.4f)
        }
        // the classic keep flies a flag; the other designs carry their own crown (dome, pagoda, spire, mast…)
        if (faction.roof == RoofStyle.SPIRE) LitInstance.putYaw(fFlag, x + 0.05f, 4.4f, z - 0.05f, 1.1f, 0f, type = 2f, amp = 1f, phase = 1f)
        shadow(x, z, 4.4f, 0.45f)
        // HP number on the plaque
        if (current && arena.fortAlive) {
            kit.text.add(texts, TextAtlas.compact(arena.fortHp.toInt()), x, 3.52f, z + 1.75f, 0.62f, 1f, 1f, 1f)
        }
    }

    private var lastCannonX = 0f
    private var trackAccum = 0f

    /** Wheel dust and tyre marks while the cannon slides along its rail (spec C5). */
    private fun cannonMotion(dt: Float) {
        val a = arena
        val bx = a.blasterX
        val d = bx - lastCannonX
        lastCannonX = bx
        if (dt <= 0f || a.phase == Phase.ADVANCE || isHeli) return
        val v = kotlin.math.abs(d) / dt
        if (v < 0.6f) return
        val bz = stageZ(a.stageIndex) + 0.3f
        val dir = if (d > 0f) -1f else 1f
        if (particles.rand() < min(1f, v * 0.12f)) {
            val wz = bz + (if (particles.rand() < 0.5f) -0.55f else 0.55f)
            particles.spawn(bx + dir * 0.95f, 0.25f, wz, dir * 1.2f, 0.7f, 0.3f, 0.55f, 0.2f, 0.7f, theme.trackA.mix(Rgb.WHITE, 0.35f), 0.55f, Shape.SMOKE, gravity = 0f)
        }
        trackAccum += kotlin.math.abs(d)
        while (trackAccum > 0.22f) {
            trackAccum -= 0.22f
            for (wz in floatArrayOf(-0.55f, 0.55f)) decals.splat(bx, bz + wz, 0.16f, theme.trackA.scale(0.55f), 2.2f, 0f)
        }
    }

    /** Coins arcing out of the fallen citadel during the victory pull-back (spec C7). */
    private fun coinFountain() {
        val z = stageZ(arena.stageIndex) + Geo.FORT_Z + 1f
        val x = arena.boss?.x ?: arena.fortX
        for (k in 0 until 2) particles.spawn(x + (particles.rand() - 0.5f) * 2f, 2.5f, z, (particles.rand() - 0.5f) * 4f, 9f + particles.rand() * 5f, 4f + particles.rand() * 3f,
            1.6f, 0.34f, 0.3f, Rgb.WHITE, 1f, Shape.COIN, gravity = -5f)
        if (particles.rand() < 0.3f) particles.spawn(x + (particles.rand() - 0.5f) * 3f, 3f, z, 0f, 2f, 0f, 0.6f, 0.4f, 0.05f, Pal.GOLD, 1f, Shape.SPARK, add = true)
    }

    /** Smoke, fire and sparks on the citadel as it takes damage (spec C3). */
    private fun fortFx(dt: Float) {
        val a = arena
        if (!a.fortAlive) return
        val crack = a.fortCrack
        if (crack <= 0) return
        fortFxT -= dt
        if (fortFxT > 0f) return
        fortFxT = when (crack) { 1 -> 0.32f; 2 -> 0.16f; else -> 0.08f }
        val z = stageZ(a.stageIndex) + Geo.FORT_Z
        val x = a.fortX
        val side = if (particles.rand() < 0.5f) -1f else 1f
        // smoke from the tower tops
        particles.spawn(x + side * 3.35f + (particles.rand() - 0.5f) * 0.6f, 5.2f, z + 0.25f, 0.4f, 1.6f, 0f, 2.4f, 0.4f, 1.6f,
            Rgb(0.3f, 0.27f, 0.33f), 0.55f, Shape.SMOKE, gravity = 0f)
        if (crack >= 2) {
            val fx = x + (particles.rand() - 0.5f) * 4f
            val fy = 1.5f + particles.rand() * 2f
            particles.spawn(fx, fy, z + 1.4f, 0f, 1.4f, 0f, 0.5f, 0.35f, 0.08f, if (particles.rand() < 0.5f) Rgb.hex(0xFFB347) else Rgb.hex(0xFF5A1F), 0.9f, Shape.GLOW, add = true)
        }
        if (crack >= 3) {
            particles.spawn(x + (particles.rand() - 0.5f) * 4.4f, 3.6f, z + 1.2f, (particles.rand() - 0.5f) * 3f, 3f, 1f, 0.6f, 0.1f, 0.02f, Rgb.hex(0xFFE36B), 1f, Shape.SPARK, gravity = -9f, add = true)
        }
    }

    private fun drawBoss(x: Float, z: Float, b: com.ngstudio.crowdrush.sim.BossRt) {
        val style = b.spec.style
        val bob = sin(b.walk * 2f) * 0.08f
        val squash = if (b.windup > 0f) 1f - (0.8f - b.windup) * 0.15f else 1f
        val dead = if (!b.alive) (1f - b.deathTime * 5f).coerceIn(0f, 1f) else 1f
        LitInstance.putYaw(bank.bossBody(style), x, bob, z, 1.0f * dead, 0f, flash = b.flash * 0.4f + (if (b.invuln > 0f) 0.3f + 0.2f * sin(time * 20f) else 0f), sy = squash, sx = 2f - squash, sz = 2f - squash)
        for (s in floatArrayOf(-1f, 1f)) {
            val swing = sin(b.walk * 2f + if (s > 0) 0f else PI.toFloat()) * 0.35f + (if (b.windup > 0f) -1.2f else 0f)
            val yaw = if (s > 0) 0f else PI.toFloat()
            // arm hangs from shoulder at (s*1.6, 2.4); rotate around x for swing
            val hy = yaw * 0.5f; val hx = swing * 0.5f
            val qx = sin(hx) * cos(hy); val qy = cos(hx) * sin(hy); val qz = -sin(hx) * sin(hy); val qw = cos(hx) * cos(hy)
            LitInstance.put(bank.bossArm(style), x + s * 1.6f * Models.bosses[style.mod(10)].wide, 2.4f + bob, z, dead, qx, qy, qz, qw, flash = b.flash * 0.4f)
        }
        shadow(x, z, 3.4f, 0.5f)
        if (b.invuln > 0f) ParticleField.sprite(partAdd, x, 2f, z, 4.5f, Rgb.hex(0x9FEFFF), 0.35f)
    }

    private fun hoopColor(h: HoopRt): Rgb = when (h.kind) {
        HoopKind.MULTIPLY -> if (h.value >= 4) Rgb.hex(0xFF5BD8) else Rgb.hex(0x35E0FF)
        HoopKind.BURST -> Pal.GOLD
        HoopKind.DIVIDE, HoopKind.TOLL -> Rgb.hex(0xFF4B5C)
        HoopKind.SLOT -> if (h.slotValue() > 0) Rgb.hex(0x7CF25B) else Rgb.hex(0xFF4B5C)
        HoopKind.LOCKED -> Rgb.hex(0xB07BFF)
        HoopKind.MEGA -> Rgb.hex(0x9B7BFF)
        HoopKind.GRUMP_GATE -> coral
    }

    private fun hoopLabel(h: HoopRt): String = when (h.kind) {
        HoopKind.MULTIPLY -> "×${h.value}"
        HoopKind.BURST -> "+${h.value}"
        HoopKind.DIVIDE -> "÷${h.value}"
        HoopKind.TOLL -> "−${max(0, h.remaining.toInt())}"
        HoopKind.SLOT -> h.slotValue().let { if (it > 0) "×$it" else "÷${-it}" }
        HoopKind.LOCKED -> TextAtlas.compact(max(0, h.hp.toInt()))
        HoopKind.MEGA -> "MEGA"
        HoopKind.GRUMP_GATE -> "×${h.value}"
    }

    private fun drawHoop(x: Float, z: Float, halfW: Float, c: Rgb, flash: Float, label: String, alpha: Float, shake: Float, locked: Boolean, burstCharge: Float) {
        val sx = x + sin(time * 50f) * shake * 0.08f
        for (s in floatArrayOf(-1f, 1f)) LitInstance.putYaw(bank.hoopPost, sx + s * halfW, 0f, z, 1f, 0f, tint = c, tintAmt = 1f, flash = flash * 0.5f, emi = flash * 0.6f)
        LitInstance.putYaw(bank.hoopBeam, sx, 1.42f, z, 1f, 0f, tint = c, tintAmt = 1f, sx = halfW * 2f - 0.2f, flash = flash * 0.4f)
        LitInstance.putYaw(bank.hoopPanel, sx, 0.08f, z, 1f, 0f, tint = c, tintAmt = 1f, sx = halfW * 2f - 0.36f, sy = 1.24f, emi = 0.25f + flash * 0.9f)
        if (locked) LitInstance.putYaw(bank.crate, sx, 0f, z + 0.1f, 1f, 0f, tint = Rgb.hex(0xC9B5FF), tintAmt = 1f, sx = halfW * 2f - 0.3f, sy = 1.25f, sz = 0.5f, flash = flash * 0.5f)
        if (burstCharge < 1f) DecalField.put(glowFlats, sx, 0.05f, z, 0f, halfW * burstCharge, halfW * burstCharge, 2f, 0f, Pal.GOLD, 0.6f)
        DecalField.put(flats, sx, 0.03f, z, 0f, halfW + 0.15f, 0.55f, 4f, 0f, c, 0.6f + flash * 0.3f)
        DecalField.put(glowFlats, sx, 0.04f, z, 0f, halfW + 0.6f, 1.0f, 3f, 0f, c, 0.3f + flash * 0.5f)
        // big label that pops when troops pass
        val base = (if (label.length > 3) 0.62f else 0.95f) * (halfW / 1.6f).coerceIn(0.75f, 1.25f)
        kit.text.add(texts, label, sx, 0.78f, z + 0.05f, base * (1f + flash * 0.25f), 1f, 1f, 1f, alpha)
    }

    private fun drawHoops(hoops: Array<HoopRt>, oz: Float, live: Boolean) {
        for (h in hoops) {
            if (!h.active) continue
            val c = hoopColor(h)
            drawHoop(h.x, oz + h.z, h.halfW, c, h.flash, hoopLabel(h), 1f, h.shake, h.kind == HoopKind.LOCKED, if (h.kind == HoopKind.BURST) h.burstCharge else 1f)
            @Suppress("UNUSED_EXPRESSION") live
        }
    }

    private fun drawStaticHoops(stage: Int) {
        val oz = stageZ(stage)
        for (h in bp.stages[stage].hoops) {
            val c = when (h.kind) { HoopKind.DIVIDE, HoopKind.TOLL -> Rgb.hex(0xFF4B5C); HoopKind.BURST -> Pal.GOLD; HoopKind.GRUMP_GATE -> coral; else -> Rgb.hex(0x35E0FF) }
            drawHoop(h.x, oz + h.z, h.halfW, c, 0f, "", 0f, 0f, h.kind == HoopKind.LOCKED, 1f)
        }
    }

    private fun drawProps(oz: Float) {
        for (p in arena.props) {
            val s = p.spec
            val z = oz + s.z
            when (s.kind) {
                PropKind.BUMPER -> {
                    val pulse = 1f + p.flash * 0.12f
                    LitInstance.putYaw(bank.bumper, s.x, 0f, z, s.r, 0f, tint = Pal.PINK.mix(Pal.GOLD, p.flash), tintAmt = 1f, sx = pulse, sz = pulse, flash = p.flash * 0.3f)
                    shadow(s.x, z, s.r * 1.4f, 0.3f)
                }
                PropKind.FAN -> {
                    val sideX = if (s.power > 0f) s.x - s.r - 0.3f else s.x + s.r + 0.3f
                    val yaw = if (s.power > 0f) 0f else PI.toFloat()
                    LitInstance.putYaw(bank.fanBase, sideX, 0f, z, 1f, yaw)
                    val h = p.angle * 0.5f
                    LitInstance.put(bank.fanRotor, sideX, 0.9f, z, 1f, sin(h), 0f, 0f, cos(h))
                    if (particles.rand() < 0.3f) particles.spawn(sideX, 0.4f + particles.rand() * 0.8f, z + (particles.rand() - 0.5f) * s.r2 * 2f, s.power * 1.2f, 0f, 0f, 0.8f, 0.08f, 0.02f, Rgb.WHITE, 0.6f, Shape.DOT, str = 2f)
                }
                PropKind.SWEEPER -> {
                    LitInstance.putYaw(bank.sweeperHub, s.x, 0f, z, 1f, 0f)
                    LitInstance.putYaw(bank.sweeperBar, s.x, 0.55f, z, 1f, -p.angle, sx = s.r)
                    shadow(s.x, z, s.r, 0.25f)
                }
                PropKind.SAW -> {
                    val h = p.angle * 0.5f
                    LitInstance.put(bank.saw, p.sawX, 0.55f, z, 0.55f, 0f, 0f, sin(h), cos(h))
                    if (particles.rand() < 0.4f) particles.spawn(p.sawX, 0.05f, z, (particles.rand() - 0.5f) * 3f, 1.5f, 0f, 0.3f, 0.06f, 0.01f, Pal.GOLD, 1f, Shape.SPARK, gravity = -6f, add = true)
                }
                PropKind.CRATE -> if (p.alive) {
                    LitInstance.putYaw(bank.crate, s.x, 0f, z, 1f, 0f, sx = s.r * 2f, sy = 1f, sz = s.r2 * 2f, flash = p.flash * 0.4f, tint = Rgb.hex(0xFFE2B8), tintAmt = 1f)
                    kit.text.add(texts, TextAtlas.compact(max(0, p.hp.toInt())), s.x, 1.5f, z, 0.6f, 1f, 1f, 1f)
                    shadow(s.x, z, s.r * 1.3f, 0.3f)
                }
                PropKind.TURRET -> {
                    LitInstance.putYaw(bank.turret, s.x, 0f, z, 1f, if (s.x > 0f) -0.8f else 0.8f)
                    if (p.shotActive) {
                        val t = p.shotT
                        val bx = p.shotFromX + (p.shotToX - p.shotFromX) * t
                        val bzz = oz + p.shotFromZ + (p.shotToZ - p.shotFromZ) * t
                        val by = 0.8f + sin(t * PI.toFloat()) * 4f
                        LitInstance.putYaw(bank.ball, bx, by, bzz, 1f, 0f)
                        shadow(bx, bzz, 0.4f, 0.4f)
                        DecalField.put(glowFlats, p.shotToX, 0.04f, oz + p.shotToZ, 0f, 0.95f, 0.95f, 2f, 0f, Rgb.hex(0xFF4B5C), 0.7f)
                    }
                }
                PropKind.GOO -> {
                    DecalField.put(flats, s.x, 0.02f, z, 0f, s.r * 1.1f, s.r2 * 1.1f, 1f, 0.3f, Rgb.hex(0x9B5DE5), 0.75f)
                    if (particles.rand() < 0.15f) particles.spawn(s.x + (particles.rand() - 0.5f) * s.r * 2f, 0.05f, z + (particles.rand() - 0.5f) * s.r2 * 2f, 0f, 0.4f, 0f, 0.8f, 0.05f, 0.14f, Rgb.hex(0xC9A0FF), 0.8f, Shape.RING)
                }
                PropKind.PIPE -> {
                    // glow at the mouth to invite shots
                    DecalField.put(glowFlats, s.x, 0.04f, z, 0f, 0.8f, 0.8f, 3f, 0f, Rgb.hex(0xB89BFF), 0.4f + 0.2f * sin(time * 4f))
                }
                else -> {}
            }
        }
    }

    private fun drawJellies(oz: Float) {
        val p = arena.jellies
        val hiBatch = bank.jellyHi(cos.jelly.hat)
        val loBatch = bank.jellyLo(cos.jelly.hat)
        val manyUnits = p.n > (if (low) 30 else 70)
        val hugeCrowd = p.n > (if (low) 160 else 260)
        val c = jellyTint
        val power = arena.loadout.jellyPower
        val runSpeed = com.ngstudio.crowdrush.levels.Balance.JELLY_SPEED
        for (i in 0 until p.n) {
            if (p.hp[i] <= 0f) continue
            val x = p.x[i]; val z = oz + p.z[i]
            if (p.pipe[i] >= 0) continue // hidden inside the pipe
            val k = p.kind[i].toInt()
            var tint = c
            if (p.flags[i] and UnitPool.FLAG_RAINBOW != 0) tint = hue((time * 0.8f + p.phase[i] * 0.16f) % 1f)
            val plasma = p.flags[i] and UnitPool.FLAG_PLASMA != 0
            val spawnPop = min(1f, p.age[i] * 7f)
            val scaleIn = 0.6f + 0.4f * spawnPop
            // face the way they run (model faces -z)
            val yaw = -kotlin.math.atan2(p.vx[i], runSpeed) * 0.7f
            when (k) {
                UnitPool.Kinds.HERO -> {
                    val t = p.sub[i].toInt()
                    val grow = if (t == HeroType.TITAN.ordinal) (1f + 0.3f * ln((p.hp[i] / p.maxHp[i]).coerceAtLeast(1f))).coerceAtMost(2.2f) else 1f
                    val s = HERO_VIS * scaleIn * grow
                    LitInstance.putYaw(bank.hero(t), x, 0f, z, s, yaw, flash = p.flash[i], phase = p.phase[i], amp = 1f, type = 7f)
                    shadow(x, z, 0.75f * grow, 0.45f)
                    DecalField.put(glowFlats, x, 0.05f, z, 0f, 1.1f * grow, 1.1f * grow, 2f, 0f, Rgb.hex(Figures.heroColors[t] and 0xFFFFFF), 0.7f)
                    ParticleField.sprite(partAdd, x, 0.9f * grow, z, 1.8f * grow, Pal.GOLD, 0.18f)
                    ParticleField.bar(partA, x, 1.75f * grow + 0.2f, z, 1.4f, 0.2f, p.hp[i] / p.maxHp[i], Rgb.hex(0x6BE34A))
                }
                UnitPool.Kinds.BIG -> {
                    val w = (p.hp[i] / power).coerceAtLeast(1f)
                    val s = (1f + 0.42f * ln(w)).coerceAtMost(3.2f)
                    LitInstance.putYaw(hiBatch, x, 0f, z, s * scaleIn * JELLY_VIS, yaw, tint = tint, tintAmt = 1f, flash = p.flash[i] * 0.6f, phase = p.phase[i], amp = 0.9f, type = 7f,
                        emi = if (plasma) 0.3f else 0f)
                    shadow(x, z, 0.3f * s, 0.4f)
                    if (s > 1.6f) kit.text.add(texts, TextAtlas.compact(w.toInt()), x, 0.62f * s * JELLY_VIS + 0.3f, z, 0.38f, 1f, 1f, 1f)
                }
                else -> {
                    val near = !manyUnits || z > oz - 5.5f
                    val far = hugeCrowd && z < oz - 12f
                    LitInstance.putYaw(if (near) hiBatch else if (far) bank.troopMini else loBatch, x, 0f, z, scaleIn * JELLY_VIS, yaw, tint = tint, tintAmt = 1f, flash = p.flash[i] * 0.6f, phase = p.phase[i], amp = 1f, type = 6f,
                        emi = if (plasma) 0.3f else 0f)
                    if (!(far && p.n > 450)) shadow(x, z, 0.32f, 0.32f)
                }
            }
        }
    }

    private fun drawGrumps(oz: Float) {
        val g = arena.grumps
        val many = g.n > (if (low) 40 else 90)
        val hugeHorde = g.n > (if (low) 120 else 200)
        val speed = com.ngstudio.crowdrush.levels.Balance.GRUMP_SPEED
        val pi = PI.toFloat()
        for (i in 0 until g.n) {
            if (g.hp[i] <= 0f) continue
            val x = g.x[i]; val z = oz + g.z[i]
            val k = g.kind[i].toInt()
            val frozen = g.frozen[i] > 0f
            val tint = if (frozen) Rgb.hex(0xBFF4FF) else null
            val anim = if (frozen) 0f else 1f
            val sIn = 0.5f + 0.5f * min(1f, g.age[i] * 6f)
            // enemies face +z (toward the cannon): rotate the -z model by π, then lean into their heading
            val yaw = pi + kotlin.math.atan2(g.vx[i], speed) * 0.7f
            when (k) {
                UnitPool.Kinds.BRUTE -> {
                    LitInstance.putYaw(fBrute, x, 0f, z, BRUTE_VIS * sIn, yaw, tint = tint, tintAmt = 0.7f, flash = g.flash[i], phase = g.phase[i], amp = 0.8f * anim, type = 7f)
                    shadow(x, z, 0.95f, 0.5f)
                    ParticleField.bar(partA, x, 2.05f, z, 1.5f, 0.2f, g.hp[i] / g.maxHp[i], foeGlow)
                    kit.text.add(texts, TextAtlas.compact(g.hp[i].toInt().coerceAtLeast(1)), x, 2.45f, z, 0.42f, 1f, 0.82f, 1f)
                }
                UnitPool.Kinds.WARLORD -> {
                    // gold war aura under him, big HP bar and number above
                    ParticleField.sprite(partAdd, x, 0.2f, z, 3.4f + 0.25f * sin(time * 4f), WARLORD_GOLD, 0.2f)
                    LitInstance.putYaw(fWarlord, x, 0f, z, WARLORD_VIS * sIn, yaw, tint = tint, tintAmt = 0.7f, flash = g.flash[i], phase = g.phase[i], amp = 0.6f * anim, type = 7f)
                    shadow(x, z, 1.35f, 0.6f)
                    ParticleField.bar(partA, x, 3.15f, z, 2.3f, 0.26f, g.hp[i] / g.maxHp[i], WARLORD_GOLD)
                    kit.text.add(texts, TextAtlas.compact(kotlin.math.ceil(g.hp[i]).toInt().coerceAtLeast(1)), x, 3.62f, z, 0.52f, 1f, 0.86f, 0.3f)
                }
                UnitPool.Kinds.ARMORED -> {
                    LitInstance.putYaw(fGrumpArmor, x, 0f, z, sIn * GRUNT_VIS * 1.08f, yaw, tint = tint, tintAmt = 0.7f, flash = g.flash[i], phase = g.phase[i], amp = anim, type = 7f)
                    shadow(x, z, 0.34f, 0.32f)
                }
                else -> {
                    val near = !many || z > oz - 6f
                    val far = hugeHorde && z < oz - 12f
                    LitInstance.putYaw(if (near) fGrump else if (far) fGrumpMini else fGrumpLo, x, 0f, z, sIn * GRUNT_VIS, yaw, tint = tint, tintAmt = 0.7f, flash = g.flash[i], phase = g.phase[i], amp = anim, type = 7f)
                    if (!(far && g.n > 300)) shadow(x, z, 0.32f, 0.32f)
                }
            }
            if (frozen) ParticleField.sprite(partAdd, x, 0.5f, z, 0.9f, Rgb.hex(0x9FEFFF), 0.25f)
        }
        if (freezeFlash > 0.01f) ParticleField.sprite(partAdd, 0f, 2f, oz - 14f, 30f, Rgb.hex(0x9FEFFF), 0.12f * freezeFlash)
    }

    private fun fillTexts() {
        for (t in floatTexts) {
            val a = (t.life / 0.3f).coerceIn(0f, 1f)
            kit.text.add(texts, t.s, t.x, t.y, t.z, t.size, t.c.r, t.c.g, t.c.b, a)
        }
    }

    private fun hue(h: Float): Rgb {
        val r = (abs(h * 6f - 3f) - 1f).coerceIn(0f, 1f)
        val g = (2f - abs(h * 6f - 2f)).coerceIn(0f, 1f)
        val b = (2f - abs(h * 6f - 4f)).coerceIn(0f, 1f)
        return Rgb(0.45f + r * 0.55f, 0.45f + g * 0.55f, 0.45f + b * 0.55f)
    }

    @Suppress("unused")
    val lightRef: Lighting get() = light

    companion object {
        const val JELLY_VIS = 1.62f
        const val GRUNT_VIS = 1.66f
        const val HERO_VIS = 2.3f
        const val BRUTE_VIS = 2.6f
        const val WARLORD_VIS = 3.5f
        private val WARLORD_GOLD = Rgb.hex(0xFFC93C)
        const val BLASTER_VIS = 1.45f
    }
    @Suppress("unused")
    fun isBonus() = bp.kind == LevelKind.BONUS
    @Suppress("unused")
    private fun unused(b: InstanceBatch) = b
}
