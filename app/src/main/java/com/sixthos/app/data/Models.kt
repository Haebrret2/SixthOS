package com.sixthos.app.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
enum class TemplateOverride {
    AUTO,
    WORKDAY,
    WEEKEND,
}

@Immutable
@Serializable
enum class TaskCategory {
    ROUTINE,
    STUDY,
    SCHOOL,
    NAP,
    WORKOUT,
    CYBER,
    READING,
}

@Immutable
@Serializable
enum class TaskStatus {
    PENDING,
    ACTIVE,
    DONE,
    SKIPPED,
    EXPIRED,
}

@Immutable
@Serializable
enum class DayTier {
    AUTO,
    TIER_A,
    TIER_B,
    TIER_C,
}

@Immutable
@Serializable
enum class TimerMode {
    BLOCK,
    POMODORO,
    MICRO_15,
}

@Immutable
@Serializable
enum class PomoPhase {
    WORK,
    REST,
}

@Immutable
@Serializable
enum class AlarmStyle {
    FULL,
    NOTIFY,
}

@Immutable
@Serializable
enum class AlarmCategory(val labelAr: String) {
    DAWN("منبه الاستيقاظ الفجري"),
    STUDY("منبه بدء الكتلة الدراسية"),
    NAP("منبه إنهاء القيلولة"),
    WORKOUT("منبه التمرين"),
    READING("منبه القراءة"),
    CYBER("منبه الأمن السيبراني"),
    CUSTOM("منبه مخصص"),
}

@Immutable
@Serializable
enum class Ringtone(val titleAr: String) {
    TASK_STRIKE("جرس الانتقال القوي (١٠ث)"),
    DAWN_RADAR("رادار الفجر المتصاعد"),
    NAP_SIREN("منبه القيلولة الحاسم"),
    FOCUS_BELL("جرس الكتلة الذهبية"),
    WORKOUT_PULSE("نبض التمرين"),
}

@Immutable
data class TaskDef(
    val id: String,
    val startMin: Int,
    val endMin: Int,
    val title: String,
    val category: TaskCategory,
    val requiresPaperCheck: Boolean = false,
    val isFixedTime: Boolean = false,
    val isRewardLocked: Boolean = false,
    val hint: String = "",
) {
    val durationMin: Int get() = (endMin - startMin).coerceAtLeast(1)
}

@Immutable
@Serializable
data class TaskProgress(
    val status: TaskStatus = TaskStatus.PENDING,
    val linkedLectureId: String? = null,
    val paperChecked: Boolean = false,
    val note: String = "",
    val startedAtMs: Long? = null,
    val completedAtMs: Long? = null,
    val savedMin: Int = 0,
    val confirmedAway: Boolean = false,
    val goalAtCompletion: Int? = null,
    val reviewSubject: String? = null,
    val plannedStartMin: Int? = null,
)

@Immutable
@Serializable
data class ActiveTimer(
    val taskId: String,
    val startedAtMs: Long,
    val blockEndMs: Long,
    val mode: TimerMode = TimerMode.BLOCK,
    val pomoPhase: PomoPhase = PomoPhase.WORK,
    val pomoPhaseEndMs: Long = blockEndMs,
    val pomoCycle: Int = 1,
    val pausedAtMs: Long? = null,
    // Keep the full block deadline while temporarily working in a 15-minute spark.
    val fullBlockEndMs: Long? = null,
    // A visual interval within a full block, never an alarm boundary.
    val firstFiveEndMs: Long? = null,
) {
    val nextBoundaryMs: Long get() =
        if (mode == TimerMode.POMODORO) minOf(blockEndMs, pomoPhaseEndMs) else blockEndMs
}

@Immutable
@Serializable
data class EarlyFinish(
    val fromTaskId: String,
    val savedMinutes: Int,
    val nextTaskId: String,
)

@Immutable
@Serializable
data class AlarmShift(
    val fromTaskId: String,
    val minutesEarlier: Int,
)

@Immutable
@Serializable
data class DayRecord(
    val date: String,
    val doneCount: Int,
    val totalCount: Int,
    val ratePercent: Int,
    val bonusMinutes: Int,
    // Null means a pre-3.4 all-stations record, not a zero-study day.
    val studyGoal: Int? = null,
    val studyBlocks: List<StudyBlockRecord> = emptyList(),
) {
    val studyDone: Int get() = studyBlocks.count { it.status == TaskStatus.DONE }
    val hasStudyResult: Boolean get() = studyGoal != null &&
        (studyDone > 0 || studyBlocks.any { it.status == TaskStatus.SKIPPED })
}

