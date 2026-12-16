package com.sixthos.app.domain

import androidx.compose.runtime.Immutable
import com.sixthos.app.data.AbsenceLog
import com.sixthos.app.data.ActiveTimer
import com.sixthos.app.data.AlarmShift
import com.sixthos.app.data.AppState
import com.sixthos.app.data.CyberLog
import com.sixthos.app.data.SkipCheckpoint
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
    val win: StudyCompanion.Win? = null,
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
        val dawnEpochMs: Long?,
    ) : StageState
}

object StateEngine {
    const val POMO_WORK_MS: Long = 50L * 60_000L
    const val POMO_REST_MS: Long = 10L * 60_000L
    const val MICRO_15_MS: Long = 15L * 60_000L

    private fun isResolved(status: TaskStatus?): Boolean =
        status == TaskStatus.DONE || status == TaskStatus.SKIPPED || status == TaskStatus.EXPIRED

    private fun nextDayDawnEpochMs(state: AppState, date: LocalDate): Long? {
        val next = date.plusDays(1)
        val first = templateTasks(DayPlanner.project(state, next), next).firstOrNull() ?: return null
        return TimeFormat.toEpochMs(next.atStartOfDay().plusMinutes(first.startMin.toLong()))
    }

    internal fun templateTasks(state: AppState, date: LocalDate): List<TaskDef> = DayPlanner.tasks(state, date)

    fun studyGoal(state: AppState, date: LocalDate, minute: Int): Int =
        minOf(targetStudyGoalForTier(resolveEffectiveTier(state, date, minute)),
            templateTasks(state, date).count { it.category == TaskCategory.STUDY })

    // Evaluate missed windows in order, including linked PENDING slots. A day first
    // opened at 15:20 should look the same as a day synchronized every minute.
    fun resolveEffectiveTier(state: AppState, date: LocalDate, nowMin: Int): DayTier {
        if (state.dayTier != DayTier.AUTO) return state.dayTier
        val base = templateTasks(state, date)
        val study = base.filter { it.category == TaskCategory.STUDY }
        if (study.isEmpty()) return DayTier.TIER_A
        val completed = study.mapNotNull { state.tasks[it.id] }.filter { it.status == TaskStatus.DONE }
        // Finishing a rescue block must not raise the goal again.
        val earnedGoal = completed.mapNotNull { it.goalAtCompletion }.minOrNull() ?: 3
        if (earnedGoal == 1) return DayTier.TIER_C
        var missed = 0
        // A cancellation reduces the number of available slots. It is never a missed study.
        val rescueAfter = (study.size - 1).coerceAtLeast(1)
        val evening = 18 * 60
        var spansEvening = false
        for (slot in study) {
            val progress = state.tasks[slot.id]
            if (progress?.status == TaskStatus.DONE) continue
            if (progress?.status == TaskStatus.SKIPPED || progress?.status == TaskStatus.EXPIRED) {
                missed++
                continue
            }
            val timer = state.activeTimer?.takeIf { it.taskId == slot.id }
            val start = progress?.plannedStartMin ?: effectiveTimes(slot, base, state.alarmShift).first
            val duration = when {
                completed.isEmpty() && (missed >= rescueAfter || start >= evening) -> 45
                missed >= 1 || earnedGoal == 2 -> 75
                else -> slot.durationMin
            }
            val passed = if (timer != null) {
                timer.pausedAtMs == null && timer.blockEndMs <= TimeFormat.toEpochMs(date.atStartOfDay().plusMinutes(nowMin.toLong()))
            } else start + duration <= nowMin
            if (passed) missed++
            // A slot that started before 18:00 keeps its agreed end on a cold launch as well.
            val started = timer?.let { TimeFormat.minOfDay(TimeFormat.fromEpochMs(it.startedAtMs)) } ?: start
            if (!passed && started < evening && nowMin >= evening) spansEvening = true
        }
        return when {
            completed.isEmpty() && (missed >= rescueAfter || (nowMin >= evening && !spansEvening)) -> DayTier.TIER_C
            missed >= 1 || earnedGoal == 2 -> DayTier.TIER_B
            else -> DayTier.TIER_A
        }
    }

    fun targetStudyGoalForTier(tier: DayTier): Int = when (tier) {
        DayTier.TIER_C -> 1
        DayTier.TIER_B -> 2
        else -> 3
    }

    fun studyMinutesForTier(tier: DayTier): Int = when (tier) {
        DayTier.TIER_C -> 45
        DayTier.TIER_B -> 75
        else -> 90
    }

    fun tierBadgeLabelAr(tier: DayTier, isAuto: Boolean): String = when (tier) {
        DayTier.TIER_A -> "طور A · الذهبي (٣ كتل)"
        DayTier.TIER_B -> if (isAuto) "طور B تلقائي · إنقاذ واقعي (كتلتان)" else "طور B · الواقعي (كتلتان)"
        DayTier.TIER_C -> if (isAuto) "طور C تلقائي · أرضية النجاة (كتلة واحدة)" else "طور C · النجاة (٤٥د)"
        DayTier.AUTO -> "تلقائي ذكي"
    }

