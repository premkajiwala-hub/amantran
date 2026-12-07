package com.amantran.app

import android.app.Application
import com.amantran.app.data.SettingsStore
import com.amantran.app.model.L10n
import com.amantran.app.model.Lang
import com.amantran.app.ui.AppController
import java.util.Locale

class AmantranApplication : Application() {
    /** One controller for the whole app, shared by the screens and the Next-guest bubble. */
    val controller: AppController by lazy { AppController(this) }

    override fun onCreate() {
        super.onCreate()
        com.amantran.app.platform.SendLog.init(this)
        // The app speaks the host's chosen language; before they choose, the phone's language if it's Hindi or Gujarati.
        val chosen = SettingsStore(this).appLanguage
        L10n.lang = if (chosen.isNotEmpty()) Lang.of(chosen) else Lang.of(Locale.getDefault().language)
    }
}
