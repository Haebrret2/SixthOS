package com.sixthos.app.ui

import android.content.Context
import com.sixthos.app.alarm.AlarmScheduler
import com.sixthos.app.alarm.SoundPlayer
import com.sixthos.app.data.AlarmSetting
import com.sixthos.app.data.AppState
import com.sixthos.app.data.CustomAlarm
import com.sixthos.app.data.DayTier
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
import com.sixthos.app.domain.StateEngine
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

    fun startTask(taskId: String, shiftFollowingAlarms: Boolean) {
        Repository.update { s ->
            StateEngine.startTask(s, taskId, NetworkClock.nowDateTime(), shiftFollowingAlarms)
        }
        rescheduleAll()
    }

    fun extendActiveTimer(extraMinutes: Int = 10) {
        Repository.update { s ->
            StateEngine.extendActiveTimer(s, extraMinutes)
        }
        rescheduleAll()
        onShowMessage("تم تمديد الوقت +$extraMinutes دقائق")
    }

    fun togglePauseTimer() {
        Repository.update { s ->
            StateEngine.togglePauseTimer(s, NetworkClock.nowMillis())
        }
        rescheduleAll()
    }

    fun setTimerMode(mode: TimerMode) {
        Repository.update { s ->
            StateEngine.setTimerMode(s, mode, NetworkClock.nowMillis())
        }
        rescheduleAll()
    }

    fun syncPomodoroAdvance() {
        val timer = Repository.state.value.activeTimer ?: return
        val advanced = StateEngine.advancePomodoroIfNeeded(timer, NetworkClock.nowMillis())
        if (advanced != timer) {
            Repository.update { it.copy(activeTimer = advanced) }
            AlarmScheduler.rescheduleTimerAlert(appCtx)
        }
    }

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
        if (outcome.result == CompleteResult.OK) {
            rescheduleAll()
            val bonusText = if (outcome.savedMin > 0) " · وفّرت ${outcome.savedMin}د" else ""
            onShowMessage("أحسنت! +${outcome.xpGained} نقطة تركيز$bonusText")
        }
        return outcome
    }

    fun skipAndAdvance(taskId: String): SkipOutcome {
        var outcome = SkipOutcome(Repository.state.value)
        Repository.update { s ->
            outcome = StateEngine.skipAndAdvance(s, taskId, NetworkClock.nowDateTime())
            outcome.state
        }
        rescheduleAll()
        onShowUndoableMessage(
            "تم إهمال المهمة والانتقال للتالية",
            "تراجع",
        ) {
            undoLastSkip()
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

    fun linkLectureToTask(taskId: String, lectureId: String?) {
        Repository.update { s ->
            val map = s.tasks.toMutableMap()
            val cur = map[taskId] ?: TaskProgress()
            map[taskId] = cur.copy(linkedLectureId = lectureId)
            s.copy(tasks = map)
        }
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
        return target
    }

    fun setTemplateOverride(override: TemplateOverride) {
        Repository.update { it.copy(templateOverride = override) }
        syncWithClock()
    }

    fun setDayTier(tier: DayTier) {
        Repository.update { it.copy(dayTier = tier) }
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
        Repository.update { s ->
            StateEngine.reblockFromNow(s, NetworkClock.nowDateTime())
        }
        rescheduleAll()
        onShowMessage("أُعيد ترتيب بقية يومك بهدوء — محطتك جاهزة الآن")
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

    fun toggleLectureDone(lectureId: String, done: Boolean) {
        Repository.update { s -> StateEngine.toggleLectureDone(s, lectureId, done) }
    }

    fun setArabicOptionalIncluded(included: Boolean) {
        Repository.update { it.copy(arabicOptionalIncluded = included) }
    }

    fun updateMonthExam(exam: MonthExam) {
        Repository.update { s -> StateEngine.updateMonthExam(s, exam) }
    }

    fun addMistake(subjectId: String, chapter: String, question: String, solution: String) {
        Repository.update { s ->
            StateEngine.addMistake(s, subjectId, chapter, question, solution, NetworkClock.today())
        }
    }

    fun toggleMistakeMastered(mistakeId: String) {
        Repository.update { s ->
            s.copy(
                mistakes = s.mistakes.map {
                    if (it.id == mistakeId) it.copy(mastered = !it.mastered) else it
                },
            )
        }
    }

    fun deleteMistake(mistakeId: String) {
        Repository.update { s ->
            s.copy(mistakes = s.mistakes.filterNot { it.id == mistakeId })
        }
    }

    fun toggleStreakPillar(index: Int) {
        Repository.update { s -> StateEngine.toggleStreakPillar(s, index) }
    }

    fun confirmStreakToday() {
        Repository.update { s -> StateEngine.confirmStreakToday(s, NetworkClock.today()) }
        onShowMessage("تم تثبيت يوم صفاء جديد (+40 نقطة تركيز)")
    }

    fun resetStreak() {
        Repository.update { s -> StateEngine.resetStreak(s) }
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
        AlarmScheduler.rescheduleAlarms(appCtx)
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
        SoundPlayer.stop()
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