    fun xpForTask(task: TaskDef): Int {
        val base = when (task.category) {
            TaskCategory.STUDY -> StudyHistory.STUDY_XP
            TaskCategory.READING, TaskCategory.WORKOUT, TaskCategory.CYBER -> 35
            TaskCategory.SCHOOL -> 25
            TaskCategory.ROUTINE, TaskCategory.NAP -> 15
        }
        return base // No incentive to tap Done as quickly as possible.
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

    /** Preserve real accomplishments by study ordinal when changing a school day to a holiday. */
    fun changeTemplate(state: AppState, override: TemplateOverride, date: LocalDate): AppState {
        val next = state.copy(templateOverride = override)
        val old = DayPlanner.base(date, state.templateOverride)
        val new = DayPlanner.base(date, next.templateOverride)
        if (old == new) return next
        val allowed = templateTasks(next, date).map { it.id }.toSet()
        val updated = state.tasks.toMutableMap()
        var timer = state.activeTimer
        for (task in old) {
            val index = old.filter { it.category == task.category }.indexOf(task)
            val other = new.filter { it.category == task.category }.getOrNull(index)
            val progress = state.tasks[task.id] ?: continue
            if (other == null || other.id !in allowed) {
                if (timer?.taskId == task.id) {
                    timer = null
                    updated[task.id] = progress.copy(status = TaskStatus.PENDING)
                }
                continue
            }
            updated.remove(task.id)
            if (progress.status != TaskStatus.EXPIRED || progress.linkedLectureId != null) {
                updated[other.id] = progress.copy(plannedStartMin = null,
                    status = if (progress.status == TaskStatus.EXPIRED) TaskStatus.PENDING else progress.status)
            }
            if (timer?.taskId == task.id) timer = timer.copy(taskId = other.id)
        }
        return next.copy(tasks = updated, activeTimer = timer, alarmShift = null, skipCheckpoint = null, lastSkippedTaskId = null)
    }

    /** Changing today's goal is not a restart. A lighter tier caps remaining work,
     * while a higher tier never takes away an agreed break by extending a timer. */
    fun changeTier(state: AppState, tier: DayTier, now: LocalDateTime): AppState {
        if (tier == state.dayTier) return state
        val revised = state.copy(
            dayTier = tier, alarmShift = null, lastSkippedTaskId = null, skipCheckpoint = null,
            tasks = state.tasks.mapValues { (_, value) ->
                if (isResolved(value.status)) value else value.copy(plannedStartMin = null)
            },
        )
        val timer = state.activeTimer ?: return revised
        val date = now.toLocalDate()
        if (templateTasks(state, date).none { it.id == timer.taskId && it.category == TaskCategory.STUDY }) {
            return revised
        }
        val effective = resolveEffectiveTier(revised, date, TimeFormat.minOfDay(now))
        val reference = timer.pausedAtMs ?: TimeFormat.toEpochMs(now)
        val cap = reference + studyMinutesForTier(effective) * 60_000L
        return revised.copy(activeTimer = timer.copy(
            blockEndMs = minOf(timer.blockEndMs, cap),
            pomoPhaseEndMs = minOf(timer.pomoPhaseEndMs, cap),
            fullBlockEndMs = timer.fullBlockEndMs?.coerceAtMost(cap),
        ))
    }

    fun nextUpcomingExam(state: AppState, today: LocalDate): MonthExam? {
        val todayStr = today.toString()
        return state.monthExams.asSequence()
            .filter { !it.done && (it.date == null || it.date >= todayStr) }
            .minByOrNull { it.date ?: "9999-12-31" }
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
            // Deserialization supplies defaults for absent fields. Preserve imported edits.
            s = s.copy(examsInitializedV31 = true)
        }
        return s
    }

