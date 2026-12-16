package com.sixthos.app.ui.today

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import com.sixthos.app.ui.components.StatusCapsule
import com.sixthos.app.ui.components.rememberTickerMs
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * WatchOS-caliber 60-Tick Precision Hero Timer Dial (220.dp default).
 * Hosts its own isolated sub-second ticker so parent screens stay 100% static at 120Hz.
 */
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
    val nowMs by rememberTickerMs(enabled = !isPaused, periodMs = 250L)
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
    val breathTransition = rememberInfiniteTransition(label = "dialBreath")
    val breathAnim by breathTransition.animateFloat(
        initialValue = 0.10f,
        targetValue = 0.19f,
        animationSpec = infiniteRepeatable(tween(2600), RepeatMode.Reverse),
        label = "dialBreathAlpha",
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
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerR = size.minDimension / 2f - 4.dp.toPx()

            // Soft radial ambient glow inside the dial
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(phaseAccent.copy(alpha = if (isPaused) 0.11f else breathAnim), Color.Transparent),
                    center = center,
                    radius = outerR * 0.92f,
                ),
                radius = outerR * 0.92f,
                center = center,
            )

            // 60 radial precision perimeter ticks (major every 5 steps)
            val tickCount = 60
            for (i in 0 until tickCount) {
                val isMajor = i % 5 == 0
                val tickFraction = i.toFloat() / tickCount.toFloat()
                val elapsed = tickFraction <= progress
                val angleRad = ((-90.0 + i * 6.0) * PI / 180.0)
                val len = if (isMajor) 9.dp.toPx() else 5.dp.toPx()
                val strokeW = if (isMajor) 2.dp.toPx() else 1.2.dp.toPx()
                val startR = outerR - len
                val cosA = cos(angleRad).toFloat()
                val sinA = sin(angleRad).toFloat()
                val color = when {
                    elapsed && isMajor -> phaseAccent.copy(alpha = 0.95f)
                    elapsed -> phaseAccent.copy(alpha = 0.55f)
                    isMajor -> Color(0xFF2D3C52)
                    else -> Color(0xFF1B2434)
                }
                drawLine(
                    color = color,
                    start = Offset(center.x + startR * cosA, center.y + startR * sinA),
                    end = Offset(center.x + outerR * cosA, center.y + outerR * sinA),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round,
                )
            }

            // Inner progress arc track
            val arcR = outerR - 18.dp.toPx()
            val arcTopLeft = Offset(center.x - arcR, center.y - arcR)
            val arcSize = Size(arcR * 2f, arcR * 2f)
            val sweepAngle = 360f * progress

            // Fine inner bezel hairline framing the digital readout
            drawCircle(
                color = Color.White.copy(alpha = 0.05f),
                radius = arcR - 11.dp.toPx(),
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )

            drawArc(
                color = Color(0xFF1A2334),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
            )

            if (sweepAngle > 0.5f) {
                // Soft outer glow trail behind active progress arc
                drawArc(
                    color = phaseAccent.copy(alpha = 0.20f),
                    startAngle = -90f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round),
                )
                // Crisp main progress arc
                drawArc(
                    color = phaseAccent,
                    startAngle = -90f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            // Crisp glowing indicator dot at the arc's leading tip
            val tipRad = ((-90.0 + sweepAngle) * PI / 180.0)
            val tipCenter = Offset(
                x = center.x + arcR * cos(tipRad).toFloat(),
                y = center.y + arcR * sin(tipRad).toFloat(),
            )
            drawCircle(
                color = phaseAccent.copy(alpha = 0.34f),
                radius = 9.dp.toPx(),
                center = tipCenter,
            )
            drawCircle(
                color = phaseAccent,
                radius = 5.5.dp.toPx(),
                center = tipCenter,
            )
            drawCircle(
                color = Color.White,
                radius = 3.dp.toPx(),
                center = tipCenter,
            )
        }

        // Center stack: Phase pill -> 56.sp Tabular Countdown -> End time
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            StatusCapsule(text = phaseLabel, accent = phaseAccent)
            Spacer(Modifier.height(6.dp))
            val countdownStr = TimeFormat.formatCountdown(remainingMs)
            val dialFontSize = if (countdownStr.length > 5) 28.sp else 38.sp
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
