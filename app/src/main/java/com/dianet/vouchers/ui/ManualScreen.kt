@file:OptIn(ExperimentalMaterial3Api::class)

package com.dianet.vouchers.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun ManualScreen(vm: AppViewModel) {
    val stock by vm.stock.collectAsStateWithLifecycle()
    val pkgId by vm.manualPkg.collectAsStateWithLifecycle()
    val next by vm.nextCard.collectAsStateWithLifecycle()
    var phone by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var count by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("اختر الباقة فيظهر لك أول كرت جاهز. عند الإرسال يُخصم من المخزون ويُسجَّل في الأرشيف.", style = MaterialTheme.typography.bodyMedium)
        Picker("الباقة", stock.map { it.pkg.id to "${it.pkg.name} (${it.available})" }, pkgId.takeIf { it != 0L }, { vm.manualPkg.value = it })

        if (pkgId != 0L) {
            AppCard {
                Text("الكرت الجاهز", style = MaterialTheme.typography.labelMedium)
                if (next == null) Text("لا توجد كروت متاحة في هذه الباقة", color = BadColor, fontWeight = FontWeight.Bold)
                else CopyText(next!!.code, bold = true)
            }
        }
        OutlinedTextField(
            phone, { phone = it.filter { c -> c.isDigit() || c == '+' } }, label = { Text("رقم العميل (9 أرقام)") },
            singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
        )
        OutlinedTextField(name, { name = it }, label = { Text("اسم العميل (اختياري)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        LabeledSwitch("احتسابه في العروض والنقاط", count, { count = it }, "فعّله إن كان هذا تعويضاً عن شراء حقيقي")
        Button(
            onClick = { confirm = true }, enabled = pkgId != 0L && phone.length >= 9 && next != null && !busy,
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) { Icon(Icons.AutoMirrored.Rounded.Send, null); Spacer(Modifier.width(8.dp)); Text(if (busy) "جارٍ الإرسال..." else "إرسال الكرت برسالة SMS") }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("تأكيد الإرسال") },
            text = { Text("إرسال الكرت إلى $phone؟") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false; busy = true
                    vm.sendManual(pkgId, phone, name, count) { ok -> busy = false; if (ok) { phone = ""; name = "" } }
                }) { Text("إرسال") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("إلغاء") } }
        )
    }
}
