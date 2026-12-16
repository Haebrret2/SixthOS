package com.sixthos.app.ui.alarms

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sixthos.app.alarm.AlarmRingScreen
import com.sixthos.app.alarm.AlarmScheduler
import com.sixthos.app.alarm.ReadinessStatus
import com.sixthos.app.data.AlarmCategory
import com.sixthos.app.data.AlarmOccurrence
import com.sixthos.app.data.AlarmSetting
import com.sixthos.app.data.AlarmStyle
import com.sixthos.app.data.AppState
import com.sixthos.app.data.CustomAlarm
import com.sixthos.app.data.Ringtone
import com.sixthos.app.data.Seed
import com.sixthos.app.domain.TimeFormat
import com.sixthos.app.ui.AppActions
import com.sixthos.app.ui.components.AtmosphericBackdrop
import com.sixthos.app.ui.components.ConfirmActionDialog
import com.sixthos.app.ui.components.HeroSpecularCard
import com.sixthos.app.ui.components.AlarmDial
import com.sixthos.app.ui.components.Level1Card
import com.sixthos.app.ui.components.PrimaryButton
import com.sixthos.app.ui.components.ScreenHeader
import com.sixthos.app.ui.components.SecondaryButton
import com.sixthos.app.ui.components.SegmentedPillBar
import com.sixthos.app.ui.components.SixthTextField
import com.sixthos.app.ui.components.SquircleIconBadge
import com.sixthos.app.ui.components.StatusCapsule
import com.sixthos.app.ui.components.rememberHaptics
import com.sixthos.app.ui.components.rememberTickerMs
import com.sixthos.app.ui.components.tactileClickable
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType
import java.time.LocalDateTime
import java.util.UUID

