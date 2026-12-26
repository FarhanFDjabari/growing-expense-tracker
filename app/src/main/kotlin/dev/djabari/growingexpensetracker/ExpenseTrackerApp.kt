package dev.djabari.growingexpensetracker

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class ExpenseTrackerApp : Application() {
    @Inject lateinit var upkeep: Upkeep

    override fun onCreate() {
        super.onCreate()
        upkeep.start()
    }
}
