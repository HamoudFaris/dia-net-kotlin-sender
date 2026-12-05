package com.dianet.vouchers.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object Kind { const val MAIN = 0; const val OFFER = 1 }
object CardStatus { const val AVAILABLE = 0; const val USED = 1; const val RESERVED = 2 }
object SaleStatus { const val COMPLETED = 0; const val FAILED = 1; const val DUPLICATE = 2 }

/** أسباب عدم الاكتمال (تُخزَّن كنص ثابت). */
object Reason {
    const val NONE = "NONE"
    const val ALT_ID = "ALT_ID"                 // رقم بديل يخفي بيانات العميل
    const val PARTIAL_PHONE = "PARTIAL_PHONE"   // رقم ناقص من الشركة
    const val MASKED_PHONE = "MASKED_PHONE"     // رقم مُقنَّع بنجوم
    const val MISSING_DATA = "MISSING_DATA"     // لا رقم في الرسالة
    const val NO_PACKAGE = "NO_PACKAGE"         // مبلغ لا يطابق سعر أي باقة
    const val NO_STOCK = "NO_STOCK"             // نفد المخزون
    const val SMS_FAILED = "SMS_FAILED"         // فشل إرسال الرسالة
    const val SEND_UNKNOWN = "SEND_UNKNOWN"     // لم يصل تأكيد الإرسال
    const val REWARD_NO_STOCK = "REWARD_NO_STOCK"
    const val INTERRUPTED = "INTERRUPTED"       // توقفت المعالجة قبل اكتمالها
    const val DUPLICATE = "DUPLICATE"           // إشعار مكرر تم تجاهله

    fun label(r: String) = when (r) {
        ALT_ID -> "رقم بديل"
        PARTIAL_PHONE -> "رقم ناقص"
        MASKED_PHONE -> "رقم مُقنَّع"
        MISSING_DATA -> "بيانات ناقصة"
        NO_PACKAGE -> "مبلغ لا يطابق باقة"
        NO_STOCK -> "نفد المخزون"
        SMS_FAILED -> "فشل الإرسال"
        SEND_UNKNOWN -> "إرسال غير مؤكد"
        REWARD_NO_STOCK -> "نفد مخزون الهدية"
        INTERRUPTED -> "معالجة متوقفة"
        DUPLICATE -> "مكرر (تم تجاهله)"
        else -> ""
    }
}

@Entity(tableName = "packages")
data class PackageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val price: Int = 0,
    val kind: Int = Kind.MAIN,
    val enabled: Boolean = true,
    val lastAlertLevel: Int = Int.MAX_VALUE,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "cards",
    indices = [Index(value = ["code"], unique = true), Index(value = ["packageId", "status"]), Index("batchId")]
)
data class CardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageId: Long,
    val code: String,
    val status: Int = CardStatus.AVAILABLE,
    val batchId: Long = 0,
    val addedAt: Long = System.currentTimeMillis(),
    val usedAt: Long = 0,
    val usedBy: String = ""
)

@Entity(tableName = "batches")
data class BatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageId: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val source: String = "",
    val count: Int = 0,
    val label: String = ""
)

@Entity(tableName = "customers")
data class CustomerEntity(
    @PrimaryKey val phone: String,
    val name: String,
    val firstSeen: Long,
    val lastSeen: Long
)

@Entity(tableName = "sales", indices = [Index("timestamp"), Index("phone"), Index("status")])
data class SaleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val status: Int = SaleStatus.COMPLETED,
    val reason: String = Reason.NONE,
    val walletName: String = "",
    val customerName: String = "",
    val phone: String = "",
    val packageId: Long = 0,
    val packageName: String = "",
    val amount: Int = 0,
    val cardCode: String = "",
    val source: String = "",           // SMS | APP | MANUAL
    val raw: String = "",
    val balance: Int? = null,
    val note: String = "",
    val isReward: Boolean = false,
    val resolved: Boolean = false,
    val suggestion: String = ""
)

@Entity(tableName = "wallets")
data class WalletEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val smsTag: String = "",
    val appPackage: String = "",
    val allowSms: Boolean = true,
    val allowApp: Boolean = true,
    val enabled: Boolean = true,
    /** الكلمات التي تبدأ بها رسالة الإيداع في هذه المحفظة، مفصولة بفاصلة (مثل: اضيف,اضف). */
    val keywords: String = "اضيف,اضف,اضافه"
) {
    fun keywordList(): List<String> = keywords.split(',', '،').map { it.trim() }.filter { it.isNotEmpty() }

    /** مقارنة الوسم دون اعتبار للمسافات وحالة الأحرف (ONE Cash = ONECash). */
    fun matchesSms(sender: String): Boolean =
        allowSms && smsTag.isNotBlank() &&
            sender.replace(" ", "").contains(smsTag.replace(" ", ""), ignoreCase = true)

    fun matchesApp(pkg: String): Boolean = allowApp && appPackage.isNotBlank() && appPackage == pkg
}

@Entity(tableName = "rules")
data class RuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val allPackages: Boolean = false,
    val packageIdsCsv: String = "",
    val threshold: Int = 5,
    val rewardPackageId: Long = 0,
    val enabled: Boolean = true,
    val showInSms: Boolean = true
)

@Entity(tableName = "progress", primaryKeys = ["ruleId", "phone"])
data class ProgressEntity(
    val ruleId: Long,
    val phone: String,
    val progress: Int = 0,
    val rewardsEarned: Int = 0
)

@Entity(tableName = "events")
data class InboundEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val source: String,
    val sender: String,
    val body: String,
    val receivedAt: Long = System.currentTimeMillis(),
    val status: Int = 0                // 0 جديد، 2 قيد المعالجة، 1 انتهى
)

@Entity(tableName = "dedupe")
data class DedupeEntity(@PrimaryKey val key: String, val ts: Long, val src: String = "")

data class PackageStock(
    @Embedded val pkg: PackageEntity,
    val available: Int,
    val used: Int,
    val reserved: Int
)

data class BatchView(
    @Embedded val batch: BatchEntity,
    val remaining: Int
)

data class Agg(val label: String, val cnt: Int, val total: Long)
data class CustomerAgg(val phone: String, val name: String, val cnt: Int, val total: Long)
data class RuleProgressView(val ruleId: Long, val ruleName: String, val threshold: Int, val progress: Int, val rewardsEarned: Int)
