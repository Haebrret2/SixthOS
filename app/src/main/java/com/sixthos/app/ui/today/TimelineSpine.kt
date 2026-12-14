package com.sixthos.app.ui.today

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sixthos.app.data.Seed
import com.sixthos.app.data.TaskCategory
import com.sixthos.app.data.TaskDef
import com.sixthos.app.data.TaskProgress
import com.sixthos.app.data.TaskStatus
import com.sixthos.app.domain.TimeFormat
import com.sixthos.app.ui.components.CategoryVisuals
import com.sixthos.app.ui.components.Level1Card
import com.sixthos.app.ui.components.SquircleIconBadge
import com.sixthos.app.ui.components.StatusCapsule
import com.sixthos.app.ui.components.rememberHaptics
import com.sixthos.app.ui.components.tactileClickable
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType

/**
 * Quiet collapsible pill grouping contiguous completed morning tasks.
 */
@Composable
fun CompletedMorningSummaryPill(
    doneCount: Int,
    savedMinutes: Int,
    collapsed: Boolean,
    onToggle: () -> Unit,
) {
    val haptics = rememberHaptics()
    val savedPart = if (savedMinutes > 0) " · +$savedMinutes د موفّرة" else ""
    val label = "أُنجزت $doneCount مهام سابقة اليوم$savedPart"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(SixthPalette.Level1Card)
            .border(0.8.dp, SixthPalette.HairlineBorder, RoundedCornerShape(14.dp))
            .tactileClickable {
                haptics.tick()
                onToggle()
            }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = SixthPalette.Emerald,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            style = SixthType.Meta,
            color = SixthPalette.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = if (collapsed) "عرض" else "إخفاء",
            style = SixthType.Micro,
            color = SixthPalette.TextSecondary,
        )
        Icon(
            imageVector = if (collapsed) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
            contentDescription = null,
            tint = SixthPalette.TextSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * Glowing live "الآن • HH:MM" chronological marker seamlessly aligned with the 3-column spine grid.
 */
@Composable
fun LiveNowTimeMarker(
    clockText: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.width(46.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = TimeFormat.bidiLtr(clockText),
                style = SixthType.Micro,
                color = SixthPalette.Blue,
            )
        }
        Box(
            modifier = Modifier
                .width(28.dp)
                .fillMaxHeight()
                .drawBehind {
                    val x = size.width / 2f
                    drawLine(
                        color = SixthPalette.HairlineStrong,
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 1.5.dp.toPx(),
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(SixthPalette.Blue.copy(alpha = 0.25f)),
            )
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(SixthPalette.Blue),
            )
        }
        Spacer(Modifier.width(8.dp))
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("الآن", style = SixthType.Micro, color = SixthPalette.Blue)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(SixthPalette.Blue.copy(alpha = 0.65f), Color.Transparent),
                        ),
                    ),
            )
        }
    }
}

/**
 * Structured / Linear 3-Column Unbroken Timeline Row:
 * [46dp Tabular Start Time] | [28dp Continuous 1.5dp Vertical Rail + Node] | [Anchor Card or Compact Routine]
 * Note: LazyColumn uses 0.dp spacing so the rail connects top-to-bottom with ZERO breaks!
 */
