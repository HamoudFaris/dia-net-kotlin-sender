package com.dianet.vouchers.data

import com.dianet.vouchers.domain.DepositParser
import com.dianet.vouchers.domain.OfferEngine
import com.dianet.vouchers.domain.ParsedDeposit
import com.dianet.vouchers.domain.PhoneKind
import com.dianet.vouchers.domain.PhoneMatcher
import com.dianet.vouchers.domain.RuleDef
import com.dianet.vouchers.domain.RuleStep
import com.dianet.vouchers.system.ProcessWorker

data class DispenseResult(val ok: Boolean, val message: String, val code: String? = null)

/**
 * قلب النظام. كل شيء هنا يعمل داخل قفل واحد وخيط واحد، فلا يمكن أن يُصرف كرت مرتين.
 *
 * الضمانات:
 *  1) الكرت يُحجز (RESERVED) قبل الإرسال، ولا يُعتبر مستخدماً إلا بعد تأكيد الشبكة.
 *  2) فشل الإرسال يُرجع الكرت للمخزون. عدم وصول تأكيد يُبقيه محجوزاً للمراجعة اليدوية.
 *  3) الحدث يُوسم "قيد المعالجة" قبل التنفيذ، فإن انهار التطبيق لا يتكرر الإرسال بل يظهر في الأرشيف.
 */
object Engine {
    val lock = Any()
    private const val H24 = 24L * 3600_000
    private const val MIN10 = 10L * 60_000
    private const val WAIT_MS = 150_000L
    private const val SAME_SOURCE_MS = 120_000L

    private val db get() = AppGraph.db
    private val settings get() = AppGraph.settings.flow.value

    // ───────────────────────── الاستقبال ─────────────────────────

    fun enqueue(source: String, sender: String, body: String) {
        db.events().insert(InboundEvent(source = source, sender = sender, body = body))
        ProcessWorker.enqueue(AppGraph.appContext)
    }

    fun processPending() = synchronized(lock) {
        AppGraph.seedIfEmpty()
        recoverStuck()
        while (true) {
            val list = db.events().pending()
            if (list.isEmpty()) break
            for (ev in list) runOne(ev, expired = false)
        }
        // إشعارات التطبيق التي تنتظر الرسالة النصية (فيها الرقم كاملاً)
        val waiting = db.events().waiting()
        val now = System.currentTimeMillis()
        for (ev in waiting) runOne(ev, expired = now - ev.receivedAt >= WAIT_MS)
        if (db.events().waiting().isNotEmpty()) scheduleRecheck()
        db.events().purge(now - 7 * 86_400_000L)
    }

    private fun runOne(ev: InboundEvent, expired: Boolean) {
        db.events().setStatus(ev.id, 2)
        var next = 1
        try {
            next = handle(ev, expired)
        } catch (t: Throwable) {
            db.sales().insert(
                SaleEntity(
                    status = SaleStatus.FAILED, reason = Reason.INTERRUPTED, source = ev.source,
                    raw = ev.body, note = "خطأ غير متوقع: ${t.message}"
                )
            )
        }
        db.events().setStatus(ev.id, next)
    }

    private fun scheduleRecheck() {
        AppGraph.timer.schedule(
            Runnable { AppGraph.io.execute { try { processPending() } catch (_: Throwable) {} } },
            WAIT_MS + 5_000, java.util.concurrent.TimeUnit.MILLISECONDS
        )
        ProcessWorker.enqueueDelayed(AppGraph.appContext, 3)
    }

    private fun recoverStuck() {
        for (ev in db.events().stuck(Long.MAX_VALUE)) {
            db.sales().insert(
                SaleEntity(
                    status = SaleStatus.FAILED, reason = Reason.INTERRUPTED, source = ev.source, raw = ev.body,
                    note = "توقفت المعالجة قبل اكتمالها. راجع كروت 'المحجوزة' قبل إعادة الإرسال."
                )
            )
            db.events().setStatus(ev.id, 1)
        }
    }

