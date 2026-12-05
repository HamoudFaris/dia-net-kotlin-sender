package com.dianet.vouchers.data

/** عمليات الإدارة (باقات، تغذية، محافظ، عروض). كلها تُستدعى خارج الخيط الرئيسي. */
object Repo {
    private val db get() = AppGraph.db

    fun savePackage(p: PackageEntity): String? {
        if (p.name.isBlank()) return "اكتب اسم الباقة"
        if (p.kind == Kind.MAIN) {
            if (p.price <= 0) return "السعر يجب أن يكون أكبر من صفر"
            if (p.enabled && db.packages().countSamePrice(p.price, p.id) > 0) {
                return "توجد باقة مفعّلة أخرى بنفس السعر. المطابقة تتم بالسعر فلا يجوز تكراره."
            }
        }
        if (p.id == 0L) db.packages().insert(p) else db.packages().update(p)
        return null
    }

    fun deletePackage(id: Long): String? {
        val stock = db.cards().allCards().count { it.packageId == id }
        if (stock > 0) return "لا يمكن حذف باقة فيها كروت. احذف الكروت أولاً."
        val used = db.rules().all().any { r ->
            r.rewardPackageId == id || r.packageIdsCsv.split(',').mapNotNull { it.trim().toLongOrNull() }.contains(id)
        }
        if (used) return "الباقة مرتبطة بعرض. عدّل العرض أو احذفه أولاً."
        db.packages().delete(id)
        return null
    }

    fun findExisting(codes: List<String>): Set<String> {
        val out = HashSet<String>()
        codes.chunked(500).forEach { out.addAll(db.cards().existing(it)) }
        return out
    }

    /** يعتمد الكروت: الدفعة والكروت في عملية واحدة (إما تُحفظ كلها أو لا شيء). */
    fun feedCards(pkgId: Long, codes: List<String>, source: String, label: String): Pair<Int, Int> {
        val pkg = db.packages().get(pkgId) ?: return 0 to codes.size
        var inserted = 0
        db.tx {
            val batchId = db.batches().insert(BatchEntity(packageId = pkgId, source = source, count = 0, label = label))
            val now = System.currentTimeMillis()
            codes.chunked(500).forEach { chunk ->
                val res = db.cards().insertAll(chunk.map { CardEntity(packageId = pkgId, code = it, batchId = batchId, addedAt = now) })
                inserted += res.count { it != -1L }
            }
            if (inserted == 0) db.batches().delete(batchId) else db.batches().setCount(batchId, inserted)
        }
        Engine.checkLow(pkg)
        return inserted to (codes.size - inserted)
    }

    fun saveWallet(w: WalletEntity): String? {
        if (w.name.isBlank()) return "اكتب اسم المحفظة"
        if (w.allowSms && w.smsTag.isBlank() && w.allowApp && w.appPackage.isBlank()) return "حدد وسم الرسائل أو حزمة التطبيق"
        if (w.id == 0L) db.wallets().insert(w) else db.wallets().update(w)
        AppGraph.refreshWallets()
        return null
    }

    fun deleteWallet(w: WalletEntity) { db.wallets().delete(w); AppGraph.refreshWallets() }

    fun saveRule(r: RuleEntity): String? {
        if (r.name.isBlank()) return "اكتب اسم العرض"
        if (r.threshold < 1) return "عدد المشتريات يجب أن يكون 1 على الأقل"
        if (r.rewardPackageId == 0L) return "اختر باقة المكافأة"
        if (!r.allPackages && r.packageIdsCsv.isBlank()) return "اختر الباقات التي يُحتسب منها العرض"
        if (r.id == 0L) db.rules().insert(r) else db.rules().update(r)
        return null
    }

    fun deleteRule(id: Long) { db.tx { db.rules().delete(id); db.rules().deleteProgress(id) } }

    fun releaseReserved(id: Long) = db.cards().setStatus(id, CardStatus.AVAILABLE)
    fun confirmReservedUsed(id: Long) = db.cards().markUsed(id, System.currentTimeMillis(), "تأكيد يدوي")
}
