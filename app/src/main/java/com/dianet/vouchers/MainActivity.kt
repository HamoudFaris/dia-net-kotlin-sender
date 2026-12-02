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
        appContext = context.applicationContext
        PDFBoxResourceLoader.init(appContext)
        ensureAlertChannel(context.applicationContext)
        loadFromPrefs(context.applicationContext)
        applyAutoThemeIfNeeded()
        checkScheduledBackup()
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
            if (current.notifyAdminOnFailure && current.adminPhone.isNotBlank()) {
                val info = if (isAlternateId) {
                    "السبب: رقم بديل\nالمعرف/الرقم: $extractedId\nالمبلغ: $amount"
                } else {
                    "السبب: نقص بيانات\nالاسم: ${senderName.ifBlank { "لا يوجد" }}\nالرقم الناقص: ${extractedId.ifBlank { "لا يوجد" }}\nالمبلغ: $amount"
                }
                sendSmsInternal(current.adminPhone.trim(), "تنبيه كروت ضياء نت\n$info", current.selectedSimSubId)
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
            if (current.notifyAdminOnFailure && current.adminPhone.isNotBlank()) {
                sendSmsInternal(
                    current.adminPhone.trim(),
                    "تنبيه نفاد مخزون\nالباقة: ${category.name}\nالرقم المرسل إليه: $phone",
                    current.selectedSimSubId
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
            if (current.notifyAdminOnFailure && current.adminPhone.isNotBlank()) {
                sendSmsInternal(
                    current.adminPhone.trim(),
                    "فشل إرسال SMS\nالرقم: $phone\nالباقة: ${category.name}",
                    current.selectedSimSubId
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

        if (category.availableCards.size <= current.lowStockThreshold && current.notifyAdminOnLowStock && current.adminPhone.isNotBlank()) {
            sendSmsInternal(
                current.adminPhone.trim(),
                "تنبيه انخفاض مخزون\nالباقة: ${category.name}\nالمتبقي: ${category.availableCards.size} كرت",
                current.selectedSimSubId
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
            val subMgr = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager
            subMgr.activeSubscriptionInfoList?.mapIndexed { idx, info ->
                val title = info.displayName?.toString()?.takeIf { it.isNotBlank() } ?: "شريحة ${idx + 1}"
                SimOption(info.subscriptionId, "SIM ${idx + 1}: $title")
            } ?: emptyList()
        } catch (_: Exception) {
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
            .setSmallIcon(android.R.drawable.ic_dialog_info)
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
            cuo.
