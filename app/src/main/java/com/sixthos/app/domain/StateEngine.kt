package com.sixthos.app.domain

import androidx.compose.runtime.Immutable
import com.sixthos.app.data.AbsenceLog
import com.sixthos.app.data.ActiveTimer
import com.sixthos.app.data.AlarmShift
import com.sixthos.app.data.AppState
import com.sixthos.app.data.CyberLog
import com.sixthos.app.data.DayRecord
import com.sixthos.app.data.DayTier
import com.sixthos.app.data.LectureProgress
import com.sixthos.app.data.MistakeItem
import com.sixthos.app.data.MonthExam
import com.sixthos.app.data.PomoPhase
import com.sixthos.app.data.ReadingLog
import com.sixthos.app.data.Seed
import com.sixthos.app.data.TaskCategory
import com.sixthos.app.data.TaskDef
import com.sixthos.app.data.TaskProgress
import com.sixthos.app.data.TaskStatus
import com.sixthos.app.data.TemplateOverride
import com.sixthos.app.data.TimerMode
import com.sixthos.app.data.WeekPlan
import com.sixthos.app.time.NetworkClock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID
import kotlin.math.floor

@Immutable
data class StudyGate(
    val done: Int,
    val total: Int,
    val allDone: Boolean,
    val allPaperChecked: Boolean,
) {
    val unlocked: Boolean get() = allDone && allPaperChecked
}

@Immutable
data class FocusLevelInfo(
    val level: Int,
    val titleAr: String,
    val currentXp: Int,
    val nextLevelXp: Int,
    val progress: Float,
)

@Immutable
enum class CompleteResult {
    OK,
    NEEDS_PAPER,
    LOCKED,
    NOT_FOUND,
}

@Immutable
data class CompleteOutcome(
    val state: AppState,
    val result: CompleteResult,
    val linkedLectureId: String? = null,
    val xpGained: Int = 0,
    val savedMin: Int = 0,
    val nextTaskTitle: String? = null,
)

@Immutable
data class SkipOutcome(
    val state: AppState,
    val skippedTitle: String = "",
    val nextTaskTitle: String? = null,
)

@Immutable
data class SyncOutcome(
    val state: AppState,
    val expiredTask: TaskDef? = null,
    val enteredTask: TaskDef? = null,
)

/**
 * Single-Task Behavioral Focus Stage:
 * Only ONE state occupies the screen at any moment (Zero cognitive overload).
 */
@Immutable
sealed interface StageState {
    @Immutable
    data class RunningTask(
        val task: TaskDef,
        val timer: ActiveTimer,
        val stepNumber: Int,
        val totalSteps: Int,
        val nextTask: TaskDef?,
    ) : StageState

    @Immutable
    data class WaitingFixedTask(
        val task: TaskDef,
        val startEpochMs: Long,
        val savedMinutes: Int,
        val nextAfterFixed: TaskDef?,
    ) : StageState

    @Immutable
    data class LockedRewardTask(
        val task: TaskDef,
        val gate: StudyGate,
        val nextTask: TaskDef?,
    ) : StageState

    @Immutable
    data class UpcomingFirstTask(
        val task: TaskDef,
        val startEpochMs: Long,
    ) : StageState

    @Immutable
    data class DayFinished(
        val doneCount: Int,
        val skippedCount: Int,
        val totalCount: Int,
        val xpToday: Int,
        val savedMinutes: Int,
        val dawnEpochMs: Long,
    ) : StageState
}

object StateEngine {
    const val POMO_WORK_MS: Long = 50L * 60_000L
    const val POMO_REST_MS: Long = 10L * 60_000L
    const val MICRO_15_MS: Long = 15L * 60_000L

    private fun isResolved(status: TaskStatus?): Boolean =
        status == TaskStatus.DONE || status == TaskStatus.SKIPPED || status == TaskStatus.EXPIRED

    /** Epoch ms of the first station tomorrow (the "next dawn" the finished-day card counts down to). */
    private fun nextDayDawnEpochMs(date: LocalDate): Long {
        val nextDate = date.plusDays(1)
        val nextTasks = if (resolveTemplate(nextDate, TemplateOverride.AUTO) == TemplateOverride.WEEKEND) {
            Seed.WEEKEND_TASKS
        } else {
            Seed.WORKDAY_TASKS
        }
        val firstMin = nextTasks.firstOrNull()?.startMin ?: 330
        return TimeFormat.toEpochMs(nextDate.atTime(firstMin / 60, firstMin % 60))
    }

    /**
     * Resolves today's behavioral energy tier (A = Full 3 blocks, B = Realistic Rescue 2 blocks, C = Survival Floor 1 block).
     * Automatically downgrades guilt-free if earlier study blocks were missed!
     */
    fun resolveEffectiveTier(state: AppState, date: LocalDate, nowMin: Int): DayTier {
        if (state.dayTier != DayTier.AUTO) return state.dayTier
        val base = when (resolveTemplate(date, state.templateOverride)) {
            TemplateOverride.WEEKEND -> Seed.WEEKEND_TASKS
            else -> Seed.WORKDAY_TASKS
        }
        val studyBlocks = base.filter { it.category == TaskCategory.STUDY }
        val doneStudy = studyBlocks.count { state.tasks[it.id]?.status == TaskStatus.DONE }
        val missedStudy = studyBlocks.count {
            val st = state.tasks[it.id]?.status
            st == TaskStatus.EXPIRED || st == TaskStatus.SKIPPED || (st == null && it.endMin <= nowMin)
        }
        return when {
            doneStudy == 0 && (missedStudy >= 2 || nowMin >= 18 * 60) -> DayTier.TIER_C
            missedStudy >= 1 -> DayTier.TIER_B
            else -> DayTier.TIER_A
        }
    }

    fun targetStudyGoalForTier(tier: DayTier): Int = when (tier) {
        DayTier.TIER_C -> 1
        DayTier.TIER_B -> 2
        else -> 3
    }

