package com.sixthos.app.ui.today

import android.app.TimePickerDialog
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sixthos.app.alarm.AlarmScheduler
import com.sixthos.app.data.*
import com.sixthos.app.domain.DayPlanner
import com.sixthos.app.domain.StudyCompanion
import com.sixthos.app.domain.StateEngine
import com.sixthos.app.domain.TimeFormat
import com.sixthos.app.ui.components.*
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType
import java.time.LocalDate

private val planSaver = Saver<DayPlan, String>(
    save = { Repository.json.encodeToString(DayPlan.serializer(), it) },
    restore = { Repository.json.decodeFromString(DayPlan.serializer(), it) },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TomorrowPlannerSheet(
    state: AppState,
    today: LocalDate,
    onSave: (DayPlan) -> Boolean,
    onDismiss: () -> Unit,
) {
    val initial = rememberSaveable(stateSaver = planSaver) { mutableStateOf(DayPlanner.tomorrow(state, today)) }.value
    val date = LocalDate.parse(initial.date)
    if (date != today.plusDays(1)) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    var draft by rememberSaveable(stateSaver = planSaver) { mutableStateOf(initial) }
    var discard by remember { mutableStateOf(false) }
    val history = remember { mutableStateListOf<DayPlan>() }
    val dirty = draft != initial
    val latestDirty by rememberUpdatedState(dirty)
    val sheet = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { value ->
            if (value == SheetValue.Hidden && latestDirty) { discard = true; false } else true
        },
    )
    fun close() { if (dirty) discard = true else onDismiss() }
    ModalBottomSheet(
        onDismissRequest = ::close, sheetState = sheet, containerColor = SixthPalette.Level1Card,
        dragHandle = null,
    ) {
        TomorrowContent(
            draft, date,
            onEdit = { next ->
                if (next != draft) {
                    val step = next.firstSteps.keys.union(draft.firstSteps.keys).firstOrNull {
                        next.firstSteps[it] != draft.firstSteps[it]
                    }
                    // Group typing a cue into one undo step, independent of subject/time changes.
                    val typing = step != null && draft.copy(firstSteps = next.firstSteps) == next &&
                        history.lastOrNull()?.let { last ->
                            last.copy(firstSteps = draft.firstSteps) == draft && last.firstSteps[step] != draft.firstSteps[step]
                        } == true
                    if (!typing) {
                        if (history.size >= 40) history.removeAt(0)
                        history.add(draft)
                    }
                    draft = next
                }
            },
            canUndo = history.isNotEmpty() || dirty,
            onUndo = { draft = if (history.isEmpty()) initial else history.removeAt(history.lastIndex) },
            onSave = { if (onSave(draft)) onDismiss() }, onClose = ::close,
            review = StateEngine.isExamPeriodActive(DayPlanner.project(state, date), date),
        )
    }
    if (discard) ConfirmActionDialog(
        title = "تترك التعديلات؟", message = "يبقى آخر جدول حفظته للغد. يمكنك الرجوع لمتابعة التعديل.",
        confirmLabel = "اترك التعديلات", isDestructive = true, onConfirm = onDismiss, onDismiss = { discard = false },
    )
}

