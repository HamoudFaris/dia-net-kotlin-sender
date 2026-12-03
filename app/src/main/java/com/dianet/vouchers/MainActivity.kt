package com.dianet.vouchers

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ==================== DATA MODELS ====================

data class VoucherCategory(
    val id: String,
    var name: String,
    var price: Int,
    var isOfferOnly: Boolean = false,
    var linkedCategoryIds: List<String> = emptyList(),
    var pointsEnabled: Boolean = false,
    var pointsTarget: Int = 10,
    var rewardFromSameCategory: Boolean = true,
    var rewardOfferCategoryId: String? = null,
    val availableCards: MutableList<String> = mutableListOf(),
    val usedCards: MutableList<String> = mutableListOf(),
    val monthlySoldCount: MutableMap<String, Int> = mutableMapOf()
)

data class WalletConfig(
    val id: String,
    var name: String,
    var smsSenderTag: String,
    var appPackageName: String,
    var allowSms: Boolean = true,
    var allowAppNotification: Boolean = true,
    var enabled: Boolean = true
)

data class ArchiveEntry(
    val id: String,
    val timestamp: String,
    val monthKey: String,
    val completed: Boolean,
    val failReason: String = "",
    val customerName: String = "",
    val phoneOrId: String = "",
    val categoryName: String = "",
    val amount: Int = 0,
    val cardCode: String = "",
    val rawMessage: String = "",
    val walletName: String = ""
)

data class CustomerStat(
    val key: String,
    var name: String,
    var phone: String,
    val countsByCategory: MutableMap<String, Int> = mutableMapOf(),
    val pointsByCategory: MutableMap<String, Int> = mutableMapOf()
)

data class BackupItem(
    val id: String,
    val createdAt: String,
    val label: String,
    val jsonData: String
)

data class SimOption(
    val subscriptionId: Int,
    val label: String
)

data class AppState(
    val darkTheme: Boolean = true,
    val autoThemeByTime: Boolean = true,
    val listenerEnabled: Boolean = true,
    val adminPhone: String = "",
    val lowStockThreshold: Int = 20,
    val notifyAdminOnFailure: Boolean = true,
    val notifyAdminOnLowStock: Boolean = true,
    val selectedSimSubId: Int = -1,
    val globalPointsTarget: Int = 10,
    val globalRewardSameCategory: Boolean = true,
    val promoFooter: String = "شكراً لاشتراكك في شبكة ضياء نت.",
    val footerDoubleSpace: Boolean = false,
    val backupScheduleMode: String = "DAILY",
    val backupTimesText: String = "08:00, 12:00, 22:00",
    val backupDayOfWeek: Int = Calendar.FRIDAY,
    val backupDayOfMonth: Int = 1,
    val lastBackupStamp: String = "",
    val categories: List<VoucherCategory> = emptyList(),
    val wallets: List<WalletConfig> = defaultWallets(),
    val archive: List<ArchiveEntry> = emptyList(),
    val customers: List<CustomerStat> = emptyList(),
    val backups: List<BackupItem> = emptyList(),
    val processedFingerprints: Set<String> = emptySet(),
    val lastBalanceByWallet: Map<String, Int> = emptyMap(),
    val statusBanner: String = "جاهز للمراقبة الآمنة على المحافظ المعتمدة"
) {
    companion object {
        fun defaultWallets(): List<WalletConfig> = listOf(
            WalletConfig(
                id = "jaib",
                name = "جيب",
                smsSenderTag = "Jaib",
                appPackageName = "ye.jaib",
                allowSms = true,
                allowAppNotification = true,
                enabled = true
            ),
            WalletConfig(
                id = "jawali",
                name = "جوالي",
                smsSenderTag = "Jawali",
                appPackageName = "ye.yemenmobile.jawali",
                allowSms = true,
                allowAppNotification = true,
                enabled = true
            ),
            WalletConfig(
                id = "onecash",
                name = "وان كاش",
                smsSenderTag = "ONE Cash",
                appPackageName = "ye.onecash",
                allowSms = true,
                allowAppNotification = true,
                enabled = true
            )
        )
    }
}

// ==================== ENGINE & STATE STORE ====================

object DiaNetStore {
    private const val PREFS_NAME = "dianet_kotlin_vault_v1"
    private const val KEY_STATE_JSON = "state_json"

    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state.asStateFlow()

