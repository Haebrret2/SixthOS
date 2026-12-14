package com.sixthos.app.ui.today

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.WbTwilight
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sixthos.app.alarm.ReadinessStatus
import com.sixthos.app.data.AppState
import com.sixthos.app.data.DayTier
import com.sixthos.app.data.Repository
import com.sixthos.app.data.Seed
import com.sixthos.app.data.TaskCategory
import com.sixthos.app.data.TaskDef
import com.sixthos.app.data.TaskProgress
import com.sixthos.app.data.TaskStatus
import com.sixthos.app.data.TimerMode
import com.sixthos.app.domain.CompleteResult
import com.sixthos.app.domain.StageState
import com.sixthos.app.domain.StateEngine
import com.sixthos.app.domain.TimeFormat
import com.sixthos.app.ui.AppActions
import com.sixthos.app.ui.components.AtmosphericBackdrop
import com.sixthos.app.ui.components.AnimatedProgressTrack
import com.sixthos.app.ui.components.CategoryVisuals
import com.sixthos.app.ui.components.ConfirmActionDialog
import com.sixthos.app.ui.components.HeroSpecularCard
import com.sixthos.app.ui.components.LiveSyncedClockPill
import com.sixthos.app.ui.components.PrimaryButton
import com.sixthos.app.ui.components.SecondaryButton
import com.sixthos.app.ui.components.SegmentedPillBar
import com.sixthos.app.ui.components.SquircleIconBadge
import com.sixthos.app.ui.components.StatusCapsule
import com.sixthos.app.ui.components.pressScale
import com.sixthos.app.ui.components.rememberHaptics
import com.sixthos.app.ui.components.rememberTickerMs
import com.sixthos.app.ui.components.tactileClickable
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType
import java.time.LocalDateTime

