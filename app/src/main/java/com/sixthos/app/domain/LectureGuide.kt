package com.sixthos.app.domain

import com.sixthos.app.data.*
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.floor

/** Suggestions are read-only. The user chooses a lecture and reports their actual position. */
object LectureGuide {
    data class Choice(val subject: SubjectDef, val lecture: LectureDef)

    fun available(state: AppState): List<Choice> = Seed.SUBJECTS.flatMap { subject ->
        CurriculumPlan.lectures(state, subject).filter { state.curriculum[it.id]?.done != true }.map { Choice(subject, it) }
    }.sortedByDescending { it.lecture.id in state.midYearLectureIds }

    private fun normalized(text: String): String = buildString {
        for (c in text.lowercase()) when (c) {
            'أ','إ','آ','ٱ' -> append('ا')
            'ى' -> append('ي')
            'ة' -> append('ه')
            'ـ', in 'ً'..'ْ' -> Unit
            in '٠'..'٩' -> append(c - '٠')
            else -> append(c)
        }
    }

    fun filter(choices: List<Choice>, subject: String?, query: String): List<Choice> {
        val words = normalized(query).split(Regex("\\s+")).filter { it.isNotBlank() }
        return choices.filter { choice ->
            (subject == null || subject == choice.subject.id) && (words.isEmpty() ||
                normalized("${choice.subject.name} ${choice.lecture.title}").let { haystack -> words.all { it in haystack } })
        }
    }

    fun suggestion(state: AppState, date: LocalDate, taskId: String?, choices: List<Choice> = available(state)): Choice? {
        if (StateEngine.isExamPeriodActive(state, date) || state.tasks[taskId]?.reviewSubject != null) return null
        val linkedId = state.tasks[taskId]?.linkedLectureId
        choices.firstOrNull { it.lecture.id == linkedId }?.let { return it }
        val planned = state.todayPlan?.takeIf { it.date == date.toString() }?.subjects?.get(taskId)
        val matching = if (planned == null) choices else choices.filter { it.subject.id == planned }
        val candidates = matching.filter { it.lecture.id in state.midYearLectureIds }.ifEmpty { matching }
        return candidates.firstOrNull { CurriculumPlan.bookmark(state, it.lecture) > 0 }
            ?: candidates.firstOrNull()?.takeIf { planned != null || it.lecture.id in state.midYearLectureIds }
    }

    /** Use remaining time and the syllabus multiplier to size one study segment. */
    fun segmentEnd(state: AppState, choice: Choice, minutesLeft: Int): Int {
        val start = CurriculumPlan.bookmark(state, choice.lecture)
        val room = floor(minutesLeft.coerceAtLeast(0) / choice.subject.multiplier).toInt()
        return minOf(start + room, choice.lecture.minutes)
    }

    fun bind(state: AppState, shown: ActiveTimer, id: String?, now: LocalDateTime): AppState {
        if (!StateEngine.acceptsTimerAction(state, shown, now)) return state
        val progress = state.tasks[shown.taskId] ?: return state
        val date = now.toLocalDate()
        if (progress.status != TaskStatus.ACTIVE || progress.reviewSubject != null || StateEngine.isExamPeriodActive(state, date)) return state
        if (StateEngine.templateTasks(state, date).none { it.id == shown.taskId && it.category == TaskCategory.STUDY }) return state
        if (id != null && available(state).none { it.lecture.id == id }) return state
        if (progress.linkedLectureId == id) return state
        return state.copy(tasks = state.tasks + (shown.taskId to progress.copy(linkedLectureId = id, paperChecked = false)))
    }
}