    private var appContext: Context? = null

    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        try {
            PDFBoxResourceLoader.init(ctx)
        } catch (_: Throwable) {
        }
        try {
            ensureAlertChannel(ctx)
        } catch (_: Throwable) {
        }
        try {
            loadFromPrefs(ctx)
        } catch (_: Throwable) {
        }
        try {
            applyAutoThemeIfNeeded()
        } catch (_: Throwable) {
        }
        try {
            checkScheduledBackup()
        } catch (_: Throwable) {
        }
    }

    fun saveCrashLog(context: Context, throwable: Throwable) {
        try {
            val sw = java.io.StringWriter()
            val pw = java.io.PrintWriter(sw)
            throwable.printStackTrace(pw)
            pw.flush()
            val fullTrace = "${throwable.javaClass.name}: ${throwable.message ?: ""}\n\n$sw"
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString("last_crash_report", fullTrace)
                .apply()
        } catch (_: Throwable) {
        }
    }

    fun getAndClearCrashLog(context: Context): String? {
        return try {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val report = prefs.getString("last_crash_report", null)
            if (report != null) {
                prefs.edit().remove("last_crash_report").apply()
            }
            report
        } catch (_: Throwable) {
            null
        }
    }

    private fun ensureAlertChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "dianet_system_alerts",
                "تنبيهات كروت شبكة ضياء",
                NotificationManager.IMPORTANCE_HIGH
            )
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    fun applyAutoThemeIfNeeded() {
        _state.update { current ->
            if (!current.autoThemeByTime) current
            else {
                val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                val shouldBeDark = hour < 6 || hour >= 18
                if (current.darkTheme == shouldBeDark) current else current.copy(darkTheme = shouldBeDark)
            }
        }
    }

    fun toggleThemeManual() {
        _state.update { it.copy(autoThemeByTime = false, darkTheme = !it.darkTheme) }
        persistNow()
    }

    fun setAutoTheme(enabled: Boolean) {
        _state.update { current ->
            val updated = current.copy(autoThemeByTime = enabled)
            if (enabled) {
                val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                updated.copy(darkTheme = hour < 6 || hour >= 18)
            } else updated
        }
        persistNow()
    }

    private fun nowFormatted(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())

    private fun currentMonthKey(): String =
        SimpleDateFormat("yyyy-MM", Locale.getDefault()).format(Date())

    private fun startsWithDepositKeyword(text: String): Boolean {
        val cleaned = text.trim()
            .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        val firstToken = cleaned.split(Regex("\\s+")).firstOrNull()?.lowercase(Locale.ROOT) ?: return false
        val normalizedToken = firstToken
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
        if (normalizedToken == "اضيف" || normalizedToken == "اضف" || normalizedToken.startsWith("اضيف")) {
            return true
        }
        return levenshtein(normalizedToken.take(5), "اضيف") <= 1
    }

    private fun levenshtein(a: String, b: String): Int {
        val dp = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) dp[i][0] = i
        for (j in 0..b.length) dp[0][j] = j
        for (i in 1..a.length) {
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[i][j] = minOf(dp[i - 1][j] + 1, dp[i][j - 1] + 1, dp[i - 1][j - 1] + cost)
            }
        }
        return dp[a.length][b.length]
    }

    private fun extractDepositAmount(text: String): Int? {
        val cleaned = text.replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        val match = Regex("(?:اضيف|اضف)\\s*(\\d{1,7})(?:\\s*(?:ر\\.ي|ريال|ر\\.س|دولار|\\$|يمني|سعودي|[a-zA-Z]+))?")
            .find(cleaned)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private fun extractBalance(text: String): Int? {
        val match = Regex("رص\\s*[:：]\\s*(\\d{1,9})").find(text)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private fun extractSenderNameAndPhone(text: String): Pair<String, String> {
        val afterFrom = Regex("من\\s+(.+)$", RegexOption.DOT_MATCHES_ALL).find(text)?.groupValues?.get(1)?.trim() ?: ""
        val phoneMatch = Regex("\\b(\\d{9})\\b").find(afterFrom) ?: Regex("\\b(\\d{9})\\b").find(text)
        val phone = phoneMatch?.value ?: ""

        var namePart = if (phone.isNotEmpty()) afterFrom.replace(phone, "") else afterFrom
        namePart = namePart
            .replace(Regex("رص\\s*[:：].*"), "")
            .replace(Regex("(?:ر\\.ي|ريال|ر\\.س)"), "")
            .replace(Regex("\\*+"), "")
            .trim()

        val cleanName = if (namePart.matches(Regex("^\\d+$"))) "" else namePart
        val fallbackId = if (phone.isNotEmpty()) phone else {
            Regex("\\b(\\d{4,10})\\b").find(afterFrom)?.value ?: ""
        }
        return cleanName to fallbackId
    }

    private fun sendAdminAlert(current: AppState, titleLine: String, details: String) {
        if (current.adminPhone.isBlank()) return
        val msg = "تنبيه طوارئ - شبكة ضياء نت\n$titleLine\n$details"
        sendSmsInternal(current.adminPhone.trim(), msg, current.selectedSimSubId)
    }

    @Synchronized
    fun processIncomingEvent(
        sourceType: String,
        senderOrPackage: String,
        body: String
    ) {
        val current = _state.value
        if (!current.listenerEnabled) return

        val matchedWallet = current.wallets.firstOrNull { wallet ->
            if (!wallet.enabled) return@firstOrNull false
            when (sourceType) {
                "SMS" -> wallet.allowSms &&
                    wallet.smsSenderTag.isNotBlank() &&
                    senderOrPackage.contains(wallet.smsSenderTag, ignoreCase = true)
                "APP_NOTIF" -> wallet.allowAppNotification &&
                    wallet.appPackageName.isNotBlank() &&
                    senderOrPackage.equals(wallet.appPackageName, ignoreCase = true)
                else -> false
            }
        } ?: return

        val trimmed = body.trim()
        if (trimmed.isEmpty() || trimmed.contains("خصم")) return
        if (!startsWithDepositKeyword(trimmed)) return

        val amount = extractDepositAmount(trimmed) ?: return
        val balance = extractBalance(trimmed)
        val (senderName, extractedId) = extractSenderNameAndPhone(trimmed)

        val prevBalance = current.lastBalanceByWallet[matchedWallet.id]
        val fingerprint = "${matchedWallet.id}|$amount|${balance ?: -1}|$extractedId|${senderName.lowercase(Locale.ROOT)}"

        if (current.processedFingerprints.contains(fingerprint)) {
            return
        }
        if (balance != null && prevBalance != null && balance == prevBalance) {
            return
        }

        val matchingCategory = current.categories.firstOrNull { !it.isOfferOnly && it.price == amount }
        if (matchingCategory == null) {
            val entry = ArchiveEntry(
                id = nextId(),
                timestamp = nowFormatted(),
                monthKey = currentMonthKey(),
                completed = false,
                failReason = "UNMATCHED_PRICE",
                customerName = senderName,
                phoneOrId = extractedId,
                amount = amount,
                rawMessage = trimmed,
                walletName = matchedWallet.name
            )
            updateStateAndSave {
                it.copy(
                    processedFingerprints = it.processedFingerprints + fingerprint,
                    lastBalanceByWallet = if (balance != null) it.lastBalanceByWallet + (matchedWallet.id to balance) else it.lastBalanceByWallet,
                    archive = listOf(entry) + it.archive
                )
            }
            return
        }

        val isFullPhone = extractedId.matches(Regex("^\\d{9}$"))
        val isAlternateId = !isFullPhone && senderName.isBlank() && extractedId.isNotEmpty()

        if (!isFullPhone) {
            val reasonCode = if (isAlternateId) "ALT_ID" else "MISSING_DATA"
            val reasonArabic = if (isAlternateId) "رقم بديل بدون اسم" else "نقص بيانات / رقم غير مكتمل"
            val entry = ArchiveEntry(
                id = nextId(),
                timestamp = nowFormatted(),
                monthKey = currentMonthKey(),
                completed = false,
                failReason = reasonCode,
                customerName = senderName,
                phoneOrId = extractedId.ifBlank { "غير ظاهر" },
                categoryName = matchingCategory.name,
                amount = amount,
                rawMessage = trimmed,
                walletName = matchedWallet.name
            )
            updateStateAndSave {
                it.copy(
                    processedFingerprints = it.processedFingerprints + fingerprint,
                    lastBalanceByWallet = if (balance != null) it.lastBalanceByWallet + (matchedWallet.id to balance) else it.lastBalanceByWallet,
                    archive = listOf(entry) + it.archive,
                    statusBanner = "تنبيه: $reasonArabic ($amount ر.ي)"
                )
            }
            if (current.notifyAdminOnFailure) {
                val info = if (isAlternateId) {
                    "النوع: تعذر الإرسال / مراجعة\nالسبب: رقم بديل\nالمعرف: $extractedId\nالمبلغ: $amount ر.ي\nالمحفظة: ${matchedWallet.name}"
                } else {
                    "النوع: تعذر الإرسال / مراجعة\nالسبب: نقص بيانات\nالاسم: ${senderName.ifBlank { "لا يوجد" }}\nالرقم: ${extractedId.ifBlank { "لا يوجد" }}\nالمبلغ: $amount ر.ي\nالمحفظة: ${matchedWallet.name}"
                }
                sendAdminAlert(current, "عملية لم تكتمل", info)
            }
            postSystemNotification("عملية بانتظار المراجعة", "$reasonArabic - $amount ر.ي")
            return
        }

        dispenseCard(
            phone = extractedId,
            customerName = senderName,
            category = matchingCategory,
            rawMessage = trimmed,
            walletName = matchedWallet.name,
            fingerprintToMark = fingerprint,
            newBalanceToMark = balance,
            walletIdForBalance = matchedWallet.id
        )
    }

    fun dispenseCard(
        phone: String,
        customerName: String,
        category: VoucherCategory,
        rawMessage: String,
        walletName: String,
        fingerprintToMark: String? = null,
        newBalanceToMark: Int? = null,
        walletIdForBalance: String? = null
    ): Boolean {
        val current = _state.value
        if (category.availableCards.isEmpty()) {
            val entry = ArchiveEntry(
                id = nextId(),
                timestamp = nowFormatted(),
                monthKey = currentMonthKey(),
                completed = false,
                failReason = "NO_STOCK",
                customerName = customerName,
                phoneOrId = phone,
                categoryName = category.name,
                amount = category.price,
                rawMessage = rawMessage,
                walletName = walletName
            )
            updateStateAndSave {
                it.copy(
                    processedFingerprints = if (fingerprintToMark != null) it.processedFingerprints + fingerprintToMark else it.processedFingerprints,
                    archive = listOf(entry) + it.archive,
                    statusBanner = "نفاد كروت باقة ${category.name}!"
                )
            }
            if (current.notifyAdminOnFailure || current.notifyAdminOnLowStock) {
                sendAdminAlert(
                    current,
                    "نفاد مخزون وفشل إرسال كرت",
                    "الباقة: ${category.name} (${category.price} ر.ي)\nالمتبقي: 0 كرت\nالعميل: $phone\nالمحفظة: $walletName"
                )
            }
            return false
        }

        val cardToSend = category.availableCards.first()
        val updatedCustomer = current.customers.find { it.phone == phone } ?: CustomerStat(
            key = phone,
            name = customerName,
            phone = phone
        )
        val prevCatPoints = updatedCustomer.pointsByCategory[category.id] ?: 0
        val targetPts = if (category.pointsEnabled) category.pointsTarget else current.globalPointsTarget
        val nextPoints = if (targetPts > 0) (prevCatPoints + 1) % targetPts else 0

        val footerSep = if (current.footerDoubleSpace) "\n\n" else "\n"
        val footerPart = if (current.promoFooter.isNotBlank()) "$footerSep${current.promoFooter.trim()}" else ""
        val pointsLine = if (category.pointsEnabled && targetPts > 0) {
            "\nنقاطك في ${category.name}: ${if (nextPoints == 0) targetPts else nextPoints}/$targetPts"
        } else ""

        val messageBody = "كرتك: $cardToSend$pointsLine$footerPart"
        val smsOk = sendSmsInternal(phone, messageBody, current.selectedSimSubId)

        if (!smsOk) {
            val failEntry = ArchiveEntry(
                id = nextId(),
                timestamp = nowFormatted(),
                monthKey = currentMonthKey(),
                completed = false,
                failReason = "SMS_FAILED",
                customerName = customerName,
                phoneOrId = phone,
                categoryName = category.name,
                amount = category.price,
                cardCode = cardToSend,
                rawMessage = rawMessage,
                walletName = walletName
            )
            updateStateAndSave {
                it.copy(
                    archive = listOf(failEntry) + it.archive,
                    statusBanner = "فشل إرسال الرسالة النصية إلى $phone (لم يُخصم الكرت)"
                )
            }
            if (current.notifyAdminOnFailure) {
                sendAdminAlert(
                    current,
                    "فشل إرسال رسالة SMS",
                    "الرقم: $phone\nالباقة: ${category.name} (${category.price} ر.ي)\nالكرت لم يُخصم وبقي في المخزون"
                )
            }
            return false
        }

        val monthKey = currentMonthKey()
        category.availableCards.removeAt(0)
        category.usedCards.add(0, cardToSend)
        category.monthlySoldCount[monthKey] = (category.monthlySoldCount[monthKey] ?: 0) + 1

        if (customerName.isNotBlank()) updatedCustomer.name = customerName
        updatedCustomer.countsByCategory[category.id] = (updatedCustomer.countsByCategory[category.id] ?: 0) + 1
        if (category.pointsEnabled && targetPts > 0) {
            updatedCustomer.pointsByCategory[category.id] = nextPoints
        }

        val newEntries = mutableListOf<ArchiveEntry>()
        newEntries.add(
            ArchiveEntry(
                id = nextId(),
                timestamp = nowFormatted(),
                monthKey = monthKey,
                completed = true,
                failReason = "NONE",
                customerName = updatedCustomer.name,
                phoneOrId = phone,
                categoryName = category.name,
                amount = category.price,
                cardCode = cardToSend,
                rawMessage = rawMessage,
                walletName = walletName
            )
        )

        if (category.pointsEnabled && targetPts > 0 && (prevCatPoints + 1) >= targetPts) {
            val useSameCategory = category.rewardFromSameCategory && current.globalRewardSameCategory
            val rewardSourceCat = if (useSameCategory) {
                category
            } else {
                current.categories.firstOrNull { it.id == category.rewardOfferCategoryId && it.availableCards.isNotEmpty() }
            }
            if (rewardSourceCat != null && rewardSourceCat.availableCards.isNotEmpty()) {
                val giftCard = rewardSourceCat.availableCards.first()
                val giftSent = sendSmsInternal(
                    phone,
                    "مبروك! كرت مجاني من ${rewardSourceCat.name}: $giftCard$footerPart",
                    current.selectedSimSubId
                )
                if (giftSent) {
                    rewardSourceCat.availableCards.removeAt(0)
                    rewardSourceCat.usedCards.add(0, giftCard)
                    rewardSourceCat.monthlySoldCount[monthKey] = (rewardSourceCat.monthlySoldCount[monthKey] ?: 0) + 1
                    newEntries.add(
                        ArchiveEntry(
                            id = nextId(),
                            timestamp = nowFormatted(),
                            monthKey = monthKey,
                            completed = true,
                            failReason = "NONE",
                            customerName = updatedCustomer.name,
                            phoneOrId = phone,
                            categoryName = "${rewardSourceCat.name} (هدية نقاط)",
                            amount = 0,
                            cardCode = giftCard,
                            rawMessage = "مكافأة نقاط باقة ${category.name}",
                            walletName = walletName
                        )
                    )
                }
            }
        }

        val updatedCustomersList = current.customers.filterNot { it.phone == phone } + updatedCustomer

        if (category.availableCards.size <= current.lowStockThreshold && current.notifyAdminOnLowStock) {
            sendAdminAlert(
                current,
                "تنبيه نقص مخزون",
                "الباقة: ${category.name} (${category.price} ر.ي)\nالمتبقي حالياً: ${category.availableCards.size} كرت\nحد التنبيه: ${current.lowStockThreshold}"
            )
        }

        updateStateAndSave {
            it.copy(
                processedFingerprints = if (fingerprintToMark != null) it.processedFingerprints + fingerprintToMark else it.processedFingerprints,
                lastBalanceByWallet = if (newBalanceToMark != null && walletIdForBalance != null) {
                    it.lastBalanceByWallet + (walletIdForBalance to newBalanceToMark)
                } else it.lastBalanceByWallet,
                archive = newEntries + it.archive,
                customers = updatedCustomersList,
                statusBanner = "تم إرسال كرت (${category.name}) إلى $phone عبر SMS"
            )
        }
        return true
    }

    fun sendSmsInternal(phone: String, text: String, simSubId: Int): Boolean {
        val ctx = appContext ?: return false
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            return false
        }
        return try {
            val smsManager: SmsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val base = ctx.getSystemService(SmsManager::class.java)
                if (simSubId != -1) base.createForSubscriptionId(simSubId) else base
            } else {
                @Suppress("DEPRECATION")
                if (simSubId != -1) SmsManager.getSmsManagerForSubscriptionId(simSubId) else SmsManager.getDefault()
            }
            val parts = smsManager.divideMessage(text)
            if (parts.size > 1) {
                smsManager.sendMultipartTextMessage(phone, null, parts, null, null)
            } else {
                smsManager.sendTextMessage(phone, null, text, null, null)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun getAvailableSims(context: Context): List<SimOption> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP_MR1) return emptyList()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            return emptyList()
        }
        return try {
            val subMgr = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
                ?: return emptyList()
            subMgr.activeSubscriptionInfoList?.mapIndexed { idx, info ->
                val title = info.displayName?.toString()?.takeIf { it.isNotBlank() } ?: "شريحة ${idx + 1}"
                SimOption(info.subscriptionId, "SIM ${idx + 1}: $title")
            } ?: emptyList()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun postSystemNotification(title: String, message: String) {
        val ctx = appContext ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val intent = Intent(ctx, MainActivity::class.java)
        val pi = PendingIntent.getActivity(ctx, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, "dianet_system_alerts")
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(title)
            .setContentText(message)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify((System.currentTimeMillis() % 100000).toInt(), n)
    }

    fun updateStateAndSave(transform: (AppState) -> AppState) {
        _state.update(transform)
        persistNow()
    }

    fun createManualBackup(label: String = "نسخة احتياطية يدوية") {
        val snap = BackupItem(
            id = nextId(),
            createdAt = nowFormatted(),
            label = label,
            jsonData = serializeState(_state.value)
        )
        updateStateAndSave {
            it.copy(
                backups = (listOf(snap) + it.backups).take(25),
                lastBackupStamp = nowFormatted(),
                statusBanner = "تم حفظ نسخة احتياطية بنجاح"
            )
        }
    }

    fun restoreBackup(backup: BackupItem): Boolean {
        return try {
            val restored = deserializeState(backup.jsonData)
            _state.value = restored.copy(
                backups = _state.value.backups,
                statusBanner = "تمت استعادة النسخة الاحتياطية (${backup.createdAt})"
            )
            persistNow()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun checkScheduledBackup() {
        val current = _state.value
        if (current.backupScheduleMode == "MANUAL") return
        val now = Calendar.getInstance()
        val stampDay = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(now.time)
        val times = current.backupTimesText.split(",").map { it.trim() }.filter { it.isNotEmpty() }

        val shouldRun = when (current.backupScheduleMode) {
            "MULTI_DAILY", "DAILY" -> {
                val hhmm = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now.time)
                times.contains(hhmm) && !current.lastBackupStamp.startsWith(stampDay.take(16))
            }
            "WEEKLY" -> {
                val hhmm = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now.time)
                now.get(Calendar.DAY_OF_WEEK) == current.backupDayOfWeek &&
                    (times.firstOrNull() ?: "22:00") == hhmm &&
                    !current.lastBackupStamp.startsWith(stampDay.take(10))
            }
            "MONTHLY" -> {
                val hhmm = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now.time)
                now.get(Calendar.DAY_OF_MONTH) == current.backupDayOfMonth &&
                    (times.firstOrNull() ?: "22:00") == hhmm &&
                    !current.lastBackupStamp.startsWith(stampDay.take(10))
            }
            else -> false
        }
        if (shouldRun) {
            createManualBackup("نسخة مجدولة تلقائياً")
        }
    }

    private fun persistNow() {
        val ctx = appContext ?: return
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_STATE_JSON, serializeState(_state.value)).apply()
    }

    private fun loadFromPrefs(ctx: Context) {
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_STATE_JSON, null) ?: return
        try {
            _state.value = deserializeState(raw)
        } catch (_: Exception) {
        }
    }

    private fun nextId(): String = "${System.currentTimeMillis()}_${(100..999).random()}"

    private fun serializeState(s: AppState): String {
        val obj = JSONObject()
        obj.put("darkTheme", s.darkTheme)
        obj.put("autoThemeByTime", s.autoThemeByTime)
        obj.put("listenerEnabled", s.listenerEnabled)
        obj.put("adminPhone", s.adminPhone)
        obj.put("lowStockThreshold", s.lowStockThreshold)
        obj.put("notifyAdminOnFailure", s.notifyAdminOnFailure)
        obj.put("notifyAdminOnLowStock", s.notifyAdminOnLowStock)
        obj.put("selectedSimSubId", s.selectedSimSubId)
        obj.put("globalPointsTarget", s.globalPointsTarget)
        obj.put("globalRewardSameCategory", s.globalRewardSameCategory)
        obj.put("promoFooter", s.promoFooter)
        obj.put("footerDoubleSpace", s.footerDoubleSpace)
        obj.put("backupScheduleMode", s.backupScheduleMode)
        obj.put("backupTimesText", s.backupTimesText)
        obj.put("backupDayOfWeek", s.backupDayOfWeek)
        obj.put("backupDayOfMonth", s.backupDayOfMonth)
        obj.put("lastBackupStamp", s.lastBackupStamp)
        obj.put("statusBanner", s.statusBanner)

        val catsArr = JSONArray()
        s.categories.forEach { c ->
            val co = JSONObject()
            co.put("id", c.id)
            co.put("name", c.name)
            co.put("price", c.price)
            co.put("isOfferOnly", c.isOfferOnly)
            co.put("linkedCategoryIds", JSONArray(c.linkedCategoryIds))
            co.put("pointsEnabled", c.pointsEnabled)
            co.put("pointsTarget", c.pointsTarget)
            co.put("rewardFromSameCategory", c.rewardFromSameCategory)
            co.put("rewardOfferCategoryId", c.rewardOfferCategoryId ?: JSONObject.NULL)
            co.put("availableCards", JSONArray(c.availableCards))
            co.put("usedCards", JSONArray(c.usedCards))
            co.put("monthlySoldCount", JSONObject(c.monthlySoldCount as Map<*, *>))
            catsArr.put(co)
        }
        obj.put("categories", catsArr)

        val walletsArr = JSONArray()
        s.wallets.forEach { w ->
            val wo = JSONObject()
            wo.put("id", w.id)
            wo.put("name", w.name)
            wo.put("smsSenderTag", w.smsSenderTag)
            wo.put("appPackageName", w.appPackageName)
            wo.put("allowSms", w.allowSms)
            wo.put("allowAppNotification", w.allowAppNotification)
            wo.put("enabled", w.enabled)
            walletsArr.put(wo)
        }
        obj.put("wallets", walletsArr)

        val archArr = JSONArray()
        s.archive.forEach { a ->
            val ao = JSONObject()
            ao.put("id", a.id)
            ao.put("timestamp", a.timestamp)
            ao.put("monthKey", a.monthKey)
            ao.put("completed", a.completed)
            ao.put("failReason", a.failReason)
            ao.put("customerName", a.customerName)
            ao.put("phoneOrId", a.phoneOrId)
            ao.put("categoryName", a.categoryName)
            ao.put("amount", a.amount)
            ao.put("cardCode", a.cardCode)
            ao.put("rawMessage", a.rawMessage)
            ao.put("walletName", a.walletName)
            archArr.put(ao)
        }
        obj.put("archive", archArr)

        val custArr = JSONArray()
        s.customers.forEach { cu ->
            val cuo = JSONObject()
            cuo.put("key", cu.key)
            cuo.put("name", cu.name)
            cuo.put("phone", cu.phone)
            cuo.put("countsByCategory", JSONObject(cu.countsByCategory as Map<*, *>))
            cuo.put("pointsByCategory", JSONObject(cu.pointsByCategory as Map<*, *>))
            custArr.put(cuo)
        }
        obj.put("customers", custArr)

        val bkArr = JSONArray()
        s.backups.forEach { b ->
            val bo = JSONObject()
            bo.put("id", b.id)
            bo.put("createdAt", b.createdAt)
            bo.put("label", b.label)
            bo.put("jsonData", b.jsonData)
            bkArr.put(bo)
        }
        obj.put("backups", bkArr)
        obj.put("processedFingerprints", JSONArray(s.processedFingerprints.toList()))
        obj.put("lastBalanceByWallet", JSONObject(s.lastBalanceByWallet as Map<*, *>))
        return obj.toString()
    }

    private fun deserializeState(raw: String): AppState {
        val obj = JSONObject(raw)
        val cats = mutableListOf<VoucherCategory>()
        val catsArr = obj.optJSONArray("categories") ?: JSONArray()
        for (i in 0 until catsArr.length()) {
            val co = catsArr.getJSONObject(i)
            val linked = mutableListOf<String>()
            val lArr = co.optJSONArray("linkedCategoryIds") ?: JSONArray()
            for (j in 0 until lArr.length()) linked.add(lArr.getString(j))

            val avail = mutableListOf<String>()
            val aArr = co.optJSONArray("availableCards") ?: JSONArray()
            for (j in 0 until aArr.length()) avail.add(aArr.getString(j))

            val used = mutableListOf<String>()
            val uArr = co.optJSONArray("usedCards") ?: JSONArray()
            for (j in 0 until uArr.length()) used.add(uArr.getString(j))

            val mSold = mutableMapOf<String, Int>()
            val mObj = co.optJSONObject("monthlySoldCount")
            if (mObj != null) {
                for (k in mObj.keys()) mSold[k] = mObj.optInt(k, 0)
            }

            cats.add(
                VoucherCategory(
                    id = co.optString("id"),
                    name = co.optString("name"),
                    price = co.optInt("price", 0),
                    isOfferOnly = co.optBoolean("isOfferOnly", false),
                    linkedCategoryIds = linked,
                    pointsEnabled = co.optBoolean("pointsEnabled", false),
                    pointsTarget = co.optInt("pointsTarget", 10),
                    rewardFromSameCategory = co.optBoolean("rewardFromSameCategory", true),
                    rewardOfferCategoryId = if (co.isNull("rewardOfferCategoryId")) null else co.optString("rewardOfferCategoryId"),
                    availableCards = avail,
                    usedCards = used,
                    monthlySoldCount = mSold
                )
            )
        }

        val wallets = mutableListOf<WalletConfig>()
        val wArr = obj.optJSONArray("wallets") ?: JSONArray()
        for (i in 0 until wArr.length()) {
            val wo = wArr.getJSONObject(i)
            wallets.add(
                WalletConfig(
                    id = wo.optString("id"),
                    name = wo.optString("name"),
                    smsSenderTag = wo.optString("smsSenderTag"),
                    appPackageName = wo.optString("appPackageName"),
                    allowSms = wo.optBoolean("allowSms", true),
                    allowAppNotification = wo.optBoolean("allowAppNotification", true),
                    enabled = wo.optBoolean("enabled", true)
                )
            )
        }

        val arch = mutableListOf<ArchiveEntry>()
        val aArr = obj.optJSONArray("archive") ?: JSONArray()
        for (i in 0 until aArr.length()) {
            val ao = aArr.getJSONObject(i)
            arch.add(
                ArchiveEntry(
                    id = ao.optString("id"),
                    timestamp = ao.optString("timestamp"),
                    monthKey = ao.optString("monthKey", currentMonthKey()),
                    completed = ao.optBoolean("completed", false),
                    failReason = ao.optString("failReason", "NONE"),
                    customerName = ao.optString("customerName", ""),
                    phoneOrId = ao.optString("phoneOrId", ""),
                    categoryName = ao.optString("categoryName", ""),
                    amount = ao.optInt("amount", 0),
                    cardCode = ao.optString("cardCode", ""),
                    rawMessage = ao.optString("rawMessage", ""),
                    walletName = ao.optString("walletName", "")
                )
            )
        }

        val custs = mutableListOf<CustomerStat>()
        val cuArr = obj.optJSONArray("customers") ?: JSONArray()
        for (i in 0 until cuArr.length()) {
            val cuo = cuArr.getJSONObject(i)
            val cMap = mutableMapOf<String, Int>()
            cuo.optJSONObject("countsByCategory")?.let { m ->
                for (k in m.keys()) cMap[k] = m.optInt(k, 0)
            }
            val pMap = mutableMapOf<String, Int>()
            cuo.optJSONObject("pointsByCategory")?.let { m ->
                for (k in m.keys()) pMap[k] = m.optInt(k, 0)
            }
            custs.add(
                CustomerStat(
                    key = cuo.optString("key"),
                    name = cuo.optString("name"),
                    phone = cuo.optString("phone"),
                    countsByCategory = cMap,
                    pointsByCategory = pMap
                )
            )
        }

        val bks = mutableListOf<BackupItem>()
        val bArr = obj.optJSONArray("backups") ?: JSONArray()
        for (i in 0 until bArr.length()) {
            val bo = bArr.getJSONObject(i)
            bks.add(
                BackupItem(
                    id = bo.optString("id"),
                    createdAt = bo.optString("createdAt"),
                    label = bo.optString("label"),
                    jsonData = bo.optString("jsonData")
                )
            )
        }

        val fps = mutableSetOf<String>()
        val fArr = obj.optJSONArray("processedFingerprints") ?: JSONArray()
        for (i in 0 until fArr.length()) fps.add(fArr.getString(i))

        val balMap = mutableMapOf<String, Int>()
        obj.optJSONObject("lastBalanceByWallet")?.let { m ->
            for (k in m.keys()) balMap[k] = m.optInt(k, 0)
        }

        return AppState(
            darkTheme = obj.optBoolean("darkTheme", true),
            autoThemeByTime = obj.optBoolean("autoThemeByTime", true),
            listenerEnabled = obj.optBoolean("listenerEnabled", true),
            adminPhone = obj.optString("adminPhone", ""),
            lowStockThreshold = obj.optInt("lowStockThreshold", 20),
            notifyAdminOnFailure = obj.optBoolean("notifyAdminOnFailure", true),
            notifyAdminOnLowStock = obj.optBoolean("notifyAdminOnLowStock", true),
            selectedSimSubId = obj.optInt("selectedSimSubId", -1),
            globalPointsTarget = obj.optInt("globalPointsTarget", 10),
            globalRewardSameCategory = obj.optBoolean("globalRewardSameCategory", true),
            promoFooter = obj.optString("promoFooter", "شكراً لاشتراكك في شبكة ضياء نت."),
            footerDoubleSpace = obj.optBoolean("footerDoubleSpace", false),
            backupScheduleMode = obj.optString("backupScheduleMode", "DAILY"),
            backupTimesText = obj.optString("backupTimesText", "08:00, 12:00, 22:00"),
            backupDayOfWeek = obj.optInt("backupDayOfWeek", Calendar.FRIDAY),
            backupDayOfMonth = obj.optInt("backupDayOfMonth", 1),
            lastBackupStamp = obj.optString("lastBackupStamp", ""),
            categories = cats,
            wallets = if (wallets.isEmpty()) AppState.defaultWallets() else wallets,
            archive = arch,
            customers = custs,
            backups = bks,
            processedFingerprints = fps,
            lastBalanceByWallet = balMap,
            statusBanner = obj.optString("statusBanner", "جاهز للمراقبة الآمنة على المحافظ المعتمدة")
        )
    }
}

