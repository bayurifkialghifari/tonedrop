package com.karuhundeveloper.tonedrop.core

import android.content.Context
import androidx.core.content.edit
import com.karuhundeveloper.tonedrop.dsp.ModemProfile

/**
 * Minimal preferences storing only the selected acoustic band profile.
 * Payloads and logs are never persisted.
 */
object Prefs {
    private const val FILE_NAME = "tonedrop_prefs"
    private const val KEY_PROFILE = "profile"

    fun profile(context: Context): ModemProfile {
        val prefs = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
        return ModemProfile.fromPrefKey(prefs.getString(KEY_PROFILE, null))
    }

    fun setProfile(context: Context, profile: ModemProfile) {
        context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_PROFILE, profile.prefKey)
        }
    }
}
