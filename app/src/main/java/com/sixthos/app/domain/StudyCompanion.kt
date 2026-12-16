package com.sixthos.app.domain

import com.sixthos.app.data.*
import java.time.LocalDate
import java.time.LocalDateTime

/** A small invitation to start. All evidence of progress comes from confirmed study. */
object StudyCompanion {
    const val FIRST_FIVE_MS = 5 * 60_000L
    const val STEP_LIMIT = 72

    fun cleanStep(value: String): String = value.trim().take(STEP_LIMIT)
        .trimEnd { it.isHighSurrogate() }.replace(Regex("\\s+"), " ")

    fun cue(state: AppState, date: LocalDate, task: TaskDef): String {
        val progress = state.tasks[task.id]
        if (progress?.reviewSubject != null || StateEngine.isExamPeriodActive(state, date)) {
            return "اختبر نفسك بسؤال من الامتحان السابق"
        }
        val plan = state.todayPlan?.takeIf { it.date == date.toString() && task.id !in it.disabled }
        val subject = progress?.linkedLectureId?.let { Seed.findLecture(it)?.first?.id }
        val planned = plan?.subjects?.get(task.id)
        if (subject == null || planned == null || subject == planned) {
            plan?.firstSteps?.get(task.id)?.let(::cleanStep)?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return when (subject ?: planned) {
            "math" -> "جرّب أول خطوة في مسألة واحدة"
            "phys", "chem" -> "اكتب المعطيات والمطلوب لمسألة واحدة"
            "bio" -> "ارسم شكلاً واحداً من الذاكرة"
            "ar" -> "اقرأ مثالاً وحاول شرحه بصوتك"
            "en" -> "اكتب جملة بكلمة من الدرس"
            else -> if (task.requiresPaperCheck) "افتح الدفتر واكتب أول معطى" else "استرجع فكرتين من آخر درس"
        }
    }

    fun canBegin(timer: ActiveTimer, ms: Long): Boolean = timer.firstFiveEndMs == null &&
        timer.mode == TimerMode.BLOCK && timer.pausedAtMs == null && ms >= timer.startedAtMs &&
        timer.blockEndMs - ms > FIRST_FIVE_MS

    fun begin(state: AppState, shown: ActiveTimer, now: LocalDateTime): AppState {
        val ms = TimeFormat.toEpochMs(now)
        if (!canBegin(shown, ms) || !StateEngine.acceptsTimerAction(state, shown, now) ||
            state.tasks[shown.taskId]?.status != TaskStatus.ACTIVE ||
            StateEngine.templateTasks(state, now.toLocalDate()).none {
                it.id == shown.taskId && it.category == TaskCategory.STUDY
            }) return state
        return state.copy(activeTimer = shown.copy(firstFiveEndMs = ms + FIRST_FIVE_MS))
    }

    fun introEnd(timer: ActiveTimer, ms: Long): Long? {
        val effective = timer.pausedAtMs ?: ms
        return timer.firstFiveEndMs?.coerceAtMost(timer.blockEndMs)?.takeIf {
            timer.mode == TimerMode.BLOCK && it > effective && it - effective <= FIRST_FIVE_MS
        }
    }

    data class Win(val title: String, val detail: String)

    /** A transient acknowledgement. Never persist it or grant additional XP. */
    internal fun win(before: AppState, after: AppState, taskId: String, now: LocalDateTime): Win? {
        if (!after.showStudyRewards) return null
        val day = StudyHistory.snapshot(after, now.toLocalDate(), TimeFormat.minOfDay(now))
        val slot = day.studyBlocks.firstOrNull { it.id == taskId && it.status == TaskStatus.DONE } ?: return null
        if (slot.confirmedAway || before.tasks[taskId]?.status != TaskStatus.ACTIVE) return null
        val level = StateEngine.levelInfo(after.focusXp)
        val newLevel = level.level > StateEngine.levelInfo(before.focusXp).level
        val title = when {
            newLevel -> "المستوى ${level.level} · ${level.titleAr}"
            goalMet(day) && day.studyDone == day.studyGoal -> "حقّقت هدف اليوم"
            day.studyDone == 1 && returned(day) -> "رجعت وأنجزت أول كتلة"
            day.studyDone == 1 -> "أنجزت أول كتلة اليوم"
            else -> "أنجزت كتلة أخرى"
        }
        return Win(title, "دراسة اليوم · ${day.studyDone} من ${day.studyGoal}  ·  ${StudyHistory.STUDY_XP} نقطة")
    }

    enum class Period(val label: String) { MORNING("الصباح"), AFTERNOON("الظهر والعصر"), EVENING("المساء") }
    data class Week(
        val days: List<DayRecord?>,
        val studyDays: Int,
        val blocks: Int,
        val goals: Int,
        val returns: Int,
        val period: Period?,
    )

    /** True only when a later station has a confirmed result. Missing data stays unclassified. */
    fun returned(day: DayRecord): Boolean {
        val last = day.studyBlocks.filter { it.status == TaskStatus.DONE }.maxOfOrNull { it.startMin } ?: return false
        return day.studyBlocks.any { it.startMin < last && it.status in setOf(TaskStatus.EXPIRED, TaskStatus.SKIPPED) }
    }

    fun goalMet(day: DayRecord) = day.studyGoal != null && day.studyGoal > 0 && day.studyDone >= day.studyGoal

    fun week(state: AppState, now: LocalDateTime): Week {
        val date = now.toLocalDate()
        val days = (6 downTo 0).map { offset ->
            val key = date.minusDays(offset.toLong()).toString()
            val record = if (offset == 0 && state.lastActiveDate == key)
                StudyHistory.snapshot(state, date, TimeFormat.minOfDay(now))
            else state.history.lastOrNull { it.date == key }
            record?.takeIf { it.studyGoal != null }
        }
        val confirmed = days.filterNotNull().filter { it.studyDone > 0 }
        // Count distinct dates, never automatic opening times or reconstructed completion times.
        val counts = confirmed.flatMap { day ->
            day.studyBlocks.mapNotNull { slot ->
                if (slot.status != TaskStatus.DONE || slot.confirmedAway) return@mapNotNull null
                when (slot.completionMinute) {
                    in 0..719 -> Period.MORNING
                    in 720..1019 -> Period.AFTERNOON
                    in 1020..1439 -> Period.EVENING
                    else -> null
                }
            }.distinct()
        }.groupingBy { it }.eachCount()
        val best = counts.values.maxOrNull() ?: 0
        val period = counts.keys.singleOrNull { best >= 3 && counts[it] == best }
        return Week(days, confirmed.size, confirmed.sumOf { it.studyDone }, confirmed.count(::goalMet),
            confirmed.count(::returned), period)
    }
}
