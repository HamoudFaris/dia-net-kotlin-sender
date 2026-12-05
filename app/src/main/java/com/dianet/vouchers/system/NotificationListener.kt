package com.dianet.vouchers.system

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.dianet.vouchers.data.AppGraph
import com.dianet.vouchers.data.Engine
import com.dianet.vouchers.domain.DepositParser

/**
 * يستقبل كل إشعارات الهاتف لكنه يتجاهل فوراً (بفحص اسم الحزمة في الذاكرة) أي تطبيق
 * ليس محفظة مفعّلة، فلا يستهلك موارد تُذكر.
 */
class DiaNetNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        AppGraph.init(applicationContext)
        AppGraph.io.execute { AppGraph.wallets() }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return
        if (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        AppGraph.init(applicationContext)
        if (AppGraph.quickWatchedApp(pkg) == false) return   // أسرع مسار: ليس محفظة

        val ex = sbn.notification.extras
        val text = buildString {
            append(ex.getCharSequence(Notification.EXTRA_TITLE) ?: "")
            append(' ')
            append(ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT) ?: "")
        }.trim()
        if (text.isEmpty()) return

        AppGraph.io.execute {
            val w = AppGraph.wallets().firstOrNull { it.matchesApp(pkg) } ?: return@execute
            // النص الكامل (BIG_TEXT) يحتوي الرقم غالباً، بينما النص المختصر قد يقطع الاسم والرقم
            val big = ex.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            val small = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            val kws = w.keywordList()
            val usable = listOfNotNull(big, small, text).firstOrNull { DepositParser.looksLikeDeposit(it, kws) }
            if (usable != null) {
                Engine.enqueue("APP", pkg, usable)
                Engine.processPending()
            }
        }
    }
}
