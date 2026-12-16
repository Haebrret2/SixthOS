package com.sixthos.app.ui.today

import android.app.Activity
import android.view.WindowManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sixthos.app.data.ActiveTimer
import com.sixthos.app.data.Seed
import com.sixthos.app.data.TaskDef
import com.sixthos.app.data.TaskProgress
import com.sixthos.app.data.TimerMode
import com.sixthos.app.data.TaskCategory
import com.sixthos.app.domain.TimeFormat
import com.sixthos.app.ui.components.CategoryVisuals
import com.sixthos.app.ui.components.SegmentedPillBar
import com.sixthos.app.ui.components.SquircleIconBadge
import com.sixthos.app.ui.components.StatusCapsule
import com.sixthos.app.ui.components.pressScale
import com.sixthos.app.ui.components.rememberHaptics
import com.sixthos.app.ui.components.tactileClickable
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType

/**
 * وضع التركيز الغامر (Zen Desk Fullscreen Mode).
 * Pure #05070B obsidian desk clock keeping screen awake (FLAG_KEEP_SCREEN_ON)
 * in both portrait and landscape orientations.
 */
@Composable
fun ZenDeskOverlay(
    task: TaskDef,
    timer: ActiveTimer,
    progress: TaskProgress,
    onMinimize: () -> Unit,
    onTogglePause: () -> Unit,
    onChangeMode: (TimerMode) -> Unit,
    onTogglePaperCheck: (Boolean) -> Unit,
    onCompleteTask: () -> Unit,
    onPomodoroPhaseTick: () -> Unit,
    onBlockExpired: () -> Unit = {},
) {
    val context = LocalContext.current
    val view = LocalView.current
    val haptics = rememberHaptics()
    val accent = if (task.category == TaskCategory.STUDY) SixthPalette.Emerald else CategoryVisuals.accent(task.category)
    val linked = progress.linkedLectureId?.let { Seed.findLecture(it) }

    // Keep screen awake while studying at the desk with pen and paper
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val prevKeepOn = view.keepScreenOn
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = prevKeepOn
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    Dialog(
        onDismissRequest = onMinimize,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(SixthPalette.ZenAbyss)
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = 0.12f), Color.Transparent),
                            center = Offset(size.width * 0.5f, size.height * 0.45f),
                            radius = size.minDimension * 0.75f,
                        ),
                    )
                }
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            // Top bar: Zen status + Minimize button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusCapsule(
                    text = "وضع التركيز الغامر",
                    accent = accent,
                    icon = CategoryVisuals.icon(task.category),
                )
                IconButton(
                    onClick = {
                        haptics.tick()
                        onMinimize()
                    },
                    modifier = Modifier
                        .pressScale()
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SixthPalette.Level1Card)
                        .border(1.dp, SixthPalette.HairlineBorder, RoundedCornerShape(12.dp)),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloseFullscreen,
                        contentDescription = "تصغير",
                        tint = SixthPalette.TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 56.dp, bottom = 12.dp),
            ) {
                val isLandscape = maxWidth > maxHeight
                if (isLandscape) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(32.dp),
                    ) {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            ActiveTimerDial(
                                timer = timer,
                                accent = accent,
                                onPomodoroPhaseTick = onPomodoroPhaseTick,
                                dialSize = 236.dp,
                                onBlockExpired = onBlockExpired,
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            ZenDeskInfoAndControls(
                                task = task,
                                timer = timer,
                                progress = progress,
                                linkedTitle = linked?.let { "${it.first.name}: ${it.second.title}" },
                                accent = accent,
                                onTogglePause = onTogglePause,
                                onChangeMode = onChangeMode,
                                onTogglePaperCheck = onTogglePaperCheck,
                                onCompleteTask = onCompleteTask,
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stageTitle(task),
                                style = SixthType.ScreenTitle,
                                textAlign = TextAlign.Center,
                            )
                            if (linked != null) {
                                StatusCapsule(
                                    text = "${linked.first.name}: ${linked.second.title}",
                                    accent = Color(linked.first.colorHex),
                                    icon = Icons.Rounded.AutoStories,
                                )
                            } else if (progress.note.isNotBlank()) {
                                Text(
                                    text = progress.note,
                                    style = SixthType.Meta,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }

                        ActiveTimerDial(
                            timer = timer,
                            accent = accent,
                            onPomodoroPhaseTick = onPomodoroPhaseTick,
                            dialSize = 250.dp,
                            onBlockExpired = onBlockExpired,
                        )

                        ZenDeskControlsOnly(
                            task = task,
                            timer = timer,
                            progress = progress,
                            accent = accent,
                            onTogglePause = onTogglePause,
                            onChangeMode = onChangeMode,
                            onTogglePaperCheck = onTogglePaperCheck,
                            onCompleteTask = onCompleteTask,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ZenDeskInfoAndControls(
    task: TaskDef,
    timer: ActiveTimer,
    progress: TaskProgress,
    linkedTitle: String?,
    accent: Color,
    onTogglePause: () -> Unit,
    onChangeMode: (TimerMode) -> Unit,
    onTogglePaperCheck: (Boolean) -> Unit,
    onCompleteTask: () -> Unit,
) {
    Text(
        text = task.title,
        style = SixthType.CardTitle,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    if (linkedTitle != null) {
        StatusCapsule(text = linkedTitle, accent = accent, icon = Icons.Rounded.AutoStories)
    }
    ZenDeskControlsOnly(
        task = task,
        timer = timer,
        progress = progress,
        accent = accent,
        onTogglePause = onTogglePause,
        onChangeMode = onChangeMode,
        onTogglePaperCheck = onTogglePaperCheck,
        onCompleteTask = onCompleteTask,
    )
}

@Composable
private fun ZenDeskControlsOnly(
    task: TaskDef,
    timer: ActiveTimer,
    progress: TaskProgress,
    accent: Color,
    onTogglePause: () -> Unit,
    onChangeMode: (TimerMode) -> Unit,
    onTogglePaperCheck: (Boolean) -> Unit,
    onCompleteTask: () -> Unit,
) {
    val haptics = rememberHaptics()
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (task.category == TaskCategory.STUDY) SegmentedPillBar(
            options = listOf(
                TimerMode.BLOCK to "كاملة",
                TimerMode.POMODORO to TimeFormat.bidiLtr("50/10"),
                TimerMode.MICRO_15 to "شرارة ١٥د",
            ),
            selected = timer.mode,
            onSelect = onChangeMode,
            accent = accent,
        )

        if (task.requiresPaperCheck) {
            val checked = progress.paperChecked
            val pillBg by animateColorAsState(
                targetValue = if (checked) SixthPalette.Emerald.copy(alpha = 0.16f) else SixthPalette.Level1Card,
                label = "zenPaperBg",
            )
            val pillBorder by animateColorAsState(
                targetValue = if (checked) SixthPalette.Emerald.copy(alpha = 0.5f) else SixthPalette.HairlineBorder,
                label = "zenPaperBorder",
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(pillBg)
                    .border(1.dp, pillBorder, RoundedCornerShape(14.dp))
                    .tactileClickable {
                        haptics.tick()
                        onTogglePaperCheck(!checked)
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SquircleIconBadge(
                    icon = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.Draw,
                    accent = if (checked) SixthPalette.Emerald else SixthPalette.Amber,
                    size = 32.dp,
                    iconSize = 18.dp,
                )
                Text(
                    text = "حللت التمارين بالورقة والقلم",
                    style = SixthType.Body,
                    color = if (checked) SixthPalette.Emerald else SixthPalette.TextPrimary,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val isPaused = timer.pausedAtMs != null
            Button(
                onClick = {
                    haptics.tick()
                    onTogglePause()
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 50.dp)
                    .pressScale(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SixthPalette.Level2Hero,
                    contentColor = SixthPalette.TextPrimary,
                ),
            ) {
                Icon(
                    imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(if (isPaused) "استئناف" else "إيقاف مؤقت", style = SixthType.Body)
            }

            Button(
                onClick = {
                    haptics.confirm()
                    onCompleteTask()
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 50.dp)
                    .pressScale(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SixthPalette.Emerald,
                    contentColor = SixthPalette.ZenAbyss,
                ),
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("إتمام المهمة", style = SixthType.Body, color = SixthPalette.ZenAbyss)
            }
        }
    }
}
