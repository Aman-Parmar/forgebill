package com.singhsec.forgebill

import android.app.Application
import com.singhsec.forgebill.work.ReminderWorker

class HammerBillApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ReminderWorker.schedule(this)
    }
}