@Immutable
@Serializable
data class StudyBlockRecord(
    val id: String = "",
    val title: String = "",
    val startMin: Int = 0,
    val status: TaskStatus = TaskStatus.EXPIRED,
    val requiresPaper: Boolean = false,
    val confirmedAway: Boolean = false,
    // Only a live, explicit confirmation has a known time.
    val completionMinute: Int? = null,
)

@Immutable
@Serializable
data class SkipCheckpoint(
    val target: TaskProgress? = null,
    val timer: ActiveTimer? = null,
    val shift: AlarmShift? = null,
    val nextId: String? = null,
    val nextProgress: TaskProgress? = null,
    val launchedTimer: ActiveTimer? = null,
    val launchedProgress: TaskProgress? = null,
)

@Immutable
data class LectureDef(
    val id: String,
    val title: String,
    val minutes: Int,
    val optional: Boolean = false,
)

@Immutable
@Serializable
data class LectureProgress(
    val done: Boolean = false,
    val confirmed: Boolean = false,
    val positionMin: Int = 0,
)

@Immutable
data class SubjectDef(
    val id: String,
    val name: String,
    val teacher: String,
    val playlistUrl: String?,
    val colorHex: Long,
    val multiplier: Double,
    val confirmLabel: String,
    val lectures: List<LectureDef>,
)

@Immutable
@Serializable
data class MonthExam(
    val id: String,
    val date: String? = null,
    val dateLabel: String,
    val subject: String,
    val scope: String = "",
    val done: Boolean = false,
)

@Immutable
@Serializable
data class MistakeItem(
    val id: String,
    val subjectId: String,
    val chapter: String = "",
    val question: String,
    val solution: String,
    val mastered: Boolean = false,
    val createdDate: String,
    val lastReviewDate: String? = null,
    val nextReviewDate: String? = null,
    val reviewStep: Int = 0,
)

@Immutable
@Serializable
data class WorkoutState(
    val cycleIndex: Int = 0,
    val lastDoneDate: String = "",
)

@Immutable
@Serializable
data class ReadingLog(
    val id: String,
    val date: String,
    val bookName: String,
    val minutes: Int,
    val toPage: Int,
)

@Immutable
@Serializable
data class ReadingState(
    val bookName: String = "أصل الحياة والخلية الأولى",
    val currentPage: Int = 0,
    val targetPage: Int = 300,
    val logs: List<ReadingLog> = emptyList(),
)

@Immutable
@Serializable
data class CyberLog(
    val id: String,
    val date: String,
    val topic: String,
    val minutes: Int,
)

@Immutable
@Serializable
data class StreakState(
    val current: Int = 0,
    val best: Int = 0,
    val lastConfirmedDate: String = "",
    val todayPillars: List<Boolean> = listOf(false, false, false, false),
    val resetNotice: Boolean = false,
    val pillarStreaks: List<Int> = listOf(0, 0, 0, 0),
    val pillarBest: List<Int> = listOf(0, 0, 0, 0),
    val relapsedToday: List<Boolean> = listOf(false, false, false, false),
    val beforeRelapse: List<Int>? = null,
    val beforeRelapseOverall: Int? = null,
)

@Immutable
@Serializable
data class AbsenceLog(
    val id: String,
    val date: String,
    val deltaDays: Int,
    val deltaLessons: Int,
    val note: String = "",
)

@Immutable
@Serializable
data class AbsenceState(
    val daysUsed: Int = 0,
    val partialLessons: Int = 0,
    val maxDays: Int = 25,
    val log: List<AbsenceLog> = emptyList(),
)

@Immutable
@Serializable
data class AlarmSetting(
    val enabled: Boolean = true,
    val style: AlarmStyle = AlarmStyle.NOTIFY,
    val ringtone: Ringtone = Ringtone.FOCUS_BELL,
    val puzzle: Boolean = false,
)

