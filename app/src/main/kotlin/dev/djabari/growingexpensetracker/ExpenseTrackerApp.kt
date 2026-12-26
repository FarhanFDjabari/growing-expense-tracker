package dev.djabari.growingexpensetracker

import android.app.Application
import android.content.res.Configuration
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class ExpenseTrackerApp : Application() {
    @Inject lateinit var upkeep: Upkeep

    override fun onCreate() {
        super.onCreate()
        Language.start(this)
        upkeep.start()
    }

    /** Also when the user changes the language of the phone, or of this app in the phone's settings. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        Language.start(this)
        upkeep.redraw()
    }
}
