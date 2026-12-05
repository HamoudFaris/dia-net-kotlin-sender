package com.dianet.vouchers.data

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.dianet.vouchers.domain.BackupSchedule
import com.dianet.vouchers.domain.Schedule
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupFile(val name: String, val size: Long, val time: Long, val path: String)

/**
 * النسخة = ملف zip فيه: قاعدة البيانات كاملة + الإعدادات.
 * (لا تتداخل النسخ داخل بعضها كما كان في الكود القديم.)
 */
object BackupManager {
    private val tables = listOf(
        "packages", "batches", "cards", "customers", "sales", "wallets", "rules", "progress"
    )

    fun dir(ctx: Context): File = File(ctx.filesDir, "backups").apply { mkdirs() }

    fun list(ctx: Context): List<BackupFile> =
        (dir(ctx).listFiles { f -> f.extension == "zip" } ?: emptyArray())
            .sortedByDescending { it.lastModified() }
            .map { BackupFile(it.name, it.length(), it.lastModified(), it.absolutePath) }

    fun create(ctx: Context): File? = synchronized(Engine.lock) {
        try {
            val sdb = AppGraph.db.openHelper.writableDatabase
            sdb.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
            val dbFile = ctx.getDatabasePath("dianet.db")
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val out = File(dir(ctx), "dianet-$stamp.zip")
            ZipOutputStream(out.outputStream().buffered()).use { z ->
                z.putNextEntry(ZipEntry("dianet.db")); dbFile.inputStream().use { it.copyTo(z) }; z.closeEntry()
                z.putNextEntry(ZipEntry("settings.json")); z.write(AppGraph.settings.toJson().toByteArray()); z.closeEntry()
            }
            val s = AppGraph.settings.flow.value
            AppGraph.settings.update { it.copy(lastBackup = System.currentTimeMillis()) }
            if (s.backupTreeUri.isNotBlank()) copyToTree(ctx, out, s.backupTreeUri)
            prune(ctx, s.backupKeep)
            out
        } catch (_: Throwable) { null }
    }

    private fun prune(ctx: Context, keep: Int) {
        list(ctx).drop(keep.coerceAtLeast(3)).forEach { File(it.path).delete() }
    }

    fun copyToTree(ctx: Context, file: File, treeUri: String): Boolean = try {
        val tree = DocumentFile.fromTreeUri(ctx, Uri.parse(treeUri))
        val doc = tree?.createFile("application/zip", file.name)
        if (doc == null) false else {
            ctx.contentResolver.openOutputStream(doc.uri)?.use { o -> file.inputStream().use { it.copyTo(o) } }
            true
        }
    } catch (_: Throwable) { false }

    /** يعيد null عند النجاح، أو نص الخطأ. */
    fun restore(ctx: Context, zip: File): String? = synchronized(Engine.lock) {
        val tmp = File(ctx.cacheDir, "restore.db")
        var settingsJson: String? = null
        try {
            tmp.delete()
            var foundDb = false
            ZipInputStream(zip.inputStream().buffered()).use { z ->
                var e = z.nextEntry
                while (e != null) {
                    when (e.name) {
                        "dianet.db" -> { tmp.outputStream().use { z.copyTo(it) }; foundDb = true }
                        "settings.json" -> settingsJson = z.readBytes().toString(Charsets.UTF_8)
                    }
                    e = z.nextEntry
                }
            }
            if (!foundDb) return "الملف ليس نسخة احتياطية صالحة"

            // نسخة أمان قبل الاستبدال
            create(ctx)

            val sdb = AppGraph.db.openHelper.writableDatabase
            val mainVer = sdb.query("PRAGMA user_version").use { it.moveToFirst(); it.getInt(0) }
            sdb.execSQL("ATTACH DATABASE ? AS bk", arrayOf<Any>(tmp.absolutePath))
            try {
                val bkVer = sdb.query("PRAGMA bk.user_version").use { it.moveToFirst(); it.getInt(0) }
                if (bkVer != mainVer) return "إصدار النسخة ($bkVer) لا يطابق إصدار التطبيق ($mainVer)"
                sdb.beginTransaction()
                try {
                    tables.reversed().forEach { sdb.execSQL("DELETE FROM main.$it") }
                    tables.forEach { sdb.execSQL("INSERT INTO main.$it SELECT * FROM bk.$it") }
                    sdb.setTransactionSuccessful()
                } finally { sdb.endTransaction() }
            } finally {
                try { sdb.execSQL("DETACH DATABASE bk") } catch (_: Throwable) {}
            }
            AppGraph.db.invalidationTracker.refreshVersionsAsync()
            settingsJson?.let { AppGraph.settings.restoreFromJson(it) }
            AppGraph.refreshWallets()
            null
        } catch (t: Throwable) {
            "تعذر الاستعادة: ${t.message}"
        } finally { tmp.delete() }
    }

    fun runIfDue(ctx: Context) {
        val s = AppGraph.settings.flow.value
        val sched = Schedule(
            s.backupMode, BackupSchedule.parseTimes(s.backupTimes),
            BackupSchedule.parseInts(s.backupDaysOfWeek, 1..7), BackupSchedule.parseInts(s.backupDaysOfMonth, 1..31),
            s.backupIntervalHours
        )
        if (BackupSchedule.isDue(sched, s.lastBackup, System.currentTimeMillis())) create(ctx)
    }
}
