@file:OptIn(ExperimentalMaterial3Api::class)

package com.dianet.vouchers.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dianet.vouchers.data.Kind
import com.dianet.vouchers.system.PdfExporter

@Composable
fun SalesScreen(vm: AppViewModel) {
    val f by vm.salesFilter.collectAsStateWithLifecycle()
    val byPkg by vm.byPackage.collectAsStateWithLifecycle()
    val series by vm.series.collectAsStateWithLifecycle()
    val top by vm.topCustomers.collectAsStateWithLifecycle()
    val stock by vm.stock.collectAsStateWithLifecycle()
    val phone by vm.customerPhone.collectAsStateWithLifecycle()
    val custSales by vm.customerSales.collectAsStateWithLifecycle()
    val custProg by vm.customerProgress.collectAsStateWithLifecycle()
    val export = LocalExporter.current
    val periodLabel = mapOf("DAY" to "اليوم", "WEEK" to "آخر 7 أيام", "MONTH" to "هذا الشهر", "YEAR" to "هذه السنة", "ALL" to "الكل")[f.period] ?: ""
    val totalCnt = byPkg.sumOf { it.cnt }
    val totalAmt = byPkg.sumOf { it.total }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("المبيعات والعملاء", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
        item {
            Chips(
                listOf("DAY" to "اليوم", "WEEK" to "7 أيام", "MONTH" to "الشهر", "YEAR" to "السنة", "ALL" to "الكل"),
                f.period
            ) { vm.setSales(f.copy(period = it)) }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(Modifier.weight(1f), Icons.Rounded.PictureAsPdf, "عدد العمليات", fmtNum(totalCnt), InfoColor)
                StatTile(Modifier.weight(1f), Icons.Rounded.PictureAsPdf, "إجمالي المبيعات", fmtNum(totalAmt), OkColor)
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("حسب الباقة", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = {
                    val rows = byPkg
                    export("sales-by-package.pdf") { out ->
                        PdfExporter.write(out, "المبيعات حسب الباقة", periodLabel, listOf("الباقة", "العدد", "الإجمالي"),
                            rows.map { listOf(it.label, it.cnt.toString(), it.total.toString()) }, listOf(3f, 1f, 1.5f))
                    }
                }) { Icon(Icons.Rounded.PictureAsPdf, "PDF") }
            }
        }
        item { TableHeader(listOf("الباقة" to 3f, "العدد" to 1f, "الإجمالي" to 1.6f)) }
        if (byPkg.isEmpty()) item { EmptyState("لا مبيعات في هذه الفترة") }
        items(byPkg, key = { "p${it.label}" }) { a ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)) {
                Text(a.label, Modifier.weight(3f)); Text("${a.cnt}", Modifier.weight(1f)); Text(fmtNum(a.total), Modifier.weight(1.6f), fontWeight = FontWeight.Bold)
            }
            HorizontalDivider()
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (f.period == "DAY") "حسب الساعة" else if (f.period == "YEAR" || f.period == "ALL") "حسب الشهر" else "حسب اليوم", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = {
                    val rows = series
                    export("sales-series.pdf") { out ->
                        PdfExporter.write(out, "تفصيل المبيعات", periodLabel, listOf("الفترة", "العدد", "الإجمالي"),
                            rows.map { listOf(it.label, it.cnt.toString(), it.total.toString()) }, listOf(3f, 1f, 1.5f))
                    }
                }) { Icon(Icons.Rounded.PictureAsPdf, "PDF") }
            }
        }
        item { TableHeader(listOf("الفترة" to 3f, "العدد" to 1f, "الإجمالي" to 1.6f)) }
        items(series, key = { "s${it.label}" }) { a ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)) {
                Text(a.label, Modifier.weight(3f)); Text("${a.cnt}", Modifier.weight(1f)); Text(fmtNum(a.total), Modifier.weight(1.6f), fontWeight = FontWeight.Bold)
            }
            HorizontalDivider()
        }

        item { HorizontalDivider(Modifier.padding(vertical = 8.dp)) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("أكثر العملاء شراءً", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = {
                    val rows = top
                    export("top-customers.pdf") { out ->
                        PdfExporter.write(out, "أكثر العملاء شراءً", periodLabel, listOf("#", "الاسم", "الرقم", "العدد", "الإجمالي"),
                            rows.mapIndexed { i, c -> listOf("${i + 1}", c.name, c.phone, c.cnt.toString(), c.total.toString()) }, listOf(0.6f, 2.4f, 2f, 1f, 1.5f))
                    }
                }) { Icon(Icons.Rounded.PictureAsPdf, "PDF") }
            }
        }
        item {
            Picker("الباقة", listOf(0L to "كل الباقات") + stock.filter { it.pkg.kind == Kind.MAIN }.map { it.pkg.id to it.pkg.name }, f.pkg, { vm.setSales(f.copy(pkg = it)) })
        }
        item { TableHeader(listOf("#" to 0.6f, "الاسم" to 2.4f, "الرقم" to 2f, "العدد" to 1f)) }
        if (top.isEmpty()) item { EmptyState("لا عملاء في هذه الفترة") }
        items(top.withIndex().toList(), key = { "c${it.value.phone}" }) { (i, c) ->
            Row(Modifier.fillMaxWidth().clickable { vm.openCustomer(c.phone) }.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text("${i + 1}", Modifier.weight(0.6f)); Text(c.name.ifBlank { "—" }, Modifier.weight(2.4f))
                Text(c.phone, Modifier.weight(2f)); Text("${c.cnt}", Modifier.weight(1f), fontWeight = FontWeight.Bold)
            }
            HorizontalDivider()
        }
    }

    if (phone.isNotBlank()) {
        AlertDialog(
            onDismissRequest = { vm.openCustomer("") },
            title = { Text("العميل: $phone") },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { Text("عدّادات العروض", fontWeight = FontWeight.Bold) }
                    if (custProg.isEmpty()) item { Text("لا توجد قواعد عروض", style = MaterialTheme.typography.bodySmall) }
                    items(custProg, key = { "g${it.ruleId}" }) { p ->
                        Text("${p.ruleName}: ${p.progress}/${p.threshold}  (مكافآت: ${p.rewardsEarned})", style = MaterialTheme.typography.bodyMedium)
                    }
                    item { HorizontalDivider(Modifier.padding(vertical = 4.dp)) }
                    item { Text("آخر العمليات", fontWeight = FontWeight.Bold) }
                    items(custSales, key = { "x${it.id}" }) { s ->
                        Text("${fmtTime(s.timestamp)} • ${s.packageName} • ${if (s.status == 0) s.cardCode else "غير مكتملة"}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { vm.openCustomer("") }) { Text("إغلاق") } }
        )
    }
}
