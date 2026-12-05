@file:OptIn(ExperimentalMaterial3Api::class)

package com.dianet.vouchers.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dianet.vouchers.data.Kind
import com.dianet.vouchers.data.PackageEntity
import com.dianet.vouchers.data.PackageStock
import com.dianet.vouchers.data.RuleEntity

@Composable
fun OffersScreen(vm: AppViewModel, feedPkg: (Long) -> Unit) {
    val stock by vm.stock.collectAsStateWithLifecycle()
    val rules by vm.rules.collectAsStateWithLifecycle()
    val offers = stock.filter { it.pkg.kind == Kind.OFFER }
    var editPkg by remember { mutableStateOf<PackageEntity?>(null) }
    var delPkg by remember { mutableStateOf<PackageStock?>(null) }
    var editRule by remember { mutableStateOf<RuleEntity?>(null) }
    var delRule by remember { mutableStateOf<RuleEntity?>(null) }
    val nameOf = stock.associate { it.pkg.id to it.pkg.name }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("باقات العروض (للهدايا)", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("أنشئ هنا باقة خاصة بالعروض (مثل: فري 100). لا تُباع بالسعر، تُمنح كمكافأة فقط. تُغذّى من شاشة التغذية.", style = MaterialTheme.typography.bodySmall)
        }
        item {
            FilledTonalButton(onClick = { editPkg = PackageEntity(name = "", kind = Kind.OFFER) }) {
                Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text("باقة عروض جديدة")
            }
        }
        if (offers.isEmpty()) item { EmptyState("لا توجد باقات عروض. يمكنك أيضاً جعل المكافأة من الباقات الأساسية.") }
        items(offers, key = { "o${it.pkg.id}" }) { s ->
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.pkg.name, fontWeight = FontWeight.Bold)
                        Text("متاح ${s.available} • مستخدم ${s.used}", style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { feedPkg(s.pkg.id) }) { Icon(Icons.Rounded.Inventory2, "تغذية", tint = MaterialTheme.colorScheme.primary) }
                    IconButton(onClick = { editPkg = s.pkg }) { Icon(Icons.Rounded.Edit, "تعديل") }
                    IconButton(onClick = { delPkg = s }) { Icon(Icons.Rounded.Delete, "حذف", tint = MaterialTheme.colorScheme.error) }
                }
            }
        }
        item { HorizontalDivider(Modifier.padding(vertical = 6.dp)) }
        item {
            Text("قواعد العروض", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("لكل قاعدة عدّاد مستقل لكل عميل. مثال: كل 10 مشتريات من أبو 100 ← كرت أبو 100. أو كل 30 كرتاً من أي باقة ← كرت أبو 500.", style = MaterialTheme.typography.bodySmall)
        }
        item {
            FilledTonalButton(onClick = { editRule = RuleEntity(name = "", allPackages = false, threshold = 10) }, enabled = stock.isNotEmpty()) {
                Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text("قاعدة جديدة")
            }
        }
        items(rules, key = { "r${it.id}" }) { r ->
            val scope = if (r.allPackages) "أي باقة" else r.packageIdsCsv.split(',').mapNotNull { it.trim().toLongOrNull() }.joinToString("، ") { nameOf[it] ?: "؟" }
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.name, fontWeight = FontWeight.Bold)
                        Text("كل ${r.threshold} مشتريات من: $scope\nالمكافأة: كرت من ${nameOf[r.rewardPackageId] ?: "؟"}", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = r.enabled, onCheckedChange = { vm.saveRule(r.copy(enabled = it)) })
                    IconButton(onClick = { editRule = r }) { Icon(Icons.Rounded.Edit, "تعديل") }
                    IconButton(onClick = { delRule = r }) { Icon(Icons.Rounded.Delete, "حذف", tint = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }

    editPkg?.let { p ->
        var name by remember(p) { mutableStateOf(p.name) }
        AlertDialog(
            onDismissRequest = { editPkg = null }, title = { Text(if (p.id == 0L) "باقة عروض جديدة" else "تعديل الباقة") },
            text = { OutlinedTextField(name, { name = it }, label = { Text("الاسم (مثل: فري 100)") }, singleLine = true) },
            confirmButton = { TextButton(onClick = { vm.savePackage(p.copy(name = name.trim(), kind = Kind.OFFER, price = 0)) { editPkg = null } }) { Text("حفظ") } },
            dismissButton = { TextButton(onClick = { editPkg = null }) { Text("إلغاء") } }
        )
    }
    delPkg?.let { s -> Confirm("حذف الباقة", "حذف ${s.pkg.name}؟", "حذف", { vm.deletePackage(s.pkg.id); delPkg = null }, { delPkg = null }) }
    delRule?.let { r -> Confirm("حذف القاعدة", "تُحذف القاعدة وعدّادات العملاء الخاصة بها.", "حذف", { vm.deleteRule(r.id); delRule = null }, { delRule = null }) }

    editRule?.let { r ->
        var name by remember(r) { mutableStateOf(r.name) }
        var all by remember(r) { mutableStateOf(r.allPackages) }
        var ids by remember(r) { mutableStateOf(r.packageIdsCsv.split(',').mapNotNull { it.trim().toLongOrNull() }.toSet()) }
        var thr by remember(r) { mutableStateOf(r.threshold.toString()) }
        var reward by remember(r) { mutableStateOf(r.rewardPackageId) }
        var sms by remember(r) { mutableStateOf(r.showInSms) }
        AlertDialog(
            onDismissRequest = { editRule = null },
            title = { Text(if (r.id == 0L) "قاعدة عرض جديدة" else "تعديل القاعدة") },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 460.dp)) {
                    item { OutlinedTextField(name, { name = it }, label = { Text("اسم العرض") }, singleLine = true) }
                    item {
                        OutlinedTextField(
                            thr, { thr = it.filter { c -> c.isDigit() } }, label = { Text("عدد المشتريات المطلوبة") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                    }
                    item { LabeledSwitch("يُحتسب من كل الباقات", all, { all = it }) }
                    if (!all) {
                        item { Text("اختر الباقات المحتسبة:", fontWeight = FontWeight.Medium) }
                        items(stock.filter { it.pkg.kind == Kind.MAIN }, key = { "s${it.pkg.id}" }) { s ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = s.pkg.id in ids, onCheckedChange = { ids = if (it) ids + s.pkg.id else ids - s.pkg.id })
                                Text(s.pkg.name)
                            }
                        }
                    }
                    item { Picker("باقة المكافأة", stock.map { it.pkg.id to it.pkg.name }, reward.takeIf { it != 0L }, { reward = it }) }
                    item { LabeledSwitch("عرض النقاط في رسالة العميل", sms, { sms = it }, "مثال: نقاطك (اسم العرض): 3/10") }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.saveRule(
                        r.copy(
                            name = name.trim(), allPackages = all, packageIdsCsv = ids.joinToString(","),
                            threshold = thr.toIntOrNull() ?: 0, rewardPackageId = reward, showInSms = sms
                        )
                    ) { editRule = null }
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { editRule = null }) { Text("إلغاء") } }
        )
    }
}
