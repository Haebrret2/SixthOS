package com.sixthos.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sixthos.app.data.AppState
import com.sixthos.app.domain.StudyCompanion
import com.sixthos.app.domain.TimeFormat
import com.sixthos.app.ui.AppActions
import com.sixthos.app.ui.theme.SixthPalette
import com.sixthos.app.ui.theme.SixthType
import java.time.LocalDate
import java.time.LocalDateTime

@Composable
fun StudyWeekCard(state: AppState, now: LocalDateTime, actions: AppActions) {
    val week = remember(state, now) { StudyCompanion.week(state, now) }
    val today = now.toLocalDate()
    var review by remember(today) { mutableStateOf<LocalDate?>(null) }
    val ink = Color(0xFF0B1724)
    val sky = Sky.NIGHT
    LandscapeCard(sky) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(top = 15.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("آخر ٧ أيام", style = SixthType.CardTitle)
            Text(if (week.studyDays > 0) "أيام الدراسة · ${week.studyDays}" else "كل يوم بداية",
                style = SixthType.Meta, color = sky.light)
        }
        Box(Modifier.fillMaxWidth().height(206.dp)) {
            MarshScene(sky,Modifier.align(Alignment.BottomCenter).height(145.dp),centerSun = true)
            val heights = listOf(24,11,22,4,17,8,19)
            Canvas(Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 6.dp)) {
                fun point(i: Int) = Offset(size.width*(6.5f-i)/7f,(heights[i]+20).dp.toPx())
                for(i in 1..6) drawLine(Color.White.copy(.24f),point(i-1),point(i),.8.dp.toPx())
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
                week.days.forEachIndexed { index, day ->
                    val date = today.minusDays(6L-index)
                    val lit = day != null && day.studyDone > 0
                    val goal = day != null && StudyCompanion.goalMet(day)
                    val color = if (goal) SixthPalette.Amber else SixthPalette.Emerald
                    val label = if (index == 6) "اليوم" else date.dayOfMonth.toString()
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                        .semantics(mergeDescendants = true) {
                            contentDescription = TimeFormat.formatArabicDate(date) + when {
                                !lit -> "، بلا دراسة مؤكدة"
                                goal -> "، تحقّق الهدف، ${day?.studyDone} كتل"
                                else -> "، ${day?.studyDone} كتل مؤكدة"
                            }
                        }
                        .tactileClickable(enabled = day != null) { review = date }
                        .padding(top = heights[index].dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                            if (lit) StarSeal(Modifier.size(if (goal) 35.dp else 27.dp), color)
                            else Canvas(Modifier.size(11.dp)) {
                                drawCircle(sky.top)
                                drawCircle(SixthPalette.TextMuted, style = Stroke(1.dp.toPx()))
                            }
                        }
                        Text(label, style = SixthType.Micro,
                            color = if (index == 6) sky.light else SixthPalette.TextPrimary)
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().background(ink).padding(horizontal = 14.dp).padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                for ((count,label,color) in listOf(
                    Triple(week.blocks, "كتل مؤكدة", SixthPalette.Emerald),
                    Triple(week.goals, "أيام الهدف", SixthPalette.Amber),
                    Triple(week.returns, "أيام العودة", SixthPalette.Cyan),
                )) {
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(color.copy(.065f))
                        .padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (count > 0) count.toString() else "—", style = SixthType.BentoKpi, color = color)
                        Text(label, style = SixthType.Micro, textAlign = TextAlign.Center)
                    }
                }
            }
            val observation = when {
                week.period != null -> "أكثر وقت أكّدت فيه إنجازك هو ${week.period.label}. جرّب أن تضع فيه أصعب سؤال غداً."
                week.returns > 0 -> "أنجزت بعد موعد فاتك. في يومك المزدحم، ابدأ بالسؤال الأسهل."
                week.goals > 0 -> "النجمة الذهبية تعني أنك حقّقت هدف يومك، حتى لو كان كتلة واحدة."
                week.studyDays > 0 -> "كل نجمة تضيء ليوم درست فيه. خذ راحتك بين الجلسات."
                else -> "تضيء نجمة كل يوم تسجّل فيه دراسة. إذا درست بعيداً عن الهاتف، أضِفها من السجلّ."
            }
            Text(observation, style = SixthType.Meta, color = SixthPalette.TextPrimary)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).tactileClickable { review = today }
                .heightIn(min = 46.dp), horizontalArrangement = Arrangement.spacedBy(7.dp,Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.History, null, tint = SixthPalette.Cyan, modifier = Modifier.size(18.dp))
                Text("مراجعة سجلّ الدراسة", style = SixthType.Meta, color = SixthPalette.Cyan)
            }
        }
    }
    review?.let { date -> StudyReviewSheet(state,now,actions,date) { review = null } }
}