@Immutable
@Serializable
data class CustomAlarm(
    val id: String,
    val hhmm: String,
    val label: String,
    val category: AlarmCategory = AlarmCategory.CUSTOM,
    val ringtone: Ringtone = Ringtone.FOCUS_BELL,
    val days: Set<Int>,
    val enabled: Boolean = true,
    val puzzle: Boolean = false,
)

@Immutable
@Serializable
data class Snooze(
    val id: String,
    val originalAlarmId: String,
    val label: String,
    val fireAtMs: Long,
    val ringtone: Ringtone,
    val category: AlarmCategory,
    val taskId: String? = null,
    val puzzle: Boolean = false,
)

@Immutable
@Serializable
data class AlarmOccurrence(
    val id: String,
    val key: String,
    val triggerAtMs: Long,
    val label: String,
    val category: AlarmCategory,
    val ringtone: Ringtone,
    val style: AlarmStyle,
    val puzzle: Boolean = false,
    val taskId: String? = null,
    val isSnooze: Boolean = false,
    val isCustom: Boolean = false,
    val durationSec: Int = 10,
    val subtitle: String = "",
) {
    val categoryLabel: String get() = when {
        isSnooze -> "تذكير"
        !isCustom && id.startsWith("timer_") -> "تنبيه المؤقّت"
        !isCustom && id == "w4" -> "دوام المدرسة"
        else -> category.labelAr
    }
}

@Immutable
data class WeekPlan(
    val index: Int,
    val from: String,
    val to: String,
    val title: String,
    val bullets: List<String> = emptyList(),
    val morning: String = "",
    val afternoon: String = "",
    val evening: String = "",
    val note: String = "",
)

/** One Baghdad calendar date. Disabled slots are absent, never SKIPPED. */
@Immutable
@Serializable
data class DayPlan(
    val date: String = "",
    val template: TemplateOverride = TemplateOverride.AUTO,
    val disabled: Set<String> = emptySet(),
    val startMinutes: Map<String, Int> = emptyMap(),
    val subjects: Map<String, String> = emptyMap(),
    val silenceNap: Boolean = false,
    val firstSteps: Map<String, String> = emptyMap(),
)

@Immutable
@Serializable
data class AppState(
    val version: Int = 1,
    val lastActiveDate: String = "",
    val templateOverride: TemplateOverride = TemplateOverride.AUTO,
    val examEveMode: Boolean = false,
    val tasks: Map<String, TaskProgress> = emptyMap(),
    val activeTimer: ActiveTimer? = null,
    val bonusMinutesToday: Int = 0,
    val earlyFinish: EarlyFinish? = null,
    val alarmShift: AlarmShift? = null,
    val history: List<DayRecord> = emptyList(),
    val curriculum: Map<String, LectureProgress> = emptyMap(),
    val arabicOptionalIncluded: Boolean = true,
    val monthExams: List<MonthExam> = Seed.defaultMonthExams(),
    val workout: WorkoutState = WorkoutState(),
    val reading: ReadingState = ReadingState(),
    val cyberLogs: List<CyberLog> = emptyList(),
    val streak: StreakState = StreakState(),
    val absence: AbsenceState = AbsenceState(),
    val mistakes: List<MistakeItem> = emptyList(),
    val blockAlarmOverrides: Map<String, AlarmSetting> = emptyMap(),
    val customAlarms: List<CustomAlarm> = emptyList(),
    val snoozes: List<Snooze> = emptyList(),
    val snoozedKeys: List<String> = emptyList(),
    val firedKeys: List<String> = emptyList(),
    val onboardingDismissed: Boolean = false,
    val focusXp: Int = 0,
    val focusXpToday: Int = 0,
    val cyberManualUnlockDate: String = "",
    val lastSkippedTaskId: String? = null,
    val skipCheckpoint: SkipCheckpoint? = null,
    val examPeriodMode: Boolean = true,
    val examsInitializedV31: Boolean = false,
    val dayTier: DayTier = DayTier.AUTO,
    val keepScheduledBreaks: Boolean = false,
    val todayPlan: DayPlan? = null,
    val tomorrowPlan: DayPlan? = null,
    val midYearStarted: Boolean = false,
    // Empty keeps the complete syllabus. Choosing a subset never changes progress.
    val midYearLectureIds: Set<String> = emptySet(),
    val showStudyRewards: Boolean = true,
)
