package com.dianet.vouchers.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dianet.vouchers.data.*
import com.dianet.vouchers.domain.CardCodeParser
import com.dianet.vouchers.domain.ParseResult
import com.dianet.vouchers.system.PdfCardExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar

data class ArchiveFilter(val status: Int = SaleStatus.COMPLETED, val reason: String = "", val q: String = "", val onlyOpen: Boolean = true)
data class CardFilter(val pkg: Long = 0, val status: Int = -1, val q: String = "")
data class SalesFilter(val period: String = "MONTH", val pkg: Long = 0)

data class FeedState(
    val pkgId: Long = 0,
    val mode: Int = 0,                 // 0 لصق نص، 1 ملف PDF
    val rawText: String = "",
    val pdfUri: Uri? = null,
    val pdfName: String = "",
    val pdfPages: Int = 0,
    val sortedRead: Boolean = false,
    val forcedLength: String = "",
    val expected: String = "",
    val result: ParseResult? = null,
    val existing: Set<String> = emptySet(),
    val loading: Boolean = false,
    val info: String = ""
)

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppGraph.db
    val settings = AppGraph.settings.flow
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 16)

    private fun io(block: suspend () -> Unit) { viewModelScope.launch(Dispatchers.IO) { block() } }
    private fun say(s: String) { messages.tryEmit(s) }
    private fun <T> Flow<T>.state(init: T) = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), init)

    // ───────── تدفقات القراءة ─────────
    val stock = db.packages().stockFlow().state(emptyList())
    val wallets = db.wallets().flow().state(emptyList())
    val rules = db.rules().flow().state(emptyList())
    val openFailures = db.sales().openFailures().state(0)
    val reservedCount = db.cards().reservedCount().state(0)
    val reservedCards = db.cards().reserved().state(emptyList())

    private val ticker = flow { while (true) { emit(Unit); delay(60_000) } }
    val todayCount = ticker.flatMapLatest { db.sales().countSince(dayStart()) }.state(0)
    val todaySum = ticker.flatMapLatest { db.sales().sumSince(dayStart()) }.state(0L)
    val monthCount = ticker.flatMapLatest { db.sales().countSince(monthStart()) }.state(0)
    val monthSum = ticker.flatMapLatest { db.sales().sumSince(monthStart()) }.state(0L)

    // الأرشيف
    val archiveFilter = MutableStateFlow(ArchiveFilter())
    val archive = archiveFilter.flatMapLatest { f ->
        db.sales().archive(f.status, f.reason, f.q.trim(), if (f.onlyOpen) 1 else 0)
    }.state(emptyList())

    // إدارة المخزون
    val cardFilter = MutableStateFlow(CardFilter())
    val cards = cardFilter.flatMapLatest { f -> if (f.pkg == 0L) flowOf(emptyList()) else db.cards().search(f.pkg, f.status, f.q.trim()) }.state(emptyList())
    val batches = cardFilter.map { it.pkg }.distinctUntilChanged()
        .flatMapLatest { if (it == 0L) flowOf(emptyList()) else db.batches().forPackage(it) }.state(emptyList())

    // التغذية
    val feed = MutableStateFlow(FeedState())
    val last20 = feed.map { it.pkgId }.distinctUntilChanged()
        .flatMapLatest { if (it == 0L) flowOf(emptyList()) else db.cards().last20(it) }.state(emptyList())

    // المبيعات
    val salesFilter = MutableStateFlow(SalesFilter())
    private val range = salesFilter.map { periodRange(it.period) }
    val byPackage = range.flatMapLatest { db.sales().byPackage(it.from, it.to) }.state(emptyList())
    val series = range.flatMapLatest { db.sales().series(it.from, it.to, it.fmt) }.state(emptyList())
    val topCustomers = salesFilter.flatMapLatest { f -> val r = periodRange(f.period); db.sales().topCustomers(r.from, r.to, f.pkg) }.state(emptyList())

    val customerPhone = MutableStateFlow("")
    val customerSales = customerPhone.flatMapLatest { if (it.isBlank()) flowOf(emptyList()) else db.sales().forCustomer(it) }.state(emptyList())
    val customerProgress = customerPhone.flatMapLatest { if (it.isBlank()) flowOf(emptyList()) else db.rules().progressViews(it) }.state(emptyList())

    val manualPkg = MutableStateFlow(0L)
    val nextCard = manualPkg.flatMapLatest { if (it == 0L) flowOf(null) else db.cards().nextFlow(it) }.state(null)

    val backups = MutableStateFlow<List<BackupFile>>(emptyList())

    // ───────── الباقات ─────────
    fun savePackage(p: PackageEntity, done: () -> Unit = {}) = io {
        val err = Repo.savePackage(p); if (err != null) say(err) else { say("تم الحفظ"); done() }
    }
    fun deletePackage(id: Long) = io { say(Repo.deletePackage(id) ?: "تم الحذف") }

    // ───────── التغذية ─────────
    fun feedSelect(id: Long) { feed.update { FeedState(pkgId = id) } }
    fun feedMode(m: Int) { feed.update { it.copy(mode = m, result = null, existing = emptySet(), info = "") } }
    fun feedExpected(v: String) { feed.update { it.copy(expected = v.filter { c -> c.isDigit() }) } }
    fun feedForcedLength(v: String) { feed.update { it.copy(forcedLength = v.filter { c -> c.isDigit() }.take(3)) } }
    fun feedText(v: String) { feed.update { it.copy(rawText = v) } }

    fun feedParseText() = io {
        val f = feed.value
        runParse(f, f.rawText, null)
    }

    fun feedPickPdf(uri: Uri, name: String) = io {
        feed.update { it.copy(loading = true, pdfUri = uri, pdfName = name, info = "") }
        readPdf(uri, name, feed.value.sortedRead)
    }

    fun feedToggleSorted() = io {
        val f = feed.value
        val u = f.pdfUri ?: return@io
        feed.update { it.copy(sortedRead = !f.sortedRead, loading = true) }
        readPdf(u, f.pdfName, !f.sortedRead)
    }

    fun feedReparse() = io {
        val f = feed.value
        if (f.mode == 0) runParse(f, f.rawText, null)
        else f.pdfUri?.let { readPdf(it, f.pdfName, f.sortedRead) }
    }

    private fun readPdf(uri: Uri, name: String, sorted: Boolean) {
        val r = PdfCardExtractor.read(getApplication(), uri, sorted)
        if (r.error != null) {
            feed.update { it.copy(loading = false, result = null, info = r.error) }
        } else {
            runParse(feed.value.copy(pdfPages = r.pages), r.text, r.pages)
        }
    }

    private fun runParse(f: FeedState, text: String, pages: Int?) {
        val res = CardCodeParser.parse(text, f.forcedLength.toIntOrNull())
        val existing = Repo.findExisting(res.codes)
        feed.update {
            it.copy(
                loading = false, result = res, existing = existing, pdfPages = pages ?: it.pdfPages,
                info = if (res.codes.isEmpty()) "لم يُعثر على أكواد. جرّب طريقة القراءة الأخرى أو حدد طول الكود." else ""
            )
        }
    }

    fun feedApprove() = io {
        val f = feed.value
        val r = f.result ?: return@io
        val fresh = r.codes.filter { it !in f.existing }
        if (f.pkgId == 0L || fresh.isEmpty()) { say("لا توجد كروت جديدة للاعتماد"); return@io }
        val label = if (f.mode == 1) f.pdfName else "لصق نص"
        val (ok, dup) = Repo.feedCards(f.pkgId, fresh, if (f.mode == 1) "PDF" else "TEXT", label)
        say("أُضيف $ok كرتاً" + if (dup > 0) " (تجاوز $dup مكرر)" else "")
        feed.update { FeedState(pkgId = it.pkgId) }
    }

    // ───────── إدارة المخزون ─────────
    fun setCardFilter(f: CardFilter) { cardFilter.value = f }
    fun deleteCards(ids: List<Long>) = io { say("حُذف ${db.cards().deleteUnused(ids)} كرتاً (المستخدمة لا تُحذف)") }
    fun deleteBatch(id: Long) = io {
        val n = db.cards().deleteBatchUnused(id)
        db.batches().delete(id); say("حُذفت الدفعة وفيها $n كرتاً غير مستخدم")
    }
    fun editCard(id: Long, code: String) = io {
        try { say(if (db.cards().updateCode(id, code.trim()) > 0) "تم التعديل" else "تعذر التعديل") }
        catch (_: Throwable) { say("الكود موجود مسبقاً") }
    }
    fun releaseReserved(id: Long) = io { Repo.releaseReserved(id); say("أُرجع الكرت للمخزون") }
    fun confirmReserved(id: Long) = io { Repo.confirmReservedUsed(id); say("اعتُمد الكرت كمستخدم") }

    // ───────── الأرشيف والإرسال ─────────
    fun setArchive(f: ArchiveFilter) { archiveFilter.value = f }
    fun resolve(id: Long, r: Boolean) = io { db.sales().setResolved(id, r) }
    fun deleteSale(id: Long) = io { db.sales().delete(id) }

    fun sendManual(pkgId: Long, phone: String, name: String, count: Boolean, relatedFail: Long = 0, done: (Boolean) -> Unit = {}) = io {
        val r = Engine.sendManual(pkgId, phone, name, count, relatedFail)
        say(r.message); done(r.ok)
    }

    // ───────── المحافظ والعروض ─────────
    fun saveWallet(w: WalletEntity, done: () -> Unit = {}) = io { val e = Repo.saveWallet(w); if (e != null) say(e) else { say("تم الحفظ"); done() } }
    fun deleteWallet(w: WalletEntity) = io { Repo.deleteWallet(w) }
    fun saveRule(r: RuleEntity, done: () -> Unit = {}) = io { val e = Repo.saveRule(r); if (e != null) say(e) else { say("تم الحفظ"); done() } }
    fun deleteRule(id: Long) = io { Repo.deleteRule(id) }

    // ───────── المبيعات ─────────
    fun setSales(f: SalesFilter) { salesFilter.value = f }
    fun openCustomer(phone: String) { customerPhone.value = phone }

    // ───────── الإعدادات والنسخ ─────────
    fun updateSettings(t: (SettingsData) -> SettingsData) = io { AppGraph.settings.update(t) }

    fun refreshBackups() = io { backups.value = BackupManager.list(getApplication()) }
    fun createBackup() = io {
        val f = BackupManager.create(getApplication()); say(if (f != null) "تم إنشاء النسخة" else "فشل إنشاء النسخة")
        backups.value = BackupManager.list(getApplication())
    }
    fun restoreBackup(path: String) = io {
        val e = BackupManager.restore(getApplication(), File(path)); say(e ?: "تمت الاستعادة بنجاح")
        backups.value = BackupManager.list(getApplication())
    }
    fun restoreFromUri(uri: Uri) = io {
        val ctx = getApplication<Application>()
        val tmp = File(ctx.cacheDir, "import.zip")
        try {
            ctx.contentResolver.openInputStream(uri)?.use { i -> tmp.outputStream().use { i.copyTo(it) } }
            say(BackupManager.restore(ctx, tmp) ?: "تمت الاستعادة بنجاح")
        } catch (t: Throwable) { say("تعذر قراءة الملف") } finally { tmp.delete() }
        backups.value = BackupManager.list(ctx)
    }
    fun deleteBackup(path: String) = io { File(path).delete(); backups.value = BackupManager.list(getApplication()) }
    fun exportBackupTo(path: String, uri: Uri) = io {
        try {
            getApplication<Application>().contentResolver.openOutputStream(uri)?.use { o -> File(path).inputStream().use { it.copyTo(o) } }
            say("تم حفظ النسخة")
        } catch (_: Throwable) { say("تعذر الحفظ") }
    }

    fun runExport(uri: Uri, block: (java.io.OutputStream) -> Unit) = io {
        try {
            getApplication<Application>().contentResolver.openOutputStream(uri)?.use { block(it) }
            say("تم التصدير")
        } catch (t: Throwable) { say("تعذر التصدير: ${t.message}") }
    }

    fun say2(s: String) = say(s)

    companion object {
        fun dayStart(): Long = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        fun monthStart(): Long = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        data class Range(val from: Long, val to: Long, val fmt: String)

        fun periodRange(key: String): Range {
            val now = System.currentTimeMillis()
            return when (key) {
                "DAY" -> Range(dayStart(), now, "%H:00")
                "WEEK" -> Range(dayStart() - 6 * 86_400_000L, now, "%Y-%m-%d")
                "MONTH" -> Range(monthStart(), now, "%Y-%m-%d")
                "YEAR" -> Range(Calendar.getInstance().apply {
                    set(Calendar.DAY_OF_YEAR, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }.timeInMillis, now, "%Y-%m")
                else -> Range(0, now, "%Y-%m")
            }
        }
    }
}
