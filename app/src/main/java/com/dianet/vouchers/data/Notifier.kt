package com.dianet.vouchers.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.dianet.vouchers.R
import com.dianet.vouchers.ui.MainActivity

object Notifier {
    const val CH_ALERTS = "dianet_alerts"
    const val CH_MONITOR = "dianet_monitor"

    fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CH_ALERTS, "تنبيهات النظام", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_MONITOR, "حالة المراقبة", NotificationManager.IMPORTANCE_LOW))
    }

    fun openAppIntent(ctx: Context): PendingIntent =
        PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    fun monitorNotification(ctx: Context): android.app.Notification {
        ensureChannels(ctx)
        return NotificationCompat.Builder(ctx, CH_MONITOR)
            .setSmallIcon(R.drawable.ic_stat_dianet)
            .setContentTitle("ضياء نت يعمل")
            .setContentText("مراقبة المحافظ مفعّلة")
            .setOngoing(true)
            .setContentIntent(openAppIntent(ctx))
            .build()
    }

    fun alert(title: String, text: String) {
        val ctx = AppGraph.appContext
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannels(ctx)
        val n = NotificationCompat.Builder(ctx, CH_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_dianet)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openAppIntent(ctx))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify((System.currentTimeMillis() % 1_000_000).toInt(), n)
    }
}
