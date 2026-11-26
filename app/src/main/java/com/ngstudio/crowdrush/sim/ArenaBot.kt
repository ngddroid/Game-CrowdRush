package com.ngstudio.crowdrush.sim

import kotlin.math.abs
import kotlin.math.sign

/**
 * Automated player used by tests (and the home-screen attract mode).
 *  - NAIVE: holds fire in the centre and never moves.
 *  - SKILLED: aims at the best lane from the lane analysis, sweeps toward grumplings that get close,
 *    and launches the hero as soon as it is ready.
 */
class ArenaBot(private val arena: Arena, private val skill: Skill) {
    enum class Skill { NAIVE, LANE, CASUAL, SKILLED }

    private var t = 0f
    private var reaction = 0f
    private var lastTarget = 0f

    fun drive(dt: Float) {
        t += dt
        arena.firing = arena.phase == Phase.PLAY
        if (skill == Skill.NAIVE) {
            steerTo(0f, dt)
            return
        }
        var target = arena.stage.bestLaneX
        if (skill == Skill.LANE) {
            steerTo(target, dt, 5f)
            if (arena.heroReady) arena.requestHero()
            return
        }
        // defend: if grumplings are close to the rail, sweep toward them
        val g = arena.grumps
        var closest = -99f; var cx = 0f
        for (i in 0 until g.n) if (g.z[i] > closest) { closest = g.z[i]; cx = g.x[i] }
        val casual = skill == Skill.CASUAL
        if (closest > (if (casual) -5f else -9f)) target = cx
        // a casual player reacts late and drags slower
        if (casual) {
            reaction -= dt
            if (reaction <= 0f) { reaction = 0.45f; lastTarget = target }
            steerTo(lastTarget, dt, 5f)
        } else steerTo(target, dt)
        if (arena.heroReady && (!casual || t % 3f < dt)) arena.requestHero()
    }

    private fun steerTo(x: Float, dt: Float, speed: Float = 9f) {
        val d = x - arena.blasterX
        if (abs(d) > 0.05f) arena.addDrag(sign(d) * minOf(abs(d), speed * dt))
    }

    companion object {
        /** Plays a whole level headless. Returns the finished arena. */
        fun play(arena: Arena, skill: Skill, maxSeconds: Float = 420f): Arena {
            val bot = ArenaBot(arena, skill)
            var time = 0f
            while (time < maxSeconds && arena.phase != Phase.VICTORY && arena.phase != Phase.DEFEAT) {
                bot.drive(Arena.DT)
                arena.tick(Arena.DT)
                arena.events.clear()
                time += Arena.DT
            }
            return arena
        }
    }
}