// ==================== BACKGROUND LISTENERS ====================

class SmsDepositReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Telephony.Sms.Intents.SMS_RECEIVED_ACTION != intent.action) return
        DiaNetStore.init(context)
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val bySender = mutableMapOf<String, StringBuilder>()
        for (msg in messages) {
            val sender = msg.displayOriginatingAddress ?: msg.originatingAddress ?: continue
            bySender.getOrPut(sender) { StringBuilder() }.append(msg.messageBody ?: "")
        }
        bySender.forEach { (sender, sb) ->
            DiaNetStore.processIncomingEvent("SMS", sender, sb.toString())
        }
    }
}

class DiaNetNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        DiaNetStore.init(applicationContext)
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence("android.title")?.toString() ?: ""
        val text = extras.getCharSequence("android.text")?.toString() ?: ""
        val bigText = extras.getCharSequence("android.bigText")?.toString() ?: ""
        val combined = listOf(title, bigText.ifBlank { text }).filter { it.isNotBlank() }.joinToString(" ")
        if (combined.isNotBlank()) {
            DiaNetStore.processIncomingEvent("APP_NOTIF", sbn.packageName ?: "", combined)
        }
    }
}

// ==================== MAIN ACTIVITY & UI ====================

@OptIn(ExperimentalMaterial3Api::class)
class CrashReportActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val reportText = intent.getStringExtra("crash_report")
            ?: DiaNetStore.getAndClearCrashLog(this)
            ?: "لا توجد تفاصيل خطأ محفوظة"

        setContent {
            val clipboard = LocalClipboardManager.current
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                DiaNetTheme(dark = true) {
                    Scaffold(
                        topBar = {
                            TopAppBar(
                                title = { Text("تقرير سبب الانهيار الفوري", fontWeight = FontWeight.Bold) }
                            )
                        }
                    ) { pad ->
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(pad)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "تم التقاط الخطأ قبل إغلاق التطبيق. انسخه وأرسله مباشرة لحله:",
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFCA5A5)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { clipboard.setText(AnnotatedString(reportText)) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("نسخ التقرير كاملاً")
                                }
                                OutlinedButton(
                                    onClick = {
                                        startActivity(Intent(this@CrashReportActivity, MainActivity::class.java))
                                        finish()
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("إعادة تشغيل التطبيق")
                                }
                            }
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            ) {
                                LazyColumn(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                                    item {
                                        Text(
                                            text = reportText,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

class MainActivity : ComponentActivity() {
    private val smsReceiver = SmsDepositReceiver()

    override fun onCreate(savedInstanceState: Bundle?) {
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                DiaNetStore.saveCrashLog(applicationContext, throwable)
                val crashIntent = Intent(applicationContext, CrashReportActivity::class.java).apply {
                    putExtra("crash_report", "${throwable.javaClass.name}: ${throwable.message ?: ""}\n\n${throwable.stackTraceToString()}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
                applicationContext.startActivity(crashIntent)
            } catch (_: Throwable) {
            }
            previousHandler?.uncaughtException(thread, throwable)
        }

        super.onCreate(savedInstanceState)

        val savedCrash = DiaNetStore.getAndClearCrashLog(this)
        if (!savedCrash.isNullOrBlank()) {
            startActivity(Intent(this, CrashReportActivity::class.java).putExtra("crash_report", savedCrash))
        }

        try {
            DiaNetStore.init(this)
        } catch (t: Throwable) {
            DiaNetStore.saveCrashLog(this, t)
            startActivity(Intent(this, CrashReportActivity::class.java).putExtra("crash_report", t.stackTraceToString()))
            return
        }

        try {
            val filter = IntentFilter(Telephony.Sms.Intents.SMS_RECEIVED_ACTION).apply {
                priority = 999
            }
            ContextCompat.registerReceiver(
                this,
                smsReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
        } catch (_: Throwable) {
        }

        setContent {
            val state by DiaNetStore.state.collectAsState()
            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) {}

            LaunchedEffect(Unit) {
                try {
                    val needed = buildList {
                        if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECEIVE_SMS) != PackageManager.PERMISSION_GRANTED)
                            add(Manifest.permission.RECEIVE_SMS)
                        if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED)
                            add(Manifest.permission.READ_SMS)
                        if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED)
                            add(Manifest.permission.SEND_SMS)
                        if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED)
                            add(Manifest.permission.READ_PHONE_STATE)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    if (needed.isNotEmpty()) permissionLauncher.launch(needed.toTypedArray())
                } catch (_: Throwable) {
                }
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                DiaNetTheme(dark = state.darkTheme) {
                    DiaNetRootShell(state = state)
                }
            }
        }
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(smsReceiver)
        } catch (_: Throwable) {
        }
        super.onDestroy()
    }
}

