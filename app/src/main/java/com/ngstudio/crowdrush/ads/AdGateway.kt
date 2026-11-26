package com.ngstudio.crowdrush.ads

import androidx.compose.runtime.mutableStateOf

/**
 * Single seam for ads. Debug builds use [SimulatedAdGateway] (a test-ad overlay, no network);
 * release builds use [NoAdGateway] until a real SDK (AdMob / AppLovin) is plugged in here.
 */
interface AdGateway {
    val canShowRewarded: Boolean
    fun showRewarded(placement: String, onResult: (Boolean) -> Unit)
}

class AdRequest(val placement: String, val onResult: (Boolean) -> Unit)

class SimulatedAdGateway : AdGateway {
    val request = mutableStateOf<AdRequest?>(null)
    override val canShowRewarded = true
    override fun showRewarded(placement: String, onResult: (Boolean) -> Unit) {
        request.value = AdRequest(placement, onResult)
    }

    fun finish(granted: Boolean) {
        val r = request.value ?: return
        request.value = null
        r.onResult(granted)
    }
}

class NoAdGateway : AdGateway {
    override val canShowRewarded = false
    override fun showRewarded(placement: String, onResult: (Boolean) -> Unit) = onResult(false)
}
