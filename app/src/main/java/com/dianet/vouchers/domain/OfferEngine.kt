package com.dianet.vouchers.domain

data class RuleDef(
    val id: Long,
    val name: String,
    val allPackages: Boolean,
    val packageIds: Set<Long>,
    val threshold: Int,
    val rewardPackageId: Long,
    val enabled: Boolean,
    val showInSms: Boolean
)

data class RuleStep(val rule: RuleDef, val newProgress: Int, val rewardsEarned: Int)

/**
 * كل قاعدة عرض لها عدّاد مستقل لكل عميل.
 * القاعدة تُحتسب إذا كانت تشمل كل الباقات أو تشمل باقة الشراء الحالية.
 * عند بلوغ الحد يُمنح كرت مكافأة ويُنقَص العدّاد بمقدار الحد (فيستمر العرض تلقائياً).
 */
object OfferEngine {
    fun apply(rules: List<RuleDef>, packageId: Long, progress: Map<Long, Int>): List<RuleStep> =
        rules.filter { it.enabled && it.threshold > 0 && (it.allPackages || packageId in it.packageIds) }
            .map { r ->
                var p = (progress[r.id] ?: 0) + 1
                var earned = 0
                while (p >= r.threshold) { p -= r.threshold; earned++ }
                RuleStep(r, p, earned)
            }
}
