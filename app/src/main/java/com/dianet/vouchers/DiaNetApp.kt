package com.dianet.vouchers

import android.app.Application
import com.dianet.vouchers.data.AppGraph
import com.dianet.vouchers.data.Notifier
import com.dianet.vouchers.system.BackupWorker

class DiaNetApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppGraph.init(this)
        Notifier.ensureChannels(this)
        BackupWorker.schedule(this)
        AppGraph.io.execute {
            try { AppGraph.seedIfEmpty(); com.dianet.vouchers.data.Engine.processPending() } catch (_: Throwable) {}
        }
    }
}
