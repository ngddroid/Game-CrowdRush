package com.ngstudio.crowdrush.ui.screens

import android.Manifest
import android.content.Context
import android.app.Activity
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.ngstudio.crowdrush.app.AppState
import com.ngstudio.crowdrush.notify.Notifier
import com.ngstudio.crowdrush.telemetry.Telemetry
import kotlinx.coroutines.delay

/**
 * Returns a function that asks for the Android 13+ notification permission and reports the result through
 * [onResult]. When Android will no longer show the dialog (denied twice, or notifications blocked for the app on
 * older versions) [onBlocked] is called instead, so the caller can send the player to Android's settings.
 * A first "Don't allow" only reports `false`: it never jumps straight to settings.
 */
@Composable
fun rememberNotificationPermission(onBlocked: () -> Unit = {}, onResult: (Boolean) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val cb by rememberUpdatedState(onResult)
    val blocked by rememberUpdatedState(onBlocked)
    val launchedAt = remember { longArrayOf(0L) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        Telemetry.event("notification_permission", "granted", granted.toString())
        val act = ctx.findActivity()
        val rationale = act != null && ActivityCompat.shouldShowRequestPermissionRationale(act, Manifest.permission.POST_NOTIFICATIONS)
        // Android answers "denied" instantly, without any dialog, once the permission is permanently denied
        val noDialog = SystemClock.elapsedRealtime() - launchedAt[0] < 400L
        if (!granted && !rationale && noDialog) blocked() else cb(granted && Notifier.canPost(ctx))
    }
    return {
        when {
            Notifier.canPost(ctx) -> cb(true)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !Notifier.permissionGranted(ctx) -> {
                ctx.getSharedPreferences("notify", Context.MODE_PRIVATE).edit().putBoolean("asked", true).apply()
                launchedAt[0] = SystemClock.elapsedRealtime()
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            else -> blocked()   // older Android: notifications switched off for the app in system settings
        }
    }
}

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}

/** Asks once, on Home, after the player has finished a first level (not on the very first launch). */
@Composable
fun FirstNotificationPrompt(state: AppState) {
    val ctx = LocalContext.current
    val ask = rememberNotificationPermission { }
    LaunchedEffect(Unit) {
        val p = state.svc.profile.value
        val prefs = ctx.getSharedPreferences("notify", Context.MODE_PRIVATE)
        if (!p.onboarded || p.stats.plays < 1 || !p.settings.notifications) return@LaunchedEffect
        if (prefs.getBoolean("asked", false) || Notifier.permissionGranted(ctx)) return@LaunchedEffect
        delay(1200)
        ask()
    }
}

/** Opens this app's notification settings page (used when the permission was denied for good). */
fun openNotificationSettings(ctx: Context) {
    val i = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try { ctx.startActivity(i) } catch (_: Exception) { }
}
