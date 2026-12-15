package com.sixthos.app.domain

import com.sixthos.app.data.AppState
import com.sixthos.app.data.DayTier
import com.sixthos.app.data.LectureDef
import com.sixthos.app.data.LectureProgress
import com.sixthos.app.data.Seed
import com.sixthos.app.data.SubjectDef
import java.time.LocalDate
import kotlin.math.roundToInt

/** Video bookmarks are explicit and absolute. Never infer a position from a timer or the alarm log. */
object CurriculumPlan {
    data class Metrics(
        val done: Int,
        val total: Int,
        val remainingVideoMin: Int,
        val remainingWeightedMin: Int,
    ) {
        val percent: Int get() = if (total == 0) 0 else (done * 100.0 / total).roundToInt()
    }

    fun bookmark(state: AppState, lecture: LectureDef): Int =
        (state.curriculum[lecture.id]?.positionMin ?: 0).coerceIn(0, (lecture.minutes - 1).coerceAtLeast(0))

    fun remaining(state: AppState, lecture: LectureDef): Int =
        if (state.curriculum[lecture.id]?.done == true) 0 else lecture.minutes - bookmark(state, lecture)

    fun savePosition(state: AppState, id: String, minute: Int): AppState {
        val lecture = Seed.findLecture(id)?.second ?: return state
        val prior = state.curriculum[id] ?: LectureProgress()
        if (prior.done || minute !in 0 until lecture.minutes || prior.positionMin == minute) return state
        val updated = prior.copy(positionMin = minute)
        val next = if (updated == LectureProgress()) state.curriculum - id else state.curriculum + (id to updated)
        return state.copy(curriculum = next)
    }

    fun lectures(state: AppState, subject: SubjectDef, selection: Set<String>? = null): List<LectureDef> =
        subject.lectures.filter {
            (subject.id != "ar" || !it.optional || state.arabicOptionalIncluded) &&
                (selection == null || it.id in selection)
        }

    fun setScope(state: AppState, ids: Set<String>): AppState {
        val valid = ids.filterTo(mutableSetOf()) { Seed.findLecture(it) != null }
        return if (valid == state.midYearLectureIds) state else state.copy(midYearLectureIds = valid)
    }

    fun metrics(state: AppState, selection: Set<String>? = null): Metrics {
        var total = 0
        var done = 0
        var video = 0
        var weighted = 0.0
        for (subject in Seed.SUBJECTS) {
            for (lecture in lectures(state, subject, selection)) {
                total++
                if (state.curriculum[lecture.id]?.done == true) done++
                val minutes = remaining(state, lecture)
                video += minutes
                weighted += minutes * subject.multiplier
            }
        }
        return Metrics(done, total, video, weighted.roundToInt())
    }

    /** Whole days only. As in todayTasks, upcoming monthly exams reserve study time for review. */
    fun availableDays(state: AppState, today: LocalDate): Int? {
        val deadline = Seed.MID_YEAR_EXAM_DATE
        var firstDay = today.plusDays(1)
        if (state.examPeriodMode) {
            for (exam in state.monthExams.filterNot { it.done }) {
                val examDay = runCatching { LocalDate.parse(exam.date) }.getOrNull() ?: return null
                if (examDay >= deadline) return 0
                if (examDay >= firstDay) firstDay = examDay.plusDays(1)
            }
        }
        return TimeFormat.daysBetween(firstDay, deadline).coerceAtLeast(0)
    }

    /** Tomorrow's cancellations reduce capacity only if tomorrow is among the usable days. */
    fun capacityForPlan(state: AppState, today: LocalDate, days: Int, tier: DayTier): Int {
        val full = capacityMinutes(days, tier)
        if (days <= 0 || today.plusDays(1) >= Seed.MID_YEAR_EXAM_DATE || state.tomorrowPlan == null) return full
        val calendarDays = TimeFormat.daysBetween(today.plusDays(1), Seed.MID_YEAR_EXAM_DATE)
        if (days != calendarDays) return full
        val date = today.plusDays(1)
        val planned = StateEngine.templateTasks(DayPlanner.project(state, date), date).count {
            it.category == com.sixthos.app.data.TaskCategory.STUDY
        }
        val missed = (StateEngine.targetStudyGoalForTier(tier) - planned).coerceAtLeast(0)
        return (full - missed * StateEngine.studyMinutesForTier(tier)).coerceAtLeast(0)
    }

    fun capacityMinutes(days: Int, tier: DayTier): Int =
        days.coerceAtLeast(0) * StateEngine.targetStudyGoalForTier(tier) * StateEngine.studyMinutesForTier(tier)
}
