package com.ngstudio.crowdrush.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.appupdate.testing.FakeAppUpdateManager
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import com.ngstudio.crowdrush.BuildConfig
import com.ngstudio.crowdrush.telemetry.Telemetry

/**
 * Google Play in-app updates.
 *
 * * Urgent updates (Play priority >= [URGENT_PRIORITY], or the player ignored it for [STALE_DAYS] days) use Play's
 *   full-screen **immediate** flow.
 * * Everything else is **flexible**: an in-game "update available" popup, a background download, then a
 *   "restart to update" popup.
 *
 * Only works for installs from Google Play. Debug builds can pass `--ez update_test true` to drive the whole flexible
 * flow with Play's [FakeAppUpdateManager] on a sideloaded build.
 */
class Updater(private val activity: ComponentActivity, private val state: AppState, fake: Boolean) {
    private val fakeManager: FakeAppUpdateManager? = if (fake && BuildConfig.DEBUG) FakeAppUpdateManager(activity) else null
    private val manager: AppUpdateManager = fakeManager ?: AppUpdateManagerFactory.create(activity)
    private val prefs = activity.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())
    private var lastInfo: AppUpdateInfo? = null
    /** Which flow we launched last, so a cancelled immediate update can fall back to the flexible popup. */
    private var lastFlow = -1
    /** "Later" on the update-ready popup holds for the rest of this session (resume must not re-open it). */
    private var readyDismissed = false

    private val launcher: ActivityResultLauncher<IntentSenderRequest> =
        activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
            Telemetry.event("update_flow_result", "code", r.resultCode.toString())
            if (lastFlow == AppUpdateType.IMMEDIATE && r.resultCode != android.app.Activity.RESULT_OK) {
                // the player backed out of Play's full-screen update: keep offering it the gentle way
                prefs.edit().putBoolean(KEY_IMMEDIATE, false).apply()
                val info = lastInfo
                if (info != null && info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)) showWhenQuiet(Popup.UpdateAvailable(info.availableVersionCode()))
            }
        }

    private val listener = InstallStateUpdatedListener { s ->
        when (s.installStatus()) {
            InstallStatus.DOWNLOADED -> showWhenQuiet(Popup.UpdateReady)
            InstallStatus.FAILED -> Telemetry.event("update_failed", "error", s.installErrorCode().toString())
            else -> {}
        }
    }

    init {
        manager.registerListener(listener)
        state.startUpdate = { startFlexible() }
        state.postponeUpdate = { postpone() }
        state.laterUpdateReady = { readyDismissed = true; state.popup = null }
        state.restartForUpdate = { manager.completeUpdate(); fakeManager?.let { f -> main.postDelayed({ f.installCompletes() }, 500) } }
        if (fakeManager != null) fakeManager.setUpdateAvailable(BuildConfig.VERSION_CODE + 1)
    }

    /** On launch: look for an update and pick the flow. */
    fun check() {
        manager.appUpdateInfo.addOnSuccessListener { info ->
            lastInfo = info
            if (info.installStatus() == InstallStatus.DOWNLOADED) { showWhenQuiet(Popup.UpdateReady); return@addOnSuccessListener }
            if (info.updateAvailability() != UpdateAvailability.UPDATE_AVAILABLE) return@addOnSuccessListener
            val stale = (info.clientVersionStalenessDays() ?: 0) >= STALE_DAYS
            val urgent = info.updatePriority() >= URGENT_PRIORITY || stale
            Telemetry.event("update_available", "urgent", urgent.toString())
            when {
                urgent && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) && fakeManager == null -> startImmediate(info)
                info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) && !postponed(info.availableVersionCode()) ->
                    showWhenQuiet(Popup.UpdateAvailable(info.availableVersionCode()))
            }
        }.addOnFailureListener { Log.i(TAG, "update check unavailable: ${it.message}") }
    }

    /**
     * On resume: finish what Play started. A downloaded flexible update offers the restart popup; an *immediate*
     * update we started and that was interrupted is resumed. Play also reports DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
     * while a flexible download runs, so the immediate flow is only resumed when we launched one.
     */
    fun resume() {
        manager.appUpdateInfo.addOnSuccessListener { info ->
            lastInfo = info
            val inProgress = info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
            when {
                info.installStatus() == InstallStatus.DOWNLOADED -> if (!readyDismissed) showWhenQuiet(Popup.UpdateReady)
                inProgress && prefs.getBoolean(KEY_IMMEDIATE, false) -> startImmediate(info)
                !inProgress -> prefs.edit().putBoolean(KEY_IMMEDIATE, false).apply()
            }
        }
    }

    fun release() = manager.unregisterListener(listener)

    private fun startImmediate(info: AppUpdateInfo) {
        if (!info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) return
        try {
            lastFlow = AppUpdateType.IMMEDIATE
            if (manager.startUpdateFlowForResult(info, launcher, AppUpdateOptions.defaultOptions(AppUpdateType.IMMEDIATE)))
                prefs.edit().putBoolean(KEY_IMMEDIATE, true).apply()
        } catch (t: Throwable) { Telemetry.nonFatal(t) }
    }

    private fun startFlexible() {
        state.popup = null
        val info = lastInfo ?: return
        Telemetry.event("update_accepted")
        try {
            lastFlow = AppUpdateType.FLEXIBLE
            // false = this AppUpdateInfo was already used or the type is not allowed: nothing started
            if (!manager.startUpdateFlowForResult(info, launcher, AppUpdateOptions.defaultOptions(AppUpdateType.FLEXIBLE))) return
            state.showToast("Downloading the update…")
            // the fake manager needs every step driven by hand
            fakeManager?.let { f ->
                main.postDelayed({ f.userAcceptsUpdate(); f.downloadStarts() }, 300)
                main.postDelayed({ f.downloadCompletes() }, 2500)
            }
        } catch (t: Throwable) { Telemetry.nonFatal(t) }
    }

    private fun postpone() {
        val v = (state.popup as? Popup.UpdateAvailable)?.versionCode ?: lastInfo?.availableVersionCode()
        state.popup = null
        if (v == null) return
        prefs.edit().putInt("later_version", v).putLong("later_at", System.currentTimeMillis()).apply()
        Telemetry.event("update_postponed")
    }

    /** "Later" hides the popup for that version for [LATER_DAYS] days. */
    private fun postponed(version: Int): Boolean {
        if (prefs.getInt("later_version", -1) != version) return false
        return System.currentTimeMillis() - prefs.getLong("later_at", 0L) < LATER_DAYS * 24L * 3600L * 1000L
    }

    private fun showWhenQuiet(p: Popup) = main.post { state.pendingUpdatePopup = p }

    companion object {
        private const val TAG = "RushUpdate"
        private const val KEY_IMMEDIATE = "immediate_started"
        /** Play Console in-app update priority (0–5) from which the update is forced. */
        const val URGENT_PRIORITY = 4
        const val STALE_DAYS = 7
        const val LATER_DAYS = 2
    }
}
