package com.sixthos.app.alarm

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sixthos.app.data.AlarmOccurrence
import com.sixthos.app.domain.TimeFormat
import com.sixthos.app.ui.components.CategoryVisuals
import com.sixthos.app.ui.components.HeroSpecularCard
import com.sixthos.app.ui.components.SquircleIconBadge
import com.sixthos.app.ui.components.StatusCapsule
import com.sixthos.app.ui.components.pressScale
import com.sixthos.app.ui.components.rememberHaptics
import com.sixthos.app.ui.components.rememberTickerMs
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType

@Composable
fun AlarmRingScreen(
    occurrence: AlarmOccurrence,
    isPreview: Boolean,
    canSnooze: Boolean,
    ringEndsAtElapsedMs: Long = 0L,
    onDismissOnly: () -> Unit,
    onDismissAndStartTask: () -> Unit,
    onSnooze5Min: () -> Unit,
) {
    val haptics = rememberHaptics()
    val accent = CategoryVisuals.alarmAccent(occurrence.category)
    val nowMs by rememberTickerMs(enabled = true, periodMs = 250L)
    val clockText = TimeFormat.formatClock(nowMs)
    val autoStopSec = if (ringEndsAtElapsedMs > 0L && nowMs >= 0L) {
        ((ringEndsAtElapsedMs - android.os.SystemClock.elapsedRealtime() + 999L) / 1000L).coerceIn(0L, 60L)
    } else {
        occurrence.durationSec.toLong()
    }

    val puzzle = remember(occurrence.id, occurrence.puzzle) {
        if (occurrence.puzzle) AlarmScheduler.generatePuzzle() else null
    }
    var answerInput by remember { mutableStateOf("") }
    var puzzleError by remember { mutableStateOf(false) }

    val pulseTransition = rememberInfiniteTransition(label = "alarmAura")
    val pulseRadius by pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "auraScale",
    )

    fun validatePuzzleIfRequired(onValid: () -> Unit) {
        if (puzzle == null) {
            haptics.confirm()
            onValid()
            return
        }
        val parsed = TimeFormat.normalizeDigits(answerInput).toIntOrNull()
        if (parsed == puzzle.answer) {
            puzzleError = false
            haptics.confirm()
            onValid()
        } else {
            puzzleError = true
            haptics.reject()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SixthPalette.ZenAbyss)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.24f),
                        radius = size.minDimension * pulseRadius,
                    ),
                )
            }
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top Category & Ringtone Header
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Spacer(Modifier.height(12.dp))
                SquircleIconBadge(
                    icon = CategoryVisuals.alarmIcon(occurrence.category),
                    accent = accent,
                    size = 52.dp,
                    iconSize = 28.dp,
                    cornerRadius = 16.dp,
                )
                StatusCapsule(
                    text = occurrence.categoryLabel,
                    accent = accent,
                )
                Text(
                    text = clockText,
                    style = SixthType.HeroKpi,
                    color = SixthPalette.TextPrimary,
                )
                Text(
                    text = occurrence.label,
                    style = SixthType.ScreenTitle,
                    color = SixthPalette.TextPrimary,
                    textAlign = TextAlign.Center,
                )
                StatusCapsule(
                    text = if (isPreview) occurrence.ringtone.titleAr else "ينطفئ تلقائياً بعد ${autoStopSec}ث",
                    accent = if (isPreview) SixthPalette.TextSecondary else SixthPalette.Emerald,
                    icon = Icons.Rounded.MusicNote,
                )
            }

            // Arithmetic Wake-Up Puzzle (strictly LTR around equation)
            if (puzzle != null) {
                HeroSpecularCard(accent = accent) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SquircleIconBadge(
                            icon = Icons.Rounded.Calculate,
                            accent = accent,
                        )
                        Column {
                            Text("لغز الاستيقاظ الذهني", style = SixthType.CardTitle)
                            Text("يمنع الإغلاق العشوائي أثناء النعاس", style = SixthType.Meta)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    color = Color.White.copy(alpha = 0.045f),
                                    shape = RoundedCornerShape(14.dp),
                                )
                                .padding(vertical = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = puzzle.expression,
                                style = SixthType.BedsideClock,
                                color = accent,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = answerInput,
                        onValueChange = {
                            answerInput = it
                            puzzleError = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        isError = puzzleError,
                        placeholder = {
                            Text("اكتب الناتج الصحيح", style = SixthType.Meta)
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent,
                            unfocusedBorderColor = SixthPalette.HairlineBorder,
                            focusedTextColor = SixthPalette.TextPrimary,
                            unfocusedTextColor = SixthPalette.TextPrimary,
                        ),
                    )
                    if (puzzleError) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "إجابة غير صحيحة، حاول مجدداً",
                            style = SixthType.Meta,
                            color = SixthPalette.Rose,
                        )
                    }
                }
            }

            // Bottom Action Controls
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (occurrence.taskId != null && !isPreview) {
                    Button(
                        onClick = { validatePuzzleIfRequired(onDismissAndStartTask) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .pressScale(),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SixthPalette.Emerald,
                            contentColor = SixthPalette.ZenAbyss,
                        ),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("إيقاف المنبه وبدء المهمة فوراً", style = SixthType.CardTitle, color = SixthPalette.ZenAbyss)
                    }
                }

                Button(
                    onClick = { validatePuzzleIfRequired(onDismissOnly) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .pressScale(),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isPreview) accent else SixthPalette.Rose,
                        contentColor = SixthPalette.ZenAbyss,
                    ),
                ) {
                    Icon(
                        imageVector = if (isPreview) Icons.Rounded.CheckCircle else Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isPreview) "إغلاق المعاينة" else "إيقاف فوري",
                        style = SixthType.CardTitle,
                        color = SixthPalette.ZenAbyss,
                    )
                }

                if (!isPreview) {
                    OutlinedButton(
                        onClick = {
                            if (canSnooze) {
                                haptics.tick()
                                onSnooze5Min()
                            } else {
                                haptics.reject()
                            }
                        },
                        enabled = canSnooze,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .pressScale(enabled = canSnooze),
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, SixthPalette.HairlineBorder),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Snooze,
                            contentDescription = null,
                            tint = if (canSnooze) SixthPalette.TextPrimary else SixthPalette.TextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (canSnooze) "غفوة ٥ دقائق (متبقي: ١)" else "استنفدت الغفوة لهذا المنبه",
                            style = SixthType.Body,
                            color = if (canSnooze) SixthPalette.TextPrimary else SixthPalette.TextMuted,
                        )
                    }
                } else {
                    TextButton(
                        onClick = onDismissOnly,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Text("خروج سريع من المعاينة", style = SixthType.Meta)
                    }
                }
            }
        }
    }
}