    fun tierBadgeLabelAr(tier: DayTier, isAuto: Boolean): String = when (tier) {
        DayTier.TIER_A -> "طور A · الذهبي (٣ كتل)"
        DayTier.TIER_B -> if (isAuto) "طور B تلقائي · إنقاذ واقعي (كتلتان)" else "طور B · الواقعي (كتلتان)"
        DayTier.TIER_C -> if (isAuto) "طور C تلقائي · أرضية النجاة (كتلة واحدة)" else "طور C · النجاة (٤٥د)"
        DayTier.AUTO -> "تلقائي ذكي"
    }

    fun xpForTask(task: TaskDef, savedMin: Int): Int {
        val base = when (task.category) {
            TaskCategory.STUDY -> 60
            TaskCategory.READING, TaskCategory.WORKOUT, TaskCategory.CYBER -> 35
            TaskCategory.SCHOOL -> 25
            TaskCategory.ROUTINE, TaskCategory.NAP -> 15
        }
        return base + savedMin.coerceIn(0, 30)
    }

    fun levelInfo(xp: Int): FocusLevelInfo {
        val safeXp = xp.coerceAtLeast(0)
        return when {
            safeXp < 250 -> FocusLevelInfo(1, "بداية منضبطة", safeXp, 250, safeXp / 250f)
            safeXp < 650 -> FocusLevelInfo(2, "طالب مثابر", safeXp, 650, (safeXp - 250) / 400f)
            safeXp < 1300 -> FocusLevelInfo(3, "صانع تركيز", safeXp, 1300, (safeXp - 650) / 650f)
            safeXp < 2300 -> FocusLevelInfo(4, "نخبة السادس", safeXp, 2300, (safeXp - 1300) / 1000f)
            else -> FocusLevelInfo(5, "قائد استثنائي", safeXp, safeXp, 1f)
        }
    }

    fun resolveTemplate(date: LocalDate, override: TemplateOverride): TemplateOverride =
        when (override) {
            TemplateOverride.WORKDAY -> TemplateOverride.WORKDAY
            TemplateOverride.WEEKEND -> TemplateOverride.WEEKEND
            TemplateOverride.AUTO -> {
                if (date.dayOfWeek == DayOfWeek.FRIDAY || date.dayOfWeek == DayOfWeek.SATURDAY) {
                    TemplateOverride.WEEKEND
                } else {
                    TemplateOverride.WORKDAY
                }
            }
        }

    fun nextUpcomingExam(state: AppState, today: LocalDate): MonthExam? {
        val todayStr = today.toString()
        return state.monthExams.firstOrNull { !it.done && (it.date == null || it.date >= todayStr) }
    }

    fun isExamPeriodActive(state: AppState, today: LocalDate): Boolean =
        state.examPeriodMode && nextUpcomingExam(state, today) != null

    private fun migrateIfNeeded(state: AppState): AppState {
        var s = state
        val count = Seed.STREAK_PILLARS.size
        val curPillars = s.streak.pillarStreaks
        val curBest = s.streak.pillarBest
        val curRelapsed = s.streak.relapsedToday
        if (curPillars.size != count || curBest.size != count || curRelapsed.size != count) {
            val seedVal = if (curPillars.all { it == 0 } && s.streak.current > 0) s.streak.current else 0
            val pStreaks = List(count) { i -> curPillars.getOrElse(i) { seedVal } }
            val pBest = List(count) { i -> maxOf(curBest.getOrElse(i) { 0 }, pStreaks[i]) }
            val pRel = List(count) { i -> curRelapsed.getOrElse(i) { false } }
            s = s.copy(streak = s.streak.copy(pillarStreaks = pStreaks, pillarBest = pBest, relapsedToday = pRel))
        }
        if (!s.examsInitializedV31) {
            s = s.copy(
                monthExams = Seed.defaultMonthExams(),
                examPeriodMode = true,
                examsInitializedV31 = true,
            )
        }
        return s
    }

    fun todayTasks(state: AppState, date: LocalDate, nowMin: Int? = null): List<TaskDef> {
        val base = when (resolveTemplate(date, state.templateOverride)) {
            TemplateOverride.WEEKEND -> Seed.WEEKEND_TASKS
            else -> Seed.WORKDAY_TASKS
        }
        val upcomingExam = if (state.examPeriodMode) nextUpcomingExam(state, date) else null
        val inExamWeek = !date.isBefore(Seed.EXAM_WEEK_START)
        val effectiveNowMin = nowMin ?: if (date == NetworkClock.today()) {
            TimeFormat.minOfDay(NetworkClock.nowDateTime())
        } else {
            null
        }
        val effTier = when {
            state.dayTier != DayTier.AUTO -> state.dayTier
            effectiveNowMin != null -> resolveEffectiveTier(state, date, effectiveNowMin)
            else -> DayTier.TIER_A
        }

        // In Survival Floor (TIER_C), strip away non-study chores and shorten study blocks to 45m!
        // A task that is currently running is never orphaned.
        val activeId = state.activeTimer?.taskId
        val filtered = if (effTier == DayTier.TIER_C) {
            base.filter {
                it.category == TaskCategory.STUDY ||
                    it.category == TaskCategory.SCHOOL ||
                    it.id == activeId
            }
        } else {
            base
        }

        return filtered.map { task ->
            val adjusted = if (effTier == DayTier.TIER_C && task.category == TaskCategory.STUDY) {
                task.copy(endMin = task.startMin + 45)
            } else if (effTier == DayTier.TIER_B && task.category == TaskCategory.STUDY) {
                task.copy(endMin = task.startMin + 75)
            } else {
                task
            }
            when {
                upcomingExam != null && adjusted.category == TaskCategory.STUDY -> adjusted.copy(
                    title = "مراجعة امتحان ${upcomingExam.subject}",
                    requiresPaperCheck = false,
                    hint = "موعد الامتحان: ${upcomingExam.dateLabel} — مستثناة من الخطة الكبرى",
                )
                (state.examEveMode || inExamWeek) && adjusted.category == TaskCategory.CYBER -> adjusted.copy(
                    title = if (inExamWeek) "مراجعة نهائية – أسبوع الامتحانات" else "مراجعة مركزة ليلة الامتحان الشهري",
                    category = TaskCategory.STUDY,
                    isRewardLocked = false,
                    requiresPaperCheck = false,
                    hint = "تركيز كامل على المراجعة وتثبيت النقاط المهمة للامتحان",
                )
                else -> adjusted
            }
        }
    }

