package com.dianet.vouchers.domain

enum class PhoneKind { FULL, PARTIAL, MASKED, ALT_ID, NONE }

data class ParsedDeposit(
    val amount: Int,
    val balance: Int?,
    val name: String,
    val idRaw: String,
    val phone: String?,
    val kind: PhoneKind
)

/**
 * يحلل رسائل الإيداع. القاعدة: لا نعمل شيئاً إلا إذا بدأت الرسالة بكلمة "اضيف"
 * (بأي همزة/تشكيل/خطأ إملائي بسيط) ولم تحتوِ كلمة "خصم".
 */
object DepositParser {
    val defaultKeywords = listOf("اضيف", "اضف", "اضافه")
    private val trimChars = charArrayOf(':', '：', '،', ',', '.', '-', '*')
    private val numberRx = Regex("\\d[\\d,]*(?:\\.\\d+)?")
    private val balanceRx = Regex(
        "رص(?:يد\\S*)?\\s*(?:الحالي|المتاح|الجديد)?\\s*(?:هو)?\\s*[:：]?\\s*(\\d[\\d,]*)"
    )
    private val fromRx = Regex("(?:^|\\s)من\\s+(.+)$", RegexOption.DOT_MATCHES_ALL)
    private val maskedRx = Regex("(?<![\\d*xX•])[\\d*xX•]{9}(?![\\d*xX•])")
    private val digitRun = Regex("\\d{3,15}")
    private val currencyRx = Regex("ر\\.\\s?ي|ر\\.\\s?س|ريال|يمني|سعودي|دولار|YER|SAR", RegexOption.IGNORE_CASE)

    /**
     * الرسالة تُعتبر إيداعاً فقط إذا بدأت بإحدى كلمات المحفظة (اضيف / استلمت ...).
     * أي رسالة تبدأ بغيرها (خصم، سحب، ...) تُهمل فوراً دون أي تحليل.
     */
    fun looksLikeDeposit(text: String, keywords: List<String> = defaultKeywords): Boolean {
        val n = ArabicText.normalize(text).trim()
        if (n.isEmpty()) return false
        val first = n.split(Regex("\\s+")).first().trim(*trimChars)
        val kws = keywords.map { ArabicText.normalize(it).trim() }.filter { it.isNotEmpty() }
        return isKeyword(first, kws)
    }

    private fun isKeyword(tok: String, kws: List<String>): Boolean {
        if (tok.isEmpty()) return false
        return kws.any { k ->
            tok == k || tok.startsWith(k) ||
                (k.length >= 4 && tok.length in (k.length - 1)..(k.length + 1) && levenshtein(tok, k) <= 1)
        }
    }

    fun parse(text: String, keywords: List<String> = defaultKeywords): ParsedDeposit? {
        if (!looksLikeDeposit(text, keywords)) return null
        val n = ArabicText.normalize(text).trim()
        val t = ArabicText.digitsToAscii(text).trim()
        val first = n.split(Regex("\\s+")).first()
        val rest = if (first.any { it.isDigit() }) n else n.substring(first.length)
        val amountTxt = numberRx.find(rest)?.value ?: return null
        val amount = amountTxt.replace(",", "").toDoubleOrNull()?.toInt() ?: return null
        if (amount <= 0) return null

        val balanceMatch = balanceRx.find(n)
        val balance = balanceMatch?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull()

        var afterFrom = fromRx.find(t)?.groupValues?.get(1)?.trim() ?: ""
        balanceRx.find(afterFrom)?.let { afterFrom = afterFrom.removeRange(it.range) }
        afterFrom = afterFrom.trim()

        var kind = PhoneKind.NONE
        var phone: String? = null
        var idRaw = ""

        val masked = maskedRx.findAll(afterFrom).map { it.value }
            .firstOrNull { m -> m.any { !it.isDigit() } && m.count { it.isDigit() } >= 3 }
        val runs = digitRun.findAll(afterFrom).map { it.value }.toList()

        val fullCandidate = runs.map { normalizePhoneRun(it) }.firstOrNull { it.length == 9 }
        when {
            fullCandidate != null -> { kind = PhoneKind.FULL; phone = fullCandidate; idRaw = fullCandidate }
            masked != null -> { kind = PhoneKind.MASKED; idRaw = masked.map { if (it.isDigit()) it else '*' }.joinToString("") }
            runs.any { it.length in 7..8 && it.startsWith("7") } -> { kind = PhoneKind.PARTIAL; idRaw = runs.first { it.length in 7..8 && it.startsWith("7") } }
            runs.isNotEmpty() -> { kind = PhoneKind.ALT_ID; idRaw = runs.first() }
            else -> kind = PhoneKind.NONE
        }

        var name = afterFrom
        runs.forEach { name = name.replace(it, " ") }
        masked?.let { name = name.replace(it, " ") }
        name = name.replace(currencyRx, " ").replace("*", " ")
            .replace(Regex("[\\p{Punct}\\u060C\\u061B]+"), " ")
            .replace(Regex("\\s+"), " ").trim()
        if (name.all { it.isDigit() || it == ' ' }) name = ""

        return ParsedDeposit(amount, balance, name, idRaw, phone, kind)
    }

    /** 967xxxxxxxxx / 00967xxxxxxxxx / 0xxxxxxxxx إلى تسعة أرقام. */
    fun normalizePhoneRun(run: String): String {
        var r = run
        if (r.startsWith("00967")) r = r.removePrefix("00967")
        else if (r.startsWith("967") && r.length == 12) r = r.removePrefix("967")
        else if (r.startsWith("0") && r.length == 10) r = r.removePrefix("0")
        return r
    }

    fun levenshtein(a: String, b: String): Int {
        val dp = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) dp[i][0] = i
        for (j in 0..b.length) dp[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length) {
            val c = if (a[i - 1] == b[j - 1]) 0 else 1
            dp[i][j] = minOf(dp[i - 1][j] + 1, dp[i][j - 1] + 1, dp[i - 1][j - 1] + c)
        }
        return dp[a.length][b.length]
    }
}
