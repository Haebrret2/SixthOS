package com.sixthos.app.domain

import com.sixthos.app.data.*
import java.time.LocalDate

/** The editor, alarms, midnight rollover and missing days all project the same date-specific plan. */
object DayPlanner {
    fun base(date: LocalDate, template: TemplateOverride): List<TaskDef> =
        if (StateEngine.resolveTemplate(date, template) == TemplateOverride.WEEKEND) Seed.WEEKEND_TASKS
        else Seed.WORKDAY_TASKS

    fun tomorrow(state: AppState, today: LocalDate): DayPlan {
        val date = today.plusDays(1)
        return planFor(state, date) ?: DayPlan(date.toString())
    }

    /** One-time transition for this student's term. Keep exams, progress and user re-enablement. */
    fun enterTerm(state: AppState, date: LocalDate): AppState =
        if (date < Seed.MID_YEAR_STUDY_START || state.midYearStarted) state
        else state.copy(midYearStarted = true, examPeriodMode = false, examEveMode = false)

    private fun withEdits(task: TaskDef, plan: DayPlan): TaskDef {
        val start = plan.startMinutes[task.id]?.takeIf { !task.isFixedTime && it in 0..(DayReplanner.BEDTIME - task.durationMin) }
            ?: task.startMin
        val timed = task.copy(startMin = start, endMin = start + task.durationMin)
        if (task.category != TaskCategory.STUDY) return timed
        val subject = Seed.SUBJECTS.firstOrNull { it.id == plan.subjects[task.id] } ?: return timed
        val paper = subject.id in setOf("math", "chem", "phys")
        return timed.copy(title = "دراسة: ${subject.name}", requiresPaperCheck = paper,
            hint = if (paper) "حلّ المسائل بالورقة والقلم" else "راجع الدرس ثم اختبر نفسك من الذاكرة")
    }

    /** Preserve the original station order so school and block identities stay stable. */
    fun rows(plan: DayPlan, date: LocalDate): List<TaskDef> = base(date, plan.template).map { withEdits(it, plan) }

    fun problem(plan: DayPlan, date: LocalDate): String? {
        if (plan.date != date.toString()) return "تغيّر التاريخ. افتح جدول الغد من جديد."
        val enabled = rows(plan, date).filterNot { it.id in plan.disabled }
        for ((index, task) in enabled.withIndex()) {
            if (plan.startMinutes[task.id]?.let { it != task.startMin } == true) {
                return if (task.isFixedTime) "وقت الدوام ثابت. يمكنك إلغاء الدوام لهذا اليوم."
                else "اختَر وقتاً ينتهي قبل موعد النوم أو عنده (٢١:٣٠)."
            }
            val prev = enabled.getOrNull(index - 1) ?: continue
            if (prev.endMin > task.startMin) {
                val time = TimeFormat.bidiLtr(TimeFormat.formatMinOfDay(prev.endMin))
                return "ينتهي وقت «${prev.title.substringAfter(": ")}» عند $time. عدّل الموعدين للحفاظ على الترتيب."
            }
        }
        return null
    }

    fun planFor(state: AppState, date: LocalDate): DayPlan? {
        val plan = state.todayPlan?.takeIf { it.date == date.toString() }
            ?: state.tomorrowPlan?.takeIf { it.date == date.toString() } ?: return null
        // Bad time edits in an import must not restore cancelled stations or break the next alarm.
        return if (problem(plan, date) == null) plan else plan.copy(startMinutes = emptyMap())
    }

    fun tasks(state: AppState, date: LocalDate): List<TaskDef> {
        val plan = state.todayPlan?.takeIf { it.date == date.toString() }
            ?: return base(date, state.templateOverride)
        if (StateEngine.resolveTemplate(date, plan.template) != StateEngine.resolveTemplate(date, state.templateOverride)) {
            return base(date, state.templateOverride)
        }
        val active = if (problem(plan, date) == null) plan else plan.copy(startMinutes = emptyMap())
        return rows(active, date).filterNot { it.id in active.disabled }
    }

    fun saveTomorrow(state: AppState, today: LocalDate, draft: DayPlan): AppState {
        val date = today.plusDays(1)
        if (state.lastActiveDate != today.toString() || problem(draft, date) != null) return state
        val tasks = base(date, draft.template)
        val ids = tasks.map { it.id }.toSet()
        val clean = draft.copy(
            firstSteps = draft.firstSteps.filterKeys { id ->
                id !in draft.disabled && tasks.any { it.id == id && it.category == TaskCategory.STUDY }
            }.mapValues { StudyCompanion.cleanStep(it.value) }.filterValues { it.isNotBlank() },
            disabled = draft.disabled.intersect(ids),
            startMinutes = draft.startMinutes.filter { (id, minute) ->
                tasks.any { it.id == id && !it.isFixedTime && minute != it.startMin && minute in 0..(DayReplanner.BEDTIME - it.durationMin) }
            },
            subjects = draft.subjects.filter { (id, subject) ->
                tasks.any { it.id == id && it.category == TaskCategory.STUDY } && Seed.SUBJECTS.any { it.id == subject }
            },
        )
        return state.copy(tomorrowPlan = clean.takeUnless { it == DayPlan(date.toString()) })
    }

    /** Do not leak today's timer, user tier, shift or outcomes into a future date. */
    fun project(state: AppState, date: LocalDate): AppState {
        val plan = planFor(state, date)
        return enterTerm(AppState(
            lastActiveDate = date.toString(), todayPlan = plan,
            templateOverride = plan?.template ?: TemplateOverride.AUTO,
            monthExams = state.monthExams, examPeriodMode = state.examPeriodMode,
            midYearStarted = state.midYearStarted,
        ), date)
    }
}
