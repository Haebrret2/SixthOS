package com.sixthos.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sixthos.app.data.AppState
import com.sixthos.app.data.DayRecord
import com.sixthos.app.data.StudyBlockRecord
import com.sixthos.app.data.TaskStatus
import com.sixthos.app.domain.StudyHistory
import com.sixthos.app.domain.TimeFormat
import com.sixthos.app.ui.AppActions
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType
import java.time.LocalDate
import java.time.LocalDateTime

private fun week(state: AppState, now: LocalDateTime): Map<LocalDate, DayRecord> {
    val today = now.toLocalDate()
    val dates = (StudyHistory.REVIEW_DAYS - 1 downTo 0).map { today.minusDays(it.toLong()) }
    return dates.mapNotNull { date ->
        val record = if (date == today) StudyHistory.snapshot(state, date, TimeFormat.minOfDay(now))
            else state.history.lastOrNull { it.date == date.toString() }
        record?.let { date to it }
    }.toMap()
}

@Composable
fun StudyWeekCard(state: AppState, now: LocalDateTime, actions: AppActions) {
    val records = remember(state, now) { week(state, now) }
    val confirmed = records.values.sumOf { it.studyDone }
    var reviewDate by remember(now.toLocalDate()) { mutableStateOf<LocalDate?>(null) }
    Level1Card(contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SquircleIconBadge(Icons.Rounded.BarChart, SixthPalette.Cyan)
            Column(Modifier.weight(1f)) {
                Text("دراستك في آخر ٧ أيام", style = SixthType.CardTitle)
                Text(if (confirmed == 0) "الكتل المؤكدة من هدف كل يوم" else "مجموع الكتل المؤكّدة هذا الأسبوع · $confirmed",
                    style = SixthType.Micro)
            }
        }
        Spacer(Modifier.height(14.dp))
        WeekBars(records, now.toLocalDate(), null) { reviewDate = it }
        Spacer(Modifier.height(8.dp))
        Text("«—» تعني أن الدراسة غير مسجّلة. اضغط على يوم لمراجعته.", style = SixthType.Micro)
    }
    reviewDate?.let { date ->
        StudyReviewSheet(state, now, actions, date) { reviewDate = null }
    }
}