@Composable
internal fun TomorrowContent(
    draft: DayPlan,
    date: LocalDate,
    onEdit: (DayPlan) -> Unit,
    canUndo: Boolean,
    onUndo: () -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
    review: Boolean = false,
) {
    val rows = remember(draft, date) { DayPlanner.rows(draft, date) }
    val enabled = rows.filterNot { it.id in draft.disabled }
    val issue = DayPlanner.problem(draft, date)
    val weekend = StateEngine.resolveTemplate(date, draft.template) == TemplateOverride.WEEKEND
    var expanded by rememberSaveable(weekend) { mutableStateOf<String?>(null) }
    val haptics = rememberHaptics()
    val napTarget = if (weekend) "h6" else "w6"
    val napMinute = if (weekend) AlarmScheduler.NAP_WEEKEND_MIN else AlarmScheduler.NAP_WORKDAY_MIN
    val napPossible = enabled.any { it.id == napTarget && it.startMin > napMinute }

    Column(Modifier.fillMaxWidth().fillMaxHeight(.96f).imePadding().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("جدول الغد", style = SixthType.ScreenTitle)
                Text(TimeFormat.formatArabicDate(date), style = SixthType.Meta, color = SixthPalette.Cyan)
            }
            IconButton(onClick = onUndo, enabled = canUndo) {
                Icon(Icons.AutoMirrored.Rounded.Undo, "تراجع عن التعديل", tint = if (canUndo) SixthPalette.Cyan else SixthPalette.TextMuted)
            }
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "إغلاق", tint = SixthPalette.TextSecondary) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            TomorrowOverview(enabled)
            SegmentedPillBar(
                listOf(TemplateOverride.AUTO to "تلقائي", TemplateOverride.WORKDAY to "دوام", TemplateOverride.WEEKEND to "عطلة"),
                draft.template,
                onSelect = { choice ->
                    val same = StateEngine.resolveTemplate(date, choice) == StateEngine.resolveTemplate(date, draft.template)
                    onEdit(if (same) draft.copy(template = choice) else DayPlan(draft.date, template = choice, silenceNap = draft.silenceNap))
                },
            )
            Text("اضغط المحطة لتعديلها، أو أطفئ المفتاح لإلغائها غداً فقط.", style = SixthType.Micro)
            if (review) Text("وضع الامتحانات مفعّل. تبقى المراجعة أولوية على المادة المختارة.", style = SixthType.Meta, color = SixthPalette.Amber)
            for (row in rows) key(row.id) {
                val checked = row.id !in draft.disabled
                val selected = checked && expanded == row.id
                val label = when (row.id) {
                    "w2", "h2" -> "الدراسة الأولى"
                    "w6", "h4" -> "الدراسة الثانية"
                    "w10", "h6" -> "الدراسة الثالثة"
                    "h13", "w14" -> "القراءة المسائية"
                    else -> row.title
                }
                val subject = Seed.SUBJECTS.firstOrNull { it.id == draft.subjects[row.id] }
                val title = subject?.name ?: label
                val color = if (!checked) SixthPalette.TextMuted else subject?.let { Color(it.colorHex) } ?: CategoryVisuals.accent(row.category)
                val shape = RoundedCornerShape(18.dp)
                fun toggle(on: Boolean) {
                    haptics.tick()
                    expanded = null
                    onEdit(draft.copy(disabled = if (on) draft.disabled - row.id else draft.disabled + row.id))
                }
                Column(Modifier.fillMaxWidth().clip(shape)
                    .background(if (selected) color.copy(alpha = .09f) else SixthPalette.RecessedSurface)
                    .border(1.dp, if (selected) color.copy(alpha = .5f) else Color.Transparent, shape)) {
                    Row(Modifier.fillMaxWidth().tactileClickable {
                        if (!checked) toggle(true) else expanded = if (selected) null else row.id
                    }.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SquircleIconBadge(CategoryVisuals.icon(row.category), color, size = 36.dp, iconSize = 19.dp)
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(title, style = SixthType.Body, color = if (checked) SixthPalette.TextPrimary else SixthPalette.TextSecondary,
                                    modifier = Modifier.weight(1f, fill = false))
                                if (checked) Icon(if (selected) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    null, tint = SixthPalette.TextSecondary, modifier = Modifier.size(18.dp))
                            }
                            Text(if (checked) TimeFormat.formatTimeRange(row.startMin, row.endMin) else "ملغاة غداً", style = SixthType.Micro, color = color)
                        }
                        Switch(checked, ::toggle, modifier = Modifier.semantics { contentDescription = label })
                    }
                    if (selected) StationOptions(row, draft, onEdit, review)
                }
            }
            if (napPossible) Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("تذكير القيلولة", style = SixthType.Body)
                    Text("يتبع إعداد المنبّه عند ${TimeFormat.bidiLtr(TimeFormat.formatMinOfDay(napMinute))}", style = SixthType.Micro)
                }
                Switch(!draft.silenceNap, { onEdit(draft.copy(silenceNap = !it)) },
                    modifier = Modifier.semantics { contentDescription = "السماح بتذكير القيلولة غداً" })
            }
            Text("إلغاء محطة يلغي منبّهها دون تسجيل تخطٍّ أو غياب. منبّهاتك الشخصية تبقى كما هي.", style = SixthType.Micro)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = {
                    expanded = null
                    onEdit(draft.copy(disabled = if (enabled.isEmpty()) emptySet() else rows.map { it.id }.toSet()))
                }) { Text(if (enabled.isEmpty()) "فعّل المحطات" else "يوم راحة", style = SixthType.Meta, color = SixthPalette.Violet) }
                TextButton(onClick = { expanded = null; onEdit(DayPlan(draft.date)) }) {
                    Text("الجدول الأصلي", style = SixthType.Meta, color = SixthPalette.TextSecondary)
                }
            }
        }
        if (issue != null) Text(issue, modifier = Modifier.padding(top = 8.dp), style = SixthType.Meta, color = SixthPalette.Amber)
        PrimaryButton("حفظ جدول الغد", onClick = { haptics.confirm(); onSave() }, icon = Icons.Rounded.Check,
            enabled = issue == null, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
    }
}

