@file:OptIn(ExperimentalMaterial3Api::class)

package com.dianet.vouchers.ui

import android.content.Intent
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
import com.dianet.vouchers.data.BackupFile

@Composable
fun BackupScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val s by vm.settings.collectAsStateWithLifecycle()
    val backups by vm.backups.collectAsStateWithLifecycle()
    var restoreFor by remember { mutableStateOf<BackupFile?>(null) }
    var saveFor by remember { mutableStateOf<BackupFile?>(null) }
    var deleteFor by remember { mutableStateOf<BackupFile?>(null) }
    LaunchedEffect(Unit) { vm.refreshBackups() }

    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            try { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } catch (_: Throwable) {}
            vm.updateSettings { it.copy(backupTreeUri = uri.toString()) }
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.restoreFromUri(uri) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val b = saveFor
        if (uri != null && b != null) vm.exportBackupTo(b.path, uri)
        saveFor = null
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            AppCard {
                Text("نسخ احتياطي الآن", fontWeight = FontWeight.Bold)
                Text("آخر نسخة: ${if (s.lastBackup == 0L) "لم تتم بعد" else fmtTime(s.lastBackup)}", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.createBackup() }) { Icon(Icons.Rounded.Backup, null); Spacer(Modifier.width(6.dp)); Text("إنشاء نسخة") }
                    OutlinedButton(onClick = { filePicker.launch(arrayOf("application/zip", "application/octet-stream")) }) {
                        Icon(Icons.Rounded.Restore, null); Spacer(Modifier.width(6.dp)); Text("استعادة من ملف")
                    }
                }
            }
        }
        item {
            AppCard {
                Text("الجدولة التلقائية", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Chips(
                    listOf("MANUAL" to "يدوي فقط", "DAILY" to "يومياً (مرة أو أكثر)", "WEEKLY" to "أسبوعياً", "MONTHLY" to "شهرياً", "INTERVAL" to "كل عدة ساعات"),
                    s.backupMode
                ) { m -> vm.updateSettings { it.copy(backupMode = m) } }
                if (s.backupMode == "DAILY" || s.backupMode == "WEEKLY" || s.backupMode == "MONTHLY") {
                    OutlinedTextField(
                        s.backupTimes, { v -> vm.updateSettings { it.copy(backupTimes = v) } }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        label = { Text("الأوقات (مثل 08:00, 14:00, 22:00)") }
                    )
                }
                if (s.backupMode == "WEEKLY") {
                    Text("أيام الأسبوع", style = MaterialTheme.typography.labelMedium)
                    val days = listOf(1 to "الأحد", 2 to "الإثنين", 3 to "الثلاثاء", 4 to "الأربعاء", 5 to "الخميس", 6 to "الجمعة", 7 to "السبت")
                    val chosen = s.backupDaysOfWeek.split(',').mapNotNull { it.trim().toIntOrNull() }.toSet()
                    FlowChips(days.map { it.second }, days.map { it.first in chosen }) { idx ->
                        val d = days[idx].first
                        val n = if (d in chosen) chosen - d else chosen + d
                        vm.updateSettings { it.copy(backupDaysOfWeek = n.sorted().joinToString(",")) }
                    }
                }
                if (s.backupMode == "MONTHLY") {
                    OutlinedTextField(
                        s.backupDaysOfMonth, { v -> vm.updateSettings { it.copy(backupDaysOfMonth = v) } }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        label = { Text("أيام الشهر (مثل 1, 15, 28)") }
                    )
                }
                if (s.backupMode == "INTERVAL") {
                    OutlinedTextField(
                        s.backupIntervalHours.toString(), { v -> vm.updateSettings { it.copy(backupIntervalHours = v.filter { c -> c.isDigit() }.toIntOrNull()?.coerceIn(1, 720) ?: 1) } },
                        singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("كل كم ساعة") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
                OutlinedTextField(
                    s.backupKeep.toString(), { v -> vm.updateSettings { it.copy(backupKeep = v.filter { c -> c.isDigit() }.toIntOrNull()?.coerceIn(3, 200) ?: 30) } },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("عدد النسخ المحفوظة داخل التطبيق") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                Text("إذا كان الهاتف مطفأً وقت النسخة تُنفَّذ عند أول فرصة بعد التشغيل.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            AppCard {
                Text("مجلد خارجي (يبقى بعد حذف التطبيق)", fontWeight = FontWeight.Bold)
                Text(if (s.backupTreeUri.isBlank()) "غير محدد: النسخ داخل التطبيق فقط" else "تُنسخ كل نسخة تلقائياً إلى المجلد المحدد", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { treePicker.launch(null) }) { Icon(Icons.Rounded.Folder, null); Spacer(Modifier.width(6.dp)); Text("اختيار مجلد") }
                    if (s.backupTreeUri.isNotBlank()) TextButton(onClick = { vm.updateSettings { it.copy(backupTreeUri = "") } }) { Text("إلغاء الربط") }
                }
            }
        }
        item { Text("النسخ المحفوظة", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium) }
        if (backups.isEmpty()) item { EmptyState("لا توجد نسخ بعد") }
        items(backups, key = { it.path }) { b ->
            AppCard {
                Text(b.name, fontWeight = FontWeight.Medium)
                Text("${fmtTime(b.time)} • ${b.size / 1024} KB", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { restoreFor = b }) { Text("استعادة") }
                    TextButton(onClick = { saveFor = b; saver.launch(b.name) }) { Text("حفظ نسخة خارجية") }
                    TextButton(onClick = { deleteFor = b }) { Text("حذف", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }

    restoreFor?.let { b ->
        Confirm("استعادة النسخة", "ستُستبدل كل البيانات الحالية بمحتوى ${b.name}. تُنشأ نسخة أمان تلقائياً قبل الاستعادة.", "استعادة", { vm.restoreBackup(b.path); restoreFor = null }, { restoreFor = null })
    }
    deleteFor?.let { b -> Confirm("حذف النسخة", b.name, "حذف", { vm.deleteBackup(b.path); deleteFor = null }, { deleteFor = null }) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowChips(labels: List<String>, selected: List<Boolean>, onToggle: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i, l -> FilterChip(selected = selected[i], onClick = { onToggle(i) }, label = { Text(l) }) }
    }
}