    fun currentWeekPlan(today: LocalDate): WeekPlan? {
        val todayStr = today.toString()
        return Seed.WEEKLY_PLAN.firstOrNull { todayStr >= it.from && todayStr <= it.to }
            ?: Seed.WEEKLY_PLAN.firstOrNull { todayStr < it.from }
            ?: Seed.WEEKLY_PLAN.lastOrNull()
    }

    fun studyGate(state: AppState, date: LocalDate, nowMin: Int? = null): StudyGate {
        val studyTasks = todayTasks(state, date, nowMin).filter { it.category == TaskCategory.STUDY }
        val done = studyTasks.count { state.tasks[it.id]?.status == TaskStatus.DONE }
        val paperTasks = studyTasks.filter { it.requiresPaperCheck }
        val allPaper = paperTasks.all {
            val p = state.tasks[it.id]
            p?.paperChecked == true || p?.status == TaskStatus.SKIPPED || p?.status == TaskStatus.EXPIRED
        }
        return StudyGate(
            done = done,
            total = studyTasks.size,
            allDone = studyTasks.isNotEmpty() && done == studyTasks.size,
            allPaperChecked = allPaper,
        )
    }

    fun isTaskLocked(task: TaskDef, state: AppState, date: LocalDate): Boolean {
        if (!task.isRewardLocked) return false
        if (state.examEveMode || !date.isBefore(Seed.EXAM_WEEK_START)) return false
        if (state.cyberManualUnlockDate == date.toString()) return false
        return !studyGate(state, date).unlocked
    }

    fun unlockCyberForToday(state: AppState, today: LocalDate): AppState =
        state.copy(cyberManualUnlockDate = today.toString())

    fun effectiveTimes(
        task: TaskDef,
        tasks: List<TaskDef>,
        alarmShift: AlarmShift?,
    ): Pair<Int, Int> {
        if (alarmShift == null || alarmShift.minutesEarlier <= 0 || task.isFixedTime) {
            return task.startMin to task.endMin
        }
        val fromIdx = tasks.indexOfFirst { it.id == alarmShift.fromTaskId }
        val taskIdx = tasks.indexOfFirst { it.id == task.id }
        if (fromIdx == -1 || taskIdx < fromIdx) {
            return task.startMin to task.endMin
        }
        for (idx in fromIdx..taskIdx) {
            if (tasks[idx].isFixedTime) return task.startMin to task.endMin
        }
        val shift = alarmShift.minutesEarlier
        return (task.startMin - shift).coerceAtLeast(0) to (task.endMin - shift).coerceAtLeast(1)
    }

    fun rolloverIfNeeded(rawState: AppState, today: LocalDate): AppState {
        val state = migrateIfNeeded(rawState)
        val todayStr = today.toString()
        if (state.lastActiveDate.isBlank()) {
            return state.copy(lastActiveDate = todayStr)
        }
        if (state.lastActiveDate == todayStr) return state

        val prevDate = runCatching { LocalDate.parse(state.lastActiveDate) }
            .getOrElse { today.minusDays(1) }
        val daysPassed = java.time.temporal.ChronoUnit.DAYS.between(prevDate, today).toInt().coerceIn(1, 60)

        val prevTasks = todayTasks(state, prevDate)
        val doneCount = prevTasks.count { state.tasks[it.id]?.status == TaskStatus.DONE }
        val totalCount = prevTasks.size.coerceAtLeast(1)
        val rate = ((doneCount * 100.0) / totalCount).toInt().coerceIn(0, 100)
        val record = DayRecord(
            date = state.lastActiveDate,
            doneCount = doneCount,
            totalCount = prevTasks.size,
            ratePercent = rate,
            bonusMinutes = state.bonusMinutesToday,
        )
        val nextHistory = (state.history + record).takeLast(120)

        // Automatic daily achievement for every Calm-Mind pillar where Relapse was NOT pressed!
        val count = Seed.STREAK_PILLARS.size
        val nextPillarStreaks = MutableList(count) { 0 }
        val nextPillarBest = MutableList(count) { 0 }
        var anyRelapsePrevDay = false
        for (i in 0 until count) {
            val relapsedPrev = state.streak.relapsedToday.getOrElse(i) { false }
            if (relapsedPrev) anyRelapsePrevDay = true
            val cur = state.streak.pillarStreaks.getOrElse(i) { 0 }
            val updated = if (relapsedPrev) {
                (daysPassed - 1).coerceAtLeast(0)
            } else {
                cur + daysPassed
            }
            nextPillarStreaks[i] = updated
            nextPillarBest[i] = maxOf(state.streak.pillarBest.getOrElse(i) { 0 }, updated)
        }
        val nextOverallStreak = if (anyRelapsePrevDay) {
            (daysPassed - 1).coerceAtLeast(0)
        } else {
            state.streak.current + daysPassed
        }
        val autoStreakXp = if (!anyRelapsePrevDay) 40 else 0
        val nextStreak = state.streak.copy(
            current = nextOverallStreak,
            best = maxOf(state.streak.best, nextOverallStreak),
            lastConfirmedDate = if (!anyRelapsePrevDay) state.lastActiveDate else state.streak.lastConfirmedDate,
            todayPillars = List(count) { true },
            pillarStreaks = nextPillarStreaks,
            pillarBest = nextPillarBest,
            relapsedToday = List(count) { false },
            resetNotice = anyRelapsePrevDay,
        )

        val startOfTodayMs = today.atStartOfDay(NetworkClock.BAGHDAD_ZONE).toInstant().toEpochMilli()
        val keepSnoozes = state.snoozes.filter { it.fireAtMs >= startOfTodayMs }
        val yesterdayStr = today.minusDays(1).toString()
        val keepFired = state.firedKeys.filter { key ->
            val datePart = key.split("_").firstOrNull().orEmpty()
            datePart >= yesterdayStr
        }.takeLast(100)
        val keepSnoozedKeys = state.snoozedKeys.takeLast(100)

        return state.copy(
            lastActiveDate = todayStr,
            templateOverride = TemplateOverride.AUTO,
            dayTier = DayTier.AUTO,
            examEveMode = false,
            tasks = emptyMap(),
            activeTimer = null,
            bonusMinutesToday = 0,
            focusXp = state.focusXp + autoStreakXp,
            focusXpToday = 0,
            earlyFinish = null,
            alarmShift = null,
            lastSkippedTaskId = null,
            history = nextHistory,
            streak = nextStreak,
            snoozes = keepSnoozes,
            snoozedKeys = keepSnoozedKeys,
            firedKeys = keepFired,
        )
    }

