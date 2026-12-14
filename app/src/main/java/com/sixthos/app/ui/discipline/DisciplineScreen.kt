package com.sixthos.app.ui.discipline

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sixthos.app.data.AppState
import com.sixthos.app.data.DayRecord
import com.sixthos.app.data.Seed
import com.sixthos.app.data.TaskCategory
import com.sixthos.app.data.TaskStatus
import com.sixthos.app.domain.StateEngine
import com.sixthos.app.domain.TimeFormat
import com.sixthos.app.ui.AppActions
import com.sixthos.app.ui.components.AnimatedMetricText
import com.sixthos.app.ui.components.AnimatedProgressTrack
import com.sixthos.app.ui.components.AtmosphericBackdrop
import com.sixthos.app.ui.components.ConfirmActionDialog
import com.sixthos.app.ui.components.HeroSpecularCard
import com.sixthos.app.ui.components.Level1Card
import com.sixthos.app.ui.components.PrimaryButton
import com.sixthos.app.ui.components.ScreenHeader
import com.sixthos.app.ui.components.SecondaryButton
import com.sixthos.app.ui.components.SixthTextField
import com.sixthos.app.ui.components.SquircleIconBadge
import com.sixthos.app.ui.components.pressScale
import com.sixthos.app.ui.components.rememberHaptics
import com.sixthos.app.ui.components.tactileClickable
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType
import java.time.LocalDateTime
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DisciplineScreen(
    state: AppState,
    nowMinute: LocalDateTime,
    actions: AppActions,
    onOpenSettings: () -> Unit,
    onJumpToToday: () -> Unit,
) {
    val haptics = rememberHaptics()
    val today = nowMinute.toLocalDate()
    val todayStr = today.toString()

    val gate = remember(state.tasks, today) { StateEngine.studyGate(state, today, TimeFormat.minOfDay(nowMinute)) }
    val tasks = remember(state.templateOverride, state.examEveMode, state.dayTier, state.activeTimer, today, nowMinute) {
        StateEngine.todayTasks(state, today, TimeFormat.minOfDay(nowMinute))
    }
    val readingTask = remember(tasks) { tasks.firstOrNull { it.category == TaskCategory.READING } }
    val cyberTask = remember(tasks) { tasks.firstOrNull { it.category == TaskCategory.CYBER } }
    val cyberLocked = remember(cyberTask, state, today) {
        cyberTask != null && StateEngine.isTaskLocked(cyberTask, state, today)
    }

    val level = remember(state.focusXp) { StateEngine.levelInfo(state.focusXp) }

    val absenceRemaining = (state.absence.maxDays - state.absence.daysUsed).coerceAtLeast(0)
    val absenceAccent = when {
        state.absence.daysUsed >= 18 -> SixthPalette.Rose
        state.absence.daysUsed >= 12 -> SixthPalette.Amber
        else -> SixthPalette.Emerald
    }
    val readingPercent = if (state.reading.targetPage <= 0) 0 else {
        ((state.reading.currentPage * 100.0) / state.reading.targetPage).roundToInt().coerceIn(0, 100)
    }

    var pendingRelapsePillarIdx by remember { mutableStateOf<Int?>(null) }
    var showLogReadingSheet by remember { mutableStateOf(false) }
    var showEditBookSheet by remember { mutableStateOf(false) }
    var showLogCyberSheet by remember { mutableStateOf(false) }
    var showHighAbsenceWarning by remember { mutableStateOf(false) }
    var showEditAbsenceSheet by remember { mutableStateOf(false) }

    AtmosphericBackdrop(accent = SixthPalette.Amber) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "disc_header") {
                ScreenHeader(
                    kicker = "بناء العادات والالتزام",
                    title = "عاداتك وتقدّمك",
                    subtitle = "",
                    onOpenSettings = onOpenSettings,
                )
            }

            // Gamification Focus Level & XP Hero Card
            item(key = "focus_level_hero") {
                HeroSpecularCard(accent = SixthPalette.Amber) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            SquircleIconBadge(
                                icon = Icons.Rounded.Bolt,
                                accent = SixthPalette.Amber,
                                size = 42.dp,
                                iconSize = 22.dp,
                            )
                            Column {
                                Text("المستوى ${level.level} · ${level.titleAr}", style = SixthType.SectionTitle)
                                Text("اليوم +${state.focusXpToday} نقطة · الإجمالي ${state.focusXp}", style = SixthType.Micro)
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    AnimatedProgressTrack(
                        progress = level.progress.coerceAtLeast(0.04f),
                        accent = SixthPalette.Amber,
                        height = 6.dp,
                    )
                }
            }

            // Clean 2-Tile Summary Row: Calm Mind Streak + School Absence Guard (NO workout clutter!)
            item(key = "bento_grid") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Tile 1: الصفاء الذهني
                    BentoTile(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SquircleIconBadge(icon = Icons.Rounded.LocalFireDepartment, accent = SixthPalette.Amber, size = 34.dp, iconSize = 18.dp)
                            Text("الصفاء الذهني", style = SixthType.Micro)
                        }
                        Spacer(Modifier.height(14.dp))
                        Column {
                            AnimatedMetricText(value = "${state.streak.current} يوم", style = SixthType.BentoKpi)
                            Text("الأفضل: ${state.streak.best} يوم", style = SixthType.Micro, color = SixthPalette.TextMuted)
                        }
                    }

                    // Tile 2: رصيد الغياب
                    BentoTile(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SquircleIconBadge(icon = Icons.Rounded.School, accent = absenceAccent, size = 34.dp, iconSize = 18.dp)
                            MiniDangerMeter(used = state.absence.daysUsed, max = state.absence.maxDays, accent = absenceAccent)
                        }
                        Spacer(Modifier.height(14.dp))
                        Column {
                            AnimatedMetricText(
                                value = TimeFormat.bidiLtr("${state.absence.daysUsed}/${state.absence.maxDays}"),
                                style = SixthType.BentoKpi,
                                color = if (state.absence.daysUsed >= 18) SixthPalette.Rose else SixthPalette.TextPrimary,
                            )
                            Text("متبقٍ $absenceRemaining يوم", style = SixthType.Micro, color = SixthPalette.TextMuted)
                        }
                    }
                }
            }

        if (state.streak.resetNotice) {
            item(key = "streak_reset_notice") {
                Level1Card(contentPadding = PaddingValues(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SquircleIconBadge(icon = Icons.Rounded.Spa, accent = SixthPalette.Emerald, size = 34.dp, iconSize = 18.dp)
                        Text(
                            text = "العبرة بالاستمرار لا بالكمال. يومك الجديد يبدأ الآن.",
                            style = SixthType.Meta,
                            color = SixthPalette.TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { actions.dismissStreakNotice() }) {
                            Text("حسناً", style = SixthType.Micro, color = SixthPalette.Emerald)
                        }
                    }
                }
            }
        }

        // Calm-Mind 4 Pillars: Relapse-Only Button + Automatic Daily Achievement per Pillar!
        item(key = "calm_mind_card") {
            Level1Card {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SquircleIconBadge(icon = Icons.Rounded.LocalFireDepartment, accent = SixthPalette.Amber)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("أركان الصفاء الذهني", style = SixthType.CardTitle)
                        Text(
                            text = "يكمل اليوم تلقائياً كيوم إنجاز لكل ركن لا تضغط فيه «انتكاسة»",
                            style = SixthType.Micro,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Seed.STREAK_PILLARS.forEachIndexed { idx, pillar ->
                        val pStreak = state.streak.pillarStreaks.getOrElse(idx) { 0 }
                        val relapsed = state.streak.relapsedToday.getOrElse(idx) { false }
                        val bg by animateColorAsState(
                            targetValue = if (relapsed) SixthPalette.Rose.copy(alpha = 0.10f) else SixthPalette.RecessedSurface,
                            label = "pillarBg",
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(bg)
                                .border(
                                    0.8.dp,
                                    if (relapsed) SixthPalette.Rose.copy(alpha = 0.35f) else SixthPalette.HairlineMuted,
                                    RoundedCornerShape(14.dp),
                                )
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    text = pillar,
                                    style = SixthType.Body,
                                    color = if (relapsed) SixthPalette.TextSecondary else SixthPalette.TextPrimary,
                                )
                                Text(
                                    text = if (relapsed) {
                                        "انتكاسة اليوم · يعود العد غداً"
                                    } else {
                                        "$pStreak يوم إنجاز · مستمر اليوم ✓"
                                    },
                                    style = SixthType.Micro,
                                    color = if (relapsed) SixthPalette.Rose else SixthPalette.Emerald,
                                )
                            }
                            if (relapsed) {
                                TextButton(
                                    onClick = {
                                        haptics.tick()
                                        actions.undoRelapsePillar(idx)
                                    },
                                ) {
                                    Text("تراجع", style = SixthType.Micro, color = SixthPalette.TextSecondary)
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SixthPalette.Rose.copy(alpha = 0.14f))
                                        .border(0.8.dp, SixthPalette.Rose.copy(alpha = 0.40f), RoundedCornerShape(10.dp))
                                        .tactileClickable {
                                            haptics.tick()
                                            pendingRelapsePillarIdx = idx
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                ) {
                                    Text("انتكاسة", style = SixthType.Micro, color = SixthPalette.Rose)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Absence Guard Card with Sleek 4-Segment Capsule Progress Bar
        item(key = "absence_guard_card") {
            Level1Card {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        SquircleIconBadge(icon = Icons.Rounded.School, accent = absenceAccent)
                        Column {
                            Text("حارس الغيابات المدرسي", style = SixthType.CardTitle)
                            Text("قانون التربية العراقي · 26 يوماً = رسوب", style = SixthType.Micro)
                        }
                    }
                    IconButton(onClick = { showEditAbsenceSheet = true }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "تعديل", tint = SixthPalette.TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }

                Spacer(Modifier.height(14.dp))

                // 4-Segment Partial Lessons Indicator
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SixthPalette.RecessedSurface)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("الحصص الفائتة (كل 4 حصص = يوم)", style = SixthType.Meta, color = SixthPalette.TextPrimary)
                        Text(
                            text = TimeFormat.bidiLtr("${state.absence.partialLessons}/4"),
                            style = SixthType.Micro,
                            color = SixthPalette.Amber,
                        )
                    }
                    PartialLessonDotsIndicator(filled = state.absence.partialLessons)
                }

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SecondaryButton(
                        text = "+ حصة",
                        icon = Icons.Rounded.Add,
                        iconTint = SixthPalette.Amber,
                        onClick = {
                            haptics.tick()
                            actions.addPartialLessonAbsence()
                        },
                        modifier = Modifier.weight(1f),
                    )
                    PrimaryButton(
                        text = "+ يوم غياب",
                        accent = if (state.absence.daysUsed >= 14) SixthPalette.Rose else SixthPalette.Blue,
                        onClick = {
                            if (state.absence.daysUsed >= 14) {
                                showHighAbsenceWarning = true
                            } else {
                                haptics.confirm()
                                actions.addFullDayAbsence()
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }

                if (state.absence.log.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (entry in state.absence.log.take(3)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SixthPalette.RecessedSurface)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(entry.note, style = SixthType.Micro, color = SixthPalette.TextPrimary)
                                Text(TimeFormat.formatIsoDate(entry.date), style = SixthType.Micro)
                            }
                        }
                    }
                }
            }
        }

        // Reading Card
        item(key = "reading_card") {
            Level1Card {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        SquircleIconBadge(icon = Icons.AutoMirrored.Rounded.MenuBook, accent = SixthPalette.Pink)
                        Column {
                            Text("قراءة الكتب الهادئة", style = SixthType.CardTitle)
                            Text("${state.reading.bookName} · ص ${state.reading.currentPage}/${state.reading.targetPage}", style = SixthType.Micro)
                        }
                    }
                    IconButton(onClick = { showEditBookSheet = true }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "تعديل الكتاب", tint = SixthPalette.TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))
                AnimatedProgressTrack(
                    progress = readingPercent / 100f,
                    accent = SixthPalette.Pink,
                    height = 4.5.dp,
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (readingTask != null) {
                        SecondaryButton(
                            text = "ابدأ 50د",
                            icon = Icons.Rounded.PlayArrow,
                            iconTint = SixthPalette.Pink,
                            onClick = {
                                haptics.confirm()
                                actions.startTask(readingTask.id, false)
                                onJumpToToday()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    PrimaryButton(
                        text = "تسجيل جلسة",
                        accent = SixthPalette.Blue,
                        onClick = { showLogReadingSheet = true },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (state.reading.logs.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (log in state.reading.logs.take(3)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SixthPalette.RecessedSurface)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("${log.minutes}د حتى صفحة ${log.toPage}", style = SixthType.Micro, color = SixthPalette.TextPrimary)
                                Text(TimeFormat.formatIsoDate(log.date), style = SixthType.Micro)
                            }
                        }
                    }
                }
            }
        }

        // Cyber Security Card
        item(key = "cyber_card") {
            Level1Card {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SquircleIconBadge(
                        icon = if (cyberLocked) Icons.Rounded.Lock else Icons.Rounded.Security,
                        accent = if (cyberLocked) SixthPalette.Amber else SixthPalette.Cyan,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("الأمن السيبراني (60د)", style = SixthType.CardTitle)
                        Text(
                            text = if (cyberLocked) {
                                "مقفول حتى إتمام الكتل الدراسية (${gate.done}/${gate.total})"
                            } else {
                                "مفتوح اليوم · سجّل موضوع جلستك"
                            },
                            style = SixthType.Micro,
                            color = if (cyberLocked) SixthPalette.Amber else SixthPalette.Cyan,
                        )
                    }
                }
                if (!cyberLocked) {
                    Spacer(Modifier.height(14.dp))
                    PrimaryButton(
                        text = "تسجيل جلسة أمن سيبراني",
                        onClick = { showLogCyberSheet = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (state.cyberLogs.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (log in state.cyberLogs.take(3)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SixthPalette.RecessedSurface)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(log.topic, style = SixthType.Micro, color = SixthPalette.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Spacer(Modifier.width(8.dp))
                                Text("${log.minutes}د", style = SixthType.Micro, color = SixthPalette.Cyan)
                            }
                        }
                    }
                }
            }
        }

        // 7-Day Rhythm Bar Chart
        item(key = "history_7days_card") {
            val todayDone = tasks.count { state.tasks[it.id]?.status == TaskStatus.DONE }
            val todayPct = if (tasks.isEmpty()) 0 else ((todayDone * 100.0) / tasks.size).roundToInt()
            val todayBar = DayRecord(todayStr, todayDone, tasks.size, todayPct, state.bonusMinutesToday)
            val bars = state.history.takeLast(6) + todayBar

            Level1Card {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SquircleIconBadge(icon = Icons.Rounded.BarChart, accent = SixthPalette.Blue)
                    Column {
                        Text("إيقاع آخر 7 أيام", style = SixthType.CardTitle)
                        Text("نسبة الإنجاز اليومي", style = SixthType.Micro)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    for (rec in bars) {
                        val isToday = rec.date == todayStr
                        val frac by animateFloatAsState(
                            targetValue = rec.ratePercent.coerceIn(6, 100) / 100f,
                            animationSpec = spring(dampingRatio = 0.82f, stiffness = 240f),
                            label = "dayBar",
                        )
                        val barBrush = if (isToday) {
                            Brush.verticalGradient(listOf(SixthPalette.Cyan, SixthPalette.Blue))
                        } else {
                            Brush.verticalGradient(listOf(SixthPalette.SurfaceElevated, SixthPalette.RecessedSurface))
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                        ) {
                            Text(
                                text = TimeFormat.formatPercent(rec.ratePercent),
                                style = SixthType.Micro,
                                color = if (isToday) SixthPalette.Blue else SixthPalette.TextMuted,
                            )
                            Spacer(Modifier.height(5.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.55f)
                                    .height((66f * frac).dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(barBrush)
                                    .border(
                                        0.8.dp,
                                        if (isToday) Color.Transparent else SixthPalette.HairlineBorder,
                                        RoundedCornerShape(6.dp),
                                    ),
                            )
                            Spacer(Modifier.height(5.dp))
                            Text(
                                text = if (isToday) "اليوم" else rec.date.takeLast(2),
                                style = SixthType.Micro,
                                color = if (isToday) SixthPalette.TextPrimary else SixthPalette.TextMuted,
                            )
                        }
                    }
                }
            }
        }
    }
    }

    // Confirmations & Bottom Sheets
    if (pendingRelapsePillarIdx != null) {
        val idx = pendingRelapsePillarIdx!!
        val name = Seed.STREAK_PILLARS.getOrElse(idx) { "هذا الركن" }
        ConfirmActionDialog(
            title = "تسجيل انتكاسة؟",
            message = "هل تريد تسجيل انتكاسة في «$name»؟ سيُصفّر عداد هذا الركن فقط، وبقية الأركان تستمر طبيعياً.",
            confirmLabel = "تأكيد الانتكاسة",
            onConfirm = {
                haptics.confirm()
                actions.relapsePillar(idx)
                pendingRelapsePillarIdx = null
            },
            onDismiss = { pendingRelapsePillarIdx = null },
            isDestructive = true,
        )
    }

    if (showHighAbsenceWarning) {
        val nextDays = state.absence.daysUsed + 1
        val rem = (state.absence.maxDays - nextDays).coerceAtLeast(0)
        ConfirmActionDialog(
            title = "تحذير حارس الغيابات",
            message = "سيصبح غيابك $nextDays من ${state.absence.maxDays} — يتبقى $rem أيام فقط قبل الرسوب بالغياب (26 يوماً = رسوب تلقائي). هل أنت متأكد؟",
            confirmLabel = "نعم، تسجيل غياب",
            onConfirm = {
                haptics.confirm()
                actions.addFullDayAbsence()
                showHighAbsenceWarning = false
            },
            onDismiss = { showHighAbsenceWarning = false },
            isDestructive = true,
        )
    }

    if (showEditAbsenceSheet) {
        var daysStr by remember { mutableStateOf(state.absence.daysUsed.toString()) }
        var lessonsStr by remember { mutableStateOf(state.absence.partialLessons.toString()) }
        ModalBottomSheet(
            onDismissRequest = { showEditAbsenceSheet = false },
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
                Text("تعديل العدد الإداري", style = SixthType.SectionTitle)
                SixthTextField(value = daysStr, onValueChange = { daysStr = it }, label = "عدد أيام الغياب", keyboardType = KeyboardType.Number)
                SixthTextField(value = lessonsStr, onValueChange = { lessonsStr = it }, label = "حصص فائتة (0–3)", keyboardType = KeyboardType.Number)
                PrimaryButton(
                    text = "حفظ العدد",
                    onClick = {
                        val d = TimeFormat.normalizeDigits(daysStr).toIntOrNull() ?: state.absence.daysUsed
                        val l = TimeFormat.normalizeDigits(lessonsStr).toIntOrNull() ?: state.absence.partialLessons
                        actions.setAbsenceCounts(d, l)
                        showEditAbsenceSheet = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showLogReadingSheet) {
        var minStr by remember { mutableStateOf("50") }
        var pageStr by remember { mutableStateOf(state.reading.currentPage.toString()) }
        ModalBottomSheet(
            onDismissRequest = { showLogReadingSheet = false },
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
                Text("تسجيل جلسة قراءة", style = SixthType.SectionTitle)
                SixthTextField(value = minStr, onValueChange = { minStr = it }, label = "الدقائق المقروءة", keyboardType = KeyboardType.Number)
                SixthTextField(value = pageStr, onValueChange = { pageStr = it }, label = "وصلت إلى الصفحة", keyboardType = KeyboardType.Number)
                PrimaryButton(
                    text = "حفظ في السجل",
                    onClick = {
                        val m = TimeFormat.normalizeDigits(minStr).toIntOrNull() ?: 50
                        val p = TimeFormat.normalizeDigits(pageStr).toIntOrNull() ?: state.reading.currentPage
                        actions.logReadingSession(m, p)
                        showLogReadingSheet = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showEditBookSheet) {
        var name by remember { mutableStateOf(state.reading.bookName) }
        var targetStr by remember { mutableStateOf(state.reading.targetPage.toString()) }
        ModalBottomSheet(
            onDismissRequest = { showEditBookSheet = false },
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
                Text("بيانات الكتاب الحالي", style = SixthType.SectionTitle)
                SixthTextField(value = name, onValueChange = { name = it }, label = "اسم الكتاب")
                SixthTextField(value = targetStr, onValueChange = { targetStr = it }, label = "عدد الصفحات الكلي", keyboardType = KeyboardType.Number)
                PrimaryButton(
                    text = "حفظ الكتاب",
                    onClick = {
                        val t = TimeFormat.normalizeDigits(targetStr).toIntOrNull() ?: state.reading.targetPage
                        actions.updateReadingBook(name, t)
                        showEditBookSheet = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showLogCyberSheet) {
        var topic by remember { mutableStateOf("") }
        var minStr by remember { mutableStateOf("60") }
        ModalBottomSheet(
            onDismissRequest = { showLogCyberSheet = false },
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
                Text("تسجيل جلسة أمن سيبراني", style = SixthType.SectionTitle)
                SixthTextField(value = topic, onValueChange = { topic = it }, label = "موضوع جلسة اليوم")
                SixthTextField(value = minStr, onValueChange = { minStr = it }, label = "المدة بالدقائق", keyboardType = KeyboardType.Number)
                PrimaryButton(
                    text = "حفظ الجلسة",
                    onClick = {
                        val m = TimeFormat.normalizeDigits(minStr).toIntOrNull() ?: 60
                        actions.logCyberSession(topic, m)
                        showLogCyberSheet = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * Calm monochrome architectural Bento tile — zero colored neon borders!
 */
@Composable
private fun BentoTile(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .heightIn(min = 138.dp)
            .pressScale()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF131A2B), SixthPalette.Level1Card)))
            .border(0.8.dp, SixthPalette.HairlineBorder, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        content = content,
    )
}

@Composable
private fun MiniDangerMeter(used: Int, max: Int, accent: Color) {
    val ratio by animateFloatAsState(
        targetValue = (used.toFloat() / max.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 220f),
        label = "dangerMeter",
    )
    Canvas(modifier = Modifier.size(28.dp)) {
        val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
        drawArc(Color(0xFF232836), -90f, 360f, false, style = stroke)
        if (ratio > 0f) {
            drawArc(accent, -90f, 360f * ratio, false, style = stroke)
        }
    }
}

/**
 * Sleek 4-segment horizontal capsule bar for 0..3 / 4 partial missed lessons.
 */
@Composable
private fun PartialLessonDotsIndicator(filled: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until 4) {
            val active = i < filled
            val segColor by animateColorAsState(
                targetValue = if (active) SixthPalette.Amber else SixthPalette.SurfaceElevated,
                label = "partialSeg",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(7.dp)
                    .clip(CircleShape)
                    .background(segColor),
            )
        }
    }
}