@Composable
private fun TomorrowOverview(enabled: List<TaskDef>) {
    val study = enabled.filter { it.category == TaskCategory.STUDY }
    val minutes = study.sumOf { it.durationMin }
    val first = enabled.firstOrNull()
    val start = minOf(300, first?.startMin ?: 300)
    val end = 21 * 60 + 30
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
        .background(Brush.horizontalGradient(listOf(Color(0xFF162B3B), Color(0xFF202647))))
        .padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(if (first == null) Icons.Rounded.Bedtime else Icons.Rounded.WbTwilight, null,
                tint = SixthPalette.Amber, modifier = Modifier.size(21.dp))
            Text(when {
                first == null -> "يوم راحة"
                study.isEmpty() -> "بلا كتل دراسية"
                else -> "دراسة · ${TimeFormat.formatDurationAr(minutes)}"
            }, style = SixthType.CardTitle, modifier = Modifier.weight(1f))
            if (first != null) Text("البداية ${TimeFormat.bidiLtr(TimeFormat.formatMinOfDay(first.startMin))}", style = SixthType.Meta, color = SixthPalette.Cyan)
        }
        if (first != null) Canvas(Modifier.fillMaxWidth().height(7.dp)) {
            val unit = size.width / (end - start)
            val round = CornerRadius(size.height / 2)
            drawRoundRect(Color.White.copy(alpha = .11f), cornerRadius = round)
            for (task in enabled) {
                drawRoundRect(CategoryVisuals.accent(task.category), Offset(size.width - (task.endMin - start) * unit, 0f),
                    Size((task.durationMin * unit - 1.dp.toPx()).coerceAtLeast(1f), size.height), round)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StationOptions(row: TaskDef, draft: DayPlan, onEdit: (DayPlan) -> Unit, review: Boolean) {
    val context = LocalContext.current
    var pick by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (row.isFixedTime) {
            Text("وقت الدوام ثابت. أطفئ المفتاح إذا ما عندك دوام غداً. لن يُسجّل غياب.", style = SixthType.Meta)
            return@Column
        }
        SecondaryButton("تغيير وقت البداية", onClick = { pick = true }, icon = Icons.Rounded.Schedule,
            modifier = Modifier.fillMaxWidth())
        if (row.category == TaskCategory.STUDY) {
            Text("اختر المادة", style = SixthType.Meta)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (subject in listOf(null) + Seed.SUBJECTS) {
                    val selected = draft.subjects[row.id] == subject?.id
                    val accent = subject?.let { Color(it.colorHex) } ?: SixthPalette.Cyan
                    Box(Modifier.clip(RoundedCornerShape(12.dp))
                        .background(if (selected) accent.copy(alpha = .22f) else SixthPalette.RecessedSurface)
                        .tactileClickable {
                            onEdit(draft.copy(subjects = if (subject == null) draft.subjects - row.id
                                else draft.subjects + (row.id to subject.id)))
                        }.heightIn(min = 46.dp).padding(horizontal = 12.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                        Text(subject?.name ?: "حسب الجدول", style = SixthType.Meta,
                            color = if (selected) accent else SixthPalette.TextPrimary)
                    }
                }
            }
            if (!review) SixthTextField(
                value = draft.firstSteps[row.id].orEmpty(),
                onValueChange = { value ->
                    val line = value.replace('\n', ' ').take(StudyCompanion.STEP_LIMIT)
                    onEdit(draft.copy(firstSteps = if (line.isBlank()) draft.firstSteps - row.id
                        else draft.firstSteps + (row.id to line)))
                },
                label = "أول خطوة غداً · اختياري",
                placeholder = "مثلاً، أحلّ سؤال ٣ صفحة ٢٤",
                singleLine = false,
            )
        }
    }
    if (pick) DisposableEffect(context, row.id) {
        val dialog = TimePickerDialog(context, { _, hour, minute ->
            onEdit(draft.copy(startMinutes = draft.startMinutes + (row.id to hour * 60 + minute)))
        }, row.startMin / 60, row.startMin % 60, true)
        dialog.setOnDismissListener { pick = false }
        dialog.show()
        onDispose { dialog.setOnDismissListener(null); dialog.dismiss() }
    }
}