/**
 * SixthOS v3.0 — Single-Task Psychological Focus Stage (المهمة الواحدة).
 * Engineered for zero cognitive overload, effortless 1-tap behavioral scenarios
 * (Complete Early -> Next, Skip/Ignore -> Next, Auto-Expire -> Next, +10m Extend),
 * and Infinix Zero 40 (6.78" Curved AMOLED 20.5:9) thumb-zone ergonomics.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    state: AppState,
    nowMinute: LocalDateTime,
    readiness: ReadinessStatus,
    actions: AppActions,
    onOpenSettings: () -> Unit,
    onOpenAlarmsTab: () -> Unit,
    zenModeOpen: Boolean,
    onSetZenModeOpen: (Boolean) -> Unit,
) {
    val haptics = rememberHaptics()
    val today = nowMinute.toLocalDate()
    val nowMin = TimeFormat.minOfDay(nowMinute)
    val effectiveTier = remember(state.dayTier, state.tasks, state.templateOverride, today, nowMin) {
        StateEngine.resolveEffectiveTier(state, today, nowMin)
    }
    val tierGoal = remember(effectiveTier) { StateEngine.targetStudyGoalForTier(effectiveTier) }
    val tasks = remember(state.templateOverride, state.examEveMode, state.examPeriodMode, state.monthExams, state.dayTier, effectiveTier, today) {
        StateEngine.todayTasks(state, today, nowMin)
    }
    val upcomingExam = remember(state.monthExams, state.examPeriodMode, today) {
        if (state.examPeriodMode) StateEngine.nextUpcomingExam(state, today) else null
    }
    val examPeriodActive = upcomingExam != null
    val stage = remember(state, nowMinute) { StateEngine.resolveStage(state, nowMinute) }
    val level = remember(state.focusXp) { StateEngine.levelInfo(state.focusXp) }

    val doneStudyCount = remember(tasks, state.tasks) {
        tasks.count { it.category == TaskCategory.STUDY && state.tasks[it.id]?.status == TaskStatus.DONE }
    }
    val doneCount = remember(tasks, state.tasks) {
        tasks.count { state.tasks[it.id]?.status == TaskStatus.DONE }
    }
    val dayProgress = (doneStudyCount.toFloat() / tierGoal.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)

    val stageAccent = when (stage) {
        is StageState.RunningTask -> CategoryVisuals.accent(stage.task.category)
        is StageState.WaitingFixedTask -> SixthPalette.Cyan
        is StageState.LockedRewardTask -> SixthPalette.Amber
        is StageState.UpcomingFirstTask -> SixthPalette.Violet
        is StageState.DayFinished -> SixthPalette.Emerald
    }

    var showQueueSheet by remember { mutableStateOf(false) }
    var showTierSheet by remember { mutableStateOf(false) }
    var showLecturePickerForTaskId by remember { mutableStateOf<String?>(null) }
    var pendingPaperConfirmTaskId by remember { mutableStateOf<String?>(null) }
    var pendingCompleteLectureId by remember { mutableStateOf<String?>(null) }

    fun handleCompleteTask(taskId: String, forceConfirmPaper: Boolean = false) {
        val outcome = actions.completeAndAdvance(taskId, forceConfirmPaper = forceConfirmPaper)
        when (outcome.result) {
            CompleteResult.OK -> {
                haptics.confirm()
                val lid = outcome.linkedLectureId
                if (lid != null && state.curriculum[lid]?.done != true) {
                    pendingCompleteLectureId = lid
                }
            }
            CompleteResult.NEEDS_PAPER -> {
                haptics.tick()
                pendingPaperConfirmTaskId = taskId
            }
            CompleteResult.LOCKED, CompleteResult.NOT_FOUND -> {
                haptics.reject()
            }
        }
    }

    if (zenModeOpen && stage is StageState.RunningTask) {
        ZenDeskOverlay(
            task = stage.task,
            timer = stage.timer,
            progress = state.tasks[stage.task.id] ?: TaskProgress(),
            onMinimize = { onSetZenModeOpen(false) },
            onTogglePause = { actions.togglePauseTimer() },
            onChangeMode = { actions.setTimerMode(it) },
            onTogglePaperCheck = { actions.setTaskPaperChecked(stage.task.id, it) },
            onCompleteTask = {
                handleCompleteTask(stage.task.id)
                if (Repository.state.value.activeTimer?.taskId != stage.task.id) {
                    onSetZenModeOpen(false)
                }
            },
            onPomodoroPhaseTick = { actions.syncPomodoroAdvance() },
            onBlockExpired = { actions.syncWithClock() },
        )
    }

    AtmosphericBackdrop(accent = stageAccent) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // TOP ZONE: Synced Internet Clock + Gamification XP Pill + Settings
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LiveSyncedClockPill(
                        onSyncedTap = { actions.notify("جاري مزامنة الساعة مع الإنترنت...") },
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatusCapsule(
                            text = "${state.focusXp} ن · م${level.level}",
                            accent = SixthPalette.Amber,
                            icon = Icons.Rounded.Bolt,
                        )
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .pressScale()
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.06f))
                                .border(0.8.dp, SixthPalette.HairlineBorder, CircleShape),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "الإعدادات",
                                tint = SixthPalette.TextSecondary,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }

                // Quiet Day Progress Line + Resilient Tier & "Re-Block From Now" Rescue Controls
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = TimeFormat.formatArabicDate(today),
                            style = SixthType.Micro,
                            color = SixthPalette.TextSecondary,
                        )
                        Text(
                            text = "هدف اليوم: ${doneStudyCount.coerceAtMost(tierGoal)} من $tierGoal كتل دراسية",
                            style = SixthType.Micro,
                            color = if (doneStudyCount >= tierGoal) SixthPalette.Emerald else SixthPalette.TextPrimary,
                        )
                    }
                    AnimatedProgressTrack(
                        progress = dayProgress,
                        accent = if (doneStudyCount >= tierGoal) SixthPalette.Emerald else stageAccent,
                        height = 5.5.dp,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val tierAccent = when (effectiveTier) {
                            DayTier.TIER_C -> SixthPalette.Emerald
                            DayTier.TIER_B -> SixthPalette.Cyan
                            else -> SixthPalette.Blue
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(tierAccent.copy(alpha = 0.12f))
                                .border(0.8.dp, tierAccent.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
                                .tactileClickable {
                                    haptics.tick()
                                    showTierSheet = true
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = StateEngine.tierBadgeLabelAr(effectiveTier, state.dayTier == DayTier.AUTO),
                                style = SixthType.Micro,
                                color = tierAccent,
                            )
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(SixthPalette.Level1Card)
                                .border(0.8.dp, SixthPalette.HairlineStrong, RoundedCornerShape(12.dp))
                                .tactileClickable {
                                    haptics.confirm()
                                    actions.reblockDayFromNow()
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = SixthPalette.TextPrimary,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = "أعد ترتيب يومي",
                                style = SixthType.Micro,
                                color = SixthPalette.TextPrimary,
                            )
                        }
                    }
                }

                // Exam Period Mode Isolation Banner (Islamic / Biology / English)
                if (upcomingExam != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(SixthPalette.Blue.copy(alpha = 0.12f))
                            .border(0.8.dp, SixthPalette.Blue.copy(alpha = 0.30f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.School,
                            contentDescription = null,
                            tint = SixthPalette.Blue,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "امتحانك القادم: ${upcomingExam.subject} (${upcomingExam.dateLabel})",
                                style = SixthType.Micro,
                                color = SixthPalette.TextPrimary,
                            )
                            Text(
                                text = "الكتل الحالية لا تُحتسب ضمن الخطة الكبرى",
                                style = SixthType.Micro,
                                color = SixthPalette.Blue,
                            )
                        }
                    }
                }

                // Slim Readiness Pill (ONLY shown if overlay/alarm permissions need action)
                if (!readiness.allReady) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(SixthPalette.Amber.copy(alpha = 0.11f))
                            .border(0.8.dp, SixthPalette.Amber.copy(alpha = 0.30f), RoundedCornerShape(14.dp))
                            .tactileClickable {
                                haptics.tick()
                                onOpenAlarmsTab()
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = SixthPalette.Amber,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = if (!readiness.overlayOk) {
                                "فعّل الظهور فوق التطبيقات ليعمل منبه الـ10 ثوانٍ خارج التطبيق"
                            } else {
                                "أكمل أذونات المنبه ليعمل فوق الشاشة"
                            },
                            style = SixthType.Micro,
                            color = SixthPalette.Amber,
                            modifier = Modifier.weight(1f),
                        )
                        Text("تفعيل", style = SixthType.Micro, color = SixthPalette.Amber)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // CENTER STAGE: ONLY ONE SINGLE TASK AT A TIME (Zero wall of 15 tasks!)
            AnimatedContent(
                targetState = stage,
                transitionSpec = {
                    (slideInHorizontally(spring(dampingRatio = 0.85f, stiffness = 360f)) { it / 4 } +
                        fadeIn() + scaleIn(initialScale = 0.96f)) togetherWith
                        (slideOutHorizontally { -it / 4 } + fadeOut())
                },
                label = "singleTaskStage",
            ) { currentStage ->
                when (currentStage) {
                    is StageState.RunningTask -> {
                        val task = currentStage.task
                        val progress = state.tasks[task.id] ?: TaskProgress()
                        val linked = progress.linkedLectureId?.let { Seed.findLecture(it) }
                        val accent = CategoryVisuals.accent(task.category)
                        val isPaused = currentStage.timer.pausedAtMs != null

                        HeroSpecularCard(accent = accent, contentPadding = PaddingValues(22.dp)) {
                            // Category Pill + Step Indicator + Zen Fullscreen icon
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                StatusCapsule(
                                    text = CategoryVisuals.labelAr(task.category),
                                    accent = accent,
                                    icon = CategoryVisuals.icon(task.category),
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "${currentStage.stepNumber} / ${currentStage.totalSteps}",
                                        style = SixthType.Micro,
                                        color = SixthPalette.TextMuted,
                                    )
                                    IconButton(
                                        onClick = {
                                            haptics.tick()
                                            onSetZenModeOpen(true)
                                        },
                                        modifier = Modifier
                                            .pressScale()
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.White.copy(alpha = 0.06f)),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.OpenInFull,
                                            contentDescription = "ملء الشاشة",
                                            tint = SixthPalette.TextSecondary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(14.dp))

                            // Clean, Bold Task Title (no clipping!)
                            Text(
                                text = task.title,
                                style = SixthType.ScreenTitle,
                            )
                            if (task.hint.isNotBlank() && !(task.category == TaskCategory.STUDY && examPeriodActive)) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = task.hint,
                                    style = SixthType.Micro,
                                    color = SixthPalette.TextSecondary,
                                )
                            }

                            // Optional 1-tap Lecture Linker (ONLY outside exam period mode!)
                            if (task.category == TaskCategory.STUDY && !examPeriodActive) {
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White.copy(alpha = 0.05f))
                                        .border(0.8.dp, SixthPalette.HairlineBorder, RoundedCornerShape(12.dp))
                                        .tactileClickable {
                                            haptics.tick()
                                            showLecturePickerForTaskId = task.id
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoStories,
                                        contentDescription = null,
                                        tint = if (linked != null) Color(linked.first.colorHex) else SixthPalette.TextSecondary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = if (linked != null) {
                                            "${linked.first.name} · ${linked.second.title}"
                                        } else {
                                            "اختر المحاضرة التي تدرسها الآن"
                                        },
                                        style = SixthType.Micro,
                                        color = if (linked != null) SixthPalette.TextPrimary else SixthPalette.TextSecondary,
                                    )
                                }
                            } else if (task.category == TaskCategory.STUDY && examPeriodActive) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "تحضير مستقل للامتحان — لا يغيّر تقدّم الخطة الكبرى",
                                    style = SixthType.Micro,
                                    color = SixthPalette.TextSecondary,
                                )
                            }

                            Spacer(Modifier.height(20.dp))

                            // Luminous 60-Tick Precision Dial (auto-expires & swaps at 00:00)
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                ActiveTimerDial(
                                    timer = currentStage.timer,
                                    accent = accent,
                                    onPomodoroPhaseTick = { actions.syncPomodoroAdvance() },
                                    onBlockExpired = { actions.syncWithClock() },
                                    dialSize = 224.dp,
                                )
                            }

                            Spacer(Modifier.height(18.dp))

                            // Mode Switch: Full Block | Pomodoro 50/10 | 15-Min Micro-Ignition!
                            if (task.category == TaskCategory.STUDY || task.durationMin >= 40) {
                                SegmentedPillBar(
                                    options = listOf(
                                        TimerMode.BLOCK to "كاملة",
                                        TimerMode.POMODORO to "50/10",
                                        TimerMode.MICRO_15 to "شرارة ١٥د",
                                    ),
                                    selected = currentStage.timer.mode,
                                    onSelect = { actions.setTimerMode(it) },
                                )
                                Spacer(Modifier.height(14.dp))
                            }

                            // THUMB-ZONE PRIMARY ACTION: Record-time / Early Completion -> Next Task Immediately
                            PrimaryButton(
                                text = "أنجزتُها — انتقل للتالية",
                                icon = Icons.Rounded.CheckCircle,
                                accent = SixthPalette.Emerald,
                                onClick = { handleCompleteTask(task.id) },
                                modifier = Modifier.fillMaxWidth(),
                            )

                            Spacer(Modifier.height(10.dp))

                            // THUMB-ZONE ALTERNATIVE SCENARIOS: Skip/Ignore | +10m Extend | Pause
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SecondaryButton(
                                    text = "إهمال",
                                    icon = Icons.Rounded.SkipNext,
                                    iconTint = SixthPalette.TextSecondary,
                                    textColor = SixthPalette.TextSecondary,
                                    onClick = {
                                        haptics.tick()
                                        actions.skipAndAdvance(task.id)
                                    },
                                    modifier = Modifier.weight(1.1f),
                                )
                                SecondaryButton(
                                    text = "+10د",
                                    icon = Icons.Rounded.Add,
                                    iconTint = SixthPalette.Blue,
                                    onClick = {
                                        haptics.tick()
                                        actions.extendActiveTimer(10)
                                    },
                                    modifier = Modifier.weight(0.9f),
                                )
                                IconButton(
                                    onClick = {
                                        haptics.tick()
                                        actions.togglePauseTimer()
                                    },
                                    modifier = Modifier
                                        .pressScale()
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(SixthPalette.SurfaceElevated)
                                        .border(0.9.dp, SixthPalette.HairlineStrong, RoundedCornerShape(14.dp)),
                                ) {
                                    Icon(
                                        imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                        contentDescription = if (isPaused) "استئناف" else "إيقاف مؤقت",
                                        tint = if (isPaused) SixthPalette.Emerald else SixthPalette.TextPrimary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }

                    is StageState.WaitingFixedTask -> {
                        HeroSpecularCard(accent = SixthPalette.Cyan) {
                            StatusCapsule(
                                text = "وقت حر قبل موعد ثابت",
                                accent = SixthPalette.Cyan,
                                icon = Icons.Rounded.Schedule,
                            )
                            Spacer(Modifier.height(14.dp))
                            Text(currentStage.task.title, style = SixthType.ScreenTitle)
                            Spacer(Modifier.height(6.dp))
                            WaitCountdownText(
                                targetEpochMs = currentStage.startEpochMs,
                                prefix = "يبدأ بعد ",
                                accent = SixthPalette.Cyan,
                            )
                            Spacer(Modifier.height(22.dp))
                            PrimaryButton(
                                text = "ابدأ الآن مبكراً",
                                icon = Icons.Rounded.PlayArrow,
                                onClick = {
                                    haptics.confirm()
                                    actions.startTask(currentStage.task.id, shiftFollowingAlarms = false)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(10.dp))
                            SecondaryButton(
                                text = "إهمال هذه المهمة اليوم والانتقال للتالية",
                                icon = Icons.Rounded.SkipNext,
                                textColor = SixthPalette.TextSecondary,
                                iconTint = SixthPalette.TextSecondary,
                                onClick = {
                                    haptics.tick()
                                    actions.skipAndAdvance(currentStage.task.id)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    is StageState.LockedRewardTask -> {
                        HeroSpecularCard(accent = SixthPalette.Amber) {
                            StatusCapsule(
                                text = "مكافأة اليوم · كتل الدراسة ${currentStage.gate.done}/${currentStage.gate.total}",
                                accent = SixthPalette.Amber,
                                icon = Icons.Rounded.LockOpen,
                            )
                            Spacer(Modifier.height(14.dp))
                            Text(currentStage.task.title, style = SixthType.ScreenTitle)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "مخصصة كمكافأة بعد الكتل الدراسية، ويمكنك فتحها أو تخطيها الآن حسب ظرف يومك.",
                                style = SixthType.Meta,
                            )
                            Spacer(Modifier.height(22.dp))
                            PrimaryButton(
                                text = "فتح المكافأة والبدء الآن",
                                icon = Icons.Rounded.PlayArrow,
                                accent = SixthPalette.Amber,
                                onClick = {
                                    haptics.confirm()
                                    actions.unlockCyberAndStart(currentStage.task.id)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(10.dp))
                            SecondaryButton(
                                text = "إهمال وتخطّي للتالية",
                                icon = Icons.Rounded.SkipNext,
                                textColor = SixthPalette.TextSecondary,
                                iconTint = SixthPalette.TextSecondary,
                                onClick = {
                                    haptics.tick()
                                    actions.skipAndAdvance(currentStage.task.id)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    is StageState.UpcomingFirstTask -> {
                        val isMiddayBuffer = doneCount > 0 || nowMin >= 7 * 60
                        val bufAccent = if (isMiddayBuffer) SixthPalette.Emerald else SixthPalette.Violet
                        HeroSpecularCard(accent = bufAccent) {
                            StatusCapsule(
                                text = if (isMiddayBuffer) "وقت راحة حر بلا ملاحقة" else "بداية يومك القادم",
                                accent = bufAccent,
                                icon = if (isMiddayBuffer) Icons.Rounded.Schedule else Icons.Rounded.WbTwilight,
                            )
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = "المحطة القادمة: ${currentStage.task.title}",
                                style = SixthType.ScreenTitle,
                            )
                            Spacer(Modifier.height(6.dp))
                            WaitCountdownText(
                                targetEpochMs = currentStage.startEpochMs,
                                prefix = "الموعد المقترح بعد ",
                                accent = bufAccent,
                            )
                            Spacer(Modifier.height(22.dp))
                            PrimaryButton(
                                text = "ابدأ المحطة الآن",
                                icon = Icons.Rounded.PlayArrow,
                                onClick = {
                                    haptics.confirm()
                                    actions.startTask(currentStage.task.id, shiftFollowingAlarms = false)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SecondaryButton(
                                    text = "شرارة ١٥د",
                                    icon = Icons.Rounded.Bolt,
                                    iconTint = SixthPalette.Cyan,
                                    onClick = {
                                        haptics.confirm()
                                        actions.startTask(currentStage.task.id, shiftFollowingAlarms = false)
                                        actions.setTimerMode(TimerMode.MICRO_15)
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                SecondaryButton(
                                    text = "إهمال",
                                    icon = Icons.Rounded.SkipNext,
                                    iconTint = SixthPalette.TextSecondary,
                                    textColor = SixthPalette.TextSecondary,
                                    onClick = {
                                        haptics.tick()
                                        actions.skipAndAdvance(currentStage.task.id)
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    is StageState.DayFinished -> {
                        HeroSpecularCard(accent = SixthPalette.Emerald) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                SquircleIconBadge(
                                    icon = Icons.Rounded.Bedtime,
                                    accent = SixthPalette.Emerald,
                                    size = 54.dp,
                                    iconSize = 28.dp,
                                    cornerRadius = 18.dp,
                                )
                                Text("انتهت مهام اليوم بسلام", style = SixthType.ScreenTitle, textAlign = TextAlign.Center)
                                Text(
                                    text = "أنجزت ${currentStage.doneCount} مهام · +${currentStage.xpToday} نقطة تركيز",
                                    style = SixthType.Body,
                                    color = SixthPalette.Emerald,
                                )
                                WaitCountdownText(
                                    targetEpochMs = currentStage.dawnEpochMs,
                                    prefix = "الفجر القادم بعد ",
                                    accent = SixthPalette.TextSecondary,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // BOTTOM QUIET PEEK PILL: Never shows a scary list unless user explicitly taps it
            val nextUpTitle = when (stage) {
                is StageState.RunningTask -> stage.nextTask?.title
                is StageState.WaitingFixedTask -> stage.nextAfterFixed?.title
                is StageState.LockedRewardTask -> stage.nextTask?.title
                else -> null
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SixthPalette.Level1Card)
                    .border(0.8.dp, SixthPalette.HairlineBorder, RoundedCornerShape(16.dp))
                    .tactileClickable {
                        haptics.tick()
                        showQueueSheet = true
                    }
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.FastForward,
                    contentDescription = null,
                    tint = SixthPalette.TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (nextUpTitle != null) "التالية: $nextUpTitle" else "عرض جدول اليوم",
                        style = SixthType.Meta,
                        color = SixthPalette.TextPrimary,
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                    contentDescription = "جدول اليوم",
                    tint = SixthPalette.Blue,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }

    // 1-Tap Paper-Check Micro-Sheet (Zero frustrating error toasts!)
    if (pendingPaperConfirmTaskId != null) {
        val tid = pendingPaperConfirmTaskId!!
        ModalBottomSheet(
            onDismissRequest = { pendingPaperConfirmTaskId = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SixthPalette.Level2Hero,
            contentColor = SixthPalette.TextPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SquircleIconBadge(icon = Icons.Rounded.Draw, accent = SixthPalette.Emerald)
                    Column {
                        Text("تأكيد الحل بالورقة والقلم", style = SixthType.SectionTitle)
                        Text("هل طبّقت المسائل بيدك فعلاً قبل إنهاء الكتلة؟", style = SixthType.Meta)
                    }
                }
                PrimaryButton(
                    text = "نعم، حللت باليد وأنجزتها",
                    icon = Icons.Rounded.CheckCircle,
                    accent = SixthPalette.Emerald,
                    onClick = {
                        pendingPaperConfirmTaskId = null
                        handleCompleteTask(tid, forceConfirmPaper = true)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    onClick = { pendingPaperConfirmTaskId = null },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text("سأكمل الحل أولاً", style = SixthType.Body, color = SixthPalette.TextSecondary)
                }
            }
        }
    }

    // Optional Full-Day Queue Sheet (Only visible when user explicitly taps the bottom peek bar)
    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SixthPalette.Level2Hero,
            contentColor = SixthPalette.TextPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("جدول اليوم (اختياري)", style = SixthType.SectionTitle)
                Text("اضغط على أي مهمة للانتقال إليها فوراً إذا أردت تغيير الترتيب.", style = SixthType.Micro)
                LazyColumn(
                    modifier = Modifier.height(420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(tasks, key = { "q_${it.id}" }) { t ->
                        val st = state.tasks[t.id]?.status ?: TaskStatus.PENDING
                        val (effS, effE) = StateEngine.effectiveTimes(t, tasks, state.alarmShift)
                        val isCurrent = state.activeTimer?.taskId == t.id
                        val statusLabel = when {
                            isCurrent -> "الآن"
                            st == TaskStatus.DONE -> "مُنجزة"
                            st == TaskStatus.SKIPPED -> "مُهملة"
                            st == TaskStatus.EXPIRED -> "انتهى وقتها"
                            else -> "قادمة"
                        }
                        val statusColor = when {
                            isCurrent -> SixthPalette.Blue
                            st == TaskStatus.DONE -> SixthPalette.Emerald
                            st == TaskStatus.SKIPPED || st == TaskStatus.EXPIRED -> SixthPalette.TextMuted
                            else -> SixthPalette.TextSecondary
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isCurrent) SixthPalette.Blue.copy(alpha = 0.14f) else SixthPalette.RecessedSurface)
                                .border(
                                    0.8.dp,
                                    if (isCurrent) SixthPalette.Blue.copy(alpha = 0.4f) else SixthPalette.HairlineMuted,
                                    RoundedCornerShape(14.dp),
                                )
                                .tactileClickable {
                                    haptics.confirm()
                                    actions.startTask(t.id, shiftFollowingAlarms = false)
                                    showQueueSheet = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = TimeFormat.bidiLtr(TimeFormat.formatMinOfDay(effS)),
                                style = SixthType.Micro,
                                color = statusColor,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = t.title,
                                    style = SixthType.Body,
                                    color = if (st == TaskStatus.DONE || st == TaskStatus.SKIPPED || st == TaskStatus.EXPIRED) {
                                        SixthPalette.TextMuted
                                    } else {
                                        SixthPalette.TextPrimary
                                    },
                                )
                                Text(
                                    text = "${TimeFormat.formatTimeRange(effS, effE)} · $statusLabel",
                                    style = SixthType.Micro,
                                    color = statusColor,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Quick Lecture Picker Sheet for Study Tasks
    if (showLecturePickerForTaskId != null) {
        val tid = showLecturePickerForTaskId!!
        val currentLinked = state.tasks[tid]?.linkedLectureId
        val undoneLectures = remember(state.curriculum, state.arabicOptionalIncluded) {
            Seed.SUBJECTS.flatMap { subj ->
                subj.lectures.filter { lec ->
                    state.curriculum[lec.id]?.done != true &&
                        (subj.id != "ar" || !lec.optional || state.arabicOptionalIncluded)
                }.map { subj to it }
            }
        }
        ModalBottomSheet(
            onDismissRequest = { showLecturePickerForTaskId = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SixthPalette.Level2Hero,
            contentColor = SixthPalette.TextPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("اختر المحاضرة الحالية", style = SixthType.SectionTitle)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(undoneLectures.take(16), key = { it.second.id }) { (subj, lec) ->
                        val selected = currentLinked == lec.id
                        Column(
                            modifier = Modifier
                                .width(190.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) SixthPalette.Blue.copy(alpha = 0.16f) else SixthPalette.RecessedSurface)
                                .border(
                                    0.8.dp,
                                    if (selected) SixthPalette.Blue else SixthPalette.HairlineBorder,
                                    RoundedCornerShape(14.dp),
                                )
                                .tactileClickable {
                                    haptics.tick()
                                    actions.linkLectureToTask(tid, if (selected) null else lec.id)
                                    showLecturePickerForTaskId = null
                                }
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(subj.name, style = SixthType.Micro, color = Color(subj.colorHex))
                            Text(lec.title, style = SixthType.Body, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }

    // Day Tier Selector BottomSheet (A / B / C / Auto)
    if (showTierSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTierSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SixthPalette.Level2Hero,
            contentColor = SixthPalette.TextPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("اختر طور طاقة يومك", style = SixthType.SectionTitle)
                Text(
                    text = "صُمم هذا النظام ليمنع انهيار الجدول: إذا تعبت أو فاتك الصباح، خفّف الطور ويبقى يومك ناجحاً ١٠٠٪.",
                    style = SixthType.Micro,
                )
                val tierOptions = listOf(
                    Triple(DayTier.AUTO, "تكيّف تلقائي ذكي (موصى به)", "يبدأ بالطور A وينتقل تلقائياً لـ B أو C إذا فاتتك بداية اليوم بلا أي تأنيب"),
                    Triple(DayTier.TIER_A, "الطور الذهبي (A) — ٣ كتل دراسية", "لأيام النشاط العالي (٩٠ دقيقة للكتلة)"),
                    Triple(DayTier.TIER_B, "طور الإنقاذ الواقعي (B) — كتلتان فقط", "إذا فاتك الصباح أو كان يومك مزدحماً (٧٥ دقيقة للكتلة)"),
                    Triple(DayTier.TIER_C, "أرضية النجاة (C) — كتلة واحدة ٤٥ دقيقة", "لأيام الإرهاق الشديد لمنع الصفر وحماية استمراريتك"),
                )
                for ((tier, title, desc) in tierOptions) {
                    val selected = state.dayTier == tier
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) SixthPalette.Blue.copy(alpha = 0.16f) else SixthPalette.RecessedSurface)
                            .border(
                                0.8.dp,
                                if (selected) SixthPalette.Blue else SixthPalette.HairlineBorder,
                                RoundedCornerShape(14.dp),
                            )
                            .tactileClickable {
                                haptics.confirm()
                                actions.setDayTier(tier)
                                showTierSheet = false
                            }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(title, style = SixthType.Body, color = if (selected) SixthPalette.Blue else SixthPalette.TextPrimary)
                        Text(desc, style = SixthType.Micro)
                    }
                }
            }
        }
    }

    // Confirm linked lecture done after finishing study block
    if (pendingCompleteLectureId != null) {
        val pair = Seed.findLecture(pendingCompleteLectureId!!)
        if (pair != null) {
            ConfirmActionDialog(
                title = "تأكيد إنجاز المحاضرة",
                message = "هل أنهيت «${pair.second.title}» بتطبيق قاعدة: ${pair.first.confirmLabel}؟",
                confirmLabel = "نعم، أنجزتها",
                onConfirm = {
                    haptics.confirm()
                    actions.toggleLectureDone(pair.second.id, true)
                    pendingCompleteLectureId = null
                },
                onDismiss = { pendingCompleteLectureId = null },
            )
        } else {
            pendingCompleteLectureId = null
        }
    }
}

@Composable
private fun WaitCountdownText(
    targetEpochMs: Long,
    prefix: String,
    accent: Color,
) {
    val nowMs by rememberTickerMs(enabled = true, periodMs = 1000L)
    val rem = (targetEpochMs - nowMs).coerceAtLeast(0L)
    Text(
        text = "$prefix${TimeFormat.bidiLtr(TimeFormat.formatCountdown(rem))}",
        style = SixthType.BentoKpi,
        color = accent,
    )
}
