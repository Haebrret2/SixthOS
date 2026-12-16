package com.sixthos.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sixthos.app.alarm.AlarmScheduler
import com.sixthos.app.data.ActiveTimer
import com.sixthos.app.data.PomoPhase
import com.sixthos.app.data.Repository
import com.sixthos.app.data.SaveStatus
import com.sixthos.app.data.TimerMode
import com.sixthos.app.domain.StateEngine
import com.sixthos.app.domain.StudyCompanion
import com.sixthos.app.domain.TimeFormat
import com.sixthos.app.ui.alarms.AlarmsScreen
import com.sixthos.app.ui.components.CategoryVisuals
import com.sixthos.app.ui.components.SquircleIconBadge
import com.sixthos.app.ui.components.rememberHaptics
import com.sixthos.app.ui.components.rememberMinuteClock
import com.sixthos.app.ui.components.rememberTickerMs
import com.sixthos.app.ui.components.tactileClickable
import com.sixthos.app.ui.curriculum.CurriculumScreen
import com.sixthos.app.ui.discipline.DisciplineScreen
import com.sixthos.app.ui.settings.SettingsSheet
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType
import com.sixthos.app.ui.today.TodayScreen
import kotlinx.coroutines.launch

enum class AppTab(val titleAr: String, val icon: ImageVector) {
    TODAY("الآن", Icons.Rounded.Bolt),
    CURRICULUM("المنهج", Icons.Rounded.AutoStories),
    DISCIPLINE("عاداتك", Icons.Rounded.LocalFireDepartment),
    ALARMS("المنبهات", Icons.Rounded.Alarm),
}

@Composable
fun AppRoot(openTodaySignal: Int = 0) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val state by Repository.state.collectAsStateWithLifecycle()
    var currentTab by rememberSaveable { mutableStateOf(AppTab.TODAY) }
    var showSettings by remember { mutableStateOf(false) }
    var zenModeOpen by remember { mutableStateOf(false) }
    var readiness by remember { mutableStateOf(AlarmScheduler.checkReadiness(context)) }

    // Minute-granularity internet-synced clock + auto task transition on minute boundary & resume
    val nowMinute by rememberMinuteClock(
        onResume = {
            AlarmScheduler.syncAndScheduleAll(context)
            readiness = AlarmScheduler.checkReadiness(context)
        },
    )

    LaunchedEffect(nowMinute) {
        AlarmScheduler.syncAndScheduleAll(context)
    }

    val saveStatus by Repository.saveStatus.collectAsStateWithLifecycle()
    LaunchedEffect(saveStatus) {
        val warning = when (saveStatus) {
            SaveStatus.FAILED -> "تعذّر حفظ تقدّمك. صدّر نسخة قبل الإغلاق."
            SaveStatus.MIRROR_ONLY -> "تعذّر الحفظ الداخلي. حُفظت نسخة تلقائية فقط."
            else -> return@LaunchedEffect
        }
        if (snackbarHostState.showSnackbar(warning, actionLabel = "النسخ", duration = SnackbarDuration.Long)
            == SnackbarResult.ActionPerformed) showSettings = true
    }

    LaunchedEffect(openTodaySignal) {
        if (openTodaySignal > 0) {
            currentTab = AppTab.TODAY
        }
    }

    val actions = remember(context) {
        AppActions(
            context = context,
            onShowMessage = { msg ->
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
                }
            },
            onShowUndoableMessage = { msg, actionLabel, onAction ->
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val res = snackbarHostState.showSnackbar(
                        message = msg,
                        actionLabel = actionLabel,
                        duration = SnackbarDuration.Short,
                    )
                    if (res == SnackbarResult.ActionPerformed) {
                        onAction()
                    }
                }
            },
        )
    }

    Scaffold(
        containerColor = SixthPalette.Level0Canvas,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(16.dp),
                    containerColor = SixthPalette.Level2Hero,
                    contentColor = SixthPalette.TextPrimary,
                    actionColor = SixthPalette.Blue,
                )
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SixthPalette.NavBarSurface),
            ) {
                val activeTimer = state.activeTimer
                if (activeTimer != null && currentTab != AppTab.TODAY) {
                    val activeTask = remember(state, nowMinute) {
                        StateEngine.todayTasks(state, nowMinute.toLocalDate(), TimeFormat.minOfDay(nowMinute))
                            .firstOrNull { it.id == activeTimer.taskId }
                    }
                    if (activeTask != null) {
                        FloatingMiniTimerPill(
                            title = com.sixthos.app.ui.today.stageTitle(activeTask),
                            timer = activeTimer,
                            accent = CategoryVisuals.accent(activeTask.category),
                            icon = CategoryVisuals.icon(activeTask.category),
                            onOpenToday = {
                                haptics.tick()
                                currentTab = AppTab.TODAY
                            },
                            onOpenZen = {
                                haptics.tick()
                                currentTab = AppTab.TODAY
                                zenModeOpen = true
                            },
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.03f),
                                    Color.White.copy(alpha = 0.14f),
                                    Color.White.copy(alpha = 0.03f),
                                ),
                            ),
                        ),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (tab in AppTab.entries) {
                        val selected = tab == currentTab
                        val pillBg by animateColorAsState(
                            targetValue = if (selected) SixthPalette.Emerald.copy(alpha = 0.14f) else Color.Transparent,
                            label = "navPillBg",
                        )
                        val fg by animateColorAsState(
                            targetValue = if (selected) SixthPalette.Emerald else SixthPalette.TextMuted,
                            label = "navFg",
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .tactileClickable {
                                    if (!selected) {
                                        haptics.tick()
                                        currentTab = tab
                                    }
                                }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(52.dp)
                                    .height(28.dp)
                                    .clip(CircleShape)
                                    .background(pillBg)
                                    .border(
                                        0.8.dp,
                                        if (selected) SixthPalette.Emerald.copy(alpha = 0.30f) else Color.Transparent,
                                        CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.titleAr,
                                    tint = fg,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                            Text(text = tab.titleAr, style = SixthType.Micro, color = fg)
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(SixthPalette.Level0Canvas)
                .statusBarsPadding()
                .padding(bottom = innerPadding.calculateBottomPadding()),
        ) {
            AnimatedContent(
                targetState = currentTab,
                transitionSpec = {
                    (fadeIn(tween(200)) + scaleIn(initialScale = 0.985f, animationSpec = tween(200))) togetherWith
                        fadeOut(tween(140))
                },
                label = "tabSwitch",
            ) { tab ->
                when (tab) {
                AppTab.TODAY -> TodayScreen(
                    state = state,
                    nowMinute = nowMinute,
                    readiness = readiness,
                    actions = actions,
                    onOpenSettings = { showSettings = true },
                    onOpenAlarmsTab = { currentTab = AppTab.ALARMS },
                    zenModeOpen = zenModeOpen,
                    onSetZenModeOpen = { zenModeOpen = it },
                )
                AppTab.CURRICULUM -> CurriculumScreen(
                    state = state,
                    nowMinute = nowMinute,
                    actions = actions,
                    onOpenSettings = { showSettings = true },
                    onJumpToToday = { currentTab = AppTab.TODAY },
                )
                AppTab.DISCIPLINE -> DisciplineScreen(
                    state = state,
                    nowMinute = nowMinute,
                    actions = actions,
                    onOpenSettings = { showSettings = true },
                    onJumpToToday = { currentTab = AppTab.TODAY },
                )
                AppTab.ALARMS -> AlarmsScreen(
                    state = state,
                    nowMinute = nowMinute,
                    readiness = readiness,
                    actions = actions,
                    onOpenSettings = { showSettings = true },
                )
                }
            }
        }
    }

    if (showSettings) {
        SettingsSheet(
            state = state,
            actions = actions,
            onDismiss = { showSettings = false },
        )
    }
}

