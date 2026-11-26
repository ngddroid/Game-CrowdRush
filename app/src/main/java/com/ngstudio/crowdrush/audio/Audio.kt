package com.ngstudio.crowdrush.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.concurrent.ConcurrentHashMap

/** Low-latency sound effects (SoundPool). Safe to call from any thread. */
class SoundBank(private val context: Context) {
    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(14)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        .build()
    private val ids = ConcurrentHashMap<String, Int>()
    private val loaded = ConcurrentHashMap.newKeySet<Int>()
    @Volatile var enabled = true
    @Volatile var volume = 1f

    init {
        pool.setOnLoadCompleteListener { _, id, status -> if (status == 0) loaded.add(id) }
        for (n in NAMES) load(n)
    }

    @SuppressLint("DiscouragedApi")
    private fun load(name: String) {
        val res = context.resources.getIdentifier(name, "raw", context.packageName)
        if (res != 0) ids[name] = pool.load(context, res, 1)
    }

    fun play(name: String, vol: Float = 1f, rate: Float = 1f) {
        if (!enabled) return
        val id = ids[name] ?: return
        if (id !in loaded) return
        val v = (vol * volume).coerceIn(0f, 1f)
        pool.play(id, v, v, 1, 0, rate.coerceIn(0.5f, 2f))
    }

    fun release() = pool.release()

    companion object {
        val NAMES = listOf(
            "fire_plop", "jelly_pop_1", "jelly_pop_2", "jelly_pop_3", "grump_pop_1", "grump_pop_2", "hoop_pass", "multiply_burst",
            "bumper_hit", "fort_hit", "fort_crack", "fort_collapse", "hero_ready", "hero_launch", "hero_explode", "freeze",
            "shield_hit", "shield_break", "fever_start", "boss_roar", "boss_stomp", "wave_horn", "countdown_tick", "go_horn",
            "whoosh", "stage_clear", "win_fanfare", "lose_jingle", "coin_single", "coin_burst", "gem_collect", "star_1", "star_2",
            "star_3", "chest_open", "unlock", "spin_tick", "spin_win", "reward_claim", "ui_tap", "ui_back", "ui_open", "ui_toggle",
            "ui_purchase", "ui_error",
        )
    }
}

/** Background music with gentle cross-fades between tracks. Main thread only. */
class MusicDirector(private val context: Context) {
    private var current: MediaPlayer? = null
    private var currentName: String? = null
    private var fadingOut: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    var enabled = true
        set(v) { field = v; if (!v) stop() else currentName?.let { n -> currentName = null; play(n) } }
    private var duck = 1f
    private val base = 0.55f

    @SuppressLint("DiscouragedApi")
    fun play(name: String) {
        if (name == currentName && current != null) return
        currentName = name
        if (!enabled) return
        val res = context.resources.getIdentifier(name, "raw", context.packageName)
        if (res == 0) return
        fadingOut?.release()
        fadingOut = current
        val mp = MediaPlayer.create(context, res) ?: return
        mp.isLooping = true
        mp.setVolume(0f, 0f)
        mp.start()
        current = mp
        fade(mp, 0f, base * duck, 700)
        fadingOut?.let { old -> fade(old, base * duck, 0f, 500) { old.release(); if (fadingOut === old) fadingOut = null } }
    }

    fun duck(on: Boolean) {
        duck = if (on) 0.35f else 1f
        current?.setVolume(base * duck, base * duck)
    }

    fun pause() { current?.let { if (it.isPlaying) it.pause() } }
    fun resume() { if (enabled) current?.start() }

    fun stop() {
        current?.release(); current = null
        fadingOut?.release(); fadingOut = null
    }

    private fun fade(mp: MediaPlayer, from: Float, to: Float, ms: Long, done: (() -> Unit)? = null) {
        val steps = 14
        for (i in 1..steps) {
            handler.postDelayed({
                try { val v = from + (to - from) * i / steps; mp.setVolume(v, v) } catch (_: IllegalStateException) {}
                if (i == steps) done?.invoke()
            }, ms * i / steps)
        }
    }
}

/** Haptic feedback with graceful fallbacks. */
class Haptics(context: Context) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
    @Volatile var enabled = true

    fun play(kind: Int) {
        val v = vibrator ?: return
        if (!enabled || !v.hasVibrator()) return
        try {
            val effect = when (kind) {
                0 -> if (Build.VERSION.SDK_INT >= 29) VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK) else VibrationEffect.createOneShot(8, 60)
                1 -> if (Build.VERSION.SDK_INT >= 29) VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK) else VibrationEffect.createOneShot(14, 110)
                2 -> VibrationEffect.createOneShot(28, 170)
                else -> if (Build.VERSION.SDK_INT >= 29) VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK) else VibrationEffect.createOneShot(45, 255)
            }
            v.vibrate(effect)
        } catch (_: Exception) {
        }
    }
}
