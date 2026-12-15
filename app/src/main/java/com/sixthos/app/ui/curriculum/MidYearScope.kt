package com.sixthos.app.ui.curriculum

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.sixthos.app.data.*
import com.sixthos.app.domain.CurriculumPlan
import com.sixthos.app.domain.TimeFormat
import com.sixthos.app.ui.components.*
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType

private val lectureSelectionSaver = listSaver<Set<String>, String>(
    save = { it.toList() },
    restore = { it.toSet() },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MidYearScopeSheet(state: AppState, onSave: (Set<String>) -> Unit, close: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SixthPalette.Level1Card, dragHandle = null,
    ) { MidYearScopeContent(state, onSave, close) }
}

@Composable
internal fun MidYearScopeContent(state: AppState, onSave: (Set<String>) -> Unit, close: () -> Unit) {
    val groups = remember(state.arabicOptionalIncluded) {
        Seed.SUBJECTS.associateWith { subject -> CurriculumPlan.lectures(state, subject) }
    }
    val all = remember(groups) { groups.values.flatten().map { it.id }.toSet() }
    var picked by rememberSaveable(stateSaver = lectureSelectionSaver) {
        mutableStateOf(state.midYearLectureIds.intersect(all))
    }
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    val metrics = remember(picked, state.curriculum, state.arabicOptionalIncluded) { CurriculumPlan.metrics(state, picked) }
    Column(Modifier.fillMaxWidth().fillMaxHeight(.95f).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("مطلوب نصف السنة", style = SixthType.ScreenTitle, modifier = Modifier.weight(1f))
            IconButton(onClick = close) { Icon(Icons.Rounded.Close, "إغلاق", tint = SixthPalette.TextSecondary) }
        }
        Text("اختر المحاضرات الداخلة بالامتحان. يبقى تقدّمك محفوظاً في كل المنهج.", style = SixthType.Meta)
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${picked.size} من ${all.size} محاضرة", style = SixthType.Body, color = SixthPalette.Cyan)
                if (picked.isNotEmpty()) Text("المتبقي تقريباً · ${TimeFormat.formatDurationAr(metrics.remainingWeightedMin)}", style = SixthType.Micro)
            }
            TextButton(onClick = { picked = if (picked == all) emptySet() else all }) {
                Text(if (picked == all) "ألغِ التحديد" else "حدّد الكل", style = SixthType.Meta, color = SixthPalette.Blue)
            }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((subject, lectures) in groups) {
                val ids = lectures.map { it.id }.toSet()
                val count = ids.count { it in picked }
                val open = expanded == subject.id
                item(key = subject.id) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SixthPalette.Level2Hero)
                        .tactileClickable { expanded = if (open) null else subject.id }.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SquircleIconBadge(Icons.Rounded.AutoStories, Color(subject.colorHex), size = 32.dp, iconSize = 18.dp)
                        Column(Modifier.weight(1f)) {
                            Text(subject.name, style = SixthType.Body)
                            Text(if (count == 0) "اختر المحاضرات" else "$count من ${ids.size}", style = SixthType.Micro)
                        }
                        TextButton(onClick = {
                            picked = if (count == ids.size) picked - ids else picked + ids
                        }) {
                            Text(if (count == ids.size) "إلغاء" else "الكل", style = SixthType.Meta, color = SixthPalette.Cyan)
                        }
                        Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = SixthPalette.TextSecondary)
                    }
                }
                if (open) items(lectures, key = { it.id }) { lecture ->
                    val checked = lecture.id in picked
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(if (checked) SixthPalette.Cyan.copy(alpha = .09f) else SixthPalette.RecessedSurface)
                        .toggleable(checked, role = Role.Checkbox) { select ->
                            picked = if (select) picked + lecture.id else picked - lecture.id
                        }.heightIn(min = 54.dp).padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Checkbox(checked, onCheckedChange = null)
                        Column(Modifier.weight(1f)) {
                            Text(lecture.title, style = SixthType.Body)
                            val remaining = CurriculumPlan.remaining(state, lecture)
                            Text(if (remaining == 0) "أنجزتَها" else "متبقّي الفيديو · ${TimeFormat.formatDurationAr(remaining)}", style = SixthType.Micro)
                        }
                    }
                }
            }
        }
        PrimaryButton(if (picked == all) "اعتماد كل المنهج" else "حفظ المطلوب",
            onClick = { onSave(if (picked == all) emptySet() else picked) },
            enabled = picked.isNotEmpty(), icon = Icons.Rounded.Check, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
    }
}