@Composable
fun DiaNetTheme(dark: Boolean, content: @Composable () -> Unit) {
    val blueAccent = Color(0xFF2563EB)
    val skyAccent = Color(0xFF38BDF8)

    val colors = if (dark) {
        darkColorScheme(
            primary = skyAccent,
            onPrimary = Color(0xFF071324),
            secondary = blueAccent,
            background = Color(0xFF10141B),
            surface = Color(0xFF181E28),
            surfaceVariant = Color(0xFF222A38),
            onBackground = Color(0xFFF1F5F9),
            onSurface = Color(0xFFF1F5F9),
            outline = Color(0xFF334155)
        )
    } else {
        lightColorScheme(
            primary = blueAccent,
            onPrimary = Color.White,
            secondary = Color(0xFF0284C7),
            background = Color(0xFFF2F5F9),
            surface = Color.White,
            surfaceVariant = Color(0xFFE8EEF5),
            onBackground = Color(0xFF0F172A),
            onSurface = Color(0xFF0F172A),
            outline = Color(0xFFCBD5E1)
        )
    }

    MaterialTheme(colorScheme = colors, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiaNetRootShell(state: AppState) {
    var currentRoute by remember { mutableStateOf("HOME") }
    val ctx = LocalContext.current

    BackHandler(enabled = currentRoute != "HOME") {
        currentRoute = "HOME"
    }

    val mainCategories = remember(state.categories) { state.categories.filter { !it.isOfferOnly } }
    val availableCount = remember(mainCategories) { mainCategories.sumOf { it.availableCards.size } }
    val usedCount = remember(mainCategories) { mainCategories.sumOf { it.usedCards.size } }
    val failedCount = remember(state.archive) { state.archive.count { !it.completed } }
    val lowStockCount = remember(mainCategories, state.lowStockThreshold) {
        mainCategories.count { it.availableCards.size <= state.lowStockThreshold }
    }
    val todayPrefix = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) }
    val todaySalesSum = remember(state.archive, todayPrefix) {
        state.archive.filter { it.completed && it.timestamp.startsWith(todayPrefix) }.sumOf { it.amount }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = if (state.darkTheme) Color(0xFF151B24) else Color(0xFF1E3A8A),
                    titleContentColor = Color.White,
                    actionIconContentColor = Color.White
                ),
                navigationIcon = {
                    if (currentRoute != "HOME") {
                        IconButton(onClick = { currentRoute = "HOME" }) {
                            Icon(Icons.Filled.ArrowForward, contentDescription = "الرئيسية")
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .padding(start = 10.dp)
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF2563EB), Color(0xFF0284C7))
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.Share,
                                contentDescription = "شعار شبكة ضياء نت",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                title = {
                    Text(
                        text = when (currentRoute) {
                            "HOME" -> "كروت شبكة ضياء"
                            "CATEGORIES" -> "باقات الكروت"
                            "FEED_PDF" -> "تغذية كروت الباقات"
                            "OFFERS" -> "عروض الباقات والنقاط"
                            "ARCHIVE" -> "أرشيف الرسائل والكروت"
                            "WALLETS" -> "المحافظ والبنوك"
                            "MANUAL_SEND" -> "إرسال يدوي (SMS)"
                            "SALES_CUSTOMERS" -> "المبيعات والعملاء"
                            "BACKUP" -> "النسخ الاحتياطي"
                            "SETTINGS" -> "الإعدادات"
                            else -> "كروت شبكة ضياء"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .clickable { DiaNetStore.toggleThemeManual() }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = if (state.darkTheme) Icons.Filled.Info else Icons.Filled.Star,
                                contentDescription = "تبديل الوضع الليلي والنهاري",
                                tint = Color(0xFF93C5FD),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (state.darkTheme) "ليلي" else "نهاري",
                                fontSize = 11.sp,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            StatsRibbon(
                salesToday = todaySalesSum,
                available = availableCount,
                used = usedCount,
                lowStock = lowStockCount,
                failed = failedCount,
                dark = state.darkTheme
            )

            Surface(
                color = if (state.darkTheme) Color(0xFF1B2432) else Color(0xFFEFF6FF),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (state.listenerEnabled) Color(0xFF22C55E) else Color(0xFFEF4444))
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = state.statusBanner,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            ctx.startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) {
                        Text("إشعارات النظام", fontSize = 11.sp)
                    }
                }
            }

            when (currentRoute) {
                "HOME" -> HomeGridScreen(
                    availableCount = availableCount,
                    usedCount = usedCount,
                    failedCount = failedCount,
                    categoriesCount = mainCategories.size,
                    onSelectRoute = { currentRoute = it }
                )
                "CATEGORIES" -> CategoriesScreen(state = state)
                "FEED_PDF" -> FeedPdfScreen(state = state)
                "OFFERS" -> OffersScreen(state = state)
                "ARCHIVE" -> ArchiveScreen(state = state)
                "WALLETS" -> WalletsScreen(state = state)
                "MANUAL_SEND" -> ManualSmsScreen(state = state)
                "SALES_CUSTOMERS" -> SalesAndCustomersScreen(state = state)
                "BACKUP" -> BackupScreen(state = state)
                "SETTINGS" -> SettingsScreen(state = state)
            }
        }
    }
}

