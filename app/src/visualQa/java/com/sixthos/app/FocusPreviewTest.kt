package com.sixthos.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sixthos.app.alarm.ReadinessStatus
import com.sixthos.app.data.*
import com.sixthos.app.domain.*
import com.sixthos.app.time.NetworkClock
import com.sixthos.app.ui.AppActions
import com.sixthos.app.ui.AppRoot
import com.sixthos.app.ui.alarms.AlarmsScreen
import com.sixthos.app.ui.components.*
import com.sixthos.app.ui.curriculum.CurriculumScreen
import com.sixthos.app.ui.discipline.DisciplineScreen
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthTheme
import com.sixthos.app.ui.today.TodayScreen
import com.sixthos.app.ui.today.TomorrowContent
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.io.File
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** Optional host-only visual review. No external services, physical device or user's files. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "ar-rIQ-w360dp-h812dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FocusPreviewTest {
    private val ready = ReadinessStatus(true, true, true, true, true, 85)
    private val output = File(requireNotNull(System.getProperty("sixth.previewDir")))
    private fun idle(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)

    @Test fun reviewArabicFocusScreens() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        output.mkdirs()
        // Set the same monotonic clock used by the isolated timer, without opening a network socket.
        val anchor = NetworkClock::class.java.getDeclaredField("anchor").apply { isAccessible = true }
        val ctor = anchor.type.declaredConstructors.single { it.parameterCount == 3 }.apply { isAccessible = true }
        val previous = anchor.get(NetworkClock)
        try {
            for (name in listOf("full","tap","dawn","dusk","intro","linked","break","evening","win",
                "week","habit","plan","midyear","capacity","alarms","options","planned")) {
                val clock = when (name) {
                    "dawn" -> "05:43"
                    "dusk","linked" -> "17:46"
                    "intro" -> "14:03"
                    "break" -> "15:36"
                    "evening" -> "21:30"
                    else -> "14:24"
                }
                val now = LocalDateTime.parse("2026-12-16T$clock")
                anchor.set(NetworkClock, ctor.newInstance(TimeFormat.toEpochMs(now),SystemClock.elapsedRealtime(),"NTP"))
                render(name,now)
            }
        } finally {
            anchor.set(NetworkClock, previous)
        }
    }

    private fun sample(name: String, now: LocalDateTime): AppState {
        val state = StateEngine.syncWithClock(AppState(),now).state
        val date = now.toLocalDate()
        return when (name) {
            "full","evening" -> state.copy(tomorrowPlan = DayPlan(date.plusDays(1).toString(),disabled=setOf("w2")))
            "intro" -> StudyCompanion.begin(state,state.activeTimer!!,now.minusMinutes(2))
            "dusk" -> state.copy(todayPlan = DayPlan(date.toString(),subjects=mapOf("w10" to "ar"),
                firstSteps=mapOf("w10" to "أقرأ أول بيتين من قصيدة الجواهري")))
            "linked" -> CurriculumPlan.savePosition(StateEngine.assignLectureToStudyBlock(
                state,"math_3",date,TimeFormat.minOfDay(now)).first,"math_3",83)
            "midyear" -> state.copy(
                midYearLectureIds = setOf("math_1","math_2","phys_2","bio_2","ar_1","ar_2","isl_1"),
                curriculum = mapOf("math_1" to LectureProgress(positionMin=70),
                    "ar_1" to LectureProgress(done=true),"phys_2" to LectureProgress(done=true)))
            "week" -> {
                val history = listOf(2 to 2,1 to 3,0 to 2,3 to 3,1 to 1,1 to 2).mapIndexed { i,(count,goal) ->
                    val d = date.minusDays((6-i).toLong())
                    val tasks = StateEngine.todayTasks(AppState(),d,320).filter { it.category == TaskCategory.STUDY }
                    val blocks = tasks.mapIndexed { index,task ->
                        val completed = if (i == 5) index == 1 else index < count
                        StudyBlockRecord(task.id,task.title,task.startMin,
                            if (completed) TaskStatus.DONE else TaskStatus.EXPIRED, task.requiresPaperCheck)
                    }
                    DayRecord(d.toString(),count,5,count*100/goal,0,goal,blocks)
                }
                state.copy(history = history,focusXp = 530)
            }
            else -> state
        }
    }

    private fun render(name: String, now: LocalDateTime) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            val activity = controller.get()
            val actions = AppActions(activity,{})
            val state = sample(name,now)
            val tomorrow = now.toLocalDate().plusDays(1)
            val draft = mutableStateOf(if (name == "planned") DayPlan(tomorrow.toString(),
                disabled=setOf("w4","w8"),subjects=mapOf("w2" to "math","w6" to "phys","w10" to "ar"))
                else DayPlan(tomorrow.toString()))
            val root = name == "full" || name == "tap"
            if (root) Repository.replaceState(state)
            activity.setContent {
                CompositionLocalProvider(LocalDensity provides Density(3f,1.3f)) {
                    SixthTheme {
                        when (name) {
                            "full","tap" -> AppRoot()
                            "options","planned" -> AtmosphericBackdrop(SixthPalette.Blue) {
                                TomorrowContent(draft.value,tomorrow,{ draft.value = it },name=="planned",{},{},{})
                            }
                            "win" -> Box {
                                val result = StateEngine.completeAndAdvance(state,"w6",now,true)
                                TodayScreen(result.state,now,ready,actions,{},{},false,{})
                                StudyWinBanner(result.win!!) {}
                            }
                            "plan","midyear","capacity" -> CurriculumScreen(state,now,actions,{},{})
                            "alarms" -> AlarmsScreen(state,now,ready,actions,{})
                            "week","habit" -> DisciplineScreen(state,now,actions,{},{})
                            else -> TodayScreen(state,now,ready,actions,{},{},false,{})
                        }
                    }
                }
            }
            idle(100)
            val view = activity.findViewById<View>(android.R.id.content)
            val height = if (root || name in listOf("planned","options")) 2436 else 2076
            fun layout() {
                fun exact(px: Int) = View.MeasureSpec.makeMeasureSpec(px, View.MeasureSpec.EXACTLY)
                view.measure(exact(1080),exact(height))
                view.layout(0,0,1080,height)
            }
            layout()
            idle(750)
            layout()
            // These dp coordinates intentionally exercise the primary target on the 360dp reference display.
            val point = when (name) {
                "tap" -> 241f to 575f
                "options" -> 217f to 289f
                "habit" -> 88f to 116f
                "capacity" -> 230f to 350f
                else -> null
            }
            if (point != null) {
                val start = SystemClock.uptimeMillis()
                for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                    val event = MotionEvent.obtain(start,SystemClock.uptimeMillis(),action,point.first*3,point.second*3,0)
                    view.dispatchTouchEvent(event)
                    event.recycle()
                    idle(75)
                }
                idle(1000)
                layout()
            }
            if (name == "tap") {
                val tapped = Repository.state.value
                assertNotNull(tapped.activeTimer?.firstFiveEndMs)
                assertEquals(state.activeTimer?.blockEndMs,tapped.activeTimer?.blockEndMs)
                assertEquals(0,tapped.focusXp)
            }
            val bitmap = Bitmap.createBitmap(1080,height,Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            File(output,"$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
            bitmap.recycle()
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
