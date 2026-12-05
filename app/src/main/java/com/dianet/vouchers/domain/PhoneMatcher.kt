package com.dianet.vouchers.domain

data class PhoneCandidate(val phone: String, val name: String, val score: Double, val matched: Int)

/** اقتراح عملاء سابقين عندما يصل رقم ناقص أو مُقنَّع من الشركة. */
object PhoneMatcher {
    fun suggest(
        idRaw: String,
        kind: PhoneKind,
        senderName: String,
        known: List<Pair<String, String>>,
        limit: Int = 3
    ): List<PhoneCandidate> {
        val out = ArrayList<PhoneCandidate>()
        val sn = ArabicText.normalize(senderName).trim()
        for ((phone, name) in known) {
            if (phone.length != 9) continue
            val matched = when (kind) {
                PhoneKind.PARTIAL ->
                    if (idRaw.length in 7..8 && isSubsequence(idRaw, phone)) idRaw.length else 0
                PhoneKind.MASKED ->
                    if (idRaw.length == 9 && idRaw.indices.all { idRaw[it] == '*' || idRaw[it] == phone[it] })
                        idRaw.count { it.isDigit() } else 0
                else -> 0
            }
            if (matched == 0) continue
            var score = matched / 9.0
            val nn = ArabicText.normalize(name).trim()
            if (sn.isNotEmpty() && nn.isNotEmpty()) {
                if (sn == nn) score += 0.15
                else if (sn.split(" ").toSet().intersect(nn.split(" ").toSet()).size >= 2) score += 0.08
            }
            out.add(PhoneCandidate(phone, name, minOf(score, 1.0), matched))
        }
        return out.sortedByDescending { it.score }.take(limit)
    }

    fun isSubsequence(small: String, big: String): Boolean {
        var i = 0
        for (c in big) if (i < small.length && small[i] == c) i++
        return i == small.length
    }
}