    /** يرجع الحالة الجديدة للحدث: 1 انتهى، 3 ينتظر الرسالة النصية. */
    private fun handle(ev: InboundEvent, expired: Boolean): Int {
        val s = settings
        if (!s.monitoring) return 1
        val wallet = AppGraph.wallets().firstOrNull { walletMatches(it, ev) } ?: return 1
        val p = DepositParser.parse(ev.body, wallet.keywordList()) ?: return 1

        val now = System.currentTimeMillis()
        val key = if (p.balance != null) "${wallet.id}|${p.amount}|b${p.balance}" else "${wallet.id}|${p.amount}|i${p.idRaw}"
        val window = if (p.balance != null) H24 else MIN10

        // منع التكرار: نفس العملية تصل غالباً مرتين (رسالة + إشعار). نعتبرها مكررة فقط إذا
        // وصلت من قناتين مختلفتين، أو من نفس القناة خلال دقيقتين. أما تكرار نفس الرصيد
        // لاحقاً من نفس القناة فهو إيداع جديد حقيقي (مثلاً بعد سحب).
        if (isDuplicate(key, ev.source, now, window)) {
            db.sales().insert(
                SaleEntity(
                    status = SaleStatus.DUPLICATE, reason = Reason.DUPLICATE, walletName = wallet.name,
                    customerName = p.name, phone = p.phone ?: p.idRaw, amount = p.amount, source = ev.source,
                    raw = ev.body, balance = p.balance, resolved = true,
                    note = "نفس المبلغ والرصيد وصل من قناة أخرى وتمت معالجته، فلم يُرسل كرت ثانٍ"
                )
            )
            return 1
        }

        // إشعار التطبيق قد يصل مختصراً بلا رقم. ننتظر الرسالة النصية قبل أن نعتبره ناقصاً.
        val incomplete = p.kind == PhoneKind.NONE || p.kind == PhoneKind.PARTIAL || p.kind == PhoneKind.MASKED
        if (ev.source == "APP" && incomplete && !expired) return 3

        db.dedupe().put(DedupeEntity(key, now, ev.source))
        db.dedupe().purge(now - H24 * 3)

        val pkg = db.packages().mainByPrice(p.amount)
        if (pkg == null) {
            fail(ev, wallet, p, null, Reason.NO_PACKAGE, note = "لا توجد باقة مفعّلة بسعر ${p.amount}")
            return 1
        }
        when (p.kind) {
            PhoneKind.FULL -> dispense(
                pkg = pkg, phone = p.phone!!, name = p.name, walletName = wallet.name, source = ev.source,
                raw = ev.body, balance = p.balance, amount = p.amount, countOffers = true, relatedFailId = 0
            )
            PhoneKind.PARTIAL, PhoneKind.MASKED -> {
                val known = db.customers().all().map { it.phone to it.name }
                val sug = PhoneMatcher.suggest(p.idRaw, p.kind, p.name, known)
                val text = sug.joinToString("\n") { "${it.name.ifBlank { "بدون اسم" }} — ${it.phone} (تطابق ${it.matched}/9)" }
                fail(
                    ev, wallet, p, pkg,
                    if (p.kind == PhoneKind.PARTIAL) Reason.PARTIAL_PHONE else Reason.MASKED_PHONE,
                    suggestion = text
                )
            }
            PhoneKind.ALT_ID -> fail(ev, wallet, p, pkg, Reason.ALT_ID, note = "يلزم رد المبلغ عبر المحفظة")
            PhoneKind.NONE -> fail(ev, wallet, p, pkg, Reason.MISSING_DATA)
        }
        return 1
    }

    private fun isDuplicate(key: String, src: String, now: Long, window: Long): Boolean {
        val prev = db.dedupe().get(key) ?: return false
        val age = now - prev.ts
        return if (prev.src != src) age < window else age < SAME_SOURCE_MS
    }

    private fun walletMatches(w: WalletEntity, ev: InboundEvent): Boolean =
        if (ev.source == "SMS") w.matchesSms(ev.sender) else w.matchesApp(ev.sender)

    // ───────────────────────── الصرف ─────────────────────────

    private class Reward(val step: RuleStep, val pkg: PackageEntity, val card: CardEntity)

    private fun reserveOne(pkgId: Long): CardEntity? = db.runInTransaction<CardEntity?> {
        val c = db.cards().firstAvailable(pkgId)
        if (c != null) db.cards().setStatus(c.id, CardStatus.RESERVED)
        c
    }

    private fun toDef(r: RuleEntity) = RuleDef(
        r.id, r.name, r.allPackages,
        r.packageIdsCsv.split(',').mapNotNull { it.trim().toLongOrNull() }.toSet(),
        r.threshold, r.rewardPackageId, r.enabled, r.showInSms
    )

    fun sendManual(pkgId: Long, phoneInput: String, name: String, countOffers: Boolean, relatedFailId: Long): DispenseResult =
        synchronized(lock) {
            val phone = DepositParser.normalizePhoneRun(com.dianet.vouchers.domain.ArabicText.digitsToAscii(phoneInput).filter { it.isDigit() })
            if (phone.length != 9) return DispenseResult(false, "رقم الهاتف يجب أن يكون 9 أرقام")
            val pkg = db.packages().get(pkgId) ?: return DispenseResult(false, "الباقة غير موجودة")
            dispense(pkg, phone, name, "يدوي", "MANUAL", "", null, pkg.price, countOffers, relatedFailId)
        }

