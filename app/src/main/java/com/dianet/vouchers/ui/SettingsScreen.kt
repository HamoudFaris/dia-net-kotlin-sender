@file:OptIn(ExperimentalMaterial3Api::class)

package com.dianet.vouchers.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.SubscriptionManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dianet.vouchers.system.MonitorService

@SuppressLint("MissingPermission")
private fun simOptions(ctx: Context): List<Pair<Int, String>> {
    if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return emptyList()
    return try {
        val sm = ctx.getSystemService(SubscriptionManager::class.java)
        sm?.activeSubscriptionInfoList?.mapIndexed { i, info -> info.subscriptionId to "SIM ${i + 1}: ${info.displayName}" } ?: emptyList()
    } catch (_: Throwable) { emptyList() }
}

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val s by vm.settings.collectAsStateWithLifecycle()
    var health by remember { mutableStateOf(Health.check(ctx)) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val ob = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) health = Health.check(ctx) }
        owner.lifecycle.addObserver(ob)
        onDispose { owner.lifecycle.removeObserver(ob) }
    }
    val sims = remember(health) { simOptions(ctx) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            AppCard {
                Text("المراقبة والأذونات", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                LabeledSwitch("تفعيل مراقبة الإشعارات والرسائل", s.monitoring, { v ->
                    vm.updateSettings { it.copy(monitoring = v) }
                    if (!v) MonitorService.stop(ctx) else MonitorService.startIfEnabled(ctx)
                })
                LabeledSwitch("التشغيل الدائم 24 ساعة", s.keepAlive, { v ->
                    vm.updateSettings { it.copy(keepAlive = v) }
                    if (v) MonitorService.startIfEnabled(ctx) else MonitorService.stop(ctx)
                }, "يُظهر إشعاراً ثابتاً صغيراً ويمنع النظام من إيقاف التطبيق")
                Spacer(Modifier.height(6.dp))
                health.forEach { h ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (h.ok) Icons.Rounded.CheckCircle else Icons.Rounded.Error, null, tint = if (h.ok) OkColor else BadColor, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(h.title, fontWeight = FontWeight.Medium)
                            if (!h.ok) Text(h.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val fix = h.fix
                        if (!h.ok && fix != null) FilledTonalButton(onClick = { try { ctx.startActivity(fix) } catch (_: Throwable) { toast(ctx, "تعذر فتح الإعدادات") } }) { Text("تفعيل") }
                    }
                }
            }
        }
        item {
            AppCard {
                Text("الإدارة والتنبيهات", fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    s.adminPhone, { v -> vm.updateSettings { it.copy(adminPhone = v.filter { c -> c.isDigit() || c == '+' }) } },
                    label = { Text("رقم الإدارة (تصله التنبيهات برسالة)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                )
                OutlinedTextField(
                    s.lowStock.toString(), { v -> vm.updateSettings { it.copy(lowStock = v.filter { c -> c.isDigit() }.toIntOrNull()?.coerceIn(0, 100000) ?: 0) } },
                    label = { Text("حد انخفاض المخزون (ينبّه الإدارة عند الوصول إليه)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                LabeledSwitch("إرسال تنبيه نقص المخزون", s.notifyLow, { v -> vm.updateSettings { it.copy(notifyLow = v) } }, "مرة واحدة عند عبور الحد ثم كلما نزل أكثر، بلا تكرار مزعج")
                LabeledSwitch("تنبيه الإيداعات غير المطابقة لأي باقة", s.notifyUnmatched, { v -> vm.updateSettings { it.copy(notifyUnmatched = v) } }, "مثل تغذية رصيدك. تظهر في الأرشيف دائماً، وهذا يرسل لك تنبيهاً أيضاً")
                LabeledSwitch("إرسال العمليات غير المكتملة", s.notifyFail, { v -> vm.updateSettings { it.copy(notifyFail = v) } }, "مع التفاصيل، والرقم البديل، والعملاء المحتملين للرقم الناقص")
            }
        }
        item {
            AppCard {
                Text("الإرسال", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Picker("الشريحة", listOf(-1 to "الافتراضية") + sims, s.simSubId, { v -> vm.updateSettings { it.copy(simSubId = v) } })
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    s.msgPrefix, { v -> vm.updateSettings { it.copy(msgPrefix = v) } }, label = { Text("بداية الرسالة (اختياري)") },
                    modifier = Modifier.fillMaxWidth(), minLines = 1, maxLines = 3
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    s.msgSuffix, { v -> vm.updateSettings { it.copy(msgSuffix = v) } }, label = { Text("نهاية الرسالة (اختياري)") },
                    modifier = Modifier.fillMaxWidth(), minLines = 1, maxLines = 3
                )
                Text("تصل الرسالة هكذا: [البداية] كرتك: XXXX ، نقاطك (العرض): 3/10 ، [النهاية]", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            AppCard {
                Text("المظهر", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Chips(listOf(0 to "تلقائي (ليل/نهار)", 1 to "نهاري", 2 to "ليلي", 3 to "حسب النظام"), s.themeMode) { m -> vm.updateSettings { it.copy(themeMode = m) } }
                Text("الوضع التلقائي: نهاري من 6 صباحاً حتى 6 مساءً. زر الشمس/القمر في الأعلى يبدّل فوراً.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
