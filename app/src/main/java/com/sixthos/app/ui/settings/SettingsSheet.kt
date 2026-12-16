package com.sixthos.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sixthos.app.data.AppState
import com.sixthos.app.data.Repository
import com.sixthos.app.data.TemplateOverride
import com.sixthos.app.domain.TimeFormat
import com.sixthos.app.ui.AppActions
import com.sixthos.app.ui.components.ConfirmActionDialog
import com.sixthos.app.ui.components.Level1Card
import com.sixthos.app.ui.components.PrimaryButton
import com.sixthos.app.ui.components.SecondaryButton
import com.sixthos.app.ui.components.SegmentedPillBar
import com.sixthos.app.ui.components.SquircleIconBadge
import com.sixthos.app.ui.components.rememberHaptics
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType
import com.sixthos.app.time.NetworkClock

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    state: AppState,
    actions: AppActions,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val fileScope = rememberCoroutineScope()
    val saveStatus by Repository.saveStatus.collectAsStateWithLifecycle()
    var transferring by remember { mutableStateOf(false) }
    var pendingImportState by remember { mutableStateOf<AppState?>(null) }
    var resetStep by remember { mutableIntStateOf(0) } // 0 = none, 1 = confirm 1/2, 2 = confirm 2/2

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) fileScope.launch {
            transferring = true
            try {
                val snapshot = Repository.state.value
                val success = withContext(Dispatchers.IO) {
                    runCatching {
                        requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { out ->
                            out.write(Repository.encodeState(snapshot).toByteArray(Charsets.UTF_8))
                        }
                    }.isSuccess
                }
                actions.notify(if (success) "حُفظت النسخة الاحتياطية" else "تعذّر حفظ النسخة. جرّب موقعاً آخر.")
            } finally {
                transferring = false
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) fileScope.launch {
            transferring = true
            try {
                val decoded = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { input ->
                            Repository.decodeStateOrNull(input.readText())
                        }
                    }.getOrNull()
                }
                if (decoded != null) pendingImportState = decoded
                else actions.notify("تعذّر قراءة النسخة. اختر ملف JSON من قيادة السادس.")
            } finally {
                transferring = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SixthPalette.Level2Hero,
        contentColor = SixthPalette.TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("الإعدادات والنسخ الاحتياطي", style = SixthType.ScreenTitle)

            // Day Template Override & Exam Eve Mode
            Level1Card {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SquircleIconBadge(icon = Icons.Rounded.CalendarToday, accent = SixthPalette.Blue)
                    Text("إعدادات جدول اليوم", style = SixthType.CardTitle)
                }
                Spacer(Modifier.height(12.dp))
                SegmentedPillBar(
                    options = listOf(
                        TemplateOverride.AUTO to "تلقائي",
                        TemplateOverride.WORKDAY to "دوام",
                        TemplateOverride.WEEKEND to "عطلة",
                    ),
                    selected = state.templateOverride,
                    onSelect = { actions.setTemplateOverride(it) },
                    accent = SixthPalette.Blue,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.035f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("وضع الامتحانات الجارية", style = SixthType.Body)
                        Text("عند وجود امتحان قادم، تبقى المراجعة مستقلة عن تقدّم المنهج", style = SixthType.Micro)
                    }
                    Switch(
                        checked = state.examPeriodMode,
                        onCheckedChange = {
                            haptics.tick()
                            actions.setExamPeriodMode(it)
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = SixthPalette.Blue),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.035f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("وضع ليلة الامتحان الشهري", style = SixthType.Body)
                        Text("يخصّص وقت القراءة للمراجعة دون زيادة هدف الدراسة", style = SixthType.Micro)
                    }
                    Switch(
                        checked = state.examEveMode,
                        onCheckedChange = {
                            haptics.tick()
                            actions.setExamEveMode(it)
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = SixthPalette.Amber),
                    )
                }
            }

            Level1Card(contentPadding = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("النقاط ومكافأة الإنجاز", style = SixthType.CardTitle)
                        Text("أطفئها لإخفاء النقاط والمستويات ورسالة الإنجاز. يبقى تقدّمك محفوظاً.",
                            style = SixthType.Micro)
                    }
                    Switch(checked = state.showStudyRewards, onCheckedChange = actions::setStudyRewards)
                }
            }

            // JSON Backup & Restore
            Level1Card {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SquircleIconBadge(icon = Icons.Rounded.Backup, accent = SixthPalette.Emerald)
                    Column {
                        Text("النسخ الاحتياطي وسلامة البيانات", style = SixthType.CardTitle)
                        Text("صدّر نسخة خارج مجلد التطبيق قبل التحديث. قد يحذف أندرويد النسخة التلقائية عند إزالة التطبيق.", style = SixthType.Micro)
                    }
                }
                Spacer(Modifier.height(12.dp))
                SaveStatusPanel(saveStatus, transferring) {
                    fileScope.launch {
                        transferring = true
                        try {
                            Repository.retrySave()
                        } finally {
                            transferring = false
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton(
                        text = "تصدير JSON", enabled = !transferring,
                        onClick = { exportLauncher.launch("sixthos_backup_${NetworkClock.today()}.json") },
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Upload,
                        accent = SixthPalette.Emerald,
                    )
                    SecondaryButton(
                        text = "استيراد JSON", enabled = !transferring,
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Download,
                    )
                }
            }

            // Danger Zone: 2-Step Factory Reset
            Level1Card(borderColor = SixthPalette.Rose.copy(alpha = 0.35f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SquircleIconBadge(icon = Icons.Rounded.DeleteForever, accent = SixthPalette.Rose)
                    Column {
                        Text("منطقة الخطر", style = SixthType.CardTitle, color = SixthPalette.Rose)
                        Text("إعادة ضبط المصنع تحذف جميع بياناتك المحلية وتعيد التطبيق إلى نقطة البداية.", style = SixthType.Micro)
                    }
                }
                Spacer(Modifier.height(10.dp))
                SecondaryButton(
                    text = "إعادة ضبط المصنع",
                    onClick = { resetStep = 1 },
                    modifier = Modifier.fillMaxWidth(),
                    textColor = SixthPalette.Rose,
                    borderColor = SixthPalette.Rose.copy(alpha = 0.45f),
                )
            }

            // About
            Level1Card {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SquircleIconBadge(icon = Icons.Rounded.Info, accent = SixthPalette.Cyan)
                    Column {
                        Text("نظام القيادة الشخصي – السادس العلمي", style = SixthType.Body)
                        val version = remember(context) {
                            @Suppress("DEPRECATION")
                            context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
                        }
                        Text("الإصدار $version · بداية هادئة وتقدّم أسبوعي", style = SixthType.Micro)
                    }
                }
            }
        }
    }

    pendingImportState?.let { backup ->
        val date = backup.lastActiveDate.takeIf { it.isNotBlank() }?.let { TimeFormat.formatIsoDate(it) }
            ?: "تاريخ غير مسجّل"
        val completed = backup.curriculum.values.count { it.done }
        val partial = backup.curriculum.values.count { !it.done && it.positionMin > 0 }
        ConfirmActionDialog(
            title = "استبدال البيانات الحالية؟",
            message = "آخر نشاط في النسخة · $date\nمحاضرات مكتملة · $completed\nمواضع محفوظة · $partial\nأسئلة بنك الأخطاء · ${backup.mistakes.size}\nسيحلّ محتوى النسخة محلّ بياناتك الحالية بالكامل.",
            confirmLabel = "استبدال البيانات",
            isDestructive = true,
            onConfirm = {
                actions.replaceState(backup)
                actions.notify("فُتحت النسخة المستوردة")
                pendingImportState = null
                onDismiss()
            },
            onDismiss = { pendingImportState = null },
        )
    }

    if (resetStep == 1) {
        ConfirmActionDialog(
            title = "إعادة ضبط المصنع (١/٢)",
            message = "هل أنت متأكد؟ سيتم مسح سجل المنهج وبنك الأخطاء والمنبهات المخصصة والغيابات.",
            confirmLabel = "متابعة",
            onConfirm = { resetStep = 2 },
            onDismiss = { resetStep = 0 },
            isDestructive = true,
        )
    } else if (resetStep == 2) {
        ConfirmActionDialog(
            title = "تأكيد نهائي (٢/٢)",
            message = "لا يمكن التراجع عن هذا الإجراء بعد التنفيذ. هل تريد مسح كل شيء والبدء من جديد؟",
            confirmLabel = "نعم، امسح الكل",
            onConfirm = {
                actions.factoryReset()
                resetStep = 0
                onDismiss()
            },
            onDismiss = { resetStep = 0 },
            isDestructive = true,
        )
    }
}