private data class BlockAlarmItem(
    val id: String,
    val hhmm: String,
    val title: String,
    val setting: AlarmSetting,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmsScreen(
    state: AppState,
    nowMinute: LocalDateTime,
    readiness: ReadinessStatus,
    actions: AppActions,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()

    var readinessExpanded by rememberSaveable(readiness.allReady) {
        mutableStateOf(!readiness.allReady)
    }

    var scheduleTab by rememberSaveable { mutableIntStateOf(0) }
    var editingBlockAlarm by remember { mutableStateOf<BlockAlarmItem?>(null) }
    var showAddCustomAlarm by remember { mutableStateOf(false) }
    var editingCustomAlarm by remember { mutableStateOf<CustomAlarm?>(null) }
    var deletingCustomAlarm by remember { mutableStateOf<CustomAlarm?>(null) }
    var previewOccurrence by remember { mutableStateOf<AlarmOccurrence?>(null) }

    DisposableEffect(Unit) {
        onDispose { actions.stopRingtonePreview() }
    }

    val nextAlarm = remember(state, nowMinute) {
        AlarmScheduler.nextAlert(state, nowMinute)
    }

    val blockAlarms = remember(scheduleTab, state.blockAlarmOverrides) {
        val isWeekend = scheduleTab == 1
        val tasks = if (isWeekend) Seed.WEEKEND_TASKS else Seed.WORKDAY_TASKS
        val list = tasks.map { task ->
            BlockAlarmItem(
                id = task.id,
                hhmm = TimeFormat.formatMinOfDay(task.startMin),
                title = task.title,
                setting = state.blockAlarmOverrides[task.id] ?: AlarmScheduler.defaultSettingForTask(task),
            )
        }.toMutableList()

        val napId = if (isWeekend) AlarmScheduler.NAP_WEEKEND_ID else AlarmScheduler.NAP_WORKDAY_ID
        val napMin = if (isWeekend) AlarmScheduler.NAP_WEEKEND_MIN else AlarmScheduler.NAP_WORKDAY_MIN
        list.add(
            BlockAlarmItem(
                id = napId,
                hhmm = TimeFormat.formatMinOfDay(napMin),
                title = "انتهاء القيلولة (استيقاظ حاسم)",
                setting = state.blockAlarmOverrides[napId] ?: AlarmScheduler.defaultNapSetting(),
            ),
        )
        list.sortedBy { it.hhmm }
    }

    if (previewOccurrence != null) {
        AlarmRingScreen(
            occurrence = previewOccurrence!!,
            isPreview = true,
            canSnooze = false,
            onDismissOnly = {
                actions.stopRingtonePreview()
                previewOccurrence = null
            },
            onDismissAndStartTask = {
                actions.stopRingtonePreview()
                previewOccurrence = null
            },
            onSnooze5Min = {},
        )
        return
    }

    AtmosphericBackdrop(accent = SixthPalette.Blue) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "alarms_header") {
                ScreenHeader(
                    kicker = "منبهات ١٠ ثوانٍ فوق الشاشة والتطبيقات",
                    title = "المنبهات",
                    subtitle = "",
                    onOpenSettings = onOpenSettings,
                )
            }

        item(key = "next_alarm_bedside_widget") {
            HeroSpecularCard(accent = SixthPalette.Violet, contentPadding = PaddingValues(17.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusCapsule(
                        text = when {
                            nextAlarm == null -> "لا يوجد منبه"
                            nextAlarm.style == AlarmStyle.NOTIFY -> "إشعار قادم"
                            nextAlarm.id.startsWith("timer_") -> "تنبيه المؤقّت"
                            else -> "المنبه القادم"
                        },
                        accent = SixthPalette.Blue,
                        icon = Icons.Rounded.Alarm,
                    )
                    if (nextAlarm != null) {
                        NextAlarmCountdownText(triggerAtMs = nextAlarm.triggerAtMs, accent = SixthPalette.Emerald)
                    }
                }

                Spacer(Modifier.height(14.dp))

                if (nextAlarm != null) {
                    val alarmTime = TimeFormat.fromEpochMs(nextAlarm.triggerAtMs)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(TimeFormat.bidiLtr(TimeFormat.formatClock(nextAlarm.triggerAtMs)), style = SixthType.HeroKpi)
                            Text(when (alarmTime.toLocalDate()) {
                                nowMinute.toLocalDate() -> "اليوم · توقيت بغداد"
                                nowMinute.toLocalDate().plusDays(1) -> "غداً · توقيت بغداد"
                                else -> TimeFormat.formatArabicDate(alarmTime.toLocalDate())
                            }, style = SixthType.Meta, color = SixthPalette.TextSecondary)
                        }
                        AlarmDial(alarmTime)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = nextAlarm.label,
                        style = SixthType.CardTitle,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = SixthPalette.TextSecondary, modifier = Modifier.size(14.dp))
                        Text(if (nextAlarm.style == AlarmStyle.NOTIFY) "إشعار فقط" else nextAlarm.ringtone.titleAr,
                            style = SixthType.Micro)
                    }

                    Spacer(Modifier.height(18.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecondaryButton(
                            text = "معاينة",
                            icon = Icons.Rounded.PlayArrow,
                            iconTint = SixthPalette.Blue,
                            onClick = {
                                haptics.tick()
                                actions.previewRingtone(nextAlarm.ringtone)
                                previewOccurrence = nextAlarm
                            },
                            modifier = Modifier.weight(1f),
                        )
                        PrimaryButton(
                            text = "اختبار ١٠ث",
                            icon = Icons.Rounded.NotificationsActive,
                            onClick = {
                                haptics.confirm()
                                actions.scheduleLockScreenTestAlarm()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    Text("لا يوجد منبه قادم مفعّل حالياً", style = SixthType.Meta)
                }
            }
        }

        // Auto-Collapsing Readiness Card (Compact Emerald Bar when ready)
        item(key = "readiness_card") {
            val cardAccent = if (readiness.allReady) SixthPalette.Emerald else SixthPalette.Amber
            Level1Card(
                contentPadding = PaddingValues(14.dp),
                modifier = Modifier.animateContentSize(spring(dampingRatio = 0.8f, stiffness = 380f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .tactileClickable {
                            haptics.tick()
                            readinessExpanded = !readinessExpanded
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SquircleIconBadge(
                        icon = if (readiness.allReady) Icons.Rounded.Verified else Icons.Rounded.WarningAmber,
                        accent = cardAccent,
                        size = 34.dp,
                        iconSize = 18.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (readiness.allReady) {
                                "محرك المنبهات جاهز للعمل فوق شاشة القفل"
                            } else {
                                "جاهزية المنبه — يحتاج تفعيل أذونات"
                            },
                            style = SixthType.Body,
                            color = if (readiness.allReady) SixthPalette.Emerald else SixthPalette.Amber,
                        )
                        if (!readinessExpanded && readiness.allReady) {
                            Text("اضغط للتفاصيل أو تجربة المنبه", style = SixthType.Micro)
                        }
                    }
                    Icon(
                        imageVector = if (readinessExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = SixthPalette.TextSecondary,
                    )
                }

                if (readinessExpanded) {
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReadinessRow(
                            icon = Icons.Rounded.Layers,
                            title = "الظهور فوق التطبيقات الأخرى (مهم)",
                            ok = readiness.overlayOk,
                            onFix = {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            Uri.parse("package:${context.packageName}"),
                                        ),
                                    )
                                }
                            },
                        )
                        ReadinessRow(
                            icon = Icons.Rounded.NotificationsActive,
                            title = "الإشعارات",
                            ok = readiness.notificationsOk,
                            onFix = {
                                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(
                                    Settings.EXTRA_APP_PACKAGE,
                                    context.packageName,
                                )
                                runCatching { context.startActivity(intent) }
                            },
                        )
                        ReadinessRow(
                            icon = Icons.Rounded.Schedule,
                            title = "المنبهات الدقيقة",
                            ok = readiness.exactAlarmsOk,
                            onFix = {
                                if (Build.VERSION.SDK_INT >= 31) {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                                .setData(Uri.parse("package:${context.packageName}")),
                                        )
                                    }
                                }
                            },
                        )
                        ReadinessRow(
                            icon = Icons.Rounded.LockOpen,
                            title = "شاشة المنبه فوق القفل",
                            ok = readiness.fullScreenIntentOk,
                            onFix = {
                                if (Build.VERSION.SDK_INT >= 34) {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                                                .setData(Uri.parse("package:${context.packageName}")),
                                        )
                                    }
                                }
                            },
                        )
                        ReadinessRow(
                            icon = Icons.Rounded.BatteryChargingFull,
                            title = "استثناء توفير البطارية",
                            ok = readiness.batteryUnrestrictedOk,
                            onFix = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                                            .setData(Uri.parse("package:${context.packageName}")),
                                    )
                                }
                            },
                        )
                        ReadinessRow(
                            icon = Icons.AutoMirrored.Rounded.VolumeUp,
                            title = "صوت المنبهات (${TimeFormat.formatPercent(readiness.alarmVolumePercent)})",
                            ok = readiness.volumeOk,
                            onFix = {
                                runCatching { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }
                            },
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "هاتف Infinix Zero 40 (أندرويد 15): فعّل «الظهور فوق التطبيقات» و«استثناء توفير البطارية» ليرنّ منبه الـ10 ثوانٍ فوق أي تطبيق.",
                        style = SixthType.Micro,
                    )
                    Spacer(Modifier.height(12.dp))
                    PrimaryButton(
                        text = "اختبار منبه ١٠ ثوانٍ فوق الشاشة",
                        icon = Icons.Rounded.NotificationsActive,
                        onClick = {
                            haptics.confirm()
                            actions.scheduleLockScreenTestAlarm()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Custom Alarms Section
        item(key = "custom_alarms_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("منبهاتي المخصصة", style = SixthType.SectionTitle)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(SixthPalette.Blue)
                        .tactileClickable { showAddCustomAlarm = true }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = SixthPalette.ZenAbyss, modifier = Modifier.size(16.dp))
                    Text("منبه جديد", style = SixthType.Micro, color = SixthPalette.ZenAbyss)
                }
            }
        }

        if (state.customAlarms.isEmpty()) {
            item(key = "custom_alarms_empty") {
                Level1Card(contentPadding = PaddingValues(16.dp)) {
                    Text("لا توجد منبهات مخصصة. اضغط «+ منبه جديد» لإضافة منبه إضافي.", style = SixthType.Meta)
                }
            }
        } else {
            items(state.customAlarms, key = { "custom_${it.id}" }) { alarm ->
                Level1Card(
                    modifier = Modifier.tactileClickable { editingCustomAlarm = alarm },
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = TimeFormat.bidiLtr(alarm.hhmm),
                                style = SixthType.AlarmRowClock,
                                color = if (alarm.enabled) SixthPalette.TextPrimary else SixthPalette.TextMuted,
                            )
                            Text(
                                text = alarm.label.ifBlank { "منبه مخصص" },
                                style = SixthType.Meta,
                            )
                        }
                        IconButton(onClick = { deletingCustomAlarm = alarm }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف", tint = SixthPalette.TextMuted, modifier = Modifier.size(18.dp))
                        }
                        Switch(
                            checked = alarm.enabled,
                            onCheckedChange = {
                                haptics.tick()
                                actions.upsertCustomAlarm(alarm.copy(enabled = it))
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = SixthPalette.Blue),
                        )
                    }
                }
            }
        }

        // Schedule Alarms Header & Recessed Switch
        item(key = "schedule_alarms_header") {
            Column(
                modifier = Modifier.padding(top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("منبهات الجدول", style = SixthType.SectionTitle)
                SegmentedPillBar(
                    options = listOf(0 to "دوام", 1 to "عطلة"),
                    selected = scheduleTab,
                    onSelect = { scheduleTab = it },
                )
            }
        }

        // Apple-Clock-style Schedule Alarm Rows
        items(blockAlarms, key = { "blk_${scheduleTab}_${it.id}" }) { item ->
            val isFull = item.setting.style == AlarmStyle.FULL
            Level1Card(
                modifier = Modifier.tactileClickable {
                    haptics.tick()
                    editingBlockAlarm = item
                },
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = TimeFormat.bidiLtr(item.hhmm),
                                style = SixthType.AlarmRowClock,
                                color = if (item.setting.enabled) SixthPalette.TextPrimary else SixthPalette.TextMuted,
                            )
                            Text(
                                text = buildString {
                                    append(if (isFull) "رنين كامل" else "إشعار")
                                    if (item.setting.puzzle) append(" · لغز")
                                },
                                style = SixthType.Micro,
                                color = if (isFull && item.setting.enabled) SixthPalette.Amber else SixthPalette.TextMuted,
                            )
                        }
                        Text(
                            text = item.title,
                            style = SixthType.Meta,
                            color = if (item.setting.enabled) SixthPalette.TextSecondary else SixthPalette.TextMuted,
                        )
                    }
                    Switch(
                        checked = item.setting.enabled,
                        onCheckedChange = { enabled ->
                            haptics.tick()
                            actions.setBlockAlarmSetting(item.id, item.setting.copy(enabled = enabled))
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = SixthPalette.Blue),
                    )
                }
            }
        }
    }
    }

    // Edit Block Alarm BottomSheet
    if (editingBlockAlarm != null) {
        val item = editingBlockAlarm!!
        var style by remember(item.id) { mutableStateOf(item.setting.style) }
        var ringtone by remember(item.id) { mutableStateOf(item.setting.ringtone) }
        var puzzle by remember(item.id) { mutableStateOf(item.setting.puzzle) }

        ModalBottomSheet(
            onDismissRequest = {
                actions.stopRingtonePreview()
                editingBlockAlarm = null
            },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SixthPalette.Level2Hero,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("${TimeFormat.bidiLtr(item.hhmm)} · ${item.title}", style = SixthType.SectionTitle)
                SegmentedPillBar(
                    options = listOf(AlarmStyle.FULL to "رنين كامل", AlarmStyle.NOTIFY to "إشعار"),
                    selected = style,
                    onSelect = { style = it },
                )
                Text("نغمة الرنين", style = SixthType.Micro)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (rt in Ringtone.entries) {
                        val sel = rt == ringtone
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (sel) SixthPalette.Blue.copy(alpha = 0.16f) else SixthPalette.RecessedSurface)
                                .tactileClickable {
                                    ringtone = rt
                                    actions.previewRingtone(rt)
                                }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(rt.titleAr, style = SixthType.Body, color = if (sel) SixthPalette.Blue else SixthPalette.TextPrimary)
                            Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "معاينة", tint = SixthPalette.TextSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SixthPalette.RecessedSurface)
                        .tactileClickable { puzzle = !puzzle }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = puzzle, onCheckedChange = { puzzle = it })
                    Text("لغز حسابي لإيقاف المنبه", style = SixthType.Body)
                }
                PrimaryButton(
                    text = "حفظ إعدادات المنبه",
                    onClick = {
                        actions.stopRingtonePreview()
                        actions.setBlockAlarmSetting(item.id, item.setting.copy(style = style, ringtone = ringtone, puzzle = puzzle))
                        editingBlockAlarm = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    // Add / Edit Custom Alarm BottomSheet
    if (showAddCustomAlarm || editingCustomAlarm != null) {
        val existing = editingCustomAlarm
        var hhmm by remember(existing?.id) { mutableStateOf(existing?.hhmm ?: "06:30") }
        var label by remember(existing?.id) { mutableStateOf(existing?.label ?: "") }
        var ringtone by remember(existing?.id) { mutableStateOf(existing?.ringtone ?: Ringtone.FOCUS_BELL) }
        var days by remember(existing?.id) { mutableStateOf(existing?.days ?: setOf(1, 2, 3, 4, 5, 6, 7)) }
        var puzzle by remember(existing?.id) { mutableStateOf(existing?.puzzle ?: false) }

        ModalBottomSheet(
            onDismissRequest = {
                actions.stopRingtonePreview()
                showAddCustomAlarm = false
                editingCustomAlarm = null
            },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SixthPalette.Level2Hero,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(if (existing == null) "إضافة منبه مخصص" else "تعديل المنبه", style = SixthType.SectionTitle)
                SixthTextField(value = hhmm, onValueChange = { hhmm = it }, label = "وقت المنبه (HH:MM)")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("04:45", "05:00", "13:00", "16:30", "20:30"), key = { it }) { preset ->
                        val active = hhmm == preset
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) SixthPalette.Blue.copy(alpha = 0.22f) else SixthPalette.RecessedSurface)
                                .tactileClickable {
                                    haptics.tick()
                                    hhmm = preset
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(TimeFormat.bidiLtr(preset), style = SixthType.Micro, color = if (active) SixthPalette.Blue else SixthPalette.TextSecondary)
                        }
                    }
                }
                SixthTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = "عنوان المنبه",
                    placeholder = "مثال: مراجعة الأخطاء",
                )
                Text("أيام التكرار", style = SixthType.Micro)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for ((iso, shortName) in TimeFormat.SHORT_DAYS_BY_ISO) {
                        val active = iso in days
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) SixthPalette.Blue else SixthPalette.RecessedSurface)
                                .tactileClickable { days = if (active) days - iso else days + iso }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(shortName.take(2), style = SixthType.Micro, color = if (active) SixthPalette.ZenAbyss else SixthPalette.TextSecondary)
                        }
                    }
                }
                Text("نغمة الرنين", style = SixthType.Micro)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (rt in Ringtone.entries) {
                        val sel = rt == ringtone
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (sel) SixthPalette.Blue.copy(alpha = 0.16f) else SixthPalette.RecessedSurface)
                                .tactileClickable {
                                    ringtone = rt
                                    actions.previewRingtone(rt)
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(rt.titleAr, style = SixthType.Body, color = if (sel) SixthPalette.Blue else SixthPalette.TextPrimary)
                            Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "معاينة", tint = SixthPalette.TextSecondary, modifier = Modifier.size(17.dp))
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SixthPalette.RecessedSurface)
                        .tactileClickable { puzzle = !puzzle }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = puzzle, onCheckedChange = { puzzle = it })
                    Text("لغز حسابي عند الإيقاف", style = SixthType.Body)
                }
                PrimaryButton(
                    text = "حفظ المنبه",
                    enabled = TimeFormat.parseHhMm(hhmm) != null && days.isNotEmpty(),
                    onClick = {
                        actions.stopRingtonePreview()
                        val mins = TimeFormat.parseHhMm(hhmm) ?: return@PrimaryButton
                        actions.upsertCustomAlarm(
                            CustomAlarm(
                                id = existing?.id ?: "cst_${UUID.randomUUID().toString().take(8)}",
                                hhmm = TimeFormat.formatMinOfDay(mins),
                                label = label.trim().ifBlank { "منبه مخصص" },
                                category = existing?.category ?: AlarmCategory.CUSTOM,
                                ringtone = ringtone,
                                days = days,
                                enabled = existing?.enabled ?: true,
                                puzzle = puzzle,
                            ),
                        )
                        showAddCustomAlarm = false
                        editingCustomAlarm = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (deletingCustomAlarm != null) {
        val target = deletingCustomAlarm!!
        ConfirmActionDialog(
            title = "حذف المنبه؟",
            message = "هل تريد حذف منبه «${target.label}» (${target.hhmm})؟",
            confirmLabel = "حذف",
            onConfirm = {
                actions.deleteCustomAlarm(target.id)
                deletingCustomAlarm = null
            },
            onDismiss = { deletingCustomAlarm = null },
            isDestructive = true,
        )
    }
}

@Composable
fun NextAlarmCountdownText(
    triggerAtMs: Long,
    accent: Color,
) {
    val nowMs by rememberTickerMs(enabled = true, periodMs = 1000L)
    val remaining = (triggerAtMs - nowMs).coerceAtLeast(0L)
    val text = when {
        remaining < 60_000L -> "بعد ${(remaining + 999L) / 1000L}ث"
        remaining >= 86_400_000L -> TimeFormat.formatDaysAr((remaining / 86_400_000L).toInt())
        else -> "بعد ${TimeFormat.formatDurationAr(((remaining + 59_999L) / 60_000L).toInt())}"
    }
    StatusCapsule(text = text, accent = accent)
}

@Composable
private fun ReadinessRow(
    icon: ImageVector,
    title: String,
    ok: Boolean,
    onFix: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SixthPalette.RecessedSurface)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (ok) SixthPalette.Emerald else SixthPalette.Amber,
            modifier = Modifier.size(18.dp),
        )
        Text(title, style = SixthType.Body, modifier = Modifier.weight(1f))
        if (ok) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SixthPalette.Emerald, modifier = Modifier.size(18.dp))
        } else {
            TextButton(onClick = onFix, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                Text("تفعيل", style = SixthType.Micro, color = SixthPalette.Amber)
            }
        }
    }
}
