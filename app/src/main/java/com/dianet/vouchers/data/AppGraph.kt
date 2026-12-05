package com.dianet.vouchers.data

import android.content.Context
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** نقطة الوصول المشتركة (قاعدة البيانات، الإعدادات، خيط المعالجة الواحد). آمنة للاستدعاء من أي مكوّن. */
object AppGraph {
    lateinit var appContext: Context
        private set
    lateinit var db: AppDatabase
        private set
    lateinit var settings: SettingsStore
        private set

    /** خيط واحد لكل العمل الثقيل: يمنع تداخل معالجة الإشعارات والرسائل. */
    val io: ExecutorService = Executors.newSingleThreadExecutor()

    /** مؤقّت خفيف لإعادة فحص الإشعارات المنتظرة للرسالة النصية. */
    val timer: java.util.concurrent.ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor()

    @Volatile private var inited = false
    @Volatile private var walletCache: List<WalletEntity>? = null

    @Synchronized
    fun init(ctx: Context) {
        if (inited) return
        appContext = ctx.applicationContext
        db = AppDatabase.build(appContext)
        settings = SettingsStore(appContext)
        inited = true
    }

    /** يجب استدعاؤها خارج الخيط الرئيسي. */
    fun refreshWallets() {
        walletCache = db.wallets().all().filter { it.enabled }
    }

    fun wallets(): List<WalletEntity> {
        walletCache?.let { return it }
        refreshWallets()
        return walletCache ?: emptyList()
    }

    /** فحص سريع بالذاكرة قبل أي عمل: هل هذا المرسل/التطبيق من محفظة مفعّلة؟ null = الكاش غير جاهز. */
    fun quickWatchedApp(pkg: String): Boolean? {
        val c = walletCache ?: return null
        return c.any { it.matchesApp(pkg) }
    }

    fun seedIfEmpty() {
        if (db.wallets().all().isEmpty()) {
            // القيم مأخوذة من رسائل حقيقية. حدّد تطبيق كل محفظة من شاشة المحافظ لتفعيل الالتقاط من الإشعارات.
            db.wallets().insert(WalletEntity(name = "جيب", smsTag = "Jaib", allowApp = true, keywords = "اضيف,اضف,اضافه"))
            db.wallets().insert(WalletEntity(name = "جوالي", smsTag = "Jawali", allowApp = true, keywords = "استلمت"))
            db.wallets().insert(WalletEntity(name = "ONE كاش", smsTag = "ONE Cash", allowApp = true, keywords = "اضيف,استلمت"))
            refreshWallets()
        }
    }
}
