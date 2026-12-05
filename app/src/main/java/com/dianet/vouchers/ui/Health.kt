package com.dianet.vouchers.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.dianet.vouchers.system.MonitorService

data class HealthItem(val title: String, val ok: Boolean, val hint: String, val fix: Intent?)

object Health {
    fun check(ctx: Context): List<HealthItem> {
        fun has(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        val appSettings = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
        val list = ArrayList<HealthItem>()
        list.add(HealthItem("استقبال الرسائل", has(Manifest.permission.RECEIVE_SMS), "مطلوب لالتقاط إيداعات الرسائل", appSettings))
        list.add(HealthItem("إرسال الرسائل", has(Manifest.permission.SEND_SMS), "مطلوب لإرسال الكروت", appSettings))
        list.add(
            HealthItem(
                "قراءة إشعارات التطبيقات",
                NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName),
                "فعّل الوصول للإشعارات لالتقاط إشعارات المحافظ",
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            )
        )
        list.add(
            HealthItem(
                "استثناء من توفير البطارية", pm.isIgnoringBatteryOptimizations(ctx.packageName),
                "يمنع النظام من إيقاف التطبيق في الخلفية",
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))
            )
        )
        if (Build.VERSION.SDK_INT >= 33) {
            list.add(HealthItem("إظهار الإشعارات", has(Manifest.permission.POST_NOTIFICATIONS), "لعرض تنبيهات النظام", appSettings))
        }
        list.add(HealthItem("خدمة التشغيل الدائم", MonitorService.running, "تبقي التطبيق حيّاً 24 ساعة", null))
        return list
    }

    fun runtimePermissions(): Array<String> {
        val l = mutableListOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.SEND_SMS, Manifest.permission.READ_PHONE_STATE)
        if (Build.VERSION.SDK_INT >= 33) l.add(Manifest.permission.POST_NOTIFICATIONS)
        return l.toTypedArray()
    }
}
