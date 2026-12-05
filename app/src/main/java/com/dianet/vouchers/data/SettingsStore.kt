package com.dianet.vouchers.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

data class SettingsData(
    val themeMode: Int = 0,               // 0 تلقائي حسب الوقت، 1 نهاري، 2 ليلي، 3 حسب النظام
    val adminPhone: String = "",
    val lowStock: Int = 5,
    val notifyFail: Boolean = true,
    val notifyLow: Boolean = true,
    val notifyUnmatched: Boolean = false, // تنبيه للإيداعات التي لا تطابق أي باقة (غالباً ليست مبيعات)
    val simSubId: Int = -1,
    val msgPrefix: String = "",
    val msgSuffix: String = "",
    val monitoring: Boolean = true,
    val keepAlive: Boolean = true,        // خدمة التشغيل الدائم
    val backupMode: String = "MANUAL",    // MANUAL DAILY WEEKLY MONTHLY INTERVAL
    val backupTimes: String = "22:00",
    val backupDaysOfWeek: String = "6",   // 1=الأحد ... 7=السبت (Calendar)
    val backupDaysOfMonth: String = "1",
    val backupIntervalHours: Int = 12,
    val backupKeep: Int = 30,
    val lastBackup: Long = 0,
    val backupTreeUri: String = ""
)

class SettingsStore(ctx: Context) {
    private val p = ctx.getSharedPreferences("dianet_settings", Context.MODE_PRIVATE)
    private val _flow = MutableStateFlow(read())
    val flow: StateFlow<SettingsData> = _flow

    private fun read(): SettingsData {
        val d = SettingsData()
        return SettingsData(
            themeMode = p.getInt("themeMode", d.themeMode),
            adminPhone = p.getString("adminPhone", d.adminPhone) ?: "",
            lowStock = p.getInt("lowStock", d.lowStock),
            notifyFail = p.getBoolean("notifyFail", d.notifyFail),
            notifyLow = p.getBoolean("notifyLow", d.notifyLow),
            notifyUnmatched = p.getBoolean("notifyUnmatched", d.notifyUnmatched),
            simSubId = p.getInt("simSubId", d.simSubId),
            msgPrefix = p.getString("msgPrefix", "") ?: "",
            msgSuffix = p.getString("msgSuffix", "") ?: "",
            monitoring = p.getBoolean("monitoring", d.monitoring),
            keepAlive = p.getBoolean("keepAlive", d.keepAlive),
            backupMode = p.getString("backupMode", d.backupMode) ?: "MANUAL",
            backupTimes = p.getString("backupTimes", d.backupTimes) ?: "22:00",
            backupDaysOfWeek = p.getString("backupDaysOfWeek", d.backupDaysOfWeek) ?: "6",
            backupDaysOfMonth = p.getString("backupDaysOfMonth", d.backupDaysOfMonth) ?: "1",
            backupIntervalHours = p.getInt("backupIntervalHours", d.backupIntervalHours),
            backupKeep = p.getInt("backupKeep", d.backupKeep),
            lastBackup = p.getLong("lastBackup", 0),
            backupTreeUri = p.getString("backupTreeUri", "") ?: ""
        )
    }

    @Synchronized
    fun update(t: (SettingsData) -> SettingsData) {
        val n = t(_flow.value)
        p.edit()
            .putInt("themeMode", n.themeMode).putString("adminPhone", n.adminPhone)
            .putInt("lowStock", n.lowStock).putBoolean("notifyFail", n.notifyFail)
            .putBoolean("notifyLow", n.notifyLow).putBoolean("notifyUnmatched", n.notifyUnmatched).putInt("simSubId", n.simSubId)
            .putString("msgPrefix", n.msgPrefix).putString("msgSuffix", n.msgSuffix)
            .putBoolean("monitoring", n.monitoring).putBoolean("keepAlive", n.keepAlive)
            .putString("backupMode", n.backupMode).putString("backupTimes", n.backupTimes)
            .putString("backupDaysOfWeek", n.backupDaysOfWeek).putString("backupDaysOfMonth", n.backupDaysOfMonth)
            .putInt("backupIntervalHours", n.backupIntervalHours).putInt("backupKeep", n.backupKeep)
            .putLong("lastBackup", n.lastBackup).putString("backupTreeUri", n.backupTreeUri)
            .apply()
        _flow.value = n
    }

    fun toJson(): String {
        val s = _flow.value
        return JSONObject().apply {
            put("themeMode", s.themeMode); put("adminPhone", s.adminPhone); put("lowStock", s.lowStock)
            put("notifyFail", s.notifyFail); put("notifyLow", s.notifyLow)
            put("msgPrefix", s.msgPrefix); put("msgSuffix", s.msgSuffix)
            put("backupMode", s.backupMode); put("backupTimes", s.backupTimes)
            put("backupDaysOfWeek", s.backupDaysOfWeek); put("backupDaysOfMonth", s.backupDaysOfMonth)
            put("backupIntervalHours", s.backupIntervalHours); put("backupKeep", s.backupKeep)
        }.toString()
    }

    fun restoreFromJson(json: String) {
        val o = JSONObject(json)
        update {
            it.copy(
                themeMode = o.optInt("themeMode", it.themeMode), adminPhone = o.optString("adminPhone", it.adminPhone),
                lowStock = o.optInt("lowStock", it.lowStock), notifyFail = o.optBoolean("notifyFail", it.notifyFail),
                notifyLow = o.optBoolean("notifyLow", it.notifyLow), msgPrefix = o.optString("msgPrefix", it.msgPrefix),
                msgSuffix = o.optString("msgSuffix", it.msgSuffix), backupMode = o.optString("backupMode", it.backupMode),
                backupTimes = o.optString("backupTimes", it.backupTimes),
                backupDaysOfWeek = o.optString("backupDaysOfWeek", it.backupDaysOfWeek),
                backupDaysOfMonth = o.optString("backupDaysOfMonth", it.backupDaysOfMonth),
                backupIntervalHours = o.optInt("backupIntervalHours", it.backupIntervalHours),
                backupKeep = o.optInt("backupKeep", it.backupKeep)
            )
        }
    }
}
