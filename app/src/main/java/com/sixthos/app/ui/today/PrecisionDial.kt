package com.sixthos.app.ui.today

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sixthos.app.data.ActiveTimer
import com.sixthos.app.data.PomoPhase
import com.sixthos.app.data.TimerMode
import com.sixthos.app.domain.StateEngine
import com.sixthos.app.domain.StudyCompanion
import com.sixthos.app.domain.TimeFormat
import com.sixthos.app.ui.components.rememberTickerMs
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The quiet five-minute invitation never fires an alarm or replaces the real end callback. */
@Composable
fun ActiveTimerDial(
    timer: ActiveTimer,
    accent: Color,
    onPomodoroPhaseTick: () -> Unit,
    modifier: Modifier = Modifier,
    dialSize: Dp = 220.dp,
    onBlockExpired: () -> Unit = {},
) {
    val isPaused = timer.pausedAtMs != null
    val nowMs by androidx.compose.runtime.key(timer.firstFiveEndMs, timer.pausedAtMs) {
        rememberTickerMs(enabled = !isPaused, periodMs = 500L)
    }
    val effectiveNow = timer.pausedAtMs ?: nowMs

    // Advance Pomodoro 50/10 phase automatically when boundary is crossed
    LaunchedEffect(effectiveNow >= timer.pomoPhaseEndMs, timer.mode, isPaused) {
        if (!isPaused && timer.mode == TimerMode.POMODORO && effectiveNow >= timer.pomoPhaseEndMs && effectiveNow < timer.blockEndMs) {
            onPomodoroPhaseTick()
        }
    }

    // Auto-expire and swap to the next task the instant countdown reaches 00:00
    LaunchedEffect(effectiveNow >= timer.blockEndMs, isPaused, timer.taskId) {
        if (!isPaused && effectiveNow >= timer.blockEndMs) {
            onBlockExpired()
        }
    }

    val intro = StudyCompanion.introEnd(timer, effectiveNow)
    val targetEndMs = intro ?: timer.nextBoundaryMs
    val totalSpanMs = when {
        intro != null -> StudyCompanion.FIRST_FIVE_MS
        timer.mode == TimerMode.MICRO_15 -> (timer.blockEndMs - timer.startedAtMs).coerceAtLeast(StateEngine.MICRO_15_MS)
        timer.mode == TimerMode.POMODORO && timer.pomoPhase == PomoPhase.REST -> StateEngine.POMO_REST_MS
        timer.mode == TimerMode.POMODORO -> StateEngine.POMO_WORK_MS
        else -> (timer.blockEndMs - timer.startedAtMs).coerceAtLeast(60_000L)
    }
    val remainingMs = (targetEndMs - effectiveNow).coerceAtLeast(0L)
    val progress = (1f - (remainingMs.toFloat() / totalSpanMs.toFloat())).coerceIn(0f, 1f)

    val phaseAccent by animateColorAsState(
        targetValue = when {
            isPaused -> SixthPalette.Amber
            timer.mode == TimerMode.MICRO_15 -> SixthPalette.Cyan
            timer.mode == TimerMode.POMODORO && timer.pomoPhase == PomoPhase.REST -> SixthPalette.Emerald
            else -> accent
        },
        animationSpec = tween(350),
        label = "dialAccent",
    )
    val phaseLabel = when {
        isPaused -> "متوقف مؤقتاً"
        intro != null -> "أول خمس دقائق"
        timer.mode == TimerMode.MICRO_15 -> "شرارة ١٥ دقيقة"
        timer.mode == TimerMode.POMODORO && timer.pomoPhase == PomoPhase.REST -> "استراحة"
        timer.mode == TimerMode.POMODORO -> "تركيز · د${timer.pomoCycle}"
        else -> "وقت المحطة"
    }
    val endClockText = if (isPaused) "الوقت محفوظ" else if (intro != null) "ثم نكمل تلقائياً" else "ينتهي ${TimeFormat.bidiLtr(TimeFormat.formatClock(targetEndMs))}"

    Box(
        modifier = modifier.size(dialSize),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(dialSize)) {
            val r = size.minDimension / 2 - 7.dp.toPx()
            drawCircle(Brush.verticalGradient(listOf(Color(0xF4102639), Color(0xF5081625))),r)
            drawCircle(Color.White.copy(.2f), r + 5.dp.toPx(), style = Stroke(.7.dp.toPx()))
            val origin = Offset(center.x - r, center.y - r)
            val arcSize = Size(2*r,2*r)
            val start = 124f
            val sweep = 292f * progress
            drawArc(Color.White.copy(.21f),start,292f,false,origin,arcSize,
                style=Stroke(3.5.dp.toPx(),cap=StrokeCap.Round))
            if (sweep > 0f) {
                drawArc(phaseAccent.copy(.18f),start,sweep,false,origin,arcSize,
                    style=Stroke(10.dp.toPx(),cap=StrokeCap.Round))
                drawArc(Brush.horizontalGradient(listOf(phaseAccent, SixthPalette.Cyan,phaseAccent)),
                    start,sweep,false,origin,arcSize,style=Stroke(4.dp.toPx(),cap=StrokeCap.Round))
            }
            val tip = (start+sweep) * PI / 180
            val p = center + Offset(cos(tip).toFloat(),sin(tip).toFloat()) * r
            drawCircle(phaseAccent.copy(.25f),7.dp.toPx(),p)
            drawCircle(phaseAccent,4.8.dp.toPx(),p)
            drawCircle(Color.White,2.3.dp.toPx(),p)
            for (i in -2..2) {
                val pos = center + Offset(i*8.dp.toPx(),r - 3.dp.toPx())
                drawCircle(if (i == 0) phaseAccent else Color.White.copy(.45f),
                    (if(i == 0) 2.2.dp else 1.1.dp).toPx(),pos)
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(phaseLabel, style = SixthType.Meta, color = phaseAccent)
            Spacer(Modifier.height(1.dp))
            val countdownStr = TimeFormat.formatCountdown(remainingMs)
            val dialFontSize = when {
                dialSize >= 230.dp -> if (countdownStr.length > 5) 41.sp else 55.sp
                countdownStr.length > 5 -> 30.sp
                else -> 40.sp
            }
            Text(
                text = TimeFormat.bidiLtr(countdownStr),
                style = SixthType.HeroKpi.copy(fontSize = dialFontSize, lineHeight = (dialFontSize.value + 8f).sp),
                color = if (remainingMs == 0L) SixthPalette.Emerald else SixthPalette.TextPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (remainingMs == 0L) "انتهى الوقت" else endClockText,
                style = SixthType.Meta,
                color = if (remainingMs == 0L) SixthPalette.Emerald else SixthPalette.TextSecondary,
            )
        }
    }
}