@Composable
fun StatsRibbon(
    salesToday: Int,
    available: Int,
    used: Int,
    lowStock: Int,
    failed: Int,
    dark: Boolean
) {
    val gradient = if (dark) {
        Brush.horizontalGradient(listOf(Color(0xFF172554), Color(0xFF1E293B)))
    } else {
        Brush.horizontalGradient(listOf(Color(0xFF1D4ED8), Color(0xFF0284C7)))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(gradient)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        MiniStatItem("مبيعات اليوم", "$salesToday", Color(0xFF93C5FD))
        MiniStatItem("متاح", "$available", Color(0xFF86EFAC))
        MiniStatItem("مستخدم", "$used", Color.White)
        MiniStatItem("نقص مخزون", "$lowStock", if (lowStock > 0) Color(0xFFFCA5A5) else Color.White.copy(alpha = 0.7f))
        MiniStatItem("فشل إرسال", "$failed", if (failed > 0) Color(0xFFFCA5A5) else Color.White.copy(alpha = 0.7f))
    }
}

@Composable
fun RowScope.MiniStatItem(label: String, value: String, valueColor: Color) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.weight(1f)
    ) {
        Text(value, color = valueColor, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
        Text(label, color = Color.White.copy(alpha = 0.8f), fontSize = 10.sp, maxLines = 1)
    }
}

private data class GridMenuItem(
    val route: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val badge: Int = 0
)