    /**
     * Synchronizes today's single-task flow against the internet-synced clock:
     * 1. Auto-expires any finished active timer and transitions to the next task.
     * 2. Auto-expires past scheduled windows so old morning tasks NEVER pile up.
     * 3. Auto-attaches a live window timer to the currently scheduled task if none is active.
     */
    fun syncWithClock(rawState: AppState, now: LocalDateTime): SyncOutcome {
        val date = now.toLocalDate()
        var s = rolloverIfNeeded(rawState, date)
        val tasks = todayTasks(s, date, TimeFormat.minOfDay(now))
        val nowMs = TimeFormat.toEpochMs(now)
        val nowMin = TimeFormat.minOfDay(now)

        var expiredTask: TaskDef? = null
        var enteredTask: TaskDef? = null
        val updatedTasks = s.tasks.toMutableMap()
        var activeTimer = s.activeTimer

        // 1. Check active timer expiration / Pomodoro advancement
        if (activeTimer != null) {
            val activeDef = tasks.firstOrNull { it.id == activeTimer!!.taskId }
            if (activeDef == null) {
                activeTimer = null
            } else {
                activeTimer = advancePomodoroIfNeeded(activeTimer, nowMs)
                if (activeTimer.pausedAtMs == null && nowMs >= activeTimer.blockEndMs) {
                    val prev = updatedTasks[activeDef.id] ?: TaskProgress()
                    if (!isResolved(prev.status)) {
                        updatedTasks[activeDef.id] = prev.copy(status = TaskStatus.EXPIRED)
                    }
                    expiredTask = activeDef
                    activeTimer = null
                }
            }
        }

        // 2. Auto-expire any PENDING task whose scheduled end window has already passed
        val activeId = activeTimer?.taskId
        for (t in tasks) {
            if (t.id == activeId) continue
            val prog = updatedTasks[t.id]
            val status = prog?.status ?: TaskStatus.PENDING
            if (status == TaskStatus.PENDING || status == TaskStatus.ACTIVE) {
                val (_, effEnd) = effectiveTimes(t, tasks, s.alarmShift)
                if (effEnd <= nowMin) {
                    updatedTasks[t.id] = (prog ?: TaskProgress()).copy(status = TaskStatus.EXPIRED)
                } else if (status == TaskStatus.ACTIVE) {
                    updatedTasks[t.id] = (prog ?: TaskProgress()).copy(status = TaskStatus.PENDING)
                }
            }
        }

        // 3. If no active timer right now, auto-activate the task whose window covers `nowMin`
        if (activeTimer == null) {
            val tempState = s.copy(tasks = updatedTasks, activeTimer = null)
            val currentWindowTask = tasks.firstOrNull { t ->
                val status = updatedTasks[t.id]?.status ?: TaskStatus.PENDING
                !isResolved(status) &&
                    !isTaskLocked(t, tempState, date) &&
                    effectiveTimes(t, tasks, s.alarmShift).let { (st, en) -> nowMin in st until en }
            }
            if (currentWindowTask != null) {
                val (effStart, effEnd) = effectiveTimes(currentWindowTask, tasks, s.alarmShift)
                val startMs = TimeFormat.toEpochMs(date.atTime(effStart / 60, effStart % 60))
                val endMs = TimeFormat.toEpochMs(date.atTime(effEnd / 60, effEnd % 60))
                val safeEndMs = maxOf(endMs, nowMs + 60_000L)
                val prev = updatedTasks[currentWindowTask.id] ?: TaskProgress()
                updatedTasks[currentWindowTask.id] = prev.copy(
                    status = TaskStatus.ACTIVE,
                    startedAtMs = prev.startedAtMs ?: startMs,
                )
                activeTimer = ActiveTimer(
                    taskId = currentWindowTask.id,
                    startedAtMs = startMs,
                    blockEndMs = safeEndMs,
                    mode = TimerMode.BLOCK,
                    pomoPhase = PomoPhase.WORK,
                    pomoPhaseEndMs = minOf(safeEndMs, nowMs + POMO_WORK_MS),
                    pomoCycle = 1,
                    pausedAtMs = null,
                )
                if (expiredTask != null && expiredTask.id != currentWindowTask.id) {
                    enteredTask = currentWindowTask
                }
            } else if (expiredTask != null) {
                // If user was running shifted ahead of schedule and that task expired, pick next pending!
                val expIdx = tasks.indexOfFirst { it.id == expiredTask.id }
                val nextPending = if (expIdx >= 0) {
                    tasks.drop(expIdx + 1).firstOrNull { t ->
                        val st = updatedTasks[t.id]?.status ?: TaskStatus.PENDING
                        !isResolved(st)
                    }
                } else null
                if (nextPending != null && !nextPending.isFixedTime && !isTaskLocked(nextPending, s.copy(tasks = updatedTasks), date)) {
                    val endMs = nowMs + nextPending.durationMin * 60_000L
                    val prev = updatedTasks[nextPending.id] ?: TaskProgress()
                    updatedTasks[nextPending.id] = prev.copy(status = TaskStatus.ACTIVE, startedAtMs = nowMs)
                    activeTimer = ActiveTimer(
                        taskId = nextPending.id,
                        startedAtMs = nowMs,
                        blockEndMs = endMs,
                        mode = TimerMode.BLOCK,
                        pomoPhase = PomoPhase.WORK,
                        pomoPhaseEndMs = minOf(endMs, nowMs + POMO_WORK_MS),
                        pomoCycle = 1,
                        pausedAtMs = null,
                    )
                    enteredTask = nextPending
                }
            }
        }

        s = s.copy(
            tasks = updatedTasks,
            activeTimer = activeTimer,
            earlyFinish = null,
        )
        return SyncOutcome(state = s, expiredTask = expiredTask, enteredTask = enteredTask)
    }