@Composable
fun FloatingMiniTimerPill(
    title: String,
    timer: ActiveTimer,
    accent: Color,
    icon: ImageVector,
    onOpenToday: () -> Unit,
    onOpenZen: () -> Unit,
) {
    val isPaused = timer.pausedAtMs != null
    val nowMs by androidx.compose.runtime.key(timer.firstFiveEndMs, timer.pausedAtMs) {
        rememberTickerMs(enabled = !isPaused, periodMs = 500L)
    }
    val effectiveNow = timer.pausedAtMs ?: nowMs
    val intro = StudyCompanion.introEnd(timer, effectiveNow)
    val targetEnd = intro ?: timer.nextBoundaryMs
    val remText = TimeFormat.formatCountdown(targetEnd - effectiveNow)
    val totalSpanMs = when {
        intro != null -> StudyCompanion.FIRST_FIVE_MS
        timer.mode == TimerMode.MICRO_15 -> (timer.blockEndMs - timer.startedAtMs).coerceAtLeast(StateEngine.MICRO_15_MS)
        timer.mode == TimerMode.POMODORO && timer.pomoPhase == PomoPhase.REST -> StateEngine.POMO_REST_MS
        timer.mode == TimerMode.POMODORO -> StateEngine.POMO_WORK_MS
        else -> (timer.blockEndMs - timer.startedAtMs).coerceAtLeast(60_000L)
    }
    val progress = (1f - ((targetEnd - effectiveNow).coerceAtLeast(0L).toFloat() / totalSpanMs.toFloat())).coerceIn(0f, 1f)
    val pillShape = RoundedCornerShape(16.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .clip(pillShape)
            .background(SixthPalette.Level2Hero)
            .border(0.8.dp, accent.copy(alpha = 0.32f), pillShape)
            .tactileClickable(onClick = onOpenToday),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SquircleIconBadge(icon = icon, accent = accent, size = 32.dp, iconSize = 17.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(title.substringAfter(": "), style = SixthType.Micro, color = SixthPalette.TextPrimary)
                Text(
                    text = if (isPaused) "متوقف مؤقتاً · $remText" else if (intro != null) "أول خمس دقائق · $remText" else "جارية الآن · $remText",
                    style = SixthType.Micro,
                    color = accent,
                )
            }
            IconButton(onClick = onOpenZen, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.OpenInFull, contentDescription = "وضع التركيز الغامر", tint = SixthPalette.TextPrimary, modifier = Modifier.size(16.dp))
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .background(Color.White.copy(alpha = 0.07f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceAtLeast(0.01f))
                    .height(2.5.dp)
                    .background(accent),
            )
        }
    }
}