@Composable
fun HomeGridScreen(
    availableCount: Int,
    usedCount: Int,
    failedCount: Int,
    categoriesCount: Int,
    onSelectRoute: (String) -> Unit
) {
    val items = listOf(
        GridMenuItem("CATEGORIES", "باقات الكروت", "إضافة الباقات وتحديد السعر ($categoriesCount)", Icons.Filled.List),
        GridMenuItem("FEED_PDF", "تغذية كروت الباقات", "PDF أو نص + معاينة العدد ($availableCount)", Icons.Filled.Add),
        GridMenuItem("OFFERS", "عروض الباقات", "نقاط مستقلة وربط العروض", Icons.Filled.Star),
        GridMenuItem("ARCHIVE", "أرشيف الرسائل والكروت", "المكتمل، البديل، والناقص", Icons.Filled.Info, badge = failedCount),
        GridMenuItem("WALLETS", "المحافظ والبنوك", "جيب، جوالي، وان كاش والوسوم", Icons.Filled.Share),
        GridMenuItem("MANUAL_SEND", "إرسال يدوي", "إرسال عبر SMS فقط ($usedCount مرسل)", Icons.Filled.Send),
        GridMenuItem("SALES_CUSTOMERS", "المبيعات والعملاء", "إحصاءات الفترات وتصدير التقرير", Icons.Filled.Phone),
        GridMenuItem("BACKUP", "النسخ الاحتياطي", "حفظ، استعادة، وجدولة مرنة", Icons.Filled.Refresh),
        GridMenuItem("SETTINGS", "الإعدادات", "الإدارة، الشرائح، والمخزون", Icons.Filled.Settings)
    )

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(items, key = { it.route }) { item ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .clickable { onSelectRoute(item.route) },
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                item.icon,
                                contentDescription = item.title,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (item.badge > 0) {
                            Badge(containerColor = Color(0xFFDC2626)) {
                                Text("${item.badge}", color = Color.White, fontSize = 11.sp)
                            }
                        }
                    }
                    Column {
                        Text(item.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
                        Text(
                            item.subtitle,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CategoriesScreen(state: AppState) {
    var nameInput by remember { mutableStateOf("") }
    var priceInput by remember { mutableStateOf("") }
    val mainCats = state.categories.filter { !it.isOfferOnly }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        Card(shape = RoundedCornerShape(14.dp)) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("إضافة باقة جديدة وسعر البيع", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("اسم الباقة") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = priceInput,
                        onValueChange = { priceInput = it.filter { ch -> ch.isDigit() } },
                        label = { Text("السعر (ر.ي)") },
                        singleLine = true,
                        modifier = Modifier.width(120.dp)
                    )
                }
                Button(
                    onClick = {
                        val price = priceInput.toIntOrNull()
                        if (nameInput.isNotBlank() && price != null && price > 0) {
                            val newCat = VoucherCategory(
                                id = "cat_${System.currentTimeMillis()}",
                                name = nameInput.trim(),
                                price = price
                            )
                            DiaNetStore.updateStateAndSave {
                                it.copy(categories = it.categories + newCat, statusBanner = "تمت إضافة باقة ${newCat.name}")
                            }
                            nameInput = ""
                            priceInput = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("إضافة الباقة فوراً")
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(mainCats, key = { it.id }) { cat ->
                Card(shape = RoundedCornerShape(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("${cat.name} • ${cat.price} ر.ي", fontWeight = FontWeight.Bold)
                            Text("متاح: ${cat.availableCards.size} | مستخدم: ${cat.usedCards.size}", fontSize = 12.sp)
                        }
                        IconButton(onClick = {
                            DiaNetStore.updateStateAndSave {
                                it.copy(categories = it.categories.filterNot { c -> c.id == cat.id })
                            }
                        }) {
                            Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = Color(0xFFEF4444))
                        }
                    }
                }
            }
        }
    }
}

private fun parseCardCodesFromText(rawText: String): List<String> {
    val result = mutableListOf<String>()
    val seen = mutableSetOf<String>()

    val blockedLower = setOf(
        "رمز", "الدخول", "دخول",
        "dia", "net", "nef", "wifi", "d.net",
        "780764759", "100", "200", "250", "500", "1000",
        "ريال", "أيام", "يوم", "الصلاحية", "لا", "يوجد", "تحديد", "بالساعات",
        "إستخدم", "استخدم", "رصيدك", "كاملا", "خلال", "فترة"
    )

    val normalizedSeparators = rawText
        .replace(',', ' ')
        .replace('،', ' ')
        .replace(';', ' ')
        .replace('؛', ' ')
        .replace('|', ' ')

    val tokens = normalizedSeparators.split(Regex("\\s+"))
    for (rawToken in tokens) {
        val cleaned = rawToken.trim().trim('"', '\'', '[', ']', '(', ')')
        if (cleaned.length !in 4..32) continue
        if (cleaned.any { it.code in 0x0600..0x06FF }) continue
        if (blockedLower.contains(cleaned.lowercase(Locale.ROOT))) continue

        val hasLetter = cleaned.any { it in 'a'..'z' || it in 'A'..'Z' }
        val hasDigit = cleaned.any { it.isDigit() }

        if (hasLetter && hasDigit && seen.add(cleaned)) {
            result.add(cleaned)
        }
    }
    return result
}

@Composable
fun FeedPdfScreen(state: AppState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val allCats = state.categories
    var selectedCat by remember(allCats) { mutableStateOf(allCats.firstOrNull()) }
    var menuExpanded by remember { mutableStateOf(false) }
    var extractedPreview by remember { mutableStateOf<List<String>>(emptyList()) }
    var manualTextInput by remember { mutableStateOf("") }
    var loadingPdf by remember { mutableStateOf(false) }

    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            loadingPdf = true
            val (codes, statusMsg) = withContext(Dispatchers.IO) {
                extractCodesFromPdfUriWithStatus(ctx, uri)
            }
            extractedPreview = codes
            loadingPdf = false
            DiaNetStore.updateStateAndSave { it.copy(statusBanner = statusMsg) }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (allCats.isEmpty()) {
            item {
                Text("أنشئ باقة أولاً من قسم (باقات الكروت) أو (عروض الباقات).")
            }
            return@LazyColumn
        }

        item {
            Box {
                OutlinedButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = selectedCat?.let { "الباقة: ${it.name}${if (it.isOfferOnly) " [عرض]" else " (${it.price} ر.ي)"}" } ?: "اختر الباقة",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    allCats.forEach { cat ->
                        DropdownMenuItem(
                            text = { Text("${cat.name} (${cat.availableCards.size} متاح)") },
                            onClick = {
                                selectedCat = cat
                                menuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("اختيار ملف PDF")
                }

                Button(
                    enabled = extractedPreview.isNotEmpty() && selectedCat != null && !loadingPdf,
                    onClick = {
                        val target = selectedCat ?: return@Button
                        val existingSet = target.availableCards.toSet() + target.usedCards.toSet()
                        val freshCodes = extractedPreview.filterNot { existingSet.contains(it) }
                        target.availableCards.addAll(freshCodes)
                        DiaNetStore.updateStateAndSave {
                            it.copy(
                                statusBanner = "تم اعتماد ${freshCodes.size} كرتاً في ${target.name} (مكرر مستبعد: ${extractedPreview.size - freshCodes.size})"
                            )
                        }
                        extractedPreview = emptyList()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("اعتماد (${extractedPreview.size})")
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("إضافة كروت نصياً (كل مسافة أو سطر أو فاصلة تفصل بين كرت وآخر)", fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = manualTextInput,
                        onValueChange = { manualTextInput = it },
                        label = { Text("ألصق أكواد الكروت هنا مع الحفاظ على حالتها") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = manualTextInput.isNotBlank() && selectedCat != null,
                        onClick = {
                            val target = selectedCat ?: return@Button
                            val parsed = parseCardCodesFromText(manualTextInput)
                            if (parsed.isEmpty()) {
                                DiaNetStore.updateStateAndSave {
                                    it.copy(statusBanner = "لم يتم العثور على أكواد صالحة في النص المدخل")
                                }
                                return@Button
                            }
                            val existingSet = target.availableCards.toSet() + target.usedCards.toSet()
                            val freshCodes = parsed.filterNot { existingSet.contains(it) }
                            target.availableCards.addAll(freshCodes)
                            DiaNetStore.updateStateAndSave {
                                it.copy(
                                    statusBanner = "تمت إضافة ${freshCodes.size} كرتاً نصياً إلى ${target.name} (المكرر مستبعد: ${parsed.size - freshCodes.size})"
                                )
                            }
                            manualTextInput = ""
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("إضافة الكروت النصية إلى الباقة")
                    }
                }
            }
        }

        if (loadingPdf) {
            item {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        item {
            val previewRows = extractedPreview.takeLast(20)
            Card(shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("عدد الكروت المستخرجة والجاهزة للرفع: ${extractedPreview.size}", fontWeight = FontWeight.Bold)
                    Text("جدول معاينة آخر 20 كرتاً مستخرجاً قبل الاعتماد:", fontSize = 12.sp)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("#", fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.width(36.dp))
                        Text("كود الكرت", fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Text("الحالة", fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.width(72.dp))
                    }

                    if (previewRows.isEmpty()) {
                        Text("لا توجد كروت مستخرجة حالياً", fontSize = 12.sp, modifier = Modifier.padding(8.dp))
                    } else {
                        previewRows.forEachIndexed { idx, code ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${idx + 1}", fontSize = 12.sp, modifier = Modifier.width(36.dp))
                                Text(
                                    text = code,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "جاهز",
                                    fontSize = 11.sp,
                                    color = Color(0xFF16A34A),
                                    modifier = Modifier.width(72.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        selectedCat?.let { cat ->
            item {
                val stockRows = cat.availableCards.takeLast(20)
                Card(shape = RoundedCornerShape(12.dp)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("حالة الباقة الآن: ${cat.name} (إجمالي المتاح: ${cat.availableCards.size})", fontWeight = FontWeight.Bold)
                        Text("جدول آخر 20 كرتاً متاحاً في المخزون:", fontSize = 12.sp)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("#", fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.width(36.dp))
                            Text("كود الكرت", fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            Text("المخزون", fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.width(72.dp))
                        }

                        if (stockRows.isEmpty()) {
                            Text("لا يوجد كروت متاحة في هذه الباقة", fontSize = 12.sp, modifier = Modifier.padding(8.dp))
                        } else {
                            stockRows.forEachIndexed { idx, code ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 5.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${idx + 1}", fontSize = 12.sp, modifier = Modifier.width(36.dp))
                                    Text(
                                        text = code,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "متاح",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.width(72.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun extractCodesFromPdfUriWithStatus(context: Context, uri: Uri): Pair<List<String>, String> {
    return try {
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: return emptyList<String>() to "تعذر فتح ملف PDF المختار"

        val text = inputStream.use { input ->
            PDDocument.load(input).use { doc ->
                val stripper = PDFTextStripper()
                stripper.getText(doc)
            }
        }

        if (text.isBlank()) {
            return emptyList<String>() to "ملف PDF لا يحتوي على نص قابل للقراءة في طبقة النص"
        }

        val codes = parseCardCodesFromText(text)
        if (codes.isEmpty()) {
            emptyList<String>() to "تمت قراءة طبقة النص ولكن لم يتم العثور على أكواد صالحة"
        } else {
            codes to "تم استخراج ${codes.size} كرتاً من طبقة النص (مع الحفاظ الكامل على حالة الأحرف)"
        }
    } catch (e: Exception) {
        emptyList<String>() to "خطأ أثناء قراءة PDF: ${e.localizedMessage ?: "تعذر التحليل"}"
    }
}

@Composable
fun OffersScreen(state: AppState) {
    var offerName by remember { mutableStateOf("") }
    var globalPts by remember { mutableStateOf(state.globalPointsTarget.toString()) }
    var globalSameCat by remember { mutableStateOf(state.globalRewardSameCategory) }

    val mainCats = state.categories.filter { !it.isOfferOnly }
    val offerCats = state.categories.filter { it.isOfferOnly }

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("إضافة باقة عرض مجانية (تُغذّى عبر PDF أو نص)", fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = offerName,
                        onValueChange = { offerName = it },
                        label = { Text("اسم باقة العرض (مثال: 100free)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (offerName.isNotBlank()) {
                                val newOffer = VoucherCategory(
                                    id = "offer_${System.currentTimeMillis()}",
                                    name = offerName.trim(),
                                    price = 0,
                                    isOfferOnly = true
                                )
                                DiaNetStore.updateStateAndSave {
                                    it.copy(categories = it.categories + newOffer)
                                }
                                offerName = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("إنشاء باقة العرض")
                    }
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("تحكم عام بنقاط المكافآت", fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = globalPts,
                        onValueChange = { globalPts = it.filter { ch -> ch.isDigit() } },
                        label = { Text("عدد النقاط العام للمكافأة") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = globalSameCat, onCheckedChange = { globalSameCat = it })
                        Spacer(Modifier.width(8.dp))
                        Text("الكرت المجاني من نفس الفئة (أخذ الكرت التالي مباشرة)")
                    }
                    Button(onClick = {
                        val pts = globalPts.toIntOrNull()?.coerceAtLeast(1) ?: 10
                        DiaNetStore.updateStateAndSave {
                            it.copy(globalPointsTarget = pts, globalRewardSameCategory = globalSameCat)
                        }
                    }) {
                        Text("حفظ الضبط العام")
                    }
                }
            }
        }

        item {
            Text("تخصيص النقاط وربط العروض لكل باقة أساسية بشكل مستقل:", fontWeight = FontWeight.Bold)
        }

        items(mainCats, key = { it.id }) { cat ->
            Card(shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${cat.name} (${cat.price} ر.ي)", fontWeight = FontWeight.Bold)
                        Switch(
                            checked = cat.pointsEnabled,
                            onCheckedChange = { enabled ->
                                cat.pointsEnabled = enabled
                                DiaNetStore.updateStateAndSave { it }
                            }
                        )
                    }
                    if (cat.pointsEnabled) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("هدف النقاط: ${cat.pointsTarget}", modifier = Modifier.weight(1f))
                            IconButton(onClick = {
                                if (cat.pointsTarget > 1) {
                                    cat.pointsTarget--
                                    DiaNetStore.updateStateAndSave { it }
                                }
                            }) {
                                Icon(Icons.Filled.Close, contentDescription = "تقليل")
                            }
                            IconButton(onClick = {
                                cat.pointsTarget++
                                DiaNetStore.updateStateAndSave { it }
                            }) {
                                Icon(Icons.Filled.Add, contentDescription = "زيادة")
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = cat.rewardFromSameCategory,
                                onCheckedChange = {
                                    cat.rewardFromSameCategory = it
                                    DiaNetStore.updateStateAndSave { s -> s }
                                }
                            )
                            Text("من نفس الفئة (الكرت التالي)", fontSize = 12.sp)
                        }
                        if (!cat.rewardFromSameCategory && offerCats.isNotEmpty()) {
                            Text("ربط بباقة عرض محددة:", fontSize = 12.sp)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                offerCats.forEach { off ->
                                    FilterChip(
                                        selected = cat.rewardOfferCategoryId == off.id,
                                        onClick = {
                                            cat.rewardOfferCategoryId = off.id
                                            DiaNetStore.updateStateAndSave { s -> s }
                                        },
                                        label = { Text("${off.name} (${off.availableCards.size})") }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ArchiveScreen(state: AppState) {
    val clipboard = LocalClipboardManager.current
    var tabIndex by remember { mutableIntStateOf(0) }
    var subFilter by remember { mutableStateOf("ALL") }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        TabRow(selectedTabIndex = tabIndex) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("مكتمل") })
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("غير مكتمل") })
        }

        if (tabIndex == 1) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = subFilter == "ALL", onClick = { subFilter = "ALL" }, label = { Text("الكل") })
                FilterChip(selected = subFilter == "ALT_ID", onClick = { subFilter = "ALT_ID" }, label = { Text("رقم بديل") })
                FilterChip(selected = subFilter == "MISSING_DATA", onClick = { subFilter = "MISSING_DATA" }, label = { Text("نقص بيانات") })
            }
        }

        Spacer(Modifier.height(8.dp))
        val list = state.archive.filter { entry ->
            if (tabIndex == 0) entry.completed
            else !entry.completed && (subFilter == "ALL" || entry.failReason == subFilter)
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.id }) { item ->
                Card(shape = RoundedCornerShape(12.dp)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (item.completed) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                                    contentDescription = null,
                                    tint = if (item.completed) Color(0xFF16A34A) else Color(0xFFDC2626)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "${item.walletName} • ${item.amount} ر.ي",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(item.timestamp, fontSize = 11.sp)
                        }

                        if (item.customerName.isNotBlank()) Text("الاسم: ${item.customerName}", fontSize = 12.sp)
                        if (item.phoneOrId.isNotBlank()) Text("الرقم / المعرف: ${item.phoneOrId}", fontSize = 12.sp)
                        if (item.cardCode.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("الكرت: ${item.cardCode}", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                IconButton(onClick = { clipboard.setText(AnnotatedString(item.cardCode)) }) {
                                    Icon(Icons.Filled.Check, contentDescription = "نسخ الكرت", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        if (!item.completed) {
                            val reasonLabel = when (item.failReason) {
                                "ALT_ID" -> "السبب: رقم بديل (جاهز للنسخ وإعادة الإرسال أو رد المبلغ)"
                                "MISSING_DATA" -> "السبب: نقص بيانات / رقم غير مكتمل"
                                "NO_STOCK" -> "السبب: نفاد كروت الفئة"
                                "SMS_FAILED" -> "السبب: تعذر إرسال SMS"
                                else -> "غير مطابق لفئة"
                            }
                            Text(reasonLabel, fontSize = 12.sp, color = Color(0xFFEF4444))
                            if (item.phoneOrId.isNotBlank()) {
                                IconButton(onClick = { clipboard.setText(AnnotatedString(item.phoneOrId)) }) {
                                    Icon(Icons.Filled.Check, contentDescription = "نسخ الرقم/المعرف", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WalletsScreen(state: AppState) {
    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(state.wallets, key = { it.id }) { wallet ->
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(wallet.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Switch(
                            checked = wallet.enabled,
                            onCheckedChange = { en ->
                                wallet.enabled = en
                                DiaNetStore.updateStateAndSave { it }
                            }
                        )
                    }
                    OutlinedTextField(
                        value = wallet.smsSenderTag,
                        onValueChange = {
                            wallet.smsSenderTag = it
                            DiaNetStore.updateStateAndSave { s -> s }
                        },
                        label = { Text("وسم الرسائل النصية (SMS)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = wallet.appPackageName,
                        onValueChange = {
                            wallet.appPackageName = it
                            DiaNetStore.updateStateAndSave { s -> s }
                        },
                        label = { Text("حزمة التطبيق (إشعارات التطبيق)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = wallet.allowSms,
                                onCheckedChange = {
                                    wallet.allowSms = it
                                    DiaNetStore.updateStateAndSave { s -> s }
                                }
                            )
                            Text("رسائل SMS", fontSize = 12.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = wallet.allowAppNotification,
                                onCheckedChange = {
                                    wallet.allowAppNotification = it
                                    DiaNetStore.updateStateAndSave { s -> s }
                                }
                            )
                            Text("إشعارات التطبيق", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ManualSmsScreen(state: AppState) {
    val mainCats = state.categories.filter { !it.isOfferOnly }
    var selectedCat by remember(mainCats) { mutableStateOf(mainCats.firstOrNull()) }
    var menuExpanded by remember { mutableStateOf(false) }
    var phoneInput by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (mainCats.isEmpty()) {
            Text("لا توجد باقات متاحة.")
            return
        }
        Box {
            OutlinedButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = selectedCat?.let { "الباقة: ${it.name} (${it.price} ر.ي)" } ?: "اختر الباقة",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                mainCats.forEach { cat ->
                    DropdownMenuItem(
                        text = { Text("${cat.name} • متاح: ${cat.availableCards.size}") },
                        onClick = {
                            selectedCat = cat
                            menuExpanded = false
                        }
                    )
                }
            }
        }

        val nextCard = selectedCat?.availableCards?.firstOrNull() ?: "لا يوجد كرت متاح"
        Card(shape = RoundedCornerShape(12.dp)) {
            Text(
                text = "الكرت الجاهز للإرسال: $nextCard",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(12.dp)
            )
        }

        OutlinedTextField(
            value = phoneInput,
            onValueChange = { phoneInput = it.filter { ch -> ch.isDigit() }.take(9) },
            label = { Text("رقم هاتف العميل (9 أرقام)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = {
                val cat = selectedCat ?: return@Button
                if (phoneInput.length != 9) {
                    feedback = "يرجى إدخال رقم صحيح من 9 أرقام"
                    return@Button
                }
                val ok = DiaNetStore.dispenseCard(
                    phone = phoneInput,
                    customerName = "",
                    category = cat,
                    rawMessage = "إرسال يدوي عبر SMS",
                    walletName = "يدوي"
                )
                feedback = if (ok) "تم الإرسال وتحديث المخزون والأرشيف" else "لم يتم الإرسال ولم يُخصم أي كرت"
                if (ok) phoneInput = ""
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.Send, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("إرسال عبر الرسائل النصية (SMS)")
        }

        if (feedback.isNotBlank()) {
            Text(feedback, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun SalesAndCustomersScreen(state: AppState) {
    val ctx = LocalContext.current
    val selectedMonth = remember { SimpleDateFormat("yyyy-MM", Locale.getDefault()).format(Date()) }
    val mainCats = state.categories.filter { !it.isOfferOnly }

    val totalMonthAmount = mainCats.sumOf { cat ->
        (cat.monthlySoldCount[selectedMonth] ?: 0) * cat.price
    }

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("إحصاءات المبيعات الشهرية ($selectedMonth)", fontWeight = FontWeight.Bold)
                    Text("إجمالي المبيعات للشهر: $totalMonthAmount ر.ي", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    OutlinedButton(
                        onClick = {
                            val shareText = buildString {
                                appendLine("تقرير مبيعات شبكة ضياء نت ($selectedMonth)")
                                appendLine("الإجمالي: $totalMonthAmount ر.ي")
                                mainCats.forEach { c ->
                                    val cnt = c.monthlySoldCount[selectedMonth] ?: 0
                                    appendLine("- ${c.name}: مباع $cnt | إجمالي ${cnt * c.price} ر.ي | متاح ${c.availableCards.size}")
                                }
                            }
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            ctx.startActivity(Intent.createChooser(sendIntent, "تصدير / مشاركة التقرير"))
                        }
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("تصدير / مشاركة الإحصاءات")
                    }
                }
            }
        }

        items(mainCats, key = { it.id }) { cat ->
            val soldInMonth = cat.monthlySoldCount[selectedMonth] ?: 0
            Card(shape = RoundedCornerShape(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("${cat.name} (${cat.price} ر.ي)", fontWeight = FontWeight.Bold)
                        Text("مباع في الشهر: $soldInMonth | متاح: ${cat.availableCards.size}", fontSize = 12.sp)
                    }
                    Text("${soldInMonth * cat.price} ر.ي", fontWeight = FontWeight.Bold)
                }
            }
        }

        item {
            Text("العملاء وإحصائيات الشراء لكل فئة:", fontWeight = FontWeight.Bold)
        }

        items(state.customers, key = { it.phone }) { cust ->
            val breakdown = cust.countsByCategory.entries.mapNotNull { (catId, count) ->
                val catName = state.categories.find { it.id == catId }?.name ?: catId
                "$catName: $count"
            }.joinToString(" • ")

            Card(shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("${cust.name.ifBlank { "عميل" }} • ${cust.phone}", fontWeight = FontWeight.Bold)
                    Text(breakdown.ifBlank { "لا توجد مشتريات" }, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun BackupScreen(state: AppState) {
    var mode by remember { mutableStateOf(state.backupScheduleMode) }
    var timesText by remember { mutableStateOf(state.backupTimesText) }

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("نسخ احتياطي فوري وجدولة مرنة", fontWeight = FontWeight.Bold)
                    Button(
                        onClick = { DiaNetStore.createManualBackup("نسخة احتياطية فورية") },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("حفظ نسخة احتياطية الآن")
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        listOf("MULTI_DAILY" to "أكثر من مرة", "DAILY" to "يومياً", "WEEKLY" to "أسبوعياً", "MONTHLY" to "شهرياً", "MANUAL" to "يدوي")
                            .forEach { (code, label) ->
                                FilterChip(
                                    selected = mode == code,
                                    onClick = { mode = code },
                                    label = { Text(label, fontSize = 11.sp) }
                                )
                            }
                    }

                    OutlinedTextField(
                        value = timesText,
                        onValueChange = { timesText = it },
                        label = { Text("أوقات التنفيذ (مثال: 08:00, 12:00, 22:00)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            DiaNetStore.updateStateAndSave {
                                it.copy(backupScheduleMode = mode, backupTimesText = timesText)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("حفظ جدولة النسخ الاحتياطي")
                    }
                }
            }
        }

        items(state.backups, key = { it.id }) { bk ->
            Card(shape = RoundedCornerShape(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(bk.label, fontWeight = FontWeight.Bold)
                        Text(bk.createdAt, fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { DiaNetStore.restoreBackup(bk) }) {
                        Text("استعادة")
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(state: AppState) {
    val ctx = LocalContext.current
    val sims = remember { DiaNetStore.getAvailableSims(ctx) }
    var adminPhone by remember { mutableStateOf(state.adminPhone) }
    var lowStockText by remember { mutableStateOf(state.lowStockThreshold.toString()) }
    var notifyFailure by remember { mutableStateOf(state.notifyAdminOnFailure) }
    var notifyLowStock by remember { mutableStateOf(state.notifyAdminOnLowStock) }
    var selectedSim by remember { mutableIntStateOf(state.selectedSimSubId) }
    var promoText by remember { mutableStateOf(state.promoFooter) }
    var doubleSpace by remember { mutableStateOf(state.footerDoubleSpace) }
    var autoTheme by remember { mutableStateOf(state.autoThemeByTime) }
    var listenerActive by remember { mutableStateOf(state.listenerEnabled) }
    var savedMsg by remember { mutableStateOf("") }

    val currentMonth = remember { SimpleDateFormat("yyyy-MM", Locale.getDefault()).format(Date()) }
    val mainCats = state.categories.filter { !it.isOfferOnly }

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("إعدادات الإدارة والطوارئ والمراقبة والشرائح", fontWeight = FontWeight.Bold)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("تفعيل مراقبة الإشعارات والرسائل")
                        Switch(checked = listenerActive, onCheckedChange = { listenerActive = it })
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("تبديل تلقائي للوضع الليلي/النهاري حسب الوقت")
                        Switch(checked = autoTheme, onCheckedChange = { autoTheme = it })
                    }

                    OutlinedTextField(
                        value = adminPhone,
                        onValueChange = { adminPhone = it.filter { ch -> ch.isDigit() } },
                        label = { Text("رقم الإدارة لتنبيهات الطوارئ (SMS)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("تنبيه الإدارة عند فشل الإرسال / مراجعة العملية")
                        Switch(checked = notifyFailure, onCheckedChange = { notifyFailure = it })
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("تنبيه الإدارة عند نقص أو نفاد المخزون")
                        Switch(checked = notifyLowStock, onCheckedChange = { notifyLowStock = it })
                    }

                    OutlinedTextField(
                        value = lowStockText,
                        onValueChange = { lowStockText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("حد التنبيه عند انخفاض المخزون (مثال: 20 أو 50)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("اختيار شريحة الجوال (SIM) للإرسال:", fontWeight = FontWeight.SemiBold)
                    if (sims.isEmpty()) {
                        Text("شريحة النظام الافتراضية", fontSize = 12.sp)
                    } else {
                        sims.forEach { sim ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().clickable { selectedSim = sim.subscriptionId }
                            ) {
                                RadioButton(
                                    selected = selectedSim == sim.subscriptionId,
                                    onClick = { selectedSim = sim.subscriptionId }
                                )
                                Text(sim.label)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = promoText,
                        onValueChange = { promoText = it },
                        label = { Text("رسالة نهاية الكرت") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = doubleSpace, onCheckedChange = { doubleSpace = it })
                        Text("ترك سطر فارغ إضافي قبل رسالة النهاية", fontSize = 12.sp)
                    }

                    Button(
                        onClick = {
                            val threshold = lowStockText.toIntOrNull()?.coerceAtLeast(1) ?: 20
                            DiaNetStore.updateStateAndSave {
                                it.copy(
                                    listenerEnabled = listenerActive,
                                    autoThemeByTime = autoTheme,
                                    adminPhone = adminPhone.trim(),
                                    lowStockThreshold = threshold,
                                    notifyAdminOnFailure = notifyFailure,
                                    notifyAdminOnLowStock = notifyLowStock,
                                    selectedSimSubId = selectedSim,
                                    promoFooter = promoText,
                                    footerDoubleSpace = doubleSpace,
                                    statusBanner = "تم حفظ وتنشيط الإعدادات بنجاح"
                                )
                            }
                            DiaNetStore.setAutoTheme(autoTheme)
                            savedMsg = "تم حفظ الإعدادات وتنشيطها"
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("حفظ وتنشيط الإعدادات")
                    }

                    if (savedMsg.isNotBlank()) {
                        Text(savedMsg, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Text("جدول الباقات والمخزون الشهري ($currentMonth):", fontWeight = FontWeight.Bold)
        }

        items(mainCats, key = { it.id }) { cat ->
            val isLow = cat.availableCards.size <= state.lowStockThreshold
            val monthUsed = cat.monthlySoldCount[currentMonth] ?: 0
            Card(shape = RoundedCornerShape(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("${cat.name} (${cat.price} ر.ي)", fontWeight = FontWeight.Bold)
                        Text(
                            "متاح: ${cat.availableCards.size} | مستخدم هذا الشهر: $monthUsed | إجمالي مستخدم: ${cat.usedCards.size}",
                            fontSize = 12.sp
                        )
                    }
                    if (isLow) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFDC2626))
                        )
                    }
                }
            }
        }
    }
}
