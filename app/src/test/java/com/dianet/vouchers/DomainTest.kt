package com.dianet.vouchers

import com.dianet.vouchers.domain.*
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.*

class DomainTest {
    private fun ok(name: String, cond: Boolean, info: String = "") = assertTrue("$name $info", cond)

    @Test
    fun allDomainRules() {

    fun p(t: String) = DepositParser.parse(t)
    var r = p("اضيف 100 ريال رصيدك هو 800 من محمد علي 777123456")!!
    ok("full phone", r.amount == 100 && r.balance == 800 && r.phone == "777123456" && r.kind == PhoneKind.FULL && r.name == "محمد علي", r.toString())
    r = p("أُضيف 200 ر.ي إلى حسابك. رص: 1,500 من *علي* 771234567")!!
    ok("diacritics+comma balance", r.amount == 200 && r.balance == 1500 && r.phone == "771234567", r.toString())
    r = p("اضيف 100 من علي محمد قاسم 7289123 رص: 900")!!
    ok("partial 7", r.kind == PhoneKind.PARTIAL && r.idRaw == "7289123" && r.name == "علي محمد قاسم" && r.balance == 900, r.toString())
    r = p("اضيف 100 من 105")!!
    ok("alt id", r.kind == PhoneKind.ALT_ID && r.idRaw == "105", r.toString())
    ok("withdraw ignored", !DepositParser.looksLikeDeposit("تم سحب 100 ريال"))
    r = p("اضيف 100 من 777***456 رص:700")!!
    ok("masked", r.kind == PhoneKind.MASKED && r.idRaw == "777***456", r.toString())
    r = p("اضيف ١٠٠ ريال من ٧٧٧١٢٣٤٥٦")!!
    ok("arabic digits", r.amount == 100 && r.phone == "777123456", r.toString())
    r = p("اضف 500 من 967777123456")!!
    ok("967 prefix", r.phone == "777123456" && r.amount == 500, r.toString())
    r = p("اضبف 100 من 777123456")!!
    ok("typo keyword", r.amount == 100 && r.phone == "777123456", r.toString())
    r = p("اضيف 100 رصيدك هو 800 من محمد")!!
    ok("name only", r.kind == PhoneKind.NONE && r.name == "محمد" && r.balance == 800, r.toString())
    ok("unrelated ignored", !DepositParser.looksLikeDeposit("رصيدك الحالي 500 ريال"))
    ok("hamza variants", DepositParser.looksLikeDeposit("إضيف 100 من 777123456") && DepositParser.looksLikeDeposit("أضيف 100"))


    // ===== رسائل حقيقية من لقطات الشاشة =====
    var j = p("اضيف 100ر.ي تحويل مشترك رص:700ر.ي من حمود فارس 780764759")!!
    ok("jaib real full", j.amount == 100 && j.balance == 700 && j.phone == "780764759" && j.kind == PhoneKind.FULL && j.name == "حمود فارس", j.toString())
    j = p("اضيف 100ر.ي تحويل مشترك رص:600ر.ي من 1039501")!!
    ok("jaib real alt id", j.amount == 100 && j.balance == 600 && j.kind == PhoneKind.ALT_ID && j.idRaw == "1039501", j.toString())
    j = p("اضيف 1000ر.ي تحويل مشترك رص:1000ر.ي من رداد صالح عباد 777833744")!!
    ok("jaib 1000", j.amount == 1000 && j.balance == 1000 && j.phone == "777833744" && j.name == "رداد صالح عباد", j.toString())
    j = p("اضيف 70000ر.ي تحويل مشترك رص:70300ر.ي من صلاح الشبيبي 772822614")!!
    ok("jaib 70000", j.amount == 70000 && j.balance == 70300 && j.phone == "772822614", j.toString())
    j = p("اضيف 100ر.ي تحويل مشترك رص:600ر.ي من ح*** ح*** ف*** 1039501")!!
    ok("jaib notif masked name + alt id", j.kind == PhoneKind.ALT_ID && j.idRaw == "1039501" && j.balance == 600, j.toString())
    j = p("اضيف 100ر.ي تحويل مشترك رص:700ر.ي من حمود ن.")!!
    ok("jaib short notif no phone", j.kind == PhoneKind.NONE && j.balance == 700 && j.amount == 100, j.toString())
    j = p("اضيف 100ر.ي تحويل مشترك رص:700ر.ي من حمود ناجي حمود فارس 780764759")!!
    ok("jaib expanded notif", j.kind == PhoneKind.FULL && j.phone == "780764759", j.toString())
    ok("jaib withdraw ignored", !DepositParser.looksLikeDeposit("خصم 500ر.ي تحويل مشترك رص:300ر.ي الى ح***"))
    val jw = listOf("استلمت")
    val w = DepositParser.parse("استلمت مبلغ 50250 YER من 770772496 رصيدك هو 52450", jw)!!
    ok("jawali real", w.amount == 50250 && w.balance == 52450 && w.phone == "770772496" && w.kind == PhoneKind.FULL, w.toString())
    val w2 = DepositParser.parse("استلمت مبلغ 32,500 YER من 770772496 رصيدك هو 38,850", jw)!!
    ok("jawali commas", w2.amount == 32500 && w2.balance == 38850, w2.toString())
    ok("jawali keyword only", !DepositParser.looksLikeDeposit("اضيف 100 من 777123456", jw) && DepositParser.looksLikeDeposit("استلمت مبلغ 5", jw))
    ok("jawali withdraw ignored", !DepositParser.looksLikeDeposit("سحبت مبلغ 5000 YER", jw))
    ok("partial must start with 7", DepositParser.parse("اضيف 100 من 1234567")!!.kind == PhoneKind.ALT_ID)
    val known = listOf("777123456" to "علي محمد قاسم", "771111111" to "احمد", "777123999" to "علي محمد")
    val s = PhoneMatcher.suggest("7712345", PhoneKind.PARTIAL, "علي محمد قاسم", known)
    ok("partial suggests", s.isNotEmpty() && s[0].phone == "777123456", s.toString())
    val m = PhoneMatcher.suggest("777***456", PhoneKind.MASKED, "", known)
    ok("masked suggests", m.size == 1 && m[0].phone == "777123456", m.toString())

    val rule = RuleDef(1, "عرض", false, setOf(10L), 3, 99L, true, true)
    val all = RuleDef(2, "الكل", true, emptySet(), 2, 98L, true, true)
    var prog = mapOf<Long, Int>()
    var st = OfferEngine.apply(listOf(rule, all), 10, prog)
    ok("offer step1", st.size == 2 && st[0].newProgress == 1 && st[1].newProgress == 1 && st.all { it.rewardsEarned == 0 })
    st = OfferEngine.apply(listOf(rule, all), 10, mapOf(1L to 2, 2L to 1))
    ok("offer reward", st[0].rewardsEarned == 1 && st[0].newProgress == 0 && st[1].rewardsEarned == 1 && st[1].newProgress == 0, st.toString())
    st = OfferEngine.apply(listOf(rule, all), 11, prog)
    ok("offer scope", st.size == 1 && st[0].rule.id == 2L)

    val tz = TimeZone.getTimeZone("UTC")
    fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long = Calendar.getInstance(tz).apply { clear(); set(y, mo - 1, d, h, mi) }.timeInMillis
    val daily = Schedule("DAILY", BackupSchedule.parseTimes("08:00, 12:00, 22:00"), emptySet(), emptySet(), 0)
    ok("daily due", BackupSchedule.isDue(daily, at(2026,12,3,7,59), at(2026,12,3,8,5), tz))
    ok("daily not due", !BackupSchedule.isDue(daily, at(2026,12,3,8,1), at(2026,12,3,11,0), tz))
    ok("daily catchup after off", BackupSchedule.isDue(daily, at(2026,12,2,22,1), at(2026,12,3,9,30), tz))
    val weekly = Schedule("WEEKLY", listOf(22 * 60), setOf(Calendar.FRIDAY), emptySet(), 0)
    ok("weekly due fri", BackupSchedule.isDue(weekly, at(2026,11,27,22,5), at(2026,12,4,22,10), tz))
    ok("weekly not due thu", !BackupSchedule.isDue(weekly, at(2026,11,27,22,5), at(2026,12,3,23,0), tz))
    val monthly = Schedule("MONTHLY", listOf(60), emptySet(), setOf(1, 15, 31), 0)
    ok("monthly due 15", BackupSchedule.isDue(monthly, at(2026,12,1,1,5), at(2026,12,15,1,2), tz))
    ok("monthly feb clamp", BackupSchedule.isDue(monthly, at(2026,2,15,1,5), at(2026,2,28,2,0), tz))
    val iv = Schedule("INTERVAL", emptyList(), emptySet(), emptySet(), 6)
    ok("interval", BackupSchedule.isDue(iv, at(2026,12,3,0,0), at(2026,12,3,6,1), tz) && !BackupSchedule.isDue(iv, at(2026,12,3,0,0), at(2026,12,3,5,0), tz))
    ok("manual never", !BackupSchedule.isDue(Schedule("MANUAL", emptyList(), emptySet(), emptySet(), 0), 0, at(2026,12,3,5,0), tz))

    val txt = "رمز الدخول Dia Net\nAb12Cd 7days\nxY9kLm  Qw3rTy,aB4cDe\nAb12CdXy9kLm\nAb12Cd 780764759 30GB"
    val pr = CardCodeParser.parse(txt)
    ok("parser codes", pr.codes == listOf("Ab12Cd", "xY9kLm", "Qw3rTy", "aB4cDe", "Xy9kLm"), pr.toString())
    ok("parser merged split", pr.splitMerged == 1 && pr.duplicatesInInput >= 2, pr.toString())
    ok("case preserved", "xY9kLm" in pr.codes && "xy9klm" !in pr.codes)
        }
}