    private fun dispense(
        pkg: PackageEntity, phone: String, name: String, walletName: String, source: String, raw: String,
        balance: Int?, amount: Int, countOffers: Boolean, relatedFailId: Long
    ): DispenseResult {
        val s = settings
        val ctx = AppGraph.appContext
        val card = reserveOne(pkg.id)
        if (card == null) {
            recordSimple(Reason.NO_STOCK, walletName, name, phone, pkg, amount, source, raw, balance, "نفد مخزون ${pkg.name}")
            checkLow(pkg)
            return DispenseResult(false, "نفد مخزون ${pkg.name}")
        }

        val rules = if (countOffers) db.rules().enabled().map { toDef(it) } else emptyList()
        val progress = db.rules().progressOf(phone).associate { it.ruleId to it.progress }
        val steps = OfferEngine.apply(rules, pkg.id, progress)

        val rewards = ArrayList<Reward>()
        val missing = ArrayList<RuleStep>()
        for (st in steps) repeat(st.rewardsEarned) {
            val rp = db.packages().get(st.rule.rewardPackageId)
            val rc = if (rp != null) reserveOne(rp.id) else null
            if (rp != null && rc != null) rewards.add(Reward(st, rp, rc)) else missing.add(st)
        }

        val text = buildMessage(s, card, steps, rewards)
        fun releaseAll() {
            db.cards().setStatus(card.id, CardStatus.AVAILABLE)
            rewards.forEach { db.cards().setStatus(it.card.id, CardStatus.AVAILABLE) }
        }

        when (SmsSender.send(ctx, phone, text, s.simSubId)) {
            SendResult.FAILED -> {
                releaseAll()
                recordSimple(Reason.SMS_FAILED, walletName, name, phone, pkg, amount, source, raw, balance, "فشل إرسال الرسالة، أُعيد الكرت للمخزون")
                return DispenseResult(false, "فشل إرسال الرسالة. أُعيد الكرت للمخزون.")
            }
            SendResult.UNKNOWN -> {
                recordSimple(Reason.SEND_UNKNOWN, walletName, name, phone, pkg, amount, source, raw, balance,
                    "لم يصل تأكيد الإرسال. الكرت ${card.code} بقي محجوزاً، تحقق من الرسائل المرسلة ثم حرّره أو اعتمده")
                return DispenseResult(false, "لم يصل تأكيد الإرسال. الكرت محجوز للمراجعة.")
            }
            SendResult.OK -> Unit
        }

        val now = System.currentTimeMillis()
        db.tx {
            db.cards().markUsed(card.id, now, phone)
            rewards.forEach { db.cards().markUsed(it.card.id, now, phone) }
            val existing = db.customers().get(phone)
            val finalName = name.ifBlank { existing?.name ?: "" }
            db.customers().upsert(CustomerEntity(phone, finalName, existing?.firstSeen ?: now, now))
            if (countOffers) {
                val earned = db.rules().progressOf(phone).associate { it.ruleId to it.rewardsEarned }
                steps.forEach { st ->
                    db.rules().putProgress(
                        ProgressEntity(st.rule.id, phone, st.newProgress, (earned[st.rule.id] ?: 0) + st.rewardsEarned)
                    )
                }
            }
            db.sales().insert(
                SaleEntity(
                    timestamp = now, walletName = walletName, customerName = finalName, phone = phone,
                    packageId = pkg.id, packageName = pkg.name, amount = amount, cardCode = card.code,
                    source = source, raw = raw, balance = balance
                )
            )
            rewards.forEach {
                db.sales().insert(
                    SaleEntity(
                        timestamp = now, walletName = walletName, customerName = finalName, phone = phone,
                        packageId = it.pkg.id, packageName = "${it.pkg.name} (هدية)", amount = 0,
                        cardCode = it.card.code, source = source, isReward = true, note = "عرض: ${it.step.rule.name}"
                    )
                )
            }
            if (relatedFailId > 0) db.sales().resolveWithNote(relatedFailId, " | أُرسل كرت يدوياً إلى $phone")
        }

        missing.forEach {
            recordSimple(
                Reason.REWARD_NO_STOCK, walletName, name, phone, pkg, 0, source, raw, balance,
                "استحق العميل هدية من عرض '${it.rule.name}' لكن مخزون الهدية غير متاح. أرسلها يدوياً عند التغذية."
            )
        }
        checkLow(pkg)
        rewards.map { it.pkg }.distinctBy { it.id }.forEach { checkLow(it) }
        return DispenseResult(true, "تم إرسال الكرت إلى $phone", card.code)
    }