    fun startTask(
        state: AppState,
        taskId: String,
        now: LocalDateTime,
        shiftFollowingAlarms: Boolean,
    ): AppState {
        val date = now.toLocalDate()
        val tasks = todayTasks(state, date, TimeFormat.minOfDay(now))
        val task = tasks.firstOrNull { it.id == taskId } ?: return state

        val nowMs = TimeFormat.toEpochMs(now)
        val nowMin = TimeFormat.minOfDay(now)
        val updatedTasks = state.tasks.toMutableMap()
        updatedTasks.entries.forEach { (id, prog) ->
            if (prog.status == TaskStatus.ACTIVE && id != taskId) {
                updatedTasks[id] = prog.copy(status = TaskStatus.PENDING)
            }
        }
        val prev = updatedTasks[taskId] ?: TaskProgress()
        updatedTasks[taskId] = prev.copy(
            status = TaskStatus.ACTIVE,
            startedAtMs = nowMs,
        )

        val blockEndMs = nowMs + task.durationMin * 60_000L
        val timer = ActiveTimer(
            taskId = taskId,
            startedAtMs = nowMs,
            blockEndMs = blockEndMs,
            mode = TimerMode.BLOCK,
            pomoPhase = PomoPhase.WORK,
            pomoPhaseEndMs = minOf(blockEndMs, nowMs + POMO_WORK_MS),
            pomoCycle = 1,
            pausedAtMs = null,
        )

        val (effStart, _) = effectiveTimes(task, tasks, state.alarmShift)
        val nextShift = if (shiftFollowingAlarms && !task.isFixedTime && nowMin < effStart) {
            AlarmShift(fromTaskId = taskId, minutesEarlier = (task.startMin - nowMin).coerceAtLeast(0))
        } else {
            state.alarmShift
        }

        val nextCyberUnlock = if (task.isRewardLocked) date.toString() else state.cyberManualUnlockDate

        return state.copy(
            tasks = updatedTasks,
            activeTimer = timer,
            earlyFinish = null,
            alarmShift = nextShift,
            cyberManualUnlockDate = nextCyberUnlock,
        )
    }

    fun extendActiveTimer(state: AppState, extraMinutes: Int = 10): AppState {
        val timer = state.activeTimer ?: return state
        val deltaMs = extraMinutes * 60_000L
        val newBlockEnd = timer.blockEndMs + deltaMs
        val newPhaseEnd = when (timer.mode) {
            TimerMode.BLOCK, TimerMode.MICRO_15 -> newBlockEnd
            TimerMode.POMODORO -> if (timer.pomoPhaseEndMs >= timer.blockEndMs) {
                minOf(newBlockEnd, timer.pomoPhaseEndMs + deltaMs)
            } else {
                timer.pomoPhaseEndMs
            }
        }
        return state.copy(
            activeTimer = timer.copy(
                blockEndMs = newBlockEnd,
                pomoPhaseEndMs = newPhaseEnd,
            ),
        )
    }

    fun togglePauseTimer(state: AppState, nowMs: Long): AppState {
        val timer = state.activeTimer ?: return state
        val nextTimer = if (timer.pausedAtMs == null) {
            timer.copy(pausedAtMs = nowMs)
        } else {
            val pausedDuration = (nowMs - timer.pausedAtMs).coerceAtLeast(0L)
            timer.copy(
                blockEndMs = timer.blockEndMs + pausedDuration,
                pomoPhaseEndMs = timer.pomoPhaseEndMs + pausedDuration,
                pausedAtMs = null,
            )
        }
        return state.copy(activeTimer = nextTimer)
    }

    fun setTimerMode(state: AppState, mode: TimerMode, nowMs: Long): AppState {
        val timer = state.activeTimer ?: return state
        val effectiveNow = timer.pausedAtMs ?: nowMs
        val nowDt = TimeFormat.fromEpochMs(nowMs)
        val taskDurMs = (todayTasks(state, nowDt.toLocalDate(), TimeFormat.minOfDay(nowDt))
            .firstOrNull { it.id == timer.taskId }?.durationMin ?: 60) * 60_000L
        val origStartMs = state.tasks[timer.taskId]?.startedAtMs ?: timer.startedAtMs
        val nextTimer = when (mode) {
            TimerMode.POMODORO -> {
                val restoredEnd = maxOf(origStartMs + taskDurMs, effectiveNow + POMO_WORK_MS)
                timer.copy(
                    mode = TimerMode.POMODORO,
                    startedAtMs = origStartMs,
                    blockEndMs = restoredEnd,
                    pomoPhase = PomoPhase.WORK,
                    pomoPhaseEndMs = minOf(restoredEnd, effectiveNow + POMO_WORK_MS),
                    pomoCycle = 1,
                )
            }
            TimerMode.MICRO_15 -> {
                // 15-Minute Micro-Ignition: lowers resistance to starting to almost zero!
                val microEnd = effectiveNow + MICRO_15_MS
                timer.copy(
                    mode = TimerMode.MICRO_15,
                    startedAtMs = effectiveNow,
                    blockEndMs = microEnd,
                    pomoPhaseEndMs = microEnd,
                )
            }
            TimerMode.BLOCK -> {
                val restoredEnd = maxOf(origStartMs + taskDurMs, effectiveNow + 15L * 60_000L)
                timer.copy(
                    mode = TimerMode.BLOCK,
                    startedAtMs = origStartMs,
                    blockEndMs = restoredEnd,
                    pomoPhaseEndMs = restoredEnd,
                )
            }
        }
        return state.copy(activeTimer = nextTimer)
    }

