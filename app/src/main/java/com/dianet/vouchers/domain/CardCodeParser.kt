package com.dianet.vouchers.domain

data class ParseResult(
    val codes: List<String>,
    val duplicatesInInput: Int,
    val splitMerged: Int,
    val dominantLength: Int?,
    val rejected: List<String>
)

/**
 * يستخرج أكواد الكروت من نص. الحالة (كبير/صغير) محفوظة دائماً.
 * مشكلة الدمج: إذا التصق كودان في كلمة واحدة نفصلهما بناءً على الطول السائد للكروت.
 */
object CardCodeParser {
    private val unitRx = Regex("^\\d+(gb|mb|g|m|h|hr|hrs|d|day|days|min|mins)$", RegexOption.IGNORE_CASE)
    private val blocked = setOf("d.net", "dia-net", "wifi")

    fun parse(raw: String, forcedLength: Int? = null): ParseResult {
        val tokens = raw.replace(Regex("[,;|،؛\\t]"), " ").split(Regex("\\s+"))
        val rejected = ArrayList<String>()
        val cands = ArrayList<String>()
        for (t0 in tokens) {
            val t = t0.trim().trim('"', '\'', '[', ']', '(', ')', '{', '}', '<', '>', ':')
            if (t.length < 4 || t.length > 120) continue
            if (ArabicText.hasArabic(t)) continue
            if (t.lowercase() in blocked || unitRx.matches(t)) { rejected.add(t); continue }
            val hasLetter = t.any { it in 'a'..'z' || it in 'A'..'Z' }
            val hasDigit = t.any { it.isDigit() }
            if (hasLetter && hasDigit && t.all { it.isLetterOrDigit() || it in "-_." }) cands.add(t)
        }
        val lengths = cands.groupingBy { it.length }.eachCount()
        val best = lengths.maxByOrNull { it.value }
        val dominant = forcedLength ?: best?.takeIf { it.value >= 3 && it.value * 100 >= cands.size * 55 }?.key

        val out = ArrayList<String>()
        var split = 0
        for (c in cands) {
            if (dominant == null) { out.add(c); continue }
            when {
                c.length == dominant -> out.add(c)
                c.length % dominant == 0 && c.length / dominant in 2..8 -> {
                    c.chunked(dominant).forEach { out.add(it) }; split++
                }
                else -> rejected.add(c)
            }
        }
        val seen = HashSet<String>()
        val unique = out.filter { seen.add(it) }
        return ParseResult(unique, out.size - unique.size, split, dominant, rejected.take(20))
    }
}
