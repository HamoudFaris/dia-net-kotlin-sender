@file:OptIn(ExperimentalMaterial3Api::class)

package com.dianet.vouchers.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dianet.vouchers.data.Kind

@Composable
fun HomeScreen(vm: AppViewModel, go: (Route) -> Unit) {
    val ctx = LocalContext.current
    val stock by vm.stock.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val failures by vm.openFailures.collectAsStateWithLifecycle()
    val reserved by vm.reservedCount.collectAsStateWithLifecycle()
    val todayN by vm.todayCount.collectAsStateWithLifecycle()
    val todayS by vm.todaySum.collectAsStateWithLifecycle()
    val monthN by vm.monthCount.collectAsStateWithLifecycle()
    val monthS by vm.monthSum.collectAsStateWithLifecycle()

    var health by remember { mutableStateOf(Health.check(ctx)) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val ob = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) health = Health.check(ctx) }
        owner.lifecycle.addObserver(ob)
        onDispose { owner.lifecycle.removeObserver(ob) }
    }
    val problems = health.filter { !it.ok && !(it.title == "خدمة التشغيل الدائم" && !settings.keepAlive) }

    val available = stock.sumOf { it.available }
    val used = stock.sumOf { it.used }
    val low = stock.filter { it.pkg.enabled && it.available <= settings.lowStock }

    val banner = buildList {
        if (low.isNotEmpty()) add(BannerItem(Icons.Rounded.Warning, "نقص مخزون في ${low.size} فئة", low.joinToString("، ") { "${it.pkg.name} (${it.available})" }, WarnColor))
        if (failures > 0) add(BannerItem(Icons.Rounded.Error, "$failures عملية غير مكتملة", "تحتاج مراجعة في الأرشيف", BadColor))
        if (reserved > 0) add(BannerItem(Icons.Rounded.Info, "$reserved كرت محجوز", "راجعها في إدارة المخزون", WarnColor))
        if (problems.isNotEmpty()) add(BannerItem(Icons.Rounded.BatteryAlert, "المراقبة غير مكتملة", problems.joinToString("، ") { it.title }, BadColor))
        add(BannerItem(Icons.Rounded.TrendingUp, "مبيعات اليوم: ${fmtNum(todayS)}", "$todayN عملية بيع", OkColor))
        add(BannerItem(Icons.Rounded.Inventory2, "المتاح في المخزون: ${fmtNum(available)}", "في ${stock.count { it.pkg.enabled }} باقة", InfoColor))
        add(BannerItem(Icons.Rounded.CalendarMonth, "مبيعات الشهر: ${fmtNum(monthS)}", "$monthN عملية بيع", InfoColor))
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            DynamicBanner(banner) { i ->
                val t = banner.getOrNull(i)?.title ?: ""
                when {
                    t.contains("نقص") -> go(Route.STOCK)
                    t.contains("غير مكتملة") -> go(Route.ARCHIVE)
                    t.contains("محجوز") -> go(Route.STOCK)
                    t.contains("المراقبة") -> go(Route.SETTINGS)
                    else -> go(Route.SALES)
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(Modifier.weight(1f), Icons.Rounded.Inventory2, "المتاح", fmtNum(available), InfoColor)
                    StatTile(Modifier.weight(1f), Icons.Rounded.ShoppingCart, "المستخدم", fmtNum(used), OkColor)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(Modifier.weight(1f), Icons.Rounded.Today, "مبيعات اليوم", "${fmtNum(todayS)}", OkColor)
                    StatTile(Modifier.weight(1f), Icons.Rounded.Error, "غير مكتملة", "$failures", if (failures > 0) BadColor else InfoColor)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(Modifier.weight(1f), Icons.Rounded.Warning, "فئات ناقصة", "${low.size}", if (low.isNotEmpty()) WarnColor else InfoColor)
                    StatTile(Modifier.weight(1f), Icons.Rounded.CalendarMonth, "مبيعات الشهر", fmtNum(monthS), InfoColor)
                }
            }
        }
        if (problems.isNotEmpty()) item { HealthCard(problems) }
        item { Text("المخزون حسب الباقة", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium) }
        if (stock.isEmpty()) item { EmptyState("لا توجد باقات بعد. أنشئ أول باقة من (المزيد ← باقات الكروت).") }
        items(stock, key = { it.pkg.id }) { s ->
            val isLow = s.available <= settings.lowStock
            val color = if (isLow) BadColor else OkColor
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.pkg.name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (s.pkg.kind == Kind.OFFER) { Pill("عروض", InfoColor); Spacer(Modifier.width(6.dp)) }
                    else { Pill("${fmtNum(s.pkg.price)}", InfoColor); Spacer(Modifier.width(6.dp)) }
                    Pill("${s.available} متاح", color)
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (s.available / maxOf(20f, settings.lowStock * 4f)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(), color = color
                )
                Spacer(Modifier.height(4.dp))
                Text("مستخدم ${s.used}" + if (s.reserved > 0) " • محجوز ${s.reserved}" else "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun HealthCard(items: List<HealthItem>) {
    val ctx = LocalContext.current
    AppCard {
        Text("لتعمل المراقبة 24 ساعة", fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        items.forEach { h ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Error, null, tint = BadColor, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(h.title, fontWeight = FontWeight.Medium)
                    Text(h.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                h.fix?.let { i ->
                    FilledTonalButton(onClick = { try { ctx.startActivity(i) } catch (_: Throwable) { toast(ctx, "تعذر فتح الإعدادات") } }) { Text("تفعيل") }
                }
            }
        }
    }
}