    /**
     * Cal Newport Adaptive Re-Blocking («أعد ترتيب يومي من الآن»):
     * Wipes away all past missed blocks guilt-free, adapts day tier to remaining hours,
     * and immediately launches the most important next Study Capsule right NOW!
     */
    fun reblockFromNow(state: AppState, now: LocalDateTime): AppState {
        val date = now.toLocalDate()
        val nowMin = TimeFormat.minOfDay(now)
        val minutesUntilSleep = (21 * 60 + 30) - nowMin
        val recommendedTier = when {
            minutesUntilSleep < 180 -> DayTier.TIER_C // < 3h left -> 1 crisp 45m survival block
            nowMin >= 11 * 60 -> DayTier.TIER_B       // Midday/afternoon -> realistic 2-block rescue
            else -> DayTier.TIER_A
        }

        var nextState = state.copy(
            dayTier = recommendedTier,
            activeTimer = null,
            alarmShift = null,
            earlyFinish = null,
        )
        val tasks = todayTasks(nextState, date, TimeFormat.minOfDay(now))
        val updatedTasks = nextState.tasks.toMutableMap()

        // Mark everything whose nominal start already passed (and isn't DONE) as cleanly skipped/cleared
        // EXCEPT pick the very next undone STUDY block (or next available task) to start right NOW!
        val nextTarget = tasks.firstOrNull { t ->
            val st = updatedTasks[t.id]?.status
            st != TaskStatus.DONE && t.category == TaskCategory.STUDY
        } ?: tasks.firstOrNull { t ->
            updatedTasks[t.id]?.status != TaskStatus.DONE && !t.isFixedTime
        }

        if (nextTarget != null) {
            val targetIdx = tasks.indexOfFirst { it.id == nextTarget.id }
            for (i in 0 until targetIdx) {
                val id = tasks[i].id
                val prev = updatedTasks[id] ?: TaskProgress()
                if (prev.status != TaskStatus.DONE) {
                    updatedTasks[id] = prev.copy(status = TaskStatus.EXPIRED)
                }
            }
            // Reset target and subsequent undone tasks to PENDING so the remainder flows cleanly
            for (i in targetIdx until tasks.size) {
                val id = tasks[i].id
                val prev = updatedTasks[id]
                if (prev != null && prev.status != TaskStatus.DONE) {
                    updatedTasks[id] = prev.copy(status = TaskStatus.PENDING)
                }
            }
            nextState = nextState.copy(tasks = updatedTasks)
            nextState = startTask(nextState, nextTarget.id, now, shiftFollowingAlarms = true)
        }
        return nextState
    }

    fun advancePomodoroIfNeeded(timer: ActiveTimer, nowMs: Long): ActiveTimer {
        if (timer.mode != TimerMode.POMODORO || timer.pausedAtMs != null) return timer
        var phase = timer.pomoPhase
        var phaseEnd = timer.pomoPhaseEndMs
        var cycle = timer.pomoCycle
        var guard = 0
        while (nowMs >= phaseEnd && phaseEnd < timer.blockEndMs && guard < 100) {
            guard++
            if (phase == PomoPhase.WORK) {
                phase = PomoPhase.REST
                phaseEnd = minOf(timer.blockEndMs, phaseEnd + POMO_REST_MS)
            } else {
                phase = PomoPhase.WORK
                cycle += 1
                phaseEnd = minOf(timer.blockEndMs, phaseEnd + POMO_WORK_MS)
            }
        }
        return if (phase != timer.pomoPhase || phaseEnd != timer.pomoPhaseEndMs || cycle != timer.pomoCycle) {
            timer.copy(pomoPhase = phase, pomoPhaseEndMs = phaseEnd, pomoCycle = cycle)
        } else {
            timer
        }
    }

    /**
     * Completes a task (awarding XP + saved minutes) and IMMEDIATELY transitions
     * the stage to the next pending task so the student stays in effortless flow.
     */
    fun completeAndAdvance(
        state: AppState,
        taskId: String,
        now: LocalDateTime,
        forceConfirmPaper: Boolean = false,
    ): CompleteOutcome {
        val date = now.toLocalDate()
        val tasks = todayTasks(state, date, TimeFormat.minOfDay(now))
        val idx = tasks.indexOfFirst { it.id == taskId }
        if (idx == -1) return CompleteOutcome(state, CompleteResult.NOT_FOUND)
        val task = tasks[idx]

        val prev = state.tasks[taskId] ?: TaskProgress()
        val paperOk = prev.paperChecked || forceConfirmPaper
        if (task.requiresPaperCheck && !paperOk) {
            return CompleteOutcome(state, CompleteResult.NEEDS_PAPER)
        }

        val nowMs = TimeFormat.toEpochMs(now)
        val nowMin = TimeFormat.minOfDay(now)
        val timer = state.activeTimer
        val savedMin = if (timer != null && timer.taskId == taskId) {
            val refMs = timer.pausedAtMs ?: nowMs
            floor((timer.blockEndMs - refMs) / 60_000.0).toInt().coerceIn(0, task.durationMin)
        } else {
            val (_, effEnd) = effectiveTimes(task, tasks, state.alarmShift)
            (effEnd - nowMin).coerceIn(0, task.durationMin)
        }

        val xpGained = xpForTask(task, savedMin)
        val updatedTasks = state.tasks.toMutableMap()
        updatedTasks[taskId] = prev.copy(
            status = TaskStatus.DONE,
            paperChecked = paperOk,
            completedAtMs = nowMs,
            savedMin = savedMin,
        )

        var nextState = state.copy(
            tasks = updatedTasks,
            activeTimer = if (timer?.taskId == taskId) null else timer,
            bonusMinutesToday = state.bonusMinutesToday + savedMin,
            focusXp = state.focusXp + xpGained,
            focusXpToday = state.focusXpToday + xpGained,
            earlyFinish = null,
            lastSkippedTaskId = null,
        )

        val nextPending = tasks.drop(idx + 1).firstOrNull {
            !isResolved(updatedTasks[it.id]?.status)
        }
        if (nextPending != null && !nextPending.isFixedTime && !isTaskLocked(nextPending, nextState, date)) {
            nextState = startTask(nextState, nextPending.id, now, shiftFollowingAlarms = true)
        }

        val examIsolated = isExamPeriodActive(state, date)
        return CompleteOutcome(
            state = nextState,
            result = CompleteResult.OK,
            linkedLectureId = if (examIsolated) null else prev.linkedLectureId,
            xpGained = xpGained,
            savedMin = savedMin,
            nextTaskTitle = nextPending?.title,
        )
    }

