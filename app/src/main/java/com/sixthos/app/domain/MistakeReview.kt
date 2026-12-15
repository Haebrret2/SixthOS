package com.sixthos.app.domain

import com.sixthos.app.data.AppState
import com.sixthos.app.data.MistakeItem
import java.time.LocalDate

/** A voluntary round is limited to three prompts. No automatic marks, XP or schedule changes. */
object MistakeReview {
    const val ROUND_SIZE = 3
    private val intervals = listOf(1L, 3L, 7L, 14L)

    private fun date(raw: String?): LocalDate? = raw?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    fun due(item: MistakeItem, today: LocalDate): Boolean =
        !item.mastered && (date(item.lastReviewDate) ?: LocalDate.MIN) < today &&
            (date(item.nextReviewDate) ?: LocalDate.MIN) <= today

    fun round(items: List<MistakeItem>, today: LocalDate): List<MistakeItem> =
        items.filter { due(it, today) }
            .sortedWith(compareBy({ date(it.nextReviewDate) ?: date(it.createdDate) ?: LocalDate.MIN }, { it.id }))
            .take(ROUND_SIZE)

    fun nextDate(item: MistakeItem): LocalDate? = date(item.nextReviewDate)

    fun record(state: AppState, card: MistakeItem, today: LocalDate, recalled: Boolean): AppState {
        if (state.lastActiveDate != today.toString() || !due(card, today)) return state
        val index = state.mistakes.indexOfFirst { it.id == card.id }
        if (index < 0 || state.mistakes[index] != card) return state
        val step = card.reviewStep.coerceIn(0, intervals.lastIndex)
        val wait = if (recalled) intervals[step] else 1L
        val updated = card.copy(
            reviewStep = if (recalled) (step + 1).coerceAtMost(intervals.lastIndex) else 0,
            lastReviewDate = today.toString(),
            nextReviewDate = today.plusDays(wait).toString(),
        )
        return state.copy(mistakes = state.mistakes.toMutableList().apply { set(index, updated) })
    }

    /** Only the owner marks mastery. Reopening a mastered item makes it due again. */
    fun toggleMastery(card: MistakeItem): MistakeItem =
        if (card.mastered) card.copy(mastered = false, lastReviewDate = null, nextReviewDate = null, reviewStep = 0)
        else card.copy(mastered = true)
}
