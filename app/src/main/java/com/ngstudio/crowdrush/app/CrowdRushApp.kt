package com.ngstudio.crowdrush.app

import android.app.Application

class CrowdRushApp : Application() {
    lateinit var services: Services
        private set

    override fun onCreate() {
        super.onCreate()
        services = Services(this)
    }
}
