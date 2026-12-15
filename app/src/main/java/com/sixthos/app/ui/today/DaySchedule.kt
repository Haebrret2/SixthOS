package com.sixthos.app.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.sixthos.app.data.*
import com.sixthos.app.domain.StateEngine
import com.sixthos.app.domain.TimeFormat
import com.sixthos.app.ui.components.*
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType

/** Time details are opt-in. Only the stage belongs on the landing screen. */
@Composable
internal fun DayScheduleContent(
    state: AppState,
    tasks: List<TaskDef>,
    onKeepBreaks: (Boolean) -> Unit,
    onUndo: () -> Unit,
    onReview: () -> Unit,
    onStart: (TaskDef) -> Unit,
) {
    val timer = state.activeTimer
    val atSchool = tasks.any { it.id == timer?.taskId && it.isFixedTime }
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp).padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("جدول اليوم", style = SixthType.ScreenTitle)
        Row(
            Modifier.fillMaxWidth().clip(shape).background(SixthPalette.Level2Hero)
                .toggleable(value = state.keepScheduledBreaks, role = Role.Switch, onValueChange = onKeepBreaks)
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("احفظ فترات الراحة", style = SixthType.CardTitle)
                Text(if (state.keepScheduledBreaks)
                    "بعد الإنجاز أو التخطّي تنتظر المحطة التالية موعدها. يمكنك البدء مبكراً بنفسك."
                else "بعد الإنجاز أو التخطّي تبدأ المحطة التالية فوراً، باستثناء الدوام.",
                    style = SixthType.Micro)
            }
            Switch(checked = state.keepScheduledBreaks, onCheckedChange = null)
        }
        if (StateEngine.canUndoLastSkip(state)) {
            SecondaryButton("تراجع عن آخر تخطٍّ", icon = Icons.AutoMirrored.Rounded.Undo,
                onClick = onUndo, modifier = Modifier.fillMaxWidth())
        }
        tasks.forEach { task ->
            val progress = state.tasks[task.id]
            val status = progress?.status ?: TaskStatus.PENDING
            val live = timer?.takeIf { it.taskId == task.id }
            val elapsedStudy = status == TaskStatus.EXPIRED && task.category == TaskCategory.STUDY
            val startable = status == TaskStatus.PENDING && !task.isFixedTime && !atSchool
            val (start, end) = StateEngine.effectiveTimes(task, tasks, state.alarmShift)
            val whenText = when {
                live != null && live.pausedAtMs != null -> "متوقّف مؤقتاً"
                live != null -> TimeFormat.formatTimeRange(
                    TimeFormat.minOfDay(TimeFormat.fromEpochMs(live.startedAtMs)),
                    TimeFormat.minOfDay(TimeFormat.fromEpochMs(live.blockEndMs)),
                )
                status == TaskStatus.PENDING -> TimeFormat.formatTimeRange(start, end)
                else -> TimeFormat.bidiLtr(progress?.startedAtMs?.let { TimeFormat.formatClock(it) }
                    ?: TimeFormat.formatMinOfDay(start))
            }
            val accent = when {
                status == TaskStatus.DONE -> SixthPalette.Emerald
                live != null -> SixthPalette.Blue
                elapsedStudy -> SixthPalette.Cyan
                else -> SixthPalette.TextSecondary
            }
            val label = when {
                live != null -> "الآن"
                progress?.confirmedAway == true -> "سجّلتها يدوياً"
                status == TaskStatus.DONE -> "أنجزتَها"
                status == TaskStatus.SKIPPED -> "تخطّيتَها"
                elapsedStudy -> "غير مسجّلة · افتح السجل"
                status == TaskStatus.EXPIRED -> "انتهى وقتها"
                task.isFixedTime -> "موعد ثابت"
                startable -> "ابدأ مبكراً"
                else -> "قادمة"
            }
            Row(
                Modifier.fillMaxWidth().clip(shape)
                    .background(if (live != null) accent.copy(alpha = .12f) else SixthPalette.RecessedSurface)
                    .border(1.dp, if (live != null) accent.copy(alpha = .46f) else Color.Transparent, shape)
                    .tactileClickable(enabled = elapsedStudy || startable) {
                        if (elapsedStudy) onReview() else onStart(task)
                    }.padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SquircleIconBadge(
                    if (status == TaskStatus.DONE) Icons.Rounded.CheckCircle else CategoryVisuals.icon(task.category),
                    if (startable) CategoryVisuals.accent(task.category) else accent, size = 34.dp, iconSize = 18.dp,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(task.title.substringAfter(": "), style = SixthType.Body)
                    Text("$whenText · $label", style = SixthType.Micro, color = accent)
                }
                if (elapsedStudy || startable) Icon(
                    if (elapsedStudy) Icons.Rounded.History else Icons.Rounded.PlayArrow,
                    null, tint = accent, modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
