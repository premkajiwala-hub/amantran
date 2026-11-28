package com.amantran.app

import android.app.Application
import com.amantran.app.ui.AppController

class AmantranApplication : Application() {
    /** One controller for the whole app, shared by the screens and the Next-guest bubble. */
    val controller: AppController by lazy { AppController(this) }
}
