@file:OptIn(ExperimentalMaterial3Api::class)

package com.dianet.vouchers.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dianet.vouchers.data.WalletEntity

@Composable
fun WalletsScreen(vm: AppViewModel) {
    val wallets by vm.wallets.collectAsStateWithLifecycle()
    var edit by remember { mutableStateOf<WalletEntity?>(null) }
    var del by remember { mutableStateOf<WalletEntity?>(null) }

    Column(Modifier.fillMaxSize()) {
        PageTitle("المحافظ والبنوك", "التطبيق يتفاعل مع هذه المحافظ فقط") {
            FilledTonalButton(onClick = { edit = WalletEntity(name = "") }) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(4.dp)); Text("إضافة") }
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(wallets, key = { it.id }) { w ->
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(w.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            val sms = if (w.allowSms) "رسائل: ${w.smsTag.ifBlank { "—" }}" else "الرسائل متوقفة"
                            val app = if (w.allowApp) "تطبيق: ${w.appPackage.ifBlank { "—" }}" else "الإشعارات متوقفة"
                            Text("$sms\n$app\nيبدأ بـ: ${w.keywords}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = w.enabled, onCheckedChange = { vm.saveWallet(w.copy(enabled = it)) })
                        IconButton(onClick = { edit = w }) { Icon(Icons.Rounded.Edit, "تعديل") }
                        IconButton(onClick = { del = w }) { Icon(Icons.Rounded.Delete, "حذف", tint = MaterialTheme.colorScheme.error) }
                    }
                }
            }
            item {
                AppCard {
                    Text("منع التكرار", fontWeight = FontWeight.Bold)
                    Text(
                        "إذا وصل نفس المبلغ ونفس الرصيد من الرسالة ومن إشعار التطبيق (ولو تأخر أحدهما بسبب الإنترنت) يُرسَل كرت واحد فقط، وتظهر الثانية في الأرشيف كـ«مكرر».",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }

    edit?.let { w ->
        val ctx = LocalContext.current
        var name by remember(w) { mutableStateOf(w.name) }
        var tag by remember(w) { mutableStateOf(w.smsTag) }
        var pkg by remember(w) { mutableStateOf(w.appPackage) }
        var sms by remember(w) { mutableStateOf(w.allowSms) }
        var app by remember(w) { mutableStateOf(w.allowApp) }
        var kws by remember(w) { mutableStateOf(w.keywords) }
        var pickApp by remember(w) { mutableStateOf(false) }
        val apps = remember(pickApp) { if (pickApp) installedApps(ctx) else emptyList() }
        var appQuery by remember(w) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { edit = null },
            title = { Text(if (w.id == 0L) "محفظة جديدة" else "تعديل المحفظة") },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 480.dp)) {
                    item { OutlinedTextField(name, { name = it }, label = { Text("الاسم") }, singleLine = true) }
                    item {
                        OutlinedTextField(
                            kws, { kws = it }, label = { Text("كلمات بداية رسالة الإيداع") }, singleLine = true,
                            supportingText = { Text("مثل: اضيف  أو  استلمت. ما عداها يُهمل. افصل بفاصلة.") }
                        )
                    }
                    item { LabeledSwitch("الالتقاط من الرسائل", sms, { sms = it }) }
                    if (sms) item { OutlinedTextField(tag, { tag = it }, label = { Text("اسم المرسل كما يظهر (Jaib, Jawali...)") }, singleLine = true) }
                    item { LabeledSwitch("الالتقاط من إشعار التطبيق", app, { app = it }) }
                    if (app) {
                        item {
                            OutlinedTextField(pkg, { pkg = it }, label = { Text("حزمة التطبيق (package)") }, singleLine = true)
                        }
                        item {
                            OutlinedButton(onClick = { pickApp = !pickApp }) { Text(if (pickApp) "إخفاء قائمة التطبيقات" else "اختيار من التطبيقات المثبتة") }
                        }
                        if (pickApp) {
                            item { SearchBox(appQuery, { appQuery = it }, "ابحث عن التطبيق") }
                            items(apps.filter { appQuery.isBlank() || it.first.contains(appQuery, true) || it.second.contains(appQuery, true) }.take(40), key = { it.second }) { (label, p) ->
                                Column(Modifier.fillMaxWidth().clickable { pkg = p; pickApp = false }.padding(vertical = 6.dp)) {
                                    Text(label, fontWeight = FontWeight.Medium)
                                    Text(p, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.saveWallet(w.copy(name = name.trim(), smsTag = tag.trim(), appPackage = pkg.trim(), allowSms = sms, allowApp = app, keywords = kws.trim())) { edit = null }
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { edit = null }) { Text("إلغاء") } }
        )
    }
    del?.let { w -> Confirm("حذف المحفظة", "حذف ${w.name}؟", "حذف", { vm.deleteWallet(w); del = null }, { del = null }) }
}

/** التطبيقات القابلة للتشغيل: (الاسم، الحزمة). */
private fun installedApps(ctx: android.content.Context): List<Pair<String, String>> {
    val pm = ctx.packageManager
    val intent = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER)
    return try {
        pm.queryIntentActivities(intent, 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
            .filter { it.second != ctx.packageName }
            .distinctBy { it.second }
            .sortedBy { it.first }
    } catch (_: Throwable) { emptyList() }
}
