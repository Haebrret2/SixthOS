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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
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
import com.sixthos.app.domain.DayReplanner
import com.sixthos.app.domain.CurriculumPlan
import com.sixthos.app.ui.curriculum.LectureProgressSheet
import com.sixthos.app.ui.AppActions
import com.sixthos.app.ui.components.AtmosphericBackdrop
import com.sixthos.app.ui.components.StudyReviewSheet
import androidx.compose.runtime.LaunchedEffect
import com.sixthos.app.ui.components.CategoryVisuals
import com.sixthos.app.ui.components.ConfirmActionDialog
import com.sixthos.app.ui.components.HeroSpecularCard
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
    val effectiveTier = remember(state, nowMinute) {
        StateEngine.resolveEffectiveTier(state, today, nowMin)
    }
    val tierGoal = remember(effectiveTier) { StateEngine.targetStudyGoalForTier(effectiveTier) }
    val tasks = remember(state, nowMinute) { StateEngine.scheduledTasks(state, today, nowMin) }

    val upcomingExam = remember(state.monthExams, state.examPeriodMode, today) {
        if (state.examPeriodMode) StateEngine.nextUpcomingExam(state, today) else null
    }
    val stage = remember(state, nowMinute) { StateEngine.resolveStage(state, nowMinute) }
    val reviewSubject = state.activeTimer?.let { state.tasks[it.taskId]?.reviewSubject }
    val examPeriodActive = upcomingExam != null || reviewSubject != null
    val scroll = rememberScrollState()
    val stageKey = when (stage) {
        is StageState.RunningTask -> "run_${stage.task.id}"
        is StageState.UpcomingFirstTask -> "next_${stage.task.id}"
        is StageState.WaitingFixedTask -> "wait_${stage.task.id}"
        is StageState.LockedRewardTask -> "locked_${stage.task.id}"
        is StageState.DayFinished -> "end"
    }
    LaunchedEffect(stageKey) {
        scroll.scrollTo(0)
        if (stage !is StageState.RunningTask && zenModeOpen) onSetZenModeOpen(false)
    }

    val doneStudyCount = remember(tasks, state.tasks) {
        tasks.count { it.category == TaskCategory.STUDY && state.tasks[it.id]?.status == TaskStatus.DONE }
    }
    val doneCount = remember(tasks, state.tasks) {
        tasks.count { state.tasks[it.id]?.status == TaskStatus.DONE }
    }
    val goalMet = doneStudyCount >= tierGoal
    val hasElapsedStudy = tasks.any {
        it.category == TaskCategory.STUDY && state.tasks[it.id]?.status == TaskStatus.EXPIRED
    }
    val rescueMinutes = remember(state, nowMinute) {
        if (stage is StageState.DayFinished && !goalMet && hasElapsedStudy && nowMin + 45 <= DayReplanner.BEDTIME) {
            StateEngine.reblockFromNow(state, nowMinute).activeTimer?.let {
                ((it.blockEndMs - it.startedAtMs) / 60_000L).toInt()
            }
        } else null
    }

    val stageAccent = when (stage) {
        is StageState.RunningTask -> CategoryVisuals.accent(stage.task.category)
        is StageState.WaitingFixedTask -> SixthPalette.Cyan
        is StageState.LockedRewardTask -> SixthPalette.Amber
        is StageState.UpcomingFirstTask -> SixthPalette.Violet
        is StageState.DayFinished -> SixthPalette.Emerald
    }

    var showReview by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var pendingSwitch by remember(stageKey) { mutableStateOf<TaskDef?>(null) }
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
                onSetZenModeOpen(false)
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
            progress = (state.tasks[stage.task.id] ?: TaskProgress()).let { if (examPeriodActive) it.copy(linkedLectureId = null) else it },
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
                .verticalScroll(scroll)
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            DayHeader(
                today = today, tier = effectiveTier, automatic = state.dayTier == DayTier.AUTO,
                done = doneStudyCount, goal = tierGoal,
                onTier = { haptics.tick(); showTierSheet = true },
                onReplan = { haptics.tick(); actions.reblockDayFromNow() },
                onSettings = onOpenSettings,
                onSync = { actions.notify("نزامن الساعة مع الإنترنت") },
            )
            // CENTER STAGE: ONLY ONE SINGLE TASK AT A TIME (Zero wall of 15 tasks!)
            AnimatedContent(
                modifier = Modifier.padding(top = 8.dp),
                targetState = stage,
                contentKey = {
                    when (it) {
                        is StageState.RunningTask -> it.task.id
                        else -> it
                    }
                },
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
                        val linked = if (examPeriodActive) null else progress.linkedLectureId?.let { Seed.findLecture(it) }
                        val accent = CategoryVisuals.accent(task.category)
                        val isPaused = currentStage.timer.pausedAtMs != null

                        HeroSpecularCard(accent = accent, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                            // Category Pill + Step Indicator + Zen Fullscreen icon
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                StatusCapsule(
                                    text = when {
                                        task.category != TaskCategory.STUDY -> CategoryVisuals.labelAr(task.category)
                                        examPeriodActive -> "مراجعة مستقلة"
                                        task.requiresPaperCheck -> "دراسة · ورقة وقلم"
                                        else -> "دراسة"
                                    },
                                    accent = accent,
                                    icon = CategoryVisuals.icon(task.category),
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        TimeFormat.formatTimeRange(
                                            TimeFormat.minOfDay(TimeFormat.fromEpochMs(currentStage.timer.startedAtMs)),
                                            TimeFormat.minOfDay(TimeFormat.fromEpochMs(currentStage.timer.blockEndMs)),
                                        ),
                                        style = SixthType.Micro,
                                    )

                                    if (!task.isFixedTime) IconButton(
                                        onClick = {
                                            haptics.tick()
                                            onSetZenModeOpen(true)
                                        },
                                        modifier = Modifier
                                            .pressScale()
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(12.dp))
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

                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = linked?.second?.title ?: task.title.substringAfter(": "),
                                style = SixthType.ScreenTitle,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (task.category != TaskCategory.STUDY && task.hint.isNotBlank()) {
                                Text(task.hint, style = SixthType.Meta, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                            }

                            // Optional 1-tap Lecture Linker (ONLY outside exam period mode!)
                            if (task.category == TaskCategory.STUDY && !examPeriodActive) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.CenterHorizontally)
                                        .clip(RoundedCornerShape(12.dp))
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
                                            val position = CurriculumPlan.bookmark(state, linked.second)
                                            if (position > 0) "${linked.first.name} · من الدقيقة $position · تغيير"
                                            else "${linked.first.name} · تغيير المحاضرة"
                                        } else {
                                            "اربط محاضرة بهذه الكتلة"
                                        },
                                        style = SixthType.Micro,
                                        color = SixthPalette.Cyan,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            } else if (task.category == TaskCategory.STUDY && examPeriodActive) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = if (upcomingExam != null && (reviewSubject == null || reviewSubject == upcomingExam.subject))
                                        "${upcomingExam.dateLabel} · خارج الخطة الكبرى" else "المراجعة مستقلة عن المنهج",
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center,
                                    style = SixthType.Micro,
                                    color = SixthPalette.TextSecondary,
                                )
                            }

                            Spacer(Modifier.height(6.dp))

                            // Luminous 60-Tick Precision Dial (auto-expires & swaps at 00:00)
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                ActiveTimerDial(
                                    timer = currentStage.timer,
                                    accent = accent,
                                    onPomodoroPhaseTick = { actions.syncPomodoroAdvance() },
                                    onBlockExpired = { actions.syncWithClock() },
                                    dialSize = 202.dp,
                                )
                            }

                            Spacer(Modifier.height(10.dp))

                            // Mode Switch: Full Block | Pomodoro 50/10 | 15-Min Micro-Ignition!
                            if (task.category == TaskCategory.STUDY) {
                                SegmentedPillBar(
                                    options = listOf(
                                        TimerMode.BLOCK to "الكتلة",
                                        TimerMode.POMODORO to TimeFormat.bidiLtr("50/10"),
                                        TimerMode.MICRO_15 to "شرارة ١٥د",
                                    ),
                                    selected = currentStage.timer.mode,
                                    onSelect = { actions.setTimerMode(it) },
                                )
                                Spacer(Modifier.height(10.dp))
                            }

                            // THUMB-ZONE PRIMARY ACTION: Record-time / Early Completion -> Next Task Immediately
                            PrimaryButton(
                                text = when {
                                    currentStage.nextTask == null -> "أنجزتُها"
                                    currentStage.nextTask.isFixedTime -> "أنجزتُها · وقت راحة"
                                    else -> "أنجزتُها وانتقل للتالية"
                                },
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
                                    text = if (task.isFixedTime) "تخطّي الدوام اليوم" else "تخطّي",
                                    icon = Icons.Rounded.SkipNext,
                                    iconTint = SixthPalette.TextSecondary,
                                    textColor = SixthPalette.TextSecondary,
                                    onClick = {
                                        haptics.tick()
                                        actions.skipAndAdvance(task.id)
                                    },
                                    modifier = Modifier.weight(1.1f),
                                )
                                if (!task.isFixedTime) SecondaryButton(
                                    text = "١٠ د",
                                    icon = Icons.Rounded.Add,
                                    iconTint = SixthPalette.Blue,
                                    onClick = {
                                        haptics.tick()
                                        actions.extendActiveTimer(10)
                                    },
                                    modifier = Modifier.weight(0.9f),
                                )
                                if (!task.isFixedTime || isPaused) IconButton(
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
                            Text(
                                "موعد ثابت · ${TimeFormat.formatTimeRange(currentStage.task.startMin, currentStage.task.endMin)}",
                                style = SixthType.Meta,
                            )
                            Spacer(Modifier.height(12.dp))

                            SecondaryButton(
                                text = "تخطّي الدوام اليوم",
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
                                text = "مكافأة اليوم · كتل الدراسة ${TimeFormat.fraction(currentStage.gate.done, currentStage.gate.total)}",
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
                                text = "تخطّي للتالية",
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
                        val start = TimeFormat.minOfDay(TimeFormat.fromEpochMs(currentStage.startEpochMs))
                        HeroSpecularCard(accent = bufAccent) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically) {
                                StatusCapsule(
                                    text = if (isMiddayBuffer) "وقت للراحة" else "قبل بداية اليوم",
                                    accent = bufAccent,
                                    icon = if (isMiddayBuffer) Icons.Rounded.Schedule else Icons.Rounded.WbTwilight,
                                )
                                Text(TimeFormat.formatTimeRange(start, start + currentStage.task.durationMin), style = SixthType.Micro)
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = currentStage.task.title.substringAfter(": "),
                                style = SixthType.ScreenTitle,
                            )
                            Spacer(Modifier.height(6.dp))
                            WaitCountdownText(
                                targetEpochMs = currentStage.startEpochMs,
                                prefix = "تبدأ بعد ",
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
                                if (currentStage.task.category == TaskCategory.STUDY) SecondaryButton(
                                    text = "شرارة ١٥د",
                                    icon = Icons.Rounded.Bolt,
                                    iconTint = SixthPalette.Cyan,
                                    onClick = {
                                        haptics.confirm()
                                        actions.startTask(currentStage.task.id, shiftFollowingAlarms = false, micro = true)
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                SecondaryButton(
                                    text = "تخطّي",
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
                                Text(if (goalMet) "حقّقت هدف الدراسة" else "انتهت مواعيد اليوم", style = SixthType.ScreenTitle, textAlign = TextAlign.Center)
                                Text(
                                    text = when {
                                        goalMet -> "أنجزت ما خطّطت له. خذ وقتك للراحة."
                                        rescueMinutes != null -> "إذا بقيت عندك طاقة، يسعك أن تدرس قبل النوم. وإن درست بعيداً عن الهاتف فسجّل ما أنجزت."
                                        doneStudyCount == 0 && hasElapsedStudy -> "لم تُسجّل دراسة بعد. إن درست بعيداً عن الهاتف يمكنك إضافتها هنا."
                                        doneStudyCount == 0 -> "غداً نبدأ بيوم جديد."
                                        else -> "سجّلت $doneStudyCount من $tierGoal. غداً نبدأ بيوم جديد."
                                    },
                                    style = SixthType.Body, textAlign = TextAlign.Center,
                                )
                                if (rescueMinutes != null) {
                                    PrimaryButton("ابدأ $rescueMinutes دقيقة الآن", icon = Icons.Rounded.PlayArrow,
                                        onClick = { actions.reblockDayFromNow() }, modifier = Modifier.fillMaxWidth())
                                }
                                if (!goalMet && hasElapsedStudy) {
                                    SecondaryButton("سجّل ما درست", onClick = { showReview = true }, modifier = Modifier.fillMaxWidth())
                                }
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

            Column {
                if (hasElapsedStudy && !goalMet &&
                    (stage is StageState.UpcomingFirstTask || stage is StageState.WaitingFixedTask)) {
                    TextButton(onClick = { showReview = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("درست بعيداً عن الهاتف؟ سجّلها هنا", style = SixthType.Meta, color = SixthPalette.Cyan)
                    }
                }
                DayTools(review = { showReview = true }, schedule = { showQueueSheet = true })
                if (upcomingExam != null && (stage !is StageState.RunningTask || stage.task.category != TaskCategory.STUDY)) {
                    Text("المراجعة القادمة · ${upcomingExam.subject} · ${upcomingExam.dateLabel}",
                        style = SixthType.Meta, color = SixthPalette.Cyan, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
                }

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
                                "راجع أذونات المنبّه ومستوى الصوت"
                            },
                            style = SixthType.Micro,
                            color = SixthPalette.Amber,
                            modifier = Modifier.weight(1f),
                        )
                        Text("مراجعة", style = SixthType.Micro, color = SixthPalette.Amber)
                    }
                }
            }
        }
    }

    if (showReview) {
        StudyReviewSheet(state, nowMinute, actions) { showReview = false }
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
                Text("اختر محطة قادمة للبدء، أو افتح السجل لتأكيد دراسة سابقة.", style = SixthType.Micro)
                LazyColumn(
                    modifier = Modifier.height(420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(tasks, key = { "q_${it.id}" }) { t ->
                        val st = state.tasks[t.id]?.status ?: TaskStatus.PENDING
                        val (effS, effE) = state.activeTimer?.takeIf { it.taskId == t.id }?.let {
                            TimeFormat.minOfDay(TimeFormat.fromEpochMs(it.startedAtMs)) to
                                TimeFormat.minOfDay(TimeFormat.fromEpochMs(it.blockEndMs))
                        } ?: StateEngine.effectiveTimes(t, tasks, state.alarmShift)
                        val isCurrent = state.activeTimer?.taskId == t.id
                        val statusLabel = when {
                            isCurrent -> "الآن"
                            st == TaskStatus.DONE -> "مُنجزة"
                            st == TaskStatus.SKIPPED -> "تخطّيتها"
                            st == TaskStatus.EXPIRED -> if (t.category == TaskCategory.STUDY) "غير مسجّلة · افتح السجل" else "انتهى وقتها"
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
                                .tactileClickable(enabled = (st == TaskStatus.PENDING && !t.isFixedTime &&
                                    (stage !is StageState.RunningTask || !stage.task.isFixedTime)) ||
                                    (st == TaskStatus.EXPIRED && t.category == TaskCategory.STUDY)) {
                                    haptics.tick()
                                    showQueueSheet = false
                                    if (st == TaskStatus.EXPIRED) showReview = true
                                    else if (stage is StageState.RunningTask) pendingSwitch = t
                                    else actions.startTask(t.id, shiftFollowingAlarms = false)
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

    pendingSwitch?.let { task ->
        ConfirmActionDialog(
            title = "تبدّل المحطة؟",
            message = "سيتوقّف المؤقّت الحالي دون تسجيل إنجاز، وتبدأ «${task.title}».",
            confirmLabel = "ابدأ المحطة الجديدة",
            onConfirm = {
                pendingSwitch = null
                actions.startTask(task.id, shiftFollowingAlarms = false)
            },
            onDismiss = { pendingSwitch = null },
        )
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
                            Text(lec.title, style = SixthType.Body)
                            val mark = CurriculumPlan.bookmark(state, lec)
                            if (mark > 0) Text("أكمل من الدقيقة $mark", style = SixthType.Micro, color = SixthPalette.Cyan)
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
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("اختر طور طاقة يومك", style = SixthType.SectionTitle)
                Text(
                    text = "اختر ما يناسب طاقتك. الطور الأخفّ يحدّ من الوقت المتبقي دون إعادة المؤقّت. غداً يعود التكيّف التلقائي.",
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

    // A block may cover only part of a long lecture. Progress needs a separate, explicit choice.
    pendingCompleteLectureId?.let { id ->
        Seed.findLecture(id)?.let { (subject, lecture) ->
            LectureProgressSheet(state, subject, lecture, actions) { pendingCompleteLectureId = null }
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
        style = SixthType.SectionTitle,
        color = accent,
    )
}