@Composable
fun TimelineTaskRow(
    task: TaskDef,
    progress: TaskProgress,
    effStartMin: Int,
    effEndMin: Int,
    isFocal: Boolean,
    isLocked: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
) {
    val haptics = rememberHaptics()
    val status = progress.status
    val isDone = status == TaskStatus.DONE
    val isActive = status == TaskStatus.ACTIVE
    val accent = CategoryVisuals.accent(task.category)
    val isCompactRoutine = task.category == TaskCategory.ROUTINE && !isActive && !isFocal

    val railColorTop = if (isDone || isActive) SixthPalette.Emerald.copy(alpha = 0.45f) else SixthPalette.HairlineStrong
    val railColorBottom = if (isDone) SixthPalette.Emerald.copy(alpha = 0.45f) else SixthPalette.HairlineStrong

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Column 1: Fixed-width tabular start time (right in RTL)
        Box(
            modifier = Modifier
                .width(46.dp)
                .padding(bottom = if (isLast) 0.dp else if (isCompactRoutine) 4.dp else 10.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = TimeFormat.formatMinOfDay(effStartMin),
                style = SixthType.Micro,
                color = when {
                    isActive || isFocal -> SixthPalette.Blue
                    isDone -> SixthPalette.TextMuted
                    else -> SixthPalette.TextSecondary
                },
            )
        }

        // Column 2: Unbroken continuous 1.5.dp vertical rail spanning 100% of row height
        Box(
            modifier = Modifier
                .width(28.dp)
                .fillMaxHeight()
                .drawBehind {
                    val x = size.width / 2f
                    val nodeY = (size.height - (if (isLast) 0.dp else if (isCompactRoutine) 4.dp else 10.dp).toPx()) / 2f
                    val strokeW = 1.5.dp.toPx()
                    if (!isFirst) {
                        drawLine(
                            color = railColorTop,
                            start = Offset(x, 0f),
                            end = Offset(x, nodeY),
                            strokeWidth = strokeW,
                        )
                    }
                    if (!isLast) {
                        drawLine(
                            color = railColorBottom,
                            start = Offset(x, nodeY),
                            end = Offset(x, size.height),
                            strokeWidth = strokeW,
                        )
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier.padding(bottom = if (isLast) 0.dp else if (isCompactRoutine) 4.dp else 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (isCompactRoutine) {
                    Box(
                        modifier = Modifier
                            .size(if (isDone) 8.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (isDone) SixthPalette.Emerald else Color(0xFF3A4152)),
                    )
                } else {
                    TimelineNodeBadge(
                        task = task,
                        isDone = isDone,
                        isActiveOrFocal = isActive || isFocal,
                        isLocked = isLocked,
                        accent = accent,
                    )
                }
            }
        }

        Spacer(Modifier.width(8.dp))

        // Column 3: Content (Compact quiet routine vs Elevated calm anchor card)
        if (isCompactRoutine) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(bottom = if (isLast) 0.dp else 4.dp)
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .tactileClickable {
                        haptics.tick()
                        onClick()
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = task.title,
                    style = SixthType.Meta,
                    color = if (isDone) SixthPalette.TextMuted else SixthPalette.TextSecondary,
                    textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isDone) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = SixthPalette.Emerald,
                        modifier = Modifier.size(15.dp),
                    )
                } else {
                    Text(
                        text = TimeFormat.formatDurationAr(task.durationMin),
                        style = SixthType.Micro,
                        color = SixthPalette.TextMuted,
                    )
                }
            }
        } else {
            val borderColor = when {
                isActive -> SixthPalette.Blue.copy(alpha = 0.55f)
                isFocal -> SixthPalette.HairlineStrong
                else -> SixthPalette.HairlineBorder
            }
            val linkedLecture = progress.linkedLectureId?.let { Seed.findLecture(it) }

            Level1Card(
                modifier = Modifier
                    .weight(1f)
                    .padding(bottom = if (isLast) 0.dp else 10.dp)
                    .tactileClickable {
                        haptics.tick()
                        onClick()
                    },
                borderColor = borderColor,
                cornerRadius = 16.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 3.dp, height = 12.dp)
                                .clip(CircleShape)
                                .background(if (isDone) SixthPalette.Emerald else accent),
                        )
                        Text(
                            text = CategoryVisuals.labelAr(task.category),
                            style = SixthType.Micro,
                            color = if (isDone) SixthPalette.TextMuted else accent,
                        )
                        Text("·", style = SixthType.Micro, color = SixthPalette.TextMuted)
                        Text(
                            text = TimeFormat.formatDurationAr(task.durationMin),
                            style = SixthType.Micro,
                            color = SixthPalette.TextMuted,
                        )
                    }
                    when {
                        isActive -> StatusCapsule(text = "جاري الآن", accent = SixthPalette.Blue)
                        isDone -> StatusCapsule(
                            text = if (progress.savedMin > 0) "مكتمل +${progress.savedMin}د" else "مكتمل",
                            accent = SixthPalette.Emerald,
                        )
                        isLocked -> StatusCapsule(text = "مقفول", accent = SixthPalette.Amber, icon = Icons.Rounded.Lock)
                        else -> Text(
                            text = TimeFormat.formatMinOfDay(effEndMin),
                            style = SixthType.Micro,
                            color = SixthPalette.TextMuted,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = task.title,
                    style = SixthType.CardTitle,
                    color = if (isDone) SixthPalette.TextMuted else SixthPalette.TextPrimary,
                    textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (linkedLecture != null) {
                    Spacer(Modifier.height(7.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoStories,
                            contentDescription = null,
                            tint = Color(linkedLecture.first.colorHex),
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "${linkedLecture.first.name}: ${linkedLecture.second.title}",
                            style = SixthType.Micro,
                            color = SixthPalette.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else if (progress.note.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = progress.note,
                        style = SixthType.Meta,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelineNodeBadge(
    task: TaskDef,
    isDone: Boolean,
    isActiveOrFocal: Boolean,
    isLocked: Boolean,
    accent: Color,
) {
    val nodeAccent = when {
        isDone -> SixthPalette.Emerald
        isLocked -> SixthPalette.Amber
        isActiveOrFocal -> SixthPalette.Blue
        else -> accent
    }

    Box(contentAlignment = Alignment.Center) {
        if (isActiveOrFocal && !isDone) {
            val inf = rememberInfiniteTransition(label = "nodePulse")
            val haloAlpha by inf.animateFloat(
                initialValue = 0.14f,
                targetValue = 0.36f,
                animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
                label = "haloAlpha",
            )
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(nodeAccent.copy(alpha = haloAlpha)),
            )
        }
        SquircleIconBadge(
            icon = when {
                isDone -> Icons.Rounded.Check
                isLocked -> Icons.Rounded.Lock
                else -> CategoryVisuals.icon(task.category)
            },
            accent = nodeAccent,
            size = 24.dp,
            iconSize = 13.dp,
            cornerRadius = 8.dp,
            backgroundAlpha = if (isActiveOrFocal || isDone) 0.22f else 0.13f,
        )
    }
}
