package com.karuhundeveloper.tonedrop

import android.app.Application
import com.karuhundeveloper.tonedrop.core.ModemState
import com.karuhundeveloper.tonedrop.core.Prefs

class ToneDropApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ModemState.setProfile(Prefs.profile(this))
    }
}
