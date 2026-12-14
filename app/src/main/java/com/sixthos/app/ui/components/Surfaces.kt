package com.sixthos.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sixthos.app.data.AlarmCategory
import com.sixthos.app.data.TaskCategory
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType

/**
 * Atmospheric Living AMOLED Backdrop: breathes subtle mood-matched aurora light
 * at the top of the screen so the app feels warm, calm, and alive instead of flat gray boxes.
 */
@Composable
fun AtmosphericBackdrop(
    accent: Color,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val smoothAccent by animateColorAsState(
        targetValue = accent,
        animationSpec = tween(550),
        label = "auroraAccent",
    )
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SixthPalette.Level0Canvas)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            smoothAccent.copy(alpha = 0.19f),
                            smoothAccent.copy(alpha = 0.05f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.06f),
                        radius = size.maxDimension * 0.68f,
                    ),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(SixthPalette.Blue.copy(alpha = 0.06f), Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.34f),
                        radius = size.maxDimension * 0.52f,
                    ),
                )
            },
        content = content,
    )
}

/**
 * Quiet Level-1 architectural surface (#101522) with whisper 8% white hairline.
 */
@Composable
fun Level1Card(
    modifier: Modifier = Modifier,
    borderColor: Color = SixthPalette.HairlineBorder,
    cornerRadius: Dp = 22.dp,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val fillBrush = Brush.verticalGradient(listOf(Color(0xFF131A2B), SixthPalette.Level1Card))
    val borderBrush = Brush.verticalGradient(
        listOf(borderColor, borderColor.copy(alpha = borderColor.alpha * 0.45f)),
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(fillBrush)
            .border(width = 0.85.dp, brush = borderBrush, shape = shape),
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content,
        )
    }
}

/**
 * Level-2 Focal Hero Card with restrained top-lit specular border and subtle radial glow.
 */
@Composable
fun HeroSpecularCard(
    accent: Color,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    glowAlpha: Float = 0.13f,
    contentPadding: PaddingValues = PaddingValues(22.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val smoothAccent by animateColorAsState(
        targetValue = accent,
        animationSpec = tween(450),
        label = "heroAccent",
    )
    val bgBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF1A243B), Color(0xFF121829), Color(0xFF0E1320)),
    )
    val specularBorder = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.20f),
            smoothAccent.copy(alpha = 0.30f),
            Color.White.copy(alpha = 0.05f),
        ),
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bgBrush)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(smoothAccent.copy(alpha = glowAlpha), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.12f),
                        radius = size.maxDimension * 0.80f,
                    ),
                )
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.20f), Color.Transparent),
                    ),
                    start = Offset(size.width * 0.10f, 1.dp.toPx()),
                    end = Offset(size.width * 0.90f, 1.dp.toPx()),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            .border(width = 1.dp, brush = specularBorder, shape = shape),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content,
        )
    }
}

/**
 * Tinted squircle icon container replacing raw inline emojis.
 */
@Composable
fun SquircleIconBadge(
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    iconSize: Dp = 19.dp,
    cornerRadius: Dp = 11.dp,
    backgroundAlpha: Float = 0.13f,
) {
    val badgeShape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(badgeShape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        accent.copy(alpha = backgroundAlpha + 0.06f),
                        accent.copy(alpha = backgroundAlpha * 0.7f),
                    ),
                ),
            )
            .border(0.8.dp, accent.copy(alpha = 0.24f), badgeShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Luminous capsule progress track whose fill and colour glide to new values with a soft spring.
 */
@Composable
fun AnimatedProgressTrack(
    progress: Float,
    accent: Color,
    modifier: Modifier = Modifier,
    height: Dp = 5.dp,
    trackColor: Color = Color.White.copy(alpha = 0.08f),
) {
    val animProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 260f),
        label = "progressTrack",
    )
    val animAccent by animateColorAsState(targetValue = accent, label = "progressAccent")
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(trackColor),
    ) {
        if (progress > 0f || animProgress > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animProgress.coerceAtLeast(0.03f))
                    .height(height)
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            listOf(animAccent.copy(alpha = 0.78f), animAccent),
                        ),
                    ),
            )
        }
    }
}

/**
 * Non-clipping Primary Action Button tailored for Arabic typography.
 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accent: Color = SixthPalette.Blue,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = 52.dp)
            .pressScale(enabled = enabled),
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = accent,
            contentColor = Color.White,
            disabledContainerColor = SixthPalette.SurfaceElevated,
            disabledContentColor = SixthPalette.TextMuted,
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(
            text = text,
            style = SixthType.Body,
            color = if (enabled) Color.White else SixthPalette.TextMuted,
            textAlign = TextAlign.Center,
            maxLines = 2,
            softWrap = true,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Non-clipping Secondary Surface Button with crisp hairline border.
 */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color = SixthPalette.TextPrimary,
    textColor: Color = SixthPalette.TextPrimary,
    borderColor: Color = SixthPalette.HairlineStrong,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = 48.dp)
            .pressScale(enabled = enabled),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(0.9.dp, borderColor),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = SixthPalette.SurfaceElevated,
            contentColor = textColor,
            disabledContainerColor = SixthPalette.RecessedSurface,
            disabledContentColor = SixthPalette.TextMuted,
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) iconTint else SixthPalette.TextMuted,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = SixthType.Body,
            color = if (enabled) textColor else SixthPalette.TextMuted,
            textAlign = TextAlign.Center,
            maxLines = 2,
            softWrap = true,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Bespoke dark-luxury TextField matching SixthOS recessed surface geometry.
 */
