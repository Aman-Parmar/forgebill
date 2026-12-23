package com.singhsec.forgebill

import android.app.Application
import androidx.work.Configuration
import com.singhsec.forgebill.work.ReminderWorker

class HammerBillApp : Application(), Configuration.Provider {
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    override fun onCreate() {
        super.onCreate()
        try {
            ReminderWorker.schedule(this)
        } catch (e: Exception) {
            // Reminders are best-effort; never crash app startup for them.
        }
    }
}
