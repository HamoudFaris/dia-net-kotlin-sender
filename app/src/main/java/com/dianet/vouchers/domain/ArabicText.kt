package com.dianet.vouchers.domain

/** أدوات تطبيع النص العربي: تشكيل، همزات، أرقام هندية. بدون أي اعتماد على أندرويد. */
object ArabicText {
    private val marks = Regex("[\\u064B-\\u065F\\u0670\\u0640]")

    fun digitsToAscii(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) {
            sb.append(
                when (c) {
                    in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
                    in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
                    else -> c
                }
            )
        }
        return sb.toString()
    }

    /** للمقارنة فقط (كلمة اضيف، خصم...). لا تُستخدم لعرض الأسماء. */
    fun normalize(s: String): String {
        val d = digitsToAscii(s).replace(marks, "")
        val sb = StringBuilder(d.length)
        for (c in d) {
            sb.append(
                when (c) {
                    'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                    'ى' -> 'ي'
                    'ة' -> 'ه'
                    else -> c
                }
            )
        }
        return sb.toString()
    }

    fun hasArabic(s: String): Boolean = s.any { it.code in 0x0600..0x06FF }
}
