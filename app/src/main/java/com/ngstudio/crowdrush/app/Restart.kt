package com.ngstudio.crowdrush.app

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper

/** Restarts the game process (needed after switching the 3D engine: Godot cannot be stopped in-process). */
object Restart {
    fun now(ctx: Context, svc: Services) {
        Handler(Looper.getMainLooper()).postDelayed({
            svc.profile.flush()
            val launch = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName) ?: return@postDelayed
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            ctx.startActivity(launch)
            android.os.Process.killProcess(android.os.Process.myPid())
        }, 250)
    }
}
