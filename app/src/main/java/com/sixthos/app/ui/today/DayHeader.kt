package com.sixthos.app.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sixthos.app.data.DayTier
import com.sixthos.app.domain.TimeFormat
import com.sixthos.app.ui.components.LiveSyncedClockPill
import com.sixthos.app.ui.components.tactileClickable
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType
import java.time.LocalDate

@Composable
internal fun DayHeader(
    today: LocalDate,
    tier: DayTier,
    automatic: Boolean,
    done: Int,
    goal: Int,
    onTier: () -> Unit,
    onReplan: () -> Unit,
    onSettings: () -> Unit,
    onSync: () -> Unit,
    onCheckAlarms: (() -> Unit)? = null,
) {
    val color = when (tier) {
        DayTier.TIER_C -> SixthPalette.Emerald
        DayTier.TIER_B -> SixthPalette.Cyan
        else -> SixthPalette.Blue
    }
    val name = when (tier) {
        DayTier.TIER_C -> "النجاة"
        DayTier.TIER_B -> "الواقعي"
        else -> "الذهبي"
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(TimeFormat.DAY_NAMES[today.dayOfWeek].orEmpty(), style = SixthType.Body)
                Text(TimeFormat.formatArabicDate(today).substringAfter("، "), style = SixthType.Micro)
            }
            LiveSyncedClockPill(onSyncedTap = onSync)
            if (onCheckAlarms != null) IconButton(onClick = onCheckAlarms, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Rounded.NotificationsActive, "راجع أذونات المنبّهات", tint = SixthPalette.Amber,
                    modifier = Modifier.size(21.dp))
            }
            IconButton(onClick = onSettings, modifier = Modifier.size(44.dp)) {
                Icon(Icons.Rounded.Settings, "الإعدادات", tint = SixthPalette.TextSecondary, modifier = Modifier.size(21.dp))
            }
        }
        if (goal == 0) {
            Text("اليوم بلا كتل دراسية", style = SixthType.Meta, color = SixthPalette.Cyan)
        } else Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).tactileClickable(onClick = onTier)
                    .semantics { contentDescription = "طور $name، أنجزت $done من $goal. تغيير الطور" }
                    .padding(vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        if (done >= goal) "حققت هدفك" else "الدراسة · $done من $goal",
                        style = SixthType.Micro,
                        color = if (done >= goal) SixthPalette.Emerald else SixthPalette.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(if (automatic) "$name · تلقائي" else name, style = SixthType.Micro, color = color)
                    Icon(Icons.Rounded.ExpandMore, null, tint = color, modifier = Modifier.size(14.dp))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    repeat(goal) { i ->
                        Box(Modifier.weight(1f).height(5.dp).clip(CircleShape)
                            .background(when {
                                i < done -> SixthPalette.Emerald
                                i == done -> color.copy(alpha = 0.42f)
                                else -> Color.White.copy(alpha = 0.13f)
                            }))
                    }
                }
            }
            Row(
                Modifier.clip(RoundedCornerShape(14.dp)).background(SixthPalette.SurfaceElevated)
                    .border(1.dp, SixthPalette.HairlineBorder, RoundedCornerShape(14.dp))
                    .tactileClickable(onClick = onReplan).heightIn(min = 46.dp).padding(horizontal = 11.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(Icons.Rounded.Refresh, null, tint = SixthPalette.Cyan, modifier = Modifier.size(17.dp))
                Text("رتّب يومي", style = SixthType.Meta, color = SixthPalette.TextPrimary)
            }
        }
    }
}

@Composable
internal fun DayTools(review: () -> Unit, schedule: () -> Unit, tomorrow: () -> Unit, planned: Boolean) {
    Row(Modifier.fillMaxWidth().padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((index, item) in listOf(
            Triple(Icons.AutoMirrored.Rounded.FormatListBulleted, "جدول اليوم", schedule),
            Triple(if (planned) Icons.Rounded.EventAvailable else Icons.Rounded.EditCalendar, "جدول الغد", tomorrow),
            Triple(Icons.Rounded.History, "سجلّ الدراسة", review),
        ).withIndex()) {
            val shape = RoundedCornerShape(16.dp)
            val color = if (index != 1) SixthPalette.TextSecondary else if (planned) SixthPalette.Emerald else SixthPalette.Cyan
            Row(
                Modifier.weight(1f).clip(shape)
                    .background(if (index == 1) color.copy(alpha = .1f) else SixthPalette.Level1Card)
                    .border(.8.dp, if (index == 1) color.copy(alpha = .3f) else SixthPalette.HairlineBorder, shape)
                    .tactileClickable(onClick = item.third).heightIn(min = 48.dp).padding(horizontal = 3.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            ) {
                Icon(item.first, if (index == 1 && planned) "لديك جدول مخصّص" else null, tint = color, modifier = Modifier.size(17.dp))
                Text(item.second, style = SixthType.Micro, color = if (index == 1) color else SixthPalette.TextPrimary)
            }
        }
    }
}