    /**
     * Intentionally ignores/cancels a task for today (zero guilt) and IMMEDIATELY
     * advances the stage to the next pending task.
     */
    fun skipAndAdvance(state: AppState, taskId: String, now: LocalDateTime): SkipOutcome {
        val date = now.toLocalDate()
        val tasks = todayTasks(state, date, TimeFormat.minOfDay(now))
        val idx = tasks.indexOfFirst { it.id == taskId }
        if (idx == -1) return SkipOutcome(state)
        val task = tasks[idx]

        val updatedTasks = state.tasks.toMutableMap()
        val prev = updatedTasks[taskId] ?: TaskProgress()
        updatedTasks[taskId] = prev.copy(status = TaskStatus.SKIPPED)

        var nextState = state.copy(
            tasks = updatedTasks,
            activeTimer = if (state.activeTimer?.taskId == taskId) null else state.activeTimer,
            earlyFinish = null,
            lastSkippedTaskId = taskId,
        )

        val nextPending = tasks.drop(idx + 1).firstOrNull {
            !isResolved(updatedTasks[it.id]?.status)
        }
        if (nextPending != null && !nextPending.isFixedTime && !isTaskLocked(nextPending, nextState, date)) {
            nextState = startTask(nextState, nextPending.id, now, shiftFollowingAlarms = true)
        }

        return SkipOutcome(
            state = nextState,
            skippedTitle = task.title,
            nextTaskTitle = nextPending?.title,
        )
    }

    fun undoLastSkip(state: AppState, now: LocalDateTime): AppState {
        val skippedId = state.lastSkippedTaskId ?: return state
        val updatedTasks = state.tasks.toMutableMap()
        val prev = updatedTasks[skippedId] ?: TaskProgress()
        updatedTasks[skippedId] = prev.copy(status = TaskStatus.PENDING)
        val restored = state.copy(tasks = updatedTasks, lastSkippedTaskId = null)
        return startTask(restored, skippedId, now, shiftFollowingAlarms = false)
    }

    fun assignLectureToStudyBlock(
        state: AppState,
        lectureId: String,
        today: LocalDate,
    ): Pair<AppState, TaskDef?> {
        val studyBlocks = todayTasks(state, today).filter { it.category == TaskCategory.STUDY }
        if (studyBlocks.isEmpty()) return state to null

        val target = studyBlocks.firstOrNull { state.tasks[it.id]?.status == TaskStatus.ACTIVE }
            ?: studyBlocks.firstOrNull { !isResolved(state.tasks[it.id]?.status) }
            ?: studyBlocks.last()

        val updatedTasks = state.tasks.toMutableMap()
        val prev = updatedTasks[target.id] ?: TaskProgress()
        updatedTasks[target.id] = prev.copy(linkedLectureId = lectureId)
        return state.copy(tasks = updatedTasks) to target
    }

    /**
     * Resolves the ONE single stage card to display on Screen 1.
     */
    fun resolveStage(state: AppState, now: LocalDateTime): StageState {
        val date = now.toLocalDate()
        val tasks = todayTasks(state, date, TimeFormat.minOfDay(now))
        val nowMin = TimeFormat.minOfDay(now)
        val gate = studyGate(state, date, nowMin)

        // 1. Active running/paused task
        state.activeTimer?.let { timer ->
            val idx = tasks.indexOfFirst { it.id == timer.taskId }
            if (idx >= 0) {
                val task = tasks[idx]
                val nextTask = tasks.drop(idx + 1).firstOrNull { !isResolved(state.tasks[it.id]?.status) }
                return StageState.RunningTask(
                    task = task,
                    timer = timer,
                    stepNumber = idx + 1,
                    totalSteps = tasks.size,
                    nextTask = nextTask,
                )
            }
        }

        // 1.5. Check if today's Study Goal for the active behavioral tier is ALREADY achieved!
        val effTier = resolveEffectiveTier(state, date, nowMin)
        val tierStudyGoal = targetStudyGoalForTier(effTier)
        val doneStudyCount = tasks.count { it.category == TaskCategory.STUDY && state.tasks[it.id]?.status == TaskStatus.DONE }
        if (effTier == DayTier.TIER_C && doneStudyCount >= tierStudyGoal && state.activeTimer == null) {
            val doneCount = tasks.count { state.tasks[it.id]?.status == TaskStatus.DONE }
            val skippedCount = tasks.count { state.tasks[it.id]?.status == TaskStatus.SKIPPED }
            val tomorrowDawnMs = nextDayDawnEpochMs(date)
            return StageState.DayFinished(
                doneCount = doneCount,
                skippedCount = skippedCount,
                totalCount = doneCount,
                xpToday = state.focusXpToday,
                savedMinutes = state.bonusMinutesToday,
                dawnEpochMs = tomorrowDawnMs,
            )
        }

        // 2. Find the next unresolved task
        val nextIdx = tasks.indexOfFirst { !isResolved(state.tasks[it.id]?.status) }
        if (nextIdx >= 0) {
            val task = tasks[nextIdx]
            val nextAfter = tasks.drop(nextIdx + 1).firstOrNull { !isResolved(state.tasks[it.id]?.status) }

            if (isTaskLocked(task, state, date)) {
                return StageState.LockedRewardTask(task = task, gate = gate, nextTask = nextAfter)
            }

            val (effStart, _) = effectiveTimes(task, tasks, state.alarmShift)
            val startEpochMs = TimeFormat.toEpochMs(date.atTime(effStart / 60, effStart % 60))

            if (task.isFixedTime && nowMin < effStart) {
                return StageState.WaitingFixedTask(
                    task = task,
                    startEpochMs = startEpochMs,
                    savedMinutes = state.bonusMinutesToday,
                    nextAfterFixed = nextAfter,
                )
            }

            return StageState.UpcomingFirstTask(
                task = task,
                startEpochMs = startEpochMs,
            )
        }

        // 3. All tasks for today are done/skipped/expired
        val doneCount = tasks.count { state.tasks[it.id]?.status == TaskStatus.DONE }
        val skippedCount = tasks.count { state.tasks[it.id]?.status == TaskStatus.SKIPPED }
        val tomorrowDawnMs = nextDayDawnEpochMs(date)
        return StageState.DayFinished(
            doneCount = doneCount,
            skippedCount = skippedCount,
            totalCount = tasks.size,
            xpToday = state.focusXpToday,
            savedMinutes = state.bonusMinutesToday,
            dawnEpochMs = tomorrowDawnMs,
        )
    }

