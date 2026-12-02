package com.ngstudio.crowdrush.sim

/** Fixed-size event queue from the simulation to effects, audio, haptics and HUD. */
class ArenaEvents(private val cap: Int = 1024) {
    @JvmField val type = IntArray(cap)
    @JvmField val x = FloatArray(cap)
    @JvmField val z = FloatArray(cap)
    @JvmField val v = FloatArray(cap)
    var n = 0
        private set

    fun emit(t: Int, px: Float = 0f, pz: Float = 0f, value: Float = 0f) {
        if (n >= cap) return
        type[n] = t; x[n] = px; z[n] = pz; v[n] = value
        n++
    }

    fun clear() { n = 0 }

    companion object {
        const val FIRE = 1
        const val JELLY_POP = 2
        const val GRUMP_POP = 3
        const val HOOP_PASS = 4          // v = hoop index
        const val MULTIPLY = 5           // v = value
        const val BUMPER = 6
        const val FORT_HIT = 7           // v = damage
        const val FORT_CRACK = 8         // v = crack level 1..3
        const val FORT_DOWN = 9
        const val HERO_READY = 10
        const val HERO_LAUNCH = 11
        const val HERO_EXPLODE = 12
        const val FREEZE = 13
        const val SHIELD_HIT = 14
        const val SHIELD_BREAK = 15
        const val FEVER_START = 16
        const val FEVER_END = 17
        const val BOSS_STOMP = 18
        const val BOSS_ROAR = 19
        const val BOSS_HIT = 20
        const val BOSS_DOWN = 21
        const val WAVE = 22
        const val STAGE_CLEAR = 23
        const val VICTORY = 24
        const val DEFEAT = 25
        const val CRATE_HIT = 26
        const val CRATE_BREAK = 27
        const val GATE_UNLOCK = 28
        const val GRUMP_GATE_BREAK = 29
        const val VAULT_COIN = 30
        const val TURRET_FIRE = 31
        const val TURRET_BLAST = 32
        const val SAW_KILL = 33
        const val BURST = 34
        const val MEGA = 35
        const val STAGE_START = 36
        const val ADVANCE = 37
        const val BRUTE_SPAWN = 38
        const val BOSS_SHIELD = 39
        const val BIG_POP = 40
        const val TOLL = 41
        const val DIVIDE = 42
        const val ZAP = 43               // x,z = target; v = hero x (lightning origin)
        const val FLAME = 44             // x,z = flame tip
        const val STRIKE_INCOMING = 45   // x,z = missile target
        const val STRIKE_HIT = 46
        const val FREEZE_ALL = 47
        const val REPAIR = 48
        const val FRENZY = 49            // v = 1 start, 0 end
        const val GIANT_FIRE = 50
        const val TITAN_GROW = 51        // v = new scale factor
        const val WARLORD_SPAWN = 52     // x,z = where it enters
        const val WARLORD_RALLY = 53     // v = escorts called
        const val WARLORD_SLAM = 54      // reached the base
        const val WARLORD_DOWN = 55
    }
}
