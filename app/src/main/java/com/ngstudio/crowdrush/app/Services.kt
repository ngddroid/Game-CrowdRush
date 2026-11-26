package com.ngstudio.crowdrush.app

import android.app.Application
import androidx.compose.runtime.staticCompositionLocalOf
import com.ngstudio.crowdrush.BuildConfig
import com.ngstudio.crowdrush.ads.AdGateway
import com.ngstudio.crowdrush.ads.NoAdGateway
import com.ngstudio.crowdrush.ads.SimulatedAdGateway
import com.ngstudio.crowdrush.audio.Haptics
import com.ngstudio.crowdrush.audio.MusicDirector
import com.ngstudio.crowdrush.audio.SoundBank
import com.ngstudio.crowdrush.data.ProfileStore

/** App-wide services (simple service locator; created once in [CrowdRushApp]). */
class Services(app: Application) {
    val profile = ProfileStore(app)
    val sounds = SoundBank(app)
    val music = MusicDirector(app)
    val haptics = Haptics(app)
    val ads: AdGateway = if (BuildConfig.DEBUG) SimulatedAdGateway() else NoAdGateway()
    val debug = BuildConfig.DEBUG

    init { applySettings() }

    fun applySettings() {
        val s = profile.value.settings
        sounds.enabled = s.sfx
        haptics.enabled = s.haptics
        music.enabled = s.music
    }

    fun tap() { sounds.play("ui_tap", 0.7f); haptics.play(0) }
    fun back() { sounds.play("ui_back", 0.7f); haptics.play(0) }
}

val LocalServices = staticCompositionLocalOf<Services> { error("Services not provided") }
