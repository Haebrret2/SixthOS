package com.sixthos.app.ui.curriculum

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.sixthos.app.data.AppState
import com.sixthos.app.data.LectureDef
import com.sixthos.app.data.MistakeItem
import com.sixthos.app.data.MonthExam
import com.sixthos.app.data.Seed
import com.sixthos.app.data.SubjectDef
import com.sixthos.app.domain.MistakeReview
import com.sixthos.app.domain.TimeFormat
import com.sixthos.app.ui.AppActions
import com.sixthos.app.ui.components.AtmosphericBackdrop
import com.sixthos.app.ui.components.AnimatedProgressTrack
import com.sixthos.app.ui.components.ConfirmActionDialog
import com.sixthos.app.ui.components.HeroSpecularCard
import com.sixthos.app.ui.components.Level1Card
import com.sixthos.app.ui.components.PrimaryButton
import com.sixthos.app.ui.components.ScreenHeader
import com.sixthos.app.ui.components.SegmentedPillBar
import com.sixthos.app.ui.components.SixthTextField
import com.sixthos.app.ui.components.SquircleIconBadge
import com.sixthos.app.ui.components.StatusCapsule
import com.sixthos.app.ui.components.rememberHaptics
import com.sixthos.app.ui.components.tactileClickable
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType
import java.time.LocalDateTime
import android.app.DatePickerDialog
import java.time.LocalDate
import java.util.UUID
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import com.sixthos.app.ui.components.SecondaryButton
import com.sixthos.app.domain.CurriculumPlan
import com.sixthos.app.domain.StateEngine
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurriculumScreen(
    state: AppState,
    nowMinute: LocalDateTime,
    actions: AppActions,
    onOpenSettings: () -> Unit,
    onJumpToToday: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val today = nowMinute.toLocalDate()
    val daysToMidYear = remember(today) {
        TimeFormat.daysBetween(today, Seed.MID_YEAR_EXAM_DATE).coerceAtLeast(0)
    }

    var activeTab by rememberSaveable { mutableIntStateOf(0) }
    var expandedSubjectId by rememberSaveable { mutableStateOf<String?>(null) }
    var examsExpanded by rememberSaveable { mutableStateOf(false) }
    var showPastExams by rememberSaveable { mutableStateOf(false) }
    var pendingLectureConfirm by remember { mutableStateOf<Pair<SubjectDef, LectureDef>?>(null) }
    var editingExam by remember { mutableStateOf<MonthExam?>(null) }

    var mistakeSubjectFilter by rememberSaveable { mutableStateOf("all") }
    var onlyUnmastered by rememberSaveable { mutableStateOf(false) }
    var showAddMistake by rememberSaveable { mutableStateOf(false) }
    var practiceCards by remember(today) { mutableStateOf<List<MistakeItem>?>(null) }
    var deletingMistake by remember { mutableStateOf<MistakeItem?>(null) }

    var editingScope by rememberSaveable { mutableStateOf(false) }
    var viewAll by rememberSaveable { mutableStateOf(false) }
    val selection = state.midYearLectureIds.takeIf { it.isNotEmpty() && !viewAll }
    val metrics = remember(state.curriculum, state.arabicOptionalIncluded, selection) {
        CurriculumPlan.metrics(state, selection)
    }
    val visibleSubjects = remember(state.arabicOptionalIncluded, selection) {
        Seed.SUBJECTS.filter { CurriculumPlan.lectures(state, it, selection).isNotEmpty() }
    }
    if (editingScope) MidYearScopeSheet(state, onSave = { ids ->
        actions.setMidYearScope(ids)
        viewAll = false
        editingScope = false
        expandedSubjectId = null
    }, close = { editingScope = false })

    AtmosphericBackdrop(accent = SixthPalette.Blue) {
        Column(
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
            ScreenHeader(
                kicker = when {
                    today > Seed.MID_YEAR_EXAM_DATE -> "خطّتك الدراسية"
                    today == Seed.MID_YEAR_EXAM_DATE -> "اليوم يبدأ نصف السنة"
                    else -> "متبقٍ ${TimeFormat.formatDaysAr(daysToMidYear)} لنصف السنة"
                },
                title = "خارطة المنهج",
                subtitle = "",
                onOpenSettings = onOpenSettings,
            )
            SegmentedPillBar(
                options = listOf(
                    0 to "المحاضرات",
                    1 to "بنك الأخطاء (${state.mistakes.size})",
                ),
                selected = activeTab,
                onSelect = { activeTab = it },
            )
        }

        if (activeTab == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 6.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Unified Monochrome Progress Hero with Ring + Clean Divided Stat Row
                item(key = "curriculum_hero") {
                    HeroSpecularCard(accent = SixthPalette.Blue, contentPadding = PaddingValues(16.dp)) {
                        if (state.midYearLectureIds.isNotEmpty()) {
                            SegmentedPillBar(listOf(false to "المطلوب", true to "كل المنهج"), viewAll,
                                onSelect = { viewAll = it; expandedSubjectId = null })
                            Spacer(Modifier.height(12.dp))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            ProgressRingBadge(percent = metrics.percent, accent = SixthPalette.Blue)
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(if (selection != null) "مطلوب نصف السنة" else "المنهج الكامل", style = SixthType.Micro)
                                Text(
                                    text = "${metrics.done} من ${metrics.total} محاضرة",
                                    style = SixthType.SectionTitle,
                                )
                                TextButton(onClick = { editingScope = true }, contentPadding = PaddingValues(0.dp)) {
                                    Icon(Icons.Rounded.Edit, null, tint = SixthPalette.Cyan, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (state.midYearLectureIds.isEmpty()) "حدّد المطلوب" else "تعديل المطلوب",
                                        style = SixthType.Meta, color = SixthPalette.Cyan)
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        HorizontalDivider(thickness = 0.75.dp, color = SixthPalette.HairlineBorder)
                        Spacer(Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text("ساعات الفيديو المتبقية", style = SixthType.Micro)
                                Text(
                                    text = TimeFormat.formatHoursDecimal(metrics.remainingVideoMin),
                                    style = SixthType.SectionTitle,
                                    color = SixthPalette.TextPrimary,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(34.dp)
                                    .background(SixthPalette.HairlineBorder),
                            )
                            Spacer(Modifier.width(16.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text("وقت الدراسة التقديري", style = SixthType.Micro)
                                Text(
                                    text = TimeFormat.formatHoursDecimal(metrics.remainingWeightedMin),
                                    style = SixthType.SectionTitle,
                                    color = SixthPalette.Blue,
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("يشمل التقدير وقت الحلّ باليد للمواد العلمية.", style = SixthType.Micro)
                        if (metrics.total == 0) Text("لا توجد محاضرات ظاهرة في اختيارك. عدّل المطلوب أو افتح كل المنهج.", style = SixthType.Meta)
                        PlanCapacity(state, today, metrics.remainingWeightedMin)
                    }
                }

                fun androidx.compose.foundation.lazy.LazyListScope.monthlyExams() {
                    item(key = "month_exams") {
                        val (upcoming, past) = state.monthExams.partition { !it.done && (it.date == null || it.date >= today.toString()) }
                        val nextExam = StateEngine.nextUpcomingExam(state, today)
                        Level1Card(
                            contentPadding = PaddingValues(16.dp),
                            modifier = Modifier.animateContentSize(spring(dampingRatio = 0.8f, stiffness = 380f)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .tactileClickable {
                                        haptics.tick()
                                        examsExpanded = !examsExpanded
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                SquircleIconBadge(icon = Icons.AutoMirrored.Rounded.EventNote, accent = SixthPalette.Amber, size = 34.dp, iconSize = 18.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(if (state.examPeriodMode) "امتحاناتي" else "الامتحانات الشهرية", style = SixthType.CardTitle)
                                    Text(
                                        text = if (!state.examPeriodMode) "الأرشيف والمواعيد · المراجعة متوقّفة" else if (nextExam == null) "أضف موعداً للمراجعة" else "القادم · ${nextExam.subject} · ${nextExam.dateLabel}",
                                        style = SixthType.Micro,
                                    )
                                }
                                Icon(
                                    imageVector = if (examsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = SixthPalette.TextSecondary,
                                )
                            }
                            if (examsExpanded) {
                                Spacer(Modifier.height(12.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SecondaryButton(
                                        text = "إضافة امتحان", icon = Icons.Rounded.Add,
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = {
                                            editingExam = MonthExam(
                                                id = UUID.randomUUID().toString(), date = today.toString(),
                                                dateLabel = TimeFormat.formatArabicDate(today), subject = "",
                                            )
                                        },
                                    )
                                    if (past.isNotEmpty()) {
                                        TextButton(onClick = { showPastExams = !showPastExams }) {
                                            Text(if (showPastExams) "إخفاء السابقة" else "الامتحانات السابقة (${past.size})",
                                                style = SixthType.Meta, color = SixthPalette.Cyan)
                                        }
                                    }
                                    val exams = upcoming.sortedBy { it.date ?: "9999-12-31" } +
                                        if (showPastExams) past.sortedByDescending { it.date } else emptyList()
                                    for (exam in exams) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(SixthPalette.RecessedSurface)
                                                .tactileClickable {
                                                    haptics.tick()
                                                    actions.updateMonthExam(exam.copy(done = !exam.done))
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Icon(
                                                imageVector = if (exam.done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                                contentDescription = null,
                                                tint = if (exam.done) SixthPalette.Emerald else SixthPalette.TextMuted,
                                                modifier = Modifier.size(19.dp),
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${exam.subject} · ${exam.dateLabel}",
                                                    style = SixthType.Body,
                                                    color = if (exam.done) SixthPalette.TextMuted else SixthPalette.TextPrimary,
                                                    textDecoration = if (exam.done) TextDecoration.LineThrough else TextDecoration.None,
                                                )
                                                if (exam.scope.isNotBlank()) {
                                                    Text(exam.scope, style = SixthType.Micro)
                                                }
                                            }
                                            IconButton(onClick = { editingExam = exam }, modifier = Modifier.size(32.dp)) {
                                                Icon(Icons.Rounded.Edit, contentDescription = "تعديل", tint = SixthPalette.TextSecondary, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                }
                if (state.examPeriodMode) monthlyExams()

                // Clean Architectural Subject Cards (calm neutral surface + thin jewel progress bar)
                items(visibleSubjects, key = { "subj_${it.id}" }) { subject ->
                    val visibleLecs = CurriculumPlan.lectures(state, subject, selection)
                    val doneCount = visibleLecs.count { state.curriculum[it.id]?.done == true }
                    val progressFrac = if (visibleLecs.isEmpty()) 0f else doneCount.toFloat() / visibleLecs.size.toFloat()
                    val remVideo = visibleLecs.sumOf { CurriculumPlan.remaining(state, it) }
                    val remActual = (remVideo * subject.multiplier).roundToInt()
                    val firstUndone = visibleLecs.firstOrNull {
                        state.curriculum[it.id]?.done != true && CurriculumPlan.bookmark(state, it) > 0
                    } ?: visibleLecs.firstOrNull { state.curriculum[it.id]?.done != true }
                    val isExpanded = expandedSubjectId == subject.id
                    val accent = Color(subject.colorHex)

                    Level1Card(
                        borderColor = if (isExpanded) SixthPalette.HairlineStrong else SixthPalette.HairlineBorder,
                        modifier = Modifier.animateContentSize(spring(dampingRatio = 0.8f, stiffness = 380f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .tactileClickable {
                                    haptics.tick()
                                    expandedSubjectId = if (isExpanded) null else subject.id
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            SquircleIconBadge(icon = Icons.Rounded.AutoStories, accent = accent)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(subject.name, style = SixthType.CardTitle)
                                    Text(
                                        text = TimeFormat.bidiLtr("$doneCount / ${visibleLecs.size}"),
                                        style = SixthType.Micro,
                                        color = if (doneCount == visibleLecs.size) SixthPalette.Emerald else SixthPalette.TextSecondary,
                                    )
                                }
                                Text(subject.teacher, style = SixthType.Micro)
                            }
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = SixthPalette.TextMuted,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        Spacer(Modifier.height(12.dp))
                        // Animated subject progress bar
                        AnimatedProgressTrack(
                            progress = progressFrac,
                            accent = if (doneCount == visibleLecs.size) SixthPalette.Emerald else accent,
                            height = 4.5.dp,
                            trackColor = SixthPalette.SurfaceElevated,
                        )

                        if (!isExpanded && firstUndone != null) {
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SixthPalette.RecessedSurface)
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    val position = CurriculumPlan.bookmark(state, firstUndone)
                                    Text(if (position > 0) "أكمل من الدقيقة $position" else "التالي في الخطة",
                                        style = SixthType.Micro, color = if (position > 0) SixthPalette.Cyan else SixthPalette.TextMuted)
                                    Text(
                                        text = firstUndone.title,
                                        style = SixthType.Meta,
                                        color = SixthPalette.TextPrimary,
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SixthPalette.Blue)
                                        .tactileClickable {
                                            haptics.confirm()
                                            if (actions.assignLectureToTodayStudyBlock(firstUndone.id) != null) onJumpToToday()
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = SixthPalette.ZenAbyss, modifier = Modifier.size(15.dp))
                                    Text("ادرسها اليوم", style = SixthType.Micro, color = SixthPalette.ZenAbyss)
                                }
                            }
                        } else if (!isExpanded) {
                            Spacer(Modifier.height(8.dp))
                            Text("أتممت جميع محاضرات هذه المادة", style = SixthType.Micro, color = SixthPalette.Emerald)
                        }

                        if (isExpanded) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = if (remVideo == 0) "مكتملة بالكامل" else "المتبقي ${TimeFormat.formatDurationAr(remVideo)} · فعلي ${TimeFormat.formatMultiplier(subject.multiplier)} ${TimeFormat.formatDurationAr(remActual)}",
                                style = SixthType.Micro,
                                color = SixthPalette.TextSecondary,
                            )

                            if (subject.id == "ar") {
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(SixthPalette.RecessedSurface)
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("تضمين التوكيد والنداء", style = SixthType.Meta, color = SixthPalette.TextPrimary)
                                    Switch(
                                        checked = state.arabicOptionalIncluded,
                                        onCheckedChange = {
                                            haptics.tick()
                                            actions.setArabicOptionalIncluded(it)
                                        },
                                        colors = SwitchDefaults.colors(checkedTrackColor = SixthPalette.Blue),
                                    )
                                }
                            }

                            if (!subject.playlistUrl.isNullOrBlank()) {
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SixthPalette.SurfaceElevated)
                                        .tactileClickable {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(subject.playlistUrl)))
                                            }.onFailure { actions.notify("تعذر فتح الرابط") }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = SixthPalette.Blue, modifier = Modifier.size(15.dp))
                                    Text("فتح قائمة يوتيوب", style = SixthType.Micro, color = SixthPalette.Blue)
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (lec in visibleLecs) {
                                    val done = state.curriculum[lec.id]?.done == true
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(SixthPalette.RecessedSurface)
                                            .tactileClickable {
                                                haptics.tick()
                                                pendingLectureConfirm = subject to lec
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                            contentDescription = null,
                                            tint = if (done) SixthPalette.Emerald else SixthPalette.TextMuted,
                                            modifier = Modifier.size(19.dp),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = lec.title,
                                                style = SixthType.Body,
                                                color = if (done) SixthPalette.TextMuted else SixthPalette.TextPrimary,
                                                textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None,
                                            )
                                            val mark = CurriculumPlan.bookmark(state, lec)
                                            if (mark > 0 && !done) {
                                                Text("وصلت للدقيقة $mark من ${lec.minutes}", style = SixthType.Micro, color = SixthPalette.Cyan)
                                                Spacer(Modifier.height(5.dp))
                                                AnimatedProgressTrack(mark.toFloat() / lec.minutes, accent = SixthPalette.Cyan,
                                                    height = 4.dp, trackColor = SixthPalette.SurfaceElevated)
                                            } else Text(TimeFormat.formatDurationAr(lec.minutes), style = SixthType.Micro)
                                        }
                                        if (!done) {
                                            IconButton(
                                                onClick = {
                                                    haptics.confirm()
                                                    if (actions.assignLectureToTodayStudyBlock(lec.id) != null) onJumpToToday()
                                                },
                                                modifier = Modifier.size(32.dp),
                                            ) {
                                                Icon(Icons.Rounded.PlayArrow, contentDescription = "ادرسها اليوم", tint = SixthPalette.Blue, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (!state.examPeriodMode) monthlyExams()
            }
        } else {
            val filtered = remember(state.mistakes, mistakeSubjectFilter, onlyUnmastered) {
                state.mistakes.filter { item ->
                    (mistakeSubjectFilter == "all" || item.subjectId == mistakeSubjectFilter) &&
                        (!onlyUnmastered || !item.mastered)
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 6.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "mistake_controls") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilterSubjectChip(
                                label = "غير المتقن فقط",
                                selected = onlyUnmastered,
                                accent = SixthPalette.Amber,
                                onClick = {
                                    haptics.tick()
                                    onlyUnmastered = !onlyUnmastered
                                },
                            )
                            PrimaryButton(
                                text = "خطأ جديد",
                                icon = Icons.Rounded.Add,
                                onClick = { showAddMistake = true },
                            )
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item(key = "filter_all") {
                                FilterSubjectChip(
                                    label = "الكل (${state.mistakes.size})",
                                    selected = mistakeSubjectFilter == "all",
                                    accent = SixthPalette.Blue,
                                    onClick = { mistakeSubjectFilter = "all" },
                                )
                            }
                            items(Seed.SUBJECTS, key = { "mf_${it.id}" }) { subj ->
                                FilterSubjectChip(
                                    label = subj.name,
                                    selected = mistakeSubjectFilter == subj.id,
                                    accent = Color(subj.colorHex),
                                    onClick = { mistakeSubjectFilter = subj.id },
                                )
                            }
                        }
                    }
                }

                if (filtered.any { !it.mastered }) {
                    item(key = "mistake_practice") {
                        PracticeEntry(filtered, today) { practiceCards = it }
                    }
                }
                if (filtered.isEmpty()) {
                    item(key = "mistakes_empty") {
                        Level1Card {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                SquircleIconBadge(icon = Icons.Rounded.Lightbulb, accent = SixthPalette.Amber)
                                Text(
                                    text = if (state.mistakes.isEmpty()) {
                                        "بنك الأخطاء فارغ حالياً. أضف كل فخ وزاري أو خطأ تحله لتراجعه قبل نصف السنة."
                                    } else {
                                        "لا توجد أخطاء مطابقة للتصفية الحالية."
                                    },
                                    style = SixthType.Meta,
                                )
                            }
                        }
                    }
                } else {
                    items(filtered, key = { "mistake_${it.id}" }) { item ->
                        MistakeFlashcard(
                            item = item,
                            onToggleMastered = {
                                haptics.confirm()
                                actions.toggleMistakeMastered(item.id)
                            },
                            onDelete = { deletingMistake = item },
                        )
                    }
                }
            }
        }
    }
    }

    pendingLectureConfirm?.let { (subject, lecture) ->
        LectureProgressSheet(state, subject, lecture, actions) { pendingLectureConfirm = null }
    }

    if (editingExam != null) {
        val exam = editingExam!!
        var subject by remember(exam.id) { mutableStateOf(exam.subject) }
        var date by remember(exam.id) { mutableStateOf(runCatching { LocalDate.parse(exam.date) }.getOrNull()) }
        var scopeText by remember(exam.id) { mutableStateOf(exam.scope) }
        ModalBottomSheet(
            onDismissRequest = { editingExam = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SixthPalette.Level2Hero,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(if (exam.subject.isBlank()) "امتحان جديد" else "تعديل الامتحان", style = SixthType.SectionTitle)
                SixthTextField(value = subject, onValueChange = { subject = it }, label = "المادة")
                SecondaryButton(
                    text = date?.let { "${TimeFormat.formatArabicDate(it)} ${it.year}" } ?: "تحديد الموعد",
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.AutoMirrored.Rounded.EventNote,
                    onClick = {
                        val selected = date ?: today
                        DatePickerDialog(context, { _, year, month, day ->
                            date = LocalDate.of(year, month + 1, day)
                        }, selected.year, selected.monthValue - 1, selected.dayOfMonth).show()
                    },
                )
                Text(
                    if (state.examPeriodMode) "تُخصَّص المراجعة لأقرب امتحان قادم حتى تنهيه أو يمرّ موعده."
                    else "فعّل وضع الامتحانات من الإعدادات لتخصيص كتل الدراسة للمراجعة.",
                    style = SixthType.Meta,
                )
                SixthTextField(value = scopeText, onValueChange = { scopeText = it }, label = "المادة المطلوبة", singleLine = false)
                PrimaryButton(
                    text = "حفظ الامتحان",
                    enabled = subject.isNotBlank() && date != null,
                    onClick = {
                        val chosen = date ?: return@PrimaryButton
                        actions.updateMonthExam(exam.copy(
                            subject = subject.trim(), date = chosen.toString(),
                            dateLabel = TimeFormat.formatArabicDate(chosen), scope = scopeText.trim(),
                            done = exam.done && exam.date == chosen.toString(),
                        ))
                        editingExam = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    practiceCards?.let { cards ->
        MistakePracticeSheet(
            cards,
            onRecord = { card, recalled -> actions.recordMistakeReview(card, today, recalled) },
            onDismiss = { practiceCards = null },
        )
    }

    if (showAddMistake) {
        var subjectId by rememberSaveable {
            mutableStateOf(Seed.SUBJECTS.firstOrNull { it.id == mistakeSubjectFilter }?.id ?: Seed.SUBJECTS.first().id)
        }
        var chapter by rememberSaveable { mutableStateOf("") }
        var question by rememberSaveable { mutableStateOf("") }
        var solution by rememberSaveable { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = { showAddMistake = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SixthPalette.Level2Hero,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("إضافة خطأ أو فخ وزاري", style = SixthType.SectionTitle)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(Seed.SUBJECTS, key = { "addm_${it.id}" }) { subj ->
                        FilterSubjectChip(
                            label = subj.name,
                            selected = subjectId == subj.id,
                            accent = Color(subj.colorHex),
                            onClick = { subjectId = subj.id },
                        )
                    }
                }
                SixthTextField(value = chapter, onValueChange = { chapter = it }, label = "الفصل / الموضوع")
                SixthTextField(value = question, onValueChange = { question = it }, label = "السؤال أو الفخ الوزاري", singleLine = false)
                SixthTextField(value = solution, onValueChange = { solution = it }, label = "طريقة الحل الصحيحة", singleLine = false)
                PrimaryButton(
                    text = "حفظ في بنك الأخطاء",
                    enabled = question.isNotBlank() && solution.isNotBlank(),
                    onClick = {
                        haptics.confirm()
                        actions.addMistake(subjectId, chapter, question, solution)
                        showAddMistake = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (deletingMistake != null) {
        val m = deletingMistake!!
        ConfirmActionDialog(
            title = "حذف الخطأ؟",
            message = "هل تريد حذف «${m.question.take(60)}» من بنك الأخطاء؟",
            confirmLabel = "حذف",
            onConfirm = {
                haptics.confirm()
                actions.deleteMistake(m.id)
                deletingMistake = null
            },
            onDismiss = { deletingMistake = null },
            isDestructive = true,
        )
    }
}

@Composable
private fun ProgressRingBadge(percent: Int, accent: Color) {
    val sweep by animateFloatAsState(
        targetValue = (percent.coerceIn(0, 100) / 100f) * 360f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 220f),
        label = "ringSweep",
    )
    Box(modifier = Modifier.size(86.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(86.dp)) {
            val stroke = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(
                brush = androidx.compose.ui.graphics.Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.10f), Color.Transparent),
                    radius = size.minDimension / 2f,
                ),
            )
            drawArc(Color(0xFF202533), -90f, 360f, false, style = stroke)
            if (sweep > 0.5f) {
                drawArc(
                    color = accent.copy(alpha = 0.22f),
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round),
                )
                drawArc(accent, -90f, sweep, false, style = stroke)
            }
        }
        Text(
            text = TimeFormat.formatPercent(percent),
            style = SixthType.SectionTitle,
            color = SixthPalette.TextPrimary,
        )
    }
}

@Composable
private fun FilterSubjectChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.16f) else SixthPalette.Level1Card,
        label = "chipBg",
    )
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(0.8.dp, if (selected) accent.copy(alpha = 0.45f) else SixthPalette.HairlineBorder, RoundedCornerShape(10.dp))
            .tactileClickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(label, style = SixthType.Micro, color = if (selected) accent else SixthPalette.TextSecondary)
    }
}

@Composable
private fun MistakeFlashcard(
    item: MistakeItem,
    onToggleMastered: () -> Unit,
    onDelete: () -> Unit,
) {
    val haptics = rememberHaptics()
    val subject = remember(item.subjectId) { Seed.SUBJECTS.firstOrNull { it.id == item.subjectId } }
    val accent = subject?.let { Color(it.colorHex) } ?: SixthPalette.Blue
    var revealed by rememberSaveable(item.id) { mutableStateOf(false) }

    Level1Card(
        modifier = Modifier.animateContentSize(spring(dampingRatio = 0.8f, stiffness = 380f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                StatusCapsule(text = subject?.name ?: item.subjectId, accent = accent)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusCapsule(
                    text = if (item.mastered) "متقن" else "مراجعة",
                    accent = if (item.mastered) SixthPalette.Emerald else SixthPalette.Amber,
                    modifier = Modifier.tactileClickable(onClick = onToggleMastered),
                )
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف", tint = SixthPalette.TextMuted, modifier = Modifier.size(18.dp))
                }
            }
        }

        if (item.chapter.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(item.chapter, style = SixthType.Meta)
        }
        if (!item.mastered) MistakeReview.nextDate(item)?.let {
            Spacer(Modifier.height(6.dp))
            Text("موعد المراجعة · ${TimeFormat.formatArabicDate(it)}", style = SixthType.Micro)
        }
        Spacer(Modifier.height(12.dp))
        Text(item.question, style = SixthType.CardTitle)
        Spacer(Modifier.height(12.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(if (revealed) SixthPalette.Emerald.copy(alpha = 0.08f) else SixthPalette.RecessedSurface)
                .border(
                    1.dp,
                    if (revealed) SixthPalette.Emerald.copy(alpha = 0.35f) else SixthPalette.HairlineMuted,
                    RoundedCornerShape(14.dp),
                )
                .tactileClickable {
                    haptics.tick()
                    revealed = !revealed
                }
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = null,
                        tint = if (revealed) SixthPalette.Emerald else SixthPalette.Blue,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (revealed) "إخفاء طريقة الحل" else "اكشف طريقة الحل",
                        style = SixthType.Body,
                        color = if (revealed) SixthPalette.Emerald else SixthPalette.Blue,
                    )
                }
                Icon(
                    imageVector = if (revealed) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = SixthPalette.TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (revealed) {
                Text(item.solution, style = SixthType.Body, color = SixthPalette.TextPrimary)
            }
        }
    }
}
