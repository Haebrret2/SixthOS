package com.sixthos.app

import com.sixthos.app.data.*
import com.sixthos.app.domain.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class PlannerSweepTest {
    private val date = LocalDate.of(2026, 12, 17)

    @Test fun deliberateEveningOnlyPlanRetainsFullTimeAndOneMissLeavesARescue() {
        for ((disabled, end) in listOf(setOf("w2", "w6") to date.atTime(19, 0), setOf("w2") to date.atTime(18, 15))) {
            val plan = DayPlan(date.toString(), disabled = disabled)
            val start = DayPlanner.project(AppState(tomorrowPlan = plan), date)
            for (minute in listOf(1050, 1080, 1094)) {
                val now = date.atStartOfDay().plusMinutes(minute.toLong())
                val active = StateEngine.syncWithClock(start, now).state
                assertEquals(TimeFormat.toEpochMs(end), active.activeTimer?.blockEndMs)
                assertEquals(1, StateEngine.studyGoal(active, date, minute))
            }
        }
    }

    @Test fun unopenedAndRunningDaysAgreeForEveryStationCombination() {
        for (template in listOf(TemplateOverride.WORKDAY, TemplateOverride.WEEKEND)) {
            val slots = DayPlanner.base(date, template)
            val boundaries = (slots.flatMap { listOf(it.startMin, it.startMin + 45, it.startMin + 75, it.endMin) } +
                listOf(0, 1080, 1095, 1200, 1290, 1439)).distinct().sorted()
            for (mask in 0 until (1 shl slots.size)) {
                val disabled = slots.filterIndexed { index, _ -> mask and (1 shl index) != 0 }.map { it.id }.toSet()
                val plan = DayPlan(date.toString(), template, disabled)
                val base = DayPlanner.project(AppState(tomorrowPlan = plan), date)
                var warm = base
                for (minute in boundaries) {
                    val instant = date.atStartOfDay().plusMinutes(minute.toLong())
                    warm = StateEngine.syncWithClock(warm, instant).state
                    val cold = StateEngine.syncWithClock(base, instant).state
                    val label = "$template $disabled $instant"
                    assertEquals(label, cold.activeTimer?.taskId, warm.activeTimer?.taskId)
                    assertEquals(label, cold.activeTimer?.blockEndMs, warm.activeTimer?.blockEndMs)
                    assertTrue(label, disabled.intersect(warm.tasks.keys).isEmpty())
                    assertEquals(label, 0, warm.focusXpToday)
                }
            }
        }
    }
}
