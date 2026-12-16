package com.sixthos.app.ui.curriculum

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sixthos.app.data.*
import com.sixthos.app.domain.CurriculumPlan
import com.sixthos.app.domain.TimeFormat
import com.sixthos.app.ui.AppActions
import com.sixthos.app.ui.components.*
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType
import java.time.LocalDate

@Composable
internal fun PlanCapacity(state: AppState, today: LocalDate, remainingMin: Int, videoMin: Int) {
    if (remainingMin == 0) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    Spacer(Modifier.height(8.dp))
    Row(
        Modifier.fillMaxWidth().tactileClickable { expanded = !expanded }.heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (today < Seed.MID_YEAR_EXAM_DATE) "الوقت المتبقي وسعة الجدول" else "وقت الدراسة المتبقي", style = SixthType.Meta, color = SixthPalette.Cyan,
            modifier = Modifier.weight(1f))
        Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = SixthPalette.Cyan)
    }
    if (!expanded) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Text("الفيديو المتبقي", style = SixthType.Micro)
            Text(TimeFormat.formatHoursDecimal(videoMin), style = SixthType.SectionTitle)
        }
        Column(Modifier.weight(1f)) {
            Text("مع الحلّ باليد", style = SixthType.Micro)
            Text(TimeFormat.formatHoursDecimal(remainingMin), style = SixthType.SectionTitle, color = SixthPalette.Blue)
        }
    }
    Spacer(Modifier.height(8.dp))
    if (today >= Seed.MID_YEAR_EXAM_DATE) return
    val days = CurriculumPlan.availableDays(state, today)
    if (days == null) {
        Text("حدّد تواريخ الامتحانات حتى نحسب أيام المراجعة.", style = SixthType.Meta)
        return
    }
    if (days == 0) {
        Text("لا توجد أيام كاملة متاحة للمنهج قبل نصف السنة في الجدول الحالي.", style = SixthType.Meta)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("الأيام الكاملة المتاحة من الغد قبل نصف السنة · $days. نستبعد المراجعات الشهرية والكتل الملغاة غداً، ونفترض تخصيص الباقي للدراسة.",
            style = SixthType.Meta)
        for ((tier, name, color) in listOf(
            Triple(DayTier.TIER_A, "الذهبي", SixthPalette.Blue),
            Triple(DayTier.TIER_B, "الواقعي", SixthPalette.Cyan),
            Triple(DayTier.TIER_C, "النجاة", SixthPalette.Emerald),
        )) {
            val minutes = CurriculumPlan.capacityForPlan(state, today, days, tier)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(name, style = SixthType.Meta, color = color)
                    Text(TimeFormat.formatHoursDecimal(minutes), style = SixthType.Body)
                }
                AnimatedProgressTrack(progress = (minutes.toFloat() / remainingMin).coerceIn(0f, 1f),
                    accent = color, height = 5.dp, trackColor = SixthPalette.SurfaceElevated)
            }
        }
        Text(when {
            remainingMin > CurriculumPlan.capacityForPlan(state, today, days, DayTier.TIER_A) ->
                "المتبقّي أكبر من وقت الكتل المتاحة. حدّد المطلوب للامتحان أولاً، وحافظ على نومك."
            remainingMin > CurriculumPlan.capacityForPlan(state, today, days, DayTier.TIER_B) ->
                "قد تحتاج أياماً بالطور الذهبي. اخترها حين تكون طاقتك عالية."
            else -> "الوقت المتاح في الطور الواقعي يكفي وفق التقدير الحالي."
        }, style = SixthType.Meta, color = SixthPalette.TextPrimary)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LectureProgressSheet(
    state: AppState,
    subject: SubjectDef,
    lecture: LectureDef,
    actions: AppActions,
    onDismiss: () -> Unit,
) {
    val done = state.curriculum[lecture.id]?.done == true
    var confirm by remember(lecture.id) { mutableStateOf(false) }
    if (done || confirm) {
        ConfirmActionDialog(
            title = if (done) "إلغاء إنجاز المحاضرة؟" else "أنهيت المحاضرة كاملة؟",
            message = if (done) "تعود «${lecture.title}» إلى الخطة مع آخر موضع حفظته."
                else "أكّد إنجاز «${lecture.title}» بعد تطبيق ما درست.",
            confirmLabel = if (done) "إلغاء الإنجاز" else subject.confirmLabel,
            onConfirm = { actions.toggleLectureDone(lecture.id, !done); onDismiss() },
            onDismiss = { if (done) onDismiss() else confirm = false },
            isDestructive = done,
        )
        return
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SixthPalette.Level2Hero,
    ) {
        LectureProgressContent(
            subject, lecture, CurriculumPlan.bookmark(state, lecture),
            onSave = { actions.saveLecturePosition(lecture.id, it); onDismiss() },
            onFinish = { confirm = true }, onDismiss = onDismiss,
        )
    }
}

@Composable
internal fun LectureProgressContent(
    subject: SubjectDef,
    lecture: LectureDef,
    position: Int,
    onSave: (Int) -> Unit,
    onFinish: () -> Unit,
    onDismiss: () -> Unit,
) {
    var raw by rememberSaveable(lecture.id, position) { mutableStateOf(if (position > 0) position.toString() else "") }
    val value = TimeFormat.normalizeDigits(raw).toIntOrNull()
    val valid = value != null && value in 0 until lecture.minutes
    Column(
        Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("إلى أين وصلت؟", style = SixthType.ScreenTitle)
        Text("${subject.name} · ${lecture.title}", style = SixthType.Body)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(if (position > 0) "آخر حفظ · الدقيقة $position" else "بداية المحاضرة", style = SixthType.Micro)
            Text("المدة ${TimeFormat.formatDurationAr(lecture.minutes)}", style = SixthType.Micro)
        }
        AnimatedProgressTrack(
            progress = ((value?.takeIf { valid } ?: position).toFloat() / lecture.minutes).coerceIn(0f, 1f),
            accent = SixthPalette.Cyan, height = 6.dp, trackColor = SixthPalette.SurfaceElevated,
        )
        SixthTextField(
            value = raw, onValueChange = { raw = it }, label = "دقيقة التوقّف في الفيديو",
            keyboardType = KeyboardType.Number, placeholder = "مثلاً ٤٢",
        )
        Text(
            when {
                raw.isNotBlank() && !valid -> "أدخل دقيقة من 0 إلى ${lecture.minutes - 1}، أو اختر إنهاء المحاضرة."
                value == 0 && position > 0 -> "سيُمسح الموضع المحفوظ وتبدأ من أول الفيديو."
                else -> "اكتب الدقيقة التي وصلت إليها في الفيديو. يبقى إكمال المحاضرة بحاجة إلى تأكيدك."
            },
            style = SixthType.Meta, color = if (raw.isNotBlank() && !valid) SixthPalette.Amber else SixthPalette.TextSecondary,
        )
        PrimaryButton(
            text = if (value == 0 && position > 0) "مسح الموضع" else "حفظ موضعي",
            icon = Icons.Rounded.Bookmark, modifier = Modifier.fillMaxWidth(),
            enabled = valid && value != position,
            onClick = { if (valid) onSave(value) },
        )
        SecondaryButton("أنهيت المحاضرة كاملة", onClick = onFinish, modifier = Modifier.fillMaxWidth(),
            icon = Icons.Rounded.CheckCircle, iconTint = SixthPalette.Emerald)
        TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("العودة دون تغيير", style = SixthType.Meta)
        }
    }
}
