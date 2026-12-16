package com.sixthos.app.ui

import android.content.Context
import com.sixthos.app.alarm.AlarmScheduler
import com.sixthos.app.alarm.SoundPlayer
import com.sixthos.app.data.ActiveTimer
import com.sixthos.app.data.AlarmSetting
import com.sixthos.app.data.AppState
import com.sixthos.app.data.CustomAlarm
import com.sixthos.app.data.DayTier
import com.sixthos.app.data.DayPlan
import com.sixthos.app.data.MistakeItem
import com.sixthos.app.data.MonthExam
import com.sixthos.app.data.Repository
import com.sixthos.app.data.Ringtone
import com.sixthos.app.data.Seed
import com.sixthos.app.data.TaskDef
import com.sixthos.app.data.TaskProgress
import com.sixthos.app.data.TemplateOverride
import com.sixthos.app.data.TimerMode
import com.sixthos.app.domain.CompleteOutcome
import com.sixthos.app.domain.CompleteResult
import com.sixthos.app.domain.SkipOutcome
import com.sixthos.app.domain.CurriculumPlan
import com.sixthos.app.domain.MistakeReview
import com.sixthos.app.domain.StateEngine
import com.sixthos.app.domain.StudyCompanion
import com.sixthos.app.domain.StudyHistory
import com.sixthos.app.domain.DayReplanner
import com.sixthos.app.domain.LectureGuide
import com.sixthos.app.domain.DayPlanner
import com.sixthos.app.domain.TimeFormat
import java.time.LocalDate
import com.sixthos.app.time.NetworkClock