    fun todayTasks(state: AppState, date: LocalDate, nowMin: Int? = null): List<TaskDef> {
        val base = templateTasks(state, date)
        val upcomingExam = if (state.examPeriodMode) nextUpcomingExam(state, date) else null
        val inExamWeek = date in Seed.EXAM_WEEK_START..Seed.MID_YEAR_EXAM_DATE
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
                    it.id == activeId || state.tasks[it.id]?.status == TaskStatus.DONE
            }
        } else {
            base
        }

        return filtered.map { task ->
            val progress = state.tasks[task.id]
            val durationAdjusted = if (task.category == TaskCategory.STUDY)
                task.copy(endMin = task.startMin + studyMinutesForTier(effTier)) else task
            val start = progress?.plannedStartMin?.takeIf { !task.isFixedTime && it in 0..1439 }
            val adjusted = if (start != null) durationAdjusted.copy(
                startMin = start, endMin = (start + durationAdjusted.durationMin).coerceAtMost(1439)
            ) else durationAdjusted
            // Toggling exam mode must not relabel yesterday's work or waive its paper check.
            val subject = progress?.reviewSubject ?: upcomingExam?.subject?.takeUnless { isResolved(progress?.status) }
            val linkedSubject = progress?.linkedLectureId?.let { Seed.findLecture(it)?.first }
            when {
                subject != null && adjusted.category == TaskCategory.STUDY -> adjusted.copy(
                    title = "مراجعة امتحان $subject",
                    requiresPaperCheck = false,
                    hint = "مراجعة مستقلة عن الخطة الكبرى",
                )
                linkedSubject != null && adjusted.category == TaskCategory.STUDY -> adjusted.copy(
                    title = "دراسة: ${linkedSubject.name}",
                    requiresPaperCheck = adjusted.requiresPaperCheck || linkedSubject.id in setOf("math", "chem", "phys"),
                )
                (state.examEveMode || inExamWeek) && adjusted.category in listOf(TaskCategory.CYBER, TaskCategory.READING) -> adjusted.copy(
                    title = if (inExamWeek) "مراجعة نهائية – أسبوع الامتحانات" else "مراجعة مركزة ليلة الامتحان الشهري",
                    // Optional revision in the reading window never inflates the study target.
                    isRewardLocked = false,
                    requiresPaperCheck = false,
                    hint = "تركيز كامل على المراجعة وتثبيت النقاط المهمة للامتحان",
                )
                else -> adjusted
            }
        }.sortedBy { it.startMin }
    }

    /** Shared by the stage, alarm selection and auto-start. Keep past slots available for review. */
    fun scheduledTasks(state: AppState, date: LocalDate, nowMin: Int): List<TaskDef> {
        val tasks = todayTasks(state, date, nowMin)
        val goal = studyGoal(state, date, nowMin)
        val done = tasks.count { it.category == TaskCategory.STUDY && state.tasks[it.id]?.status == TaskStatus.DONE }
        val activeStudy = tasks.any { it.category == TaskCategory.STUDY && it.id == state.activeTimer?.taskId }
        var remaining = (goal - done - if (activeStudy) 1 else 0).coerceAtLeast(0)
        return tasks.filter { task ->
            when {
                task.category != TaskCategory.STUDY || task.id == state.activeTimer?.taskId ||
                    isResolved(state.tasks[task.id]?.status) -> true
                effectiveTimes(task, tasks, state.alarmShift).second <= nowMin -> false
                remaining == 0 -> false
                else -> { remaining--; true }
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
        val minute = nowMin ?: if (date == NetworkClock.today()) TimeFormat.minOfDay(NetworkClock.nowDateTime()) else 0
        val goal = studyGoal(state, date, minute)
        val paperTasks = studyTasks.filter { it.requiresPaperCheck && state.tasks[it.id]?.status == TaskStatus.DONE }
        val allPaper = paperTasks.all {
            val p = state.tasks[it.id]
            p?.paperChecked == true || p?.confirmedAway == true
        }
        return StudyGate(
            done = done,
            total = goal,
            allDone = done >= goal,
            allPaperChecked = allPaper,
        )
    }

    fun isTaskLocked(task: TaskDef, state: AppState, date: LocalDate): Boolean {
        if (!task.isRewardLocked) return false
        if (state.examEveMode || date in Seed.EXAM_WEEK_START..Seed.MID_YEAR_EXAM_DATE) return false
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
        // A lighter tier may hide the station that originally moved the queue.
        // Its chronological position still matters for the remaining alarms.
        val sequence = when {
            tasks.any { it.id == alarmShift.fromTaskId } -> tasks
            Seed.WORKDAY_TASKS.any { it.id == alarmShift.fromTaskId } -> Seed.WORKDAY_TASKS
            else -> Seed.WEEKEND_TASKS
        }
        val fromIdx = sequence.indexOfFirst { it.id == alarmShift.fromTaskId }
        val taskIdx = sequence.indexOfFirst { it.id == task.id }
        if (fromIdx == -1 || taskIdx < fromIdx) {
            return task.startMin to task.endMin
        }
        for (idx in fromIdx..taskIdx) {
            if (sequence[idx].isFixedTime) return task.startMin to task.endMin
        }
        val shift = alarmShift.minutesEarlier
        return (task.startMin - shift).coerceAtLeast(0) to (task.endMin - shift).coerceAtLeast(1)
    }

    fun rolloverIfNeeded(rawState: AppState, today: LocalDate): AppState {
        val state = migrateIfNeeded(rawState)
        val todayStr = today.toString()
        if (state.lastActiveDate.isBlank()) {
            return DayPlanner.enterTerm(state.copy(lastActiveDate = todayStr), today)
        }
        if (state.lastActiveDate == todayStr) return DayPlanner.enterTerm(state, today)

        val prevDate = runCatching { LocalDate.parse(state.lastActiveDate) }
            .getOrElse { today.minusDays(1) }
        // A backwards correction is not another successful day or a reason to clear today's work.
        if (today < prevDate) return state
        val daysPassed = java.time.temporal.ChronoUnit.DAYS.between(prevDate, today).coerceIn(1L, 60L).toInt()
        val nextHistory = StudyHistory.archive(state, prevDate, today)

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
        val autoStreakXp = 40 * (daysPassed - if (anyRelapsePrevDay) 1 else 0)
        val nextStreak = state.streak.copy(
            current = nextOverallStreak,
            best = maxOf(state.streak.best, nextOverallStreak),
            lastConfirmedDate = if (!anyRelapsePrevDay) state.lastActiveDate else state.streak.lastConfirmedDate,
            todayPillars = List(count) { true },
            pillarStreaks = nextPillarStreaks,
            pillarBest = nextPillarBest,
            relapsedToday = List(count) { false },
            resetNotice = anyRelapsePrevDay,
            beforeRelapse = null,
            beforeRelapseOverall = null,
        )

        val startOfTodayMs = today.atStartOfDay(NetworkClock.BAGHDAD_ZONE).toInstant().toEpochMilli()
        val keepSnoozes = state.snoozes.filter { it.fireAtMs >= startOfTodayMs }
        val yesterdayStr = today.minusDays(1).toString()
        val keepFired = state.firedKeys.filter { key ->
            val datePart = key.split("_").firstOrNull().orEmpty()
            datePart >= yesterdayStr
        }.takeLast(100)
        val keepSnoozedKeys = state.snoozedKeys.takeLast(100)

        val plan = DayPlanner.planFor(state, today)
        return DayPlanner.enterTerm(state.copy(
            lastActiveDate = todayStr,
            templateOverride = plan?.template ?: TemplateOverride.AUTO,
            todayPlan = plan,
            tomorrowPlan = null,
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
            skipCheckpoint = null,
            history = nextHistory,
            streak = nextStreak,
            snoozes = keepSnoozes,
            snoozedKeys = keepSnoozedKeys,
            firedKeys = keepFired,
        ), today)
    }

    private fun reviewSubject(state: AppState, date: LocalDate, task: TaskDef): String? =
        if (task.category == TaskCategory.STUDY && state.examPeriodMode) nextUpcomingExam(state, date)?.subject else null

    /** A clock proves only that a window elapsed. Never advance into a future rest gap. */
    fun syncWithClock(rawState: AppState, now: LocalDateTime): SyncOutcome {
        val date = now.toLocalDate()
        val s = rolloverIfNeeded(rawState, date)
        if (s.lastActiveDate != date.toString()) return SyncOutcome(s)
        val nowMs = TimeFormat.toEpochMs(now)
        val nowMin = TimeFormat.minOfDay(now)
        val tasks = todayTasks(s, date, nowMin)
        val updated = s.tasks.toMutableMap()
        var timer = s.activeTimer?.let { advancePomodoroIfNeeded(it, nowMs) }
        var expired: TaskDef? = null
        var entered: TaskDef? = null

        val active = tasks.firstOrNull { it.id == timer?.taskId }
        if (active == null || isResolved(updated[active.id]?.status)) timer = null
        if (active != null && timer != null) {
            val running = timer
            val activeProgress = updated[active.id] ?: TaskProgress(status = TaskStatus.ACTIVE)
            if (activeProgress.reviewSubject == null) {
                reviewSubject(s, date, active)?.let { subject ->
                    updated[active.id] = activeProgress.copy(reviewSubject = subject)
                }
            }
            // A forgotten pause must not take over the next station. School is fixed
            // even if a previous timer was manually extended.
            val interrupted = tasks.any { t ->
                if (t.id == active.id || isResolved(updated[t.id]?.status)) return@any false
                val (start, end) = effectiveTimes(t, tasks, s.alarmShift)
                val startsAt = TimeFormat.toEpochMs(date.atStartOfDay().plusMinutes(start.toLong()))
                (t.isFixedTime && nowMin in start until end) ||
                    (running.pausedAtMs != null && startsAt > running.pausedAtMs && startsAt <= nowMs)
            }
            if (interrupted || (running.pausedAtMs == null && nowMs >= running.blockEndMs) ||
                (running.pausedAtMs != null && nowMin >= DayReplanner.BEDTIME)) {
                val prev = updated[active.id] ?: TaskProgress()
                updated[active.id] = prev.copy(status = TaskStatus.EXPIRED,
                    reviewSubject = prev.reviewSubject ?: reviewSubject(s, date, active))
                expired = active
                timer = null
            }
        }

        for (t in tasks) {
            val progress = updated[t.id] ?: TaskProgress()
            if (t.id == timer?.taskId || isResolved(progress.status)) continue
            val end = effectiveTimes(t, tasks, s.alarmShift).second
            if (end <= nowMin) {
                updated[t.id] = progress.copy(status = TaskStatus.EXPIRED,
                    reviewSubject = progress.reviewSubject ?: reviewSubject(s, date, t))
            } else if (progress.status == TaskStatus.ACTIVE) {
                updated[t.id] = progress.copy(status = TaskStatus.PENDING)
            }
        }

        if (timer == null) {
            val temp = s.copy(tasks = updated, activeTimer = null)
            val available = scheduledTasks(temp, date, nowMin)
            val window = available.firstOrNull { t ->
                !isResolved(updated[t.id]?.status) && !isTaskLocked(t, temp, date) &&
                    effectiveTimes(t, available, temp.alarmShift).let { (start, end) -> nowMin in start until end }
            }
            if (window != null) {
                val (start, end) = effectiveTimes(window, available, temp.alarmShift)
                val startMs = TimeFormat.toEpochMs(date.atStartOfDay().plusMinutes(start.toLong()))
                val endMs = TimeFormat.toEpochMs(date.atStartOfDay().plusMinutes(end.toLong()))
                val prev = updated[window.id] ?: TaskProgress()
                updated[window.id] = prev.copy(
                    status = TaskStatus.ACTIVE,
                    startedAtMs = startMs,
                    reviewSubject = prev.reviewSubject ?: reviewSubject(temp, date, window),
                )
                timer = ActiveTimer(window.id, startMs, endMs, pomoPhaseEndMs = minOf(endMs, nowMs + POMO_WORK_MS))
                entered = window
            }
        }
        return SyncOutcome(
            s.copy(tasks = updated, activeTimer = timer, earlyFinish = null),
            expiredTask = expired,
            enteredTask = entered,
        )
    }

    fun startTask(
        state: AppState,
        taskId: String,
        now: LocalDateTime,
        shiftFollowingAlarms: Boolean,
    ): AppState {
        val date = now.toLocalDate()
        val nowMin = TimeFormat.minOfDay(now)
        val tasks = scheduledTasks(state, date, nowMin)
        val task = tasks.firstOrNull { it.id == taskId } ?: return state
        val prev = state.tasks[taskId] ?: TaskProgress()
        if (isResolved(prev.status) || state.activeTimer?.taskId == taskId || nowMin >= DayReplanner.BEDTIME) return state
        if (task.isFixedTime && nowMin !in task.startMin until task.endMin) return state
        if (isTaskLocked(task, state, date)) return state

        val nowMs = TimeFormat.toEpochMs(now)
        val fixed = tasks.firstOrNull {
            it.isFixedTime && it.endMin > nowMin && !isResolved(state.tasks[it.id]?.status)
        }
        if (fixed != null && fixed.id != taskId && nowMin >= fixed.startMin) return state
        val limit = when {
            task.isFixedTime -> task.endMin
            fixed != null -> fixed.startMin
            else -> DayReplanner.BEDTIME
        }
        val blockEndMs = minOf(nowMs + task.durationMin * 60_000L,
            TimeFormat.toEpochMs(date.atStartOfDay().plusMinutes(limit.toLong())))
        val updatedTasks = state.tasks.mapValues { (_, prog) ->
            if (prog.status == TaskStatus.ACTIVE) prog.copy(status = TaskStatus.PENDING) else prog
        }.toMutableMap()
        updatedTasks[taskId] = prev.copy(
            status = TaskStatus.ACTIVE, startedAtMs = nowMs,
            reviewSubject = prev.reviewSubject ?: reviewSubject(state, date, task),
        )
        val (effStart, _) = effectiveTimes(task, tasks, state.alarmShift)
        val shift = if (shiftFollowingAlarms && !task.isFixedTime && nowMin < effStart) {
            AlarmShift(fromTaskId = taskId, minutesEarlier = (task.startMin - nowMin).coerceAtLeast(0))
        } else state.alarmShift
        return state.copy(
            tasks = updatedTasks,
            activeTimer = ActiveTimer(taskId, nowMs, blockEndMs, pomoPhaseEndMs = minOf(blockEndMs, nowMs + POMO_WORK_MS)),
            earlyFinish = null,
            alarmShift = shift,
            lastSkippedTaskId = null,
            skipCheckpoint = null,
        )
    }

    /** Extensions and pauses can spend buffer time, never the next station or sleep. */
    internal fun timerDeadline(state: AppState, timer: ActiveTimer): Long {
        val start = TimeFormat.fromEpochMs(timer.startedAtMs)
        val date = start.toLocalDate()
        val minute = TimeFormat.minOfDay(start)
        val tasks = scheduledTasks(state, date, minute)
        val active = tasks.firstOrNull { it.id == timer.taskId }
        val limit = if (active?.isFixedTime == true) active.endMin else {
            tasks.asSequence()
                .filter { it.id != timer.taskId && !isResolved(state.tasks[it.id]?.status) }
                .map { effectiveTimes(it, tasks, state.alarmShift).first }
                .filter { it > minute }
                .minOrNull()?.coerceAtMost(DayReplanner.BEDTIME) ?: DayReplanner.BEDTIME
        }
        return TimeFormat.toEpochMs(date.atStartOfDay().plusMinutes(limit.toLong()))
    }

    /** A delayed tap must not act on a replacement timer or steal an expired block from the history. */
    fun acceptsTimerAction(state: AppState, shown: ActiveTimer, now: LocalDateTime): Boolean {
        if (state.activeTimer != shown || state.lastActiveDate != now.toLocalDate().toString()) return false
        val ms = TimeFormat.toEpochMs(now)
        if (ms < shown.startedAtMs) return false
        if (shown.pausedAtMs == null) return ms < shown.blockEndMs
        // An intentional pause may survive the old end, but never the next station or sleep.
        return ms >= shown.pausedAtMs && syncWithClock(state, now).state.activeTimer == shown
    }

    fun extendActiveTimer(state: AppState, extraMinutes: Int = 10): AppState {
        val timer = state.activeTimer ?: return state
        if (extraMinutes <= 0) return state
        val deltaMs = extraMinutes * 60_000L
        val newBlockEnd = timer.blockEndMs + deltaMs
        if (newBlockEnd > timerDeadline(state, timer)) return state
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
        val now = TimeFormat.fromEpochMs(nowMs)
        val deadline = timerDeadline(state, timer)
        if (nowMs >= deadline || (timer.pausedAtMs == null && nowMs >= timer.blockEndMs)) {
            return syncWithClock(state, now).state
        }
        if (timer.pausedAtMs == null && templateTasks(state, now.toLocalDate()).any {
                it.id == timer.taskId && it.isFixedTime
            }) return state
        val nextTimer = if (timer.pausedAtMs == null) {
            timer.copy(pausedAtMs = nowMs)
        } else {
            val pausedDuration = (nowMs - timer.pausedAtMs).coerceAtLeast(0L)
            timer.copy(
                startedAtMs = timer.startedAtMs + pausedDuration,
                firstFiveEndMs = timer.firstFiveEndMs?.let { minOf(deadline, it + pausedDuration) },
                blockEndMs = minOf(deadline, timer.blockEndMs + pausedDuration),
                pomoPhaseEndMs = minOf(deadline, timer.pomoPhaseEndMs + pausedDuration),
                fullBlockEndMs = timer.fullBlockEndMs?.let { minOf(deadline, it + pausedDuration) },
                pausedAtMs = null,
            )
        }
        return state.copy(activeTimer = nextTimer)
    }

    fun setTimerMode(state: AppState, mode: TimerMode, nowMs: Long): AppState {
        val timer = state.activeTimer ?: return state
        if (timer.mode == mode) return state
        val effectiveNow = timer.pausedAtMs ?: nowMs
        val nowDt = TimeFormat.fromEpochMs(nowMs)
        val task = todayTasks(state, nowDt.toLocalDate(), TimeFormat.minOfDay(nowDt))
            .firstOrNull { it.id == timer.taskId && it.category == TaskCategory.STUDY } ?: return state
        val deadline = timerDeadline(state, timer)
        if (effectiveNow >= timer.blockEndMs || nowMs >= deadline) return syncWithClock(state, nowDt).state
        val origStartMs = if (timer.mode == TimerMode.MICRO_15)
            state.tasks[timer.taskId]?.startedAtMs ?: timer.startedAtMs else timer.startedAtMs
        val restoredEnd = if (timer.mode == TimerMode.MICRO_15) {
            val original = timer.fullBlockEndMs ?: (origStartMs + task.durationMin * 60_000L)
            minOf(deadline, maxOf(original, timer.blockEndMs))
        } else timer.blockEndMs
        val nextTimer = when (mode) {
            TimerMode.POMODORO -> {
                timer.copy(
                    mode = TimerMode.POMODORO,
                    fullBlockEndMs = null,
                    startedAtMs = origStartMs,
                    blockEndMs = restoredEnd,
                    pomoPhase = PomoPhase.WORK,
                    pomoPhaseEndMs = minOf(restoredEnd, effectiveNow + POMO_WORK_MS),
                    pomoCycle = 1,
                )
            }
            TimerMode.MICRO_15 -> {
                // 15-Minute Micro-Ignition: lowers resistance to starting to almost zero!
                val microEnd = minOf(deadline, effectiveNow + MICRO_15_MS)
                timer.copy(
                    mode = TimerMode.MICRO_15,
                    fullBlockEndMs = timer.blockEndMs,
                    startedAtMs = effectiveNow,
                    blockEndMs = microEnd,
                    pomoPhaseEndMs = microEnd,
                )
            }
            TimerMode.BLOCK -> {
                timer.copy(
                    mode = TimerMode.BLOCK,
                    fullBlockEndMs = null,
                    startedAtMs = origStartMs,
                    blockEndMs = restoredEnd,
                    pomoPhaseEndMs = restoredEnd,
                )
            }
        }
        return state.copy(activeTimer = nextTimer.copy(firstFiveEndMs = null))
    }

    fun reblockFromNow(state: AppState, now: LocalDateTime): AppState =
        DayReplanner.replan(state, now)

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
     * Only an explicit finish earns XP. The preferred transition policy also
     * applies to quick actions from notifications.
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
        if (prev.status != TaskStatus.ACTIVE || state.activeTimer?.taskId != taskId ||
            !acceptsTimerAction(state, state.activeTimer, now)) {
            return CompleteOutcome(state, CompleteResult.NOT_FOUND)
        }
        val paperOk = prev.paperChecked || forceConfirmPaper
        if (task.requiresPaperCheck && !paperOk) {
            return CompleteOutcome(state, CompleteResult.NEEDS_PAPER)
        }

        val nowMs = TimeFormat.toEpochMs(now)
        val nowMin = TimeFormat.minOfDay(now)
        val timer = state.activeTimer
        val refMs = timer.pausedAtMs ?: nowMs
        val savedMin = floor((timer.blockEndMs - refMs) / 60_000.0).toInt().coerceIn(0, task.durationMin)

        val xpGained = xpForTask(task)
        val updatedTasks = state.tasks.toMutableMap()
        updatedTasks[taskId] = prev.copy(
            status = TaskStatus.DONE,
            paperChecked = paperOk,
            completedAtMs = nowMs,
            savedMin = savedMin,
            goalAtCompletion = if (task.category == TaskCategory.STUDY)
                targetStudyGoalForTier(resolveEffectiveTier(state, date, nowMin)) else null,
        )

        var nextState = state.copy(
            tasks = updatedTasks,
            activeTimer = null,
            bonusMinutesToday = state.bonusMinutesToday + savedMin,
            focusXp = state.focusXp + xpGained,
            focusXpToday = state.focusXpToday + xpGained,
            earlyFinish = null,
            lastSkippedTaskId = null,
            skipCheckpoint = null,
        )

        val nextPending = followingTask(nextState, now, tasks, idx)
        nextState = afterExplicitAction(nextState, nextPending, now)

        val examIsolated = prev.reviewSubject != null || isExamPeriodActive(state, date)
        return CompleteOutcome(
            state = nextState,
            result = CompleteResult.OK,
            linkedLectureId = if (examIsolated) null else prev.linkedLectureId,
            xpGained = xpGained,
            savedMin = savedMin,
            nextTaskTitle = nextPending?.title,
            win = if (task.category == TaskCategory.STUDY) StudyCompanion.win(state, nextState, taskId, now) else null,
        )
    }

    private fun afterExplicitAction(state: AppState, next: TaskDef?, now: LocalDateTime): AppState {
        // A slot already in progress can still start with its true deadline.
        if (state.keepScheduledBreaks) return syncWithClock(state, now).state
        if (next == null || next.isFixedTime || isTaskLocked(next, state, now.toLocalDate())) return state
        return startTask(state, next.id, now, shiftFollowingAlarms = true)
    }

    private fun followingTask(state: AppState, now: LocalDateTime, previous: List<TaskDef>, index: Int): TaskDef? {
        val eligible = scheduledTasks(state, now.toLocalDate(), TimeFormat.minOfDay(now)).map { it.id }.toSet()
        return previous.drop(index + 1).firstOrNull { it.id in eligible && !isResolved(state.tasks[it.id]?.status) }
    }

    /**
     * A deliberate skip is separate from an elapsed, unrecorded window.
     */
    fun skipAndAdvance(state: AppState, taskId: String, now: LocalDateTime): SkipOutcome {
        val date = now.toLocalDate()
        val tasks = todayTasks(state, date, TimeFormat.minOfDay(now))
        val idx = tasks.indexOfFirst { it.id == taskId }
        if (idx == -1) return SkipOutcome(state)
        val task = tasks[idx]

        val updatedTasks = state.tasks.toMutableMap()
        val prev = updatedTasks[taskId] ?: TaskProgress()
        if (isResolved(prev.status) || state.lastActiveDate != date.toString()) return SkipOutcome(state)
        val timer = state.activeTimer
        if (timer != null) {
            if (timer.taskId != taskId || !acceptsTimerAction(state, timer, now)) return SkipOutcome(state)
        } else {
            // The waiting screen can skip only the visible, still available station.
            val minute = TimeFormat.minOfDay(now)
            val available = scheduledTasks(state, date, minute)
            val first = available.firstOrNull { !isResolved(state.tasks[it.id]?.status) }
            if (first?.id != taskId || minute >= effectiveTimes(first, available, state.alarmShift).second) return SkipOutcome(state)
        }
        updatedTasks[taskId] = prev.copy(status = TaskStatus.SKIPPED)

        var nextState = state.copy(
            tasks = updatedTasks,
            activeTimer = if (state.activeTimer?.taskId == taskId) null else state.activeTimer,
            earlyFinish = null,
            lastSkippedTaskId = taskId,
        )

        val nextPending = followingTask(nextState, now, tasks, idx)
        nextState = afterExplicitAction(nextState, nextPending, now)

        val launched = nextState.activeTimer?.taskId
        return SkipOutcome(
            state = nextState.copy(
                lastSkippedTaskId = taskId,
                skipCheckpoint = SkipCheckpoint(
                    target = state.tasks[taskId], timer = state.activeTimer, shift = state.alarmShift,
                    nextId = launched, nextProgress = launched?.let { state.tasks[it] },
                    launchedTimer = nextState.activeTimer, launchedProgress = launched?.let { nextState.tasks[it] },
                ),
            ),
            skippedTitle = task.title,
            nextTaskTitle = nextPending?.title,
        )
    }

    /** Do not undo over a different station, changed timer or subsequently linked lecture. */
    fun canUndoLastSkip(state: AppState): Boolean {
        val id = state.lastSkippedTaskId ?: return false
        val checkpoint = state.skipCheckpoint ?: return false
        if (state.tasks[id]?.status != TaskStatus.SKIPPED || state.activeTimer?.taskId != checkpoint.nextId) return false
        return checkpoint.nextId == null || (checkpoint.launchedTimer == state.activeTimer &&
            checkpoint.launchedProgress == state.tasks[checkpoint.nextId])
    }

    fun undoLastSkip(state: AppState, now: LocalDateTime): AppState {
        if (!canUndoLastSkip(state) || state.lastActiveDate != now.toLocalDate().toString()) return state
        val id = state.lastSkippedTaskId ?: return state
        val checkpoint = state.skipCheckpoint ?: return state
        val tasks = state.tasks.toMutableMap()
        fun restore(key: String, progress: TaskProgress?) {
            if (progress == null) tasks.remove(key) else tasks[key] = progress
        }
        restore(id, checkpoint.target)
        checkpoint.nextId?.let { restore(it, checkpoint.nextProgress) }
        return syncWithClock(state.copy(
            tasks = tasks, lastSkippedTaskId = null, skipCheckpoint = null,
            activeTimer = checkpoint.timer, alarmShift = checkpoint.shift,
        ), now).state
    }

    fun assignLectureToStudyBlock(
        state: AppState,
        lectureId: String,
        today: LocalDate,
        nowMin: Int = TimeFormat.minOfDay(NetworkClock.nowDateTime()),
    ): Pair<AppState, TaskDef?> {
        if (isExamPeriodActive(state, today)) return state to null
        val studyBlocks = scheduledTasks(state, today, nowMin).filter {
            it.category == TaskCategory.STUDY && state.tasks[it.id]?.reviewSubject == null
        }
        if (studyBlocks.isEmpty()) return state to null

        val target = studyBlocks.firstOrNull { state.tasks[it.id]?.status == TaskStatus.ACTIVE }
            ?: studyBlocks.firstOrNull { !isResolved(state.tasks[it.id]?.status) }
            ?: return state to null

        val updatedTasks = state.tasks.toMutableMap()
        val prev = updatedTasks[target.id] ?: TaskProgress()
        updatedTasks[target.id] = prev.copy(
            linkedLectureId = lectureId, paperChecked = prev.paperChecked && prev.linkedLectureId == lectureId,
        )
        return state.copy(tasks = updatedTasks) to target
    }

    /**
     * Resolves the ONE single stage card to display on Screen 1.
     */
    fun resolveStage(state: AppState, now: LocalDateTime): StageState {
        val date = now.toLocalDate()
        val tasks = scheduledTasks(state, date, TimeFormat.minOfDay(now))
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

        // Goal filtering is shared with alarm scheduling. A fixed school slot is always retained.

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
        val tomorrowDawnMs = nextDayDawnEpochMs(state, date)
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
        if (Seed.findLecture(lectureId) == null) return state
        val next = state.curriculum.toMutableMap()
        val prior = next[lectureId] ?: LectureProgress()
        next[lectureId] = prior.copy(done = done, confirmed = done)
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
        if (index !in 0 until count || state.streak.relapsedToday.getOrNull(index) == true) return state
        val streaks = MutableList(count) { i -> state.streak.pillarStreaks.getOrElse(i) { 0 } }
        val relapsed = MutableList(count) { i -> state.streak.relapsedToday.getOrElse(i) { false } }
        if (index in 0 until count) {
            streaks[index] = 0
            relapsed[index] = true
        }
        return state.copy(
            streak = state.streak.copy(
                current = 0,
                beforeRelapse = state.streak.beforeRelapse ?: state.streak.pillarStreaks,
                beforeRelapseOverall = state.streak.beforeRelapseOverall ?: state.streak.current,
                pillarStreaks = streaks,
                relapsedToday = relapsed,
                resetNotice = true,
            ),
        )
    }

    fun undoRelapsePillar(state: AppState, index: Int): AppState {
        val streak = state.streak
        if (streak.relapsedToday.getOrNull(index) != true) return state
        val relapsed = streak.relapsedToday.mapIndexed { i, value -> i != index && value }
        val any = relapsed.any { it }
        return state.copy(streak = streak.copy(
            pillarStreaks = streak.pillarStreaks.mapIndexed { i, n ->
                if (i == index) streak.beforeRelapse?.getOrNull(i) ?: n else n
            },
            current = if (any) 0 else streak.beforeRelapseOverall ?: streak.current,
            beforeRelapse = streak.beforeRelapse.takeIf { any },
            beforeRelapseOverall = streak.beforeRelapseOverall.takeIf { any },
            relapsedToday = relapsed,
            resetNotice = any,
        ))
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
        val list = (state.monthExams.filterNot { it.id == exam.id } + exam)
            .sortedBy { it.date ?: "9999-12-31" }
        return state.copy(monthExams = list)
    }
}