    private fun buildMessage(s: SettingsData, card: CardEntity, steps: List<RuleStep>, rewards: List<Reward>): String {
        val sb = StringBuilder()
        if (s.msgPrefix.isNotBlank()) sb.append(s.msgPrefix.trim()).append('\n')
        sb.append("كرتك: ").append(card.code)
        rewards.forEach { sb.append("\nهدية (").append(it.step.rule.name).append("): ").append(it.card.code) }
        steps.filter { it.rule.showInSms }.forEach {
            if (it.rewardsEarned > 0) sb.append("\nمبروك! أكملت عرض ").append(it.rule.name)
            else sb.append("\nنقاطك (").append(it.rule.name).append("): ").append(it.newProgress).append('/').append(it.rule.threshold)
        }
        if (s.msgSuffix.isNotBlank()) sb.append('\n').append(s.msgSuffix.trim())
        return sb.toString()
    }

    // ───────────────────────── الفشل والتنبيهات ─────────────────────────

    private fun fail(
        ev: InboundEvent, wallet: WalletEntity, p: ParsedDeposit, pkg: PackageEntity?,
        reason: String, suggestion: String = "", note: String = ""
    ) {
        db.sales().insert(
            SaleEntity(
                status = SaleStatus.FAILED, reason = reason, walletName = wallet.name, customerName = p.name,
                phone = p.phone ?: p.idRaw, packageId = pkg?.id ?: 0, packageName = pkg?.name ?: "",
                amount = p.amount, source = ev.source, raw = ev.body, balance = p.balance,
                note = note, suggestion = suggestion
            )
        )
        val label = Reason.label(reason)
        // الإيداعات التي لا تطابق باقة غالباً ليست مبيعات (مثل تغذية رصيدك الخاص)، فلا نزعجك بها إلا إن فعّلت ذلك
        if (reason == Reason.NO_PACKAGE && !settings.notifyUnmatched) return
        Notifier.alert("عملية غير مكتملة: $label", "${wallet.name} • ${p.amount} • ${p.name.ifBlank { p.idRaw }}")
        if (settings.notifyFail) {
            val m1 = StringBuilder("عملية غير مكتملة\nالمحفظة: ${wallet.name}\nالمبلغ: ${p.amount}\nالسبب: $label\n")
            m1.append("المرسل: ${p.name.ifBlank { "غير معروف" }} / ${p.idRaw.ifBlank { "بلا رقم" }}\n")
            if (note.isNotBlank()) m1.append(note)
            adminSms(m1.toString().trim())
            if (reason == Reason.PARTIAL_PHONE || reason == Reason.MASKED_PHONE) {
                adminSms(
                    if (suggestion.isNotBlank()) "احتمال أن يكون العميل:\n$suggestion\nتأكد من الاسم ثم أرسل الكرت يدوياً."
                    else "لا يوجد عميل سابق مطابق للرقم ${p.idRaw}. بانتظار تواصل العميل."
                )
            }
        }
    }

    private fun recordSimple(
        reason: String, wallet: String, name: String, phone: String, pkg: PackageEntity?, amount: Int,
        source: String, raw: String, balance: Int?, note: String
    ) {
        db.sales().insert(
            SaleEntity(
                status = SaleStatus.FAILED, reason = reason, walletName = wallet, customerName = name, phone = phone,
                packageId = pkg?.id ?: 0, packageName = pkg?.name ?: "", amount = amount, source = source,
                raw = raw, balance = balance, note = note
            )
        )
        Notifier.alert("عملية غير مكتملة: ${Reason.label(reason)}", note)
        if (settings.notifyFail) {
            adminSms("عملية غير مكتملة\nالسبب: ${Reason.label(reason)}\nالمبلغ: $amount\nالعميل: ${name.ifBlank { phone }}\n$note")
        }
    }

    /** تنبيه الإدارة مرة واحدة عند عبور الحد، ثم مرة أخرى كلما نزل المخزون أكثر، دون إزعاج. */
    fun checkLow(pkg: PackageEntity) {
        val s = settings
        val fresh = db.packages().get(pkg.id) ?: return
        val remaining = db.cards().availableCount(pkg.id)
        if (remaining > s.lowStock) {
            if (fresh.lastAlertLevel != Int.MAX_VALUE) db.packages().setAlertLevel(pkg.id, Int.MAX_VALUE)
            return
        }
        if (remaining < fresh.lastAlertLevel) {
            db.packages().setAlertLevel(pkg.id, remaining)
            val msg = "تنبيه نقص مخزون\nالباقة: ${pkg.name}\nالمتبقي: $remaining كرت\nحد التنبيه: ${s.lowStock}"
            Notifier.alert("نقص مخزون: ${pkg.name}", "المتبقي $remaining")
            if (s.notifyLow) adminSms(msg)
        }
    }

    private fun adminSms(text: String) {
        val s = settings
        if (s.adminPhone.isBlank()) return
        SmsSender.send(AppGraph.appContext, s.adminPhone.trim(), text, s.simSubId)
    }
}