class AppActions(
    context: Context,
    private val onShowMessage: (String) -> Unit,
    private val onShowUndoableMessage: (String, String, () -> Unit) -> Unit = { msg, _, _ -> onShowMessage(msg) },
) {
    private val appCtx = context.applicationContext

    private fun rescheduleAll() {
        AlarmScheduler.rescheduleAlarms(appCtx)
        AlarmScheduler.rescheduleTimerAlert(appCtx)
    }

    fun syncWithClock() {
        AlarmScheduler.syncAndScheduleAll(appCtx)
    }

    fun startTask(taskId: String, shiftFollowingAlarms: Boolean, micro: Boolean = false) {
        val now = NetworkClock.nowDateTime()
        val result = Repository.update { s ->
            val started = StateEngine.startTask(s, taskId, now, shiftFollowingAlarms)
            if (micro && started.activeTimer?.taskId == taskId) {
                StateEngine.setTimerMode(started, TimerMode.MICRO_15, TimeFormat.toEpochMs(now))
            } else started
        }
        if (result.activeTimer?.taskId != taskId) onShowMessage("هذه المحطة غير متاحة الآن")
        rescheduleAll()
    }

    fun reportStudy(date: LocalDate, taskId: String, done: Boolean, paperConfirmed: Boolean) {
        val now = NetworkClock.nowDateTime()
        Repository.update { state -> StudyHistory.report(state, now, date, taskId, done, paperConfirmed) }
        if (date == now.toLocalDate()) syncWithClock()
    }

    private fun changedStation() {
        syncWithClock()
        onShowMessage("تغيّر وقت المحطة. إذا درستَ، يمكنك تسجيلها من سجلّ الدراسة.")
    }

    private fun editVisibleTimer(shown: ActiveTimer, change: (AppState, Long) -> AppState): Boolean {
        var current = false
        Repository.update { state ->
            val now = NetworkClock.nowDateTime()
            current = StateEngine.acceptsTimerAction(state, shown, now)
            if (current) change(state, TimeFormat.toEpochMs(now)) else state
        }
        if (current) rescheduleAll() else changedStation()
        return current
    }

    fun beginFirstFive(shown: ActiveTimer) {
        var accepted = false
        Repository.update { state ->
            StudyCompanion.begin(state, shown, NetworkClock.nowDateTime()).also { accepted = it != state }
        }
        // This changes only what is displayed. Leave the existing OS alarm in place.
        if (!accepted) {
            syncWithClock()
            onShowMessage("تغيّر الوقت، تابع من المؤقّت الحالي")
        }
    }

    fun extendActiveTimer(shown: ActiveTimer, extraMinutes: Int = 10) {
        var extended = false
        val accepted = editVisibleTimer(shown) { state, _ ->
            StateEngine.extendActiveTimer(state, extraMinutes).also { extended = it != state }
        }
        if (accepted) onShowMessage(if (extended) "أضفنا $extraMinutes دقائق" else "لا تتّسع الفترة قبل الموعد التالي للتمديد")
    }

    fun togglePauseTimer(shown: ActiveTimer) {
        editVisibleTimer(shown, StateEngine::togglePauseTimer)
    }

    fun setTimerMode(shown: ActiveTimer, mode: TimerMode) {
        editVisibleTimer(shown) { state, ms -> StateEngine.setTimerMode(state, mode, ms) }
    }

    fun syncPomodoroAdvance() = syncWithClock()

    fun completeAndAdvance(taskId: String, forceConfirmPaper: Boolean = false): CompleteOutcome {
        var outcome = CompleteOutcome(Repository.state.value, CompleteResult.NOT_FOUND)
        Repository.update { s ->
            outcome = StateEngine.completeAndAdvance(
                state = s,
                taskId = taskId,
                now = NetworkClock.nowDateTime(),
                forceConfirmPaper = forceConfirmPaper,
            )
            outcome.state
        }
        if (outcome.result == CompleteResult.NOT_FOUND) changedStation()
        if (outcome.result == CompleteResult.OK) {
            rescheduleAll()
            if (outcome.state.showStudyRewards && outcome.win == null) onShowMessage("أحسنت! +${outcome.xpGained} نقطة تركيز")
        }
        return outcome
    }

    fun skipAndAdvance(taskId: String): SkipOutcome {
        var outcome = SkipOutcome(Repository.state.value)
        Repository.update { s ->
            outcome = StateEngine.skipAndAdvance(s, taskId, NetworkClock.nowDateTime())
            outcome.state
        }
        if (outcome.skippedTitle.isEmpty()) {
            changedStation()
            return outcome
        }
        rescheduleAll()
        onShowUndoableMessage(
            "تخطّيت هذه المحطة",
            "تراجع",
        ) {
            if (Repository.state.value.lastSkippedTaskId == taskId) undoLastSkip()
        }
        return outcome
    }

    fun undoLastSkip() {
        Repository.update { s ->
            StateEngine.undoLastSkip(s, NetworkClock.nowDateTime())
        }
        rescheduleAll()
    }

    fun unlockCyberAndStart(taskId: String) {
        Repository.update { s ->
            val unlocked = StateEngine.unlockCyberForToday(s, NetworkClock.today())
            StateEngine.startTask(unlocked, taskId, NetworkClock.nowDateTime(), shiftFollowingAlarms = true)
        }
        rescheduleAll()
    }

    fun setTaskPaperChecked(taskId: String, checked: Boolean) {
        Repository.update { s ->
            val map = s.tasks.toMutableMap()
            val cur = map[taskId] ?: TaskProgress()
            map[taskId] = cur.copy(paperChecked = checked)
            s.copy(tasks = map)
        }
    }

    fun setTaskNote(taskId: String, note: String) {
        Repository.update { s ->
            val map = s.tasks.toMutableMap()
            val cur = map[taskId] ?: TaskProgress()
            map[taskId] = cur.copy(note = note)
            s.copy(tasks = map)
        }
    }

    fun linkLectureToTask(shown: ActiveTimer, lectureId: String?) {
        var changed = false
        Repository.update { state ->
            LectureGuide.bind(state, shown, lectureId, NetworkClock.nowDateTime()).also { changed = it != state }
        }
        if (changed) rescheduleAll() else changedStation()
    }

    fun assignLectureToTodayStudyBlock(lectureId: String): TaskDef? {
        var target: TaskDef? = null
        Repository.update { s ->
            val (updated, assigned) = StateEngine.assignLectureToStudyBlock(s, lectureId, NetworkClock.today())
            target = assigned
            updated
        }
        val lec = Seed.findLecture(lectureId)?.second
        if (target != null && lec != null) {
            onShowMessage("تم ربط «${lec.title}» بـ ${target!!.title}")
        }
        if (target == null) onShowMessage("لا توجد كتلة متاحة للربط. تبقى مراجعات الامتحان مستقلة عن المنهج.")
        return target
    }

    fun saveTomorrow(draft: DayPlan): Boolean {
        var accepted = false
        Repository.update { state ->
            val today = NetworkClock.today()
            if (state.lastActiveDate != today.toString() || DayPlanner.problem(draft, today.plusDays(1)) != null) state
            else {
                accepted = true
                DayPlanner.saveTomorrow(state, today, draft)
            }
        }
        if (accepted) {
            AlarmScheduler.rescheduleAlarms(appCtx)
            onShowMessage("حُفظ جدول الغد. يبقى جدول اليوم كما هو.")
        } else onShowMessage("تغيّر التاريخ أو الموعد. راجع جدول الغد.")
        return accepted
    }

    fun setTemplateOverride(override: TemplateOverride) {
        Repository.update { StateEngine.changeTemplate(it, override, NetworkClock.today()) }
        syncWithClock()
    }

    fun setStudyRewards(enabled: Boolean) {
        Repository.update { it.copy(showStudyRewards = enabled) }
    }

    fun setKeepScheduledBreaks(enabled: Boolean) {
        Repository.update { it.copy(keepScheduledBreaks = enabled) }
    }

    fun setDayTier(tier: DayTier) {
        val now = NetworkClock.nowDateTime()
        Repository.update { StateEngine.changeTier(it, tier, now) }
        syncWithClock()
        val msg = when (tier) {
            DayTier.TIER_A -> "الطور الذهبي (A): ٣ كتل دراسية كاملة"
            DayTier.TIER_B -> "الطور الواقعي (B): كتلتان مركزتان فقط لإنقاذ اليوم"
            DayTier.TIER_C -> "طور النجاة (C): كتلة واحدة ٤٥ دقيقة تحمي يومك من الصفر"
            DayTier.AUTO -> "التكيّف التلقائي حسب وقتك وطاقتك"
        }
        onShowMessage(msg)
    }

    fun reblockDayFromNow() {
        val now = NetworkClock.nowDateTime()
        var changed = false
        val result = Repository.update { s ->
            StateEngine.reblockFromNow(s, now).also { changed = it != s }
        }
        rescheduleAll()
        val minute = TimeFormat.minOfDay(now)
        val gate = StateEngine.studyGate(result, now.toLocalDate(), minute)
        val message = when {
            changed -> "رتّبنا بقية اليوم. ابدأ من هنا."
            gate.allDone -> "حققت هدف الدراسة اليوم"
            now.plusMinutes(45) > now.toLocalDate().atStartOfDay().plusMinutes(DayReplanner.BEDTIME.toLong()) ->
                "بقي أقل من ٤٥ دقيقة قبل النوم. نبدأ غداً."
            result.activeTimer != null -> "حافظنا على مؤقّت المحطة الحالية"
            else -> "لا تتّسع الفترة الحالية لكتلة جديدة. احتفظنا بجدولك."
        }
        onShowMessage(message)
    }

    fun setExamEveMode(enabled: Boolean) {
        Repository.update { it.copy(examEveMode = enabled) }
        syncWithClock()
    }

    fun setExamPeriodMode(enabled: Boolean) {
        Repository.update { it.copy(examPeriodMode = enabled) }
        syncWithClock()
    }

    fun relapsePillar(index: Int) {
        Repository.update { s -> StateEngine.relapsePillar(s, index) }
        onShowMessage("تم تسجيل الانتكاسة لهذا الركن — البداية الجديدة من الغد")
    }

    fun undoRelapsePillar(index: Int) {
        Repository.update { s -> StateEngine.undoRelapsePillar(s, index) }
        onShowMessage("تم التراجع عن الانتكاسة")
    }

    fun saveLecturePosition(lectureId: String, minute: Int) {
        var changed = false
        Repository.update { state ->
            CurriculumPlan.savePosition(state, lectureId, minute).also { changed = it != state }
        }
        if (changed) onShowMessage(if (minute > 0) "حفظنا موضعك عند الدقيقة $minute" else "مسحنا موضع التوقّف")
    }

    fun toggleLectureDone(lectureId: String, done: Boolean) {
        Repository.update { s -> StateEngine.toggleLectureDone(s, lectureId, done) }
    }

    fun setMidYearScope(ids: Set<String>) {
        Repository.update { CurriculumPlan.setScope(it, ids) }
        onShowMessage(if (ids.isEmpty()) "اعتمدنا كل المنهج" else "حُفظ المطلوب لنصف السنة")
    }

    fun setArabicOptionalIncluded(included: Boolean) {
        Repository.update { it.copy(arabicOptionalIncluded = included) }
    }

    fun updateMonthExam(exam: MonthExam) {
        Repository.update { s -> StateEngine.updateMonthExam(s, exam) }
        syncWithClock()
    }

    fun addMistake(subjectId: String, chapter: String, question: String, solution: String) {
        Repository.update { s ->
            StateEngine.addMistake(s, subjectId, chapter, question, solution, NetworkClock.today())
        }
    }

    fun recordMistakeReview(card: MistakeItem, day: LocalDate, recalled: Boolean): Boolean {
        var accepted = false
        Repository.update { state ->
            MistakeReview.record(state, card, day, recalled).also { accepted = it !== state }
        }
        if (!accepted) onShowMessage("تغيّر السؤال أو موعده. افتح جولة جديدة.")
        return accepted
    }

    fun toggleMistakeMastered(mistakeId: String) {
        Repository.update { s ->
            s.copy(
                mistakes = s.mistakes.map {
                    if (it.id == mistakeId) MistakeReview.toggleMastery(it) else it
                },
            )
        }
    }

    fun deleteMistake(mistakeId: String) {
        Repository.update { s ->
            s.copy(mistakes = s.mistakes.filterNot { it.id == mistakeId })
        }
    }

    fun dismissStreakNotice() {
        Repository.update { s -> s.copy(streak = s.streak.copy(resetNotice = false)) }
    }

    fun updateReadingBook(bookName: String, targetPage: Int) {
        Repository.update { s ->
            s.copy(
                reading = s.reading.copy(
                    bookName = bookName.trim().ifBlank { s.reading.bookName },
                    targetPage = targetPage.coerceIn(10, 5000),
                ),
            )
        }
    }

    fun logReadingSession(minutes: Int, toPage: Int) {
        Repository.update { s ->
            StateEngine.logReadingSession(s, minutes, toPage, NetworkClock.today())
        }
    }

    fun logCyberSession(topic: String, minutes: Int) {
        Repository.update { s ->
            StateEngine.logCyberSession(s, topic, minutes, NetworkClock.today())
        }
    }

    fun addPartialLessonAbsence() {
        Repository.update { s -> StateEngine.addPartialLessonAbsence(s, NetworkClock.today()) }
    }

    fun addFullDayAbsence() {
        Repository.update { s -> StateEngine.addFullDayAbsence(s, NetworkClock.today()) }
    }

    fun setAbsenceCounts(daysUsed: Int, partialLessons: Int) {
        Repository.update { s ->
            StateEngine.setAbsenceCounts(s, daysUsed, partialLessons, NetworkClock.today())
        }
    }

    fun setBlockAlarmSetting(alarmId: String, setting: AlarmSetting) {
        Repository.update { s ->
            val next = s.blockAlarmOverrides.toMutableMap()
            next[alarmId] = setting
            s.copy(blockAlarmOverrides = next)
        }
        rescheduleAll()
    }

    fun upsertCustomAlarm(alarm: CustomAlarm) {
        Repository.update { s ->
            val exists = s.customAlarms.any { it.id == alarm.id }
            val next = if (exists) {
                s.customAlarms.map { if (it.id == alarm.id) alarm else it }
            } else {
                s.customAlarms + alarm
            }
            s.copy(customAlarms = next)
        }
        AlarmScheduler.rescheduleAlarms(appCtx)
    }

    fun deleteCustomAlarm(alarmId: String) {
        Repository.update { s ->
            s.copy(customAlarms = s.customAlarms.filterNot { it.id == alarmId })
        }
        AlarmScheduler.rescheduleAlarms(appCtx)
    }

    fun previewRingtone(ringtone: Ringtone) {
        SoundPlayer.preview(ringtone)
    }

    fun stopRingtonePreview() {
        SoundPlayer.stopPreview()
    }

    fun scheduleLockScreenTestAlarm() {
        AlarmScheduler.scheduleLockScreenTestAlarm(appCtx, delaySeconds = 5)
        onShowMessage("اخرج من التطبيق الآن — سيظهر منبه الـ10 ثوانٍ فوق الشاشة بعد 5 ثوانٍ")
    }

    fun replaceState(newState: AppState) {
        Repository.replaceState(newState)
        syncWithClock()
    }

    fun factoryReset() {
        Repository.replaceState(AppState())
        syncWithClock()
        onShowMessage("تمت إعادة ضبط التطبيق")
    }

    fun notify(msg: String) = onShowMessage(msg)
}
