package com.sixthos.app.ui.curriculum

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sixthos.app.data.MistakeItem
import com.sixthos.app.data.Seed
import com.sixthos.app.domain.MistakeReview
import com.sixthos.app.domain.TimeFormat
import com.sixthos.app.ui.components.*
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType
import java.time.LocalDate

@Composable
internal fun PracticeEntry(items: List<MistakeItem>, today: LocalDate, onStart: (List<MistakeItem>) -> Unit) {
    val cards = remember(items, today) { MistakeReview.round(items, today) }
    if (cards.isEmpty()) {
        val next = items.filterNot { it.mastered }.mapNotNull { MistakeReview.nextDate(it) }.minOrNull()
        if (next != null) Text("المراجعة القادمة · ${TimeFormat.formatArabicDate(next)}", style = SixthType.Meta)
        return
    }
    val count = when (cards.size) {
        1 -> "سؤال واحد"
        2 -> "سؤالان"
        else -> "٣ أسئلة"
    }
    HeroSpecularCard(accent = SixthPalette.Cyan, contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SquircleIconBadge(Icons.Rounded.Psychology, SixthPalette.Cyan, size = 40.dp, iconSize = 22.dp)
            Column(Modifier.weight(1f)) {
                Text("مراجعة قصيرة · $count", style = SixthType.CardTitle)
                Text("حاول الحلّ قبل أن تكشف الإجابة", style = SixthType.Micro)
            }
        }
        Spacer(Modifier.height(12.dp))
        PrimaryButton("اختبرني", modifier = Modifier.fillMaxWidth(), icon = Icons.Rounded.PlayArrow,
            accent = SixthPalette.Cyan, onClick = { onStart(cards) })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MistakePracticeSheet(
    cards: List<MistakeItem>,
    onRecord: (MistakeItem, Boolean) -> Boolean,
    onDismiss: () -> Unit,
) {
    var index by remember(cards) { mutableIntStateOf(0) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SixthPalette.Level1Card,
    ) {
        val current = cards.getOrNull(index)
        if (current == null) {
            Column(Modifier.fillMaxWidth().padding(20.dp).padding(bottom = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SquircleIconBadge(Icons.Rounded.CheckCircle, SixthPalette.Emerald, size = 52.dp, iconSize = 28.dp)
                Text("انتهت الجولة", style = SixthType.ScreenTitle)
                Text("حفظنا موعد المراجعة لكل سؤال. تقدر ترجع للبنك متى ما تحب.",
                    style = SixthType.Body, textAlign = TextAlign.Center)
                PrimaryButton("العودة لبنك الأخطاء", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
            }
        } else key(current.id) {
            var revealed by remember { mutableStateOf(false) }
            PracticeQuestion(
                current, index, cards.size, revealed,
                onReveal = { revealed = true },
                onGrade = { recalled ->
                    if (onRecord(current, recalled)) index++ else onDismiss()
                },
                onDismiss = onDismiss,
            )
        }
    }
}

@Composable
internal fun PracticeQuestion(
    item: MistakeItem,
    index: Int,
    total: Int,
    revealed: Boolean,
    onReveal: () -> Unit,
    onGrade: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val subject = Seed.SUBJECTS.firstOrNull { it.id == item.subjectId }?.name ?: item.subjectId
    val accent = SixthPalette.Cyan
    val haptics = rememberHaptics()
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("مراجعة قصيرة", style = SixthType.ScreenTitle, modifier = Modifier.weight(1f))
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, "إنهاء الجولة", tint = SixthPalette.TextSecondary)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(total) { i ->
                val color = when {
                    i < index -> SixthPalette.Emerald
                    i == index -> accent
                    else -> SixthPalette.SurfaceElevated
                }
                Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(4.dp)).background(color))
            }
        }
        HeroSpecularCard(accent = accent, contentPadding = PaddingValues(18.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                StatusCapsule(subject, accent = accent, icon = Icons.Rounded.AutoStories)
                Text("السؤال ${index + 1} من $total", style = SixthType.Micro)
            }
            if (item.chapter.isNotBlank()) {
                Spacer(Modifier.height(14.dp))
                Text(item.chapter, style = SixthType.Meta)
            }
            Spacer(Modifier.height(10.dp))
            Text(item.question, style = SixthType.SectionTitle)
        }
        if (revealed) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(SixthPalette.Emerald.copy(alpha = .09f)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("طريقة الحلّ", style = SixthType.Meta, color = SixthPalette.Emerald)
                Text(item.solution, style = SixthType.Body)
            }
            Text("كيف كان حلّك قبل كشف الإجابة؟", style = SixthType.Body)
            PrimaryButton("حللتها بنفسي", icon = Icons.Rounded.CheckCircle, accent = SixthPalette.Emerald,
                modifier = Modifier.fillMaxWidth(), onClick = { haptics.confirm(); onGrade(true) })
            SecondaryButton("أراجعها غداً", icon = Icons.Rounded.Refresh, iconTint = accent,
                modifier = Modifier.fillMaxWidth(), onClick = { haptics.tick(); onGrade(false) })
            Text("يغيّر اختيارك موعد المراجعة فقط. تبقى علامة الإتقان بيدك.", style = SixthType.Micro)
        } else {
            Text("جرّب حلّ السؤال من الذاكرة. خذ وقتك واستعمل الورقة والقلم إذا احتجت.",
                style = SixthType.Meta)
            PrimaryButton("اكشف طريقة الحلّ", icon = Icons.Rounded.Visibility, accent = accent,
                modifier = Modifier.fillMaxWidth(), onClick = onReveal)
        }
    }
}
