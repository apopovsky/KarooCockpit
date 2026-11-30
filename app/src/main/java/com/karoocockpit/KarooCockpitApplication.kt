package com.karoocockpit

import android.app.Application
import timber.log.Timber

class KarooCockpitApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Timber.plant(Timber.DebugTree())
    }
}
