package com.dianet.vouchers.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.dianet.vouchers.data.AppGraph
import com.dianet.vouchers.data.BackupManager
import com.dianet.vouchers.data.Engine
import com.dianet.vouchers.domain.DepositParser

/** مسجّل في الـManifest: يعمل حتى والتطبيق مغلق. يحفظ الرسالة فوراً ثم يعالجها. */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val msgs = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (msgs.isEmpty()) return
        // دمج أجزاء الرسالة الطويلة حسب المرسل
        val grouped = LinkedHashMap<String, StringBuilder>()
        msgs.forEach { m -> grouped.getOrPut(m.originatingAddress ?: "") { StringBuilder() }.append(m.messageBody ?: "") }

        val pending = goAsync()
        AppGraph.init(context)
        AppGraph.io.execute {
            var queued = false
            try {
                val wallets = AppGraph.wallets()
                grouped.forEach { (sender, body) ->
                    val text = body.toString()
                    // فلترة مبكرة رخيصة: وسم المحفظة ثم كلمة "اضيف". غير ذلك يُهمل فوراً.
                    val w = wallets.firstOrNull { it.matchesSms(sender) }
                    if (w != null && DepositParser.looksLikeDeposit(text, w.keywordList())) {
                        Engine.enqueue("SMS", sender, text); queued = true
                    }
                }
            } finally {
                pending.finish()
            }
            if (queued) Engine.processPending()
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        AppGraph.init(context)
        BackupWorker.schedule(context)
        MonitorService.startIfEnabled(context)
    }
}

class ProcessWorker(ctx: Context, p: WorkerParameters) : Worker(ctx, p) {
    override fun doWork(): Result {
        AppGraph.init(applicationContext)
        Engine.processPending()
        return Result.success()
    }

    companion object {
        fun enqueue(ctx: Context) {
            androidx.work.WorkManager.getInstance(ctx).enqueueUniqueWork(
                "process_inbox", ExistingWorkPolicy.APPEND_OR_REPLACE, OneTimeWorkRequestBuilder<ProcessWorker>().build()
            )
        }

        /** إعادة فحص بعد دقائق (للإشعارات التي تنتظر الرسالة النصية). */
        fun enqueueDelayed(ctx: Context, minutes: Long) {
            androidx.work.WorkManager.getInstance(ctx).enqueueUniqueWork(
                "process_inbox_delayed", ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<ProcessWorker>().setInitialDelay(minutes, java.util.concurrent.TimeUnit.MINUTES).build()
            )
        }
    }
}

class BackupWorker(ctx: Context, p: WorkerParameters) : Worker(ctx, p) {
    override fun doWork(): Result {
        AppGraph.init(applicationContext)
        BackupManager.runIfDue(applicationContext)
        return Result.success()
    }

    companion object {
        fun schedule(ctx: Context) {
            androidx.work.WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
                "backup_check", androidx.work.ExistingPeriodicWorkPolicy.KEEP,
                androidx.work.PeriodicWorkRequestBuilder<BackupWorker>(15, java.util.concurrent.TimeUnit.MINUTES).build()
            )
        }
    }
}