@Composable
fun SixthTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = singleLine,
        textStyle = SixthType.Body,
        label = { Text(label, style = SixthType.Micro) },
        placeholder = if (placeholder.isNotBlank()) {
            { Text(placeholder, style = SixthType.Meta, color = SixthPalette.TextMuted) }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = SixthPalette.RecessedSurface,
            unfocusedContainerColor = SixthPalette.RecessedSurface,
            focusedBorderColor = SixthPalette.Blue,
            unfocusedBorderColor = SixthPalette.HairlineStrong,
            focusedLabelColor = SixthPalette.Blue,
            unfocusedLabelColor = SixthPalette.TextSecondary,
            cursorColor = SixthPalette.Blue,
            focusedTextColor = SixthPalette.TextPrimary,
            unfocusedTextColor = SixthPalette.TextPrimary,
        ),
    )
}

/**
 * Compact tinted status capsule.
 */
@Composable
fun StatusCapsule(
    text: String,
    accent: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.13f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(13.dp),
            )
        }
        Text(
            text = text,
            style = SixthType.Micro,
            color = accent,
            maxLines = 2,
            softWrap = true,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Editorial screen header with optional kicker, 24.sp title, muted subtitle, and sleek settings button.
 */
@Composable
fun ScreenHeader(
    title: String,
    subtitle: String,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    kicker: String? = null,
    trailingBadge: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (!kicker.isNullOrBlank()) {
                Text(text = kicker, style = SixthType.Micro, color = SixthPalette.TextSecondary)
            }
            Text(text = title, style = SixthType.ScreenTitle)
            if (subtitle.isNotBlank()) {
                Text(text = subtitle, style = SixthType.Meta)
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            trailingBadge?.invoke()
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .pressScale()
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.05f))
                    .border(0.8.dp, SixthPalette.HairlineBorder, CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "الإعدادات",
                    tint = SixthPalette.TextSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

object CategoryVisuals {
    fun icon(category: TaskCategory): ImageVector = when (category) {
        TaskCategory.STUDY -> Icons.Rounded.AutoStories
        TaskCategory.SCHOOL -> Icons.Rounded.School
        TaskCategory.NAP -> Icons.Rounded.Bedtime
        TaskCategory.WORKOUT -> Icons.Rounded.FitnessCenter
        TaskCategory.CYBER -> Icons.Rounded.Security
        TaskCategory.READING -> Icons.AutoMirrored.Rounded.MenuBook
        TaskCategory.ROUTINE -> Icons.Rounded.Coffee
    }

    fun accent(category: TaskCategory): Color = when (category) {
        TaskCategory.STUDY -> SixthPalette.Blue
        TaskCategory.SCHOOL -> SixthPalette.Amber
        TaskCategory.NAP -> SixthPalette.Violet
        TaskCategory.WORKOUT -> SixthPalette.Emerald
        TaskCategory.CYBER -> SixthPalette.Cyan
        TaskCategory.READING -> SixthPalette.Pink
        TaskCategory.ROUTINE -> SixthPalette.TextSecondary
    }

    fun labelAr(category: TaskCategory): String = when (category) {
        TaskCategory.STUDY -> "دراسة"
        TaskCategory.SCHOOL -> "مدرسة"
        TaskCategory.NAP -> "قيلولة"
        TaskCategory.WORKOUT -> "تمرين"
        TaskCategory.CYBER -> "أمن سيبراني"
        TaskCategory.READING -> "قراءة"
        TaskCategory.ROUTINE -> "روتين"
    }

    fun alarmIcon(category: AlarmCategory): ImageVector = when (category) {
        AlarmCategory.DAWN -> Icons.Rounded.WbTwilight
        AlarmCategory.STUDY -> Icons.Rounded.AutoStories
        AlarmCategory.NAP -> Icons.Rounded.Bedtime
        AlarmCategory.WORKOUT -> Icons.Rounded.FitnessCenter
        AlarmCategory.READING -> Icons.AutoMirrored.Rounded.MenuBook
        AlarmCategory.CYBER -> Icons.Rounded.Security
        AlarmCategory.CUSTOM -> Icons.Rounded.Alarm
    }

    fun alarmAccent(category: AlarmCategory): Color = when (category) {
        AlarmCategory.DAWN -> SixthPalette.Amber
        AlarmCategory.STUDY -> SixthPalette.Blue
        AlarmCategory.NAP -> SixthPalette.Violet
        AlarmCategory.WORKOUT -> SixthPalette.Emerald
        AlarmCategory.READING -> SixthPalette.Pink
        AlarmCategory.CYBER -> SixthPalette.Cyan
        AlarmCategory.CUSTOM -> SixthPalette.Teal
    }
}
