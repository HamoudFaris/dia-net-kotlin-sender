package com.dianet.vouchers.domain

import java.util.Calendar
import java.util.TimeZone

data class Schedule(
    val mode: String,                 // MANUAL | DAILY | WEEKLY | MONTHLY | INTERVAL
    val timesMinutes: List<Int>,      // دقائق منذ منتصف الليل
    val daysOfWeek: Set<Int>,         // Calendar.SUNDAY..SATURDAY
    val daysOfMonth: Set<Int>,        // 1..31
    val intervalHours: Int
)

/** جدولة مرنة مع "تعويض" الفرص الفائتة: إذا كان الهاتف مطفأ وقت النسخة، تنفَّذ عند أول فرصة. */
object BackupSchedule {
    fun parseTimes(text: String): List<Int> =
        text.split(',', '،', ' ', ';').mapNotNull {
            val m = Regex("^(\\d{1,2}):(\\d{2})$").find(it.trim()) ?: return@mapNotNull null
            val h = m.groupValues[1].toInt(); val mi = m.groupValues[2].toInt()
            if (h in 0..23 && mi in 0..59) h * 60 + mi else null
        }.distinct().sorted()

    fun parseInts(text: String, range: IntRange): Set<Int> =
        text.split(',', '،', ' ', ';').mapNotNull { it.trim().toIntOrNull() }.filter { it in range }.toSet()

    fun isDue(s: Schedule, lastRunMillis: Long, nowMillis: Long, tz: TimeZone = TimeZone.getDefault()): Boolean {
        if (s.mode == "MANUAL") return false
        if (s.mode == "INTERVAL") {
            val h = s.intervalHours.coerceAtLeast(1)
            return lastRunMillis == 0L || nowMillis - lastRunMillis >= h * 3_600_000L
        }
        val latest = latestScheduled(s, nowMillis, tz) ?: return false
        return latest > lastRunMillis
    }

    fun latestScheduled(s: Schedule, nowMillis: Long, tz: TimeZone): Long? {
        val times = s.timesMinutes.ifEmpty { listOf(22 * 60) }
        var best: Long? = null
        val lookBack = when (s.mode) { "DAILY" -> 2; "WEEKLY" -> 8; "MONTHLY" -> 63; else -> return null }
        for (back in 0..lookBack) {
            val day = Calendar.getInstance(tz).apply { timeInMillis = nowMillis; add(Calendar.DAY_OF_YEAR, -back) }
            val ok = when (s.mode) {
                "DAILY" -> true
                "WEEKLY" -> day.get(Calendar.DAY_OF_WEEK) in s.daysOfWeek
                else -> {
                    val max = day.getActualMaximum(Calendar.DAY_OF_MONTH)
                    val dom = day.get(Calendar.DAY_OF_MONTH)
                    s.daysOfMonth.any { minOf(it, max) == dom }
                }
            }
            if (!ok) continue
            for (m in times) {
                val c = (day.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, m / 60); set(Calendar.MINUTE, m % 60)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                val t = c.timeInMillis
                if (t <= nowMillis && (best == null || t > best!!)) best = t
            }
            if (best != null) break
        }
        return best
    }
}
