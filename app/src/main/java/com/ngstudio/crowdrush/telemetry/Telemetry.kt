package com.ngstudio.crowdrush.telemetry

import android.content.Context
import android.os.Bundle
import android.util.Log
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.ngstudio.crowdrush.BuildConfig
import com.ngstudio.crowdrush.levels.LevelKind
import com.ngstudio.crowdrush.meta.LevelResult
import com.ngstudio.crowdrush.meta.Reward

/**
 * Firebase Analytics + Crashlytics behind one small facade, so game code never touches Firebase directly.
 * Every call is fail-safe: a telemetry problem must never break the game.
 * Event and parameter names follow Firebase's recommended game events where one exists.
 */
object Telemetry {
    private const val TAG = "RushTelemetry"
    private var fa: FirebaseAnalytics? = null
    private var crash: FirebaseCrashlytics? = null

    fun init(ctx: Context) {
        safe {
            fa = FirebaseAnalytics.getInstance(ctx)
            crash = FirebaseCrashlytics.getInstance().also {
                it.setCustomKey("debug_build", BuildConfig.DEBUG)
                it.setCustomKey("version", BuildConfig.VERSION_NAME)
            }
        }
    }

    // ---------------------------------------------------------------- crash context
    /** Short breadcrumb that shows up in the Crashlytics log of the next crash. */
    fun breadcrumb(msg: String) = safe { crash?.log(msg) }

    fun key(name: String, value: String) = safe { crash?.setCustomKey(name, value) }
    fun key(name: String, value: Int) = safe { crash?.setCustomKey(name, value) }

    /** Report a caught exception without crashing. */
    fun nonFatal(t: Throwable) = safe { crash?.recordException(t) }

    // ---------------------------------------------------------------- analytics
    fun screen(name: String) {
        breadcrumb("screen $name")
        event(FirebaseAnalytics.Event.SCREEN_VIEW) { putString(FirebaseAnalytics.Param.SCREEN_NAME, name); putString(FirebaseAnalytics.Param.SCREEN_CLASS, name) }
    }

    fun levelStart(level: Int, kind: LevelKind, world: Int) {
        key("level", level)
        breadcrumb("level_start $level ${kind.name}")
        event(FirebaseAnalytics.Event.LEVEL_START) {
            putString(FirebaseAnalytics.Param.LEVEL_NAME, "level_$level")
            putLong(FirebaseAnalytics.Param.LEVEL, level.toLong())
            putString("level_kind", kind.name.lowercase())
            putLong("world", world.toLong())
        }
    }

    fun levelEnd(r: LevelResult, rw: Reward) {
        breadcrumb("level_end ${r.level} won=${r.won}")
        event(FirebaseAnalytics.Event.LEVEL_END) {
            putString(FirebaseAnalytics.Param.LEVEL_NAME, "level_${r.level}")
            putLong(FirebaseAnalytics.Param.LEVEL, r.level.toLong())
            putString(FirebaseAnalytics.Param.SUCCESS, if (r.won) "true" else "false")
            putString("level_kind", r.kind.name.lowercase())
            putLong("stars", r.stars.toLong())
            putLong("seconds", r.seconds.toLong())
            putLong("progress_pct", (r.progress * 100f).toLong().coerceIn(0, 100))
            putLong("heroes", r.heroes.toLong())
        }
        if (rw.coins > 0) earn("coins", rw.coins.toLong(), "level")
        if (rw.gems > 0) earn("gems", rw.gems.toLong(), "level")
    }

    fun spend(currency: String, amount: Long, item: String) {
        if (amount <= 0) return
        event(FirebaseAnalytics.Event.SPEND_VIRTUAL_CURRENCY) {
            putString(FirebaseAnalytics.Param.VIRTUAL_CURRENCY_NAME, currency)
            putLong(FirebaseAnalytics.Param.VALUE, amount)
            putString(FirebaseAnalytics.Param.ITEM_NAME, item.take(100))
        }
    }

    fun earn(currency: String, amount: Long, source: String) {
        if (amount <= 0) return
        event(FirebaseAnalytics.Event.EARN_VIRTUAL_CURRENCY) {
            putString(FirebaseAnalytics.Param.VIRTUAL_CURRENCY_NAME, currency)
            putLong(FirebaseAnalytics.Param.VALUE, amount)
            putString("source", source)
        }
    }

    fun tutorialComplete() = event(FirebaseAnalytics.Event.TUTORIAL_COMPLETE) { }

    fun notificationOpened(kind: String) = event("notification_open") { putString("kind", kind) }

    /** Custom event with an optional single string parameter. */
    fun event(name: String, param: String? = null, value: String? = null) = event(name) { if (param != null && value != null) putString(param, value) }

    fun userProperty(name: String, value: String) = safe { fa?.setUserProperty(name, value) }

    private inline fun event(name: String, fill: Bundle.() -> Unit) {
        val a = fa ?: return
        safe { a.logEvent(name, Bundle().apply(fill)) }
        if (BuildConfig.DEBUG) Log.d(TAG, "event $name")
    }

    private inline fun safe(block: () -> Unit) {
        try { block() } catch (t: Throwable) { Log.w(TAG, "telemetry call failed", t) }
    }
}
