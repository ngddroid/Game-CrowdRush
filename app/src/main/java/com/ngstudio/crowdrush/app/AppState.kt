package com.ngstudio.crowdrush.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ngstudio.crowdrush.engine.RushEngine
import com.ngstudio.crowdrush.levels.ThemeSchedule
import com.ngstudio.crowdrush.meta.Economy
import com.ngstudio.crowdrush.meta.Quests

sealed interface Route {
    data object Splash : Route
    data object Onboarding : Route
    data object Home : Route
    data object Map : Route
    /** Level picker grid (every unlocked level, grouped by world). */
    data object Levels : Route
    data class Game(val level: Int, val nonce: Int = 0) : Route
    data object Settings : Route
    data class Legal(val page: String) : Route
}

enum class Tab { SHOP, WORKSHOP, BATTLE, THEMES, QUESTS }

sealed interface Popup {
    data object Daily : Popup
    data object Spin : Popup
    data object Chest : Popup
    data class UnlockLevel(val level: Int) : Popup
    data class Info(val title: String, val body: String) : Popup
    /** Debug builds: unlock anything by watching a simulated rewarded ad. [grant] applies the unlock. */
    /** Back pressed on the home screen: confirm before leaving the game. */
    data object Exit : Popup
    /** A Play update is available (flexible flow): ask before downloading. */
    data class UpdateAvailable(val versionCode: Int) : Popup
    /** A flexible update finished downloading: restart to install it. */
    data object UpdateReady : Popup
    data class AdUnlock(val title: String, val item: String, val grant: (com.ngstudio.crowdrush.data.Profile) -> com.ngstudio.crowdrush.data.Profile) : Popup
}

/** UI-cue events from the GL thread (stage banners, shield hits...). */
data class Cue(val type: Int, val value: Int, val id: Long)

class AppState(val svc: Services, val engine: RushEngine) {
    val stack = mutableStateListOf<Route>(Route.Splash)
    val route: Route get() = stack.last()
    var tab by mutableStateOf(Tab.BATTLE)
    var popup by mutableStateOf<Popup?>(null)
    var toast by mutableStateOf<String?>(null)
    var toastId by mutableIntStateOf(0)
    var cue by mutableStateOf<Cue?>(null)
    private var cueSeq = 0L
    private var gameNonce = 0
    /** The daily gift opens by itself at most once per app session (Home re-enters composition often). */
    var dailyAutoShown = false
    /** Update prompt waiting for a quiet moment on Home (no other popup open). */
    var pendingUpdatePopup by mutableStateOf<Popup?>(null)
    /** Closes the app (set by MainActivity). */
    var exitApp: () -> Unit = {}
    /** In-app update actions (set by MainActivity). */
    var startUpdate: () -> Unit = {}
    var postponeUpdate: () -> Unit = {}
    var restartForUpdate: () -> Unit = {}
    var laterUpdateReady: () -> Unit = { popup = null }
    /** Debug builds only: level to jump into after the splash (adb --ei level N). */
    var debugStartLevel = 0
    /** Debug builds only: stage to jump to in that level (adb --ei stage N; large N = last stage). */
    var debugStartStage = 0

    fun go(r: Route) { stack.add(r) }
    fun replace(r: Route) { if (stack.isNotEmpty()) stack.removeAt(stack.size - 1); stack.add(r) }
    fun reset(r: Route) { stack.clear(); stack.add(r) }
    fun back(): Boolean {
        when (popup) {
            null -> {}
            // Back on an update popup counts as "Later", same as the button
            is Popup.UpdateAvailable -> { postponeUpdate(); return true }
            Popup.UpdateReady -> { laterUpdateReady(); return true }
            else -> { popup = null; return true }
        }
        if (stack.size <= 1) return false
        stack.removeAt(stack.size - 1)
        svc.back()
        return true
    }

    fun showToast(msg: String) { toast = msg; toastId++ }

    fun postCue(type: Int, value: Int) { cue = Cue(type, value, ++cueSeq) }

    /** Theme shown on the home diorama: player override or the current world's theme. */
    /** World shown on the home diorama: the one of the player's next level. */
    fun homeWorld(): Int = com.ngstudio.crowdrush.world.Worlds.forLevel(svc.profile.value.maxUnlocked)

    fun refreshDiorama() = engine.showDiorama(homeWorld(), Economy.cosmetics(svc.profile.value),
        com.ngstudio.crowdrush.world.Factions.idForLevel(svc.profile.value.maxUnlocked))

    fun play(level: Int) {
        val p = svc.profile.value
        if (!p.isUnlocked(level)) return
        gameNonce++
        val r = Route.Game(level, gameNonce)
        if (route is Route.Game) replace(r) else go(r)
    }

    fun ensureDailyState() {
        svc.profile.update { Quests.ensureToday(it) }
    }
}
