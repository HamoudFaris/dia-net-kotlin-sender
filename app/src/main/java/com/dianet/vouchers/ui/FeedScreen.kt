@file:OptIn(ExperimentalMaterial3Api::class)

package com.dianet.vouchers.ui

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dianet.vouchers.data.CardEntity
import com.dianet.vouchers.data.CardStatus
import com.dianet.vouchers.data.Kind

@Composable
fun FeedScreen(vm: AppViewModel, openStock: () -> Unit) {
    val ctx = LocalContext.current
    val stock by vm.stock.collectAsStateWithLifecycle()
    val f by vm.feed.collectAsStateWithLifecycle()
    val last20 by vm.last20.collectAsStateWithLifecycle()
    val sel = stock.firstOrNull { it.pkg.id == f.pkgId }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            var name = "ملف PDF"
            ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (i >= 0 && c.moveToFirst()) name = c.getString(i) ?: name
            }
            vm.feedPickPdf(uri, name)
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("تغذية كروت الباقات", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
        item {
            Picker(
                "الباقة", stock.map { it.pkg.id to (it.pkg.name + if (it.pkg.kind == Kind.OFFER) " (عروض)" else " — ${it.pkg.price}") },
                f.pkgId.takeIf { it != 0L }, { vm.feedSelect(it) }
            )
        }
        if (sel != null) {
            item {
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("المتاح حالياً: ${sel.available} كرت", fontWeight = FontWeight.Bold)
                            Text("مستخدم ${sel.used}" + if (sel.reserved > 0) " • محجوز ${sel.reserved}" else "", style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedButton(onClick = { vm.setCardFilter(CardFilter(pkg = sel.pkg.id)); openStock() }) { Text("إدارة المخزون") }
                    }
                }
            }
            item { Chips(listOf(0 to "لصق نص (كل سطر كرت)", 1 to "ملف PDF"), f.mode) { vm.feedMode(it) } }

            if (f.mode == 0) {
                item {
                    OutlinedTextField(
                        f.rawText, { vm.feedText(it) }, modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
                        label = { Text("الصق الأكواد هنا") }
                    )
                }
                item { Button(onClick = { vm.feedParseText() }, enabled = f.rawText.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("تحليل الأكواد") } }
            } else {
                item {
                    AppCard {
                        Button(onClick = { picker.launch(arrayOf("application/pdf")) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.PictureAsPdf, null); Spacer(Modifier.width(8.dp)); Text("اختيار ملف PDF")
                        }
                        if (f.pdfName.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text("${f.pdfName}  •  ${f.pdfPages} صفحة", style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(6.dp))
                            OutlinedButton(onClick = { vm.feedToggleSorted() }) {
                                Icon(Icons.Rounded.Refresh, null); Spacer(Modifier.width(6.dp))
                                Text(if (f.sortedRead) "طريقة القراءة: بالموضع (بدّل)" else "طريقة القراءة: الترتيب الأصلي (بدّل)")
                            }
                        }
                    }
                }
            }
            item {
                OutlinedTextField(
                    f.forcedLength, { vm.feedForcedLength(it) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    label = { Text("طول الكود (اختياري، لفصل الأكواد الملتصقة)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    trailingIcon = { TextButton(onClick = { vm.feedReparse() }) { Text("إعادة التحليل") } }
                )
            }
            if (f.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (f.info.isNotBlank()) item { Text(f.info, color = WarnColor, fontWeight = FontWeight.Medium) }

            f.result?.let { r ->
                val fresh = r.codes.count { it !in f.existing }
                val expected = f.expected.toIntOrNull()
                item {
                    AppCard {
                        Text("نتيجة القراءة", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        StatRow("الأكواد المستخرجة (بدون تكرار)", "${r.codes.size}")
                        StatRow("جديدة (ستُضاف)", "$fresh", OkColor)
                        StatRow("موجودة مسبقاً في المخزون", "${f.existing.size}", if (f.existing.isNotEmpty()) WarnColor else null)
                        StatRow("مكررة داخل الملف", "${r.duplicatesInInput}")
                        if (r.splitMerged > 0) StatRow("أكواد ملتصقة تم فصلها", "${r.splitMerged}", InfoColor)
                        r.dominantLength?.let { StatRow("طول الكود المكتشف", "$it") }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            f.expected, { vm.feedExpected(it) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                            label = { Text("عدد الكروت الذي تعرفه في الملف") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        if (expected != null) {
                            val total = r.codes.size
                            val ok = expected == total
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (ok) "العدد مطابق ✓" else "غير مطابق: المستخرج $total مقابل $expected (الفرق ${total - expected}). جرّب تبديل طريقة القراءة أو حدد طول الكود.",
                                color = if (ok) OkColor else BadColor, fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                item {
                    Text("عينة: آخر 20 كوداً مستخرجاً", fontWeight = FontWeight.Bold)
                }
                items(r.codes.takeLast(20).reversed()) { c ->
                    AppCard { Row(verticalAlignment = Alignment.CenterVertically) {
                        CopyText(c, Modifier.weight(1f))
                        if (c in f.existing) Pill("موجود", WarnColor)
                    } }
                }
                item {
                    Button(onClick = { vm.feedApprove() }, enabled = fresh > 0, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        Icon(Icons.Rounded.CheckCircle, null); Spacer(Modifier.width(8.dp)); Text("اعتماد $fresh كرتاً وإضافتها للمخزون")
                    }
                }
            }

            item { HorizontalDivider() }
            item { Text("آخر 20 كرتاً متاحاً في المخزن", fontWeight = FontWeight.Bold) }
            if (last20.isEmpty()) item { EmptyState("لا توجد كروت متاحة") }
            items(last20, key = { it.id }) { c -> AppCard { CopyText(c.code) } }
        } else {
            item { EmptyState("اختر الباقة التي تريد تغذيتها") }
        }
    }
}

@Composable
private fun StatRow(label: String, value: String, color: androidx.compose.ui.graphics.Color? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, fontWeight = FontWeight.Bold, color = color ?: MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun StockScreen(vm: AppViewModel) {
    val stock by vm.stock.collectAsStateWithLifecycle()
    val filter by vm.cardFilter.collectAsStateWithLifecycle()
    val cards by vm.cards.collectAsStateWithLifecycle()
    val batches by vm.batches.collectAsStateWithLifecycle()
    val reserved by vm.reservedCards.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<CardEntity?>(null) }
    var delCard by remember { mutableStateOf<CardEntity?>(null) }
    var delBatch by remember { mutableStateOf<Long?>(null) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (reserved.isNotEmpty()) {
            item { Text("كروت محجوزة تحتاج قرارك", fontWeight = FontWeight.Bold, color = WarnColor) }
            items(reserved, key = { "r${it.id}" }) { c ->
                AppCard {
                    CopyText(c.code, bold = true)
                    Text("حُجز أثناء إرسال لم يتأكد. تحقق من الرسائل المُرسَلة في هاتفك.", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.releaseReserved(c.id) }) { Text("لم يُرسل: أرجعه للمخزون") }
                        OutlinedButton(onClick = { vm.confirmReserved(c.id) }) { Text("أُرسل: اعتمده") }
                    }
                }
            }
            item { HorizontalDivider() }
        }
        item {
            Picker("الباقة", stock.map { it.pkg.id to it.pkg.name }, filter.pkg.takeIf { it != 0L }, { vm.setCardFilter(filter.copy(pkg = it)) })
        }
        item {
            Chips(
                listOf(-1 to "الكل", CardStatus.AVAILABLE to "متاح", CardStatus.USED to "مستخدم", CardStatus.RESERVED to "محجوز"),
                filter.status
            ) { vm.setCardFilter(filter.copy(status = it)) }
        }
        item { SearchBox(filter.q, { vm.setCardFilter(filter.copy(q = it)) }, "بحث بالكود أو رقم المستلم") }

        if (batches.isNotEmpty()) {
            item { Text("الدفعات", fontWeight = FontWeight.Bold) }
            items(batches, key = { "b${it.batch.id}" }) { b ->
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(b.batch.label.ifBlank { b.batch.source }, fontWeight = FontWeight.Medium)
                            Text("${fmtTime(b.batch.createdAt)} • ${b.batch.count} كرت • المتبقي ${b.remaining}", style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { delBatch = b.batch.id }) { Icon(Icons.Rounded.Delete, "حذف الدفعة", tint = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
        item { Text("الكروت (حتى 300)", fontWeight = FontWeight.Bold) }
        if (filter.pkg == 0L) item { EmptyState("اختر باقة لعرض كروتها") }
        else if (cards.isEmpty()) item { EmptyState("لا توجد كروت مطابقة") }
        items(cards, key = { it.id }) { c ->
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        CopyText(c.code)
                        if (c.status == CardStatus.USED) Text("أُرسل إلى ${c.usedBy} • ${fmtTime(c.usedAt)}", style = MaterialTheme.typography.bodySmall)
                    }
                    when (c.status) {
                        CardStatus.AVAILABLE -> Pill("متاح", OkColor)
                        CardStatus.USED -> Pill("مستخدم", InfoColor)
                        else -> Pill("محجوز", WarnColor)
                    }
                    if (c.status != CardStatus.USED) {
                        IconButton(onClick = { editing = c }) { Icon(Icons.Rounded.Edit, "تعديل") }
                        IconButton(onClick = { delCard = c }) { Icon(Icons.Rounded.Delete, "حذف", tint = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }

    editing?.let { c ->
        var code by remember(c) { mutableStateOf(c.code) }
        AlertDialog(
            onDismissRequest = { editing = null }, title = { Text("تعديل الكرت") },
            text = { OutlinedTextField(code, { code = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { vm.editCard(c.id, code); editing = null }) { Text("حفظ") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("إلغاء") } }
        )
    }
    delCard?.let { c -> Confirm("حذف كرت", "حذف الكرت ${c.code}؟", "حذف", { vm.deleteCards(listOf(c.id)); delCard = null }, { delCard = null }) }
    delBatch?.let { id -> Confirm("حذف دفعة", "تُحذف الكروت غير المستخدمة فقط من هذه الدفعة.", "حذف", { vm.deleteBatch(id); delBatch = null }, { delBatch = null }) }
}
