package com.sixthos.app.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sixthos.app.data.*
import com.sixthos.app.domain.*
import com.sixthos.app.time.NetworkClock
import com.sixthos.app.ui.AppActions
import com.sixthos.app.ui.components.*
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType
import java.time.LocalDateTime

/** Preserve renamed, linked and exam titles. Short labels only for unassigned template slots. */
internal fun stageTitle(task: TaskDef): String {
    if (!task.title.startsWith("الكتلة الدراسية")) return task.title.substringAfter(": ")
    return when (task.id) {
        "w2" -> "مسائل العلوم"
        "w6" -> "فصل علمي جديد"
        "w10", "h6" -> "الحفظ واللغات"
        "h2" -> "مسائل الرياضيات"
        "h4" -> "فيزياء أو كيمياء"
        else -> task.title.substringAfter(": ")
    }
}

@Composable
internal fun FocusStage(
    stage: StageState.RunningTask,
    state: AppState,
    now: LocalDateTime,
    review: Boolean,
    actions: AppActions,
    onZen: () -> Unit,
    onLink: () -> Unit,
    onComplete: () -> Unit,
) {
    val task = stage.task
    val timer = stage.timer
    val study = task.category == TaskCategory.STUDY
    val linked = if (review) null else state.tasks[task.id]?.linkedLectureId?.let { Seed.findLecture(it) }
    val paused = timer.pausedAtMs != null
    val canBegin = study && StudyCompanion.canBegin(timer, NetworkClock.nowMillis())
    val sky = Sky.at(now.hour)
    val accent = if (study) SixthPalette.Emerald else CategoryVisuals.accent(task.category)
    val haptics = rememberHaptics()
    LandscapeCard(sky) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(CategoryVisuals.icon(task.category), null, tint = sky.light, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text(when {
                !study -> CategoryVisuals.labelAr(task.category)
                review -> "مراجعة مستقلة"
                task.requiresPaperCheck -> "ورقة وقلم"
                else -> "دراسة"
            }, style = SixthType.Micro, color = sky.light, modifier = Modifier.weight(1f))
            Text(TimeFormat.formatTimeRange(TimeFormat.minOfDay(TimeFormat.fromEpochMs(timer.startedAtMs)),
                TimeFormat.minOfDay(TimeFormat.fromEpochMs(timer.blockEndMs))), style = SixthType.Micro,
                color = SixthPalette.TextSecondary)
            if (!task.isFixedTime) IconButton(onClick = { haptics.tick(); onZen() }) {
                Icon(Icons.Rounded.OpenInFull, "ملء الشاشة", tint = SixthPalette.TextPrimary, modifier = Modifier.size(18.dp))
            } else Spacer(Modifier.size(18.dp,48.dp))
        }
        Text(linked?.second?.title ?: stageTitle(task), style = SixthType.ScreenTitle,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp), textAlign = TextAlign.Center)
        if (study && !review) {
            val position = linked?.let { CurriculumPlan.bookmark(state,it.second) } ?: 0
            Row(Modifier.align(Alignment.CenterHorizontally).clip(CircleShape)
                .tactileClickable { haptics.tick(); onLink() }
                .heightIn(min = 44.dp).padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoStories, null, tint = SixthPalette.Cyan, modifier = Modifier.size(16.dp))
                Text(when {
                    linked == null -> "اختر محاضرة"
                    position > 0 -> "${linked.first.name} · من الدقيقة $position · تغيير"
                    else -> "${linked.first.name} · تغيير المحاضرة"
                }, style = SixthType.Micro, color = SixthPalette.Cyan, textAlign = TextAlign.Center)
                Icon(Icons.Rounded.ExpandMore, null, tint = SixthPalette.Cyan, modifier = Modifier.size(16.dp))
            }
        }
        if (study && review) Text("خارج تقدّم المنهج", style = SixthType.Meta, color = sky.light,
            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)

        Box(Modifier.fillMaxWidth().height(202.dp),contentAlignment = Alignment.Center) {
            MarshScene(sky, Modifier.fillMaxSize())
            ActiveTimerDial(timer, accent, actions::syncPomodoroAdvance, dialSize = 184.dp,
                onBlockExpired = actions::syncWithClock)
        }
        Column(
            Modifier.fillMaxWidth().background(Color(0xFF0B1724)).padding(horizontal = 14.dp)
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            val cue = if (study) StudyCompanion.cue(state,now.toLocalDate(),task) else task.hint
            if (cue.isNotBlank()) Text(cue, style = SixthType.Body, textAlign = TextAlign.Center,
                color = if (study) SixthPalette.TextPrimary else SixthPalette.TextSecondary, modifier = Modifier.fillMaxWidth())
            if (study) SegmentedPillBar(
                options = listOf(TimerMode.BLOCK to "الكتلة", TimerMode.POMODORO to TimeFormat.bidiLtr("50/10"),
                    TimerMode.MICRO_15 to "شرارة ١٥د"),
                selected = timer.mode, onSelect = { actions.setTimerMode(timer, it) }, accent = accent,
            )
            // Keep confirmation on the same side after starting. A double tap on Play
            // must never land on a full-width completion button.
            if (canBegin || timer.firstFiveEndMs != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canBegin) PrimaryButton("ابدأ بـ ٥ دقائق", onClick = { haptics.tick(); actions.beginFirstFive(timer) },
                        modifier = Modifier.weight(1.45f), icon = Icons.Rounded.PlayArrow, accent = accent)
                    else SecondaryButton("وضع التركيز", onClick = onZen, icon = Icons.Rounded.OpenInFull,
                        modifier = Modifier.weight(1.45f).heightIn(min = 52.dp), iconTint = accent)
                    SecondaryButton("أنجزتُها", onClick = onComplete, modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                        icon = Icons.Rounded.CheckCircle, iconTint = SixthPalette.Emerald)
                }
            } else PrimaryButton(
                text = when {
                    stage.nextTask == null -> "أنجزتُها"
                    state.keepScheduledBreaks || stage.nextTask.isFixedTime -> "أنجزتُها · وقت راحة"
                    else -> "أنجزتُها وانتقل للتالية"
                }, icon = Icons.Rounded.CheckCircle, accent = SixthPalette.Emerald, onClick = onComplete,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(if (task.isFixedTime) "تخطّي الدوام اليوم" else "تخطّي",
                    icon = Icons.Rounded.SkipNext, iconTint = SixthPalette.TextSecondary, textColor = SixthPalette.TextSecondary,
                    onClick = { haptics.tick(); actions.skipAndAdvance(task.id) }, modifier = Modifier.weight(1.1f))
                if (!task.isFixedTime) SecondaryButton("١٠ د", icon = Icons.Rounded.Add, iconTint = SixthPalette.Cyan,
                    onClick = { haptics.tick(); actions.extendActiveTimer(timer) }, modifier = Modifier.weight(.9f))
                if (!task.isFixedTime || paused) IconButton(
                    onClick = { haptics.tick(); actions.togglePauseTimer(timer) },
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(15.dp)).background(SixthPalette.SurfaceElevated),
                ) {
                    Icon(if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        if (paused) "استئناف" else "إيقاف مؤقت", tint = if (paused) SixthPalette.Emerald else SixthPalette.TextPrimary)
                }
            }
        }
    }
}
