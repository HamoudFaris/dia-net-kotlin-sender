package com.dianet.vouchers.system

import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.service.notification.NotificationListenerService
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.dianet.vouchers.data.AppGraph
import com.dianet.vouchers.data.Notifier

/** خدمة تشغيل دائم خفيفة: تبقي العملية حيّة وتعيد ربط مستمع الإشعارات إن انفصل. */
class MonitorService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AppGraph.init(applicationContext)
        try {
            ServiceCompat.startForeground(
                this, 1001, Notifier.monitorNotification(this),
                if (Build.VERSION.SDK_INT >= 34) android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
            )
        } catch (_: Throwable) {
            stopSelf(); return START_NOT_STICKY
        }
        running = true
        try {
            NotificationListenerService.requestRebind(ComponentName(this, DiaNetNotificationListener::class.java))
        } catch (_: Throwable) {}
        AppGraph.io.execute { try { com.dianet.vouchers.data.Engine.processPending() } catch (_: Throwable) {} }
        return START_STICKY
    }

    override fun onDestroy() { running = false; super.onDestroy() }

    companion object {
        @Volatile var running = false

        fun startIfEnabled(ctx: Context) {
            AppGraph.init(ctx)
            val s = AppGraph.settings.flow.value
            if (s.keepAlive && s.monitoring) {
                try { ContextCompat.startForegroundService(ctx, Intent(ctx, MonitorService::class.java)) } catch (_: Throwable) {}
            }
        }

        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, MonitorService::class.java)) }
    }
}
