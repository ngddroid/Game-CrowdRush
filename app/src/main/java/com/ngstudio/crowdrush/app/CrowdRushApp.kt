package com.ngstudio.crowdrush.app

import android.app.Application
import com.ngstudio.crowdrush.notify.Notifier
import com.ngstudio.crowdrush.notify.PushService
import com.ngstudio.crowdrush.telemetry.Telemetry

class CrowdRushApp : Application() {
    lateinit var services: Services
        private set

    override fun onCreate() {
        super.onCreate()
        Telemetry.init(this)
        Notifier.createChannels(this)
        services = Services(this)
        val p = services.profile.value
        Telemetry.userProperty("max_level", (p.maxUnlocked / 10 * 10).toString())
        PushService.syncTopic(p.settings.notifications)
    }
}
