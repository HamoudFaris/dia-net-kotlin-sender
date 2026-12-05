@file:OptIn(ExperimentalMaterial3Api::class)

package com.dianet.vouchers.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dianet.vouchers.data.Reason
import com.dianet.vouchers.data.SaleEntity
import com.dianet.vouchers.data.SaleStatus
import com.dianet.vouchers.system.PdfExporter

private val reasonChips = listOf(
    "" to "الكل", Reason.ALT_ID to "رقم بديل", Reason.PARTIAL_PHONE to "رقم ناقص", Reason.MASKED_PHONE to "رقم مُقنَّع",
    Reason.MISSING_DATA to "بيانات ناقصة", Reason.NO_PACKAGE to "مبلغ لا يطابق", Reason.NO_STOCK to "نفد المخزون",
    Reason.SMS_FAILED to "فشل الإرسال", Reason.SEND_UNKNOWN to "إرسال غير مؤكد",
    Reason.REWARD_NO_STOCK to "نفد مخزون الهدية", Reason.INTERRUPTED to "معالجة متوقفة"
)

@Composable
fun ArchiveScreen(vm: AppViewModel) {
    val f by vm.archiveFilter.collectAsStateWithLifecycle()
    val list by vm.archive.collectAsStateWithLifecycle()
    val export = LocalExporter.current
    var sendFor by remember { mutableStateOf<SaleEntity?>(null) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("أرشيف الرسائل والكروت", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = {
                    val snap = list
                    export("archive.pdf") { out ->
                        PdfExporter.write(
                            out, "أرشيف العمليات", "عدد السجلات: ${snap.size} • ${fmtTime(System.currentTimeMillis())}",
                            listOf("الوقت", "الاسم", "الرقم", "الباقة", "الكرت / السبب", "المبلغ"),
                            snap.map { listOf(fmtTime(it.timestamp), it.customerName, it.phone, it.packageName,
                                if (it.status == SaleStatus.COMPLETED) it.cardCode else Reason.label(it.reason), it.amount.toString()) },
                            listOf(2.2f, 2f, 1.8f, 1.6f, 2.2f, 1f)
                        )
                    }
                }) { Icon(Icons.Rounded.PictureAsPdf, "تصدير PDF") }
            }
        }
        item {
            TabRow(selectedTabIndex = f.status.coerceIn(0, 2)) {
                listOf(SaleStatus.COMPLETED to "المكتملة", SaleStatus.FAILED to "غير المكتملة", SaleStatus.DUPLICATE to "المكررة").forEach { (s, l) ->
                    Tab(selected = f.status == s, onClick = { vm.setArchive(f.copy(status = s, reason = "")) }, text = { Text(l) })
                }
            }
        }
        item { SearchBox(f.q, { vm.setArchive(f.copy(q = it)) }, "بحث بالاسم أو الرقم أو الكرت") }
        if (f.status == SaleStatus.FAILED) {
            item { Chips(reasonChips, f.reason) { vm.setArchive(f.copy(reason = it)) } }
            item { LabeledSwitch("غير المعالَجة فقط", f.onlyOpen, { vm.setArchive(f.copy(onlyOpen = it)) }) }
        }
        if (list.isEmpty()) item { EmptyState("لا توجد سجلات") }
        items(list, key = { it.id }) { s ->
            when (s.status) {
                SaleStatus.COMPLETED -> CompletedRow(s)
                SaleStatus.FAILED -> FailedRow(s, onResolve = { vm.resolve(s.id, !s.resolved) }, onSend = { sendFor = s })
                else -> AppCard {
                    Text("${fmtTime(s.timestamp)} • ${s.walletName}", style = MaterialTheme.typography.bodySmall)
                    Text("${s.amount} من ${s.customerName.ifBlank { s.phone }} — تم تجاهلها لأنها مكررة", fontWeight = FontWeight.Medium)
                }
            }
        }
    }

    sendFor?.let { s ->
        val suggested = Regex("\\d{9}").find(s.suggestion)?.value ?: s.phone.filter { it.isDigit() }.takeIf { it.length == 9 } ?: ""
        var phone by remember(s) { mutableStateOf(suggested) }
        var name by remember(s) { mutableStateOf(s.customerName) }
        var busy by remember(s) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!busy) sendFor = null },
            title = { Text("إرسال كرت ${s.packageName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (s.packageId == 0L) Text("لا توجد باقة مرتبطة بهذه العملية. استخدم الإرسال اليدوي.", color = BadColor)
                    OutlinedTextField(phone, { phone = it.filter { c -> c.isDigit() } }, label = { Text("رقم العميل (9 أرقام)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                    OutlinedTextField(name, { name = it }, label = { Text("الاسم") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(enabled = !busy && s.packageId != 0L && phone.length == 9, onClick = {
                    busy = true
                    vm.sendManual(s.packageId, phone, name, true, s.id) { ok -> busy = false; if (ok) sendFor = null }
                }) { Text(if (busy) "جارٍ الإرسال..." else "إرسال") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { sendFor = null }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun CompletedRow(s: SaleEntity) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s.customerName.ifBlank { "بدون اسم" }, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (s.isReward) { Pill("هدية", OkColor); Spacer(Modifier.width(6.dp)) }
            Pill(s.packageName, InfoColor)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("الرقم: ", style = MaterialTheme.typography.bodySmall); CopyText(s.phone)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("الكرت: ", style = MaterialTheme.typography.bodySmall); CopyText(s.cardCode, bold = true)
        }
        Text(
            "${fmtTime(s.timestamp)} • ${s.walletName.ifBlank { "—" }} • ${when (s.source) { "SMS" -> "رسالة"; "APP" -> "إشعار"; "MANUAL" -> "يدوي"; else -> s.source }}" +
                if (s.amount > 0) " • ${fmtNum(s.amount)}" else "",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun FailedRow(s: SaleEntity, onResolve: () -> Unit, onSend: () -> Unit) {
    val color = when (s.reason) { Reason.ALT_ID -> WarnColor; Reason.PARTIAL_PHONE, Reason.MASKED_PHONE -> InfoColor; else -> BadColor }
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Pill(Reason.label(s.reason), color)
            Spacer(Modifier.width(8.dp))
            if (s.resolved) Pill("تمت المعالجة", OkColor)
            Spacer(Modifier.weight(1f))
            Text("${fmtNum(s.amount)} • ${s.walletName}", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(6.dp))
        Text("المرسل: ${s.customerName.ifBlank { "غير معروف" }}  /  ${s.phone.ifBlank { "بلا رقم" }}")
        if (s.packageName.isNotBlank()) Text("الباقة: ${s.packageName}", style = MaterialTheme.typography.bodySmall)
        if (s.note.isNotBlank()) Text(s.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (s.suggestion.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text("عملاء محتملون:", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
            Text(s.suggestion, style = MaterialTheme.typography.bodySmall)
        }
        if (s.reason == Reason.ALT_ID) Text("الإجراء: رد المبلغ لصاحب الرقم البديل عبر المحفظة.", color = WarnColor, style = MaterialTheme.typography.bodySmall)
        Text(fmtTime(s.timestamp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (s.packageId != 0L && s.reason != Reason.ALT_ID && s.reason != Reason.DUPLICATE) {
                FilledTonalButton(onClick = onSend, enabled = !s.resolved) {
                    Icon(Icons.AutoMirrored.Rounded.Send, null); Spacer(Modifier.width(4.dp)); Text("إرسال كرت")
                }
            }
            OutlinedButton(onClick = onResolve) {
                Icon(Icons.Rounded.CheckCircle, null); Spacer(Modifier.width(4.dp)); Text(if (s.resolved) "إعادة فتح" else "تمت المعالجة")
            }
        }
    }
}