    fun toggleLectureDone(state: AppState, lectureId: String, done: Boolean): AppState {
        val next = state.curriculum.toMutableMap()
        next[lectureId] = LectureProgress(done = done, confirmed = done)
        return state.copy(curriculum = next)
    }

    fun addPartialLessonAbsence(state: AppState, today: LocalDate): AppState {
        val cur = state.absence
        val nextPartial = cur.partialLessons + 1
        val dateStr = today.toString()
        val id = UUID.randomUUID().toString().take(8)
        return if (nextPartial >= 4) {
            val logEntry = AbsenceLog(
                id = id,
                date = dateStr,
                deltaDays = 1,
                deltaLessons = 0,
                note = "تحويل 4 حصص فائتة إلى يوم غياب",
            )
            state.copy(
                absence = cur.copy(
                    daysUsed = (cur.daysUsed + 1).coerceAtMost(cur.maxDays + 5),
                    partialLessons = 0,
                    log = (listOf(logEntry) + cur.log).take(80),
                ),
            )
        } else {
            val logEntry = AbsenceLog(
                id = id,
                date = dateStr,
                deltaDays = 0,
                deltaLessons = 1,
                note = "حصة فائتة ($nextPartial/4)",
            )
            state.copy(
                absence = cur.copy(
                    partialLessons = nextPartial,
                    log = (listOf(logEntry) + cur.log).take(80),
                ),
            )
        }
    }

    fun addFullDayAbsence(state: AppState, today: LocalDate): AppState {
        val cur = state.absence
        val logEntry = AbsenceLog(
            id = UUID.randomUUID().toString().take(8),
            date = today.toString(),
            deltaDays = 1,
            deltaLessons = 0,
            note = "غياب يوم",
        )
        return state.copy(
            absence = cur.copy(
                daysUsed = (cur.daysUsed + 1).coerceAtMost(cur.maxDays + 5),
                log = (listOf(logEntry) + cur.log).take(80),
            ),
        )
    }

    fun setAbsenceCounts(state: AppState, daysUsed: Int, partialLessons: Int, today: LocalDate): AppState {
        val clampedDays = daysUsed.coerceIn(0, state.absence.maxDays + 5)
        val clampedLessons = partialLessons.coerceIn(0, 3)
        val logEntry = AbsenceLog(
            id = UUID.randomUUID().toString().take(8),
            date = today.toString(),
            deltaDays = clampedDays - state.absence.daysUsed,
            deltaLessons = clampedLessons - state.absence.partialLessons,
            note = "تعديل إداري: $clampedDays يوم + $clampedLessons حصة",
        )
        return state.copy(
            absence = state.absence.copy(
                daysUsed = clampedDays,
                partialLessons = clampedLessons,
                log = (listOf(logEntry) + state.absence.log).take(80),
            ),
        )
    }

    fun relapsePillar(state: AppState, index: Int): AppState {
        val count = Seed.STREAK_PILLARS.size
        val streaks = MutableList(count) { i -> state.streak.pillarStreaks.getOrElse(i) { 0 } }
        val relapsed = MutableList(count) { i -> state.streak.relapsedToday.getOrElse(i) { false } }
        if (index in 0 until count) {
            streaks[index] = 0
            relapsed[index] = true
        }
        return state.copy(
            streak = state.streak.copy(
                current = 0,
                pillarStreaks = streaks,
                relapsedToday = relapsed,
                resetNotice = true,
            ),
        )
    }

    fun undoRelapsePillar(state: AppState, index: Int): AppState {
        val count = Seed.STREAK_PILLARS.size
        val relapsed = MutableList(count) { i -> state.streak.relapsedToday.getOrElse(i) { false } }
        if (index in 0 until count) {
            relapsed[index] = false
        }
        return state.copy(
            streak = state.streak.copy(
                relapsedToday = relapsed,
                resetNotice = relapsed.any { it },
            ),
        )
    }

    fun logReadingSession(state: AppState, minutes: Int, toPage: Int, today: LocalDate): AppState {
        val cleanMin = minutes.coerceIn(1, 600)
        val cleanPage = toPage.coerceIn(0, maxOf(state.reading.targetPage, toPage))
        val entry = ReadingLog(
            id = UUID.randomUUID().toString().take(8),
            date = today.toString(),
            bookName = state.reading.bookName,
            minutes = cleanMin,
            toPage = cleanPage,
        )
        return state.copy(
            reading = state.reading.copy(
                currentPage = maxOf(state.reading.currentPage, cleanPage),
                logs = (listOf(entry) + state.reading.logs).take(60),
            ),
        )
    }

    fun logCyberSession(state: AppState, topic: String, minutes: Int, today: LocalDate): AppState {
        val entry = CyberLog(
            id = UUID.randomUUID().toString().take(8),
            date = today.toString(),
            topic = topic.ifBlank { "جلسة أمن سيبراني" },
            minutes = minutes.coerceIn(5, 300),
        )
        return state.copy(cyberLogs = (listOf(entry) + state.cyberLogs).take(60))
    }

    fun addMistake(
        state: AppState,
        subjectId: String,
        chapter: String,
        question: String,
        solution: String,
        today: LocalDate,
    ): AppState {
        val item = MistakeItem(
            id = UUID.randomUUID().toString().take(8),
            subjectId = subjectId,
            chapter = chapter.trim(),
            question = question.trim(),
            solution = solution.trim(),
            mastered = false,
            createdDate = today.toString(),
        )
        return state.copy(mistakes = listOf(item) + state.mistakes)
    }

    fun updateMonthExam(state: AppState, exam: MonthExam): AppState {
        val list = state.monthExams.map { if (it.id == exam.id) exam else it }
        return state.copy(monthExams = list)
    }
}
