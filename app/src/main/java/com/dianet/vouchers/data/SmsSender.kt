package com.dianet.vouchers.data

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

enum class SendResult { OK, FAILED, UNKNOWN }

object SmsSender {
    private val counter = AtomicInteger(0)

    /** يحجب الخيط حتى يصل تأكيد الإرسال من الشبكة (حتى 40 ثانية). لا يُستدعى من الخيط الرئيسي. */
    fun send(ctx: Context, phone: String, text: String, subId: Int): SendResult {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            return SendResult.FAILED
        }
        val action = "com.dianet.vouchers.SMS_SENT_${counter.incrementAndGet()}"
        return try {
            val sm = smsManager(ctx, subId)
            val parts = sm.divideMessage(text)
            val latch = CountDownLatch(parts.size)
            val failed = AtomicBoolean(false)
            val rx = object : BroadcastReceiver() {
                override fun onReceive(c: Context?, i: Intent?) {
                    if (resultCode != Activity.RESULT_OK) failed.set(true)
                    latch.countDown()
                }
            }
            ContextCompat.registerReceiver(ctx, rx, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
            try {
                val pi = PendingIntent.getBroadcast(
                    ctx, counter.get(), Intent(action).setPackage(ctx.packageName), PendingIntent.FLAG_IMMUTABLE
                )
                if (parts.size > 1) {
                    sm.sendMultipartTextMessage(phone, null, ArrayList(parts), ArrayList(parts.map { pi }), null)
                } else {
                    sm.sendTextMessage(phone, null, text, pi, null)
                }
                val done = latch.await(40, TimeUnit.SECONDS)
                when {
                    !done -> SendResult.UNKNOWN
                    failed.get() -> SendResult.FAILED
                    else -> SendResult.OK
                }
            } finally {
                try { ctx.unregisterReceiver(rx) } catch (_: Throwable) {}
            }
        } catch (_: Throwable) {
            SendResult.FAILED
        }
    }

    private fun smsManager(ctx: Context, subId: Int): SmsManager =
        if (Build.VERSION.SDK_INT >= 31) {
            val base = ctx.getSystemService(SmsManager::class.java)
            if (subId != -1) base.createForSubscriptionId(subId) else base
        } else {
            @Suppress("DEPRECATION")
            if (subId != -1) SmsManager.getSmsManagerForSubscriptionId(subId) else SmsManager.getDefault()
        }
}
