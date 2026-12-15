package com.sixthos.app.domain

import com.sixthos.app.data.AppState
import com.sixthos.app.data.DayTier
import com.sixthos.app.data.LectureDef
import com.sixthos.app.data.LectureProgress
import com.sixthos.app.data.Seed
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

    fun metrics(state: AppState): Metrics {
        var total = 0
        var done = 0
        var video = 0
        var weighted = 0.0
        for (subject in Seed.SUBJECTS) {
            for (lecture in subject.lectures) {
                if (subject.id == "ar" && lecture.optional && !state.arabicOptionalIncluded) continue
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

    fun capacityMinutes(days: Int, tier: DayTier): Int =
        days.coerceAtLeast(0) * StateEngine.targetStudyGoalForTier(tier) * StateEngine.studyMinutesForTier(tier)
}
