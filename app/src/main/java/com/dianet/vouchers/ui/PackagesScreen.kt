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

@Composable
fun PackagesScreen(vm: AppViewModel) {
    val stock by vm.stock.collectAsStateWithLifecycle()
    val main = stock.filter { it.pkg.kind == Kind.MAIN }
    var edit by remember { mutableStateOf<PackageEntity?>(null) }
    var del by remember { mutableStateOf<PackageStock?>(null) }

    Column(Modifier.fillMaxSize()) {
        PageTitle("باقات الكروت", "المطابقة تتم بالسعر وليس بالاسم") {
            FilledTonalButton(onClick = { edit = PackageEntity(name = "", price = 100) }) {
                Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(4.dp)); Text("باقة جديدة")
            }
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (main.isEmpty()) item { EmptyState("أنشئ باقتك الأولى (مثال: أبو 100 بسعر 100)") }
            items(main, key = { it.pkg.id }) { s ->
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.pkg.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Text("سعر البيع: ${fmtNum(s.pkg.price)}  •  متاح ${s.available}  •  مستخدم ${s.used}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = s.pkg.enabled, onCheckedChange = { vm.savePackage(s.pkg.copy(enabled = it)) })
                        IconButton(onClick = { edit = s.pkg }) { Icon(Icons.Rounded.Edit, "تعديل") }
                        IconButton(onClick = { del = s }) { Icon(Icons.Rounded.Delete, "حذف", tint = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }

    edit?.let { p ->
        var name by remember(p) { mutableStateOf(p.name) }
        var price by remember(p) { mutableStateOf(if (p.price > 0) p.price.toString() else "") }
        AlertDialog(
            onDismissRequest = { edit = null },
            title = { Text(if (p.id == 0L) "باقة جديدة" else "تعديل الباقة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("اسم الباقة") }, singleLine = true)
                    OutlinedTextField(
                        price, { price = it.filter { c -> c.isDigit() } }, label = { Text("سعر البيع (يطابق المبلغ المُرسَل)") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    Text("لو غيّرت السعر إلى 90 فكل عميل يحوّل 90 يصله كرت هذه الباقة.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.savePackage(p.copy(name = name.trim(), price = price.toIntOrNull() ?: 0)) { edit = null } }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { edit = null }) { Text("إلغاء") } }
        )
    }
    del?.let { s ->
        Confirm("حذف الباقة", "حذف ${s.pkg.name}؟ (لا يُسمح إن كان فيها كروت)", "حذف", { vm.deletePackage(s.pkg.id); del = null }, { del = null })
    }
}