@Composable
private fun WeekBars(
    records: Map<LocalDate, DayRecord>,
    today: LocalDate,
    selected: LocalDate?,
    onSelect: (LocalDate) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (offset in StudyHistory.REVIEW_DAYS - 1 downTo 0) {
            val date = today.minusDays(offset.toLong())
            val record = records[date]
            val hasResult = record?.hasStudyResult == true
            val label = when {
                !hasResult -> "—"
                record!!.studyDone > record.studyGoal!! -> "${record.studyDone}✓"
                else -> "${record.studyDone}/${record.studyGoal}"
            }
            val full = hasResult && record!!.ratePercent == 100
            val accent = when {
                full -> SixthPalette.Emerald
                hasResult -> SixthPalette.Cyan
                else -> SixthPalette.TextSecondary
            }
            val active = date == selected
            val shape = RoundedCornerShape(12.dp)
            Column(
                Modifier.weight(1f).clip(shape)
                    .background(if (active) SixthPalette.Blue.copy(alpha = 0.14f) else Color.Transparent)
                    .border(1.dp, if (active) SixthPalette.Blue else Color.Transparent, shape)
                    .semantics {
                        contentDescription = TimeFormat.formatArabicDate(date) + if (hasResult)
                            "، المنجز ${record!!.studyDone}، الهدف ${record.studyGoal}" else "، بلا تسجيل دراسي"
                    }
                    .tactileClickable(enabled = record != null) { onSelect(date) }
                    .padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(TimeFormat.bidiLtr(label), style = SixthType.Micro, color = accent)
                Box(
                    Modifier.width(12.dp).height(48.dp).clip(RoundedCornerShape(6.dp))
                        .background(SixthPalette.SurfaceElevated),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    if (hasResult && record!!.ratePercent > 0) {
                        Box(Modifier.fillMaxWidth().fillMaxHeight(record.ratePercent.coerceIn(0,100) / 100f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Brush.verticalGradient(listOf(accent, accent.copy(alpha = 0.55f)))))
                    }
                }
                Text(if (offset == 0) "اليوم" else date.dayOfMonth.toString(), style = SixthType.Micro,
                    color = if (active || offset == 0) SixthPalette.TextPrimary else SixthPalette.TextSecondary)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyReviewSheet(
    state: AppState,
    now: LocalDateTime,
    actions: AppActions,
    initialDate: LocalDate = now.toLocalDate(),
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SixthPalette.Level1Card,
    ) {
        StudyReviewContent(state, now, actions, initialDate)
    }
}

@Composable
internal fun StudyReviewContent(state: AppState, now: LocalDateTime, actions: AppActions, initialDate: LocalDate) {
    val today = now.toLocalDate()
    val records = remember(state, now) { week(state, now) }
    var selected by remember(today) {
        mutableStateOf(initialDate.coerceIn(today.minusDays(StudyHistory.REVIEW_DAYS - 1L), today))
    }
    var paper by remember(selected) { mutableStateOf<StudyBlockRecord?>(null) }
    val record = records[selected]
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("درست بعيداً عن الهاتف؟", style = SixthType.ScreenTitle)
        Text("سجّل الكتل التي أنجزتها فقط. ترك الخانة فارغة لا يعني أنك أهملتها، ولن يتغيّر تقدّم المنهج.", style = SixthType.Meta)
        WeekBars(records, today, selected) { selected = it }
        Text(TimeFormat.formatArabicDate(selected), style = SixthType.CardTitle)
        val blocks = record?.studyBlocks.orEmpty().filter { it.status != TaskStatus.PENDING && it.status != TaskStatus.ACTIVE }
        if (blocks.isEmpty()) {
            Text(when {
                record == null -> "لا يوجد سجل لهذا التاريخ."
                record.studyGoal == 0 -> "لا توجد كتل دراسية مخطّطة لهذا اليوم."
                record.studyGoal == null -> "السجل القديم يشمل كل المحطات. احتفظنا به كما هو دون تقدير عدد كتل الدراسة."
                else -> "تظهر الكتلة هنا بعد انتهاء وقتها. يمكنك اختيار يوم سابق من الأعلى."
            }, style = SixthType.Meta)
        }
        for (block in blocks) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(SixthPalette.Level2Hero)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(TimeFormat.bidiLtr(TimeFormat.formatMinOfDay(block.startMin)), style = SixthType.Meta,
                        color = SixthPalette.Cyan)
                    Spacer(Modifier.width(10.dp))
                    Text(block.title, style = SixthType.Body, modifier = Modifier.weight(1f))
                }
                when {
                    block.confirmedAway -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = SixthPalette.Emerald, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("سجّلتها يدوياً", style = SixthType.Meta, color = SixthPalette.Emerald, modifier = Modifier.weight(1f))
                        TextButton(onClick = { actions.reportStudy(selected, block.id, false, false) }) {
                            Text("تراجع", style = SixthType.Body)
                        }
                    }
                    block.status == TaskStatus.DONE -> Text("مُنجزة", style = SixthType.Meta, color = SixthPalette.Emerald)
                    block.status == TaskStatus.SKIPPED -> Text("تخطّيتها", style = SixthType.Meta)
                    else -> SecondaryButton(
                        "درستُ هذه الكتلة", modifier = Modifier.fillMaxWidth(), icon = Icons.Rounded.CheckCircle,
                        iconTint = SixthPalette.Emerald,
                        onClick = {
                            if (block.requiresPaper) paper = block
                            else actions.reportStudy(selected, block.id, true, false)
                        },
                    )
                }
            }
        }
    }
    paper?.let { block ->
        ConfirmActionDialog(
            title = "حللت بالورقة والقلم؟",
            message = "تُحتسب هذه الكتلة بعد التطبيق باليد. يمكنك الرجوع وتسجيلها لاحقاً.",
            confirmLabel = "نعم، حللت باليد",
            onConfirm = { actions.reportStudy(selected, block.id, true, true); paper = null },
            onDismiss = { paper = null },
        )
    }
}
