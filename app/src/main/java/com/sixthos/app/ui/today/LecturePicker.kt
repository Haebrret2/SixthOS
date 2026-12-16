package com.sixthos.app.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sixthos.app.data.*
import com.sixthos.app.domain.CurriculumPlan
import com.sixthos.app.domain.LectureGuide
import com.sixthos.app.domain.TimeFormat
import com.sixthos.app.ui.components.*
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType
import java.time.LocalDate

@Composable
internal fun LecturePickerContent(
    state: AppState, timer: ActiveTimer, date: LocalDate, nowMs: Long,
    onChoose: (String?) -> Unit, onClose: () -> Unit,
) {
    val current = state.tasks[timer.taskId]?.linkedLectureId
    val choices = remember(state.curriculum, state.arabicOptionalIncluded, state.midYearLectureIds) { LectureGuide.available(state) }
    val preferred = remember(choices, state.todayPlan, current, date, timer.taskId) {
        LectureGuide.suggestion(state, date, timer.taskId, choices)
    }
    val minutes = ((timer.blockEndMs - (timer.pausedAtMs ?: nowMs)).coerceAtLeast(0L) / 60000L).toInt()
    var subject by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(choices, subject, query, preferred) {
        LectureGuide.filter(choices, subject, query).sortedByDescending { it == preferred }
    }
    Column(Modifier.fillMaxWidth().fillMaxHeight(.92f).imePadding().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("محاضرة هذه الكتلة", style = SixthType.SectionTitle, modifier = Modifier.weight(1f))
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "إغلاق", tint = SixthPalette.TextSecondary) }
        }
        SixthTextField(query, {
            query = it
            if (it.isNotBlank()) subject = null
        }, "ابحث عن مادة أو فصل", Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (s in listOf(null) + Seed.SUBJECTS) {
                val picked = subject == s?.id
                Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (picked) SixthPalette.Blue else SixthPalette.SurfaceElevated)
                    .semantics { selected = picked }.tactileClickable { subject = s?.id; query = "" }
                    .heightIn(min = 45.dp).padding(horizontal = 13.dp), contentAlignment = Alignment.Center) {
                    Text(s?.name ?: "الكل", style = SixthType.Meta,
                        color = if (picked) SixthPalette.ZenAbyss else SixthPalette.TextPrimary)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("المتاح · ${results.size}", style = SixthType.Meta, modifier = Modifier.weight(1f))
            if (current != null) TextButton(onClick = { onChoose(null) }) {
                Text("فكّ الربط", style = SixthType.Meta, color = SixthPalette.Amber)
            }
        }
        if (results.isEmpty()) {
            Text(if (choices.isEmpty()) "أنهيت كل المحاضرات المشمولة." else "لا توجد نتائج. جرّب كلمة أخرى أو اختر الكل.", style = SixthType.Body)
        } else key(subject, query) {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(bottom = 20.dp)) {
                items(results, key = { it.lecture.id }) { choice ->
                    val lecture = choice.lecture
                    val linked = current == lecture.id
                    val mark = CurriculumPlan.bookmark(state, lecture)
                    val target = LectureGuide.segmentEnd(state, choice, minutes)
                    val accent = if (linked) SixthPalette.Emerald else SixthPalette.Cyan
                    val shape = RoundedCornerShape(18.dp)
                    Column(Modifier.fillMaxWidth().clip(shape)
                        .background(if (choice == preferred) SixthPalette.Level2Hero else SixthPalette.RecessedSurface)
                        .border(1.dp, if (choice == preferred) accent.copy(alpha = .4f) else SixthPalette.HairlineBorder, shape)
                        .tactileClickable { if (linked) onClose() else onChoose(lecture.id) }.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Box(Modifier.size(8.dp).background(Color(choice.subject.colorHex), RoundedCornerShape(5.dp)))
                            Text(choice.subject.name, style = SixthType.Meta, modifier = Modifier.weight(1f))
                            Text(when {
                                linked -> "مرتبطة الآن"
                                mark > 0 -> "من الدقيقة $mark"
                                lecture.id in state.midYearLectureIds -> "مطلوب نصف السنة"
                                choice == preferred -> "مادة اليوم"
                                else -> TimeFormat.formatDurationAr(lecture.minutes)
                            }, style = SixthType.Micro, color = accent)
                        }
                        Text(lecture.title, style = SixthType.Body)
                        if (target > mark) {
                            Text(if (target == lecture.minutes) "قد تكفي الكتلة لإكمالها"
                                else "اقتراح لهذه الكتلة · حتى الدقيقة $target", style = SixthType.Micro)
                        }
                    }
                }
            }
        }
    }
}
